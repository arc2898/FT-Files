package com.ftfiles.engines.archive

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ZipArchiveEngineTest {

    private fun makeZip(entries: Map<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test fun listsEntries() {
        val bytes = makeZip(mapOf("a.txt" to "hello", "dir/b.txt" to "world"))
        val listed = ZipArchiveEngine.listEntries(ByteArrayInputStream(bytes))
        assertEquals(2, listed.size)
        assertEquals("a.txt", listed[0].name)
        assertEquals(5L, listed[0].uncompressedSize)
    }

    @Test fun extractsSafely() {
        val bytes = makeZip(mapOf("a.txt" to "hello", "dir/b.txt" to "world!"))
        val dest = java.nio.file.Files.createTempDirectory("ft_extract_test").toFile()
        try {
            val report = ZipArchiveEngine.extractToDirectory(ByteArrayInputStream(bytes), dest)
            assertEquals(2, report.entriesExtracted)
            assertEquals("hello", File(dest, "a.txt").readText())
            assertEquals("world!", File(dest, "dir/b.txt").readText())
        } finally {
            dest.deleteRecursively()
        }
    }

    @Test fun rejectsZipSlip() {
        val dest = java.nio.file.Files.createTempDirectory("ft_slip_test").toFile()
        try {
            assertThrows(ArchiveSecurityException::class.java) {
                ZipArchiveEngine.resolveInside(dest, "../evil.txt")
            }
            assertThrows(ArchiveSecurityException::class.java) {
                ZipArchiveEngine.resolveInside(dest, "/abs.txt")
            }
            assertFalse(File(dest.parentFile, "evil.txt").exists())
        } finally {
            dest.deleteRecursively()
        }
    }

    @Test fun compressRoundTrips() {
        val dir = java.nio.file.Files.createTempDirectory("ft_zip_roundtrip").toFile()
        try {
            val source = File(dir, "notes.txt")
            source.writeText("roundtrip content")
            val zipFile = File(dir, "out.zip")
            val report = ZipArchiveEngine.compressToZip(listOf(source), zipFile)
            assertEquals(1, report.entriesExtracted)
            val listed = ZipArchiveEngine.listEntries(zipFile)
            assertEquals(listOf("notes.txt"), listed.map { it.name })
        } finally {
            dir.deleteRecursively()
        }
    }
}
