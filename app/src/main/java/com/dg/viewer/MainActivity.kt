package com.dg.viewer

import android.app.Activity
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var fileNameView: TextView
    private lateinit var statusView: TextView
    private lateinit var historyLayout: LinearLayout
    private val history = linkedMapOf<String, Uri>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(16))
            setBackgroundColor(Color.rgb(17, 24, 39))
        }

        val title = TextView(this).apply {
            text = "DG 3D VIEWER"
            textSize = 21f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "Xem mô hình 3D trực tiếp trên Android"
            textSize = 13f
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(4), 0, dp(12))
        }
        root.addView(subtitle)

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(actionButton("MỞ TỆP") { chooseFile() }, LinearLayout.LayoutParams(0, dp(48), 1f))
        actions.addView(actionButton("FIT ALL") {
            statusView.text = "Fit All sẽ điều chỉnh theo vùng nhìn sau khi tích hợp bộ dựng hình 3D."
        }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(8) })
        root.addView(actions)

        fileNameView = TextView(this).apply {
            text = "Chưa mở mô hình"
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(0, dp(12), 0, dp(8))
        }
        root.addView(fileNameView)

        root.addView(ViewerPlaceholder(this), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply { topMargin = dp(4); bottomMargin = dp(12) })

        statusView = TextView(this).apply {
            text = "Sẵn sàng • Chọn tệp 3D để bắt đầu"
            textSize = 12f
            setTextColor(Color.rgb(147, 197, 253))
            setPadding(0, 0, 0, dp(8))
        }
        root.addView(statusView)

        val historyTitle = TextView(this).apply {
            text = "TỆP ĐÃ MỞ GẦN ĐÂY"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(historyTitle)

        historyLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val historyScroll = ScrollView(this).apply {
            isFillViewport = false
            addView(historyLayout)
        }
        root.addView(historyScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(112)
        ))

        setContentView(root)
    }

    private fun actionButton(label: String, action: () -> Unit): Button =
        Button(this).apply { text = label; setOnClickListener { action() } }

    private fun chooseFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_OPEN)
    }

    @Deprecated("Handled for compatibility with ACTION_OPEN_DOCUMENT")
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

    private fun handleIncomingIntent(incoming: Intent?) {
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
        val name = queryDisplayName(uri) ?: uri.lastPathSegment ?: "model"
        history.remove(name)
        history[name] = uri
        while (history.size > 10) history.remove(history.keys.first())
        fileNameView.text = name
        statusView.text = "Đã nhận tệp • Đang chờ bộ đọc định dạng tương ứng"
        renderHistory()
        // Keep the source as a Content URI. Do not assume the provider exposes a filesystem path.
        getSharedPreferences("recent_files", MODE_PRIVATE).edit()
            .putString("last_name", name).putString("last_uri", uri.toString()).apply()
    }

    private fun queryDisplayName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun renderHistory() {
        historyLayout.removeAllViews()
        history.entries.toList().asReversed().forEach { (name, uri) ->
            val item = TextView(this).apply {
                text = "•  $name"
                textSize = 13f
                setTextColor(Color.WHITE)
                setPadding(0, dp(5), 0, dp(5))
                setOnClickListener { openUri(uri) }
            }
            historyLayout.addView(item)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object { private const val REQUEST_OPEN = 4102 }
}

private class ViewerPlaceholder(context: android.content.Context) : View(context) {
    private val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(55, 65, 81); strokeWidth = 1f
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(209, 213, 219); textSize = 15f; textAlign = Paint.Align.CENTER
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(10, 15, 25))
        val cx = width / 2f
        val cy = height / 2f
        for (i in -8..8) {
            val offset = i * 28f
            canvas.drawLine(cx + offset, cy - 130f, cx + offset, cy + 130f, grid)
            canvas.drawLine(cx - 190f, cy + offset, cx + 190f, cy + offset, grid)
        }
        val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 3f }
        axis.color = Color.rgb(248, 90, 90); canvas.drawLine(cx, cy, cx + 76f, cy, axis)
        axis.color = Color.rgb(74, 222, 128); canvas.drawLine(cx, cy, cx, cy - 76f, axis)
        axis.color = Color.rgb(96, 165, 250); canvas.drawLine(cx, cy, cx - 52f, cy + 52f, axis)
        canvas.drawText("3D VIEWPORT", cx, cy + 175f, label)
        label.textSize = 11f
        canvas.drawText("Bộ dựng hình sẽ được tích hợp theo từng engine", cx, cy + 198f, label)
    }
}
