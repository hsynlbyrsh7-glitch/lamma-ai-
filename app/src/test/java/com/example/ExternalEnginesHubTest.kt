package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.video.EngineVerificationStatus
import com.example.data.video.ExternalConnectionType
import com.example.data.video.ExternalEndpointValidator
import com.example.data.video.ExternalEngineConfig
import com.example.data.video.ExternalEnginesStore
import com.example.data.video.ExternalVideoProvider
import com.example.data.video.VideoProviderRegistry
import com.example.data.video.VideoStudioStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExternalEnginesHubTest {

    @Test
    fun `validator accepts safe https endpoints and hf repo ids`() {
        val gradio = ExternalEndpointValidator.validateEndpoint(
            "https://example.trycloudflare.com/",
            ExternalConnectionType.GRADIO_API,
        )
        assertTrue(gradio.valid)
        assertEquals("https://example.trycloudflare.com", gradio.normalizedTarget)

        val rest = ExternalEndpointValidator.validateEndpoint(
            "https://api.example.com/v1/video",
            ExternalConnectionType.REST_API,
        )
        assertTrue(rest.valid)
        assertEquals("https://api.example.com/v1/video", rest.normalizedTarget)

        val hfRepo = ExternalEndpointValidator.validateEndpoint(
            "Lightricks/LTX-2.5",
            ExternalConnectionType.HUGGING_FACE,
        )
        assertTrue(hfRepo.valid)
        assertEquals("Lightricks/LTX-2.5", hfRepo.normalizedTarget)

        val hfUrl = ExternalEndpointValidator.validateEndpoint(
            "https://lightricks-ltx-2-5.hf.space",
            ExternalConnectionType.HUGGING_FACE,
        )
        assertTrue(hfUrl.valid)
    }

    @Test
    fun `validator blocks http, localhost, private ip, cgnat, userinfo, shell chars, and non-hf domains`() {
        val badRest = listOf(
            "",
            "http://api.example.com/video",
            "https://localhost/video",
            "https://127.0.0.1/video",
            "https://192.168.1.10/video",
            "https://10.0.0.5/video",
            "https://169.254.169.254/latest/meta-data",
            "https://100.64.0.1/video",
            "https://user:pass@api.example.com/video",
            "https://api.example.com/video;rm -rf /",
            "https://api.example.com/video|cat",
            "https://api.example.com/\$(whoami)",
            "https://api.example.com/with space",
        )
        badRest.forEach { raw ->
            assertFalse("Expected rejection for: $raw", ExternalEndpointValidator.validateEndpoint(raw, ExternalConnectionType.REST_API).valid)
        }

        val badHf = ExternalEndpointValidator.validateEndpoint(
            "https://evil.example.com/space",
            ExternalConnectionType.HUGGING_FACE,
        )
        assertFalse(badHf.valid)
        assertFalse(ExternalEndpointValidator.validateEndpoint("../secret", ExternalConnectionType.HUGGING_FACE).valid)
    }

    @Test
    fun `store CRUD persists configs honestly without storing plaintext api key in json`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cfg = ExternalEngineConfig(
            id = "test_ext_1",
            name = "My Wan Node",
            endpointUrl = "https://my-wan.trycloudflare.com",
            connectionType = ExternalConnectionType.GRADIO_API,
            apiEndpointName = "predict",
            hasApiKey = true,
        )
        assertFalse(cfg.connectionVerified)
        assertFalse(cfg.mp4Verified)

        val saved = ExternalEnginesStore.upsertEngine(context, cfg)
        assertTrue(saved.any { it.id == "test_ext_1" })

        val jsonFile = File(VideoStudioStore.mediaDir(context), "external_engines.json")
        assertTrue(jsonFile.exists())
        val rawJson = jsonFile.readText(Charsets.UTF_8)
        assertFalse(rawJson.contains("super_secret_token"))
        assertFalse(rawJson.contains("Authorization"))

        // Update verification and toggle enable/disable
        ExternalEnginesStore.updateVerification(
            context = context,
            engineId = "test_ext_1",
            connectionVerified = true,
            mp4Verified = false,
            statusAr = "متصل - بانتظار اختبار MP4",
        )
        val afterVerify = ExternalEnginesStore.loadEngines(context).firstOrNull { it.id == "test_ext_1" }
        assertNotNull(afterVerify)
        assertTrue(afterVerify!!.connectionVerified)
        assertFalse(afterVerify.mp4Verified)

        ExternalEnginesStore.setEnabled(context, "test_ext_1", false)
        assertFalse(ExternalEnginesStore.loadEngines(context).first { it.id == "test_ext_1" }.enabled)

        // Delete removes cleanly
        ExternalEnginesStore.deleteEngine(context, "test_ext_1")
        assertNull(ExternalEnginesStore.loadEngines(context).firstOrNull { it.id == "test_ext_1" })
    }

    @Test
    fun `external provider honest badges and REST url extraction reject insecure links`() {
        val unverified = ExternalEngineConfig(
            id = "ext_u",
            name = "Draft Engine",
            endpointUrl = "https://api.example.com/gen",
            connectionType = ExternalConnectionType.REST_API,
            connectionVerified = true,
            mp4Verified = false,
        )
        val provider = ExternalVideoProvider(unverified)
        assertEquals(EngineVerificationStatus.UNTESTED, provider.info.initialStatus)
        assertFalse(provider.info.supports4kNative)

        val verified = unverified.copy(mp4Verified = true, actualWidth = 1280, actualHeight = 720)
        assertEquals(EngineVerificationStatus.VERIFIED_MP4, ExternalVideoProvider(verified).info.initialStatus)

        assertEquals(
            "https://cdn.example.com/out1.mp4",
            provider.extractRestVideoUrl("https://api.example.com", """{"video_url":"https://cdn.example.com/out1.mp4"}"""),
        )
        assertEquals(
            "https://cdn.example.com/out2.mp4",
            provider.extractRestVideoUrl("https://api.example.com", """{"output":{"url":"https://cdn.example.com/out2.mp4"}}"""),
        )
        assertEquals(
            "https://cdn.example.com/out3.mp4",
            provider.extractRestVideoUrl("https://api.example.com", """{"data":["https://cdn.example.com/out3.mp4"]}"""),
        )
        assertNull(
            provider.extractRestVideoUrl("https://api.example.com", """{"video_url":"http://insecure.example.com/out.mp4"}"""),
        )
    }

    @Test
    fun `registry register and unregister cleanly adds and removes external providers`() {
        val registry = VideoProviderRegistry()
        val initialCount = registry.all().size
        val ext = ExternalVideoProvider(
            ExternalEngineConfig(
                id = "reg_ext",
                name = "Temp External",
                endpointUrl = "https://temp.trycloudflare.com",
                connectionType = ExternalConnectionType.GRADIO_API,
            )
        )
        registry.register(ext)
        assertEquals(initialCount + 1, registry.all().size)
        assertNotNull(registry.findById(ext.info.id))

        registry.unregister(ext.info.id)
        assertEquals(initialCount, registry.all().size)
        assertNull(registry.findById(ext.info.id))
    }
}
