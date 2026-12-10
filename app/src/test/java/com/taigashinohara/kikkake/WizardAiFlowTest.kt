package com.taigashinohara.kikkake

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// ウィザード・AIキー設定の「黙って消えない」を、本物の画面で確かめる（実機なし）
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WizardAiFlowTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private fun openNewWizard(restoration: StateRestorationTester? = null) {
        seedTestData(ctx, onboardingDone = true, withMacros = false)
        if (restoration != null) restoration.setContent { KikkakeTestTheme { KikkakeApp() } }
        else rule.setContent { KikkakeTestTheme { KikkakeApp() } }
        rule.onNodeWithText("マイセット", substring = true).performClick()
        rule.onNodeWithText("＋ つくる").performClick()
        rule.onNodeWithText("いつ動かす？").assertIsDisplayed()
    }

    @Test
    fun back_withoutChanges_leavesQuietly() {
        openNewWizard()
        rule.onNodeWithText("もどる").performClick()
        rule.onNodeWithText("＋ つくる").assertIsDisplayed()
    }

    @Test
    fun back_withChanges_asksAndContinueKeepsInput() {
        openNewWizard()
        rule.onNodeWithText("次へ").performClick()
        rule.onNodeWithText("次へ").performClick()
        rule.onNodeWithText("名前と条件").performScrollTo()
        rule.onNode(hasSetTextAction()).performTextReplacement("夜のしたく")
        rule.onNodeWithText("もどる").performClick() // 3段目→2段目
        rule.onNodeWithText("もどる").performClick() // 2段目→1段目
        rule.activity.onBackPressedDispatcher.onBackPressed() // 1段目で戻る（システムの戻る）
        rule.waitForIdle()
        rule.onNodeWithText("入力した内容をどうしますか？").assertIsDisplayed()
        rule.onNodeWithText("続ける").performClick()
        rule.onNodeWithText("いつ動かす？").assertIsDisplayed()
        rule.onNodeWithText("次へ").performClick()
        rule.onNodeWithText("次へ").performClick()
        rule.onNodeWithText("夜のしたく").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun back_withChanges_saveFromDialogKeepsMacro() {
        openNewWizard()
        rule.onNodeWithText("次へ").performClick()
        rule.onNodeWithText("次へ").performClick()
        rule.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("保存して戻る")
        rule.onNodeWithText("もどる").performClick()
        rule.onNodeWithText("もどる").performClick()
        rule.onNodeWithText("もどる").performClick()
        rule.onNodeWithText("保存する").performClick()
        assertEquals("保存して戻る", MacroStore(ctx).load().single().name)
    }

    @Test
    fun back_withChanges_discardDropsInput() {
        openNewWizard()
        rule.onNodeWithText("次へ").performClick()
        rule.onNodeWithText("次へ").performClick()
        rule.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("捨てる")
        rule.onNodeWithText("もどる").performClick()
        rule.onNodeWithText("もどる").performClick()
        rule.onNodeWithText("もどる").performClick()
        rule.onNodeWithText("破棄する").performClick()
        rule.onNodeWithText("＋ つくる").assertIsDisplayed()
        assertTrue(MacroStore(ctx).load().isEmpty())
    }

    @Test
    fun leaveDialog_survivesRotation() {
        val restoration = StateRestorationTester(rule)
        openNewWizard(restoration)
        rule.onNodeWithText("次へ").performClick()
        rule.onNodeWithText("次へ").performClick()
        rule.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("回転")
        rule.onNodeWithText("もどる").performClick()
        rule.onNodeWithText("もどる").performClick()
        rule.onNodeWithText("もどる").performClick()
        restoration.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("入力した内容をどうしますか？").assertIsDisplayed()
    }

    @Test
    fun appPicker_roundTrip_keepsDraftRequestText() {
        // 端末AIが使える、と期限内でキャッシュ済みにしておく（ML Kit は呼ばない）
        seedTestData(ctx, onboardingDone = true, withMacros = false)
        StateStore(ctx).apply {
            onDeviceAiStatus = OnDeviceStatus.AVAILABLE.name
            onDeviceAiCheckedAt = System.currentTimeMillis()
        }
        rule.setContent { KikkakeTestTheme { KikkakeApp() } }
        rule.onNodeWithText("マイセット", substring = true).performClick()
        rule.onNodeWithText("＋ つくる").performClick()
        rule.onNodeWithText("ことばで作る").assertIsDisplayed()
        rule.onNodeWithText("例：22時にマナーモードにして画面を暗く").performTextInput("朝7時に天気を教えて")
        rule.onNodeWithText("📱 アプリを開いたら").performScrollTo().performClick()
        rule.onNodeWithText("アプリを選ぶ（必須）").performScrollTo().performClick()
        rule.onNodeWithText("どのアプリを開いたら？").assertIsDisplayed()
        rule.onNodeWithText("← もどる").performClick()
        // スクロール位置も保たれている（スクロールし直さなくても、選んだきっかけの欄が見えている）
        rule.onNodeWithText("アプリを選ぶ（必須）").assertIsDisplayed()
        // 「ことばで作る」の入力も残っている
        rule.onNodeWithText("朝7時に天気を教えて").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun importDialog_keepsPastedTextOnRotation() {
        seedTestData(ctx, onboardingDone = true, withMacros = true)
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalInlineDialogs provides true) { KikkakeTestTheme { KikkakeApp() } }
        }
        rule.onNodeWithText("マイセット", substring = true).performClick()
        rule.onNodeWithText("カスタマイズ").performClick()
        rule.onNodeWithText("読み込み").performScrollTo().performClick()
        rule.onNodeWithText("自動化を読み込む").assertIsDisplayed()
        rule.onNode(hasSetTextAction()).performTextInput("[貼り付け途中]")
        restoration.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("自動化を読み込む").assertIsDisplayed()
        rule.onNodeWithText("[貼り付け途中]").assertIsDisplayed()
    }

    @Test
    fun aiKeyDialog_showsSuffix_blankSaveDisabled_deleteNeedsConfirm() {
        var deleted = 0
        var saved: String? = null
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalInlineDialogs provides true) {
                AiKeySettingsDialog(status = ApiKeyStatus.Saved("wxyz"), saving = false, error = null,
                    onSave = { saved = it }, onDelete = { deleted++ }, onDismiss = {})
            }
        }
        rule.onNodeWithText("いまのキー：設定済み（末尾 wxyz）").assertIsDisplayed()
        rule.onNodeWithText("保存する").assertIsNotEnabled() // 空欄では保存できない＝消えない
        rule.onNodeWithText("キーを削除…").performClick()
        rule.onNodeWithText("APIキーを削除しますか？").assertIsDisplayed()
        rule.onNodeWithText("やめる").performClick()
        assertEquals(0, deleted)
        rule.onNodeWithText("キーを削除…").performClick()
        rule.onNodeWithText("削除する").performClick()
        assertEquals(1, deleted)
        rule.onNode(hasSetTextAction()).performTextInput(" AIzaNEW ")
        rule.onNodeWithText("保存する").assertIsEnabled().performClick()
        assertEquals("AIzaNEW", saved)
    }

    @Test
    fun aiKeyDialog_unreadableKeyAsksForReentry() {
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalInlineDialogs provides true) {
                AiKeySettingsDialog(status = ApiKeyStatus.Unreadable, saving = false, error = null, onSave = {}, onDelete = {}, onDismiss = {})
            }
        }
        rule.onNodeWithText("もう一度入力してください", substring = true).assertIsDisplayed()
    }
}
