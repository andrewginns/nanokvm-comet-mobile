package org.nanokvm.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.ManageSearch
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.nanokvm.mobile.R
import org.nanokvm.mobile.runtime.*
import org.nanokvm.mobile.ui.theme.ConsoleMaterialTheme
import org.nanokvm.mobile.ui.theme.LocalConsoleColorScheme

private enum class Page { Search, Arrange, Directions, Settings, Edit }

@Composable
internal fun QuickOpenDialog(
    tools: DesktopTools,
    layout: KeyboardLayout,
    onSettings: (DesktopSettings) -> Unit,
    dismiss: () -> Unit,
) {
    var page by remember { mutableStateOf(Page.Search) }
    var query by remember { mutableStateOf("") }
    var target by remember { mutableStateOf(PinchSlot.Left) }
    var returnTo by remember { mutableStateOf(Page.Arrange) }
    val back = {
        when (page) {
            Page.Search -> dismiss()
            Page.Edit -> page = returnTo
            Page.Directions -> page = Page.Settings
            else -> page = Page.Search
        }
    }
    val currentBack by rememberUpdatedState(back)
    Dialog(
        onDismissRequest = back,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        ConsoleMaterialTheme {
            val colors = LocalConsoleColorScheme.current
            val settings = tools.settings
            val resources = LocalResources.current
            val catalog = remember(settings, resources) { quickCatalog(settings, resources) }
            val keyboard = LocalSoftwareKeyboardController.current
            LaunchedEffect(page) { if (page != Page.Search) keyboard?.hide() }
            Box(
                Modifier.fillMaxSize().onPreviewKeyEvent {
                    if (it.key == Key.Escape && it.type == KeyEventType.KeyUp) {
                        currentBack()
                        true
                    } else false
                },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { currentBack() } })
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                        .imePadding().padding(horizontal = 12.dp, vertical = 4.dp),
                    contentAlignment = if (page == Page.Search) Alignment.TopCenter else Alignment.Center,
                ) {
                    val compact = maxHeight < 208.dp
                    val inline = maxHeight < 100.dp
                    val sideBySide = page == Page.Arrange && maxWidth >= 640.dp && maxHeight < 540.dp
                    val wide = sideBySide || (page == Page.Search && compact)
                    // Use width as the preferred inset. Centring in the changing IME height
                    // moves the controls out from under a finger while the keyboard appears.
                    val topGap = if (page == Page.Search) {
                        (maxHeight - 358.dp).coerceIn(0.dp, minOf(maxWidth * 0.13f, 148.dp))
                    } else 0.dp
                    Surface(
                        modifier = Modifier.padding(top = topGap)
                            .widthIn(max = if (wide) 760.dp else 504.dp)
                            .heightIn(max = if (page == Page.Search) 484.dp else 780.dp)
                            .fillMaxWidth().testTag("quick-open"),
                        shape = RoundedCornerShape(if (compact) 18.dp else 24.dp),
                        color = colors.controlSurface,
                        border = BorderStroke(1.dp, colors.outline),
                        shadowElevation = 12.dp,
                    ) {
                        if (page == Page.Search) {
                            QuickSearch(
                                compact = compact,
                                inline = inline,
                                query = query,
                                updateQuery = { query = it },
                                settings = settings,
                                layout = layout,
                                catalog = catalog,
                                openSettings = { page = Page.Settings },
                                arrange = { page = Page.Arrange },
                                send = tools.send,
                                dismiss = dismiss,
                            )
                        } else Column {
                            val title = when (page) {
                                Page.Arrange -> stringResource(R.string.quick_arrange_windows)
                                Page.Directions -> stringResource(R.string.quick_customize)
                                Page.Settings -> stringResource(R.string.quick_search_settings)
                                Page.Edit -> stringResource(target.editTitle)
                                Page.Search -> ""
                            }
                            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = back, modifier = Modifier.testTag("quick-back")) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.quick_back))
                                }
                                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (page == Page.Arrange) {
                                    IconButton(onClick = { page = Page.Settings }, modifier = Modifier.testTag("quick-settings")) {
                                        Icon(Icons.Rounded.Tune, stringResource(R.string.quick_search_settings))
                                    }
                                }
                                CloseQuickOpen(dismiss)
                            }
                            HorizontalDivider()
                            when (page) {
                                Page.Arrange, Page.Directions -> ArrangePad(
                                    sideBySide = sideBySide,
                                    settings = settings,
                                    editing = page == Page.Directions,
                                    onEdit = {
                                        target = it
                                        returnTo = page
                                        page = Page.Edit
                                    },
                                    search = { page = Page.Search },
                                    send = tools.send,
                                )
                                Page.Settings -> QuickSettings(settings, onSettings) { page = Page.Directions }
                                Page.Edit -> EditDirection(target, settings, compact) {
                                    onSettings(settings.assign(target, it))
                                    page = returnTo
                                }
                                Page.Search -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CloseQuickOpen(dismiss: () -> Unit) {
    IconButton(onClick = dismiss, modifier = Modifier.testTag("quick-close")) {
        Icon(Icons.Rounded.Close, stringResource(R.string.quick_hide))
    }
}

@Composable
private fun QuickSearch(
    compact: Boolean,
    inline: Boolean,
    query: String,
    updateQuery: (String) -> Unit,
    settings: DesktopSettings,
    layout: KeyboardLayout,
    catalog: List<QuickItem>,
    openSettings: () -> Unit,
    arrange: () -> Unit,
    send: (DesktopRequest) -> Unit,
    dismiss: () -> Unit,
) {
    val colors = LocalConsoleColorScheme.current
    val launcher = settings.launcher
    val search = remember(query, launcher) { DesktopRequest.Search(launcher, query) }
    val canType = remember(query, layout) { DesktopRequest.canType(query, layout) }
    val searchName = stringResource(if (launcher.mac) R.string.quick_search_mac else R.string.quick_search_pc)
    val searchItem = QuickItem(
        stringResource(launcher.title), Icons.AutoMirrored.Rounded.ManageSearch,
        search, launcher.shortcut.shortcutDisplay(launcher.mac),
    )
    val resources = LocalResources.current
    val options = remember(catalog, query, canType, resources) {
        if (query.isEmpty() || !canType) emptyList() else buildList {
            val matches = if (query.isBlank()) emptyList() else quickMatches(catalog, query)
            addAll(matches.take(1))
            add(searchItem)
            add(QuickItem(resources.getString(R.string.quick_insert), Icons.Rounded.TextFields,
                DesktopRequest.Insert(query, false), ""))
            add(QuickItem(resources.getString(R.string.quick_insert_enter), Icons.AutoMirrored.Rounded.KeyboardReturn,
                DesktopRequest.Insert(query, true), ""))
            addAll(matches.drop(1))
        }
    }
    var selected by remember(query) { mutableIntStateOf(0) }
    val go = { if (canType) send(options.getOrNull(selected)?.request ?: search) }
    val overview = catalog.first { it.binding == DesktopBinding.BuiltIn(DesktopAction.Overview) }
    val suggested = remember(catalog, settings) {
        catalog.filter {
            it.binding is DesktopBinding.App || it.binding == DesktopBinding.BuiltIn(DesktopAction.Explorer) ||
                it.binding in settings.activeSlots.values
        }.sortedBy {
            when {
                it.binding in settings.activeSlots.values -> 0
                it.binding == DesktopBinding.BuiltIn(DesktopAction.Explorer) -> 1
                else -> 2
            }
        }
    }
    val strip: @Composable (Modifier) -> Unit = { modifier ->
        CompactResults(modifier, query, options, selected, searchItem, searchName, overview, suggested, arrange, send)
    }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(focus) {
        focus.requestFocus()
        keyboard?.show()
    }
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp).heightIn(min = if (compact) 48.dp else 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (query.isEmpty()) {
                Icon(Icons.Rounded.Search, null, Modifier.size(48.dp).padding(12.dp), tint = colors.active)
            } else {
                IconButton(onClick = {
                    updateQuery("")
                    focus.requestFocus()
                    keyboard?.show()
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.quick_clear), tint = colors.active)
                }
            }
            val fieldLabel = stringResource(R.string.quick_title)
            BasicTextField(
                value = query,
                onValueChange = { updateQuery(it) },
                modifier = Modifier.weight(1f).padding(start = 2.dp, end = 6.dp)
                    .focusRequester(focus).testTag("quick-query").semantics { contentDescription = fieldLabel }
                    .onPreviewKeyEvent { event ->
                        when (event.key) {
                            Key.Enter, Key.NumPadEnter -> {
                                if (event.type == KeyEventType.KeyUp) go()
                                true
                            }
                            Key.DirectionUp, Key.DirectionDown -> {
                                if (options.isEmpty()) return@onPreviewKeyEvent false
                                if (event.type == KeyEventType.KeyDown) {
                                    val step = if (event.key == Key.DirectionUp) -1 else 1
                                    selected = (selected + step).coerceIn(0, options.lastIndex)
                                }
                                true
                            }
                            else -> false
                        }
                    },
                singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { go() }),
                cursorBrush = SolidColor(colors.active),
                textStyle = MaterialTheme.typography.titleMedium.copy(color = colors.onSurface),
                decorationBox = { editor ->
                    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text(fieldLabel, style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        editor()
                    }
                },
            )
            if (query.isEmpty()) {
                IconButton(onClick = openSettings, modifier = Modifier.testTag("quick-settings")) {
                    Icon(Icons.Rounded.Tune, stringResource(R.string.quick_search_settings), tint = colors.onSurfaceMuted)
                }
            }
            if (inline) strip(Modifier.weight(1.6f))
            CloseQuickOpen(dismiss)
        }
        if (inline) return@Column
        HorizontalDivider()
        if (compact) {
            strip(Modifier.fillMaxWidth())
            return@Column
        }
        // The two insert options share one row in portrait. Keep keyboard order identical
        // to the compact list, which displays every option separately.
        val rowStarts = options.indices.filterNot { (options[it].request as? DesktopRequest.Insert)?.pressReturn == true }
        val selectedRow = rowStarts.indexOfLast { it <= selected }.coerceAtLeast(0)
        LazyColumn(
            modifier = Modifier.fillMaxWidth().testTag("quick-results"),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            state = rememberResultsState(query, selectedRow),
        ) {
            if (query.isEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        QuickTile(searchName, Icons.AutoMirrored.Rounded.ManageSearch, Modifier.weight(1f).testTag("quick-host-search")) {
                            send(search)
                        }
                        QuickTile(stringResource(R.string.quick_arrange), Icons.Rounded.GridView,
                            Modifier.weight(1f).testTag("quick-arrange"), click = arrange)
                        QuickTile(overview.title, overview.icon, Modifier.weight(1f).testTag("quick-overview")) {
                            send(overview.request)
                        }
                    }
                }
                item {
                    QuickSection(stringResource(if (settings.activeSlots.isEmpty()) R.string.quick_suggested else R.string.quick_suggested_custom))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        suggested.forEach { item ->
                            Column(
                                Modifier.width(82.dp).clip(RoundedCornerShape(12.dp))
                                    .clickable { send(item.request) }.padding(vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                val accent = item.accent()
                                Box(Modifier.size(42.dp).background(accent.copy(alpha = 0.13f), RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center) {
                                    DesktopGlyph(item, accent, Modifier.size(22.dp))
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                item {
                    QuickNote(stringResource(R.string.quick_apps_hint))
                    QuickNote(stringResource(if (settings.gestures) R.string.quick_hint else R.string.quick_no_gestures))
                }
            } else if (options.isEmpty()) {
                item { InvalidQuery(query) }
            } else items(rowStarts) { index ->
                val option = options[index]
                if (option.request is DesktopRequest.Insert) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (id in index..index + 1) {
                            val insert = options[id]
                            QuickTile(insert.title, insert.icon, Modifier.weight(1f).testTag(insert.optionTag(id)),
                                compact = true, selected = selected == id) { send(insert.request) }
                        }
                    }
                } else {
                    QuickRow(option, Modifier.testTag(option.optionTag(index)), selected == index) { send(option.request) }
                }
            }
        }
    }
}

private fun QuickItem.optionTag(index: Int) = when (request) {
    is DesktopRequest.Search -> "quick-search-query"
    is DesktopRequest.Insert -> if (request.pressReturn) "quick-return" else "quick-insert"
    else -> if (index == 0) "quick-best" else "quick-result-$index"
}

@Composable
private fun rememberResultsState(query: String, selectedRow: Int): LazyListState {
    val list = rememberLazyListState()
    LaunchedEffect(query, selectedRow) {
        val info = list.layoutInfo
        val visible = info.visibleItemsInfo.any {
            it.index == selectedRow && it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset
        }
        if (selectedRow == 0 || !visible) list.scrollToItem(selectedRow)
    }
    return list
}

@Composable
private fun InvalidQuery(query: String) {
    QuickNote(
        if (query.length > DesktopRequest.MAX_TEXT) stringResource(R.string.quick_too_long, DesktopRequest.MAX_TEXT)
        else stringResource(R.string.quick_unsupported),
        warning = true,
    )
}

/** The IME can leave as little as 100 dp in landscape. Scroll sideways instead of clipping labels. */
@Composable
private fun CompactResults(
    modifier: Modifier,
    query: String,
    options: List<QuickItem>,
    selected: Int,
    search: QuickItem,
    searchName: String,
    overview: QuickItem,
    suggested: List<QuickItem>,
    arrange: () -> Unit,
    send: (DesktopRequest) -> Unit,
) {
    LazyRow(
        modifier.testTag("quick-results"),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        state = rememberResultsState(query, selected),
    ) {
        if (query.isEmpty()) {
            item { QuickPill(searchName, search.icon, "quick-host-search") { send(search.request) } }
            item { QuickPill(stringResource(R.string.quick_arrange), Icons.Rounded.GridView, "quick-arrange", click = arrange) }
            item { QuickPill(overview.title, overview.icon, "quick-overview") { send(overview.request) } }
            items(suggested) { item -> QuickPill(item.title, item.icon) { send(item.request) } }
        } else if (options.isEmpty()) {
            item { Box(Modifier.widthIn(max = 314.dp)) { InvalidQuery(query) } }
        } else itemsIndexed(options) { index, item ->
            QuickPill(item.title, item.icon, item.optionTag(index), selected == index, item) { send(item.request) }
        }
    }
}

@Composable
private fun QuickPill(
    label: String,
    icon: ImageVector,
    tag: String? = null,
    primary: Boolean = false,
    item: QuickItem? = null,
    click: () -> Unit,
) {
    val colors = LocalConsoleColorScheme.current
    Row(
        (if (tag == null) Modifier else Modifier.testTag(tag)).clip(RoundedCornerShape(14.dp))
            .background(if (primary) colors.active.copy(0.15f) else colors.controlSurfaceElevated)
            .semantics { if (primary) selected = true }.clickable(onClick = click).heightIn(min = 48.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (item != null) DesktopGlyph(item, colors.active, Modifier.size(21.dp))
        else Icon(icon, null, Modifier.size(21.dp), colors.active)
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

private fun QuickItem.accent(): Color = when {
    binding == DesktopBinding.BuiltIn(DesktopAction.Explorer) || title == "Finder" -> Color(0xFFFFCC75)
    title == "Calculator" || title == "Safari" -> Color(0xFFA5A0FE)
    title == "Notepad" || title == "Notes" || title == "TextEdit" -> Color(0xFF82BBFA)
    title == "Microsoft Edge" || title == "Spotify" -> Color(0xFF5ADBC0)
    title == "Paint" || title == "Firefox" || title == "Claude" -> Color(0xFFFFA788)
    else -> Color(0xFFB2CDDE)
}

@Composable
private fun QuickTile(
    title: String,
    icon: ImageVector,
    modifier: Modifier,
    compact: Boolean = false,
    selected: Boolean = false,
    click: () -> Unit,
) {
    val colors = LocalConsoleColorScheme.current
    Column(
        modifier.clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.active.copy(alpha = 0.15f) else colors.controlSurfaceElevated)
            .semantics { if (selected) this.selected = true }
            .clickable(onClick = click).heightIn(min = if (compact) 58.dp else 76.dp).padding(5.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(if (compact) 18.dp else 24.dp), tint = colors.active)
        Spacer(Modifier.height(4.dp))
        Text(title, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun QuickNote(message: String, warning: Boolean = false) {
    val colors = LocalConsoleColorScheme.current
    Text(message, Modifier.padding(horizontal = 8.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall,
        color = if (warning) colors.warning else colors.onSurfaceMuted)
}

@Composable
internal fun QuickSection(title: String) {
    Text(title, Modifier.padding(start = 8.dp, top = 10.dp, bottom = 6.dp),
        style = MaterialTheme.typography.labelLarge, color = LocalConsoleColorScheme.current.onSurfaceMuted)
}

@Composable
internal fun QuickRow(item: QuickItem, modifier: Modifier = Modifier, selected: Boolean = false, click: () -> Unit) {
    val colors = LocalConsoleColorScheme.current
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (selected) colors.active.copy(alpha = 0.13f) else Color.Transparent)
            .semantics { if (selected) this.selected = true }.clickable(onClick = click).heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DesktopGlyph(item, if (selected) colors.active else colors.onSurfaceMuted, Modifier.size(22.dp))
        Text(item.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2,
            fontWeight = FontWeight.Medium, overflow = TextOverflow.Ellipsis)
        Text(item.hint, Modifier.widthIn(max = 152.dp).clip(RoundedCornerShape(7.dp))
            .background(colors.outline.copy(alpha = 0.45f)).padding(horizontal = 7.dp, vertical = 4.dp),
            maxLines = 2, textAlign = TextAlign.End, overflow = TextOverflow.Ellipsis,
            color = if (selected) colors.active else colors.onSurfaceMuted, style = MaterialTheme.typography.bodySmall)
    }
}
