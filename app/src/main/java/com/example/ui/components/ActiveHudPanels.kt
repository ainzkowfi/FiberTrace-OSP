package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CenterFocusStrong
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
import androidx.compose.material3.FilterChip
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
import com.example.media.PhotoAttachmentCodec
import com.example.ui.theme.InterFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TabularMonoSmall
import com.example.viewmodel.DrawingInputMode
import com.example.viewmodel.DrawingSession
import com.example.viewmodel.EditRouteToolTab
import com.example.viewmodel.ExtendDirection
import com.example.viewmodel.OtdrSession
import com.example.viewmodel.RepairPickSession
import com.example.viewmodel.RoadMeasureSession
import com.example.viewmodel.RouteEditSession

private val CompactButtonPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)

// ============================================================================
// LOW-PROFILE BOTTOM PEEK SHEETS (Single-Slot Contextual UI, maxHeight = 190.dp)
// ============================================================================

@Composable
private fun BottomActionDockContainer(
    testTag: String,
    accentColor: Color? = null,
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
        tonalElevation = 5.dp,
        shadowElevation = 8.dp,
        modifier = Modifier
            .widthIn(max = 580.dp)
            .fillMaxWidth()
            .heightIn(max = 190.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun PeekHeaderNavButton(
    onClick: () -> Unit,
    isBack: Boolean,
    contentDescription: String,
    testTag: String? = null
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .pointerHoverHand()
            .clickable(onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Icon(
            imageVector = if (isBack) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Close,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun HeaderIconPillButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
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
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow)
            .pointerHoverHand()
            .clickable(enabled = enabled, onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = activeTint,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun MiscUtilityStrip(content: @Composable RowScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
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
    val shape = RoundedCornerShape(12.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(shape)
            .background(bgColor)
            .pointerHoverHand()
            .clickable(enabled = enabled, onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 3.dp, vertical = 3.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = activeTint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = InterFamily,
                    fontSize = 9.5.sp,
                    lineHeight = 10.5.sp,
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
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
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
        // 1. Compact Header + GPS/Undo/Redo Utilities
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            PeekHeaderNavButton(
                onClick = onCancel,
                isBack = true,
                contentDescription = "Exit draw route",
                testTag = "top_drawing_back_button"
            )
            ColorSwatchDot(session.colorHex, size = 12.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${session.name} (${session.coreCount})",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Map ${GeoMath.formatCompactMeters(session.physicalMeters)} • Opt ${GeoMath.formatCompactMeters(session.opticalMeters)} • ${session.vertices.size} dots",
                    style = TabularMonoSmall.copy(fontSize = 10.5.sp),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (session.inputMode != DrawingInputMode.GPS_DRIVE) {
                HeaderIconPillButton(
                    icon = Icons.Default.GpsFixed,
                    contentDescription = "GPS Dot",
                    onClick = onDropGps,
                    testTag = "drop_dot_gps_button"
                )
            } else {
                HeaderIconPillButton(
                    icon = if (session.gpsPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    contentDescription = if (session.gpsPaused) "Resume GPS Drive" else "Pause GPS Drive",
                    selected = !session.gpsPaused,
                    onClick = onTogglePause
                )
            }
            HeaderIconPillButton(
                icon = Icons.AutoMirrored.Filled.Undo,
                contentDescription = "Undo dot",
                enabled = session.vertices.isNotEmpty(),
                onClick = onUndo,
                testTag = "drawing_undo_button"
            )
            HeaderIconPillButton(
                icon = Icons.AutoMirrored.Filled.Redo,
                contentDescription = "Redo dot",
                enabled = session.redoStack.isNotEmpty(),
                onClick = onRedo,
                testTag = "drawing_redo_button"
            )
        }

        // 2. Drawing Mode Segmented Control
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val compactSegments = maxWidth < 340.dp
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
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
                                fontSize = 11.sp,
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

        // 3. Primary + Discard/Save Row
        val dropInteraction = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onCancel,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(0.75f)
                    .height(48.dp)
                    .testTag("cancel_drawing_button")
            ) {
                Text("Discard", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            when (session.inputMode) {
                DrawingInputMode.MANUAL -> Button(
                    onClick = onDropCrosshair,
                    shape = CircleShape,
                    contentPadding = CompactButtonPadding,
                    interactionSource = dropInteraction,
                    modifier = Modifier
                        .weight(1.45f)
                        .height(48.dp)
                        .tactilePressScale(dropInteraction)
                        .testTag("drop_dot_crosshair_button")
                ) {
                    Icon(Icons.Default.AddLocationAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Drop Dot", fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DrawingInputMode.AUTO_ROAD -> Button(
                    onClick = onDropCrosshair,
                    shape = CircleShape,
                    contentPadding = CompactButtonPadding,
                    interactionSource = dropInteraction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .weight(1.45f)
                        .height(48.dp)
                        .tactilePressScale(dropInteraction)
                        .testTag("drop_dot_crosshair_button")
                ) {
                    Icon(Icons.Default.Route, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (session.vertices.isEmpty()) "Point A" else "Trace Road",
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DrawingInputMode.GPS_DRIVE -> Button(
                    onClick = onDropGps,
                    shape = CircleShape,
                    contentPadding = CompactButtonPadding,
                    interactionSource = dropInteraction,
                    modifier = Modifier
                        .weight(1.45f)
                        .height(48.dp)
                        .tactilePressScale(dropInteraction)
                        .testTag("force_gps_dot_button")
                ) {
                    Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("GPS Dot", fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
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
                    .weight(0.9f)
                    .height(48.dp)
                    .testTag("save_drawing_button")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(3.dp))
                Text("Save", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        // 1. Compact Header with live fiber calculation
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            PeekHeaderNavButton(
                onClick = onClose,
                isBack = true,
                contentDescription = "Exit road measure",
                testTag = "top_road_measure_back_button"
            )
            ColorSwatchDot("#FFB300", size = 12.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Road: ${GeoMath.formatCompactMeters(session.roadMeters)} • Fiber: ${GeoMath.formatCompactMeters(session.totalFiberNeededMeters)}",
                    style = TabularMonoSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "+${session.slackPercent.toInt()}% sag • +${session.loopReserveMeters.toInt()}m loop • ~${session.estimatedPoles} poles",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusBadgeChip(
                text = "${session.vertices.size} pts",
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        }

        // 2. Utility Strip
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

        // 3. Action Buttons Row
        val dropInteraction = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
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
                    .weight(1.45f)
                    .height(48.dp)
                    .tactilePressScale(dropInteraction)
                    .testTag("measure_drop_pin_button")
            ) {
                Icon(Icons.Default.Route, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (session.vertices.isEmpty()) "Pin A @ Crosshair" else "Pin B @ Crosshair",
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(
                onClick = onUseAsRoute,
                enabled = session.vertices.size >= 2,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("measure_to_route_button")
            ) {
                Icon(Icons.Default.AddLocationAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text("Use Route", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    onMoveToGps: () -> Unit = {},
    onDeleteDot: () -> Unit,
    onFlipOrigin: () -> Unit,
    onEditDetails: () -> Unit = {},
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    val selectedIdx = edit.selectedVertexIndex
    val hasDot = selectedIdx != null && selectedIdx in edit.vertices.indices
    val canDelete = hasDot && edit.vertices.size > 2
    val isFromStart = edit.extendDirection == ExtendDirection.FROM_START
    val selectedDot = if (hasDot && selectedIdx != null) edit.vertices[selectedIdx] else null
    val selectedOrigin = if (hasDot && selectedIdx != null) edit.vertexOriginals[selectedIdx] else null
    val dotMoveDelta = if (selectedDot != null && selectedOrigin != null) {
        GeoMath.haversineMeters(selectedOrigin, selectedDot)
    } else 0.0
    val selectedLabel = if (hasDot && selectedIdx != null && selectedDot != null) {
        val mark = if (selectedIdx == 0) {
            "0m Origin"
        } else {
            GeoMath.formatCompactMeters(edit.selectedChainageMeters ?: 0.0)
        }
        val deltaTxt = if (dotMoveDelta > 0.5) " • Δ${GeoMath.formatCompactMeters(dotMoveDelta)}" else ""
        "#$selectedIdx • $mark$deltaTxt"
    } else {
        "Tap dot or + (${edit.vertices.size} dots)"
    }
    val selectedCoordLabel = selectedDot?.let {
        String.format(java.util.Locale.US, "%.5f, %.5f", it.latitude, it.longitude)
    }

    BottomActionDockContainer(
        testTag = "edit_route_bottom_hud",
        accentColor = when {
            edit.toolTab == EditRouteToolTab.EXTEND_LINE && isFromStart -> MaterialTheme.colorScheme.tertiary
            edit.toolTab == EditRouteToolTab.EXTEND_LINE && edit.inputMode == DrawingInputMode.AUTO_ROAD -> MaterialTheme.colorScheme.secondary
            else -> null
        }
    ) {
        // 1. Compact Header + Details + History + Flip 0m
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            PeekHeaderNavButton(
                onClick = onCancel,
                isBack = true,
                contentDescription = "Exit edit route",
                testTag = "top_edit_route_back_button"
            )
            ColorSwatchDot(edit.route.colorHex, size = 11.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = edit.route.name,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${GeoMath.formatCompactMeters(edit.physicalMeters)} • ${edit.vertices.size} dots",
                    style = TabularMonoSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HeaderIconPillButton(
                icon = Icons.Default.Edit,
                contentDescription = "Edit route details",
                onClick = onEditDetails,
                testTag = "edit_route_details_button"
            )
            if (edit.toolTab == EditRouteToolTab.EXTEND_LINE) {
                if (edit.inputMode != DrawingInputMode.GPS_DRIVE) {
                    HeaderIconPillButton(
                        icon = Icons.Default.GpsFixed,
                        contentDescription = "Drop GPS dot",
                        onClick = onDropGps,
                        testTag = "edit_drop_dot_gps_button"
                    )
                } else {
                    HeaderIconPillButton(
                        icon = if (edit.gpsPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = if (edit.gpsPaused) "Resume" else "Pause",
                        selected = !edit.gpsPaused,
                        onClick = onTogglePause,
                        testTag = "edit_gps_pause_button"
                    )
                }
            }
            HeaderIconPillButton(
                icon = Icons.AutoMirrored.Filled.Undo,
                contentDescription = "Undo edit",
                enabled = edit.undoHistory.isNotEmpty(),
                onClick = onUndo,
                testTag = "edit_undo_button"
            )
            HeaderIconPillButton(
                icon = Icons.AutoMirrored.Filled.Redo,
                contentDescription = "Redo edit",
                enabled = edit.redoHistory.isNotEmpty(),
                onClick = onRedo,
                testTag = "edit_redo_button"
            )
            HeaderIconPillButton(
                icon = Icons.Default.SwapHoriz,
                contentDescription = "Flip 0m origin",
                onClick = onFlipOrigin,
                testTag = "flip_origin_button"
            )
        }

        // 2. Sub-Mode Tabs: Adjust Dots | Extend Line
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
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
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (edit.toolTab == EditRouteToolTab.ADJUST_DOTS) {
            // 3A. Compact Vertex Stepper + Coords + Delete Dot
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onSelectPrevDot,
                        enabled = edit.vertices.isNotEmpty(),
                        modifier = Modifier
                            .size(34.dp)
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
                            style = TabularMonoSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp),
                            color = if (hasDot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (selectedCoordLabel != null) {
                            Text(
                                text = selectedCoordLabel,
                                style = TabularMonoSmall.copy(fontSize = 9.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onSelectNextDot,
                        enabled = edit.vertices.isNotEmpty(),
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("edit_next_dot_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next dot"
                        )
                    }
                    IconButton(
                        onClick = onDeleteDot,
                        enabled = canDelete,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("edit_delete_dot_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete selected dot",
                            tint = if (canDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // 4A. Cancel + Move to Aim + Move to GPS + Save Changes
            val snapInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = CircleShape,
                    contentPadding = CompactButtonPadding,
                    modifier = Modifier
                        .weight(0.85f)
                        .height(42.dp)
                        .testTag("cancel_edit_route_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Cancel", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onMoveHere,
                    enabled = hasDot,
                    shape = CircleShape,
                    contentPadding = CompactButtonPadding,
                    interactionSource = snapInteraction,
                    modifier = Modifier
                        .weight(0.95f)
                        .height(42.dp)
                        .tactilePressScale(snapInteraction)
                        .testTag("edit_move_dot_button")
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("To Aim", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = onMoveToGps,
                    enabled = hasDot,
                    shape = CircleShape,
                    contentPadding = CompactButtonPadding,
                    modifier = Modifier
                        .weight(0.95f)
                        .height(42.dp)
                        .testTag("edit_move_dot_gps_button")
                ) {
                    Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("To GPS", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        .weight(1f)
                        .height(42.dp)
                        .testTag("save_edit_route_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Save", fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            // 3B. Compact Direction & Input Mode Chips Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = edit.extendDirection == ExtendDirection.FROM_END,
                    onClick = { onSetExtendDirection(ExtendDirection.FROM_END) },
                    label = { Text("End (Tail)", fontSize = 11.sp) },
                    modifier = Modifier.testTag("edit_extend_from_end")
                )
                FilterChip(
                    selected = edit.extendDirection == ExtendDirection.FROM_START,
                    onClick = { onSetExtendDirection(ExtendDirection.FROM_START) },
                    label = { Text("Start (0m)", fontSize = 11.sp) },
                    modifier = Modifier.testTag("edit_extend_from_start")
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                )
                FilterChip(
                    selected = edit.inputMode == DrawingInputMode.MANUAL,
                    onClick = { onSwitchMode(DrawingInputMode.MANUAL) },
                    label = { Text("Manual", fontSize = 11.sp) },
                    modifier = Modifier.testTag("edit_mode_manual")
                )
                FilterChip(
                    selected = edit.inputMode == DrawingInputMode.AUTO_ROAD,
                    onClick = { onSwitchMode(DrawingInputMode.AUTO_ROAD) },
                    label = { Text("Auto-Road", fontSize = 11.sp) },
                    modifier = Modifier.testTag("edit_mode_auto_road")
                )
                FilterChip(
                    selected = edit.inputMode == DrawingInputMode.GPS_DRIVE,
                    onClick = { onSwitchMode(DrawingInputMode.GPS_DRIVE) },
                    label = { Text("GPS", fontSize = 11.sp) },
                    modifier = Modifier.testTag("edit_mode_gps_drive")
                )
            }

            // 4B. Back + Extend Action + Save Row
            val addInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = CircleShape,
                    contentPadding = CompactButtonPadding,
                    modifier = Modifier
                        .weight(0.75f)
                        .height(44.dp)
                        .testTag("cancel_edit_route_button")
                ) {
                    Text("Back", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                when (edit.inputMode) {
                    DrawingInputMode.MANUAL -> Button(
                        onClick = onDropCrosshair,
                        shape = CircleShape,
                        contentPadding = CompactButtonPadding,
                        interactionSource = addInteraction,
                        modifier = Modifier
                            .weight(1.45f)
                            .height(44.dp)
                            .tactilePressScale(addInteraction)
                            .testTag("edit_drop_dot_crosshair_button")
                    ) {
                        Icon(Icons.Default.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (isFromStart) "Prepend Dot" else "Drop Dot",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DrawingInputMode.AUTO_ROAD -> Button(
                        onClick = onDropCrosshair,
                        shape = CircleShape,
                        contentPadding = CompactButtonPadding,
                        interactionSource = addInteraction,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .weight(1.45f)
                            .height(44.dp)
                            .tactilePressScale(addInteraction)
                            .testTag("edit_drop_dot_crosshair_button")
                    ) {
                        Icon(Icons.Default.Route, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (isFromStart) "Road to 0m" else "Trace Road",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DrawingInputMode.GPS_DRIVE -> Button(
                        onClick = onDropGps,
                        shape = CircleShape,
                        contentPadding = CompactButtonPadding,
                        interactionSource = addInteraction,
                        modifier = Modifier
                            .weight(1.45f)
                            .height(44.dp)
                            .tactilePressScale(addInteraction)
                            .testTag("edit_force_gps_dot_button")
                    ) {
                        Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (isFromStart) "Prepend GPS" else "Drop GPS",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
                        .weight(0.85f)
                        .height(44.dp)
                        .testTag("save_edit_route_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Save", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun EditPinActionDock(
    pin: AssetPinEntity? = null,
    originalPin: AssetPinEntity? = null,
    onMoveHere: () -> Unit,
    onMoveToGps: () -> Unit = {},
    onEditDetails: () -> Unit,
    onCancel: () -> Unit,
    onSaveChanges: () -> Unit = {}
) {
    val typeShort = pin?.let { p -> AssetType.entries.find { it.name == p.assetType }?.shortCode ?: p.assetType } ?: "PIN"
    val moveDeltaMeters = if (pin != null && originalPin != null) {
        GeoMath.haversineMeters(
            originalPin.latitude,
            originalPin.longitude,
            pin.latitude,
            pin.longitude
        )
    } else 0.0
    val coordSubline = pin?.let {
        val deltaPart = if (moveDeltaMeters > 0.5) " • Δ${GeoMath.formatCompactMeters(moveDeltaMeters)}" else ""
        "@ ${GeoMath.formatCompactMeters(it.chainageMeters)} • ${String.format(java.util.Locale.US, "%.5f, %.5f", it.latitude, it.longitude)}$deltaPart"
    } ?: "Move Pin Location"

    BottomActionDockContainer(
        testTag = "edit_pin_bottom_hud",
        accentColor = MaterialTheme.colorScheme.primary
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            val editPinType = pin?.let { AssetPinVisuals.fromName(it.assetType) } ?: AssetType.POLE
            AssetPinShapeIcon(type = editPinType, size = 18.dp)
            StatusBadgeChip(
                text = typeShort,
                containerColor = AssetPinVisuals.composeColor(editPinType).copy(alpha = 0.18f),
                contentColor = MaterialTheme.colorScheme.onSurface
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pin?.label ?: "Edit Pin",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = coordSubline,
                    style = TabularMonoSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(
                onClick = onEditDetails,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .height(34.dp)
                    .testTag("edit_pin_details_button")
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(3.dp))
                Text("Details", fontSize = 11.sp, maxLines = 1)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilledTonalButton(
                onClick = onMoveHere,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .testTag("edit_pin_move_crosshair_button")
            ) {
                Icon(Icons.Default.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Move to Aim", fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
                onClick = onMoveToGps,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .testTag("edit_pin_use_gps_button")
            ) {
                Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Move to GPS", fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(0.9f)
                    .height(44.dp)
                    .testTag("cancel_edit_pin_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Cancel", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Button(
                onClick = onSaveChanges,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1.35f)
                    .height(44.dp)
                    .testTag("save_edit_pin_button")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save Changes", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        "Snap Point B"
    } else {
        "Snap @ Crosshair"
    }
    val statusHint = when {
        currentType == RepairType.REPLACED_SPAN && session?.pointA != null ->
            "A: ${session.pointA.routeWithDetails.route.name} • Aim B"
        currentType == RepairType.REPLACED_SPAN -> "Aim Span Start (Point A)"
        else -> "Aim <=50m from fiber"
    }

    BottomActionDockContainer(
        testTag = "repair_pick_bottom_hud",
        accentColor = MaterialTheme.colorScheme.secondary
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PeekHeaderNavButton(
                onClick = onCancel,
                isBack = true,
                contentDescription = "Exit repair snap",
                testTag = "top_repair_back_button"
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Snap Repair",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = statusHint,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilterChip(
                selected = currentType == RepairType.POINT_SPLICE,
                onClick = { onChangeType(RepairType.POINT_SPLICE) },
                label = { Text("Splice", fontSize = 11.sp) }
            )
            FilterChip(
                selected = currentType == RepairType.REPLACED_SPAN,
                onClick = { onChangeType(RepairType.REPLACED_SPAN) },
                label = { Text("Span", fontSize = 11.sp) }
            )
        }

        val snapInteraction = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier.weight(0.75f).height(48.dp)
            ) {
                Text("Cancel", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
                onClick = onSnapGps,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("snap_repair_gps_button")
            ) {
                Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Snap GPS", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Button(
                onClick = onSnapCrosshair,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                interactionSource = snapInteraction,
                modifier = Modifier
                    .weight(1.35f)
                    .height(48.dp)
                    .tactilePressScale(snapInteraction)
                    .testTag("snap_repair_crosshair_button")
            ) {
                Icon(Icons.Default.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(primaryLabel, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun OtdrActionDock(
    otdr: OtdrSession? = null,
    onCenterGps: () -> Unit,
    onLogRepairAtFault: () -> Unit,
    onExit: () -> Unit
) {
    BottomActionDockContainer(
        testTag = "otdr_drive_bottom_hud",
        accentColor = MaterialTheme.colorScheme.error
    ) {
        if (otdr != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ColorSwatchDot(otdr.route.route.colorHex, size = 12.dp)
                Text(
                    text = "OTDR • ${otdr.route.route.name}",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Target @ ${GeoMath.formatCompactMeters(otdr.targetPhysicalMetersFromStart)}",
                    style = TabularMonoSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = onExit,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(0.9f)
                    .height(48.dp)
                    .testTag("exit_otdr_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(3.dp))
                Text("Exit", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
                onClick = onCenterGps,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("center_gps_button")
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(3.dp))
                Text("GPS", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Button(
                onClick = onLogRepairAtFault,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .weight(1.45f)
                    .height(48.dp)
                    .testTag("log_repair_at_fault_button")
            ) {
                Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Log Repair", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    val r = details.route
    val isVisible = r.isVisible
    val opticalMeters = GeoMath.physicalToOpticalMeters(r.totalPhysicalMeters, r.slackPercent) + details.totalLoopMeters
    BottomActionDockContainer(testTag = "route_inspection_actions") {
        // 1. Compact Header Summary
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("route_inspection_card"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ColorSwatchDot(r.colorHex, size = 14.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${r.name} (${r.coreCount})",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Map ${GeoMath.formatCompactMeters(r.totalPhysicalMeters)} • Opt ${GeoMath.formatCompactMeters(opticalMeters)}",
                    style = TabularMonoSmall.copy(fontSize = 10.5.sp),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusBadgeChip(
                text = "${details.repairCount}R • ${details.linkedPinCount}P",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
            PeekHeaderNavButton(
                onClick = onClose,
                isBack = false,
                contentDescription = "Close route inspection",
                testTag = "top_route_inspect_close_button"
            )
        }

        // 2. Primary + Secondary Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = onLaunchOtdr,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .weight(1.25f)
                    .height(48.dp)
                    .testTag("inspect_otdr_button")
            ) {
                Icon(Icons.Default.Timeline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("OTDR", fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
                onClick = onOpenHistory,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1.25f)
                    .height(48.dp)
                    .testTag("route_repair_history_button")
            ) {
                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(3.dp))
                Text(
                    "Repairs (${details.repairCount})",
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(
                onClick = onEdit,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(0.95f)
                    .height(48.dp)
                    .testTag("route_enter_edit_mode_button")
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(3.dp))
                Text("Edit", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // 3. Utility Strip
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
            MiscActionButton(
                icon = Icons.Default.Close,
                label = "Done",
                onClick = onClose,
                testTag = "close_inspection_button",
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
    val typeEnum = AssetType.entries.find { it.name == pin.assetType }
    val typeLabel = typeEnum?.shortCode ?: pin.assetType
    val photoCount = remember(pin.photoPaths) { PhotoAttachmentCodec.decode(pin.photoPaths).size }
    val subtitle = buildString {
        append("@ ${GeoMath.formatCompactMeters(pin.chainageMeters)}")
        if (pin.loopMeters > 0.0) append(" • +${GeoMath.formatCompactMeters(pin.loopMeters)} loop")
        if (pin.notes.isNotBlank()) append(" • ${pin.notes}")
    }

    BottomActionDockContainer(testTag = "pin_inspection_actions") {
        // 1. Compact Pin Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pin_inspection_card"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val pinTypeEnum = typeEnum ?: AssetPinVisuals.fromName(pin.assetType)
            AssetPinShapeIcon(type = pinTypeEnum, size = 18.dp)
            StatusBadgeChip(
                text = typeLabel,
                containerColor = AssetPinVisuals.composeColor(pinTypeEnum).copy(alpha = 0.18f),
                contentColor = MaterialTheme.colorScheme.onSurface
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pin.label,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = TabularMonoSmall.copy(fontSize = 10.5.sp),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            PeekHeaderNavButton(
                onClick = onClose,
                isBack = false,
                contentDescription = "Close pin inspection",
                testTag = "top_pin_inspect_close_button"
            )
        }

        // 2. Primary + Utility Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onEdit,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1.25f)
                    .height(48.dp)
                    .testTag("pin_enter_edit_mode_button")
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Edit Pin", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MiscActionButton(
                icon = Icons.Default.PhotoLibrary,
                label = if (photoCount > 0) "Photos ($photoCount)" else "Photos",
                selected = photoCount > 0,
                onClick = onOpenPhotos,
                testTag = "pin_photos_button",
                modifier = Modifier.weight(0.95f)
            )
            MiscActionButton(
                icon = if (pin.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                label = if (pin.isVisible) "Hide" else "Show",
                onClick = onToggleVisibility,
                modifier = Modifier.weight(0.8f)
            )
            MiscActionButton(
                icon = Icons.Default.Delete,
                label = "Delete",
                tint = MaterialTheme.colorScheme.error,
                onClick = onDelete,
                modifier = Modifier.weight(0.8f)
            )
        }
    }
}

@Composable
internal fun RepairInspectionActionDock(
    repair: RepairLogEntity,
    routeName: String = "Fiber",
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
        // 1. Compact Repair Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("repair_inspection_card"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$routeName Repair @ ${GeoMath.formatCompactMeters(repair.startChainageMeters)}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${repair.cause} • ${repair.hardwareUsed} (${repair.otdrLossDb} dB)",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            PeekHeaderNavButton(
                onClick = onClose,
                isBack = false,
                contentDescription = "Close repair inspection",
                testTag = "top_repair_inspect_close_button"
            )
        }

        // 2. Primary + Utility Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onShareQr,
                shape = CircleShape,
                contentPadding = CompactButtonPadding,
                modifier = Modifier.weight(1.25f).height(48.dp)
            ) {
                Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Share QR", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MiscActionButton(
                icon = Icons.Default.PhotoLibrary,
                label = if (photoCount > 0) "Photos ($photoCount)" else "Photos",
                selected = photoCount > 0,
                onClick = onOpenPhotos,
                testTag = "repair_photos_button",
                modifier = Modifier.weight(0.95f)
            )
            MiscActionButton(
                icon = if (repair.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                label = if (repair.isVisible) "Hide" else "Show",
                onClick = onToggleVisibility,
                modifier = Modifier.weight(0.8f)
            )
            MiscActionButton(
                icon = Icons.Default.Delete,
                label = "Delete",
                tint = MaterialTheme.colorScheme.error,
                onClick = onDelete,
                modifier = Modifier.weight(0.8f)
            )
        }
    }
}
