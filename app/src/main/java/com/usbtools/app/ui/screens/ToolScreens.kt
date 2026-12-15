package com.usbtools.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usbtools.app.diagnostics.BadBlocksResult
import com.usbtools.app.diagnostics.BenchmarkResult
import com.usbtools.app.diagnostics.DiagnosticsEngine
import com.usbtools.app.disk.DiskOperations
import com.usbtools.app.disk.FileSystemType
import com.usbtools.app.gaming.GameFormat
import com.usbtools.app.nativebridge.NativeBridge
import com.usbtools.app.ui.components.SectionCard
import com.usbtools.app.ui.components.UsbDeviceStatusCard
import com.usbtools.app.ui.components.UsbToolsTopBar
import com.usbtools.app.ui.theme.*
import com.usbtools.app.usb.UsbConnectionState
import kotlinx.coroutines.launch

@Composable
fun ToolScaffold(
    title: String,
    usbState: UsbConnectionState,
    onBack: () -> Unit,
    onEject: () -> Unit,
    onScan: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        UsbToolsTopBar(title = title, showBack = true, onBack = onBack, onRefreshUsb = onScan)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            UsbDeviceStatusCard(state = usbState, onEject = onEject, onScan = onScan)
            content()
        }
    }
}

@Composable
fun FormatUsbScreen(
    usbState: UsbConnectionState,
    onBack: () -> Unit,
    onEject: () -> Unit,
    onScan: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val supportedFs = listOf(
        FileSystemType.FAT16, FileSystemType.FAT32, FileSystemType.EXFAT,
        FileSystemType.NTFS, FileSystemType.EXT2, FileSystemType.EXT3, FileSystemType.EXT4
    )
    var selectedFs by remember { mutableStateOf(FileSystemType.FAT32) }
    var status by remember { mutableStateOf<String?>(null) }
    var isRunning by remember { mutableStateOf(false) }

    ToolScaffold("FORMAT USB", usbState, onBack, onEject, onScan) {
        SectionCard("Select File System") {
            supportedFs.forEach { fs ->
                val selected = fs == selectedFs
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) SelectedLight else ItemDark)
                        .clickable { selectedFs = fs }
                        .padding(14.dp)
                ) {
                    Text(
                        text = fs.displayName,
                        color = if (selected) TextOnSelected else TextPrimary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
            status?.let { Text(it, color = AccentGreen, fontSize = 13.sp) }
            Button(
                onClick = {
                    if (usbState is UsbConnectionState.Connected) {
                        scope.launch {
                            isRunning = true
                            try {
                                DiskOperations.writeSingleMbrPartition(usbState.blockDevice, selectedFs)
                                status = "USB başarıyla ${selectedFs.displayName} (MBR) olarak biçimlendirildi."
                            } catch (e: Exception) {
                                status = "Hata: ${e.message}"
                            } finally {
                                isRunning = false
                            }
                        }
                    }
                },
                enabled = usbState is UsbConnectionState.Connected && !isRunning,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ButtonDark)
            ) {
                Text(if (isRunning) "FORMATTING..." else "FORMAT USB", color = TextPrimary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun WipeUsbScreen(
    usbState: UsbConnectionState,
    onBack: () -> Unit,
    onEject: () -> Unit,
    onScan: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var fullZero by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var isRunning by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    ToolScaffold("WIPE USB", usbState, onBack, onEject, onScan) {
        SectionCard("Wipe Options") {
            Text(
                "WARNING: All data and partition tables on the USB drive will be permanently erased.",
                color = AccentRed,
                fontSize = 13.sp
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Full Zero-Fill (Slow)", color = TextPrimary)
                Switch(checked = fullZero, onCheckedChange = { fullZero = it })
            }
            if (isRunning || progress > 0f) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
            status?.let { Text(it, color = AccentGreen, fontSize = 13.sp) }
            Button(
                onClick = {
                    if (usbState is UsbConnectionState.Connected) {
                        scope.launch {
                            isRunning = true
                            progress = 0f
                            try {
                                DiskOperations.wipeUsb(usbState.blockDevice, fullZero) { progress = it }
                                status = "USB başarıyla sıfırlandı."
                            } catch (e: Exception) {
                                status = "Hata: ${e.message}"
                            } finally {
                                isRunning = false
                            }
                        }
                    }
                },
                enabled = usbState is UsbConnectionState.Connected && !isRunning,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentRed)
            ) {
                Text(if (isRunning) "WIPING..." else "START WIPE", color = TextPrimary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun DeviceInfoScreen(
    usbState: UsbConnectionState,
    onBack: () -> Unit,
    onEject: () -> Unit,
    onScan: () -> Unit
) {
    ToolScaffold("DEVICE INFO", usbState, onBack, onEject, onScan) {
        SectionCard("USB Hardware & SCSI Details") {
            if (usbState is UsbConnectionState.Connected) {
                val d = usbState.device
                val s = usbState.scsiInfo
                InfoRow("Device Name", d.deviceName)
                InfoRow("Vendor ID", "0x%04X".format(d.vendorId))
                InfoRow("Product ID", "0x%04X".format(d.productId))
                InfoRow("SCSI Vendor", s.vendor.ifBlank { "N/A" })
                InfoRow("SCSI Product", s.product.ifBlank { "N/A" })
                InfoRow("Block Size", "${s.blockSize} bytes")
                InfoRow("Total Sectors", "${s.totalBlocks}")
                InfoRow("Total Capacity", "%.2f GB".format(s.totalBytes / (1024.0 * 1024.0 * 1024.0)))
                InfoRow("Native Engine", if (NativeBridge.isLoaded) NativeBridge.getNativeVersion() else "Kotlin Fallback")
            } else {
                Text("Connect a USB OTG drive to inspect hardware details.", color = TextSecondary, fontSize = 14.sp)
            }
        }
    }
}

@Composable
fun BenchmarkScreen(
    usbState: UsbConnectionState,
    onBack: () -> Unit,
    onEject: () -> Unit,
    onScan: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var isRunning by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var result by remember { mutableStateOf<BenchmarkResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    ToolScaffold("BENCHMARK", usbState, onBack, onEject, onScan) {
        SectionCard("Performance Test (Read)") {
            Text("Measures Sequential (32KB) and Random (4KB) read throughput.", color = TextSecondary, fontSize = 13.sp)
            if (isRunning) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
            result?.let { r ->
                InfoRow("Sequential Read", "%.2f MB/s".format(r.sequentialReadMBs))
                InfoRow("Random 4K Read", "%.2f MB/s".format(r.random4kReadMBs))
                InfoRow("Random 4K IOPS", "%.0f IOPS".format(r.random4kIops))
            }
            error?.let { Text(it, color = AccentRed, fontSize = 13.sp) }
            Button(
                onClick = {
                    if (usbState is UsbConnectionState.Connected) {
                        scope.launch {
                            isRunning = true
                            error = null
                            progress = 0f
                            try {
                                result = DiagnosticsEngine.runReadBenchmark(usbState.blockDevice) { progress = it }
                            } catch (e: Exception) {
                                error = e.message
                            } finally {
                                isRunning = false
                            }
                        }
                    }
                },
                enabled = usbState is UsbConnectionState.Connected && !isRunning,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ButtonDark)
            ) {
                Text(if (isRunning) "RUNNING..." else "START BENCHMARK", color = TextPrimary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun BadBlocksScreen(
    usbState: UsbConnectionState,
    onBack: () -> Unit,
    onEject: () -> Unit,
    onScan: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var isRunning by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var badCount by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<BadBlocksResult?>(null) }

    ToolScaffold("BAD BLOCKS CHECK", usbState, onBack, onEject, onScan) {
        SectionCard("Surface Pattern Verification (NDK)") {
            Text(
                "Writes 0xAA test pattern and reads back to detect bad blocks. Destructive test!",
                color = AccentRed,
                fontSize = 13.sp
            )
            if (isRunning) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text("Bad sectors found so far: $badCount", color = TextPrimary, fontSize = 13.sp)
            }
            result?.let { r ->
                InfoRow("Sectors Tested", "${r.sectorsTested}")
                InfoRow("Pattern", r.patternHex)
                InfoRow("Bad Sectors", "${r.badSectors.size}")
            }
            Button(
                onClick = {
                    if (usbState is UsbConnectionState.Connected) {
                        scope.launch {
                            isRunning = true
                            progress = 0f
                            badCount = 0
                            result = DiagnosticsEngine.runBadBlocksScan(usbState.blockDevice) { p, b ->
                                progress = p
                                badCount = b
                            }
                            isRunning = false
                        }
                    }
                },
                enabled = usbState is UsbConnectionState.Connected && !isRunning,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ButtonDark)
            ) {
                Text(if (isRunning) "SCANNING..." else "START BAD BLOCKS SCAN", color = TextPrimary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun GenericModuleScreen(
    title: String,
    sectionTitle: String,
    description: String,
    highlights: List<String>,
    usbState: UsbConnectionState,
    onBack: () -> Unit,
    onEject: () -> Unit,
    onScan: () -> Unit
) {
    ToolScaffold(title, usbState, onBack, onEject, onScan) {
        SectionCard(sectionTitle) {
            Text(description, color = TextSecondary, fontSize = 13.sp)
            highlights.forEach { item ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(ItemDark)
                        .padding(12.dp)
                ) {
                    Text(item, color = TextPrimary, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(ItemDark)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = TextSecondary, fontSize = 13.sp)
        Text(value, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
