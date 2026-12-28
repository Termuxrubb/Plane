package com.example.sim

import com.example.core.*
import kotlin.math.abs

/**
 * Condition-based warning & alert generator + fictional game ATC communications (English & Hindi).
 * Alerts strictly derive from actual aircraft simulation state — never arbitrary timers.
 */
class WarningAndAtcSystem {

    private var nextAtcId = 1L
    private var lastPhaseAnnounced: AircraftPhase? = null
    private val historyMap = LinkedHashMap<String, WarningAlert>()
    private val acknowledgedIds = mutableSetOf<String>()

    fun reset() {
        lastPhaseAnnounced = null
        historyMap.clear()
        acknowledgedIds.clear()
    }

    fun acknowledge(alertId: String) {
        acknowledgedIds.add(alertId)
        historyMap[alertId]?.let { historyMap[alertId] = it.copy(acknowledged = true) }
    }

    fun evaluateWarnings(
        ac: AircraftState,
        ctrl: FlightControlsState,
        world: WorldState,
        spec: AircraftSpec,
        condition: AircraftCondition,
        apDisconnected: Boolean
    ): Pair<List<WarningAlert>, List<WarningAlert>> {
        val active = mutableListOf<WarningAlert>()
        val speedKt = ac.airspeedMps * MathUtil.MPS_TO_KNOTS
        val aglFt = ac.altitudeAglM * MathUtil.METERS_TO_FEET
        val vsFpm = ac.verticalSpeedMps * MathUtil.MPS_TO_FPM
        val stallKt = spec.stallSpeedKnots * (1f - ac.flapDeploy * 0.22f)
        val bankDeg = abs(ac.roll * MathUtil.RAD_TO_DEG)

        fun push(id: String, code: String, title: String, severity: AlertSeverity) {
            val alert = WarningAlert(
                id = id,
                code = code,
                title = title,
                severity = severity,
                acknowledged = acknowledgedIds.contains(id),
                active = true,
                timestampSec = world.elapsedSec
            )
            active.add(alert)
            historyMap[id] = alert
        }

        if (!ac.onGround && speedKt < stallKt * 1.08f && speedKt > 25f) {
            push("stall", "STALL", "Stall warning — pitch down & add thrust", AlertSeverity.CRITICAL)
        } else acknowledgedIds.remove("stall")

        if (speedKt > spec.vMaxKnots * 0.96f) {
            push("overspeed", "OVSPD", "Overspeed — reduce throttle or deploy spoilers", AlertSeverity.CRITICAL)
        } else acknowledgedIds.remove("overspeed")

        if (!ac.onGround && aglFt < 350f && vsFpm < -850f) {
            push("sink_rate", "PULL UP", "High sink rate near ground — flare now", AlertSeverity.CRITICAL)
        } else acknowledgedIds.remove("sink_rate")

        if (!ac.onGround && aglFt < 650f && ac.gearDeploy < 0.7f && vsFpm < -120f) {
            push("gear_cfg", "GEAR", "Too low — extend landing gear", AlertSeverity.CRITICAL)
        } else acknowledgedIds.remove("gear_cfg")

        if (ac.fuelKg / spec.maxFuelKg < 0.14f) {
            push("low_fuel", "FUEL", "Low fuel reserve — consider nearest airport", AlertSeverity.CAUTION)
        } else acknowledgedIds.remove("low_fuel")

        if (!ac.onGround && bankDeg > 38f) {
            push("bank", "BANK", "Excessive bank angle (${bankDeg.toInt()}°)", AlertSeverity.CAUTION)
        } else acknowledgedIds.remove("bank")

        if (!ac.onGround && aglFt in 300f..1400f && world.distanceToDestM < 3200f && ctrl.flapsLevel < 1) {
            push("flap_cfg", "FLAPS", "Approach reminder — set flaps 1 or 2", AlertSeverity.CAUTION)
        } else acknowledgedIds.remove("flap_cfg")

        if (world.windSpeedMps > 12f && !ac.onGround && aglFt < 1500f) {
            push("windshear", "WSHEAR", "Strong gusty winds / windshear advisory", AlertSeverity.CAUTION)
        } else acknowledgedIds.remove("windshear")

        if (ac.engineTempC > 790f || condition.enginePct < 55f) {
            push("eng_warn", "ENG", "Engine advisory — inspect after landing", AlertSeverity.CAUTION)
        } else acknowledgedIds.remove("eng_warn")

        if (condition.groundedForMaintenance) {
            push("maint", "MAINT", "Grounded for maintenance — repair in Hangar", AlertSeverity.CRITICAL)
        }

        if (apDisconnected) {
            push("ap_disc", "AP OFF", "Autopilot disconnected — manual control active", AlertSeverity.CAUTION)
        }

        if (ac.onGround && ac.phase == AircraftPhase.TAKEOFF_ROLL && ctrl.parkingBrake) {
            push("brk_on", "P-BRK", "Parking brake engaged during thrust", AlertSeverity.CAUTION)
        }

        // Clear inactive alerts from active list while retaining latest history (max 10)
        val sortedHistory = historyMap.values.sortedByDescending { it.timestampSec }.take(10)
        return active to sortedHistory
    }

    fun checkPhaseAtc(
        phase: AircraftPhase,
        world: WorldState,
        dep: AirportSpec,
        arr: AirportSpec,
        spec: AircraftSpec
    ): AtcMessage? {
        if (phase == lastPhaseAnnounced) return null
        lastPhaseAnnounced = phase
        return when (phase) {
            AircraftPhase.ENGINE_STARTING -> make(
                "GND", "${dep.code} Ground (Game ATC)",
                "Start-up approved for ${spec.displayName}. Cleared pushback, standby for taxi to runway ${dep.runwayId}.",
                "${dep.code} ग्राउंड (गेम ATC): इंजन स्टार्ट की अनुमति है। रनवे ${dep.runwayId} के लिए टैक्सी का इंतज़ार करें।",
                world.elapsedSec
            )
            AircraftPhase.TAXI -> make(
                "GND", "${dep.code} Ground (Game ATC)",
                "Taxi via main ramp toward runway ${dep.runwayId}. Wind ${world.windSpeedMps.toInt()} m/s, simulated weather: ${world.weatherPreset.label}.",
                "रनवे ${dep.runwayId} की ओर मुख्य टैक्सीवे से आगे बढ़ें। हवा ${world.windSpeedMps.toInt()} m/s, मौसम: ${world.weatherPreset.label}।",
                world.elapsedSec
            )
            AircraftPhase.TAKEOFF_ROLL -> make(
                "TWR", "${dep.code} Tower (Game ATC)",
                "Cleared for game takeoff runway ${dep.runwayId}. Rotate at ${spec.vRotateKnots.toInt()} knots. Have a pleasant flight to ${arr.code}.",
                "रनवे ${dep.runwayId} से टेकऑफ़ की अनुमति है। ${spec.vRotateKnots.toInt()} नॉट्स पर रोटेट करें। ${arr.code} की सुखद यात्रा।",
                world.elapsedSec
            )
            AircraftPhase.CLIMB -> make(
                "DEP", "${dep.code} Departure (Game ATC)",
                "Radar contact. Climb to cruise altitude and follow the magenta bearing diamond toward ${arr.code}.",
                "रडार कॉन्टैक्ट। क्रूज़ ऊँचाई तक चढ़ें और ${arr.code} के मैजेंटा हेडिंग मार्कर का पालन करें।",
                world.elapsedSec
            )
            AircraftPhase.APPROACH -> make(
                "APP", "${arr.code} Approach (Game ATC)",
                "Welcome to ${arr.name} approach. Reduce speed to ${spec.vApproachKnots.toInt()} knots, extend flaps and landing gear.",
                "${arr.name} एप्रोच में स्वागत है। गति ${spec.vApproachKnots.toInt()} नॉट्स करें, फ्लैप्स और लैंडिंग गियर नीचे करें।",
                world.elapsedSec
            )
            AircraftPhase.ROLLOUT -> make(
                "TWR", "${arr.code} Tower (Game ATC)",
                "Touchdown confirmed. Apply wheel brakes or reverse thrust and taxi toward terminal gate.",
                "लैंडिंग सफल। व्हील ब्रेक या रिवर्स थ्रस्ट लगाएँ और टर्मिनल गेट की ओर टैक्सी करें।",
                world.elapsedSec
            )
            AircraftPhase.SHUTDOWN -> make(
                "GND", "${arr.code} Gate Ops (Game ATC)",
                "Parked safely at ${arr.code}. Passengers are cleared to deboard.",
                "${arr.code} पर सुरक्षित पार्किंग। यात्री अब उतर सकते हैं।",
                world.elapsedSec
            )
            else -> null
        }
    }

    fun customAnnouncement(channel: String, sender: String, en: String, hi: String, elapsed: Float): AtcMessage =
        make(channel, sender, en, hi, elapsed)

    private fun make(ch: String, sender: String, en: String, hi: String, t: Float) =
        AtcMessage(nextAtcId++, ch, sender, en, hi, t)
}
