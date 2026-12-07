package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.AssetPinEntity
import com.example.data.db.AssetType
import com.example.data.db.FiberRouteWithDetails
import com.example.data.db.RepairLogEntity
import com.example.data.db.RepairType
import com.example.geo.GeoMath
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.TabularMonoSmall
import com.example.viewmodel.MainUiState
import java.util.Locale
import kotlin.math.roundToInt

enum class TopStatModalKind {
    LINES,
    REPAIRS,
    PINS,
    LOOPS,
    GPS
}

@Composable
fun TopStatDetailModal(
    kind: TopStatModalKind,
    state: MainUiState,
    onDismiss: () -> Unit,
    onFocusRoute: (FiberRouteWithDetails) -> Unit,
    onFocusPin: (AssetPinEntity) -> Unit,
    onFocusRepair: (RepairLogEntity) -> Unit,
    onCenterGps: () -> Unit,
    onOpenPlantManager: () -> Unit
) {
    val routesById = remember(state.routes) { state.routes.associateBy { it.route.uuid } }
    val loopPins = remember(state.pins) {
        state.pins.filter { it.assetType == AssetType.SLACK_COIL.name }
    }

    val (title, subtitle) = when (kind) {
        TopStatModalKind.LINES -> "Fiber Lines" to "${state.routes.size} mapped routes"
        TopStatModalKind.REPAIRS -> "Field Repairs" to "${state.repairs.size} splice & span logs"
        TopStatModalKind.PINS -> "Asset Pins" to "${state.pins.size} field assets"
        TopStatModalKind.LOOPS -> "Fiber Loops" to "${loopPins.size} slack coil reserves"
        TopStatModalKind.GPS -> "GNSS Telemetry" to if (state.gpsTelemetry.hasGpsFix) "Active position lock" else "Searching satellites"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        SmoothDialogEntrance(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(16.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("top_stat_detail_modal")
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header with Back & Close buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("stat_modal_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("stat_modal_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close"
                            )
                        }
                    }

                    // Summary Banner
                    StatModalSummaryCard(kind = kind, state = state, loopPins = loopPins)

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Itemized Detail List
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (kind) {
                            TopStatModalKind.LINES -> {
                                if (state.routes.isEmpty()) {
                                    item {
                                        EmptyPlantHint(
                                            icon = Icons.Default.Route,
                                            message = "No fiber routes mapped yet",
                                            tip = "Tap + and choose Draw Route to begin."
                                        )
                                    }
                                } else {
                                    items(state.routes, key = { it.route.uuid }) { details ->
                                        val r = details.route
                                        val opticalMeters = GeoMath.physicalToOpticalMeters(
                                            r.totalPhysicalMeters,
                                            r.slackPercent
                                        ) + details.totalLoopMeters
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable {
                                                    onDismiss()
                                                    onFocusRoute(details)
                                                }
                                                .testTag("stat_line_item_${r.uuid}")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    ColorSwatchDot(r.colorHex, size = 14.dp)
                                                    Text(
                                                        text = "${r.name} (${r.coreCount})",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (!r.isVisible) {
                                                        Text(
                                                            "Hidden",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.outline
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "Map ${GeoMath.formatCompactMeters(r.totalPhysicalMeters)} • Optical ${GeoMath.formatCompactMeters(opticalMeters)} (${r.slackPercent.toInt()}% sag)",
                                                    style = TabularMonoSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = "${details.vertices.size} dots • ${details.linkedPinCount} pins • ${details.repairCount} repairs • ${GeoMath.formatCompactMeters(details.totalLoopMeters)} loops",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = "Updated ${formatTimestamp(r.updatedAt)} by ${r.updatedBy}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            TopStatModalKind.REPAIRS -> {
                                if (state.repairs.isEmpty()) {
                                    item {
                                        EmptyPlantHint(
                                            icon = Icons.Default.Build,
                                            message = "No field repairs logged",
                                            tip = "Tap + and choose Log Repair to snap a repair onto fiber."
                                        )
                                    }
                                } else {
                                    items(state.repairs.sortedByDescending { it.repairedAt }, key = { it.uuid }) { rep ->
                                        val routeName = routesById[rep.routeUuid]?.route?.name ?: "Fiber Line"
                                        val mark = if (rep.repairType == RepairType.REPLACED_SPAN.name && rep.endChainageMeters != null) {
                                            "Span ${GeoMath.formatCompactMeters(rep.startChainageMeters)} -> ${GeoMath.formatCompactMeters(rep.endChainageMeters)}"
                                        } else {
                                            "Splice @ ${GeoMath.formatCompactMeters(rep.startChainageMeters)}"
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable {
                                                    onDismiss()
                                                    onFocusRepair(rep)
                                                }
                                                .testTag("stat_repair_item_${rep.uuid}")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = routeName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "$mark • Loss ${rep.otdrLossDb} dB",
                                                    style = TabularMonoSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = "${rep.cause} • ${rep.hardwareUsed}",
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                                if (rep.notes.isNotBlank()) {
                                                    Text(
                                                        text = rep.notes,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Text(
                                                    text = "${formatTimestamp(rep.repairedAt)} • Tech: ${rep.repairedBy}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            TopStatModalKind.PINS, TopStatModalKind.LOOPS -> {
                                val targetPins = if (kind == TopStatModalKind.LOOPS) loopPins else state.pins
                                if (targetPins.isEmpty()) {
                                    item {
                                        EmptyPlantHint(
                                            icon = if (kind == TopStatModalKind.LOOPS) Icons.Default.Loop else Icons.Default.Place,
                                            message = if (kind == TopStatModalKind.LOOPS) "No fiber loops recorded" else "No asset pins placed",
                                            tip = "Tap + and choose Drop Pin to record OLT, NAP, closures, or loops."
                                        )
                                    }
                                } else {
                                    items(targetPins, key = { it.uuid }) { pin ->
                                        val typeEnum = AssetType.entries.find { it.name == pin.assetType }
                                        val routeName = pin.routeUuid?.let { routesById[it]?.route?.name } ?: "Standalone"
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable {
                                                    onDismiss()
                                                    onFocusPin(pin)
                                                }
                                                .testTag("stat_pin_item_${pin.uuid}")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    val pinTypeEnum = typeEnum ?: AssetPinVisuals.fromName(pin.assetType)
                                                    AssetPinShapeIcon(type = pinTypeEnum, size = 16.dp)
                                                    Text(
                                                        text = typeEnum?.shortCode ?: pin.assetType,
                                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                        color = AssetPinVisuals.composeColor(pinTypeEnum)
                                                    )
                                                    Text(
                                                        text = pin.label,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (pin.loopMeters > 0.0) {
                                                        Text(
                                                            text = "+${GeoMath.formatCompactMeters(pin.loopMeters)}",
                                                            style = TabularMonoSmall,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "$routeName @ ${GeoMath.formatCompactMeters(pin.chainageMeters)}",
                                                    style = TabularMonoSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = String.format(Locale.US, "%.5f, %.5f", pin.latitude, pin.longitude),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (pin.notes.isNotBlank()) {
                                                    Text(
                                                        text = pin.notes,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            TopStatModalKind.GPS -> {
                                item {
                                    val gps = state.gpsTelemetry
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            GpsDetailRow(
                                                "Status",
                                                if (gps.hasGpsFix) "Locked (${gps.provider.uppercase(Locale.US)})" else "Acquiring satellite fix"
                                            )
                                            GpsDetailRow(
                                                "Coordinates",
                                                if (gps.latitude != null && gps.longitude != null) {
                                                    String.format(Locale.US, "%.6f, %.6f", gps.latitude, gps.longitude)
                                                } else "Unavailable"
                                            )
                                            GpsDetailRow(
                                                "Accuracy",
                                                if (gps.accuracyMeters > 0f) "±${gps.accuracyMeters.roundToInt()} m" else "—"
                                            )
                                            GpsDetailRow(
                                                "Motion",
                                                if (gps.isStationary) "Stationary" else String.format(Locale.US, "%.1f m/s", gps.speedMps)
                                            )
                                            GpsDetailRow(
                                                "Heading / Compass",
                                                "${gps.effectiveBearing.roundToInt()}°"
                                            )
                                            GpsDetailRow(
                                                "Crosshair Center",
                                                String.format(
                                                    Locale.US,
                                                    "%.5f, %.5f (z%.1f)",
                                                    state.cameraCenter.latitude,
                                                    state.cameraCenter.longitude,
                                                    state.cameraZoom
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Footer Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("stat_modal_dismiss_button")
                        ) {
                            Text("Close")
                        }
                        if (kind == TopStatModalKind.GPS) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onCenterGps()
                                },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(48.dp)
                                    .testTag("stat_modal_center_gps_button")
                            ) {
                                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Center Map", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } else {
                            FilledTonalButton(
                                onClick = {
                                    onDismiss()
                                    onOpenPlantManager()
                                },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(48.dp)
                                    .testTag("stat_modal_plant_manager_button")
                            ) {
                                Text("Manage All", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatModalSummaryCard(
    kind: TopStatModalKind,
    state: MainUiState,
    loopPins: List<AssetPinEntity>
) {
    val totalPhysical = remember(state.routes) {
        state.routes.sumOf { it.route.totalPhysicalMeters }
    }
    val totalOptical = remember(state.routes) {
        state.routes.sumOf { d ->
            GeoMath.physicalToOpticalMeters(d.route.totalPhysicalMeters, d.route.slackPercent) + d.totalLoopMeters
        }
    }
    val totalLoopMeters = remember(loopPins) {
        loopPins.sumOf { it.loopMeters }
    }
    val avgLoss = remember(state.repairs) {
        if (state.repairs.isEmpty()) 0.0 else state.repairs.map { it.otdrLossDb }.average()
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            when (kind) {
                TopStatModalKind.LINES -> {
                    val visibleCount = state.routes.count { it.route.isVisible }
                    Text(
                        text = "${state.routes.size} Routes ($visibleCount visible)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Map ${GeoMath.formatMeters(totalPhysical)} • Optical ${GeoMath.formatMeters(totalOptical)}",
                        style = TabularMonoMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                TopStatModalKind.REPAIRS -> {
                    val spanCount = state.repairs.count { it.repairType == RepairType.REPLACED_SPAN.name }
                    val pointCount = state.repairs.size - spanCount
                    Text(
                        text = "$pointCount Splices • $spanCount Replaced Spans",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Average Splice Loss: ${String.format(Locale.US, "%.2f", avgLoss)} dB",
                        style = TabularMonoMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                TopStatModalKind.PINS -> {
                    val breakdown = AssetType.entries.mapNotNull { type ->
                        val c = state.pins.count { it.assetType == type.name }
                        if (c > 0) "${type.shortCode}:$c" else null
                    }.joinToString(" • ").ifEmpty { "No pins recorded" }
                    Text(
                        text = "${state.pins.size} Total Asset Pins",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = breakdown,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                TopStatModalKind.LOOPS -> {
                    Text(
                        text = "${loopPins.size} Service / Slack Coils",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Total Coiled Reserve: ${GeoMath.formatMeters(totalLoopMeters)}",
                        style = TabularMonoMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                TopStatModalKind.GPS -> {
                    val gps = state.gpsTelemetry
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = Icons.Default.GpsFixed,
                            contentDescription = null,
                            tint = if (gps.hasGpsFix) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (gps.hasGpsFix) "GNSS Fix Active" else "Waiting for GNSS Fix",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Text(
                        text = "Click Center Map to jump camera to your GPS location.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun GpsDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TabularMonoSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
