package com.example.sim

import com.example.core.*

/**
 * Explicit aircraft state machine with validated transitions and human-readable blocking messages.
 */
object AircraftStateMachine {

    fun canStartEngines(state: AircraftState, condition: AircraftCondition): Pair<Boolean, String?> {
        if (condition.groundedForMaintenance || state.phase == AircraftPhase.MAINTENANCE) {
            return false to "Aircraft requires hangar maintenance/inspection before starting engines."
        }
        if (state.fuelKg < 120f) {
            return false to "Insufficient fuel — refuel at gate or hangar first."
        }
        return true to null
    }

    fun canTaxi(state: AircraftState, controls: FlightControlsState, condition: AircraftCondition): Pair<Boolean, String?> {
        if (condition.groundedForMaintenance || state.phase == AircraftPhase.MAINTENANCE) {
            return false to "Aircraft is grounded for maintenance."
        }
        if (!controls.enginesRunning || state.engineRpm < 0.25f) {
            return false to "Start engines first before releasing parking brake to taxi."
        }
        if (controls.parkingBrake) {
            return false to "Release parking brake (P-BRK) to taxi."
        }
        return true to null
    }

    fun updatePhase(
        current: AircraftState,
        controls: FlightControlsState,
        world: WorldState,
        spec: AircraftSpec,
        condition: AircraftCondition
    ): AircraftPhase {
        if (condition.groundedForMaintenance && current.onGround && current.airspeedMps < 2f) {
            return AircraftPhase.MAINTENANCE
        }
        val speedKt = current.airspeedMps * MathUtil.MPS_TO_KNOTS
        val aglFt = current.altitudeAglM * MathUtil.METERS_TO_FEET
        val vsFpm = current.verticalSpeedMps * MathUtil.MPS_TO_FPM

        return when {
            current.onGround -> when {
                !controls.enginesRunning && current.engineRpm < 0.08f -> {
                    when {
                        world.atArrAirport && world.flightElapsedSec > 25f -> AircraftPhase.SHUTDOWN
                        current.boardingProgress > 0.05f && current.boardingProgress < 1f -> AircraftPhase.PREFLIGHT
                        else -> AircraftPhase.PARKED
                    }
                }
                controls.enginesRunning && current.engineRpm < 0.50f && speedKt < 2f -> AircraftPhase.ENGINE_STARTING
                speedKt >= 42f && controls.throttleTarget > 0.55f && !controls.reverseThrust && current.phase != AircraftPhase.ROLLOUT -> AircraftPhase.TAKEOFF_ROLL
                speedKt >= 18f && (current.phase == AircraftPhase.LANDING || current.phase == AircraftPhase.ROLLOUT) -> AircraftPhase.ROLLOUT
                speedKt >= 2.5f && world.atArrAirport && world.flightElapsedSec > 25f -> AircraftPhase.TAXI_TO_GATE
                speedKt >= 2.0f -> AircraftPhase.TAXI
                world.atArrAirport && world.flightElapsedSec > 25f && controls.parkingBrake -> AircraftPhase.SHUTDOWN
                controls.parkingBrake -> AircraftPhase.PREFLIGHT
                else -> AircraftPhase.TAXI
            }
            else -> when {
                aglFt < 120f && vsFpm < -80f && world.flightElapsedSec > 20f -> AircraftPhase.LANDING
                aglFt < 1800f && vsFpm < -120f && world.distanceToDestM < 4200f -> AircraftPhase.APPROACH
                vsFpm < -320f && aglFt >= 120f -> AircraftPhase.DESCENT
                vsFpm > 280f -> AircraftPhase.CLIMB
                else -> AircraftPhase.CRUISE
            }
        }
    }
}
