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
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 色は「いまダークか」の状態1つから決める。値を読む描画は、切り替わると自動でやり直される
// （以前は色の変数を描画のたびに書き換えていて、再描画されない部品が古い色のまま残る恐れがあった）
object Palette {
    private var dark by mutableStateOf(false)

    // 端末のダーク設定の変化を受け取る。同じ値なら何もしない
    fun applyDark(value: Boolean) {
        if (dark != value) dark = value
    }

    val Paper: Color get() = if (dark) Color(0xFF1B1713) else Color(0xFFFFFBF7)
    val Ink: Color get() = if (dark) Color(0xFFF3EDE6) else Color(0xFF26221F)
    val InkSoft: Color get() = if (dark) Color(0xFFD8CFC2) else Color(0xFF554D44)
    val Pink: Color get() = if (dark) Color(0xFFF78FB8) else Color(0xFFC2185B)
    val PinkBg: Color get() = if (dark) Color(0xFF3D2230) else Color(0xFFFCE7F1)
    val Orange: Color get() = if (dark) Color(0xFFFFAB7A) else Color(0xFFE65100)
    val OrangeBg: Color get() = if (dark) Color(0xFF402A1C) else Color(0xFFFFEDD9)
    val Purple: Color get() = if (dark) Color(0xFFCE9BE8) else Color(0xFF6A1B9A)
    val PurpleBg: Color get() = if (dark) Color(0xFF2F2140) else Color(0xFFF1E6F7)
    val Sky: Color get() = if (dark) Color(0xFF7CC7F0) else Color(0xFF0277BD)
    val SkyBg: Color get() = if (dark) Color(0xFF1D3242) else Color(0xFFE0F2FB)
    val CardWhite: Color get() = if (dark) Color(0xFF292219) else Color.White
    val Line: Color get() = if (dark) Color(0xFF3A322A) else Color(0xFFEDE6DA)
    val GlassHi: Color get() = if (dark) Color.White.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.75f)
    val GlassLo: Color get() = if (dark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.15f)
    val GlassCard: Color get() = if (dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.58f)
    val GlassCardTop: Color get() = if (dark) Color.White.copy(alpha = 0.19f) else Color.White.copy(alpha = 0.62f)
    val GlassCardBottom: Color get() = if (dark) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.54f)
    val InputFace: Color get() = if (dark) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.84f)
    val BlobA: Color get() = if (dark) Color(0xFF4E2438) else Color(0xFFF8BBD0)
    val BlobB: Color get() = if (dark) Color(0xFF3D2230) else Color(0xFFFCE7F1)
    val BlobC: Color get() = if (dark) Color(0xFF5A2A40) else Color(0xFFF5A8C0)
    val OnSolid: Color
        get() = if (dark) Color(0xFF1B1713) else Color.White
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
// 支援機能（TalkBack）に「ボタン」と読ませるため、役割を既定で付ける。選ぶ行は selected を渡すと選択状態も伝わる
@Composable
fun Modifier.pressable(enabled: Boolean = true, role: Role? = Role.Button, selected: Boolean? = null, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    return this.scale(if (pressed && enabled) 0.98f else 1f)
        .then(if (selected != null) Modifier.semantics { this.selected = selected } else Modifier)
        .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = role, onClick = onClick)
}

// 「試す」の実行をアプリ寿命のスコープで受け持つ（画面の回転や画面遷移で中断しない）。
// 同じ自動化の二重実行を防ぐため、実行中の id を状態として公開し、ボタンはそれを見て押せなくする。
// 結果の文は画面がいなくても取りこぼさないよう、バッファ付きの通り道に置き、画面が戻ったら受け取って出す
object TestRuns {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _running = MutableStateFlow<Set<Long>>(emptySet())
    val running: StateFlow<Set<Long>> = _running
    private val _results = Channel<String>(Channel.BUFFERED)
    val results: Flow<String> = _results.receiveAsFlow()

    // 実行を始めたら true。同じ id が実行中なら何もせず false
    fun start(id: Long, block: suspend () -> String): Boolean {
        var accepted = false
        _running.update { now -> if (id in now) { accepted = false; now } else { accepted = true; now + id } }
        if (!accepted) return false
        scope.launch {
            val message = try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { "試せませんでした" }
            finally { _running.update { it - id } }
            _results.trySend(message)
        }
        return true
    }
}

// 押せる範囲を高さ48dp以上にする（見た目の部品は中央に置いたまま。指で外しにくくする）
fun Modifier.tapTarget(): Modifier = this.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically)

@Composable
fun TapTarget(onClick: () -> Unit, modifier: Modifier = Modifier, pressStyle: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.heightIn(min = 48.dp).let { if (pressStyle) it.pressable { onClick() } else it.clickable(role = Role.Button, onClick = onClick) },
        contentAlignment = Alignment.Center,
        content = content
    )
}

// 選択チップ（選ぶ・切り替える丸い部品）。見た目と、支援機能に渡す役割・選択状態をここ1か所に集める
@Composable
fun Chip(
    label: String, selected: Boolean, accent: Color, onClick: () -> Unit,
    horizontal: Dp = 16.dp, fontSize: TextUnit = TextUnit.Unspecified, maxLines: Int = Int.MAX_VALUE
) {
    TapTarget(onClick, Modifier.semantics { this.selected = selected }) {
        Box(
            Modifier.clip(RoundedCornerShape(999.dp))
                .background(if (selected) solidBrush(accent) else tintBrush(Palette.Line))
                .padding(horizontal = horizontal, vertical = 8.dp)
        ) {
            Text(label, color = if (selected) Palette.OnSolid else Palette.Ink, fontWeight = FontWeight.Bold, fontSize = fontSize, maxLines = maxLines)
        }
    }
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
        // 最初の1フレームから正しい色で描けるよう、描画の前に端末のダーク設定を反映する
        Palette.applyDark(
            (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        )
        enableEdgeToEdge()
        Engine.ensureChannel(this)
        lifecycleScope.launch(Dispatchers.IO) { StateStore(this@MainActivity).migrateAiKey() }
        MonitorWorker.enqueue(this)
        setContent {
            val dark = isSystemInDarkTheme()
            SideEffect { Palette.applyDark(dark) }
            MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Palette.Pink, background = Palette.Paper, surface = Palette.CardWhite) else lightColorScheme(primary = Palette.Pink, background = Palette.Paper, surface = Palette.CardWhite)) {
                Surface(Modifier.fillMaxSize(), color = Color.Transparent) { Box(Modifier.fillMaxSize()) { AppBackground(); KikkakeApp() } }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    // 裏で答えられなかった「AIに聞く」を、前面に出てから実行する
    private fun runTappedAi() {
        val macro = Engine.takeAiTap(this, intent ?: return) ?: return
        android.widget.Toast.makeText(this, "回答を作っています…", android.widget.Toast.LENGTH_SHORT).show()
        lifecycleScope.launch(Dispatchers.IO) {
            val result = Engine.execute(this@MainActivity, macro, manual = true)
            withContext(Dispatchers.Main) {
                android.widget.Toast.makeText(this@MainActivity, result.message, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        runTappedAi()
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

// 入力欄つきのダイアログを画面テストで試すための切り替え。true のときはダイアログを別の窓にせず、その場に描く。
// （Robolectric では、別窓のダイアログに入力欄があると描画が落ち着かず、テストが進まないため。アプリ本体では常に false）
val LocalInlineDialogs = staticCompositionLocalOf { false }

@Composable
fun KikkakeDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit
) {
    if (!LocalInlineDialogs.current) {
        AlertDialog(onDismissRequest = onDismissRequest, title = title, text = text, confirmButton = confirmButton, dismissButton = dismissButton)
        return
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.padding(24.dp)) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ProvideTextStyle(MaterialTheme.typography.headlineSmall) { title() }
                text()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { dismissButton(); confirmButton() }
            }
        }
    }
}

private data class ActionConfirmation(val macro: Macro?, val title: String, val button: String, val onConfirm: (Macro) -> Unit)

// ---- ダイアログ（KikkakeScreens から切り出し。入力中の状態は各ダイアログの中で持つ） ----

@Composable
private fun ImportDialog(onDismiss: () -> Unit, onAdd: (List<Macro>) -> Unit) {
    // 貼り付けた文と確認中かどうかは、回転しても消えないよう保つ（確認の一覧は文から作り直す）
    var text by rememberSaveable { mutableStateOf("") }
    var previewing by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf(false) }
    val shown = remember(text, previewing) { if (previewing) importJson(text)?.takeIf { it.isNotEmpty() } else null }
    KikkakeDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (shown == null) "自動化を読み込む" else "読み込む内容を確認") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (shown == null) {
                    Text("書き出した文を貼り付けてください。追加される自動化はオフの状態になります。")
                    OutlinedTextField(value = text, onValueChange = { text = it; error = false },
                        modifier = Modifier.fillMaxWidth().height(140.dp), isError = error)
                    if (error) Text("読み込めませんでした。書き出した文を確認してください。")
                } else {
                    LazyColumn(Modifier.heightIn(max = 250.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(shown) { macro ->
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
                if (shown == null) {
                    val ok = importJson(text)?.isNotEmpty() == true
                    previewing = ok
                    error = !ok
                } else {
                    onAdd(shown)
                }
            }) { Text(if (shown == null) "内容を確認" else "オフのまま追加") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("やめる") } }
    )
}

@Composable
private fun ActionConfirmDialog(macro: Macro, title: String, button: String, onConfirm: (Macro) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { DangerousActionExplanations(macro.actions) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm(macro) }) { Text(button) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("やめる") } }
    )
}

@Composable
private fun ExportConfirmDialog(kinds: List<String>, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("書き出す前に確認") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("書き出した文は、選んだ共有先のアプリにそのまま渡ります。次の内容が含まれています。")
                kinds.forEach { Text("・$it") }
                Text("渡したくない内容は、先に自動化から外してください。", color = Palette.InkSoft, fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("書き出す") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("やめる") } }
    )
}

// AIに聞く の設定（状態を持つ側）。キーの読み書きは裏で行う
@Composable
private fun AiSettingsDialog(stateStore: StateStore, onChanged: (ApiKeyStatus) -> Unit, onDismiss: () -> Unit) {
    var status by remember { mutableStateOf<ApiKeyStatus?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(stateStore) { status = withContext(Dispatchers.IO) { stateStore.aiApiKeyStatus() } }
    fun write(key: String, failure: String) {
        saving = true; error = null
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { stateStore.aiApiKey = key }.isSuccess }
            saving = false
            if (ok) {
                val next = withContext(Dispatchers.IO) { stateStore.aiApiKeyStatus() }
                status = next
                onChanged(next)
            } else error = failure
        }
    }
    AiKeySettingsDialog(
        status = status, saving = saving, error = error,
        onSave = { key -> write(key, "キーを保存できませんでした。") },
        onDelete = { write("", "キーを削除できませんでした。") },
        onDismiss = onDismiss
    )
}

// AIに聞く の設定（表示側）。
// - 設定済みなら末尾4桁で示す。空欄で保存しても消さない（以前は空欄保存＝削除で、開いて閉じるだけで消えた）
// - 削除は専用のボタンと確認から
// - 入力欄はキーボードに学習・予測させない。入力中のキーは画面の保存状態に入れない（回転で消えてよい）
@Composable
internal fun AiKeySettingsDialog(
    status: ApiKeyStatus?, saving: Boolean, error: String?,
    onSave: (String) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    KikkakeDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("AIに聞く の設定") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("まず端末内の Gemini Nano を試します。キーを保存すると、端末内で回答できない時に質問文を Google の Gemini API に送信します。", fontSize = 14.sp)
                when (status) {
                    null -> Text("いまのキー：確認中…", fontSize = 13.sp, color = Palette.InkSoft)
                    ApiKeyStatus.None -> Text("いまのキー：未設定", fontSize = 13.sp, color = Palette.InkSoft)
                    is ApiKeyStatus.Saved -> Text("いまのキー：設定済み（末尾 ${status.suffix}）", fontSize = 13.sp, color = Palette.Ink, fontWeight = FontWeight.Bold)
                    ApiKeyStatus.Unreadable -> Text("保存したキーを読めなくなりました（端末の暗号鍵が変わった可能性があります）。もう一度入力してください。", fontSize = 13.sp, color = Palette.Orange, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = input, onValueChange = { input = it },
                    label = { Text(if (status is ApiKeyStatus.Saved) "新しいキー（変える時だけ）" else "Gemini APIキー（任意）") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp), enabled = !saving
                )
                Text("キーは端末内で暗号化し、バックアップに含めません。変えない時は空欄のままで大丈夫です。", fontSize = 13.sp, color = Palette.InkSoft)
                if (status is ApiKeyStatus.Saved || status == ApiKeyStatus.Unreadable) {
                    TextButton(enabled = !saving, onClick = { confirmDelete = true }) { Text("キーを削除…", color = Palette.Orange) }
                }
                if (error != null) Text(error, color = Palette.Pink)
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && input.isNotBlank(), onClick = {
                when (val r = ApiKeyEdit.onSave(input)) {
                    ApiKeyEdit.Result.Keep -> {}
                    is ApiKeyEdit.Result.Replace -> { onSave(r.key); input = "" }
                }
            }) { Text("保存する") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("閉じる") } }
    )
    if (confirmDelete) {
        KikkakeDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("APIキーを削除しますか？") },
            text = { Text("削除すると、端末内で答えられない時に Gemini API を使わなくなります。使うには、もう一度キーを入力します。") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("削除する", color = Palette.Orange) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("やめる") } }
        )
    }
}

@Composable
private fun DangerousActionExplanations(actions: List<ActionItem>) {
    Column(Modifier.heightIn(max = 250.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.filter { it.type.needsActivationConfirmation }.forEach { item ->
            val explanation = when (item.type) {
                ActionType.WEATHER_NOTIFY -> "おおよその位置を Open-Meteo に送ります。"
                ActionType.WEB_REQUEST -> "次の送信先にアクセスします。 ${item.param}"
                ActionType.WALLPAPER -> "今のホーム画面の壁紙は保存できないため、元の写真には自動で戻せません。ロック画面の壁紙はそのままです。"
                else -> item.param
            }
            Text(item.type.label, fontWeight = FontWeight.Bold)
            Text(explanation)
        }
    }
}

// 通知の出し方は Snackbar に統一する。どの画面でも出せるよう、ホストは画面の外側に1つだけ置く
@Composable
fun KikkakeApp() {
    val snackbarHost = remember { SnackbarHostState() }
    Box(Modifier.fillMaxSize()) {
        KikkakeScreens(snackbarHost)
        // 下の主ボタン（つくる・次へ）に重ならないよう少し上げる
        SnackbarHost(snackbarHost, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KikkakeScreens(snackbarHost: SnackbarHostState) {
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
    var helpReturn by rememberSaveable { mutableStateOf("feed") }
    var trialDone by remember { mutableStateOf(stateStore.trialDone) }
    // 初回は困りごとだけを見せる。例の一覧は「ほかの例を見る」まで出さない（戻るとまた困りごとから）
    var showExamples by rememberSaveable { mutableStateOf(false) }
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
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    // フィードの位置と「仕組みを見る」の開閉は画面より上で持つ。マイセットやブックマークから戻っても元の場所に戻る
    // （どちらも保存可能な状態なので、回転やプロセスの作り直しでも残る）
    val feedListState = rememberLazyListState()
    var feedExpanded by rememberSaveable(stateSaver = listSaver<Set<String>, String>(save = { it.toList() }, restore = { it.toSet() })) { mutableStateOf(emptySet<String>()) }
    val toggleExpanded: (String) -> Unit = { name -> feedExpanded = if (name in feedExpanded) feedExpanded - name else feedExpanded + name }
    // 「試す」の実行状態と結果はアプリ寿命の TestRuns が持つ。ここは見るだけ
    val testsRunning by TestRuns.running.collectAsState()
    LaunchedEffect(Unit) { TestRuns.results.collect { snackbarHost.showSnackbar(it) } }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { resumeTick++; macros = store.load() } }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    // 通知許可は、最初の自動化ができてから頼む（UX-15）。
    // 保存直後の許可案内（permGuide）が出ている間は待ち、閉じてから窓を出す（2つが重ならないように）
    // 確認ダイアログは回転・プロセス死をまたいで出したままにする
    var permGuide by rememberSaveable(stateSaver = MacroSaver) { mutableStateOf<Macro?>(null) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { resumeTick++ }
    var askedForNotifications by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(screen, macros, monitoringEnabled, permGuide) {
        val needsNotifications = monitoringEnabled || macros.any { m -> m.enabled && m.actions.any { it.type.needsRunNotification } }
        if ((screen == "home" || screen == "customize") && needsNotifications && !askedForNotifications && permGuide == null &&
            Build.VERSION.SDK_INT >= 33 && !Engine.hasNotificationPermission(context)) {
            askedForNotifications = true
            permLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val wizard = rememberSaveable(saver = WizardState.Saver) { WizardState() }
    // ウィザードの画面内の状態（スクロール位置・「上級者向け」の開閉・「ことばで作る」の入力）を、
    // アプリ選択の画面へ行って戻る間も保つ入れ物。新しく始める時に空にする
    val wizardHolder = rememberSaveableStateHolder()
    var showLeaveConfirm by rememberSaveable { mutableStateOf(false) }
    // 確認ダイアログは回転・プロセス死をまたいで出したままにする（permGuide は通知の許可より前で宣言）
    var showExportConfirm by rememberSaveable { mutableStateOf(false) }
    fun exportKinds() = exportSensitiveKinds(macros)
    fun shareExport() {
        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, exportJson(macros)) }
        if (PermNav.openFirst(listOf(Intent.createChooser(send, "自動化を書き出す"))) { context.startActivity(it) } < 0) {
            scope.launch { snackbarHost.showSnackbar("書き出し先のアプリが見つかりませんでした") }
        }
    }
    var showImport by rememberSaveable { mutableStateOf(false) }
    var confirmEnable by rememberSaveable(stateSaver = MacroSaver) { mutableStateOf<Macro?>(null) }
    var confirmTest by rememberSaveable(stateSaver = MacroSaver) { mutableStateOf<Macro?>(null) }
    var confirmTemplate by rememberSaveable(stateSaver = MacroSaver) { mutableStateOf<Macro?>(null) }
    // 確認ダイアログを挟んでも、追加後の案内文（「オフで追加したよ…」など）を失わないよう一緒に持つ
    var confirmTemplateMessage by rememberSaveable { mutableStateOf("") }
    var confirmWizard by rememberSaveable(stateSaver = MacroSaver) { mutableStateOf<Macro?>(null) }
    var showAiSettings by rememberSaveable { mutableStateOf(false) }
    var aiKeyStatus by remember { mutableStateOf<ApiKeyStatus?>(null) }

    // 保存直後の許可案内。案内に通知の行があれば、それで通知を頼んだことにする（閉じた後にもう一度窓を出さない）
    fun showPermGuideIfNeeded(m: Macro) {
        if (!m.enabled) return
        val keys = missingPermKeys(context, listOf(m))
        if (keys.isEmpty()) return
        if ("notif" in keys) askedForNotifications = true
        permGuide = m
    }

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
        wizardHolder.removeState("wizard")
        wizard.begin(m)
        showLeaveConfirm = false
        screen = "wizard"
    }
    // 1段目から抜ける時、保存していない変更があれば確かめる（黙って捨てない）
    fun leaveWizard() {
        if (wizard.isDirty) showLeaveConfirm = true else screen = "home"
    }

    fun runTest(m: Macro) {
        // 声で知らせる等の完了待ちがあるため、テストはアプリ寿命のスコープで実行する（回転・画面遷移で止めない）。
        // 実行中の二度押しは TestRuns が受け付けない
        val appContext = context.applicationContext
        TestRuns.start(m.id) { withContext(Dispatchers.IO) { Engine.executeTest(appContext, m).message } }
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

    fun wizardDraft(): Macro = wizard.toDraft(macros)

    fun addMacro(draft: Macro, message: String) {
        stateStore.trialDone = true
        trialDone = true
        val (all, created) = store.add(listOf(draft))
        macros = all
        val m = created.single()
        afterMacroChange(m.id)
        showPermGuideIfNeeded(m)
        highlightId = m.id
        tryNowId = m.id
        scope.launch {
            listState.animateScrollToItem(HomeList.macroRowIndex(macros, m.id) ?: HomeList.HEADER_ITEMS)
            snackbarHost.showSnackbar(message)
        }
    }

    fun persistWizard(draft: Macro) {
        if (wizard.editingId > 0 && macros.any { it.id == wizard.editingId }) {
            macros = store.update { list -> list.map { if (it.id == wizard.editingId) draft else it } }
            afterMacroChange(wizard.editingId)
            showPermGuideIfNeeded(draft)
            scope.launch { snackbarHost.showSnackbar("直したよ") }
        } else {
            addMacro(draft, "作れたよ！「${draft.name}」")
        }
        confirmWizard = null
        showLeaveConfirm = false
        screen = "home"
    }

    if (pickerTarget.isNotEmpty()) {
        BackHandler { pickerTarget = "" }
        val actionIndex = pickerTarget.substringAfter("action:", "").toIntOrNull()
        val triggerSelection = pickerTarget == "trigger"
        AppPickerScreen(
            title = when {
                !triggerSelection -> "どのアプリを起動する？"
                wizard.trigger == TriggerType.APP_CLOSED.name -> "どのアプリを閉じたら？"
                wizard.trigger == TriggerType.NOTIFICATION_POSTED.name -> "どのアプリの通知？"
                else -> "どのアプリを開いたら？"
            },
            selected = if (triggerSelection) wizard.param.substringBefore("|") else actionIndex?.let { wizard.actions.getOrNull(it)?.param }.orEmpty(),
            onSelect = { pkg ->
                if (triggerSelection) {
                    val keyword = wizard.param.substringAfter("|", "")
                    wizard.param = if (wizard.trigger == TriggerType.NOTIFICATION_POSTED.name && keyword.isNotBlank()) "$pkg|$keyword" else pkg
                } else {
                    wizard.actions = wizard.actions.mapIndexed { index, item -> if (index == actionIndex) item.copy(param = pkg) else item }
                }
                pickerTarget = ""
            },
            onBack = { pickerTarget = "" }
        )
        return
    }

    if (screen == "wizard") {
        BackHandler { if (wizard.step > 1) wizard.step-- else leaveWizard() }
        val saveWizard = {
            val draft = wizardDraft()
            if (draft.enabled && draft.actions.any { it.type.needsActivationConfirmation }) { showLeaveConfirm = false; confirmWizard = draft }
            else persistWizard(draft)
        }
        wizardHolder.SaveableStateProvider("wizard") {
        WizardScreen(
            step = wizard.step, triggerName = wizard.trigger, param = wizard.param, actions = wizard.actions,
            constraintName = wizard.constraint, name = wizard.name, isEditing = wizard.editingId > 0,
            onTrigger = { wizard.trigger = it; wizard.param = when (it) { TriggerType.TIME.name -> "22:00"; TriggerType.BATTERY_LOW.name -> "20%"; TriggerType.BATTERY_RISES.name -> "80%"; TriggerType.SUN_EVENT.name -> "sunset"; TriggerType.LOCATION.name -> "arrive"; TriggerType.DND_STATE.name, TriggerType.POWER_SAVE.name, TriggerType.AIRPLANE.name -> "on"; else -> "" } },
            onParam = { wizard.param = it },
            onActions = { wizard.actions = it },
            constraintParam = wizard.constraintParam, onConstraintParam = { wizard.constraintParam = it },
            onOpenPicker = { pickerTarget = it },
            onConstraint = { wizard.constraint = it }, onName = { wizard.name = it },
            onMessage = { text -> scope.launch { snackbarHost.showSnackbar(text) } },
            draftEntry = {
                // 直している最中の自動化を、下書きで上書きしない
                if (!wizard.isEditing) {
                    val ai = remember { onDeviceAi(stateStore, stamp = aicoreStamp(context)) }
                    DisposableEffect(ai) { onDispose { ai.close() } }
                    ShortcutDraftCard(ai, rememberApps(), onDraft = { wizard.applyDraft(it) })
                }
            },
            draftNote = wizard.draftNote,
            onDelete = if (wizard.editingId > 0) { { val m = macros.find { it.id == wizard.editingId }; if (m != null) { deleteMacro(m); screen = "home" } } } else null,
            onNext = { if (wizard.step < 3) wizard.step++ },
            onBack = { if (wizard.step > 1) wizard.step-- else leaveWizard() },
            onSave = saveWizard
        )
        }
        if (showLeaveConfirm) {
            WizardLeaveDialog(
                saveBlockedReason = configurationError(TriggerType.valueOf(wizard.trigger), wizard.param, wizard.actions),
                onSave = saveWizard,
                onDiscard = { showLeaveConfirm = false; screen = "home" },
                onContinue = { showLeaveConfirm = false }
            )
        }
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
        BackHandler { screen = helpReturn }
        HelpScreen(onBack = { screen = helpReturn })
        return
    }

    permGuide?.let { g -> PermGuideDialog(macro = g, tick = resumeTick, onClose = { permGuide = null }, onStartMonitoring = { setMonitoring(true) }) }
    if (showImport) {
        ImportDialog(
            onDismiss = { showImport = false },
            onAdd = { items ->
                macros = store.add(items).first
                stateStore.trialDone = true
                trialDone = true
                showImport = false
                screen = "home"
                scope.launch { snackbarHost.showSnackbar("${items.size}件をオフの状態で追加しました") }
            }
        )
    }
    val (riskMacro, riskTitle, riskButton, onRiskConfirm) = when {
        confirmEnable != null -> ActionConfirmation(confirmEnable, "自動化をオンにしますか？", "オンにする") { macro ->
            setMacroEnabled(macro.id, true)
            showPermGuideIfNeeded(macro.copy(enabled = true))
        }
        confirmTest != null -> ActionConfirmation(confirmTest, "この動作を試しますか？", "試す", ::runTest)
        confirmTemplate != null -> ActionConfirmation(confirmTemplate, "この自動化を追加しますか？", "追加する") { macro ->
            addMacro(macro, confirmTemplateMessage.ifBlank { "追加したよ！「${macro.name}」" })
            screen = "home"
        }
        else -> ActionConfirmation(null, "", "", {})
    }
    if (riskMacro != null) {
        ActionConfirmDialog(
            macro = riskMacro, title = riskTitle, button = riskButton, onConfirm = onRiskConfirm,
            onDismiss = { confirmEnable = null; confirmTest = null; confirmTemplate = null }
        )
    }
    if (showExportConfirm) {
        ExportConfirmDialog(
            kinds = exportKinds(),
            onConfirm = { showExportConfirm = false; shareExport() },
            onDismiss = { showExportConfirm = false }
        )
    }
    if (showAiSettings) {
        AiSettingsDialog(
            stateStore = stateStore,
            onChanged = { aiKeyStatus = it },
            onDismiss = { showAiSettings = false }
        )
    }

    // テンプレを自分の自動化にする共通処理（フィード／ブックマーク画面で共用）
    val useTemplate: (Template) -> Unit = { t ->
        if (macros.any { it.name == t.macroName }) {
            stateStore.trialDone = true
            trialDone = true
            scope.launch { snackbarHost.showSnackbar("「${t.macroName}」はもうあるよ") }
        } else {
            // 場所が要るきっかけは、自分の場所が決まるまでオフで置く
            val needsPlace = (t.trigger == TriggerType.LOCATION || t.trigger == TriggerType.SUN_EVENT) && "@" !in t.param
            val holdOff = (t.macroName == "帰宅モード" && t.trigger == TriggerType.WIFI_CONNECTED && t.param.isBlank()) ||
                (t.macroName == "車の地図" && t.trigger == TriggerType.BLUETOOTH && t.param.isBlank()) ||
                (t.macroName == "帰宅セット" && t.trigger == TriggerType.NFC && t.param.isBlank()) ||
                needsPlace
            val m = Macro(id = System.currentTimeMillis() + t.title.hashCode(), name = t.macroName, trigger = t.trigger, triggerParam = t.param, actions = t.actions, constraintType = t.constraintType, enabled = !holdOff)
            val message = when (t.macroName) {
                "帰宅モード" -> if (holdOff) "オフで追加したよ。家のWi-Fi名を入れてからオンにしてね" else "追加したよ！「${t.macroName}」"
                "車の地図" -> if (holdOff) "オフで追加したよ。車の機器を選んでからオンにしてね" else "追加したよ！「${t.macroName}」"
                "帰宅セット" -> if (holdOff) "オフで追加したよ。玄関のタグをかざして覚えてからオンにしてね" else "追加したよ！「${t.macroName}」"
                else -> if (needsPlace) "オフで追加したよ。編集で場所を決めてからオンにしてね" else "追加したよ！「${t.macroName}」"
            }
            if (m.actions.any { it.type.needsActivationConfirmation }) {
                confirmTemplateMessage = message
                confirmTemplate = m
            } else {
                addMacro(m, message)
                screen = "home"
            }
        }
    }

    // 「今日のおすすめ」のカレンダー読み取り。2回断られて窓が出なくなっても、設定画面から許可へ進める
    val askCalendarRead = rememberPermissionRequester("calendar_read") { resumeTick++ }
    if (screen == "customize") {
        LaunchedEffect(stateStore) { aiKeyStatus = withContext(Dispatchers.IO) { stateStore.aiApiKeyStatus() } }
        BackHandler { screen = "home" }
        CustomizeScreen(
            stateStore = stateStore,
            aiKeySet = aiKeyStatus is ApiKeyStatus.Saved,
            aiKeyLabel = when (val k = aiKeyStatus) {
                is ApiKeyStatus.Saved -> "APIキー：設定済み（末尾 ${k.suffix}）"
                ApiKeyStatus.Unreadable -> "APIキー：読めなくなりました。再入力が必要です"
                else -> null
            },
            onBack = { screen = "home" },
            onOpenAiSettings = { showAiSettings = true },
            onExport = { if (exportKinds().isEmpty()) shareExport() else showExportConfirm = true },
            onOpenImport = { showImport = true },
            monitoringEnabled = monitoringEnabled, monitoringRunning = monitoringRunning, onToggleMonitoring = { setMonitoring(it) },
            dayFeedEnabled = dayFeedEnabled,
            dayFeedPermMissing = remember(resumeTick) { !Engine.hasCalendarReadPermission(context) },
            onToggleDayFeed = { on ->
                dayFeedEnabled = on
                stateStore.dayFeedEnabled = on
                if (on && !Engine.hasCalendarReadPermission(context)) askCalendarRead()
            },
            onRequestCalendar = askCalendarRead
        )
        return
    }

    if (screen == "bookmarks") {
        BookmarksScreen(
            macros = macros,
            bookmarks = bookmarks,
            onUse = useTemplate,
            onToggleBookmark = toggleBookmark,
            onBack = { screen = bookmarksReturn }, refreshKey = resumeTick, monitoringRunning = monitoringRunning,
            expandedNames = feedExpanded, onToggleExpanded = toggleExpanded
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
            showExamples = showExamples,
            onBrowseExamples = { showExamples = true },
            onOpenHelp = { helpReturn = "feed"; screen = "help" },
            onUse = useTemplate,
            onOpenMySet = { screen = "home" },
            bookmarks = bookmarks,
            onToggleBookmark = toggleBookmark,
            onOpenBookmarks = { bookmarksReturn = "feed"; screen = "bookmarks" },
            dayFeedEnabled = dayFeedEnabled,
            refreshKey = resumeTick, monitoringRunning = monitoringRunning,
            listState = feedListState, expandedNames = feedExpanded, onToggleExpanded = toggleExpanded
        )
        return
    }

    // ここから先はマイセット画面（旧ホーム）。戻るとフィード（ホーム）へ
    BackHandler { screen = "feed" }

    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
            Box(Modifier.clip(RoundedCornerShape(999.dp)).background(solidBrush(Palette.Pink)).pressable { startWizard(null) }.padding(horizontal = 20.dp, vertical = 14.dp)) {
                Text("＋ つくる", color = Palette.OnSolid, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    ) { pad ->
        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 96.dp), modifier = Modifier.fillMaxSize().padding(pad).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Spacer(Modifier.height(12.dp))
                Text("← フィード", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.clickable(role = Role.Button) { screen = "feed" }.tapTarget())
                // 大きい文字では右側のボタンが入りきらないため、折り返せる並びにする（入らなければ次の行へ回る）
                // 見出しに weight を付けると、入りきらないときに見出しの方が縦に潰れる。重み付きの空白を挟み、ボタンの方を次の行へ回す
                FlowRow(Modifier.fillMaxWidth()) {
                    Text("つくったもの", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Palette.Ink, modifier = Modifier.align(Alignment.CenterVertically))
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically) {
                        // 設定関連はカスタマイズ画面へ集約（v2.12.0）
                        TapTarget(onClick = { screen = "customize" }) {
                            Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.SkyBg)).padding(horizontal = 14.dp, vertical = 9.dp)) {
                                Text("設定", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("使い方", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.clickable(role = Role.Button) { helpReturn = "home"; screen = "help" }.tapTarget().padding(horizontal = 8.dp))
                    }
                }
                // ブックマークはマイセットからも行けるように（v2.12.0）。印はカードと同じしおり
                Row(Modifier.clickable(role = Role.Button) { bookmarksReturn = "home"; screen = "bookmarks" }.heightIn(min = 48.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    BookmarkMark(bookmarks.isNotEmpty())
                    Spacer(Modifier.width(6.dp))
                    Text("ブックマーク" + if (bookmarks.isNotEmpty()) "（${bookmarks.size}）" else "", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
            if (macros.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().glass(20, Palette.PinkBg).padding(20.dp)) {
                        Column {
                            Text("まだありません", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Pink)
                            Text("例の一覧から1つ足すか、「＋ つくる」で作れます。", color = Palette.Ink, fontSize = 15.sp, lineHeight = 24.sp)
                        }
                    }
                }
            }
            items(macros.chunked(HomeList.COLUMNS), key = { row -> row.first().id }) { pair ->
                // v2.13.4：行の高さを IntrinsicSize.Max で決めるのをやめた。固有サイズ測定は入れ子の Column の高さを過小に見積もり、
                // タイル末尾の子（追加直後の「今すぐ試す」、大きい文字ではボタンの文字）が高さ0に潰れる実バグの原因だった。
                // 行の高さは一番高いタイルの実測に任せ、タイルは自然な高さで並べる
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { m ->
                        Box(Modifier.weight(1f)) {
                            MacroTile(
                                macro = m, highlighted = m.id == highlightId,
                                justAdded = m.id == tryNowId,
                                testing = m.id in testsRunning,
                                onTryNow = { tryNowId = -1L; testWithConfirmation(m) },
                                onToggle = {
                                    val configuration = configurationError(m.trigger, m.triggerParam, m.actions)
                                    if (!m.enabled && configuration != null) {
                                        scope.launch { snackbarHost.showSnackbar(configuration) }
                                    } else if (!m.enabled && m.actions.any { it.type.needsActivationConfirmation }) {
                                        confirmEnable = m
                                    } else {
                                        setMacroEnabled(m.id, !m.enabled)
                                        if (!m.enabled) showPermGuideIfNeeded(m.copy(enabled = true))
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
// 端末AIの診断3点セット（状態確認／モデルを準備／生成を試す）。モデルのDLはここからだけ始める
@Composable
private fun OnDeviceAiCard(store: StateStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var statusName by remember { mutableStateOf(store.onDeviceAiStatus) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var errorDetail by remember { mutableStateOf(store.onDeviceAiError) }
    // モデルの準備はアプリの寿命で動く（画面を離れても続く）。ここでは進み具合を映すだけ
    val prep by ModelPreparation.state.collectAsState()
    val preparing = prep is ModelPrepState.Running
    var sawPrepRunning by remember { mutableStateOf(preparing) }
    LaunchedEffect(prep) {
        when (val p = prep) {
            is ModelPrepState.Running -> sawPrepRunning = true
            is ModelPrepState.Finished -> if (sawPrepRunning) {
                sawPrepRunning = false
                statusName = store.onDeviceAiStatus
                errorDetail = store.onDeviceAiError
                message = if (p.ok) "モデルの準備ができました" else "ダウンロードできませんでした。Wi-Fiにつないで、もう一度試してください"
            }
            ModelPrepState.Idle -> {}
        }
    }
    val metered = remember(prep) {
        runCatching { context.getSystemService(android.net.ConnectivityManager::class.java)?.isActiveNetworkMetered == true }.getOrDefault(false)
    }
    fun newAi() = onDeviceAi(store, stamp = aicoreStamp(context))
    val statusLabel = when (statusName) {
        "AVAILABLE" -> "使えます"
        "NEEDS_DOWNLOAD" -> "モデルの準備が必要です"
        "UNAVAILABLE" -> "この端末では使えません"
        "CHECK_FAILED" -> "確認できませんでした（実行のときに生成を試します）"
        else -> "未確認"
    }
    Box(Modifier.fillMaxWidth().glass(20, Palette.GlassCard).padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("端末AI（Gemini Nano）", fontWeight = FontWeight.Bold, color = Palette.Ink, fontSize = 16.sp)
            Text("状態：$statusLabel", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
            Text("対応端末では、質問が端末の外に出ません。モデルのダウンロードは、この画面からだけ始めます。", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
            if (statusName == "NEEDS_DOWNLOAD" || preparing) {
                Text("モデルは大きなファイルです（端末により数GBになることがあります）。Wi-Fiにつないで、空き容量に余裕がある時に準備してください。", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                if (metered) Text("いまは従量制の回線（モバイルデータ等）です。Wi-Fiでの準備をおすすめします。", color = Palette.Orange, fontSize = 13.sp, lineHeight = 21.sp)
            }
            (prep as? ModelPrepState.Running)?.let { r ->
                val size = r.totalBytes?.let { "（全体 約${"%.1f".format(it / 1_000_000_000.0)}GB）" }.orEmpty()
                Text("モデルをダウンロード中… ${r.percent?.let { "$it%" } ?: "開始しています"}$size", color = Palette.Sky, fontSize = 13.sp, lineHeight = 21.sp)
                LinearProgressIndicator(progress = { (r.percent ?: 0) / 100f }, modifier = Modifier.fillMaxWidth(), color = Palette.Sky)
                Text("この画面を離れても準備は続きます。", color = Palette.InkSoft, fontSize = 12.sp, lineHeight = 19.sp)
            }
            if (message != null) Text(message!!, color = Palette.Ink, fontSize = 13.sp, lineHeight = 21.sp)
            if (errorDetail.isNotBlank()) Text("直近の失敗：$errorDetail", color = Palette.Orange, fontSize = 12.sp, lineHeight = 19.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TapTarget(onClick = {
                    if (busy || preparing) return@TapTarget
                    busy = true; message = null
                    scope.launch {
                        val st = withContext(Dispatchers.IO) { newAi().use { it.status(force = true) } }
                        statusName = store.onDeviceAiStatus.ifBlank { st.name }
                        if (st == OnDeviceStatus.CHECK_FAILED) statusName = "CHECK_FAILED"
                        errorDetail = store.onDeviceAiError
                        busy = false
                    }
                }, pressStyle = true) {
                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.SkyBg)).padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text("状態を確認", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
                TapTarget(onClick = {
                    if (busy || preparing) return@TapTarget
                    message = null
                    ModelPreparation.start { newAi() }
                }, pressStyle = true) {
                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.SkyBg)).padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text("モデルを準備", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
                TapTarget(onClick = {
                    if (busy || preparing) return@TapTarget
                    busy = true; message = null
                    scope.launch {
                        val answer = withContext(Dispatchers.IO) { newAi().use { it.verifyGeneration() } }
                        statusName = store.onDeviceAiStatus
                        errorDetail = store.onDeviceAiError
                        message = if (answer != null) "生成できました：$answer" else "生成できませんでした"
                        busy = false
                    }
                }, pressStyle = true) {
                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.SkyBg)).padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text("生成を試す", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun CustomizeScreen(
    aiKeySet: Boolean, onBack: () -> Unit, onOpenAiSettings: () -> Unit, onExport: () -> Unit, onOpenImport: () -> Unit,
    dayFeedEnabled: Boolean = false, dayFeedPermMissing: Boolean = false, onToggleDayFeed: (Boolean) -> Unit = {},
    onRequestCalendar: () -> Unit = {},
    monitoringEnabled: Boolean = false, monitoringRunning: Boolean = false, onToggleMonitoring: (Boolean) -> Unit = {},
    stateStore: StateStore? = null,
    aiKeyLabel: String? = null
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(12.dp))
        Text("← つくったもの", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.clickable { onBack() }.tapTarget())
        Text("設定", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
        Spacer(Modifier.height(8.dp))
        Text("ふだん触るのは、いちばん上だけです。", color = Palette.InkSoft, fontSize = 14.sp, lineHeight = 22.sp)
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.fillMaxWidth().glass(20, Palette.GlassCard).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("画面を閉じても見守る", fontWeight = FontWeight.Bold, color = Palette.Ink,
                            fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Switch(checked = monitoringEnabled, onCheckedChange = onToggleMonitoring,
                            modifier = Modifier.semantics { contentDescription = "画面を閉じても見守る" })
                    }
                    Text(
                        when {
                            monitoringRunning -> "いま見守っています。通知から止められます。"
                            monitoringEnabled -> "準備できています。対象の自動化をオンにすると、見守りを始めます。"
                            else -> "充電、Wi-Fi、電池、アプリの開閉、場所などを、画面を閉じていても受け取ります。見ているあいだは通知が出ます。"
                        },
                        color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp
                    )
                }
            }
            Box(Modifier.fillMaxWidth().glass(20, Palette.GlassCard).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("今日のおすすめ", fontWeight = FontWeight.Bold, color = Palette.Ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Switch(checked = dayFeedEnabled, onCheckedChange = { onToggleDayFeed(it) })
                    }
                    Text("オンにすると、その日の予定に合いそうな例が、一覧の上に来ます。使うのは予定の時刻・件数・誰かと一緒か、だけです。", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                    if (dayFeedEnabled && dayFeedPermMissing) {
                        Text("カレンダーを許可するまで、曜日と時間帯で選びます。", color = Palette.Orange, fontSize = 13.sp, lineHeight = 21.sp)
                        TapTarget(onClick = onRequestCalendar, pressStyle = true) {
                            Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.SkyBg)).padding(horizontal = 16.dp, vertical = 9.dp)) {
                                Text("カレンダーを許可する", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().glass(20, Palette.GlassCard).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("データの管理", fontWeight = FontWeight.Bold, color = Palette.Ink, fontSize = 16.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TapTarget(onClick = { onExport() }, pressStyle = true) {
Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.SkyBg)).padding(horizontal = 16.dp, vertical = 9.dp)) {
                            Text("書き出し", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
}
                        TapTarget(onClick = { onOpenImport() }, pressStyle = true) {
Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.SkyBg)).padding(horizontal = 16.dp, vertical = 9.dp)) {
                            Text("読み込み", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
}
                    }
                }
            }
            Box(Modifier.fillMaxWidth().glass(20, Palette.GlassCard).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("AIに聞く", fontWeight = FontWeight.Bold, color = Palette.Ink, fontSize = 16.sp)
                    Text("ふだんは使わなくて大丈夫です。", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                    Text(aiKeyLabel ?: if (aiKeySet) "APIキー：設定済み" else "APIキー：未設定", color = if (aiKeyLabel?.contains("再入力") == true) Palette.Orange else Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                    TapTarget(onClick = { onOpenAiSettings() }, pressStyle = true) {
Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.SkyBg)).padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text("設定する", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
}
                }
            }
            if (stateStore != null) OnDeviceAiCard(stateStore)
        }
    }
}

// 初回だけフィード先頭に出る「試し置き」カード（旧オンボーディングの吸収先、C-2）
@Composable
fun TrialCard(onPick: (String) -> Unit, onBrowse: () -> Unit) {
    Box(Modifier.fillMaxWidth().glass(20, Palette.PinkBg).padding(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("はじめて？ 困りごとを1つ選んでね", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Palette.Pink)
            Text("ぴったりの自動化を1つ置きます。気に入らなければ、あとから消せます。", color = Palette.Ink, fontSize = 14.sp, lineHeight = 22.sp)
            listOf("night" to "🌙 夜に音が鳴って困る", "battery" to "🔋 電池の減りが気になる").forEach { (key, label) ->
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(tintBrush(Palette.GlassCard)).pressable { onPick(key) }.padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Text(label, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Palette.Ink)
                }
            }
            Text("ほかの例を見る", color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.clickable(role = Role.Button) { onBrowse() }.tapTarget().padding(horizontal = 4.dp))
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
    // 復帰（refreshKey）や追加のたびに空へ戻すと、おすすめが一瞬消えて一覧が跳ねる。前の値を残したまま、新しい結果で置き換える
    var state by remember { mutableStateOf<DayFeedUi?>(null) }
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
    if (!enabled) return null
    // 結果が届くまでの間も、追加済みになったものはおすすめから外して見せる（「これを使う」を二度出さない）
    val current = state ?: return null
    val shown = current.recommended.filter { it.macroName !in addedNames }
    return when {
        shown.isEmpty() -> null
        shown.size == current.recommended.size -> current
        else -> current.copy(recommended = shown)
    }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedScreen(macros: List<Macro>, onUse: (Template) -> Unit, onOpenMySet: () -> Unit, showTrial: Boolean = false, onTrialPick: (String) -> Unit = {}, showExamples: Boolean = true, onBrowseExamples: () -> Unit = {}, onOpenHelp: () -> Unit = {}, bookmarks: Set<String> = emptySet(), onToggleBookmark: (Template) -> Unit = {}, onOpenBookmarks: () -> Unit = {}, dayFeedEnabled: Boolean = false, refreshKey: Int = 0, monitoringRunning: Boolean = false,
               listState: LazyListState = rememberLazyListState(), expandedNames: Set<String>? = null, onToggleExpanded: (String) -> Unit = {}) {
    val catalog = !showTrial || showExamples
    val permNeeds = rememberPermNeeds(refreshKey, monitoringRunning)
    val dayFeed = rememberDayFeed(dayFeedEnabled, macros, refreshKey)
    val recNames = dayFeed?.recommended?.map { it.macroName }?.toSet() ?: emptySet()
    // 項目のキーは「見ていたカード」に位置を固定する。先頭を見ているときに上へおすすめが差し込まれると、
    // 固定のせいで新しいストリップが画面の上に隠れてしまうため、そのときだけ先頭に合わせ直す（途中を見ているときは動かさない）
    val topKeys = dayFeed?.recommended?.map { it.macroName }
    val lastTopKeys = remember { arrayOf(topKeys) }
    if (lastTopKeys[0] != topKeys) {
        if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) listState.requestScrollToItem(0)
        lastTopKeys[0] = topKeys
    }
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            // 大きい文字（2.0倍）で見出しとピルが1行に入らないときは、ピルを次の行へ回す（見出しを縦に潰さない）
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("きっかけ", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Palette.Ink, modifier = Modifier.align(Alignment.CenterVertically))
                Spacer(Modifier.weight(1f))
                if (catalog) {
                    // ブックマークは、例を見ているときだけ出す。最初の一歩では選択肢を増やさない
                    TapTarget(onClick = { onOpenBookmarks() }, modifier = Modifier.align(Alignment.CenterVertically)) {
Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.SkyBg)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BookmarkMark(bookmarks.isNotEmpty())
                        Spacer(Modifier.width(6.dp))
                        Text("ブックマーク" + if (bookmarks.isNotEmpty()) "（${bookmarks.size}）" else "", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                    }
                }
}
                }
                TapTarget(onClick = onOpenHelp, modifier = Modifier.align(Alignment.CenterVertically)) {
                    Text("使い方", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 8.dp))
                }
            }
            // 一覧は下のマイセットボタンの手前で終わらせる。ボタンを一覧の上に浮かせると、
            // スクロール位置によってカードの「これを使う」に重なるため（3ボタンナビでも隠れない）
            if (!catalog) {
                Column(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    TrialCard(onPick = onTrialPick, onBrowse = onBrowseExamples)
                    Text("選んだあとは、音や画面で動きを確かめられます。待ち時間は、試しのときは飛ばします。", color = Palette.InkSoft, fontSize = 14.sp, lineHeight = 22.sp)
                }
            } else LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (showTrial) {
                    item(key = "trialHint") {
                        Text("気に入ったら「これを使う」で、自分の自動化になります。", color = Palette.InkSoft, fontSize = 14.sp, lineHeight = 22.sp)
                    }
                }
                // 「今日のおすすめ」：ストリップ＋おすすめカードを先頭へ（おすすめは通常の一覧からは抜いて二重に出さない、v2.14.0）
                if (dayFeed != null) {
                    item(key = "todayStrip") { TodayStrip(dayFeed.stripText) }
                    // 項目にキーを付ける：先頭におすすめが出入りしても、見ていたカードの位置を保つ
                    itemsIndexed(dayFeed.recommended, key = { _, t -> "rec:" + t.macroName }) { _, t -> FeedCard(t, Templates.indexOf(t), added = false, expanded = expandedNames?.contains(t.macroName), onToggleExpanded = { onToggleExpanded(t.macroName) }, onUse = { onUse(t) }, bookmarked = t.macroName in bookmarks, onToggleBookmark = { onToggleBookmark(t) }, missingKeys = permNeeds[t.macroName] ?: emptySet(), recommended = true, modifier = Modifier.animateItem()) }
                }
                itemsIndexed(Templates.filter { it.macroName !in recNames }, key = { _, t -> t.macroName }) { _, t -> FeedCard(t, Templates.indexOf(t), added = macros.any { it.name == t.macroName }, expanded = expandedNames?.contains(t.macroName), onToggleExpanded = { onToggleExpanded(t.macroName) }, onUse = { onUse(t) }, bookmarked = t.macroName in bookmarks, onToggleBookmark = { onToggleBookmark(t) }, missingKeys = permNeeds[t.macroName] ?: emptySet(), modifier = Modifier.animateItem()) }
            }
            // つくったものへのボタン。最初の困りごと選択中は出さない（選択肢を1つに保つ）
            if (catalog) Box(
                Modifier.align(Alignment.CenterHorizontally).navigationBarsPadding().padding(top = 6.dp, bottom = 16.dp).shadow(10.dp, RoundedCornerShape(999.dp)).clip(RoundedCornerShape(999.dp)).background(solidBrush(Palette.Pink)).pressable { onOpenMySet() }.padding(horizontal = 26.dp, vertical = 14.dp)
            ) {
                Text("つくったもの（${macros.size}件）", color = Palette.OnSolid, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}

// ブックマークしたテンプレを見返す画面（v2.8.0）。カードはフィードと共通
@Composable
fun BookmarksScreen(macros: List<Macro>, bookmarks: Set<String>, onUse: (Template) -> Unit, onToggleBookmark: (Template) -> Unit, onBack: () -> Unit, refreshKey: Int = 0, monitoringRunning: Boolean = false,
                    expandedNames: Set<String>? = null, onToggleExpanded: (String) -> Unit = {}) {
    BackHandler { onBack() }
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text("← もどる", color = Palette.Sky, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.clickable(role = Role.Button) { onBack() }.tapTarget())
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
                val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyColumn(contentPadding = PaddingValues(bottom = 40.dp + navBottom, top = 14.dp), modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    itemsIndexed(saved, key = { _, iv -> iv.value.macroName }) { _, iv -> FeedCard(iv.value, iv.index, added = macros.any { it.name == iv.value.macroName }, expanded = expandedNames?.contains(iv.value.macroName), onToggleExpanded = { onToggleExpanded(iv.value.macroName) }, onUse = { onUse(iv.value) }, bookmarked = true, onToggleBookmark = { onToggleBookmark(iv.value) }, missingKeys = permNeeds[iv.value.macroName] ?: emptySet()) }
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
    "location", "wifi" -> "位置情報"
    "location_service" -> "位置情報オン"
    "location_always" -> "位置情報の常時許可"
    "bt" -> "Bluetooth"
    "monitor" -> "見守る設定"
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
fun FeedCard(t: Template, index: Int, added: Boolean, onUse: () -> Unit, modifier: Modifier = Modifier, bookmarked: Boolean = false, onToggleBookmark: () -> Unit = {}, missingKeys: Set<String> = emptySet(), recommended: Boolean = false, expanded: Boolean? = null, onToggleExpanded: () -> Unit = {}) {
    // 仕組み（フローのチップ列・遅延の注意書き）は畳んでおき、タップで開く（v2.8.0・本人の「文字が多い」指摘）
    // 開閉は呼び出し側（フィード）で持てる。持たない呼び出し（単体の撮影など）ではカードの中で持つ
    var localExpanded by remember { mutableStateOf(false) }
    val isExpanded = expanded ?: localExpanded
    val toggle = { if (expanded != null) onToggleExpanded() else localExpanded = !localExpanded }
    Box(modifier.fillMaxWidth().glass(20, Palette.GlassCard)) {
        Column {
            // 上端の帯は全カード共通でピンク→オレンジ（きっかけ→やること、という中身の流れを色で表す。v2.12.0で色巡回を廃止）
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp).height(5.dp).clip(RoundedCornerShape(999.dp)).background(Brush.horizontalGradient(listOf(Palette.Pink, Palette.Orange))))
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // v2.15.0：カードの主役を「機能名」から「使うとどうなるか（結果）」へ。頭に場面チップ（どこで効くか）、名前は小さい字で添える
            Row(verticalAlignment = Alignment.CenterVertically) {
                val (sceneIcon, sceneLabel) = Logic.sceneOf(t)
                Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.Line)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                    Text("$sceneIcon $sceneLabel", color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                }
                if (t.badge.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    // 推しの印。主ボタン（これを使う）と同じベタ塗りにすると、押せないボタンに見える
                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(Palette.PinkBg)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Text(t.badge, color = Palette.Pink, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                    }
                }
                Spacer(Modifier.weight(1f))
                // あとで見返すためのブックマーク（v2.8.0）。v2.13.3で絵文字から描画マークへ（状態が読める形に）
                TapTarget(onClick = { onToggleBookmark() }, pressStyle = true, modifier = Modifier.semantics { contentDescription = "ブックマーク"; stateDescription = if (bookmarked) "保存済み" else "未保存"; selected = bookmarked }) {
Box(Modifier.clip(RoundedCornerShape(999.dp)).background(tintBrush(if (bookmarked) Palette.PinkBg else Palette.Line)).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    BookmarkMark(bookmarked)
                }
}
            }
            // 結果の一文が主役。文節で折る（単語の途中で割らない。API 33+ の日本語折り返しに任せる）
            Text(t.benefit.ifBlank { t.title }, color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 24.sp, style = TextStyle(lineBreak = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Normal, LineBreak.WordBreak.Phrase)))
            if (t.benefit.isNotBlank()) Text(t.title, color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            // 「仕組みを見る」はリンク文字ではなく、行ごと押せる開閉の行として出す（v2.13.3）
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { toggle() }.heightIn(min = 48.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (isExpanded) "仕組みを閉じる" else "仕組みを見る", color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Spacer(Modifier.width(5.dp))
                Text(if (isExpanded) "▴" else "▾", color = Palette.InkSoft, fontSize = 12.sp)
            }
            if (isExpanded) {
                // 紹介文は「仕組み」の側へ移した（v2.15.0）。畳んだ状態の主役は結果の一文だけにする
                if (t.note.isNotBlank()) Text(t.note, color = Palette.InkSoft, fontSize = 14.sp, lineHeight = 22.sp, style = TextStyle(lineBreak = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Normal, LineBreak.WordBreak.Phrase)))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FeedChip("${t.trigger.icon} ${t.trigger.label}" + if (t.param.isNotBlank() && !t.param.contains(".") && t.trigger != TriggerType.LOCATION && t.trigger != TriggerType.SUN_EVENT) " ${t.param}" else "", Palette.PinkBg, Palette.Pink)
                    t.actions.forEach { a ->
                        Text("→", color = Palette.InkSoft, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp))
                        FeedChip("${a.type.icon} ${a.type.label}", Palette.OrangeBg, Palette.Orange)
                    }
                    if (t.constraintType != ConstraintType.NONE) {
                        Text("＋", color = Palette.InkSoft, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp))
                        FeedChip(t.constraintType.label, Palette.PurpleBg, Palette.Purple)
                    }
                }
                if (t.trigger.needsDeviceMonitor) Text("画面を閉じても動かすには、見守る設定が要ります", color = Palette.InkSoft, fontSize = 13.sp)
            }
            // 許可の表示はボタンと並ぶので、ピル型にすると「押せるもの」に見える。平らなラベル（点＋文字）にして、状態表示だと分かる形にする（v2.13.3）。何の許可かも書く
            // v2.13.4：ボタン行と横並びだと、バッジ＋大きい文字設定でラベルの場所が潰れて名前が「…」だけになった（実機確認）。ボタン行の上に独立した行として置く
            if (!added) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(7.dp).clip(RoundedCornerShape(999.dp)).background(if (missingKeys.isNotEmpty()) Palette.Sky else Palette.Pink))
                    Text(
                        if (missingKeys.isEmpty()) "すぐ試せる" else "許可が要る：" + missingKeys.take(2).joinToString("・") { permKeyLabel(it) } + if (missingKeys.size > 2) " ほか" else "",
                        // 大きい文字でも何の設定かが読めるよう、2行まで折り返す
                        color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    TapTarget(onClick = { onUse() }, pressStyle = true) {
Box(Modifier.clip(RoundedCornerShape(999.dp)).background(solidBrush(Palette.Pink)).padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text("これを使う", color = Palette.OnSolid, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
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
    // 余白はスクロールの内側に付ける。外側に付けると、スクロールした中身が上の余白の帯で切れ、
    // 帯にかかった「← もどる」が半分見えるのに押せなくなる。「もどる」はスクロールさせず上に固定する
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("← もどる", color = Palette.Sky, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(role = Role.Button) { onBack() }.tapTarget().padding(horizontal = 8.dp))
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("使い方", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
            Text("つくったものの「＋ つくる」から、自分でも作れます。", fontSize = 15.sp, color = Palette.InkSoft, lineHeight = 24.sp)
            Column {
                HelpStep("1", Palette.Pink, Palette.PinkBg, "きっかけを選ぶ", "「22時になったら」「電池が減ったら」みたいな、始まりの合図。", helpTriggerExamples(), showLine = true)
                HelpStep("2", Palette.Orange, Palette.OrangeBg, "やることを選ぶ", "静かにする、通知する…。組み合わせもOK。", helpActionExamples(), showLine = true)
                HelpStep("3", Palette.Purple, Palette.PurpleBg, "保存するだけ", "あとはスマホがやってくれる。作ったら「試す」で試せます。", emptyList(), showLine = false)
            }
            Box(Modifier.fillMaxWidth().glass(20, Palette.GlassCard).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("困ったときは", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Ink)
                    HelpTip("動かない時は、つくったものの「動かすための許可」を見てね。足りない許可があると動きません。")
                    HelpTip("充電・ヘッドホン・Wi-Fi・電池・アプリの開閉・場所には、画面を閉じても見守る設定が要ります。")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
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
            Text("動かすための許可", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Palette.Sky)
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
    // 名前つき Wi-Fi は SSID を読む。正確な位置情報・端末の位置情報スイッチ・裏で読むための「常に許可」の3つが要る。
    // 1つでも欠けると SSID が伏せられ、その自動化は一度も動かない
    val namedWifi = macros.any(Logic::needsWifiName)
    if ((macros.any { it.trigger == TriggerType.LOCATION } || namedWifi) && !s.locationAlways) keys += "location_always"
    if (namedWifi && !s.location && "location" !in keys) keys += "wifi"
    if (namedWifi && !s.locationOn) keys += "location_service"
    if (macros.any { it.trigger == TriggerType.NOTIFICATION_POSTED } && !s.notiflisten) keys += "notiflisten"
    if (macros.any { it.trigger.needsDeviceMonitor } && !s.monitoring) keys += "monitor"
    return keys
}

// 足りない許可だけを行で出す（行き先で何をするかの一言つき、B-3）
@Composable
fun MissingPermRows(macros: List<Macro>, tick: Int, compact: Boolean = false, onStartMonitoring: () -> Unit = {}) {
    val context = LocalContext.current
    val running by DeviceMonitorService.running.collectAsState()
    // 許可の窓から戻ったときも表示を読み直す（設定画面からの復帰は tick が増える）
    var localTick by remember { mutableIntStateOf(0) }
    val keys = remember(tick, localTick, macros, running) { missingPermKeys(context, macros.filter { it.enabled }) }
    val refresh: (Boolean) -> Unit = { localTick++ }
    // 実行時の許可は窓で求め、恒久拒否のときだけ設定画面へ（PermNav）。設定画面しか無いものは安全に開く
    val askNotif = rememberPermissionRequester("notif", refresh)
    val askLocation = rememberPermissionRequester("location", refresh)
    val askCalendar = rememberPermissionRequester("calendar", refresh)
    val askBt = rememberPermissionRequester("bt", refresh)
    fun open(key: String) { PermNav.openSettingsFor(context, key) }
    if ("monitor" in keys) PermRow("画面を閉じても見守る", "充電・つながり・電池・アプリの開閉・場所を、画面を閉じていても見る", "オンにすると通知が出ます", compact = compact, onClick = onStartMonitoring)
    if ("notif" in keys) PermRow("通知", "実行結果や画面を開く案内に必要", "出てきた窓か開いた画面で「通知」を許可してね", compact = compact) { askNotif() }
    if ("dnd" in keys) PermRow("マナーモードの許可", "着信音の変更に必要", "開いた一覧で『きっかけ』を選んでオンにしてね", compact = compact) { open("dnd") }
    if ("write" in keys) PermRow("システム設定の変更", "明るさ、回転、消灯時間の変更に必要", "開いた画面でスイッチをオンにしてね", compact = compact) { open("write") }
    if ("exact" in keys) PermRow("正確なアラームの許可", "許可がないと、時刻が数分ずれることがあります", "開いた画面で許可してね", compact = compact) { open("exact") }
    if ("usage" in keys) PermRow("使用状況へのアクセス", "アプリの開閉を検出するために必要", "開いた一覧で『きっかけ』を選んで許可してね", compact = compact) { open("usage") }
    if ("location" in keys) PermRow("位置情報", "場所・天気・日の出や日の入りに必要", "「正確な位置情報」を許可してね", compact = compact) { askLocation() }
    if ("location_always" in keys) PermRow("位置情報を常に許可", "アプリを閉じたあとも「家に着いたら」（場所・Wi-Fi名）を見るために必要", "開いた画面で「権限」→「位置情報」→「常に許可」を選んでね", compact = compact) { open("location_always") }
    if ("wifi" in keys) PermRow("位置情報", "家のWi-Fi名を見分けるために必要。ないとWi-Fi名の自動化は動きません", "「正確な位置情報」を有効にしてください", compact = compact) { open("wifi") }
    if ("location_service" in keys) PermRow("端末の位置情報をオン", "オフのあいだはWi-Fi名が読めず、Wi-Fi名の自動化は動きません", "開いた画面で「位置情報を使用」をオンにしてね", compact = compact) { open("location_service") }
    if ("bt" in keys) PermRow("Bluetooth", "「Bluetooth」きっかけに必要", "「近くのデバイス」を許可してね", compact = compact) { askBt() }
    if ("notiflisten" in keys) PermRow("通知へのアクセス", "「通知が来たら」に必要", "開いた一覧で『きっかけ』をオンにしてね", compact = compact) { open("notiflisten") }
    if ("calendar" in keys) PermRow("カレンダー", "「予定を追加」に必要", "「カレンダー」を許可してね", compact = compact) { askCalendar() }
}

fun permGuideTitle(count: Int): String = when (count) {
    0 -> "準備できたよ"
    1 -> "あと1つだけ"
    else -> "あと${count}つ"
}

// 保存・追加の直後に出す許可案内（B-2）。そろったら完了を伝える
@Composable
fun PermGuideDialog(macro: Macro, tick: Int, onClose: () -> Unit, onStartMonitoring: () -> Unit = {}) {
    val context = LocalContext.current
    val running by DeviceMonitorService.running.collectAsState()
    val keys = remember(tick, macro, running) { missingPermKeys(context, listOf(macro)) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(permGuideTitle(keys.size), color = Palette.Ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (keys.isEmpty()) {
                    Text("全部そろったよ。これで「${macro.name}」が動きます。", color = Palette.Ink, fontSize = 15.sp, lineHeight = 24.sp)
                } else {
                    Text("「${macro.name}」を動かすために、次だけ許可してね。", color = Palette.Ink, fontSize = 15.sp, lineHeight = 24.sp)
                    Text("閉じたあとの「今すぐ試す」で、待ち時間は飛ばして動きを確認できます。", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                    MissingPermRows(listOf(macro.copy(enabled = true)), tick, onStartMonitoring = onStartMonitoring)
                    Text("許可は、あとから「動かすための許可」でもできます。", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("閉じる", color = Palette.Pink) } }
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
            Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = Palette.Sky), shape = RoundedCornerShape(999.dp)) { Text("許可する", fontSize = 13.sp, color = Palette.OnSolid) }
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
            Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = Palette.Sky), shape = RoundedCornerShape(999.dp)) { Text("許可する", fontSize = 13.sp, color = Palette.OnSolid) }
        }
    }
}

@Composable
fun TileAction(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, description: String? = null, onClick: () -> Unit) {
    // v2.13.2：押せるものは「面」で示す。中立色のピルにして、状態表示の文字（オン／オフ）と見分けがつくようにする。ピンクはスイッチと主ボタンだけに絞る
    // v2.13.4：自動縮小（onTextLayout＋remember のサイズ状態）を廃止。v2.13.2 の実機で「一部のタイルだけボタンの文字が出ない」不具合があり、
    // ゴールデン撮影でも同じ症状が出ていた（撮影側の癖ではなく実バグだった）。ラベルは2文字で、固定 13sp ならどの幅でも収まる。測って縮める仕組み自体を捨てる
    // 自前ピル（Box＋pressable＋Text）でもゴールデン撮影でグリフだけ抜け続けたため、最終的に Material3 の Button に載せ替えた
    // （同じ画面の「許可する」ボタンは撮影でも実機でも安定して描画される実績がある）。見た目は中立色のピルのまま
    Button(
        onClick = onClick,
        // 「試す」「編集」だけでは、どの自動化のボタンか読み上げで分からないため、説明を付ける
        modifier = modifier.then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        enabled = enabled,
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Palette.Ink.copy(alpha = 0.07f), contentColor = Palette.Ink,
            disabledContainerColor = Palette.Ink.copy(alpha = 0.04f), disabledContentColor = Palette.InkSoft),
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
    // 幅を狭く制限しない。横並びにすると残り幅へ押し込まれ、最後の1文字だけ次の行に落ちる
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(tintBrush(bg)).padding(horizontal = 9.dp, vertical = 4.dp)) {
        Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MacroTile(macro: Macro, highlighted: Boolean, onToggle: () -> Unit, onTest: () -> Unit, onEdit: () -> Unit, justAdded: Boolean = false, onTryNow: () -> Unit = {}, testing: Boolean = false) {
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
                // 2列の狭い幅で横に並べると、動作の文が1文字だけ次の行へ落ちる。縦に積んで、タイル幅いっぱいで読ませる
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TileChip(trigPart, Palette.PinkBg, Palette.Pink)
                    if (actPart != null) {
                        val main = actPart.substringBefore("、")
                        val more = actPart.substringAfter("、", "")
                        TileChip(main, Palette.OrangeBg, Palette.Orange)
                        if (more.isNotEmpty()) Text(more, color = Palette.InkSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 状態の文字は小さく静かに（表示であってボタンではない、v2.13.2）。色も中立にして、ピンクはスイッチに譲る
                    Text(if (macro.enabled) "オン" else "オフ", color = Palette.InkSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Switch(checked = macro.enabled, onCheckedChange = { onToggle() }, modifier = Modifier.semantics { contentDescription = macro.name }, colors = SwitchDefaults.colors(checkedTrackColor = Palette.Pink, checkedThumbColor = Color.White, uncheckedThumbColor = Color.White, uncheckedTrackColor = Palette.GlassCard, uncheckedBorderColor = Palette.Line))
                }
                if (!justAdded) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // 実行中は押せなくする（二度押しで二重に動かさない）。読み上げでは「実行中」と伝える
                    // 追加直後は下の「今すぐ試す」が同じ働きなので、同じボタンを二つ並べない
                    TileAction("試す", Modifier.weight(1f), enabled = !testing, description = if (testing) "「${macro.name}」を実行中" else "「${macro.name}」を試す") { onTest() }
                    TileAction("編集", Modifier.weight(1f), description = "「${macro.name}」を編集") { onEdit() }
                } else {
                    TileAction("編集", description = "「${macro.name}」を編集") { onEdit() }
                }
                if (justAdded) {
                    // 追加直後だけ、その場で体感できる主ボタンを出す（C-4）
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp)).background(if (testing) tintBrush(Palette.Line) else solidBrush(Palette.Pink)).pressable(enabled = !testing) { onTryNow() }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                        Text(if (testing) "試しています…" else "▶ 今すぐ試す", color = if (testing) Palette.InkSoft else Palette.OnSolid, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}
