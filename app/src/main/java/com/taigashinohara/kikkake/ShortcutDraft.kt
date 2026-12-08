package com.taigashinohara.kikkake

// 「ことばで作る」（v2.17.0）：一文を端末AIに渡し、決まった行形式の返事を自動化の下書きにする。
// ここは文字列だけを扱う純粋な処理。AIの返事は信用せず、知らない値・危ない動作・作り話の入力は通さない

data class ShortcutDraft(
    val trigger: TriggerType,
    val param: String,
    val actions: List<ActionItem>,
    val constraintType: ConstraintType,
    val constraintParam: String,
    val notes: List<String>
)

sealed interface DraftResult {
    data class Ready(val draft: ShortcutDraft) : DraftResult
    object Unsupported : DraftResult
    object Unreadable : DraftResult
}

object ShortcutAi {
    const val MAX_REQUEST_CHARS = 200

    // 勝手に組み立てると危ないので、AIの下書きには入れない
    private val excluded = setOf(ActionType.COMMAND_RUN, ActionType.JS_RUN, ActionType.WEB_REQUEST)
    private val urlActions = setOf(ActionType.OPEN_URL, ActionType.VIDEO_PLAY, ActionType.PLAYLIST_PLAY)
    private val textActions = setOf(
        ActionType.NOTIFICATION, ActionType.SPEAK, ActionType.WIDGET_SET, ActionType.AI_ASK, ActionType.SHARE_TEXT,
        ActionType.SMS_COMPOSE, ActionType.CALENDAR_ADD, ActionType.MEMO_SAVE, ActionType.CLIPBOARD_COPY
    )

    fun prompt(request: String): String {
        val triggers = TriggerType.entries.joinToString("\n") { "${it.name}=${it.label}" }
        val actions = ActionType.entries.filter { it !in excluded }.joinToString("\n") { "${it.name}=${it.label}" }
        return """
スマホの自動化を組み立てます。依頼を下の形式の行だけに変換してください。説明は書かないでください。

形式:
trigger=きっかけID|値
action=やることID|値
condition=条件ID|値
actionは実行する順に何行でも書けます。値がなければ|以降を省きます。conditionは依頼にあるときだけ書きます。
できないことを頼まれたら unsupported=できない内容 と書きます。似た機能で代用しないでください。

きっかけの値:
TIME=HH:mm（曜日指定は HH:mm@23456 の形。1=日 2=月 7=土）
SUN_EVENT=sunrise か sunset / LOCATION=arrive か leave
BATTERY_LOW, BATTERY_RISES=20% の形
APP_LAUNCH, APP_CLOSED=アプリ名 / NOTIFICATION_POSTED=アプリ名|キーワード
WIFI_CONNECTED=Wi-Fi名
DND_STATE, POWER_SAVE, AIRPLANE=on か off

やることの値:
LAUNCH_APP=アプリ名 / WAIT=10秒,30秒,1分,5分,20分 / REPEAT=2回,3回,5回
WALLPAPER=黒,白,ピンク,水色,紫,オレンジ
知らせる文や質問などは、その文

条件ID: WEEKDAY=平日だけ, NIGHT=夜だけ, BATTERY_ABOVE=電池が値%以上, WIFI_ON=ネット接続中, CHARGING=充電中

きっかけID:
$triggers

やることID:
$actions

例:
依頼: 平日の朝7時に天気を教えて
trigger=TIME|07:00@23456
action=WEATHER_NOTIFY

依頼: ${request.replace('\n', ' ').take(MAX_REQUEST_CHARS)}
""".trim()
    }

    fun parse(answer: String, request: String, apps: List<AppEntry>): DraftResult {
        val lines = answer.lines().map { it.trim().trim('`').removePrefix("- ") }
        fun values(key: String) = lines.filter { it.startsWith("$key=", ignoreCase = true) }.map { it.substringAfter("=").trim() }

        val unsupported = values("unsupported").filter { it.isNotBlank() }
        val triggerLine = values("trigger").firstOrNull()
        val actionLines = values("action")
        if (triggerLine == null || actionLines.isEmpty()) {
            return if (unsupported.isNotEmpty()) DraftResult.Unsupported else DraftResult.Unreadable
        }
        val trigger = TriggerType.entries.firstOrNull { it.name.equals(triggerLine.substringBefore("|").trim(), true) }
            ?: return DraftResult.Unreadable

        val notes = linkedSetOf<String>()
        unsupported.forEach { notes += "まだできないので入れていません：${it.take(40)}" }
        val param = triggerParam(trigger, triggerLine.substringAfter("|", "").trim(), request, apps, notes)
            ?: return DraftResult.Unreadable

        val actions = actionLines.mapNotNull { line ->
            val id = line.substringBefore("|").trim()
            val type = ActionType.entries.firstOrNull { it.name.equals(id, true) }
            when {
                type == null -> { notes += "読み取れないやることがありました。確かめてください"; null }
                type in excluded -> { notes += "「${type.label}」は下書きに入れません。必要なら手で足してください"; null }
                else -> ActionItem(type, actionParam(type, line.substringAfter("|", "").trim(), request, apps, notes))
            }
        }.take(10).dropWhile { it.type == ActionType.REPEAT }
        if (actions.isEmpty()) return DraftResult.Unsupported

        val conditionLine = values("condition").firstOrNull().orEmpty()
        val conditionId = conditionLine.substringBefore("|").trim()
        var constraint = ConstraintType.entries.firstOrNull { it.name.equals(conditionId, true) } ?: ConstraintType.NONE
        if (conditionId.isNotEmpty() && constraint == ConstraintType.NONE && !conditionId.equals("NONE", true)) {
            notes += "条件を読み取れませんでした。確かめてください"
        }
        var constraintParam = ""
        if (constraint == ConstraintType.BATTERY_ABOVE) {
            constraintParam = nearest(conditionLine.substringAfter("|", ""), listOf(50, 80, 100), "条件の電池", notes) ?: "50"
        }
        return DraftResult.Ready(ShortcutDraft(trigger, param, actions, constraint, constraintParam, notes.toList()))
    }

    // null は「値がおかしくて下書きにできない」
    private fun triggerParam(t: TriggerType, v: String, request: String, apps: List<AppEntry>, notes: MutableSet<String>): String? = when (t) {
        TriggerType.TIME -> Logic.readTime(v)?.let { time ->
            // 画面の分は5分刻み
            val minute = time.minute / 5 * 5
            if (minute != time.minute) notes += "分は5分きざみにしました"
            val days = Logic.timeDaysOf(v)?.takeIf { it.isNotEmpty() }
            "%02d:%02d".format(time.hour, minute) + (days?.let { "@" + it.sorted().joinToString("") } ?: "")
        }
        TriggerType.SUN_EVENT -> if (v.startsWith("sunrise")) "sunrise" else "sunset"
        TriggerType.LOCATION -> if (v.startsWith("leave")) "leave" else "arrive"
        TriggerType.BATTERY_LOW -> (nearest(v, listOf(10, 20, 30, 50), "電池", notes) ?: "20") + "%"
        TriggerType.BATTERY_RISES -> (nearest(v, listOf(50, 80, 100), "電池", notes) ?: "80") + "%"
        TriggerType.DND_STATE, TriggerType.POWER_SAVE, TriggerType.AIRPLANE -> if (v.equals("off", true)) "off" else "on"
        TriggerType.APP_LAUNCH, TriggerType.APP_CLOSED -> appPackage(v, apps, notes)
        TriggerType.NOTIFICATION_POSTED -> {
            val pkg = appPackage(v.substringBefore("|"), apps, notes)
            val keyword = v.substringAfter("|", "").trim().takeIf { it.isNotEmpty() && request.contains(it, true) }.orEmpty()
            if (keyword.isEmpty()) pkg else "$pkg|$keyword"
        }
        // 依頼に書かれていない名前は作り話とみなす
        TriggerType.WIFI_CONNECTED -> v.takeIf { it.isNotEmpty() && request.contains(it, true) }.orEmpty()
        TriggerType.BLUETOOTH, TriggerType.NFC, TriggerType.HEADSET, TriggerType.CHARGING_START, TriggerType.CHARGING_DONE -> ""
    }

    private fun actionParam(type: ActionType, v: String, request: String, apps: List<AppEntry>, notes: MutableSet<String>): String = when {
        type == ActionType.LAUNCH_APP -> appPackage(v, apps, notes)
        type in urlActions -> v.takeIf { it.startsWith("https://") && request.contains(it) }.orEmpty()
            .also { if (it.isEmpty()) notes += "URLは自分で入れてください" }
        type == ActionType.WAIT -> choice(v, listOf("10秒", "30秒", "1分", "5分", "20分"), "30秒", "待つ長さ", notes)
        type == ActionType.REPEAT -> choice(v, listOf("2回", "3回", "5回"), "2回", "繰り返す回数", notes)
        type == ActionType.WALLPAPER -> choice(v, listOf("黒", "白", "ピンク", "水色", "紫", "オレンジ"), "黒", "壁紙の色", notes)
        type in textActions -> v.take(200)
        else -> ""
    }

    private fun choice(v: String, allowed: List<String>, fallback: String, what: String, notes: MutableSet<String>): String =
        if (v in allowed) v else fallback.also { notes += "${what}は$it にしました" }

    private fun nearest(v: String, allowed: List<Int>, what: String, notes: MutableSet<String>): String? {
        val n = v.filter { it.isDigit() }.toIntOrNull() ?: return null
        val picked = allowed.minBy { kotlin.math.abs(it - n) }
        if (picked != n) notes += "${what}は$picked% にしました"
        return picked.toString()
    }

    // 名前が完全に一致するか、部分一致が1件だけのときに決める。迷うときは空にして本人に選んでもらう
    private fun appPackage(name: String, apps: List<AppEntry>, notes: MutableSet<String>): String {
        val q = name.trim()
        val found = if (q.isEmpty()) null else
            apps.firstOrNull { it.label.equals(q, true) } ?: apps.filter { it.label.contains(q, true) }.singleOrNull()
        if (found == null) notes += "アプリは自分で選んでください"
        return found?.pkg.orEmpty()
    }
}
