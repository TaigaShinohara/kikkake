package com.taigashinohara.kikkake

import android.app.Activity
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import java.util.UUID
import java.util.concurrent.TimeUnit

// 本文は通知や設定ファイルに残さない。非公開の画面に、一度だけ使える変更不可の Intent で渡す。
internal object CopyRequest {
    val lifetimeMs = TimeUnit.HOURS.toMillis(1)
    const val NOTE = "通知をタップしてコピーしてください（1時間以内）"

    private fun prefs(context: Context) = context.getSharedPreferences("state", Context.MODE_PRIVATE)

    @Synchronized
    fun create(context: Context, macro: Macro, index: Int, text: String,
               generation: Long = Engine.stateGeneration(context), token: String = UUID.randomUUID().toString()): PendingIntent {
        val intent = Intent(context, CopyFromNotificationActivity::class.java)
            .setData(Uri.parse("kikkake://copy/${macro.id}/$index"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(Engine.EXTRA_MACRO_ID, macro.id)
            .putExtra("index", index)
            .putExtra("identity", macro.executionIdentity())
            .putExtra(Engine.EXTRA_STATE_GENERATION, generation)
            .putExtra("time", SystemClock.elapsedRealtime())
            .putExtra("token", token)
            .putExtra("text", text)
        prefs(context).edit().putString("copy:${macro.id}:$index", token)
            .putLong("copyAt:${macro.id}:$index", SystemClock.elapsedRealtime())
            .remove("copyDone:${macro.id}:$index").apply()
        return PendingIntent.getActivity(context, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_CANCEL_CURRENT)
    }

    @Synchronized
    fun cancel(context: Context, macroId: Long) {
        val store = prefs(context)
        val editor = store.edit()
        store.all.keys.filter { it.startsWith("copyAt:$macroId:") || it.startsWith("copyDone:$macroId:") }.forEach { editor.remove(it) }
        store.all.keys.filter { it.startsWith("copy:$macroId:") }.forEach { key ->
            editor.remove(key)
            key.substringAfterLast(':').toIntOrNull()?.let {
                context.getSystemService(NotificationManager::class.java).cancel("copy:$macroId", it)
            }
        }
        editor.apply()
    }

    // 長い待ちの後にはタップ済み・期限切れ・新しい通知への置き換えを区別する。本文は保存しない。
    fun completed(context: Context, intent: Intent) {
        val id = intent.getLongExtra(Engine.EXTRA_MACRO_ID, -1L)
        val index = intent.getIntExtra("index", -1)
        prefs(context).edit().putString("copyDone:$id:$index", intent.getStringExtra("token")).apply()
    }

    fun outcome(context: Context, id: Long, stamp: String): Boolean? {
        val index = stamp.substringBefore(':')
        val token = stamp.substringAfter(':')
        val state = prefs(context)
        if (state.getString("copyDone:$id:$index", null) == token) return true
        val age = SystemClock.elapsedRealtime() - state.getLong("copyAt:$id:$index", -1)
        return if (age in 0..lifetimeMs && state.getString("copy:$id:$index", null) == token) null else false
    }

    @Synchronized
    fun take(context: Context, intent: Intent): Pair<Macro, String>? {
        val id = intent.getLongExtra(Engine.EXTRA_MACRO_ID, -1L)
        val index = intent.getIntExtra("index", -1)
        val key = "copy:$id:$index"
        val store = prefs(context)
        val token = store.getString(key, null) ?: return null
        if (token != intent.getStringExtra("token")) return null
        store.edit().remove(key).apply()
        val time = intent.getLongExtra("time", -1L)
        if (time < 0 || SystemClock.elapsedRealtime() - time !in 0..lifetimeMs) return null
        val macro = MacroStore(context).load().firstOrNull {
            it.id == id && it.enabled && it.executionIdentity() == intent.getStringExtra("identity")
        } ?: return null
        if (macro.trigger.needsDeviceMonitor &&
            !Engine.stateObservationActive(context, intent.getLongExtra(Engine.EXTRA_STATE_GENERATION, -1L))) return null
        if (Logic.expandRepeats(macro.actions).getOrNull(index)?.type != ActionType.CLIPBOARD_COPY) return null
        val text = intent.getStringExtra("text")?.takeIf { it.isNotBlank() } ?: return null
        return macro to text
    }
}

class CopyFromNotificationActivity : Activity() {
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || isFinishing) return
        val request = CopyRequest.take(this, intent)
        if (request == null) {
            Toast.makeText(this, "この通知は期限切れか、設定が変わったためコピーできません", Toast.LENGTH_LONG).show()
        } else {
            val (macro, text) = request
            val copied = runCatching {
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("きっかけ", text))
            }.isSuccess
            if (copied) CopyRequest.completed(this, intent)
            val message = if (copied) "通知からコピーしました" else "コピーできませんでした"
            StateStore(this).recordRun("${macro.name}（コピー）", if (copied) "ok" else "fail", message,
                manual = true, macroId = macro.id)
            // Android 13 以降はシステムがコピーを知らせる。
            if (!copied || Build.VERSION.SDK_INT < 33) Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
