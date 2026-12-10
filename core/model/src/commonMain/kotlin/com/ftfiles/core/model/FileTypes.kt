package com.ftfiles.core.model

enum class FileCategory(val title: String) {
    IMAGES("Images"),
    VIDEOS("Videos"),
    AUDIO("Music"),
    DOCUMENTS("Documents"),
    ARCHIVES("Archives"),
    APK("APKs"),
    OTHER("Other"),
}

/**
 * Extension/MIME classification. Pure and deterministic so it can be unit-tested.
 * A guess from the file name extension is labelled as such by callers.
 */
object FileTypes {

    val archiveExtensions: Set<String> = setOf(
        "zip", "7z", "tar", "gz", "tgz", "bz2", "xz", "zst", "rar",
    )

    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif", "heic", "heif", "svg")
    private val videoExtensions = setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "ts", "m4v")
    private val audioExtensions = setOf("mp3", "aac", "ogg", "wav", "flac", "m4a", "opus")
    private val documentExtensions = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "txt", "md", "rtf",
    )

    fun extensionOf(name: String): String =
        name.substringAfterLast('.', "").lowercase().takeIf { it.isNotEmpty() && it.length <= 8 } ?: ""

    fun categoryFor(name: String, mimeType: String? = null): FileCategory {
        val ext = extensionOf(name)
        val mime = mimeType?.lowercase()
        return when {
            ext in imageExtensions || mime?.startsWith("image/") == true -> FileCategory.IMAGES
            ext in videoExtensions || mime?.startsWith("video/") == true -> FileCategory.VIDEOS
            ext in audioExtensions || mime?.startsWith("audio/") == true -> FileCategory.AUDIO
            ext == "apk" || mime == "application/vnd.android.package-archive" -> FileCategory.APK
            ext in archiveExtensions -> FileCategory.ARCHIVES
            ext in documentExtensions || mime?.startsWith("text/") == true ||
                mime?.startsWith("application/pdf") == true ||
                mime?.contains("officedocument") == true ||
                mime?.contains("opendocument") == true -> FileCategory.DOCUMENTS
            else -> FileCategory.OTHER
        }
    }

    /** Best-effort MIME type from extension. Null when unknown — callers must not invent one. */
    fun mimeForExtension(ext: String): String? = when (ext.lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        "avif" -> "image/avif"
        "svg" -> "image/svg+xml"
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "avi" -> "video/x-msvideo"
        "mov" -> "video/quicktime"
        "3gp" -> "video/3gpp"
        "mp3" -> "audio/mpeg"
        "aac" -> "audio/aac"
        "ogg" -> "audio/ogg"
        "wav" -> "audio/x-wav"
        "flac" -> "audio/flac"
        "m4a" -> "audio/mp4"
        "opus" -> "audio/opus"
        "pdf" -> "application/pdf"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "odt" -> "application/vnd.oasis.opendocument.text"
        "ods" -> "application/vnd.oasis.opendocument.spreadsheet"
        "odp" -> "application/vnd.oasis.opendocument.presentation"
        "txt" -> "text/plain"
        "md" -> "text/markdown"
        "zip" -> "application/zip"
        "7z" -> "application/x-7z-compressed"
        "tar" -> "application/x-tar"
        "gz", "tgz" -> "application/gzip"
        "bz2" -> "application/x-bzip2"
        "xz" -> "application/x-xz"
        "zst" -> "application/zstd"
        "rar" -> "application/vnd.rar"
        "apk" -> "application/vnd.android.package-archive"
        "json" -> "application/json"
        "csv" -> "text/csv"
        "html" -> "text/html"
        else -> null
    }

    fun isArchive(name: String): Boolean = extensionOf(name) in archiveExtensions

    fun isImage(name: String, mimeType: String? = null): Boolean =
        categoryFor(name, mimeType) == FileCategory.IMAGES

    fun isVideo(name: String, mimeType: String? = null): Boolean =
        categoryFor(name, mimeType) == FileCategory.VIDEOS

    fun isPdf(name: String, mimeType: String? = null): Boolean =
        extensionOf(name) == "pdf" || mimeType == "application/pdf"
}
