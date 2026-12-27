package com.taigashinohara.kikkake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class LogicTest {
    @Test fun artPreservesOrderAndChargeMeaning() {
        assertEquals(Mechanism.TIMER, ActionType.WAIT.mechanism())
        assertEquals(Mechanism.MOON, ActionType.SILENT.mechanism())
        assertEquals(Mechanism.HORN, ActionType.SPEAK.mechanism())
        assertEquals(ActionType.values().size, ActionType.values().map { it.part }.distinct().size)
        assertEquals(TriggerType.values().size, TriggerType.values().map { it.part }.distinct().size)
        assertNull(TriggerType.CHARGING_START.chargePercent("50%"))
        assertNull(TriggerType.CHARGING_DONE.chargePercent(""))
        assertEquals(100, TriggerType.BATTERY_RISES.chargePercent("100%"))
        assertTrue(strokeAt(830f, 0) > 0 && strokeAt(830f, 1) == 0f)
        assertTrue(strokeAt(1150f, 2) > 0 && strokeAt(1150f, 0) == 0f)
        assertEquals(cycleMs(3), cycleMs(4))
        assertTrue((0..cycleMs(1)).all { marbleTravel(it.toFloat(), true) <= .35f })
        assertEquals(1f, marbleTravel(760f, false), .001f)
        assertEquals("電池が50%以上のとき", ConstraintType.BATTERY_ABOVE.description(""))
        assertEquals("電池が80%以上のとき", ConstraintType.BATTERY_ABOVE.description("80"))
    }

    @Test fun autoName_single() {
        assertEquals("毎日 22:00 → マナーモード", Logic.autoName(Macro(1, "", TriggerType.TIME, "22:00", listOf(ActionItem(ActionType.SILENT)))))
    }
    @Test fun autoName_multi() {
        val n = Logic.autoName(Macro(1, "", TriggerType.TIME, "22:00", listOf(ActionItem(ActionType.SILENT), ActionItem(ActionType.BRIGHTNESS_DOWN))))
        assertTrue(n.contains("など2件"))
    }
    @Test fun scheduleConditions_requireAnOverlapAndRespectNightBoundaries() {
        val m = Macro(1, "朝", TriggerType.TIME, "07:00@17", constraintType = ConstraintType.WEEKDAY)
        assertEquals(3, m.configurationIssue()?.step)
        assertTrue(m.configurationError().orEmpty().contains("曜日"))
        assertNull(m.copy(triggerParam = "07:00@12").configurationError())
        assertNull(m.copy(constraintType = ConstraintType.NONE).configurationError())
        assertEquals(1, m.copy(triggerParam = "07:00@").configurationIssue()?.step)
        val night = m.copy(constraintType = ConstraintType.NIGHT)
        assertNull(night.copy(triggerParam = "05:59").configurationError())
        assertNull(night.copy(triggerParam = "21:00@1").configurationError())
        assertEquals(3, night.copy(triggerParam = "06:00").configurationIssue()?.step)
        assertEquals(3, night.copy(triggerParam = "20:59").configurationIssue()?.step)
    }

    @Test fun batteryAndUnplugConditions_mustBePossibleAtTheTrigger() {
        val m = Macro(1, "電池", TriggerType.BATTERY_LOW, "20%", constraintType = ConstraintType.BATTERY_ABOVE)
        assertTrue(m.configurationError().orEmpty().contains("50%"))
        assertEquals(3, m.copy(constraintParam = "80").configurationIssue()?.step)
        assertNull(m.copy(triggerParam = "50%", constraintParam = "50").configurationError())
        assertNull(m.copy(trigger = TriggerType.BATTERY_RISES, triggerParam = "80%").configurationError())
        val unplug = Macro(1, "外したら", TriggerType.CHARGING_DONE, constraintType = ConstraintType.CHARGING)
        assertEquals(3, unplug.configurationIssue()?.step)
        assertNull(unplug.copy(trigger = TriggerType.CHARGING_START).configurationError())
    }

    @Test fun namedTemplates_requireATargetOrExplicitAll() {
        listOf(TriggerType.WIFI_CONNECTED to "帰宅モード", TriggerType.BLUETOOTH to "車の地図").forEach { (type, name) ->
            val original = Macro(1, name, type)
            val renamed = original.copy(name = "別の名前", templateName = name)
            assertEquals(1, original.configurationIssue()?.step)
            assertEquals(1, renamed.configurationIssue()?.step)
            assertNull(renamed.copy(triggerParam = "*").configurationError())
            assertNull(renamed.copy(triggerParam = "device").configurationError())
            assertNull(original.copy(name = "自分で作成").configurationError())
            assertTrue(Logic.tileSummary(renamed.copy(triggerParam = "*")).contains("すべて"))
        }
        assertFalse(Logic.needsWifiName(Macro(1, "帰宅モード", TriggerType.WIFI_CONNECTED, "*")))
        assertTrue(Logic.wifiNameMatches("*", null))
    }

    @Test fun actionDetails_showWhatChangesAndRejectInvalidRestoreTime() {
        fun night(end: String) = Macro(1, "", TriggerType.TIME, "22:00", listOf(ActionItem(ActionType.SILENT, end)))
        assertNull(night("").configurationError())
        assertNull(night("07:05").configurationError())
        assertEquals(2, night("25:00").configurationIssue()?.step)
        assertTrue(Logic.tileSummary(night("07:05")).contains("07:05"))
        assertEquals("ライトを点灯", Logic.shortAction(ActionItem(ActionType.FLASHLIGHT, "on")))
        assertEquals("予定を確認", Logic.shortAction(ActionItem(ActionType.CALENDAR_ADD, MEETING_DRAFT_TITLE)))
    }

    @Test fun tileAndName_distinguishSchedulesAndAppsWithoutMessageContent() {
        val first = Macro(1, "", TriggerType.TIME, "07:00@23456", listOf(ActionItem(ActionType.NOTIFICATION, "秘密")))
        val second = first.copy(triggerParam = "07:00@17")
        assertEquals("平日 07:00 → 通知", Logic.tileSummary(first))
        assertEquals("土日 07:00 → 通知", Logic.tileSummary(second))
        assertTrue(Logic.autoName(first) != Logic.autoName(second))
        val apps = listOf(AppEntry("連絡帳", "com.example.contacts"))
        val message = first.copy(trigger = TriggerType.NOTIFICATION_POSTED, triggerParam = "com.example.contacts|人名")
        assertEquals("連絡帳の通知", Logic.tileSummaryParts(message, apps).first)
        assertEquals("連絡帳の通知 → 通知を出す", Logic.autoName(message, apps))
    }
    @Test fun templates_areWellFormed() {
        // テンプレ全件の健全性（v2.9.0で51件）：名前の重複なし、動作が空でない、ひとことがある
        assertEquals(51, Templates.size)
        assertEquals(Templates.size, Templates.map { it.macroName }.toSet().size)
        Templates.forEach { t ->
            assertTrue("${t.title} has actions", t.actions.isNotEmpty())
            assertTrue("${t.title} has note", t.note.isNotBlank())
            // v2.15.0：結果の一文（カードの主役）が全件にあること。長すぎると主役にならないので上限も見る
            assertTrue("${t.title} has benefit", t.benefit.isNotBlank())
            assertTrue("${t.title} benefit too long", t.benefit.length <= 32)
        }
    }
    @Test fun sceneOf_byTriggerAndTime() {
        fun t(trigger: TriggerType, param: String = "") = Template("x", "x", trigger, param, listOf(ActionItem(ActionType.NOTIFICATION)))
        assertEquals("夜", Logic.sceneOf(t(TriggerType.TIME, "22:00")).second)
        assertEquals("朝", Logic.sceneOf(t(TriggerType.TIME, "07:00")).second)
        assertEquals("夕方", Logic.sceneOf(t(TriggerType.TIME, "18:45")).second)
        assertEquals("日の入り", Logic.sceneOf(t(TriggerType.SUN_EVENT, "sunset@34.6,135.5")).second)
        assertEquals("日の出", Logic.sceneOf(t(TriggerType.SUN_EVENT, "sunrise@34.6,135.5")).second)
        assertEquals("電池", Logic.sceneOf(t(TriggerType.BATTERY_LOW, "20%")).second)
        assertEquals("充電", Logic.sceneOf(t(TriggerType.CHARGING_START)).second)
        assertEquals("帰宅", Logic.sceneOf(t(TriggerType.LOCATION, "arrive@34.6,135.5")).second)
        assertEquals("連絡", Logic.sceneOf(t(TriggerType.NOTIFICATION_POSTED, "a|b")).second)
        assertEquals("玄関", Logic.sceneOf(t(TriggerType.NFC)).second)
        // 全テンプレに場面が付く（未対応トリガーの混入防止）
        Templates.forEach { assertTrue("${it.title} scene", Logic.sceneOf(it).second.isNotBlank()) }
    }
    @Test fun allPatternsHaveIcons() {
        TriggerType.values().forEach { assertTrue(it.icon.isNotBlank()) }
        ActionType.values().forEach { assertTrue(it.icon.isNotBlank()) }
    }
    @Test fun allActionsBelongToKnownGroup() {
        ActionType.values().forEach { assertTrue("group of ${it.name}", ActionGroups.contains(it.group)) }
        ActionGroups.forEach { g -> assertTrue(ActionType.values().any { it.group == g }) }
    }
    @Test fun dndHasOffCounterpart() {
        assertEquals("音", ActionType.DND_OFF.group)
        assertTrue(ActionType.DND_OFF.label.contains("解除"))
    }
    @Test fun chargingDoneLabelMatchesBehavior() {
        assertTrue(TriggerType.CHARGING_DONE.label.contains("ケーブル"))
        assertTrue(TriggerType.HEADSET.detail.contains("有線"))
    }

    @Test fun summary_includesParamAndConstraint() {
        val m = Macro(1, "test", TriggerType.TIME, "22:00", listOf(ActionItem(ActionType.SILENT), ActionItem(ActionType.BRIGHTNESS_DOWN)), ConstraintType.WEEKDAY)
        val s = Logic.summary(m)
        assertTrue(s.contains("22:00")); assertTrue(s.contains("マナーモード")); assertTrue(s.contains("明るさを下げる")); assertTrue(s.contains("平日だけ"))
    }
    @Test fun missingPermKeys_pure() {
        // スナップショット版は純粋判定：全部そろっていれば空、通知だけ欠ければ notif だけ
        val all = Engine.PermState(notif = true, dnd = true, write = true, exact = true, usage = true, location = true, calendar = true, bt = true, notiflisten = true)
        val m = Macro(1, "test", TriggerType.TIME, "22:00", listOf(ActionItem(ActionType.NOTIFICATION)), ConstraintType.NONE)
        assertTrue(missingPermKeys(listOf(m), all).isEmpty())
        val noNotif = all.copy(notif = false)
        assertTrue(missingPermKeys(listOf(m), noNotif) == setOf("notif"))
    }
    @Test fun tileSummary_isShort() {
        // タイル要約は動作の種類を示し、文面（薬を飲む等）は出さない
        val m = Macro(1, "test", TriggerType.CHARGING_START, "", listOf(ActionItem(ActionType.NOTIFICATION, "薬を飲む"), ActionItem(ActionType.VIBRATE), ActionItem(ActionType.FLASHLIGHT)), ConstraintType.NONE)
        val s = Logic.tileSummary(m)
        assertTrue(s.contains("充電開始")); assertTrue(s.contains("通知・振動・ライト切替"))
        assertFalse(s.contains("薬を飲む"))
        val waited = Logic.tileSummary(Macro(3, "休", TriggerType.APP_LAUNCH, "x", listOf(ActionItem(ActionType.WAIT, "5分"), ActionItem(ActionType.VIBRATE), ActionItem(ActionType.SPEAK, "休んで"))))
        assertTrue(waited.contains("5分後に振動・声"))
        assertFalse(waited.contains("休んで"))
    }
    @Test fun summary_includesMessageParam() {
        val m = Macro(1, "test", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.NOTIFICATION, "薬を飲む")))
        assertTrue(Logic.summary(m).contains("薬を飲む"))
        val m2 = Macro(2, "test", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.SPEAK, "おはよう")))
        assertTrue(Logic.summary(m2).contains("おはよう"))
    }
    @Test fun triggerGroups() {
        TriggerType.values().forEach { assertTrue("group of ${it.name}", TriggerGroups.contains(it.group)) }
        TriggerGroups.forEach { g -> assertTrue(TriggerType.values().any { it.group == g }) }
    }

    @Test fun batteryRisen() {
        assertTrue(Logic.batteryRisen(79, 80, 80))
        assertTrue(Logic.batteryRisen(50, 100, 80))
        assertTrue(!Logic.batteryRisen(80, 90, 80))
        assertTrue(!Logic.batteryRisen(50, 79, 80))
        assertTrue(Logic.batteryRisen(98, 99, 100))
        assertTrue(Logic.batteryRisen(99, 100, 100))
        assertTrue(!Logic.batteryRisen(99, 99, 100))
    }

    @Test fun timeDays() {
        assertEquals(null, Logic.timeDaysOf("22:00"))
        assertEquals(null, Logic.timeDaysOf("22:00@1234567"))
        assertEquals(setOf(2, 3, 4, 5, 6), Logic.timeDaysOf("22:00@23456"))
        assertEquals(emptySet<Int>(), Logic.timeDaysOf("22:00@"))
        assertEquals("曜日を1つ以上選んでください。", configurationError(TriggerType.TIME, "22:00@", listOf(ActionItem(ActionType.NOTIFICATION))))
        assertEquals("平日", Logic.daysLabel(setOf(2, 3, 4, 5, 6)))
        assertEquals("土日", Logic.daysLabel(setOf(1, 7)))
    }

    @Test fun expandVarsReplaces() {
        val out = Logic.expandVars("{date} {time} {weekday} 電池{battery}%", "2026/11/22", "07:30", "日", 85)
        val withAi = Logic.expandVars("答えは{ai}です", "2026/11/22", "07:30", "日", 85, "晴れ")
        assertEquals("答えは晴れです", withAi)
        assertEquals("2026/11/22 07:30 日 電池85%", out)
    }

    @Test fun expandRepeatsDuplicatesPrevious() {
        val input = listOf(ActionItem(ActionType.VIBRATE), ActionItem(ActionType.REPEAT, "3回"), ActionItem(ActionType.RING))
        val out = Logic.expandRepeats(input)
        assertEquals(4, out.size)
        assertEquals(ActionType.VIBRATE, out[2].type)
        assertEquals(ActionType.RING, out[3].type)
        assertEquals(1, Logic.expandRepeats(listOf(ActionItem(ActionType.REPEAT, "2回"), ActionItem(ActionType.RING))).size)
    }

    @Test fun sunEventTokyo() {
        val sr = Logic.sunEventMinutes(35.68, 139.69, 326, 540, true)
        val ss = Logic.sunEventMinutes(35.68, 139.69, 326, 540, false)
        assertTrue("sunrise=$sr", sr in 378..398)
        assertTrue("sunset=$ss", ss in 979..999)
    }

    @Test fun batteryCrossed_onlyOnCrossing() {
        assertTrue(Logic.batteryCrossed(21, 20, 20))
        assertTrue(Logic.batteryCrossed(50, 10, 20))
        assertFalse(Logic.batteryCrossed(20, 19, 20))
        assertFalse(Logic.batteryCrossed(10, 5, 20))
        assertFalse(Logic.batteryCrossed(30, 25, 20))
    }
    @Test fun wifiEdge_onlyOnConnect() {
        assertTrue(Logic.wifiConnectedEdge(false, true))
        assertFalse(Logic.wifiConnectedEdge(true, true))
        assertFalse(Logic.wifiConnectedEdge(true, false))
    }
    @Test fun constraint_weekdayAndNight() {
        assertTrue(Logic.constraintOk(ConstraintType.WEEKDAY, Calendar.MONDAY, 10))
        assertFalse(Logic.constraintOk(ConstraintType.WEEKDAY, Calendar.SATURDAY, 10))
        assertTrue(Logic.constraintOk(ConstraintType.NIGHT, Calendar.MONDAY, 22))
        assertTrue(Logic.constraintOk(ConstraintType.NIGHT, Calendar.MONDAY, 3))
        assertFalse(Logic.constraintOk(ConstraintType.NIGHT, Calendar.MONDAY, 12))
        assertTrue(Logic.constraintOk(ConstraintType.NONE, Calendar.SUNDAY, 12))
    }
    // 「今日の顔」（v2.14.0）：予定の時刻と参加者の有無だけで判定する
    private val day0 = 1_731_000_000_000L
    private fun span(h1: Int, h2: Int, att: Boolean = false) = DayEventSpan(day0 + h1 * 3600_000L, day0 + h2 * 3600_000L, att)
    @Test fun dayFace_togetherWins() {
        assertEquals(DayFace.TOGETHER, DayLogic.faceFor(listOf(span(10, 11, att = true)), day0))
        // 忙しい日でも、誰かと一緒の予定があれば TOGETHER が優先
        assertEquals(DayFace.TOGETHER, DayLogic.faceFor(listOf(span(9, 10), span(11, 12), span(13, 14, att = true)), day0))
    }
    @Test fun dayFace_busyByCountAndMinutes() {
        assertEquals(DayFace.BUSY, DayLogic.faceFor(listOf(span(9, 10), span(11, 12), span(13, 14)), day0))
        assertEquals(DayFace.BUSY, DayLogic.faceFor(listOf(span(9, 14)), day0))
    }
    @Test fun dayFace_eveningAndOpen() {
        assertEquals(DayFace.EVENING, DayLogic.faceFor(listOf(span(19, 20)), day0))
        assertEquals(DayFace.OPEN, DayLogic.faceFor(listOf(span(9, 10)), day0))
        assertEquals(DayFace.OPEN, DayLogic.faceFor(emptyList(), day0))
    }
    @Test fun dayFace_fallbackByWeekdayAndHour() {
        assertEquals(DayFace.OPEN, DayLogic.fallbackFace(Calendar.SATURDAY, 10))
        assertEquals(DayFace.OPEN, DayLogic.fallbackFace(Calendar.SUNDAY, 20))
        assertEquals(DayFace.BUSY, DayLogic.fallbackFace(Calendar.MONDAY, 10))
        assertEquals(DayFace.EVENING, DayLogic.fallbackFace(Calendar.MONDAY, 19))
    }
    @Test fun dayRecommended_picksTaggedAndSkipsAdded() {
        val rec = DayLogic.recommendedFor(DayFace.BUSY, emptySet())
        assertEquals(3, rec.size)
        assertTrue(rec.all { Situation.QUICK in it.situations })
        val rec2 = DayLogic.recommendedFor(DayFace.BUSY, setOf(rec[0].macroName))
        assertEquals(3, rec2.size)
        assertFalse(rec2.any { it.macroName == rec[0].macroName })
        // どの顔でも3件は候補がある（場面タグの付け忘れ防止）
        DayFace.values().forEach { f -> assertEquals("face $f", 3, DayLogic.recommendedFor(f, emptySet()).size) }
    }
    @Test fun napWaitIsTwentyMinutesAndUsesAlarm() {
        val nap = Templates.first { it.title == "お昼寝タイマー" }
        assertEquals("20分", nap.actions.first { it.type == ActionType.WAIT }.param)
        assertEquals(1200L, Logic.waitSeconds("20分"))
        assertEquals(300L, Logic.waitSeconds("5分"))
        assertEquals(30L, Logic.waitSeconds("30秒"))
        assertEquals(30L, Logic.waitSeconds(""))
        assertTrue(Logic.waitUsesAlarm("20分"))
        assertFalse(Logic.waitUsesAlarm("5分"))
        assertFalse(Logic.waitUsesAlarm("30秒"))
        assertFalse(Logic.waitUsesAlarm(""))
    }

    @Test fun volumeStepsFromCurrentAndWifiNameAndApps() {
        assertEquals(13, Logic.adjustedVolume(12, 15, up = true))
        assertEquals(11, Logic.adjustedVolume(12, 15, up = false))
        assertEquals(15, Logic.adjustedVolume(15, 15, up = true))
        assertEquals(140, Logic.restoredBrightness(-1))
        assertEquals(40, Logic.restoredBrightness(40))
        assertTrue(Logic.wifiNameMatches("", "cafe"))
        assertTrue(Logic.wifiNameMatches("Home", "\"home\""))
        assertFalse(Logic.wifiNameMatches("Home", "cafe"))
        assertFalse(Logic.wifiNameMatches("Home", null))
        assertFalse(Logic.wifiNameMatches("Home", "<unknown ssid>"))
        val apps = (1..201).map { AppEntry("アプリ$it", "pkg$it") }
        assertEquals(200, Logic.visibleApps(apps, "").size)
        assertEquals("pkg201", Logic.visibleApps(apps, "アプリ201").single().pkg)
        assertEquals("Webに送るは https だけ使えます。", configurationError(TriggerType.HEADSET, "", listOf(ActionItem(ActionType.WEB_REQUEST, "http://example.com"))))
        assertNull(configurationError(TriggerType.HEADSET, "", listOf(ActionItem(ActionType.WEB_REQUEST, "https://example.com"))))
        val place = Macro(1, "家", TriggerType.LOCATION, "arrive@1,2", listOf(ActionItem(ActionType.NOTIFICATION)))
        val perms = Engine.PermState(notif = true, dnd = true, write = true, exact = true, usage = true, location = true, calendar = true, bt = true, notiflisten = true, locationAlways = false)
        assertTrue("location_always" in missingPermKeys(listOf(place), perms))
        assertTrue(Logic.cableUnplugged(1 or 2))
        assertTrue(Logic.cableUnplugged(2))
        assertFalse(Logic.cableUnplugged(4))
        assertFalse(Logic.cableUnplugged(0))
        assertFalse(Logic.nfcMatches("", "ABCD"))
        assertTrue(Logic.nfcMatches("abcd", "ABCD"))
        assertFalse(Logic.nfcMatches("AAAA", "ABCD"))
        assertEquals("NFCタグをかざして覚えてください。", configurationError(TriggerType.NFC, "", listOf(ActionItem(ActionType.NOTIFICATION))))
        assertEquals(TriggerType.CHARGING_START.part, helpTriggerExamples().first().first)
        assertEquals(ActionType.NOTIFICATION.part, helpActionExamples()[0].first)
        assertEquals(ActionType.SPEAK.part, helpActionExamples()[1].first)
        val batteryTile = Logic.tileSummary(Macro(2, "満充電", TriggerType.BATTERY_RISES, "100%", listOf(ActionItem(ActionType.RING, "ほめ言葉"))))
        assertTrue(batteryTile.contains("100%"))
        assertFalse(batteryTile.contains("ほめ言葉"))
    }

    @Test fun dayStrip_fallbackWording() {
        assertTrue(DayLogic.stripText(DayFace.BUSY, fromCalendar = false).contains("曜日と時間帯"))
        assertTrue(DayLogic.stripText(DayFace.OPEN, fromCalendar = true).contains("予定が少なめ"))
    }
    @Test fun exportSensitiveKinds_listsOnlyWhatIsInside() {
        assertTrue(exportSensitiveKinds(listOf(Macro(1, "a", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.NOTIFICATION, "おはよう"))))).isEmpty())
        val kinds = exportSensitiveKinds(listOf(
            Macro(1, "家", TriggerType.WIFI_CONNECTED, "MyHome", listOf(ActionItem(ActionType.WEB_REQUEST, "https://example.com/hook?key=secret"))),
            Macro(2, "場所", TriggerType.LOCATION, "arrive@35.0,139.0@家", listOf(ActionItem(ActionType.COMMAND_RUN, "df")))
        ))
        assertEquals(listOf("Wi-Fi名", "URL（合言葉つきのURLも）", "場所（座標）", "コマンド・スクリプト"), kinds)
    }
    @Test fun wizardState_saverKeepsEveryField() {
        val w = WizardState().apply {
            editingId = 7; trigger = TriggerType.WIFI_CONNECTED.name; param = "MyHome"
            actions = listOf(ActionItem(ActionType.NOTIFICATION, "おかえり"), ActionItem(ActionType.WAIT, ""))
            constraint = ConstraintType.CHARGING.name; constraintParam = "80"; name = "帰宅"; step = 3
        }
        val saver = WizardState.Saver
        val saved = with(saver) { androidx.compose.runtime.saveable.SaverScope { true }.save(w) }
        val back = checkNotNull(saver.restore(checkNotNull(saved)))
        assertEquals(7L, back.editingId); assertEquals("MyHome", back.param); assertEquals(3, back.step)
        assertEquals("80", back.constraintParam); assertEquals("帰宅", back.name)
        assertEquals(w.actions, back.actions)
    }
    @Test fun wizardState_draftIsNewWhenTheEditedMacroIsGone() {
        val w = WizardState().apply { begin(Macro(5, "元", TriggerType.TIME, "07:00", enabled = false)) }
        assertTrue(w.isEditing)
        val kept = w.toDraft(listOf(Macro(5, "元", TriggerType.TIME, "07:00", enabled = false)))
        assertEquals(5L, kept.id); assertFalse(kept.enabled)
        val fresh = w.toDraft(emptyList())
        assertTrue(fresh.enabled)
        assertEquals("元", fresh.name)
    }
    @Test fun homeList_rowIndexFollowsTheListLayout() {
        val macros = (1L..5L).map { Macro(it, "m$it", TriggerType.TIME, "07:00") }
        assertEquals(listOf(1, 2, 3, 4, 5), macros.map { HomeList.macroRowIndex(macros, it.id) })
        assertNull(HomeList.macroRowIndex(macros, 99L))
    }
    @Test fun palette_followsTheDarkFlag() {
        try {
            Palette.applyDark(false)
            val lightPine = Palette.Pine
            Palette.applyDark(true)
            assertEquals(androidx.compose.ui.graphics.Color(0xFFA4E3C6), Palette.Pine)
            assertEquals(androidx.compose.ui.graphics.Color(0xFF102722), Palette.OnSolid)
            assertTrue(lightPine != Palette.Pine)
            Palette.applyDark(false)
            assertEquals(lightPine, Palette.Pine)
            assertEquals(androidx.compose.ui.graphics.Color.White, Palette.OnSolid)
        } finally {
            Palette.applyDark(false)
        }
    }

    @Test
    fun placeTemplates_haveNoSampleCoordinates() {
        val place = Templates.filter { it.trigger == TriggerType.LOCATION || it.trigger == TriggerType.SUN_EVENT }
        assertEquals(4, place.size)
        place.forEach {
            assertEquals(false, "@" in it.param)
            assertEquals("きっかけの場所を設定してください。", configurationError(it.trigger, it.param, it.actions))
        }
    }

    @Test
    fun permGuideTitle_matchesCount() {
        assertEquals("準備できたよ", permGuideTitle(0))
        assertEquals("あと1つだけ", permGuideTitle(1))
        assertEquals("あと3つ", permGuideTitle(3))
    }
    // Android 12 以降で FLAG_INCLUDE_LOCATION_INFO なし・許可不足だと SSID が伏せられる。伏せられた名前では照合しない
    @Test fun wifiSsid_redactedAndReadable() {
        assertNull(Logic.cleanSsid(null))
        assertNull(Logic.cleanSsid("<unknown ssid>"))
        assertNull(Logic.cleanSsid("\"<unknown ssid>\""))
        assertNull(Logic.cleanSsid("\"\""))
        assertEquals("MyHome", Logic.cleanSsid("\"MyHome\""))
        assertEquals("My \"Home\"", Logic.cleanSsid("\"My \"Home\"\""))
        assertTrue(Logic.wifiNameMatches("myhome", "\"MyHome\""))
        assertFalse(Logic.wifiNameMatches("MyHome", "<unknown ssid>"))
        assertFalse(Logic.wifiNameMatches("MyHome", "\"Cafe\""))
        // 名前が空なら、伏せられていても動く（どのWi-Fiでも）
        assertTrue(Logic.wifiNameMatches("", "<unknown ssid>"))
    }

    @Test fun missingPermKeys_namedWifi() {
        val all = Engine.PermState(notif = true, dnd = true, write = true, exact = true, usage = true, location = true, calendar = true, bt = true, notiflisten = true)
        val named = Macro(1, "帰宅", TriggerType.WIFI_CONNECTED, "MyHome", listOf(ActionItem(ActionType.VIBRATE)))
        val any = named.copy(triggerParam = "")
        assertTrue(Logic.needsWifiName(named)); assertFalse(Logic.needsWifiName(any))
        assertTrue(missingPermKeys(listOf(named), all).isEmpty())
        // 名前なしは SSID を読まないので位置情報は要らない
        assertTrue(missingPermKeys(listOf(any), all.copy(location = false, locationAlways = false, locationOn = false)).isEmpty())
        assertEquals(setOf("location_always"), missingPermKeys(listOf(named), all.copy(locationAlways = false)))
        assertEquals(setOf("location_service"), missingPermKeys(listOf(named), all.copy(locationOn = false)))
        assertEquals(setOf("wifi", "location_always"), missingPermKeys(listOf(named), all.copy(location = false, locationAlways = false)))
        // 場所の自動化と一緒なら、位置情報の行は1つにまとめる
        val place = Macro(2, "家", TriggerType.LOCATION, "arrive@1,2", listOf(ActionItem(ActionType.VIBRATE)))
        assertEquals(setOf("location", "location_always"), missingPermKeys(listOf(named, place), all.copy(location = false, locationAlways = false)))
    }

    // カードの「設定が要る：◯◯」に内部のキー名がそのまま出ないこと。足りない許可を全部出して、どのキーにも呼び名がある
    @Test fun permKeyLabel_coversEveryKey() {
        val none = Engine.PermState(
            notif = false, dnd = false, write = false, exact = false, usage = false, location = false, calendar = false,
            bt = false, notiflisten = false, monitoring = false, locationAlways = false, locationOn = false
        )
        val everyAction = ActionType.entries.map { ActionItem(it) }
        val macros = TriggerType.entries.mapIndexed { i, t -> Macro(i.toLong(), t.name, t, "x", everyAction) }
        // 場所の許可と一緒だと "wifi" は "location" にまとめられるので、名前つき Wi-Fi だけの組も見る
        val wifiOnly = listOf(Macro(99, "帰宅", TriggerType.WIFI_CONNECTED, "MyHome", listOf(ActionItem(ActionType.VIBRATE))))
        val keys = missingPermKeys(macros, none) + missingPermKeys(wifiOnly, none)
        assertTrue("location_always" in keys)
        keys.forEach { assertFalse("呼び名がないキー: $it", permKeyLabel(it) == it) }
        assertEquals("位置情報の常時許可", permKeyLabel("location_always"))
    }
}
