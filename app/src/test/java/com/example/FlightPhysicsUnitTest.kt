package com.example

import com.example.core.*
import com.example.sim.AircraftStateMachine
import com.example.sim.FlightPhysicsEngine
import org.junit.Assert.*
import org.junit.Test

class FlightPhysicsUnitTest {

    @Test
    fun routeValidation_checksRunwayLengthAndDifferentAirports() {
        val a380 = GameCatalogData.aircraftById("a380_800")
        val a320 = GameCatalogData.aircraftById("a320neo")

        val same = GameCatalogData.validateRoute("DEL", "DEL", a320)
        assertFalse(same.valid)

        // LKO has 2744m runway; A380 requires 3000m in simplified game rules
        val tooShort = GameCatalogData.validateRoute("DEL", "LKO", a380)
        assertFalse(tooShort.valid)

        val valid = GameCatalogData.validateRoute("DEL", "BOM", a380)
        assertTrue(valid.valid)
        assertTrue(valid.distanceKm > 500f)
    }

    @Test
    fun stateMachine_blocksTaxiWithParkingBrakeOrMaintenance() {
        val state = AircraftState(engineRpm = 0.4f, fuelKg = 5000f)
        val ctrlBrake = FlightControlsState(enginesRunning = true, parkingBrake = true)
        val (okBrake, reasonBrake) = AircraftStateMachine.canTaxi(state, ctrlBrake, AircraftCondition())
        assertFalse(okBrake)
        assertNotNull(reasonBrake)

        val maintCond = AircraftCondition(airframePct = 20f, needsInspection = true)
        val (okMaint, _) = AircraftStateMachine.canStartEngines(state, maintCond)
        assertFalse(okMaint)

        val ctrlReady = FlightControlsState(enginesRunning = true, parkingBrake = false)
        val (okGo, _) = AircraftStateMachine.canTaxi(state, ctrlReady, AircraftCondition())
        assertTrue(okGo)
    }

    @Test
    fun flightPhysics_acceleratesSmoothlyWithoutNaN() {
        val spec = GameCatalogData.aircraftById("a320neo")
        var ac = AircraftState(
            aircraftId = spec.id,
            pos = Vec3(0f, spec.gearHeight, 500f),
            onGround = true,
            fuelKg = 10000f,
            engineRpm = 0.9f
        )
        var ctrl = FlightControlsState(
            enginesRunning = true,
            parkingBrake = false,
            throttleTarget = 1.0f,
            flapsLevel = 1
        )
        val world = WorldState()
        val cond = AircraftCondition()

        repeat(300) {
            val res = FlightPhysicsEngine.step(ac, ctrl, world, spec, cond)
            ac = res.aircraft
            ctrl = res.controls
            assertTrue(ac.pos.isFinite())
            assertTrue(ac.airspeedMps.isFinite())
        }
        assertTrue("Expected aircraft to accelerate during takeoff roll", ac.airspeedMps > 20f)
    }

    @Test
    fun proceduralTerrain_flattensAirportsAndHasNoChunkSeams() {
        val dep = GameCatalogData.airportByCode("DEL")
        val dest = Vec3(0f, 0f, -8500f)

        val hDep = ProceduralTerrain.heightAt(0f, 0f, dep, dest)
        val hDest = ProceduralTerrain.heightAt(dest.x, dest.z, dep, dest)
        assertTrue(hDep in -2f..0f)
        assertTrue(hDest in -2f..0f)

        // Check continuity across chunk edge x = CHUNK_SIZE
        val edge = ProceduralTerrain.CHUNK_SIZE
        val hLeft = ProceduralTerrain.heightAt(edge - 0.1f, 3400f, dep, dest)
        val hRight = ProceduralTerrain.heightAt(edge + 0.1f, 3400f, dep, dest)
        assertTrue(hLeft.isFinite() && hRight.isFinite())
        assertTrue("Expected continuous height across chunk seam", kotlin.math.abs(hLeft - hRight) < 1.5f)
    }
}
