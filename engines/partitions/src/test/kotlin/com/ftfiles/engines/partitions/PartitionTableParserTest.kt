package com.ftfiles.engines.partitions

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartitionTableParserTest {

    private fun mbrImage(partitionType: Int = 0x83, firstLba: Int = 2048, sectors: Int = 102400): ByteArray {
        val bytes = ByteArray(512)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val base = 446
        bytes[base] = 0x80.toByte()
        bytes[base + 4] = partitionType.toByte()
        buffer.putInt(base + 8, firstLba)
        buffer.putInt(base + 12, sectors)
        bytes[510] = 0x55
        bytes[511] = 0xAA.toByte()
        return bytes
    }

    private fun gptImage(): ByteArray {
        val sector = 512
        val bytes = ByteArray(sector * 4)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        // Header at LBA1
        val header = sector
        "EFI PART".forEachIndexed { i, c -> bytes[header + i] = c.code.toByte() }
        buffer.putInt(header + 12, 92)
        buffer.putLong(header + 24, 1) // current LBA
        buffer.putLong(header + 32, 100) // backup LBA
        buffer.putLong(header + 40, 34) // first usable
        buffer.putLong(header + 48, 99) // last usable
        buffer.putLong(header + 72, 2) // entries LBA
        buffer.putInt(header + 80, 128) // num entries
        buffer.putInt(header + 84, 128) // entry size
        // One entry: Linux filesystem type GUID 0FC63DAF-8483-4772-8E79-3D69D8477DE4
        val entryBase = sector * 2
        val guidBytes = byteArrayOf(
            0xAF.toByte(), 0x3D.toByte(), 0xC6.toByte(), 0x0F,
            0x83.toByte(), 0x84.toByte(), 0x72.toByte(), 0x47,
            0x8E.toByte(), 0x79, 0x3D, 0x69, 0xD8.toByte(), 0x47, 0x7D, 0xE4.toByte(),
        )
        System.arraycopy(guidBytes, 0, bytes, entryBase, 16)
        buffer.putLong(entryBase + 32, 2048) // first LBA
        buffer.putLong(entryBase + 40, 4095) // last LBA
        val name = "rootfs"
        name.forEachIndexed { i, c ->
            bytes[entryBase + 56 + i * 2] = c.code.toByte()
            bytes[entryBase + 57 + i * 2] = 0
        }
        // Protective MBR so the image also looks plausible to other tools
        bytes[510] = 0x55
        bytes[511] = 0xAA.toByte()
        bytes[446 + 4] = 0xEE.toByte()
        return bytes
    }

    @Test fun parsesMbr() {
        val info = PartitionTableParser.parse(mbrImage())
        assertEquals(PartitionTableKind.MBR, info.kind)
        assertEquals(1, info.entries.size)
        val entry = info.entries[0]
        assertEquals("Linux filesystem", entry.typeName)
        assertEquals(2048L, entry.firstLba)
        assertEquals(102400L, entry.sectorCount)
        assertEquals(102400L * 512, entry.sizeBytes)
    }

    @Test fun parsesGpt() {
        val info = PartitionTableParser.parse(gptImage())
        assertEquals(PartitionTableKind.GPT, info.kind)
        assertEquals(1, info.entries.size)
        val entry = info.entries[0]
        assertEquals("rootfs", entry.label)
        assertEquals("Linux filesystem", entry.typeName)
        assertEquals("0FC63DAF-8483-4772-8E79-3D69D8477DE4", entry.typeCode)
        assertEquals(2048L, entry.firstLba)
        assertEquals(2048L, entry.sectorCount)
    }

    @Test fun corruptBytesDoNotCrash() {
        val info = PartitionTableParser.parse(byteArrayOf(1, 2, 3))
        assertEquals(PartitionTableKind.UNKNOWN, info.kind)
        assertTrue(info.warnings.isNotEmpty())
        val random = ByteArray(4096) { (it * 31 % 251).toByte() }
        val second = PartitionTableParser.parse(random)
        assertEquals(PartitionTableKind.UNKNOWN, second.kind)
    }

    @Test fun detectsFilesystemSignatures() {
        val fat = ByteArray(512)
        "FAT32   ".forEachIndexed { i, c -> fat[82 + i] = c.code.toByte() }
        assertNotNull(PartitionTableParser.detectFilesystemSignature(fat)?.contains("FAT32"))

        val ext = ByteArray(2048)
        ext[1080] = 0x53
        ext[1081] = 0xEF.toByte()
        assertTrue(PartitionTableParser.detectFilesystemSignature(ext)?.contains("ext") == true)

        val btrfs = ByteArray(512)
        "_BHRfS_M".forEachIndexed { i, c -> btrfs[64 + i] = c.code.toByte() }
        assertTrue(PartitionTableParser.detectFilesystemSignature(btrfs)?.contains("Btrfs") == true)

        assertNull(PartitionTableParser.detectFilesystemSignature(ByteArray(128)))
    }
}
