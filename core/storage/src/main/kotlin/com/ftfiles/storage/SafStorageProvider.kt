package com.ftfiles.storage

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileTypes
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.StorageCapability
import com.ftfiles.core.model.StorageError
import com.ftfiles.core.model.StorageResult
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Provider over a user-granted Storage Access Framework tree
 * (ACTION_OPEN_DOCUMENT_TREE + persisted URI permission).
 * Locators are document URI strings built from that tree.
 * This is the correct access path when all-files access is not granted.
 */
class SafStorageProvider(
    private val context: Context,
) : StorageProvider {
    override val providerId: String = Providers.SAF_TREE

    override fun capabilities(): Set<StorageCapability> = setOf(
        StorageCapability.READ,
        StorageCapability.WRITE,
        StorageCapability.CREATE_DIRECTORY,
        StorageCapability.RENAME,
        StorageCapability.DELETE,
    )

    private val resolver get() = context.contentResolver

    private fun documentUri(locator: String): Uri = Uri.parse(locator)

    private fun childUri(treeUri: Uri, documentId: String): Uri =
        DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)

    private fun entryFromCursor(docUri: Uri, parentLocator: String?): FileEntry {
        var name = ""
        var mime: String? = null
        var size: Long? = null
        var modified: Long? = null
        resolver.query(
            docUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            ),
            null, null, null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                name = cursor.getString(1) ?: ""
                mime = cursor.getString(2)
                if (!cursor.isNull(3)) size = cursor.getLong(3).takeIf { it >= 0 }
                if (!cursor.isNull(4)) modified = cursor.getLong(4).takeIf { it > 0 }
            }
        }
        val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
        return FileEntry(
            name = name,
            locator = docUri.toString(),
            isDirectory = isDir,
            providerId = providerId,
            sizeBytes = if (isDir) null else size,
            lastModifiedMillis = modified,
            mimeType = if (isDir) null else mime,
            parentLocator = parentLocator,
        )
    }

    override suspend fun listChildren(locator: String): StorageResult<List<FileEntry>> =
        withContext(Dispatchers.IO) {
            runStorage {
                val docUri = documentUri(locator)
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(docUri, DocumentsContract.getDocumentId(docUri))
                val results = mutableListOf<FileEntry>()
                resolver.query(
                    childrenUri,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_SIZE,
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                    ),
                    null, null, null,
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val docId = cursor.getString(0) ?: continue
                        val name = cursor.getString(1) ?: continue
                        val mime = cursor.getString(2)
                        val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                        val size = if (!cursor.isNull(3)) cursor.getLong(3).takeIf { it >= 0 } else null
                        val modified = if (!cursor.isNull(4)) cursor.getLong(4).takeIf { it > 0 } else null
                        results += FileEntry(
                            name = name,
                            locator = childUri(docUri, docId).toString(),
                            isDirectory = isDir,
                            providerId = providerId,
                            sizeBytes = if (isDir) null else size,
                            lastModifiedMillis = modified,
                            mimeType = if (isDir) null else mime,
                            parentLocator = locator,
                        )
                    }
                } ?: throw StorageException(StorageError.PermissionDenied("Cannot read this location. The grant may have been revoked."))
                results
            }
        }

    override suspend fun getMetadata(locator: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                val entry = entryFromCursor(documentUri(locator), parentLocator = null)
                if (entry.name.isEmpty()) throw StorageException(StorageError.NotFound(locator))
                entry
            }
        }

    override suspend fun openRead(locator: String): StorageResult<InputStream> =
        withContext(Dispatchers.IO) {
            runStorage {
                resolver.openInputStream(documentUri(locator))
                    ?: throw StorageException(StorageError.NotFound(locator))
            }
        }

    override suspend fun openWrite(locator: String, truncate: Boolean): StorageResult<OutputStream> =
        withContext(Dispatchers.IO) {
            runStorage {
                val mode = if (truncate) "wt" else "wa"
                resolver.openOutputStream(documentUri(locator), mode)
                    ?: throw StorageException(StorageError.PermissionDenied("Cannot open for writing"))
            }
        }

    override suspend fun createDirectory(parentLocator: String, name: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                validateEntryName(name)?.let { throw StorageException(it) }
                val parent = documentUri(parentLocator)
                val uri = DocumentsContract.createDocument(
                    resolver, parent, DocumentsContract.Document.MIME_TYPE_DIR, name.trim(),
                ) ?: throw StorageException(StorageError.PermissionDenied("Cannot create folder $name"))
                entryFromCursor(uri, parentLocator)
            }
        }

    override suspend fun createFile(parentLocator: String, name: String, mimeType: String?): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                validateEntryName(name)?.let { throw StorageException(it) }
                val parent = documentUri(parentLocator)
                val mime = mimeType ?: FileTypes.mimeForExtension(FileTypes.extensionOf(name)) ?: "application/octet-stream"
                val uri = DocumentsContract.createDocument(resolver, parent, mime, name.trim())
                    ?: throw StorageException(StorageError.PermissionDenied("Cannot create file $name"))
                entryFromCursor(uri, parentLocator)
            }
        }

    override suspend fun rename(locator: String, newName: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                validateEntryName(newName)?.let { throw StorageException(it) }
                val uri = DocumentsContract.renameDocument(resolver, documentUri(locator), newName.trim())
                    ?: throw StorageException(StorageError.Unsupported("rename"))
                entryFromCursor(uri, parentLocator = null)
            }
        }

    override suspend fun delete(locator: String): StorageResult<Unit> =
        withContext(Dispatchers.IO) {
            runStorage {
                val ok = DocumentsContract.deleteDocument(resolver, documentUri(locator))
                if (!ok) throw StorageException(StorageError.PermissionDenied("Delete failed"))
                Unit
            }
        }

    override suspend fun copy(
        sourceLocator: String,
        destinationDirectoryLocator: String,
        name: String?,
    ): StorageResult<FileEntry> = withContext(Dispatchers.IO) {
        runStorage {
            val source = entryFromCursor(documentUri(sourceLocator), null)
            if (source.name.isEmpty()) throw StorageException(StorageError.NotFound(sourceLocator))
            val destName = (name ?: source.name).trim()
            validateEntryName(destName)?.let { throw StorageException(it) }
            if (source.isDirectory) {
                val newDir = createDirectory(destinationDirectoryLocator, destName)
                val created = (newDir as? StorageResult.Success)?.value
                    ?: throw StorageException((newDir as StorageResult.Failure).error)
                listChildren(sourceLocator).valueOrNull()?.forEach { child ->
                    copy(child.locator, created.locator, child.name)
                }
                created
            } else {
                val createdResult = createFile(destinationDirectoryLocator, destName, source.mimeType)
                val created = (createdResult as? StorageResult.Success)?.value
                    ?: throw StorageException((createdResult as StorageResult.Failure).error)
                openRead(sourceLocator).valueOrNull()?.use { input ->
                    openWrite(created.locator).valueOrNull()?.use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    } ?: throw StorageException(StorageError.PermissionDenied("Cannot write destination"))
                } ?: throw StorageException(StorageError.NotFound(sourceLocator))
                created
            }
        }
    }

    override suspend fun move(
        sourceLocator: String,
        destinationDirectoryLocator: String,
        name: String?,
    ): StorageResult<FileEntry> {
        val copied = copy(sourceLocator, destinationDirectoryLocator, name)
        val entry = copied.valueOrNull() ?: return copied
        val deleted = delete(sourceLocator)
        if (deleted is StorageResult.Failure) {
            return StorageResult.Failure(
                StorageError.IoFailure("Copied to destination but could not remove the source: ${deleted.error.message}"),
            )
        }
        return StorageResult.Success(entry)
    }
}

/** True when [locator] can be resolved against a persisted SAF tree grant. */
fun isSafDocumentLocator(locator: String): Boolean = locator.startsWith("content://")
