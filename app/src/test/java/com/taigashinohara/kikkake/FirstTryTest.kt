package com.taigashinohara.kikkake

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// 最初の「できた」。本人が仕掛けた合図の後にだけ端末が動き、何も保存せず、許可も求めないことを確かめる
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FirstTryTest {
    @get:Rule val io = SameThreadIo()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app: android.app.Application get() = ApplicationProvider.getApplicationContext()
    private val vibrated get() = shadowOf(app.getSystemService(Vibrator::class.java)).pattern != null

    private fun launch() {
        seedTestData(app, onboardingDone = false, withMacros = false)
        rule.mainClock.autoAdvance = false
        rule.setContent { KikkakeTestTheme { KikkakeApp() } }
        settle()
    }
    private fun settle() { repeat(3) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() } }
    private fun pass(ms: Long) { rule.mainClock.advanceTimeBy(ms); rule.waitForIdle(); settle() }
    private fun shot(name: String) { rule.onRoot().captureRoboImage(File("src/test/screenshots/$name.png")) }
    private fun tap(text: String) { rule.onNodeWithText(text).performClick(); settle() }
    private fun battery(plugged: Int) = app.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED)
        .putExtra(BatteryManager.EXTRA_PLUGGED, plugged).putExtra(BatteryManager.EXTRA_LEVEL, 60).putExtra(BatteryManager.EXTRA_SCALE, 100))

    @Test fun clockMovesThePhoneOnlyAfterTheWaitAndTheGateStopsIt() {
        battery(0)
        launch()
        tap("仕掛ける")
        pass(3_000)
        rule.onNodeWithText("あと7秒").assertIsDisplayed()
        assertFalse("待っている間は動かさない", vibrated)
        shot("try_waiting")
        pass(9_000)
        rule.onNodeWithText("できた！").assertIsDisplayed()
        assertTrue(vibrated)
        shot("try_done")
        tap("夜の着信音にも使ってみる")
        pass(3_000)
        rule.onNodeWithText("夜の静かモードをオンで追加").assertIsDisplayed()
        shot("try_next")
        rule.onNodeWithText("「充電中だけ」の門をつける").performScrollTo()

        org.robolectric.shadows.ShadowVibrator.reset()
        tap("「充電中だけ」の門をつける")
        pass(12_000)
        rule.onNodeWithText("門で止まりました").assertIsDisplayed()
        rule.onNodeWithText("夜の着信音にも使ってみる").assertDoesNotExist()
        shot("try_stopped")
        assertFalse("門で止まったら動かさない", vibrated)

        battery(BatteryManager.BATTERY_PLUGGED_USB)
        tap("もう一度")
        pass(2_000)
        assertFalse("止まった後のやり直しでも、待つ間は動かさない", vibrated)
        pass(10_000)
        rule.onNodeWithText("門を通りました").assertIsDisplayed()
        assertTrue(MacroStore(app).load().isEmpty())
        assertTrue(StateStore(app).recentRuns().isEmpty())
        assertFalse(StateStore(app).trialDone)
        assertNull(shadowOf(rule.activity).lastRequestedPermission)
    }

    @Test fun cableWaitsForTheRealEvent() {
        battery(0)
        launch()
        tap("ケーブルを挿したら")
        tap("仕掛ける")
        pass(30_000)
        rule.onNodeWithText("ケーブルを挿してみて").assertIsDisplayed()
        assertFalse(vibrated)
        app.sendBroadcast(Intent(Intent.ACTION_POWER_CONNECTED))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        settle(); pass(2_000)
        rule.onNodeWithText("ケーブルを挿したので、スマホがふるえました。").assertIsDisplayed()
        assertTrue(vibrated)
    }

    @Test fun unpluggingMovesThePhoneOnlyWhenItWasSet() {
        battery(BatteryManager.BATTERY_PLUGGED_USB)
        launch()
        tap("ケーブルを抜いたら")
        fun unplug() {
            battery(0)
            app.sendBroadcast(Intent(Intent.ACTION_POWER_DISCONNECTED))
            shadowOf(android.os.Looper.getMainLooper()).idle(); settle(); pass(2_000)
        }
        unplug()
        assertFalse("仕掛ける前に抜いても動かさない", vibrated)
        rule.onNodeWithText("先に「仕掛ける」を押してください。").assertIsDisplayed()
        shot("try_early")
        battery(BatteryManager.BATTERY_PLUGGED_USB)
        app.sendBroadcast(Intent(Intent.ACTION_POWER_CONNECTED))
        shadowOf(android.os.Looper.getMainLooper()).idle(); settle()
        tap("仕掛ける")
        rule.onNodeWithText("ケーブルを抜いてみて").assertIsDisplayed()
        rule.onNodeWithText("先に「仕掛ける」を押してください。").assertDoesNotExist()
        unplug()
        rule.onNodeWithText("ケーブルを抜いたので、スマホがふるえました。").assertIsDisplayed()
        assertTrue(vibrated)
    }

    @Test fun cancellingOrLeavingNeverMovesThePhone() {
        launch()
        tap("仕掛ける"); pass(4_000); tap("やめる"); pass(15_000)
        rule.onNodeWithText("仕掛ける").assertIsDisplayed()
        tap("仕掛ける"); pass(4_000)
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        pass(15_000)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle()
        rule.onNodeWithText("仕掛ける").assertIsDisplayed()
        assertFalse(vibrated)
    }

    @Test fun voiceSaysTheVolumeIsZeroBeforeWaiting() {
        val audio = app.getSystemService(android.media.AudioManager::class.java)
        audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 0, 0)
        launch()
        rule.onNodeWithText("メディア音量が0です。", substring = true).assertDoesNotExist()
        tap("声で話す")
        rule.onNodeWithText("メディア音量が0です。", substring = true).assertIsDisplayed()
        shot("try_muted")
        audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 5, 0)
        app.sendBroadcast(Intent("android.media.VOLUME_CHANGED_ACTION"))
        shadowOf(android.os.Looper.getMainLooper()).idle(); settle()
        rule.onNodeWithText("メディア音量が0です。", substring = true).assertDoesNotExist()
    }

    @Test fun outcomeNeverCallsAFailureASuccess() {
        val failed = tryOutcome("10秒たった", ActionType.SPEAK, gated = false, passed = true, failure = "声を出せません")
        assertEquals(TryResult.FAILED, failed.result)
        assertFalse("できた" in failed.title)
        assertEquals(TryResult.STOPPED, tryOutcome("10秒たった", ActionType.VIBRATE, gated = true, passed = false, failure = null).result)
        assertEquals("10秒たったので、スマホが話しました。", tryOutcome("10秒たった", ActionType.SPEAK, false, true, null).detail)
    }

    @Test fun wordsLightUpInTheSameOrderAsTheMarble() {
        val order = (0..cycleMs(3)).map { stageAt(it.toFloat(), blocked = false, gated = true, count = 3) }.distinct()
        assertEquals(listOf(-1, 0, 1, 2, 3, 4), order)
        assertEquals(listOf(-1, 0, 2), (0..cycleMs(1)).map { stageAt(it.toFloat(), false, false, 1) }.distinct())
        assertEquals("止まった時は、やることを光らせない", 1, (0..cycleMs(1)).maxOf { stageAt(it.toFloat(), true, true, 1) })
    }

    @Test fun cardTellsNextTimeAndLastResult() {
        val saturday = ZonedDateTime.parse("2030-05-04T08:00:00+09:00[Asia/Tokyo]")
        val macro = Macro(1, "朝", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.NOTIFICATION)))
        assertEquals("次は明日 7:00に動きます。", readyText(macro, saturday))
        assertEquals("次は5/6(月) 7:00に動きます。", readyText(macro.copy(constraintType = ConstraintType.WEEKDAY), saturday))
        assertEquals("条件に合えば、次は明日 7:00に動きます。", readyText(macro.copy(constraintType = ConstraintType.CHARGING), saturday))
        assertEquals("次は明日 7:00ごろ動きます。", readyText(macro, saturday, exact = false))
        assertEquals("きっかけを待っています。", readyText(macro.copy(trigger = TriggerType.CHARGING_START, triggerParam = ""), saturday))
        val at = saturday.minusHours(1).toInstant().toEpochMilli()
        assertEquals("今日 7:00に自動で動きました。", RunEntry("朝", at, "ok", "", false, 1).sentence(saturday))
        assertEquals("今日 7:00に手動で動きました。", RunEntry("朝", at, "ok", "", true, 1).sentence(saturday))
        assertTrue(RunEntry("朝", at, "fail", "通知が無効です", false, 1).sentence(saturday).endsWith("動きませんでした。通知が無効です"))
    }

    @Test fun readyCardAndGatePreviewAreReadable() {
        seedTestData(app, onboardingDone = true, withMacros = false)
        rule.mainClock.autoAdvance = false
        val sample = Templates.first { it.macroName == "姿勢リセット" }
        rule.setContent { KikkakeTestTheme { Box(Modifier.padding(16.dp)) { FeedCard(sample, 0, added = false, onUse = {}) } } }
        settle()
        rule.onNodeWithText("見本を動かす", substring = true).performClick()
        settle(); pass(500)
        shot("flow_gate")
        pass(3_000)
        tap("条件に合わないときを見る")
        rule.onNodeWithText("門で止まります", substring = true).assertIsDisplayed()
        pass(450)
        shot("flow_stopped")
        assertTrue(MacroStore(app).load().isEmpty())
    }

    @Test fun permissionsAreAskedOneAtATimeAndRefusalDoesNotTrapTheUser() {
        val macro = Macro(1, "電池節約", TriggerType.TIME, "22:00",
            listOf(ActionItem(ActionType.CALENDAR_ADD, "予定"), ActionItem(ActionType.DND_ON)))
        val tick = androidx.compose.runtime.mutableIntStateOf(0)
        rule.setContent { KikkakeTestTheme { PermGuideDialog(macro, tick.intValue, onClose = {}) } }
        rule.onNodeWithText("あと2つ").assertIsDisplayed()
        rule.onAllNodesWithText("許可する").assertCountEquals(1)
        rule.onNodeWithText("マナーモードの許可").assertIsDisplayed()
        rule.onNodeWithText("カレンダー").assertDoesNotExist()
        rule.onNode(isDialog()).captureRoboImage(File("src/test/screenshots/perm_step.png"))
        rule.onNodeWithText("許可する").performClick()
        rule.runOnIdle { tick.intValue++ }
        rule.onNodeWithText("カレンダー").assertIsDisplayed()
        rule.onAllNodesWithText("許可する").assertCountEquals(1)
    }

    @Test fun trustedCardShowsNextAndLast() {
        val now = ZonedDateTime.parse("2030-05-04T08:00:00+09:00[Asia/Tokyo]")
        val before = currentTime
        currentTime = { now }
        try {
            val at = now.minusHours(10).toInstant().toEpochMilli()
            rule.setContent { KikkakeTestTheme { Box(Modifier.padding(16.dp)) {
                MacroTile(Macro(1, "夜の静かモード", TriggerType.TIME, "22:00", listOf(ActionItem(ActionType.SILENT, "07:00"))),
                    false, {}, {}, {}, last = RunEntry("夜の静かモード", at, "ok", "", false, 1))
            } } }
            rule.onNodeWithText("次は今日 22:00に動きます。").assertIsDisplayed()
            rule.onNodeWithText("昨日 22:00に自動で動きました。").assertIsDisplayed()
            shot("tile_result")
        } finally { currentTime = before }
    }

    @Test @Config(qualifiers = "w320dp-h640dp-night")
    fun smallScreenWithLargestTextKeepsTheMachineInView() {
        seedTestData(app, onboardingDone = false, withMacros = false)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(1f, 2f)
            ) { KikkakeTestTheme(dark = true) { KikkakeApp() } }
        }
        settle()
        // 時計を止めたままだと、スクロールのアニメーションが終わらない
        rule.mainClock.autoAdvance = true
        rule.onNodeWithText("仕掛ける").performScrollTo()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("仕掛ける").performClick()
        settle(); pass(2_000)
        rule.onNodeWithText("あと8秒").assertIsDisplayed()
        shot("try_large_type")
    }
}

// 実機（アニメーション0.5倍）で、振動が玉より遅れたことの再発防止
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
@OptIn(ExperimentalTestApi::class)
class MotionScaleTest {
    private var scale = .5f
    @get:Rule val io = SameThreadIo()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(object : MotionDurationScale { override val scaleFactor get() = scale })

    @Test fun fasterAnimationsStayInStep() = hitsAfter(ROLL / 2)
    @Test fun slowerAnimationsStayInStep() { scale = 2f; hitsAfter(ROLL * 2) }
    @Test fun noAnimationsStillMovesThePhone() { scale = 0f; hitsAfter(0) }

    private fun hitsAfter(ms: Int) {
        val vibrator = shadowOf(ApplicationProvider.getApplicationContext<Context>().getSystemService(Vibrator::class.java))
        rule.mainClock.autoAdvance = false
        rule.setContent { KikkakeTestTheme { FirstTry() } }
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithText("仕掛ける").performClick()
        fun waitUntil(ready: () -> Boolean): Long {
            repeat(1_000) { if (ready()) return rule.mainClock.currentTime; rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
            error("動かなかった")
        }
        val rolled = waitUntil { rule.onAllNodesWithText("きた！").fetchSemanticsNodes().isNotEmpty() }
        val moved = waitUntil { vibrator.pattern != null }
        waitUntil { rule.onAllNodesWithText("できた！").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(ms.toDouble(), (moved - rolled).toDouble(), 50.0)
    }
}
