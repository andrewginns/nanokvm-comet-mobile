package org.nanokvm.mobile.ui.input

import org.nanokvm.mobile.runtime.MouseButton
import org.nanokvm.mobile.runtime.RemoteInputSink
import org.nanokvm.mobile.runtime.RemoteKey
import org.nanokvm.mobile.runtime.RemoteTextEditContext

internal interface ToolbarKeyTarget {
    val editContext: RemoteTextEditContext
    fun sendToolbarKey(key: RemoteKey, shifted: Boolean = false)
    fun repeatBackspace(token: RemoteTextEditContext)
}

/** Synchronous UI-thread handoff when another action can change the host's text/caret context. */
class KeyboardContextBoundary {
    private class Editor(val invalidate: () -> Unit, val toolbar: ToolbarKeyTarget?)

    private var editor: Editor? = null

    internal val toolbar: ToolbarKeyTarget? get() = editor?.toolbar

    internal fun register(toolbar: ToolbarKeyTarget? = null, callback: () -> Unit): () -> Unit {
        val registration = Editor(callback, toolbar)
        editor = registration
        return {
            // Disposing an older editor must not detach the replacement editor.
            if (editor === registration) editor = null
        }
    }

    /** Use the current editor's composition, delivery token and one-shot modifiers, even with the IME hidden. */
    fun sendToolbarKey(key: RemoteKey) {
        toolbar?.sendToolbarKey(key)
    }

    fun invalidate() {
        editor?.invalidate?.invoke()
    }
}

/** Keyboard edits keep their context; pointer actions and input releases end it before dispatch. */
internal class ContextInvalidatingInputSink(
    private val delegate: RemoteInputSink,
    private val boundary: KeyboardContextBoundary,
) : RemoteInputSink by delegate {
    override fun moveAbsolute(x: Int, y: Int, buttons: Set<MouseButton>) {
        if (buttons.isNotEmpty()) boundary.invalidate()
        delegate.moveAbsolute(x, y, buttons)
    }

    override fun moveRelative(deltaX: Int, deltaY: Int, buttons: Set<MouseButton>) {
        if (buttons.isNotEmpty()) boundary.invalidate()
        delegate.moveRelative(deltaX, deltaY, buttons)
    }

    override fun pressAbsolute(x: Int, y: Int, button: MouseButton) {
        boundary.invalidate()
        delegate.pressAbsolute(x, y, button)
    }

    override fun clickAbsolute(x: Int, y: Int, button: MouseButton) {
        boundary.invalidate()
        delegate.clickAbsolute(x, y, button)
    }

    override fun mouseButton(button: MouseButton, pressed: Boolean) {
        if (pressed) boundary.invalidate()
        delegate.mouseButton(button, pressed)
    }

    override fun scrollWheel(steps: Int) {
        if (steps != 0) boundary.invalidate()
        delegate.scrollWheel(steps)
    }

    override fun scrollHorizontal(steps: Int) {
        if (steps != 0) boundary.invalidate()
        delegate.scrollHorizontal(steps)
    }

    override fun releaseAllInput() {
        boundary.invalidate()
        delegate.releaseAllInput()
    }
}
