package com.ftfiles.desktop.ui.common

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.io.File

/**
 * Decodes real image bytes through Skia (the Compose Desktop renderer).
 * Returns null for unsupported/corrupt files instead of inventing a placeholder.
 */
fun decodeImage(bytes: ByteArray): ImageBitmap? = runCatching {
    org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()

fun decodeImage(file: File): ImageBitmap? = runCatching {
    if (file.isFile && file.length() in 1..(256L * 1024 * 1024)) decodeImage(file.readBytes()) else null
}.getOrNull()

/**
 * Decodes an image with a real Skia blur applied. Used for the wallpaper
 * backdrop so translucent glass over it reads as frosted liquid glass
 * (Compose Desktop cannot blur the live content behind a surface, but the
 * wallpaper layer itself can genuinely be blurred).
 */
fun decodeBlurredImage(file: File, radius: Float = 26f): ImageBitmap? = runCatching {
    if (!file.isFile || file.length() !in 1..(256L * 1024 * 1024)) return null
    val image = org.jetbrains.skia.Image.makeFromEncoded(file.readBytes())
    val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(image.width, image.height)
    val paint = org.jetbrains.skia.Paint().apply {
        imageFilter = org.jetbrains.skia.ImageFilter.makeBlur(radius, radius, org.jetbrains.skia.FilterTileMode.CLAMP)
    }
    surface.canvas.drawImage(image, 0f, 0f, paint)
    surface.makeImageSnapshot().toComposeImageBitmap()
}.getOrNull()

/** Decodes an icon and composites it onto white (transparent PNGs stay legible). */
fun decodeIconOnWhite(file: File): ImageBitmap? = runCatching {
    if (!file.isFile) return null
    val image = org.jetbrains.skia.Image.makeFromEncoded(file.readBytes())
    val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(image.width, image.height)
    surface.canvas.clear(org.jetbrains.skia.Color.WHITE)
    surface.canvas.drawImage(image, 0f, 0f)
    surface.makeImageSnapshot().toComposeImageBitmap()
}.getOrNull()

val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif", "avif", "ico")
val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "wmv", "flv", "ts", "mpg", "mpeg")
