package com.ftfiles.app.ui.common

import com.ftfiles.app.data.AppGraph
import com.ftfiles.core.model.FileEntry
import com.ftfiles.engines.archive.ZipArchiveEngine
import com.ftfiles.storage.StorageProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shared multi-select compression for Library + Category. Real provider bytes only; nothing fabricated. */
suspend fun compressSelectedEntries(graph: AppGraph, entries: List<FileEntry>, title: String): String =
    withContext(Dispatchers.IO) {
        if (entries.isEmpty()) throw IllegalStateException("No items selected to compress.")
        val tempRoot = File(graph.context.cacheDir, "library_compress")
        if (!tempRoot.isDirectory && !tempRoot.mkdirs()) throw IllegalStateException("Cannot create compression cache directory.")
        val stamp = System.currentTimeMillis()
        val staging = uniqueFileIn(tempRoot, "stage_$stamp")
        if (!staging.mkdirs()) throw IllegalStateException("Cannot create compression staging directory.")
        val localZip = uniqueFileIn(tempRoot, "out_$stamp.zip")
        try {
            val staged = mutableListOf<File>()
            entries.forEachIndexed { index, entry ->
                val provider = graph.providerFor(entry.providerId)
                val safeName = safeFileName(entry.name).ifBlank { "item$index" }
                val target = uniqueFileIn(staging, safeName)
                stageProviderEntry(provider, entry, target, depth = 0)
                if (target.exists()) staged += target
            }
            if (staged.isEmpty()) throw IllegalStateException("No readable files or folders selected to compress.")

            val requestedName = when {
                entries.size != 1 -> "Archive.zip"
                else -> entries.first().name + ".zip"
            }
            val safeZipName = safeFileName(requestedName).ifBlank { "Archive.zip" }.let { name ->
                if (name.endsWith(".zip", ignoreCase = true)) name else "$name.zip"
            }
            val archiveReport = ZipArchiveEngine.compressToZip(staged, localZip)
            if (archiveReport.entriesExtracted == 0) {
                throw IllegalStateException("No readable files found inside the selected item(s); empty folders cannot be compressed.")
            }

            val downloads = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
            val destDir = if (downloads.exists() && downloads.canWrite()) downloads else tempRoot
            val destFile = uniqueFileIn(destDir, safeZipName)
            if (!destFile.createNewFile()) throw IllegalStateException("Output already exists: ${destFile.name}")
            try {
                localZip.inputStream().use { input -> destFile.outputStream().use { out -> input.copyTo(out, bufferSize = 64 * 1024) } }
            } catch (e: Exception) {
                destFile.delete()
                throw e
            }
            "Created ${destFile.name} in ${destDir.absolutePath}"
        } finally {
            staging.deleteRecursively()
            localZip.delete()
        }
    }

suspend fun stageProviderEntry(provider: StorageProvider, entry: FileEntry, target: File, depth: Int) {
    if (depth > 32) throw IllegalStateException("Folder nesting too deep while reading ${entry.name}")
    if (entry.isDirectory) {
        if (!target.isDirectory && !target.mkdirs()) throw IllegalStateException("Cannot create staging folder for ${entry.name}")
        val childrenResult = provider.listChildren(entry.locator)
        val children = childrenResult.valueOrNull()
            ?: throw IllegalStateException("Cannot read folder ${entry.name}: ${childrenResult.errorOrNull()?.message ?: "unknown error"}")
        children.forEach { child ->
            val childName = safeFileName(child.name).ifBlank { "item" }
            val childTarget = uniqueFileIn(target, childName)
            stageProviderEntry(provider, child, childTarget, depth + 1)
        }
    } else {
        val parent = target.parentFile
        if (parent != null && !parent.isDirectory && !parent.mkdirs()) {
            throw IllegalStateException("Cannot create staging folder for ${entry.name}")
        }
        if (target.exists()) throw IllegalStateException("Staging target already exists for ${entry.name}")
        val readResult = provider.openRead(entry.locator)
        val input = readResult.valueOrNull()
            ?: throw IllegalStateException("Cannot read ${entry.name}: ${readResult.errorOrNull()?.message ?: "unknown error"}")
        if (!target.createNewFile()) throw IllegalStateException("Cannot create staging file for ${entry.name}")
        try {
            input.use { stream -> target.outputStream().use { out -> stream.copyTo(out, bufferSize = 64 * 1024) } }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }
}

private fun safeFileName(raw: String): String {
    val cleaned = raw
        .replace('/', '_')
        .replace('\\', '_')
        .replace('\u0000', '_')
        .ifBlank { "item" }
    return if (cleaned == "." || cleaned == "..") "item" else cleaned
}

private fun uniqueFileIn(dir: File, name: String): File {
    val original = name.ifBlank { "item" }
    var candidate = File(dir, original)
    var suffix = 2
    val base = original.substringBeforeLast('.')
    val ext = original.substringAfterLast('.', "")
    while (candidate.exists()) {
        candidate = if (ext.isBlank() || base == original) {
            File(dir, "$original ($suffix)")
        } else {
            File(dir, "$base ($suffix).$ext")
        }
        suffix++
    }
    return candidate
}
