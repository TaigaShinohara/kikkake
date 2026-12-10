package com.taigashinohara.kikkake

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// 保存データの保全：読めない一覧を空で上書きして全件失わないこと
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StoreSafetyTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val prefs get() = app.getSharedPreferences("macros", Context.MODE_PRIVATE)

    @Before
    fun reset() {
        for (name in listOf("state", "preferences", "macros")) {
            app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    private fun sample(id: Long, name: String) =
        Macro(id, name, TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.NOTIFICATION, "おはよう")))

    @Test
    fun unreadableListIsPreservedBeforeTheNextSave() {
        val broken = """[{"id":1,"name":"消えては困る","trigger":"TIME""" // 途中で切れた JSON
        prefs.edit().putString("list", broken).commit()
        val store = MacroStore(app)
        assertTrue(store.load().isEmpty())
        assertEquals(listOf(broken), store.corruptBackups())
        assertTrue(StateStore(app).recentRuns().any { it.status == "fail" && it.detail.contains("退避") })

        // 読めないまま新しい自動化を足しても、元データは退避先に残る
        store.add(listOf(sample(0, "新しい自動化")))
        assertEquals(listOf("新しい自動化"), MacroStore(app).load().map { it.name })
        assertEquals(listOf(broken), MacroStore(app).corruptBackups())
    }

    @Test
    fun partiallyBrokenListKeepsTheOriginalWhenSaved() {
        val raw = """[{"id":1,"name":"残る","trigger":"TIME","param":"07:00","actions":[]},{"id":2,"name":"未知のきっかけ","trigger":"NO_SUCH"}]"""
        prefs.edit().putString("list", raw).commit()
        val store = MacroStore(app)
        assertEquals(listOf("残る"), store.load().map { it.name })
        store.update { list -> list.map { it.copy(enabled = false) } }
        assertEquals(listOf(raw), store.corruptBackups())
    }

    @Test
    fun saveWithoutLoadStillPreservesUnreadData() {
        val broken = "{not json"
        prefs.edit().putString("list", broken).commit()
        MacroStore(app).save(listOf(sample(5, "上書き")))
        assertEquals(listOf(broken), MacroStore(app).corruptBackups())
    }

    @Test
    fun healthyListLeavesNoBackupAndBackupsAreCapped() {
        val store = MacroStore(app)
        store.save(listOf(sample(1, "正常")))
        assertEquals(listOf("正常"), store.load().map { it.name })
        assertTrue(store.corruptBackups().isEmpty())

        repeat(5) { i ->
            prefs.edit().putString("list", "broken-$i").commit()
            MacroStore(app).load()
            Thread.sleep(2)
        }
        val backups = MacroStore(app).corruptBackups()
        assertEquals(3, backups.size)
        assertEquals("broken-4", backups.first())
    }

    @Test
    fun notificationListenerOnlyWatchesEnabledNotificationTriggers() {
        val macros = listOf(
            Macro(1, "LINE", TriggerType.NOTIFICATION_POSTED, "jp.naver.line.android|至急", listOf(ActionItem(ActionType.VIBRATE))),
            Macro(2, "止めた", TriggerType.NOTIFICATION_POSTED, "com.example.off|", listOf(ActionItem(ActionType.VIBRATE)), enabled = false),
            Macro(3, "空", TriggerType.NOTIFICATION_POSTED, "", listOf(ActionItem(ActionType.VIBRATE))),
            Macro(4, "時刻", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.VIBRATE)))
        )
        assertEquals(setOf("jp.naver.line.android"), notificationTriggerPackages(macros))
        assertTrue(notificationTriggerPackages(emptyList()).isEmpty())
    }
}
