package com.example.map

import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Slices an ancestor Mapbox Vector Tile (MVT v2 protobuf) into any descendant `(z, x, y)` tile
 * when high-zoom edge tiles are omitted from a regional PMTiles extract.
 */
internal object MvtTileSlicer {

    private data class RawLayer(
        val version: Int,
        val nameBytes: ByteArray,
        val keys: List<ByteArray>,
        val values: List<ByteArray>,
        val features: List<ByteArray>,
        val extent: Int
    )

    private data class RawFeature(
        val id: Long?,
        val tagsBytes: ByteArray?,
        val type: Int,
        val geometryBytes: ByteArray
    )

    private data class DPoint(val x: Double, val y: Double)
    private data class IPoint(val x: Int, val y: Int)

    fun sliceAncestorTile(
        ancestorMvtBytes: ByteArray,
        dz: Int,
        subX: Int,
        subY: Int
    ): ByteArray? {
        if (ancestorMvtBytes.isEmpty() || dz <= 0 || dz > 14) return null
        val layers = parseTileLayers(ancestorMvtBytes)
        if (layers.isEmpty()) return null

        val tileOut = ByteArrayOutputStream(ancestorMvtBytes.size.coerceAtLeast(256))
        var anyLayerWritten = false

        for (layer in layers) {
            val extent = layer.extent.coerceAtLeast(256)
            val scale = (1 shl dz).toDouble()
            val originX = subX.toDouble() * extent.toDouble()
            val originY = subY.toDouble() * extent.toDouble()
            val buffer = (extent / 32.0).coerceIn(64.0, 256.0)
            val clipMin = -buffer
            val clipMax = extent.toDouble() + buffer

            val slicedFeatures = ArrayList<ByteArray>(layer.features.size)
            for (featBytes in layer.features) {
                val feat = parseFeature(featBytes) ?: continue
                if (feat.geometryBytes.isEmpty() || feat.type !in 1..3) continue

                val newGeom = sliceGeometry(
                    geomBytes = feat.geometryBytes,
                    geomType = feat.type,
                    scale = scale,
                    originX = originX,
                    originY = originY,
                    clipMin = clipMin,
                    clipMax = clipMax
                ) ?: continue

                slicedFeatures.add(encodeFeature(feat.id, feat.tagsBytes, feat.type, newGeom))
            }

            if (slicedFeatures.isNotEmpty()) {
                val layerBytes = encodeLayer(layer, slicedFeatures)
                writeBytesField(tileOut, 3, layerBytes)
                anyLayerWritten = true
            }
        }

        return if (anyLayerWritten) tileOut.toByteArray() else null
    }

    private fun parseTileLayers(bytes: ByteArray): List<RawLayer> {
        val out = mutableListOf<RawLayer>()
        var pos = 0
        while (pos < bytes.size) {
            val (tag, p1) = readVarint(bytes, pos) ?: break
            pos = p1
            val field = (tag ushr 3).toInt()
            val wire = (tag and 0x7L).toInt()
            when (wire) {
                0 -> {
                    val (_, p2) = readVarint(bytes, pos) ?: break
                    pos = p2
                }
                1 -> pos += 8
                2 -> {
                    val (len, p2) = readVarint(bytes, pos) ?: break
                    val end = (p2 + len.toInt()).coerceAtMost(bytes.size)
                    if (field == 3 && p2 <= end) {
                        parseLayer(bytes.copyOfRange(p2, end))?.let(out::add)
                    }
                    pos = end
                }
                5 -> pos += 4
                else -> break
            }
        }
        return out
    }

    private fun parseLayer(bytes: ByteArray): RawLayer? {
        var version = 2
        var nameBytes: ByteArray? = null
        val keys = mutableListOf<ByteArray>()
        val values = mutableListOf<ByteArray>()
        val features = mutableListOf<ByteArray>()
        var extent = 4096

        var pos = 0
        while (pos < bytes.size) {
            val (tag, p1) = readVarint(bytes, pos) ?: break
            pos = p1
            val field = (tag ushr 3).toInt()
            val wire = (tag and 0x7L).toInt()
            when (wire) {
                0 -> {
                    val (v, p2) = readVarint(bytes, pos) ?: break
                    pos = p2
                    when (field) {
                        15 -> version = v.toInt()
                        5 -> extent = v.toInt()
                    }
                }
                1 -> pos += 8
                2 -> {
                    val (len, p2) = readVarint(bytes, pos) ?: break
                    val end = (p2 + len.toInt()).coerceAtMost(bytes.size)
                    if (p2 <= end) {
                        val slice = bytes.copyOfRange(p2, end)
                        when (field) {
                            1 -> nameBytes = slice
                            2 -> features.add(slice)
                            3 -> keys.add(slice)
                            4 -> values.add(slice)
                        }
                    }
                    pos = end
                }
                5 -> pos += 4
                else -> break
            }
        }
        val resolvedName = nameBytes ?: return null
        return RawLayer(
            version = version,
            nameBytes = resolvedName,
            keys = keys,
            values = values,
            features = features,
            extent = extent
        )
    }

    private fun parseFeature(bytes: ByteArray): RawFeature? {
        var id: Long? = null
        var tagsBytes: ByteArray? = null
        var unpackedTags: ByteArrayOutputStream? = null
        var type = 0
        var geomBytes: ByteArray? = null

        var pos = 0
        while (pos < bytes.size) {
            val (tag, p1) = readVarint(bytes, pos) ?: break
            pos = p1
            val field = (tag ushr 3).toInt()
            val wire = (tag and 0x7L).toInt()
            when (wire) {
                0 -> {
                    val (v, p2) = readVarint(bytes, pos) ?: break
                    pos = p2
                    when (field) {
                        1 -> id = v
                        2 -> {
                            val out = unpackedTags ?: ByteArrayOutputStream().also { unpackedTags = it }
                            writeVarint(out, v)
                        }
                        3 -> type = v.toInt()
                    }
                }
                1 -> pos += 8
                2 -> {
                    val (len, p2) = readVarint(bytes, pos) ?: break
                    val end = (p2 + len.toInt()).coerceAtMost(bytes.size)
                    if (p2 <= end) {
                        val slice = bytes.copyOfRange(p2, end)
                        when (field) {
                            2 -> tagsBytes = slice
                            4 -> geomBytes = slice
                        }
                    }
                    pos = end
                }
                5 -> pos += 4
                else -> break
            }
        }
        val resolvedGeom = geomBytes ?: return null
        val resolvedTags = tagsBytes ?: unpackedTags?.toByteArray()
        return RawFeature(id = id, tagsBytes = resolvedTags, type = type, geometryBytes = resolvedGeom)
    }

    private fun sliceGeometry(
        geomBytes: ByteArray,
        geomType: Int,
        scale: Double,
        originX: Double,
        originY: Double,
        clipMin: Double,
        clipMax: Double
    ): ByteArray? {
        // Quick decode of geometry command stream
        val paths = ArrayList<MutableList<DPoint>>()
        var currentPath: MutableList<DPoint>? = null
        var cx = 0L
        var cy = 0L
        var pos = 0

        while (pos < geomBytes.size) {
            val (cmdInt, p1) = readVarint(geomBytes, pos) ?: break
            pos = p1
            val cmd = (cmdInt and 0x7L).toInt()
            val count = (cmdInt ushr 3).toInt()
            when (cmd) {
                1 -> { // MoveTo
                    for (i in 0 until count) {
                        val (dxRaw, p2) = readVarint(geomBytes, pos) ?: return null
                        pos = p2
                        val (dyRaw, p3) = readVarint(geomBytes, pos) ?: return null
                        pos = p3
                        cx += zigzagDecode(dxRaw)
                        cy += zigzagDecode(dyRaw)
                        val pt = DPoint(cx.toDouble() * scale - originX, cy.toDouble() * scale - originY)
                        if (geomType == 1) {
                            val list = currentPath ?: mutableListOf<DPoint>().also {
                                currentPath = it
                                paths.add(it)
                            }
                            list.add(pt)
                        } else {
                            currentPath = mutableListOf(pt).also { paths.add(it) }
                        }
                    }
                }
                2 -> { // LineTo
                    val path = currentPath ?: continue
                    for (i in 0 until count) {
                        val (dxRaw, p2) = readVarint(geomBytes, pos) ?: return null
                        pos = p2
                        val (dyRaw, p3) = readVarint(geomBytes, pos) ?: return null
                        pos = p3
                        cx += zigzagDecode(dxRaw)
                        cy += zigzagDecode(dyRaw)
                        path.add(DPoint(cx.toDouble() * scale - originX, cy.toDouble() * scale - originY))
                    }
                }
                7 -> { // ClosePath
                    currentPath = null
                }
                else -> break
            }
        }

        if (paths.isEmpty()) return null

        val out = ByteArrayOutputStream()
        var outCx = 0
        var outCy = 0

        when (geomType) {
            1 -> { // POINT
                val kept = ArrayList<IPoint>()
                for (path in paths) {
                    for (pt in path) {
                        if (pt.x in clipMin..clipMax && pt.y in clipMin..clipMax) {
                            kept.add(IPoint(pt.x.roundToInt(), pt.y.roundToInt()))
                        }
                    }
                }
                if (kept.isEmpty()) return null
                writeVarint(out, ((kept.size.toLong() shl 3) or 1L))
                for (pt in kept) {
                    writeVarint(out, zigzagEncode(pt.x - outCx))
                    writeVarint(out, zigzagEncode(pt.y - outCy))
                    outCx = pt.x
                    outCy = pt.y
                }
            }

            2 -> { // LINESTRING
                val clippedLines = ArrayList<List<IPoint>>()
                for (path in paths) {
                    if (path.size < 2) continue
                    var activeLine: MutableList<IPoint>? = null
                    for (i in 0 until path.lastIndex) {
                        val seg = clipSegment(path[i], path[i + 1], clipMin, clipMax) ?: run {
                            if (activeLine != null && activeLine!!.size >= 2) {
                                clippedLines.add(activeLine!!)
                            }
                            activeLine = null
                            continue
                        }
                        val a = IPoint(seg.first.x.roundToInt(), seg.first.y.roundToInt())
                        val b = IPoint(seg.second.x.roundToInt(), seg.second.y.roundToInt())
                        if (a == b) continue
                        val existing = activeLine
                        if (existing != null && existing.last() == a) {
                            existing.add(b)
                        } else {
                            if (existing != null && existing.size >= 2) {
                                clippedLines.add(existing)
                            }
                            activeLine = mutableListOf(a, b)
                        }
                    }
                    if (activeLine != null && activeLine!!.size >= 2) {
                        clippedLines.add(activeLine!!)
                    }
                }
                if (clippedLines.isEmpty()) return null
                for (line in clippedLines) {
                    val p0 = line[0]
                    writeVarint(out, ((1L shl 3) or 1L))
                    writeVarint(out, zigzagEncode(p0.x - outCx))
                    writeVarint(out, zigzagEncode(p0.y - outCy))
                    outCx = p0.x
                    outCy = p0.y

                    writeVarint(out, (((line.size - 1).toLong() shl 3) or 2L))
                    for (idx in 1 until line.size) {
                        val pt = line[idx]
                        writeVarint(out, zigzagEncode(pt.x - outCx))
                        writeVarint(out, zigzagEncode(pt.y - outCy))
                        outCx = pt.x
                        outCy = pt.y
                    }
                }
            }

            3 -> { // POLYGON
                val clippedRings = ArrayList<List<IPoint>>()
                for (ring in paths) {
                    if (ring.size < 3) continue
                    val clipped = clipPolygon(ring, clipMin, clipMax)
                    if (clipped.size < 3) continue

                    val rounded = ArrayList<IPoint>(clipped.size)
                    for (pt in clipped) {
                        val ip = IPoint(pt.x.roundToInt(), pt.y.roundToInt())
                        if (rounded.isEmpty() || rounded.last() != ip) {
                            rounded.add(ip)
                        }
                    }
                    if (rounded.size > 1 && rounded.last() == rounded.first()) {
                        rounded.removeAt(rounded.lastIndex)
                    }
                    if (rounded.size < 3) continue
                    if (signedArea2(rounded) == 0L) continue
                    clippedRings.add(rounded)
                }
                if (clippedRings.isEmpty()) return null
                for (ring in clippedRings) {
                    val p0 = ring[0]
                    writeVarint(out, ((1L shl 3) or 1L))
                    writeVarint(out, zigzagEncode(p0.x - outCx))
                    writeVarint(out, zigzagEncode(p0.y - outCy))
                    outCx = p0.x
                    outCy = p0.y

                    writeVarint(out, (((ring.size - 1).toLong() shl 3) or 2L))
                    for (idx in 1 until ring.size) {
                        val pt = ring[idx]
                        writeVarint(out, zigzagEncode(pt.x - outCx))
                        writeVarint(out, zigzagEncode(pt.y - outCy))
                        outCx = pt.x
                        outCy = pt.y
                    }
                    writeVarint(out, ((1L shl 3) or 7L))
                }
            }
        }

        val result = out.toByteArray()
        return if (result.isNotEmpty()) result else null
    }

    private fun signedArea2(ring: List<IPoint>): Long {
        var area = 0L
        for (i in ring.indices) {
            val a = ring[i]
            val b = ring[(i + 1) % ring.size]
            area += a.x.toLong() * b.y.toLong() - b.x.toLong() * a.y.toLong()
        }
        return area
    }

    private fun clipSegment(a: DPoint, b: DPoint, minC: Double, maxC: Double): Pair<DPoint, DPoint>? {
        val dx = b.x - a.x
        val dy = b.y - a.y
        var t0 = 0.0
        var t1 = 1.0

        fun clipTest(p: Double, q: Double): Boolean {
            if (p == 0.0) return q >= 0.0
            val r = q / p
            if (p < 0.0) {
                if (r > t1) return false
                if (r > t0) t0 = r
            } else {
                if (r < t0) return false
                if (r < t1) t1 = r
            }
            return true
        }

        if (!clipTest(-dx, a.x - minC)) return null
        if (!clipTest(dx, maxC - a.x)) return null
        if (!clipTest(-dy, a.y - minC)) return null
        if (!clipTest(dy, maxC - a.y)) return null

        val c0 = DPoint(a.x + t0 * dx, a.y + t0 * dy)
        val c1 = DPoint(a.x + t1 * dx, a.y + t1 * dy)
        return c0 to c1
    }

    private fun clipPolygon(input: List<DPoint>, minC: Double, maxC: Double): List<DPoint> {
        var pts = input
        pts = clipEdge(pts, { it.x >= minC }) { a, b ->
            val denom = b.x - a.x
            val t = if (abs(denom) < 1e-12) 0.0 else (minC - a.x) / denom
            DPoint(minC, a.y + t * (b.y - a.y))
        }
        if (pts.isEmpty()) return emptyList()

        pts = clipEdge(pts, { it.x <= maxC }) { a, b ->
            val denom = b.x - a.x
            val t = if (abs(denom) < 1e-12) 0.0 else (maxC - a.x) / denom
            DPoint(maxC, a.y + t * (b.y - a.y))
        }
        if (pts.isEmpty()) return emptyList()

        pts = clipEdge(pts, { it.y >= minC }) { a, b ->
            val denom = b.y - a.y
            val t = if (abs(denom) < 1e-12) 0.0 else (minC - a.y) / denom
            DPoint(a.x + t * (b.x - a.x), minC)
        }
        if (pts.isEmpty()) return emptyList()

        pts = clipEdge(pts, { it.y <= maxC }) { a, b ->
            val denom = b.y - a.y
            val t = if (abs(denom) < 1e-12) 0.0 else (maxC - a.y) / denom
            DPoint(a.x + t * (b.x - a.x), maxC)
        }
        return pts
    }

    private inline fun clipEdge(
        poly: List<DPoint>,
        inside: (DPoint) -> Boolean,
        intersect: (DPoint, DPoint) -> DPoint
    ): List<DPoint> {
        if (poly.isEmpty()) return emptyList()
        val out = ArrayList<DPoint>(poly.size + 2)
        var prev = poly.last()
        var prevIn = inside(prev)
        for (curr in poly) {
            val currIn = inside(curr)
            if (currIn) {
                if (!prevIn) out.add(intersect(prev, curr))
                out.add(curr)
            } else if (prevIn) {
                out.add(intersect(prev, curr))
            }
            prev = curr
            prevIn = currIn
        }
        return out
    }

    private fun encodeFeature(
        id: Long?,
        tagsBytes: ByteArray?,
        type: Int,
        geometryBytes: ByteArray
    ): ByteArray {
        val out = ByteArrayOutputStream(geometryBytes.size + 32)
        if (id != null) {
            writeVarint(out, (1L shl 3) or 0L)
            writeVarint(out, id)
        }
        if (tagsBytes != null && tagsBytes.isNotEmpty()) {
            writeBytesField(out, 2, tagsBytes)
        }
        writeVarint(out, (3L shl 3) or 0L)
        writeVarint(out, type.toLong())
        writeBytesField(out, 4, geometryBytes)
        return out.toByteArray()
    }

    private fun encodeLayer(layer: RawLayer, features: List<ByteArray>): ByteArray {
        val out = ByteArrayOutputStream(256)
        writeVarint(out, (15L shl 3) or 0L)
        writeVarint(out, layer.version.toLong())
        writeBytesField(out, 1, layer.nameBytes)
        for (f in features) {
            writeBytesField(out, 2, f)
        }
        for (k in layer.keys) {
            writeBytesField(out, 3, k)
        }
        for (v in layer.values) {
            writeBytesField(out, 4, v)
        }
        writeVarint(out, (5L shl 3) or 0L)
        writeVarint(out, layer.extent.toLong())
        return out.toByteArray()
    }

    private fun writeBytesField(out: ByteArrayOutputStream, fieldNum: Int, bytes: ByteArray) {
        writeVarint(out, (fieldNum.toLong() shl 3) or 2L)
        writeVarint(out, bytes.size.toLong())
        out.write(bytes)
    }

    private fun readVarint(bytes: ByteArray, start: Int): Pair<Long, Int>? {
        var pos = start
        var value = 0L
        var shift = 0
        while (pos < bytes.size && shift < 64) {
            val b = bytes[pos++].toInt() and 0xFF
            value = value or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return value to pos
            shift += 7
        }
        return null
    }

    private fun zigzagDecode(v: Long): Long = (v ushr 1) xor -(v and 1L)

    private fun zigzagEncode(v: Int): Long = ((v shl 1) xor (v shr 31)).toLong() and 0xFFFFFFFFL

    private fun writeVarint(out: ByteArrayOutputStream, v: Long) {
        var x = v
        while ((x and -0x80L) != 0L) {
            out.write(((x and 0x7FL) or 0x80L).toInt())
            x = x ushr 7
        }
        out.write((x and 0x7FL).toInt())
    }
}
