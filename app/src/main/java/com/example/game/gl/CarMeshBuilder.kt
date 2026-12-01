package com.example.game.gl

import com.example.data.CarBodyStyle
import com.example.game.sim.TrafficVehicleType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class WheelMount(
    val x: Float,
    val y: Float,
    val z: Float,
    val radius: Float,
    val width: Float,
    val isFront: Boolean
)

/**
 * High-realism multi-material sculpted 3D car model with smooth-normal clearcoat paintwork,
 * curved reflective glass canopy, matte carbon aero/trim/interior, polished chrome/titanium parts,
 * glowing LED headlights/taillights/reverse lamps, and optional illuminated cyber/plasma accents.
 */
data class DetailedCarModel(
    val bodyMesh: GlMesh,
    val glassMesh: GlMesh,
    val trimMesh: GlMesh,
    val chromeMesh: GlMesh,
    val headlightMesh: GlMesh,
    val taillightMesh: GlMesh,
    val reverseLightMesh: GlMesh,
    val accentNeonMesh: GlMesh? = null,
    val wheels: List<WheelMount>,
    val exhaustX: Float,
    val exhaustZ: Float,
    val headlightX: Float,
    val headlightZ: Float,
    val deckY: Float = 0.86f,
    val rearDeckX: Float = -2.14f,
    val roofY: Float = 1.32f
)

data class DetailedWheelMeshes(
    val tireMesh: GlMesh,
    val rimMesh: GlMesh,
    val hubMesh: GlMesh,
    val neonSpokesMesh: GlMesh
)

data class CustomAttachmentMesh(
    val solidMesh: GlMesh,
    val neonMesh: GlMesh? = null
)

data class AttachmentPartMesh(
    val primaryMesh: GlMesh,
    val neonMesh: GlMesh? = null
)

data class GarageAttachmentMeshes(
    val spoilers: Map<com.example.data.SpoilerStyle, AttachmentPartMesh>,
    val bodykits: Map<com.example.data.BodykitStyle, AttachmentPartMesh>
)

/**
 * Procedurally sculpts realistic, smooth-shaded 3D automotive models for all 11 playable vehicles
 * plus modular 3D Garage spoilers, widebody aero kits, SpaceX rocket kits, and glowing neon rims.
 */
object CarMeshBuilder {

    fun buildWheelMeshes(): DetailedWheelMeshes {
        // Optimized smooth 18-segment performance tire (great look at 60 FPS!)
        val tire = MeshBuilder(3072).apply {
            addCylinderZ(0f, 0f, 0f, radius = 1.0f, widthZ = 0.88f, segments = 18)
            addCylinderZ(0f, 0f, 0f, radius = 0.94f, widthZ = 1.00f, segments = 18)
        }.build()

        // Concave 8-spoke forged alloy rim
        val rim = MeshBuilder(3072).apply {
            addCylinderZ(0f, 0f, 0f, radius = 0.72f, widthZ = 1.03f, segments = 16)
            addCylinderZ(0f, 0f, 0f, radius = 0.24f, widthZ = 1.06f, segments = 12)
            for (s in 0 until 8) {
                val a = (s * 2.0 * PI / 8.0).toFloat()
                val c = cos(a); val sn = sin(a)
                val sx = c * 0.37f
                val sy = sn * 0.37f
                val px = -sn * 0.048f
                val py = c * 0.048f
                for (zFace in floatArrayOf(0.54f, -0.54f)) {
                    val zCenter = if (zFace > 0f) 0.49f else -0.49f
                    if (zFace > 0f) {
                        addQuad(
                            -px, -py, zCenter, 0f, 0f,
                            sx * 1.94f - px, sy * 1.94f - py, zFace, 1f, 0f,
                            sx * 1.94f + px, sy * 1.94f + py, zFace, 1f, 1f,
                            px, py, zCenter, 0f, 1f
                        )
                    } else {
                        addQuad(
                            px, py, zCenter, 0f, 1f,
                            sx * 1.94f + px, sy * 1.94f + py, zFace, 1f, 1f,
                            sx * 1.94f - px, sy * 1.94f - py, zFace, 1f, 0f,
                            -px, -py, zCenter, 0f, 0f
                        )
                    }
                }
            }
        }.build()

        // Crisp glowing star-spoke neon rim overlay (matches the neon-cyan Tesla Roadster rims in user's screenshot!)
        val neonSpokes = MeshBuilder(2048).apply {
            for (s in 0 until 6) {
                val a = (s * 2.0 * PI / 6.0).toFloat()
                val c = cos(a); val sn = sin(a)
                val sx = c * 0.38f; val sy = sn * 0.38f
                val px = -sn * 0.038f; val py = c * 0.038f
                for (zFace in floatArrayOf(0.56f, -0.56f)) {
                    if (zFace > 0f) {
                        addQuad(
                            -px, -py, zFace, 0f, 0f,
                            sx * 1.92f - px, sy * 1.92f - py, zFace, 1f, 0f,
                            sx * 1.92f + px, sy * 1.92f + py, zFace, 1f, 1f,
                            px, py, zFace, 0f, 1f
                        )
                    } else {
                        addQuad(
                            px, py, zFace, 0f, 1f,
                            sx * 1.92f + px, sy * 1.92f + py, zFace, 1f, 1f,
                            sx * 1.92f - px, sy * 1.92f - py, zFace, 1f, 0f,
                            -px, -py, zFace, 0f, 0f
                        )
                    }
                }
            }
        }.build()

        // Brake rotor & caliper
        val hub = MeshBuilder(1024).apply {
            addCylinderZ(0f, 0f, 0f, radius = 0.60f, widthZ = 0.74f, segments = 12)
            addBox(-0.34f, 0.22f, 0f, 0.25f, 0.36f, 0.88f)
        }.build()

        return DetailedWheelMeshes(tire, rim, hub, neonSpokes)
    }

    fun buildGarageAttachments(): GarageAttachmentMeshes {
        val spoilers = HashMap<com.example.data.SpoilerStyle, AttachmentPartMesh>()
        spoilers[com.example.data.SpoilerStyle.STREET_LIP] = AttachmentPartMesh(
            primaryMesh = MeshBuilder(512).apply {
                addAirfoilWing(-2.22f, 0.94f, 1.88f, chordX = 0.22f, thickness = 0.035f, pitchUp = 0.05f)
            }.build()
        )
        spoilers[com.example.data.SpoilerStyle.GT_CARBON] = AttachmentPartMesh(
            primaryMesh = MeshBuilder(1024).apply {
                addBox(-2.14f, 1.06f, -0.52f, 0.16f, 0.38f, 0.05f)
                addBox(-2.14f, 1.06f, 0.52f, 0.16f, 0.38f, 0.05f)
                addAirfoilWing(-2.20f, 1.24f, 2.16f, chordX = 0.36f, thickness = 0.045f, pitchUp = 0.08f)
                addBox(-2.20f, 1.25f, -1.08f, 0.42f, 0.26f, 0.04f)
                addBox(-2.20f, 1.25f, 1.08f, 0.42f, 0.26f, 0.04f)
            }.build()
        )
        spoilers[com.example.data.SpoilerStyle.CYBER_NEON_WING] = AttachmentPartMesh(
            primaryMesh = MeshBuilder(1024).apply {
                addBox(-2.10f, 1.08f, -0.58f, 0.16f, 0.42f, 0.05f)
                addBox(-2.10f, 1.08f, 0.58f, 0.16f, 0.42f, 0.05f)
                addAirfoilWing(-2.18f, 1.28f, 2.26f, chordX = 0.36f, thickness = 0.04f, pitchUp = 0.07f)
                addBox(-2.18f, 1.28f, -1.14f, 0.44f, 0.32f, 0.045f)
                addBox(-2.18f, 1.28f, 1.14f, 0.44f, 0.32f, 0.045f)
            }.build(),
            neonMesh = MeshBuilder(512).apply {
                addBox(-2.36f, 1.33f, 0f, 0.05f, 0.05f, 2.26f)
                addBox(-2.18f, 1.14f, -1.15f, 0.42f, 0.04f, 0.055f)
                addBox(-2.18f, 1.14f, 1.15f, 0.42f, 0.04f, 0.055f)
            }.build()
        )
        spoilers[com.example.data.SpoilerStyle.DRAG_WING] = AttachmentPartMesh(
            primaryMesh = MeshBuilder(1024).apply {
                addBox(-2.18f, 1.18f, -0.66f, 0.20f, 0.62f, 0.055f)
                addBox(-2.18f, 1.18f, 0.66f, 0.20f, 0.62f, 0.055f)
                addAirfoilWing(-2.26f, 1.48f, 2.42f, chordX = 0.46f, thickness = 0.05f, pitchUp = 0.10f)
                addBox(-2.26f, 1.49f, -1.22f, 0.54f, 0.38f, 0.045f)
                addBox(-2.26f, 1.49f, 1.22f, 0.54f, 0.38f, 0.045f)
            }.build(),
            neonMesh = MeshBuilder(256).apply {
                addBox(-2.48f, 1.54f, 0f, 0.05f, 0.045f, 2.40f)
            }.build()
        )

        val bodykits = HashMap<com.example.data.BodykitStyle, AttachmentPartMesh>()
        bodykits[com.example.data.BodykitStyle.STREET_AERO] = AttachmentPartMesh(
            primaryMesh = MeshBuilder(1024).apply {
                addBox(2.42f, 0.19f, 0f, 0.38f, 0.06f, 2.26f)
                for (s in floatArrayOf(-1f, 1f)) {
                    addBox(0f, 0.19f, s * 1.12f, 3.0f, 0.08f, 0.20f)
                    addBox(2.22f, 0.34f, s * 1.08f, 0.32f, 0.05f, 0.16f)
                }
                addBox(-2.40f, 0.24f, 0f, 0.26f, 0.22f, 2.08f)
            }.build()
        )
        bodykits[com.example.data.BodykitStyle.WIDEBODY] = AttachmentPartMesh(
            primaryMesh = MeshBuilder(1536).apply {
                addBox(2.48f, 0.18f, 0f, 0.48f, 0.06f, 2.44f)
                for (s in floatArrayOf(-1f, 1f)) {
                    addBox(0f, 0.20f, s * 1.22f, 3.3f, 0.12f, 0.26f)
                    addBox(1.44f, 0.54f, s * 1.18f, 1.08f, 0.42f, 0.18f)
                    addBox(-1.42f, 0.56f, s * 1.20f, 1.14f, 0.46f, 0.20f)
                    addBox(2.30f, 0.36f, s * 1.18f, 0.36f, 0.05f, 0.20f)
                }
                addBox(-2.46f, 0.24f, 0f, 0.32f, 0.26f, 2.30f)
            }.build(),
            neonMesh = MeshBuilder(512).apply {
                for (s in floatArrayOf(-1f, 1f)) {
                    addBox(0f, 0.25f, s * 1.34f, 2.9f, 0.035f, 0.035f)
                }
            }.build()
        )
        bodykits[com.example.data.BodykitStyle.SPACEX_ROCKET] = AttachmentPartMesh(
            primaryMesh = MeshBuilder(1536).apply {
                addBox(2.44f, 0.19f, 0f, 0.42f, 0.06f, 2.30f)
                for (s in floatArrayOf(-1f, 1f)) {
                    addTaperedCylinderX(-2.30f, -1.10f, 0.46f, s * 1.14f, 0.16f, 0.12f, segments = 10)
                    addBox(0f, 0.20f, s * 1.14f, 3.1f, 0.09f, 0.18f)
                }
                addBox(-2.44f, 0.40f, 0f, 0.24f, 0.36f, 2.02f)
            }.build(),
            neonMesh = MeshBuilder(1024).apply {
                for (tz in floatArrayOf(-0.82f, -0.58f, -0.26f, 0.26f, 0.58f, 0.82f)) {
                    addTaperedCylinderX(-2.58f, -2.42f, 0.44f, tz, 0.095f, 0.07f, segments = 8)
                }
                for (tz in floatArrayOf(-0.70f, 0.70f)) {
                    addTaperedCylinderX(-2.58f, -2.42f, 0.28f, tz, 0.09f, 0.065f, segments = 8)
                }
            }.build()
        )
        return GarageAttachmentMeshes(spoilers, bodykits)
    }

    /**
     * Modular Garage Spoilers centered around (0, 0, 0) so City3DRenderer mounts them flush
     * at (model.rearDeckX, model.deckY, 0f) for every car style.
     */
    fun buildCustomSpoilerMesh(style: com.example.data.SpoilerStyle): CustomAttachmentMesh? {
        return when (style) {
            com.example.data.SpoilerStyle.STOCK -> null
            com.example.data.SpoilerStyle.STREET_LIP -> CustomAttachmentMesh(
                solidMesh = MeshBuilder(512).apply {
                    addAirfoilWing(-0.08f, 0.04f, 1.88f, chordX = 0.24f, thickness = 0.036f, pitchUp = 0.06f)
                }.build()
            )
            com.example.data.SpoilerStyle.GT_CARBON -> CustomAttachmentMesh(
                solidMesh = MeshBuilder(1024).apply {
                    addBox(0f, 0.16f, -0.52f, 0.16f, 0.36f, 0.05f)
                    addBox(0f, 0.16f, 0.52f, 0.16f, 0.36f, 0.05f)
                    addAirfoilWing(-0.06f, 0.34f, 2.16f, chordX = 0.36f, thickness = 0.045f, pitchUp = 0.08f)
                    addBox(-0.06f, 0.35f, -1.08f, 0.42f, 0.26f, 0.04f)
                    addBox(-0.06f, 0.35f, 1.08f, 0.42f, 0.26f, 0.04f)
                }.build()
            )
            com.example.data.SpoilerStyle.CYBER_NEON_WING -> CustomAttachmentMesh(
                solidMesh = MeshBuilder(1024).apply {
                    addBox(0.02f, 0.19f, -0.58f, 0.16f, 0.42f, 0.05f)
                    addBox(0.02f, 0.19f, 0.58f, 0.16f, 0.42f, 0.05f)
                    addAirfoilWing(-0.06f, 0.39f, 2.26f, chordX = 0.36f, thickness = 0.042f, pitchUp = 0.07f)
                    addAirfoilWing(-0.01f, 0.23f, 2.02f, chordX = 0.22f, thickness = 0.032f, pitchUp = 0.05f)
                    addBox(-0.06f, 0.36f, -1.14f, 0.44f, 0.34f, 0.045f)
                    addBox(-0.06f, 0.36f, 1.14f, 0.44f, 0.34f, 0.045f)
                }.build(),
                neonMesh = MeshBuilder(512).apply {
                    addBox(-0.24f, 0.44f, 0f, 0.055f, 0.055f, 2.28f)
                    addBox(-0.06f, 0.22f, -1.15f, 0.44f, 0.045f, 0.055f)
                    addBox(-0.06f, 0.22f, 1.15f, 0.44f, 0.045f, 0.055f)
                }.build()
            )
            com.example.data.SpoilerStyle.DRAG_WING -> CustomAttachmentMesh(
                solidMesh = MeshBuilder(1024).apply {
                    addBox(-0.02f, 0.28f, -0.66f, 0.20f, 0.60f, 0.055f)
                    addBox(-0.02f, 0.28f, 0.66f, 0.20f, 0.60f, 0.055f)
                    addAirfoilWing(-0.10f, 0.58f, 2.42f, chordX = 0.46f, thickness = 0.05f, pitchUp = 0.10f)
                    addBox(-0.10f, 0.59f, -1.22f, 0.54f, 0.38f, 0.045f)
                    addBox(-0.10f, 0.59f, 1.22f, 0.54f, 0.38f, 0.045f)
                }.build(),
                neonMesh = MeshBuilder(256).apply {
                    addBox(-0.32f, 0.64f, 0f, 0.05f, 0.045f, 2.40f)
                }.build()
            )
        }
    }

    /**
     * Modular Garage Bodykits (Street Aero, Widebody Overfenders, SpaceX 8-Port Rocket Kit).
     */
    fun buildCustomBodykitMesh(style: com.example.data.BodykitStyle): CustomAttachmentMesh? {
        return when (style) {
            com.example.data.BodykitStyle.STOCK -> null
            com.example.data.BodykitStyle.STREET_AERO -> CustomAttachmentMesh(
                solidMesh = MeshBuilder(1024).apply {
                    addBox(2.42f, 0.19f, 0f, 0.38f, 0.06f, 2.26f)
                    for (s in floatArrayOf(-1f, 1f)) {
                        addBox(0f, 0.19f, s * 1.12f, 3.0f, 0.08f, 0.20f)
                        addBox(2.22f, 0.34f, s * 1.08f, 0.32f, 0.05f, 0.16f)
                    }
                    addBox(-2.40f, 0.24f, 0f, 0.26f, 0.22f, 2.08f)
                }.build()
            )
            com.example.data.BodykitStyle.WIDEBODY -> CustomAttachmentMesh(
                solidMesh = MeshBuilder(1536).apply {
                    addBox(2.48f, 0.18f, 0f, 0.48f, 0.06f, 2.44f)
                    for (s in floatArrayOf(-1f, 1f)) {
                        addBox(0f, 0.20f, s * 1.22f, 3.3f, 0.12f, 0.26f)
                        addBox(1.44f, 0.54f, s * 1.18f, 1.08f, 0.42f, 0.18f)
                        addBox(-1.42f, 0.56f, s * 1.20f, 1.14f, 0.46f, 0.20f)
                        addBox(2.30f, 0.36f, s * 1.18f, 0.36f, 0.05f, 0.20f)
                    }
                    addBox(-2.46f, 0.24f, 0f, 0.32f, 0.26f, 2.30f)
                }.build(),
                neonMesh = MeshBuilder(512).apply {
                    for (s in floatArrayOf(-1f, 1f)) {
                        addBox(0f, 0.25f, s * 1.34f, 2.9f, 0.035f, 0.035f)
                    }
                }.build()
            )
            com.example.data.BodykitStyle.SPACEX_ROCKET -> CustomAttachmentMesh(
                solidMesh = MeshBuilder(1536).apply {
                    addBox(2.44f, 0.19f, 0f, 0.42f, 0.06f, 2.30f)
                    for (s in floatArrayOf(-1f, 1f)) {
                        addTaperedCylinderX(-2.30f, -1.10f, 0.46f, s * 1.14f, 0.16f, 0.12f, segments = 10)
                        addBox(0f, 0.20f, s * 1.14f, 3.1f, 0.09f, 0.18f)
                    }
                    addBox(-2.44f, 0.40f, 0f, 0.24f, 0.36f, 2.02f)
                }.build(),
                neonMesh = MeshBuilder(1024).apply {
                    for (tz in floatArrayOf(-0.82f, -0.58f, -0.26f, 0.26f, 0.58f, 0.82f)) {
                        addTaperedCylinderX(-2.58f, -2.42f, 0.44f, tz, 0.095f, 0.07f, segments = 8)
                    }
                    for (tz in floatArrayOf(-0.70f, 0.70f)) {
                        addTaperedCylinderX(-2.58f, -2.42f, 0.28f, tz, 0.09f, 0.065f, segments = 8)
                    }
                }.build()
            )
        }
    }

    /**
     * Flashing Red/Blue Roof Lightbar pair for Police Sedans, SUVs, Supercars & Flying Police Teslas.
     */
    fun buildPoliceLightbarMesh(): Pair<GlMesh, GlMesh> {
        val red = MeshBuilder(256).apply {
            addBox(0f, 0.09f, -0.34f, 0.24f, 0.13f, 0.58f)
            addBox(0f, 0.02f, -0.34f, 0.16f, 0.05f, 0.46f)
        }.build()
        val blue = MeshBuilder(256).apply {
            addBox(0f, 0.09f, 0.34f, 0.24f, 0.13f, 0.58f)
            addBox(0f, 0.02f, 0.34f, 0.16f, 0.05f, 0.46f)
        }.build()
        return red to blue
    }

    fun buildPlayerCarModel(style: CarBodyStyle): DetailedCarModel {
        val body = MeshBuilder(8192)
        val glass = MeshBuilder(3072)
        val trim = MeshBuilder(6144)
        val chrome = MeshBuilder(4096)
        val headlights = MeshBuilder(1024)
        val taillights = MeshBuilder(1024)
        val reverseLights = MeshBuilder(512)
        val accentNeon = MeshBuilder(2048)

        val (wheelR, wheelW, frontX, rearX, trackZ) = when (style) {
            CarBodyStyle.SUPERCAR -> listOf(0.38f, 0.34f, 1.46f, -1.42f, 1.00f)
            CarBodyStyle.LUXURY_SUV -> listOf(0.46f, 0.36f, 1.56f, -1.52f, 1.04f)
            CarBodyStyle.EXECUTIVE_SEDAN -> listOf(0.37f, 0.29f, 1.50f, -1.48f, 0.96f)
            CarBodyStyle.CYBER_EV -> listOf(0.39f, 0.31f, 1.48f, -1.46f, 0.98f)
            CarBodyStyle.SPORT_COUPE -> listOf(0.38f, 0.31f, 1.42f, -1.38f, 0.95f)
            CarBodyStyle.TESLA_ROADSTER_SPACEX -> listOf(0.38f, 0.34f, 1.44f, -1.42f, 0.97f)
            CarBodyStyle.HYPERION_UNLIMITED -> listOf(0.39f, 0.37f, 1.54f, -1.48f, 1.04f)
            CarBodyStyle.HYPER_TRACK -> listOf(0.39f, 0.36f, 1.50f, -1.46f, 1.02f)
            CarBodyStyle.TRACK_PROTOTYPE -> listOf(0.38f, 0.36f, 1.46f, -1.42f, 1.03f)
            CarBodyStyle.DRIFT_TUNER -> listOf(0.37f, 0.32f, 1.38f, -1.34f, 0.97f)
            CarBodyStyle.CYBER_TRUCK -> listOf(0.48f, 0.38f, 1.72f, -1.64f, 1.08f)
        }

        addCockpitAndWheelWells(
            trim = trim,
            chrome = chrome,
            frontX = frontX,
            rearX = rearX,
            trackZ = trackZ,
            wheelR = wheelR,
            seatY = when (style) {
                CarBodyStyle.LUXURY_SUV, CarBodyStyle.CYBER_TRUCK -> 0.78f
                CarBodyStyle.HYPERION_UNLIMITED, CarBodyStyle.TRACK_PROTOTYPE -> 0.44f
                else -> 0.50f
            }
        )

        var hasAccentNeon = false
        when (style) {
            CarBodyStyle.SPORT_COUPE -> buildSmoothSportCoupe(
                body, glass, trim, chrome, headlights, taillights, reverseLights,
                len = 4.68f, wid = 2.04f, frontX = frontX, rearX = rearX, wheelR = wheelR, trackZ = trackZ
            )
            CarBodyStyle.SUPERCAR -> buildSmoothSupercar(
                body, glass, trim, chrome, headlights, taillights, reverseLights,
                len = 4.80f, wid = 2.18f, frontX = frontX, rearX = rearX, wheelR = wheelR, trackZ = trackZ
            )
            CarBodyStyle.EXECUTIVE_SEDAN -> buildSmoothSedan(
                body, glass, trim, chrome, headlights, taillights, reverseLights,
                len = 4.96f, wid = 2.08f, frontX = frontX, rearX = rearX, wheelR = wheelR, trackZ = trackZ
            )
            CarBodyStyle.LUXURY_SUV -> buildSmoothSuv(
                body, glass, trim, chrome, headlights, taillights, reverseLights,
                len = 5.06f, wid = 2.24f, frontX = frontX, rearX = rearX, wheelR = wheelR, trackZ = trackZ
            )
            CarBodyStyle.CYBER_EV -> {
                hasAccentNeon = true
                buildSmoothCyberEv(
                    body, glass, trim, chrome, headlights, taillights, reverseLights, accentNeon,
                    len = 4.84f, wid = 2.12f, frontX = frontX, rearX = rearX, wheelR = wheelR, trackZ = trackZ
                )
            }
            CarBodyStyle.TESLA_ROADSTER_SPACEX -> {
                hasAccentNeon = true
                buildSmoothTeslaRoadsterSpaceX(
                    body, glass, trim, chrome, headlights, taillights, reverseLights, accentNeon,
                    len = 4.74f, wid = 2.10f, frontX = frontX, rearX = rearX, wheelR = wheelR, trackZ = trackZ
                )
            }
            CarBodyStyle.HYPERION_UNLIMITED -> {
                hasAccentNeon = true
                buildSmoothHyperionUnlimited(
                    body, glass, trim, chrome, headlights, taillights, reverseLights, accentNeon,
                    len = 4.96f, wid = 2.22f, frontX = frontX, rearX = rearX, wheelR = wheelR, trackZ = trackZ
                )
            }
            CarBodyStyle.HYPER_TRACK -> {
                hasAccentNeon = true
                buildSmoothJeskoAbsolut(
                    body, glass, trim, chrome, headlights, taillights, reverseLights, accentNeon,
                    len = 4.86f, wid = 2.16f, frontX = frontX, rearX = rearX, wheelR = wheelR, trackZ = trackZ
                )
            }
            CarBodyStyle.TRACK_PROTOTYPE -> {
                hasAccentNeon = true
                buildSmoothBolideW16(
                    body, glass, trim, chrome, headlights, taillights, reverseLights, accentNeon,
                    len = 4.78f, wid = 2.20f, frontX = frontX, rearX = rearX, wheelR = wheelR, trackZ = trackZ
                )
            }
            CarBodyStyle.DRIFT_TUNER -> {
                hasAccentNeon = true
                buildSmoothDriftRx7(
                    body, glass, trim, chrome, headlights, taillights, reverseLights, accentNeon,
                    len = 4.56f, wid = 2.08f, frontX = frontX, rearX = rearX, wheelR = wheelR, trackZ = trackZ
                )
            }
            CarBodyStyle.CYBER_TRUCK -> {
                hasAccentNeon = true
                buildCybertruckMars(
                    body, glass, trim, chrome, headlights, taillights, reverseLights, accentNeon,
                    len = 5.38f, wid = 2.28f, frontX = frontX, rearX = rearX, wheelR = wheelR, trackZ = trackZ
                )
            }
        }

        val wheels = listOf(
            WheelMount(frontX, wheelR, -trackZ, wheelR, wheelW, isFront = true),
            WheelMount(frontX, wheelR, trackZ, wheelR, wheelW, isFront = true),
            WheelMount(rearX, wheelR, -trackZ, wheelR, wheelW, isFront = false),
            WheelMount(rearX, wheelR, trackZ, wheelR, wheelW, isFront = false)
        )

        val halfL = when (style) {
            CarBodyStyle.SUPERCAR -> 2.40f
            CarBodyStyle.LUXURY_SUV -> 2.53f
            CarBodyStyle.EXECUTIVE_SEDAN -> 2.48f
            CarBodyStyle.CYBER_EV -> 2.42f
            CarBodyStyle.SPORT_COUPE -> 2.34f
            CarBodyStyle.TESLA_ROADSTER_SPACEX -> 2.37f
            CarBodyStyle.HYPERION_UNLIMITED -> 2.48f
            CarBodyStyle.HYPER_TRACK -> 2.43f
            CarBodyStyle.TRACK_PROTOTYPE -> 2.39f
            CarBodyStyle.DRIFT_TUNER -> 2.28f
            CarBodyStyle.CYBER_TRUCK -> 2.69f
        }

        val (deckY, roofY) = when (style) {
            CarBodyStyle.LUXURY_SUV -> 1.84f to 1.89f
            CarBodyStyle.CYBER_TRUCK -> 1.26f to 1.78f
            CarBodyStyle.EXECUTIVE_SEDAN -> 0.92f to 1.42f
            CarBodyStyle.CYBER_EV -> 0.96f to 1.38f
            CarBodyStyle.SUPERCAR -> 0.84f to 1.17f
            CarBodyStyle.TESLA_ROADSTER_SPACEX -> 0.86f to 1.19f
            CarBodyStyle.HYPERION_UNLIMITED -> 0.82f to 1.14f
            CarBodyStyle.HYPER_TRACK -> 0.82f to 1.16f
            CarBodyStyle.TRACK_PROTOTYPE -> 0.76f to 1.12f
            CarBodyStyle.DRIFT_TUNER -> 0.82f to 1.24f
            CarBodyStyle.SPORT_COUPE -> 0.88f to 1.29f
        }

        return DetailedCarModel(
            bodyMesh = body.build(),
            glassMesh = glass.build(),
            trimMesh = trim.build(),
            chromeMesh = chrome.build(),
            headlightMesh = headlights.build(),
            taillightMesh = taillights.build(),
            reverseLightMesh = reverseLights.build(),
            accentNeonMesh = if (hasAccentNeon) accentNeon.build() else null,
            wheels = wheels,
            exhaustX = -halfL - 0.05f,
            exhaustZ = if (style == CarBodyStyle.SUPERCAR || style == CarBodyStyle.TRACK_PROTOTYPE) 0.24f else 0.50f,
            headlightX = halfL,
            headlightZ = 0.66f,
            deckY = deckY,
            rearDeckX = -halfL + 0.22f,
            roofY = roofY
        )
    }

    private fun addCockpitAndWheelWells(
        trim: MeshBuilder,
        chrome: MeshBuilder,
        frontX: Float,
        rearX: Float,
        trackZ: Float,
        wheelR: Float,
        seatY: Float
    ) {
        for (wx in floatArrayOf(frontX, rearX)) {
            for (side in floatArrayOf(-1f, 1f)) {
                trim.addBox(wx, wheelR + 0.04f, side * (trackZ - 0.16f), wheelR * 1.92f, wheelR * 1.28f, 0.24f)
            }
        }
        // Dual racing bucket seats, headrests, center console & yoke wheel
        for (side in floatArrayOf(-0.36f, 0.36f)) {
            trim.addBox(-0.14f, seatY, side, 0.44f, 0.14f, 0.42f)
            trim.addBox(-0.32f, seatY + 0.26f, side, 0.14f, 0.44f, 0.40f)
            chrome.addBox(-0.34f, seatY + 0.50f, side, 0.10f, 0.15f, 0.22f)
        }
        trim.addBox(0.05f, seatY + 0.08f, 0f, 0.95f, 0.22f, 0.20f)
        trim.addBox(0.42f, seatY + 0.22f, 0f, 0.34f, 0.20f, 1.22f)
        chrome.addBox(0.24f, seatY + 0.26f, -0.36f, 0.08f, 0.20f, 0.26f)
    }

    private fun addFourWheelArches(
        target: MeshBuilder,
        frontX: Float,
        rearX: Float,
        wheelR: Float,
        sideZ: Float,
        archThickness: Float = 0.11f,
        depthZ: Float = 0.14f
    ) {
        for (wx in floatArrayOf(frontX, rearX)) {
            for (side in floatArrayOf(-1f, 1f)) {
                target.addWheelArchFlare(
                    cx = wx,
                    cy = wheelR * 0.92f,
                    sideZ = side * sideZ,
                    innerR = wheelR + 0.04f,
                    outerR = wheelR + 0.04f + archThickness,
                    depthZ = depthZ,
                    segments = 12
                )
            }
        }
    }

    fun buildTrafficModel(type: TrafficVehicleType): DetailedCarModel {
        val body = MeshBuilder(2048)
        val glass = MeshBuilder(1024)
        val trim = MeshBuilder(1024)
        val chrome = MeshBuilder(512)
        val headlights = MeshBuilder(256)
        val taillights = MeshBuilder(256)
        val reverseLights = MeshBuilder(128)
        buildSmoothSedan(body, glass, trim, chrome, headlights, taillights, reverseLights, 4.6f, 1.96f, 1.4f, -1.4f, 0.35f, 0.92f)
        val wheels = listOf(
            WheelMount(1.4f, 0.35f, -0.92f, 0.35f, 0.26f, true),
            WheelMount(1.4f, 0.35f, 0.92f, 0.35f, 0.26f, true),
            WheelMount(-1.4f, 0.35f, -0.92f, 0.35f, 0.26f, false),
            WheelMount(-1.4f, 0.35f, 0.92f, 0.35f, 0.26f, false)
        )
        return DetailedCarModel(
            bodyMesh = body.build(),
            glassMesh = glass.build(),
            trimMesh = trim.build(),
            chromeMesh = chrome.build(),
            headlightMesh = headlights.build(),
            taillightMesh = taillights.build(),
            reverseLightMesh = reverseLights.build(),
            accentNeonMesh = null,
            wheels = wheels,
            exhaustX = -2.35f,
            exhaustZ = 0.48f,
            headlightX = 2.3f,
            headlightZ = 0.65f
        )
    }

    /**
     * 1. Apex GT-R — Sculpted widebody JDM/GT coupe with smooth curved fenders, hood vents,
     * quad round titanium exhaust pipes, and swan-neck cambered airfoil GT wing.
     */
    private fun buildSmoothSportCoupe(
        body: MeshBuilder, glass: MeshBuilder, trim: MeshBuilder, chrome: MeshBuilder,
        headlights: MeshBuilder, taillights: MeshBuilder, reverseLights: MeshBuilder,
        len: Float, wid: Float, frontX: Float, rearX: Float, wheelR: Float, trackZ: Float
    ) {
        val hl = len * 0.5f
        val hw = wid * 0.5f
        val gy = 0.24f

        body.addSmoothBodyLoft(
            listOf(
                BodyStation(-hl,         gy + 0.14f, 0.56f, 0.80f, 0.86f, hw * 0.86f, hw * 0.91f, hw * 0.88f, hw * 0.74f, 0.03f),
                BodyStation(-hl * 0.82f, gy + 0.04f, 0.55f, 0.86f, 0.92f, hw * 0.98f, hw * 1.04f, hw * 0.99f, hw * 0.84f, 0.04f),
                BodyStation(-hl * 0.48f, gy,         0.54f, 0.87f, 0.91f, hw * 1.00f, hw * 1.04f, hw * 0.99f, hw * 0.85f, 0.04f),
                BodyStation(-hl * 0.10f, gy,         0.52f, 0.83f, 0.87f, hw * 0.94f, hw * 0.96f, hw * 0.94f, hw * 0.82f, 0.03f),
                BodyStation(hl * 0.38f,  gy,         0.50f, 0.80f, 0.83f, hw * 0.98f, hw * 1.02f, hw * 0.97f, hw * 0.82f, 0.04f),
                BodyStation(hl * 0.74f,  gy + 0.01f, 0.46f, 0.72f, 0.74f, hw * 0.96f, hw * 0.99f, hw * 0.92f, hw * 0.76f, 0.05f),
                BodyStation(hl * 0.93f,  gy + 0.03f, 0.42f, 0.60f, 0.62f, hw * 0.88f, hw * 0.90f, hw * 0.82f, hw * 0.66f, 0.04f),
                BodyStation(hl,          gy + 0.07f, 0.38f, 0.50f, 0.52f, hw * 0.76f, hw * 0.78f, hw * 0.70f, hw * 0.56f, 0.02f)
            )
        )

        // Sculpted curved wheel-arch fender flares
        addFourWheelArches(body, frontX, rearX, wheelR, trackZ + 0.03f, archThickness = 0.11f, depthZ = 0.14f)

        // Curved smooth-normal fastback glass cabin + metallic roof skin
        glass.addSmoothCanopyLoft(
            listOf(
                CanopyStation(-hl * 0.62f, 0.88f, 0.92f, 0.94f, hw * 0.78f, hw * 0.74f, hw * 0.64f, 0.02f),
                CanopyStation(-hl * 0.28f, 0.86f, 1.12f, 1.25f, hw * 0.80f, hw * 0.72f, hw * 0.56f, 0.035f),
                CanopyStation(hl * 0.16f,  0.84f, 1.12f, 1.25f, hw * 0.80f, hw * 0.72f, hw * 0.56f, 0.035f),
                CanopyStation(hl * 0.50f,  0.80f, 0.85f, 0.87f, hw * 0.78f, hw * 0.74f, hw * 0.64f, 0.02f)
            )
        )
        body.addSmoothCanopyLoft(
            listOf(
                CanopyStation(-hl * 0.30f, 1.23f, 1.26f, 1.28f, hw * 0.58f, hw * 0.54f, hw * 0.44f, 0.03f),
                CanopyStation(hl * 0.18f,  1.23f, 1.26f, 1.28f, hw * 0.58f, hw * 0.54f, hw * 0.44f, 0.03f)
            )
        )

        // Aero mirrors, hood NACA vents, carbon front splitter, side skirts & rear diffuser
        for (side in floatArrayOf(-1f, 1f)) {
            trim.addBox(hl * 0.34f, 0.88f, side * hw * 0.94f, 0.10f, 0.06f, 0.16f)
            body.addBox(hl * 0.32f, 0.92f, side * hw * 1.04f, 0.22f, 0.11f, 0.16f)
            trim.addBox(hl * 0.58f, 0.80f, side * hw * 0.42f, 0.44f, 0.04f, 0.18f)
            trim.addBox(0f, gy - 0.01f, side * hw * 0.97f, len * 0.56f, 0.07f, 0.12f)
        }
        trim.addBox(hl * 0.95f, gy - 0.01f, 0f, 0.30f, 0.06f, wid * 0.94f)
        trim.addBox(hl * 0.99f, gy + 0.16f, 0f, 0.08f, 0.22f, wid * 0.58f)
        trim.addBox(-hl + 0.05f, gy + 0.07f, 0f, 0.24f, 0.22f, wid * 0.82f)
        for (fz in floatArrayOf(-0.44f, -0.22f, 0f, 0.22f, 0.44f)) {
            trim.addBox(-hl - 0.03f, gy + 0.05f, fz, 0.14f, 0.18f, 0.035f)
        }

        // Swan-neck cambered carbon airfoil GT wing
        val wx = -hl + 0.18f
        trim.addBox(wx, 1.03f, -hw * 0.38f, 0.18f, 0.30f, 0.045f)
        trim.addBox(wx, 1.03f, hw * 0.38f, 0.18f, 0.30f, 0.045f)
        trim.addAirfoilWing(wx - 0.05f, 1.18f, wid * 0.94f, chordX = 0.34f, thickness = 0.04f, pitchUp = 0.06f)
        body.addBox(wx - 0.05f, 1.19f, -hw * 0.94f, 0.38f, 0.22f, 0.035f)
        body.addBox(wx - 0.05f, 1.19f, hw * 0.94f, 0.38f, 0.22f, 0.035f)

        // Quad round polished titanium exhaust pipes
        for (ez in floatArrayOf(-0.56f, -0.42f, 0.42f, 0.56f)) {
            chrome.addTaperedCylinderX(-hl - 0.11f, -hl + 0.06f, gy + 0.10f, ez, 0.055f, 0.060f, segments = 12)
        }
        chrome.addBox(hl + 0.01f, gy + 0.22f, 0f, 0.04f, 0.035f, wid * 0.50f)

        // Razor LED Headlights & Iconic Quad-Element GT Taillights
        for (side in floatArrayOf(-1f, 1f)) {
            headlights.addBox(hl * 0.93f, 0.56f, side * hw * 0.65f, 0.26f, 0.08f, 0.38f)
            headlights.addBox(hl * 0.97f, 0.48f, side * hw * 0.68f, 0.14f, 0.035f, 0.32f)
            taillights.addTaperedCylinderX(-hl - 0.03f, -hl + 0.03f, 0.74f, side * hw * 0.66f, 0.085f, 0.085f, segments = 12)
            taillights.addTaperedCylinderX(-hl - 0.03f, -hl + 0.03f, 0.74f, side * hw * 0.44f, 0.072f, 0.072f, segments = 12)
            reverseLights.addBox(-hl - 0.01f, 0.62f, side * hw * 0.30f, 0.06f, 0.055f, 0.16f)
        }
    }

    /**
     * 2. Valkyrie V10 — Ultra-low mid-engine exotic supercar with hourglass waist, dramatic side intakes,
     * louvered mid-engine glass bay, twin high-mount round center titanium exhausts, and full-width LED blade.
     */
    private fun buildSmoothSupercar(
        body: MeshBuilder, glass: MeshBuilder, trim: MeshBuilder, chrome: MeshBuilder,
        headlights: MeshBuilder, taillights: MeshBuilder, reverseLights: MeshBuilder,
        len: Float, wid: Float, frontX: Float, rearX: Float, wheelR: Float, trackZ: Float
    ) {
        val hl = len * 0.5f
        val hw = wid * 0.5f
        val gy = 0.20f

        body.addSmoothBodyLoft(
            listOf(
                BodyStation(-hl,         gy + 0.16f, 0.54f, 0.78f, 0.82f, hw * 0.88f, hw * 0.94f, hw * 0.90f, hw * 0.78f, 0.025f),
                BodyStation(-hl * 0.76f, gy + 0.02f, 0.52f, 0.82f, 0.86f, hw * 1.00f, hw * 1.06f, hw * 1.02f, hw * 0.86f, 0.035f),
                BodyStation(-hl * 0.42f, gy,         0.50f, 0.80f, 0.83f, hw * 0.98f, hw * 1.04f, hw * 0.98f, hw * 0.84f, 0.03f),
                BodyStation(-hl * 0.06f, gy,         0.48f, 0.74f, 0.77f, hw * 0.88f, hw * 0.91f, hw * 0.89f, hw * 0.78f, 0.025f),
                BodyStation(hl * 0.42f,  gy,         0.46f, 0.73f, 0.75f, hw * 0.97f, hw * 1.02f, hw * 0.96f, hw * 0.80f, 0.035f),
                BodyStation(hl * 0.78f,  gy,         0.40f, 0.62f, 0.63f, hw * 0.94f, hw * 0.96f, hw * 0.88f, hw * 0.72f, 0.04f),
                BodyStation(hl * 0.94f,  gy + 0.02f, 0.34f, 0.48f, 0.49f, hw * 0.84f, hw * 0.86f, hw * 0.76f, hw * 0.60f, 0.03f),
                BodyStation(hl,          gy + 0.05f, 0.28f, 0.39f, 0.40f, hw * 0.70f, hw * 0.72f, hw * 0.62f, hw * 0.48f, 0.02f)
            )
        )

        addFourWheelArches(body, frontX, rearX, wheelR, trackZ + 0.04f, archThickness = 0.10f, depthZ = 0.14f)

        // Forward-shifted teardrop jet-fighter supercar glass canopy + glass engine cover louvers
        glass.addSmoothCanopyLoft(
            listOf(
                CanopyStation(-hl * 0.74f, 0.83f, 0.86f, 0.88f, hw * 0.68f, hw * 0.60f, hw * 0.48f, 0.02f),
                CanopyStation(-hl * 0.24f, 0.80f, 1.04f, 1.13f, hw * 0.76f, hw * 0.66f, hw * 0.50f, 0.035f),
                CanopyStation(hl * 0.22f,  0.76f, 1.02f, 1.12f, hw * 0.76f, hw * 0.66f, hw * 0.50f, 0.035f),
                CanopyStation(hl * 0.58f,  0.71f, 0.76f, 0.78f, hw * 0.74f, hw * 0.68f, hw * 0.58f, 0.02f)
            )
        )
        body.addSmoothCanopyLoft(
            listOf(
                CanopyStation(-hl * 0.22f, 1.11f, 1.14f, 1.16f, hw * 0.50f, hw * 0.46f, hw * 0.38f, 0.025f),
                CanopyStation(hl * 0.20f,  1.11f, 1.14f, 1.16f, hw * 0.50f, hw * 0.46f, hw * 0.38f, 0.025f)
            )
        )
        // Carbon engine bay louvers over V10 deck
        for (lx in floatArrayOf(-hl * 0.64f, -hl * 0.52f, -hl * 0.40f)) {
            trim.addBox(lx, 0.90f, 0f, 0.12f, 0.03f, hw * 0.82f)
        }

        // Dramatic deep carbon side intercooler blades, splitters, mirrors & diffuser
        for (side in floatArrayOf(-1f, 1f)) {
            trim.addBox(-hl * 0.18f, 0.54f, side * hw * 0.94f, 0.96f, 0.34f, 0.14f)
            trim.addBox(hl * 0.36f, 0.82f, side * hw * 0.96f, 0.10f, 0.05f, 0.18f)
            body.addBox(hl * 0.34f, 0.86f, side * hw * 1.06f, 0.22f, 0.09f, 0.16f)
            trim.addBox(0f, gy - 0.01f, side * hw * 0.96f, len * 0.62f, 0.06f, 0.14f)
        }
        trim.addBox(hl * 0.96f, gy - 0.01f, 0f, 0.34f, 0.05f, wid * 0.96f)
        trim.addBox(-hl + 0.06f, gy + 0.08f, 0f, 0.26f, 0.24f, wid * 0.88f)
        for (fz in floatArrayOf(-0.56f, -0.34f, -0.14f, 0.14f, 0.34f, 0.56f)) {
            trim.addBox(-hl - 0.04f, gy + 0.06f, fz, 0.16f, 0.20f, 0.035f)
        }

        // High-downforce sculpted active airfoil rear wing
        val wx = -hl + 0.20f
        trim.addBox(wx, 0.98f, -0.44f, 0.18f, 0.28f, 0.045f)
        trim.addBox(wx, 0.98f, 0.44f, 0.18f, 0.28f, 0.045f)
        trim.addAirfoilWing(wx - 0.04f, 1.12f, wid * 0.96f, chordX = 0.36f, thickness = 0.042f, pitchUp = 0.07f)
        body.addBox(wx - 0.04f, 1.13f, -hw * 0.96f, 0.40f, 0.20f, 0.035f)
        body.addBox(wx - 0.04f, 1.13f, hw * 0.96f, 0.40f, 0.20f, 0.035f)

        // Twin high-mount round center titanium V10 exhaust pipes!
        for (ez in floatArrayOf(-0.22f, 0.22f)) {
            chrome.addTaperedCylinderX(-hl - 0.12f, -hl + 0.08f, 0.52f, ez, 0.072f, 0.065f, segments = 14)
        }

        // Exotic angular LED headlights & continuous supercar laser tail blade
        for (side in floatArrayOf(-1f, 1f)) {
            headlights.addBox(hl * 0.90f, 0.48f, side * hw * 0.64f, 0.32f, 0.07f, 0.34f)
            taillights.addBox(-hl - 0.01f, 0.72f, side * hw * 0.66f, 0.08f, 0.10f, 0.48f)
            reverseLights.addBox(-hl - 0.01f, 0.60f, side * hw * 0.42f, 0.06f, 0.05f, 0.16f)
        }
        taillights.addBox(-hl - 0.01f, 0.72f, 0f, 0.07f, 0.055f, wid * 0.80f)
    }

    /**
     * 3. Urban M5 — Executive 4-door sports saloon with smooth sculpted haunches, chrome window trim,
     * twin kidney grille, subtle carbon trunk airfoil lip, and quad round chrome exhausts.
     */
    private fun buildSmoothSedan(
        body: MeshBuilder, glass: MeshBuilder, trim: MeshBuilder, chrome: MeshBuilder,
        headlights: MeshBuilder, taillights: MeshBuilder, reverseLights: MeshBuilder,
        len: Float, wid: Float, frontX: Float, rearX: Float, wheelR: Float, trackZ: Float
    ) {
        val hl = len * 0.5f
        val hw = wid * 0.5f
        val gy = 0.26f

        body.addSmoothBodyLoft(
            listOf(
                BodyStation(-hl,         gy + 0.12f, 0.58f, 0.86f, 0.91f, hw * 0.88f, hw * 0.93f, hw * 0.90f, hw * 0.78f, 0.03f),
                BodyStation(-hl * 0.80f, gy + 0.02f, 0.58f, 0.90f, 0.94f, hw * 0.97f, hw * 1.01f, hw * 0.98f, hw * 0.86f, 0.035f),
                BodyStation(-hl * 0.45f, gy,         0.56f, 0.90f, 0.93f, hw * 0.98f, hw * 1.01f, hw * 0.98f, hw * 0.86f, 0.035f),
                BodyStation(0f,          gy,         0.56f, 0.88f, 0.91f, hw * 0.96f, hw * 0.99f, hw * 0.96f, hw * 0.85f, 0.03f),
                BodyStation(hl * 0.52f,  gy,         0.54f, 0.86f, 0.89f, hw * 0.97f, hw * 1.00f, hw * 0.96f, hw * 0.84f, 0.04f),
                BodyStation(hl * 0.82f,  gy + 0.02f, 0.50f, 0.76f, 0.78f, hw * 0.93f, hw * 0.95f, hw * 0.89f, hw * 0.76f, 0.045f),
                BodyStation(hl,          gy + 0.06f, 0.44f, 0.64f, 0.66f, hw * 0.82f, hw * 0.85f, hw * 0.78f, hw * 0.64f, 0.03f)
            )
        )

        addFourWheelArches(body, frontX, rearX, wheelR, trackZ + 0.02f, archThickness = 0.09f, depthZ = 0.11f)

        glass.addSmoothCanopyLoft(
            listOf(
                CanopyStation(-hl * 0.64f, 0.92f, 0.96f, 0.98f, hw * 0.82f, hw * 0.78f, hw * 0.68f, 0.02f),
                CanopyStation(-hl * 0.34f, 0.91f, 1.22f, 1.38f, hw * 0.84f, hw * 0.76f, hw * 0.64f, 0.04f),
                CanopyStation(hl * 0.24f,  0.89f, 1.22f, 1.38f, hw * 0.84f, hw * 0.76f, hw * 0.64f, 0.04f),
                CanopyStation(hl * 0.52f,  0.87f, 0.91f, 0.93f, hw * 0.82f, hw * 0.78f, hw * 0.68f, 0.02f)
            )
        )
        body.addSmoothCanopyLoft(
            listOf(
                CanopyStation(-hl * 0.36f, 1.36f, 1.39f, 1.41f, hw * 0.66f, hw * 0.62f, hw * 0.52f, 0.035f),
                CanopyStation(hl * 0.26f,  1.36f, 1.39f, 1.41f, hw * 0.66f, hw * 0.62f, hw * 0.52f, 0.035f)
            )
        )

        for (side in floatArrayOf(-1f, 1f)) {
            body.addBox(hl * 0.34f, 0.98f, side * hw * 1.03f, 0.18f, 0.11f, 0.16f)
            chrome.addBox(-0.08f, 0.88f, side * hw * 0.99f, len * 0.44f, 0.03f, 0.03f)
        }
        // Subtle carbon trunk lip airfoil
        trim.addAirfoilWing(-hl + 0.09f, 0.96f, wid * 0.80f, chordX = 0.18f, thickness = 0.028f, pitchUp = 0.035f)

        // Executive twin-kidney grille & rear diffuser
        trim.addBox(hl + 0.01f, gy + 0.24f, 0f, 0.07f, 0.28f, wid * 0.48f)
        chrome.addBox(hl + 0.025f, gy + 0.24f, 0f, 0.04f, 0.30f, 0.05f)
        chrome.addBox(hl + 0.02f, gy + 0.38f, 0f, 0.04f, 0.03f, wid * 0.50f)
        trim.addBox(-hl + 0.04f, gy + 0.07f, 0f, 0.18f, 0.20f, wid * 0.80f)

        for (ez in floatArrayOf(-0.58f, -0.45f, 0.45f, 0.58f)) {
            chrome.addTaperedCylinderX(-hl - 0.10f, -hl + 0.05f, gy + 0.10f, ez, 0.05f, 0.052f, segments = 12)
        }

        for (side in floatArrayOf(-1f, 1f)) {
            headlights.addBox(hl * 0.95f, 0.66f, side * hw * 0.66f, 0.20f, 0.10f, 0.38f)
            taillights.addBox(-hl - 0.01f, 0.78f, side * hw * 0.66f, 0.08f, 0.13f, 0.48f)
            reverseLights.addBox(-hl - 0.01f, 0.76f, side * hw * 0.32f, 0.07f, 0.06f, 0.16f)
        }
    }

    /**
     * 4. Titan G-Class — Iconic commanding luxury off-roader with sculpted muscular fenders,
     * round rear spare wheel housing, roof rails, brush bar, and side-exit AMG exhausts.
     */
    private fun buildSmoothSuv(
        body: MeshBuilder, glass: MeshBuilder, trim: MeshBuilder, chrome: MeshBuilder,
        headlights: MeshBuilder, taillights: MeshBuilder, reverseLights: MeshBuilder,
        len: Float, wid: Float, frontX: Float, rearX: Float, wheelR: Float, trackZ: Float
    ) {
        val hl = len * 0.5f
        val hw = wid * 0.5f
        val gy = 0.42f

        body.addSmoothBodyLoft(
            listOf(
                BodyStation(-hl,         gy + 0.04f, 0.78f, 1.12f, 1.16f, hw * 0.92f, hw * 0.96f, hw * 0.95f, hw * 0.88f, 0.02f),
                BodyStation(-hl * 0.72f, gy,         0.78f, 1.14f, 1.18f, hw * 0.96f, hw * 1.00f, hw * 0.97f, hw * 0.90f, 0.025f),
                BodyStation(hl * 0.42f,  gy,         0.78f, 1.14f, 1.18f, hw * 0.96f, hw * 1.00f, hw * 0.97f, hw * 0.90f, 0.025f),
                BodyStation(hl * 0.78f,  gy + 0.02f, 0.76f, 1.10f, 1.14f, hw * 0.94f, hw * 0.96f, hw * 0.92f, hw * 0.84f, 0.035f),
                BodyStation(hl,          gy + 0.06f, 0.72f, 1.02f, 1.05f, hw * 0.88f, hw * 0.90f, hw * 0.86f, hw * 0.78f, 0.025f)
            )
        )

        // Bold wide matte-black off-road fender arches
        addFourWheelArches(trim, frontX, rearX, wheelR, trackZ + 0.05f, archThickness = 0.14f, depthZ = 0.18f)

        // Tall panoramic glass cabin + metallic roof
        glass.addSmoothCanopyLoft(
            listOf(
                CanopyStation(-hl * 0.92f, 1.15f, 1.50f, 1.82f, hw * 0.88f, hw * 0.84f, hw * 0.78f, 0.03f),
                CanopyStation(hl * 0.28f,  1.15f, 1.50f, 1.82f, hw * 0.88f, hw * 0.84f, hw * 0.78f, 0.03f),
                CanopyStation(hl * 0.48f,  1.14f, 1.18f, 1.20f, hw * 0.88f, hw * 0.84f, hw * 0.78f, 0.02f)
            )
        )
        body.addSmoothCanopyLoft(
            listOf(
                CanopyStation(-hl * 0.92f, 1.80f, 1.84f, 1.87f, hw * 0.80f, hw * 0.78f, hw * 0.70f, 0.035f),
                CanopyStation(hl * 0.28f,  1.80f, 1.84f, 1.87f, hw * 0.80f, hw * 0.78f, hw * 0.70f, 0.035f)
            )
        )

        // Roof rails, side steps, mirrors, round rear spare tire carrier & AMG side-exit pipes
        for (side in floatArrayOf(-1f, 1f)) {
            trim.addBox(-hl * 0.32f, 1.94f, side * hw * 0.70f, len * 0.56f, 0.06f, 0.06f)
            body.addBox(hl * 0.36f, 1.28f, side * hw * 1.06f, 0.18f, 0.15f, 0.18f)
            chrome.addBox(0f, gy - 0.03f, side * hw * 1.02f, len * 0.46f, 0.06f, 0.14f)
            // Twin side-exit chrome exhausts tucked under rear doors
            chrome.addTaperedCylinderX(-hl * 0.30f, -hl * 0.10f, gy - 0.07f, side * hw * 1.03f, 0.045f, 0.045f, segments = 10)
        }
        // Round cylindrical rear spare wheel case!
        trim.addTaperedCylinderX(-hl - 0.26f, -hl + 0.02f, 1.08f, 0f, 0.40f, 0.40f, segments = 18)
        body.addTaperedCylinderX(-hl - 0.29f, -hl - 0.22f, 1.08f, 0f, 0.34f, 0.34f, segments = 18)

        // Chrome brush guard & grille
        trim.addBox(hl + 0.03f, gy + 0.36f, 0f, 0.10f, 0.46f, wid * 0.68f)
        chrome.addBox(hl + 0.06f, gy + 0.46f, 0f, 0.06f, 0.055f, wid * 0.56f)
        chrome.addBox(hl + 0.06f, gy + 0.28f, 0f, 0.06f, 0.055f, wid * 0.56f)

        // Iconic round LED headlights & rectangular rear taillights
        for (side in floatArrayOf(-1f, 1f)) {
            headlights.addTaperedCylinderX(hl - 0.02f, hl + 0.05f, 0.90f, side * hw * 0.72f, 0.115f, 0.115f, segments = 14)
            taillights.addBox(-hl - 0.01f, 0.88f, side * hw * 0.76f, 0.08f, 0.24f, 0.26f)
            reverseLights.addBox(-hl - 0.01f, 0.70f, side * hw * 0.76f, 0.07f, 0.09f, 0.18f)
        }
    }

    /**
     * 5. Volt Cyber — Sleek futuristic aero EV fastback with seamless panoramic glass dome,
     * continuous wraparound front/rear LED visors, and cyan rocker energy accent strips.
     */
    private fun buildSmoothCyberEv(
        body: MeshBuilder, glass: MeshBuilder, trim: MeshBuilder, chrome: MeshBuilder,
        headlights: MeshBuilder, taillights: MeshBuilder, reverseLights: MeshBuilder, accentNeon: MeshBuilder,
        len: Float, wid: Float, frontX: Float, rearX: Float, wheelR: Float, trackZ: Float
    ) {
        val hl = len * 0.5f
        val hw = wid * 0.5f
        val gy = 0.25f

        body.addSmoothBodyLoft(
            listOf(
                BodyStation(-hl,         gy + 0.16f, 0.62f, 0.92f, 0.96f, hw * 0.90f, hw * 0.94f, hw * 0.90f, hw * 0.78f, 0.025f),
                BodyStation(-hl * 0.70f, gy + 0.02f, 0.60f, 0.92f, 0.96f, hw * 0.99f, hw * 1.03f, hw * 0.98f, hw * 0.84f, 0.035f),
                BodyStation(0f,          gy,         0.56f, 0.88f, 0.91f, hw * 0.98f, hw * 1.02f, hw * 0.96f, hw * 0.84f, 0.03f),
                BodyStation(hl * 0.50f,  gy,         0.52f, 0.84f, 0.86f, hw * 0.98f, hw * 1.01f, hw * 0.94f, hw * 0.80f, 0.035f),
                BodyStation(hl * 0.84f,  gy + 0.02f, 0.46f, 0.72f, 0.74f, hw * 0.92f, hw * 0.94f, hw * 0.86f, hw * 0.72f, 0.04f),
                BodyStation(hl,          gy + 0.08f, 0.40f, 0.58f, 0.60f, hw * 0.82f, hw * 0.84f, hw * 0.76f, hw * 0.62f, 0.025f)
            )
        )

        addFourWheelArches(trim, frontX, rearX, wheelR, trackZ + 0.02f, archThickness = 0.09f, depthZ = 0.12f)

        // Seamless panoramic aerodynamic teardrop canopy
        glass.addSmoothCanopyLoft(
            listOf(
                CanopyStation(-hl * 0.84f, 0.94f, 0.98f, 1.01f, hw * 0.80f, hw * 0.74f, hw * 0.64f, 0.02f),
                CanopyStation(-hl * 0.16f, 0.91f, 1.22f, 1.36f, hw * 0.82f, hw * 0.72f, hw * 0.58f, 0.04f),
                CanopyStation(hl * 0.18f,  0.88f, 1.20f, 1.34f, hw * 0.82f, hw * 0.72f, hw * 0.58f, 0.04f),
                CanopyStation(hl * 0.64f,  0.80f, 0.84f, 0.86f, hw * 0.78f, hw * 0.72f, hw * 0.62f, 0.02f)
            )
        )
        body.addBox(-hl * 0.04f, 1.36f, 0f, 0.56f, 0.05f, hw * 1.12f)

        for (side in floatArrayOf(-1f, 1f)) {
            trim.addBox(0f, gy - 0.01f, side * hw * 0.97f, len * 0.78f, 0.08f, 0.10f)
            accentNeon.addBox(0f, gy + 0.04f, side * hw * 1.01f, len * 0.54f, 0.03f, 0.03f)
        }
        trim.addBox(-hl + 0.04f, gy + 0.08f, 0f, 0.20f, 0.24f, wid * 0.86f)
        chrome.addBox(hl * 0.98f, gy + 0.08f, 0f, 0.06f, 0.045f, wid * 0.72f)

        // Wraparound full-width LED Visors
        headlights.addBox(hl + 0.01f, 0.60f, 0f, 0.09f, 0.08f, wid * 0.86f)
        taillights.addBox(-hl - 0.01f, 0.92f, 0f, 0.08f, 0.08f, wid * 0.88f)
        reverseLights.addBox(-hl - 0.01f, 0.80f, 0f, 0.06f, 0.055f, wid * 0.28f)
    }

    /**
     * 6. Tesla Roadster SpaceX — Showcase smooth-curved 2nd-gen Roadster widebody featuring
     * sculpted targa canopy, flying buttresses, recessed propulsion bay with 2 true cylindrical COPV tanks,
     * chrome manifold regulators, twin round de Laval supersonic cold-gas rocket bells,
     * 4 underside hover nozzles, active airfoil wing, and cryo-cyan thruster throat glow!
     */
    private fun buildSmoothTeslaRoadsterSpaceX(
        body: MeshBuilder, glass: MeshBuilder, trim: MeshBuilder, chrome: MeshBuilder,
        headlights: MeshBuilder, taillights: MeshBuilder, reverseLights: MeshBuilder, accentNeon: MeshBuilder,
        len: Float, wid: Float, frontX: Float, rearX: Float, wheelR: Float, trackZ: Float
    ) {
        val hl = len * 0.5f
        val hw = wid * 0.5f
        val gy = 0.21f

        // Smooth 9-station sculpted Roadster widebody: low sleek nose, pinched aero waist, flared rear haunches
        body.addSmoothBodyLoft(
            listOf(
                BodyStation(-hl,         gy + 0.16f, 0.56f, 0.80f, 0.84f, hw * 0.86f, hw * 0.92f, hw * 0.88f, hw * 0.74f, 0.025f),
                BodyStation(-hl * 0.80f, gy + 0.03f, 0.55f, 0.84f, 0.89f, hw * 0.99f, hw * 1.06f, hw * 1.01f, hw * 0.84f, 0.035f),
                BodyStation(-hl * 0.50f, gy,         0.53f, 0.84f, 0.87f, hw * 1.00f, hw * 1.05f, hw * 0.99f, hw * 0.84f, 0.03f),
                BodyStation(-hl * 0.12f, gy,         0.50f, 0.78f, 0.81f, hw * 0.91f, hw * 0.94f, hw * 0.91f, hw * 0.80f, 0.025f),
                BodyStation(hl * 0.32f,  gy,         0.48f, 0.77f, 0.79f, hw * 0.96f, hw * 1.01f, hw * 0.96f, hw * 0.80f, 0.035f),
                BodyStation(hl * 0.66f,  gy,         0.44f, 0.70f, 0.71f, hw * 0.96f, hw * 1.00f, hw * 0.92f, hw * 0.74f, 0.045f),
                BodyStation(hl * 0.86f,  gy + 0.02f, 0.39f, 0.58f, 0.59f, hw * 0.88f, hw * 0.90f, hw * 0.82f, hw * 0.64f, 0.035f),
                BodyStation(hl * 0.95f,  gy + 0.04f, 0.35f, 0.49f, 0.50f, hw * 0.80f, hw * 0.82f, hw * 0.72f, hw * 0.56f, 0.025f),
                BodyStation(hl,          gy + 0.07f, 0.31f, 0.43f, 0.44f, hw * 0.70f, hw * 0.72f, hw * 0.62f, hw * 0.48f, 0.02f)
            )
        )

        addFourWheelArches(body, frontX, rearX, wheelR, trackZ + 0.03f, archThickness = 0.10f, depthZ = 0.14f)

        // Curved panoramic glass targa dome + body-colored targa roll hoop
        glass.addSmoothCanopyLoft(
            listOf(
                CanopyStation(-hl * 0.60f, 0.85f, 0.90f, 0.92f, hw * 0.76f, hw * 0.68f, hw * 0.56f, 0.02f),
                CanopyStation(-hl * 0.18f, 0.81f, 1.06f, 1.15f, hw * 0.78f, hw * 0.68f, hw * 0.52f, 0.035f),
                CanopyStation(hl * 0.22f,  0.79f, 1.05f, 1.14f, hw * 0.78f, hw * 0.68f, hw * 0.52f, 0.035f),
                CanopyStation(hl * 0.58f,  0.74f, 0.79f, 0.81f, hw * 0.76f, hw * 0.70f, hw * 0.60f, 0.02f)
            )
        )
        body.addSmoothCanopyLoft(
            listOf(
                CanopyStation(-hl * 0.26f, 1.13f, 1.16f, 1.18f, hw * 0.54f, hw * 0.50f, hw * 0.42f, 0.03f),
                CanopyStation(-hl * 0.06f, 1.13f, 1.16f, 1.18f, hw * 0.54f, hw * 0.50f, hw * 0.42f, 0.03f)
            )
        )

        // Sculpted aero channels, wing mirrors, carbon splitter, side ground-effect blades & diffuser
        for (side in floatArrayOf(-1f, 1f)) {
            trim.addBox(hl * 0.58f, 0.71f, side * hw * 0.38f, 0.48f, 0.035f, 0.16f)
            trim.addBox(hl * 0.10f, 0.48f, side * hw * 0.94f, 1.10f, 0.20f, 0.09f)
            trim.addBox(hl * 0.34f, 0.84f, side * hw * 0.96f, 0.14f, 0.045f, 0.16f)
            body.addBox(hl * 0.32f, 0.87f, side * hw * 1.03f, 0.20f, 0.08f, 0.15f)
            trim.addBox(0f, gy - 0.01f, side * hw * 0.97f, len * 0.62f, 0.06f, 0.12f)
        }
        trim.addBox(hl * 0.96f, gy - 0.01f, 0f, 0.30f, 0.055f, wid * 0.94f)
        trim.addBox(-hl + 0.05f, gy + 0.08f, 0f, 0.26f, 0.24f, wid * 0.86f)
        for (fz in floatArrayOf(-0.56f, -0.36f, -0.16f, 0.16f, 0.36f, 0.56f)) {
            trim.addBox(-hl - 0.04f, gy + 0.05f, fz, 0.15f, 0.18f, 0.035f)
        }

        // Deployed active carbon airfoil aero wing
        val wx = -hl + 0.16f
        trim.addBox(wx, 0.96f, -0.46f, 0.14f, 0.20f, 0.045f)
        trim.addBox(wx, 0.96f, 0.46f, 0.14f, 0.20f, 0.045f)
        trim.addAirfoilWing(wx - 0.03f, 1.07f, wid * 0.86f, chordX = 0.26f, thickness = 0.035f, pitchUp = 0.05f)

        // SpaceX Propulsion Bay: Twin true CYLINDRICAL COPV tanks + manifold + twin round de Laval rocket bells!
        trim.addBox(-hl * 0.62f, 0.83f, 0f, 0.92f, 0.08f, 0.92f)
        chrome.addCylinderZ(-hl * 0.80f, 0.95f, 0f, radius = 0.042f, widthZ = 0.70f, segments = 12)
        for (side in floatArrayOf(-1f, 1f)) {
            val tz = side * 0.30f
            // Genuine smooth cylindrical COPV high-pressure vessel with hemispherical domed ends
            chrome.addTaperedCylinderX(-hl * 0.78f, -hl * 0.42f, 0.95f, tz, 0.115f, 0.115f, segments = 16)
            chrome.addTaperedCylinderX(-hl * 0.86f, -hl * 0.78f, 0.95f, tz, 0.065f, 0.115f, segments = 14)
            chrome.addTaperedCylinderX(-hl * 0.42f, -hl * 0.35f, 0.95f, tz, 0.115f, 0.065f, segments = 14)
            // Carbon mounting straps + cryo pressure ring glow
            trim.addTaperedCylinderX(-hl * 0.72f, -hl * 0.66f, 0.95f, tz, 0.128f, 0.128f, segments = 14, capStart = false, capEnd = false)
            trim.addTaperedCylinderX(-hl * 0.54f, -hl * 0.48f, 0.95f, tz, 0.128f, 0.128f, segments = 14, capStart = false, capEnd = false)
            accentNeon.addTaperedCylinderX(-hl * 0.62f, -hl * 0.58f, 0.95f, tz, 0.122f, 0.122f, segments = 14, capStart = false, capEnd = false)

            // Twin round flared SpaceX de Laval Supersonic Cold-Gas Rocket Bells
            trim.addTaperedCylinderX(-hl - 0.14f, -hl + 0.06f, 0.50f, tz, 0.125f, 0.085f, segments = 16)
            chrome.addTaperedCylinderX(-hl - 0.15f, -hl - 0.06f, 0.50f, tz, 0.112f, 0.092f, segments = 16)
            accentNeon.addTaperedCylinderX(-hl - 0.16f, -hl - 0.09f, 0.50f, tz, 0.075f, 0.055f, segments = 12)

            // 4 Underside circular hover-vectoring thruster bells
            for (hx in floatArrayOf(hl * 0.52f, -hl * 0.52f)) {
                trim.addCylinderY(hx, gy - 0.09f, gy + 0.02f, side * 0.76f, rBot = 0.12f, rTop = 0.08f, segments = 12)
                chrome.addCylinderY(hx, gy - 0.11f, gy - 0.07f, side * 0.76f, rBot = 0.10f, rTop = 0.11f, segments = 12)
            }
        }
        // Iconic 8-port glowing cyan SpaceX rear thruster cluster (matching screenshot!)
        for (tz in floatArrayOf(-0.82f, -0.58f, -0.24f, 0.24f, 0.58f, 0.82f)) {
            trim.addTaperedCylinderX(-hl - 0.11f, -hl + 0.04f, 0.42f, tz, 0.095f, 0.068f, segments = 10)
            accentNeon.addTaperedCylinderX(-hl - 0.13f, -hl - 0.05f, 0.42f, tz, 0.078f, 0.052f, segments = 10)
        }
        for (tz in floatArrayOf(-0.70f, 0.70f)) {
            trim.addTaperedCylinderX(-hl - 0.11f, -hl + 0.04f, 0.28f, tz, 0.088f, 0.062f, segments = 10)
            accentNeon.addTaperedCylinderX(-hl - 0.13f, -hl - 0.05f, 0.28f, tz, 0.070f, 0.048f, segments = 10)
        }

        // Razor LED Matrix Headlights & Continuous SpaceX Rear Laser Blade
        for (side in floatArrayOf(-1f, 1f)) {
            headlights.addBox(hl * 0.93f, 0.52f, side * hw * 0.64f, 0.28f, 0.065f, 0.42f)
            headlights.addBox(hl * 0.97f, 0.34f, side * hw * 0.70f, 0.14f, 0.035f, 0.30f)
            taillights.addBox(-hl - 0.01f, 0.78f, side * hw * 0.64f, 0.08f, 0.075f, 0.48f)
            reverseLights.addBox(-hl - 0.01f, 0.68f, side * hw * 0.26f, 0.06f, 0.05f, 0.16f)
        }
        taillights.addBox(-hl - 0.01f, 0.78f, 0f, 0.07f, 0.05f, wid * 0.74f)
    }

    /**
     * 7. Hyperion X-∞ — Unlimited Experimental Aero-Plasma Hypercar Prototype!
     * Features needle-nose twin front splitter, smooth LMP widebody sculpted haunches,
     * fighter-jet teardrop bubble glass canopy, towering central dorsal aero shark-fin,
     * dual-boom swept airfoil rear hyper-wing, QUAD round plasma-ion rocket afterburners,
     * 4 underside grav-thrusters, and glowing violet-cyan plasma energy conduits!
     */
    private fun buildSmoothHyperionUnlimited(
        body: MeshBuilder, glass: MeshBuilder, trim: MeshBuilder, chrome: MeshBuilder,
        headlights: MeshBuilder, taillights: MeshBuilder, reverseLights: MeshBuilder, accentNeon: MeshBuilder,
        len: Float, wid: Float, frontX: Float, rearX: Float, wheelR: Float, trackZ: Float
    ) {
        val hl = len * 0.5f
        val hw = wid * 0.5f
        val gy = 0.18f

        // 9-station extreme LMP-1 / Fighter-Jet hypercar silhouette
        body.addSmoothBodyLoft(
            listOf(
                BodyStation(-hl,         gy + 0.18f, 0.54f, 0.78f, 0.80f, hw * 0.88f, hw * 0.96f, hw * 0.92f, hw * 0.78f, 0.02f),
                BodyStation(-hl * 0.78f, gy + 0.02f, 0.54f, 0.84f, 0.88f, hw * 1.02f, hw * 1.08f, hw * 1.04f, hw * 0.88f, 0.03f),
                BodyStation(-hl * 0.46f, gy,         0.50f, 0.80f, 0.82f, hw * 0.98f, hw * 1.04f, hw * 0.98f, hw * 0.84f, 0.025f),
                BodyStation(-hl * 0.08f, gy,         0.46f, 0.72f, 0.74f, hw * 0.84f, hw * 0.88f, hw * 0.86f, hw * 0.76f, 0.025f),
                BodyStation(hl * 0.36f,  gy,         0.48f, 0.76f, 0.78f, hw * 0.99f, hw * 1.05f, hw * 1.00f, hw * 0.82f, 0.035f),
                BodyStation(hl * 0.70f,  gy,         0.44f, 0.68f, 0.70f, hw * 0.98f, hw * 1.02f, hw * 0.94f, hw * 0.74f, 0.04f),
                BodyStation(hl * 0.88f,  gy + 0.01f, 0.36f, 0.52f, 0.53f, hw * 0.88f, hw * 0.90f, hw * 0.80f, hw * 0.60f, 0.03f),
                BodyStation(hl * 0.96f,  gy + 0.03f, 0.30f, 0.42f, 0.43f, hw * 0.76f, hw * 0.78f, hw * 0.66f, hw * 0.48f, 0.025f),
                BodyStation(hl,          gy + 0.06f, 0.24f, 0.34f, 0.35f, hw * 0.58f, hw * 0.60f, hw * 0.48f, hw * 0.34f, 0.02f)
            )
        )

        // Sculpted LMP widebody wheel arches
        addFourWheelArches(body, frontX, rearX, wheelR, trackZ + 0.04f, archThickness = 0.11f, depthZ = 0.16f)

        // Fighter-Jet Teardrop Bubble Glass Canopy!
        glass.addSmoothCanopyLoft(
            listOf(
                CanopyStation(-hl * 0.54f, 0.82f, 0.88f, 0.90f, hw * 0.58f, hw * 0.48f, hw * 0.34f, 0.02f),
                CanopyStation(-hl * 0.14f, 0.76f, 1.02f, 1.12f, hw * 0.68f, hw * 0.56f, hw * 0.38f, 0.04f),
                CanopyStation(hl * 0.26f,  0.74f, 1.00f, 1.10f, hw * 0.68f, hw * 0.56f, hw * 0.38f, 0.04f),
                CanopyStation(hl * 0.62f,  0.68f, 0.74f, 0.76f, hw * 0.62f, hw * 0.54f, hw * 0.42f, 0.02f)
            )
        )

        // Iconic Central LMP Dorsal Aero Shark-Fin Stabilizer + Glowing Plasma Spine Strip!
        trim.addSculptedLoft(
            -hl * 0.88f, 0.82f, 1.24f, 0.032f, 0.018f,
            -hl * 0.16f, 0.84f, 1.14f, 0.048f, 0.024f,
            capStart = true, capEnd = true
        )
        accentNeon.addBox(-hl * 0.52f, 1.21f, 0f, hl * 0.68f, 0.032f, 0.042f)

        // Aggressive ground-effect Venturi aero blades, twin front splitter dive-planes & plasma energy conduits
        trim.addBox(hl * 0.96f, gy - 0.01f, 0f, 0.42f, 0.05f, wid * 0.98f)
        accentNeon.addBox(hl * 1.03f, gy + 0.015f, 0f, 0.05f, 0.03f, wid * 0.88f)
        for (side in floatArrayOf(-1f, 1f)) {
            // Side Venturi tunnel intake blades & plasma strip
            trim.addBox(-hl * 0.08f, 0.44f, side * hw * 0.94f, 1.38f, 0.28f, 0.14f)
            trim.addBox(0f, gy - 0.01f, side * hw * 0.98f, len * 0.68f, 0.06f, 0.16f)
            accentNeon.addBox(-hl * 0.04f, gy + 0.045f, side * hw * 1.05f, len * 0.56f, 0.032f, 0.032f)
            // Front splitter carbon canards
            trim.addBox(hl * 0.88f, gy + 0.12f, side * hw * 0.92f, 0.36f, 0.04f, 0.16f)
            // Sleek blade aero mirrors
            body.addBox(hl * 0.34f, 0.84f, side * hw * 1.05f, 0.24f, 0.07f, 0.18f)
        }

        // Deep multi-channel Venturi rear diffuser
        trim.addBox(-hl + 0.06f, gy + 0.08f, 0f, 0.28f, 0.24f, wid * 0.92f)
        for (fz in floatArrayOf(-0.66f, -0.44f, -0.22f, 0f, 0.22f, 0.44f, 0.66f)) {
            trim.addBox(-hl - 0.05f, gy + 0.06f, fz, 0.18f, 0.20f, 0.035f)
        }

        // Dual-Element Swept Hyper-Wing + Sculpted Endplates with Plasma Accent Strips
        val wx = -hl + 0.22f
        for (side in floatArrayOf(-1f, 1f)) {
            trim.addBox(wx + 0.04f, 1.02f, side * 0.50f, 0.22f, 0.34f, 0.045f)
            body.addBox(wx - 0.04f, 1.18f, side * hw * 1.01f, 0.48f, 0.28f, 0.04f)
            accentNeon.addBox(wx - 0.04f, 1.24f, side * hw * 1.035f, 0.42f, 0.032f, 0.025f)
        }
        trim.addAirfoilWing(wx - 0.04f, 1.20f, wid * 1.02f, chordX = 0.40f, thickness = 0.045f, pitchUp = 0.08f)
        trim.addAirfoilWing(wx - 0.12f, 1.06f, wid * 0.90f, chordX = 0.24f, thickness = 0.030f, pitchUp = 0.05f)

        // QUAD Large Round Plasma-Ion Afterburner Rocket Nozzles + Exposed Quantum Core Conduit!
        for (tz in floatArrayOf(-0.56f, -0.22f, 0.22f, 0.56f)) {
            val ty = if (kotlin.math.abs(tz) > 0.35f) 0.48f else 0.56f
            trim.addTaperedCylinderX(-hl - 0.18f, -hl + 0.08f, ty, tz, 0.145f, 0.105f, segments = 16)
            chrome.addTaperedCylinderX(-hl - 0.19f, -hl - 0.08f, ty, tz, 0.132f, 0.112f, segments = 16)
            accentNeon.addTaperedCylinderX(-hl - 0.20f, -hl - 0.12f, ty, tz, 0.095f, 0.068f, segments = 14)
        }
        // Exposed central plasma reactor core cylinders behind the bubble canopy
        for (side in floatArrayOf(-1f, 1f)) {
            chrome.addTaperedCylinderX(-hl * 0.80f, -hl * 0.36f, 0.88f, side * 0.26f, 0.095f, 0.095f, segments = 14)
            accentNeon.addTaperedCylinderX(-hl * 0.76f, -hl * 0.40f, 0.88f, side * 0.26f, 0.102f, 0.102f, segments = 12, capStart = false, capEnd = false)
            // 4 Underside Grav-Ion Hover Thruster Bells
            for (hx in floatArrayOf(hl * 0.54f, -hl * 0.54f)) {
                trim.addCylinderY(hx, gy - 0.09f, gy + 0.02f, side * 0.78f, rBot = 0.14f, rTop = 0.09f, segments = 12)
                accentNeon.addCylinderY(hx, gy - 0.11f, gy - 0.07f, side * 0.78f, rBot = 0.10f, rTop = 0.11f, segments = 12)
            }
        }

        // Sharp Cyber-Fang LED Headlights & Wraparound Afterburner Taillights
        for (side in floatArrayOf(-1f, 1f)) {
            headlights.addBox(hl * 0.88f, 0.46f, side * hw * 0.64f, 0.38f, 0.055f, 0.32f)
            headlights.addBox(hl * 0.96f, 0.34f, side * hw * 0.54f, 0.22f, 0.035f, 0.26f)
            taillights.addBox(-hl - 0.01f, 0.76f, side * hw * 0.68f, 0.08f, 0.075f, 0.46f)
            reverseLights.addBox(-hl - 0.01f, 0.68f, side * hw * 0.30f, 0.06f, 0.045f, 0.14f)
        }
        taillights.addBox(-hl - 0.01f, 0.76f, 0f, 0.07f, 0.045f, wid * 0.84f)
    }

    /**
     * 8. Jesko Absolut — Low-drag 530 km/h Megacar with twin vertical rear aero stabilizer fins & teardrop canopy.
     */
    private fun buildSmoothJeskoAbsolut(
        body: MeshBuilder, glass: MeshBuilder, trim: MeshBuilder, chrome: MeshBuilder,
        headlights: MeshBuilder, taillights: MeshBuilder, reverseLights: MeshBuilder, accentNeon: MeshBuilder,
        len: Float, wid: Float, frontX: Float, rearX: Float, wheelR: Float, trackZ: Float
    ) {
        val hl = len * 0.5f
        val hw = wid * 0.5f
        val gy = 0.19f

        body.addSmoothBodyLoft(
            listOf(
                BodyStation(-hl,         gy + 0.14f, 0.52f, 0.78f, 0.80f, hw * 0.86f, hw * 0.94f, hw * 0.88f, hw * 0.70f, 0.02f),
                BodyStation(-hl * 0.70f, gy,         0.52f, 0.84f, 0.86f, hw * 1.00f, hw * 1.04f, hw * 0.98f, hw * 0.82f, 0.03f),
                BodyStation(-hl * 0.20f, gy,         0.48f, 0.78f, 0.80f, hw * 0.90f, hw * 0.94f, hw * 0.90f, hw * 0.78f, 0.025f),
                BodyStation(hl * 0.35f,  gy,         0.48f, 0.76f, 0.78f, hw * 0.98f, hw * 1.02f, hw * 0.96f, hw * 0.80f, 0.03f),
                BodyStation(hl * 0.76f,  gy,         0.42f, 0.64f, 0.66f, hw * 0.94f, hw * 0.96f, hw * 0.86f, hw * 0.66f, 0.035f),
                BodyStation(hl,          gy + 0.04f, 0.26f, 0.38f, 0.39f, hw * 0.70f, hw * 0.72f, hw * 0.58f, hw * 0.42f, 0.02f)
            )
        )
        addFourWheelArches(body, frontX, rearX, wheelR, trackZ + 0.02f, archThickness = 0.095f, depthZ = 0.14f)

        // Wrap-around fighter-visor cockpit canopy
        glass.addSmoothCanopyLoft(
            listOf(
                CanopyStation(-hl * 0.46f, 0.80f, 0.88f, 0.90f, hw * 0.60f, hw * 0.50f, hw * 0.36f, 0.02f),
                CanopyStation(0.05f,       0.76f, 1.04f, 1.14f, hw * 0.70f, hw * 0.58f, hw * 0.40f, 0.04f),
                CanopyStation(hl * 0.48f,  0.68f, 0.74f, 0.76f, hw * 0.64f, hw * 0.56f, hw * 0.44f, 0.02f)
            )
        )

        // Signature Twin Rear Aero Stabilizer Fins (Jesko Absolut trademark!)
        for (side in floatArrayOf(-1f, 1f)) {
            body.addSculptedLoft(
                -hl * 0.94f, 0.78f, 1.18f, 0.035f, 0.018f,
                -hl * 0.42f, 0.82f, 0.96f, 0.042f, 0.020f,
                capStart = true, capEnd = true
            )
            trim.addBox(-hl * 0.76f, 0.96f, side * hw * 0.52f, 0.86f, 0.34f, 0.055f)
            accentNeon.addBox(-hl * 0.76f, 1.12f, side * hw * 0.52f, 0.78f, 0.028f, 0.062f)
            // Side aero blades & front splitter
            trim.addBox(0f, gy, side * hw * 0.98f, len * 0.68f, 0.06f, 0.14f)
            headlights.addBox(hl * 0.90f, 0.46f, side * hw * 0.64f, 0.34f, 0.055f, 0.34f)
            taillights.addBox(-hl - 0.01f, 0.66f, side * hw * 0.58f, 0.07f, 0.07f, 0.46f)
            reverseLights.addBox(-hl - 0.01f, 0.56f, side * hw * 0.24f, 0.05f, 0.045f, 0.14f)
        }
        trim.addBox(hl * 0.95f, gy, 0f, 0.34f, 0.05f, wid * 0.94f)
        trim.addBox(-hl + 0.04f, gy + 0.08f, 0f, 0.24f, 0.22f, wid * 0.88f)
        chrome.addTaperedCylinderX(-hl - 0.14f, -hl + 0.04f, 0.44f, 0f, 0.16f, 0.13f, segments = 14)
    }

    /**
     * 9. Bolide W16 — Extreme X-theme Track Prototype with roof scoop, massive diffuser & X-signature LEDs.
     */
    private fun buildSmoothBolideW16(
        body: MeshBuilder, glass: MeshBuilder, trim: MeshBuilder, chrome: MeshBuilder,
        headlights: MeshBuilder, taillights: MeshBuilder, reverseLights: MeshBuilder, accentNeon: MeshBuilder,
        len: Float, wid: Float, frontX: Float, rearX: Float, wheelR: Float, trackZ: Float
    ) {
        val hl = len * 0.5f
        val hw = wid * 0.5f
        val gy = 0.17f

        body.addSmoothBodyLoft(
            listOf(
                BodyStation(-hl,         gy + 0.14f, 0.48f, 0.72f, 0.74f, hw * 0.90f, hw * 0.98f, hw * 0.92f, hw * 0.76f, 0.02f),
                BodyStation(-hl * 0.68f, gy,         0.50f, 0.80f, 0.82f, hw * 1.02f, hw * 1.08f, hw * 1.00f, hw * 0.84f, 0.025f),
                BodyStation(-hl * 0.12f, gy,         0.44f, 0.70f, 0.72f, hw * 0.84f, hw * 0.88f, hw * 0.86f, hw * 0.74f, 0.025f),
                BodyStation(hl * 0.42f,  gy,         0.48f, 0.74f, 0.76f, hw * 1.00f, hw * 1.06f, hw * 0.98f, hw * 0.80f, 0.03f),
                BodyStation(hl * 0.82f,  gy,         0.40f, 0.58f, 0.60f, hw * 0.92f, hw * 0.94f, hw * 0.82f, hw * 0.62f, 0.03f),
                BodyStation(hl,          gy + 0.04f, 0.24f, 0.34f, 0.36f, hw * 0.68f, hw * 0.70f, hw * 0.54f, hw * 0.38f, 0.02f)
            )
        )
        addFourWheelArches(body, frontX, rearX, wheelR, trackZ + 0.03f, archThickness = 0.10f, depthZ = 0.16f)

        glass.addSmoothCanopyLoft(
            listOf(
                CanopyStation(-hl * 0.42f, 0.74f, 0.86f, 0.88f, hw * 0.56f, hw * 0.48f, hw * 0.34f, 0.02f),
                CanopyStation(0.08f,       0.72f, 0.98f, 1.06f, hw * 0.64f, hw * 0.54f, hw * 0.36f, 0.035f),
                CanopyStation(hl * 0.50f,  0.64f, 0.70f, 0.72f, hw * 0.58f, hw * 0.50f, hw * 0.38f, 0.02f)
            )
        )

        // Roof airbox scoop & dorsal fin + wide carbon GT track wing
        trim.addBox(-hl * 0.28f, 1.12f, 0f, 0.95f, 0.18f, 0.34f)
        trim.addBox(-hl * 0.68f, 0.94f, 0f, 0.90f, 0.30f, 0.05f)
        trim.addAirfoilWing(-hl + 0.12f, 1.18f, wid * 1.04f, chordX = 0.42f, thickness = 0.045f, pitchUp = 0.09f)
        for (side in floatArrayOf(-1f, 1f)) {
            trim.addBox(-hl + 0.16f, 1.00f, side * 0.52f, 0.18f, 0.36f, 0.045f)
            trim.addBox(-hl + 0.12f, 1.18f, side * hw * 1.04f, 0.46f, 0.28f, 0.04f)
            trim.addBox(0f, gy, side * hw * 1.00f, len * 0.72f, 0.07f, 0.18f)
            headlights.addBox(hl * 0.92f, 0.44f, side * hw * 0.62f, 0.26f, 0.08f, 0.32f)
            taillights.addBox(-hl - 0.01f, 0.60f, side * hw * 0.54f, 0.08f, 0.22f, 0.44f)
            accentNeon.addBox(0f, gy + 0.05f, side * hw * 1.06f, len * 0.58f, 0.03f, 0.03f)
        }
        // Quad central titanium exhaust cluster
        for (ex in listOf(-0.22f to 0.52f, 0.22f to 0.52f, -0.22f to 0.36f, 0.22f to 0.36f)) {
            chrome.addTaperedCylinderX(-hl - 0.12f, -hl + 0.04f, ex.second, ex.first, 0.075f, 0.068f, segments = 10)
        }
        reverseLights.addBox(-hl - 0.01f, 0.30f, 0f, 0.06f, 0.06f, 0.24f)
    }

    /**
     * 10. Apex RX-7 Drift — Widebody JDM Rotary Drift Coupé with curved fastback glass, fender flares & twin-exit titanium cannon exhaust.
     */
    private fun buildSmoothDriftRx7(
        body: MeshBuilder, glass: MeshBuilder, trim: MeshBuilder, chrome: MeshBuilder,
        headlights: MeshBuilder, taillights: MeshBuilder, reverseLights: MeshBuilder, accentNeon: MeshBuilder,
        len: Float, wid: Float, frontX: Float, rearX: Float, wheelR: Float, trackZ: Float
    ) {
        val hl = len * 0.5f
        val hw = wid * 0.5f
        val gy = 0.20f

        body.addSmoothBodyLoft(
            listOf(
                BodyStation(-hl,         gy + 0.06f, 0.52f, 0.78f, 0.80f, hw * 0.90f, hw * 0.96f, hw * 0.92f, hw * 0.78f, 0.025f),
                BodyStation(-hl * 0.66f, gy,         0.52f, 0.82f, 0.84f, hw * 1.00f, hw * 1.04f, hw * 0.98f, hw * 0.84f, 0.03f),
                BodyStation(-hl * 0.12f, gy,         0.48f, 0.78f, 0.80f, hw * 0.94f, hw * 0.98f, hw * 0.94f, hw * 0.82f, 0.03f),
                BodyStation(hl * 0.42f,  gy,         0.48f, 0.74f, 0.76f, hw * 0.98f, hw * 1.02f, hw * 0.96f, hw * 0.80f, 0.03f),
                BodyStation(hl * 0.84f,  gy,         0.42f, 0.62f, 0.64f, hw * 0.94f, hw * 0.96f, hw * 0.88f, hw * 0.72f, 0.03f),
                BodyStation(hl,          gy + 0.04f, 0.30f, 0.44f, 0.46f, hw * 0.80f, hw * 0.82f, hw * 0.72f, hw * 0.58f, 0.02f)
            )
        )
        addFourWheelArches(body, frontX, rearX, wheelR, trackZ + 0.04f, archThickness = 0.11f, depthZ = 0.15f)

        glass.addSmoothCanopyLoft(
            listOf(
                CanopyStation(-hl * 0.64f, 0.80f, 0.86f, 0.88f, hw * 0.68f, hw * 0.58f, hw * 0.46f, 0.02f),
                CanopyStation(-hl * 0.18f, 0.78f, 1.12f, 1.22f, hw * 0.78f, hw * 0.66f, hw * 0.50f, 0.04f),
                CanopyStation(hl * 0.24f,  0.76f, 1.10f, 1.20f, hw * 0.76f, hw * 0.64f, hw * 0.48f, 0.04f),
                CanopyStation(hl * 0.56f,  0.70f, 0.76f, 0.78f, hw * 0.72f, hw * 0.62f, hw * 0.50f, 0.02f)
            )
        )

        // Front intercooler mouth, JDM drift skirts, ducktail & angled cannon exhausts
        trim.addBox(hl - 0.02f, 0.34f, 0f, 0.12f, 0.20f, wid * 0.54f)
        chrome.addBox(hl - 0.01f, 0.34f, 0f, 0.08f, 0.16f, wid * 0.44f)
        trim.addBox(hl * 0.96f, gy, 0f, 0.26f, 0.05f, wid * 0.96f)
        for (side in floatArrayOf(-1f, 1f)) {
            trim.addBox(0f, gy, side * hw * 0.98f, len * 0.66f, 0.08f, 0.14f)
            chrome.addTaperedCylinderX(-hl - 0.16f, -hl + 0.04f, 0.26f, side * 0.56f, 0.075f, 0.068f, segments = 10)
            headlights.addBox(hl * 0.90f, 0.56f, side * hw * 0.62f, 0.24f, 0.08f, 0.34f)
            taillights.addBox(-hl - 0.01f, 0.66f, side * hw * 0.56f, 0.07f, 0.10f, 0.50f)
            reverseLights.addBox(-hl - 0.01f, 0.66f, side * hw * 0.18f, 0.06f, 0.07f, 0.16f)
            accentNeon.addBox(hl * 0.98f, 0.28f, side * hw * 0.68f, 0.05f, 0.035f, 0.24f)
        }
    }

    /**
     * 11. Cybertruck Mars — Iconic Angular Armored Stainless-Steel Exoskeleton Pickup with full-width LED blades & vault bed!
     */
    private fun buildCybertruckMars(
        body: MeshBuilder, glass: MeshBuilder, trim: MeshBuilder, chrome: MeshBuilder,
        headlights: MeshBuilder, taillights: MeshBuilder, reverseLights: MeshBuilder, accentNeon: MeshBuilder,
        len: Float, wid: Float, frontX: Float, rearX: Float, wheelR: Float, trackZ: Float
    ) {
        val hl = len * 0.5f
        val hw = wid * 0.5f
        val gy = 0.34f

        // Iconic triangular armored wedge silhouette!
        body.addSmoothBodyLoft(
            listOf(
                BodyStation(-hl,         gy + 0.10f, 0.84f, 1.24f, 1.26f, hw * 0.94f, hw * 0.98f, hw * 0.94f, hw * 0.88f, 0.01f),
                BodyStation(-hl * 0.42f, gy,         0.86f, 1.44f, 1.48f, hw * 0.96f, hw * 1.00f, hw * 0.94f, hw * 0.86f, 0.01f),
                BodyStation(0.16f,       gy,         0.90f, 1.72f, 1.76f, hw * 0.96f, hw * 1.00f, hw * 0.92f, hw * 0.78f, 0.01f),
                BodyStation(hl * 0.56f,  gy,         0.82f, 1.28f, 1.30f, hw * 0.96f, hw * 1.00f, hw * 0.94f, hw * 0.86f, 0.01f),
                BodyStation(hl,          gy + 0.12f, 0.72f, 0.98f, 1.00f, hw * 0.90f, hw * 0.94f, hw * 0.88f, hw * 0.82f, 0.01f)
            )
        )

        // Armored matte-black trapezoidal wheel fender flares & rock sliders
        for (side in floatArrayOf(-1f, 1f)) {
            trim.addBox(frontX, wheelR + 0.16f, side * hw * 1.01f, wheelR * 2.4f, 0.42f, 0.16f)
            trim.addBox(rearX, wheelR + 0.16f, side * hw * 1.01f, wheelR * 2.4f, 0.42f, 0.16f)
            trim.addBox(0f, gy, side * hw * 1.00f, len * 0.58f, 0.16f, 0.18f)
            // Side armored tinted windows
            glass.addBox(0.08f, 1.32f, side * hw * 0.94f, 2.05f, 0.34f, 0.06f)
        }
        // Massive flat sloped panoramic windshield & tonneau vault cover
        glass.addSculptedLoft(
            0.16f, 1.48f, 1.75f, hw * 0.80f, hw * 0.76f,
            hl * 0.62f, 1.18f, 1.27f, hw * 0.86f, hw * 0.82f,
            capStart = false, capEnd = false
        )
        trim.addBox(-hl * 0.56f, 1.28f, 0f, hl * 0.82f, 0.08f, wid * 0.82f)
        trim.addBox(hl + 0.02f, gy + 0.08f, 0f, 0.18f, 0.24f, wid * 0.98f)
        trim.addBox(-hl - 0.02f, gy + 0.10f, 0f, 0.18f, 0.24f, wid * 0.98f)

        // Signature razor full-width Cybertruck front & rear LED light bars + roof Mars lightbar!
        headlights.addBox(hl + 0.01f, 0.96f, 0f, 0.08f, 0.075f, wid * 0.92f)
        accentNeon.addBox(0.24f, 1.78f, 0f, 0.12f, 0.06f, wid * 0.74f)
        taillights.addBox(-hl - 0.01f, 1.20f, 0f, 0.08f, 0.075f, wid * 0.92f)
        reverseLights.addBox(-hl - 0.01f, 1.06f, 0f, 0.07f, 0.055f, wid * 0.34f)
    }
}
