package com.taigashinohara.kikkake

enum class TriggerType(val icon: String, val label: String, val detail: String, val group: String) {
    TIME("🕐", "時刻", "", "時刻"),
    SUN_EVENT("🌅", "日の出・日の入り", "", "時刻"),
    LOCATION("📍", "場所", "着いたら／離れたら", "場所"),
    WIFI_CONNECTED("📶", "Wi-Fi", "家に着いたときなど", "つながり"),
    BLUETOOTH("🔷", "Bluetooth", "", "つながり"),
    NFC("🏷️", "NFCタグ", "アプリを開いてタグをかざす", "つながり"),
    HEADSET("🎧", "ヘッドホン", "有線のみ", "つながり"),
    CHARGING_START("🔌", "充電開始", "", "充電・電池"),
    CHARGING_DONE("✅", "ケーブルを抜いたら", "", "充電・電池"),
    BATTERY_LOW("🔋", "電池が少ない", "", "充電・電池"),
    BATTERY_RISES("⚡", "電池が増えたら", "", "充電・電池"),
    APP_LAUNCH("📱", "アプリを開いたら", "", "アプリ"),
    APP_CLOSED("📴", "アプリを閉じたら", "", "アプリ"),
    NOTIFICATION_POSTED("✉️", "通知が来たら", "", "連絡"),
    DND_STATE("🔕", "集中モード", "ON／OFFしたら", "端末の状態"),
    POWER_SAVE("🍃", "省電力モード", "ON／OFFしたら", "端末の状態"),
    AIRPLANE("✈️", "機内モード", "ON／OFFしたら", "端末の状態")
}

val TriggerGroups = listOf("時刻", "場所", "つながり", "充電・電池", "アプリ", "連絡", "端末の状態")

enum class ActionType(val icon: String, val label: String, val detail: String, val group: String) {
    NOTIFICATION("💬", "通知を出す", "好きな文でお知らせ", "知らせる"),
    SPEAK("🗣️", "声で知らせる", "好きな文を声で", "知らせる"),
    RING("📣", "音を鳴らす", "", "知らせる"),
    VIBRATE("📳", "バイブする", "", "知らせる"),
    WIDGET_SET("🧩", "ウィジェットに表示", "ホーム画面の文字を変える", "知らせる"),
    AI_ASK("🤖", "AIに聞く", "答えを通知で知らせる", "AI"),
    MEDIA_PLAY_PAUSE("🎵", "音楽を再生／停止", "", "音"),
    MUSIC_PLAY("▶️", "音楽を再生", "止まっていたら再生する", "音"),
    MEDIA_NEXT("⏭️", "次の曲へ", "", "音"),
    VOLUME_UP("🔊", "音量を上げる", "メディアの音量", "音"),
    VOLUME_DOWN("🔉", "音量を下げる", "メディアの音量", "音"),
    SILENT("🔕", "マナーモード", "", "音"),
    SILENT_OFF("🔔", "マナーモードを解除", "", "音"),
    DND_ON("😴", "おやすみモード", "通知を止める。アラームは鳴る", "音"),
    DND_OFF("🌅", "おやすみモードを解除", "止めた通知を元に戻す", "音"),
    BRIGHTNESS_DOWN("🌙", "明るさを下げる", "", "画面・ライト"),
    BRIGHTNESS_UP("☀️", "明るさを戻す", "", "画面・ライト"),
    FLASHLIGHT("🔦", "ライト", "", "画面・ライト"),
    ROTATE_OFF("📐", "画面回転を固定", "", "設定を変える"),
    ROTATE_ON("🔄", "画面回転を自動に", "", "設定を変える"),
    SCREEN_KEEP("💡", "画面を消さない", "自動消灯オフ／戻す（切替）", "設定を変える"),
    WALLPAPER("🖼️", "壁紙を変える", "ホーム画面を単色に", "設定を変える"),
    WIFI_PANEL("🌐", "Wi-Fi設定を開く", "", "設定を変える"),
    BT_SETTINGS("🔷", "Bluetooth設定を開く", "", "設定を変える"),
    OPEN_URL("🔗", "URLを開く", "", "送る・開く"),
    VIDEO_PLAY("🎬", "動画を再生", "", "送る・開く"),
    PLAYLIST_PLAY("🎶", "プレイリストを再生", "", "送る・開く"),
    CAMERA_OPEN("📷", "カメラを開く", "撮影はシャッターを押してね", "送る・開く"),
    SHARE_TEXT("📤", "テキストを共有", "", "送る・開く"),
    SMS_COMPOSE("📩", "メッセージ作成を開く", "", "送る・開く"),
    CALENDAR_ADD("📅", "予定を追加", "今から1時間", "記録する"),
    MEMO_SAVE("📝", "メモを保存", "", "記録する"),
    CLIPBOARD_COPY("📋", "コピーする", "", "記録する"),
    LOCATION_NOTIFY("📍", "現在地を知らせる", "", "記録する"),
    WEATHER_NOTIFY("🌤️", "天気を知らせる", "おおよその位置を Open-Meteo に送ります", "記録する"),
    WAIT("⏱️", "少し待つ", "", "その他"),
    WEB_REQUEST("📡", "Webに送る", "URLへGET送信", "上級者向け"),
    REPEAT("🔁", "直前を繰り返す", "直前の動作をもう何回か", "上級者向け"),
    COMMAND_RUN("⌨️", "コマンド実行", "シェルのコマンドを動かす", "上級者向け"),
    JS_RUN("📜", "JavaScript実行", "結果を通知で出す", "上級者向け"),
    LAUNCH_APP("🚀", "アプリを起動する", "", "その他")
}

val ActionGroups = listOf("知らせる", "AI", "音", "画面・ライト", "設定を変える", "送る・開く", "記録する", "その他", "上級者向け")

enum class ConstraintType(val label: String) {
    NONE("条件なし"), WEEKDAY("平日だけ"), NIGHT("夜だけ"),
    BATTERY_ABOVE("電池残量の下限を指定"), WIFI_ON("Wi-Fi接続中だけ"), CHARGING("充電中だけ")
}

fun ConstraintType.description(param: String): String =
    if (this == ConstraintType.BATTERY_ABOVE) "電池が${param.toIntOrNull() ?: 50}%以上のとき" else label


data class ActionItem(val type: ActionType, val param: String = "")

internal val ActionType.opensScreen: Boolean
    get() = when (this) {
        ActionType.LAUNCH_APP, ActionType.WIFI_PANEL, ActionType.BT_SETTINGS, ActionType.OPEN_URL,
        ActionType.VIDEO_PLAY, ActionType.PLAYLIST_PLAY, ActionType.CAMERA_OPEN, ActionType.SHARE_TEXT,
        ActionType.SMS_COMPOSE -> true
        else -> false
    }

internal val ActionType.needsRunNotification: Boolean
    get() = opensScreen || when (this) {
        ActionType.NOTIFICATION, ActionType.LOCATION_NOTIFY, ActionType.WEATHER_NOTIFY,
        ActionType.AI_ASK, ActionType.COMMAND_RUN, ActionType.JS_RUN -> true
        else -> false
    }

internal const val MEETING_DRAFT_TITLE = "会議（通知から仮登録）"
internal val ActionItem.isMeetingDraft: Boolean
    get() = type == ActionType.CALENDAR_ADD && param == MEETING_DRAFT_TITLE

internal val ActionType.needsActivationConfirmation: Boolean
    get() = this == ActionType.COMMAND_RUN || this == ActionType.JS_RUN || this == ActionType.WEB_REQUEST ||
        this == ActionType.WEATHER_NOTIFY || this == ActionType.WALLPAPER

internal fun List<ActionItem>.moved(from: Int, to: Int): List<ActionItem> =
    toMutableList().apply { add(to, removeAt(from)) }

internal fun configurationError(trigger: TriggerType, param: String, actions: List<ActionItem>): String? =
    triggerError(trigger, param) ?: actionError(actions)

private fun triggerError(trigger: TriggerType, param: String): String? {
    val needsApp = trigger == TriggerType.APP_LAUNCH || trigger == TriggerType.APP_CLOSED ||
        trigger == TriggerType.NOTIFICATION_POSTED
    val point = param.substringAfter("@", "").substringBefore("@").split(",")
    val lat = point.getOrNull(0)?.toDoubleOrNull()
    val lng = point.getOrNull(1)?.toDoubleOrNull()
    return when {
        needsApp && param.substringBefore("|").isBlank() -> "きっかけのアプリを選んでください。"
        (trigger == TriggerType.LOCATION || trigger == TriggerType.SUN_EVENT) &&
            (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) -> "きっかけの場所を設定してください。"
        trigger == TriggerType.TIME && Logic.readTime(param) == null ->
            "時刻を設定してください。"
        trigger == TriggerType.TIME && Logic.timeDaysOf(param)?.isEmpty() == true -> "曜日を1つ以上選んでください。"
        trigger == TriggerType.WIFI_CONNECTED && param.isNotBlank() && Logic.cleanSsid(param) == null ->
            "Wi-Fi名を確認してください。"
        trigger == TriggerType.BATTERY_LOW && param.isNotBlank() &&
            (param.removeSuffix("%").trim().toIntOrNull() ?: -1) !in 0..99 -> "電池残量を選び直してください。"
        trigger == TriggerType.BATTERY_RISES && param.isNotBlank() &&
            (param.removeSuffix("%").trim().toIntOrNull() ?: -1) !in 1..100 -> "電池残量を選び直してください。"
        trigger == TriggerType.NFC && param.isBlank() -> "NFCタグをかざして覚えてください。"
        else -> null
    }
}

private fun actionError(actions: List<ActionItem>): String? =
    when {
        actions.isEmpty() -> "やることを1つ以上追加してください。"
        actions.first().type == ActionType.REPEAT -> "繰り返す動作を先に追加してください。"
        actions.any { it.type == ActionType.LAUNCH_APP && it.param.isBlank() } -> "起動するアプリを選んでください。"
        actions.any { it.type in requiredTextActions && it.param.isBlank() } -> "やることの入力欄を確認してください。"
        actions.any { it.type == ActionType.WEB_REQUEST && it.param.trim().startsWith("http://", ignoreCase = true) } ->
            "Webに送るは https だけ使えます。"
        actions.any { it.type == ActionType.SILENT && it.param.isNotBlank() &&
            (!it.param.matches(Regex("[0-9]{2}:[0-9]{2}")) || Logic.readTime(it.param) == null) } ->
            "マナーモードの終了時刻を選び直してください。"
        else -> null
    }

// 旧版で追加した例は元の名前が手掛かり。編集後は識別子を保持し、名前を変えても対象を確認する。
internal val Macro.targetTemplate: String?
    get() = templateName ?: when {
        trigger == TriggerType.WIFI_CONNECTED && name == "帰宅モード" -> name
        trigger == TriggerType.BLUETOOTH && name == "車の地図" -> name
        else -> null
    }

internal val Macro.needsTargetChoice: Boolean
    get() = (trigger == TriggerType.WIFI_CONNECTED && targetTemplate == "帰宅モード") ||
        (trigger == TriggerType.BLUETOOTH && targetTemplate == "車の地図")

// 旧「読書モード」は専用パラメータがない。明示的な切替指定（toggle）とは区別する。
internal val Macro.isLegacyReadingMode: Boolean
    get() = name == "読書モード" && trigger == TriggerType.APP_LAUNCH &&
        triggerParam == "com.amazon.kindle" && actions == listOf(ActionItem(ActionType.SCREEN_KEEP))

// 予定どおりの時刻・状態で実行した場合に、きっかけと同時には満たせない条件を見つける。
private fun Macro.conditionConflict(): String? = when (constraintType) {
    ConstraintType.WEEKDAY -> if (trigger == TriggerType.TIME &&
        Logic.timeDaysOf(triggerParam)?.none { it in 2..6 } == true)
        "動く曜日がありません。土日と「平日だけ」は重なりません。" else null
    ConstraintType.NIGHT -> if (trigger == TriggerType.TIME &&
        (Logic.readTime(triggerParam)?.hour ?: -1) in 6..20)
        "${triggerParam.substringBefore("@")} は「夜だけ」の時間外です。夜は21時から翌朝6時までです。" else null
    ConstraintType.BATTERY_ABOVE -> {
        val low = triggerParam.removeSuffix("%").trim().toIntOrNull() ?: 20
        val min = constraintParam.toIntOrNull() ?: 50
        when {
            min !in 0..100 -> "電池残量の下限を選び直してください。"
            trigger == TriggerType.BATTERY_LOW && low < min ->
                "電池が${low}%以下になるときは、${min}%以上の条件を満たせません。"
            else -> null
        }
    }
    ConstraintType.CHARGING -> if (trigger == TriggerType.CHARGING_DONE)
        "ケーブルを抜くと「充電中だけ」の条件を満たせません。" else null
    else -> null
}

internal data class ConfigurationIssue(val step: Int, val reason: String) {
    val destination get() = when (step) {
        1 -> "① きっかけ"
        2 -> "② やること"
        else -> "③ 仕上げ"
    }
    val message get() = "$reason 「$destination」で変更してください。"
}

internal fun Macro.configurationIssue(): ConfigurationIssue? {
    triggerError(trigger, triggerParam)?.let { return ConfigurationIssue(1, it) }
    if (needsTargetChoice && triggerParam.isBlank()) {
        val target = if (trigger == TriggerType.WIFI_CONNECTED) "家のWi-Fi名" else "車のBluetooth機器"
        return ConfigurationIssue(1, "${target}を指定するか、「すべて」を選んでください。")
    }
    actionError(actions)?.let { return ConfigurationIssue(2, it) }
    if (trigger != TriggerType.APP_LAUNCH && actions.any { it.type == ActionType.SCREEN_KEEP && it.param == "reading" })
        return ConfigurationIssue(2, "読書中だけ延長するには「アプリを開いたら」を使います。このきっかけでは「延長と復元を切替」を選んでください。")
    return conditionConflict()?.let { ConfigurationIssue(3, it) }
}

internal fun Macro.configurationError(): String? = configurationIssue()?.message

private val requiredTextActions = setOf(
    ActionType.OPEN_URL, ActionType.VIDEO_PLAY, ActionType.PLAYLIST_PLAY, ActionType.WEB_REQUEST,
    ActionType.AI_ASK, ActionType.COMMAND_RUN, ActionType.JS_RUN
)

data class Macro(
    val id: Long,
    val name: String,
    val trigger: TriggerType,
    val triggerParam: String = "",
    val actions: List<ActionItem> = listOf(ActionItem(ActionType.NOTIFICATION)),
    val constraintType: ConstraintType = ConstraintType.NONE,
    val constraintParam: String = "",
    val enabled: Boolean = true,
    val lastRunAt: Long = 0L,
    // 名称を編集しても、未設定の接続先を暗黙に「すべて」にしないための出所。
    val templateName: String? = null,
    val autoNamed: Boolean = false,
    // オフにした直後にオンへ戻しても、実行中だった待ちや古い通知は再開しない。
    val revision: Long = 0
)

internal fun Macro.revised(next: Macro): Macro = next.copy(revision = revision + 1)

object Logic {
    fun readTime(param: String): java.time.LocalTime? {
        val parts = param.substringBefore("@").split(":")
        if (parts.size > 2) return null
        val hour = parts.first().toIntOrNull() ?: return null
        val minute = if (parts.size == 2) parts[1].toIntOrNull() ?: return null else 0
        return if (hour in 0..23 && minute in 0..59) java.time.LocalTime.of(hour, minute) else null
    }

    // テンプレの「場面」ラベル（v2.15.0）：フィードカードの頭に出す、どこで効くかの短い目印（絵文字＋短語）
    fun sceneOf(t: Template): Pair<String, String> = when (t.trigger) {
        TriggerType.TIME -> {
            val hour = t.param.substringBefore(":").toIntOrNull() ?: 12
            when (hour) {
                in 5..10 -> "🌅" to "朝"
                in 11..16 -> "☀️" to "昼"
                in 17..20 -> "🌆" to "夕方"
                else -> "🌙" to "夜"
            }
        }
        TriggerType.SUN_EVENT -> if (t.param.startsWith("sunset")) "🌇" to "日の入り" else "🌅" to "日の出"
        TriggerType.BATTERY_LOW, TriggerType.BATTERY_RISES -> "🔋" to "電池"
        TriggerType.CHARGING_START, TriggerType.CHARGING_DONE -> "🔌" to "充電"
        TriggerType.LOCATION -> "🏠" to "帰宅"
        TriggerType.WIFI_CONNECTED -> "🏠" to "帰宅"
        TriggerType.BLUETOOTH -> "🔷" to "つながったら"
        TriggerType.HEADSET -> "🎧" to "ヘッドホン"
        TriggerType.NFC -> "🚪" to "玄関"
        TriggerType.APP_LAUNCH, TriggerType.APP_CLOSED -> "📱" to "アプリ"
        TriggerType.NOTIFICATION_POSTED -> "✉️" to "連絡"
        TriggerType.DND_STATE -> "🔕" to "集中モード"
        TriggerType.POWER_SAVE -> "🍃" to "省電力"
        TriggerType.AIRPLANE -> "✈️" to "機内モード"
    }

    // 変数タグの展開（上級者向け）：{date} {time} {weekday} {battery} {ai}
    fun expandVars(text: String, date: String, time: String, weekday: String, battery: Int, ai: String = ""): String =
        text.replace("{date}", date).replace("{time}", time).replace("{weekday}", weekday).replace("{battery}", battery.toString()).replace("{ai}", ai)

    // 回答を使う一連の動作を前面に渡す場合は、必要な待ちがすべて済んでからタップを案内する。
    fun aiTapAfter(expanded: List<ActionItem>, index: Int): Int {
        val follow = expanded.indices.drop(index + 1).takeWhile { expanded[it].type != ActionType.AI_ASK }
        val lastUse = follow.lastOrNull {
            val step = expanded[it]
            "{ai}" in step.param && step.type != ActionType.COMMAND_RUN && step.type != ActionType.JS_RUN
        } ?: return index
        val wait = follow.lastOrNull { it < lastUse && expanded[it].type == ActionType.WAIT }
        return if (wait != null) wait + 1 else index
    }

    // 「AIに聞く」と、その回答 {ai} を使う後続の動作（次の「AIに聞く」の手前まで）
    fun aiStepWithFollowUps(expanded: List<ActionItem>, index: Int): List<ActionItem> {
        val ask = expanded.getOrNull(index)?.takeIf { it.type == ActionType.AI_ASK } ?: return emptyList()
        return listOf(ask) + expanded.drop(index + 1)
            .takeWhile { it.type != ActionType.AI_ASK }
            .filter { "{ai}" in it.param && it.type != ActionType.COMMAND_RUN && it.type != ActionType.JS_RUN }
    }

    // 「直前を繰り返す」を実際の並びに展開する（REPEAT 自体は消える。先頭の REPEAT は無効）
    fun expandRepeats(actions: List<ActionItem>): List<ActionItem> {
        val out = mutableListOf<ActionItem>()
        for (a in actions) {
            if (a.type == ActionType.REPEAT) {
                val prev = out.lastOrNull() ?: continue
                // 「3回」は合計3回。元の1回を含めて数える
                val total = when (a.param) { "2回" -> 2; "3回" -> 3; "5回" -> 5; else -> 2 }
                repeat(total - 1) { out.add(prev) }
            } else out.add(a)
        }
        return out
    }

    fun appLabel(param: String, apps: List<AppEntry> = emptyList()): String {
        val pkg = param.substringBefore('|')
        return apps.firstOrNull { it.pkg == pkg }?.label ?: when (pkg) {
            "com.google.android.youtube" -> "YouTube"
            "com.google.android.gm" -> "Gmail"
            "com.google.android.apps.maps" -> "Google マップ"
            "com.amazon.kindle" -> "Kindle"
            "jp.naver.line.android" -> "LINE"
            else -> pkg.ifBlank { "アプリ" }
        }
    }

    // 通知の本文やキーワード、Wi-Fi名、位置情報は自動の名前や一覧に含めない。
    private fun triggerLabel(m: Macro, apps: List<AppEntry>): String {
        val param = m.triggerParam
        return when (m.trigger) {
            TriggerType.TIME -> {
                val days = timeDaysOf(param)
                val active = if (m.constraintType == ConstraintType.WEEKDAY)
                    (days ?: (1..7).toSet()).filterTo(mutableSetOf()) { it in 2..6 } else days
                val schedule = active?.let { daysLabel(it).ifEmpty { "対象曜日なし" } } ?: "毎日"
                "$schedule ${param.substringBefore("@")}".trim()
            }
            TriggerType.SUN_EVENT -> if (param.startsWith("sunrise")) "日の出" else "日の入り"
            TriggerType.APP_LAUNCH, TriggerType.APP_CLOSED, TriggerType.NOTIFICATION_POSTED -> {
                val app = appLabel(param, apps)
                when {
                    m.trigger == TriggerType.APP_LAUNCH -> "${app}を開いたら"
                    m.trigger == TriggerType.APP_CLOSED -> "${app}を閉じたら"
                    else -> "${app}の通知"
                }
            }
            TriggerType.WIFI_CONNECTED, TriggerType.BLUETOOTH -> when {
                param.isBlank() && m.needsTargetChoice -> "${m.trigger.label}（未指定）"
                param.isBlank() || param == "*" -> "${m.trigger.label}（すべて）"
                else -> "${m.trigger.label}（指定のみ）"
            }
            TriggerType.BATTERY_LOW -> "電池が${param.ifBlank { "20%" }}以下に減ったら"
            TriggerType.BATTERY_RISES -> if (param == "100%") "満充電（99～100%）" else "電池が${param.ifBlank { "80%" }}に増えたら"
            TriggerType.LOCATION -> if (param.startsWith("leave")) "場所を離れたら" else "場所に着いたら"
            TriggerType.DND_STATE, TriggerType.POWER_SAVE, TriggerType.AIRPLANE ->
                "${m.trigger.label}が${if (param == "off") "オフ" else "オン"}になったら"
            else -> m.trigger.label
        }
    }

    fun autoName(m: Macro, apps: List<AppEntry> = emptyList()): String {
        val trigger = triggerLabel(m, apps)
        val first = m.actions.firstOrNull() ?: return trigger
        val action = when (first.type) {
            ActionType.LAUNCH_APP -> "${appLabel(first.param, apps)}を起動"
            else -> first.type.label
        }
        return "$trigger → $action" + if (m.actions.size > 1) " など${m.actions.size}件" else ""
    }

    // タイル用の要約。音や設定変更も動詞で示し、通知の文面は出さない。
    fun tileSummary(m: Macro): String {
        val (triggerPart, actionPart) = tileSummaryParts(m)
        return if (actionPart == null) triggerPart else "$triggerPart → $actionPart"
    }

    // タイルのチップ表示用に、きっかけ側と動作側を分けて返す。動作が無ければ actionPart は null
    // 文面（通知の中身など）は出さない。待ちは「5分後に声」のように、次に何が起きるかを書く
    fun tileSummaryParts(m: Macro, apps: List<AppEntry> = emptyList(), copyFromNotification: Boolean = false): Pair<String, String?> =
        triggerLabel(m, apps) to if (m.isLegacyReadingMode) "消灯時間を延長" else tileActionPhrase(m.actions) { item ->
            when {
                item.type == ActionType.CLIPBOARD_COPY && copyFromNotification -> "通知からコピー"
                item.type == ActionType.LAUNCH_APP -> "通知から${appLabel(item.param, apps)}を開く"
                item.isMeetingDraft -> "通知から予定を確認"
                else -> shortAction(item)
            }
        }

    // タイルに出す動作の一言。最初が「少し待つ」なら、待ったあとに何が起きるかを先に見せる
    fun tileActionPhrase(actions: List<ActionItem>, labelOf: (ActionItem) -> String = ::shortAction): String? {
        if (actions.isEmpty()) return null
        val first = actions.first()
        val lead = if (first.type == ActionType.WAIT) {
            val after = actions.getOrNull(1)
            val whenText = first.param.ifBlank { "少し" }
            if (after == null) "${whenText}待つ" else "${whenText}後に${labelOf(after)}"
        } else labelOf(first)
        val consumed = if (first.type == ActionType.WAIT && actions.size > 1) 2 else 1
        val shown = actions.drop(consumed).take(2)
        val label = (listOf(lead) + shown.map(labelOf)).joinToString("・")
        val extra = actions.size - consumed - shown.size
        return if (extra > 0) "$label、ほか${extra}つ" else label
    }

    fun shortAction(item: ActionItem): String = when (item.type) {
        ActionType.NOTIFICATION -> "通知"
        ActionType.SPEAK -> "声"
        ActionType.RING -> "音"
        ActionType.VIBRATE -> "振動"
        ActionType.SILENT -> if (item.param.isBlank()) "着信音を消す" else "着信音を消す（${item.param}に戻す）"
        ActionType.SILENT_OFF -> "マナー解除"
        ActionType.DND_ON -> "おやすみ"
        ActionType.DND_OFF -> "おやすみ解除"
        ActionType.BRIGHTNESS_DOWN -> "画面を暗く"
        ActionType.BRIGHTNESS_UP -> "明るさを戻す"
        ActionType.VOLUME_UP -> "音量を上げる"
        ActionType.VOLUME_DOWN -> "音量を下げる"
        ActionType.MUSIC_PLAY, ActionType.MEDIA_PLAY_PAUSE -> "音楽"
        ActionType.FLASHLIGHT -> if (item.param == "on") "ライトを点灯" else "ライト切替"
        ActionType.SCREEN_KEEP -> if (item.param == "reading") "消灯時間を延長" else "消灯時間の切替"
        ActionType.CALENDAR_ADD -> if (item.isMeetingDraft) "予定を確認" else item.type.label
        ActionType.LAUNCH_APP -> "アプリを開く"
        ActionType.WAIT -> "待つ"
        else -> item.type.label
    }

    fun summary(m: Macro): String {
        val t = when {
            m.trigger == TriggerType.SUN_EVENT -> if (m.triggerParam.startsWith("sunrise")) "日の出" else "日の入り"
            m.trigger == TriggerType.LOCATION -> {
                val parts = m.triggerParam.split("@")
                val name = parts.getOrNull(2)?.ifBlank { "場所" } ?: "場所"
                if (parts.getOrNull(0) == "leave") "${name}を離れたら" else "${name}に着いたら"
            }
            m.trigger == TriggerType.NOTIFICATION_POSTED && m.triggerParam.isNotBlank() -> "${m.trigger.label}（${m.triggerParam.substringBefore("|").substringAfterLast('.')}）"
            m.trigger == TriggerType.APP_LAUNCH && m.triggerParam.isNotBlank() -> "${m.trigger.label}（${m.triggerParam.substringAfterLast('.')}）"
            m.trigger == TriggerType.APP_CLOSED && m.triggerParam.isNotBlank() -> "${m.trigger.label}（${m.triggerParam.substringAfterLast('.')}）"
            m.trigger == TriggerType.TIME && m.triggerParam.isNotBlank() -> {
                val days = timeDaysOf(m.triggerParam)
                val base = "${m.trigger.label}（${m.triggerParam.substringBefore("@")}）"
                if (days == null) base else "$base・${daysLabel(days)}"
            }
            (m.trigger == TriggerType.DND_STATE || m.trigger == TriggerType.POWER_SAVE || m.trigger == TriggerType.AIRPLANE) -> "${m.trigger.label}（${if (m.triggerParam == "off") "OFF" else "ON"}）"
            m.trigger == TriggerType.BLUETOOTH || m.trigger == TriggerType.WIFI_CONNECTED && m.triggerParam == "*" ->
                triggerLabel(m, emptyList())
            m.triggerParam.isNotBlank() && m.trigger != TriggerType.BLUETOOTH -> "${m.trigger.label}（${m.triggerParam}）"
            else -> m.trigger.label
        }
        val a = m.actions.joinToString("＋") { item ->
            when {
                item.isMeetingDraft -> "予定の日時と保存先を確認して登録"
                item.type == ActionType.SILENT && item.param.isNotBlank() -> "マナーモード（${item.param}に戻す）"
                item.type == ActionType.FLASHLIGHT || item.type == ActionType.SCREEN_KEEP -> shortAction(item)
                item.type == ActionType.LAUNCH_APP && item.param.isNotBlank() -> "${item.type.label}（${item.param.substringAfterLast('.')}）"
                (item.type == ActionType.NOTIFICATION || item.type == ActionType.SPEAK || item.type == ActionType.OPEN_URL || item.type == ActionType.SHARE_TEXT || item.type == ActionType.SMS_COMPOSE || item.type == ActionType.CALENDAR_ADD || item.type == ActionType.MEMO_SAVE || item.type == ActionType.CLIPBOARD_COPY || item.type == ActionType.WALLPAPER || item.type == ActionType.WAIT || item.type == ActionType.WEB_REQUEST || item.type == ActionType.REPEAT || item.type == ActionType.AI_ASK || item.type == ActionType.VIDEO_PLAY || item.type == ActionType.PLAYLIST_PLAY || item.type == ActionType.WIDGET_SET) && item.param.isNotBlank() -> "${item.type.label}（${item.param}）"
                else -> item.type.label
            }
        }
        val c = if (m.constraintType != ConstraintType.NONE) " / ${m.constraintType.description(m.constraintParam)}" else ""
        return "$t → $a$c"
    }

    // 時刻パラメータ "HH:mm@23456" の曜日集合（Calendar.DAY_OF_WEEK の数字）。@なしは null（毎日）
    fun timeDaysOf(param: String): Set<Int>? {
        if (!param.contains("@")) return null
        val ds = param.substringAfter("@").mapNotNull { it.digitToIntOrNull() }.filter { it in 1..7 }.toSet()
        return if (ds.size == 7) null else ds
    }

    fun daysLabel(days: Set<Int>): String {
        if (days == setOf(2, 3, 4, 5, 6)) return "平日"
        if (days == setOf(1, 7)) return "土日"
        val names = mapOf(1 to "日", 2 to "月", 3 to "火", 4 to "水", 5 to "木", 6 to "金", 7 to "土")
        return days.sorted().joinToString("") { names[it] ?: "" }
    }

    // 100%指定は、99%で止まる端末でも満充電として越えたことにする。100%ちょうども越えたことにする
    fun batteryRisen(prev: Int, now: Int, threshold: Int): Boolean {
        if (threshold >= 100) return (prev < 99 && now >= 99) || (prev < 100 && now >= 100)
        return prev < threshold && now >= threshold
    }

    fun adjustedVolume(current: Int, max: Int, up: Boolean): Int {
        val step = (max / 15).coerceAtLeast(1)
        return if (up) (current + step).coerceAtMost(max) else (current - step).coerceAtLeast(0)
    }

    fun restoredBrightness(saved: Int): Int = saved.takeIf { it in 0..255 } ?: 140

    // 空の指定は従来の全対象。「すべて」を選ぶと * 。読めない名前は全対象にしない。
    fun wifiNameMatches(wanted: String, actual: String?): Boolean {
        if (wanted.isBlank() || wanted == "*") return true
        val name = cleanSsid(wanted) ?: return false
        val now = cleanSsid(actual) ?: return false
        return name.equals(now, ignoreCase = true)
    }

    // 端末が返すSSIDを名前に直す。許可が足りないと "<unknown ssid>" に伏せられるので、そのときは null
    fun cleanSsid(raw: String?): String? {
        val name = raw?.trim()?.removeSurrounding("\"")?.trim() ?: return null
        if (name.isEmpty() || name.equals("<unknown ssid>", ignoreCase = true)) return null
        return name
    }

    // 名前を指定した Wi-Fi きっかけ。SSID を読むので、位置情報の許可（裏では「常に許可」）が要る
    fun needsWifiName(m: Macro): Boolean = m.trigger == TriggerType.WIFI_CONNECTED &&
        m.triggerParam.isNotBlank() && m.triggerParam != "*"

    // USB か AC のビットが立っているときだけ、ケーブルを抜いたことにする。ワイヤレスだけでは動かさない
    fun cableUnplugged(pluggedBits: Int): Boolean = pluggedBits and (1 or 2) != 0

    // 空の指定はどのタグでも、にはしない。覚えた識別子と一致したときだけ
    fun nfcMatches(wanted: String, tagId: String): Boolean {
        val id = wanted.trim()
        if (id.isEmpty() || tagId.isBlank()) return false
        return id.equals(tagId.trim(), ignoreCase = true)
    }

    fun visibleApps(apps: List<AppEntry>, query: String): List<AppEntry> {
        val q = query.trim()
        return if (q.isEmpty()) apps.take(200)
        else apps.filter { it.label.contains(q, ignoreCase = true) || it.pkg.contains(q, ignoreCase = true) }
    }

    // 日の出・日の入りの時刻（その日の0時からの分数、現地時間）。NOAA近似式。計算できない場合は -1
    fun sunEventMinutes(lat: Double, lng: Double, dayOfYear: Int, tzOffsetMinutes: Int, sunrise: Boolean): Int {
        val rad = Math.PI / 180.0
        val lngHour = lng / 15.0
        val t = dayOfYear + ((if (sunrise) 6.0 else 18.0) - lngHour) / 24.0
        val m = 0.9856 * t - 3.289
        var l = m + 1.916 * Math.sin(m * rad) + 0.020 * Math.sin(2 * m * rad) + 282.634
        l = ((l % 360.0) + 360.0) % 360.0
        var ra = Math.atan(0.91764 * Math.tan(l * rad)) / rad
        ra = ((ra % 360.0) + 360.0) % 360.0
        ra += Math.floor(l / 90.0) * 90.0 - Math.floor(ra / 90.0) * 90.0
        ra /= 15.0
        val sinDec = 0.39782 * Math.sin(l * rad)
        val cosDec = Math.cos(Math.asin(sinDec))
        val cosH = (Math.cos(90.833 * rad) - sinDec * Math.sin(lat * rad)) / (cosDec * Math.cos(lat * rad))
        if (cosH > 1.0 || cosH < -1.0) return -1
        var h = if (sunrise) 360.0 - Math.acos(cosH) / rad else Math.acos(cosH) / rad
        h /= 15.0
        val tt = h + ra - 0.06571 * t - 6.622
        val ut = ((tt - lngHour) % 24.0 + 24.0) % 24.0
        return ((Math.round(ut * 60.0).toInt() + tzOffsetMinutes) % 1440 + 1440) % 1440
    }

    // 少し待つ、の長さ。空欄は作る画面の初期表示（30秒）と同じ。不明な値も30秒に落とす
    fun waitSeconds(param: String): Long = when (param) {
        "10秒" -> 10L
        "30秒" -> 30L
        "1分" -> 60L
        "5分" -> 300L
        "20分" -> 20L * 60
        else -> 30L
    }

    // 9分の実行枠に収まらない待ちは、その場で眠らずアラームで続きを起こす
    fun waitUsesAlarm(param: String): Boolean = waitSeconds(param) > 8 * 60

    // 場所きっかけの半径（m）。ジオフェンスと位置更新の確認で同じ値を使う
    const val PLACE_RADIUS_M = 200f

    // "arrive@35.6,139.7" / "leave@35.6,139.7@名前" から地点を読む。壊れていれば null
    fun placePoint(param: String): Pair<Double, Double>? {
        val coordinates = param.substringAfter("@", "").substringBefore("@").split(",")
        val lat = coordinates.getOrNull(0)?.trim()?.toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: return null
        val lng = coordinates.getOrNull(1)?.trim()?.toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return null
        return lat to lng
    }

    // 内外の記録とジオフェンスの識別子に使う鍵。場所を変えたら別の鍵になる
    fun placeKey(id: Long, param: String): String = "$id:${param.hashCode()}"

    // 位置の誤差を含めて内外を決める。どちらとも言えない時は前回の判定を保つ（前回も無ければ null）
    fun placeInside(distance: Float, accuracy: Float, before: Boolean?, radius: Float = PLACE_RADIUS_M): Boolean? = when {
        distance + accuracy <= radius -> true
        distance - accuracy > radius -> false
        else -> before
    }

    // 内外が変わり、その向きが「着いたら／離れたら」に合う時だけ動かす。
    // 位置の見張りを始めた直後の最初の観測（前回不明）は、そこにいただけなので動かさない。
    // ジオフェンスの出入りの知らせは、端末が実際の出入りを見たものなので前回不明でも動かす
    fun placeFires(before: Boolean?, inside: Boolean, leave: Boolean, confirmedTransition: Boolean = false): Boolean {
        if (before == inside) return false
        if (before == null && !confirmedTransition) return false
        return leave != inside
    }

    fun parsePlaceState(raw: String): Map<String, Boolean> = raw.split(",")
        .filter { "=" in it }
        .associate { it.substringBefore("=") to (it.substringAfter("=") == "1") }

    fun formatPlaceState(state: Map<String, Boolean>): String =
        state.entries.joinToString(",") { "${it.key}=${if (it.value) 1 else 0}" }

    // 位置更新の間隔。ジオフェンスが端末側で出入りを見張れる時は、取りこぼしの確認用に間をあけて電池を守る。
    // 見張れない端末（Google Play 開発者サービスなし）では、位置更新だけが頼りなので間を詰める
    fun placeUpdateIntervalMs(fencesAvailable: Boolean): Long = if (fencesAvailable) 15 * 60_000L else 5 * 60_000L
    fun placeUpdateDistanceM(fencesAvailable: Boolean): Float = if (fencesAvailable) 100f else 50f

    // 裏でその場の位置を1回測るときに同時に頼む測位元。低電力の測位（fused か network）と GPS を両方使い、
    // 先に返ってきた方を採る。低電力側だけだと、Wi-Fi・基地局で測れない場所や Doze 中は時間切れになる
    fun probeProviders(enabled: List<String>): List<String> =
        listOfNotNull(listOf("fused", "network").firstOrNull { it in enabled }, "gps".takeIf { it in enabled })

    fun constraintOk(type: ConstraintType, dayOfWeek: Int, hour: Int): Boolean = when (type) {
        ConstraintType.NONE -> true
        ConstraintType.WEEKDAY -> dayOfWeek in 2..6
        ConstraintType.NIGHT -> hour >= 21 || hour < 6
        // 電池・ネット・充電の条件は端末状態が要るので Engine 側で判定する（ここでは通す）
        ConstraintType.BATTERY_ABOVE, ConstraintType.WIFI_ON, ConstraintType.CHARGING -> true
    }

    fun batteryCrossed(prev: Int, now: Int, threshold: Int): Boolean = prev > threshold && now <= threshold

    fun wifiConnectedEdge(prev: Boolean, now: Boolean): Boolean = !prev && now
}

// テンプレの「場面」タグ（v2.14.0）。その日の予定の顔に合わせて、フィードの上に出す候補を選ぶためだけに使う
enum class Situation { QUICK, DEEP, OUTING, TOGETHER }

data class Template(val title: String, val macroName: String, val trigger: TriggerType, val param: String, val actions: List<ActionItem>, val constraintType: ConstraintType = ConstraintType.NONE, val note: String = "", val badge: String = "", val situations: Set<Situation> = emptySet(), val benefit: String = "")

// 「今日の顔」：その日の予定（外にある理由）から決まる、フィードの出し分けの軸（v2.14.0）
enum class DayFace { BUSY, OPEN, EVENING, TOGETHER }

// カレンダーから読む予定の最小情報（時刻と参加者の有無だけ。タイトル等の本文は読まない）
data class DayEventSpan(val start: Long, val end: Long, val hasAttendees: Boolean)

// 今日の顔の判定と、おすすめ選び（純粋関数。予定の読み取りは Engine 側）
object DayLogic {
    // 顔の優先順：誰かと一緒 ＞ 予定が多め ＞ 夜に予定 ＞ 空きが多め
    fun faceFor(
        events: List<DayEventSpan>,
        dayStart: Long,
        dayEnd: Long = dayStart + 24 * 60 * 60_000L,
        eveningStart: Long = dayStart + 18 * 60 * 60_000L
    ): DayFace {
        val today = events.filter { it.start < dayEnd && it.end > dayStart }
        if (today.any { it.hasAttendees }) return DayFace.TOGETHER
        val busyMin = today.sumOf { (minOf(it.end, dayEnd) - maxOf(it.start, dayStart)).coerceAtLeast(0L) } / 60_000L
        if (today.size >= 3 || busyMin >= 240) return DayFace.BUSY
        if (today.any { it.start >= eveningStart }) return DayFace.EVENING
        return DayFace.OPEN
    }

    // カレンダーが読めない時の顔（曜日と時間帯だけから。静かに効く範囲で）
    fun fallbackFace(weekday: Int, hour: Int): DayFace = when {
        weekday == java.util.Calendar.SATURDAY || weekday == java.util.Calendar.SUNDAY -> DayFace.OPEN
        hour >= 17 -> DayFace.EVENING
        else -> DayFace.BUSY
    }

    fun situationFor(face: DayFace): Situation = when (face) {
        DayFace.BUSY -> Situation.QUICK
        DayFace.OPEN -> Situation.DEEP
        DayFace.EVENING -> Situation.OUTING
        DayFace.TOGETHER -> Situation.TOGETHER
    }

    // おすすめは最大3件。追加済みのテンプレは出さない
    fun recommendedFor(face: DayFace, addedNames: Set<String>): List<Template> {
        val sit = situationFor(face)
        return Templates.filter { sit in it.situations && it.macroName !in addedNames }.take(3)
    }

    // ストリップの文面は事実だけを静かに書く（盛らない）。fromCalendar=false は曜日・時間帯から選んだ場合
    fun stripText(face: DayFace, fromCalendar: Boolean): String = when {
        !fromCalendar -> "今日のおすすめを上に置いたよ（曜日と時間帯から選んだよ）"
        face == DayFace.BUSY -> "今日は予定が多めの日。手早く置けるおすすめを上に置いたよ"
        face == DayFace.OPEN -> "端末のカレンダーでは予定が少なめ。じっくり系のおすすめを上に置いたよ"
        face == DayFace.EVENING -> "今日は夜に予定がある日。出入りのおすすめを上に置いたよ"
        else -> "今日は誰かと一緒の予定がある日。連絡に効くおすすめを上に置いたよ"
    }
}

// 出所が保存されていない旧版では、同名・同じきっかけ・同じ先頭動作の例だけを照合する。
internal fun Macro.fromTemplate(t: Template): Boolean = if (templateName != null) templateName == t.macroName
    else name == t.macroName && trigger == t.trigger && actions.firstOrNull()?.type == t.actions.firstOrNull()?.type

internal val Template.needsPersonalization: Boolean
    get() = when (trigger) {
        TriggerType.LOCATION, TriggerType.SUN_EVENT -> "@" !in param
        TriggerType.WIFI_CONNECTED -> macroName == "帰宅モード" && param.isBlank()
        TriggerType.BLUETOOTH -> macroName == "車の地図" && param.isBlank()
        TriggerType.NFC -> param.isBlank()
        else -> false
    }

val Templates = listOf(
    Template("動画の休憩リマインダー", "見すぎストッパー", TriggerType.APP_LAUNCH, "com.google.android.youtube", listOf(ActionItem(ActionType.WAIT, "5分"), ActionItem(ActionType.VIBRATE), ActionItem(ActionType.SPEAK, "そろそろ休憩しよ。目を休めてね")), ConstraintType.NONE, "YouTubeを開いたあと、5分待って振動と声でひと休みを促します。", badge = "イチオシ", situations = setOf(Situation.QUICK), benefit = "YouTubeを開いたあと、休憩の合図が届く"),
    Template("充電100%で声でお知らせ", "充電完了のお知らせ", TriggerType.BATTERY_RISES, "100%", listOf(ActionItem(ActionType.RING), ActionItem(ActionType.SPEAK, "充電が終わったよ。ケーブルを抜いてね")), ConstraintType.NONE, "挿しっぱなし防止。99%で止まる端末でも、満充電として声で呼ばれる。", situations = setOf(Situation.QUICK), benefit = "電池が99〜100%になると声でお知らせ"),
    Template("22時に静かに", "夜の静かモード", TriggerType.TIME, "22:00", listOf(ActionItem(ActionType.SILENT, "07:00")), ConstraintType.NONE, "毎晩22時に着信をサイレントにし、朝7時に元の着信モードに戻します。画面の明るさは変えません。", situations = setOf(Situation.QUICK), benefit = "22時から朝7時まで、着信音を消す"),
    Template("朝の準備", "朝のお知らせ", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.VOLUME_UP), ActionItem(ActionType.NOTIFICATION)), ConstraintType.WEEKDAY, "平日の朝7時にメディア音量を上げて通知。着信音の設定は変えません。", situations = setOf(Situation.OUTING), benefit = "平日の朝、メディア音量を上げて通知"),
    Template("電池を節約", "電池節約", TriggerType.BATTERY_LOW, "20%", listOf(ActionItem(ActionType.BRIGHTNESS_DOWN), ActionItem(ActionType.NOTIFICATION)), ConstraintType.NONE, "20%以下になったら明るさを下げて通知します。", situations = setOf(Situation.QUICK), benefit = "電池が少ないと、画面を暗くして知らせる"),
    Template("充電お知らせ", "充電お知らせ", TriggerType.CHARGING_START, "", listOf(ActionItem(ActionType.NOTIFICATION)), ConstraintType.NONE, "充電のはじまりを、通知で確認できる。", situations = setOf(Situation.QUICK), benefit = "充電が始まったか、通知で分かる"),
    Template("ケーブルを抜いたら声で知らせる", "充電のお知らせ", TriggerType.CHARGING_DONE, "", listOf(ActionItem(ActionType.SPEAK), ActionItem(ActionType.NOTIFICATION)), ConstraintType.NONE, "抜いた瞬間に、声と通知でお知らせ。", situations = setOf(Situation.QUICK), benefit = "ケーブルを抜いたら、声で分かる"),
    Template("ヘッドホンで音楽", "ヘッドホンで音楽", TriggerType.HEADSET, "", listOf(ActionItem(ActionType.MUSIC_PLAY)), ConstraintType.NONE, "再生できる音楽アプリがある場合に、再生を始めます。", situations = setOf(Situation.OUTING), benefit = "つないだら、すぐ音楽が流れる"),
    Template("朝の支度アシスト", "朝の支度アシスト", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.WEATHER_NOTIFY), ActionItem(ActionType.SPEAK, "おはよう。今日の天気、通知に出したよ")), ConstraintType.WEEKDAY, "起きたら天気が届く。傘の判断を、家の中で済ませられる。", situations = setOf(Situation.OUTING), benefit = "起きたら、今日の天気が届いている"),
    Template("AIに聞く朝のひとこと", "朝のAIアドバイス", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.AI_ASK, "今日の天気に合う服装を、一言で教えて"), ActionItem(ActionType.SPEAK, "{ai}")), ConstraintType.WEEKDAY, "AIの答えを、そのまま声で読み上げ。朝の服装選びを肩代わり。", situations = setOf(Situation.OUTING), benefit = "朝、服装の答えが声で届く"),
    Template("帰宅モード", "帰宅モード", TriggerType.WIFI_CONNECTED, "", listOf(ActionItem(ActionType.BRIGHTNESS_UP), ActionItem(ActionType.VOLUME_UP), ActionItem(ActionType.NOTIFICATION)), ConstraintType.NONE, "家のWi-Fi名を決めてからオンにします。このアプリで下げた明るさを戻し、メディア音量を上げて通知します。", situations = setOf(Situation.OUTING), benefit = "家のWi-Fiにつないだら、メディア音量を上げる"),
    Template("Bluetoothで音楽スタート", "Bluetoothで音楽", TriggerType.BLUETOOTH, "", listOf(ActionItem(ActionType.MUSIC_PLAY)), ConstraintType.NONE, "車やスピーカーがつながった瞬間、音楽が勝手に流れ出す。", situations = setOf(Situation.OUTING), benefit = "つながった瞬間、音楽が流れ出す"),
    Template("LINEが来たら声でお知らせ", "LINEの声お知らせ", TriggerType.NOTIFICATION_POSTED, "jp.naver.line.android|", listOf(ActionItem(ActionType.SPEAK, "LINEが来たよ")), ConstraintType.NONE, "大事な連絡を、画面を見なくても気づける。相手はあとから編集で変えられる。", situations = setOf(Situation.TOGETHER), benefit = "LINEが来たら、画面を見なくても分かる"),
    Template("おやすみモードと連動", "おやすみ連動", TriggerType.DND_STATE, "on", listOf(ActionItem(ActionType.BRIGHTNESS_DOWN), ActionItem(ActionType.WIDGET_SET, "🌙 おやすみ中")), ConstraintType.NONE, "集中モードにしたら、画面もホーム画面も夜仕様に切り替わる。", situations = setOf(Situation.QUICK), benefit = "集中モードにしたら、画面も夜仕様になる"),
    Template("着陸したら現地の天気", "着陸したら天気", TriggerType.AIRPLANE, "off", listOf(ActionItem(ActionType.WEATHER_NOTIFY)), ConstraintType.NONE, "機内モードを切った瞬間、着いた場所の天気が届く。旅行の最初の一手が決まる。", situations = setOf(Situation.OUTING), benefit = "着いた瞬間、現地の天気が届く"),
    Template("音楽で起きる朝", "音楽で起きる朝", TriggerType.TIME, "07:30", listOf(ActionItem(ActionType.MUSIC_PLAY), ActionItem(ActionType.VOLUME_UP)), ConstraintType.WEEKDAY, "アラーム音より、好きな音楽で起きる方が気持ちいい。", situations = setOf(Situation.OUTING), benefit = "好きな音楽で、朝が始まる"),
    Template("YouTubeを閉じたら一息", "見終わりの合図", TriggerType.APP_CLOSED, "com.google.android.youtube", listOf(ActionItem(ActionType.SPEAK, "おつかれさま。目を休めてね")), ConstraintType.NONE, "見終わったあとの区切りを、スマホが作ってくれる。", situations = setOf(Situation.QUICK), benefit = "見終わったら、区切りの声がかかる"),
    Template("夕方の天気チェック", "夕方の天気チェック", TriggerType.TIME, "18:00", listOf(ActionItem(ActionType.WEATHER_NOTIFY)), ConstraintType.NONE, "18時に現在地付近の天気を通知します。", situations = setOf(Situation.DEEP), benefit = "夕方、今の天気を確認できる"),
    Template("日の入りに夜モード", "日の入りに夜モード", TriggerType.SUN_EVENT, "sunset", listOf(ActionItem(ActionType.BRIGHTNESS_DOWN), ActionItem(ActionType.SILENT)), ConstraintType.NONE, "太陽に合わせて動く。編集で自分の場所を決めてからオンにしてね。", situations = setOf(Situation.OUTING), benefit = "日が沈んだら、スマホも夜仕様になる"),
    Template("日の出に朝モード", "日の出に朝モード", TriggerType.SUN_EVENT, "sunrise", listOf(ActionItem(ActionType.BRIGHTNESS_UP), ActionItem(ActionType.SILENT_OFF)), ConstraintType.NONE, "夜が明けたら、スマホも朝仕様に。編集で自分の場所を決めてからオンにしてね。", situations = setOf(Situation.OUTING), benefit = "夜が明けたら、スマホも朝仕様になる"),
    Template("家の近くに着いたら", "帰宅の合図", TriggerType.LOCATION, "arrive", listOf(ActionItem(ActionType.NOTIFICATION, "家の近くに着いたよ")), ConstraintType.NONE, "場所でも発火できる。編集で自宅を決めてからオンにすると、帰宅の合図になる。", situations = setOf(Situation.OUTING), benefit = "家の近くに着いたら、合図が届く"),
    Template("毎晩の電池ログ", "電池ログ", TriggerType.TIME, "23:00", listOf(ActionItem(ActionType.MEMO_SAVE, "今日の電池は{battery}%")), ConstraintType.NONE, "毎晩の電池残量がメモに自動で溜まる。減り方のクセが見えてくる。", situations = setOf(Situation.DEEP), benefit = "毎晩の電池が、メモに溜まっていく"),
    Template("AIに夕飯を聞く", "AIの夕飯提案", TriggerType.TIME, "17:00", listOf(ActionItem(ActionType.AI_ASK, "卵とキャベツがある。夕飯のおかずを1つ提案して"), ActionItem(ActionType.SPEAK, "{ai}")), ConstraintType.NONE, "献立の悩みを、AIに丸投げ。答えは声で読み上げてくれる。", situations = setOf(Situation.DEEP), benefit = "夕飯の献立を、考えなくて済む"),
    Template("AIに今日の運勢", "AI運勢", TriggerType.TIME, "08:00", listOf(ActionItem(ActionType.AI_ASK, "今日の運勢を一言で占って"), ActionItem(ActionType.SPEAK, "{ai}")), ConstraintType.NONE, "毎朝、AIの占いが声で届く。いい日も悪い日も、まず笑える。", situations = setOf(Situation.DEEP), benefit = "毎朝、運勢が声で届いて笑える"),
    Template("お昼のサイコロ", "サイコロ", TriggerType.TIME, "12:00", listOf(ActionItem(ActionType.JS_RUN, "Math.floor(Math.random()*6)+1")), ConstraintType.NONE, "実はJavaScriptも動く。結果は通知で届く、お昼の暇つぶし。", situations = setOf(Situation.DEEP), benefit = "お昼に、サイコロの結果が届く"),
    Template("請求書メールは強めに", "請求書アラート", TriggerType.NOTIFICATION_POSTED, "com.google.android.gm|請求", listOf(ActionItem(ActionType.VIBRATE), ActionItem(ActionType.REPEAT, "3回"), ActionItem(ActionType.SPEAK, "請求書のメールが来たよ")), ConstraintType.NONE, "キーワードで絞って、バイブ3連打＋声。大事なメールだけ強めに知らせる。", situations = setOf(Situation.QUICK), benefit = "大事なメールだけ、強めに気づける"),
    Template("Kindleを開いたら画面を消さない", "読書モード", TriggerType.APP_LAUNCH, "com.amazon.kindle", listOf(ActionItem(ActionType.SCREEN_KEEP, "reading")), ConstraintType.NONE, "Kindleを開くと自動消灯までの時間を延ばし、別のアプリに移ると元に戻します。見守りが必要です。", situations = setOf(Situation.DEEP), benefit = "Kindleで読書中、画面の点灯を延長"),
    Template("ベッドで画面を固定", "ベッドモード", TriggerType.TIME, "22:30", listOf(ActionItem(ActionType.ROTATE_OFF)), ConstraintType.NONE, "寝転んで見ても、画面がクルクル回らなくなる。", situations = setOf(Situation.QUICK), benefit = "寝転んで見ても、画面が回らなくなる"),
    Template("夜は壁紙も夜色に", "夜の壁紙", TriggerType.TIME, "23:00", listOf(ActionItem(ActionType.WALLPAPER, "黒")), ConstraintType.NONE, "壁紙まで自動で夜仕様。色は黒・白・ピンク・水色・紫・オレンジから編集で選べる。", situations = setOf(Situation.QUICK), benefit = "夜は、壁紙まで暗くなる"),
    Template("朝イチに集中タイム", "集中タイム登録", TriggerType.TIME, "09:00", listOf(ActionItem(ActionType.CALENDAR_ADD, "集中タイム")), ConstraintType.WEEKDAY, "その日の予定に「今から1時間の集中タイム」が自動で入る。", situations = setOf(Situation.DEEP), benefit = "朝、予定に集中タイムが入っている"),
    Template("LINEのお礼文を通知からコピー", "お礼文コピー", TriggerType.APP_LAUNCH, "jp.naver.line.android", listOf(ActionItem(ActionType.CLIPBOARD_COPY, "ありがとうございます！助かりました")), ConstraintType.NONE, "Android 10以降は通知をタップしてコピーします。以前のAndroidと手動実行では直接コピーします。", situations = setOf(Situation.TOGETHER), benefit = "LINEを開いたら、お礼文をすぐコピーできる"),
    // v2.9.0 追加分（便利・面白い・すごい を20件）
    Template("玄関タグで帰宅セット", "帰宅セット", TriggerType.NFC, "", listOf(ActionItem(ActionType.BRIGHTNESS_UP), ActionItem(ActionType.SILENT_OFF), ActionItem(ActionType.NOTIFICATION, "おかえり。明るさと音を戻したよ")), ConstraintType.NONE, "このアプリを開いて玄関のNFCタグにかざします。", situations = setOf(Situation.OUTING), benefit = "きっかけを開いて玄関のタグにかざす"),
    Template("省電力になったら節電モード", "省電力で節電", TriggerType.POWER_SAVE, "on", listOf(ActionItem(ActionType.BRIGHTNESS_DOWN), ActionItem(ActionType.NOTIFICATION, "省電力モードになったので、明るさも下げたよ")), ConstraintType.NONE, "端末の省電力に、画面の明るさまで連動させる。", situations = setOf(Situation.QUICK), benefit = "省電力になったら、明るさも下がる"),
    Template("省電力が終わったら明るさ戻す", "省電力から復帰", TriggerType.POWER_SAVE, "off", listOf(ActionItem(ActionType.BRIGHTNESS_UP)), ConstraintType.NONE, "省電力が解けたら、明るさも自動で元どおり。戻し忘れがなくなる。", situations = setOf(Situation.QUICK), benefit = "省電力が終わったら、明るさも戻る"),
    Template("機内モードで読書の準備", "機内の読書準備", TriggerType.AIRPLANE, "on", listOf(ActionItem(ActionType.SCREEN_KEEP), ActionItem(ActionType.BRIGHTNESS_DOWN)), ConstraintType.NONE, "機内モードにしたら、画面は消えず明るさは控えめ。飛行機の中の読書仕様。", situations = setOf(Situation.DEEP), benefit = "機内モードにしたら、読書仕様になる"),
    Template("集中が終わったらおつかれさま", "集中おわり", TriggerType.DND_STATE, "off", listOf(ActionItem(ActionType.SPEAK, "おつかれさま。集中タイム、終わりだよ"), ActionItem(ActionType.WIDGET_SET, "おつかれさま ☕")), ConstraintType.NONE, "集中モードを切った瞬間、ねぎらいの声とホーム画面のひとこと。", situations = setOf(Situation.QUICK), benefit = "集中が終わったら、ねぎらいの声がかかる"),
    Template("充電が半分でメモ", "充電メモ", TriggerType.BATTERY_RISES, "50%", listOf(ActionItem(ActionType.MEMO_SAVE, "{time} 電池{battery}%")), ConstraintType.NONE, "充電の進み具合がメモに残る。あとで見ると、充電のクセが分かる。", situations = setOf(Situation.DEEP), benefit = "充電の進み具合が、メモに残る"),
    Template("お昼の姿勢リセット", "姿勢リセット", TriggerType.TIME, "12:15", listOf(ActionItem(ActionType.VIBRATE), ActionItem(ActionType.SPEAK, "背筋を伸ばして、深呼吸しよ")), ConstraintType.WEEKDAY, "平日のお昼、バイブと声で姿勢をリセット。午後の縮こまり防止。", situations = setOf(Situation.QUICK), benefit = "お昼、姿勢をリセットする声がかかる"),
    Template("地図を開いたら現在地", "地図で現在地", TriggerType.APP_LAUNCH, "com.google.android.apps.maps", listOf(ActionItem(ActionType.LOCATION_NOTIFY)), ConstraintType.NONE, "マップを開いたら、今いる場所が通知にも出る。待ち合わせの共有が速くなる。", situations = setOf(Situation.OUTING, Situation.TOGETHER), benefit = "地図を開いたら、今いる場所が通知に出る"),
    Template("車につながったら地図", "車の地図", TriggerType.BLUETOOTH, "", listOf(ActionItem(ActionType.LAUNCH_APP, "com.google.android.apps.maps")), ConstraintType.NONE, "車のBluetoothがつながると通知。タップすると地図が開きます。", situations = setOf(Situation.OUTING), benefit = "車につながったら、通知から地図を開ける"),
    Template("会議の通知から予定を確認", "会議の仮登録", TriggerType.NOTIFICATION_POSTED, "com.google.android.gm|会議", listOf(ActionItem(ActionType.CALENDAR_ADD, MEETING_DRAFT_TITLE)), ConstraintType.NONE, "Gmail通知に「会議」が含まれたら、予定作成の案内を出します。仮の日時は今から1時間。日時と保存先を確認して保存します。", situations = setOf(Situation.TOGETHER), benefit = "会議メールをきっかけに、予定を確認して登録"),
    Template("家族のLINEは音つきで", "家族のLINE", TriggerType.NOTIFICATION_POSTED, "jp.naver.line.android|お母さん", listOf(ActionItem(ActionType.RING), ActionItem(ActionType.SPEAK, "お母さんからLINEだよ")), ConstraintType.NONE, "名前で絞って、大事な人の連絡だけ音つきで。名前は編集で変えられる。", situations = setOf(Situation.TOGETHER), benefit = "大事な人のLINEだけ、音つきで気づける"),
    Template("朝のおみくじ", "朝のおみくじ", TriggerType.TIME, "08:30", listOf(ActionItem(ActionType.JS_RUN, "['大吉','中吉','小吉','吉'][Math.floor(Math.random()*4)]")), ConstraintType.NONE, "毎朝のおみくじが通知で届く。JavaScriptで引く、ささやかな運試し。", situations = setOf(Situation.DEEP), benefit = "毎朝、おみくじの結果が届く"),
    Template("午後のほめ言葉", "ほめ言葉", TriggerType.TIME, "15:00", listOf(ActionItem(ActionType.AI_ASK, "がんばっている人を、一言で褒めて"), ActionItem(ActionType.SPEAK, "{ai}")), ConstraintType.WEEKDAY, "平日の午後、AIのほめ言葉が声で届く。あとひと踏ん張りの栄養。", situations = setOf(Situation.DEEP), benefit = "午後のひと踏ん張りに、ほめ言葉が届く"),
    Template("スマホを置く時間", "スマホを置く", TriggerType.TIME, "20:00", listOf(ActionItem(ActionType.WALLPAPER, "ピンク"), ActionItem(ActionType.SPEAK, "スマホは置いて、自分の時間にしよ")), ConstraintType.NONE, "壁紙の色が変わったら、スマホを置く合図。夜の時間を取り戻す。", situations = setOf(Situation.DEEP), benefit = "夜、壁紙が変わったらスマホを置く合図になる"),
    Template("夜の帰宅でライト", "帰宅ライト", TriggerType.LOCATION, "arrive", listOf(ActionItem(ActionType.FLASHLIGHT, "on"), ActionItem(ActionType.NOTIFICATION, "おかえり。ライトが点いています")), ConstraintType.NIGHT, "21時から翌朝6時まで。点灯中は消しません。編集で自宅を決めてからオンにしてください。", situations = setOf(Situation.OUTING), benefit = "夜に自宅の近くに着いたらライトを点灯"),
    Template("朝のニュースを開く", "朝のニュース", TriggerType.TIME, "07:45", listOf(ActionItem(ActionType.OPEN_URL, "https://news.google.com/")), ConstraintType.WEEKDAY, "平日の朝、通知をタップするとニュースが開く。世の中チェックの習慣化。", situations = setOf(Situation.DEEP), benefit = "朝、通知をタップするとニュースが開く"),
    Template("帰りの電車で読書", "帰りの読書", TriggerType.TIME, "18:45", listOf(ActionItem(ActionType.LAUNCH_APP, "com.amazon.kindle")), ConstraintType.WEEKDAY, "平日の夕方に通知。タップすると Kindle が開きます。", situations = setOf(Situation.OUTING), benefit = "帰りの電車で、通知から読書を始められる"),
    Template("お昼寝タイマー", "お昼寝タイマー", TriggerType.TIME, "13:00", listOf(ActionItem(ActionType.WAIT, "20分"), ActionItem(ActionType.RING), ActionItem(ActionType.SPEAK, "お昼寝おわり。すっきり起きよ")), ConstraintType.NONE, "毎日13時から20分待って音と声で知らせます。「今すぐ実行」ではすぐに鳴ります。", situations = setOf(Situation.DEEP), benefit = "毎日13時20分ごろに昼寝の終了を知らせる"),
    Template("電池ピンチの助け", "電池ピンチ", TriggerType.BATTERY_LOW, "10%", listOf(ActionItem(ActionType.SPEAK, "電池が10パーセント。充電してね"), ActionItem(ActionType.LOCATION_NOTIFY)), ConstraintType.NONE, "10%以下になったら声で警告＋現在地を通知に残す。万が一の居場所メモにもなる。", situations = setOf(Situation.QUICK), benefit = "電池が10%以下になると、声で警告される"),
    Template("端末の容量チェック", "容量チェック", TriggerType.TIME, "21:00", listOf(ActionItem(ActionType.COMMAND_RUN, "df -h /data")), ConstraintType.NONE, "コマンド実行で空き容量を通知。実はシェルも動く、上級者向けの本気機能。", situations = setOf(Situation.DEEP), benefit = "夜、空き容量が通知で分かる")
)

// マイセットの一覧の並び。先頭に見出し1項目、そのあとに自動化が 1件ずつの行として並ぶ。
// 追加した自動化へスクロールするとき、並びの決まりを推測せず、ここと一覧の組み立てで同じ値を使う
internal object HomeList {
    const val HEADER_ITEMS = 1

    // id の自動化が入る行の項目番号。無ければ null
    fun macroRowIndex(macros: List<Macro>, id: Long): Int? {
        val i = macros.indexOfFirst { it.id == id }
        return if (i < 0) null else HEADER_ITEMS + i
    }
}
