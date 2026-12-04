package com.dg.viewer

import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * Basic offline COLLADA geometry importer.
 *
 * Imports POSITION sources referenced by triangles/polylist primitives. Scene-node transforms,
 * skins, animations, materials and texture bindings are intentionally not applied yet.
 */
object ColladaImporter {
    private data class Source(val values: FloatArray, val stride: Int, val offset: Int)

    fun fromDae(bytes: ByteArray): ByteArray {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            setExpandEntityReferences(false)
        }
        val document = factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        val geometries = document.getElementsByTagNameNS("*", "geometry")
        val vertices = mutableListOf<FloatArray>()
        val faces = mutableListOf<IntArray>()

        for (g in 0 until geometries.length) {
            val geometry = geometries.item(g) as? Element ?: continue
            val mesh = directChildren(geometry, "mesh").firstOrNull() ?: continue
            val sources = mutableMapOf<String, Source>()
            for (sourceElement in directChildren(mesh, "source")) {
                val id = sourceElement.getAttribute("id")
                val floatArray = descendants(sourceElement, "float_array").firstOrNull() ?: continue
                val values = floatArray.textContent.trim().split(Regex("\\s+"))
                    .filter { it.isNotEmpty() }.map { it.toFloat() }.toFloatArray()
                val accessor = descendants(sourceElement, "accessor").firstOrNull()
                val stride = accessor?.getAttribute("stride")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                val offset = accessor?.getAttribute("offset")?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                sources[id] = Source(values, stride, offset)
            }

            val vertexPositionSources = mutableMapOf<String, String>()
            for (vertexElement in directChildren(mesh, "vertices")) {
                val positionInput = directChildren(vertexElement, "input")
                    .firstOrNull { it.getAttribute("semantic") == "POSITION" } ?: continue
                vertexPositionSources[vertexElement.getAttribute("id")] =
                    positionInput.getAttribute("source").removePrefix("#")
            }

            for (primitive in directChildren(mesh, "triangles") + directChildren(mesh, "polylist")) {
                val inputs = directChildren(primitive, "input")
                val vertexInput = inputs.firstOrNull {
                    it.getAttribute("semantic") == "VERTEX" || it.getAttribute("semantic") == "POSITION"
                } ?: continue
                val sourceId = vertexInput.getAttribute("source").removePrefix("#")
                val positionSourceId = vertexPositionSources[sourceId] ?: sourceId
                val source = sources[positionSourceId]
                    ?: throw IllegalArgumentException("COLLADA thiếu POSITION source: $positionSourceId")
                val vertexOffset = vertexInput.getAttribute("offset").toIntOrNull() ?: 0
                val tupleWidth = (inputs.maxOfOrNull { it.getAttribute("offset").toIntOrNull() ?: 0 } ?: 0) + 1
                require(tupleWidth in 1..64) { "COLLADA input offset không hợp lệ" }

                val base = vertices.size
                val sourceVertexCount = ((source.values.size - source.offset) / source.stride).coerceAtLeast(0)
                require(sourceVertexCount <= 2_000_000) { "COLLADA có quá nhiều đỉnh" }
                for (index in 0 until sourceVertexCount) {
                    val at = source.offset + index * source.stride
                    require(at + 2 < source.values.size) { "COLLADA POSITION source không đầy đủ" }
                    vertices += floatArrayOf(source.values[at], source.values[at + 1], source.values[at + 2])
                }

                val pNodes = directChildren(primitive, "p")
                val vcount = directChildren(primitive, "vcount").firstOrNull()
                    ?.textContent?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }
                    ?.map { it.toInt() }
                for (pNode in pNodes) {
                    val indices = pNode.textContent.trim().split(Regex("\\s+"))
                        .filter { it.isNotEmpty() }.map { it.toInt() }
                    require(indices.size % tupleWidth == 0) { "COLLADA primitive index data không hợp lệ" }
                    val vertexIds = IntArray(indices.size / tupleWidth) { i ->
                        val index = indices[i * tupleWidth + vertexOffset]
                        require(index in 0 until sourceVertexCount) { "COLLADA vertex index nằm ngoài phạm vi" }
                        base + index
                    }
                    if (vcount == null) {
                        require(vertexIds.size % 3 == 0) { "COLLADA triangles không đủ bộ 3 đỉnh" }
                        for (i in vertexIds.indices step 3) {
                            faces += intArrayOf(vertexIds[i], vertexIds[i + 1], vertexIds[i + 2])
                        }
                    } else {
                        var cursor = 0
                        for (count in vcount) {
                            require(count >= 3 && cursor + count <= vertexIds.size) {
                                "COLLADA polylist không hợp lệ"
                            }
                            faces += vertexIds.copyOfRange(cursor, cursor + count)
                            cursor += count
                        }
                        require(cursor == vertexIds.size) { "COLLADA polylist index count không khớp" }
                    }
                }
            }
        }
        return MeshToGlb.fromMesh(vertices, faces)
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

    private fun descendants(parent: Element, wanted: String): List<Element> {
        val nodes = parent.getElementsByTagNameNS("*", wanted)
        return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
    }
}
