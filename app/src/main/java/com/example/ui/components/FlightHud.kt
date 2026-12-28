package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.*
import com.example.sim.SimulationController
import com.example.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun FlightHudOverlay(
    snapshot: SimSnapshot,
    settings: GameSettings,
    sim: SimulationController,
    onPause: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenHangar: () -> Unit
) {
    var showQuickDrawer by remember { mutableStateOf(false) }
    var showInstruments by remember { mutableStateOf(true) }

    val onFoot = snapshot.player.zone == PlayerZone.AIRPORT_APRON
    val ac = snapshot.aircraft
    val ctrl = snapshot.controls
    val speedKt = ac.airspeedMps * MathUtil.MPS_TO_KNOTS
    val altFt = ac.altitudeAglM * MathUtil.METERS_TO_FEET
    val vsFpm = ac.verticalSpeedMps * MathUtil.MPS_TO_FPM
    val hdgDeg = MathUtil.headingRadToCompassDeg(ac.yaw)
    val scale = settings.controlSizeScale
    val opacity = settings.controlOpacity

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        // 1. TOP TELEMETRY BAR (clean, non-overlapping)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
        ) {
            // Pause & Menu controls
            IconButton(
                onClick = onPause,
                modifier = Modifier
                    .background(CockpitAbyss.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
                    .border(1.dp, CockpitBorder, RoundedCornerShape(10.dp))
                    .testTag("hud_pause_btn")
            ) {
                Icon(Icons.Rounded.Pause, contentDescription = "Pause", tint = InstrumentWhite)
            }

            // Phase + Route badge
            Surface(
                color = CockpitAbyss.copy(alpha = 0.78f),
                shape = RoundedCornerShape(10.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, CockpitBorder)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = ac.phase.label.uppercase(),
                        color = SkyCyan,
                        fontFamily = DisplayFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${snapshot.world.depCode}→${snapshot.world.arrCode} (${String.format("%.1f", snapshot.world.distanceToDestM / 1000f)}km)",
                        color = InstrumentWhite,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp
                    )
                    if (!onFoot) {
                        Text(
                            text = "IAS ${speedKt.roundToInt()} • AGL ${altFt.roundToInt()} • HDG ${hdgDeg.roundToInt()}°",
                            color = StatusGreen,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp
                        )
                    } else {
                        Text(
                            text = "PAX ${snapshot.passengersCount}/${ac.targetPassengers}",
                            color = CautionAmber,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp
                        )
                    }
                    Text(
                        text = "${snapshot.fpsEstimate} FPS" + if (snapshot.thermalReduced) " ECO" else "",
                        color = InstrumentMuted,
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Camera cycle & Quick Drawer buttons
            CockpitSwitchButton(
                label = snapshot.cameraMode.label.take(7).uppercase(),
                active = false,
                onClick = { sim.cycleCameraMode() },
                testTag = "hud_camera_btn"
            )
            if (!onFoot) {
                CockpitSwitchButton(
                    label = if (showInstruments) "PFD" else "HUD",
                    active = showInstruments,
                    activeColor = SkyCyan,
                    onClick = { showInstruments = !showInstruments },
                    testTag = "hud_pfd_toggle"
                )
            }
            CockpitSwitchButton(
                label = "ENV",
                active = showQuickDrawer,
                activeColor = CautionAmber,
                onClick = { showQuickDrawer = !showQuickDrawer },
                testTag = "hud_env_btn"
            )
        }

        // 2. ACTIVE WARNING ALERTS (Red Critical / Amber Caution — icons + text!)
        if (snapshot.activeWarnings.isNotEmpty()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 52.dp)
            ) {
                snapshot.activeWarnings.take(2).forEach { w ->
                    val bg = if (w.severity == AlertSeverity.CRITICAL) CriticalRedBg else CautionAmberBg
                    val fg = if (w.severity == AlertSeverity.CRITICAL) CriticalRed else CautionAmber
                    Surface(
                        color = bg.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, fg),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .clickable { sim.acknowledgeWarning(w.id) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = w.code, tint = fg, modifier = Modifier.size(16.dp))
                            Text("[${w.code}] ${w.title}", color = InstrumentWhite, fontFamily = DisplayFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            if (!w.acknowledged) Text("TAP ACK", color = fg, fontFamily = MonoFontFamily, fontSize = 9.sp)
                        }
                    }
                }
            }
        }

        // 3. STATUS BANNER (transient feedback for gear/flaps/weather/boarding)
        AnimatedVisibility(
            visible = snapshot.statusBanner != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = if (snapshot.activeWarnings.isNotEmpty()) 112.dp else 56.dp)
        ) {
            Surface(
                color = CockpitSurfaceElevated.copy(alpha = 0.92f),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, SkyCyan)
            ) {
                Text(
                    text = snapshot.statusBanner ?: "",
                    color = InstrumentWhite,
                    fontFamily = DisplayFontFamily,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // 4. ATC RADIO SUBTITLE BAR (clearly labeled fictional game ATC, EN / HI)
        if (settings.subtitlesEnabled && snapshot.atcLog.isNotEmpty() && !showQuickDrawer) {
            val latest = snapshot.atcLog.first()
            Surface(
                color = CockpitAbyss.copy(alpha = 0.72f),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, CockpitBorder),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (onFoot) 8.dp else 62.dp)
                    .widthIn(max = 420.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
                    Text(
                        text = "[${latest.channel}] ${latest.sender}",
                        color = CautionAmber,
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (settings.language == "HI") latest.textHi else latest.textEn,
                        color = InstrumentWhite,
                        fontFamily = BodyFontFamily,
                        fontSize = 11.sp,
                        maxLines = 2
                    )
                }
            }
        }

        // 5. GLASS COCKPIT PFD, ND & LIVE MINI-MAP (non-overlapping top corners)
        if (!onFoot && showInstruments && !snapshot.replayPlaying) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 58.dp)
            ) {
                PrimaryFlightDisplay(snapshot = snapshot, modifier = Modifier.size(width = 148.dp, height = 106.dp))
                NavigationDisplay(snapshot = snapshot, modifier = Modifier.size(width = 112.dp, height = 106.dp))
            }
        }
        if (!showQuickDrawer && !snapshot.replayPlaying) {
            MiniMapRadar(
                snapshot = snapshot,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 58.dp)
                    .size(width = 86.dp, height = 106.dp)
            )
        }

        // 6. ON-FOOT CONTROLS OR FLIGHT CONTROLS (respects Left-Handed setting & Layout preset!)
        if (onFoot) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            ) {
                VirtualJoystick(
                    label = "WALK",
                    size = (128f * scale).dp,
                    opacity = opacity,
                    onAxisChanged = { x, y ->
                        sim.walkMoveX = x
                        sim.walkMoveZ = -y
                    },
                    testTag = "walk_joystick"
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    snapshot.player.interactionPrompt?.let { prompt ->
                        Button(
                            onClick = {
                                if (snapshot.player.interactionAction == InteractionAction.OPEN_MAINTENANCE) onOpenHangar()
                                else sim.triggerInteraction()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SkyCyan, contentColor = CockpitAbyss),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("interact_button")
                        ) {
                            Icon(Icons.Rounded.FlightTakeoff, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(prompt, fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CockpitSwitchButton(
                            label = "QUICK BOARD",
                            active = true,
                            activeColor = StatusGreen,
                            onClick = { sim.quickBoardToCockpit() },
                            testTag = "quick_board_btn"
                        )
                        CockpitSwitchButton(
                            label = "RUNWAY",
                            active = false,
                            onClick = { sim.positionOnRunwayForTakeoff() },
                            testTag = "warp_runway_btn"
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    CockpitSwitchButton(
                        label = "JUMP",
                        active = false,
                        onClick = { sim.walkJumpQueued = true },
                        testTag = "jump_btn"
                    )
                    CockpitSwitchButton(
                        label = if (sim.walkRun) "RUN" else "WALK",
                        active = sim.walkRun,
                        activeColor = SkyCyan,
                        onClick = { sim.walkRun = !sim.walkRun },
                        testTag = "run_toggle_btn"
                    )
                    CameraLookPad(
                        size = (88f * scale).dp,
                        opacity = opacity,
                        onDelta = { dx, dy ->
                            sim.camLookDeltaX += dx
                            sim.camLookDeltaY += dy
                        }
                    )
                }
            }
        } else if (!snapshot.replayPlaying) {
            // FLIGHT CONTROLS (Left/Right handed swap supported!)
            val stickSlot: @Composable () -> Unit = {
                VirtualJoystick(
                    label = "PITCH / ROLL",
                    size = (132f * scale).dp,
                    opacity = opacity,
                    onAxisChanged = { x, y ->
                        // Pull back (down on stick, +y) = nose up (+pitch)
                        sim.setFlightStick(pitch = y, roll = x)
                    },
                    testTag = "flight_joystick"
                )
            }
            val throttleAndLookSlot: @Composable () -> Unit = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                    CameraLookPad(
                        size = (76f * scale).dp,
                        opacity = opacity,
                        onDelta = { dx, dy ->
                            sim.camLookDeltaX += dx
                            sim.camLookDeltaY += dy
                        }
                    )
                    ThrottleSlider(
                        value = ctrl.throttleTarget,
                        reverse = ctrl.reverseThrust,
                        height = (146f * scale).dp,
                        opacity = opacity,
                        onValueChange = { sim.setThrottle(it) }
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 52.dp)
            ) {
                if (settings.leftHanded) {
                    throttleAndLookSlot()
                    stickSlot()
                } else {
                    stickSlot()
                    throttleAndLookSlot()
                }
            }

            // Bottom Flight System Switch Strip
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .horizontalScroll(rememberScrollState())
            ) {
                CockpitSwitchButton("ENG", ctrl.enginesRunning, StatusGreen, { sim.toggleEngines() }, "btn_engines")
                CockpitSwitchButton("P-BRK", ctrl.parkingBrake, CriticalRed, { sim.toggleParkingBrake() }, "btn_pbrake")
                CockpitSwitchButton("GEAR", ctrl.gearDown, StatusGreen, { sim.toggleGear() }, "btn_gear")
                CockpitSwitchButton("FLAP ${ctrl.flapsLevel}", ctrl.flapsLevel > 0, SkyCyan, { sim.cycleFlaps() }, "btn_flaps")
                if (settings.controlLayout != ControlLayoutPreset.BEGINNER) {
                    CockpitSwitchButton("BRK", ctrl.wheelBrake, CautionAmber, { sim.setWheelBrake(!ctrl.wheelBrake) }, "btn_wbrake")
                    CockpitSwitchButton("REV", ctrl.reverseThrust, CautionAmber, { sim.toggleReverseThrust() }, "btn_rev")
                    CockpitSwitchButton("SPLR", ctrl.spoilersArmed, CautionAmber, { sim.toggleSpoilers() }, "btn_spoilers")
                }
                CockpitSwitchButton("AP", ctrl.autopilotEnabled, SkyCyan, { sim.toggleAutopilot() }, "btn_ap")
                if (settings.controlLayout == ControlLayoutPreset.ADVANCED) {
                    CockpitSwitchButton("TRM+", false, SkyCyan, { sim.setTrim(0.03f) }, "btn_trim_up")
                    CockpitSwitchButton("TRM-", false, SkyCyan, { sim.setTrim(-0.03f) }, "btn_trim_dn")
                }
                CockpitSwitchButton("LGT", ctrl.landingLights, CautionAmber, { sim.toggleLandingLights() }, "btn_lights")
                if (snapshot.player.zone == PlayerZone.CABIN_INTERIOR || snapshot.player.zone == PlayerZone.COCKPIT_SEATED) {
                    CockpitSwitchButton("EXIT", false, SkyCyan, {
                        sim.triggerInteraction()
                    }, "btn_exit_seat")
                }
            }
        } else {
            // Replay Progress Bar
            Surface(
                color = CockpitAbyss.copy(alpha = 0.85f),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, SkyCyan),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).fillMaxWidth(0.7f)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("REPLAY PLAYBACK", color = SkyCyan, fontFamily = DisplayFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("${(snapshot.replayProgress * 100).roundToInt()}%", color = InstrumentWhite, fontFamily = MonoFontFamily, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(progress = { snapshot.replayProgress }, color = SkyCyan, trackColor = CockpitBorder, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        // 7. QUICK ENVIRONMENT / CAMERA / APPROACH DRAWER
        if (showQuickDrawer) {
            Surface(
                color = CockpitSurface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, CockpitBorder),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 54.dp)
                    .width(290.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("FLIGHT OPS & ENVIRONMENT", color = SkyCyan, fontFamily = DisplayFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { showQuickDrawer = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = InstrumentMuted, modifier = Modifier.size(20.dp))
                        }
                    }
                    Text("Simulated Weather (Game)", color = InstrumentMuted, fontSize = 10.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        WeatherPreset.entries.forEach { w ->
                            FilterChip(
                                selected = snapshot.world.weatherPreset == w,
                                onClick = { sim.setWeather(w) },
                                label = { Text(w.label, fontSize = 10.sp) }
                            )
                        }
                    }
                    Text("Time of Day", color = InstrumentMuted, fontSize = 10.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        TimeOfDayPreset.entries.forEach { t ->
                            FilterChip(
                                selected = snapshot.world.timeOfDayPreset == t,
                                onClick = { sim.setTimeOfDay(t) },
                                label = { Text(t.label, fontSize = 10.sp) }
                            )
                        }
                    }
                    Text("Quick Actions", color = InstrumentMuted, fontSize = 10.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { sim.positionOnRunwayForTakeoff(); showQuickDrawer = false }, modifier = Modifier.weight(1f)) {
                            Text("Runway", fontSize = 10.sp)
                        }
                        Button(onClick = { sim.teleportToFinalApproach(); showQuickDrawer = false }, modifier = Modifier.weight(1f)) {
                            Text("Final App.", fontSize = 10.sp)
                        }
                    }
                    OutlinedButton(onClick = { sim.resetCamera(); showQuickDrawer = false }, modifier = Modifier.fillMaxWidth()) {
                        Text("Reset Camera", fontSize = 11.sp)
                    }
                }
            }
        }

        // 8. POST-FLIGHT MISSION / LANDING OUTCOME DIALOG (Rewards paid once per mission!)
        snapshot.missionOutcome?.let { out ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().background(CockpitAbyss.copy(alpha = 0.72f))
            ) {
                Surface(
                    color = CockpitSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, StatusGreen),
                    modifier = Modifier.widthIn(max = 420.dp).padding(16.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = CautionAmber, modifier = Modifier.size(42.dp))
                        Text(out.title, color = InstrumentWhite, fontFamily = DisplayFontFamily, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("${out.depCode} → ${out.arrCode} • ${out.landingGrade} (${out.landingFpm.roundToInt()} FPM)", color = StatusGreen, fontFamily = MonoFontFamily, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text("+${out.xpEarned} XP", color = SkyCyan, fontFamily = DisplayFontFamily, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text("+${out.coinsEarned} CR", color = CautionAmber, fontFamily = DisplayFontFamily, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        if (out.alreadyClaimed) {
                            Text("Mission bonus previously claimed (20% replay reward applied).", color = InstrumentMuted, fontSize = 11.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = { sim.dismissOutcome() }) {
                                Text("Taxi / Explore")
                            }
                            Button(onClick = { sim.dismissOutcome(); onOpenMenu() }) {
                                Text("Return to Menu")
                            }
                        }
                    }
                }
            }
        }
    }
}
