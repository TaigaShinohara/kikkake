package com.taigashinohara.kikkake

import android.content.Context

internal const val ARRIVAL_LIGHT_REPORT = "おかえり。ライトが点いています"
private const val OLD_LIGHT_REPORT = "おかえり。ライトをつけたよ"

internal val Macro.isLegacyArrivalLight: Boolean
    get() = trigger == TriggerType.LOCATION && name == "帰宅ライト" &&
        actions == listOf(ActionItem(ActionType.FLASHLIGHT), ActionItem(ActionType.NOTIFICATION, OLD_LIGHT_REPORT))

internal fun Macro.withArrivalLightSafety(): Macro = if (!isLegacyArrivalLight) this else copy(
    constraintType = if (constraintType == ConstraintType.NONE) ConstraintType.NIGHT else constraintType,
    actions = listOf(ActionItem(ActionType.FLASHLIGHT, "on"), ActionItem(ActionType.NOTIFICATION, ARRIVAL_LIGHT_REPORT))
)

// 旧版で保存された例にも対応する。自由入力の文の意味は推測せず、動作結果を伝える定型文だけを扱う。
private val completionReports = mapOf(
    "おはよう。今日の天気、通知に出したよ" to listOf(ActionType.WEATHER_NOTIFY),
    "おかえり。明るさと音量を戻したよ" to listOf(ActionType.BRIGHTNESS_UP, ActionType.VOLUME_UP),
    "おかえり。明るさと音を戻したよ" to listOf(ActionType.BRIGHTNESS_UP, ActionType.SILENT_OFF),
    "省電力モードになったので、明るさも下げたよ" to listOf(ActionType.BRIGHTNESS_DOWN),
    OLD_LIGHT_REPORT to listOf(ActionType.FLASHLIGHT),
    ARRIVAL_LIGHT_REPORT to listOf(ActionType.FLASHLIGHT)
)

internal class RunFeedback {
    var done = 0
    var delayedAiIndex = -1
    val unchanged = linkedSetOf<String>()
    val copyStamps = linkedSetOf<String>()
    val failures = mutableListOf<String>()
    val pending = linkedSetOf<String>()
    private val completed = mutableSetOf<String>()

    fun recordSuccess(item: ActionItem) {
        if (item.type == ActionType.FLASHLIGHT && item.param != "on") completed.remove(item.type.name)
        else completed += item.type.name
    }

    fun adjust(item: ActionItem, last: Boolean): ActionItem {
        if (item.type != ActionType.NOTIFICATION && item.type != ActionType.SPEAK) return item
        val prerequisites = completionReports[item.param]
        if (item.param.isNotBlank() && prerequisites == null) return item
        // 編集で順番を変えたり、先行する動作を削除したときも完了を断言しない。
        val missing = prerequisites?.firstOrNull { it.name !in completed }
        val message = when {
            failures.isNotEmpty() -> "できなかった動作があります。${failures.distinct().joinToString("／")}"
            pending.isNotEmpty() -> "操作待ちの動作があります。案内の通知を確認してください"
            unchanged.isNotEmpty() -> unchanged.joinToString("／")
            missing != null -> "「${missing.label}」の完了を確認できませんでした。動作の順番を確認してください"
            item.param.isBlank() && !last -> "自動化を実行中です"
            item.param == OLD_LIGHT_REPORT -> ARRIVAL_LIGHT_REPORT
            else -> return item
        }
        return item.copy(param = message)
    }

    // 長い待ちで実行を分割しても、前半のエラーやタップ待ちを後半で「成功」と伝えない。
    fun save(context: Context, id: Long) {
        context.getSharedPreferences("state", Context.MODE_PRIVATE).edit()
            .putInt("resumeDone:$id", done)
            .putInt("resumeAiIndex:$id", delayedAiIndex)
            .putStringSet("resumeCopies:$id", copyStamps.toSet())
            .putStringSet("resumeUnchanged:$id", unchanged.toSet())
            .putStringSet("resumeFailures:$id", failures.toSet())
            .putStringSet("resumePending:$id", pending.toSet())
            .putStringSet("resumeCompleted:$id", completed.toSet())
            .apply()
    }

    fun resume(context: Context, id: Long) {
        val state = context.getSharedPreferences("state", Context.MODE_PRIVATE)
        done = state.getInt("resumeDone:$id", 0)
        delayedAiIndex = state.getInt("resumeAiIndex:$id", -1)
        unchanged.addAll(state.getStringSet("resumeUnchanged:$id", null).orEmpty())
        failures.addAll(state.getStringSet("resumeFailures:$id", null).orEmpty())
        pending.addAll(state.getStringSet("resumePending:$id", null).orEmpty())
        completed.addAll(state.getStringSet("resumeCompleted:$id", null).orEmpty())
        copyStamps.addAll(state.getStringSet("resumeCopies:$id", null).orEmpty())
        clear(context, id)
    }

    fun refreshCopies(context: Context, id: Long) {
        if (CopyRequest.NOTE !in pending) return
        val stamps = copyStamps.iterator()
        while (stamps.hasNext()) {
            val result = CopyRequest.outcome(context, id, stamps.next()) ?: continue
            stamps.remove()
            if (result) {
                done++
                completed += ActionType.CLIPBOARD_COPY.name
            } else failures += "コピーが完了しませんでした。もう一度お試しください"
        }
        if (copyStamps.isEmpty()) pending.remove(CopyRequest.NOTE)
    }

    companion object {
        fun clear(context: Context, id: Long) {
            context.getSharedPreferences("state", Context.MODE_PRIVATE).edit()
                .remove("resumeDone:$id").remove("resumeAiIndex:$id").remove("resumeCopies:$id").remove("resumeUnchanged:$id")
                .remove("resumeFailures:$id").remove("resumePending:$id").remove("resumeCompleted:$id").apply()
        }
    }
}
