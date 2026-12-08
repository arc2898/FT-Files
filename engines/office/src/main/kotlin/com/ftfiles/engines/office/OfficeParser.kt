package com.ftfiles.engines.office

import java.io.ByteArrayInputStream
import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node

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
 * Read-only OOXML/ODF rendering foundation (Milestone 5 slice).
 *
 * Parses the XML parts of .docx/.xlsx/.pptx/.odt/.ods/.odp ZIP packages into
 * plain structured content for the viewer. This deliberately renders text
 * and cell values only — it never claims LibreOffice-grade layout, charts,
 * styles fidelity, or editing. Legacy binary formats (.doc/.xls/.ppt) are
 * reported as unsupported instead of being guessed at.
 *
 * All entries are size-capped; DTDs/external entities are disabled.
 */
object OfficeParser {

    private const val MAX_ENTRY_BYTES = 8 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 64 * 1024 * 1024
    private const val MAX_SHEET_ROWS = 500
    private const val MAX_SHEET_COLS = 26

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
            // Drain the remainder so the next entry stays aligned.
            while (read(buffer) != -1) { /* discard */ }
            return null
        }
        return out.toByteArray()
    }

    private fun ZipInputStream.skipEntryFully() {
        val buffer = ByteArray(8192)
        while (read(buffer) != -1) { /* discard */ }
    }

    private fun parseXml(bytes: ByteArray): Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        factory.isXIncludeAware = false
        factory.isExpandEntityReferences = false
        listOf(
            "http://apache.org/xml/features/disallow-doctype-decl",
            "http://xml.org/sax/features/external-general-entities",
            "http://xml.org/sax/features/external-parameter-entities",
            "http://apache.org/xml/features/nonvalidating/load-external-dtd",
        ).forEach { feature ->
            runCatching { factory.setFeature(feature, true) }
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }

    /** Descendants of [root] (including root itself) with the given local name — subtree-scoped. */
    private fun elementsByLocal(root: Node, localName: String): List<Element> {
        val results = mutableListOf<Element>()
        fun walk(node: Node) {
            if (node is Element && (node.localName == localName || node.tagName == localName || node.tagName.endsWith(":$localName"))) {
                results += node
            }
            val children = node.childNodes
            for (i in 0 until children.length) walk(children.item(i))
        }
        walk(root)
        return results
    }

    private fun Element.directChildren(localName: String): List<Element> {
        val results = mutableListOf<Element>()
        val children = childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child is Element && (child.localName == localName || child.tagName.endsWith(":$localName"))) {
                results += child
            }
        }
        return results
    }

    private fun normalize(text: String): String = text.replace(Regex("[\\s\\u00A0]+"), " ").trim()

    fun parseWord(documentXml: ByteArray): WordDocumentData {
        val doc = parseXml(documentXml)
        val blocks = mutableListOf<OfficeTextBlock>()
        var truncated = false
        // Walk the body in document order so paragraphs and tables stay in sequence.
        val body = elementsByLocal(doc, "body").firstOrNull() ?: doc.documentElement
        fun walk(node: Node) {
            if (blocks.size >= 2000) {
                truncated = true
                return
            }
            if (node is Element) {
                when (node.localName ?: node.tagName.substringAfter(':')) {
                    "p" -> {
                        val text = normalize(elementsByLocal(node, "t").joinToString("") { it.textContent ?: "" })
                        if (text.isNotBlank() || elementsByLocal(node, "t").isNotEmpty()) {
                            val style = elementsByLocal(node, "pStyle")
                                .firstOrNull()
                                ?.getAttribute("w:val")
                                .orEmpty()
                            val heading = when {
                                style.contains("Heading1") || style.contains("Title") -> 1
                                style.contains("Heading2") -> 2
                                style.contains("Heading3") -> 3
                                else -> 0
                            }
                            blocks += OfficeTextBlock(text, heading)
                        }
                        return
                    }
                    "tbl" -> {
                        elementsByLocal(node, "tr").forEach { row ->
                            val cells = elementsByLocal(row, "tc").map { cell ->
                                normalize(elementsByLocal(cell, "t").joinToString(" ") { it.textContent ?: "" })
                            }
                            val line = cells.joinToString("  |  ")
                            if (line.isNotBlank()) blocks += OfficeTextBlock(line)
                        }
                        return
                    }
                }
            }
            val children = node.childNodes
            for (i in 0 until children.length) walk(children.item(i))
        }
        walk(body)
        return WordDocumentData(blocks, truncated)
    }

    fun parseSpreadsheet(entries: Map<String, ByteArray>): SpreadsheetData {
        val sharedStrings = mutableListOf<String>()
        entries["xl/sharedStrings.xml"]?.let { bytes ->
            val doc = parseXml(bytes)
            elementsByLocal(doc, "si").forEach { si ->
                sharedStrings += normalize(elementsByLocal(si, "t").joinToString("") { it.textContent ?: "" })
            }
        }
        val workbook = parseXml(entries.getValue("xl/workbook.xml"))
        val rels = mutableMapOf<String, String>()
        entries["xl/_rels/workbook.xml.rels"]?.let { bytes ->
            val relDoc = parseXml(bytes)
            elementsByLocal(relDoc, "Relationship").forEach { rel ->
                val id = rel.getAttribute("Id")
                val target = rel.getAttribute("Target")
                if (id.isNotBlank()) rels[id] = target
            }
        }
        val sheets = mutableListOf<SheetData>()
        val sheetElements = elementsByLocal(workbook, "sheet")
        for (sheetElement in sheetElements) {
            if (sheets.size >= 20) break
            val name = sheetElement.getAttribute("name").ifBlank { "Sheet ${sheets.size + 1}" }
            val relId = sheetElement.getAttribute("r:id").ifBlank { sheetElement.getAttribute("id") }
            val target = rels[relId]?.let { target ->
                when {
                    target.startsWith("/") -> target.trimStart('/')
                    target.startsWith("xl/") -> target
                    else -> "xl/$target"
                }
            } ?: "xl/worksheets/sheet${sheets.size + 1}.xml"
            val sheetBytes = entries[target] ?: entries.entries.firstOrNull { it.key.endsWith("/${target.substringAfterLast('/')}") }?.value
            if (sheetBytes == null) {
                sheets += SheetData(name, emptyList())
                continue
            }
            sheets += parseSheet(name, sheetBytes, sharedStrings)
        }
        if (sheets.isEmpty()) sheets += SheetData("Sheet 1", emptyList())
        return SpreadsheetData(sheets)
    }

    private fun parseSheet(name: String, sheetXml: ByteArray, sharedStrings: List<String>): SheetData {
        val doc = parseXml(sheetXml)
        val rows = mutableListOf<List<String>>()
        var truncated = false
        for (rowElement in elementsByLocal(doc, "row")) {
            if (rows.size >= MAX_SHEET_ROWS) {
                truncated = true
                break
            }
            val cells = MutableList<String>(MAX_SHEET_COLS) { "" }
            var maxCol = -1
            for (cell in elementsByLocal(rowElement, "c")) {
                val ref = cell.getAttribute("r")
                val col = columnIndexFromRef(ref) ?: continue
                if (col >= MAX_SHEET_COLS) continue
                val type = cell.getAttribute("t")
                val value = when (type) {
                    "s" -> elementsByLocal(cell, "v").firstOrNull()?.textContent?.toIntOrNull()
                        ?.let { sharedStrings.getOrNull(it) } ?: ""
                    "inlineStr" -> normalize(elementsByLocal(cell, "t").joinToString("") { it.textContent ?: "" })
                    "str" -> elementsByLocal(cell, "v").firstOrNull()?.textContent ?: ""
                    "b" -> if (elementsByLocal(cell, "v").firstOrNull()?.textContent == "1") "TRUE" else "FALSE"
                    else -> elementsByLocal(cell, "v").firstOrNull()?.textContent ?: ""
                }
                cells[col] = normalize(value)
                if (col > maxCol) maxCol = col
            }
            val trimmed = if (maxCol >= 0) cells.subList(0, maxCol + 1).toList() else emptyList()
            rows += trimmed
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
        val slides = slideEntries.mapNotNull { (key, bytes) ->
            runCatching {
                val doc = parseXml(bytes)
                val texts = mutableListOf<String>()
                elementsByLocal(doc, "sp").forEach { shape ->
                    val shapeText = elementsByLocal(shape, "t")
                        .joinToString("") { it.textContent ?: "" }
                        .let { normalize(it) }
                    if (shapeText.isNotBlank()) texts += shapeText
                }
                if (texts.isEmpty()) {
                    val fallback = normalize(elementsByLocal(doc, "t").joinToString(" ") { it.textContent ?: "" })
                    if (fallback.isNotBlank()) texts += fallback
                }
                SlideData(slideNumber(key), texts)
            }.getOrNull()
        }
        return PresentationData(slides)
    }

    private fun slideNumber(path: String): Int =
        Regex("slide(\\d+)\\.xml").find(path)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    private fun parseOdf(entries: Map<String, ByteArray>): OfficeContent {
        val mime = entries["mimetype"]?.let { String(it, Charsets.UTF_8) } ?: ""
        val doc = parseXml(entries.getValue("content.xml"))
        return when {
            mime.contains("spreadsheet") -> {
                val table = elementsByLocal(doc, "table").firstOrNull()
                val rows = mutableListOf<List<String>>()
                if (table != null) {
                    for (row in elementsByLocal(table, "table-row")) {
                        if (rows.size >= MAX_SHEET_ROWS) break
                        val cells = elementsByLocal(row, "table-cell").take(MAX_SHEET_COLS).map { cell ->
                            normalize(cell.textContent ?: "")
                        }
                        rows += cells
                    }
                }
                OfficeContent.Sheet(SpreadsheetData(listOf(SheetData("Sheet 1", rows))))
            }
            mime.contains("presentation") -> {
                val slides = elementsByLocal(doc, "draw-page").mapIndexed { index, page ->
                    val texts = elementsByLocal(page, "p")
                        .map { normalize(it.textContent ?: "") }
                        .filter { it.isNotBlank() }
                    SlideData(index + 1, texts)
                }
                OfficeContent.Slides(PresentationData(slides))
            }
            else -> {
                val blocks = elementsByLocal(doc, "p").map { OfficeTextBlock(normalize(it.textContent ?: "")) }
                val headings = elementsByLocal(doc, "h").map { OfficeTextBlock(normalize(it.textContent ?: ""), 1) }
                OfficeContent.Text((blocks + headings).filter { it.text.isNotBlank() })
            }
        }
    }
}
