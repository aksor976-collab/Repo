package com.deeptechtr.usbtools;

import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

public class ScsiBlockDevice {
    private static final int CBW_SIGNATURE = 0x43425355;
    private static final int CSW_SIGNATURE = 0x53425355;
    private static final int CBW_SIZE = 31;
    private static final int CSW_SIZE = 13;

    private final UsbDeviceConnection connection;
    private final UsbEndpoint inEndpoint;
    private final UsbEndpoint outEndpoint;
    private int tagCounter = 1;

    public int blockSize = 512;
    public long lastBlockAddress = 0;
    public String vendor = "";
    public String product = "";
    public volatile boolean cancelled = false;

    public void resetCancel() {
        cancelled = false;
    }

    public void cancel() {
        cancelled = true;
    }

    /**
     * Bulk-Only Mass Storage Reset (BOMSR) for automatic USB STALL recovery.
     */
    public synchronized void performBomsrReset() {
        try {
            connection.controlTransfer(0x21, 0xFF, 0, 0, null, 0, 2000);
        } catch (Exception ignored) {}
    }

    public ScsiBlockDevice(UsbDeviceConnection conn, UsbEndpoint inEp, UsbEndpoint outEp) {
        this.connection = conn;
        this.inEndpoint = inEp;
        this.outEndpoint = outEp;
    }

    public long getTotalBlocks() {
        return lastBlockAddress > 0 ? lastBlockAddress + 1 : 0;
    }

    public long getTotalBytes() {
        return getTotalBlocks() * blockSize;
    }

    public synchronized void init() throws IOException {
        testUnitReady();
        inquiry();
        readCapacity();
    }

    public synchronized boolean testUnitReady() throws IOException {
        byte[] cdb = new byte[6];
        cdb[0] = 0x00;
        return executeScsi(cdb, null, true) == 0;
    }

    public synchronized void inquiry() throws IOException {
        byte[] cdb = new byte[6];
        cdb[0] = 0x12;
        cdb[4] = 36;
        byte[] data = new byte[36];
        executeScsi(cdb, data, true);
        vendor = new String(data, 8, 8, StandardCharsets.US_ASCII).trim();
        product = new String(data, 16, 16, StandardCharsets.US_ASCII).trim();
    }

    public synchronized void readCapacity() throws IOException {
        byte[] cdb = new byte[10];
        cdb[0] = 0x25;
        byte[] data = new byte[8];
        int status = executeScsi(cdb, data, true);
        if (status != 0) throw new IOException("READ CAPACITY failed: " + status);
        ByteBuffer bb = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN);
        lastBlockAddress = bb.getInt() & 0xFFFFFFFFL;
        blockSize = bb.getInt();
        if (blockSize <= 0) blockSize = 512;
    }

    public synchronized byte[] readSectors(long startLba, int sectorCount) throws IOException {
        byte[] buf = new byte[sectorCount * blockSize];
        readSectors(startLba, sectorCount, buf);
        return buf;
    }

    public synchronized void readSectors(long startLba, int sectorCount, byte[] dest) throws IOException {
        byte[] cdb = new byte[10];
        ByteBuffer bb = ByteBuffer.wrap(cdb).order(ByteOrder.BIG_ENDIAN);
        bb.put((byte) 0x28);
        bb.put((byte) 0);
        bb.putInt((int) startLba);
        bb.put((byte) 0);
        bb.putShort((short) sectorCount);
        bb.put((byte) 0);
        int status = executeScsi(cdb, dest, true);
        if (status != 0) throw new IOException("READ(10) failed at LBA " + startLba);
    }

    public synchronized void writeSectors(long startLba, int sectorCount, byte[] src) throws IOException {
        byte[] cdb = new byte[10];
        ByteBuffer bb = ByteBuffer.wrap(cdb).order(ByteOrder.BIG_ENDIAN);
        bb.put((byte) 0x2A);
        bb.put((byte) 0);
        bb.putInt((int) startLba);
        bb.put((byte) 0);
        bb.putShort((short) sectorCount);
        bb.put((byte) 0);
        int status = executeScsi(cdb, src, false);
        if (status != 0) throw new IOException("WRITE(10) failed at LBA " + startLba);
    }

    private int executeScsi(byte[] cdb, byte[] data, boolean isRead) throws IOException {
        int tag = tagCounter++;
        int dataLen = data != null ? data.length : 0;

        byte[] cbw = new byte[CBW_SIZE];
        ByteBuffer cbwBuf = ByteBuffer.wrap(cbw).order(ByteOrder.LITTLE_ENDIAN);
        cbwBuf.putInt(CBW_SIGNATURE);
        cbwBuf.putInt(tag);
        cbwBuf.putInt(dataLen);
        cbwBuf.put((byte) (isRead ? 0x80 : 0x00));
        cbwBuf.put((byte) 0);
        cbwBuf.put((byte) cdb.length);
        cbwBuf.put(cdb);

        int sent = connection.bulkTransfer(outEndpoint, cbw, CBW_SIZE, 5000);
        if (sent != CBW_SIZE) throw new IOException("CBW send failed: " + sent);

        if (data != null && dataLen > 0) {
            UsbEndpoint ep = isRead ? inEndpoint : outEndpoint;
            int offset = 0;
            while (offset < dataLen) {
                int chunk = Math.min(16384, dataLen - offset);
                int xfer = connection.bulkTransfer(ep, data, offset, chunk, 5000);
                if (xfer < 0) throw new IOException("Bulk transfer failed at " + offset);
                offset += xfer;
                if (xfer < chunk) break;
            }
        }

        byte[] csw = new byte[CSW_SIZE];
        int read = connection.bulkTransfer(inEndpoint, csw, CSW_SIZE, 5000);
        if (read != CSW_SIZE) throw new IOException("CSW read failed: " + read);
        ByteBuffer cswBuf = ByteBuffer.wrap(csw).order(ByteOrder.LITTLE_ENDIAN);
        int sig = cswBuf.getInt();
        int respTag = cswBuf.getInt();
        cswBuf.getInt(); // residue
        int status = cswBuf.get() & 0xFF;
        if (sig != CSW_SIGNATURE || respTag != tag) throw new IOException("Invalid CSW");
        return status;
    }
}
