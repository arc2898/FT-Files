package com.ftfiles.engines.office

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OfficeParserTest {

    private fun zipOf(entries: Map<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun wordXml(): String = """<?xml version="1.0"?>
        <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
          <w:body>
            <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Quarterly Report</w:t></w:r></w:p>
            <w:p><w:r><w:t>Revenue grew this quarter.</w:t></w:r></w:p>
            <w:tbl><w:tr><w:tc><w:p><w:r><w:t>Region</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>Sales</w:t></w:r></w:p></w:tc></w:tr></w:tbl>
          </w:body>
        </w:document>"""

    @Test fun parsesWordDocument() {
        val bytes = zipOf(mapOf("word/document.xml" to wordXml()))
        val content = OfficeParser.parseBest(ByteArrayInputStream(bytes))
        val word = content as OfficeContent.Word
        assertEquals(OfficeKind.WORD, content.kind)
        assertEquals("Quarterly Report", word.doc.blocks[0].text)
        assertEquals(1, word.doc.blocks[0].headingLevel)
        assertEquals("Revenue grew this quarter.", word.doc.blocks[1].text)
        assertTrue(word.doc.blocks.any { it.text.contains("Region") && it.text.contains("Sales") })
    }

    @Test fun parsesSpreadsheetWithSharedStrings() {
        val entries = mapOf(
            "xl/workbook.xml" to """<?xml version="1.0"?>
                <workbook xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets><sheet name="Data" sheetId="1" r:id="rId1"/></sheets>
                </workbook>""",
            "xl/_rels/workbook.xml.rels" to """<?xml version="1.0"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
                </Relationships>""",
            "xl/sharedStrings.xml" to """<?xml version="1.0"?>
                <sst><si><t>Name</t></si><si><t>Value</t></si></sst>""",
            "xl/worksheets/sheet1.xml" to """<?xml version="1.0"?>
                <worksheet><sheetData>
                  <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row>
                  <row r="2"><c r="A2" t="inlineStr"><is><t>Alpha</t></is></c><c r="B2"><v>42</v></c></row>
                </sheetData></worksheet>""",
        )
        val content = OfficeParser.parseBest(ByteArrayInputStream(zipOf(entries)))
        val sheet = content as OfficeContent.Sheet
        assertEquals(OfficeKind.SPREADSHEET, content.kind)
        assertEquals("Data", sheet.doc.sheets[0].name)
        assertEquals(listOf("Name", "Value"), sheet.doc.sheets[0].rows[0])
        assertEquals(listOf("Alpha", "42"), sheet.doc.sheets[0].rows[1])
        assertEquals(false, sheet.doc.truncated)
    }

    @Test fun rejectsPackageEntryAndTotalExpandedSizeLimits() {
        val entryTooLarge = zipOf(mapOf("word/document.xml" to "12345"))
        assertThrows(UnsupportedOfficeException::class.java) {
            OfficeParser.readEntries(ByteArrayInputStream(entryTooLarge), maxEntryBytes = 4)
        }

        val totalTooLarge = zipOf(mapOf("one.xml" to "123456", "two.xml" to "abcdef"))
        assertThrows(UnsupportedOfficeException::class.java) {
            OfficeParser.readEntries(ByteArrayInputStream(totalTooLarge), maxEntryBytes = 10, maxTotalBytes = 10)
        }
    }

    @Test fun rejectsPackagesWithTooManyZipEntries() {
        val bytes = zipOf(mapOf("one.xml" to "a", "two.xml" to "b"))
        assertThrows(UnsupportedOfficeException::class.java) {
            OfficeParser.readEntries(ByteArrayInputStream(bytes), maxEntries = 1)
        }
    }

    @Test fun rejectsDirectoryEntriesWithPayload() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("folder/"))
            zip.write("hidden".toByteArray())
            zip.closeEntry()
        }
        assertThrows(UnsupportedOfficeException::class.java) {
            OfficeParser.readEntries(ByteArrayInputStream(out.toByteArray()))
        }
    }

    @Test fun rejectsUnsafeWorkbookRelationshipTargets() {
        val entries = mapOf(
            "xl/workbook.xml" to """<workbook xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Data" r:id="rId1"/></sheets></workbook>""",
            "xl/_rels/workbook.xml.rels" to """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Target="../worksheets/sheet1.xml"/></Relationships>""",
            "xl/worksheets/sheet1.xml" to """<worksheet><sheetData><row r="1"><c r="A1"><v>42</v></c></row></sheetData></worksheet>""",
        )
        assertThrows(UnsupportedOfficeException::class.java) {
            OfficeParser.parseBest(ByteArrayInputStream(zipOf(entries)))
        }
    }

    @Test fun rejectsOverflowingSpreadsheetColumnReferences() {
        assertEquals(0, OfficeParser.columnIndexFromRef("A1"))
        assertEquals(25, OfficeParser.columnIndexFromRef("Z999"))
        assertNull(OfficeParser.columnIndexFromRef("AA1"))
        assertNull(OfficeParser.columnIndexFromRef("ZZZZZZZZZZZZZZZZ999"))
    }

    @Test fun parsesPresentationSlides() {
        val slide1 = """<?xml version="1.0"?>
            <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld><p:spTree><p:sp><p:txBody><a:p><a:r><a:t>Launch Plan</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld>
            </p:sld>"""
        val bytes = zipOf(mapOf("ppt/slides/slide1.xml" to slide1, "ppt/presentation.xml" to "<p:presentation/>"))
        val content = OfficeParser.parseBest(ByteArrayInputStream(bytes))
        val slides = content as OfficeContent.Slides
        assertEquals(1, slides.doc.slides.size)
        assertEquals(listOf("Launch Plan"), slides.doc.slides[0].texts)
    }

    @Test fun parsesRealGeneratedDocx() {
        val stream = javaClass.getResourceAsStream("/sample.docx") ?: throw AssertionError("missing sample.docx fixture")
        val content = OfficeParser.parseBest(stream)
        val word = content as OfficeContent.Word
        assertTrue(word.doc.blocks.any { it.text.contains("FT-Files Office Test") })
        assertTrue(word.doc.blocks.any { it.text.contains("Hello from a real generated docx") })
        assertTrue(word.doc.blocks.any { it.text.contains("Region") && it.text.contains("Sales") })
    }

    @Test fun parsesRealGeneratedXlsx() {
        val stream = javaClass.getResourceAsStream("/sample.xlsx") ?: throw AssertionError("missing sample.xlsx fixture")
        val content = OfficeParser.parseBest(stream)
        val sheet = content as OfficeContent.Sheet
        assertEquals("Data", sheet.doc.sheets[0].name)
        assertEquals(listOf("Name", "Value"), sheet.doc.sheets[0].rows[0])
        assertEquals(listOf("Alpha", "42"), sheet.doc.sheets[0].rows[1])
    }

    @Test fun extensionDetection() {
        assertTrue(OfficeParser.isOfficeExtension("report.docx"))
        assertTrue(OfficeParser.isOfficeExtension("BOOK.XLSX"))
        assertTrue(OfficeParser.isOfficeExtension("deck.odp"))
    }
}
