package com.github.gezimos.inkos.ui.bookmarks

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.github.gezimos.inkos.R
import com.github.gezimos.inkos.data.Constants
import com.github.gezimos.inkos.data.Prefs
import com.github.gezimos.inkos.data.bookmarks.BookmarkNode
import com.github.gezimos.inkos.data.bookmarks.BookmarkTreeRow
import com.github.gezimos.inkos.data.bookmarks.BookmarksDocument
import com.github.gezimos.inkos.data.bookmarks.BookmarksRepository
import com.github.gezimos.inkos.data.bookmarks.BookmarksTreeFilter
import com.github.gezimos.inkos.data.bookmarks.DashboardBookmarksParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BookmarksUiState(
    val document: BookmarksDocument? = null,
    val query: String = "",
    val expandedIds: Set<String> = emptySet(),
    val collapsedInSearchIds: Set<String> = emptySet(),
    val visibleRows: List<BookmarkTreeRow> = emptyList(),
    val isLoadingCache: Boolean = true,
    val isSyncing: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val url: String = Constants.DEFAULT_BOOKMARKS_URL,
    val showFolderIcons: Boolean = true,
    val showBookmarkIcons: Boolean = true,
    val lastSyncAt: Long = 0L,
    val savedAt: String = "",
    val showSettingsPanel: Boolean = false
) {
    val isSearching: Boolean get() = query.trim().isNotEmpty()
    val allExpanded: Boolean
        get() {
            val doc = document ?: return false
            val all = BookmarksTreeFilter.collectAllFolderIds(doc.root)
            if (all.isEmpty()) return false
            return if (isSearching) collapsedInSearchIds.isEmpty() else expandedIds.containsAll(all)
        }
}

class BookmarksViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefs = Prefs(appContext)
    private val repository = BookmarksRepository(appContext)

    private val _uiState = MutableStateFlow(
        BookmarksUiState(
            url = prefs.bookmarksUrl,
            showFolderIcons = prefs.bookmarksShowFolderIcons,
            showBookmarkIcons = prefs.bookmarksShowBookmarkIcons,
            lastSyncAt = prefs.bookmarksLastSyncAt,
            savedAt = prefs.bookmarksSavedAt
        )
    )
    val uiState: StateFlow<BookmarksUiState> = _uiState.asStateFlow()

    init {
        loadInitial()
    }

    fun refreshPrefs() {
        _uiState.update { state ->
            state.copy(
                url = prefs.bookmarksUrl,
                showFolderIcons = prefs.bookmarksShowFolderIcons,
                showBookmarkIcons = prefs.bookmarksShowBookmarkIcons,
                lastSyncAt = prefs.bookmarksLastSyncAt,
                savedAt = prefs.bookmarksSavedAt
            )
        }
    }

    private fun loadInitial() {
        viewModelScope.launch {
            val cached = repository.loadCached()
            if (cached != null) {
                applyLoadedDocument(cached, status = null)
                _uiState.update { it.copy(isLoadingCache = false) }
            } else {
                _uiState.update { it.copy(isLoadingCache = false) }
                val configuredUrl = prefs.bookmarksUrl.trim()
                if (DashboardBookmarksParser.isSafeWebUrl(configuredUrl)) {
                    syncNow(configuredUrl, silentStatus = true)
                }
            }
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { state ->
            val nextCollapsed = emptySet<String>()
            val rows = state.document?.let { doc ->
                BookmarksTreeFilter.flattenTree(
                    root = doc.root,
                    expandedIds = state.expandedIds,
                    collapsedInSearchIds = nextCollapsed,
                    query = newQuery
                )
            } ?: emptyList()
            state.copy(
                query = newQuery,
                collapsedInSearchIds = nextCollapsed,
                visibleRows = rows
            )
        }
    }

    fun toggleFolder(folderId: String) {
        _uiState.update { state ->
            val doc = state.document ?: return@update state
            if (state.isSearching) {
                val nextCollapsed = if (folderId in state.collapsedInSearchIds) {
                    state.collapsedInSearchIds - folderId
                } else {
                    state.collapsedInSearchIds + folderId
                }
                val rows = BookmarksTreeFilter.flattenTree(
                    root = doc.root,
                    expandedIds = state.expandedIds,
                    collapsedInSearchIds = nextCollapsed,
                    query = state.query
                )
                state.copy(collapsedInSearchIds = nextCollapsed, visibleRows = rows)
            } else {
                val nextExpanded = if (folderId in state.expandedIds) {
                    state.expandedIds - folderId
                } else {
                    state.expandedIds + folderId
                }
                val rows = BookmarksTreeFilter.flattenTree(
                    root = doc.root,
                    expandedIds = nextExpanded,
                    collapsedInSearchIds = state.collapsedInSearchIds,
                    query = state.query
                )
                state.copy(expandedIds = nextExpanded, visibleRows = rows)
            }
        }
    }

    fun toggleExpandAll() {
        val state = _uiState.value
        val doc = state.document ?: return
        if (state.allExpanded) {
            collapseAll()
        } else {
            val allIds = BookmarksTreeFilter.collectAllFolderIds(doc.root)
            _uiState.update { cur ->
                val rows = BookmarksTreeFilter.flattenTree(
                    root = doc.root,
                    expandedIds = allIds,
                    collapsedInSearchIds = emptySet(),
                    query = cur.query
                )
                cur.copy(
                    expandedIds = allIds,
                    collapsedInSearchIds = emptySet(),
                    visibleRows = rows
                )
            }
        }
    }

    fun collapseAll() {
        _uiState.update { cur ->
            val doc = cur.document ?: return@update cur
            val nextExpanded = emptySet<String>()
            val nextCollapsedInSearch = if (cur.isSearching) {
                BookmarksTreeFilter.collectAllFolderIds(doc.root)
            } else {
                emptySet()
            }
            val rows = BookmarksTreeFilter.flattenTree(
                root = doc.root,
                expandedIds = nextExpanded,
                collapsedInSearchIds = nextCollapsedInSearch,
                query = cur.query
            )
            cur.copy(
                expandedIds = nextExpanded,
                collapsedInSearchIds = nextCollapsedInSearch,
                visibleRows = rows
            )
        }
    }

    fun toggleSettingsPanel() {
        _uiState.update { it.copy(showSettingsPanel = !it.showSettingsPanel) }
    }

    fun setShowFolderIcons(enabled: Boolean) {
        prefs.bookmarksShowFolderIcons = enabled
        _uiState.update { it.copy(showFolderIcons = enabled) }
    }

    fun setShowBookmarkIcons(enabled: Boolean) {
        prefs.bookmarksShowBookmarkIcons = enabled
        _uiState.update { it.copy(showBookmarkIcons = enabled) }
    }

    fun syncNow(customUrl: String? = null, silentStatus: Boolean = false) {
        if (_uiState.value.isSyncing) return
        val targetUrl = (customUrl ?: _uiState.value.url).trim()
        if (!DashboardBookmarksParser.isSafeWebUrl(targetUrl)) {
            _uiState.update {
                it.copy(
                    errorMessage = appContext.getString(R.string.bookmarks_error_invalid_url),
                    statusMessage = null
                )
            }
            return
        }
        prefs.bookmarksUrl = targetUrl
        _uiState.update {
            it.copy(
                url = targetUrl,
                isSyncing = true,
                errorMessage = null,
                statusMessage = null
            )
        }
        viewModelScope.launch {
            try {
                val doc = repository.syncFromUrl(targetUrl)
                val now = System.currentTimeMillis()
                prefs.bookmarksLastSyncAt = now
                prefs.bookmarksSavedAt = doc.savedAt
                val msg = if (silentStatus) null else appContext.getString(
                    R.string.bookmarks_sync_success,
                    doc.totalLinks
                )
                applyLoadedDocument(doc, status = msg, lastSyncAt = now)
                _uiState.update { it.copy(isSyncing = false, errorMessage = null) }
            } catch (e: Exception) {
                val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                val message = if (detail != null) {
                    appContext.getString(R.string.bookmarks_sync_error_detail, detail)
                } else {
                    appContext.getString(R.string.bookmarks_sync_error)
                }
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        errorMessage = message,
                        statusMessage = null
                    )
                }
            }
        }
    }

    fun importFromUri(uri: Uri) {
        if (_uiState.value.isSyncing) return
        _uiState.update { it.copy(isSyncing = true, errorMessage = null, statusMessage = null) }
        viewModelScope.launch {
            try {
                val doc = repository.importFromUri(uri)
                val now = System.currentTimeMillis()
                prefs.bookmarksLastSyncAt = now
                prefs.bookmarksSavedAt = doc.savedAt
                val msg = appContext.getString(R.string.bookmarks_import_success, doc.totalLinks)
                applyLoadedDocument(doc, status = msg, lastSyncAt = now)
                _uiState.update { it.copy(isSyncing = false, errorMessage = null) }
            } catch (e: Exception) {
                val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                val message = if (detail != null) {
                    appContext.getString(R.string.bookmarks_import_error_detail, detail)
                } else {
                    appContext.getString(R.string.bookmarks_import_error)
                }
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        errorMessage = message,
                        statusMessage = null
                    )
                }
            }
        }
    }

    fun resolveSubmitTarget(): BookmarkNode.Link? {
        val state = _uiState.value
        val doc = state.document ?: return null
        val exactNick = BookmarksTreeFilter.findExactNickMatch(doc.root, state.query)
        if (exactNick != null) return exactNick
        return state.visibleRows.firstOrNull { it.node is BookmarkNode.Link }?.node as? BookmarkNode.Link
    }

    fun clearBanner() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    private fun applyLoadedDocument(
        doc: BookmarksDocument,
        status: String?,
        lastSyncAt: Long? = null
    ) {
        _uiState.update { state ->
            val allFolderIds = BookmarksTreeFilter.collectAllFolderIds(doc.root)
            val keptExpanded = state.expandedIds.intersect(allFolderIds)
            val nextExpanded = if (state.document == null || keptExpanded.isEmpty()) {
                BookmarksTreeFilter.collectInitialExpandedIds(doc.root)
            } else {
                keptExpanded
            }
            val rows = BookmarksTreeFilter.flattenTree(
                root = doc.root,
                expandedIds = nextExpanded,
                collapsedInSearchIds = emptySet(),
                query = state.query
            )
            state.copy(
                document = doc,
                expandedIds = nextExpanded,
                collapsedInSearchIds = emptySet(),
                visibleRows = rows,
                statusMessage = status,
                lastSyncAt = lastSyncAt ?: state.lastSyncAt,
                savedAt = doc.savedAt
            )
        }
    }
}
