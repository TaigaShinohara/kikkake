package com.taigashinohara.kikkake

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// 実機なし検証（標準 2026-11-23）：主要画面の見た目を JVM 上で描いてゴールデン画像と照合する。
// 記録: ./run-tests.sh record ／ 照合: ./run-tests.sh（既定）
// カバー範囲＝起動直後の画面（フィード）／初回の試し置きカード／作り替えた画面（ウィザード）。
// Paparazzi は Robolectric の android.os.Build と layoutlib の内包クラス差で落ちるため、
// Robolectric 上でそのまま撮れる Roborazzi を使う（QRいっき読み等と同方式）。
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class ScreenshotTest {

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        val dir = File("src/test/screenshots")
        dir.mkdirs()
        captureRoboImage(file = File(dir, name)) {
            KikkakeTestTheme(dark = dark) { content() }
        }
    }

    @Test
    fun launch_feed() {
        seedTestData(RuntimeEnvironment.getApplication(), onboardingDone = true, withMacros = true)
        shot("launch_feed.png") { KikkakeApp() }
    }

    @Test
    fun bookmarks_screen() {
        val app = RuntimeEnvironment.getApplication()
        seedTestData(app, onboardingDone = true, withMacros = true)
        StateStore(app).bookmarks = setOf(Templates[0].macroName, Templates[2].macroName)
        shot("bookmarks.png") { BookmarksScreen(macros = MacroStore(app).load(), bookmarks = StateStore(app).bookmarks, onUse = {}, onToggleBookmark = {}, onBack = {}) }
    }

    @Test
    fun launch_feed_withTrialCard() {
        seedTestData(RuntimeEnvironment.getApplication(), onboardingDone = false, withMacros = false)
        shot("launch_feed_trial.png") { KikkakeApp() }
    }

    @Test
    fun launch_feed_dark() {
        seedTestData(RuntimeEnvironment.getApplication(), onboardingDone = true, withMacros = true)
        shot("launch_feed_dark.png", dark = true) { KikkakeApp() }
    }

    @Test
    fun launch_feed_trial_dark() {
        seedTestData(RuntimeEnvironment.getApplication(), onboardingDone = false, withMacros = false)
        shot("launch_feed_trial_dark.png", dark = true) { KikkakeApp() }
    }

    @Test
    fun help_and_settings() {
        shot("help.png") { HelpScreen(onBack = {}) }
        shot("customize.png") {
            CustomizeScreen(aiKeySet = false, onBack = {}, onOpenAiSettings = {}, onExport = {}, onOpenImport = {})
        }
    }

    @Test
    fun wizard_step1_timeTrigger() {
        shot("wizard_step1.png") { WizardStepForTest(1, TriggerType.TIME.name, "22:00", ConstraintType.NONE.name) }
    }

    @Test
    fun wizard_step2_actions() {
        shot("wizard_step2.png") { WizardStepForTest(2, TriggerType.TIME.name, "22:00", ConstraintType.NONE.name) }
    }

    @Test
    fun wizard_step3_batteryConstraint() {
        shot("wizard_step3.png") { WizardStepForTest(3, TriggerType.TIME.name, "22:00", ConstraintType.BATTERY_ABOVE.name) }
    }

    @Test
    fun wizard_step1_bluetoothWithoutPermission() {
        // 許可が無いときは、その場で「許可して機器を出す」を出す（権限の見直し）
        shot("wizard_step1_bt.png") { WizardStepForTest(1, TriggerType.BLUETOOTH.name, "", ConstraintType.NONE.name) }
    }

    @Test
    fun permRows_runtimeAndSpecial() {
        val macro = Macro(1L, "テスト", TriggerType.BLUETOOTH, "", listOf(ActionItem(ActionType.CALENDAR_ADD, "予定"), ActionItem(ActionType.DND_ON)))
        shot("perm_rows.png") {
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.padding(16.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)
            ) { MissingPermRows(listOf(macro), 0) }
        }
    }

    @Test
    fun feed_firstCards() {
        val app = RuntimeEnvironment.getApplication()
        seedTestData(app, onboardingDone = true, withMacros = true)
        val macros = MacroStore(app).load()
        shot("feed_first.png") { FeedScreen(macros = macros, onUse = {}, onOpenMySet = {}) }
    }

    @Test fun partsAndMachines() {
        shot("parts.png") {
            Column(Modifier.background(Palette.CardWhite).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Part.values().toList().chunked(9).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { PartIcon(it, size = 26) } }
                }
                Karakuri(TriggerType.CHARGING_START, "", listOf(ActionItem(ActionType.FLASHLIGHT)), ConstraintType.NONE)
                Karakuri(TriggerType.CHARGING_DONE, "", listOf(ActionItem(ActionType.CAMERA_OPEN)), ConstraintType.NONE)
                Karakuri(TriggerType.NFC, "", listOf(ActionType.WAIT, ActionType.AI_ASK, ActionType.VIBRATE,
                    ActionType.NOTIFICATION).map { ActionItem(it) }, ConstraintType.NIGHT)
            }
        }
    }

    @Test @Config(qualifiers = "w320dp-h640dp")
    fun smallLargeType() {
        shot("trial_large_type.png") {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                FeedScreen(macros = emptyList(), onUse = {}, onOpenMySet = {}, showTrial = true, showExamples = false)
            }
        }
    }

    @Test @Config(qualifiers = "w800dp-h360dp-land")
    fun landscape() {
        shot("wizard_landscape.png", dark = true) {
            WizardStepForTest(3, TriggerType.TIME.name, "22:00", ConstraintType.NIGHT.name)
        }
    }

    @Test @Config(qualifiers = "w800dp-h1100dp")
    fun tablet() {
        shot("tablet_dark.png", dark = true) {
            WizardStepForTest(2, TriggerType.TIME.name, "22:00", ConstraintType.NONE.name)
        }
    }

    @Test @Config(qualifiers = "w411dp-h891dp-night")
    fun systemSurfacesAndHistory() {
        val app = RuntimeEnvironment.getApplication()
        StateStore(app).widgetText = "次の予定は午後3時。資料と筆記用具を忘れずに。"
        shot("widget_and_history.png", dark = true) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AndroidView(factory = { context ->
                        android.widget.ImageView(context).apply { setImageResource(R.mipmap.ic_launcher) }
                    }, modifier = Modifier.size(64.dp))
                    Image(painterResource(R.drawable.ic_launcher_monochrome), null, Modifier.size(64.dp))
                    Image(painterResource(R.drawable.ic_stat_kikkake), null, Modifier.size(24.dp))
                }
                AndroidView(factory = { context ->
                    KikkakeWidgetProvider.buildViews(context).apply(context, android.widget.FrameLayout(context))
                }, modifier = Modifier.size(240.dp, 120.dp))
                RunLogSection(listOf("ok", "ready", "wait", "skip", "partial", "failed").map {
                    RunEntry("夕方の支度", 0L, it, if (it == "failed") "通知が許可されていません" else "", manual = it == "ok")
                })
            }
        }
    }

    @Test fun workshopAtNight() {
        shot("workshop.png", dark = true) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ActionType.VIBRATE, ActionType.BRIGHTNESS_DOWN, ActionType.MUSIC_PLAY,
                    ActionType.SMS_COMPOSE, ActionType.AI_ASK).forEach {
                    Karakuri(TriggerType.TIME, "21:30", listOf(ActionItem(it)), ConstraintType.NIGHT)
                }
            }
        }
    }
}
