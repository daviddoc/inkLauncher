package com.github.gezimos.inkos.helper

import com.github.gezimos.inkos.data.Constants
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.Reader
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xmlpull.v1.XmlPullParser

class IconPackUtilityTest {

    private fun parseXml(xml: String): IconPackIndex {
        val doc = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        val elements = ArrayList<Element>()
        fun collect(node: Node) {
            if (node.nodeType == Node.ELEMENT_NODE) {
                elements.add(node as Element)
            }
            val children = node.childNodes
            for (i in 0 until children.length) {
                collect(children.item(i))
            }
        }
        collect(doc.documentElement)
        return IconPackUtility.parseAppFilterXml(DomElementPullParser(elements))
    }

    /** Minimal JVM XmlPullParser adapter over W3C DOM elements for testing without Android stubs. */
    private class DomElementPullParser(private val elements: List<Element>) : XmlPullParser {
        private var cursor = -1
        private val current: Element? get() = elements.getOrNull(cursor)

        override fun getEventType(): Int = when {
            cursor < 0 -> XmlPullParser.START_DOCUMENT
            cursor < elements.size -> XmlPullParser.START_TAG
            else -> XmlPullParser.END_DOCUMENT
        }

        override fun next(): Int {
            cursor++
            return eventType
        }

        override fun getName(): String? = current?.tagName
        override fun getAttributeCount(): Int = current?.attributes?.length ?: 0
        override fun getAttributeValue(index: Int): String? = current?.attributes?.item(index)?.nodeValue
        override fun getAttributeValue(namespace: String?, name: String?): String? {
            val el = current ?: return null
            if (name == null || !el.hasAttribute(name)) return null
            return el.getAttribute(name)
        }

        override fun setFeature(name: String?, state: Boolean) = Unit
        override fun getFeature(name: String?): Boolean = false
        override fun setProperty(name: String?, value: Any?) = Unit
        override fun getProperty(name: String?): Any? = null
        override fun setInput(`in`: Reader?) = Unit
        override fun setInput(inputStream: InputStream?, inputEncoding: String?) = Unit
        override fun getInputEncoding(): String? = "UTF-8"
        override fun defineEntityReplacementText(entityName: String?, replacementText: String?) = Unit
        override fun getNamespaceCount(depth: Int): Int = 0
        override fun getNamespacePrefix(pos: Int): String? = null
        override fun getNamespaceUri(pos: Int): String? = null
        override fun getNamespace(prefix: String?): String? = null
        override fun getDepth(): Int = 1
        override fun getPositionDescription(): String = ""
        override fun getLineNumber(): Int = 0
        override fun getColumnNumber(): Int = 0
        override fun isWhitespace(): Boolean = false
        override fun getText(): String? = null
        override fun getTextCharacters(holderForStartAndLength: IntArray?): CharArray? = null
        override fun getNamespace(): String = ""
        override fun getPrefix(): String? = null
        override fun isEmptyElementTag(): Boolean = true
        override fun getAttributeNamespace(index: Int): String = ""
        override fun getAttributeName(index: Int): String? = current?.attributes?.item(index)?.nodeName
        override fun getAttributePrefix(index: Int): String? = null
        override fun getAttributeType(index: Int): String = "CDATA"
        override fun isAttributeDefault(index: Int): Boolean = false
        override fun nextToken(): Int = next()
        override fun require(type: Int, namespace: String?, name: String?) = Unit
        override fun nextText(): String = ""
        override fun nextTag(): Int = next()
    }

    @Test
    fun `exact component match wins over earlier sub-activity and supports leading-dot shorthand`() {
        val xml = """
            <resources>
                <item component="ComponentInfo{com.demo.mail/com.demo.mail.ComposeActivity}" drawable="mail_compose" />
                <item component="ComponentInfo{com.demo.mail/com.demo.mail.MainActivity}" drawable="mail_main" />
                <item component="ComponentInfo{com.short.app/.HomeActivity}" drawable="short_home" />
            </resources>
        """.trimIndent()

        val index = parseXml(xml)

        // Exact main activity must NOT be shadowed by earlier ComposeActivity
        assertEquals("mail_main", index.resolveDrawableName("com.demo.mail", "com.demo.mail.MainActivity"))
        assertEquals("mail_main", index.resolveDrawableName("com.demo.mail", ".MainActivity"))
        assertEquals("mail_compose", index.resolveDrawableName("com.demo.mail", "com.demo.mail.ComposeActivity"))

        // Package-level fallback prefers Main/Launcher/Home over arbitrary sub-activity
        assertEquals("mail_main", index.resolveDrawableName("com.demo.mail", "com.demo.mail.UnknownActivity"))

        // Shorthand in XML matches both full and short activity names
        assertEquals("short_home", index.resolveDrawableName("com.short.app", "com.short.app.HomeActivity"))
        assertEquals("short_home", index.resolveDrawableName("com.short.app", ".HomeActivity"))

        // Missing package returns null cleanly
        assertNull(index.resolveDrawableName("com.missing.app", "com.missing.app.MainActivity"))
    }

    @Test
    fun `parses dynamic calendar prefix and mask specification with clamped scale`() {
        val xml = """
            <resources>
                <iconback img1="back_1" img2="back_2" />
                <iconmask img1="mask_circle" />
                <iconupon img1="upon_gloss" />
                <scale factor="0.82" />
                <calendar component="ComponentInfo{com.google.android.calendar/com.android.calendar.AllInOneActivity}" prefix="google_cal_" />
            </resources>
        """.trimIndent()

        val index = parseXml(xml)

        assertTrue(index.maskSpec.hasMask)
        assertEquals(listOf("back_1", "back_2"), index.maskSpec.iconBacks)
        assertEquals("mask_circle", index.maskSpec.iconMask)
        assertEquals("upon_gloss", index.maskSpec.iconUpon)
        assertEquals(0.82f, index.maskSpec.scale, 0.001f)

        assertEquals(
            "google_cal_15",
            index.resolveDrawableName(
                "com.google.android.calendar",
                "com.android.calendar.AllInOneActivity",
                dayOfMonth = 15
            )
        )
        assertEquals(
            "google_cal_7",
            index.resolveDrawableName(
                "com.google.android.calendar",
                "com.android.calendar.OtherActivity",
                dayOfMonth = 7
            )
        )
    }

    @Test
    fun `pack without mask tags reports hasMask false and clamps extreme scale values`() {
        val xml = """
            <resources>
                <scale factor="9.9" />
                <item component="ComponentInfo{com.line.app/com.line.app.Main}" drawable="line_app" />
            </resources>
        """.trimIndent()

        val index = parseXml(xml)
        assertFalse(index.maskSpec.hasMask)
        assertEquals(1.2f, index.maskSpec.scale, 0.001f)
        assertEquals("line_app", index.resolveDrawableName("com.line.app", "com.line.app.Main"))

        assertEquals(Constants.IconPackFallbackMode.AUTO, Constants.IconPackFallbackMode.clamp(-3))
        assertEquals(Constants.IconPackFallbackMode.ORIGINAL, Constants.IconPackFallbackMode.clamp(99))
        assertEquals(Constants.IconPackFallbackMode.MINIMAL, Constants.IconPackFallbackMode.clamp(1))
    }
}
