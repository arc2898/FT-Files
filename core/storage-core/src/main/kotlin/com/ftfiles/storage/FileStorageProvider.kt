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
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
                if (!parent.isDirectory) throw StorageException(StorageError.NotFound(parentLocator))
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
                if (!parent.isDirectory) throw StorageException(StorageError.NotFound(parentLocator))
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
                rejectSymbolicLink(source)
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
                rejectSymbolicLink(file)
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
        try {
            val source = File(sourceLocator)
            if (!source.exists()) throw StorageException(StorageError.NotFound(sourceLocator))
            rejectSymbolicLink(source)

            val destDir = File(destinationDirectoryLocator)
            if (!destDir.isDirectory) throw StorageException(StorageError.NotFound(destinationDirectoryLocator))
            rejectSymbolicLink(destDir)

            val destName = (name ?: source.name).trim()
            validateEntryName(destName)?.let { throw StorageException(it) }
            val target = File(destDir, destName)
            if (target.exists()) throw StorageException(StorageError.AlreadyExists(destName))
            validateDestination(source, destDir)

            copyTransactionally(source, target)
            StorageResult.Success(target.toEntry())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: StorageException) {
            StorageResult.Failure(failure.error)
        } catch (failure: SecurityException) {
            StorageResult.Failure(StorageError.PermissionDenied(failure.message ?: "Permission denied"))
        } catch (failure: Exception) {
            StorageResult.Failure(StorageError.IoFailure(failure.message ?: failure.javaClass.simpleName))
        }
    }

    override suspend fun move(
        sourceLocator: String,
        destinationDirectoryLocator: String,
        name: String?,
    ): StorageResult<FileEntry> = withContext(Dispatchers.IO) {
        try {
            val source = File(sourceLocator)
            if (!source.exists()) throw StorageException(StorageError.NotFound(sourceLocator))
            rejectSymbolicLink(source)

            val destDir = File(destinationDirectoryLocator)
            if (!destDir.isDirectory) throw StorageException(StorageError.NotFound(destinationDirectoryLocator))
            rejectSymbolicLink(destDir)

            val destName = (name ?: source.name).trim()
            validateEntryName(destName)?.let { throw StorageException(it) }
            val target = File(destDir, destName)
            if (target.exists()) throw StorageException(StorageError.AlreadyExists(destName))
            validateDestination(source, destDir)

            if (!source.renameTo(target)) {
                // A cross-filesystem move is copy-then-delete. The copy is complete
                // and closed before source removal is attempted.
                copyTransactionally(source, target)
                val removed = if (source.isDirectory) source.deleteRecursively() else source.delete()
                if (!removed || source.exists()) {
                    throw StorageException(StorageError.IoFailure("Copied to destination but could not remove source; both copies were preserved"))
                }
            }
            StorageResult.Success(target.toEntry())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: StorageException) {
            StorageResult.Failure(failure.error)
        } catch (failure: SecurityException) {
            StorageResult.Failure(StorageError.PermissionDenied(failure.message ?: "Permission denied"))
        } catch (failure: Exception) {
            StorageResult.Failure(StorageError.IoFailure(failure.message ?: failure.javaClass.simpleName))
        }
    }

    private fun validateDestination(source: File, destinationDirectory: File) {
        if (!destinationDirectory.isDirectory) {
            throw StorageException(StorageError.IoFailure("Destination is not a directory"))
        }
        if (source.isDirectory) {
            val sourcePath = source.canonicalFile.absolutePath.trimEnd(File.separatorChar)
            val destinationPath = destinationDirectory.canonicalFile.absolutePath
            val caseSensitive = File.separatorChar != '\\'
            val same = destinationPath.equals(sourcePath, ignoreCase = !caseSensitive)
            val descendant = destinationPath.startsWith(
                sourcePath + File.separator,
                ignoreCase = !caseSensitive,
            )
            if (same || descendant) {
                throw StorageException(StorageError.InvalidName("Cannot copy or move a directory into itself or one of its descendants"))
            }
        }
    }

    private suspend fun copyTransactionally(source: File, target: File) {
        try {
            copyRecursively(source, target)
        } catch (failure: Throwable) {
            try {
                if (target.exists()) {
                    val removed = if (target.isDirectory) target.deleteRecursively() else target.delete()
                    if (!removed || target.exists()) {
                        failure.addSuppressed(IllegalStateException("Could not remove incomplete destination: ${target.absolutePath}"))
                    }
                }
            } catch (cleanupFailure: Throwable) {
                failure.addSuppressed(cleanupFailure)
            }
            throw failure
        }
    }

    private suspend fun copyRecursively(source: File, target: File) {
        currentCoroutineContext().ensureActive()
        rejectSymbolicLink(source)
        if (source.isDirectory) {
            if (!target.mkdir()) {
                throw StorageException(StorageError.PermissionDenied("Cannot create directory ${target.name}"))
            }
            val children = source.listFiles()
                ?: throw StorageException(StorageError.PermissionDenied("Cannot list source directory ${source.absolutePath}"))
            for (child in children) {
                currentCoroutineContext().ensureActive()
                copyRecursively(child, File(target, child.name))
            }
        } else {
            if (!source.isFile) {
                throw StorageException(StorageError.Unsupported("Copying special filesystem entries"))
            }
            if (!target.createNewFile()) {
                throw StorageException(StorageError.AlreadyExists(target.name))
            }
            FileInputStream(source).use { input ->
                FileOutputStream(target).use { output ->
                    val expectedBytes = source.length()
                    val buffer = ByteArray(COPY_BUFFER_SIZE)
                    var copiedBytes = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        copiedBytes += count
                    }
                    output.flush()
                    if (copiedBytes != expectedBytes) {
                        throw StorageException(StorageError.IoFailure("File changed or was truncated during copy: ${source.name}"))
                    }
                }
            }
        }
    }

    /**
     * Java's File API has no portable isSymbolicLink call on the project's minSdk
     * (24). Comparing normalized file URIs with the canonical target detects normal
     * symlink traversal without linking this JVM module to API-26 java.nio classes.
     * Non-canonical aliases are rejected rather than followed.
     */
    private fun rejectSymbolicLink(file: File) {
        val absolutePath = file.absoluteFile.toURI().normalize().path
        val canonicalPath = file.canonicalFile.toURI().normalize().path
        val caseSensitive = File.separatorChar != '\\'
        if (!absolutePath.equals(canonicalPath, ignoreCase = !caseSensitive)) {
            throw StorageException(StorageError.Unsupported("Paths that resolve through symbolic links or filesystem aliases are not copied or moved"))
        }
    }

    private companion object {
        const val COPY_BUFFER_SIZE = 64 * 1024
    }
}
