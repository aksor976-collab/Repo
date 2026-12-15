package com.usbtools.app.usb

import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Rootless USB Mass Storage Bulk-Only Transport (BOT) + SCSI Transparent Command Set driver.
 * Performs raw sector-level READ(10), WRITE(10), READ CAPACITY(10), INQUIRY, and TEST UNIT READY
 * directly over Android's UsbDeviceConnection without requiring root privileges.
 */
class ScsiBlockDevice(
    private val connection: UsbDeviceConnection,
    private val inEndpoint: UsbEndpoint,
    private val outEndpoint: UsbEndpoint,
    private val timeoutMs: Int = 5000
) {
    companion object {
        private const val CBW_SIGNATURE = 0x43425355 // "USBC"
        private const val CSW_SIGNATURE = 0x53425355 // "USBS"
        private const val CBW_SIZE = 31
        private const val CSW_SIZE = 13

        private const val FLAG_DATA_OUT: Byte = 0x00
        private const val FLAG_DATA_IN: Byte = 0x80.toByte()

        // SCSI OpCodes
        private const val OP_TEST_UNIT_READY: Byte = 0x00
        private const val OP_INQUIRY: Byte = 0x12
        private const val OP_READ_CAPACITY_10: Byte = 0x25
        private const val OP_READ_10: Byte = 0x28
        private const val OP_WRITE_10: Byte = 0x2A
    }

    private var tagCounter = 1
    var blockSize: Int = 512
        private set
    var lastBlockAddress: Long = 0L
        private set

    val totalBlocks: Long
        get() = if (lastBlockAddress > 0) lastBlockAddress + 1 else 0L

    val totalBytes: Long
        get() = totalBlocks * blockSize

    @Synchronized
    fun init(): ScsiDeviceInfo {
        testUnitReady()
        val inquiry = inquiry()
        readCapacity()
        return ScsiDeviceInfo(
            vendor = inquiry.first,
            product = inquiry.second,
            blockSize = blockSize,
            totalBlocks = totalBlocks,
            totalBytes = totalBytes
        )
    }

    @Synchronized
    fun testUnitReady(): Boolean {
        val cdb = ByteArray(6)
        cdb[0] = OP_TEST_UNIT_READY
        val status = executeScsi(cdb, null, isRead = true)
        return status == 0
    }

    @Synchronized
    fun inquiry(): Pair<String, String> {
        val cdb = ByteArray(6)
        cdb[0] = OP_INQUIRY
        cdb[4] = 36 // Allocation length
        val data = ByteArray(36)
        executeScsi(cdb, data, isRead = true)
        val vendor = String(data, 8, 8, Charsets.US_ASCII).trim()
        val product = String(data, 16, 16, Charsets.US_ASCII).trim()
        return vendor to product
    }

    @Synchronized
    fun readCapacity() {
        val cdb = ByteArray(10)
        cdb[0] = OP_READ_CAPACITY_10
        val data = ByteArray(8)
        val status = executeScsi(cdb, data, isRead = true)
        if (status != 0) throw IOException("SCSI READ CAPACITY(10) failed with status $status")

        val bb = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)
        lastBlockAddress = bb.int.toLong() and 0xFFFFFFFFL
        blockSize = bb.int
        if (blockSize <= 0) blockSize = 512
    }

    @Synchronized
    fun readSectors(startLba: Long, sectorCount: Int): ByteArray {
        val buffer = ByteArray(sectorCount * blockSize)
        readSectors(startLba, sectorCount, buffer)
        return buffer
    }

    @Synchronized
    fun readSectors(startLba: Long, sectorCount: Int, dest: ByteArray) {
        val cdb = ByteArray(10)
        val bb = ByteBuffer.wrap(cdb).order(ByteOrder.BIG_ENDIAN)
        bb.put(OP_READ_10)
        bb.put(0)
        bb.putInt(startLba.toInt())
        bb.put(0)
        bb.putShort(sectorCount.toShort())
        bb.put(0)

        val status = executeScsi(cdb, dest, isRead = true)
        if (status != 0) throw IOException("SCSI READ(10) failed at LBA $startLba (status=$status)")
    }

    @Synchronized
    fun writeSectors(startLba: Long, sectorCount: Int, src: ByteArray) {
        val cdb = ByteArray(10)
        val bb = ByteBuffer.wrap(cdb).order(ByteOrder.BIG_ENDIAN)
        bb.put(OP_WRITE_10)
        bb.put(0)
        bb.putInt(startLba.toInt())
        bb.put(0)
        bb.putShort(sectorCount.toShort())
        bb.put(0)

        val status = executeScsi(cdb, src, isRead = false)
        if (status != 0) throw IOException("SCSI WRITE(10) failed at LBA $startLba (status=$status)")
    }

    private fun executeScsi(cdb: ByteArray, data: ByteArray?, isRead: Boolean): Int {
        val tag = tagCounter++
        val dataLen = data?.size ?: 0

        // 1. Command Phase (CBW - 31 bytes, Little Endian)
        val cbw = ByteArray(CBW_SIZE)
        val cbwBuf = ByteBuffer.wrap(cbw).order(ByteOrder.LITTLE_ENDIAN)
        cbwBuf.putInt(CBW_SIGNATURE)
        cbwBuf.putInt(tag)
        cbwBuf.putInt(dataLen)
        cbwBuf.put(if (isRead) FLAG_DATA_IN else FLAG_DATA_OUT)
        cbwBuf.put(0) // LUN 0
        cbwBuf.put(cdb.size.toByte())
        cbwBuf.put(cdb)

        val cbwSent = connection.bulkTransfer(outEndpoint, cbw, CBW_SIZE, timeoutMs)
        if (cbwSent != CBW_SIZE) {
            throw IOException("Failed to send CBW (sent=$cbwSent)")
        }

        // 2. Data Phase (optional)
        if (data != null && dataLen > 0) {
            val endpoint = if (isRead) inEndpoint else outEndpoint
            var offset = 0
            val maxChunk = 16384 // 16 KB safe USB bulk transfer chunk
            while (offset < dataLen) {
                val chunk = minOf(maxChunk, dataLen - offset)
                val transferred = connection.bulkTransfer(endpoint, data, offset, chunk, timeoutMs)
                if (transferred < 0) {
                    throw IOException("USB bulkTransfer failed during ${if (isRead) "READ" else "WRITE"} at offset $offset")
                }
                offset += transferred
                if (transferred < chunk) break
            }
        }

        // 3. Status Phase (CSW - 13 bytes, Little Endian)
        val csw = ByteArray(CSW_SIZE)
        val cswRead = connection.bulkTransfer(inEndpoint, csw, CSW_SIZE, timeoutMs)
        if (cswRead != CSW_SIZE) {
            throw IOException("Failed to read CSW (read=$cswRead)")
        }
        val cswBuf = ByteBuffer.wrap(csw).order(ByteOrder.LITTLE_ENDIAN)
        val sig = cswBuf.int
        val respTag = cswBuf.int
        /* val residue = */ cswBuf.int
        val status = cswBuf.get().toInt() and 0xFF

        if (sig != CSW_SIGNATURE || respTag != tag) {
            throw IOException("Invalid CSW signature/tag")
        }
        return status
    }
}

data class ScsiDeviceInfo(
    val vendor: String,
    val product: String,
    val blockSize: Int,
    val totalBlocks: Long,
    val totalBytes: Long
)
