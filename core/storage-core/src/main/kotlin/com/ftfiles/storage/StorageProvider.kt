package com.ftfiles.storage

import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.StorageCapability
import com.ftfiles.core.model.StorageError
import com.ftfiles.core.model.StorageResult
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CancellationException

/**
 * Unified storage abstraction (spec §6.1).
 *
 * Providers differ in capability — callers must consult [capabilities] and the
 * typed [StorageResult.Failure] errors instead of assuming every operation works.
 * Locators are opaque, provider-specific tokens (see FileEntry).
 */
interface StorageProvider {
    val providerId: String

    fun capabilities(): Set<StorageCapability>

    suspend fun listChildren(locator: String): StorageResult<List<FileEntry>>

    suspend fun getMetadata(locator: String): StorageResult<FileEntry>

    suspend fun openRead(locator: String): StorageResult<InputStream>

    /** Opens for writing. [truncate] = true empties an existing file first. */
    suspend fun openWrite(locator: String, truncate: Boolean = true): StorageResult<OutputStream>

    suspend fun createDirectory(parentLocator: String, name: String): StorageResult<FileEntry>

    suspend fun createFile(parentLocator: String, name: String, mimeType: String?): StorageResult<FileEntry>

    suspend fun rename(locator: String, newName: String): StorageResult<FileEntry>

    suspend fun delete(locator: String): StorageResult<Unit>

    suspend fun copy(sourceLocator: String, destinationDirectoryLocator: String, name: String? = null): StorageResult<FileEntry>

    suspend fun move(sourceLocator: String, destinationDirectoryLocator: String, name: String? = null): StorageResult<FileEntry>
}

/** Validates a single path-segment name for any provider. Public: provider modules share it. */
fun validateEntryName(name: String): StorageError.InvalidName? {
    val trimmed = name.trim()
    return when {
        trimmed.isEmpty() || trimmed == "." || trimmed == ".." -> StorageError.InvalidName(name)
        trimmed.contains('/') || trimmed.contains('\\') || trimmed.contains('\u0000') -> StorageError.InvalidName(name)
        else -> null
    }
}

/** Maps thrown exceptions to typed [StorageResult.Failure]s without swallowing coroutine cancellation. */
inline fun <T> runStorage(block: () -> T): StorageResult<T> = try {
    StorageResult.Success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: SecurityException) {
    StorageResult.Failure(StorageError.PermissionDenied(e.message ?: "Permission denied"))
} catch (e: java.io.FileNotFoundException) {
    StorageResult.Failure(StorageError.NotFound(e.message ?: "Not found"))
} catch (e: StorageException) {
    StorageResult.Failure(e.error)
} catch (e: Exception) {
    StorageResult.Failure(StorageError.IoFailure(e.message ?: e.javaClass.simpleName))
}

/** Carrier so provider code (any module) can throw typed errors. */
class StorageException(val error: StorageError) : RuntimeException(error.message)
