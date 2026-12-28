package com.example.core

enum class AppScreen {
    LOADING,
    MAIN_MENU,
    SIMULATOR,
    HANGAR,
    MAP_PLANNER,
    CAREER,
    REPLAY_LIST,
    SETTINGS
}

enum class GameMode(val label: String, val subtitle: String) {
    FREE_FLIGHT("Free Flight", "Depart from runway ready to fly"),
    AIRPORT_TO_AIRPORT("Airport to Airport", "Full gate-to-gate flight loop"),
    CAREER("Career Mission", "Earn XP & credits on routes"),
    PASSENGER_MODE("Passenger Mode", "Explore cabin & watch boarding"),
    FREE_WORLD("Free World", "Walk airport, board & explore"),
    REPLAY("Flight Replay", "Review saved flight telemetry")
}

enum class AircraftPhase(val label: String) {
    PARKED("Parked at Gate"),
    PREFLIGHT("Preflight Ready"),
    ENGINE_STARTING("Engine Start"),
    TAXI("Taxi"),
    TAKEOFF_ROLL("Takeoff Roll"),
    CLIMB("Climb"),
    CRUISE("Cruise"),
    DESCENT("Descent"),
    APPROACH("Approach"),
    LANDING("Landing Flare"),
    ROLLOUT("Rollout"),
    TAXI_TO_GATE("Taxi to Gate"),
    SHUTDOWN("Shutdown"),
    MAINTENANCE("Maintenance Hold")
}

enum class CameraMode(val label: String) {
    CHASE("Chase"),
    PILOT_EYE("Pilot Eye"),
    COCKPIT_WIDE("Cockpit Wide"),
    ABOVE_BEHIND("High Chase"),
    SIDE("Side Profile"),
    FRONT("Front Nose"),
    WING("Wing View"),
    CABIN_WINDOW("Cabin Window"),
    CINEMATIC("Cinematic"),
    FREE_ORBIT("Free Orbit"),
    AIRPORT_TOWER("ATC Tower"),
    PLAYER_THIRD_PERSON("Third Person"),
    PLAYER_FIRST_PERSON("First Person")
}

enum class WeatherPreset(
    val label: String,
    val cloudCoverage: Float,
    val rainIntensity: Float,
    val snowIntensity: Float,
    val fogDensity: Float,
    val windSpeedMps: Float,
    val stormLightning: Boolean,
    val wetness: Float,
    val dustIntensity: Float
) {
    CLEAR("Clear Sky", 0.15f, 0f, 0f, 0.00018f, 2.0f, false, 0f, 0f),
    PARTLY_CLOUDY("Partly Cloudy", 0.45f, 0f, 0f, 0.00024f, 4.5f, false, 0f, 0f),
    OVERCAST("Overcast", 0.85f, 0f, 0f, 0.00038f, 6.0f, false, 0.15f, 0f),
    LIGHT_RAIN("Light Rain", 0.82f, 0.42f, 0f, 0.00050f, 7.5f, false, 0.65f, 0f),
    HEAVY_RAIN("Heavy Rain", 0.95f, 0.88f, 0f, 0.00072f, 11.5f, false, 0.95f, 0f),
    FOG("Dense Fog", 0.70f, 0f, 0f, 0.00145f, 2.5f, false, 0.35f, 0f),
    THUNDERSTORM("Thunderstorm", 1.0f, 1.0f, 0f, 0.00088f, 16.0f, true, 1.0f, 0f),
    SNOW("Snowfall", 0.88f, 0f, 0.82f, 0.00068f, 8.5f, false, 0.4f, 0f),
    DUSTY_DESERT("Desert Haze", 0.25f, 0f, 0f, 0.00062f, 9.0f, false, 0f, 0.75f)
}

enum class TimeOfDayPreset(val label: String, val startHour: Float) {
    SUNRISE("Sunrise", 6.2f),
    MORNING("Morning", 9.0f),
    AFTERNOON("Afternoon", 14.2f),
    SUNSET("Sunset", 18.0f),
    NIGHT("Night", 22.0f),
    DYNAMIC("Dynamic Cycle", 16.8f)
}

enum class ControlLayoutPreset(val label: String) {
    BEGINNER("Beginner"),
    STANDARD("Standard"),
    ADVANCED("Advanced")
}

enum class GraphicsQuality(
    val label: String,
    val renderScale: Float,
    val maxParticles: Int,
    val showClouds: Boolean,
    val showTraffic: Boolean,
    val showPassengers: Int
) {
    LOW("Low", 0.70f, 220, false, false, 6),
    MEDIUM("Medium", 0.85f, 480, true, true, 12),
    HIGH("High", 1.0f, 800, true, true, 18),
    ULTRA("Ultra", 1.0f, 1100, true, true, 24)
}

enum class AlertSeverity { NORMAL, CAUTION, CRITICAL }

data class WarningAlert(
    val id: String,
    val code: String,
    val title: String,
    val severity: AlertSeverity,
    val acknowledged: Boolean = false,
    val active: Boolean = true,
    val timestampSec: Float = 0f
)

data class AtcMessage(
    val id: Long,
    val channel: String,
    val sender: String,
    val textEn: String,
    val textHi: String,
    val timestampSec: Float
)

enum class PassengerPhase {
    WAITING_AT_GATE,
    WALKING_TO_BOARD,
    BOARDING_CABIN,
    SEATED,
    DEBOARDING,
    EXITED
}

data class PassengerState(
    val id: Int,
    val name: String,
    val seatRow: Int,
    val seatSide: Int, // -1 left, +1 right
    val phase: PassengerPhase,
    val pos: Vec3,
    val yaw: Float,
    val walkCycle: Float,
    val shirtColor: Long,
    val pantsColor: Long,
    val skinColor: Long,
    val hairColor: Long
)

data class TrafficVehicle(
    val id: Int,
    val kind: VehicleKind,
    val pos: Vec3,
    val yaw: Float,
    val speed: Float,
    val waypointIdx: Int,
    val colorHex: Long
)

enum class VehicleKind {
    BAGGAGE_TRACTOR,
    FUEL_TANKER,
    SHUTTLE_BUS,
    OPS_VAN,
    FOLLOW_ME
}

data class AiAircraft(
    val id: Int,
    val pos: Vec3,
    val yaw: Float,
    val pitch: Float,
    val roll: Float,
    val speedMps: Float,
    val colorHex: Long,
    val orbitRadius: Float,
    val orbitAngle: Float,
    val altitudeM: Float
)

enum class PlayerZone {
    AIRPORT_APRON,
    CABIN_INTERIOR,
    COCKPIT_SEATED
}

data class PlayerState(
    val pos: Vec3 = Vec3(-26f, 0f, -14f),
    val vel: Vec3 = Vec3.ZERO,
    val yaw: Float = -0.8f,
    val pitch: Float = 0f,
    val walkCycle: Float = 0f,
    val isGrounded: Boolean = true,
    val isRunning: Boolean = false,
    val isSitting: Boolean = false,
    val zone: PlayerZone = PlayerZone.AIRPORT_APRON,
    val interactionPrompt: String? = null,
    val interactionAction: InteractionAction = InteractionAction.NONE
)

enum class InteractionAction {
    NONE,
    BOARD_AIRCRAFT,
    ENTER_COCKPIT,
    EXIT_TO_CABIN,
    EXIT_TO_APRON,
    OPEN_MAINTENANCE,
    DEBOARD_PASSENGERS
}

data class FlightControlsState(
    val pitchInput: Float = 0f,     // -1..1 (positive nose up)
    val rollInput: Float = 0f,      // -1..1 (positive bank right)
    val yawInput: Float = 0f,       // -1..1 (positive rudder right)
    val throttleTarget: Float = 0f, // 0..1
    val reverseThrust: Boolean = false,
    val flapsLevel: Int = 0,        // 0, 1, 2, 3
    val spoilersArmed: Boolean = false,
    val gearDown: Boolean = true,
    val parkingBrake: Boolean = true,
    val wheelBrake: Boolean = false,
    val autopilotEnabled: Boolean = false,
    val apHeadingDeg: Float = 0f,
    val apAltitudeFt: Float = 3500f,
    val apSpeedKnots: Float = 240f,
    val landingLights: Boolean = true,
    val navLights: Boolean = true,
    val beaconLights: Boolean = true,
    val strobeLights: Boolean = false,
    val cabinLights: Boolean = true,
    val trimPitch: Float = 0f,      // -0.3..0.3
    val enginesRunning: Boolean = false,
    val engineRpmTarget: Float = 0f
)

data class AircraftState(
    val aircraftId: String = "a320neo",
    val liveryId: String = "sky_pulse",
    val phase: AircraftPhase = AircraftPhase.PARKED,
    val pos: Vec3 = Vec3(0f, 2.85f, 0f),
    val vel: Vec3 = Vec3.ZERO,
    val yaw: Float = 0f,      // rad, 0 = -Z (north)
    val pitch: Float = 0f,    // rad, + = nose up
    val roll: Float = 0f,     // rad, + = right wing down
    val angVelPitch: Float = 0f,
    val angVelRoll: Float = 0f,
    val angVelYaw: Float = 0f,
    val airspeedMps: Float = 0f,
    val verticalSpeedMps: Float = 0f,
    val aoaRad: Float = 0f,
    val altitudeAglM: Float = 0f,
    val onGround: Boolean = true,
    val engineRpm: Float = 0f,        // 0..1
    val engineTempC: Float = 28f,
    val fuelKg: Float = 14000f,
    val gearDeploy: Float = 1f,       // 0 retracted..1 down
    val gearCompression: Float = 0f,  // 0..0.35m on touchdown
    val flapDeploy: Float = 0f,       // 0..1
    val spoilerDeploy: Float = 0f,    // 0..1
    val fanSpinRad: Float = 0f,
    val aileronDefl: Float = 0f,
    val elevatorDefl: Float = 0f,
    val rudderDefl: Float = 0f,
    val touchdownBurstTimer: Float = 0f,
    val touchdownVertSpeedFpm: Float = 0f,
    val boardingProgress: Float = 0f, // 0..1
    val passengersBoarded: Int = 0,
    val targetPassengers: Int = 120,
    val lastBlockedReason: String? = null
)

data class WorldState(
    val depCode: String = "DEL",
    val arrCode: String = "BOM",
    val destWorldPos: Vec3 = Vec3(0f, 0f, -8500f),
    val runwayLengthM: Float = 3800f,
    val runwayWidthM: Float = 60f,
    val weatherPreset: WeatherPreset = WeatherPreset.CLEAR,
    val cloudCoverage: Float = 0.15f,
    val rainIntensity: Float = 0f,
    val snowIntensity: Float = 0f,
    val fogDensity: Float = 0.00018f,
    val windSpeedMps: Float = 2f,
    val windDirRad: Float = 0.6f,
    val wetness: Float = 0f,
    val dustIntensity: Float = 0f,
    val lightningFlash: Float = 0f,
    val timeOfDayPreset: TimeOfDayPreset = TimeOfDayPreset.AFTERNOON,
    val timeHours: Float = 14.2f,
    val elapsedSec: Float = 0f,
    val flightElapsedSec: Float = 0f,
    val distanceToDestM: Float = 8500f,
    val bearingToDestDeg: Float = 0f,
    val atArrAirport: Boolean = false
)

data class MissionSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val depCode: String,
    val arrCode: String,
    val recommendedAircraftId: String,
    val weather: WeatherPreset,
    val timeOfDay: TimeOfDayPreset,
    val rewardXp: Int,
    val rewardCoins: Int,
    val minPassengers: Int,
    val emergencyNote: String? = null
)

data class MissionOutcome(
    val missionId: String?,
    val title: String,
    val depCode: String,
    val arrCode: String,
    val landingFpm: Float,
    val landingGrade: String,
    val xpEarned: Int,
    val coinsEarned: Int,
    val alreadyClaimed: Boolean,
    val durationSec: Float
)

data class ReplayFrame(
    val t: Float,
    val px: Float,
    val py: Float,
    val pz: Float,
    val yaw: Float,
    val pitch: Float,
    val roll: Float,
    val speedKnots: Float,
    val altFt: Float,
    val gear: Float,
    val flap: Float,
    val phase: String
)

data class FlightRecord(
    val id: String,
    val timestampMs: Long,
    val aircraftId: String,
    val depCode: String,
    val arrCode: String,
    val durationSec: Float,
    val landingFpm: Float,
    val grade: String,
    val missionId: String? = null,
    val frames: List<ReplayFrame> = emptyList()
)

data class AircraftCondition(
    val airframePct: Float = 100f,
    val enginePct: Float = 100f,
    val hydraulicsPct: Float = 100f,
    val needsInspection: Boolean = false
) {
    val minHealthPct: Float get() = minOf(airframePct, enginePct, hydraulicsPct)
    val groundedForMaintenance: Boolean get() = minHealthPct < 35f || needsInspection
}

enum class PlayerOutfit(val id: String, val label: String, val shirtHex: Long, val pantsHex: Long, val isPilot: Boolean) {
    CAPTAIN("captain", "Captain Navy", 0xFF0F2544, 0xFF0A1628, true),
    FIRST_OFFICER("fo", "First Officer", 0xFFF1F5F9, 0xFF0F172A, true),
    GROUND_CREW("crew", "Ground Crew", 0xFFEAB308, 0xFF1E293B, false),
    CASUAL("casual", "Casual Jacket", 0xFF0EA5E9, 0xFF334155, false)
}

data class GameSettings(
    val graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH,
    val masterVolume: Float = 0.8f,
    val engineVolume: Float = 0.75f,
    val environmentVolume: Float = 0.65f,
    val voiceVolume: Float = 0.85f,
    val alertVolume: Float = 0.85f,
    val subtitlesEnabled: Boolean = true,
    val language: String = "EN", // "EN" or "HI"
    val controlLayout: ControlLayoutPreset = ControlLayoutPreset.STANDARD,
    val leftHanded: Boolean = false,
    val controlSizeScale: Float = 1.0f,
    val controlOpacity: Float = 0.82f,
    val sensitivity: Float = 1.0f,
    val invertPitch: Boolean = false,
    val reducedCameraShake: Boolean = false,
    val uiScale: Float = 1.0f
)

data class SaveDataV1(
    val schemaVersion: Int = 1,
    val xp: Int = 0,
    val coins: Int = 2500,
    val completedMissionIds: List<String> = emptyList(),
    val achievements: List<String> = emptyList(),
    val aircraftConditions: Map<String, AircraftCondition> = emptyMap(),
    val flightHistory: List<FlightRecord> = emptyList(),
    val selectedAircraftId: String = "a320neo",
    val selectedLiveryId: String = "sky_pulse",
    val selectedOutfitId: String = "captain",
    val selectedDepCode: String = "DEL",
    val selectedArrCode: String = "BOM",
    val totalFlightMinutes: Int = 0,
    val totalLandings: Int = 0,
    val settings: GameSettings = GameSettings()
)

data class SimSnapshot(
    val mode: GameMode = GameMode.FREE_FLIGHT,
    val paused: Boolean = false,
    val replayPlaying: Boolean = false,
    val replayProgress: Float = 0f,
    val aircraft: AircraftState = AircraftState(),
    val controls: FlightControlsState = FlightControlsState(),
    val player: PlayerState = PlayerState(),
    val world: WorldState = WorldState(),
    val cameraMode: CameraMode = CameraMode.CHASE,
    val activeWarnings: List<WarningAlert> = emptyList(),
    val warningHistory: List<WarningAlert> = emptyList(),
    val atcLog: List<AtcMessage> = emptyList(),
    val currentMission: MissionSpec? = null,
    val missionOutcome: MissionOutcome? = null,
    val fpsEstimate: Int = 60,
    val thermalReduced: Boolean = false,
    val passengersCount: Int = 0,
    val condition: AircraftCondition = AircraftCondition(),
    val statusBanner: String? = null
)
