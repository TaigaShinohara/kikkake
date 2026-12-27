package com.taigashinohara.kikkake

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// 端末にアプリが未導入でも、見本ではアプリ名・時間・対象がわかるようにする。
private fun String.exampleAppName(): String = Logic.appLabel(this)

internal fun Template.previewTrigger(): String = when (trigger) {
    TriggerType.TIME -> param.substringBefore("@")
    TriggerType.SUN_EVENT -> if (param.startsWith("sunrise")) "日の出" else "日の入り"
    TriggerType.LOCATION -> if (param.startsWith("leave")) "場所を離れたら" else "場所に着いたら"
    TriggerType.APP_LAUNCH -> "${param.exampleAppName()}を開いたら"
    TriggerType.APP_CLOSED -> "${param.exampleAppName()}を閉じたら"
    TriggerType.NOTIFICATION_POSTED -> "${param.exampleAppName()}の通知" +
        param.substringAfter('|', "").let { if (it.isBlank()) "" else "に「$it」" }
    TriggerType.DND_STATE, TriggerType.POWER_SAVE, TriggerType.AIRPLANE ->
        "${trigger.label}が${if (param == "on") "オン" else "オフ"}になったら"
    TriggerType.BATTERY_LOW -> "電池が${param}以下に下がったら"
    TriggerType.BATTERY_RISES -> "電池が${if (param == "100%") "99〜100%" else param}に増えたら"
    TriggerType.HEADSET -> "有線ヘッドホンをつないだら"
    TriggerType.BLUETOOTH -> if (needsPersonalization) "指定の機器に接続" else "Bluetooth接続時（すべて）"
    else -> trigger.label
}

internal fun ActionItem.previewAction(): String = when (type) {
    ActionType.WAIT -> "${param}待つ"
    ActionType.REPEAT -> "直前の動作を計${param}"
    ActionType.SILENT, ActionType.SCREEN_KEEP, ActionType.FLASHLIGHT, ActionType.CALENDAR_ADD -> Logic.shortAction(this)
    ActionType.LAUNCH_APP -> "通知から${param.exampleAppName()}を開く"
    ActionType.VOLUME_UP -> "メディア音量を上げる"
    ActionType.CLIPBOARD_COPY -> if (Build.VERSION.SDK_INT >= 29) "通知からコピー" else type.label
    else -> type.label
}

// 見本は絵と説明だけ。端末操作や保存の入口を持たない。
@Composable
internal fun TemplatePreview(template: Template, pulse: Long, modifier: Modifier = Modifier, onPreview: () -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Palette.CardWhite)
            .semantics { contentDescription = "「${template.title}」の見本を動かす。絵だけで、保存や端末の操作はありません" }
            .pressable(onClick = onPreview),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Karakuri(template.trigger, template.param, template.actions, template.constraintType, height = 116, run = pulse)
        Text("▶ 見本を動かす（絵だけ）", Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            fontSize = 14.sp, color = Palette.Link, fontWeight = FontWeight.Bold)
    }
}

// 正確なアラームの許可がなくても通常のアラームは動く。必須の設定と混ぜない。
@Composable
internal fun TemplateSetup(missingKeys: Set<String>) {
    val required = missingKeys - "exact"
    if (required.isNotEmpty()) {
        val names = required.map { if (it == "write") "システム設定の変更" else permKeyLabel(it) }.distinct()
        Text("必要な設定　" + names.joinToString("・"), color = Palette.Link,
            fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 20.sp)
    }
    if ("exact" in missingKeys) {
        Text("「正確なアラーム」は任意です。許可しないと時刻がずれることがあります。",
            color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 20.sp)
    }
}

private val nightSample = Templates.first { it.macroName == "夜の静かモード" }
private val batterySample = Templates.first { it.macroName == "電池節約" }

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun TrialCard(
    onUse: (Template) -> Unit,
    onBrowse: () -> Unit,
    onCreate: (() -> Unit)?,
    needs: Map<String, Set<String>>
) {
    var selection by rememberSaveable { mutableStateOf("") }
    var end by rememberSaveable { mutableStateOf(nightSample.actions.single().param) }
    var pulse by remember { mutableLongStateOf(0L) }
    val battery = selection == batterySample.macroName
    val sample = if (battery) batterySample else nightSample.copy(
        actions = listOf(nightSample.actions.single().copy(param = end))
    )
    val preview = remember { BringIntoViewRequester() }
    LaunchedEffect(pulse) {
        if (pulse > 0) preview.bringIntoView()
    }
    fun choose(template: Template) {
        selection = template.macroName
        pulse++
    }

    Column(Modifier.fillMaxWidth().panel(20, Palette.PineBg).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("どんなときに使いたい？", color = Palette.Pine, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("選ぶと絵だけが動きます。保存も許可もいりません。", color = Palette.InkSoft, fontSize = 14.sp, lineHeight = 21.sp)
        TrialChoice("夜に音が鳴って困る", Part.MOON, selection == nightSample.macroName) { choose(nightSample) }
        TrialChoice("電池の減りが気になる", Part.LOW, battery) { choose(batterySample) }
        TemplatePreview(sample, pulse, Modifier.bringIntoViewRequester(preview)) { choose(sample) }
        if (selection.isNotEmpty()) {
            if (battery) {
                Text("電池残量が20%以下に下がったら、画面を暗くして通知します。",
                    color = Palette.Ink, fontSize = 15.sp, lineHeight = 23.sp)
            } else {
                Text("毎晩22時に着信音を消し、翌朝に元の着信モードに戻します。",
                    color = Palette.Ink, fontSize = 15.sp, lineHeight = 23.sp)
                Text("翌朝に戻す時刻", color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (time in listOf("06:00", "07:00", "08:00")) {
                        Chip(time, time == end, Palette.Pine, onClick = { end = time }, horizontal = 12.dp, fontSize = 14.sp)
                    }
                }
            }
            TemplateSetup(needs[sample.macroName].orEmpty())
            PrimaryButton(if (battery) "電池節約をオンで追加" else "夜の静かモードをオンで追加", Modifier.fillMaxWidth()) {
                onUse(sample)
            }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("ほかの例を見る", Modifier.pressable(onClick = onBrowse).tapTarget().padding(horizontal = 6.dp),
                color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (onCreate != null) {
                Text("＋ 自分でつくる", Modifier.pressable(onClick = onCreate).tapTarget().padding(horizontal = 6.dp),
                    color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
    VibrationTrial()
}

@Composable
private fun TrialChoice(label: String, icon: Part, active: Boolean, onSelect: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(if (active) Palette.AmberBg else Palette.CardWhite)
        .then(if (active) Modifier.border(2.dp, Palette.Pine, shape) else Modifier)
        .pressable(selected = active, onClick = onSelect).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PartIcon(icon, Palette.Pine)
        Text(label, Modifier.weight(1f), color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        if (active) PartIcon(Part.CHECK, Palette.Pine, 18)
    }
}

// 本物の振動は、見本・自動化の実行・権限の要求とは独立した、本人が押した時の1回だけ。
@Composable
private fun VibrationTrial() {
    val context = LocalContext.current
    var hint by remember { mutableStateOf("この端末で1回だけ。設定は変わりません。") }
    Row(Modifier.fillMaxWidth().panel(16, Palette.CardWhite).pressable {
        hint = if (vibrateOnce(context)) "振動がないときは、端末の振動設定を確認してください。"
            else "この端末では振動を試せません。"
    }.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        PartIcon(Part.VIBRATE, Palette.Amber)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("短い振動を試す", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(hint, color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}

@Suppress("DEPRECATION")
private fun vibrateOnce(context: Context): Boolean = try {
    val vibrator = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else context.getSystemService(Vibrator::class.java)
    if (vibrator != null && vibrator.hasVibrator()) {
        vibrator.vibrate(VibrationEffect.createOneShot(80L, VibrationEffect.DEFAULT_AMPLITUDE))
        true
    } else false
} catch (_: SecurityException) {
    false
}
