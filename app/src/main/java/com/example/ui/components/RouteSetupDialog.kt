package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.AssetPinEntity
import com.example.data.db.AssetType
import com.example.media.PhotoAttachmentCodec
import com.example.data.db.FiberRouteWithDetails
import com.example.geo.GeoMath
import com.example.ui.theme.FiberPaletteColors
import com.example.ui.theme.TabularMonoSmall
import com.example.viewmodel.DeleteConfirmTarget
import com.example.viewmodel.DrawingInputMode
import com.example.viewmodel.PendingPinPlacement

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteSetupDialog(
    editingRoute: FiberRouteWithDetails? = null,
    isAlreadyEditingDots: Boolean = false,
    onDismiss: () -> Unit,
    onStartDrawing: (
        name: String,
        coreCount: String,
        colorHex: String,
        slackPercent: Double,
        inputMode: DrawingInputMode
    ) -> Unit,
    onSaveEditedDetails: (
        routeUuid: String,
        name: String,
        coreCount: String,
        colorHex: String,
        slackPercent: Double
    ) -> Unit = { _, _, _, _, _ -> },
    onSaveAndEditDots: (
        routeUuid: String,
        name: String,
        coreCount: String,
        colorHex: String,
        slackPercent: Double
    ) -> Unit = { _, _, _, _, _ -> }
) {
    val presetCores = listOf("1C", "2C", "4C", "8C", "16C", "32C", "64C", "128C", "Custom")
    val existing = editingRoute?.route
    val isEditing = existing != null
    val initialPreset = remember(existing?.uuid) {
        val c = existing?.coreCount
        when {
            c == null -> "1C"
            c in presetCores && c != "Custom" -> c
            else -> "Custom"
        }
    }
    var routeName by remember(existing?.uuid) { mutableStateOf(existing?.name ?: "") }
    var selectedCorePreset by remember(existing?.uuid) { mutableStateOf(initialPreset) }
    var customCoreText by remember(existing?.uuid) {
        mutableStateOf(
            if (existing != null && initialPreset == "Custom") existing.coreCount else "256C"
        )
    }
    var selectedColorHex by remember(existing?.uuid) {
        mutableStateOf(existing?.colorHex ?: FiberPaletteColors.first().second)
    }
    var loopPercentText by remember(existing?.uuid) {
        val initialSlack = existing?.slackPercent ?: 3.0
        mutableStateOf(
            if (initialSlack % 1.0 == 0.0) initialSlack.toInt().toString() else initialSlack.toString()
        )
    }
    var inputMode by remember { mutableStateOf(DrawingInputMode.MANUAL) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        SmoothDialogEntrance(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 16.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("route_setup_dialog")
            ) {
                BoxWithConstraints {
                    val compactWidth = maxWidth < 360.dp
                    Column(
                        modifier = Modifier
                            .padding(if (compactWidth) 16.dp else 24.dp)
                            .imePadding()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Cable,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Text(
                            text = if (isEditing) "Edit Fiber Route" else "New Fiber Route",
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("close_route_setup_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close route setup")
                        }
                    }

                    if (editingRoute != null) {
                        val totalWithLoops = GeoMath.physicalToOpticalMeters(
                            editingRoute.route.totalPhysicalMeters,
                            editingRoute.route.slackPercent
                        ) + editingRoute.totalLoopMeters
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${editingRoute.vertices.size} dots • Map ${GeoMath.formatCompactMeters(editingRoute.route.totalPhysicalMeters)} • Line ${GeoMath.formatCompactMeters(totalWithLoops)}",
                                style = TabularMonoSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = routeName,
                        onValueChange = { routeName = it },
                        label = { Text("Route / Trunk Name") },
                        placeholder = { Text("e.g., Brgy San Isidro Trunk A") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("route_name_input")
                    )

                    Text(
                        text = "Core Count",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presetCores.forEach { preset ->
                            FilterChip(
                                selected = selectedCorePreset == preset,
                                onClick = { selectedCorePreset = preset },
                                label = { Text(preset) },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                modifier = Modifier.testTag("core_chip_$preset")
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = selectedCorePreset == "Custom",
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        OutlinedTextField(
                            value = customCoreText,
                            onValueChange = { customCoreText = it },
                            label = { Text("Custom Core Count") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_core_input")
                        )
                    }

                    Text(
                        text = "Cable Color",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FiberPaletteColors.forEach { (label, hex) ->
                            val selected = selectedColorHex == hex
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(parseColorHex(hex))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColorHex = hex }
                                    .testTag("color_swatch_$label"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected $label",
                                        tint = Color.Black
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = loopPercentText,
                        onValueChange = { loopPercentText = it },
                        label = { Text("Slack / Sag (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("slack_percent_input")
                    )

                    AnimatedVisibility(visible = !isEditing) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Input Mode",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SingleChoiceSegmentedButtonRow(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val modeChoices = listOf(
                                    Triple(DrawingInputMode.MANUAL, if (compactWidth) "Manual" else "Manual Dots", "mode_manual_chip"),
                                    Triple(DrawingInputMode.AUTO_ROAD, "Auto-Road", "mode_auto_road_chip"),
                                    Triple(DrawingInputMode.GPS_DRIVE, if (compactWidth) "Drive" else "GPS Drive", "mode_gps_drive_chip")
                                )
                                modeChoices.forEachIndexed { index, (mode, label, tag) ->
                                    SegmentedButton(
                                        selected = inputMode == mode,
                                        onClick = { inputMode = mode },
                                        shape = SegmentedButtonDefaults.itemShape(index = index, count = modeChoices.size),
                                        icon = {},
                                        modifier = Modifier.testTag(tag)
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = if (compactWidth) 11.sp else 12.sp,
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
                    }

                    Spacer(Modifier.height(2.dp))
                    val resolvedCore = if (selectedCorePreset == "Custom") {
                        customCoreText.trim().ifEmpty { "Custom" }
                    } else selectedCorePreset
                    val resolvedLoop = loopPercentText.toDoubleOrNull() ?: (existing?.slackPercent ?: 3.0)
                    val compactBtnPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)

                    if (existing != null) {
                        if (!isAlreadyEditingDots) {
                            FilledTonalButton(
                                onClick = {
                                    onSaveAndEditDots(
                                        existing.uuid,
                                        routeName,
                                        resolvedCore,
                                        selectedColorHex,
                                        resolvedLoop
                                    )
                                },
                                shape = CircleShape,
                                contentPadding = compactBtnPadding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("edit_route_dots_from_form_button")
                            ) {
                                Icon(Icons.Default.EditLocationAlt, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Edit Dots on Map", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                shape = CircleShape,
                                contentPadding = compactBtnPadding,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("cancel_route_setup_button")
                            ) {
                                Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = {
                                    onSaveEditedDetails(
                                        existing.uuid,
                                        routeName,
                                        resolvedCore,
                                        selectedColorHex,
                                        resolvedLoop
                                    )
                                },
                                shape = CircleShape,
                                contentPadding = compactBtnPadding,
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = 48.dp)
                                    .testTag("save_route_details_button")
                            ) {
                                Text("Save", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                shape = CircleShape,
                                contentPadding = compactBtnPadding,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("cancel_route_setup_button")
                            ) {
                                Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = {
                                    onStartDrawing(routeName, resolvedCore, selectedColorHex, resolvedLoop, inputMode)
                                },
                                shape = CircleShape,
                                contentPadding = compactBtnPadding,
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = 48.dp)
                                    .testTag("start_drawing_button")
                            ) {
                                Text("Start Mapping", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable
fun AssetPinDialog(
    pending: PendingPinPlacement,
    onDismiss: () -> Unit,
    onUseGps: () -> Unit = {},
    onSave: (AssetType, String, String, Double, List<String>) -> Unit
) {
    var selectedType by remember(pending.placementId) { mutableStateOf(pending.initialAssetType) }
    var label by remember(pending.placementId) { mutableStateOf("") }
    var notes by remember(pending.placementId) { mutableStateOf("") }
    var loopMetersText by remember(pending.placementId) { mutableStateOf("20") }
    var photoIds by remember(pending.placementId) { mutableStateOf<List<String>>(emptyList()) }
    val loopPresets = listOf("10", "15", "20", "30", "50", "100")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        SmoothDialogEntrance(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(16.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("asset_pin_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .padding(24.dp)
                        .imePadding()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val headerColor = AssetPinVisuals.composeColor(selectedType)
                        Surface(
                            shape = CircleShape,
                            color = headerColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.5.dp, headerColor.copy(alpha = 0.55f)),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                AssetPinShapeIcon(
                                    type = selectedType,
                                    size = 24.dp,
                                    modifier = Modifier.testTag("selected_asset_pin_shape")
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (selectedType == AssetType.SLACK_COIL) "Add Fiber Loop" else "Drop Asset Pin",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = if (pending.snappedRouteName != null) {
                                    "${pending.snappedRouteName} @ ${GeoMath.formatCompactMeters(pending.chainageMeters)}"
                                } else {
                                    "Standalone pin"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (pending.snappedRouteName != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("close_asset_pin_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close pin dialog")
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = String.format(
                                        java.util.Locale.US,
                                        "%.5f, %.5f",
                                        pending.latitude,
                                        pending.longitude
                                    ),
                                    style = TabularMonoSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("pin_coordinates_text")
                                )
                                Text(
                                    text = if (pending.snappedRouteName != null) {
                                        "Snapped @ ${GeoMath.formatCompactMeters(pending.chainageMeters)}"
                                    } else {
                                        "No route within 50m"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalButton(
                                onClick = onUseGps,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("pin_use_gps_button")
                            ) {
                                Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Use My GPS", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Pin Type",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        AssetType.entries.chunked(2).forEach { rowTypes ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowTypes.forEach { type ->
                                    val isSelected = selectedType == type
                                    val typeColor = AssetPinVisuals.composeColor(type)
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (isSelected) {
                                            typeColor.copy(alpha = 0.16f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainer
                                        },
                                        border = BorderStroke(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) {
                                                typeColor
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                            }
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 52.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .pointerHoverHand()
                                            .clickable { selectedType = type }
                                            .testTag("asset_type_${type.name}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                                        ) {
                                            AssetPinShapeIcon(
                                                type = type,
                                                size = 22.dp,
                                                modifier = Modifier.testTag("asset_shape_${type.name}")
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = type.shortCode,
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                    color = if (isSelected) {
                                                        MaterialTheme.colorScheme.onSurface
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = type.label,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                                if (rowTypes.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = selectedType == AssetType.SLACK_COIL,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Loop Length (m)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    loopPresets.forEach { meters ->
                                        FilterChip(
                                            selected = loopMetersText.trim() == meters,
                                            onClick = { loopMetersText = meters },
                                            label = { Text("${meters}m") },
                                            shape = CircleShape,
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                                            ),
                                            modifier = Modifier.testTag("loop_preset_${meters}m")
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = loopMetersText,
                                    onValueChange = { loopMetersText = it },
                                    label = { Text("Loop Meters") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("loop_meters_input")
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Label") },
                        placeholder = { Text("e.g., ${selectedType.shortCode}-04") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_label_input")
                    )

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes") },
                        minLines = 2,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_notes_input")
                    )

                    FieldPhotoPickerSection(
                        photoIds = photoIds,
                        onPhotoIdsChanged = { photoIds = it }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cancel_pin_button")
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                val loopM = if (selectedType == AssetType.SLACK_COIL) {
                                    (loopMetersText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                                } else 0.0
                                onSave(selectedType, label, notes, loopM, photoIds)
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp)
                                .testTag("save_pin_button")
                        ) {
                            Text(if (selectedType == AssetType.SLACK_COIL) "Save Loop" else "Save Pin")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DeleteConfirmDialog(
    target: DeleteConfirmTarget,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var confirmedCascade by remember(target) { mutableStateOf(false) }

    val (category, label) = when (target) {
        is DeleteConfirmTarget.Route -> "Fiber Route" to target.label
        is DeleteConfirmTarget.Pin -> "Asset Pin" to target.label
        is DeleteConfirmTarget.Repair -> "Repair Log" to target.label
    }
    val requiresExtraConfirm = target is DeleteConfirmTarget.Route

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.DeleteForever,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        },
        title = { Text("Delete $category?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        if (target is DeleteConfirmTarget.Route) {
                            val loopNote = if (target.totalLoopMeters > 0.0) {
                                " + ${GeoMath.formatCompactMeters(target.totalLoopMeters)} loops"
                            } else ""
                            Text(
                                text = "${target.coreCount} • ${target.vertexCount} dots • ${GeoMath.formatCompactMeters(target.physicalMeters)}$loopNote",
                                style = TabularMonoSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                if (target is DeleteConfirmTarget.Route) {
                    val totalLinked = target.pinPreviews.size + target.repairPreviews.size
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(12.dp)
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (totalLinked > 0) {
                                    "Also deletes ${target.pinPreviews.size} pin(s), ${target.repairPreviews.size} repair(s):"
                                } else {
                                    "No attached pins or repairs."
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (totalLinked > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (target.pinPreviews.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Text("Pins:", style = MaterialTheme.typography.labelSmall)
                                target.pinPreviews.forEach { line ->
                                    Text("• $line", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (target.repairPreviews.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Text("Repairs:", style = MaterialTheme.typography.labelSmall)
                                target.repairPreviews.forEach { line ->
                                    Text("• $line", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { confirmedCascade = !confirmedCascade }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = confirmedCascade,
                            onCheckedChange = { confirmedCascade = it },
                            modifier = Modifier.testTag("confirm_cascade_delete_checkbox")
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (totalLinked > 0) {
                                "Delete line + ${target.pinPreviews.size} pin(s) & ${target.repairPreviews.size} repair(s)"
                            } else {
                                "Confirm permanent deletion"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    Text(
                        text = "Removes item from map and syncs deletion to peers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onConfirm()
                },
                enabled = !requiresExtraConfirm || confirmedCascade,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_delete_button")
            ) {
                Text(if (requiresExtraConfirm) "Delete All" else "Delete")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("cancel_delete_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun EditPinMetadataDialog(
    pin: AssetPinEntity,
    onDismiss: () -> Unit,
    onSave: (String, String, Double, List<String>) -> Unit
) {
    val isLoopPin = pin.assetType == AssetType.SLACK_COIL.name
    var label by remember(pin.uuid) { mutableStateOf(pin.label) }
    var notes by remember(pin.uuid) { mutableStateOf(pin.notes) }
    var photoIds by remember(pin.uuid) { mutableStateOf(PhotoAttachmentCodec.decode(pin.photoPaths)) }
    var loopMetersText by remember(pin.uuid) {
        mutableStateOf(
            if (pin.loopMeters > 0.0) {
                if (pin.loopMeters % 1.0 == 0.0) pin.loopMeters.toInt().toString() else pin.loopMeters.toString()
            } else "20"
        )
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        SmoothDialogEntrance(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(16.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_pin_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .padding(24.dp)
                        .imePadding()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val pinAssetType = AssetPinVisuals.fromName(pin.assetType)
                        val pinAccent = AssetPinVisuals.composeColor(pinAssetType)
                        Surface(
                            shape = CircleShape,
                            color = pinAccent.copy(alpha = 0.16f),
                            border = BorderStroke(1.5.dp, pinAccent.copy(alpha = 0.55f)),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                AssetPinShapeIcon(type = pinAssetType, size = 24.dp)
                            }
                        }
                        Text(
                            text = if (isLoopPin) "Edit Loop" else "Edit Pin",
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("close_edit_pin_dialog_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close edit pin")
                        }
                    }
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Label") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (isLoopPin) {
                        OutlinedTextField(
                            value = loopMetersText,
                            onValueChange = { loopMetersText = it },
                            label = { Text("Loop Length (m)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_loop_meters_input")
                        )
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes") },
                        minLines = 2,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    FieldPhotoPickerSection(
                        photoIds = photoIds,
                        onPhotoIdsChanged = { photoIds = it }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) { Text("Back") }
                        Button(
                            onClick = {
                                val loopM = if (isLoopPin) (loopMetersText.toDoubleOrNull() ?: pin.loopMeters).coerceAtLeast(0.0) else 0.0
                                onSave(label, notes, loopM, photoIds)
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp)
                                .testTag("save_pin_edits_button")
                        ) { Text("Save") }
                    }
                }
            }
        }
    }
}
