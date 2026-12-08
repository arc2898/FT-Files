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

data class SpreadsheetData(val sheets: List<SheetData>)

data class SlideData(val index: Int, val texts: List<String>)

data class PresentationData(val slides: List<SlideData>)

sealed interface OfficeContent {
    val kind: OfficeKind
    data class Word(val doc: WordDocumentData) : OfficeContent { override val kind = OfficeKind.WORD }
    data class Sheet(val doc: SpreadsheetData) : OfficeContent { override val kind = OfficeKind.SPREADSHEET }
    data class Slides(val doc: PresentationData) : OfficeContent { override val kind = OfficeKind.PRESENTATION }
    data class Text(val blocks: List<OfficeTextBlock>) : OfficeContent { override val kind = OfficeKind.TEXT }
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

    private fun readEntries(input: InputStream): Map<String, ByteArray> {
        val result = mutableMapOf<String, ByteArray>()
        var total = 0L
        ZipInputStream(input).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && total <= MAX_TOTAL_BYTES) {
                    val bytes = zip.readBytesCapped(MAX_ENTRY_BYTES)
                    if (bytes != null) {
                        total += bytes.size
                        result[entry.name] = bytes
                    }
                } else {
                    zip.skipEntryFully()
                }
                entry = zip.nextEntry
            }
        }
        return result
    }

    private fun ZipInputStream.readBytesCapped(max: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        var overflow = false
        while (true) {
            val read = read(buffer)
            if (read == -1) break
            total += read
            if (total > max) {
                overflow = true
                break
            }
            out.write(buffer, 0, read)
        }
        if (overflow) {
            val drain = ByteArray(8192)
            while (read(drain) != -1) { /* discard */ }
            return null
        }
        return out.toByteArray()
    }

    private fun ZipInputStream.skipEntryFully() {
        val buffer = ByteArray(8192)
        while (read(buffer) != -1) { /* discard */ }
    }

    private fun newParser(bytes: ByteArray): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = true
        val parser = factory.newPullParser()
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
                            if (inCell) cellText.append(text) else if (inParagraph) paragraphText.append(text)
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
                                blocks += OfficeTextBlock(text, heading)
                                inParagraph = false
                                if (blocks.size >= 2000) {
                                    truncated = true
                                    return WordDocumentData(blocks, truncated)
                                }
                            }
                        }
                        "tc" -> {
                            tableRowCells?.add(normalize(cellText.toString()))
                            inCell = false
                        }
                        "tr" -> {
                            val row = tableRowCells
                            if (row != null) {
                                val line = row.joinToString("  |  ")
                                if (line.isNotBlank()) blocks += OfficeTextBlock(line)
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
        entries["xl/sharedStrings.xml"]?.let { bytes ->
            val parser = newParser(bytes)
            var inSi = false
            val current = StringBuilder()
            var event = parser.next()
            while (event != XmlPullParser.END_DOCUMENT) {
                when {
                    event == XmlPullParser.START_TAG && parser.name == "si" -> {
                        inSi = true
                        current.setLength(0)
                    }
                    event == XmlPullParser.START_TAG && parser.name == "t" && inSi -> current.append(parser.nextText())
                    event == XmlPullParser.END_TAG && parser.name == "si" -> {
                        sharedStrings += normalize(current.toString())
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
                    if (!id.isNullOrBlank() && !target.isNullOrBlank()) rels[id] = target
                }
                event = parser.next()
            }
        }

        val sheetRefs = mutableListOf<Pair<String, String>>()
        run {
            val parser = newParser(entries.getValue("xl/workbook.xml"))
            var event = parser.next()
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                    val name = parser.getAttributeValue(null, "name") ?: "Sheet ${sheetRefs.size + 1}"
                    val relId = parser.getAttributeValue(REL_NS, "id")
                        ?: parser.getAttributeValue(null, "id")
                        ?: parser.getAttributeValue(null, "r:id")
                        ?: ""
                    sheetRefs += name to relId
                }
                event = parser.next()
            }
        }

        val sheets = mutableListOf<SheetData>()
        for ((index, ref) in sheetRefs.withIndex()) {
            if (sheets.size >= 20) break
            val (name, relId) = ref
            val target = rels[relId]?.let { raw ->
                when {
                    raw.startsWith("/") -> raw.trimStart('/')
                    raw.startsWith("xl/") -> raw
                    else -> "xl/$raw"
                }
            } ?: "xl/worksheets/sheet${index + 1}.xml"
            val sheetBytes = entries[target]
                ?: entries.entries.firstOrNull { it.key.endsWith("/${target.substringAfterLast('/')}") }?.value
            if (sheetBytes == null) {
                sheets += SheetData(name, emptyList())
            } else {
                sheets += parseSheet(name, sheetBytes, sharedStrings)
            }
        }
        if (sheets.isEmpty()) sheets += SheetData("Sheet 1", emptyList())
        return SpreadsheetData(sheets)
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
                        "t" -> if (inInlineString) cellValue += parser.nextText()
                        "v" -> if (!inInlineString) cellValue = parser.nextText()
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

    private fun columnIndexFromRef(ref: String): Int? {
        val letters = ref.takeWhile { it.isLetter() }
        if (letters.isEmpty()) return null
        var result = 0
        for (ch in letters) {
            result = result * 26 + (ch.uppercaseChar() - 'A' + 1)
        }
        return result - 1
    }

    fun parsePresentation(entries: Map<String, ByteArray>): PresentationData {
        val slideEntries = entries.entries
            .filter { Regex("ppt/slides/slide\\d+\\.xml").matches(it.key) }
            .sortedBy { slideNumber(it.key) }
        val slides = slideEntries.map { (key, bytes) ->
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
                        if (inShape) shapeText.append(text)
                    }
                    event == XmlPullParser.END_TAG && parser.name == "sp" -> {
                        val text = normalize(shapeText.toString())
                        if (text.isNotBlank()) texts += text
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
                    }
                    if (fallbackEvent != XmlPullParser.END_DOCUMENT) fallbackEvent = fallbackParser.next()
                }
                normalize(all.toString()).takeIf { it.isNotBlank() }?.let { texts += it }
            }
            SlideData(slideNumber(key), texts)
        }
        return PresentationData(slides)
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
                val cellText = StringBuilder()
                var currentCells: MutableList<String>? = null
                var event = parser.next()
                while (event != XmlPullParser.END_DOCUMENT) {
                    when {
                        event == XmlPullParser.START_TAG && parser.name == "table-row" -> {
                            inRow = true
                            currentCells = mutableListOf()
                        }
                        event == XmlPullParser.START_TAG && parser.name == "table-cell" -> {
                            inCell = true
                            cellText.setLength(0)
                        }
                        event == XmlPullParser.TEXT && inCell -> cellText.append(parser.text ?: "")
                        event == XmlPullParser.END_TAG && parser.name == "table-cell" -> {
                            currentCells?.add(normalize(cellText.toString()))
                            if ((currentCells?.size ?: 0) >= MAX_SHEET_COLS) inCell = false else inCell = false
                        }
                        event == XmlPullParser.END_TAG && parser.name == "table-row" -> {
                            val cells = currentCells
                            if (inRow && cells != null && rows.size < MAX_SHEET_ROWS) rows += cells.toList()
                            inRow = false
                            currentCells = null
                        }
                    }
                    if (event != XmlPullParser.END_DOCUMENT) event = parser.next()
                }
                OfficeContent.Sheet(SpreadsheetData(listOf(SheetData("Sheet 1", rows))))
            }
            mime.contains("presentation") -> {
                val slides = mutableListOf<SlideData>()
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
                        event == XmlPullParser.TEXT -> paragraph.append(parser.text ?: "")
                        event == XmlPullParser.END_TAG && (parser.name == "p" || parser.name == "h") -> {
                            val text = normalize(paragraph.toString())
                            if (text.isNotBlank()) currentTexts?.add(text)
                        }
                        event == XmlPullParser.END_TAG && parser.name == "draw-page" -> {
                            slides += SlideData(slides.size + 1, currentTexts?.toList() ?: emptyList())
                            currentTexts = null
                        }
                    }
                    if (event != XmlPullParser.END_DOCUMENT) event = parser.next()
                }
                OfficeContent.Slides(PresentationData(slides))
            }
            else -> {
                val blocks = mutableListOf<OfficeTextBlock>()
                val parser = newParser(bytes)
                val paragraph = StringBuilder()
                var heading = 0
                var inParagraph = false
                var event = parser.next()
                while (event != XmlPullParser.END_DOCUMENT) {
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
                        event == XmlPullParser.TEXT && inParagraph -> paragraph.append(parser.text ?: "")
                        event == XmlPullParser.END_TAG && (parser.name == "p" || parser.name == "h") -> {
                            val text = normalize(paragraph.toString())
                            if (text.isNotBlank()) blocks += OfficeTextBlock(text, heading)
                            inParagraph = false
                        }
                    }
                    if (event != XmlPullParser.END_DOCUMENT) event = parser.next()
                }
                OfficeContent.Text(blocks)
            }
        }
    }
}
