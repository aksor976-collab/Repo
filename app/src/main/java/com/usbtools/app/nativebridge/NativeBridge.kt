package com.usbtools.app.nativebridge

/**
 * JNI bridge to libusbtools_native.so for high-speed block verification,
 * GPT CRC32 calculation, and native formatting/compression hooks.
 */
object NativeBridge {
    var isLoaded: Boolean = false
        private set

    init {
        try {
            System.loadLibrary("usbtools_native")
            isLoaded = true
        } catch (_: UnsatisfiedLinkError) {
            isLoaded = false
        }
    }

    external fun fillTestPattern(buffer: ByteArray, pattern: Byte)
    external fun verifyTestPattern(buffer: ByteArray, expectedPattern: Byte): Int
    external fun computeCrc32(data: ByteArray, offset: Int, length: Int): Int
    external fun getNativeVersion(): String

    fun safeFillPattern(buffer: ByteArray, pattern: Byte) {
        if (isLoaded) fillTestPattern(buffer, pattern)
        else buffer.fill(pattern)
    }

    fun safeVerifyPattern(buffer: ByteArray, pattern: Byte): Int {
        if (isLoaded) return verifyTestPattern(buffer, pattern)
        for (i in buffer.indices) {
            if (buffer[i] != pattern) return i
        }
        return -1
    }
}
