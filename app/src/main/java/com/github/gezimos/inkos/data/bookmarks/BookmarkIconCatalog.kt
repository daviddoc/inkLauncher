package com.github.gezimos.inkos.data.bookmarks

sealed interface VectorPrimitive {
    data class PathData(
        val d: String,
        val alpha: Float = 1f
    ) : VectorPrimitive

    data class Rect(
        val x: Float,
        val y: Float,
        val w: Float,
        val h: Float,
        val rx: Float = 0f
    ) : VectorPrimitive

    data class Circle(
        val cx: Float,
        val cy: Float,
        val r: Float
    ) : VectorPrimitive

    data class Ellipse(
        val cx: Float,
        val cy: Float,
        val rx: Float,
        val ry: Float
    ) : VectorPrimitive

    data class Line(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float
    ) : VectorPrimitive

    data class Poly(
        val points: List<Pair<Float, Float>>,
        val closed: Boolean
    ) : VectorPrimitive
}

data class BookmarkIconSpec(
    val id: String,
    val hosts: List<String> = emptyList(),
    val stroked: Boolean = false,
    val evenOdd: Boolean = false,
    val primitives: List<VectorPrimitive>
)

object BookmarkIconCatalog {

    private fun stroked(
        id: String,
        vararg primitives: VectorPrimitive
    ) = BookmarkIconSpec(
        id = id,
        hosts = emptyList(),
        stroked = true,
        evenOdd = false,
        primitives = primitives.toList()
    )

    private val genericSpecs: List<BookmarkIconSpec> = listOf(
        stroked(
            "app",
            VectorPrimitive.Rect(3.5f, 3.5f, 17f, 17f, 4.5f),
            VectorPrimitive.Rect(7.5f, 7.5f, 3f, 3f, 0.6f),
            VectorPrimitive.Rect(13.5f, 7.5f, 3f, 3f, 0.6f),
            VectorPrimitive.Rect(7.5f, 13.5f, 3f, 3f, 0.6f),
            VectorPrimitive.Rect(13.5f, 13.5f, 3f, 3f, 0.6f)
        ),
        stroked(
            "apps",
            VectorPrimitive.Rect(4f, 4f, 6.5f, 6.5f, 1.6f),
            VectorPrimitive.Rect(13.5f, 4f, 6.5f, 6.5f, 1.6f),
            VectorPrimitive.Rect(4f, 13.5f, 6.5f, 6.5f, 1.6f),
            VectorPrimitive.Rect(13.5f, 13.5f, 6.5f, 6.5f, 1.6f)
        ),
        stroked(
            "web",
            VectorPrimitive.Circle(12f, 12f, 8.5f),
            VectorPrimitive.Ellipse(12f, 12f, 3.6f, 8.5f),
            VectorPrimitive.Line(3.5f, 12f, 20.5f, 12f)
        ),
        stroked(
            "link",
            VectorPrimitive.PathData("M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1"),
            VectorPrimitive.PathData("M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1")
        ),
        stroked(
            "folder",
            VectorPrimitive.PathData("M3.5 7.5a2 2 0 0 1 2-2h4l2 2.5h7a2 2 0 0 1 2 2v7.5a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2z")
        ),
        stroked(
            "star",
            VectorPrimitive.Poly(
                listOf(12f to 3.8f, 14.6f to 9.1f, 20.4f to 9.9f, 16.2f to 14f, 17.2f to 19.8f, 12f to 17.1f, 6.8f to 19.8f, 7.8f to 14f, 3.6f to 9.9f, 9.4f to 9.1f),
                closed = true
            )
        ),
        stroked(
            "mail",
            VectorPrimitive.Rect(3.5f, 5.5f, 17f, 13f, 2f),
            VectorPrimitive.Poly(listOf(4f to 7f, 12f to 13f, 20f to 7f), closed = false)
        ),
        stroked(
            "book",
            VectorPrimitive.PathData("M5 4.5h10.5a2 2 0 0 1 2 2V19.5H7a2 2 0 0 1-2-2z"),
            VectorPrimitive.PathData("M17.5 17.5H7a2 2 0 0 0-2 2")
        ),
        stroked(
            "note",
            VectorPrimitive.PathData("M6 3.5h8l4 4V20a.5.5 0 0 1-.5.5h-11A.5.5 0 0 1 6 20z"),
            VectorPrimitive.Poly(listOf(14f to 3.5f, 14f to 7.5f, 18f to 7.5f), closed = false),
            VectorPrimitive.Line(9f, 12f, 15f, 12f),
            VectorPrimitive.Line(9f, 15.5f, 15f, 15.5f)
        ),
        stroked(
            "code",
            VectorPrimitive.Poly(listOf(8.5f to 7f, 3.5f to 12f, 8.5f to 17f), closed = false),
            VectorPrimitive.Poly(listOf(15.5f to 7f, 20.5f to 12f, 15.5f to 17f), closed = false),
            VectorPrimitive.Line(13.5f, 5.5f, 10.5f, 18.5f)
        ),
        stroked(
            "chat",
            VectorPrimitive.PathData("M4 6.5a2.5 2.5 0 0 1 2.5-2.5h11A2.5 2.5 0 0 1 20 6.5v7a2.5 2.5 0 0 1-2.5 2.5H10l-4.5 4v-4A2.5 2.5 0 0 1 4 13.5z")
        ),
        stroked(
            "calendar",
            VectorPrimitive.Rect(3.5f, 5f, 17f, 15.5f, 2f),
            VectorPrimitive.Line(3.5f, 10f, 20.5f, 10f),
            VectorPrimitive.Line(8f, 3f, 8f, 7f),
            VectorPrimitive.Line(16f, 3f, 16f, 7f)
        ),
        stroked(
            "cloud",
            VectorPrimitive.PathData("M7 18.5a4.5 4.5 0 0 1-.5-8.97A6 6 0 0 1 18 10.5a4 4 0 0 1-.5 8z")
        ),
        stroked(
            "tool",
            VectorPrimitive.PathData("M14.5 6.5a4 4 0 0 0 4.9 4.9l-9 9a2.1 2.1 0 0 1-3-3l9-9a4 4 0 0 0-1.9-1.9z")
        ),
        stroked(
            "school",
            VectorPrimitive.Poly(listOf(12f to 4.5f, 21.5f to 9.5f, 12f to 14.5f, 2.5f to 9.5f), closed = true),
            VectorPrimitive.PathData("M6.5 12v4.5c0 1 2.5 2.5 5.5 2.5s5.5-1.5 5.5-2.5V12")
        ),
        stroked(
            "image",
            VectorPrimitive.Rect(3.5f, 4.5f, 17f, 15f, 2f),
            VectorPrimitive.Circle(9f, 10f, 1.6f),
            VectorPrimitive.Poly(listOf(4f to 18f, 10f to 13f, 14f to 16.5f, 16.5f to 14.5f, 20f to 18f), closed = false)
        ),
        stroked(
            "video",
            VectorPrimitive.Rect(3.5f, 5.5f, 17f, 13f, 2.5f),
            VectorPrimitive.Poly(listOf(10.5f to 9.5f, 15f to 12f, 10.5f to 14.5f), closed = true)
        ),
        stroked(
            "music",
            VectorPrimitive.PathData("M9 17.5V6l10-2v11.5"),
            VectorPrimitive.Circle(6.5f, 17.5f, 2.5f),
            VectorPrimitive.Circle(16.5f, 15.5f, 2.5f)
        ),
        stroked(
            "shield",
            VectorPrimitive.PathData("M12 3.5l7 2.8v5.2c0 4.4-3 7.7-7 9-4-1.3-7-4.6-7-9V6.3z")
        ),
        stroked(
            "user",
            VectorPrimitive.Circle(12f, 8.5f, 3.6f),
            VectorPrimitive.PathData("M4.5 20c.7-3.8 3.5-5.8 7.5-5.8s6.8 2 7.5 5.8")
        ),
        stroked(
            "home",
            VectorPrimitive.PathData("M4 11l8-6.5 8 6.5"),
            VectorPrimitive.PathData("M6 9.5V20h12V9.5")
        ),
        stroked(
            "search",
            VectorPrimitive.Circle(11f, 11f, 6.5f),
            VectorPrimitive.Line(16f, 16f, 20.5f, 20.5f)
        ),
        stroked(
            "news",
            VectorPrimitive.PathData("M5 5h11v14H6.5A1.5 1.5 0 0 1 5 17.5z"),
            VectorPrimitive.PathData("M16 9h3v8.5a1.5 1.5 0 0 1-3 0"),
            VectorPrimitive.Line(8f, 9f, 13f, 9f),
            VectorPrimitive.Line(8f, 12.5f, 13f, 12.5f)
        ),
        stroked(
            "table",
            VectorPrimitive.Rect(3.5f, 4.5f, 17f, 15f, 1.5f),
            VectorPrimitive.Line(3.5f, 10f, 20.5f, 10f),
            VectorPrimitive.Line(3.5f, 15f, 20.5f, 15f),
            VectorPrimitive.Line(10f, 4.5f, 10f, 19.5f)
        )
    )

    val specs: List<BookmarkIconSpec> = BookmarkBrandIcons.brandSpecs + genericSpecs

    private val byId: Map<String, BookmarkIconSpec> = specs.associateBy { it.id }

    private val hostRules: List<Pair<String, String>> = specs
        .flatMap { spec -> spec.hosts.map { host -> host to spec.id } }
        .sortedByDescending { it.first.length }

    fun getById(id: String): BookmarkIconSpec = byId[id] ?: byId.getValue("app")

    fun resolveForLink(explicitIcon: String?, url: String): BookmarkIconSpec? {
        val raw = explicitIcon?.trim().orEmpty().ifEmpty { "auto" }
        if (raw.equals("none", ignoreCase = true)) return null
        val resolvedId = if (raw.equals("auto", ignoreCase = true)) {
            autoIconIdForUrl(url) ?: "app"
        } else {
            raw
        }
        return byId[resolvedId] ?: byId.getValue("app")
    }

    fun resolveForFolder(explicitIcon: String?): BookmarkIconSpec? {
        val raw = explicitIcon?.trim().orEmpty()
        if (raw.equals("none", ignoreCase = true)) return null
        if (raw.isNotEmpty() && !raw.equals("auto", ignoreCase = true)) {
            byId[raw]?.let { return it }
        }
        return byId.getValue("folder")
    }

    fun autoIconIdForUrl(url: String): String? {
        val host = DashboardBookmarksParser.extractHost(url)
        if (host.isEmpty()) return null
        for ((suffix, id) in hostRules) {
            if (host == suffix || host.endsWith(".$suffix")) {
                return id
            }
        }
        return null
    }
}
