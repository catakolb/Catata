package com.example.game.gl

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import androidx.compose.ui.graphics.Color
import com.example.data.BodykitStyle
import com.example.data.CarBodyStyle
import com.example.data.CarCatalog
import com.example.data.CarCustomization
import com.example.data.PaintFinish
import com.example.data.SpoilerStyle
import com.example.data.UnderglowStyle
import com.example.game.ActiveOverlay
import com.example.game.ActiveScreen
import com.example.game.CameraMode
import com.example.game.DrivingViewModel
import com.example.game.GraphicsQuality
import com.example.game.PoliceUnitType
import com.example.game.WeatherMode
import com.example.game.sim.ParticleKind
import com.example.game.sim.PoliceUnit
import com.example.game.world.Building
import com.example.game.world.BuildingArchetype
import com.example.game.world.CityBlock
import com.example.game.world.CityWorld
import com.example.game.world.DistrictType
import com.example.game.world.HighwayArch
import com.example.game.world.LandmarkPropType
import com.example.game.world.StuntLoopProp
import com.example.game.world.StuntRamp
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Locked 60 FPS Hardware-Accelerated OpenGL ES 2.0 3D Open-World Renderer:
 * - Pre-baked 2-3 draw-call skyscraper archetypes + camera frustum culling
 * - Adaptive 1024px 4-tap PCF soft shadows (skipped on 60 FPS Performance tier)
 * - Bright vibrant daylight sky, concrete Stunt Park Plaza, curved mega-ramps, 360° neon loops,
 *   TV broadcast tower, Race Start Gate, airport radar/runway, and pine forests
 * - Full 3D Garage customization (11 cars, Military Camo / Chrome, Spoilers, Bodykits, Neon Rims, Underglow)
 * - Full 3D Police Pursuit fleet (Interceptors, SUVs, Supercars, Helicopters with searchlights, Flying Police Teslas)
 * - Free 360° touch-drag camera orbit in both Driving and Garage Showroom modes
 */
class City3DRenderer(
    private val viewModel: DrivingViewModel,
    private val gyroSteerProvider: () -> Float,
    private val onImpactHaptic: (Float) -> Unit,
    private val onAudioTelemetry: (rpm: Float, throttle: Float, slip: Float, nitro: Boolean, horn: Boolean, coldGas: Boolean) -> Unit
) : GLSurfaceView.Renderer {

    private lateinit var litShader: LitShaderProgram
    private lateinit var shadowDepthShader: ShadowDepthShader
    private lateinit var atmosphericSkyShader: AtmosphericSkyShader
    private lateinit var skyShader: SkyAndEffectShader
    private lateinit var textures: ProceduralTextures

    private val SHADOW_MAP_SIZE = 1024
    private var shadowFboId = 0
    private var shadowTexId = 0
    private var shadowDepthRbId = 0
    private var shadowFboReady = false

    // Shared 3D meshes built once at startup
    private lateinit var unitQuad: GlMesh
    private lateinit var unitBox: GlMesh
    private lateinit var skyDome: GlMesh
    private lateinit var nitroFlameMesh: GlMesh
    private lateinit var headlightConeMesh: GlMesh
    private lateinit var shockRingMesh: GlMesh
    private lateinit var gpsBeamMesh: GlMesh
    private lateinit var lampPostMesh: GlMesh
    private lateinit var spawnRingMesh: GlMesh

    private lateinit var worldProps: WorldPropsBundle
    private lateinit var wheelMeshes: DetailedWheelMeshes
    private lateinit var attachments: GarageAttachmentMeshes
    private val playerCarModels = HashMap<CarBodyStyle, DetailedCarModel>()

    // Reusable matrices (zero per-frame heap allocations!)
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val wheelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val lightProjMatrix = FloatArray(16)
    private val lightViewMatrix = FloatArray(16)
    private val lightViewProjMatrix = FloatArray(16)
    private val lightMvpMatrix = FloatArray(16)

    // Reusable block list for culling & shadow pass
    private val visibleBlocks = ArrayList<CityBlock>(36)

    private var viewportW = 1280
    private var viewportH = 720
    private var lastFrameNanos = 0L

    // Camera state
    private var camYaw = 0f
    private var camPosX = 76f
    private var camPosY = 3.2f
    private var camPosZ = 64f
    private var camLookX = 90f
    private var camLookY = 1.2f
    private var camLookZ = 64f
    private var camFwdX = 1f
    private var camFwdZ = 0f
    private var currentFov = 62f
    private var cameraInitialized = false

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)
        GLES20.glClearColor(0.28f, 0.58f, 0.84f, 1f)

        litShader = LitShaderProgram()
        shadowDepthShader = ShadowDepthShader()
        atmosphericSkyShader = AtmosphericSkyShader()
        skyShader = SkyAndEffectShader()
        textures = ProceduralTextures()
        initShadowMapFbo()

        buildSharedMeshes()
        worldProps = WorldMeshBuilder.buildAll()
        wheelMeshes = CarMeshBuilder.buildWheelMeshes()
        attachments = CarMeshBuilder.buildGarageAttachments()
        CarBodyStyle.entries.forEach { style ->
            playerCarModels[style] = CarMeshBuilder.buildPlayerCarModel(style)
        }

        lastFrameNanos = System.nanoTime()
        cameraInitialized = false
    }

    private fun initShadowMapFbo() {
        val fbos = IntArray(1)
        val texs = IntArray(1)
        val rbs = IntArray(1)

        GLES20.glGenTextures(1, texs, 0)
        shadowTexId = texs[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowTexId)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
            SHADOW_MAP_SIZE, SHADOW_MAP_SIZE, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
        )
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        GLES20.glGenRenderbuffers(1, rbs, 0)
        shadowDepthRbId = rbs[0]
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, shadowDepthRbId)
        GLES20.glRenderbufferStorage(
            GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16,
            SHADOW_MAP_SIZE, SHADOW_MAP_SIZE
        )

        GLES20.glGenFramebuffers(1, fbos, 0)
        shadowFboId = fbos[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, shadowFboId)
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D, shadowTexId, 0
        )
        GLES20.glFramebufferRenderbuffer(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT,
            GLES20.GL_RENDERBUFFER, shadowDepthRbId
        )
        shadowFboReady = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewportW, viewportH)
    }

    private fun buildSharedMeshes() {
        unitQuad = MeshBuilder(16).apply {
            addQuad(-0.5f, 0f, 0.5f, 0f, 1f, 0.5f, 0f, 0.5f, 1f, 1f, 0.5f, 0f, -0.5f, 1f, 0f, -0.5f, 0f, -0.5f, 0f, 0f)
        }.build()

        unitBox = MeshBuilder(64).apply {
            addBox(0f, 0f, 0f, 1f, 1f, 1f)
        }.build()

        // Smooth 3D atmospheric sky dome
        skyDome = MeshBuilder(2400).apply {
            val rings = 8
            val segs = 16
            val r = 680f
            for (ri in 0 until rings) {
                val phi0 = (-0.15f + (ri.toFloat() / rings) * (PI.toFloat() * 0.5f + 0.15f))
                val phi1 = (-0.15f + ((ri + 1).toFloat() / rings) * (PI.toFloat() * 0.5f + 0.15f))
                val y0 = sin(phi0) * r; val rad0 = cos(phi0) * r
                val y1 = sin(phi1) * r; val rad1 = cos(phi1) * r
                val v0 = (ri.toFloat() / rings).coerceIn(0f, 1f)
                val v1 = ((ri + 1).toFloat() / rings).coerceIn(0f, 1f)
                for (si in 0 until segs) {
                    val t0 = (si.toFloat() / segs) * 2f * PI.toFloat()
                    val t1 = ((si + 1).toFloat() / segs) * 2f * PI.toFloat()
                    addQuad(
                        cos(t0) * rad0, y0, sin(t0) * rad0, 0f, v0,
                        cos(t0) * rad1, y1, sin(t0) * rad1, 0f, v1,
                        cos(t1) * rad1, y1, sin(t1) * rad1, 1f, v1,
                        cos(t1) * rad0, y0, sin(t1) * rad0, 1f, v0
                    )
                }
            }
        }.build()

        // Glowing thruster & nitro flame cone pointing along -X
        nitroFlameMesh = MeshBuilder(128).apply {
            addTriangle(0f, 0.12f, 0f, 0f, 0f, -1.6f, 0f, 0f, 1f, 1f, 0f, -0.12f, 0f, 0f, 0f)
            addTriangle(0f, 0f, 0.12f, 0f, 0f, -1.6f, 0f, 0f, 1f, 1f, 0f, 0f, -0.12f, 0f, 0f)
        }.build()

        headlightConeMesh = MeshBuilder(32).apply {
            addQuad(0f, 0f, -0.35f, 0f, 0f, 18f, 0f, -3.2f, 0f, 1f, 18f, 0f, 3.2f, 1f, 1f, 0f, 0f, 0.35f, 1f, 0f)
        }.build()

        // Glowing flat spawn neon ring (radius ~14m scaled via model matrix)
        spawnRingMesh = MeshBuilder(512).apply {
            val segs = 28
            for (i in 0 until segs) {
                val a0 = (i * 2.0 * PI / segs).toFloat()
                val a1 = ((i + 1) * 2.0 * PI / segs).toFloat()
                val rIn = 0.90f; val rOut = 1.0f
                addQuad(
                    cos(a0) * rIn, 0.05f, sin(a0) * rIn, 0f, 0f,
                    cos(a0) * rOut, 0.05f, sin(a0) * rOut, 1f, 0f,
                    cos(a1) * rOut, 0.05f, sin(a1) * rOut, 1f, 1f,
                    cos(a1) * rIn, 0.05f, sin(a1) * rIn, 0f, 1f
                )
            }
        }.build()

        shockRingMesh = MeshBuilder(256).apply {
            val segs = 16
            for (i in 0 until segs) {
                val a0 = (i * 2.0 * PI / segs).toFloat()
                val a1 = ((i + 1) * 2.0 * PI / segs).toFloat()
                val rIn = 0.72f; val rOut = 1.0f
                addQuad(
                    0f, cos(a0) * rIn, sin(a0) * rIn, 0f, 0f,
                    0f, cos(a0) * rOut, sin(a0) * rOut, 1f, 0f,
                    0f, cos(a1) * rOut, sin(a1) * rOut, 1f, 1f,
                    0f, cos(a1) * rIn, sin(a1) * rIn, 0f, 1f
                )
            }
        }.build()

        gpsBeamMesh = MeshBuilder(64).apply {
            addQuad(-1.6f, 0f, 0f, 0f, 0f, 1.6f, 0f, 0f, 1f, 0f, 1.6f, 90f, 0f, 1f, 1f, -1.6f, 90f, 0f, 0f, 1f)
            addQuad(0f, 0f, -1.6f, 0f, 0f, 0f, 0f, 1.6f, 1f, 0f, 0f, 90f, 1.6f, 1f, 1f, 0f, 90f, -1.6f, 0f, 1f)
        }.build()

        lampPostMesh = MeshBuilder(128).apply {
            addBox(0f, 3.6f, 0f, 0.20f, 7.2f, 0.20f)
            addBox(0.85f, 7.1f, 0f, 1.85f, 0.16f, 0.24f)
        }.build()
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
        lastFrameNanos = now

        val state = viewModel.uiState.value
        val activeDriving = state.screen == ActiveScreen.DRIVING && state.overlay == ActiveOverlay.NONE
        val isGarage = state.overlay == ActiveOverlay.GARAGE

        if (activeDriving) {
            viewModel.applyGyroSteerIfActive(gyroSteerProvider())
            val impact = viewModel.stepSimulation(dt, min(viewportW, viewportH).toFloat())
            if (impact > 0.16f) onImpactHaptic(impact)
            val p = viewModel.physics
            val inp = viewModel.currentInputs
            onAudioTelemetry(p.rpm, inp.throttle, p.slipRatio, p.isNitroActive, viewModel.hornPressed, p.isFlightThrusterActive)
        } else {
            viewModel.drainPendingActions()
            if (isGarage && !viewModel.camera.isGarageDragging) {
                viewModel.camera.garageYawRad += dt * 0.38f
            }
            onAudioTelemetry(900f, 0f, 0f, false, false, false)
        }

        // Update camera (Driving 360° Free Orbit OR Garage 360° Showroom Inspection!)
        updateCamera(dt, state.cameraMode, isGarage, state.screen == ActiveScreen.TITLE)

        val aspect = viewportW.toFloat() / viewportH.toFloat()
        val farPlane = when (state.graphicsQuality) {
            GraphicsQuality.PERFORMANCE_60FPS -> 620f
            GraphicsQuality.BALANCED -> 920f
            GraphicsQuality.ULTRA -> 1300f
        }
        Matrix.perspectiveM(projMatrix, 0, currentFov, aspect, 0.35f, farPlane)
        Matrix.setLookAtM(viewMatrix, 0, camPosX, camPosY, camPosZ, camLookX, camLookY, camLookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // Compute normalized horizontal forward vector for fast frustum culling
        val fdx = camLookX - camPosX
        val fdz = camLookZ - camPosZ
        val flen = kotlin.math.hypot(fdx, fdz).coerceAtLeast(0.001f)
        camFwdX = fdx / flen
        camFwdZ = fdz / flen

        // Compute lighting environment (bright vibrant daylight matching user's screenshots!)
        val env = computeLighting(viewModel.hourOfDay, state.weatherMode, viewModel.physics.altitudeMeters)

        // Gather visible blocks around player/camera
        val blockRadius = when (state.graphicsQuality) {
            GraphicsQuality.PERFORMANCE_60FPS -> 2
            GraphicsQuality.BALANCED -> 2
            GraphicsQuality.ULTRA -> 3
        }
        val focusX = viewModel.physics.x
        val focusZ = viewModel.physics.y
        val cBx = viewModel.world.blockCoord(focusX)
        val cBy = viewModel.world.blockCoord(focusZ)
        visibleBlocks.clear()
        for (by in (cBy - blockRadius)..(cBy + blockRadius)) {
            for (bx in (cBx - blockRadius)..(cBx + blockRadius)) {
                visibleBlocks.add(viewModel.world.getBlock(bx, by))
            }
        }

        // Optional Dynamic Soft Shadow Map Pass (disabled in 60 FPS Performance tier for maximum speed!)
        val useShadows = shadowFboReady && state.graphicsQuality != GraphicsQuality.PERFORMANCE_60FPS && env.nightFactor < 0.72f
        if (useShadows) {
            renderShadowMapPass(env, state, isGarage)
        } else {
            Matrix.setIdentityM(lightViewProjMatrix, 0)
        }

        // Main Framebuffer Pass
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, viewportW, viewportH)
        GLES20.glClearColor(env.fogR, env.fogG, env.fogB, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // 1. Atmospheric 3D Sky Dome
        drawSkyDome(env)

        // 2. Lit World & Vehicles Pass
        GLES20.glUseProgram(litShader.programId)
        GLES20.glUniformMatrix4fv(litShader.uLightViewProjMatrix, 1, false, lightViewProjMatrix, 0)
        GLES20.glUniform3f(litShader.uCameraPos, camPosX, camPosY, camPosZ)
        GLES20.glUniform3f(litShader.uSunDir, env.sunDirX, env.sunDirY, env.sunDirZ)
        GLES20.glUniform3f(litShader.uSunColor, env.sunR, env.sunG, env.sunB)
        GLES20.glUniform3f(litShader.uSkyAmbient, env.skyAmbR, env.skyAmbG, env.skyAmbB)
        GLES20.glUniform3f(litShader.uGroundAmbient, env.gndAmbR, env.gndAmbG, env.gndAmbB)
        GLES20.glUniform1f(litShader.uNightFactor, env.nightFactor)
        GLES20.glUniform1f(litShader.uTime, viewModel.simTimeSec)
        GLES20.glUniform3f(litShader.uFogColor, env.fogR, env.fogG, env.fogB)
        GLES20.glUniform1f(litShader.uFogStart, env.fogStart)
        GLES20.glUniform1f(litShader.uFogEnd, env.fogEnd)
        GLES20.glUniform1f(litShader.uShadowEnabled, if (useShadows) 1f else 0f)
        GLES20.glUniform1f(litShader.uCamoMode, 0f)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowTexId)
        GLES20.glUniform1i(litShader.uShadowMap, 1)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(litShader.uTexture, 0)

        val wetness = if (state.weatherMode == WeatherMode.RAIN) 0.72f else 0.0f

        drawWorldBlocksAndRoads(cBx, cBy, blockRadius, env, wetness)
        drawPlayerCar(state, env)
        if (!isGarage && viewModel.police.isActive) {
            drawPoliceFleet(env)
        }

        // 3. Transparent & Additive Glow Pass (underglow, thruster flames, smoke, skidmarks, heli searchlight, GPS beacon)
        drawTransparentEffects(state, env, isGarage)
    }

    private fun updateCamera(dt: Float, mode: CameraMode, isGarage: Boolean, isTitle: Boolean) {
        val p = viewModel.physics
        val camState = viewModel.camera
        val px = p.x
        val py = p.altitudeMeters
        val pz = p.y

        if (isGarage || isTitle) {
            val yaw = if (isTitle) viewModel.simTimeSec * 0.25f + 0.8f else camState.garageYawRad
            val pitchRad = Math.toRadians(if (isTitle) 15.0 else camState.garagePitchDeg.toDouble()).toFloat()
            val radius = if (isTitle) 6.6f else 5.8f
            val horiz = radius * cos(pitchRad)
            val targetX = px + cos(yaw) * horiz
            val targetY = py + 0.9f + radius * sin(pitchRad)
            val targetZ = pz + sin(yaw) * horiz

            // Offset look-at slightly in garage so car sits cleanly on the left side next to the right panel!
            val rightX = -sin(yaw)
            val rightZ = cos(yaw)
            val panelShift = if (isGarage) 1.35f else 0f
            val lookX = px + rightX * panelShift
            val lookY = py + 0.85f
            val lookZ = pz + rightZ * panelShift

            val lerp = (dt * 12f).coerceIn(0.12f, 1f)
            if (!cameraInitialized) {
                camPosX = targetX; camPosY = targetY; camPosZ = targetZ
                camLookX = lookX; camLookY = lookY; camLookZ = lookZ
                cameraInitialized = true
            } else {
                camPosX += (targetX - camPosX) * lerp
                camPosY += (targetY - camPosY) * lerp
                camPosZ += (targetZ - camPosZ) * lerp
                camLookX += (lookX - camLookX) * lerp
                camLookY += (lookY - camLookY) * lerp
                camLookZ += (lookZ - camLookZ) * lerp
            }
            currentFov += (52f - currentFov) * (dt * 8f).coerceAtMost(1f)
            return
        }

        // Smooth chase yaw + user's free 360° touch-drag orbit offset!
        val desiredYaw = p.heading
        if (!cameraInitialized) {
            camYaw = desiredYaw
        } else {
            var diff = desiredYaw - camYaw
            val twoPi = (2.0 * PI).toFloat()
            while (diff > PI) diff -= twoPi
            while (diff < -PI) diff += twoPi
            val yawFollow = if (p.altitudeMeters > 1.5f) 4.2f else 6.8f
            camYaw += diff * (dt * yawFollow).coerceAtMost(1f)
        }

        val speedFactor = (p.speedKmh / 320f).coerceIn(0f, 1.5f)
        val airFactor = (p.altitudeMeters / 25f).coerceIn(0f, 1f)
        val baseDist = when (mode) {
            CameraMode.CLOSE -> 5.8f
            CameraMode.DYNAMIC -> 7.4f + speedFactor * 1.4f + airFactor * 1.6f
            CameraMode.WIDE -> 10.2f + speedFactor * 1.8f + airFactor * 2.2f
        }
        val basePitchDeg = when (mode) {
            CameraMode.CLOSE -> 12f
            CameraMode.DYNAMIC -> 15.5f + airFactor * 4f
            CameraMode.WIDE -> 22f
        }

        // Apply free 360° touch camera orbit offsets!
        val finalYaw = camYaw + camState.orbitYawOffsetRad
        val finalPitchRad = Math.toRadians((basePitchDeg + camState.orbitPitchOffsetDeg).coerceIn(3f, 76f).toDouble()).toFloat()

        val horizDist = baseDist * cos(finalPitchRad)
        val vertHeight = baseDist * sin(finalPitchRad)

        val shakeX = if (camState.shakeMag > 0.01f) sin(viewModel.simTimeSec * 48f) * camState.shakeMag * 0.25f else 0f
        val shakeY = if (camState.shakeMag > 0.01f) cos(viewModel.simTimeSec * 57f) * camState.shakeMag * 0.22f else 0f

        val targetX = px - cos(finalYaw) * horizDist + shakeX
        val targetY = (py + 0.85f + vertHeight + shakeY).coerceAtLeast(0.8f)
        val targetZ = pz - sin(finalYaw) * horizDist

        val lookAhead = if (abs(camState.orbitYawOffsetRad) > 0.15f) 0.5f else (2.4f + speedFactor * 1.6f)
        val targetLookX = px + cos(p.heading) * lookAhead
        val targetLookY = py + 1.05f
        val targetLookZ = pz + sin(p.heading) * lookAhead

        val posLerp = (dt * 14f).coerceIn(0.15f, 1f)
        if (!cameraInitialized) {
            camPosX = targetX; camPosY = targetY; camPosZ = targetZ
            camLookX = targetLookX; camLookY = targetLookY; camLookZ = targetLookZ
            cameraInitialized = true
        } else {
            camPosX += (targetX - camPosX) * posLerp
            camPosY += (targetY - camPosY) * posLerp
            camPosZ += (targetZ - camPosZ) * posLerp
            camLookX += (targetLookX - camLookX) * posLerp
            camLookY += (targetLookY - camLookY) * posLerp
            camLookZ += (targetLookZ - camLookZ) * posLerp
        }

        val targetFov = (62f + speedFactor * 13f + if (p.isNitroActive || p.isFlightThrusterActive) 7f else 0f).coerceAtMost(88f)
        currentFov += (targetFov - currentFov) * (dt * 6f).coerceAtMost(1f)
    }

    private fun isVisible(wx: Float, wz: Float, radius: Float): Boolean {
        val dx = wx - camPosX
        val dz = wz - camPosZ
        val dot = dx * camFwdX + dz * camFwdZ
        return dot >= -radius
    }

    // ---------------------------------------------------------------------------------------------
    // 1. Dynamic Shadow Map Pass (fast & strictly bounded for 60 FPS!)
    // ---------------------------------------------------------------------------------------------
    private fun renderShadowMapPass(env: LightingEnv, state: com.example.game.GameUiState, isGarage: Boolean) {
        val p = viewModel.physics
        val focusX = p.x
        val focusY = p.altitudeMeters
        val focusZ = p.y
        val span = if (isGarage) 12f else 56f

        Matrix.orthoM(lightProjMatrix, 0, -span, span, -span, span, 4f, 220f)
        Matrix.setLookAtM(
            lightViewMatrix, 0,
            focusX + env.sunDirX * 88f, focusY + env.sunDirY * 88f, focusZ + env.sunDirZ * 88f,
            focusX, focusY, focusZ,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(lightViewProjMatrix, 0, lightProjMatrix, 0, lightViewMatrix, 0)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, shadowFboId)
        GLES20.glViewport(0, 0, SHADOW_MAP_SIZE, SHADOW_MAP_SIZE)
        GLES20.glClearColor(1f, 1f, 1f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(shadowDepthShader.programId)

        // Player car casts crisp shadow
        val model = playerCarModels[state.selectedCar.bodyStyle] ?: playerCarModels.values.first()
        buildCarModelMatrix(
            p.x, p.altitudeMeters - if (state.customization.stanceLowered) 0.08f else 0f, p.y,
            p.heading, p.bodyPitchRad, p.bodyRollRad
        )
        Matrix.multiplyMM(lightMvpMatrix, 0, lightViewProjMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(shadowDepthShader.uLightMvpMatrix, 1, false, lightMvpMatrix, 0)
        model.bodyMesh.drawShadowDepth(shadowDepthShader)
        model.glassMesh.drawShadowDepth(shadowDepthShader)

        // Police vehicles cast shadows
        if (!isGarage && viewModel.police.isActive) {
            val units = viewModel.police.units
            for (i in units.indices) {
                val u = units[i]
                if (abs(u.x - focusX) > span || abs(u.y - focusZ) > span) continue
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, u.x, u.altitude, u.y)
                Matrix.rotateM(modelMatrix, 0, -Math.toDegrees(u.heading.toDouble()).toFloat(), 0f, 1f, 0f)
                Matrix.multiplyMM(lightMvpMatrix, 0, lightViewProjMatrix, 0, modelMatrix, 0)
                GLES20.glUniformMatrix4fv(shadowDepthShader.uLightMvpMatrix, 1, false, lightMvpMatrix, 0)
                if (u.type == PoliceUnitType.HELICOPTER) {
                    worldProps.policeHeliBodyMesh.drawShadowDepth(shadowDepthShader)
                } else {
                    val pm = policeCarModelFor(u.type)
                    pm.bodyMesh.drawShadowDepth(shadowDepthShader)
                }
            }
        }

        // Nearest buildings cast soft architectural shadows (capped for locked 60 FPS!)
        if (!isGarage) {
            val maxCastDist = if (state.graphicsQuality == GraphicsQuality.ULTRA) 90f else 62f
            val maxCasters = if (state.graphicsQuality == GraphicsQuality.ULTRA) 18 else 10
            var castCount = 0
            for (bi in visibleBlocks.indices) {
                val bks = visibleBlocks[bi].buildings
                for (i in bks.indices) {
                    val b = bks[i]
                    if (abs(b.centerX - focusX) > maxCastDist || abs(b.centerY - focusZ) > maxCastDist) continue
                    val arch = worldProps.archetypes[b.archetype] ?: continue
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, b.centerX, 0f, b.centerY)
                    Matrix.scaleM(modelMatrix, 0, b.width, b.heightMeters, b.depth)
                    Matrix.multiplyMM(lightMvpMatrix, 0, lightViewProjMatrix, 0, modelMatrix, 0)
                    GLES20.glUniformMatrix4fv(shadowDepthShader.uLightMvpMatrix, 1, false, lightMvpMatrix, 0)
                    arch.wallMesh.drawShadowDepth(shadowDepthShader)
                    castCount++
                    if (castCount >= maxCasters) break
                }
                if (castCount >= maxCasters) break
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 2. Atmospheric Sky Dome
    // ---------------------------------------------------------------------------------------------
    private fun drawSkyDome(env: LightingEnv) {
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glUseProgram(atmosphericSkyShader.programId)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, camPosX, camPosY - 40f, camPosZ)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(atmosphericSkyShader.uMvpMatrix, 1, false, mvpMatrix, 0)
        GLES20.glUniform3f(atmosphericSkyShader.uHorizonColor, env.skyHorizR, env.skyHorizG, env.skyHorizB)
        GLES20.glUniform3f(atmosphericSkyShader.uZenithColor, env.skyZenR, env.skyZenG, env.skyZenB)
        GLES20.glUniform3f(atmosphericSkyShader.uSunDir, env.sunDirX, env.sunDirY, env.sunDirZ)
        GLES20.glUniform3f(atmosphericSkyShader.uSunColor, env.sunR, env.sunG, env.sunB)
        GLES20.glUniform1f(atmosphericSkyShader.uNightFactor, env.nightFactor)
        GLES20.glUniform1f(atmosphericSkyShader.uSunsetFactor, env.sunsetFactor)
        GLES20.glUniform1f(atmosphericSkyShader.uCloudCover, env.cloudCover)
        GLES20.glUniform1f(atmosphericSkyShader.uSpaceFactor, env.spaceFactor)
        GLES20.glUniform1f(atmosphericSkyShader.uTime, viewModel.simTimeSec)
        skyDome.drawSky(atmosphericSkyShader)

        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(true)
    }

    // ---------------------------------------------------------------------------------------------
    // 3. World Ground, Roads, Concrete Stunt Plaza, Batched Buildings, Mega-Ramps, Loops & Landmarks
    // ---------------------------------------------------------------------------------------------
    private fun drawWorldBlocksAndRoads(cBx: Int, cBy: Int, radius: Int, env: LightingEnv, wetness: Float) {
        val bs = CityWorld.BLOCK_SIZE
        val rw = CityWorld.ROAD_WIDTH
        val segLen = bs - rw

        // Wide ground base slab
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, cBx * bs + bs * 0.5f, -0.06f, cBy * bs + bs * 0.5f)
        Matrix.scaleM(modelMatrix, 0, (radius * 2 + 3) * bs, 1f, (radius * 2 + 3) * bs)
        drawLitMesh(
            unitQuad, 0.24f, 0.28f, 0.32f, 1f,
            texId = textures.sidewalk, uvU = (radius * 2 + 3) * 16f, uvV = (radius * 2 + 3) * 16f,
            spec = 0.08f, shine = 12f, wetness = wetness * 0.4f
        )

        // Intersections & Straight Highways
        for (iy in (cBy - radius)..(cBy + radius + 1)) {
            for (ix in (cBx - radius)..(cBx + radius + 1)) {
                val wx = ix * bs
                val wz = iy * bs
                if (isVisible(wx, wz, rw)) {
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, wx, 0.01f, wz)
                    Matrix.scaleM(modelMatrix, 0, rw, 1f, rw)
                    drawLitMesh(unitQuad, 1f, 1f, 1f, 1f, texId = textures.intersection, spec = 0.16f, shine = 18f, wetness = wetness)
                }

                // Horizontal road east
                if (ix <= cBx + radius) {
                    val rx = wx + bs * 0.5f
                    if (isVisible(rx, wz, segLen * 0.65f)) {
                        Matrix.setIdentityM(modelMatrix, 0)
                        Matrix.translateM(modelMatrix, 0, rx, 0.01f, wz)
                        Matrix.rotateM(modelMatrix, 0, 90f, 0f, 1f, 0f)
                        Matrix.scaleM(modelMatrix, 0, rw, 1f, segLen)
                        drawLitMesh(unitQuad, 1f, 1f, 1f, 1f, texId = textures.roadStraight, uvU = 1f, uvV = 4.2f, spec = 0.18f, shine = 20f, wetness = wetness)
                    }
                }
                // Vertical road south
                if (iy <= cBy + radius) {
                    val rz = wz + bs * 0.5f
                    if (isVisible(wx, rz, segLen * 0.65f)) {
                        Matrix.setIdentityM(modelMatrix, 0)
                        Matrix.translateM(modelMatrix, 0, wx, 0.01f, rz)
                        Matrix.scaleM(modelMatrix, 0, rw, 1f, segLen)
                        drawLitMesh(unitQuad, 1f, 1f, 1f, 1f, texId = textures.roadStraight, uvU = 1f, uvV = 4.2f, spec = 0.18f, shine = 20f, wetness = wetness)
                    }
                }
            }
        }

        // Render each visible CityBlock's ground, buildings, ramps, 360° loops, trees & iconic landmarks
        for (i in visibleBlocks.indices) {
            val block = visibleBlocks[i]
            val cx = block.bx * bs + bs * 0.5f
            val cz = block.by * bs + bs * 0.5f
            if (!isVisible(cx, cz, bs * 0.95f)) continue

            val innerSize = bs - rw

            // Block ground surface (Clean tiled concrete Stunt Plaza, lush grass park, or crisp sidewalk!)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, cx, 0.03f, cz)
            Matrix.scaleM(modelMatrix, 0, innerSize, 1f, innerSize)
            when {
                block.isConcretePlaza -> drawLitMesh(
                    unitQuad, 1.0f, 1.0f, 1.0f, 1f,
                    texId = textures.stuntPlazaConcrete, uvU = 9f, uvV = 9f,
                    spec = 0.18f, shine = 22f, wetness = wetness * 0.5f
                )
                block.isPark -> drawLitMesh(
                    unitQuad, 1.0f, 1.0f, 1.0f, 1f,
                    texId = textures.grass, uvU = 10f, uvV = 10f,
                    spec = 0.05f, shine = 8f
                )
                else -> drawLitMesh(
                    unitQuad, 0.95f, 0.96f, 0.98f, 1f,
                    texId = textures.sidewalk, uvU = 14f, uvV = 14f,
                    spec = 0.10f, shine = 12f, wetness = wetness * 0.4f
                )
            }

            // Park water pool
            block.waterPool?.let { wp ->
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, (wp.left + wp.right) * 0.5f, 0.07f, (wp.top + wp.bottom) * 0.5f)
                Matrix.scaleM(modelMatrix, 0, wp.right - wp.left, 1f, wp.bottom - wp.top)
                drawLitMesh(
                    unitQuad, 0.9f, 0.98f, 1.0f, 1f,
                    texId = textures.water, uvU = 3f, uvV = 3f,
                    spec = 0.85f, shine = 64f, clearcoat = 0.8f
                )
            }

            // Batched 2-3 Draw-Call Buildings!
            for (bi in block.buildings.indices) {
                drawBatchedBuilding(block.buildings[bi], env)
            }

            // Curved Mega-Ramps & Street Jump Ramps
            for (ri in block.stuntRamps.indices) {
                drawStuntRamp(block.stuntRamps[ri], env)
            }

            // Giant 360° Neon Stunt Loops
            for (li in block.stuntLoops.indices) {
                drawStuntLoop(block.stuntLoops[li])
            }

            // Iconic Landmarks (TV Broadcast Tower, Race Start Gate, Radar Tower, Spawn Neon Ring, Runway)
            for (pi in block.landmarkProps.indices) {
                drawLandmarkProp(block.landmarkProps[pi])
            }

            // Highway Neon Arches
            for (ai in block.highwayArches.indices) {
                drawHighwayArch(block.highwayArches[ai])
            }

            // Pine Trees (2 draw calls each, culled by distance)
            for (ti in block.trees.indices) {
                val tr = block.trees[ti]
                if (!isVisible(tr.x, tr.y, tr.radius * 2f)) continue
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, tr.x, 0f, tr.y)
                Matrix.scaleM(modelMatrix, 0, tr.radius * 1.45f, tr.heightMeters, tr.radius * 1.45f)
                drawLitMesh(worldProps.pineTrunkMesh, 0.34f, 0.24f, 0.16f, 1f, spec = 0.05f, shine = 8f)
                val shade = 0.85f + tr.shadeVariant * 0.08f
                drawLitMesh(worldProps.pineFoliageMesh, 0.14f * shade, 0.42f * shade, 0.20f * shade, 1f, spec = 0.08f, shine = 10f)
            }

            // Street Lamps (only nearby blocks)
            if (abs(block.bx - cBx) <= 1 && abs(block.by - cBy) <= 1) {
                for (li in block.lamps.indices) {
                    val lm = block.lamps[li]
                    if (!isVisible(lm.x, lm.y, 6f)) continue
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, lm.x, 0f, lm.y)
                    drawLitMesh(lampPostMesh, 0.22f, 0.26f, 0.32f, 1f, spec = 0.4f, shine = 28f)
                }
            }
        }
    }

    private fun drawBatchedBuilding(b: Building, env: LightingEnv) {
        if (!isVisible(b.centerX, b.centerY, maxOf(b.width, b.depth) * 0.85f + 12f)) return
        val arch = worldProps.archetypes[b.archetype] ?: return

        val texId = when (b.archetype) {
            BuildingArchetype.GLASS_SKYSCRAPER, BuildingArchetype.TWIN_NEON_TOWER, BuildingArchetype.MODERN_OFFICE -> textures.facadeGlass
            BuildingArchetype.MIDTOWN_RESIDENTIAL -> textures.facadeBrick
            BuildingArchetype.AIRPORT_HANGAR -> textures.facadeIndustrial
        }
        val isGlass = texId == textures.facadeGlass
        val uvU = (maxOf(b.width, b.depth) / 14f).coerceIn(1f, 5f)
        val uvV = (b.heightMeters / 22f).coerceIn(1f, 8f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, b.centerX, 0f, b.centerY)
        Matrix.scaleM(modelMatrix, 0, b.width, b.heightMeters, b.depth)

        // 1. Main Textured Facade Wall
        drawLitMesh(
            arch.wallMesh,
            r = if (isGlass) 0.92f else b.baseColor.red * 1.15f,
            g = if (isGlass) 0.96f else b.baseColor.green * 1.15f,
            b = if (isGlass) 1.0f else b.baseColor.blue * 1.15f,
            a = 1f,
            texId = texId, uvU = uvU, uvV = uvV,
            spec = if (isGlass) 0.82f else 0.16f,
            shine = if (isGlass) 68f else 18f,
            clearcoat = if (isGlass) 0.65f else 0.0f,
            nightWindowGlow = env.nightFactor * 0.95f
        )

        // 2. Architectural Trim, Podium, Roof Slab & Spire
        drawLitMesh(
            arch.trimMesh,
            r = b.roofColor.red * 1.2f,
            g = b.roofColor.green * 1.2f,
            b = b.roofColor.blue * 1.2f,
            a = 1f,
            spec = 0.28f, shine = 26f
        )

        // 3. Glowing Neon Vertical Edge Strips / Crown Halo (visible day & night like the screenshots!)
        val neonCol = b.neonAccent
        val neonMesh = arch.neonMesh
        if (neonCol != null && neonMesh != null) {
            val boost = 0.95f + env.nightFactor * 0.8f
            drawLitMesh(
                neonMesh,
                r = neonCol.red, g = neonCol.green, b = neonCol.blue, a = 1f,
                emR = neonCol.red * boost, emG = neonCol.green * boost, emB = neonCol.blue * boost,
                spec = 0.2f, shine = 16f
            )
        }
    }

    private fun drawStuntRamp(r: StuntRamp, env: LightingEnv) {
        if (!isVisible(r.centerX, r.centerY, r.length * 0.85f)) return
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, r.centerX, 0f, r.centerY)
        Matrix.rotateM(modelMatrix, 0, -r.yawDeg, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, r.length, r.height, r.width)

        val deckR = if (r.isMegaCurved) 0.16f else 0.28f
        val deckG = if (r.isMegaCurved) 0.44f else 0.34f
        val deckB = if (r.isMegaCurved) 0.72f else 0.44f
        drawLitMesh(
            worldProps.curvedMegaRampDeck,
            deckR, deckG, deckB, 1f,
            texId = textures.stuntPlazaConcrete, uvU = 3f, uvV = 2f,
            spec = 0.42f, shine = 36f
        )
        val c = r.accentColor
        drawLitMesh(
            worldProps.curvedMegaRampRails,
            c.red, c.green, c.blue, 1f,
            emR = c.red * 1.25f, emG = c.green * 1.25f, emB = c.blue * 1.25f
        )
    }

    private fun drawStuntLoop(loop: StuntLoopProp) {
        if (!isVisible(loop.x, loop.y, loop.radius * 1.6f)) return
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, loop.x, 0f, loop.y)
        Matrix.rotateM(modelMatrix, 0, -loop.yawDeg, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, loop.radius, loop.radius, loop.width)

        drawLitMesh(worldProps.stuntLoopDeck, 0.22f, 0.28f, 0.38f, 1f, spec = 0.45f, shine = 38f)
        val c = loop.accentColor
        drawLitMesh(
            worldProps.stuntLoopNeon,
            c.red, c.green, c.blue, 1f,
            emR = c.red * 1.35f, emG = c.green * 1.35f, emB = c.blue * 1.35f
        )
    }

    private fun drawLandmarkProp(prop: com.example.game.world.LandmarkProp) {
        if (!isVisible(prop.x, prop.y, 48f * prop.scale)) return
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, prop.x, 0f, prop.y)
        Matrix.rotateM(modelMatrix, 0, -prop.yawDeg, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, prop.scale, prop.scale, prop.scale)
        val c = prop.accentColor

        when (prop.type) {
            LandmarkPropType.TV_TOWER -> {
                drawLitMesh(worldProps.tvTowerBodyMesh, 0.84f, 0.88f, 0.92f, 1f, spec = 0.35f, shine = 32f)
                drawLitMesh(worldProps.tvTowerNeonMesh, c.red, c.green, c.blue, 1f, emR = c.red * 1.4f, emG = c.green * 1.4f, emB = c.blue * 1.4f)
            }
            LandmarkPropType.RACE_START_GATE -> {
                drawLitMesh(worldProps.raceGateFrameMesh, 0.14f, 0.17f, 0.22f, 1f, spec = 0.45f, shine = 36f)
                drawLitMesh(worldProps.raceGateBannerMesh, c.red, c.green, c.blue, 1f, emR = c.red * 1.25f, emG = c.green * 1.25f, emB = c.blue * 1.25f)
            }
            LandmarkPropType.RADAR_TOWER -> {
                drawLitMesh(worldProps.radarTowerMesh, 0.86f, 0.89f, 0.92f, 1f, spec = 0.35f, shine = 28f)
            }
            LandmarkPropType.SPAWN_NEON_RING -> {
                // Clean bright inner disk + vibrant glowing red/cyan perimeter ring (matching screenshot!)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, prop.x, 0.04f, prop.y)
                Matrix.scaleM(modelMatrix, 0, 14f * prop.scale, 1f, 14f * prop.scale)
                drawLitMesh(spawnRingMesh, c.red, c.green, c.blue, 1f, emR = c.red * 1.6f, emG = c.green * 1.6f, emB = c.blue * 1.6f)
            }
            LandmarkPropType.RUNWAY_STRIP -> {
                // Bright yellow/white airport runway centerline dashes
                for (d in -5..5) {
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, prop.x + d * 11f, 0.05f, prop.y)
                    Matrix.scaleM(modelMatrix, 0, 5.5f, 1f, 0.85f)
                    drawLitMesh(unitQuad, 0.98f, 0.86f, 0.20f, 1f, emR = 0.25f, emG = 0.20f, emB = 0.04f)
                }
            }
        }
    }

    private fun drawHighwayArch(arch: HighwayArch) {
        if (!isVisible(arch.x, arch.y, arch.spanWidth)) return
        val half = arch.spanWidth * 0.5f
        val c = arch.neonColor
        for (s in floatArrayOf(-1f, 1f)) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, arch.x, 0f, arch.y)
            Matrix.rotateM(modelMatrix, 0, arch.rotYDeg, 0f, 1f, 0f)
            Matrix.translateM(modelMatrix, 0, 0f, arch.height * 0.5f, s * half)
            Matrix.scaleM(modelMatrix, 0, 0.85f, arch.height, 0.85f)
            drawLitMesh(unitBox, 0.18f, 0.22f, 0.28f, 1f, spec = 0.5f, shine = 36f)
        }
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, arch.x, 0f, arch.y)
        Matrix.rotateM(modelMatrix, 0, arch.rotYDeg, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, 0f, arch.height, 0f)
        Matrix.scaleM(modelMatrix, 0, 1.1f, 0.75f, arch.spanWidth + 1.2f)
        drawLitMesh(unitBox, c.red, c.green, c.blue, 1f, emR = c.red * 1.2f, emG = c.green * 1.2f, emB = c.blue * 1.2f)
    }

    // ---------------------------------------------------------------------------------------------
    // 4. Player Car + Full Garage Customizations (Camo, Chrome, Spoilers, Bodykits, Neon Rims)
    // ---------------------------------------------------------------------------------------------
    private fun drawPlayerCar(state: com.example.game.GameUiState, env: LightingEnv) {
        val p = viewModel.physics
        val spec = state.selectedCar
        val paint = CarCatalog.paints[state.paintIndex.coerceIn(0, CarCatalog.paints.lastIndex)]
        val cust = state.customization
        val model = playerCarModels[spec.bodyStyle] ?: playerCarModels.values.first()

        val stanceDrop = if (cust.stanceLowered) 0.08f else 0f
        buildCarModelMatrix(p.x, p.altitudeMeters - stanceDrop, p.y, p.heading, p.bodyPitchRad, p.bodyRollRad)

        val clearcoat = when {
            paint.isChrome -> 1.0f
            paint.isCamo -> 0.18f
            else -> 0.88f
        }
        val specStr = when {
            paint.isChrome -> 1.35f
            paint.isCamo -> 0.28f
            else -> 0.85f
        }
        val shine = if (paint.isChrome) 96f else if (paint.isCamo) 24f else 64f

        // 1. Sculpted Clearcoat / Camo / Chrome Body
        GLES20.glUniform1f(litShader.uCamoMode, if (paint.isCamo) 1f else 0f)
        drawLitMesh(
            model.bodyMesh,
            paint.primaryColor.red, paint.primaryColor.green, paint.primaryColor.blue, 1f,
            spec = specStr, shine = shine, clearcoat = clearcoat
        )
        GLES20.glUniform1f(litShader.uCamoMode, 0f)

        // 2. Reflective Tinted Glass Canopy
        drawLitMesh(model.glassMesh, 0.08f, 0.14f, 0.22f, 1f, spec = 1.15f, shine = 92f, clearcoat = 0.95f)

        // 3. Carbon Trim & Chrome Hardware
        drawLitMesh(model.trimMesh, 0.11f, 0.12f, 0.15f, 1f, spec = 0.35f, shine = 28f)
        drawLitMesh(model.chromeMesh, 0.82f, 0.86f, 0.92f, 1f, spec = 1.25f, shine = 96f, clearcoat = 0.92f)

        // 4. Headlights, Brake Taillights, Reverse Lights
        val hlBoost = if (state.headlightsOn || env.nightFactor > 0.35f) 2.2f else 0.75f
        drawLitMesh(model.headlightMesh, 0.96f, 0.98f, 1.0f, 1f, emR = 0.95f * hlBoost, emG = 0.98f * hlBoost, emB = 1.0f * hlBoost)

        val brakeBoost = if (p.isBraking) 2.6f else 0.95f
        drawLitMesh(model.taillightMesh, 0.96f, 0.08f, 0.12f, 1f, emR = 1.0f * brakeBoost, emG = 0.08f * brakeBoost, emB = 0.10f * brakeBoost)

        val revBoost = if (p.isReversing) 2.2f else 0.15f
        drawLitMesh(model.reverseLightMesh, 0.95f, 0.95f, 0.95f, 1f, emR = revBoost, emG = revBoost, emB = revBoost)

        // 5. Vehicle Accent Neon (8-port SpaceX cyan thrusters / Hyperion plasma core)
        model.accentNeonMesh?.let { neonMesh ->
            val ac = if (spec.hasUnlimitedThrusters) Color(0xFFD946EF) else Color(0xFF00F0FF)
            val pulse = if (p.isFlightThrusterActive || p.isNitroActive) 2.4f else 1.25f
            drawLitMesh(neonMesh, ac.red, ac.green, ac.blue, 1f, emR = ac.red * pulse, emG = ac.green * pulse, emB = ac.blue * pulse)
        }

        // 6. Garage Custom Spoiler Attachment!
        if (cust.spoiler != SpoilerStyle.STOCK) {
            attachments.spoilers[cust.spoiler]?.let { sp ->
                drawLitMesh(sp.primaryMesh, 0.12f, 0.13f, 0.16f, 1f, spec = 0.55f, shine = 44f, clearcoat = 0.45f)
                sp.neonMesh?.let { sn ->
                    val nc = resolveUnderglowColor(cust.underglow, fallback = Color(0xFF00F0FF))
                    drawLitMesh(sn, nc.red, nc.green, nc.blue, 1f, emR = nc.red * 1.85f, emG = nc.green * 1.85f, emB = nc.blue * 1.85f)
                }
            }
        }

        // 7. Garage Custom Bodykit Attachment!
        if (cust.bodykit != BodykitStyle.STOCK) {
            attachments.bodykits[cust.bodykit]?.let { bk ->
                drawLitMesh(bk.primaryMesh, 0.13f, 0.14f, 0.18f, 1f, spec = 0.48f, shine = 36f, clearcoat = 0.35f)
                bk.neonMesh?.let { bn ->
                    val nc = if (cust.bodykit == BodykitStyle.SPACEX_ROCKET) Color(0xFF00F0FF) else resolveUnderglowColor(cust.underglow, fallback = Color(0xFF00F0FF))
                    val boost = if (p.isFlightThrusterActive) 2.5f else 1.55f
                    drawLitMesh(bn, nc.red, nc.green, nc.blue, 1f, emR = nc.red * boost, emG = nc.green * boost, emB = nc.blue * boost)
                }
            }
        }

        // 8. Spinning & Steering 3D Wheels + Custom Neon Star-Spokes!
        val rimCol = cust.wheelStyle.accentColor
        val isNeonRim = cust.wheelStyle.isEmissive
        for (i in model.wheels.indices) {
            val w = model.wheels[i]
            System.arraycopy(modelMatrix, 0, wheelMatrix, 0, 16)
            Matrix.translateM(wheelMatrix, 0, w.x, w.y + stanceDrop * 0.5f, w.z)
            if (w.isFront) {
                Matrix.rotateM(wheelMatrix, 0, -p.steerVisual * 26f, 0f, 1f, 0f)
            }
            Matrix.rotateM(wheelMatrix, 0, -Math.toDegrees(p.wheelSpinRad.toDouble()).toFloat(), 0f, 0f, 1f)
            Matrix.scaleM(wheelMatrix, 0, w.radius, w.radius, w.width)

            drawLitMeshWithMatrix(wheelMeshes.tireMesh, wheelMatrix, 0.11f, 0.12f, 0.14f, 1f, spec = 0.14f, shine = 14f)
            drawLitMeshWithMatrix(
                wheelMeshes.rimMesh, wheelMatrix,
                if (isNeonRim) 0.14f else rimCol.red,
                if (isNeonRim) 0.16f else rimCol.green,
                if (isNeonRim) 0.20f else rimCol.blue,
                1f, spec = 0.95f, shine = 72f, clearcoat = 0.7f
            )
            if (isNeonRim) {
                drawLitMeshWithMatrix(
                    wheelMeshes.neonSpokesMesh, wheelMatrix,
                    rimCol.red, rimCol.green, rimCol.blue, 1f,
                    emR = rimCol.red * 1.95f, emG = rimCol.green * 1.95f, emB = rimCol.blue * 1.95f
                )
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 5. Police Pursuit Fleet (Interceptors, SUVs, Supercars, Helicopters & Flying Police Teslas!)
    // ---------------------------------------------------------------------------------------------
    private fun policeCarModelFor(type: PoliceUnitType): DetailedCarModel {
        val style = when (type) {
            PoliceUnitType.SEDAN -> CarBodyStyle.EXECUTIVE_SEDAN
            PoliceUnitType.SUV -> CarBodyStyle.LUXURY_SUV
            PoliceUnitType.SUPERCAR -> CarBodyStyle.SUPERCAR
            PoliceUnitType.FLYING_TESLA -> CarBodyStyle.TESLA_ROADSTER_SPACEX
            PoliceUnitType.HELICOPTER -> CarBodyStyle.EXECUTIVE_SEDAN
        }
        return playerCarModels[style] ?: playerCarModels.values.first()
    }

    private fun drawPoliceFleet(env: LightingEnv) {
        val units = viewModel.police.units
        for (i in units.indices) {
            val u = units[i]
            if (!isVisible(u.x, u.y, 16f)) continue

            val strobeRed = sin(u.sirenPhase) >= 0f
            if (u.type == PoliceUnitType.HELICOPTER) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, u.x, u.altitude, u.y)
                Matrix.rotateM(modelMatrix, 0, -Math.toDegrees(u.heading.toDouble()).toFloat(), 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, -10f, 0f, 0f, 1f) // Slight aggressive forward pitch

                drawLitMesh(worldProps.policeHeliBodyMesh, 0.11f, 0.16f, 0.28f, 1f, spec = 0.75f, shine = 48f, clearcoat = 0.65f)
                drawLitMesh(worldProps.policeHeliGlassMesh, 0.08f, 0.18f, 0.30f, 1f, spec = 1.1f, shine = 88f, clearcoat = 0.9f)

                // Flashing belly strobe beacon
                System.arraycopy(modelMatrix, 0, wheelMatrix, 0, 16)
                Matrix.translateM(wheelMatrix, 0, 0f, -1.0f, 0f)
                drawLitMeshWithMatrix(
                    worldProps.policeLightbarRedMesh, wheelMatrix,
                    1f, 0.1f, 0.15f, 1f,
                    emR = if (strobeRed) 3.2f else 0.2f, emG = 0.05f, emB = 0.1f
                )
                drawLitMeshWithMatrix(
                    worldProps.policeLightbarBlueMesh, wheelMatrix,
                    0.1f, 0.45f, 1f, 1f,
                    emR = 0.05f, emG = if (!strobeRed) 1.2f else 0.1f, emB = if (!strobeRed) 3.2f else 0.2f
                )

                // Rapidly spinning 11m helicopter rotor blades!
                System.arraycopy(modelMatrix, 0, wheelMatrix, 0, 16)
                Matrix.rotateM(wheelMatrix, 0, u.rotorSpinDeg, 0f, 1f, 0f)
                drawLitMeshWithMatrix(worldProps.policeHeliRotorMesh, wheelMatrix, 0.16f, 0.18f, 0.22f, 1f, spec = 0.5f, shine = 36f)
                continue
            }

            // Ground or Flying Police Car!
            val model = policeCarModelFor(u.type)
            val pitchRad = if (u.type == PoliceUnitType.FLYING_TESLA && u.altitude > 1f) 0.16f else 0f
            buildCarModelMatrix(u.x, u.altitude, u.y, u.heading, pitchRad, 0f)

            // Crisp tactical Police Interceptor Navy/Black-White look
            val bodyR = if (u.type == PoliceUnitType.FLYING_TESLA) 0.12f else 0.10f
            val bodyG = if (u.type == PoliceUnitType.FLYING_TESLA) 0.18f else 0.14f
            val bodyB = if (u.type == PoliceUnitType.FLYING_TESLA) 0.34f else 0.24f
            drawLitMesh(model.bodyMesh, bodyR, bodyG, bodyB, 1f, spec = 0.88f, shine = 64f, clearcoat = 0.82f)
            drawLitMesh(model.glassMesh, 0.06f, 0.12f, 0.18f, 1f, spec = 1.1f, shine = 86f, clearcoat = 0.9f)
            drawLitMesh(model.trimMesh, 0.88f, 0.91f, 0.96f, 1f, spec = 0.4f, shine = 30f) // White interceptor doors/trim contrast
            drawLitMesh(model.headlightMesh, 1f, 1f, 1f, 1f, emR = 2.0f, emG = 2.1f, emB = 2.3f)
            drawLitMesh(model.taillightMesh, 1f, 0.1f, 0.1f, 1f, emR = 1.6f, emG = 0.1f, emB = 0.1f)

            // Flashing Red/Blue Police Roof Lightbar!
            val roofY = when (u.type) {
                PoliceUnitType.SUV -> 1.88f
                PoliceUnitType.SEDAN -> 1.50f
                else -> 1.24f
            }
            System.arraycopy(modelMatrix, 0, wheelMatrix, 0, 16)
            Matrix.translateM(wheelMatrix, 0, -0.1f, roofY, 0f)
            drawLitMeshWithMatrix(
                worldProps.policeLightbarRedMesh, wheelMatrix,
                1f, 0.08f, 0.14f, 1f,
                emR = if (strobeRed) 3.4f else 0.25f, emG = 0.05f, emB = 0.10f
            )
            drawLitMeshWithMatrix(
                worldProps.policeLightbarBlueMesh, wheelMatrix,
                0.08f, 0.45f, 1f, 1f,
                emR = 0.05f, emG = if (!strobeRed) 1.3f else 0.1f, emB = if (!strobeRed) 3.4f else 0.25f
            )

            // Wheels
            for (wi in model.wheels.indices) {
                val w = model.wheels[wi]
                System.arraycopy(modelMatrix, 0, wheelMatrix, 0, 16)
                Matrix.translateM(wheelMatrix, 0, w.x, w.y, w.z)
                Matrix.rotateM(wheelMatrix, 0, -Math.toDegrees(u.wheelSpinRad.toDouble()).toFloat(), 0f, 0f, 1f)
                Matrix.scaleM(wheelMatrix, 0, w.radius, w.radius, w.width)
                drawLitMeshWithMatrix(wheelMeshes.tireMesh, wheelMatrix, 0.10f, 0.11f, 0.13f, 1f)
                drawLitMeshWithMatrix(wheelMeshes.rimMesh, wheelMatrix, 0.78f, 0.82f, 0.88f, 1f, spec = 0.9f, shine = 64f)
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 6. Additive & Transparent Effects (Underglow, Thruster Flames, Smoke, Heli Searchlights, GPS)
    // ---------------------------------------------------------------------------------------------
    private fun drawTransparentEffects(state: com.example.game.GameUiState, env: LightingEnv, isGarage: Boolean) {
        val p = viewModel.physics
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glUseProgram(skyShader.programId)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(skyShader.uTexture, 0)

        // A. Custom Neon Underglow Ground Pool (Additive!)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
        if (state.customization.underglow != UnderglowStyle.NONE && p.altitudeMeters < 5.5f) {
            val fade = (1f - p.altitudeMeters / 5.5f).coerceIn(0f, 1f)
            val ug = resolveUnderglowColor(state.customization.underglow, fallback = Color(0xFF00E5FF))
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures.softGlow)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, 0.08f, p.y)
            Matrix.rotateM(modelMatrix, 0, -Math.toDegrees(p.heading.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, state.selectedCar.lengthMeters * 1.42f, 1f, state.selectedCar.widthMeters * 1.85f)
            drawEffectMesh(unitQuad, ug.red, ug.green, ug.blue, (0.58f + env.nightFactor * 0.28f) * fade, useTex = true)
        }

        // B. Headlight Ground Cones (Night / Fog / Headlights On)
        if (state.headlightsOn || env.nightFactor > 0.35f) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures.softGlow)
            buildCarModelMatrix(p.x, p.altitudeMeters + 0.14f, p.y, p.heading, 0f, 0f)
            Matrix.translateM(modelMatrix, 0, state.selectedCar.lengthMeters * 0.45f, 0f, 0f)
            drawEffectMesh(headlightConeMesh, 0.92f, 0.96f, 1.0f, 0.28f + env.nightFactor * 0.30f, useTex = true)
        }

        // C. Player Nitro / SpaceX Cold-Gas / Hyperion Plasma Rear Jet Plumes!
        if (p.isFlightThrusterActive || p.isNitroActive || p.backfireFlashSec > 0f) {
            val isPlasma = state.selectedCar.hasUnlimitedThrusters
            val isColdGas = p.isFlightThrusterActive && !isPlasma
            val r = when {
                isPlasma -> 0.88f
                isColdGas -> 0.45f
                else -> 1.0f
            }
            val g = when {
                isPlasma -> 0.32f
                isColdGas -> 0.96f
                else -> 0.56f
            }
            val b = when {
                isPlasma -> 1.0f
                isColdGas -> 1.0f
                else -> 0.14f
            }
            val flameLen = when {
                isPlasma && p.isFlightThrusterActive -> 3.4f
                p.isFlightThrusterActive -> 2.4f
                p.isNitroActive -> 1.8f
                else -> 0.85f
            } * (0.88f + sin(viewModel.simTimeSec * 65f) * 0.14f)

            val stanceDrop = if (state.customization.stanceLowered) 0.08f else 0f
            val tailX = -state.selectedCar.lengthMeters * 0.5f - 0.08f
            val ports = if (state.selectedCar.hasFlightThrusters) floatArrayOf(-0.66f, -0.26f, 0.26f, 0.66f) else floatArrayOf(-0.48f, 0.48f)
            for (pzOff in ports) {
                buildCarModelMatrix(p.x, p.altitudeMeters - stanceDrop, p.y, p.heading, p.bodyPitchRad, p.bodyRollRad)
                Matrix.translateM(modelMatrix, 0, tailX, 0.46f, pzOff)
                Matrix.scaleM(modelMatrix, 0, flameLen, 1.25f, 1.25f)
                drawEffectMesh(nitroFlameMesh, r, g, b, 0.92f, useTex = false)
            }
        }

        // D. Police Helicopter Searchlight Pools & Flying Police Tesla Jet Flames!
        if (!isGarage && viewModel.police.isActive) {
            val units = viewModel.police.units
            for (i in units.indices) {
                val u = units[i]
                if (u.type == PoliceUnitType.HELICOPTER) {
                    // Bright sweeping helicopter spotlight on the ground around the player!
                    val spotX = u.x + (p.x - u.x) * 0.65f
                    val spotZ = u.y + (p.y - u.y) * 0.65f
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures.softGlow)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, spotX, 0.10f, spotZ)
                    Matrix.scaleM(modelMatrix, 0, 19f, 1f, 19f)
                    drawEffectMesh(unitQuad, 0.88f, 0.95f, 1.0f, 0.42f + env.nightFactor * 0.35f, useTex = true)
                } else if (u.type == PoliceUnitType.FLYING_TESLA && u.jetActive) {
                    val redPhase = sin(u.sirenPhase) >= 0f
                    for (pzOff in floatArrayOf(-0.42f, 0.42f)) {
                        buildCarModelMatrix(u.x, u.altitude, u.y, u.heading, 0.16f, 0f)
                        Matrix.translateM(modelMatrix, 0, -2.42f, 0.46f, pzOff)
                        Matrix.scaleM(modelMatrix, 0, 2.2f, 1.1f, 1.1f)
                        drawEffectMesh(
                            nitroFlameMesh,
                            if (redPhase) 1.0f else 0.18f,
                            if (redPhase) 0.18f else 0.68f,
                            if (redPhase) 0.25f else 1.0f,
                            0.88f, useTex = false
                        )
                    }
                }
            }
        }

        // E. GPS Waypoint Sky Beacon
        state.waypoint?.let { wp ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, wp.x, 0f, wp.y)
            Matrix.rotateM(modelMatrix, 0, viewModel.simTimeSec * 45f, 0f, 1f, 0f)
            drawEffectMesh(gpsBeamMesh, 0.0f, 0.90f, 1.0f, 0.46f, useTex = false)
        }

        // F. Tire Smoke, Cold-Gas Cloud Trails & Plasma Plumes (Alpha Blended Billboards!)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures.smokeCloud)
        val parts = p.particles
        for (i in parts.indices) {
            val pt = parts[i]
            val t = (pt.life / pt.maxLife).coerceIn(0f, 1f)
            val sz = pt.radius * (1.25f + (1f - t) * 1.45f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, pt.x, pt.alt.coerceAtLeast(0.18f), pt.y)
            // Face camera billboard rotation
            val toCamYaw = Math.toDegrees(kotlin.math.atan2((camPosX - pt.x).toDouble(), (camPosZ - pt.y).toDouble())).toFloat()
            Matrix.rotateM(modelMatrix, 0, toCamYaw, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
            Matrix.rotateM(modelMatrix, 0, pt.rotDeg, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, sz, 1f, sz)

            when (pt.kind) {
                ParticleKind.COLD_GAS -> drawEffectMesh(unitQuad, 0.86f, 0.97f, 1.0f, t * 0.62f, useTex = true)
                ParticleKind.PLASMA_GAS -> drawEffectMesh(unitQuad, 0.84f, 0.36f, 1.0f, t * 0.68f, useTex = true)
                ParticleKind.TIRE_SMOKE -> drawEffectMesh(unitQuad, 0.88f, 0.90f, 0.94f, t * 0.48f, useTex = true)
                ParticleKind.NITRO_FLAME -> drawEffectMesh(unitQuad, 1.0f, 0.62f, 0.16f, t * 0.72f, useTex = true)
                ParticleKind.SPARK -> drawEffectMesh(unitQuad, 1.0f, 0.86f, 0.35f, t * 0.85f, useTex = true)
                ParticleKind.RAIN_SPRAY -> drawEffectMesh(unitQuad, 0.72f, 0.84f, 0.96f, t * 0.35f, useTex = true)
            }
        }

        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun resolveUnderglowColor(style: UnderglowStyle, fallback: Color): Color {
        val t = viewModel.simTimeSec
        return when (style) {
            UnderglowStyle.NONE -> fallback
            UnderglowStyle.POLICE -> if (sin(t * 14f) >= 0f) Color(0xFFFF1E42) else Color(0xFF1E88FF)
            UnderglowStyle.RAINBOW -> Color(
                red = (sin(t * 2.4f) * 0.5f + 0.5f).coerceIn(0.1f, 1f),
                green = (sin(t * 2.4f + 2.1f) * 0.5f + 0.5f).coerceIn(0.1f, 1f),
                blue = (sin(t * 2.4f + 4.2f) * 0.5f + 0.5f).coerceIn(0.1f, 1f)
            )
            else -> style.color
        }
    }

    private fun buildCarModelMatrix(wx: Float, wy: Float, wz: Float, heading: Float, pitchRad: Float, rollRad: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, wx, wy, wz)
        Matrix.rotateM(modelMatrix, 0, -Math.toDegrees(heading.toDouble()).toFloat(), 0f, 1f, 0f)
        if (abs(pitchRad) > 0.001f) {
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(pitchRad.toDouble()).toFloat(), 0f, 0f, 1f)
        }
        if (abs(rollRad) > 0.001f) {
            Matrix.rotateM(modelMatrix, 0, Math.toDegrees(rollRad.toDouble()).toFloat(), 1f, 0f, 0f)
        }
    }

    private fun drawLitMesh(
        mesh: GlMesh,
        r: Float, g: Float, b: Float, a: Float,
        emR: Float = 0f, emG: Float = 0f, emB: Float = 0f,
        texId: Int = 0, uvU: Float = 1f, uvV: Float = 1f,
        spec: Float = 0.25f, shine: Float = 24f, clearcoat: Float = 0f,
        wetness: Float = 0f, nightWindowGlow: Float = 0f
    ) {
        drawLitMeshWithMatrix(mesh, modelMatrix, r, g, b, a, emR, emG, emB, texId, uvU, uvV, spec, shine, clearcoat, wetness, nightWindowGlow)
    }

    private fun drawLitMeshWithMatrix(
        mesh: GlMesh,
        mat: FloatArray,
        r: Float, g: Float, b: Float, a: Float,
        emR: Float = 0f, emG: Float = 0f, emB: Float = 0f,
        texId: Int = 0, uvU: Float = 1f, uvV: Float = 1f,
        spec: Float = 0.25f, shine: Float = 24f, clearcoat: Float = 0f,
        wetness: Float = 0f, nightWindowGlow: Float = 0f
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, mat, 0)
        GLES20.glUniformMatrix4fv(litShader.uMvpMatrix, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(litShader.uModelMatrix, 1, false, mat, 0)
        GLES20.glUniform4f(litShader.uBaseColor, r, g, b, a)
        GLES20.glUniform3f(litShader.uEmissive, emR, emG, emB)
        GLES20.glUniform1f(litShader.uSpecularStrength, spec)
        GLES20.glUniform1f(litShader.uShininess, shine)
        GLES20.glUniform1f(litShader.uClearcoat, clearcoat)
        GLES20.glUniform1f(litShader.uWetness, wetness)
        GLES20.glUniform1f(litShader.uNightWindowGlow, nightWindowGlow)
        GLES20.glUniform2f(litShader.uUvScale, uvU, uvV)

        if (texId != 0) {
            GLES20.glUniform1f(litShader.uUseTexture, 1f)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        } else {
            GLES20.glUniform1f(litShader.uUseTexture, 0f)
        }
        mesh.drawLit(litShader)
    }

    private fun drawEffectMesh(mesh: GlMesh, r: Float, g: Float, b: Float, a: Float, useTex: Boolean) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(skyShader.uMvpMatrix, 1, false, mvpMatrix, 0)
        GLES20.glUniform4f(skyShader.uColorBottom, r, g, b, a)
        GLES20.glUniform4f(skyShader.uColorTop, r, g, b, a)
        GLES20.glUniform1f(skyShader.uUseTexture, if (useTex) 1f else 0f)
        mesh.drawUnlit(skyShader)
    }

    private data class LightingEnv(
        val sunDirX: Float, val sunDirY: Float, val sunDirZ: Float,
        val sunR: Float, val sunG: Float, val sunB: Float,
        val skyAmbR: Float, val skyAmbG: Float, val skyAmbB: Float,
        val gndAmbR: Float, val gndAmbG: Float, val gndAmbB: Float,
        val skyZenR: Float, val skyZenG: Float, val skyZenB: Float,
        val skyHorizR: Float, val skyHorizG: Float, val skyHorizB: Float,
        val fogR: Float, val fogG: Float, val fogB: Float,
        val fogStart: Float, val fogEnd: Float,
        val nightFactor: Float, val sunsetFactor: Float, val cloudCover: Float, val spaceFactor: Float
    )

    private fun computeLighting(hour: Float, weather: WeatherMode, altitude: Float): LightingEnv {
        val h = ((hour % 24f) + 24f) % 24f
        val night = when {
            h < 5.2f || h > 20.5f -> 1f
            h < 7.2f -> 1f - (h - 5.2f) / 2.0f
            h > 18.2f -> (h - 18.2f) / 2.3f
            else -> 0f
        }.coerceIn(0f, 1f)

        val sunset = when {
            h in 5.5f..8.0f -> 1f - abs(h - 6.75f) / 1.25f
            h in 16.8f..19.8f -> 1f - abs(h - 18.3f) / 1.5f
            else -> 0f
        }.coerceIn(0f, 1f)

        val space = ((altitude - 260f) / 520f).coerceIn(0f, 1f)

        // Bright vibrant crisp daylight sky matching user's screenshots/video!
        var zenR = lerp(0.14f, 0.02f, night)
        var zenG = lerp(0.54f, 0.04f, night)
        var zenB = lerp(0.88f, 0.12f, night)
        var horR = lerp(0.76f, 0.06f, night)
        var horG = lerp(0.92f, 0.10f, night)
        var horB = lerp(0.99f, 0.20f, night)

        if (sunset > 0.01f) {
            horR = lerp(horR, 0.98f, sunset * 0.72f)
            horG = lerp(horG, 0.54f, sunset * 0.72f)
            horB = lerp(horB, 0.34f, sunset * 0.72f)
        }
        if (space > 0.01f) {
            zenR = lerp(zenR, 0.01f, space)
            zenG = lerp(zenG, 0.02f, space)
            zenB = lerp(zenB, 0.06f, space)
        }

        val sunAngle = ((h - 6f) / 12f * PI).toFloat().coerceIn(0.28f, PI.toFloat() - 0.28f)
        val sx = cos(sunAngle) * 0.62f
        val sy = sin(sunAngle).coerceAtLeast(0.32f)
        val sz = 0.56f
        val sl = kotlin.math.sqrt(sx * sx + sy * sy + sz * sz)

        val fogMul = when (weather) {
            WeatherMode.FOG -> 0.42f
            WeatherMode.RAIN -> 0.72f
            WeatherMode.CLEAR -> 1.0f
        }
        val clouds = when (weather) {
            WeatherMode.CLEAR -> 0.42f
            WeatherMode.RAIN -> 0.85f
            WeatherMode.FOG -> 0.75f
        }

        return LightingEnv(
            sunDirX = sx / sl, sunDirY = sy / sl, sunDirZ = sz / sl,
            sunR = lerp(1.16f, 0.22f, night),
            sunG = lerp(1.10f, 0.30f, night),
            sunB = lerp(0.98f, 0.48f, night),
            skyAmbR = lerp(0.58f, 0.14f, night),
            skyAmbG = lerp(0.72f, 0.18f, night),
            skyAmbB = lerp(0.86f, 0.30f, night),
            gndAmbR = lerp(0.32f, 0.08f, night),
            gndAmbG = lerp(0.35f, 0.10f, night),
            gndAmbB = lerp(0.40f, 0.14f, night),
            skyZenR = zenR, skyZenG = zenG, skyZenB = zenB,
            skyHorizR = horR, skyHorizG = horG, skyHorizB = horB,
            fogR = horR * (if (weather == WeatherMode.RAIN) 0.84f else 1f),
            fogG = horG * (if (weather == WeatherMode.RAIN) 0.88f else 1f),
            fogB = horB * (if (weather == WeatherMode.RAIN) 0.94f else 1f),
            fogStart = 185f * fogMul,
            fogEnd = 580f * fogMul,
            nightFactor = night,
            sunsetFactor = sunset,
            cloudCover = clouds,
            spaceFactor = space
        )
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
