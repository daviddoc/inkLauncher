package com.github.gezimos.inkos.helper

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * Masking specification parsed from an icon pack's `appfilter.xml`
 * (`<iconback>`, `<iconmask>`, `<iconupon>`, `<scale>`).
 */
data class IconPackMaskSpec(
    val iconBacks: List<String> = emptyList(),
    val iconMask: String? = null,
    val iconUpon: String? = null,
    val scale: Float = 1.0f
) {
    val hasMask: Boolean
        get() = iconBacks.isNotEmpty() || !iconMask.isNullOrBlank() || !iconUpon.isNullOrBlank()
}

/**
 * In-memory, immutable O(1) index built in a single pass from an icon pack's `appfilter.xml`.
 */
data class IconPackIndex(
    val exactComponents: Map<String, String> = emptyMap(),
    val packageFallbacks: Map<String, String> = emptyMap(),
    val calendarExactPrefixes: Map<String, String> = emptyMap(),
    val calendarPackagePrefixes: Map<String, String> = emptyMap(),
    val maskSpec: IconPackMaskSpec = IconPackMaskSpec()
) {
    fun resolveDrawableName(
        appPackage: String,
        activityClass: String,
        dayOfMonth: Int = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
    ): String? {
        if (appPackage.isBlank()) return null

        val cls = activityClass.trim()
        val candidateKeys = buildCandidateKeys(appPackage, cls)

        // 1. Exact ComponentInfo{pkg/activity} match
        for (key in candidateKeys) {
            exactComponents[key]?.let { return it }
        }

        // 2. Dynamic <calendar> exact component match (e.g., prefix + dayOfMonth)
        for (key in candidateKeys) {
            calendarExactPrefixes[key]?.let { prefix ->
                return "$prefix$dayOfMonth"
            }
        }

        // 3. Best package-level fallback match (only after exact component misses)
        packageFallbacks[appPackage]?.let { return it }

        // 4. Dynamic <calendar> package-level match
        calendarPackagePrefixes[appPackage]?.let { prefix ->
            return "$prefix$dayOfMonth"
        }

        return null
    }

    private fun buildCandidateKeys(pkg: String, cls: String): List<String> {
        if (cls.isEmpty()) return emptyList()
        val keys = ArrayList<String>(3)
        keys.add("$pkg/$cls")
        if (cls.startsWith("$pkg.")) {
            keys.add("$pkg/${cls.removePrefix(pkg)}")
        } else if (cls.startsWith(".")) {
            keys.add("$pkg/$pkg$cls")
        }
        return keys
    }
}

object IconPackUtility {

    private const val TAG = "IconPackUtility"

    private class CachedPack(
        val resources: Resources?,
        val index: IconPackIndex,
        val resIdCache: ConcurrentHashMap<String, Int> = ConcurrentHashMap()
    )

    private val packCache = ConcurrentHashMap<String, CachedPack>()
    private val packLocks = ConcurrentHashMap<String, Any>()

    fun clearCache(iconPackPackage: String? = null) {
        if (iconPackPackage.isNullOrBlank()) {
            packCache.clear()
        } else {
            packCache.remove(iconPackPackage)
        }
    }

    fun hasIconPackMask(context: Context, iconPackPackage: String): Boolean {
        if (iconPackPackage.isBlank()) return false
        return getOrLoadPack(context, iconPackPackage)?.index?.maskSpec?.hasMask == true
    }

    fun getIconFromPack(
        context: Context,
        iconPackPackage: String,
        appPackage: String,
        activityClass: String
    ): Drawable? {
        if (iconPackPackage.isBlank() || appPackage.isBlank()) return null

        val pack = getOrLoadPack(context, iconPackPackage) ?: return null
        val packResources = pack.resources ?: return null

        val drawableName = pack.index.resolveDrawableName(appPackage, activityClass) ?: return null
        return loadDrawableCached(pack, iconPackPackage, drawableName, packResources)
    }

    /**
     * Composites an unthemed app icon bitmap with the icon pack's native `<iconback>`,
     * `<iconmask>`, `<iconupon>`, and `<scale>` layers (ADW/Nova/Lawnchair standard).
     * Returns `null` if the icon pack does not define masking assets.
     */
    fun applyIconPackMask(
        context: Context,
        iconPackPackage: String,
        sourceBitmap: Bitmap,
        sizePx: Int,
        seedKey: String
    ): Bitmap? {
        if (iconPackPackage.isBlank() || sizePx <= 0) return null
        val pack = getOrLoadPack(context, iconPackPackage) ?: return null
        val packResources = pack.resources ?: return null
        val maskSpec = pack.index.maskSpec
        if (!maskSpec.hasMask) return null

        return try {
            val size = sizePx.coerceAtLeast(1)
            val backDrawable = if (maskSpec.iconBacks.isNotEmpty()) {
                val idx = (seedKey.hashCode() and 0x7fffffff) % maskSpec.iconBacks.size
                loadDrawableCached(pack, iconPackPackage, maskSpec.iconBacks[idx], packResources)
            } else null
            val maskDrawable = maskSpec.iconMask?.let {
                loadDrawableCached(pack, iconPackPackage, it, packResources)
            }
            val uponDrawable = maskSpec.iconUpon?.let {
                loadDrawableCached(pack, iconPackPackage, it, packResources)
            }

            if (backDrawable == null && maskDrawable == null && uponDrawable == null) {
                return null
            }

            // 1. Render scaled source app icon onto a scratch layer so iconmask only affects the app icon
            val scaledLayer = createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val scaledCanvas = Canvas(scaledLayer)
            val effectiveScale = maskSpec.scale.coerceIn(0.5f, 1.2f)
            val scaledSize = (size * effectiveScale).toInt().coerceAtLeast(1)
            val offset = (size - scaledSize) / 2
            val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            scaledCanvas.drawBitmap(
                sourceBitmap,
                Rect(0, 0, sourceBitmap.width, sourceBitmap.height),
                Rect(offset, offset, offset + scaledSize, offset + scaledSize),
                drawPaint
            )

            // 2. Apply ADW/Nova <iconmask> cutout via DST_OUT if present
            if (maskDrawable != null) {
                val maskBitmap = createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val maskCanvas = Canvas(maskBitmap)
                maskDrawable.setBounds(0, 0, size, size)
                maskDrawable.draw(maskCanvas)

                val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
                }
                scaledCanvas.drawBitmap(maskBitmap, 0f, 0f, maskPaint)
                maskBitmap.recycle()
            }

            // 3. Composite final icon: iconback -> masked scaled icon -> iconupon
            val result = createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(result)
            if (backDrawable != null) {
                backDrawable.setBounds(0, 0, size, size)
                backDrawable.draw(canvas)
            }
            canvas.drawBitmap(scaledLayer, 0f, 0f, drawPaint)
            scaledLayer.recycle()
            if (uponDrawable != null) {
                uponDrawable.setBounds(0, 0, size, size)
                uponDrawable.draw(canvas)
            }
            result
        } catch (e: Exception) {
            Log.w(TAG, "Failed to apply icon pack mask from $iconPackPackage", e)
            null
        }
    }

    private fun getOrLoadPack(context: Context, iconPackPackage: String): CachedPack? {
        packCache[iconPackPackage]?.let { return it }

        val lock = packLocks.computeIfAbsent(iconPackPackage) { Any() }
        synchronized(lock) {
            packCache[iconPackPackage]?.let { return it }

            val loaded = try {
                val packResources = context.packageManager
                    .getResourcesForApplication(iconPackPackage)
                val index = loadIndexFromResources(packResources, iconPackPackage)
                CachedPack(resources = packResources, index = index)
            } catch (e: PackageManager.NameNotFoundException) {
                Log.w(TAG, "Icon pack not found: $iconPackPackage", e)
                CachedPack(resources = null, index = IconPackIndex())
            } catch (e: Exception) {
                Log.e(TAG, "Error indexing icon pack $iconPackPackage", e)
                CachedPack(resources = null, index = IconPackIndex())
            }
            packCache[iconPackPackage] = loaded
            return loaded
        }
    }

    private fun loadDrawableCached(
        pack: CachedPack,
        iconPackPackage: String,
        drawableName: String,
        packResources: Resources
    ): Drawable? {
        if (drawableName.isBlank()) return null
        val resId = pack.resIdCache.computeIfAbsent(drawableName) { name ->
            packResources.getIdentifier(name, "drawable", iconPackPackage)
        }
        if (resId == 0) return null
        return try {
            ResourcesCompat.getDrawable(packResources, resId, null)
        } catch (e: Exception) {
            Log.w(TAG, "Failed loading drawable '$drawableName' from $iconPackPackage", e)
            null
        }
    }

    private fun loadIndexFromResources(
        packResources: Resources,
        iconPackPackage: String
    ): IconPackIndex {
        try {
            val resId = packResources.getIdentifier("appfilter", "xml", iconPackPackage)
            if (resId != 0) {
                val parser = packResources.getXml(resId)
                return try {
                    parseAppFilterXml(parser)
                } finally {
                    try { parser.close() } catch (_: Exception) {}
                }
            }

            packResources.assets.open("appfilter.xml").use { inputStream ->
                val factory = XmlPullParserFactory.newInstance()
                val parser = factory.newPullParser()
                parser.setInput(inputStream, "UTF-8")
                return parseAppFilterXml(parser)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not parse appfilter.xml from $iconPackPackage", e)
            return IconPackIndex()
        }
    }

    /**
     * Pure single-pass parser for standard Android icon pack `appfilter.xml`.
     * Extracts exact components, package fallbacks (preferring main/launcher activities),
     * dynamic `<calendar>` prefixes, and `<iconback>`/`<iconmask>`/`<iconupon>`/`<scale>` specs.
     */
    internal fun parseAppFilterXml(parser: XmlPullParser): IconPackIndex {
        val exactComponents = HashMap<String, String>(512)
        val packageFallbacks = HashMap<String, String>(256)
        val packageFallbackPriority = HashMap<String, Int>(256)
        val calendarExactPrefixes = HashMap<String, String>()
        val calendarPackagePrefixes = HashMap<String, String>()
        val iconBacks = ArrayList<String>(4)
        var iconMask: String? = null
        var iconUpon: String? = null
        var scale = 1.0f

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG) {
                when (parser.name?.lowercase()) {
                    "item" -> {
                        val component = parser.getAttributeValue(null, "component")
                        val drawable = parser.getAttributeValue(null, "drawable")?.trim().orEmpty()
                        val parsed = parseComponentInfo(component)
                        if (parsed != null && drawable.isNotEmpty()) {
                            val (pkg, cls) = parsed
                            recordComponentKeys(exactComponents, pkg, cls, drawable)
                            val priority = activityFallbackPriority(cls)
                            val prevPriority = packageFallbackPriority[pkg] ?: Int.MIN_VALUE
                            if (priority > prevPriority) {
                                packageFallbacks[pkg] = drawable
                                packageFallbackPriority[pkg] = priority
                            }
                        }
                    }
                    "calendar" -> {
                        val component = parser.getAttributeValue(null, "component")
                        val prefix = parser.getAttributeValue(null, "prefix")?.trim().orEmpty()
                        val parsed = parseComponentInfo(component)
                        if (parsed != null && prefix.isNotEmpty()) {
                            val (pkg, cls) = parsed
                            recordComponentKeys(calendarExactPrefixes, pkg, cls, prefix)
                            calendarPackagePrefixes.putIfAbsent(pkg, prefix)
                        }
                    }
                    "iconback" -> {
                        for (i in 0 until parser.attributeCount) {
                            val value = parser.getAttributeValue(i)?.trim().orEmpty()
                            if (value.isNotEmpty() && value !in iconBacks) {
                                iconBacks.add(value)
                            }
                        }
                    }
                    "iconmask" -> {
                        if (iconMask.isNullOrBlank()) {
                            for (i in 0 until parser.attributeCount) {
                                val value = parser.getAttributeValue(i)?.trim().orEmpty()
                                if (value.isNotEmpty()) {
                                    iconMask = value
                                    break
                                }
                            }
                        }
                    }
                    "iconupon" -> {
                        if (iconUpon.isNullOrBlank()) {
                            for (i in 0 until parser.attributeCount) {
                                val value = parser.getAttributeValue(i)?.trim().orEmpty()
                                if (value.isNotEmpty()) {
                                    iconUpon = value
                                    break
                                }
                            }
                        }
                    }
                    "scale" -> {
                        val factorStr = parser.getAttributeValue(null, "factor")?.trim()
                        val parsedScale = factorStr?.toFloatOrNull()
                        if (parsedScale != null && parsedScale.isFinite() && parsedScale > 0f) {
                            scale = parsedScale.coerceIn(0.5f, 1.2f)
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        return IconPackIndex(
            exactComponents = exactComponents,
            packageFallbacks = packageFallbacks,
            calendarExactPrefixes = calendarExactPrefixes,
            calendarPackagePrefixes = calendarPackagePrefixes,
            maskSpec = IconPackMaskSpec(
                iconBacks = iconBacks,
                iconMask = iconMask,
                iconUpon = iconUpon,
                scale = scale
            )
        )
    }

    private fun parseComponentInfo(raw: String?): Pair<String, String>? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val inner = if (trimmed.startsWith("ComponentInfo{") && trimmed.endsWith("}")) {
            trimmed.substring("ComponentInfo{".length, trimmed.length - 1)
        } else {
            trimmed
        }
        val slashIdx = inner.indexOf('/')
        if (slashIdx <= 0) return null
        val pkg = inner.substring(0, slashIdx).trim()
        val cls = inner.substring(slashIdx + 1).trim()
        if (pkg.isEmpty()) return null
        return pkg to cls
    }

    private fun recordComponentKeys(
        map: MutableMap<String, String>,
        pkg: String,
        cls: String,
        value: String
    ) {
        if (cls.isEmpty()) return
        map.putIfAbsent("$pkg/$cls", value)
        if (cls.startsWith("$pkg.")) {
            map.putIfAbsent("$pkg/${cls.removePrefix(pkg)}", value)
        } else if (cls.startsWith(".")) {
            map.putIfAbsent("$pkg/$pkg$cls", value)
        }
    }

    private fun activityFallbackPriority(cls: String): Int {
        val lower = cls.lowercase()
        return when {
            lower.contains("launcher") -> 3
            lower.contains("main") || lower.contains("home") -> 2
            lower.contains("splash") || lower.contains("start") -> 1
            else -> 0
        }
    }

    fun getInstalledIconPacks(context: Context): List<Pair<String, String>> {
        val pm = context.packageManager
        val packs = mutableMapOf<String, String>()

        val themeIntents = listOf(
            Intent("org.adw.launcher.THEMES"),
            Intent("com.gau.go.launcherex.theme"),
            Intent("com.novalauncher.THEME"),
            Intent("com.teslacoilsw.launcher.THEME"),
            Intent("com.fede.launcher.THEME_ICONPACK"),
            Intent("com.anddoes.launcher.THEME"),
            Intent("com.dlto.atom.launcher.THEME")
        )

        for (intent in themeIntents) {
            try {
                val activities = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                for (resolveInfo in activities) {
                    val pkg = resolveInfo.activityInfo.packageName
                    if (pkg !in packs) {
                        val label = resolveInfo.loadLabel(pm).toString()
                        packs[pkg] = label
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error querying icon packs for ${intent.action}", e)
            }
        }

        return packs.map { (pkg, label) -> Pair(pkg, label) }
            .sortedBy { it.second.lowercase() }
    }

    fun getDrawableByName(
        context: Context,
        iconPackPackage: String,
        drawableName: String
    ): Drawable? {
        if (iconPackPackage.isBlank() || drawableName.isBlank()) return null
        val pack = getOrLoadPack(context, iconPackPackage) ?: return null
        val packResources = pack.resources ?: return null
        return loadDrawableCached(pack, iconPackPackage, drawableName, packResources)
    }

    fun getAllIconNamesFromPack(
        context: Context,
        iconPackPackage: String,
        limit: Int = 240
    ): List<String> {
        if (iconPackPackage.isBlank()) return emptyList()
        val names = LinkedHashSet<String>()
        try {
            val packResources = context.packageManager.getResourcesForApplication(iconPackPackage)

            // 1. Try drawable.xml resource first
            val drawableXmlId = packResources.getIdentifier("drawable", "xml", iconPackPackage)
            if (drawableXmlId != 0) {
                val parser = packResources.getXml(drawableXmlId)
                try {
                    collectDrawableNames(parser, names, limit)
                } finally {
                    try { parser.close() } catch (_: Exception) {}
                }
            }

            // 2. Fallback to assets/drawable.xml
            if (names.isEmpty()) {
                try {
                    packResources.assets.open("drawable.xml").use { input ->
                        val parser = XmlPullParserFactory.newInstance().newPullParser()
                        parser.setInput(input, "UTF-8")
                        collectDrawableNames(parser, names, limit)
                    }
                } catch (_: Exception) {}
            }

            // 3. Fallback to already-indexed appfilter.xml
            if (names.isEmpty()) {
                val index = getOrLoadPack(context, iconPackPackage)?.index
                if (index != null) {
                    for (name in index.exactComponents.values) {
                        if (names.size >= limit) break
                        names.add(name)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to enumerate icons in $iconPackPackage", e)
        }
        return names.toList()
    }

    private fun collectDrawableNames(
        parser: XmlPullParser,
        out: MutableSet<String>,
        limit: Int
    ) {
        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT && out.size < limit) {
            if (eventType == XmlPullParser.START_TAG && parser.name == "item") {
                val drawable = parser.getAttributeValue(null, "drawable")
                if (!drawable.isNullOrBlank()) {
                    out.add(drawable)
                }
            }
            eventType = parser.next()
        }
    }
}
