package com.dg.viewer

import android.content.Context
import java.io.File

/** STEP/IGES reader backed by the bundled Open CASCADE Android libraries. */
object NativeStepConverter {
    @JvmStatic
    fun convertToGlb(context: Context, bytes: ByteArray, extension: String): ByteArray {
        System.loadLibrary("dgocct")
        val suffix = when (extension.lowercase()) {
            "step", "stp" -> ".step"
            "iges", "igs" -> ".iges"
            else -> throw IllegalArgumentException("Định dạng CAD không được hỗ trợ: .$extension")
        }
        val input = File.createTempFile("dg3d_import_", suffix, context.cacheDir)
        try {
            input.writeBytes(bytes)
            return nativeConvertToGlb(input.absolutePath, extension.lowercase())
                ?: throw IllegalArgumentException("OCCT không đọc được file .$extension hoặc không tạo được hình học 3D")
        } finally {
            input.delete()
        }
    }

    @JvmStatic
    private external fun nativeConvertToGlb(path: String, extension: String): ByteArray?
}
