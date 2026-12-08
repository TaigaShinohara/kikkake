package com.taigashinohara.kikkake

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

// 端末AI（Gemini Nano）の状態。ガイド（ホリホリの状態機械）の4値をそのまま使う
enum class OnDeviceStatus { AVAILABLE, NEEDS_DOWNLOAD, UNAVAILABLE, CHECK_FAILED }

// 端末AIの実体への抽象。実機なしで状態機械をテストするために差し替え可能にする
interface OnDeviceTextClient {
    suspend fun checkStatus(): OnDeviceStatus
    suspend fun downloadModel(onProgress: (Int) -> Unit)
    suspend fun generate(prompt: String): String
}

// 端末AIは、アプリが画面の前面にある時しか生成できない（前面サービス中も拒否される）
class BackgroundUseBlockedException(cause: Throwable? = null) : Exception("アプリが前面にないため生成できません", cause)

// ML Kit GenAI Prompt API の実装
class MlKitOnDeviceClient : OnDeviceTextClient {
    private val model by lazy { com.google.mlkit.genai.prompt.Generation.getClient() }

    override suspend fun checkStatus(): OnDeviceStatus =
        when (model.checkStatus()) {
            com.google.mlkit.genai.common.FeatureStatus.AVAILABLE -> OnDeviceStatus.AVAILABLE
            com.google.mlkit.genai.common.FeatureStatus.DOWNLOADABLE -> OnDeviceStatus.NEEDS_DOWNLOAD
            else -> OnDeviceStatus.UNAVAILABLE
        }

    override suspend fun downloadModel(onProgress: (Int) -> Unit) {
        var totalBytes = 0L
        model.download().collect { state ->
            when (state) {
                is com.google.mlkit.genai.common.DownloadStatus.DownloadStarted -> totalBytes = state.bytesToDownload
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
// - 状態確認 6秒 / 生成 18秒 / モデルDL 120秒のタイムアウト
// - 状態確認が失敗しても、生成を直接試す probe で救う（確認だけ失敗する端末が実在する）
// - 生成の例外は 1秒置いて 1回だけ再試行する（AICore 初回初期化の失敗が多い）
// - 通常フローではモデルを勝手にダウンロードしない。DL は設定画面の「モデルを準備」からだけ
// - 確定した状態（使える／要DL／使えない）はキャッシュし、再確認を省く
// - 失敗の詳細は握りつぶさず、診断用に保持する（ユーザー向け文面には生の例外を出さない）
class OnDeviceAi(
    private val client: OnDeviceTextClient,
    private val loadCachedStatus: () -> OnDeviceStatus? = { null },
    private val saveCachedStatus: (OnDeviceStatus) -> Unit = {},
    private val saveErrorDetail: (String) -> Unit = {},
    private val sleeper: suspend (Long) -> Unit = { delay(it) }
) {
    companion object {
        const val CHECK_TIMEOUT_MS = 6_000L
        const val GENERATE_TIMEOUT_MS = 18_000L
        const val DOWNLOAD_TIMEOUT_MS = 120_000L
        const val MAX_PROMPT_CHARS = 4_000
        const val SAMPLE_PROMPT = "こんにちは。あなたはスマホの中で動くAIです。一言で自己紹介してください。"
    }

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

    // 設定画面からのみ呼ぶ：モデルをダウンロードする。成否と（失敗時の）詳細を返す
    suspend fun prepareModel(onProgress: (Int) -> Unit): Boolean {
        return try {
            withTimeout(DOWNLOAD_TIMEOUT_MS) { client.downloadModel(onProgress) }
            saveCachedStatus(OnDeviceStatus.AVAILABLE)
            true
        } catch (e: Exception) {
            recordError("モデルのダウンロード", e)
            false
        }
    }

    // 設定画面の「生成を試す」：サンプル文で実際に1回生成し、答えか失敗の詳細を返す
    suspend fun verifyGeneration(): String? {
        status(force = true)
        return generate(SAMPLE_PROMPT)
    }
}

// StateStore とつないだ実物を作る
fun onDeviceAi(store: StateStore, client: OnDeviceTextClient = MlKitOnDeviceClient()): OnDeviceAi = OnDeviceAi(
    client = client,
    loadCachedStatus = { runCatching { OnDeviceStatus.valueOf(store.onDeviceAiStatus) }.getOrNull() },
    saveCachedStatus = { store.onDeviceAiStatus = it.name },
    saveErrorDetail = { store.onDeviceAiError = it }
)
