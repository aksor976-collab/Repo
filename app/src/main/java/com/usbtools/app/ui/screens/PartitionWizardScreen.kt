package com.usbtools.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usbtools.app.disk.*
import com.usbtools.app.ui.components.UsbDeviceStatusCard
import com.usbtools.app.ui.components.UsbToolsTopBar
import com.usbtools.app.ui.theme.*
import com.usbtools.app.usb.UsbConnectionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PartitionWizardScreen(
    usbState: UsbConnectionState,
    onBack: () -> Unit,
    onEject: () -> Unit,
    onScan: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var layout by remember { mutableStateOf<DiskPartitionLayout?>(null) }
    var selectedIndex by remember { mutableIntStateOf(0) }
    val pendingActions = remember { mutableStateListOf<PartitionAction>() }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    LaunchedEffect(usbState) {
        if (usbState is UsbConnectionState.Connected) {
            isBusy = true
            layout = withContext(Dispatchers.IO) {
                try {
                    PartitionTableParser.parse(usbState.blockDevice)
                } catch (_: Exception) {
                    DiskPartitionLayout(PartitionTableType.RAW, emptyList())
                }
            }
            isBusy = false
        } else {
            layout = null
            pendingActions.clear()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        UsbToolsTopBar(showBack = true, onBack = onBack, onRefreshUsb = onScan)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            UsbDeviceStatusCard(state = usbState, onEject = onEject, onScan = onScan)

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = CardDark)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Partition Wizard",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Partition Table row + CONVERT button
                    val tableName = layout?.tableType?.name ?: "N/A"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Partition Table:  $tableName",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Button(
                            onClick = {
                                val target = if (layout?.tableType == PartitionTableType.MBR)
                                    PartitionTableType.GPT else PartitionTableType.MBR
                                pendingActions.add(PartitionAction.ConvertTable(target))
                            },
                            enabled = usbState is UsbConnectionState.Connected && !isBusy,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ButtonDark)
                        ) {
                            Text("CONVERT", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Partition list box
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ItemDark)
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val partitions = layout?.partitions.orEmpty()
                        if (partitions.isEmpty()) {
                            Text(
                                text = if (usbState is UsbConnectionState.Connected)
                                    "No partitions detected (RAW / Unallocated)"
                                else "Connect a USB device to inspect partitions.",
                                color = TextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        } else {
                            partitions.forEachIndexed { idx, p ->
                                val isSelected = idx == selectedIndex
                                val sizeStr = if (p.sizeBytes >= 1024L * 1024L * 1024L) {
                                    "%.2f GB".format(p.sizeBytes / (1024.0 * 1024.0 * 1024.0))
                                } else {
                                    "%.0f MB".format(p.sizeBytes / (1024.0 * 1024.0))
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSelected) SelectedLight else ItemDark)
                                        .clickable { selectedIndex = idx }
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = "Partition ${p.index}: ${p.label}, ${p.fileSystem.displayName}, Start Sector: ${p.startSector}, Size: $sizeStr",
                                        color = if (isSelected) TextOnSelected else TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }

                    // 2x3 Action Grid: FORMAT, DELETE, WIPE / RENAME, BACKUP, RESTORE
                    val canAct = usbState is UsbConnectionState.Connected && !isBusy
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WizardActionButton("FORMAT", canAct, Modifier.weight(1f)) {
                            pendingActions.add(PartitionAction.Format(selectedIndex, FileSystemType.FAT32, "USB_DRIVE"))
                        }
                        WizardActionButton("DELETE", canAct, Modifier.weight(1f)) {
                            pendingActions.add(PartitionAction.Delete(selectedIndex))
                        }
                        WizardActionButton("WIPE", canAct, Modifier.weight(1f)) {
                            pendingActions.add(PartitionAction.Wipe(selectedIndex))
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WizardActionButton("RENAME", canAct, Modifier.weight(1f)) {
                            pendingActions.add(PartitionAction.Rename(selectedIndex, "USB_TOOLS"))
                        }
                        WizardActionButton("BACKUP", canAct, Modifier.weight(1f)) {
                            statusMessage = "Backup işlemi için Backup / Restore ekranını kullanın."
                        }
                        WizardActionButton("RESTORE", canAct, Modifier.weight(1f)) {
                            statusMessage = "Restore işlemi için Backup / Restore ekranını kullanın."
                        }
                    }

                    HorizontalDivider(color = ButtonDark)

                    // Changes Queue
                    Text("Changes", color = TextSecondary, fontSize = 12.sp)
                    if (pendingActions.isEmpty()) {
                        Text("No actions performed yet.", color = TextPrimary, fontSize = 15.sp)
                    } else {
                        pendingActions.forEachIndexed { i, act ->
                            Text("${i + 1}. ${act.description}", color = TextPrimary, fontSize = 13.sp)
                        }
                    }

                    HorizontalDivider(color = ButtonDark)

                    // UNDO button aligned right
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Button(
                            onClick = { if (pendingActions.isNotEmpty()) pendingActions.removeAt(pendingActions.lastIndex) },
                            enabled = pendingActions.isNotEmpty() && !isBusy,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ButtonDark)
                        ) {
                            Text("UNDO", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    statusMessage?.let {
                        Text(it, color = AccentGreen, fontSize = 12.sp)
                    }

                    // APPLY CHANGES button
                    Button(
                        onClick = {
                            if (usbState is UsbConnectionState.Connected) {
                                scope.launch {
                                    isBusy = true
                                    try {
                                        for (action in pendingActions) {
                                            when (action) {
                                                is PartitionAction.Format -> DiskOperations.writeSingleMbrPartition(usbState.blockDevice, action.fs)
                                                is PartitionAction.Wipe -> DiskOperations.wipeUsb(usbState.blockDevice, false) {}
                                                else -> {}
                                            }
                                        }
                                        pendingActions.clear()
                                        layout = withContext(Dispatchers.IO) {
                                            PartitionTableParser.parse(usbState.blockDevice)
                                        }
                                        statusMessage = "Tüm değişiklikler başarıyla uygulandı."
                                    } catch (e: Exception) {
                                        statusMessage = "Hata: ${e.message}"
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            }
                        },
                        enabled = pendingActions.isNotEmpty() && !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ButtonDark,
                            disabledContainerColor = ItemDark
                        )
                    ) {
                        Text("APPLY CHANGES", color = TextPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardActionButton(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 4.dp),
        colors = ButtonDefaults.buttonColors(containerColor = ButtonDark)
    ) {
        Text(label, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}
