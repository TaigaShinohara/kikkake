package com.taigashinohara.kikkake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutDraftTest {
    private val apps = listOf(AppEntry("YouTube", "yt"), AppEntry("YouTube Music", "ytm"), AppEntry("LINE", "line"))

    private fun ready(answer: String, request: String = "") =
        (ShortcutAi.parse(answer, request, apps) as DraftResult.Ready).draft

    @Test fun readsTimeActionsAndCondition() {
        val d = ready("```\ntrigger=TIME|22:00@23456\naction=SILENT\naction=SPEAK|おやすみ\ncondition=BATTERY_ABOVE|80\n```")
        assertEquals(TriggerType.TIME, d.trigger)
        assertEquals("22:00@23456", d.param)
        assertEquals(listOf(ActionItem(ActionType.SILENT), ActionItem(ActionType.SPEAK, "おやすみ")), d.actions)
        assertEquals(ConstraintType.BATTERY_ABOVE, d.constraintType)
        assertEquals("80", d.constraintParam)
        assertTrue(d.notes.isEmpty())
    }

    @Test fun appNamesAreMatchedOnThisDeviceOnly() {
        assertEquals("yt", ready("trigger=APP_LAUNCH|youtube\naction=VIBRATE").param)
        assertEquals("line|母", ready("trigger=NOTIFICATION_POSTED|LINE|母\naction=RING", "母のLINE").param)
        val unknown = ready("trigger=APP_LAUNCH|知らないアプリ\naction=VIBRATE")
        assertEquals("", unknown.param)
        assertTrue(unknown.notes.isNotEmpty())
    }

    @Test fun dangerousActionsNeverEnterTheDraft() {
        val d = ready("trigger=CHARGING_START\naction=COMMAND_RUN|rm -rf /\naction=WEB_REQUEST|https://x\naction=VIBRATE")
        assertEquals(listOf(ActionItem(ActionType.VIBRATE)), d.actions)
        assertEquals(DraftResult.Unsupported, ShortcutAi.parse("trigger=CHARGING_START\naction=JS_RUN|1", "", apps))
    }

    @Test fun inventedUrlsAndNamesAreDropped() {
        val d = ready("trigger=WIFI_CONNECTED|MyHome\naction=OPEN_URL|https://made.up", "家に着いたら開いて")
        assertEquals("", d.param)
        assertEquals("", d.actions.single().param)
        assertEquals("https://a.jp", ready("trigger=HEADSET\naction=OPEN_URL|https://a.jp", "https://a.jp を開いて").actions.single().param)
    }

    @Test fun valuesSnapToWhatTheScreenOffers() {
        val d = ready("trigger=BATTERY_LOW|15%\naction=WAIT|3時間")
        assertEquals("10%", d.param)
        assertEquals("30秒", d.actions.single().param)
        assertEquals(2, d.notes.size)
        assertEquals("07:05", ready("trigger=TIME|07:07\naction=VIBRATE").param)
    }

    @Test fun unsupportedAndBrokenAnswersAreNotSubstituted() {
        assertEquals(DraftResult.Unsupported, ShortcutAi.parse("unsupported=電話をかける", "", apps))
        assertEquals(DraftResult.Unreadable, ShortcutAi.parse("わかりました！", "", apps))
        assertEquals(DraftResult.Unreadable, ShortcutAi.parse("trigger=TIME|25:00\naction=VIBRATE", "", apps))
        assertEquals(DraftResult.Unreadable, ShortcutAi.parse("trigger=SHAKE\naction=VIBRATE", "", apps))
    }

    @Test fun promptFitsTheOnDeviceLimit() {
        val prompt = ShortcutAi.prompt("あ".repeat(500))
        assertTrue("長さ ${prompt.length}", prompt.length <= OnDeviceAi.MAX_PROMPT_CHARS)
    }
}
