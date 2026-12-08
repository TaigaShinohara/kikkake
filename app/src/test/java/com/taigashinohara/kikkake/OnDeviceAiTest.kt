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

        override suspend fun downloadModel(onProgress: (Int) -> Unit) {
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
}
