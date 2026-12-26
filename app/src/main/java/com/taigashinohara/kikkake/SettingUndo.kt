package com.taigashinohara.kikkake

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.ZoneId

internal val Macro.isReadingOnly: Boolean
    get() = trigger == TriggerType.APP_LAUNCH && actions.size == 1 && actions.single().type == ActionType.SCREEN_KEEP &&
        (actions.single().param == "reading" || isLegacyReadingMode)

/** 端末ごとに、実際に変更した値とその直前の値だけを記憶する。state はバックアップ対象外。 */
internal class SettingUndo(private val context: Context) {
    companion object {
        private val lock = Any()
        const val PREFIX = "undo."
    }

    enum class Kind(val label: String) {
        RINGER("着信音"), MEDIA("メディア音量"), LIGHT("明るさ"), ROTATION("画面回転"), SCREEN("消灯時間")
    }
    data class Value(val number: Int, val mode: Int = 0)
    data class Entry(
        val kind: Kind, val owner: Long, val name: String, val before: Value, val applied: Value,
        val due: LocalDateTime? = null, val reading: String = ""
    ) {
        val label: String get() = kind.label + when {
            due != null -> "（${due.monthValue}/${due.dayOfMonth} ${due.toLocalTime()}に戻す）"
            reading.isNotBlank() -> "（アプリを離れたら戻す）"
            else -> ""
        }
    }

    private val prefs = context.getSharedPreferences("state", Context.MODE_PRIVATE)
    private val audio get() = context.getSystemService(AudioManager::class.java)
    private val resolver get() = context.contentResolver
    private fun entry(kind: Kind): Entry? {
        val raw = prefs.getString(PREFIX + kind.name, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            Entry(kind, obj.getLong("id"), obj.getString("name"),
                Value(obj.getInt("prev"), obj.optInt("prevMode")),
                Value(obj.getInt("applied"), obj.optInt("mode")),
                obj.optString("due").takeIf { it.isNotBlank() }?.let(LocalDateTime::parse),
                obj.optString("reading"))
        }.getOrNull()
    }

    fun entries(): List<Entry> = synchronized(lock) { Kind.entries.mapNotNull(::entry) }

    private fun save(e: Entry) {
        val obj = JSONObject().apply {
            put("id", e.owner); put("name", e.name)
            put("prev", e.before.number); put("prevMode", e.before.mode)
            put("applied", e.applied.number); put("mode", e.applied.mode)
            put("due", e.due?.toString()); put("reading", e.reading)
        }
        prefs.edit().putString(PREFIX + e.kind.name, obj.toString()).apply()
    }

    private fun remove(kind: Kind) {
        prefs.edit().remove(PREFIX + kind.name).apply()
        if (kind == Kind.RINGER) schedule(null)
    }

    private fun read(kind: Kind): Value = when (kind) {
        Kind.MEDIA -> Value(audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        Kind.RINGER -> Value(audio.ringerMode)
        Kind.ROTATION -> Value(Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION))
        Kind.SCREEN -> Value(Settings.System.getInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT))
        Kind.LIGHT -> Value(Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS),
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0))
    }

    private fun permissionError(kind: Kind): String? = when (kind) {
        Kind.MEDIA -> null
        Kind.RINGER -> if (Engine.hasDndAccess(context)) null else "おやすみモードへのアクセスを許可してください"
        else -> if (Engine.canWriteSettings(context)) null else "システム設定の変更を許可してください"
    }

    private fun write(kind: Kind, v: Value): Boolean = when (kind) {
        Kind.MEDIA -> { audio.setStreamVolume(AudioManager.STREAM_MUSIC, v.number, 0); true }
        Kind.RINGER -> { audio.ringerMode = v.number; true }
        Kind.ROTATION -> Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, v.number)
        Kind.SCREEN -> Settings.System.putInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT, v.number)
        Kind.LIGHT -> if (v.mode == SafeSettings.BRIGHTNESS_MODE_AUTOMATIC) {
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, v.number) &&
                Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, v.mode)
        } else {
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, v.mode) &&
                Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, v.number)
        }
    }

    // 2.20 までに暗くした画面、延ばした消灯時間にも「戻す」を使えるようにする。
    private fun previous(kind: Kind, current: Value): Entry? {
        entry(kind)?.let { return it }
        val state = StateStore(context)
        val before = when (kind) {
            Kind.LIGHT -> {
                val saved = SafeSettings.brightnessToRestore(state.brightnessPrev, state.brightnessModePrev) ?: return null
                state.brightnessPrev = -1
                state.brightnessModePrev = -1
                if (current != Value(SafeSettings.DIMMED_BRIGHTNESS)) return null
                Value(saved.value, saved.mode)
            }
            Kind.SCREEN -> {
                val saved = state.screenTimeoutPrev
                if (saved <= 0) return null
                val applied = state.screenTimeoutApplied
                state.screenTimeoutPrev = -1
                state.screenTimeoutApplied = -1
                if (current.number != applied && current.number != Int.MAX_VALUE) return null
                Value(saved)
            }
            else -> return null
        }
        return Entry(kind, -1, "以前の設定", before, current).also(::save)
    }

    // null はエラーなし。値が変わらなかったときは完了報告と区別して伝える。
    fun change(
        macro: Macro, item: ActionItem, manual: Boolean, now: LocalDateTime = LocalDateTime.now(),
        scheduledAt: Long = 0, unchanged: (String) -> Unit = {}
    ): String? =
        synchronized(lock) {
            val kind = when (item.type) {
                ActionType.SILENT, ActionType.SILENT_OFF -> Kind.RINGER
                ActionType.VOLUME_UP, ActionType.VOLUME_DOWN -> Kind.MEDIA
                ActionType.BRIGHTNESS_UP, ActionType.BRIGHTNESS_DOWN -> Kind.LIGHT
                ActionType.ROTATE_OFF, ActionType.ROTATE_ON -> Kind.ROTATION
                ActionType.SCREEN_KEEP -> Kind.SCREEN
                else -> error("設定に対応しない動作")
            }
            permissionError(kind)?.let { return it }
            val current = read(kind)
            val saved = previous(kind, current)
            val active = saved?.takeIf { it.applied == current }
            if (saved != null && active == null) remove(kind)
            val reading = item.type == ActionType.SCREEN_KEEP && (item.param == "reading" || macro.isReadingOnly)
            if (reading) {
                if (manual) return "読書中だけ延長します。対象のアプリを開いて試してください"
                val state = StateStore(context)
                if (macro.trigger != TriggerType.APP_LAUNCH || macro.triggerParam.isBlank() ||
                    !state.deviceMonitoringEnabled || state.lastFgPkg != macro.triggerParam)
                    return "対象のアプリが前面にないため消灯時間は変更しませんでした"
            }
            // 解除自身にも取り消し用の値がある。解除を繰り返しても消音には戻さない。
            val undoSilent = item.type == ActionType.SILENT_OFF && saved?.applied?.number == AudioManager.RINGER_MODE_SILENT
            if (item.type == ActionType.BRIGHTNESS_UP || undoSilent || (kind == Kind.SCREEN && !reading && saved != null)) {
                if (active == null) unchanged("${kind.label}は変更せず、端末の設定を維持しました")
                return active?.let { restore(it) }
            }
            val due = if (item.type == ActionType.SILENT && item.param.isNotBlank()) {
                val time = Logic.readTime(item.param) ?: return "終了時刻を選び直してください"
                // 遅れて届いた開始予約を翌日分の消音にしない。手動は今を起点にする。
                val start = if (manual || scheduledAt <= 0) now else
                    java.time.Instant.ofEpochMilli(scheduledAt).atZone(ZoneId.systemDefault()).toLocalDateTime()
                val today = start.toLocalDate().atTime(time)
                val end = if (today.isAfter(start)) today else today.plusDays(1)
                if (!end.isAfter(now)) {
                    unchanged("終了時刻を過ぎているため、着信音は変更しませんでした")
                    return null
                }
                end
            } else null
            val target = when (kind) {
                Kind.MEDIA -> Value(Logic.adjustedVolume(current.number, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
                    item.type == ActionType.VOLUME_UP))
                Kind.RINGER -> Value(if (item.type == ActionType.SILENT) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_NORMAL)
                Kind.ROTATION -> Value(if (item.type == ActionType.ROTATE_ON) 1 else 0)
                Kind.SCREEN -> Value(Int.MAX_VALUE)
                Kind.LIGHT -> if (current.number <= SafeSettings.DIMMED_BRIGHTNESS) current else Value(SafeSettings.DIMMED_BRIGHTNESS)
            }
            if (target == current || (reading && active != null)) {
                if (kind == Kind.RINGER && active?.owner == macro.id && active.due != due) {
                    if (!schedule(due)) return "着信音を戻す予約を更新できませんでした"
                    save(active.copy(due = due, name = macro.name))
                } else if (reading && active != null && active.reading.isEmpty() &&
                    (active.owner == macro.id || (active.owner == -1L && macro.isLegacyReadingMode))) {
                    save(active.copy(owner = macro.id, name = macro.name, reading = macro.triggerParam))
                } else {
                    unchanged(if (kind == Kind.RINGER && active == null)
                        "着信音はすでに指定の状態です。自動で戻す予約は追加しません"
                        else "${kind.label}は変更せず、端末の設定を維持しました")
                }
                return null
            }
            val before = if (kind == Kind.RINGER) current else active?.before ?: current
            val pending = Entry(kind, macro.id, macro.name, before, target, due,
                if (reading) macro.triggerParam else "")
            // 終了予約を作れなかった場合は着信音を変更しない。
            if (due != null && !schedule(due)) return "元に戻す時刻を予約できませんでした"
            save(pending)
            val accepted = runCatching { write(kind, target) }.getOrDefault(false)
            val applied = read(kind)
            if (applied == current) {
                if (active == null) remove(kind) else save(active)
            } else if (applied == pending.before) remove(kind)
            else if (applied != target) save(pending.copy(applied = applied))
            if (!accepted || applied == current || (kind != Kind.SCREEN && applied != target) ||
                (reading && applied.number < current.number)) "端末が${kind.label}の変更を拒否しました" else null
        }

    /** 端末側で値が変わっていれば、今回の変更を優先して忘れる。許可不足なら再試行を残す。 */
    private fun restore(e: Entry): String? {
        return try {
            if (read(e.kind) != e.applied) {
                remove(e.kind)
                return "${e.kind.label}は端末で変更されたため、そのままにしました"
            }
            permissionError(e.kind)?.let { return it }
            val ok = write(e.kind, e.before)
            val actual = read(e.kind)
            if (ok && (actual == e.before || (e.kind == Kind.LIGHT && e.before.mode == 1 && actual.mode == 1))) {
                remove(e.kind)
                null
            } else {
                if (actual != e.applied) save(e.copy(applied = actual))
                "${e.kind.label}を戻せませんでした。設定を確認してください"
            }
        } catch (_: Exception) {
            "${e.kind.label}を戻せませんでした。許可を確認してください"
        }
    }

    fun restoreOwner(owner: Long): String = synchronized(lock) {
        val mine = entries().filter { it.owner == owner }
        val errors = mine.mapNotNull { restore(it) }.distinct()
        if (mine.isEmpty()) "戻す設定はありません"
        else if (errors.isEmpty()) "${mine.joinToString("・") { it.kind.label }}を元に戻しました"
        else errors.joinToString("。")
    }

    fun finishReading(unlessPackage: String = "") = synchronized(lock) {
        val e = entry(Kind.SCREEN) ?: return@synchronized
        if (e.reading.isNotEmpty() && e.reading != unlessPackage) {
            val problem = restore(e) ?: return@synchronized
            val failed = entry(Kind.SCREEN) != null
            if (failed) save(e.copy(reading = ""))
            StateStore(context).recordRun(e.name, if (failed) "fail" else "skip", problem, false, e.owner)
        }
    }

    fun reschedule(now: LocalDateTime = LocalDateTime.now()) = synchronized(lock) {
        val e = entry(Kind.RINGER) ?: return@synchronized
        val due = e.due ?: return@synchronized
        if (due.isAfter(now) && schedule(due)) return@synchronized
        val problem = restore(e)
        val failed = entry(Kind.RINGER) != null
        // 権限の取り消しで戻せない場合はカードから再試行。過去時刻で予約を繰り返さない。
        if (failed) {
            schedule(null)
            save(e.copy(due = null))
        }
        StateStore(context).recordRun(e.name, if (failed) "fail" else if (problem == null) "ok" else "skip",
            problem ?: "着信音を元に戻しました", manual = false, macroId = e.owner)
    }

    private fun schedule(due: LocalDateTime?): Boolean = runCatching {
        val alarm = context.getSystemService(AlarmManager::class.java)
        fun request(code: Int) = PendingIntent.getBroadcast(context, code, Intent(context, RestoreReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (due == null) {
            alarm.cancel(request(0))
            alarm.cancel(request(1))
        } else {
            val at = due.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            // Android 12 以降で正確なアラームの権限が取り消されても、復元用の通常予約は残す。
            // 同時に届いても、先に復元した側が記録を消すため、二度目は何もしない。
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, request(0))
            if (Engine.canExactAlarm(context)) {
                try {
                    alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, request(1))
                } catch (_: SecurityException) {
                    // 直前に権限を取り消した場合は通常予約を利用。
                }
            }
        }
    }.isSuccess
}

class RestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SettingUndo(context).reschedule()
    }
}
