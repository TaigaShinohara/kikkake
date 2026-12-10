package com.taigashinohara.kikkake

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue

// 自動化をつくる・直す画面（ウィザード）の入力途中の状態。
// 以前は KikkakeScreens に8個のバラバラの状態として置かれていた。画面の回転やプロセス死でも保たれるよう、Saver を1つにまとめる
@Stable
class WizardState {
    var editingId by mutableStateOf(-1L)
    var trigger by mutableStateOf(TriggerType.TIME.name)
    var param by mutableStateOf("22:00")
    var actions by mutableStateOf(listOf(ActionItem(ActionType.NOTIFICATION)))
    var constraint by mutableStateOf(ConstraintType.NONE.name)
    var constraintParam by mutableStateOf("")
    var name by mutableStateOf("")
    var step by mutableStateOf(1)
    // 端末AIの下書きから来たときの注意書き（改行区切り）。null は手で作っている
    var draftNote by mutableStateOf<String?>(null)
    // 始めた時点の入力。いまの入力と比べて「変えたか」を判断する（戻るで黙って捨てないため）
    var baseline by mutableStateOf("")
        private set

    val isEditing: Boolean get() = editingId > 0

    // 保存していない変更があるか。段の移動だけでは変更に数えない。下書きを入れた直後は変更あり
    val isDirty: Boolean get() = snapshot() != baseline

    private fun snapshot(): String =
        (listOf(trigger, param, constraint, constraintParam, name) + actions.flatMap { listOf(it.type.name, it.param) })
            .joinToString("\u0001")

    // 既存の自動化を直す（m あり）か、新しくつくる（m なし）かで、入力を初期化して1段目から始める
    fun begin(m: Macro?) {
        if (m != null) {
            editingId = m.id
            trigger = m.trigger.name
            param = m.triggerParam.ifBlank { if (m.trigger == TriggerType.TIME) "22:00" else "" }
            actions = m.actions
            constraintParam = m.constraintParam
            constraint = m.constraintType.name
            name = m.name
        } else {
            editingId = -1L
            trigger = TriggerType.TIME.name
            param = "22:00"
            actions = listOf(ActionItem(ActionType.NOTIFICATION))
            constraint = ConstraintType.NONE.name
            constraintParam = ""
            name = ""
        }
        step = 1
        draftNote = null
        baseline = snapshot()
    }

    // 端末AIの下書きを入れて、確認の3段目へ進む。保存は本人が行う
    fun applyDraft(d: ShortcutDraft) {
        trigger = d.trigger.name
        param = d.param
        actions = d.actions
        constraint = d.constraintType.name
        constraintParam = d.constraintParam
        name = ""
        draftNote = d.notes.joinToString("\n")
        step = 3
    }

    // 入力から自動化を組み立てる。編集中に元の自動化が消えていたときは、落ちずに新規として扱う
    fun toDraft(macros: List<Macro>): Macro {
        val t = TriggerType.valueOf(trigger)
        val items = actions
        val nm = name.ifBlank { Logic.autoName(t, items) }
        val constraintType = ConstraintType.valueOf(constraint)
        val current = if (editingId > 0) macros.firstOrNull { it.id == editingId } else null
        return if (current != null) {
            current.copy(name = nm, trigger = t, triggerParam = param, actions = items, constraintType = constraintType, constraintParam = constraintParam)
        } else {
            Macro(id = System.currentTimeMillis(), name = nm, trigger = t, triggerParam = param, actions = items, constraintType = constraintType, constraintParam = constraintParam, enabled = true)
        }
    }

    companion object {
        val Saver = listSaver<WizardState, String>(
            save = { w ->
                listOf(w.editingId.toString(), w.trigger, w.param, w.constraint, w.constraintParam, w.name, w.step.toString(), w.draftNote ?: "\u0000", w.baseline) +
                    w.actions.flatMap { listOf(it.type.name, it.param) }
            },
            restore = { l ->
                WizardState().apply {
                    editingId = l[0].toLong(); trigger = l[1]; param = l[2]; constraint = l[3]
                    constraintParam = l[4]; name = l[5]; step = l[6].toInt()
                    draftNote = l[7].takeIf { it != "\u0000" }
                    baseline = l[8]
                    actions = l.drop(9).chunked(2).map { ActionItem(ActionType.valueOf(it[0]), it[1]) }
                }
            }
        )
    }
}

// 確認ダイアログに出している自動化を、画面の回転やプロセス死をまたいで保つ
val MacroSaver = listSaver<Macro?, String>(
    save = { m ->
        if (m == null) emptyList()
        else listOf(m.id.toString(), m.name, m.trigger.name, m.triggerParam, m.constraintType.name, m.constraintParam, m.enabled.toString(), m.lastRunAt.toString()) +
            m.actions.flatMap { listOf(it.type.name, it.param) }
    },
    restore = { l ->
        if (l.size < 8) null
        else runCatching {
            Macro(
                id = l[0].toLong(), name = l[1], trigger = TriggerType.valueOf(l[2]), triggerParam = l[3],
                actions = l.drop(8).chunked(2).map { ActionItem(ActionType.valueOf(it[0]), it[1]) },
                constraintType = ConstraintType.valueOf(l[4]), constraintParam = l[5], enabled = l[6].toBoolean(), lastRunAt = l[7].toLong()
            )
        }.getOrNull()
    }
)
