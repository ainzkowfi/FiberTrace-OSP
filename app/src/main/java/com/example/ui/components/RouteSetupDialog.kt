package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.db.AssetPinEntity
import com.example.data.db.AssetType
import com.example.data.db.FiberRouteWithDetails
import com.example.geo.GeoMath
import com.example.ui.theme.FiberPaletteColors
import com.example.ui.theme.TabularMonoSmall
import com.example.viewmodel.DeleteConfirmTarget
import com.example.viewmodel.DrawingInputMode
import com.example.viewmodel.PendingPinPlacement

@Composable
fun RouteSetupDialog(
    editingRoute: FiberRouteWithDetails? = null,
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
    val presetCores = listOf("6C", "12C", "24C", "48C", "96C", "Custom")
    val existing = editingRoute?.route
    val isEditing = existing != null
    val initialPreset = remember(existing?.uuid) {
        val c = existing?.coreCount
        when {
            c == null -> "24C"
            c in presetCores && c != "Custom" -> c
            else -> "Custom"
        }
    }
    var routeName by remember(existing?.uuid) { mutableStateOf(existing?.name ?: "") }
    var selectedCorePreset by remember(existing?.uuid) { mutableStateOf(initialPreset) }
    var customCoreText by remember(existing?.uuid) {
        mutableStateOf(
            if (existing != null && initialPreset == "Custom") existing.coreCount else "144C"
        )
    }
    var selectedColorHex by remember(existing?.uuid) {
        mutableStateOf(existing?.colorHex ?: FiberPaletteColors.first().second)
    }
    var loopPercentText by remember(existing?.uuid) {
        mutableStateOf((existing?.slackPercent ?: 3.0).toString())
    }
    var inputMode by remember { mutableStateOf(DrawingInputMode.MANUAL) }

    Dialog(onDismissRequest = onDismiss) {
        SmoothDialogEntrance {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("route_setup_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .imePadding()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = if (isEditing) "Edit Fiber Route" else "New Fiber Route",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    if (editingRoute != null) {
                        val totalWithLoops = GeoMath.physicalToOpticalMeters(
                            editingRoute.route.totalPhysicalMeters,
                            editingRoute.route.slackPercent
                        ) + editingRoute.totalLoopMeters
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${editingRoute.vertices.size} dots • Map ${GeoMath.formatCompactMeters(editingRoute.route.totalPhysicalMeters)} • Line ${GeoMath.formatCompactMeters(totalWithLoops)}",
                                style = TabularMonoSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = routeName,
                        onValueChange = { routeName = it },
                        label = { Text("Route / Trunk Name") },
                        placeholder = { Text("e.g., Brgy San Isidro Trunk A") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("route_name_input")
                    )

                    Text(
                        text = "Fiber Core Count",
                        style = MaterialTheme.typography.titleSmall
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_core_input")
                        )
                    }

                    Text(
                        text = "High-Contrast Cable Color",
                        style = MaterialTheme.typography.titleSmall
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
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.outline,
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
                        label = { Text("Loop / Sag Allowance (%)") },
                        supportingText = { Text("Default 3% for pole sag; place Loop pins for exact coil meters") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("slack_percent_input")
                    )

                    AnimatedVisibility(visible = !isEditing) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Starting Drawing Mode",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilterChip(
                                    selected = inputMode == DrawingInputMode.MANUAL,
                                    onClick = { inputMode = DrawingInputMode.MANUAL },
                                    leadingIcon = {
                                        Icon(Icons.Default.TouchApp, contentDescription = null)
                                    },
                                    label = { Text("Manual Dots") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("mode_manual_chip")
                                )
                                FilterChip(
                                    selected = inputMode == DrawingInputMode.GPS_DRIVE,
                                    onClick = { inputMode = DrawingInputMode.GPS_DRIVE },
                                    leadingIcon = {
                                        Icon(Icons.Default.DirectionsCar, contentDescription = null)
                                    },
                                    label = { Text("GPS Drive") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("mode_gps_drive_chip")
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    val resolvedCore = if (selectedCorePreset == "Custom") {
                        customCoreText.trim().ifEmpty { "Custom" }
                    } else selectedCorePreset
                    val resolvedLoop = loopPercentText.toDoubleOrNull() ?: (existing?.slackPercent ?: 3.0)

                    if (existing != null) {
                        OutlinedButton(
                            onClick = {
                                onSaveAndEditDots(
                                    existing.uuid,
                                    routeName,
                                    resolvedCore,
                                    selectedColorHex,
                                    resolvedLoop
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("edit_route_dots_from_form_button")
                        ) {
                            Icon(Icons.Default.EditLocationAlt, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Edit Route Dots on Map")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("cancel_route_setup_button")
                            ) {
                                Text("Cancel")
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
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(52.dp)
                                    .testTag("save_route_details_button")
                            ) {
                                Text("Save Details")
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(56.dp)
                                    .testTag("cancel_route_setup_button")
                            ) {
                                Text("Cancel")
                            }
                            Button(
                                onClick = {
                                    onStartDrawing(routeName, resolvedCore, selectedColorHex, resolvedLoop, inputMode)
                                },
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(56.dp)
                                    .testTag("start_drawing_button")
                            ) {
                                Text("Start Mapping")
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
    onSave: (AssetType, String, String, Double) -> Unit
) {
    var selectedType by remember(pending) { mutableStateOf(pending.initialAssetType) }
    var label by remember(pending) { mutableStateOf("") }
    var notes by remember(pending) { mutableStateOf("") }
    var loopMetersText by remember(pending) { mutableStateOf("20") }
    val loopPresets = listOf("10", "15", "20", "30", "50", "100")

    Dialog(onDismissRequest = onDismiss) {
        SmoothDialogEntrance {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("asset_pin_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .imePadding()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        if (selectedType == AssetType.SLACK_COIL) "Add Fiber Loop Pin" else "Drop Plant Asset Pin",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    if (pending.snappedRouteName != null) {
                        Text(
                            text = "Snapped to ${pending.snappedRouteName} @ ${GeoMath.formatCompactMeters(pending.chainageMeters)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Text(
                            text = "Standalone pin (not within 50m of a fiber line)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssetType.entries.forEach { type ->
                            FilterChip(
                                selected = selectedType == type,
                                onClick = { selectedType = type },
                                label = { Text(type.shortCode) },
                                modifier = Modifier.testTag("asset_type_${type.name}")
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = selectedType == AssetType.SLACK_COIL,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Loop Coil Length (meters)",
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
                                            modifier = Modifier.testTag("loop_preset_${meters}m")
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = loopMetersText,
                                    onValueChange = { loopMetersText = it },
                                    label = { Text("Loop Meters") },
                                    supportingText = { Text("Added to total line length & compensated in OTDR") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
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
                        label = { Text("Asset Label / ID") },
                        placeholder = { Text("e.g., ${selectedType.shortCode}-04") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_label_input")
                    )

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Field Notes (Ports, Splitter, Pole #)") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_notes_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .testTag("cancel_pin_button")
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                val loopM = if (selectedType == AssetType.SLACK_COIL) {
                                    (loopMetersText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                                } else 0.0
                                onSave(selectedType, label, notes, loopM)
                            },
                            modifier = Modifier
                                .weight(1.2f)
                                .height(56.dp)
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
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        },
        title = { Text("Delete $category?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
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
                                    "Cascade Delete Preview (${target.pinPreviews.size} pins, ${target.repairPreviews.size} repairs):"
                                } else {
                                    "Cascade Preview: No attached pins or repairs on this line."
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (totalLinked > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (target.pinPreviews.isNotEmpty()) {
                                HorizontalDivider()
                                Text("Pins to be deleted:", style = MaterialTheme.typography.labelSmall)
                                target.pinPreviews.forEach { line ->
                                    Text("• $line", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (target.repairPreviews.isNotEmpty()) {
                                HorizontalDivider()
                                Text("Repairs to be deleted:", style = MaterialTheme.typography.labelSmall)
                                target.repairPreviews.forEach { line ->
                                    Text("• $line", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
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
                                "Delete fiber line and all ${target.pinPreviews.size} pin(s) & ${target.repairPreviews.size} repair(s)"
                            } else {
                                "Confirm permanent deletion of this fiber line"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    Text(
                        text = "This removes it from the map and marks a deletion tombstone for future peer QR syncs.",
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
    onSave: (String, String, Double) -> Unit
) {
    val isLoopPin = pin.assetType == AssetType.SLACK_COIL.name
    var label by remember(pin.uuid) { mutableStateOf(pin.label) }
    var notes by remember(pin.uuid) { mutableStateOf(pin.notes) }
    var loopMetersText by remember(pin.uuid) {
        mutableStateOf(
            if (pin.loopMeters > 0.0) {
                if (pin.loopMeters % 1.0 == 0.0) pin.loopMeters.toInt().toString() else pin.loopMeters.toString()
            } else "20"
        )
    }
    Dialog(onDismissRequest = onDismiss) {
        SmoothDialogEntrance {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_pin_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .imePadding()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        if (isLoopPin) "Edit Loop Pin Details" else "Edit Pin Details",
                        style = MaterialTheme.typography.titleLarge
                    )
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (isLoopPin) {
                        OutlinedTextField(
                            value = loopMetersText,
                            onValueChange = { loopMetersText = it },
                            label = { Text("Loop Length (meters)") },
                            supportingText = { Text("Compensated in line length & OTDR locate") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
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
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                        ) { Text("Back") }
                        Button(
                            onClick = {
                                val loopM = if (isLoopPin) (loopMetersText.toDoubleOrNull() ?: pin.loopMeters).coerceAtLeast(0.0) else 0.0
                                onSave(label, notes, loopM)
                            },
                            modifier = Modifier
                                .weight(1.2f)
                                .height(52.dp)
                                .testTag("save_pin_edits_button")
                        ) { Text("Save Pin") }
                    }
                }
            }
        }
    }
}
