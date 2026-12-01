package com.example.game.world

import androidx.compose.ui.graphics.Color
import com.example.game.GameMapType
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class DistrictType {
    DOWNTOWN,
    HIGHWAY,
    MIDTOWN,
    PARK_WATERFRONT,
    INDUSTRIAL
}

enum class RoofStyle {
    FLAT_HVAC,
    HELIPAD,
    GLASS_SKYLIGHT,
    WAREHOUSE_RIBBED,
    NEON_CROWN
}

enum class LandmarkKind {
    NONE,
    STUNT_PLAZA,
    AIRPORT_RUNWAY,
    TV_TOWER_PLAZA,
    PINE_FOREST,
    SKY_ARENA_HUB
}

enum class BuildingArchetype {
    GLASS_SKYSCRAPER,
    TWIN_NEON_TOWER,
    MIDTOWN_RESIDENTIAL,
    AIRPORT_HANGAR,
    MODERN_OFFICE
}

data class Building(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val heightMeters: Float,
    val baseColor: Color,
    val roofColor: Color,
    val windowTint: Color,
    val neonAccent: Color?,
    val roofStyle: RoofStyle,
    val windowRows: Int,
    val windowCols: Int,
    val litSeed: Int,
    val podiumHeight: Float = 5.5f,
    val hasSetbackTier: Boolean = false,
    val hasSpire: Boolean = false,
    val billboardColor: Color? = null,
    val archetype: BuildingArchetype = BuildingArchetype.GLASS_SKYSCRAPER
) {
    val width: Float get() = right - left
    val depth: Float get() = bottom - top
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

data class TreeProp(
    val x: Float,
    val y: Float,
    val radius: Float,
    val heightMeters: Float,
    val shadeVariant: Int,
    val isPine: Boolean = true
)

data class StreetLamp(
    val x: Float,
    val y: Float,
    val warm: Boolean
)

data class WaterPool(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val cornerRadius: Float
)

data class StuntRamp(
    val centerX: Float,
    val centerY: Float,
    val length: Float,
    val width: Float,
    val height: Float,
    val dirX: Float,
    val dirY: Float,
    val yawDeg: Float,
    val accentColor: Color,
    val isMegaCurved: Boolean = false
)

data class StuntLoopProp(
    val x: Float,
    val y: Float,
    val radius: Float,
    val width: Float,
    val yawDeg: Float,
    val accentColor: Color
)

data class LandmarkProp(
    val x: Float,
    val y: Float,
    val yawDeg: Float,
    val scale: Float,
    val type: LandmarkPropType,
    val accentColor: Color = Color(0xFF00E5FF)
)

enum class LandmarkPropType {
    TV_TOWER,
    RACE_START_GATE,
    RADAR_TOWER,
    SPAWN_NEON_RING,
    RUNWAY_STRIP
}

data class HighwayArch(
    val x: Float,
    val y: Float,
    val spanWidth: Float,
    val height: Float,
    val rotYDeg: Float,
    val neonColor: Color
)

data class CityBlock(
    val bx: Int,
    val by: Int,
    val district: DistrictType,
    val landmark: LandmarkKind,
    val isPark: Boolean,
    val isDriftPlaza: Boolean,
    val isConcretePlaza: Boolean,
    val buildings: List<Building>,
    val trees: List<TreeProp>,
    val lamps: List<StreetLamp>,
    val waterPool: WaterPool?,
    val stuntRamps: List<StuntRamp>,
    val stuntLoops: List<StuntLoopProp>,
    val landmarkProps: List<LandmarkProp>,
    val highwayArches: List<HighwayArch>
)

enum class TrafficLightPhase {
    NS_GREEN,
    NS_AMBER,
    EW_GREEN,
    EW_AMBER
}

data class CollisionResult(
    val hit: Boolean,
    val resolvedX: Float,
    val resolvedY: Float,
    val normalX: Float,
    val normalY: Float,
    val floorHeight: Float = 0f
)

data class RampSample(
    val onRamp: Boolean,
    val rampHeight: Float,
    val slopeRatio: Float,
    val dirX: Float,
    val dirY: Float
)

/**
 * Multi-map diverse non-repeating procedural open-world generator supporting 4 distinct worlds:
 * 1. METRO_STUNT_CITY: Central Stunt Park Plaza (mega-ramps, giant 360° loop, race gate),
 *    Downtown Neon Glass Towers & TV Broadcast Spire, Airport/Military Airstrip & Pine Forest Highways.
 * 2. POLICE_PURSUIT: Wide tactical chase city with open escape boulevards, jump ramps, and airport straights.
 * 3. SKY_STUNT_ARENA: Massive stunt playground packed with curved mega-ramps, giant neon loops & boost pads.
 * 4. ALPINE_AIRFIELD: Lush pine-forest valleys, endless 6-lane autobahn & giant runway for 1000+ km/h runs.
 */
class CityWorld {
    companion object {
        const val BLOCK_SIZE = 168f
        const val ROAD_WIDTH = 34f
        const val ROAD_HALF = ROAD_WIDTH * 0.5f
        const val SIDEWALK_WIDTH = 4.2f
        const val LANE_INNER_OFFSET = 4.6f
        const val LANE_OUTER_OFFSET = 11.4f
    }

    @Volatile
    var activeMap: GameMapType = GameMapType.METRO_STUNT_CITY
        private set

    private val blockCache = ConcurrentHashMap<Long, CityBlock>()

    fun setMap(map: GameMapType) {
        if (activeMap != map) {
            activeMap = map
            blockCache.clear()
        }
    }

    fun getMapSpawn(): Triple<Float, Float, Float> {
        return when (activeMap) {
            GameMapType.METRO_STUNT_CITY -> Triple(84f, 64f, 0f) // Center of bright Stunt Plaza facing Mega-Ramp & Race Gate!
            GameMapType.POLICE_PURSUIT -> Triple(0f, LANE_INNER_OFFSET, 0f) // Grand Pursuit Boulevard
            GameMapType.SKY_STUNT_ARENA -> Triple(84f, 84f, 0f) // Center of Sky Stunt Arena
            GameMapType.ALPINE_AIRFIELD -> Triple(0f, LANE_INNER_OFFSET, 0f) // Straight onto Alpine Autobahn & Runway
        }
    }

    fun blockCoord(worldMeters: Float): Int = floor(worldMeters / BLOCK_SIZE).toInt()

    fun nearestIntersectionIndex(worldMeters: Float): Int =
        floor((worldMeters + BLOCK_SIZE * 0.5f) / BLOCK_SIZE).toInt()

    fun isHighwayAvenueX(ix: Int): Boolean = ix == 0 || abs(ix) % 3 == 0
    fun isHighwayAvenueY(iy: Int): Boolean = iy == 0 || abs(iy) % 3 == 0

    fun getBlock(bx: Int, by: Int): CityBlock {
        val key = (bx.toLong() shl 32) or (by.toLong() and 0xFFFFFFFFL)
        blockCache[key]?.let { return it }
        if (blockCache.size > 380) {
            blockCache.clear()
        }
        val created = generateBlock(bx, by)
        blockCache[key] = created
        return created
    }

    fun districtAt(worldX: Float, worldY: Float): DistrictType {
        return getBlock(blockCoord(worldX), blockCoord(worldY)).district
    }

    fun sampleRampAt(worldX: Float, worldY: Float): RampSample {
        val cBx = blockCoord(worldX)
        val cBy = blockCoord(worldY)
        for (by in (cBy - 1)..(cBy + 1)) {
            for (bx in (cBx - 1)..(cBx + 1)) {
                val ramps = getBlock(bx, by).stuntRamps
                for (i in ramps.indices) {
                    val r = ramps[i]
                    val dx = worldX - r.centerX
                    val dy = worldY - r.centerY
                    val along = dx * r.dirX + dy * r.dirY
                    val lat = -dx * r.dirY + dy * r.dirX
                    val halfL = r.length * 0.5f
                    val halfW = r.width * 0.5f
                    if (along in -halfL..(halfL + 1.8f) && abs(lat) <= halfW) {
                        val progress = ((along + halfL) / r.length).coerceIn(0f, 1f)
                        val curve = if (r.isMegaCurved) {
                            progress * 0.22f + progress * progress * 0.78f
                        } else {
                            progress * 0.35f + progress * progress * 0.65f
                        }
                        val h = r.height * curve
                        val slope = if (r.isMegaCurved) {
                            (r.height / r.length) * (0.22f + 1.56f * progress)
                        } else {
                            (r.height / r.length) * (0.35f + 1.30f * progress)
                        }
                        return RampSample(
                            onRamp = true,
                            rampHeight = h,
                            slopeRatio = slope,
                            dirX = r.dirX,
                            dirY = r.dirY
                        )
                    }
                }
            }
        }
        return RampSample(false, 0f, 0f, 1f, 0f)
    }

    fun trafficLightPhase(ix: Int, iy: Int, simTimeSec: Float): TrafficLightPhase {
        val cycle = 22f
        val offset = ((ix * 7 + iy * 13) and 15) * 1.1f
        val t = ((simTimeSec + offset) % cycle + cycle) % cycle
        return when {
            t < 9f -> TrafficLightPhase.NS_GREEN
            t < 11f -> TrafficLightPhase.NS_AMBER
            t < 20f -> TrafficLightPhase.EW_GREEN
            else -> TrafficLightPhase.EW_AMBER
        }
    }

    fun isInParkGrass(worldX: Float, worldY: Float): Boolean {
        val bx = blockCoord(worldX)
        val by = blockCoord(worldY)
        val block = getBlock(bx, by)
        if (!block.isPark) return false
        val localX = worldX - bx * BLOCK_SIZE
        val localY = worldY - by * BLOCK_SIZE
        val margin = ROAD_HALF + SIDEWALK_WIDTH
        return localX > margin && localX < (BLOCK_SIZE - margin) &&
            localY > margin && localY < (BLOCK_SIZE - margin)
    }

    fun resolveBuildingCollision(
        x: Float,
        y: Float,
        radius: Float,
        altitudeMeters: Float = 0f
    ): CollisionResult {
        var curX = x
        var curY = y
        var hitAny = false
        var outNx = 0f
        var outNy = 0f
        var supportFloor = 0f

        val centerBx = blockCoord(x)
        val centerBy = blockCoord(y)

        for (by in (centerBy - 1)..(centerBy + 1)) {
            for (bx in (centerBx - 1)..(centerBx + 1)) {
                val block = getBlock(bx, by)
                for (i in block.buildings.indices) {
                    val b = block.buildings[i]
                    val roofTop = b.heightMeters + 0.25f
                    if (altitudeMeters >= roofTop - 0.90f) {
                        val insideFootprint = curX >= b.left - radius * 0.45f &&
                            curX <= b.right + radius * 0.45f &&
                            curY >= b.top - radius * 0.45f &&
                            curY <= b.bottom + radius * 0.45f
                        if (insideFootprint && roofTop > supportFloor) {
                            supportFloor = roofTop
                        }
                        continue
                    }

                    val closestX = curX.coerceIn(b.left, b.right)
                    val closestY = curY.coerceIn(b.top, b.bottom)
                    val dx = curX - closestX
                    val dy = curY - closestY
                    val distSq = dx * dx + dy * dy

                    if (distSq < radius * radius) {
                        hitAny = true
                        if (distSq > 0.0001f) {
                            val dist = sqrt(distSq)
                            val nx = dx / dist
                            val ny = dy / dist
                            val overlap = radius - dist
                            curX += nx * overlap
                            curY += ny * overlap
                            outNx = nx
                            outNy = ny
                        } else {
                            val dLeft = abs(curX - b.left)
                            val dRight = abs(b.right - curX)
                            val dTop = abs(curY - b.top)
                            val dBottom = abs(b.bottom - curY)
                            val minD = min(min(dLeft, dRight), min(dTop, dBottom))
                            when (minD) {
                                dLeft -> { curX = b.left - radius; outNx = -1f; outNy = 0f }
                                dRight -> { curX = b.right + radius; outNx = 1f; outNy = 0f }
                                dTop -> { curY = b.top - radius; outNx = 0f; outNy = -1f }
                                else -> { curY = b.bottom + radius; outNx = 0f; outNy = 1f }
                            }
                        }
                    }
                }
            }
        }
        return CollisionResult(hitAny, curX, curY, outNx, outNy, supportFloor)
    }

    fun findDistrictSpawn(target: DistrictType): Pair<Float, Float> {
        if (target == DistrictType.DOWNTOWN) {
            val s = getMapSpawn()
            return s.first to s.second
        }
        if (target == DistrictType.HIGHWAY) return (BLOCK_SIZE * 2f) to LANE_INNER_OFFSET
        for (radius in 1..18) {
            for (dy in -radius..radius) {
                for (dx in -radius..radius) {
                    if (abs(dx) != radius && abs(dy) != radius) continue
                    if (computeDistrict(dx, dy) == target) {
                        val wx = dx * BLOCK_SIZE + BLOCK_SIZE * 0.5f
                        val wy = dy * BLOCK_SIZE + LANE_INNER_OFFSET
                        return wx to wy
                    }
                }
            }
        }
        return 0f to LANE_INNER_OFFSET
    }

    fun computeDistrict(bx: Int, by: Int): DistrictType {
        return when (activeMap) {
            GameMapType.SKY_STUNT_ARENA -> {
                if (abs(bx) <= 1 && abs(by) <= 1) DistrictType.HIGHWAY else DistrictType.DOWNTOWN
            }
            GameMapType.ALPINE_AIRFIELD -> {
                when {
                    by == 0 || by == 1 -> DistrictType.HIGHWAY
                    abs(by) == 2 && abs(bx) <= 2 -> DistrictType.INDUSTRIAL
                    else -> DistrictType.PARK_WATERFRONT
                }
            }
            GameMapType.POLICE_PURSUIT -> {
                when {
                    by == 0 || bx == 0 -> DistrictType.HIGHWAY
                    abs(bx) <= 1 && abs(by) <= 1 -> DistrictType.DOWNTOWN
                    (abs(bx) + abs(by)) % 3 == 0 -> DistrictType.INDUSTRIAL
                    else -> DistrictType.MIDTOWN
                }
            }
            GameMapType.METRO_STUNT_CITY -> {
                when {
                    bx == 0 && by == 0 -> DistrictType.HIGHWAY // Central Stunt Plaza!
                    bx == 1 && by == 0 -> DistrictType.INDUSTRIAL // Airport & Military Runway!
                    bx == -1 && by == 0 -> DistrictType.DOWNTOWN // TV Broadcast Spire & Glass Towers!
                    by == -1 -> DistrictType.PARK_WATERFRONT // Pine Forest Highway & Waterfront!
                    abs(bx) <= 1 && abs(by) <= 1 -> DistrictType.DOWNTOWN
                    by == 0 || abs(bx) % 3 == 0 -> DistrictType.HIGHWAY
                    else -> {
                        val n1 = sin(bx * 0.42f + cos(by * 0.37f) * 1.5f)
                        val n2 = cos(by * 0.39f - sin(bx * 0.31f) * 1.3f)
                        val combined = (n1 + n2) * 0.5f
                        when {
                            combined > 0.28f -> DistrictType.DOWNTOWN
                            combined > -0.10f -> DistrictType.MIDTOWN
                            combined > -0.45f -> DistrictType.PARK_WATERFRONT
                            else -> DistrictType.INDUSTRIAL
                        }
                    }
                }
            }
        }
    }

    private fun computeLandmark(bx: Int, by: Int, district: DistrictType): LandmarkKind {
        return when (activeMap) {
            GameMapType.METRO_STUNT_CITY -> when {
                bx == 0 && by == 0 -> LandmarkKind.STUNT_PLAZA
                bx == 1 && by == 0 -> LandmarkKind.AIRPORT_RUNWAY
                bx == -1 && by == 0 -> LandmarkKind.TV_TOWER_PLAZA
                by == -1 && abs(bx) <= 2 -> LandmarkKind.PINE_FOREST
                abs(bx) % 3 == 0 && abs(by) % 3 == 0 -> LandmarkKind.STUNT_PLAZA
                district == DistrictType.PARK_WATERFRONT -> LandmarkKind.PINE_FOREST
                else -> LandmarkKind.NONE
            }
            GameMapType.SKY_STUNT_ARENA -> when {
                abs(bx) <= 1 && abs(by) <= 1 -> LandmarkKind.SKY_ARENA_HUB
                (bx + by) % 2 == 0 -> LandmarkKind.STUNT_PLAZA
                else -> LandmarkKind.TV_TOWER_PLAZA
            }
            GameMapType.ALPINE_AIRFIELD -> when {
                by == 0 && bx in -2..3 -> LandmarkKind.AIRPORT_RUNWAY
                by == 1 && bx == 0 -> LandmarkKind.STUNT_PLAZA
                else -> LandmarkKind.PINE_FOREST
            }
            GameMapType.POLICE_PURSUIT -> when {
                bx == 0 && by == 0 -> LandmarkKind.STUNT_PLAZA
                bx == 2 && by == 0 -> LandmarkKind.AIRPORT_RUNWAY
                bx == -1 && by == -1 -> LandmarkKind.TV_TOWER_PLAZA
                (bx + by) % 4 == 0 -> LandmarkKind.PINE_FOREST
                else -> LandmarkKind.NONE
            }
        }
    }

    private fun generateBlock(bx: Int, by: Int): CityBlock {
        val district = computeDistrict(bx, by)
        val landmark = computeLandmark(bx, by, district)
        val roll = rand01(bx, by, 1)

        val isConcretePlaza = landmark == LandmarkKind.STUNT_PLAZA ||
            landmark == LandmarkKind.SKY_ARENA_HUB ||
            landmark == LandmarkKind.AIRPORT_RUNWAY
        val isPark = !isConcretePlaza && (
            landmark == LandmarkKind.PINE_FOREST ||
                (district == DistrictType.PARK_WATERFRONT && roll < 0.85f)
            )
        val isDriftPlaza = isConcretePlaza || (!isPark && district == DistrictType.HIGHWAY)

        val blockLeft = bx * BLOCK_SIZE + ROAD_HALF
        val blockTop = by * BLOCK_SIZE + ROAD_HALF
        val blockRight = (bx + 1) * BLOCK_SIZE - ROAD_HALF
        val blockBottom = (by + 1) * BLOCK_SIZE - ROAD_HALF
        val innerLeft = blockLeft + SIDEWALK_WIDTH
        val innerTop = blockTop + SIDEWALK_WIDTH
        val innerRight = blockRight - SIDEWALK_WIDTH
        val innerBottom = blockBottom - SIDEWALK_WIDTH
        val innerW = innerRight - innerLeft
        val innerH = innerBottom - innerTop
        val centerX = (innerLeft + innerRight) * 0.5f
        val centerY = (innerTop + innerBottom) * 0.5f

        val buildings = mutableListOf<Building>()
        val trees = mutableListOf<TreeProp>()
        val stuntRamps = mutableListOf<StuntRamp>()
        val stuntLoops = mutableListOf<StuntLoopProp>()
        val landmarkProps = mutableListOf<LandmarkProp>()
        val highwayArches = mutableListOf<HighwayArch>()
        var waterPool: WaterPool? = null

        val warmLamps = district != DistrictType.DOWNTOWN && district != DistrictType.HIGHWAY
        // Streamlined 4 corner streetlamps per block for crisp visuals & 60 FPS
        val lamps = listOf(
            StreetLamp(blockLeft + 2.8f, blockTop + 2.8f, warmLamps),
            StreetLamp(blockRight - 2.8f, blockTop + 2.8f, warmLamps),
            StreetLamp(blockLeft + 2.8f, blockBottom - 2.8f, warmLamps),
            StreetLamp(blockRight - 2.8f, blockBottom - 2.8f, warmLamps)
        )

        // Overhead Highway Gantries & Expressway Launch Ramps
        if (isHighwayAvenueY(by) && abs(bx) % 2 == 1) {
            val roadX = bx * BLOCK_SIZE + BLOCK_SIZE * 0.5f
            val roadY = by * BLOCK_SIZE
            highwayArches.add(
                HighwayArch(
                    x = roadX,
                    y = roadY,
                    spanWidth = ROAD_WIDTH + 3.6f,
                    height = 10.8f,
                    rotYDeg = 90f,
                    neonColor = if (abs(bx) % 4 == 1) Color(0xFF00E5FF) else Color(0xFFFF3B5C)
                )
            )
            val eastbound = bx >= 0
            stuntRamps.add(
                StuntRamp(
                    centerX = roadX,
                    centerY = roadY + (if (eastbound) LANE_OUTER_OFFSET else -LANE_OUTER_OFFSET),
                    length = 22.0f,
                    width = 7.2f,
                    height = 4.5f,
                    dirX = if (eastbound) 1f else -1f,
                    dirY = 0f,
                    yawDeg = if (eastbound) 0f else 180f,
                    accentColor = Color(0xFF00E5FF),
                    isMegaCurved = true
                )
            )
        }

        when (landmark) {
            LandmarkKind.STUNT_PLAZA, LandmarkKind.SKY_ARENA_HUB -> {
                // Iconic Stunt Park Plaza matching screenshots & video:
                // Bright concrete tile plaza, glowing red/cyan spawn ring, curved Mega-Ramps,
                // Giant 360° Neon Vertical Loop, Race Start Gate, and sleek corner neon glass skyscraper!
                landmarkProps.add(
                    LandmarkProp(
                        x = centerX - 18f,
                        y = centerY - 22f,
                        yawDeg = 0f,
                        scale = 1.0f,
                        type = LandmarkPropType.SPAWN_NEON_RING,
                        accentColor = Color(0xFFFF2A55)
                    )
                )
                landmarkProps.add(
                    LandmarkProp(
                        x = centerX + 26f,
                        y = centerY - 40f,
                        yawDeg = 0f,
                        scale = 1.0f,
                        type = LandmarkPropType.RACE_START_GATE,
                        accentColor = Color(0xFF00E5FF)
                    )
                )
                // Giant Curved Blue-Neon Mega-Ramp!
                stuntRamps.add(
                    StuntRamp(
                        centerX = centerX + 24f,
                        centerY = centerY + 12f,
                        length = 34f,
                        width = 12f,
                        height = 11.5f,
                        dirX = 1f,
                        dirY = 0f,
                        yawDeg = 0f,
                        accentColor = Color(0xFF00E5FF),
                        isMegaCurved = true
                    )
                )
                // Secondary opposite launch ramp for mid-air flips
                stuntRamps.add(
                    StuntRamp(
                        centerX = centerX - 28f,
                        centerY = centerY + 34f,
                        length = 26f,
                        width = 10f,
                        height = 8.2f,
                        dirX = 0f,
                        dirY = -1f,
                        yawDeg = 90f,
                        accentColor = Color(0xFFFF3B5C),
                        isMegaCurved = true
                    )
                )
                // Giant 360° Neon Stunt Loop!
                stuntLoops.add(
                    StuntLoopProp(
                        x = centerX + 18f,
                        y = centerY + 42f,
                        radius = 18f,
                        width = 8.5f,
                        yawDeg = 0f,
                        accentColor = if (landmark == LandmarkKind.SKY_ARENA_HUB) Color(0xFF00E5FF) else Color(0xFFFF2A55)
                    )
                )
                if (landmark == LandmarkKind.SKY_ARENA_HUB) {
                    stuntRamps.add(
                        StuntRamp(
                            centerX = centerX - 18f,
                            centerY = centerY - 36f,
                            length = 32f,
                            width = 11f,
                            height = 12.5f,
                            dirX = -1f,
                            dirY = 0f,
                            yawDeg = 180f,
                            accentColor = Color(0xFFD946EF),
                            isMegaCurved = true
                        )
                    )
                }
                // Sleek corner neon skyscraper framing the stunt plaza
                buildings.add(
                    createBuilding(
                        left = innerLeft + 4f,
                        top = innerTop + 4f,
                        right = innerLeft + 34f,
                        bottom = innerTop + 34f,
                        district = DistrictType.DOWNTOWN,
                        seed = hashCoords(bx, by, 777),
                        forcedArchetype = BuildingArchetype.TWIN_NEON_TOWER
                    )
                )
            }

            LandmarkKind.AIRPORT_RUNWAY -> {
                // Wide Military/Airport Airstrip with Runway markings, Radar Tower, Hangar & Launch Ramp!
                landmarkProps.add(
                    LandmarkProp(
                        x = centerX,
                        y = centerY,
                        yawDeg = 0f,
                        scale = 1.0f,
                        type = LandmarkPropType.RUNWAY_STRIP,
                        accentColor = Color(0xFFFACC15)
                    )
                )
                landmarkProps.add(
                    LandmarkProp(
                        x = innerRight - 16f,
                        y = innerTop + 18f,
                        yawDeg = 0f,
                        scale = 1.0f,
                        type = LandmarkPropType.RADAR_TOWER,
                        accentColor = Color(0xFF38BDF8)
                    )
                )
                // Aviation Hangar on the north apron
                buildings.add(
                    createBuilding(
                        left = innerLeft + 10f,
                        top = innerTop + 8f,
                        right = innerLeft + 56f,
                        bottom = innerTop + 36f,
                        district = DistrictType.INDUSTRIAL,
                        seed = hashCoords(bx, by, 303),
                        forcedArchetype = BuildingArchetype.AIRPORT_HANGAR
                    )
                )
                // High-speed Runway Take-Off Ramp
                stuntRamps.add(
                    StuntRamp(
                        centerX = centerX + 26f,
                        centerY = centerY + 18f,
                        length = 28f,
                        width = 11f,
                        height = 7.5f,
                        dirX = 1f,
                        dirY = 0f,
                        yawDeg = 0f,
                        accentColor = Color(0xFFFACC15),
                        isMegaCurved = true
                    )
                )
            }

            LandmarkKind.TV_TOWER_PLAZA -> {
                // Iconic Towering Broadcast TV Spire (like in the screenshot!) + Glass Skyscrapers
                landmarkProps.add(
                    LandmarkProp(
                        x = centerX,
                        y = centerY,
                        yawDeg = 0f,
                        scale = 1.0f,
                        type = LandmarkPropType.TV_TOWER,
                        accentColor = Color(0xFF00E5FF)
                    )
                )
                buildings.add(
                    createBuilding(
                        left = innerLeft + 6f,
                        top = innerTop + 6f,
                        right = innerLeft + 44f,
                        bottom = innerTop + 42f,
                        district = DistrictType.DOWNTOWN,
                        seed = hashCoords(bx, by, 501),
                        forcedArchetype = BuildingArchetype.GLASS_SKYSCRAPER
                    )
                )
                buildings.add(
                    createBuilding(
                        left = innerRight - 44f,
                        top = innerBottom - 42f,
                        right = innerRight - 6f,
                        bottom = innerBottom - 6f,
                        district = DistrictType.DOWNTOWN,
                        seed = hashCoords(bx, by, 502),
                        forcedArchetype = BuildingArchetype.TWIN_NEON_TOWER
                    )
                )
            }

            LandmarkKind.PINE_FOREST -> {
                // Lush Pine Forest Valley (matching the pine-lined highway in the video!)
                if (rand01(bx, by, 2) > 0.45f) {
                    val mX = innerW * 0.24f
                    val mY = innerH * 0.24f
                    waterPool = WaterPool(innerLeft + mX, innerTop + mY, innerRight - mX, innerBottom - mY, 12f)
                }
                val treeCount = 14 + (rand01(bx, by, 5) * 8).toInt()
                for (i in 0 until treeCount) {
                    val tx = innerLeft + 6f + rand01(bx, by, 10 + i * 2) * (innerW - 12f)
                    val ty = innerTop + 6f + rand01(bx, by, 11 + i * 2) * (innerH - 12f)
                    val insideWater = waterPool?.let {
                        tx > it.left - 4f && tx < it.right + 4f && ty > it.top - 4f && ty < it.bottom + 4f
                    } ?: false
                    if (!insideWater) {
                        val r = 3.2f + rand01(bx, by, 50 + i) * 2.4f
                        trees.add(TreeProp(tx, ty, r, 10f + rand01(bx, by, 90 + i) * 9f, i % 3, isPine = true))
                    }
                }
                // Occasional forest clearing stunt ramp
                if (abs(bx + by) % 2 == 0) {
                    stuntRamps.add(
                        StuntRamp(
                            centerX = centerX,
                            centerY = innerBottom - 16f,
                            length = 22f,
                            width = 8.5f,
                            height = 5.6f,
                            dirX = 1f,
                            dirY = 0f,
                            yawDeg = 0f,
                            accentColor = Color(0xFF10B981),
                            isMegaCurved = true
                        )
                    )
                }
            }

            LandmarkKind.NONE -> {
                // Varied Non-Repeating Urban City Blocks with wide drive-through plazas
                val variant = abs(hashCoords(bx, by, 42)) % 4
                val alleyGap = 24f
                val splitX = innerLeft + innerW * (0.44f + rand01(bx, by, 7) * 0.12f)
                val splitY = innerTop + innerH * (0.44f + rand01(bx, by, 8) * 0.12f)
                val slots = listOf(
                    floatArrayOf(innerLeft, innerTop, splitX - alleyGap * 0.5f, splitY - alleyGap * 0.5f),
                    floatArrayOf(splitX + alleyGap * 0.5f, innerTop, innerRight, splitY - alleyGap * 0.5f),
                    floatArrayOf(innerLeft, splitY + alleyGap * 0.5f, splitX - alleyGap * 0.5f, innerBottom),
                    floatArrayOf(splitX + alleyGap * 0.5f, splitY + alleyGap * 0.5f, innerRight, innerBottom)
                )
                val keepA = variant
                val keepB = (variant + 2) % 4
                for (i in slots.indices) {
                    if (i != keepA && i != keepB) continue
                    val s = slots[i]
                    val pad = 4f + rand01(bx, by, 20 + i) * 5f
                    val bLeft = s[0] + pad
                    val bTop = s[1] + pad
                    val bRight = s[2] - pad
                    val bBottom = s[3] - pad
                    if (bRight - bLeft > 15f && bBottom - bTop > 15f) {
                        buildings.add(
                            createBuilding(
                                left = bLeft,
                                top = bTop,
                                right = bRight,
                                bottom = bBottom,
                                district = district,
                                seed = hashCoords(bx, by, 100 + i)
                            )
                        )
                    }
                }
                for (i in 0 until 5) {
                    val tx = innerLeft + 6f + rand01(bx, by, 70 + i) * (innerW - 12f)
                    val ty = innerTop + 6f + rand01(bx, by, 80 + i) * (innerH - 12f)
                    val overlaps = buildings.any { b ->
                        tx > b.left - 4.5f && tx < b.right + 4.5f && ty > b.top - 4.5f && ty < b.bottom + 4.5f
                    }
                    if (!overlaps) {
                        trees.add(TreeProp(tx, ty, 3.0f, 9.5f, i % 3, isPine = true))
                    }
                }
            }
        }

        return CityBlock(
            bx = bx,
            by = by,
            district = district,
            landmark = landmark,
            isPark = isPark,
            isDriftPlaza = isDriftPlaza,
            isConcretePlaza = isConcretePlaza,
            buildings = buildings,
            trees = trees,
            lamps = lamps,
            waterPool = waterPool,
            stuntRamps = stuntRamps,
            stuntLoops = stuntLoops,
            landmarkProps = landmarkProps,
            highwayArches = highwayArches
        )
    }

    private fun createBuilding(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        district: DistrictType,
        seed: Int,
        forcedArchetype: BuildingArchetype? = null
    ): Building {
        val hRand = ((seed ushr 3) and 0xFF) / 255f
        val cRand = ((seed ushr 11) and 0xFF)

        val archetype = forcedArchetype ?: when (district) {
            DistrictType.DOWNTOWN, DistrictType.HIGHWAY ->
                if (cRand % 2 == 0) BuildingArchetype.TWIN_NEON_TOWER else BuildingArchetype.GLASS_SKYSCRAPER
            DistrictType.MIDTOWN ->
                if (cRand % 2 == 0) BuildingArchetype.MIDTOWN_RESIDENTIAL else BuildingArchetype.MODERN_OFFICE
            DistrictType.INDUSTRIAL -> BuildingArchetype.AIRPORT_HANGAR
            DistrictType.PARK_WATERFRONT -> BuildingArchetype.MODERN_OFFICE
        }

        val height = when (archetype) {
            BuildingArchetype.GLASS_SKYSCRAPER -> 52f + hRand * 62f
            BuildingArchetype.TWIN_NEON_TOWER -> 44f + hRand * 54f
            BuildingArchetype.MODERN_OFFICE -> 26f + hRand * 28f
            BuildingArchetype.MIDTOWN_RESIDENTIAL -> 20f + hRand * 22f
            BuildingArchetype.AIRPORT_HANGAR -> 13f + hRand * 10f
        }

        val palette = when (archetype) {
            BuildingArchetype.GLASS_SKYSCRAPER, BuildingArchetype.TWIN_NEON_TOWER -> listOf(
                Triple(Color(0xFF2C425E), Color(0xFF476385), Color(0xFF7DD3FC)),
                Triple(Color(0xFF233852), Color(0xFF395578), Color(0xFF38BDF8)),
                Triple(Color(0xFF334155), Color(0xFF526680), Color(0xFF93C5FD)),
                Triple(Color(0xFF1E3A5F), Color(0xFF2E5484), Color(0xFF5EEAD4))
            )
            BuildingArchetype.MIDTOWN_RESIDENTIAL -> listOf(
                Triple(Color(0xFF6B5B50), Color(0xFF87766A), Color(0xFFFDE68A)),
                Triple(Color(0xFF525A66), Color(0xFF707B8C), Color(0xFFBAE6FD))
            )
            BuildingArchetype.MODERN_OFFICE -> listOf(
                Triple(Color(0xFF3E526A), Color(0xFF5B7390), Color(0xFFBAE6FD)),
                Triple(Color(0xFF334E5E), Color(0xFF4B6E82), Color(0xFF67E8F9))
            )
            BuildingArchetype.AIRPORT_HANGAR -> listOf(
                Triple(Color(0xFF4B5563), Color(0xFF6B7280), Color(0xFFFDE047)),
                Triple(Color(0xFF3F4A59), Color(0xFF5C687A), Color(0xFF94A3B8))
            )
        }

        val (baseCol, roofCol, winTint) = palette[cRand % palette.size]
        val neonPalette = listOf(
            Color(0xFF00E5FF),
            Color(0xFFFF2A55),
            Color(0xFF38BDF8),
            Color(0xFF10B981),
            Color(0xFFD946EF)
        )
        val neonAccent = if (archetype == BuildingArchetype.TWIN_NEON_TOWER || archetype == BuildingArchetype.GLASS_SKYSCRAPER) {
            neonPalette[(seed ushr 5) % neonPalette.size]
        } else null

        val roofStyle = when (archetype) {
            BuildingArchetype.AIRPORT_HANGAR -> RoofStyle.WAREHOUSE_RIBBED
            BuildingArchetype.TWIN_NEON_TOWER -> RoofStyle.NEON_CROWN
            BuildingArchetype.GLASS_SKYSCRAPER -> if (cRand % 2 == 0) RoofStyle.HELIPAD else RoofStyle.NEON_CROWN
            else -> RoofStyle.FLAT_HVAC
        }

        return Building(
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            heightMeters = height,
            baseColor = baseCol,
            roofColor = roofCol,
            windowTint = winTint,
            neonAccent = neonAccent,
            roofStyle = roofStyle,
            windowRows = ((bottom - top) / 4.5f).toInt().coerceIn(3, 8),
            windowCols = ((right - left) / 4.5f).toInt().coerceIn(3, 8),
            litSeed = seed,
            podiumHeight = if (height > 28f) 6.0f else 4.0f,
            hasSetbackTier = height > 44f,
            hasSpire = height > 65f,
            billboardColor = neonAccent,
            archetype = archetype
        )
    }

    private fun hashCoords(bx: Int, by: Int, salt: Int): Int {
        var h = bx * 374761393 + by * 668265263 + salt * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        return h xor (h ushr 16)
    }

    private fun rand01(bx: Int, by: Int, salt: Int): Float {
        val h = hashCoords(bx, by, salt) and 0x7FFFFFFF
        return (h % 10000) / 10000f
    }
}
