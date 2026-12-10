package com.ftfiles.engines.archive

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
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
class ArchiveConflictException(message: String) : Exception(message)
class InvalidArchiveException(message: String) : Exception(message)

/**
 * Streaming ZIP engine.
 *
 * Listing and extraction both enforce entry-count and actual expanded-byte
 * limits. Extraction first writes into a private staging directory, refuses
 * to overwrite existing destination files, and commits only after the entire
 * archive has been read and validated. Failed extraction rolls back committed
 * files and directories created by this operation.
 */
object ZipArchiveEngine {

    private const val BUFFER_SIZE = 64 * 1024
    private const val STAGING_PREFIX = ".ftfiles-extract-"

    /** Lists entries by streaming and draining every file entry. */
    fun listEntries(input: InputStream, limits: ArchiveLimits = ArchiveLimits()): List<ArchiveEntryInfo> {
        validateLimits(limits)
        val results = mutableListOf<ArchiveEntryInfo>()
        val buffer = ByteArray(BUFFER_SIZE)
        var totalBytes = 0L
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (results.size >= limits.maxEntries) {
                    throw ArchiveLimitException("Archive exceeds ${limits.maxEntries} entries")
                }
                var counted = 0L
                if (entry.isDirectory) {
                    if (zip.read() >= 0) {
                        throw InvalidArchiveException("Directory entry contains file data: ${entry.name}")
                    }
                } else {
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        if (read.toLong() > limits.maxTotalUncompressedBytes - totalBytes) {
                            throw ArchiveLimitException(
                                "Archive expands beyond ${limits.maxTotalUncompressedBytes} bytes; aborted",
                            )
                        }
                        counted += read
                        totalBytes += read
                    }
                }
                results += ArchiveEntryInfo(
                    name = entry.name,
                    isDirectory = entry.isDirectory,
                    compressedSize = entry.compressedSize,
                    uncompressedSize = counted,
                    crc = entry.crc,
                )
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return results
    }

    /**
     * Resolves [entryName] inside [destination] or throws [ArchiveSecurityException].
     * ZIP paths use '/'. Backslashes, dot segments and absolute/drive paths are
     * rejected rather than interpreted differently by Windows and POSIX hosts.
     */
    fun resolveInside(destination: File, entryName: String): File {
        validateEntryName(entryName)
        val destCanonical = destination.canonicalFile
        var current = destCanonical
        val ignoreCase = File.separatorChar == '\\'
        for (segment in entryName.split('/')) {
            current = File(current, segment)
            val absolutePath = current.absoluteFile.path
            val canonicalPath = current.canonicalFile.path
            if (!canonicalPath.equals(absolutePath, ignoreCase = ignoreCase)) {
                throw ArchiveSecurityException("Symbolic-link or aliased path component rejected: $entryName")
            }
        }
        val target = current.canonicalFile
        val inside = target.path == destCanonical.path ||
            target.path.startsWith(destCanonical.path + File.separator, ignoreCase = ignoreCase)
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
        validateLimits(limits)
        val destinationExisted = destination.exists()
        if (destinationExisted && !destination.isDirectory) {
            throw InvalidArchiveException("Extraction destination is not a directory")
        }
        if (!destinationExisted && !destination.mkdirs()) {
            throw InvalidArchiveException("Cannot create destination directory")
        }

        val staging = File(destination, STAGING_PREFIX + UUID.randomUUID())
        if (!staging.mkdir()) {
            if (!destinationExisted) destination.delete()
            throw InvalidArchiveException("Cannot create private extraction staging directory")
        }

        val stagedFiles = mutableListOf<Pair<String, File>>()
        val stagedDirectories = linkedSetOf<String>()
        val seenEntries = mutableSetOf<String>()
        var entryCount = 0
        var totalBytes = 0L
        val buffer = ByteArray(BUFFER_SIZE)
        val committedFiles = mutableListOf<File>()
        val createdDirectories = mutableListOf<File>()

        try {
            ZipInputStream(input).use { zip ->
                var entry: ZipEntry? = zip.nextEntry
                while (entry != null) {
                    entryCount++
                    if (entryCount > limits.maxEntries) {
                        throw ArchiveLimitException("Archive exceeds ${limits.maxEntries} entries")
                    }

                    val isDirectory = entry.isDirectory || entry.name.endsWith("/")
                    val name = if (isDirectory) entry.name.removeSuffix("/") else entry.name
                    validateEntryName(name)
                    if (name.substringBefore('/').startsWith(STAGING_PREFIX)) {
                        throw ArchiveSecurityException("Reserved extraction staging path rejected")
                    }
                    val entryKey = name.lowercase()
                    if (!seenEntries.add(entryKey)) {
                        throw ArchiveConflictException("Archive contains a duplicate path: $name")
                    }

                    val stagedTarget = resolveInside(staging, name)
                    if (isDirectory) {
                        if (zip.read() >= 0) {
                            throw InvalidArchiveException("Directory entry contains file data: $name")
                        }
                        if (stagedTarget.exists()) {
                            throw ArchiveConflictException("Archive contains a conflicting directory path: $name")
                        }
                        if (!stagedTarget.mkdirs()) {
                            throw InvalidArchiveException("Cannot create staged directory: $name")
                        }
                        stagedDirectories += name
                    } else {
                        val parent = stagedTarget.parentFile
                            ?: throw InvalidArchiveException("Invalid archive file path: $name")
                        if (!parent.exists() && !parent.mkdirs()) {
                            throw InvalidArchiveException("Cannot create staged parent directory for: $name")
                        }
                        if (!stagedTarget.createNewFile()) {
                            throw ArchiveConflictException("Archive contains a conflicting file path: $name")
                        }
                        FileOutputStream(stagedTarget).use { output ->
                            while (true) {
                                val read = zip.read(buffer)
                                if (read < 0) break
                                if (read == 0) continue
                                if (read.toLong() > limits.maxTotalUncompressedBytes - totalBytes) {
                                    throw ArchiveLimitException(
                                        "Archive expands beyond ${limits.maxTotalUncompressedBytes} bytes; aborted",
                                    )
                                }
                                totalBytes += read
                                output.write(buffer, 0, read)
                            }
                        }
                        stagedFiles += name to stagedTarget
                    }

                    onProgress(entryCount, entry.name)
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }

            // Reject file/directory prefix collisions before touching the destination.
            val stagedFileKeys = stagedFiles.map { it.first.lowercase() }.toSet()
            stagedFiles.forEach { (name, _) ->
                val normalized = name.lowercase()
                if (stagedDirectories.any { dir ->
                    val directoryKey = dir.lowercase()
                    normalized == directoryKey || normalized.startsWith("$directoryKey/")
                }) {
                    throw ArchiveConflictException("Archive file conflicts with a directory: $name")
                }
                if (stagedFileKeys.any { other ->
                    other != normalized && other.startsWith("$normalized/")
                }) {
                    throw ArchiveConflictException("Archive file is also used as a parent directory: $name")
                }
            }

            val destinationDirectories = linkedSetOf<String>()
            stagedDirectories.forEach { destinationDirectories += it }
            stagedFiles.forEach { (name, _) ->
                var parent = name.substringBeforeLast('/', "")
                while (parent.isNotEmpty()) {
                    destinationDirectories += parent
                    parent = parent.substringBeforeLast('/', "")
                }
            }

            val resolvedDirectories = destinationDirectories
                .map { it to resolveInside(destination, it) }
                .sortedBy { it.first.count { c -> c == '/' } }

            // Preflight every path, so an existing user file is never truncated.
            resolvedDirectories.forEach { (name, target) ->
                if (target.exists() && !target.isDirectory) {
                    throw ArchiveConflictException("Destination path is a file, not a directory: $name")
                }
            }
            stagedFiles.forEach { (name, _) ->
                val target = resolveInside(destination, name)
                if (target.exists()) {
                    throw ArchiveConflictException("Destination file already exists; refusing to overwrite: $name")
                }
            }

            resolvedDirectories.forEach { (_, target) ->
                if (!target.exists()) {
                    if (!target.mkdir()) {
                        throw InvalidArchiveException("Cannot create destination directory: ${target.path}")
                    }
                    createdDirectories += target
                }
            }

            stagedFiles.forEach { (name, stagedFile) ->
                val target = resolveInside(destination, name)
                if (target.exists()) {
                    throw ArchiveConflictException("Destination file appeared during extraction: $name")
                }
                if (!stagedFile.renameTo(target)) {
                    throw InvalidArchiveException("Cannot commit extracted file: $name")
                }
                committedFiles += target
            }

            return ExtractReport(
                entriesExtracted = stagedFiles.size,
                totalBytesWritten = totalBytes,
                directoriesCreated = createdDirectories.size,
            )
        } catch (failure: Throwable) {
            committedFiles.asReversed().forEach { file ->
                runCatching { file.delete() }
            }
            createdDirectories.asReversed().forEach { directory ->
                runCatching { directory.delete() }
            }
            if (failure is Exception) throw failure
            throw failure
        } finally {
            staging.deleteRecursively()
            if (!destinationExisted && destination.listFiles()?.isEmpty() == true) {
                destination.delete()
            }
        }
    }

    private fun validateLimits(limits: ArchiveLimits) {
        if (limits.maxEntries <= 0 || limits.maxTotalUncompressedBytes < 0) {
            throw IllegalArgumentException("Archive limits must be positive")
        }
    }

    private fun validateEntryName(entryName: String) {
        if (entryName.isBlank()) throw ArchiveSecurityException("Empty entry name")
        if (entryName.contains('\\') || entryName.contains('\u0000')) {
            throw ArchiveSecurityException("Invalid path separator or NUL in archive entry: $entryName")
        }
        if (entryName.startsWith("/") || entryName.startsWith("\\")) {
            throw ArchiveSecurityException("Absolute entry path rejected: $entryName")
        }
        if (entryName.length >= 2 && entryName[1] == ':') {
            throw ArchiveSecurityException("Drive-qualified entry path rejected: $entryName")
        }
        if (entryName.split('/').any { it.isEmpty() || it == "." || it == ".." }) {
            throw ArchiveSecurityException("Dot or empty path segment rejected: $entryName")
        }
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
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read > 0) {
                            zip.write(buffer, 0, read)
                            totalBytes += read
                        }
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
