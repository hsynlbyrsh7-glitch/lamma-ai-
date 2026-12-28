package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.screens.LAMMA_INTRO_DURATION_MS
import com.example.ui.screens.easeInOutQuad
import com.example.ui.screens.easeOutBack
import com.example.ui.screens.easeOutCubic
import com.example.ui.screens.segmentProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LammaIntroExperienceTest {

    @Test
    fun `intro duration is strictly within 3 to 5 seconds`() {
        assertTrue(LAMMA_INTRO_DURATION_MS in 3_000..5_000)
    }

    @Test
    fun `intro keyframe curves clamp and progress smoothly from 0 to 1`() {
        assertEquals(0f, segmentProgress(0f, 0.2f, 0.6f, ::easeOutCubic), 0.001f)
        assertEquals(1f, segmentProgress(0.8f, 0.2f, 0.6f, ::easeOutCubic), 0.001f)
        val mid = segmentProgress(0.4f, 0.2f, 0.6f, ::easeOutCubic)
        assertTrue(mid in 0.5f..0.99f)
        assertEquals(0f, easeInOutQuad(0f), 0.001f)
        assertEquals(1f, easeInOutQuad(1f), 0.001f)
        assertEquals(0f, easeOutBack(0f), 0.001f)
        assertEquals(1f, easeOutBack(1f), 0.001f)
        assertTrue(easeOutBack(0.75f) > 1f) // subtle cinematic overshoot
    }

    @Test
    fun `intro string resources match exact Arabic tagline and skip button label`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("LAMMA AI", context.getString(R.string.intro_brand_title))
        assertEquals("ذكاء يتجاوز الحدود", context.getString(R.string.intro_tagline))
        assertEquals("تخطي المقدمة", context.getString(R.string.intro_skip))
    }
}
