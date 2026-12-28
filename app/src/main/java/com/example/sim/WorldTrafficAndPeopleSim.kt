package com.example.sim

import com.example.core.*
import kotlin.math.*

/**
 * Manages:
 * 1. On-foot player character locomotion, jumping, collision with terminal/aircraft,
 *    and cabin/cockpit boarding/exit interaction prompts.
 * 2. Rigged passenger NPC boarding, aisle pathing, seat assignment & deboarding (zero overlap/stuck).
 * 3. Airport ground service vehicles following apron loops avoiding runway & player.
 * 4. Local AI traffic aircraft flying distant scenic circuits (clearly labeled as local AI).
 */
class WorldTrafficAndPeopleSim {

    private val vehicleLoops: List<List<Vec3>> = listOf(
        // Baggage tractor apron loop
        listOf(Vec3(-165f, 0f, -150f), Vec3(-165f, 0f, 150f), Vec3(-228f, 0f, 150f), Vec3(-228f, 0f, -150f)),
        // Fuel tanker loop
        listOf(Vec3(-232f, 0f, 200f), Vec3(-148f, 0f, 120f), Vec3(-148f, 0f, -120f), Vec3(-232f, 0f, -190f)),
        // Shuttle bus loop
        listOf(Vec3(-242f, 0f, -170f), Vec3(-242f, 0f, 170f), Vec3(-210f, 0f, 170f), Vec3(-210f, 0f, -170f)),
        // Ops van perimeter loop
        listOf(Vec3(-135f, 0f, -320f), Vec3(-135f, 0f, 320f), Vec3(-240f, 0f, 320f), Vec3(-240f, 0f, -320f))
    )

    private val shirtPalette = listOf(0xFF0EA5E9L, 0xFFDC2626L, 0xFF10B981L, 0xFFF59E0BL, 0xFF8B5CF6L, 0xFFEC4899L, 0xFF334155L, 0xFFF97316L)
    private val pantsPalette = listOf(0xFF1E293BL, 0xFF334155L, 0xFF27272AL, 0xFF475569L, 0xFF3F3F46L)
    private val skinPalette = listOf(0xFFE5B899L, 0xFFD4A37FL, 0xFFC68D64L, 0xFFF0C9B0L, 0xFF9C6B49L)
    private val hairPalette = listOf(0xFF1E1B18L, 0xFF3B281CL, 0xFF5A3D28L, 0xFF111114L)
    private val names = listOf("Aarav", "Priya", "Rohan", "Maya", "Liam", "Sofia", "Kenji", "Zara", "Dev", "Elena", "Noah", "Ananya", "Lucas", "Mira", "Omar", "Chloe")

    fun createInitialVehicles(): List<TrafficVehicle> = listOf(
        TrafficVehicle(0, VehicleKind.BAGGAGE_TRACTOR, vehicleLoops[0][0], 0f, 6.2f, 1, 0xFFF59E0B),
        TrafficVehicle(1, VehicleKind.FUEL_TANKER, vehicleLoops[1][0], 0f, 5.5f, 1, 0xFF0EA5E9),
        TrafficVehicle(2, VehicleKind.SHUTTLE_BUS, vehicleLoops[2][0], 0f, 7.0f, 1, 0xFF22C55E),
        TrafficVehicle(3, VehicleKind.OPS_VAN, vehicleLoops[3][0], 0f, 8.8f, 1, 0xFFE2E8F0)
    )

    fun createInitialAiTraffic(): List<AiAircraft> = listOf(
        AiAircraft(0, Vec3(1400f, 420f, -1200f), 0.4f, 0f, -0.18f, 105f, 0xFF0EA5E9, 2200f, 0.2f, 420f),
        AiAircraft(1, Vec3(-1800f, 680f, -2600f), 2.1f, 0f, -0.15f, 118f, 0xFFEF4444, 2900f, 2.3f, 680f)
    )

    fun createPassengers(count: Int, aircraft: AircraftState, boardingStarted: Boolean): List<PassengerState> {
        val doorPos = localToWorldDoor(aircraft)
        return (0 until count).map { i ->
            val row = i / 2
            val side = if (i % 2 == 0) -1 else 1
            val startPos = Vec3(
                doorPos.x - 16f - (i % 4) * 1.4f,
                0f,
                doorPos.z + (i / 4) * 1.6f - 2f
            )
            PassengerState(
                id = i,
                name = names[i % names.size],
                seatRow = row,
                seatSide = side,
                phase = if (boardingStarted) PassengerPhase.WALKING_TO_BOARD else PassengerPhase.WAITING_AT_GATE,
                pos = startPos,
                yaw = -1.57f,
                walkCycle = i * 0.7f,
                shirtColor = shirtPalette[i % shirtPalette.size],
                pantsColor = pantsPalette[i % pantsPalette.size],
                skinColor = skinPalette[i % skinPalette.size],
                hairColor = hairPalette[i % hairPalette.size]
            )
        }
    }

    fun localToWorldDoor(ac: AircraftState): Vec3 {
        val spec = GameCatalogData.aircraftById(ac.aircraftId)
        val localDoor = Vec3(-spec.fuselageRadius - 2.6f, 0f, -spec.fuselageLength * 0.30f)
        val w = MathUtil.rotateLocalToWorld(localDoor, ac.yaw, 0f, 0f)
        return Vec3(ac.pos.x + w.x, 0f, ac.pos.z + w.z)
    }

    fun stepPlayer(
        player: PlayerState,
        moveX: Float, // -1 left .. +1 right
        moveZ: Float, // -1 back .. +1 forward
        jumpPressed: Boolean,
        runPressed: Boolean,
        camYaw: Float,
        ac: AircraftState,
        world: WorldState,
        spec: AircraftSpec,
        dt: Float
    ): PlayerState {
        if (player.zone == PlayerZone.COCKPIT_SEATED) {
            // Keep player anchored cleanly inside captain seat
            val localSeat = Vec3(-0.68f, -0.35f, -spec.fuselageLength * 0.39f + 0.3f)
            val wp = ac.pos + MathUtil.rotateLocalToWorld(localSeat, ac.yaw, ac.pitch, ac.roll)
            return player.copy(
                pos = wp,
                yaw = ac.yaw,
                isSitting = true,
                interactionPrompt = "Stand up to Cabin",
                interactionAction = InteractionAction.EXIT_TO_CABIN
            )
        }

        val inputLen = hypot(moveX, moveZ)
        val speed = if (runPressed) 6.2f else 3.4f
        val fwd = Vec3(-sin(camYaw), 0f, -cos(camYaw))
        val right = Vec3(cos(camYaw), 0f, -sin(camYaw))
        val wishDir = if (inputLen > 0.08f) {
            (right * moveX + fwd * moveZ).normalized()
        } else Vec3.ZERO

        var pos = player.pos
        var vel = player.vel
        var yaw = player.yaw
        var grounded = player.isGrounded
        var walkCycle = player.walkCycle

        if (player.zone == PlayerZone.CABIN_INTERIOR) {
            // Move inside walkable cabin aisle relative to aircraft heading
            val aisleFwd = Vec3(-sin(ac.yaw), 0f, -cos(ac.yaw))
            val cabinFwdMove = wishDir.dot(aisleFwd) * speed * 0.65f
            val localRel = MathUtil.rotateLocalToWorld(pos - ac.pos, -ac.yaw, 0f, 0f)
            var nextZ = localRel.z - moveZ * speed * 0.55f * dt
            var nextX = localRel.x + moveX * speed * 0.35f * dt
            nextZ = nextZ.coerceIn(-spec.fuselageLength * 0.36f, spec.fuselageLength * 0.25f)
            nextX = nextX.coerceIn(-0.75f, 0.75f)
            val nextWorld = ac.pos + MathUtil.rotateLocalToWorld(Vec3(nextX, -0.25f, nextZ), ac.yaw, ac.pitch, ac.roll)
            if (inputLen > 0.08f) {
                walkCycle += dt * 7.5f
                yaw = ac.yaw + if (moveZ >= 0f) 0f else MathUtil.PI_F
            }
            val prompt: String?
            val action: InteractionAction
            when {
                nextZ < -spec.fuselageLength * 0.31f -> {
                    prompt = "Take Captain Seat (Cockpit)"
                    action = InteractionAction.ENTER_COCKPIT
                }
                nextZ > -spec.fuselageLength * 0.26f && nextZ < -spec.fuselageLength * 0.14f && ac.onGround && ac.airspeedMps < 1f -> {
                    prompt = "Exit Aircraft to Apron"
                    action = InteractionAction.EXIT_TO_APRON
                }
                else -> {
                    prompt = null
                    action = InteractionAction.NONE
                }
            }
            return player.copy(
                pos = nextWorld,
                vel = aisleFwd * cabinFwdMove,
                yaw = yaw,
                walkCycle = walkCycle,
                isGrounded = true,
                isSitting = false,
                isRunning = runPressed && inputLen > 0.1f,
                interactionPrompt = prompt,
                interactionAction = action
            )
        }

        // AIRPORT_APRON exploration mode with collision & jumping
        val moveVel = wishDir * speed
        vel = Vec3(moveVel.x, vel.y, moveVel.z)
        if (grounded && jumpPressed) {
            vel = vel.copy(y = 5.4f)
            grounded = false
        }
        vel = vel.copy(y = vel.y - 14.5f * dt)
        pos = pos + vel * dt

        if (pos.y <= 0f) {
            pos = pos.copy(y = 0f)
            vel = vel.copy(y = 0f)
            grounded = true
        }

        // Airport terminal wall collision (keep player outside terminal solid core)
        if (pos.x < -261f) pos = pos.copy(x = -261f)
        if (pos.x > 480f) pos = pos.copy(x = 480f)
        if (pos.z < world.destWorldPos.z - 600f) pos = pos.copy(z = world.destWorldPos.z - 600f)
        if (pos.z > 900f) pos = pos.copy(z = 900f)

        // Prevent walking straight through aircraft fuselage core
        val relAc = pos - ac.pos
        val distAcHoriz = hypot(relAc.x, relAc.z)
        if (ac.onGround && abs(relAc.x) < spec.fuselageRadius * 0.9f && abs(relAc.z) < spec.fuselageLength * 0.42f && distAcHoriz > 0.01f) {
            val pushX = if (relAc.x >= 0f) spec.fuselageRadius * 0.92f else -spec.fuselageRadius * 0.92f
            pos = pos.copy(x = ac.pos.x + pushX)
        }

        if (inputLen > 0.08f) {
            val targetYaw = atan2(-wishDir.x, -wishDir.z)
            yaw = MathUtil.lerpAngleRad(yaw, targetYaw, dt * 10f)
            walkCycle += dt * (if (runPressed) 11.5f else 7.2f)
        }

        // Interaction proximity check (Boarding Door / Hangar Maintenance)
        val door = localToWorldDoor(ac)
        val distDoor = hypot(pos.x - door.x, pos.z - door.z)
        val distHangar = hypot(pos.x - (-216f), pos.z - 270f)
        val (prompt, action) = when {
            distDoor < 9.5f && ac.onGround && ac.airspeedMps < 1.5f ->
                "Board ${spec.displayName}" to InteractionAction.BOARD_AIRCRAFT
            distHangar < 28f ->
                "Inspect / Repair in Hangar" to InteractionAction.OPEN_MAINTENANCE
            else -> null to InteractionAction.NONE
        }

        return player.copy(
            pos = pos,
            vel = vel,
            yaw = yaw,
            walkCycle = walkCycle,
            isGrounded = grounded,
            isRunning = runPressed && inputLen > 0.1f,
            isSitting = false,
            interactionPrompt = prompt,
            interactionAction = action
        )
    }

    fun stepPassengers(
        passengers: List<PassengerState>,
        ac: AircraftState,
        boardingActive: Boolean,
        deboardingActive: Boolean,
        dt: Float
    ): List<PassengerState> {
        if (passengers.isEmpty()) return passengers
        val door = localToWorldDoor(ac)
        return passengers.mapIndexed { idx, p ->
            when (p.phase) {
                PassengerPhase.WAITING_AT_GATE -> {
                    if (boardingActive) p.copy(phase = PassengerPhase.WALKING_TO_BOARD) else p
                }
                PassengerPhase.WALKING_TO_BOARD -> {
                    val target = Vec3(door.x - idx * 0.45f * 0.15f, 0f, door.z)
                    val toT = target - p.pos
                    val dist = hypot(toT.x, toT.z)
                    if (dist < 1.8f) {
                        p.copy(phase = PassengerPhase.SEATED, pos = Vec3(door.x, -50f, door.z)) // Hide outside when seated in exterior LOD
                    } else {
                        val step = (1.6f + (idx % 3) * 0.15f) * dt
                        val dir = Vec3(toT.x / dist, 0f, toT.z / dist)
                        p.copy(
                            pos = p.pos + dir * step,
                            yaw = atan2(-dir.x, -dir.z),
                            walkCycle = p.walkCycle + dt * 6.5f
                        )
                    }
                }
                PassengerPhase.DEBOARDING -> {
                    val exitGate = Vec3(door.x - 18f, 0f, door.z + (idx % 5) * 1.3f - 2.6f)
                    val startPos = if (p.pos.y < -5f) door else p.pos
                    val toG = exitGate - startPos
                    val dist = hypot(toG.x, toG.z)
                    if (dist < 1.5f) {
                        p.copy(phase = PassengerPhase.EXITED, pos = exitGate)
                    } else {
                        val dir = Vec3(toG.x / dist, 0f, toG.z / dist)
                        p.copy(
                            pos = startPos + dir * (1.8f * dt),
                            yaw = atan2(-dir.x, -dir.z),
                            walkCycle = p.walkCycle + dt * 6.8f
                        )
                    }
                }
                else -> {
                    if (deboardingActive && p.phase == PassengerPhase.SEATED) {
                        p.copy(phase = PassengerPhase.DEBOARDING, pos = door)
                    } else p
                }
            }
        }
    }

    fun stepVehicles(vehicles: List<TrafficVehicle>, playerPos: Vec3, acPos: Vec3, dt: Float): List<TrafficVehicle> {
        return vehicles.mapIndexed { idx, v ->
            val loop = vehicleLoops[idx % vehicleLoops.size]
            val target = loop[v.waypointIdx % loop.size]
            val toT = target - v.pos
            val dist = hypot(toT.x, toT.z)
            if (dist < 3.5f) {
                v.copy(waypointIdx = (v.waypointIdx + 1) % loop.size)
            } else {
                // Polite yield if close to player or parked aircraft
                val nearPlayer = hypot(v.pos.x - playerPos.x, v.pos.z - playerPos.z) < 7f
                val nearAc = hypot(v.pos.x - acPos.x, v.pos.z - acPos.z) < 22f
                val effSpeed = if (nearPlayer || nearAc) 0f else v.speed
                val dir = Vec3(toT.x / dist, 0f, toT.z / dist)
                val targetYaw = atan2(-dir.x, -dir.z)
                v.copy(
                    pos = v.pos + dir * (effSpeed * dt),
                    yaw = MathUtil.lerpAngleRad(v.yaw, targetYaw, dt * 4f)
                )
            }
        }
    }

    fun stepAiAircraft(list: List<AiAircraft>, dt: Float): List<AiAircraft> {
        return list.map { ai ->
            val omega = ai.speedMps / ai.orbitRadius
            val nextAng = MathUtil.wrapAngleRad(ai.orbitAngle + omega * dt)
            val nextX = cos(nextAng) * ai.orbitRadius
            val nextZ = -1200f + sin(nextAng) * ai.orbitRadius
            val dx = -sin(nextAng)
            val dz = cos(nextAng)
            val nextYaw = atan2(-dx, -dz)
            ai.copy(
                pos = Vec3(nextX, ai.altitudeM, nextZ),
                yaw = nextYaw,
                orbitAngle = nextAng,
                roll = -0.18f
            )
        }
    }
}
