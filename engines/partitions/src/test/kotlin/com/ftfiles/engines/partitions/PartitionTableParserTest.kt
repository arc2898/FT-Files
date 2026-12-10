package com.ftfiles.engines.partitions

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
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

    private fun refreshGptCrcs(bytes: ByteArray) {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val headerOffset = 512
        val entryStart = 1024
        val entryCount = buffer.getInt(headerOffset + 80)
        val entrySize = buffer.getInt(headerOffset + 84)
        val arrayLength = entryCount * entrySize
        val arrayCrc = CRC32().apply { update(bytes, entryStart, arrayLength) }.value
        buffer.putInt(headerOffset + 88, arrayCrc.toInt())

        val headerSize = buffer.getInt(headerOffset + 12)
        val headerBytes = bytes.copyOfRange(headerOffset, headerOffset + headerSize)
        headerBytes.fill(0, 16, 20)
        val headerCrc = CRC32().apply { update(headerBytes) }.value
        buffer.putInt(headerOffset + 16, headerCrc.toInt())
    }

    private fun gptImage(): ByteArray {
        val sector = 512
        val bytes = ByteArray(sector * 4)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val header = sector
        "EFI PART".forEachIndexed { i, c -> bytes[header + i] = c.code.toByte() }
        buffer.putInt(header + 12, 92)
        buffer.putLong(header + 24, 1)
        buffer.putLong(header + 32, 100)
        buffer.putLong(header + 40, 34)
        buffer.putLong(header + 48, 4095)
        buffer.putLong(header + 72, 2)
        buffer.putInt(header + 80, 1)
        buffer.putInt(header + 84, 128)

        val entryBase = sector * 2
        val guidBytes = byteArrayOf(
            0xAF.toByte(), 0x3D.toByte(), 0xC6.toByte(), 0x0F,
            0x83.toByte(), 0x84.toByte(), 0x72.toByte(), 0x47,
            0x8E.toByte(), 0x79, 0x3D, 0x69, 0xD8.toByte(), 0x47, 0x7D, 0xE4.toByte(),
        )
        System.arraycopy(guidBytes, 0, bytes, entryBase, 16)
        buffer.putLong(entryBase + 32, 2048)
        buffer.putLong(entryBase + 40, 4095)
        val name = "rootfs"
        name.forEachIndexed { i, c ->
            bytes[entryBase + 56 + i * 2] = c.code.toByte()
            bytes[entryBase + 57 + i * 2] = 0
        }
        bytes[510] = 0x55
        bytes[511] = 0xAA.toByte()
        bytes[446 + 4] = 0xEE.toByte()
        refreshGptCrcs(bytes)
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

    @Test fun parsesGptWithValidCrcs() {
        val info = PartitionTableParser.parse(gptImage())
        assertEquals(PartitionTableKind.GPT, info.kind)
        assertEquals(1, info.entries.size)
        val entry = info.entries[0]
        assertEquals("rootfs", entry.label)
        assertEquals("Linux filesystem", entry.typeName)
        assertEquals("0FC63DAF-8483-4772-8E79-3D69D8477DE4", entry.typeCode)
        assertEquals(2048L, entry.firstLba)
        assertEquals(2048L, entry.sectorCount)
        assertTrue(info.warnings.isEmpty())
    }

    @Test fun warnsWhenHeaderOrEntryArrayChecksumIsInvalid() {
        val headerDamaged = gptImage()
        headerDamaged[512 + 40] = (headerDamaged[512 + 40].toInt() xor 0x01).toByte()
        val headerInfo = PartitionTableParser.parse(headerDamaged)
        assertTrue(headerInfo.warnings.any { it.contains("header CRC32 mismatch") })

        val arrayDamaged = gptImage()
        arrayDamaged[1024 + 56] = 'X'.code.toByte()
        val arrayInfo = PartitionTableParser.parse(arrayDamaged)
        assertTrue(arrayInfo.warnings.any { it.contains("entry-array CRC32 mismatch") })
    }

    @Test fun skipsInvalidGptLbaRanges() {
        val damaged = gptImage()
        val buffer = ByteBuffer.wrap(damaged).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putLong(1024 + 32, 5000)
        buffer.putLong(1024 + 40, 4095)
        refreshGptCrcs(damaged)

        val info = PartitionTableParser.parse(damaged)
        assertTrue(info.entries.isEmpty())
        assertTrue(info.warnings.any { it.contains("invalid LBA range") })
    }

    @Test fun partitionByteSizesSaturateInsteadOfWrapping() {
        val entry = PartitionEntry(
            index = 1,
            label = null,
            typeName = "test",
            typeCode = "test",
            firstLba = Long.MAX_VALUE,
            sectorCount = Long.MAX_VALUE,
            sectorSize = 4096,
        )
        assertEquals(Long.MAX_VALUE, entry.startByte)
        assertEquals(Long.MAX_VALUE, entry.sizeBytes)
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
