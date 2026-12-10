package com.ftfiles.desktop.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinuxDrivesTest {
    @Test
    fun parsesMountInfoAndDecodesSpacesAndBackslashes() {
        val text = listOf(
            "36 25 8:1 / / rw,relatime - ext4 /dev/sda1 rw",
            "37 36 8:1 / /run/media/arc/USB\\040Drive rw,nosuid - exfat /dev/sdb1 rw",
            "38 36 0:42 / /mnt/ssh\\134share rw,relatime - fuse.sshfs user@host:/share rw",
        ).joinToString("\n")

        val mounts = LinuxDrives.parseMountInfo(text)
        assertEquals(3, mounts.size)
        assertEquals("/", mounts[0].mountPoint)
        assertEquals("/run/media/arc/USB Drive", mounts[1].mountPoint)
        assertEquals("/mnt/ssh\\share", mounts[2].mountPoint)
        assertEquals("fuse.sshfs", mounts[2].fileSystem)
    }

    @Test
    fun ignoresMalformedAndNonAbsoluteMountEntries() {
        val text = listOf(
            "not a mount record",
            "36 25 8:1 / relative rw,relatime - ext4 /dev/sda1 rw",
            "37 36 8:1 / /mnt/data rw,relatime - ext4 /dev/sda1 rw",
        ).joinToString("\n")
        val mounts = LinuxDrives.parseMountInfo(text)
        assertEquals(1, mounts.size)
        assertEquals("/mnt/data", mounts.single().mountPoint)
    }

    @Test
    fun filtersVirtualSystemFilesystemsButKeepsRoot() {
        val mounts = LinuxDrives.parseMountInfo(
            listOf(
                "1 0 0:1 / / rw,relatime - overlay overlay rw",
                "2 1 0:2 / /proc rw,nosuid - proc proc rw",
                "3 1 0:3 / /sys rw,nosuid - sysfs sysfs rw",
                "4 1 8:1 / /mnt/data rw,relatime - ext4 /dev/sda1 rw",
            ).joinToString("\n"),
        )
        val visible = mounts.filter { LinuxDrives.isSupportedMount(it) }
        assertEquals(listOf("/", "/mnt/data"), visible.map { it.mountPoint })
        assertFalse(visible.any { it.fileSystem == "proc" || it.fileSystem == "sysfs" })
    }

    @Test
    fun mapsMountKindAndNetworkFilesystems() {
        val network = LinuxMountInfo("1","0","0:1","/","/mnt/share","rw","nfs4","server:/share","rw")
        val local = LinuxMountInfo("2","0","8:1","/","/mnt/data","rw","ext4","/dev/sda1","rw")
        assertEquals(true, LinuxDrives.isNetworkFileSystem(network.fileSystem))
        assertEquals(false, LinuxDrives.isNetworkFileSystem(local.fileSystem))
    }
}
