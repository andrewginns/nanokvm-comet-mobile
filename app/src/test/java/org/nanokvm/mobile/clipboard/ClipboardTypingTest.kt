package org.nanokvm.mobile.clipboard

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nanokvm.protocol.KeyboardLayout

class ClipboardTypingTest {
    @Test
    fun `private use markers block direct typing but the file path alone works`() {
        val path = "C:/example/ramp.html"
        val reference = "\uE200visualize\uE202{\"path\":\"$path\"}\uE201"
        val payload = ClipboardPayloadAnalyzer.analyzeDirectPlainText(reference)
        for (layout in KeyboardLayout.entries) {
            val issue = requireNotNull(payload.typingIssue(layout))
            assertEquals(3, issue.count)
            assertEquals("U+E200", issue.firstCode)
            assertEquals(1, issue.firstPosition)
            assertNull(ClipboardPayloadAnalyzer.analyzeDirectPlainText(path).typingIssue(layout))
        }
        assertEquals(reference, payload.text)
    }

    @Test
    fun `review checks the selected layout and every chunk and counts supplementary characters once`() {
        val symbols = ClipboardPayloadAnalyzer.analyzeDirectPlainText("£¬")
        assertEquals(2, symbols.typingIssue(KeyboardLayout.US)?.count)
        assertNull(symbols.typingIssue(KeyboardLayout.UK))
        val payload = ClipboardPayloadAnalyzer.analyzeDirectPlainText("a".repeat(1_024) + "😃\uE201")
        val issue = requireNotNull(payload.typingIssue(KeyboardLayout.UK))
        assertEquals(2, issue.count)
        assertEquals("U+1F603", issue.firstCode)
        assertEquals(1_025, issue.firstPosition)
    }

    @Test
    fun `address preserves original normalized text as inert plain text with no keyboard actions`() {
        val text = "\uE200visualize\uE202{\"path\":\"C:/ramp.html\"}\uE201\r\n" +
            "⅓ · − 😃\t#%? <b>text</b> " + "é".repeat(950)
        val draft = ClipboardPayloadAnalyzer.analyzeDirectPlainText(text)
        val address = requireNotNull(draft.browserTextAddress())
        assertTrue(address.text.startsWith("data:text/plain;charset=utf-8;base64,"))
        assertTrue(address.text.all { it in '!'..'~' })
        assertTrue(address.warnings.isEmpty())
        assertTrue(address.chunkCount > 1)
        assertEquals(address.text, address.textChunks().joinToString(""))
        for (layout in KeyboardLayout.entries) assertNull(address.typingIssue(layout))
        val decoded = Base64.getDecoder().decode(address.text.substringAfter(',')).decodeToString()
        assertEquals(text.replace("\r\n", "\n"), decoded)
        assertEquals(draft.text, decoded)
        assertFalse(address.toString().contains(address.text))
    }

    @Test
    fun `address expansion stays within the retained byte limit including base64 padding`() {
        val capacity = (ClipboardPayloadAnalyzer.MAX_RETAINED_PASTE_BYTES -
            "data:text/plain;charset=utf-8;base64,".length) / 4 * 3
        val boundary = "\uE200" + "a".repeat(capacity - 3)
        val fits = ClipboardPayloadAnalyzer.analyzeDirectPlainText(boundary)
        val address = requireNotNull(fits.browserTextAddress())
        assertTrue(address.utf8ByteCount <= ClipboardPayloadAnalyzer.MAX_RETAINED_PASTE_BYTES)
        assertNull(ClipboardPayloadAnalyzer.analyzeDirectPlainText(boundary + "b").browserTextAddress())
    }

    @Test
    fun `sensitive or lossy text cannot become a browser address`() {
        val sensitive = ClipboardPayloadAnalyzer.analyzeDirectPlainText("secret\uE200", isSensitive = true)
        assertNull(sensitive.browserTextAddress())
        assertFalse(requireNotNull(sensitive.typingIssue(KeyboardLayout.US)).toString().contains("E200"))
        for (text in listOf("", "\uD800", "\uDC00", "\uFEFFa", "a\u0000", "a\b")) {
            assertNull(ClipboardPayloadAnalyzer.analyzeDirectPlainText(text).browserTextAddress())
        }
    }
}
