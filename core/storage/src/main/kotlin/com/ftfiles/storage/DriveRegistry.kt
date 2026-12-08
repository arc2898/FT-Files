package com.ftfiles.storage

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.StorageAccessState
import com.ftfiles.core.model.StorageKind
import java.io.File

/** Live snapshot of what this device actually allows FT-Files to do. Re-checked, never assumed. */
data class AccessSnapshot(
    val hasAllFilesAccess: Boolean,
    val hasMediaAccess: Boolean,
    val hasLegacyReadAccess: Boolean,
    val safTreeUri: String?,
    val sdkInt: Int,
) {
    /** Internal shared storage is browsable when all-files is granted, or a SAF tree covers it. */
    val canBrowseInternalFiles: Boolean get() = hasAllFilesAccess || safTreeUri != null
    val hasAnyBroadAccess: Boolean get() = hasAllFilesAccess || hasMediaAccess || safTreeUri != null
}

object AccessChecker {
    fun snapshot(context: Context, safTreeUri: String?): AccessSnapshot {
        val allFiles = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        val mediaPermission = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                context.checkSelfPermission(android.Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                    context.checkSelfPermission(android.Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
                    context.checkSelfPermission(android.Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
            else ->
                context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        val legacyRead = context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        return AccessSnapshot(
            hasAllFilesAccess = allFiles,
            hasMediaAccess = mediaPermission,
            hasLegacyReadAccess = legacyRead,
            safTreeUri = safTreeUri,
            sdkInt = Build.VERSION.SDK_INT,
        )
    }
}

/**
 * Enumerates real mounted volumes via StorageManager and assigns stable
 * virtual drive letters (A:, B:, C: …) in a deterministic order.
 * Letters are a display concept of FT-Files; Android has no drive letters.
 *
 * Only volumes Android reports are returned — disconnected devices never appear.
 */
object DriveRegistry {

    fun enumerate(
        context: Context,
        snapshot: AccessSnapshot,
        driveAccounts: List<Pair<String, String>> = emptyList(),
    ): List<DriveInfo> {
        val drives = mutableListOf<DriveInfo>()

        val volumes: List<StorageVolume> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            sm?.storageVolumes.orEmpty()
        } else {
            emptyList()
        }

        if (volumes.isNotEmpty()) {
            for (volume in volumes) {
                val directory: File? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) volume.directory else null
                val isPrimary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) volume.isPrimary else directory == Environment.getExternalStorageDirectory()
                val isRemovable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) volume.isRemovable else false
                val mounted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    volume.state == Environment.MEDIA_MOUNTED
                } else directory?.canRead() == true
                @Suppress("DEPRECATION")
                val label = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    volume.getDescription(context) ?: defaultLabel(isPrimary, directory)
                } else {
                    defaultLabel(isPrimary, directory)
                }
                val uuid: String? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    try { volume.uuid } catch (_: Exception) { null }
                } else null
                val rootPath = directory?.absolutePath ?: continue
                val id = "vol:" + (uuid ?: rootPath)
                val stat = runCatching { StatFs(rootPath) }.getOrNull()
                drives += DriveInfo(
                    id = id,
                    letter = 'A', // placeholder; assigned below
                    label = label,
                    kind = when {
                        isPrimary -> StorageKind.INTERNAL
                        isRemovable -> StorageKind.EXTERNAL_VOLUME
                        else -> StorageKind.EXTERNAL_VOLUME
                    },
                    rootLocator = rootPath,
                    providerId = Providers.FILE,
                    totalBytes = stat?.totalBytes?.takeIf { it > 0 },
                    freeBytes = stat?.availableBytes?.takeIf { it >= 0 },
                    filesystem = detectedFilesystem(rootPath),
                    isRemovable = isRemovable,
                    accessState = when {
                        !mounted -> StorageAccessState.UNAVAILABLE
                        snapshot.hasAllFilesAccess -> StorageAccessState.READ_WRITE
                        else -> StorageAccessState.PERMISSION_REQUIRED
                    },
                )
            }
        } else {
            // Pre-API30 fallback (minSdk guard): the primary external storage location.
            val root = Environment.getExternalStorageDirectory()
            val stat = runCatching { StatFs(root.absolutePath) }.getOrNull()
            drives += DriveInfo(
                id = "vol:primary",
                letter = 'A',
                label = "Internal storage",
                kind = StorageKind.INTERNAL,
                rootLocator = root.absolutePath,
                providerId = Providers.FILE,
                totalBytes = stat?.totalBytes?.takeIf { it > 0 },
                freeBytes = stat?.availableBytes?.takeIf { it >= 0 },
                filesystem = detectedFilesystem(root.absolutePath),
                isRemovable = false,
                accessState = if (snapshot.hasAllFilesAccess) StorageAccessState.READ_WRITE else StorageAccessState.PERMISSION_REQUIRED,
            )
        }

        // App-private storage is always really there and always accessible.
        val privateRoot = context.filesDir
        if (privateRoot != null) {
            val stat = runCatching { StatFs(privateRoot.absolutePath) }.getOrNull()
            drives += DriveInfo(
                id = "app-private",
                letter = 'A',
                label = "FT-Files private storage",
                kind = StorageKind.APP_PRIVATE,
                rootLocator = privateRoot.absolutePath,
                providerId = Providers.FILE,
                totalBytes = stat?.totalBytes?.takeIf { it > 0 },
                freeBytes = stat?.availableBytes?.takeIf { it >= 0 },
                filesystem = detectedFilesystem(privateRoot.absolutePath),
                isRemovable = false,
                accessState = StorageAccessState.READ_WRITE,
            )
        }

        // User-granted SAF tree presented as its own drive.
        snapshot.safTreeUri?.let { safUri ->
            val label = safTreeLabel(context, safUri) ?: "Selected folder"
            drives += DriveInfo(
                id = "saf:" + safUri.hashCode(),
                letter = 'A',
                label = label,
                kind = StorageKind.SAF_TREE,
                rootLocator = safUri,
                providerId = Providers.SAF_TREE,
                isRemovable = false,
                accessState = StorageAccessState.READ_WRITE,
            )
        }

        // Each connected Google Drive account mounts as its own network drive.
        driveAccounts.forEach { (accountId, label) ->
            drives += DriveInfo(
                id = "gdrive:$accountId",
                letter = 'A', // placeholder; assigned below
                label = label,
                kind = StorageKind.NETWORK,
                rootLocator = "gdrive:$accountId:root",
                providerId = Providers.GOOGLE_DRIVE,
                isRemovable = false,
                accessState = StorageAccessState.READ_WRITE,
            )
        }

        // Deterministic letter assignment: order is part of the stable identity.
        val sorted = drives.sortedWith(compareBy<DriveInfo> { driveOrder(it.kind) }.thenBy { it.label.lowercase() })
        return sorted.mapIndexed { index, drive ->
            drive.copy(letter = ('A' + index))
        }
    }

    private fun driveOrder(kind: StorageKind): Int = when (kind) {
        StorageKind.INTERNAL -> 0
        StorageKind.EXTERNAL_VOLUME -> 1
        StorageKind.USB -> 2
        StorageKind.SD_CARD -> 3
        StorageKind.SAF_TREE -> 4
        StorageKind.NETWORK -> 5
        StorageKind.APP_PRIVATE -> 9
    }

    private fun defaultLabel(isPrimary: Boolean, directory: File?): String = when {
        isPrimary -> "Internal storage"
        directory != null -> "External storage"
        else -> "Storage volume"
    }

    private fun safTreeLabel(context: Context, uriString: String): String? = try {
        val uri = android.net.Uri.parse(uriString)
        val docId = android.provider.DocumentsContract.getTreeDocumentId(uri)
        val docUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(uri, docId)
        context.contentResolver.query(
            docUri,
            arrayOf(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }

    /**
     * Best-effort filesystem type from the kernel mount table for [path].
     * Returns null when Android does not expose it — callers must show "not reported",
     * never guess. Reading /proc/self/mounts is permitted for the app's own view.
     */
    fun detectedFilesystem(path: String): String? = try {
        val mounts = File("/proc/self/mounts").readLines()
        var best: Pair<Int, String>? = null
        for (line in mounts) {
            val parts = line.split(' ')
            if (parts.size < 3) continue
            val mountPoint = parts[1].replace("\\040", " ")
            if (path == mountPoint || path.startsWith(mountPoint.trimEnd('/') + "/")) {
                if (best == null || mountPoint.length > best.first) {
                    best = mountPoint.length to parts[2]
                }
            }
        }
        best?.second?.takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }
}
