package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.db.AssetType
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Single source of truth for AssetType marker colors and geometric silhouettes,
 * shared across MapLibre bitmaps and Jetpack Compose UI surfaces.
 */
object AssetPinVisuals {
    fun colorHex(type: AssetType): String = when (type) {
        AssetType.OLT -> "#00E5FF"
        AssetType.NAP -> "#00E676"
        AssetType.SPLICE_CLOSURE -> "#FFB300"
        AssetType.POLE -> "#3B82F6"
        AssetType.SLACK_COIL -> "#9D4EDD"
        AssetType.ROUTER -> "#EC4899"
    }

    fun colorInt(type: AssetType): Int = android.graphics.Color.parseColor(colorHex(type))

    fun composeColor(type: AssetType): Color = when (type) {
        AssetType.OLT -> Color(0xFF00E5FF)
        AssetType.NAP -> Color(0xFF00E676)
        AssetType.SPLICE_CLOSURE -> Color(0xFFFFB300)
        AssetType.POLE -> Color(0xFF3B82F6)
        AssetType.SLACK_COIL -> Color(0xFF9D4EDD)
        AssetType.ROUTER -> Color(0xFFEC4899)
    }

    fun shapeName(type: AssetType): String = when (type) {
        AssetType.OLT -> "5-Point Star"
        AssetType.NAP -> "Square"
        AssetType.SPLICE_CLOSURE -> "Diamond"
        AssetType.POLE -> "Triangle"
        AssetType.SLACK_COIL -> "Coil Ring"
        AssetType.ROUTER -> "Hexagon"
    }

    fun fromName(assetTypeName: String): AssetType =
        AssetType.entries.find { it.name == assetTypeName } ?: AssetType.POLE
}

@Composable
fun AssetPinShapeIcon(
    type: AssetType,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    showOutline: Boolean = true
) {
    val fillColor = AssetPinVisuals.composeColor(type)
    val rimColor = Color.White
    val darkHairline = Color(0x6E0B111E)
    val semanticsLabel = "${type.label} (${AssetPinVisuals.shapeName(type)})"

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = semanticsLabel }
    ) {
        val minDim = min(this.size.width, this.size.height)
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val strokeW = (minDim * 0.11f).coerceAtLeast(1.5f)
        val hairW = strokeW + (minDim * 0.05f)

        val whiteStroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val darkStroke = Stroke(width = hairW, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (type) {
            AssetType.OLT -> {
                val outerR = minDim * 0.44f
                val innerR = minDim * 0.20f
                val path = Path().apply {
                    for (i in 0 until 10) {
                        val r = if (i % 2 == 0) outerR else innerR
                        val angle = Math.toRadians((36.0 * i) - 90.0)
                        val x = cx + (r * cos(angle)).toFloat()
                        val y = cy + (r * sin(angle)).toFloat()
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                if (showOutline) drawPath(path, darkHairline, style = darkStroke)
                drawPath(path, fillColor, style = Fill)
                if (showOutline) drawPath(path, rimColor, style = Stroke(width = strokeW * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            AssetType.NAP -> {
                val half = minDim * 0.34f
                val topLeft = Offset(cx - half, cy - half)
                val rectSize = Size(half * 2f, half * 2f)
                val corner = CornerRadius(minDim * 0.12f, minDim * 0.12f)
                if (showOutline) drawRoundRect(darkHairline, topLeft, rectSize, corner, style = darkStroke)
                drawRoundRect(fillColor, topLeft, rectSize, corner, style = Fill)
                if (showOutline) drawRoundRect(rimColor, topLeft, rectSize, corner, style = whiteStroke)
            }

            AssetType.SPLICE_CLOSURE -> {
                val r = minDim * 0.39f
                val path = Path().apply {
                    moveTo(cx, cy - r)
                    lineTo(cx + r, cy)
                    lineTo(cx, cy + r)
                    lineTo(cx - r, cy)
                    close()
                }
                if (showOutline) drawPath(path, darkHairline, style = darkStroke)
                drawPath(path, fillColor, style = Fill)
                if (showOutline) drawPath(path, rimColor, style = whiteStroke)
            }

            AssetType.POLE -> {
                val topY = cy - minDim * 0.38f
                val bottomY = cy + minDim * 0.32f
                val halfBase = minDim * 0.38f
                val path = Path().apply {
                    moveTo(cx, topY)
                    lineTo(cx + halfBase, bottomY)
                    lineTo(cx - halfBase, bottomY)
                    close()
                }
                if (showOutline) drawPath(path, darkHairline, style = darkStroke)
                drawPath(path, fillColor, style = Fill)
                if (showOutline) drawPath(path, rimColor, style = whiteStroke)
            }

            AssetType.SLACK_COIL -> {
                val radius = minDim * 0.31f
                val coreW = minDim * 0.17f
                val whiteRingW = coreW + strokeW * 1.15f
                val darkRingW = whiteRingW + minDim * 0.05f
                if (showOutline) {
                    drawCircle(darkHairline, radius = radius, center = Offset(cx, cy), style = Stroke(width = darkRingW))
                    drawCircle(rimColor, radius = radius, center = Offset(cx, cy), style = Stroke(width = whiteRingW))
                }
                drawCircle(fillColor, radius = radius, center = Offset(cx, cy), style = Stroke(width = coreW))
            }

            AssetType.ROUTER -> {
                val r = minDim * 0.38f
                val path = Path().apply {
                    for (i in 0 until 6) {
                        val angle = Math.toRadians((60.0 * i) - 30.0)
                        val x = cx + (r * cos(angle)).toFloat()
                        val y = cy + (r * sin(angle)).toFloat()
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                if (showOutline) drawPath(path, darkHairline, style = darkStroke)
                drawPath(path, fillColor, style = Fill)
                if (showOutline) drawPath(path, rimColor, style = whiteStroke)
            }
        }
    }
}
