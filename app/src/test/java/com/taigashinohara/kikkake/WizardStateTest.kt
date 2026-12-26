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

    @Test fun generatedNames_followEditsAndAvoidCollisions_whileManualNamesStayIntact() {
        val wizard = WizardState().apply { begin(null); param = "07:00@23456" }
        val first = wizard.toDraft(emptyList()).copy(id = 1)
        assertTrue(first.autoNamed)
        assertTrue(first.name.startsWith("平日 07:00"))
        val another = wizard.toDraft(listOf(first)).copy(id = 2)
        assertEquals(first.name + "（2）", another.name)
        assertEquals(first.name + "（3）", wizard.toDraft(listOf(first, another)).name)

        wizard.begin(first)
        assertFalse(wizard.isDirty)
        wizard.param = "08:30@17"
        assertTrue(wizard.toDraft(listOf(first)).name.startsWith("土日 08:30"))

        val manual = another.copy(name = "朝", autoNamed = false)
        wizard.name = "朝"
        assertTrue(wizard.duplicateNameWarning(listOf(first, manual)).orEmpty().contains("平日 07:00"))
        val edited = wizard.toDraft(listOf(first, manual))
        assertEquals("朝", edited.name)
        assertFalse(edited.autoNamed)
        wizard.begin(edited)
        assertEquals(null, wizard.duplicateNameWarning(listOf(edited)))
        wizard.param = "06:30"
        assertEquals("朝", wizard.toDraft(listOf(edited)).name)
    }

    @Test fun renamedLegacyTemplate_keepsTargetRequirementAfterRestore() {
        val home = Macro(1, "帰宅モード", TriggerType.WIFI_CONNECTED, enabled = false)
        val wizard = WizardState().apply { begin(home); name = "家に着いたら" }
        val renamed = wizard.toDraft(listOf(home))
        assertEquals("帰宅モード", renamed.templateName)
        assertEquals(1, renamed.configurationIssue()?.step)
        val saver = MacroSaver
        val saved = with(saver) { androidx.compose.runtime.saveable.SaverScope { true }.save(renamed) }
        assertEquals(renamed, saver.restore(checkNotNull(saved)))
        val old = listOf("1", "帰宅モード", "WIFI_CONNECTED", "", "NONE", "", "false", "0", "NOTIFICATION", "")
        assertEquals(home, saver.restore(old))
    }

    @Test fun legacyReader_retainsReturnBehaviorAndCanSwitchToExplicitToggle() {
        val old = Macro(7, "読書モード", TriggerType.APP_LAUNCH, "com.amazon.kindle", listOf(ActionItem(ActionType.SCREEN_KEEP)))
        val wizard = WizardState().apply { begin(old) }
        assertEquals("reading", wizard.actions.single().param)
        assertTrue(Logic.tileSummary(old).contains("Kindle"))
        assertFalse(wizard.isDirty)
        wizard.trigger = TriggerType.TIME.name
        wizard.param = "20:00"
        assertEquals(2, wizard.toDraft(listOf(old)).configurationIssue()?.step)
        wizard.actions = listOf(ActionItem(ActionType.SCREEN_KEEP, "toggle"))
        assertEquals(null, wizard.toDraft(listOf(old)).configurationError())
        assertFalse(old.copy(actions = wizard.actions).isLegacyReadingMode)
    }

    @Test fun apiKeySave_blankKeepsExistingKey() {
        assertEquals(ApiKeyEdit.Result.Keep, ApiKeyEdit.onSave(""))
        assertEquals(ApiKeyEdit.Result.Keep, ApiKeyEdit.onSave("   "))
        assertEquals(ApiKeyEdit.Result.Replace("AIzaXYZ"), ApiKeyEdit.onSave("  AIzaXYZ "))
        assertEquals("wxyz", ApiKeyEdit.suffix("AIza-abcdwxyz"))
    }
}
