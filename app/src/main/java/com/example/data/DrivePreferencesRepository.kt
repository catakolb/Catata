package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.game.CameraMode
import com.example.game.GameMapType
import com.example.game.GraphicsQuality
import com.example.game.SteeringMode
import com.example.game.TrafficDensity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.driveDataStore: DataStore<Preferences> by preferencesDataStore(name = "metrodrive_prefs")

data class DrivePreferences(
    val selectedCarId: String = "tesla_roadster_spacex",
    val paintIndex: Int = 8,
    val customization: CarCustomization = CarCustomization(),
    val activeMap: GameMapType = GameMapType.METRO_STUNT_CITY,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.BALANCED,
    val steeringMode: SteeringMode = SteeringMode.STICK,
    val cameraMode: CameraMode = CameraMode.DYNAMIC,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val trafficDensity: TrafficDensity = TrafficDensity.LOW,
    val totalDistanceKm: Float = 0f,
    val topSpeedKmh: Int = 0,
    val bestDriftScore: Int = 0,
    val bestPoliceSurvivalSec: Float = 0f,
    val totalStuntCoins: Int = 1000
)

class DrivePreferencesRepository(private val context: Context) {

    private object Keys {
        val CAR_ID = stringPreferencesKey("selected_car_id")
        val PAINT_INDEX = intPreferencesKey("paint_index")
        val SPOILER_STYLE = stringPreferencesKey("spoiler_style")
        val BODYKIT_STYLE = stringPreferencesKey("bodykit_style")
        val WHEEL_STYLE = stringPreferencesKey("wheel_style")
        val UNDERGLOW_STYLE = stringPreferencesKey("underglow_style")
        val ENGINE_LEVEL = intPreferencesKey("engine_level")
        val STANCE_LOWERED = booleanPreferencesKey("stance_lowered")
        val ACTIVE_MAP = stringPreferencesKey("active_map")
        val GRAPHICS_QUALITY = stringPreferencesKey("graphics_quality")
        val STEERING_MODE = stringPreferencesKey("steering_mode")
        val CAMERA_MODE = stringPreferencesKey("camera_mode")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val TRAFFIC_DENSITY = stringPreferencesKey("traffic_density")
        val TOTAL_DISTANCE_KM = floatPreferencesKey("total_distance_km")
        val TOP_SPEED_KMH = intPreferencesKey("top_speed_kmh")
        val BEST_DRIFT_SCORE = intPreferencesKey("best_drift_score")
        val BEST_POLICE_SURVIVAL = floatPreferencesKey("best_police_survival_sec")
        val TOTAL_STUNT_COINS = intPreferencesKey("total_stunt_coins")
    }

    val preferencesFlow: Flow<DrivePreferences> = context.driveDataStore.data.map { prefs ->
        DrivePreferences(
            selectedCarId = prefs[Keys.CAR_ID] ?: "tesla_roadster_spacex",
            paintIndex = prefs[Keys.PAINT_INDEX] ?: 8,
            customization = CarCustomization(
                spoiler = prefs[Keys.SPOILER_STYLE]?.let {
                    runCatching { SpoilerStyle.valueOf(it) }.getOrNull()
                } ?: SpoilerStyle.CYBER_NEON_WING,
                bodykit = prefs[Keys.BODYKIT_STYLE]?.let {
                    runCatching { BodykitStyle.valueOf(it) }.getOrNull()
                } ?: BodykitStyle.STOCK,
                wheelStyle = prefs[Keys.WHEEL_STYLE]?.let {
                    runCatching { WheelStyle.valueOf(it) }.getOrNull()
                } ?: WheelStyle.NEON_CYAN,
                underglow = prefs[Keys.UNDERGLOW_STYLE]?.let {
                    runCatching { UnderglowStyle.valueOf(it) }.getOrNull()
                } ?: UnderglowStyle.CYAN,
                engineLevel = (prefs[Keys.ENGINE_LEVEL] ?: 1).coerceIn(0, 3),
                stanceLowered = prefs[Keys.STANCE_LOWERED] ?: false
            ),
            activeMap = prefs[Keys.ACTIVE_MAP]?.let {
                runCatching { GameMapType.valueOf(it) }.getOrNull()
            } ?: GameMapType.METRO_STUNT_CITY,
            graphicsQuality = prefs[Keys.GRAPHICS_QUALITY]?.let {
                runCatching { GraphicsQuality.valueOf(it) }.getOrNull()
            } ?: GraphicsQuality.BALANCED,
            steeringMode = prefs[Keys.STEERING_MODE]?.let {
                runCatching { SteeringMode.valueOf(it) }.getOrNull()
            } ?: SteeringMode.STICK,
            cameraMode = prefs[Keys.CAMERA_MODE]?.let {
                runCatching { CameraMode.valueOf(it) }.getOrNull()
            } ?: CameraMode.DYNAMIC,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            trafficDensity = prefs[Keys.TRAFFIC_DENSITY]?.let {
                runCatching { TrafficDensity.valueOf(it) }.getOrNull()
            } ?: TrafficDensity.LOW,
            totalDistanceKm = prefs[Keys.TOTAL_DISTANCE_KM] ?: 0f,
            topSpeedKmh = prefs[Keys.TOP_SPEED_KMH] ?: 0,
            bestDriftScore = prefs[Keys.BEST_DRIFT_SCORE] ?: 0,
            bestPoliceSurvivalSec = prefs[Keys.BEST_POLICE_SURVIVAL] ?: 0f,
            totalStuntCoins = prefs[Keys.TOTAL_STUNT_COINS] ?: 1000
        )
    }

    suspend fun saveCarSelection(carId: String, paintIndex: Int) {
        context.driveDataStore.edit {
            it[Keys.CAR_ID] = carId
            it[Keys.PAINT_INDEX] = paintIndex
        }
    }

    suspend fun saveCustomization(custom: CarCustomization) {
        context.driveDataStore.edit {
            it[Keys.SPOILER_STYLE] = custom.spoiler.name
            it[Keys.BODYKIT_STYLE] = custom.bodykit.name
            it[Keys.WHEEL_STYLE] = custom.wheelStyle.name
            it[Keys.UNDERGLOW_STYLE] = custom.underglow.name
            it[Keys.ENGINE_LEVEL] = custom.engineLevel
            it[Keys.STANCE_LOWERED] = custom.stanceLowered
        }
    }

    suspend fun saveActiveMap(map: GameMapType) {
        context.driveDataStore.edit { it[Keys.ACTIVE_MAP] = map.name }
    }

    suspend fun saveGraphicsQuality(quality: GraphicsQuality) {
        context.driveDataStore.edit { it[Keys.GRAPHICS_QUALITY] = quality.name }
    }

    suspend fun saveSteeringMode(mode: SteeringMode) {
        context.driveDataStore.edit { it[Keys.STEERING_MODE] = mode.name }
    }

    suspend fun saveCameraMode(mode: CameraMode) {
        context.driveDataStore.edit { it[Keys.CAMERA_MODE] = mode.name }
    }

    suspend fun saveSoundEnabled(enabled: Boolean) {
        context.driveDataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun saveHapticsEnabled(enabled: Boolean) {
        context.driveDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun saveTrafficDensity(density: TrafficDensity) {
        context.driveDataStore.edit { it[Keys.TRAFFIC_DENSITY] = density.name }
    }

    suspend fun saveStats(
        totalDistanceKm: Float,
        topSpeedKmh: Int,
        bestDriftScore: Int,
        bestPoliceSurvivalSec: Float,
        totalStuntCoins: Int
    ) {
        context.driveDataStore.edit {
            it[Keys.TOTAL_DISTANCE_KM] = totalDistanceKm
            it[Keys.TOP_SPEED_KMH] = topSpeedKmh
            it[Keys.BEST_DRIFT_SCORE] = bestDriftScore
            it[Keys.BEST_POLICE_SURVIVAL] = bestPoliceSurvivalSec
            it[Keys.TOTAL_STUNT_COINS] = totalStuntCoins
        }
    }
}
