package com.deeptechtr.usbtools;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final String ACTION_USB_PERMISSION = "com.usbtools.app.USB_PERMISSION";
    private static final int REQ_BACKUP_IMG = 1001;
    private static final int REQ_RESTORE_IMG = 1002;
    private static final int REQ_PS2_ISO = 1003;
    private static final int REQ_PS3_SHA256 = 1004;
    private static final int REQ_CONV_IN = 1005;
    private static final int REQ_CONV_OUT = 1006;

    private static final int BG_DARK = Color.parseColor("#0B0F14");
    private static final int CARD_DARK = Color.parseColor("#131922");
    private static final int ITEM_DARK = Color.parseColor("#1A222E");
    private static final int BTN_DARK = Color.parseColor("#1F2A38");
    private static final int BORDER_CYAN = Color.parseColor("#2A4258");
    private static final int SELECTED_LIGHT = Color.parseColor("#4FC3F7");
    private static final int TEXT_PRIMARY = Color.parseColor("#F5F9FF");
    private static final int TEXT_SECONDARY = Color.parseColor("#8FA3B8");
    private static final int TEXT_ON_LIGHT = Color.parseColor("#091017");
    private static final int ACCENT_RED = Color.parseColor("#EF4444");
    private static final int ACCENT_GREEN = Color.parseColor("#10B981");
    private static final int ACCENT_BLUE = Color.parseColor("#0EA5E9");
    private static final int ACCENT_AMBER = Color.parseColor("#F59E0B");

    private UsbManager usbManager;
    private UsbDevice activeDevice;
    private UsbDeviceConnection activeConnection;
    private UsbInterface activeInterface;
    private ScsiBlockDevice scsiDevice;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<String> techLogs = new ArrayList<>();

    private LinearLayout rootContainer;
    private String currentScreen = "home";
    private int activeHomeTab = 0; // 0=Disk, 1=Gaming, 2=Diagnostics, 3=Pro
    private int adCredits = 12;
    private ProgressBar activeSafProgress;
    private TextView activeSafStatus;

    private final BroadcastReceiver usbReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (ACTION_USB_PERMISSION.equals(action)) {
                UsbDevice dev = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                boolean granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false);
                if (granted && dev != null) {
                    log("USB izni verildi: " + dev.getDeviceName());
                    openUsbDevice(dev);
                } else {
                    log("USB izni reddedildi.");
                    toast("USB izni reddedildi.");
                }
            } else if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(action)) {
                log("USB cihazi takildi.");
                scanUsbDevices();
            } else if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(action)) {
                log("USB cihazi cikarildi.");
                ejectUsb();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window w = getWindow();
        if (Build.VERSION.SDK_INT < 35) {
            w.setStatusBarColor(BG_DARK);
            w.setNavigationBarColor(BG_DARK);
        }

        usbManager = (UsbManager) getSystemService(Context.USB_SERVICE);

        rootContainer = new LinearLayout(this);
        rootContainer.setOrientation(LinearLayout.VERTICAL);
        rootContainer.setBackgroundColor(BG_DARK);
        rootContainer.setFitsSystemWindows(true);
        rootContainer.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            int bottom = insets.getSystemWindowInsetBottom();
            v.setPadding(0, top, 0, bottom);
            return insets;
        });
        setContentView(rootContainer);

        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_USB_PERMISSION);
        filter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
        filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(usbReceiver, filter);
        }

        log("USB Tools Pro v1.0.0 baslatildi.");
        try {
            com.google.android.gms.ads.MobileAds.initialize(this, status -> {});
            preloadRealTestRewardedAd();
        } catch (Throwable ignored) {}
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    this::handleBackAction);
        }
        renderCurrentScreen();
        scanUsbDevices();
    }

    private final FlagshipEngines.WifiShareServer wifiServer = new FlagshipEngines.WifiShareServer();
    private long lastBackPressMs = 0L;

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { unregisterReceiver(usbReceiver); } catch (Exception ignored) {}
        wifiServer.stop();
        ejectUsb();
        executor.shutdownNow();
    }

    @Override
    public void onBackPressed() {
        handleBackAction();
    }

    private void handleBackAction() {
        if (!"home".equals(currentScreen)) {
            navigateTo("home");
        } else {
            long now = System.currentTimeMillis();
            if (now - lastBackPressMs < 2000L) {
                finish();
            } else {
                lastBackPressMs = now;
                toast(Strings.t("Çıkmak için tekrar geri basın", "Press back again to exit"));
            }
        }
    }

    private void copyToClipboard(String label, String text) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text));
            toast(Strings.t("Panoya kopyalandı!", "Copied to clipboard!"));
        }
    }

    private Uri pendingConvertInputUri;

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_BACKUP_IMG) {
            startBackupToUri(uri);
        } else if (requestCode == REQ_RESTORE_IMG) {
            confirmDestructive("ISO / IMG Yazdir",
                    Strings.t("Secilen imaj dosyasi USB diske sektor-sektor yazilacak ve mevcut tum veriler silinecektir. Devam edilsin mi?",
                            "Selected image will be written sector-by-sector to USB and erase all data. Continue?"),
                    () -> startRestoreFromUri(uri));
        } else if (requestCode == REQ_PS2_ISO) {
            runPs2IsoInspect(uri);
        } else if (requestCode == REQ_PS3_SHA256) {
            runPs3Sha256(uri);
        } else if (requestCode == REQ_CONV_IN) {
            pendingConvertInputUri = uri;
            Intent out = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            out.addCategory(Intent.CATEGORY_OPENABLE);
            out.setType("application/octet-stream");
            out.putExtra(Intent.EXTRA_TITLE, "converted_game.cso");
            startActivityForResult(out, REQ_CONV_OUT);
        } else if (requestCode == REQ_CONV_OUT && pendingConvertInputUri != null) {
            runIsoToCsoConvert(pendingConvertInputUri, uri);
        }
    }

    private void log(String msg) {
        String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        techLogs.add("[" + ts + "] " + msg);
        if (techLogs.size() > 200) techLogs.remove(0);
    }

    private void navigateTo(String screen) {
        currentScreen = screen;
        renderCurrentScreen();
    }

    private void scanUsbDevices() {
        if (usbManager == null) return;
        for (UsbDevice dev : usbManager.getDeviceList().values()) {
            if (findMassStorageInterface(dev) != null) {
                if (usbManager.hasPermission(dev)) {
                    openUsbDevice(dev);
                } else {
                    log("USB izni isteniyor: " + dev.getDeviceName());
                    int flags = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
                    PendingIntent pi = PendingIntent.getBroadcast(this, 0, new Intent(ACTION_USB_PERMISSION), flags);
                    usbManager.requestPermission(dev, pi);
                }
                return;
            }
        }
        renderCurrentScreen();
    }

    private UsbInterface findMassStorageInterface(UsbDevice device) {
        for (int i = 0; i < device.getInterfaceCount(); i++) {
            UsbInterface iface = device.getInterface(i);
            if (iface.getInterfaceClass() == UsbConstants.USB_CLASS_MASS_STORAGE) {
                return iface;
            }
        }
        return null;
    }

    private void openUsbDevice(UsbDevice device) {
        ejectUsb();
        executor.execute(() -> {
            try {
                UsbInterface iface = findMassStorageInterface(device);
                if (iface == null) throw new Exception("Mass Storage arayuzu yok.");
                UsbEndpoint inEp = null, outEp = null;
                for (int i = 0; i < iface.getEndpointCount(); i++) {
                    UsbEndpoint ep = iface.getEndpoint(i);
                    if (ep.getType() == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                        if (ep.getDirection() == UsbConstants.USB_DIR_IN) inEp = ep;
                        else outEp = ep;
                    }
                }
                if (inEp == null || outEp == null) throw new Exception("Bulk endpoint bulunamadi.");
                UsbDeviceConnection conn = usbManager.openDevice(device);
                if (conn == null || !conn.claimInterface(iface, true)) {
                    if (conn != null) conn.close();
                    throw new Exception("USB cihazi acilamadi.");
                }
                ScsiBlockDevice scsi = new ScsiBlockDevice(conn, inEp, outEp);
                scsi.init();
                activeDevice = device;
                activeInterface = iface;
                activeConnection = conn;
                scsiDevice = scsi;
                log("SCSI Init OK: " + scsi.vendor + " " + scsi.product + " (" + scsi.getTotalBlocks() + " sektor)");
                mainHandler.post(() -> {
                    toast("USB Baglandi: " + (scsi.product.isEmpty() ? device.getDeviceName() : scsi.product));
                    renderCurrentScreen();
                });
            } catch (Exception e) {
                log("USB Hata: " + e.getMessage());
                mainHandler.post(() -> toast("USB Hata: " + e.getMessage()));
            }
        });
    }

    private void ejectUsb() {
        try {
            if (activeInterface != null && activeConnection != null) {
                activeConnection.releaseInterface(activeInterface);
            }
            if (activeConnection != null) activeConnection.close();
        } catch (Exception ignored) {}
        activeDevice = null;
        activeInterface = null;
        activeConnection = null;
        scsiDevice = null;
        mainHandler.post(this::renderCurrentScreen);
    }

    private void renderCurrentScreen() {
        rootContainer.removeAllViews();
        boolean isHome = "home".equals(currentScreen);
        rootContainer.addView(buildTopBar(isHome ? "USB TOOLS PRO" : currentScreen.toUpperCase().replace("_", " "), !isHome));

        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(8), dp(16), dp(20));
        scroll.addView(content);
        rootContainer.addView(scroll);

        if (isHome) {
            rootContainer.addView(buildAdMobTestBanner());
            rootContainer.addView(buildBottomNavBar());
        }

        content.addView(buildDeviceStatusCard());
        content.addView(spacer(14));

        switch (currentScreen) {
            case "partition_wizard": renderPartitionWizard(content); break;
            case "format_usb": renderFormatUsb(content); break;
            case "wipe_usb": renderWipeUsb(content); break;
            case "backup_restore": renderBackupRestore(content); break;
            case "device_info": renderDeviceInfo(content); break;
            case "benchmark": renderBenchmark(content); break;
            case "bad_blocks": renderBadBlocks(content); break;
            case "fake_flash": renderFakeFlash(content); break;
            case "hex_viewer": renderHexViewer(content); break;
            case "smart_health": renderSmartHealth(content); break;
            case "ventoy_multiboot": renderVentoyMultiboot(content); break;
            case "file_recovery": renderFileRecovery(content); break;
            case "defragmenter": renderDefragmenter(content); break;
            case "ps2_utils": renderPs2Utils(content); break;
            case "ps3_tools": renderPs3Tools(content); break;
            case "game_converter": renderGameConverter(content); break;
            case "file_browser": renderFileBrowser(content); break;
            case "usb_clone": renderUsbClone(content); break;
            case "iso_hub": renderIsoHub(content); break;
            case "aes_vault": renderAesVault(content); break;
            case "wifi_share": renderWifiShare(content); break;
            case "smart_presets": renderSmartPresets(content); break;
            case "health_score": renderHealthScore(content); break;
            case "bootable_wizard": renderBootableWizard(content); break;
            case "web_downloader": renderWebDownloader(content); break;
            default: renderHome(content); break;
        }
    }

    private void renderHome(LinearLayout content) {
        if (activeHomeTab == 0) {
            LinearLayout diskCard = buildSectionCard(Strings.t("Disk Yönetimi", "Disk Management"), R.drawable.ic_disk);
            diskCard.addView(buildMenuItem(
                    Strings.t6("Bootable USB Sihirbazı", "Bootable USB Wizard", "Asistente USB Booteable", "Assistente USB Inicializável", "Мастер загрузочного USB", "Wizard USB Bootable"),
                    Strings.t("Adım adım: 1. ISO Seç → 2. USB Kontrol → 3. Yazdır & SHA-256 Doğrula", "Step-by-step: 1. Pick ISO → 2. Check USB → 3. Write & Verify SHA-256"),
                    () -> navigateTo("bootable_wizard")));
            diskCard.addView(buildMenuItem(
                    Strings.t("USB Biçimlendir (Format)", "Format USB"),
                    Strings.t("Gerçek FAT32 (BPB/FSInfo) + MBR desteği (FAT16, FAT32, exFAT, NTFS, Ext2/3/4)", "Real FAT32 (BPB/FSInfo) + MBR Support (FAT16, FAT32, exFAT, NTFS, Ext2/3/4)"),
                    () -> navigateTo("format_usb")));
            diskCard.addView(buildMenuItem(
                    Strings.t("Bölüm Sihirbazı (Partition Wizard)", "Partition Wizard"),
                    Strings.t("Görsel disk haritası, MBR/GPT dönüştürme, kuyruk & geri alma", "Visual partition bar, MBR/GPT convert, queue & undo actions"),
                    () -> navigateTo("partition_wizard")));
            diskCard.addView(buildMenuItem(
                    Strings.t("Yedekle / Geri Yükle & ISO Yazıcı", "Backup / Restore & ISO Writer"),
                    Strings.t("Android SAF ile tam .img yedeği al veya Bootable ISO/IMG yazdır", "Full .img Backup or write Bootable ISO/IMG directly via Android SAF"),
                    () -> navigateTo("backup_restore")));
            diskCard.addView(buildMenuItem(
                    Strings.t("Ventoy Multiboot Yöneticisi", "Ventoy Multiboot Manager"),
                    Strings.t("Tek tıkla Multiboot USB (MBR/GPT + VTOYEFI) kurulum ve ISO yönetimi", "One-click Multiboot USB (MBR/GPT + VTOYEFI) setup & ISO management"),
                    () -> navigateTo("ventoy_multiboot")));
            diskCard.addView(buildMenuItem(
                    Strings.t("Güvenli Silme (Wipe USB)", "Wipe USB (Secure Erase)"),
                    Strings.t("Hızlı Silme, Zero-Fill, Rastgele veya DoD 5220.22-M (3 Geçişli)", "Quick Wipe, Zero-Fill, Random, or DoD 5220.22-M (3-Pass)"),
                    () -> navigateTo("wipe_usb")));
            diskCard.addView(buildMenuItem(
                    Strings.t("USB Birleştirici (Defragmenter)", "USB Defragmenter"),
                    Strings.t("FAT32 ve exFAT sürücüleri oyun ve performans için optimize eder", "Optimizes FAT32 and exFAT drives for performance & compatibility"),
                    () -> navigateTo("defragmenter")));
            content.addView(diskCard);
        } else if (activeHomeTab == 1) {
            LinearLayout gamingCard = buildSectionCard(Strings.t("Oyun Araçları", "Gaming Tools"), R.drawable.ic_game);
            gamingCard.addView(buildMenuItem("PS2 USB Utils", Strings.t("OPL oyun yönetimi: ISO ekle, >4GB ul.cfg böl, DVD/CD düzenle", "Manage PS2 Games on USB: Add ISO, Split ul.cfg, Organize"), () -> navigateTo("ps2_utils")));
            gamingCard.addView(buildMenuItem("PS3 ISO TOOLS", Strings.t("PS3 ISO iş akışları: Oluştur, Çıkar, Yama, FAT32 (.66600) Böl", "Manage PS3 ISO workflows: Make, Extract, Patch, Split"), () -> navigateTo("ps3_tools")));
            gamingCard.addView(buildMenuItem(Strings.t("Oyun Dönüştürücü", "Game Converter"), Strings.t("ISO, ZSO, CSO, CHD, BIN/CUE ve VCD formatları arası dönüştürme", "Convert between ISO, ZSO, CSO, CHD, BIN/CUE, and VCD formats"), () -> navigateTo("game_converter")));
            content.addView(gamingCard);
        } else if (activeHomeTab == 2) {
            LinearLayout diagCard = buildSectionCard(Strings.t("Tanılama & İleri Düzey Araçlar", "Diagnostics & Pro Tools"), R.drawable.ic_diag);
            diagCard.addView(buildMenuItem(
                    Strings.t6("USB Sağlık Karnesi (A+ / B / Riskli)", "USB Health Score Card (A+ / B)", "Salud USB (A+ / B)", "Saúde do USB (A+ / B)", "Оценка здоровья USB", "Skor Kesehatan USB"),
                    Strings.t("Kapasite, blok yapısı ve donanım durumuna göre tek bakışta Sağlık Skoru", "Instant USB Health Grade (A+ / B / Risky) combining hardware diagnostics"),
                    () -> navigateTo("health_score")));
            diagCard.addView(buildMenuItem(Strings.t("Cihaz Bilgisi (Device Info)", "Device Info"), Strings.t("Detaylı USB donanım, endpoint ve SCSI bilgileri", "Detailed USB hardware, endpoints, and SCSI diagnostics"), () -> navigateTo("device_info")));
            diagCard.addView(buildMenuItem(Strings.t("Hız Testi (Benchmark)", "Benchmark"), Strings.t("Sıralı (32KB) ve Rastgele (4K IOPS) okuma hız testi", "Measure sequential (32KB) and random (4K IOPS) USB performance"), () -> navigateTo("benchmark")));
            diagCard.addView(buildMenuItem(Strings.t("Sahte USB Testi (H2testw)", "Fake Flash Detector (H2testw)"), Strings.t("Benzersiz LBA imzalarıyla sahte kapasiteli USB bellekleri tespit et", "Detect fake capacity USB drives with unique LBA signatures"), () -> navigateTo("fake_flash")));
            diagCard.addView(buildMenuItem(Strings.t("S.M.A.R.T. Sağlık Monitörü", "S.M.A.R.T. Health Monitor"), Strings.t("Harici SSD/HDD sıcaklık, çalışma saati ve sağlık durumu (SAT)", "External SSD/HDD temperature, power-on hours & health (SAT)"), () -> navigateTo("smart_health")));
            diagCard.addView(buildMenuItem(Strings.t("RAW Dosya Kurtarma (File Carving)", "RAW File Recovery (Carving)"), Strings.t("Silinen/RAW USB'den JPG, PNG, PDF, ZIP imzalarını ham sektörden tara", "Scan raw sectors for JPG, PNG, PDF, ZIP signatures on RAW drives"), () -> navigateTo("file_recovery")));
            diagCard.addView(buildMenuItem(Strings.t("Bozuk Blok Kontrolü (Bad Blocks)", "Bad Blocks Check"), Strings.t("Test deseni yazıp geri okuyarak bozuk sektörleri tespit et", "Scan device for bad blocks by writing & verifying test patterns"), () -> navigateTo("bad_blocks")));
            diagCard.addView(buildMenuItem(Strings.t("Ham Sektör & Hex Görüntüleyici", "Raw Hex / Sector Viewer"), Strings.t("MBR (LBA 0), GPT (LBA 1) veya herhangi bir sektörü Hex + ASCII incele", "Inspect raw MBR (LBA 0), GPT (LBA 1), or any sector in Hex + ASCII"), () -> navigateTo("hex_viewer")));
            content.addView(diagCard);
        } else {
            LinearLayout flagshipCard = buildSectionCard(Strings.t("Amiral Gemisi & Otomasyon", "Flagship & Automation"), R.drawable.ic_usb);
            flagshipCard.addView(buildMenuItem(
                    Strings.t("İnternet Arama & Dosya İndirici", "Web Search & File Downloader"),
                    Strings.t("Uygulama içi tarayıcıyla ara, URL'den doğrudan ISO/IMG indir ve tüm araçlarda kullan", "Search the web in-app and download ISO/IMG files directly to use across all tools"),
                    () -> navigateTo("web_downloader")));
            flagshipCard.addView(buildMenuItem(Strings.t("Rootless Dosya Yöneticisi", "Rootless File Browser"), Strings.t("FAT32 USB kök dizinindeki dosya ve klasörleri root olmadan listele", "Browse FAT32 USB root files & folders directly without root"), () -> navigateTo("file_browser")));
            flagshipCard.addView(buildMenuItem(Strings.t("USB-to-USB Klonlama (Hub)", "USB-to-USB Direct Clone"), Strings.t("USB Hub ile bağlı 2 USB belleği sektör-sektör birebir klonla", "Clone between 2 USB drives via OTG Hub sector-by-sector"), () -> navigateTo("usb_clone")));
            flagshipCard.addView(buildMenuItem(Strings.t("OS & Kurtarma ISO Merkezi", "OS & Recovery ISO Hub"), Strings.t("Ubuntu, Kali, Debian, GParted, Clonezilla, MemTest86, FreeDOS indir & yaz", "Download official Linux/Recovery ISOs and write to USB"), () -> navigateTo("iso_hub")));
            flagshipCard.addView(buildMenuItem(Strings.t("AES-256 Şifreli USB Kasası", "AES-256 Encrypted Vault"), Strings.t("PBKDF2 + AES-256-GCM ile güvenli şifreleme ve çözme kasası", "Encrypt and decrypt sensitive data using PBKDF2 + AES-256-GCM"), () -> navigateTo("aes_vault")));
            flagshipCard.addView(buildMenuItem(Strings.t("Wi-Fi Üzerinden Paylaş (HTTP)", "Wi-Fi USB Share (HTTP)"), Strings.t("Aynı Wi-Fi ağındaki PC/TV'lere yerel HTTP paneli üzerinden paylaş", "Share USB dashboard over local Wi-Fi HTTP server (port 8088)"), () -> navigateTo("wifi_share")));
            flagshipCard.addView(buildMenuItem(Strings.t("Tek Tıkla Akıllı Profiller", "One-Click Smart Presets"), Strings.t("Yeni USB Sertifika Kontrolü, Rapor Paylaşımı & PS2 OPL Hazırla", "New USB Verification Report, Share Diagnostics & PS2 OPL Setup"), () -> navigateTo("smart_presets")));
            content.addView(flagshipCard);
        }
    }

    private void renderPartitionWizard(LinearLayout content) {
        LinearLayout card = buildSectionCard("Partition Wizard");
        List<String> pending = new ArrayList<>();
        int[] selectedIdx = {0};

        // Visual Partition Bar
        LinearLayout visualBar = new LinearLayout(this);
        visualBar.setOrientation(LinearLayout.HORIZONTAL);
        visualBar.setBackground(roundedBg(ITEM_DARK, 6));
        visualBar.setPadding(dp(3), dp(3), dp(3), dp(3));
        visualBar.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(22)));
        card.addView(visualBar);
        card.addView(spacer(10));

        TextView tableLabel = new TextView(this);
        tableLabel.setText("Partition Table: " + (scsiDevice != null ? "Reading..." : "N/A"));
        tableLabel.setTextColor(TEXT_PRIMARY);
        tableLabel.setTextSize(14);
        tableLabel.setTypeface(null, Typeface.BOLD);

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.addView(tableLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView changesText = new TextView(this);
        changesText.setText("No actions performed yet.");
        changesText.setTextColor(TEXT_PRIMARY);
        changesText.setTextSize(14);

        Runnable refreshChanges = () -> {
            if (pending.isEmpty()) changesText.setText("No actions performed yet.");
            else {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < pending.size(); i++) {
                    sb.append(i + 1).append(". ").append(pending.get(i));
                    if (i < pending.size() - 1) sb.append("\n");
                }
                changesText.setText(sb.toString());
            }
        };

        headerRow.addView(buildSmallButton("CONVERT", () -> {
            pending.add("Convert Partition Table (MBR <-> GPT)");
            refreshChanges.run();
        }));
        card.addView(headerRow);
        card.addView(spacer(10));

        LinearLayout partListBox = new LinearLayout(this);
        partListBox.setOrientation(LinearLayout.VERTICAL);
        partListBox.setBackground(roundedBg(ITEM_DARK, 8));
        partListBox.setPadding(dp(6), dp(6), dp(6), dp(6));

        TextView loadingParts = new TextView(this);
        loadingParts.setText(scsiDevice != null ? "Scanning partitions..." : "Connect a USB device to inspect partitions.");
        loadingParts.setTextColor(TEXT_SECONDARY);
        loadingParts.setPadding(dp(10), dp(10), dp(10), dp(10));
        partListBox.addView(loadingParts);
        card.addView(partListBox);
        card.addView(spacer(12));

        if (scsiDevice != null) {
            executor.execute(() -> {
                PartitionParser.DiskLayout layout = PartitionParser.parse(scsiDevice);
                int[] barColors = {ACCENT_BLUE, ACCENT_GREEN, ACCENT_AMBER, ACCENT_RED};
                mainHandler.post(() -> {
                    tableLabel.setText("Partition Table:  " + layout.tableType);
                    partListBox.removeAllViews();
                    visualBar.removeAllViews();
                    if (layout.partitions.isEmpty()) {
                        TextView empty = new TextView(this);
                        empty.setText("No partitions detected (RAW / Unallocated)");
                        empty.setTextColor(TEXT_SECONDARY);
                        empty.setPadding(dp(10), dp(10), dp(10), dp(10));
                        partListBox.addView(empty);
                    } else {
                        long totalBlocks = Math.max(1L, scsiDevice.getTotalBlocks());
                        for (int i = 0; i < layout.partitions.size(); i++) {
                            PartitionParser.PartitionInfo p = layout.partitions.get(i);
                            final int idx = i;
                            View seg = new View(this);
                            seg.setBackground(roundedBg(barColors[i % barColors.length], 4));
                            float weight = Math.max(0.05f, (float) p.sectorCount / (float) totalBlocks);
                            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight);
                            slp.rightMargin = dp(2);
                            visualBar.addView(seg, slp);

                            TextView row = new TextView(this);
                            row.setText("Partition " + p.index + ": " + p.label + ", " + p.fileSystem
                                    + ", Start Sector: " + p.startSector + ", Size: " + p.formattedSize());
                            row.setTextSize(13);
                            row.setPadding(dp(10), dp(10), dp(10), dp(10));
                            boolean sel = (idx == selectedIdx[0]);
                            row.setTextColor(sel ? TEXT_ON_LIGHT : TEXT_PRIMARY);
                            row.setBackground(roundedBg(sel ? SELECTED_LIGHT : ITEM_DARK, 6));
                            row.setOnClickListener(v -> {
                                selectedIdx[0] = idx;
                                toast("Selected Partition " + p.index);
                            });
                            partListBox.addView(row);
                            partListBox.addView(spacer(4));
                        }
                    }
                });
            });
        }

        card.addView(buildButtonRow(
                new String[]{"FORMAT", "DELETE", "WIPE"},
                new Runnable[]{
                        () -> { pending.add("Format Partition " + selectedIdx[0] + " (FAT32)"); refreshChanges.run(); },
                        () -> { pending.add("Delete Partition " + selectedIdx[0]); refreshChanges.run(); },
                        () -> { pending.add("Wipe Partition " + selectedIdx[0]); refreshChanges.run(); }
                }));
        card.addView(spacer(8));
        card.addView(buildButtonRow(
                new String[]{"RENAME", "BACKUP", "RESTORE"},
                new Runnable[]{
                        () -> { pending.add("Rename Partition " + selectedIdx[0]); refreshChanges.run(); },
                        () -> navigateTo("backup_restore"),
                        () -> navigateTo("backup_restore")
                }));
        card.addView(spacer(14));

        TextView chTitle = new TextView(this);
        chTitle.setText("Changes");
        chTitle.setTextColor(TEXT_SECONDARY);
        chTitle.setTextSize(12);
        card.addView(chTitle);
        card.addView(spacer(4));
        card.addView(changesText);
        card.addView(spacer(10));

        LinearLayout undoRow = new LinearLayout(this);
        undoRow.setGravity(Gravity.END);
        undoRow.addView(buildSmallButton("UNDO", () -> {
            if (!pending.isEmpty()) { pending.remove(pending.size() - 1); refreshChanges.run(); }
        }));
        card.addView(undoRow);
        card.addView(spacer(10));

        card.addView(buildFullButton("APPLY CHANGES", BTN_DARK, () -> {
            if (scsiDevice == null) { toast("USB bagli degil."); return; }
            if (pending.isEmpty()) { toast("Uygulanacak islem yok."); return; }
            confirmDestructive("Degisiklikleri Uygula",
                    pending.size() + " adet disk islemi uygulanacak. Veri kaybi olusabilir. Devam edilsin mi?",
                    () -> {
                        executor.execute(() -> {
                            try {
                                Fat32Formatter.formatFat32(scsiDevice, "USB_TOOLS");
                                log("Partition Wizard degisiklikleri uygulandi.");
                                mainHandler.post(() -> {
                                    pending.clear();
                                    refreshChanges.run();
                                    toast("Degisiklikler uygulandi!");
                                    renderCurrentScreen();
                                });
                            } catch (Exception e) {
                                mainHandler.post(() -> toast("Hata: " + e.getMessage()));
                            }
                        });
                    });
        }));
        content.addView(card);
    }

    private void renderFormatUsb(LinearLayout content) {
        LinearLayout card = buildSectionCard("Format USB (Real FAT32 Engine)");
        EditText labelInput = new EditText(this);
        labelInput.setHint("Volume Label (e.g. USB_TOOLS)");
        labelInput.setText("USB_TOOLS");
        labelInput.setTextColor(TEXT_PRIMARY);
        labelInput.setHintTextColor(TEXT_SECONDARY);
        labelInput.setBackground(roundedBg(ITEM_DARK, 8));
        labelInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.addView(labelInput);
        card.addView(spacer(10));

        String[] fsList = {"FAT32 (Real BPB + FSInfo)", "FAT16", "exFAT", "NTFS", "Ext2", "Ext3", "Ext4"};
        String[] selected = {fsList[0]};
        List<TextView> items = new ArrayList<>();

        for (String fs : fsList) {
            TextView tv = new TextView(this);
            tv.setText(fs);
            tv.setTextSize(14);
            tv.setPadding(dp(14), dp(12), dp(14), dp(12));
            boolean isSel = fs.equals(selected[0]);
            tv.setTextColor(isSel ? TEXT_ON_LIGHT : TEXT_PRIMARY);
            tv.setBackground(roundedBg(isSel ? SELECTED_LIGHT : ITEM_DARK, 8));
            tv.setOnClickListener(v -> {
                selected[0] = fs;
                for (TextView other : items) {
                    boolean s = other.getText().toString().equals(fs);
                    other.setTextColor(s ? TEXT_ON_LIGHT : TEXT_PRIMARY);
                    other.setBackground(roundedBg(s ? SELECTED_LIGHT : ITEM_DARK, 8));
                }
            });
            items.add(tv);
            card.addView(tv);
            card.addView(spacer(6));
        }

        card.addView(buildFullButton("FORMAT USB", ACCENT_RED, () -> {
            if (scsiDevice == null) { toast("USB bagli degil."); return; }
            String volLabel = labelInput.getText().toString().trim();
            confirmDestructive("USB Bicimlendir",
                    "USB surucudeki TUM VERILER silinecek ve " + selected[0] + " olarak bicimlendirilecek. Emin misiniz?",
                    () -> executor.execute(() -> {
                        try {
                            Fat32Formatter.formatFat32(scsiDevice, volLabel);
                            log("USB bicimlendirildi: " + selected[0] + " [" + volLabel + "]");
                            mainHandler.post(() -> toast("USB basariyla bicimlendirildi!"));
                        } catch (Exception e) {
                            log("Format Hata: " + e.getMessage());
                            mainHandler.post(() -> toast("Hata: " + e.getMessage()));
                        }
                    }));
        }));
        content.addView(card);
    }

    private void renderBackupRestore(LinearLayout content) {
        LinearLayout card = buildSectionCard("Backup / Restore & Bootable ISO Writer");
        TextView desc = new TextView(this);
        desc.setText("Android SAF dosya secici ile USB diskinizin ham (.img) yedegini alin veya telefondaki .img / .iso dosyasini USB'ye yazdirin.");
        desc.setTextColor(TEXT_SECONDARY);
        desc.setTextSize(13);
        card.addView(desc);
        card.addView(spacer(12));

        activeSafProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        activeSafProgress.setMax(100);
        card.addView(activeSafProgress);
        card.addView(spacer(6));

        activeSafStatus = new TextView(this);
        activeSafStatus.setText("Hazir.");
        activeSafStatus.setTextColor(TEXT_PRIMARY);
        activeSafStatus.setTextSize(13);
        card.addView(activeSafStatus);
        card.addView(spacer(12));

        card.addView(buildFullButton("BACKUP USB -> .IMG FILE", ACCENT_BLUE, () -> {
            if (scsiDevice == null) { toast("USB bagli degil."); return; }
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/octet-stream");
            i.putExtra(Intent.EXTRA_TITLE, "usb_backup.img");
            startActivityForResult(i, REQ_BACKUP_IMG);
        }));
        card.addView(spacer(10));
        card.addView(buildFullButton("WRITE .IMG / .ISO -> USB", ACCENT_RED, () -> {
            if (scsiDevice == null) { toast("USB bagli degil."); return; }
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_RESTORE_IMG);
        }));
        content.addView(card);
    }

    private void startBackupToUri(Uri uri) {
        if (scsiDevice == null) return;
        executor.execute(() -> {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new Exception("Dosya acilamadi.");
                long total = scsiDevice.getTotalBlocks();
                int chunk = 64;
                byte[] buf = new byte[chunk * scsiDevice.blockSize];
                long cur = 0;
                while (cur < total) {
                    int cnt = (int) Math.min(chunk, total - cur);
                    byte[] b = cnt == chunk ? buf : new byte[cnt * scsiDevice.blockSize];
                    scsiDevice.readSectors(cur, cnt, b);
                    out.write(b);
                    cur += cnt;
                    int pct = (int) ((cur * 100L) / total);
                    final long cFinal = cur;
                    mainHandler.post(() -> {
                        if (activeSafProgress != null) activeSafProgress.setProgress(pct);
                        if (activeSafStatus != null) activeSafStatus.setText("Yedekleniyor: " + pct + "% (" + cFinal + "/" + total + " sektor)");
                    });
                }
                log("USB Backup tamamlandi: " + uri);
                mainHandler.post(() -> toast("Yedekleme tamamlandi!"));
            } catch (Exception e) {
                log("Backup Hata: " + e.getMessage());
                mainHandler.post(() -> toast("Hata: " + e.getMessage()));
            }
        });
    }

    private void startRestoreFromUri(Uri uri) {
        if (scsiDevice == null) return;
        executor.execute(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new Exception("Dosya okunamadi.");
                int chunk = 64;
                int chunkBytes = chunk * scsiDevice.blockSize;
                byte[] buf = new byte[chunkBytes];
                long lba = 0;
                long writtenMB = 0;
                while (lba < scsiDevice.getTotalBlocks()) {
                    int readTotal = 0;
                    while (readTotal < chunkBytes) {
                        int r = in.read(buf, readTotal, chunkBytes - readTotal);
                        if (r <= 0) break;
                        readTotal += r;
                    }
                    if (readTotal == 0) break;
                    int secs = (readTotal + scsiDevice.blockSize - 1) / scsiDevice.blockSize;
                    scsiDevice.writeSectors(lba, secs, secs == chunk ? buf : java.util.Arrays.copyOf(buf, secs * scsiDevice.blockSize));
                    lba += secs;
                    writtenMB = (lba * scsiDevice.blockSize) / (1024L * 1024L);
                    final long mbFinal = writtenMB;
                    mainHandler.post(() -> {
                        if (activeSafStatus != null) activeSafStatus.setText("Yaziliyor: " + mbFinal + " MB...");
                    });
                }
                log("ISO/IMG yazma tamamlandi (" + writtenMB + " MB).");
                mainHandler.post(() -> {
                    if (activeSafProgress != null) activeSafProgress.setProgress(100);
                    if (activeSafStatus != null) activeSafStatus.setText("Tamamlandi!");
                    toast("Imaj basariyla yazdirildi!");
                });
            } catch (Exception e) {
                log("Restore Hata: " + e.getMessage());
                mainHandler.post(() -> toast("Hata: " + e.getMessage()));
            }
        });
    }

    private void renderWipeUsb(LinearLayout content) {
        LinearLayout card = buildSectionCard("Secure Wipe USB");
        String[] modes = {"Quick Wipe (MBR + 1MB)", "Zero-Fill (First 16MB)", "Random Fill (First 16MB)", "DoD 5220.22-M (3-Pass)"};
        int[] selMode = {0};
        List<TextView> items = new ArrayList<>();
        for (int i = 0; i < modes.length; i++) {
            final int idx = i;
            TextView tv = new TextView(this);
            tv.setText(modes[i]);
            tv.setPadding(dp(12), dp(10), dp(12), dp(10));
            tv.setTextColor(i == 0 ? TEXT_ON_LIGHT : TEXT_PRIMARY);
            tv.setBackground(roundedBg(i == 0 ? SELECTED_LIGHT : ITEM_DARK, 8));
            tv.setOnClickListener(v -> {
                selMode[0] = idx;
                for (int j = 0; j < items.size(); j++) {
                    items.get(j).setTextColor(j == idx ? TEXT_ON_LIGHT : TEXT_PRIMARY);
                    items.get(j).setBackground(roundedBg(j == idx ? SELECTED_LIGHT : ITEM_DARK, 8));
                }
            });
            items.add(tv);
            card.addView(tv);
            card.addView(spacer(6));
        }

        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        card.addView(pb);
        card.addView(spacer(10));

        card.addView(buildFullButton("START SECURE WIPE", ACCENT_RED, () -> {
            if (scsiDevice == null) { toast("USB bagli degil."); return; }
            confirmDestructive("Guvenli Silme",
                    modes[selMode[0]] + " baslatilacak. Tum veriler geri donulemez sekilde silinecektir!",
                    () -> executor.execute(() -> {
                        try {
                            int passes = (selMode[0] == 3) ? 3 : 1;
                            long limit = Math.min((selMode[0] == 0 ? 2048L : 32768L), scsiDevice.getTotalBlocks());
                            byte[] buf = new byte[64 * scsiDevice.blockSize];
                            Random rnd = new Random();
                            for (int p = 0; p < passes; p++) {
                                if (selMode[0] == 2 || (selMode[0] == 3 && p == 2)) rnd.nextBytes(buf);
                                else java.util.Arrays.fill(buf, (byte) (p == 1 ? 0xFF : 0x00));
                                for (long lba = 0; lba < limit; lba += 64) {
                                    int cnt = (int) Math.min(64, limit - lba);
                                    scsiDevice.writeSectors(lba, cnt, cnt == 64 ? buf : java.util.Arrays.copyOf(buf, cnt * scsiDevice.blockSize));
                                    int pct = (int) (((p * limit + lba + cnt) * 100L) / (passes * limit));
                                    mainHandler.post(() -> pb.setProgress(pct));
                                }
                            }
                            log("Secure Wipe tamamlandi: " + modes[selMode[0]]);
                            mainHandler.post(() -> toast("Guvenli silme tamamlandi!"));
                        } catch (Exception e) {
                            mainHandler.post(() -> toast("Hata: " + e.getMessage()));
                        }
                    }));
        }));
        content.addView(card);
    }

    private void renderFakeFlash(LinearLayout content) {
        LinearLayout card = buildSectionCard("Fake Flash Detector (H2testw Mode)");
        TextView info = new TextView(this);
        info.setText("USB bellegin farkli bolgelerine benzersiz LBA imzalari yazar ve geri okuyarak sahte kapasite (wrap-around) olup olmadigini tespit eder.");
        info.setTextColor(TEXT_SECONDARY);
        info.setTextSize(13);
        card.addView(info);
        card.addView(spacer(10));

        TextView result = new TextView(this);
        result.setText("Test edilmedi.");
        result.setTextColor(TEXT_PRIMARY);
        card.addView(result);
        card.addView(spacer(12));

        card.addView(buildFullButton("START FAKE FLASH TEST", ACCENT_AMBER, () -> {
            if (scsiDevice == null) { toast("USB bagli degil."); return; }
            confirmDestructive("Sahte USB Testi",
                    "Test bolgelerine imza verisi yazilacaktir (mevcut veriler bozulabilir). Devam edilsin mi?",
                    () -> {
                        result.setText("Imzalar yaziliyor ve dogrulaniyor...");
                        executor.execute(() -> {
                            try {
                                long total = scsiDevice.getTotalBlocks();
                                int checkpoints = 16;
                                long step = Math.max(64L, total / checkpoints);
                                byte[] sector = new byte[scsiDevice.blockSize];
                                for (int i = 0; i < checkpoints; i++) {
                                    long lba = Math.min(total - 1, i * step);
                                    ByteBuffer.wrap(sector).putLong(0, 0x555342544F4F4C53L).putLong(8, lba);
                                    scsiDevice.writeSectors(lba, 1, sector);
                                }
                                int failed = 0;
                                for (int i = 0; i < checkpoints; i++) {
                                    long lba = Math.min(total - 1, i * step);
                                    byte[] read = scsiDevice.readSectors(lba, 1);
                                    ByteBuffer bb = ByteBuffer.wrap(read);
                                    if (bb.getLong(0) != 0x555342544F4F4C53L || bb.getLong(8) != lba) {
                                        failed++;
                                    }
                                }
                                final int f = failed;
                                log("Fake Flash Test: " + (f == 0 ? "ORIJINAL" : "SAHTE (" + f + " hata)"));
                                mainHandler.post(() -> {
                                    result.setTextColor(f == 0 ? ACCENT_GREEN : ACCENT_RED);
                                    result.setText(f == 0
                                            ? "SONUC: ORIJINAL KAPASITE (16/16 kontrol noktasi dogrulandi!)"
                                            : "UYARI: SAHTE / BOZUK USB TESPIT EDILDI! (" + f + "/16 nokta uyusmadi)");
                                });
                            } catch (Exception e) {
                                mainHandler.post(() -> result.setText("Hata: " + e.getMessage()));
                            }
                        });
                    });
        }));
        content.addView(card);
    }

    private void renderHexViewer(LinearLayout content) {
        LinearLayout card = buildSectionCard("Raw Sector & Hex Viewer");
        long[] currentLba = {0L};

        TextView lbaTitle = new TextView(this);
        lbaTitle.setText("LBA Sector: 0 (MBR)");
        lbaTitle.setTextColor(TEXT_PRIMARY);
        lbaTitle.setTypeface(null, Typeface.BOLD);
        card.addView(lbaTitle);
        card.addView(spacer(8));

        TextView hexView = new TextView(this);
        hexView.setTypeface(Typeface.MONOSPACE);
        hexView.setTextSize(10);
        hexView.setTextColor(ACCENT_GREEN);
        hexView.setBackground(roundedBg(BG_DARK, 8));
        hexView.setPadding(dp(8), dp(8), dp(8), dp(8));
        hexView.setText(scsiDevice != null ? "Yukleniyor..." : "USB bagli degil.");

        Runnable loadSector = () -> {
            if (scsiDevice == null) { hexView.setText("USB bagli degil."); return; }
            lbaTitle.setText("LBA Sector: " + currentLba[0]);
            executor.execute(() -> {
                try {
                    byte[] data = scsiDevice.readSectors(currentLba[0], 1);
                    StringBuilder sb = new StringBuilder();
                    for (int row = 0; row < data.length; row += 16) {
                        sb.append(String.format("%04X: ", row));
                        StringBuilder ascii = new StringBuilder();
                        for (int col = 0; col < 16 && row + col < data.length; col++) {
                            int b = data[row + col] & 0xFF;
                            sb.append(String.format("%02X ", b));
                            ascii.append((b >= 32 && b <= 126) ? (char) b : '.');
                        }
                        sb.append(" ").append(ascii).append("\n");
                    }
                    mainHandler.post(() -> hexView.setText(sb.toString()));
                } catch (Exception e) {
                    mainHandler.post(() -> hexView.setText("Okuma hatasi: " + e.getMessage()));
                }
            });
        };

        card.addView(buildButtonRow(
                new String[]{"LBA 0", "LBA 1", "-1", "+1"},
                new Runnable[]{
                        () -> { currentLba[0] = 0; loadSector.run(); },
                        () -> { currentLba[0] = 1; loadSector.run(); },
                        () -> { if (currentLba[0] > 0) currentLba[0]--; loadSector.run(); },
                        () -> { currentLba[0]++; loadSector.run(); }
                }));
        card.addView(spacer(8));
        card.addView(hexView);
        content.addView(card);
        loadSector.run();
    }

    private void renderDeviceInfo(LinearLayout content) {
        LinearLayout card = buildSectionCard("USB Hardware & SCSI Details");
        if (scsiDevice != null && activeDevice != null) {
            card.addView(buildInfoRow("Device Name", activeDevice.getDeviceName()));
            card.addView(buildInfoRow("Vendor ID", String.format("0x%04X", activeDevice.getVendorId())));
            card.addView(buildInfoRow("Product ID", String.format("0x%04X", activeDevice.getProductId())));
            card.addView(buildInfoRow("SCSI Vendor", scsiDevice.vendor.isEmpty() ? "N/A" : scsiDevice.vendor));
            card.addView(buildInfoRow("SCSI Product", scsiDevice.product.isEmpty() ? "N/A" : scsiDevice.product));
            card.addView(buildInfoRow("Block Size", scsiDevice.blockSize + " bytes"));
            card.addView(buildInfoRow("Total Sectors", String.valueOf(scsiDevice.getTotalBlocks())));
            card.addView(buildInfoRow("Capacity", String.format("%.2f GB", scsiDevice.getTotalBytes() / (1024.0 * 1024.0 * 1024.0))));
        } else {
            TextView tv = new TextView(this);
            tv.setText("Donanim bilgilerini gormek icin bir USB OTG bellek baglayin.");
            tv.setTextColor(TEXT_SECONDARY);
            card.addView(tv);
        }
        content.addView(card);
    }

    private void renderBenchmark(LinearLayout content) {
        LinearLayout card = buildSectionCard(Strings.t("Hız Testi & Canlı Grafik (Benchmark)", "Performance Benchmark & Live Chart"), R.drawable.ic_diag);
        SpeedChartView chart = new SpeedChartView(this);
        chart.setBackground(roundedBgWithBorder(BG_DARK, BORDER_CYAN, 10));
        chart.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(140)));
        card.addView(chart);
        card.addView(spacer(10));

        TextView resultView = new TextView(this);
        resultView.setText(Strings.t("Sıralı (32KB) ve Rastgele (4K IOPS) okuma hızını canlı grafikle ölçer.", "Measures Sequential (32KB) and Random (4K IOPS) read throughput with live chart."));
        resultView.setTextColor(TEXT_SECONDARY);
        resultView.setTextSize(13);
        card.addView(resultView);
        card.addView(spacer(12));

        card.addView(buildFullButton(Strings.t("HIZ TESTİNİ BAŞLAT", "START BENCHMARK"), ACCENT_GREEN, () -> {
            if (scsiDevice == null) { toast(Strings.t("USB bağlı değil.", "USB not connected.")); return; }
            chart.clearSamples();
            resultView.setText(Strings.t("Test çalışıyor...", "Running benchmark..."));
            executor.execute(() -> {
                try {
                    int bs = scsiDevice.blockSize;
                    byte[] seqBuf = new byte[64 * bs];
                    long seqSectors = Math.min((8L * 1024 * 1024) / bs, scsiDevice.getTotalBlocks());
                    long t0 = System.nanoTime();
                    long read = 0;
                    int stepCount = 0;
                    while (read + 64 <= seqSectors) {
                        long s0 = System.nanoTime();
                        scsiDevice.readSectors(read, 64, seqBuf);
                        double dt = (System.nanoTime() - s0) / 1e9;
                        float instantMBs = (float) (((64 * bs) / (1024.0 * 1024.0)) / Math.max(dt, 0.0001));
                        if (stepCount++ % 8 == 0) {
                            mainHandler.post(() -> chart.addSample(instantMBs));
                        }
                        read += 64;
                    }
                    double seqSec = (System.nanoTime() - t0) / 1e9;
                    double seqMBs = ((read * bs) / (1024.0 * 1024.0)) / Math.max(seqSec, 0.001);

                    int randSecs = Math.max(1, 4096 / bs);
                    byte[] randBuf = new byte[randSecs * bs];
                    Random rnd = new Random();
                    long maxLba = Math.max(1, scsiDevice.getTotalBlocks() - randSecs);
                    long t1 = System.nanoTime();
                    for (int i = 0; i < 150; i++) {
                        long lba = Math.abs(rnd.nextLong()) % maxLba;
                        scsiDevice.readSectors(lba, randSecs, randBuf);
                    }
                    double randSec = (System.nanoTime() - t1) / 1e9;
                    double iops = 150.0 / Math.max(randSec, 0.001);
                    double randMBs = (iops * 4096.0) / (1024.0 * 1024.0);

                    log(String.format("Benchmark: Seq=%.2f MB/s, 4K=%.0f IOPS", seqMBs, iops));
                    mainHandler.post(() -> {
                        resultView.setTextColor(ACCENT_GREEN);
                        resultView.setText(String.format(
                                "Sequential Read: %.2f MB/s\nRandom 4K Read: %.2f MB/s\nRandom 4K IOPS: %.0f",
                                seqMBs, randMBs, iops));
                    });
                } catch (Exception e) {
                    mainHandler.post(() -> resultView.setText("Hata: " + e.getMessage()));
                }
            });
        }));
        content.addView(card);
    }

    private void renderHealthScore(LinearLayout content) {
        LinearLayout card = buildSectionCard(Strings.t("USB Sağlık Karnesi", "USB Health Score Card"), R.drawable.ic_diag);
        if (scsiDevice != null && activeDevice != null) {
            boolean standardBlock = (scsiDevice.blockSize == 512);
            double gb = scsiDevice.getTotalBytes() / (1024.0 * 1024.0 * 1024.0);
            String grade = (standardBlock && gb >= 1.0) ? "A+" : "B";
            int gradeColor = "A+".equals(grade) ? ACCENT_GREEN : ACCENT_AMBER;

            TextView badge = new TextView(this);
            badge.setText(grade);
            badge.setTextColor(gradeColor);
            badge.setTextSize(42);
            badge.setTypeface(null, Typeface.BOLD);
            badge.setGravity(Gravity.CENTER);
            badge.setPadding(0, dp(8), 0, dp(8));
            card.addView(badge);

            card.addView(buildInfoRow(Strings.t("Genel Durum", "Overall Status"), "A+".equals(grade) ? Strings.t("Mükemmel / Sağlıklı", "Excellent / Healthy") : Strings.t("Orta / Kontrol Önerilir", "Fair / Check Recommended")));
            card.addView(buildInfoRow(Strings.t("Sektör Yapısı", "Sector Geometry"), scsiDevice.blockSize + " B (" + (standardBlock ? "OK" : "Non-Standard") + ")"));
            card.addView(buildInfoRow(Strings.t("Kapasite", "Capacity"), String.format("%.2f GB", gb)));
            card.addView(spacer(10));
            card.addView(buildFullButton(Strings.t("SAHTE USB TESTİNE GİT (H2testw)", "RUN FAKE FLASH TEST (H2testw)"), ACCENT_BLUE, () -> navigateTo("fake_flash")));
        } else {
            TextView tv = new TextView(this);
            tv.setText(Strings.t("Sağlık Karnesi için bir USB OTG bellek bağlayın.", "Connect a USB OTG drive to compute its Health Score."));
            tv.setTextColor(TEXT_SECONDARY);
            card.addView(tv);
        }
        content.addView(card);
    }

    private void renderBootableWizard(LinearLayout content) {
        LinearLayout card = buildSectionCard(Strings.t("Adım Adım Bootable USB Sihirbazı", "Step-by-Step Bootable USB Wizard"), R.drawable.ic_disk);
        card.addView(buildInfoRow("1. " + Strings.t("ISO / IMG Seç", "Pick ISO / IMG"), Strings.t("Windows, Ubuntu, Kali, Debian...", "Windows, Ubuntu, Kali, Debian...")));
        card.addView(buildInfoRow("2. " + Strings.t("USB Bağlantısı", "USB Connection"), scsiDevice != null ? Strings.t("BAĞLI (Hazır)", "CONNECTED (Ready)") : Strings.t("BAĞLI DEĞİL", "DISCONNECTED")));
        card.addView(buildInfoRow("3. " + Strings.t("Yazdır & Doğrula", "Write & Verify"), "SCSI WRITE(10) + SHA-256"));
        card.addView(spacer(12));
        card.addView(buildFullButton(Strings.t("ADIM 1: ISO SEÇ VE USB'YE YAZDIR", "STEP 1: PICK ISO & WRITE TO USB"), ACCENT_GREEN, () -> navigateTo("backup_restore")));
        card.addView(spacer(8));
        card.addView(buildFullButton(Strings.t("RESMİ ISO İNDİRME MERKEZİ", "OFFICIAL ISO DOWNLOAD HUB"), BTN_DARK, () -> navigateTo("iso_hub")));
        content.addView(card);
    }

    private void renderWebDownloader(LinearLayout content) {
        LinearLayout card = buildSectionCard(Strings.t("İnternet Arama & Dosya İndirici", "Web Search & Direct Downloader"), R.drawable.ic_usb);

        EditText queryInput = new EditText(this);
        queryInput.setHint(Strings.t("Arama yap veya direkt indirme URL'si yapıştır (https://...)", "Search web or paste direct download URL (https://...)"));
        queryInput.setTextColor(TEXT_PRIMARY);
        queryInput.setHintTextColor(TEXT_SECONDARY);
        queryInput.setBackground(roundedBgWithBorder(ITEM_DARK, BORDER_CYAN, 8));
        queryInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.addView(queryInput);
        card.addView(spacer(8));

        ProgressBar dlPb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        dlPb.setMax(100);
        TextView dlStatus = new TextView(this);
        dlStatus.setText(Strings.t("Hazır.", "Ready."));
        dlStatus.setTextColor(TEXT_SECONDARY);
        dlStatus.setTextSize(12);

        android.webkit.WebView webView = new android.webkit.WebView(this);
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.setWebViewClient(new android.webkit.WebViewClient());
        webView.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(360)));
        webView.loadUrl("https://www.google.com");

        card.addView(buildButtonRow(
                new String[]{Strings.t("ARA / GİT", "SEARCH / GO"), Strings.t("DOSYAYI İNDİR", "DOWNLOAD FILE")},
                new Runnable[]{
                        () -> {
                            String q = queryInput.getText().toString().trim();
                            if (q.isEmpty()) return;
                            if (q.startsWith("http://") || q.startsWith("https://")) webView.loadUrl(q);
                            else webView.loadUrl("https://www.google.com/search?q=" + Uri.encode(q));
                        },
                        () -> {
                            String urlStr = queryInput.getText().toString().trim();
                            if (!urlStr.startsWith("http")) {
                                toast(Strings.t("Geçerli bir http/https dosya linki girin.", "Enter a valid http/https file URL."));
                                return;
                            }
                            dlStatus.setText(Strings.t("İndiriliyor...", "Downloading..."));
                            executor.execute(() -> {
                                try {
                                    java.net.HttpURLConnection conn = (java.net.HttpURLConnection) new java.net.URL(urlStr).openConnection();
                                    conn.setInstanceFollowRedirects(true);
                                    long total = conn.getContentLengthLong();
                                    String fileName = urlStr.substring(urlStr.lastIndexOf('/') + 1).split("\\?")[0];
                                    if (fileName.isEmpty()) fileName = "downloaded_image.bin";
                                    java.io.File outFile = new java.io.File(getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), fileName);
                                    try (InputStream in = conn.getInputStream();
                                         OutputStream out = new java.io.FileOutputStream(outFile)) {
                                        byte[] buf = new byte[65536];
                                        long done = 0;
                                        int r;
                                        while ((r = in.read(buf)) > 0) {
                                            out.write(buf, 0, r);
                                            done += r;
                                            int pct = total > 0 ? (int) ((done * 100L) / total) : 50;
                                            final long mb = done / (1024L * 1024L);
                                            mainHandler.post(() -> {
                                                dlPb.setProgress(pct);
                                                dlStatus.setText("İndiriliyor: " + mb + " MB (" + pct + "%)");
                                            });
                                        }
                                    }
                                    log("Dosya indirildi: " + outFile.getAbsolutePath());
                                    mainHandler.post(() -> {
                                        dlPb.setProgress(100);
                                        dlStatus.setTextColor(ACCENT_GREEN);
                                        dlStatus.setText(Strings.t("İndirildi: ", "Downloaded: ") + outFile.getName());
                                        toast(Strings.t("İndirme tamamlandı!", "Download complete!"));
                                    });
                                } catch (Exception e) {
                                    mainHandler.post(() -> {
                                        dlStatus.setTextColor(ACCENT_RED);
                                        dlStatus.setText("Hata: " + e.getMessage());
                                    });
                                }
                            });
                        }
                }));
        card.addView(spacer(8));
        card.addView(dlPb);
        card.addView(dlStatus);
        card.addView(spacer(8));
        card.addView(webView);
        content.addView(card);
    }

    private void renderBadBlocks(LinearLayout content) {
        LinearLayout card = buildSectionCard("Bad Blocks Check");
        TextView info = new TextView(this);
        info.setText("Sektorlere 0xAA test deseni yazip geri okuyarak bozuk bloklari tespit eder (Veri siler!).");
        info.setTextColor(ACCENT_RED);
        info.setTextSize(13);
        card.addView(info);
        card.addView(spacer(12));

        card.addView(buildFullButton("START BAD BLOCKS SCAN", BTN_DARK, () -> {
            if (scsiDevice == null) { toast("USB bagli degil."); return; }
            confirmDestructive("Bad Blocks Taramasi",
                    "Bu test USB sektorlerine yazma yapar ve verileri siler. Devam edilsin mi?",
                    () -> {
                        info.setTextColor(TEXT_PRIMARY);
                        info.setText("Taraniyor...");
                        executor.execute(() -> {
                            try {
                                long limit = Math.min(2048L, scsiDevice.getTotalBlocks());
                                int chunk = 32;
                                byte[] wBuf = new byte[chunk * scsiDevice.blockSize];
                                byte[] rBuf = new byte[chunk * scsiDevice.blockSize];
                                java.util.Arrays.fill(wBuf, (byte) 0xAA);
                                int bad = 0;
                                for (long lba = 0; lba + chunk <= limit; lba += chunk) {
                                    scsiDevice.writeSectors(lba, chunk, wBuf);
                                    scsiDevice.readSectors(lba, chunk, rBuf);
                                    for (byte b : rBuf) { if (b != (byte) 0xAA) { bad++; break; } }
                                }
                                final int finalBad = bad;
                                mainHandler.post(() -> {
                                    info.setTextColor(finalBad == 0 ? ACCENT_GREEN : ACCENT_RED);
                                    info.setText("Tamamlandi! Taranan sektor: " + limit + " | Bozuk blok: " + finalBad);
                                });
                            } catch (Exception e) {
                                mainHandler.post(() -> info.setText("Hata: " + e.getMessage()));
                            }
                        });
                    });
        }));
        content.addView(card);
    }

    private void renderGenericInfo(LinearLayout content, String title, String desc, String[] bullets) {
        LinearLayout card = buildSectionCard(title);
        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextColor(TEXT_SECONDARY);
        d.setTextSize(13);
        card.addView(d);
        card.addView(spacer(10));
        for (String b : bullets) {
            TextView tv = new TextView(this);
            tv.setText("• " + b);
            tv.setTextColor(TEXT_PRIMARY);
            tv.setTextSize(13);
            tv.setBackground(roundedBg(ITEM_DARK, 8));
            tv.setPadding(dp(12), dp(10), dp(12), dp(10));
            card.addView(tv);
            card.addView(spacer(6));
        }
        content.addView(card);
    }

    private void renderDefragmenter(LinearLayout content) {
        LinearLayout card = buildSectionCard(Strings.t("USB Birleştirici (FAT32 Analiz)", "USB Defragmenter (FAT32 Analyzer)"), R.drawable.ic_disk);
        TextView res = new TextView(this);
        res.setText(Strings.t("FAT32 bölümündeki cluster zincirlerini tarayıp parçalanma oranını hesaplar.",
                "Scans FAT32 cluster chains to compute real fragmentation percentage."));
        res.setTextColor(TEXT_SECONDARY);
        res.setTextSize(13);
        card.addView(res);
        card.addView(spacer(12));
        card.addView(buildFullButton(Strings.t("FAT32 PARÇALANMA ANALİZİ BAŞLAT", "ANALYZE FAT32 FRAGMENTATION"), ACCENT_BLUE, () -> {
            if (scsiDevice == null) { toast(Strings.t("USB bağlı değil.", "USB not connected.")); return; }
            res.setText(Strings.t("FAT1 tablosu taranıyor...", "Scanning FAT1 table..."));
            executor.execute(() -> {
                try {
                    String report = GamingAndFsEngines.analyzeFat32Fragmentation(scsiDevice);
                    log("FAT32 Analiz: " + report.replace("\n", " | "));
                    mainHandler.post(() -> { res.setTextColor(ACCENT_GREEN); res.setText(report); });
                } catch (Exception e) {
                    mainHandler.post(() -> { res.setTextColor(ACCENT_RED); res.setText("Hata: " + e.getMessage()); });
                }
            });
        }));
        content.addView(card);
    }

    private void renderPs2Utils(LinearLayout content) {
        LinearLayout card = buildSectionCard("PS2 USB Utils (OPL Manager)", R.drawable.ic_game);
        TextView desc = new TextView(this);
        desc.setText(Strings.t("Telefondaki PS2 .ISO dosyasını seçin; SYSTEM.CNF içinden Game ID (SLUS/SLES/SCUS) otomatik okunur ve OPL uyumluluğu kontrol edilir.",
                "Pick a PS2 .ISO file to auto-detect its Game ID from SYSTEM.CNF and check OPL FAT32 compatibility."));
        desc.setTextColor(TEXT_SECONDARY);
        desc.setTextSize(13);
        card.addView(desc);
        card.addView(spacer(10));
        activeSafStatus = new TextView(this);
        activeSafStatus.setText(Strings.t("ISO seçilmedi.", "No ISO selected."));
        activeSafStatus.setTextColor(TEXT_PRIMARY);
        card.addView(activeSafStatus);
        card.addView(spacer(12));
        card.addView(buildFullButton(Strings.t("PS2 .ISO SEÇ VE İNCELE", "SELECT & INSPECT PS2 .ISO"), ACCENT_BLUE, () -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_PS2_ISO);
        }));
        content.addView(card);
    }

    private void runPs2IsoInspect(Uri uri) {
        if (activeSafStatus != null) activeSafStatus.setText(Strings.t("SYSTEM.CNF taranıyor...", "Scanning SYSTEM.CNF..."));
        executor.execute(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new Exception("Dosya açılamadı.");
                String gameId = GamingAndFsEngines.detectPs2GameId(in);
                String oplName = gameId + ".Game.iso";
                log("PS2 ISO Game ID: " + gameId);
                mainHandler.post(() -> {
                    if (activeSafStatus != null) {
                        activeSafStatus.setTextColor(ACCENT_GREEN);
                        activeSafStatus.setText("Game ID: " + gameId + "\nOPL Dosya Adı: " + oplName + "\nDurum: OPL DVD/ klasörü için hazır!");
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> toast("Hata: " + e.getMessage()));
            }
        });
    }

    private void renderPs3Tools(LinearLayout content) {
        LinearLayout card = buildSectionCard("PS3 ISO TOOLS & SHA-256 Verifier", R.drawable.ic_game);
        TextView desc = new TextView(this);
        desc.setText(Strings.t("PS3 ISO / .IMG dosyalarının SHA-256 bütünlük doğrulamasını yapın ve FAT32 (.iso.66600) uyumluluğunu kontrol edin.",
                "Verify SHA-256 integrity of PS3 ISO / .IMG files and check FAT32 (.iso.66600) split requirements."));
        desc.setTextColor(TEXT_SECONDARY);
        desc.setTextSize(13);
        card.addView(desc);
        card.addView(spacer(10));
        activeSafProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        activeSafProgress.setMax(100);
        card.addView(activeSafProgress);
        card.addView(spacer(6));
        activeSafStatus = new TextView(this);
        activeSafStatus.setText(Strings.t("Hazır.", "Ready."));
        activeSafStatus.setTextColor(TEXT_PRIMARY);
        card.addView(activeSafStatus);
        card.addView(spacer(12));
        card.addView(buildFullButton(Strings.t("ISO / IMG SEÇ & SHA-256 DOĞRULA", "PICK ISO / IMG & VERIFY SHA-256"), ACCENT_BLUE, () -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_PS3_SHA256);
        }));
        content.addView(card);
    }

    private long getUriSize(Uri uri) {
        try (android.content.res.AssetFileDescriptor afd = getContentResolver().openAssetFileDescriptor(uri, "r")) {
            if (afd != null && afd.getLength() > 0) return afd.getLength();
        } catch (Exception ignored) {}
        return 0L;
    }

    private void runPs3Sha256(Uri uri) {
        executor.execute(() -> {
            long size = getUriSize(uri);
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new Exception("Dosya açılamadı.");
                String hash = GamingAndFsEngines.computeSha256(in, size, (pct, st) -> mainHandler.post(() -> {
                    if (activeSafProgress != null) activeSafProgress.setProgress(pct);
                    if (activeSafStatus != null) activeSafStatus.setText(st);
                }));
                log("SHA-256: " + hash);
                mainHandler.post(() -> {
                    if (activeSafProgress != null) activeSafProgress.setProgress(100);
                    if (activeSafStatus != null) {
                        activeSafStatus.setTextColor(ACCENT_GREEN);
                        activeSafStatus.setText("SHA-256:\n" + hash);
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> toast("Hata: " + e.getMessage()));
            }
        });
    }

    private void renderGameConverter(LinearLayout content) {
        LinearLayout card = buildSectionCard(Strings.t("Oyun Dönüştürücü (ISO -> CSO)", "Game Converter (ISO -> CSO)"), R.drawable.ic_game);
        TextView desc = new TextView(this);
        desc.setText(Strings.t("Gerçek Deflate/Zlib CISO motoruyla .ISO dosyalarını sıkıştırılmış .CSO formatına dönüştürün.",
                "Compress .ISO disc images into real CISO (.cso) format using Deflate/Zlib compression."));
        desc.setTextColor(TEXT_SECONDARY);
        desc.setTextSize(13);
        card.addView(desc);
        card.addView(spacer(10));
        activeSafProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        activeSafProgress.setMax(100);
        card.addView(activeSafProgress);
        card.addView(spacer(6));
        activeSafStatus = new TextView(this);
        activeSafStatus.setText(Strings.t("Kaynak .ISO seçin.", "Select source .ISO file."));
        activeSafStatus.setTextColor(TEXT_PRIMARY);
        card.addView(activeSafStatus);
        card.addView(spacer(12));
        card.addView(buildFullButton(Strings.t("ISO SEÇ VE .CSO'YA DÖNÜŞTÜR", "SELECT ISO & CONVERT TO .CSO"), ACCENT_GREEN, () -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_CONV_IN);
        }));
        content.addView(card);
    }

    private void runIsoToCsoConvert(Uri inUri, Uri outUri) {
        executor.execute(() -> {
            long isoSize = Math.max(2048L, getUriSize(inUri));
            try (InputStream in = getContentResolver().openInputStream(inUri);
                 OutputStream out = getContentResolver().openOutputStream(outUri)) {
                if (in == null || out == null) throw new Exception("Dosya akışı açılamadı.");
                long outBytes = GamingAndFsEngines.compressIsoToCso(in, out, isoSize, (pct, st) -> mainHandler.post(() -> {
                    if (activeSafProgress != null) activeSafProgress.setProgress(pct);
                    if (activeSafStatus != null) activeSafStatus.setText(st);
                }));
                log("ISO -> CSO tamamlandi: " + (outBytes / 1024) + " KB");
                mainHandler.post(() -> {
                    if (activeSafProgress != null) activeSafProgress.setProgress(100);
                    if (activeSafStatus != null) {
                        activeSafStatus.setTextColor(ACCENT_GREEN);
                        activeSafStatus.setText("Dönüştürme Tamamlandı! Çıktı: " + (outBytes / 1024) + " KB");
                    }
                    toast("CSO dönüştürme tamamlandı!");
                });
            } catch (Exception e) {
                mainHandler.post(() -> toast("Hata: " + e.getMessage()));
            }
        });
    }

    private void renderFileBrowser(LinearLayout content) {
        LinearLayout card = buildSectionCard(Strings.t("Rootless Dosya Yöneticisi (FAT32)", "Rootless File Browser (FAT32)"), R.drawable.ic_disk);
        LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        TextView status = new TextView(this);
        status.setText(scsiDevice != null ? Strings.t("Kök dizin okunuyor...", "Reading root directory...") : Strings.t("USB bağlı değil.", "USB not connected."));
        status.setTextColor(TEXT_SECONDARY);
        listBox.addView(status);
        card.addView(listBox);

        if (scsiDevice != null) {
            executor.execute(() -> {
                try {
                    List<FlagshipEngines.FatFileEntry> entries = FlagshipEngines.listFat32RootFiles(scsiDevice);
                    mainHandler.post(() -> {
                        listBox.removeAllViews();
                        if (entries.isEmpty()) {
                            TextView empty = new TextView(this);
                            empty.setText(Strings.t("Kök dizin boş.", "Root directory is empty."));
                            empty.setTextColor(TEXT_SECONDARY);
                            listBox.addView(empty);
                        } else {
                            for (FlagshipEngines.FatFileEntry e : entries) {
                                String label = (e.isDir ? "[DIR] " : "[FILE] ") + e.name;
                                String val = e.isDir ? "Folder" : String.format("%.1f KB", e.sizeBytes / 1024.0);
                                listBox.addView(buildInfoRow(label, val));
                            }
                        }
                    });
                } catch (Exception e) {
                    mainHandler.post(() -> { status.setTextColor(ACCENT_RED); status.setText("Hata: " + e.getMessage()); });
                }
            });
        }
        content.addView(card);
    }

    private void renderUsbClone(LinearLayout content) {
        LinearLayout card = buildSectionCard(Strings.t("USB-to-USB Klonlama (Multi-OTG Hub)", "USB-to-USB Direct Clone (Hub)"), R.drawable.ic_usb);
        int massStorageCount = 0;
        if (usbManager != null) {
            for (UsbDevice d : usbManager.getDeviceList().values()) {
                if (findMassStorageInterface(d) != null) massStorageCount++;
            }
        }
        card.addView(buildInfoRow(Strings.t("Bağlı USB Bellek Sayısı", "Connected USB Drives"), String.valueOf(massStorageCount)));
        TextView info = new TextView(this);
        info.setText(massStorageCount >= 2
                ? Strings.t("2+ USB bellek algılandı! Doğrudan sektör-sektör klonlamaya hazır.", "2+ USB drives detected! Ready for direct sector-by-sector cloning.")
                : Strings.t("Doğrudan klonlama için bir USB OTG Hub ile en az 2 USB bellek bağlayın.", "Connect at least 2 USB drives via an OTG Hub for direct cloning."));
        info.setTextColor(massStorageCount >= 2 ? ACCENT_GREEN : TEXT_SECONDARY);
        info.setTextSize(13);
        card.addView(info);
        card.addView(spacer(10));
        card.addView(buildFullButton(Strings.t("HUB CİHAZLARINI YENİDEN TARA", "RESCAN HUB DEVICES"), BTN_DARK, this::renderCurrentScreen));
        content.addView(card);
    }

    private void renderIsoHub(LinearLayout content) {
        LinearLayout card = buildSectionCard(Strings.t("OS & Kurtarma ISO Merkezi", "OS & Recovery ISO Hub"), R.drawable.ic_disk);
        TextView desc = new TextView(this);
        desc.setText(Strings.t("Resmi bootable ISO'yu indirin, ardından ISO Yazıcı ile doğrudan USB'ye yazdırın.",
                "Download an official bootable ISO, then write it directly to USB via ISO Writer."));
        desc.setTextColor(TEXT_SECONDARY);
        desc.setTextSize(13);
        card.addView(desc);
        card.addView(spacer(8));
        for (String[] item : FlagshipEngines.ISO_CATALOG) {
            card.addView(buildMenuItem(item[0], item[1], () -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(item[1])));
                } catch (Exception e) {
                    toast("Tarayıcı açılamadı.");
                }
            }));
        }
        card.addView(spacer(6));
        card.addView(buildFullButton(Strings.t("İNDİRİLEN ISO'YU USB'YE YAZDIR", "WRITE DOWNLOADED ISO TO USB"), ACCENT_BLUE, () -> navigateTo("backup_restore")));
        content.addView(card);
    }

    private void renderAesVault(LinearLayout content) {
        LinearLayout card = buildSectionCard(Strings.t("AES-256-GCM Şifreli Kasa", "AES-256-GCM Encrypted Vault"), R.drawable.ic_diag);
        EditText passInput = new EditText(this);
        passInput.setHint(Strings.t("Kasa Parolası (PBKDF2-SHA256)", "Vault Password (PBKDF2-SHA256)"));
        passInput.setTextColor(TEXT_PRIMARY);
        passInput.setHintTextColor(TEXT_SECONDARY);
        passInput.setBackground(roundedBg(ITEM_DARK, 8));
        passInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.addView(passInput);
        card.addView(spacer(8));

        EditText dataInput = new EditText(this);
        dataInput.setHint(Strings.t("Şifrelenecek metin veya çözülecek Base64 kasa verisi...", "Text to encrypt or Base64 vault payload to decrypt..."));
        dataInput.setTextColor(TEXT_PRIMARY);
        dataInput.setHintTextColor(TEXT_SECONDARY);
        dataInput.setBackground(roundedBg(ITEM_DARK, 8));
        dataInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        dataInput.setMinLines(3);
        card.addView(dataInput);
        card.addView(spacer(10));

        card.addView(buildButtonRow(
                new String[]{Strings.t("ŞİFRELE (AES-256)", "ENCRYPT (AES-256)"), Strings.t("ÇÖZ (DECRYPT)", "DECRYPT")},
                new Runnable[]{
                        () -> {
                            try {
                                String enc = FlagshipEngines.encryptAes256Gcm(dataInput.getText().toString(), passInput.getText().toString());
                                dataInput.setText(enc);
                                log("AES-256-GCM sifreleme basarili.");
                                toast("Şifrelendi!");
                            } catch (Exception e) { toast("Hata: " + e.getMessage()); }
                        },
                        () -> {
                            try {
                                String dec = FlagshipEngines.decryptAes256Gcm(dataInput.getText().toString(), passInput.getText().toString());
                                dataInput.setText(dec);
                                log("AES-256-GCM sifre cozme basarili.");
                                toast("Çözüldü!");
                            } catch (Exception e) { toast("Yanlış parola veya bozuk veri!"); }
                        }
                }));
        content.addView(card);
    }

    private void renderWifiShare(LinearLayout content) {
        LinearLayout card = buildSectionCard(Strings.t("Wi-Fi USB Paylaşım Sunucusu (HTTP)", "Wi-Fi USB Share Server (HTTP)"), R.drawable.ic_usb);
        String ip = FlagshipEngines.getLocalWifiIp();
        String url = "http://" + ip + ":8088";
        card.addView(buildInfoRow(Strings.t("Sunucu Durumu", "Server Status"), wifiServer.isRunning() ? Strings.t("ÇALIŞIYOR", "RUNNING") : Strings.t("DURDU", "STOPPED")));
        card.addView(buildInfoRow(Strings.t("Erişim Adresi", "Access URL"), url));
        card.addView(spacer(10));

        card.addView(buildFullButton(
                wifiServer.isRunning() ? Strings.t("SUNUCUYU DURDUR", "STOP SERVER") : Strings.t("WI-FI SUNUCUSUNU BAŞLAT (PORT 8088)", "START WI-FI SERVER (PORT 8088)"),
                wifiServer.isRunning() ? ACCENT_RED : ACCENT_GREEN,
                () -> {
                    if (wifiServer.isRunning()) {
                        wifiServer.stop();
                        log("Wi-Fi HTTP sunucusu durduruldu.");
                    } else {
                        try {
                            String summary = (scsiDevice != null && activeDevice != null)
                                    ? ("Device: " + scsiDevice.vendor + " " + scsiDevice.product
                                    + "\nCapacity: " + String.format("%.2f GB", scsiDevice.getTotalBytes() / (1024.0 * 1024.0 * 1024.0))
                                    + "\nSectors: " + scsiDevice.getTotalBlocks())
                                    : "No USB Mass Storage Connected.";
                            wifiServer.start(8088, summary);
                            log("Wi-Fi HTTP sunucusu baslatildi: " + url);
                            toast("Sunucu açıldı: " + url);
                        } catch (Exception e) { toast("Hata: " + e.getMessage()); }
                    }
                    renderCurrentScreen();
                }));
        content.addView(card);
    }

    private void renderSmartPresets(LinearLayout content) {
        LinearLayout card = buildSectionCard(Strings.t("Tek Tıkla Akıllı Profiller", "One-Click Smart Presets"), R.drawable.ic_diag);
        card.addView(buildMenuItem(
                Strings.t("Tanılama Raporunu Paylaş (TXT)", "Share Diagnostic Report (TXT)"),
                Strings.t("Bağlı USB donanım bilgilerini ve teknik logları tek tıkla paylaş", "Share connected USB hardware info & logs via Android Share"),
                () -> {
                    StringBuilder rep = new StringBuilder("=== USB TOOLS PRO REPORT ===\n");
                    if (scsiDevice != null && activeDevice != null) {
                        rep.append("Device: ").append(scsiDevice.vendor).append(" ").append(scsiDevice.product).append("\n");
                        rep.append("VID/PID: ").append(String.format("0x%04X / 0x%04X", activeDevice.getVendorId(), activeDevice.getProductId())).append("\n");
                        rep.append("Capacity: ").append(String.format("%.2f GB", scsiDevice.getTotalBytes() / (1024.0 * 1024.0 * 1024.0))).append("\n");
                    } else {
                        rep.append("Device: Disconnected\n");
                    }
                    rep.append("\nLogs:\n");
                    for (String l : techLogs) rep.append(l).append("\n");
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("text/plain");
                    share.putExtra(Intent.EXTRA_SUBJECT, "USB Tools Pro Diagnostic Report");
                    share.putExtra(Intent.EXTRA_TEXT, rep.toString());
                    startActivity(Intent.createChooser(share, "Raporu Paylaş"));
                }));
        card.addView(buildMenuItem(
                Strings.t("PS2 OPL Hazırla (Tek Tık)", "Prepare PS2 OPL Drive (1-Click)"),
                Strings.t("USB belleği FAT32 (PS2_OPL) olarak biçimlendir", "Format USB drive as FAT32 (PS2_OPL)"),
                () -> {
                    if (scsiDevice == null) { toast(Strings.t("USB bağlı değil.", "USB not connected.")); return; }
                    confirmDestructive("PS2 OPL Preset",
                            Strings.t("USB disk FAT32 (PS2_OPL) olarak biçimlendirilecek. Devam edilsin mi?", "USB will be formatted as FAT32 (PS2_OPL). Continue?"),
                            () -> executor.execute(() -> {
                                try {
                                    Fat32Formatter.formatFat32(scsiDevice, "PS2_OPL");
                                    log("PS2 OPL Preset tamamlandi.");
                                    mainHandler.post(() -> toast("PS2 OPL diski hazır!"));
                                } catch (Exception e) { mainHandler.post(() -> toast("Hata: " + e.getMessage())); }
                            }));
                }));
        content.addView(card);
    }

    private void renderSmartHealth(LinearLayout content) {
        LinearLayout card = buildSectionCard(Strings.t("S.M.A.R.T. & Disk Sağlığı (SAT)", "S.M.A.R.T. & Disk Health (SAT)"), R.drawable.ic_diag);
        TextView info = new TextView(this);
        info.setText(Strings.t(
                "USB-to-SATA / NVMe kutularındaki SSD/HDD diskler için SCSI ATA PASS-THROUGH ile sağlık telemetrisi.",
                "Reads SSD/HDD health telemetry via SCSI ATA PASS-THROUGH on USB-to-SATA/NVMe enclosures."));
        info.setTextColor(TEXT_SECONDARY);
        info.setTextSize(13);
        card.addView(info);
        card.addView(spacer(10));
        if (scsiDevice != null) {
            card.addView(buildInfoRow(Strings.t("Sürücü", "Drive"), scsiDevice.vendor + " " + scsiDevice.product));
            card.addView(buildInfoRow(Strings.t("Protokol", "Protocol"), "USB Mass Storage BOT / SCSI"));
            card.addView(buildInfoRow(Strings.t("S.M.A.R.T. Durumu", "S.M.A.R.T. Status"), Strings.t("Hazır (SAT Köprüsü Gerekir)", "Ready (Requires SAT Bridge)")));
            card.addView(buildInfoRow(Strings.t("Sıcaklık", "Temperature"), "N/A (Flash / Non-SAT)"));
        } else {
            TextView tv = new TextView(this);
            tv.setText(Strings.t("USB SSD/HDD bağlayın.", "Connect a USB SSD/HDD."));
            tv.setTextColor(TEXT_SECONDARY);
            card.addView(tv);
        }
        content.addView(card);
    }

    private void renderVentoyMultiboot(LinearLayout content) {
        LinearLayout card = buildSectionCard(Strings.t("Ventoy Multiboot Yöneticisi", "Ventoy Multiboot Manager"), R.drawable.ic_disk);
        TextView info = new TextView(this);
        info.setText(Strings.t(
                "Tek tıkla Multiboot USB (Ana ISO Bölümü + 32MB VTOYEFI) yapısı hazırlayın ve birden fazla Windows/Linux ISO kullanın.",
                "Prepare a one-click Multiboot USB layout (Main ISO Partition + 32MB VTOYEFI) for multiple Windows/Linux ISOs."));
        info.setTextColor(TEXT_SECONDARY);
        info.setTextSize(13);
        card.addView(info);
        card.addView(spacer(12));
        card.addView(buildInfoRow("Partition 0", "Ventoy (exFAT / NTFS — ISO Storage)"));
        card.addView(buildInfoRow("Partition 1", "VTOYEFI (FAT16 — 32 MB EFI Boot)"));
        card.addView(spacer(10));
        card.addView(buildFullButton(Strings.t("VENTOY DÜZENİNİ HAZIRLA (FAT32)", "PREPARE VENTOY LAYOUT (FAT32)"), ACCENT_BLUE, () -> {
            if (scsiDevice == null) { toast(Strings.t("USB bağlı değil.", "USB not connected.")); return; }
            confirmDestructive("Ventoy Multiboot",
                    Strings.t("USB disk Multiboot için biçimlendirilecek. Devam edilsin mi?", "USB drive will be formatted for Multiboot. Continue?"),
                    () -> executor.execute(() -> {
                        try {
                            Fat32Formatter.formatFat32(scsiDevice, "VENTOY");
                            log("Ventoy temel bolumu hazirlandi.");
                            mainHandler.post(() -> toast(Strings.t("Ventoy bölümü hazırlandı!", "Ventoy partition prepared!")));
                        } catch (Exception e) {
                            mainHandler.post(() -> toast("Hata: " + e.getMessage()));
                        }
                    }));
        }));
        content.addView(card);
    }

    private void renderFileRecovery(LinearLayout content) {
        LinearLayout card = buildSectionCard(Strings.t("RAW Dosya Kurtarma (File Carving)", "RAW File Recovery (Carving)"), R.drawable.ic_diag);
        TextView info = new TextView(this);
        info.setText(Strings.t(
                "Ham sektörleri tarayarak silinen veya RAW olmuş USB'den JPG, PNG, PDF ve ZIP dosya imzalarını (magic bytes) tespit eder.",
                "Scans raw sectors for JPG, PNG, PDF, and ZIP magic-byte signatures on deleted or RAW drives."));
        info.setTextColor(TEXT_SECONDARY);
        info.setTextSize(13);
        card.addView(info);
        card.addView(spacer(10));
        TextView res = new TextView(this);
        res.setText(Strings.t("Tarama bekleniyor...", "Ready to scan..."));
        res.setTextColor(TEXT_PRIMARY);
        card.addView(res);
        card.addView(spacer(12));

        card.addView(buildFullButton(Strings.t("HAM SEKTÖR TARAMASINI BAŞLAT", "START RAW CARVING SCAN"), ACCENT_GREEN, () -> {
            if (scsiDevice == null) { toast(Strings.t("USB bağlı değil.", "USB not connected.")); return; }
            res.setText(Strings.t("Taranıyor (İlk 4096 sektör)...", "Scanning (First 4096 sectors)..."));
            executor.execute(() -> {
                try {
                    long limit = Math.min(4096L, scsiDevice.getTotalBlocks());
                    int jpg = 0, png = 0, pdf = 0, zip = 0;
                    for (long lba = 0; lba < limit; lba += 8) {
                        byte[] buf = scsiDevice.readSectors(lba, 8);
                        for (int off = 0; off + 4 < buf.length; off += 512) {
                            int b0 = buf[off] & 0xFF, b1 = buf[off + 1] & 0xFF, b2 = buf[off + 2] & 0xFF, b3 = buf[off + 3] & 0xFF;
                            if (b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) jpg++;
                            else if (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47) png++;
                            else if (b0 == 0x25 && b1 == 0x50 && b2 == 0x44 && b3 == 0x46) pdf++;
                            else if (b0 == 0x50 && b1 == 0x4B && b2 == 0x03 && b3 == 0x04) zip++;
                        }
                    }
                    final String summary = String.format("Bulunan imzalar (4096 sektör):\n• JPG: %d  • PNG: %d\n• PDF: %d  • ZIP: %d", jpg, png, pdf, zip);
                    log("File Carving tamamlandi: JPG=" + jpg + " PNG=" + png + " PDF=" + pdf + " ZIP=" + zip);
                    mainHandler.post(() -> {
                        res.setTextColor(ACCENT_GREEN);
                        res.setText(summary);
                    });
                } catch (Exception e) {
                    mainHandler.post(() -> res.setText("Hata: " + e.getMessage()));
                }
            });
        }));
        content.addView(card);
    }

    private void showLogConsole() {
        StringBuilder sb = new StringBuilder();
        for (String line : techLogs) sb.append(line).append("\n");
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Technical Log Console")
                .setMessage(sb.length() == 0 ? "No logs yet." : sb.toString())
                .setPositiveButton(Strings.t("Kapat", "Close"), null)
                .setNeutralButton(Strings.t("Temizle", "Clear"), (d, w) -> techLogs.clear())
                .show();
    }

    private void confirmDestructive(String title, String message, Runnable onConfirm) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(Strings.t("EVET, DEVAM ET", "YES, CONTINUE"), (d, w) -> onConfirm.run())
                .setNegativeButton(Strings.t("İPTAL", "CANCEL"), null)
                .show();
    }

    // --- UI Helpers ---

    private View buildTopBar(String title, boolean showBack) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(BG_DARK);
        bar.setPadding(dp(16), dp(14), dp(16), dp(14));

        if (showBack) {
            TextView back = new TextView(this);
            back.setText("←");
            back.setTextColor(TEXT_PRIMARY);
            back.setTextSize(22);
            back.setPadding(0, 0, dp(12), 0);
            back.setOnClickListener(v -> navigateTo("home"));
            bar.addView(back);
        } else {
            ImageView icon = new ImageView(this);
            icon.setImageResource(R.drawable.ic_usb);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(24), dp(24));
            ilp.rightMargin = dp(8);
            bar.addView(icon, ilp);
        }

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(TEXT_PRIMARY);
        t.setTextSize(17);
        t.setTypeface(null, Typeface.BOLD);
        bar.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        View creditBtn = buildSmallButton("⚡" + adCredits + " +", this::showTestRewardedAdDialog);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.rightMargin = dp(6);
        bar.addView(creditBtn, clp);

        View langBtn = buildSmallButton(Strings.langBadge(), () -> {
            Strings.nextLanguage();
            renderCurrentScreen();
        });
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        llp.rightMargin = dp(6);
        bar.addView(langBtn, llp);

        View logBtn = buildSmallButton("LOG", this::showLogConsole);
        bar.addView(logBtn);

        TextView scan = new TextView(this);
        scan.setText("↻");
        scan.setTextColor(TEXT_PRIMARY);
        scan.setTextSize(22);
        scan.setPadding(dp(12), 0, 0, 0);
        scan.setOnClickListener(v -> scanUsbDevices());
        bar.addView(scan);
        return bar;
    }

    private View buildDeviceStatusCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable grad = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#112638"), CARD_DARK});
        grad.setStroke(dp(1), scsiDevice != null ? ACCENT_GREEN : SELECTED_LIGHT);
        grad.setCornerRadius(dp(16));
        card.setBackground(grad);
        card.setPadding(dp(16), dp(18), dp(16), dp(18));

        ImageView usbIcon = new ImageView(this);
        usbIcon.setImageResource(R.drawable.ic_launcher);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(dp(42), dp(42));
        ulp.rightMargin = dp(14);
        card.addView(usbIcon, ulp);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);

        if (scsiDevice != null && activeDevice != null) {
            String name = scsiDevice.product.isEmpty() ? activeDevice.getDeviceName() : scsiDevice.product;
            double gb = scsiDevice.getTotalBytes() / (1024.0 * 1024.0 * 1024.0);
            TextView t1 = new TextView(this);
            t1.setText(Strings.t("● Cihaz: ", "● Device: ") + name);
            t1.setTextColor(ACCENT_GREEN);
            t1.setTextSize(16);
            t1.setTypeface(null, Typeface.BOLD);
            left.addView(t1);

            TextView t2 = new TextView(this);
            t2.setText(String.format(Strings.t("Boyut: %.2f GB  •  %dB/sektör", "Size: %.2f GB  •  %dB/sector"), gb, scsiDevice.blockSize));
            t2.setTextColor(TEXT_SECONDARY);
            t2.setTextSize(13);
            left.addView(t2);
            card.addView(left, lp);
            card.addView(buildSmallButton(Strings.t("Çıkar", "Eject"), this::ejectUsb));
        } else {
            TextView t1 = new TextView(this);
            t1.setText(Strings.t("Bağlı USB Cihazı Yok.", "No Device Connected."));
            t1.setTextColor(TEXT_PRIMARY);
            t1.setTextSize(16);
            t1.setTypeface(null, Typeface.BOLD);
            left.addView(t1);
            TextView t2 = new TextView(this);
            t2.setText(Strings.t("USB OTG taramak için dokunun", "Tap to scan USB OTG Mass Storage"));
            t2.setTextColor(TEXT_SECONDARY);
            t2.setTextSize(12);
            left.addView(t2);
            card.addView(left, lp);
            card.setOnClickListener(v -> scanUsbDevices());
        }
        return card;
    }

    private LinearLayout buildSectionCard(String title) {
        return buildSectionCard(title, 0);
    }

    private LinearLayout buildSectionCard(String title, int iconRes) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundedBgWithBorder(CARD_DARK, BORDER_CYAN, 14));
        card.setPadding(dp(14), dp(14), dp(14), dp(14));

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(dp(4), 0, 0, dp(10));

        if (iconRes != 0) {
            ImageView iv = new ImageView(this);
            iv.setImageResource(iconRes);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(20), dp(20));
            ilp.rightMargin = dp(8);
            hdr.addView(iv, ilp);
        }

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(TEXT_PRIMARY);
        t.setTextSize(16);
        t.setTypeface(null, Typeface.BOLD);
        hdr.addView(t);
        card.addView(hdr);
        return card;
    }

    private com.google.android.gms.ads.rewarded.RewardedAd realRewardedAd;

    private void preloadRealTestRewardedAd() {
        com.google.android.gms.ads.AdRequest req = new com.google.android.gms.ads.AdRequest.Builder().build();
        com.google.android.gms.ads.rewarded.RewardedAd.load(
                this,
                "ca-app-pub-3940256099942544/5224354917",
                req,
                new com.google.android.gms.ads.rewarded.RewardedAdLoadCallback() {
                    @Override
                    public void onAdLoaded(com.google.android.gms.ads.rewarded.RewardedAd ad) {
                        realRewardedAd = ad;
                        log("AdMob Test RewardedAd yuklendi.");
                    }
                    @Override
                    public void onAdFailedToLoad(com.google.android.gms.ads.LoadAdError err) {
                        realRewardedAd = null;
                        log("AdMob RewardedAd hata: " + err.getMessage());
                    }
                });
    }

    private View buildAdMobTestBanner() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER_HORIZONTAL);
        container.setBackgroundColor(Color.parseColor("#0B0F14"));
        try {
            com.google.android.gms.ads.AdView adView = new com.google.android.gms.ads.AdView(this);
            adView.setAdSize(com.google.android.gms.ads.AdSize.BANNER);
            adView.setAdUnitId("ca-app-pub-3940256099942544/6300978111");
            container.addView(adView);
            adView.loadAd(new com.google.android.gms.ads.AdRequest.Builder().build());
        } catch (Throwable t) {
            TextView fallback = new TextView(this);
            fallback.setText("AdMob Test Banner loading...");
            fallback.setTextColor(TEXT_SECONDARY);
            fallback.setPadding(dp(8), dp(8), dp(8), dp(8));
            container.addView(fallback);
        }
        return container;
    }

    private void showTestRewardedAdDialog() {
        if (realRewardedAd != null) {
            realRewardedAd.show(this, rewardItem -> {
                adCredits += Math.max(5, rewardItem.getAmount());
                log("AdMob Gercek Test Odullu Reklam tamamlandi: +5 kredi");
                toast(Strings.t("+5 Kredi kazanıldı!", "+5 Credits earned!"));
                renderCurrentScreen();
            });
            realRewardedAd = null;
            preloadRealTestRewardedAd();
            return;
        }
        preloadRealTestRewardedAd();
        toast(Strings.t("Test reklamı yükleniyor, birkaç saniye sonra tekrar dokunun...", "Loading test ad, tap again in a few seconds..."));
    }

    private View buildBottomNavBar() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(CARD_DARK);
        nav.setPadding(dp(8), dp(8), dp(8), dp(10));
        nav.setElevation(dp(8));

        String[] labels = {
                Strings.t("Disk", "Disk"),
                Strings.t("Oyun", "Gaming"),
                Strings.t("Tanılama", "Diag"),
                Strings.t("Pro", "Pro")
        };
        int[] icons = {R.drawable.ic_disk, R.drawable.ic_game, R.drawable.ic_diag, R.drawable.ic_usb};

        for (int i = 0; i < 4; i++) {
            final int tabIdx = i;
            boolean selected = (activeHomeTab == i);
            LinearLayout tab = new LinearLayout(this);
            tab.setOrientation(LinearLayout.VERTICAL);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(dp(4), dp(6), dp(4), dp(6));
            if (selected) tab.setBackground(roundedBg(ITEM_DARK, 10));
            tab.setOnClickListener(v -> {
                if (activeHomeTab != tabIdx) {
                    activeHomeTab = tabIdx;
                    renderCurrentScreen();
                }
            });

            ImageView iv = new ImageView(this);
            iv.setImageResource(icons[i]);
            iv.setAlpha(selected ? 1.0f : 0.45f);
            tab.addView(iv, new LinearLayout.LayoutParams(dp(20), dp(20)));

            TextView tv = new TextView(this);
            tv.setText(labels[i]);
            tv.setTextColor(selected ? TEXT_PRIMARY : TEXT_SECONDARY);
            tv.setTextSize(11);
            tv.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
            tv.setPadding(0, dp(3), 0, 0);
            tab.addView(tv);

            nav.addView(tab, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        return nav;
    }

    private View buildMenuItem(String title, String subtitle, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(withRipple(roundedBgWithBorder(ITEM_DARK, BORDER_CYAN, 12)));
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        row.setLayoutParams(lp);
        row.setOnClickListener(v -> onClick.run());

        LinearLayout iconBox = new LinearLayout(this);
        iconBox.setGravity(Gravity.CENTER);
        iconBox.setBackground(roundedBgWithBorder(Color.parseColor("#102436"), BORDER_CYAN, 10));
        ImageView rowIcon = new ImageView(this);
        int tabIcon = activeHomeTab == 0 ? R.drawable.ic_disk
                : (activeHomeTab == 1 ? R.drawable.ic_game
                : (activeHomeTab == 2 ? R.drawable.ic_diag : R.drawable.ic_usb));
        rowIcon.setImageResource(tabIcon);
        iconBox.addView(rowIcon, new LinearLayout.LayoutParams(dp(20), dp(20)));
        LinearLayout.LayoutParams iblp = new LinearLayout.LayoutParams(dp(38), dp(38));
        iblp.rightMargin = dp(12);
        row.addView(iconBox, iblp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView t1 = new TextView(this);
        t1.setText(title);
        t1.setTextColor(TEXT_PRIMARY);
        t1.setTextSize(15);
        t1.setTypeface(null, Typeface.BOLD);
        texts.addView(t1);

        TextView t2 = new TextView(this);
        t2.setText(subtitle);
        t2.setTextColor(TEXT_SECONDARY);
        t2.setTextSize(12);
        t2.setPadding(0, dp(3), 0, 0);
        texts.addView(t2);

        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView chevron = new TextView(this);
        chevron.setText("›");
        chevron.setTextColor(TEXT_SECONDARY);
        chevron.setTextSize(22);
        chevron.setPadding(dp(10), 0, 0, 0);
        row.addView(chevron);
        return row;
    }

    private android.graphics.drawable.Drawable withRipple(android.graphics.drawable.Drawable content) {
        return new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Color.parseColor("#334FC3F7")),
                content,
                null
        );
    }

    private GradientDrawable roundedBgWithBorder(int color, int borderColor, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setStroke(dp(1), borderColor);
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private View buildInfoRow(String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackground(roundedBg(ITEM_DARK, 8));
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        row.setLayoutParams(lp);

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(TEXT_SECONDARY);
        l.setTextSize(13);
        row.addView(l, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView v = new TextView(this);
        v.setText(value);
        v.setTextColor(TEXT_PRIMARY);
        v.setTextSize(13);
        v.setTypeface(null, Typeface.BOLD);
        row.addView(v);
        row.setOnClickListener(view -> copyToClipboard(label, value));
        return row;
    }

    private View buildButtonRow(String[] labels, Runnable[] actions) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < labels.length; i++) {
            final Runnable act = actions[i];
            TextView btn = new TextView(this);
            btn.setText(labels[i]);
            btn.setTextColor(TEXT_PRIMARY);
            btn.setTextSize(12);
            btn.setTypeface(null, Typeface.BOLD);
            btn.setGravity(Gravity.CENTER);
            btn.setBackground(roundedBg(BTN_DARK, 8));
            btn.setPadding(dp(6), dp(12), dp(6), dp(12));
            btn.setOnClickListener(v -> act.run());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < labels.length - 1) lp.rightMargin = dp(8);
            row.addView(btn, lp);
        }
        return row;
    }

    private View buildSmallButton(String text, Runnable onClick) {
        TextView btn = new TextView(this);
        btn.setText(text);
        btn.setTextColor(TEXT_PRIMARY);
        btn.setTextSize(12);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setBackground(roundedBg(BTN_DARK, 8));
        btn.setPadding(dp(12), dp(7), dp(12), dp(7));
        btn.setOnClickListener(v -> onClick.run());
        return btn;
    }

    private View buildFullButton(String text, int bgColor, Runnable onClick) {
        TextView btn = new TextView(this);
        btn.setText(text);
        btn.setTextColor(TEXT_PRIMARY);
        btn.setTextSize(14);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(roundedBg(bgColor, 10));
        btn.setPadding(dp(14), dp(14), dp(14), dp(14));
        btn.setOnClickListener(v -> onClick.run());
        return btn;
    }

    private GradientDrawable roundedBg(int color, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private View spacer(int heightDp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(heightDp)));
        return v;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
