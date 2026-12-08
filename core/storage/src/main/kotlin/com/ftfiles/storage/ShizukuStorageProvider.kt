package com.ftfiles.storage

import android.content.Context
import android.content.pm.PackageManager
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
import rikka.shizuku.Shizuku

/**
 * Optional privileged backend via Shizuku. This is the legitimate modern
 * path to Android/data and Android/obb: the Shizuku server (started by the
 * user from the Shizuku app via ADB/wireless debugging/root) lends the app
 * shell-level access. Nothing here works — or claims to — without Shizuku
 * running AND the user granting FT-Files permission in the Shizuku dialog.
 */
object ShizukuSupport {

    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val PERMISSION_REQUEST_CODE = 7001

    fun isInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    }.getOrDefault(false)

    fun isRunning(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasPermission(): Boolean = runCatching {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun requestPermissionNow(): Boolean = runCatching {
        Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
        true
    }.getOrDefault(false)

    fun addPermissionListener(onResult: (granted: Boolean) -> Unit): Any {
        val listener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                onResult(grantResult == PackageManager.PERMISSION_GRANTED)
            }
        }
        runCatching { Shizuku.addRequestPermissionResultListener(listener) }
        return listener
    }

    fun removePermissionListener(handle: Any) {
        val listener = handle as? Shizuku.OnRequestPermissionResultListener ?: return
        runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
    }

    fun stateLabel(context: Context): String = when {
        !isInstalled(context) -> "Shizuku not installed"
        !isRunning() -> "Installed · not running (start it in the Shizuku app)"
        hasPermission() -> "Ready — Android/data & obb unlocked via Shizuku"
        else -> "Running · permission needed"
    }
}

class ShizukuStorageProvider : StorageProvider {
    override val providerId: String = Providers.SHIZUKU

    override fun capabilities(): Set<StorageCapability> = setOf(
        StorageCapability.READ,
        StorageCapability.WRITE,
        StorageCapability.CREATE_DIRECTORY,
        StorageCapability.RENAME,
        StorageCapability.DELETE,
    )

    private fun requirePermission() {
        if (!ShizukuSupport.isRunning() || !ShizukuSupport.hasPermission()) {
            throw StorageException(
                StorageError.PermissionDenied(
                    "Shizuku is not running or permission was not granted. Install Shizuku, start it, and approve FT-Files in Settings → Storage & USB.",
                ),
            )
        }
    }

    /**
     * Shizuku.newProcess is private in API 13.x; invoke it reflectively
     * (it lives in our own process/classpath, so this is reliable and is
     * the approach pre-UserService integrations used).
     */
    private fun rootProcess(args: List<String>): Process {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        )
        method.isAccessible = true
        return method.invoke(null, args.toTypedArray(), null, null) as Process
    }

    private fun runCommand(args: List<String>): String {
        requirePermission()
        val process = rootProcess(args)
        val stdout = process.inputStream.readBytes().toString(Charsets.UTF_8)
        val stderr = process.errorStream.readBytes().toString(Charsets.UTF_8)
        val exit = process.waitFor()
        if (exit != 0) {
            throw StorageException(StorageError.IoFailure(stderr.trim().take(300).ifBlank { "Command failed (exit $exit): ${args.firstOrNull()}" }))
        }
        return stdout
    }

    private fun newProcess(args: List<String>): Process {
        requirePermission()
        return rootProcess(args)
    }

    private fun statEntry(path: String, parentLocator: String?): FileEntry {
        val name = path.substringAfterLast('/')
        val statOut = runCatching {
            runCommand(listOf("stat", "-c", "%F|%s|%Y", "--", path)).trim()
        }.getOrNull()
        val parts = statOut?.split("|")
        val typeText = parts?.getOrNull(0) ?: ""
        val isDir = typeText == "directory"
        return FileEntry(
            name = name,
            locator = path,
            isDirectory = isDir,
            providerId = providerId,
            sizeBytes = if (isDir) null else parts?.getOrNull(1)?.toLongOrNull(),
            lastModifiedMillis = parts?.getOrNull(2)?.toLongOrNull()?.times(1000),
            mimeType = if (isDir) null else FileTypes.mimeForExtension(FileTypes.extensionOf(name)),
            parentLocator = parentLocator,
        )
    }

    override suspend fun listChildren(locator: String): StorageResult<List<FileEntry>> =
        withContext(Dispatchers.IO) {
            runStorage {
                val names = runCommand(listOf("ls", "-1A", "--", locator))
                    .lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toList()
                names.map { name ->
                    val childPath = if (locator.endsWith("/")) "$locator$name" else "$locator/$name"
                    statEntry(childPath, locator)
                }
            }
        }

    override suspend fun getMetadata(locator: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                val parent = locator.substringBeforeLast('/', "")?.ifBlank { "/" }
                try {
                    statEntry(locator, parent)
                } catch (e: StorageException) {
                    if (e.error is StorageError.IoFailure) {
                        throw StorageException(StorageError.NotFound(locator))
                    }
                    throw e
                }
            }
        }

    override suspend fun openRead(locator: String): StorageResult<InputStream> =
        withContext(Dispatchers.IO) {
            runStorage { newProcess(listOf("cat", "--", locator)).inputStream }
        }

    override suspend fun openWrite(locator: String, truncate: Boolean): StorageResult<OutputStream> =
        withContext(Dispatchers.IO) {
            runStorage {
                val process = newProcess(listOf("sh", "-c", "cat > -- \"\$1\"", "sh", locator))
                object : OutputStream() {
                    override fun write(b: Int) = process.outputStream.write(b)
                    override fun write(b: ByteArray, off: Int, len: Int) = process.outputStream.write(b, off, len)
                    override fun flush() = process.outputStream.flush()
                    override fun close() {
                        process.outputStream.flush()
                        process.outputStream.close()
                        val exit = process.waitFor()
                        if (exit != 0) throw java.io.IOException("Write failed (exit $exit)")
                    }
                }
            }
        }

    override suspend fun createDirectory(parentLocator: String, name: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                validateEntryName(name)?.let { throw StorageException(it) }
                val target = joinPath(parentLocator, name.trim())
                runCommand(listOf("mkdir", "--", target))
                statEntry(target, parentLocator)
            }
        }

    override suspend fun createFile(parentLocator: String, name: String, mimeType: String?): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                validateEntryName(name)?.let { throw StorageException(it) }
                val target = joinPath(parentLocator, name.trim())
                runCommand(listOf("touch", "--", target))
                statEntry(target, parentLocator)
            }
        }

    override suspend fun rename(locator: String, newName: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                validateEntryName(newName)?.let { throw StorageException(it) }
                val parent = locator.substringBeforeLast('/').ifBlank { "/" }
                val target = joinPath(parent, newName.trim())
                runCommand(listOf("mv", "--", locator, target))
                statEntry(target, parent)
            }
        }

    override suspend fun delete(locator: String): StorageResult<Unit> =
        withContext(Dispatchers.IO) {
            runStorage {
                runCommand(listOf("rm", "-rf", "--", locator))
                Unit
            }
        }

    override suspend fun copy(
        sourceLocator: String,
        destinationDirectoryLocator: String,
        name: String?,
    ): StorageResult<FileEntry> = withContext(Dispatchers.IO) {
        runStorage {
            val destName = (name ?: sourceLocator.substringAfterLast('/')).trim()
            validateEntryName(destName)?.let { throw StorageException(it) }
            val target = joinPath(destinationDirectoryLocator, destName)
            runCommand(listOf("cp", "-r", "--", sourceLocator, target))
            statEntry(target, destinationDirectoryLocator)
        }
    }

    override suspend fun move(
        sourceLocator: String,
        destinationDirectoryLocator: String,
        name: String?,
    ): StorageResult<FileEntry> = withContext(Dispatchers.IO) {
        runStorage {
            val destName = (name ?: sourceLocator.substringAfterLast('/')).trim()
            validateEntryName(destName)?.let { throw StorageException(it) }
            val target = joinPath(destinationDirectoryLocator, destName)
            runCommand(listOf("mv", "--", sourceLocator, target))
            statEntry(target, destinationDirectoryLocator)
        }
    }

    private fun joinPath(parent: String, name: String): String =
        if (parent.endsWith("/")) "$parent$name" else "$parent/$name"
}
