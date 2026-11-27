package com.github.gezimos.inkos.ui.weather

import com.github.gezimos.inkos.data.weather.SavedCity
import com.github.gezimos.inkos.ui.keyboard.KeyboardInput
import com.github.gezimos.inkos.ui.keyboard.NavKey

enum class WeatherFocusZone {
    TOP_BAR,
    HOURLY,
    DAILY,
    DETAILS
}

enum class WeatherTopBarAction {
    BACK,
    CITY_SELECTOR,
    REFRESH,
    SETTINGS
}

enum class WeatherCitySheetZone {
    SEARCH,
    LIST
}

sealed class CitySheetEntry {
    data class SearchResult(val city: SavedCity) : CitySheetEntry()
    data class Saved(val city: SavedCity) : CitySheetEntry()
}

data class WeatherKeyboardState(
    val isKeyboardActive: Boolean = false,
    val zone: WeatherFocusZone = WeatherFocusZone.TOP_BAR,
    val topBarAction: WeatherTopBarAction = WeatherTopBarAction.CITY_SELECTOR,
    val citySheetZone: WeatherCitySheetZone = WeatherCitySheetZone.SEARCH,
    val cityListIndex: Int = 0,
    val citySearchFocusTick: Int = 0,
    val clearFocusTick: Int = 0,
    val scrollToZoneTick: Int = 0,
    val verticalScrollTick: Int = 0,
    val verticalScrollDeltaPx: Float = 0f,
    val horizontalHourlyScrollTick: Int = 0,
    val horizontalHourlyScrollDeltaPx: Float = 0f
)

data class WeatherKeyContext(
    val hasActiveCity: Boolean,
    val hasSnapshot: Boolean,
    val showCitySheet: Boolean,
    val selectedHourlyTab: HourlyTab,
    val selectedDailyTab: DailyTab,
    val citySearchQuery: String,
    val citySearchResults: List<SavedCity>,
    val savedCities: List<SavedCity>
) {
    fun buildCitySheetEntries(): List<CitySheetEntry> = buildList {
        if (citySearchQuery.trim().length >= 2) {
            citySearchResults.forEach { add(CitySheetEntry.SearchResult(it)) }
        }
        savedCities.forEach { add(CitySheetEntry.Saved(it)) }
    }
}

sealed class WeatherKeyCommand {
    data object None : WeatherKeyCommand()
    data object Consumed : WeatherKeyCommand()
    data object Back : WeatherKeyCommand()
    data object Refresh : WeatherKeyCommand()
    data object OpenSettings : WeatherKeyCommand()
    data object OpenCitySheet : WeatherKeyCommand()
    data object CloseCitySheet : WeatherKeyCommand()
    data class SwitchCity(val delta: Int) : WeatherKeyCommand()
    data class SelectHourlyTab(val tab: HourlyTab) : WeatherKeyCommand()
    data class SelectDailyTab(val tab: DailyTab) : WeatherKeyCommand()
    data class SelectSavedCity(val city: SavedCity) : WeatherKeyCommand()
    data class AddCity(val city: SavedCity) : WeatherKeyCommand()
    data class RemoveCity(val cityId: String) : WeatherKeyCommand()
}

data class WeatherKeyResult(
    val state: WeatherKeyboardState,
    val command: WeatherKeyCommand,
    val handled: Boolean
)

/**
 * Pure-Kotlin physical keyboard state machine for the Weather screen and City Manager overlay.
 * Supports Tab/Shift+Tab zone cycling, ←/→ hourly & daily metric tab switching, Shift+←/→ hourly
 * horizontal scroll, [/] or Alt+←/→ city switching, ↑/↓/PageUp/PageDown/Volume scrolling,
 * and quick shortcuts (/, C, R, F5, S, Del, Esc).
 */
object WeatherKeyboardController {

    const val LINE_SCROLL_PX = 220f
    const val PAGE_SCROLL_PX = 620f
    const val HOURLY_SCROLL_PX = 260f

    fun availableTopBarActions(hasActiveCity: Boolean): List<WeatherTopBarAction> = buildList {
        add(WeatherTopBarAction.BACK)
        add(WeatherTopBarAction.CITY_SELECTOR)
        if (hasActiveCity) add(WeatherTopBarAction.REFRESH)
        add(WeatherTopBarAction.SETTINGS)
    }

    fun availableMainZones(hasSnapshot: Boolean): List<WeatherFocusZone> = buildList {
        add(WeatherFocusZone.TOP_BAR)
        if (hasSnapshot) {
            add(WeatherFocusZone.HOURLY)
            add(WeatherFocusZone.DAILY)
            add(WeatherFocusZone.DETAILS)
        }
    }

    fun clamp(state: WeatherKeyboardState, ctx: WeatherKeyContext): WeatherKeyboardState {
        val zones = availableMainZones(ctx.hasSnapshot)
        val validZone = if (state.zone in zones) state.zone else WeatherFocusZone.TOP_BAR
        val actions = availableTopBarActions(ctx.hasActiveCity)
        val validAction = if (state.topBarAction in actions) state.topBarAction else WeatherTopBarAction.CITY_SELECTOR
        val entriesCount = ctx.buildCitySheetEntries().size
        val maxCityIdx = (entriesCount - 1).coerceAtLeast(0)
        return state.copy(
            zone = validZone,
            topBarAction = validAction,
            cityListIndex = state.cityListIndex.coerceIn(0, maxCityIdx)
        )
    }

    fun onTouchInteraction(state: WeatherKeyboardState): WeatherKeyboardState {
        return if (state.isKeyboardActive) state.copy(isKeyboardActive = false) else state
    }

    fun onCitySheetOpened(state: WeatherKeyboardState): WeatherKeyboardState {
        return state.copy(
            citySheetZone = WeatherCitySheetZone.SEARCH,
            cityListIndex = 0,
            citySearchFocusTick = state.citySearchFocusTick + 1
        )
    }

    fun reduce(
        current: WeatherKeyboardState,
        input: KeyboardInput,
        ctx: WeatherKeyContext
    ): WeatherKeyResult {
        val state = clamp(current, ctx)
        return if (ctx.showCitySheet) {
            reduceCitySheet(state, input, ctx)
        } else {
            reduceMainForecast(state, input, ctx)
        }
    }

    private fun reduceCitySheet(
        state: WeatherKeyboardState,
        input: KeyboardInput,
        ctx: WeatherKeyContext
    ): WeatherKeyResult {
        val entries = ctx.buildCitySheetEntries()

        if (input.key == NavKey.ESCAPE) {
            return WeatherKeyResult(
                state = state.copy(
                    isKeyboardActive = true,
                    clearFocusTick = state.clearFocusTick + 1
                ),
                command = WeatherKeyCommand.CloseCitySheet,
                handled = true
            )
        }

        if (input.key == NavKey.TAB) {
            return if (state.citySheetZone == WeatherCitySheetZone.SEARCH && entries.isNotEmpty()) {
                WeatherKeyResult(
                    state = state.copy(
                        isKeyboardActive = true,
                        citySheetZone = WeatherCitySheetZone.LIST,
                        cityListIndex = 0,
                        clearFocusTick = state.clearFocusTick + 1
                    ),
                    command = WeatherKeyCommand.Consumed,
                    handled = true
                )
            } else {
                WeatherKeyResult(
                    state = state.copy(
                        isKeyboardActive = true,
                        citySheetZone = WeatherCitySheetZone.SEARCH,
                        citySearchFocusTick = state.citySearchFocusTick + 1
                    ),
                    command = WeatherKeyCommand.Consumed,
                    handled = true
                )
            }
        }

        if (state.citySheetZone == WeatherCitySheetZone.SEARCH) {
            return when (input.key) {
                NavKey.DOWN, NavKey.PAGE_DOWN, NavKey.VOLUME_DOWN -> {
                    if (entries.isEmpty()) {
                        WeatherKeyResult(state, WeatherKeyCommand.None, false)
                    } else {
                        WeatherKeyResult(
                            state = state.copy(
                                isKeyboardActive = true,
                                citySheetZone = WeatherCitySheetZone.LIST,
                                cityListIndex = 0,
                                clearFocusTick = state.clearFocusTick + 1
                            ),
                            command = WeatherKeyCommand.Consumed,
                            handled = true
                        )
                    }
                }
                NavKey.ENTER -> {
                    val first = entries.firstOrNull()
                    val cmd = when (first) {
                        is CitySheetEntry.SearchResult -> WeatherKeyCommand.AddCity(first.city)
                        is CitySheetEntry.Saved -> WeatherKeyCommand.SelectSavedCity(first.city)
                        null -> WeatherKeyCommand.None
                    }
                    WeatherKeyResult(
                        state = state.copy(isKeyboardActive = true),
                        command = cmd,
                        handled = cmd != WeatherKeyCommand.None
                    )
                }
                else -> WeatherKeyResult(state, WeatherKeyCommand.None, false)
            }
        }

        // CITY_LIST zone
        if (entries.isEmpty()) {
            return WeatherKeyResult(
                state = state.copy(
                    isKeyboardActive = true,
                    citySheetZone = WeatherCitySheetZone.SEARCH,
                    citySearchFocusTick = state.citySearchFocusTick + 1
                ),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
        }

        val idx = state.cityListIndex.coerceIn(0, entries.lastIndex)
        return when (input.key) {
            NavKey.DOWN -> WeatherKeyResult(
                state = state.copy(isKeyboardActive = true, cityListIndex = (idx + 1).coerceAtMost(entries.lastIndex)),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
            NavKey.UP -> {
                if (idx == 0) {
                    WeatherKeyResult(
                        state = state.copy(
                            isKeyboardActive = true,
                            citySheetZone = WeatherCitySheetZone.SEARCH,
                            citySearchFocusTick = state.citySearchFocusTick + 1
                        ),
                        command = WeatherKeyCommand.Consumed,
                        handled = true
                    )
                } else {
                    WeatherKeyResult(
                        state = state.copy(isKeyboardActive = true, cityListIndex = idx - 1),
                        command = WeatherKeyCommand.Consumed,
                        handled = true
                    )
                }
            }
            NavKey.PAGE_DOWN, NavKey.VOLUME_DOWN -> WeatherKeyResult(
                state = state.copy(isKeyboardActive = true, cityListIndex = (idx + 5).coerceAtMost(entries.lastIndex)),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
            NavKey.PAGE_UP, NavKey.VOLUME_UP -> WeatherKeyResult(
                state = state.copy(isKeyboardActive = true, cityListIndex = (idx - 5).coerceAtLeast(0)),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
            NavKey.ENTER, NavKey.SPACE -> {
                val cmd = when (val entry = entries[idx]) {
                    is CitySheetEntry.SearchResult -> WeatherKeyCommand.AddCity(entry.city)
                    is CitySheetEntry.Saved -> WeatherKeyCommand.SelectSavedCity(entry.city)
                }
                WeatherKeyResult(state = state.copy(isKeyboardActive = true), command = cmd, handled = true)
            }
            NavKey.DELETE -> {
                val entry = entries[idx]
                if (entry is CitySheetEntry.Saved) {
                    WeatherKeyResult(
                        state = state.copy(isKeyboardActive = true),
                        command = WeatherKeyCommand.RemoveCity(entry.city.id),
                        handled = true
                    )
                } else {
                    WeatherKeyResult(state, WeatherKeyCommand.Consumed, true)
                }
            }
            NavKey.SLASH -> WeatherKeyResult(
                state = state.copy(
                    isKeyboardActive = true,
                    citySheetZone = WeatherCitySheetZone.SEARCH,
                    citySearchFocusTick = state.citySearchFocusTick + 1
                ),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
            else -> WeatherKeyResult(state, WeatherKeyCommand.None, false)
        }
    }

    private fun reduceMainForecast(
        state: WeatherKeyboardState,
        input: KeyboardInput,
        ctx: WeatherKeyContext
    ): WeatherKeyResult {
        // 1. Escape closes Weather screen
        if (input.key == NavKey.ESCAPE) {
            return WeatherKeyResult(state, WeatherKeyCommand.Back, true)
        }

        // 2. Tab / Shift+Tab switches section zone and scrolls it into view
        if (input.key == NavKey.TAB) {
            val zones = availableMainZones(ctx.hasSnapshot)
            val idx = zones.indexOf(state.zone).coerceAtLeast(0)
            val nextIdx = if (input.shift) (idx - 1 + zones.size) % zones.size else (idx + 1) % zones.size
            val nextZone = zones[nextIdx]
            return WeatherKeyResult(
                state = state.copy(
                    isKeyboardActive = true,
                    zone = nextZone,
                    scrollToZoneTick = state.scrollToZoneTick + 1
                ),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
        }

        // 3. Global Weather shortcuts
        if (input.key == NavKey.LEFT_BRACKET || (input.alt && input.key == NavKey.LEFT)) {
            return WeatherKeyResult(
                state = state.copy(isKeyboardActive = true),
                command = WeatherKeyCommand.SwitchCity(-1),
                handled = true
            )
        }
        if (input.key == NavKey.RIGHT_BRACKET || (input.alt && input.key == NavKey.RIGHT)) {
            return WeatherKeyResult(
                state = state.copy(isKeyboardActive = true),
                command = WeatherKeyCommand.SwitchCity(+1),
                handled = true
            )
        }
        if (input.key == NavKey.F5 ||
            (input.ctrl && input.key == NavKey.LETTER_R) ||
            (!input.ctrl && !input.alt && input.key == NavKey.LETTER_R)
        ) {
            return WeatherKeyResult(
                state = state.copy(isKeyboardActive = true),
                command = WeatherKeyCommand.Refresh,
                handled = true
            )
        }
        if ((input.ctrl && input.key == NavKey.LETTER_F) ||
            (!input.ctrl && !input.alt && (input.key == NavKey.SLASH || input.key == NavKey.LETTER_C))
        ) {
            return WeatherKeyResult(
                state = onCitySheetOpened(state.copy(isKeyboardActive = true)),
                command = WeatherKeyCommand.OpenCitySheet,
                handled = true
            )
        }
        if (!input.ctrl && !input.alt && input.key == NavKey.LETTER_S) {
            return WeatherKeyResult(
                state = state.copy(isKeyboardActive = true),
                command = WeatherKeyCommand.OpenSettings,
                handled = true
            )
        }

        // 4. PageUp / PageDown / Volume keys scroll forecast smoothly
        if (input.key == NavKey.PAGE_DOWN || input.key == NavKey.VOLUME_DOWN) {
            return WeatherKeyResult(
                state = state.copy(
                    isKeyboardActive = true,
                    verticalScrollTick = state.verticalScrollTick + 1,
                    verticalScrollDeltaPx = PAGE_SCROLL_PX
                ),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
        }
        if (input.key == NavKey.PAGE_UP || input.key == NavKey.VOLUME_UP) {
            return WeatherKeyResult(
                state = state.copy(
                    isKeyboardActive = true,
                    verticalScrollTick = state.verticalScrollTick + 1,
                    verticalScrollDeltaPx = -PAGE_SCROLL_PX
                ),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
        }

        // 5. Zone-specific navigation
        return when (state.zone) {
            WeatherFocusZone.TOP_BAR -> reduceTopBar(state, input, ctx)
            WeatherFocusZone.HOURLY -> reduceHourly(state, input, ctx)
            WeatherFocusZone.DAILY -> reduceDaily(state, input, ctx)
            WeatherFocusZone.DETAILS -> reduceDetails(state, input)
        }
    }

    private fun reduceTopBar(
        state: WeatherKeyboardState,
        input: KeyboardInput,
        ctx: WeatherKeyContext
    ): WeatherKeyResult {
        val actions = availableTopBarActions(ctx.hasActiveCity)
        val idx = actions.indexOf(state.topBarAction).coerceAtLeast(0)
        return when (input.key) {
            NavKey.LEFT -> WeatherKeyResult(
                state = state.copy(
                    isKeyboardActive = true,
                    topBarAction = actions[(idx - 1 + actions.size) % actions.size]
                ),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
            NavKey.RIGHT -> WeatherKeyResult(
                state = state.copy(
                    isKeyboardActive = true,
                    topBarAction = actions[(idx + 1) % actions.size]
                ),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
            NavKey.DOWN -> {
                if (ctx.hasSnapshot) {
                    WeatherKeyResult(
                        state = state.copy(
                            isKeyboardActive = true,
                            zone = WeatherFocusZone.HOURLY,
                            scrollToZoneTick = state.scrollToZoneTick + 1
                        ),
                        command = WeatherKeyCommand.Consumed,
                        handled = true
                    )
                } else {
                    WeatherKeyResult(state.copy(isKeyboardActive = true), WeatherKeyCommand.Consumed, true)
                }
            }
            NavKey.ENTER, NavKey.SPACE -> {
                val cmd = when (state.topBarAction) {
                    WeatherTopBarAction.BACK -> WeatherKeyCommand.Back
                    WeatherTopBarAction.CITY_SELECTOR -> WeatherKeyCommand.OpenCitySheet
                    WeatherTopBarAction.REFRESH -> WeatherKeyCommand.Refresh
                    WeatherTopBarAction.SETTINGS -> WeatherKeyCommand.OpenSettings
                }
                val nextState = if (state.topBarAction == WeatherTopBarAction.CITY_SELECTOR) {
                    onCitySheetOpened(state.copy(isKeyboardActive = true))
                } else {
                    state.copy(isKeyboardActive = true)
                }
                WeatherKeyResult(state = nextState, command = cmd, handled = true)
            }
            else -> WeatherKeyResult(state, WeatherKeyCommand.None, false)
        }
    }

    private fun reduceHourly(
        state: WeatherKeyboardState,
        input: KeyboardInput,
        ctx: WeatherKeyContext
    ): WeatherKeyResult {
        val tabs = HourlyTab.entries
        val idx = tabs.indexOf(ctx.selectedHourlyTab).coerceAtLeast(0)
        return when (input.key) {
            NavKey.LEFT -> {
                if (input.shift) {
                    WeatherKeyResult(
                        state = state.copy(
                            isKeyboardActive = true,
                            horizontalHourlyScrollTick = state.horizontalHourlyScrollTick + 1,
                            horizontalHourlyScrollDeltaPx = -HOURLY_SCROLL_PX
                        ),
                        command = WeatherKeyCommand.Consumed,
                        handled = true
                    )
                } else {
                    val prev = tabs[(idx - 1 + tabs.size) % tabs.size]
                    WeatherKeyResult(
                        state = state.copy(isKeyboardActive = true),
                        command = WeatherKeyCommand.SelectHourlyTab(prev),
                        handled = true
                    )
                }
            }
            NavKey.RIGHT -> {
                if (input.shift) {
                    WeatherKeyResult(
                        state = state.copy(
                            isKeyboardActive = true,
                            horizontalHourlyScrollTick = state.horizontalHourlyScrollTick + 1,
                            horizontalHourlyScrollDeltaPx = HOURLY_SCROLL_PX
                        ),
                        command = WeatherKeyCommand.Consumed,
                        handled = true
                    )
                } else {
                    val next = tabs[(idx + 1) % tabs.size]
                    WeatherKeyResult(
                        state = state.copy(isKeyboardActive = true),
                        command = WeatherKeyCommand.SelectHourlyTab(next),
                        handled = true
                    )
                }
            }
            NavKey.DOWN -> WeatherKeyResult(
                state = state.copy(
                    isKeyboardActive = true,
                    verticalScrollTick = state.verticalScrollTick + 1,
                    verticalScrollDeltaPx = LINE_SCROLL_PX
                ),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
            NavKey.UP -> WeatherKeyResult(
                state = state.copy(
                    isKeyboardActive = true,
                    verticalScrollTick = state.verticalScrollTick + 1,
                    verticalScrollDeltaPx = -LINE_SCROLL_PX
                ),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
            else -> WeatherKeyResult(state, WeatherKeyCommand.None, false)
        }
    }

    private fun reduceDaily(
        state: WeatherKeyboardState,
        input: KeyboardInput,
        ctx: WeatherKeyContext
    ): WeatherKeyResult {
        val tabs = DailyTab.entries
        val idx = tabs.indexOf(ctx.selectedDailyTab).coerceAtLeast(0)
        return when (input.key) {
            NavKey.LEFT -> {
                val prev = tabs[(idx - 1 + tabs.size) % tabs.size]
                WeatherKeyResult(
                    state = state.copy(isKeyboardActive = true),
                    command = WeatherKeyCommand.SelectDailyTab(prev),
                    handled = true
                )
            }
            NavKey.RIGHT -> {
                val next = tabs[(idx + 1) % tabs.size]
                WeatherKeyResult(
                    state = state.copy(isKeyboardActive = true),
                    command = WeatherKeyCommand.SelectDailyTab(next),
                    handled = true
                )
            }
            NavKey.DOWN -> WeatherKeyResult(
                state = state.copy(
                    isKeyboardActive = true,
                    verticalScrollTick = state.verticalScrollTick + 1,
                    verticalScrollDeltaPx = LINE_SCROLL_PX
                ),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
            NavKey.UP -> WeatherKeyResult(
                state = state.copy(
                    isKeyboardActive = true,
                    verticalScrollTick = state.verticalScrollTick + 1,
                    verticalScrollDeltaPx = -LINE_SCROLL_PX
                ),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
            else -> WeatherKeyResult(state, WeatherKeyCommand.None, false)
        }
    }

    private fun reduceDetails(
        state: WeatherKeyboardState,
        input: KeyboardInput
    ): WeatherKeyResult {
        return when (input.key) {
            NavKey.DOWN -> WeatherKeyResult(
                state = state.copy(
                    isKeyboardActive = true,
                    verticalScrollTick = state.verticalScrollTick + 1,
                    verticalScrollDeltaPx = LINE_SCROLL_PX
                ),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
            NavKey.UP -> WeatherKeyResult(
                state = state.copy(
                    isKeyboardActive = true,
                    verticalScrollTick = state.verticalScrollTick + 1,
                    verticalScrollDeltaPx = -LINE_SCROLL_PX
                ),
                command = WeatherKeyCommand.Consumed,
                handled = true
            )
            else -> WeatherKeyResult(state, WeatherKeyCommand.None, false)
        }
    }
}
