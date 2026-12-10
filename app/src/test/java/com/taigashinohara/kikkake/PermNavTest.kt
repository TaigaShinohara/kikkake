package com.taigashinohara.kikkake

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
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
import org.robolectric.shadows.ShadowToast

// 許可の導線（PermNav）の判定とフォールバック。設定画面が無い端末で落ちないことを確かめる
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PermNavTest {

    private lateinit var app: android.app.Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("perm_nav", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun openFirst_skipsMissingScreensAndReturnsIndex() {
        val tried = mutableListOf<String>()
        val index = PermNav.openFirst(listOf(Intent("a"), Intent("b"), Intent("c"))) {
            tried += it.action!!
            if (it.action != "c") throw ActivityNotFoundException()
        }
        assertEquals(2, index)
        assertEquals(listOf("a", "b", "c"), tried)
    }

    @Test
    fun openFirst_returnsMinusOneWhenNothingOpens() {
        val index = PermNav.openFirst(listOf(Intent("a"), Intent("b"))) {
            if (it.action == "a") throw ActivityNotFoundException() else throw SecurityException()
        }
        assertEquals(-1, index)
    }

    @Test
    fun nextStep_requestsFirstThenSettingsOnlyWhenBlocked() {
        val perms = listOf("p")
        assertEquals(PermNav.Step.REQUEST, PermNav.nextStep(perms, blockedBefore = false, anyRationale = false))
        // 1回断られて理由を出せる状態なら、もう一度窓で求める
        assertEquals(PermNav.Step.REQUEST, PermNav.nextStep(perms, blockedBefore = false, anyRationale = true))
        assertEquals(PermNav.Step.REQUEST, PermNav.nextStep(perms, blockedBefore = true, anyRationale = true))
        // 恒久拒否（窓が出ない）なら設定画面へ
        assertEquals(PermNav.Step.OPEN_SETTINGS, PermNav.nextStep(perms, blockedBefore = true, anyRationale = false))
        // 実行時の許可が無い（特別な許可・既に許可済みで通知チャネルだけ無効など）は設定画面へ
        assertEquals(PermNav.Step.OPEN_SETTINGS, PermNav.nextStep(emptyList(), blockedBefore = false, anyRationale = false))
    }

    @Test
    fun blockedAfterResult_onlyWhenDeniedWithoutRationale() {
        assertTrue(PermNav.isBlockedAfterResult(granted = false, anyRationale = false))
        assertFalse(PermNav.isBlockedAfterResult(granted = false, anyRationale = true))
        assertFalse(PermNav.isBlockedAfterResult(granted = true, anyRationale = false))
    }

    @Test
    fun runtimePermissions_dependOnSdk() {
        assertEquals(listOf(PermNav.PERMISSION_POST_NOTIFICATIONS), PermNav.runtimePermissionsFor("notif", 33))
        assertTrue(PermNav.runtimePermissionsFor("notif", 32).isEmpty())
        assertEquals(listOf(PermNav.PERMISSION_BLUETOOTH_CONNECT), PermNav.runtimePermissionsFor("bt", 31))
        assertTrue(PermNav.runtimePermissionsFor("bt", 30).isEmpty())
        assertEquals(
            listOf(android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR),
            PermNav.runtimePermissionsFor("calendar", 35)
        )
        assertEquals(listOf(android.Manifest.permission.READ_CALENDAR), PermNav.runtimePermissionsFor("calendar_read", 35))
        assertTrue(android.Manifest.permission.ACCESS_FINE_LOCATION in PermNav.runtimePermissionsFor("location", 35))
        // 特別な許可は窓で求められない
        listOf("dnd", "write", "exact", "usage", "notiflisten", "location_always", "location_service", "wifi").forEach {
            assertTrue(it, PermNav.runtimePermissionsFor(it, 35).isEmpty())
        }
    }

    @Test
    fun settingsIntent_perKey() {
        assertEquals(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, PermNav.settingsIntentFor("dnd", app).action)
        assertEquals(Settings.ACTION_USAGE_ACCESS_SETTINGS, PermNav.settingsIntentFor("usage", app).action)
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, PermNav.settingsIntentFor("notiflisten", app).action)
        assertEquals(Settings.ACTION_LOCATION_SOURCE_SETTINGS, PermNav.settingsIntentFor("location_service", app).action)
        // Wi-Fi名の位置情報はアプリ情報画面から（PR #32 の案内のまま）
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, PermNav.settingsIntentFor("wifi", app).action)
        assertEquals("android.settings.REQUEST_SCHEDULE_EXACT_ALARM", PermNav.settingsIntentFor("exact", app, 31).action)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, PermNav.settingsIntentFor("exact", app, 30).action)
        assertEquals(app.packageName, PermNav.settingsIntentFor("notif", app).getStringExtra(Settings.EXTRA_APP_PACKAGE))
        assertEquals("package:" + app.packageName, PermNav.settingsIntentFor("calendar", app).data.toString())
    }

    @Test
    fun openSettings_fallsBackToAppDetailsWhenScreenMissing() {
        // Android Go 等：通知ポリシーの設定画面が無い。アプリ情報画面だけはある
        shadowOf(app).checkActivities(true)
        registerActivity(PermNav.appDetailsIntent(app))
        assertTrue(PermNav.openSettingsFor(app, "dnd"))
        val started = shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, started.action)
    }

    @Test
    fun openSettings_tellsUserWhenNothingOpens() {
        shadowOf(app).checkActivities(true)
        assertFalse(PermNav.openSettingsFor(app, "usage"))
        assertNull(shadowOf(app).nextStartedActivity)
        assertEquals(PermNav.OPEN_FAILED_MESSAGE, ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun blockedFlag_roundTrips() {
        assertFalse(PermNav.isBlocked(app, "calendar"))
        PermNav.setBlocked(app, "calendar", true)
        assertTrue(PermNav.isBlocked(app, "calendar"))
        assertFalse(PermNav.isBlocked(app, "bt"))
        PermNav.setBlocked(app, "calendar", false)
        assertFalse(PermNav.isBlocked(app, "calendar"))
    }

    private fun registerActivity(intent: Intent) {
        val info = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply { packageName = "com.android.settings"; name = "Details" }
        }
        shadowOf(app.packageManager).addResolveInfoForIntent(intent, info)
    }
}
