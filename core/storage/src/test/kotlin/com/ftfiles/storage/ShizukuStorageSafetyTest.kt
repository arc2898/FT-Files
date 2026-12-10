package com.ftfiles.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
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
    fun blocksRecursiveDeletionOfCriticalRoots() {
        listOf("/", "/system", "/vendor", "/product", "/data", "/storage", "/apex").forEach { path ->
            assertThrows(IllegalArgumentException::class.java) {
                validateShizukuDeletePath(path)
            }
        }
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
