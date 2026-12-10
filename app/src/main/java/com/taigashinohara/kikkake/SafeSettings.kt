package com.taigashinohara.kikkake

// 端末設定を変える動作の「戻せること」を決める純ロジック。Android API に触れないので単体テストできる
object SafeSettings {
    // Settings.System.SCREEN_BRIGHTNESS_MODE の値（Android の定数と同じ）
    const val BRIGHTNESS_MODE_MANUAL = 0
    const val BRIGHTNESS_MODE_AUTOMATIC = 1
    const val DIMMED_BRIGHTNESS = 30
    const val DEFAULT_SCREEN_TIMEOUT = 120_000

    data class Brightness(val value: Int, val mode: Int)

    // 戻す先。保存が無ければ null（何も変えない。手動に固定して自動調整を壊さない）
    // 古い版で値だけ保存されていた場合は、モード不明なので手動のまま値だけ戻す
    fun brightnessToRestore(savedValue: Int, savedMode: Int): Brightness? {
        if (savedValue !in 0..255) return null
        val mode = if (savedMode == BRIGHTNESS_MODE_AUTOMATIC) BRIGHTNESS_MODE_AUTOMATIC else BRIGHTNESS_MODE_MANUAL
        return Brightness(savedValue, mode)
    }

    data class ScreenKeep(val next: Int, val saved: Int)

    // 「画面を消さない」の切替。saved>0 は自分が延ばしている最中で、applied は延ばしたときに実際に入った値。
    // 端末が Int.MAX_VALUE を丸めることがあるため、MAX_VALUE だけでなく実際に入った値でも「延長中」と判断する。
    // 戻したあとは saved を -1 にして、次は延ばす側に回る
    fun screenKeep(current: Int, saved: Int, applied: Int): ScreenKeep {
        val keeping = current == Int.MAX_VALUE || (saved > 0 && applied > 0 && current == applied)
        return if (keeping) {
            ScreenKeep(next = saved.takeIf { it in 1 until Int.MAX_VALUE } ?: DEFAULT_SCREEN_TIMEOUT, saved = -1)
        } else {
            ScreenKeep(next = Int.MAX_VALUE, saved = current.takeIf { it in 1 until Int.MAX_VALUE } ?: DEFAULT_SCREEN_TIMEOUT)
        }
    }

    // 自分が切り替えた集中モードの変化で、集中モードのきっかけを発火させない（ON→OFF→ON… の自己ループ防止）
    const val SELF_CHANGE_WINDOW_MS = 15_000L
    fun isSelfCausedDndChange(selfSetAt: Long, selfSetOn: Boolean, now: Long, observedOn: Boolean): Boolean =
        selfSetAt > 0 && now - selfSetAt in 0..SELF_CHANGE_WINDOW_MS && selfSetOn == observedOn

    // 壁紙の大きさ。ランチャーの希望サイズ（<=0 は不明）が無ければ画面サイズ。極端な値は抑える
    fun wallpaperSize(desiredWidth: Int, desiredHeight: Int, screenWidth: Int, screenHeight: Int): Pair<Int, Int> {
        val w = (if (desiredWidth > 0) desiredWidth else screenWidth).coerceIn(1, 4096)
        val h = (if (desiredHeight > 0) desiredHeight else screenHeight).coerceIn(1, 4096)
        return w to h
    }
}
