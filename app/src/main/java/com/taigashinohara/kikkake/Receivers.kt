package com.taigashinohara.kikkake

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.OutOfQuotaPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        Thread {
            try { handle(app, intent) } finally { pending.finish() }
        }.start()
    }

    companion object {
        // 受信側は「実行してよいかの確認」と「次のアラーム予約」だけを短時間で済ませる。
        // 実際の実行（Web・AI・待ちを含み最長9分）は、goAsync の猶予（約10秒）に収まらないため
        // その場で前面サービスに渡す。Worker の優先実行は枠切れで後回しに落ちるので、断られた時だけ使う
        internal fun handle(context: Context, intent: Intent) {
            val id = intent.getLongExtra(Engine.EXTRA_MACRO_ID, -1L)
            if (id <= 0) return
            if (intent.getBooleanExtra(Engine.EXTRA_RESUME, false)) {
                val identity = intent.getStringExtra("identity") ?: return
                val macro = MacroStore(context).load().find { it.id == id && it.enabled && it.executionIdentity() == identity } ?: return
                val generation = intent.getLongExtra(Engine.EXTRA_STATE_GENERATION, -1L)
                val manual = intent.getBooleanExtra("manual", false)
                if (!manual && macro.trigger.needsDeviceMonitor && !Engine.stateObservationActive(context, generation)) return
                MacroRunService.start(
                    context, macro,
                    resumeIndex = intent.getIntExtra(Engine.EXTRA_RESUME_INDEX, 0),
                    manual = manual,
                    generation = generation, scheduledAt = intent.getLongExtra(Engine.EXTRA_SCHEDULED_AT, 0)
                )
                return
            }
            var target: Macro? = null
            MacroStore(context).update { macros ->
                val macro = macros.find { it.id == id && it.enabled && it.trigger.isScheduled }
                if (macro != null && intent.getStringExtra(Engine.EXTRA_SCHEDULE) == macro.scheduleIdentity()) {
                    Engine.scheduleAlarm(context, macro)
                    target = macro
                }
                macros
            }
            val macro = target ?: return
            MacroRunService.start(context, macro, scheduledAt = intent.getLongExtra(Engine.EXTRA_SCHEDULED_AT, 0))
        }
    }
}

class BluetoothReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED) return
        @Suppress("DEPRECATION")
        val device = intent.getParcelableExtra<android.bluetooth.BluetoothDevice>(android.bluetooth.BluetoothDevice.EXTRA_DEVICE)
        val address = runCatching { device?.address }.getOrNull()
        Engine.onBluetoothConnected(context, address)
    }
}

class KikkakeNotificationListener : android.service.notification.NotificationListenerService() {
    private val seen = object : LinkedHashMap<String, Long>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?) = size > 40
    }

    // onNotificationPosted は端末の全通知ごとにメインスレッドで呼ばれる。
    // 保存内容の読み込みと判定はこの専用スレッドへ逃がし、届いた順に1件ずつ処理する
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()

    override fun onNotificationPosted(sbn: android.service.notification.StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg == packageName) return
        val now = System.currentTimeMillis()
        runCatching {
            worker.execute {
                // 通知きっかけの自動化がこのアプリを対象にしていなければ、本文も読まずに抜ける
                if (pkg !in notificationTriggerPackages(MacroStore(applicationContext).load())) return@execute
                synchronized(seen) {
                    val last = seen[sbn.key]
                    if (last != null && now - last < 60_000) return@execute
                    seen[sbn.key] = now
                }
                val extras = sbn.notification.extras
                val title = extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString().orEmpty()
                val text = notificationBody(extras)
                Engine.onNotificationPosted(applicationContext, pkg, title, text)
            }
        }
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun notificationBody(extras: android.os.Bundle): String {
        val plain = extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString().orEmpty()
        val big = extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val messages = extras.getParcelableArray(android.app.Notification.EXTRA_MESSAGES)
            ?.mapNotNull { (it as? android.os.Bundle)?.getCharSequence("text")?.toString() }
            .orEmpty()
        return (listOf(plain, big) + messages).filter { it.isNotBlank() }.distinct().joinToString("\n")
    }
}

// 通知きっかけの自動化（有効なもの）が見張っているアプリのパッケージ名。Engine.onNotificationPosted と同じ解釈
internal fun notificationTriggerPackages(macros: List<Macro>): Set<String> =
    macros.asSequence()
        .filter { it.enabled && it.trigger == TriggerType.NOTIFICATION_POSTED }
        .map { it.triggerParam.substringBefore("|") }
        .filter { it.isNotBlank() }
        .toSet()

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                Engine.rescheduleAll(context, force = true)
                MonitorWorker.enqueue(context)
                if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                    DeviceMonitorService.refresh(context, fromForeground = false)
                }
            }
        }
    }
}

internal val TriggerType.isScheduled: Boolean
    get() = this == TriggerType.TIME || this == TriggerType.SUN_EVENT

internal fun Macro.scheduleIdentity() = "${trigger.name}:$triggerParam" + if (revision == 0L) "" else ":$revision"

internal fun Macro.executionIdentity(): String =
    java.security.MessageDigest.getInstance("SHA-256")
        .digest(exportJson(listOf(copy(lastRunAt = 0L))).encodeToByteArray())
        .joinToString("") { "%02x".format(it) }

class MacroRunWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (runAttemptCount != 0) return@withContext Result.failure()
        val id = inputData.getLong(Engine.EXTRA_MACRO_ID, -1L)
        val identity = inputData.getString("identity")
        val macro = MacroStore(applicationContext).load().find { it.id == id && it.enabled }
        if (macro == null || identity != macro.executionIdentity()) return@withContext Result.success()
        val generation = inputData.getLong(Engine.EXTRA_STATE_GENERATION, -1L)
        val manual = inputData.getBoolean("manual", false)
        if (!manual && macro.trigger.needsDeviceMonitor && !Engine.stateObservationActive(applicationContext, generation)) {
            return@withContext Result.success()
        }
        Engine.execute(
            applicationContext,
            macro,
            startIndex = inputData.getInt(Engine.EXTRA_RESUME_INDEX, 0),
            manual = manual,
            generation = generation, scheduledAt = inputData.getLong(Engine.EXTRA_SCHEDULED_AT, 0)
        )
        Result.success()
    }

    // Android 11 以前の優先実行は、通知つきの前面サービスとして動く
    override suspend fun getForegroundInfo(): ForegroundInfo {
        Engine.ensureChannel(applicationContext)
        val notification = NotificationCompat.Builder(applicationContext, Engine.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_kikkake)
            .setContentTitle("きっかけ")
            .setContentText("自動化を実行しています")
            .setOngoing(true)
            .setSilent(true)
            .build()
        return ForegroundInfo(RUNNING_NOTIFICATION_ID, notification)
    }

    companion object {
        private const val RUNNING_NOTIFICATION_ID = 0x4B4B01

        fun enqueue(
            context: Context, macro: Macro, resumeIndex: Int = 0, manual: Boolean = false,
            generation: Long = Engine.stateGeneration(context), scheduledAt: Long = 0L
        ) {
            val request = OneTimeWorkRequestBuilder<MacroRunWorker>()
                .setInputData(workDataOf(
                    Engine.EXTRA_MACRO_ID to macro.id,
                    "identity" to macro.executionIdentity(),
                    Engine.EXTRA_RESUME_INDEX to resumeIndex,
                    Engine.EXTRA_STATE_GENERATION to generation,
                    Engine.EXTRA_SCHEDULED_AT to scheduledAt,
                    "manual" to manual
                ))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueue(request)
        }
    }
}

class MonitorWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        Engine.rescheduleAll(context)
        Engine.checkStateEdges(context)
        // センサーや接続の短い変化は、ユーザーが有効にした監視サービスが受け取る
        Result.success()
    }

    companion object {
        fun enqueue(context: Context) {
            val request = androidx.work.PeriodicWorkRequestBuilder<MonitorWorker>(15, java.util.concurrent.TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "kikkake-monitor", androidx.work.ExistingPeriodicWorkPolicy.KEEP, request
            )
        }
    }
}
