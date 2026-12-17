package org.nanokvm.mobile.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.view.KeyEvent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardHide
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch
import org.nanokvm.mobile.R
import org.nanokvm.mobile.runtime.RemoteInputSink
import org.nanokvm.mobile.runtime.KeyboardLayout
import org.nanokvm.mobile.runtime.RemoteKey
import org.nanokvm.mobile.ui.input.ModifierLatch
import org.nanokvm.mobile.ui.input.ModifierMode
import org.nanokvm.mobile.ui.input.KeyboardContextBoundary
import org.nanokvm.mobile.ui.theme.LocalConsoleColorScheme

@Composable
fun ConsoleKeyboard(
    input: RemoteInputSink,
    visible: Boolean,
    releaseGeneration: Long,
    interceptLocalEscape: Boolean,
    onLocalEscape: () -> Unit,
    layout: KeyboardLayout,
    onLayoutChange: (KeyboardLayout) -> Unit,
    onClose: () -> Unit,
    onCtrlAltDelete: () -> Unit,
    onViewportAction: (ViewportAction) -> Unit,
    modifier: Modifier = Modifier,
    contextBoundary: KeyboardContextBoundary? = null,
    correctionContextKey: Any? = null,
    compact: Boolean = false,
    expanded: Boolean = false,
    iconOnlyExtraKeys: Boolean = false,
    onToggleExtraKeys: () -> Unit = {},
) {
    val consoleColors = LocalConsoleColorScheme.current
    val hideKeyboardDescription = stringResource(R.string.console_hide_native_keyboard)
    var latch by remember { mutableStateOf(ModifierLatch()) }
    var showFunctionKeys by rememberSaveable(visible, compact) { mutableStateOf(false) }
    var imeView by remember { mutableStateOf<NativeImeView?>(null) }
    var recoveryText by remember(correctionContextKey) { mutableStateOf<String?>(null) }
    var showRecovery by remember(correctionContextKey) { mutableStateOf(false) }
    val context = LocalContext.current
    val recoveryTitle = stringResource(R.string.console_keyboard_recovery_title)

    LaunchedEffect(visible, releaseGeneration) {
        if (!visible || latch.activeKeys().isNotEmpty()) latch = ModifierLatch()
    }

    fun releaseOneShot() {
        latch.modes.forEach { (key, mode) ->
            if (mode == ModifierMode.OneShot) input.key(key, false)
        }
        latch = latch.consumeOneShot()
    }

    fun sendKey(key: RemoteKey) {
        imeView?.sendToolbarKey(key)
    }

    fun cycleModifier(key: RemoteKey) {
        imeView?.clearCorrectionContext()
        val previous = latch.mode(key)
        val next = latch.cycle(key)
        when {
            previous == ModifierMode.Off -> input.key(key, true)
            previous == ModifierMode.Locked -> input.key(key, false)
            else -> Unit
        }
        latch = next
    }

    NativeImeHost(
        active = visible,
        input = input,
        layout = layout,
        releaseGeneration = releaseGeneration,
        correctionContextKey = correctionContextKey,
        contextBoundary = contextBoundary,
        interceptLocalEscape = interceptLocalEscape,
        onLocalEscape = onLocalEscape,
        onShortcutText = { text ->
            if (latch.activeKeys().isEmpty()) {
                false
            } else {
                val onlyShift = latch.activeKeys().all { it == RemoteKey.Shift }
                if (text.length == 1 || onlyShift) input.typeCommittedText(text, layout) else recoveryText = text
                releaseOneShot()
                true
            }
        },
        onRecoverText = { recoveryText = it },
        onSoftKeyConsumed = { releaseOneShot() },
        onKey = { key, pressed ->
            input.key(key, pressed)
            if (!pressed) releaseOneShot()
        },
        onView = { imeView = it },
    )

    if (showRecovery && recoveryText != null) {
        AlertDialog(
            onDismissRequest = { showRecovery = false },
            title = { Text(recoveryTitle) },
            text = { SelectionContainer { Text(recoveryText.orEmpty()) } },
            confirmButton = {
                TextButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(
                        ClipData.newPlainText(recoveryTitle, recoveryText),
                    )
                    showRecovery = false
                }) { Text(stringResource(R.string.console_keyboard_recovery_copy)) }
            },
            dismissButton = {
                TextButton(onClick = { showRecovery = false; recoveryText = null }) {
                    Text(stringResource(R.string.console_keyboard_recovery_discard))
                }
            },
        )
    }
    if (!visible) return

    val activeModifiers = latch.activeKeys().map { key ->
        stringResource(
            when (key) {
                RemoteKey.Control -> R.string.console_key_control
                RemoteKey.Alt -> R.string.console_key_alt
                RemoteKey.Shift -> R.string.console_key_shift
                else -> R.string.console_key_super
            },
        )
    }.joinToString("+")
    if (compact && !expanded) {
        if (iconOnlyExtraKeys) {
            val indicator = if (recoveryText != null) recoveryTitle else activeModifiers
            IconButton(
                onClick = onToggleExtraKeys,
                modifier = Modifier.size(48.dp).testTag("console-extra-keys").semantics {
                    if (indicator.isNotEmpty()) stateDescription = indicator
                },
            ) {
                Surface(
                    shape = CircleShape,
                    color = consoleColors.controlSurfaceElevated,
                    contentColor = when {
                        recoveryText != null -> consoleColors.warning
                        indicator.isNotEmpty() -> consoleColors.active
                        else -> consoleColors.onSurface
                    },
                ) {
                    Icon(
                        Icons.Default.KeyboardArrowUp,
                        stringResource(R.string.console_extra_keys),
                        Modifier.padding(7.dp),
                    )
                }
            }
            return
        }
        AssistChip(
            onClick = onToggleExtraKeys,
            modifier = Modifier.testTag("console-extra-keys").heightIn(min = 48.dp).widthIn(max = 160.dp),
            shape = CircleShape,
            label = {
                Text(
                    when {
                        recoveryText != null -> recoveryTitle
                        activeModifiers.isNotEmpty() -> activeModifiers
                        else -> stringResource(R.string.console_extra_keys)
                    },
                )
            },
            colors = AssistChipDefaults.assistChipColors(
                containerColor = consoleColors.controlSurfaceElevated,
                labelColor = if (activeModifiers.isEmpty()) consoleColors.onSurface else consoleColors.active,
            ),
        )
        return
    }

    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = consoleColors.controlSurface,
        contentColor = consoleColors.onSurface,
        tonalElevation = 0.dp,
    ) {
        Column(Modifier.padding(vertical = if (compact) 0.dp else 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (compact) {
                    IconButton(
                        onClick = {
                            if (showFunctionKeys) showFunctionKeys = false else onToggleExtraKeys()
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            stringResource(
                                if (showFunctionKeys) R.string.console_back_to_shortcuts
                                else R.string.console_hide_extra_keys,
                            ),
                        )
                    }
                }
                if (compact && showFunctionKeys) {
                    FunctionKeyRow(Modifier.weight(1f), ::sendKey)
                } else {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(scroll)
                            .padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (recoveryText != null) {
                            KeyChip(recoveryTitle) { showRecovery = true }
                        }
                        ModifierChip(
                            stringResource(R.string.console_key_control),
                            latch.mode(RemoteKey.Control),
                        ) {
                            cycleModifier(RemoteKey.Control)
                        }
                        ModifierChip(
                            stringResource(R.string.console_key_alt),
                            latch.mode(RemoteKey.Alt),
                        ) {
                            cycleModifier(RemoteKey.Alt)
                        }
                        KeyChip(stringResource(R.string.console_key_escape)) { sendKey(RemoteKey.Escape) }
                        FilterChip(
                            selected = layout == KeyboardLayout.Uk,
                            onClick = {
                                onLayoutChange(
                                    if (layout == KeyboardLayout.Us) KeyboardLayout.Uk else KeyboardLayout.Us,
                                )
                            },
                            label = {
                                Text(
                                    stringResource(
                                        if (layout == KeyboardLayout.Us) {
                                            R.string.console_keyboard_layout_us
                                        } else {
                                            R.string.console_keyboard_layout_uk
                                        },
                                    ),
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = consoleFilterChipColors(),
                        )
                        KeyChip(stringResource(R.string.console_key_arrow_left)) {
                            sendKey(RemoteKey.ArrowLeft)
                        }
                        KeyChip(stringResource(R.string.console_key_arrow_up)) {
                            sendKey(RemoteKey.ArrowUp)
                        }
                        KeyChip(stringResource(R.string.console_key_arrow_down)) {
                            sendKey(RemoteKey.ArrowDown)
                        }
                        KeyChip(stringResource(R.string.console_key_arrow_right)) {
                            sendKey(RemoteKey.ArrowRight)
                        }
                        ModifierChip(
                            stringResource(R.string.console_key_shift),
                            latch.mode(RemoteKey.Shift),
                        ) {
                            cycleModifier(RemoteKey.Shift)
                        }
                        ModifierChip(
                            stringResource(R.string.console_key_super),
                            latch.mode(RemoteKey.Super),
                        ) {
                            cycleModifier(RemoteKey.Super)
                        }
                        KeyChip(stringResource(R.string.console_key_delete)) {
                            sendKey(RemoteKey.Delete)
                        }
                        FilterChip(
                            selected = showFunctionKeys,
                            onClick = { showFunctionKeys = !showFunctionKeys },
                            label = { Text(stringResource(R.string.console_function_keys)) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = consoleFilterChipColors(),
                        )
                        KeyChip(stringResource(R.string.console_ctrl_alt_delete), onCtrlAltDelete)
                        KeyChip(stringResource(R.string.console_view_top)) {
                            onViewportAction(ViewportAction.FocusTop)
                        }
                        KeyChip(stringResource(R.string.console_view_centre)) {
                            onViewportAction(ViewportAction.Center)
                        }
                        KeyChip(stringResource(R.string.console_view_bottom)) {
                            onViewportAction(ViewportAction.FocusBottom)
                        }
                        KeyChip(stringResource(R.string.console_zoom_out_short)) {
                            onViewportAction(ViewportAction.ZoomOut)
                        }
                        KeyChip(stringResource(R.string.console_zoom_in_short)) {
                            onViewportAction(ViewportAction.ZoomIn)
                        }
                        IconButton(
                            onClick = {
                                input.releaseAllInput()
                                onClose()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .semantics { contentDescription = hideKeyboardDescription },
                        ) {
                            Icon(Icons.Default.KeyboardHide, contentDescription = null)
                        }
                    }
                    if (activeModifiers.isNotEmpty()) {
                        val release = stringResource(R.string.console_release_modifiers, activeModifiers)
                        TextButton(
                            modifier = Modifier.widthIn(max = 132.dp).semantics { contentDescription = release },
                            onClick = {
                                latch.activeKeys().forEach { input.key(it, false) }
                                latch = ModifierLatch()
                            },
                        ) {
                            Text(activeModifiers, color = consoleColors.active)
                        }
                    } else if (scroll.canScrollForward || scroll.canScrollBackward) {
                        val forward = scroll.canScrollForward
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val next = if (forward) scroll.value + scroll.viewportSize * 4 / 5 else 0
                                    scroll.animateScrollTo(next.coerceAtMost(scroll.maxValue))
                                }
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                if (forward) Icons.AutoMirrored.Filled.KeyboardArrowRight
                                else Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                stringResource(
                                    if (forward) R.string.console_more_keys else R.string.console_back_to_shortcuts,
                                ),
                            )
                        }
                    }
                }
            }
            if (showFunctionKeys && !compact) {
                Spacer(Modifier.height(4.dp))
                FunctionKeyRow(Modifier.fillMaxWidth(), ::sendKey)
            }
        }
    }
}

@Composable
private fun FunctionKeyRow(modifier: Modifier, onKey: (RemoteKey) -> Unit) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FunctionKeys.forEachIndexed { index, key ->
            KeyChip(stringResource(R.string.console_function_key, index + 1)) { onKey(key) }
        }
    }
}

@Composable
private fun KeyChip(label: String, onClick: () -> Unit) {
    val consoleColors = LocalConsoleColorScheme.current
    AssistChip(
        onClick = onClick,
        label = { Text(label) },
        modifier = Modifier.heightIn(min = 48.dp),
        colors = AssistChipDefaults.assistChipColors(
            containerColor = consoleColors.controlSurfaceElevated,
            labelColor = consoleColors.onSurface,
        ),
    )
}

@Composable
private fun ModifierChip(label: String, mode: ModifierMode, onClick: () -> Unit) {
    FilterChip(
        selected = mode != ModifierMode.Off,
        onClick = onClick,
        label = {
            Text(
                when (mode) {
                    ModifierMode.Off -> label
                    ModifierMode.OneShot -> stringResource(
                        R.string.console_modifier_once,
                        label,
                    )
                    ModifierMode.Locked -> stringResource(
                        R.string.console_modifier_locked,
                        label,
                    )
                },
            )
        },
        modifier = Modifier.heightIn(min = 48.dp),
        colors = consoleFilterChipColors(),
    )
}

@Composable
private fun consoleFilterChipColors() = LocalConsoleColorScheme.current.let { consoleColors ->
    FilterChipDefaults.filterChipColors(
        containerColor = consoleColors.controlSurfaceElevated,
        labelColor = consoleColors.onSurface,
        selectedContainerColor = consoleColors.active,
        selectedLabelColor = consoleColors.onActive,
    )
}

@Composable
private fun NativeImeHost(
    active: Boolean,
    input: RemoteInputSink,
    layout: KeyboardLayout,
    releaseGeneration: Long,
    correctionContextKey: Any?,
    contextBoundary: KeyboardContextBoundary?,
    interceptLocalEscape: Boolean,
    onLocalEscape: () -> Unit,
    onShortcutText: (String) -> Boolean,
    onRecoverText: (String) -> Unit,
    onSoftKeyConsumed: () -> Unit,
    onKey: (RemoteKey, Boolean) -> Unit,
    onView: (NativeImeView) -> Unit,
) {
    var sinkView by remember { mutableStateOf<NativeImeView?>(null) }
    Box(Modifier.size(1.dp)) {
        AndroidView(
            factory = { context -> NativeImeView(context).also { sinkView = it; onView(it) } },
            onReset = null,
            onRelease = { it.setImeActive(false) },
            update = {
                it.onRemoteKey = onKey
                it.onShortcutText = onShortcutText
                it.onRecoverText = onRecoverText
                it.onSoftKeyConsumed = onSoftKeyConsumed
                it.interceptLocalEscape = interceptLocalEscape
                it.onLocalEscape = onLocalEscape
                it.bind(input, layout, releaseGeneration, correctionContextKey)
                it.setImeActive(active)
            },
            modifier = Modifier.size(1.dp),
        )
    }
    val view = sinkView
    DisposableEffect(view, contextBoundary) {
        val unregister = view?.let { editor ->
            contextBoundary?.register(onToolbarKey = editor::sendToolbarKey) { editor.clearCorrectionContext() }
        }
        onDispose { unregister?.invoke() }
    }
}
/** Consumes a complete physical Escape key pair when local UI ownership is enabled. */
internal class LocalEscapeKeyInterceptor {
    private var keyUpPending = false

    fun onKeyEvent(
        event: KeyEvent,
        enabled: Boolean,
        onEscape: () -> Unit,
    ): Boolean = onKeyEvent(event.keyCode, event.action, enabled, onEscape)

    internal fun onKeyEvent(
        keyCode: Int,
        action: Int,
        enabled: Boolean,
        onEscape: () -> Unit,
    ): Boolean {
        if (keyCode != KeyEvent.KEYCODE_ESCAPE) return false
        return when (action) {
            KeyEvent.ACTION_DOWN -> {
                if (!enabled && !keyUpPending) return false
                if (!keyUpPending) {
                    keyUpPending = true
                    onEscape()
                }
                true
            }
            KeyEvent.ACTION_UP -> {
                if (!keyUpPending) return false
                keyUpPending = false
                true
            }
            else -> false
        }
    }
}

/** Exact Android key-code to USB keyboard/keypad-page mapping for physical input devices. */
internal fun remoteKeyForAndroidKeyCode(keyCode: Int): RemoteKey? = when (keyCode) {
    KeyEvent.KEYCODE_A -> RemoteKey.A
    KeyEvent.KEYCODE_B -> RemoteKey.B
    KeyEvent.KEYCODE_C -> RemoteKey.C
    KeyEvent.KEYCODE_D -> RemoteKey.D
    KeyEvent.KEYCODE_E -> RemoteKey.E
    KeyEvent.KEYCODE_F -> RemoteKey.F
    KeyEvent.KEYCODE_G -> RemoteKey.G
    KeyEvent.KEYCODE_H -> RemoteKey.H
    KeyEvent.KEYCODE_I -> RemoteKey.I
    KeyEvent.KEYCODE_J -> RemoteKey.J
    KeyEvent.KEYCODE_K -> RemoteKey.K
    KeyEvent.KEYCODE_L -> RemoteKey.L
    KeyEvent.KEYCODE_M -> RemoteKey.M
    KeyEvent.KEYCODE_N -> RemoteKey.N
    KeyEvent.KEYCODE_O -> RemoteKey.O
    KeyEvent.KEYCODE_P -> RemoteKey.P
    KeyEvent.KEYCODE_Q -> RemoteKey.Q
    KeyEvent.KEYCODE_R -> RemoteKey.R
    KeyEvent.KEYCODE_S -> RemoteKey.S
    KeyEvent.KEYCODE_T -> RemoteKey.T
    KeyEvent.KEYCODE_U -> RemoteKey.U
    KeyEvent.KEYCODE_V -> RemoteKey.V
    KeyEvent.KEYCODE_W -> RemoteKey.W
    KeyEvent.KEYCODE_X -> RemoteKey.X
    KeyEvent.KEYCODE_Y -> RemoteKey.Y
    KeyEvent.KEYCODE_Z -> RemoteKey.Z
    KeyEvent.KEYCODE_1 -> RemoteKey.Digit1
    KeyEvent.KEYCODE_2 -> RemoteKey.Digit2
    KeyEvent.KEYCODE_3 -> RemoteKey.Digit3
    KeyEvent.KEYCODE_4 -> RemoteKey.Digit4
    KeyEvent.KEYCODE_5 -> RemoteKey.Digit5
    KeyEvent.KEYCODE_6 -> RemoteKey.Digit6
    KeyEvent.KEYCODE_7 -> RemoteKey.Digit7
    KeyEvent.KEYCODE_8 -> RemoteKey.Digit8
    KeyEvent.KEYCODE_9 -> RemoteKey.Digit9
    KeyEvent.KEYCODE_0 -> RemoteKey.Digit0
    KeyEvent.KEYCODE_ESCAPE -> RemoteKey.Escape
    KeyEvent.KEYCODE_TAB -> RemoteKey.Tab
    KeyEvent.KEYCODE_ENTER -> RemoteKey.Enter
    KeyEvent.KEYCODE_SPACE -> RemoteKey.Space
    KeyEvent.KEYCODE_DEL -> RemoteKey.Backspace
    KeyEvent.KEYCODE_FORWARD_DEL -> RemoteKey.Delete
    KeyEvent.KEYCODE_MINUS -> RemoteKey.Minus
    KeyEvent.KEYCODE_EQUALS -> RemoteKey.Equal
    KeyEvent.KEYCODE_LEFT_BRACKET -> RemoteKey.LeftBracket
    KeyEvent.KEYCODE_RIGHT_BRACKET -> RemoteKey.RightBracket
    KeyEvent.KEYCODE_BACKSLASH -> RemoteKey.Backslash
    KeyEvent.KEYCODE_POUND -> RemoteKey.NonUsHash
    KeyEvent.KEYCODE_SEMICOLON -> RemoteKey.Semicolon
    KeyEvent.KEYCODE_APOSTROPHE -> RemoteKey.Apostrophe
    KeyEvent.KEYCODE_GRAVE -> RemoteKey.Grave
    KeyEvent.KEYCODE_COMMA -> RemoteKey.Comma
    KeyEvent.KEYCODE_PERIOD -> RemoteKey.Period
    KeyEvent.KEYCODE_SLASH -> RemoteKey.Slash
    KeyEvent.KEYCODE_CAPS_LOCK -> RemoteKey.CapsLock
    KeyEvent.KEYCODE_SYSRQ -> RemoteKey.PrintScreen
    KeyEvent.KEYCODE_SCROLL_LOCK -> RemoteKey.ScrollLock
    KeyEvent.KEYCODE_BREAK -> RemoteKey.Pause
    KeyEvent.KEYCODE_INSERT -> RemoteKey.Insert
    KeyEvent.KEYCODE_MOVE_HOME -> RemoteKey.Home
    KeyEvent.KEYCODE_PAGE_UP -> RemoteKey.PageUp
    KeyEvent.KEYCODE_MOVE_END -> RemoteKey.End
    KeyEvent.KEYCODE_PAGE_DOWN -> RemoteKey.PageDown
    KeyEvent.KEYCODE_DPAD_UP -> RemoteKey.ArrowUp
    KeyEvent.KEYCODE_DPAD_DOWN -> RemoteKey.ArrowDown
    KeyEvent.KEYCODE_DPAD_LEFT -> RemoteKey.ArrowLeft
    KeyEvent.KEYCODE_DPAD_RIGHT -> RemoteKey.ArrowRight
    KeyEvent.KEYCODE_NUM_LOCK -> RemoteKey.NumLock
    KeyEvent.KEYCODE_NUMPAD_DIVIDE -> RemoteKey.NumpadDivide
    KeyEvent.KEYCODE_NUMPAD_MULTIPLY -> RemoteKey.NumpadMultiply
    KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> RemoteKey.NumpadSubtract
    KeyEvent.KEYCODE_NUMPAD_ADD -> RemoteKey.NumpadAdd
    KeyEvent.KEYCODE_NUMPAD_ENTER -> RemoteKey.NumpadEnter
    KeyEvent.KEYCODE_NUMPAD_1 -> RemoteKey.Numpad1
    KeyEvent.KEYCODE_NUMPAD_2 -> RemoteKey.Numpad2
    KeyEvent.KEYCODE_NUMPAD_3 -> RemoteKey.Numpad3
    KeyEvent.KEYCODE_NUMPAD_4 -> RemoteKey.Numpad4
    KeyEvent.KEYCODE_NUMPAD_5 -> RemoteKey.Numpad5
    KeyEvent.KEYCODE_NUMPAD_6 -> RemoteKey.Numpad6
    KeyEvent.KEYCODE_NUMPAD_7 -> RemoteKey.Numpad7
    KeyEvent.KEYCODE_NUMPAD_8 -> RemoteKey.Numpad8
    KeyEvent.KEYCODE_NUMPAD_9 -> RemoteKey.Numpad9
    KeyEvent.KEYCODE_NUMPAD_0 -> RemoteKey.Numpad0
    KeyEvent.KEYCODE_NUMPAD_DOT -> RemoteKey.NumpadDecimal
    KeyEvent.KEYCODE_NUMPAD_COMMA -> RemoteKey.NumpadComma
    KeyEvent.KEYCODE_NUMPAD_EQUALS -> RemoteKey.NumpadEqual
    KeyEvent.KEYCODE_NUMPAD_LEFT_PAREN -> RemoteKey.NumpadLeftParen
    KeyEvent.KEYCODE_NUMPAD_RIGHT_PAREN -> RemoteKey.NumpadRightParen
    KeyEvent.KEYCODE_MENU -> RemoteKey.ContextMenu
    KeyEvent.KEYCODE_HELP -> RemoteKey.Help
    KeyEvent.KEYCODE_CUT -> RemoteKey.Cut
    KeyEvent.KEYCODE_COPY -> RemoteKey.Copy
    KeyEvent.KEYCODE_PASTE -> RemoteKey.Paste
    KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_MUTE -> RemoteKey.VolumeMute
    KeyEvent.KEYCODE_VOLUME_UP -> RemoteKey.VolumeUp
    KeyEvent.KEYCODE_VOLUME_DOWN -> RemoteKey.VolumeDown
    KeyEvent.KEYCODE_CTRL_LEFT -> RemoteKey.Control
    KeyEvent.KEYCODE_SHIFT_LEFT -> RemoteKey.Shift
    KeyEvent.KEYCODE_ALT_LEFT -> RemoteKey.Alt
    KeyEvent.KEYCODE_META_LEFT -> RemoteKey.Super
    KeyEvent.KEYCODE_CTRL_RIGHT -> RemoteKey.RightControl
    KeyEvent.KEYCODE_SHIFT_RIGHT -> RemoteKey.RightShift
    KeyEvent.KEYCODE_ALT_RIGHT -> RemoteKey.RightAlt
    KeyEvent.KEYCODE_META_RIGHT -> RemoteKey.RightSuper
    KeyEvent.KEYCODE_F1 -> RemoteKey.F1
    KeyEvent.KEYCODE_F2 -> RemoteKey.F2
    KeyEvent.KEYCODE_F3 -> RemoteKey.F3
    KeyEvent.KEYCODE_F4 -> RemoteKey.F4
    KeyEvent.KEYCODE_F5 -> RemoteKey.F5
    KeyEvent.KEYCODE_F6 -> RemoteKey.F6
    KeyEvent.KEYCODE_F7 -> RemoteKey.F7
    KeyEvent.KEYCODE_F8 -> RemoteKey.F8
    KeyEvent.KEYCODE_F9 -> RemoteKey.F9
    KeyEvent.KEYCODE_F10 -> RemoteKey.F10
    KeyEvent.KEYCODE_F11 -> RemoteKey.F11
    KeyEvent.KEYCODE_F12 -> RemoteKey.F12
    else -> null
}

private val FunctionKeys = listOf(
    RemoteKey.F1,
    RemoteKey.F2,
    RemoteKey.F3,
    RemoteKey.F4,
    RemoteKey.F5,
    RemoteKey.F6,
    RemoteKey.F7,
    RemoteKey.F8,
    RemoteKey.F9,
    RemoteKey.F10,
    RemoteKey.F11,
    RemoteKey.F12,
)
