package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.geo.GeoMath
import com.example.geo.LatLngPoint
import com.example.location.GpsTelemetry
import com.example.ui.theme.FiberEmerald
import com.example.ui.theme.InterFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.viewmodel.MainUiState
import com.example.viewmodel.OtdrSession
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Single consolidated top-left Liquid Glass micro-pill:
 * GPS Accuracy + Service Area Name (auto-hides smoothly when panning/zooming on the map).
 */
@Composable
fun TopGlassMicroPill(
    state: MainUiState,
    onStatusClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gps = state.gpsTelemetry
    val serviceName = if (state.settings.serviceArea.isConfigured) {
        state.settings.serviceArea.areaName.ifBlank { "Home Area" }
    } else {
        "Philippines"
    }
    val gpsLabel = when {
        gps.hasGpsFix && gps.accuracyMeters > 0f -> "±${gps.accuracyMeters.roundToInt()}m"
        gps.hasGpsFix -> "GPS"
        else -> "No GPS"
    }
    val dotColor = if (gps.hasGpsFix) FiberEmerald else SignalAmber

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = 0.85.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onStatusClick)
            .testTag("top_glass_micro_pill")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.12f),
                            Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = gpsLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (gps.hasGpsFix) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "•",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
                Text(
                    text = serviceName,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = InterFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 156.dp)
                )
            }
        }
    }
}

/**
 * Compact OTDR Live Countdown Pill pinned at top during OtdrDriveMode — remains visible even while
 * panning/zooming the map.
 */
@Composable
fun OtdrLiveCountdownPill(
    otdr: OtdrSession,
    gps: GpsTelemetry,
    onBack: () -> Unit,
    showExitButton: Boolean = true,
    modifier: Modifier = Modifier
) {
    val pts = otdr.route.vertices.map { LatLngPoint(it.latitude, it.longitude) }
    val snap = if (gps.latitude != null && gps.longitude != null) {
        GeoMath.projectPointOntoPolyline(LatLngPoint(gps.latitude, gps.longitude), pts)
    } else null

    val offRoute = snap != null && snap.distanceMeters > 60.0
    val currentChainage = snap?.chainageMeters
    val deltaMeters = currentChainage?.let { abs(otdr.targetPhysicalMetersFromStart - it) }
    val atFault = deltaMeters != null && deltaMeters <= 12.0

    val currentMarkText = currentChainage?.let { GeoMath.formatCompactMeters(it) } ?: "No GPS"
    val aheadText = when {
        currentChainage == null -> "TARGET ${GeoMath.formatCompactMeters(otdr.targetPhysicalMetersFromStart)}"
        atFault -> "0 m STOP HERE"
        currentChainage < otdr.targetPhysicalMetersFromStart -> "${GeoMath.formatCompactMeters(deltaMeters ?: 0.0)} AHEAD"
        else -> "${GeoMath.formatCompactMeters(deltaMeters ?: 0.0)} PAST"
    }

    val accentColor = if (atFault) FiberEmerald else MaterialTheme.colorScheme.error

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.72f)),
        tonalElevation = 5.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .heightIn(min = 48.dp)
            .widthIn(max = 560.dp)
            .testTag("otdr_live_countdown_pill")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(
                start = if (showExitButton) 2.dp else 12.dp,
                end = 12.dp,
                top = 4.dp,
                bottom = 4.dp
            )
        ) {
            if (showExitButton) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBack)
                        .testTag("top_otdr_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Exit OTDR",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Default.Timeline,
                    contentDescription = "OTDR Active",
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }

            ColorSwatchDot(otdr.route.route.colorHex, size = 10.dp)

            Text(
                text = currentMarkText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )

            Text(
                text = "•",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.16f)
            ) {
                Text(
                    text = aheadText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            if (offRoute && snap != null) {
                Text(
                    text = "OFF +${GeoMath.formatCompactMeters(snap.distanceMeters)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    softWrap = false
                )
            } else if (otdr.insideLoopLabel != null) {
                Text(
                    text = otdr.insideLoopLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = Color(0xFF9D4EDD),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 72.dp)
                )
            }
        }
    }
}
