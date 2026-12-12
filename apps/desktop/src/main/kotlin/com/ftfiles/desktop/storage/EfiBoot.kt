package com.ftfiles.desktop.storage

import java.io.File

/** A real EFI System Partition as Windows reports it. */
data class EfiSystemPartition(
    val diskNumber: Int,
    val partitionNumber: Int,
    val driveLetter: Char?,
    val sizeBytes: Long?,
    val label: String?,
    val filesystem: String?,
) {
    val isMounted: Boolean get() = driveLetter != null
    val root: File? get() = driveLetter?.let { File("$it:\\") }
}

/**
 * EFI System Partition access for boot-file maintenance (Windows, Linux,
 * systemd-boot, rEFInd, GRUB …).
 *
 * The ESP is a FAT32 partition; Windows can mount it with a drive letter when
 * the process is elevated, after which it is browsed and written like any
 * folder. Everything here is real OS state: partitions come from
 * Get-Partition/Get-Volume, mounting uses the Storage cmdlets, and failures
 * surface their actual Windows error text.
 */
object EfiBoot {

    /** GPT type GUID of the EFI System Partition. */
    const val ESP_GPT_TYPE = "{c12a7328-f81f-11d2-ba4b-00a0c93ec93b}"

    /** Typical ESP locations inside the partition. */
    val BOOT_DIRECTORIES = listOf("EFI", "boot", "grub", "loader", "refind", "systemd")

    suspend fun findPartitions(): Pair<List<EfiSystemPartition>, String?> {
        val script = """
            Get-Partition | Where-Object { ${'$'}_.GptType -eq '$ESP_GPT_TYPE' } | ForEach-Object {
              ${'$'}v = Get-Volume -Partition ${'$'} -ErrorAction SilentlyContinue
              [pscustomobject]@{
                DiskNumber = ${'$'}_.DiskNumber
                PartitionNumber = ${'$'}_.PartitionNumber
                DriveLetter = if (${'$'}_.DriveLetter) { ${'$'}_.DriveLetter } else { '' }
                Size = ${'$'}_.Size
                Label = if (${'$'}v) { ${'$'}v.FileSystemLabel } else { '' }
                FileSystem = if (${'$'}v) { ${'$'}v.FileSystem } else { '' }
              }
            }
        """.trimIndent()
        val result = PowerShell.queryCsv(script)
        if (result.error != null) return emptyList<EfiSystemPartition>() to result.error
        val list = result.rows.mapNotNull { row ->
            val disk = row["DiskNumber"]?.trim()?.toIntOrNull() ?: return@mapNotNull null
            val part = row["PartitionNumber"]?.trim()?.toIntOrNull() ?: return@mapNotNull null
            EfiSystemPartition(
                diskNumber = disk,
                partitionNumber = part,
                driveLetter = row["DriveLetter"]?.trim()?.firstOrNull { it.isLetter() },
                sizeBytes = row["Size"]?.trim()?.toLongOrNull(),
                label = row["Label"]?.trim()?.takeIf { it.isNotEmpty() },
                filesystem = row["FileSystem"]?.trim()?.takeIf { it.isNotEmpty() },
            )
        }
        return list to null
    }

    /** Mounts the ESP at [letter] (requires elevation). */
    suspend fun mount(esp: EfiSystemPartition, letter: Char): Result<String> {
        val target = "$letter:\\"
        if (File(target).exists() && esp.driveLetter == null) {
            return Result.failure(IllegalStateException("$target is already in use"))
        }
        return PowerShell.execute(
            "Add-PartitionAccessPath -DiskNumber ${esp.diskNumber} -PartitionNumber ${esp.partitionNumber} -AccessPath '$target' -ErrorAction Stop",
        ).map { "Mounted at $target" }
    }

    /** Unmounts the ESP from [letter] (requires elevation). */
    suspend fun unmount(esp: EfiSystemPartition, letter: Char): Result<String> {
        val target = "$letter:\\"
        return PowerShell.execute(
            "Remove-PartitionAccessPath -DiskNumber ${esp.diskNumber} -PartitionNumber ${esp.partitionNumber} -AccessPath '$target' -ErrorAction Stop",
        ).map { "Unmounted $target" }
    }

    /** First unused drive letter: Z: first (the conventional ESP letter here), then Y:…D:. */
    fun suggestLetter(inUse: Set<Char>): Char {
        val preferred = ('Z' downTo 'D')
        return preferred.firstOrNull { it !in inUse } ?: 'W'
    }

    /**
     * Copies the ESP tree into a timestamped folder (a plain, restorable backup).
     * Never overwrites an existing backup.
     */
    fun backupTo(destinationDir: File, root: File): File {
        require(root.isDirectory) { "ESP is not mounted: ${root.path}" }
        require(destinationDir.isDirectory) { "Destination is not a directory: ${destinationDir.path}" }
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.ROOT).format(java.util.Date())
        val target = File(destinationDir, "ESP-backup-$stamp")
        check(!target.exists()) { "Backup already exists: ${target.path}" }
        target.mkdirs()
        root.copyRecursively(target, overwrite = false)
        return target
    }

    /** Boot-related folders/files that actually exist at the ESP root. */
    fun bootEntries(root: File): List<File> {
        if (!root.isDirectory) return emptyList()
        return BOOT_DIRECTORIES.map { File(root, it) }.filter { it.exists() } +
            (root.listFiles() ?: emptyArray()).filter { it.isFile }
    }
}
