package com.taigashinohara.kikkake

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CalendarContract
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
        assertEquals("詳細|あり", history.first().name)
        assertTrue(history.first().detail.contains("対象のアプリが見つかりません"))
        assertEquals(RunEntry("旧履歴", 123, "ok", ""), history[1])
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
}
