package com.example.data

import com.example.core.MissionSpec
import com.example.core.TimeOfDayPreset
import com.example.core.WeatherPreset

object GameCatalog {

    val missions: List<MissionSpec> = listOf(
        MissionSpec(
            id = "m_first_hop",
            title = "First Dawn Hop",
            subtitle = "Depart Delhi gate, board passengers, take off cleanly & fly toward Mumbai.",
            category = "Beginner",
            depCode = "DEL",
            arrCode = "BOM",
            recommendedAircraftId = "a320neo",
            weather = WeatherPreset.CLEAR,
            timeOfDay = TimeOfDayPreset.MORNING,
            rewardXp = 350,
            rewardCoins = 800,
            minPassengers = 95
        ),
        MissionSpec(
            id = "m_heritage_short",
            title = "Ganga Corridor Shuttle",
            subtitle = "Short domestic passenger run ideal for practising smooth flare & rollout.",
            category = "Short Route",
            depCode = "DEL",
            arrCode = "LKO",
            recommendedAircraftId = "b737max",
            weather = WeatherPreset.PARTLY_CLOUDY,
            timeOfDay = TimeOfDayPreset.AFTERNOON,
            rewardXp = 420,
            rewardCoins = 950,
            minPassengers = 110
        ),
        MissionSpec(
            id = "m_garden_approach",
            title = "Monsoon Coast to Garden",
            subtitle = "Depart humid coastal runway into Bengaluru hills with light rain.",
            category = "Weather",
            depCode = "BOM",
            arrCode = "BLR",
            recommendedAircraftId = "a320neo",
            weather = WeatherPreset.LIGHT_RAIN,
            timeOfDay = TimeOfDayPreset.AFTERNOON,
            rewardXp = 600,
            rewardCoins = 1400,
            minPassengers = 135
        ),
        MissionSpec(
            id = "m_desert_gold",
            title = "Golden Hour Desert Express",
            subtitle = "Wide-body departure over arid dunes into coastal sunset haze.",
            category = "Wide-Body",
            depCode = "DXB",
            arrCode = "BOM",
            recommendedAircraftId = "b787_9",
            weather = WeatherPreset.DUSTY_DESERT,
            timeOfDay = TimeOfDayPreset.SUNSET,
            rewardXp = 780,
            rewardCoins = 1850,
            minPassengers = 210
        ),
        MissionSpec(
            id = "m_night_london",
            title = "Thames Night Arrival",
            subtitle = "Fly the night skies into London West with full runway & apron illumination.",
            category = "Night Flight",
            depCode = "CDG",
            arrCode = "LHR",
            recommendedAircraftId = "a350_900",
            weather = WeatherPreset.OVERCAST,
            timeOfDay = TimeOfDayPreset.NIGHT,
            rewardXp = 920,
            rewardCoins = 2200,
            minPassengers = 240
        ),
        MissionSpec(
            id = "m_super_heavy_hub",
            title = "Sovereign Hub Flagship",
            subtitle = "Command the four-engine double-deck super-heavy out of Changi Harbor.",
            category = "Super-Heavy",
            depCode = "SIN",
            arrCode = "HND",
            recommendedAircraftId = "a380_800",
            weather = WeatherPreset.PARTLY_CLOUDY,
            timeOfDay = TimeOfDayPreset.SUNRISE,
            rewardXp = 1250,
            rewardCoins = 3100,
            minPassengers = 380
        ),
        MissionSpec(
            id = "m_emg_storm_divert",
            title = "Storm Diversion Challenge",
            subtitle = "Fictional game scenario: strong crosswinds and lightning approaching JFK Bay.",
            category = "Scenario",
            depCode = "JFK",
            arrCode = "LHR",
            recommendedAircraftId = "b777_300er",
            weather = WeatherPreset.THUNDERSTORM,
            timeOfDay = TimeOfDayPreset.SUNSET,
            rewardXp = 1400,
            rewardCoins = 3400,
            minPassengers = 260,
            emergencyNote = "Fictional Weather Scenario: Maintain flaps 2 on approach, monitor windshear caution, and land gently."
        ),
        MissionSpec(
            id = "m_emg_fog_landing",
            title = "Low Visibility Advisory",
            subtitle = "Fictional game scenario: dense fog blankets Paris North. Rely on PFD & ND guidance.",
            category = "Scenario",
            depCode = "LHR",
            arrCode = "CDG",
            recommendedAircraftId = "a320neo",
            weather = WeatherPreset.FOG,
            timeOfDay = TimeOfDayPreset.MORNING,
            rewardXp = 1100,
            rewardCoins = 2600,
            minPassengers = 120,
            emergencyNote = "Fictional Visibility Scenario: Keep heading aligned to destination diamond and watch AGL radar altitude."
        ),
        MissionSpec(
            id = "m_emg_low_fuel",
            title = "Reserve Fuel Crossing",
            subtitle = "Fictional game scenario: start with reduced reserve fuel and manage throttle efficiently.",
            category = "Scenario",
            depCode = "DXB",
            arrCode = "DEL",
            recommendedAircraftId = "b787_9",
            weather = WeatherPreset.CLEAR,
            timeOfDay = TimeOfDayPreset.NIGHT,
            rewardXp = 1150,
            rewardCoins = 2750,
            minPassengers = 180,
            emergencyNote = "Fictional Fuel Scenario: Keep cruise throttle around 65–72% to arrive with healthy fuel reserve."
        )
    )

    val achievementLabels: Map<String, String> = mapOf(
        "first_takeoff" to "Airborne Aviator — Completed your first takeoff",
        "butter_landing" to "Butter Touchdown — Landed softer than -180 FPM",
        "night_owl" to "Night Captain — Completed a night arrival",
        "storm_rider" to "Storm Navigator — Completed a rain or storm mission",
        "explorer" to "Ramp Explorer — Walked on foot & boarded the airliner",
        "heavy_captain" to "Heavy Captain — Flew a wide-body or super-heavy jet"
    )
}
