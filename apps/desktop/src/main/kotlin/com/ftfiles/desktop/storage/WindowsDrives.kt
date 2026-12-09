package com.ftfiles.desktop.storage

import com.ftfiles.core.model.DriveInfo
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.StorageAccessState
import com.ftfiles.core.model.StorageKind
import java.io.File
import java.nio.file.FileStore
import java.nio.file.Files
import javax.swing.filechooser.FileSystemView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Real Windows volume enumeration.
 *
 * Windows already has genuine drive letters (C:, D:, …), so unlike the Android
 * build FT-Files does not invent virtual ones: [DriveInfo.letter] is the actual
 * Windows letter. Capacity and free space come from the JVM FileStore; labels,
 * filesystem names and drive types are enriched from Win32_LogicalDisk when
 * PowerShell is available. Nothing here is fabricated: unavailable values stay null.
 */
object WindowsDrives {

    private val fsView: FileSystemView by lazy { FileSystemView.getFileSystemView() }

    suspend fun enumerate(): List<DriveInfo> = withContext(Dispatchers.IO) {
        val roots = File.listRoots().filter { it.exists() }
        val enriched = enrichWithPowerShell()

        var fallbackLetter = 'A'
        roots.map { root ->
            val rawLetter = root.path.firstOrNull { it.isLetter() }?.uppercaseChar()
            val letter = rawLetter ?: generateSequence(fallbackLetter) { (it + 1).coerceAtMost('Z') }
                .first { candidate -> roots.none { it.path.firstOrNull()?.uppercaseChar() == candidate } }
                .also { fallbackLetter = (it + 1).coerceAtMost('Z') }
            val row = enriched["$letter:"]

            val store: FileStore? = runCatching { Files.getFileStore(root.toPath()) }.getOrNull()
            val total = store?.let { runCatching { it.totalSpace }.getOrNull() }?.takeIf { it > 0 }
            val free = store?.let { runCatching { it.usableSpace }.getOrNull() }?.takeIf { it >= 0 }

            val driveType = row?.get("DriveType")?.trim()?.toIntOrNull()
            val displayName = runCatching { fsView.getSystemDisplayName(root) }.getOrNull()
            val typeDescription = runCatching { fsView.getSystemTypeDescription(root) }.getOrNull()
            val volumeName = row?.get("VolumeName")?.trim()?.takeIf { it.isNotEmpty() }
            val label = volumeName
                ?: displayName?.substringBefore(" (")?.trim()?.takeIf { it.isNotEmpty() }
                ?: "$letter: drive"

            val readable = PowerShell.canList(root)
            val writable = runCatching { root.canWrite() }.getOrDefault(false)
            val filesystem = row?.get("FileSystem")?.trim()?.takeIf { it.isNotEmpty() }
                ?: store?.let { runCatching { it.type() }.getOrNull() }?.takeIf { it.matches(Regex("[A-Za-z0-9]{2,12}")) }

            DriveInfo(
                id = "win:$letter",
                letter = letter,
                label = label,
                kind = when (driveType) {
                    2 -> StorageKind.USB
                    4 -> StorageKind.NETWORK
                    5 -> StorageKind.EXTERNAL_VOLUME
                    else -> if (typeDescription?.contains("Removable", ignoreCase = true) == true) StorageKind.USB else StorageKind.INTERNAL
                },
                rootLocator = root.absolutePath,
                providerId = Providers.FILE,
                totalBytes = total ?: row?.get("Size")?.trim()?.toLongOrNull(),
                freeBytes = free ?: row?.get("FreeSpace")?.trim()?.toLongOrNull(),
                filesystem = filesystem,
                isRemovable = driveType == 2 || typeDescription?.contains("Removable", ignoreCase = true) == true,
                accessState = when {
                    !readable -> StorageAccessState.UNAVAILABLE
                    writable -> StorageAccessState.READ_WRITE
                    else -> StorageAccessState.READ_ONLY
                },
            )
        }
    }

    /** Win32_LogicalDisk rows keyed by "C:"; empty when PowerShell is unavailable. */
    private suspend fun enrichWithPowerShell(): Map<String, Map<String, String>> {
        val result = PowerShell.queryCsv(
            "Get-CimInstance Win32_LogicalDisk | Select-Object DeviceID,DriveType,VolumeName,FileSystem,Size,FreeSpace",
        )
        return result.rows
            .mapNotNull { row -> row["DeviceID"]?.trim()?.takeIf { it.isNotEmpty() }?.let { it to row } }
            .toMap()
    }

    /**
     * Standard user folders that actually exist on this machine, in display order.
     * Never invents a folder: missing ones are simply absent.
     */
    fun quickAccess(): List<Pair<String, File>> {
        val home = File(System.getProperty("user.home"))
        val candidates = listOf(
            "Desktop" to File(home, "Desktop"),
            "Documents" to File(home, "Documents"),
            "Downloads" to File(home, "Downloads"),
            "Pictures" to File(home, "Pictures"),
            "Music" to File(home, "Music"),
            "Videos" to File(home, "Videos"),
            "Home" to home,
        )
        return candidates.filter { (_, dir) -> dir.isDirectory && PowerShell.canList(dir) }
    }
}
