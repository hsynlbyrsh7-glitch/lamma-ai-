package com.example

import com.example.data.DocumentTextReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

class DocumentTextReaderTest {

    @Test
    fun decodesPlainTextAndStripsHtmlScripts() {
        val html = "<html><head><style>.x{}</style><script>alert(1)</script></head><body><h1>مرحبا</h1><p>نص &amp; تجربة</p></body></html>"
        val res = DocumentTextReader.decodeStream(
            inputStream = ByteArrayInputStream(html.toByteArray(StandardCharsets.UTF_8)),
            displayName = "page.html",
            mimeType = "text/html",
        )
        assertTrue(res.isSuccess)
        val doc = res.getOrThrow()
        assertFalse(doc.text.contains("alert"))
        assertTrue(doc.text.contains("مرحبا"))
        assertTrue(doc.text.contains("نص & تجربة"))
    }

    @Test
    fun rejectsBinaryPdfAndDocxHonestly() {
        val res = DocumentTextReader.decodeStream(
            inputStream = ByteArrayInputStream("fake".toByteArray()),
            displayName = "contract.pdf",
            mimeType = "application/pdf",
        )
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull()?.message.orEmpty().contains("PDF"))
        assertFalse(DocumentTextReader.isSupportedMimeOrName("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "file.docx"))
    }

    @Test
    fun truncatesOversizedTextSafely() {
        val largeText = "أ".repeat(300)
        val res = DocumentTextReader.decodeStream(
            inputStream = ByteArrayInputStream(largeText.toByteArray(StandardCharsets.UTF_8)),
            displayName = "notes.txt",
            mimeType = "text/plain",
            maxBytes = 10_000,
            maxChars = 100,
        )
        assertTrue(res.isSuccess)
        val doc = res.getOrThrow()
        assertEquals(100, doc.text.length)
        assertTrue(doc.truncated)
    }

    @Test
    fun rejectsBlankFile() {
        val res = DocumentTextReader.decodeStream(
            inputStream = ByteArrayInputStream("   \n\t  ".toByteArray()),
            displayName = "empty.txt",
            mimeType = "text/plain",
        )
        assertTrue(res.isFailure)
    }
}
