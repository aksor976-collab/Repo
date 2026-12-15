package com.deeptechtr.usbtools;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Enumeration;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Flagship Engines:
 * 1. Rootless FAT32 Root Directory File Browser (reads raw 32-byte dir entries over SCSI)
 * 2. AES-256-GCM + PBKDF2 Encrypted Vault Engine
 * 3. Embedded Wi-Fi HTTP Server (port 8088) for LAN USB status & sharing
 * 4. Official OS & Recovery ISO Hub catalog
 */
public class FlagshipEngines {

    public static class FatFileEntry {
        public String name;
        public boolean isDir;
        public long sizeBytes;
    }

    /**
     * Reads root directory entries directly from a FAT32 partition over ScsiBlockDevice (rootless!).
     */
    public static List<FatFileEntry> listFat32RootFiles(ScsiBlockDevice dev) throws IOException {
        List<FatFileEntry> results = new ArrayList<>();
        PartitionParser.DiskLayout layout = PartitionParser.parse(dev);
        long partStart = 0;
        for (PartitionParser.PartitionInfo p : layout.partitions) {
            if ("FAT32".equals(p.fileSystem)) {
                partStart = p.startSector;
                break;
            }
        }
        if (partStart == 0) throw new IOException("FAT32 bölümü bulunamadı.");

        byte[] bpb = dev.readSectors(partStart, 1);
        ByteBuffer bb = ByteBuffer.wrap(bpb).order(ByteOrder.LITTLE_ENDIAN);
        int spc = bpb[13] & 0xFF;
        int reserved = bb.getShort(14) & 0xFFFF;
        int numFats = bpb[16] & 0xFF;
        long fatSize = bb.getInt(36) & 0xFFFFFFFFL;
        long rootCluster = bb.getInt(44) & 0xFFFFFFFFL;

        long dataStart = partStart + reserved + (numFats * fatSize);
        long rootLba = dataStart + ((rootCluster - 2) * spc);
        byte[] clusterData = dev.readSectors(rootLba, Math.min(spc, 16));

        for (int off = 0; off + 32 <= clusterData.length; off += 32) {
            int first = clusterData[off] & 0xFF;
            if (first == 0x00) break;      // End of directory
            if (first == 0xE5) continue;   // Deleted entry
            int attr = clusterData[off + 11] & 0xFF;
            if ((attr & 0x0F) == 0x0F || (attr & 0x08) != 0) continue; // LFN or Volume ID

            String base = new String(clusterData, off, 8, StandardCharsets.US_ASCII).trim();
            String ext = new String(clusterData, off + 8, 3, StandardCharsets.US_ASCII).trim();
            FatFileEntry entry = new FatFileEntry();
            entry.isDir = (attr & 0x10) != 0;
            entry.name = ext.isEmpty() ? base : (base + "." + ext);
            entry.sizeBytes = ByteBuffer.wrap(clusterData, off + 28, 4).order(ByteOrder.LITTLE_ENDIAN).getInt() & 0xFFFFFFFFL;
            results.add(entry);
        }
        return results;
    }

    /**
     * Encrypts plaintext using PBKDF2WithHmacSHA256 + AES-256-GCM.
     */
    public static String encryptAes256Gcm(String plaintext, String password) throws Exception {
        byte[] salt = new byte[16];
        byte[] iv = new byte[12];
        SecureRandom sr = new SecureRandom();
        sr.nextBytes(salt);
        sr.nextBytes(iv);

        SecretKeySpec key = deriveKey(password, salt);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
        byte[] ct = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

        byte[] combined = new byte[salt.length + iv.length + ct.length];
        System.arraycopy(salt, 0, combined, 0, salt.length);
        System.arraycopy(iv, 0, combined, salt.length, iv.length);
        System.arraycopy(ct, 0, combined, salt.length + iv.length, ct.length);
        return Base64.getEncoder().encodeToString(combined);
    }

    /**
     * Decrypts an AES-256-GCM vault payload.
     */
    public static String decryptAes256Gcm(String base64Payload, String password) throws Exception {
        byte[] combined = Base64.getDecoder().decode(base64Payload.trim());
        if (combined.length < 28) throw new IllegalArgumentException("Geçersiz şifreli veri.");
        byte[] salt = new byte[16];
        byte[] iv = new byte[12];
        byte[] ct = new byte[combined.length - 28];
        System.arraycopy(combined, 0, salt, 0, 16);
        System.arraycopy(combined, 16, iv, 0, 12);
        System.arraycopy(combined, 28, ct, 0, ct.length);

        SecretKeySpec key = deriveKey(password, salt);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
    }

    private static SecretKeySpec deriveKey(String password, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 65536, 256);
        SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        return new SecretKeySpec(skf.generateSecret(spec).getEncoded(), "AES");
    }

    /**
     * Lightweight embedded HTTP server for Wi-Fi USB Dashboard & LAN sharing.
     */
    public static class WifiShareServer {
        private ServerSocket serverSocket;
        private volatile boolean running = false;

        public boolean isRunning() { return running; }

        public void start(int port, String deviceSummary) {
            if (running) return;
            running = true;
            new Thread(() -> {
                try {
                    serverSocket = new ServerSocket(port);
                } catch (IOException e) {
                    running = false;
                    return;
                }
                while (running) {
                    try (Socket client = serverSocket.accept()) {
                        BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream()));
                        in.readLine(); // consume HTTP request line
                        String html = "<!DOCTYPE html><html><head><meta charset='utf-8'><title>USB Tools Pro Wi-Fi</title>"
                                + "<style>body{background:#121212;color:#f2f2f2;font-family:sans-serif;padding:24px}"
                                + ".card{background:#1c1c1c;padding:20px;border-radius:12px;max-width:600px}</style></head>"
                                + "<body><div class='card'><h2>USB Tools Pro — Wi-Fi Hub</h2><pre>"
                                + deviceSummary + "</pre></div></body></html>";
                        byte[] body = html.getBytes(StandardCharsets.UTF_8);
                        OutputStream out = client.getOutputStream();
                        String header = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "
                                + body.length + "\r\nConnection: close\r\n\r\n";
                        out.write(header.getBytes(StandardCharsets.US_ASCII));
                        out.write(body);
                        out.flush();
                    } catch (IOException ignored) {
                    }
                }
            }).start();
        }

        public void stop() {
            running = false;
            try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) {}
        }
    }

    public static String getLocalWifiIp() {
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces.hasMoreElements()) {
                NetworkInterface iface = ifaces.nextElement();
                if (!iface.isUp() || iface.isLoopback()) continue;
                Enumeration<InetAddress> addrs = iface.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {}
        return "127.0.0.1";
    }

    public static final String[][] ISO_CATALOG = {
            {"Ubuntu 24.04 LTS Desktop", "https://ubuntu.com/download/desktop"},
            {"Debian Live (Standard)", "https://www.debian.org/CD/live/"},
            {"Kali Linux Live", "https://www.kali.org/get-kali/"},
            {"GParted Live (Partitioning)", "https://gparted.org/download.php"},
            {"Clonezilla Live (Backup)", "https://clonezilla.org/downloads.php"},
            {"MemTest86 (RAM Diagnostics)", "https://www.memtest86.com/download.htm"},
            {"FreeDOS 1.3 (BIOS Flash)", "https://www.freedos.org/download/"}
    };
}
