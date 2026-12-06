package com.example.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URI
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class MapViewportBounds(
    val minLat: Double,
    val minLng: Double,
    val maxLat: Double,
    val maxLng: Double,
    val minZoom: Double,
    val maxZoom: Double = 20.0
) {
    fun contains(lat: Double, lng: Double): Boolean =
        lat in minLat..maxLat && lng in minLng..maxLng
}

data class PmTilesMetadata(
    val minZoom: Int,
    val maxZoom: Int,
    val minLat: Double,
    val minLng: Double,
    val maxLat: Double,
    val maxLng: Double,
    val centerZoom: Int,
    val centerLat: Double,
    val centerLng: Double,
    val fileSizeBytes: Long,
    val tileCompression: Int = 2,
    val tileType: Int = 1,
    val tileCoverageMinLat: Double = minLat,
    val tileCoverageMinLng: Double = minLng,
    val tileCoverageMaxLat: Double = maxLat,
    val tileCoverageMaxLng: Double = maxLng
) {
    fun contains(lat: Double, lng: Double): Boolean =
        lat in (minLat - 0.15)..(maxLat + 0.15) && lng in (minLng - 0.15)..(maxLng + 0.15)

    fun toViewportBounds(offsetFraction: Double = 0.50): MapViewportBounds {
        val latSpan = (maxLat - minLat).coerceAtLeast(0.05)
        val lngSpan = (maxLng - minLng).coerceAtLeast(0.05)
        val latOffset = (latSpan * offsetFraction).coerceAtLeast(0.05)
        val lngOffset = (lngSpan * offsetFraction).coerceAtLeast(0.05)
        val isRegionalExtract = latSpan < 3.5 && lngSpan < 3.5
        val effectiveMinZoom = if (isRegionalExtract) {
            max(minZoom.toDouble(), 8.3)
        } else {
            max(minZoom.toDouble(), 5.0).coerceAtMost(5.0)
        }
        return MapViewportBounds(
            minLat = (minLat - latOffset).coerceAtLeast(-85.0),
            minLng = (minLng - lngOffset).coerceAtLeast(-180.0),
            maxLat = (maxLat + latOffset).coerceAtMost(85.0),
            maxLng = (maxLng + lngOffset).coerceAtMost(180.0),
            minZoom = effectiveMinZoom,
            maxZoom = max(20.0, maxZoom.toDouble())
        )
    }
}

internal data class PmTilesHeader(
    val rootOffset: Long,
    val rootLength: Int,
    val leafOffset: Long,
    val leafLength: Int,
    val tileDataOffset: Long,
    val internalCompression: Int,
    val tileCompression: Int,
    val tileType: Int,
    val metadata: PmTilesMetadata
)

internal data class PmTilesDirEntry(
    val tileId: Long,
    val offset: Long,
    val length: Int,
    val runLength: Int
)

internal class PmTilesArchiveIndex(
    val header: PmTilesHeader,
    private val rootEntries: List<PmTilesDirEntry>,
    private val source: PmTilesBackingSource,
    private val readRangeFn: (PmTilesBackingSource, Long, Int) -> ByteArray
) {
    private val leafCache = ConcurrentHashMap<Long, List<PmTilesDirEntry>>()
    private val rawTileCache = object : LinkedHashMap<Long, ByteArray>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ByteArray>?): Boolean = size > 32
    }
    private val slicedTileCache = object : LinkedHashMap<Long, ByteArray>(96, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ByteArray>?): Boolean = size > 96
    }

    val resolvedMetadata: PmTilesMetadata by lazy { computeTileCoverageMetadata() }

    private fun computeTileCoverageMetadata(): PmTilesMetadata {
        val m = header.metadata
        val z = m.minZoom.coerceIn(0, 16)
        val n = 1 shl z
        val (x0, yMax) = latLngToTile(m.minLat, m.minLng, z, n)
        val (x1, yMin) = latLngToTile(m.maxLat, m.maxLng, z, n)

        var covMinLng = m.minLng
        var covMaxLng = m.maxLng
        var covMinLat = m.minLat
        var covMaxLat = m.maxLat

        for (tx in (x0 - 2).coerceAtLeast(0)..(x1 + 2).coerceAtMost(n - 1)) {
            for (ty in (yMin - 2).coerceAtLeast(0)..(yMax + 2).coerceAtMost(n - 1)) {
                val entry = findTileEntry(rootEntries, zxyToTileId(z, tx, ty), depth = 0)
                if (entry != null && entry.length > 0) {
                    val west = tileXToLng(tx, n)
                    val east = tileXToLng(tx + 1, n)
                    val north = tileYToLat(ty, n)
                    val south = tileYToLat(ty + 1, n)
                    covMinLng = min(covMinLng, west)
                    covMaxLng = max(covMaxLng, east)
                    covMinLat = min(covMinLat, south)
                    covMaxLat = max(covMaxLat, north)
                }
            }
        }
        return m.copy(
            tileCoverageMinLat = covMinLat.coerceAtLeast(-85.0),
            tileCoverageMinLng = covMinLng.coerceAtLeast(-180.0),
            tileCoverageMaxLat = covMaxLat.coerceAtMost(85.0),
            tileCoverageMaxLng = covMaxLng.coerceAtMost(180.0)
        )
    }

    fun readTileBytes(z: Int, x: Int, y: Int): ByteArray? {
        if (z < 0 || z > 22) return null
        val n = 1 shl z
        if (x < 0 || x >= n || y < 0 || y >= n) return null
        val targetId = zxyToTileId(z, x, y)
        val exact = readExactTileBytes(targetId)
        if (exact != null && exact.isNotEmpty()) return exact

        // If exact tile at zoom z is omitted (common at map perimeter/edges), slice cleanly from
        // the highest-zoom existing ancestor MVT tile so edge zooming never vanishes.
        synchronized(slicedTileCache) {
            slicedTileCache[targetId]?.let { cached ->
                return if (cached.isEmpty()) null else cached
            }
        }

        val maxSearchZoom = min(z - 1, header.metadata.maxZoom)
        val minSearchZoom = header.metadata.minZoom.coerceAtLeast(0)
        var sliced: ByteArray? = null
        for (az in maxSearchZoom downTo minSearchZoom) {
            val dz = z - az
            if (dz <= 0 || dz > 14) continue
            val ax = x ushr dz
            val ay = y ushr dz
            val ancestorId = zxyToTileId(az, ax, ay)
            val ancestorBytes = readCachedExactTileBytes(ancestorId) ?: continue
            if (ancestorBytes.isEmpty()) continue
            val candidate = MvtTileSlicer.sliceAncestorTile(
                ancestorMvtBytes = ancestorBytes,
                dz = dz,
                subX = x - (ax shl dz),
                subY = y - (ay shl dz)
            )
            if (candidate != null && candidate.isNotEmpty()) {
                sliced = candidate
                break
            }
        }

        synchronized(slicedTileCache) {
            slicedTileCache[targetId] = sliced ?: ByteArray(0)
        }
        return sliced
    }

    private fun readCachedExactTileBytes(tileId: Long): ByteArray? {
        synchronized(rawTileCache) {
            rawTileCache[tileId]?.let { return it }
        }
        val decoded = readExactTileBytes(tileId) ?: return null
        synchronized(rawTileCache) {
            rawTileCache[tileId] = decoded
        }
        return decoded
    }

    internal fun readExactTileBytes(tileId: Long): ByteArray? {
        val entry = findTileEntry(rootEntries, tileId, depth = 0) ?: return null
        if (entry.length <= 0) return null
        val raw = readRangeFn(source, header.tileDataOffset + entry.offset, entry.length)
        if (raw.isEmpty()) return null
        return when (header.tileCompression) {
            1 -> raw
            2 -> gunzip(raw)
            else -> raw
        }
    }

    private fun latLngToTile(lat: Double, lng: Double, z: Int, n: Int): Pair<Int, Int> {
        val tx = floor((lng + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
        val rad = Math.toRadians(lat.coerceIn(-85.0, 85.0))
        val ty = floor((1.0 - kotlin.math.ln(kotlin.math.tan(rad) + 1.0 / kotlin.math.cos(rad)) / Math.PI) / 2.0 * n)
            .toInt()
            .coerceIn(0, n - 1)
        return tx to ty
    }

    private fun tileXToLng(tx: Int, n: Int): Double = (tx.toDouble() / n.toDouble()) * 360.0 - 180.0

    private fun tileYToLat(ty: Int, n: Int): Double {
        val merc = Math.PI - (2.0 * Math.PI * ty.toDouble()) / n.toDouble()
        return Math.toDegrees(kotlin.math.atan(kotlin.math.sinh(merc)))
    }

    private fun findTileEntry(
        entries: List<PmTilesDirEntry>,
        targetId: Long,
        depth: Int
    ): PmTilesDirEntry? {
        if (entries.isEmpty() || depth > 4) return null
        var lo = 0
        var hi = entries.size - 1
        var matchIdx = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val midId = entries[mid].tileId
            if (midId <= targetId) {
                matchIdx = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (matchIdx < 0) return null
        val entry = entries[matchIdx]
        return if (entry.runLength == 0) {
            val leafOffsetAbs = header.leafOffset + entry.offset
            val leafEntries = leafCache.getOrPut(leafOffsetAbs) {
                val compressed = readRangeFn(source, leafOffsetAbs, entry.length)
                val rawDir = if (header.internalCompression == 2) gunzip(compressed) else compressed
                parseDirectory(rawDir)
            }
            findTileEntry(leafEntries, targetId, depth + 1)
        } else if (targetId < entry.tileId + entry.runLength.toLong()) {
            entry
        } else {
            null
        }
    }

    companion object {
        fun buildOrNull(
            header: PmTilesHeader,
            source: PmTilesBackingSource,
            readRangeFn: (PmTilesBackingSource, Long, Int) -> ByteArray
        ): PmTilesArchiveIndex? {
            if (header.rootLength <= 0) return null
            if (header.internalCompression !in 1..2) return null
            if (header.tileCompression !in 1..2) return null
            return runCatching {
                val rootRaw = readRangeFn(source, header.rootOffset, header.rootLength)
                val rootBytes = if (header.internalCompression == 2) gunzip(rootRaw) else rootRaw
                val rootEntries = parseDirectory(rootBytes)
                PmTilesArchiveIndex(header, rootEntries, source, readRangeFn)
            }.getOrNull()
        }

        private fun parseDirectory(bytes: ByteArray): List<PmTilesDirEntry> {
            if (bytes.isEmpty()) return emptyList()
            val reader = VarintReader(bytes)
            val count = reader.nextVarint().toInt().coerceAtLeast(0)
            if (count == 0) return emptyList()

            val tileIds = LongArray(count)
            var lastId = 0L
            for (i in 0 until count) {
                lastId += reader.nextVarint()
                tileIds[i] = lastId
            }

            val runLengths = IntArray(count)
            for (i in 0 until count) {
                runLengths[i] = reader.nextVarint().toInt()
            }

            val lengths = IntArray(count)
            for (i in 0 until count) {
                lengths[i] = reader.nextVarint().toInt()
            }

            val entries = ArrayList<PmTilesDirEntry>(count)
            var prevOffset = 0L
            for (i in 0 until count) {
                val rawOff = reader.nextVarint()
                val offset = if (rawOff == 0L && i > 0) {
                    prevOffset + lengths[i - 1].toLong()
                } else {
                    rawOff - 1L
                }
                prevOffset = offset
                entries.add(
                    PmTilesDirEntry(
                        tileId = tileIds[i],
                        offset = offset,
                        length = lengths[i],
                        runLength = runLengths[i]
                    )
                )
            }
            return entries
        }

        fun zxyToTileId(z: Int, x: Int, y: Int): Long {
            if (z == 0) return 0L
            var baseId = 0L
            for (level in 0 until z) {
                baseId += 1L shl (2 * level)
            }
            val n = 1L shl z
            var tx = x.toLong()
            var ty = y.toLong()
            var d = 0L
            var s = n ushr 1
            while (s > 0L) {
                val rx = if ((tx and s) > 0L) 1L else 0L
                val ry = if ((ty and s) > 0L) 1L else 0L
                d += s * s * ((3L * rx) xor ry)
                if (ry == 0L) {
                    if (rx == 1L) {
                        tx = (n - 1L) - tx
                        ty = (n - 1L) - ty
                    }
                    val tmp = tx
                    tx = ty
                    ty = tmp
                }
                s = s ushr 1
            }
            return baseId + d
        }

        private fun gunzip(bytes: ByteArray): ByteArray {
            if (bytes.isEmpty()) return bytes
            GZIPInputStream(ByteArrayInputStream(bytes)).use { gz ->
                return gz.readBytes()
            }
        }
    }

    private class VarintReader(private val buf: ByteArray) {
        private var pos = 0

        fun nextVarint(): Long {
            var value = 0L
            var shift = 0
            while (pos < buf.size) {
                val b = buf[pos++].toInt() and 0xFF
                value = value or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) return value
                shift += 7
            }
            return value
        }
    }
}

internal sealed interface PmTilesBackingSource {
    val sizeBytes: Long

    data class InMemoryBytes(val bytes: ByteArray) : PmTilesBackingSource {
        override val sizeBytes: Long get() = bytes.size.toLong()
    }

    data class LocalFile(val file: File, override val sizeBytes: Long) : PmTilesBackingSource

    data class SafUri(val uri: Uri, override val sizeBytes: Long) : PmTilesBackingSource

    data class AssetFd(
        val assetName: String,
        val startOffset: Long,
        override val sizeBytes: Long
    ) : PmTilesBackingSource
}

internal fun parsePmTilesHeaderBytes(bytes: ByteArray, totalSize: Long): PmTilesHeader {
    val fallbackMeta = PmTilesMetadata(4, 11, 4.5, 116.8, 21.2, 126.7, 6, 12.8797, 121.7740, totalSize)
    if (bytes.size < 127) {
        return PmTilesHeader(0L, 0, 0L, 0, 0L, 2, 2, 1, fallbackMeta)
    }
    val headerBuf = ByteBuffer.wrap(bytes, 0, 127).order(ByteOrder.LITTLE_ENDIAN)
    val magic = ByteArray(7)
    headerBuf.get(magic)
    val magicStr = String(magic, Charsets.US_ASCII)
    val version = headerBuf.get().toInt() and 0xFF
    if (magicStr != "PMTiles" || version != 3) {
        return PmTilesHeader(0L, 0, 0L, 0, 0L, 2, 2, 1, fallbackMeta)
    }
    val rootOffset = headerBuf.long
    val rootLength = headerBuf.long.toInt().coerceAtLeast(0)
    headerBuf.long // metadataOffset
    headerBuf.long // metadataLength
    val leafOffset = headerBuf.long
    val leafLength = headerBuf.long.toInt().coerceAtLeast(0)
    val tileDataOffset = headerBuf.long
    headerBuf.long // tileDataLength

    headerBuf.position(97)
    val internalComp = headerBuf.get().toInt() and 0xFF
    val tileComp = headerBuf.get().toInt() and 0xFF
    val tileType = headerBuf.get().toInt() and 0xFF
    val minZoom = headerBuf.get().toInt() and 0xFF
    val maxZoom = headerBuf.get().toInt() and 0xFF
    val minLonE7 = headerBuf.int
    val minLatE7 = headerBuf.int
    val maxLonE7 = headerBuf.int
    val maxLatE7 = headerBuf.int
    val centerZoom = headerBuf.get().toInt() and 0xFF
    val centerLonE7 = headerBuf.int
    val centerLatE7 = headerBuf.int

    val meta = PmTilesMetadata(
        minZoom = minZoom,
        maxZoom = maxZoom,
        minLat = minLatE7 / 1e7,
        minLng = minLonE7 / 1e7,
        maxLat = maxLatE7 / 1e7,
        maxLng = maxLonE7 / 1e7,
        centerZoom = centerZoom.coerceIn(minZoom, maxZoom),
        centerLat = centerLatE7 / 1e7,
        centerLng = centerLonE7 / 1e7,
        fileSizeBytes = totalSize,
        tileCompression = tileComp,
        tileType = tileType
    )
    return PmTilesHeader(
        rootOffset = rootOffset,
        rootLength = rootLength,
        leafOffset = leafOffset,
        leafLength = leafLength,
        tileDataOffset = tileDataOffset,
        internalCompression = internalComp,
        tileCompression = tileComp,
        tileType = tileType,
        metadata = meta
    )
}

internal fun openPmTilesArchiveFromBytes(bytes: ByteArray): PmTilesArchiveIndex? {
    val header = parsePmTilesHeaderBytes(bytes, bytes.size.toLong())
    val source = PmTilesBackingSource.InMemoryBytes(bytes)
    return PmTilesArchiveIndex.buildOrNull(header, source) { src, offset, length ->
        val mem = src as PmTilesBackingSource.InMemoryBytes
        val safeStart = offset.toInt().coerceIn(0, mem.bytes.size)
        val safeEnd = (safeStart + length).coerceIn(safeStart, mem.bytes.size)
        mem.bytes.copyOfRange(safeStart, safeEnd)
    }
}

/**
 * Embedded lightweight loopback HTTP/1.1 server handling:
 * 1) Direct O(log N) MVT vector tile serving (`/tiles/{token}/{z}/{x}/{y}.pbf`) from PMTiles v3
 *    so MapLibre has explicit `minzoom`/`maxzoom`/`bounds` and zero partial HTTP Range stalls
 *    when zooming deep.
 * 2) HTTP Range byte requests (`206 Partial Content`) on `/maps/{token}` for PMTiles v3 fallback
 *    or archives using alternative tile compression.
 * 3) 100% offline Mapbox/MapLibre SDF vector font glyph PBFs (`/glyphs/{fontstack}/{range}.pbf`).
 *
 * Uses a direct `ServerSocket` loop instead of Ktor `embeddedServer` so no JVM `WatchService`
 * (`LinuxWatchService$Poller.finalize` -> `ClosedWatchServiceException`) is ever created on Android.
 */
class LocalPmTilesServer(private val context: Context) {

    private val serverLock = Any()
    @Volatile
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var workerExecutor: ExecutorService? = null

    @Volatile
    private var currentSource: PmTilesBackingSource? = null
    @Volatile
    private var currentIndex: PmTilesArchiveIndex? = null
    @Volatile
    private var currentPort: Int = 0
    @Volatile
    private var currentPathToken: String = "map.pmtiles"

    private val glyphCache = ConcurrentHashMap<String, ByteArray>()
    private val safReadLock = Any()
    private val workerSeq = AtomicInteger(0)

    fun getActivePmtilesUrl(): String? =
        if (currentSource != null && currentPort > 0) {
            "http://127.0.0.1:$currentPort/maps/$currentPathToken"
        } else null

    fun getTilesUrlTemplate(): String? =
        if (currentIndex != null && currentPort > 0) {
            "http://127.0.0.1:$currentPort/tiles/$currentPathToken/{z}/{x}/{y}.pbf"
        } else null

    fun getGlyphsUrlTemplate(): String? =
        if (currentPort > 0) {
            "http://127.0.0.1:$currentPort/glyphs/{fontstack}/{range}.pbf"
        } else null

    suspend fun inspectUri(uri: Uri): PmTilesMetadata = withContext(Dispatchers.IO) {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("Unable to open PMTiles file descriptor")
        ParcelFileDescriptor.AutoCloseInputStream(pfd).use { stream ->
            stream.channel.use { channel ->
                parseHeaderObject(readPrefix(channel), channel.size()).metadata
            }
        }
    }

    suspend fun copyUriToLocalFile(uri: Uri, targetFileName: String): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "offline_maps").apply { mkdirs() }
        val tmp = File(dir, "$targetFileName.tmp")
        val dest = File(dir, targetFileName)
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to read selected PMTiles file")
        input.use { src ->
            tmp.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = src.read(buffer)
                    if (n <= 0) break
                    out.write(buffer, 0, n)
                }
                out.flush()
            }
        }
        if (dest.exists()) dest.delete()
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
        dest
    }

    suspend fun startWithAsset(assetName: String, routeToken: String): PmTilesMetadata = withContext(Dispatchers.IO) {
        // Fast path: when bundled with `noCompress += "pmtiles"`, stream range reads directly
        // from the uncompressed APK asset descriptor with zero startup file copy delay.
        val assetAfd = runCatching { context.assets.openFd(assetName) }.getOrNull()
        if (assetAfd != null) {
            assetAfd.use { afd ->
                if (afd.length >= 127L) {
                    val source = PmTilesBackingSource.AssetFd(
                        assetName = assetName,
                        startOffset = afd.startOffset,
                        sizeBytes = afd.length
                    )
                    val prefix = readRange(source, 0L, 127)
                    val header = parseHeaderObject(prefix, afd.length)
                    val index = PmTilesArchiveIndex.buildOrNull(header, source, ::readRange)
                    if (index != null) {
                        ensureServerStarted(source, index, routeToken)
                        return@withContext index.resolvedMetadata
                    }
                }
            }
        }

        val dir = File(context.filesDir, "offline_maps").apply { mkdirs() }
        val cached = File(dir, assetName)
        val assetFdLength = runCatching {
            context.assets.openFd(assetName).use { it.length }
        }.getOrNull()

        if (assetFdLength != null && assetFdLength > 16L * 1024L * 1024L) {
            if (!cached.exists() || cached.length() != assetFdLength) {
                val tmp = File(dir, "$assetName.tmp")
                context.assets.open(assetName).use { input ->
                    tmp.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n <= 0) break
                            out.write(buffer, 0, n)
                        }
                        out.flush()
                    }
                }
                if (cached.exists()) cached.delete()
                if (!tmp.renameTo(cached)) {
                    tmp.copyTo(cached, overwrite = true)
                    tmp.delete()
                }
            }
            return@withContext startWithLocalFile(cached, routeToken)
        }

        val maxInMemoryBytes = 16 * 1024 * 1024
        val memOut = ByteArrayOutputStream(min(assetFdLength?.toInt() ?: 1_048_576, maxInMemoryBytes))
        var spilledToDisk = false
        val tmp = File(dir, "$assetName.tmp")
        var diskOut: OutputStream? = null

        try {
            context.assets.open(assetName).use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    if (!spilledToDisk) {
                        if (memOut.size() + n <= maxInMemoryBytes) {
                            memOut.write(buf, 0, n)
                        } else {
                            spilledToDisk = true
                            diskOut = tmp.outputStream()
                            diskOut!!.write(memOut.toByteArray())
                            memOut.reset()
                            diskOut!!.write(buf, 0, n)
                        }
                    } else {
                        diskOut!!.write(buf, 0, n)
                    }
                }
                diskOut?.flush()
            }
        } finally {
            runCatching { diskOut?.close() }
        }

        if (spilledToDisk) {
            if (cached.exists()) cached.delete()
            if (!tmp.renameTo(cached)) {
                tmp.copyTo(cached, overwrite = true)
                tmp.delete()
            }
            return@withContext startWithLocalFile(cached, routeToken)
        }

        val assetBytes = memOut.toByteArray()
        val header = parseHeaderObject(assetBytes, assetBytes.size.toLong())
        val source = PmTilesBackingSource.InMemoryBytes(assetBytes)
        val index = PmTilesArchiveIndex.buildOrNull(header, source, ::readRange)
        ensureServerStarted(source, index, routeToken)
        index?.resolvedMetadata ?: header.metadata
    }

    suspend fun startWithLocalFile(file: File, routeToken: String): PmTilesMetadata = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() < 127L) {
            throw IllegalStateException("Offline map file not found: ${file.name}")
        }
        val prefix = RandomAccessFile(file, "r").use { raf ->
            val len = raf.length().coerceAtMost(127L).toInt()
            ByteArray(len).also { buf ->
                raf.seek(0L)
                raf.readFully(buf)
            }
        }
        val header = parseHeaderObject(prefix, file.length())
        val source = PmTilesBackingSource.LocalFile(file, file.length())
        val index = PmTilesArchiveIndex.buildOrNull(header, source, ::readRange)
        ensureServerStarted(source, index, routeToken)
        index?.resolvedMetadata ?: header.metadata
    }

    suspend fun startWithUri(uri: Uri, routeToken: String): PmTilesMetadata = withContext(Dispatchers.IO) {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("Unable to open PMTiles file descriptor")
        val header = ParcelFileDescriptor.AutoCloseInputStream(pfd).use { stream ->
            stream.channel.use { channel ->
                parseHeaderObject(readPrefix(channel), channel.size())
            }
        }
        val source = PmTilesBackingSource.SafUri(uri, header.metadata.fileSizeBytes)
        val index = PmTilesArchiveIndex.buildOrNull(header, source, ::readRange)
        ensureServerStarted(source, index, routeToken)
        index?.resolvedMetadata ?: header.metadata
    }

    private fun ensureServerStarted(
        source: PmTilesBackingSource,
        index: PmTilesArchiveIndex?,
        routeToken: String
    ) {
        currentSource = source
        currentIndex = index
        currentPathToken = routeToken

        synchronized(serverLock) {
            val existing = serverSocket
            if (existing != null && !existing.isClosed && currentPort > 0) {
                return
            }

            val socket = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
            val executor = Executors.newCachedThreadPool { runnable ->
                Thread(runnable, "FiberTrace-Http-${workerSeq.incrementAndGet()}").apply {
                    isDaemon = true
                }
            }
            serverSocket = socket
            workerExecutor = executor
            currentPort = socket.localPort

            val thread = Thread({
                while (!socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (_: SocketException) {
                        break
                    } catch (_: Throwable) {
                        if (socket.isClosed) break else continue
                    }
                    runCatching {
                        executor.execute {
                            handleClientSocket(client)
                        }
                    }.onFailure {
                        runCatching { client.close() }
                    }
                }
            }, "FiberTrace-TileAccept").apply {
                isDaemon = true
                start()
            }
            acceptThread = thread
        }
    }

    private fun handleClientSocket(socket: Socket) {
        socket.use { client ->
            runCatching {
                client.soTimeout = 15_000
                client.tcpNoDelay = true
                val input = BufferedInputStream(client.getInputStream(), 8192)
                val output = BufferedOutputStream(client.getOutputStream(), 16384)

                while (!client.isClosed) {
                    val requestLine = readHttpLine(input) ?: break
                    if (requestLine.isEmpty()) continue

                    val parts = requestLine.split(' ')
                    if (parts.size < 2) break
                    val method = parts[0].uppercase(Locale.US)
                    val rawTarget = parts[1]
                    val httpVersion = parts.getOrNull(2) ?: "HTTP/1.1"

                    val headers = HashMap<String, String>(8)
                    while (true) {
                        val line = readHttpLine(input) ?: break
                        if (line.isEmpty()) break
                        val colon = line.indexOf(':')
                        if (colon > 0) {
                            val name = line.substring(0, colon).trim().lowercase(Locale.US)
                            val value = line.substring(colon + 1).trim()
                            headers[name] = value
                        }
                    }

                    // Drain any unexpected request body if Content-Length is present
                    val reqContentLength = headers["content-length"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                    if (reqContentLength > 0L) {
                        var remaining = reqContentLength
                        val skipBuf = ByteArray(1024)
                        while (remaining > 0L) {
                            val n = input.read(skipBuf, 0, min(remaining, skipBuf.size.toLong()).toInt())
                            if (n <= 0) break
                            remaining -= n
                        }
                    }

                    val connHeader = headers["connection"]?.lowercase(Locale.US)
                    val shouldClose = connHeader == "close" ||
                        (httpVersion.equals("HTTP/1.0", ignoreCase = true) && connHeader != "keep-alive")

                    dispatchHttpRequest(method, rawTarget, headers, output, shouldClose)
                    output.flush()

                    if (shouldClose) break
                }
            }
        }
    }

    private fun dispatchHttpRequest(
        method: String,
        rawTarget: String,
        headers: Map<String, String>,
        output: OutputStream,
        closeConnection: Boolean
    ) {
        if (method != "GET" && method != "HEAD") {
            writeResponse(
                output = output,
                statusCode = 405,
                reason = "Method Not Allowed",
                headers = emptyList(),
                body = null,
                sendBody = false,
                closeConnection = closeConnection
            )
            return
        }

        val rawPath = runCatching {
            if (rawTarget.startsWith("http://", ignoreCase = true) || rawTarget.startsWith("https://", ignoreCase = true)) {
                URI(rawTarget).rawPath ?: "/"
            } else {
                rawTarget.substringBefore('?')
            }
        }.getOrDefault(rawTarget.substringBefore('?'))

        val segments = rawPath.trim('/').split('/').filter { it.isNotEmpty() }.map { seg ->
            runCatching { URLDecoder.decode(seg, "UTF-8") }.getOrDefault(seg)
        }
        val isHead = method == "HEAD"

        when {
            // /tiles/{token}/{z}/{x}/{y}.pbf
            segments.size == 5 && segments[0] == "tiles" -> {
                val activeIndex = currentIndex
                val reqToken = segments[1]
                if (activeIndex == null || reqToken != currentPathToken) {
                    writeResponse(
                        output = output,
                        statusCode = 204,
                        reason = "No Content",
                        headers = listOf("Cache-Control" to "no-store, no-cache, max-age=0"),
                        body = null,
                        sendBody = false,
                        closeConnection = closeConnection
                    )
                    return
                }
                val z = segments[2].toIntOrNull()
                val x = segments[3].toIntOrNull()
                val y = segments[4].removeSuffix(".pbf").toIntOrNull()
                if (z == null || x == null || y == null) {
                    val msg = "Invalid tile coordinates".toByteArray(Charsets.UTF_8)
                    writeResponse(
                        output = output,
                        statusCode = 400,
                        reason = "Bad Request",
                        headers = listOf(
                            "Content-Type" to "text/plain; charset=utf-8",
                            "Cache-Control" to "no-store, no-cache, max-age=0"
                        ),
                        body = msg,
                        sendBody = !isHead,
                        closeConnection = closeConnection
                    )
                    return
                }
                val tileBytes = activeIndex.readTileBytes(z, x, y)
                if (tileBytes == null || tileBytes.isEmpty()) {
                    writeResponse(
                        output = output,
                        statusCode = 204,
                        reason = "No Content",
                        headers = listOf("Cache-Control" to "no-store, no-cache, max-age=0"),
                        body = null,
                        sendBody = false,
                        closeConnection = closeConnection
                    )
                } else {
                    writeResponse(
                        output = output,
                        statusCode = 200,
                        reason = "OK",
                        headers = listOf(
                            "Content-Type" to "application/octet-stream",
                            "Cache-Control" to "public, max-age=3600"
                        ),
                        body = tileBytes,
                        sendBody = !isHead,
                        closeConnection = closeConnection
                    )
                }
            }

            // /maps/{token}
            segments.size == 2 && segments[0] == "maps" -> {
                val active = currentSource
                if (active == null) {
                    val body = "No PMTiles loaded".toByteArray(Charsets.UTF_8)
                    writeResponse(
                        output = output,
                        statusCode = 404,
                        reason = "Not Found",
                        headers = listOf(
                            "Content-Type" to "text/plain; charset=utf-8",
                            "Cache-Control" to "no-store, no-cache, max-age=0"
                        ),
                        body = body,
                        sendBody = !isHead,
                        closeConnection = closeConnection
                    )
                    return
                }
                val totalSize = active.sizeBytes
                if (isHead) {
                    writeResponse(
                        output = output,
                        statusCode = 200,
                        reason = "OK",
                        headers = listOf(
                            "Accept-Ranges" to "bytes",
                            "Content-Type" to "application/octet-stream",
                            "Content-Length" to totalSize.toString()
                        ),
                        body = null,
                        sendBody = false,
                        closeConnection = closeConnection,
                        explicitContentLength = true
                    )
                    return
                }

                val rangeHeader = headers["range"]
                if (rangeHeader != null && rangeHeader.startsWith("bytes=", ignoreCase = true)) {
                    val spec = rangeHeader.substringAfter('=').trim()
                    val lastValid = (totalSize - 1L).coerceAtLeast(0L)
                    val safeStart: Long
                    val safeEnd: Long
                    if (spec.startsWith("-")) {
                        val suffix = spec.removePrefix("-").toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        safeStart = (totalSize - suffix).coerceIn(0L, lastValid)
                        safeEnd = lastValid
                    } else {
                        val rangeParts = spec.split("-")
                        val start = rangeParts.getOrNull(0)?.toLongOrNull() ?: 0L
                        val requestedEnd = rangeParts.getOrNull(1)?.toLongOrNull() ?: lastValid
                        safeStart = start.coerceIn(0L, lastValid)
                        safeEnd = requestedEnd.coerceIn(safeStart, lastValid)
                    }
                    val length = (safeEnd - safeStart + 1L).toInt().coerceAtLeast(0)
                    val bytes = readRange(active, safeStart, length)
                    val endByte = (safeStart + bytes.size - 1L).coerceAtLeast(safeStart)
                    writeResponse(
                        output = output,
                        statusCode = 206,
                        reason = "Partial Content",
                        headers = listOf(
                            "Accept-Ranges" to "bytes",
                            "Cache-Control" to "public, max-age=86400",
                            "Content-Type" to "application/octet-stream",
                            "Content-Range" to "bytes $safeStart-$endByte/$totalSize"
                        ),
                        body = bytes,
                        sendBody = true,
                        closeConnection = closeConnection
                    )
                } else {
                    val maxDirect = totalSize.coerceAtMost(4 * 1024 * 1024).toInt()
                    val bytes = readRange(active, 0L, maxDirect)
                    writeResponse(
                        output = output,
                        statusCode = 200,
                        reason = "OK",
                        headers = listOf(
                            "Accept-Ranges" to "bytes",
                            "Cache-Control" to "public, max-age=86400",
                            "Content-Type" to "application/octet-stream"
                        ),
                        body = bytes,
                        sendBody = true,
                        closeConnection = closeConnection
                    )
                }
            }

            // /glyphs/{fontstack}/{range}.pbf
            segments.size == 3 && segments[0] == "glyphs" -> {
                val fontstack = segments[1].ifBlank { "Noto Sans Regular" }
                val rangeStr = segments[2].removeSuffix(".pbf").ifBlank { "0-255" }
                val cacheKey = "$fontstack|$rangeStr"
                val pbfBytes = glyphCache.getOrPut(cacheKey) {
                    loadBundledGlyphPbf(rangeStr)
                        ?: OfflineGlyphPbfGenerator.generateRangePbf(fontstack, rangeStr)
                }
                writeResponse(
                    output = output,
                    statusCode = 200,
                    reason = "OK",
                    headers = listOf(
                        "Content-Type" to "application/octet-stream",
                        "Cache-Control" to "public, max-age=86400"
                    ),
                    body = pbfBytes,
                    sendBody = !isHead,
                    closeConnection = closeConnection
                )
            }

            else -> {
                writeResponse(
                    output = output,
                    statusCode = 404,
                    reason = "Not Found",
                    headers = emptyList(),
                    body = ByteArray(0),
                    sendBody = !isHead,
                    closeConnection = closeConnection
                )
            }
        }
    }

    private fun readHttpLine(input: InputStream): String? {
        val sb = StringBuilder(128)
        var b = input.read()
        if (b == -1) return null
        while (b != -1 && b != '\n'.code) {
            if (b != '\r'.code && sb.length < 8192) {
                sb.append(b.toChar())
            }
            b = input.read()
        }
        return sb.toString()
    }

    private fun writeResponse(
        output: OutputStream,
        statusCode: Int,
        reason: String,
        headers: List<Pair<String, String>>,
        body: ByteArray?,
        sendBody: Boolean,
        closeConnection: Boolean,
        explicitContentLength: Boolean = false
    ) {
        val sb = StringBuilder(256)
        sb.append("HTTP/1.1 ").append(statusCode).append(' ').append(reason).append("\r\n")
        for ((k, v) in headers) {
            sb.append(k).append(": ").append(v).append("\r\n")
        }
        if (statusCode != 204 && !explicitContentLength) {
            sb.append("Content-Length: ").append(body?.size ?: 0).append("\r\n")
        }
        sb.append("Connection: ").append(if (closeConnection) "close" else "keep-alive").append("\r\n")
        sb.append("\r\n")
        output.write(sb.toString().toByteArray(Charsets.US_ASCII))
        if (sendBody && body != null && body.isNotEmpty()) {
            output.write(body)
        }
    }

    private fun loadBundledGlyphPbf(rangeStr: String): ByteArray? {
        if (!rangeStr.matches(Regex("""\d+-\d+"""))) return null
        return runCatching {
            context.assets.open("fonts/$rangeStr.pbf").use { it.readBytes() }
        }.getOrNull()
    }

    private fun readRange(source: PmTilesBackingSource, offset: Long, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        return when (source) {
            is PmTilesBackingSource.InMemoryBytes -> {
                val safeStart = offset.toInt().coerceIn(0, source.bytes.size)
                val safeEnd = (safeStart + length).coerceIn(safeStart, source.bytes.size)
                source.bytes.copyOfRange(safeStart, safeEnd)
            }
            is PmTilesBackingSource.LocalFile -> {
                RandomAccessFile(source.file, "r").use { raf ->
                    val available = (raf.length() - offset).coerceAtLeast(0L)
                    val toRead = length.toLong().coerceAtMost(available).toInt()
                    if (toRead <= 0) return ByteArray(0)
                    val buf = ByteArray(toRead)
                    raf.seek(offset)
                    raf.readFully(buf)
                    buf
                }
            }
            is PmTilesBackingSource.SafUri -> synchronized(safReadLock) {
                val pfd = context.contentResolver.openFileDescriptor(source.uri, "r") ?: return ByteArray(0)
                ParcelFileDescriptor.AutoCloseInputStream(pfd).use { stream ->
                    stream.channel.use { channel ->
                        val buffer = ByteBuffer.allocate(length)
                        var pos = offset
                        while (buffer.hasRemaining()) {
                            val read = channel.read(buffer, pos)
                            if (read <= 0) break
                            pos += read
                        }
                        if (buffer.position() == length) {
                            buffer.array()
                        } else {
                            buffer.array().copyOf(buffer.position())
                        }
                    }
                }
            }
            is PmTilesBackingSource.AssetFd -> synchronized(safReadLock) {
                val afd = context.assets.openFd(source.assetName)
                afd.use { fd ->
                    java.io.FileInputStream(fd.fileDescriptor).use { fis ->
                        fis.channel.use { channel ->
                            val available = (source.sizeBytes - offset).coerceAtLeast(0L)
                            val toRead = length.toLong().coerceAtMost(available).toInt()
                            if (toRead <= 0) return ByteArray(0)
                            val buffer = ByteBuffer.allocate(toRead)
                            var pos = source.startOffset + offset
                            while (buffer.hasRemaining()) {
                                val read = channel.read(buffer, pos)
                                if (read <= 0) break
                                pos += read
                            }
                            if (buffer.position() == toRead) {
                                buffer.array()
                            } else {
                                buffer.array().copyOf(buffer.position())
                            }
                        }
                    }
                }
            }
        }
    }

    private fun readPrefix(channel: java.nio.channels.FileChannel): ByteArray {
        val len = channel.size().coerceAtMost(127L).toInt()
        val buf = ByteBuffer.allocate(len)
        channel.read(buf, 0L)
        return buf.array().copyOf(buf.position())
    }

    private fun parseHeaderObject(bytes: ByteArray, totalSize: Long): PmTilesHeader =
        parsePmTilesHeaderBytes(bytes, totalSize)

    fun stop() {
        synchronized(serverLock) {
            runCatching { serverSocket?.close() }
            serverSocket = null
            runCatching { acceptThread?.interrupt() }
            acceptThread = null
            runCatching { workerExecutor?.shutdownNow() }
            workerExecutor = null
            currentPort = 0
            currentSource = null
            currentIndex = null
        }
    }
}

/**
 * Generates valid Mapbox/MapLibre SDF `glyphs.pbf` protobuf blocks offline from Android Canvas
 * so street, town, river, and pin labels render crisply with zero internet connectivity.
 */
internal object OfflineGlyphPbfGenerator {

    private const val SDF_RADIUS = 6
    private const val SDF_PAD = 3
    private const val FONT_PX = 24f

    fun generateRangePbf(fontstack: String, rangeStr: String): ByteArray {
        val bounds = rangeStr.split("-")
        val start = bounds.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 65535) ?: 0
        val end = bounds.getOrNull(1)?.toIntOrNull()?.coerceIn(start, 65535) ?: 255

        val stackOut = ByteArrayOutputStream()
        writeStringField(stackOut, 1, fontstack)
        writeStringField(stackOut, 2, "$start-$end")

        // Rasterize ASCII & Latin-1 blocks offline; higher Unicode blocks return an empty valid fontstack
        if (start <= 255) {
            val isBold = fontstack.contains("Bold", ignoreCase = true)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = FONT_PX
                typeface = if (isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            val textBounds = Rect()
            val maxCode = min(end, 255)
            for (code in max(start, 32)..maxCode) {
                val glyphMsg = buildGlyphMessage(code, paint, textBounds)
                writeBytesField(stackOut, 3, glyphMsg)
            }
        }

        val rootOut = ByteArrayOutputStream()
        writeBytesField(rootOut, 1, stackOut.toByteArray())
        return rootOut.toByteArray()
    }

    private fun buildGlyphMessage(code: Int, paint: Paint, textBounds: Rect): ByteArray {
        val chStr = String(Character.toChars(code))
        val advance = ceil(paint.measureText(chStr)).toInt().coerceAtLeast(4)
        paint.getTextBounds(chStr, 0, chStr.length, textBounds)

        val gOut = ByteArrayOutputStream()
        writeVarintField(gOut, 1, code)

        val glyphW = textBounds.width()
        val glyphH = textBounds.height()
        if (glyphW > 0 && glyphH > 0) {
            val bmpW = glyphW + SDF_PAD * 2
            val bmpH = glyphH + SDF_PAD * 2
            val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ALPHA_8)
            val canvas = Canvas(bitmap)
            canvas.drawText(
                chStr,
                (SDF_PAD - textBounds.left).toFloat(),
                (SDF_PAD - textBounds.top).toFloat(),
                paint
            )
            val sdfBytes = computeSdf(bitmap, bmpW, bmpH)
            bitmap.recycle()

            // MapLibre glyph_pbf.cpp expects glyph width/height WITHOUT the 3px border,
            // and bitmap.size == (width + 6) * (height + 6).
            writeBytesField(gOut, 2, sdfBytes)
            writeVarintField(gOut, 3, glyphW)
            writeVarintField(gOut, 4, glyphH)
            writeSint32Field(gOut, 5, textBounds.left)
            writeSint32Field(gOut, 6, -(25 + textBounds.top))
        } else {
            writeVarintField(gOut, 3, 0)
            writeVarintField(gOut, 4, 0)
            writeSint32Field(gOut, 5, 0)
            writeSint32Field(gOut, 6, -25)
        }
        writeVarintField(gOut, 7, advance)
        return gOut.toByteArray()
    }

    private fun computeSdf(bitmap: Bitmap, w: Int, h: Int): ByteArray {
        val raw = ByteBuffer.allocate(w * h)
        bitmap.copyPixelsToBuffer(raw)
        val alpha = raw.array()
        val out = ByteArray(w * h)
        val radiusF = SDF_RADIUS.toFloat()

        for (y in 0 until h) {
            for (x in 0 until w) {
                val inside = (alpha[y * w + x].toInt() and 0xFF) >= 128
                var minDistSq = SDF_RADIUS * SDF_RADIUS + 1
                val y0 = max(0, y - SDF_RADIUS)
                val y1 = min(h - 1, y + SDF_RADIUS)
                val x0 = max(0, x - SDF_RADIUS)
                val x1 = min(w - 1, x + SDF_RADIUS)
                for (ny in y0..y1) {
                    val dy = ny - y
                    for (nx in x0..x1) {
                        val nInside = (alpha[ny * w + nx].toInt() and 0xFF) >= 128
                        if (nInside != inside) {
                            val dx = nx - x
                            val d2 = dx * dx + dy * dy
                            if (d2 < minDistSq) minDistSq = d2
                        }
                    }
                }
                val dist = min(radiusF, kotlin.math.sqrt(minDistSq.toFloat()))
                val norm = if (inside) {
                    0.75f + 0.25f * (dist / radiusF)
                } else {
                    0.75f - 0.75f * (dist / radiusF)
                }
                out[y * w + x] = floor(norm.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255).toByte()
            }
        }
        return out
    }

    private fun writeStringField(out: ByteArrayOutputStream, fieldNum: Int, value: String) {
        writeBytesField(out, fieldNum, value.toByteArray(Charsets.UTF_8))
    }

    private fun writeBytesField(out: ByteArrayOutputStream, fieldNum: Int, bytes: ByteArray) {
        writeVarint(out, (fieldNum shl 3) or 2)
        writeVarint(out, bytes.size)
        out.write(bytes)
    }

    private fun writeVarintField(out: ByteArrayOutputStream, fieldNum: Int, value: Int) {
        writeVarint(out, (fieldNum shl 3) or 0)
        writeVarint(out, value)
    }

    private fun writeSint32Field(out: ByteArrayOutputStream, fieldNum: Int, value: Int) {
        writeVarint(out, (fieldNum shl 3) or 0)
        val zigZag = (value shl 1) xor (value shr 31)
        writeVarint(out, zigZag)
    }

    private fun writeVarint(out: ByteArrayOutputStream, v: Int) {
        var x = v
        while ((x and -0x80) != 0) {
            out.write((x and 0x7F) or 0x80)
            x = x ushr 7
        }
        out.write(x and 0x7F)
    }
}
