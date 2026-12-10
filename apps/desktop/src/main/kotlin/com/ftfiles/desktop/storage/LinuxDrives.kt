package com.ftfiles.desktop.storage

import com.ftfiles.core.model.DriveInfo
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.StorageAccessState
import com.ftfiles.core.model.StorageKind
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class LinuxMountInfo(
    val mountId: String,
    val parentId: String,
    val majorMinor: String,
    val root: String,
    val mountPoint: String,
    val mountOptions: String,
    val fileSystem: String,
    val source: String,
    val superOptions: String,
)

/**
 * Reads the Linux kernel mount table rather than inferring volumes from
 * drive letters or from File.listRoots() (which returns only '/').
 */
object LinuxDrives {
    private val supportedFileSystems = setOf(
        "ext2", "ext3", "ext4", "xfs", "btrfs", "zfs",
        "vfat", "exfat", "ntfs", "ntfs3", "ntfs-3g", "fuseblk",
        "cifs", "smb3", "nfs", "nfs4", "sshfs", "fuse.sshfs",
        "overlay",
    )
    private val networkFileSystems = setOf("cifs", "smb3", "nfs", "nfs4", "sshfs", "fuse.sshfs")
    private val internalMountPrefixes = listOf("/", "/home", "/usr", "/var", "/opt", "/boot")

    suspend fun enumerate(): List<DriveInfo> = withContext(Dispatchers.IO) {
        enumerateFromMountInfo(File("/proc/self/mountinfo").readText(Charsets.UTF_8))
    }

    internal fun enumerateFromMountInfo(
        mountInfoText: String,
        sysDevRoot: File = File("/sys/dev/block"),
    ): List<DriveInfo> {
        return parseMountInfo(mountInfoText)
            .asReversed() // later mountinfo records represent the visible mount over an earlier mount
            .distinctBy { it.mountPoint }
            .filter(::isSupportedMount)
            .mapNotNull { mount ->
                val path = Paths.get(mount.mountPoint)
                if (!Files.isDirectory(path)) return@mapNotNull null
                val fileStore = runCatching { Files.getFileStore(path) }.getOrNull()
                    ?: return@mapNotNull null
                val removable = isRemovableDevice(mount.majorMinor, sysDevRoot)
                val network = mount.fileSystem in networkFileSystems
                val kind = when {
                    network -> StorageKind.NETWORK
                    internalMountPrefixes.any { prefix ->
                        mount.mountPoint == prefix ||
                            (prefix != "/" && mount.mountPoint.startsWith("$prefix/"))
                    } -> StorageKind.INTERNAL
                    else -> StorageKind.EXTERNAL_VOLUME
                }
                val readable = Files.isReadable(path)
                val writable = Files.isWritable(path)
                val access = when {
                    !readable -> StorageAccessState.UNAVAILABLE
                    writable -> StorageAccessState.READ_WRITE
                    else -> StorageAccessState.READ_ONLY
                }
                val label = when (mount.mountPoint) {
                    "/" -> "Root filesystem"
                    else -> mount.mountPoint.trimEnd('/').substringAfterLast('/').ifBlank { mount.mountPoint }
                }
                DriveInfo(
                    id = "linux:${mount.majorMinor}:${mount.mountPoint}",
                    letter = '?', // Linux mounts have paths, not drive letters.
                    label = label,
                    kind = kind,
                    rootLocator = mount.mountPoint,
                    providerId = Providers.FILE,
                    totalBytes = fileStore.totalSpace.takeIf { it >= 0L },
                    freeBytes = fileStore.usableSpace.takeIf { it >= 0L },
                    filesystem = mount.fileSystem,
                    isRemovable = removable,
                    accessState = access,
                )
            }
            .sortedWith(compareBy<DriveInfo> { it.rootLocator != "/" }.thenBy { it.rootLocator.lowercase() })
    }

    internal fun parseMountInfo(text: String): List<LinuxMountInfo> =
        text.lineSequence().mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull null
            val fields = line.split(' ')
            val separator = fields.indexOf("-")
            if (separator < 6 || fields.size < separator + 4) return@mapNotNull null
            val mountPoint = decodeMountField(fields[4]) ?: return@mapNotNull null
            val root = decodeMountField(fields[3]) ?: return@mapNotNull null
            val source = decodeMountField(fields[separator + 2]) ?: return@mapNotNull null
            if (!mountPoint.startsWith("/") || mountPoint.contains('\u0000')) return@mapNotNull null
            LinuxMountInfo(
                mountId = fields[0],
                parentId = fields[1],
                majorMinor = fields[2],
                root = root,
                mountPoint = mountPoint,
                mountOptions = fields[5],
                fileSystem = fields[separator + 1],
                source = source,
                superOptions = fields[separator + 3],
            )
        }.toList()

    internal fun decodeMountField(value: String): String? {
        val decoded = Regex("""\\([0-7]{3})""").replace(value) { match ->
            match.groupValues[1].toInt(8).toChar().toString()
        }
        return decoded.takeUnless { it.contains('\u0000') }
    }

    internal fun isSupportedMount(mount: LinuxMountInfo): Boolean =
        mount.mountPoint == "/" || mount.fileSystem in supportedFileSystems

    private fun isRemovableDevice(deviceId: String, sysDevRoot: File): Boolean {
        val device = File(sysDevRoot, deviceId)
        val real = runCatching { device.canonicalFile }.getOrNull() ?: return false
        var cursor: File? = real
        repeat(8) {
            val candidate = cursor ?: return false
            val removable = File(candidate, "removable")
            if (removable.isFile) {
                return runCatching { removable.readText().trim() == "1" }.getOrDefault(false)
            }
            cursor = candidate.parentFile
        }
        return false
    }

    internal fun isNetworkFileSystem(fileSystem: String): Boolean =
        fileSystem in networkFileSystems

    internal fun displayIdentifier(drive: DriveInfo): String =
        if (drive.letter.isLetter()) drive.letterLabel else drive.rootLocator
}
