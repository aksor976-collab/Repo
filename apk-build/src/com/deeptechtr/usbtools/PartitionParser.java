package com.deeptechtr.usbtools;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class PartitionParser {

    public static class PartitionInfo {
        public int index;
        public String label;
        public String fileSystem;
        public long startSector;
        public long sectorCount;
        public int blockSize;

        public String formattedSize() {
            long bytes = sectorCount * blockSize;
            if (bytes >= 1024L * 1024L * 1024L) {
                return String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
            }
            return String.format("%.0f MB", bytes / (1024.0 * 1024.0));
        }
    }

    public static class DiskLayout {
        public String tableType = "RAW";
        public List<PartitionInfo> partitions = new ArrayList<>();
    }

    public static DiskLayout parse(ScsiBlockDevice dev) {
        DiskLayout layout = new DiskLayout();
        try {
            byte[] s0 = dev.readSectors(0, 1);
            if ((s0[510] & 0xFF) != 0x55 || (s0[511] & 0xFF) != 0xAA) {
                return layout;
            }
            int firstType = s0[446 + 4] & 0xFF;
            if (firstType == 0xEE) {
                layout.tableType = "GPT";
                byte[] hdr = dev.readSectors(1, 1);
                String sig = new String(hdr, 0, 8, StandardCharsets.US_ASCII);
                if ("EFI PART".equals(sig)) {
                    ByteBuffer hbb = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN);
                    long partLba = hbb.getLong(72);
                    int num = Math.min(hbb.getInt(80), 32);
                    int entrySize = Math.max(hbb.getInt(84), 128);
                    int secs = ((num * entrySize) + dev.blockSize - 1) / dev.blockSize;
                    byte[] arr = dev.readSectors(partLba, Math.min(secs, 16));
                    ByteBuffer abb = ByteBuffer.wrap(arr).order(ByteOrder.LITTLE_ENDIAN);
                    for (int i = 0; i < num; i++) {
                        int off = i * entrySize;
                        if (off + entrySize > arr.length) break;
                        boolean zero = true;
                        for (int b = 0; b < 16; b++) if (arr[off + b] != 0) { zero = false; break; }
                        if (zero) continue;
                        PartitionInfo p = new PartitionInfo();
                        p.index = layout.partitions.size();
                        p.startSector = abb.getLong(off + 32);
                        long lastLba = abb.getLong(off + 40);
                        p.sectorCount = (lastLba - p.startSector) + 1;
                        p.blockSize = dev.blockSize;
                        String[] fs = probeFs(dev, p.startSector);
                        p.fileSystem = fs[0];
                        p.label = fs[1].isEmpty() ? ("Partition " + p.index) : fs[1];
                        layout.partitions.add(p);
                    }
                    return layout;
                }
            }

            layout.tableType = "MBR";
            ByteBuffer bb = ByteBuffer.wrap(s0).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < 4; i++) {
                int off = 446 + i * 16;
                int type = s0[off + 4] & 0xFF;
                long start = bb.getInt(off + 8) & 0xFFFFFFFFL;
                long count = bb.getInt(off + 12) & 0xFFFFFFFFL;
                if (type != 0 && count > 0) {
                    PartitionInfo p = new PartitionInfo();
                    p.index = layout.partitions.size();
                    p.startSector = start;
                    p.sectorCount = count;
                    p.blockSize = dev.blockSize;
                    String[] fs = probeFs(dev, start);
                    p.fileSystem = fs[0];
                    p.label = fs[1].isEmpty() ? ("Partition " + p.index) : fs[1];
                    layout.partitions.add(p);
                }
            }
        } catch (Exception ignored) {
        }
        return layout;
    }

    private static String[] probeFs(ScsiBlockDevice dev, long startLba) {
        try {
            byte[] boot = dev.readSectors(startLba, 1);
            String oem = new String(boot, 3, 8, StandardCharsets.US_ASCII);
            if (oem.startsWith("NTFS")) return new String[]{"NTFS", "NTFS"};
            if (oem.startsWith("EXFAT")) return new String[]{"exFAT", "exFAT"};
            if (new String(boot, 82, 8, StandardCharsets.US_ASCII).startsWith("FAT32")) {
                return new String[]{"FAT32", new String(boot, 71, 11, StandardCharsets.US_ASCII).trim()};
            }
            if (new String(boot, 54, 8, StandardCharsets.US_ASCII).startsWith("FAT16")) {
                return new String[]{"FAT16", new String(boot, 43, 11, StandardCharsets.US_ASCII).trim()};
            }
        } catch (Exception ignored) {
        }
        return new String[]{"Unknown", ""};
    }
}
