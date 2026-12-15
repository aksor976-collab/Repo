package com.usbtools.app.gaming

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

enum class GameFormat(val extension: String, val label: String) {
    ISO("iso", "ISO (Raw Disc Image)"),
    ZSO("zso", "ZSO (LZ4 Compressed PS2)"),
    CSO("cso", "CSO (Deflate Compressed PSP/PS2)"),
    CHD("chd", "CHD (MAME Compressed Hunk)"),
    BIN_CUE("bin", "BIN/CUE (CD Image)"),
    VCD("vcd", "VCD (POPStarter PS1)")
}

data class Ps2GameEntry(
    val gameId: String,
    val title: String,
    val sizeBytes: Long,
    val isSplitUl: Boolean
)

/**
 * Gaming Tools engine covering PS2 USB Utils (OPL 1GB ul.cfg splitting),
 * PS3 ISO Tools (4GB FAT32 .66600 splitting), and Game Converter pipelines.
 */
object GamingToolsEngine {

    /**
     * Splits a >4GB PS3 ISO into FAT32-compatible .iso.66600, .iso.66601, ... parts (4GB - 64KB each).
     */
    suspend fun splitPs3IsoForFat32(
        sourceIso: File,
        outputDir: File,
        onProgress: (Float) -> Unit
    ): List<File> = withContext(Dispatchers.IO) {
        val partSize = (4L * 1024L * 1024L * 1024L) - 65536L // 4GB - 64KB
        val totalBytes = sourceIso.length().coerceAtLeast(1L)
        val createdFiles = mutableListOf<File>()
        val buffer = ByteArray(256 * 1024)

        FileInputStream(sourceIso).use { input ->
            var partIndex = 0
            var totalRead = 0L
            while (totalRead < totalBytes) {
                val outFile = File(outputDir, "${sourceIso.name}.666%02d".format(partIndex))
                FileOutputStream(outFile).use { out ->
                    var partWritten = 0L
                    while (partWritten < partSize) {
                        val toRead = minOf(buffer.size.toLong(), partSize - partWritten).toInt()
                        val read = input.read(buffer, 0, toRead)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        partWritten += read
                        totalRead += read
                        onProgress(totalRead.toFloat() / totalBytes.toFloat())
                    }
                }
                createdFiles.add(outFile)
                partIndex++
            }
        }
        onProgress(1f)
        createdFiles
    }

    /**
     * Formats a standard OPL (Open PS2 Loader) filename: GAME_ID.Title.iso
     */
    fun formatOplFileName(gameId: String, title: String): String {
        val sanitizedTitle = title.replace(Regex("[^a-zA-Z0-9 _-]"), "").trim().take(32)
        return "${gameId.uppercase()}.$sanitizedTitle.iso"
    }
}
