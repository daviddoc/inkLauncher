package com.github.gezimos.inkos.ui.bookmarks

import com.github.gezimos.inkos.data.bookmarks.BookmarkNode
import com.github.gezimos.inkos.data.bookmarks.BookmarkTreeRow
import com.github.gezimos.inkos.ui.keyboard.KeyboardInput
import com.github.gezimos.inkos.ui.keyboard.NavKey

enum class BookmarksFocusZone {
    TOP_BAR,
    SEARCH,
    OPTIONS,
    LIST
}

enum class BookmarksTopBarAction {
    BACK,
    EXPAND_ALL,
    REFRESH,
    SETTINGS
}

enum class BookmarksOptionItem {
    FOLDER_ICONS,
    BOOKMARK_ICONS,
    URL_INPUT,
    SYNC_NOW,
    IMPORT_FILE
}

data class BookmarksKeyboardState(
    val isKeyboardActive: Boolean = false,
    val zone: BookmarksFocusZone = BookmarksFocusZone.SEARCH,
    val topBarAction: BookmarksTopBarAction = BookmarksTopBarAction.BACK,
    val optionItem: BookmarksOptionItem = BookmarksOptionItem.FOLDER_ICONS,
    val focusedRowIndex: Int = 0,
    val searchFocusTick: Int = 0,
    val urlFocusTick: Int = 0,
    val clearFocusTick: Int = 0
) {
    val isEditingText: Boolean
        get() = zone == BookmarksFocusZone.SEARCH ||
            (zone == BookmarksFocusZone.OPTIONS && optionItem == BookmarksOptionItem.URL_INPUT)
}

data class BookmarksKeyContext(
    val visibleRows: List<BookmarkTreeRow>,
    val hasDocument: Boolean,
    val query: String,
    val showSettingsPanel: Boolean
)

sealed class BookmarksKeyCommand {
    data object None : BookmarksKeyCommand()
    data object Consumed : BookmarksKeyCommand()
    data object Back : BookmarksKeyCommand()
    data object ToggleExpandAll : BookmarksKeyCommand()
    data object Refresh : BookmarksKeyCommand()
    data object ToggleSettingsPanel : BookmarksKeyCommand()
    data object SubmitSearch : BookmarksKeyCommand()
    data object ClearSearch : BookmarksKeyCommand()
    data class ToggleFolder(val folderId: String) : BookmarksKeyCommand()
    data class OpenLink(val link: BookmarkNode.Link) : BookmarksKeyCommand()
    data class CopyLink(val link: BookmarkNode.Link) : BookmarksKeyCommand()
    data object ToggleFolderIcons : BookmarksKeyCommand()
    data object ToggleBookmarkIcons : BookmarksKeyCommand()
    data object ImportFile : BookmarksKeyCommand()
}

data class BookmarksKeyResult(
    val state: BookmarksKeyboardState,
    val command: BookmarksKeyCommand,
    val handled: Boolean
)

/**
 * Pure-Kotlin physical keyboard state machine for the Bookmarks screen.
 * Supports Arrow keys, tree expand/collapse/parent jump (←/→), Tab/Shift+Tab zone cycling,
 * PageUp/PageDown/Volume paging, Ctrl+C link copy, and quick shortcuts (/, R, E, O/S, Esc).
 */
object BookmarksKeyboardController {

    const val PAGE_JUMP_ROWS = 8

    fun availableTopBarActions(hasDocument: Boolean): List<BookmarksTopBarAction> = buildList {
        add(BookmarksTopBarAction.BACK)
        if (hasDocument) add(BookmarksTopBarAction.EXPAND_ALL)
        add(BookmarksTopBarAction.REFRESH)
        add(BookmarksTopBarAction.SETTINGS)
    }

    fun availableZones(ctx: BookmarksKeyContext): List<BookmarksFocusZone> = buildList {
        add(BookmarksFocusZone.TOP_BAR)
        add(BookmarksFocusZone.SEARCH)
        if (ctx.showSettingsPanel) add(BookmarksFocusZone.OPTIONS)
        if (ctx.visibleRows.isNotEmpty()) add(BookmarksFocusZone.LIST)
    }

    fun clamp(state: BookmarksKeyboardState, ctx: BookmarksKeyContext): BookmarksKeyboardState {
        val zones = availableZones(ctx)
        val validZone = if (state.zone in zones) state.zone else BookmarksFocusZone.SEARCH
        val actions = availableTopBarActions(ctx.hasDocument)
        val validTopAction = if (state.topBarAction in actions) state.topBarAction else BookmarksTopBarAction.BACK
        val maxRow = (ctx.visibleRows.size - 1).coerceAtLeast(0)
        return state.copy(
            zone = validZone,
            topBarAction = validTopAction,
            focusedRowIndex = state.focusedRowIndex.coerceIn(0, maxRow)
        )
    }

    fun onTouchInteraction(state: BookmarksKeyboardState): BookmarksKeyboardState {
        return if (state.isKeyboardActive) state.copy(isKeyboardActive = false) else state
    }

    fun onSearchFocused(state: BookmarksKeyboardState): BookmarksKeyboardState {
        return state.copy(zone = BookmarksFocusZone.SEARCH)
    }

    fun onUrlFocused(state: BookmarksKeyboardState): BookmarksKeyboardState {
        return state.copy(zone = BookmarksFocusZone.OPTIONS, optionItem = BookmarksOptionItem.URL_INPUT)
    }

    fun reduce(
        current: BookmarksKeyboardState,
        input: KeyboardInput,
        ctx: BookmarksKeyContext
    ): BookmarksKeyResult {
        val state = clamp(current, ctx)
        val editingText = state.isEditingText

        // 1. Escape works uniformly everywhere: close options -> clear query -> exit
        if (input.key == NavKey.ESCAPE) {
            return when {
                ctx.showSettingsPanel -> BookmarksKeyResult(
                    state = state.copy(
                        isKeyboardActive = true,
                        zone = if (ctx.visibleRows.isNotEmpty()) BookmarksFocusZone.LIST else BookmarksFocusZone.SEARCH,
                        clearFocusTick = state.clearFocusTick + 1
                    ),
                    command = BookmarksKeyCommand.ToggleSettingsPanel,
                    handled = true
                )
                ctx.query.isNotEmpty() -> BookmarksKeyResult(
                    state = state.copy(isKeyboardActive = true, zone = BookmarksFocusZone.SEARCH, searchFocusTick = state.searchFocusTick + 1),
                    command = BookmarksKeyCommand.ClearSearch,
                    handled = true
                )
                else -> BookmarksKeyResult(state = state, command = BookmarksKeyCommand.Back, handled = true)
            }
        }

        // 2. Tab / Shift+Tab always cycles zones cleanly
        if (input.key == NavKey.TAB) {
            val zones = availableZones(ctx)
            val idx = zones.indexOf(state.zone).coerceAtLeast(0)
            val nextIdx = if (input.shift) {
                (idx - 1 + zones.size) % zones.size
            } else {
                (idx + 1) % zones.size
            }
            val nextZone = zones[nextIdx]
            return BookmarksKeyResult(
                state = transitionToZone(state, nextZone),
                command = BookmarksKeyCommand.Consumed,
                handled = true
            )
        }

        // 3. Universal modifier/function shortcuts (work even inside text inputs)
        if ((input.ctrl && input.key == NavKey.LETTER_F) || (!editingText && input.key == NavKey.SLASH && !input.ctrl && !input.alt)) {
            return BookmarksKeyResult(
                state = transitionToZone(state, BookmarksFocusZone.SEARCH),
                command = BookmarksKeyCommand.Consumed,
                handled = true
            )
        }
        if (input.key == NavKey.F5 || (input.ctrl && input.key == NavKey.LETTER_R)) {
            return BookmarksKeyResult(
                state = state.copy(isKeyboardActive = true),
                command = BookmarksKeyCommand.Refresh,
                handled = true
            )
        }

        // 4. Non-text-editing single-key shortcuts
        if (!editingText && !input.ctrl && !input.alt) {
            when (input.key) {
                NavKey.LETTER_R -> return BookmarksKeyResult(
                    state = state.copy(isKeyboardActive = true),
                    command = BookmarksKeyCommand.Refresh,
                    handled = true
                )
                NavKey.LETTER_E -> if (ctx.hasDocument) {
                    return BookmarksKeyResult(
                        state = state.copy(isKeyboardActive = true),
                        command = BookmarksKeyCommand.ToggleExpandAll,
                        handled = true
                    )
                }
                NavKey.LETTER_O, NavKey.LETTER_S -> {
                    val nextState = if (ctx.showSettingsPanel) {
                        transitionToZone(state, if (ctx.visibleRows.isNotEmpty()) BookmarksFocusZone.LIST else BookmarksFocusZone.SEARCH)
                    } else {
                        state.copy(
                            isKeyboardActive = true,
                            zone = BookmarksFocusZone.OPTIONS,
                            optionItem = BookmarksOptionItem.FOLDER_ICONS,
                            clearFocusTick = state.clearFocusTick + 1
                        )
                    }
                    return BookmarksKeyResult(
                        state = nextState,
                        command = BookmarksKeyCommand.ToggleSettingsPanel,
                        handled = true
                    )
                }
                else -> Unit
            }
        }

        // 5. Zone-specific dispatch
        return when (state.zone) {
            BookmarksFocusZone.SEARCH -> reduceSearchZone(state, input, ctx)
            BookmarksFocusZone.TOP_BAR -> reduceTopBarZone(state, input, ctx)
            BookmarksFocusZone.OPTIONS -> reduceOptionsZone(state, input, ctx)
            BookmarksFocusZone.LIST -> reduceListZone(state, input, ctx)
        }
    }

    private fun reduceSearchZone(
        state: BookmarksKeyboardState,
        input: KeyboardInput,
        ctx: BookmarksKeyContext
    ): BookmarksKeyResult {
        return when (input.key) {
            NavKey.DOWN, NavKey.PAGE_DOWN, NavKey.VOLUME_DOWN -> {
                val target = when {
                    ctx.showSettingsPanel -> BookmarksFocusZone.OPTIONS
                    ctx.visibleRows.isNotEmpty() -> BookmarksFocusZone.LIST
                    else -> return BookmarksKeyResult(state, BookmarksKeyCommand.None, false)
                }
                BookmarksKeyResult(
                    state = transitionToZone(state.copy(focusedRowIndex = 0), target),
                    command = BookmarksKeyCommand.Consumed,
                    handled = true
                )
            }
            NavKey.UP -> BookmarksKeyResult(
                state = transitionToZone(state, BookmarksFocusZone.TOP_BAR),
                command = BookmarksKeyCommand.Consumed,
                handled = true
            )
            NavKey.ENTER -> BookmarksKeyResult(
                state = state.copy(isKeyboardActive = true),
                command = BookmarksKeyCommand.SubmitSearch,
                handled = true
            )
            else -> BookmarksKeyResult(state, BookmarksKeyCommand.None, false)
        }
    }

    private fun reduceTopBarZone(
        state: BookmarksKeyboardState,
        input: KeyboardInput,
        ctx: BookmarksKeyContext
    ): BookmarksKeyResult {
        val actions = availableTopBarActions(ctx.hasDocument)
        val idx = actions.indexOf(state.topBarAction).coerceAtLeast(0)
        return when (input.key) {
            NavKey.LEFT -> {
                val prev = actions[(idx - 1 + actions.size) % actions.size]
                BookmarksKeyResult(
                    state = state.copy(isKeyboardActive = true, topBarAction = prev),
                    command = BookmarksKeyCommand.Consumed,
                    handled = true
                )
            }
            NavKey.RIGHT -> {
                val next = actions[(idx + 1) % actions.size]
                BookmarksKeyResult(
                    state = state.copy(isKeyboardActive = true, topBarAction = next),
                    command = BookmarksKeyCommand.Consumed,
                    handled = true
                )
            }
            NavKey.DOWN -> BookmarksKeyResult(
                state = transitionToZone(state, BookmarksFocusZone.SEARCH),
                command = BookmarksKeyCommand.Consumed,
                handled = true
            )
            NavKey.ENTER, NavKey.SPACE -> {
                val cmd = when (state.topBarAction) {
                    BookmarksTopBarAction.BACK -> BookmarksKeyCommand.Back
                    BookmarksTopBarAction.EXPAND_ALL -> BookmarksKeyCommand.ToggleExpandAll
                    BookmarksTopBarAction.REFRESH -> BookmarksKeyCommand.Refresh
                    BookmarksTopBarAction.SETTINGS -> BookmarksKeyCommand.ToggleSettingsPanel
                }
                val nextState = if (state.topBarAction == BookmarksTopBarAction.SETTINGS && !ctx.showSettingsPanel) {
                    state.copy(
                        isKeyboardActive = true,
                        zone = BookmarksFocusZone.OPTIONS,
                        optionItem = BookmarksOptionItem.FOLDER_ICONS
                    )
                } else {
                    state.copy(isKeyboardActive = true)
                }
                BookmarksKeyResult(state = nextState, command = cmd, handled = true)
            }
            else -> BookmarksKeyResult(state, BookmarksKeyCommand.None, false)
        }
    }

    private fun reduceOptionsZone(
        state: BookmarksKeyboardState,
        input: KeyboardInput,
        ctx: BookmarksKeyContext
    ): BookmarksKeyResult {
        val items = BookmarksOptionItem.entries
        val idx = items.indexOf(state.optionItem).coerceAtLeast(0)
        val editingUrl = state.optionItem == BookmarksOptionItem.URL_INPUT

        return when (input.key) {
            NavKey.UP -> {
                if (idx == 0) {
                    BookmarksKeyResult(
                        state = transitionToZone(state, BookmarksFocusZone.SEARCH),
                        command = BookmarksKeyCommand.Consumed,
                        handled = true
                    )
                } else {
                    val prev = items[idx - 1]
                    BookmarksKeyResult(
                        state = focusOptionItem(state, prev),
                        command = BookmarksKeyCommand.Consumed,
                        handled = true
                    )
                }
            }
            NavKey.DOWN -> {
                if (idx == items.lastIndex) {
                    if (ctx.visibleRows.isNotEmpty()) {
                        BookmarksKeyResult(
                            state = transitionToZone(state.copy(focusedRowIndex = 0), BookmarksFocusZone.LIST),
                            command = BookmarksKeyCommand.Consumed,
                            handled = true
                        )
                    } else {
                        BookmarksKeyResult(state.copy(isKeyboardActive = true), BookmarksKeyCommand.Consumed, true)
                    }
                } else {
                    val next = items[idx + 1]
                    BookmarksKeyResult(
                        state = focusOptionItem(state, next),
                        command = BookmarksKeyCommand.Consumed,
                        handled = true
                    )
                }
            }
            NavKey.ENTER -> {
                val cmd = when (state.optionItem) {
                    BookmarksOptionItem.FOLDER_ICONS -> BookmarksKeyCommand.ToggleFolderIcons
                    BookmarksOptionItem.BOOKMARK_ICONS -> BookmarksKeyCommand.ToggleBookmarkIcons
                    BookmarksOptionItem.URL_INPUT -> BookmarksKeyCommand.Refresh
                    BookmarksOptionItem.SYNC_NOW -> BookmarksKeyCommand.Refresh
                    BookmarksOptionItem.IMPORT_FILE -> BookmarksKeyCommand.ImportFile
                }
                BookmarksKeyResult(state.copy(isKeyboardActive = true), cmd, true)
            }
            NavKey.SPACE -> {
                if (editingUrl) return BookmarksKeyResult(state, BookmarksKeyCommand.None, false)
                val cmd = when (state.optionItem) {
                    BookmarksOptionItem.FOLDER_ICONS -> BookmarksKeyCommand.ToggleFolderIcons
                    BookmarksOptionItem.BOOKMARK_ICONS -> BookmarksKeyCommand.ToggleBookmarkIcons
                    BookmarksOptionItem.SYNC_NOW -> BookmarksKeyCommand.Refresh
                    BookmarksOptionItem.IMPORT_FILE -> BookmarksKeyCommand.ImportFile
                    BookmarksOptionItem.URL_INPUT -> BookmarksKeyCommand.None
                }
                BookmarksKeyResult(state.copy(isKeyboardActive = true), cmd, cmd != BookmarksKeyCommand.None)
            }
            else -> BookmarksKeyResult(state, BookmarksKeyCommand.None, false)
        }
    }

    private fun reduceListZone(
        state: BookmarksKeyboardState,
        input: KeyboardInput,
        ctx: BookmarksKeyContext
    ): BookmarksKeyResult {
        val rows = ctx.visibleRows
        if (rows.isEmpty()) {
            return BookmarksKeyResult(
                state = transitionToZone(state, BookmarksFocusZone.SEARCH),
                command = BookmarksKeyCommand.Consumed,
                handled = true
            )
        }
        val idx = state.focusedRowIndex.coerceIn(0, rows.lastIndex)
        val row = rows[idx]

        return when (input.key) {
            NavKey.DOWN -> BookmarksKeyResult(
                state = state.copy(isKeyboardActive = true, focusedRowIndex = (idx + 1).coerceAtMost(rows.lastIndex)),
                command = BookmarksKeyCommand.Consumed,
                handled = true
            )
            NavKey.UP -> {
                if (idx == 0) {
                    val upZone = if (ctx.showSettingsPanel) BookmarksFocusZone.OPTIONS else BookmarksFocusZone.SEARCH
                    BookmarksKeyResult(
                        state = transitionToZone(state, upZone),
                        command = BookmarksKeyCommand.Consumed,
                        handled = true
                    )
                } else {
                    BookmarksKeyResult(
                        state = state.copy(isKeyboardActive = true, focusedRowIndex = idx - 1),
                        command = BookmarksKeyCommand.Consumed,
                        handled = true
                    )
                }
            }
            NavKey.PAGE_DOWN, NavKey.VOLUME_DOWN -> BookmarksKeyResult(
                state = state.copy(isKeyboardActive = true, focusedRowIndex = (idx + PAGE_JUMP_ROWS).coerceAtMost(rows.lastIndex)),
                command = BookmarksKeyCommand.Consumed,
                handled = true
            )
            NavKey.PAGE_UP, NavKey.VOLUME_UP -> BookmarksKeyResult(
                state = state.copy(isKeyboardActive = true, focusedRowIndex = (idx - PAGE_JUMP_ROWS).coerceAtLeast(0)),
                command = BookmarksKeyCommand.Consumed,
                handled = true
            )
            NavKey.RIGHT -> {
                val node = row.node
                if (node is BookmarkNode.Folder) {
                    if (!row.isExpanded) {
                        BookmarksKeyResult(
                            state = state.copy(isKeyboardActive = true),
                            command = BookmarksKeyCommand.ToggleFolder(node.id),
                            handled = true
                        )
                    } else if (idx + 1 < rows.size && rows[idx + 1].depth > row.depth) {
                        BookmarksKeyResult(
                            state = state.copy(isKeyboardActive = true, focusedRowIndex = idx + 1),
                            command = BookmarksKeyCommand.Consumed,
                            handled = true
                        )
                    } else {
                        BookmarksKeyResult(state.copy(isKeyboardActive = true), BookmarksKeyCommand.Consumed, true)
                    }
                } else {
                    BookmarksKeyResult(state.copy(isKeyboardActive = true), BookmarksKeyCommand.Consumed, true)
                }
            }
            NavKey.LEFT -> {
                val node = row.node
                if (node is BookmarkNode.Folder && row.isExpanded) {
                    BookmarksKeyResult(
                        state = state.copy(isKeyboardActive = true),
                        command = BookmarksKeyCommand.ToggleFolder(node.id),
                        handled = true
                    )
                } else if (row.depth > 0) {
                    var parentIdx = idx - 1
                    while (parentIdx >= 0 && rows[parentIdx].depth >= row.depth) {
                        parentIdx--
                    }
                    val targetIdx = if (parentIdx >= 0) parentIdx else idx
                    BookmarksKeyResult(
                        state = state.copy(isKeyboardActive = true, focusedRowIndex = targetIdx),
                        command = BookmarksKeyCommand.Consumed,
                        handled = true
                    )
                } else {
                    BookmarksKeyResult(state.copy(isKeyboardActive = true), BookmarksKeyCommand.Consumed, true)
                }
            }
            NavKey.ENTER, NavKey.SPACE -> {
                when (val node = row.node) {
                    is BookmarkNode.Folder -> BookmarksKeyResult(
                        state = state.copy(isKeyboardActive = true),
                        command = BookmarksKeyCommand.ToggleFolder(node.id),
                        handled = true
                    )
                    is BookmarkNode.Link -> BookmarksKeyResult(
                        state = state.copy(isKeyboardActive = true),
                        command = BookmarksKeyCommand.OpenLink(node),
                        handled = true
                    )
                    is BookmarkNode.Separator -> BookmarksKeyResult(state, BookmarksKeyCommand.Consumed, true)
                }
            }
            NavKey.LETTER_C -> {
                if (input.ctrl && row.node is BookmarkNode.Link) {
                    BookmarksKeyResult(
                        state = state.copy(isKeyboardActive = true),
                        command = BookmarksKeyCommand.CopyLink(row.node),
                        handled = true
                    )
                } else {
                    BookmarksKeyResult(state, BookmarksKeyCommand.None, false)
                }
            }
            else -> BookmarksKeyResult(state, BookmarksKeyCommand.None, false)
        }
    }

    private fun focusOptionItem(state: BookmarksKeyboardState, item: BookmarksOptionItem): BookmarksKeyboardState {
        return if (item == BookmarksOptionItem.URL_INPUT) {
            state.copy(
                isKeyboardActive = true,
                zone = BookmarksFocusZone.OPTIONS,
                optionItem = item,
                urlFocusTick = state.urlFocusTick + 1
            )
        } else {
            state.copy(
                isKeyboardActive = true,
                zone = BookmarksFocusZone.OPTIONS,
                optionItem = item,
                clearFocusTick = state.clearFocusTick + 1
            )
        }
    }

    private fun transitionToZone(
        state: BookmarksKeyboardState,
        target: BookmarksFocusZone
    ): BookmarksKeyboardState {
        return when (target) {
            BookmarksFocusZone.SEARCH -> state.copy(
                isKeyboardActive = true,
                zone = target,
                searchFocusTick = state.searchFocusTick + 1
            )
            BookmarksFocusZone.OPTIONS -> state.copy(
                isKeyboardActive = true,
                zone = target,
                optionItem = BookmarksOptionItem.FOLDER_ICONS,
                clearFocusTick = state.clearFocusTick + 1
            )
            BookmarksFocusZone.TOP_BAR,
            BookmarksFocusZone.LIST -> state.copy(
                isKeyboardActive = true,
                zone = target,
                clearFocusTick = state.clearFocusTick + 1
            )
        }
    }
}
