package com.taigashinohara.kikkake

import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppPickerScreen(title: String, selected: String, onSelect: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val appsState = rememberApps()
    val apps = appsState ?: emptyList()
    var query by remember { mutableStateOf("") }
    val shown = Logic.visibleApps(apps, query)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("← もどる", color = Palette.Link, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onBack() }.tapTarget().padding(horizontal = 8.dp))
        }
        Text(title, color = Palette.Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("アプリをさがす") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Pine, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.InkSoft, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
        if (query.isBlank() && apps.size > shown.size) Text("一覧は200件まで。続きは上の検索で探せるよ", color = Palette.InkSoft, fontSize = 13.sp)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.pkg }) { app ->
                val sel = selected == app.pkg
                val iconBmp = remember(app.pkg) {
                    AppIconCache.get(app.pkg) ?: try {
                        val d = context.packageManager.getApplicationIcon(app.pkg)
                        val bmp = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bmp)
                        d.setBounds(0, 0, 72, 72); d.draw(canvas)
                        bmp.asImageBitmap().also { AppIconCache.put(app.pkg, it) }
                    } catch (e: Exception) { null }
                }
                Box(Modifier.fillMaxWidth().pressable(selected = sel) { onSelect(app.pkg) }.panel(16, if (sel) Palette.PineBg else Palette.CardWhite).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (iconBmp != null) Image(iconBmp, contentDescription = null, modifier = Modifier.size(32.dp))
                        Text(app.label, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, color = if (sel) Palette.Pine else Palette.Ink, fontSize = 15.sp)
                    }
                }
            }
        }
        if (appsState == null) Text("読み込み中…", color = Palette.InkSoft, fontSize = 13.sp)
        else if (apps.isEmpty()) Text("アプリ一覧が取得できませんでした", color = Palette.InkSoft, fontSize = 13.sp)
        else if (shown.isEmpty()) Text("「$query」に合うアプリが見つかりませんでした", color = Palette.InkSoft, fontSize = 13.sp)
    }
}

// ウィザードを抜ける前の確認。保存していない変更がある時だけ出す。
// 保存できない理由があれば「修正する」から該当する手順に戻す。
@Composable
fun WizardLeaveDialog(saveBlockedReason: String?, onSave: () -> Unit, onDiscard: () -> Unit, onContinue: () -> Unit, nameWarning: String? = null) {
    AlertDialog(
        onDismissRequest = onContinue,
        title = { Text("入力した内容をどうしますか？") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("保存しないで戻ると、いまの入力は消えます。")
                if (saveBlockedReason != null) Text("このままでは保存できません：$saveBlockedReason", color = Palette.Amber, fontSize = 13.sp)
                else if (nameWarning != null) Text(nameWarning, color = Palette.Amber, fontSize = 13.sp)
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = onDiscard) { Text("破棄する", color = Palette.Amber) }
                if (saveBlockedReason == null) TextButton(onClick = onSave) { Text("保存する") }
            }
        },
        dismissButton = { TextButton(onClick = onContinue) { Text(if (saveBlockedReason != null) "修正する" else "続ける") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WizardScreen(
    step: Int, triggerName: String, param: String, actions: List<ActionItem>, constraintName: String, name: String,
    isEditing: Boolean, onTrigger: (String) -> Unit, onParam: (String) -> Unit, onActions: (List<ActionItem>) -> Unit,
    constraintParam: String, onConstraintParam: (String) -> Unit, onOpenPicker: (String) -> Unit,
    onConstraint: (String) -> Unit, onName: (String) -> Unit, onNext: () -> Unit, onBack: () -> Unit, onSave: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onMessage: (String) -> Unit = {},
    draftEntry: @Composable () -> Unit = {},
    draftNote: String? = null,
    apps: List<AppEntry> = rememberApps().orEmpty(),
    draft: Macro = Macro(0L, name, TriggerType.valueOf(triggerName), param, actions, ConstraintType.valueOf(constraintName), constraintParam),
    nameWarning: String? = null,
    onFixStep: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    // 機器一覧は、許可して戻ってきたとき（画面の再開・許可の窓の結果）にも読み直す
    var btTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) btTick++ }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    val bondedDevices = remember(triggerName, btTick) {
        if (triggerName == TriggerType.BLUETOOTH.name) Engine.bondedBluetoothDevices(context) else emptyList()
    }
    // 機器が0件のままでも案内文が切り替わるよう、許可の状態も同じ合図で読み直して渡す
    val btGranted = remember(btTick) { Engine.hasBluetoothPermission(context) }
    val askBt = rememberPermissionRequester("bt") { btTick++ }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    val scroll = key(step) { rememberScrollState() }
    val scope = rememberCoroutineScope()
    val t = TriggerType.valueOf(triggerName)
    val issue = draft.configurationIssue()
    LaunchedEffect(step, issue) {
        if (step == 3 && issue != null) scroll.animateScrollTo(0)
    }
    // edge-to-edge なので、キーボードの分は自分で空ける（入力欄と下の「次へ／保存する」を隠さない）
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("① きっかけ" to Palette.Pine, "② やること" to Palette.Amber, "③ 仕上げ" to Palette.Brick).forEachIndexed { idx, (label, color) ->
                val active = idx + 1 == step
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth().height(5.dp).background(if (idx < step) Palette.Brick else Palette.Line, RoundedCornerShape(3.dp)))
                    Text(label, color = if (active) color else Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
        val entry = remember(step) { Animatable(0f) }
        LaunchedEffect(step) { entry.animateTo(1f, tween(180)) }
        Column(Modifier.weight(1f).graphicsLayer {
            translationY = 8.dp.toPx() * (1f - entry.value)
        }.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val condition = ConstraintType.valueOf(constraintName)
            var example by remember(step, condition, constraintParam) { mutableStateOf(0L) }
            if (step == 3 && issue != null) {
                Column(Modifier.fillMaxWidth().panel(16, Palette.BrickBg).padding(12.dp)) {
                    Text(issue.reason, color = Palette.Brick, fontWeight = FontWeight.Bold)
                    if (issue.step == 3) {
                        TextButton(onClick = { onConstraint(ConstraintType.NONE.name) }) {
                            Text("「${condition.label}」を外す", color = Palette.Brick)
                        }
                    } else {
                        TextButton(onClick = { onFixStep(issue.step) }) {
                            Text("「${issue.destination}」を修正", color = Palette.Brick)
                        }
                    }
                }
            }
            Karakuri(t, param, actions, condition, height = 108, preview = true,
                run = example, blocked = example < 0)
            if (step == 3 && issue == null && condition != ConstraintType.NONE) {
                Column {
                    Text("動きの見本（端末は操作しません）", color = Palette.InkSoft, fontSize = 13.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("条件に合う", example > 0, Palette.Pine, onClick = { example = kotlin.math.abs(example) + 1 })
                        Chip("見送る", example < 0, Palette.Brick, onClick = { example = -kotlin.math.abs(example) - 1 })
                    }
                    if (example != 0L) Text(if (example < 0) "条件に合わないとゲートで止まります。" else "条件に合うと順に動きます。",
                        color = Palette.Ink, fontSize = 13.sp)
                }
            }
            when (step) {
                1 -> {
                    draftEntry()
                    Text("いつ動かす？", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Pine)
                    Text("迷ったら、今選ばれているもののままで「次へ」を押してね。", color = Palette.InkSoft, fontSize = 14.sp, lineHeight = 22.sp)
                    TriggerGroups.forEach { g ->
                        Text(g, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Palette.InkSoft)
                        TriggerType.values().filter { it.group == g }.forEach { t ->
                            val selected = triggerName == t.name
                            Row(Modifier.fillMaxWidth().pressable(selected = selected) { if (!selected) onTrigger(t.name) }
                                .panel(16, if (selected) Palette.AmberBg else Palette.CardWhite)
                                .then(if (selected) Modifier.border(2.dp, Palette.Pine, RoundedCornerShape(16.dp)) else Modifier)
                                .padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        PartIcon(t.part, Palette.Pine, 19)
                                        Text(t.label, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Palette.Ink)
                                    }
                                    if (t.detail.isNotEmpty()) Text(t.detail, color = Palette.InkSoft, fontSize = 15.sp, lineHeight = 24.sp)
                                }
                                Box(Modifier.size(20.dp).border(if (selected) 6.dp else 1.dp, Palette.Pine, RoundedCornerShape(10.dp)))
                            }
                            if (selected) {
                                TriggerDetailEditor(t, param, apps, bondedDevices, onParam, onOpenPicker, onMessage,
                                    btGranted = btGranted, onRequestBt = askBt, needsTargetChoice = draft.needsTargetChoice)
                                if (issue?.step == 3) {
                                    Text(issue.reason, color = Palette.Brick, fontSize = 14.sp)
                                    TextButton(onClick = { onConstraint(ConstraintType.NONE.name) }) {
                                        Text("「${condition.label}」を外す", color = Palette.Brick)
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    Text("やることを上から順に実行", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Amber)
                    actions.forEachIndexed { index, item ->
                        key(index, item.type) {
                            Column(Modifier.fillMaxWidth().panel(20, Palette.AmberBg).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PartIcon(item.type.part, Palette.Amber, 19)
                                    Text(if (item.isMeetingDraft) "予定を確認して登録" else item.type.label, color = Palette.Amber, fontWeight = FontWeight.Bold)
                                }
                                if (item.type.detail.isNotEmpty() && !item.isMeetingDraft && item.type != ActionType.SCREEN_KEEP)
                                    Text(item.type.detail, color = Palette.InkSoft, fontSize = 14.sp)
                                ActionDetailEditor(item, apps, t, onParam = { value ->
                                    onActions(actions.mapIndexed { i, action -> if (i == index) action.copy(param = value) else action })
                                }, onOpenPicker = { onOpenPicker("action:$index") })
                                FlowRow {
                                    if (index > 0) TextButton(onClick = { onActions(actions.moved(index, index - 1)) }) { Text("上へ") }
                                    if (index < actions.lastIndex) TextButton(onClick = { onActions(actions.moved(index, index + 1)) }) { Text("下へ") }
                                    TextButton(onClick = { onActions(actions.filterIndexed { i, _ -> i != index }) }) { Text("外す") }
                                }
                            }
                        }
                    }
                    Text("やることを追加", fontWeight = FontWeight.Bold, color = Palette.Ink)
                    ActionGroups.forEach { group ->
                        if (group == "上級者向け") {
                            Box(Modifier.fillMaxWidth().pressable { showAdvanced = !showAdvanced }.panel(20, Palette.CardWhite).padding(16.dp)) {
                                Text(if (showAdvanced) "上級者向け（閉じる）" else "上級者向け（タップで開く）", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Palette.Brick)
                            }
                            if (!showAdvanced) return@forEach
                            Text("文の中の {date} {time} {weekday} {battery} は実行時の値に置き換わります。", color = Palette.InkSoft, fontSize = 13.sp)
                        } else {
                            Text(group, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Palette.InkSoft)
                        }
                        ActionType.entries.filter { it.group == group }.forEach { action ->
                            Box(Modifier.fillMaxWidth().pressable {
                                onActions(actions + ActionItem(action))
                                scope.launch { scroll.animateScrollTo(0) }
                            }.panel(20, Palette.CardWhite).padding(16.dp)) {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        PartIcon(action.part, Palette.Amber, 19)
                                        Text("＋ ${action.label}", fontWeight = FontWeight.Bold, color = Palette.Ink, fontSize = 15.sp)
                                    }
                                    if (action.detail.isNotEmpty()) Text(action.detail, color = Palette.InkSoft, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (draftNote != null) {
                        Box(Modifier.fillMaxWidth().panel(20, Palette.BrickBg).padding(16.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("端末AIの下書きです。確かめて保存してね", color = Palette.Brick, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                // 下の「できあがり」は文面を省くので、ここでは入力した値まで見せる
                                Text(Logic.summary(Macro(0L, "", t, param, actions, ConstraintType.valueOf(constraintName), constraintParam = constraintParam)), color = Palette.Ink, fontSize = 13.sp, lineHeight = 21.sp)
                                draftNote.lines().filter { it.isNotBlank() }.forEach { Text("・$it", color = Palette.Amber, fontSize = 13.sp, lineHeight = 21.sp) }
                            }
                        }
                    }
                    Text("名前と条件", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Brick)
                    OutlinedTextField(value = name, onValueChange = onName, label = { Text("名前（空なら自動でつきます）") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Pine, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.InkSoft, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
                    if (nameWarning != null) Text(nameWarning, color = Palette.Amber, fontSize = 14.sp, lineHeight = 21.sp)
                    if (name.isBlank() && draft.name.isNotBlank()) Text("自動で付く名前：${draft.name}", color = Palette.InkSoft, fontSize = 14.sp)
                    Text("条件（任意）", color = Palette.Ink, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ConstraintType.values().forEach { c ->
                            val selected = constraintName == c.name
                            Chip(c.label, selected, Palette.Brick, onClick = { onConstraint(c.name) }, fontSize = 13.sp, part = c.part)
                        }
                    }
                    Text("平日だけ＝月〜金／夜だけ＝21時〜朝6時", color = Palette.InkSoft, fontSize = 13.sp)
                    if (constraintName == ConstraintType.BATTERY_ABOVE.name) {
                        Text("何%以上で実行する？", color = Palette.Ink, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("50", "80", "100").forEach { v ->
                                val sel = (constraintParam.ifBlank { "50" }) == v
                                Chip("${v}%", sel, Palette.Brick, onClick = { onConstraintParam(v) }, horizontal = 14.dp, fontSize = 13.sp)
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().panel(20, Palette.CardWhite).padding(16.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("できあがり", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Palette.InkSoft)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                // プレビューには生のパラメータ文字列（sunset@35.6,… や曜日コード）を出さず、読める形に整形する（v2.13.0）
                                val trigLabel = when (t) {
                                    TriggerType.SUN_EVENT -> if (param.startsWith("sunrise")) "日の出" else "日の入り"
                                    TriggerType.TIME -> Logic.tileSummaryParts(draft).first
                                    TriggerType.LOCATION -> t.label + (param.split("@").getOrNull(2)?.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: "")
                                    TriggerType.WIFI_CONNECTED, TriggerType.BLUETOOTH -> when {
                                        param.isBlank() && draft.needsTargetChoice -> "${t.label}（未指定）"
                                        param.isBlank() || param == "*" -> "${t.label}（すべて）"
                                        t == TriggerType.WIFI_CONNECTED -> "Wi-Fi（$param）"
                                        else -> "Bluetooth（${bondedDevices.firstOrNull { it.second == param }?.first ?: "指定機器"}）"
                                    }
                                    TriggerType.APP_LAUNCH, TriggerType.APP_CLOSED -> Logic.tileSummaryParts(draft, apps).first
                                    TriggerType.NOTIFICATION_POSTED -> Logic.tileSummaryParts(draft, apps).first +
                                        param.substringAfter("|", "").let { if (it.isBlank()) "" else "に「$it」" }
                                    else -> t.label + if (param.isNotBlank()) "（$param）" else ""
                                }
                                FeedChip(trigLabel, Palette.PineBg, Palette.Pine, t.part)
                                Text("→", color = Palette.InkSoft)
                                actions.forEach { item ->
                                    val actLabel = when {
                                        item.type == ActionType.LAUNCH_APP && item.param.isNotBlank() ->
                                            "${item.type.label}（${Logic.appLabel(item.param, apps)}）"
                                        item.type == ActionType.SILENT && item.param.isBlank() -> "マナーモード（終了時刻なし）"
                                        item.type == ActionType.SILENT -> "マナーモード（${item.param}に元の着信モードに戻す）"
                                        item.type == ActionType.FLASHLIGHT -> Logic.shortAction(item)
                                        item.type == ActionType.SCREEN_KEEP && item.param == "reading" && t == TriggerType.APP_LAUNCH ->
                                            "消灯時間を延長し、アプリを離れたら戻す"
                                        item.type == ActionType.SCREEN_KEEP -> Logic.shortAction(item)
                                        item.isMeetingDraft -> "予定の日時と保存先を確認して登録"
                                        else -> item.type.label
                                    }
                                    FeedChip(actLabel, Palette.AmberBg, Palette.Amber, item.type.part)
                                }
                                if (ConstraintType.valueOf(constraintName) != ConstraintType.NONE) {
                                    FeedChip(ConstraintType.valueOf(constraintName).description(constraintParam), Palette.BrickBg, Palette.Brick, ConstraintType.valueOf(constraintName).part)
                                }
                            }
                        }
                    }
                    if (isEditing && onDelete != null) {
                        // 削除はタイルから外し、編集の中に畳んだ（危険な操作を主操作と並べない。v2.13.0）
                        Text("この自動化を削除する", color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.clickable { onDelete() }.tapTarget())
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onBack, shape = RoundedCornerShape(15.dp), modifier = Modifier.weight(1f)) { Text("もどる", fontSize = 15.sp, color = Palette.Pine) }
            if (step < 3) PrimaryButton("次へ", modifier = Modifier.weight(1f)) { onNext() }
            else PrimaryButton("保存する", modifier = Modifier.weight(1f), enabled = issue == null) { onSave() }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TriggerDetailEditor(
    trigger: TriggerType,
    param: String,
    apps: List<AppEntry>,
    bondedDevices: List<Pair<String, String>>,
    onParam: (String) -> Unit,
    onOpenPicker: (String) -> Unit,
    onMessage: (String) -> Unit,
    btGranted: Boolean = true,
    onRequestBt: () -> Unit = {},
    needsTargetChoice: Boolean = false
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (trigger) {
            TriggerType.TIME -> {
                val timePart = param.substringBefore("@")
                val tparts = timePart.split(":"); val curH = tparts.getOrNull(0)?.toIntOrNull() ?: 22; val curM = tparts.getOrNull(1)?.toIntOrNull() ?: 0
                fun setTime(h: Int, m: Int) {
                    val d = Logic.timeDaysOf(param)
                    val suffix = when {
                        d == null || d.size == 7 -> ""
                        d.isEmpty() -> "@"
                        else -> "@" + d.sorted().joinToString("")
                    }
                    onParam("%02d:%02d".format(Locale.ROOT, h, m) + suffix)
                }
                TimeChips("時刻", curH, curM, Palette.Pine, ::setTime)
                Text(if (Logic.timeDaysOf(param)?.isEmpty() == true) "曜日を1つ以上選んでください。このままだと保存できません" else "曜日（全部オンなら毎日）", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1 to "日", 2 to "月", 3 to "火", 4 to "水", 5 to "木", 6 to "金", 7 to "土").forEach { (d, label) ->
                        val curSet = Logic.timeDaysOf(param) ?: setOf(1, 2, 3, 4, 5, 6, 7)
                        val on = curSet.contains(d)
                        Chip(label, on, Palette.Pine, horizontal = 11.dp, fontSize = 13.sp, onClick = {
                            val ns = curSet.toMutableSet(); if (ns.contains(d)) ns.remove(d) else ns.add(d)
                            val suffix = when {
                                ns.isEmpty() -> "@"
                                ns.size == 7 -> ""
                                else -> "@" + ns.sorted().joinToString("")
                            }
                            onParam(timePart + suffix)
                        })
                    }
                }
            }
            TriggerType.SUN_EVENT -> {
                val mode = param.substringBefore("@"); val llPart = param.substringAfter("@", "")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("sunrise" to "日の出", "sunset" to "日の入り").forEach { (v, label) ->
                        Chip(label, mode == v, Palette.Pine, onClick = { onParam(v + if (llPart.isNotBlank()) "@$llPart" else "") })
                    }
                }
                UseHereButton(llPart.isNotBlank(), onMessage) { lat, lng -> onParam("$mode@$lat,$lng") }
                if (llPart.isBlank()) Text("場所が決まらないと、日の出・日の入りは計算できません", color = Palette.Amber, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            TriggerType.LOCATION -> {
                val lparts = param.split("@")
                val mode = lparts.getOrNull(0) ?: "arrive"; val llPart = lparts.getOrNull(1) ?: ""; val placeName = lparts.getOrNull(2) ?: ""
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("arrive" to "着いたら", "leave" to "離れたら").forEach { (v, label) ->
                        Chip(label, mode == v, Palette.Pine, onClick = { onParam("$v@$llPart@$placeName") })
                    }
                }
                UseHereButton(llPart.isNotBlank(), onMessage) { lat, lng -> onParam("$mode@$lat,$lng@$placeName") }
                OutlinedTextField(value = placeName, onValueChange = { onParam("$mode@$llPart@$it") }, label = { Text("場所の名前（例：家）") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Pine, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.Pine, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
                if (llPart.isBlank()) Text("場所が決まらないと動きません", color = Palette.Amber, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("画面を閉じても、この場所の出入りを見ます（半径200m）", color = Palette.InkSoft, fontSize = 13.sp)
            }
            TriggerType.BATTERY_LOW -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("10%", "20%", "30%", "50%").forEach { v ->
                        Chip(v, param == v, Palette.Pine, onClick = { onParam(v) })
                    }
                }
                Text("画面を閉じても動かすには、見守る設定が要ります", color = Palette.InkSoft, fontSize = 13.sp)
            }
            TriggerType.BATTERY_RISES -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("50%", "80%", "100%").forEach { v ->
                        Chip(v, param == v, Palette.Pine, onClick = { onParam(v) })
                    }
                }
                if (param == "100%") Text("99%で止まる端末でも知らせるため、99%から満充電として扱います。", color = Palette.InkSoft, fontSize = 13.sp)
                Text("画面を閉じても動かすには、見守る設定が要ります", color = Palette.InkSoft, fontSize = 13.sp)
            }
            TriggerType.WIFI_CONNECTED -> {
                OutlinedTextField(value = if (param == "*") "" else param, onValueChange = onParam,
                    label = { Text(if (needsTargetChoice) "家のWi-Fi名" else "Wi-Fi名（空ならすべて）") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Pine, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.InkSoft, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
                if (needsTargetChoice) {
                    Chip("すべて", param == "*", Palette.Pine, onClick = { onParam(if (param == "*") "" else "*") })
                    if (param.isBlank()) Text("家のWi-Fi名を入力するか、「すべて」を選んでください。", color = Palette.Brick, fontSize = 14.sp)
                    if (param == "*") Text("自宅以外のWi-Fiにも反応します。", color = Palette.Ink, fontSize = 14.sp)
                }
                // 今つながっている Wi-Fi 名を候補に出す（読めるときだけ）。家で設定するなら打たずに済む
                val currentWifi = remember { Engine.currentWifiName(context) }
                if (currentWifi != null) {
                    if (!param.trim().equals(currentWifi, ignoreCase = true)) Chip("今のWi-Fi：$currentWifi", false, Palette.Pine, onClick = { onParam(currentWifi) })
                } else if (param != "*" && !Engine.hasLocationPermission(context)) {
                    Text("名前で見分けるには正確な位置情報の許可が必要です。オンにしたあと案内します。", color = Palette.InkSoft, fontSize = 13.sp)
                }
                Text("Wi-Fiそのものにつながったときに動きます。ネットの本線がモバイルのままでも見ます。", color = Palette.InkSoft, fontSize = 13.sp)
                Text("画面を閉じても動かすには、見守る設定が要ります", color = Palette.InkSoft, fontSize = 13.sp)
            }
            TriggerType.BLUETOOTH -> {
                Text(if (needsTargetChoice) "車の機器を選択" else "つながったら動かす機器（選ばなければ全部）", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("すべて", param == "*" || (!needsTargetChoice && param.isBlank()), Palette.Pine, onClick = { onParam("*") })
                    bondedDevices.forEach { (devName, addr) ->
                        Chip(devName, param == addr, Palette.Pine, onClick = { onParam(addr) })
                    }
                }
                if (needsTargetChoice && param.isBlank()) Text("車の機器か「すべて」を選んでください。", color = Palette.Brick, fontSize = 14.sp)
                if (needsTargetChoice && param == "*") Text("イヤホンなど、車以外の機器にも反応します。", color = Palette.Ink, fontSize = 14.sp)
                if (bondedDevices.isEmpty()) {
                    if (btGranted) {
                        Text("ペアリング済みの機器がありません。", color = Palette.InkSoft, fontSize = 13.sp)
                    } else {
                        Text("機器を選び、接続を検出するには「近くのデバイス」の許可が要ります。", color = Palette.InkSoft, fontSize = 13.sp)
                        TapTarget(onClick = onRequestBt, pressStyle = true) {
                            Box(Modifier.clip(RoundedCornerShape(15.dp)).background(Palette.PineBg).padding(horizontal = 16.dp, vertical = 9.dp)) {
                                Text("許可して機器を出す", color = Palette.Pine, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
            TriggerType.APP_LAUNCH, TriggerType.APP_CLOSED -> {
                val selLabel = param.takeIf { it.isNotBlank() }?.let { Logic.appLabel(it, apps) }
                Box(Modifier.fillMaxWidth().pressable { onOpenPicker("trigger") }.panel(20, Palette.CardWhite).padding(16.dp)) {
                    Text(if (selLabel != null) "対象のアプリ：$selLabel（タップで変更）" else "アプリを選ぶ（必須）", fontWeight = FontWeight.Bold, color = Palette.Pine, fontSize = 15.sp)
                }
                Text("画面を閉じても動かすには、見守る設定が要ります", color = Palette.InkSoft, fontSize = 13.sp)
            }
            TriggerType.NOTIFICATION_POSTED -> {
                val npkg = param.substringBefore("|")
                val selLabel = npkg.takeIf { it.isNotBlank() }?.let { Logic.appLabel(it, apps) }
                Box(Modifier.fillMaxWidth().pressable { onOpenPicker("trigger") }.panel(20, Palette.CardWhite).padding(16.dp)) {
                    Text(if (selLabel != null) "対象のアプリ：$selLabel（タップで変更）" else "アプリを選ぶ（必須）", fontWeight = FontWeight.Bold, color = Palette.Pine, fontSize = 15.sp)
                }
                OutlinedTextField(value = param.substringAfter("|", ""), onValueChange = { onParam("$npkg|$it") }, label = { Text("キーワード（空なら全部の通知）") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Pine, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.Pine, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
                Text("メール・メッセージ・お支払いの通知も、ここで拾えます", color = Palette.InkSoft, fontSize = 13.sp)
            }
            TriggerType.NFC -> {
                val activity = context as? MainActivity
                DisposableEffect(activity) {
                    activity?.setNfcListener { id ->
                        if (id.isBlank()) onMessage("このタグは識別できません")
                        else {
                            onParam(id)
                            onMessage("このタグを覚えたよ")
                        }
                    }
                    onDispose { activity?.setNfcListener(null) }
                }
                Text(if (param.isBlank()) "タグをかざして覚える（必須）" else "覚えたタグ：$param", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("アプリを開いて、そのタグだけをかざしたときに動きます。別のタグでは動きません。", color = Palette.InkSoft, fontSize = 13.sp)
            }
            TriggerType.DND_STATE, TriggerType.POWER_SAVE, TriggerType.AIRPLANE -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("on" to "ONになったら", "off" to "OFFになったら").forEach { (v, label) ->
                        Chip(label, param == v, Palette.Pine, onClick = { onParam(v) })
                    }
                }
                Text("画面を閉じても動かすには、見守る設定が要ります", color = Palette.InkSoft, fontSize = 13.sp)
            }
            else -> {}
        }
    }
}

// 「今いる場所を使う」。許可がなければこの場で求め、通ったらそのまま現在地を入れる
@Composable
private fun UseHereButton(hasPoint: Boolean, onMessage: (String) -> Unit, onLocated: (Double, Double) -> Unit) {
    val context = LocalContext.current
    val located by rememberUpdatedState(onLocated)
    val message by rememberUpdatedState(onMessage)
    var denied by rememberSaveable { mutableStateOf(false) }
    // 測っている間（最大20秒）は文言で知らせ、重ねて押しても測り直さない。画面を離れたら測位も取り消す
    val scope = rememberCoroutineScope()
    var measuring by remember { mutableStateOf(false) }
    fun fill() {
        if (measuring) return
        measuring = true
        scope.launch {
            val point = try { Engine.currentLatLng(context) } finally { measuring = false }
            if (point != null) located(point.first, point.second)
            else message("現在地を取れませんでした。端末の位置情報がオンか確かめて、もう一度押してね")
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (Engine.hasLocationPermission(context)) fill()
        else {
            denied = true
            onMessage("「正確な位置情報」の許可が要ります。もう一度押してね")
        }
    }
    Box(Modifier.fillMaxWidth().pressable {
        val activity = context as? android.app.Activity
        when {
            Engine.hasLocationPermission(context) -> fill()
            // 何度も断ると許可の窓が出なくなるので、そのときは設定画面を開く
            denied && activity?.shouldShowRequestPermissionRationale(android.Manifest.permission.ACCESS_FINE_LOCATION) == false ->
                PermNav.openSettings(context, PermNav.appDetailsIntent(context))
            else -> launcher.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }.panel(20, Palette.CardWhite).padding(16.dp)) {
        Text(
            when {
                measuring -> "現在地を測っています…"
                hasPoint -> "場所は設定済み（タップで更新）"
                else -> "今いる場所を使う（必須）"
            },
            fontWeight = FontWeight.Bold, color = Palette.Pine, fontSize = 15.sp
        )
    }
}

@Composable
private fun TimeChips(label: String, hour: Int, minute: Int, accent: Color, onChange: (Int, Int) -> Unit) {
    val hourState = rememberLazyListState(initialFirstVisibleItemIndex = (hour - 1).coerceIn(0, 23))
    val minState = rememberLazyListState(initialFirstVisibleItemIndex = (minute / 5 - 1).coerceIn(0, 11))
    Text("$label：${"%02d:%02d".format(Locale.ROOT, hour, minute)}", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    LazyRow(state = hourState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items((0..23).toList()) { h ->
            Chip("${h}時", hour == h, accent, onClick = { onChange(h, minute) }, horizontal = 12.dp, fontSize = 13.sp)
        }
    }
    LazyRow(state = minState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items((0..55 step 5).toList()) { m ->
            Chip("${m}分", minute == m, accent, onClick = { onChange(hour, m) }, horizontal = 12.dp, fontSize = 13.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionDetailEditor(item: ActionItem, apps: List<AppEntry>, trigger: TriggerType, onParam: (String) -> Unit, onOpenPicker: () -> Unit) {
    val action = item.type
    Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (item.isMeetingDraft) {
            Text("通知から予定の作成画面を開きます。仮の日時は今から1時間です。日時と保存先を確認し、必要なときだけ保存してください。", color = Palette.Ink, fontSize = 14.sp)
            return@Column
        }
        when (action) {
            ActionType.SILENT -> {
                val timed = item.param.isNotBlank()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("終了時刻なし", !timed, Palette.Amber, onClick = { onParam("") })
                    Chip("時刻を決める", timed, Palette.Amber, onClick = { if (!timed) onParam("07:00") })
                }
                if (timed) {
                    val time = Logic.readTime(item.param)
                    TimeChips("終了時刻", time?.hour ?: 7, time?.minute ?: 0, Palette.Amber) { h, m ->
                        onParam("%02d:%02d".format(Locale.ROOT, h, m))
                    }
                    Text("次にこの時刻を迎えたとき、元の着信モードに戻します。", color = Palette.Ink, fontSize = 14.sp)
                } else {
                    Text("解除するまでマナーモードが続きます。", color = Palette.Ink, fontSize = 14.sp)
                }
            }
            ActionType.FLASHLIGHT -> {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("点灯のみ", item.param == "on", Palette.Amber, onClick = { onParam("on") })
                    Chip("点灯と消灯を切替", item.param != "on", Palette.Amber, onClick = { onParam("") })
                }
                if (item.param == "on") Text("すでに点いているときは、そのままにします。", color = Palette.Ink, fontSize = 14.sp)
            }
            ActionType.SCREEN_KEEP -> {
                val reading = item.param == "reading"
                if (trigger == TriggerType.APP_LAUNCH || reading) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("消灯時間を延長", reading, Palette.Amber, onClick = { onParam("reading") })
                        Chip("延長と復元を切替", !reading, Palette.Amber, onClick = { onParam("toggle") })
                    }
                }
                val note = when {
                    !reading -> "実行するたびに、消灯時間の延長と復元を切り替えます。"
                    trigger == TriggerType.APP_LAUNCH -> "対象のアプリを開いている間だけ延長し、離れると元に戻します。手動実行はできません。"
                    else -> "このきっかけでは「延長と復元を切替」を選んでください。読書中だけ延長する場合は、①で「アプリを開いたら」を選んでください。"
                }
                Text(note, color = Palette.Ink, fontSize = 14.sp)
            }
            ActionType.NOTIFICATION -> OutlinedTextField(value = item.param, onValueChange = onParam, label = { Text("通知の文（空なら「実行しました」）") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Amber, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.InkSoft, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
            ActionType.SPEAK -> OutlinedTextField(value = item.param, onValueChange = onParam, label = { Text("読み上げる文（空なら「実行しました」）") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Amber, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.InkSoft, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
            ActionType.LAUNCH_APP -> {
                val selLabel = item.param.takeIf { it.isNotBlank() }?.let { Logic.appLabel(it, apps) }
                Box(Modifier.fillMaxWidth().pressable { onOpenPicker() }.panel(20, Palette.CardWhite).padding(16.dp)) {
                    Text(if (selLabel != null) "起動するアプリ：$selLabel（タップで変更）" else "起動するアプリを選ぶ（必須）", fontWeight = FontWeight.Bold, color = Palette.Amber, fontSize = 15.sp)
                }
            }
            ActionType.WALLPAPER -> {
                Text("壁紙の色", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("黒", "白", "ピンク", "水色", "紫", "オレンジ").forEach { v ->
                        val sel = item.param.ifBlank { "黒" } == v
                        Chip(v, sel, Palette.Amber, onClick = { onParam(v) }, horizontal = 14.dp, fontSize = 13.sp)
                    }
                }
            }
            ActionType.REPEAT -> {
                Text("繰り返す回数", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("2回", "3回", "5回").forEach { v ->
                        val sel = item.param.ifBlank { "2回" } == v
                        Chip(v, sel, Palette.Amber, onClick = { onParam(v) }, horizontal = 14.dp, fontSize = 13.sp)
                    }
                }
            }
            ActionType.WAIT -> {
                Text("待つ長さ", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("10秒", "30秒", "1分", "5分").forEach { v ->
                        val sel = item.param.ifBlank { "30秒" } == v
                        Chip(v, sel, Palette.Amber, onClick = { onParam(v) }, horizontal = 14.dp, fontSize = 13.sp)
                    }
                }
            }
            else -> {
                val fieldLabel = when (action) {
                    ActionType.OPEN_URL -> "開くURL"
                    ActionType.SHARE_TEXT -> "共有するテキスト"
                    ActionType.SMS_COMPOSE -> "メッセージの本文"
                    ActionType.CALENDAR_ADD -> "予定のタイトル"
                    ActionType.MEMO_SAVE -> "保存するメモ"
                    ActionType.CLIPBOARD_COPY -> "コピーするテキスト"
                    ActionType.WEB_REQUEST -> "送るURL（https://…）"
                    ActionType.AI_ASK -> "AIへの質問"
                    ActionType.VIDEO_PLAY -> "動画のURL"
                    ActionType.PLAYLIST_PLAY -> "プレイリストのURL"
                    ActionType.WIDGET_SET -> "表示する文字"
                    ActionType.COMMAND_RUN -> "コマンド"
                    ActionType.JS_RUN -> "JavaScript"
                    else -> null
                }
                if (fieldLabel != null) {
                    OutlinedTextField(value = item.param, onValueChange = onParam, label = { Text(fieldLabel) }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Amber, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.Amber, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
                }
            }
        }
    }
}
