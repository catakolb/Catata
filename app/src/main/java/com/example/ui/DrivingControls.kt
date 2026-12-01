package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.HudTelemetry
import com.example.game.PoliceRadarDot
import com.example.game.PoliceUnitType
import com.example.game.Waypoint
import com.example.game.world.CityWorld
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AsphaltDark
import com.example.ui.theme.DriftEmerald
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RedlineCrimson
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Multi-touch safe press-and-hold automotive control pad.
 */
@Composable
fun HoldableControlPad(
    label: String?,
    icon: ImageVector?,
    contentDesc: String,
    tag: String,
    accentColor: Color,
    width: Dp,
    height: Dp,
    cornerRadius: Dp = 18.dp,
    onPressedChanged: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                if (pressed) accentColor.copy(alpha = 0.36f)
                else AsphaltDark.copy(alpha = 0.70f)
            )
            .border(
                width = if (pressed) 2.dp else 1.2.dp,
                color = if (pressed) accentColor else SlateBorder.copy(alpha = 0.85f),
                shape = RoundedCornerShape(cornerRadius)
            )
            .semantics { contentDescription = contentDesc }
            .testTag(tag)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val anyDown = event.changes.any { it.pressed }
                        if (anyDown != pressed) {
                            pressed = anyDown
                            onPressedChanged(anyDown)
                        }
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (pressed) accentColor else TextPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
            if (label != null) {
                if (icon != null) Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (pressed) accentColor else TextPrimary
                )
            }
        }
    }
}

/**
 * Dynamic Floating Analog Thumbstick inside a generous bottom-left touch zone!
 * Touching ANYWHERE inside the zone spawns the stick base directly under your finger,
 * so you never miss the joystick while driving or doing 3D barrel rolls / flips in mid-air.
 */
@Composable
fun FloatingThumbStick(
    isAirborne: Boolean,
    zoneWidth: Dp = 216.dp,
    zoneHeight: Dp = 172.dp,
    onAxesChanged: (steerX: Float, pitchY: Float) -> Unit
) {
    var active by remember { mutableStateOf(false) }
    var originX by remember { mutableFloatStateOf(-1f) }
    var originY by remember { mutableFloatStateOf(-1f) }
    var normX by remember { mutableFloatStateOf(0f) }
    var normY by remember { mutableFloatStateOf(0f) }

    fun shapeAxis(raw: Float): Float {
        val a = abs(raw)
        val deadzone = 0.06f
        if (a <= deadzone) return 0f
        val t = ((a - deadzone) / (1f - deadzone)).coerceIn(0f, 1f)
        val curved = t * 0.62f + t * t * 0.38f
        return if (raw >= 0f) curved else -curved
    }

    Box(
        modifier = Modifier
            .size(width = zoneWidth, height = zoneHeight)
            .testTag("floating_thumb_stick")
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var activePointerId: Long? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        val maxR = 54.dp.toPx()
                        val pad = maxR + 10.dp.toPx()

                        val currentPointer = if (activePointerId != null) {
                            event.changes.firstOrNull { it.id.value == activePointerId && it.pressed }
                        } else {
                            event.changes.firstOrNull { it.pressed }
                        }

                        if (currentPointer != null) {
                            if (activePointerId == null) {
                                activePointerId = currentPointer.id.value
                                active = true
                                originX = currentPointer.position.x.coerceIn(pad, (size.width - pad).coerceAtLeast(pad))
                                originY = currentPointer.position.y.coerceIn(pad, (size.height - pad).coerceAtLeast(pad))
                            }
                            val dx = currentPointer.position.x - originX
                            val dy = currentPointer.position.y - originY
                            val dist = hypot(dx, dy)
                            val clamped = dist.coerceAtMost(maxR)
                            val ang = atan2(dy, dx)

                            val rawX = if (dist > 0.001f) (cos(ang) * clamped) / maxR else 0f
                            // Up on screen (-dy) = +1f (Forward pitch / Front flip)
                            val rawY = if (dist > 0.001f) (-sin(ang) * clamped) / maxR else 0f
                            normX = rawX.coerceIn(-1f, 1f)
                            normY = rawY.coerceIn(-1f, 1f)
                            onAxesChanged(shapeAxis(normX), shapeAxis(normY))
                            currentPointer.consume()
                        } else if (activePointerId != null) {
                            activePointerId = null
                            active = false
                            normX = 0f
                            normY = 0f
                            onAxesChanged(0f, 0f)
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseR = 54.dp.toPx()
            val knobR = 23.dp.toPx()

            // Subtle corner rest position when idle; spawns right under thumb when touched!
            val cx = if (active && originX > 0f) originX else baseR + 14.dp.toPx()
            val cy = if (active && originY > 0f) originY else size.height - baseR - 10.dp.toPx()
            val center = Offset(cx, cy)
            val accent = if (isAirborne) Color(0xFF38BDF8) else NeonCyan

            // Soft translucent touch-zone boundary hint when idle
            if (!active) {
                drawRoundRect(
                    color = AsphaltDark.copy(alpha = 0.24f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(24.dp.toPx())
                )
            }

            // Outer translucent joystick ring
            drawCircle(
                color = ObsidianVoid.copy(alpha = if (active) 0.56f else 0.40f),
                radius = baseR,
                center = center
            )
            drawCircle(
                color = if (active) accent.copy(alpha = 0.85f) else SlateBorder.copy(alpha = 0.65f),
                radius = baseR,
                center = center,
                style = Stroke(width = if (active) 2.2.dp.toPx() else 1.5.dp.toPx())
            )

            // Crosshair guide
            drawLine(
                color = SlateBorder.copy(alpha = 0.40f),
                start = Offset(cx - baseR * 0.72f, cy),
                end = Offset(cx + baseR * 0.72f, cy),
                strokeWidth = 1.2.dp.toPx()
            )
            drawLine(
                color = SlateBorder.copy(alpha = 0.40f),
                start = Offset(cx, cy - baseR * 0.72f),
                end = Offset(cx, cy + baseR * 0.72f),
                strokeWidth = 1.2.dp.toPx()
            )

            val knobCenter = Offset(cx + normX * baseR, cy - normY * baseR)
            if (active) {
                drawLine(
                    color = accent.copy(alpha = 0.75f),
                    start = center,
                    end = knobCenter,
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            drawCircle(
                color = Color.White.copy(alpha = if (active) 0.92f else 0.65f),
                radius = knobR,
                center = knobCenter
            )
            drawCircle(
                color = accent,
                radius = knobR,
                center = knobCenter,
                style = Stroke(width = 2.5.dp.toPx())
            )
        }
    }
}

/**
 * Interactive rotatable touchscreen steering wheel (-1f .. +1f).
 */
@Composable
fun VirtualSteeringWheel(
    sizeDp: Dp = 136.dp,
    onSteerChanged: (Float) -> Unit
) {
    var wheelAngleDeg by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(AsphaltDark.copy(alpha = 0.62f))
            .testTag("virtual_steering_wheel")
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var active = false
                    var startTouchAngle = 0f
                    var startWheelDeg = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        val pointer = event.changes.firstOrNull { it.pressed }
                        if (pointer != null) {
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val touchAngle = atan2(pointer.position.y - cy, pointer.position.x - cx)
                            if (!active) {
                                active = true
                                startTouchAngle = touchAngle
                                startWheelDeg = wheelAngleDeg
                            } else {
                                var delta = ((touchAngle - startTouchAngle) * 180.0 / PI).toFloat()
                                while (delta > 180f) delta -= 360f
                                while (delta < -180f) delta += 360f
                                wheelAngleDeg = (startWheelDeg + delta).coerceIn(-115f, 115f)
                                onSteerChanged((wheelAngleDeg / 100f).coerceIn(-1f, 1f))
                            }
                            pointer.consume()
                        } else if (active) {
                            active = false
                            wheelAngleDeg = 0f
                            onSteerChanged(0f)
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.42f
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            rotate(degrees = wheelAngleDeg, pivot = center) {
                drawCircle(Color(0xFF1E293B), radius = r, center = center, style = Stroke(width = 14.dp.toPx()))
                drawCircle(NeonCyan.copy(alpha = 0.55f), radius = r, center = center, style = Stroke(width = 2.dp.toPx()))
                drawLine(EmberOrange, Offset(center.x, center.y - r - 6.dp.toPx()), Offset(center.x, center.y - r + 6.dp.toPx()), 5.dp.toPx(), StrokeCap.Round)
                drawLine(Color(0xFF475569), Offset(center.x - r + 6f, center.y), Offset(center.x + r - 6f, center.y), 9.dp.toPx())
                drawLine(Color(0xFF475569), center, Offset(center.x, center.y + r - 6f), 9.dp.toPx())
                drawCircle(ObsidianVoid, radius = r * 0.30f, center = center)
                drawCircle(NeonCyan, radius = r * 0.30f, center = center, style = Stroke(width = 2.dp.toPx()))
            }
        }
    }
}

/**
 * Compact realistic automotive speedometer, RPM arc, gear indicator, nitro bar & SpaceX COPV gauge.
 */
@Composable
fun SpeedometerCluster(
    hud: HudTelemetry,
    modifier: Modifier = Modifier
) {
    val isUnlimited = hud.hasUnlimitedThrusters && hud.hasUnlimitedNitro

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(ObsidianVoid.copy(alpha = 0.76f))
            .border(1.dp, SlateBorder.copy(alpha = 0.8f), RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(width = 132.dp, height = 70.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 7.dp.toPx()
                val arcSize = Size(size.width - strokeW * 2, (size.width - strokeW * 2))
                val topLeft = Offset(strokeW, strokeW)

                drawArc(
                    color = SlateBorder.copy(alpha = 0.55f),
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                val rpmColor = when {
                    hud.rpmFraction > 0.84f -> RedlineCrimson
                    hud.rpmFraction > 0.65f -> AmberGold
                    else -> NeonCyan
                }
                drawArc(
                    color = rpmColor,
                    startAngle = 180f,
                    sweepAngle = 180f * hud.rpmFraction.coerceIn(0.03f, 1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = hud.speedKmh.toString(),
                        style = MaterialTheme.typography.displayMedium.copy(fontSize = 29.sp),
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .padding(bottom = 5.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (hud.gearLabel == "R") RedlineCrimson else NeonCyan.copy(alpha = 0.22f)
                            )
                            .border(
                                1.dp,
                                if (hud.gearLabel == "R") RedlineCrimson else NeonCyan,
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = hud.gearLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (hud.gearLabel == "R") Color.White else NeonCyan
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.hud_kmh),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(5.dp))

        // Nitro bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (hud.hasUnlimitedNitro) "N2O ∞" else "N2O",
                style = MaterialTheme.typography.labelSmall,
                color = if (hud.hasUnlimitedNitro) Color(0xFFE9D5FF) else NeonCyan
            )
            Box(
                modifier = Modifier
                    .width(if (hud.hasUnlimitedNitro) 74.dp else 86.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(SlateBorder.copy(alpha = 0.6f))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        color = when {
                            hud.hasUnlimitedNitro -> Color(0xFFC084FC)
                            hud.nitroFraction > 0.2f -> NeonCyan
                            else -> EmberOrange
                        },
                        size = Size(size.width * (if (hud.hasUnlimitedNitro) 1f else hud.nitroFraction.coerceIn(0f, 1f)), size.height)
                    )
                }
            }
        }

        // SpaceX COPV Cold-Gas Cylinder Gauge OR Unlimited Plasma Core
        if (hud.hasFlightThrusters) {
            Spacer(modifier = Modifier.height(5.dp))
            val gasFrac = if (hud.hasUnlimitedThrusters) 1f else hud.copvGasFraction.coerceIn(0f, 1f)
            val barColor = when {
                hud.hasUnlimitedThrusters -> Color(0xFFC084FC)
                hud.isFlightThrusterActive -> Color(0xFF80F5FF)
                hud.isCopvRecharging && gasFrac < 0.25f -> EmberOrange
                hud.isCopvRecharging -> AmberGold
                else -> DriftEmerald
            }
            val pctLabel = if (hud.hasUnlimitedThrusters) "∞" else "${(gasFrac * 100f).toInt()}%"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.testTag("copv_gas_gauge")
            ) {
                Text(
                    text = when {
                        isUnlimited -> stringResource(R.string.hud_fly)
                        hud.isCopvRecharging -> stringResource(R.string.hud_copv_recharging)
                        else -> stringResource(R.string.hud_copv_gas)
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = barColor
                )
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(SlateBorder.copy(alpha = 0.65f))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(color = barColor, size = Size(size.width * gasFrac, size.height))
                    }
                }
                Text(
                    text = pctLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = TextPrimary
                )
            }

            if (hud.altitudeMeters > 0) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.hud_altitude, hud.altitudeMeters),
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan,
                    modifier = Modifier.testTag("flight_altitude_text")
                )
            }
        }
    }
}

/**
 * Interactive circular open-world radar minimap showing streets, parks, stunt ramps,
 * live Police / Helicopter / Flying Tesla radar dots, and GPS waypoint.
 */
@Composable
fun MinimapRadar(
    world: CityWorld,
    playerX: Float,
    playerY: Float,
    playerHeading: Float,
    policeDots: List<PoliceRadarDot>,
    waypoint: Waypoint?,
    districtName: String,
    clockFormatted: String,
    onMapClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(102.dp)
                .clip(CircleShape)
                .background(ObsidianVoid.copy(alpha = 0.84f))
                .border(
                    width = 2.dp,
                    color = if (policeDots.isNotEmpty()) RedlineCrimson else NeonCyan.copy(alpha = 0.68f),
                    shape = CircleShape
                )
                .clickable(onClick = onMapClick)
                .testTag("minimap_button")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val scale = size.width / 380f

                val minBx = world.blockCoord(playerX - 210f)
                val maxBx = world.blockCoord(playerX + 210f)
                val minBy = world.blockCoord(playerY - 210f)
                val maxBy = world.blockCoord(playerY + 210f)

                for (by in minBy..maxBy) {
                    for (bx in minBx..maxBx) {
                        val block = world.getBlock(bx, by)
                        val bxPx = cx + (bx * CityWorld.BLOCK_SIZE + CityWorld.ROAD_HALF - playerX) * scale
                        val byPx = cy + (by * CityWorld.BLOCK_SIZE + CityWorld.ROAD_HALF - playerY) * scale
                        val bSizePx = (CityWorld.BLOCK_SIZE - CityWorld.ROAD_WIDTH) * scale
                        val fill = when {
                            block.isPark -> Color(0xFF14532D)
                            block.isConcretePlaza -> Color(0xFF334155)
                            else -> Color(0xFF1E293B)
                        }
                        drawRect(fill, Offset(bxPx, byPx), Size(bSizePx, bSizePx))
                        block.waterPool?.let { pool ->
                            drawRect(
                                color = Color(0xFF0284C7),
                                topLeft = Offset(cx + (pool.left - playerX) * scale, cy + (pool.top - playerY) * scale),
                                size = Size((pool.right - pool.left) * scale, (pool.bottom - pool.top) * scale)
                            )
                        }
                        for (r in block.stuntRamps) {
                            val rx = cx + (r.centerX - playerX) * scale
                            val ry = cy + (r.centerY - playerY) * scale
                            if ((rx - cx) * (rx - cx) + (ry - cy) * (ry - cy) < (cx - 5f) * (cx - 5f)) {
                                drawCircle(DriftEmerald, radius = 2.6f, center = Offset(rx, ry))
                            }
                        }
                    }
                }

                // Live Police Pursuit Units on Radar (Cars = Red/Blue, Helicopters = White Ring, Flying Teslas = Magenta)
                for (i in policeDots.indices) {
                    val dot = policeDots[i]
                    val dx = (dot.x - playerX) * scale
                    val dy = (dot.y - playerY) * scale
                    val d = hypot(dx, dy)
                    val clampR = cx - 7f
                    val px = if (d > clampR) cx + dx / d * clampR else cx + dx
                    val py = if (d > clampR) cy + dy / d * clampR else cy + dy
                    when (dot.type) {
                        PoliceUnitType.HELICOPTER -> {
                            drawCircle(Color.White, radius = 5.5f, center = Offset(px, py), style = Stroke(width = 1.8f))
                            drawCircle(Color(0xFF38BDF8), radius = 2.8f, center = Offset(px, py))
                        }
                        PoliceUnitType.FLYING_TESLA -> {
                            drawCircle(Color(0xFFD946EF), radius = 4.2f, center = Offset(px, py))
                        }
                        else -> {
                            val c = if (i % 2 == 0) Color(0xFFFF2A4B) else Color(0xFF3B82F6)
                            drawCircle(c, radius = 3.8f, center = Offset(px, py))
                        }
                    }
                }

                // Waypoint GPS vector line + dot
                waypoint?.let { wp ->
                    val dx = (wp.x - playerX) * scale
                    val dy = (wp.y - playerY) * scale
                    val dist = hypot(dx, dy)
                    val clampR = cx - 7f
                    val wx = if (dist > clampR) cx + dx / dist * clampR else cx + dx
                    val wy = if (dist > clampR) cy + dy / dist * clampR else cy + dy
                    drawLine(NeonCyan.copy(alpha = 0.65f), Offset(cx, cy), Offset(wx, wy), strokeWidth = 2f)
                    drawCircle(DriftEmerald, radius = 4.5f, center = Offset(wx, wy))
                }

                // Player arrow at center
                val tipX = cx + cos(playerHeading) * 8f
                val tipY = cy + sin(playerHeading) * 8f
                val leftX = cx + cos(playerHeading + 2.4f) * 6.5f
                val leftY = cy + sin(playerHeading + 2.4f) * 6.5f
                val rightX = cx + cos(playerHeading - 2.4f) * 6.5f
                val rightY = cy + sin(playerHeading - 2.4f) * 6.5f
                val arrow = Path().apply {
                    moveTo(tipX, tipY)
                    lineTo(leftX, leftY)
                    lineTo(rightX, rightY)
                    close()
                }
                drawPath(arrow, color = NeonCyan)
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 3.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(ObsidianVoid.copy(alpha = 0.85f))
                    .padding(horizontal = 4.dp)
            ) {
                Text("N", style = MaterialTheme.typography.labelSmall, color = EmberOrange)
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianVoid.copy(alpha = 0.78f))
                .border(1.dp, SlateBorder.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                .clickable(onClick = onMapClick)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = districtName, style = MaterialTheme.typography.labelSmall, color = TextPrimary, maxLines = 1)
            Text(text = clockFormatted, style = MaterialTheme.typography.labelSmall, color = NeonCyan)
        }
    }
}
