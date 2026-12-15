package com.usbtools.app.disk

import com.usbtools.app.usb.ScsiBlockDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

sealed class PartitionAction(val description: String) {
    data class Format(val partitionIndex: Int, val fs: FileSystemType, val label: String) :
        PartitionAction("Format Partition $partitionIndex as ${fs.displayName} ($label)")

    data class Delete(val partitionIndex: Int) :
        PartitionAction("Delete Partition $partitionIndex")

    data class Wipe(val partitionIndex: Int) :
        PartitionAction("Wipe Partition $partitionIndex")

    data class Rename(val partitionIndex: Int, val newLabel: String) :
        PartitionAction("Rename Partition $partitionIndex to '$newLabel'")

    data class ConvertTable(val targetType: PartitionTableType) :
        PartitionAction("Convert Partition Table to ${targetType.name}")
}

/**
 * Performs low-level USB disk operations: Wipe, Quick Format (MBR + FAT32),
 * Raw Image Backup, and Raw Image Restore over ScsiBlockDevice.
 */
object DiskOperations {

    suspend fun wipeUsb(
        device: ScsiBlockDevice,
        fullZeroFill: Boolean,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        val sectorsToWipe = if (fullZeroFill) device.totalBlocks else minOf(4096L, device.totalBlocks)
        val chunkSectors = 64
        val zeroBuffer = ByteArray(chunkSectors * device.blockSize)
        var current = 0L

        while (current < sectorsToWipe) {
            val count = minOf(chunkSectors.toLong(), sectorsToWipe - current).toInt()
            val buf = if (count == chunkSectors) zeroBuffer else ByteArray(count * device.blockSize)
            device.writeSectors(current, count, buf)
            current += count
            onProgress(current.toFloat() / sectorsToWipe.toFloat())
        }
        onProgress(1f)
    }

    /**
     * Writes a clean MBR partition table with a single partition starting at LBA 2048.
     */
    suspend fun writeSingleMbrPartition(
        device: ScsiBlockDevice,
        fs: FileSystemType
    ) = withContext(Dispatchers.IO) {
        val mbr = ByteArray(device.blockSize)
        val startLba = 2048
        val totalSectors = (device.totalBlocks - startLba).coerceAtLeast(1L).toInt()

        val typeByte: Byte = when (fs) {
            FileSystemType.FAT16 -> 0x06
            FileSystemType.FAT32 -> 0x0C
            FileSystemType.EXFAT, FileSystemType.NTFS -> 0x07
            FileSystemType.EXT2, FileSystemType.EXT3, FileSystemType.EXT4 -> 0x83.toByte()
            FileSystemType.UNKNOWN -> 0x0C
        }

        val bb = ByteBuffer.wrap(mbr).order(ByteOrder.LITTLE_ENDIAN)
        // Partition 0 entry at offset 446
        mbr[446] = 0x00 // Inactive
        mbr[446 + 4] = typeByte
        bb.putInt(446 + 8, startLba)
        bb.putInt(446 + 12, totalSectors)

        // MBR boot signature 0x55AA
        mbr[510] = 0x55
        mbr[511] = 0xAA.toByte()

        device.writeSectors(0L, 1, mbr)
    }

    suspend fun backupToStream(
        device: ScsiBlockDevice,
        output: OutputStream,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        val total = device.totalBlocks
        val chunkSectors = 64
        val buffer = ByteArray(chunkSectors * device.blockSize)
        var current = 0L

        while (current < total) {
            val count = minOf(chunkSectors.toLong(), total - current).toInt()
            val buf = if (count == chunkSectors) buffer else ByteArray(count * device.blockSize)
            device.readSectors(current, count, buf)
            output.write(buf)
            current += count
            onProgress(current.toFloat() / total.toFloat())
        }
        output.flush()
        onProgress(1f)
    }

    suspend fun restoreFromStream(
        device: ScsiBlockDevice,
        input: InputStream,
        imageSizeBytes: Long,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        val chunkSectors = 64
        val chunkBytes = chunkSectors * device.blockSize
        val buffer = ByteArray(chunkBytes)
        var currentLba = 0L
        var bytesWritten = 0L

        while (currentLba < device.totalBlocks) {
            var readTotal = 0
            while (readTotal < chunkBytes) {
                val r = input.read(buffer, readTotal, chunkBytes - readTotal)
                if (r <= 0) break
                readTotal += r
            }
            if (readTotal == 0) break

            val sectors = (readTotal + device.blockSize - 1) / device.blockSize
            val writeBuf = if (sectors == chunkSectors) buffer else buffer.copyOf(sectors * device.blockSize)
            device.writeSectors(currentLba, sectors, writeBuf)
            currentLba += sectors
            bytesWritten += readTotal
            if (imageSizeBytes > 0) {
                onProgress((bytesWritten.toFloat() / imageSizeBytes.toFloat()).coerceIn(0f, 1f))
            }
        }
        onProgress(1f)
    }
}
