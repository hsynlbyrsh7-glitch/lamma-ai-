package com.example

import com.example.data.FetchedPage
import com.example.data.SearchScope
import com.example.data.ToolsUsageTracker
import com.example.data.UniversalSearchHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UniversalSearchHelperTest {

    @Before
    fun setUp() {
        ToolsUsageTracker.resetAll()
    }

    @Test
    fun extractsDistinctUrlsAndCapsAtFour() {
        val raw = """
            قارن https://a.example.com/p1، و https://b.example.com/p2.
            مكرر https://a.example.com/p1
            ثالث https://c.example.com/p3
            رابع https://d.example.com/p4
            خامس https://e.example.com/p5
        """.trimIndent()
        val urls = UniversalSearchHelper.extractUrls(raw)
        assertEquals(4, urls.size)
        assertEquals("https://a.example.com/p1", urls[0])
        assertEquals("https://b.example.com/p2", urls[1])
        assertEquals("https://d.example.com/p4", urls[3])
    }

    @Test
    fun extractsPricesFromFetchedTextOnly() {
        val text = "السعر الحالي 120 د.ل أو $25.50، وخصم سابق EUR 30."
        val prices = UniversalSearchHelper.extractPricesFromText(text)
        assertTrue(prices.any { it.contains("120") })
        assertTrue(prices.any { it.contains("25.50") })
        assertTrue(prices.any { it.contains("30") })
    }

    @Test
    fun fetchMultipleUrlsHandlesMixedSuccessAndFailureHonesty() = runBlocking {
        val bundle = UniversalSearchHelper.fetchMultipleUrls(
            rawUrls = listOf("https://good.example.com", "http://127.0.0.1/admin"),
            fetcher = { url ->
                if (url.startsWith("https://good")) {
                    Result.success(
                        FetchedPage(
                            normalizedUrl = url,
                            title = "Product A",
                            textContent = "Great headphones price 199 LYD in stock.",
                            statusCode = 200,
                        )
                    )
                } else {
                    Result.failure(IllegalArgumentException("مرفوض: مضيف محلي غير آمن"))
                }
            }
        )
        assertEquals(1, bundle.pages.size)
        assertEquals(1, bundle.failedUrls.size)
        assertTrue(bundle.detectedPrices["https://good.example.com"].orEmpty().isNotEmpty())
        val grounded = bundle.buildGroundedContext()
        assertTrue(grounded.contains("Product A"))
        assertTrue(grounded.contains("199 LYD"))
        assertTrue(grounded.contains("روابط تعذّرت قراءتها"))

        val metrics = ToolsUsageTracker.snapshotFor(ToolsUsageTracker.PROVIDER_URL_FETCHER)
        assertEquals(1, metrics.successes)
        assertEquals(1, metrics.failures)
    }

    @Test
    fun liveSearchNoticeNeverPromisesUnconfiguredApis() {
        assertTrue(UniversalSearchHelper.liveSearchApiNotice(SearchScope.WEB).contains("API"))
        assertTrue(UniversalSearchHelper.liveSearchApiNotice(SearchScope.VISUAL).contains("فوترة"))
        assertTrue(UniversalSearchHelper.liveSearchApiNotice(SearchScope.PRODUCTS_PRICES).contains("وهمية"))
    }
}
