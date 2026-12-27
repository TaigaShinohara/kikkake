package com.taigashinohara.kikkake

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// フィードの状態保持（見ていた位置・「仕組みを見る」の開閉）と、「今すぐ実行」の二重実行防止を確かめる
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FeedStateTest {

    @get:Rule val io = SameThreadIo()
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val target = 10
    private fun benefit(i: Int) = Templates[i].benefit

    private fun seed(withMacros: Boolean) {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        seedTestData(ctx, onboardingDone = true, withMacros = withMacros)
    }

    // フィードを target 番のカードまで送り、その「仕組みを見る」を開く
    private fun scrollAndExpand() {
        rule.onNodeWithText(benefit(0)).assertIsDisplayed()
        rule.onNode(hasScrollAction()).performScrollToIndex(target)
        rule.waitForIdle()
        rule.onNodeWithText(benefit(target)).assertIsDisplayed()
        rule.onAllNodesWithText("仕組みを見る")[0].performClick()
        rule.onNodeWithText("仕組みを閉じる").assertIsDisplayed()
    }

    private fun assertFeedRestored() {
        rule.waitForIdle()
        rule.onNodeWithText(benefit(target)).assertIsDisplayed()
        // 先頭のカードは画面外のまま（先頭へ戻っていない）
        rule.onNodeWithText(benefit(0)).assertDoesNotExist()
        rule.onNodeWithText("仕組みを閉じる").assertIsDisplayed()
    }

    @Test
    fun previewExplainsEveryTemplateWithoutSavingOrRunning() {
        seed(withMacros = false)
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val example = androidx.compose.runtime.mutableStateOf(Templates.first())
        rule.setContent {
            KikkakeTestTheme {
                val t = example.value
                androidx.compose.runtime.key(t.macroName) {
                    FeedCard(t, Templates.indexOf(t), added = false, onUse = { error("見本で追加されました") })
                }
            }
        }
        for (template in Templates) {
            rule.runOnIdle { example.value = template }
            rule.onNodeWithText("見本を動かす", substring = true).performClick()
            rule.onNodeWithText("仕組みを閉じる").assertIsDisplayed()
            rule.onNodeWithText(template.note).assertIsDisplayed()
            assertTrue(template.previewTrigger().isNotBlank())
            assertTrue(template.actions.all { it.previewAction().isNotBlank() })
            val expected = if (template.needsPersonalization) "オフで追加" else "オンで追加"
            rule.onNodeWithText(expected).assertExists()
        }
        assertTrue(MacroStore(ctx).load().isEmpty())
        assertTrue(StateStore(ctx).recentRuns().isEmpty())
        assertTrue(StateStore(ctx).bookmarks.isEmpty())
    }

    @Test
    fun exactAlarmIsOptionalEvenAlongsideOtherMissingSettings() {
        val required = androidx.compose.runtime.mutableStateOf(setOf("exact"))
        rule.setContent { KikkakeTestTheme { androidx.compose.foundation.layout.Column { TemplateSetup(required.value) } } }
        rule.onNodeWithText("時刻がずれる", substring = true).assertIsDisplayed()
        rule.onNodeWithText("必要な設定", substring = true).assertDoesNotExist()
        rule.runOnIdle { required.value = setOf("exact", "dnd") }
        rule.onNodeWithText("必要な設定　マナーモード").assertIsDisplayed()
        rule.onNodeWithText("時刻がずれる", substring = true).assertIsDisplayed()
        rule.runOnIdle { required.value = setOf("notif", "write", "monitor") }
        rule.onNodeWithText("時刻がずれる", substring = true).assertDoesNotExist()
        rule.onNodeWithText("必要な設定　通知・システム設定の変更・見守る設定").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun trialCanBeUsedOnSmallScreenWithLargestText() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        seedTestData(ctx, onboardingDone = false, withMacros = false)
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(1f, 2f)
            ) { KikkakeTestTheme { KikkakeApp() } }
        }
        rule.onNodeWithText("夜に音が鳴って困る").performScrollTo().performClick()
        rule.onNodeWithText("06:00").performScrollTo().performClick()
        rule.onNodeWithText("夜の静かモードをオンで追加").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("仕掛ける").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("ほかの例を見る").performScrollTo().performClick()
        rule.onAllNodesWithText("見本を動かす", substring = true)[0].performScrollTo().performClick()
        rule.onNodeWithText("5分待つ").performScrollTo().assertIsDisplayed()
        assertTrue(MacroStore(ctx).load().isEmpty())
    }

    @Test
    fun newWizardReturnsToFeedWhenOpenedFromFeed() {
        seed(withMacros = true)
        rule.setContent { KikkakeTestTheme { KikkakeApp() } }
        rule.onNodeWithText("＋ つくる").performClick()
        rule.onNodeWithText("いつ動かす？").assertIsDisplayed()
        rule.onNodeWithText("もどる").performClick()
        rule.onNodeWithText(benefit(0)).assertIsDisplayed()
    }

    @Test
    fun feedKeepsPositionAndExpansion_afterBookmarksRoundTrip() {
        seed(withMacros = false)
        rule.setContent { KikkakeTestTheme { KikkakeApp() } }
        scrollAndExpand()
        rule.onNodeWithText("ブックマーク").performClick()
        rule.onNodeWithText("← もどる").performClick()
        assertFeedRestored()
    }

    @Test
    fun feedKeepsPositionAndExpansion_afterMySetRoundTrip() {
        seed(withMacros = false)
        rule.setContent { KikkakeTestTheme { KikkakeApp() } }
        scrollAndExpand()
        rule.onNodeWithText("つくったもの（0件）").performClick()
        rule.onNodeWithText("← フィード").performClick()
        assertFeedRestored()
    }

    @Test
    fun feedKeepsPositionAndExpansion_afterRecreation() {
        // 回転やプロセスの作り直し（保存状態からの復元）でも残る
        seed(withMacros = false)
        val restoration = StateRestorationTester(rule)
        restoration.setContent { KikkakeTestTheme { KikkakeApp() } }
        scrollAndExpand()
        restoration.emulateSavedInstanceStateRestore()
        assertFeedRestored()
    }

    @Test
    fun testRuns_rejectsSecondStartWhileRunning() {
        val gate = CompletableDeferred<Unit>()
        val count = AtomicInteger(0)
        val id = 9_001L
        assertTrue(TestRuns.start(id) { count.incrementAndGet(); gate.await(); "ok" })
        assertFalse("実行中の二度押しは受け付けない", TestRuns.start(id) { count.incrementAndGet(); "ok" })
        assertTrue(id in TestRuns.running.value)
        gate.complete(Unit)
        rule.waitUntil(timeoutMillis = 5_000) { id !in TestRuns.running.value }
        assertEquals(1, count.get())
        // 終わったら、また試せる
        assertTrue(TestRuns.start(id) { "again" })
        rule.waitUntil(timeoutMillis = 5_000) { id !in TestRuns.running.value }
    }

    @Test
    fun tileTestButton_disabledWhileRunning() {
        seed(withMacros = true)
        val gate = CompletableDeferred<Unit>()
        // 見本マクロ「見すぎストッパー」（id=1）を実行中にしておく
        assertTrue(TestRuns.start(1L) { gate.await(); "おわったよ" })
        rule.setContent { KikkakeTestTheme { KikkakeApp() } }
        rule.onNodeWithText("つくったもの", substring = true).performClick()
        rule.onNodeWithContentDescription("「見すぎストッパー」を実行中").assertIsNotEnabled()
        // 別の自動化は押せる
        rule.onNodeWithContentDescription("「充電完了のお知らせ」を今すぐ実行").assertIsEnabled()
        gate.complete(Unit)
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodesWithText("おわったよ").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithContentDescription("「見すぎストッパー」を今すぐ実行。待ち時間を飛ばします").assertIsEnabled()
    }
}
