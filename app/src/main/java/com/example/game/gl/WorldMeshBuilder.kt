package com.example.game.gl

import com.example.game.world.BuildingArchetype
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pre-baked batched 3D architectural archetype (unit-scaled in X/Y/Z: width=1, height=1, depth=1).
 * Reduces each detailed skyscraper from 60 draw calls down to 2-3 draw calls -> locked 60 FPS!
 */
data class BuildingArchetypeMesh(
    val wallMesh: GlMesh,
    val trimMesh: GlMesh,
    val neonMesh: GlMesh?
)

data class WorldPropsBundle(
    val archetypes: Map<BuildingArchetype, BuildingArchetypeMesh>,
    val curvedMegaRampDeck: GlMesh,
    val curvedMegaRampRails: GlMesh,
    val stuntLoopDeck: GlMesh,
    val stuntLoopNeon: GlMesh,
    val pineTrunkMesh: GlMesh,
    val pineFoliageMesh: GlMesh,
    val tvTowerBodyMesh: GlMesh,
    val tvTowerNeonMesh: GlMesh,
    val raceGateFrameMesh: GlMesh,
    val raceGateBannerMesh: GlMesh,
    val radarTowerMesh: GlMesh,
    val policeHeliBodyMesh: GlMesh,
    val policeHeliGlassMesh: GlMesh,
    val policeHeliRotorMesh: GlMesh,
    val policeLightbarRedMesh: GlMesh,
    val policeLightbarBlueMesh: GlMesh
)

/**
 * Builds all high-detail 3D world landmarks, batched building archetypes, stunt mega-ramps,
 * giant 360° neon loops, pine trees, TV spire, Race Start Gate, and Police Helicopter meshes ONCE at startup.
 */
object WorldMeshBuilder {

    fun buildAll(): WorldPropsBundle {
        val archetypes = mapOf(
            BuildingArchetype.GLASS_SKYSCRAPER to buildGlassSkyscraperArchetype(),
            BuildingArchetype.TWIN_NEON_TOWER to buildTwinNeonTowerArchetype(),
            BuildingArchetype.MIDTOWN_RESIDENTIAL to buildMidtownResidentialArchetype(),
            BuildingArchetype.MODERN_OFFICE to buildModernOfficeArchetype(),
            BuildingArchetype.AIRPORT_HANGAR to buildAirportHangarArchetype()
        )
        val (rampDeck, rampRails) = buildCurvedMegaRamp()
        val (loopDeck, loopNeon) = buildStuntLoop360()
        val (pineTrunk, pineFoliage) = buildPineTree()
        val (tvBody, tvNeon) = buildTvBroadcastTower()
        val (gateFrame, gateBanner) = buildRaceStartGate()
        val radar = buildRadarTower()
        val (heliBody, heliGlass, heliRotor) = buildPoliceHelicopter()
        val (barRed, barBlue) = buildPoliceLightbars()

        return WorldPropsBundle(
            archetypes = archetypes,
            curvedMegaRampDeck = rampDeck,
            curvedMegaRampRails = rampRails,
            stuntLoopDeck = loopDeck,
            stuntLoopNeon = loopNeon,
            pineTrunkMesh = pineTrunk,
            pineFoliageMesh = pineFoliage,
            tvTowerBodyMesh = tvBody,
            tvTowerNeonMesh = tvNeon,
            raceGateFrameMesh = gateFrame,
            raceGateBannerMesh = gateBanner,
            radarTowerMesh = radar,
            policeHeliBodyMesh = heliBody,
            policeHeliGlassMesh = heliGlass,
            policeHeliRotorMesh = heliRotor,
            policeLightbarRedMesh = barRed,
            policeLightbarBlueMesh = barBlue
        )
    }

    /**
     * 1. Sleek Glass Skyscraper with setback upper penthouse tier, corner pilasters, roof slab & HVAC units
     * (All merged into 2 meshes = 2 draw calls total!)
     */
    private fun buildGlassSkyscraperArchetype(): BuildingArchetypeMesh {
        val wall = MeshBuilder(1024).apply {
            // Main tower shaft (Y: 0.0 -> 0.80)
            addBoxSideWalls(0f, 0.40f, 0f, 1.0f, 0.80f, 1.0f)
            // Stepped penthouse crown (Y: 0.80 -> 1.0)
            addBoxSideWalls(0f, 0.90f, 0f, 0.72f, 0.20f, 0.72f)
        }.build()

        val trim = MeshBuilder(2048).apply {
            // Ground podium slab + cornice ledge
            addBox(0f, 0.05f, 0f, 1.04f, 0.10f, 1.04f)
            addBox(0f, 0.80f, 0f, 1.03f, 0.025f, 1.03f)
            // Roof cap & mechanical penthouse box + spire antenna
            addBox(0f, 1.005f, 0f, 0.75f, 0.025f, 0.75f)
            addBox(0f, 1.04f, 0f, 0.34f, 0.06f, 0.34f)
            addCylinderY(0f, 1.07f, 1.24f, 0f, 0.025f, 0.008f, segments = 6)
            // 4 sleek vertical structural corner columns
            for (sx in floatArrayOf(-0.49f, 0.49f)) {
                for (sz in floatArrayOf(-0.49f, 0.49f)) {
                    addBox(sx, 0.40f, sz, 0.06f, 0.80f, 0.06f)
                }
            }
        }.build()

        val neon = MeshBuilder(512).apply {
            // Glowing vertical corner edge strips & roof crown halo (matches user's screenshots!)
            addBox(0f, 0.995f, 0.37f, 0.74f, 0.018f, 0.022f)
            addBox(0f, 0.995f, -0.37f, 0.74f, 0.018f, 0.022f)
            addBox(0.37f, 0.995f, 0f, 0.022f, 0.018f, 0.74f)
            addBox(-0.37f, 0.995f, 0f, 0.022f, 0.018f, 0.74f)
            addBox(0.51f, 0.42f, 0.51f, 0.028f, 0.76f, 0.028f)
            addBox(-0.51f, 0.42f, -0.51f, 0.028f, 0.76f, 0.028f)
        }.build()

        return BuildingArchetypeMesh(wall, trim, neon)
    }

    /**
     * 2. Iconic Twin-Crown Neon Tower (like the sleek red/cyan-lined glass towers in the screenshot!)
     */
    private fun buildTwinNeonTowerArchetype(): BuildingArchetypeMesh {
        val wall = MeshBuilder(1024).apply {
            addBoxSideWalls(0f, 0.50f, 0f, 0.98f, 1.0f, 0.98f)
        }.build()

        val trim = MeshBuilder(1536).apply {
            addBox(0f, 0.04f, 0f, 1.05f, 0.08f, 1.05f)
            addBox(0f, 1.01f, 0f, 1.02f, 0.03f, 1.02f)
            // Rooftop parapet & glass skylight ribs
            addBox(0f, 1.045f, 0.48f, 1.02f, 0.04f, 0.05f)
            addBox(0f, 1.045f, -0.48f, 1.02f, 0.04f, 0.05f)
            addBox(0.48f, 1.045f, 0f, 0.05f, 0.04f, 1.02f)
            addBox(-0.48f, 1.045f, 0f, 0.05f, 0.04f, 1.02f)
            // Mid-height architectural belt band
            addBox(0f, 0.52f, 0f, 1.02f, 0.03f, 1.02f)
        }.build()

        val neon = MeshBuilder(512).apply {
            // Iconic vertical neon edge ribbons along all 4 corners + top rim
            for (sx in floatArrayOf(-0.50f, 0.50f)) {
                for (sz in floatArrayOf(-0.50f, 0.50f)) {
                    addBox(sx, 0.52f, sz, 0.032f, 0.94f, 0.032f)
                }
            }
            addBox(0f, 1.02f, 0.50f, 1.02f, 0.022f, 0.024f)
            addBox(0f, 1.02f, -0.50f, 1.02f, 0.022f, 0.024f)
            addBox(0.50f, 1.02f, 0f, 0.024f, 0.022f, 1.02f)
            addBox(-0.50f, 1.02f, 0f, 0.024f, 0.022f, 1.02f)
        }.build()

        return BuildingArchetypeMesh(wall, trim, neon)
    }

    /**
     * 3. Midtown Residential Building with cornice ledges, balconies & rooftop water tank.
     */
    private fun buildMidtownResidentialArchetype(): BuildingArchetypeMesh {
        val wall = MeshBuilder(1024).apply {
            addBoxSideWalls(0f, 0.50f, 0f, 1.0f, 1.0f, 1.0f)
        }.build()

        val trim = MeshBuilder(1536).apply {
            addBox(0f, 0.05f, 0f, 1.04f, 0.10f, 1.04f)
            addBox(0f, 0.36f, 0f, 1.03f, 0.03f, 1.03f)
            addBox(0f, 0.68f, 0f, 1.03f, 0.03f, 1.03f)
            addBox(0f, 1.015f, 0f, 1.05f, 0.04f, 1.05f)
            // Rooftop stairwell & water tank
            addBox(-0.22f, 1.08f, -0.18f, 0.28f, 0.12f, 0.28f)
            addCylinderY(0.24f, 1.04f, 1.18f, 0.20f, 0.11f, 0.11f, segments = 8)
        }.build()

        return BuildingArchetypeMesh(wall, trim, null)
    }

    /**
     * 4. Modern Stepped Office Cube.
     */
    private fun buildModernOfficeArchetype(): BuildingArchetypeMesh {
        val wall = MeshBuilder(1024).apply {
            addBoxSideWalls(0f, 0.34f, 0f, 1.0f, 0.68f, 1.0f)
            addBoxSideWalls(0.10f, 0.84f, 0f, 0.76f, 0.32f, 0.82f)
        }.build()

        val trim = MeshBuilder(1024).apply {
            addBox(0f, 0.04f, 0f, 1.04f, 0.08f, 1.04f)
            addBox(0f, 0.69f, 0f, 1.03f, 0.03f, 1.03f)
            addBox(0.10f, 1.01f, 0f, 0.79f, 0.03f, 0.85f)
        }.build()

        val neon = MeshBuilder(256).apply {
            addBox(0.10f, 1.00f, 0.42f, 0.78f, 0.02f, 0.025f)
            addBox(0.10f, 1.00f, -0.42f, 0.78f, 0.02f, 0.025f)
        }.build()

        return BuildingArchetypeMesh(wall, trim, neon)
    }

    /**
     * 5. Airport / Military Aviation Hangar with vaulted ribbed roof & large open bay frame.
     */
    private fun buildAirportHangarArchetype(): BuildingArchetypeMesh {
        val wall = MeshBuilder(1024).apply {
            addBoxSideWalls(0f, 0.38f, 0f, 1.0f, 0.76f, 1.0f)
        }.build()

        val trim = MeshBuilder(1536).apply {
            // Vaulted cylindrical hangar roof crown
            addSculptedLoft(
                -0.52f, 0.74f, 0.98f, 0.52f, 0.34f,
                0.52f, 0.74f, 0.98f, 0.52f, 0.34f,
                capStart = true, capEnd = true
            )
            // Structural roof ribs
            for (rx in floatArrayOf(-0.35f, 0f, 0.35f)) {
                addBox(rx, 0.99f, 0f, 0.04f, 0.05f, 0.72f)
            }
        }.build()

        return BuildingArchetypeMesh(wall, trim, null)
    }

    /**
     * Smooth 8-segment curved Mega-Ramp (unit length=1 along X [-0.5..0.5], height=1 along Y [0..1], width=1 along Z [-0.5..0.5])
     * with glowing neon side guide rails matching the blue Stunt Park mega-ramps in the video!
     */
    private fun buildCurvedMegaRamp(): Pair<GlMesh, GlMesh> {
        val deck = MeshBuilder(2048)
        val rails = MeshBuilder(1024)
        val segs = 8

        for (i in 0 until segs) {
            val t0 = i.toFloat() / segs
            val t1 = (i + 1).toFloat() / segs
            val x0 = -0.5f + t0
            val x1 = -0.5f + t1
            val y0 = t0 * 0.22f + t0 * t0 * 0.78f
            val y1 = t1 * 0.22f + t1 * t1 * 0.78f

            // Curved riding surface deck
            deck.addQuad(
                x0, y0, 0.5f, t0, 0f,
                x1, y1, 0.5f, t1, 0f,
                x1, y1, -0.5f, t1, 1f,
                x0, y0, -0.5f, t0, 1f
            )
            // Solid side support walls down to ground
            deck.addQuad(
                x0, 0f, 0.5f, t0, 1f,
                x1, 0f, 0.5f, t1, 1f,
                x1, y1, 0.5f, t1, 0f,
                x0, y0, 0.5f, t0, 0f
            )
            deck.addQuad(
                x1, 0f, -0.5f, t1, 1f,
                x0, 0f, -0.5f, t0, 1f,
                x0, y0, -0.5f, t0, 0f,
                x1, y1, -0.5f, t1, 0f
            )

            // Glowing neon safety rails along both edges
            for (side in floatArrayOf(-0.49f, 0.49f)) {
                rails.addQuad(
                    x0, y0, side, 0f, 0f,
                    x1, y1, side, 1f, 0f,
                    x1, y1 + 0.06f, side, 1f, 1f,
                    x0, y0 + 0.06f, side, 0f, 1f
                )
            }
        }
        // Solid vertical back wall
        deck.addQuad(0.5f, 0f, -0.5f, 0f, 1f, 0.5f, 1f, -0.5f, 0f, 0f, 0.5f, 1f, 0.5f, 1f, 0f, 0.5f, 0f, 0.5f, 1f, 1f)
        return deck.build() to rails.build()
    }

    /**
     * Giant 360° Neon Stunt Loop (unit radius=1, width=1 along Z, resting on Y=0..2)
     * directly inspired by the massive red/cyan loop in the user's video!
     */
    private fun buildStuntLoop360(): Pair<GlMesh, GlMesh> {
        val deck = MeshBuilder(4096)
        val neon = MeshBuilder(2048)
        val segs = 24
        val thickness = 0.11f

        for (i in 0 until segs) {
            val a0 = (-PI / 2.0 + (i.toDouble() / segs) * 2.0 * PI).toFloat()
            val a1 = (-PI / 2.0 + ((i + 1).toDouble() / segs) * 2.0 * PI).toFloat()
            val zOff0 = (i.toFloat() / segs - 0.5f) * 0.45f
            val zOff1 = ((i + 1).toFloat() / segs - 0.5f) * 0.45f

            val ix0 = cos(a0); val iy0 = 1.0f + sin(a0)
            val ix1 = cos(a1); val iy1 = 1.0f + sin(a1)
            val ox0 = cos(a0) * (1f + thickness); val oy0 = 1.0f + sin(a0) * (1f + thickness)
            val ox1 = cos(a1) * (1f + thickness); val oy1 = 1.0f + sin(a1) * (1f + thickness)

            val hw = 0.5f
            // Inner driving deck
            deck.addQuad(
                ix0, iy0, zOff0 + hw, 0f, 0f,
                ix1, iy1, zOff1 + hw, 1f, 0f,
                ix1, iy1, zOff1 - hw, 1f, 1f,
                ix0, iy0, zOff0 - hw, 0f, 1f
            )
            // Outer structural shell
            deck.addQuad(
                ox1, oy1, zOff1 + hw, 1f, 0f,
                ox0, oy0, zOff0 + hw, 0f, 0f,
                ox0, oy0, zOff0 - hw, 0f, 1f,
                ox1, oy1, zOff1 - hw, 1f, 1f
            )
            // Glowing neon edge ribbons on both sides of the giant loop!
            for (s in floatArrayOf(-hw, hw)) {
                neon.addQuad(
                    ix0, iy0, zOff0 + s, 0f, 0f,
                    ix1, iy1, zOff1 + s, 1f, 0f,
                    ox1, oy1, zOff1 + s, 1f, 1f,
                    ox0, oy0, zOff0 + s, 0f, 1f
                )
            }
        }
        return deck.build() to neon.build()
    }

    /**
     * Multi-tier realistic Pine Tree (trunk + 3 stacked evergreen bough cones = only 2 draw calls!)
     */
    private fun buildPineTree(): Pair<GlMesh, GlMesh> {
        val trunk = MeshBuilder(256).apply {
            addCylinderY(0f, 0f, 0.34f, 0f, 0.14f, 0.08f, segments = 6)
        }.build()

        val foliage = MeshBuilder(1536).apply {
            val tiers = listOf(
                Triple(0.22f, 0.58f, 0.56f),
                Triple(0.46f, 0.80f, 0.42f),
                Triple(0.68f, 1.00f, 0.26f)
            )
            val segs = 7
            val step = (2.0 * PI / segs).toFloat()
            for ((yBot, yTop, rad) in tiers) {
                for (i in 0 until segs) {
                    val a0 = i * step; val a1 = (i + 1) * step
                    addTriangle(
                        cos(a1) * rad, yBot, sin(a1) * rad, 1f, 1f,
                        cos(a0) * rad, yBot, sin(a0) * rad, 0f, 1f,
                        0f, yTop, 0f, 0.5f, 0f
                    )
                }
            }
        }.build()

        return trunk to foliage
    }

    /**
     * Iconic Tall TV Broadcast Spire (just like the Berlin/Ostankino-style tower visible in the user's screenshot!)
     */
    private fun buildTvBroadcastTower(): Pair<GlMesh, GlMesh> {
        val body = MeshBuilder(2048).apply {
            // Wide concrete base plinth
            addCylinderY(0f, 0f, 10f, 0f, 10f, 6.5f, segments = 10)
            // Tapered tall concrete shaft (10m -> 95m)
            addCylinderY(0f, 10f, 95f, 0f, 5.2f, 2.6f, segments = 10)
            // Panoramic Observation Deck Pod (84m -> 96m)
            addCylinderY(0f, 82f, 88f, 0f, 3.0f, 11.5f, segments = 12)
            addCylinderY(0f, 88f, 95f, 0f, 11.5f, 11.5f, segments = 12)
            addCylinderY(0f, 95f, 100f, 0f, 11.5f, 3.0f, segments = 12)
            // Upper antenna spire (100m -> 152m)
            addCylinderY(0f, 100f, 152f, 0f, 1.4f, 0.25f, segments = 8)
        }.build()

        val neon = MeshBuilder(512).apply {
            addCylinderY(0f, 90f, 93.2f, 0f, 11.9f, 11.9f, segments = 12)
            addCylinderY(0f, 148f, 154f, 0f, 0.7f, 0.4f, segments = 8)
        }.build()

        return body to neon
    }

    /**
     * Race Start Gate Gantry ("ГОНКА" arch from screenshot!)
     */
    private fun buildRaceStartGate(): Pair<GlMesh, GlMesh> {
        val frame = MeshBuilder(1024).apply {
            addBox(-11f, 5.5f, 0f, 1.4f, 11f, 1.4f)
            addBox(11f, 5.5f, 0f, 1.4f, 11f, 1.4f)
            addBox(0f, 10.6f, 0f, 24f, 2.4f, 1.8f)
            addBox(0f, 13.0f, 0f, 12f, 2.4f, 1.4f)
        }.build()

        val banner = MeshBuilder(512).apply {
            addBox(0f, 9.2f, 0f, 21.5f, 0.45f, 2.0f)
            addBox(0f, 12.8f, 0.8f, 11.2f, 1.8f, 0.15f)
            addBox(0f, 12.8f, -0.8f, 11.2f, 1.8f, 0.15f)
        }.build()

        return frame to banner
    }

    /**
     * Airport / Military Control & Radar Dome Tower.
     */
    private fun buildRadarTower(): GlMesh {
        return MeshBuilder(1024).apply {
            addCylinderY(0f, 0f, 24f, 0f, 3.6f, 2.4f, segments = 8)
            addCylinderY(0f, 24f, 30f, 0f, 5.4f, 6.2f, segments = 10)
            addCylinderY(0f, 30f, 33f, 0f, 6.2f, 1.5f, segments = 10)
            // White radar radome sphere-ish cap
            addCylinderY(0f, 33f, 38f, 0f, 2.8f, 1.6f, segments = 8)
        }.build()
    }

    /**
     * Detailed 3D Police Pursuit Helicopter (fuselage, tail boom, skids, tinted canopy, spinning rotor blades).
     */
    private fun buildPoliceHelicopter(): Triple<GlMesh, GlMesh, GlMesh> {
        val body = MeshBuilder(2048).apply {
            // Main fuselage cabin
            addBox(0f, 0f, 0f, 4.8f, 1.7f, 2.1f)
            addBox(2.8f, -0.25f, 0f, 1.4f, 1.0f, 1.6f)
            // Tail boom + vertical tail fin + horizontal stabilizer
            addBox(-5.0f, 0.25f, 0f, 5.4f, 0.55f, 0.48f)
            addBox(-7.4f, 0.95f, 0f, 1.1f, 1.8f, 0.22f)
            addBox(-6.0f, 0.25f, 0f, 0.65f, 0.14f, 2.4f)
            // Landing skids & struts
            for (s in floatArrayOf(-1.15f, 1.15f)) {
                addBox(0.2f, -1.45f, s, 4.4f, 0.16f, 0.16f)
                addBox(1.2f, -1.05f, s * 0.85f, 0.16f, 0.85f, 0.16f)
                addBox(-1.1f, -1.05f, s * 0.85f, 0.16f, 0.85f, 0.16f)
            }
            // Main rotor mast hub
            addCylinderY(0f, 0.85f, 1.55f, 0f, 0.22f, 0.18f, segments = 8)
        }.build()

        val glass = MeshBuilder(512).apply {
            addBox(1.85f, 0.18f, 0f, 2.1f, 1.15f, 1.92f)
        }.build()

        val rotor = MeshBuilder(512).apply {
            // 4-blade cross main rotor spanning 11 meters!
            addBox(0f, 1.55f, 0f, 11.2f, 0.08f, 0.36f)
            addBox(0f, 1.55f, 0f, 0.36f, 0.08f, 11.2f)
        }.build()

        return Triple(body, glass, rotor)
    }

    private fun buildPoliceLightbars(): Pair<GlMesh, GlMesh> {
        val red = MeshBuilder(256).apply {
            addBox(0f, 0f, -0.34f, 0.24f, 0.15f, 0.58f)
        }.build()
        val blue = MeshBuilder(256).apply {
            addBox(0f, 0f, 0.34f, 0.24f, 0.15f, 0.58f)
        }.build()
        return red to blue
    }
}
