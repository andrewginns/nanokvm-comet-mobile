package org.nanokvm.mobile.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.nanokvm.mobile.R
import org.nanokvm.mobile.runtime.DesktopAction
import org.nanokvm.mobile.runtime.DesktopBinding
import org.nanokvm.mobile.runtime.DesktopRequest
import org.nanokvm.mobile.runtime.DesktopSettings
import org.nanokvm.mobile.runtime.PinchSlot
import org.nanokvm.mobile.ui.input.DesktopChoice
import org.nanokvm.mobile.ui.theme.LocalConsoleColorScheme

/** Draw the occupied half explicitly. Left and right must stay distinct even on an RTL phone. */
@Composable
internal fun DesktopGlyph(item: QuickItem?, tint: Color, modifier: Modifier = Modifier) {
    val action = (item?.binding as? DesktopBinding.BuiltIn)?.action
    val horizontal = action == DesktopAction.Left || action == DesktopAction.Right
    if (!horizontal && action != DesktopAction.TopHalf && action != DesktopAction.BottomHalf) {
        Icon(item?.icon ?: Icons.Rounded.Search, null, modifier, tint)
        return
    }
    Canvas(modifier) {
        val unit = size.minDimension / 24
        drawRoundRect(tint, Offset(2 * unit, 4 * unit), Size(20 * unit, 16 * unit),
            CornerRadius(unit * 2), style = Stroke(1.8f * unit))
        val x = if (action == DesktopAction.Right) 12.8f else 4.7f
        val y = if (action == DesktopAction.BottomHalf) 12.8f else 6.7f
        drawRoundRect(tint, Offset(x * unit, y * unit),
            if (horizontal) Size(6.5f * unit, 10.6f * unit) else Size(14.6f * unit, 4.5f * unit),
            CornerRadius(unit),
        )
    }
}

@Composable
private fun rememberPad(settings: DesktopSettings): Map<PinchSlot, QuickItem?> {
    val resources = LocalResources.current
    return remember(settings, resources) {
        PinchSlot.entries.associateWith { settings.at(it)?.item(resources, settings.launcher) }
    }
}

/** A passive HUD. The original gesture stays on the trackpad until both thumbs are up. */
@Composable
internal fun PinchPreview(choice: DesktopChoice, settings: DesktopSettings, modifier: Modifier) {
    val colors = LocalConsoleColorScheme.current
    val pad = rememberPad(settings)
    val resources = LocalResources.current
    val direct = (choice as? DesktopChoice.Direct)?.action
    val extended = direct == DesktopAction.FullScreen
    val slot = if (extended) PinchSlot.Top else (choice as? DesktopChoice.Slot)?.slot
    val selected = if (direct != null) DesktopBinding.BuiltIn(direct).item(resources, settings.launcher)
        else slot?.let { pad[it] }
    val label = when (choice) {
        DesktopChoice.Cancel -> stringResource(R.string.quick_exit)
        else -> selected?.title ?: stringResource(R.string.quick_open)
    }
    val hint = when {
        slot == PinchSlot.Center -> stringResource(R.string.quick_slide)
        slot == PinchSlot.Top && !extended && slot !in settings.activeSlots -> stringResource(R.string.quick_more_up)
        else -> selected?.hint
    }
    Surface(
        modifier = modifier.zIndex(4f).testTag("desktop-preview").semantics {
            contentDescription = label
            liveRegion = LiveRegionMode.Polite
        },
        color = colors.controlSurface.copy(alpha = 0.96f),
        contentColor = colors.onSurface,
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(1.dp, colors.outline),
        shadowElevation = 6.dp,
    ) {
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            val available = maxHeight
            val spacing = if (available < 248.dp) 37.dp else 51.dp
            Column(
                Modifier.padding(horizontal = 14.dp, vertical = 12.dp).width(166.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (slot != null && available >= 196.dp) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        PinchSlot.entries.chunked(3).forEach { row ->
                            Row {
                                row.forEach { cell ->
                                    val active = cell == slot
                                    val scale by animateFloatAsState(if (active) 1.08f else 0.92f, tween(95), label = "choice")
                                    val fill by animateColorAsState(
                                        if (active) colors.active else colors.controlSurfaceElevated,
                                        tween(90), label = "fill",
                                    )
                                    Box(
                                        Modifier.size(spacing).padding(4.dp).scale(scale).background(fill, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        DesktopGlyph(
                                            if (active) selected else pad[cell],
                                            if (active) colors.onActive else colors.onSurface,
                                            Modifier.size(if (spacing < 40.dp) 18.dp else 23.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                } else if (selected != null && available >= 105.dp) {
                    DesktopGlyph(selected, colors.active, Modifier.size(28.dp))
                    Spacer(Modifier.height(4.dp))
                }
                Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (hint != null) {
                    Text(hint, color = colors.onSurfaceMuted, style = MaterialTheme.typography.bodySmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun ArrangePad(
    sideBySide: Boolean,
    settings: DesktopSettings,
    editing: Boolean,
    onEdit: (PinchSlot) -> Unit,
    search: () -> Unit,
    send: (DesktopRequest) -> Unit,
) {
    val pad = rememberPad(settings)
    val colors = LocalConsoleColorScheme.current
    val grid: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                PinchSlot.entries.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { cell ->
                            val item = pad[cell]
                            val title = item?.title ?: stringResource(R.string.quick_open)
                            val shape = RoundedCornerShape(16.dp)
                            val isSearch = cell == PinchSlot.Center
                            Column(
                                Modifier.weight(1f).testTag("quick-slot-" + cell.name)
                                    .clip(shape).background(if (isSearch) colors.active.copy(alpha = 0.13f) else colors.controlSurfaceElevated)
                                    .combinedClickable(
                                        onClick = {
                                            when {
                                                item == null -> search()
                                                editing -> onEdit(cell)
                                                else -> send(item.request)
                                            }
                                        },
                                        onLongClickLabel = if (isSearch) null else stringResource(R.string.quick_long_click, title),
                                        onLongClick = if (isSearch) null else ({ onEdit(cell) }),
                                    ).heightIn(min = if (sideBySide) 68.dp else 80.dp).padding(5.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    DesktopGlyph(item, if (isSearch) colors.active else colors.onSurface, Modifier.size(24.dp))
                                    if (editing && !isSearch) Icon(Icons.Rounded.Edit, null,
                                        Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).size(14.dp), colors.active)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(title, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall,
                                    color = if (isSearch) colors.active else colors.onSurface)
                            }
                        }
                    }
                }
            }
            QuickNote(stringResource(if (editing) R.string.quick_edit_hint else R.string.quick_assign_hint))
        }
    }
    if (sideBySide) {
        Row {
            grid(Modifier.weight(1.08f).verticalScroll(rememberScrollState()))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(10.dp)) {
                ExtraWindowActions(settings, send)
            }
        }
    } else Column(Modifier.verticalScroll(rememberScrollState())) {
        grid(Modifier)
        if (!editing) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
            ExtraWindowActions(settings, send)
        }
    }
}

@Composable
private fun ExtraWindowActions(settings: DesktopSettings, send: (DesktopRequest) -> Unit) {
    val resources = LocalResources.current
    val actions = if (settings.launcher.mac) listOf(DesktopAction.FullScreen, DesktopAction.ShowDesktop)
    else listOf(DesktopAction.SnapLayouts, DesktopAction.FullScreen, DesktopAction.TopHalf,
        DesktopAction.BottomHalf, DesktopAction.PreviousDisplay, DesktopAction.NextDisplay)
    actions.forEach { action ->
        val item = DesktopBinding.BuiltIn(action).item(resources, settings.launcher)
        QuickRow(item, Modifier.testTag("quick-extra-" + action.name)) { send(item.request) }
    }
    QuickNote(stringResource(if (settings.launcher.mac) R.string.quick_mac_help else R.string.quick_win_help))
}
