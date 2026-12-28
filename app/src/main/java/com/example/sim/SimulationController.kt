package com.example.sim

import com.example.core.*
import com.example.data.GameCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.*

/**
 * Immutable frame packet read lock-free by the OpenGL ES 3.0 renderer thread.
 */
data class RenderFrameState(
    val aircraft: AircraftState,
    val controls: FlightControlsState,
    val player: PlayerState,
    val world: WorldState,
    val cameraMode: CameraMode,
    val cameraYawOffset: Float,
    val cameraPitchOffset: Float,
    val cameraZoom: Float,
    val depAirport: AirportSpec,
    val arrAirport: AirportSpec,
    val aircraftSpec: AircraftSpec,
    val livery: LiverySpec,
    val playerOutfit: PlayerOutfit,
    val passengers: List<PassengerState>,
    val vehicles: List<TrafficVehicle>,
    val aiAircraft: List<AiAircraft>,
    val graphics: GraphicsQuality,
    val reducedShake: Boolean
)

/**
 * Single Authoritative Simulation Controller.
 * Orchestrates fixed-60Hz flight physics, aircraft state machine, player & passenger loops,
 * dynamic weather/time-of-day blending, warnings, ATC, replay recording/playback, and mission payouts.
 */
class SimulationController(
    private var saveData: SaveDataV1,
    private val onSaveChanged: (SaveDataV1) -> Unit,
    private val onAudioEvent: (AudioEvent) -> Unit
) {
    sealed class AudioEvent {
        data object Touchdown : AudioEvent()
        data object GearToggle : AudioEvent()
        data object FlapToggle : AudioEvent()
        data class WarningBeep(val critical: Boolean) : AudioEvent()
        data class SpeakAtc(val text: String, val lang: String) : AudioEvent()
        data object MissionComplete : AudioEvent()
        data object Thunder : AudioEvent()
        data object Footstep : AudioEvent()
    }

    private val warningAndAtc = WarningAndAtcSystem()
    private val peopleSim = WorldTrafficAndPeopleSim()

    private val _snapshot = MutableStateFlow(SimSnapshot())
    val snapshot: StateFlow<SimSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var currentMode: GameMode = GameMode.FREE_FLIGHT

    @Volatile
    private var paused: Boolean = false

    @Volatile
    private var aircraft: AircraftState = AircraftState()

    @Volatile
    private var controls: FlightControlsState = FlightControlsState()

    @Volatile
    private var player: PlayerState = PlayerState()

    @Volatile
    private var world: WorldState = WorldState()

    @Volatile
    private var cameraMode: CameraMode = CameraMode.CHASE

    @Volatile
    private var currentMission: MissionSpec? = null

    @Volatile
    private var missionOutcome: MissionOutcome? = null

    @Volatile
    private var passengers: List<PassengerState> = emptyList()

    @Volatile
    private var vehicles: List<TrafficVehicle> = peopleSim.createInitialVehicles()

    @Volatile
    private var aiTraffic: List<AiAircraft> = peopleSim.createInitialAiTraffic()

    @Volatile
    private var activeWarnings: List<WarningAlert> = emptyList()

    @Volatile
    private var warningHistory: List<WarningAlert> = emptyList()

    @Volatile
    private var atcLog: List<AtcMessage> = emptyList()

    @Volatile
    private var statusBanner: String? = null
    private var statusBannerTimer = 0f

    // Player on-foot inputs (written from touch UI, cleared on pause/blur/release)
    @Volatile var walkMoveX = 0f
    @Volatile var walkMoveZ = 0f
    @Volatile var walkRun = false
    @Volatile var walkJumpQueued = false

    // Camera look offsets
    @Volatile var camLookDeltaX = 0f
    @Volatile var camLookDeltaY = 0f
    @Volatile var camYawOffset = 0f
    @Volatile var camPitchOffset = 0.08f
    @Volatile var camZoom = 1f

    // Fixed-timestep accumulator
    private var accumulator = 0f
    private var lastSnapshotPush = 0f
    private var lastWarningBeepSec = -5f
    private var boardingActive = false
    private var deboardingActive = false
    private var lightningCooldown = 6f
    private var airborneRecordedOnce = false
    private var stepAudioCooldown = 0f

    // Replay recording & playback
    private val replayFrames = mutableListOf<ReplayFrame>()
    private var replayRecordTimer = 0f
    private var replayPlaybackRecord: FlightRecord? = null
    private var replayPlaybackTime = 0f
    @Volatile private var replayPlaying = false

    // Smoothed target weather for gradual climate transitions
    private var targetWeather: WeatherPreset = WeatherPreset.CLEAR

    @Volatile
    var measuredFps: Int = 60

    @Volatile
    var thermalReduced: Boolean = false

    @Volatile
    var latestRenderState: RenderFrameState = buildRenderState()
        private set

    fun updateSaveReference(newSave: SaveDataV1) {
        saveData = newSave
        latestRenderState = buildRenderState()
        pushSnapshot()
    }

    fun startSession(
        mode: GameMode,
        mission: MissionSpec? = null,
        replayRecord: FlightRecord? = null,
        weatherOverride: WeatherPreset? = null,
        timeOverride: TimeOfDayPreset? = null
    ) {
        warningAndAtc.reset()
        replayFrames.clear()
        replayRecordTimer = 0f
        replayPlaybackTime = 0f
        replayPlaying = false
        replayPlaybackRecord = null
        missionOutcome = null
        airborneRecordedOnce = false
        atcLog = emptyList()
        activeWarnings = emptyList()
        warningHistory = emptyList()
        clearAllInputs()

        currentMode = mode
        currentMission = mission
        paused = false

        val acId = mission?.recommendedAircraftId ?: replayRecord?.aircraftId ?: saveData.selectedAircraftId
        val spec = GameCatalogData.aircraftById(acId)
        val depCode = mission?.depCode ?: replayRecord?.depCode ?: saveData.selectedDepCode
        val arrCode = mission?.arrCode ?: replayRecord?.arrCode ?: saveData.selectedArrCode
        val dep = GameCatalogData.airportByCode(depCode)
        val arr = GameCatalogData.airportByCode(arrCode)
        val routeInfo = GameCatalogData.validateRoute(dep.code, arr.code, spec)
        val cond = saveData.aircraftConditions[spec.id] ?: AircraftCondition()

        val weather = weatherOverride ?: mission?.weather ?: dep.defaultWeather
        targetWeather = weather
        val tod = timeOverride ?: mission?.timeOfDay ?: TimeOfDayPreset.AFTERNOON

        // Place destination airport straight ahead along -Z corridor scaled to enjoyable game distance
        val destZ = -(routeInfo.gameDistanceMeters.coerceIn(5800f, 12500f))
        val destPos = Vec3(0f, 0f, destZ)

        world = WorldState(
            depCode = dep.code,
            arrCode = arr.code,
            destWorldPos = destPos,
            runwayLengthM = dep.runwayLengthM,
            runwayWidthM = dep.runwayWidthM,
            weatherPreset = weather,
            cloudCoverage = weather.cloudCoverage,
            rainIntensity = weather.rainIntensity,
            snowIntensity = weather.snowIntensity,
            fogDensity = weather.fogDensity,
            windSpeedMps = weather.windSpeedMps,
            wetness = weather.wetness,
            dustIntensity = weather.dustIntensity,
            timeOfDayPreset = tod,
            timeHours = tod.startHour,
            distanceToDestM = destPos.length(),
            bearingToDestDeg = 0f
        )

        val initialFuel = if (mission?.id == "m_emg_low_fuel") spec.maxFuelKg * 0.24f else spec.maxFuelKg * 0.78f
        val startOnRunway = mode == GameMode.FREE_FLIGHT && !cond.groundedForMaintenance
        val startPos = if (startOnRunway) Vec3(0f, spec.gearHeight, dep.runwayLengthM * 0.36f)
        else Vec3(-175f, spec.gearHeight, 0f) // Gate 2 apron stand!
        val startYaw = if (startOnRunway) 0f else -MathUtil.PI_F * 0.5f // nose pointing east toward taxiway

        boardingActive = (mode == GameMode.PASSENGER_MODE || mode == GameMode.CAREER)
        deboardingActive = false

        aircraft = AircraftState(
            aircraftId = spec.id,
            liveryId = saveData.selectedLiveryId,
            phase = when {
                cond.groundedForMaintenance -> AircraftPhase.MAINTENANCE
                startOnRunway -> AircraftPhase.PREFLIGHT
                else -> AircraftPhase.PARKED
            },
            pos = startPos,
            yaw = startYaw,
            fuelKg = initialFuel,
            gearDeploy = 1f,
            engineRpm = if (startOnRunway) 0.28f else 0f,
            passengersBoarded = if (startOnRunway) (spec.passengerCapacity * 0.85f).toInt() else 12,
            targetPassengers = (spec.passengerCapacity * 0.85f).toInt(),
            boardingProgress = if (startOnRunway) 1f else 0.08f
        )

        controls = FlightControlsState(
            enginesRunning = startOnRunway,
            engineRpmTarget = if (startOnRunway) 0.28f else 0f,
            parkingBrake = !startOnRunway,
            throttleTarget = if (startOnRunway) 0.14f else 0f,
            flapsLevel = if (startOnRunway) 1 else 0,
            gearDown = true,
            landingLights = true,
            navLights = true,
            beaconLights = true,
            strobeLights = startOnRunway,
            apHeadingDeg = 0f,
            apAltitudeFt = 3500f,
            apSpeedKnots = spec.cruiseSpeedKnots * 0.62f
        )

        // Position player character outside boarding door when in Free World / Airport-to-Airport / Passenger modes
        val doorPos = peopleSim.localToWorldDoor(aircraft)
        player = if (startOnRunway) {
            PlayerState(
                pos = aircraft.pos,
                yaw = aircraft.yaw,
                zone = PlayerZone.COCKPIT_SEATED,
                isSitting = true
            )
        } else {
            PlayerState(
                pos = Vec3(doorPos.x - 10f, 0f, doorPos.z + 4f),
                yaw = -1.2f,
                zone = PlayerZone.AIRPORT_APRON
            )
        }

        cameraMode = when (mode) {
            GameMode.FREE_WORLD, GameMode.AIRPORT_TO_AIRPORT -> CameraMode.PLAYER_THIRD_PERSON
            GameMode.PASSENGER_MODE -> CameraMode.CABIN_WINDOW
            GameMode.REPLAY -> CameraMode.CHASE
            else -> CameraMode.CHASE
        }
        camYawOffset = 0f
        camPitchOffset = if (cameraMode == CameraMode.PLAYER_THIRD_PERSON) 0.18f else 0.08f
        camZoom = 1f

        val npcCount = saveData.settings.graphicsQuality.showPassengers
        passengers = peopleSim.createPassengers(npcCount, aircraft, boardingActive)
        vehicles = peopleSim.createInitialVehicles()
        aiTraffic = peopleSim.createInitialAiTraffic()

        if (mode == GameMode.REPLAY && replayRecord != null && replayRecord.frames.isNotEmpty()) {
            replayPlaybackRecord = replayRecord
            replayPlaying = true
            showBanner("Playing Flight Replay: ${replayRecord.depCode} → ${replayRecord.arrCode}")
        } else {
            val welcomeEn = when (mode) {
                GameMode.FREE_WORLD -> "Welcome to ${dep.name}. Walk to the boarding door to enter ${spec.displayName}."
                GameMode.PASSENGER_MODE -> "Passenger cabin ready. Watch boarding complete or switch to Captain Seat anytime."
                GameMode.CAREER -> mission?.emergencyNote ?: "Mission active: ${mission?.title}. Follow ATC cues to ${arr.code}."
                else -> "Ready on Runway ${dep.runwayId} at ${dep.code}. Push throttle up and rotate at ${spec.vRotateKnots.toInt()} kts!"
            }
            val welcomeHi = when (mode) {
                GameMode.FREE_WORLD -> "${dep.name} में स्वागत है। बोर्डिंग डोर तक चलें और ${spec.displayName} में सवार हों।"
                else -> "रनवे ${dep.runwayId} पर तैयार। थ्रॉटल बढ़ाएँ और ${spec.vRotateKnots.toInt()} नॉट्स पर टेकऑफ़ करें!"
            }
            pushAtc(warningAndAtc.customAnnouncement("CAB", "Cabin Crew (Game)", welcomeEn, welcomeHi, 0f))
        }

        latestRenderState = buildRenderState()
        pushSnapshot()
    }

    fun setPaused(isPaused: Boolean) {
        paused = isPaused
        if (isPaused) clearAllInputs()
        pushSnapshot()
    }

    fun clearAllInputs() {
        walkMoveX = 0f; walkMoveZ = 0f; walkRun = false; walkJumpQueued = false
        camLookDeltaX = 0f; camLookDeltaY = 0f
        controls = controls.copy(pitchInput = 0f, rollInput = 0f, yawInput = 0f, wheelBrake = false)
    }

    /** Called every frame by the renderer loop with real elapsed seconds; internally runs fixed 60Hz steps. */
    fun update(rawDt: Float) {
        val dt = MathUtil.clampFinite(rawDt, 0.001f, 0.05f, FlightPhysicsEngine.FIXED_DT)

        // Apply camera look smoothly even when orbiting in pause
        if (abs(camLookDeltaX) > 0.0001f || abs(camLookDeltaY) > 0.0001f) {
            val sens = saveData.settings.sensitivity
            camYawOffset = MathUtil.wrapAngleRad(camYawOffset - camLookDeltaX * 0.006f * sens)
            camPitchOffset = MathUtil.clampFinite(camPitchOffset + camLookDeltaY * 0.005f * sens, -0.55f, 1.15f, 0.1f)
            camLookDeltaX = 0f
            camLookDeltaY = 0f
        }

        if (paused) {
            latestRenderState = buildRenderState()
            return
        }

        if (replayPlaying) {
            updateReplay(dt)
            return
        }

        accumulator += dt
        var substeps = 0
        while (accumulator >= FlightPhysicsEngine.FIXED_DT && substeps < 4) {
            stepFixed(FlightPhysicsEngine.FIXED_DT)
            accumulator -= FlightPhysicsEngine.FIXED_DT
            substeps++
        }
        latestRenderState = buildRenderState()
        lastSnapshotPush += dt
        if (lastSnapshotPush >= 0.05f) { // ~20Hz HUD update avoids Compose jank!
            lastSnapshotPush = 0f
            pushSnapshot()
        }
    }

    private fun updateReplay(dt: Float) {
        val rec = replayPlaybackRecord ?: return
        val frames = rec.frames
        if (frames.isEmpty()) return
        val totalT = frames.last().t.coerceAtLeast(1f)
        replayPlaybackTime = (replayPlaybackTime + dt).coerceAtMost(totalT)
        val idx = frames.indexOfLast { it.t <= replayPlaybackTime }.coerceIn(0, frames.size - 1)
        val f0 = frames[idx]
        val f1 = frames[(idx + 1).coerceAtMost(frames.size - 1)]
        val alpha = if (f1.t > f0.t) ((replayPlaybackTime - f0.t) / (f1.t - f0.t)).coerceIn(0f, 1f) else 0f
        aircraft = aircraft.copy(
            pos = Vec3(MathUtil.lerp(f0.px, f1.px, alpha), MathUtil.lerp(f0.py, f1.py, alpha), MathUtil.lerp(f0.pz, f1.pz, alpha)),
            yaw = MathUtil.lerpAngleRad(f0.yaw, f1.yaw, alpha),
            pitch = MathUtil.lerp(f0.pitch, f1.pitch, alpha),
            roll = MathUtil.lerp(f0.roll, f1.roll, alpha),
            airspeedMps = MathUtil.lerp(f0.speedKnots, f1.speedKnots, alpha) * MathUtil.KNOTS_TO_MPS,
            gearDeploy = MathUtil.lerp(f0.gear, f1.gear, alpha),
            flapDeploy = MathUtil.lerp(f0.flap, f1.flap, alpha),
            phase = runCatching { AircraftPhase.valueOf(f0.phase) }.getOrDefault(AircraftPhase.CRUISE),
            fanSpinRad = MathUtil.wrapAngleRad(aircraft.fanSpinRad + dt * 28f)
        )
        if (replayPlaybackTime >= totalT) replayPlaybackTime = 0f
        latestRenderState = buildRenderState()
        lastSnapshotPush += dt
        if (lastSnapshotPush >= 0.08f) {
            lastSnapshotPush = 0f
            pushSnapshot()
        }
    }

    private fun stepFixed(dt: Float) {
        val spec = GameCatalogData.aircraftById(aircraft.aircraftId)
        val dep = GameCatalogData.airportByCode(world.depCode)
        val arr = GameCatalogData.airportByCode(world.arrCode)
        val cond = saveData.aircraftConditions[spec.id] ?: AircraftCondition()

        // Smooth dynamic climate blending & lightning
        var lightning = (world.lightningFlash - dt * 4.5f).coerceAtLeast(0f)
        if (targetWeather.stormLightning) {
            lightningCooldown -= dt
            if (lightningCooldown <= 0f) {
                lightning = 1.0f
                lightningCooldown = 5.5f + ((world.elapsedSec * 13f) % 7f)
                onAudioEvent(AudioEvent.Thunder)
            }
        }
        val nextHour = if (world.timeOfDayPreset == TimeOfDayPreset.DYNAMIC) {
            (world.timeHours + dt * 0.08f) % 24f
        } else world.timeHours

        val dxDest = world.destWorldPos.x - aircraft.pos.x
        val dzDest = world.destWorldPos.z - aircraft.pos.z
        val distDest = hypot(dxDest, dzDest)
        val brgDestRad = atan2(-dxDest, -dzDest)
        val brgDestDeg = MathUtil.headingRadToCompassDeg(brgDestRad)
        val atDest = distDest < 2300f

        world = world.copy(
            elapsedSec = world.elapsedSec + dt,
            flightElapsedSec = if (!aircraft.onGround || aircraft.airspeedMps > 20f) world.flightElapsedSec + dt else world.flightElapsedSec,
            weatherPreset = targetWeather,
            cloudCoverage = MathUtil.lerp(world.cloudCoverage, targetWeather.cloudCoverage, dt * 0.45f),
            rainIntensity = MathUtil.lerp(world.rainIntensity, targetWeather.rainIntensity, dt * 0.45f),
            snowIntensity = MathUtil.lerp(world.snowIntensity, targetWeather.snowIntensity, dt * 0.45f),
            fogDensity = MathUtil.lerp(world.fogDensity, targetWeather.fogDensity, dt * 0.45f),
            windSpeedMps = MathUtil.lerp(world.windSpeedMps, targetWeather.windSpeedMps, dt * 0.35f),
            wetness = MathUtil.lerp(world.wetness, targetWeather.wetness, dt * 0.22f),
            dustIntensity = MathUtil.lerp(world.dustIntensity, targetWeather.dustIntensity, dt * 0.4f),
            lightningFlash = lightning,
            timeHours = nextHour,
            distanceToDestM = distDest,
            bearingToDestDeg = brgDestDeg,
            atArrAirport = atDest
        )

        // Flight Physics step
        val physRes = FlightPhysicsEngine.step(aircraft, controls, world, spec, cond, dt)
        aircraft = physRes.aircraft
        controls = physRes.controls

        if (!aircraft.onGround && !airborneRecordedOnce) {
            airborneRecordedOnce = true
            unlockAchievement("first_takeoff")
            if (spec.fuselageRadius > 2.5f) unlockAchievement("heavy_captain")
        }

        // Boarding progress
        if (boardingActive && aircraft.boardingProgress < 1f) {
            val nextProg = (aircraft.boardingProgress + dt * 0.09f).coerceAtMost(1f)
            val boarded = (aircraft.targetPassengers * nextProg).toInt()
            aircraft = aircraft.copy(boardingProgress = nextProg, passengersBoarded = boarded)
            if (nextProg >= 1f) {
                boardingActive = false
                pushAtc(warningAndAtc.customAnnouncement(
                    "CAB", "Cabin Crew",
                    "Boarding complete ($boarded passengers). Cabin doors closed — ready to start engines!",
                    "बोर्डिंग पूर्ण ($boarded यात्री)। केबिन दरवाजे बंद हैं — इंजन स्टार्ट के लिए तैयार!",
                    world.elapsedSec
                ))
            }
        }

        // Update explicit Aircraft Phase State Machine
        val newPhase = AircraftStateMachine.updatePhase(aircraft, controls, world, spec, cond)
        aircraft = aircraft.copy(phase = newPhase)

        // Handle touchdown event, condition wear, & mission completion!
        if (physRes.touchedDown) {
            onAudioEvent(AudioEvent.Touchdown)
            val absFpm = abs(physRes.touchdownFpm)
            if (absFpm < 180f) unlockAchievement("butter_landing")
            // Apply mild wear to aircraft condition
            val wear = if (absFpm > 500f) 9f else if (absFpm > 300f) 4f else 2f
            val nextCond = cond.copy(
                airframePct = (cond.airframePct - wear).coerceAtLeast(15f),
                enginePct = (cond.enginePct - 2.5f).coerceAtLeast(15f),
                hydraulicsPct = (cond.hydraulicsPct - wear * 0.6f).coerceAtLeast(20f),
                needsInspection = (cond.airframePct - wear) < 40f
            )
            persistSave(saveData.copy(
                aircraftConditions = saveData.aircraftConditions + (spec.id to nextCond),
                totalLandings = saveData.totalLandings + 1
            ))

            if (world.atArrAirport && missionOutcome == null && world.flightElapsedSec > 18f) {
                completeFlight(physRes.touchdownFpm, spec, dep, arr)
            } else {
                showBanner("Touchdown! ${physRes.touchdownFpm.toInt()} FPM")
            }
        }

        // Check phase ATC announcements
        warningAndAtc.checkPhaseAtc(newPhase, world, dep, arr, spec)?.let { pushAtc(it) }

        // Evaluate warnings
        val (actW, histW) = warningAndAtc.evaluateWarnings(aircraft, controls, world, spec, cond, physRes.autopilotJustDisconnected)
        activeWarnings = actW
        warningHistory = histW
        val hasCrit = actW.any { it.severity == AlertSeverity.CRITICAL && !it.acknowledged }
        if (hasCrit && world.elapsedSec - lastWarningBeepSec > 2.2f) {
            lastWarningBeepSec = world.elapsedSec
            onAudioEvent(AudioEvent.WarningBeep(true))
        }

        // Update Player, Passengers, Airport Vehicles & Local AI Traffic
        val camYaw = if (player.zone == PlayerZone.AIRPORT_APRON) aircraft.yaw + camYawOffset else aircraft.yaw
        player = peopleSim.stepPlayer(
            player, walkMoveX, walkMoveZ, walkJumpQueued, walkRun, camYaw, aircraft, world, spec, dt
        )
        walkJumpQueued = false
        stepAudioCooldown = (stepAudioCooldown - dt).coerceAtLeast(0f)
        if (player.zone != PlayerZone.COCKPIT_SEATED && player.isGrounded && hypot(walkMoveX, walkMoveZ) > 0.2f && stepAudioCooldown <= 0f) {
            onAudioEvent(AudioEvent.Footstep)
            stepAudioCooldown = if (walkRun) 0.30f else 0.48f
        }

        if (saveData.settings.graphicsQuality.showPassengers > 0) {
            passengers = peopleSim.stepPassengers(passengers, aircraft, boardingActive, deboardingActive, dt)
        }
        if (saveData.settings.graphicsQuality.showTraffic) {
            vehicles = peopleSim.stepVehicles(vehicles, player.pos, aircraft.pos, dt)
            aiTraffic = peopleSim.stepAiAircraft(aiTraffic, dt)
        }

        // Record replay telemetry every 0.5s
        replayRecordTimer += dt
        if (replayRecordTimer >= 0.5f && replayFrames.size < 240 && world.flightElapsedSec > 0.5f) {
            replayRecordTimer = 0f
            replayFrames.add(
                ReplayFrame(
                    t = world.flightElapsedSec,
                    px = aircraft.pos.x, py = aircraft.pos.y, pz = aircraft.pos.z,
                    yaw = aircraft.yaw, pitch = aircraft.pitch, roll = aircraft.roll,
                    speedKnots = aircraft.airspeedMps * MathUtil.MPS_TO_KNOTS,
                    altFt = aircraft.altitudeAglM * MathUtil.METERS_TO_FEET,
                    gear = aircraft.gearDeploy, flap = aircraft.flapDeploy,
                    phase = aircraft.phase.name
                )
            )
        }

        if (statusBannerTimer > 0f) {
            statusBannerTimer -= dt
            if (statusBannerTimer <= 0f) statusBanner = null
        }
    }

    private fun completeFlight(touchdownFpm: Float, spec: AircraftSpec, dep: AirportSpec, arr: AirportSpec) {
        val absFpm = abs(touchdownFpm)
        val grade = when {
            absFpm <= 160f -> "Butter Smooth"
            absFpm <= 280f -> "Excellent"
            absFpm <= 420f -> "Good"
            else -> "Firm Touchdown"
        }
        val mId = currentMission?.id
        val alreadyClaimed = mId != null && saveData.completedMissionIds.contains(mId)
        val baseXp = currentMission?.rewardXp ?: 250
        val baseCoins = currentMission?.rewardCoins ?: 600
        val earnedXp = if (alreadyClaimed) baseXp / 5 else baseXp
        val earnedCoins = if (alreadyClaimed) baseCoins / 5 else baseCoins

        val updatedCompleted = if (mId != null && !alreadyClaimed) saveData.completedMissionIds + mId else saveData.completedMissionIds
        val extraAch = mutableListOf<String>()
        if (world.timeHours < 5.5f || world.timeHours > 19.5f) extraAch.add("night_owl")
        if (world.weatherPreset == WeatherPreset.THUNDERSTORM || world.weatherPreset == WeatherPreset.HEAVY_RAIN || world.weatherPreset == WeatherPreset.LIGHT_RAIN) {
            extraAch.add("storm_rider")
        }

        val record = FlightRecord(
            id = "flt_${System.currentTimeMillis()}",
            timestampMs = System.currentTimeMillis(),
            aircraftId = spec.id,
            depCode = dep.code,
            arrCode = arr.code,
            durationSec = world.flightElapsedSec,
            landingFpm = touchdownFpm,
            grade = grade,
            missionId = mId,
            frames = replayFrames.toList()
        )

        persistSave(
            saveData.copy(
                xp = saveData.xp + earnedXp,
                coins = saveData.coins + earnedCoins,
                completedMissionIds = updatedCompleted.distinct(),
                achievements = (saveData.achievements + extraAch).distinct(),
                totalFlightMinutes = saveData.totalFlightMinutes + (world.flightElapsedSec / 60f).toInt().coerceAtLeast(1),
                flightHistory = (listOf(record) + saveData.flightHistory).take(12)
            )
        )

        deboardingActive = true
        missionOutcome = MissionOutcome(
            missionId = mId,
            title = currentMission?.title ?: "${dep.code} → ${arr.code} Flight Complete",
            depCode = dep.code,
            arrCode = arr.code,
            landingFpm = touchdownFpm,
            landingGrade = grade,
            xpEarned = earnedXp,
            coinsEarned = earnedCoins,
            alreadyClaimed = alreadyClaimed,
            durationSec = world.flightElapsedSec
        )
        onAudioEvent(AudioEvent.MissionComplete)
        pushSnapshot()
    }

    // --- Interactive Controls & Actions ---

    fun setFlightStick(pitch: Float, roll: Float) {
        val inv = if (saveData.settings.invertPitch) -1f else 1f
        val sens = saveData.settings.sensitivity
        controls = controls.copy(
            pitchInput = MathUtil.clampFinite(pitch * inv * sens, -1f, 1f, 0f),
            rollInput = MathUtil.clampFinite(roll * sens, -1f, 1f, 0f)
        )
    }

    fun setRudder(yaw: Float) {
        controls = controls.copy(yawInput = MathUtil.clampFinite(yaw, -1f, 1f, 0f))
    }

    fun setThrottle(value: Float) {
        controls = controls.copy(throttleTarget = MathUtil.clampFinite(value, 0f, 1f, 0f))
    }

    fun setWheelBrake(engaged: Boolean) {
        controls = controls.copy(wheelBrake = engaged)
    }

    fun toggleParkingBrake() {
        val next = !controls.parkingBrake
        controls = controls.copy(parkingBrake = next)
        showBanner(if (next) "Parking Brake SET" else "Parking Brake RELEASED")
        pushSnapshot()
    }

    fun toggleEngines() {
        val cond = saveData.aircraftConditions[aircraft.aircraftId] ?: AircraftCondition()
        if (!controls.enginesRunning) {
            val (ok, reason) = AircraftStateMachine.canStartEngines(aircraft, cond)
            if (!ok) {
                aircraft = aircraft.copy(lastBlockedReason = reason)
                showBanner(reason ?: "Cannot start engines.")
                pushSnapshot()
                return
            }
            controls = controls.copy(enginesRunning = true, strobeLights = true)
            showBanner("Engines Starting — Spooling Up")
        } else {
            if (!aircraft.onGround && aircraft.airspeedMps > 25f) {
                showBanner("Cannot shut down engines in flight!")
                return
            }
            controls = controls.copy(enginesRunning = false, throttleTarget = 0f, autopilotEnabled = false)
            showBanner("Engines Shutdown")
        }
        pushSnapshot()
    }

    fun cycleFlaps() {
        val next = (controls.flapsLevel + 1) % 4
        controls = controls.copy(flapsLevel = next)
        onAudioEvent(AudioEvent.FlapToggle)
        showBanner("Flaps: $next / 3")
        pushSnapshot()
    }

    fun toggleGear() {
        if (aircraft.onGround && controls.gearDown) {
            showBanner("Cannot retract gear while on ground!")
            return
        }
        val next = !controls.gearDown
        controls = controls.copy(gearDown = next)
        onAudioEvent(AudioEvent.GearToggle)
        showBanner(if (next) "Landing Gear DOWN" else "Landing Gear UP")
        pushSnapshot()
    }

    fun toggleSpoilers() {
        val next = !controls.spoilersArmed
        controls = controls.copy(spoilersArmed = next)
        showBanner(if (next) "Spoilers ARMED" else "Spoilers RETRACTED")
        pushSnapshot()
    }

    fun toggleReverseThrust() {
        if (!aircraft.onGround) {
            showBanner("Reverse thrust available on ground only.")
            return
        }
        val next = !controls.reverseThrust
        controls = controls.copy(reverseThrust = next)
        showBanner(if (next) "Reverse Thrust ACTIVE" else "Forward Thrust")
        pushSnapshot()
    }

    fun toggleAutopilot() {
        if (aircraft.onGround) {
            showBanner("Autopilot available once airborne.")
            return
        }
        val next = !controls.autopilotEnabled
        controls = if (next) {
            controls.copy(
                autopilotEnabled = true,
                apHeadingDeg = world.bearingToDestDeg,
                apAltitudeFt = maxOf(2200f, aircraft.altitudeAglM * MathUtil.METERS_TO_FEET),
                apSpeedKnots = maxOf(190f, aircraft.airspeedMps * MathUtil.MPS_TO_KNOTS)
            )
        } else controls.copy(autopilotEnabled = false)
        showBanner(if (next) "AP ON (HDG ${world.bearingToDestDeg.toInt()}° to ${world.arrCode})" else "AP OFF — Manual Control")
        pushSnapshot()
    }

    fun toggleLandingLights() {
        controls = controls.copy(landingLights = !controls.landingLights)
        pushSnapshot()
    }

    fun setTrim(delta: Float) {
        controls = controls.copy(trimPitch = (controls.trimPitch + delta).coerceIn(-0.25f, 0.25f))
        pushSnapshot()
    }

    fun setCameraMode(mode: CameraMode) {
        cameraMode = mode
        camYawOffset = 0f
        camPitchOffset = if (mode == CameraMode.PLAYER_THIRD_PERSON) 0.18f else 0.08f
        camZoom = 1f
        pushSnapshot()
    }

    fun cycleCameraMode() {
        val list = if (player.zone == PlayerZone.AIRPORT_APRON) {
            listOf(CameraMode.PLAYER_THIRD_PERSON, CameraMode.PLAYER_FIRST_PERSON, CameraMode.CHASE, CameraMode.AIRPORT_TOWER, CameraMode.CINEMATIC)
        } else {
            listOf(CameraMode.CHASE, CameraMode.PILOT_EYE, CameraMode.COCKPIT_WIDE, CameraMode.WING, CameraMode.CABIN_WINDOW, CameraMode.ABOVE_BEHIND, CameraMode.SIDE, CameraMode.FRONT, CameraMode.AIRPORT_TOWER, CameraMode.CINEMATIC)
        }
        val idx = list.indexOf(cameraMode)
        setCameraMode(list[(idx + 1) % list.size])
    }

    fun resetCamera() {
        camYawOffset = 0f
        camPitchOffset = if (cameraMode == CameraMode.PLAYER_THIRD_PERSON) 0.18f else 0.08f
        camZoom = 1f
        pushSnapshot()
    }

    fun setWeather(preset: WeatherPreset) {
        targetWeather = preset
        showBanner("Simulated Weather: ${preset.label}")
        pushSnapshot()
    }

    fun setTimeOfDay(preset: TimeOfDayPreset) {
        world = world.copy(timeOfDayPreset = preset, timeHours = preset.startHour)
        showBanner("Time: ${preset.label}")
        pushSnapshot()
    }

    fun acknowledgeWarning(id: String) {
        warningAndAtc.acknowledge(id)
        pushSnapshot()
    }

    fun triggerInteraction() {
        val spec = GameCatalogData.aircraftById(aircraft.aircraftId)
        when (player.interactionAction) {
            InteractionAction.BOARD_AIRCRAFT -> {
                val cabinSpawn = aircraft.pos + MathUtil.rotateLocalToWorld(Vec3(0f, -0.25f, -spec.fuselageLength * 0.22f), aircraft.yaw, 0f, 0f)
                player = player.copy(pos = cabinSpawn, zone = PlayerZone.CABIN_INTERIOR, yaw = aircraft.yaw)
                cameraMode = CameraMode.CABIN_WINDOW
                boardingActive = true
                unlockAchievement("explorer")
                showBanner("Boarded Cabin — Walk forward to Captain Seat!")
            }
            InteractionAction.ENTER_COCKPIT -> {
                player = player.copy(zone = PlayerZone.COCKPIT_SEATED, isSitting = true)
                cameraMode = CameraMode.COCKPIT_WIDE
                showBanner("Seated in Cockpit — Start engines & taxi!")
            }
            InteractionAction.EXIT_TO_CABIN -> {
                val aisle = aircraft.pos + MathUtil.rotateLocalToWorld(Vec3(0f, -0.25f, -spec.fuselageLength * 0.28f), aircraft.yaw, 0f, 0f)
                player = player.copy(pos = aisle, zone = PlayerZone.CABIN_INTERIOR, isSitting = false)
                cameraMode = CameraMode.CABIN_WINDOW
            }
            InteractionAction.EXIT_TO_APRON -> {
                if (!aircraft.onGround) {
                    showBanner("Cannot exit aircraft in flight!")
                    return
                }
                val door = peopleSim.localToWorldDoor(aircraft)
                player = player.copy(pos = Vec3(door.x - 4f, 0f, door.z), zone = PlayerZone.AIRPORT_APRON)
                cameraMode = CameraMode.PLAYER_THIRD_PERSON
                if (world.atArrAirport) deboardingActive = true
                showBanner("Exited to Apron")
            }
            else -> Unit
        }
        pushSnapshot()
    }

    /** Quick-board helper from HUD so players can also smoothly transition straight to Pilot Seat. */
    fun quickBoardToCockpit() {
        player = player.copy(zone = PlayerZone.COCKPIT_SEATED, isSitting = true)
        cameraMode = CameraMode.CHASE
        if (aircraft.passengersBoarded < aircraft.targetPassengers / 2) {
            aircraft = aircraft.copy(passengersBoarded = aircraft.targetPassengers, boardingProgress = 1f)
        }
        showBanner("Seated in Cockpit")
        pushSnapshot()
    }

    /** Warp straight onto departure runway ready for takeoff (great usability shortcut!). */
    fun positionOnRunwayForTakeoff() {
        val spec = GameCatalogData.aircraftById(aircraft.aircraftId)
        val dep = GameCatalogData.airportByCode(world.depCode)
        aircraft = aircraft.copy(
            pos = Vec3(0f, spec.gearHeight, dep.runwayLengthM * 0.36f),
            vel = Vec3.ZERO,
            yaw = 0f, pitch = 0f, roll = 0f,
            onGround = true,
            engineRpm = 0.28f,
            airspeedMps = 0f,
            passengersBoarded = aircraft.targetPassengers,
            boardingProgress = 1f,
            phase = AircraftPhase.PREFLIGHT
        )
        controls = controls.copy(enginesRunning = true, parkingBrake = false, flapsLevel = 1, strobeLights = true, throttleTarget = 0.14f)
        player = player.copy(zone = PlayerZone.COCKPIT_SEATED, isSitting = true)
        cameraMode = CameraMode.CHASE
        showBanner("Lined up on Runway ${dep.runwayId} — Throttle Up!")
        pushSnapshot()
    }

    /** Safe reset if player ever drifts or wants a fresh approach to destination. */
    fun teleportToFinalApproach() {
        val spec = GameCatalogData.aircraftById(aircraft.aircraftId)
        aircraft = aircraft.copy(
            pos = Vec3(0f, 340f, world.destWorldPos.z + 2950f),
            vel = Vec3(0f, -4.5f, -spec.vApproachKnots * MathUtil.KNOTS_TO_MPS),
            yaw = 0f, pitch = -0.045f, roll = 0f,
            onGround = false,
            gearDeploy = 1f,
            flapDeploy = 0.66f,
            engineRpm = 0.56f,
            airspeedMps = spec.vApproachKnots * MathUtil.KNOTS_TO_MPS,
            phase = AircraftPhase.APPROACH
        )
        controls = controls.copy(enginesRunning = true, gearDown = true, flapsLevel = 2, throttleTarget = 0.48f, autopilotEnabled = false, parkingBrake = false)
        player = player.copy(zone = PlayerZone.COCKPIT_SEATED, isSitting = true)
        world = world.copy(flightElapsedSec = maxOf(world.flightElapsedSec, 35f))
        cameraMode = CameraMode.CHASE
        showBanner("On Final Approach to ${world.arrCode}!")
        pushSnapshot()
    }

    fun dismissOutcome() {
        missionOutcome = null
        pushSnapshot()
    }

    fun repairAircraft(aircraftId: String, costCoins: Int): Boolean {
        if (saveData.coins < costCoins) return false
        val updated = saveData.copy(
            coins = saveData.coins - costCoins,
            aircraftConditions = saveData.aircraftConditions + (aircraftId to AircraftCondition(100f, 100f, 100f, false))
        )
        persistSave(updated)
        return true
    }

    private fun unlockAchievement(id: String) {
        if (!saveData.achievements.contains(id)) {
            persistSave(saveData.copy(achievements = saveData.achievements + id))
        }
    }

    private fun persistSave(updated: SaveDataV1) {
        saveData = updated
        onSaveChanged(updated)
    }

    private fun pushAtc(msg: AtcMessage) {
        atcLog = (listOf(msg) + atcLog).take(6)
        val spoken = if (saveData.settings.language == "HI") msg.textHi else msg.textEn
        onAudioEvent(AudioEvent.SpeakAtc(spoken, saveData.settings.language))
    }

    private fun showBanner(text: String) {
        statusBanner = text
        statusBannerTimer = 3.2f
    }

    private fun buildRenderState(): RenderFrameState = RenderFrameState(
        aircraft = aircraft,
        controls = controls,
        player = player,
        world = world,
        cameraMode = cameraMode,
        cameraYawOffset = camYawOffset,
        cameraPitchOffset = camPitchOffset,
        cameraZoom = camZoom,
        depAirport = GameCatalogData.airportByCode(world.depCode),
        arrAirport = GameCatalogData.airportByCode(world.arrCode),
        aircraftSpec = GameCatalogData.aircraftById(aircraft.aircraftId),
        livery = GameCatalogData.liveryById(aircraft.liveryId),
        playerOutfit = PlayerOutfit.entries.firstOrNull { it.id == saveData.selectedOutfitId } ?: PlayerOutfit.CAPTAIN,
        passengers = passengers,
        vehicles = vehicles,
        aiAircraft = aiTraffic,
        graphics = if (thermalReduced) GraphicsQuality.LOW else saveData.settings.graphicsQuality,
        reducedShake = saveData.settings.reducedCameraShake
    )

    private fun pushSnapshot() {
        val totalReplayT = replayPlaybackRecord?.frames?.lastOrNull()?.t?.coerceAtLeast(1f) ?: 1f
        _snapshot.value = SimSnapshot(
            mode = currentMode,
            paused = paused,
            replayPlaying = replayPlaying,
            replayProgress = (replayPlaybackTime / totalReplayT).coerceIn(0f, 1f),
            aircraft = aircraft,
            controls = controls,
            player = player,
            world = world,
            cameraMode = cameraMode,
            activeWarnings = activeWarnings,
            warningHistory = warningHistory,
            atcLog = atcLog,
            currentMission = currentMission,
            missionOutcome = missionOutcome,
            fpsEstimate = measuredFps,
            thermalReduced = thermalReduced,
            passengersCount = aircraft.passengersBoarded,
            condition = saveData.aircraftConditions[aircraft.aircraftId] ?: AircraftCondition(),
            statusBanner = statusBanner
        )
    }
}
