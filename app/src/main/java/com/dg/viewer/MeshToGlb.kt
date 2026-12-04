package com.dg.viewer

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt
import org.json.JSONArray
import org.json.JSONObject

/**
 * Offline OBJ / STL adapters. Triangle geometry is packed into a minimal glTF 2.0 binary (GLB)
 * so the same Filament renderer can display all Phase 1 mesh formats.
 */
object MeshToGlb {
    internal data class Triangle(
        val a: FloatArray, val b: FloatArray, val c: FloatArray,
        val na: FloatArray?, val nb: FloatArray?, val nc: FloatArray?
    )


    /** Convert indexed mesh data to GLB. Faces with more than three vertices are fan-triangulated. */
    fun fromMesh(
        vertices: List<FloatArray>,
        faces: List<IntArray>,
        vertexNormals: List<FloatArray>? = null
    ): ByteArray {
        require(vertices.isNotEmpty()) { "Không có đỉnh trong mô hình" }
        val triangles = mutableListOf<Triangle>()
        for (face in faces) {
            require(face.size >= 3) { "Mặt lưới phải có ít nhất 3 đỉnh" }
            for (i in 1 until face.size - 1) {
                val ids = intArrayOf(face[0], face[i], face[i + 1])
                require(ids.all { it in vertices.indices }) { "Chỉ số đỉnh nằm ngoài phạm vi" }
                triangles += Triangle(
                    vertices[ids[0]], vertices[ids[1]], vertices[ids[2]],
                    vertexNormals?.getOrNull(ids[0]), vertexNormals?.getOrNull(ids[1]),
                    vertexNormals?.getOrNull(ids[2])
                )
            }
        }
        return trianglesToGlb(triangles)
    }

    fun fromObj(bytes: ByteArray): ByteArray {
        val vertices = mutableListOf<FloatArray>()
        val normals = mutableListOf<FloatArray>()
        val triangles = mutableListOf<Triangle>()
        val text = String(bytes, Charsets.UTF_8)
        for (raw in text.lineSequence()) {
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty()) continue
            val parts = line.split(Regex("\\s+"))
            when (parts[0]) {
                "v" -> if (parts.size >= 4) {
                    vertices += floatArrayOf(parts[1].toFloat(), parts[2].toFloat(), parts[3].toFloat())
                }
                "vn" -> if (parts.size >= 4) {
                    normals += normalize(floatArrayOf(parts[1].toFloat(), parts[2].toFloat(), parts[3].toFloat()))
                }
                "f" -> if (parts.size >= 4) {
                    val refs = parts.drop(1).map { token ->
                        val p = token.split("/")
                        val vi = resolveIndex(p[0].toInt(), vertices.size)
                        val ni = if (p.size >= 3 && p[2].isNotEmpty()) resolveIndex(p[2].toInt(), normals.size) else null
                        Pair(vertices[vi], ni?.let { normals[it] })
                    }
                    for (i in 1 until refs.size - 1) {
                        val tri = listOf(refs[0], refs[i], refs[i + 1])
                        triangles += Triangle(
                            tri[0].first, tri[1].first, tri[2].first,
                            tri[0].second, tri[1].second, tri[2].second
                        )
                    }
                }
            }
        }
        return trianglesToGlb(triangles)
    }

    fun fromStl(bytes: ByteArray): ByteArray {
        val triangles = mutableListOf<Triangle>()
        val binaryCount = if (bytes.size >= 84) {
            ByteBuffer.wrap(bytes, 80, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xffffffffL
        } else -1L
        val isBinary = binaryCount >= 0 && 84L + binaryCount * 50L == bytes.size.toLong()
        if (isBinary) {
            require(binaryCount <= 2_000_000L) { "STL có quá nhiều mặt" }
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            buffer.position(84)
            repeat(binaryCount.toInt()) {
                val n = normalize(floatArrayOf(buffer.float, buffer.float, buffer.float))
                val a = floatArrayOf(buffer.float, buffer.float, buffer.float)
                val b = floatArrayOf(buffer.float, buffer.float, buffer.float)
                val c = floatArrayOf(buffer.float, buffer.float, buffer.float)
                buffer.short
                triangles += Triangle(a, b, c, n, n, n)
            }
        } else {
            val points = mutableListOf<FloatArray>()
            var currentNormal: FloatArray? = null
            String(bytes, Charsets.US_ASCII).lineSequence().forEach { raw ->
                val p = raw.trim().split(Regex("\\s+"))
                when {
                    p.size >= 5 && p[0].equals("facet", true) && p[1].equals("normal", true) ->
                        currentNormal = normalize(floatArrayOf(p[2].toFloat(), p[3].toFloat(), p[4].toFloat()))
                    p.size >= 4 && p[0].equals("vertex", true) -> {
                        points += floatArrayOf(p[1].toFloat(), p[2].toFloat(), p[3].toFloat())
                        if (points.size == 3) {
                            triangles += Triangle(points[0], points[1], points[2], currentNormal, currentNormal, currentNormal)
                            points.clear()
                        }
                    }
                }
            }
        }
        return trianglesToGlb(triangles)
    }

    private fun resolveIndex(index: Int, size: Int): Int {
        val resolved = if (index > 0) index - 1 else size + index
        require(resolved in 0 until size) { "Chỉ số OBJ nằm ngoài phạm vi" }
        return resolved
    }

    private fun trianglesToGlb(triangles: List<Triangle>): ByteArray {
        require(triangles.isNotEmpty()) { "Không tìm thấy tam giác trong mô hình" }
        require(triangles.size <= 2_000_000) { "Mô hình có quá nhiều mặt" }
        val positions = ArrayList<Float>(triangles.size * 9)
        val normals = ArrayList<Float>(triangles.size * 9)
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        triangles.forEach { t ->
            val faceNormal = faceNormal(t.a, t.b, t.c)
            val verts = arrayOf(t.a, t.b, t.c)
            val ns = arrayOf(t.na ?: faceNormal, t.nb ?: faceNormal, t.nc ?: faceNormal)
            for (i in 0..2) {
                val p = verts[i]
                val n = ns[i]
                positions.add(p[0]); positions.add(p[1]); positions.add(p[2])
                normals.add(n[0]); normals.add(n[1]); normals.add(n[2])
                minX = minOf(minX, p[0]); minY = minOf(minY, p[1]); minZ = minOf(minZ, p[2])
                maxX = maxOf(maxX, p[0]); maxY = maxOf(maxY, p[1]); maxZ = maxOf(maxZ, p[2])
            }
        }

        val vertexCount = positions.size / 3
        val positionBytes = positions.size * 4
        val normalBytes = normals.size * 4
        val binary = ByteBuffer.allocate(positionBytes + normalBytes).order(ByteOrder.LITTLE_ENDIAN)
        positions.forEach { binary.putFloat(it) }
        normals.forEach { binary.putFloat(it) }
        val binBytes = binary.array()

        val primitive = JSONObject()
            .put("attributes", JSONObject().put("POSITION", 0).put("NORMAL", 1))
            .put("material", 0)
            .put("mode", 4)
        val gltf = JSONObject()
            .put("asset", JSONObject().put("version", "2.0").put("generator", "DG 3D Viewer mesh adapter"))
            .put("scene", 0)
            .put("scenes", JSONArray().put(JSONObject().put("nodes", JSONArray().put(0))))
            .put("nodes", JSONArray().put(JSONObject().put("mesh", 0)))
            .put("meshes", JSONArray().put(JSONObject().put("primitives", JSONArray().put(primitive))))
            .put("materials", JSONArray().put(JSONObject().put("pbrMetallicRoughness",
                JSONObject().put("baseColorFactor", JSONArray().put(0.72).put(0.76).put(0.82).put(1.0))
                    .put("metallicFactor", 0.05).put("roughnessFactor", 0.62))))
            .put("buffers", JSONArray().put(JSONObject().put("byteLength", binBytes.size)))
            .put("bufferViews", JSONArray()
                .put(JSONObject().put("buffer", 0).put("byteOffset", 0).put("byteLength", positionBytes).put("target", 34962))
                .put(JSONObject().put("buffer", 0).put("byteOffset", positionBytes).put("byteLength", normalBytes).put("target", 34962)))
            .put("accessors", JSONArray()
                .put(JSONObject().put("bufferView", 0).put("componentType", 5126).put("count", vertexCount)
                    .put("type", "VEC3").put("min", JSONArray().put(minX).put(minY).put(minZ))
                    .put("max", JSONArray().put(maxX).put(maxY).put(maxZ)))
                .put(JSONObject().put("bufferView", 1).put("componentType", 5126).put("count", vertexCount).put("type", "VEC3")))

        val jsonBytes = gltf.toString().toByteArray(Charsets.UTF_8)
        val jsonPadded = pad(jsonBytes, 0x20)
        val binPadded = pad(binBytes, 0)
        val totalLength = 12 + 8 + jsonPadded.size + 8 + binPadded.size
        val out = ByteBuffer.allocate(totalLength).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(0x46546C67)
        out.putInt(2)
        out.putInt(totalLength)
        out.putInt(jsonPadded.size)
        out.putInt(0x4E4F534A)
        out.put(jsonPadded)
        out.putInt(binPadded.size)
        out.putInt(0x004E4942)
        out.put(binPadded)
        return out.array()
    }

    private fun pad(data: ByteArray, value: Int): ByteArray {
        val size = (data.size + 3) and -4
        return ByteArray(size) { i -> if (i < data.size) data[i] else value.toByte() }.also {
            System.arraycopy(data, 0, it, 0, data.size)
        }
    }

    private fun faceNormal(a: FloatArray, b: FloatArray, c: FloatArray): FloatArray {
        val u = floatArrayOf(b[0] - a[0], b[1] - a[1], b[2] - a[2])
        val v = floatArrayOf(c[0] - a[0], c[1] - a[1], c[2] - a[2])
        return normalize(floatArrayOf(
            u[1] * v[2] - u[2] * v[1],
            u[2] * v[0] - u[0] * v[2],
            u[0] * v[1] - u[1] * v[0]
        ))
    }

    private fun normalize(v: FloatArray): FloatArray {
        val length = sqrt(v.sumOf { it.toDouble() * it.toDouble() }).toFloat()
        if (length < 1e-12f) return floatArrayOf(0f, 1f, 0f)
        return floatArrayOf(v[0] / length, v[1] / length, v[2] / length)
    }
}
