package com.example

import com.example.map.MvtTileSlicer
import com.example.map.PmTilesArchiveIndex
import com.example.map.openPmTilesArchiveFromBytes
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

class MvtTileSlicerTest {

    @Test
    fun `slices ancestor polygon line and point into child quadrants`() {
        val mvt = buildTestMvtTile(
            extent = 4096,
            layers = listOf(
                // Polygon spanning right half of ancestor tile: x in [2048..4096], y in [0..4096]
                encodeTestLayer(
                    name = "earth",
                    extent = 4096,
                    features = listOf(
                        encodeTestFeature(
                            id = 1L,
                            type = 3,
                            geom = encodePolygon(listOf(2048 to 0, 4096 to 0, 4096 to 4096, 2048 to 4096))
                        )
                    )
                ),
                // Diagonal road spanning full ancestor tile (0,0) -> (4096,4096)
                encodeTestLayer(
                    name = "roads",
                    extent = 4096,
                    features = listOf(
                        encodeTestFeature(
                            id = 2L,
                            type = 2,
                            geom = encodeLine(listOf(0 to 0, 4096 to 4096))
                        )
                    )
                ),
                // Point inside top-right child quadrant (subX=1, subY=0) at (3072, 1024)
                encodeTestLayer(
                    name = "places",
                    extent = 4096,
                    features = listOf(
                        encodeTestFeature(
                            id = 3L,
                            type = 1,
                            geom = encodePoint(3072, 1024)
                        )
                    )
                )
            )
        )

        // Child (subX=1, subY=0) at dz=1 covers ancestor x=[2048..4096], y=[0..2048]
        val topRight = MvtTileSlicer.sliceAncestorTile(mvt, dz = 1, subX = 1, subY = 0)
        assertNotNull(topRight)
        val topRightLayers = readLayerNames(topRight!!)
        assertTrue("Expected earth polygon in top-right quadrant", "earth" in topRightLayers)
        assertTrue("Expected places point in top-right quadrant", "places" in topRightLayers)

        // Child (subX=0, subY=0) at dz=1 covers ancestor x=[0..2048], y=[0..2048]
        val topLeft = MvtTileSlicer.sliceAncestorTile(mvt, dz = 1, subX = 0, subY = 0)
        assertNotNull(topLeft)
        val topLeftLayers = readLayerNames(topLeft!!)
        assertTrue("Expected clipped diagonal road in top-left quadrant", "roads" in topLeftLayers)
        assertTrue("Point at x=3072 should be clipped out of top-left quadrant", "places" !in topLeftLayers)
    }

    @Test
    fun `philippines pmtiles synthesizes high-zoom street tiles from z11 ancestor tiles`() {
        val pmtilesFile = listOf(
            File("src/main/assets/philippines.pmtiles"),
            File("app/src/main/assets/philippines.pmtiles")
        ).firstOrNull { it.exists() }
            ?: throw AssertionError("Could not locate philippines.pmtiles for test")

        val archive = openPmTilesArchiveFromBytes(pmtilesFile.readBytes())
        assertNotNull("Failed to open bundled PMTiles archive", archive)
        archive!!

        val meta = archive.resolvedMetadata
        assertTrue(
            "Expected tile coverage west bound (${meta.tileCoverageMinLng}) <= header minLng (${meta.minLng})",
            meta.tileCoverageMinLng <= meta.minLng
        )
        assertTrue(
            "Expected tile coverage east bound (${meta.tileCoverageMaxLng}) >= header maxLng (${meta.maxLng})",
            meta.tileCoverageMaxLng >= meta.maxLng
        )
        assertTrue(
            "Expected tile coverage south bound (${meta.tileCoverageMinLat}) <= header minLat (${meta.minLat})",
            meta.tileCoverageMinLat <= meta.minLat
        )
        assertTrue(
            "Expected tile coverage north bound (${meta.tileCoverageMaxLat}) >= header maxLat (${meta.maxLat})",
            meta.tileCoverageMaxLat >= meta.maxLat
        )

        // Exact z11 Manila tile exists directly in archive
        val manilaBytes = archive.readTileBytes(11, 1712, 940)
        assertNotNull(manilaBytes)
        assertTrue(manilaBytes!!.isNotEmpty())
        val exactManila = archive.readExactTileBytes(PmTilesArchiveIndex.zxyToTileId(11, 1712, 940))
        assertArrayEquals(exactManila, manilaBytes)

        // Zoomed-in z13 tiles beyond z11 maxZoom synthesize cleanly from z11 ancestors
        val zoomedCoords = listOf(
            Triple(13, 1712 * 4 + 1, 940 * 4 + 1), // Manila z13
            Triple(13, 1728 * 4 + 1, 964 * 4 + 1), // Cebu z13
            Triple(13, 1737 * 4 + 1, 982 * 4 + 1), // Davao z13
            Triple(13, 1741 * 4 + 1, 978 * 4 + 1)  // Trento z13
        )
        for ((z, x, y) in zoomedCoords) {
            assertNull(
                "Expected ($z,$x,$y) above z11 to not exist as an exact tile",
                archive.readExactTileBytes(PmTilesArchiveIndex.zxyToTileId(z, x, y))
            )
            val sliced = archive.readTileBytes(z, x, y)
            assertNotNull("Expected ancestor slicing fallback for ($z,$x,$y)", sliced)
            assertTrue("Expected non-empty MVT payload for ($z,$x,$y)", sliced!!.isNotEmpty())
            assertTrue("Expected valid MVT layer(s) in ($z,$x,$y)", readLayerNames(sliced).isNotEmpty())
        }
    }

    private fun readLayerNames(tileBytes: ByteArray): List<String> {
        val names = mutableListOf<String>()
        var pos = 0
        while (pos < tileBytes.size) {
            val (tag, p1) = readVarint(tileBytes, pos) ?: break
            pos = p1
            val field = (tag ushr 3).toInt()
            val wire = (tag and 0x7L).toInt()
            when (wire) {
                0 -> pos = readVarint(tileBytes, pos)?.second ?: break
                1 -> pos += 8
                2 -> {
                    val (len, p2) = readVarint(tileBytes, pos) ?: break
                    val end = (p2 + len.toInt()).coerceAtMost(tileBytes.size)
                    if (field == 3) {
                        extractLayerName(tileBytes.copyOfRange(p2, end))?.let(names::add)
                    }
                    pos = end
                }
                5 -> pos += 4
                else -> break
            }
        }
        return names
    }

    private fun extractLayerName(layerBytes: ByteArray): String? {
        var pos = 0
        while (pos < layerBytes.size) {
            val (tag, p1) = readVarint(layerBytes, pos) ?: break
            pos = p1
            val field = (tag ushr 3).toInt()
            val wire = (tag and 0x7L).toInt()
            when (wire) {
                0 -> pos = readVarint(layerBytes, pos)?.second ?: break
                1 -> pos += 8
                2 -> {
                    val (len, p2) = readVarint(layerBytes, pos) ?: break
                    val end = (p2 + len.toInt()).coerceAtMost(layerBytes.size)
                    if (field == 1) {
                        return String(layerBytes.copyOfRange(p2, end), Charsets.UTF_8)
                    }
                    pos = end
                }
                5 -> pos += 4
                else -> break
            }
        }
        return null
    }

    private fun buildTestMvtTile(extent: Int, layers: List<ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        for (l in layers) {
            writeBytesField(out, 3, l)
        }
        return out.toByteArray()
    }

    private fun encodeTestLayer(name: String, extent: Int, features: List<ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        writeVarint(out, (15L shl 3) or 0L)
        writeVarint(out, 2L)
        writeBytesField(out, 1, name.toByteArray(Charsets.UTF_8))
        for (f in features) {
            writeBytesField(out, 2, f)
        }
        writeVarint(out, (5L shl 3) or 0L)
        writeVarint(out, extent.toLong())
        return out.toByteArray()
    }

    private fun encodeTestFeature(id: Long, type: Int, geom: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        writeVarint(out, (1L shl 3) or 0L)
        writeVarint(out, id)
        writeVarint(out, (3L shl 3) or 0L)
        writeVarint(out, type.toLong())
        writeBytesField(out, 4, geom)
        return out.toByteArray()
    }

    private fun encodePoint(x: Int, y: Int): ByteArray {
        val out = ByteArrayOutputStream()
        writeVarint(out, (1L shl 3) or 1L)
        writeVarint(out, zigzag(x))
        writeVarint(out, zigzag(y))
        return out.toByteArray()
    }

    private fun encodeLine(pts: List<Pair<Int, Int>>): ByteArray {
        val out = ByteArrayOutputStream()
        var cx = 0
        var cy = 0
        writeVarint(out, (1L shl 3) or 1L)
        writeVarint(out, zigzag(pts[0].first - cx))
        writeVarint(out, zigzag(pts[0].second - cy))
        cx = pts[0].first
        cy = pts[0].second
        writeVarint(out, (((pts.size - 1).toLong() shl 3) or 2L))
        for (i in 1 until pts.size) {
            writeVarint(out, zigzag(pts[i].first - cx))
            writeVarint(out, zigzag(pts[i].second - cy))
            cx = pts[i].first
            cy = pts[i].second
        }
        return out.toByteArray()
    }

    private fun encodePolygon(ring: List<Pair<Int, Int>>): ByteArray {
        val out = ByteArrayOutputStream()
        var cx = 0
        var cy = 0
        writeVarint(out, (1L shl 3) or 1L)
        writeVarint(out, zigzag(ring[0].first - cx))
        writeVarint(out, zigzag(ring[0].second - cy))
        cx = ring[0].first
        cy = ring[0].second
        writeVarint(out, (((ring.size - 1).toLong() shl 3) or 2L))
        for (i in 1 until ring.size) {
            writeVarint(out, zigzag(ring[i].first - cx))
            writeVarint(out, zigzag(ring[i].second - cy))
            cx = ring[i].first
            cy = ring[i].second
        }
        writeVarint(out, (1L shl 3) or 7L)
        return out.toByteArray()
    }

    private fun writeBytesField(out: ByteArrayOutputStream, field: Int, bytes: ByteArray) {
        writeVarint(out, (field.toLong() shl 3) or 2L)
        writeVarint(out, bytes.size.toLong())
        out.write(bytes)
    }

    private fun zigzag(v: Int): Long = ((v shl 1) xor (v shr 31)).toLong() and 0xFFFFFFFFL

    private fun writeVarint(out: ByteArrayOutputStream, v: Long) {
        var x = v
        while ((x and -0x80L) != 0L) {
            out.write(((x and 0x7FL) or 0x80L).toInt())
            x = x ushr 7
        }
        out.write((x and 0x7FL).toInt())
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
}
