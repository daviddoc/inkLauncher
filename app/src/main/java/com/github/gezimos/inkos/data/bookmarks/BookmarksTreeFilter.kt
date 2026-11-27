package com.github.gezimos.inkos.data.bookmarks

import java.text.Normalizer
import java.util.Locale

/**
 * Pure-Kotlin fuzzy search & tree flattening engine for hierarchical bookmarks.
 *
 * - Accent/diacritic-insensitive matching (e.g. "educacion" matches "EDUCACIÓN").
 * - Multi-token fuzzy search across title, nick (apodo), description, URL, and ancestor folder names.
 * - Preserves ancestor folder hierarchy for every matching bookmark, flagging context-only folders
 *   with `isContextAncestor = true` so the UI can visually de-emphasize them while highlighting matches.
 */
object BookmarksTreeFilter {

    private val COMBINING_MARKS_REGEX = Regex("\\p{Mn}+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun normalize(text: String): String {
        if (text.isEmpty()) return ""
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        return COMBINING_MARKS_REGEX.replace(decomposed, "").lowercase(Locale.ROOT)
    }

    /**
     * Scores how well a single normalized token matches a normalized haystack.
     * Returns > 0 on match (higher = better), or 0 if it does not match.
     */
    fun fuzzyTokenScore(token: String, haystack: String): Int {
        if (token.isEmpty()) return 1
        if (haystack.isEmpty()) return 0

        // 1. Exact substring match (fast path + strong boost for word/start prefix)
        val idx = haystack.indexOf(token)
        if (idx >= 0) {
            val isWordStart = idx == 0 || !haystack[idx - 1].isLetterOrDigit()
            return when {
                idx == 0 -> 120 + token.length * 4
                isWordStart -> 100 + token.length * 3
                else -> 75 + token.length * 2
            }
        }

        // 2. Fuzzy ordered subsequence match (e.g. "otlk" -> "outlook", "gdrv" -> "google drive")
        var ti = 0
        var score = 0
        var consecutive = 0
        var lastMatchIndex = -2
        val tLen = token.length
        val hLen = haystack.length

        for (hi in 0 until hLen) {
            if (haystack[hi] == token[ti]) {
                val isBoundary = hi == 0 || !haystack[hi - 1].isLetterOrDigit()
                if (hi == lastMatchIndex + 1) {
                    consecutive++
                    score += 8 + consecutive * 3
                } else {
                    consecutive = 0
                    score += if (isBoundary) 10 else 3
                }
                lastMatchIndex = hi
                ti++
                if (ti == tLen) {
                    // Penalize overly sparse matches on very long strings so noise stays low
                    return score.coerceAtLeast(1)
                }
            }
        }
        return 0
    }

    fun matchesQuery(query: String, vararg fields: String): Boolean {
        val tokens = tokenize(query)
        if (tokens.isEmpty()) return true
        val normalizedFields = fields.map { normalize(it) }.filter { it.isNotEmpty() }
        if (normalizedFields.isEmpty()) return false

        // Every query token must match at least one field
        return tokens.all { token ->
            normalizedFields.any { field -> fuzzyTokenScore(token, field) > 0 }
        }
    }

    fun findExactNickMatch(root: BookmarkNode.Folder, query: String): BookmarkNode.Link? {
        val q = normalize(query.trim())
        if (q.isEmpty()) return null
        fun walk(folder: BookmarkNode.Folder): BookmarkNode.Link? {
            for (child in folder.children) {
                when (child) {
                    is BookmarkNode.Link -> {
                        if (child.nick.isNotBlank() && normalize(child.nick.trim()) == q) {
                            return child
                        }
                    }
                    is BookmarkNode.Folder -> {
                        val hit = walk(child)
                        if (hit != null) return hit
                    }
                    is BookmarkNode.Separator -> Unit
                }
            }
            return null
        }
        return walk(root)
    }

    fun collectInitialExpandedIds(root: BookmarkNode.Folder): Set<String> {
        val ids = linkedSetOf<String>()
        // If the root wraps a single top-level folder (e.g. "Marcadores"), open it by default
        // so the user immediately sees their main categories like the reference view.
        val topFolders = root.children.filterIsInstance<BookmarkNode.Folder>()
        if (topFolders.size == 1) {
            val primary = topFolders.first()
            ids.add(primary.id)
            // Also open any direct child marked open=true, or the first section if none marked open
            val explicitlyOpen = primary.children.filterIsInstance<BookmarkNode.Folder>().filter { it.defaultOpen }
            if (explicitlyOpen.isNotEmpty()) {
                explicitlyOpen.forEach { ids.add(it.id) }
            }
        }
        fun walk(folder: BookmarkNode.Folder) {
            if (folder.defaultOpen) ids.add(folder.id)
            for (child in folder.children) {
                if (child is BookmarkNode.Folder) walk(child)
            }
        }
        root.children.filterIsInstance<BookmarkNode.Folder>().forEach(::walk)
        return ids
    }

    fun collectAllFolderIds(root: BookmarkNode.Folder): Set<String> {
        val ids = linkedSetOf<String>()
        fun walk(folder: BookmarkNode.Folder) {
            ids.add(folder.id)
            for (child in folder.children) {
                if (child is BookmarkNode.Folder) walk(child)
            }
        }
        root.children.filterIsInstance<BookmarkNode.Folder>().forEach(::walk)
        return ids
    }

    fun flattenTree(
        root: BookmarkNode.Folder,
        expandedIds: Set<String>,
        collapsedInSearchIds: Set<String>,
        query: String
    ): List<BookmarkTreeRow> {
        val tokens = tokenize(query)
        val result = ArrayList<BookmarkTreeRow>()

        if (tokens.isEmpty()) {
            fun walkBrowse(children: List<BookmarkNode>, depth: Int) {
                for (node in children) {
                    when (node) {
                        is BookmarkNode.Folder -> {
                            val isOpen = node.id in expandedIds
                            result.add(
                                BookmarkTreeRow(
                                    node = node,
                                    depth = depth,
                                    isExpanded = isOpen,
                                    isContextAncestor = false
                                )
                            )
                            if (isOpen) {
                                walkBrowse(node.children, depth + 1)
                            }
                        }
                        is BookmarkNode.Link -> {
                            result.add(
                                BookmarkTreeRow(
                                    node = node,
                                    depth = depth,
                                    isExpanded = false,
                                    isContextAncestor = false
                                )
                            )
                        }
                        is BookmarkNode.Separator -> Unit
                    }
                }
            }
            walkBrowse(root.children, 0)
            return result
        }

        // Search mode: include any matching link, any directly matching folder (with its subtree),
        // and any ancestor folder leading to a matching descendant (marked isContextAncestor = true).
        fun filterFolder(
            folder: BookmarkNode.Folder,
            depth: Int,
            ancestorPath: String,
            parentMatchedDirectly: Boolean
        ): List<BookmarkTreeRow> {
            val folderTitleNorm = normalize(folder.title)
            val fullPathNorm = if (ancestorPath.isEmpty()) folderTitleNorm else "$ancestorPath $folderTitleNorm"

            val directMatch = !parentMatchedDirectly && tokens.all { token ->
                fuzzyTokenScore(token, folderTitleNorm) > 0
            }

            val childRows = ArrayList<BookmarkTreeRow>()
            val isOpen = folder.id !in collapsedInSearchIds

            for (child in folder.children) {
                when (child) {
                    is BookmarkNode.Folder -> {
                        childRows.addAll(
                            filterFolder(
                                folder = child,
                                depth = depth + 1,
                                ancestorPath = fullPathNorm,
                                parentMatchedDirectly = parentMatchedDirectly || directMatch
                            )
                        )
                    }
                    is BookmarkNode.Link -> {
                        val linkMatches = parentMatchedDirectly || directMatch || tokens.all { token ->
                            fuzzyTokenScore(token, normalize(child.title)) > 0 ||
                                fuzzyTokenScore(token, normalize(child.nick)) > 0 ||
                                fuzzyTokenScore(token, normalize(child.desc)) > 0 ||
                                fuzzyTokenScore(token, normalize(child.url)) > 0 ||
                                fuzzyTokenScore(token, fullPathNorm) > 0
                        }
                        if (linkMatches) {
                            childRows.add(
                                BookmarkTreeRow(
                                    node = child,
                                    depth = depth + 1,
                                    isExpanded = false,
                                    isContextAncestor = false
                                )
                            )
                        }
                    }
                    is BookmarkNode.Separator -> Unit
                }
            }

            val includeThisFolder = parentMatchedDirectly || directMatch || childRows.isNotEmpty()
            if (!includeThisFolder) return emptyList()

            val out = ArrayList<BookmarkTreeRow>(1 + childRows.size)
            out.add(
                BookmarkTreeRow(
                    node = folder,
                    depth = depth,
                    isExpanded = isOpen,
                    isContextAncestor = !directMatch && !parentMatchedDirectly
                )
            )
            if (isOpen) {
                out.addAll(childRows)
            }
            return out
        }

        for (node in root.children) {
            when (node) {
                is BookmarkNode.Folder -> {
                    result.addAll(
                        filterFolder(
                            folder = node,
                            depth = 0,
                            ancestorPath = "",
                            parentMatchedDirectly = false
                        )
                    )
                }
                is BookmarkNode.Link -> {
                    val matches = tokens.all { token ->
                        fuzzyTokenScore(token, normalize(node.title)) > 0 ||
                            fuzzyTokenScore(token, normalize(node.nick)) > 0 ||
                            fuzzyTokenScore(token, normalize(node.desc)) > 0 ||
                            fuzzyTokenScore(token, normalize(node.url)) > 0
                    }
                    if (matches) {
                        result.add(
                            BookmarkTreeRow(
                                node = node,
                                depth = 0,
                                isExpanded = false,
                                isContextAncestor = false
                            )
                        )
                    }
                }
                is BookmarkNode.Separator -> Unit
            }
        }
        return result
    }

    private fun tokenize(query: String): List<String> {
        val norm = normalize(query.trim())
        if (norm.isEmpty()) return emptyList()
        return norm.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
    }
}
