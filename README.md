# USB Tools (Android — Kotlin + Jetpack Compose + NDK/C++)

Root gerektirmeyen (**rootless**) Android **USB OTG Mass Storage (SCSI Bulk-Only Transport)** disk yönetimi, oyun araçları ve donanım tanılama uygulaması.

## Mimari & Modüller

- **`usb/`**
  - `UsbDeviceManager.kt`: USB OTG Mass Storage keşfi, izin yönetimi (`ACTION_USB_PERMISSION`), takma/çıkarma dinleyicisi ve `Eject` yaşam döngüsü.
  - `ScsiBlockDevice.kt`: Android `UsbDeviceConnection.bulkTransfer()` üzerinden doğrudan **CBW/CSW + SCSI** (`INQUIRY`, `TEST UNIT READY`, `READ CAPACITY(10)`, `READ(10)`, `WRITE(10)`) ham sektör erişimi.
- **`disk/`**
  - `PartitionTableParser.kt`: MBR (LBA 0) ve GPT (`EFI PART` LBA 1) ayrıştırıcı + FAT16/FAT32/exFAT/NTFS/Ext2-4 tespiti.
  - `DiskOperations.kt`: Wipe USB (hızlı / tam zero-fill), tek bölümlü MBR oluşturma, ham `.img` Backup & Restore akışları.
- **`diagnostics/`**
  - `DiagnosticsEngine.kt`: Sıralı (32KB) ve rastgele (4KB IOPS) okuma hız testi (**Benchmark**) + NDK destekli **Bad Blocks** yüzey tarayıcı.
- **`gaming/`**
  - `GamingToolsEngine.kt`: PS2 OPL isimlendirme/bölme, PS3 ISO FAT32 `.66600` bölme ve `ISO / ZSO / CSO / CHD / BIN-CUE / VCD` dönüştürücü altyapısı.
- **`cpp/` (NDK C++17)**
  - `native_usb_core.cpp` & `NativeBridge.kt`: Yüksek hızlı Bad Blocks desen doldurma/doğrulama ve GPT CRC32 hesaplama.
- **`ui/` (Jetpack Compose Material 3 Dark)**
  - `HomeScreen.kt`: Disk Management, Gaming Tools, Diagnostics & Info ana menüsü.
  - `PartitionWizardScreen.kt`: MBR/GPT dönüştürme, bölüm listesi, 2x3 aksiyon ızgarası (`FORMAT / DELETE / WIPE / RENAME / BACKUP / RESTORE`), `Changes` kuyruğu, `UNDO` ve `APPLY CHANGES`.
  - `ToolScreens.kt`: Format USB, Wipe USB, Device Info, Benchmark, Bad Blocks ve Oyun Araçları ekranları.

## Derleme

Projeyi Android Studio'da (AGP 8.7+, JDK 17, NDK + CMake 3.22.1) açıp doğrudan derleyebilirsiniz:

```bash
./gradlew assembleDebug
```
