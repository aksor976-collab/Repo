package com.usbtools.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.usbtools.app.gaming.GameFormat
import com.usbtools.app.ui.screens.*
import com.usbtools.app.ui.theme.UsbToolsTheme
import com.usbtools.app.usb.UsbDeviceManager

class MainActivity : ComponentActivity() {

    private lateinit var usbDeviceManager: UsbDeviceManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        usbDeviceManager = UsbDeviceManager(applicationContext)
        usbDeviceManager.register()

        setContent {
            UsbToolsTheme {
                val navController = rememberNavController()
                val usbState by usbDeviceManager.connectionState.collectAsState()

                NavHost(navController = navController, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            usbState = usbState,
                            onEject = { usbDeviceManager.eject() },
                            onScan = { usbDeviceManager.scanForDevices() },
                            onNavigate = { route -> navController.navigate(route) }
                        )
                    }
                    composable("partition_wizard") {
                        PartitionWizardScreen(
                            usbState = usbState,
                            onBack = { navController.popBackStack() },
                            onEject = { usbDeviceManager.eject() },
                            onScan = { usbDeviceManager.scanForDevices() }
                        )
                    }
                    composable("format_usb") {
                        FormatUsbScreen(
                            usbState = usbState,
                            onBack = { navController.popBackStack() },
                            onEject = { usbDeviceManager.eject() },
                            onScan = { usbDeviceManager.scanForDevices() }
                        )
                    }
                    composable("wipe_usb") {
                        WipeUsbScreen(
                            usbState = usbState,
                            onBack = { navController.popBackStack() },
                            onEject = { usbDeviceManager.eject() },
                            onScan = { usbDeviceManager.scanForDevices() }
                        )
                    }
                    composable("device_info") {
                        DeviceInfoScreen(
                            usbState = usbState,
                            onBack = { navController.popBackStack() },
                            onEject = { usbDeviceManager.eject() },
                            onScan = { usbDeviceManager.scanForDevices() }
                        )
                    }
                    composable("benchmark") {
                        BenchmarkScreen(
                            usbState = usbState,
                            onBack = { navController.popBackStack() },
                            onEject = { usbDeviceManager.eject() },
                            onScan = { usbDeviceManager.scanForDevices() }
                        )
                    }
                    composable("bad_blocks") {
                        BadBlocksScreen(
                            usbState = usbState,
                            onBack = { navController.popBackStack() },
                            onEject = { usbDeviceManager.eject() },
                            onScan = { usbDeviceManager.scanForDevices() }
                        )
                    }
                    composable("backup_restore") {
                        GenericModuleScreen(
                            title = "BACKUP / RESTORE",
                            sectionTitle = "Full Raw Disk Image",
                            description = "Create or restore a bit-for-bit .img backup of your USB drive via Android Storage Access Framework (SAF).",
                            highlights = listOf(
                                "Backup USB -> .img (Sector-by-sector SCSI READ)",
                                "Restore .img -> USB (Sector-by-sector SCSI WRITE)"
                            ),
                            usbState = usbState,
                            onBack = { navController.popBackStack() },
                            onEject = { usbDeviceManager.eject() },
                            onScan = { usbDeviceManager.scanForDevices() }
                        )
                    }
                    composable("defragmenter") {
                        GenericModuleScreen(
                            title = "USB DEFRAGMENTER",
                            sectionTitle = "FAT32 / exFAT Optimizer",
                            description = "Analyzes cluster fragmentation on FAT32/exFAT drives to improve PS2/PS3 game loading compatibility.",
                            highlights = listOf(
                                "Cluster Chain Analyzer",
                                "Contiguous File Defragmentation"
                            ),
                            usbState = usbState,
                            onBack = { navController.popBackStack() },
                            onEject = { usbDeviceManager.eject() },
                            onScan = { usbDeviceManager.scanForDevices() }
                        )
                    }
                    composable("ps2_utils") {
                        GenericModuleScreen(
                            title = "PS2 USB UTILS",
                            sectionTitle = "Open PS2 Loader (OPL) Manager",
                            description = "Manage PS2 games on USB: Add ISO, auto-split >4GB games into ul.cfg format, remove, and organize DVD/CD folders.",
                            highlights = listOf(
                                "Auto-detect Game ID from SYSTEM.CNF",
                                "Split >4GB ISOs for FAT32 (ul.cfg)",
                                "Organize DVD/ and CD/ directories"
                            ),
                            usbState = usbState,
                            onBack = { navController.popBackStack() },
                            onEject = { usbDeviceManager.eject() },
                            onScan = { usbDeviceManager.scanForDevices() }
                        )
                    }
                    composable("ps3_tools") {
                        GenericModuleScreen(
                            title = "PS3 ISO TOOLS",
                            sectionTitle = "PS3 ISO Workflow",
                            description = "Make, Extract, Patch, and Split (>4GB FAT32 .66600) PS3 ISO images.",
                            highlights = listOf(
                                "Split PS3 ISO (.iso.66600 / .66601)",
                                "Extract & Patch PARAM.SFO / EBOOT",
                                "Build PS3 ISO from JB Folder"
                            ),
                            usbState = usbState,
                            onBack = { navController.popBackStack() },
                            onEject = { usbDeviceManager.eject() },
                            onScan = { usbDeviceManager.scanForDevices() }
                        )
                    }
                    composable("game_converter") {
                        GenericModuleScreen(
                            title = "GAME CONVERTER",
                            sectionTitle = "Supported Formats",
                            description = "Convert disc images between compressed and raw console formats.",
                            highlights = GameFormat.entries.map { "${it.name} — ${it.label}" },
                            usbState = usbState,
                            onBack = { navController.popBackStack() },
                            onEject = { usbDeviceManager.eject() },
                            onScan = { usbDeviceManager.scanForDevices() }
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        usbDeviceManager.unregister()
    }
}
