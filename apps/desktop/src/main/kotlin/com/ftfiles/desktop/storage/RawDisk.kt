package com.ftfiles.desktop.storage

import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One real physical disk as Windows reports it. */
data class PhysicalDisk(
    val number: Int,
    val friendlyName: String,
    val sizeBytes: Long?,
    val busType: String,
    val partitionStyle: String,
    val operationalStatus: String,
    val isSystem: Boolean,
    val isBoot: Boolean,
)

/**
 * Raw physical-disk access on Windows.
 *
 * Reading \\.\PhysicalDriveN requires elevation; access is probed for real
 * (an actual open attempt) instead of assuming. Writing is only ever done by
 * the Image Writer after explicit confirmation and is refused for the system
 * or boot disk.
 */
object RawDisk {

    private const val SECTOR = 512

    /** What the OS actually lets this process do with raw disk handles. */
    enum class RawAccess { GRANTED, DENIED, UNKNOWN }

    /**
     * Probes raw disk access by genuinely opening the device (read-only).
     * A denial is reported as such; anything ambiguous stays UNKNOWN with detail.
     */
    suspend fun probeAccess(diskNumber: Int = 0): Pair<RawAccess, String?> = withContext(Dispatchers.IO) {
        try {
            RandomAccessFile("\\\\.\\PhysicalDrive$diskNumber", "r").use { file ->
                file.read(ByteArray(SECTOR))
            }
            RawAccess.GRANTED to null
        } catch (e: java.io.FileNotFoundException) {
            val message = e.message.orEmpty()
            if (message.contains("denied", ignoreCase = true)) RawAccess.DENIED to message
            else RawAccess.UNKNOWN to message.ifBlank { "Physical drive not found" }
        } catch (e: SecurityException) {
            RawAccess.DENIED to (e.message ?: "Access denied")
        } catch (e: Exception) {
            RawAccess.UNKNOWN to (e.message ?: e.javaClass.simpleName)
        }
    }

    suspend fun listDisks(): List<PhysicalDisk> {
        val result = PowerShell.queryCsv(
            "Get-Disk | Select-Object Number,FriendlyName,Size,BusType,PartitionStyle,OperationalStatus,IsSystem,IsBoot",
        )
        if (result.error != null) return emptyList()
        return result.rows.mapNotNull { row ->
            val number = row["Number"]?.trim()?.toIntOrNull() ?: return@mapNotNull null
            PhysicalDisk(
                number = number,
                friendlyName = row["FriendlyName"]?.trim().orEmpty().ifBlank { "Physical disk $number" },
                sizeBytes = row["Size"]?.trim()?.toLongOrNull(),
                busType = row["BusType"]?.trim().orEmpty(),
                partitionStyle = row["PartitionStyle"]?.trim().orEmpty(),
                operationalStatus = row["OperationalStatus"]?.trim().orEmpty(),
                isSystem = row["IsSystem"]?.trim()?.equals("True", ignoreCase = true) == true,
                isBoot = row["IsBoot"]?.trim()?.equals("True", ignoreCase = true) == true,
            )
        }
    }

    /** Reads up to [bytes] from the start of a physical disk. Requires elevation. */
    suspend fun readPrefix(diskNumber: Int, bytes: Int = 1024 * 1024): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(bytes > 0 && bytes % SECTOR == 0) { "Read size must be a positive multiple of $SECTOR" }
                RandomAccessFile("\\\\.\\PhysicalDrive$diskNumber", "r").use { file ->
                    readUpTo(file, bytes)
                }
            }
        }

    /** Reads the same prefix from a disk image file (.img/.dd/.iso/.bin) without elevation. */
    suspend fun readPrefixFromImage(image: File, bytes: Int = 1024 * 1024): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(image.isFile) { "Not a file: ${image.path}" }
                RandomAccessFile(image, "r").use { file ->
                    readUpTo(file, minOf(bytes.toLong(), file.length()).toInt().coerceAtLeast(SECTOR))
                }
            }
        }

    private fun readUpTo(file: RandomAccessFile, bytes: Int): ByteArray {
        val buffer = ByteArray(bytes)
        var total = 0
        while (total < bytes) {
            val read = file.read(buffer, total, bytes - total)
            if (read <= 0) break
            total += read
        }
        return if (total == bytes) buffer else buffer.copyOf(total)
    }

    /** Writes an image to a physical disk. Caller must have confirmed the exact target. */
    suspend fun writeImage(
        diskNumber: Int,
        image: File,
        onProgress: (written: Long, total: Long) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(image.isFile) { "Image not found: ${image.path}" }
            val total = image.length()
            require(total > 0) { "Image is empty" }
            RandomAccessFile("\\\\.\\PhysicalDrive$diskNumber", "rw").use { target ->
                RandomAccessFile(image, "r").use { source ->
                    val buffer = ByteArray(4 * 1024 * 1024)
                    var written = 0L
                    while (true) {
                        val read = source.read(buffer)
                        if (read <= 0) break
                        // Physical-drive writes must be sector-aligned; the last
                        // chunk is padded with zeros to the next sector boundary.
                        val padded = if (read % SECTOR == 0) read else ((read / SECTOR) + 1) * SECTOR
                        if (padded != read) buffer.fill(0, read, padded)
                        target.write(buffer, 0, padded)
                        written += read
                        onProgress(written, total)
                    }
                    target.fd.sync()
                }
            }
        }
    }
}
