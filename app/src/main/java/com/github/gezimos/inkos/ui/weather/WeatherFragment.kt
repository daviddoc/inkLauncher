package com.github.gezimos.inkos.ui.weather

import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.fragment.findNavController
import com.github.gezimos.inkos.MainActivity
import com.github.gezimos.inkos.MainViewModel
import com.github.gezimos.inkos.R
import com.github.gezimos.inkos.data.Constants
import com.github.gezimos.inkos.helper.utils.VibrationHelper
import com.github.gezimos.inkos.style.SettingsTheme
import com.github.gezimos.inkos.ui.keyboard.AndroidNavKeyMapper
import com.github.gezimos.inkos.ui.keyboard.KeyboardInput
import com.github.gezimos.inkos.ui.keyboard.NavKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class WeatherFragment : Fragment() {

    private lateinit var mainViewModel: MainViewModel
    private lateinit var weatherViewModel: WeatherViewModel

    private val keyboardState = MutableStateFlow(WeatherKeyboardState())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mainViewModel = ViewModelProvider(requireActivity())[MainViewModel::class.java]
        weatherViewModel = ViewModelProvider(this)[WeatherViewModel::class.java]
    }

    override fun onResume() {
        super.onResume()
        weatherViewModel.reloadFromPrefs(autoRefreshIfStale = true)

        val act = activity as? MainActivity ?: return
        act.suppressKeyForwarding = true
        act.fragmentKeyHandler = object : MainActivity.FragmentKeyHandler {
            override fun handleKeyEvent(keyCode: Int, event: KeyEvent): Boolean {
                // Delegate volume keys to pageNavigationHandler so useVolumeKeysForPages
                // and active media playback checks are respected automatically.
                if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                    return false
                }
                val input = AndroidNavKeyMapper.fromKeyEvent(keyCode, event)
                return dispatchKeyboardInput(input)
            }
        }
        act.pageNavigationHandler = object : MainActivity.PageNavigationHandler {
            override val handleDpadAsPage: Boolean = false
            override fun pageUp() {
                dispatchKeyboardInput(KeyboardInput(NavKey.VOLUME_UP))
            }

            override fun pageDown() {
                dispatchKeyboardInput(KeyboardInput(NavKey.VOLUME_DOWN))
            }
        }
    }

    override fun onPause() {
        super.onPause()
        val act = activity as? MainActivity ?: return
        act.fragmentKeyHandler = null
        act.pageNavigationHandler = null
        act.suppressKeyForwarding = false
    }

    private fun dispatchKeyboardInput(input: KeyboardInput): Boolean {
        val ui = weatherViewModel.uiState.value
        val ctx = WeatherKeyContext(
            hasActiveCity = ui.activeCity != null,
            hasSnapshot = ui.snapshot != null,
            showCitySheet = ui.showCitySheet,
            selectedHourlyTab = ui.selectedHourlyTab,
            selectedDailyTab = ui.selectedDailyTab,
            citySearchQuery = ui.citySearchQuery,
            citySearchResults = ui.citySearchResults,
            savedCities = ui.cities
        )
        val result = WeatherKeyboardController.reduce(keyboardState.value, input, ctx)
        if (!result.handled) return false
        keyboardState.value = result.state
        executeKeyCommand(result.command)
        return true
    }

    private fun executeKeyCommand(cmd: WeatherKeyCommand) {
        when (cmd) {
            WeatherKeyCommand.None,
            WeatherKeyCommand.Consumed -> Unit
            WeatherKeyCommand.Back -> {
                triggerClickHaptic()
                try {
                    findNavController().popBackStack()
                } catch (_: Exception) {
                }
            }
            WeatherKeyCommand.Refresh -> {
                triggerClickHaptic()
                weatherViewModel.refreshNow()
            }
            WeatherKeyCommand.OpenSettings -> {
                triggerClickHaptic()
                try {
                    findNavController().navigate(
                        R.id.settingsFragment,
                        bundleOf("initialRoute" to "Weather")
                    )
                } catch (_: Exception) {
                }
            }
            WeatherKeyCommand.OpenCitySheet -> {
                triggerClickHaptic()
                weatherViewModel.openCitySheet()
            }
            WeatherKeyCommand.CloseCitySheet -> {
                triggerClickHaptic()
                weatherViewModel.closeCitySheet()
            }
            is WeatherKeyCommand.SwitchCity -> {
                triggerClickHaptic()
                weatherViewModel.selectAdjacentCity(cmd.delta)
            }
            is WeatherKeyCommand.SelectHourlyTab -> {
                triggerClickHaptic()
                weatherViewModel.selectHourlyTab(cmd.tab)
            }
            is WeatherKeyCommand.SelectDailyTab -> {
                triggerClickHaptic()
                weatherViewModel.selectDailyTab(cmd.tab)
            }
            is WeatherKeyCommand.SelectSavedCity -> {
                triggerClickHaptic()
                weatherViewModel.selectCity(cmd.city)
            }
            is WeatherKeyCommand.AddCity -> {
                triggerClickHaptic()
                weatherViewModel.addAndSelectCity(cmd.city)
            }
            is WeatherKeyCommand.RemoveCity -> {
                triggerClickHaptic()
                weatherViewModel.removeCity(cmd.cityId)
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                val homeState by mainViewModel.homeUiState.collectAsStateWithLifecycle()
                val weatherState by weatherViewModel.uiState.collectAsStateWithLifecycle()
                val kbdState by keyboardState.collectAsStateWithLifecycle()
                val isDark = homeState.appTheme == Constants.Theme.Dark

                SettingsTheme(isDark = isDark) {
                    WeatherScreen(
                        state = weatherState,
                        keyboardState = kbdState,
                        onTouchInteraction = {
                            keyboardState.update { WeatherKeyboardController.onTouchInteraction(it) }
                        },
                        onBack = {
                            triggerClickHaptic()
                            try {
                                findNavController().popBackStack()
                            } catch (_: Exception) {
                            }
                        },
                        onRefresh = {
                            triggerClickHaptic()
                            weatherViewModel.refreshNow()
                        },
                        onOpenSettings = {
                            triggerClickHaptic()
                            try {
                                findNavController().navigate(
                                    R.id.settingsFragment,
                                    bundleOf("initialRoute" to "Weather")
                                )
                            } catch (_: Exception) {
                            }
                        },
                        onOpenCitySheet = {
                            triggerClickHaptic()
                            weatherViewModel.openCitySheet()
                        },
                        onCloseCitySheet = {
                            triggerClickHaptic()
                            weatherViewModel.closeCitySheet()
                        },
                        onCitySearchQueryChange = { weatherViewModel.onCitySearchQueryChange(it) },
                        onSelectSavedCity = { city ->
                            triggerClickHaptic()
                            weatherViewModel.selectCity(city)
                        },
                        onAddCity = { city ->
                            triggerClickHaptic()
                            weatherViewModel.addAndSelectCity(city)
                        },
                        onRemoveCity = { cityId ->
                            triggerClickHaptic()
                            weatherViewModel.removeCity(cityId)
                        },
                        onSelectHourlyTab = { tab ->
                            triggerClickHaptic()
                            weatherViewModel.selectHourlyTab(tab)
                        },
                        onSelectDailyTab = { tab ->
                            triggerClickHaptic()
                            weatherViewModel.selectDailyTab(tab)
                        },
                        onDismissError = { weatherViewModel.clearError() }
                    )
                }
            }
        }
    }

    private fun triggerClickHaptic() {
        try {
            VibrationHelper.trigger(VibrationHelper.Effect.CLICK)
        } catch (_: Exception) {
        }
    }
}
