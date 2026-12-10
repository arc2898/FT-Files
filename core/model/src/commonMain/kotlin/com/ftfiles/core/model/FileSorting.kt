package com.ftfiles.core.model

/** Cross-platform ordering modes used by every FT-Files explorer. */
enum class FileSortMode {
    NAME_ASC,
    NAME_DESC,
    SIZE_ASC,
    SIZE_DESC,
    MODIFIED_ASC,
    MODIFIED_DESC,
    TYPE_ASC,
    TYPE_DESC,
}

/**
 * Sorts file entries consistently across Android and desktop.
 *
 * Directories remain first regardless of direction. Unknown sizes and
 * modification times remain last rather than being treated as zero bytes or
 * the oldest possible timestamp. Ties are resolved by case-insensitive name.
 */
fun sortFileEntries(
    entries: List<FileEntry>,
    mode: FileSortMode,
): List<FileEntry> = entries.sortedWith { left, right ->
    if (left.isDirectory != right.isDirectory) {
        return@sortedWith if (left.isDirectory) -1 else 1
    }

    val primary = when (mode) {
        FileSortMode.NAME_ASC -> compareNames(left.name, right.name)
        FileSortMode.NAME_DESC -> -compareNames(left.name, right.name)
        FileSortMode.SIZE_ASC -> compareNullableLong(left.sizeBytes, right.sizeBytes, descending = false)
        FileSortMode.SIZE_DESC -> compareNullableLong(left.sizeBytes, right.sizeBytes, descending = true)
        FileSortMode.MODIFIED_ASC -> compareNullableLong(left.lastModifiedMillis, right.lastModifiedMillis, descending = false)
        FileSortMode.MODIFIED_DESC -> compareNullableLong(left.lastModifiedMillis, right.lastModifiedMillis, descending = true)
        FileSortMode.TYPE_ASC -> compareNames(typeKey(left), typeKey(right))
        FileSortMode.TYPE_DESC -> -compareNames(typeKey(left), typeKey(right))
    }

    if (primary != 0) primary else compareNames(left.name, right.name)
}

private fun typeKey(entry: FileEntry): String =
    entry.extension.ifEmpty { entry.name }.lowercase()

private fun compareNames(left: String, right: String): Int =
    left.lowercase().compareTo(right.lowercase())

private fun compareNullableLong(
    left: Long?,
    right: Long?,
    descending: Boolean,
): Int {
    if (left == null && right == null) return 0
    if (left == null) return 1
    if (right == null) return -1
    val result = left.compareTo(right)
    return if (descending) -result else result
}
