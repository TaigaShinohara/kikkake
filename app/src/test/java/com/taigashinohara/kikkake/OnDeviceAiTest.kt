package com.taigashinohara.kikkake

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// 端末AIの状態機械を、フェイククライアントで実機なしに検証する（ガイドのテストの型）
class OnDeviceAiTest {

    private class FakeClient(
        var statusResult: OnDeviceStatus = OnDeviceStatus.AVAILABLE,
        var statusError: Exception? = null,
        var generateScript: List<Result<String>> = listOf(Result.success("答え"))
    ) : OnDeviceTextClient {
        var checkCalls = 0
        var generateCalls = 0
        var downloadCalls = 0
        private var generateIndex = 0

        override suspend fun checkStatus(): OnDeviceStatus {
            checkCalls++
            statusError?.let { throw it }
            return statusResult
        }

        override suspend fun downloadModel(onProgress: (Int) -> Unit, onTotalBytes: (Long) -> Unit) {
            downloadCalls++
            onProgress(50)
            onProgress(100)
        }

        override suspend fun generate(prompt: String): String {
            generateCalls++
            val r = generateScript[minOf(generateIndex, generateScript.size - 1)]
            generateIndex++
            return r.getOrThrow()
        }
    }

    private class Rig(val client: FakeClient) {
        var cached: OnDeviceStatus? = null
        var savedError: String = ""
        val ai = OnDeviceAi(
            client = client,
            loadCachedStatus = { cached },
            saveCachedStatus = { cached = it },
            saveErrorDetail = { savedError = it },
            sleeper = {}
        )
    }

    @Test fun available_generatesAnswer() = runBlocking {
        val rig = Rig(FakeClient())
        assertEquals("答え", rig.ai.generate("質問"))
        assertEquals(1, rig.client.generateCalls)
        assertEquals(OnDeviceStatus.AVAILABLE, rig.cached)
    }

    @Test fun needsDownload_neverGenerates_andGuidesToSettings() = runBlocking {
        val rig = Rig(FakeClient(statusResult = OnDeviceStatus.NEEDS_DOWNLOAD))
        assertNull(rig.ai.generate("質問"))
        assertEquals(0, rig.client.generateCalls)
        assertEquals(0, rig.client.downloadCalls) // 通常フローで勝手にDLしない
        assertTrue(rig.savedError.contains("未ダウンロード"))
    }

    @Test fun checkFailed_probesGeneration_andPromotes() = runBlocking {
        val rig = Rig(FakeClient(statusError = RuntimeException("check boom")))
        assertEquals("答え", rig.ai.generate("質問"))
        assertEquals(1, rig.client.generateCalls)
        assertEquals(OnDeviceStatus.AVAILABLE, rig.cached) // probe 成功で使えるに昇格
    }

    @Test fun generationFailure_retriesOnce_thenSucceeds() = runBlocking {
        val rig = Rig(FakeClient(generateScript = listOf(Result.failure(RuntimeException("aicore init")), Result.success("2回目の答え"))))
        assertEquals("2回目の答え", rig.ai.generate("質問"))
        assertEquals(2, rig.client.generateCalls)
    }

    @Test fun generationFailure_twice_returnsNull_andKeepsDetail() = runBlocking {
        val rig = Rig(FakeClient(generateScript = listOf(Result.failure(RuntimeException("x")), Result.failure(RuntimeException("y")))))
        assertNull(rig.ai.generate("質問"))
        assertEquals(2, rig.client.generateCalls) // 再試行は1回だけ
        assertTrue(rig.ai.lastErrorDetail!!.contains("生成"))
    }

    @Test fun backgroundBlocked_noRetry_andFlagged() = runBlocking {
        val rig = Rig(FakeClient(generateScript = listOf(Result.failure(BackgroundUseBlockedException()), Result.success("答え"))))
        assertNull(rig.ai.generate("質問"))
        assertEquals(1, rig.client.generateCalls)
        assertTrue(rig.ai.backgroundBlocked)
        assertEquals("答え", rig.ai.generate("質問")) // 前面で呼び直せば答え、印は消える
        assertTrue(!rig.ai.backgroundBlocked)
    }

    @Test fun cachedUnavailable_skipsRecheck() = runBlocking {
        val rig = Rig(FakeClient())
        rig.cached = OnDeviceStatus.UNAVAILABLE
        assertEquals(OnDeviceStatus.UNAVAILABLE, rig.ai.status())
        assertEquals(0, rig.client.checkCalls)
        assertNull(rig.ai.generate("質問"))
    }

    @Test fun tooLongPrompt_rejectedWithoutClientCalls() = runBlocking {
        val rig = Rig(FakeClient())
        assertNull(rig.ai.generate("あ".repeat(OnDeviceAi.MAX_PROMPT_CHARS + 1)))
        assertEquals(0, rig.client.generateCalls)
        assertTrue(rig.savedError.contains("長すぎ"))
    }

    @Test fun prepareModel_downloadsAndMarksAvailable() = runBlocking {
        val rig = Rig(FakeClient(statusResult = OnDeviceStatus.NEEDS_DOWNLOAD))
        val progresses = mutableListOf<Int>()
        assertTrue(rig.ai.prepareModel { progresses.add(it) })
        assertEquals(1, rig.client.downloadCalls)
        assertEquals(listOf(50, 100), progresses)
        assertEquals(OnDeviceStatus.AVAILABLE, rig.cached)
    }

    // 進捗が止まったダウンロードは打ち切って失敗にする（全体の時間では切らない）
    @Test fun prepareModel_stalledDownload_failsWithDetail() = runBlocking {
        val stuck = object : OnDeviceTextClient {
            override suspend fun checkStatus() = OnDeviceStatus.NEEDS_DOWNLOAD
            override suspend fun downloadModel(onProgress: (Int) -> Unit, onTotalBytes: (Long) -> Unit) {
                onProgress(10)
                kotlinx.coroutines.awaitCancellation()
            }
            override suspend fun generate(prompt: String) = ""
        }
        var saved: OnDeviceStatus? = null
        var error = ""
        val ai = OnDeviceAi(stuck, saveCachedStatus = { saved = it }, saveErrorDetail = { error = it }, downloadStallTimeoutMs = 200)
        assertEquals(false, ai.prepareModel {})
        assertNull(saved)
        assertTrue(error, error.contains("進まなく"))
    }

    // 進捗が続いていれば、止まり判定の時間を超えても打ち切らない
    @Test fun prepareModel_slowButProgressing_succeeds() = runBlocking {
        val slow = object : OnDeviceTextClient {
            override suspend fun checkStatus() = OnDeviceStatus.NEEDS_DOWNLOAD
            override suspend fun downloadModel(onProgress: (Int) -> Unit, onTotalBytes: (Long) -> Unit) {
                onTotalBytes(2_000_000_000L)
                for (p in 1..10) { kotlinx.coroutines.delay(60); onProgress(p * 10) }
            }
            override suspend fun generate(prompt: String) = ""
        }
        var total = 0L
        val ai = OnDeviceAi(slow, downloadStallTimeoutMs = 200)
        assertTrue(ai.prepareModel(onProgress = {}, onTotalBytes = { total = it }))
        assertEquals(2_000_000_000L, total)
    }

    @Test fun close_closesClient() {
        var closed = false
        val c = object : OnDeviceTextClient {
            override suspend fun checkStatus() = OnDeviceStatus.AVAILABLE
            override suspend fun downloadModel(onProgress: (Int) -> Unit, onTotalBytes: (Long) -> Unit) {}
            override suspend fun generate(prompt: String) = ""
            override fun close() { closed = true }
        }
        OnDeviceAi(c).use { }
        assertTrue(closed)
    }

    // 判定キャッシュの期限：「使えない」も1日で確かめ直す。AICore が更新されたら期限内でも確かめ直す
    @Test fun cacheFresh_expiresAndFollowsAicoreUpdates() {
        val day = 24L * 60 * 60 * 1000
        val t0 = 1_000_000L
        assertTrue(OnDeviceAi.cacheFresh(OnDeviceStatus.UNAVAILABLE, t0, "1:1", t0 + day - 1, "1:1"))
        assertEquals(false, OnDeviceAi.cacheFresh(OnDeviceStatus.UNAVAILABLE, t0, "1:1", t0 + day, "1:1"))
        assertEquals(false, OnDeviceAi.cacheFresh(OnDeviceStatus.UNAVAILABLE, t0, "1:1", t0 + 1, "2:5"))
        assertEquals(false, OnDeviceAi.cacheFresh(OnDeviceStatus.NEEDS_DOWNLOAD, t0, "", t0 + 60L * 60 * 1000, ""))
        assertTrue(OnDeviceAi.cacheFresh(OnDeviceStatus.AVAILABLE, t0, "", t0 + 6 * day, ""))
        assertEquals(false, OnDeviceAi.cacheFresh(OnDeviceStatus.AVAILABLE, t0, "", t0 + 7 * day, ""))
        assertEquals(false, OnDeviceAi.cacheFresh(OnDeviceStatus.CHECK_FAILED, t0, "", t0 + 1, ""))
        // 時刻の記録が無い古いキャッシュ（前の版で保存したもの）は確かめ直す
        assertEquals(false, OnDeviceAi.cacheFresh(OnDeviceStatus.UNAVAILABLE, 0L, "", t0, ""))
    }
}
