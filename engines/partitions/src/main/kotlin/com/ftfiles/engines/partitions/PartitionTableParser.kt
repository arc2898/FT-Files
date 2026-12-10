package com.ftfiles.engines.partitions

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.zip.CRC32

enum class PartitionTableKind { GPT, MBR, GPT_PROTECTIVE_MBR, UNKNOWN }

private fun safeSectorProduct(sectors: Long, sectorSize: Int): Long {
    if (sectors <= 0L || sectorSize <= 0) return 0L
    if (sectors > Long.MAX_VALUE / sectorSize.toLong()) return Long.MAX_VALUE
    return sectors * sectorSize.toLong()
}

data class PartitionEntry(
    val index: Int,
    val label: String?,
    val typeName: String,
    /** GPT type GUID string, or MBR partition type code like "0x07". */
    val typeCode: String,
    val firstLba: Long,
    val sectorCount: Long,
    val sectorSize: Int,
    val attributes: Long = 0,
) {
    /** Saturates rather than wrapping if a corrupt value is constructed by a caller. */
    val startByte: Long get() = safeSectorProduct(firstLba, sectorSize)
    /** Saturates rather than wrapping if a corrupt value is constructed by a caller. */
    val sizeBytes: Long get() = safeSectorProduct(sectorCount, sectorSize)
}

data class PartitionTableInfo(
    val kind: PartitionTableKind,
    val sectorSize: Int,
    val entries: List<PartitionEntry>,
    val warnings: List<String>,
)

/**
 * Defensive GPT/MBR parser over a bounded byte prefix of a disk image.
 *
 * GPT header and entry-array CRC32 checks are verified whenever the supplied
 * prefix contains the complete structures. Truncated arrays are reported as
 * unverified, not treated as valid. All offsets and byte-size calculations
 * are overflow-checked; corrupt input yields warnings, never wrapped offsets.
 * This parser is read-only.
 */
object PartitionTableParser {

    private const val SECTOR_512 = 512
    private const val SECTOR_4096 = 4096
    private const val GPT_HEADER_MIN_SIZE = 92
    private const val MAX_GPT_ENTRIES = 1024
    private const val MAX_GPT_ENTRY_SIZE = 4096

    fun parse(prefix: ByteArray): PartitionTableInfo {
        val warnings = mutableListOf<String>()
        // GPT header ("EFI PART") sits at LBA1: offset 512 or 4096.
        val gptSectorSize = when {
            hasSignature(prefix, SECTOR_512, "EFI PART") -> SECTOR_512
            hasSignature(prefix, SECTOR_4096, "EFI PART") -> SECTOR_4096
            else -> 0
        }
        if (gptSectorSize != 0) {
            return parseGpt(prefix, gptSectorSize, warnings)
        }
        if (prefix.size >= SECTOR_512 && mbrSignatureOk(prefix)) {
            val mbr = parseMbr(prefix, SECTOR_512, warnings)
            val protective = mbr.entries.any { it.typeCode.equals("0xEE", ignoreCase = true) }
            return if (protective) {
                mbr.copy(
                    kind = PartitionTableKind.GPT_PROTECTIVE_MBR,
                    warnings = mbr.warnings + "The GPT header was not found in the supplied prefix; showing the protective MBR.",
                )
            } else {
                mbr
            }
        }
        warnings += "No MBR signature (0x55AA) or GPT header (\"EFI PART\") found in the supplied bytes."
        return PartitionTableInfo(PartitionTableKind.UNKNOWN, SECTOR_512, emptyList(), warnings)
    }

    private fun parseGpt(bytes: ByteArray, sectorSize: Int, warnings: MutableList<String>): PartitionTableInfo {
        val entries = mutableListOf<PartitionEntry>()
        return try {
            val headerOffset = sectorSize
            if (bytes.size < headerOffset + GPT_HEADER_MIN_SIZE) {
                throw IllegalArgumentException("GPT header is truncated in the supplied prefix")
            }

            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val headerSize = buffer.getInt(headerOffset + 12)
            if (headerSize !in GPT_HEADER_MIN_SIZE..sectorSize) {
                throw IllegalArgumentException("Invalid GPT header size: $headerSize")
            }
            if (headerOffset > bytes.size - headerSize) {
                throw IllegalArgumentException("Complete GPT header is not present in the supplied prefix")
            }

            val storedHeaderCrc = buffer.getInt(headerOffset + 16).toLong() and 0xFFFFFFFFL
            val headerForCrc = bytes.copyOfRange(headerOffset, headerOffset + headerSize)
            headerForCrc.fill(0, 16, 20)
            val actualHeaderCrc = crc32(headerForCrc, 0, headerForCrc.size)
            if (actualHeaderCrc != storedHeaderCrc) {
                warnings += "GPT header CRC32 mismatch (stored 0x${storedHeaderCrc.toString(16)}, calculated 0x${actualHeaderCrc.toString(16)})."
            }

            val currentLba = buffer.getLong(headerOffset + 24)
            val firstUsableLba = buffer.getLong(headerOffset + 40)
            val lastUsableLba = buffer.getLong(headerOffset + 48)
            val entriesLba = buffer.getLong(headerOffset + 72)
            val numEntries = buffer.getInt(headerOffset + 80)
            val entrySize = buffer.getInt(headerOffset + 84)
            val storedArrayCrc = buffer.getInt(headerOffset + 88).toLong() and 0xFFFFFFFFL

            if (currentLba != 1L) warnings += "GPT header current-LBA is $currentLba; expected primary header at LBA 1."
            if (firstUsableLba < 0 || lastUsableLba < firstUsableLba) {
                throw IllegalArgumentException("Invalid GPT usable-LBA range")
            }
            if (numEntries !in 1..MAX_GPT_ENTRIES) {
                throw IllegalArgumentException("Invalid GPT partition-entry count: $numEntries")
            }
            if (entrySize !in 128..MAX_GPT_ENTRY_SIZE || entrySize % 8 != 0) {
                throw IllegalArgumentException("Invalid GPT partition-entry size: $entrySize")
            }
            if (entriesLba < 2L) throw IllegalArgumentException("Invalid GPT partition-entry-array LBA: $entriesLba")

            val tableBytes = Math.multiplyExact(numEntries.toLong(), entrySize.toLong())
            val tableStart = Math.multiplyExact(entriesLba, sectorSize.toLong())
            val tableEnd = Math.addExact(tableStart, tableBytes)
            if (tableStart < 0L) throw IllegalArgumentException("GPT partition-entry-array offset overflowed")

            val tableFullyPresent = tableEnd <= bytes.size.toLong()
            if (tableFullyPresent) {
                val actualArrayCrc = crc32(bytes, tableStart.toInt(), tableBytes.toInt())
                if (actualArrayCrc != storedArrayCrc) {
                    warnings += "GPT partition-entry-array CRC32 mismatch (stored 0x${storedArrayCrc.toString(16)}, calculated 0x${actualArrayCrc.toString(16)})."
                }
            } else {
                warnings += "GPT partition-entry array is truncated in the supplied prefix; its CRC32 could not be verified."
            }

            val availableBytes = (bytes.size.toLong() - tableStart).coerceAtLeast(0L)
            val availableEntries = (availableBytes / entrySize.toLong())
                .coerceAtMost(numEntries.toLong())
                .toInt()
            if (availableEntries < numEntries) {
                warnings += "Only $availableEntries of $numEntries GPT entries fit in the supplied prefix."
            }

            for (i in 0 until availableEntries) {
                val relativeOffset = Math.multiplyExact(i.toLong(), entrySize.toLong())
                val offset = Math.addExact(tableStart, relativeOffset)
                if (offset < 0 || offset > bytes.size.toLong() - entrySize.toLong()) {
                    warnings += "GPT entry ${i + 1} is outside the supplied prefix; remaining entries not read."
                    break
                }
                val base = offset.toInt()
                val typeGuidBytes = bytes.copyOfRange(base, base + 16)
                if (typeGuidBytes.all { it == 0.toByte() }) continue
                val typeGuid = guidToString(typeGuidBytes)
                val firstLba = buffer.getLong(base + 32)
                val lastLba = buffer.getLong(base + 40)
                val attrs = buffer.getLong(base + 48)
                val name = readUtf16LeName(bytes, base + 56, 36)

                if (firstLba < firstUsableLba || lastLba < firstLba || lastLba > lastUsableLba) {
                    warnings += "GPT entry ${i + 1} has an invalid LBA range."
                    continue
                }
                val difference = lastLba - firstLba
                if (difference == Long.MAX_VALUE) {
                    warnings += "GPT entry ${i + 1} sector count overflows."
                    continue
                }
                val sectorCount = difference + 1L
                if (firstLba > Long.MAX_VALUE / sectorSize.toLong() ||
                    sectorCount > Long.MAX_VALUE / sectorSize.toLong()
                ) {
                    warnings += "GPT entry ${i + 1} byte offset or size overflows."
                    continue
                }

                entries += PartitionEntry(
                    index = i + 1,
                    label = name.ifBlank { null },
                    typeName = gptTypeName(typeGuid),
                    typeCode = typeGuid,
                    firstLba = firstLba,
                    sectorCount = sectorCount,
                    sectorSize = sectorSize,
                    attributes = attrs,
                )
            }
            PartitionTableInfo(PartitionTableKind.GPT, sectorSize, entries, warnings)
        } catch (e: Exception) {
            warnings += "GPT parse failed: ${e.message}"
            PartitionTableInfo(PartitionTableKind.GPT, sectorSize, entries, warnings)
        }
    }

    private fun crc32(bytes: ByteArray, offset: Int, length: Int): Long =
        CRC32().run {
            update(bytes, offset, length)
            value
        }

    private fun parseMbr(
        bytes: ByteArray,
        sectorSize: Int,
        warnings: MutableList<String>,
    ): PartitionTableInfo {
        val entries = mutableListOf<PartitionEntry>()
        return try {
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until 4) {
                val base = 446 + i * 16
                if (base + 16 > bytes.size) break
                val type = bytes[base + 4].toInt() and 0xFF
                if (type == 0) continue
                val firstLba = buffer.getInt(base + 8).toLong() and 0xFFFFFFFFL
                val sectorCount = buffer.getInt(base + 12).toLong() and 0xFFFFFFFFL
                entries += PartitionEntry(
                    index = i + 1,
                    label = null,
                    typeName = mbrTypeName(type),
                    typeCode = "0x%02X".format(type),
                    firstLba = firstLba,
                    sectorCount = sectorCount,
                    sectorSize = sectorSize,
                )
            }
            PartitionTableInfo(PartitionTableKind.MBR, sectorSize, entries, warnings)
        } catch (e: Exception) {
            warnings += "MBR parse failed: ${e.message}"
            PartitionTableInfo(PartitionTableKind.MBR, sectorSize, entries, warnings)
        }
    }

    private fun hasSignature(bytes: ByteArray, offset: Int, signature: String): Boolean {
        if (offset > bytes.size - signature.length) return false
        for (i in signature.indices) {
            if (bytes[offset + i] != signature[i].code.toByte()) return false
        }
        return true
    }

    private fun mbrSignatureOk(bytes: ByteArray): Boolean =
        bytes.size >= 512 && bytes[510] == 0x55.toByte() && bytes[511] == 0xAA.toByte()

    /** GPT GUIDs are mixed-endian: the first three fields are little-endian. */
    private fun guidToString(bytes16: ByteArray): String {
        require(bytes16.size == 16)
        val le = ByteBuffer.wrap(bytes16).order(ByteOrder.LITTLE_ENDIAN)
        val most = (le.getInt(0).toLong() and 0xFFFFFFFFL) shl 32 or
            ((le.getShort(4).toInt() and 0xFFFF).toLong() shl 16) or
            ((le.getShort(6).toInt() and 0xFFFF).toLong())
        val be = ByteBuffer.wrap(bytes16).order(ByteOrder.BIG_ENDIAN)
        val least = be.getLong(8)
        return UUID(most, least).toString().uppercase()
    }

    private fun readUtf16LeName(bytes: ByteArray, offset: Int, maxChars: Int): String {
        val chars = ArrayList<Char>()
        for (i in 0 until maxChars) {
            val pos = offset + i * 2
            if (pos > bytes.size - 2) break
            val codeUnit = (bytes[pos].toInt() and 0xFF) or ((bytes[pos + 1].toInt() and 0xFF) shl 8)
            if (codeUnit == 0) break
            chars += codeUnit.toChar()
        }
        return String(chars.toCharArray()).trim()
    }

    fun gptTypeName(guid: String): String = when (guid.uppercase()) {
        "C12A7328-F81F-11D2-BA4B-00A0C93EC93B" -> "EFI System Partition"
        "EBD0A0A2-B9E5-4433-87C0-68B6B72699C7" -> "Microsoft Basic Data"
        "0FC63DAF-8483-4772-8E79-3D69D8477DE4" -> "Linux filesystem"
        "0657FD6D-A4AB-43C4-84E5-0933C84B4F4F" -> "Linux swap"
        "E3C9E316-0B5C-4DB8-817D-F92DFD3D7354" -> "Microsoft Reserved"
        "48465300-0000-11AA-AA11-00306543ECAC" -> "Apple HFS/HFS+"
        "7C3457EF-0000-11AA-AA11-00306543ECAC" -> "Apple APFS"
        "AF3DC60F-8384-7247-8E79-3D69D8477DE4" -> "Apple Core Storage (legacy)"
        else -> "GPT partition type ${guid.take(8)}…"
    }

    fun mbrTypeName(type: Int): String = when (type) {
        0x01 -> "FAT12"
        0x04 -> "FAT16 (DOS 3.31)"
        0x06 -> "FAT16"
        0x07 -> "NTFS / exFAT"
        0x0B -> "FAT32 (CHS)"
        0x0C -> "FAT32 (LBA)"
        0x0E -> "FAT16 (LBA)"
        0x0F -> "Extended (LBA)"
        0x05 -> "Extended (CHS)"
        0x82 -> "Linux swap"
        0x83 -> "Linux filesystem"
        0x8E -> "Linux LVM"
        0xA8 -> "macOS"
        0xEE -> "GPT protective"
        0xEF -> "EFI System"
        0x27 -> "Windows RE"
        else -> "Partition type 0x%02X".format(type)
    }

    /** Conservative filesystem signature sniffing; only reports recognised magic values. */
    fun detectFilesystemSignature(prefix: ByteArray): String? {
        fun asciiAt(offset: Int, length: Int): String? {
            if (offset > prefix.size - length) return null
            val sb = StringBuilder()
            for (i in 0 until length) {
                val b = prefix[offset + i].toInt() and 0xFF
                if (b < 0x20 || b > 0x7E) return null
                sb.append(b.toChar())
            }
            return sb.toString()
        }
        if (asciiAt(3, 8) == "EXFAT   ") return "exFAT (boot sector signature)"
        if (asciiAt(3, 8) == "NTFS    ") return "NTFS (OEM signature)"
        val fatLabel32 = asciiAt(82, 8)
        val fatLabel16 = asciiAt(54, 8)
        if (fatLabel32?.startsWith("FAT32") == true) return "FAT32 (boot sector signature)"
        if (fatLabel16?.startsWith("FAT") == true) return fatLabel16.trim() + " (boot sector signature)"
        if (prefix.size >= 1082) {
            val magic = (prefix[1080].toInt() and 0xFF) or ((prefix[1081].toInt() and 0xFF) shl 8)
            if (magic == 0xEF53) return "ext family (superblock magic 0xEF53)"
        }
        if (asciiAt(0x40, 8) == "_BHRfS_M") return "Btrfs (superblock signature)"
        if (prefix.size >= 4096) {
            val trail = asciiAt(4086, 10)
            if (trail == "SWAPSPACE2" || trail == "SWAP-SPACE") return "Linux swap (signature)"
        }
        return null
    }
}
