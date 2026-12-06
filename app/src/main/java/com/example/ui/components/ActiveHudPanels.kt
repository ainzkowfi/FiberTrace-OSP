package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.media.PhotoAttachmentCodec
import com.example.data.db.AssetPinEntity
import com.example.data.db.AssetType
import com.example.data.db.FiberRouteWithDetails
import com.example.data.db.RepairLogEntity
import com.example.data.db.RepairType
import com.example.geo.GeoMath
import com.example.geo.LatLngPoint
import com.example.location.GpsTelemetry
import com.example.ui.theme.InterFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.TabularMonoSmall
import com.example.viewmodel.DrawingInputMode
import com.example.viewmodel.DrawingSession
import com.example.viewmodel.EditRouteToolTab
import com.example.viewmodel.ExtendDirection
import com.example.viewmodel.OtdrSession
import com.example.viewmodel.RepairPickSession
import com.example.viewmodel.RoadMeasureSession
import com.example.viewmodel.RouteEditSession
import kotlin.math.abs

private val CompactButtonPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)

// ============================================================================
// TOP FLOATING READ-ONLY INFO CARDS (Material 3 Tonal Cards — Pure Data)
// ============================================================================

@Composable
private fun TopInfoSurface(
    accentColor: Color? = null,
    testTag: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = if (accentColor != null) 1.dp else 0.5.dp,
            color = accentColor?.copy(alpha = 0.65f)
                ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val compactWidth = maxWidth < 360.dp
            Column(
                modifier = Modifier.padding(
                    horizontal = if (compactWidth) 12.dp else 16.dp,
                    vertical = if (compactWidth) 10.dp else 12.dp
                ),
                verticalArrangement = Arrangement.spacedBy(if (compactWidth) 6.dp else 8.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun HudHeaderNavButton(
    onClick: () -> Unit,
    isBack: Boolean,
    contentDescription: String,
    testTag: String? = null
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Icon(
            imageVector = if (isBack) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Close,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
internal fun TopDrawingInfoCard(
    session: DrawingSession,
    onBack: () -> Unit = {}
) {
    TopInfoSurface(testTag = "top_drawing_info_card") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HudHeaderNavButton(
                onClick = onBack,
                isBack = true,
                contentDescription = "Exit draw route",
                testTag = "top_drawing_back_button"
            )
            ColorSwatchDot(session.colorHex, size = 14.dp)
            Text(
                text = "${session.name} (${session.coreCount})",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            StatusBadgeChip(
                text = when {
                    session.inputMode == DrawingInputMode.GPS_DRIVE && session.gpsPaused -> "PAUSED"
                    session.inputMode == DrawingInputMode.GPS_DRIVE -> "DRIVE"
                    session.inputMode == DrawingInputMode.AUTO_ROAD -> "AUTO-ROAD"
                    else -> "MANUAL"
                },
                containerColor = when {
                    session.inputMode == DrawingInputMode.GPS_DRIVE && !session.gpsPaused ->
                        MaterialTheme.colorScheme.tertiaryContainer
                    session.inputMode == DrawingInputMode.AUTO_ROAD ->
                        MaterialTheme.colorScheme.secondaryContainer
                    else ->
                        MaterialTheme.colorScheme.primaryContainer
                },
                contentColor = when {
                    session.inputMode == DrawingInputMode.GPS_DRIVE && !session.gpsPaused ->
                        MaterialTheme.colorScheme.onTertiaryContainer
                    session.inputMode == DrawingInputMode.AUTO_ROAD ->
                        MaterialTheme.colorScheme.onSecondaryContainer
                    else ->
                        MaterialTheme.colorScheme.onPrimaryContainer
                }
            )
            StatusBadgeChip(
                text = "${session.vertices.size} dots",
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        }
        if (session.inputMode == DrawingInputMode.AUTO_ROAD) {
            Text(
                text = if (session.vertices.isEmpty()) {
                    "Aim Point A on road @ Crosshair"
                } else {
                    "Aim Point B ahead @ Crosshair to trace road curves"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text(
                        "PHYSICAL MAP",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    RollingOdometerText(
                        text = GeoMath.formatCompactMeters(session.physicalMeters),
                        style = TabularMonoMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text(
                        "OPTICAL (+${session.slackPercent}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    RollingOdometerText(
                        text = GeoMath.formatCompactMeters(session.opticalMeters),
                        style = TabularMonoMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
internal fun TopRoadMeasureInfoCard(
    session: RoadMeasureSession,
    onBack: () -> Unit = {}
) {
    TopInfoSurface(
        accentColor = SignalAmber,
        testTag = "top_road_measure_info_card"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HudHeaderNavButton(
                onClick = onBack,
                isBack = true,
                contentDescription = "Exit road measure",
                testTag = "top_road_measure_back_button"
            )
            ColorSwatchDot("#FFB300", size = 14.dp)
            Text(
                text = "Auto-Road Measure",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            StatusBadgeChip(
                text = if (session.pinnedAnchors.isEmpty()) "Pin A" else "${session.pinnedAnchors.size} pins",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
            StatusBadgeChip(
                text = "${session.vertices.size} pts",
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        }
        if (session.vertices.size < 2) {
            Text(
                text = if (session.vertices.isEmpty()) {
                    "Aim Pin A on road @ Crosshair"
                } else {
                    "Aim Pin B ahead @ Crosshair to calculate fiber"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text(
                        "ROAD DISTANCE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    RollingOdometerText(
                        text = GeoMath.formatCompactMeters(session.roadMeters),
                        style = TabularMonoMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text(
                        "FIBER (+${session.slackPercent.toInt()}% SAG)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    RollingOdometerText(
                        text = GeoMath.formatCompactMeters(session.totalFiberNeededMeters),
                        style = TabularMonoMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
        if (session.roadMeters > 0.0) {
            Text(
                text = "Sag +${GeoMath.formatCompactMeters(session.sagExtraMeters)} • Loop +${session.loopReserveMeters.toInt()}m • ~${session.estimatedPoles} poles (${session.estimatedSpans} spans @ 50m)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun TopEditRouteInfoCard(
    edit: RouteEditSession,
    onBack: () -> Unit = {}
) {
    val selectedIdx = edit.selectedVertexIndex
    val selectedMarkText = if (selectedIdx != null && selectedIdx in edit.vertices.indices) {
        val mark = if (selectedIdx == 0) {
            "0m Origin"
        } else {
            GeoMath.formatCompactMeters(edit.selectedChainageMeters ?: 0.0)
        }
        val dragBadge = if (edit.isDraggingVertex) " • Dragging" else ""
        "Dot #$selectedIdx • $mark$dragBadge"
    } else {
        null
    }

    TopInfoSurface(
        accentColor = if (edit.toolTab == EditRouteToolTab.EXTEND_LINE && edit.extendDirection == ExtendDirection.FROM_START) {
            MaterialTheme.colorScheme.tertiary
        } else null,
        testTag = "top_edit_route_info_card"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HudHeaderNavButton(
                onClick = onBack,
                isBack = true,
                contentDescription = "Exit edit route",
                testTag = "top_edit_route_back_button"
            )
            ColorSwatchDot(edit.route.colorHex, size = 14.dp)
            Text(
                text = "Edit: ${edit.route.name}",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            StatusBadgeChip(
                text = when {
                    edit.toolTab == EditRouteToolTab.ADJUST_DOTS -> "ADJUST"
                    edit.inputMode == DrawingInputMode.GPS_DRIVE && edit.gpsPaused -> "PAUSED"
                    edit.inputMode == DrawingInputMode.GPS_DRIVE -> "DRIVE"
                    edit.inputMode == DrawingInputMode.AUTO_ROAD -> "AUTO-ROAD"
                    edit.extendDirection == ExtendDirection.FROM_START -> "EXTEND 0m"
                    else -> "EXTEND"
                },
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
            StatusBadgeChip(
                text = "${edit.vertices.size} dots",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when {
                    edit.toolTab == EditRouteToolTab.ADJUST_DOTS -> {
                        selectedMarkText ?: "Tap any dot to select/drag, or + to insert"
                    }
                    edit.extendDirection == ExtendDirection.FROM_START -> {
                        "Extending from Dot #0 (0m Origin)"
                    }
                    else -> {
                        "Extending from End (Tail)"
                    }
                },
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = if (selectedMarkText != null && edit.toolTab == EditRouteToolTab.ADJUST_DOTS) {
                        FontWeight.SemiBold
                    } else {
                        FontWeight.Normal
                    }
                ),
                color = if (selectedMarkText != null && edit.toolTab == EditRouteToolTab.ADJUST_DOTS) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                RollingOdometerText(
                    text = GeoMath.formatCompactMeters(edit.physicalMeters),
                    style = TabularMonoMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "${GeoMath.formatCompactMeters(edit.opticalMeters)} opt",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
internal fun TopEditPinInfoCard(
    pin: AssetPinEntity,
    onBack: () -> Unit = {}
) {
    val typeEnum = AssetType.entries.find { it.name == pin.assetType }
    val typeLabel = typeEnum?.shortCode ?: pin.assetType
    TopInfoSurface(testTag = "top_edit_pin_info_card") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HudHeaderNavButton(
                onClick = onBack,
                isBack = true,
                contentDescription = "Exit edit pin",
                testTag = "top_edit_pin_back_button"
            )
            StatusBadgeChip(
                text = typeLabel,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Text(
                text = pin.label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "@ ${GeoMath.formatCompactMeters(pin.chainageMeters)}",
                style = TabularMonoSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        val loopText = if (pin.loopMeters > 0.0) {
            "Loop +${GeoMath.formatCompactMeters(pin.loopMeters)} • "
        } else ""
        Text(
            text = "${loopText}Aim crosshair & press Move Here",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TopRepairPickInfoCard(
    session: RepairPickSession?,
    onBack: () -> Unit = {}
) {
    val currentType = session?.repairType ?: RepairType.POINT_SPLICE
    val statusLine = when {
        currentType == RepairType.REPLACED_SPAN && session?.pointA != null ->
            "Point A: ${session.pointA.routeWithDetails.route.name} • Aim Point B"
        currentType == RepairType.REPLACED_SPAN ->
            "Aim near fiber for Span Start (Point A)"
        else ->
            "Aim within 50m of fiber or snap GPS"
    }
    TopInfoSurface(
        accentColor = MaterialTheme.colorScheme.secondary,
        testTag = "top_repair_info_card"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HudHeaderNavButton(
                onClick = onBack,
                isBack = true,
                contentDescription = "Exit repair snap",
                testTag = "top_repair_back_button"
            )
            Text(
                text = "Snap Repair",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            StatusBadgeChip(
                text = if (currentType == RepairType.REPLACED_SPAN) "SPAN A->B" else "SPLICE",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
        Text(
            text = statusLine,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TopOtdrInfoCard(
    otdr: OtdrSession,
    gps: GpsTelemetry,
    onBack: () -> Unit = {}
) {
    val pts = otdr.route.vertices.map { LatLngPoint(it.latitude, it.longitude) }
    val snap = if (gps.latitude != null && gps.longitude != null) {
        GeoMath.projectPointOntoPolyline(LatLngPoint(gps.latitude, gps.longitude), pts)
    } else null

    val offRoute = snap != null && snap.distanceMeters > 60.0
    val currentChainage = snap?.chainageMeters
    val deltaMeters = currentChainage?.let { abs(otdr.targetPhysicalMetersFromStart - it) }
    val countdownText = when {
        currentChainage == null -> "TARGET @ ${GeoMath.formatCompactMeters(otdr.targetPhysicalMetersFromStart)}"
        deltaMeters != null && deltaMeters <= 12.0 -> "0 m STOP HERE"
        currentChainage < otdr.targetPhysicalMetersFromStart -> "${GeoMath.formatCompactMeters(deltaMeters ?: 0.0)} AHEAD"
        else -> "${GeoMath.formatCompactMeters(deltaMeters ?: 0.0)} PAST"
    }

    TopInfoSurface(
        accentColor = MaterialTheme.colorScheme.error,
        testTag = "top_otdr_info_card"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HudHeaderNavButton(
                onClick = onBack,
                isBack = true,
                contentDescription = "Exit OTDR locate",
                testTag = "top_otdr_back_button"
            )
            ColorSwatchDot(otdr.route.route.colorHex, size = 14.dp)
            Text(
                text = "OTDR Locate • ${otdr.route.route.name}",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (offRoute && snap != null) {
                StatusBadgeChip(
                    text = "OFF ROUTE (${GeoMath.formatCompactMeters(snap.distanceMeters)})",
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(
                        "CURRENT MARK",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    RollingOdometerText(
                        text = currentChainage?.let { GeoMath.formatCompactMeters(it) } ?: "No GPS Fix",
                        style = TabularMonoMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (deltaMeters != null && deltaMeters <= 12.0) {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                },
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(
                        "FAULT COUNTDOWN",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    RollingOdometerText(
                        text = countdownText,
                        style = TabularMonoMedium,
                        color = if (deltaMeters != null && deltaMeters <= 12.0) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }
            }
        }
        if (otdr.insideLoopLabel != null) {
            Text(
                "Inside Loop ${otdr.insideLoopLabel} (+${GeoMath.formatCompactMeters(otdr.offsetInsideLoopMeters)})",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF9D4EDD)
            )
        } else if (otdr.passedLoopMeters > 0.0) {
            Text(
                "Loops: +${GeoMath.formatCompactMeters(otdr.passedLoopMeters)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (otdr.suspectRepairUuids.isNotEmpty()) {
            Text(
                "${otdr.suspectRepairUuids.size} nearby repair(s) (<100m)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
internal fun TopRouteInspectionInfoCard(
    details: FiberRouteWithDetails,
    onClose: () -> Unit = {}
) {
    val r = details.route
    val opticalMeters = GeoMath.physicalToOpticalMeters(r.totalPhysicalMeters, r.slackPercent) + details.totalLoopMeters
    val loopTag = if (details.totalLoopMeters > 0.0) {
        " (+${GeoMath.formatCompactMeters(details.totalLoopMeters)} loops)"
    } else ""

    TopInfoSurface(testTag = "route_inspection_card") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ColorSwatchDot(r.colorHex, size = 16.dp)
            Text(
                text = "${r.name} (${r.coreCount})",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            StatusBadgeChip(
                text = "${details.repairCount}R • ${details.linkedPinCount}P",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
            HudHeaderNavButton(
                onClick = onClose,
                isBack = false,
                contentDescription = "Close route info",
                testTag = "top_route_inspect_close_button"
            )
        }
        Text(
            text = "Map: ${GeoMath.formatCompactMeters(r.totalPhysicalMeters)} • Optical: ${GeoMath.formatCompactMeters(opticalMeters)}$loopTag",
            style = TabularMonoSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TopPinInspectionInfoCard(
    pin: AssetPinEntity,
    onClose: () -> Unit = {}
) {
    val typeEnum = AssetType.entries.find { it.name == pin.assetType }
    val typeLabel = typeEnum?.shortCode ?: pin.assetType
    val photoIds = remember(pin.photoPaths) { PhotoAttachmentCodec.decode(pin.photoPaths) }
    var viewerIndex by remember(pin.uuid) { mutableStateOf<Int?>(null) }

    TopInfoSurface(testTag = "pin_inspection_card") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusBadgeChip(
                text = typeLabel,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Text(
                text = pin.label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "@ ${GeoMath.formatCompactMeters(pin.chainageMeters)}",
                style = TabularMonoSmall,
                color = MaterialTheme.colorScheme.primary
            )
            HudHeaderNavButton(
                onClick = onClose,
                isBack = false,
                contentDescription = "Close pin info",
                testTag = "top_pin_inspect_close_button"
            )
        }
        val detailText = buildString {
            if (pin.loopMeters > 0.0) append("Loop +${GeoMath.formatCompactMeters(pin.loopMeters)}")
            if (pin.notes.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(pin.notes)
            }
        }
        if (detailText.isNotEmpty()) {
            Text(
                text = detailText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (photoIds.isNotEmpty()) {
            InlinePhotoThumbnailStrip(
                photoIds = photoIds,
                onPhotoClick = { viewerIndex = it }
            )
        }
    }

    val openIdx = viewerIndex
    if (openIdx != null && photoIds.isNotEmpty()) {
        FullScreenPhotoViewerDialog(
            photoIds = photoIds,
            initialIndex = openIdx,
            onDismiss = { viewerIndex = null }
        )
    }
}

@Composable
internal fun TopRepairInspectionInfoCard(
    repair: RepairLogEntity,
    routeName: String,
    onClose: () -> Unit = {}
) {
    val photoIds = remember(repair.photoPaths) { PhotoAttachmentCodec.decode(repair.photoPaths) }
    var viewerIndex by remember(repair.uuid) { mutableStateOf<Int?>(null) }

    TopInfoSurface(
        accentColor = MaterialTheme.colorScheme.secondary,
        testTag = "repair_inspection_card"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "$routeName Repair",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "@ ${GeoMath.formatCompactMeters(repair.startChainageMeters)}",
                style = TabularMonoSmall,
                color = MaterialTheme.colorScheme.primary
            )
            HudHeaderNavButton(
                onClick = onClose,
                isBack = false,
                contentDescription = "Close repair info",
                testTag = "top_repair_inspect_close_button"
            )
        }
        Text(
            text = "${repair.cause} • ${repair.hardwareUsed} (${repair.otdrLossDb} dB) • ${formatTimestamp(repair.repairedAt)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (photoIds.isNotEmpty()) {
            InlinePhotoThumbnailStrip(
                photoIds = photoIds,
                onPhotoClick = { viewerIndex = it }
            )
        }
    }

    val openIdx = viewerIndex
    if (openIdx != null && photoIds.isNotEmpty()) {
        FullScreenPhotoViewerDialog(
            photoIds = photoIds,
            initialIndex = openIdx,
            onDismiss = { viewerIndex = null }
        )
    }
}

@Composable
private fun StatusBadgeChip(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = InterFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

// ============================================================================
// BOTTOM ACTION DOCKS (Material 3 Hierarchy: Filled -> Tonal/Outlined -> Tonal Strip)
// ============================================================================

@Composable
private fun BottomActionDockContainer(
    testTag: String,
    accentColor: Color? = null,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = if (accentColor != null) 1.dp else 0.5.dp,
            color = accentColor?.copy(alpha = 0.65f)
                ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        tonalElevation = 5.dp,
        shadowElevation = 8.dp,
        modifier = Modifier
            .widthIn(max = 580.dp)
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun MiscUtilityStrip(content: @Composable RowScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
private fun MiscActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    testTag: String? = null
) {
    val activeTint = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.34f)
        selected -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> tint
    }
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        Color.Transparent
    }
    val shape = RoundedCornerShape(14.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(bgColor)
            .clickable(enabled = enabled, onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 3.dp, vertical = 4.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = activeTint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = InterFamily,
                    fontSize = 9.5.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = activeTint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DrawingActionDock(
    session: DrawingSession,
    onSwitchMode: (DrawingInputMode) -> Unit,
    onTogglePause: () -> Unit,
    onDropCrosshair: () -> Unit,
    onDropGps: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    BottomActionDockContainer(
        testTag = "drawing_bottom_hud",
        accentColor = if (session.inputMode == DrawingInputMode.AUTO_ROAD) {
            MaterialTheme.colorScheme.secondary
        } else null
    ) {
        // 1. TOP UTILITY STRIP (GPS Dot / Pause + Undo + Redo on top of card)
        MiscUtilityStrip {
            if (session.inputMode != DrawingInputMode.GPS_DRIVE) {
                MiscActionButton(
                    icon = Icons.Default.GpsFixed,
                    label = "GPS Dot",
                    onClick = onDropGps,
                    testTag = "drop_dot_gps_button",
                    modifier = Modifier.weight(1f)
                )
            } else {
                MiscActionButton(
                    icon = if (session.gpsPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    label = if (session.gpsPaused) "Resume" else "Pause",
                    selected = !session.gpsPaused,
                    onClick = onTogglePause,
                    modifier = Modifier.weight(1f)
                )
            }
            MiscActionButton(
                icon = Icons.AutoMirrored.Filled.Undo,
                label = "Undo",
                enabled = session.vertices.isNotEmpty(),
                onClick = onUndo,
                testTag = "drawing_undo_button",
                modifier = Modifier.weight(1f)
            )
            MiscActionButton(
                icon = Icons.AutoMirrored.Filled.Redo,
                label = "Redo",
                enabled = session.redoStack.isNotEmpty(),
                onClick = onRedo,
                testTag = "drawing_redo_button",
                modifier = Modifier.weight(1f)
            )
        }

        // Mode Toggle inside Draw Fiber Route HUD: Manual Dots | Auto-Road | GPS Drive
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val compactSegments = maxWidth < 340.dp
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("drawing_mode_toggle_row")
            ) {
                val modeItems = listOf(
                    Triple(DrawingInputMode.MANUAL, if (compactSegments) "Manual" else "Manual Dots", "hud_mode_manual"),
                    Triple(DrawingInputMode.AUTO_ROAD, "Auto-Road", "hud_mode_auto_road"),
                    Triple(DrawingInputMode.GPS_DRIVE, if (compactSegments) "Drive" else "GPS Drive", "hud_mode_gps_drive")
                )
                modeItems.forEachIndexed { index, (mode, label, tag) ->
                    SegmentedButton(
                        selected = session.inputMode == mode,
                        onClick = { onSwitchMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = modeItems.size),
                        icon = {},
                        modifier = Modifier.testTag(tag)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = if (compactSegments) 11.sp else 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 2. PRIMARY ACTION
        val dropInteraction = remember { MutableInteractionSource() }
        when (session.inputMode) {
            DrawingInputMode.MANUAL -> {
                Button(
                    onClick = onDropCrosshair,
                    shape = CircleShape,
                    interactionSource = dropInteraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .tactilePressScale(dropInteraction)
                        .testTag("drop_dot_crosshair_button")
                ) {
                    Icon(Icons.Default.AddLocationAlt, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Drop Dot @ Crosshair")
                }
            }
            DrawingInputMode.AUTO_ROAD -> {
                Button(
                    onClick = onDropCrosshair,
                    shape = CircleShape,
                    interactionSource = dropInteraction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .tactilePressScale(dropInteraction)
                        .testTag("drop_dot_crosshair_button")
                ) {
                    Icon(Icons.Default.Route, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (session.vertices.isEmpty()) "Snap Point A @ Crosshair"
                        else "Trace Road @ Crosshair"
                    )
                }
            }
            DrawingInputMode.GPS_DRIVE -> {
                Button(
                    onClick = onDropGps,
                    shape = CircleShape,
                    interactionSource = dropInteraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .tactilePressScale(dropInteraction)
                        .testTag("force_gps_dot_button")
                ) {
                    Icon(Icons.Default.GpsFixed, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Force Drop GPS Dot")
                }
            }
        }

        // 3. BOTTOM DISCARD / SAVE ROW
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("cancel_drawing_button")
            ) {
                Text("Discard", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
                onClick = onSave,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                ),
                modifier = Modifier
                    .weight(1.4f)
                    .heightIn(min = 48.dp)
                    .testTag("save_drawing_button")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save Route", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun RoadMeasureActionDock(
    session: RoadMeasureSession,
    onDropPinCrosshair: () -> Unit,
    onUseAsRoute: () -> Unit,
    onCycleSlack: () -> Unit,
    onCycleLoopReserve: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit = {},
    onClear: () -> Unit,
    onClose: () -> Unit
) {
    BottomActionDockContainer(
        testTag = "road_measure_bottom_hud",
        accentColor = SignalAmber
    ) {
        // 1. TOP UTILITY STRIP (Sag, Loop, Undo, Redo, Clear on top of card)
        MiscUtilityStrip {
            MiscActionButton(
                icon = Icons.Default.Loop,
                label = "Sag ${session.slackPercent.toInt()}%",
                selected = session.slackPercent > 0.0,
                onClick = onCycleSlack,
                testTag = "measure_sag_button",
                modifier = Modifier.weight(1f)
            )
            MiscActionButton(
                icon = Icons.Default.AddLocationAlt,
                label = if (session.loopReserveMeters > 0.0) "+${session.loopReserveMeters.toInt()}m" else "+Loop",
                selected = session.loopReserveMeters > 0.0,
                onClick = onCycleLoopReserve,
                testTag = "measure_loop_button",
                modifier = Modifier.weight(1f)
            )
            MiscActionButton(
                icon = Icons.AutoMirrored.Filled.Undo,
                label = "Undo",
                enabled = session.vertices.isNotEmpty(),
                onClick = onUndo,
                testTag = "measure_undo_button",
                modifier = Modifier.weight(1f)
            )
            MiscActionButton(
                icon = Icons.AutoMirrored.Filled.Redo,
                label = "Redo",
                enabled = session.redoStack.isNotEmpty(),
                onClick = onRedo,
                testTag = "measure_redo_button",
                modifier = Modifier.weight(1f)
            )
            MiscActionButton(
                icon = Icons.Default.DeleteSweep,
                label = "Clear",
                enabled = session.vertices.isNotEmpty(),
                tint = MaterialTheme.colorScheme.error,
                onClick = onClear,
                testTag = "measure_clear_button",
                modifier = Modifier.weight(1f)
            )
        }

        val dropInteraction = remember { MutableInteractionSource() }
        Button(
            onClick = onDropPinCrosshair,
            shape = CircleShape,
            contentPadding = CompactButtonPadding,
            interactionSource = dropInteraction,
            colors = ButtonDefaults.buttonColors(
                containerColor = SignalAmber,
                contentColor = Color(0xFF1F1600)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .tactilePressScale(dropInteraction)
                .testTag("measure_drop_pin_button")
        ) {
            Icon(Icons.Default.Route, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (session.vertices.isEmpty()) "Drop Pin A @ Crosshair" else "Measure Pin B @ Crosshair",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onClose,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(0.9f)
                    .heightIn(min = 48.dp)
                    .testTag("close_road_measure_button")
            ) {
                Text("Back", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
                onClick = onUseAsRoute,
                enabled = session.vertices.size >= 2,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1.4f)
                    .heightIn(min = 48.dp)
                    .testTag("measure_to_route_button")
            ) {
                Icon(Icons.Default.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Use as Route", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditRouteActionDock(
    edit: RouteEditSession,
    onSwitchToolTab: (EditRouteToolTab) -> Unit,
    onSetExtendDirection: (ExtendDirection) -> Unit,
    onSwitchMode: (DrawingInputMode) -> Unit,
    onTogglePause: () -> Unit,
    onDropCrosshair: () -> Unit,
    onDropGps: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectPrevDot: () -> Unit,
    onSelectNextDot: () -> Unit,
    onMoveHere: () -> Unit,
    onDeleteDot: () -> Unit,
    onFlipOrigin: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    val selectedIdx = edit.selectedVertexIndex
    val hasDot = selectedIdx != null && selectedIdx in edit.vertices.indices
    val canDelete = hasDot && edit.vertices.size > 2
    val isFromStart = edit.extendDirection == ExtendDirection.FROM_START
    val selectedLabel = if (hasDot && selectedIdx != null) {
        val mark = if (selectedIdx == 0) {
            "0m Origin"
        } else {
            GeoMath.formatCompactMeters(edit.selectedChainageMeters ?: 0.0)
        }
        "Dot #$selectedIdx • $mark"
    } else {
        "No dot selected (${edit.vertices.size} dots)"
    }

    BottomActionDockContainer(
        testTag = "edit_route_bottom_hud",
        accentColor = when {
            edit.toolTab == EditRouteToolTab.EXTEND_LINE && isFromStart -> MaterialTheme.colorScheme.tertiary
            edit.toolTab == EditRouteToolTab.EXTEND_LINE && edit.inputMode == DrawingInputMode.AUTO_ROAD -> MaterialTheme.colorScheme.secondary
            else -> null
        }
    ) {
        // 1. TOP UTILITY STRIP
        MiscUtilityStrip {
            if (edit.toolTab == EditRouteToolTab.EXTEND_LINE) {
                if (edit.inputMode != DrawingInputMode.GPS_DRIVE) {
                    MiscActionButton(
                        icon = Icons.Default.GpsFixed,
                        label = "GPS Dot",
                        onClick = onDropGps,
                        testTag = "edit_drop_dot_gps_button",
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    MiscActionButton(
                        icon = if (edit.gpsPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        label = if (edit.gpsPaused) "Resume" else "Pause",
                        selected = !edit.gpsPaused,
                        onClick = onTogglePause,
                        testTag = "edit_gps_pause_button",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            MiscActionButton(
                icon = Icons.AutoMirrored.Filled.Undo,
                label = "Undo",
                enabled = edit.undoHistory.isNotEmpty(),
                onClick = onUndo,
                testTag = "edit_undo_button",
                modifier = Modifier.weight(1f)
            )
            MiscActionButton(
                icon = Icons.AutoMirrored.Filled.Redo,
                label = "Redo",
                enabled = edit.redoHistory.isNotEmpty(),
                onClick = onRedo,
                testTag = "edit_redo_button",
                modifier = Modifier.weight(1f)
            )
            MiscActionButton(
                icon = Icons.Default.SwapHoriz,
                label = "Flip 0m",
                onClick = onFlipOrigin,
                testTag = "flip_origin_button",
                modifier = Modifier.weight(1f)
            )
        }

        // 2. PRIMARY SUB-MODE TABS (Adjust Dots | Extend Line)
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("edit_tool_tab_row")
        ) {
            val tabItems = listOf(
                Triple(EditRouteToolTab.ADJUST_DOTS, "Adjust Dots", "edit_tab_adjust_dots"),
                Triple(EditRouteToolTab.EXTEND_LINE, "Extend Line", "edit_tab_extend_line")
            )
            tabItems.forEachIndexed { index, (tab, label, tag) ->
                SegmentedButton(
                    selected = edit.toolTab == tab,
                    onClick = { onSwitchToolTab(tab) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = tabItems.size),
                    icon = {},
                    modifier = Modifier.testTag(tag)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (edit.toolTab == EditRouteToolTab.ADJUST_DOTS) {
            // 3A. ADJUST DOTS: STEPPER + DRAG/INSERT HINT
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onSelectPrevDot,
                            enabled = edit.vertices.isNotEmpty(),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("edit_prev_dot_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Previous dot"
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = selectedLabel,
                                style = TabularMonoSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (hasDot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Drag dot on map or tap + to insert",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onSelectNextDot,
                            enabled = edit.vertices.isNotEmpty(),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("edit_next_dot_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next dot"
                            )
                        }
                    }
                }
            }

            // 3B. SNAP SELECTED DOT HERE + DELETE SELECTED DOT
            val snapInteraction = remember { MutableInteractionSource() }
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val wideLayout = maxWidth >= 420.dp
                if (wideLayout) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onMoveHere,
                            enabled = hasDot,
                            shape = CircleShape,
                            interactionSource = snapInteraction,
                            modifier = Modifier
                                .weight(1.25f)
                                .heightIn(min = 48.dp)
                                .tactilePressScale(snapInteraction)
                                .testTag("edit_move_dot_button")
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Snap Selected Dot Here", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onDeleteDot,
                            enabled = canDelete,
                            shape = CircleShape,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (canDelete) MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("edit_delete_dot_button")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete Selected Dot", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = onMoveHere,
                            enabled = hasDot,
                            shape = CircleShape,
                            interactionSource = snapInteraction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .tactilePressScale(snapInteraction)
                                .testTag("edit_move_dot_button")
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Snap Selected Dot Here", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onDeleteDot,
                            enabled = canDelete,
                            shape = CircleShape,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (canDelete) MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("edit_delete_dot_button")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete Selected Dot", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        } else {
            // 4A. EXTEND LINE: DIRECTION SELECTOR (From End (Tail) vs From Start (0m Origin))
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val compactDir = maxWidth < 340.dp
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_extend_direction_row")
                ) {
                    val dirItems = listOf(
                        Triple(
                            ExtendDirection.FROM_END,
                            if (compactDir) "End (Tail)" else "From End (Tail)",
                            "edit_extend_from_end"
                        ),
                        Triple(
                            ExtendDirection.FROM_START,
                            if (compactDir) "Start (0m)" else "From Start (0m Origin)",
                            "edit_extend_from_start"
                        )
                    )
                    dirItems.forEachIndexed { index, (dir, label, tag) ->
                        SegmentedButton(
                            selected = edit.extendDirection == dir,
                            onClick = { onSetExtendDirection(dir) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = dirItems.size),
                            icon = {},
                            modifier = Modifier.testTag(tag)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = if (compactDir) 11.sp else 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 4B. EXTEND INPUT MODE SWITCHER (Manual Dots | Auto-Road | GPS Drive)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val compactSegments = maxWidth < 340.dp
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_mode_toggle_row")
                ) {
                    val modeItems = listOf(
                        Triple(DrawingInputMode.MANUAL, if (compactSegments) "Manual" else "Manual Dots", "edit_mode_manual"),
                        Triple(DrawingInputMode.AUTO_ROAD, "Auto-Road", "edit_mode_auto_road"),
                        Triple(DrawingInputMode.GPS_DRIVE, if (compactSegments) "Drive" else "GPS Drive", "edit_mode_gps_drive")
                    )
                    modeItems.forEachIndexed { index, (mode, label, tag) ->
                        SegmentedButton(
                            selected = edit.inputMode == mode,
                            onClick = { onSwitchMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = modeItems.size),
                            icon = {},
                            modifier = Modifier.testTag(tag)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = if (compactSegments) 11.sp else 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 4C. PRIMARY EXTEND ACTION BUTTON (plus tap-on-map works too)
            val addInteraction = remember { MutableInteractionSource() }
            when (edit.inputMode) {
                DrawingInputMode.MANUAL -> {
                    Button(
                        onClick = onDropCrosshair,
                        shape = CircleShape,
                        interactionSource = addInteraction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .tactilePressScale(addInteraction)
                            .testTag("edit_drop_dot_crosshair_button")
                    ) {
                        Icon(Icons.Default.AddLocationAlt, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (isFromStart) "Prepend Dot @ Crosshair (or Tap Map)"
                            else "Drop Dot @ Crosshair (or Tap Map)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                DrawingInputMode.AUTO_ROAD -> {
                    Button(
                        onClick = onDropCrosshair,
                        shape = CircleShape,
                        interactionSource = addInteraction,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .tactilePressScale(addInteraction)
                            .testTag("edit_drop_dot_crosshair_button")
                    ) {
                        Icon(Icons.Default.Route, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                edit.vertices.isEmpty() -> "Snap Point A @ Crosshair"
                                isFromStart -> "Trace Road to 0m @ Crosshair"
                                else -> "Trace Road @ Crosshair"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                DrawingInputMode.GPS_DRIVE -> {
                    Button(
                        onClick = onDropGps,
                        shape = CircleShape,
                        interactionSource = addInteraction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .tactilePressScale(addInteraction)
                            .testTag("edit_force_gps_dot_button")
                    ) {
                        Icon(Icons.Default.GpsFixed, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (isFromStart) "Force Prepend GPS Dot" else "Force Drop GPS Dot",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 5. BOTTOM BACK / SAVE ROW
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("cancel_edit_route_button")
            ) {
                Text("Back", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
                onClick = onSave,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                ),
                modifier = Modifier
                    .weight(1.4f)
                    .heightIn(min = 48.dp)
                    .testTag("save_edit_route_button")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save Dots", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun EditPinActionDock(
    onMoveHere: () -> Unit,
    onEditDetails: () -> Unit,
    onCancel: () -> Unit
) {
    BottomActionDockContainer(testTag = "edit_pin_bottom_hud") {
        // 1. PRIMARY ACTION
        Button(
            onClick = onEditDetails,
            shape = CircleShape,
            contentPadding = CompactButtonPadding,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
        ) {
            Icon(Icons.Default.Edit, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Edit Info", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        // 2. SECONDARY ACTIONS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
                onClick = onMoveHere,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier.weight(1.3f).heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Move Here", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun RepairPickActionDock(
    session: RepairPickSession?,
    onChangeType: (RepairType) -> Unit,
    onSnapCrosshair: () -> Unit,
    onSnapGps: () -> Unit,
    onCancel: () -> Unit
) {
    val currentType = session?.repairType ?: RepairType.POINT_SPLICE
    val primaryLabel = if (currentType == RepairType.REPLACED_SPAN && session?.pointA != null) {
        "Snap Point B @ Crosshair"
    } else {
        "Snap @ Crosshair"
    }

    BottomActionDockContainer(
        testTag = "repair_pick_bottom_hud",
        accentColor = MaterialTheme.colorScheme.secondary
    ) {
        // 1. PRIMARY ACTION
        val snapInteraction = remember { MutableInteractionSource() }
        Button(
            onClick = onSnapCrosshair,
            shape = CircleShape,
            contentPadding = CompactButtonPadding,
            interactionSource = snapInteraction,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .tactilePressScale(snapInteraction)
                .testTag("snap_repair_crosshair_button")
        ) {
            Icon(Icons.Default.AddLocationAlt, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(primaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        // 2. SECONDARY ACTIONS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
                onClick = onSnapGps,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1.3f)
                    .heightIn(min = 48.dp)
                    .testTag("snap_repair_gps_button")
            ) {
                Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Snap GPS", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // 3. MISCELLANEOUS UTILITIES (Repair Mode Switcher)
        MiscUtilityStrip {
            MiscActionButton(
                icon = Icons.Default.Build,
                label = "Point Splice",
                selected = currentType == RepairType.POINT_SPLICE,
                onClick = { onChangeType(RepairType.POINT_SPLICE) },
                modifier = Modifier.weight(1f)
            )
            MiscActionButton(
                icon = Icons.Default.Timeline,
                label = "Span A->B",
                selected = currentType == RepairType.REPLACED_SPAN,
                onClick = { onChangeType(RepairType.REPLACED_SPAN) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
internal fun OtdrActionDock(
    onCenterGps: () -> Unit,
    onLogRepairAtFault: () -> Unit,
    onExit: () -> Unit
) {
    BottomActionDockContainer(
        testTag = "otdr_drive_bottom_hud",
        accentColor = MaterialTheme.colorScheme.error
    ) {
        // 1. PRIMARY ACTION
        Button(
            onClick = onLogRepairAtFault,
            shape = CircleShape,
            contentPadding = CompactButtonPadding,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("log_repair_at_fault_button")
        ) {
            Icon(Icons.Default.Build, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Log Repair at Fault", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        // 2. SECONDARY ACTIONS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onExit,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("exit_otdr_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Exit OTDR", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
                onClick = onCenterGps,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1.2f)
                    .heightIn(min = 48.dp)
                    .testTag("center_gps_button")
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Center GPS", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun RouteInspectionActionDock(
    details: FiberRouteWithDetails,
    onClose: () -> Unit,
    onToggleVisibility: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenHistory: () -> Unit,
    onLaunchOtdr: () -> Unit,
    onShareQr: () -> Unit
) {
    val isVisible = details.route.isVisible
    BottomActionDockContainer(testTag = "route_inspection_actions") {
        // 1. PRIMARY ACTION
        Button(
            onClick = onLaunchOtdr,
            shape = CircleShape,
            contentPadding = CompactButtonPadding,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("inspect_otdr_button")
        ) {
            Icon(Icons.Default.Timeline, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("OTDR Locate", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        // 2. SECONDARY ACTIONS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilledTonalButton(
                onClick = onOpenHistory,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1.25f)
                    .heightIn(min = 48.dp)
                    .testTag("route_repair_history_button")
            ) {
                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(3.dp))
                Text(
                    "Repairs (${details.repairCount})",
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(
                onClick = onEdit,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier.weight(0.95f).heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(3.dp))
                Text("Edit", fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onClose,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(0.9f)
                    .heightIn(min = 48.dp)
                    .testTag("close_inspection_button")
            ) {
                Text("Done", fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // 3. MISCELLANEOUS UTILITIES
        MiscUtilityStrip {
            MiscActionButton(
                icon = if (isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                label = if (isVisible) "Hide" else "Show",
                onClick = onToggleVisibility,
                modifier = Modifier.weight(1f)
            )
            MiscActionButton(
                icon = Icons.Default.QrCode2,
                label = "Share QR",
                onClick = onShareQr,
                modifier = Modifier.weight(1f)
            )
            MiscActionButton(
                icon = Icons.Default.Delete,
                label = "Delete",
                tint = MaterialTheme.colorScheme.error,
                onClick = onDelete,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
internal fun PinInspectionActionDock(
    pin: AssetPinEntity,
    onClose: () -> Unit,
    onToggleVisibility: () -> Unit,
    onEdit: () -> Unit,
    onOpenPhotos: () -> Unit = {},
    onDelete: () -> Unit
) {
    val photoCount = remember(pin.photoPaths) { PhotoAttachmentCodec.decode(pin.photoPaths).size }
    BottomActionDockContainer(testTag = "pin_inspection_actions") {
        // 1. PRIMARY ACTION
        Button(
            onClick = onEdit,
            shape = CircleShape,
            contentPadding = CompactButtonPadding,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
        ) {
            Icon(Icons.Default.Edit, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Edit Pin", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        // 2. SECONDARY + 3. MISC ACTIONS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onClose,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier.weight(1.05f).heightIn(min = 48.dp)
            ) {
                Text("Done", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MiscActionButton(
                icon = Icons.Default.PhotoLibrary,
                label = if (photoCount > 0) "Photos ($photoCount)" else "Photos",
                selected = photoCount > 0,
                onClick = onOpenPhotos,
                testTag = "pin_photos_button",
                modifier = Modifier.weight(1f)
            )
            MiscActionButton(
                icon = if (pin.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                label = if (pin.isVisible) "Hide" else "Show",
                onClick = onToggleVisibility,
                modifier = Modifier.weight(0.95f)
            )
            MiscActionButton(
                icon = Icons.Default.Delete,
                label = "Delete",
                tint = MaterialTheme.colorScheme.error,
                onClick = onDelete,
                modifier = Modifier.weight(0.95f)
            )
        }
    }
}

@Composable
internal fun RepairInspectionActionDock(
    repair: RepairLogEntity,
    onClose: () -> Unit,
    onToggleVisibility: () -> Unit,
    onShareQr: () -> Unit,
    onOpenPhotos: () -> Unit = {},
    onDelete: () -> Unit
) {
    val photoCount = remember(repair.photoPaths) { PhotoAttachmentCodec.decode(repair.photoPaths).size }
    BottomActionDockContainer(
        testTag = "repair_inspection_actions",
        accentColor = MaterialTheme.colorScheme.secondary
    ) {
        // 1. PRIMARY ACTION
        Button(
            onClick = onShareQr,
            shape = CircleShape,
            contentPadding = CompactButtonPadding,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
        ) {
            Icon(Icons.Default.QrCode2, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Share Repair QR", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        // 2. SECONDARY + 3. MISC ACTIONS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onClose,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier.weight(1.05f).heightIn(min = 48.dp)
            ) {
                Text("Done", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MiscActionButton(
                icon = Icons.Default.PhotoLibrary,
                label = if (photoCount > 0) "Photos ($photoCount)" else "Photos",
                selected = photoCount > 0,
                onClick = onOpenPhotos,
                testTag = "repair_photos_button",
                modifier = Modifier.weight(1f)
            )
            MiscActionButton(
                icon = if (repair.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                label = if (repair.isVisible) "Hide" else "Show",
                onClick = onToggleVisibility,
                modifier = Modifier.weight(0.95f)
            )
            MiscActionButton(
                icon = Icons.Default.Delete,
                label = "Delete",
                tint = MaterialTheme.colorScheme.error,
                onClick = onDelete,
                modifier = Modifier.weight(0.95f)
            )
        }
    }
}
