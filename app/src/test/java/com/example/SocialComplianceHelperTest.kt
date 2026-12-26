package com.example

import com.example.data.SocialComplianceHelper
import com.example.data.SocialDraft
import com.example.data.SocialDraftStatus
import com.example.data.SocialPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialComplianceHelperTest {

    @Test
    fun flagsXCaptionExceeding280Chars() {
        val longCaption = "أ".repeat(295) + " تواصل معنا"
        val report = SocialComplianceHelper.evaluateCaption("X", longCaption)
        assertFalse(report.withinLimit)
        assertEquals(280, report.maxChars)
        assertTrue(report.warningsAr.any { it.contains("تجاوز الحد") })
    }

    @Test
    fun flagsInstagramHashtagSpamAndMissingCta() {
        val spammy = "عرض رائع " + (1..10).joinToString(" ") { "#tag$it" }
        val report = SocialComplianceHelper.evaluateCaption("INSTAGRAM", spammy)
        assertTrue(report.withinLimit)
        assertEquals(10, report.hashtagCount)
        assertFalse(report.hasCta)
        assertTrue(report.warningsAr.any { it.contains("الهاشتاقات") })
        assertTrue(report.warningsAr.any { it.contains("CTA") })
    }

    @Test
    fun validArabicCaptionWithCtaPassesCleanly() {
        val caption = "توصيل سريع في طرابلس وبنغازي! اطلب الآن عبر رسائل الصفحة #ليبيا #متجر_لمة #تسوق"
        val report = SocialComplianceHelper.evaluateCaption("FACEBOOK", caption)
        assertTrue(report.withinLimit)
        assertTrue(report.hasCta)
        assertEquals(3, report.hashtagCount)
        assertTrue(report.warningsAr.isEmpty())
    }

    @Test
    fun summarizeCalendarCountsAccurately() {
        val drafts = listOf(
            SocialDraft(id = "1", platform = SocialPlatform.FACEBOOK.name, status = SocialDraftStatus.DRAFT.name),
            SocialDraft(id = "2", platform = SocialPlatform.INSTAGRAM.name, status = SocialDraftStatus.DRAFT.name),
            SocialDraft(id = "3", platform = SocialPlatform.YOUTUBE.name, status = SocialDraftStatus.SCHEDULED_LOCAL.name),
            SocialDraft(id = "4", platform = SocialPlatform.TIKTOK.name, status = SocialDraftStatus.SHARED.name),
        )
        val counts = SocialComplianceHelper.summarizeCalendarCounts(drafts)
        assertEquals(2, counts[SocialDraftStatus.DRAFT])
        assertEquals(1, counts[SocialDraftStatus.SCHEDULED_LOCAL])
        assertEquals(1, counts[SocialDraftStatus.SHARED])
        assertEquals(drafts.size, counts.values.sum())
    }
}
