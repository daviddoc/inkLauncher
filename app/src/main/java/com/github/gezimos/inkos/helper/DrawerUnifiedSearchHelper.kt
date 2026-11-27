package com.github.gezimos.inkos.helper

import com.github.gezimos.inkos.data.Constants
import com.github.gezimos.inkos.data.bookmarks.BookmarkNode
import com.github.gezimos.inkos.data.bookmarks.BookmarksTreeFilter

/**
 * Pure-Kotlin helper that scores cached Bookmarks and launcher Quick Actions
 * for unified universal search inside the App Drawer.
 */
object DrawerUnifiedSearchHelper {

    data class ScoredBookmarkHit(
        val link: BookmarkNode.Link,
        val folderPath: String,
        val score: Int
    )

    data class QuickActionMatch(
        val actionId: String,
        val score: Int
    )

    private val WEATHER_KEYWORDS = listOf(
        "weather", "tiempo", "clima", "forecast", "pronostico", "prevision", "temperatura"
    )

    private val BOOKMARKS_KEYWORDS = listOf(
        "bookmarks", "marcadores", "favoritos", "enlaces", "links"
    )

    private val WHITESPACE_REGEX = Regex("\\s+")

    fun searchBookmarks(
        root: BookmarkNode.Folder,
        query: String,
        limit: Int = 8
    ): List<ScoredBookmarkHit> {
        val normQuery = BookmarksTreeFilter.normalize(query.trim())
        if (normQuery.isEmpty() || limit <= 0) return emptyList()
        val tokens = normQuery.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()

        val hits = ArrayList<ScoredBookmarkHit>()

        fun walk(folder: BookmarkNode.Folder, ancestors: List<String>) {
            val nextAncestors = if (folder.title.isNotBlank() && folder.id != "root") {
                ancestors + folder.title
            } else {
                ancestors
            }
            val folderPathLabel = nextAncestors.takeLast(2).joinToString(" / ")
            val folderPathNorm = BookmarksTreeFilter.normalize(nextAncestors.joinToString(" "))

            for (child in folder.children) {
                when (child) {
                    is BookmarkNode.Folder -> walk(child, nextAncestors)
                    is BookmarkNode.Link -> {
                        val score = scoreLink(child, folderPathNorm, normQuery, tokens)
                        if (score > 0) {
                            hits.add(
                                ScoredBookmarkHit(
                                    link = child,
                                    folderPath = folderPathLabel,
                                    score = score
                                )
                            )
                        }
                    }
                    is BookmarkNode.Separator -> Unit
                }
            }
        }

        walk(root, emptyList())

        return hits
            .sortedWith(compareByDescending<ScoredBookmarkHit> { it.score }.thenBy { it.link.title.lowercase() })
            .distinctBy { it.link.id }
            .take(limit)
    }

    private fun scoreLink(
        link: BookmarkNode.Link,
        folderPathNorm: String,
        normQuery: String,
        tokens: List<String>
    ): Int {
        val titleNorm = BookmarksTreeFilter.normalize(link.title)
        val nickNorm = BookmarksTreeFilter.normalize(link.nick.trim())
        val descNorm = BookmarksTreeFilter.normalize(link.desc)
        val urlNorm = BookmarksTreeFilter.normalize(link.url)

        // Exact nickname shortcut match gets top priority (e.g., typing "gh" or "cal")
        if (nickNorm.isNotEmpty() && nickNorm == normQuery) {
            return 180
        }

        var total = 0
        for (token in tokens) {
            val nickScore = if (nickNorm.isNotEmpty()) {
                val raw = BookmarksTreeFilter.fuzzyTokenScore(token, nickNorm)
                if (raw > 0) (raw * 0.72f).toInt().coerceAtLeast(35) else 0
            } else 0

            val titleScore = BookmarksTreeFilter.fuzzyTokenScore(token, titleNorm).let { raw ->
                if (raw > 0) (raw * 0.68f).toInt().coerceAtLeast(25) else 0
            }

            val folderScore = if (folderPathNorm.isNotEmpty()) {
                BookmarksTreeFilter.fuzzyTokenScore(token, folderPathNorm).let { raw ->
                    if (raw > 0) (raw * 0.42f).toInt().coerceAtLeast(15) else 0
                }
            } else 0

            val descScore = if (descNorm.isNotEmpty()) {
                BookmarksTreeFilter.fuzzyTokenScore(token, descNorm).let { raw ->
                    if (raw > 0) (raw * 0.40f).toInt().coerceAtLeast(15) else 0
                }
            } else 0

            val urlScore = if (token.length >= 2) {
                BookmarksTreeFilter.fuzzyTokenScore(token, urlNorm).let { raw ->
                    if (raw > 0) (raw * 0.35f).toInt().coerceAtLeast(12) else 0
                }
            } else 0

            val bestForToken = maxOf(nickScore, titleScore, folderScore, descScore, urlScore)
            if (bestForToken == 0) return 0
            total += bestForToken
        }

        val averaged = total / tokens.size
        val exactTitleBonus = if (titleNorm == normQuery) 35 else if (titleNorm.startsWith(normQuery)) 15 else 0
        return (averaged + exactTitleBonus).coerceIn(1, 165)
    }

    fun matchQuickActions(query: String): List<QuickActionMatch> {
        val norm = BookmarksTreeFilter.normalize(query.trim())
        if (norm.length < 2) return emptyList()

        val matches = ArrayList<QuickActionMatch>(2)
        val weatherScore = scoreKeywords(norm, WEATHER_KEYWORDS)
        if (weatherScore > 0) {
            matches.add(QuickActionMatch(Constants.QUICK_ACTION_WEATHER, weatherScore))
        }
        val bookmarksScore = scoreKeywords(norm, BOOKMARKS_KEYWORDS)
        if (bookmarksScore > 0) {
            matches.add(QuickActionMatch(Constants.QUICK_ACTION_BOOKMARKS, bookmarksScore))
        }
        return matches.sortedByDescending { it.score }
    }

    private fun scoreKeywords(normQuery: String, keywords: List<String>): Int {
        var best = 0
        for (kw in keywords) {
            val score = when {
                kw == normQuery -> 115
                kw.startsWith(normQuery) -> 92
                normQuery.length >= 3 && kw.contains(normQuery) -> 70
                else -> 0
            }
            if (score > best) best = score
        }
        return best
    }
}
