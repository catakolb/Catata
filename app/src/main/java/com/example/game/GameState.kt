package com.example.game

import com.example.data.CarCatalog
import com.example.data.CarCustomization
import com.example.data.CarSpec
import com.example.game.world.DistrictType

enum class ActiveScreen {
    TITLE,
    DRIVING
}

enum class ActiveOverlay {
    NONE,
    GARAGE,
    MAP,
    SETTINGS
}

enum class SteeringMode {
    STICK,
    BUTTONS,
    WHEEL,
    TILT
}

enum class CameraMode {
    DYNAMIC,
    CLOSE,
    WIDE
}

enum class TimePreset {
    AUTO,
    DAWN,
    DAY,
    SUNSET,
    NIGHT
}

enum class WeatherMode {
    CLEAR,
    RAIN,
    FOG
}

enum class TrafficDensity {
    LOW,
    NORMAL,
    DENSE
}

enum class GraphicsQuality(val label: String) {
    PERFORMANCE_60FPS("60 FPS Макс"),
    BALANCED("Баланс"),
    ULTRA("Ультра")
}

enum class GameMapType(
    val title: String,
    val subtitle: String,
    val badge: String,
    val isPoliceChase: Boolean = false
) {
    METRO_STUNT_CITY(
        title = "Мегаполис и Стант-Парк",
        subtitle = "Трамплины, петля 360°, небоскрёбы, телебашня и аэродром",
        badge = "ОТКРЫТЫЙ МИР"
    ),
    POLICE_PURSUIT(
        title = "Полицейская погоня",
        subtitle = "Выживай против полиции, вертолётов и летающих Тесл! 5с на уход",
        badge = "ПОГОНЯ ★5",
        isPoliceChase = true
    ),
    SKY_STUNT_ARENA(
        title = "Небесный Стант-Парк",
        subtitle = "Мега-трамплины, двойные петли 360° и воздушные платформы",
        badge = "ТРЮКИ"
    ),
    ALPINE_AIRFIELD(
        title = "Шоссе и Аэродром",
        subtitle = "Сосновый лес, скоростной автобан и ВПП для разгона 1000+ км/ч",
        badge = "СКОРОСТЬ"
    )
}

enum class PoliceUnitType {
    SEDAN,
    SUV,
    SUPERCAR,
    HELICOPTER,
    FLYING_TESLA
}

data class PoliceRadarDot(
    val x: Float,
    val y: Float,
    val type: PoliceUnitType
)

data class PoliceChaseHudState(
    val active: Boolean = false,
    val wantedStars: Int = 1,
    val survivalTimeSec: Float = 0f,
    val bestSurvivalSec: Float = 0f,
    val bustTimerSec: Float = 0f,
    val isPinning: Boolean = false,
    val isBusted: Boolean = false,
    val activePoliceCount: Int = 0,
    val helicopterCount: Int = 0,
    val flyingTeslaCount: Int = 0,
    val policeDots: List<PoliceRadarDot> = emptyList()
)

data class StuntHudState(
    val activeTrickTitle: String = "",
    val activeTrickSub: String = "",
    val comboMultiplier: Int = 1,
    val totalCoins: Int = 0,
    val lastRewardCoins: Int = 0,
    val bannerAlpha: Float = 0f,
    val copvEmptyAirNotice: Boolean = false
)

data class Waypoint(
    val x: Float,
    val y: Float,
    val label: String = "GPS"
)

data class HudTelemetry(
    val speedKmh: Int = 0,
    val rpmFraction: Float = 0.14f,
    val gearLabel: String = "1",
    val nitroFraction: Float = 1f,
    val isNitroActive: Boolean = false,
    val isDrifting: Boolean = false,
    val currentDriftScore: Int = 0,
    val bestDriftScore: Int = 0,
    val topSpeedKmh: Int = 0,
    val totalDistanceKm: Float = 0f,
    val district: DistrictType = DistrictType.DOWNTOWN,
    val timeLabel: String = "13:30",
    val playerX: Float = 0f,
    val playerY: Float = 0f,
    val playerHeading: Float = 0f,
    val waypointDistanceMeters: Int? = null,
    val waypointAngleRel: Float? = null,
    val hasFlightThrusters: Boolean = false,
    val hasUnlimitedThrusters: Boolean = false,
    val hasUnlimitedNitro: Boolean = false,
    val hasNoSpeedLimit: Boolean = false,
    val copvGasFraction: Float = 1f,
    val isCopvRecharging: Boolean = false,
    val isFlightThrusterActive: Boolean = false,
    val altitudeMeters: Int = 0,
    val isAirborne: Boolean = false,
    val cameraOrbitOffsetActive: Boolean = false,
    val fpsEstimate: Int = 60,
    val police: PoliceChaseHudState = PoliceChaseHudState(),
    val stunt: StuntHudState = StuntHudState()
)

data class GameUiState(
    val screen: ActiveScreen = ActiveScreen.TITLE,
    val overlay: ActiveOverlay = ActiveOverlay.NONE,
    val hasStartedSession: Boolean = false,
    val selectedCar: CarSpec = CarCatalog.cars.first(),
    val paintIndex: Int = CarCatalog.cars.first().defaultPaintIndex,
    val customization: CarCustomization = CarCustomization(),
    val activeMap: GameMapType = GameMapType.METRO_STUNT_CITY,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.BALANCED,
    val steeringMode: SteeringMode = SteeringMode.STICK,
    val cameraMode: CameraMode = CameraMode.DYNAMIC,
    val timePreset: TimePreset = TimePreset.DAY,
    val weatherMode: WeatherMode = WeatherMode.CLEAR,
    val trafficDensity: TrafficDensity = TrafficDensity.LOW,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val headlightsOn: Boolean = false,
    val waypoint: Waypoint? = null,
    val hud: HudTelemetry = HudTelemetry()
)
