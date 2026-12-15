package com.usbtools.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.usbtools.app.ui.components.MenuItemCard
import com.usbtools.app.ui.components.SectionCard
import com.usbtools.app.ui.components.UsbDeviceStatusCard
import com.usbtools.app.ui.components.UsbToolsTopBar
import com.usbtools.app.ui.theme.BgDark
import com.usbtools.app.usb.UsbConnectionState

@Composable
fun HomeScreen(
    usbState: UsbConnectionState,
    onEject: () -> Unit,
    onScan: () -> Unit,
    onNavigate: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        UsbToolsTopBar(onRefreshUsb = onScan)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            UsbDeviceStatusCard(
                state = usbState,
                onEject = onEject,
                onScan = onScan
            )

            // 1. Disk Management
            SectionCard(title = "Disk Management") {
                MenuItemCard(
                    title = "Format USB",
                    subtitle = "Format USB Stick Support FAT16, FAT32, exFAT, NTFS, Ext2, Ext3, Ext4",
                    onClick = { onNavigate("format_usb") }
                )
                MenuItemCard(
                    title = "Partition Wizard",
                    subtitle = "Advanced partition management for USB devices",
                    onClick = { onNavigate("partition_wizard") }
                )
                MenuItemCard(
                    title = "USB Defragmenter",
                    subtitle = "Optimizes FAT32 and exFAT drives to improve performance and compatibility.",
                    onClick = { onNavigate("defragmenter") }
                )
                MenuItemCard(
                    title = "Wipe USB",
                    subtitle = "Wipe All USB Data.\n(All Data And Partitions Will Be Deleted)",
                    onClick = { onNavigate("wipe_usb") }
                )
                MenuItemCard(
                    title = "Backup / Restore",
                    subtitle = "Backup Or Restore Full Copy From USB Device.",
                    onClick = { onNavigate("backup_restore") }
                )
            }

            // 2. Gaming Tools
            SectionCard(title = "Gaming Tools") {
                MenuItemCard(
                    title = "PS2 USB Utils",
                    subtitle = "Manage PS2 Games on USB: Add ISO, Remove, Organize",
                    onClick = { onNavigate("ps2_utils") }
                )
                MenuItemCard(
                    title = "PS3 ISO TOOLS",
                    subtitle = "Manage PS3 ISO workflows: Make, Extract, Patch, Split",
                    onClick = { onNavigate("ps3_tools") }
                )
                MenuItemCard(
                    title = "Game Converter",
                    subtitle = "Convert between ISO, ZSO, CSO, CHD, BIN/CUE, and VCD formats.",
                    onClick = { onNavigate("game_converter") }
                )
            }

            // 3. Diagnostics & Info
            SectionCard(title = "Diagnostics & Info") {
                MenuItemCard(
                    title = "Device Info",
                    subtitle = "View detailed USB device information and diagnostics.",
                    onClick = { onNavigate("device_info") }
                )
                MenuItemCard(
                    title = "Benchmark",
                    subtitle = "Measure sequential and random USB performance.",
                    onClick = { onNavigate("benchmark") }
                )
                MenuItemCard(
                    title = "Bad Blocks Check",
                    subtitle = "Scan the device for bad blocks by writing test patterns and reading them back.",
                    onClick = { onNavigate("bad_blocks") }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
