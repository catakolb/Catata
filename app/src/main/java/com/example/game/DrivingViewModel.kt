package com.example.game

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CarCatalog
import com.example.data.CarCustomization
import com.example.data.CarSpec
import com.example.data.DrivePreferencesRepository
import com.example.game.sim.ControlInputs
import com.example.game.sim.DrivingPhysics
import com.example.game.sim.PoliceChaseManager
import com.example.game.sim.TrafficManager
import com.example.game.world.CityWorld
import com.example.game.world.DistrictType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

class CameraState {
    var x: Float = 84f
    var y: Float = 64f
    var zoomPxPerMeter: Float = 16.5f
    var shakeMag: Float = 0f
    var shakeTimer: Float = 0f

    // Free 360° user touch-drag orbit offsets (driving AND garage!)
    @Volatile var orbitYawOffsetRad: Float = 0f
    @Volatile var orbitPitchOffsetDeg: Float = 0f
    @Volatile var garageYawRad: Float = 0.65f
    @Volatile var garagePitchDeg: Float = 16f
    @Volatile var isGarageDragging: Boolean = false

    fun triggerShake(intensity: Float) {
        shakeMag = maxOf(shakeMag, intensity.coerceIn(0f, 1.2f))
        shakeTimer = maxOf(shakeTimer, 0.28f)
    }

    fun stepShake(dt: Float) {
        if (shakeTimer > 0f) {
            shakeTimer = (shakeTimer - dt).coerceAtLeast(0f)
            shakeMag *= (1f - min(1f, dt * 8f))
        } else {
            shakeMag = 0f
        }
    }

    fun resetDrivingOrbit() {
        orbitYawOffsetRad = 0f
        orbitPitchOffsetDeg = 0f
    }
}

class DrivingViewModel(application: Application) : AndroidViewModel(application) {
    private val prefsRepo = DrivePreferencesRepository(application)

    val world = CityWorld()
    val physics = DrivingPhysics()
    val traffic = TrafficManager()
    val police = PoliceChaseManager()
    val policeChase: PoliceChaseManager get() = police
    val camera = CameraState()

    // Shared 360° Free Orbit Camera fields accessed directly by City3DRenderer (zero allocation)
    @Volatile var camOrbitYawOffset: Float = 0f
    @Volatile var camOrbitPitchOffset: Float = 0f
    @Volatile var camManualHoldTimer: Float = 0f
    @Volatile var garageOrbitYaw: Float = 0.65f
    @Volatile var garageOrbitPitch: Float = 0.28f
    @Volatile var garageUserDragging: Boolean = false

    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    @Volatile var currentInputs = ControlInputs()
        private set

    @Volatile var simTimeSec: Float = 0f
        private set

    // Default to bright crisp daylight (13:30) matching the screenshots & video!
    @Volatile var hourOfDay: Float = 13.5f
        private set

    @Volatile var hornPressed: Boolean = false
        private set

    private var hudPublishAccum = 0f
    private var statsPersistAccum = 0f
    private var fpsAccumSec = 0f
    private var fpsFrames = 0
    private var latestFps = 60

    @Volatile private var pendingTeleport: Pair<Float, Float>? = null
    @Volatile private var pendingResetToRoad: Boolean = false
    @Volatile private var pendingMapSwitch: GameMapType? = null
    @Volatile private var pendingRestartPolice: Boolean = false

    init {
        viewModelScope.launch {
            val saved = prefsRepo.preferencesFlow.first()
            val car = CarCatalog.byId(saved.selectedCarId)
            val paintIdx = saved.paintIndex.coerceIn(0, CarCatalog.paints.lastIndex)
            physics.totalDistanceKm = saved.totalDistanceKm
            physics.topSpeedKmh = saved.topSpeedKmh
            physics.bestDriftScore = saved.bestDriftScore
            physics.totalStuntCoins = saved.totalStuntCoins
            police.bestSurvivalSec = saved.bestPoliceSurvivalSec

            world.setMap(saved.activeMap)
            val spawn = world.getMapSpawn()
            physics.resetTo(spawn.first, spawn.second, spawn.third)

            _uiState.update {
                it.copy(
                    selectedCar = car,
                    paintIndex = paintIdx,
                    customization = saved.customization,
                    activeMap = saved.activeMap,
                    graphicsQuality = saved.graphicsQuality,
                    steeringMode = saved.steeringMode,
                    cameraMode = saved.cameraMode,
                    soundEnabled = saved.soundEnabled,
                    hapticsEnabled = saved.hapticsEnabled,
                    trafficDensity = saved.trafficDensity,
                    hud = it.hud.copy(
                        totalDistanceKm = saved.totalDistanceKm,
                        topSpeedKmh = saved.topSpeedKmh,
                        bestDriftScore = saved.bestDriftScore,
                        hasFlightThrusters = car.hasFlightThrusters,
                        hasUnlimitedThrusters = car.hasUnlimitedThrusters,
                        hasUnlimitedNitro = car.hasUnlimitedNitro,
                        hasNoSpeedLimit = car.hasNoSpeedLimit,
                        police = police.buildHudState(),
                        stunt = physics.buildStuntHudState()
                    )
                )
            }
        }
    }

    fun startDriving() {
        val state = _uiState.value
        val firstStart = !state.hasStartedSession
        if (firstStart) {
            pendingMapSwitch = state.activeMap
        } else if (state.activeMap.isPoliceChase && (!police.isActive || police.isBusted)) {
            pendingRestartPolice = true
        }
        _uiState.update {
            it.copy(
                screen = ActiveScreen.DRIVING,
                overlay = ActiveOverlay.NONE,
                hasStartedSession = true
            )
        }
    }

    fun returnToTitle() {
        currentInputs = ControlInputs()
        hornPressed = false
        persistStatsNow()
        _uiState.update {
            it.copy(
                screen = ActiveScreen.TITLE,
                overlay = ActiveOverlay.NONE
            )
        }
    }

    fun selectMap(map: GameMapType, startImmediately: Boolean = false) {
        pendingMapSwitch = map
        camera.resetDrivingOrbit()
        _uiState.update {
            it.copy(
                activeMap = map,
                waypoint = null,
                overlay = if (startImmediately) ActiveOverlay.NONE else it.overlay,
                screen = if (startImmediately) ActiveScreen.DRIVING else it.screen,
                hasStartedSession = if (startImmediately) true else it.hasStartedSession
            )
        }
        viewModelScope.launch { prefsRepo.saveActiveMap(map) }
    }

    fun retryPoliceChase() {
        pendingRestartPolice = true
        camera.resetDrivingOrbit()
    }

    fun openOverlay(overlay: ActiveOverlay) {
        currentInputs = ControlInputs()
        hornPressed = false
        _uiState.update { it.copy(overlay = overlay) }
    }

    fun closeOverlay() {
        _uiState.update { it.copy(overlay = ActiveOverlay.NONE) }
    }

    fun selectCar(car: CarSpec, paintIndex: Int) {
        val safePaint = paintIndex.coerceIn(0, CarCatalog.paints.lastIndex)
        _uiState.update {
            it.copy(
                selectedCar = car,
                paintIndex = safePaint,
                hud = it.hud.copy(
                    hasFlightThrusters = car.hasFlightThrusters,
                    hasUnlimitedThrusters = car.hasUnlimitedThrusters,
                    hasUnlimitedNitro = car.hasUnlimitedNitro,
                    hasNoSpeedLimit = car.hasNoSpeedLimit,
                    copvGasFraction = 1f,
                    isCopvRecharging = false,
                    isFlightThrusterActive = false
                )
            )
        }
        physics.copvGas = 1f
        physics.nitro = 1f
        viewModelScope.launch { prefsRepo.saveCarSelection(car.id, safePaint) }
    }

    fun updateCustomization(transform: (CarCustomization) -> CarCustomization) {
        val updated = transform(_uiState.value.customization)
        _uiState.update { it.copy(customization = updated) }
        viewModelScope.launch { prefsRepo.saveCustomization(updated) }
    }

    fun setGraphicsQuality(quality: GraphicsQuality) {
        _uiState.update { it.copy(graphicsQuality = quality) }
        viewModelScope.launch { prefsRepo.saveGraphicsQuality(quality) }
    }

    fun setSteeringMode(mode: SteeringMode) {
        currentInputs = currentInputs.copy(steer = 0f, pitchInput = 0f)
        _uiState.update { it.copy(steeringMode = mode) }
        viewModelScope.launch { prefsRepo.saveSteeringMode(mode) }
    }

    fun setCameraMode(mode: CameraMode) {
        _uiState.update { it.copy(cameraMode = mode) }
        viewModelScope.launch { prefsRepo.saveCameraMode(mode) }
    }

    fun cycleCameraMode() {
        val all = CameraMode.entries
        val next = all[(_uiState.value.cameraMode.ordinal + 1) % all.size]
        setCameraMode(next)
    }

    fun onDrivingCameraDrag(deltaXPx: Float, deltaYPx: Float) {
        val yawDelta = -deltaXPx * 0.0055f
        val pitchDelta = deltaYPx * 0.16f
        camera.orbitYawOffsetRad = normalizeRad(camera.orbitYawOffsetRad + yawDelta)
        camera.orbitPitchOffsetDeg = (camera.orbitPitchOffsetDeg + pitchDelta).coerceIn(-16f, 62f)
        camOrbitYawOffset = camera.orbitYawOffsetRad
        camOrbitPitchOffset = camera.orbitPitchOffsetDeg
        camManualHoldTimer = 4.5f
    }

    fun resetDrivingCameraOrbit() {
        camOrbitYawOffset = 0f
        camOrbitPitchOffset = 0f
        camManualHoldTimer = 0f
        camera.resetDrivingOrbit()
    }

    fun onGarageCameraDrag(deltaXPx: Float, deltaYPx: Float) {
        camera.isGarageDragging = true
        camera.garageYawRad = normalizeRad(camera.garageYawRad - deltaXPx * 0.0085f)
        camera.garagePitchDeg = (camera.garagePitchDeg + deltaYPx * 0.18f).coerceIn(5f, 48f)
        garageUserDragging = true
        garageOrbitYaw = camera.garageYawRad
        garageOrbitPitch = camera.garagePitchDeg
    }

    fun onGarageCameraDragEnd() {
        camera.isGarageDragging = false
        garageUserDragging = false
    }

    fun setTimePreset(preset: TimePreset) {
        when (preset) {
            TimePreset.DAWN -> hourOfDay = 6.2f
            TimePreset.DAY -> hourOfDay = 13.5f
            TimePreset.SUNSET -> hourOfDay = 18.4f
            TimePreset.NIGHT -> hourOfDay = 23.0f
            TimePreset.AUTO -> Unit
        }
        _uiState.update { it.copy(timePreset = preset) }
    }

    fun setWeatherMode(mode: WeatherMode) {
        _uiState.update { it.copy(weatherMode = mode) }
    }

    fun setTrafficDensity(density: TrafficDensity) {
        _uiState.update { it.copy(trafficDensity = density) }
        viewModelScope.launch { prefsRepo.saveTrafficDensity(density) }
    }

    fun toggleSound() {
        val next = !_uiState.value.soundEnabled
        _uiState.update { it.copy(soundEnabled = next) }
        viewModelScope.launch { prefsRepo.saveSoundEnabled(next) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        _uiState.update { it.copy(hapticsEnabled = enabled) }
        viewModelScope.launch { prefsRepo.saveHapticsEnabled(enabled) }
    }

    fun toggleHeadlights() {
        _uiState.update { it.copy(headlightsOn = !it.headlightsOn) }
    }

    fun setWaypoint(wx: Float, wy: Float, label: String = "GPS") {
        _uiState.update { it.copy(waypoint = Waypoint(wx, wy, label)) }
    }

    fun clearWaypoint() {
        _uiState.update { it.copy(waypoint = null) }
    }

    fun teleportTo(wx: Float, wy: Float) {
        pendingTeleport = wx to wy
        _uiState.update { it.copy(overlay = ActiveOverlay.NONE) }
    }

    fun teleportToDistrict(district: DistrictType) {
        val target = world.findDistrictSpawn(district)
        teleportTo(target.first, target.second)
    }

    fun recoverCarToRoad() {
        pendingResetToRoad = true
        _uiState.update { it.copy(overlay = ActiveOverlay.NONE) }
    }

    // Real-time multi-touch driving controls
    fun setThrottle(value: Float) { currentInputs = currentInputs.copy(throttle = value.coerceIn(0f, 1f)) }
    fun setBrake(value: Float) { currentInputs = currentInputs.copy(brake = value.coerceIn(0f, 1f)) }
    fun setSteer(value: Float) { currentInputs = currentInputs.copy(steer = value.coerceIn(-1f, 1f)) }
    fun setStickAxes(steerX: Float, pitchY: Float) {
        currentInputs = currentInputs.copy(
            steer = steerX.coerceIn(-1f, 1f),
            pitchInput = pitchY.coerceIn(-1f, 1f)
        )
    }
    fun setHandbrake(pressed: Boolean) { currentInputs = currentInputs.copy(handbrake = pressed) }
    fun setNitro(pressed: Boolean) { currentInputs = currentInputs.copy(nitro = pressed) }
    fun setFlyThruster(pressed: Boolean) { currentInputs = currentInputs.copy(flyThruster = pressed) }
    fun setHorn(pressed: Boolean) { hornPressed = pressed }

    fun applyGyroSteerIfActive(tiltSteer: Float) {
        if (_uiState.value.steeringMode == SteeringMode.TILT) {
            currentInputs = currentInputs.copy(steer = tiltSteer.coerceIn(-1f, 1f), pitchInput = 0f)
        }
    }

    fun drainPendingActions() {
        pendingMapSwitch?.let { map ->
            pendingMapSwitch = null
            world.setMap(map)
            val spawn = world.getMapSpawn()
            physics.resetTo(spawn.first, spawn.second, spawn.third)
            if (map.isPoliceChase) {
                police.startChase(spawn.first, spawn.second, spawn.third)
            } else {
                police.stopChase()
            }
            publishHudSnapshot()
        }
        if (pendingRestartPolice) {
            pendingRestartPolice = false
            val spawn = world.getMapSpawn()
            physics.resetTo(spawn.first, spawn.second, spawn.third)
            police.startChase(spawn.first, spawn.second, spawn.third)
            publishHudSnapshot()
        }
        pendingTeleport?.let { (tx, ty) ->
            pendingTeleport = null
            physics.resetTo(tx, ty, 0f)
            if (police.isActive) {
                police.startChase(tx, ty, 0f)
            }
            publishHudSnapshot()
        }
        if (pendingResetToRoad) {
            pendingResetToRoad = false
            val ix = world.nearestIntersectionIndex(physics.x)
            val iy = world.nearestIntersectionIndex(physics.y)
            physics.resetTo(ix * CityWorld.BLOCK_SIZE, iy * CityWorld.BLOCK_SIZE + CityWorld.LANE_INNER_OFFSET, 0f)
            publishHudSnapshot()
        }
    }

    fun stepSimulation(dt: Float, viewportMinDimPx: Float): Float {
        val state = _uiState.value
        val clampedDt = dt.coerceIn(0.001f, 0.045f)
        simTimeSec += clampedDt

        // Track live FPS estimate for HUD/diagnostics
        fpsAccumSec += clampedDt
        fpsFrames++
        if (fpsAccumSec >= 0.5f) {
            latestFps = (fpsFrames / fpsAccumSec).toInt().coerceIn(1, 120)
            fpsAccumSec = 0f
            fpsFrames = 0
        }

        drainPendingActions()

        if (state.timePreset == TimePreset.AUTO) {
            hourOfDay = (hourOfDay + clampedDt * 0.06f) % 24f
        }

        val isRain = state.weatherMode == WeatherMode.RAIN

        // Pause movement while Busted overlay is shown
        var totalImpact = 0f
        if (!police.isBusted) {
            val stepRes = physics.step(
                dt = clampedDt,
                car = state.selectedCar,
                customization = state.customization,
                inputs = currentInputs,
                world = world,
                isRain = isRain
            )
            totalImpact = stepRes.collisionImpact

            if (state.activeMap.isPoliceChase) {
                if (!police.isActive) {
                    police.startChase(physics.x, physics.y, physics.heading)
                }
                val policeImpact = police.step(clampedDt, physics, world)
                if (policeImpact > totalImpact) totalImpact = policeImpact
            } else if (police.isActive) {
                police.stopChase()
            }
        }

        if (camManualHoldTimer > 0f) {
            camManualHoldTimer = (camManualHoldTimer - clampedDt).coerceAtLeast(0f)
        }
        if (totalImpact > 0.12f) {
            camera.triggerShake(totalImpact)
        }
        camera.stepShake(clampedDt)

        // Clear GPS waypoint when reached
        state.waypoint?.let { wp ->
            if (hypot(wp.x - physics.x, wp.y - physics.y) < 18f) {
                _uiState.update { it.copy(waypoint = null) }
            }
        }

        hudPublishAccum += clampedDt
        if (hudPublishAccum >= 0.06f) {
            hudPublishAccum = 0f
            publishHudSnapshot()
        }

        statsPersistAccum += clampedDt
        if (statsPersistAccum >= 10f) {
            statsPersistAccum = 0f
            persistStatsNow()
        }

        return if (state.hapticsEnabled && totalImpact > 0.16f) totalImpact else 0f
    }

    private fun publishHudSnapshot() {
        val state = _uiState.value
        val wp = state.waypoint
        var wpDist: Int? = null
        var wpAngleRel: Float? = null
        if (wp != null) {
            val dx = wp.x - physics.x
            val dy = wp.y - physics.y
            wpDist = hypot(dx, dy).toInt()
            wpAngleRel = atan2(dy, dx) - physics.heading
        }
        val orbitMoved = kotlin.math.abs(camera.orbitYawOffsetRad) > 0.08f ||
            kotlin.math.abs(camera.orbitPitchOffsetDeg) > 4f

        _uiState.update { current ->
            current.copy(
                hud = HudTelemetry(
                    speedKmh = physics.speedKmh.toInt(),
                    rpmFraction = ((physics.rpm - 850f) / 7650f).coerceIn(0.08f, 1f),
                    gearLabel = physics.gearLabel,
                    nitroFraction = physics.nitro,
                    isNitroActive = physics.isNitroActive,
                    isDrifting = physics.isDrifting,
                    currentDriftScore = physics.currentDriftScore,
                    bestDriftScore = physics.bestDriftScore,
                    topSpeedKmh = physics.topSpeedKmh,
                    totalDistanceKm = physics.totalDistanceKm,
                    district = world.districtAt(physics.x, physics.y),
                    timeLabel = formatClock(hourOfDay),
                    playerX = physics.x,
                    playerY = physics.y,
                    playerHeading = physics.heading,
                    waypointDistanceMeters = wpDist,
                    waypointAngleRel = wpAngleRel,
                    hasFlightThrusters = current.selectedCar.hasFlightThrusters,
                    hasUnlimitedThrusters = current.selectedCar.hasUnlimitedThrusters,
                    hasUnlimitedNitro = current.selectedCar.hasUnlimitedNitro,
                    hasNoSpeedLimit = current.selectedCar.hasNoSpeedLimit,
                    copvGasFraction = physics.copvGas,
                    isCopvRecharging = physics.isCopvRecharging,
                    isFlightThrusterActive = physics.isFlightThrusterActive,
                    altitudeMeters = physics.altitudeMeters.toInt().coerceAtLeast(0),
                    isAirborne = physics.altitudeMeters > 0.6f,
                    cameraOrbitOffsetActive = orbitMoved,
                    fpsEstimate = latestFps,
                    police = police.buildHudState(),
                    stunt = physics.buildStuntHudState()
                )
            )
        }
    }

    fun persistStatsNow() {
        val dist = physics.totalDistanceKm
        val top = physics.topSpeedKmh
        val drift = physics.bestDriftScore
        val bestSurv = police.bestSurvivalSec
        val coins = physics.totalStuntCoins
        viewModelScope.launch {
            prefsRepo.saveStats(dist, top, drift, bestSurv, coins)
        }
    }

    private fun formatClock(hourOfDay: Float): String {
        val norm = ((hourOfDay % 24f) + 24f) % 24f
        val h = norm.toInt()
        val m = ((norm - h) * 60f).toInt().coerceIn(0, 59)
        return String.format("%02d:%02d", h, m)
    }

    private fun normalizeRad(a: Float): Float {
        var r = a
        val twoPi = (2.0 * PI).toFloat()
        while (r > PI) r -= twoPi
        while (r < -PI) r += twoPi
        return r
    }
}
