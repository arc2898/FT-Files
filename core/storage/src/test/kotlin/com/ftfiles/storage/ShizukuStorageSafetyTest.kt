package com.ftfiles.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuStorageSafetyTest {
    @Test
    fun parsesBatchedStatRecordsWithoutStartingProcesses() {
        val entry = parseShizukuStatRecord(
            "/storage/emulated/0/Android/data/com.example",
            "/storage/emulated/0/Android/data",
            "directory|4096|1700000000",
        )
        assertEquals("com.example", entry.name)
        assertEquals(true, entry.isDirectory)
        assertNull(entry.sizeBytes)
        assertEquals(1_700_000_000_000L, entry.lastModifiedMillis)
    }

    @Test
    fun saturatesMalformedLargeModificationTimestamps() {
        val entry = parseShizukuStatRecord("/tmp/file.bin", "/tmp", "regular file|9|9223372036854775807")
        assertEquals(Long.MAX_VALUE, entry.lastModifiedMillis)
    }

    @Test
    fun rejectsMalformedStatRecords() {
        assertThrows(StorageException::class.java) {
            parseShizukuStatRecord("/tmp/file.bin", "/tmp", "regular file|9")
        }
        assertThrows(StorageException::class.java) {
            parseShizukuStatRecord("/tmp/file.bin", "/tmp", "regular file|not-a-size|10")
        }
    }

    @Test
    fun blocksRecursiveDeletionOfCriticalRootsAndSubtrees() {
        listOf(
            "/", "/system", "/system/bin/sh", "/vendor", "/product", "/data",
            "/data/user/0/com.example", "/data/user_de/0/com.example",
            "/data/app/com.example/base.apk", "/data/system", "/metadata", "/apex", "/storage",
        ).forEach { path ->
            assertThrows(IllegalArgumentException::class.java) {
                validateShizukuDeletePath(path)
            }
        }
        // Mount roots are protected, but user-managed folders beneath them are allowed.
        listOf("/storage/emulated", "/storage/emulated/0", "/storage/self/primary", "/storage/ABCD-1234").forEach { path ->
            assertThrows(IllegalArgumentException::class.java) {
                validateShizukuDeletePath(path)
            }
        }
        validateShizukuDeletePath("/storage/emulated/0/Download/old.zip")
        validateShizukuDeletePath("/storage/emulated/0/Android/data/com.example/cache")
    }

    @Test
    fun blocksCopyingDirectoriesIntoTheirOwnDescendants() {
        assertTrue(isShizukuDirectoryDescendant("/storage/emulated/0/Docs", "/storage/emulated/0/Docs/sub"))
        assertTrue(isShizukuDirectoryDescendant("/storage/emulated/0/Docs", "/storage/emulated/0/Docs"))
        assertTrue(isShizukuDirectoryDescendant("/", "/storage/emulated/0/Docs"))
        assertEquals(false, isShizukuDirectoryDescendant("/storage/emulated/0/Docs", "/storage/emulated/0/Docs-old"))
        assertEquals(false, isShizukuDirectoryDescendant("/storage/emulated/0/Docs", "/storage/emulated/0/Pictures"))
    }

    @Test
    fun allowsSpecificUserFilesButRejectsTraversal() {
        validateShizukuDeletePath("/storage/emulated/0/Android/data/com.example/cache")
        assertThrows(IllegalArgumentException::class.java) {
            validateShizukuDeletePath("/storage/emulated/0/../../data")
        }
        assertThrows(IllegalArgumentException::class.java) {
            validateShizukuDeletePath("relative/path")
        }
    }
}
