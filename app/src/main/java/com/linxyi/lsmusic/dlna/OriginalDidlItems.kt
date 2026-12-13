package com.linxyi.lsmusic.dlna

private val attribute = Regex("""\s+([^\s=]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
private val attributeWhitespace = Regex("\r\n|[\t\r\n]")

/**
 * jUPnP has already parsed this document. Keep its original item fragments, including vendor
 * extensions and resource attributes that would be lost when regenerating DIDL from the model.
 * Scan once per response, matching the parser's decoded, case-sensitive object IDs. Missing or
 * ambiguous IDs fall back to the parsed item instead of borrowing another track's metadata.
 */
internal fun indexOriginalDidlItems(xml: String?): Map<String, String?> {
    if (xml.isNullOrBlank()) return emptyMap()
    val items = mutableMapOf<String, String?>()
    var root = ""
    var rootName = ""
    var depth = 0
    var itemStart = 0
    var itemId: String? = null
    var cursor = 0
    while (cursor < xml.length) {
        val start = xml.indexOf('<', cursor)
        if (start < 0) break
        val skipTo = when {
            xml.startsWith("<!--", start) -> "-->"
            xml.startsWith("<![CDATA[", start) -> "]]>"
            xml.startsWith("<?", start) -> "?>"
            xml.startsWith("<!", start) -> return emptyMap()
            else -> null
        }
        if (skipTo != null) {
            val end = xml.indexOf(skipTo, start + 2)
            if (end < 0) return emptyMap()
            cursor = end + skipTo.length
            continue
        }

        val end = xml.tagEnd(start)
        if (end < 0) return emptyMap()
        cursor = end + 1
        val closing = xml[start + 1] == '/'
        if (!closing) {
            if (depth < 2) {
                val tag = xml.substring(start, cursor)
                val name = tag.drop(1).takeWhile { !it.isWhitespace() && it != '>' && it != '/' }
                if (depth == 0) {
                    if (name.substringAfter(':') != "DIDL-Lite") return emptyMap()
                    rootName = name
                    root = tag
                } else if (name.substringAfter(':') == "item") {
                    itemStart = start
                    val id = attribute.findAll(tag).firstOrNull { it.groupValues[1] == "id" }
                    itemId = id?.let {
                        val encoded = it.groups[2]?.value ?: it.groupValues[3]
                        AvTransportSoap.decodeXmlText(attributeWhitespace.replace(encoded, " "))
                    }
                }
            }
            depth++
            if (xml[end - 1] != '/') continue
        }
        depth--
        if (depth == 1) {
            itemId?.let { id ->
                items[id] = if (id in items) null else root + xml.substring(itemStart, cursor) + "</$rootName>"
            }
            itemId = null
        }
        if (depth == 0) return items
    }
    return emptyMap()
}

// A '>' in a quoted vendor attribute does not end the tag.
private fun String.tagEnd(start: Int): Int {
    var quote: Char? = null
    for (i in start + 1 until length) {
        val c = this[i]
        when {
            quote != null -> if (c == quote) quote = null
            c == '"' || c == '\'' -> quote = c
            c == '>' -> return i
        }
    }
    return -1
}
