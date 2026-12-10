package com.ftfiles.desktop.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RawDiskSafetyTest {
    private fun disk(
        number: Int = 2,
        size: Long? = 16L * 1024 * 1024,
        isSystem: Boolean = false,
        isBoot: Boolean = false,
        uniqueId: String = "usb-disk-unique-id",
        serialNumber: String = "USB12345",
        path: String = "physical-disk-path",
    ) = PhysicalDisk(
        number = number,
        friendlyName = "Test USB",
        sizeBytes = size,
        busType = "USB",
        partitionStyle = "GPT",
        operationalStatus = "Online",
        isSystem = isSystem,
        isBoot = isBoot,
        uniqueId = uniqueId,
        serialNumber = serialNumber,
        path = path,
    )

    @Test
    fun acceptsSameSafeDiskAndReturnsSectorAlignedSize() {
        val selected = disk()
        val current = disk()
        assertEquals(
            1024L,
            RawDisk.validateImageWriteTarget(selected, current, "2", imageSizeBytes = 513L),
        )
    }

    @Test
    fun rejectsMissingOrIncorrectTypedConfirmation() {
        val target = disk()
        assertThrows(IllegalArgumentException::class.java) {
            RawDisk.validateImageWriteTarget(target, target, "3", imageSizeBytes = 512L)
        }
    }

    @Test
    fun refusesSystemAndBootDisksAtWriterBoundary() {
        val system = disk(isSystem = true)
        assertThrows(IllegalArgumentException::class.java) {
            RawDisk.validateImageWriteTarget(system, system, "2", imageSizeBytes = 512L)
        }
        val boot = disk(isBoot = true)
        assertThrows(IllegalArgumentException::class.java) {
            RawDisk.validateImageWriteTarget(boot, boot, "2", imageSizeBytes = 512L)
        }
    }

    @Test
    fun rejectsDiskIdentityOrCapacityChangesAfterSelection() {
        val selected = disk()
        val replaced = disk(uniqueId = "different-physical-disk")
        assertThrows(IllegalArgumentException::class.java) {
            RawDisk.validateImageWriteTarget(selected, replaced, "2", imageSizeBytes = 512L)
        }

        val resized = disk(size = 8L * 1024 * 1024)
        assertThrows(IllegalArgumentException::class.java) {
            RawDisk.validateImageWriteTarget(selected, resized, "2", imageSizeBytes = 512L)
        }
    }

    @Test
    fun rejectsUnidentifiedOrOversizedTargets() {
        val unidentified = disk(uniqueId = "", serialNumber = "", path = "")
        assertThrows(IllegalArgumentException::class.java) {
            RawDisk.validateImageWriteTarget(unidentified, unidentified, "2", imageSizeBytes = 512L)
        }

        val small = disk(size = 1024)
        assertThrows(IllegalArgumentException::class.java) {
            RawDisk.validateImageWriteTarget(small, small, "2", imageSizeBytes = 1025L)
        }
    }

    @Test
    fun rejectsZeroLengthImages() {
        val target = disk()
        assertThrows(IllegalArgumentException::class.java) {
            RawDisk.validateImageWriteTarget(target, target, "2", imageSizeBytes = 0L)
        }
    }
}
