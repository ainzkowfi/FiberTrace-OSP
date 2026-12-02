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
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.head
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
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
    val fileSizeBytes: Long
) {
    fun contains(lat: Double, lng: Double): Boolean =
        lat in (minLat - 0.15)..(maxLat + 0.15) && lng in (minLng - 0.15)..(maxLng + 0.15)

    fun toViewportBounds(offsetFraction: Double = 0.045): MapViewportBounds {
        val latSpan = (maxLat - minLat).coerceAtLeast(0.05)
        val lngSpan = (maxLng - minLng).coerceAtLeast(0.05)
        val latOffset = (latSpan * offsetFraction).coerceIn(0.015, 0.075)
        val lngOffset = (lngSpan * offsetFraction).coerceIn(0.015, 0.075)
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
 * 1) HTTP Range byte requests (`206 Partial Content`) for both bundled `.pmtiles` assets
 *    (Agusan del Sur default) and user-imported `.pmtiles` files via SAF.
 * 2) 100% offline Mapbox/MapLibre SDF vector font glyph PBFs (`/glyphs/{fontstack}/{range}.pbf`)
 *    rasterized on-device using Android Canvas so map labels render offline without internet.
 */
class LocalPmTilesServer(private val context: Context) {

    private var server: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null
    @Volatile
    private var currentSource: PmTilesBackingSource? = null
    @Volatile
    private var currentPort: Int = 0
    @Volatile
    private var currentPathToken: String = "map.pmtiles"

    private val glyphCache = ConcurrentHashMap<String, ByteArray>()

    fun getActivePmtilesUrl(): String? =
        if (currentSource != null && currentPort > 0) {
            "http://127.0.0.1:$currentPort/maps/$currentPathToken"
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
                parseHeaderFromBytes(readPrefix(channel), channel.size())
            }
        }
    }

    suspend fun startWithAsset(assetName: String, routeToken: String): PmTilesMetadata = withContext(Dispatchers.IO) {
        val assetBytes = context.assets.open(assetName).use { it.readBytes() }
        val meta = parseHeaderFromBytes(assetBytes, assetBytes.size.toLong())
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
        ensureServerStarted(source, routeToken)
        meta
    }

    suspend fun startWithUri(uri: Uri, routeToken: String): PmTilesMetadata = withContext(Dispatchers.IO) {
        val meta = inspectUri(uri)
        val source = PmTilesBackingSource.SafUri(uri, meta.fileSizeBytes)
        ensureServerStarted(source, routeToken)
        meta
    }

    private suspend fun ensureServerStarted(
        source: PmTilesBackingSource,
        routeToken: String
    ) {
        currentSource = source
        currentPathToken = routeToken

        if (server != null && currentPort > 0) {
            return
        }

        val engine = embeddedServer(CIO, host = "127.0.0.1", port = 0) {
            routing {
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
            is PmTilesBackingSource.SafUri -> {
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

    private fun parseHeaderFromBytes(bytes: ByteArray, totalSize: Long): PmTilesMetadata {
        if (bytes.size < 127) {
            return PmTilesMetadata(8, 13, 7.75, 125.00, 9.32, 126.45, 9, 8.5350, 125.7550, totalSize)
        }
        val headerBuf = ByteBuffer.wrap(bytes, 0, 127).order(ByteOrder.LITTLE_ENDIAN)
        val magic = ByteArray(7)
        headerBuf.get(magic)
        val magicStr = String(magic, Charsets.US_ASCII)
        val version = headerBuf.get().toInt() and 0xFF
        if (magicStr != "PMTiles" || version != 3) {
            return PmTilesMetadata(8, 13, 7.75, 125.00, 9.32, 126.45, 9, 8.5350, 125.7550, totalSize)
        }
        headerBuf.position(100)
        val minZoom = headerBuf.get().toInt() and 0xFF
        val maxZoom = headerBuf.get().toInt() and 0xFF
        val minLonE7 = headerBuf.int
        val minLatE7 = headerBuf.int
        val maxLonE7 = headerBuf.int
        val maxLatE7 = headerBuf.int
        val centerZoom = headerBuf.get().toInt() and 0xFF
        val centerLonE7 = headerBuf.int
        val centerLatE7 = headerBuf.int
        return PmTilesMetadata(
            minZoom = minZoom,
            maxZoom = maxZoom,
            minLat = minLatE7 / 1e7,
            minLng = minLonE7 / 1e7,
            maxLat = maxLatE7 / 1e7,
            maxLng = maxLonE7 / 1e7,
            centerZoom = centerZoom.coerceIn(minZoom, maxZoom),
            centerLat = centerLatE7 / 1e7,
            centerLng = centerLonE7 / 1e7,
            fileSizeBytes = totalSize
        )
    }

    fun stop() {
        runCatching { server?.stop(100, 300) }
        server = null
        currentPort = 0
        currentSource = null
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
