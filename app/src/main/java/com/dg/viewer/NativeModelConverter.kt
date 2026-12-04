package com.dg.viewer

/**
 * Optional native Assimp bridge. The native library is loaded only when an
 * Assimp-only format is opened, so a missing ABI cannot prevent app startup.
 */
object NativeModelConverter {
    @JvmStatic
    fun convertToGlb(bytes: ByteArray, extension: String): ByteArray {
        System.loadLibrary("dgassimp")
        return nativeConvertToGlb(bytes, extension)
            ?: throw IllegalArgumentException("Assimp không đọc được file .$extension hoặc không xuất được GLB")
    }

    @JvmStatic
    private external fun nativeConvertToGlb(bytes: ByteArray, extension: String): ByteArray?
}
