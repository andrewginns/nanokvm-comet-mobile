package org.nanokvm.mobile.clipboard

import java.util.Base64
import org.nanokvm.protocol.CommittedTextLineBreakMode
import org.nanokvm.protocol.HidCharacterMapper
import org.nanokvm.protocol.KeyboardLayout

/** The code point can itself be private. Keep it out of diagnostics and hidden previews. */
internal class ClipboardTypingIssue(
    val count: Int,
    val firstCode: String,
    val firstPosition: Int,
)

internal fun ClipboardPayload.typingIssue(layout: KeyboardLayout): ClipboardTypingIssue? {
    val unsupported = HidCharacterMapper.mapText(
        text, layout, CommittedTextLineBreakMode.SHIFT_ENTER,
    ).unsupported
    val first = unsupported.firstOrNull() ?: return null
    return ClipboardTypingIssue(
        count = unsupported.size,
        firstCode = "U+" + first.codePoint.toString(16).uppercase().padStart(4, '0'),
        firstPosition = text.codePointCount(0, first.utf16Index) + 1,
    )
}

private const val BROWSER_PREFIX = "data:text/plain;charset=utf-8;base64,"
// Each group of up to three bytes requires four ASCII characters including padding.
private const val MAX_BROWSER_BYTES =
    (ClipboardPayloadAnalyzer.MAX_RETAINED_PASTE_BYTES - BROWSER_PREFIX.length) / 4 * 3

// A browser may strip a leading byte order mark or replace malformed text and controls.
internal fun ClipboardPayload.canUseBrowser(): Boolean =
    !isSensitive && utf8ByteCount in 1..MAX_BROWSER_BYTES &&
        !text.startsWith('\uFEFF') && ClipboardTextWarning.ContainsOtherControlCharacter !in warnings &&
        Charsets.UTF_8.newEncoder().canEncode(text)

/** A second, separately reviewed draft. No browser is launched and no Enter key is appended. */
internal fun ClipboardPayload.browserTextAddress(): ClipboardPayload? {
    if (!canUseBrowser()) return null
    val address = BROWSER_PREFIX + Base64.getEncoder().encodeToString(text.encodeToByteArray())
    return ClipboardPayloadAnalyzer.analyzeDirectPlainText(address)
}
