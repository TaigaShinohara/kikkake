package com.taigashinohara.kikkake

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.provider.CalendarContract
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActionReliabilityTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val store get() = MacroStore(app)
    private val posted get() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
    private val messages get() = posted.map { it.extras.getCharSequence(Notification.EXTRA_TEXT).toString() }

    @Before
    fun reset() {
        for (name in listOf("state", "preferences", "macros")) {
            app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun dimmingFailureChangesTheDefaultAndPresetReportButNotIndependentActions() = runBlocking {
        val ops = app.getSystemService(android.app.AppOpsManager::class.java)
        shadowOf(ops).setMode(android.app.AppOpsManager.OPSTR_WRITE_SETTINGS, android.os.Process.myUid(), app.packageName,
            android.app.AppOpsManager.MODE_IGNORED)
        shadowOf(app).denyPermissions(Manifest.permission.WRITE_SETTINGS)
        assertFalse(Settings.System.canWrite(app))
        val fixed = Templates.first { it.macroName == "省電力で節電" }.actions.last()
        val macro = Macro(1, "節電", TriggerType.TIME, "18:00", listOf(
            ActionItem(ActionType.BRIGHTNESS_DOWN),
            ActionItem(ActionType.NOTIFICATION),
            fixed,
            ActionItem(ActionType.NOTIFICATION, "充電を忘れずに")
        ))
        store.save(listOf(macro))
        assertEquals("partial", Engine.execute(app, macro).status)
        assertEquals(2, messages.count { it.contains("許可") && it.contains("明るさ") })
        assertFalse(messages.any { it.contains("実行しました") || it.contains("下げたよ") })
        assertTrue("充電を忘れずに" in messages)
    }

    @Test
    fun waitingDoesNotEraseAProblemOrClaimSuccess() = runBlocking {
        val macro = Macro(2, "節電", TriggerType.TIME, "18:00", listOf(
            ActionItem(ActionType.LAUNCH_APP, "org.example.nonexistent"),
            ActionItem(ActionType.WAIT, "20分"),
            ActionItem(ActionType.NOTIFICATION)
        ))
        store.save(listOf(macro))
        assertEquals("wait", Engine.execute(app, macro).status)
        assertEquals("partial", Engine.execute(app, macro, startIndex = 2).status)
        assertTrue(messages.single().contains("対象のアプリが見つかりません"))
        val feedback = RunFeedback()
        feedback.pending += "通知をタップして開きます"
        assertTrue(feedback.adjust(ActionItem(ActionType.SPEAK), last = true).param.contains("操作待ち"))
    }

    @Test
    fun weatherSpeechCannotClaimDeliveryAfterAFailure() {
        val speech = Templates.first { it.macroName == "朝の支度アシスト" }.actions.last()
        val feedback = RunFeedback()
        assertFalse(feedback.adjust(speech, last = true).param.contains("出したよ"))
        feedback.recordSuccess(ActionItem(ActionType.WEATHER_NOTIFY))
        assertEquals(speech, feedback.adjust(speech, last = true))
        feedback.failures += "天気情報を取得できませんでした"
        val result = feedback.adjust(speech, last = true)
        assertTrue(result.param.contains("天気情報を取得できませんでした"))
        assertFalse(result.param.contains("出したよ"))
    }

    @Test
    fun copyIgnoresOldNotificationsAndEditedOrDisabledMacros() {
        val macro = Macro(3, "定型文", TriggerType.TIME, "10:00", listOf(ActionItem(ActionType.CLIPBOARD_COPY, "ありがとう")))
        store.save(listOf(macro))
        fun tap() = Intent(shadowOf(CopyRequest.create(app, macro, 0, "ありがとう")).savedIntent)
        val old = tap()
        val latest = tap()
        assertNull(CopyRequest.take(app, old))
        assertNull(CopyRequest.take(app, Intent(latest).putExtra("token", "invalid")))
        assertEquals(macro to "ありがとう", CopyRequest.take(app, latest))
        assertNull(CopyRequest.take(app, latest))
        val edited = tap()
        store.save(listOf(macro.copy(name = "編集後")))
        assertNull(CopyRequest.take(app, edited))
        val disabled = tap()
        store.save(listOf(macro.copy(enabled = false)))
        assertNull(CopyRequest.take(app, disabled))
        store.save(listOf(macro))
        val canceled = tap()
        Engine.syncAlarm(app, macro.id)
        assertNull(CopyRequest.take(app, canceled))
    }

    @Test
    fun missingCopyNotificationPermissionIsNotSuccess() = runBlocking {
        val macro = Macro(4, "定型文", TriggerType.TIME, "10:00", listOf(ActionItem(ActionType.CLIPBOARD_COPY, "ありがとう")))
        store.save(listOf(macro))
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val result = Engine.execute(app, macro)
        assertEquals("fail", result.status)
        assertTrue(result.message.contains("通知を許可"))
        assertTrue(posted.isEmpty())
    }

    @Test
    fun arrivalLightCorrectsLegacyTemplatesWithoutChangingCustomToggles() {
        val legacy = Macro(5, "帰宅ライト", TriggerType.LOCATION, "arrive@35,139", listOf(
            ActionItem(ActionType.FLASHLIGHT),
            ActionItem(ActionType.NOTIFICATION, "おかえり。ライトをつけたよ")
        ))
        val safe = legacy.withArrivalLightSafety()
        val template = Templates.single { it.macroName == "帰宅ライト" }
        assertEquals(template.actions, safe.actions)
        assertEquals("on", safe.actions.first().param)
        assertEquals(ConstraintType.NIGHT, safe.constraintType)
        assertFalse(Logic.constraintOk(safe.constraintType, 2, 12))
        assertTrue(Logic.constraintOk(safe.constraintType, 2, 21))
        assertEquals(safe, safe.withArrivalLightSafety())
        val custom = legacy.copy(name = "ライトの切り替え")
        assertEquals(custom, custom.withArrivalLightSafety())
        val feedback = RunFeedback()
        feedback.failures += "端末にライトがありません"
        assertFalse(feedback.adjust(safe.actions.last(), true).param.contains("点いています"))
    }

    @Suppress("DEPRECATION")
    @Test
    fun meetingDraftOffersOneHourForReviewWithoutWritingTheCalendar() = runBlocking {
        shadowOf(app).denyPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        val calendar = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        shadowOf(app.packageManager).addResolveInfoForIntent(calendar, ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                name = "example.calendar.Add"
                packageName = "example.calendar"
                exported = true
                applicationInfo = ApplicationInfo().apply { packageName = "example.calendar" }
            }
        })
        val template = Templates.single { it.macroName == "会議の仮登録" }
        val macro = Macro(6, template.macroName, template.trigger, template.param, template.actions)
        store.save(listOf(macro))
        val result = Engine.execute(app, macro)
        assertEquals(result.message, "ready", result.status)
        assertTrue(messages.single().contains("未登録"))
        assertTrue(messages.single().contains("保存先"))
        val intent = shadowOf(posted.single().contentIntent).savedIntent
        assertEquals(Intent.ACTION_INSERT, intent.action)
        assertEquals(CalendarContract.Events.CONTENT_URI, intent.data)
        val begin = intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1L)
        assertTrue(begin > 0)
        assertEquals(begin + 3_600_000L, intent.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, -1L))
        val direct = macro.copy(actions = listOf(ActionItem(ActionType.CALENDAR_ADD, "集中タイム")))
        assertEquals("fail", Engine.executeTest(app, direct).status)
    }

    @Test fun noChangeDoesNotAnnounceSuccess() = runBlocking {
        Settings.System.putInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 17)
        val t = Templates.single { it.macroName == "省電力で節電" }
        val macro = Macro(41, t.macroName, TriggerType.TIME, "10:00", t.actions)
        store.save(listOf(macro))
        val result = Engine.execute(app, macro)
        assertTrue(result.message.contains("変更せず"))
        assertTrue(messages.single().contains("変更せず"))
        assertEquals(17, Settings.System.getInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS))
    }

    @Test fun resumeAfterWaitKnowsAboutCompletedActionsAndCopiedText() = runBlocking {
        val memo = Macro(42, "記録", TriggerType.TIME, "10:00", listOf(
            ActionItem(ActionType.MEMO_SAVE, "実行"), ActionItem(ActionType.WAIT, "20分")))
        store.save(listOf(memo))
        assertEquals("wait", Engine.execute(app, memo).status)
        assertEquals("ok", Engine.execute(app, memo, startIndex = 2).status)
        val macro = memo.copy(id = 43, actions = listOf(
            ActionItem(ActionType.CLIPBOARD_COPY, "テスト"),
            ActionItem(ActionType.WAIT, "20分"), ActionItem(ActionType.NOTIFICATION)))
        store.save(listOf(macro))
        assertEquals("wait", Engine.execute(app, macro).status)
        val intent = shadowOf(posted.single().contentIntent).savedIntent
        assertEquals(macro to "テスト", CopyRequest.take(app, intent))
        CopyRequest.completed(app, intent)
        assertEquals("ok", Engine.execute(app, macro, startIndex = 2).status)
        assertFalse(messages.any { it.contains("操作待ち") })
    }
}
