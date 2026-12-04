package com.dg.viewer

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * Phase 2 offline importers. Both formats are converted to the same indexed triangle
 * representation used by the Phase 1 OBJ/STL adapters.
 */
object AdditionalMeshImporters {
    private data class PlyProperty(
        val name: String,
        val scalarType: String?,
        val countType: String?,
        val itemType: String?
    )
    private data class PlyElement(val name: String, val count: Int, val properties: List<PlyProperty>)

    fun fromPly(bytes: ByteArray): ByteArray {
        val elements = mutableListOf<PlyElement>()
        var format = ""
        var offset = 0
        var currentName: String? = null
        var currentCount = 0
        var currentProperties = mutableListOf<PlyProperty>()

        while (offset < bytes.size) {
            val (line, next) = readLine(bytes, offset)
            offset = next
            val p = line.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (p.isEmpty() || p[0] == "comment" || p[0] == "obj_info" || p[0] == "ply") continue
            when (p[0]) {
                "format" -> format = p.getOrNull(1) ?: ""
                "element" -> {
                    if (currentName != null) elements += PlyElement(currentName, currentCount, currentProperties.toList())
                    currentName = p.getOrNull(1)
                    currentCount = p.getOrNull(2)?.toIntOrNull()
                        ?: throw IllegalArgumentException("Header PLY không hợp lệ")
                    require(currentCount >= 0 && currentCount <= 2_000_000) { "Số phần tử PLY vượt giới hạn" }
                    currentProperties = mutableListOf()
                }
                "property" -> {
                    if (p.getOrNull(1) == "list") {
                        require(p.size >= 5) { "Property list PLY không hợp lệ" }
                        currentProperties += PlyProperty(p[4], null, p[2], p[3])
                    } else {
                        require(p.size >= 3) { "Property PLY không hợp lệ" }
                        currentProperties += PlyProperty(p[2], p[1], null, null)
                    }
                }
                "end_header" -> {
                    if (currentName != null) elements += PlyElement(currentName, currentCount, currentProperties.toList())
                    break
                }
            }
        }
        require(format in setOf("ascii", "binary_little_endian", "binary_big_endian")) {
            "PLY chỉ hỗ trợ ASCII và binary little/big endian"
        }
        require(elements.any { it.name == "vertex" }) { "PLY không có element vertex" }
        val vertices = mutableListOf<FloatArray>()
        val normals = mutableListOf<FloatArray>()
        val faces = mutableListOf<IntArray>()

        if (format == "ascii") {
            val dataLines = String(bytes, offset, bytes.size - offset, Charsets.US_ASCII)
                .lineSequence().iterator()
            for (element in elements) repeat(element.count) {
                require(dataLines.hasNext()) { "Dữ liệu PLY bị thiếu" }
                val tokens = dataLines.next().trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                var cursor = 0
                val values = mutableMapOf<String, Double>()
                var faceIndices: IntArray? = null
                for (prop in element.properties) {
                    if (prop.scalarType != null) {
                        require(cursor < tokens.size) { "Dữ liệu PLY không đầy đủ" }
                        values[prop.name] = tokens[cursor++].toDouble()
                    } else {
                        require(cursor < tokens.size) { "Danh sách PLY không đầy đủ" }
                        val count = tokens[cursor++].toInt()
                        require(count in 0..2_000_000 && cursor + count <= tokens.size) { "Danh sách PLY không hợp lệ" }
                        val list = IntArray(count) { tokens[cursor++].toInt() }
                        if (element.name == "face" && (prop.name == "vertex_indices" || prop.name == "vertex_index")) faceIndices = list
                    }
                }
                collectPlyRecord(element.name, values, faceIndices, vertices, normals, faces)
            }
        } else {
            val order = if (format == "binary_little_endian") ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN
            val buffer = ByteBuffer.wrap(bytes).order(order)
            buffer.position(offset)
            for (element in elements) repeat(element.count) {
                val values = mutableMapOf<String, Double>()
                var faceIndices: IntArray? = null
                for (prop in element.properties) {
                    if (prop.scalarType != null) {
                        values[prop.name] = readScalar(buffer, prop.scalarType)
                    } else {
                        val count = readScalar(buffer, prop.countType!!).toInt()
                        require(count in 0..10_000_000) { "Danh sách PLY vượt giới hạn" }
                        val list = IntArray(count) { readScalar(buffer, prop.itemType!!).toInt() }
                        if (element.name == "face" && (prop.name == "vertex_indices" || prop.name == "vertex_index")) faceIndices = list
                    }
                }
                collectPlyRecord(element.name, values, faceIndices, vertices, normals, faces)
            }
        }
        return MeshToGlb.fromMesh(vertices, faces, normals.takeIf { it.size == vertices.size })
    }

    private fun collectPlyRecord(
        element: String,
        values: Map<String, Double>,
        face: IntArray?,
        vertices: MutableList<FloatArray>,
        normals: MutableList<FloatArray>,
        faces: MutableList<IntArray>
    ) {
        if (element == "vertex") {
            fun value(name: String) = (values[name] ?: throw IllegalArgumentException("PLY thiếu thuộc tính $name")).toFloat()
            vertices += floatArrayOf(value("x"), value("y"), value("z"))
            if (values.containsKey("nx") && values.containsKey("ny") && values.containsKey("nz")) {
                normals += floatArrayOf(value("nx"), value("ny"), value("nz"))
            }
        } else if (element == "face" && face != null) {
            faces += face
        }
    }

    private fun readScalar(buffer: ByteBuffer, type: String): Double = when (type.lowercase()) {
        "char", "int8" -> buffer.get().toDouble()
        "uchar", "uint8" -> (buffer.get().toInt() and 0xff).toDouble()
        "short", "int16" -> buffer.short.toDouble()
        "ushort", "uint16" -> (buffer.short.toInt() and 0xffff).toDouble()
        "int", "int32" -> buffer.int.toDouble()
        "uint", "uint32" -> (buffer.int.toLong() and 0xffffffffL).toDouble()
        "float", "float32" -> buffer.float.toDouble()
        "double", "float64" -> buffer.double
        else -> throw IllegalArgumentException("Kiểu dữ liệu PLY không hỗ trợ: $type")
    }

    private fun readLine(bytes: ByteArray, start: Int): Pair<String, Int> {
        var end = start
        while (end < bytes.size && bytes[end] != 10.toByte()) end++
        val line = String(bytes, start, end - start, Charsets.US_ASCII).trimEnd('\r')
        return line to (if (end < bytes.size) end + 1 else end)
    }

    fun from3mf(bytes: ByteArray): ByteArray {
        val model = ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var found: ByteArray? = null
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name.equals("3D/3dmodel.model", ignoreCase = true)) {
                    found = readEntryLimited(zip, 300 * 1024 * 1024)
                    break
                }
            }
            found
        } ?: throw IllegalArgumentException("3MF không có 3D/3dmodel.model")

        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            setExpandEntityReferences(false)
        }
        val document = factory.newDocumentBuilder().parse(ByteArrayInputStream(model))
        val objects = document.getElementsByTagNameNS("*", "object")
        val vertices = mutableListOf<FloatArray>()
        val faces = mutableListOf<IntArray>()
        for (i in 0 until objects.length) {
            val obj = objects.item(i) as? Element ?: continue
            val mesh = directChildren(obj, "mesh").firstOrNull() ?: continue
            val meshVertices = directChildren(mesh, "vertices").firstOrNull()
            val meshTriangles = directChildren(mesh, "triangles").firstOrNull()
            if (meshVertices == null || meshTriangles == null) continue
            val base = vertices.size
            for (node in directChildren(meshVertices, "vertex")) {
                val v = node as Element
                vertices += floatArrayOf(
                    v.getAttribute("x").toFloat(),
                    v.getAttribute("y").toFloat(),
                    v.getAttribute("z").toFloat()
                )
            }
            for (node in directChildren(meshTriangles, "triangle")) {
                val t = node as Element
                faces += intArrayOf(
                    base + t.getAttribute("v1").toInt(),
                    base + t.getAttribute("v2").toInt(),
                    base + t.getAttribute("v3").toInt()
                )
            }
        }
        return MeshToGlb.fromMesh(vertices, faces)
    }

    private fun readEntryLimited(zip: ZipInputStream, maxBytes: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var total = 0
        while (true) {
            val count = zip.read(chunk)
            if (count < 0) break
            total += count
            require(total <= maxBytes) { "Dữ liệu giải nén 3MF vượt quá 300 MB" }
            output.write(chunk, 0, count)
        }
        return output.toByteArray()
    }

    private fun directChildren(parent: Element, wanted: String): List<Element> {
        val result = mutableListOf<Element>()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            val name = node.localName ?: node.nodeName.substringAfter(':')
            if (name == wanted && node is Element) result += node
        }
        return result
    }
}
