package com.ftfiles.desktop.storage

/** Host operating-system family for platform-specific Desktop adapters. */
enum class DesktopOs {
    WINDOWS,
    LINUX,
    MACOS,
    OTHER,
}

object DesktopPlatform {
    val current: DesktopOs by lazy {
        val name = System.getProperty("os.name", "").lowercase()
        when {
            name.contains("windows") -> DesktopOs.WINDOWS
            name.contains("linux") -> DesktopOs.LINUX
            name.contains("mac") || name.contains("darwin") -> DesktopOs.MACOS
            else -> DesktopOs.OTHER
        }
    }

    val isWindows: Boolean get() = current == DesktopOs.WINDOWS
    val isLinux: Boolean get() = current == DesktopOs.LINUX
}
