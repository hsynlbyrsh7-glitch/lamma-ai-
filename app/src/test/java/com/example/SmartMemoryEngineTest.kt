package com.example

import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.SmartMemoryEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartMemoryEngineTest {

    private fun mem(id: String, title: String, content: String, cat: MemoryCategory = MemoryCategory.NOTE) =
        MemoryItem(
            id = id,
            title = title,
            content = content,
            category = cat.name,
        )

    @Test
    fun normalizeArabic_foldsAlefTaMarbutaYaAndRemovesTashkeel() {
        val raw = "  إِعْدَادَاتُ المَدْرَسَةُ الكُبْرَى — أَحْمَدُ  "
        val normalized = SmartMemoryEngine.normalizeArabic(raw)
        assertFalse(normalized.contains("إ"))
        assertFalse(normalized.contains("ة"))
        assertFalse(normalized.contains("ى"))
        assertTrue(normalized.contains("اعدادات"))
        assertTrue(normalized.contains("المدرسه"))
        assertTrue(normalized.contains("الكبري"))
        assertTrue(normalized.contains("احمد"))
    }

    @Test
    fun searchMemories_matchesArabicVariantsAndRanksTitleHigher() {
        val memories = listOf(
            mem("1", "ملاحظة عامة", "أحب العمل على مشروع التطبيق لاحقا"),
            mem("2", "مشروع الإدارة", "خطة إطلاق نسخة جديدة من التطبيق"),
            mem("3", "خطة السفر", "تذكرة طيران إلى طرابلس"),
        )

        val results = SmartMemoryEngine.searchMemories("الاداره", null, memories)
        assertEquals(1, results.size)
        assertEquals("2", results.first().id)

        val projectResults = SmartMemoryEngine.searchMemories("مشروع", null, memories)
        assertEquals("2", projectResults.first().id)
    }

    @Test
    fun retrieveRelevant_boostsQueryOverlapAndOwnerPreferences() {
        val memories = listOf(
            mem("1", "ملاحظة عادية", "تذكير شراء أدوات مكتبية", MemoryCategory.NOTE),
            mem("2", "تفضيل اللهجة", "رد عليا باللهجة الليبية المختصرة دايما", MemoryCategory.PREFERENCE),
            mem("3", "مشروع LAMMA AI", "تطوير محرك المهام الموحد لـ LAMMA AI", MemoryCategory.PROJECT),
            mem("4", "قرار معماري", "عدم تعديل قاعدة Firebase الافتراضية", MemoryCategory.DECISION),
        )

        val ranked = SmartMemoryEngine.retrieveRelevant(
            query = "تطوير محرك المهام",
            memories = memories,
            maxItems = 3,
            projectHints = listOf("LAMMA AI"),
        )
        assertEquals(3, ranked.size)
        assertEquals("3", ranked.first().id)
        assertTrue(ranked.any { it.id == "2" }) // preference stays surfaced
    }

    @Test
    fun isDuplicate_and_buildAuditSummary_detectArabicNormalizedDuplicates() {
        val memories = listOf(
            mem("1", "أسلوب الرد", "استخدم اللهجة الليبية", MemoryCategory.PREFERENCE),
            mem("2", "اسلوب الرد", "استخدم اللهجه الليبيه", MemoryCategory.PREFERENCE),
            mem("3", "فكرة محتوى", "ريلز عن الذكاء الاصطناعي", MemoryCategory.NOTE),
        )

        assertTrue(SmartMemoryEngine.isDuplicate("إسلوب الرد", "استخدم اللهجة الليبية", memories))
        // Ignoring id "1" still matches id "2" (Arabic-normalized duplicate)
        assertTrue(SmartMemoryEngine.isDuplicate("إسلوب الرد", "استخدم اللهجة الليبية", memories, ignoreId = "1"))
        // Ignoring both "1" and "2" via filtering confirms no remaining duplicate
        assertFalse(SmartMemoryEngine.isDuplicate("إسلوب الرد", "استخدم اللهجة الليبية", memories.filter { it.id == "3" }))
        assertFalse(SmartMemoryEngine.isDuplicate("عنوان جديد", "محتوى مختلف تماما", memories))

        val summary = SmartMemoryEngine.buildAuditSummary(memories)
        assertEquals(3, summary.totalMemories)
        assertEquals(2, summary.uniqueMemories)
        assertEquals(1, summary.duplicateGroupCount)
        assertEquals(1, summary.duplicateExtraCount)
        assertTrue(summary.toArabicReport().contains("لم يُحذف أي عنصر تلقائياً"))
    }
}
