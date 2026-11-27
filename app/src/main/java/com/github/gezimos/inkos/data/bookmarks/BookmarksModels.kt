package com.github.gezimos.inkos.data.bookmarks

sealed interface BookmarkNode {
    val id: String
    val title: String
    val icon: String?

    data class Folder(
        override val id: String,
        override val title: String,
        val children: List<BookmarkNode>,
        val defaultOpen: Boolean = false,
        override val icon: String? = null
    ) : BookmarkNode

    data class Link(
        override val id: String,
        override val title: String,
        val url: String,
        val nick: String = "",
        val desc: String = "",
        val added: Long = 0L,
        override val icon: String? = null
    ) : BookmarkNode

    data class Separator(
        override val id: String
    ) : BookmarkNode {
        override val title: String = ""
        override val icon: String? = null
    }
}

data class BookmarksDocument(
    val root: BookmarkNode.Folder,
    val savedAt: String = "",
    val totalFolders: Int = 0,
    val totalLinks: Int = 0
)

data class BookmarkTreeRow(
    val node: BookmarkNode,
    val depth: Int,
    val isExpanded: Boolean,
    val isContextAncestor: Boolean
)
