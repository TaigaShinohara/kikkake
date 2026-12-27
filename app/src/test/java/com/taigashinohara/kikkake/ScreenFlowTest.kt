package com.taigashinohara.kikkake

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// 実機なし検証（標準 2026-11-23）：本物のアプリ画面を JVM 上で組み立て、
// 起動直後の表示と画面遷移が壊れていないことを交付前に確かめる。
// v2.2.4 の起動時クラッシュのような「開いた瞬間に落ちる」をここで捕まえる狙い。
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenFlowTest {

    @get:Rule val io = SameThreadIo()
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun setApp(onboardingDone: Boolean, withMacros: Boolean, dayFeed: Boolean = false) {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        seedTestData(ctx, onboardingDone, withMacros, dayFeed)
        rule.setContent { KikkakeTestTheme { KikkakeApp() } }
    }

    @Test
    fun feed_dayFeedOn_showsStripAndRecommended() {
        // v2.14.0：今日のおすすめONで、ストリップとおすすめ印が出る（テスト環境にカレンダー許可は無いので曜日・時間帯の顔になる）
        setApp(onboardingDone = true, withMacros = false, dayFeed = true)
        rule.waitUntil(timeoutMillis = 8_000) {
            rule.onAllNodesWithText("今日のおすすめを上に置いたよ", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("今日のおすすめを上に置いたよ", substring = true).assertIsDisplayed()
        org.junit.Assert.assertTrue(rule.onAllNodesWithText("今日のおすすめ").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun firstLaunch_canCompareAndVibrateWithoutSavingOrRequestingPermission() {
        setApp(onboardingDone = false, withMacros = false)
        rule.onNodeWithText("夜に音が鳴って困る").assertIsDisplayed()
        rule.onNodeWithText("電池の減りが気になる").assertIsDisplayed()
        rule.onNodeWithText("動画の休憩リマインダー").assertDoesNotExist()
        rule.onNodeWithText("つくったもの", substring = true).assertDoesNotExist()
        rule.onNodeWithText("夜の静かモードをオンで追加").assertDoesNotExist()
        rule.onNodeWithText("見本を動かす", substring = true).assertDoesNotExist()
        rule.onNodeWithText("夜に音が鳴って困る").performScrollTo().performClick()
        rule.onNodeWithText("翌朝に戻す時刻").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("電池の減りが気になる").performScrollTo().performClick()
        rule.onNodeWithText("翌朝に戻す時刻").assertDoesNotExist()
        rule.onNodeWithText("電池残量が20%以下", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("必要な設定", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("仕掛ける").performScrollTo().performClick()
        rule.waitUntil(20_000) { rule.onAllNodesWithText("できた！").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("10秒たったので、スマホがふるえました。").assertIsDisplayed()
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        check(MacroStore(ctx).load().isEmpty() && !StateStore(ctx).trialDone)
        check(StateStore(ctx).recentRuns().isEmpty())
        check(org.robolectric.Shadows.shadowOf(rule.activity).lastRequestedPermission == null)
    }

    @Test
    fun trialCard_previewGoldens() {
        setApp(onboardingDone = false, withMacros = false)
        for ((label, file) in listOf(
            "夜に音が鳴って困る" to "trial_night.png",
            "電池の減りが気になる" to "trial_battery.png"
        )) {
            rule.onNodeWithText(label).performScrollTo().performClick()
            rule.waitForIdle()
            rule.onRoot().captureRoboImage(File("src/test/screenshots/$file"))
        }
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        check(MacroStore(ctx).load().isEmpty() && !StateStore(ctx).trialDone)
    }

    @Test
    fun trialCard_batteryAddsOnlyAfterConfirmation() {
        setApp(onboardingDone = false, withMacros = false)
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        rule.onNodeWithText("電池の減りが気になる").performClick()
        check(MacroStore(ctx).load().isEmpty())
        rule.onNodeWithText("電池節約をオンで追加").performScrollTo().performClick()
        rule.waitForIdle()
        val saved = MacroStore(ctx).load().single()
        check(saved.name == "電池節約" && saved.enabled && saved.triggerParam == "20%")
        check(saved.actions == Templates.first { it.macroName == saved.name }.actions)
        check(StateStore(ctx).trialDone)
    }

    @Test
    fun trialCard_nightRetainsEndTimeAcrossChoicesAndRestoration() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        seedTestData(ctx, onboardingDone = false, withMacros = false)
        val restoration = StateRestorationTester(rule)
        restoration.setContent { KikkakeTestTheme { KikkakeApp() } }
        rule.onNodeWithText("夜に音が鳴って困る").performClick()
        rule.onNodeWithText("08:00").performScrollTo().performClick()
        rule.onNodeWithText("電池の減りが気になる").performScrollTo().performClick()
        rule.onNodeWithText("夜に音が鳴って困る").performScrollTo().performClick()
        restoration.emulateSavedInstanceStateRestore()
        check(MacroStore(ctx).load().isEmpty() && !StateStore(ctx).trialDone)
        rule.onNodeWithText("夜の静かモードをオンで追加").performScrollTo().performClick()
        rule.waitForIdle()
        val saved = MacroStore(ctx).load().single()
        check(saved.name == "夜の静かモード" && saved.enabled && saved.triggerParam == "22:00")
        check(saved.actions == listOf(ActionItem(ActionType.SILENT, "08:00")))
        check(Templates.single { it.macroName == saved.name }.actions.single().param == "07:00")
    }

    @Test
    fun browseExamples_keepsTrialOpenAndInstallsNothing() {
        setApp(onboardingDone = false, withMacros = false)
        rule.onNodeWithText("電池の減りが気になる").performClick()
        rule.onNodeWithText("ほかの例を見る").performScrollTo().performClick()
        rule.onNodeWithText("動画の休憩リマインダー").assertIsDisplayed()
        rule.onAllNodesWithText("見本を動かす", substring = true).onFirst().performClick()
        rule.onNodeWithText("5分待つ").performScrollTo().assertIsDisplayed()
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithText("電池節約をオンで追加").performScrollTo().assertIsDisplayed()
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        org.junit.Assert.assertTrue(MacroStore(ctx).load().isEmpty())
        org.junit.Assert.assertFalse(StateStore(ctx).trialDone)
    }

    @Test
    fun help_openedFromFeed_returnsToFeed() {
        setApp(onboardingDone = true, withMacros = false)
        rule.onNodeWithText("使い方").performClick()
        rule.onNodeWithText("困ったときは").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("← もどる").performClick()
        rule.onNodeWithText("動画の休憩リマインダー").assertIsDisplayed()
        rule.onNodeWithText("← フィード").assertDoesNotExist()
    }

    @Test
    fun compactListKeepsActionsAndSwitchNames() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        seedTestData(ctx, onboardingDone = true, withMacros = false)
        val macros = (1L..100L).map {
            Macro(it, "時計$it", TriggerType.TIME, "22:00", listOf(ActionItem(ActionType.NOTIFICATION)), enabled = false)
        }
        MacroStore(ctx).save(macros)
        rule.setContent { KikkakeTestTheme { KikkakeApp() } }
        rule.onNodeWithText("つくったもの", substring = true).performClick()
        rule.onNodeWithText("一覧をコンパクトに").performClick()
        rule.onNodeWithText("装置を表示").assertIsDisplayed()
        rule.onAllNodesWithContentDescription("時計1").onFirst().assertIsDisplayed()
        rule.onAllNodesWithText("編集").onFirst().assertIsDisplayed()
        rule.onNode(hasScrollAction()).performScrollToIndex(100)
        rule.onNodeWithText("時計100").assertIsDisplayed()
        check(MacroStore(ctx).load() == macros)
    }

    @Test
    fun myset_showsTilesWithActions() {
        setApp(onboardingDone = true, withMacros = true)
        // v2.6.0：起動直後はフィード（ホーム）。フロートボタンからつくったものへ
        rule.onNodeWithText("つくったもの", substring = true).performClick()
        rule.onNodeWithText("見すぎストッパー", substring = true).assertIsDisplayed()
        // タイルの操作ラベル（v2.2.5 で自動縮小に差し替えた所）が描かれていること
        rule.onAllNodesWithText("今すぐ実行").onFirst().assertIsDisplayed()
        rule.onAllNodesWithText("編集").onFirst().assertIsDisplayed()
        // 削除はタイルに無い（v2.13.0で編集の中へ畳んだ）
        rule.onAllNodesWithText("削除").fetchSemanticsNodes().isEmpty()
    }

    @Test
    fun wizard_delete_livesInEditStep3() {
        setApp(onboardingDone = true, withMacros = true)
        rule.onNodeWithText("つくったもの", substring = true).performClick()
        // 1つ目のタイル（見すぎストッパー）の「編集」から入る
        rule.onAllNodesWithText("編集").onFirst().performClick()
        rule.onNodeWithText("いつ動かす？").assertIsDisplayed()
        rule.onNodeWithText("次へ").performClick()
        rule.onNodeWithText("次へ").performClick()
        // Step3に削除導線があり、押すとつくったものへ戻ってタイルが消える
        rule.onNodeWithText("この自動化を削除する").performScrollTo().performClick()
        rule.waitUntil(timeoutMillis = 5_000) { rule.onAllNodesWithText("つくったもの").fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText("見すぎストッパー").fetchSemanticsNodes().isEmpty()
    }

    @Test
    fun runButtonAnnouncesTargetAndBypassInEveryLayout() {
        val layout = androidx.compose.runtime.mutableIntStateOf(0)
        val macro = Macro(1, "夜の通知", TriggerType.TIME, "22:00",
            listOf(ActionItem(ActionType.WAIT, "5分"), ActionItem(ActionType.NOTIFICATION)),
            ConstraintType.NIGHT, enabled = false)
        rule.setContent { KikkakeTestTheme {
            MacroTile(macro, false, {}, {}, {}, justAdded = layout.intValue == 1, compact = layout.intValue == 2)
        } }
        for (mode in 0..2) {
            rule.runOnIdle { layout.intValue = mode }
            rule.onAllNodesWithContentDescription("「夜の通知」を今すぐ実行。オフでも実行します。条件と待ち時間を飛ばします")
                .onFirst().assertIsDisplayed()
        }
    }

    @Test
    fun conditionExamplesAreOnlyIllustrations() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        seedTestData(ctx, onboardingDone = true, withMacros = false)
        rule.setContent { KikkakeTestTheme {
            WizardStepForTest(3, TriggerType.TIME.name, "22:00", ConstraintType.BATTERY_ABOVE.name)
        } }
        rule.onNodeWithText("見送る").performScrollTo().performClick()
        rule.onNodeWithText("条件に合わないとゲートで止まります。").assertIsDisplayed()
        rule.onNodeWithText("条件に合う").performClick()
        rule.onNodeWithText("条件に合うと順に動きます。").assertIsDisplayed()
        rule.onNodeWithText("電池が80%以上のとき").performScrollTo().assertIsDisplayed()
        check(StateStore(ctx).recentRuns().isEmpty() && MacroStore(ctx).load().isEmpty())
    }

    @Test
    fun machineRollsThroughGateAndReturnsToRest() {
        val pulse = androidx.compose.runtime.mutableStateOf(0L)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            KikkakeTestTheme {
                Box(Modifier.testTag("machine")) {
                    Karakuri(TriggerType.TIME, "22:00",
                        listOf(ActionType.WAIT, ActionType.NOTIFICATION, ActionType.SPEAK).map { ActionItem(it) },
                        ConstraintType.NIGHT, height = 210, run = pulse.value)
                }
            }
        }
        rule.runOnIdle { pulse.value++ }
        // Android の描画を待ってから次の区間へ進む。仮想時計だけ進めると直前のフレームが残る。
        fun frame(after: Long, name: String) {
            rule.mainClock.advanceTimeBy(after)
            rule.waitForIdle()
            rule.mainClock.advanceTimeByFrame()
            rule.waitForIdle()
            rule.onNodeWithTag("machine").captureRoboImage(File("src/test/screenshots/$name.png"))
        }
        rule.mainClock.advanceTimeByFrame()
        rule.waitForIdle()
        frame(430, "gate_open")
        frame(540, "relay")
        frame(620, "rest")
    }

    @Test
    fun disabledMonitoringStillShowsRecoveryAfterReopeningAndManualSuccess() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        seedTestData(app, onboardingDone = true, withMacros = false)
        val macro = Macro(101, "電池の記録", TriggerType.BATTERY_LOW, "20%", listOf(ActionItem(ActionType.MEMO_SAVE, "動作確認")))
        MacroStore(app).save(listOf(macro))
        StateStore(app).recordRun(macro.name, "ok", "手動で記録", true, macro.id)
        StateStore(app).recordRun(macro.name, "ok", "別の記録", false, macro.id + 1)
        MemoLog.append(app, "以前に書いた電池のメモ")
        rule.setContent { KikkakeTestTheme { KikkakeApp() } }
        rule.onNodeWithText("つくったもの", substring = true).performClick()
        rule.onNodeWithText("要設定").assertIsDisplayed()
        rule.onNodeWithText("電池の変化を検出できません", substring = true).assertIsDisplayed()
        rule.onNodeWithText("見守りを開始").assertIsDisplayed()
        rule.onNodeWithText("今すぐ実行").assertIsDisplayed()
        rule.onNodeWithText("実行履歴").performScrollTo().performClick()
        rule.onNodeWithText("電池の記録の履歴").assertIsDisplayed()
        rule.onNodeWithText("該当する記録はありません。").assertDoesNotExist()
        rule.onNodeWithText("閉じる").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("電池の記録の履歴").assertDoesNotExist()
        check(MemoLog.recent(app).any { it.contains("以前に書いた電池のメモ") })
        rule.onNodeWithText("メモを見る").performScrollTo().assertIsDisplayed().performClick()
        rule.onNodeWithText("保存したメモ").assertIsDisplayed()
        rule.waitUntil(5000) { rule.onAllNodesWithText("読み込み中…").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("以前に書いた電池のメモ", substring = true).assertIsDisplayed()
        rule.onNodeWithText("閉じる").performClick()
        rule.onNodeWithText("見守りを開始").assertIsDisplayed()
        check(!StateStore(app).deviceMonitoringEnabled)
    }

    @Test
    fun manualEffectsAndMonitoringAreVisibleAndActionable() {
        val macro = Macro(102, "見すぎストッパー", TriggerType.APP_LAUNCH, "com.google.android.youtube",
            listOf(ActionItem(ActionType.WAIT, "5分"), ActionItem(ActionType.VIBRATE), ActionItem(ActionType.SPEAK, "非公開の文章")))
        var started = false
        rule.setContent { KikkakeTestTheme {
            MacroTile(macro, false, {}, {}, {}, justAdded = true, missing = setOf("monitor"), onResolve = { started = true })
        } }
        rule.onNodeWithText("振動 → 声で読み上げ", substring = true).assertIsDisplayed()
        rule.onNodeWithText("非公開の文章", substring = true).assertDoesNotExist()
        rule.onRoot().captureRoboImage(File("src/test/screenshots/manual_effects.png"))
        rule.onNodeWithText("見守りを開始").performClick()
        check(started)
    }

    @Test
    fun activeNightHasUndoAndExactAlarmsAreOptional() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        seedTestData(app, onboardingDone = true, withMacros = false)
        val macro = Macro(103, "夜の静かモード", TriggerType.TIME, "22:00", listOf(ActionItem(ActionType.SILENT, "07:00")))
        val audio = app.getSystemService(android.media.AudioManager::class.java)
        org.robolectric.Shadows.shadowOf(app.getSystemService(android.app.NotificationManager::class.java))
            .setNotificationPolicyAccessGranted(true)
        audio.ringerMode = android.media.AudioManager.RINGER_MODE_VIBRATE
        MacroStore(app).save(listOf(macro))
        check(SettingUndo(app).change(macro, macro.actions.single(), true, java.time.LocalDateTime.of(2030, 5, 1, 23, 5)) == null)
        val before = currentTime
        currentTime = { java.time.ZonedDateTime.parse("2030-05-01T23:05:00+09:00[Asia/Tokyo]") }
        try { rule.setContent { KikkakeTestTheme { KikkakeApp() } }
        rule.onNodeWithText("つくったもの", substring = true).performClick()
        rule.onNodeWithText("要設定").assertDoesNotExist()
        rule.onNodeWithText("5/2 07:00に戻す", substring = true).assertIsDisplayed()
        rule.onRoot().captureRoboImage(File("src/test/screenshots/night_restore.png"))
        rule.onNodeWithText("今すぐ元に戻す").performClick()
        // 端末設定の変更のあと、IO側で記録を消してから画面に反映される。
        rule.waitUntil(timeoutMillis = 5_000) {
            audio.ringerMode == android.media.AudioManager.RINGER_MODE_VIBRATE &&
                rule.onAllNodesWithText("今すぐ元に戻す").fetchSemanticsNodes().isEmpty()
        }
        check(SettingUndo(app).entries().none { it.owner == macro.id })
        rule.onNodeWithText("今すぐ元に戻す").assertDoesNotExist()
        } finally { currentTime = before }
    }

    @Test
    fun myset_golden() {
        setApp(onboardingDone = true, withMacros = true)
        rule.onNodeWithText("つくったもの", substring = true).performClick()
        rule.onNodeWithText("見すぎストッパー", substring = true).assertIsDisplayed()
        rule.onRoot().captureRoboImage(File("src/test/screenshots/myset.png"))
    }

    @Test
    fun wizard_reachesStep3WithConstraintChips() {
        setApp(onboardingDone = true, withMacros = false)
        // 「＋ つくる」はつくったもの側にある
        rule.onNodeWithText("つくったもの", substring = true).performClick()
        rule.onNodeWithText("＋ つくる").performClick()
        rule.onNodeWithText("いつ動かす？").assertIsDisplayed()
        rule.onAllNodesWithText("時刻", substring = true).onFirst().performClick()
        rule.onNodeWithText("次へ").performClick()
        rule.onNodeWithText("次へ").performClick()
        rule.onNodeWithText("名前と条件").performScrollTo().assertIsDisplayed()
        // 作り替えた画面の要：長い条件チップが並んでいること（縦崩れはスクショ側で見る）
        rule.onNodeWithText("電池残量の下限を指定").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun wizardRetainsOrderedActionsAndParametersWhenRestored() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        seedTestData(ctx, onboardingDone = true, withMacros = false)
        val actions = listOf(ActionItem(ActionType.NOTIFICATION, "前半"), ActionItem(ActionType.WAIT, "10秒"),
            ActionItem(ActionType.NOTIFICATION, "後半"))
        MacroStore(ctx).save(listOf(Macro(4, "順序確認", TriggerType.TIME, "22:00", actions, enabled = false)))
        val restoration = StateRestorationTester(rule)
        restoration.setContent { KikkakeTestTheme { KikkakeApp() } }
        rule.onNodeWithText("つくったもの", substring = true).performClick()
        rule.onNodeWithText("編集").performClick()
        rule.onNodeWithText("次へ").performClick()
        rule.onNodeWithText("前半").performTextReplacement("開始")
        restoration.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("開始").assertIsDisplayed()
        rule.onNodeWithText("次へ").performClick()
        rule.onNodeWithText("保存する").performClick()
        org.junit.Assert.assertEquals(listOf(actions[0].copy(param = "開始"), actions[1], actions[2]),
            MacroStore(ctx).load().single().actions)
    }

    @Test
    fun feedCard_expand_showsFlow() {
        // v2.8.0：仕組み（フローのチップ列）は畳まれていて、タップで開く
        setApp(onboardingDone = true, withMacros = false)
        rule.onNodeWithText("YouTubeを開いたら").assertDoesNotExist()
        rule.onAllNodesWithText("仕組みを見る", substring = true)[0].performClick()
        rule.onNodeWithText("YouTubeを開いたら").assertIsDisplayed()
    }

    @Test
    fun bookmark_saveAndReview() {
        // v2.8.0：カードのしおりマークで保存し、ブックマーク画面で見返せる（v2.13.3で絵文字から描画マークへ）
        setApp(onboardingDone = true, withMacros = false)
        rule.onAllNodesWithContentDescription("ブックマーク")[0].performClick()
        rule.onNodeWithText("ブックマーク", substring = true).performClick()
        rule.onNodeWithText("動画の休憩リマインダー").assertIsDisplayed()
        rule.onNodeWithText("1件").assertIsDisplayed()
    }

    @Test
    fun myset_customize_absorbsSettings() {
        // v2.12.0：設定関連はカスタマイズ画面へ集約。つくったものには置かない
        setApp(onboardingDone = true, withMacros = true)
        rule.onNodeWithText("つくったもの", substring = true).performClick()
        rule.onNodeWithText("設定").assertIsDisplayed()
        rule.onNodeWithText("その他の設定").assertDoesNotExist()
        rule.onNodeWithText("設定").performClick()
        rule.onNodeWithText("画面を閉じても見守る").assertIsDisplayed()
        rule.onNodeWithText("ふだんは使わなくて大丈夫", substring = true).assertIsDisplayed()
        rule.onNodeWithText("AIに聞く").assertIsDisplayed()
        rule.onNodeWithText("データの管理").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("書き出し").assertIsDisplayed()
        rule.onNodeWithText("読み込み").assertIsDisplayed()
    }

    @Test
    fun myset_bookmarks_reachable() {
        // v2.12.0：ブックマークへつくったものからも行ける
        setApp(onboardingDone = true, withMacros = true)
        rule.onNodeWithText("つくったもの", substring = true).performClick()
        rule.onNodeWithText("ブックマーク", substring = true).performClick()
        rule.onNodeWithText("まだブックマークがないよ", substring = true).assertIsDisplayed()
    }

    @Test
    fun feed_useTemplate_addsMacroToMySet() {
        setApp(onboardingDone = true, withMacros = true)
        // v2.6.0：起動直後がフィード（ホーム）そのもの
        rule.onNodeWithText("動画の休憩リマインダー").assertIsDisplayed()
        // フィード側も LazyColumn：画面外カードのボタンは bounds 0 で押せないため、先にカードを画面内へ
        // （v2.13.0で案内文の常時表示を廃止したため、項目 index＝テンプレ index。22時に静かに は 2）
        rule.onNode(hasScrollAction()).performScrollToIndex(2)
        // 先頭2件は投入済みマクロと同名なので「追加済み」。次の例は22時に静かに。
        rule.onAllNodesWithText("オンで追加").onFirst().performClick()
        // 追加の保存か、許可ガイドの表示のどちらかが起きるまで待つ（ガイドは少し遅れて出ることがある）
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodesWithText("閉じる").fetchSemanticsNodes().isNotEmpty() ||
                MacroStore(ctx).load().any { it.name == "夜の静かモード" }
        }
        // 許可ガイドが出ている環境では閉じてから、ホームにタイルが出たことを見る
        if (rule.onAllNodesWithText("閉じる").fetchSemanticsNodes().isNotEmpty()) {
            rule.onNodeWithText("閉じる").performClick()
        }
        // 部分一致だとスナックバーの文言（追加したよ！「夜の静かモード」）にも当たるため完全一致で探す
        rule.onNodeWithText("夜の静かモード").performScrollTo().assertIsDisplayed()
        val saved = MacroStore(ctx).load().single { it.name == "夜の静かモード" }
        check(saved.enabled && saved.actions == listOf(ActionItem(ActionType.SILENT, "07:00")))
    }

    @Test
    fun wizardSaveOfCommandAsksBeforeKeepingIt() {
        setApp(onboardingDone = true, withMacros = false)
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        rule.onNodeWithText("つくったもの", substring = true).performClick()
        rule.onNodeWithText("＋ つくる").performClick()
        rule.onNodeWithText("次へ").performClick()
        rule.onNodeWithText("外す").performScrollTo().performClick()
        rule.onNodeWithText("上級者向け（タップで開く）").performScrollTo().performClick()
        rule.onNodeWithText("コマンド実行", substring = true).performScrollTo().performClick()
        rule.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("echo hi")
        rule.onNodeWithText("次へ").performClick()
        rule.onNodeWithText("保存する").performClick()
        rule.onNodeWithText("この動作を保存しますか？").assertIsDisplayed()
        rule.onNodeWithText("やめる").performClick()
        org.junit.Assert.assertTrue(MacroStore(ctx).load().isEmpty())
        rule.onNodeWithText("保存する").assertIsDisplayed()
        rule.onNodeWithText("保存する").performClick()
        rule.onNodeWithText("確認して保存").performClick()
        val saved = MacroStore(ctx).load().single()
        org.junit.Assert.assertTrue(saved.enabled)
        org.junit.Assert.assertTrue(saved.actions.any { it.type == ActionType.COMMAND_RUN && it.param == "echo hi" })
    }
}
