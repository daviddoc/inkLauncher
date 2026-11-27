package com.github.gezimos.inkos.ui

import com.github.gezimos.inkos.data.bookmarks.BookmarkNode
import com.github.gezimos.inkos.data.bookmarks.BookmarkTreeRow
import com.github.gezimos.inkos.data.weather.SavedCity
import com.github.gezimos.inkos.ui.bookmarks.BookmarksFocusZone
import com.github.gezimos.inkos.ui.bookmarks.BookmarksKeyCommand
import com.github.gezimos.inkos.ui.bookmarks.BookmarksKeyContext
import com.github.gezimos.inkos.ui.bookmarks.BookmarksKeyboardController
import com.github.gezimos.inkos.ui.bookmarks.BookmarksKeyboardState
import com.github.gezimos.inkos.ui.keyboard.KeyboardInput
import com.github.gezimos.inkos.ui.keyboard.NavKey
import com.github.gezimos.inkos.ui.weather.DailyTab
import com.github.gezimos.inkos.ui.weather.HourlyTab
import com.github.gezimos.inkos.ui.weather.WeatherCitySheetZone
import com.github.gezimos.inkos.ui.weather.WeatherFocusZone
import com.github.gezimos.inkos.ui.weather.WeatherKeyCommand
import com.github.gezimos.inkos.ui.weather.WeatherKeyContext
import com.github.gezimos.inkos.ui.weather.WeatherKeyboardController
import com.github.gezimos.inkos.ui.weather.WeatherKeyboardState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardControllersTest {

    // -------------------------------------------------------------------------
    // BookmarksKeyboardController tests
    // -------------------------------------------------------------------------

    private fun sampleBookmarkRows(folderExpanded: Boolean): List<BookmarkTreeRow> {
        val link1 = BookmarkNode.Link(id = "l1", title = "Link 1", url = "https://example.com/1")
        val link2 = BookmarkNode.Link(id = "l2", title = "Link 2", url = "https://example.com/2")
        val folder = BookmarkNode.Folder(id = "f1", title = "Work", children = listOf(link1, link2))
        val extraLinks = (3..15).map { idx ->
            BookmarkTreeRow(
                node = BookmarkNode.Link(id = "l$idx", title = "Link $idx", url = "https://example.com/$idx"),
                depth = 0,
                isExpanded = false,
                isContextAncestor = false
            )
        }
        return buildList {
            add(BookmarkTreeRow(node = folder, depth = 0, isExpanded = folderExpanded, isContextAncestor = false))
            if (folderExpanded) {
                add(BookmarkTreeRow(node = link1, depth = 1, isExpanded = false, isContextAncestor = false))
                add(BookmarkTreeRow(node = link2, depth = 1, isExpanded = false, isContextAncestor = false))
            }
            addAll(extraLinks)
        }
    }

    @Test
    fun `bookmarks controller cycles zones with Tab and Shift+Tab and leaves letters unhandled in search`() {
        val ctx = BookmarksKeyContext(
            visibleRows = sampleBookmarkRows(folderExpanded = false),
            hasDocument = true,
            query = "",
            showSettingsPanel = false
        )
        var state = BookmarksKeyboardState(zone = BookmarksFocusZone.SEARCH)

        // Plain letters while typing in search must NOT be consumed as shortcuts
        val letterRes = BookmarksKeyboardController.reduce(state, KeyboardInput(NavKey.LETTER_R), ctx)
        assertFalse(letterRes.handled)
        assertEquals(BookmarksKeyCommand.None, letterRes.command)

        // Tab: SEARCH -> LIST -> TOP_BAR -> SEARCH
        val tab1 = BookmarksKeyboardController.reduce(state, KeyboardInput(NavKey.TAB), ctx)
        assertTrue(tab1.handled)
        assertEquals(BookmarksFocusZone.LIST, tab1.state.zone)

        val tab2 = BookmarksKeyboardController.reduce(tab1.state, KeyboardInput(NavKey.TAB), ctx)
        assertEquals(BookmarksFocusZone.TOP_BAR, tab2.state.zone)

        val shiftTab = BookmarksKeyboardController.reduce(tab2.state, KeyboardInput(NavKey.TAB, shift = true), ctx)
        assertEquals(BookmarksFocusZone.LIST, shiftTab.state.zone)
    }

    @Test
    fun `bookmarks controller navigates tree with arrows, page jump, Ctrl+C, shortcuts, and Escape cascade`() {
        val collapsedCtx = BookmarksKeyContext(
            visibleRows = sampleBookmarkRows(folderExpanded = false),
            hasDocument = true,
            query = "",
            showSettingsPanel = false
        )
        // Down from SEARCH enters LIST at row 0
        val enterList = BookmarksKeyboardController.reduce(
            BookmarksKeyboardState(zone = BookmarksFocusZone.SEARCH),
            KeyboardInput(NavKey.DOWN),
            collapsedCtx
        )
        assertEquals(BookmarksFocusZone.LIST, enterList.state.zone)
        assertEquals(0, enterList.state.focusedRowIndex)

        // Right on collapsed folder emits ToggleFolder
        val expand = BookmarksKeyboardController.reduce(enterList.state, KeyboardInput(NavKey.RIGHT), collapsedCtx)
        assertEquals(BookmarksKeyCommand.ToggleFolder("f1"), expand.command)

        // Right on expanded folder descends to first child (row 1)
        val expandedCtx = collapsedCtx.copy(visibleRows = sampleBookmarkRows(folderExpanded = true))
        val descend = BookmarksKeyboardController.reduce(enterList.state, KeyboardInput(NavKey.RIGHT), expandedCtx)
        assertEquals(1, descend.state.focusedRowIndex)

        // Ctrl+C on link emits CopyLink
        val copy = BookmarksKeyboardController.reduce(descend.state, KeyboardInput(NavKey.LETTER_C, ctrl = true), expandedCtx)
        assertTrue(copy.command is BookmarksKeyCommand.CopyLink)
        assertEquals("l1", (copy.command as BookmarksKeyCommand.CopyLink).link.id)

        // Left on child jumps back to parent folder (row 0)
        val toParent = BookmarksKeyboardController.reduce(descend.state, KeyboardInput(NavKey.LEFT), expandedCtx)
        assertEquals(0, toParent.state.focusedRowIndex)

        // Left on expanded folder collapses it
        val collapse = BookmarksKeyboardController.reduce(toParent.state, KeyboardInput(NavKey.LEFT), expandedCtx)
        assertEquals(BookmarksKeyCommand.ToggleFolder("f1"), collapse.command)

        // VolumeDown / PageDown jumps by PAGE_JUMP_ROWS
        val paged = BookmarksKeyboardController.reduce(toParent.state, KeyboardInput(NavKey.VOLUME_DOWN), expandedCtx)
        assertEquals(BookmarksKeyboardController.PAGE_JUMP_ROWS, paged.state.focusedRowIndex)

        // Up from row 0 returns to SEARCH
        val backToSearch = BookmarksKeyboardController.reduce(toParent.state, KeyboardInput(NavKey.UP), expandedCtx)
        assertEquals(BookmarksFocusZone.SEARCH, backToSearch.state.zone)

        // Quick shortcuts outside text editing: /, R, E
        val slash = BookmarksKeyboardController.reduce(toParent.state, KeyboardInput(NavKey.SLASH), expandedCtx)
        assertEquals(BookmarksFocusZone.SEARCH, slash.state.zone)
        val refresh = BookmarksKeyboardController.reduce(toParent.state, KeyboardInput(NavKey.LETTER_R), expandedCtx)
        assertEquals(BookmarksKeyCommand.Refresh, refresh.command)
        val expandAll = BookmarksKeyboardController.reduce(toParent.state, KeyboardInput(NavKey.LETTER_E), expandedCtx)
        assertEquals(BookmarksKeyCommand.ToggleExpandAll, expandAll.command)

        // Escape cascade: closes options -> clears query -> exits screen
        val escOptions = BookmarksKeyboardController.reduce(
            toParent.state,
            KeyboardInput(NavKey.ESCAPE),
            expandedCtx.copy(showSettingsPanel = true, query = "abc")
        )
        assertEquals(BookmarksKeyCommand.ToggleSettingsPanel, escOptions.command)

        val escQuery = BookmarksKeyboardController.reduce(
            toParent.state,
            KeyboardInput(NavKey.ESCAPE),
            expandedCtx.copy(showSettingsPanel = false, query = "abc")
        )
        assertEquals(BookmarksKeyCommand.ClearSearch, escQuery.command)

        val escBack = BookmarksKeyboardController.reduce(
            toParent.state,
            KeyboardInput(NavKey.ESCAPE),
            expandedCtx.copy(showSettingsPanel = false, query = "")
        )
        assertEquals(BookmarksKeyCommand.Back, escBack.command)
    }

    // -------------------------------------------------------------------------
    // WeatherKeyboardController tests
    // -------------------------------------------------------------------------

    private val madrid = SavedCity(id = "mad", name = "Madrid", latitude = 40.4168, longitude = -3.7038)
    private val tokyo = SavedCity(id = "tyo", name = "Tokyo", latitude = 35.6762, longitude = 139.6503)

    private fun weatherCtx(showSheet: Boolean = false): WeatherKeyContext = WeatherKeyContext(
        hasActiveCity = true,
        hasSnapshot = true,
        showCitySheet = showSheet,
        selectedHourlyTab = HourlyTab.TEMPERATURE,
        selectedDailyTab = DailyTab.TEMPERATURE,
        citySearchQuery = if (showSheet) "to" else "",
        citySearchResults = if (showSheet) listOf(tokyo) else emptyList(),
        savedCities = listOf(madrid)
    )

    @Test
    fun `weather controller cycles zones, switches hourly and daily tabs, scrolls hourly strip, and switches cities`() {
        val ctx = weatherCtx(showSheet = false)
        val start = WeatherKeyboardState(zone = WeatherFocusZone.TOP_BAR)

        // Tab cycles TOP_BAR -> HOURLY -> DAILY -> DETAILS -> TOP_BAR
        val z1 = WeatherKeyboardController.reduce(start, KeyboardInput(NavKey.TAB), ctx)
        assertEquals(WeatherFocusZone.HOURLY, z1.state.zone)
        val z2 = WeatherKeyboardController.reduce(z1.state, KeyboardInput(NavKey.TAB), ctx)
        assertEquals(WeatherFocusZone.DAILY, z2.state.zone)
        val z3 = WeatherKeyboardController.reduce(z2.state, KeyboardInput(NavKey.TAB), ctx)
        assertEquals(WeatherFocusZone.DETAILS, z3.state.zone)
        val zBack = WeatherKeyboardController.reduce(z3.state, KeyboardInput(NavKey.TAB, shift = true), ctx)
        assertEquals(WeatherFocusZone.DAILY, zBack.state.zone)

        // Left/Right in HOURLY switches metric tab
        val nextHourlyTab = WeatherKeyboardController.reduce(z1.state, KeyboardInput(NavKey.RIGHT), ctx)
        assertEquals(WeatherKeyCommand.SelectHourlyTab(HourlyTab.PRECIPITATION), nextHourlyTab.command)

        // Shift+Right in HOURLY scrolls hourly LazyRow horizontally
        val scrollHourly = WeatherKeyboardController.reduce(z1.state, KeyboardInput(NavKey.RIGHT, shift = true), ctx)
        assertEquals(1, scrollHourly.state.horizontalHourlyScrollTick)
        assertEquals(WeatherKeyboardController.HOURLY_SCROLL_PX, scrollHourly.state.horizontalHourlyScrollDeltaPx, 0.01f)

        // Left/Right in DAILY switches daily metric tab
        val prevDailyTab = WeatherKeyboardController.reduce(z2.state, KeyboardInput(NavKey.LEFT), ctx)
        assertEquals(WeatherKeyCommand.SelectDailyTab(DailyTab.WIND), prevDailyTab.command)

        // [ / ] and Alt+Left / Alt+Right switch active city
        assertEquals(
            WeatherKeyCommand.SwitchCity(-1),
            WeatherKeyboardController.reduce(z1.state, KeyboardInput(NavKey.LEFT_BRACKET), ctx).command
        )
        assertEquals(
            WeatherKeyCommand.SwitchCity(+1),
            WeatherKeyboardController.reduce(z1.state, KeyboardInput(NavKey.RIGHT, alt = true), ctx).command
        )

        // Quick shortcuts: R refresh, S settings, / or C opens city sheet, Esc exits
        assertEquals(WeatherKeyCommand.Refresh, WeatherKeyboardController.reduce(z1.state, KeyboardInput(NavKey.LETTER_R), ctx).command)
        assertEquals(WeatherKeyCommand.OpenSettings, WeatherKeyboardController.reduce(z1.state, KeyboardInput(NavKey.LETTER_S), ctx).command)
        assertEquals(WeatherKeyCommand.OpenCitySheet, WeatherKeyboardController.reduce(z1.state, KeyboardInput(NavKey.SLASH), ctx).command)
        assertEquals(WeatherKeyCommand.OpenCitySheet, WeatherKeyboardController.reduce(z1.state, KeyboardInput(NavKey.LETTER_C), ctx).command)
        assertEquals(WeatherKeyCommand.Back, WeatherKeyboardController.reduce(z1.state, KeyboardInput(NavKey.ESCAPE), ctx).command)
    }

    @Test
    fun `weather city sheet navigates search results and saved cities with arrows, Enter, Del, and Esc`() {
        val ctx = weatherCtx(showSheet = true)
        val opened = WeatherKeyboardController.onCitySheetOpened(WeatherKeyboardState(isKeyboardActive = true))
        assertEquals(WeatherCitySheetZone.SEARCH, opened.citySheetZone)

        // Down moves from SEARCH into LIST at index 0 (SearchResult: Tokyo)
        val inList = WeatherKeyboardController.reduce(opened, KeyboardInput(NavKey.DOWN), ctx)
        assertEquals(WeatherCitySheetZone.LIST, inList.state.citySheetZone)
        assertEquals(0, inList.state.cityListIndex)

        // Enter on SearchResult emits AddCity
        val addCmd = WeatherKeyboardController.reduce(inList.state, KeyboardInput(NavKey.ENTER), ctx)
        assertEquals(WeatherKeyCommand.AddCity(tokyo), addCmd.command)

        // Down moves to index 1 (Saved: Madrid)
        val onSaved = WeatherKeyboardController.reduce(inList.state, KeyboardInput(NavKey.DOWN), ctx)
        assertEquals(1, onSaved.state.cityListIndex)

        // Enter on Saved emits SelectSavedCity; Del emits RemoveCity
        val selectCmd = WeatherKeyboardController.reduce(onSaved.state, KeyboardInput(NavKey.ENTER), ctx)
        assertEquals(WeatherKeyCommand.SelectSavedCity(madrid), selectCmd.command)

        val removeCmd = WeatherKeyboardController.reduce(onSaved.state, KeyboardInput(NavKey.DELETE), ctx)
        assertEquals(WeatherKeyCommand.RemoveCity("mad"), removeCmd.command)

        // Esc closes city sheet
        val closeCmd = WeatherKeyboardController.reduce(onSaved.state, KeyboardInput(NavKey.ESCAPE), ctx)
        assertEquals(WeatherKeyCommand.CloseCitySheet, closeCmd.command)
    }
}
