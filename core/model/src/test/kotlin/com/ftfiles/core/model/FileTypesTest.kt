package com.ftfiles.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileTypesTest {
    @Test fun categorizesByExtension() {
        assertEquals(FileCategory.IMAGES, FileTypes.categoryFor("photo.JPG"))
        assertEquals(FileCategory.VIDEOS, FileTypes.categoryFor("clip.mkv"))
        assertEquals(FileCategory.AUDIO, FileTypes.categoryFor("song.mp3"))
        assertEquals(FileCategory.DOCUMENTS, FileTypes.categoryFor("report.pdf"))
        assertEquals(FileCategory.ARCHIVES, FileTypes.categoryFor("backup.7z"))
        assertEquals(FileCategory.APK, FileTypes.categoryFor("app.apk"))
        assertEquals(FileCategory.OTHER, FileTypes.categoryFor("data.bin"))
    }

    @Test fun categorizesByMimeWhenExtensionAmbiguous() {
        assertEquals(FileCategory.IMAGES, FileTypes.categoryFor("blob", "image/png"))
        assertEquals(FileCategory.DOCUMENTS, FileTypes.categoryFor("blob", "application/pdf"))
    }

    @Test fun unknownExtensionHasNoMimeGuess() {
        assertNull(FileTypes.mimeForExtension("qqq"))
        assertEquals("application/pdf", FileTypes.mimeForExtension("pdf"))
    }

    @Test fun sizeFormatting() {
        assertEquals("512 B", SizeFormat.format(512))
        assertEquals("1.0 KiB", SizeFormat.format(1024))
        assertTrue(SizeFormat.format(1536).startsWith("1.5"))
        assertEquals("Unknown", SizeFormat.format(null))
    }
}
