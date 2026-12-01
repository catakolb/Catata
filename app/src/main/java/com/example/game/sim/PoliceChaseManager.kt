package com.example.game.sim

import com.example.game.PoliceChaseHudState
import com.example.game.PoliceRadarDot
import com.example.game.PoliceUnitType
import com.example.game.world.CityWorld
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

class PoliceUnit(
    val id: Int,
    var type: PoliceUnitType,
    var x: Float,
    var y: Float,
    var altitude: Float,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var vz: Float = 0f,
    var heading: Float = 0f,
    var wheelSpinRad: Float = 0f,
    var rotorSpinDeg: Float = 0f,
    var sirenPhase: Float = 0f,
    var jetActive: Boolean = false
)

/**
 * High-intensity Police Pursuit Survival AI:
 * - Wanted level climbs from ★1 to ★5 over survival time & speed/stunts.
 * - Spawns escalating police fleet:
 *   ★1: Police Interceptor Sedans
 *   ★2: Fast Police SUVs + Interceptors
 *   ★3: Police Supercars + Overhead Police Helicopters with spinning rotors & searchlights!
 *   ★4-5: Flying Police Tesla Roadsters with red/blue jet flames pursuing in full 3D airspace!
 * - 5.0-second Arrest / Escape Timer: If police hook/pin/trap you, a 5.0s countdown begins.
 *   Break free > 9.5m or accelerate > 56 km/h to reset; reach 0.0s -> BUSTED (ПОЙМАН)!
 */
class PoliceChaseManager {
    val units = ArrayList<PoliceUnit>(10)

    var isActive: Boolean = false
        private set
    val active: Boolean
        get() = isActive
    var wantedStars: Int = 1
        private set
    var survivalTimeSec: Float = 0f
        private set
    var bestSurvivalSec: Float = 0f
    var bustTimerSec: Float = 0f
        private set
    var isPinning: Boolean = false
        private set
    var isBusted: Boolean = false
        private set

    private var nextUnitId = 1
    private var spawnCooldown = 0f
    private val rng = Random(777)

    fun startChase(playerX: Float, playerY: Float, playerHeading: Float) {
        units.clear()
        isActive = true
        wantedStars = 1
        survivalTimeSec = 0f
        bustTimerSec = 0f
        isPinning = false
        isBusted = false
        spawnCooldown = 0.5f

        // Spawn 2 initial police interceptors behind & ahead to start the chase immediately
        spawnUnit(PoliceUnitType.SEDAN, playerX - cos(playerHeading) * 32f, playerY - sin(playerHeading) * 32f, playerHeading)
        spawnUnit(PoliceUnitType.SEDAN, playerX + cos(playerHeading) * 65f, playerY + sin(playerHeading) * 65f, playerHeading + PI.toFloat())
    }

    fun stopChase() {
        units.clear()
        isActive = false
        wantedStars = 1
        survivalTimeSec = 0f
        bustTimerSec = 0f
        isPinning = false
        isBusted = false
    }

    fun step(
        dt: Float,
        player: DrivingPhysics,
        world: CityWorld
    ): Float {
        if (!isActive || isBusted) return 0f

        survivalTimeSec += dt
        if (survivalTimeSec > bestSurvivalSec) {
            bestSurvivalSec = survivalTimeSec
        }

        // Escalate Wanted Level ★1 -> ★5 over survival time (and faster at extreme speed/flight!)
        val heatBoost = if (player.speedKmh > 260f || player.altitudeMeters > 8f) 1.35f else 1.0f
        val effectiveTime = survivalTimeSec * heatBoost
        wantedStars = when {
            effectiveTime >= 95f -> 5
            effectiveTime >= 62f -> 4
            effectiveTime >= 35f -> 3
            effectiveTime >= 15f -> 2
            else -> 1
        }

        // Target active fleet size & composition by Wanted Level
        val targetCount = when (wantedStars) {
            1 -> 2
            2 -> 4
            3 -> 6
            4 -> 7
            else -> 8
        }

        spawnCooldown -= dt
        if (units.size < targetCount && spawnCooldown <= 0f) {
            spawnNextUnitForWantedLevel(player)
            spawnCooldown = 1.6f
        }

        var maxImpact = 0f
        var anyPinned = false
        val speedScale = 1.0f + (wantedStars - 1) * 0.24f

        val iter = units.iterator()
        while (iter.hasNext()) {
            val u = iter.next()
            u.sirenPhase += dt * (7.5f + wantedStars * 1.2f)

            val dxToP = player.x - u.x
            val dyToP = player.y - u.y
            val dist2D = hypot(dxToP, dyToP)

            // Recycle far-behind units so the chase always stays relentless and exciting
            if (dist2D > 260f) {
                iter.remove()
                continue
            }

            // Lead target slightly ahead of player to cut them off
            val leadTime = (dist2D / 75f).coerceIn(0.15f, 1.1f)
            val aimX = player.x + player.vx * leadTime * 0.45f
            val aimY = player.y + player.vy * leadTime * 0.45f
            val toAimX = aimX - u.x
            val toAimY = aimY - u.y
            val targetAngle = atan2(toAimY, toAimX)

            when (u.type) {
                PoliceUnitType.HELICOPTER -> {
                    u.rotorSpinDeg = (u.rotorSpinDeg + dt * 1120f) % 360f
                    val desiredAlt = (player.altitudeMeters + 24f).coerceIn(22f, 140f)
                    val desiredSpeed = (58f + wantedStars * 18f).coerceAtLeast(player.speedMps * 1.04f)
                    val steerAngle = atan2(dyToP, dxToP)
                    var angDiff = steerAngle - u.heading
                    while (angDiff > PI) angDiff -= (2.0 * PI).toFloat()
                    while (angDiff < -PI) angDiff += (2.0 * PI).toFloat()
                    u.heading += angDiff * (dt * 2.8f).coerceAtMost(1f)

                    val hoverPull = if (dist2D > 18f) 1f else (dist2D / 18f)
                    val targetVx = cos(steerAngle) * desiredSpeed * hoverPull
                    val targetVy = sin(steerAngle) * desiredSpeed * hoverPull
                    u.vx += (targetVx - u.vx) * (dt * 2.4f).coerceAtMost(1f)
                    u.vy += (targetVy - u.vy) * (dt * 2.4f).coerceAtMost(1f)
                    u.vz = (desiredAlt - u.altitude) * 2.2f

                    u.x += u.vx * dt
                    u.y += u.vy * dt
                    u.altitude = (u.altitude + u.vz * dt).coerceAtLeast(16f)
                }

                PoliceUnitType.FLYING_TESLA -> {
                    // Flying Police Tesla Roadster hunts player BOTH on roads AND in mid-air!
                    val targetAlt = if (player.altitudeMeters > 2.5f) {
                        (player.altitudeMeters + 1.2f).coerceAtLeast(2.0f)
                    } else if (dist2D > 35f) {
                        6.5f // Swoops over buildings!
                    } else {
                        0.0f
                    }
                    u.jetActive = targetAlt > 0.6f || dist2D > 25f
                    val maxSpeed = (95f * speedScale).coerceAtLeast(player.speedMps * 1.12f).coerceAtMost(240f)
                    var angDiff = targetAngle - u.heading
                    while (angDiff > PI) angDiff -= (2.0 * PI).toFloat()
                    while (angDiff < -PI) angDiff += (2.0 * PI).toFloat()
                    u.heading += angDiff * (dt * 5.2f).coerceAtMost(1f)

                    val fwdX = cos(u.heading)
                    val fwdY = sin(u.heading)
                    val accel = 72f * speedScale
                    u.vx += (fwdX * maxSpeed - u.vx) * (dt * 2.6f).coerceAtMost(1f) + fwdX * accel * dt * 0.15f
                    u.vy += (fwdY * maxSpeed - u.vy) * (dt * 2.6f).coerceAtMost(1f) + fwdY * accel * dt * 0.15f
                    u.vz += ((targetAlt - u.altitude) * 3.8f - u.vz) * (dt * 3.5f).coerceAtMost(1f)

                    u.x += u.vx * dt
                    u.y += u.vy * dt
                    u.altitude = (u.altitude + u.vz * dt).coerceAtLeast(0f)
                    u.wheelSpinRad += hypot(u.vx, u.vy) * dt * 2.5f

                    val col = world.resolveBuildingCollision(u.x, u.y, 1.6f, u.altitude)
                    if (col.hit) {
                        u.x = col.resolvedX
                        u.y = col.resolvedY
                        u.altitude += 5.5f * dt // Boost up over buildings!
                    }
                }

                PoliceUnitType.SEDAN, PoliceUnitType.SUV, PoliceUnitType.SUPERCAR -> {
                    val baseTop = when (u.type) {
                        PoliceUnitType.SEDAN -> 58f
                        PoliceUnitType.SUV -> 64f
                        PoliceUnitType.SUPERCAR -> 84f
                        else -> 60f
                    }
                    val rubberband = if (dist2D > 35f) (player.speedMps * 1.08f).coerceAtMost(145f) else 0f
                    val maxSpeed = maxOf(baseTop * speedScale, rubberband)

                    var angDiff = targetAngle - u.heading
                    while (angDiff > PI) angDiff -= (2.0 * PI).toFloat()
                    while (angDiff < -PI) angDiff += (2.0 * PI).toFloat()
                    val turnRate = if (u.type == PoliceUnitType.SUPERCAR) 5.2f else 4.2f
                    u.heading += angDiff * (dt * turnRate).coerceAtMost(1f)

                    val fwdX = cos(u.heading)
                    val fwdY = sin(u.heading)
                    val targetVx = fwdX * maxSpeed
                    val targetVy = fwdY * maxSpeed
                    val accelLerp = (dt * (2.2f + wantedStars * 0.35f)).coerceAtMost(1f)
                    u.vx += (targetVx - u.vx) * accelLerp
                    u.vy += (targetVy - u.vy) * accelLerp

                    u.x += u.vx * dt
                    u.y += u.vy * dt
                    val ramp = world.sampleRampAt(u.x, u.y)
                    u.altitude = if (ramp.onRamp) ramp.rampHeight else 0f
                    u.wheelSpinRad += hypot(u.vx, u.vy) * dt * 2.6f

                    val col = world.resolveBuildingCollision(u.x, u.y, 1.7f, u.altitude)
                    if (col.hit) {
                        u.x = col.resolvedX
                        u.y = col.resolvedY
                        // Slide cleanly around building corners
                        val dot = u.vx * col.normalX + u.vy * col.normalY
                        if (dot < 0f) {
                            u.vx -= col.normalX * dot * 1.4f
                            u.vy -= col.normalY * dot * 1.4f
                        }
                    }
                }
            }

            // Player <-> Police collision & pinning detection (ground & flying police Teslas!)
            if (u.type != PoliceUnitType.HELICOPTER) {
                val altDiff = abs(player.altitudeMeters - u.altitude)
                val pDist = hypot(player.x - u.x, player.y - u.y)
                val contactRadius = 3.25f

                if (pDist < contactRadius && altDiff < 2.6f) {
                    val nx = if (pDist > 0.01f) (player.x - u.x) / pDist else 1f
                    val ny = if (pDist > 0.01f) (player.y - u.y) / pDist else 0f
                    val overlap = contactRadius - pDist

                    // Separate cars smoothly and transfer realistic ramming momentum
                    player.x += nx * overlap * 0.48f
                    player.y += ny * overlap * 0.48f
                    u.x -= nx * overlap * 0.52f
                    u.y -= ny * overlap * 0.52f

                    val relVx = player.vx - u.vx
                    val relVy = player.vy - u.vy
                    val closing = relVx * nx + relVy * ny
                    if (closing < 0f) {
                        val impulse = (-closing).coerceAtMost(32f)
                        player.vx += nx * impulse * 0.42f
                        player.vy += ny * impulse * 0.42f
                        u.vx -= nx * impulse * 0.58f
                        u.vy -= ny * impulse * 0.58f
                        val impactNorm = (impulse / 22f).coerceIn(0.15f, 1.0f)
                        if (impactNorm > maxImpact) maxImpact = impactNorm
                    }
                    anyPinned = true
                }

                // Close proximity trap check: if a police car hooks right onto you and slows you down
                if (pDist < 6.4f && altDiff < 3.6f && player.speedKmh < 46f) {
                    anyPinned = true
                }
            }
        }

        // Separate overlapping police cars slightly from each other
        for (i in 0 until units.size) {
            for (j in i + 1 until units.size) {
                val a = units[i]
                val b = units[j]
                if (a.type == PoliceUnitType.HELICOPTER || b.type == PoliceUnitType.HELICOPTER) continue
                val dx = b.x - a.x
                val dy = b.y - a.y
                val d = hypot(dx, dy)
                if (d in 0.01f..3.6f) {
                    val push = (3.6f - d) * 0.5f
                    val nx = dx / d
                    val ny = dy / d
                    a.x -= nx * push; a.y -= ny * push
                    b.x += nx * push; b.y += ny * push
                }
            }
        }

        // 5-Second Bust / Escape Countdown!
        if (anyPinned) {
            if (!isPinning) {
                isPinning = true
                bustTimerSec = 5.0f
            } else {
                bustTimerSec = (bustTimerSec - dt).coerceAtLeast(0f)
                if (bustTimerSec <= 0f) {
                    isBusted = true
                    player.vx *= 0.1f
                    player.vy *= 0.1f
                }
            }
        } else if (isPinning) {
            // Check if player broke free (either faster than 56 km/h or > 9.5m away from all ground/tesla police)
            val closestThreat = units
                .filter { it.type != PoliceUnitType.HELICOPTER }
                .minOfOrNull { hypot(player.x - it.x, player.y - it.y) } ?: 999f
            if (closestThreat > 9.5f || player.speedKmh > 58f || player.altitudeMeters > 10f) {
                isPinning = false
                bustTimerSec = 0f
            } else {
                // Still boxed in close -> countdown keeps ticking!
                bustTimerSec = (bustTimerSec - dt * 0.85f).coerceAtLeast(0f)
                if (bustTimerSec <= 0f) {
                    isBusted = true
                }
            }
        }

        return maxImpact
    }

    private fun spawnNextUnitForWantedLevel(player: DrivingPhysics) {
        val heliCount = units.count { it.type == PoliceUnitType.HELICOPTER }
        val teslaCount = units.count { it.type == PoliceUnitType.FLYING_TESLA }

        val type = when {
            wantedStars >= 4 && teslaCount < (if (wantedStars == 5) 2 else 1) -> PoliceUnitType.FLYING_TESLA
            wantedStars >= 3 && heliCount < (if (wantedStars == 5) 2 else 1) -> PoliceUnitType.HELICOPTER
            wantedStars >= 3 && rng.nextFloat() < 0.55f -> PoliceUnitType.SUPERCAR
            wantedStars >= 2 && rng.nextFloat() < 0.50f -> PoliceUnitType.SUV
            else -> PoliceUnitType.SEDAN
        }

        val angleOffset = (rng.nextFloat() - 0.5f) * 2.2f
        val spawnBehind = rng.nextFloat() < 0.65f
        val dirAngle = if (spawnBehind) player.heading + PI.toFloat() + angleOffset else player.heading + angleOffset * 0.5f
        val dist = 58f + rng.nextFloat() * 42f
        val sx = player.x + cos(dirAngle) * dist
        val sy = player.y + sin(dirAngle) * dist
        spawnUnit(type, sx, sy, atan2(player.y - sy, player.x - sx))
    }

    private fun spawnUnit(type: PoliceUnitType, x: Float, y: Float, heading: Float) {
        val alt = when (type) {
            PoliceUnitType.HELICOPTER -> 30f
            PoliceUnitType.FLYING_TESLA -> 6f
            else -> 0f
        }
        units.add(
            PoliceUnit(
                id = nextUnitId++,
                type = type,
                x = x,
                y = y,
                altitude = alt,
                heading = heading,
                sirenPhase = rng.nextFloat() * 6.28f
            )
        )
    }

    fun buildHudState(): PoliceChaseHudState {
        if (!isActive) return PoliceChaseHudState(bestSurvivalSec = bestSurvivalSec)
        val dots = ArrayList<PoliceRadarDot>(units.size)
        var helis = 0
        var teslas = 0
        for (i in units.indices) {
            val u = units[i]
            dots.add(PoliceRadarDot(u.x, u.y, u.type))
            if (u.type == PoliceUnitType.HELICOPTER) helis++
            if (u.type == PoliceUnitType.FLYING_TESLA) teslas++
        }
        return PoliceChaseHudState(
            active = true,
            wantedStars = wantedStars,
            survivalTimeSec = survivalTimeSec,
            bestSurvivalSec = bestSurvivalSec,
            bustTimerSec = bustTimerSec,
            isPinning = isPinning,
            isBusted = isBusted,
            activePoliceCount = units.size,
            helicopterCount = helis,
            flyingTeslaCount = teslas,
            policeDots = dots
        )
    }
}
