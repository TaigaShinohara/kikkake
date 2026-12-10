package com.taigashinohara.kikkake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeSettingsTest {
    @Test fun brightness_restoresAutomaticMode() {
        val target = SafeSettings.brightnessToRestore(180, SafeSettings.BRIGHTNESS_MODE_AUTOMATIC)
        assertEquals(SafeSettings.Brightness(180, SafeSettings.BRIGHTNESS_MODE_AUTOMATIC), target)
    }

    @Test fun brightness_restoresManualMode() {
        assertEquals(SafeSettings.Brightness(90, SafeSettings.BRIGHTNESS_MODE_MANUAL), SafeSettings.brightnessToRestore(90, SafeSettings.BRIGHTNESS_MODE_MANUAL))
    }

    @Test fun brightness_legacyValueOnlyKeepsManual() {
        // 古い版は値だけ保存していた。モードは分からないので手動のまま値を戻す
        assertEquals(SafeSettings.Brightness(120, SafeSettings.BRIGHTNESS_MODE_MANUAL), SafeSettings.brightnessToRestore(120, -1))
    }

    @Test fun brightness_nothingSavedChangesNothing() {
        // 下げていないのに「戻す」を実行しても、自動調整を手動に固定しない
        assertNull(SafeSettings.brightnessToRestore(-1, -1))
        assertNull(SafeSettings.brightnessToRestore(300, SafeSettings.BRIGHTNESS_MODE_AUTOMATIC))
    }

    @Test fun screenKeep_extendsAndSavesCurrent() {
        assertEquals(SafeSettings.ScreenKeep(Int.MAX_VALUE, 30_000), SafeSettings.screenKeep(30_000, -1, -1))
    }

    @Test fun screenKeep_restoresSavedValue() {
        assertEquals(SafeSettings.ScreenKeep(30_000, -1), SafeSettings.screenKeep(Int.MAX_VALUE, 30_000, Int.MAX_VALUE))
    }

    @Test fun screenKeep_restoresWhenDeviceClampedValue() {
        // 端末が MAX_VALUE を30分に丸めても、延長中と分かって元に戻せる
        assertEquals(SafeSettings.ScreenKeep(60_000, -1), SafeSettings.screenKeep(1_800_000, 60_000, 1_800_000))
    }

    @Test fun screenKeep_userChangedMeanwhileStartsOver() {
        // 延長中に利用者が手で5分に変えたら、その5分を新しい基準にして延ばす
        assertEquals(SafeSettings.ScreenKeep(Int.MAX_VALUE, 300_000), SafeSettings.screenKeep(300_000, 60_000, 1_800_000))
    }

    @Test fun screenKeep_maxWithoutSavedFallsBackToDefault() {
        assertEquals(SafeSettings.ScreenKeep(SafeSettings.DEFAULT_SCREEN_TIMEOUT, -1), SafeSettings.screenKeep(Int.MAX_VALUE, -1, -1))
    }

    @Test fun screenKeep_toggleRoundTrip() {
        val on = SafeSettings.screenKeep(15_000, -1, -1)
        val off = SafeSettings.screenKeep(on.next, on.saved, on.next)
        assertEquals(15_000, off.next)
        assertEquals(-1, off.saved)
    }

    @Test fun dnd_selfChangeIsIgnoredOnlyWithinWindowAndSameDirection() {
        val t = 1_000_000L
        assertTrue(SafeSettings.isSelfCausedDndChange(t, true, t + 2_000, true))
        assertFalse(SafeSettings.isSelfCausedDndChange(t, true, t + 2_000, false))
        assertFalse(SafeSettings.isSelfCausedDndChange(t, true, t + SafeSettings.SELF_CHANGE_WINDOW_MS + 1, true))
        assertFalse(SafeSettings.isSelfCausedDndChange(0L, true, t, true))
        assertFalse(SafeSettings.isSelfCausedDndChange(t, true, t - 1, true))
    }

    @Test fun wallpaper_usesDesiredSizeOrScreen() {
        assertEquals(2160 to 2400, SafeSettings.wallpaperSize(2160, 2400, 1080, 2400))
        assertEquals(1440 to 3120, SafeSettings.wallpaperSize(0, -1, 1440, 3120))
        assertEquals(4096 to 4096, SafeSettings.wallpaperSize(9000, 9000, 1080, 2400))
    }

    @Test fun wallpaper_needsConfirmationBecauseItCannotBeRestored() {
        assertTrue(ActionType.WALLPAPER.needsActivationConfirmation)
    }
}
