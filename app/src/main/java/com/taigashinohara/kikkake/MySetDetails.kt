package com.taigashinohara.kikkake

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun Macro.manualPreview(): String {
    val effects = actions.filterNot { it.type == ActionType.WAIT }.map { item ->
        when (item.type) {
            ActionType.SPEAK -> "声で読み上げ"
            ActionType.VIBRATE -> "振動"
            ActionType.RING -> "音が鳴る"
            ActionType.SILENT -> if (item.param.isBlank()) "着信を消音（自動解除なし）" else "着信を消音（${item.param}に戻す）"
            ActionType.SILENT_OFF -> "着信の消音を解除"
            ActionType.BRIGHTNESS_UP -> "明るさを戻す"
            ActionType.VOLUME_UP -> "メディア音量を上げる"
            ActionType.VOLUME_DOWN -> "メディア音量を下げる"
            ActionType.WEATHER_NOTIFY -> "おおよその位置を送って天気を通知"
            ActionType.AI_ASK -> "AIに質問（API設定時は外部送信の可能性あり）"
            ActionType.CALENDAR_ADD -> if (item.isMeetingDraft) "通知から予定を確認" else "今から1時間の予定を追加"
            ActionType.SCREEN_KEEP -> if (item.param == "reading") "対象アプリを開いて確認" else "消灯時間の切替"
            ActionType.LAUNCH_APP -> "通知から${Logic.appLabel(item.param)}を開く"
            ActionType.REPEAT -> "繰り返し"
            ActionType.NOTIFICATION, ActionType.FLASHLIGHT -> Logic.shortAction(item)
            else -> if (item.type.opensScreen) "通知から${item.type.label}" else item.type.label
        }
    }
    val skip = listOfNotNull(
        "オフでも実行".takeUnless { enabled },
        "条件を無視".takeIf { constraintType != ConstraintType.NONE },
        "待ち時間なし".takeIf { actions.any { it.type == ActionType.WAIT } }
    )
    return "今すぐ実行で" + effects.joinToString(" → ").ifEmpty { "実行できる動作はありません" } +
        if (skip.isEmpty()) "" else "（${skip.joinToString("・")}）"
}

private fun dayText(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "今日"
    today.plusDays(1) -> "明日"
    today.minusDays(1) -> "昨日"
    else -> day.format(DateTimeFormatter.ofPattern("M/d(E)", Locale.JAPAN))
}

// 画面が待つ読み書きの実行先。画面のテストだけが、同じスレッドで動かすように差し替える
internal var ioDispatcher: CoroutineDispatcher = Dispatchers.IO

// 画面に出す「今日・明日」の基準。画面の照合テストだけが固定の時刻に差し替える
internal var currentTime: () -> ZonedDateTime = { ZonedDateTime.now() }

private val clock = DateTimeFormatter.ofPattern("H:mm", Locale.JAPAN)

// 任せた後に「次はいつか」がわかる一文。時刻以外は、きっかけを待っていることだけを伝える
internal fun readyText(macro: Macro, now: ZonedDateTime = currentTime(), exact: Boolean = true): String {
    val next = Engine.nextRun(macro, now) ?: return "きっかけを待っています。"
    val condition = when (macro.constraintType) {
        ConstraintType.NONE, ConstraintType.WEEKDAY, ConstraintType.NIGHT -> ""
        else -> "条件に合えば、"
    }
    // 正確なアラームの許可がない時は、時刻を言い切らない
    return "${condition}次は${dayText(next.toLocalDate(), now.toLocalDate())} ${next.format(clock)}${if (exact) "に" else "ごろ"}動きます。"
}

// カードに出す前回の結果。自動で動いたのか、自分で押したのかを混ぜない
internal fun RunEntry.sentence(now: ZonedDateTime = currentTime()): String {
    val at = Instant.ofEpochMilli(time).atZone(now.zone)
    val time = "${dayText(at.toLocalDate(), now.toLocalDate())} ${at.format(clock)}"
    val how = if (manual == true) "手動で" else if (manual == false) "自動で" else ""
    return when (status) {
        "ok" -> "${time}に${how}動きました。"
        "ready" -> "${time}に${how}動きました。通知から続けられます。"
        "wait" -> "${time}に${how}始まり、待っています。"
        "partial" -> "${time}に${how}一部だけ動きました。$detail"
        "skip" -> "${time}は見送りました。$detail"
        else -> "${time}は動きませんでした。$detail"
    }
}

internal fun Macro.batteryHint(level: Int): String? {
    val threshold = triggerParam.removeSuffix("%").trim().toIntOrNull() ?: 20
    if (!enabled || trigger != TriggerType.BATTERY_LOW || level !in 0..threshold) return null
    return "今は${level}%。充電で${threshold}%を超え、再び${threshold}%以下になると動きます。"
}

// 手動実行のあとの説明も、マイセットを開いたまま充電した場合も現在値に合わせる。
@Composable
internal fun currentBatteryLevel(): Int {
    val context = LocalContext.current
    var level by remember { mutableIntStateOf(-1) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val value = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                level = if (scale > 0 && value >= 0) value * 100 / scale else -1
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return level
}

@Composable
internal fun ReadyState(macro: Macro, missing: Set<String>, battery: Int, onResolve: () -> Unit, onEdit: () -> Unit) {
    val required = missing - "exact"
    val invalid = macro.configurationError()
    if (invalid != null) {
        Text(invalid, color = Palette.Amber, fontSize = 14.sp, lineHeight = 21.sp)
        TextButton(onClick = onEdit) { Text(if (macro.needsTargetChoice) "接続先を選ぶ" else "設定を直す", color = Palette.Link) }
        return
    }
    if (!macro.enabled) return
    if (required.isNotEmpty()) {
        val labels = (required - "monitor").map { if (it == "write") "システム設定の変更" else permKeyLabel(it) }
        val message = buildList {
            if ("monitor" in required) add(if (macro.trigger == TriggerType.BATTERY_LOW || macro.trigger == TriggerType.BATTERY_RISES)
                "見守りが停止中のため、電池の変化を検出できません。" else "見守りが停止中のため、自動で動きません。")
            if (labels.isNotEmpty()) add("必要な設定　" + labels.distinct().joinToString("・"))
            if ("monitor" !in required && macro.actions.size > 1)
                add("許可済みの動作は実行される場合があります。止めるにはオフにしてください。")
        }
        Text(message.joinToString(" "), color = Palette.Amber, fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
        PrimaryButton(if (required == setOf("monitor")) "見守りを開始" else "必要な設定を開く", Modifier.fillMaxWidth(), onClick = onResolve)
    } else Text(macro.batteryHint(battery) ?: readyText(macro, exact = "exact" !in missing), color = Palette.Ink, fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
}

@Composable
internal fun UndoControl(label: String, onUndo: () -> Unit) {
    Text("変更した設定　$label", color = Palette.Ink, fontSize = 14.sp, lineHeight = 21.sp)
    TextButton(onClick = onUndo) { Text("今すぐ元に戻す", color = Palette.Link, fontWeight = FontWeight.Bold) }
}

@Composable
internal fun HistoryDialog(macro: Macro, entries: List<RunEntry>, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = onClose,
        title = { Text("${macro.name}の履歴", maxLines = 2) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("全体の直近20件から、この自動化の記録を表示します。")
                if (entries.isEmpty()) Text("該当する記録はありません。") else RunLogSection(entries)
            }
        }, confirmButton = { TextButton(onClick = onClose) { Text("閉じる") } })
}

@Composable
internal fun MemoDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    var body by remember(context) { mutableStateOf("読み込み中…") }
    LaunchedEffect(context) {
        body = withContext(ioDispatcher) {
            try {
                MemoLog.recent(context).joinToString("\n\n").ifBlank { "保存されたメモはありません。" }
            } catch (_: Exception) { "メモを読み込めませんでした。端末のストレージを確認してください。" }
        }
    }
    AlertDialog(onDismissRequest = onClose, title = { Text("保存したメモ") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("すべての自動化のメモを新しい順に最大100件表示します。", fontSize = 13.sp)
                SelectionContainer { Text(body) }
            }
        }, confirmButton = { TextButton(onClick = onClose) { Text("閉じる") } })
}
