package com.taigashinohara.kikkake

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// 24単位の同じ原画を選択肢・工作台・装置の刻印で共有。必要な原画だけ一度展開する。
internal enum class Part(private val lines: String) {
    CLOCK("M12 2 A10 10 0 1 1 11.99 2 M12 6 V12 L16 14"),
    SUN("M2 17 H22 M6 17 A6 6 0 0 1 18 17 M12 3 V7 M3 8 L6 10 M21 8 L18 10 M6 21 H18"),
    FLAG("M5 21 V3 Q9 1 13 4 Q17 6 21 3 V13 Q17 16 13 13 Q9 10 5 13 M2 21 H9"),
    WIFI("M2 8 Q12 -1 22 8 M5 12 Q12 6 19 12 M9 16 Q12 13 15 16 M12 20 H12.1"),
    RADIO("M5 6 L18 17 L11 22 V2 L18 7 L5 18"),
    TAG("M3 4 H14 L22 12 L12 22 L3 13 Z M8 8 H8.1 M12 11 L15 14"),
    PHONES("M3 16 V12 A9 9 0 0 1 21 12 V16 M3 13 H7 V21 H3 Z M21 13 H17 V21 H21 Z"),
    PLUG("M5 9 H19 V12 A7 7 0 0 1 5 12 Z M9 9 V3 M15 9 V3 M12 19 V22"),
    UNPLUG("M3 8 V3 H12 M5 5 L19 19 M21 13 V16 H16 V21 H13 M2 16 L6 12 M12 6 L16 2"),
    LOW("M3 5 H20 V19 H3 Z M22 10 V14 M8 12 H15"),
    RISE("M3 5 H20 V19 H3 Z M22 10 V14 M8 12 H15 M11.5 8 V16"),
    OPEN("M11 3 H4 V21 H11 M9 12 H22 M17 7 L22 12 L17 17"),
    CLOSE("M13 3 H20 V21 H13 M15 12 H2 M7 7 L2 12 L7 17"),
    MAIL("M2 5 H22 V19 H2 Z M2 5 L12 14 L22 5"),
    MOON("M14 2 A10 10 0 1 0 22 15 Q10 17 14 2 Z"),
    LEAF("M4 17 Q0 6 21 3 Q22 23 7 19 M3 22 L15 10"),
    PLANE("M3 10 L10 9 V4 Q12 0 14 4 V9 L21 10 V14 L14 13 V18 L16 20 V22 L12 21 L8 22 V20 L10 18 V13 L3 14 Z"),
    BELL("M4 17 H20 L18 14 V10 A6 6 0 0 0 6 10 V14 Z M12 4 V2 M10 20 Q12 23 14 20"),
    VOICE("M3 5 H21 V17 H12 L7 21 V17 H3 Z M8 10 V12 M12 8 V14 M16 10 V12"),
    HORN("M3 9 H9 L20 3 V19 L9 14 H3 Z M9 9 V14 L11 21 H7 L5 14"),
    VIBRATE("M8 4 H16 V20 H8 Z M4 6 L2 10 L4 14 L2 18 M20 6 L22 10 L20 14 L22 18"),
    PANEL("M3 4 H21 V20 H3 Z M4 9 H20 M10 9 V20"),
    ROBOT("M4 7 H20 V20 H4 Z M12 7 V3 M10 3 H14 M9 12 V14 M15 12 V14 M1 11 V16 M23 11 V16"),
    PLAYER("M3 5 L12 12 L3 19 Z M16 5 V19 M21 5 V19"),
    NOTE("M9 17 V6 L21 3 V15 M9 17 A3.5 3.5 0 1 1 8.99 17 M21 15 A3.5 3.5 0 1 1 20.99 15"),
    NEXT("M4 4 L16 12 L4 20 Z M20 4 V20"),
    LOUD("M2 9 H6 L12 4 V20 L6 15 H2 Z M16 12 H22 M19 9 V15"),
    QUIET("M2 9 H6 L12 4 V20 L6 15 H2 Z M16 12 H22"),
    MUTE("M2 9 H6 L12 4 V20 L6 15 H2 Z M16 9 L22 15 M22 9 L16 15"),
    SOUND("M2 9 H6 L12 4 V20 L6 15 H2 Z M16 9 Q19 12 16 15 M19 5 Q25 12 19 19"),
    DIM("M12 4 A8 8 0 1 1 11.99 4 M8 12 H16"),
    LIGHT("M12 6 A6 6 0 1 1 11.99 6 M12 2 V3 M12 21 V22 M2 12 H3 M21 12 H22 M4 4 L5 5 M19 19 L20 20 M4 20 L5 19 M19 5 L20 4"),
    TORCH("M5 3 H19 V8 L15 12 V21 H9 V12 L5 8 Z M5 7 H19 M12 14 V16"),
    LOCK("M5 10 H19 V21 H5 Z M8 10 V7 A4 4 0 1 1 16 7 V10 M12 14 V17"),
    ROTATE("M3 10 Q6 0 16 4 L21 8 M21 3 V8 H16 M21 14 Q18 24 8 20 L3 16 M3 21 V16 H8"),
    BULB("M9 17 Q5 13 5 9 A7 7 0 1 1 19 9 Q19 13 15 17 Z M10 21 H14"),
    PICTURE("M2 4 H22 V20 H2 Z M3 18 L9 12 L13 16 L18 10 L22 14 M8 8 H8.1"),
    LINK("M9 8 L13 4 Q17 0 21 5 Q23 8 18 13 M15 16 L11 20 Q7 24 3 19 Q1 16 6 11 M8 16 L16 8"),
    VIDEO("M3 6 H16 V18 H3 Z M16 10 L22 6 V18 L16 14"),
    LIST("M3 5 H21 M3 11 H11 M3 17 H10 M15 11 L22 16 L15 21 Z"),
    CAMERA("M2 7 H7 L9 4 H15 L17 7 H22 V20 H2 Z M12 10 A3.5 3.5 0 1 1 11.99 10"),
    SHARE("M7 11 L17 6 M7 13 L17 18 M5 9 A3 3 0 1 1 4.99 9 M19 2 A3 3 0 1 1 18.99 2 M19 16 A3 3 0 1 1 18.99 16"),
    CALENDAR("M3 5 H21 V21 H3 Z M3 10 H21 M8 3 V7 M16 3 V7 M8 14 H9 M14 14 H15 M8 17 H9"),
    PAD("M5 4 H19 V21 H5 Z M9 2 V6 M15 2 V6 M9 11 H15 M9 15 H13"),
    COPY("M8 8 H21 V21 H8 Z M4 16 H3 V3 H16 V4"),
    CLOUD("M6 19 A4 4 0 0 1 6 11 A7 7 0 0 1 19 10 A5 5 0 0 1 18 19 Z"),
    TIMER("M5 3 H19 M5 21 H19 M7 3 V7 L17 17 V21 M17 3 V7 L7 17 V21 M10 18 H14"),
    GLOBE("M12 2 A10 10 0 1 1 11.99 2 M12 2 Q3 12 12 22 Q21 12 12 2 M2 12 H22"),
    REPEAT("M3 11 V6 H20 L16 2 M21 13 V18 H4 L8 22"),
    TERMINAL("M2 4 H22 V20 H2 Z M6 9 L10 12 L6 15 M13 15 H18"),
    SCRIPT("M7 6 L2 12 L7 18 M17 6 L22 12 L17 18 M14 3 L10 21"),
    CHECK("M3 12 L9 18 L21 5"),
    ALERT("M12 2 L23 21 H1 Z M12 9 V14 M12 18 H12.1"),
    PAUSE("M8 4 V20 M16 4 V20");

    val outline by lazy { PathParser().parsePathString(lines).toPath() }
}

internal val TriggerType.part get() = when (this) {
    TriggerType.TIME -> Part.CLOCK
    TriggerType.SUN_EVENT -> Part.SUN
    TriggerType.LOCATION -> Part.FLAG
    TriggerType.WIFI_CONNECTED -> Part.WIFI
    TriggerType.BLUETOOTH -> Part.RADIO
    TriggerType.NFC -> Part.TAG
    TriggerType.HEADSET -> Part.PHONES
    TriggerType.CHARGING_START -> Part.PLUG
    TriggerType.CHARGING_DONE -> Part.UNPLUG
    TriggerType.BATTERY_LOW -> Part.LOW
    TriggerType.BATTERY_RISES -> Part.RISE
    TriggerType.APP_LAUNCH -> Part.OPEN
    TriggerType.APP_CLOSED -> Part.CLOSE
    TriggerType.NOTIFICATION_POSTED -> Part.MAIL
    TriggerType.DND_STATE -> Part.MOON
    TriggerType.POWER_SAVE -> Part.LEAF
    TriggerType.AIRPLANE -> Part.PLANE
}

internal val ActionType.part get() = when (this) {
    ActionType.NOTIFICATION -> Part.BELL
    ActionType.SPEAK -> Part.VOICE
    ActionType.RING -> Part.HORN
    ActionType.VIBRATE -> Part.VIBRATE
    ActionType.WIDGET_SET -> Part.PANEL
    ActionType.AI_ASK -> Part.ROBOT
    ActionType.MEDIA_PLAY_PAUSE -> Part.PLAYER
    ActionType.MUSIC_PLAY -> Part.NOTE
    ActionType.MEDIA_NEXT -> Part.NEXT
    ActionType.VOLUME_UP -> Part.LOUD
    ActionType.VOLUME_DOWN -> Part.QUIET
    ActionType.SILENT -> Part.MUTE
    ActionType.SILENT_OFF -> Part.SOUND
    ActionType.DND_ON -> Part.MOON
    ActionType.DND_OFF -> Part.SUN
    ActionType.BRIGHTNESS_DOWN -> Part.DIM
    ActionType.BRIGHTNESS_UP -> Part.LIGHT
    ActionType.FLASHLIGHT -> Part.TORCH
    ActionType.ROTATE_OFF -> Part.LOCK
    ActionType.ROTATE_ON -> Part.ROTATE
    ActionType.SCREEN_KEEP -> Part.BULB
    ActionType.WALLPAPER -> Part.PICTURE
    ActionType.WIFI_PANEL -> Part.WIFI
    ActionType.BT_SETTINGS -> Part.RADIO
    ActionType.OPEN_URL -> Part.LINK
    ActionType.VIDEO_PLAY -> Part.VIDEO
    ActionType.PLAYLIST_PLAY -> Part.LIST
    ActionType.CAMERA_OPEN -> Part.CAMERA
    ActionType.SHARE_TEXT -> Part.SHARE
    ActionType.SMS_COMPOSE -> Part.MAIL
    ActionType.CALENDAR_ADD -> Part.CALENDAR
    ActionType.MEMO_SAVE -> Part.PAD
    ActionType.CLIPBOARD_COPY -> Part.COPY
    ActionType.LOCATION_NOTIFY -> Part.FLAG
    ActionType.WEATHER_NOTIFY -> Part.CLOUD
    ActionType.WAIT -> Part.TIMER
    ActionType.WEB_REQUEST -> Part.GLOBE
    ActionType.REPEAT -> Part.REPEAT
    ActionType.COMMAND_RUN -> Part.TERMINAL
    ActionType.JS_RUN -> Part.SCRIPT
    ActionType.LAUNCH_APP -> Part.OPEN
}

internal val ConstraintType.part get() = when (this) {
    ConstraintType.NONE -> null
    ConstraintType.WEEKDAY -> Part.CALENDAR
    ConstraintType.NIGHT -> Part.MOON
    ConstraintType.WIFI_ON -> Part.WIFI
    ConstraintType.CHARGING -> Part.PLUG
    ConstraintType.BATTERY_ABOVE -> Part.RISE
}

internal fun DrawScope.stamp(part: Part, center: Offset, width: Float, ink: Color) {
    withTransform({
        translate(center.x - width/2, center.y - width/2)
        scale(width/24f, width/24f, Offset.Zero)
    }) {
        drawPath(part.outline, ink, style = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun PartIcon(part: Part, ink: Color = Palette.Ink, size: Int = 22) {
    Canvas(Modifier.size(size.dp)) { stamp(part, center, this.size.minDimension, ink) }
}
