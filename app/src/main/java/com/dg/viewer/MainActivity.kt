package com.dg.viewer

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Choreographer
import android.view.Gravity
import android.view.SurfaceView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.android.filament.Filament
import com.google.android.filament.utils.ModelViewer
import org.json.JSONObject
import java.nio.ByteBuffer
import java.util.Base64

class MainActivity : Activity(), Choreographer.FrameCallback {
    private lateinit var surface: SurfaceView
    private lateinit var fileLabel: TextView
    private lateinit var statusLabel: TextView
    private var viewer: ModelViewer? = null
    private var rendering = false
    private val recent = linkedMapOf<String, Uri>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Filament.init()
        buildUi()
        surface.post {
            try {
                viewer = ModelViewer(surface)
                surface.setOnTouchListener { _, event ->
                    viewer?.onTouchEvent(event)
                    true
                }
                startRendering()
                status("Bộ dựng hình 3D đã sẵn sàng • Offline")
                handleIncoming(intent)
            } catch (e: Exception) {
                status("Không khởi tạo được bộ dựng hình: ${e.message}")
            }
        }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(Color.rgb(17, 24, 39))
        }
        root.addView(TextView(this).apply {
            text = "DG 3D VIEWER"
            textSize = 20f
            setTextColor(Color.WHITE)
            setPadding(dp(2), dp(4), 0, dp(8))
        })
        val toolbar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        toolbar.addView(button("MỞ FILE") { chooseFile() }, LinearLayout.LayoutParams(0, dp(46), 1f))
        toolbar.addView(button("FIT ALL") { fitAll() }, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
            marginStart = dp(6)
        })
        toolbar.addView(button("ĐẶT LẠI") { fitAll() }, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
            marginStart = dp(6)
        })
        root.addView(toolbar)
        fileLabel = TextView(this).apply {
            text = "Chưa mở mô hình"
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(dp(2), dp(8), 0, dp(6))
            maxLines = 1
        }
        root.addView(fileLabel)
        surface = SurfaceView(this).apply { setBackgroundColor(Color.rgb(12, 18, 29)) }
        root.addView(surface, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply { topMargin = dp(4); bottomMargin = dp(8) })
        statusLabel = TextView(this).apply {
            text = "Đang khởi tạo..."
            textSize = 12f
            setTextColor(Color.rgb(147, 197, 253))
            setPadding(dp(2), dp(2), 0, dp(5))
        }
        root.addView(statusLabel)
        root.addView(TextView(this).apply {
            text = "Xoay: 1 ngón  •  Kéo: 2 ngón  •  Zoom: chụm/xòe"
            textSize = 11f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, dp(4))
        })
        setContentView(root)
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 11f
        setOnClickListener { action() }
    }

    private fun chooseFile() {
        val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                "model/gltf-binary", "model/gltf+json", "model/obj",
                "model/stl", "model/ply", "model/3mf", "application/vnd.ms-3mfdocument", "model/vnd.collada+xml", "application/xml", "application/octet-stream", "text/plain"
            ))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(pick, REQUEST_OPEN)
    }

    @Deprecated("Compatibility with ACTION_OPEN_DOCUMENT")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_OPEN && resultCode == RESULT_OK) {
            data?.data?.let { uri ->
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: SecurityException) { }
                openUri(uri)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncoming(intent)
    }

    private fun handleIncoming(incoming: Intent?) {
        if (incoming == null) return
        val uri = when (incoming.action) {
            Intent.ACTION_VIEW -> incoming.data
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                incoming.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
            }
            else -> null
        }
        if (uri != null) openUri(uri)
    }

    private fun openUri(uri: Uri) {
        val name = displayName(uri) ?: uri.lastPathSegment ?: "model"
        fileLabel.text = name
        recent.remove(name)
        recent[name] = uri
        while (recent.size > 10) recent.remove(recent.keys.first())
        status("Đang đọc $name ...")
        Thread {
            try {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalArgumentException("Không đọc được file")
                if (bytes.isEmpty()) throw IllegalArgumentException("File rỗng")
                if (bytes.size > MAX_FILE_BYTES) throw IllegalArgumentException("File vượt quá giới hạn 300 MB")
                val ext = name.substringAfterLast('.', "").lowercase()
                val data = when (ext) {
                    "glb" -> bytes
                    "gltf" -> validateEmbeddedGltf(bytes)
                    "obj" -> MeshToGlb.fromObj(bytes)
                    "stl" -> MeshToGlb.fromStl(bytes)
                    "ply" -> AdditionalMeshImporters.fromPly(bytes)
                    "3mf" -> AdditionalMeshImporters.from3mf(bytes)
                    "dae" -> ColladaImporter.fromDae(bytes)
                    else -> throw IllegalArgumentException("Hỗ trợ GLB, glTF nhúng dữ liệu, OBJ, STL, PLY, 3MF và DAE")
                }
                runOnUiThread {
                    try {
                        val modelViewer = viewer ?: throw IllegalStateException("Bộ dựng hình chưa sẵn sàng")
                        if (ext == "gltf") {
                            modelViewer.loadModelGltf(ByteBuffer.wrap(data)) { resourceUri ->
                                decodeDataUri(resourceUri)
                                    ?: throw IllegalArgumentException("glTF đang tham chiếu file ngoài: $resourceUri. Hãy dùng GLB hoặc glTF nhúng tài nguyên.")
                            }
                        } else {
                            modelViewer.loadModelGlb(ByteBuffer.wrap(data))
                        }
                        modelViewer.transformToUnitCube()
                        status("Đã tải mô hình • Chạm và kéo để xoay")
                    } catch (e: Exception) {
                        status("Lỗi hiển thị: ${e.message}")
                        Toast.makeText(this, "Không thể hiển thị mô hình", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { status("Không mở được file: ${e.message}") }
            }
        }.start()
    }

    private fun validateEmbeddedGltf(bytes: ByteArray): ByteArray {
        val json = JSONObject(String(bytes, Charsets.UTF_8))
        val buffers = json.optJSONArray("buffers")
        if (buffers != null) for (i in 0 until buffers.length()) {
            val uri = buffers.optJSONObject(i)?.optString("uri") ?: continue
            if (!uri.startsWith("data:")) throw IllegalArgumentException("glTF có file phụ '$uri'. Hãy dùng GLB hoặc glTF nhúng dữ liệu.")
        }
        val images = json.optJSONArray("images")
        if (images != null) for (i in 0 until images.length()) {
            val uri = images.optJSONObject(i)?.optString("uri") ?: continue
            if (!uri.startsWith("data:")) throw IllegalArgumentException("glTF có texture ngoài '$uri'. Hãy dùng GLB hoặc glTF nhúng texture.")
        }
        return bytes
    }

    private fun decodeDataUri(uri: String): ByteBuffer? {
        if (!uri.startsWith("data:")) return null
        val comma = uri.indexOf(',')
        if (comma < 0) return null
        val meta = uri.substring(0, comma)
        val payload = uri.substring(comma + 1)
        val data = if (meta.endsWith(";base64")) {
            Base64.getDecoder().decode(payload)
        } else {
            java.net.URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
        }
        return ByteBuffer.wrap(data)
    }

    private fun fitAll() {
        val v = viewer ?: return
        if (v.asset == null) {
            status("Chưa có mô hình để căn khung")
            return
        }
        v.resetToDefaultState()
        v.transformToUnitCube()
        status("Đã căn giữa và vừa toàn bộ mô hình")
    }

    private fun displayName(uri: Uri): String? =
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    private fun status(message: String) {
        if (::statusLabel.isInitialized) statusLabel.text = message
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun startRendering() {
        if (!rendering) {
            rendering = true
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        viewer?.render(frameTimeNanos)
        if (rendering) Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onResume() {
        super.onResume()
        if (viewer != null) startRendering()
    }

    override fun onPause() {
        rendering = false
        Choreographer.getInstance().removeFrameCallback(this)
        super.onPause()
    }

    override fun onDestroy() {
        rendering = false
        Choreographer.getInstance().removeFrameCallback(this)
        viewer?.destroy()
        viewer = null
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_OPEN = 4102
        private const val MAX_FILE_BYTES = 300 * 1024 * 1024
    }
}
