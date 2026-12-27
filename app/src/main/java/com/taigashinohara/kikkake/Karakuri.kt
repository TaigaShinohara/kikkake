package com.taigashinohara.kikkake

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.abs
import androidx.compose.ui.graphics.Brush

private val Pine = Color(0xFF123F36)
private val Coral = Color(0xFFE64830)
private val Honey = Color(0xFFFFB629)
private val Cream = Color(0xFFFFF7DB)

@Composable
internal fun SlopeMark(modifier: Modifier = Modifier) {
    Canvas(modifier.size(36.dp)) {
        val u = size.width / 36f
        withTransform({ scale(u, u, Offset.Zero) }) {
            drawPath(Path().apply { moveTo(4f,34f); lineTo(16f,16f); lineTo(28f,34f); close() }, Honey)
            drawLine(Palette.Ink, Offset(3f,14f), Offset(33f,23f), 4f, StrokeCap.Round)
            drawCircle(Coral, 6f, Offset(11f,7f))
        }
    }
}

internal enum class Mechanism { HORN, MOON, BELL, LAMP, TIMER, CAMERA, ROBOT, MOTOR, DIAL, PLAYER, LETTER, DRUM, EMPTY }

internal fun ActionType.mechanism() = when (this) {
    ActionType.SILENT, ActionType.DND_ON -> Mechanism.MOON
    ActionType.SPEAK, ActionType.RING -> Mechanism.HORN
    ActionType.NOTIFICATION, ActionType.SILENT_OFF -> Mechanism.BELL
    ActionType.FLASHLIGHT, ActionType.SCREEN_KEEP -> Mechanism.LAMP
    ActionType.CAMERA_OPEN -> Mechanism.CAMERA
    ActionType.AI_ASK -> Mechanism.ROBOT
    ActionType.WAIT -> Mechanism.TIMER
    ActionType.BRIGHTNESS_UP, ActionType.BRIGHTNESS_DOWN, ActionType.VOLUME_UP, ActionType.VOLUME_DOWN -> Mechanism.DIAL
    ActionType.VIBRATE -> Mechanism.MOTOR
    ActionType.MEDIA_PLAY_PAUSE, ActionType.MEDIA_NEXT, ActionType.MUSIC_PLAY, ActionType.PLAYLIST_PLAY -> Mechanism.PLAYER
    ActionType.SMS_COMPOSE, ActionType.SHARE_TEXT -> Mechanism.LETTER
    else -> Mechanism.DRUM
}

internal fun TriggerType.chargePercent(param: String): Int? =
    if (this == TriggerType.BATTERY_LOW || this == TriggerType.BATTERY_RISES)
        param.removeSuffix("%").toIntOrNull()?.coerceIn(0, 100) else null

// 画面のリフレッシュレートに依存しない一巡。移動、打撃、次の玉の補充を分離する。
internal const val ROLL = 760
private const val RELAY = 155
private const val STRIKE = 240
private const val REFILL = 150
internal const val DISPLAY_PARTS = 3
internal fun cycleMs(count: Int) = ROLL + (count.coerceIn(1, DISPLAY_PARTS) - 1) * RELAY + STRIKE + REFILL
private fun Float.unit() = coerceIn(0f, 1f)
internal fun strokeAt(ms: Float, index: Int): Float {
    val elapsed = (ms - ROLL - index * RELAY) / STRIKE
    if (elapsed <= 0f || elapsed >= 1f) return 0f
    return (sin(PI * elapsed) * (1f - elapsed) * 1.65).toFloat()
}

// 玉がいまどこにいるか。絵の下の言葉を同じ順で光らせる（-1 静止、0 きっかけ、1 条件、2以降 やること）
internal fun stageAt(ms: Float, blocked: Boolean, gated: Boolean, count: Int): Int = when {
    ms <= 0f -> -1
    ms < ROLL * .28f || (ms < ROLL && !gated) -> 0
    ms < ROLL || blocked -> 1
    else -> 2 + ((ms - ROLL) / RELAY).toInt().coerceAtMost(count.coerceIn(1, DISPLAY_PARTS) - 1)
}

// 条件が合わない例ではゲートで跳ね返り、装置には届かない。
internal fun marbleTravel(ms: Float, blocked: Boolean): Float {
    val t = (ms / ROLL).unit()
    if (!blocked) return t * (.38f + .62f * t)
    val approach = (t / .53f).unit()
    val bounce = ((t - .53f) / .47f).unit()
    return .347f * approach * approach - .086f * abs(sin(bounce * 2f * PI)).toFloat() * (1f - bounce)
}

private val settle = CubicBezierEasing(.22f, 1f, .36f, 1f)
private fun ramp(y: Float) = Path().apply {
    moveTo(43f, 57f + y)
    lineTo(178f, 85f + y)
    cubicTo(212f, 92f + y, 213f, 109f + y, 179f, 116f + y)
    lineTo(146f, 123f + y)
    cubicTo(111f, 130f + y, 115f, 151f + y, 151f, 151f + y)
    lineTo(226f, 151f + y)
}

@Composable
internal fun Karakuri(
    trigger: TriggerType, param: String, actions: List<ActionItem>, condition: ConstraintType,
    height: Int = 148, enabled: Boolean = true, run: Long = 0L, preview: Boolean = false, blocked: Boolean = false,
    onImpact: () -> Unit = {}, onFinish: () -> Unit = {}, onStage: (Int) -> Unit = {}
) {
    val parts = remember(actions) { actions.take(DISPLAY_PARTS).map { it.type } }
    val dark = Palette.isDark
    val first = parts.firstOrNull()?.mechanism()
    val board = when {
        !enabled -> if (dark) Color(0xFF263834) else Color(0xFFD6D6CA)
        dark -> if (first == Mechanism.MOON) Color(0xFF223844) else Color(0xFF2C4941)
        first == Mechanism.MOON -> Color(0xFFA4BFB9)
        first == Mechanism.BELL -> Color(0xFFF8D9B0)
        first == Mechanism.DRUM || first == Mechanism.ROBOT -> Color(0xFFC9DECA)
        else -> Color(0xFFF6E6BA)
    }
    val rail = remember { ramp(18f) }
    val travel = remember { PathMeasure().apply { setPath(ramp(0f), false) } }
    val progress = remember { Animatable(0f) }
    val initialRun = remember { run }
    val duration = cycleMs(if (blocked) 1 else parts.size)
    val impact by rememberUpdatedState(onImpact)
    val finish by rememberUpdatedState(onFinish)
    // 動かすのは run が変わった時だけ。門の状態を戻しただけでは転がさない
    LaunchedEffect(run) {
        if (run != initialRun && run != 0L) {
            var hit = false
            progress.snapTo(0f)
            progress.animateTo(duration.toFloat(), tween(duration, easing = LinearEasing)) {
                // 時間ではなく描いた玉の位置で知らせる。動き出しの遅れや端末の倍率に左右されない
                if (!hit && value >= ROLL) { hit = true; impact() }
            }
            if (!hit) impact()
            progress.snapTo(0f)
            finish()
        }
    }
    val report by rememberUpdatedState(onStage)
    LaunchedEffect(blocked, condition, parts) {
        snapshotFlow { stageAt(progress.value, blocked, condition != ConstraintType.NONE, parts.size) }.collect { report(it) }
    }
    val loaded = animateFloatAsState(if (enabled) 1f else 0f, tween(250, easing = settle), label = "玉の収納")
    val fit = remember { Animatable(1f) }
    val previous = remember { arrayOf(Triple(trigger, parts, condition)) }
    LaunchedEffect(trigger, parts, condition) {
        val selection = Triple(trigger, parts, condition)
        if (preview && previous[0] != selection) {
            previous[0] = selection
            fit.snapTo(.91f)
            fit.animateTo(1f, tween(250, easing = settle))
        }
    }
    Box(Modifier.fillMaxWidth().height(height.dp).clip(RoundedCornerShape(16.dp)).background(board)) {
        Canvas(Modifier.matchParentSize()) {
            val ms = progress.value
            val active = enabled || ms > 0f
            val ink = if (dark) Palette.Ink.copy(alpha = if (active) 1f else .6f)
                else if (active) Pine else Color(0xFF68736C)
            val gold = if (active) Honey else Color(0xFFAAAFA3)
            val red = if (active) Coral else ink
            val width = if (parts.size > 1) 402f else 350f
            val u = minOf(size.width / width, size.height / 216f)
            withTransform({
                translate((size.width - width*u)/2, (size.height - 216*u)/2)
                scale(u, u, Offset.Zero)
            }) {
                for (x in -6..18) for (y in 0..6) drawCircle(ink.copy(alpha=.14f), 1.6f, Offset(15+x*32f, 12+y*32f))
                drawOval(ink.copy(alpha=.12f), Offset(23f,198f), Size(width-46f,11f))
                drawPath(Path().apply { moveTo(25f,200f); lineTo(78f,83f); lineTo(131f,200f); close() }, gold)
                drawCircle(board, 12f, Offset(78f,161f))
                drawRect(ink, Offset(158f,169f), Size(62f,31f))
                drawCircle(board, 5f, Offset(189f,185f))
                drawLine(ink, Offset(20f,70f), Offset(43f,75f), 9f, StrokeCap.Round)
                drawPath(rail, ink, style = Stroke(9f, cap=StrokeCap.Round))
                scale(fit.value, Offset(117f,38f)) { drawTrigger(trigger, param, ink, gold, red) }
                val fraction = marbleTravel(ms, blocked)
                condition.part?.let {
                    val open = if (blocked) 0f else ((fraction - .08f) / .19f).unit() - ((fraction - .68f) / .19f).unit()
                    drawGate(it, open, ink, red, board)
                }
                val single = parts.size < 2
                if (!single) {
                    drawRoundRect(ink, Offset(243f,169f), Size(141f,12f), CornerRadius(6f))
                    for (x in 254..376 step 24) drawCircle(board, 3f, Offset(x.toFloat(),175f))
                    // 台座の赤いピンが打撃の順番を追う。実行中の処理位置とは独立した見本。
                    if (!blocked && ms in ROLL.toFloat()..(duration - REFILL).toFloat()) {
                        val step = ((ms - ROLL) / RELAY).coerceAtMost(parts.lastIndex.toFloat())
                        val pin = if (parts.size == 2) 265f + step * 85f else 257f + step * 55f
                        drawCircle(red, 5f, Offset(pin, 175f))
                    }
                }
                repeat(maxOf(1, parts.size)) { index ->
                    val type = parts.getOrNull(index)
                    val part = type?.mechanism() ?: Mechanism.EMPTY
                    val hit = if (blocked) 0f else strokeAt(ms, index)
                    val phase = if (blocked) 0f else ((ms - ROLL - index * RELAY) / STRIKE).unit()
                    val recoil = hit - .28f * sin(phase * PI * 3).toFloat() * phase
                    val x = if (single) 274f else if (parts.size == 2) 265f+index*85f else 257f+index*55f
                    val zoom = when (parts.size) { 2 -> .76f; 3 -> .55f; else -> 1f }
                    if (dark && active) {
                        val light = Offset(x, 142f)
                        val radius = (74f + hit * 18f) * zoom
                        drawCircle(Brush.radialGradient(listOf(gold.copy(alpha = .18f + hit * .32f),
                            Color.Transparent), light, radius), radius, light)
                    }
                    withTransform({
                        val shake = if (part == Mechanism.MOTOR) sin(phase * 8f * PI).toFloat() * hit * 7f else 0f
                        translate(x - 274f + shake, (if (single) 0f else -8f) - 4f * hit)
                        scale(zoom * fit.value, zoom * fit.value, Offset(274f,155f))
                    }) {
                        val angle = when (part) {
                            Mechanism.BELL -> -19f * recoil
                            Mechanism.TIMER -> settle.transform(phase) * 180f
                            Mechanism.MOON -> -9f * hit
                            Mechanism.HORN -> 10f * recoil
                            else -> 0f
                        }
                        rotate(angle, Offset(274f, if (part == Mechanism.BELL) 119f else 155f)) {
                            drawDevice(part, type?.part, hit, ink, gold, red, board)
                        }
                        if (active && !blocked && part != Mechanism.EMPTY) {
                            for (ray in -1..1) rotate(ray*35f, Offset(272f,135f)) {
                                drawLine(if (part == Mechanism.MOON) Cream else red,
                                    Offset(272f,94f), Offset(272f,80f-18*hit), 5f, StrokeCap.Round)
                            }
                        }
                    }
                }
                val impact = ((ms - ROLL) / 100f).unit()
                val position = travel.getPosition(travel.length * fraction) -
                    if (blocked) Offset.Zero else Offset(10f * impact, 9f * sin(PI * impact).toFloat())
                val release = 1f - ((ms - ROLL) / 100f).unit()
                val refill = ((ms - duration + REFILL) / REFILL).unit()
                val parked = loaded.value
                if (parked < 1f && ms == 0f) drawCircle(ink, 13f, position, style=Stroke(3f))
                if (release > 0f) {
                    val load = if (ms > 0f) 1f else parked
                    drawMarble(position + Offset(0f, 84f*(1f-load)), fraction, release*load, red)
                }
                if (refill > 0f) drawMarble(Offset(43f,57f-18f*(1f-refill)), 0f, refill*parked, red)
            }
        }
        if (actions.size > DISPLAY_PARTS) {
            Text("+${actions.size - DISPLAY_PARTS}", Modifier.align(Alignment.TopEnd).padding(6.dp)
                .background(Palette.CardWhite, RoundedCornerShape(10.dp)).padding(horizontal = 6.dp),
                color = Palette.Ink, fontSize = 13.sp)
        }
    }
}

private fun DrawScope.drawMarble(center: Offset, fraction: Float, amount: Float, color: Color) {
    if (amount <= 0f) return
    scale(amount, center) {
        drawCircle(Color(0xFFB93926), 14f, center)
        drawCircle(color, 13.5f, center - Offset(0f,1.5f))
        rotate(1080*fraction, center) { drawCircle(Color(0xFFFF936A), 4f, center - Offset(5f,7f)) }
    }
}

private fun DrawScope.drawGate(part: Part, open: Float, ink: Color, red: Color, board: Color) {
    val pivot = Offset(187f,43f)
    rotate(-90f * open, pivot) {
        drawLine(Cream, pivot, Offset(187f,94f), 11f)
        for (y in 62..90 step 14) drawLine(red, Offset(181f,y+3f), Offset(193f,y-3f), 6f)
    }
    drawCircle(ink, 20f, pivot)
    stamp(part, pivot, 26f, board)
}

private fun DrawScope.drawTrigger(trigger: TriggerType, param: String, ink: Color, gold: Color, red: Color) {
    val pivot = Offset(111f,38f)
    when (trigger) {
        TriggerType.TIME -> {
            val h = param.substringBefore(':').toIntOrNull() ?: 0
            val m = param.substringAfter(':').substringBefore('@').toIntOrNull() ?: 0
            drawCircle(ink, 27f, pivot)
            drawCircle(Palette.CardWhite, 22f, pivot)
            rotate(h%12*30f+m*.5f, pivot) { drawLine(ink, pivot, Offset(111f,25f), 4f, StrokeCap.Round) }
            rotate(m*6f, pivot) { drawLine(ink, pivot, Offset(111f,20f), 3f, StrokeCap.Round) }
            drawCircle(red, 4f, pivot)
        }
        TriggerType.BATTERY_LOW, TriggerType.BATTERY_RISES -> rotate(12f,pivot) {
            drawRoundRect(ink, Offset(75f,20f), Size(71f,36f), CornerRadius(5f))
            drawRect(ink, Offset(145f,30f), Size(7f,15f))
            drawRect(Palette.CardWhite, Offset(81f,26f), Size(59f,24f))
            trigger.chargePercent(param)?.let {
                drawRect(if (trigger == TriggerType.BATTERY_LOW) red else gold, Offset(81f,26f), Size(59f*it/100f,24f))
            }
        }
        TriggerType.CHARGING_START, TriggerType.CHARGING_DONE -> rotate(12f,pivot) {
            val gap = if (trigger == TriggerType.CHARGING_START) 0f else 15f
            drawLine(ink, Offset(70f,38f), Offset(156f,38f), 6f)
            drawRect(Palette.CardWhite, Offset(103f-gap,26f), Size(14f+gap,24f))
            drawRect(ink, Offset(112f,18f), Size(23f,40f))
            for (y in listOf(31f,45f)) drawLine(ink, Offset(99f-gap,y), Offset(114f-gap,y), 5f)
            drawRoundRect(if (gap == 0f) gold else red, Offset(83f-gap,21f), Size(26f,34f), CornerRadius(5f))
        }
        else -> rotate(9f,pivot) {
            drawRoundRect(ink, Offset(81f,12f), Size(60f,52f), CornerRadius(13f))
            stamp(trigger.part, pivot, 37f, Palette.CardWhite)
            drawCircle(red, 6f, Offset(138f,15f))
        }
    }
}

private fun DrawScope.drawDevice(part: Mechanism, glyph: Part?, hit: Float, ink: Color, gold: Color, red: Color, paper: Color) {
    val center = Offset(274f,155f)
    when (part) {
        Mechanism.HORN -> {
            drawLine(ink, Offset(260f,164f), Offset(270f,199f), 12f)
            drawRect(gold, Offset(242f,148f), Size(22f,19f))
            drawPath(Path().apply { moveTo(260f,148f); lineTo(308f,117f); lineTo(308f,197f); lineTo(260f,167f); close() },red)
            drawLine(ink, Offset(308f,117f), Offset(308f,197f), 7f, StrokeCap.Round)
        }
        Mechanism.MOON -> {
            drawCircle(gold, 43f, center)
            drawCircle(paper, 39f, Offset(298f,136f))
            drawCircle(Cream, 6f, Offset(298f,146f))
        }
        Mechanism.BELL -> {
            drawCircle(ink, 8f, Offset(274f,125f))
            drawCircle(red, 12f, Offset(274f,187f))
            drawCircle(gold, 31f, center)
            drawRect(gold, Offset(243f,155f), Size(62f,28f))
            drawLine(ink, Offset(235f,183f), Offset(313f,183f), 7f, StrokeCap.Round)
        }
        Mechanism.LAMP -> {
            drawRect(ink, Offset(258f,165f), Size(32f,35f))
            drawCircle(gold, 36f, Offset(274f,147f))
            drawCircle(Cream, 10f + hit*8f, Offset(261f,137f))
        }
        Mechanism.ROBOT -> {
            drawLine(ink, Offset(274f,137f), Offset(274f,114f), 5f)
            drawCircle(red, 7f, Offset(274f,114f))
            drawRoundRect(red, Offset(231f,143f), Size(86f,23f), CornerRadius(6f))
            drawRoundRect(ink, Offset(238f,126f), Size(72f,62f), CornerRadius(14f))
            for (x in listOf(259f,289f)) drawCircle(gold, 6f+3f*hit, Offset(x,151f))
            drawLine(paper, Offset(262f,172f), Offset(286f,172f), 5f, StrokeCap.Round)
        }
        Mechanism.CAMERA -> {
            drawRect(ink, Offset(249f,119f), Size(28f,15f))
            drawRoundRect(ink, Offset(230f,130f), Size(88f,57f), CornerRadius(8f))
            drawCircle(gold, 23f, center)
            drawCircle(Pine, 16f - 9f*hit, center)
            drawCircle(Cream, 5f, center-Offset(5f,5f))
            drawCircle(red, 4f, Offset(306f,140f))
        }
        Mechanism.TIMER -> {
            drawPath(Path().apply {
                moveTo(247f,119f); lineTo(301f,119f); lineTo(247f,191f); lineTo(301f,191f); close()
            }, gold)
            for (y in listOf(119f,191f)) drawLine(ink, Offset(244f,y), Offset(304f,y), 9f, StrokeCap.Round)
            drawCircle(red, 5f, center)
        }
        Mechanism.DIAL -> {
            val up = glyph == Part.LOUD || glyph == Part.LIGHT
            drawRoundRect(ink, Offset(232f,121f), Size(84f,73f), CornerRadius(16f))
            drawCircle(gold, 31f, center)
            rotate((if (up) 1f else -1f) * (42f + 54f * hit), center) {
                drawLine(Pine, Offset(274f,130f), Offset(274f,140f), 5f, StrokeCap.Round)
            }
            if (glyph != null) stamp(glyph, center + Offset(0f,5f), 29f, Pine)
            drawCircle(red, 5f, Offset(274f,185f))
        }
        Mechanism.MOTOR -> {
            drawRoundRect(ink, Offset(249f,114f), Size(50f,82f), CornerRadius(10f))
            drawRoundRect(gold, Offset(255f,121f), Size(38f,59f), CornerRadius(5f))
            drawCircle(paper, 4f, Offset(274f,188f))
            for (side in listOf(-1f, 1f)) {
                val x = 274f + side * (35f + 5f * hit)
                drawPath(Path().apply {
                    moveTo(x,134f); lineTo(x-side*4,146f); lineTo(x+side*4,157f); lineTo(x,170f)
                }, red, style = Stroke(5f, cap = StrokeCap.Round))
            }
        }
        Mechanism.PLAYER -> {
            drawRoundRect(gold, Offset(231f,117f), Size(86f,77f), CornerRadius(8f))
            drawCircle(Pine, 34f, center)
            rotate(180f * hit, center) {
                drawArc(Cream, 215f, 45f, false, Offset(247f,128f), Size(54f,54f), style = Stroke(3f))
                drawArc(Cream, 35f, 45f, false, Offset(247f,128f), Size(54f,54f), style = Stroke(3f))
            }
            drawCircle(red, 18f, center)
            if (glyph != null) stamp(glyph, center, 26f, Cream)
        }
        Mechanism.LETTER -> {
            val edge = 130f - hit * 24f
            drawRoundRect(ink, Offset(231f,135f), Size(86f,54f), CornerRadius(7f))
            drawRect(Cream, Offset(238f,edge), Size(72f,48f))
            drawPath(Path().apply {
                moveTo(232f,138f); lineTo(274f,163f); lineTo(316f,138f)
                lineTo(316f,189f); lineTo(232f,189f); close()
            }, gold)
            drawCircle(red, 8f, Offset(274f,163f))
            drawLine(Pine, Offset(248f,edge+9f), Offset(296f,edge+9f), 4f)
        }
        Mechanism.DRUM -> {
            rotate(hit*35f,center) {
                for (i in 0..7) rotate(i*45f,center) { drawRect(ink,Offset(266f,112f),Size(16f,15f)) }
            }
            drawCircle(ink, 35f, center)
            drawCircle(gold, 29f, center)
            if (glyph != null) stamp(glyph, center, 42f, Pine)
        }
        Mechanism.EMPTY -> drawCircle(ink.copy(alpha=.45f), 32f, center, style=Stroke(4f))
    }
}
