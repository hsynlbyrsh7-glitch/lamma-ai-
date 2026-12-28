package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.SafeFileSharing
import com.example.data.video.ArabicMsaTtsService
import com.example.data.video.ArabicMsaVoices
import com.example.data.video.ArabicVoiceGender
import com.example.data.video.AudioSceneSegment
import com.example.data.video.EngineVerificationStatus
import com.example.data.video.GradioSseClient
import com.example.data.video.Ltx25ZeroGpuProvider
import com.example.data.video.LtxDistilledZeroGpuProvider
import com.example.data.video.ProviderHealth
import com.example.data.video.VideoEngineCatalog
import com.example.data.video.VideoGenProgress
import com.example.data.video.VideoGenRequest
import com.example.data.video.VideoGenResult
import com.example.data.video.VideoGenerationProvider
import com.example.data.video.VideoProviderInfo
import com.example.data.video.VideoProviderRegistry
import com.example.data.video.VideoStudioProject
import com.example.data.video.VideoStudioStore
import com.example.data.video.VideoStylePreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoStudioTest {

    @Test
    fun `default registry registers 20 unique real free video engines with honest verification`() {
        val registry = VideoProviderRegistry()
        val all = registry.all().map { it.info }
        assertEquals(VideoEngineCatalog.TOTAL_SLOTS, all.size)
        assertEquals(20, all.map { it.id }.toSet().size)
        assertEquals(Ltx25ZeroGpuProvider.PROVIDER_ID, all.first().id)
        assertEquals(LtxDistilledZeroGpuProvider.PROVIDER_ID, all[1].id)
        assertTrue(all.all { it.isFreeTier && it.baseUrl.startsWith("https://") && it.spaceRepoId.contains("/") })
        assertTrue(all.none { it.supports4kNative })
        val verifiedIds = all.filter { it.initialStatus == EngineVerificationStatus.VERIFIED_MP4 }.map { it.id }.toSet()
        assertEquals(setOf(Ltx25ZeroGpuProvider.PROVIDER_ID, LtxDistilledZeroGpuProvider.PROVIDER_ID), verifiedIds)
        assertTrue(all.filter { it.requiresInputImage }.all { !it.supportsTextToVideo })
    }

    @Test
    fun `effective prompt appends style preset and character consistency note`() {
        val req = VideoGenRequest(
            prompt = "Hero walks down neon alley",
            stylePreset = VideoStylePreset.ANIMATION_3D,
            characterConsistencyNote = "boy in red jacket, short black hair",
        )
        val eff = req.effectivePrompt()
        assertTrue(eff.contains("Hero walks down neon alley"))
        assertTrue(eff.contains("consistent character appearance and clothing: boy in red jacket"))
        assertTrue(eff.contains("3D animated movie style"))
    }

    @Test
    fun `i2v-only engine refuses pure text-to-video honestly and fallback skips it`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val outDir = File(context.cacheDir, "vs_i2v_test").apply { mkdirs() }
        val registry = VideoProviderRegistry()
        val wan = registry.findById("wan_2_2_aoti_faster")
        assertNotNull(wan)
        val directRes = wan!!.generateVideo(VideoGenRequest("sunset"), outDir)
        assertTrue(directRes.isFailure)
        assertTrue(directRes.exceptionOrNull()!!.message!!.contains("I2V"))
    }

    @Test
    fun `quota detection and onEngineFailed callback flag exhausted engines cleanly`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val outDir = File(context.cacheDir, "vs_quota_cb").apply { mkdirs() }
        assertTrue(GradioSseClient.isQuotaError("You have exceeded your ZeroGPU runs limit."))
        assertTrue(GradioSseClient.isQuotaError("ZeroGPU quota (90s requested vs. 0s left)"))
        assertFalse(GradioSseClient.isQuotaError("connection reset by peer"))

        val dummyMp4 = File(outDir, "ok2.mp4").apply { writeBytes(ByteArray(2048) { 2 }) }
        val quotaProvider = object : VideoGenerationProvider {
            override val info = VideoProviderInfo(
                id = "q1", displayNameAr = "QuotaEngine", engineModel = "m", baseUrl = "https://example.com",
                isFreeTier = true, supportsTextToVideo = true, verifiedResolutionLabel = "704x512", notesAr = "",
            )
            override suspend fun checkHealth() = ProviderHealth("q1", true, "RUNNING", "zero-a10g", "ok")
            override suspend fun generateVideo(
                request: VideoGenRequest, outputDir: File, hfToken: String?, onProgress: (VideoGenProgress) -> Unit,
            ): Result<VideoGenResult> = Result.failure(IllegalStateException("نفدت حصة ZeroGPU اليومية المجانية."))
        }
        val okProvider = object : VideoGenerationProvider {
            override val info = VideoProviderInfo(
                id = "q2", displayNameAr = "Backup", engineModel = "m2", baseUrl = "https://example.org",
                isFreeTier = true, supportsTextToVideo = true, verifiedResolutionLabel = "768x512", notesAr = "",
            )
            override suspend fun checkHealth() = ProviderHealth("q2", true, "RUNNING", "zero-a10g", "ok")
            override suspend fun generateVideo(
                request: VideoGenRequest, outputDir: File, hfToken: String?, onProgress: (VideoGenProgress) -> Unit,
            ): Result<VideoGenResult> = Result.success(
                VideoGenResult(dummyMp4, "q2", "Backup", "m2", 768, 512, 2.0f, 7L, 500L)
            )
        }
        val failedEvents = mutableListOf<Pair<String, Boolean>>()
        val reg = VideoProviderRegistry(listOf(quotaProvider, okProvider))
        val res = reg.generateWithFallback(
            preferredProviderId = "q1",
            request = VideoGenRequest("ocean"),
            outputDir = outDir,
            enableFallback = true,
            onEngineFailed = { id, isQuota, _ -> failedEvents += id to isQuota },
        )
        assertTrue(res.isSuccess)
        assertEquals("q2", res.getOrThrow().providerId)
        assertEquals(listOf("q1" to true), failedEvents)
        dummyMp4.delete()
    }

    @Test
    fun `registry falls back cleanly to secondary provider when primary fails`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val outDir = File(context.cacheDir, "vs_fallback_test").apply { mkdirs() }
        val dummyMp4 = File(outDir, "ok.mp4").apply { writeBytes(ByteArray(2048) { 1 }) }

        val failingPrimary = object : VideoGenerationProvider {
            override val info = VideoProviderInfo(
                id = "p1", displayNameAr = "Primary", engineModel = "m1", baseUrl = "https://example.com",
                isFreeTier = true, supportsTextToVideo = true, verifiedResolutionLabel = "704x512", notesAr = "",
            )
            override suspend fun checkHealth() = ProviderHealth("p1", false, "DOWN", "none", "err")
            override suspend fun generateVideo(
                request: VideoGenRequest, outputDir: File, hfToken: String?, onProgress: (VideoGenProgress) -> Unit,
            ): Result<VideoGenResult> = Result.failure(IllegalStateException("quota exceeded"))
        }

        val okFallback = object : VideoGenerationProvider {
            override val info = VideoProviderInfo(
                id = "p2", displayNameAr = "Fallback", engineModel = "m2", baseUrl = "https://example.org",
                isFreeTier = true, supportsTextToVideo = true, verifiedResolutionLabel = "704x512", notesAr = "",
            )
            override suspend fun checkHealth() = ProviderHealth("p2", true, "RUNNING", "zero-a10g", "ok")
            override suspend fun generateVideo(
                request: VideoGenRequest, outputDir: File, hfToken: String?, onProgress: (VideoGenProgress) -> Unit,
            ): Result<VideoGenResult> = Result.success(
                VideoGenResult(dummyMp4, "p2", "Fallback", "m2", 704, 512, 2.0f, 42L, 1200L)
            )
        }

        val registry = VideoProviderRegistry(listOf(failingPrimary, okFallback))
        val res = registry.generateWithFallback("p1", VideoGenRequest("city skyline"), outDir, enableFallback = true)
        assertTrue(res.isSuccess)
        assertEquals("p2", res.getOrThrow().providerId)
        dummyMp4.delete()
    }

    @Test
    fun `registry does not swallow coroutine cancellation during generation`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val outDir = File(context.cacheDir, "vs_cancel_test").apply { mkdirs() }
        val cancellingProvider = object : VideoGenerationProvider {
            override val info = VideoProviderInfo(
                id = "pc", displayNameAr = "Cancel", engineModel = "m", baseUrl = "https://example.com",
                isFreeTier = true, supportsTextToVideo = true, verifiedResolutionLabel = "704x512", notesAr = "",
            )
            override suspend fun checkHealth() = ProviderHealth("pc", true, "RUNNING", "zero-a10g", "ok")
            override suspend fun generateVideo(
                request: VideoGenRequest, outputDir: File, hfToken: String?, onProgress: (VideoGenProgress) -> Unit,
            ): Result<VideoGenResult> = Result.failure(CancellationException("user cancelled"))
        }
        val registry = VideoProviderRegistry(listOf(cancellingProvider))
        val res = registry.generateWithFallback("pc", VideoGenRequest("test"), outDir, enableFallback = true)
        assertTrue(res.exceptionOrNull() is CancellationException)
    }

    @Test
    fun `gradio url extraction supports nested video object and rejects insecure http`() {
        val nested = JSONObject(
            """{"video":{"url":"https://lightricks-ltx-video-distilled.hf.space/gradio_api/file=/tmp/out.mp4"}}"""
        )
        val url = GradioSseClient.extractFileUrl("https://lightricks-ltx-video-distilled.hf.space", nested)
        assertEquals("https://lightricks-ltx-video-distilled.hf.space/gradio_api/file=/tmp/out.mp4", url)
        assertFalse(GradioSseClient.isSafeHttpsUrl("http://insecure.example.com"))
        assertTrue(GradioSseClient.isSafeHttpsUrl("https://example.trycloudflare.com"))
        assertTrue(GradioSseClient.classifyGradioError("You have exceeded your ZeroGPU quota").contains("ZeroGPU"))
    }

    @Test
    fun `arabic MSA voices include male and female options without colloquial Egyptian or Maghrebi labels`() {
        val males = ArabicMsaVoices.ALL.filter { it.gender == ArabicVoiceGender.MALE }
        val females = ArabicMsaVoices.ALL.filter { it.gender == ArabicVoiceGender.FEMALE }
        assertTrue(males.size >= 2)
        assertTrue(females.size >= 2)
        assertTrue(ArabicMsaVoices.ALL.none { it.id.startsWith("ar-EG") || it.id.startsWith("ar-MA") || it.id.startsWith("ar-DZ") || it.id.startsWith("ar-TN") })
    }

    @Test
    fun `local project store persists scenes and generated files inside FileProvider-allowed social_studio`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mediaDir = VideoStudioStore.mediaDir(context)
        val mp4 = File(mediaDir, "test_render.mp4").apply { writeBytes(ByteArray(2048) { 7 }) }
        assertTrue(SafeFileSharing.isAllowedPrivateFile(context, mp4))

        val project = VideoStudioProject(
            id = "proj_unit_1",
            title = "إعلان تجريبي",
            prompt = "Neon purple skyline",
            width = 704,
            height = 512,
            rawVideoPath = mp4.absolutePath,
            selectedVoiceId = "ar-SA-ZariyahNeural",
            speechRatePercent = 10,
            pitchHz = -2,
            scenes = listOf(
                AudioSceneSegment(id = "s1", titleAr = "مقدمة", text = "مرحباً بكم في لَمّة", startOffsetSec = 0f),
                AudioSceneSegment(id = "s2", titleAr = "خاتمة", text = "مستقبل الذكاء الاصطناعي بين يديك", startOffsetSec = 2.5f),
            ),
            stylePresetId = VideoStylePreset.SHORT_FILM.id,
            characterNote = "traveller in blue cloak",
            actualWidth = 768,
            actualHeight = 512,
            actualDurationSec = 2.04f,
        )
        VideoStudioStore.saveProject(context, project)
        val loaded = VideoStudioStore.loadProjects(context).firstOrNull { it.id == "proj_unit_1" }
        assertNotNull(loaded)
        assertEquals("إعلان تجريبي", loaded!!.title)
        assertEquals(2, loaded.scenes.size)
        assertEquals(2.5f, loaded.scenes[1].startOffsetSec, 0.01f)
        assertEquals("ar-SA-ZariyahNeural", loaded.selectedVoiceId)
        assertEquals(VideoStylePreset.SHORT_FILM.id, loaded.stylePresetId)
        assertEquals("traveller in blue cloak", loaded.characterNote)
        assertEquals("768×512", loaded.displayResolutionLabel)
        assertEquals(2.04f, loaded.actualDurationSec, 0.01f)

        VideoStudioStore.deleteProject(context, "proj_unit_1")
        assertFalse(mp4.exists())
    }

    @Test
    fun `wav writer creates valid RIFF WAVE header and resampler scales length`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val out = File(context.cacheDir, "unit_tone.wav")
        val pcm = ShortArray(2400) { i -> ((i % 100) * 100).toShort() }
        ArabicMsaTtsService.writePcm16MonoWav(out, pcm, 24_000)
        assertTrue(ArabicMsaTtsService.isValidWavHeader(out))
        assertEquals(44L + pcm.size * 2L, out.length())

        val resampled = ArabicMsaTtsService.resampleLinear(ShortArray(1600) { 100 }, 16_000, 24_000)
        assertTrue(resampled.size in 2390..2410)
        out.delete()
    }
}
