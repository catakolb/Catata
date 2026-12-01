package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.ActiveOverlay
import com.example.game.DrivingViewModel
import com.example.game.GameUiState
import com.example.game.SteeringMode
import com.example.game.world.DistrictType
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

/**
 * Landscape widescreen racing & flight HUD layered over the live 60 FPS 3D OpenGL viewport:
 * - Full-screen free 360° touch-drag camera orbit anywhere on open screen + "Сброс камеры" pill
 * - Dynamic floating analog thumbstick in bottom-left touch region
 * - Stunt Combo banner, Stunt Coins, FPS badge & COPV ground-recharge notice
 * - Full Police Pursuit HUD (★1..★5 Wanted stars, Survival Timer, flashing 5.0s Arrest Escape Alert, Busted modal)
 */
@Composable
fun DrivingHudOverlay(
    viewModel: DrivingViewModel,
    uiState: GameUiState
) {
    BackHandler {
        if (uiState.overlay != ActiveOverlay.NONE) {
            viewModel.closeOverlay()
        } else {
            viewModel.returnToTitle()
        }
    }

    var leftHeld by remember { mutableStateOf(false) }
    var rightHeld by remember { mutableStateOf(false) }

    val hud = uiState.hud
    val police = hud.police
    val stunt = hud.stunt

    val districtLabel = when (hud.district) {
        DistrictType.DOWNTOWN -> stringResource(R.string.district_downtown)
        DistrictType.HIGHWAY -> stringResource(R.string.district_highway)
        DistrictType.MIDTOWN -> stringResource(R.string.district_midtown)
        DistrictType.PARK_WATERFRONT -> stringResource(R.string.district_park)
        DistrictType.INDUSTRIAL -> stringResource(R.string.district_industrial)
    }

    // Flashing red/blue police siren strobe animation when pinned!
    val infiniteTransition = rememberInfiniteTransition(label = "siren_strobe")
    val strobePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(260), RepeatMode.Reverse),
        label = "strobe_phase"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("driving_hud_root")
    ) {
        // Full-screen Free 360° Touch Camera Orbit layer (behind HUD controls!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        viewModel.onDrivingCameraDrag(dragAmount.x, dragAmount.y)
                    }
                }
                .testTag("free_camera_orbit_layer")
        )

        // Flashing Red/Blue Screen Border Alert when Police are pinning you (5-second Arrest Countdown!)
        if (police.active && police.isPinning && !police.isBusted) {
            val alertColor = if (strobePhase > 0.5f) Color(0xFFFF1744) else Color(0xFF2979FF)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(6.dp, alertColor.copy(alpha = 0.85f))
                    .background(
                        Brush.radialGradient(
                            0.45f to Color.Transparent,
                            1.0f to alertColor.copy(alpha = 0.24f)
                        )
                    )
            )
        }

        // Main Safe-Inset HUD Layout
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Top-Left: Circular Radar Minimap (with Police/Heli/Flying Tesla dots!) + Police Wanted Panel
            Row(
                modifier = Modifier.align(Alignment.TopStart),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                MinimapRadar(
                    world = viewModel.world,
                    playerX = hud.playerX,
                    playerY = hud.playerY,
                    playerHeading = hud.playerHeading,
                    policeDots = police.policeDots,
                    waypoint = uiState.waypoint,
                    districtName = districtLabel,
                    clockFormatted = hud.timeLabel,
                    onMapClick = { viewModel.openOverlay(ActiveOverlay.MAP) }
                )

                // Police Pursuit Telemetry Card (Wanted Stars ★1..★5 + Survival Timer + Active Fleet)
                if (police.active) {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianVoid.copy(alpha = 0.84f))
                            .border(
                                width = 1.5.dp,
                                color = if (police.isPinning) RedlineCrimson else Color(0xFF3B82F6),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("police_wanted_panel"),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.police_wanted),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF93C5FD)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            for (star in 1..5) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = if (star <= police.wantedStars) AmberGold else SlateBorder,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = formatSurvival(police.survivalTimeSec),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary
                            )
                            Text(
                                text = "РЕК ${formatSurvival(police.bestSurvivalSec)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DriftEmerald
                            )
                        }
                        val fleetParts = buildList {
                            if (police.activePoliceCount > 0) add("🚓 ${police.activePoliceCount}")
                            if (police.helicopterCount > 0) add("🚁 ${police.helicopterCount}")
                            if (police.flyingTeslaCount > 0) add("⚡ ${police.flyingTeslaCount}")
                        }.joinToString("  ")
                        if (fleetParts.isNotEmpty()) {
                            Text(
                                text = fleetParts,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            // Top-Center: 5s Police Arrest Alert, Stunt Combo Banner, COPV Empty Notice, Reset Camera, GPS Distance
            Column(
                modifier = Modifier.align(Alignment.TopCenter),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Dramatic 5.0s Arrest Countdown Banner!
                AnimatedVisibility(
                    visible = police.active && police.isPinning && !police.isBusted,
                    enter = fadeIn() + scaleIn(initialScale = 0.88f),
                    exit = fadeOut() + scaleOut(targetScale = 0.88f)
                ) {
                    val leftSec = (5.0f - police.bustTimerSec).coerceAtLeast(0f)
                    val bannerBg = if (strobePhase > 0.5f) Color(0xFFD50032) else Color(0xFF1565C0)
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(bannerBg.copy(alpha = 0.94f))
                            .border(2.dp, Color.White, RoundedCornerShape(16.dp))
                            .padding(horizontal = 18.dp, vertical = 8.dp)
                            .testTag("police_arrest_banner"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.police_escape_warn, leftSec),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black, fontSize = 18.sp),
                            color = Color.White
                        )
                    }
                }

                // Live Aerial Stunt Combo Banner (Barrel Roll / Flips / Perfect Landing!)
                AnimatedVisibility(
                    visible = stunt.bannerAlpha > 0.05f && stunt.activeTrickTitle.isNotEmpty(),
                    enter = fadeIn() + scaleIn(initialScale = 0.88f),
                    exit = fadeOut() + scaleOut(targetScale = 0.88f)
                ) {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianVoid.copy(alpha = 0.84f * stunt.bannerAlpha.coerceIn(0.4f, 1f)))
                            .border(1.5.dp, AmberGold, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 5.dp)
                            .testTag("stunt_combo_banner"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stunt.activeTrickTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = AmberGold
                            )
                            if (stunt.comboMultiplier > 1) {
                                Text(
                                    text = "x${stunt.comboMultiplier}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NeonCyan
                                )
                            }
                            if (stunt.lastRewardCoins > 0) {
                                Text(
                                    text = "+${stunt.lastRewardCoins}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = DriftEmerald
                                )
                            }
                        }
                        if (stunt.activeTrickSub.isNotEmpty()) {
                            Text(
                                text = stunt.activeTrickSub,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary
                            )
                        }
                    }
                }

                // COPV Empty-in-Air Notice (matching video!)
                AnimatedVisibility(
                    visible = stunt.copvEmptyAirNotice,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianVoid.copy(alpha = 0.86f))
                            .border(1.dp, EmberOrange, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.copv_empty_air),
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberGold
                        )
                    }
                }

                // Quick "Сброс камеры" pill when user rotated camera freely
                AnimatedVisibility(
                    visible = hud.cameraOrbitOffsetActive,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianVoid.copy(alpha = 0.82f))
                            .border(1.dp, NeonCyan, RoundedCornerShape(12.dp))
                            .clickable { viewModel.resetDrivingCameraOrbit() }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                            .testTag("reset_camera_orbit_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(14.dp))
                        Text(
                            text = stringResource(R.string.btn_reset_camera),
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCyan
                        )
                    }
                }

                // Active GPS Waypoint pill
                hud.waypointDistanceMeters?.let { distM ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianVoid.copy(alpha = 0.78f))
                            .border(1.dp, NeonCyan.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Rounded.NearMe, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(14.dp))
                        Text(
                            text = if (distM >= 1000) String.format("%.1f км", distM / 1000f) else "$distM м",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }
                }

                // Drift score banner
                AnimatedVisibility(
                    visible = hud.isDrifting && hud.currentDriftScore > 20,
                    enter = fadeIn() + scaleIn(initialScale = 0.88f),
                    exit = fadeOut() + scaleOut(targetScale = 0.88f)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianVoid.copy(alpha = 0.84f))
                            .border(1.5.dp, DriftEmerald, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(stringResource(R.string.hud_drift), style = MaterialTheme.typography.labelLarge, color = DriftEmerald)
                        Text("+${hud.currentDriftScore}", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                }
            }

            // Top-Right: Stunt Coins + FPS Badge + Action Strip
            Column(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HudIconButton(
                        icon = Icons.Rounded.Highlight,
                        contentDesc = stringResource(R.string.cd_headlights),
                        tag = "hud_headlights_btn",
                        active = uiState.headlightsOn,
                        onClick = { viewModel.toggleHeadlights() }
                    )
                    HudIconButton(
                        icon = Icons.Rounded.Videocam,
                        contentDesc = stringResource(R.string.cd_camera),
                        tag = "hud_camera_btn",
                        active = false,
                        onClick = { viewModel.cycleCameraMode() }
                    )
                    HudIconButton(
                        icon = if (uiState.soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDesc = stringResource(R.string.cd_sound),
                        tag = "hud_sound_btn",
                        active = uiState.soundEnabled,
                        onClick = { viewModel.toggleSound() }
                    )
                    HudIconButton(
                        icon = Icons.Rounded.Map,
                        contentDesc = stringResource(R.string.btn_map),
                        tag = "hud_map_btn",
                        active = false,
                        onClick = { viewModel.openOverlay(ActiveOverlay.MAP) }
                    )
                    HudIconButton(
                        icon = Icons.Rounded.DirectionsCar,
                        contentDesc = stringResource(R.string.cd_garage),
                        tag = "hud_garage_btn",
                        active = false,
                        onClick = { viewModel.openOverlay(ActiveOverlay.GARAGE) }
                    )
                    HudIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDesc = stringResource(R.string.cd_menu),
                        tag = "hud_settings_btn",
                        active = false,
                        onClick = { viewModel.openOverlay(ActiveOverlay.SETTINGS) }
                    )
                    HudIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDesc = stringResource(R.string.btn_close),
                        tag = "hud_exit_btn",
                        active = false,
                        onClick = { viewModel.returnToTitle() }
                    )
                }

                // Stunt Coins + Live FPS Pill
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(ObsidianVoid.copy(alpha = 0.78f))
                            .border(1.dp, AmberGold.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("★", style = MaterialTheme.typography.labelMedium, color = AmberGold)
                        Text(
                            text = "%,d".format(stunt.totalCoins),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = AmberGold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(ObsidianVoid.copy(alpha = 0.75f))
                            .border(1.dp, SlateBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${hud.fpsEstimate} FPS",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hud.fpsEstimate >= 45) DriftEmerald else AmberGold
                        )
                    }
                }
            }

            // Bottom Controls Row: Floating Dynamic Joystick / Buttons / Wheel + Speedometer + Pedals & Thruster
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                // Bottom-Left: Horn + Dynamic Floating Thumbstick / Steering Controls
                Column(
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HoldableControlPad(
                        label = null,
                        icon = Icons.Rounded.Campaign,
                        contentDesc = stringResource(R.string.cd_horn),
                        tag = "horn_button",
                        accentColor = EmberOrange,
                        width = 52.dp,
                        height = 46.dp,
                        cornerRadius = 14.dp,
                        onPressedChanged = { viewModel.setHorn(it) }
                    )

                    when (uiState.steeringMode) {
                        SteeringMode.STICK -> {
                            FloatingThumbStick(
                                isAirborne = hud.isAirborne,
                                onAxesChanged = { sx, sy ->
                                    viewModel.setStickAxes(sx, sy)
                                }
                            )
                        }
                        SteeringMode.BUTTONS -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                HoldableControlPad(
                                    label = null,
                                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDesc = stringResource(R.string.cd_steer_left),
                                    tag = "steer_left_btn",
                                    accentColor = NeonCyan,
                                    width = 86.dp,
                                    height = 74.dp,
                                    onPressedChanged = {
                                        leftHeld = it
                                        viewModel.setSteer((if (rightHeld) 1f else 0f) - (if (leftHeld) 1f else 0f))
                                    }
                                )
                                HoldableControlPad(
                                    label = null,
                                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDesc = stringResource(R.string.cd_steer_right),
                                    tag = "steer_right_btn",
                                    accentColor = NeonCyan,
                                    width = 86.dp,
                                    height = 74.dp,
                                    onPressedChanged = {
                                        rightHeld = it
                                        viewModel.setSteer((if (rightHeld) 1f else 0f) - (if (leftHeld) 1f else 0f))
                                    }
                                )
                            }
                        }
                        SteeringMode.WHEEL -> {
                            VirtualSteeringWheel(
                                sizeDp = 144.dp,
                                onSteerChanged = { viewModel.setSteer(it) }
                            )
                        }
                        SteeringMode.TILT -> {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(AsphaltDark.copy(alpha = 0.72f))
                                    .border(1.dp, NeonCyan.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text("ГИРОСКОП АКТИВЕН", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                            }
                        }
                    }
                }

                // Bottom-Center: Speedometer + RPM + Nitro + SpaceX COPV
                SpeedometerCluster(hud = hud)

                // Bottom-Right: Flight Thruster, Drift, Nitro, Brake, Gas
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (uiState.selectedCar.hasFlightThrusters) {
                            val lowPressure = hud.copvGasFraction < 0.16f && !hud.hasUnlimitedThrusters
                            HoldableControlPad(
                                label = stringResource(R.string.hud_fly),
                                icon = Icons.Rounded.FlightTakeoff,
                                contentDesc = stringResource(R.string.cd_fly_thruster),
                                tag = "fly_thruster_btn",
                                accentColor = if (hud.hasUnlimitedThrusters) Color(0xFFD946EF) else if (lowPressure) AmberGold else NeonCyan,
                                width = 86.dp,
                                height = 52.dp,
                                cornerRadius = 14.dp,
                                onPressedChanged = { viewModel.setFlyThruster(it) }
                            )
                        }
                        HoldableControlPad(
                            label = "DRIFT",
                            icon = null,
                            contentDesc = stringResource(R.string.cd_handbrake),
                            tag = "handbrake_btn",
                            accentColor = DriftEmerald,
                            width = 72.dp,
                            height = 48.dp,
                            cornerRadius = 14.dp,
                            onPressedChanged = { viewModel.setHandbrake(it) }
                        )
                        HoldableControlPad(
                            label = "N2O",
                            icon = Icons.Rounded.Bolt,
                            contentDesc = stringResource(R.string.cd_nitro),
                            tag = "nitro_btn",
                            accentColor = if (hud.hasUnlimitedNitro) Color(0xFFD946EF) else NeonCyan,
                            width = 78.dp,
                            height = 48.dp,
                            cornerRadius = 14.dp,
                            onPressedChanged = { viewModel.setNitro(it) }
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        HoldableControlPad(
                            label = "ТОРМОЗ",
                            icon = null,
                            contentDesc = stringResource(R.string.cd_brake),
                            tag = "brake_pedal_btn",
                            accentColor = RedlineCrimson,
                            width = 82.dp,
                            height = 74.dp,
                            onPressedChanged = { viewModel.setBrake(if (it) 1f else 0f) }
                        )
                        HoldableControlPad(
                            label = "ГАЗ",
                            icon = null,
                            contentDesc = stringResource(R.string.cd_gas),
                            tag = "gas_pedal_btn",
                            accentColor = NeonCyan,
                            width = 84.dp,
                            height = 104.dp,
                            onPressedChanged = { viewModel.setThrottle(if (it) 1f else 0f) }
                        )
                    }
                }
            }
        }

        // BUSTED (ПОЙМАН!) Modal Overlay in Police Pursuit Mode!
        if (police.isBusted) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianVoid.copy(alpha = 0.86f))
                    .testTag("police_busted_overlay"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 320.dp, max = 440.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(AsphaltDark)
                        .border(2.dp, RedlineCrimson, RoundedCornerShape(24.dp))
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.police_busted_title),
                        style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Black),
                        color = RedlineCrimson
                    )
                    Text(
                        text = stringResource(R.string.police_busted_sub),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BustedStatTile(
                            label = stringResource(R.string.police_survival),
                            value = formatSurvival(police.survivalTimeSec),
                            accent = NeonCyan,
                            modifier = Modifier.weight(1f)
                        )
                        BustedStatTile(
                            label = stringResource(R.string.police_record),
                            value = formatSurvival(police.bestSurvivalSec),
                            accent = DriftEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        BustedStatTile(
                            label = stringResource(R.string.police_wanted),
                            value = "★${police.wantedStars}",
                            accent = AmberGold,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Button(
                        onClick = { viewModel.retryPoliceChase() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("busted_retry_btn"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianVoid)
                    ) {
                        Text(stringResource(R.string.btn_retry_chase), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.openOverlay(ActiveOverlay.GARAGE) },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.btn_garage), color = TextPrimary)
                        }
                        OutlinedButton(
                            onClick = { viewModel.openOverlay(ActiveOverlay.MAP) },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.btn_choose_map), color = NeonCyan)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BustedStatTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianVoid.copy(alpha = 0.72f))
            .border(1.dp, SlateBorder, RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Spacer(modifier = Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = accent)
    }
}

private fun formatSurvival(sec: Float): String {
    val total = sec.toInt().coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return String.format("%02d:%02d", m, s)
}

@Composable
private fun HudIconButton(
    icon: ImageVector,
    contentDesc: String,
    tag: String,
    active: Boolean,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(
                if (active) NeonCyan.copy(alpha = 0.24f)
                else ObsidianVoid.copy(alpha = 0.72f)
            )
            .border(
                width = 1.dp,
                color = if (active) NeonCyan else SlateBorder.copy(alpha = 0.85f),
                shape = CircleShape
            )
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = if (active) NeonCyan else TextPrimary,
            modifier = Modifier.size(21.dp)
        )
    }
}
