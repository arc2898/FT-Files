package com.ftfiles.app.ui.common

import android.content.Context
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileTypes

/**
 * Single decision point for "open this file": images and PDFs open in FT-Files'
 * internal viewers; everything else goes to the best installed system app
 * through the intent system. History is recorded only after a real launch.
 */
object EntryOpener {

    fun open(
        context: Context,
        entry: FileEntry,
        rootLocator: String?,
        onError: (String) -> Unit,
        onRecord: (FileEntry) -> Unit,
        onOpenImage: (FileEntry) -> Unit,
        onOpenPdf: (FileEntry) -> Unit,
        onOpenVideo: ((FileEntry) -> Unit)? = null,
        onOpenOffice: ((FileEntry) -> Unit)? = null,
        onOpenAudio: ((FileEntry) -> Unit)? = null,
    ): Boolean {
        if (entry.isDirectory) return false
        return when {
            FileTypes.categoryFor(entry.name, entry.mimeType) == com.ftfiles.core.model.FileCategory.AUDIO && onOpenAudio != null -> {
                onOpenAudio(entry)
                onRecord(entry)
                true
            }
            com.ftfiles.engines.office.OfficeParser.isOfficeExtension(entry.name) && onOpenOffice != null -> {
                onOpenOffice(entry)
                onRecord(entry)
                true
            }
            FileTypes.isVideo(entry.name, entry.mimeType) && onOpenVideo != null -> {
                onOpenVideo(entry)
                onRecord(entry)
                true
            }
            FileTypes.isImage(entry.name, entry.mimeType) -> {
                onOpenImage(entry)
                onRecord(entry)
                true
            }
            FileTypes.isPdf(entry.name, entry.mimeType) -> {
                onOpenPdf(entry)
                onRecord(entry)
                true
            }
            else -> {
                val launched = FileIntents.open(context, entry, rootLocator, onError)
                if (launched) onRecord(entry)
                launched
            }
        }
    }
}
