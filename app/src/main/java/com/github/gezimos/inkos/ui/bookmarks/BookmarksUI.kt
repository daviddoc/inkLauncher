package com.github.gezimos.inkos.ui.bookmarks

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.gezimos.inkos.R
import com.github.gezimos.inkos.data.bookmarks.BookmarkIconCatalog
import com.github.gezimos.inkos.data.bookmarks.BookmarkNode
import com.github.gezimos.inkos.data.bookmarks.BookmarkTreeRow
import com.github.gezimos.inkos.style.SettingsTheme
import com.github.gezimos.inkos.style.Theme
import com.github.gezimos.inkos.style.rememberScreenScale
import com.github.gezimos.inkos.style.scaled
import com.github.gezimos.inkos.ui.compose.inkOsSafeDrawingPadding
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

@Composable
fun BookmarksScreen(
    state: BookmarksUiState,
    keyboardState: BookmarksKeyboardState = BookmarksKeyboardState(),
    onTouchInteraction: () -> Unit = {},
    onSearchFocused: () -> Unit = {},
    onUrlFocused: () -> Unit = {},
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitQuery: () -> Unit,
    onToggleFolder: (String) -> Unit,
    onToggleExpandAll: () -> Unit,
    onOpenLink: (BookmarkNode.Link) -> Unit,
    onCopyLink: (BookmarkNode.Link) -> Unit,
    onToggleSettingsPanel: () -> Unit,
    onSetShowFolderIcons: (Boolean) -> Unit,
    onSetShowBookmarkIcons: (Boolean) -> Unit,
    onSyncUrl: (String) -> Unit,
    onImportFile: () -> Unit,
    onDismissBanner: () -> Unit
) {
    val scale = rememberScreenScale()
    val focusRequester = remember { FocusRequester() }
    val urlFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        delay(120)
        try {
            focusRequester.requestFocus()
            keyboardController?.show()
        } catch (_: Exception) {
        }
    }

    LaunchedEffect(keyboardState.searchFocusTick) {
        if (keyboardState.searchFocusTick > 0) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    LaunchedEffect(keyboardState.urlFocusTick) {
        if (keyboardState.urlFocusTick > 0) {
            runCatching { urlFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(keyboardState.clearFocusTick) {
        if (keyboardState.clearFocusTick > 0) {
            runCatching {
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
            }
        }
    }

    LaunchedEffect(keyboardState.focusedRowIndex, keyboardState.zone, keyboardState.isKeyboardActive, state.visibleRows.size) {
        if (keyboardState.isKeyboardActive && keyboardState.zone == BookmarksFocusZone.LIST && state.visibleRows.isNotEmpty()) {
            val idx = keyboardState.focusedRowIndex.coerceIn(0, state.visibleRows.lastIndex)
            val visibleItems = listState.layoutInfo.visibleItemsInfo
            val isVisible = visibleItems.any { it.index == idx }
            if (!isVisible) {
                runCatching { listState.scrollToItem(idx) }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Theme.colors.background)
            .inkOsSafeDrawingPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
        ) {
            BookmarksTopBar(
                state = state,
                focusedAction = if (keyboardState.isKeyboardActive && keyboardState.zone == BookmarksFocusZone.TOP_BAR) {
                    keyboardState.topBarAction
                } else null,
                onBack = { onTouchInteraction(); onBack() },
                onToggleExpandAll = { onTouchInteraction(); onToggleExpandAll() },
                onRefresh = { onTouchInteraction(); onSyncUrl(state.url) },
                onToggleSettings = { onTouchInteraction(); onToggleSettingsPanel() }
            )

            BookmarksSearchBar(
                query = state.query,
                focusRequester = focusRequester,
                isKeyboardFocused = keyboardState.isKeyboardActive && keyboardState.zone == BookmarksFocusZone.SEARCH,
                onFocused = onSearchFocused,
                onQueryChange = onQueryChange,
                onSubmit = onSubmitQuery
            )

            if (state.showSettingsPanel) {
                BookmarksOptionsPanel(
                    state = state,
                    urlFocusRequester = urlFocusRequester,
                    focusedOption = if (keyboardState.isKeyboardActive && keyboardState.zone == BookmarksFocusZone.OPTIONS) {
                        keyboardState.optionItem
                    } else null,
                    onUrlFocused = onUrlFocused,
                    onSetShowFolderIcons = { onTouchInteraction(); onSetShowFolderIcons(it) },
                    onSetShowBookmarkIcons = { onTouchInteraction(); onSetShowBookmarkIcons(it) },
                    onSyncUrl = { onTouchInteraction(); onSyncUrl(it) },
                    onImportFile = { onTouchInteraction(); onImportFile() }
                )
            }

            val bannerText = state.errorMessage ?: state.statusMessage
            if (!bannerText.isNullOrBlank()) {
                BookmarksStatusBanner(
                    message = bannerText,
                    isError = state.errorMessage != null,
                    onDismiss = onDismissBanner
                )
            }

            when {
                state.isLoadingCache || (state.isSyncing && state.document == null) -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                color = Theme.colors.text,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = stringResource(R.string.bookmarks_loading),
                                style = SettingsTheme.typography.item,
                                color = Theme.colors.text.copy(alpha = 0.7f)
                            )
                        }
                    }
                }

                state.document == null -> {
                    BookmarksEmptyState(
                        onSyncNow = { onSyncUrl(state.url) },
                        onImportFile = onImportFile
                    )
                }

                state.visibleRows.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (state.isSearching) {
                                stringResource(R.string.bookmarks_no_results)
                            } else {
                                stringResource(R.string.bookmarks_empty)
                            },
                            style = SettingsTheme.typography.item,
                            color = Theme.colors.text.copy(alpha = 0.65f)
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("bookmarks_list"),
                        contentPadding = PaddingValues(
                            top = 4.dp.scaled(scale),
                            bottom = 24.dp.scaled(scale)
                        )
                    ) {
                        itemsIndexed(
                            items = state.visibleRows,
                            key = { _, row ->
                                when (val node = row.node) {
                                    is BookmarkNode.Folder -> "f:${node.id}"
                                    is BookmarkNode.Link -> "l:${node.id}"
                                    is BookmarkNode.Separator -> "s:${node.id}"
                                }
                            }
                        ) { index, row ->
                            val isRowFocused = keyboardState.isKeyboardActive &&
                                keyboardState.zone == BookmarksFocusZone.LIST &&
                                keyboardState.focusedRowIndex == index
                            when (val node = row.node) {
                                is BookmarkNode.Folder -> BookmarkFolderRow(
                                    row = row,
                                    folder = node,
                                    showFolderIcons = state.showFolderIcons,
                                    isKeyboardFocused = isRowFocused,
                                    onClick = { onTouchInteraction(); onToggleFolder(node.id) }
                                )

                                is BookmarkNode.Link -> BookmarkLinkRow(
                                    row = row,
                                    link = node,
                                    showBookmarkIcons = state.showBookmarkIcons,
                                    showNickBadge = state.isSearching && node.nick.isNotBlank(),
                                    isKeyboardFocused = isRowFocused,
                                    onClick = { onTouchInteraction(); onOpenLink(node) },
                                    onLongClick = { onTouchInteraction(); onCopyLink(node) }
                                )

                                is BookmarkNode.Separator -> Unit
                            }
                        }
                    }
                }
            }

            if (keyboardState.isKeyboardActive) {
                HorizontalDivider(thickness = 1.dp, color = Theme.colors.text.copy(alpha = 0.25f))
                Text(
                    text = stringResource(R.string.bookmarks_keyboard_hint),
                    style = SettingsTheme.typography.item.copy(fontSize = 11.sp),
                    color = Theme.colors.text.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("bookmarks_keyboard_hint")
                )
            }
        }
    }
}

@Composable
private fun BookmarksTopBar(
    state: BookmarksUiState,
    focusedAction: BookmarksTopBarAction? = null,
    onBack: () -> Unit,
    onToggleExpandAll: () -> Unit,
    onRefresh: () -> Unit,
    onToggleSettings: () -> Unit
) {
    val ink = Theme.colors.text
    val focusShape = RoundedCornerShape(8.dp)
    fun focusBorder(action: BookmarksTopBarAction): Modifier = if (focusedAction == action) {
        Modifier.border(2.dp, ink, focusShape)
    } else Modifier

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .then(focusBorder(BookmarksTopBarAction.BACK))
                .testTag("bookmarks_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.bookmarks_back),
                tint = ink
            )
        }

        Text(
            text = stringResource(R.string.bookmarks_title).uppercase(),
            style = SettingsTheme.typography.item.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.6.sp
            ),
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp)
        )

        if (state.document != null) {
            IconButton(
                onClick = onToggleExpandAll,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .then(focusBorder(BookmarksTopBarAction.EXPAND_ALL))
                    .testTag("bookmarks_expand_toggle_button")
            ) {
                Icon(
                    imageVector = if (state.allExpanded) Icons.Rounded.UnfoldLess else Icons.Rounded.UnfoldMore,
                    contentDescription = stringResource(
                        if (state.allExpanded) R.string.bookmarks_collapse_all else R.string.bookmarks_expand_all
                    ),
                    tint = ink
                )
            }
        }

        IconButton(
            onClick = onRefresh,
            enabled = !state.isSyncing,
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .then(focusBorder(BookmarksTopBarAction.REFRESH))
                .testTag("bookmarks_sync_button")
        ) {
            if (state.isSyncing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = ink,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.bookmarks_sync_now),
                    tint = ink
                )
            }
        }

        IconButton(
            onClick = onToggleSettings,
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .then(focusBorder(BookmarksTopBarAction.SETTINGS))
                .testTag("bookmarks_settings_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = stringResource(R.string.bookmarks_options),
                tint = ink
            )
        }
    }
}

@Composable
private fun BookmarksSearchBar(
    query: String,
    focusRequester: FocusRequester,
    isKeyboardFocused: Boolean = false,
    onFocused: () -> Unit = {},
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.bookmarks_search_placeholder),
                        style = SettingsTheme.typography.item,
                        color = Theme.colors.text.copy(alpha = 0.48f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = SettingsTheme.typography.item.copy(color = Theme.colors.text),
                    cursorBrush = SolidColor(Theme.colors.text),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = { onSubmit() },
                        onSearch = { onSubmit() },
                        onDone = { onSubmit() }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { if (it.isFocused) onFocused() }
                        .testTag("bookmarks_search_input")
                )
            }

            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("bookmarks_clear_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.bookmarks_clear_search),
                        tint = Theme.colors.text.copy(alpha = 0.75f)
                    )
                }
            }
        }

        HorizontalDivider(
            thickness = if (isKeyboardFocused) 2.5.dp else 1.dp,
            color = if (isKeyboardFocused) Theme.colors.text else Theme.colors.text.copy(alpha = 0.28f)
        )
    }
}

@Composable
private fun BookmarksOptionsPanel(
    state: BookmarksUiState,
    urlFocusRequester: FocusRequester,
    focusedOption: BookmarksOptionItem? = null,
    onUrlFocused: () -> Unit = {},
    onSetShowFolderIcons: (Boolean) -> Unit,
    onSetShowBookmarkIcons: (Boolean) -> Unit,
    onSyncUrl: (String) -> Unit,
    onImportFile: () -> Unit
) {
    var draftUrl by remember(state.url) { mutableStateOf(state.url) }
    val ink = Theme.colors.text

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .border(
                width = if (focusedOption != null) 2.dp else 1.dp,
                color = if (focusedOption != null) ink else ink.copy(alpha = 0.25f),
                shape = RoundedCornerShape(8.dp)
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OptionSwitchRow(
            label = stringResource(R.string.bookmarks_show_folder_icons),
            checked = state.showFolderIcons,
            isKeyboardFocused = focusedOption == BookmarksOptionItem.FOLDER_ICONS,
            onCheckedChange = onSetShowFolderIcons,
            testTag = "bookmarks_toggle_folder_icons"
        )

        OptionSwitchRow(
            label = stringResource(R.string.bookmarks_show_bookmark_icons),
            checked = state.showBookmarkIcons,
            isKeyboardFocused = focusedOption == BookmarksOptionItem.BOOKMARK_ICONS,
            onCheckedChange = onSetShowBookmarkIcons,
            testTag = "bookmarks_toggle_bookmark_icons"
        )

        HorizontalDivider(
            thickness = 1.dp,
            color = ink.copy(alpha = 0.16f)
        )

        Text(
            text = stringResource(R.string.bookmarks_source_url_label),
            style = SettingsTheme.typography.item.copy(fontSize = 13.sp),
            color = ink.copy(alpha = 0.72f)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = if (focusedOption == BookmarksOptionItem.URL_INPUT) 2.dp else 1.dp,
                    color = if (focusedOption == BookmarksOptionItem.URL_INPUT) ink else ink.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(6.dp)
                )
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            BasicTextField(
                value = draftUrl,
                onValueChange = { draftUrl = it },
                singleLine = true,
                textStyle = SettingsTheme.typography.item.copy(
                    fontSize = 13.sp,
                    color = ink
                ),
                cursorBrush = SolidColor(ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSyncUrl(draftUrl) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(urlFocusRequester)
                    .onFocusChanged { if (it.isFocused) onUrlFocused() }
                    .testTag("bookmarks_url_input")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onSyncUrl(draftUrl) },
                enabled = !state.isSyncing,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .then(
                        if (focusedOption == BookmarksOptionItem.SYNC_NOW) {
                            Modifier.border(2.dp, ink, RoundedCornerShape(24.dp))
                        } else Modifier
                    )
                    .testTag("bookmarks_sync_url_button")
            ) {
                Text(
                    text = stringResource(R.string.bookmarks_sync_now),
                    style = SettingsTheme.typography.button,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = onImportFile,
                enabled = !state.isSyncing,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .then(
                        if (focusedOption == BookmarksOptionItem.IMPORT_FILE) {
                            Modifier.border(2.dp, ink, RoundedCornerShape(24.dp))
                        } else Modifier
                    )
                    .testTag("bookmarks_import_file_button")
            ) {
                Text(
                    text = stringResource(R.string.bookmarks_import_file),
                    style = SettingsTheme.typography.button,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val doc = state.document
        if (doc != null || state.lastSyncAt > 0L) {
            val formattedSync = remember(state.lastSyncAt) {
                if (state.lastSyncAt > 0L) {
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(Date(state.lastSyncAt))
                } else {
                    ""
                }
            }
            val meta = buildString {
                if (doc != null) {
                    append(stringResource(R.string.bookmarks_counts, doc.totalFolders, doc.totalLinks))
                }
                if (formattedSync.isNotEmpty()) {
                    if (isNotEmpty()) append(" · ")
                    append(stringResource(R.string.bookmarks_last_sync, formattedSync))
                }
            }
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = SettingsTheme.typography.item.copy(fontSize = 12.sp),
                    color = Theme.colors.text.copy(alpha = 0.6f)
                )
            }
        }
    }
}

@Composable
private fun OptionSwitchRow(
    label: String,
    checked: Boolean,
    isKeyboardFocused: Boolean = false,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .then(
                if (isKeyboardFocused) {
                    Modifier.border(2.dp, Theme.colors.text, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp)
                } else Modifier
            )
            .clickable { onCheckedChange(!checked) }
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = SettingsTheme.typography.item,
            color = Theme.colors.text,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Theme.colors.background,
                checkedTrackColor = Theme.colors.text,
                uncheckedThumbColor = Theme.colors.text,
                uncheckedTrackColor = Theme.colors.background,
                uncheckedBorderColor = Theme.colors.text.copy(alpha = 0.6f)
            )
        )
    }
}

@Composable
private fun BookmarksStatusBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .border(
                width = 1.dp,
                color = Theme.colors.text.copy(alpha = if (isError) 0.55f else 0.25f),
                shape = RoundedCornerShape(6.dp)
            )
            .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = message,
            style = SettingsTheme.typography.item.copy(fontSize = 13.sp),
            color = Theme.colors.text,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.bookmarks_dismiss_message),
                tint = Theme.colors.text
            )
        }
    }
}

@Composable
private fun BookmarksEmptyState(
    onSyncNow: () -> Unit,
    onImportFile: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.bookmarks_empty),
                style = SettingsTheme.typography.item,
                color = Theme.colors.text.copy(alpha = 0.78f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onSyncNow,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.bookmarks_sync_now),
                        style = SettingsTheme.typography.button,
                        color = Theme.colors.text
                    )
                }
                TextButton(
                    onClick = onImportFile,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.bookmarks_import_file),
                        style = SettingsTheme.typography.button,
                        color = Theme.colors.text
                    )
                }
            }
        }
    }
}

@Composable
private fun BookmarkFolderRow(
    row: BookmarkTreeRow,
    folder: BookmarkNode.Folder,
    showFolderIcons: Boolean,
    isKeyboardFocused: Boolean = false,
    onClick: () -> Unit
) {
    val indent = (row.depth.coerceAtMost(5) * 18).dp
    val contentAlpha = if (!isKeyboardFocused && row.isContextAncestor) 0.52f else 1f
    val iconSpec = remember(folder.icon, showFolderIcons) {
        if (showFolderIcons) BookmarkIconCatalog.resolveForFolder(folder.icon) else null
    }
    val fgColor = if (isKeyboardFocused) Theme.colors.background else Theme.colors.text
    val bgModifier = if (isKeyboardFocused) {
        Modifier
            .padding(horizontal = 8.dp)
            .background(Theme.colors.text, RoundedCornerShape(6.dp))
    } else Modifier

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(bgModifier)
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick)
            .padding(
                start = (if (isKeyboardFocused) 6.dp else 12.dp) + indent,
                end = if (isKeyboardFocused) 10.dp else 16.dp,
                top = 6.dp,
                bottom = 6.dp
            )
            .alpha(contentAlpha),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (row.isExpanded) {
                Icons.Rounded.KeyboardArrowDown
            } else {
                Icons.AutoMirrored.Rounded.KeyboardArrowRight
            },
            contentDescription = stringResource(
                if (row.isExpanded) R.string.bookmarks_folder_expanded else R.string.bookmarks_folder_collapsed
            ),
            tint = fgColor,
            modifier = Modifier.size(18.dp)
        )

        Spacer(modifier = Modifier.width(6.dp))

        if (iconSpec != null) {
            BookmarkIconCanvas(
                spec = iconSpec,
                tint = fgColor,
                size = 18.dp
            )
            Spacer(modifier = Modifier.width(8.dp))
        }

        Text(
            text = folder.title,
            style = SettingsTheme.typography.item.copy(fontWeight = FontWeight.Bold),
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookmarkLinkRow(
    row: BookmarkTreeRow,
    link: BookmarkNode.Link,
    showBookmarkIcons: Boolean,
    showNickBadge: Boolean,
    isKeyboardFocused: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val indent = (row.depth.coerceAtMost(5) * 18).dp
    val iconSpec = remember(link.icon, link.url, showBookmarkIcons) {
        if (showBookmarkIcons) BookmarkIconCatalog.resolveForLink(link.icon, link.url) else null
    }
    val fgColor = if (isKeyboardFocused) Theme.colors.background else Theme.colors.text
    val bgModifier = if (isKeyboardFocused) {
        Modifier
            .padding(horizontal = 8.dp)
            .background(Theme.colors.text, RoundedCornerShape(6.dp))
    } else Modifier

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(bgModifier)
            .defaultMinSize(minHeight = 48.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(
                start = (if (isKeyboardFocused) 24.dp else 32.dp) + indent,
                end = if (isKeyboardFocused) 10.dp else 16.dp,
                top = 6.dp,
                bottom = 6.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconSpec != null) {
            BookmarkIconCanvas(
                spec = iconSpec,
                tint = fgColor,
                size = 17.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
        }

        Text(
            text = link.title,
            style = SettingsTheme.typography.item.copy(fontWeight = FontWeight.SemiBold),
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (showNickBadge) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = link.nick,
                style = SettingsTheme.typography.item.copy(fontSize = 12.sp),
                color = fgColor.copy(alpha = 0.72f),
                maxLines = 1
            )
        }
    }
}
