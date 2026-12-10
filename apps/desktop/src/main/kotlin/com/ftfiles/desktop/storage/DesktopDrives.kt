package com.ftfiles.desktop.storage

import com.ftfiles.core.model.DriveInfo
import java.io.File

/** Selects the real volume enumerator for the host OS without fabricating drives. */
object DesktopDrives {
    suspend fun enumerate(): List<DriveInfo> = when (DesktopPlatform.current) {
        DesktopOs.WINDOWS -> WindowsDrives.enumerate()
        DesktopOs.LINUX -> LinuxDrives.enumerate()
        DesktopOs.MACOS, DesktopOs.OTHER -> emptyList()
    }

    fun displayIdentifier(drive: DriveInfo): String =
        when (DesktopPlatform.current) {
            DesktopOs.WINDOWS -> drive.letterLabel
            DesktopOs.LINUX -> drive.rootLocator
            DesktopOs.MACOS, DesktopOs.OTHER -> drive.rootLocator
        }

    /** Common user folders that actually exist on the current host. */
    fun quickAccess(): List<Pair<String, File>> {
        val home = File(System.getProperty("user.home", ".")).absoluteFile
        val candidates = listOf(
            "Home" to home,
            "Desktop" to File(home, "Desktop"),
            "Documents" to File(home, "Documents"),
            "Downloads" to File(home, "Downloads"),
            "Pictures" to File(home, "Pictures"),
            "Music" to File(home, "Music"),
            "Videos" to File(home, "Videos"),
        )
        return candidates.distinctBy { it.second.absolutePath }
            .filter { it.second.isDirectory && it.second.canRead() }
    }
}
