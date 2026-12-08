package com.ftfiles.engines.archive

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ArchiveEntryInfo(
    val name: String,
    val isDirectory: Boolean,
    /** -1 when the archive stores sizes in a data descriptor (streaming ZIPs). */
    val compressedSize: Long,
    val uncompressedSize: Long,
    val crc: Long,
)

data class ExtractReport(
    val entriesExtracted: Int,
    val totalBytesWritten: Long,
    val directoriesCreated: Int,
)

data class ArchiveLimits(
    val maxEntries: Int = 10_000,
    val maxTotalUncompressedBytes: Long = 2L * 1024 * 1024 * 1024,
)

class ArchiveSecurityException(message: String) : Exception(message)
class ArchiveLimitException(message: String) : Exception(message)
class InvalidArchiveException(message: String) : Exception(message)

/**
 * Streaming ZIP engine (Milestone 6 foundation).
 *
 * Security posture (spec §16.4): entry names are validated against path
 * traversal ("zip slip"), absolute paths are rejected, entry counts and total
 * uncompressed size are bounded, and data is streamed in fixed buffers —
 * archives are never trusted or loaded whole into memory.
 */
object ZipArchiveEngine {

    private const val BUFFER_SIZE = 64 * 1024

    /**
     * Lists entries by streaming through the archive. Streaming ZIPs store
     * sizes in a trailing data descriptor, so each entry is drained (counted,
     * not retained) before its metadata is trustworthy.
     */
    fun listEntries(input: InputStream, limits: ArchiveLimits = ArchiveLimits()): List<ArchiveEntryInfo> {
        val results = mutableListOf<ArchiveEntryInfo>()
        val buffer = ByteArray(BUFFER_SIZE)
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (results.size >= limits.maxEntries) {
                    throw ArchiveLimitException("Archive exceeds ${limits.maxEntries} entries")
                }
                var counted = 0L
                if (!entry.isDirectory) {
                    var read: Int
                    while (zip.read(buffer).also { read = it } != -1) {
                        counted += read
                    }
                }
                results += ArchiveEntryInfo(
                    name = entry.name,
                    isDirectory = entry.isDirectory,
                    compressedSize = entry.compressedSize,
                    uncompressedSize = if (entry.size >= 0) entry.size else counted,
                    crc = entry.crc,
                )
                entry = zip.nextEntry
            }
        }
        return results
    }

    /**
     * Resolves [entryName] inside [destination] or throws [ArchiveSecurityException].
     * Exposed for reuse/testing; extraction always goes through this check.
     */
    fun resolveInside(destination: File, entryName: String): File {
        if (entryName.isBlank()) throw ArchiveSecurityException("Empty entry name")
        if (entryName.startsWith("/") || entryName.startsWith("\\")) {
            throw ArchiveSecurityException("Absolute entry path rejected: $entryName")
        }
        if (entryName.length >= 2 && entryName[1] == ':') {
            throw ArchiveSecurityException("Drive-qualified entry path rejected: $entryName")
        }
        val destCanonical = destination.canonicalFile
        val target = File(destCanonical, entryName).canonicalFile
        val inside = target.path == destCanonical.path ||
            target.path.startsWith(destCanonical.path + File.separator)
        if (!inside) {
            throw ArchiveSecurityException("Entry escapes destination (zip slip): $entryName")
        }
        return target
    }

    fun extractToDirectory(
        input: InputStream,
        destination: File,
        limits: ArchiveLimits = ArchiveLimits(),
        onProgress: (entriesDone: Int, currentEntry: String) -> Unit = { _, _ -> },
    ): ExtractReport {
        if (!destination.exists() && !destination.mkdirs()) {
            throw InvalidArchiveException("Cannot create destination directory")
        }
        var entryCount = 0
        var extracted = 0
        var directories = 0
        var totalBytes = 0L
        val buffer = ByteArray(BUFFER_SIZE)
        ZipInputStream(input).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > limits.maxEntries) {
                    throw ArchiveLimitException("Archive exceeds ${limits.maxEntries} entries")
                }
                val target = resolveInside(destination, entry.name)
                if (entry.isDirectory) {
                    if (!target.exists()) {
                        target.mkdirs()
                        directories++
                    }
                } else {
                    target.parentFile?.mkdirs()
                    FileOutputStream(target).use { out ->
                        var read: Int
                        while (zip.read(buffer).also { read = it } != -1) {
                            totalBytes += read
                            if (totalBytes > limits.maxTotalUncompressedBytes) {
                                throw ArchiveLimitException(
                                    "Archive expands beyond ${limits.maxTotalUncompressedBytes} bytes; aborted",
                                )
                            }
                            out.write(buffer, 0, read)
                        }
                    }
                    extracted++
                }
                onProgress(entryCount, entry.name)
                entry = zip.nextEntry
            }
        }
        return ExtractReport(
            entriesExtracted = extracted,
            totalBytesWritten = totalBytes,
            directoriesCreated = directories,
        )
    }

    /**
     * Compresses [sources] into a new ZIP at [output].
     * Directory sources are added recursively with paths relative to the source root,
     * mirroring common archive tools. Existing [output] is overwritten by the caller contract.
     */
    fun compressToZip(
        sources: List<File>,
        output: File,
        onProgress: (entriesDone: Int, totalEntries: Int, currentName: String) -> Unit = { _, _, _ -> },
    ): ExtractReport {
        val planned = mutableListOf<Pair<File, String>>()
        sources.forEach { source ->
            if (!source.exists()) throw InvalidArchiveException("Source missing: ${source.path}")
            if (source.isDirectory) {
                source.walkTopDown().forEach { file ->
                    if (file.isFile) {
                        val relative = file.relativeTo(source).path.replace(File.separator, "/")
                        planned += file to "${source.name}/$relative"
                    }
                }
            } else {
                planned += source to source.name
            }
        }
        output.parentFile?.mkdirs()
        var totalBytes = 0L
        val buffer = ByteArray(BUFFER_SIZE)
        ZipOutputStream(FileOutputStream(output)).use { zip ->
            zip.setLevel(6)
            planned.forEachIndexed { index, (file, entryName) ->
                zip.putNextEntry(ZipEntry(entryName))
                FileInputStream(file).use { input ->
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        zip.write(buffer, 0, read)
                        totalBytes += read
                    }
                }
                zip.closeEntry()
                onProgress(index + 1, planned.size, entryName)
            }
        }
        return ExtractReport(
            entriesExtracted = planned.size,
            totalBytesWritten = totalBytes,
            directoriesCreated = 0,
        )
    }

    /** Convenience for callers holding a real file (file provider entries). */
    fun listEntries(file: File): List<ArchiveEntryInfo> =
        FileInputStream(file).use { listEntries(it) }
}
