package org.nanokvm.mobile.ui.screens

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.ManageSearch
import androidx.compose.material.icons.automirrored.rounded.ViewQuilt
import androidx.compose.material.icons.automirrored.rounded.ViewSidebar
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector
import org.nanokvm.mobile.R
import org.nanokvm.mobile.runtime.DesktopAction
import org.nanokvm.mobile.runtime.DesktopBinding
import org.nanokvm.mobile.runtime.DesktopLauncher
import org.nanokvm.mobile.runtime.DesktopRequest
import org.nanokvm.mobile.runtime.DesktopSettings
import org.nanokvm.mobile.runtime.parseDesktopShortcut
import org.nanokvm.mobile.runtime.PinchSlot
import org.nanokvm.mobile.runtime.request

internal data class ActionInfo(@StringRes val title: Int, val icon: ImageVector, val aliases: String)

internal fun DesktopAction.info(mac: Boolean): ActionInfo = when (this) {
    DesktopAction.Left -> ActionInfo(R.string.quick_cmd_left, Icons.AutoMirrored.Rounded.ViewSidebar, "snap tile window arrange left split side")
    DesktopAction.Right -> ActionInfo(R.string.quick_cmd_right, Icons.AutoMirrored.Rounded.ViewSidebar, "snap tile window arrange right split side")
    DesktopAction.Maximize -> ActionInfo(R.string.quick_cmd_maximize, Icons.Rounded.CropSquare, "maximize fill expand window")
    DesktopAction.Restore -> ActionInfo(R.string.quick_cmd_restore, Icons.Rounded.FilterNone, "down minimise minimize window previous size")
    DesktopAction.SnapLayouts -> ActionInfo(R.string.quick_cmd_snaplayouts, Icons.Rounded.GridView, "arrange windows tile split")
    DesktopAction.FullScreen -> ActionInfo(R.string.quick_cmd_fullscreen, Icons.Rounded.Fullscreen, "fullscreen expand")
    DesktopAction.Overview -> ActionInfo(if (mac) R.string.quick_mission else R.string.quick_cmd_overview, Icons.AutoMirrored.Rounded.ViewQuilt, "mission control overview all windows tasks")
    DesktopAction.SwitchApp -> ActionInfo(R.string.quick_cmd_switchapp, Icons.Rounded.FlipToFront, "last previous app switcher")
    DesktopAction.PreviousDesktop -> ActionInfo(R.string.quick_cmd_previousdesktop, Icons.Rounded.ArrowCircleLeft, "left space desktops")
    DesktopAction.NextDesktop -> ActionInfo(R.string.quick_cmd_nextdesktop, Icons.Rounded.ArrowCircleRight, "right space desktops")
    DesktopAction.ShowDesktop -> ActionInfo(if (mac) R.string.quick_expose else R.string.quick_cmd_showdesktop, Icons.Rounded.DesktopWindows, "hide windows expose")
    DesktopAction.NewDesktop -> ActionInfo(R.string.quick_cmd_newdesktop, Icons.Rounded.AddToPhotos, "create virtual desktop")
    DesktopAction.TopHalf -> ActionInfo(R.string.quick_cmd_tophalf, Icons.Rounded.VerticalAlignTop, "snap tile arrange window")
    DesktopAction.BottomHalf -> ActionInfo(R.string.quick_cmd_bottomhalf, Icons.Rounded.VerticalAlignBottom, "snap tile arrange window")
    DesktopAction.PreviousDisplay -> ActionInfo(R.string.quick_cmd_previousdisplay, Icons.Rounded.Monitor, "screen monitor")
    DesktopAction.NextDisplay -> ActionInfo(R.string.quick_cmd_nextdisplay, Icons.Rounded.Monitor, "screen monitor")
    DesktopAction.Explorer -> ActionInfo(R.string.quick_cmd_explorer, Icons.Rounded.FolderOpen, "files folders explorer")
    DesktopAction.Minimize -> ActionInfo(if (mac) R.string.quick_minimize else R.string.quick_cmd_minimize, Icons.Rounded.Minimize, "minimize windows")
    DesktopAction.NewWindow -> ActionInfo(R.string.quick_cmd_newwindow, Icons.Rounded.AddBox, "document file")
    DesktopAction.NewTab -> ActionInfo(R.string.quick_cmd_newtab, Icons.Rounded.Tab, "browser")
    DesktopAction.ReopenTab -> ActionInfo(R.string.quick_cmd_reopentab, Icons.Rounded.History, "restore last closed browser")
    DesktopAction.CloseTab -> ActionInfo(R.string.quick_cmd_closetab, Icons.Rounded.Close, "browser")
    DesktopAction.Address -> ActionInfo(R.string.quick_cmd_address, Icons.Rounded.Language, "url browser web link location")
    DesktopAction.Find -> ActionInfo(R.string.quick_cmd_find, Icons.Rounded.Search, "find text")
    DesktopAction.SelectAll -> ActionInfo(R.string.quick_cmd_selectall, Icons.Rounded.SelectAll, "selection")
    DesktopAction.Copy -> ActionInfo(R.string.quick_cmd_copy, Icons.Rounded.ContentCopy, "clipboard")
    DesktopAction.Paste -> ActionInfo(R.string.quick_cmd_paste, Icons.Rounded.ContentPaste, "clipboard")
    DesktopAction.Undo -> ActionInfo(R.string.quick_cmd_undo, Icons.AutoMirrored.Rounded.Undo, "edit")
    DesktopAction.Redo -> ActionInfo(R.string.quick_cmd_redo, Icons.AutoMirrored.Rounded.Redo, "edit")
    DesktopAction.ZoomIn -> ActionInfo(R.string.quick_cmd_zoomin, Icons.Rounded.ZoomIn, "larger")
    DesktopAction.ZoomOut -> ActionInfo(R.string.quick_cmd_zoomout, Icons.Rounded.ZoomOut, "smaller")
    DesktopAction.ResetZoom -> ActionInfo(R.string.quick_cmd_resetzoom, Icons.Rounded.CenterFocusStrong, "actual size")
    DesktopAction.Settings -> ActionInfo(R.string.quick_cmd_settings, Icons.Rounded.Settings, "preferences")
    DesktopAction.Dictate -> ActionInfo(R.string.quick_cmd_dictate, Icons.Rounded.Mic, "dictation dictate speech voice")
    DesktopAction.Clipboard -> ActionInfo(R.string.quick_cmd_clipboard, Icons.AutoMirrored.Rounded.Assignment, "paste")
    DesktopAction.ScreenCapture -> ActionInfo(R.string.quick_cmd_screencapture, Icons.Rounded.Screenshot, "capture snip clipping")
    DesktopAction.SearchMenus -> ActionInfo(R.string.quick_cmd_searchmenus, Icons.AutoMirrored.Rounded.ManageSearch, "command help")
    DesktopAction.Escape -> ActionInfo(R.string.quick_cmd_escape, Icons.AutoMirrored.Rounded.KeyboardReturn, "esc cancel")
}

internal val PinchSlot.editTitle: Int get() = when (this) {
    PinchSlot.TopLeft -> R.string.quick_slide_up_left
    PinchSlot.Top -> R.string.quick_slide_up
    PinchSlot.TopRight -> R.string.quick_slide_up_right
    PinchSlot.Left -> R.string.quick_slide_left
    PinchSlot.Right -> R.string.quick_slide_right
    PinchSlot.BottomLeft -> R.string.quick_slide_down_left
    PinchSlot.Bottom -> R.string.quick_slide_down
    PinchSlot.BottomRight -> R.string.quick_slide_down_right
    PinchSlot.Center -> R.string.quick_open
}

internal val DesktopLauncher.title: Int get() = when (this) {
    DesktopLauncher.WindowsSearch -> R.string.quick_windows
    DesktopLauncher.CommandPalette -> R.string.quick_palette
    DesktopLauncher.PowerToysRun -> R.string.quick_run
    DesktopLauncher.Spotlight -> R.string.quick_spotlight
}

internal fun String.shortcutDisplay(mac: Boolean): String =
    replace("Super", if (mac) "Cmd" else "Win").replace("Alt", if (mac) "Opt" else "Alt")
        .replace("ArrowLeft", "←").replace("ArrowRight", "→")
        .replace("ArrowUp", "↑").replace("ArrowDown", "↓")
        .replace("+", " + ")

internal data class QuickItem(
    val title: String,
    val icon: ImageVector,
    val request: DesktopRequest,
    val hint: String,
    val aliases: String = "",
    val binding: DesktopBinding? = null,
)

internal fun DesktopBinding.item(resources: Resources, launcher: DesktopLauncher): QuickItem {
    val mac = launcher.mac
    val request = request(launcher)
    val shortcut = (request as? DesktopRequest.Keys)?.sequence?.label?.shortcutDisplay(mac).orEmpty()
    return when (this) {
        is DesktopBinding.BuiltIn -> {
            val info = action.info(mac)
            QuickItem(
                resources.getString(info.title), info.icon, request,
                shortcut, info.aliases, this,
            )
        }
        is DesktopBinding.Shortcut -> {
            QuickItem(name, Icons.Rounded.Keyboard, request,
                shortcut, binding = this)
        }
        is DesktopBinding.App -> QuickItem(
            name, appIcon(name), request,
            resources.getString(R.string.quick_app_launch, resources.getString(launcher.title)), appAliases(name), this,
        )
    }
}

private fun appAliases(name: String) = "app launch open " + when (name) {
    "Visual Studio Code" -> "vscode vs code"
    "Terminal" -> "shell console"
    "Notepad" -> "text editor"
    "Google Chrome", "Microsoft Edge", "Firefox", "Safari" -> "browser"
    "ChatGPT" -> "chat gpt"
    else -> ""
}

private fun appIcon(name: String) = when (name) {
    "Notepad", "TextEdit", "Notes" -> Icons.Rounded.Description
    "Calculator" -> Icons.Rounded.Calculate
    "Microsoft Edge", "Google Chrome", "Firefox", "Safari" -> Icons.Rounded.Language
    "Terminal" -> Icons.Rounded.Terminal
    "Visual Studio Code", "Android Studio", "Xcode" -> Icons.Rounded.Code
    "Claude", "ChatGPT", "Slack", "Teams", "Discord" -> Icons.Rounded.ChatBubbleOutline
    "Finder" -> Icons.Rounded.FolderOpen
    else -> Icons.Rounded.Apps
}

internal fun quickCatalog(settings: DesktopSettings, resources: Resources): List<QuickItem> {
    val platformApps = if (settings.launcher.mac) listOf("Finder", "Safari", "Notes", "TextEdit", "Xcode")
        else listOf("Notepad", "Calculator", "Microsoft Edge", "Paint", "Teams")
    val apps = platformApps + listOf(
        "Google Chrome", "Firefox", "Visual Studio Code", "Terminal", "ChatGPT", "Claude", "Slack",
        "Discord", "Android Studio", "Spotify", "Obsidian", "Zoom",
    )
    val commands = DesktopAction.entries.map { DesktopBinding.BuiltIn(it) }.filter { it.validFor(settings.launcher) }
    return (settings.activeSlots.values + apps.map(DesktopBinding::App) + commands)
        .distinct().map { it.item(resources, settings.launcher) }
}

/** Preserve the original string for insertion. Only the ranking uses a folded query. */
internal fun quickMatches(items: List<QuickItem>, query: String): List<QuickItem> {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return items
    val terms = needle.split(' ').filter { it.isNotBlank() }
    val keys = if ('+' in needle) parseDesktopShortcut(needle) else null
    return items.mapNotNull { item ->
        val name = item.title.lowercase()
        val words = name.split(' ')
        val aliases = item.aliases.split(' ')
        val score = when {
            name == needle -> 0
            item.request is DesktopRequest.Keys && (item.request.sequence == keys ||
                item.hint.replace(" ", "").equals(needle.replace(" ", ""), ignoreCase = true)) -> 0
            name.startsWith(needle) -> 1
            words.any { it.startsWith(needle) } -> 2
            name.contains(needle) -> 3
            needle.length > 1 && words.joinToString("") { it.take(1) }.startsWith(needle) -> 4
            needle.length > 1 && needle in aliases -> 5
            needle.length > 1 && terms.all { part ->
                words.any { it.startsWith(part) } || aliases.any { it.startsWith(part) }
            } -> 6
            else -> return@mapNotNull null
        }
        score to item
    }.sortedBy { it.first }.map { it.second }
}
