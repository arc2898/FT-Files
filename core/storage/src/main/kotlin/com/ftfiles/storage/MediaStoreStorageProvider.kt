package com.ftfiles.storage

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.StorageCapability
import com.ftfiles.core.model.StorageError
import com.ftfiles.core.model.StorageResult
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Read-oriented provider for MediaStore content URIs (the locators produced
 * by MediaStoreCatalog and by history entries opened from the media library).
 * This fixes office/PDF/image opening for files that arrive via content://
 * rather than a filesystem path — previously those fell through to the File
 * provider and failed. Writes/deletes are best-effort via the resolver and
 * surface typed failures when Android refuses them (owned media rules).
 */
class MediaStoreStorageProvider(private val context: Context) : StorageProvider {
    override val providerId: String = Providers.MEDIA_STORE

    override fun capabilities(): Set<StorageCapability> = setOf(
        StorageCapability.READ,
        StorageCapability.DELETE,
    )

    private fun uriOf(locator: String): Uri = Uri.parse(locator)

    private fun queryEntry(locator: String): FileEntry? {
        val uri = uriOf(locator)
        var result: FileEntry? = null
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.SIZE,
                    MediaStore.MediaColumns.DATE_MODIFIED,
                    MediaStore.MediaColumns.MIME_TYPE,
                ),
                null, null, null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    result = FileEntry(
                        name = cursor.getString(0) ?: uri.lastPathSegment ?: "Media file",
                        locator = locator,
                        isDirectory = false,
                        providerId = providerId,
                        sizeBytes = if (!cursor.isNull(1)) cursor.getLong(1) else null,
                        lastModifiedMillis = if (!cursor.isNull(2)) cursor.getLong(2).times(1000) else null,
                        mimeType = cursor.getString(3),
                    )
                }
            }
        }
        return result
    }

    override suspend fun listChildren(locator: String): StorageResult<List<FileEntry>> =
        withContext(Dispatchers.IO) {
            // MediaStore has no directory tree; catalogues live in MediaStoreCatalog.
            StorageResult.Failure(StorageError.Unsupported("listChildren for media items"))
        }

    override suspend fun getMetadata(locator: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                queryEntry(locator) ?: throw StorageException(StorageError.NotFound(locator))
            }
        }

    override suspend fun openRead(locator: String): StorageResult<InputStream> =
        withContext(Dispatchers.IO) {
            runStorage {
                context.contentResolver.openInputStream(uriOf(locator))
                    ?: throw StorageException(StorageError.NotFound(locator))
            }
        }

    override suspend fun openWrite(locator: String, truncate: Boolean): StorageResult<OutputStream> =
        withContext(Dispatchers.IO) {
            runStorage {
                val mode = if (truncate) "wt" else "wa"
                context.contentResolver.openOutputStream(uriOf(locator), mode)
                    ?: throw StorageException(StorageError.PermissionDenied("Android denied write access to this media item"))
            }
        }

    override suspend fun createDirectory(parentLocator: String, name: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            StorageResult.Failure(StorageError.Unsupported("createDirectory for media items"))
        }

    override suspend fun createFile(parentLocator: String, name: String, mimeType: String?): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            StorageResult.Failure(StorageError.Unsupported("createFile for media items"))
        }

    override suspend fun rename(locator: String, newName: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                val values = android.content.ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, newName)
                }
                val updated = context.contentResolver.update(uriOf(locator), values, null, null)
                if (updated <= 0) throw StorageException(StorageError.PermissionDenied("Android denied renaming this media item"))
                queryEntry(locator) ?: throw StorageException(StorageError.NotFound(locator))
            }
        }

    override suspend fun delete(locator: String): StorageResult<Unit> =
        withContext(Dispatchers.IO) {
            runStorage {
                val deleted = context.contentResolver.delete(uriOf(locator), null, null)
                if (deleted <= 0) throw StorageException(StorageError.PermissionDenied("Android denied deleting this media item (it may be owned by another app)"))
                Unit
            }
        }

    override suspend fun copy(
        sourceLocator: String,
        destinationDirectoryLocator: String,
        name: String?,
    ): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            StorageResult.Failure(StorageError.Unsupported("copy from media locator (copy via a folder provider instead)"))
        }

    override suspend fun move(
        sourceLocator: String,
        destinationDirectoryLocator: String,
        name: String?,
    ): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            StorageResult.Failure(StorageError.Unsupported("move from media locator"))
        }
}
