package com.example.sync

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class QrPacketSet(
    val frames: List<String>,
    val compressedBytesCount: Int,
    val rawJsonBytesCount: Int,
    val isAnimated: Boolean
)

sealed interface SyncDecodeResult {
    data class Success(val bundle: SyncBundle) : SyncDecodeResult
    data class UnsupportedSchema(
        val incomingSchemaVersion: Int,
        val supportedSchemaVersion: Int
    ) : SyncDecodeResult
    data class Invalid(val message: String) : SyncDecodeResult
}

data class QrScanProgress(
    val transferId: String? = null,
    val receivedCount: Int = 0,
    val totalCount: Int = 0,
    val completedBundle: SyncBundle? = null,
    val unsupportedSchemaVersion: Int? = null,
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() = if (totalCount <= 0) 0f else (receivedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
}

object QrSyncEngine {

    const val SUPPORTED_SCHEMA_VERSION = 1
    private const val MAX_CHUNK_CHARS = 950
    private const val STATIC_THRESHOLD_CHARS = 1650
    private const val B64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val adapter = moshi.adapter(SyncBundle::class.java)
    private val headerMapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    fun toJson(bundle: SyncBundle): String = adapter.toJson(bundle)

    fun fromJson(json: String): SyncBundle? = (decodeJsonChecked(json) as? SyncDecodeResult.Success)?.bundle

    fun decodeJsonChecked(json: String): SyncDecodeResult {
        val trimmed = json.trim()
        if (!trimmed.startsWith("{")) {
            return SyncDecodeResult.Invalid("Invalid sync JSON format")
        }

        val rawMap = runCatching { headerMapAdapter.fromJson(trimmed) }.getOrNull()
            ?: return SyncDecodeResult.Invalid("Invalid sync JSON format")

        val incomingSchema = when (val rawSchema = rawMap["schemaVersion"]) {
            is Number -> rawSchema.toInt()
            is String -> rawSchema.trim().toIntOrNull() ?: SUPPORTED_SCHEMA_VERSION
            else -> SUPPORTED_SCHEMA_VERSION
        }
        if (incomingSchema > SUPPORTED_SCHEMA_VERSION) {
            return SyncDecodeResult.UnsupportedSchema(
                incomingSchemaVersion = incomingSchema,
                supportedSchemaVersion = SUPPORTED_SCHEMA_VERSION
            )
        }

        val bundle = runCatching { adapter.fromJson(trimmed) }.getOrNull()
            ?: return SyncDecodeResult.Invalid("Unable to parse sync bundle")

        if (bundle.schemaVersion > SUPPORTED_SCHEMA_VERSION) {
            return SyncDecodeResult.UnsupportedSchema(
                incomingSchemaVersion = bundle.schemaVersion,
                supportedSchemaVersion = SUPPORTED_SCHEMA_VERSION
            )
        }
        return SyncDecodeResult.Success(bundle)
    }

    fun encodeToQrPackets(bundle: SyncBundle): QrPacketSet {
        val json = toJson(bundle)
        val rawBytes = json.toByteArray(Charsets.UTF_8)
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { gzip ->
            gzip.write(rawBytes)
        }
        val compressed = bos.toByteArray()
        val b64 = encodeBase64(compressed)
        val crc = crc32Hex(b64)

        return if (b64.length <= STATIC_THRESHOLD_CHARS) {
            QrPacketSet(
                frames = listOf("FT0|$crc|$b64"),
                compressedBytesCount = compressed.size,
                rawJsonBytesCount = rawBytes.size,
                isAnimated = false
            )
        } else {
            val transferId = Integer.toHexString((System.currentTimeMillis() and 0xFFFF).toInt()).uppercase()
            val chunks = b64.chunked(MAX_CHUNK_CHARS)
            val total = chunks.size
            val packets = chunks.mapIndexed { idx, chunk ->
                "FT1|$transferId|${idx + 1}/$total|$crc|$chunk"
            }
            QrPacketSet(
                frames = packets,
                compressedBytesCount = compressed.size,
                rawJsonBytesCount = rawBytes.size,
                isAnimated = true
            )
        }
    }

    fun generateQrBitmap(content: String, sizePx: Int = 720): Bitmap {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (bitMatrix[x, y]) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }

    fun decodeCompressedPayload(base64Payload: String, expectedCrc: String? = null): SyncBundle? {
        return (decodeCompressedPayloadChecked(base64Payload, expectedCrc) as? SyncDecodeResult.Success)?.bundle
    }

    fun decodeCompressedPayloadChecked(base64Payload: String, expectedCrc: String? = null): SyncDecodeResult {
        if (expectedCrc != null && !crc32Hex(base64Payload).equals(expectedCrc, ignoreCase = true)) {
            return SyncDecodeResult.Invalid("QR checksum verification failed")
        }
        val json = runCatching {
            val compressed = decodeBase64(base64Payload)
            GZIPInputStream(ByteArrayInputStream(compressed)).bufferedReader(Charsets.UTF_8).use {
                it.readText()
            }
        }.getOrNull() ?: return SyncDecodeResult.Invalid("QR decompression failed")

        return decodeJsonChecked(json)
    }

    private fun encodeBase64(data: ByteArray): String {
        val out = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val hasB1 = i + 1 < data.size
            val hasB2 = i + 2 < data.size
            val b1 = if (hasB1) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) data[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(B64_ALPHABET[(triple ushr 18) and 0x3F])
            out.append(B64_ALPHABET[(triple ushr 12) and 0x3F])
            out.append(if (hasB1) B64_ALPHABET[(triple ushr 6) and 0x3F] else '=')
            out.append(if (hasB2) B64_ALPHABET[triple and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    private fun decodeBase64(input: String): ByteArray {
        val clean = input.filter { !it.isWhitespace() }
        if (clean.isEmpty()) return ByteArray(0)
        val out = ByteArrayOutputStream((clean.length * 3) / 4)
        var i = 0
        while (i + 3 < clean.length) {
            val c0 = B64_ALPHABET.indexOf(clean[i])
            val c1 = B64_ALPHABET.indexOf(clean[i + 1])
            val c2Char = clean[i + 2]
            val c3Char = clean[i + 3]
            val c2 = if (c2Char == '=') 0 else B64_ALPHABET.indexOf(c2Char)
            val c3 = if (c3Char == '=') 0 else B64_ALPHABET.indexOf(c3Char)
            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            out.write((triple ushr 16) and 0xFF)
            if (c2Char != '=') out.write((triple ushr 8) and 0xFF)
            if (c3Char != '=') out.write(triple and 0xFF)
            i += 4
        }
        return out.toByteArray()
    }

    private fun crc32Hex(input: String): String {
        val crc = CRC32()
        crc.update(input.toByteArray(Charsets.UTF_8))
        return java.lang.Long.toHexString(crc.value).uppercase().padStart(8, '0')
    }
}

class MultiFrameQrAssembler {
    private var activeTransferId: String? = null
    private var expectedTotal: Int = 0
    private var expectedCrc: String? = null
    private val chunks = mutableMapOf<Int, String>()

    fun reset() {
        activeTransferId = null
        expectedTotal = 0
        expectedCrc = null
        chunks.clear()
    }

    fun ingestFrame(rawValue: String): QrScanProgress {
        if (rawValue.startsWith("FT0|")) {
            val parts = rawValue.split("|", limit = 3)
            if (parts.size != 3) {
                return QrScanProgress(errorMessage = "Malformed static FiberTrace QR packet")
            }
            return when (val decoded = QrSyncEngine.decodeCompressedPayloadChecked(parts[2], parts[1])) {
                is SyncDecodeResult.Success -> QrScanProgress(
                    transferId = "STATIC",
                    receivedCount = 1,
                    totalCount = 1,
                    completedBundle = decoded.bundle
                )
                is SyncDecodeResult.UnsupportedSchema -> QrScanProgress(
                    transferId = "STATIC",
                    receivedCount = 1,
                    totalCount = 1,
                    unsupportedSchemaVersion = decoded.incomingSchemaVersion,
                    errorMessage = "Update FiberTrace-OSP to import schema v${decoded.incomingSchemaVersion}"
                )
                is SyncDecodeResult.Invalid -> QrScanProgress(
                    errorMessage = "QR checksum or decompression failed"
                )
            }
        }

        if (rawValue.startsWith("FT1|")) {
            val parts = rawValue.split("|", limit = 5)
            if (parts.size != 5) {
                return QrScanProgress(errorMessage = "Malformed multi-frame QR packet")
            }
            val transferId = parts[1]
            val fracParts = parts[2].split("/")
            val index = fracParts.getOrNull(0)?.toIntOrNull()
            val total = fracParts.getOrNull(1)?.toIntOrNull()
            val crc = parts[3]
            val data = parts[4]
            if (index == null || total == null || index < 1 || index > total) {
                return QrScanProgress(errorMessage = "Invalid QR frame sequence header")
            }

            if (activeTransferId != transferId || expectedTotal != total || expectedCrc != crc) {
                activeTransferId = transferId
                expectedTotal = total
                expectedCrc = crc
                chunks.clear()
            }
            chunks[index] = data

            if (chunks.size == total) {
                val combined = (1..total).joinToString("") { chunks[it].orEmpty() }
                return when (val decoded = QrSyncEngine.decodeCompressedPayloadChecked(combined, crc)) {
                    is SyncDecodeResult.Success -> QrScanProgress(
                        transferId = transferId,
                        receivedCount = total,
                        totalCount = total,
                        completedBundle = decoded.bundle
                    )
                    is SyncDecodeResult.UnsupportedSchema -> QrScanProgress(
                        transferId = transferId,
                        receivedCount = total,
                        totalCount = total,
                        unsupportedSchemaVersion = decoded.incomingSchemaVersion,
                        errorMessage = "Update FiberTrace-OSP to import schema v${decoded.incomingSchemaVersion}"
                    )
                    is SyncDecodeResult.Invalid -> QrScanProgress(
                        transferId = transferId,
                        receivedCount = chunks.size,
                        totalCount = total,
                        errorMessage = "Animated QR CRC verification failed; rescan"
                    )
                }
            }

            return QrScanProgress(
                transferId = transferId,
                receivedCount = chunks.size,
                totalCount = total
            )
        }

        // Fallback: plain JSON if someone pasted/encoded raw JSON
        return when (val decoded = QrSyncEngine.decodeJsonChecked(rawValue)) {
            is SyncDecodeResult.Success -> QrScanProgress(
                transferId = "JSON",
                receivedCount = 1,
                totalCount = 1,
                completedBundle = decoded.bundle
            )
            is SyncDecodeResult.UnsupportedSchema -> QrScanProgress(
                transferId = "JSON",
                receivedCount = 1,
                totalCount = 1,
                unsupportedSchemaVersion = decoded.incomingSchemaVersion,
                errorMessage = "Update FiberTrace-OSP to import schema v${decoded.incomingSchemaVersion}"
            )
            is SyncDecodeResult.Invalid -> QrScanProgress(
                transferId = activeTransferId,
                receivedCount = chunks.size,
                totalCount = expectedTotal,
                errorMessage = "Unrecognized QR format"
            )
        }
    }
}
