package com.example

import com.example.data.SocialMediaTemplates
import com.example.data.SocialPlatform
import com.example.data.SocialStudioFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialMediaTemplatesTest {

    @Test
    fun detectsPlatformsFromArabicAndEnglishCommands() {
        assertEquals(
            SocialPlatform.TIKTOK,
            SocialMediaTemplates.detectPlatformFromCommand("أنشئ فيديو إعلانياً لنشره في TikTok")
        )
        assertEquals(
            SocialPlatform.FACEBOOK,
            SocialMediaTemplates.detectPlatformFromCommand("أنشئ منشوراً تسويقياً لفيسبوك مع صورة")
        )
        assertEquals(
            SocialPlatform.INSTAGRAM,
            SocialMediaTemplates.detectPlatformFromCommand("صمم ستوري انستقرام لمنتج جديد")
        )
        assertEquals(
            SocialPlatform.YOUTUBE,
            SocialMediaTemplates.detectPlatformFromCommand("جهز شورتس يوتيوب مع تعليق صوتي")
        )
    }

    @Test
    fun distinguishesVideoVsImageCampaignCommands() {
        assertTrue(SocialMediaTemplates.detectIsVideoCommand("أنشئ فيديو إعلانياً لمنتج مع الصوت والنصوص"))
        assertTrue(SocialMediaTemplates.detectIsVideoCommand("جهز إعلان TikTok Reels"))
        assertFalse(SocialMediaTemplates.detectIsVideoCommand("أنشئ منشوراً تسويقياً لفيسبوك، صمم الصورة واكتب النص"))
    }

    @Test
    fun formatsAndDurationsRespectPlatformSpecs() {
        assertEquals(SocialStudioFormat.TIKTOK_VIDEO, SocialMediaTemplates.defaultFormatFor(SocialPlatform.TIKTOK))
        assertEquals(SocialStudioFormat.FACEBOOK_POST, SocialMediaTemplates.defaultFormatFor(SocialPlatform.FACEBOOK))
        assertEquals(3, SocialMediaTemplates.clampDurationSec(0))
        assertEquals(15, SocialMediaTemplates.clampDurationSec(99))
        assertEquals(8, SocialMediaTemplates.clampDurationSec(8))
        assertTrue(SocialMediaTemplates.formatsFor(SocialPlatform.INSTAGRAM).size >= 2)
    }
}
