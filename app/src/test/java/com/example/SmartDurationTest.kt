package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.video.DurationMode
import com.example.data.video.EditableReferenceScene
import com.example.data.video.Ltx25ZeroGpuProvider
import com.example.data.video.LtxDistilledZeroGpuProvider
import com.example.data.video.ProviderHealth
import com.example.data.video.ReferenceCameraPreset
import com.example.data.video.ReferenceScriptSplitter
import com.example.data.video.ReferenceVideoProject
import com.example.data.video.ReferenceVideoStore
import com.example.data.video.SmartDurationResolver
import com.example.data.video.VideoGenProgress
import com.example.data.video.VideoGenRequest
import com.example.data.video.VideoGenResult
import com.example.data.video.VideoGenerationProvider
import com.example.data.video.VideoProviderInfo
import com.example.data.video.VideoProviderRegistry
import com.example.data.video.VideoStudioProject
import com.example.data.video.VideoStudioStore
import com.example.data.video.VideoStylePreset
import com.example.ui.screens.SmartDurationControlCard
import com.example.ui.theme.LammaAiTheme
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartDurationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val ltx25Info = Ltx25ZeroGpuProvider().info
    private val ltxDistilledInfo = LtxDistilledZeroGpuProvider().info

    private fun fakeProviderInfo(
        id: String,
        minSec: Float,
        maxSec: Float,
        nativeAuto: Boolean = false,
    ) = VideoProviderInfo(
        id = id,
        displayNameAr = id,
        engineModel = id,
        baseUrl = "https://example.com",
        isFreeTier = true,
        supportsTextToVideo = true,
        verifiedResolutionLabel = "704x512",
        notesAr = "",
        minDurationSec = minSec,
        maxDurationSec = maxSec,
        supportsNativeAutoDuration = nativeAuto,
    )

    @Test
    fun `static quick shot chooses shortest suitable duration within provider bounds`() {
        val ltxEst = SmartDurationResolver.resolve(
            prompt = "static minimalist logo reveal",
            provider = ltx25Info,
            mode = DurationMode.AUTO_SMART,
        )
        assertEquals(1.0f, ltxEst.selectedSeconds, 0.01f)
        assertTrue(ltxEst.usesNativeApiAutoDuration)

        val zeroScopeInfo = fakeProviderInfo("zeroscope", minSec = 2.0f, maxSec = 4.0f, nativeAuto = false)
        val zsEst = SmartDurationResolver.resolve(
            prompt = "لقطة سريعة ثابتة لشعار",
            provider = zeroScopeInfo,
            mode = DurationMode.AUTO_SMART,
        )
        assertEquals(2.0f, zsEst.selectedSeconds, 0.01f)
        assertTrue(zsEst.wasClampedToProviderBounds)
        assertFalse(zsEst.usesNativeApiAutoDuration)
    }

    @Test
    fun `complex multi-beat scene exceeds 5s on longer engines and clamps cleanly on 4s or 5s engines`() {
        val richPrompt = "A traveler runs through the crowded rainy market, then opens a glowing wooden door, while the drone camera orbits in slow motion and reveals a sunrise city"
        val ext10s = fakeProviderInfo("external_10s", minSec = 1.0f, maxSec = 10.0f)
        val extEst = SmartDurationResolver.resolve(
            prompt = richPrompt,
            provider = ext10s,
            mode = DurationMode.AUTO_SMART,
            stylePreset = VideoStylePreset.SHORT_FILM,
            cameraPreset = ReferenceCameraPreset.ORBIT,
        )
        assertTrue("Expected > 5s on 10s engine, got ${extEst.selectedSeconds}", extEst.selectedSeconds > 5.0f)
        assertTrue(extEst.selectedSeconds <= 10.0f)
        assertFalse(extEst.usesNativeApiAutoDuration)

        val ltx25Est = SmartDurationResolver.resolve(
            prompt = richPrompt,
            provider = ltx25Info,
            mode = DurationMode.AUTO_SMART,
            stylePreset = VideoStylePreset.SHORT_FILM,
            cameraPreset = ReferenceCameraPreset.ORBIT,
        )
        assertEquals(5.0f, ltx25Est.selectedSeconds, 0.01f)
        assertTrue(ltx25Est.wasClampedToProviderBounds)
        assertTrue(ltx25Est.usesNativeApiAutoDuration)

        val cap4s = fakeProviderInfo("cap_4s", minSec = 1.0f, maxSec = 4.0f)
        val cap4Est = SmartDurationResolver.resolve(
            prompt = richPrompt,
            provider = cap4s,
            mode = DurationMode.AUTO_SMART,
            stylePreset = VideoStylePreset.SHORT_FILM,
        )
        assertEquals(4.0f, cap4Est.selectedSeconds, 0.01f)
    }

    @Test
    fun `explicit duration in Arabic or English prompt is honored and clamped`() {
        val arEst = SmartDurationResolver.resolve(
            prompt = "مشهد غروب هادئ على البحر مدته 3 ثوانٍ",
            provider = ltxDistilledInfo,
            mode = DurationMode.AUTO_SMART,
        )
        assertEquals(3.0f, arEst.selectedSeconds, 0.01f)

        val enEst = SmartDurationResolver.resolve(
            prompt = "Ocean waves rolling smoothly, 7 sec",
            provider = ltxDistilledInfo,
            mode = DurationMode.AUTO_SMART,
        )
        assertEquals(7.0f, enEst.selectedSeconds, 0.01f)

        val clamped = SmartDurationResolver.resolve(
            prompt = "Ocean waves rolling smoothly, 7 sec",
            provider = ltx25Info,
            mode = DurationMode.AUTO_SMART,
        )
        assertEquals(5.0f, clamped.selectedSeconds, 0.01f)
        assertTrue(clamped.wasClampedToProviderBounds)
    }

    @Test
    fun `dialogue expands duration beyond short visual prompt when needed`() {
        val est = SmartDurationResolver.resolve(
            prompt = "Man standing indoors",
            dialogueText = "مرحباً بكم جميعاً في هذا العرض التجريبي القصير جداً لمشروعنا الجديد",
            provider = ltxDistilledInfo,
            mode = DurationMode.AUTO_SMART,
        )
        assertTrue("Expected dialogue to expand duration beyond 2.5s, got ${est.selectedSeconds}", est.selectedSeconds >= 4.0f)
    }

    @Test
    fun `ltx25 payload writes official auto_len boolean at index 7`() {
        val provider = Ltx25ZeroGpuProvider()
        val autoPayload = provider.buildPayload(
            cleanPrompt = "sunset",
            width = 768,
            height = 512,
            durationSeconds = 2.0f,
            seed = 42L,
            useAutoLength = true,
            randomizeSeed = true,
        )
        assertTrue(autoPayload.getBoolean(7))

        val manualPayload = provider.buildPayload(
            cleanPrompt = "sunset",
            width = 768,
            height = 512,
            durationSeconds = 3.5f,
            seed = 42L,
            useAutoLength = false,
            randomizeSeed = false,
        )
        assertFalse(manualPayload.getBoolean(7))
        assertEquals(3.5, manualPayload.getDouble(4), 0.01)
    }

    @Test
    fun `fallback re-resolves Smart Duration per target provider bounds and native support`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val outDir = File(context.cacheDir, "sd_fb_test").apply { mkdirs() }
        val dummyMp4 = File(outDir, "ok.mp4").apply { writeBytes(ByteArray(2048) { 3 }) }

        val capturedRequests = mutableListOf<Pair<String, VideoGenRequest>>()

        val primaryNative = object : VideoGenerationProvider {
            override val info = fakeProviderInfo("native_5s", minSec = 1.0f, maxSec = 5.0f, nativeAuto = true)
            override suspend fun checkHealth() = ProviderHealth("native_5s", true, "RUNNING", "gpu", "ok")
            override suspend fun generateVideo(
                request: VideoGenRequest, outputDir: File, hfToken: String?, onProgress: (VideoGenProgress) -> Unit,
            ): Result<VideoGenResult> {
                capturedRequests += info.id to request
                return Result.failure(IllegalStateException("quota exceeded"))
            }
        }
        val fallbackLocal = object : VideoGenerationProvider {
            override val info = fakeProviderInfo("local_8s", minSec = 0.5f, maxSec = 8.5f, nativeAuto = false)
            override suspend fun checkHealth() = ProviderHealth("local_8s", true, "RUNNING", "gpu", "ok")
            override suspend fun generateVideo(
                request: VideoGenRequest, outputDir: File, hfToken: String?, onProgress: (VideoGenProgress) -> Unit,
            ): Result<VideoGenResult> {
                capturedRequests += info.id to request
                return Result.success(VideoGenResult(dummyMp4, info.id, info.displayNameAr, "m", 704, 512, request.durationSeconds, 1L, 100L))
            }
        }

        val registry = VideoProviderRegistry(listOf(primaryNative, fallbackLocal))
        val res = registry.generateWithFallback(
            preferredProviderId = "native_5s",
            request = VideoGenRequest(
                prompt = "A runner sprints across the desert, then jumps over a dune while the drone orbits in slow motion, 7 sec",
                durationMode = DurationMode.AUTO_SMART,
                useSmartDuration = true,
            ),
            outputDir = outDir,
            enableFallback = true,
        )
        assertTrue(res.isSuccess)
        assertEquals(2, capturedRequests.size)
        // Primary native provider: capped at 5s and native auto_len enabled
        assertEquals(5.0f, capturedRequests[0].second.durationSeconds, 0.01f)
        assertTrue(capturedRequests[0].second.useSmartDuration)
        // Fallback local provider: gets full 7s and native auto_len disabled
        assertEquals(7.0f, capturedRequests[1].second.durationSeconds, 0.01f)
        assertFalse(capturedRequests[1].second.useSmartDuration)
        dummyMp4.delete()
    }

    @Test
    fun `local stores persist durationMode without touching Firebase`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val proj = VideoStudioProject(
            id = "sd_proj_1",
            title = "Smart Duration Test",
            prompt = "calm lake",
            durationSeconds = 3.5f,
            durationModeId = DurationMode.MANUAL.id,
        )
        VideoStudioStore.saveProject(context, proj)
        val loaded = VideoStudioStore.loadProjects(context).firstOrNull { it.id == "sd_proj_1" }
        assertNotNull(loaded)
        assertEquals(DurationMode.MANUAL.id, loaded!!.durationModeId)
        VideoStudioStore.deleteProject(context, "sd_proj_1")

        val refScenes = ReferenceScriptSplitter.splitUserScriptToScenes(
            rawScript = "Static logo\nRunner dashes forward then leaps over a glowing wall",
            provider = ltxDistilledInfo,
        )
        assertEquals(2, refScenes.size)
        assertEquals(DurationMode.AUTO_SMART, refScenes[0].durationMode)
        assertTrue(refScenes[1].durationSec > refScenes[0].durationSec)

        val refProj = ReferenceVideoProject(
            id = "ref_sd_1",
            editableScenes = listOf(
                EditableReferenceScene(
                    id = "sc_1",
                    orderIndex = 1,
                    userEventText = "test",
                    durationSec = 4.0f,
                    durationMode = DurationMode.MANUAL,
                )
            ),
        )
        ReferenceVideoStore.save(context, refProj)
        val loadedRef = ReferenceVideoStore.load(context)
        assertNotNull(loadedRef)
        assertEquals(DurationMode.MANUAL, loadedRef!!.editableScenes.first().durationMode)
        ReferenceVideoStore.clear(context)
    }

    @Test
    fun `SmartDurationControlCard displays both modes badge and toggles manual slider`() {
        val autoEst = SmartDurationResolver.resolve(
            prompt = "quick static portrait",
            provider = ltx25Info,
            mode = DurationMode.AUTO_SMART,
        )
        var lastMode = DurationMode.AUTO_SMART
        composeRule.setContent {
            LammaAiTheme {
                SmartDurationControlCard(
                    estimate = autoEst,
                    manualSliderValue = 1.0f,
                    onSelectMode = { lastMode = it },
                    onManualDurationChange = {},
                    tagPrefix = "test",
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("test_duration_mode_auto_smart").assertIsDisplayed()
        composeRule.onNodeWithTag("test_duration_mode_manual").assertIsDisplayed()
        composeRule.onNodeWithTag("test_selected_duration_badge").assertIsDisplayed()
        composeRule.onNodeWithText("1 ث").assertIsDisplayed()
        composeRule.onNodeWithTag("test_duration_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("test_duration_mode_manual").performClick()
        assertEquals(DurationMode.MANUAL, lastMode)
    }

    @Test
    fun `SmartDurationControlCard shows manual slider respecting engine max bound`() {
        val ext10s = fakeProviderInfo("ext_10s", minSec = 1.0f, maxSec = 10.0f)
        val manualEst = SmartDurationResolver.resolve(
            prompt = "ocean waves",
            provider = ext10s,
            mode = DurationMode.MANUAL,
            manualDurationSec = 7.5f,
        )
        composeRule.setContent {
            LammaAiTheme {
                SmartDurationControlCard(
                    estimate = manualEst,
                    manualSliderValue = 7.5f,
                    onSelectMode = {},
                    onManualDurationChange = {},
                    tagPrefix = "ext",
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("7.5 ث").assertIsDisplayed()
        composeRule.onNodeWithText("10 ث").assertIsDisplayed()
        composeRule.onNodeWithTag("ext_duration_slider").assertIsDisplayed()
    }
}
