package com.example.map

import android.content.Context
import android.net.Uri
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
import java.io.FileDescriptor
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class PmTilesMetadata(
    val minZoom: Int,
    val maxZoom: Int,
    val centerZoom: Int,
    val centerLat: Double,
    val centerLng: Double,
    val fileSizeBytes: Long
)

private sealed interface PmTilesBackingSource {
    data class SafUri(val uri: Uri) : PmTilesBackingSource
    data class BundledAsset(val assetName: String, val startOffset: Long, val length: Long) : PmTilesBackingSource
}

/**
 * Embedded lightweight Ktor CIO localhost server handling HTTP Range byte requests
 * for both bundled `.pmtiles` assets (Agusan del Sur default) and user-imported
 * `.pmtiles` files via Android Storage Access Framework (SAF).
 */
class LocalPmTilesServer(private val context: Context) {

    private var server: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null
    private var currentSource: PmTilesBackingSource? = null
    private var currentPort: Int = 0
    private var currentPathToken: String = "map.pmtiles"
    private var fileSize: Long = 0L

    fun getActivePmtilesUrl(): String? =
        if (currentSource != null && currentPort > 0) {
            "http://127.0.0.1:$currentPort/maps/$currentPathToken"
        } else null

    suspend fun inspectUri(uri: Uri): PmTilesMetadata = withContext(Dispatchers.IO) {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("Unable to open PMTiles file descriptor")
        pfd.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).channel.use { channel ->
                parseHeaderFromChannel(channel, 0L, channel.size())
            }
        }
    }

    suspend fun startWithAsset(assetName: String, routeToken: String): PmTilesMetadata = withContext(Dispatchers.IO) {
        val afd = context.assets.openFd(assetName)
        val startOffset = afd.startOffset
        val declaredLength = afd.declaredLength
        val meta = afd.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).channel.use { channel ->
                parseHeaderFromChannel(channel, startOffset, declaredLength)
            }
        }
        val source = PmTilesBackingSource.BundledAsset(assetName, startOffset, declaredLength)
        ensureServerStarted(source, meta.fileSizeBytes, routeToken)
        meta
    }

    suspend fun startWithUri(uri: Uri, routeToken: String): PmTilesMetadata = withContext(Dispatchers.IO) {
        val meta = inspectUri(uri)
        val source = PmTilesBackingSource.SafUri(uri)
        ensureServerStarted(source, meta.fileSizeBytes, routeToken)
        meta
    }

    private suspend fun ensureServerStarted(
        source: PmTilesBackingSource,
        sizeBytes: Long,
        routeToken: String
    ) {
        currentSource = source
        fileSize = sizeBytes
        currentPathToken = routeToken

        if (server != null && currentPort > 0) {
            return
        }

        val engine = embeddedServer(CIO, host = "127.0.0.1", port = 0) {
            routing {
                head("/maps/{token}") {
                    call.response.header(HttpHeaders.AcceptRanges, "bytes")
                    call.response.header(HttpHeaders.ContentLength, fileSize.toString())
                    call.respondText("", status = HttpStatusCode.OK)
                }
                get("/maps/{token}") {
                    val active = currentSource
                    if (active == null) {
                        call.respondText("No PMTiles loaded", status = HttpStatusCode.NotFound)
                        return@get
                    }
                    val rangeHeader = call.request.headers[HttpHeaders.Range]
                    call.response.header(HttpHeaders.AcceptRanges, "bytes")

                    if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                        val spec = rangeHeader.removePrefix("bytes=").trim()
                        val parts = spec.split("-")
                        val start = parts.getOrNull(0)?.toLongOrNull() ?: 0L
                        val requestedEnd = parts.getOrNull(1)?.toLongOrNull() ?: (fileSize - 1L)
                        val safeStart = start.coerceIn(0L, (fileSize - 1L).coerceAtLeast(0L))
                        val safeEnd = requestedEnd.coerceIn(safeStart, (fileSize - 1L).coerceAtLeast(0L))
                        val length = (safeEnd - safeStart + 1L).toInt().coerceAtLeast(0)

                        val bytes = readRange(active, safeStart, length)
                        val endByte = (safeStart + bytes.size - 1L).coerceAtLeast(safeStart)
                        call.response.header(
                            HttpHeaders.ContentRange,
                            "bytes $safeStart-$endByte/$fileSize"
                        )
                        call.respondBytes(
                            bytes = bytes,
                            contentType = ContentType.Application.OctetStream,
                            status = HttpStatusCode.PartialContent
                        )
                    } else {
                        val maxDirect = fileSize.coerceAtMost(4 * 1024 * 1024).toInt()
                        val bytes = readRange(active, 0L, maxDirect)
                        call.respondBytes(
                            bytes = bytes,
                            contentType = ContentType.Application.OctetStream,
                            status = HttpStatusCode.OK
                        )
                    }
                }
            }
        }.start(wait = false)

        server = engine
        val resolvedConnectors = engine.engine.resolvedConnectors()
        currentPort = resolvedConnectors.firstOrNull()?.port ?: 0
    }

    private fun readRange(source: PmTilesBackingSource, offset: Long, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        return when (source) {
            is PmTilesBackingSource.SafUri -> {
                context.contentResolver.openFileDescriptor(source.uri, "r")?.use { pfd ->
                    readFromFd(pfd.fileDescriptor, offset, length)
                } ?: ByteArray(0)
            }
            is PmTilesBackingSource.BundledAsset -> {
                val clampedLen = length.toLong().coerceAtMost((source.length - offset).coerceAtLeast(0L)).toInt()
                if (clampedLen <= 0) return ByteArray(0)
                context.assets.openFd(source.assetName).use { afd ->
                    readFromFd(afd.fileDescriptor, afd.startOffset + offset, clampedLen)
                }
            }
        }
    }

    private fun readFromFd(fd: FileDescriptor, absoluteOffset: Long, length: Int): ByteArray {
        FileInputStream(fd).channel.use { channel ->
            val buffer = ByteBuffer.allocate(length)
            var pos = absoluteOffset
            while (buffer.hasRemaining()) {
                val read = channel.read(buffer, pos)
                if (read <= 0) break
                pos += read
            }
            return if (buffer.position() == length) {
                buffer.array()
            } else {
                buffer.array().copyOf(buffer.position())
            }
        }
    }

    private fun parseHeaderFromChannel(
        channel: java.nio.channels.FileChannel,
        baseOffset: Long,
        totalSize: Long
    ): PmTilesMetadata {
        val headerBuf = ByteBuffer.allocate(127).order(ByteOrder.LITTLE_ENDIAN)
        channel.read(headerBuf, baseOffset)
        headerBuf.flip()
        if (headerBuf.remaining() < 127) {
            return PmTilesMetadata(6, 12, 9, 8.5200, 125.9153, totalSize)
        }
        val magic = ByteArray(7)
        headerBuf.get(magic)
        val magicStr = String(magic, Charsets.US_ASCII)
        val version = headerBuf.get().toInt() and 0xFF
        if (magicStr != "PMTiles" || version != 3) {
            return PmTilesMetadata(6, 12, 9, 8.5200, 125.9153, totalSize)
        }
        headerBuf.position(100)
        val minZoom = headerBuf.get().toInt() and 0xFF
        val maxZoom = headerBuf.get().toInt() and 0xFF
        headerBuf.position(118)
        val centerZoom = headerBuf.get().toInt() and 0xFF
        val centerLonE7 = headerBuf.int
        val centerLatE7 = headerBuf.int
        return PmTilesMetadata(
            minZoom = minZoom,
            maxZoom = maxZoom,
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
