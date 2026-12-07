package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.AssetType
import com.example.geo.GeoMath
import com.example.geo.LatLngPoint
import com.example.location.GpsTelemetry
import com.example.ui.theme.FiberEmerald
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.viewmodel.MainUiState
import com.example.viewmodel.OtdrSession
import kotlin.math.abs

/**
 * Compact Liquid Glass top stats pill bar (Lines, Repairs, Pins, Loops).
 * Auto-hides smoothly when panning/zooming on the map; excludes GNSS telemetry.
 */
@Composable
fun CompactTopStatsPill(
    state: MainUiState,
    onStatClick: (TopStatModalKind) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val routesCount = state.routes.size
    val totalLineMeters = remember(state.routes) {
        state.routes.sumOf { details ->
            GeoMath.physicalToOpticalMeters(
                details.route.totalPhysicalMeters,
                details.route.slackPercent
            ) + details.totalLoopMeters
        }
    }
    val repairsCount = state.repairs.size
    val pinsCount = state.pins.size
    val loopsCount = remember(state.pins) {
        state.pins.count { it.assetType == AssetType.SLACK_COIL.name }
    }

    val linesLabel = if (totalLineMeters > 0.0) {
        "$routesCount · ${GeoMath.formatCompactMeters(totalLineMeters)}"
    } else {
        "$routesCount ${if (routesCount == 1) "Line" else "Lines"}"
    }

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        modifier = modifier
            .widthIn(max = 560.dp)
            .testTag("top_stats_bar")
    ) {
        Box(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.12f),
                        Color.Transparent
                    )
                )
            )
        ) {
            val pillScrollState = rememberScrollState()
            Row(
                modifier = Modifier
                    .mouseWheelHorizontalScroll(pillScrollState)
                    .horizontalScroll(pillScrollState)
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CompactTopStatChip(
                    icon = Icons.Default.Route,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    text = linesLabel,
                    contentDesc = "$routesCount fiber lines",
                    testTag = "stat_fiber_lines",
                    onClick = { onStatClick(TopStatModalKind.LINES) }
                )
                CompactTopStatChip(
                    icon = Icons.Default.Build,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    text = "$repairsCount ${if (repairsCount == 1) "Rep" else "Reps"}",
                    contentDesc = "$repairsCount repairs",
                    testTag = "stat_repairs",
                    onClick = { onStatClick(TopStatModalKind.REPAIRS) }
                )
                CompactTopStatChip(
                    icon = Icons.Default.Place,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    text = "$pinsCount ${if (pinsCount == 1) "Pin" else "Pins"}",
                    contentDesc = "$pinsCount pins",
                    testTag = "stat_pins",
                    onClick = { onStatClick(TopStatModalKind.PINS) }
                )
                CompactTopStatChip(
                    icon = Icons.Default.Loop,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    text = "$loopsCount ${if (loopsCount == 1) "Loop" else "Loops"}",
                    contentDesc = "$loopsCount loops",
                    testTag = "stat_loops",
                    onClick = { onStatClick(TopStatModalKind.LOOPS) }
                )
            }
        }
    }
}

@Composable
private fun CompactTopStatChip(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    text: String,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .pointerHoverHand()
            .hoverable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
            border = if (isHovered) BorderStroke(1.dp, contentColor.copy(alpha = 0.5f)) else null
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDesc,
                    tint = contentColor,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false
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
                        .pointerHoverHand()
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
