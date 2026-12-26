package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit

data class FetchedPage(
    val normalizedUrl: String,
    val title: String,
    val textContent: String,
    val statusCode: Int,
)

object UrlFetcher {
    private const val MAX_BYTES = 250_000
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false) // Re-validate redirects explicitly against SSRF rules
        .build()

    suspend fun fetchPage(rawUrl: String): Result<FetchedPage> = withContext(Dispatchers.IO) {
        try {
            var currentUrl = normalizeAndValidateUrl(rawUrl)
            var redirects = 0
            while (redirects <= 3) {
                ensurePublicHost(currentUrl)
                val request = Request.Builder()
                    .url(currentUrl)
                    .header("User-Agent", "LAMMA-AI-Reader/1.0")
                    .header("Accept", "text/html,text/plain;q=0.9,*/*;q=0.5")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (response.isRedirect) {
                        val location = response.header("Location")
                            ?: return@withContext Result.failure(IllegalStateException("إعادة توجيه بدون عنوان وجهة."))
                        val resolved = URI(currentUrl).resolve(location).toString()
                        currentUrl = normalizeAndValidateUrl(resolved)
                        redirects++
                    } else {
                        if (!response.isSuccessful) {
                            return@withContext Result.failure(
                                IllegalStateException("تعذر قراءة الصفحة (رمز HTTP ${response.code}).")
                            )
                        }
                        val bodyStream = response.body?.byteStream()
                            ?: return@withContext Result.failure(IllegalStateException("الصفحة فارغة."))
                        val buffer = ByteArray(MAX_BYTES)
                        var totalRead = 0
                        while (totalRead < MAX_BYTES) {
                            val read = bodyStream.read(buffer, totalRead, MAX_BYTES - totalRead)
                            if (read == -1) break
                            totalRead += read
                        }
                        val rawHtml = String(buffer, 0, totalRead, Charsets.UTF_8)
                        val title = extractTitle(rawHtml).ifBlank { URI(currentUrl).host ?: currentUrl }
                        val plainText = stripHtml(rawHtml).take(12_000)
                        if (plainText.isBlank()) {
                            return@withContext Result.failure(IllegalStateException("لم يُعثر على نص قابل للتلخيص في الرابط."))
                        }
                        return@withContext Result.success(
                            FetchedPage(
                                normalizedUrl = currentUrl,
                                title = title.take(140),
                                textContent = plainText,
                                statusCode = response.code,
                            )
                        )
                    }
                }
            }
            Result.failure(IllegalStateException("تجاوز الرابط عدد إعادة التوجيهات المسموح به."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun normalizeAndValidateUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        require(trimmed.isNotEmpty()) { "الرجاء إدخال رابط صحيح." }
        val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val uri = URI(withScheme)
        val scheme = uri.scheme?.lowercase() ?: ""
        require(scheme == "https" || scheme == "http") { "يُسمح فقط بروابط HTTP و HTTPS." }
        val host = uri.host?.lowercase() ?: throw IllegalArgumentException("عنوان الموقع غير صالح.")
        require(host != "localhost" && !host.endsWith(".local")) { "لا يُسمح بالوصول إلى العناوين المحلية." }
        return uri.toASCIIString()
    }

    private fun ensurePublicHost(url: String) {
        val host = URI(url).host ?: throw IllegalArgumentException("عنوان المضيف غير صالح.")
        val addresses = InetAddress.getAllByName(host)
        for (addr in addresses) {
            if (isBlockedAddress(addr)) {
                throw SecurityException("تم حجب هذا العنوان لأسباب أمنية (شبكة داخلية أو محلية).")
            }
        }
    }

    private fun isBlockedAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress || addr.isMulticastAddress
        ) return true
        val bytes = addr.address
        if (addr is Inet4Address && bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 10 || b0 == 127 || b0 == 0) return true
            if (b0 == 169 && b1 == 254) return true
            if (b0 == 172 && b1 in 16..31) return true
            if (b0 == 192 && b1 == 168) return true
            if (b0 == 100 && b1 in 64..127) return true
        }
        if (addr is Inet6Address && bytes.size == 16) {
            val first = bytes[0].toInt() and 0xFF
            if ((first and 0xFE) == 0xFC) return true // Unique local fc00::/7
        }
        return false
    }

    private fun extractTitle(html: String): String {
        val match = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)
        return match?.groupValues?.getOrNull(1)
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            .orEmpty()
    }

    private fun stripHtml(html: String): String {
        return html
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<noscript[^>]*>.*?</noscript>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
