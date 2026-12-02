package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.data.db.AssetPinEntity
import com.example.data.db.AssetType
import com.example.data.db.FiberRouteWithDetails
import com.example.data.db.RepairLogEntity
import com.example.data.db.RepairType
import com.example.geo.GeoMath
import com.example.geo.LatLngPoint
import com.example.location.GpsTelemetry
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.FiberEmerald
import com.example.ui.theme.InterFamily
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.TabularMonoSmall
import com.example.viewmodel.DrawingInputMode
import com.example.viewmodel.DrawingSession
import com.example.viewmodel.OtdrSession
import com.example.viewmodel.RepairPickSession
import com.example.viewmodel.RouteEditSession
import kotlin.math.abs

// ============================================================================
// TOP FLOATING READ-ONLY INFO CARDS (Zero Action Buttons — Pure Data & Context)
// ============================================================================

@Composable
private fun TopInfoSurface(
    borderColor: Color = MaterialTheme.colorScheme.outline,
    testTag: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            content()
        }
    }
}

@Composable
internal fun TopDrawingInfoCard(session: DrawingSession) {
    TopInfoSurface(testTag = "top_drawing_info_card") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                    else -> "MANUAL"
                },
                accentColor = if (session.inputMode == DrawingInputMode.GPS_DRIVE && !session.gpsPaused) {
                    FiberEmerald
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
            StatusBadgeChip(
                text = "${session.vertices.size} dots",
                accentColor = OpticalCyan
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "PHYSICAL MAP",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                RollingOdometerText(
                    text = GeoMath.formatCompactMeters(session.physicalMeters),
                    style = TabularMonoMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "OPTICAL (+${session.slackPercent}%)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
internal fun TopEditRouteInfoCard(edit: RouteEditSession) {
    TopInfoSurface(testTag = "top_edit_route_info_card") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ColorSwatchDot(edit.route.colorHex, size = 14.dp)
            Text(
                text = "Edit Dots: ${edit.route.name}",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            StatusBadgeChip(
                text = "${edit.vertices.size} dots",
                accentColor = MaterialTheme.colorScheme.primary
            )
            RollingOdometerText(
                text = GeoMath.formatCompactMeters(edit.physicalMeters),
                style = TabularMonoMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Text(
            text = if (edit.selectedVertexIndex != null) {
                "Dot #${edit.selectedVertexIndex + 1} selected — aim crosshair and tap Move Here"
            } else {
                "Tap any route dot on the map to select and reposition it"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TopEditPinInfoCard(pin: AssetPinEntity) {
    val typeEnum = AssetType.entries.find { it.name == pin.assetType }
    val typeLabel = typeEnum?.shortCode ?: pin.assetType
    TopInfoSurface(testTag = "top_edit_pin_info_card") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusBadgeChip(text = typeLabel, accentColor = FiberEmerald)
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
            "Service coil +${GeoMath.formatCompactMeters(pin.loopMeters)} • "
        } else ""
        Text(
            text = "${loopText}Aim center crosshair to relocate pin or update info",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TopRepairPickInfoCard(session: RepairPickSession?) {
    val currentType = session?.repairType ?: RepairType.POINT_SPLICE
    val statusLine = when {
        currentType == RepairType.REPLACED_SPAN && session?.pointA != null ->
            "Point A locked on ${session.pointA.routeWithDetails.route.name} — aim crosshair at Point B"
        currentType == RepairType.REPLACED_SPAN ->
            "Aim crosshair within 50m of fiber for Span Start (Point A)"
        else ->
            "Aim crosshair within 50m of a fiber line or snap live GPS"
    }
    TopInfoSurface(borderColor = SignalAmber, testTag = "top_repair_info_card") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Magnetic Snap Repair (50m)",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            StatusBadgeChip(
                text = if (currentType == RepairType.REPLACED_SPAN) "SPAN A->B" else "SPLICE",
                accentColor = SignalAmber
            )
        }
        Text(
            text = statusLine,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TopOtdrInfoCard(
    otdr: OtdrSession,
    gps: GpsTelemetry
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

    TopInfoSurface(borderColor = AlertCrimson, testTag = "top_otdr_info_card") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                    accentColor = AlertCrimson
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("CURRENT MARK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                RollingOdometerText(
                    text = currentChainage?.let { GeoMath.formatCompactMeters(it) } ?: "No GPS Fix",
                    style = TabularMonoMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("FAULT COUNTDOWN", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                RollingOdometerText(
                    text = countdownText,
                    style = TabularMonoMedium,
                    color = if (deltaMeters != null && deltaMeters <= 12.0) FiberEmerald else AlertCrimson
                )
            }
        }
        if (otdr.insideLoopLabel != null) {
            Text(
                "Fault inside Loop ${otdr.insideLoopLabel} (+${GeoMath.formatCompactMeters(otdr.offsetInsideLoopMeters)} into coil)",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF9D4EDD)
            )
        } else if (otdr.passedLoopMeters > 0.0) {
            Text(
                "Loop coils compensated: +${GeoMath.formatCompactMeters(otdr.passedLoopMeters)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (otdr.suspectRepairUuids.isNotEmpty()) {
            Text(
                "${otdr.suspectRepairUuids.size} historical repair(s) within 100m highlighted in amber",
                style = MaterialTheme.typography.labelSmall,
                color = SignalAmber
            )
        }
    }
}

@Composable
internal fun TopRouteInspectionInfoCard(details: FiberRouteWithDetails) {
    val r = details.route
    val opticalMeters = GeoMath.physicalToOpticalMeters(r.totalPhysicalMeters, r.slackPercent) + details.totalLoopMeters
    val loopTag = if (details.totalLoopMeters > 0.0) {
        " (+${GeoMath.formatCompactMeters(details.totalLoopMeters)} loops)"
    } else ""

    TopInfoSurface(testTag = "route_inspection_card") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                accentColor = SignalAmber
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
internal fun TopPinInspectionInfoCard(pin: AssetPinEntity) {
    val typeEnum = AssetType.entries.find { it.name == pin.assetType }
    val typeLabel = typeEnum?.shortCode ?: pin.assetType
    val loopPart = if (pin.loopMeters > 0.0) {
        "Loop +${GeoMath.formatCompactMeters(pin.loopMeters)} • "
    } else ""
    TopInfoSurface(testTag = "pin_inspection_card") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusBadgeChip(text = typeLabel, accentColor = FiberEmerald)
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
        Text(
            text = "$loopPart${pin.notes.ifBlank { "No field notes" }}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TopRepairInspectionInfoCard(
    repair: RepairLogEntity,
    routeName: String
) {
    TopInfoSurface(borderColor = SignalAmber, testTag = "repair_inspection_card") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
        }
        Text(
            text = "${repair.cause} • ${repair.hardwareUsed} (${repair.otdrLossDb} dB) • ${formatTimestamp(repair.repairedAt)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StatusBadgeChip(
    text: String,
    accentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = accentColor.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = InterFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            ),
            color = accentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

// ============================================================================
// BOTTOM ACTION DOCKS (Actions Only — Strict Primary -> Secondary -> Misc Hierarchy)
// ============================================================================

@Composable
private fun BottomActionDockContainer(
    testTag: String,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 6.dp,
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
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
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
        selected -> MaterialTheme.colorScheme.primary
        else -> tint
    }
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val shape = RoundedCornerShape(12.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(bgColor)
            .clickable(enabled = enabled, onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 6.dp)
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
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = activeTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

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
    BottomActionDockContainer(testTag = "drawing_bottom_hud") {
        // 1. PRIMARY ACTION
        val dropInteraction = remember { MutableInteractionSource() }
        if (session.inputMode == DrawingInputMode.MANUAL) {
            Button(
                onClick = onDropCrosshair,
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
        } else {
            Button(
                onClick = onDropGps,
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

        // 2. SECONDARY ACTIONS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("cancel_drawing_button")
            ) {
                Text("Discard", maxLines = 1)
            }
            FilledTonalButton(
                onClick = onSave,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = FiberEmerald.copy(alpha = 0.22f),
                    contentColor = FiberEmerald
                ),
                modifier = Modifier
                    .weight(1.4f)
                    .height(48.dp)
                    .testTag("save_drawing_button")
            ) {
                Icon(Icons.Default.Check, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Save Route", maxLines = 1)
            }
        }

        // 3. MISCELLANEOUS UTILITIES
        MiscUtilityStrip {
            MiscActionButton(
                icon = Icons.Default.TouchApp,
                label = "Manual",
                selected = session.inputMode == DrawingInputMode.MANUAL,
                onClick = { onSwitchMode(DrawingInputMode.MANUAL) },
                modifier = Modifier.weight(1f)
            )
            MiscActionButton(
                icon = Icons.Default.DirectionsCar,
                label = "Drive",
                selected = session.inputMode == DrawingInputMode.GPS_DRIVE,
                onClick = { onSwitchMode(DrawingInputMode.GPS_DRIVE) },
                modifier = Modifier.weight(1f)
            )
            if (session.inputMode == DrawingInputMode.MANUAL) {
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
                modifier = Modifier.weight(0.9f)
            )
            MiscActionButton(
                icon = Icons.AutoMirrored.Filled.Redo,
                label = "Redo",
                enabled = session.redoStack.isNotEmpty(),
                onClick = onRedo,
                testTag = "drawing_redo_button",
                modifier = Modifier.weight(0.9f)
            )
        }
    }
}

@Composable
internal fun EditRouteActionDock(
    edit: RouteEditSession,
    onMoveHere: () -> Unit,
    onDeleteDot: () -> Unit,
    onFlipOrigin: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    val hasDot = edit.selectedVertexIndex != null
    BottomActionDockContainer(testTag = "edit_route_bottom_hud") {
        // 1. PRIMARY ACTION
        Button(
            onClick = onSave,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("save_edit_route_button")
        ) {
            Icon(Icons.Default.Check, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Save Dots")
        }

        // 2. SECONDARY ACTIONS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text("Cancel")
            }
            FilledTonalButton(
                onClick = onMoveHere,
                enabled = hasDot,
                modifier = Modifier.weight(1.3f).height(48.dp)
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Move Here")
            }
        }

        // 3. MISCELLANEOUS UTILITIES
        MiscUtilityStrip {
            MiscActionButton(
                icon = Icons.Default.SwapHoriz,
                label = "Flip 0m",
                onClick = onFlipOrigin,
                testTag = "flip_origin_button",
                modifier = Modifier.weight(1f)
            )
            MiscActionButton(
                icon = Icons.Default.Delete,
                label = "Del Dot",
                enabled = hasDot,
                tint = MaterialTheme.colorScheme.error,
                onClick = onDeleteDot,
                modifier = Modifier.weight(1f)
            )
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
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(Icons.Default.Edit, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Save / Edit Info")
        }

        // 2. SECONDARY ACTIONS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text("Cancel")
            }
            FilledTonalButton(
                onClick = onMoveHere,
                modifier = Modifier.weight(1.3f).height(48.dp)
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Move Here")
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
        borderColor = SignalAmber
    ) {
        // 1. PRIMARY ACTION
        val snapInteraction = remember { MutableInteractionSource() }
        Button(
            onClick = onSnapCrosshair,
            interactionSource = snapInteraction,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .tactilePressScale(snapInteraction)
                .testTag("snap_repair_crosshair_button")
        ) {
            Icon(Icons.Default.AddLocationAlt, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(primaryLabel)
        }

        // 2. SECONDARY ACTIONS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text("Cancel")
            }
            FilledTonalButton(
                onClick = onSnapGps,
                modifier = Modifier
                    .weight(1.3f)
                    .height(48.dp)
                    .testTag("snap_repair_gps_button")
            ) {
                Icon(Icons.Default.GpsFixed, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Snap GPS")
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
        borderColor = AlertCrimson
    ) {
        // 1. PRIMARY ACTION
        Button(
            onClick = onLogRepairAtFault,
            colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("log_repair_at_fault_button")
        ) {
            Icon(Icons.Default.Build, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Log Repair at Fault")
        }

        // 2. SECONDARY ACTIONS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onExit,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("exit_otdr_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Exit OTDR")
            }
            FilledTonalButton(
                onClick = onCenterGps,
                modifier = Modifier
                    .weight(1.2f)
                    .height(48.dp)
                    .testTag("center_gps_button")
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Center GPS")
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
            colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("inspect_otdr_button")
        ) {
            Icon(Icons.Default.Timeline, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("OTDR Fault Locate")
        }

        // 2. SECONDARY ACTIONS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = onOpenHistory,
                modifier = Modifier
                    .weight(1.2f)
                    .height(48.dp)
                    .testTag("route_repair_history_button")
            ) {
                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Repairs (${details.repairCount})", maxLines = 1)
            }
            FilledTonalButton(
                onClick = onEdit,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Edit", maxLines = 1)
            }
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier
                    .weight(0.9f)
                    .height(48.dp)
                    .testTag("close_inspection_button")
            ) {
                Text("Done", maxLines = 1)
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
    onDelete: () -> Unit
) {
    BottomActionDockContainer(testTag = "pin_inspection_actions") {
        // 1. PRIMARY ACTION
        Button(
            onClick = onEdit,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(Icons.Default.Edit, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Edit Pin Location & Info")
        }

        // 2. SECONDARY + 3. MISC ACTIONS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier.weight(1.1f).height(48.dp)
            ) {
                Text("Done")
            }
            MiscActionButton(
                icon = if (pin.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                label = if (pin.isVisible) "Hide" else "Show",
                onClick = onToggleVisibility,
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
internal fun RepairInspectionActionDock(
    repair: RepairLogEntity,
    onClose: () -> Unit,
    onToggleVisibility: () -> Unit,
    onShareQr: () -> Unit,
    onDelete: () -> Unit
) {
    BottomActionDockContainer(
        testTag = "repair_inspection_actions",
        borderColor = SignalAmber
    ) {
        // 1. PRIMARY ACTION
        Button(
            onClick = onShareQr,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(Icons.Default.QrCode2, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Share Repair QR")
        }

        // 2. SECONDARY + 3. MISC ACTIONS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier.weight(1.1f).height(48.dp)
            ) {
                Text("Done")
            }
            MiscActionButton(
                icon = if (repair.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                label = if (repair.isVisible) "Hide" else "Show",
                onClick = onToggleVisibility,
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
