package com.taigashinohara.kikkake

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// 最大級の文字サイズ（fontScale 2.0）でも、見出し・ボタン・タイルの文字が切れないことの回帰検知。
// 1.3 倍は LargeFontScreenshotTest が受け持つ。ここは画面遷移が要るつくったものも含めて撮る
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExtraLargeFontScreenshotTest {

    @get:Rule val io = SameThreadIo()
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun setApp(withMacros: Boolean, bookmarks: Set<String> = emptySet()) {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        seedTestData(ctx, onboardingDone = true, withMacros = withMacros)
        if (bookmarks.isNotEmpty()) StateStore(ctx).bookmarks = bookmarks
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2.0f)) {
                KikkakeTestTheme { KikkakeApp() }
            }
        }
    }

    private fun shot(name: String) = rule.onRoot().captureRoboImage(File("src/test/screenshots/$name"))

    @Test
    fun feed_xl() {
        setApp(withMacros = true, bookmarks = setOf(Templates[0].macroName, Templates[2].macroName))
        shot("launch_feed_xl.png")
    }

    @Test
    fun myset_xl() {
        setApp(withMacros = true)
        rule.onNodeWithText("つくったもの", substring = true).performClick()
        rule.waitForIdle()
        shot("myset_xl.png")
    }

    @Test
    fun bookmarks_xl() {
        setApp(withMacros = true, bookmarks = setOf(Templates[0].macroName, Templates[2].macroName))
        rule.onNodeWithText("ブックマーク", substring = true).performClick()
        rule.waitForIdle()
        shot("bookmarks_xl.png")
    }
}
