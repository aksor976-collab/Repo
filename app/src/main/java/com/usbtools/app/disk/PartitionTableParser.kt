package com.usbtools.app.disk

import com.usbtools.app.usb.ScsiBlockDevice
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class PartitionTableType { MBR, GPT, RAW }

enum class FileSystemType(val displayName: String) {
    FAT16("FAT16"),
    FAT32("FAT32"),
    EXFAT("exFAT"),
    NTFS("NTFS"),
    EXT2("Ext2"),
    EXT3("Ext3"),
    EXT4("Ext4"),
    UNKNOWN("Unknown")
}

data class PartitionEntry(
    val index: Int,
    val label: String,
    val fileSystem: FileSystemType,
    val startSector: Long,
    val sectorCount: Long,
    val blockSize: Int = 512,
    val typeCode: Int = 0
) {
    val sizeBytes: Long get() = sectorCount * blockSize
}

data class DiskPartitionLayout(
    val tableType: PartitionTableType,
    val partitions: List<PartitionEntry>
)

/**
 * Parses MBR (LBA 0) and GPT (LBA 1 + partition array) from a raw ScsiBlockDevice,
 * and inspects boot sectors / superblocks to detect FAT16, FAT32, exFAT, NTFS, and Ext2/3/4.
 */
object PartitionTableParser {

    fun parse(device: ScsiBlockDevice): DiskPartitionLayout {
        val sector0 = device.readSectors(0L, 1)
        val hasSignature = (sector0[510].toInt() and 0xFF) == 0x55 &&
                (sector0[511].toInt() and 0xFF) == 0xAA

        if (!hasSignature) {
            return DiskPartitionLayout(PartitionTableType.RAW, emptyList())
        }

        // Check for Protective MBR (type 0xEE) -> GPT
        val firstType = sector0[446 + 4].toInt() and 0xFF
        if (firstType == 0xEE) {
            val gpt = tryParseGpt(device)
            if (gpt != null) return gpt
        }

        // Standard MBR (4 primary partition entries at offset 446, 16 bytes each)
        val partitions = mutableListOf<PartitionEntry>()
        val bb = ByteBuffer.wrap(sector0).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 4) {
            val offset = 446 + i * 16
            val type = sector0[offset + 4].toInt() and 0xFF
            val startLba = bb.getInt(offset + 8).toLong() and 0xFFFFFFFFL
            val count = bb.getInt(offset + 12).toLong() and 0xFFFFFFFFL
            if (type != 0 && count > 0) {
                val (fs, label) = probeFileSystem(device, startLba, type)
                partitions.add(
                    PartitionEntry(
                        index = partitions.size,
                        label = label.ifBlank { "Partition ${partitions.size}" },
                        fileSystem = fs,
                        startSector = startLba,
                        sectorCount = count,
                        blockSize = device.blockSize,
                        typeCode = type
                    )
                )
            }
        }
        return DiskPartitionLayout(PartitionTableType.MBR, partitions)
    }

    private fun tryParseGpt(device: ScsiBlockDevice): DiskPartitionLayout? {
        val header = device.readSectors(1L, 1)
        val sig = String(header, 0, 8, Charsets.US_ASCII)
        if (sig != "EFI PART") return null

        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val partArrayLba = bb.getLong(72)
        val numEntries = bb.getInt(80).coerceAtMost(128)
        val entrySize = bb.getInt(84).coerceAtLeast(128)
        val sectorsToRead = ((numEntries * entrySize) + device.blockSize - 1) / device.blockSize
        val arrayBytes = device.readSectors(partArrayLba, sectorsToRead.coerceAtMost(32))

        val partitions = mutableListOf<PartitionEntry>()
        val arrBuf = ByteBuffer.wrap(arrayBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until numEntries) {
            val off = i * entrySize
            if (off + entrySize > arrayBytes.size) break
            // Empty GUID check (first 16 bytes all zero)
            var allZero = true
            for (b in 0 until 16) {
                if (arrayBytes[off + b].toInt() != 0) {
                    allZero = false
                    break
                }
            }
            if (allZero) continue

            val firstLba = arrBuf.getLong(off + 32)
            val lastLba = arrBuf.getLong(off + 40)
            val count = (lastLba - firstLba) + 1
            val nameBytes = arrayBytes.copyOfRange(off + 56, off + 128)
            val gptName = String(nameBytes, Charsets.UTF_16LE).trim('\u0000', ' ')

            val (fs, probedLabel) = probeFileSystem(device, firstLba, 0)
            partitions.add(
                PartitionEntry(
                    index = partitions.size,
                    label = probedLabel.ifBlank { gptName.ifBlank { "Partition ${partitions.size}" } },
                    fileSystem = fs,
                    startSector = firstLba,
                    sectorCount = count,
                    blockSize = device.blockSize
                )
            )
        }
        return DiskPartitionLayout(PartitionTableType.GPT, partitions)
    }

    private fun probeFileSystem(
        device: ScsiBlockDevice,
        startLba: Long,
        mbrType: Int
    ): Pair<FileSystemType, String> {
        return try {
            val boot = device.readSectors(startLba, 1)
            val oem = String(boot, 3, 8, Charsets.US_ASCII)
            when {
                oem.startsWith("NTFS") -> FileSystemType.NTFS to "NTFS"
                oem.startsWith("EXFAT") -> FileSystemType.EXFAT to "exFAT"
                String(boot, 82, 8, Charsets.US_ASCII).startsWith("FAT32") -> {
                    val volLabel = String(boot, 71, 11, Charsets.US_ASCII).trim()
                    FileSystemType.FAT32 to volLabel
                }
                String(boot, 54, 8, Charsets.US_ASCII).startsWith("FAT16") ||
                        String(boot, 54, 8, Charsets.US_ASCII).startsWith("FAT12") -> {
                    val volLabel = String(boot, 43, 11, Charsets.US_ASCII).trim()
                    FileSystemType.FAT16 to volLabel
                }
                mbrType == 0x83 -> {
                    // Check Ext2/3/4 superblock at offset 1024 (LBA + 2)
                    val sb = device.readSectors(startLba + 2, 1)
                    val magic = (sb[56].toInt() and 0xFF) or ((sb[57].toInt() and 0xFF) shl 8)
                    if (magic == 0xEF53) FileSystemType.EXT4 to "Linux"
                    else FileSystemType.UNKNOWN to ""
                }
                else -> FileSystemType.UNKNOWN to ""
            }
        } catch (_: Exception) {
            FileSystemType.UNKNOWN to ""
        }
    }
}
