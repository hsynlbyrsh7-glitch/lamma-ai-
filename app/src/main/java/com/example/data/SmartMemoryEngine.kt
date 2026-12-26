package com.example.data

/**
 * Pure-Kotlin intelligent memory engine for LAMMA_BRAIN.
 *
 * Provides:
 * - Arabic normalization (tashkeel, tatweel, alef/ya/ta-marbuta folding).
 * - Relevance-ranked retrieval balancing query overlap, project context,
 *   owner preferences/decisions, and category priority.
 * - Duplicate detection & read-only audit summaries without deleting data.
 */
data class MemoryAuditSummary(
    val totalMemories: Int,
    val uniqueMemories: Int,
    val duplicateGroupCount: Int,
    val duplicateExtraCount: Int,
    val categoryCounts: Map<MemoryCategory, Int>,
) {
    fun toArabicReport(): String = buildString {
        appendLine("فحص ذاكرة LAMMA_BRAIN:")
        appendLine("• إجمالي السجلات: $totalMemories")
        appendLine("• سجلات فريدة: $uniqueMemories")
        appendLine("• مجموعات مكررة محتملة: $duplicateGroupCount ($duplicateExtraCount عنصر إضافي)")
        if (categoryCounts.isNotEmpty()) {
            val top = categoryCounts.entries
                .sortedByDescending { it.value }
                .joinToString(" | ") { "${it.key.labelAr}: ${it.value}" }
            append("• التوزيع: $top")
        }
        if (duplicateExtraCount > 0) {
            append("\n• ملاحظة: لم يُحذف أي عنصر تلقائياً حفاظاً على بياناتك.")
        }
    }.trim()
}

object SmartMemoryEngine {
    private val ARABIC_DIACRITICS = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val NON_WORD_SPLIT = Regex("[^\\p{L}\\p{N}]+")
    private val MULTI_SPACE = Regex("\\s+")

    private val STOP_WORDS = setOf(
        "في", "من", "علي", "على", "الي", "إلى", "عن", "مع", "هذا", "هذه", "ذلك",
        "التي", "الذي", "كان", "يكون", "او", "أو", "ثم", "لكن", "لا", "ما", "هل",
        "ان", "أن", "إن", "كل", "بعد", "قبل", "بين", "عند", "شن", "شنو", "نبي",
        "يا", "لي", "لك", "لنا", "منه", "فيه", "the", "and", "for", "with", "that",
    )

    fun normalizeArabic(raw: String): String {
        if (raw.isBlank()) return ""
        val stripped = ARABIC_DIACRITICS.replace(raw, "")
        val folded = buildString(stripped.length) {
            for (ch in stripped) {
                when (ch) {
                    'أ', 'إ', 'آ', 'ٱ' -> append('ا')
                    'ة' -> append('ه')
                    'ى' -> append('ي')
                    'ؤ' -> append('و')
                    'ئ' -> append('ي')
                    '٠' -> append('0')
                    '١' -> append('1')
                    '٢' -> append('2')
                    '٣' -> append('3')
                    '٤' -> append('4')
                    '٥' -> append('5')
                    '٦' -> append('6')
                    '٧' -> append('7')
                    '٨' -> append('8')
                    '٩' -> append('9')
                    else -> append(ch.lowercaseChar())
                }
            }
        }
        return MULTI_SPACE.replace(folded.trim(), " ")
    }

    fun tokenize(raw: String): Set<String> {
        val norm = normalizeArabic(raw)
        if (norm.isBlank()) return emptySet()
        return NON_WORD_SPLIT.split(norm)
            .map { it.trim() }
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .toSet()
    }

    fun dedupeKey(title: String, content: String): String =
        "${normalizeArabic(title)}|${normalizeArabic(content)}"

    fun isDuplicate(
        title: String,
        content: String,
        existing: List<MemoryItem>,
        ignoreId: String? = null,
    ): Boolean {
        val candidateKey = dedupeKey(title, content)
        return existing.any { item ->
            item.id != ignoreId && dedupeKey(item.title, item.content) == candidateKey
        }
    }

    fun findDuplicateGroups(memories: List<MemoryItem>): List<List<MemoryItem>> =
        memories
            .groupBy { dedupeKey(it.title, it.content) }
            .values
            .filter { it.size > 1 }
            .sortedByDescending { it.size }

    fun searchMemories(
        query: String,
        category: MemoryCategory?,
        memories: List<MemoryItem>,
    ): List<MemoryItem> {
        val filteredByCategory = if (category == null) memories else memories.filter { it.categoryEnum == category }
        val cleanQuery = normalizeArabic(query)
        if (cleanQuery.isBlank()) return filteredByCategory
        val queryTokens = tokenize(cleanQuery)

        return filteredByCategory
            .mapNotNull { mem ->
                val normTitle = normalizeArabic(mem.title)
                val normContent = normalizeArabic(mem.content)
                var score = 0
                if (normTitle.contains(cleanQuery)) score += 12
                if (normContent.contains(cleanQuery)) score += 6
                val memTokens = tokenize("$normTitle $normContent")
                val overlap = queryTokens.count { it in memTokens }
                score += overlap * 3
                if (score > 0) mem to score else null
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    fun retrieveRelevant(
        query: String,
        memories: List<MemoryItem>,
        maxItems: Int = 12,
        projectHints: List<String> = emptyList(),
    ): List<MemoryItem> {
        if (memories.isEmpty() || maxItems <= 0) return emptyList()
        val normQuery = normalizeArabic(query)
        val queryTokens = tokenize(normQuery)
        val projectTokens = projectHints.flatMap { tokenize(it) }.toSet()

        return memories
            .mapIndexed { index, mem ->
                val normTitle = normalizeArabic(mem.title)
                val normContent = normalizeArabic(mem.content)
                val titleTokens = tokenize(normTitle)
                val contentTokens = tokenize(normContent)
                var score = 0.0

                // Direct phrase matches
                if (normQuery.length >= 3) {
                    if (normTitle.contains(normQuery)) score += 20.0
                    if (normContent.contains(normQuery)) score += 10.0
                }

                // Token overlap (Arabic normalized)
                if (queryTokens.isNotEmpty()) {
                    val titleHits = queryTokens.count { it in titleTokens }
                    val contentHits = queryTokens.count { it in contentTokens }
                    score += titleHits * 6.0 + contentHits * 3.0
                }

                // Project context boost
                if (projectTokens.isNotEmpty() && mem.categoryEnum == MemoryCategory.PROJECT) {
                    val projHits = projectTokens.count { it in titleTokens || it in contentTokens }
                    score += projHits * 2.5
                }

                // Owner preference & key decision boost so LAMMA AI always remembers style/rules
                when (mem.categoryEnum) {
                    MemoryCategory.PREFERENCE -> score += 4.5
                    MemoryCategory.DECISION -> score += 3.5
                    MemoryCategory.PROJECT -> score += 2.0
                    MemoryCategory.PERSONAL, MemoryCategory.WORK -> score += 1.5
                    else -> Unit
                }

                // Slight recency tie-breaker (list is normally newest-first from Firestore)
                score += (memories.size - index).coerceAtLeast(0) * 0.05

                mem to score
            }
            .sortedByDescending { it.second }
            .take(maxItems)
            .map { it.first }
    }

    fun buildAuditSummary(memories: List<MemoryItem>): MemoryAuditSummary {
        val dupGroups = findDuplicateGroups(memories)
        val extraCount = dupGroups.sumOf { it.size - 1 }
        val byCat = memories.groupingBy { it.categoryEnum }.eachCount()
        return MemoryAuditSummary(
            totalMemories = memories.size,
            uniqueMemories = (memories.size - extraCount).coerceAtLeast(0),
            duplicateGroupCount = dupGroups.size,
            duplicateExtraCount = extraCount,
            categoryCounts = byCat,
        )
    }
}
