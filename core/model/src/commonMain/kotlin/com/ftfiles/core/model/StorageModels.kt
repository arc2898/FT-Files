package com.ftfiles.core.model

import kotlin.math.roundToLong
import kotlin.time.Clock

/**
 * Core storage domain models. Pure Kotlin — no Android dependencies, so these
 * types can be unit-tested on the JVM and shared by every module.
 *
 * A [FileEntry.locator] is an opaque, provider-specific token:
 *  - file provider: an absolute filesystem path, e.g. `/storage/emulated/0/Download`
 *  - SAF provider:  a `content://` document URI string
 * Callers must never assume a locator is a filesystem path unless the
 * provider id is [Providers.FILE].
 */
object Providers {
    const val FILE = "file"
    const val SAF_TREE = "saf-tree"
    const val MEDIA_STORE = "media-store"
    const val APP_PRIVATE = "app-private"
    const val GOOGLE_DRIVE = "google-drive"
    const val SHIZUKU = "shizuku"
}

enum class StorageAccessState {
    READ_WRITE,
    READ_ONLY,
    PERMISSION_REQUIRED,
    UNAVAILABLE,
}

enum class StorageKind {
    INTERNAL,
    EXTERNAL_VOLUME,
    USB,
    SD_CARD,
    SAF_TREE,
    APP_PRIVATE,
    NETWORK,
}

/** A storage volume as presented to the user, with a stable virtual drive letter. */
data class DriveInfo(
    /** Stable identity: volume UUID/path/provider key. Never regenerated per launch. */
    val id: String,
    /** Virtual FT-Files drive letter (display concept only, not an Android mount point). */
    val letter: Char,
    val label: String,
    val kind: StorageKind,
    /** Provider-specific root locator (path or content URI). */
    val rootLocator: String,
    val providerId: String,
    val totalBytes: Long? = null,
    val freeBytes: Long? = null,
    /** Filesystem name only when the platform actually reported it; otherwise null. */
    val filesystem: String? = null,
    val isRemovable: Boolean = false,
    val accessState: StorageAccessState = StorageAccessState.UNAVAILABLE,
) {
    val usedBytes: Long?
        get() = if (totalBytes != null && freeBytes != null) (totalBytes - freeBytes).coerceAtLeast(0) else null

    val letterLabel: String get() = "$letter:"
}

data class FileEntry(
    val name: String,
    val locator: String,
    val isDirectory: Boolean,
    val providerId: String,
    val sizeBytes: Long? = null,
    val lastModifiedMillis: Long? = null,
    /** MIME type from the provider, or an extension-based guess; never fabricated beyond that. */
    val mimeType: String? = null,
    val parentLocator: String? = null,
) {
    val extension: String
        get() = name.substringAfterLast('.', "").lowercase()
}

enum class StorageCapability {
    READ,
    WRITE,
    CREATE_DIRECTORY,
    RENAME,
    DELETE,
    RANDOM_ACCESS,
    RAW_BLOCK_ACCESS,
    FILESYSTEM_METADATA,
}

sealed interface StorageResult<out T> {
    data class Success<T>(val value: T) : StorageResult<T>
    data class Failure(val error: StorageError) : StorageResult<Nothing>

    fun isSuccess(): Boolean = this is Success

    fun valueOrNull(): T? = (this as? Success)?.value

    fun errorOrNull(): StorageError? = (this as? Failure)?.error
}

/** Typed, meaningful failures. UI must surface these — never swallow them silently. */
sealed class StorageError(val message: String) {
    data class PermissionDenied(val detail: String = "Permission denied") : StorageError(detail)
    data class NotFound(val locator: String) : StorageError("Not found: $locator")
    data class AlreadyExists(val name: String) : StorageError("Already exists: $name")
    data class ReadOnly(val detail: String = "Storage is read-only") : StorageError(detail)
    data class Unsupported(val operation: String) : StorageError("Unsupported operation: $operation")
    data class InsufficientSpace(val neededBytes: Long, val freeBytes: Long) :
        StorageError("Insufficient space: need ${SizeFormat.format(neededBytes)}, free ${SizeFormat.format(freeBytes)}")

    data class InvalidName(val name: String) : StorageError("Invalid name: $name")
    data class Disconnected(val detail: String = "Device disconnected") : StorageError(detail)
    data class Corrupt(val detail: String) : StorageError(detail)
    data class IoFailure(val detail: String) : StorageError(detail)
}

enum class OperationStatus { PENDING, RUNNING, COMPLETED, FAILED, CANCELLED }

enum class OperationType {
    COPY, MOVE, DELETE, RENAME, CREATE_DIRECTORY, EXTRACT, COMPRESS, IMAGE_WRITE, IMPORT, EXPORT
}

/** User-visible description of one background file operation (never fake progress). */
data class FileOperation(
    val id: String,
    val type: OperationType,
    val title: String,
    val sourceLabel: String? = null,
    val destinationLabel: String? = null,
    val status: OperationStatus = OperationStatus.PENDING,
    /** 0f..1f when the total size is known, null while indeterminate. */
    val progress: Float? = null,
    val errorMessage: String? = null,
    val startedAtMillis: Long = Clock.System.now().toEpochMilliseconds(),
    val finishedAtMillis: Long? = null,
)

/** Human-readable byte sizes. Binary units, one decimal place above 10 units. */
object SizeFormat {
    fun format(bytes: Long?): String {
        if (bytes == null || bytes < 0) return "Unknown"
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KiB", "MiB", "GiB", "TiB", "PiB")
        var value = bytes.toDouble()
        var unit = -1
        while (value >= 1024 && unit < units.lastIndex) {
            value /= 1024.0
            unit++
        }
        val displayValue = if (value >= 100.0) {
            value.roundToLong().toString()
        } else {
            val tenths = (value * 10.0).roundToLong()
            "${tenths / 10}.${tenths % 10}"
        }
        return "$displayValue ${units[unit]}"
    }

    fun formatToTotal(freeBytes: Long?, totalBytes: Long?): String {
        val total = format(totalBytes)
        val free = format(freeBytes)
        return if (totalBytes != null && freeBytes != null) {
            "${format(totalBytes - freeBytes)} used of $total · $free free"
        } else {
            "Capacity unavailable"
        }
    }
}
