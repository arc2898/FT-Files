package com.ftfiles.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * FT-Files line-icon set. Hand-drawn stroke icons (1.7dp stroke on a 24dp grid)
 * so the app has one consistent visual language, independent of Material icon packs.
 * Screens reference icons by semantic id through [FtIconRegistry] so a future
 * icon pack can remap glyphs without touching call sites.
 */
private val StrokeColor = SolidColor(Color.Black)
private const val W = 1.7f

private fun strokeIcon(name: String, block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            fill = null,
            stroke = StrokeColor,
            strokeLineWidth = W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathFillType = PathFillType.NonZero,
        ) { block() }
    }.build()

private fun filledIcon(name: String, block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = SolidColor(Color.Black)) { block() }
    }.build()

object FtIcons {
    val BuiltinHome: ImageVector = strokeIcon("home") {
        moveTo(4f, 11f); lineTo(12f, 4f); lineTo(20f, 11f)
        moveTo(6f, 9.5f); lineTo(6f, 19f); horizontalLineTo(18f); verticalLineTo(9.5f)
        moveTo(10f, 19f); verticalLineTo(14.5f); horizontalLineTo(14f); verticalLineTo(19f)
    }
    val Home: ImageVector get() = FtIconRegistry.icon(FtIconIds.HOME)
    val BuiltinFolder: ImageVector = strokeIcon("folder") {
        moveTo(3.5f, 6f); curveTo(3.5f, 5.4f, 4f, 5f, 4.6f, 5f)
        horizontalLineTo(9.5f); lineTo(11.5f, 7.5f)
        horizontalLineTo(19.4f); curveTo(20f, 7.5f, 20.5f, 8f, 20.5f, 8.6f)
        verticalLineTo(17.5f); curveTo(20.5f, 18.4f, 19.9f, 19f, 19.1f, 19f)
        horizontalLineTo(4.9f); curveTo(4.1f, 19f, 3.5f, 18.4f, 3.5f, 17.5f); close()
    }
    val Folder: ImageVector get() = FtIconRegistry.icon(FtIconIds.FOLDER)
    val BuiltinSearch: ImageVector = strokeIcon("search") {
        moveTo(10.8f, 5f); curveTo(13.8f, 5f, 16.2f, 7.4f, 16.2f, 10.4f)
        curveTo(16.2f, 13.4f, 13.8f, 15.8f, 10.8f, 15.8f)
        curveTo(7.8f, 15.8f, 5.4f, 13.4f, 5.4f, 10.4f)
        curveTo(5.4f, 7.4f, 7.8f, 5f, 10.8f, 5f); close()
        moveTo(15f, 14.6f); lineTo(19.5f, 19.1f)
    }
    val Search: ImageVector get() = FtIconRegistry.icon(FtIconIds.SEARCH)
    val Grid: ImageVector = strokeIcon("grid") {
        rectRound(4.5f, 4.5f, 6.4f, 6.4f, 1.8f)
        rectRound(13.1f, 4.5f, 6.4f, 6.4f, 1.8f)
        rectRound(4.5f, 13.1f, 6.4f, 6.4f, 1.8f)
        rectRound(13.1f, 13.1f, 6.4f, 6.4f, 1.8f)
    }
    val List: ImageVector = strokeIcon("list") {
        moveTo(9f, 6.5f); horizontalLineTo(19.5f)
        moveTo(9f, 12f); horizontalLineTo(19.5f)
        moveTo(9f, 17.5f); horizontalLineTo(19.5f)
        moveTo(5.2f, 6.5f); horizontalLineTo(5.3f)
        moveTo(5.2f, 12f); horizontalLineTo(5.3f)
        moveTo(5.2f, 17.5f); horizontalLineTo(5.3f)
    }
    val BuiltinSliders: ImageVector = strokeIcon("settings") {
        moveTo(4f, 7f); horizontalLineTo(20f)
        moveTo(4f, 12f); horizontalLineTo(20f)
        moveTo(4f, 17f); horizontalLineTo(20f)
        moveTo(9f, 4.8f); curveTo(10.2f, 4.8f, 11.2f, 5.8f, 11.2f, 7f); curveTo(11.2f, 8.2f, 10.2f, 9.2f, 9f, 9.2f); curveTo(7.8f, 9.2f, 6.8f, 8.2f, 6.8f, 7f); curveTo(6.8f, 5.8f, 7.8f, 4.8f, 9f, 4.8f); close()
        moveTo(15.5f, 9.8f); curveTo(16.7f, 9.8f, 17.7f, 10.8f, 17.7f, 12f); curveTo(17.7f, 13.2f, 16.7f, 14.2f, 15.5f, 14.2f); curveTo(14.3f, 14.2f, 13.3f, 13.2f, 13.3f, 12f); curveTo(13.3f, 10.8f, 14.3f, 9.8f, 15.5f, 9.8f); close()
        moveTo(7.5f, 14.8f); curveTo(8.7f, 14.8f, 9.7f, 15.8f, 9.7f, 17f); curveTo(9.7f, 18.2f, 8.7f, 19.2f, 7.5f, 19.2f); curveTo(6.3f, 19.2f, 5.3f, 18.2f, 5.3f, 17f); curveTo(5.3f, 15.8f, 6.3f, 14.8f, 7.5f, 14.8f); close()
    }
    val Sliders: ImageVector get() = FtIconRegistry.icon(FtIconIds.SETTINGS)
    val BuiltinLock: ImageVector = strokeIcon("lock") {
        rectRound(5f, 10.5f, 14f, 9.5f, 2.4f)
        moveTo(8f, 10.5f); verticalLineTo(8f)
        curveTo(8f, 5.6f, 9.8f, 4f, 12f, 4f); curveTo(14.2f, 4f, 16f, 5.6f, 16f, 8f)
        verticalLineTo(10.5f)
        moveTo(12f, 13.8f); verticalLineTo(16.2f)
    }
    val Lock: ImageVector get() = FtIconRegistry.icon(FtIconIds.LOCK)
    val Shield: ImageVector = strokeIcon("shield") {
        moveTo(12f, 3.5f); lineTo(19f, 6f); verticalLineTo(11f)
        curveTo(19f, 15.5f, 16f, 18.5f, 12f, 20.5f)
        curveTo(8f, 18.5f, 5f, 15.5f, 5f, 11f); verticalLineTo(6f); close()
        moveTo(9.2f, 11.8f); lineTo(11.2f, 13.8f); lineTo(15f, 10f)
    }
    val Image: ImageVector = strokeIcon("image") {
        rectRound(4f, 4.5f, 16f, 15f, 2.2f)
        moveTo(15.5f, 9f); horizontalLineTo(15.6f)
        moveTo(4.8f, 17f); lineTo(9.5f, 12.5f); lineTo(12.5f, 15.5f); lineTo(15f, 13f); lineTo(19.2f, 17.2f)
    }
    val Video: ImageVector = strokeIcon("video") {
        rectRound(3.5f, 6f, 13f, 12f, 2.4f)
        moveTo(16.5f, 10.5f); lineTo(20.5f, 8f); verticalLineTo(16f); lineTo(16.5f, 13.5f)
    }
    val Music: ImageVector = strokeIcon("music") {
        moveTo(9f, 17.5f); verticalLineTo(6f); lineTo(18f, 4.5f); verticalLineTo(15.5f)
        moveTo(9f, 6f); horizontalLineTo(18f)
        moveTo(6.2f, 17.5f); curveTo(6.2f, 16.2f, 7.5f, 15.2f, 9f, 15.2f); curveTo(10.5f, 15.2f, 11.8f, 16.2f, 11.8f, 17.5f); curveTo(11.8f, 18.8f, 10.5f, 19.8f, 9f, 19.8f); curveTo(7.5f, 19.8f, 6.2f, 18.8f, 6.2f, 17.5f); close()
        moveTo(15.2f, 15.5f); curveTo(15.2f, 14.2f, 16.5f, 13.2f, 18f, 13.2f); curveTo(19.5f, 13.2f, 20.8f, 14.2f, 20.8f, 15.5f); curveTo(20.8f, 16.8f, 19.5f, 17.8f, 18f, 17.8f); curveTo(16.5f, 17.8f, 15.2f, 16.8f, 15.2f, 15.5f); close()
    }
    val Document: ImageVector = strokeIcon("document") {
        moveTo(7f, 4f); horizontalLineTo(13.5f); lineTo(17f, 7.5f); verticalLineTo(19f)
        curveTo(17f, 19.6f, 16.6f, 20f, 16f, 20f); horizontalLineTo(7f)
        curveTo(6.4f, 20f, 6f, 19.6f, 6f, 19f); verticalLineTo(5f)
        curveTo(6f, 4.4f, 6.4f, 4f, 7f, 4f); close()
        moveTo(13.5f, 4.5f); verticalLineTo(7.5f); horizontalLineTo(17f)
        moveTo(9f, 11.5f); horizontalLineTo(14f)
        moveTo(9f, 14.5f); horizontalLineTo(14f)
    }
    val Archive: ImageVector = strokeIcon("archive") {
        moveTo(4f, 20f); verticalLineTo(9f); lineTo(6.8f, 4f); horizontalLineTo(17.2f); lineTo(20f, 9f); verticalLineTo(20f); close()
        moveTo(4f, 10f); horizontalLineTo(20f)
        moveTo(10.2f, 14f); horizontalLineTo(13.8f)
    }
    val Usb: ImageVector = strokeIcon("usb") {
        moveTo(7f, 15f); curveTo(7f, 17.5f, 9f, 19f, 11.5f, 19.2f)
        moveTo(12.5f, 4f); verticalLineTo(12.5f)
        moveTo(12.5f, 8.5f); curveTo(12.5f, 10.5f, 14f, 11f, 15.8f, 11f)
        moveTo(17f, 8.5f); horizontalLineTo(17.1f)
        moveTo(8.5f, 7f); horizontalLineTo(8.6f)
        moveTo(7f, 15f); curveTo(5.5f, 14f, 4.5f, 12.5f, 4.5f, 10.5f)
        moveTo(4.5f, 10.5f); lineTo(6f, 9f)
    }
    val Drive: ImageVector = strokeIcon("drive") {
        rectRound(3f, 7f, 18f, 11f, 2.6f)
        moveTo(6.5f, 12.5f); horizontalLineTo(6.6f)
        moveTo(17.5f, 12.5f); horizontalLineTo(17.6f)
        moveTo(3f, 9.5f); horizontalLineTo(21f)
    }
    val Partition: ImageVector = strokeIcon("partition") {
        rectRound(3.5f, 7.5f, 17f, 9f, 1.8f)
        moveTo(9.3f, 7.5f); verticalLineTo(16.5f)
        moveTo(15f, 7.5f); verticalLineTo(16.5f)
    }
    val Disc: ImageVector = strokeIcon("disc") {
        moveTo(12f, 4f); curveTo(16.4f, 4f, 20f, 7.6f, 20f, 12f); curveTo(20f, 16.4f, 16.4f, 20f, 12f, 20f); curveTo(7.6f, 20f, 4f, 16.4f, 4f, 12f); curveTo(4f, 7.6f, 7.6f, 4f, 12f, 4f); close()
        moveTo(15f, 12f); curveTo(15f, 13.7f, 13.7f, 15f, 12f, 15f); curveTo(10.3f, 15f, 9f, 13.7f, 9f, 12f); curveTo(9f, 10.3f, 10.3f, 9f, 12f, 9f); curveTo(13.7f, 9f, 15f, 10.3f, 15f, 12f); close()
        moveTo(12f, 11.2f); horizontalLineTo(12.1f)
    }
    val Star: ImageVector = strokeIcon("star") {
        moveTo(12f, 4.5f); lineTo(14.1f, 9.2f); lineTo(19.2f, 9.9f); lineTo(15.4f, 13.4f); lineTo(16.4f, 18.5f); lineTo(12f, 16f); lineTo(7.6f, 18.5f); lineTo(8.6f, 13.4f); lineTo(4.8f, 9.9f); lineTo(9.9f, 9.2f); close()
    }
    val Clock: ImageVector = strokeIcon("clock") {
        moveTo(12f, 4.5f); curveTo(16.1f, 4.5f, 19.5f, 7.9f, 19.5f, 12f); curveTo(19.5f, 16.1f, 16.1f, 19.5f, 12f, 19.5f); curveTo(7.9f, 19.5f, 4.5f, 16.1f, 4.5f, 12f); curveTo(4.5f, 7.9f, 7.9f, 4.5f, 12f, 4.5f); close()
        moveTo(12f, 7.5f); verticalLineTo(12f); lineTo(15.2f, 13.8f)
    }
    val Download: ImageVector = strokeIcon("download") {
        moveTo(12f, 4f); verticalLineTo(14f)
        moveTo(8f, 10.5f); lineTo(12f, 14.5f); lineTo(16f, 10.5f)
        moveTo(5f, 17.5f); curveTo(5f, 18.9f, 6.1f, 20f, 7.5f, 20f); horizontalLineTo(16.5f); curveTo(17.9f, 20f, 19f, 18.9f, 19f, 17.5f)
    }
    val Trash: ImageVector = strokeIcon("trash") {
        moveTo(5f, 6.5f); horizontalLineTo(19f)
        moveTo(9.5f, 6.5f); verticalLineTo(5f); curveTo(9.5f, 4.4f, 10f, 4f, 10.6f, 4f); horizontalLineTo(13.4f); curveTo(14f, 4f, 14.5f, 4.4f, 14.5f, 5f); verticalLineTo(6.5f)
        moveTo(7f, 6.5f); lineTo(8f, 19f); curveTo(8f, 19.6f, 8.5f, 20f, 9.1f, 20f); horizontalLineTo(14.9f); curveTo(15.5f, 20f, 16f, 19.6f, 16f, 19f); lineTo(17f, 6.5f)
        moveTo(10.5f, 10f); verticalLineTo(16f)
        moveTo(13.5f, 10f); verticalLineTo(16f)
    }
    val Share: ImageVector = strokeIcon("share") {
        moveTo(12f, 15f); verticalLineTo(4f)
        moveTo(8.5f, 7f); lineTo(12f, 3.5f); lineTo(15.5f, 7f)
        moveTo(6f, 10f); curveTo(5f, 10f, 4.5f, 10.6f, 4.5f, 11.5f); verticalLineTo(18.5f); curveTo(4.5f, 19.3f, 5.1f, 20f, 5.9f, 20f); horizontalLineTo(18.1f); curveTo(18.9f, 20f, 19.5f, 19.3f, 19.5f, 18.5f); verticalLineTo(11.5f); curveTo(19.5f, 10.6f, 19f, 10f, 18f, 10f)
    }
    val Copy: ImageVector = strokeIcon("copy") {
        rectRound(9f, 9f, 11f, 11f, 2f)
        moveTo(5f, 16.5f); verticalLineTo(5.5f); curveTo(5f, 4.7f, 5.6f, 4f, 6.4f, 4f); horizontalLineTo(15.5f); curveTo(16.3f, 4f, 17f, 4.7f, 17f, 5.5f); verticalLineTo(9f)
    }
    val Scissors: ImageVector = strokeIcon("cut") {
        moveTo(8f, 8f); lineTo(19f, 19f)
        moveTo(8f, 16f); lineTo(19f, 5f)
        moveTo(5.5f, 8f); curveTo(5.5f, 6.6f, 6.6f, 5.5f, 8f, 5.5f); curveTo(9.4f, 5.5f, 10.5f, 6.6f, 10.5f, 8f); curveTo(10.5f, 9.4f, 9.4f, 10.5f, 8f, 10.5f); curveTo(6.6f, 10.5f, 5.5f, 9.4f, 5.5f, 8f); close()
        moveTo(5.5f, 16f); curveTo(5.5f, 14.6f, 6.6f, 13.5f, 8f, 13.5f); curveTo(9.4f, 13.5f, 10.5f, 14.6f, 10.5f, 16f); curveTo(10.5f, 17.4f, 9.4f, 18.5f, 8f, 18.5f); curveTo(6.6f, 18.5f, 5.5f, 17.4f, 5.5f, 16f); close()
    }
    val Pencil: ImageVector = strokeIcon("rename") {
        moveTo(5f, 19f); lineTo(5.4f, 15.5f); lineTo(15.5f, 5.4f); curveTo(16.3f, 4.6f, 17.6f, 4.6f, 18.4f, 5.4f); curveTo(19.2f, 6.2f, 19.2f, 7.5f, 18.4f, 8.3f); lineTo(8.5f, 18.4f); close()
        moveTo(14f, 7f); lineTo(17f, 10f)
    }
    val Plus: ImageVector = strokeIcon("plus") {
        moveTo(12f, 5f); verticalLineTo(19f)
        moveTo(5f, 12f); horizontalLineTo(19f)
    }
    val Check: ImageVector = strokeIcon("check") {
        moveTo(4.5f, 12.5f); lineTo(9.5f, 17.5f); lineTo(19.5f, 7f)
    }
    val Close: ImageVector = strokeIcon("close") {
        moveTo(6f, 6f); lineTo(18f, 18f)
        moveTo(18f, 6f); lineTo(6f, 18f)
    }
    val ChevronRight: ImageVector = strokeIcon("chevronRight") {
        moveTo(9.5f, 5.5f); lineTo(15.5f, 12f); lineTo(9.5f, 18.5f)
    }
    val ChevronDown: ImageVector = strokeIcon("chevronDown") {
        moveTo(5.5f, 9.5f); lineTo(12f, 15.5f); lineTo(18.5f, 9.5f)
    }
    val Back: ImageVector = strokeIcon("back") {
        moveTo(14f, 5.5f); lineTo(8f, 12f); lineTo(14f, 18.5f)
    }
    val ArrowUp: ImageVector = strokeIcon("arrowUp") {
        moveTo(12f, 19f); verticalLineTo(5.5f)
        moveTo(6.5f, 11f); lineTo(12f, 5.5f); lineTo(17.5f, 11f)
    }
    val More: ImageVector = filledIcon("more") {
        moveTo(12f, 8f); curveTo(13.1f, 8f, 14f, 8.9f, 14f, 10f); curveTo(14f, 11.1f, 13.1f, 12f, 12f, 12f); curveTo(10.9f, 12f, 10f, 11.1f, 10f, 10f); curveTo(10f, 8.9f, 10.9f, 8f, 12f, 8f); close()
        moveTo(12f, 14f); curveTo(13.1f, 14f, 14f, 14.9f, 14f, 16f); curveTo(14f, 17.1f, 13.1f, 18f, 12f, 18f); curveTo(10.9f, 18f, 10f, 17.1f, 10f, 16f); curveTo(10f, 14.9f, 10.9f, 14f, 12f, 14f); close()
        moveTo(12f, 2f); curveTo(13.1f, 2f, 14f, 2.9f, 14f, 4f); curveTo(14f, 5.1f, 13.1f, 6f, 12f, 6f); curveTo(10.9f, 6f, 10f, 5.1f, 10f, 4f); curveTo(10f, 2.9f, 10.9f, 2f, 12f, 2f); close()
    }
    val Info: ImageVector = strokeIcon("info") {
        moveTo(12f, 4.5f); curveTo(16.1f, 4.5f, 19.5f, 7.9f, 19.5f, 12f); curveTo(19.5f, 16.1f, 16.1f, 19.5f, 12f, 19.5f); curveTo(7.9f, 19.5f, 4.5f, 16.1f, 4.5f, 12f); curveTo(4.5f, 7.9f, 7.9f, 4.5f, 12f, 4.5f); close()
        moveTo(12f, 11f); verticalLineTo(16f)
        moveTo(12f, 8f); horizontalLineTo(12.1f)
    }
    val Warning: ImageVector = strokeIcon("warning") {
        moveTo(12f, 4.5f); lineTo(20f, 18.5f); curveTo(20.4f, 19.3f, 19.9f, 20f, 19f, 20f); horizontalLineTo(5f); curveTo(4.1f, 20f, 3.6f, 19.3f, 4f, 18.5f); close()
        moveTo(12f, 10f); verticalLineTo(14.5f)
        moveTo(12f, 17f); horizontalLineTo(12.1f)
    }
    val Menu: ImageVector = strokeIcon("menu") {
        moveTo(4.5f, 7f); horizontalLineTo(19.5f)
        moveTo(4.5f, 12f); horizontalLineTo(19.5f)
        moveTo(4.5f, 17f); horizontalLineTo(19.5f)
    }
    val Sort: ImageVector = strokeIcon("sort") {
        moveTo(8f, 5f); verticalLineTo(18f)
        moveTo(5.2f, 15.2f); lineTo(8f, 18f); lineTo(10.8f, 15.2f)
        moveTo(15.5f, 19f); verticalLineTo(6f)
        moveTo(12.7f, 8.8f); lineTo(15.5f, 6f); lineTo(18.3f, 8.8f)
    }
    val OpenExternal: ImageVector = strokeIcon("openExternal") {
        moveTo(9.5f, 5f); horizontalLineTo(5f); curveTo(4.4f, 5f, 4f, 5.4f, 4f, 6f); verticalLineTo(18f); curveTo(4f, 19.6f, 4.4f, 20f, 5f, 20f); horizontalLineTo(19f); curveTo(19.6f, 20f, 20f, 19.6f, 20f, 18f); verticalLineTo(13.5f)
        moveTo(13.5f, 4f); horizontalLineTo(20f); verticalLineTo(10.5f)
        moveTo(20f, 4f); lineTo(11f, 13f)
    }
    val Refresh: ImageVector = strokeIcon("refresh") {
        moveTo(19f, 10f); curveTo(18f, 6.6f, 15.3f, 4.5f, 12f, 4.5f); curveTo(7.9f, 4.5f, 4.5f, 7.9f, 4.5f, 12f); curveTo(4.5f, 16.1f, 7.9f, 19.5f, 12f, 19.5f); curveTo(15.2f, 19.5f, 17.8f, 17.9f, 18.9f, 15.5f)
        moveTo(19.3f, 5f); verticalLineTo(10f); horizontalLineTo(14.3f)
    }
    val Globe: ImageVector = strokeIcon("globe") {
        moveTo(12f, 4.5f); curveTo(16.1f, 4.5f, 19.5f, 7.9f, 19.5f, 12f); curveTo(19.5f, 16.1f, 16.1f, 19.5f, 12f, 19.5f); curveTo(7.9f, 19.5f, 4.5f, 16.1f, 4.5f, 12f); curveTo(4.5f, 7.9f, 7.9f, 4.5f, 12f, 4.5f); close()
        moveTo(4.8f, 9.5f); horizontalLineTo(19.2f)
        moveTo(4.8f, 14.5f); horizontalLineTo(19.2f)
        moveTo(12f, 4.5f); curveTo(10f, 7f, 9.2f, 9.4f, 9.2f, 12f); curveTo(9.2f, 14.6f, 10f, 17f, 12f, 19.5f); curveTo(14f, 17f, 14.8f, 14.6f, 14.8f, 12f); curveTo(14.8f, 9.4f, 14f, 7f, 12f, 4.5f); close()
    }
    val Cpu: ImageVector = strokeIcon("cpu") {
        rectRound(7f, 7f, 10f, 10f, 1.6f)
        moveTo(10f, 7f); verticalLineTo(4.5f)
        moveTo(14f, 7f); verticalLineTo(4.5f)
        moveTo(10f, 19.5f); verticalLineTo(17f)
        moveTo(14f, 19.5f); verticalLineTo(17f)
        moveTo(7f, 10f); horizontalLineTo(4.5f)
        moveTo(7f, 14f); horizontalLineTo(4.5f)
        moveTo(19.5f, 10f); horizontalLineTo(17f)
        moveTo(19.5f, 14f); horizontalLineTo(17f)
    }
    val App: ImageVector = strokeIcon("app") {
        moveTo(9f, 3.5f); lineTo(7f, 6f)
        moveTo(15f, 3.5f); lineTo(17f, 6f)
        moveTo(5.5f, 8f); curveTo(5.5f, 6.9f, 6.4f, 6f, 7.5f, 6f); horizontalLineTo(16.5f); curveTo(17.6f, 6f, 18.5f, 6.9f, 18.5f, 8f); verticalLineTo(17f); curveTo(18.5f, 18.1f, 17.6f, 19f, 16.5f, 19f); horizontalLineTo(7.5f); curveTo(6.4f, 19f, 5.5f, 18.1f, 5.5f, 17f); close()
        moveTo(9.3f, 12.5f); horizontalLineTo(9.4f)
        moveTo(14.6f, 12.5f); horizontalLineTo(14.7f)
        moveTo(9.5f, 16.5f); curveTo(10.8f, 15.2f, 13.2f, 15.2f, 14.5f, 16.5f)
    }
    val Key: ImageVector = strokeIcon("key") {
        moveTo(14.5f, 10.5f); curveTo(16.4f, 10.5f, 18f, 12.1f, 18f, 14f); curveTo(18f, 15.9f, 16.4f, 17.5f, 14.5f, 17.5f); curveTo(12.6f, 17.5f, 11f, 15.9f, 11f, 14f); curveTo(11f, 12.1f, 12.6f, 10.5f, 14.5f, 10.5f); close()
        moveTo(12.4f, 12.4f); lineTo(6f, 18.8f); curveTo(5.4f, 19.4f, 4.5f, 19f, 4.5f, 18.2f); verticalLineTo(16f); lineTo(7f, 16f); verticalLineTo(13.5f); lineTo(10.5f, 13.5f)
    }
    val Pause: ImageVector = strokeIcon("pause") {
        moveTo(9f, 5f); verticalLineTo(19f)
        moveTo(15f, 5f); verticalLineTo(19f)
    }
    val Play: ImageVector = strokeIcon("play") {
        moveTo(12f, 4.5f); curveTo(16.1f, 4.5f, 19.5f, 7.9f, 19.5f, 12f); curveTo(19.5f, 16.1f, 16.1f, 19.5f, 12f, 19.5f); curveTo(7.9f, 19.5f, 4.5f, 16.1f, 4.5f, 12f); curveTo(4.5f, 7.9f, 7.9f, 4.5f, 12f, 4.5f); close()
        moveTo(10f, 8.5f); lineTo(16f, 12f); lineTo(10f, 15.5f); close()
    }
}

/** Small helper used by stroke icons: rounded rectangle sub-path. */
private fun androidx.compose.ui.graphics.vector.PathBuilder.rectRound(x: Float, y: Float, w: Float, h: Float, r: Float) {
    moveTo(x + r, y)
    horizontalLineTo(x + w - r)
    curveTo(x + w - r * 0.4f, y, x + w, y + r * 0.4f, x + w, y + r)
    verticalLineTo(y + h - r)
    curveTo(x + w, y + h - r * 0.4f, x + w - r * 0.4f, y + h, x + w - r, y + h)
    horizontalLineTo(x + r)
    curveTo(x + r * 0.4f, y + h, x, y + h - r * 0.4f, x, y + h - r)
    verticalLineTo(y + r)
    curveTo(x, y + r * 0.4f, x + r * 0.4f, y, x + r, y)
    close()
}

/** Semantic icon ids. Screens use these; packs map them to glyphs. */
object FtIconIds {
    const val HOME = "home"
    const val FOLDER = "folder"
    const val SEARCH = "search"
    const val GRID = "grid"
    const val LIST = "list"
    const val SETTINGS = "settings"
    const val LOCK = "lock"
    const val SHIELD = "shield"
    const val IMAGE = "image"
    const val VIDEO = "video"
    const val MUSIC = "music"
    const val DOCUMENT = "document"
    const val ARCHIVE = "archive"
    const val USB = "usb"
    const val DRIVE = "drive"
    const val PARTITION = "partition"
    const val DISC = "disc"
    const val STAR = "star"
    const val CLOCK = "clock"
    const val DOWNLOAD = "download"
    const val TRASH = "trash"
    const val SHARE = "share"
    const val COPY = "copy"
    const val CUT = "cut"
    const val RENAME = "rename"
    const val PLUS = "plus"
    const val CHECK = "check"
    const val CLOSE = "close"
    const val CHEVRON_RIGHT = "chevronRight"
    const val CHEVRON_DOWN = "chevronDown"
    const val BACK = "back"
    const val MORE = "more"
    const val INFO = "info"
    const val WARNING = "warning"
    const val MENU = "menu"
    const val SORT = "sort"
    const val OPEN_EXTERNAL = "openExternal"
    const val REFRESH = "refresh"
    const val GLOBE = "globe"
    const val CPU = "cpu"
    const val APP = "app"
    const val KEY = "key"
    const val PLAY = "play"
    const val PAUSE = "pause"
}

/**
 * Icon-pack registry. The built-in pack is the default and the fallback for
 * every unknown id. Future declarative packs (Milestone 7) register here.
 */
object FtIconRegistry {
    val BuiltinPack: Map<String, ImageVector> = mapOf(
        FtIconIds.HOME to FtIcons.BuiltinHome,
        FtIconIds.FOLDER to FtIcons.BuiltinFolder,
        FtIconIds.SEARCH to FtIcons.BuiltinSearch,
        FtIconIds.GRID to FtIcons.Grid,
        FtIconIds.LIST to FtIcons.List,
        FtIconIds.SETTINGS to FtIcons.BuiltinSliders,
        FtIconIds.LOCK to FtIcons.BuiltinLock,
        FtIconIds.SHIELD to FtIcons.Shield,
        FtIconIds.IMAGE to FtIcons.Image,
        FtIconIds.VIDEO to FtIcons.Video,
        FtIconIds.MUSIC to FtIcons.Music,
        FtIconIds.DOCUMENT to FtIcons.Document,
        FtIconIds.ARCHIVE to FtIcons.Archive,
        FtIconIds.USB to FtIcons.Usb,
        FtIconIds.DRIVE to FtIcons.Drive,
        FtIconIds.PARTITION to FtIcons.Partition,
        FtIconIds.DISC to FtIcons.Disc,
        FtIconIds.STAR to FtIcons.Star,
        FtIconIds.CLOCK to FtIcons.Clock,
        FtIconIds.DOWNLOAD to FtIcons.Download,
        FtIconIds.TRASH to FtIcons.Trash,
        FtIconIds.SHARE to FtIcons.Share,
        FtIconIds.COPY to FtIcons.Copy,
        FtIconIds.CUT to FtIcons.Scissors,
        FtIconIds.RENAME to FtIcons.Pencil,
        FtIconIds.PLUS to FtIcons.Plus,
        FtIconIds.CHECK to FtIcons.Check,
        FtIconIds.CLOSE to FtIcons.Close,
        FtIconIds.CHEVRON_RIGHT to FtIcons.ChevronRight,
        FtIconIds.CHEVRON_DOWN to FtIcons.ChevronDown,
        FtIconIds.BACK to FtIcons.Back,
        FtIconIds.MORE to FtIcons.More,
        FtIconIds.INFO to FtIcons.Info,
        FtIconIds.WARNING to FtIcons.Warning,
        FtIconIds.MENU to FtIcons.Menu,
        FtIconIds.SORT to FtIcons.Sort,
        FtIconIds.OPEN_EXTERNAL to FtIcons.OpenExternal,
        FtIconIds.REFRESH to FtIcons.Refresh,
        FtIconIds.GLOBE to FtIcons.Globe,
        FtIconIds.CPU to FtIcons.Cpu,
        FtIconIds.APP to FtIcons.App,
        FtIconIds.KEY to FtIcons.Key,
        FtIconIds.PLAY to FtIcons.Play,
        FtIconIds.PAUSE to FtIcons.Pause,
    )

    private var pack: Map<String, ImageVector> = BuiltinPack

    fun registerPack(mappings: Map<String, ImageVector>) {
        pack = BuiltinPack + mappings
    }

    fun resetToBuiltin() {
        pack = BuiltinPack
    }

    fun icon(semanticId: String): ImageVector = pack[semanticId] ?: FtIcons.Folder
}
