package com.taigashinohara.kikkake

import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.remember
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

internal enum class Mechanism { HORN, MOON, BELL, LAMP, WHEEL, EMPTY }

// 先頭の待機は飛ばして、実際に働く部品を描く。複数動作の詳細は本文に残す。
internal fun mechanism(actions: List<ActionItem>) = when (actions.firstOrNull { it.type != ActionType.WAIT }?.type) {
    ActionType.SILENT, ActionType.DND_ON, ActionType.BRIGHTNESS_DOWN -> Mechanism.MOON
    ActionType.SPEAK, ActionType.RING, ActionType.MUSIC_PLAY, ActionType.MEDIA_PLAY_PAUSE -> Mechanism.HORN
    ActionType.NOTIFICATION, ActionType.VIBRATE, ActionType.VOLUME_UP, ActionType.SILENT_OFF -> Mechanism.BELL
    ActionType.FLASHLIGHT, ActionType.BRIGHTNESS_UP, ActionType.SCREEN_KEEP -> Mechanism.LAMP
    null -> if (actions.isEmpty()) Mechanism.EMPTY else Mechanism.WHEEL
    else -> Mechanism.WHEEL
}

private fun ramp(y: Float) = Path().apply {
    moveTo(43f, 62f + y)
    lineTo(182f, 96f + y)
    cubicTo(217f, 105f+y, 208f, 114f+y, 179f, 120f+y)
    lineTo(146f, 127f+y)
    cubicTo(116f, 134f+y, 123f, 151f+y, 155f, 151f+y)
    lineTo(229f, 151f+y)
}

// 装飾専用。再生は確認を経てテストが受理されたときだけ。成功・失敗は実際の結果で伝える。
@Composable
internal fun Karakuri(
    trigger: TriggerType, param: String, actions: List<ActionItem>, gated: Boolean,
    height: Int = 148, enabled: Boolean = true, run: Long = 0L
) {
    val part = mechanism(actions)
    val dark = Palette.isDark
    val paper = if (dark) {
        if (part == Mechanism.MOON) Color(0xFF223844) else Color(0xFF2C4941)
    } else when (part) {
        Mechanism.MOON -> Color(0xFFA4BFB9)
        Mechanism.BELL -> Color(0xFFF8D9B0)
        Mechanism.WHEEL -> Color(0xFFC9DECA)
        else -> Color(0xFFF6E6BA)
    }
    val board = if (enabled) paper else if (dark) Color(0xFF263834) else Color(0xFFD6D6CA)
    val rail = remember { ramp(18f) }
    val travel = remember { PathMeasure().apply { setPath(ramp(0f), false) } }
    val progress = remember { Animatable(0f) }
    val initialRun = remember { run }
    LaunchedEffect(run) {
        if (run != initialRun && run != 0L) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(1250, easing = LinearEasing))
            progress.snapTo(0f)
        }
    }
    Canvas(Modifier.fillMaxWidth().height(height.dp).clip(RoundedCornerShape(16.dp))
        .background(board)) {
        val u = minOf(size.width / 350f, size.height / 216f)
        val phase = progress.value
        val active = enabled || phase > 0f
        val ink = if (dark) Palette.Ink.copy(alpha = if (active) 1f else .6f) else if (active) Pine else Color(0xFF68736C)
        val gold = if (active) Honey else Color(0xFFAAAFA3)
        val red = if (active) Coral else ink
        withTransform({
            translate((size.width - 350*u)/2, (size.height - 216*u)/2)
            scale(u, u, Offset.Zero)
        }) {
            for (x in -10..20) for (y in 0..6) drawCircle(ink.copy(alpha=.14f), 1.6f, Offset(15+x*32f, 12+y*32f))
            drawOval(Pine.copy(alpha=.12f), Offset(23f,198f), Size(300f,11f))
            drawPath(Path().apply { moveTo(25f,200f); lineTo(78f,89f); lineTo(131f,200f); close() }, gold)
            drawCircle(Cream, 12f, Offset(78f,161f))
            drawRect(ink, Offset(158f,169f), Size(62f,31f))
            drawCircle(Cream, 5f, Offset(189f,185f))
            drawLine(ink, Offset(20f,74f), Offset(43f,80f), 10f, StrokeCap.Round)
            drawPath(rail, ink, style = Stroke(10f, cap=StrokeCap.Round))
            drawTrigger(trigger, param, ink, gold, red)
            if (gated) {
                drawLine(ink, Offset(190f,60f), Offset(190f,108f), 5f)
                drawLine(Cream, Offset(184f,62f), Offset(228f,62f), 14f)
                for (x in 190..226 step 17) drawLine(red, Offset(x.toFloat(),55f), Offset(x-5f,69f), 8f)
            }
            val hit = sin(((phase-.8f)*5f).coerceIn(0f,1f)*PI).toFloat()
            rotate(8f*hit, Offset(270f,200f)) {
                drawDevice(part, ink, gold, red, board)
            }
            if (active && part != Mechanism.EMPTY) {
                for (angle in -1..1) rotate(angle * 35f, Offset(272f,135f)) {
                    drawLine(if (part == Mechanism.MOON) Cream else red,
                        Offset(272f,94f), Offset(272f,78f-10*hit), 5f, StrokeCap.Round)
                }
            }
            val fraction = (phase / .8f).coerceAtMost(1f)
            val ball = travel.getPosition(travel.length * fraction * fraction)
            if (active) {
                drawCircle(Color(0xFFB93926), 15f, ball)
                drawCircle(Coral, 14f, ball - Offset(0f,2f))
                rotate(720*fraction, ball) { drawCircle(Color(0xFFFF936A), 4f, ball - Offset(5f,8f)) }
            } else drawCircle(ink, 13f, ball, style=Stroke(3f))
        }
    }
}

private fun DrawScope.drawTrigger(trigger: TriggerType, param: String, ink: Color, gold: Color, red: Color) {
    val pivot = Offset(127f,45f)
    when (trigger) {
        TriggerType.TIME -> {
            val h = param.substringBefore(':').toIntOrNull() ?: 0
            val m = param.substringAfter(':').substringBefore('@').toIntOrNull() ?: 0
            drawCircle(ink, 28f, pivot)
            drawCircle(Palette.CardWhite, 23f, pivot)
            rotate(h%12*30f+m*.5f, pivot) { drawLine(ink, pivot, Offset(127f,31f), 4f, StrokeCap.Round) }
            rotate(m*6f, pivot) { drawLine(ink, pivot, Offset(127f,26f), 3f, StrokeCap.Round) }
            drawCircle(red, 4f, pivot)
        }
        TriggerType.BATTERY_LOW, TriggerType.BATTERY_RISES, TriggerType.CHARGING_START, TriggerType.CHARGING_DONE -> rotate(14f,pivot) {
            drawRect(ink, Offset(90f,27f), Size(71f,36f))
            drawRect(ink, Offset(160f,38f), Size(7f,14f))
            val charge = param.removeSuffix("%").toIntOrNull()?.coerceIn(0,100)
            drawRect(Palette.CardWhite, Offset(96f,33f), Size(59f,24f))
            drawRect(if (trigger == TriggerType.BATTERY_LOW) red else gold, Offset(96f,33f), Size(59f*(charge ?: 50)/100f,24f))
        }
        TriggerType.APP_LAUNCH, TriggerType.APP_CLOSED, TriggerType.NOTIFICATION_POSTED -> rotate(14f,pivot) {
            drawRect(ink, Offset(108f,16f), Size(38f,58f))
            drawRect(Palette.CardWhite, Offset(112f,21f), Size(30f,42f))
            drawCircle(red, 9f, Offset(144f,22f))
            drawCircle(gold, 3f, Offset(127f,68f))
        }
        else -> {
            drawCircle(red, 7f, pivot)
            for (radius in listOf(16f,27f)) drawCircle(ink, radius, pivot, style=Stroke(4f))
        }
    }
}

private fun DrawScope.drawDevice(part: Mechanism, ink: Color, gold: Color, red: Color, paper: Color) {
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
            drawCircle(Cream, 10f, Offset(261f,137f))
        }
        Mechanism.WHEEL -> {
            for (i in 0..7) rotate(i*45f,center) { drawRect(ink,Offset(266f,112f),Size(16f,15f)) }
            drawCircle(ink, 34f, center)
            drawCircle(gold, 21f, center)
            drawCircle(ink, 8f, center)
        }
        Mechanism.EMPTY -> drawCircle(ink.copy(alpha=.45f), 32f, center, style=Stroke(4f))
    }
}
