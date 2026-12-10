package com.taigashinohara.kikkake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// ウィザードの「変えたか」の判定と、AIキー保存の判定（実機なし）
class WizardStateTest {

    @Test fun newWizard_isCleanUntilInputChanges() {
        val w = WizardState().apply { begin(null) }
        assertFalse(w.isDirty)
        w.step = 3 // 段を進めただけでは変更に数えない
        assertFalse(w.isDirty)
        w.name = "夜"
        assertTrue(w.isDirty)
        w.name = ""
        assertFalse(w.isDirty)
    }

    @Test fun editing_detectsActionChange() {
        val m = Macro(5L, "朝", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.NOTIFICATION, "おはよう")))
        val w = WizardState().apply { begin(m) }
        assertFalse(w.isDirty)
        w.actions = w.actions + ActionItem(ActionType.VIBRATE)
        assertTrue(w.isDirty)
    }

    @Test fun draft_countsAsUnsavedChange() {
        val w = WizardState().apply { begin(null) }
        w.applyDraft(ShortcutDraft(TriggerType.TIME, "22:00", listOf(ActionItem(ActionType.VIBRATE)), ConstraintType.NONE, "", emptyList()))
        assertTrue(w.isDirty)
    }

    @Test fun apiKeySave_blankKeepsExistingKey() {
        assertEquals(ApiKeyEdit.Result.Keep, ApiKeyEdit.onSave(""))
        assertEquals(ApiKeyEdit.Result.Keep, ApiKeyEdit.onSave("   "))
        assertEquals(ApiKeyEdit.Result.Replace("AIzaXYZ"), ApiKeyEdit.onSave("  AIzaXYZ "))
        assertEquals("wxyz", ApiKeyEdit.suffix("AIza-abcdwxyz"))
    }
}
