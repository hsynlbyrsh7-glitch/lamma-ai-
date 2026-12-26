package com.example

import com.example.data.SocialComplianceHelper
import com.example.data.SocialPlatform
import com.example.data.SocialTeamEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialTeamEngineTest {

    @Test
    fun containsAllEightRequiredSpecialistRolesInOrder() {
        val roles = SocialTeamEngine.eightRoles
        assertEquals(8, roles.size)
        val titles = roles.map { it.titleAr }
        assertTrue(titles.any { it.contains("التخطيط") })
        assertTrue(titles.any { it.contains("البحث") })
        assertTrue(titles.any { it.contains("التصميم") })
        assertTrue(titles.any { it.contains("الفيديو") })
        assertTrue(titles.any { it.contains("التسويق") })
        assertTrue(titles.any { it.contains("النشر") })
        assertTrue(titles.any { it.contains("المتابعة") })
        assertTrue(titles.any { it.contains("التقارير") })
    }

    @Test
    fun fallbackPlanHandlesTikTokVideoAndFacebookPostExamples() {
        val tiktokCmd = "أنشئ فيديو إعلانياً لمنتج، أضف الصوت والنصوص، راجعه، ثم اعرضه عليّ للموافقة قبل نشره في TikTok، وبعد النشر تابع النتائج"
        val tiktokPlan = SocialTeamEngine.buildFallbackPlan(tiktokCmd)
        assertEquals(SocialPlatform.TIKTOK, tiktokPlan.platform)
        assertTrue(tiktokPlan.isVideo)
        assertTrue(tiktokPlan.requiresApprovalBeforePublish)
        assertTrue(tiktokPlan.wantsFollowUpAnalytics)
        assertTrue(tiktokPlan.spec.includeVoiceoverTts)

        val fbCmd = "أنشئ منشوراً تسويقياً لفيسبوك، صمم الصورة، اكتب النص، اعرضه عليّ، ثم انشره وتابع التفاعل"
        val fbPlan = SocialTeamEngine.buildFallbackPlan(fbCmd)
        assertEquals(SocialPlatform.FACEBOOK, fbPlan.platform)
        assertFalse(fbPlan.isVideo)
        assertTrue(fbPlan.requiresApprovalBeforePublish)
        assertTrue(fbPlan.wantsFollowUpAnalytics)
    }

    @Test
    fun finalReportIsHonestAboutProducedFilesAndConnectionState() {
        val plan = SocialTeamEngine.buildFallbackPlan("أنشئ فيديو إعلانياً لمنتج لـ TikTok")
        val comp = SocialComplianceHelper.evaluateCaption(plan.platform.name, plan.caption)
        val disconnectedReport = SocialTeamEngine.formatFinalReport(
            plan = plan,
            posterPath = "/data/poster_tiktok.png",
            videoPath = "/data/ad_tiktok.mp4",
            audioNote = "تم دمج التعليق الصوتي العربي (TTS)",
            compliance = comp,
            accountConnected = false,
        )
        assertTrue(disconnectedReport.contains("poster_tiktok.png"))
        assertTrue(disconnectedReport.contains("ad_tiktok.mp4"))
        assertTrue(disconnectedReport.contains("غير متصل بـ OAuth"))
        assertTrue(disconnectedReport.contains("موافقتك"))

        val connectedReport = SocialTeamEngine.formatFinalReport(
            plan = plan,
            posterPath = "/data/poster_tiktok.png",
            videoPath = "",
            audioNote = "",
            compliance = comp,
            accountConnected = true,
        )
        assertTrue(connectedReport.contains("متصل وجاهز"))
    }
}
