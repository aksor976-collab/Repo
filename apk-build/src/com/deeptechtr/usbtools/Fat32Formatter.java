package com.deeptechtr.usbtools;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Pure-Java real FAT32 formatter over ScsiBlockDevice.
 * Writes a clean MBR (LBA 0), FAT32 Boot Sector / BPB (LBA 2048),
 * FSInfo sector (LBA 2049), Backup Boot Sector (LBA 2054),
 * and initializes FAT1, FAT2, and the Root Directory cluster.
 */
public class Fat32Formatter {

    public static void formatFat32(ScsiBlockDevice dev, String volumeLabel) throws IOException {
        int bs = dev.blockSize;
        if (bs != 512) {
            throw new IOException("FAT32 formatter currently requires 512-byte sectors (found " + bs + ")");
        }

        long partStart = 2048L;
        long totalPartSectors = dev.getTotalBlocks() - partStart;
        if (totalPartSectors < 65536L) {
            throw new IOException("Drive too small for FAT32");
        }

        // Choose sectors per cluster based on partition size
        int spc;
        long sizeMB = (totalPartSectors * 512L) / (1024L * 1024L);
        if (sizeMB <= 256) spc = 1;
        else if (sizeMB <= 8192) spc = 8;
        else if (sizeMB <= 16384) spc = 16;
        else if (sizeMB <= 32768) spc = 32;
        else spc = 64;

        int reservedSectors = 32;
        int numFats = 2;
        long fatSize = ((totalPartSectors - reservedSectors) / ((spc * 128L) + numFats)) + 1;

        // 1. Write MBR at LBA 0
        byte[] mbr = new byte[512];
        ByteBuffer mbrBuf = ByteBuffer.wrap(mbr).order(ByteOrder.LITTLE_ENDIAN);
        mbr[446] = 0x00;
        mbr[446 + 4] = 0x0C; // FAT32 LBA
        mbrBuf.putInt(446 + 8, (int) partStart);
        mbrBuf.putInt(446 + 12, (int) Math.min(totalPartSectors, 0xFFFFFFFFL));
        mbr[510] = 0x55;
        mbr[511] = (byte) 0xAA;
        dev.writeSectors(0, 1, mbr);

        // 2. Build FAT32 Boot Sector (BPB)
        byte[] bpb = new byte[512];
        ByteBuffer bb = ByteBuffer.wrap(bpb).order(ByteOrder.LITTLE_ENDIAN);
        bpb[0] = (byte) 0xEB;
        bpb[1] = 0x58;
        bpb[2] = (byte) 0x90;
        System.arraycopy("USBTOOLS".getBytes(StandardCharsets.US_ASCII), 0, bpb, 3, 8);
        bb.putShort(11, (short) 512);           // Bytes per sector
        bpb[13] = (byte) spc;                   // Sectors per cluster
        bb.putShort(14, (short) reservedSectors);
        bpb[16] = (byte) numFats;
        bb.putShort(17, (short) 0);             // Root entry count (0 for FAT32)
        bb.putShort(19, (short) 0);             // Total sectors 16
        bpb[21] = (byte) 0xF8;                  // Media descriptor
        bb.putShort(22, (short) 0);             // FAT size 16
        bb.putShort(24, (short) 63);            // Sectors per track
        bb.putShort(26, (short) 255);           // Number of heads
        bb.putInt(28, (int) partStart);         // Hidden sectors
        bb.putInt(32, (int) Math.min(totalPartSectors, 0xFFFFFFFFL));
        bb.putInt(36, (int) fatSize);           // FAT size 32
        bb.putShort(40, (short) 0);             // Ext flags
        bb.putShort(42, (short) 0);             // FS version
        bb.putInt(44, 2);                       // Root cluster = 2
        bb.putShort(48, (short) 1);             // FSInfo sector = 1
        bb.putShort(50, (short) 6);             // Backup boot sector = 6
        bpb[64] = (byte) 0x80;                  // Drive number
        bpb[66] = 0x29;                         // Boot signature
        bb.putInt(67, (int) (System.currentTimeMillis() & 0xFFFFFFFFL)); // Volume ID

        String lbl = (volumeLabel == null || volumeLabel.trim().isEmpty()) ? "USB_TOOLS" : volumeLabel.trim().toUpperCase();
        String padded = String.format("%-11.11s", lbl);
        System.arraycopy(padded.getBytes(StandardCharsets.US_ASCII), 0, bpb, 71, 11);
        System.arraycopy("FAT32   ".getBytes(StandardCharsets.US_ASCII), 0, bpb, 82, 8);
        bpb[510] = 0x55;
        bpb[511] = (byte) 0xAA;

        dev.writeSectors(partStart, 1, bpb);
        dev.writeSectors(partStart + 6, 1, bpb); // Backup boot sector

        // 3. Write FSInfo Sector (LBA partStart + 1)
        byte[] fsi = new byte[512];
        ByteBuffer fbb = ByteBuffer.wrap(fsi).order(ByteOrder.LITTLE_ENDIAN);
        fbb.putInt(0, 0x41615252);              // LeadSig "RRaA"
        fbb.putInt(484, 0x61417272);            // StrucSig "rrAa"
        fbb.putInt(488, 0xFFFFFFFF);            // Free count (unknown)
        fbb.putInt(492, 3);                     // Next free cluster
        fsi[510] = 0x55;
        fsi[511] = (byte) 0xAA;
        dev.writeSectors(partStart + 1, 1, fsi);

        // 4. Initialize first sector of FAT1 & FAT2
        byte[] fatSec = new byte[512];
        ByteBuffer fatBuf = ByteBuffer.wrap(fatSec).order(ByteOrder.LITTLE_ENDIAN);
        fatBuf.putInt(0, 0x0FFFFFF8);           // Media type
        fatBuf.putInt(4, 0x0FFFFFFF);           // EOC
        fatBuf.putInt(8, 0x0FFFFFFF);           // Root dir cluster 2 EOC

        long fat1Lba = partStart + reservedSectors;
        long fat2Lba = fat1Lba + fatSize;
        dev.writeSectors(fat1Lba, 1, fatSec);
        dev.writeSectors(fat2Lba, 1, fatSec);

        // 5. Clear Root Directory cluster (cluster 2)
        long dataStartLba = fat1Lba + (numFats * fatSize);
        byte[] zeroCluster = new byte[spc * 512];
        dev.writeSectors(dataStartLba, spc, zeroCluster);
    }
}
