package com.github.gezimos.inkos.data.bookmarks

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.URI
import java.util.Locale

/**
 * Parses bookmarks from:
 * 1. Dashboard HTML containing `<script id="dashboard-config" type="application/json">...</script>`
 * 2. Raw dashboard JSON (`{ "cards": [...] }`) or direct bookmarks JSON (`{ "root": {...} }` / folder node)
 * 3. Netscape HTML bookmarks export (`<DT><H3>` / `<DT><A HREF="...">`)
 */
object DashboardBookmarksParser {

    private val DASHBOARD_CONFIG_SCRIPT_REGEX = Regex(
        pattern = """<script\b[^>]*\bid\s*=\s*["']dashboard-config["'][^>]*>([\s\S]*?)</script>""",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    private val NETSCAPE_TOKEN_REGEX = Regex(
        pattern = """<(/?)(dl)\b[^>]*>|<h3\b[^>]*>([\s\S]*?)</h3>|<a\b([^>]*)>([\s\S]*?)</a>""",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    private val HREF_ATTR_REGEX = Regex(
        pattern = """\bhref\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    private val NUMERIC_ENTITY_REGEX = Regex("""&#(x?[0-9a-fA-F]+);""")

    fun parse(rawContent: String): BookmarksDocument {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("Empty bookmarks source")
        }

        // 1. Direct JSON
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return parseJsonPayload(trimmed)
        }

        // 2. Dashboard HTML with embedded <script id="dashboard-config">
        val scriptMatch = DASHBOARD_CONFIG_SCRIPT_REGEX.find(trimmed)
        if (scriptMatch != null) {
            val jsonPayload = scriptMatch.groupValues[1].trim()
            if (jsonPayload.isNotEmpty()) {
                return parseJsonPayload(jsonPayload)
            }
        }

        // 3. Fallback: Netscape HTML bookmarks export
        if (trimmed.contains("<dl", ignoreCase = true) || trimmed.contains("<a ", ignoreCase = true)) {
            val netscapeDoc = parseNetscapeHtml(trimmed)
            if (netscapeDoc.totalLinks > 0 || netscapeDoc.totalFolders > 0) {
                return netscapeDoc
            }
        }

        throw IllegalArgumentException("No supported bookmarks structure found")
    }

    private fun parseJsonPayload(jsonText: String): BookmarksDocument {
        val parsed = JsonParser.parseString(jsonText)
        val idCounter = IdCounter()

        if (parsed.isJsonArray) {
            val children = parseChildren(parsed.asJsonArray, idCounter)
            val root = BookmarkNode.Folder(
                id = "root",
                title = "Bookmarks",
                children = children,
                defaultOpen = true
            )
            return buildDocument(root, savedAt = "")
        }

        if (!parsed.isJsonObject) {
            throw IllegalArgumentException("Invalid bookmarks JSON root")
        }

        val rootObj = parsed.asJsonObject
        val savedAt = rootObj.stringOrEmpty("savedAt")

        // Case A: Dashboard config `{ cards: [ { type: "bookmarks", data: { root: ... } } ] }`
        val cardsEl = rootObj.get("cards")
        if (cardsEl != null && cardsEl.isJsonArray) {
            val bookmarksRoots = mutableListOf<BookmarkNode.Folder>()
            for (cardEl in cardsEl.asJsonArray) {
                if (!cardEl.isJsonObject) continue
                val cardObj = cardEl.asJsonObject
                if (cardObj.stringOrEmpty("type").equals("bookmarks", ignoreCase = true)) {
                    val dataObj = cardObj.objectOrNull("data") ?: continue
                    val rootNodeObj = dataObj.objectOrNull("root") ?: continue
                    val folder = parseFolderNode(rootNodeObj, idCounter)
                    bookmarksRoots.add(folder)
                }
            }
            if (bookmarksRoots.isEmpty()) {
                throw IllegalArgumentException("No bookmarks card found in dashboard config")
            }
            val mergedRoot = if (bookmarksRoots.size == 1) {
                bookmarksRoots.first()
            } else {
                BookmarkNode.Folder(
                    id = "root",
                    title = "Bookmarks",
                    children = bookmarksRoots,
                    defaultOpen = true
                )
            }
            return buildDocument(mergedRoot, savedAt = savedAt)
        }

        // Case B: `{ root: { ... } }`
        val nestedRoot = rootObj.objectOrNull("root")
        if (nestedRoot != null) {
            val folder = parseFolderNode(nestedRoot, idCounter)
            return buildDocument(folder, savedAt = savedAt)
        }

        // Case C: Direct folder object `{ type: "folder", children: [...] }`
        if (rootObj.has("children")) {
            val folder = parseFolderNode(rootObj, idCounter)
            return buildDocument(folder, savedAt = savedAt)
        }

        throw IllegalArgumentException("Unsupported bookmarks JSON schema")
    }

    private fun parseFolderNode(obj: JsonObject, idCounter: IdCounter): BookmarkNode.Folder {
        val id = obj.stringOrEmpty("id").ifBlank { idCounter.next("f") }
        val title = decodeHtmlEntities(obj.stringOrEmpty("title")).ifBlank { "Folder" }
        val open = obj.booleanOrFalse("open")
        val icon = obj.stringOrNull("icon")
        val childrenArr = obj.get("children")?.takeIf { it.isJsonArray }?.asJsonArray
        val children = if (childrenArr != null) parseChildren(childrenArr, idCounter) else emptyList()
        return BookmarkNode.Folder(
            id = id,
            title = title,
            children = children,
            defaultOpen = open,
            icon = icon
        )
    }

    private fun parseChildren(array: JsonArray, idCounter: IdCounter): List<BookmarkNode> {
        val result = ArrayList<BookmarkNode>(array.size())
        for (el in array) {
            if (!el.isJsonObject) continue
            val obj = el.asJsonObject
            val type = obj.stringOrEmpty("type").lowercase(Locale.ROOT)
            when {
                type == "folder" || (type.isEmpty() && obj.has("children")) -> {
                    result.add(parseFolderNode(obj, idCounter))
                }
                type == "link" || (type.isEmpty() && obj.has("url")) -> {
                    val id = obj.stringOrEmpty("id").ifBlank { idCounter.next("l") }
                    val url = obj.stringOrEmpty("url").trim()
                    val title = decodeHtmlEntities(obj.stringOrEmpty("title")).ifBlank { url }
                    val nick = decodeHtmlEntities(obj.stringOrEmpty("nick")).trim()
                    val desc = decodeHtmlEntities(obj.stringOrEmpty("desc")).trim()
                    val added = obj.longOrZero("added")
                    val icon = obj.stringOrNull("icon")
                    if (isSafeWebUrl(url)) {
                        result.add(
                            BookmarkNode.Link(
                                id = id,
                                title = title,
                                url = url,
                                nick = nick,
                                desc = desc,
                                added = added,
                                icon = icon
                            )
                        )
                    }
                }
                type == "sep" || type == "separator" -> {
                    val id = obj.stringOrEmpty("id").ifBlank { idCounter.next("s") }
                    result.add(BookmarkNode.Separator(id))
                }
            }
        }
        return result
    }

    private fun parseNetscapeHtml(html: String): BookmarksDocument {
        val idCounter = IdCounter()
        val stack = ArrayDeque<MutableFolderBuilder>()
        val rootBuilder = MutableFolderBuilder(id = "root", title = "Bookmarks", defaultOpen = true)
        stack.addLast(rootBuilder)

        var pendingFolderTitle: String? = null
        var seenRootDl = false

        for (match in NETSCAPE_TOKEN_REGEX.findAll(html)) {
            val isClosing = match.groupValues[1] == "/"
            val dlTag = match.groupValues[2]
            val h3Text = match.groupValues[3]
            val aAttrs = match.groupValues[4]
            val aText = match.groupValues[5]

            when {
                dlTag.equals("dl", ignoreCase = true) && !isClosing -> {
                    if (!seenRootDl) {
                        seenRootDl = true
                    } else {
                        val folderTitle = pendingFolderTitle ?: "Folder"
                        pendingFolderTitle = null
                        val folder = MutableFolderBuilder(
                            id = idCounter.next("nf"),
                            title = folderTitle,
                            defaultOpen = false
                        )
                        stack.last().children.add(folder)
                        stack.addLast(folder)
                    }
                }
                dlTag.equals("dl", ignoreCase = true) && isClosing -> {
                    pendingFolderTitle = null
                    if (stack.size > 1) {
                        stack.removeLast()
                    }
                }
                h3Text.isNotEmpty() -> {
                    val clean = decodeHtmlEntities(h3Text.replace(Regex("<[^>]+>"), "")).trim()
                    if (clean.isNotEmpty()) {
                        pendingFolderTitle = clean
                    }
                }
                aAttrs.isNotEmpty() || aText.isNotEmpty() -> {
                    val hrefMatch = HREF_ATTR_REGEX.find(aAttrs)
                    val href = hrefMatch?.let { m ->
                        m.groupValues[1].ifEmpty { m.groupValues[2].ifEmpty { m.groupValues[3] } }
                    }?.let { decodeHtmlEntities(it).trim() }.orEmpty()
                    val title = decodeHtmlEntities(aText.replace(Regex("<[^>]+>"), "")).trim()
                        .ifEmpty { href }
                    if (isSafeWebUrl(href)) {
                        stack.last().children.add(
                            BookmarkNode.Link(
                                id = idCounter.next("nl"),
                                title = title,
                                url = href
                            )
                        )
                    }
                }
            }
        }

        return buildDocument(rootBuilder.toImmutable(), savedAt = "")
    }

    private fun buildDocument(root: BookmarkNode.Folder, savedAt: String): BookmarksDocument {
        var folders = 0
        var links = 0
        fun count(node: BookmarkNode) {
            when (node) {
                is BookmarkNode.Folder -> {
                    folders++
                    node.children.forEach(::count)
                }
                is BookmarkNode.Link -> links++
                is BookmarkNode.Separator -> Unit
            }
        }
        root.children.forEach(::count)
        return BookmarksDocument(
            root = root,
            savedAt = savedAt,
            totalFolders = folders,
            totalLinks = links
        )
    }

    fun isSafeWebUrl(rawUrl: String?): Boolean {
        val url = rawUrl?.trim().orEmpty()
        if (url.isEmpty()) return false
        return try {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun extractHost(rawUrl: String?): String {
        val u = rawUrl?.trim().orEmpty()
        if (u.isEmpty() || u.startsWith(".") || u.startsWith("/")) return ""
        val withScheme = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(u)) u else "https://$u"
        return try {
            val host = URI(withScheme).host ?: return ""
            host.lowercase(Locale.ROOT).removePrefix("www.")
        } catch (_: Exception) {
            ""
        }
    }

    fun decodeHtmlEntities(input: String): String {
        if (!input.contains('&')) return input
        var out = input
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
        out = NUMERIC_ENTITY_REGEX.replace(out) { m ->
            val raw = m.groupValues[1]
            val codePoint = try {
                if (raw.startsWith("x", ignoreCase = true)) {
                    raw.substring(1).toInt(16)
                } else {
                    raw.toInt(10)
                }
            } catch (_: Exception) {
                -1
            }
            if (codePoint in 1..0x10FFFF) {
                String(Character.toChars(codePoint))
            } else {
                m.value
            }
        }
        return out.replace("&amp;", "&")
    }

    private class IdCounter {
        private var count = 0
        fun next(prefix: String): String = "${prefix}_${++count}"
    }

    private class MutableFolderBuilder(
        val id: String,
        val title: String,
        val defaultOpen: Boolean
    ) {
        val children = mutableListOf<Any>()
        fun toImmutable(): BookmarkNode.Folder = BookmarkNode.Folder(
            id = id,
            title = title,
            children = children.map { child ->
                when (child) {
                    is MutableFolderBuilder -> child.toImmutable()
                    is BookmarkNode -> child
                    else -> error("Unexpected node")
                }
            },
            defaultOpen = defaultOpen
        )
    }

    private fun JsonObject.stringOrEmpty(key: String): String {
        val el: JsonElement = get(key) ?: return ""
        return if (el.isJsonPrimitive) el.asString else ""
    }

    private fun JsonObject.stringOrNull(key: String): String? {
        val el: JsonElement = get(key) ?: return null
        if (!el.isJsonPrimitive) return null
        val s = el.asString.trim()
        return s.ifEmpty { null }
    }

    private fun JsonObject.booleanOrFalse(key: String): Boolean {
        val el: JsonElement = get(key) ?: return false
        return if (el.isJsonPrimitive && el.asJsonPrimitive.isBoolean) el.asBoolean else false
    }

    private fun JsonObject.longOrZero(key: String): Long {
        val el: JsonElement = get(key) ?: return 0L
        return if (el.isJsonPrimitive && el.asJsonPrimitive.isNumber) {
            try { el.asLong } catch (_: Exception) { 0L }
        } else 0L
    }

    private fun JsonObject.objectOrNull(key: String): JsonObject? {
        val el: JsonElement = get(key) ?: return null
        return if (el.isJsonObject) el.asJsonObject else null
    }
}
