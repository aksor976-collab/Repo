#include <jni.h>
#include <cstdint>
#include <cstring>
#include <vector>
#include <android/log.h>

#define LOG_TAG "UsbToolsNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

extern "C" {

/**
 * Fills a byte buffer with a deterministic test pattern for Bad Blocks scanning.
 */
JNIEXPORT void JNICALL
Java_com_usbtools_app_nativebridge_NativeBridge_fillTestPattern(
        JNIEnv *env,
        jobject /* this */,
        jbyteArray buffer,
        jbyte pattern) {
    jsize len = env->GetArrayLength(buffer);
    jbyte *data = env->GetByteArrayElements(buffer, nullptr);
    if (data != nullptr) {
        std::memset(data, static_cast<unsigned char>(pattern), static_cast<size_t>(len));
        env->ReleaseByteArrayElements(buffer, data, 0);
    }
}

/**
 * Verifies a read-back buffer against an expected byte pattern.
 * Returns the index of the first mismatched byte, or -1 if all bytes match.
 */
JNIEXPORT jint JNICALL
Java_com_usbtools_app_nativebridge_NativeBridge_verifyTestPattern(
        JNIEnv *env,
        jobject /* this */,
        jbyteArray buffer,
        jbyte expectedPattern) {
    jsize len = env->GetArrayLength(buffer);
    jbyte *data = env->GetByteArrayElements(buffer, nullptr);
    if (data == nullptr) return -2;

    jint mismatchIndex = -1;
    const unsigned char expected = static_cast<unsigned char>(expectedPattern);
    for (jsize i = 0; i < len; ++i) {
        if (static_cast<unsigned char>(data[i]) != expected) {
            mismatchIndex = i;
            break;
        }
    }
    env->ReleaseByteArrayElements(buffer, data, JNI_ABORT);
    return mismatchIndex;
}

/**
 * Computes standard IEEE 802.3 CRC32 (used for GPT headers & partition arrays).
 */
JNIEXPORT jint JNICALL
Java_com_usbtools_app_nativebridge_NativeBridge_computeCrc32(
        JNIEnv *env,
        jobject /* this */,
        jbyteArray dataArray,
        jint offset,
        jint length) {
    jbyte *bytes = env->GetByteArrayElements(dataArray, nullptr);
    if (bytes == nullptr) return 0;

    uint32_t crc = 0xFFFFFFFFu;
    for (jint i = offset; i < offset + length; ++i) {
        crc ^= static_cast<uint8_t>(bytes[i]);
        for (int b = 0; b < 8; ++b) {
            crc = (crc >> 1) ^ (0xEDB88320u & (-(crc & 1u)));
        }
    }
    env->ReleaseByteArrayElements(dataArray, bytes, JNI_ABORT);
    return static_cast<jint>(~crc);
}

/**
 * Returns native engine build/version info.
 */
JNIEXPORT jstring JNICALL
Java_com_usbtools_app_nativebridge_NativeBridge_getNativeVersion(
        JNIEnv *env,
        jobject /* this */) {
    return env->NewStringUTF("USBTools Native Core 1.0 (ARM64/NDK C++17)");
}

} // extern "C"
