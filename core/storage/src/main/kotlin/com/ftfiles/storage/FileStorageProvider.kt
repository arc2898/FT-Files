package com.ftfiles.storage

import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileTypes
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.StorageCapability
import com.ftfiles.core.model.StorageError
import com.ftfiles.core.model.StorageResult
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Provider over real filesystem paths. Used when FT-Files holds all-files access
 * (MANAGE_EXTERNAL_STORAGE) or for app-private storage. Locators are absolute paths.
 */
class FileStorageProvider : StorageProvider {
    override val providerId: String = Providers.FILE

    override fun capabilities(): Set<StorageCapability> = setOf(
        StorageCapability.READ,
        StorageCapability.WRITE,
        StorageCapability.CREATE_DIRECTORY,
        StorageCapability.RENAME,
        StorageCapability.DELETE,
        StorageCapability.RANDOM_ACCESS,
        StorageCapability.FILESYSTEM_METADATA,
    )

    private fun File.toEntry(): FileEntry = FileEntry(
        name = name,
        locator = absolutePath,
        isDirectory = isDirectory,
        providerId = providerId,
        sizeBytes = if (isFile) length() else null,
        lastModifiedMillis = lastModified().takeIf { it > 0 },
        mimeType = if (isDirectory) null else FileTypes.mimeForExtension(FileTypes.extensionOf(name)),
        parentLocator = parentFile?.absolutePath,
    )

    override suspend fun listChildren(locator: String): StorageResult<List<FileEntry>> =
        withContext(Dispatchers.IO) {
            runStorage {
                val dir = File(locator)
                if (!dir.exists()) throw StorageException(StorageError.NotFound(locator))
                if (!dir.isDirectory) throw StorageException(StorageError.IoFailure("Not a directory: $locator"))
                val children = dir.listFiles()
                    ?: throw StorageException(StorageError.PermissionDenied("Cannot list $locator"))
                children.map { it.toEntry() }
            }
        }

    override suspend fun getMetadata(locator: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                val file = File(locator)
                if (!file.exists()) throw StorageException(StorageError.NotFound(locator))
                file.toEntry()
            }
        }

    override suspend fun openRead(locator: String): StorageResult<InputStream> =
        withContext(Dispatchers.IO) {
            runStorage {
                val file = File(locator)
                if (!file.exists()) throw StorageException(StorageError.NotFound(locator))
                if (file.isDirectory) throw StorageException(StorageError.IoFailure("Is a directory: $locator"))
                FileInputStream(file)
            }
        }

    override suspend fun openWrite(locator: String, truncate: Boolean): StorageResult<OutputStream> =
        withContext(Dispatchers.IO) {
            runStorage {
                val file = File(locator)
                if (file.isDirectory) throw StorageException(StorageError.IoFailure("Is a directory: $locator"))
                file.parentFile?.mkdirs()
                FileOutputStream(file, !truncate)
            }
        }

    override suspend fun createDirectory(parentLocator: String, name: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                validateEntryName(name)?.let { throw StorageException(it) }
                val parent = File(parentLocator)
                if (!parent.exists()) throw StorageException(StorageError.NotFound(parentLocator))
                val target = File(parent, name.trim())
                if (target.exists()) throw StorageException(StorageError.AlreadyExists(name))
                if (!target.mkdir()) throw StorageException(StorageError.PermissionDenied("Cannot create directory $name"))
                target.toEntry()
            }
        }

    override suspend fun createFile(parentLocator: String, name: String, mimeType: String?): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                validateEntryName(name)?.let { throw StorageException(it) }
                val parent = File(parentLocator)
                if (!parent.exists()) throw StorageException(StorageError.NotFound(parentLocator))
                val target = File(parent, name.trim())
                if (target.exists()) throw StorageException(StorageError.AlreadyExists(name))
                if (!target.createNewFile()) throw StorageException(StorageError.PermissionDenied("Cannot create file $name"))
                target.toEntry()
            }
        }

    override suspend fun rename(locator: String, newName: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                validateEntryName(newName)?.let { throw StorageException(it) }
                val source = File(locator)
                if (!source.exists()) throw StorageException(StorageError.NotFound(locator))
                val target = File(source.parentFile, newName.trim())
                if (target.exists()) throw StorageException(StorageError.AlreadyExists(newName))
                if (!source.renameTo(target)) {
                    throw StorageException(StorageError.PermissionDenied("Rename failed for ${source.name}"))
                }
                target.toEntry()
            }
        }

    override suspend fun delete(locator: String): StorageResult<Unit> =
        withContext(Dispatchers.IO) {
            runStorage {
                val file = File(locator)
                if (!file.exists()) throw StorageException(StorageError.NotFound(locator))
                val deleted = if (file.isDirectory) file.deleteRecursively() else file.delete()
                if (!deleted && file.exists()) {
                    throw StorageException(StorageError.PermissionDenied("Delete failed for ${file.name}"))
                }
                Unit
            }
        }

    override suspend fun copy(
        sourceLocator: String,
        destinationDirectoryLocator: String,
        name: String?,
    ): StorageResult<FileEntry> = withContext(Dispatchers.IO) {
        runStorage {
            val source = File(sourceLocator)
            if (!source.exists()) throw StorageException(StorageError.NotFound(sourceLocator))
            val destDir = File(destinationDirectoryLocator)
            if (!destDir.exists()) throw StorageException(StorageError.NotFound(destinationDirectoryLocator))
            val destName = (name ?: source.name).trim()
            validateEntryName(destName)?.let { throw StorageException(it) }
            val target = File(destDir, destName)
            if (target.exists()) throw StorageException(StorageError.AlreadyExists(destName))
            copyRecursively(source, target)
            target.toEntry()
        }
    }

    override suspend fun move(
        sourceLocator: String,
        destinationDirectoryLocator: String,
        name: String?,
    ): StorageResult<FileEntry> = withContext(Dispatchers.IO) {
        runStorage {
            val source = File(sourceLocator)
            if (!source.exists()) throw StorageException(StorageError.NotFound(sourceLocator))
            val destDir = File(destinationDirectoryLocator)
            if (!destDir.exists()) throw StorageException(StorageError.NotFound(destinationDirectoryLocator))
            val destName = (name ?: source.name).trim()
            validateEntryName(destName)?.let { throw StorageException(it) }
            val target = File(destDir, destName)
            if (target.exists()) throw StorageException(StorageError.AlreadyExists(destName))
            if (!source.renameTo(target)) {
                copyRecursively(source, target)
                if (source.isDirectory) {
                    if (!source.deleteRecursively()) throw StorageException(StorageError.IoFailure("Move copied but could not remove source"))
                } else if (!source.delete()) {
                    throw StorageException(StorageError.IoFailure("Move copied but could not remove source"))
                }
            }
            target.toEntry()
        }
    }

    private fun copyRecursively(source: File, target: File) {
        if (source.isDirectory) {
            if (!target.mkdirs()) throw StorageException(StorageError.PermissionDenied("Cannot create ${target.name}"))
            source.listFiles()?.forEach { child -> copyRecursively(child, File(target, child.name)) }
        } else {
            FileInputStream(source).use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
        }
    }
}
