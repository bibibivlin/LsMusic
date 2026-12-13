package com.linxyi.lsmusic

import com.linxyi.lsmusic.dlna.indexOriginalDidlItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OriginalDidlItemsTest {
    @Test
    fun keepsObjectIdsCaseSensitiveAndPreservesRawMetadata() {
        val root = """<DIDL-Lite xmlns:v="urn:vendor">"""
        val first = """<item id="A"><res v:type="raw">a.flac</res></item>"""
        val second = """<item id='a'><v:rating>3</v:rating></item>"""
        val indexed = indexOriginalDidlItems("$root$first$second</DIDL-Lite>")

        assertEquals("$root$first</DIDL-Lite>", indexed["A"])
        assertEquals("$root$second</DIDL-Lite>", indexed["a"])
    }

    @Test
    fun decodesOnlyTheRealIdAttributeExactlyOnce() {
        val item = """<d:item v:id="fake" title="> id='other'" id = 'x&amp;lt;&quot;&#65;&#x1f3b5;&apos;'/>"""
        val xml = """<d:DIDL-Lite xmlns:d="urn:didl" xmlns:v="urn:v">$item</d:DIDL-Lite>"""

        assertEquals(mapOf("x&lt;\"A🎵'" to xml), indexOriginalDidlItems(xml))
    }

    @Test
    fun ignoresNestedItemsCommentsAndMarkupInCdata() {
        val item = """<item id="real"><desc><![CDATA[</item><item id='x'/>]]></desc></item>"""
        val xml = """<?xml version="1.0"?>
            <DIDL-Lite><!-- <item id='fake'/> -->
            <container><item id="nested"/></container>$item</DIDL-Lite>"""

        assertEquals(mapOf("real" to "<DIDL-Lite>$item</DIDL-Lite>"), indexOriginalDidlItems(xml))
    }

    @Test
    fun ambiguousOrIncompleteMetadataFallsBackToParsedItem() {
        val duplicates = """<DIDL-Lite><item id="A"/><item id="&#65;"/></DIDL-Lite>"""
        assertNull(indexOriginalDidlItems(duplicates)["A"])
        assertTrue(indexOriginalDidlItems("<DIDL-Lite><item id='1'/>").isEmpty())
        assertTrue(indexOriginalDidlItems(null).isEmpty())
    }

    @Test
    fun indexesLargeDirectoryWithoutIncludingAdjacentTracks() {
        val items = List(1_000) { "<item id='$it'><res>track-$it</res></item>" }
        val indexed = indexOriginalDidlItems(items.joinToString("", "<DIDL-Lite>", "</DIDL-Lite>"))

        assertEquals(items.size, indexed.size)
        items.forEachIndexed { index, item ->
            assertEquals("<DIDL-Lite>$item</DIDL-Lite>", indexed[index.toString()])
        }
    }
}
