package com.taigashinohara.kikkake

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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
        // 時刻のアラームはここで実行する。WorkManager に渡すと、省電力中に後回しになる
        internal fun handle(context: Context, intent: Intent) {
            val id = intent.getLongExtra(Engine.EXTRA_MACRO_ID, -1L)
            if (id <= 0) return
            if (intent.getBooleanExtra(Engine.EXTRA_RESUME, false)) {
                val identity = intent.getStringExtra("identity") ?: return
                val macro = MacroStore(context).load().find { it.id == id && it.enabled && it.executionIdentity() == identity } ?: return
                runBlocking {
                    Engine.execute(
                        context, macro,
                        startIndex = intent.getIntExtra(Engine.EXTRA_RESUME_INDEX, 0),
                        manual = intent.getBooleanExtra("manual", false)
                    )
                }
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
            runBlocking { Engine.execute(context, macro) }
        }
    }
}

class AirplaneReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_AIRPLANE_MODE_CHANGED) Engine.checkStateEdges(context)
    }
}

class PowerSaveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) Engine.checkStateEdges(context)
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

    override fun onNotificationPosted(sbn: android.service.notification.StatusBarNotification) {
        val now = System.currentTimeMillis()
        synchronized(seen) {
            val last = seen[sbn.key]
            if (last != null && now - last < 60_000) return
            seen[sbn.key] = now
        }
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = notificationBody(extras)
        Engine.onNotificationPosted(applicationContext, sbn.packageName, title, text)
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

internal fun Macro.scheduleIdentity() = "${trigger.name}:$triggerParam"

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
        Engine.execute(
            applicationContext,
            macro,
            startIndex = inputData.getInt(Engine.EXTRA_RESUME_INDEX, 0),
            manual = inputData.getBoolean("manual", false)
        )
        Result.success()
    }

    companion object {
        fun enqueue(context: Context, macro: Macro, resumeIndex: Int = 0, manual: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<MacroRunWorker>()
                .setInputData(workDataOf(
                    Engine.EXTRA_MACRO_ID to macro.id,
                    "identity" to macro.executionIdentity(),
                    Engine.EXTRA_RESUME_INDEX to resumeIndex,
                    "manual" to manual
                ))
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
