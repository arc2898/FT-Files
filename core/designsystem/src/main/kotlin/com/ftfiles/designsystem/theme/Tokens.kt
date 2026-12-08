package com.ftfiles.designsystem.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Centralised spacing scale (4dp grid). Screens must use these, not magic numbers. */
object FtSpacing {
    val xxs: Dp = 4.dp
    val xs: Dp = 8.dp
    val sm: Dp = 12.dp
    val md: Dp = 16.dp
    val lg: Dp = 20.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
    val xxxl: Dp = 40.dp
}

/** Coordinated corner radii per spec §3.2. */
object FtRadii {
    val small: Dp = 10.dp
    val control: Dp = 12.dp
    val container: Dp = 16.dp
    val large: Dp = 22.dp
    val hero: Dp = 26.dp
}

object FtGlass {
    /** Translucent surface alpha in "full effects" mode. Content stays readable. */
    const val SURFACE_ALPHA_FULL = 0.72f
    const val SURFACE_ALPHA_REDUCED = 0.96f
    const val BORDER_ALPHA = 0.10f
}
