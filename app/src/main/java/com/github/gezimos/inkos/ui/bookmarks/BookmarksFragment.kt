package com.github.gezimos.inkos.ui.bookmarks

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.fragment.findNavController
import com.github.gezimos.common.showShortToast
import com.github.gezimos.inkos.MainActivity
import com.github.gezimos.inkos.MainViewModel
import com.github.gezimos.inkos.R
import com.github.gezimos.inkos.data.Constants
import com.github.gezimos.inkos.data.bookmarks.BookmarkNode
import com.github.gezimos.inkos.data.bookmarks.DashboardBookmarksParser
import com.github.gezimos.inkos.helper.utils.VibrationHelper
import com.github.gezimos.inkos.style.SettingsTheme
import com.github.gezimos.inkos.ui.keyboard.AndroidNavKeyMapper
import com.github.gezimos.inkos.ui.keyboard.KeyboardInput
import com.github.gezimos.inkos.ui.keyboard.NavKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class BookmarksFragment : Fragment() {

    private lateinit var mainViewModel: MainViewModel
    private lateinit var bookmarksViewModel: BookmarksViewModel

    private val keyboardState = MutableStateFlow(BookmarksKeyboardState())

    private val importDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            bookmarksViewModel.importFromUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mainViewModel = ViewModelProvider(requireActivity())[MainViewModel::class.java]
        bookmarksViewModel = ViewModelProvider(this)[BookmarksViewModel::class.java]
    }

    override fun onResume() {
        super.onResume()
        bookmarksViewModel.refreshPrefs()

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
        val ui = bookmarksViewModel.uiState.value
        val ctx = BookmarksKeyContext(
            visibleRows = ui.visibleRows,
            hasDocument = ui.document != null,
            query = ui.query,
            showSettingsPanel = ui.showSettingsPanel
        )
        val result = BookmarksKeyboardController.reduce(keyboardState.value, input, ctx)
        if (!result.handled) return false
        keyboardState.value = result.state
        executeKeyCommand(result.command, ui)
        return true
    }

    private fun executeKeyCommand(cmd: BookmarksKeyCommand, ui: BookmarksUiState) {
        when (cmd) {
            BookmarksKeyCommand.None,
            BookmarksKeyCommand.Consumed -> Unit
            BookmarksKeyCommand.Back -> {
                triggerClickHaptic()
                try {
                    findNavController().popBackStack()
                } catch (_: Exception) {
                }
            }
            BookmarksKeyCommand.ToggleExpandAll -> {
                triggerClickHaptic()
                bookmarksViewModel.toggleExpandAll()
            }
            BookmarksKeyCommand.Refresh -> {
                triggerClickHaptic()
                bookmarksViewModel.syncNow(ui.url)
            }
            BookmarksKeyCommand.ToggleSettingsPanel -> {
                triggerClickHaptic()
                bookmarksViewModel.toggleSettingsPanel()
            }
            BookmarksKeyCommand.SubmitSearch -> {
                val target = bookmarksViewModel.resolveSubmitTarget()
                if (target != null) {
                    openBookmark(target)
                }
            }
            BookmarksKeyCommand.ClearSearch -> {
                bookmarksViewModel.onQueryChange("")
            }
            is BookmarksKeyCommand.ToggleFolder -> {
                triggerClickHaptic()
                bookmarksViewModel.toggleFolder(cmd.folderId)
            }
            is BookmarksKeyCommand.OpenLink -> openBookmark(cmd.link)
            is BookmarksKeyCommand.CopyLink -> copyBookmarkUrl(cmd.link)
            BookmarksKeyCommand.ToggleFolderIcons -> {
                triggerClickHaptic()
                bookmarksViewModel.setShowFolderIcons(!ui.showFolderIcons)
            }
            BookmarksKeyCommand.ToggleBookmarkIcons -> {
                triggerClickHaptic()
                bookmarksViewModel.setShowBookmarkIcons(!ui.showBookmarkIcons)
            }
            BookmarksKeyCommand.ImportFile -> {
                triggerClickHaptic()
                importDocumentLauncher.launch(
                    arrayOf("text/html", "application/json", "text/plain", "*/*")
                )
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
                val bookmarksState by bookmarksViewModel.uiState.collectAsStateWithLifecycle()
                val kbdState by keyboardState.collectAsStateWithLifecycle()
                val isDark = homeState.appTheme == Constants.Theme.Dark

                SettingsTheme(isDark = isDark) {
                    BookmarksScreen(
                        state = bookmarksState,
                        keyboardState = kbdState,
                        onTouchInteraction = {
                            keyboardState.update { BookmarksKeyboardController.onTouchInteraction(it) }
                        },
                        onSearchFocused = {
                            keyboardState.update { BookmarksKeyboardController.onSearchFocused(it) }
                        },
                        onUrlFocused = {
                            keyboardState.update { BookmarksKeyboardController.onUrlFocused(it) }
                        },
                        onBack = {
                            triggerClickHaptic()
                            try {
                                findNavController().popBackStack()
                            } catch (_: Exception) {
                            }
                        },
                        onQueryChange = { bookmarksViewModel.onQueryChange(it) },
                        onSubmitQuery = {
                            val target = bookmarksViewModel.resolveSubmitTarget()
                            if (target != null) {
                                openBookmark(target)
                            }
                        },
                        onToggleFolder = { folderId ->
                            triggerClickHaptic()
                            bookmarksViewModel.toggleFolder(folderId)
                        },
                        onToggleExpandAll = {
                            triggerClickHaptic()
                            bookmarksViewModel.toggleExpandAll()
                        },
                        onOpenLink = { link -> openBookmark(link) },
                        onCopyLink = { link -> copyBookmarkUrl(link) },
                        onToggleSettingsPanel = {
                            triggerClickHaptic()
                            bookmarksViewModel.toggleSettingsPanel()
                        },
                        onSetShowFolderIcons = { bookmarksViewModel.setShowFolderIcons(it) },
                        onSetShowBookmarkIcons = { bookmarksViewModel.setShowBookmarkIcons(it) },
                        onSyncUrl = { url ->
                            triggerClickHaptic()
                            bookmarksViewModel.syncNow(url)
                        },
                        onImportFile = {
                            triggerClickHaptic()
                            importDocumentLauncher.launch(
                                arrayOf("text/html", "application/json", "text/plain", "*/*")
                            )
                        },
                        onDismissBanner = { bookmarksViewModel.clearBanner() }
                    )
                }
            }
        }
    }

    private fun openBookmark(link: BookmarkNode.Link) {
        triggerClickHaptic()
        val url = link.url.trim()
        if (!DashboardBookmarksParser.isSafeWebUrl(url)) {
            requireContext().showShortToast(getString(R.string.bookmarks_error_invalid_url))
            return
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Exception) {
            requireContext().showShortToast(getString(R.string.bookmarks_open_error))
        }
    }

    private fun copyBookmarkUrl(link: BookmarkNode.Link) {
        triggerClickHaptic()
        val context = requireContext()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(link.title, link.url))
        context.showShortToast(getString(R.string.bookmarks_url_copied))
    }

    private fun triggerClickHaptic() {
        try {
            VibrationHelper.trigger(VibrationHelper.Effect.CLICK)
        } catch (_: Exception) {
        }
    }
}
