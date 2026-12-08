package com.ftfiles.storage

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.ftfiles.core.model.FileCategory
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.Providers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Real media indexing through Android's MediaStore provider.
 * Counts and listings come from the provider — nothing is scanned or invented here.
 * When the caller lacks media permission the provider returns no rows (or throws
 * SecurityException on some builds); both surface as an empty/permission state.
 */
object MediaStoreCatalog {

    private data class QuerySpec(val uri: Uri, val selection: String?, val args: Array<String>?)

    private fun specFor(category: FileCategory): QuerySpec? = when (category) {
        FileCategory.IMAGES -> QuerySpec(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null, null)
        FileCategory.VIDEOS -> QuerySpec(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, null, null)
        FileCategory.AUDIO -> QuerySpec(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, null, null)
        FileCategory.DOCUMENTS -> QuerySpec(
            MediaStore.Files.getContentUri("external"),
            "mime_type IN (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
            arrayOf(
                "application/pdf",
                "application/msword",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.ms-excel",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.ms-powerpoint",
                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                "application/vnd.oasis.opendocument.text",
                "application/vnd.oasis.opendocument.spreadsheet",
                "application/vnd.oasis.opendocument.presentation",
                "text/plain",
                "text/csv",
                "text/markdown",
                "application/rtf",
                "text/rtf",
            ),
        )
        FileCategory.ARCHIVES -> QuerySpec(
            MediaStore.Files.getContentUri("external"),
            "display_name LIKE ? OR display_name LIKE ? OR display_name LIKE ? OR display_name LIKE ? OR display_name LIKE ? OR display_name LIKE ? OR display_name LIKE ? OR display_name LIKE ? OR display_name LIKE ?",
            arrayOf("%.zip", "%.7z", "%.tar", "%.gz", "%.bz2", "%.xz", "%.zst", "%.rar", "%.tgz"),
        )
        FileCategory.APK -> QuerySpec(
            MediaStore.Files.getContentUri("external"),
            "mime_type = ?",
            arrayOf("application/vnd.android.package-archive"),
        )
        FileCategory.OTHER -> null
    }

    private fun collectionFor(category: FileCategory): Uri? = specFor(category)?.uri

    suspend fun count(context: Context, category: FileCategory): Long? = withContext(Dispatchers.IO) {
        val spec = specFor(category) ?: return@withContext null
        try {
            context.contentResolver.query(
                spec.uri,
                arrayOf(MediaStore.MediaColumns._ID),
                spec.selection, spec.args, null,
            )?.use { cursor -> cursor.count.toLong() }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun list(context: Context, category: FileCategory, limit: Int = 500): List<FileEntry> =
        withContext(Dispatchers.IO) {
            val spec = specFor(category) ?: return@withContext emptyList()
            try {
                val projection = arrayOf(
                    MediaStore.MediaColumns._ID,
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.SIZE,
                    MediaStore.MediaColumns.DATE_MODIFIED,
                    MediaStore.MediaColumns.MIME_TYPE,
                )
                val results = mutableListOf<FileEntry>()
                context.contentResolver.query(spec.uri, projection, spec.selection, spec.args, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")
                    ?.use { cursor ->
                        while (cursor.moveToNext() && results.size < limit) {
                            val id = cursor.getLong(0)
                            val name = cursor.getString(1) ?: continue
                            val size = if (!cursor.isNull(2)) cursor.getLong(2).takeIf { it >= 0 } else null
                            val modifiedSeconds = if (!cursor.isNull(3)) cursor.getLong(3) else 0L
                            val mime = cursor.getString(4)
                            val itemUri = ContentUris.withAppendedId(spec.uri, id)
                            results += FileEntry(
                                name = name,
                                locator = itemUri.toString(),
                                isDirectory = false,
                                providerId = Providers.MEDIA_STORE,
                                sizeBytes = size,
                                lastModifiedMillis = modifiedSeconds.takeIf { it > 0 }?.times(1000),
                                mimeType = mime,
                            )
                        }
                    }
                results
            } catch (_: SecurityException) {
                emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        }
}
