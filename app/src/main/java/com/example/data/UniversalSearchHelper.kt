package com.example.data

/**
 * Pure, honest helper for the Universal Search Engine.
 * - Extracts and validates HTTPS/HTTP URLs supplied by the user (max 4).
 * - Extracts real price strings strictly from actually fetched page content.
 * - Never fabricates search results, links, or prices.
 */
object UniversalSearchHelper {
    private val URL_REGEX = Regex("https?://[^\\s<>\"]+", RegexOption.IGNORE_CASE)
    private val PRICE_REGEX = Regex(
        """(?:\$|€|£|USD|EUR|GBP|LYD|SAR|AED|EGP|TND|د\.ل|دينار|ريال|درهم|دولار)\s*\d[\d,\.]*|\d[\d,\.]*\s*(?:\$|€|£|USD|EUR|GBP|LYD|SAR|AED|EGP|TND|د\.ل|دينار|ريال|درهم|دولار)""",
        RegexOption.IGNORE_CASE,
    )

    const val MAX_URLS_PER_BATCH = 4

    data class FetchedSourceBundle(
        val pages: List<FetchedPage>,
        val failedUrls: List<Pair<String, String>>,
        val detectedPrices: Map<String, List<String>>,
    ) {
        fun buildGroundedContext(): String = buildString {
            pages.forEachIndexed { idx, page ->
                appendLine("### المصدر ${idx + 1}: ${page.title.ifBlank { page.normalizedUrl }}")
                appendLine("الرابط الموثق: ${page.normalizedUrl}")
                val prices = detectedPrices[page.normalizedUrl].orEmpty()
                if (prices.isNotEmpty()) {
                    appendLine("أسعار/مبالغ ظهرت حرفياً في النص: ${prices.joinToString(" | ")}")
                }
                appendLine(page.textContent.take(2800))
                appendLine()
            }
            if (failedUrls.isNotEmpty()) {
                appendLine("### روابط تعذّرت قراءتها:")
                failedUrls.forEach { (url, err) -> appendLine("- $url: $err") }
            }
        }.trim()
    }

    fun extractUrls(rawInput: String, maxUrls: Int = MAX_URLS_PER_BATCH): List<String> {
        val found = URL_REGEX.findAll(rawInput)
            .map { it.value.trimEnd('.', ',', ';', ')', ']', '»', '،', '؛') }
            .distinct()
            .take(maxUrls.coerceIn(1, MAX_URLS_PER_BATCH))
            .toList()
        return found
    }

    fun extractPricesFromText(text: String, maxMatches: Int = 8): List<String> {
        if (text.isBlank()) return emptyList()
        return PRICE_REGEX.findAll(text)
            .map { it.value.trim() }
            .distinct()
            .take(maxMatches.coerceIn(1, 20))
            .toList()
    }

    fun liveSearchApiNotice(scope: SearchScope): String = when (scope) {
        SearchScope.WEB ->
            "قراءة الروابط العامة الفعلية (HTTP/HTTPS) تعمل مجاناً. البحث الحي التلقائي في محركات البحث يتطلب مفتاح API خارجي (مثل Google Custom Search أو SerpAPI) غير مفعّل بعد."
        SearchScope.SOCIAL ->
            "التحليل الاستراتيجي وصياغة خطط المنصات تعمل فعلياً. البحث الحي داخل منشورات Facebook/Instagram/TikTok يتطلب صلاحيات API رسمية وتصاريح من المنصات."
        SearchScope.MARKET ->
            "تحليل الأسواق والمنافسين يعمل بناءً على معرفتك والروابط التي تزوّدها. جمع البيانات الآلي الحي من مواقع السوق يتطلب مزود بحث خارجي."
        SearchScope.PRODUCTS_PRICES ->
            "يتم استخراج الأسعار ومقارنتها فقط من الروابط الفعلية التي تدخلها (بحد أقصى 4 روابط). لم نُضِف أي أسعار وهمية."
        SearchScope.VISUAL ->
            "التحليل البصري للمنتج داخل الصورة يعمل فعلياً عبر الذكاء الاصطناعي. البحث العكسي بالصورة على الويب يتطلب خدمة خارجية (مثل Cloud Vision Web Detection) وفوترة مفعّلة."
    }

    suspend fun fetchMultipleUrls(
        rawUrls: List<String>,
        fetcher: suspend (String) -> Result<FetchedPage> = { UrlFetcher.fetchPage(it) },
    ): FetchedSourceBundle {
        val pages = mutableListOf<FetchedPage>()
        val failed = mutableListOf<Pair<String, String>>()
        val prices = mutableMapOf<String, List<String>>()

        rawUrls.distinct().take(MAX_URLS_PER_BATCH).forEach { rawUrl ->
            val startedAt = System.currentTimeMillis()
            val res = fetcher(rawUrl)
            val latency = System.currentTimeMillis() - startedAt
            res.fold(
                onSuccess = { page ->
                    ToolsUsageTracker.recordSuccess(ToolsUsageTracker.PROVIDER_URL_FETCHER, latency)
                    pages.add(page)
                    val foundPrices = extractPricesFromText(page.textContent)
                    if (foundPrices.isNotEmpty()) {
                        prices[page.normalizedUrl] = foundPrices
                    }
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "تعذر قراءة الرابط."
                    ToolsUsageTracker.recordFailure(ToolsUsageTracker.PROVIDER_URL_FETCHER, latency, msg)
                    failed.add(rawUrl to msg)
                },
            )
        }
        return FetchedSourceBundle(pages = pages, failedUrls = failed, detectedPrices = prices)
    }
}
