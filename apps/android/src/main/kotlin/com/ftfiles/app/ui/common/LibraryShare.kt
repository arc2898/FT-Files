package com.ftfiles.app.ui.common

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.ftfiles.app.data.AppGraph
import com.ftfiles.core.model.FileEntry
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Share real provider content. Folders are expanded to contained files; empty folders are reported, never silently dropped. */
suspend fun shareSelectedEntries(
    context: Context,
    graph: AppGraph,
    entries: List<FileEntry>,
    title: String,
    onError: (String) -> Unit,
) {
    if (entries.isEmpty()) {
        onError("No items selected to share.")
        return
    }

    val staging = File(context.cacheDir, "share_stage_${System.currentTimeMillis()}")
    if (!staging.mkdirs() && !staging.isDirectory) {
        onError("Cannot create share staging directory.")
        return
    }
    try {
        val result = withContext(Dispatchers.IO) { stageShareUris(context, graph, entries, staging) }
        if (result.uris.isEmpty()) {
            val detail = if (result.skippedEmptyFolders.isNotEmpty()) ": ${result.skippedEmptyFolders.joinToString(", ")}" else ""
            onError("Nothing shareable was found$detail.")
            staging.deleteRecursively()
            return
        }

        if (result.skippedEmptyFolders.isNotEmpty()) {
            onError("Skipped empty folder(s): ${result.skippedEmptyFolders.joinToString(", ")}. Sharing ${result.uris.size} file(s).")
        }

        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(result.uris))
            putExtra(Intent.EXTRA_SUBJECT, title)
            val clip = ClipData.newRawUri("Shared files", result.uris.first())
            result.uris.drop(1).forEach { uri -> clip.addItem(ClipData.Item(uri)) }
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        withContext(Dispatchers.Main) {
            val chooser = Intent.createChooser(intent, "Share ${entries.size} item(s)").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
        }
        // Receiving apps read asynchronously; leave staged cache files in place. Android can trim app cache later.
    } catch (e: CancellationException) {
        staging.deleteRecursively()
        throw e
    } catch (_: ActivityNotFoundException) {
        staging.deleteRecursively()
        onError("No app available to share these items.")
    } catch (e: Exception) {
        staging.deleteRecursively()
        onError("Share failed: ${e.message ?: e.javaClass.simpleName}")
    }
}

private suspend fun stageShareUris(
    context: Context,
    graph: AppGraph,
    entries: List<FileEntry>,
    staging: File,
): ShareUris {
    val uris = mutableListOf<Uri>()
    val skippedEmptyFolders = mutableListOf<String>()
    entries.forEachIndexed { index, entry ->
        val provider = graph.providerFor(entry.providerId)
        val safeName = entry.name
            .replace('/', '_')
            .replace('\\', '_')
            .replace('\u0000', '_')
            .ifBlank { "item$index" }
            .let { if (it == "." || it == "..") "item$index" else it }
        var candidate = File(staging, safeName)
        var suffix = 2
        while (candidate.exists()) {
            candidate = File(staging, "$safeName-$suffix")
            suffix++
        }
        stageProviderEntry(provider, entry, candidate, depth = 0)
        if (entry.isDirectory) {
            val files = candidate.walkTopDown().filter { it.isFile }.toList()
            val directories = candidate.walkTopDown().filter { it.isDirectory }.toList()
            if (files.isEmpty()) {
                skippedEmptyFolders += entry.name
            } else {
                val emptyNested = directories.filterNot { dir ->
                    dir.walkTopDown().any { it.isFile }
                }.filter { it != candidate }
                skippedEmptyFolders += emptyNested.map { dir ->
                    val relative = dir.relativeTo(candidate).path.ifBlank { dir.name }
                    "${entry.name}/$relative"
                }
            }
            files.forEach { file ->
                uris += FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            }
        } else {
            uris += FileProvider.getUriForFile(context, context.packageName + ".fileprovider", candidate)
        }
    }
    return ShareUris(uris, skippedEmptyFolders)
}

private data class ShareUris(val uris: List<Uri>, val skippedEmptyFolders: List<String>)
