package com.taigashinohara.kikkake

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.media.AudioManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.Settings
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AutomationRegressionTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val store get() = MacroStore(app)

    @Before
    fun reset() {
        for (name in listOf("state", "preferences", "macros")) {
            app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun blockedBackgroundAiAsksForATapAndRunsOnceInForeground() = runBlocking {
        val original = Engine.onDeviceClient
        var foreground = false
        var created = 0
        var closed = 0
        Engine.onDeviceClient = {
            created++
            object : OnDeviceTextClient {
                override fun close() { closed++ }
                override suspend fun checkStatus() = OnDeviceStatus.AVAILABLE
                override suspend fun downloadModel(onProgress: (Int) -> Unit, onTotalBytes: (Long) -> Unit) = Unit
                override suspend fun generate(prompt: String) =
                    if (foreground) "答え" else throw BackgroundUseBlockedException()
            }
        }
        try {
            val macro = Macro(
                7, "朝のAI", TriggerType.TIME, "07:00",
                listOf(
                    ActionItem(ActionType.AI_ASK, "ひとこと"),
                    ActionItem(ActionType.NOTIFICATION, "いつもの通知"),
                    ActionItem(ActionType.NOTIFICATION, "回答は{ai}")
                )
            )
            store.save(listOf(macro))
            val blocked = Engine.execute(app, macro)
            assertEquals("ready", blocked.status)
            assertTrue(blocked.message.contains("通知をタップ"))
            val posted = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
            assertEquals(2, posted.size) // タップ案内と、回答を使わない通知だけ
            val tap = posted.mapNotNull { it.contentIntent }.single()
            val intent = shadowOf(tap).savedIntent

            val resumed = checkNotNull(Engine.takeAiTap(app, Intent(intent)))
            assertEquals(listOf(macro.actions[0], macro.actions[2]), resumed.macro.actions)
            assertNull(Engine.takeAiTap(app, Intent(intent))) // 通知1件につき1回
            foreground = true
            assertEquals("ok", Engine.executeAiTap(app, resumed).status)
            // 回答を使う前に待ちがある場合は、その待ちが済む前にタップ実行できない。
            foreground = false
            val manager = app.getSystemService(NotificationManager::class.java)
            manager.cancelAll()
            val waiting = macro.copy(id = 8, actions = listOf(macro.actions[0], ActionItem(ActionType.WAIT, "20分"), macro.actions[2]))
            store.save(listOf(waiting))
            assertEquals("wait", Engine.execute(app, waiting).status)
            assertTrue(shadowOf(manager).allNotifications.isEmpty())
            assertEquals("ready", Engine.execute(app, waiting, startIndex = 2).status)
            val delayed = shadowOf(shadowOf(manager).allNotifications.single().contentIntent).savedIntent
            val request = checkNotNull(Engine.takeAiTap(app, Intent(delayed)))
            foreground = true
            assertEquals("ok", Engine.executeAiTap(app, request).status)
            // 端末AIのクライアントは、作った数だけ閉じている（拒否された回も答えた回も）
            assertTrue(created >= 2)
            assertEquals(created, closed)
        } finally {
            Engine.onDeviceClient = original
        }
    }

    @Test
    fun roundTripImportsDisabledAndPreservesOrderedDuplicates() {
        val actions = listOf(
            ActionItem(ActionType.NOTIFICATION, "最初の通知"),
            ActionItem(ActionType.WAIT, "10秒"),
            ActionItem(ActionType.NOTIFICATION, "次の通知")
        )
        val original = Macro(1, "連続通知", TriggerType.TIME, "22:00", actions, enabled = true)
        val imported = checkNotNull(importJson(exportJson(listOf(original)))).single()
        assertFalse(imported.enabled)
        assertEquals(actions, imported.actions)
        assertEquals(listOf(actions[1], actions[2], actions[0]), actions.moved(0, 2))
        assertNull(importJson("""[{"trigger":"INVALID","actions":[]}]"""))
        assertNotNull(configurationError(TriggerType.TIME, "25:00", imported.actions))
    }

    @Test
    fun concurrentUpdatesKeepEditsAndExecutionTimes() {
        val first = Macro(1, "既存", TriggerType.TIME, "22:00")
        val added = Macro(2, "新規", TriggerType.TIME, "07:00")
        store.save(listOf(first))
        val executor = Executors.newFixedThreadPool(2)
        try {
            val edit = executor.submit {
                store.update { list -> list.map { it.copy(name = "編集後") } + added }
            }
            val run = executor.submit {
                store.update { list -> list.map { if (it.id == first.id) it.copy(lastRunAt = 200L) else it } }
            }
            edit.get(5, TimeUnit.SECONDS)
            run.get(5, TimeUnit.SECONDS)
        } finally {
            executor.shutdownNow()
        }
        assertEquals(listOf(first.copy(name = "編集後", lastRunAt = 200L), added), store.load())
    }

    @Test
    fun alarmIdentitySeparatesLongIdsAndCancelsDisabledAlarm() {
        val first = Macro(14, "朝", TriggerType.TIME, "07:00")
        val second = Macro(14 + (1L shl 32), "夕方", TriggerType.TIME, "19:00")
        store.save(listOf(first, second))
        Engine.rescheduleAll(app, force = true)
        val alarm = shadowOf(app.getSystemService(AlarmManager::class.java))
        assertEquals(2, alarm.scheduledAlarms.size)
        store.update { it.map { item -> if (item.id == first.id) item.copy(enabled = false) else item } }
        Engine.syncAlarm(app, first.id)
        assertEquals(1, alarm.scheduledAlarms.size)
    }

    @Test
    fun backgroundScreenLaunchRecordsTapInsteadOfSuccess() = runBlocking {
        val macro = Macro(1, "記事を開く", TriggerType.TIME, "18:00",
            actions = listOf(ActionItem(ActionType.OPEN_URL, "https://example.org")))
        store.save(listOf(macro))
        Engine.execute(app, macro)
        assertEquals("ready", StateStore(app).recentRuns().first().status)
        val notification = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertNotNull(notification.contentIntent)
    }

    @Test
    fun partialFailureAndLegacyLogAreRetained() = runBlocking {
        app.getSharedPreferences("state", Context.MODE_PRIVATE).edit().putString("runLog", "旧履歴|123").commit()
        val result = Engine.executeTest(app, Macro(2, "詳細|あり", TriggerType.TIME, "22:00", listOf(
            ActionItem(ActionType.NOTIFICATION),
            ActionItem(ActionType.LAUNCH_APP, "org.example.nonexistent")
        )))
        assertEquals("partial", result.status)
        val history = StateStore(app).recentRuns()
        assertEquals(true, history.first().manual)
        assertEquals("詳細|あり", history.first().name)
        assertTrue(history.first().detail.contains("対象のアプリが見つかりません"))
        assertEquals(RunEntry("旧履歴", 123, "ok", ""), history[1])
    }

    @Test
    fun manualSuccessDoesNotImplyAutomaticConditionPassed() = runBlocking {
        val macro = Macro(19, "条件の確認", TriggerType.TIME, "22:00",
            listOf(ActionItem(ActionType.NOTIFICATION)), ConstraintType.BATTERY_ABOVE, "80")
        @Suppress("DEPRECATION")
        app.sendStickyBroadcast(android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED)
            .putExtra(android.os.BatteryManager.EXTRA_LEVEL, 20)
            .putExtra(android.os.BatteryManager.EXTRA_SCALE, 100))
        assertEquals("ok", Engine.executeTest(app, macro).status)
        assertEquals("skip", Engine.execute(app, macro).status)
        val history = StateStore(app).recentRuns()
        assertEquals(listOf(false, true), history.take(2).map { it.manual })
        assertTrue(history.first().detail.contains("80%"))
    }

    @Test
    fun manualTestSkipsLongWait() = runBlocking {
        val started = System.nanoTime()
        val result = Engine.executeTest(app, Macro(9, "待ち", TriggerType.TIME, "22:00", listOf(ActionItem(ActionType.WAIT, "5分"))))
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertTrue("試しの待ちが残っている: ${elapsedMs}ms", elapsedMs < 3_000)
        assertEquals("ok", result.status)
        assertTrue(result.message.contains("待ち時間は飛ばしました"))
    }

    @Test
    fun calendarReaderChecksAttendeeRowsWithoutReadingEventText() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)
        val queried = mutableListOf<String>()
        val start = 1_800_000_000_000L
        val provider = object : ContentProvider() {
            override fun onCreate() = true
            override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
                val columns = checkNotNull(projection).map { it }.toTypedArray()
                queried.addAll(columns)
                return MatrixCursor(columns).apply {
                    when (uri.pathSegments.first()) {
                        "calendars" -> addRow(arrayOf(1L))
                        "instances" -> {
                            addRow(arrayOf(start + 1_000, start + 60_000, 101L, 0))
                            addRow(arrayOf(start + 2_000, start + 60_000, 102L, 1))
                        }
                        "attendees" -> if (selectionArgs?.first() == "101") addRow(arrayOf(10L))
                    }
                }
            }
            override fun getType(uri: Uri) = null
            override fun insert(uri: Uri, values: ContentValues?) = null
            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
            override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
        }
        ShadowContentResolver.registerProviderInternal(CalendarContract.AUTHORITY, provider)
        val end = start + 23 * 60 * 60_000L
        assertEquals(listOf(DayEventSpan(start + 1_000, start + 60_000, true)), Engine.readDayEvents(app, start, end))
        assertFalse(queried.contains("title"))
        assertFalse(queried.contains("description"))
        assertFalse(queried.contains("attendeeEmail"))
        // The first event belongs to the following local day on a 23-hour day.
        assertEquals(DayFace.OPEN, DayLogic.faceFor(listOf(DayEventSpan(end + 1, end + 1_000, true)), start, end))
    }

    @Test
    fun twentyMinuteWaitSchedulesResumeInsteadOfThirtySeconds() = runBlocking {
        val macro = Macro(21, "お昼寝", TriggerType.TIME, "13:00", listOf(
            ActionItem(ActionType.WAIT, "20分"),
            ActionItem(ActionType.NOTIFICATION, "起きたよ")
        ), enabled = true)
        store.save(listOf(macro))
        val before = System.currentTimeMillis()
        val result = Engine.execute(app, macro)
        assertEquals("wait", result.status)
        assertTrue(result.message.contains("20分"))
        val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.single()
        val saved = shadowOf(alarm.operation).savedIntent
        assertTrue(saved.getBooleanExtra(Engine.EXTRA_RESUME, false))
        assertEquals(1, saved.getIntExtra(Engine.EXTRA_RESUME_INDEX, -1))
        val delta = alarm.triggerAtTime - before
        assertTrue("wait was ${delta}ms", delta in 19 * 60_000L..21 * 60_000L)
        val continued = Engine.execute(app, macro, startIndex = 1)
        assertEquals("ok", continued.status)
        val text = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
            .mapNotNull { it.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() }
        assertTrue(text.any { it.contains("起きたよ") })
    }

    @Test
    fun resumeAlarmHandsTheRestToTheRunServiceInsteadOfRunningInTheReceiver() {
        val macro = Macro(22, "続き", TriggerType.TIME, "13:00", listOf(
            ActionItem(ActionType.WAIT, "20分"),
            ActionItem(ActionType.NOTIFICATION, "起きたよ")
        ), enabled = true)
        store.save(listOf(macro))
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(app, Configuration.Builder().build())
        }
        val before = workCount()
        AlarmReceiver.handle(app, Intent(app, AlarmReceiver::class.java)
            .putExtra(Engine.EXTRA_MACRO_ID, macro.id)
            .putExtra(Engine.EXTRA_RESUME, true)
            .putExtra(Engine.EXTRA_RESUME_INDEX, 1)
            .putExtra("identity", macro.executionIdentity()))
        // 続きは前面サービスにその場で渡す（断られた時だけ Worker）
        val started = shadowOf(app).nextStartedService
        assertEquals(MacroRunService::class.java.name, started?.component?.className)
        assertEquals(1, started?.getIntExtra(Engine.EXTRA_RESUME_INDEX, -1))
        assertEquals(before, workCount())
        // 受信側では実行しない
        val text = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
            .mapNotNull { it.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() }
        assertFalse(text.any { it.contains("起きたよ") })
    }

    @Test
    fun resumeAlarmWithStaleIdentityDoesNothing() {
        val macro = Macro(23, "古い続き", TriggerType.TIME, "13:00", listOf(ActionItem(ActionType.NOTIFICATION, "x")), enabled = true)
        store.save(listOf(macro))
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(app, Configuration.Builder().build())
        }
        val before = workCount()
        AlarmReceiver.handle(app, Intent(app, AlarmReceiver::class.java)
            .putExtra(Engine.EXTRA_MACRO_ID, macro.id)
            .putExtra(Engine.EXTRA_RESUME, true)
            .putExtra("identity", "stale"))
        assertEquals(before, workCount())
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun corruptMacroIsSkippedAndTheRestLoads() {
        val raw = """[{"id":1,"name":"残る","trigger":"TIME","param":"07:00","actions":[{"type":"NOTIFICATION","param":"おはよう"}]},{"id":2,"name":"壊れている","trigger":"NO_SUCH"}]"""
        app.getSharedPreferences("macros", Context.MODE_PRIVATE).edit().putString("list", raw).commit()
        val loaded = store.load()
        assertEquals(listOf("残る"), loaded.map { it.name })
        assertTrue(StateStore(app).recentRuns().any { it.detail.contains("読み飛ばし") })
        app.getSharedPreferences("macros", Context.MODE_PRIVATE).edit().putString("list", "{").commit()
        assertTrue(MacroStore(app).load().isEmpty())
    }

    private fun workCount(): Int = Executors.newSingleThreadExecutor().submit<List<WorkInfo>> {
        WorkManager.getInstance(app).getWorkInfos(
            WorkQuery.Builder.fromStates(listOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED)).build()
        ).get(5, TimeUnit.SECONDS)
    }.get(8, TimeUnit.SECONDS).size

    @Test
    fun musicPlayWithoutActivePlayerIsFailure() = runBlocking {
        val result = Engine.executeTest(app, Macro(3, "音楽", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.MUSIC_PLAY))))
        assertEquals("fail", result.status)
        assertTrue(result.message.contains("音楽"))
    }

    @Test
    fun musicPlaySucceedsWhenAlreadyPlaying() = runBlocking {
        shadowOf(app.getSystemService(AudioManager::class.java)).setIsMusicActive(true)
        val result = Engine.executeTest(app, Macro(4, "音楽", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.MUSIC_PLAY))))
        assertEquals("ok", result.status)
    }

    @Test
    fun stateTriggersNeedMonitorAndFireOnTheNextEdge() {
        assertTrue(TriggerType.AIRPLANE.needsDeviceMonitor)
        assertTrue(TriggerType.POWER_SAVE.needsDeviceMonitor)
        assertTrue(TriggerType.DND_STATE.needsDeviceMonitor)
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(app, Configuration.Builder().build())
        }
        store.save(listOf(Macro(9, "機内", TriggerType.AIRPLANE, "on", listOf(ActionItem(ActionType.NOTIFICATION)), enabled = true)))
        StateStore(app).deviceMonitoringEnabled = true
        Settings.Global.putInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0)
        val seeded = workCount()
        Engine.checkStateEdges(app)
        assertEquals(0, StateStore(app).stateAirplane)
        assertEquals(seeded, workCount())
        Settings.Global.putInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 1)
        Engine.checkStateEdges(app)
        assertEquals(1, StateStore(app).stateAirplane)
        assertTrue(workCount() > seeded)
    }

    @Test
    fun backgroundClipboardOnlyCopiesAfterTheTapAndHidesTheText() = runBlocking {
        val macro = Macro(31, "コピー", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.CLIPBOARD_COPY, "ありがとう")), enabled = true)
        store.save(listOf(macro))
        val clipboard = app.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("before", "前の内容"))
        val result = Engine.execute(app, macro)
        assertEquals("ready", result.status)
        assertTrue(result.message, result.message.contains("タップしてコピー"))
        assertEquals("前の内容", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        val notification = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single()
        val text = notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertTrue(text.contains("タップしてコピー"))
        assertFalse(text.contains("ありがとう"))
        val tap = shadowOf(notification.contentIntent).savedIntent
        assertEquals(CopyFromNotificationActivity::class.java.name, tap.component?.className)
        val activity = Robolectric.buildActivity(CopyFromNotificationActivity::class.java, Intent(tap)).create().start().resume().get()
        activity.onWindowFocusChanged(true)
        assertEquals("ありがとう", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        assertEquals("ok", StateStore(app).recentRuns().first().status)
        assertNull(CopyRequest.take(app, tap))
        val manual = Engine.execute(app, macro, manual = true)
        assertEquals("ok", manual.status)
    }

    @Test
    fun stoppingMonitoringClearsAllThreeBaselinesAndDoesNotReplayTheGap() {
        if (!WorkManager.isInitialized()) WorkManager.initialize(app, Configuration.Builder().build())
        val state = StateStore(app)
        val airplane = Macro(20, "機内", TriggerType.AIRPLANE, "off")
        store.save(listOf(airplane))
        state.deviceMonitoringEnabled = true
        val oldGeneration = Engine.stateGeneration(app)
        state.stateAirplane = 1
        state.stateDnd = 0
        state.statePowerSave = 0
        val count = workCount()
        state.deviceMonitoringEnabled = false
        Settings.Global.putInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0)
        Engine.checkStateEdges(app)
        assertEquals(listOf(-1, -1, -1), listOf(state.stateAirplane, state.stateDnd, state.statePowerSave))
        assertEquals(count, workCount())
        state.deviceMonitoringEnabled = true
        assertFalse(Engine.stateObservationActive(app, oldGeneration))
        Engine.checkStateEdges(app)
        assertEquals(0, state.stateAirplane)
        assertEquals(count, workCount())
        Settings.Global.putInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 1)
        Engine.checkStateEdges(app)
        Settings.Global.putInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0)
        Engine.checkStateEdges(app)
        Engine.checkStateEdges(app)
        assertEquals(count + 1, workCount())
    }

    @Test
    fun stoppingMonitoringInvalidatesQueuedActionsAndWaitAlarmsButAllowsManualUse() = runBlocking {
        val macro = Macro(41, "電池", TriggerType.BATTERY_LOW, "20%",
            listOf(ActionItem(ActionType.WAIT, "20分"), ActionItem(ActionType.NOTIFICATION)))
        store.save(listOf(macro))
        val state = StateStore(app)
        state.deviceMonitoringEnabled = true
        val generation = Engine.stateGeneration(app)
        assertEquals("wait", Engine.execute(app, macro).status)
        val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.single()
        val intent = shadowOf(alarm.operation).savedIntent
        state.deviceMonitoringEnabled = false
        assertEquals("skip", Engine.execute(app, macro).status)
        state.deviceMonitoringEnabled = true
        assertEquals("skip", Engine.execute(app, macro, generation = generation).status)
        AlarmReceiver.handle(app, intent)
        assertNull(shadowOf(app).nextStartedService)
        assertEquals("ok", Engine.executeTest(app, macro).status)
    }

    @Test
    fun airplaneMacroStartsDeviceMonitorWhenWatchingIsOn() {
        store.save(listOf(Macro(8, "機内", TriggerType.AIRPLANE, "on", enabled = true)))
        StateStore(app).deviceMonitoringEnabled = true
        DeviceMonitorService.refresh(app)
        val started = shadowOf(app).nextStartedService
        assertEquals(DeviceMonitorService::class.java.name, started?.component?.className)
    }

    @Test
    fun batteryCrossingIsQueuedOnceAndHistorySeparatesManualAndAutomatic() = runBlocking {
        if (!WorkManager.isInitialized()) WorkManager.initialize(app, Configuration.Builder().build())
        val macro = Macro(32, "電池の確認", TriggerType.BATTERY_LOW, "20%", listOf(ActionItem(ActionType.MEMO_SAVE, "20%")))
        store.save(listOf(macro))
        val state = StateStore(app)
        assertEquals("ok", Engine.executeTest(app, macro).status)
        assertFalse(state.deviceMonitoringEnabled)
        state.deviceMonitoringEnabled = true
        val baseline = workCount()
        Engine.checkBattery(app, 21, 20)
        Engine.checkBattery(app, 20, 19)
        assertEquals(baseline + 1, workCount())
        assertEquals("ok", Engine.execute(app, macro).status)
        assertEquals(listOf(false, true), state.runsFor(macro.id).map { it.manual })
    }

    // 見守りを始めた時点の Wi-Fi で「つないだら」が動いていた（アプリの更新直後にも動いた）
    @Test fun wifiAlreadyConnectedWhenWatchingStartsDoesNotCountAsJoining() {
        val watch = WifiWatch(setOf("家の回線"))
        assertEquals(WifiNews.NONE, watch.note("家の回線", null))
        assertEquals(WifiNews.NONE, watch.note("家の回線", "MyHome"))
        assertEquals(WifiNews.NONE, watch.note("家の回線", "MyHome"))
        watch.lost("家の回線")
        assertEquals(WifiNews.JOINED, watch.note("つなぎ直した回線", null))
        assertEquals(WifiNews.NAMED, watch.note("つなぎ直した回線", "MyHome"))
        assertEquals(WifiNews.NONE, watch.note("つなぎ直した回線", "MyHome"))
    }
}
