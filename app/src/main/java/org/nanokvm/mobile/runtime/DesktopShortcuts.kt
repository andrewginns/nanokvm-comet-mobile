package org.nanokvm.mobile.runtime

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json
import org.nanokvm.protocol.HidCharacterMapper
import org.nanokvm.protocol.HidKeystroke

/** A launcher's keyboard shortcut is sent to the computer attached to the KVM. */
@Serializable
enum class DesktopLauncher(val shortcut: String) {
    WindowsSearch("Win+S"),
    CommandPalette("Win+Alt+Space"),
    PowerToysRun("Alt+Space"),
    Spotlight("Cmd+Space");

    val mac: Boolean get() = this == Spotlight
}

/** Only the four Mac tiling actions require matching host bindings (e.g. Rectangle).
 * Apple Fn isn't a modifier on a standard USB keyboard. */
@Serializable
enum class DesktopAction(private val windowsKeys: String?, private val macKeys: String?) {
    Left("Win+ArrowLeft", "Ctrl+Alt+ArrowLeft"),
    Right("Win+ArrowRight", "Ctrl+Alt+ArrowRight"),
    Maximize("Win+ArrowUp", "Ctrl+Alt+Enter"),
    Restore("Win+ArrowDown", "Ctrl+Alt+Backspace"),
    SnapLayouts("Win+Z", null),
    FullScreen("F11", "Ctrl+Cmd+F"),
    Overview("Win+Tab", "Ctrl+ArrowUp"),
    SwitchApp("Alt+Tab", "Cmd+Tab"),
    PreviousDesktop("Ctrl+Win+ArrowLeft", "Ctrl+ArrowLeft"),
    NextDesktop("Ctrl+Win+ArrowRight", "Ctrl+ArrowRight"),
    ShowDesktop("Win+D", "Ctrl+ArrowDown"),
    NewDesktop("Ctrl+Win+D", null),
    TopHalf("Win+Alt+ArrowUp", null),
    BottomHalf("Win+Alt+ArrowDown", null),
    PreviousDisplay("Win+Shift+ArrowLeft", null),
    NextDisplay("Win+Shift+ArrowRight", null),
    Explorer("Win+E", null),
    Minimize("Win+M", "Cmd+M"),
    NewWindow("Ctrl+N", "Cmd+N"),
    NewTab("Ctrl+T", "Cmd+T"),
    ReopenTab("Ctrl+Shift+T", "Cmd+Shift+T"),
    CloseTab("Ctrl+W", "Cmd+W"),
    Address("Ctrl+L", "Cmd+L"),
    Find("Ctrl+F", "Cmd+F"),
    SelectAll("Ctrl+A", "Cmd+A"),
    Copy("Ctrl+C", "Cmd+C"),
    Paste("Ctrl+V", "Cmd+V"),
    Undo("Ctrl+Z", "Cmd+Z"),
    Redo("Ctrl+Y", "Cmd+Shift+Z"),
    ZoomIn("Ctrl+Equal", "Cmd+Equal"),
    ZoomOut("Ctrl+Minus", "Cmd+Minus"),
    ResetZoom("Ctrl+0", "Cmd+0"),
    Settings("Win+I", "Cmd+Comma"),
    Dictate("Win+H", null),
    Clipboard("Win+V", null),
    ScreenCapture("Win+Shift+S", "Cmd+Shift+4"),
    SearchMenus(null, "Cmd+Shift+Slash"),
    Escape("Esc", "Esc");

    fun keys(launcher: DesktopLauncher): KeySequence? =
        (if (launcher.mac) macKeys else windowsKeys)?.let { checkNotNull(KeySequence.parse(it)) }
}

/** The centre stays available for Quick Open even if all eight directions are reassigned. */
@Serializable
enum class PinchSlot(val x: Int, val y: Int, val default: DesktopAction?) {
    TopLeft(-1, -1, DesktopAction.Overview),
    Top(0, -1, DesktopAction.Maximize),
    TopRight(1, -1, DesktopAction.SwitchApp),
    Left(-1, 0, DesktopAction.Left),
    Center(0, 0, null),
    Right(1, 0, DesktopAction.Right),
    BottomLeft(-1, 1, DesktopAction.PreviousDesktop),
    Bottom(0, 1, DesktopAction.Restore),
    BottomRight(1, 1, DesktopAction.NextDesktop),
}

@Serializable
sealed interface DesktopBinding {
    @Serializable
    data class BuiltIn(val action: DesktopAction) : DesktopBinding

    @Serializable
    data class Shortcut(val name: String, val keys: String) : DesktopBinding

    @Serializable
    data class App(val name: String) : DesktopBinding

    fun validFor(launcher: DesktopLauncher): Boolean = when (this) {
        is BuiltIn -> action.keys(launcher) != null
        is Shortcut -> name.isNotBlank() && name.length <= MAX_NAME && name.none { it.isISOControl() } &&
            parseDesktopShortcut(keys)?.chords?.isNotEmpty() == true
        is App -> validAppName(name)
    }

    companion object {
        const val MAX_NAME = 40
        // A pinned app is a name for the OS launcher, never a path, URL or shell command.
        private val appName = Regex("[a-zA-Z0-9][a-zA-Z0-9 .()+-]{0,39}")
        fun validAppName(name: String) = appName.matches(name) && name.trim() == name
    }
}

@Serializable
data class DesktopSettings(
    val launcher: DesktopLauncher = DesktopLauncher.WindowsSearch,
    val gestures: Boolean = true,
    val slots: Map<PinchSlot, DesktopBinding> = emptyMap(),
) {
    // Changing the launcher may temporarily hide a platform-specific binding. Keep it for the
    // switch back, but never display or send a shortcut unsupported by the current computer.
    @Transient
    internal val activeSlots = slots.filterValues { it.validFor(launcher) }

    fun at(slot: PinchSlot): DesktopBinding? = activeSlots[slot] ?: slot.default?.let(DesktopBinding::BuiltIn)

    fun assign(slot: PinchSlot, binding: DesktopBinding?): DesktopSettings {
        require(slot != PinchSlot.Center && binding?.validFor(launcher) != false)
        val updated = if (binding == null || binding == slot.default?.let(DesktopBinding::BuiltIn)) {
            slots - slot
        } else slots + (slot to binding)
        return copy(slots = updated)
    }

    fun withLauncher(next: DesktopLauncher) = copy(launcher = next)

    fun encode(): String = Json.encodeToString(serializer(), this)

    companion object {
        fun decode(value: String): DesktopSettings? {
            if (value.length > 8192) return null
            return try {
                Json.decodeFromString(serializer(), value).takeIf { settings ->
                    settings.slots.all { (slot, binding) ->
                        slot != PinchSlot.Center && DesktopLauncher.entries.any(binding::validFor)
                    }
                }
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
}

/** A local query never becomes host input until an action is selected. A free-form
 * search leaves the result open for inspection. Only named apps auto-confirm. */
internal sealed interface DesktopRequest {
    data class Keys(val sequence: KeySequence) : DesktopRequest
    class Search(val launcher: DesktopLauncher, val query: String) : DesktopRequest
    class Launch(val launcher: DesktopLauncher, val app: String) : DesktopRequest
    class Insert(val text: String, val pressReturn: Boolean) : DesktopRequest

    companion object {
        const val MAX_TEXT = 256
        fun canType(text: String, layout: KeyboardLayout) = mapText(text, layout) != null

        fun mapText(text: String, layout: KeyboardLayout): List<HidKeystroke>? {
            if (text.length > MAX_TEXT || text.any { it.isISOControl() }) return null
            val mapped = HidCharacterMapper.mapText(text, layout.toProtocolLayout())
            return mapped.keystrokes.takeIf { mapped.unsupported.isEmpty() }
        }
    }
}

internal fun DesktopBinding.request(launcher: DesktopLauncher): DesktopRequest = when (this) {
    is DesktopBinding.BuiltIn -> DesktopRequest.Keys(checkNotNull(action.keys(launcher)))
    is DesktopBinding.Shortcut -> DesktopRequest.Keys(checkNotNull(parseDesktopShortcut(keys)))
    is DesktopBinding.App -> DesktopRequest.Launch(launcher, name)
}

/** Accept the key names shown in the panel, plus common spellings for hardware keys.
 * Keep the existing parser responsible for chord limits and modifier order. */
internal fun parseDesktopShortcut(text: String): KeySequence? {
    if (text.length > 256 || text.any { it.isISOControl() }) return null
    val sequence = text.split(',').joinToString(",") { chord ->
        chord.split('+').joinToString("+") { raw ->
            when (val key = raw.trim().lowercase()) {
                "left", "←" -> "ArrowLeft"
                "right", "→" -> "ArrowRight"
                "up", "↑" -> "ArrowUp"
                "down", "↓" -> "ArrowDown"
                "windows", "command", "⌘" -> "Super"
                "opt", "option", "⌥" -> "Alt"
                "del" -> "Delete"
                else -> key
            }
        }
    }
    return KeySequence.parse(sequence)
}

internal fun interface DesktopControls {
    fun available(session: BackendSession) = session.connection == ConnectionState.Connected

    fun send(destination: ApprovedCoreDestination, request: DesktopRequest, layout: KeyboardLayout): Boolean
}
