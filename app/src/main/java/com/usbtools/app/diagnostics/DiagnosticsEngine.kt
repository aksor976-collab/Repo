package com.usbtools.app.diagnostics

import com.usbtools.app.nativebridge.NativeBridge
import com.usbtools.app.usb.ScsiBlockDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.random.Random

data class BenchmarkResult(
    val sequentialReadMBs: Double,
    val random4kReadMBs: Double,
    val random4kIops: Double
)

data class BadBlocksResult(
    val sectorsTested: Long,
    val badSectors: List<Long>,
    val patternHex: String
)

/**
 * Diagnostics engine for USB performance benchmarking and bad-block surface scanning.
 */
object DiagnosticsEngine {

    /**
     * Non-destructive read benchmark (Sequential 64KB chunks + Random 4KB reads).
     */
    suspend fun runReadBenchmark(
        device: ScsiBlockDevice,
        sampleSizeMB: Int = 16,
        onProgress: (Float) -> Unit
    ): BenchmarkResult = withContext(Dispatchers.IO) {
        val blockSize = device.blockSize
        val totalBlocks = device.totalBlocks

        // 1. Sequential Read (64 sectors = 32KB per transfer)
        val seqChunkSectors = 64
        val seqBuffer = ByteArray(seqChunkSectors * blockSize)
        val totalSeqSectors = minOf((sampleSizeMB * 1024L * 1024L) / blockSize, totalBlocks)
        var readSectors = 0L

        val seqStart = System.nanoTime()
        while (readSectors + seqChunkSectors <= totalSeqSectors) {
            device.readSectors(readSectors, seqChunkSectors, seqBuffer)
            readSectors += seqChunkSectors
            onProgress(0.5f * (readSectors.toFloat() / totalSeqSectors.toFloat()))
        }
        val seqElapsedSec = (System.nanoTime() - seqStart) / 1_000_000_000.0
        val seqMB = (readSectors * blockSize) / (1024.0 * 1024.0)
        val seqMBs = if (seqElapsedSec > 0) seqMB / seqElapsedSec else 0.0

        // 2. Random 4KB Read (8 sectors = 4KB)
        val randSectors = (4096 / blockSize).coerceAtLeast(1)
        val randBuffer = ByteArray(randSectors * blockSize)
        val iterations = 250
        val maxLba = (totalBlocks - randSectors).coerceAtLeast(1L)

        val randStart = System.nanoTime()
        for (i in 0 until iterations) {
            val lba = Random.nextLong(0L, maxLba)
            device.readSectors(lba, randSectors, randBuffer)
            onProgress(0.5f + 0.5f * ((i + 1).toFloat() / iterations.toFloat()))
        }
        val randElapsedSec = (System.nanoTime() - randStart) / 1_000_000_000.0
        val randIops = if (randElapsedSec > 0) iterations / randElapsedSec else 0.0
        val randMBs = (randIops * 4096.0) / (1024.0 * 1024.0)

        onProgress(1f)
        BenchmarkResult(
            sequentialReadMBs = seqMBs,
            random4kReadMBs = randMBs,
            random4kIops = randIops
        )
    }

    /**
     * Destructive Bad Blocks scan: writes test pattern (0xAA) and reads back using NDK verification.
     */
    suspend fun runBadBlocksScan(
        device: ScsiBlockDevice,
        maxSectorsToTest: Long = minOf(device.totalBlocks, 8192L),
        pattern: Byte = 0xAA.toByte(),
        onProgress: (Float, Int) -> Unit
    ): BadBlocksResult = withContext(Dispatchers.IO) {
        val chunkSectors = 32
        val writeBuf = ByteArray(chunkSectors * device.blockSize)
        val readBuf = ByteArray(chunkSectors * device.blockSize)
        NativeBridge.safeFillPattern(writeBuf, pattern)

        val badSectors = mutableListOf<Long>()
        var current = 0L

        while (current < maxSectorsToTest) {
            val count = minOf(chunkSectors.toLong(), maxSectorsToTest - current).toInt()
            val wBuf = if (count == chunkSectors) writeBuf else writeBuf.copyOf(count * device.blockSize)
            val rBuf = if (count == chunkSectors) readBuf else ByteArray(count * device.blockSize)

            try {
                device.writeSectors(current, count, wBuf)
                device.readSectors(current, count, rBuf)
                val mismatch = NativeBridge.safeVerifyPattern(rBuf, pattern)
                if (mismatch >= 0) {
                    val badLba = current + (mismatch / device.blockSize)
                    badSectors.add(badLba)
                }
            } catch (_: Exception) {
                badSectors.add(current)
            }

            current += count
            onProgress(current.toFloat() / maxSectorsToTest.toFloat(), badSectors.size)
        }

        BadBlocksResult(
            sectorsTested = current,
            badSectors = badSectors,
            patternHex = "0x%02X".format(pattern.toInt() and 0xFF)
        )
    }
}
