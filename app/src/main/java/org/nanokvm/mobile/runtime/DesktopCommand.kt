package org.nanokvm.mobile.runtime

import kotlinx.coroutines.delay
import org.nanokvm.protocol.HidKeystroke

/**
 * Validate a whole Quick Open action before queuing its first key. Both KVMs execute this
 * inside their existing serial input queue. Each callback sends a complete press and release
 * and can stop the action if its session, video or input ownership has changed.
 */
internal class DesktopCommand private constructor(
    private val chords: List<List<RemoteKey>>,
    private val launcher: DesktopLauncher? = null,
    private val strokes: List<HidKeystroke> = emptyList(),
    private val submit: Boolean = false,
) {
    suspend fun execute(
        chord: (List<RemoteKey>) -> Boolean,
        stroke: (HidKeystroke) -> Boolean,
    ) {
        for ((index, keys) in chords.withIndex()) {
            if (index != 0) delay(KeySequence.INTERVAL_MS)
            if (!chord(keys)) return
        }
        if (strokes.isEmpty()) return
        // A cold search flyout needs time to acquire focus before the first character.
        if (launcher != null) delay(if (launcher.mac) 300 else 500)
        for ((index, key) in strokes.withIndex()) {
            if (index > 0) delay(12)
            if (!stroke(key)) return
        }
        if (submit) {
            if (launcher != null) delay(480)
            chord(listOf(RemoteKey.Enter))
        }
    }

    companion object {
        fun prepare(request: DesktopRequest, layout: KeyboardLayout): DesktopCommand? {
            val launcher: DesktopLauncher?
            val text: String
            val submit: Boolean
            when (request) {
                is DesktopRequest.Keys -> {
                    if (request.sequence.chords.isEmpty()) return null
                    return DesktopCommand(request.sequence.chords)
                }
                is DesktopRequest.Search -> {
                    launcher = request.launcher
                    text = request.query
                    submit = false
                }
                is DesktopRequest.Launch -> {
                    if (!DesktopBinding.validAppName(request.app)) return null
                    launcher = request.launcher
                    text = request.app
                    submit = true
                }
                is DesktopRequest.Insert -> {
                    if (request.text.isEmpty()) return null
                    launcher = null
                    text = request.text
                    submit = request.pressReturn
                }
            }
            val strokes = DesktopRequest.mapText(text, layout) ?: return null
            val open = launcher?.let { checkNotNull(KeySequence.parse(it.shortcut)).chords }.orEmpty()
            return DesktopCommand(open, launcher, strokes, submit)
        }
    }
}
