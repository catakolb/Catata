package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BodykitStyle
import com.example.data.CarCatalog
import com.example.data.CarCustomization
import com.example.data.CarSpec
import com.example.data.SpoilerStyle
import com.example.data.UnderglowStyle
import com.example.data.WheelStyle
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AsphaltDark
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.DriftEmerald
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Full Interactive 3D Showroom Garage Overlay:
 * - Left 52% is completely transparent & touch-draggable so you can rotate the 3D car freely 360°!
 * - Right 48% panel has 4 live customization tabs:
 *   0: Авто (11 sculpted vehicles)
 *   1: Покраска (12 finishes incl. Military Camo & Chrome)
 *   2: Обвесы (Spoilers, Bodykits, Neon Wheels, Underglow)
 *   3: Тюнинг (Engine Stage 0..3 & Stance Lowering)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GarageOverlay(
    currentCar: CarSpec,
    currentPaintIndex: Int,
    customization: CarCustomization,
    onSelectCarAndPaint: (CarSpec, Int) -> Unit,
    onUpdateCustomization: ((CarCustomization) -> CarCustomization) -> Unit,
    onGarageDrag: (Float, Float) -> Unit,
    onGarageDragEnd: () -> Unit,
    onDriveNow: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    var selectedTab by remember { mutableIntStateOf(0) }
    val paint = CarCatalog.paintAt(currentPaintIndex)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    0.0f to Color.Transparent,
                    0.46f to ObsidianVoid.copy(alpha = 0.14f),
                    0.55f to ObsidianVoid.copy(alpha = 0.88f),
                    1.0f to ObsidianVoid.copy(alpha = 0.96f)
                )
            )
    ) {
        // Left interactive 360° 3D car inspection drag zone
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .fillMaxWidth(0.54f)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = { onGarageDragEnd() },
                        onDragCancel = { onGarageDragEnd() }
                    ) { change, dragAmount ->
                        change.consume()
                        onGarageDrag(dragAmount.x, dragAmount.y)
                    }
                }
                .safeDrawingPadding()
                .padding(16.dp)
                .testTag("garage_360_inspect_zone")
        ) {
            // Subtle 360° drag instruction badge at top-left
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianVoid.copy(alpha = 0.68f))
                    .border(1.dp, NeonCyan.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                Text(stringResource(R.string.garage_drag_hint), style = MaterialTheme.typography.labelSmall, color = TextPrimary)
            }

            // Bottom-left live vehicle nameplate
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianVoid.copy(alpha = 0.74f))
                    .border(1.dp, SlateBorder.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 15.dp, vertical = 10.dp)
            ) {
                if (currentCar.hasUnlimitedThrusters) {
                    Text(stringResource(R.string.badge_unlimited_proto), style = MaterialTheme.typography.labelSmall, color = Color(0xFFC084FC))
                } else if (currentCar.hasFlightThrusters) {
                    Text(stringResource(R.string.badge_spacex_fly), style = MaterialTheme.typography.labelSmall, color = EmberOrange)
                }
                Text(text = currentCar.name, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                val speedText = if (currentCar.hasNoSpeedLimit) {
                    stringResource(R.string.hud_unlimited_speed)
                } else {
                    val boosted = (currentCar.topSpeedKmh * (1f + customization.engineLevel * 0.08f)).toInt()
                    "$boosted КМ/Ч"
                }
                Text(
                    text = "$speedText • ${paint.name} • Stage ${customization.engineLevel}",
                    style = MaterialTheme.typography.labelMedium,
                    color = NeonCyan
                )
            }
        }

        // Right-side 4-Tab Customization Showroom Panel
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.47f)
                .safeDrawingPadding()
                .padding(end = 14.dp, top = 10.dp, bottom = 10.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(AsphaltDark.copy(alpha = 0.92f))
                .border(1.dp, SlateBorder, RoundedCornerShape(20.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.btn_garage), style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text(currentCar.subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1)
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(CarbonSurface)
                        .border(1.dp, SlateBorder, CircleShape)
                        .testTag("garage_close_btn")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.btn_close), tint = TextPrimary)
                }
            }

            // 4 Garage Tabs: Авто / Покраска / Обвесы / Тюнинг
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val tabs = listOf(
                    stringResource(R.string.garage_tab_cars),
                    stringResource(R.string.garage_tab_paint),
                    stringResource(R.string.garage_tab_kits),
                    stringResource(R.string.garage_tab_tuning)
                )
                tabs.forEachIndexed { idx, title ->
                    val active = selectedTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) NeonCyan.copy(alpha = 0.22f) else CarbonSurface)
                            .border(1.dp, if (active) NeonCyan else SlateBorder, RoundedCornerShape(10.dp))
                            .clickable { selectedTab = idx }
                            .padding(vertical = 8.dp)
                            .testTag("garage_tab_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) NeonCyan else TextPrimary,
                            maxLines = 1
                        )
                    }
                }
            }

            // Tab Body Content
            when (selectedTab) {
                0 -> {
                    // 11 Playable Cars List
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 4.dp)
                    ) {
                        items(CarCatalog.cars, key = { it.id }) { car ->
                            val isSelected = car.id == currentCar.id
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSelected) CarbonSurface else ObsidianVoid.copy(alpha = 0.58f))
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) NeonCyan else SlateBorder,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onSelectCarAndPaint(car, car.defaultPaintIndex) }
                                    .padding(10.dp)
                                    .testTag("car_card_${car.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(car.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1)
                                        if (car.hasUnlimitedThrusters) {
                                            CarBadge(stringResource(R.string.badge_unlimited_short), Color(0xFFC084FC))
                                        } else if (car.hasFlightThrusters) {
                                            CarBadge(stringResource(R.string.hud_fly), NeonCyan)
                                        }
                                    }
                                    Text(
                                        text = if (car.hasNoSpeedLimit) "∞ км/ч" else "${car.topSpeedKmh.toInt()} км/ч",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (car.hasNoSpeedLimit) Color(0xFFE9D5FF) else if (isSelected) NeonCyan else TextSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MiniStatBar(stringResource(R.string.stat_speed), car.speedStat, NeonCyan, Modifier.weight(1f))
                                    MiniStatBar(stringResource(R.string.stat_accel), car.accelStat, EmberOrange, Modifier.weight(1f))
                                    MiniStatBar(stringResource(R.string.stat_drift), car.driftStat, DriftEmerald, Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                1 -> {
                    // 12 Paint Finishes (including Military Camo & Chrome!)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${stringResource(R.string.paint_title)}: ${paint.name}",
                            style = MaterialTheme.typography.titleMedium,
                            color = NeonCyan
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CarCatalog.paints.forEachIndexed { idx, finish ->
                                val selected = idx == currentPaintIndex
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) CarbonSurface else ObsidianVoid.copy(alpha = 0.55f))
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) NeonCyan else SlateBorder,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable { onSelectCarAndPaint(currentCar, idx) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .testTag("paint_swatch_$idx"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(finish.primaryColor)
                                            .border(1.5.dp, Color.White.copy(alpha = 0.4f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                    Column {
                                        Text(finish.name, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                        if (finish.isCamo || finish.isChrome) {
                                            Text(
                                                text = if (finish.isCamo) "КАМУФЛЯЖ" else "ХРОМ",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AmberGold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    // Bodykits, Spoilers, Neon Rims & Underglow!
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GarageSectionTitle("Спойлер / Антикрыло")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            SpoilerStyle.entries.forEach { sp ->
                                GarageChip(
                                    label = sp.label,
                                    selected = customization.spoiler == sp,
                                    onClick = { onUpdateCustomization { it.copy(spoiler = sp) } }
                                )
                            }
                        }

                        GarageSectionTitle("Обвес кузова")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            BodykitStyle.entries.forEach { bk ->
                                GarageChip(
                                    label = bk.label,
                                    selected = customization.bodykit == bk,
                                    onClick = { onUpdateCustomization { it.copy(bodykit = bk) } }
                                )
                            }
                        }

                        GarageSectionTitle("Диски и LED-спицы")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            WheelStyle.entries.forEach { ws ->
                                GarageChip(
                                    label = ws.label,
                                    selected = customization.wheelStyle == ws,
                                    dotColor = ws.accentColor,
                                    onClick = { onUpdateCustomization { it.copy(wheelStyle = ws) } }
                                )
                            }
                        }

                        GarageSectionTitle("Неон-подсветка днища")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            UnderglowStyle.entries.forEach { ug ->
                                GarageChip(
                                    label = ug.label,
                                    selected = customization.underglow == ug,
                                    dotColor = if (ug == UnderglowStyle.NONE) null else ug.color,
                                    onClick = { onUpdateCustomization { it.copy(underglow = ug) } }
                                )
                            }
                        }
                    }
                }
                else -> {
                    // Engine Stage 0..3 & Suspension Stance!
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GarageSectionTitle("Чип-тюнинг двигателя (+8% скорости и +11% разгона за Stage)")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                0 to "Сток",
                                1 to "Stage 1",
                                2 to "Stage 2",
                                3 to "Stage 3 MAX"
                            ).forEach { (lvl, lbl) ->
                                GarageChip(
                                    label = lbl,
                                    selected = customization.engineLevel == lvl,
                                    onClick = { onUpdateCustomization { it.copy(engineLevel = lvl) } }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(CarbonSurface)
                                .border(1.dp, SlateBorder, RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Занижение подвески (Stance)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text("Низкая спортивная посадка", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            Switch(
                                checked = customization.stanceLowered,
                                onCheckedChange = { checked ->
                                    onUpdateCustomization { it.copy(stanceLowered = checked) }
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = NeonCyan)
                            )
                        }
                    }
                }
            }

            // Confirm & Drive Button
            Button(
                onClick = onDriveNow,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("garage_confirm_btn"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianVoid)
            ) {
                Text(stringResource(R.string.btn_drive), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun GarageSectionTitle(title: String) {
    Text(text = title, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
}

@Composable
private fun GarageChip(
    label: String,
    selected: Boolean,
    dotColor: Color? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) NeonCyan.copy(alpha = 0.22f) else CarbonSurface)
            .border(1.dp, if (selected) NeonCyan else SlateBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) NeonCyan else TextPrimary
        )
    }
}

@Composable
private fun CarBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.18f))
            .border(1.dp, color.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
private fun MiniStatBar(
    label: String,
    value: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(SlateBorder.copy(alpha = 0.6f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(value.coerceIn(0.05f, 1f))
                    .fillMaxHeight()
                    .background(color)
            )
        }
    }
}
