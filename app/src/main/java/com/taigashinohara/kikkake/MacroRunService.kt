package com.taigashinohara.kikkake

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 時刻（正確なアラーム）とジオフェンスの知らせから、その場で自動化を動かす前面サービス。
// WorkManager の優先実行は枠を使い切ると通常の後回しに落ち、省電力中は大きく遅れる。
// Android 12 以降でも、正確なアラームとジオフェンスの知らせは裏から前面サービスを始めてよい例外に当たる。
// 開始を断られた時だけ、従来どおり Worker に渡す。
// Android 14 以降は種類を shortService（約3分）にする。追加の権限が要らず、ほとんどの自動化は数秒で終わる
// （Play Console の前面サービス申告には、この種類と用途を書き足す。docs/PLAY_POLICY_RISK_2026-12.md）。
// 3分を超える分（長い読み上げや5分の待ちなど）は、前面を外したあとも続きを実行する
class MacroRunService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        val id = intent?.getLongExtra(Engine.EXTRA_MACRO_ID, -1L) ?: -1L
        val identity = intent?.getStringExtra(EXTRA_IDENTITY)
        val resumeIndex = intent?.getIntExtra(Engine.EXTRA_RESUME_INDEX, 0) ?: 0
        val manual = intent?.getBooleanExtra(EXTRA_MANUAL, false) ?: false
        val generation = intent?.getLongExtra(Engine.EXTRA_STATE_GENERATION, -1L) ?: -1L
        val scheduledAt = intent?.getLongExtra(Engine.EXTRA_SCHEDULED_AT, 0) ?: 0L
        val foreground = try {
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, runningNotification(this), type)
            true
        } catch (_: RuntimeException) {
            // ForegroundServiceStartNotAllowedException など。前面にできなければ Worker に任せる
            false
        }
        val app = applicationContext
        if (!foreground) {
            current(app, id, identity)?.let { MacroRunWorker.enqueue(app, it, resumeIndex, manual, generation, scheduledAt) }
            if (active == 0) stopSelf(startId)
            return START_NOT_STICKY
        }
        active++
        scope.launch {
            try {
                current(app, id, identity)?.let {
                    Engine.execute(app, it, startIndex = resumeIndex, manual = manual, generation = generation, scheduledAt = scheduledAt)
                }
            } finally {
                withContext(Dispatchers.Main) { finishOne() }
            }
        }
        return START_NOT_STICKY
    }

    private fun finishOne() {
        active = (active - 1).coerceAtLeast(0)
        if (active == 0) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            // 後から別の開始が届いていれば止めない
            stopSelf(lastStartId)
        }
    }

    // shortService の時間切れ。前面を外して止める（実行中の続きはそのまま最後まで進める）
    override fun onTimeout(startId: Int) {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val NOTIFICATION_ID = 0x4B4B02
        private const val EXTRA_IDENTITY = "identity"
        private const val EXTRA_MANUAL = "manual"

        // 実行はサービスの寿命から切り離す。前面を外したあとも最後まで進め、履歴に結果を残す
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private var active = 0
        private var lastStartId = 0

        // テストで「裏からの開始を断られた」場合を再現するための差し替え口
        internal var startForeground: (Context, Intent) -> Unit = { context, intent ->
            ContextCompat.startForegroundService(context, intent)
        }

        fun start(
            context: Context, macro: Macro, resumeIndex: Int = 0, manual: Boolean = false,
            generation: Long = Engine.stateGeneration(context), scheduledAt: Long = 0L
        ) {
            val intent = Intent(context, MacroRunService::class.java)
                .putExtra(Engine.EXTRA_MACRO_ID, macro.id)
                .putExtra(EXTRA_IDENTITY, macro.executionIdentity())
                .putExtra(Engine.EXTRA_RESUME_INDEX, resumeIndex)
                .putExtra(Engine.EXTRA_STATE_GENERATION, generation)
                .putExtra(EXTRA_MANUAL, manual)
                .putExtra(Engine.EXTRA_SCHEDULED_AT, scheduledAt)
            try {
                startForeground(context, intent)
            } catch (_: IllegalStateException) {
                // Android 12 以降で例外に当たらない時（正確なアラームの許可なし等）は ForegroundServiceStartNotAllowedException
                MacroRunWorker.enqueue(context, macro, resumeIndex, manual, generation, scheduledAt)
            } catch (_: SecurityException) {
                MacroRunWorker.enqueue(context, macro, resumeIndex, manual, generation, scheduledAt)
            }
        }

        // 予約した時点の内容のまま、まだオンのものだけを動かす
        private fun current(context: Context, id: Long, identity: String?): Macro? =
            MacroStore(context).load().find { it.id == id && it.enabled && it.executionIdentity() == identity }

        fun runningNotification(context: Context) = run {
            Engine.ensureChannel(context)
            NotificationCompat.Builder(context, Engine.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_kikkake)
                .setContentTitle("きっかけ")
                .setContentText("自動化を実行しています")
                .setOngoing(true)
                .setSilent(true)
                .build()
        }
    }
}
