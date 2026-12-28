package com.example.core

import kotlin.math.roundToInt

enum class WingletStyle {
    SHARKLET,       // A320neo tall upturned wingtip
    SPLIT_SCIMITAR, // B737 MAX forked upper+lower tip
    RAKED,          // B787 / B777 swept blended raked tip
    CURVED_BLENDED, // A350 swept graceful scimitar curl
    DOUBLE_FENCE    // A380 wingtip fence
}

enum class ControlStickType { SIDESTICK, YOKE }

data class LiverySpec(
    val id: String,
    val name: String,
    val airlineName: String,
    val fuselageHex: Long,
    val accentHex: Long,
    val tailHex: Long,
    val bellyHex: Long,
    val stripeHex: Long
)

data class AircraftSpec(
    val id: String,
    val displayName: String,
    val manufacturerClass: String,
    val category: String,
    val description: String,
    // Geometry dimensions (meters, real-inspired proportions)
    val fuselageLength: Float,
    val fuselageRadius: Float,
    val doubleDeck: Boolean,
    val wingspan: Float,
    val wingRootChord: Float,
    val wingTipChord: Float,
    val wingSweepDeg: Float,
    val wingDihedralDeg: Float,
    val wingZOffset: Float,
    val wingletStyle: WingletStyle,
    val tailHeight: Float,
    val tailSpan: Float,
    val engineCount: Int, // 2 or 4
    val engineRadius: Float,
    val engineLength: Float,
    val enginePositionsX: List<Float>,
    val enginePositionsZ: List<Float>,
    val engineDropY: Float,
    val gearHeight: Float,
    val noseGearZ: Float,
    val mainGearZ: Float,
    val mainGearTrackX: Float,
    val passengerCapacity: Int,
    val cabinClasses: String,
    val stickType: ControlStickType,
    // Simplified game physics characteristics
    val emptyMassKg: Float,
    val maxFuelKg: Float,
    val maxThrustN: Float,
    val wingAreaM2: Float,
    val cruiseSpeedKnots: Float,
    val stallSpeedKnots: Float,
    val vRotateKnots: Float,
    val vApproachKnots: Float,
    val vMaxKnots: Float,
    val minRunwayLengthM: Float,
    val maxRangeKm: Float,
    val fuelBurnKgPerSecFull: Float,
    val pitchAuthority: Float,
    val rollAuthority: Float,
    val yawAuthority: Float
)

enum class AirportBiome {
    URBAN_PLAINS,
    COASTAL_HUMID,
    DESERT_ARID,
    TROPICAL_ISLAND,
    TEMPERATE_GREEN
}

data class AirportSpec(
    val code: String,
    val name: String,
    val city: String,
    val country: String,
    val lat: Double,
    val lon: Double,
    val elevationM: Float,
    val runwayId: String,
    val runwayHeadingDeg: Float,
    val runwayLengthM: Float,
    val runwayWidthM: Float,
    val biome: AirportBiome,
    val terminalAccentHex: Long,
    val defaultWeather: WeatherPreset,
    val hasOceanCoast: Boolean,
    val hasMountains: Boolean,
    val mountainDirX: Float,
    val mountainDirZ: Float,
    val note: String = "Approximate game-generated representation (not real-world navigation data)."
)

data class RouteValidationResult(
    val valid: Boolean,
    val distanceKm: Float,
    val gameDistanceMeters: Float,
    val estimatedMinutes: Int,
    val bearingDeg: Float,
    val message: String,
    val warning: String? = null
)

object GameCatalogData {

    val liveries: List<LiverySpec> = listOf(
        LiverySpec(
            id = "sky_pulse",
            name = "SkyPulse Cyan",
            airlineName = "SkyPulse Air (Fictional)",
            fuselageHex = 0xFFEFF4F8,
            accentHex = 0xFF0EA5E9,
            tailHex = 0xFF0B2545,
            bellyHex = 0xFFCBD5E1,
            stripeHex = 0xFF38BDF8
        ),
        LiverySpec(
            id = "solar_gold",
            name = "Solar Meridian",
            airlineName = "Meridian Global (Fictional)",
            fuselageHex = 0xFFFAF6EE,
            accentHex = 0xFFD97706,
            tailHex = 0xFF78350F,
            bellyHex = 0xFFD6D3D1,
            stripeHex = 0xFFFBBF24
        ),
        LiverySpec(
            id = "crimson_apex",
            name = "Crimson Apex",
            airlineName = "Apex Intercontinental (Fictional)",
            fuselageHex = 0xFFF1F5F9,
            accentHex = 0xFFDC2626,
            tailHex = 0xFF7F1D1D,
            bellyHex = 0xFF94A3B8,
            stripeHex = 0xFFEF4444
        ),
        LiverySpec(
            id = "aurora_emerald",
            name = "Aurora Emerald",
            airlineName = "Aurora Wings (Fictional)",
            fuselageHex = 0xFFF0FDF4,
            accentHex = 0xFF059669,
            tailHex = 0xFF064E3B,
            bellyHex = 0xFFCBD5E1,
            stripeHex = 0xFF34D399
        ),
        LiverySpec(
            id = "midnight_royal",
            name = "Sovereign Midnight",
            airlineName = "Sovereign Airways (Fictional)",
            fuselageHex = 0xFFE2E8F0,
            accentHex = 0xFF6366F1,
            tailHex = 0xFF1E1B4B,
            bellyHex = 0xFF64748B,
            stripeHex = 0xFF818CF8
        )
    )

    val aircraftFleet: List<AircraftSpec> = listOf(
        AircraftSpec(
            id = "a320neo",
            displayName = "Aero A320neo",
            manufacturerClass = "A320-Style Twinjet",
            category = "Narrow-Body",
            description = "Agile short-to-medium range airliner with signature upturned sharklets and responsive sidestick handling.",
            fuselageLength = 37.6f,
            fuselageRadius = 2.0f,
            doubleDeck = false,
            wingspan = 35.8f,
            wingRootChord = 6.2f,
            wingTipChord = 1.6f,
            wingSweepDeg = 25f,
            wingDihedralDeg = 5.5f,
            wingZOffset = 1.2f,
            wingletStyle = WingletStyle.SHARKLET,
            tailHeight = 11.7f,
            tailSpan = 12.4f,
            engineCount = 2,
            engineRadius = 1.25f,
            engineLength = 4.2f,
            enginePositionsX = listOf(-6.2f, 6.2f),
            enginePositionsZ = listOf(-2.0f, -2.0f),
            engineDropY = 1.4f,
            gearHeight = 2.85f,
            noseGearZ = -13.5f,
            mainGearZ = 1.8f,
            mainGearTrackX = 3.9f,
            passengerCapacity = 162,
            cabinClasses = "Business • Economy",
            stickType = ControlStickType.SIDESTICK,
            emptyMassKg = 44500f,
            maxFuelKg = 19000f,
            maxThrustN = 255000f,
            wingAreaM2 = 122f,
            cruiseSpeedKnots = 450f,
            stallSpeedKnots = 108f,
            vRotateKnots = 132f,
            vApproachKnots = 136f,
            vMaxKnots = 510f,
            minRunwayLengthM = 1750f,
            maxRangeKm = 6300f,
            fuelBurnKgPerSecFull = 1.45f,
            pitchAuthority = 1.05f,
            rollAuthority = 1.20f,
            yawAuthority = 1.0f
        ),
        AircraftSpec(
            id = "b737max",
            displayName = "Skyline B737 MAX",
            manufacturerClass = "737-Style Twinjet",
            category = "Narrow-Body",
            description = "Compact workhorse featuring split scimitar winglets, crisp yoke response, and short-field agility.",
            fuselageLength = 39.5f,
            fuselageRadius = 1.92f,
            doubleDeck = false,
            wingspan = 35.9f,
            wingRootChord = 5.9f,
            wingTipChord = 1.5f,
            wingSweepDeg = 26f,
            wingDihedralDeg = 6.0f,
            wingZOffset = 1.0f,
            wingletStyle = WingletStyle.SPLIT_SCIMITAR,
            tailHeight = 12.3f,
            tailSpan = 14.3f,
            engineCount = 2,
            engineRadius = 1.18f,
            engineLength = 4.0f,
            enginePositionsX = listOf(-5.6f, 5.6f),
            enginePositionsZ = listOf(-2.4f, -2.4f),
            engineDropY = 1.15f,
            gearHeight = 2.6f,
            noseGearZ = -14.2f,
            mainGearZ = 1.5f,
            mainGearTrackX = 3.6f,
            passengerCapacity = 174,
            cabinClasses = "Business • Economy",
            stickType = ControlStickType.YOKE,
            emptyMassKg = 45100f,
            maxFuelKg = 20800f,
            maxThrustN = 260000f,
            wingAreaM2 = 127f,
            cruiseSpeedKnots = 455f,
            stallSpeedKnots = 110f,
            vRotateKnots = 135f,
            vApproachKnots = 139f,
            vMaxKnots = 515f,
            minRunwayLengthM = 1850f,
            maxRangeKm = 6570f,
            fuelBurnKgPerSecFull = 1.50f,
            pitchAuthority = 1.0f,
            rollAuthority = 1.15f,
            yawAuthority = 1.05f
        ),
        AircraftSpec(
            id = "b787_9",
            displayName = "Horizon B787-9",
            manufacturerClass = "787-Style Wide-Body",
            category = "Wide-Body",
            description = "Long-haul composite cruiser with gracefully flexed raked wings, wide panoramic windows, and silky pitch stability.",
            fuselageLength = 62.8f,
            fuselageRadius = 2.9f,
            doubleDeck = false,
            wingspan = 60.1f,
            wingRootChord = 9.8f,
            wingTipChord = 1.8f,
            wingSweepDeg = 32f,
            wingDihedralDeg = 6.5f,
            wingZOffset = 2.4f,
            wingletStyle = WingletStyle.RAKED,
            tailHeight = 17.0f,
            tailSpan = 19.8f,
            engineCount = 2,
            engineRadius = 1.75f,
            engineLength = 5.4f,
            enginePositionsX = listOf(-10.2f, 10.2f),
            enginePositionsZ = listOf(-3.2f, -3.2f),
            engineDropY = 1.9f,
            gearHeight = 3.65f,
            noseGearZ = -23.0f,
            mainGearZ = 3.2f,
            mainGearTrackX = 5.6f,
            passengerCapacity = 290,
            cabinClasses = "First • Business • Economy",
            stickType = ControlStickType.YOKE,
            emptyMassKg = 128800f,
            maxFuelKg = 101500f,
            maxThrustN = 660000f,
            wingAreaM2 = 377f,
            cruiseSpeedKnots = 490f,
            stallSpeedKnots = 114f,
            vRotateKnots = 144f,
            vApproachKnots = 142f,
            vMaxKnots = 545f,
            minRunwayLengthM = 2500f,
            maxRangeKm = 14010f,
            fuelBurnKgPerSecFull = 2.75f,
            pitchAuthority = 0.85f,
            rollAuthority = 0.88f,
            yawAuthority = 0.85f
        ),
        AircraftSpec(
            id = "a350_900",
            displayName = "Aurora A350-900",
            manufacturerClass = "A350-Style Wide-Body",
            category = "Wide-Body",
            description = "Next-gen wide-body jet with dark bandit-mask cockpit framing, curved scimitar winglets, and effortless long-range glide.",
            fuselageLength = 66.8f,
            fuselageRadius = 2.98f,
            doubleDeck = false,
            wingspan = 64.75f,
            wingRootChord = 10.6f,
            wingTipChord = 2.0f,
            wingSweepDeg = 31.9f,
            wingDihedralDeg = 6.0f,
            wingZOffset = 2.8f,
            wingletStyle = WingletStyle.CURVED_BLENDED,
            tailHeight = 17.05f,
            tailSpan = 20.5f,
            engineCount = 2,
            engineRadius = 1.85f,
            engineLength = 5.7f,
            enginePositionsX = listOf(-10.8f, 10.8f),
            enginePositionsZ = listOf(-3.4f, -3.4f),
            engineDropY = 2.0f,
            gearHeight = 3.8f,
            noseGearZ = -24.5f,
            mainGearZ = 3.5f,
            mainGearTrackX = 5.8f,
            passengerCapacity = 315,
            cabinClasses = "First • Business • Economy",
            stickType = ControlStickType.SIDESTICK,
            emptyMassKg = 142400f,
            maxFuelKg = 112000f,
            maxThrustN = 760000f,
            wingAreaM2 = 442f,
            cruiseSpeedKnots = 495f,
            stallSpeedKnots = 116f,
            vRotateKnots = 146f,
            vApproachKnots = 145f,
            vMaxKnots = 550f,
            minRunwayLengthM = 2550f,
            maxRangeKm = 15000f,
            fuelBurnKgPerSecFull = 3.05f,
            pitchAuthority = 0.84f,
            rollAuthority = 0.86f,
            yawAuthority = 0.84f
        ),
        AircraftSpec(
            id = "b777_300er",
            displayName = "Atlas B777-300ER",
            manufacturerClass = "777-Style Long-Haul",
            category = "Heavy Twinjet",
            description = "Flagship intercontinental twinjet powered by colossal turbofans with commanding takeoff acceleration.",
            fuselageLength = 73.9f,
            fuselageRadius = 3.1f,
            doubleDeck = false,
            wingspan = 64.8f,
            wingRootChord = 12.2f,
            wingTipChord = 2.2f,
            wingSweepDeg = 31.6f,
            wingDihedralDeg = 6.0f,
            wingZOffset = 3.2f,
            wingletStyle = WingletStyle.RAKED,
            tailHeight = 18.5f,
            tailSpan = 21.5f,
            engineCount = 2,
            engineRadius = 2.08f,
            engineLength = 6.4f,
            enginePositionsX = listOf(-11.4f, 11.4f),
            enginePositionsZ = listOf(-3.6f, -3.6f),
            engineDropY = 2.2f,
            gearHeight = 4.05f,
            noseGearZ = -27.2f,
            mainGearZ = 4.0f,
            mainGearTrackX = 6.2f,
            passengerCapacity = 368,
            cabinClasses = "First • Business • Economy",
            stickType = ControlStickType.YOKE,
            emptyMassKg = 167800f,
            maxFuelKg = 145500f,
            maxThrustN = 1020000f,
            wingAreaM2 = 436f,
            cruiseSpeedKnots = 492f,
            stallSpeedKnots = 122f,
            vRotateKnots = 152f,
            vApproachKnots = 149f,
            vMaxKnots = 545f,
            minRunwayLengthM = 2850f,
            maxRangeKm = 13650f,
            fuelBurnKgPerSecFull = 3.85f,
            pitchAuthority = 0.78f,
            rollAuthority = 0.78f,
            yawAuthority = 0.80f
        ),
        AircraftSpec(
            id = "a380_800",
            displayName = "Sovereign A380-800",
            manufacturerClass = "A380-Style Quadjet",
            category = "Super-Heavy Double Deck",
            description = "Colossal double-deck four-engine flagship with massive wingspan, stately banking feel, and upper-deck luxury suite.",
            fuselageLength = 72.7f,
            fuselageRadius = 3.7f,
            doubleDeck = true,
            wingspan = 79.75f,
            wingRootChord = 15.8f,
            wingTipChord = 3.1f,
            wingSweepDeg = 33.5f,
            wingDihedralDeg = 5.6f,
            wingZOffset = 3.0f,
            wingletStyle = WingletStyle.DOUBLE_FENCE,
            tailHeight = 24.1f,
            tailSpan = 30.4f,
            engineCount = 4,
            engineRadius = 1.75f,
            engineLength = 5.6f,
            enginePositionsX = listOf(-24.8f, -13.6f, 13.6f, 24.8f),
            enginePositionsZ = listOf(4.6f, -2.8f, -2.8f, 4.6f),
            engineDropY = 2.0f,
            gearHeight = 4.35f,
            noseGearZ = -26.5f,
            mainGearZ = 4.2f,
            mainGearTrackX = 7.4f,
            passengerCapacity = 525,
            cabinClasses = "First Suites • Upper Business • Economy",
            stickType = ControlStickType.SIDESTICK,
            emptyMassKg = 276800f,
            maxFuelKg = 253000f,
            maxThrustN = 1280000f,
            wingAreaM2 = 845f,
            cruiseSpeedKnots = 490f,
            stallSpeedKnots = 120f,
            vRotateKnots = 155f,
            vApproachKnots = 148f,
            vMaxKnots = 535f,
            minRunwayLengthM = 3000f,
            maxRangeKm = 15200f,
            fuelBurnKgPerSecFull = 5.10f,
            pitchAuthority = 0.68f,
            rollAuthority = 0.65f,
            yawAuthority = 0.72f
        )
    )

    val airports: List<AirportSpec> = listOf(
        AirportSpec(
            code = "DEL", name = "Delhi Capital Intl", city = "New Delhi", country = "India",
            lat = 28.5562, lon = 77.1000, elevationM = 237f, runwayId = "29R",
            runwayHeadingDeg = 285f, runwayLengthM = 3800f, runwayWidthM = 60f,
            biome = AirportBiome.URBAN_PLAINS, terminalAccentHex = 0xFF0EA5E9,
            defaultWeather = WeatherPreset.CLEAR, hasOceanCoast = false, hasMountains = true,
            mountainDirX = 0.35f, mountainDirZ = -0.9f
        ),
        AirportSpec(
            code = "BOM", name = "Mumbai Coastal Intl", city = "Mumbai", country = "India",
            lat = 19.0896, lon = 72.8656, elevationM = 11f, runwayId = "27",
            runwayHeadingDeg = 270f, runwayLengthM = 3445f, runwayWidthM = 60f,
            biome = AirportBiome.COASTAL_HUMID, terminalAccentHex = 0xFFF59E0B,
            defaultWeather = WeatherPreset.PARTLY_CLOUDY, hasOceanCoast = true, hasMountains = true,
            mountainDirX = 0.85f, mountainDirZ = -0.3f
        ),
        AirportSpec(
            code = "LKO", name = "Lucknow Heritage Intl", city = "Lucknow", country = "India",
            lat = 26.7606, lon = 80.8893, elevationM = 123f, runwayId = "27",
            runwayHeadingDeg = 270f, runwayLengthM = 2744f, runwayWidthM = 45f,
            biome = AirportBiome.URBAN_PLAINS, terminalAccentHex = 0xFF10B981,
            defaultWeather = WeatherPreset.CLEAR, hasOceanCoast = false, hasMountains = false,
            mountainDirX = 0f, mountainDirZ = -1f
        ),
        AirportSpec(
            code = "BLR", name = "Bengaluru Garden Intl", city = "Bengaluru", country = "India",
            lat = 13.1986, lon = 77.7066, elevationM = 915f, runwayId = "27L",
            runwayHeadingDeg = 270f, runwayLengthM = 4000f, runwayWidthM = 60f,
            biome = AirportBiome.TEMPERATE_GREEN, terminalAccentHex = 0xFF22C55E,
            defaultWeather = WeatherPreset.PARTLY_CLOUDY, hasOceanCoast = false, hasMountains = true,
            mountainDirX = -0.7f, mountainDirZ = -0.6f
        ),
        AirportSpec(
            code = "DXB", name = "Dubai Oasis Intl", city = "Dubai", country = "UAE",
            lat = 25.2532, lon = 55.3657, elevationM = 19f, runwayId = "30L",
            runwayHeadingDeg = 300f, runwayLengthM = 4000f, runwayWidthM = 60f,
            biome = AirportBiome.DESERT_ARID, terminalAccentHex = 0xFF38BDF8,
            defaultWeather = WeatherPreset.DUSTY_DESERT, hasOceanCoast = true, hasMountains = false,
            mountainDirX = 1f, mountainDirZ = 0f
        ),
        AirportSpec(
            code = "LHR", name = "London West Intl", city = "London", country = "UK",
            lat = 51.4700, lon = -0.4543, elevationM = 25f, runwayId = "27L",
            runwayHeadingDeg = 270f, runwayLengthM = 3902f, runwayWidthM = 50f,
            biome = AirportBiome.TEMPERATE_GREEN, terminalAccentHex = 0xFFEF4444,
            defaultWeather = WeatherPreset.OVERCAST, hasOceanCoast = false, hasMountains = false,
            mountainDirX = 0f, mountainDirZ = 1f
        ),
        AirportSpec(
            code = "SIN", name = "Changi Harbor Intl", city = "Singapore", country = "Singapore",
            lat = 1.3644, lon = 103.9915, elevationM = 7f, runwayId = "20R",
            runwayHeadingDeg = 200f, runwayLengthM = 4000f, runwayWidthM = 60f,
            biome = AirportBiome.TROPICAL_ISLAND, terminalAccentHex = 0xFF14B8A6,
            defaultWeather = WeatherPreset.LIGHT_RAIN, hasOceanCoast = true, hasMountains = false,
            mountainDirX = -1f, mountainDirZ = 0f
        ),
        AirportSpec(
            code = "JFK", name = "New York Bay Intl", city = "New York", country = "USA",
            lat = 40.6413, lon = -73.7781, elevationM = 4f, runwayId = "31L",
            runwayHeadingDeg = 310f, runwayLengthM = 4423f, runwayWidthM = 60f,
            biome = AirportBiome.COASTAL_HUMID, terminalAccentHex = 0xFF6366F1,
            defaultWeather = WeatherPreset.CLEAR, hasOceanCoast = true, hasMountains = false,
            mountainDirX = 0f, mountainDirZ = -1f
        ),
        AirportSpec(
            code = "HND", name = "Haneda Bay Intl", city = "Tokyo", country = "Japan",
            lat = 35.5494, lon = 139.7798, elevationM = 6f, runwayId = "34R",
            runwayHeadingDeg = 340f, runwayLengthM = 3360f, runwayWidthM = 60f,
            biome = AirportBiome.COASTAL_HUMID, terminalAccentHex = 0xFFEC4899,
            defaultWeather = WeatherPreset.PARTLY_CLOUDY, hasOceanCoast = true, hasMountains = true,
            mountainDirX = -0.8f, mountainDirZ = -0.55f
        ),
        AirportSpec(
            code = "CDG", name = "Paris North Intl", city = "Paris", country = "France",
            lat = 49.0097, lon = 2.5479, elevationM = 119f, runwayId = "27L",
            runwayHeadingDeg = 270f, runwayLengthM = 4200f, runwayWidthM = 50f,
            biome = AirportBiome.TEMPERATE_GREEN, terminalAccentHex = 0xFF60A5FA,
            defaultWeather = WeatherPreset.FOG, hasOceanCoast = false, hasMountains = false,
            mountainDirX = 0.5f, mountainDirZ = 0.5f
        )
    )

    fun aircraftById(id: String): AircraftSpec =
        aircraftFleet.firstOrNull { it.id == id } ?: aircraftFleet.first()

    fun liveryById(id: String): LiverySpec =
        liveries.firstOrNull { it.id == id } ?: liveries.first()

    fun airportByCode(code: String): AirportSpec =
        airports.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: airports.first()

    fun validateRoute(depCode: String, arrCode: String, aircraft: AircraftSpec): RouteValidationResult {
        val dep = airports.firstOrNull { it.code == depCode }
            ?: return RouteValidationResult(false, 0f, 0f, 0, 0f, "Departure airport not found.")
        val arr = airports.firstOrNull { it.code == arrCode }
            ?: return RouteValidationResult(false, 0f, 0f, 0, 0f, "Destination airport not found.")
        if (dep.code == arr.code) {
            return RouteValidationResult(false, 0f, 0f, 0, 0f, "Departure and destination must differ.")
        }
        val realKm = MathUtil.haversineKm(dep.lat, dep.lon, arr.lat, arr.lon).toFloat()
        val bearing = MathUtil.bearingDeg(dep.lat, dep.lon, arr.lat, arr.lon)
        // Compress world distance into an enjoyable 2–5 minute game flight corridor (approx 6–14 km in 3D space)
        val gameDistM = (5800f + (realKm / 12000f).coerceIn(0f, 1f) * 8200f)
        val avgCruiseMps = aircraft.cruiseSpeedKnots * 0.48f
        val estMin = (gameDistM / avgCruiseMps / 60f).roundToInt().coerceAtLeast(2)

        if (arr.runwayLengthM < aircraft.minRunwayLengthM) {
            return RouteValidationResult(
                valid = false,
                distanceKm = realKm,
                gameDistanceMeters = gameDistM,
                estimatedMinutes = estMin,
                bearingDeg = bearing,
                message = "${aircraft.displayName} needs ${aircraft.minRunwayLengthM.toInt()}m runway; ${arr.code} has ${arr.runwayLengthM.toInt()}m."
            )
        }
        val rangeWarning = if (realKm > aircraft.maxRangeKm) {
            "Exceeds typical real-world range — extra fuel bonus active in game mode."
        } else null
        return RouteValidationResult(
            valid = true,
            distanceKm = realKm,
            gameDistanceMeters = gameDistM,
            estimatedMinutes = estMin,
            bearingDeg = bearing,
            message = "Route validated (${realKm.toInt()} km approx • game flight ~${estMin} min).",
            warning = rangeWarning
        )
    }
}
