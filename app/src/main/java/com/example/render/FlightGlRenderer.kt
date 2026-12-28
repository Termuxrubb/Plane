package com.example.render

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.SystemClock
import android.util.Log
import com.example.core.*
import com.example.sim.RenderFrameState
import com.example.sim.SimulationController
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

/**
 * Real-time OpenGL ES 3.0 Game Renderer (Unity-style componentized loop).
 * Renders atmospheric sky, animated ocean, biome terrain, departure & destination airports,
 * detailed commercial airliner fleet, articulated humans, service vehicles, clouds, and weather VFX.
 */
class FlightGlRenderer(
    private val sim: SimulationController,
    private val onGlError: (String) -> Unit
) : GLSurfaceView.Renderer {

    private var pbrShader: GlShaderProgram? = null
    private var skyShader: GlShaderProgram? = null
    private var oceanShader: GlShaderProgram? = null
    private var particleShader: GlShaderProgram? = null

    private var skyVao = 0; private var skyVbo = 0
    private var oceanVao = 0; private var oceanVbo = 0; private var oceanVertCount = 0
    private var particleVao = 0; private var particleVbo = 0
    private var particleData = FloatArray(1100 * 3)
    private var particleBuffer: FloatBuffer? = null

    private var aircraftMeshes: AircraftMeshSet? = null
    private var loadedAircraftKey = ""

    private var depAirportMeshes: AirportMeshSet? = null
    private var loadedDepKey = ""
    private var arrAirportMeshes: AirportMeshSet? = null
    private var loadedArrKey = ""

    private val terrainManager = TerrainChunkManager()

    private var playerRig: HumanRigMeshes? = null
    private var loadedOutfitKey = ""
    private var passengerRigA: HumanRigMeshes? = null
    private var passengerRigB: HumanRigMeshes? = null
    private var vehicleMeshes: Map<VehicleKind, GlMesh> = emptyMap()
    private var aiJetMesh: GlMesh? = null
    private var cloudMesh: GlMesh? = null
    private var lightSphere: GlMesh? = null
    private var shadowDisc: GlMesh? = null
    private var boardingStairs: GlMesh? = null
    private var approachRing: GlMesh? = null

    private val projMat = FloatArray(16)
    private val viewMat = FloatArray(16)
    private val vpMat = FloatArray(16)
    private val viewNoTrans = FloatArray(16)
    private val vpNoTrans = FloatArray(16)
    private val modelMat = FloatArray(16)
    private val mvpMat = FloatArray(16)
    private val normalMat = FloatArray(9)

    private var viewportW = 1280
    private var viewportH = 720
    private var lastFrameNs = 0L
    private var smoothCamPos = Vec3(0f, 12f, 45f)
    private var smoothCamTarget = Vec3(0f, 3f, 0f)
    private var camInitialized = false

    // Adaptive FPS & thermal monitor
    private var fpsAccum = 0f
    private var fpsFrames = 0
    private var slowSeconds = 0f

    // Reusable lighting vectors
    private var sunDir = Vec3(0.45f, 0.65f, -0.5f).normalized()
    private var sunColor = Vec3(1f, 0.96f, 0.88f)
    private var zenithColor = Vec3(0.14f, 0.36f, 0.72f)
    private var horizonColor = Vec3(0.68f, 0.80f, 0.92f)
    private var sunGlowColor = Vec3(1f, 0.85f, 0.60f)
    private var skyAmbient = Vec3(0.38f, 0.50f, 0.68f)
    private var groundBounce = Vec3(0.22f, 0.20f, 0.16f)
    private var fogColor = Vec3(0.65f, 0.78f, 0.90f)
    private var nightFactor = 0f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        try {
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            GLES30.glEnable(GLES30.GL_CULL_FACE)
            GLES30.glCullFace(GLES30.GL_BACK)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

            pbrShader = GlShaderProgram(FlightShaders.PBR_VERT, FlightShaders.PBR_FRAG, "pbr")
            skyShader = GlShaderProgram(FlightShaders.SKY_VERT, FlightShaders.SKY_FRAG, "sky")
            oceanShader = GlShaderProgram(FlightShaders.OCEAN_VERT, FlightShaders.OCEAN_FRAG, "ocean")
            particleShader = GlShaderProgram(FlightShaders.PARTICLE_VERT, FlightShaders.PARTICLE_FRAG, "particle")

            initSkyBuffers()
            initOceanBuffers()
            initParticleBuffers()

            // Shared static rigs & props
            loadedOutfitKey = ""
            passengerRigA = AircraftAndHumanMeshes.buildHumanRig(0xFF0EA5E9, 0xFF1E293B, 0xFFE5B899, 0xFF2E221B, isPilot = false)
            passengerRigB = AircraftAndHumanMeshes.buildHumanRig(0xFFE11D48, 0xFF334155, 0xFFC68D64, 0xFF181414, isPilot = false)
            vehicleMeshes = mapOf(
                VehicleKind.BAGGAGE_TRACTOR to WorldAndAirportMeshes.buildVehicleMesh(VehicleKind.BAGGAGE_TRACTOR, 0xFFF59E0B),
                VehicleKind.FUEL_TANKER to WorldAndAirportMeshes.buildVehicleMesh(VehicleKind.FUEL_TANKER, 0xFF0EA5E9),
                VehicleKind.SHUTTLE_BUS to WorldAndAirportMeshes.buildVehicleMesh(VehicleKind.SHUTTLE_BUS, 0xFF10B981),
                VehicleKind.OPS_VAN to WorldAndAirportMeshes.buildVehicleMesh(VehicleKind.OPS_VAN, 0xFFE2E8F0),
                VehicleKind.FOLLOW_ME to WorldAndAirportMeshes.buildVehicleMesh(VehicleKind.FOLLOW_ME, 0xFFFACC15)
            )
            val aiSpec = GameCatalogData.aircraftById("a320neo")
            val aiLiv = GameCatalogData.liveryById("crimson_apex")
            val aiSet = AircraftAndHumanMeshes.buildAircraft(aiSpec, aiLiv)
            aiJetMesh = aiSet.airframe
            aiSet.gear.dispose()
            aiSet.fans.dispose()
            aiSet.flaps.dispose()
            aiSet.aileronLeft.dispose()
            aiSet.aileronRight.dispose()
            aiSet.elevators.dispose()
            aiSet.rudder.dispose()
            aiSet.spoilers.dispose()
            aiSet.cabinInterior.dispose()
            aiSet.cockpitInterior.dispose()
            aiSet.yokeLeft.dispose()
            aiSet.yokeRight.dispose()
            aiSet.throttleLever.dispose()
            cloudMesh = WorldAndAirportMeshes.buildCloudCluster()
            lightSphere = WorldAndAirportMeshes.buildLightSphere()
            shadowDisc = WorldAndAirportMeshes.buildShadowDisc()
            boardingStairs = WorldAndAirportMeshes.buildBoardingStairs()
            approachRing = WorldAndAirportMeshes.buildApproachRing()

            // Reset keys so dynamic meshes rebuild cleanly after any EGL context restore
            loadedAircraftKey = ""
            loadedDepKey = ""
            loadedArrKey = ""
            terrainManager.reset()
            camInitialized = false
            lastFrameNs = SystemClock.elapsedRealtimeNanos()
        } catch (e: Exception) {
            Log.e("FlightGlRenderer", "GL init error", e)
            onGlError(e.message ?: "OpenGL ES 3.0 initialization error.")
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewportW, viewportH)
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = SystemClock.elapsedRealtimeNanos()
        val dt = ((nowNs - lastFrameNs) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
        lastFrameNs = nowNs

        // Advance authoritative simulation
        sim.update(dt)
        val state = sim.latestRenderState

        // Measure FPS & thermal adaptive scaling
        fpsAccum += dt
        fpsFrames++
        if (fpsAccum >= 1.0f) {
            val fps = (fpsFrames / fpsAccum).roundToInt().coerceIn(1, 120)
            sim.measuredFps = fps
            if (fps < 22) slowSeconds += fpsAccum else slowSeconds = (slowSeconds - 0.5f).coerceAtLeast(0f)
            if (slowSeconds > 6f && !sim.thermalReduced) sim.thermalReduced = true
            fpsAccum = 0f
            fpsFrames = 0
        }

        ensureDynamicAssets(state)
        computeAtmosphere(state.world)
        updateCamera(state, dt)

        GLES30.glClearColor(fogColor.x, fogColor.y, fogColor.z, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val aspect = viewportW.toFloat() / viewportH.toFloat()
        val fovRad = when (state.cameraMode) {
            CameraMode.COCKPIT_WIDE -> 66f
            CameraMode.PILOT_EYE, CameraMode.PLAYER_FIRST_PERSON -> 58f
            CameraMode.CINEMATIC -> 44f
            else -> 54f
        } * MathUtil.DEG_TO_RAD
        Mat4Util.perspective(projMat, fovRad, aspect, 0.35f, 34000f)
        Mat4Util.lookAt(viewMat, smoothCamPos, smoothCamTarget, Vec3.UP)
        vpMat.fill(0f)
        System.arraycopy(projMat, 0, vpMat, 0, 16)
        Mat4Util.multiply(vpMat, projMat, viewMat)

        // 1. Sky Dome
        drawSkyDome(state.world)

        // 2. Main PBR Lit World
        val pbr = pbrShader ?: return
        pbr.use()
        bindPbrGlobals(pbr, state)

        // Infinite Streamed Open-World Terrain Chunks (domain-warped fBm + ridged peaks + hillside forests!)
        terrainManager.updateAndDraw(
            pbr = pbr,
            camPos = smoothCamPos,
            dep = state.depAirport,
            destWorldPos = state.world.destWorldPos,
            graphics = state.graphics
        ) { mesh, mat ->
            drawPbrMesh(pbr, mesh, mat, 1f)
        }

        // Departure Airport (at origin)
        depAirportMeshes?.let { am ->
            Mat4Util.identity(modelMat)
            drawPbrMesh(pbr, am.staticWorld, modelMat, 1f)
            drawPbrMesh(pbr, am.emissiveLights, modelMat, 1f)
            // Rotating radar dish atop control tower
            Mat4Util.composeEuler(modelMat, Vec3(-268f, 59.8f, -245f), state.world.elapsedSec * 1.1f, 0f, 0f)
            drawPbrMesh(pbr, am.radarDish, modelMat, 1f)
            // Animated windsock responding to live wind direction & gust flutter
            val depRHalf = state.depAirport.runwayLengthM.coerceIn(2200f, 4400f) * 0.5f
            val windFlutter = sin(state.world.elapsedSec * (3.5f + state.world.windSpeedMps * 0.4f)) * 0.08f
            val droop = (1f - (state.world.windSpeedMps / 16f).coerceIn(0f, 1f)) * 0.45f
            Mat4Util.composeEuler(modelMat, Vec3(56f, 7.1f, depRHalf - 210f), state.world.windDirRad + windFlutter, -droop, 0f)
            drawPbrMesh(pbr, am.windsock, modelMat, 1f)
        }

        // Destination Airport (ahead along route)
        arrAirportMeshes?.let { am ->
            val dp = state.world.destWorldPos
            Mat4Util.composeEuler(modelMat, dp, 0f, 0f, 0f)
            drawPbrMesh(pbr, am.staticWorld, modelMat, 1f)
            drawPbrMesh(pbr, am.emissiveLights, modelMat, 1f)
            Mat4Util.composeEuler(modelMat, Vec3(dp.x - 268f, 59.8f, dp.z - 245f), state.world.elapsedSec * 1.1f, 0f, 0f)
            drawPbrMesh(pbr, am.radarDish, modelMat, 1f)
            val arrRHalf = state.arrAirport.runwayLengthM.coerceIn(2200f, 4400f) * 0.5f
            val windFlutter = sin(state.world.elapsedSec * (3.5f + state.world.windSpeedMps * 0.4f)) * 0.08f
            val droop = (1f - (state.world.windSpeedMps / 16f).coerceIn(0f, 1f)) * 0.45f
            Mat4Util.composeEuler(modelMat, Vec3(dp.x + 56f, dp.y + 7.1f, dp.z + arrRHalf - 210f), state.world.windDirRad + windFlutter, -droop, 0f)
            drawPbrMesh(pbr, am.windsock, modelMat, 1f)
        }

        // 3. Player's Aircraft + Contact Shadow + Parked Boarding Airstairs
        drawAircraft(pbr, state)
        shadowDisc?.let { sd ->
            // Aircraft soft ground shadow (scales & fades softly with altitude AGL)
            val alt = state.aircraft.altitudeAglM
            if (alt < 120f) {
                val shadowAlpha = (0.42f * (1f - alt / 120f)).coerceIn(0f, 0.42f)
                val sw = state.aircraftSpec.wingspan * 0.42f
                val sl = state.aircraftSpec.fuselageLength * 0.46f
                Mat4Util.composeEuler(modelMat, Vec3(state.aircraft.pos.x, 0.09f, state.aircraft.pos.z), state.aircraft.yaw, 0f, 0f, sw, 1f, sl)
                GLES30.glDepthMask(false)
                drawPbrMesh(pbr, sd, modelMat, shadowAlpha)
                GLES30.glDepthMask(true)
            }
        }
        if (state.aircraft.onGround && state.aircraft.airspeedMps < 1.2f && state.controls.parkingBrake) {
            boardingStairs?.let { stairs ->
                val spec = state.aircraftSpec
                val localStairs = Vec3(-spec.fuselageRadius - 3.3f, 0f, -spec.fuselageLength * 0.30f)
                val ws = state.aircraft.pos + MathUtil.rotateLocalToWorld(localStairs, state.aircraft.yaw, 0f, 0f)
                Mat4Util.composeEuler(modelMat, Vec3(ws.x, 0f, ws.z), state.aircraft.yaw, 0f, 0f)
                drawPbrMesh(pbr, stairs, modelMat, 1f)
            }
        }

        // Glowing Approach Glideslope Corridor Gates guiding landing into destination runway!
        if (!state.aircraft.onGround && state.world.distanceToDestM < 5200f) {
            approachRing?.let { ring ->
                val dp = state.world.destWorldPos
                val rHalf = state.arrAirport.runwayLengthM * 0.5f
                GLES30.glDisable(GLES30.GL_CULL_FACE)
                for (i in 1..4) {
                    val gz = dp.z + rHalf + i * 520f
                    val gy = 26f + i * 44f
                    Mat4Util.composeEuler(modelMat, Vec3(dp.x, gy, gz), 0f, 0f, 0f)
                    drawPbrMesh(pbr, ring, modelMat, 0.55f)
                }
                GLES30.glEnable(GLES30.GL_CULL_FACE)
            }
        }

        // 4. Local AI Traffic Aircraft (clearly distant scenic circuits)
        if (state.graphics.showTraffic) {
            aiJetMesh?.let { jet ->
                state.aiAircraft.forEach { ai ->
                    Mat4Util.composeEuler(modelMat, ai.pos, ai.yaw, ai.pitch, ai.roll, 0.85f, 0.85f, 0.85f)
                    drawPbrMesh(pbr, jet, modelMat, 1f)
                }
            }
            // Airport Service Vehicles on apron loops + grounded shadow discs
            state.vehicles.forEach { v ->
                vehicleMeshes[v.kind]?.let { vm ->
                    Mat4Util.composeEuler(modelMat, v.pos, v.yaw, 0f, 0f)
                    drawPbrMesh(pbr, vm, modelMat, 1f)
                    shadowDisc?.let { sd ->
                        Mat4Util.composeEuler(modelMat, Vec3(v.pos.x, 0.08f, v.pos.z), v.yaw, 0f, 0f, 2.2f, 1f, 4.4f)
                        GLES30.glDepthMask(false)
                        drawPbrMesh(pbr, sd, modelMat, 0.34f)
                        GLES30.glDepthMask(true)
                    }
                }
            }
        }

        // 5. Articulated Human Player (hidden in first-person or pilot-eye view to avoid clipping!)
        val showPlayerMesh = state.cameraMode == CameraMode.PLAYER_THIRD_PERSON ||
            (state.player.zone == PlayerZone.AIRPORT_APRON && state.cameraMode != CameraMode.PLAYER_FIRST_PERSON)
        if (showPlayerMesh) {
            playerRig?.let { rig ->
                drawHuman(pbr, rig, state.player.pos, state.player.yaw, state.player.walkCycle, state.player.isSitting)
                shadowDisc?.let { sd ->
                    Mat4Util.composeEuler(modelMat, Vec3(state.player.pos.x, 0.08f, state.player.pos.z), 0f, 0f, 0f, 0.48f, 1f, 0.48f)
                    GLES30.glDepthMask(false)
                    drawPbrMesh(pbr, sd, modelMat, 0.36f)
                    GLES30.glDepthMask(true)
                }
            }
        }

        // 6. Rigged Passengers boarding/waiting/deboarding near gate
        val maxPax = state.graphics.showPassengers
        state.passengers.take(maxPax).forEachIndexed { idx, p ->
            if (p.pos.y >= -1f && p.phase != PassengerPhase.SEATED) {
                val rig = if (idx % 2 == 0) passengerRigA else passengerRigB
                if (rig != null) {
                    val walking = p.phase == PassengerPhase.WALKING_TO_BOARD || p.phase == PassengerPhase.DEBOARDING
                    drawHuman(pbr, rig, p.pos, p.yaw, if (walking) p.walkCycle else 0f, false)
                }
            }
        }

        // 7. Animated Ocean Plane (coastal airports & world horizon)
        drawOcean(state.world)

        // 8. Volumetric-feel Cloud Layers
        if (state.graphics.showClouds && state.world.cloudCoverage > 0.2f) {
            drawClouds(pbr, state.world)
        }

        // 9. Weather Particles (Rain / Snow / Dust) + Touchdown Smoke/Spray Burst VFX
        val insideAircraft = state.cameraMode == CameraMode.PILOT_EYE ||
            state.cameraMode == CameraMode.COCKPIT_WIDE ||
            state.cameraMode == CameraMode.CABIN_WINDOW
        if (!insideAircraft) {
            drawWeatherParticles(state)
            if (state.aircraft.touchdownBurstTimer > 0.05f) {
                drawTouchdownSmoke(pbr, state)
            }
        }
    }

    private fun drawTouchdownSmoke(pbr: GlShaderProgram, state: RenderFrameState) {
        val puff = cloudMesh ?: return
        val t = (1.6f - state.aircraft.touchdownBurstTimer).coerceIn(0f, 1.6f)
        val alpha = ((1f - t / 1.6f) * 0.45f).coerceIn(0f, 0.45f)
        val ac = state.aircraft
        val track = state.aircraftSpec.mainGearTrackX
        for (side in listOf(-1f, 1f)) {
            val local = Vec3(side * track, -state.aircraftSpec.gearHeight + 0.8f + t * 1.4f, state.aircraftSpec.mainGearZ + t * 8f)
            val wp = ac.pos + MathUtil.rotateLocalToWorld(local, ac.yaw, 0f, 0f)
            val sc = 0.015f + t * 0.028f
            Mat4Util.composeEuler(modelMat, wp, t * 1.2f, 0f, 0f, sc, sc * 0.65f, sc)
            drawPbrMesh(pbr, puff, modelMat, alpha)
        }
    }

    private fun drawAircraft(pbr: GlShaderProgram, state: RenderFrameState) {
        val am = aircraftMeshes ?: return
        val ac = state.aircraft
        val spec = state.aircraftSpec
        val compressedPos = Vec3(ac.pos.x, ac.pos.y - ac.gearCompression, ac.pos.z)

        // Main airframe
        Mat4Util.composeEuler(modelMat, compressedPos, ac.yaw, ac.pitch, ac.roll)
        drawPbrMesh(pbr, am.airframe, modelMat, 1f)

        // Flaps (hinged downward when deployed)
        if (ac.flapDeploy > 0.02f) {
            Mat4Util.composeEuler(modelMat, compressedPos, ac.yaw, ac.pitch, ac.roll)
            Mat4Util.translate(modelMat, 0f, -ac.flapDeploy * 0.24f, ac.flapDeploy * 0.36f)
            drawPbrMesh(pbr, am.flaps, modelMat, 1f)
        }

        // Live Animated Control Surfaces (Ailerons, Elevators, Rudder, Speedbrake Spoilers)
        val ailAngle = ac.aileronDefl * 26f * MathUtil.DEG_TO_RAD
        Mat4Util.composeEuler(modelMat, compressedPos, ac.yaw, ac.pitch, ac.roll)
        Mat4Util.translate(modelMat, am.aileronLeftPivot.x, am.aileronLeftPivot.y, am.aileronLeftPivot.z)
        Mat4Util.rotateAxis(modelMat, ailAngle, 1f, 0f, 0f)
        drawPbrMesh(pbr, am.aileronLeft, modelMat, 1f)

        Mat4Util.composeEuler(modelMat, compressedPos, ac.yaw, ac.pitch, ac.roll)
        Mat4Util.translate(modelMat, am.aileronRightPivot.x, am.aileronRightPivot.y, am.aileronRightPivot.z)
        Mat4Util.rotateAxis(modelMat, -ailAngle, 1f, 0f, 0f)
        drawPbrMesh(pbr, am.aileronRight, modelMat, 1f)

        Mat4Util.composeEuler(modelMat, compressedPos, ac.yaw, ac.pitch, ac.roll)
        Mat4Util.translate(modelMat, am.elevatorPivot.x, am.elevatorPivot.y, am.elevatorPivot.z)
        Mat4Util.rotateAxis(modelMat, -ac.elevatorDefl * 24f * MathUtil.DEG_TO_RAD, 1f, 0f, 0f)
        drawPbrMesh(pbr, am.elevators, modelMat, 1f)

        Mat4Util.composeEuler(modelMat, compressedPos, ac.yaw, ac.pitch, ac.roll)
        Mat4Util.translate(modelMat, am.rudderPivot.x, am.rudderPivot.y, am.rudderPivot.z)
        Mat4Util.rotateAxis(modelMat, ac.rudderDefl * 26f * MathUtil.DEG_TO_RAD, 0f, 1f, 0f)
        drawPbrMesh(pbr, am.rudder, modelMat, 1f)

        if (ac.spoilerDeploy > 0.02f) {
            Mat4Util.composeEuler(modelMat, compressedPos, ac.yaw, ac.pitch, ac.roll)
            Mat4Util.translate(modelMat, am.spoilerPivot.x, am.spoilerPivot.y, am.spoilerPivot.z)
            Mat4Util.rotateAxis(modelMat, -ac.spoilerDeploy * 36f * MathUtil.DEG_TO_RAD, 1f, 0f, 0f)
            drawPbrMesh(pbr, am.spoilers, modelMat, 1f)
        }

        // Landing Gear (scales smoothly into belly as retracted)
        if (ac.gearDeploy > 0.05f) {
            Mat4Util.composeEuler(modelMat, compressedPos, ac.yaw, ac.pitch, ac.roll)
            Mat4Util.translate(modelMat, 0f, (1f - ac.gearDeploy) * 1.9f, 0f)
            Mat4Util.scale(modelMat, 1f, ac.gearDeploy.coerceAtLeast(0.1f), 1f)
            drawPbrMesh(pbr, am.gear, modelMat, 1f)
        }

        // Spinning Turbofan Blades inside each engine nacelle (2 or 4 engines!)
        val r = spec.fuselageRadius
        val halfSpan = spec.wingspan * 0.5f
        val dihedralY = tan(spec.wingDihedralDeg * MathUtil.DEG_TO_RAD) * (halfSpan - r * 0.8f)
        val wingRootY = -r * 0.58f
        for (i in 0 until spec.engineCount) {
            val ex = spec.enginePositionsX[i]
            val frac = ((abs(ex) - r * 0.7f) / (halfSpan - r * 0.7f)).coerceIn(0f, 1f)
            val ey = wingRootY + dihedralY * frac - spec.engineDropY
            val ez = spec.enginePositionsZ[i]
            Mat4Util.composeEuler(modelMat, compressedPos, ac.yaw, ac.pitch, ac.roll)
            Mat4Util.translate(modelMat, ex, ey, ez)
            Mat4Util.rotateAxis(modelMat, ac.fanSpinRad + i * 0.8f, 0f, 0f, 1f)
            drawPbrMesh(pbr, am.fans, modelMat, 1f)
        }

        // Interior Cabin & Cockpit + Live Animated Yokes/Sidesticks & Throttle Levers
        val inCabin = state.cameraMode == CameraMode.CABIN_WINDOW ||
            state.cameraMode == CameraMode.COCKPIT_WIDE ||
            state.cameraMode == CameraMode.PILOT_EYE ||
            state.player.zone != PlayerZone.AIRPORT_APRON
        if (inCabin) {
            Mat4Util.composeEuler(modelMat, compressedPos, ac.yaw, ac.pitch, ac.roll)
            drawPbrMesh(pbr, am.cabinInterior, modelMat, 1f)
            drawPbrMesh(pbr, am.cockpitInterior, modelMat, 1f)

            val stickPitch = state.controls.pitchInput * 14f * MathUtil.DEG_TO_RAD
            val stickRoll = -state.controls.rollInput * 28f * MathUtil.DEG_TO_RAD
            Mat4Util.composeEuler(modelMat, compressedPos, ac.yaw, ac.pitch, ac.roll)
            Mat4Util.translate(modelMat, am.yokeLeftPivot.x, am.yokeLeftPivot.y, am.yokeLeftPivot.z)
            Mat4Util.rotateAxis(modelMat, stickPitch, 1f, 0f, 0f)
            Mat4Util.rotateAxis(modelMat, stickRoll, 0f, 0f, 1f)
            drawPbrMesh(pbr, am.yokeLeft, modelMat, 1f)

            Mat4Util.composeEuler(modelMat, compressedPos, ac.yaw, ac.pitch, ac.roll)
            Mat4Util.translate(modelMat, am.yokeRightPivot.x, am.yokeRightPivot.y, am.yokeRightPivot.z)
            Mat4Util.rotateAxis(modelMat, stickPitch, 1f, 0f, 0f)
            Mat4Util.rotateAxis(modelMat, stickRoll, 0f, 0f, 1f)
            drawPbrMesh(pbr, am.yokeRight, modelMat, 1f)

            val thrAngle = (22f - state.controls.throttleTarget * 48f) * MathUtil.DEG_TO_RAD
            Mat4Util.composeEuler(modelMat, compressedPos, ac.yaw, ac.pitch, ac.roll)
            Mat4Util.translate(modelMat, am.throttlePivot.x, am.throttlePivot.y, am.throttlePivot.z)
            Mat4Util.rotateAxis(modelMat, thrAngle, 1f, 0f, 0f)
            drawPbrMesh(pbr, am.throttleLever, modelMat, 1f)
        }

        // Aircraft Exterior Lighting (Nav Red/Green, Strobe Flash, Anti-Collision Beacon, Nose Landing Light)
        lightSphere?.let { bulb ->
            val strobeOn = state.controls.strobeLights && (sin(state.world.elapsedSec * 9.5f) > 0.90f)
            val beaconOn = state.controls.beaconLights && (sin(state.world.elapsedSec * 4.5f) > 0.72f)
            val sweepZ = tan(spec.wingSweepDeg * MathUtil.DEG_TO_RAD) * (halfSpan - r * 0.8f)
            val tipZ = spec.wingZOffset - spec.wingRootChord * 0.12f + sweepZ
            val tipY = wingRootY + dihedralY

            fun drawBulb(lx: Float, ly: Float, lz: Float, scale: Float, cr: Float, cg: Float, cb: Float) {
                Mat4Util.composeEuler(modelMat, compressedPos, ac.yaw, ac.pitch, ac.roll)
                Mat4Util.translate(modelMat, lx, ly, lz)
                Mat4Util.scale(modelMat, scale, scale, scale)
                GLES30.glUniform3f(pbr.uniform("uFogColor"), cr, cg, cb)
                drawPbrMesh(pbr, bulb, modelMat, 0.95f)
            }

            if (state.controls.navLights) {
                drawBulb(-halfSpan, tipY, tipZ, 0.36f, 1f, 0.12f, 0.12f)
                drawBulb(halfSpan, tipY, tipZ, 0.36f, 0.12f, 1f, 0.32f)
            }
            if (strobeOn) {
                drawBulb(-halfSpan, tipY, tipZ + 0.3f, 0.58f, 1f, 1f, 1f)
                drawBulb(halfSpan, tipY, tipZ + 0.3f, 0.58f, 1f, 1f, 1f)
            }
            if (beaconOn) {
                drawBulb(0f, r * 1.15f, -2f, 0.42f, 1f, 0.14f, 0.10f)
                drawBulb(0f, -r * 0.9f, -1f, 0.38f, 1f, 0.14f, 0.10f)
            }
            if (state.controls.landingLights && ac.gearDeploy > 0.5f) {
                drawBulb(0f, -spec.gearHeight + 1.2f, spec.noseGearZ - 0.5f, 0.52f, 1f, 0.96f, 0.80f)
            }
            // Restore real fog color!
            GLES30.glUniform3f(pbr.uniform("uFogColor"), fogColor.x, fogColor.y, fogColor.z)
        }
    }

    private fun drawHuman(pbr: GlShaderProgram, rig: HumanRigMeshes, pos: Vec3, yaw: Float, walkCycle: Float, sitting: Boolean) {
        val swing = if (sitting) 0f else sin(walkCycle) * 0.45f
        val bobY = if (sitting) -0.35f else abs(sin(walkCycle)) * 0.03f
        val basePos = Vec3(pos.x, pos.y + bobY, pos.z)

        Mat4Util.composeEuler(modelMat, basePos, yaw, 0f, 0f)
        drawPbrMesh(pbr, rig.torsoAndHead, modelMat, 1f)

        // Left & Right Arms swinging from shoulders
        for ((side, sgn) in listOf(-0.26f to -1f, 0.26f to 1f)) {
            Mat4Util.composeEuler(modelMat, basePos, yaw, 0f, 0f)
            Mat4Util.translate(modelMat, side, 1.38f, 0f)
            Mat4Util.rotateAxis(modelMat, if (sitting) 0.5f else swing * sgn, 1f, 0f, 0f)
            drawPbrMesh(pbr, if (sgn < 0f) rig.armLeft else rig.armRight, modelMat, 1f)
        }
        // Left & Right Legs swinging from hips
        for ((side, sgn) in listOf(-0.10f to 1f, 0.10f to -1f)) {
            Mat4Util.composeEuler(modelMat, basePos, yaw, 0f, 0f)
            Mat4Util.translate(modelMat, side, 0.90f, 0f)
            Mat4Util.rotateAxis(modelMat, if (sitting) 1.45f else swing * sgn, 1f, 0f, 0f)
            drawPbrMesh(pbr, if (sgn > 0f) rig.legLeft else rig.legRight, modelMat, 1f)
        }
    }

    private fun drawClouds(pbr: GlShaderProgram, world: WorldState) {
        val cm = cloudMesh ?: return
        val count = (world.cloudCoverage * 18f).toInt().coerceIn(4, 18)
        for (i in 0 until count) {
            val angle = i * 2.1f
            val dist = 600f + (i * 530f) % 5800f
            val drift = (world.elapsedSec * 9f + i * 220f) % 9000f
            val cx = cos(angle) * dist + (sim.latestRenderState.aircraft.pos.x * 0.2f)
            val cz = -4500f + drift
            val cy = 920f + (i % 4) * 180f
            val sc = 0.85f + (i % 3) * 0.45f
            Mat4Util.composeEuler(modelMat, Vec3(cx, cy, cz), angle, 0f, 0f, sc, sc * 0.72f, sc)
            drawPbrMesh(pbr, cm, modelMat, 0.72f)
        }
    }

    private fun drawWeatherParticles(state: RenderFrameState) {
        val w = state.world
        val intensity = maxOf(w.rainIntensity, w.snowIntensity, w.dustIntensity * 0.65f)
        if (intensity < 0.06f) return
        val sh = particleShader ?: return
        val count = (state.graphics.maxParticles * intensity).toInt().coerceIn(40, state.graphics.maxParticles)
        val cam = smoothCamPos
        val t = w.elapsedSec
        val isRain = w.rainIntensity >= w.snowIntensity && w.rainIntensity >= w.dustIntensity * 0.7f
        val isSnow = w.snowIntensity > w.rainIntensity

        for (i in 0 until count) {
            val s1 = MathUtil.hash2D(i, 17)
            val s2 = MathUtil.hash2D(i, 53)
            val s3 = MathUtil.hash2D(i, 91)
            val boxX = 76f
            val boxY = 48f
            val fallSpeed = if (isRain) 34f else if (isSnow) 5.5f else 3.2f
            val x = cam.x + ((s1 * boxX + t * (if (isRain) 3f else 7f)) % boxX) - boxX * 0.5f
            val y = cam.y + boxY * 0.5f - ((s2 * boxY + t * fallSpeed) % boxY)
            val z = cam.z + ((s3 * boxX + t * 2f) % boxX) - boxX * 0.5f
            val idx = i * 3
            particleData[idx] = x
            particleData[idx + 1] = y
            particleData[idx + 2] = z
        }

        val pb = particleBuffer ?: return
        pb.position(0)
        pb.put(particleData, 0, count * 3)
        pb.position(0)

        GLES30.glDepthMask(false)
        sh.use()
        GLES30.glUniformMatrix4fv(sh.uniform("uVP"), 1, false, vpMat, 0)
        GLES30.glUniform1f(sh.uniform("uPointSize"), if (isRain) 26f else if (isSnow) 22f else 18f)
        GLES30.glUniform1f(sh.uniform("uStreak"), if (isRain) 1f else 0f)
        when {
            isRain -> GLES30.glUniform4f(sh.uniform("uColor"), 0.78f, 0.86f, 0.96f, 0.45f)
            isSnow -> GLES30.glUniform4f(sh.uniform("uColor"), 0.95f, 0.97f, 1.0f, 0.68f)
            else -> GLES30.glUniform4f(sh.uniform("uColor"), 0.84f, 0.68f, 0.46f, 0.25f)
        }

        GLES30.glBindVertexArray(particleVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, particleVbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, count * 3 * 4, pb)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, count)
        GLES30.glBindVertexArray(0)
        GLES30.glDepthMask(true)
    }

    private fun drawSkyDome(world: WorldState) {
        val sh = skyShader ?: return
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        System.arraycopy(viewMat, 0, viewNoTrans, 0, 16)
        viewNoTrans[12] = 0f; viewNoTrans[13] = 0f; viewNoTrans[14] = 0f
        Mat4Util.multiply(vpNoTrans, projMat, viewNoTrans)

        sh.use()
        GLES30.glUniformMatrix4fv(sh.uniform("uViewProjNoTrans"), 1, false, vpNoTrans, 0)
        GLES30.glUniform3f(sh.uniform("uSunDir"), sunDir.x, sunDir.y, sunDir.z)
        GLES30.glUniform3f(sh.uniform("uZenithColor"), zenithColor.x, zenithColor.y, zenithColor.z)
        GLES30.glUniform3f(sh.uniform("uHorizonColor"), horizonColor.x, horizonColor.y, horizonColor.z)
        GLES30.glUniform3f(sh.uniform("uSunGlowColor"), sunGlowColor.x, sunGlowColor.y, sunGlowColor.z)
        GLES30.glUniform1f(sh.uniform("uNightFactor"), nightFactor)
        GLES30.glUniform1f(sh.uniform("uCloudCoverage"), world.cloudCoverage)
        GLES30.glUniform1f(sh.uniform("uTime"), world.elapsedSec)
        GLES30.glUniform1f(sh.uniform("uLightning"), world.lightningFlash)

        GLES30.glBindVertexArray(skyVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 36)
        GLES30.glBindVertexArray(0)

        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
        GLES30.glDepthFunc(GLES30.GL_LESS)
    }

    private fun drawOcean(world: WorldState) {
        val sh = oceanShader ?: return
        sh.use()
        Mat4Util.identity(modelMat)
        GLES30.glUniformMatrix4fv(sh.uniform("uMVP"), 1, false, vpMat, 0)
        GLES30.glUniformMatrix4fv(sh.uniform("uModel"), 1, false, modelMat, 0)
        GLES30.glUniform3f(sh.uniform("uCamPos"), smoothCamPos.x, smoothCamPos.y, smoothCamPos.z)
        GLES30.glUniform3f(sh.uniform("uSunDir"), sunDir.x, sunDir.y, sunDir.z)
        GLES30.glUniform3f(sh.uniform("uSunColor"), sunColor.x, sunColor.y, sunColor.z)
        GLES30.glUniform3f(sh.uniform("uSkyColor"), horizonColor.x, horizonColor.y, horizonColor.z)
        GLES30.glUniform3f(sh.uniform("uFogColor"), fogColor.x, fogColor.y, fogColor.z)
        GLES30.glUniform1f(sh.uniform("uFogDensity"), world.fogDensity)
        GLES30.glUniform1f(sh.uniform("uTime"), world.elapsedSec)

        GLES30.glBindVertexArray(oceanVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, oceanVertCount)
        GLES30.glBindVertexArray(0)
    }

    private fun bindPbrGlobals(pbr: GlShaderProgram, state: RenderFrameState) {
        val w = state.world
        val ac = state.aircraft
        val fwd = MathUtil.forwardFromEuler(ac.yaw, ac.pitch - 0.14f)
        val lightPos = ac.pos + fwd * (state.aircraftSpec.fuselageLength * 0.45f) - Vec3(0f, state.aircraftSpec.gearHeight * 0.5f, 0f)

        GLES30.glUniform3f(pbr.uniform("uCamPos"), smoothCamPos.x, smoothCamPos.y, smoothCamPos.z)
        GLES30.glUniform3f(pbr.uniform("uSunDir"), sunDir.x, sunDir.y, sunDir.z)
        GLES30.glUniform3f(pbr.uniform("uSunColor"), sunColor.x, sunColor.y, sunColor.z)
        GLES30.glUniform3f(pbr.uniform("uSkyColor"), skyAmbient.x, skyAmbient.y, skyAmbient.z)
        GLES30.glUniform3f(pbr.uniform("uGroundBounce"), groundBounce.x, groundBounce.y, groundBounce.z)
        GLES30.glUniform3f(pbr.uniform("uFogColor"), fogColor.x, fogColor.y, fogColor.z)
        GLES30.glUniform1f(pbr.uniform("uFogDensity"), w.fogDensity)
        GLES30.glUniform1f(pbr.uniform("uWetness"), w.wetness)
        GLES30.glUniform1f(pbr.uniform("uLightning"), w.lightningFlash)
        GLES30.glUniform1f(pbr.uniform("uNightFactor"), nightFactor)
        GLES30.glUniform3f(pbr.uniform("uLandingLightPos"), lightPos.x, lightPos.y, lightPos.z)
        GLES30.glUniform3f(pbr.uniform("uLandingLightDir"), fwd.x, fwd.y, fwd.z)
        GLES30.glUniform1f(pbr.uniform("uLandingLightOn"), if (state.controls.landingLights && ac.gearDeploy > 0.5f) 1f else 0f)
    }

    private fun drawPbrMesh(pbr: GlShaderProgram, mesh: GlMesh, model: FloatArray, alpha: Float) {
        Mat4Util.multiply(mvpMat, vpMat, model)
        // Upper-left 3x3 normal matrix (safe for uniform/mild non-uniform scale)
        normalMat[0] = model[0]; normalMat[1] = model[1]; normalMat[2] = model[2]
        normalMat[3] = model[4]; normalMat[4] = model[5]; normalMat[5] = model[6]
        normalMat[6] = model[8]; normalMat[7] = model[9]; normalMat[8] = model[10]
        GLES30.glUniformMatrix4fv(pbr.uniform("uMVP"), 1, false, mvpMat, 0)
        GLES30.glUniformMatrix4fv(pbr.uniform("uModel"), 1, false, model, 0)
        GLES30.glUniformMatrix3fv(pbr.uniform("uNormalMat"), 1, false, normalMat, 0)
        GLES30.glUniform1f(pbr.uniform("uAlpha"), alpha)
        mesh.draw()
    }

    private fun computeAtmosphere(world: WorldState) {
        val h = world.timeHours
        // Sun elevation curve: rises 6:00, peaks 12:30, sets 18:30
        val sunAngle = ((h - 6.0f) / 12.5f) * MathUtil.PI_F
        val elev = sin(sunAngle)
        val az = cos(sunAngle)
        sunDir = Vec3(az * 0.72f, maxOf(elev, -0.35f), -0.58f).normalized()
        nightFactor = MathUtil.smoothStep(0.18f, -0.18f, elev)
        val sunsetFactor = (1f - abs(elev - 0.12f) / 0.34f).coerceIn(0f, 1f)
        val overcast = world.cloudCoverage * 0.55f

        val dayZenith = Vec3(0.12f, 0.36f, 0.76f)
        val sunsetZenith = Vec3(0.20f, 0.21f, 0.46f)
        val nightZenith = Vec3(0.03f, 0.06f, 0.14f)

        val dayHorizon = Vec3(0.66f, 0.80f, 0.94f)
        val sunsetHorizon = Vec3(0.96f, 0.52f, 0.28f)
        val nightHorizon = Vec3(0.08f, 0.13f, 0.24f)

        zenithColor = MathUtil.lerpVec3(MathUtil.lerpVec3(dayZenith, sunsetZenith, sunsetFactor), nightZenith, nightFactor)
        horizonColor = MathUtil.lerpVec3(MathUtil.lerpVec3(dayHorizon, sunsetHorizon, sunsetFactor), nightHorizon, nightFactor)

        // Blend desert dust / storm clouds gracefully
        val stormTint = Vec3(0.32f, 0.37f, 0.43f)
        if (world.dustIntensity > 0.1f) {
            horizonColor = MathUtil.lerpVec3(horizonColor, Vec3(0.84f, 0.69f, 0.48f), world.dustIntensity * 0.65f)
        }
        if (overcast > 0.1f) {
            zenithColor = MathUtil.lerpVec3(zenithColor, stormTint * (1f - nightFactor * 0.65f), overcast)
            horizonColor = MathUtil.lerpVec3(horizonColor, stormTint * (1.15f - nightFactor * 0.72f), overcast * 0.85f)
        }

        sunGlowColor = MathUtil.lerpVec3(Vec3(1f, 0.92f, 0.76f), Vec3(1f, 0.48f, 0.20f), sunsetFactor)
        sunColor = MathUtil.lerpVec3(
            MathUtil.lerpVec3(Vec3(1.15f, 1.08f, 0.96f), Vec3(1.10f, 0.60f, 0.32f), sunsetFactor),
            Vec3(0.28f, 0.36f, 0.52f),
            nightFactor
        ) * (1f - overcast * 0.45f)

        skyAmbient = MathUtil.lerpVec3(Vec3(0.50f, 0.62f, 0.78f), Vec3(0.16f, 0.22f, 0.36f), nightFactor)
        groundBounce = MathUtil.lerpVec3(Vec3(0.28f, 0.25f, 0.20f), Vec3(0.08f, 0.10f, 0.14f), nightFactor)
        fogColor = horizonColor
    }

    private fun updateCamera(state: RenderFrameState, dt: Float) {
        val ac = state.aircraft
        val spec = state.aircraftSpec
        val r = spec.fuselageRadius
        val distScale = (spec.fuselageLength / 38f).coerceIn(1f, 1.85f) * state.cameraZoom
        val shakeAmt = if (state.reducedShake) 0f else {
            val groundVib = if (ac.onGround && ac.airspeedMps > 20f) 0.08f else 0f
            val turb = if (state.world.windSpeedMps > 11f && !ac.onGround) 0.14f else 0f
            (groundVib + turb) * sin(state.world.elapsedSec * 29f)
        }

        var desiredPos: Vec3
        var desiredTarget: Vec3

        when (state.cameraMode) {
            CameraMode.PILOT_EYE -> {
                val eyeLocal = Vec3(-0.58f, 0.98f, -spec.fuselageLength * 0.405f)
                val lookLocal = Vec3(-0.58f + sin(state.cameraYawOffset) * 18f, 0.85f - state.cameraPitchOffset * 6f, -spec.fuselageLength * 0.405f - 28f)
                desiredPos = ac.pos + MathUtil.rotateLocalToWorld(eyeLocal, ac.yaw, ac.pitch, ac.roll)
                desiredTarget = ac.pos + MathUtil.rotateLocalToWorld(lookLocal, ac.yaw, ac.pitch, ac.roll)
            }
            CameraMode.COCKPIT_WIDE -> {
                val eyeLocal = Vec3(0f, 1.18f, -spec.fuselageLength * 0.355f)
                val lookLocal = Vec3(sin(state.cameraYawOffset) * 14f, 0.52f - state.cameraPitchOffset * 6f, -spec.fuselageLength * 0.52f - 24f)
                desiredPos = ac.pos + MathUtil.rotateLocalToWorld(eyeLocal, ac.yaw, ac.pitch, ac.roll)
                desiredTarget = ac.pos + MathUtil.rotateLocalToWorld(lookLocal, ac.yaw, ac.pitch, ac.roll)
            }
            CameraMode.CABIN_WINDOW -> {
                val eyeLocal = Vec3(-r * 0.58f, 0.92f, 2.5f)
                val lookLocal = Vec3(-r * 5f - 18f, 0.2f - state.cameraPitchOffset * 4f, -3.5f)
                desiredPos = ac.pos + MathUtil.rotateLocalToWorld(eyeLocal, ac.yaw, ac.pitch, ac.roll)
                desiredTarget = ac.pos + MathUtil.rotateLocalToWorld(lookLocal, ac.yaw, ac.pitch, ac.roll)
            }
            CameraMode.WING -> {
                desiredPos = ac.pos + MathUtil.rotateLocalToWorld(Vec3(spec.wingspan * 0.38f, 2.4f, 8.5f), ac.yaw, ac.pitch, ac.roll)
                desiredTarget = ac.pos + MathUtil.rotateLocalToWorld(Vec3(0f, 0.5f, -spec.fuselageLength * 0.2f), ac.yaw, ac.pitch, ac.roll)
            }
            CameraMode.SIDE -> {
                desiredPos = ac.pos + MathUtil.rotateLocalToWorld(Vec3(32f * distScale, 4.5f, 4f), ac.yaw, 0f, 0f)
                desiredTarget = ac.pos + Vec3(0f, 1f, 0f)
            }
            CameraMode.FRONT -> {
                desiredPos = ac.pos + MathUtil.rotateLocalToWorld(Vec3(12f * distScale, 3.8f, -36f * distScale), ac.yaw, 0f, 0f)
                desiredTarget = ac.pos + Vec3(0f, 0.5f, 0f)
            }
            CameraMode.ABOVE_BEHIND -> {
                desiredPos = ac.pos + MathUtil.rotateLocalToWorld(Vec3(0f, 24f * distScale, 44f * distScale), ac.yaw + state.cameraYawOffset, 0f, 0f)
                desiredTarget = ac.pos + Vec3(0f, 0f, 0f)
            }
            CameraMode.CINEMATIC -> {
                val orb = state.world.elapsedSec * 0.22f
                desiredPos = ac.pos + Vec3(sin(orb) * 38f * distScale, 8f + sin(orb * 0.6f) * 5f, cos(orb) * 38f * distScale)
                desiredTarget = ac.pos + Vec3(0f, 1.5f, 0f)
            }
            CameraMode.AIRPORT_TOWER -> {
                desiredPos = Vec3(-262f, 54f, -242f)
                desiredTarget = ac.pos + Vec3(0f, 2f, 0f)
            }
            CameraMode.PLAYER_THIRD_PERSON -> {
                val p = state.player
                val yaw = p.yaw + state.cameraYawOffset
                desiredTarget = Vec3(p.pos.x, p.pos.y + 1.45f, p.pos.z)
                desiredPos = desiredTarget + Vec3(sin(yaw) * 4.8f, 1.6f + state.cameraPitchOffset * 2.5f, cos(yaw) * 4.8f)
            }
            CameraMode.PLAYER_FIRST_PERSON -> {
                val p = state.player
                val yaw = p.yaw + state.cameraYawOffset
                desiredPos = Vec3(p.pos.x, p.pos.y + 1.64f, p.pos.z)
                desiredTarget = desiredPos + Vec3(-sin(yaw) * 12f, -state.cameraPitchOffset * 4f, -cos(yaw) * 12f)
            }
            CameraMode.CHASE, CameraMode.FREE_ORBIT -> {
                val dist = 34f * distScale
                val yaw = ac.yaw + state.cameraYawOffset
                val elev = state.cameraPitchOffset.coerceIn(-0.18f, 0.95f)
                desiredPos = ac.pos + Vec3(
                    sin(yaw) * cos(elev) * dist,
                    sin(elev) * dist + 5.6f * distScale,
                    cos(yaw) * cos(elev) * dist
                )
                desiredTarget = ac.pos + MathUtil.rotateLocalToWorld(Vec3(0f, 1.2f, -6f), ac.yaw, ac.pitch * 0.4f, 0f)
            }
        }

        // Prevent camera clipping underground
        val minY = if (state.cameraMode == CameraMode.PLAYER_FIRST_PERSON || state.cameraMode == CameraMode.CABIN_WINDOW) 0.4f else 1.2f
        if (desiredPos.y < minY) desiredPos = desiredPos.copy(y = minY)
        desiredPos = Vec3(desiredPos.x, desiredPos.y + shakeAmt, desiredPos.z)

        val snapMode = state.cameraMode == CameraMode.PILOT_EYE ||
            state.cameraMode == CameraMode.COCKPIT_WIDE ||
            state.cameraMode == CameraMode.CABIN_WINDOW ||
            state.cameraMode == CameraMode.PLAYER_FIRST_PERSON
        if (!camInitialized || snapMode) {
            smoothCamPos = desiredPos
            smoothCamTarget = desiredTarget
            camInitialized = true
        } else {
            val k = (dt * 7.5f).coerceIn(0f, 1f)
            smoothCamPos = MathUtil.lerpVec3(smoothCamPos, desiredPos, k)
            smoothCamTarget = MathUtil.lerpVec3(smoothCamTarget, desiredTarget, k)
        }
    }

    private fun ensureDynamicAssets(state: RenderFrameState) {
        val acKey = "${state.aircraftSpec.id}_${state.livery.id}"
        if (acKey != loadedAircraftKey) {
            aircraftMeshes?.dispose()
            aircraftMeshes = AircraftAndHumanMeshes.buildAircraft(state.aircraftSpec, state.livery)
            loadedAircraftKey = acKey
        }
        if (state.depAirport.code != loadedDepKey) {
            depAirportMeshes?.dispose()
            depAirportMeshes = WorldAndAirportMeshes.buildAirport(state.depAirport)
            loadedDepKey = state.depAirport.code
        }
        if (state.arrAirport.code != loadedArrKey) {
            arrAirportMeshes?.dispose()
            arrAirportMeshes = WorldAndAirportMeshes.buildAirport(state.arrAirport)
            loadedArrKey = state.arrAirport.code
        }
        val outfit = state.playerOutfit
        if (outfit.id != loadedOutfitKey) {
            playerRig?.dispose()
            playerRig = AircraftAndHumanMeshes.buildHumanRig(
                shirtHex = outfit.shirtHex,
                pantsHex = outfit.pantsHex,
                skinHex = 0xFFD9A984,
                hairHex = 0xFF1F1916,
                isPilot = outfit.isPilot
            )
            loadedOutfitKey = outfit.id
        }
    }

    private fun initSkyBuffers() {
        val verts = WorldAndAirportMeshes.buildSkyCube()
        val vaos = IntArray(1); val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0); GLES30.glGenBuffers(1, vbos, 0)
        skyVao = vaos[0]; skyVbo = vbos[0]
        val fb = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(verts); position(0) }
        GLES30.glBindVertexArray(skyVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, skyVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, fb, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0)
        GLES30.glBindVertexArray(0)
    }

    private fun initOceanBuffers() {
        val verts = WorldAndAirportMeshes.buildOceanGrid()
        oceanVertCount = verts.size / 3
        val vaos = IntArray(1); val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0); GLES30.glGenBuffers(1, vbos, 0)
        oceanVao = vaos[0]; oceanVbo = vbos[0]
        val fb = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(verts); position(0) }
        GLES30.glBindVertexArray(oceanVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, oceanVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, fb, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0)
        GLES30.glBindVertexArray(0)
    }

    private fun initParticleBuffers() {
        val vaos = IntArray(1); val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0); GLES30.glGenBuffers(1, vbos, 0)
        particleVao = vaos[0]; particleVbo = vbos[0]
        particleBuffer = ByteBuffer.allocateDirect(particleData.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        GLES30.glBindVertexArray(particleVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, particleVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, particleData.size * 4, null, GLES30.GL_DYNAMIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0)
        GLES30.glBindVertexArray(0)
    }

    fun releaseResources() {
        aircraftMeshes?.dispose(); aircraftMeshes = null
        depAirportMeshes?.dispose(); depAirportMeshes = null
        arrAirportMeshes?.dispose(); arrAirportMeshes = null
        terrainManager.reset()
        playerRig?.dispose(); playerRig = null
        passengerRigA?.dispose(); passengerRigA = null
        passengerRigB?.dispose(); passengerRigB = null
        vehicleMeshes.values.forEach { it.dispose() }; vehicleMeshes = emptyMap()
        aiJetMesh?.dispose(); aiJetMesh = null
        cloudMesh?.dispose(); cloudMesh = null
        lightSphere?.dispose(); lightSphere = null
        shadowDisc?.dispose(); shadowDisc = null
        boardingStairs?.dispose(); boardingStairs = null
        approachRing?.dispose(); approachRing = null
        pbrShader?.dispose(); pbrShader = null
        skyShader?.dispose(); skyShader = null
        oceanShader?.dispose(); oceanShader = null
        particleShader?.dispose(); particleShader = null
    }
}
