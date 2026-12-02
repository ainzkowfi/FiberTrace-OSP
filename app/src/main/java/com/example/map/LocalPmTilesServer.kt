package com.example.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.os.ParcelFileDescriptor
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.head
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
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
    val tileType: Int = 1
) {
    fun contains(lat: Double, lng: Double): Boolean =
        lat in (minLat - 0.15)..(maxLat + 0.15) && lng in (minLng - 0.15)..(maxLng + 0.15)

    fun toViewportBounds(offsetFraction: Double = 0.50): MapViewportBounds {
        val latSpan = (maxLat - minLat).coerceAtLeast(0.05)
        val lngSpan = (maxLng - minLng).coerceAtLeast(0.05)
        val latOffset = (latSpan * offsetFraction).coerceAtLeast(0.05)
        val lngOffset = (lngSpan * offsetFraction).coerceAtLeast(0.05)
        val isRegionalExtract = latSpan < 3.5 && lngSpan < 3.5
        val effectiveMinZoom = max(minZoom.toDouble(), if (isRegionalExtract) 8.3 else 5.0)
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

private data class PmTilesHeader(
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

private data class PmTilesDirEntry(
    val tileId: Long,
    val offset: Long,
    val length: Int,
    val runLength: Int
)

private class PmTilesArchiveIndex(
    val header: PmTilesHeader,
    private val rootEntries: List<PmTilesDirEntry>,
    private val source: PmTilesBackingSource,
    private val readRangeFn: (PmTilesBackingSource, Long, Int) -> ByteArray
) {
    private val leafCache = ConcurrentHashMap<Long, List<PmTilesDirEntry>>()

    fun readTileBytes(z: Int, x: Int, y: Int): ByteArray? {
        if (z < 0 || z > 22) return null
        val n = 1 shl z
        if (x < 0 || x >= n || y < 0 || y >= n) return null
        val targetId = zxyToTileId(z, x, y)
        val entry = findTileEntry(rootEntries, targetId, depth = 0) ?: return null
        if (entry.length <= 0) return null
        val raw = readRangeFn(source, header.tileDataOffset + entry.offset, entry.length)
        if (raw.isEmpty()) return null
        return when (header.tileCompression) {
            1 -> raw
            2 -> gunzip(raw)
            else -> raw
        }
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

private sealed interface PmTilesBackingSource {
    val sizeBytes: Long

    data class InMemoryBytes(val bytes: ByteArray) : PmTilesBackingSource {
        override val sizeBytes: Long get() = bytes.size.toLong()
    }

    data class LocalFile(val file: File, override val sizeBytes: Long) : PmTilesBackingSource

    data class SafUri(val uri: Uri, override val sizeBytes: Long) : PmTilesBackingSource
}

/**
 * Embedded lightweight Ktor CIO localhost server handling:
 * 1) Direct O(log N) MVT vector tile serving (`/tiles/{token}/{z}/{x}/{y}.pbf`) from PMTiles v3
 *    so MapLibre has explicit `minzoom`/`maxzoom`/`bounds` and zero partial HTTP Range stalls
 *    when zooming deep.
 * 2) HTTP Range byte requests (`206 Partial Content`) on `/maps/{token}` for PMTiles v3 fallback
 *    or archives using alternative tile compression.
 * 3) 100% offline Mapbox/MapLibre SDF vector font glyph PBFs (`/glyphs/{fontstack}/{range}.pbf`).
 */
class LocalPmTilesServer(private val context: Context) {

    private var server: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null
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

    suspend fun startWithAsset(assetName: String, routeToken: String): PmTilesMetadata = withContext(Dispatchers.IO) {
        val assetBytes = context.assets.open(assetName).use { it.readBytes() }
        val header = parseHeaderObject(assetBytes, assetBytes.size.toLong())
        val source = if (assetBytes.size <= 16 * 1024 * 1024) {
            PmTilesBackingSource.InMemoryBytes(assetBytes)
        } else {
            val dir = File(context.filesDir, "offline_maps").apply { mkdirs() }
            val cached = File(dir, assetName)
            if (!cached.exists() || cached.length() != assetBytes.size.toLong()) {
                cached.writeBytes(assetBytes)
            }
            PmTilesBackingSource.LocalFile(cached, cached.length())
        }
        val index = PmTilesArchiveIndex.buildOrNull(header, source, ::readRange)
        ensureServerStarted(source, index, routeToken)
        header.metadata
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
        header.metadata
    }

    private suspend fun ensureServerStarted(
        source: PmTilesBackingSource,
        index: PmTilesArchiveIndex?,
        routeToken: String
    ) {
        currentSource = source
        currentIndex = index
        currentPathToken = routeToken

        if (server != null && currentPort > 0) {
            return
        }

        val engine = embeddedServer(CIO, host = "127.0.0.1", port = 0) {
            routing {
                get("/tiles/{token}/{z}/{x}/{y}.pbf") {
                    val activeIndex = currentIndex
                    val reqToken = call.parameters["token"]
                    if (activeIndex == null || reqToken != currentPathToken) {
                        call.respond(HttpStatusCode.NoContent)
                        return@get
                    }
                    val z = call.parameters["z"]?.toIntOrNull()
                    val x = call.parameters["x"]?.toIntOrNull()
                    val y = call.parameters["y"]?.toIntOrNull()
                    if (z == null || x == null || y == null) {
                        call.respond(HttpStatusCode.BadRequest)
                        return@get
                    }
                    val tileBytes = activeIndex.readTileBytes(z, x, y)
                    if (tileBytes == null || tileBytes.isEmpty()) {
                        call.response.header(HttpHeaders.CacheControl, "public, max-age=86400")
                        call.respond(HttpStatusCode.NoContent)
                    } else {
                        call.response.header(HttpHeaders.CacheControl, "public, max-age=86400")
                        call.respondBytes(
                            bytes = tileBytes,
                            contentType = ContentType.Application.OctetStream,
                            status = HttpStatusCode.OK
                        )
                    }
                }
                head("/maps/{token}") {
                    val active = currentSource
                    if (active == null) {
                        call.respondText("No PMTiles loaded", status = HttpStatusCode.NotFound)
                        return@head
                    }
                    call.response.header(HttpHeaders.AcceptRanges, "bytes")
                    call.response.header(HttpHeaders.ContentLength, active.sizeBytes.toString())
                    call.respondText("", status = HttpStatusCode.OK)
                }
                get("/maps/{token}") {
                    val active = currentSource
                    if (active == null) {
                        call.respondText("No PMTiles loaded", status = HttpStatusCode.NotFound)
                        return@get
                    }
                    val totalSize = active.sizeBytes
                    val rangeHeader = call.request.headers[HttpHeaders.Range]
                    call.response.header(HttpHeaders.AcceptRanges, "bytes")
                    call.response.header(HttpHeaders.CacheControl, "public, max-age=86400")

                    if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                        val spec = rangeHeader.removePrefix("bytes=").trim()
                        val parts = spec.split("-")
                        val start = parts.getOrNull(0)?.toLongOrNull() ?: 0L
                        val requestedEnd = parts.getOrNull(1)?.toLongOrNull() ?: (totalSize - 1L)
                        val safeStart = start.coerceIn(0L, (totalSize - 1L).coerceAtLeast(0L))
                        val safeEnd = requestedEnd.coerceIn(safeStart, (totalSize - 1L).coerceAtLeast(0L))
                        val length = (safeEnd - safeStart + 1L).toInt().coerceAtLeast(0)

                        val bytes = readRange(active, safeStart, length)
                        val endByte = (safeStart + bytes.size - 1L).coerceAtLeast(safeStart)
                        call.response.header(
                            HttpHeaders.ContentRange,
                            "bytes $safeStart-$endByte/$totalSize"
                        )
                        call.respondBytes(
                            bytes = bytes,
                            contentType = ContentType.Application.OctetStream,
                            status = HttpStatusCode.PartialContent
                        )
                    } else {
                        val maxDirect = totalSize.coerceAtMost(4 * 1024 * 1024).toInt()
                        val bytes = readRange(active, 0L, maxDirect)
                        call.respondBytes(
                            bytes = bytes,
                            contentType = ContentType.Application.OctetStream,
                            status = HttpStatusCode.OK
                        )
                    }
                }
                get("/glyphs/{fontstack}/{range}.pbf") {
                    val fontstack = call.parameters["fontstack"] ?: "Noto Sans Regular"
                    val rangeStr = call.parameters["range"] ?: "0-255"
                    val cacheKey = "$fontstack|$rangeStr"
                    val pbfBytes = glyphCache.getOrPut(cacheKey) {
                        loadBundledGlyphPbf(rangeStr)
                            ?: OfflineGlyphPbfGenerator.generateRangePbf(fontstack, rangeStr)
                    }
                    call.response.header(HttpHeaders.CacheControl, "public, max-age=86400")
                    call.respondBytes(
                        bytes = pbfBytes,
                        contentType = ContentType.Application.OctetStream,
                        status = HttpStatusCode.OK
                    )
                }
            }
        }.start(wait = false)

        server = engine
        val resolvedConnectors = engine.engine.resolvedConnectors()
        currentPort = resolvedConnectors.firstOrNull()?.port ?: 0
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
        }
    }

    private fun readPrefix(channel: java.nio.channels.FileChannel): ByteArray {
        val len = channel.size().coerceAtMost(127L).toInt()
        val buf = ByteBuffer.allocate(len)
        channel.read(buf, 0L)
        return buf.array().copyOf(buf.position())
    }

    private fun parseHeaderObject(bytes: ByteArray, totalSize: Long): PmTilesHeader {
        val fallbackMeta = PmTilesMetadata(8, 13, 7.75, 125.00, 9.32, 126.45, 9, 8.5350, 125.7550, totalSize)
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

    fun stop() {
        runCatching { server?.stop(100, 300) }
        server = null
        currentPort = 0
        currentSource = null
        currentIndex = null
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
