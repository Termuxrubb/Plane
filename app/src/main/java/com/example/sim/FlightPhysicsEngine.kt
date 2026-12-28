package com.example.sim

import com.example.core.*
import kotlin.math.*

/**
 * Fixed-timestep entertainment-simulation flight physics engine.
 * Balanced for responsive, enjoyable mobile & desktop flying while honoring
 * thrust, lift, flaps, stall, drag, wind, ground contact, landing gear compression,
 * wheel/parking brakes, reverse thrust, and clearly-indicated game autopilot.
 */
object FlightPhysicsEngine {

    const val FIXED_DT = 1f / 60f
    private const val GRAVITY = 9.81f

    data class StepResult(
        val aircraft: AircraftState,
        val controls: FlightControlsState,
        val touchedDown: Boolean,
        val touchdownFpm: Float,
        val autopilotJustDisconnected: Boolean
    )

    fun step(
        ac: AircraftState,
        ctrl: FlightControlsState,
        world: WorldState,
        spec: AircraftSpec,
        condition: AircraftCondition,
        dt: Float = FIXED_DT
    ): StepResult {
        val safeDt = MathUtil.clampFinite(dt, 0.001f, 0.05f, FIXED_DT)

        var newCtrl = ctrl
        var apDisconnected = false

        // Autopilot disconnect if pilot applies strong manual stick input
        if (ctrl.autopilotEnabled && (abs(ctrl.pitchInput) > 0.42f || abs(ctrl.rollInput) > 0.42f)) {
            newCtrl = ctrl.copy(autopilotEnabled = false)
            apDisconnected = true
        }

        // Engine RPM spool dynamics
        val targetRpm = if (newCtrl.enginesRunning && ac.fuelKg > 1f && !condition.groundedForMaintenance) {
            MathUtil.clampFinite(0.24f + newCtrl.throttleTarget * 0.76f, 0f, 1f, 0.24f)
        } else 0f
        val rpmRate = if (targetRpm > ac.engineRpm) 0.38f else 0.46f
        val engineRpm = MathUtil.lerp(ac.engineRpm, targetRpm, (safeDt * rpmRate * 2.5f).coerceIn(0f, 1f))
        val targetTemp = if (newCtrl.enginesRunning) 320f + engineRpm * 490f else 28f
        val engineTemp = MathUtil.lerp(ac.engineTempC, targetTemp, safeDt * 0.8f)

        // Fuel consumption (scaled gently for enjoyable 2–6 minute game flights)
        val fuelBurn = if (newCtrl.enginesRunning) {
            spec.fuelBurnKgPerSecFull * (0.18f + newCtrl.throttleTarget * 0.82f) * 3.8f * safeDt
        } else 0f
        val fuelKg = (ac.fuelKg - fuelBurn).coerceAtLeast(0f)
        if (fuelKg <= 0.1f && newCtrl.enginesRunning) {
            newCtrl = newCtrl.copy(enginesRunning = false, throttleTarget = 0f, autopilotEnabled = false)
        }

        // Actuated surfaces (smooth travel)
        val gearTarget = if (newCtrl.gearDown || ac.onGround) 1f else 0f
        val gearDeploy = MathUtil.lerp(ac.gearDeploy, gearTarget, safeDt * 1.4f)
        val flapTarget = newCtrl.flapsLevel / 3f
        val flapDeploy = MathUtil.lerp(ac.flapDeploy, flapTarget, safeDt * 1.8f)
        val spoilerTarget = if (newCtrl.spoilersArmed && (ac.onGround && ac.airspeedMps > 20f || !ac.onGround && newCtrl.throttleTarget < 0.25f)) 1f else 0f
        val spoilerDeploy = MathUtil.lerp(ac.spoilerDeploy, spoilerTarget, safeDt * 3.5f)
        val fanSpin = MathUtil.wrapAngleRad(ac.fanSpinRad + engineRpm * safeDt * 42f)

        // Compute effective stick inputs (Autopilot vs Manual)
        var effPitchIn = MathUtil.clampFinite(newCtrl.pitchInput + newCtrl.trimPitch, -1f, 1f, 0f)
        var effRollIn = MathUtil.clampFinite(newCtrl.rollInput, -1f, 1f, 0f)
        var effYawIn = MathUtil.clampFinite(newCtrl.yawInput, -1f, 1f, 0f)
        var effThrottle = newCtrl.throttleTarget

        if (newCtrl.autopilotEnabled && !ac.onGround) {
            val altFt = ac.pos.y * MathUtil.METERS_TO_FEET
            val altErrFt = newCtrl.apAltitudeFt - altFt
            val targetPitch = MathUtil.clampFinite(altErrFt * 0.00055f, -0.18f, 0.20f, 0f)
            effPitchIn = MathUtil.clampFinite((targetPitch - ac.pitch) * 3.8f, -0.8f, 0.8f, 0f)

            val curHdgDeg = MathUtil.headingRadToCompassDeg(ac.yaw)
            var hdgErr = newCtrl.apHeadingDeg - curHdgDeg
            while (hdgErr > 180f) hdgErr -= 360f
            while (hdgErr < -180f) hdgErr += 360f
            val targetRoll = MathUtil.clampFinite(hdgErr * 0.015f, -0.44f, 0.44f, 0f)
            effRollIn = MathUtil.clampFinite((targetRoll - ac.roll) * 2.8f, -0.85f, 0.85f, 0f)

            val curKt = ac.airspeedMps * MathUtil.MPS_TO_KNOTS
            val spdErr = newCtrl.apSpeedKnots - curKt
            effThrottle = MathUtil.clampFinite(newCtrl.throttleTarget + spdErr * 0.0025f, 0.15f, 0.96f, 0.5f)
            newCtrl = newCtrl.copy(throttleTarget = effThrottle)
        }

        val speedKt = ac.airspeedMps * MathUtil.MPS_TO_KNOTS
        val stallKt = spec.stallSpeedKnots * (1f - flapDeploy * 0.22f)
        val totalMass = spec.emptyMassKg + fuelKg + ac.passengersBoarded * 82f

        // Compute rotational dynamics
        var yaw = ac.yaw
        var pitch = ac.pitch
        var roll = ac.roll
        var angVelP = ac.angVelPitch
        var angVelR = ac.angVelRoll
        var angVelY = ac.angVelYaw

        if (ac.onGround) {
            // Smooth nosewheel steering + rudder steering on ground
            val steerScale = (ac.airspeedMps / 22f).coerceIn(0f, 1f)
            val groundTurnRate = -(effYawIn + effRollIn * 0.55f) * 0.48f * steerScale
            yaw = MathUtil.wrapAngleRad(yaw + groundTurnRate * safeDt)
            roll = MathUtil.lerp(roll, 0f, safeDt * 6.0f)
            // Allow rotation above Vr when pulling back
            val canRotate = speedKt > spec.vRotateKnots * 0.72f && effPitchIn > 0.05f
            val targetGroundPitch = if (canRotate) (effPitchIn * 0.24f).coerceIn(0f, 0.24f) else 0f
            pitch = MathUtil.lerp(pitch, targetGroundPitch, safeDt * 2.6f)
            angVelP = 0f; angVelR = 0f; angVelY = 0f
        } else {
            // Smooth banking, pitching, coordinated turn
            val speedAuth = (speedKt / spec.vApproachKnots).coerceIn(0.32f, 1.35f)
            val targetAngP = effPitchIn * 0.62f * spec.pitchAuthority * speedAuth
            val targetAngR = -effRollIn * 0.92f * spec.rollAuthority * speedAuth
            val coordTurn = -sin(roll) * 0.34f * (120f / speedKt.coerceAtLeast(80f)).coerceIn(0.45f, 1.4f)
            val targetAngY = -effYawIn * 0.36f * spec.yawAuthority + coordTurn

            angVelP = MathUtil.lerp(angVelP, targetAngP, safeDt * 4.5f)
            angVelR = MathUtil.lerp(angVelR, targetAngR, safeDt * 5.0f)
            angVelY = MathUtil.lerp(angVelY, targetAngY, safeDt * 3.8f)

            // Gentle self-leveling stability damping when stick is neutral
            if (abs(effRollIn) < 0.04f && !newCtrl.autopilotEnabled) {
                angVelR -= roll * 0.22f * safeDt
            }
            if (abs(effPitchIn) < 0.04f && !newCtrl.autopilotEnabled) {
                angVelP -= pitch * 0.14f * safeDt
            }

            pitch = MathUtil.clampFinite(pitch + angVelP * safeDt, -0.72f, 0.68f, 0f)
            roll = MathUtil.clampFinite(roll + angVelR * safeDt, -1.05f, 1.05f, 0f)
            yaw = MathUtil.wrapAngleRad(yaw + angVelY * safeDt)
        }

        // Forward vector & aerodynamic forces
        val forward = MathUtil.forwardFromEuler(yaw, pitch)
        val fwdHoriz = Vec3(-sin(yaw), 0f, -cos(yaw)).normalized()
        var vel = ac.vel.sanitized()
        val airspeed = maxOf(0f, vel.dot(forward))

        // Weather wind vector (gently scaled for fun gameplay)
        val windVec = Vec3(
            cos(world.windDirRad) * world.windSpeedMps * 0.45f,
            0f,
            sin(world.windDirRad) * world.windSpeedMps * 0.45f
        )

        // Thrust force (supports reverse thrust on ground)
        val revSign = if (newCtrl.reverseThrust && ac.onGround) -0.45f else 1f
        val thrustMag = if (newCtrl.enginesRunning) {
            spec.maxThrustN * (engineRpm * engineRpm * 0.92f + 0.08f * engineRpm) * revSign * (if (newCtrl.reverseThrust && ac.onGround) maxOf(0.55f, effThrottle) else maxOf(0.06f, effThrottle))
        } else 0f
        // Boost taxi torque gently when braking released so heavy jets don't feel sluggish
        val gameThrustBoost = if (ac.onGround && !newCtrl.reverseThrust && effThrottle > 0.05f) 1.55f else 1.25f
        val accelThrust = (thrustMag * gameThrustBoost) / totalMass

        var speedScalar = if (ac.onGround) {
            vel.dot(fwdHoriz)
        } else {
            vel.length()
        }
        val dragCoef = 0.00018f + flapDeploy * 0.00020f + gearDeploy * 0.00010f + spoilerDeploy * 0.00048f
        val dragDecel = dragCoef * speedScalar * abs(speedScalar)

        if (ac.onGround) {
            // Wheel rolling resistance + wheel brake + parking brake
            var brakeDecel = 0.35f
            if (newCtrl.parkingBrake && ac.airspeedMps < 12f) brakeDecel = 14.0f
            else if (newCtrl.parkingBrake) brakeDecel = 7.5f
            if (newCtrl.wheelBrake) brakeDecel += 8.8f
            if (newCtrl.reverseThrust && ac.airspeedMps > 5f) brakeDecel += 5.2f

            val netAccel = accelThrust - dragDecel - (if (speedScalar > 0.05f) brakeDecel else if (speedScalar < -0.05f) -brakeDecel else 0f)
            speedScalar += netAccel * safeDt
            if (newCtrl.parkingBrake && abs(speedScalar) < 0.8f && effThrottle < 0.3f) speedScalar = 0f
            if (abs(speedScalar) < 0.15f && effThrottle < 0.04f && !newCtrl.reverseThrust) speedScalar = 0f
            // Limit reverse taxi speed cleanly
            speedScalar = speedScalar.coerceIn(-12f, spec.vMaxKnots * MathUtil.KNOTS_TO_MPS)

            // Lift check to lift off smoothly at Vrotate
            val liftRatio = ((speedScalar * MathUtil.MPS_TO_KNOTS) / (spec.vRotateKnots * 0.90f))
            val shouldLiftOff = liftRatio >= 0.98f && pitch > 0.055f && !newCtrl.reverseThrust
            vel = if (shouldLiftOff) {
                val vy = maxOf(2.4f, sin(pitch) * speedScalar * 0.85f)
                fwdHoriz * (speedScalar * 0.98f) + Vec3(0f, vy, 0f)
            } else {
                fwdHoriz * speedScalar
            }
        } else {
            // Airborne flight model: crisp flight vectoring + authentic lift/stall/climb energy
            val nextSpeed = (speedScalar + (accelThrust - dragDecel - sin(pitch) * GRAVITY * 0.42f) * safeDt)
                .coerceIn(18f, spec.vMaxKnots * MathUtil.KNOTS_TO_MPS * 1.05f)
            val stallFactor = if (nextSpeed * MathUtil.MPS_TO_KNOTS < stallKt) {
                ((stallKt - nextSpeed * MathUtil.MPS_TO_KNOTS) / stallKt).coerceIn(0f, 1f)
            } else 0f
            val liftSink = if (stallFactor > 0f) -stallFactor * 14f else 0f
            val gustY = if (world.windSpeedMps > 9f) sin(world.elapsedSec * 2.1f) * (world.windSpeedMps - 8f) * 0.16f else 0f

            val targetVel = forward * nextSpeed + Vec3(0f, liftSink + gustY, 0f) + windVec * 0.35f
            vel = MathUtil.lerpVec3(vel, targetVel, (safeDt * 4.2f).coerceIn(0f, 1f))
            // Keep gentle pitch drop on deep stall
            if (stallFactor > 0.35f && !newCtrl.autopilotEnabled) {
                pitch = (pitch - stallFactor * 0.25f * safeDt).coerceAtLeast(-0.5f)
            }
        }

        // Integrate position safely
        var pos = (ac.pos + vel * safeDt).sanitized(ac.pos)
        // Ground height check: runways & aprons sit at y=0, gear height raises fuselage belly cleanly
        val groundY = terrainHeightApprox(pos.x, pos.z, world.destWorldPos)
        val wheelRestY = groundY + spec.gearHeight
        val agl = (pos.y - wheelRestY).coerceAtLeast(0f)

        var onGround = ac.onGround
        var touchedDown = false
        var touchdownFpm = ac.touchdownVertSpeedFpm
        var gearComp = MathUtil.lerp(ac.gearCompression, 0f, safeDt * 5f)

        if (!ac.onGround && pos.y <= wheelRestY) {
            // Touchdown!
            val vsFpm = vel.y * MathUtil.MPS_TO_FPM
            touchdownFpm = vsFpm
            touchedDown = true
            gearComp = ((-vsFpm) / 900f).coerceIn(0.08f, 0.35f)
            pos = pos.copy(y = wheelRestY)
            vel = Vec3(vel.x, 0f, vel.z)
            pitch = MathUtil.clampFinite(pitch, -0.02f, 0.08f, 0f)
            roll = 0f
            onGround = true
            newCtrl = newCtrl.copy(autopilotEnabled = false, gearDown = true)
        } else if (ac.onGround && vel.y > 1.2f && agl >= 0f) {
            onGround = false
        } else if (ac.onGround) {
            pos = pos.copy(y = wheelRestY)
            onGround = true
        }

        // Soft ceiling so player doesn't float into invalid space
        if (pos.y > 12500f) pos = pos.copy(y = 12500f)

        val finalSpeed = vel.length().let { if (it.isFinite()) it else 0f }
        val nextBurst = if (touchedDown) 1.6f else (ac.touchdownBurstTimer - safeDt).coerceAtLeast(0f)
        val updated = ac.copy(
            pos = pos,
            vel = vel,
            yaw = yaw,
            pitch = pitch,
            roll = roll,
            angVelPitch = angVelP,
            angVelRoll = angVelR,
            angVelYaw = angVelY,
            airspeedMps = if (onGround) maxOf(0f, abs(vel.dot(fwdHoriz))) else maxOf(airspeed, finalSpeed * 0.96f),
            verticalSpeedMps = vel.y,
            aoaRad = if (finalSpeed > 1f) (pitch - asin((vel.y / finalSpeed).coerceIn(-1f, 1f))) else 0f,
            altitudeAglM = if (onGround) 0f else agl,
            onGround = onGround,
            engineRpm = engineRpm,
            engineTempC = engineTemp,
            fuelKg = fuelKg,
            gearDeploy = gearDeploy,
            gearCompression = gearComp,
            flapDeploy = flapDeploy,
            spoilerDeploy = spoilerDeploy,
            fanSpinRad = fanSpin,
            aileronDefl = MathUtil.lerp(ac.aileronDefl, effRollIn, safeDt * 10f),
            elevatorDefl = MathUtil.lerp(ac.elevatorDefl, effPitchIn, safeDt * 10f),
            rudderDefl = MathUtil.lerp(ac.rudderDefl, effYawIn, safeDt * 10f),
            touchdownBurstTimer = nextBurst,
            touchdownVertSpeedFpm = touchdownFpm
        )
        return StepResult(updated, newCtrl, touchedDown, touchdownFpm, apDisconnected)
    }

    /** Matches flat airport plateaus around departure (0,0) and destination airport world pos. */
    fun terrainHeightApprox(wx: Float, wz: Float, destWorldPos: Vec3): Float {
        val dDep = hypot(wx, wz)
        val dDest = hypot(wx - destWorldPos.x, wz - destWorldPos.z)
        if (dDep < 2300f || dDest < 2300f) return 0f
        return 0f // Keep global flight floor safe against falling through unloaded chunks
    }
}
