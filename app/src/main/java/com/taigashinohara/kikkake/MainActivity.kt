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
import android.widget.Toast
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
import androidx.compose.ui.semantics.semantics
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

object Palette {
    var Paper = Color(0xFFFFFBF7)
    var Ink = Color(0xFF26221F)
    var InkSoft = Color(0xFF554D44)
    var Pink = Color(0xFFC2185B); var PinkBg = Color(0xFFFCE7F1)
    var Orange = Color(0xFFE65100); var OrangeBg = Color(0xFFFFEDD9)
    var Purple = Color(0xFF6A1B9A); var PurpleBg = Color(0xFFF1E6F7)
    var Sky = Color(0xFF0277BD); var SkyBg = Color(0xFFE0F2FB)
    var CardWhite = Color(0xFFFFFFFF)
    var Line = Color(0xFFEDE6DA)
    var GlassHi = Color.White.copy(alpha = 0.75f)
    var GlassLo = Color.White.copy(alpha = 0.15f)
    var GlassCard = Color.White.copy(alpha = 0.58f)
    // Simple Glass v1.1「やんわりグラデーション」：読み物ガラスは上62%→下54%（平均58%）
    var GlassCardTop = Color.White.copy(alpha = 0.62f)
    var GlassCardBottom = Color.White.copy(alpha = 0.54f)
    var InputFace = Color.White.copy(alpha = 0.84f)
    // 背景の光は主役ピンクの濃淡だけに統一（v2.12.0：色に意味のない虹色の光をやめる）
    var BlobA = Color(0xFFF8BBD0)
    var BlobB = Color(0xFFFCE7F1)
    var BlobC = Color(0xFFF5A8C0)

    fun applyDark(dark: Boolean) {
        this.dark = dark
        if (dark) {
            Paper = Color(0xFF1B1713); Ink = Color(0xFFF3EDE6); InkSoft = Color(0xFFD8CFC2)
            Pink = Color(0xFFF78FB8); PinkBg = Color(0xFF3D2230)
            Orange = Color(0xFFFFAB7A); OrangeBg = Color(0xFF402A1C)
            Purple = Color(0xFFCE9BE8); PurpleBg = Color(0xFF2F2140)
            Sky = Color(0xFF7CC7F0); SkyBg = Color(0xFF1D3242)
            CardWhite = Color(0xFF292219); Line = Color(0xFF3A322A)
            GlassHi = Color.White.copy(alpha = 0.38f); GlassLo = Color.White.copy(alpha = 0.06f)
            GlassCard = Color.White.copy(alpha = 0.16f)
            GlassCardTop = Color.White.copy(alpha = 0.19f)
            GlassCardBottom = Color.White.copy(alpha = 0.13f)
            InputFace = Color.White.copy(alpha = 0.20f)
            BlobA = Color(0xFF4E2438); BlobB = Color(0xFF3D2230); BlobC = Color(0xFF5A2A40)
        } else {
            Paper = Color(0xFFFFFBF7); Ink = Color(0xFF26221F); InkSoft = Color(0xFF554D44)
            Pink = Color(0xFFC2185B); PinkBg = Color(0xFFFCE7F1)
            Orange = Color(0xFFE65100); OrangeBg = Color(0xFFFFEDD9)
            Purple = Color(0xFF6A1B9A); PurpleBg = Color(0xFFF1E6F7)
            Sky = Color(0xFF0277BD); SkyBg = Color(0xFFE0F2FB)
            CardWhite = Color.White; Line = Color(0xFFEDE6DA)
            GlassHi = Color.White.copy(alpha = 0.75f); GlassLo = Color.White.copy(alpha = 0.15f)
            GlassCard = Color.White.copy(alpha = 0.58f)
            GlassCardTop = Color.White.copy(alpha = 0.62f); GlassCardBottom = Color.White.copy(alpha = 0.54f)
            InputFace = Color.White.copy(alpha = 0.84f)
            BlobA = Color(0xFFF8BBD0); BlobB = Color(0xFFFCE7F1); BlobC = Color(0xFFF5A8C0)
        }
    }
    val OnSolid: Color
        get() = if (dark) Color(0xFF1B1713) else Color.White

    private var dark = false

}

// Liquid Glass風：半透明の面＋上辺のハイライトふち＋ぼかした色の光
// 読み物ガラス（GlassCard）は Simple Glass v1.1 のやんわりグラデーション（上→下・同系色・段差約8pt）で塗る
fun Modifier.glass(radius: Int, color: Color): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    val base = if (color == Palette.GlassCard) {
        this.clip(shape).background(Brush.verticalGradient(listOf(Palette.GlassCardTop, Palette.GlassCardBottom)))
    } else if (color.alpha < 1f) {
        this.clip(shape).background(Brush.verticalGradient(listOf(color.copy(alpha = minOf(1f, color.alpha + 0.04f)), color.copy(alpha = maxOf(0f, color.alpha - 0.04f)))))
    } else {
        this.clip(shape).background(tintBrush(color))
    }
    return base.border(1.dp, Brush.verticalGradient(listOf(Palette.GlassHi, Palette.GlassLo)), shape)
}

fun Color.lerpWhite(f: Float): Color = androidx.compose.ui.graphics.lerp(this, Color.White, f)
fun Color.lerpBlack(f: Float): Color = androidx.compose.ui.graphics.lerp(this, Color.Black, f)
// 役割色ベタのやんわりグラデーション（Simple Glass v1.1：白+8%→黒-4%）
fun solidBrush(color: Color) = Brush.verticalGradient(listOf(color.lerpWhite(0.08f), color.lerpBlack(0.04f)))
// 淡色ティント面のやんわりグラデーション（上に白6%→下はそのまま）
fun tintBrush(color: Color) = Brush.verticalGradient(listOf(color.lerpWhite(0.06f), color))

// 押した瞬間に少し沈むフィードバック（状態の完全性・SG-8）。面より前に置いて全体を縮める
@Composable
fun Modifier.pressable(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    return this.scale(if (pressed && enabled) 0.98f else 1f)
        .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
}

// 主ボタン：役割色ベタ＋やんわりグラデーション（ガラス化しない）
@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(999.dp))
            .background(if (enabled) solidBrush(Palette.Pink) else tintBrush(Palette.Line))
            .pressable(enabled = enabled) { onClick() }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (enabled) Palette.OnSolid else Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
}

@Composable
fun AppBackground() {
    // 光は放射グラデーション（中心→透明）で描く。blur はレイヤーの端で切れて硬い継ぎ目になるため使わない（v1.5.2）
    val base = Brush.verticalGradient(listOf(Palette.Paper, androidx.compose.ui.graphics.lerp(Palette.Paper, Palette.PinkBg, 0.38f), androidx.compose.ui.graphics.lerp(Palette.Paper, Palette.PinkBg, 0.30f)))
    Box(Modifier.fillMaxSize().background(base)) {
        Box(Modifier.size(430.dp).offset(x = (-110).dp, y = (-90).dp).background(Brush.radialGradient(listOf(Palette.BlobA, Color.Transparent))))
        Box(Modifier.size(380.dp).offset(x = 230.dp, y = 590.dp).background(Brush.radialGradient(listOf(Palette.BlobB, Color.Transparent))))
        Box(Modifier.size(400.dp).offset(x = 110.dp, y = 430.dp).background(Brush.radialGradient(listOf(Palette.BlobC, Color.Transparent))))
        Box(Modifier.size(360.dp).offset(x = (-90).dp, y = 670.dp).background(Brush.radialGradient(listOf(Palette.BlobA, Color.Transparent))))
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Engine.ensureChannel(this)
        lifecycleScope.launch(Dispatchers.IO) { StateStore(this@MainActivity).migrateAiKey() }
        MonitorWorker.enqueue(this)
        setContent {
            val dark = isSystemInDarkTheme()
            Palette.applyDark(dark)
            MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Palette.Pink, background = Palette.Paper, surface = Palette.CardWhite) else lightColorScheme(primary = Palette.Pink, background = Palette.Paper, surface = Palette.CardWhite)) {
                Surface(Modifier.fillMaxSize(), color = Color.Transparent) { Box(Modifier.fillMaxSize()) { AppBackground(); KikkakeApp() } }
            }
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        Engine.rescheduleAll(this)
        DeviceMonitorService.refresh(this)
        refreshNfcReader(fromPostResume = true)
    }

    override fun onPause() {
        runCatching { nfcAdapter()?.disableReaderMode(this) }
        super.onPause()
    }

    private var nfcListener: ((String) -> Unit)? = null

    fun setNfcListener(listener: ((String) -> Unit)?) {
        nfcListener = listener
        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) refreshNfcReader(fromPostResume = true)
    }

    fun refreshNfcReader(fromPostResume: Boolean = false) {
        if (!fromPostResume && !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val nfc = nfcAdapter() ?: return
        val listening = nfcListener != null
        val hasMacros = MacroStore(this).load().any { it.enabled && it.trigger == TriggerType.NFC }
        if (!listening && !hasMacros) {
            runCatching { nfc.disableReaderMode(this) }
            return
        }
        val technologies = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V or NfcAdapter.FLAG_READER_NFC_BARCODE
        runCatching {
            nfc.enableReaderMode(this, { tag ->
                val id = tag.id?.joinToString("") { "%02X".format(it) }.orEmpty()
                val capture = nfcListener
                if (capture != null) android.os.Handler(android.os.Looper.getMainLooper()).post { capture(id) }
                else Engine.onNfcTag(applicationContext, id)
            }, technologies, null)
        }
    }

    private fun nfcAdapter(): NfcAdapter? =
        getSystemService(android.nfc.NfcManager::class.java)?.defaultAdapter

}

data class AppEntry(val label: String, val pkg: String)

// アプリアイコンのキャッシュ（v2.11.0）：選択画面を開くたびに作り直さない
val AppIconCache = LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(300)

fun loadInstalledApps(context: Context): List<AppEntry> {
    return try {
        val pm = context.packageManager
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }
            .filter { it != context.packageName }
            .distinct()
            // 1件の取得失敗で一覧全体が空にならないよう、アプリごとに守る
            .mapNotNull { pkg -> runCatching { AppEntry(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(), pkg) }.getOrNull() }
            .sortedBy { it.label }
    } catch (e: Exception) { emptyList() }
}

// アプリ一覧は裏で読み込む（v2.10.0）。以前は画面を開く瞬間に全アプリを同期で数えて固まっていた。
// 戻り値が null の間は読み込み中。
@Composable
fun rememberApps(): List<AppEntry>? {
    val context = LocalContext.current
    var apps by remember(context) { mutableStateOf<List<AppEntry>?>(null) }
    LaunchedEffect(context) {
        apps = withContext(Dispatchers.IO) { loadInstalledApps(context) }
    }
    return apps
}

private data class ActionConfirmation(val macro: Macro?, val title: String, val button: String, val onConfirm: (Macro) -> Unit)

@Composable
private fun DangerousActionExplanations(actions: List<ActionItem>) {
    Column(Modifier.heightIn(max = 250.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.filter { it.type.needsActivationConfirmation }.forEach { item ->
            val explanation = when (item.type) {
                ActionType.WEATHER_NOTIFY -> "おおよその位置を Open-Meteo に送ります。"
                ActionType.WEB_REQUEST -> "次の送信先にアクセスします。 ${item.param}"
                else -> item.param
            }
            Text(item.type.label, fontWeight = FontWeight.Bold)
            Text(explanation)
        }
    }
}

private val actionListSaver = listSaver<List<ActionItem>, String>(
    save = { list -> list.flatMap { listOf(it.type.name, it.param) } },
    restore = { list -> list.chunked(2).map { ActionItem(ActionType.valueOf(it[0]), it[1]) } }
)

@Composable
fun KikkakeApp() {
    val context = LocalContext.current
    val store = remember { MacroStore(context) }
    val stateStore = remember { StateStore(context) }
    var macros by remember { mutableStateOf(store.load()) }
    var runLog by remember { mutableStateOf(stateStore.recentRuns()) }
    var monitoringEnabled by remember { mutableStateOf(stateStore.deviceMonitoringEnabled) }
    val monitoringRunning by DeviceMonitorService.running.collectAsState()
    fun setMonitoring(enabled: Boolean) {
        monitoringEnabled = enabled
        stateStore.deviceMonitoringEnabled = enabled
        DeviceMonitorService.refresh(context)
    }

    DisposableEffect(store, stateStore) {
        val stopMacros = store.observe { macros = store.load() }
        val stopState = stateStore.observe { key ->
            if (key == "runLog") runLog = stateStore.recentRuns()
            if (key == "deviceMonitoringEnabled") monitoringEnabled = stateStore.deviceMonitoringEnabled
        }
        onDispose { stopMacros(); stopState() }
    }
    // v2.7.0：初回でも講義を挟まずフィード直行（C-2）。試し置きはフィード先頭のカードで受ける
    var screen by rememberSaveable { mutableStateOf("feed") }
    var bookmarksReturn by rememberSaveable { mutableStateOf("feed") }
    var trialDone by remember { mutableStateOf(stateStore.trialDone) }
    var tryNowId by remember { mutableStateOf(-1L) }
    // フィードのブックマーク（テンプレの macroName の集合、v2.8.0）
    var bookmarks by remember { mutableStateOf(stateStore.bookmarks) }
    // 「今日のおすすめ」（カレンダー連動の出し分け、v2.14.0）。既定OFF、ONはカスタマイズ画面から
    var dayFeedEnabled by remember { mutableStateOf(stateStore.dayFeedEnabled) }
    val toggleBookmark: (Template) -> Unit = { t ->
        val next = if (t.macroName in bookmarks) bookmarks - t.macroName else bookmarks + t.macroName
        bookmarks = next
        stateStore.bookmarks = next
    }
    var resumeTick by remember { mutableIntStateOf(0) }
    var highlightId by remember { mutableStateOf(-1L) }
    var pickerTarget by rememberSaveable { mutableStateOf("") }
    val snackbarHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { resumeTick++; macros = store.load() } }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    // 通知許可は、最初の自動化ができてから頼む（UX-15）
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { resumeTick++ }
    var askedForNotifications by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(screen, macros, monitoringEnabled) {
        val needsNotifications = monitoringEnabled || macros.any { m -> m.enabled && m.actions.any { it.type.needsRunNotification } }
        if ((screen == "home" || screen == "customize") && needsNotifications && !askedForNotifications &&
            Build.VERSION.SDK_INT >= 33 && !Engine.hasNotificationPermission(context)) {
            askedForNotifications = true
            permLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var editingId by rememberSaveable { mutableStateOf(-1L) }
    var wTrigger by rememberSaveable { mutableStateOf(TriggerType.TIME.name) }
    var wParam by rememberSaveable { mutableStateOf("22:00") }
    var wActions by rememberSaveable(stateSaver = actionListSaver) { mutableStateOf(listOf(ActionItem(ActionType.NOTIFICATION))) }
    var wConstraintParam by rememberSaveable { mutableStateOf("") }
    var permGuide by remember { mutableStateOf<Macro?>(null) }
    var showImport by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importPreview by remember { mutableStateOf<List<Macro>?>(null) }
    var importError by remember { mutableStateOf(false) }
    var confirmEnable by remember { mutableStateOf<Macro?>(null) }
    var confirmTest by remember { mutableStateOf<Macro?>(null) }
    var confirmTemplate by remember { mutableStateOf<Macro?>(null) }
    var confirmWizard by remember { mutableStateOf<Macro?>(null) }
    var showAiSettings by remember { mutableStateOf(false) }
    var aiKeyInput by remember { mutableStateOf("") }
    var aiKeySet by remember { mutableStateOf(false) }
    var aiKeyError by remember { mutableStateOf(false) }
    var savingAiKey by remember { mutableStateOf(false) }
    var wConstraint by rememberSaveable { mutableStateOf(ConstraintType.NONE.name) }
    var wName by rememberSaveable { mutableStateOf("") }
    var wStep by rememberSaveable { mutableIntStateOf(1) }

    fun afterMacroChange(id: Long) {
        Engine.syncAlarm(context, id)
        DeviceMonitorService.refresh(context)
        (context as? MainActivity)?.refreshNfcReader()
    }

    fun setMacroEnabled(id: Long, enabled: Boolean) {
        macros = store.update { list -> list.map { if (it.id == id) it.copy(enabled = enabled) else it } }
        afterMacroChange(id)
    }
    fun startWizard(m: Macro?) {
        if (m != null) {
            editingId = m.id; wTrigger = m.trigger.name; wParam = m.triggerParam.ifBlank { if (m.trigger == TriggerType.TIME) "22:00" else "" }
            wActions = m.actions
            wConstraintParam = m.constraintParam
            wConstraint = m.constraintType.name; wName = m.name
        } else {
            editingId = -1L; wTrigger = TriggerType.TIME.name; wParam = "22:00"
            wActions = listOf(ActionItem(ActionType.NOTIFICATION)); wConstraint = ConstraintType.NONE.name; wConstraintParam = ""; wName = ""
        }
        wStep = 1; screen = "wizard"
    }

    fun runTest(m: Macro) {
        // 声で知らせる等の完了待ちがあるため、テストはバックグラウンドで実行する
        scope.launch {
            val result = withContext(Dispatchers.IO) { Engine.executeTest(context, m) }
            snackbarHost.showSnackbar(result.message)
        }
    }

    // 削除は編集画面（ウィザード）の中から行う。消しても「元に戻す」で取り消せる（v2.13.0でタイルから移設）
    fun testWithConfirmation(macro: Macro) {
        if (macro.actions.any { it.type.needsActivationConfirmation }) confirmTest = macro else runTest(macro)
    }

    fun deleteMacro(m: Macro) {
        macros = store.update { it.filter { entry -> entry.id != m.id } }
        afterMacroChange(m.id)
        scope.launch {
            val res = snackbarHost.showSnackbar("「${m.name}」を消したよ", actionLabel = "元に戻す", duration = SnackbarDuration.Short)
            if (res == SnackbarResult.ActionPerformed) {
                macros = store.update { list -> if (list.any { it.id == m.id }) list else list + m }
                afterMacroChange(m.id)
            }
        }
    }

    fun wizardDraft(): Macro {
        val t = TriggerType.valueOf(wTrigger)
        val items = wActions
        val nm = wName.ifBlank { Logic.autoName(t, items) }
        val constraint = ConstraintType.valueOf(wConstraint)
        // 編集中に自動化が消えた（元に戻す・復元など）ときは、落ちずに新規として保存する
        val current = if (editingId > 0) macros.firstOrNull { it.id == editingId } else null
        return if (current != null) {
            current.copy(name = nm, trigger = t, triggerParam = wParam, actions = items, constraintType = constraint, constraintParam = wConstraintParam)
        } else {
            Macro(id = System.currentTimeMillis(), name = nm, trigger = t, triggerParam = wParam, actions = items, constraintType = constraint, constraintParam = wConstraintParam, enabled = true)
        }
    }

    fun addMacro(draft: Macro, message: String) {
        val (all, created) = store.add(listOf(draft))
        macros = all
        val m = created.single()
        afterMacroChange(m.id)
        if (missingPermKeys(context, listOf(m)).isNotEmpty()) permGuide = m
        highlightId = m.id
        tryNowId = m.id
        scope.launch {
            val idx = macros.indexOfFirst { it.id == m.id }
            // ヘッダー分を概算でずらして新規カードへ寄せる
            listState.animateScrollToItem(if (idx >= 0) idx / 2 + 1 else 1)
            snackbarHost.showSnackbar(message)
        }
    }

    fun persistWizard(draft: Macro) {
        if (editingId > 0 && macros.any { it.id == editingId }) {
            macros = store.update { list -> list.map { if (it.id == editingId) draft else it } }
            afterMacroChange(editingId)
            if (draft.enabled && missingPermKeys(context, listOf(draft)).isNotEmpty()) permGuide = draft
            Toast.makeText(context, "直したよ", Toast.LENGTH_SHORT).show()
        } else {
            addMacro(draft, "作れたよ！「${draft.name}」")
        }
        confirmWizard = null
        screen = "home"
    }

    if (pickerTarget.isNotEmpty()) {
        BackHandler { pickerTarget = "" }
        val actionIndex = pickerTarget.substringAfter("action:", "").toIntOrNull()
        val triggerSelection = pickerTarget == "trigger"
        AppPickerScreen(
            title = when {
                !triggerSelection -> "どのアプリを起動する？"
                wTrigger == TriggerType.APP_CLOSED.name -> "どのアプリを閉じたら？"
                wTrigger == TriggerType.NOTIFICATION_POSTED.name -> "どのアプリの通知？"
                else -> "どのアプリを開いたら？"
            },
            selected = if (triggerSelection) wParam.substringBefore("|") else actionIndex?.let { wActions.getOrNull(it)?.param }.orEmpty(),
            onSelect = { pkg ->
                if (triggerSelection) {
                    val keyword = wParam.substringAfter("|", "")
                    wParam = if (wTrigger == TriggerType.NOTIFICATION_POSTED.name && keyword.isNotBlank()) "$pkg|$keyword" else pkg
                } else {
                    wActions = wActions.mapIndexed { index, item -> if (index == actionIndex) item.copy(param = pkg) else item }
                }
                pickerTarget = ""
            },
            onBack = { pickerTarget = "" }
        )
        return
    }

    if (screen == "wizard") {
        BackHandler { if (wStep > 1) wStep-- else screen = "home" }
        WizardScreen(
            step = wStep, triggerName = wTrigger, param = wParam, actions = wActions,
            constraintName = wConstraint, name = wName, isEditing = editingId > 0,
            onTrigger = { wTrigger = it; wParam = when (it) { TriggerType.TIME.name -> "22:00"; TriggerType.BATTERY_LOW.name -> "20%"; TriggerType.BATTERY_RISES.name -> "80%"; TriggerType.SUN_EVENT.name -> "sunset"; TriggerType.LOCATION.name -> "arrive"; TriggerType.DND_STATE.name, TriggerType.POWER_SAVE.name, TriggerType.AIRPLANE.name -> "on"; else -> "" } },
            onParam = { wParam = it },
            onActions = { wActions = it },
            constraintParam = wConstraintParam, onConstraintParam = { wConstraintParam = it },
            onOpenPicker = { pickerTarget = it },
            onConstraint = { wConstraint = it }, onName = { wName = it },
            onDelete = if (editingId > 0) { { val m = macros.find { it.id == editingId }; if (m != null) { deleteMacro(m); screen = "home" } } } else null,
            onNext = { if (wStep < 3) wStep++ },
            onBack = { if (wStep > 1) wStep-- else screen = "home" },
            onSave = {
                val draft = wizardDraft()
                if (draft.enabled && draft.actions.any { it.type.needsActivationConfirmation }) confirmWizard = draft
                else persistWizard(draft)
            }
        )
        confirmWizard?.let { draft ->
            AlertDialog(
                onDismissRequest = { confirmWizard = null },
                title = { Text("この動作を保存しますか？") },
                text = { DangerousActionExplanations(draft.actions) },
                confirmButton = { TextButton(onClick = { persistWizard(draft) }) { Text("確認して保存") } },
                dismissButton = { TextButton(onClick = { confirmWizard = null }) { Text("やめる") } }
            )
        }
        return
    }

    if (screen == "help") {
        BackHandler { screen = "home" }
        HelpScreen(onBack = { screen = "home" })
        return
    }

    permGuide?.let { g -> PermGuideDialog(macro = g, tick = resumeTick, onClose = { permGuide = null }, onBackToFeed = { permGuide = null; screen = "feed" }, onStartMonitoring = { setMonitoring(true) }) }
    if (showImport) {
        val preview = importPreview
        AlertDialog(
            onDismissRequest = { showImport = false },
            title = { Text(if (preview == null) "自動化を読み込む" else "読み込む内容を確認") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (preview == null) {
                        Text("書き出した文を貼り付けてください。追加される自動化はオフの状態になります。")
                        OutlinedTextField(value = importText, onValueChange = { importText = it; importError = false },
                            modifier = Modifier.fillMaxWidth().height(140.dp), isError = importError)
                        if (importError) Text("読み込めませんでした。書き出した文を確認してください。")
                    } else {
                        LazyColumn(Modifier.heightIn(max = 250.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(preview) { macro ->
                                Column {
                                    Text(macro.name, fontWeight = FontWeight.Bold)
                                    Text("きっかけ：${macro.trigger.label} ${macro.triggerParam}")
                                    macro.actions.forEach { item ->
                                        Text(item.type.label + if (item.param.isNotBlank()) "：${item.param}" else "")
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (preview == null) {
                        importPreview = importJson(importText)?.takeIf { it.isNotEmpty() }
                        importError = importPreview == null
                    } else {
                        macros = store.add(preview).first
                        showImport = false
                        screen = "home"
                        scope.launch { snackbarHost.showSnackbar("${preview.size}件をオフの状態で追加しました") }
                    }
                }) { Text(if (preview == null) "内容を確認" else "オフのまま追加") }
            },
            dismissButton = { TextButton(onClick = { showImport = false }) { Text("やめる") } }
        )
    }
    val (riskMacro, riskTitle, riskButton, onRiskConfirm) = when {
        confirmEnable != null -> ActionConfirmation(confirmEnable, "自動化をオンにしますか？", "オンにする") { macro ->
            setMacroEnabled(macro.id, true)
            if (missingPermKeys(context, listOf(macro)).isNotEmpty()) permGuide = macro
        }
        confirmTest != null -> ActionConfirmation(confirmTest, "この動作を試しますか？", "試す", ::runTest)
        confirmTemplate != null -> ActionConfirmation(confirmTemplate, "この自動化を追加しますか？", "追加する") { macro ->
            addMacro(macro, "追加したよ！「${macro.name}」")
            screen = "home"
        }
        else -> ActionConfirmation(null, "", "", {})
    }
    if (riskMacro != null) {
        fun dismissRisk() { confirmEnable = null; confirmTest = null; confirmTemplate = null }
        AlertDialog(
            onDismissRequest = ::dismissRisk,
            title = { Text(riskTitle) },
            text = { DangerousActionExplanations(riskMacro.actions) },
            confirmButton = { TextButton(onClick = { dismissRisk(); onRiskConfirm(riskMacro) }) { Text(riskButton) } },
            dismissButton = { TextButton(onClick = ::dismissRisk) { Text("やめる") } }
        )
    }
    if (showAiSettings) {
        AlertDialog(
            onDismissRequest = { if (!savingAiKey) showAiSettings = false },
            title = { Text("AIに聞く の設定") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("まず端末内の Gemini Nano を試します。キーを保存すると、端末内で回答できない時に質問文を Google の Gemini API に送信します。", fontSize = 14.sp)
                    OutlinedTextField(value = aiKeyInput, onValueChange = { aiKeyInput = it }, label = { Text("Gemini APIキー（任意）") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp))
                    Text("キーは端末内で暗号化し、バックアップに含めません。空欄で保存すると削除します。", fontSize = 13.sp, color = Palette.InkSoft)
                    if (aiKeyError) Text("キーを保存できませんでした。", color = Palette.Pink)
                }
            },
            confirmButton = {
                TextButton(enabled = !savingAiKey, onClick = {
                    val key = aiKeyInput.trim()
                    savingAiKey = true
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) { runCatching { stateStore.aiApiKey = key }.isSuccess }
                        savingAiKey = false
                        aiKeyError = !saved
                        if (saved) { aiKeySet = key.isNotBlank(); showAiSettings = false; aiKeyInput = "" }
                    }
                }) { Text("保存する") }
            },
            dismissButton = { TextButton(enabled = !savingAiKey, onClick = { showAiSettings = false; aiKeyInput = "" }) { Text("やめる") } }
        )
    }

    // テンプレを自分の自動化にする共通処理（フィード／ブックマーク画面で共用）
    val useTemplate: (Template) -> Unit = { t ->
        if (macros.any { it.name == t.macroName }) {
            Toast.makeText(context, "「${t.macroName}」はもうあるよ", Toast.LENGTH_SHORT).show()
        } else {
            val holdOff = (t.macroName == "帰宅モード" && t.trigger == TriggerType.WIFI_CONNECTED && t.param.isBlank()) ||
                (t.macroName == "車の地図" && t.trigger == TriggerType.BLUETOOTH && t.param.isBlank()) ||
                (t.macroName == "帰宅セット" && t.trigger == TriggerType.NFC && t.param.isBlank())
            val m = Macro(id = System.currentTimeMillis() + t.title.hashCode(), name = t.macroName, trigger = t.trigger, triggerParam = t.param, actions = t.actions, constraintType = t.constraintType, enabled = !holdOff)
            val message = when (t.macroName) {
                "帰宅モード" -> if (holdOff) "オフで追加したよ。家のWi-Fi名を入れてからオンにしてね" else "追加したよ！「${t.macroName}」"
                "車の地図" -> if (holdOff) "オフで追加したよ。車の機器を選んでからオンにしてね" else "追加したよ！「${t.macroName}」"
                "帰宅セット" -> if (holdOff) "オフで追加したよ。玄関のタグをかざして覚えてからオンにしてね" else "追加したよ！「${t.macroName}」"
                else -> "追加したよ！「${t.macroName}」"
            }
            if (m.actions.any { it.type.needsActivationConfirmation }) {
                confirmTemplate = m
            } else {
                addMacro(m, message)
                screen = "home"
            }
        }
    }

    if (screen == "customize") {
        LaunchedEffect(stateStore) { aiKeySet = withContext(Dispatchers.IO) { stateStore.aiApiKey.isNotBlank() } }
        BackHandler { screen = "home" }
        CustomizeScreen(
            aiKeySet = aiKeySet,
            onBack = { screen = "home" },
            onOpenAiSettings = { aiKeyInput = ""; aiKeyError = false; showAiSettings = true },
            onExport = {
                val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, exportJson(macros)) }
                context.startActivity(Intent.createChooser(send, "自動化を書き出す"))
            },
            onOpenImport = { importText = ""; importPreview = null; importError = false; showImport = true },
            monitoringEnabled = monitoringEnabled, monitoringRunning = monitoringRunning, onToggleMonitoring = { setMonitoring(it) },
            dayFeedEnabled = dayFeedEnabled,
            dayFeedPermMissing = !Engine.hasCalendarReadPermission(context),
            onToggleDayFeed = { on ->
                dayFeedEnabled = on
                stateStore.dayFeedEnabled = on
                if (on && !Engine.hasCalendarReadPermission(context)) permLauncher.launch(android.Manifest.permission.READ_CALENDAR)
            }
        )
        return
    }

    if (screen == "bookmarks") {
        BookmarksScreen(
            macros = macros,
            bookmarks = bookmarks,
            onUse = useTemplate,
            onToggleBookmark = toggleBookmark,
            onBack = { screen = bookmarksReturn }, refreshKey = resumeTick, monitoringRunning = monitoringRunning
        )
        return
    }

    if (screen == "feed") {
        // フィードがホーム。戻るはアプリ終了に任せる（BackHandler は置かない）
        FeedScreen(
            macros = macros,
            showTrial = !trialDone,
            onTrialPick = { key ->
                stateStore.trialDone = true; trialDone = true
                if (key == "unknown") {
                    scope.launch { snackbarHost.showSnackbar("まだ置いていないよ。下の一覧から選んでね") }
                } else {
                    val wanted = if (key == "battery") "電池節約" else "夜の静かモード"
                    val t = Templates.firstOrNull { it.macroName == wanted }
                    if (t == null) {
                        // 名前で見つからないときは何も置かない
                    } else if (macros.any { it.name == t.macroName }) {
                        screen = "home"
                    } else {
                        val m = Macro(id = System.currentTimeMillis() + t.title.hashCode(), name = t.macroName, trigger = t.trigger, triggerParam = t.param, actions = t.actions, constraintType = t.constraintType, enabled = true)
                        addMacro(m, "置いたよ！「${t.macroName}」")
                        screen = "home"
                    }
                }
            },
            onTrialSkip = { stateStore.trialDone = true; trialDone = true },
            onUse = useTemplate,
            onOpenMySet = { screen = "home" },
            bookmarks = bookmarks,
            onToggleBookmark = toggleBookmark,
            onOpenBookmarks = { bookmarksReturn = "feed"; screen = "bookmarks" },
            dayFeedEnabled = dayFeedEnabled,
            refreshKey = resumeTick, monitoringRunning = monitoringRunning
        )
        return
    }

    // ここから先はマイセット画面（旧ホーム）。戻るとフィード（ホーム）へ
    BackHandler { screen = "feed" }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHost) },
        floatingActionButton = {
            Box(Modifier.clip(RoundedCornerShape(999.dp)).background(solidBrush(Palette.Pink)).pressable { startWizard(null) }.padding(horizontal = 20.dp, vertical = 14.dp)) {
                Text("＋ つくる", color = Palette.OnSolid, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    ) { pad ->
        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 96.dp), modifier = Modifier.fillMaxSize().padding(pad).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Spacer(Modifier.height(12.dp))
                Text("← フィード", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.clickable { screen = "feed" }.padding(vertical = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("マイセット", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
                    Spacer(Modifier.weight(1f))
                    // 設定関連はカスタマイズ画面へ集約（v2.12.0）
                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.SkyBg)).clickable { screen = "customize" }.padding(horizontal = 14.dp, vertical = 9.dp)) {
                        Text("カスタマイズ", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, softWrap = false)
                    }
                    Spacer(Modifier.width(4.dp))
                    Text("使い方", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.clickable { screen = "help" }.padding(horizontal = 8.dp, vertical = 10.dp))
                }
                // ブックマークはマイセットからも行けるように（v2.12.0）。印はカードと同じしおり
                Row(Modifier.clickable { bookmarksReturn = "home"; screen = "bookmarks" }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    BookmarkMark(bookmarks.isNotEmpty())
                    Spacer(Modifier.width(6.dp))
                    Text("ブックマーク" + if (bookmarks.isNotEmpty()) "（${bookmarks.size}）" else "", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
            if (macros.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().glass(20, Palette.PinkBg).padding(20.dp)) {
                        Column {
                            Text("まだ自動化がありません", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Pink)
                            Text("フィードのテンプレから1つ足すか、「＋ つくる」から作れます。", color = Palette.Ink, fontSize = 15.sp, lineHeight = 24.sp)
                        }
                    }
                }
            }
            items(macros.chunked(2), key = { row -> row.first().id }) { pair ->
                // v2.13.4：行の高さを IntrinsicSize.Max で決めるのをやめた。固有サイズ測定は入れ子の Column の高さを過小に見積もり、
                // タイル末尾の子（追加直後の「今すぐ試す」、大きい文字ではボタンの文字）が高さ0に潰れる実バグの原因だった。
                // 行の高さは一番高いタイルの実測に任せ、タイルは自然な高さで並べる
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { m ->
                        Box(Modifier.weight(1f)) {
                            MacroTile(
                                macro = m, highlighted = m.id == highlightId,
                                justAdded = m.id == tryNowId,
                                onTryNow = { tryNowId = -1L; testWithConfirmation(m) },
                                onToggle = {
                                    val configuration = configurationError(m.trigger, m.triggerParam, m.actions)
                                    if (!m.enabled && configuration != null) {
                                        scope.launch { snackbarHost.showSnackbar(configuration) }
                                    } else if (!m.enabled && m.actions.any { it.type.needsActivationConfirmation }) {
                                        confirmEnable = m
                                    } else {
                                        setMacroEnabled(m.id, !m.enabled)
                                        if (!m.enabled && missingPermKeys(context, listOf(m)).isNotEmpty()) permGuide = m
                                    }
                                },
                                onTest = { testWithConfirmation(m) },
                                onEdit = { startWizard(m) }
                            )
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            item { RunLogSection(runLog) }
            item { PermissionSection(resumeTick, macros, onStartMonitoring = { setMonitoring(true) }) }
            item { Spacer(Modifier.height(88.dp)) }
        }
    }
}

// カスタマイズ画面（v2.12.0）：設定関連をマイセットから集約。色は「設定・情報＝水色」で統一する
@Composable
fun CustomizeScreen(
    aiKeySet: Boolean, onBack: () -> Unit, onOpenAiSettings: () -> Unit, onExport: () -> Unit, onOpenImport: () -> Unit,
    dayFeedEnabled: Boolean = false, dayFeedPermMissing: Boolean = false, onToggleDayFeed: (Boolean) -> Unit = {},
    monitoringEnabled: Boolean = false, monitoringRunning: Boolean = false, onToggleMonitoring: (Boolean) -> Unit = {}
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(12.dp))
        Text("← マイセット", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.clickable { onBack() }.padding(vertical = 6.dp))
        Text("カスタマイズ", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.fillMaxWidth().glass(20, Palette.GlassCard).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("AIに聞く の設定", fontWeight = FontWeight.Bold, color = Palette.Ink, fontSize = 16.sp)
                    Text(if (aiKeySet) "APIキー：設定済み" else "APIキー：未設定", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.SkyBg)).pressable { onOpenAiSettings() }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text("設定する", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().glass(20, Palette.GlassCard).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("今日のおすすめ（カレンダー連動）", fontWeight = FontWeight.Bold, color = Palette.Ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Switch(checked = dayFeedEnabled, onCheckedChange = { onToggleDayFeed(it) })
                    }
                    Text("ONにすると、その日の予定に合うテンプレがフィードの上に来ます。予定の時刻・件数・参加者の有無だけを端末内で使います。", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                    if (dayFeedEnabled && dayFeedPermMissing) Text("カレンダーを許可するまで、曜日と時間帯で選びます。", color = Palette.Orange, fontSize = 13.sp, lineHeight = 21.sp)
                }
            }
            Box(Modifier.fillMaxWidth().glass(20, Palette.GlassCard).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("バックグラウンド監視", fontWeight = FontWeight.Bold, color = Palette.Ink,
                            fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Switch(checked = monitoringEnabled, onCheckedChange = onToggleMonitoring,
                            modifier = Modifier.semantics { contentDescription = "バックグラウンド監視" })
                    }
                    Text(
                        when {
                            monitoringRunning -> "監視中。通知から停止できます。"
                            monitoringEnabled -> "待機中。対象の自動化がオンになると監視を開始します。"
                            else -> "充電、有線ヘッドホン、Wi-Fi、電池、アプリ開閉、場所、省電力、機内モード、集中モードに必要です。監視中は通知を表示します。"
                        },
                        color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp
                    )
                }
            }
            Box(Modifier.fillMaxWidth().glass(20, Palette.GlassCard).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("データの管理", fontWeight = FontWeight.Bold, color = Palette.Ink, fontSize = 16.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.SkyBg)).pressable { onExport() }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                            Text("書き出し", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.SkyBg)).pressable { onOpenImport() }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                            Text("読み込み", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

// 初回だけフィード先頭に出る「試し置き」カード（旧オンボーディングの吸収先、C-2）
@Composable
fun TrialCard(onPick: (String) -> Unit, onSkip: () -> Unit) {
    Box(Modifier.fillMaxWidth().glass(20, Palette.PinkBg).padding(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("はじめて？ 困りごとを1つ選んでね", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Palette.Pink)
            Text("ぴったりの自動化を1つ置きます。気に入らなければ、あとから消せます。", color = Palette.Ink, fontSize = 14.sp, lineHeight = 22.sp)
            listOf("night" to "🌙 夜に音が鳴って困る", "battery" to "🔋 電池の減りが気になる", "unknown" to "🤔 まだわからない").forEach { (key, label) ->
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(tintBrush(Palette.GlassCard)).pressable { onPick(key) }.padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Text(label, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Palette.Ink)
                }
            }
            Text("あとで", color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.clickable { onSkip() }.padding(4.dp))
        }
    }
}

// 「今日のおすすめ」の表示に要る分（ストリップ文面とおすすめ）だけを持つ（v2.14.0）
data class DayFeedUi(val stripText: String, val recommended: List<Template>)

// その日の予定（外にある理由）から「今日の顔」を決め、おすすめを選ぶ。読めなければ曜日・時間帯の顔に落とす
@Composable
fun rememberDayFeed(enabled: Boolean, macros: List<Macro>, refreshKey: Int): DayFeedUi? {
    val context = LocalContext.current
    val addedNames = macros.map { it.name }.toSet()
    var state by remember(enabled, refreshKey, addedNames) { mutableStateOf<DayFeedUi?>(null) }
    LaunchedEffect(context, enabled, refreshKey, addedNames) {
        if (!enabled) return@LaunchedEffect
        while (true) {
            val now = java.time.ZonedDateTime.now()
            val date = now.toLocalDate()
            val dayStart = date.atStartOfDay(now.zone).toInstant().toEpochMilli()
            val dayEnd = date.plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli()
            val evening = date.atTime(18, 0).atZone(now.zone).toInstant().toEpochMilli()
            state = withContext(Dispatchers.IO) {
                val events = Engine.readDayEvents(context, dayStart, dayEnd)
                val face = if (events != null) DayLogic.faceFor(events, dayStart, dayEnd, evening)
                    else DayLogic.fallbackFace(now.dayOfWeek.value % 7 + 1, now.hour)
                val recommendations = DayLogic.recommendedFor(face, addedNames)
                if (recommendations.isEmpty()) null else DayFeedUi(DayLogic.stripText(face, events != null), recommendations)
            }
            val nextRefresh = minOf(dayEnd, now.plusHours(1).withMinute(0).withSecond(0).withNano(0).toInstant().toEpochMilli())
            delay((nextRefresh - System.currentTimeMillis()).coerceAtLeast(1_000))
        }
    }
    return state
}

// フィード先頭の「今日」ストリップ。なぜ上が変わったかを、事実だけで静かに書く（v2.14.0）
@Composable
fun TodayStrip(text: String) {
    Box(Modifier.fillMaxWidth().glass(20, Palette.SkyBg)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🗓", fontSize = 15.sp)
            Spacer(Modifier.width(8.dp))
            Text(text, color = Palette.Ink, fontSize = 14.sp, lineHeight = 21.sp)
        }
    }
}

@Composable
fun FeedScreen(macros: List<Macro>, onUse: (Template) -> Unit, onOpenMySet: () -> Unit, showTrial: Boolean = false, onTrialPick: (String) -> Unit = {}, onTrialSkip: () -> Unit = {}, bookmarks: Set<String> = emptySet(), onToggleBookmark: (Template) -> Unit = {}, onOpenBookmarks: () -> Unit = {}, dayFeedEnabled: Boolean = false, refreshKey: Int = 0, monitoringRunning: Boolean = false) {
    val permNeeds = rememberPermNeeds(refreshKey, monitoringRunning)
    val dayFeed = rememberDayFeed(dayFeedEnabled, macros, refreshKey)
    val recNames = dayFeed?.recommended?.map { it.macroName }?.toSet() ?: emptySet()
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("きっかけ", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
                }
                // ブックマークはピル型ボタンにして、大きい文字設定でも折り返さない（v2.10.0）
                Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.SkyBg)).clickable { onOpenBookmarks() }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BookmarkMark(bookmarks.isNotEmpty())
                        Spacer(Modifier.width(6.dp))
                        Text("ブックマーク" + if (bookmarks.isNotEmpty()) "（${bookmarks.size}）" else "", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 110.dp), modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (showTrial) {
                    item { TrialCard(onPick = onTrialPick, onSkip = onTrialSkip) }
                }
                if (showTrial) {
                    item {
                        Text("気に入ったら「これを使う」で、自分の自動化になります。", color = Palette.InkSoft, fontSize = 14.sp, lineHeight = 22.sp)
                    }
                }
                // 「今日のおすすめ」：ストリップ＋おすすめカードを先頭へ（おすすめは通常の一覧からは抜いて二重に出さない、v2.14.0）
                if (dayFeed != null) {
                    item { TodayStrip(dayFeed.stripText) }
                    itemsIndexed(dayFeed.recommended) { _, t -> FeedCard(t, Templates.indexOf(t), added = false, onUse = { onUse(t) }, bookmarked = t.macroName in bookmarks, onToggleBookmark = { onToggleBookmark(t) }, missingKeys = permNeeds[t.macroName] ?: emptySet(), recommended = true, modifier = Modifier.animateItem()) }
                }
                itemsIndexed(Templates.filter { it.macroName !in recNames }) { _, t -> FeedCard(t, Templates.indexOf(t), added = macros.any { it.name == t.macroName }, onUse = { onUse(t) }, bookmarked = t.macroName in bookmarks, onToggleBookmark = { onToggleBookmark(t) }, missingKeys = permNeeds[t.macroName] ?: emptySet(), modifier = Modifier.animateItem()) }
            }
        }
        // マイセットへのフロートボタン（画面下部に常時表示）
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp).shadow(10.dp, RoundedCornerShape(999.dp)).clip(RoundedCornerShape(999.dp)).background(solidBrush(Palette.Pink)).pressable { onOpenMySet() }.padding(horizontal = 26.dp, vertical = 14.dp)
        ) {
            Text("マイセット（${macros.size}件）", color = Palette.OnSolid, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

// ブックマークしたテンプレを見返す画面（v2.8.0）。カードはフィードと共通
@Composable
fun BookmarksScreen(macros: List<Macro>, bookmarks: Set<String>, onUse: (Template) -> Unit, onToggleBookmark: (Template) -> Unit, onBack: () -> Unit, refreshKey: Int = 0, monitoringRunning: Boolean = false) {
    BackHandler { onBack() }
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text("← もどる", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.clickable { onBack() }.padding(vertical = 6.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Text("ブックマーク", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
                if (bookmarks.isNotEmpty()) {
                    Spacer(Modifier.width(10.dp))
                    Text("${bookmarks.size}件", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Palette.Pink)
                }
            }
            val saved = Templates.withIndex().filter { it.value.macroName in bookmarks }
            if (saved.isEmpty()) {
                Text("まだブックマークがないよ。\n気になるカードの右上にある、しおりのマークを押すと、ここに貯まります。", color = Palette.InkSoft, fontSize = 15.sp, lineHeight = 24.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp))
            } else {
                val permNeeds = rememberPermNeeds(refreshKey, monitoringRunning)
                LazyColumn(contentPadding = PaddingValues(bottom = 40.dp, top = 14.dp), modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    itemsIndexed(saved) { _, iv -> FeedCard(iv.value, iv.index, added = macros.any { it.name == iv.value.macroName }, onUse = { onUse(iv.value) }, bookmarked = true, onToggleBookmark = { onToggleBookmark(iv.value) }, missingKeys = permNeeds[iv.value.macroName] ?: emptySet()) }
                }
            }
        }
    }
}

// テンプレ全件の「足りない許可」を一括で先に計算する（カードごとに判定を回さない＝フィードの軽量化、v2.9.0）
// v2.13.3：要否だけでなくキー自体を返す（カードに「何の許可が要るか」を書くため）
@Composable
fun rememberPermNeeds(tick: Int = 0, monitoringRunning: Boolean = false): Map<String, Set<String>> {
    val context = LocalContext.current
    // 許可チェックはスナップショット1回だけ。51件ぶんシステムへ聞き直さない（v2.11.0）
    return remember(context, tick, monitoringRunning) {
        val state = Engine.snapshotPermState(context)
        Templates.associate { template ->
            val macro = Macro(0, template.macroName, template.trigger, template.param, template.actions, template.constraintType)
            template.macroName to missingPermKeys(listOf(macro), state)
        }
    }
}

// 許可キーの短い呼び名（カードの「許可が要る：◯◯」表示用）
fun permKeyLabel(key: String): String = when (key) {
    "notif" -> "通知"
    "dnd" -> "マナーモード"
    "write" -> "明るさ変更"
    "exact" -> "正確な時刻"
    "usage" -> "使用状況"
    "location" -> "位置情報"
    "bt" -> "Bluetooth"
    "monitor" -> "バックグラウンド監視"
    "notiflisten" -> "通知へのアクセス"
    "calendar" -> "カレンダー"
    else -> key
}

// しおり型のブックマーク印（v2.13.3）。絵文字（端末ごとに姿が変わり、赤いタグは値札に見える）のをやめて、自分で描く。
// 保存済み＝ピンクの塗りつぶし／未保存＝輪郭だけ。状態が見た目で読めるようにする
@Composable
fun BookmarkMark(active: Boolean) {
    val color = if (active) Palette.Pink else Palette.InkSoft
    Canvas(Modifier.size(14.dp, 17.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.14f, h * 0.06f)
            lineTo(w * 0.86f, h * 0.06f)
            lineTo(w * 0.86f, h * 0.94f)
            lineTo(w * 0.5f, h * 0.66f)
            lineTo(w * 0.14f, h * 0.94f)
            close()
        }
        if (active) drawPath(path, color) else drawPath(path, color, style = Stroke(width = 1.5.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedCard(t: Template, index: Int, added: Boolean, onUse: () -> Unit, modifier: Modifier = Modifier, bookmarked: Boolean = false, onToggleBookmark: () -> Unit = {}, missingKeys: Set<String> = emptySet(), recommended: Boolean = false) {
    // 仕組み（フローのチップ列・遅延の注意書き）は畳んでおき、タップで開く（v2.8.0・本人の「文字が多い」指摘）
    var expanded by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth().glass(20, Palette.GlassCard)) {
        Column {
            // 上端の帯は全カード共通でピンク→オレンジ（きっかけ→やること、という中身の流れを色で表す。v2.12.0で色巡回を廃止）
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp).height(5.dp).clip(RoundedCornerShape(999.dp)).background(Brush.horizontalGradient(listOf(Palette.Pink, Palette.Orange))))
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // v2.15.0：カードの主役を「機能名」から「使うとどうなるか（結果）」へ。頭に場面チップ（どこで効くか）、名前は小さい字で添える
            Row(verticalAlignment = Alignment.CenterVertically) {
                val (sceneIcon, sceneLabel) = Logic.sceneOf(t)
                Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.Line)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                    Text("$sceneIcon $sceneLabel", color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
                Spacer(Modifier.weight(1f))
                // あとで見返すためのブックマーク（v2.8.0）。v2.13.3で絵文字から描画マークへ（状態が読める形に）
                Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(if (bookmarked) Palette.PinkBg else Palette.Line)).pressable { onToggleBookmark() }.semantics { contentDescription = "ブックマーク" }.padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    BookmarkMark(bookmarked)
                }
            }
            // 結果の一文が主役。文節で折る（単語の途中で割らない。API 33+ の日本語折り返しに任せる）
            Text(t.benefit.ifBlank { t.title }, color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 24.sp, style = TextStyle(lineBreak = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Normal, LineBreak.WordBreak.Phrase)))
            if (t.benefit.isNotBlank()) Text(t.title, color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            // 「仕組みを見る」はリンク文字ではなく、行ごと押せる開閉の行として出す（v2.13.3）
            Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (expanded) "仕組みを閉じる" else "仕組みを見る", color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Spacer(Modifier.width(5.dp))
                Text(if (expanded) "▴" else "▾", color = Palette.InkSoft, fontSize = 12.sp)
            }
            if (expanded) {
                // 紹介文は「仕組み」の側へ移した（v2.15.0）。畳んだ状態の主役は結果の一文だけにする
                if (t.note.isNotBlank()) Text(t.note, color = Palette.InkSoft, fontSize = 14.sp, lineHeight = 22.sp, style = TextStyle(lineBreak = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Normal, LineBreak.WordBreak.Phrase)))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FeedChip("${t.trigger.icon} ${t.trigger.label}" + if (t.param.isNotBlank() && !t.param.contains(".")) " ${t.param}" else "", Palette.PinkBg, Palette.Pink)
                    t.actions.forEach { a ->
                        Text("→", color = Palette.InkSoft, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp))
                        FeedChip("${a.type.icon} ${a.type.label}", Palette.OrangeBg, Palette.Orange)
                    }
                    if (t.constraintType != ConstraintType.NONE) {
                        Text("＋", color = Palette.InkSoft, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp))
                        FeedChip(t.constraintType.label, Palette.PurpleBg, Palette.Purple)
                    }
                }
                if (t.trigger.needsDeviceMonitor) Text("バックグラウンド監視が必要です", color = Palette.InkSoft, fontSize = 13.sp)
            }
            // 許可の表示はボタンと並ぶので、ピル型にすると「押せるもの」に見える。平らなラベル（点＋文字）にして、状態表示だと分かる形にする（v2.13.3）。何の許可かも書く
            // v2.13.4：ボタン行と横並びだと、バッジ＋大きい文字設定でラベルの場所が潰れて名前が「…」だけになった（実機確認）。ボタン行の上に独立した行として置く
            if (!added) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(7.dp).clip(RoundedCornerShape(999.dp)).background(if (missingKeys.isNotEmpty()) Palette.Sky else Palette.Pink))
                    Text(
                        if (missingKeys.isEmpty()) "すぐ試せる" else "設定が要る：" + missingKeys.take(2).joinToString("・") { permKeyLabel(it) } + if (missingKeys.size > 2) " ほか" else "",
                        color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t.badge.isNotBlank()) {
                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(solidBrush(Palette.Pink)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Text(t.badge, color = Palette.OnSolid, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                // 「今日のおすすめ」の印（v2.14.0）。水色＝情報の色で、静かに付ける
                if (recommended) {
                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.SkyBg)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Text("今日のおすすめ", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (added) {
                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.Line)).padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text("追加済み ✓", color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                } else {
                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(solidBrush(Palette.Pink)).pressable { onUse() }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text("これを使う", color = Palette.OnSolid, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
            }
        }
    }
}

@Composable
fun FeedChip(text: String, bg: Color, fg: Color) {
    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(bg)).padding(horizontal = 10.dp, vertical = 5.dp)) {
        Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
fun RunLogSection(entries: List<RunEntry>) {
    if (entries.isEmpty()) return
    Box(Modifier.fillMaxWidth().glass(20, Palette.GlassCard).padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("最近の実行", fontWeight = FontWeight.Bold, color = Palette.Ink)
            entries.forEach { entry ->
                val time = SimpleDateFormat("M月d日 HH:mm", Locale.JAPAN).format(Date(entry.time))
                val marker = when (entry.status) {
                    "ok" -> "✓"
                    "ready" -> "通知"
                    "wait" -> "待機"
                    "partial" -> "一部実行"
                    "skip" -> "見送り"
                    else -> "失敗"
                }
                val color = when (entry.status) {
                    "ok" -> Palette.Ink
                    "ready", "wait" -> Palette.Sky
                    else -> Palette.Orange
                }
                Text("$marker ${entry.name}（$time）", fontSize = 15.sp, color = color, lineHeight = 22.sp)
                if (entry.status != "ok" && entry.detail.isNotBlank()) Text(entry.detail, color = Palette.InkSoft, fontSize = 13.sp)
            }
        }
    }
}

fun hapticFeedback(view: View, strong: Boolean) {
    val c = if (strong && Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
    view.performHapticFeedback(c)
}

fun helpTriggerExamples(): List<String> = listOf(
    "${TriggerType.CHARGING_START.icon} ${TriggerType.CHARGING_START.label}",
    "${TriggerType.TIME.icon} 22:00",
    "${TriggerType.BATTERY_LOW.icon} ${TriggerType.BATTERY_LOW.label}"
)

fun helpActionExamples(): List<String> = listOf(
    "${ActionType.NOTIFICATION.icon} ${ActionType.NOTIFICATION.label}",
    "${ActionType.SPEAK.icon} ${ActionType.SPEAK.label}",
    "${ActionType.FLASHLIGHT.icon} ${ActionType.FLASHLIGHT.label}"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HelpScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("← もどる", color = Palette.Sky, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onBack() }.padding(8.dp))
        }
        Text("使い方", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
        Text("マイセットの「＋ つくる」から作れます。", fontSize = 15.sp, color = Palette.InkSoft, lineHeight = 24.sp)
        Column {
            HelpStep("1", Palette.Pink, Palette.PinkBg, "きっかけを選ぶ", "「22時になったら」「電池が減ったら」みたいな、始まりの合図。", helpTriggerExamples(), showLine = true)
            HelpStep("2", Palette.Orange, Palette.OrangeBg, "やることを選ぶ", "静かにする、通知する…。組み合わせもOK。", helpActionExamples(), showLine = true)
            HelpStep("3", Palette.Purple, Palette.PurpleBg, "保存するだけ", "あとはスマホがやってくれる。作ったら「試す」で試せます。", emptyList(), showLine = false)
        }
        Box(Modifier.fillMaxWidth().glass(20, Palette.GlassCard).padding(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("困ったときは", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Ink)
                HelpTip("動かない時は、マイセットの「権限チェック」を見てね。足りない許可があると動きません。")
                HelpTip("充電・有線ヘッドホン・Wi-Fi・電池・アプリ開閉・場所・省電力・機内モード・集中モードには、バックグラウンド監視が必要です。")
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// 使い方画面のステップ1件分（v1.6.1：番号チップ＋縦の線で流れを見せる）
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HelpStep(num: String, color: Color, bg: Color, title: String, desc: String, examples: List<String>, showLine: Boolean) {
    Row(Modifier.height(IntrinsicSize.Min).then(if (showLine) Modifier.padding(bottom = 20.dp) else Modifier)) {
        Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(999.dp)).background(tintBrush(bg)), contentAlignment = Alignment.Center) {
                Text(num, color = color, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            }
            if (showLine) Box(Modifier.width(2.dp).weight(1f).background(Palette.Line))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Ink)
            Text(desc, fontSize = 14.sp, color = Palette.InkSoft, lineHeight = 21.sp)
            if (examples.isNotEmpty()) {
                // 折り返しの高さが親に切られないよう、2件ずつ段を分ける
                Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    examples.chunked(2).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowItems.forEach { ex ->
                                Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(bg)).padding(horizontal = 10.dp, vertical = 3.dp)) {
                                    Text(ex, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HelpTip(text: String) {
    Row {
        Box(Modifier.padding(top = 8.dp).size(7.dp).clip(RoundedCornerShape(999.dp)).background(Palette.InkSoft))
        Spacer(Modifier.width(10.dp))
        Text(text, color = Palette.Ink, fontSize = 15.sp, lineHeight = 24.sp)
    }
}

@Composable
fun PermissionSection(tick: Int, macros: List<Macro>, onStartMonitoring: () -> Unit = {}) {
    val context = LocalContext.current
    val running by DeviceMonitorService.running.collectAsState()
    val keys = remember(tick, macros, running) { missingPermKeys(context, macros.filter { it.enabled }) }
    if (keys.isEmpty()) return
    Box(Modifier.fillMaxWidth().glass(20, Palette.SkyBg).padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("権限チェック", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Palette.Sky)
            MissingPermRows(macros.filter { it.enabled }, tick, compact = true, onStartMonitoring = onStartMonitoring)
        }
    }
}

// 足りない許可のキー一覧（保存直後の案内と共通で使う）
fun missingPermKeys(context: Context, macros: List<Macro>): Set<String> = missingPermKeys(macros, Engine.snapshotPermState(context))

// スナップショット版：システムへの問い合わせは含まない純粋な判定（v2.11.0）
fun missingPermKeys(macros: List<Macro>, s: Engine.PermState): Set<String> {
    val keys = mutableSetOf<String>()
    if (macros.any { m -> m.actions.any { it.type.needsRunNotification } } && !s.notif) keys += "notif"
    if (macros.any { m -> m.actions.any { it.type == ActionType.SILENT || it.type == ActionType.SILENT_OFF || it.type == ActionType.DND_ON || it.type == ActionType.DND_OFF } } && !s.dnd) keys += "dnd"
    if (macros.any { m -> m.actions.any { it.type == ActionType.BRIGHTNESS_DOWN || it.type == ActionType.BRIGHTNESS_UP || it.type == ActionType.ROTATE_OFF || it.type == ActionType.ROTATE_ON || it.type == ActionType.SCREEN_KEEP } } && !s.write) keys += "write"
    if (macros.any { it.trigger.isScheduled } && !s.exact) keys += "exact"
    if (macros.any { it.trigger == TriggerType.APP_LAUNCH } && !s.usage) keys += "usage"
    if (macros.any { it.trigger == TriggerType.APP_CLOSED } && !s.usage) keys += "usage"
    if ((macros.any { it.trigger == TriggerType.LOCATION || it.trigger == TriggerType.SUN_EVENT } || macros.any { m -> m.actions.any { it.type == ActionType.LOCATION_NOTIFY || it.type == ActionType.WEATHER_NOTIFY } }) && !s.location) keys += "location"
    if (macros.any { m -> m.actions.any { it.type == ActionType.CALENDAR_ADD } } && !s.calendar) keys += "calendar"
    if (macros.any { it.trigger == TriggerType.BLUETOOTH } && !s.bt) keys += "bt"
    if (macros.any { it.trigger == TriggerType.LOCATION } && !s.locationAlways) keys += "location_always"
    if (macros.any { it.trigger == TriggerType.WIFI_CONNECTED && it.triggerParam.isNotBlank() } && !s.location && "location" !in keys) keys += "wifi"
    if (macros.any { it.trigger == TriggerType.NOTIFICATION_POSTED } && !s.notiflisten) keys += "notiflisten"
    if (macros.any { it.trigger.needsDeviceMonitor } && !s.monitoring) keys += "monitor"
    return keys
}

// 足りない許可だけを行で出す（行き先で何をするかの一言つき、B-3）
@Composable
fun MissingPermRows(macros: List<Macro>, tick: Int, compact: Boolean = false, onStartMonitoring: () -> Unit = {}) {
    val context = LocalContext.current
    val running by DeviceMonitorService.running.collectAsState()
    val keys = remember(tick, macros, running) { missingPermKeys(context, macros.filter { it.enabled }) }
    if ("monitor" in keys) PermRow("バックグラウンド監視", "充電・つながり・電池・アプリ開閉・場所・省電力・機内・集中を検出", "監視を開始すると端末に通知を出します", compact = compact, onClick = onStartMonitoring)
    if ("notif" in keys) PermRow("通知", "実行結果や画面を開く案内に必要", "開いた画面で「通知」をオンにしてね", compact = compact) {
        val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply { putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName) }
        context.startActivity(i)
    }
    if ("dnd" in keys) PermRow("マナーモードの許可", "着信音の変更に必要", "開いた一覧で『きっかけ』を選んでオンにしてね", compact = compact) {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    }
    if ("write" in keys) PermRow("システム設定の変更", "明るさ、回転、消灯時間の変更に必要", "開いた画面でスイッチをオンにしてね", compact = compact) {
        val i = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply { data = Uri.parse("package:" + context.packageName) }
        context.startActivity(i)
    }
    if ("exact" in keys) PermRow("正確なアラームの許可", "時刻きっかけを正確に動かすために必要", "開いた画面で許可してね", compact = compact) {
        if (Build.VERSION.SDK_INT >= 31) {
            val i = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply { data = Uri.parse("package:" + context.packageName) }
            context.startActivity(i)
        }
    }
    if ("usage" in keys) PermRow("使用状況へのアクセス", "アプリの開閉を検出するために必要", "開いた一覧で『きっかけ』を選んで許可してね", compact = compact) {
        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }
    if ("location" in keys) PermRow("位置情報", "場所・天気・日の出や日の入りに必要", "「正確な位置情報」を有効にしてください", compact = compact) {
        val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply { data = Uri.parse("package:" + context.packageName) }
        context.startActivity(i)
    }
    if ("location_always" in keys) PermRow("位置情報を常に許可", "アプリを閉じたあとも「家に着いたら」を見るために必要", "開いた画面で「権限」→「位置情報」→「常に許可」を選んでね", compact = compact) {
        val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply { data = Uri.parse("package:" + context.packageName) }
        context.startActivity(i)
    }
    if ("wifi" in keys) PermRow("位置情報", "家のWi-Fi名を見分けるために必要", "「正確な位置情報」を有効にしてください", compact = compact) {
        val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply { data = Uri.parse("package:" + context.packageName) }
        context.startActivity(i)
    }
    if ("bt" in keys) PermRow("Bluetooth", "「Bluetooth」きっかけに必要", "開いた画面で『権限』→『近くのデバイス』を許可してね", compact = compact) {
        val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply { data = Uri.parse("package:" + context.packageName) }
        context.startActivity(i)
    }
    if ("notiflisten" in keys) PermRow("通知へのアクセス", "「通知が来たら」に必要", "開いた一覧で『きっかけ』をオンにしてね", compact = compact) {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
    if ("calendar" in keys) PermRow("カレンダー", "「予定を追加」に必要", "開いた画面で『権限』→『カレンダー』を許可してね", compact = compact) {
        val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply { data = Uri.parse("package:" + context.packageName) }
        context.startActivity(i)
    }
}

// 保存・追加の直後に出す許可案内（B-2）。そろったら完了を伝える
@Composable
fun PermGuideDialog(macro: Macro, tick: Int, onClose: () -> Unit, onBackToFeed: () -> Unit = {}, onStartMonitoring: () -> Unit = {}) {
    val context = LocalContext.current
    val running by DeviceMonitorService.running.collectAsState()
    val keys = remember(tick, macro, running) { missingPermKeys(context, listOf(macro)) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("あと1つだけ", color = Palette.Ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (keys.isEmpty()) {
                    Text("全部そろったよ。これで「${macro.name}」が動きます。", color = Palette.Ink, fontSize = 15.sp, lineHeight = 24.sp)
                } else {
                    Text("「${macro.name}」を動かすために必要な設定です。", color = Palette.Ink, fontSize = 15.sp, lineHeight = 24.sp)
                    // 手続きより先に「戻る」導線を出す（C-3）：許可はあとからでもできる
                    PrimaryButton("まずフィードに戻る", modifier = Modifier.fillMaxWidth()) { onBackToFeed() }
                    Text("許可は、あとからマイセットの「権限チェック」でもできます。", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                    MissingPermRows(listOf(macro), tick, onStartMonitoring = onStartMonitoring)
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(if (keys.isEmpty()) "閉じる" else "あとで", color = Palette.Pink) } }
    )
}

@Composable
fun PermRow(title: String, desc: String, howto: String = "", compact: Boolean = false, onClick: () -> Unit) {
    if (compact) {
        // マイセットの権限チェック用：フィード並みの情報量に絞った横並び（タイトル＋行き先の一言＋ボタン）
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                if (howto.isNotBlank()) Text(howto, color = Palette.Sky, fontSize = 12.sp, lineHeight = 18.sp)
            }
            Spacer(Modifier.width(10.dp))
            Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = Palette.Sky), shape = RoundedCornerShape(999.dp)) { Text("許可する", fontSize = 13.sp, color = Color.White) }
        }
        return
    }
    // ダイアログ内は横並びだと説明文がボタンに押し潰されるため、縦並び（ボタンは下・右寄せ）にする
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(desc, color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
        if (howto.isNotBlank()) Text(howto, color = Palette.Sky, fontSize = 13.sp, lineHeight = 21.sp)
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = Palette.Sky), shape = RoundedCornerShape(999.dp)) { Text("許可する", fontSize = 13.sp, color = Color.White) }
        }
    }
}

@Composable
fun TileAction(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // v2.13.2：押せるものは「面」で示す。中立色のピルにして、状態表示の文字（オン／オフ）と見分けがつくようにする。ピンクはスイッチと主ボタンだけに絞る
    // v2.13.4：自動縮小（onTextLayout＋remember のサイズ状態）を廃止。v2.13.2 の実機で「一部のタイルだけボタンの文字が出ない」不具合があり、
    // ゴールデン撮影でも同じ症状が出ていた（撮影側の癖ではなく実バグだった）。ラベルは2文字で、固定 13sp ならどの幅でも収まる。測って縮める仕組み自体を捨てる
    // 自前ピル（Box＋pressable＋Text）でもゴールデン撮影でグリフだけ抜け続けたため、最終的に Material3 の Button に載せ替えた
    // （同じ画面の「許可する」ボタンは撮影でも実機でも安定して描画される実績がある）。見た目は中立色のピルのまま
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Palette.Ink.copy(alpha = 0.07f), contentColor = Palette.Ink),
        elevation = null,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
    }
}

// タイル要約用の小さなチップ（v2.13.2）。FeedChip と同じ見た目で、1行に収める（中で折り返さない）
// v2.13.4：はみ出すときは … で省略する（実機の2列タイルでチップがタイルの端からはみ出して切れていた）
@Composable
fun TileChip(text: String, bg: Color, fg: Color) {
    Box(Modifier.widthIn(max = 140.dp).clip(RoundedCornerShape(999.dp)).background(tintBrush(bg)).padding(horizontal = 9.dp, vertical = 4.dp)) {
        Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MacroTile(macro: Macro, highlighted: Boolean, onToggle: () -> Unit, onTest: () -> Unit, onEdit: () -> Unit, justAdded: Boolean = false, onTryNow: () -> Unit = {}) {
    // 案A「グラス進化」（2026-11-22 本人採用）：自動化を2列タイルで見せる。世界観は Simple Glass のまま
    Box(Modifier.fillMaxSize().glass(24, if (highlighted) Palette.PinkBg else Palette.GlassCard).padding(14.dp)) {
        // v2.13.4：操作群を下に寄せるのに weight の Spacer を使うのをやめた。グリッドのタイル内では、この重み付き余白があると
        // 後ろの子（追加直後の「今すぐ試す」）が高さ0で測られて描画されなくなる事象を確認したため、頭と操作群の2ブロックを
        // SpaceBetween で上下に分ける形に変えた（重み付きの子を持たないので、全ての子が通常どおり測られる）
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            // オフのときは頭の部分（アイコン・名前・要約）を沈ませて、一覧でどれが生きてるかパッと分かるようにする（v2.13.2）。スイッチの行は操作の場所なので沈ませない
            Column(Modifier.alpha(if (macro.enabled) 1f else 0.45f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(tintBrush(Palette.PinkBg)), contentAlignment = Alignment.Center) {
                    Text(macro.trigger.icon, fontSize = 19.sp)
                }
                Text(macro.name, color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp, maxLines = 2)
                // 要約は文章ではなくチップ2つ（きっかけ→やること）で見せる。文の途中で折れて「通知を／出す」みたいにならないように（v2.13.2）
                val (trigPart, actPart) = Logic.tileSummaryParts(macro)
                // v2.13.4：矢印＋動作チップをひとかたまり（Row）にすると、狭い2列タイルで塊ごと幅を超えて端で切れた。
                // FlowRow の部品としてバラに並べ、入らなければ動作チップが次の行に回る形にする
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TileChip(trigPart, Palette.PinkBg, Palette.Pink)
                    if (actPart != null) {
                        Text("→", color = Palette.InkSoft, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        TileChip(actPart, Palette.OrangeBg, Palette.Orange)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 状態の文字は小さく静かに（表示であってボタンではない、v2.13.2）。色も中立にして、ピンクはスイッチに譲る
                    Text(if (macro.enabled) "オン" else "オフ", color = Palette.InkSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Switch(checked = macro.enabled, onCheckedChange = { onToggle() }, colors = SwitchDefaults.colors(checkedTrackColor = Palette.Pink, checkedThumbColor = Color.White, uncheckedThumbColor = Color.White, uncheckedTrackColor = Palette.GlassCard, uncheckedBorderColor = Palette.Line))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TileAction("試す", Modifier.weight(1f)) { onTest() }
                    TileAction("編集", Modifier.weight(1f)) { onEdit() }
                }
                if (justAdded) {
                    // 追加直後だけ、その場で体感できる主ボタンを出す（C-4）
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp)).background(solidBrush(Palette.Pink)).pressable { onTryNow() }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                        Text("▶ 今すぐ試す", color = Palette.OnSolid, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun AppPickerScreen(title: String, selected: String, onSelect: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val appsState = rememberApps()
    val apps = appsState ?: emptyList()
    var query by remember { mutableStateOf("") }
    val shown = Logic.visibleApps(apps, query)
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("← もどる", color = Palette.Sky, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onBack() }.padding(8.dp))
        }
        Text(title, color = Palette.Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("アプリをさがす") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Pink, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.InkSoft, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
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
                Box(Modifier.fillMaxWidth().pressable { onSelect(app.pkg) }.glass(16, if (sel) Palette.PinkBg else Palette.GlassCard).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (iconBmp != null) Image(iconBmp, contentDescription = null, modifier = Modifier.size(32.dp))
                        Text(app.label, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, color = if (sel) Palette.Pink else Palette.Ink, fontSize = 15.sp)
                    }
                }
            }
        }
        if (appsState == null) Text("読み込み中…", color = Palette.InkSoft, fontSize = 13.sp)
        else if (apps.isEmpty()) Text("アプリ一覧が取得できませんでした", color = Palette.InkSoft, fontSize = 13.sp)
        else if (shown.isEmpty()) Text("「$query」に合うアプリが見つかりませんでした", color = Palette.InkSoft, fontSize = 13.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WizardScreen(
    step: Int, triggerName: String, param: String, actions: List<ActionItem>, constraintName: String, name: String,
    isEditing: Boolean, onTrigger: (String) -> Unit, onParam: (String) -> Unit, onActions: (List<ActionItem>) -> Unit,
    constraintParam: String, onConstraintParam: (String) -> Unit, onOpenPicker: (String) -> Unit,
    onConstraint: (String) -> Unit, onName: (String) -> Unit, onNext: () -> Unit, onBack: () -> Unit, onSave: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val apps = rememberApps() ?: emptyList()
    val bondedDevices = remember(triggerName) {
        if (triggerName == TriggerType.BLUETOOTH.name) {
            try {
                @Suppress("DEPRECATION") val ad = android.bluetooth.BluetoothAdapter.getDefaultAdapter()
                ad?.bondedDevices?.map { (it.name ?: "機器") to it.address } ?: emptyList()
            } catch (e: Exception) { emptyList() }
        } else emptyList()
    }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    val scroll = key(step) { rememberScrollState() }
    val scope = rememberCoroutineScope()
    val t = TriggerType.valueOf(triggerName)
    val saveBlocked = configurationError(t, param, actions) != null
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("① きっかけ" to Palette.Pink, "② やること" to Palette.Orange, "③ 仕上げ" to Palette.Purple).forEachIndexed { idx, (label, color) ->
                val active = idx + 1 == step
                Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (active) solidBrush(color) else tintBrush(Palette.Line)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(label, color = if (active) Palette.OnSolid else Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when (step) {
                1 -> {
                    Text("いつ動かす？", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Pink)
                    TriggerGroups.forEach { g ->
                        Text(g, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Palette.InkSoft)
                        TriggerType.values().filter { it.group == g }.forEach { t ->
                            val selected = triggerName == t.name
                            Box(Modifier.fillMaxWidth().pressable { onTrigger(t.name) }.glass(20, if (selected) Palette.PinkBg else Palette.GlassCard).padding(16.dp)) {
                                Column { Text("${t.icon} ${t.label}", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = if (selected) Palette.Pink else Palette.Ink); if (t.detail.isNotEmpty()) Text(t.detail, color = Palette.InkSoft, fontSize = 15.sp, lineHeight = 24.sp) }
                            }
                            if (selected) {
                                TriggerDetailEditor(t, param, apps, bondedDevices, onParam, onOpenPicker)
                            }
                        }
                    }
                }
                2 -> {
                    Text("やることを上から順に実行", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Orange)
                    actions.forEachIndexed { index, item ->
                        key(index, item.type) {
                            Column(Modifier.fillMaxWidth().glass(20, Palette.OrangeBg).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${item.type.icon} ${item.type.label}", color = Palette.Orange, fontWeight = FontWeight.Bold)
                                if (item.type.detail.isNotEmpty()) Text(item.type.detail, color = Palette.InkSoft, fontSize = 14.sp)
                                ActionDetailEditor(item, apps, onParam = { value ->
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
                            Box(Modifier.fillMaxWidth().pressable { showAdvanced = !showAdvanced }.glass(20, Palette.GlassCard).padding(16.dp)) {
                                Text(if (showAdvanced) "上級者向け（閉じる）" else "上級者向け（タップで開く）", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Palette.Purple)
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
                            }.glass(20, Palette.GlassCard).padding(16.dp)) {
                                Column {
                                    Text("＋ ${action.icon} ${action.label}", fontWeight = FontWeight.Bold, color = Palette.Ink, fontSize = 15.sp)
                                    if (action.detail.isNotEmpty()) Text(action.detail, color = Palette.InkSoft, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
                else -> {
                    Text("名前と条件", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Purple)
                    OutlinedTextField(value = name, onValueChange = onName, label = { Text("名前（空なら自動でつきます）") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Pink, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.InkSoft, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
                    Text("条件（任意）", color = Palette.Ink, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ConstraintType.values().forEach { c ->
                            val selected = constraintName == c.name
                            Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (selected) solidBrush(Palette.Purple) else tintBrush(Palette.Line)).clickable { onConstraint(c.name) }.padding(horizontal = 16.dp, vertical = 8.dp)) { Text(c.label, color = if (selected) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) }
                        }
                    }
                    Text("平日だけ＝月〜金／夜だけ＝21時〜朝6時", color = Palette.InkSoft, fontSize = 13.sp)
                    if (constraintName == ConstraintType.BATTERY_ABOVE.name) {
                        Text("何%以上で実行する？", color = Palette.Ink, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("50", "80", "100").forEach { v ->
                                val sel = (constraintParam.ifBlank { "50" }) == v
                                Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (sel) solidBrush(Palette.Purple) else tintBrush(Palette.Line)).clickable { onConstraintParam(v) }.padding(horizontal = 14.dp, vertical = 8.dp)) { Text("${v}%", color = if (sel) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().glass(20, Palette.GlassCard).padding(16.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("できあがり", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Palette.InkSoft)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                // プレビューには生のパラメータ文字列（sunset@35.6,… や曜日コード）を出さず、読める形に整形する（v2.13.0）
                                val trigLabel = when (t) {
                                    TriggerType.SUN_EVENT -> "${t.icon} " + if (param.startsWith("sunrise")) "日の出" else "日の入り"
                                    TriggerType.TIME -> { val days = Logic.timeDaysOf(param); val dayStr = if (days != null && days.size < 7) "・" + days.sorted().joinToString("") { d -> listOf("", "日", "月", "火", "水", "木", "金", "土")[d] } else ""; "${t.icon} ${t.label}（${param.substringBefore("@")}$dayStr）" }
                                    TriggerType.LOCATION -> "${t.icon} ${t.label}" + (param.split("@").getOrNull(2)?.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: "")
                                    TriggerType.APP_LAUNCH, TriggerType.APP_CLOSED -> "${t.icon} ${t.label}" + (apps.firstOrNull { it.pkg == param }?.label?.let { "（$it）" } ?: "")
                                    TriggerType.NOTIFICATION_POSTED -> { val inner = listOf(apps.firstOrNull { it.pkg == param.substringBefore("|") }?.label ?: "", param.substringAfter("|", "")).filter { it.isNotBlank() }.joinToString("・"); "${t.icon} ${t.label}" + if (inner.isNotBlank()) "（$inner）" else "" }
                                    else -> "${t.icon} ${t.label}" + if (param.isNotBlank()) "（$param）" else ""
                                }
                                Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.PinkBg)).padding(horizontal = 12.dp, vertical = 4.dp)) { Text(trigLabel, color = Palette.Pink, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                                Text("→", color = Palette.InkSoft)
                                actions.forEach { item ->
                                    val actLabel = "${item.type.icon} " + (if (item.type == ActionType.LAUNCH_APP && item.param.isNotBlank()) "${item.type.label}（${apps.firstOrNull { it.pkg == item.param }?.label ?: item.param.substringAfterLast('.')}）" else item.type.label)
                                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.OrangeBg)).padding(horizontal = 12.dp, vertical = 4.dp)) { Text(actLabel, color = Palette.Orange, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                                }
                                if (ConstraintType.valueOf(constraintName) != ConstraintType.NONE) {
                                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.PurpleBg)).padding(horizontal = 12.dp, vertical = 4.dp)) { Text(ConstraintType.valueOf(constraintName).label, color = Palette.Purple, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                                }
                            }
                        }
                    }
                    configurationError(t, param, actions)?.let { Text(it, color = Palette.Orange, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                    if (isEditing && onDelete != null) {
                        // 削除はタイルから外し、編集の中に畳んだ（危険な操作を主操作と並べない。v2.13.0）
                        Text("この自動化を削除する", color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.clickable { onDelete() }.padding(vertical = 4.dp))
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onBack, shape = RoundedCornerShape(999.dp), modifier = Modifier.weight(1f)) { Text("もどる", fontSize = 15.sp, color = Palette.Pink) }
            if (step < 3) PrimaryButton("次へ", modifier = Modifier.weight(1f)) { onNext() }
            else PrimaryButton("保存する", modifier = Modifier.weight(1f), enabled = !saveBlocked) { onSave() }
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
    onOpenPicker: (String) -> Unit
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
                    onParam("%02d:%02d".format(h, m) + suffix)
                }
                val hourState = rememberLazyListState(initialFirstVisibleItemIndex = (curH - 1).coerceAtLeast(0))
                val minState = rememberLazyListState(initialFirstVisibleItemIndex = ((curM / 5) - 1).coerceAtLeast(0))
                Text("時刻：${"%02d:%02d".format(curH, curM)}", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                LazyRow(state = hourState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items((0..23).toList()) { h ->
                        Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (curH == h) solidBrush(Palette.Pink) else tintBrush(Palette.Line)).clickable { setTime(h, curM) }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text("${h}時", color = if (curH == h) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
                LazyRow(state = minState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items((0..55 step 5).toList()) { m ->
                        Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (curM == m) solidBrush(Palette.Pink) else tintBrush(Palette.Line)).clickable { setTime(curH, m) }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text("${m}分", color = if (curM == m) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
                Text(if (Logic.timeDaysOf(param)?.isEmpty() == true) "曜日を1つ以上選んでください。このままだと保存できません" else "曜日（全部オンなら毎日）", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1 to "日", 2 to "月", 3 to "火", 4 to "水", 5 to "木", 6 to "金", 7 to "土").forEach { (d, label) ->
                        val curSet = Logic.timeDaysOf(param) ?: setOf(1, 2, 3, 4, 5, 6, 7)
                        val on = curSet.contains(d)
                        Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (on) solidBrush(Palette.Pink) else tintBrush(Palette.Line)).clickable {
                            val ns = curSet.toMutableSet(); if (ns.contains(d)) ns.remove(d) else ns.add(d)
                            val suffix = when {
                                ns.isEmpty() -> "@"
                                ns.size == 7 -> ""
                                else -> "@" + ns.sorted().joinToString("")
                            }
                            onParam(timePart + suffix)
                        }.padding(horizontal = 11.dp, vertical = 8.dp)) { Text(label, color = if (on) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    }
                }
            }
            TriggerType.SUN_EVENT -> {
                val mode = param.substringBefore("@"); val llPart = param.substringAfter("@", "")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("sunrise" to "日の出", "sunset" to "日の入り").forEach { (v, label) ->
                        Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (mode == v) solidBrush(Palette.Pink) else tintBrush(Palette.Line)).clickable { onParam(v + if (llPart.isNotBlank()) "@$llPart" else "") }.padding(horizontal = 16.dp, vertical = 8.dp)) { Text(label, color = if (mode == v) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold) }
                    }
                }
                Box(Modifier.fillMaxWidth().pressable {
                    val ll = Engine.lastKnownLatLng(context)
                    if (ll != null) onParam("$mode@${ll.first},${ll.second}") else Toast.makeText(context, "位置が取れなかった。位置情報を許可してね", Toast.LENGTH_LONG).show()
                }.glass(20, Palette.GlassCard).padding(16.dp)) {
                    Text(if (llPart.isNotBlank()) "場所は設定済み（タップで更新）" else "今いる場所を使う（必須）", fontWeight = FontWeight.Bold, color = Palette.Pink, fontSize = 15.sp)
                }
                if (llPart.isBlank()) Text("場所が決まらないと、日の出・日の入りは計算できません", color = Palette.Orange, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            TriggerType.LOCATION -> {
                val lparts = param.split("@")
                val mode = lparts.getOrNull(0) ?: "arrive"; val llPart = lparts.getOrNull(1) ?: ""; val placeName = lparts.getOrNull(2) ?: ""
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("arrive" to "着いたら", "leave" to "離れたら").forEach { (v, label) ->
                        Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (mode == v) solidBrush(Palette.Pink) else tintBrush(Palette.Line)).clickable { onParam("$v@$llPart@$placeName") }.padding(horizontal = 16.dp, vertical = 8.dp)) { Text(label, color = if (mode == v) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold) }
                    }
                }
                Box(Modifier.fillMaxWidth().pressable {
                    val ll = Engine.lastKnownLatLng(context)
                    if (ll != null) onParam("$mode@${ll.first},${ll.second}@$placeName") else Toast.makeText(context, "位置が取れなかった。位置情報を許可してね", Toast.LENGTH_LONG).show()
                }.glass(20, Palette.GlassCard).padding(16.dp)) {
                    Text(if (llPart.isNotBlank()) "場所は設定済み（タップで更新）" else "今いる場所を使う（必須）", fontWeight = FontWeight.Bold, color = Palette.Pink, fontSize = 15.sp)
                }
                OutlinedTextField(value = placeName, onValueChange = { onParam("$mode@$llPart@$it") }, label = { Text("場所の名前（例：家）") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Pink, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.Pink, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
                if (llPart.isBlank()) Text("場所が決まらないと動きません", color = Palette.Orange, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("バックグラウンド監視で検出します（半径200m）", color = Palette.InkSoft, fontSize = 13.sp)
            }
            TriggerType.BATTERY_LOW -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("10%", "20%", "30%", "50%").forEach { v ->
                        Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (param == v) solidBrush(Palette.Pink) else tintBrush(Palette.Line)).clickable { onParam(v) }.padding(horizontal = 16.dp, vertical = 8.dp)) { Text(v, color = if (param == v) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold) }
                    }
                }
                Text("バックグラウンド監視が必要です", color = Palette.InkSoft, fontSize = 13.sp)
            }
            TriggerType.BATTERY_RISES -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("50%", "80%", "100%").forEach { v ->
                        Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (param == v) solidBrush(Palette.Pink) else tintBrush(Palette.Line)).clickable { onParam(v) }.padding(horizontal = 16.dp, vertical = 8.dp)) { Text(v, color = if (param == v) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold) }
                    }
                }
                Text("バックグラウンド監視が必要です", color = Palette.InkSoft, fontSize = 13.sp)
            }
            TriggerType.WIFI_CONNECTED -> {
                OutlinedTextField(value = param, onValueChange = onParam, label = { Text("家のWi-Fi名（空なら、どのWi-Fiでも）") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Pink, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.InkSoft, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
                Text("Wi-Fiそのものにつながったときに動きます。ネットの本線がモバイルのままでも見ます。", color = Palette.InkSoft, fontSize = 13.sp)
                Text("バックグラウンド監視が必要です", color = Palette.InkSoft, fontSize = 13.sp)
            }
            TriggerType.BLUETOOTH -> {
                Text("つながったら動かす機器（選ばなければ全部）", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (param.isBlank()) solidBrush(Palette.Pink) else tintBrush(Palette.Line)).clickable { onParam("") }.padding(horizontal = 16.dp, vertical = 8.dp)) { Text("すべて", color = if (param.isBlank()) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold) }
                    bondedDevices.forEach { (devName, addr) ->
                        Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (param == addr) solidBrush(Palette.Pink) else tintBrush(Palette.Line)).clickable { onParam(addr) }.padding(horizontal = 16.dp, vertical = 8.dp)) { Text(devName, color = if (param == addr) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold) }
                    }
                }
                if (bondedDevices.isEmpty()) Text("機器の名前を出すには許可が要ります。保存後の案内で許可できます（「すべて」なら今でも動きます）", color = Palette.InkSoft, fontSize = 13.sp)
            }
            TriggerType.APP_LAUNCH, TriggerType.APP_CLOSED -> {
                val selLabel = apps.firstOrNull { it.pkg == param }?.label
                Box(Modifier.fillMaxWidth().pressable { onOpenPicker("trigger") }.glass(20, Palette.GlassCard).padding(16.dp)) {
                    Text(if (selLabel != null) "対象のアプリ：$selLabel（タップで変更）" else "アプリを選ぶ（必須）", fontWeight = FontWeight.Bold, color = Palette.Pink, fontSize = 15.sp)
                }
                Text("バックグラウンド監視が必要です", color = Palette.InkSoft, fontSize = 13.sp)
            }
            TriggerType.NOTIFICATION_POSTED -> {
                val npkg = param.substringBefore("|")
                val selLabel = apps.firstOrNull { it.pkg == npkg }?.label
                Box(Modifier.fillMaxWidth().pressable { onOpenPicker("trigger") }.glass(20, Palette.GlassCard).padding(16.dp)) {
                    Text(if (selLabel != null) "対象のアプリ：$selLabel（タップで変更）" else "アプリを選ぶ（必須）", fontWeight = FontWeight.Bold, color = Palette.Pink, fontSize = 15.sp)
                }
                OutlinedTextField(value = param.substringAfter("|", ""), onValueChange = { onParam("$npkg|$it") }, label = { Text("キーワード（空なら全部の通知）") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Pink, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.Pink, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
                Text("メール・メッセージ・お支払いの通知も、ここで拾えます", color = Palette.InkSoft, fontSize = 13.sp)
            }
            TriggerType.NFC -> {
                val activity = context as? MainActivity
                DisposableEffect(activity) {
                    activity?.setNfcListener { id ->
                        if (id.isBlank()) Toast.makeText(context, "このタグは識別できません", Toast.LENGTH_SHORT).show()
                        else {
                            onParam(id)
                            Toast.makeText(context, "このタグを覚えたよ", Toast.LENGTH_SHORT).show()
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
                        Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (param == v) solidBrush(Palette.Pink) else tintBrush(Palette.Line)).clickable { onParam(v) }.padding(horizontal = 16.dp, vertical = 8.dp)) { Text(label, color = if (param == v) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold) }
                    }
                }
                Text("バックグラウンド監視が必要です", color = Palette.InkSoft, fontSize = 13.sp)
            }
            else -> {}
        }
    }
}

@Composable
private fun ActionDetailEditor(item: ActionItem, apps: List<AppEntry>, onParam: (String) -> Unit, onOpenPicker: () -> Unit) {
    val action = item.type
    Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (action) {
            ActionType.NOTIFICATION -> OutlinedTextField(value = item.param, onValueChange = onParam, label = { Text("通知の文（空なら「実行しました」）") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Orange, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.InkSoft, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
            ActionType.SPEAK -> OutlinedTextField(value = item.param, onValueChange = onParam, label = { Text("読み上げる文（空なら「実行しました」）") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Orange, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.InkSoft, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
            ActionType.LAUNCH_APP -> {
                val selLabel = apps.firstOrNull { it.pkg == item.param }?.label
                Box(Modifier.fillMaxWidth().pressable { onOpenPicker() }.glass(20, Palette.GlassCard).padding(16.dp)) {
                    Text(if (selLabel != null) "起動するアプリ：$selLabel（タップで変更）" else "起動するアプリを選ぶ（必須）", fontWeight = FontWeight.Bold, color = Palette.Orange, fontSize = 15.sp)
                }
            }
            ActionType.WALLPAPER -> {
                Text("壁紙の色", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("黒", "白", "ピンク", "水色", "紫", "オレンジ").forEach { v ->
                        val sel = item.param.ifBlank { "黒" } == v
                        Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (sel) solidBrush(Palette.Orange) else tintBrush(Palette.Line)).clickable { onParam(v) }.padding(horizontal = 14.dp, vertical = 8.dp)) { Text(v, color = if (sel) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    }
                }
            }
            ActionType.REPEAT -> {
                Text("繰り返す回数", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("2回", "3回", "5回").forEach { v ->
                        val sel = item.param.ifBlank { "2回" } == v
                        Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (sel) solidBrush(Palette.Orange) else tintBrush(Palette.Line)).clickable { onParam(v) }.padding(horizontal = 14.dp, vertical = 8.dp)) { Text(v, color = if (sel) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    }
                }
            }
            ActionType.WAIT -> {
                Text("待つ長さ", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("10秒", "30秒", "1分", "5分").forEach { v ->
                        val sel = item.param.ifBlank { "30秒" } == v
                        Box(Modifier.clip(RoundedCornerShape(999.dp)).background(if (sel) solidBrush(Palette.Orange) else tintBrush(Palette.Line)).clickable { onParam(v) }.padding(horizontal = 14.dp, vertical = 8.dp)) { Text(v, color = if (sel) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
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
                    OutlinedTextField(value = item.param, onValueChange = onParam, label = { Text(fieldLabel) }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Palette.InputFace, unfocusedContainerColor = Palette.InputFace, focusedBorderColor = Palette.Orange, unfocusedBorderColor = Palette.Line, focusedLabelColor = Palette.Orange, unfocusedLabelColor = Palette.InkSoft, focusedTextColor = Palette.Ink, unfocusedTextColor = Palette.Ink))
                }
            }
        }
    }
}
