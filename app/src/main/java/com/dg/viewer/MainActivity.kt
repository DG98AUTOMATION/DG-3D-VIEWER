package com.dg.viewer

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.provider.OpenableColumns
import android.view.Choreographer
import android.view.Gravity
import android.view.SurfaceView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.documentfile.provider.DocumentFile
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
        buildUi()
        status("Đang khởi tạo bộ dựng hình 3D...")
        try {
            // Native initialization can throw LinkageError on devices with a missing
            // or incompatible Filament ABI. Keep the activity visible so the cause
            // can be read instead of silently closing the app.
            Filament.init()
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
                } catch (t: Throwable) {
                    Log.e("DG3DViewer", "Filament viewer initialization failed", t)
                    status("Lỗi khởi tạo 3D: ${t.javaClass.simpleName}: ${t.message ?: "không rõ nguyên nhân"}")
                }
            }
        } catch (t: Throwable) {
            Log.e("DG3DViewer", "Filament native initialization failed", t)
            status("Lỗi thư viện 3D: ${t.javaClass.simpleName}: ${t.message ?: "không rõ nguyên nhân"}")
            Toast.makeText(this, "DG 3D Viewer không khởi tạo được bộ dựng hình. Xem dòng trạng thái.", Toast.LENGTH_LONG).show()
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
        root.addView(button("MỞ THƯ MỤC GLTF (BIN / TEXTURE)") { chooseGltfFolder() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40)).apply {
                topMargin = dp(5)
            })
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
                "model/stl", "model/ply", "model/3mf", "application/vnd.ms-3mfdocument", "model/vnd.collada+xml", "application/step", "model/step", "application/x-step", "application/iges", "model/iges", "application/x-iges", "application/xml", "application/octet-stream", "text/plain", "application/vnd.autodesk.fbx"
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
        } else if (requestCode == REQUEST_Gltf_FOLDER && resultCode == RESULT_OK) {
            data?.data?.let { treeUri ->
                try {
                    contentResolver.takePersistableUriPermission(
                        treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: SecurityException) { }
                showGltfFiles(treeUri)
            }
        }
    }

    private fun chooseGltfFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_Gltf_FOLDER)
    }

    private fun showGltfFiles(treeUri: Uri) {
        status("Đang quét thư mục tìm file glTF...")
        Thread {
            try {
                val root = DocumentFile.fromTreeUri(this, treeUri)
                    ?: throw IllegalArgumentException("Không truy cập được thư mục")
                val found = mutableListOf<Pair<String, Uri>>()
                fun scan(folder: DocumentFile, prefix: String, depth: Int) {
                    require(depth <= 20) { "Thư mục lồng quá sâu" }
                    for (child in folder.listFiles()) {
                        val name = child.name ?: continue
                        val path = if (prefix.isEmpty()) name else "$prefix/$name"
                        if (child.isDirectory) scan(child, path, depth + 1)
                        else if (name.substringAfterLast('.', "").equals("gltf", true)) found += path to child.uri
                        require(found.size <= 500) { "Có quá nhiều file glTF trong thư mục" }
                    }
                }
                scan(root, "", 0)
                runOnUiThread {
                    if (found.isEmpty()) {
                        status("Không tìm thấy file .gltf trong thư mục đã chọn")
                        return@runOnUiThread
                    }
                    val labels = found.map { it.first }.toTypedArray()
                    AlertDialog.Builder(this)
                        .setTitle("Chọn mô hình glTF")
                        .setItems(labels) { _, which -> openGltfFromFolder(treeUri, found[which].first) }
                        .setNegativeButton("Hủy", null)
                        .show()
                    status("Tìm thấy ${found.size} file glTF")
                }
            } catch (e: Exception) {
                runOnUiThread { status("Không quét được thư mục: ${e.message}") }
            }
        }.start()
    }

    private fun openGltfFromFolder(treeUri: Uri, relativeGltfPath: String) {
        status("Đang đọc glTF và tài nguyên phụ...")
        Thread {
            try {
                val root = DocumentFile.fromTreeUri(this, treeUri)
                    ?: throw IllegalArgumentException("Không truy cập được thư mục")
                val gltfDocument = findDocument(root, relativeGltfPath)
                val gltfBytes = readDocument(gltfDocument)
                val json = JSONObject(String(gltfBytes, Charsets.UTF_8))
                val resources = mutableMapOf<String, ByteArray>()
                var totalResourceBytes = gltfBytes.size
                val parentPath = relativeGltfPath.substringBeforeLast('/', "")
                fun loadUris(arrayName: String) {
                    val array = json.optJSONArray(arrayName) ?: return
                    for (i in 0 until array.length()) {
                        val resourceUri = array.optJSONObject(i)?.optString("uri") ?: continue
                        if (resourceUri.isBlank() || resourceUri.startsWith("data:")) continue
                        val key = resolveResourcePath(parentPath, resourceUri)
                        if (!resources.containsKey(key)) {
                            val document = findDocument(root, key)
                            val resourceBytes = readDocument(document)
                            totalResourceBytes += resourceBytes.size
                            require(totalResourceBytes <= MAX_FILE_BYTES) { "Tổng dung lượng glTF và tài nguyên vượt quá 300 MB" }
                            resources[key] = resourceBytes
                        }
                    }
                }
                loadUris("buffers")
                loadUris("images")
                runOnUiThread {
                    try {
                        val modelViewer = viewer ?: throw IllegalStateException("Bộ dựng hình chưa sẵn sàng")
                        modelViewer.loadModelGltf(ByteBuffer.wrap(gltfBytes)) { resourceUri ->
                            if (resourceUri.startsWith("data:")) decodeDataUri(resourceUri)
                            else {
                                val key = resolveResourcePath(parentPath, resourceUri)
                                resources[key]?.let { ByteBuffer.wrap(it) }
                                    ?: throw IllegalArgumentException("Không tìm thấy tài nguyên glTF: $resourceUri")
                            }
                        }
                        modelViewer.transformToUnitCube()
                        fileLabel.text = relativeGltfPath
                        status("Đã tải glTF cùng ${resources.size} tài nguyên ngoài")
                    } catch (e: Exception) {
                        status("Lỗi hiển thị glTF: ${e.message}")
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { status("Không mở được glTF: ${e.message}") }
            }
        }.start()
    }

    private fun findDocument(root: DocumentFile, relativePath: String): DocumentFile {
        var current = root
        val parts = relativePath.split('/').filter { it.isNotEmpty() }
        require(parts.isNotEmpty() && parts.none { it == "." || it == ".." }) { "Đường dẫn tài nguyên không hợp lệ" }
        for (part in parts) {
            current = current.findFile(part) ?: throw IllegalArgumentException("Không tìm thấy file: $relativePath")
        }
        require(current.isFile) { "Tài nguyên không phải file: $relativePath" }
        return current
    }

    private fun resolveResourcePath(parentPath: String, resourceUri: String): String {
        val decoded = Uri.decode(resourceUri.substringBefore('?').substringBefore('#'))
        require(decoded.isNotBlank() && !decoded.startsWith("/") && !decoded.contains(":")) {
            "glTF chỉ hỗ trợ tài nguyên tương đối trong thư mục đã chọn"
        }
        val parts = mutableListOf<String>()
        if (parentPath.isNotEmpty()) parts.addAll(parentPath.split('/'))
        for (part in decoded.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> {
                    require(parts.isNotEmpty()) { "Tài nguyên glTF vượt ra ngoài thư mục đã chọn" }
                    parts.removeAt(parts.lastIndex)
                }
                else -> parts += part
            }
        }
        require(parts.isNotEmpty()) { "Đường dẫn tài nguyên glTF rỗng" }
        return parts.joinToString("/")
    }

    private fun readDocument(document: DocumentFile): ByteArray {
        val stream = contentResolver.openInputStream(document.uri)
            ?: throw IllegalArgumentException("Không đọc được ${document.name}")
        val output = java.io.ByteArrayOutputStream()
        stream.use { input ->
            val chunk = ByteArray(8192)
            var total = 0
            while (true) {
                val count = input.read(chunk)
                if (count < 0) break
                total += count
                require(total <= MAX_FILE_BYTES) { "File phụ vượt quá 300 MB" }
                output.write(chunk, 0, count)
            }
        }
        val bytes = output.toByteArray()
        require(bytes.isNotEmpty()) { "File phụ rỗng" }
        return bytes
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
                    "fbx", "ifc", "3ds", "blend", "x" -> NativeModelConverter.convertToGlb(bytes, ext)
                    "step", "stp", "iges", "igs" -> NativeStepConverter.convertToGlb(this, bytes, ext)
                    else -> throw IllegalArgumentException("Hỗ trợ GLB, glTF, OBJ, STL, PLY, 3MF, DAE, STEP, STP, IGES, IGS, FBX, IFC, 3DS, BLEND và X")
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
                        if (modelViewer.asset == null) {
                            throw IllegalStateException("Bộ dựng hình không tạo được asset 3D từ dữ liệu đã chuyển đổi")
                        }
                        modelViewer.transformToUnitCube()
                        status("Đã tải mô hình • Chạm và kéo để xoay")
                    } catch (t: Throwable) {
                        Log.e("DG3DViewer", "Model rendering failed for $name", t)
                        status("Lỗi hiển thị: ${t.message ?: t.javaClass.simpleName}")
                        Toast.makeText(this, "Không thể hiển thị mô hình: ${t.javaClass.simpleName}", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (t: Throwable) {
                Log.e("DG3DViewer", "Model import failed for $name", t)
                runOnUiThread {
                    status("Không mở được file: ${t.message ?: t.javaClass.simpleName}")
                    Toast.makeText(this, "Không mở được file: ${t.javaClass.simpleName}", Toast.LENGTH_LONG).show()
                }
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
        if (!rendering) return
        try {
            viewer?.render(frameTimeNanos)
            if (rendering) Choreographer.getInstance().postFrameCallback(this)
        } catch (t: Throwable) {
            rendering = false
            Log.e("DG3DViewer", "Filament render loop failed", t)
            status("Lỗi dựng hình: ${t.javaClass.simpleName}: ${t.message ?: "không rõ nguyên nhân"}")
        }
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
        try {
            viewer?.destroy()
        } catch (t: Throwable) {
            Log.w("DG3DViewer", "Error while destroying Filament viewer", t)
        }
        viewer = null
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_OPEN = 4102
        private const val REQUEST_Gltf_FOLDER = 4103
        private const val MAX_FILE_BYTES = 300 * 1024 * 1024
    }
}
