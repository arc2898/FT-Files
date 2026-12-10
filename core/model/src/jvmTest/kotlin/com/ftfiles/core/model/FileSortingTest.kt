package com.ftfiles.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class FileSortingTest {
    private fun file(
        name: String,
        size: Long? = null,
        modified: Long? = null,
        directory: Boolean = false,
    ) = FileEntry(
        name = name,
        locator = "/$name",
        isDirectory = directory,
        providerId = Providers.FILE,
        sizeBytes = size,
        lastModifiedMillis = modified,
    )

    private fun names(entries: List<FileEntry>) = entries.map { it.name }

    @Test
    fun directoriesRemainFirstEvenForDescendingSort() {
        val entries = listOf(
            file("zeta.txt", directory = false),
            file("alpha", directory = true),
            file("beta.txt", directory = false),
            file("zulu", directory = true),
        )

        assertEquals(
            listOf("zulu", "alpha", "zeta.txt", "beta.txt"),
            names(sortFileEntries(entries, FileSortMode.NAME_DESC)),
        )
    }

    @Test
    fun unknownSizesStayLastInBothDirections() {
        val entries = listOf(
            file("unknown.bin"),
            file("small.bin", size = 10),
            file("large.bin", size = 100),
        )

        assertEquals(
            listOf("small.bin", "large.bin", "unknown.bin"),
            names(sortFileEntries(entries, FileSortMode.SIZE_ASC)),
        )
        assertEquals(
            listOf("large.bin", "small.bin", "unknown.bin"),
            names(sortFileEntries(entries, FileSortMode.SIZE_DESC)),
        )
    }

    @Test
    fun unknownModificationTimesStayLastInBothDirections() {
        val entries = listOf(
            file("unknown.txt"),
            file("old.txt", modified = 100),
            file("new.txt", modified = 200),
        )

        assertEquals(
            listOf("old.txt", "new.txt", "unknown.txt"),
            names(sortFileEntries(entries, FileSortMode.MODIFIED_ASC)),
        )
        assertEquals(
            listOf("new.txt", "old.txt", "unknown.txt"),
            names(sortFileEntries(entries, FileSortMode.MODIFIED_DESC)),
        )
    }

    @Test
    fun typeSortUsesExtensionAndThenName() {
        val entries = listOf(
            file("zebra.txt"),
            file("picture.png"),
            file("archive.zip"),
            file("apple.txt"),
        )

        assertEquals(
            listOf("picture.png", "archive.zip", "apple.txt", "zebra.txt"),
            names(sortFileEntries(entries, FileSortMode.TYPE_ASC)),
        )
    }
}
