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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.clip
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

    val isDark: Boolean get() = dark
    val Paper: Color get() = if (dark) Color(0xFF102722) else Color(0xFFFAF5E7)
    val Ink: Color get() = if (dark) Color(0xFFFFF7DF) else Color(0xFF123F36)
    val InkSoft: Color get() = if (dark) Color(0xFFC9D9CB) else Color(0xFF465F53)
    val Pine: Color get() = if (dark) Color(0xFFA4E3C6) else Color(0xFF123F36)
    val PineBg: Color get() = if (dark) Color(0xFF24493E) else Color(0xFFDDEBDC)
    val Amber: Color get() = if (dark) Color(0xFFFFD16A) else Color(0xFF794507)
    val AmberBg: Color get() = if (dark) Color(0xFF503913) else Color(0xFFFFE9B9)
    val Brick: Color get() = if (dark) Color(0xFFFFAD92) else Color(0xFF982D1B)
    val BrickBg: Color get() = if (dark) Color(0xFF512D28) else Color(0xFFFCE0D3)
    val Link: Color get() = if (dark) Color(0xFF9DE4DA) else Color(0xFF145C51)
    val LinkBg: Color get() = if (dark) Color(0xFF214942) else Color(0xFFD9EDE3)
    val CardWhite: Color get() = if (dark) Color(0xFF19362F) else Color(0xFFFFFDF6)
    val Line: Color get() = if (dark) Color(0xFF355349) else Color(0xFFE6E1CE)
    val InputFace: Color get() = if (dark) Color(0xFF102722) else Color(0xFFFFFFFA)
    val OnSolid: Color get() = if (dark) Color(0xFF102722) else Color(0xFFFFFFFF)
}

fun Modifier.panel(radius: Int, color: Color): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    return clip(shape).background(color).border(1.dp, Palette.Line, shape)
}

fun karakuriScheme(dark: Boolean) = (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = Palette.Pine, onPrimary = Palette.OnSolid, primaryContainer = Palette.PineBg,
    onPrimaryContainer = Palette.Ink, secondary = Palette.Link, secondaryContainer = Palette.LinkBg,
    onSecondaryContainer = Palette.Ink, tertiary = Palette.Amber, background = Palette.Paper,
    onBackground = Palette.Ink, surface = Palette.CardWhite, onSurface = Palette.Ink,
    surfaceVariant = Palette.Line, onSurfaceVariant = Palette.InkSoft, outline = Palette.InkSoft,
    surfaceContainerHigh = Palette.CardWhite, surfaceTint = Palette.Pine,
    inverseSurface = Palette.Ink, inverseOnSurface = Palette.Paper
)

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

// 「今すぐ実行」の実行をアプリ寿命のスコープで受け持つ（画面の回転や画面遷移で中断しない）。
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
internal fun Chip(
    label: String, selected: Boolean, accent: Color, onClick: () -> Unit,
    horizontal: Dp = 16.dp, fontSize: TextUnit = TextUnit.Unspecified, maxLines: Int = Int.MAX_VALUE, part: Part? = null
) {
    TapTarget(onClick, Modifier.semantics { this.selected = selected }) {
        Row(
            Modifier.clip(RoundedCornerShape(15.dp))
                .background(if (selected) accent else Palette.Line)
                .padding(horizontal = horizontal, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            val ink = if (selected) Palette.OnSolid else Palette.Ink
            if (part != null) PartIcon(part, ink, 16)
            Text(label, color = ink, fontWeight = FontWeight.Bold, fontSize = fontSize, maxLines = maxLines)
        }
    }
}

// 主ボタン：深緑の面
@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(15.dp))
            .background(if (enabled) Palette.Pine else Palette.Line)
            .pressable(enabled = enabled) { onClick() }
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (enabled) Palette.OnSolid else Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
}

@Composable
fun AppBackground() {
    Box(Modifier.fillMaxSize().background(Palette.Paper))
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
        lifecycleScope.launch(Dispatchers.IO) { MonitorWorker.enqueue(applicationContext) }
        setContent {
            val dark = isSystemInDarkTheme()
            SideEffect { Palette.applyDark(dark) }
            MaterialTheme(colorScheme = karakuriScheme(dark)) {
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
        val tap = Engine.takeAiTap(this, intent ?: return) ?: return
        android.widget.Toast.makeText(this, "回答を作っています…", android.widget.Toast.LENGTH_SHORT).show()
        lifecycleScope.launch(Dispatchers.IO) {
            val result = Engine.executeAiTap(this@MainActivity, tap)
            withContext(Dispatchers.Main) {
                android.widget.Toast.makeText(this@MainActivity, result.message, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        runTappedAi()
        // rescheduleAll が位置情報も同期する。前景サービスの起動だけは復帰時に行う。
        DeviceMonitorService.refresh(this, syncFences = false)
        lifecycleScope.launch(Dispatchers.IO) { Engine.rescheduleAll(applicationContext) }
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
                    ApiKeyStatus.Unreadable -> Text("保存したキーを読めなくなりました（端末の暗号鍵が変わった可能性があります）。もう一度入力してください。", fontSize = 13.sp, color = Palette.Amber, fontWeight = FontWeight.Bold)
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
                    TextButton(enabled = !saving, onClick = { confirmDelete = true }) { Text("キーを削除…", color = Palette.Amber) }
                }
                if (error != null) Text(error, color = Palette.Pine)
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
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("削除する", color = Palette.Amber) } },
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
    val undo = remember(context) { SettingUndo(context.applicationContext) }
    var undoEntries by remember { mutableStateOf(undo.entries()) }
    var historyId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showMemos by rememberSaveable { mutableStateOf(false) }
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
            if (key?.startsWith(SettingUndo.PREFIX) == true) undoEntries = undo.entries()
            if (key == "deviceMonitoringEnabled") monitoringEnabled = stateStore.deviceMonitoringEnabled
        }
        onDispose { stopMacros(); stopState() }
    }
    // v2.7.0：初回でも講義を挟まずフィード直行（C-2）。試し置きはフィード先頭のカードで受ける
    var screen by rememberSaveable { mutableStateOf("feed") }
    var wizardReturn by rememberSaveable { mutableStateOf("home") }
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
    var compact by rememberSaveable { mutableStateOf(false) }
    var pickerTarget by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    // フィードの位置と「仕組みを見る」の開閉は画面より上で持つ。マイセットやブックマークから戻っても元の場所に戻る
    // （どちらも保存可能な状態なので、回転やプロセスの作り直しでも残る）
    val feedListState = rememberLazyListState()
    var feedExpanded by rememberSaveable(stateSaver = listSaver<Set<String>, String>(save = { it.toList() }, restore = { it.toSet() })) { mutableStateOf(emptySet<String>()) }
    val toggleExpanded: (String) -> Unit = { name -> feedExpanded = if (name in feedExpanded) feedExpanded - name else feedExpanded + name }
    // 「今すぐ実行」の実行状態と結果はアプリ寿命の TestRuns が持つ。ここは見るだけ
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
    LaunchedEffect(highlightId, screen, permGuide) {
        if (screen == "home" && permGuide == null && highlightId != -1L) {
            kotlinx.coroutines.delay(1800)
            highlightId = -1L
        }
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { resumeTick++ }
    var askedForNotifications by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(screen, macros, monitoringEnabled, permGuide) {
        val needsNotifications = monitoringEnabled || macros.any { m -> m.enabled && m.actions.any { it.needsRunNotification } }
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
        if ((keys - "exact").isEmpty()) return
        if ("notif" in keys) askedForNotifications = true
        permGuide = m
    }

    fun restoreSettings(id: Long) {
        scope.launch {
            val message = withContext(Dispatchers.IO) { undo.restoreOwner(id) }
            snackbarHost.showSnackbar(message)
        }
    }

    fun afterMacroChange(id: Long) {
        if (macros.none { it.id == id && it.enabled } && undoEntries.any { it.owner == id }) restoreSettings(id)
        Engine.syncAlarm(context, id)
        DeviceMonitorService.refresh(context)
        (context as? MainActivity)?.refreshNfcReader()
    }

    fun setMacroEnabled(id: Long, enabled: Boolean) {
        macros = store.update { list -> list.map { if (it.id == id) it.revised(it.copy(enabled = enabled)) else it } }
        afterMacroChange(id)
    }
    fun startWizard(m: Macro?) {
        wizardReturn = screen
        wizardHolder.removeState("wizard")
        wizard.begin(m)
        showLeaveConfirm = false
        screen = "wizard"
    }
    // 1段目から抜ける時、保存していない変更があれば確かめる（黙って捨てない）
    fun leaveWizard() {
        if (wizard.isDirty) showLeaveConfirm = true else screen = wizardReturn
    }

    val pulses = remember { mutableStateMapOf<Long, Long>() }
    fun runTest(m: Macro) {
        // 声で知らせる等の完了待ちがあるため、テストはアプリ寿命のスコープで実行する（回転・画面遷移で止めない）。
        // 実行中の二度押しは TestRuns が受け付けない
        val appContext = context.applicationContext
        if (TestRuns.start(m.id) { withContext(Dispatchers.IO) { Engine.executeTest(appContext, m).message } }) {
            if (tryNowId == m.id) tryNowId = -1L
            pulses[m.id] = (pulses[m.id] ?: 0L) + 1L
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
                macros = store.update { list -> if (list.any { it.id == m.id }) list else list + m.revised(m) }
                afterMacroChange(m.id)
            }
        }
    }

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
            macros = store.update { list -> list.map { if (it.id == wizard.editingId) it.revised(draft) else it } }
            afterMacroChange(wizard.editingId)
            highlightId = draft.id
            showPermGuideIfNeeded(draft)
            scope.launch { snackbarHost.showSnackbar("直したよ") }
        } else {
            addMacro(draft, "作れたよ！「${draft.name}」")
        }
        confirmWizard = null
        showLeaveConfirm = false
        screen = "home"
    }

    if (showMemos) MemoDialog { showMemos = false }
    macros.find { it.id == historyId }?.let { m ->
        HistoryDialog(m, remember(m.id, runLog) { stateStore.runsFor(m.id) }) { historyId = null }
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
        val installed = rememberApps()
        val draft = wizard.toDraft(macros, installed.orEmpty())
        val issue = draft.configurationIssue()
        val nameWarning = wizard.duplicateNameWarning(macros, installed.orEmpty())
        val saveWizard = {
            if (issue != null) { showLeaveConfirm = false; wizard.step = issue.step }
            else if (draft.enabled && draft.actions.any { it.type.needsActivationConfirmation }) { showLeaveConfirm = false; confirmWizard = draft }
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
                    ShortcutDraftCard(ai, installed, onDraft = { wizard.applyDraft(it) })
                }
            },
            draftNote = wizard.draftNote, draft = draft, apps = installed.orEmpty(),
            nameWarning = nameWarning, onFixStep = { wizard.step = it },
            onDelete = if (wizard.editingId > 0) { { val m = macros.find { it.id == wizard.editingId }; if (m != null) { deleteMacro(m); screen = "home" } } } else null,
            onNext = { if (wizard.step < 3) wizard.step++ },
            onBack = { if (wizard.step > 1) wizard.step-- else leaveWizard() },
            onSave = saveWizard
        )
        }
        if (showLeaveConfirm) {
            WizardLeaveDialog(
                saveBlockedReason = issue?.message, nameWarning = nameWarning,
                onSave = saveWizard,
                onDiscard = { showLeaveConfirm = false; screen = wizardReturn },
                onContinue = { showLeaveConfirm = false; if (issue != null) wizard.step = issue.step }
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
        confirmTest != null -> ActionConfirmation(confirmTest, "この動作を試しますか？", "今すぐ実行", ::runTest)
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
        if (macros.any { it.fromTemplate(t) }) {
            stateStore.trialDone = true
            trialDone = true
            scope.launch { snackbarHost.showSnackbar("「${t.macroName}」はもうあるよ") }
        } else {
            // 場所が要るきっかけは、自分の場所が決まるまでオフで置く
            val needsPlace = (t.trigger == TriggerType.LOCATION || t.trigger == TriggerType.SUN_EVENT) && "@" !in t.param
            val holdOff = t.needsPersonalization
            val m = Macro(id = System.currentTimeMillis() + t.title.hashCode(), name = t.macroName, trigger = t.trigger,
                triggerParam = t.param, actions = t.actions, constraintType = t.constraintType, enabled = !holdOff, templateName = t.macroName)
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
            onMemos = { showMemos = true },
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
        // 初回だけ、例の一覧からも追加せずに見本の選択へ戻れる。
        BackHandler(enabled = !trialDone && showExamples) { showExamples = false }
        FeedScreen(
            macros = macros,
            showTrial = !trialDone,
            showExamples = showExamples,
            onBrowseExamples = { showExamples = true },
            onOpenHelp = { helpReturn = "feed"; screen = "help" },
            onUse = useTemplate,
            onOpenMySet = { screen = "home" }, onCreate = { startWizard(null) },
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
    val permissions = remember(resumeTick, monitoringRunning, monitoringEnabled, macros, permGuide) { Engine.snapshotPermState(context) }
    val battery = if (macros.any { it.enabled && it.trigger == TriggerType.BATTERY_LOW }) currentBatteryLevel() else -1
    val installed = if (macros.any { it.trigger == TriggerType.APP_LAUNCH || it.trigger == TriggerType.APP_CLOSED ||
            it.trigger == TriggerType.NOTIFICATION_POSTED }) rememberApps().orEmpty() else emptyList()

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            Row(Modifier.fillMaxWidth().background(Palette.CardWhite).navigationBarsPadding().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { screen = "feed" }, modifier = Modifier.weight(1f)) {
                    Text("← フィード", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                PrimaryButton("＋ つくる", Modifier.weight(1f)) { startWizard(null) }
            }
        }
    ) { pad ->
        LazyColumn(state = listState, contentPadding = PaddingValues(vertical = 12.dp),
            modifier = Modifier.fillMaxSize().padding(pad).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                // 大きい文字では右側のボタンが入りきらないため、折り返せる並びにする（入らなければ次の行へ回る）
                // 見出しに weight を付けると、入りきらないときに見出しの方が縦に潰れる。重み付きの空白を挟み、ボタンの方を次の行へ回す
                FlowRow(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SlopeMark()
                        Text("つくったもの", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Palette.Ink, modifier = Modifier.align(Alignment.CenterVertically))
                    }
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically) {
                        // 設定関連はカスタマイズ画面へ集約（v2.12.0）
                        TapTarget(onClick = { screen = "customize" }) {
                            Box(Modifier.clip(RoundedCornerShape(15.dp)).background(Palette.LinkBg).padding(horizontal = 14.dp, vertical = 9.dp)) {
                                Text("設定", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("使い方", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.clickable(role = Role.Button) { helpReturn = "home"; screen = "help" }.tapTarget().padding(horizontal = 8.dp))
                    }
                }
                // ブックマークはマイセットからも行けるように（v2.12.0）。印はカードと同じしおり
                Row(Modifier.clickable(role = Role.Button) { bookmarksReturn = "home"; screen = "bookmarks" }.heightIn(min = 48.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    BookmarkMark(bookmarks.isNotEmpty())
                    Spacer(Modifier.width(6.dp))
                    Text("ブックマーク" + if (bookmarks.isNotEmpty()) "（${bookmarks.size}）" else "", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                undoEntries.filter { entry -> macros.none { it.id == entry.owner } }.groupBy { it.owner }.forEach { (id, entries) ->
                    UndoControl(entries.joinToString("・") { it.label }) { restoreSettings(id) }
                }
                if (runLog.isNotEmpty() && macros.isNotEmpty()) {
                    Text("実行履歴へ", Modifier.pressable {
                        scope.launch { listState.scrollToItem(HomeList.HEADER_ITEMS + macros.size) }
                    }.tapTarget(), color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                if (macros.size >= 5) {
                    Text(if (compact) "装置を表示" else "一覧をコンパクトに",
                        Modifier.pressable { compact = !compact }.tapTarget(), color = Palette.Link, fontWeight = FontWeight.Bold)
                }
            }
            if (macros.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().panel(20, Palette.PineBg).padding(20.dp)) {
                        Column {
                            Karakuri(TriggerType.TIME, "", emptyList(), ConstraintType.NONE, height = 108, enabled = false)
                            Spacer(Modifier.height(12.dp))
                            Text("まだありません", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Pine)
                            Text("例の一覧から1つ足すか、「＋ つくる」で作れます。", color = Palette.Ink, fontSize = 15.sp, lineHeight = 24.sp)
                        }
                    }
                }
            }
            items(macros, key = { it.id }) { m ->
                val missing = missingPermKeys(listOf(m), permissions)
                MacroTile(
                    missing = missing, apps = installed, battery = battery,
                    onResolve = {
                        if (missing - "exact" == setOf("monitor")) setMonitoring(true)
                        else showPermGuideIfNeeded(m)
                    },
                    onHistory = { historyId = m.id }, onMemos = { showMemos = true },
                    undoLabel = undoEntries.filter { it.owner == m.id }.joinToString("・") { it.label },
                    onUndo = { restoreSettings(m.id) },
                    last = remember(m.id, runLog) { stateStore.runsFor(m.id).firstOrNull() },
                    macro = m, compact = compact && macros.size >= 5, highlighted = m.id == highlightId,
                    justAdded = m.id == tryNowId,
                    testing = m.id in testsRunning, run = pulses[m.id] ?: 0L,
                    onTryNow = { testWithConfirmation(m) },
                    onToggle = {
                        val configuration = m.configurationError()
                        if (!m.enabled && configuration != null) {
                            startWizard(m)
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
            item {
                RunLogSection(runLog)
                if (macros.size >= 5 && runLog.isNotEmpty()) {
                    Text("先頭に戻る", Modifier.pressable { scope.launch { listState.scrollToItem(0) } }.tapTarget(),
                        color = Palette.Link, fontWeight = FontWeight.Bold)
                }
            }
            item { PermissionSection(resumeTick, macros, onStartMonitoring = { setMonitoring(true) }) }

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
    Box(Modifier.fillMaxWidth().panel(20, Palette.CardWhite).padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("端末AI（Gemini Nano）", fontWeight = FontWeight.Bold, color = Palette.Ink, fontSize = 16.sp)
            Text("状態：$statusLabel", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
            Text("対応端末では、質問が端末の外に出ません。モデルのダウンロードは、この画面からだけ始めます。", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
            if (statusName == "NEEDS_DOWNLOAD" || preparing) {
                Text("モデルは大きなファイルです（端末により数GBになることがあります）。Wi-Fiにつないで、空き容量に余裕がある時に準備してください。", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                if (metered) Text("いまは従量制の回線（モバイルデータ等）です。Wi-Fiでの準備をおすすめします。", color = Palette.Amber, fontSize = 13.sp, lineHeight = 21.sp)
            }
            (prep as? ModelPrepState.Running)?.let { r ->
                val size = r.totalBytes?.let { "（全体 約${"%.1f".format(it / 1_000_000_000.0)}GB）" }.orEmpty()
                Text("モデルをダウンロード中… ${r.percent?.let { "$it%" } ?: "開始しています"}$size", color = Palette.Link, fontSize = 13.sp, lineHeight = 21.sp)
                LinearProgressIndicator(progress = { (r.percent ?: 0) / 100f }, modifier = Modifier.fillMaxWidth(), color = Palette.Link)
                Text("この画面を離れても準備は続きます。", color = Palette.InkSoft, fontSize = 12.sp, lineHeight = 19.sp)
            }
            if (message != null) Text(message!!, color = Palette.Ink, fontSize = 13.sp, lineHeight = 21.sp)
            if (errorDetail.isNotBlank()) Text("直近の失敗：$errorDetail", color = Palette.Amber, fontSize = 12.sp, lineHeight = 19.sp)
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
                    Box(Modifier.clip(RoundedCornerShape(15.dp)).background(Palette.LinkBg).padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text("状態を確認", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
                TapTarget(onClick = {
                    if (busy || preparing) return@TapTarget
                    message = null
                    ModelPreparation.start { newAi() }
                }, pressStyle = true) {
                    Box(Modifier.clip(RoundedCornerShape(15.dp)).background(Palette.LinkBg).padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text("モデルを準備", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 14.sp)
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
                    Box(Modifier.clip(RoundedCornerShape(15.dp)).background(Palette.LinkBg).padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text("生成を試す", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 14.sp)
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
    aiKeyLabel: String? = null, onMemos: () -> Unit = {}
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(12.dp))
        Text("← つくったもの", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.clickable { onBack() }.tapTarget())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SlopeMark()
            Text("設定", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
        }
        Spacer(Modifier.height(8.dp))
        Text("ふだん触るのは、いちばん上だけです。", color = Palette.InkSoft, fontSize = 14.sp, lineHeight = 22.sp)
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.fillMaxWidth().panel(20, Palette.CardWhite).padding(16.dp)) {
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
            Box(Modifier.fillMaxWidth().panel(20, Palette.CardWhite).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("今日のおすすめ", fontWeight = FontWeight.Bold, color = Palette.Ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Switch(checked = dayFeedEnabled, onCheckedChange = { onToggleDayFeed(it) })
                    }
                    Text("オンにすると、その日の予定に合いそうな例が、一覧の上に来ます。使うのは予定の時刻・件数・誰かと一緒か、だけです。", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                    if (dayFeedEnabled && dayFeedPermMissing) {
                        Text("カレンダーを許可するまで、曜日と時間帯で選びます。", color = Palette.Amber, fontSize = 13.sp, lineHeight = 21.sp)
                        TapTarget(onClick = onRequestCalendar, pressStyle = true) {
                            Box(Modifier.clip(RoundedCornerShape(15.dp)).background(Palette.LinkBg).padding(horizontal = 16.dp, vertical = 9.dp)) {
                                Text("カレンダーを許可する", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().panel(20, Palette.CardWhite).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("データの管理", fontWeight = FontWeight.Bold, color = Palette.Ink, fontSize = 16.sp)
                    TextButton(onClick = onMemos) { Text("メモを見る", color = Palette.Link) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TapTarget(onClick = { onExport() }, pressStyle = true) {
Box(Modifier.clip(RoundedCornerShape(15.dp)).background(Palette.LinkBg).padding(horizontal = 16.dp, vertical = 9.dp)) {
                            Text("書き出し", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
}
                        TapTarget(onClick = { onOpenImport() }, pressStyle = true) {
Box(Modifier.clip(RoundedCornerShape(15.dp)).background(Palette.LinkBg).padding(horizontal = 16.dp, vertical = 9.dp)) {
                            Text("読み込み", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
}
                    }
                }
            }
            Box(Modifier.fillMaxWidth().panel(20, Palette.CardWhite).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("AIに聞く", fontWeight = FontWeight.Bold, color = Palette.Ink, fontSize = 16.sp)
                    Text("ふだんは使わなくて大丈夫です。", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                    Text(aiKeyLabel ?: if (aiKeySet) "APIキー：設定済み" else "APIキー：未設定", color = if (aiKeyLabel?.contains("再入力") == true) Palette.Amber else Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                    TapTarget(onClick = { onOpenAiSettings() }, pressStyle = true) {
Box(Modifier.clip(RoundedCornerShape(15.dp)).background(Palette.LinkBg).padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text("設定する", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
}
                }
            }
            if (stateStore != null) OnDeviceAiCard(stateStore)
        }
    }
}


// 「今日のおすすめ」の表示に要る分（ストリップ文面とおすすめ）だけを持つ（v2.14.0）
data class DayFeedUi(val stripText: String, val recommended: List<Template>)

// その日の予定（外にある理由）から「今日の顔」を決め、おすすめを選ぶ。読めなければ曜日・時間帯の顔に落とす
@Composable
fun rememberDayFeed(enabled: Boolean, macros: List<Macro>, refreshKey: Int): DayFeedUi? {
    val context = LocalContext.current
    val addedNames = remember(macros) {
        Templates.filter { t -> macros.any { it.fromTemplate(t) } }.mapTo(mutableSetOf()) { it.macroName }
    }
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
    Box(Modifier.fillMaxWidth().panel(20, Palette.LinkBg)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            PartIcon(Part.CALENDAR, Palette.Pine, 18)
            Spacer(Modifier.width(8.dp))
            Text(text, color = Palette.Ink, fontSize = 14.sp, lineHeight = 21.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedScreen(macros: List<Macro>, onUse: (Template) -> Unit, onOpenMySet: () -> Unit, showTrial: Boolean = false, showExamples: Boolean = true, onBrowseExamples: () -> Unit = {}, onOpenHelp: () -> Unit = {}, bookmarks: Set<String> = emptySet(), onToggleBookmark: (Template) -> Unit = {}, onOpenBookmarks: () -> Unit = {}, dayFeedEnabled: Boolean = false, refreshKey: Int = 0, monitoringRunning: Boolean = false,
               onCreate: (() -> Unit)? = null, listState: LazyListState = rememberLazyListState(), expandedNames: Set<String>? = null, onToggleExpanded: (String) -> Unit = {}) {
    val catalog = !showTrial || showExamples
    val permNeeds = rememberPermNeeds(refreshKey, monitoringRunning)
    val dayFeed = rememberDayFeed(dayFeedEnabled, macros, refreshKey)
    val recNames = dayFeed?.recommended?.map { it.macroName }?.toSet() ?: emptySet()
    // 項目のキーは「見ていたカード」に位置を固定する。先頭を見ているときに上へおすすめが差し込まれると、
    // 固定のせいで新しいストリップが画面の上に隠れてしまうため、そのときだけ先頭に合わせ直す（途中を見ているときは動かさない）
    val topKeys = dayFeed?.recommended?.map { it.macroName }
    val lastTopKeys = remember { arrayOf(topKeys) }
    // 新しいキーで再計測される前の位置を見る。反映後には以前の先頭が下へ移動している。
    val atStart by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 }
    }
    if (lastTopKeys[0] != topKeys) {
        if (atStart) listState.requestScrollToItem(0)
        lastTopKeys[0] = topKeys
    }
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            // 大きい文字（2.0倍）で見出しとピルが1行に入らないときは、ピルを次の行へ回す（見出しを縦に潰さない）
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SlopeMark(Modifier.align(Alignment.CenterVertically).padding(end = 6.dp))
                Text("きっかけ", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Palette.Ink, modifier = Modifier.align(Alignment.CenterVertically))
                Spacer(Modifier.weight(1f))
                if (catalog) {
                    // ブックマークは、例を見ているときだけ出す。最初の一歩では選択肢を増やさない
                    TapTarget(onClick = { onOpenBookmarks() }, modifier = Modifier.align(Alignment.CenterVertically)) {
Box(Modifier.clip(RoundedCornerShape(15.dp)).background(Palette.LinkBg).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BookmarkMark(bookmarks.isNotEmpty())
                        Spacer(Modifier.width(6.dp))
                        Text("ブックマーク" + if (bookmarks.isNotEmpty()) "（${bookmarks.size}）" else "", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                    }
                }
}
                }
                TapTarget(onClick = onOpenHelp, modifier = Modifier.align(Alignment.CenterVertically)) {
                    Text("使い方", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 8.dp))
                }
            }
            // 一覧は下のマイセットボタンの手前で終わらせる。ボタンを一覧の上に浮かせると、
            // スクロール位置によってカードの追加ボタンに重なるため（3ボタンナビでも隠れない）
            val trialState = rememberSaveableStateHolder()
            if (!catalog) {
                Column(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    trialState.SaveableStateProvider("trial") {
                        TrialCard(onUse, onBrowseExamples, onCreate, permNeeds)
                    }
                }
            } else LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (showTrial) {
                    item(key = "trialHint") {
                        Text("絵を押すと見本が動きます。追加するまで保存も許可もいりません。", color = Palette.InkSoft, fontSize = 14.sp, lineHeight = 22.sp)
                    }
                }
                // 「今日のおすすめ」：ストリップ＋おすすめカードを先頭へ（おすすめは通常の一覧からは抜いて二重に出さない、v2.14.0）
                if (dayFeed != null) {
                    item(key = "todayStrip") { TodayStrip(dayFeed.stripText) }
                    // 項目にキーを付ける：先頭におすすめが出入りしても、見ていたカードの位置を保つ
                    itemsIndexed(dayFeed.recommended, key = { _, t -> "rec:" + t.macroName }) { _, t -> FeedCard(t, Templates.indexOf(t), added = false, expanded = expandedNames?.contains(t.macroName), onToggleExpanded = { onToggleExpanded(t.macroName) }, onUse = { onUse(t) }, bookmarked = t.macroName in bookmarks, onToggleBookmark = { onToggleBookmark(t) }, missingKeys = permNeeds[t.macroName] ?: emptySet(), recommended = true, modifier = Modifier.animateItem()) }
                }
                itemsIndexed(Templates.filter { it.macroName !in recNames }, key = { _, t -> t.macroName }) { _, t -> FeedCard(t, Templates.indexOf(t), added = macros.any { it.fromTemplate(t) }, expanded = expandedNames?.contains(t.macroName), onToggleExpanded = { onToggleExpanded(t.macroName) }, onUse = { onUse(t) }, bookmarked = t.macroName in bookmarks, onToggleBookmark = { onToggleBookmark(t) }, missingKeys = permNeeds[t.macroName] ?: emptySet(), modifier = Modifier.animateItem()) }
            }
            // 最初の見本を選ぶ画面では、まだ空の「つくったもの」を出さない。
            if (catalog) FlowRow(
                Modifier.fillMaxWidth().background(Palette.CardWhite).navigationBarsPadding().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onCreate != null) TextButton(onClick = onCreate) {
                    Text("＋ つくる", color = Palette.Pine, fontWeight = FontWeight.Bold)
                }
                PrimaryButton("つくったもの（${macros.size}件）", Modifier.weight(1f), onClick = onOpenMySet)
            }
        }
    }
}

// ブックマークしたテンプレを見返す画面（v2.8.0）。カードはフィードと共通
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun BookmarksScreen(macros: List<Macro>, bookmarks: Set<String>, onUse: (Template) -> Unit, onToggleBookmark: (Template) -> Unit, onBack: () -> Unit, refreshKey: Int = 0, monitoringRunning: Boolean = false,
                    expandedNames: Set<String>? = null, onToggleExpanded: (String) -> Unit = {}) {
    BackHandler { onBack() }
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text("← もどる", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.clickable(role = Role.Button) { onBack() }.tapTarget())
            }
            FlowRow(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SlopeMark()
                    Text("ブックマーク", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
                }
                if (bookmarks.isNotEmpty()) {
                    Spacer(Modifier.width(10.dp))
                    Text("${bookmarks.size}件", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Palette.Pine)
                }
            }
            val saved = Templates.withIndex().filter { it.value.macroName in bookmarks }
            if (saved.isEmpty()) {
                Text("まだブックマークがないよ。\n気になるカードの右上にある、しおりのマークを押すと、ここに貯まります。", color = Palette.InkSoft, fontSize = 15.sp, lineHeight = 24.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp))
            } else {
                val permNeeds = rememberPermNeeds(refreshKey, monitoringRunning)
                val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyColumn(contentPadding = PaddingValues(bottom = 40.dp + navBottom, top = 14.dp), modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    itemsIndexed(saved, key = { _, iv -> iv.value.macroName }) { _, iv -> FeedCard(iv.value, iv.index, added = macros.any { it.fromTemplate(iv.value) }, expanded = expandedNames?.contains(iv.value.macroName), onToggleExpanded = { onToggleExpanded(iv.value.macroName) }, onUse = { onUse(iv.value) }, bookmarked = true, onToggleBookmark = { onToggleBookmark(iv.value) }, missingKeys = permNeeds[iv.value.macroName] ?: emptySet()) }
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
// 保存済み＝塗りつぶし／未保存＝輪郭だけ。状態が見た目で読めるようにする
@Composable
fun BookmarkMark(active: Boolean) {
    val color = if (active) Palette.Pine else Palette.InkSoft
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
    var preview by remember(t.macroName) { mutableLongStateOf(0L) }
    Box(modifier.fillMaxWidth().panel(20, Palette.CardWhite)) {
        Column {
            TemplatePreview(t, preview, showFlow = isExpanded) {
                preview++
                if (!isExpanded) toggle()
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // v2.15.0：カードの主役を「機能名」から「使うとどうなるか（結果）」へ。頭に場面チップ（どこで効くか）、名前は小さい字で添える
            FlowRow(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val (_, sceneLabel) = Logic.sceneOf(t)
                FeedChip(sceneLabel, Palette.Line, Palette.InkSoft, t.trigger.part)
                if (t.badge.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    // 推しの印。追加ボタンと同じベタ塗りにすると、押せないボタンに見える
                    Box(Modifier.clip(RoundedCornerShape(15.dp)).background(Palette.PineBg).padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Text(t.badge, color = Palette.Pine, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                    }
                }
                Spacer(Modifier.weight(1f))
                // あとで見返すためのブックマーク（v2.8.0）。v2.13.3で絵文字から描画マークへ（状態が読める形に）
                TapTarget(onClick = { onToggleBookmark() }, pressStyle = true, modifier = Modifier.semantics { contentDescription = "ブックマーク"; stateDescription = if (bookmarked) "保存済み" else "未保存"; selected = bookmarked }) {
Box(Modifier.clip(RoundedCornerShape(15.dp)).background(if (bookmarked) Palette.PineBg else Palette.Line).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    BookmarkMark(bookmarked)
                }
}
            }
            // 結果の一文が主役。文節で折る（単語の途中で割らない。API 33+ の日本語折り返しに任せる）
            Text(t.benefit.ifBlank { t.title }, color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 28.sp, style = TextStyle(lineBreak = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Normal, LineBreak.WordBreak.Phrase)))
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
            }
            if (recommended) Text("今日のおすすめ", color = Palette.Link, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (added) {
                Text("追加済み ✓", color = Palette.InkSoft, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            } else {
                if (t.needsPersonalization) {
                    val instruction = when (t.trigger) {
                        TriggerType.WIFI_CONNECTED -> "自宅のWi-Fi名を入力"
                        TriggerType.BLUETOOTH -> "車の機器を選択"
                        TriggerType.NFC -> "タグを登録"
                        else -> "場所を設定"
                    }
                    Text("追加後に「編集」で${instruction}してください。", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 20.sp)
                }
                TemplateSetup(missingKeys)
                PrimaryButton(if (t.needsPersonalization) "オフで追加" else "オンで追加", Modifier.fillMaxWidth().padding(top = 6.dp), onClick = onUse)
            }
            }
        }
    }
}

@Composable
internal fun FeedChip(text: String, bg: Color, fg: Color, part: Part? = null) {
    Row(Modifier.clip(RoundedCornerShape(15.dp)).background(bg).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (part != null) PartIcon(part, fg, 16)
        Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun RunLogSection(entries: List<RunEntry>) {
    if (entries.isEmpty()) return
    Box(Modifier.fillMaxWidth().panel(20, Palette.CardWhite).padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("最近の実行", fontWeight = FontWeight.Bold, color = Palette.Ink)
            Text("玉の動きは操作の合図です。結果はこちらで確認できます。", color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 19.sp)
            entries.forEach { entry ->
                val time = SimpleDateFormat("M月d日 HH:mm", Locale.JAPAN).format(Date(entry.time))
                val marker = when (entry.status) {
                    "ok" -> "成功"
                    "ready" -> "通知から続ける"
                    "wait" -> "待機"
                    "partial" -> "一部実行"
                    "skip" -> "見送り"
                    else -> "失敗"
                }
                val color = when (entry.status) {
                    "ok" -> Palette.Ink
                    "ready", "wait" -> Palette.Link
                    else -> Palette.Amber
                }
                val symbol = when (entry.status) {
                    "ok" -> Part.CHECK
                    "ready" -> Part.BELL
                    "wait" -> Part.TIMER
                    "skip" -> Part.NEXT
                    else -> Part.ALERT
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FeedChip(marker, Palette.Line, color, symbol)
                    entry.manual?.let { manual ->
                        Text(if (manual) "手動実行" else "自動", Modifier.align(Alignment.CenterVertically),
                            fontSize = 13.sp, color = Palette.Ink, fontWeight = FontWeight.Bold)
                    }
                    Text(time, color = Palette.InkSoft, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterVertically))
                }
                Text(entry.name, fontSize = 15.sp, color = Palette.Ink, fontWeight = FontWeight.Bold)
                if (entry.detail.isNotBlank() && entry.detail != "実行しました ✓") Text(entry.detail, color = Palette.InkSoft, fontSize = 13.sp)
            }
        }
    }
}

fun hapticFeedback(view: View, strong: Boolean) {
    val c = if (strong && Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
    view.performHapticFeedback(c)
}

internal fun helpTriggerExamples(): List<Pair<Part, String>> = listOf(
    TriggerType.CHARGING_START.part to "${TriggerType.CHARGING_START.label}",
    TriggerType.TIME.part to "22:00",
    TriggerType.BATTERY_LOW.part to "${TriggerType.BATTERY_LOW.label}"
)

internal fun helpActionExamples(): List<Pair<Part, String>> = listOf(
    ActionType.NOTIFICATION.part to "${ActionType.NOTIFICATION.label}",
    ActionType.SPEAK.part to "${ActionType.SPEAK.label}",
    ActionType.FLASHLIGHT.part to "${ActionType.FLASHLIGHT.label}"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HelpScreen(onBack: () -> Unit) {
    // 余白はスクロールの内側に付ける。外側に付けると、スクロールした中身が上の余白の帯で切れ、
    // 帯にかかった「← もどる」が半分見えるのに押せなくなる。「もどる」はスクロールさせず上に固定する
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("← もどる", color = Palette.Link, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(role = Role.Button) { onBack() }.tapTarget().padding(horizontal = 8.dp))
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SlopeMark()
                Text("使い方", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
            }
            FirstTry()
            Column {
                HelpStep("1", Palette.Pine, Palette.PineBg, "きっかけを選ぶ", "「22時になったら」「電池が減ったら」みたいな、始まりの合図。", helpTriggerExamples(), showLine = true)
                HelpStep("2", Palette.Amber, Palette.AmberBg, "やることを選ぶ", "静かにする、通知する…。組み合わせもOK。", helpActionExamples(), showLine = true)
                HelpStep("3", Palette.Brick, Palette.BrickBg, "保存して設定を確認", "「つくったもの」で必要な許可を確認。「今すぐ実行」は条件や待ち時間を飛ばして実際に端末を操作します。", emptyList(), showLine = false)
            }
            Box(Modifier.fillMaxWidth().panel(20, Palette.CardWhite).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("困ったときは", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Ink)
                    HelpTip("「要設定」が出たらカードから設定できます。きっかけを検出できると、許可済みの動作だけでも実行されます。止めるにはオフにしてください。")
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
internal fun HelpStep(num: String, color: Color, bg: Color, title: String, desc: String, examples: List<Pair<Part, String>>, showLine: Boolean) {
    Row(Modifier.height(IntrinsicSize.Min).then(if (showLine) Modifier.padding(bottom = 20.dp) else Modifier)) {
        Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(bg), contentAlignment = Alignment.Center) {
                Text(num, color = color, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            }
            if (showLine) Box(Modifier.width(2.dp).weight(1f).background(Palette.Line))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Ink)
            Text(desc, fontSize = 14.sp, color = Palette.InkSoft, lineHeight = 21.sp)
            if (examples.isNotEmpty()) {
                FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    examples.forEach { (part, label) -> FeedChip(label, bg, color, part) }
                }
            }
        }
    }
}

@Composable
fun HelpTip(text: String) {
    Row {
        Box(Modifier.padding(top = 8.dp).size(7.dp).clip(RoundedCornerShape(15.dp)).background(Palette.InkSoft))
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
    Box(Modifier.fillMaxWidth().panel(20, Palette.LinkBg).padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (keys == setOf("exact")) "時刻の精度（任意）" else "動かすための許可", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Palette.Link)
            MissingPermRows(macros.filter { it.enabled }, tick, compact = true, onStartMonitoring = onStartMonitoring)
        }
    }
}

// 足りない許可のキー一覧（保存直後の案内と共通で使う）
internal val ActionItem.needsRunNotification: Boolean
    get() = type.needsRunNotification || isMeetingDraft ||
        (type == ActionType.CLIPBOARD_COPY && Build.VERSION.SDK_INT >= 29)

fun missingPermKeys(context: Context, macros: List<Macro>): Set<String> = missingPermKeys(macros, Engine.snapshotPermState(context))

// スナップショット版：システムへの問い合わせは含まない純粋な判定（v2.11.0）
fun missingPermKeys(macros: List<Macro>, s: Engine.PermState): Set<String> {
    val keys = mutableSetOf<String>()
    if (macros.any { m -> m.actions.any { it.needsRunNotification } } && !s.notif) keys += "notif"
    if (macros.any { m -> m.actions.any { it.type == ActionType.SILENT || it.type == ActionType.SILENT_OFF || it.type == ActionType.DND_ON || it.type == ActionType.DND_OFF } } && !s.dnd) keys += "dnd"
    if (macros.any { m -> m.actions.any { it.type == ActionType.BRIGHTNESS_DOWN || it.type == ActionType.BRIGHTNESS_UP || it.type == ActionType.ROTATE_OFF || it.type == ActionType.ROTATE_ON || it.type == ActionType.SCREEN_KEEP } } && !s.write) keys += "write"
    if (macros.any { m -> m.trigger.isScheduled || m.actions.any { it.type == ActionType.SILENT && it.param.isNotBlank() } } && !s.exact) keys += "exact"
    if (macros.any { it.trigger == TriggerType.APP_LAUNCH } && !s.usage) keys += "usage"
    if (macros.any { it.trigger == TriggerType.APP_CLOSED } && !s.usage) keys += "usage"
    if ((macros.any { it.trigger == TriggerType.LOCATION || it.trigger == TriggerType.SUN_EVENT } || macros.any { m -> m.actions.any { it.type == ActionType.LOCATION_NOTIFY || it.type == ActionType.WEATHER_NOTIFY } }) && !s.location) keys += "location"
    if (macros.any { m -> m.actions.any { it.type == ActionType.CALENDAR_ADD && !it.isMeetingDraft } } && !s.calendar) keys += "calendar"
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

// 許可を頼む順。下の行の並びと同じ
private val permOrder = listOf("monitor", "notif", "dnd", "write", "usage", "location", "location_always", "wifi", "location_service", "bt", "notiflisten", "calendar")

// 足りない許可だけを行で出す（行き先で何をするかの一言つき、B-3）
@Composable
fun MissingPermRows(macros: List<Macro>, tick: Int, compact: Boolean = false, firstOnly: Boolean = false, onStartMonitoring: () -> Unit = {}) {
    val context = LocalContext.current
    val running by DeviceMonitorService.running.collectAsState()
    // 許可の窓から戻ったときも表示を読み直す（設定画面からの復帰は tick が増える）
    var localTick by remember { mutableIntStateOf(0) }
    val missing = remember(tick, localTick, macros, running) { missingPermKeys(context, macros.filter { it.enabled }) }
    // 断った許可で止まらないよう、一度開いたものは後ろへ回す。画面へ戻った時に次を選び直す
    val tried = remember { mutableSetOf<String>() }
    // 案内では1つ済むごとに次を出す。任意の設定は混ぜない
    val keys = remember(missing, tick, localTick, firstOnly) { if (firstOnly) permOrder.filter { it in missing }.let { rest -> rest.firstOrNull { it !in tried } ?: rest.firstOrNull() }.let(::setOfNotNull) else missing }
    val refresh: (Boolean) -> Unit = { localTick++ }
    // 実行時の許可は窓で求め、恒久拒否のときだけ設定画面へ（PermNav）。設定画面しか無いものは安全に開く
    val askNotif = rememberPermissionRequester("notif", refresh)
    val askLocation = rememberPermissionRequester("location", refresh)
    val askCalendar = rememberPermissionRequester("calendar", refresh)
    val askBt = rememberPermissionRequester("bt", refresh)
    fun open(key: String) { tried += key; PermNav.openSettingsFor(context, key) }
    if ("monitor" in keys) PermRow("画面を閉じても見守る", "充電・つながり・電池・アプリの開閉・場所を、画面を閉じていても見る", "オンにすると通知が出ます", compact = compact, onClick = onStartMonitoring)
    if ("notif" in keys) PermRow("通知", "実行結果や画面を開く案内に必要", "出てきた窓か開いた画面で「通知」を許可してね", compact = compact) { tried += "notif"; askNotif() }
    if ("dnd" in keys) PermRow("マナーモードの許可", "着信音の変更に必要", "開いた一覧で『きっかけ』を選んでオンにしてね", compact = compact) { open("dnd") }
    if ("write" in keys) PermRow("システム設定の変更", "明るさ、回転、消灯時間の変更に必要", "開いた画面でスイッチをオンにしてね", compact = compact) { open("write") }
    if ("exact" in keys) PermRow("正確なアラーム（任意）", "許可がなくても動きますが、時刻がずれることがあります", "時刻のずれを減らしたい場合に許可", compact = compact) { open("exact") }
    if ("usage" in keys) PermRow("使用状況へのアクセス", "アプリの開閉を検出するために必要", "開いた一覧で『きっかけ』を選んで許可してね", compact = compact) { open("usage") }
    if ("location" in keys) PermRow("位置情報", "場所・天気・日の出や日の入りに必要", "「正確な位置情報」を許可してね", compact = compact) { tried += "location"; askLocation() }
    if ("location_always" in keys) PermRow("位置情報を常に許可", "アプリを閉じたあとも「家に着いたら」（場所・Wi-Fi名）を見るために必要", "開いた画面で「権限」→「位置情報」→「常に許可」を選んでね", compact = compact) { open("location_always") }
    if ("wifi" in keys) PermRow("位置情報", "家のWi-Fi名を見分けるために必要。ないとWi-Fi名の自動化は動きません", "「正確な位置情報」を有効にしてください", compact = compact) { open("wifi") }
    if ("location_service" in keys) PermRow("端末の位置情報をオン", "オフのあいだはWi-Fi名が読めず、Wi-Fi名の自動化は動きません", "開いた画面で「位置情報を使用」をオンにしてね", compact = compact) { open("location_service") }
    if ("bt" in keys) PermRow("Bluetooth", "「Bluetooth」きっかけに必要", "「近くのデバイス」を許可してね", compact = compact) { tried += "bt"; askBt() }
    if ("notiflisten" in keys) PermRow("通知へのアクセス", "「通知が来たら」に必要", "開いた一覧で『きっかけ』をオンにしてね", compact = compact) { open("notiflisten") }
    if ("calendar" in keys) PermRow("カレンダー", "「予定を追加」に必要", "「カレンダー」を許可してね", compact = compact) { tried += "calendar"; askCalendar() }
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
    val keys = remember(tick, macro, running) { missingPermKeys(context, listOf(macro)) - "exact" }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(permGuideTitle(keys.size), color = Palette.Ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (keys.isEmpty()) {
                    Text("「${macro.name}」は、${readyText(macro, exact = "exact" !in missingPermKeys(context, listOf(macro)))}", color = Palette.Ink, fontSize = 15.sp, lineHeight = 24.sp)
                } else {
                    Text("「${macro.name}」を動かすための設定です。", color = Palette.Ink, fontSize = 15.sp, lineHeight = 24.sp)
                    MissingPermRows(listOf(macro.copy(enabled = true)), tick, firstOnly = true, onStartMonitoring = onStartMonitoring)
                    // 見守りがなければ何も起きない。それ以外が欠けた時だけ、一部が先に動くことを伝える
                    if ("monitor" !in keys && macro.actions.size > 1) Text("途中でやめても、許可済みの動作は動きます。止めるにはオフにしてください。",
                        color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(if (keys.isEmpty()) "閉じる" else "あとで", color = Palette.Pine) } }
    )
}

@Composable
fun PermRow(title: String, desc: String, howto: String = "", compact: Boolean = false, onClick: () -> Unit) {
    if (compact) {
        // マイセットの権限チェック用：フィード並みの情報量に絞った横並び（タイトル＋行き先の一言＋ボタン）
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                if (howto.isNotBlank()) Text(howto, color = Palette.Link, fontSize = 12.sp, lineHeight = 18.sp)
            }
            Spacer(Modifier.width(10.dp))
            Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = Palette.Link), shape = RoundedCornerShape(15.dp)) { Text("許可する", fontSize = 13.sp, color = Palette.OnSolid) }
        }
        return
    }
    // ダイアログ内は横並びだと説明文がボタンに押し潰されるため、縦並び（ボタンは下・右寄せ）にする
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(desc, color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 21.sp)
        if (howto.isNotBlank()) Text(howto, color = Palette.Link, fontSize = 13.sp, lineHeight = 21.sp)
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = Palette.Link), shape = RoundedCornerShape(15.dp)) { Text("許可する", fontSize = 13.sp, color = Palette.OnSolid) }
        }
    }
}

@Composable
fun TileAction(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, description: String? = null, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        // 「今すぐ実行」「編集」だけでは、どの自動化のボタンか読み上げで分からないため、説明を付ける
        modifier = modifier.then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        enabled = enabled,
        shape = RoundedCornerShape(15.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Palette.AmberBg, contentColor = Palette.Ink,
            disabledContainerColor = Palette.Ink.copy(alpha = 0.04f), disabledContentColor = Palette.InkSoft),
        elevation = null,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MacroTile(
    macro: Macro, highlighted: Boolean, onToggle: () -> Unit, onTest: () -> Unit, onEdit: () -> Unit,
    justAdded: Boolean = false, onTryNow: () -> Unit = {}, testing: Boolean = false, run: Long = 0L, compact: Boolean = false,
    missing: Set<String> = emptySet(), apps: List<AppEntry> = emptyList(), battery: Int = -1,
    onResolve: () -> Unit = {}, onHistory: () -> Unit = {}, onMemos: () -> Unit = {},
    undoLabel: String = "", onUndo: () -> Unit = {}, last: RunEntry? = null
) {
    val blocked = macro.enabled && ((missing - "exact").isNotEmpty() || macro.configurationError() != null)
    val paper by androidx.compose.animation.animateColorAsState(
        if (highlighted) Palette.AmberBg else Palette.CardWhite, label = "保存したカード")
    Column(Modifier.fillMaxWidth().panel(22, paper)) {
        if (!compact) Karakuri(macro.trigger, macro.triggerParam, macro.actions, macro.constraintType,
            height = 110, enabled = macro.enabled && !blocked, run = run)
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(macro.name, Modifier.weight(1f), color = Palette.Ink, fontWeight = FontWeight.Bold,
                    fontSize = 18.sp, lineHeight = 24.sp)
                Text(if (blocked) "要設定" else if (macro.enabled) "オン" else "オフ", Modifier.padding(horizontal = 8.dp),
                    color = if (blocked) Palette.Amber else Palette.InkSoft, fontSize = 14.sp)
                Switch(checked = macro.enabled, onCheckedChange = { onToggle() },
                    modifier = Modifier.semantics { contentDescription = macro.name; if (blocked) stateDescription = "オン・要設定" })
            }
            val (trigger, action) = Logic.tileSummaryParts(macro, apps, copyFromNotification = Build.VERSION.SDK_INT >= 29)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FeedChip(trigger, Palette.PineBg, Palette.Pine, macro.trigger.part)
                if (action != null) FeedChip(action, Palette.AmberBg, Palette.Amber, macro.actions.firstOrNull()?.type?.part)
                if (macro.constraintType != ConstraintType.NONE) FeedChip(macro.constraintType.description(macro.constraintParam), Palette.BrickBg, Palette.Brick, macro.constraintType.part)
            }
            val hasCondition = macro.constraintType != ConstraintType.NONE
            val hasWait = macro.actions.any { it.type == ActionType.WAIT }
            ReadyState(macro, missing, battery, onResolve, onEdit)
            if (last != null) Text(last.sentence(), color = if (last.status in setOf("ok", "ready", "wait", "skip")) Palette.InkSoft else Palette.Amber,
                fontSize = 13.sp, lineHeight = 19.sp)
            if (undoLabel.isNotEmpty()) UndoControl(undoLabel, onUndo)
            val runDescription = if (testing) "「${macro.name}」を実行中" else buildString {
                append("「${macro.name}」を今すぐ実行")
                if (!macro.enabled) append("。オフでも実行します")
                when {
                    hasCondition && hasWait -> append("。条件と待ち時間を飛ばします")
                    hasCondition -> append("。条件を飛ばします")
                    hasWait -> append("。待ち時間を飛ばします")
                }
            }
            val reading = macro.isReadingOnly
            val context = LocalContext.current
            val launch = remember(macro, apps) { if (reading) context.packageManager.getLaunchIntentForPackage(macro.triggerParam) else null }
            Text(if (reading) "対象のアプリを開くと延長し、離れると元に戻します。" else macro.manualPreview(),
                color = Palette.InkSoft, fontSize = 13.sp, lineHeight = 19.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (reading) {
                    TileAction(if (launch == null) "アプリ未検出" else "対象アプリを開く", Modifier.weight(2f),
                        enabled = launch != null && !blocked && macro.enabled) {
                        if (launch != null) runCatching { context.startActivity(launch) }
                    }
                } else if (justAdded && !blocked) {
                    PrimaryButton(if (testing) "実行中…" else "▶ 今すぐ実行",
                        Modifier.weight(2f).semantics { contentDescription = runDescription }, enabled = !testing, onClick = onTryNow)
                } else {
                    TileAction("今すぐ実行", Modifier.weight(2f), enabled = !testing,
                        description = runDescription, onClick = onTest)
                }
                TileAction("編集", Modifier.weight(1f), description = "「${macro.name}」を編集", onClick = onEdit)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = onHistory, modifier = Modifier.semantics { contentDescription = "「${macro.name}」の実行履歴" }) {
                    Text("実行履歴", color = Palette.Link)
                }
                if (macro.actions.any { it.type == ActionType.MEMO_SAVE }) {
                    TextButton(onClick = onMemos) { Text("メモを見る", color = Palette.Link) }
                }
            }
        }
    }
}
