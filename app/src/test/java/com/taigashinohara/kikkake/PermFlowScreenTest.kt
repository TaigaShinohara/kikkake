package com.taigashinohara.kikkake

import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast

// 権限の求め方と回復の導線を、本物の部品で押して確かめる（v2.17.x 権限の見直し）
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PermFlowScreenTest {

    @get:Rule val io = SameThreadIo()
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app: android.app.Application get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        app.getSharedPreferences("perm_nav", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun macro(trigger: TriggerType, vararg actions: ActionType) =
        Macro(1L, "テスト", trigger, "", actions.map { ActionItem(it, "予定") })

    @Test
    fun calendarRow_asksWithPermissionDialogFirst() {
        rule.setContent { KikkakeTestTheme { Column { MissingPermRows(listOf(macro(TriggerType.NFC, ActionType.CALENDAR_ADD)), 0) } } }
        rule.onAllNodesWithText("許可する").assertCountEquals(1)
        rule.onNodeWithText("許可する").performClick()
        rule.waitForIdle()
        val req = shadowOf(rule.activity).lastRequestedPermission
        assertNotNull("許可の窓を出していない", req)
        assertTrue(android.Manifest.permission.READ_CALENDAR in req!!.requestedPermissions)
        assertTrue(android.Manifest.permission.WRITE_CALENDAR in req.requestedPermissions)
        // 設定画面へは飛ばない（記録されるのは許可の窓の起動だけ）
        val started = shadowOf(rule.activity).nextStartedActivity
        assertTrue(started == null || started.action != Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    }

    @Test
    fun calendarRow_opensSettingsWhenPermanentlyDenied() {
        // 2回断られて窓が出ない状態（前回の結果で恒久拒否と記録済み、理由も出せない）
        PermNav.setBlocked(app, "calendar", true)
        rule.setContent { KikkakeTestTheme { Column { MissingPermRows(listOf(macro(TriggerType.NFC, ActionType.CALENDAR_ADD)), 0) } } }
        rule.onNodeWithText("許可する").performClick()
        rule.waitForIdle()
        assertNull(shadowOf(rule.activity).lastRequestedPermission)
        val started = shadowOf(rule.activity).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, started.action)
    }

    @Test
    fun bluetoothRow_asksNearbyDevices() {
        rule.setContent { KikkakeTestTheme { Column { MissingPermRows(listOf(macro(TriggerType.BLUETOOTH, ActionType.VIBRATE)), 0) } } }
        rule.onAllNodesWithText("許可する").assertCountEquals(1)
        rule.onNodeWithText("許可する").performClick()
        rule.waitForIdle()
        assertEquals(listOf(android.Manifest.permission.BLUETOOTH_CONNECT), shadowOf(rule.activity).lastRequestedPermission?.requestedPermissions?.toList())
    }

    @Test
    fun specialAccessRow_doesNotCrashWhenSettingsScreenMissing() {
        // Android Go 等で設定画面そのものが無い端末：落ちずに一言で伝える
        shadowOf(app).checkActivities(true)
        rule.setContent { KikkakeTestTheme { Column { MissingPermRows(listOf(macro(TriggerType.NFC, ActionType.DND_ON)), 0) } } }
        rule.onAllNodesWithText("許可する").assertCountEquals(1)
        rule.onNodeWithText("許可する").performClick()
        rule.waitForIdle()
        assertEquals(PermNav.OPEN_FAILED_MESSAGE, ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun wizardBluetooth_offersPermissionInPlace() {
        rule.setContent { KikkakeTestTheme { WizardStepForTest(1, TriggerType.BLUETOOTH.name, "", ConstraintType.NONE.name) } }
        rule.onNodeWithText("許可して機器を出す").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(listOf(android.Manifest.permission.BLUETOOTH_CONNECT), shadowOf(rule.activity).lastRequestedPermission?.requestedPermissions?.toList())
    }

    @Test
    fun wizardBluetooth_rereadsDevicesAfterGrant() {
        rule.setContent { KikkakeTestTheme { WizardStepForTest(1, TriggerType.BLUETOOTH.name, "", ConstraintType.NONE.name) } }
        rule.onNodeWithText("許可して機器を出す").performScrollTo()
        // 設定画面などで許可して戻ってきた（画面の再開）
        shadowOf(app).grantPermissions(android.Manifest.permission.BLUETOOTH_CONNECT)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        rule.waitForIdle()
        rule.onAllNodesWithText("許可して機器を出す").assertCountEquals(0)
        rule.onNodeWithText("ペアリング済みの機器がありません", substring = true).performScrollTo()
    }

    @Test
    fun customize_dayFeedCalendarCanBeRequestedAgain() {
        rule.setContent {
            KikkakeTestTheme {
                val ask = rememberPermissionRequester("calendar_read")
                CustomizeScreen(
                    aiKeySet = false, onBack = {}, onOpenAiSettings = {}, onExport = {}, onOpenImport = {},
                    dayFeedEnabled = true, dayFeedPermMissing = true, onRequestCalendar = ask
                )
            }
        }
        rule.onNodeWithText("カレンダーを許可する").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(listOf(android.Manifest.permission.READ_CALENDAR), shadowOf(rule.activity).lastRequestedPermission?.requestedPermissions?.toList())
    }
}
