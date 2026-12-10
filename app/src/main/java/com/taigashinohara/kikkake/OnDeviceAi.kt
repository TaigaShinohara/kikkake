package com.taigashinohara.kikkake

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

// 端末AI（Gemini Nano）の状態。ガイド（ホリホリの状態機械）の4値をそのまま使う
enum class OnDeviceStatus { AVAILABLE, NEEDS_DOWNLOAD, UNAVAILABLE, CHECK_FAILED }

// 端末AIの実体への抽象。実機なしで状態機械をテストするために差し替え可能にする
// 使い終わったら close する（ML Kit のクライアントは AICore への接続を持つ）
interface OnDeviceTextClient : java.io.Closeable {
    suspend fun checkStatus(): OnDeviceStatus
    // onTotalBytes：ダウンロードの総量が分かった時に1回呼ぶ（容量の目安の表示用）
    suspend fun downloadModel(onProgress: (Int) -> Unit, onTotalBytes: (Long) -> Unit = {})
    suspend fun generate(prompt: String): String
    override fun close() {}
}

// 端末AIは、アプリが画面の前面にある時しか生成できない（前面サービス中も拒否される）
class BackgroundUseBlockedException(cause: Throwable? = null) : Exception("アプリが前面にないため生成できません", cause)

// ML Kit GenAI Prompt API の実装
class MlKitOnDeviceClient : OnDeviceTextClient {
    private val modelLazy = lazy { com.google.mlkit.genai.prompt.Generation.getClient() }
    private val model by modelLazy

    // 作っていないクライアントは閉じない（close のためだけに AICore へつながない）
    override fun close() {
        if (modelLazy.isInitialized()) runCatching { model.close() }
    }

    override suspend fun checkStatus(): OnDeviceStatus =
        when (model.checkStatus()) {
            com.google.mlkit.genai.common.FeatureStatus.AVAILABLE -> OnDeviceStatus.AVAILABLE
            com.google.mlkit.genai.common.FeatureStatus.DOWNLOADABLE -> OnDeviceStatus.NEEDS_DOWNLOAD
            else -> OnDeviceStatus.UNAVAILABLE
        }

    override suspend fun downloadModel(onProgress: (Int) -> Unit, onTotalBytes: (Long) -> Unit) {
        var totalBytes = 0L
        model.download().collect { state ->
            when (state) {
                is com.google.mlkit.genai.common.DownloadStatus.DownloadStarted -> {
                    totalBytes = state.bytesToDownload
                    if (totalBytes > 0) onTotalBytes(totalBytes)
                }
                is com.google.mlkit.genai.common.DownloadStatus.DownloadProgress ->
                    if (totalBytes > 0) onProgress((state.totalBytesDownloaded * 100 / totalBytes).toInt().coerceIn(0, 100))
                is com.google.mlkit.genai.common.DownloadStatus.DownloadFailed -> throw state.e
                else -> {}
            }
        }
    }

    override suspend fun generate(prompt: String): String =
        try {
            model.generateContent(prompt).candidates.firstOrNull()?.text?.trim().orEmpty()
        } catch (e: com.google.mlkit.genai.common.GenAiException) {
            if (e.errorCode == com.google.mlkit.genai.common.GenAiException.ErrorCode.BACKGROUND_USE_BLOCKED) {
                throw BackgroundUseBlockedException(e)
            }
            throw e
        }
}

// 端末AIの状態機械（ホリホリのガイド準拠）:
// - 状態確認 6秒 / 生成 18秒 のタイムアウト。モデルDLは全体の時間で切らず、進捗が3分止まった時だけ失敗にする
//   （以前は120秒で切っていたため、数GBのモデルは回線によっては必ず失敗扱いになった）
// - 状態確認が失敗しても、生成を直接試す probe で救う（確認だけ失敗する端末が実在する）
// - 生成の例外は 1秒置いて 1回だけ再試行する（AICore 初回初期化の失敗が多い）
// - 通常フローではモデルを勝手にダウンロードしない。DL は設定画面の「モデルを準備」からだけ
// - 確定した状態（使える／要DL／使えない）はキャッシュし、再確認を省く。
//   ただし期限つき（使える7日／要DL1時間／使えない1日）で、AICore が更新されたら期限内でも確かめ直す。
//   以前は一度「使えない」と出ると二度と確かめず、「ことばで作る」が永久に出なくなっていた
// - 失敗の詳細は握りつぶさず、診断用に保持する（ユーザー向け文面には生の例外を出さない）
class OnDeviceAi(
    private val client: OnDeviceTextClient,
    private val loadCachedStatus: () -> OnDeviceStatus? = { null },
    private val saveCachedStatus: (OnDeviceStatus) -> Unit = {},
    private val saveErrorDetail: (String) -> Unit = {},
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
    private val now: () -> Long = System::currentTimeMillis,
    private val downloadStallTimeoutMs: Long = DOWNLOAD_STALL_TIMEOUT_MS
) : java.io.Closeable {
    companion object {
        const val CHECK_TIMEOUT_MS = 6_000L
        const val GENERATE_TIMEOUT_MS = 18_000L
        // モデルDL：この時間、進捗が1つも進まなければ失敗にする（全体の時間では切らない）
        const val DOWNLOAD_STALL_TIMEOUT_MS = 180_000L
        const val MAX_PROMPT_CHARS = 4_000
        const val SAMPLE_PROMPT = "こんにちは。あなたはスマホの中で動くAIです。一言で自己紹介してください。"

        const val AVAILABLE_TTL_MS = 7L * 24 * 60 * 60 * 1000
        const val NEEDS_DOWNLOAD_TTL_MS = 60L * 60 * 1000
        const val UNAVAILABLE_TTL_MS = 24L * 60 * 60 * 1000

        // キャッシュした状態がまだ使えるか。stamp は AICore の版（空＝不明で比べない）
        fun cacheFresh(status: OnDeviceStatus, checkedAt: Long, savedStamp: String, nowMs: Long, currentStamp: String): Boolean {
            if (status == OnDeviceStatus.CHECK_FAILED) return false
            if (savedStamp.isNotEmpty() && currentStamp.isNotEmpty() && savedStamp != currentStamp) return false
            val age = nowMs - checkedAt
            if (checkedAt <= 0L || age < 0L) return false
            val ttl = when (status) {
                OnDeviceStatus.AVAILABLE -> AVAILABLE_TTL_MS
                OnDeviceStatus.NEEDS_DOWNLOAD -> NEEDS_DOWNLOAD_TTL_MS
                else -> UNAVAILABLE_TTL_MS
            }
            return age < ttl
        }
    }

    private class DownloadStalled : CancellationException("モデルのダウンロードが進まなくなりました")

    override fun close() = client.close()

    // 確かめに行かずに分かる今の状態（期限内のキャッシュだけ）。分からなければ null
    fun cachedStatus(): OnDeviceStatus? = loadCachedStatus()?.takeIf { it != OnDeviceStatus.CHECK_FAILED }

    var lastErrorDetail: String? = null
        private set

    // 直近の generate が「前面でない」ことを理由に拒否されたか
    var backgroundBlocked = false
        private set

    private fun recordError(where: String, e: Exception) {
        val detail = "$where: ${e.javaClass.simpleName}: ${e.message ?: ""}".take(300)
        lastErrorDetail = detail
        saveErrorDetail(detail)
    }

    // いまの状態。確定状態はキャッシュから返し、確認失敗（CHECK_FAILED）はキャッシュしない
    suspend fun status(force: Boolean = false): OnDeviceStatus {
        if (!force) {
            val cached = loadCachedStatus()
            if (cached != null && cached != OnDeviceStatus.CHECK_FAILED) return cached
        }
        val result = try {
            withTimeout(CHECK_TIMEOUT_MS) { client.checkStatus() }
        } catch (e: Exception) {
            recordError("状態確認", e)
            OnDeviceStatus.CHECK_FAILED
        }
        if (result != OnDeviceStatus.CHECK_FAILED) saveCachedStatus(result)
        return result
    }

    // 質問への答え。使えない・失敗した時は null（呼び出し側が次の手段へ倒す）
    suspend fun generate(prompt: String): String? {
        backgroundBlocked = false
        if (prompt.length > MAX_PROMPT_CHARS) {
            val detail = "生成: 入力が長すぎます（${prompt.length}文字）"
            lastErrorDetail = detail
            saveErrorDetail(detail)
            return null
        }
        return when (status()) {
            OnDeviceStatus.AVAILABLE -> generateWithRetry(prompt, probing = false)
            // 状態確認だけ失敗する端末があるので、確認を挟まず生成を直接試す
            OnDeviceStatus.CHECK_FAILED -> generateWithRetry(prompt, probing = true)
            OnDeviceStatus.NEEDS_DOWNLOAD -> {
                val detail = "生成: モデルが未ダウンロードです"
                lastErrorDetail = detail
                saveErrorDetail(detail)
                null
            }
            OnDeviceStatus.UNAVAILABLE -> null
        }
    }

    private suspend fun generateWithRetry(prompt: String, probing: Boolean): String? {
        var attempt = 0
        while (true) {
            attempt++
            try {
                val text = withTimeout(GENERATE_TIMEOUT_MS) { client.generate(prompt) }
                if (text.isBlank()) {
                    val detail = "生成: 空の応答でした"
                    lastErrorDetail = detail
                    saveErrorDetail(detail)
                    return null
                }
                if (probing) saveCachedStatus(OnDeviceStatus.AVAILABLE) // probe 成功＝使えるに昇格
                return text
            } catch (e: TimeoutCancellationException) {
                recordError("生成（時間切れ）", e)
                return null
            } catch (e: BackgroundUseBlockedException) {
                // 裏にいる間は何度試しても同じなので、再試行しない
                backgroundBlocked = true
                recordError("生成", e)
                return null
            } catch (e: Exception) {
                recordError("生成", e)
                if (attempt >= 2) return null
                sleeper(1_000) // AICore の初回初期化失敗に備え、1秒置いて1回だけ再試行
            }
        }
    }

    // 設定画面からのみ呼ぶ：モデルをダウンロードする。成否と（失敗時の）詳細を返す。
    // 進捗が downloadStallTimeoutMs 止まったら打ち切る。呼び出し元の取り消しはそのまま伝える
    suspend fun prepareModel(onTotalBytes: (Long) -> Unit = {}, onProgress: (Int) -> Unit): Boolean {
        var stalled = false
        return try {
            coroutineScope {
                var lastTick = now()
                val download = async {
                    client.downloadModel(
                        onProgress = { p -> lastTick = now(); onProgress(p) },
                        onTotalBytes = { b -> lastTick = now(); onTotalBytes(b) }
                    )
                }
                val watchdog = launch {
                    val interval = (downloadStallTimeoutMs / 4).coerceIn(10L, 1_000L)
                    while (true) {
                        delay(interval)
                        if (now() - lastTick >= downloadStallTimeoutMs) {
                            stalled = true
                            download.cancel(DownloadStalled())
                            break
                        }
                    }
                }
                try { download.await() } finally { watchdog.cancel() }
            }
            saveCachedStatus(OnDeviceStatus.AVAILABLE)
            true
        } catch (e: Exception) {
            if (e is CancellationException && !stalled) throw e
            recordError("モデルのダウンロード", if (stalled) DownloadStalled() else e)
            false
        }
    }

    // 設定画面の「生成を試す」：サンプル文で実際に1回生成し、答えか失敗の詳細を返す
    suspend fun verifyGeneration(): String? {
        status(force = true)
        return generate(SAMPLE_PROMPT)
    }
}

// AICore（端末AIの実体）の版。更新されたら状態を確かめ直すために使う。取れなければ空
fun aicoreStamp(context: Context): String = runCatching {
    val info = context.packageManager.getPackageInfo("com.google.android.aicore", 0)
    "${androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info)}:${info.lastUpdateTime}"
}.getOrDefault("")

// StateStore とつないだ実物を作る。キャッシュは期限と AICore の版を見て、古ければ無いものとして扱う
fun onDeviceAi(store: StateStore, client: OnDeviceTextClient = MlKitOnDeviceClient(), stamp: String = ""): OnDeviceAi = OnDeviceAi(
    client = client,
    loadCachedStatus = {
        runCatching { OnDeviceStatus.valueOf(store.onDeviceAiStatus) }.getOrNull()?.takeIf {
            OnDeviceAi.cacheFresh(it, store.onDeviceAiCheckedAt, store.onDeviceAiStamp, System.currentTimeMillis(), stamp)
        }
    },
    saveCachedStatus = {
        store.onDeviceAiStatus = it.name
        store.onDeviceAiCheckedAt = System.currentTimeMillis()
        if (stamp.isNotEmpty()) store.onDeviceAiStamp = stamp
    },
    saveErrorDetail = { store.onDeviceAiError = it }
)

// モデルの準備（ダウンロード）の進み具合。画面を離れても続くよう、アプリのプロセスが続く間の寿命で動かす
sealed interface ModelPrepState {
    data object Idle : ModelPrepState
    data class Running(val percent: Int?, val totalBytes: Long?) : ModelPrepState
    data class Finished(val ok: Boolean) : ModelPrepState
}

object ModelPreparation {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<ModelPrepState>(ModelPrepState.Idle)
    val state: StateFlow<ModelPrepState> = _state.asStateFlow()

    // 始めたら true。すでに動いている時は何もしないで false
    @Synchronized
    fun start(create: () -> OnDeviceAi): Boolean {
        if (_state.value is ModelPrepState.Running) return false
        _state.value = ModelPrepState.Running(null, null)
        scope.launch {
            val ok = runCatching {
                create().use { ai ->
                    ai.prepareModel(
                        onProgress = { p -> _state.update { (it as? ModelPrepState.Running)?.copy(percent = p) ?: it } },
                        onTotalBytes = { b -> _state.update { (it as? ModelPrepState.Running)?.copy(totalBytes = b) ?: it } }
                    )
                }
            }.getOrDefault(false)
            _state.value = ModelPrepState.Finished(ok)
        }
        return true
    }
}
