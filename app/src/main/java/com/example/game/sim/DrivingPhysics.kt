package com.example.game.sim

import com.example.data.CarBodyStyle
import com.example.data.CarCustomization
import com.example.data.CarSpec
import com.example.game.StuntHudState
import com.example.game.world.CityWorld
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

data class ControlInputs(
    val throttle: Float = 0f,
    val brake: Float = 0f,
    val steer: Float = 0f,
    val pitchInput: Float = 0f,
    val handbrake: Boolean = false,
    val nitro: Boolean = false,
    val flyThruster: Boolean = false
)

enum class ParticleKind {
    TIRE_SMOKE,
    SPARK,
    NITRO_FLAME,
    RAIN_SPRAY,
    COLD_GAS,
    PLASMA_GAS
}

data class Particle(
    var x: Float,
    var y: Float,
    var alt: Float = 0.25f,
    var vx: Float,
    var vy: Float,
    var vz: Float = 0f,
    var life: Float,
    var maxLife: Float,
    var radius: Float,
    var rotDeg: Float = 0f,
    var rotSpeed: Float = 0f,
    val kind: ParticleKind
)

data class SkidMark(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    var alpha: Float
)

data class StepResult(
    val collisionImpact: Float,
    val distanceMeters: Float
)

/**
 * Arcade-realistic 3D driving & flight physics engine featuring:
 * - Authentic car-class handling, suspension squat/dive/roll, and Garage Stage 0..3 engine tuning
 * - Video-accurate Tesla Roadster SpaceX & Hyperion X-∞ flight physics:
 *   Rear thruster blasts along the 3D nose direction + clean lift boost; mid-air stick executes
 *   smooth 3D barrel rolls (бочка) and front/back flips (сальто); COPV tank refills on ground
 * - Live Aerial Stunt Combo Detector (БОЧКА / ДВОЙНАЯ / ТРОЙНАЯ БОЧКА, САЛЬТО ВПЕРЕД/НАЗАД,
 *   ВОЗДУХ X.Xс • Yм, ИДЕАЛЬНАЯ ПОСАДКА x1.5) awarding Stunt Coins!
 */
class DrivingPhysics {
    var x: Float = 84f
    var y: Float = 64f
    var vx: Float = 0f
    var vy: Float = 0f
    var heading: Float = 0f
    var angularVel: Float = 0f
    var steerVisual: Float = 0f
    var wheelSpinRad: Float = 0f

    // 3D Flight & Suspension State
    var altitudeMeters: Float = 0f
    var verticalVelMps: Float = 0f
    var bodyPitchRad: Float = 0f
    var bodyRollRad: Float = 0f
    var pitchVelRad: Float = 0f
    var rollVelRad: Float = 0f
    var copvGas: Float = 1.0f
    var isCopvRecharging: Boolean = false
    var isFlightThrusterActive: Boolean = false
    var copvEmptyAirNotice: Boolean = false
    private var copvRechargeCooldown: Float = 0f

    // Realism telemetry
    var brakeHeat: Float = 0f
    var backfireFlashSec: Float = 0f
    private var prevGearNum: Int = 1

    var nitro: Float = 1f
    var isNitroActive: Boolean = false
    var isBraking: Boolean = false
    var isReversing: Boolean = false
    var isDrifting: Boolean = false
    var slipRatio: Float = 0f
    var speedMps: Float = 0f
    var speedKmh: Float = 0f
    var rpm: Float = 900f
    var gearLabel: String = "1"
    var currentDriftScore: Int = 0
    var bestDriftScore: Int = 0
    var topSpeedKmh: Int = 0
    var totalDistanceKm: Float = 0f

    // Live Aerial Stunt Combo Detector (matching video!)
    var totalStuntCoins: Int = 1000
    var activeTrickTitle: String = ""
    var activeTrickSub: String = ""
    var lastRewardCoins: Int = 0
    var stuntBannerTimer: Float = 0f
    var stuntComboMult: Int = 1
    private var airTimeSec: Float = 0f
    private var peakAirAltMeters: Float = 0f
    private var accumRollRad: Float = 0f
    private var accumPitchRad: Float = 0f
    private var completedRolls: Int = 0
    private var completedFlips: Int = 0
    private var wasAirborne: Boolean = false

    val particles = ArrayList<Particle>(140)
    val skidMarks = ArrayDeque<SkidMark>(120)

    private var prevRearLx = Float.NaN
    private var prevRearLy = Float.NaN
    private var prevRearRx = Float.NaN
    private var prevRearRy = Float.NaN
    private var particleAccum = 0f
    private var gasParticleAccum = 0f
    private var driftScoreAccum = 0f
    private var driftGraceTimer = 0f

    fun applyTrafficBump(nx: Float, ny: Float, relSpeed: Float) {
        vx += nx * relSpeed * 0.34f
        vy += ny * relSpeed * 0.34f
    }

    fun resetTo(wx: Float, wy: Float, newHeading: Float = 0f) {
        x = wx
        y = wy
        vx = 0f
        vy = 0f
        heading = newHeading
        angularVel = 0f
        steerVisual = 0f
        altitudeMeters = 0f
        verticalVelMps = 0f
        bodyPitchRad = 0f
        bodyRollRad = 0f
        pitchVelRad = 0f
        rollVelRad = 0f
        copvGas = 1f
        isCopvRecharging = false
        isFlightThrusterActive = false
        copvEmptyAirNotice = false
        copvRechargeCooldown = 0f
        brakeHeat = 0f
        backfireFlashSec = 0f
        prevGearNum = 1
        currentDriftScore = 0
        driftScoreAccum = 0f
        airTimeSec = 0f
        peakAirAltMeters = 0f
        accumRollRad = 0f
        accumPitchRad = 0f
        completedRolls = 0
        completedFlips = 0
        wasAirborne = false
        prevRearLx = Float.NaN
        skidMarks.clear()
        particles.clear()
    }

    fun step(
        dt: Float,
        car: CarSpec,
        customization: CarCustomization,
        inputs: ControlInputs,
        world: CityWorld,
        isRain: Boolean
    ): StepResult {
        val clampedDt = dt.coerceIn(0.001f, 0.045f)
        val stageBoost = 1f + customization.engineLevel * 0.11f

        val cosH = cos(heading)
        val sinH = sin(heading)
        val rightX = -sinH
        val rightY = cosH

        var forwardSpeed = vx * cosH + vy * sinH
        var lateralSpeed = vx * rightX + vy * rightY

        val isHyperion = car.hasNoSpeedLimit
        val hasFlight = car.hasFlightThrusters
        val isUnlimitedThrusters = car.hasUnlimitedThrusters
        val isUnlimitedNitro = car.hasUnlimitedNitro

        val rampSample = world.sampleRampAt(x, y)
        val preCol = world.resolveBuildingCollision(x, y, car.widthMeters * 0.45f, altitudeMeters)
        val groundFloor = max(preCol.floorHeight, if (rampSample.onRamp) rampSample.rampHeight else 0f)
        val isAirborne = altitudeMeters > groundFloor + 0.22f

        // Smooth visual steering wheel deflection
        val targetSteer = inputs.steer.coerceIn(-1f, 1f)
        steerVisual += (targetSteer - steerVisual) * min(1f, clampedDt * 12f)

        // Nitrous Oxide / Hyperion Infinite Overdrive
        val wantsNitro = inputs.nitro && (inputs.throttle > 0.05f || forwardSpeed > 3f || isAirborne)
        if (isUnlimitedNitro) {
            nitro = 1f
            isNitroActive = wantsNitro
        } else if (wantsNitro && nitro > 0.04f) {
            isNitroActive = true
            nitro = (nitro - clampedDt * 0.25f).coerceAtLeast(0f)
        } else {
            isNitroActive = false
            val recharge = if (isDrifting) 0.19f else 0.09f
            nitro = (nitro + clampedDt * recharge).coerceAtMost(1f)
        }

        // Tesla Roadster SpaceX COPV Cold-Gas & Hyperion Plasma Thrusters
        isFlightThrusterActive = false
        isCopvRecharging = false
        copvEmptyAirNotice = false

        if (hasFlight) {
            if (isUnlimitedThrusters) {
                copvGas = 1f
                if (inputs.flyThruster) {
                    isFlightThrusterActive = true
                }
            } else {
                val wantsThrust = inputs.flyThruster && copvGas > 0.015f
                if (wantsThrust) {
                    isFlightThrusterActive = true
                    copvGas = (copvGas - clampedDt * car.thrusterDrainPerSec).coerceAtLeast(0f)
                    copvRechargeCooldown = 0.45f
                } else {
                    if (inputs.flyThruster && copvGas <= 0.015f && isAirborne) {
                        copvEmptyAirNotice = true
                    }
                    // Refill COPV via onboard compressor once wheels are back on the ground (just like the video!)
                    if (!isAirborne) {
                        if (copvRechargeCooldown > 0f) {
                            copvRechargeCooldown -= clampedDt
                        }
                        if (copvGas < 0.999f && copvRechargeCooldown <= 0f) {
                            isCopvRecharging = true
                            copvGas = (copvGas + clampedDt * car.thrusterRechargePerSec).coerceAtMost(1f)
                        }
                    } else if (copvGas <= 0.015f) {
                        copvEmptyAirNotice = true
                    }
                }
            }
        } else {
            copvGas = 1f
        }

        // Ground & Airborne Driving Physics
        val onGrass = !isAirborne && groundFloor < 0.1f && world.isInParkGrass(x, y)
        val surfaceGrip = when {
            isAirborne -> 0.02f
            onGrass -> 0.66f
            isRain -> 0.78f
            else -> 1.0f
        }

        val tunedTopKmh = car.topSpeedKmh * (1f + customization.engineLevel * 0.07f)
        val topSpeedMps = if (isHyperion) 1200f else {
            val baseTop = tunedTopKmh / 3.6f
            if (isNitroActive) baseTop * 1.24f else baseTop
        }

        isBraking = false
        isReversing = false

        if (!isAirborne) {
            // 1. Ground Acceleration (Hyperion hits 0-1000 km/h in ~2.0 seconds!)
            if (inputs.throttle > 0.01f) {
                if (isHyperion) {
                    val accel = car.accelerationMps2 * stageBoost * (if (isNitroActive) 1.65f else 1.0f)
                    forwardSpeed += accel * inputs.throttle * clampedDt
                } else {
                    val speedFrac = (forwardSpeed / topSpeedMps).coerceIn(0f, 1.35f)
                    val torqueCurve = (1.12f - speedFrac * 0.56f).coerceIn(0.18f, 1.15f)
                    val nitroMult = if (isNitroActive) car.nitroBoostMultiplier else 1f
                    forwardSpeed += car.accelerationMps2 * stageBoost * torqueCurve * nitroMult * inputs.throttle * clampedDt
                }
            }

            // 2. Braking & Reverse
            if (inputs.brake > 0.01f) {
                if (forwardSpeed > 1.0f) {
                    isBraking = true
                    forwardSpeed -= car.brakingMps2 * inputs.brake * clampedDt
                    if (forwardSpeed < 0f) forwardSpeed = 0f
                } else {
                    isReversing = true
                    forwardSpeed -= car.accelerationMps2 * 0.55f * inputs.brake * clampedDt
                    forwardSpeed = forwardSpeed.coerceAtLeast(-22f)
                }
            }

            // 3. Handbrake Drift
            if (inputs.handbrake) {
                isBraking = true
                forwardSpeed *= (1f - 1.35f * clampedDt).coerceAtLeast(0f)
            }

            // 4. Rolling & Aerodynamic Drag
            if (!isHyperion) {
                val coastDrag = if (inputs.throttle < 0.05f && inputs.brake < 0.05f) 0.42f else 0.08f
                forwardSpeed -= forwardSpeed * coastDrag * clampedDt
                if (forwardSpeed > topSpeedMps && !isFlightThrusterActive) {
                    forwardSpeed += (topSpeedMps - forwardSpeed) * min(1f, clampedDt * 2.5f)
                }
            } else {
                if (inputs.throttle < 0.05f && inputs.brake < 0.05f) {
                    forwardSpeed *= (1f - 0.14f * clampedDt)
                }
            }

            // 5. Crisp Responsive Steering & Drift Physics
            val speedAbs = abs(forwardSpeed)
            val steerAuthority = (speedAbs / 5.5f).coerceIn(0f, 1f) * (1f / (1f + speedAbs * 0.0065f))
            val dirSign = if (forwardSpeed >= -0.3f) 1f else -1f
            val driftTurnBoost = if (inputs.handbrake) 1.55f else 1.0f
            val targetYawRate = targetSteer * car.steeringSpeed * steerAuthority * dirSign * driftTurnBoost
            angularVel += (targetYawRate - angularVel) * min(1f, clampedDt * 13f)
            heading = normalizeAngle(heading + angularVel * clampedDt)

            // Lateral tire grip (tight on clean driving, buttery smooth drift on handbrake)
            val effectiveLatGrip = if (inputs.handbrake) car.driftGrip * 0.24f else car.driftGrip * surfaceGrip
            lateralSpeed *= (1f - min(0.95f, effectiveLatGrip * 7.8f * clampedDt))

            // Recombine velocity in new heading frame
            val nCos = cos(heading)
            val nSin = sin(heading)
            val nRightX = -nSin
            val nRightY = nCos
            vx = nCos * forwardSpeed + nRightX * lateralSpeed
            vy = nSin * forwardSpeed + nRightY * lateralSpeed

            // Smooth ground suspension pitch/roll (squat under accel, dive under brake, lean in corners)
            val targetPitch = when {
                rampSample.onRamp -> atan2(rampSample.slopeRatio, 1f)
                isBraking -> -0.065f
                inputs.throttle > 0.3f -> 0.045f + (if (isNitroActive) 0.035f else 0f)
                else -> 0f
            }
            val targetRoll = (-targetSteer * (speedAbs / 55f).coerceIn(0f, 1f) * 0.11f)
            bodyPitchRad += (targetPitch - bodyPitchRad) * min(1f, clampedDt * 11f)
            bodyRollRad += (targetRoll - bodyRollRad) * min(1f, clampedDt * 11f)
            pitchVelRad = 0f
            rollVelRad = 0f

            // Ramp Launch!
            if (rampSample.onRamp && forwardSpeed > 12f) {
                val align = cosH * rampSample.dirX + sinH * rampSample.dirY
                if (align > 0.35f) {
                    val launchVy = forwardSpeed * rampSample.slopeRatio * 1.18f
                    if (launchVy > verticalVelMps) {
                        verticalVelMps = launchVy
                    }
                }
            }
        } else {
            // === AIRBORNE 3D FLIGHT & STUNT CONTROL (matching the user's video!) ===
            // Smooth, controllable 3D pitch (flips) & roll (barrel rolls) from the floating stick!
            val pitchCmd = inputs.pitchInput.coerceIn(-1f, 1f) // +1 = nose up/backflip, -1 = nose down/frontflip
            val rollCmd = targetSteer // left/right = barrel roll left/right!

            val targetPitchRate = -pitchCmd * 4.4f
            val targetRollRate = rollCmd * 5.2f

            pitchVelRad += (targetPitchRate - pitchVelRad) * min(1f, clampedDt * 7.5f)
            rollVelRad += (targetRollRate - rollVelRad) * min(1f, clampedDt * 8.2f)

            // Slight yaw coupling when rolling so you can bank gracefully through the skyline
            val bankYaw = sin(bodyRollRad) * 1.35f
            heading = normalizeAngle(heading + bankYaw * clampedDt)

            val dPitch = pitchVelRad * clampedDt
            val dRoll = rollVelRad * clampedDt
            bodyPitchRad = normalizeAngle(bodyPitchRad + dPitch)
            bodyRollRad = normalizeAngle(bodyRollRad + dRoll)

            // Gentle auto-leveling only when stick is released and near-level (never fights stunts!)
            if (abs(pitchCmd) < 0.08f && abs(rollCmd) < 0.08f && abs(bodyPitchRad) < 0.6f && abs(bodyRollRad) < 0.6f) {
                bodyPitchRad *= (1f - clampedDt * 1.4f)
                bodyRollRad *= (1f - clampedDt * 1.6f)
            }

            // Track cumulative flips & barrel rolls for Stunt Combo Detector!
            accumRollRad += dRoll
            accumPitchRad += dPitch
            if (abs(accumRollRad) >= 5.1f) {
                completedRolls++
                accumRollRad -= sign(accumRollRad) * 5.1f
                onMidAirTrickAwarded(isRoll = true)
            }
            if (abs(accumPitchRad) >= 5.0f) {
                completedFlips++
                val isForwardFlip = accumPitchRad < 0f
                accumPitchRad -= sign(accumPitchRad) * 5.0f
                onMidAirTrickAwarded(isRoll = false, forwardFlip = isForwardFlip)
            }

            // Mild air drag
            vx *= (1f - 0.06f * clampedDt)
            vy *= (1f - 0.06f * clampedDt)
        }

        // === REALISTIC 3D VECTOR THRUST (Tesla Roadster SpaceX & Hyperion X-∞) ===
        if (isFlightThrusterActive) {
            val cH = cos(heading)
            val sH = sin(heading)
            val cP = cos(bodyPitchRad)
            val sP = sin(bodyPitchRad)

            // Car's true 3D nose direction vector (X, Y-horizontal, Z-vertical)
            val noseX = cH * cP
            val noseY = sH * cP
            val noseUp = sP

            val boostPower = car.thrusterForwardBoostMps2 * stageBoost * (if (isNitroActive) 1.35f else 1.0f)
            // Thrust accelerates along the car's 3D nose vector + clean vertical hover-lift assist!
            vx += noseX * boostPower * clampedDt
            vy += noseY * boostPower * clampedDt

            // From standstill/ground: rocket button gives immediate punchy launch & nose-up lift like the video!
            val liftBase = car.thrusterLiftMps2 * (if (!isAirborne) 1.25f else 0.72f)
            verticalVelMps += (noseUp * boostPower * 0.92f + liftBase) * clampedDt
            if (!isAirborne) {
                bodyPitchRad = (bodyPitchRad + 0.18f).coerceAtMost(0.45f)
            }
        }

        // Realistic crisp gravity (falls swiftly and naturally when thrusters are released!)
        val gravity = 21.5f
        verticalVelMps -= gravity * clampedDt
        altitudeMeters += verticalVelMps * clampedDt

        // Advance world position
        val prevX = x
        val prevY = y
        x += vx * clampedDt
        y += vy * clampedDt

        // Resolve building collisions & roof landings
        val col = world.resolveBuildingCollision(x, y, car.widthMeters * 0.46f, altitudeMeters)
        var impact = 0f
        if (col.hit) {
            x = col.resolvedX
            y = col.resolvedY
            val vn = vx * col.normalX + vy * col.normalY
            if (vn < 0f) {
                impact = (-vn / 30f).coerceIn(0.12f, 1.0f)
                vx -= col.normalX * vn * 1.45f
                vy -= col.normalY * vn * 1.45f
                vx *= 0.72f
                vy *= 0.72f
                spawnSparks(x, y, altitudeMeters + 0.5f, col.normalX, col.normalY)
            }
        }

        val postRamp = world.sampleRampAt(x, y)
        val finalFloor = max(col.floorHeight, if (postRamp.onRamp) postRamp.rampHeight else 0f)

        // Ground / Roof Touchdown + Stunt Landing Grading!
        if (altitudeMeters <= finalFloor) {
            val impactVel = -verticalVelMps
            altitudeMeters = finalFloor
            verticalVelMps = 0f

            if (wasAirborne && airTimeSec > 0.45f) {
                finishAirStuntLanding()
            }
            if (impactVel > 14f) {
                impact = max(impact, (impactVel / 34f).coerceIn(0.15f, 0.85f))
            }
            // Snap upright gracefully on touchdown
            bodyPitchRad *= 0.55f
            bodyRollRad *= 0.55f
            wasAirborne = false
            airTimeSec = 0f
            peakAirAltMeters = 0f
            accumRollRad = 0f
            accumPitchRad = 0f
            completedRolls = 0
            completedFlips = 0
        } else if (altitudeMeters > finalFloor + 0.55f) {
            wasAirborne = true
            airTimeSec += clampedDt
            val heightAbove = altitudeMeters - finalFloor
            if (heightAbove > peakAirAltMeters) peakAirAltMeters = heightAbove
            if (airTimeSec > 0.65f && completedRolls == 0 && completedFlips == 0) {
                activeTrickTitle = if (isFlightThrusterActive) "РЕАКТИВНЫЙ ПОЛЁТ" else "ПРЫЖОК В ВОЗДУХЕ"
                activeTrickSub = String.format("Воздух %.1fс • %d м", airTimeSec, peakAirAltMeters.toInt())
                stuntBannerTimer = 1.6f
            }
        }

        if (stuntBannerTimer > 0f) {
            stuntBannerTimer = (stuntBannerTimer - clampedDt).coerceAtLeast(0f)
        }

        // Update speed, RPM, gears, odometer, drift score & particles
        val distMeters = hypot(x - prevX, y - prevY)
        totalDistanceKm += distMeters / 1000f
        speedMps = hypot(vx, vy)
        speedKmh = speedMps * 3.6f
        if (speedKmh.toInt() > topSpeedKmh) topSpeedKmh = speedKmh.toInt()
        wheelSpinRad += (if (isAirborne) speedMps * 0.45f else speedMps) * clampedDt * 2.6f

        // Brake heat & backfire pop on upshifts
        brakeHeat = if (isBraking && speedKmh > 45f) {
            (brakeHeat + clampedDt * 1.4f).coerceAtMost(1f)
        } else {
            (brakeHeat - clampedDt * 0.55f).coerceAtLeast(0f)
        }
        if (backfireFlashSec > 0f) backfireFlashSec = (backfireFlashSec - clampedDt).coerceAtLeast(0f)

        val gearNum = when {
            isReversing -> 0
            speedKmh < 55f -> 1
            speedKmh < 110f -> 2
            speedKmh < 175f -> 3
            speedKmh < 245f -> 4
            speedKmh < 325f -> 5
            speedKmh < 430f -> 6
            else -> 7
        }
        if (gearNum > prevGearNum && prevGearNum >= 1 && speedKmh > 50f) {
            backfireFlashSec = 0.14f
        }
        prevGearNum = gearNum
        gearLabel = if (gearNum == 0) "R" else gearNum.toString()

        val gearBand = when (gearNum) {
            0 -> (speedKmh / 45f)
            1 -> (speedKmh / 55f)
            2 -> ((speedKmh - 40f) / 70f)
            3 -> ((speedKmh - 95f) / 80f)
            4 -> ((speedKmh - 160f) / 85f)
            5 -> ((speedKmh - 230f) / 95f)
            6 -> ((speedKmh - 310f) / 120f)
            else -> ((speedKmh - 410f) / 260f)
        }.coerceIn(0f, 1f)
        rpm = 950f + gearBand * 7200f + (if (isNitroActive || isFlightThrusterActive) 900f else 0f)

        // Drift detection & skid marks
        val latSpeedAbs = abs(-vx * sin(heading) + vy * cos(heading))
        slipRatio = if (!isAirborne && speedMps > 5f) (latSpeedAbs / (speedMps + 1f)).coerceIn(0f, 1f) else 0f
        isDrifting = !isAirborne && speedKmh > 26f && (slipRatio > 0.24f || inputs.handbrake)

        if (isDrifting) {
            driftGraceTimer = 0.9f
            driftScoreAccum += speedKmh * slipRatio * clampedDt * 1.45f
            currentDriftScore = driftScoreAccum.toInt()
            if (currentDriftScore > bestDriftScore) bestDriftScore = currentDriftScore
            addRearSkidMarks(car)
        } else {
            prevRearLx = Float.NaN
            if (driftGraceTimer > 0f) {
                driftGraceTimer -= clampedDt
            } else if (currentDriftScore > 0) {
                totalStuntCoins += (currentDriftScore / 25).coerceAtLeast(0)
                currentDriftScore = 0
                driftScoreAccum = 0f
            }
        }

        // Emit lingering volumetric smoke, cryo cold-gas & plasma vapor clouds!
        emitParticles(clampedDt, car, isRain, isAirborne)
        updateParticlesAndSkids(clampedDt)

        return StepResult(collisionImpact = impact, distanceMeters = distMeters)
    }

    private fun onMidAirTrickAwarded(isRoll: Boolean, forwardFlip: Boolean = true) {
        val reward = if (isRoll) 20 * completedRolls else 25 * completedFlips
        lastRewardCoins = reward
        totalStuntCoins += reward
        stuntComboMult = (completedRolls + completedFlips).coerceAtLeast(1)
        activeTrickTitle = when {
            isRoll && completedRolls >= 3 -> "ТРОЙНАЯ БОЧКА! +$reward"
            isRoll && completedRolls == 2 -> "ДВОЙНАЯ БОЧКА! +$reward"
            isRoll -> "БОЧКА! +$reward"
            completedFlips >= 2 -> "ДВОЙНОЕ САЛЬТО! +$reward"
            forwardFlip -> "САЛЬТО ВПЕРЕД! +$reward"
            else -> "САЛЬТО НАЗАД! +$reward"
        }
        activeTrickSub = String.format("Воздух %.1fс • %d м • x%d", airTimeSec, peakAirAltMeters.toInt(), stuntComboMult)
        stuntBannerTimer = 2.6f
    }

    private fun finishAirStuntLanding() {
        val uprightError = abs(bodyPitchRad) + abs(bodyRollRad)
        val isPerfect = uprightError < 0.72f
        val baseCoins = (airTimeSec * 8f + peakAirAltMeters * 0.7f + (completedRolls + completedFlips) * 18f).toInt()
        if (baseCoins >= 4) {
            val finalCoins = if (isPerfect) (baseCoins * 1.5f).toInt() else baseCoins
            lastRewardCoins = finalCoins
            totalStuntCoins += finalCoins
            activeTrickTitle = if (isPerfect) "ИДЕАЛЬНАЯ ПОСАДКА x1.5! +$finalCoins" else "ПРИЗЕМЛЕНИЕ! +$finalCoins"
            activeTrickSub = String.format("Воздух %.1fс • Высота %d м", airTimeSec, peakAirAltMeters.toInt())
            stuntBannerTimer = 2.8f
        }
    }

    fun buildStuntHudState(): StuntHudState {
        return StuntHudState(
            activeTrickTitle = activeTrickTitle,
            activeTrickSub = activeTrickSub,
            comboMultiplier = stuntComboMult,
            totalCoins = totalStuntCoins,
            lastRewardCoins = lastRewardCoins,
            bannerAlpha = (stuntBannerTimer / 0.6f).coerceIn(0f, 1f),
            copvEmptyAirNotice = copvEmptyAirNotice
        )
    }

    private fun addRearSkidMarks(car: CarSpec) {
        val c = cos(heading); val s = sin(heading)
        val rx = -car.lengthMeters * 0.34f
        val rz = car.widthMeters * 0.42f
        val lx = x + c * rx - s * (-rz)
        val ly = y + s * rx + c * (-rz)
        val rrx = x + c * rx - s * rz
        val rry = y + s * rx + c * rz

        if (!prevRearLx.isNaN()) {
            if (skidMarks.size >= 110) {
                skidMarks.removeFirst()
                skidMarks.removeFirst()
            }
            skidMarks.addLast(SkidMark(prevRearLx, prevRearLy, lx, ly, 0.78f))
            skidMarks.addLast(SkidMark(prevRearRx, prevRearRy, rrx, rry, 0.78f))
        }
        prevRearLx = lx; prevRearLy = ly
        prevRearRx = rrx; prevRearRy = rry
    }

    private fun emitParticles(dt: Float, car: CarSpec, isRain: Boolean, isAirborne: Boolean) {
        val c = cos(heading); val s = sin(heading)
        val cP = cos(bodyPitchRad); val sP = sin(bodyPitchRad)

        // Lingering dense cryo-gas / plasma clouds from Tesla & Hyperion thrusters!
        if (isFlightThrusterActive) {
            gasParticleAccum += dt * 34f
            val kind = if (car.bodyStyle == CarBodyStyle.HYPERION_UNLIMITED) ParticleKind.PLASMA_GAS else ParticleKind.COLD_GAS
            while (gasParticleAccum >= 1f) {
                gasParticleAccum -= 1f
                if (particles.size < 135) {
                    val rearX = x - c * cP * 2.55f
                    val rearY = y - s * cP * 2.55f
                    val rearAlt = (altitudeMeters + 0.52f - sP * 2.3f).coerceAtLeast(0.18f)
                    val spread = (Random.nextFloat() - 0.5f) * 1.1f
                    particles.add(
                        Particle(
                            x = rearX - s * spread * 0.45f,
                            y = rearY + c * spread * 0.45f,
                            alt = rearAlt,
                            vx = vx * 0.14f - c * cP * 8.5f + (Random.nextFloat() - 0.5f) * 1.4f,
                            vy = vy * 0.14f - s * cP * 8.5f + (Random.nextFloat() - 0.5f) * 1.4f,
                            vz = -sP * 6.0f + (Random.nextFloat() - 0.5f) * 0.9f,
                            life = 3.2f,
                            maxLife = 3.2f,
                            radius = 0.65f + Random.nextFloat() * 0.35f,
                            rotDeg = Random.nextFloat() * 360f,
                            rotSpeed = (Random.nextFloat() - 0.5f) * 55f,
                            kind = kind
                        )
                    )
                }
            }
        }

        // Tire smoke & rain spray
        if (!isAirborne && (isDrifting || (isRain && speedKmh > 55f))) {
            particleAccum += dt * (if (isDrifting) 22f else 12f)
            while (particleAccum >= 1f) {
                particleAccum -= 1f
                if (particles.size < 135) {
                    val side = if (Random.nextBoolean()) 1f else -1f
                    val px = x - c * 1.5f - s * (side * 0.9f)
                    val py = y - s * 1.5f + c * (side * 0.9f)
                    val kind = if (isRain && !isDrifting) ParticleKind.RAIN_SPRAY else ParticleKind.TIRE_SMOKE
                    particles.add(
                        Particle(
                            x = px,
                            y = py,
                            alt = altitudeMeters + 0.22f,
                            vx = vx * 0.12f + (Random.nextFloat() - 0.5f) * 1.2f,
                            vy = vy * 0.12f + (Random.nextFloat() - 0.5f) * 1.2f,
                            vz = 0.6f + Random.nextFloat() * 0.5f,
                            life = if (kind == ParticleKind.TIRE_SMOKE) 1.5f else 0.7f,
                            maxLife = if (kind == ParticleKind.TIRE_SMOKE) 1.5f else 0.7f,
                            radius = 0.55f + Random.nextFloat() * 0.30f,
                            rotDeg = Random.nextFloat() * 360f,
                            rotSpeed = (Random.nextFloat() - 0.5f) * 70f,
                            kind = kind
                        )
                    )
                }
            }
        }
    }

    private fun spawnSparks(wx: Float, wy: Float, alt: Float, nx: Float, ny: Float) {
        for (i in 0 until 8) {
            if (particles.size >= 135) break
            particles.add(
                Particle(
                    x = wx,
                    y = wy,
                    alt = alt,
                    vx = nx * (4f + Random.nextFloat() * 7f) + (Random.nextFloat() - 0.5f) * 6f,
                    vy = ny * (4f + Random.nextFloat() * 7f) + (Random.nextFloat() - 0.5f) * 6f,
                    vz = 2f + Random.nextFloat() * 4f,
                    life = 0.45f,
                    maxLife = 0.45f,
                    radius = 0.24f,
                    kind = ParticleKind.SPARK
                )
            )
        }
    }

    private fun updateParticlesAndSkids(dt: Float) {
        var i = particles.size - 1
        while (i >= 0) {
            val pt = particles[i]
            pt.life -= dt
            if (pt.life <= 0f) {
                particles.removeAt(i)
            } else {
                pt.x += pt.vx * dt
                pt.y += pt.vy * dt
                pt.alt = (pt.alt + pt.vz * dt).coerceAtLeast(0.12f)
                pt.vx *= (1f - 1.4f * dt).coerceAtLeast(0f)
                pt.vy *= (1f - 1.4f * dt).coerceAtLeast(0f)
                pt.rotDeg += pt.rotSpeed * dt
                if (pt.kind == ParticleKind.COLD_GAS || pt.kind == ParticleKind.PLASMA_GAS || pt.kind == ParticleKind.TIRE_SMOKE) {
                    pt.radius += dt * 0.72f
                }
            }
            i--
        }
        val iter = skidMarks.iterator()
        while (iter.hasNext()) {
            val m = iter.next()
            m.alpha -= dt * 0.055f
            if (m.alpha <= 0.02f) iter.remove()
        }
    }

    private fun normalizeAngle(rad: Float): Float {
        var a = rad
        val twoPi = (2.0 * PI).toFloat()
        while (a > PI) a -= twoPi
        while (a < -PI) a += twoPi
        return a
    }
}
