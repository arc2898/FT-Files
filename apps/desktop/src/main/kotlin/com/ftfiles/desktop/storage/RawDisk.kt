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
    val uniqueId: String = "",
    val serialNumber: String = "",
    val path: String = "",
) {
    /** A stable identifier reported by Windows; blank means this disk is not write-eligible. */
    val stableIdentity: String?
        get() = uniqueId.trim().takeIf { it.isNotEmpty() }?.let { "unique:$it" }
            ?: serialNumber.trim().takeIf { it.isNotEmpty() }?.let { "serial:$it" }
            ?: path.trim().takeIf { it.isNotEmpty() }?.let { "path:$it" }

    val isWriteEligible: Boolean
        get() = !isSystem && !isBoot && sizeBytes != null && stableIdentity != null
}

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
            "Get-Disk | Select-Object Number,FriendlyName,Size,BusType,PartitionStyle,OperationalStatus,IsSystem,IsBoot,UniqueId,SerialNumber,Path",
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
                uniqueId = row["UniqueId"]?.trim().orEmpty(),
                serialNumber = row["SerialNumber"]?.trim().orEmpty(),
                path = row["Path"]?.trim().orEmpty(),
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

    /** Validates the exact target and returns its sector-aligned image length. */
    internal fun validateImageWriteTarget(
        expectedDisk: PhysicalDisk,
        currentDisk: PhysicalDisk,
        confirmation: String,
        imageSizeBytes: Long,
    ): Long {
        require(expectedDisk.number >= 0) { "Invalid physical disk number" }
        require(confirmation.trim() == expectedDisk.number.toString()) {
            "Type the selected physical disk number to confirm this destructive write."
        }
        require(!expectedDisk.isSystem && !expectedDisk.isBoot) {
            "FT-Files refuses to write to a system or boot disk."
        }
        require(currentDisk.number == expectedDisk.number) {
            "The selected disk number changed. Refresh the disk list and confirm again."
        }
        require(!currentDisk.isSystem && !currentDisk.isBoot) {
            "Windows reports this disk as a system or boot disk. The write was blocked."
        }
        val expectedIdentity = expectedDisk.stableIdentity
            ?: throw IllegalArgumentException("Windows did not report a stable identifier for the selected disk. Writing is disabled.")
        val currentIdentity = currentDisk.stableIdentity
            ?: throw IllegalArgumentException("Windows no longer reports a stable identifier for the selected disk.")
        require(expectedIdentity.equals(currentIdentity, ignoreCase = true)) {
            "The selected physical disk identity changed. Refresh the list and confirm the new target."
        }
        val expectedSize = expectedDisk.sizeBytes
            ?: throw IllegalArgumentException("Windows did not report the selected disk capacity.")
        val currentSize = currentDisk.sizeBytes
            ?: throw IllegalArgumentException("Windows no longer reports the selected disk capacity.")
        require(expectedSize == currentSize) {
            "The selected disk capacity changed. Refresh the list before writing."
        }
        require(imageSizeBytes > 0L) { "Image is empty" }
        require(imageSizeBytes <= currentSize) {
            "Image ($imageSizeBytes bytes) is larger than the selected disk ($currentSize bytes)."
        }
        require(imageSizeBytes <= Long.MAX_VALUE - (SECTOR - 1)) {
            "Image is too large to calculate a sector-aligned write size."
        }
        val alignedSize = ((imageSizeBytes + SECTOR - 1) / SECTOR) * SECTOR
        require(alignedSize <= currentSize) {
            "The sector-aligned image size exceeds the selected disk capacity."
        }
        return alignedSize
    }

    /**
     * Re-queries Windows immediately before opening the raw handle, validates
     * stable disk identity/capacity and enforces the typed-number confirmation
     * at the writer boundary rather than trusting only the Compose dialog.
     */
    suspend fun writeImage(
        expectedDisk: PhysicalDisk,
        confirmation: String,
        image: File,
        onProgress: (written: Long, total: Long) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(image.isFile) { "Image not found: ${image.path}" }
            val total = image.length()
            val currentDisk = listDisks().firstOrNull { it.number == expectedDisk.number }
                ?: throw IllegalStateException("Windows no longer reports PhysicalDrive${expectedDisk.number}. Refresh the disk list.")
            val alignedSize = validateImageWriteTarget(
                expectedDisk = expectedDisk,
                currentDisk = currentDisk,
                confirmation = confirmation,
                imageSizeBytes = total,
            )
            RandomAccessFile("\\\\.\\PhysicalDrive${expectedDisk.number}", "rw").use { target ->
                RandomAccessFile(image, "r").use { source ->
                    require(source.length() == total) { "The image file changed before writing began." }
                    val buffer = ByteArray(4 * 1024 * 1024)
                    var written = 0L
                    var targetOffset = 0L
                    while (true) {
                        val read = source.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        written += read
                        require(written <= total) { "The image file grew while it was being written." }

                        // Physical-drive writes must be sector-aligned; only the final
                        // partial sector is padded. The complete aligned size was
                        // checked against the current target capacity above.
                        val padded = if (read % SECTOR == 0) read else ((read / SECTOR) + 1) * SECTOR
                        if (padded != read) buffer.fill(0, read, padded)
                        target.write(buffer, 0, padded)
                        targetOffset += padded
                        onProgress(written, total)
                    }
                    require(written == total) { "The image file changed or was truncated during writing." }
                    require(targetOffset == alignedSize) { "The aligned write length did not match the validated image size." }
                    target.fd.sync()
                }
            }
        }
    }
}
