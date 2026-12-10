package com.ftfiles.engines.office

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

enum class OfficeKind { WORD, SPREADSHEET, PRESENTATION, TEXT, UNKNOWN }

data class OfficeTextBlock(val text: String, val headingLevel: Int = 0)

data class WordDocumentData(val blocks: List<OfficeTextBlock>, val truncated: Boolean = false)

data class SheetData(val name: String, val rows: List<List<String>>, val truncated: Boolean = false)

data class SpreadsheetData(val sheets: List<SheetData>, val truncated: Boolean = false)

data class SlideData(val index: Int, val texts: List<String>)

data class PresentationData(val slides: List<SlideData>, val truncated: Boolean = false)

sealed interface OfficeContent {
    val kind: OfficeKind
    data class Word(val doc: WordDocumentData) : OfficeContent { override val kind = OfficeKind.WORD }
    data class Sheet(val doc: SpreadsheetData) : OfficeContent { override val kind = OfficeKind.SPREADSHEET }
    data class Slides(val doc: PresentationData) : OfficeContent { override val kind = OfficeKind.PRESENTATION }
    data class Text(val blocks: List<OfficeTextBlock>, val truncated: Boolean = false) : OfficeContent { override val kind = OfficeKind.TEXT }
}

class UnsupportedOfficeException(message: String) : Exception(message)

/**
 * Read-only OOXML/ODF rendering foundation (Milestone 5 slice), built on
 * XmlPullParser (kxml) for identical behaviour on JVM tests and Android —
 * Android's DOM DocumentBuilderFactory rejects namespace factory configs
 * with "parser does not support specification Unknown version 0.0", which
 * is exactly the bug this streaming parser avoids.
 *
 * Renders text/cell/slide text only; never claims full layout fidelity.
 * Legacy binary formats (.doc/.xls/.ppt) are reported as unsupported.
 */
object OfficeParser {

    private const val MAX_ENTRY_BYTES = 8 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 64 * 1024 * 1024
    private const val MAX_ARCHIVE_ENTRIES = 10_000
    private const val MAX_SHARED_STRINGS = 20_000
    private const val MAX_SHARED_STRING_CHARS = 32_768
    private const val MAX_TOTAL_SHARED_STRING_CHARS = 2 * 1024 * 1024
    private const val MAX_RELATIONSHIPS = 20_000
    private const val MAX_TEXT_BLOCKS = 2_000
    private const val MAX_PRESENTATION_SLIDES = 200
    private const val MAX_CELL_TEXT_CHARS = 32_768
    private const val MAX_SHEET_ROWS = 500
    private const val MAX_SHEET_COLS = 26
    private const val REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

    fun isOfficeExtension(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf("docx", "xlsx", "pptx", "odt", "ods", "odp")
    }

    fun parseBest(input: InputStream): OfficeContent {
        val entries = readEntries(input)
        if (entries.isEmpty()) throw UnsupportedOfficeException("The file is empty or not a ZIP-based Office package.")
        return when {
            entries.containsKey("word/document.xml") -> OfficeContent.Word(parseWord(entries.getValue("word/document.xml")))
            entries.containsKey("xl/workbook.xml") -> OfficeContent.Sheet(parseSpreadsheet(entries))
            entries["ppt/presentation.xml"] != null || entries.keys.any { it.startsWith("ppt/slides/slide") } ->
                OfficeContent.Slides(parsePresentation(entries))
            entries.containsKey("content.xml") -> parseOdf(entries)
            else -> throw UnsupportedOfficeException("No recognisable Word, spreadsheet, presentation or ODF content was found in this package.")
        }
    }

    /**
     * Reads only bounded Office package parts. The limits are injectable for
     * JVM tests; production uses the fixed defaults above. Oversized entries
     * are rejected immediately rather than drained without a byte limit.
     */
    internal fun readEntries(
        input: InputStream,
        maxEntryBytes: Int = MAX_ENTRY_BYTES,
        maxTotalBytes: Long = MAX_TOTAL_BYTES.toLong(),
        maxEntries: Int = MAX_ARCHIVE_ENTRIES,
    ): Map<String, ByteArray> {
        require(maxEntryBytes > 0 && maxTotalBytes > 0L && maxEntries > 0) {
            "Office package limits must be positive."
        }
        val result = linkedMapOf<String, ByteArray>()
        var total = 0L
        var entryCount = 0
        ZipInputStream(input).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > maxEntries) {
                    throw UnsupportedOfficeException("Office package exceeds $maxEntries ZIP entries.")
                }
                if (result.containsKey(entry.name)) {
                    throw UnsupportedOfficeException("Office package contains a duplicate ZIP entry: ${entry.name}")
                }
                if (entry.isDirectory) {
                    if (zip.read() >= 0) {
                        throw UnsupportedOfficeException("Office package directory entry contains file data: ${entry.name}")
                    }
                } else {
                    val remaining = (maxTotalBytes - total).coerceAtLeast(0L)
                    val allowedBytes = minOf(maxEntryBytes.toLong(), remaining).toInt()
                    val bytes = zip.readBytesCapped(allowedBytes, entry.name)
                    total += bytes.size.toLong()
                    result[entry.name] = bytes
                }
                entry = zip.nextEntry
            }
        }
        return result
    }

    private fun ZipInputStream.readBytesCapped(maxBytes: Int, entryName: String): ByteArray {
        val out = java.io.ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = read(buffer)
            if (read < 0) break
            if (read == 0) continue
            if (read > maxBytes - total) {
                throw UnsupportedOfficeException(
                    "Office package entry exceeds the configured expanded-size limit: $entryName",
                )
            }
            total += read
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun newParser(bytes: ByteArray): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = true
        val parser = factory.newPullParser()
        runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
        parser.setInput(ByteArrayInputStream(bytes), null)
        return parser
    }

    private fun normalize(text: String): String = text.replace(Regex("[\\s\\u00A0]+"), " ").trim()

    fun parseWord(documentXml: ByteArray): WordDocumentData {
        val parser = newParser(documentXml)
        val blocks = mutableListOf<OfficeTextBlock>()
        var truncated = false
        var inParagraph = false
        var paragraphStyle = ""
        val paragraphText = StringBuilder()
        var inCell = false
        val cellText = StringBuilder()
        var tableRowCells: MutableList<String>? = null

        var event = parser.next()
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "p" -> {
                            if (!inCell) {
                                inParagraph = true
                                paragraphStyle = ""
                                paragraphText.setLength(0)
                            }
                        }
                        "pStyle" -> if (inParagraph) {
                            paragraphStyle = parser.getAttributeValue(null, "val") ?: ""
                        }
                        "t" -> {
                            // nextText() leaves the parser on the END_TAG; loop bottom advances past it.
                            val text = parser.nextText()
                            if (inCell) {
                                cellText.append(text)
                                if (cellText.length > MAX_CELL_TEXT_CHARS) {
                                    throw UnsupportedOfficeException("Word table cell exceeds the text-size limit.")
                                }
                            } else if (inParagraph) {
                                paragraphText.append(text)
                                if (paragraphText.length > MAX_CELL_TEXT_CHARS) {
                                    throw UnsupportedOfficeException("Word paragraph exceeds the text-size limit.")
                                }
                            }
                        }
                        "tr" -> tableRowCells = mutableListOf()
                        "tc" -> {
                            inCell = true
                            cellText.setLength(0)
                        }
                        "tab" -> if (inCell) cellText.append("\t") else if (inParagraph) paragraphText.append("\t")
                        "br" -> if (inCell) cellText.append("\n") else if (inParagraph) paragraphText.append("\n")
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "p" -> {
                            if (!inCell && inParagraph) {
                                val text = normalize(paragraphText.toString())
                                val heading = when {
                                    paragraphStyle.contains("Heading1") || paragraphStyle.contains("Title") -> 1
                                    paragraphStyle.contains("Heading2") -> 2
                                    paragraphStyle.contains("Heading3") -> 3
                                    else -> 0
                                }
                                if (blocks.size >= MAX_TEXT_BLOCKS) {
                                    truncated = true
                                    return WordDocumentData(blocks, truncated)
                                }
                                blocks += OfficeTextBlock(text, heading)
                                inParagraph = false
                            }
                        }
                        "tc" -> {
                            val cells = tableRowCells
                            if (cells != null && cells.size < MAX_SHEET_COLS) {
                                cells.add(normalize(cellText.toString()))
                            } else if (cells != null) {
                                throw UnsupportedOfficeException("Word table exceeds $MAX_SHEET_COLS columns.")
                            }
                            inCell = false
                        }
                        "tr" -> {
                            val row = tableRowCells
                            if (row != null) {
                                val line = row.joinToString("  |  ")
                                if (line.isNotBlank()) {
                                    if (blocks.size >= MAX_TEXT_BLOCKS) {
                                        truncated = true
                                        return WordDocumentData(blocks, truncated)
                                    }
                                    blocks += OfficeTextBlock(line)
                                }
                            }
                            tableRowCells = null
                        }
                    }
                }
            }
            event = parser.next()
        }
        return WordDocumentData(blocks.filter { it.text.isNotBlank() || it.headingLevel > 0 }, truncated)
    }

    fun parseSpreadsheet(entries: Map<String, ByteArray>): SpreadsheetData {
        val sharedStrings = mutableListOf<String>()
        var totalSharedStringChars = 0
        entries["xl/sharedStrings.xml"]?.let { bytes ->
            val parser = newParser(bytes)
            var inSi = false
            val current = StringBuilder()
            var event = parser.next()
            while (event != XmlPullParser.END_DOCUMENT) {
                when {
                    event == XmlPullParser.START_TAG && parser.name == "si" -> {
                        if (sharedStrings.size >= MAX_SHARED_STRINGS) {
                            throw UnsupportedOfficeException("Spreadsheet exceeds $MAX_SHARED_STRINGS shared strings.")
                        }
                        inSi = true
                        current.setLength(0)
                    }
                    event == XmlPullParser.START_TAG && parser.name == "t" && inSi -> {
                        current.append(parser.nextText())
                        if (current.length > MAX_SHARED_STRING_CHARS) {
                            throw UnsupportedOfficeException("Spreadsheet shared string exceeds the text-size limit.")
                        }
                    }
                    event == XmlPullParser.END_TAG && parser.name == "si" -> {
                        val normalized = normalize(current.toString())
                        if (normalized.length > MAX_TOTAL_SHARED_STRING_CHARS - totalSharedStringChars) {
                            throw UnsupportedOfficeException("Spreadsheet exceeds the shared-string text budget.")
                        }
                        totalSharedStringChars += normalized.length
                        sharedStrings += normalized
                        inSi = false
                    }
                }
                if (event != XmlPullParser.END_DOCUMENT) event = parser.next()
            }
        }

        val rels = mutableMapOf<String, String>()
        entries["xl/_rels/workbook.xml.rels"]?.let { bytes ->
            val parser = newParser(bytes)
            var event = parser.next()
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "Relationship") {
                    val id = parser.getAttributeValue(null, "Id")
                    val target = parser.getAttributeValue(null, "Target")
                    if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                        if (id.length > 256 || target.length > 512) {
                            throw UnsupportedOfficeException("Workbook relationship metadata exceeds the text-size limit.")
                        }
                        if (rels.size >= MAX_RELATIONSHIPS) {
                            throw UnsupportedOfficeException("Workbook exceeds $MAX_RELATIONSHIPS relationships.")
                        }
                        if (rels.put(id, target) != null) {
                            throw UnsupportedOfficeException("Workbook contains duplicate relationship id: $id")
                        }
                    }
                }
                event = parser.next()
            }
        }

        val sheetRefs = mutableListOf<Pair<String, String>>()
        var sheetRefsTruncated = false
        run {
            val parser = newParser(entries.getValue("xl/workbook.xml"))
            var event = parser.next()
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                    val name = (parser.getAttributeValue(null, "name") ?: "Sheet ${sheetRefs.size + 1}").take(256)
                    val relId = parser.getAttributeValue(REL_NS, "id")
                        ?: parser.getAttributeValue(null, "id")
                        ?: parser.getAttributeValue(null, "r:id")
                        ?: ""
                    if (sheetRefs.size < 20) sheetRefs += name to relId else sheetRefsTruncated = true
                }
                event = parser.next()
            }
        }

        val sheets = mutableListOf<SheetData>()
        for ((index, ref) in sheetRefs.withIndex()) {
            if (sheets.size >= 20) break
            val (name, relId) = ref
            val relationshipTarget = rels[relId]
            val target = if (relationshipTarget == null) {
                "xl/worksheets/sheet${index + 1}.xml"
            } else {
                normalizeWorksheetTarget(relationshipTarget)
                    ?: throw UnsupportedOfficeException("Workbook contains an unsafe worksheet relationship target.")
            }
            val sheetBytes = entries[target]
            if (sheetBytes == null) {
                sheets += SheetData(name, emptyList())
            } else {
                sheets += parseSheet(name, sheetBytes, sharedStrings)
            }
        }
        if (sheets.isEmpty()) sheets += SheetData("Sheet 1", emptyList())
        return SpreadsheetData(sheets, truncated = sheetRefsTruncated || sheets.any { it.truncated })
    }

    private fun normalizeWorksheetTarget(raw: String): String? {
        if (raw.isBlank() || raw.contains('\\') || raw.contains('\u0000') ||
            raw.contains(':') || raw.contains('?') || raw.contains('#')
        ) return null
        val path = raw.removePrefix("/")
        val segments = path.split('/')
        if (segments.any { it.isBlank() || it == "." || it == ".." }) return null
        val normalized = if (path.startsWith("xl/")) path else "xl/$path"
        return normalized.takeIf { it.startsWith("xl/") }
    }

    private fun parseSheet(name: String, sheetXml: ByteArray, sharedStrings: List<String>): SheetData {
        val parser = newParser(sheetXml)
        val rows = mutableListOf<List<String>>()
        var truncated = false
        var currentRow: MutableList<String>? = null
        var cellColumn = -1
        var cellType = ""
        var cellValue = ""
        var inInlineString = false

        var event = parser.next()
        rowLoop@ while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> {
                            currentRow = MutableList(MAX_SHEET_COLS) { "" }
                        }
                        "c" -> {
                            cellColumn = columnIndexFromRef(parser.getAttributeValue(null, "r") ?: "") ?: -1
                            cellType = parser.getAttributeValue(null, "t") ?: ""
                            cellValue = ""
                        }
                        "is" -> inInlineString = true
                        "t" -> if (inInlineString) {
                            cellValue += parser.nextText()
                            if (cellValue.length > MAX_CELL_TEXT_CHARS) {
                                throw UnsupportedOfficeException("Spreadsheet cell exceeds the text-size limit.")
                            }
                        }
                        "v" -> if (!inInlineString) {
                            cellValue = parser.nextText()
                            if (cellValue.length > MAX_CELL_TEXT_CHARS) {
                                throw UnsupportedOfficeException("Spreadsheet cell exceeds the text-size limit.")
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "is" -> inInlineString = false
                        "c" -> {
                            val row = currentRow
                            if (row != null && cellColumn in 0 until MAX_SHEET_COLS) {
                                row[cellColumn] = normalize(
                                    when (cellType) {
                                        "s" -> cellValue.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: ""
                                        "b" -> if (cellValue == "1") "TRUE" else "FALSE"
                                        else -> cellValue
                                    },
                                )
                            }
                            cellColumn = -1
                        }
                        "row" -> {
                            val row = currentRow
                            if (row != null) {
                                val lastIndex = row.indexOfLast { it.isNotEmpty() }
                                rows += if (lastIndex >= 0) row.subList(0, lastIndex + 1).toList() else emptyList()
                                if (rows.size >= MAX_SHEET_ROWS) {
                                    truncated = true
                                    break@rowLoop
                                }
                            }
                            currentRow = null
                        }
                    }
                }
            }
            if (event != XmlPullParser.END_DOCUMENT) event = parser.next()
        }
        return SheetData(name, rows, truncated)
    }

    internal fun columnIndexFromRef(ref: String): Int? {
        val letters = ref.takeWhile { it.isLetter() }
        if (letters.isEmpty()) return null
        var result = 0
        for (ch in letters) {
            val digit = ch.uppercaseChar() - 'A' + 1
            if (digit !in 1..26 || result > (MAX_SHEET_COLS - digit) / 26) return null
            result = result * 26 + digit
        }
        return (result - 1).takeIf { it in 0 until MAX_SHEET_COLS }
    }

    fun parsePresentation(entries: Map<String, ByteArray>): PresentationData {
        val slideEntries = entries.entries
            .filter { Regex("ppt/slides/slide\\d+\\.xml").matches(it.key) }
            .sortedBy { slideNumber(it.key) }
        val truncated = slideEntries.size > MAX_PRESENTATION_SLIDES
        val slides = slideEntries.take(MAX_PRESENTATION_SLIDES).map { (key, bytes) ->
            val texts = mutableListOf<String>()
            val parser = newParser(bytes)
            var inShape = false
            val shapeText = StringBuilder()
            var event = parser.next()
            while (event != XmlPullParser.END_DOCUMENT) {
                when {
                    event == XmlPullParser.START_TAG && parser.name == "sp" -> {
                        inShape = true
                        shapeText.setLength(0)
                    }
                    event == XmlPullParser.START_TAG && parser.name == "t" -> {
                        val text = parser.nextText()
                        if (inShape) {
                            shapeText.append(text)
                            if (shapeText.length > MAX_CELL_TEXT_CHARS) {
                                throw UnsupportedOfficeException("Presentation shape text exceeds the text-size limit.")
                            }
                        }
                    }
                    event == XmlPullParser.END_TAG && parser.name == "sp" -> {
                        val text = normalize(shapeText.toString())
                        if (text.isNotBlank()) {
                            if (texts.size >= MAX_TEXT_BLOCKS) {
                                throw UnsupportedOfficeException("Presentation slide exceeds the text-block limit.")
                            }
                            texts += text
                        }
                        inShape = false
                    }
                }
                if (event != XmlPullParser.END_DOCUMENT) event = parser.next()
            }
            if (texts.isEmpty()) {
                // Fallback: every text run on the slide as one line.
                val all = StringBuilder()
                val fallbackParser = newParser(bytes)
                var fallbackEvent = fallbackParser.next()
                while (fallbackEvent != XmlPullParser.END_DOCUMENT) {
                    if (fallbackEvent == XmlPullParser.START_TAG && fallbackParser.name == "t") {
                        all.append(fallbackParser.nextText()).append(" ")
                        if (all.length > MAX_CELL_TEXT_CHARS) {
                            throw UnsupportedOfficeException("Presentation slide fallback text exceeds the text-size limit.")
                        }
                    }
                    if (fallbackEvent != XmlPullParser.END_DOCUMENT) fallbackEvent = fallbackParser.next()
                }
                normalize(all.toString()).takeIf { it.isNotBlank() }?.let { texts += it }
            }
            SlideData(slideNumber(key), texts)
        }
        return PresentationData(slides, truncated)
    }

    private fun slideNumber(path: String): Int =
        Regex("slide(\\d+)\\.xml").find(path)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    private fun parseOdf(entries: Map<String, ByteArray>): OfficeContent {
        val mime = entries["mimetype"]?.let { String(it, Charsets.UTF_8) } ?: ""
        val bytes = entries.getValue("content.xml")
        return when {
            mime.contains("spreadsheet") -> {
                val rows = mutableListOf<List<String>>()
                val parser = newParser(bytes)
                var inRow = false
                var inCell = false
                var truncated = false
                val cellText = StringBuilder()
                var currentCells: MutableList<String>? = null
                var event = parser.next()
                odfSheetLoop@ while (event != XmlPullParser.END_DOCUMENT) {
                    when {
                        event == XmlPullParser.START_TAG && parser.name == "table-row" -> {
                            inRow = true
                            currentCells = mutableListOf()
                        }
                        event == XmlPullParser.START_TAG && parser.name == "table-cell" -> {
                            inCell = true
                            cellText.setLength(0)
                        }
                        event == XmlPullParser.TEXT && inCell -> {
                            cellText.append(parser.text ?: "")
                            if (cellText.length > MAX_CELL_TEXT_CHARS) {
                                throw UnsupportedOfficeException("ODF spreadsheet cell exceeds the text-size limit.")
                            }
                        }
                        event == XmlPullParser.END_TAG && parser.name == "table-cell" -> {
                            if ((currentCells?.size ?: 0) < MAX_SHEET_COLS) {
                                currentCells?.add(normalize(cellText.toString()))
                            } else {
                                truncated = true
                            }
                            inCell = false
                        }
                        event == XmlPullParser.END_TAG && parser.name == "table-row" -> {
                            val cells = currentCells
                            if (inRow && cells != null) {
                                if (rows.size < MAX_SHEET_ROWS) rows += cells.toList()
                                else {
                                    truncated = true
                                    break@odfSheetLoop
                                }
                            }
                            inRow = false
                            currentCells = null
                        }
                    }
                    if (event != XmlPullParser.END_DOCUMENT) event = parser.next()
                }
                OfficeContent.Sheet(SpreadsheetData(listOf(SheetData("Sheet 1", rows, truncated)), truncated))
            }
            mime.contains("presentation") -> {
                val slides = mutableListOf<SlideData>()
                var truncated = false
                val parser = newParser(bytes)
                var currentTexts: MutableList<String>? = null
                val paragraph = StringBuilder()
                var event = parser.next()
                while (event != XmlPullParser.END_DOCUMENT) {
                    when {
                        event == XmlPullParser.START_TAG && parser.name == "draw-page" -> {
                            currentTexts = mutableListOf()
                        }
                        event == XmlPullParser.START_TAG && (parser.name == "p" || parser.name == "h") -> paragraph.setLength(0)
                        event == XmlPullParser.TEXT -> {
                        paragraph.append(parser.text ?: "")
                        if (paragraph.length > MAX_CELL_TEXT_CHARS) {
                            throw UnsupportedOfficeException("ODF presentation paragraph exceeds the text-size limit.")
                        }
                    }
                        event == XmlPullParser.END_TAG && (parser.name == "p" || parser.name == "h") -> {
                            val text = normalize(paragraph.toString())
                            if (text.isNotBlank()) {
                                val slideTexts = currentTexts ?: mutableListOf()
                                if (slideTexts.size < MAX_TEXT_BLOCKS) slideTexts += text
                                else truncated = true
                            }
                        }
                        event == XmlPullParser.END_TAG && parser.name == "draw-page" -> {
                            if (slides.size < MAX_PRESENTATION_SLIDES) {
                                slides += SlideData(slides.size + 1, currentTexts?.toList() ?: emptyList())
                            } else {
                                truncated = true
                            }
                            currentTexts = null
                        }
                    }
                    if (event != XmlPullParser.END_DOCUMENT) event = parser.next()
                }
                OfficeContent.Slides(PresentationData(slides, truncated))
            }
            else -> {
                val blocks = mutableListOf<OfficeTextBlock>()
                var truncated = false
                val parser = newParser(bytes)
                val paragraph = StringBuilder()
                var heading = 0
                var inParagraph = false
                var event = parser.next()
                odfTextLoop@ while (event != XmlPullParser.END_DOCUMENT) {
                    when {
                        event == XmlPullParser.START_TAG && parser.name == "p" -> {
                            inParagraph = true
                            heading = 0
                            paragraph.setLength(0)
                        }
                        event == XmlPullParser.START_TAG && parser.name == "h" -> {
                            inParagraph = true
                            heading = 1
                            paragraph.setLength(0)
                        }
                        event == XmlPullParser.TEXT && inParagraph -> {
                            paragraph.append(parser.text ?: "")
                            if (paragraph.length > MAX_CELL_TEXT_CHARS) {
                                throw UnsupportedOfficeException("ODF text paragraph exceeds the text-size limit.")
                            }
                        }
                        event == XmlPullParser.END_TAG && (parser.name == "p" || parser.name == "h") -> {
                            val text = normalize(paragraph.toString())
                            if (text.isNotBlank()) {
                                if (blocks.size < MAX_TEXT_BLOCKS) blocks += OfficeTextBlock(text, heading)
                                else {
                                    truncated = true
                                    break@odfTextLoop
                                }
                            }
                            inParagraph = false
                        }
                    }
                    if (event != XmlPullParser.END_DOCUMENT) event = parser.next()
                }
                OfficeContent.Text(blocks, truncated)
            }
        }
    }
}
