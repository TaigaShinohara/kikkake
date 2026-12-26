package com.taigashinohara.kikkake

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class RunEntry(val name: String, val time: Long, val status: String, val detail: String, val manual: Boolean? = null, val macroId: Long? = null)

private fun decodeRunLog(raw: String): List<RunEntry> = if (raw.startsWith("[")) {
    runCatching {
        val rows = JSONArray(raw)
        List(rows.length()) { index ->
            val row = rows.getJSONObject(index)
            RunEntry(row.getString("name"), row.getLong("time"), row.getString("status"), row.getString("detail"),
                row.opt("manual") as? Boolean, (row.opt("macroId") as? Number)?.toLong())
        }
    }.getOrDefault(emptyList())
} else {
    raw.lineSequence().mapNotNull { line ->
        val parts = line.split("|", limit = 3)
        val time = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
        val reason = parts.getOrNull(2)?.takeIf { it.startsWith("F:") }?.removePrefix("F:")
        RunEntry(parts.first(), time, if (reason == null) "ok" else "fail", reason.orEmpty())
    }.toList()
}

class MacroStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences("macros", Context.MODE_PRIVATE)

    companion object {
        // 解析結果のキャッシュ（v2.11.0）：保存内容が同じなら JSON を読み直さない。
        // 監視ワーカーや受け口が短時間に何度も load() するため
        private val cacheLock = Any()
        private var cachedRaw: String? = null
        private var cachedList: List<Macro> = emptyList()
        private const val BACKUP_PREFIX = "listUnreadable:"
        private const val MAX_BACKUPS = 3

        // 壊れた1件は飛ばす。全体が読めないときも落とさず、空として返す。second は読み飛ばしがあったか
        private fun parseMacroList(raw: String): Pair<List<Macro>, Boolean> {
            val arr = JSONArray(raw)
            val out = mutableListOf<Macro>()
            var skipped = false
            for (i in 0 until arr.length()) {
                val macro = runCatching { decodeMacro(arr.getJSONObject(i)) }.getOrNull()
                if (macro == null) skipped = true else out.add(macro)
            }
            return out to skipped
        }

        private fun decodeMacro(o: JSONObject): Macro {
            val actions = mutableListOf<ActionItem>()
            val aArr = o.optJSONArray("actions")
            if (aArr != null) {
                for (j in 0 until aArr.length()) {
                    val ao = aArr.getJSONObject(j)
                    actions.add(ActionItem(ActionType.valueOf(ao.getString("type")), ao.optString("param", "")))
                }
            } else if (o.has("action")) {
                actions.add(ActionItem(ActionType.valueOf(o.getString("action")), o.optString("actionParam", "")))
            }
            if (actions.isEmpty()) actions.add(ActionItem(ActionType.NOTIFICATION))
            return Macro(
                id = o.getLong("id"),
                name = o.getString("name"),
                trigger = TriggerType.valueOf(o.getString("trigger")),
                triggerParam = o.optString("param", ""),
                actions = actions.toList(),
                constraintType = ConstraintType.valueOf(o.optString("constraint", "NONE")),
                constraintParam = o.optString("constraintParam", ""),
                enabled = o.optBoolean("enabled", true),
                lastRunAt = o.optLong("lastRunAt", 0L),
                templateName = o.optString("templateName", "").ifBlank { null },
                autoNamed = o.optBoolean("autoNamed", false),
                revision = o.optLong("revision", 0L)
            ).withArrivalLightSafety()
        }
    }

    fun load(): List<Macro> = synchronized(cacheLock) {
        val raw = prefs.getString("list", "[]") ?: "[]"
        if (raw == cachedRaw) return@synchronized cachedList.toList()
        val parsed = runCatching { parseMacroList(raw) }.getOrNull()
        cachedRaw = raw
        cachedList = parsed?.first.orEmpty()
        when {
            // 全体が読めない：空として返すが、元の文字列は退避する。次の保存で上書きしても元データは残る
            parsed == null -> {
                preserveUnreadable(raw)
                runCatching { StateStore(appContext).recordRun("自動化", "fail", "自動化の一覧を読めませんでした。元のデータは端末内に退避してあります") }
            }
            // 一部だけ壊れていた：読めた分で動くが、次の保存で壊れた分が消えるため丸ごと退避する
            parsed.second -> {
                preserveUnreadable(raw)
                runCatching { StateStore(appContext).recordRun("自動化", "partial", "壊れていた自動化を読み飛ばしました。元のデータは端末内に退避してあります") }
            }
        }
        cachedList.toList()
    }

    // 退避した元データ（新しい順）。復元・問い合わせ対応用
    fun corruptBackups(): List<String> =
        prefs.all.keys.filter { it.startsWith(BACKUP_PREFIX) }.sortedDescending().mapNotNull { prefs.getString(it, null) }

    // 読めなかった保存内容を別キーへ退避する。同じ内容は二重に残さず、最大 MAX_BACKUPS 件に留める。
    // 直後の save() が apply() で上書きしても先に残るよう commit() で書く
    private fun preserveUnreadable(raw: String) {
        if (raw.isBlank() || raw == "[]") return
        val existing = prefs.all.filterKeys { it.startsWith(BACKUP_PREFIX) }
        if (existing.values.any { it == raw }) return
        val editor = prefs.edit()
        existing.keys.sortedDescending().drop(MAX_BACKUPS - 1).forEach { editor.remove(it) }
        editor.putString("$BACKUP_PREFIX${"%015d".format(System.currentTimeMillis())}", raw).commit()
    }

    fun update(transform: (List<Macro>) -> List<Macro>): List<Macro> = synchronized(cacheLock) {
        val current = load()
        val updated = transform(current)
        if (updated != current) save(updated)
        updated
    }

    fun observe(onChange: () -> Unit): () -> Unit {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "list") onChange()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun add(items: List<Macro>): Pair<List<Macro>, List<Macro>> {
        var created = emptyList<Macro>()
        val all = update { existing ->
            val used = existing.mapTo(mutableSetOf()) { it.id }
            var id = System.currentTimeMillis()
            created = items.map { macro ->
                while (!used.add(id)) id++
                macro.copy(id = id++)
            }
            existing + created
        }
        return all to created
    }

    fun save(list: List<Macro>) = synchronized(cacheLock) {
        // load() を経ずに保存される場合も、まだ読んでいない保存内容が壊れていれば先に退避する
        val stored = prefs.getString("list", null)
        if (stored != null && stored != cachedRaw) {
            val parsed = runCatching { parseMacroList(stored) }.getOrNull()
            if (parsed == null || parsed.second) preserveUnreadable(stored)
        }
        val raw = exportJson(list)
        prefs.edit().putString("list", raw).apply()
        cachedRaw = raw
        cachedList = list.map { it.copy(actions = it.actions.toList()) }
    }
}

// 書き出し（JSON文字列）。読み込みは id を振り直して返す
fun exportJson(list: List<Macro>): String {
    val arr = JSONArray()
    list.forEach { m ->
        val aArr = JSONArray()
        m.actions.forEach { a -> aArr.put(JSONObject().apply { put("type", a.type.name); put("param", a.param) }) }
        arr.put(JSONObject().apply {
            put("id", m.id); put("name", m.name); put("trigger", m.trigger.name)
            put("param", m.triggerParam); put("actions", aArr)
            put("constraint", m.constraintType.name); put("constraintParam", m.constraintParam); put("enabled", m.enabled); put("lastRunAt", m.lastRunAt)
            m.templateName?.let { put("templateName", it) }
            if (m.autoNamed) put("autoNamed", true)
            if (m.revision != 0L) put("revision", m.revision)
        })
    }
    return arr.toString()
}

// 書き出す前の確認用：書き出した文に含まれる、他人に渡したくない種類の情報を挙げる（無ければ空）
fun exportSensitiveKinds(list: List<Macro>): List<String> {
    val kinds = linkedSetOf<String>()
    list.forEach { m ->
        val p = m.triggerParam
        when (m.trigger) {
            TriggerType.LOCATION, TriggerType.SUN_EVENT -> if (p.substringAfter("@", "").isNotBlank()) kinds += "場所（座標）"
            TriggerType.WIFI_CONNECTED -> if (p.isNotBlank()) kinds += "Wi-Fi名"
            TriggerType.BLUETOOTH -> if (p.isNotBlank()) kinds += "Bluetooth機器"
            TriggerType.NOTIFICATION_POSTED -> if (p.substringAfter("|", "").isNotBlank()) kinds += "通知のキーワード"
            else -> Unit
        }
        m.actions.filter { it.param.isNotBlank() }.forEach { a ->
            when (a.type) {
                ActionType.WEB_REQUEST, ActionType.OPEN_URL, ActionType.VIDEO_PLAY, ActionType.PLAYLIST_PLAY -> kinds += "URL（合言葉つきのURLも）"
                ActionType.COMMAND_RUN, ActionType.JS_RUN -> kinds += "コマンド・スクリプト"
                ActionType.SMS_COMPOSE -> kinds += "メッセージの宛先・文面"
                else -> Unit
            }
        }
    }
    return kinds.toList()
}

fun importJson(raw: String): List<Macro>? {
    return try {
        require(raw.length <= 256_000)
        val arr = JSONArray(raw)
        require(arr.length() <= 200)
        val out = mutableListOf<Macro>()
        val base = System.currentTimeMillis()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val actions = mutableListOf<ActionItem>()
            val aArr = o.optJSONArray("actions")
            if (aArr != null) {
                require(aArr.length() <= 100)
                for (j in 0 until aArr.length()) {
                    val ao = aArr.getJSONObject(j)
                    actions.add(ActionItem(ActionType.valueOf(ao.getString("type")), ao.optString("param", "")))
                }
            } else if (o.has("action")) {
                actions.add(ActionItem(ActionType.valueOf(o.getString("action")), o.optString("actionParam", "")))
            }
            if (actions.isEmpty()) actions.add(ActionItem(ActionType.NOTIFICATION))
            out.add(Macro(
                id = base + i,
                name = o.optString("name", "読み込んだ自動化"),
                trigger = TriggerType.valueOf(o.getString("trigger")),
                triggerParam = o.optString("param", ""),
                actions = actions,
                constraintType = ConstraintType.valueOf(o.optString("constraint", "NONE")),
                constraintParam = o.optString("constraintParam", ""),
                enabled = false, lastRunAt = 0L, templateName = o.optString("templateName", "").ifBlank { null },
                autoNamed = o.optBoolean("autoNamed", false),
                revision = o.optLong("revision", 0L)
            ).withArrivalLightSafety())
        }
        out
    } catch (e: Exception) { null }
}

class StateStore(context: Context) {
    private val appContext = context.applicationContext
    private companion object {
        val runLogLock = Any()
    }

    private val prefs = context.getSharedPreferences("state", Context.MODE_PRIVATE)
    private val apiKey = ApiKeyStore(context.applicationContext, prefs)
    private val settings = context.getSharedPreferences("preferences", Context.MODE_PRIVATE)

    init {
        if (!settings.getBoolean("settingsMigrated", false)) {
            settings.edit()
                .putBoolean("trialDone", prefs.getBoolean("trialDone", prefs.getBoolean("onboardingDone", false)))
                .putBoolean("dayFeedEnabled", prefs.getBoolean("dayFeedEnabled", false))
                .putStringSet("bookmarks", prefs.getStringSet("bookmarks", emptySet()) ?: emptySet())
                .putBoolean("deviceMonitoringEnabled", prefs.getBoolean("deviceMonitoringEnabled", false))
                .putBoolean("settingsMigrated", true)
                .apply()
        }
    }
    // 復元される設定側に置く。以前は state にあり、バックアップから戻るとオフになっていた
    var deviceMonitoringEnabled: Boolean
        get() = if (settings.contains("deviceMonitoringEnabled")) settings.getBoolean("deviceMonitoringEnabled", false)
            else prefs.getBoolean("deviceMonitoringEnabled", false).also { settings.edit().putBoolean("deviceMonitoringEnabled", it).apply() }
        set(value) {
            if (value == deviceMonitoringEnabled) return
            settings.edit().putBoolean("deviceMonitoringEnabled", value).apply()
            Engine.resetStateObservation(appContext)
            if (!value) SettingUndo(context = appContext).finishReading()
        }
    var alarmMode: Int
        get() = prefs.getInt("alarmMode", -1)
        set(value) = prefs.edit().putInt("alarmMode", value).apply()

    // 100%のお知らせを、99%と100%の両方で続けて出さない
    var fullChargeLatched: Boolean
        get() = prefs.getBoolean("fullChargeLatched", false)
        set(v) = prefs.edit().putBoolean("fullChargeLatched", v).apply()
    // 明るさを下げる前の値。-1 は未保存
    var brightnessPrev: Int
        get() = prefs.getInt("brightnessPrev", -1)
        set(v) = prefs.edit().putInt("brightnessPrev", v).apply()
    var torchOn: Boolean
        get() = prefs.getBoolean("torchOn", false)
        set(v) = prefs.edit().putBoolean("torchOn", v).apply()
    var lastUsageCheck: Long
        get() = prefs.getLong("lastUsageCheck", 0L)
        set(v) = prefs.edit().putLong("lastUsageCheck", v).apply()
    private val runHistory: List<RunEntry>
        get() = decodeRunLog(prefs.getString("runLog", "").orEmpty())

    fun recentRuns(): List<RunEntry> = runHistory.take(5)
    fun runsFor(macroId: Long): List<RunEntry> = runHistory.filter { it.macroId == macroId }

    fun observe(onChange: (String?) -> Unit): () -> Unit {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key -> onChange(key) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        settings.registerOnSharedPreferenceChangeListener(listener)
        return {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            settings.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    fun recordRun(name: String, status: String, detail: String, manual: Boolean? = null, macroId: Long? = null) = synchronized(runLogLock) {
        val rows = JSONArray()
        val entries = (listOf(RunEntry(name, System.currentTimeMillis(), status, detail, manual, macroId)) + runHistory).take(20)
        for (entry in entries) {
            rows.put(JSONObject().apply {
                put("name", entry.name)
                put("time", entry.time)
                put("status", entry.status)
                put("detail", entry.detail.take(1_000))
                entry.manual?.let { put("manual", it) }
                entry.macroId?.let { put("macroId", it) }
            })
        }
        prefs.edit().putString("runLog", rows.toString()).apply()
    }

    var onboardingDone: Boolean
        get() = settings.getBoolean("trialDone", false)
        set(v) = settings.edit().putBoolean("trialDone", v).apply()
    // フィード先頭の試し置きカードを出し終えたか（v2.7.0〜）。旧オンボーディング完了者は出し終えたものとして扱う
    var trialDone: Boolean
        get() = settings.getBoolean("trialDone", false)
        set(v) = settings.edit().putBoolean("trialDone", v).apply()
    // 「今日のおすすめ」（カレンダー連動の出し分け）が有効か（v2.14.0〜、既定はOFF＝オプトイン）
    var dayFeedEnabled: Boolean
        get() = settings.getBoolean("dayFeedEnabled", false)
        set(v) = settings.edit().putBoolean("dayFeedEnabled", v).apply()
    // フィードでブックマークしたテンプレの macroName 集合（v2.8.0〜）
    var bookmarks: Set<String>
        get() = settings.getStringSet("bookmarks", emptySet()) ?: emptySet()
        set(v) = settings.edit().putStringSet("bookmarks", v).apply()
    // 端末状態のエッジ検出用（-1=未観測, 0=OFF, 1=ON）
    var stateDnd: Int
        get() = prefs.getInt("stateDnd", -1)
        set(v) = prefs.edit().putInt("stateDnd", v).apply()
    var statePowerSave: Int
        get() = prefs.getInt("statePowerSave", -1)
        set(v) = prefs.edit().putInt("statePowerSave", v).apply()
    var stateAirplane: Int
        get() = prefs.getInt("stateAirplane", -1)
        set(v) = prefs.edit().putInt("stateAirplane", v).apply()
    // 場所きっかけの内外状態（"マクロID=1,..." 形式、1=範囲内）
    var placeState: String
        get() = prefs.getString("placeState", "") ?: ""
        set(v) = prefs.edit().putString("placeState", v).apply()
    // 登録済みジオフェンスの内容（鍵の並び）と登録時刻。端末の再起動や位置オフで消えるので、時々登録し直す
    var fenceSignature: String
        get() = prefs.getString("fenceSignature", "") ?: ""
        set(v) = prefs.edit().putString("fenceSignature", v).apply()
    var fenceRegisteredAt: Long
        get() = prefs.getLong("fenceRegisteredAt", 0L)
        set(v) = prefs.edit().putLong("fenceRegisteredAt", v).apply()
    var lastFgPkg: String
        get() = prefs.getString("lastFgPkg", "") ?: ""
        set(v) = prefs.edit().putString("lastFgPkg", v).apply()
    // AIに聞く：APIキー（端末内AIが使えない時の予備）と直近の答え（{ai} 変数用）
    fun migrateAiKey() { apiKey.read() }

    var aiApiKey: String
        get() = apiKey.read()
        set(v) = apiKey.write(v)
    // 保存したキーの様子（未設定／設定済み＋末尾4桁／読めなくなった）。画面の表示用
    fun aiApiKeyStatus(): ApiKeyStatus = apiKey.status()
    // 端末AIの状態キャッシュ（OnDeviceStatus の名前。空＝未確認）と、直近の失敗の詳細（診断用）
    var onDeviceAiStatus: String
        get() = prefs.getString("onDeviceAiStatus", "") ?: ""
        set(v) = prefs.edit().putString("onDeviceAiStatus", v).apply()
    var onDeviceAiError: String
        get() = prefs.getString("onDeviceAiError", "") ?: ""
        set(v) = prefs.edit().putString("onDeviceAiError", v.take(300)).apply()
    // 状態を確かめた時刻と、その時の AICore の版（キャッシュの期限切れ・更新後の確かめ直しに使う）
    var onDeviceAiCheckedAt: Long
        get() = prefs.getLong("onDeviceAiCheckedAt", 0L)
        set(v) = prefs.edit().putLong("onDeviceAiCheckedAt", v).apply()
    var onDeviceAiStamp: String
        get() = prefs.getString("onDeviceAiStamp", "") ?: ""
        set(v) = prefs.edit().putString("onDeviceAiStamp", v).apply()
    // ホーム画面ウィジェットに表示する文字
    var widgetText: String
        get() = prefs.getString("widgetText", "") ?: ""
        set(v) = prefs.edit().putString("widgetText", v).apply()
    // 長い待ちの続きへ渡す、その回の AI の答え。空なら消す
    // 通知タップ待ちの「AIに聞く」。同じ動作につき最新の1件だけを持つ
    fun saveAiTap(macroId: Long, index: Int, token: String, identity: String) {
        prefs.edit().putString("aiTap:$macroId:$index", "$token\n$identity").apply()
    }

    fun consumeAiTap(macroId: Long, index: Int, token: String): String? {
        val key = "aiTap:$macroId:$index"
        val saved = prefs.getString(key, null) ?: return null
        if (saved.substringBefore("\n") != token) return null
        prefs.edit().remove(key).apply()
        return saved.substringAfter("\n")
    }

    fun saveResumeAi(macroId: Long, answer: String?) {
        val key = "resumeAi:$macroId"
        val editor = prefs.edit()
        if (answer.isNullOrBlank()) editor.remove(key) else editor.putString(key, answer.take(4_000))
        editor.apply()
    }

    fun consumeResumeAi(macroId: Long): String? {
        val key = "resumeAi:$macroId"
        val value = prefs.getString(key, null)?.ifBlank { null }
        prefs.edit().remove(key).apply()
        return value
    }

    // 画面を消さない の解除時に戻す元の消灯時間（ミリ秒、-1=未保存）
    var screenTimeoutPrev: Int
        get() = prefs.getInt("screenTimeoutPrev", -1)
        set(v) = prefs.edit().putInt("screenTimeoutPrev", v).apply()
    // 画面を消さないにしたとき、端末に実際に入った値（端末が丸めた場合も戻せるように）
    var screenTimeoutApplied: Int
        get() = prefs.getInt("screenTimeoutApplied", -1)
        set(v) = prefs.edit().putInt("screenTimeoutApplied", v).apply()
    // 明るさを下げる前の自動調整モード。-1 は未保存（古い版で保存した値だけがある場合も含む）
    var brightnessModePrev: Int
        get() = prefs.getInt("brightnessModePrev", -1)
        set(v) = prefs.edit().putInt("brightnessModePrev", v).apply()
    // 自分で集中モードを切り替えた時刻と向き。集中モードのきっかけの自己ループ防止に使う
    var dndSelfSetAt: Long
        get() = prefs.getLong("dndSelfSetAt", 0L)
        set(v) = prefs.edit().putLong("dndSelfSetAt", v).apply()
    var dndSelfSetOn: Boolean
        get() = prefs.getBoolean("dndSelfSetOn", false)
        set(v) = prefs.edit().putBoolean("dndSelfSetOn", v).apply()
}
