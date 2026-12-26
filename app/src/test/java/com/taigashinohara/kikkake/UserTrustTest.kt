package com.taigashinohara.kikkake

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UserTrustTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val state get() = StateStore(app)
    private val undo get() = SettingUndo(app)
    private val audio get() = app.getSystemService(AudioManager::class.java)
    private val night = Macro(7, "夜", TriggerType.TIME, "22:00", listOf(ActionItem(ActionType.SILENT, "07:00")))
    private val start = LocalDateTime.of(2032, 3, 15, 22, 0)
    private val due = LocalDateTime.of(2032, 3, 16, 7, 0)

    @Before fun init() {
        for (name in listOf("state", "preferences", "macros")) {
            app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
        shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationPolicyAccessGranted(true)
    }

    @Test fun nightRearmsAfterRestartAndRestoresVibrationOnlyOnce() {
        audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        repeat(2) { assertNull(undo.change(night, night.actions.single(), false, start)) }
        assertEquals(AudioManager.RINGER_MODE_SILENT, audio.ringerMode)
        assertEquals(due, undo.entries().single().due)
        undo.reschedule(due.minusMinutes(1))
        assertEquals(if (Engine.canExactAlarm(app)) 2 else 1,
            shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.size)
        assertEquals(AudioManager.RINGER_MODE_SILENT, audio.ringerMode)
        repeat(2) { undo.reschedule(due) }
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audio.ringerMode)
        assertTrue(undo.entries().isEmpty())
        assertEquals("着信音を元に戻しました", state.runsFor(night.id).single().detail)
    }

    @Test fun interveningChangesAlwaysWinEvenAfterRestart() {
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        assertNull(undo.change(night, night.actions.single(), true, start))
        audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        undo.reschedule(due.plusHours(1))
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audio.ringerMode)
        assertTrue(state.runsFor(night.id).single().detail.contains("そのまま"))
        assertTrue(undo.entries().isEmpty())
    }

    @Test fun noAccessAtEndKeepsManualRecoveryWithoutAnAlarmLoop() {
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        assertNull(undo.change(night, night.actions.single(), true, start))
        val manager = shadowOf(app.getSystemService(NotificationManager::class.java))
        manager.setNotificationPolicyAccessGranted(false)
        repeat(2) { undo.reschedule(due) }
        assertEquals("fail", state.runsFor(night.id).single().status)
        assertNull(undo.entries().single().due)
        manager.setNotificationPolicyAccessGranted(true)
        undo.restoreOwner(night.id)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
        assertTrue(undo.entries().isEmpty())
    }

    @Test fun silentAlreadyDoesNotScheduleUnmute() {
        audio.ringerMode = AudioManager.RINGER_MODE_SILENT
        assertNull(undo.change(night, night.actions.single(), true, start))
        assertTrue(undo.entries().isEmpty())
        undo.reschedule(due)
        assertEquals(AudioManager.RINGER_MODE_SILENT, audio.ringerMode)
    }

    private fun set(key: String, value: Int) = Settings.System.putInt(app.contentResolver, key, value)
    private fun get(key: String) = Settings.System.getInt(app.contentResolver, key)

    @Test fun dimRepeatedlyRestoresOriginalModeAndLeavesManualChangesAlone() {
        val light = Settings.System.SCREEN_BRIGHTNESS
        val mode = Settings.System.SCREEN_BRIGHTNESS_MODE
        set(light, 171)
        set(mode, 1)
        repeat(2) { assertNull(undo.change(night, ActionItem(ActionType.BRIGHTNESS_DOWN), true)) }
        assertEquals(0, get(mode))
        assertEquals(SafeSettings.DIMMED_BRIGHTNESS, get(light))
        undo.restoreOwner(night.id + 1)
        assertEquals(0, get(mode))
        undo.restoreOwner(night.id)
        assertEquals(1, get(mode))
        assertEquals(171, get(light))
        assertNull(undo.change(night, ActionItem(ActionType.BRIGHTNESS_DOWN), true))
        set(light, 99)
        undo.restoreOwner(night.id)
        assertEquals(99, get(light))
        assertEquals(0, get(mode))
        assertTrue(undo.entries().isEmpty())
    }

    @Test fun adjustRotationAndMediaAndUndoOnlyOwnersChanges() {
        val music = AudioManager.STREAM_MUSIC
        val rotation = Settings.System.ACCELEROMETER_ROTATION
        audio.setStreamVolume(music, 4, 0)
        set(rotation, 1)
        val other = night.copy(id = 8)
        assertNull(undo.change(night, ActionItem(ActionType.ROTATE_OFF), true))
        assertNull(undo.change(other, ActionItem(ActionType.VOLUME_UP), true))
        assertEquals(0, get(rotation))
        assertTrue(audio.getStreamVolume(music) > 4)
        undo.restoreOwner(night.id)
        assertEquals(1, get(rotation))
        assertTrue(audio.getStreamVolume(music) > 4)
        undo.restoreOwner(other.id)
        assertEquals(4, audio.getStreamVolume(music))
    }

    @Test fun readingExtendsOnlyWhileActiveAndStopsOnMonitoringOff() {
        val timeout = Settings.System.SCREEN_OFF_TIMEOUT
        val reading = Macro(11, "読書", TriggerType.APP_LAUNCH, "reader", listOf(ActionItem(ActionType.SCREEN_KEEP, "reading")))
        set(timeout, 45_000)
        state.deviceMonitoringEnabled = true
        val item = reading.actions.single()
        assertNotNull(undo.change(reading, item, true))
        state.lastFgPkg = "reader"
        repeat(2) { assertNull(undo.change(reading, item, false)) }
        undo.finishReading("reader")
        assertEquals(Int.MAX_VALUE, get(timeout))
        undo.finishReading("elsewhere")
        assertEquals(45_000, get(timeout))
        assertNull(undo.change(reading, item, false))
        state.deviceMonitoringEnabled = false
        assertEquals(45_000, get(timeout))
        assertNotNull(undo.change(reading, item, false))
        assertTrue(undo.entries().isEmpty())
    }

    @Test fun manualSideEffectsAreVisibleWithoutLeakingMessages() {
        val macro = Macro(12, "試す", TriggerType.BATTERY_LOW, "20%", listOf(
            ActionItem(ActionType.WAIT, "10分"), ActionItem(ActionType.VIBRATE), ActionItem(ActionType.SPEAK, "private"),
            ActionItem(ActionType.WEB_REQUEST, "https://example.com/private"), ActionItem(ActionType.ROTATE_OFF)
        ), ConstraintType.WEEKDAY)
        for (part in listOf("振動", "声で読み上げ", "Webに送る", "回転", "条件", "待ち時間なし")) {
            assertTrue(macro.manualPreview().contains(part))
        }
        assertFalse(macro.manualPreview().contains("private"))
        assertNull(macro.batteryHint(21))
        assertTrue(macro.batteryHint(20)!!.contains("20%を超え、再び20%以下"))
    }

    @Test fun historyUsesIdEvenForSameNamesAndIgnoresLegacyRows() {
        state.recordRun("同名", "ok", "古い記録")
        state.recordRun("同名", "ok", "手動の記録", true, 10)
        state.recordRun("同名", "ok", "自動の記録", false, 11)
        assertEquals(3, state.recentRuns().size)
        assertEquals(true, state.runsFor(10).single().manual)
        assertEquals(false, state.runsFor(11).single().manual)
        assertTrue(state.runsFor(12).isEmpty())
    }

    @Test fun savedMemosIncludeLegacyStorageAndMultilineTextNewestFirst() = runBlocking {
        File(app.filesDir, "kikkake-memo.txt").writeText("2001/02/03 04:05 以前のメモ\n")
        val macro = night.copy(actions = listOf(ActionItem(ActionType.MEMO_SAVE, "今日の電池は{battery}%\n追記")))
        MacroStore(app).save(listOf(macro))
        assertEquals("ok", Engine.execute(app, macro, manual = true).status)
        val rows = MemoLog.recent(app)
        assertTrue(rows.first().contains("今日の電池は"))
        assertTrue(rows.first().endsWith("%\n追記"))
        assertFalse(rows.first().contains("{battery}"))
        assertTrue(rows.last().endsWith("以前のメモ"))
        repeat(120) { MemoLog.append(app, "メモ$it") }
        assertEquals(100, MemoLog.recent(app).size)
        assertTrue(MemoLog.recent(app).first().endsWith("メモ119"))
    }

    @Test fun renewedSilentPeriodReusesTheOriginalModeAndCanRecoverAfterDeniedRestore() {
        audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        val manager = shadowOf(app.getSystemService(NotificationManager::class.java))
        assertNull(undo.change(night, ActionItem(ActionType.SILENT), true, start))
        assertNull(undo.entries().single().due)
        assertNull(undo.change(night, night.actions.single(), true, start))
        assertEquals(due, undo.entries().single().due)
        assertNull(undo.change(night, ActionItem(ActionType.SILENT, "08:00"), true, start))
        undo.reschedule(due)
        assertEquals(due.plusHours(1), undo.entries().single().due)
        manager.setNotificationPolicyAccessGranted(false)
        undo.reschedule(due.plusHours(1))
        manager.setNotificationPolicyAccessGranted(true)
        assertNull(undo.change(night, night.actions.single(), false, start.plusDays(1)))
        assertEquals(due.plusDays(1), undo.entries().single().due)
        undo.reschedule(due.plusDays(1))
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audio.ringerMode)
    }

    @Test fun lateStartNeverSilencesTheWholeNextDay() {
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        val scheduledAt = start.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        var note = ""
        assertNull(undo.change(night, night.actions.single(), false, due.plusMinutes(10), scheduledAt) { note = it })
        assertTrue(note.contains("終了時刻を過ぎて"))
        assertTrue(undo.entries().isEmpty())
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
    }

    @Test fun oldReadingSessionIsRestoredWhenLeavingKindle() {
        val old = Macro(18, "読書モード", TriggerType.APP_LAUNCH, "com.amazon.kindle", listOf(ActionItem(ActionType.SCREEN_KEEP)))
        state.deviceMonitoringEnabled = true
        state.lastFgPkg = old.triggerParam
        state.screenTimeoutPrev = 60_000
        state.screenTimeoutApplied = 300_000
        set(Settings.System.SCREEN_OFF_TIMEOUT, 300_000)
        assertNull(undo.change(old, old.actions.single(), false))
        assertEquals(old.triggerParam, undo.entries().single().reading)
        undo.finishReading("launcher")
        assertEquals(60_000, get(Settings.System.SCREEN_OFF_TIMEOUT))
    }

    @Test fun renamedTemplateAndUnrelatedSameNameAreDistinct() {
        val t = Templates.single { it.macroName == "電池節約" }
        val added = Macro(1, "暗く", t.trigger, t.param, t.actions, templateName = t.macroName)
        assertTrue(added.fromTemplate(t))
        assertTrue(added.copy(templateName = null, name = t.macroName).fromTemplate(t))
        assertFalse(night.copy(name = t.macroName).fromTemplate(t))
        assertTrue(added.manualPreview().contains("通知"))
        val other = added.copy(actions = listOf(ActionItem(ActionType.LAUNCH_APP, "com.google.android.apps.maps")))
        assertTrue(other.manualPreview().contains("通知からGoogle マップ"))
    }

    @Test fun individualRestartAndEditInvalidateQueuedTasksAndOldAiRequests() = runBlocking {
        val off = night.revised(night.copy(enabled = false))
        val on = off.revised(night)
        val store = MacroStore(app)
        store.save(listOf(on))
        assertNotEquals(night.executionIdentity(), store.load().single().executionIdentity())
        assertNotEquals(night.scheduleIdentity(), store.load().single().scheduleIdentity())
        assertEquals(on.executionIdentity(), on.copy(lastRunAt = 42).executionIdentity())
        state.deviceMonitoringEnabled = true
        val ask = night.copy(trigger = TriggerType.BATTERY_LOW, triggerParam = "20%", actions = listOf(ActionItem(ActionType.AI_ASK, "予定")))
        store.save(listOf(ask))
        val intent = android.content.Intent().putExtra(Engine.EXTRA_MACRO_ID, ask.id)
            .putExtra(Engine.EXTRA_AI_INDEX, 0).putExtra(Engine.EXTRA_AI_TAP, "one")
        state.saveAiTap(ask.id, 0, "one", "${Engine.stateGeneration(app)}:${ask.executionIdentity()}")
        val accepted = checkNotNull(Engine.takeAiTap(app, android.content.Intent(intent)))
        state.saveAiTap(ask.id, 0, "one", "${Engine.stateGeneration(app)}:${ask.executionIdentity()}")
        state.deviceMonitoringEnabled = false
        state.deviceMonitoringEnabled = true
        assertNull(Engine.takeAiTap(app, intent))
        assertEquals("skip", Engine.executeAiTap(app, accepted).status)
    }

    @Test fun repeatedRingerReleaseNeverSilencesAndNextNightRestoresNormal() {
        audio.ringerMode = AudioManager.RINGER_MODE_SILENT
        repeat(2) {
            assertNull(undo.change(night.copy(id = 11), ActionItem(ActionType.SILENT_OFF), true, start.minusHours(12)))
            assertEquals(AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
        }
        assertNull(undo.change(night, night.actions.single(), false, start))
        assertEquals(due, undo.entries().single().due)
        undo.reschedule(due)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
    }

    @Test fun readingRearmsAfterAccessIsGrantedAgain() {
        val item = ActionItem(ActionType.SCREEN_KEEP, "reading")
        val reading = Macro(11, "読書", TriggerType.APP_LAUNCH, "reader", listOf(item))
        val ops = shadowOf(app.getSystemService(android.app.AppOpsManager::class.java))
        fun permission(mode: Int) = ops.setMode(android.app.AppOpsManager.OPSTR_WRITE_SETTINGS,
            android.os.Process.myUid(), app.packageName, mode)
        set(Settings.System.SCREEN_OFF_TIMEOUT, 60_000)
        state.deviceMonitoringEnabled = true
        state.lastFgPkg = reading.triggerParam
        assertNull(undo.change(reading, item, false))
        permission(android.app.AppOpsManager.MODE_IGNORED)
        undo.finishReading()
        assertEquals("fail", state.runsFor(reading.id).single().status)
        permission(android.app.AppOpsManager.MODE_ALLOWED)
        assertNull(undo.change(reading, item, false))
        undo.finishReading()
        assertEquals(60_000, get(Settings.System.SCREEN_OFF_TIMEOUT))
        assertTrue(undo.entries().isEmpty())
    }

    @Test fun oldTemplateRetainsItsSourceAfterRename() {
        val t = Templates.single { it.macroName == "電池節約" }
        val old = Macro(14, t.macroName, t.trigger, t.param, t.actions)
        val wizard = WizardState()
        wizard.begin(old)
        wizard.name = "暗くする"
        assertTrue(wizard.toDraft(listOf(old)).fromTemplate(t))
    }

    @Test fun copyFeedbackIsRefreshedEvenWithoutWorkerRestart() {
        val macro = night.copy(actions = listOf(ActionItem(ActionType.CLIPBOARD_COPY, "テスト")))
        MacroStore(app).save(listOf(macro))
        val tap = CopyRequest.create(app, macro, 0, "テスト", token = "test")
        val intent = shadowOf(tap).savedIntent
        val f = RunFeedback()
        f.copyStamps += "0:test"
        f.pending += CopyRequest.NOTE
        f.refreshCopies(app, macro.id)
        assertTrue(CopyRequest.NOTE in f.pending)
        assertNotNull(CopyRequest.take(app, intent))
        CopyRequest.completed(app, intent)
        repeat(2) { f.refreshCopies(app, macro.id) }
        assertTrue(f.pending.isEmpty())
        assertEquals(1, f.done)
    }
}
