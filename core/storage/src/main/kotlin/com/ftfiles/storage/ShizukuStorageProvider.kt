package com.ftfiles.storage

import android.content.Context
import android.content.pm.PackageManager
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileTypes
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.StorageCapability
import com.ftfiles.core.model.StorageError
import com.ftfiles.core.model.StorageResult
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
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
        val method = NEW_PROCESS_METHOD
        return method.invoke(null, args.toTypedArray(), null, null) as Process
    }

    private class StreamCapture(
        private val stream: InputStream,
        private val maxBytes: Int,
    ) : Runnable {
        @Volatile var text: String = ""
            private set
        @Volatile var exceededLimit: Boolean = false
            private set
        @Volatile var failure: Throwable? = null
            private set

        override fun run() {
            val output = ByteArrayOutputStream(minOf(maxBytes, 8 * 1024))
            val buffer = ByteArray(16 * 1024)
            try {
                stream.use { input ->
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        if (count > maxBytes - output.size()) {
                            exceededLimit = true
                        } else if (!exceededLimit) {
                            output.write(buffer, 0, count)
                        }
                    }
                }
                text = output.toString(Charsets.UTF_8.name())
            } catch (error: Throwable) {
                failure = error
            }
        }
    }

    private fun startCapture(stream: InputStream, label: String): Pair<StreamCapture, Thread> {
        val capture = StreamCapture(stream, MAX_COMMAND_OUTPUT_BYTES)
        val thread = Thread(capture, "FT-Files-Shizuku-$label").apply { isDaemon = true }
        thread.start()
        return capture to thread
    }

    /** A timed process wait. Stream readers are started first to avoid pipe deadlocks. */
    private fun waitForExit(process: Process, timeoutMillis: Long, description: String): Int {
        val exit = AtomicReference<Int?>()
        val failure = AtomicReference<Throwable?>()
        val waiter = Thread({
            try {
                exit.set(process.waitFor())
            } catch (error: Throwable) {
                failure.set(error)
            }
        }, "FT-Files-Shizuku-wait").apply { isDaemon = true }
        waiter.start()
        try {
            waiter.join(timeoutMillis)
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
            terminateProcess(process)
            throw CancellationException("Interrupted while waiting for Shizuku command: $description")
        }
        if (waiter.isAlive) {
            terminateProcess(process)
            throw IOException("Shizuku command timed out: $description")
        }
        failure.get()?.let { throw IOException("Could not wait for Shizuku command: $description", it) }
        return exit.get() ?: throw IOException("Shizuku process ended without an exit code: $description")
    }

    private fun terminateProcess(process: Process) {
        if (!isProcessAlive(process)) return
        runCatching {
            process.javaClass.getMethod("destroyForcibly").invoke(process)
        }
        runCatching { process.destroy() }
    }

    private fun runCommand(args: List<String>, timeoutMillis: Long = COMMAND_TIMEOUT_MILLIS): String {
        requirePermission()
        val process = rootProcess(args)
        val stdout = startCapture(process.inputStream, "stdout")
        val stderr = startCapture(process.errorStream, "stderr")
        try {
            val exit = waitForExit(process, timeoutMillis, args.firstOrNull() ?: "command")
            stdout.second.join(STREAM_JOIN_TIMEOUT_MILLIS)
            stderr.second.join(STREAM_JOIN_TIMEOUT_MILLIS)
            if (stdout.second.isAlive || stderr.second.isAlive) {
                runCatching { process.inputStream.close() }
                runCatching { process.errorStream.close() }
                stdout.second.join(STREAM_JOIN_TIMEOUT_MILLIS)
                stderr.second.join(STREAM_JOIN_TIMEOUT_MILLIS)
                throw IOException("Shizuku command output did not close in time.")
            }
            stdout.first.failure?.let { throw IOException("Could not read Shizuku stdout", it) }
            stderr.first.failure?.let { throw IOException("Could not read Shizuku stderr", it) }
            if (stdout.first.exceededLimit || stderr.first.exceededLimit) {
                throw StorageException(StorageError.IoFailure("Shizuku command output exceeded the safety limit."))
            }
            if (exit != 0) {
                throw StorageException(
                    StorageError.IoFailure(
                        stderr.first.text.trim().take(300)
                            .ifBlank { "Command failed (exit $exit): ${args.firstOrNull()}" },
                    ),
                )
            }
            return stdout.first.text
        } finally {
            if (isProcessAlive(process)) terminateProcess(process)
            runCatching { process.inputStream.close() }
            runCatching { process.errorStream.close() }
        }
    }

    private fun newProcess(args: List<String>): Process {
        requirePermission()
        return rootProcess(args)
    }

    private fun statEntry(path: String, parentLocator: String?): FileEntry {
        val statOut = runCommand(listOf("stat", "-c", "%F|%s|%Y", "--", path)).trim()
        return parseShizukuStatRecord(path, parentLocator, statOut)
    }

    override suspend fun listChildren(locator: String): StorageResult<List<FileEntry>> =
        withContext(Dispatchers.IO) {
            runStorage {
                // NUL-delimited find output preserves spaces, tabs and embedded newlines
                // in legitimate filenames. stat accepts multiple paths in one process.
                val listing = runCommand(
                    listOf("find", locator, "-mindepth", "1", "-maxdepth", "1", "-print0"),
                )
                val childPaths = listing.split('\u0000').filter { it.isNotEmpty() }
                if (childPaths.size > MAX_CHILDREN_PER_DIRECTORY) {
                    throw StorageException(
                        StorageError.IoFailure("Directory exceeds the Shizuku listing limit of $MAX_CHILDREN_PER_DIRECTORY entries."),
                    )
                }
                if (childPaths.isEmpty()) return@runStorage emptyList()

                val entries = ArrayList<FileEntry>(childPaths.size)
                childPaths.chunked(STAT_BATCH_SIZE).forEach { batch ->
                    val records = runCommand(
                        listOf("stat", "-c", "%F|%s|%Y", "--") + batch,
                    ).lineSequence().filter { it.isNotEmpty() }.toList()
                    if (records.size != batch.size) {
                        throw StorageException(StorageError.IoFailure("Shizuku returned incomplete metadata for a directory listing."))
                    }
                    batch.zip(records).forEach { (path, record) ->
                        entries += parseShizukuStatRecord(path, locator, record)
                    }
                }
                entries
            }
        }

    override suspend fun getMetadata(locator: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                val parent = locator.substringBeforeLast('/', "")?.ifBlank { "/" }
                try {
                    statEntry(locator, parent)
                } catch (e: StorageException) {
                    if (e.error.message.contains("No such file or directory", ignoreCase = true) ||
                        e.error.message.contains("not found", ignoreCase = true)
                    ) {
                        throw StorageException(StorageError.NotFound(locator))
                    }
                    throw e
                }
            }
        }

    override suspend fun openRead(locator: String): StorageResult<InputStream> =
        withContext(Dispatchers.IO) {
            runStorage {
                val process = newProcess(listOf("cat", "--", locator))
                val stderr = startCapture(process.errorStream, "read-stderr")
                object : FilterInputStream(process.inputStream) {
                    private var closed = false

                    override fun close() {
                        if (closed) return
                        closed = true
                        var closeFailure: IOException? = null
                        try {
                            super.close()
                        } catch (failure: IOException) {
                            closeFailure = failure
                        }
                        try {
                            val exit = waitForExit(process, READ_TIMEOUT_MILLIS, "read")
                            stderr.second.join(STREAM_JOIN_TIMEOUT_MILLIS)
                            if (stderr.second.isAlive || stderr.first.failure != null) {
                                throw IOException("Could not collect Shizuku read result.")
                            }
                            if (exit != 0) {
                                throw IOException(
                                    stderr.first.text.trim().take(300).ifBlank { "Read failed (exit $exit)" },
                                )
                            }
                        } catch (failure: Exception) {
                            if (closeFailure == null) closeFailure = failure as? IOException
                                ?: IOException(failure.message ?: "Shizuku read failed", failure)
                        } finally {
                            if (isProcessAlive(process)) terminateProcess(process)
                        }
                        closeFailure?.let { throw it }
                    }
                }
            }
        }

    override suspend fun openWrite(locator: String, truncate: Boolean): StorageResult<OutputStream> =
        withContext(Dispatchers.IO) {
            runStorage {
                val redirect = if (truncate) ">" else ">>"
                val process = newProcess(listOf("sh", "-c", "cat $redirect \"\$1\"", "sh", locator))
                val stderr = startCapture(process.errorStream, "write-stderr")
                object : OutputStream() {
                    override fun write(b: Int) = process.outputStream.write(b)
                    override fun write(b: ByteArray, off: Int, len: Int) = process.outputStream.write(b, off, len)
                    override fun flush() = process.outputStream.flush()
                    override fun close() {
                        process.outputStream.flush()
                        process.outputStream.close()
                        val exit = waitForExit(process, WRITE_TIMEOUT_MILLIS, "write")
                        stderr.second.join(STREAM_JOIN_TIMEOUT_MILLIS)
                        if (stderr.second.isAlive || stderr.first.failure != null) {
                            throw IOException("Could not collect Shizuku write result.")
                        }
                        if (exit != 0) {
                            throw IOException(stderr.first.text.trim().take(300).ifBlank { "Write failed (exit $exit)" })
                        }
                    }
                }
            }
        }

    override suspend fun createDirectory(parentLocator: String, name: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                validateEntryName(name)?.let { throw StorageException(it) }
                val target = joinPath(parentLocator, name.trim())
                ensureTargetDoesNotExist(target)
                runCommand(listOf("mkdir", "--", target))
                statEntry(target, parentLocator)
            }
        }

    override suspend fun createFile(parentLocator: String, name: String, mimeType: String?): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runStorage {
                validateEntryName(name)?.let { throw StorageException(it) }
                val target = joinPath(parentLocator, name.trim())
                ensureTargetDoesNotExist(target)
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
                if (target != locator) ensureTargetDoesNotExist(target)
                runCommand(listOf("mv", "--", locator, target))
                statEntry(target, parent)
            }
        }

    override suspend fun delete(locator: String): StorageResult<Unit> =
        withContext(Dispatchers.IO) {
            runStorage {
                validateShizukuDeletePath(locator)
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
            ensureTargetDoesNotExist(target)
            val sourceEntry = statEntry(sourceLocator, null)
            if (sourceEntry.isDirectory) rejectDirectoryIntoDescendant(sourceLocator, target)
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
            ensureTargetDoesNotExist(target)
            val sourceEntry = statEntry(sourceLocator, null)
            if (sourceEntry.isDirectory) rejectDirectoryIntoDescendant(sourceLocator, target)
            runCommand(listOf("mv", "--", sourceLocator, target))
            statEntry(target, destinationDirectoryLocator)
        }
    }

    private fun ensureTargetDoesNotExist(target: String) {
        val result = runCommand(
            listOf(
                "sh", "-c",
                "if [ -e \"\\$1\" ] || [ -L \"\\$1\" ]; then printf 'EXISTS'; else printf 'MISSING'; fi",
                "sh", target,
            ),
        ).trim()
        if (result == "EXISTS") {
            throw StorageException(StorageError.AlreadyExists(target.substringAfterLast('/')))
        }
        if (result != "MISSING") {
            throw StorageException(StorageError.IoFailure("Could not verify destination path state."))
        }
    }

    private fun rejectDirectoryIntoDescendant(source: String, target: String) {
        if (isShizukuDirectoryDescendant(source, target)) {
            throw StorageException(
                StorageError.InvalidName("Cannot copy or move a directory into itself or one of its descendants."),
            )
        }
    }

    private fun joinPath(parent: String, name: String): String =
        if (parent.endsWith("/")) "$parent$name" else "$parent/$name"

    private companion object {
        fun isProcessAlive(process: Process): Boolean = try {
            process.exitValue()
            false
        } catch (_: IllegalThreadStateException) {
            true
        }

        const val MAX_COMMAND_OUTPUT_BYTES = 4 * 1024 * 1024
        const val MAX_CHILDREN_PER_DIRECTORY = 5_000
        const val STAT_BATCH_SIZE = 128
        const val COMMAND_TIMEOUT_MILLIS = 20_000L
        const val WRITE_TIMEOUT_MILLIS = 120_000L
        const val READ_TIMEOUT_MILLIS = 120_000L
        const val STREAM_JOIN_TIMEOUT_MILLIS = 1_000L

        val NEW_PROCESS_METHOD by lazy {
            Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java,
            ).apply { isAccessible = true }
        }
    }
}

/** Lexical containment check for absolute Android paths. */
internal fun isShizukuDirectoryDescendant(source: String, target: String): Boolean {
    val sourcePath = source.trimEnd('/').ifBlank { "/" }
    val targetPath = target.trimEnd('/').ifBlank { "/" }
    if (sourcePath == "/") return targetPath.startsWith("/")
    return targetPath == sourcePath || targetPath.startsWith("$sourcePath/")
}

/** Parses one stat record without starting a new Shizuku process. */
internal fun parseShizukuStatRecord(path: String, parentLocator: String?, record: String): FileEntry {
    val parts = record.split('|')
    if (parts.size != 3) {
        throw StorageException(StorageError.IoFailure("Shizuku returned malformed file metadata."))
    }
    val name = path.substringAfterLast('/')
    val isDir = parts[0] == "directory"
    val size = parts[1].toLongOrNull()
        ?: throw StorageException(StorageError.IoFailure("Shizuku returned an invalid file size."))
    val modified = parts[2].toLongOrNull()
        ?: throw StorageException(StorageError.IoFailure("Shizuku returned an invalid modification time."))
    return FileEntry(
        name = name,
        locator = path,
        isDirectory = isDir,
        providerId = Providers.SHIZUKU,
        sizeBytes = if (isDir) null else size.coerceAtLeast(0L),
        lastModifiedMillis = if (modified <= 0L) 0L
            else if (modified > Long.MAX_VALUE / 1000L) Long.MAX_VALUE
            else modified * 1000L,
        mimeType = if (isDir) null else FileTypes.mimeForExtension(FileTypes.extensionOf(name)),
        parentLocator = parentLocator,
    )
}


/** Reject dangerous root targets before issuing a privileged recursive delete. */
internal fun validateShizukuDeletePath(path: String) {
    require(path.startsWith("/") && path.isNotBlank()) {
        "Shizuku delete requires an absolute path."
    }
    require(!path.contains('\u0000') && path.split('/').none { it == "." || it == ".." }) {
        "Invalid path rejected for privileged deletion."
    }
    val normalized = "/" + path.split('/').filter { it.isNotEmpty() }.joinToString("/")
    val protectedRoots = setOf(
        "/", "/system", "/vendor", "/product", "/system_ext",
        "/data", "/data/data", "/data/user", "/data/user_de", "/data/app",
        "/data/system", "/data/misc", "/metadata", "/apex", "/storage",
    )
    val protectedByPolicy = protectedRoots.any { root ->
        normalized == root || (root != "/" && root != "/storage" && normalized.startsWith("$root/"))
    }

    // Protect storage mount points themselves, but allow operations on files and
    // folders beneath a user's mounted volume (for example /storage/emulated/0/Download).
    val pathSegments = normalized.removePrefix("/").split('/').filter { it.isNotEmpty() }
    val storageMountRoot = pathSegments.firstOrNull() == "storage" &&
        pathSegments.size <= 3

    require(!protectedByPolicy && !storageMountRoot) {
        "FT-Files blocks recursive deletion of protected system, application-data and storage mount roots."
    }
}
