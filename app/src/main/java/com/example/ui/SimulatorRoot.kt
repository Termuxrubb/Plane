package com.example.ui

import android.opengl.GLSurfaceView
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.FlightAudioEngine
import com.example.core.*
import com.example.data.SaveRepository
import com.example.render.FlightGlRenderer
import com.example.sim.SimulationController
import com.example.ui.components.FlightHudOverlay
import com.example.ui.screens.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun AeroWorldAppRoot() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val saveRepo = remember { SaveRepository(context.applicationContext) }
    var saveData by remember { mutableStateOf(saveRepo.load()) }
    var currentScreen by remember { mutableStateOf(AppScreen.MAIN_MENU) }
    var glErrorMsg by remember { mutableStateOf<String?>(null) }

    val audioEngine = remember { FlightAudioEngine(context.applicationContext) }

    val sim = remember {
        SimulationController(
            saveData = saveData,
            onSaveChanged = { updated ->
                saveData = updated
                saveRepo.save(updated)
            },
            onAudioEvent = { event ->
                when (event) {
                    is SimulationController.AudioEvent.Touchdown -> audioEngine.triggerTouchdown()
                    is SimulationController.AudioEvent.GearToggle -> audioEngine.triggerMechanicalClick()
                    is SimulationController.AudioEvent.FlapToggle -> audioEngine.triggerMechanicalClick()
                    is SimulationController.AudioEvent.WarningBeep -> audioEngine.triggerWarningBeep(event.critical)
                    is SimulationController.AudioEvent.SpeakAtc -> audioEngine.speak(event.text, event.lang)
                    is SimulationController.AudioEvent.MissionComplete -> audioEngine.triggerMissionComplete()
                    is SimulationController.AudioEvent.Thunder -> audioEngine.triggerThunder()
                    is SimulationController.AudioEvent.Footstep -> audioEngine.triggerFootstep()
                }
            }
        )
    }

    val snapshot by sim.snapshot.collectAsStateWithLifecycle()

    // Start & cleanly release audio engine with lifecycle
    DisposableEffect(Unit) {
        audioEngine.start()
        onDispose {
            audioEngine.stopAndRelease()
        }
    }

    // Feed live telemetry into procedural audio synthesizer
    LaunchedEffect(snapshot.aircraft.engineRpm, snapshot.aircraft.airspeedMps, snapshot.world.rainIntensity, snapshot.paused, saveData.settings, currentScreen) {
        audioEngine.updateTelemetry(
            engineRpm = if (currentScreen == AppScreen.SIMULATOR) snapshot.aircraft.engineRpm else 0f,
            speedMps = if (currentScreen == AppScreen.SIMULATOR) snapshot.aircraft.airspeedMps else 0f,
            rain = if (currentScreen == AppScreen.SIMULATOR) snapshot.world.rainIntensity else 0f,
            paused = snapshot.paused || currentScreen != AppScreen.SIMULATOR,
            cfg = saveData.settings
        )
    }

    // Keep saveData pushed into sim when modified in Hangar/Map/Settings
    fun commitSave(updated: SaveDataV1) {
        saveData = updated
        saveRepo.save(updated)
        sim.updateSaveReference(updated)
    }

    // Manage GLSurfaceView pause/resume safely
    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }
    var glRendererRef by remember { mutableStateOf<FlightGlRenderer?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glViewRef?.onResume()
                Lifecycle.Event.ON_PAUSE -> {
                    sim.clearAllInputs()
                    glViewRef?.onPause()
                }
                Lifecycle.Event.ON_DESTROY -> {
                    glRendererRef?.releaseResources()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glViewRef?.onPause()
        }
    }

    when (currentScreen) {
        AppScreen.LOADING -> {
            LaunchedEffect(Unit) {
                delay(400)
                currentScreen = AppScreen.MAIN_MENU
            }
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().background(CockpitAbyss)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = SkyCyan)
                    Text("Initializing AeroWorld 3D Engine…", color = InstrumentWhite, fontFamily = DisplayFontFamily)
                }
            }
        }

        AppScreen.MAIN_MENU -> {
            MainMenuScreen(
                saveData = saveData,
                saveStatus = saveRepo.lastStatusMessage,
                onLaunchMode = { mode ->
                    if (mode == GameMode.CAREER) {
                        currentScreen = AppScreen.CAREER
                    } else if (mode == GameMode.REPLAY) {
                        currentScreen = AppScreen.REPLAY_LIST
                    } else {
                        sim.startSession(mode)
                        currentScreen = AppScreen.SIMULATOR
                    }
                },
                onNavigate = { currentScreen = it }
            )
        }

        AppScreen.HANGAR -> {
            HangarScreen(
                saveData = saveData,
                onSelectAircraft = { commitSave(saveData.copy(selectedAircraftId = it)) },
                onSelectLivery = { commitSave(saveData.copy(selectedLiveryId = it)) },
                onSelectOutfit = { commitSave(saveData.copy(selectedOutfitId = it)) },
                onRepairAircraft = { id, cost -> sim.repairAircraft(id, cost) },
                onBack = { currentScreen = AppScreen.MAIN_MENU }
            )
        }

        AppScreen.MAP_PLANNER -> {
            MapPlannerScreen(
                saveData = saveData,
                onSetRoute = { dep, arr -> commitSave(saveData.copy(selectedDepCode = dep, selectedArrCode = arr)) },
                onLaunchRoute = {
                    sim.startSession(GameMode.AIRPORT_TO_AIRPORT)
                    currentScreen = AppScreen.SIMULATOR
                },
                onBack = { currentScreen = AppScreen.MAIN_MENU }
            )
        }

        AppScreen.CAREER -> {
            CareerMissionsScreen(
                saveData = saveData,
                onStartMission = { m ->
                    sim.startSession(GameMode.CAREER, mission = m)
                    currentScreen = AppScreen.SIMULATOR
                },
                onBack = { currentScreen = AppScreen.MAIN_MENU }
            )
        }

        AppScreen.REPLAY_LIST -> {
            ReplayListScreen(
                saveData = saveData,
                onPlayReplay = { rec ->
                    sim.startSession(GameMode.REPLAY, replayRecord = rec)
                    currentScreen = AppScreen.SIMULATOR
                },
                onBack = { currentScreen = AppScreen.MAIN_MENU }
            )
        }

        AppScreen.SETTINGS -> {
            SettingsScreen(
                settings = saveData.settings,
                onUpdateSettings = { commitSave(saveData.copy(settings = it)) },
                onResetSave = {
                    val fresh = saveRepo.reset()
                    saveData = fresh
                    sim.updateSaveReference(fresh)
                },
                onBack = { currentScreen = AppScreen.MAIN_MENU }
            )
        }

        AppScreen.SIMULATOR -> {
            BackHandler {
                sim.setPaused(!snapshot.paused)
            }
            val focusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CockpitAbyss)
                    .focusRequester(focusRequester)
                    .focusable()
                    .onPreviewKeyEvent { keyEv ->
                        val code = keyEv.nativeKeyEvent.keyCode
                        val action = keyEv.nativeKeyEvent.action
                        if (action == KeyEvent.ACTION_DOWN) {
                            when (code) {
                                KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP -> { sim.setFlightStick(0.6f, snapshot.controls.rollInput); sim.walkMoveZ = 1f; true }
                                KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN -> { sim.setFlightStick(-0.6f, snapshot.controls.rollInput); sim.walkMoveZ = -1f; true }
                                KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> { sim.setFlightStick(snapshot.controls.pitchInput, -0.65f); sim.walkMoveX = -1f; true }
                                KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> { sim.setFlightStick(snapshot.controls.pitchInput, 0.65f); sim.walkMoveX = 1f; true }
                                KeyEvent.KEYCODE_G -> { sim.toggleGear(); true }
                                KeyEvent.KEYCODE_F -> { sim.cycleFlaps(); true }
                                KeyEvent.KEYCODE_B -> { sim.toggleParkingBrake(); true }
                                KeyEvent.KEYCODE_C -> { sim.cycleCameraMode(); true }
                                KeyEvent.KEYCODE_E -> { sim.toggleEngines(); true }
                                KeyEvent.KEYCODE_P -> { sim.setPaused(!snapshot.paused); true }
                                KeyEvent.KEYCODE_SPACE -> { sim.walkJumpQueued = true; true }
                                KeyEvent.KEYCODE_SHIFT_LEFT -> { sim.setThrottle(snapshot.controls.throttleTarget + 0.08f); true }
                                KeyEvent.KEYCODE_CTRL_LEFT -> { sim.setThrottle(snapshot.controls.throttleTarget - 0.08f); true }
                                else -> false
                            }
                        } else if (action == KeyEvent.ACTION_UP) {
                            when (code) {
                                KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                                    sim.setFlightStick(0f, snapshot.controls.rollInput); sim.walkMoveZ = 0f; true
                                }
                                KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                    sim.setFlightStick(snapshot.controls.pitchInput, 0f); sim.walkMoveX = 0f; true
                                }
                                else -> false
                            }
                        } else false
                    }
            ) {
                if (glErrorMsg != null) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(24.dp)) {
                        Surface(
                            color = CockpitSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, CriticalRed)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CriticalRed, modifier = Modifier.size(36.dp))
                                Text("3D Renderer Fallback", color = InstrumentWhite, fontFamily = DisplayFontFamily, fontSize = 18.sp)
                                Text(glErrorMsg ?: "OpenGL ES 3.0 unavailable on this device.", color = InstrumentMuted, fontSize = 12.sp)
                                Button(onClick = { glErrorMsg = null; currentScreen = AppScreen.MAIN_MENU }) {
                                    Text("Return to Menu")
                                }
                            }
                        }
                    }
                } else {
                    AndroidView(
                        factory = { ctx ->
                            GLSurfaceView(ctx).apply {
                                setEGLContextClientVersion(3)
                                preserveEGLContextOnPause = true
                                val renderer = FlightGlRenderer(sim) { err -> glErrorMsg = err }
                                glRendererRef = renderer
                                setRenderer(renderer)
                                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                                glViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    FlightHudOverlay(
                        snapshot = snapshot,
                        settings = saveData.settings,
                        sim = sim,
                        onPause = { sim.setPaused(true) },
                        onOpenMenu = {
                            sim.clearAllInputs()
                            currentScreen = AppScreen.MAIN_MENU
                        },
                        onOpenHangar = {
                            sim.clearAllInputs()
                            currentScreen = AppScreen.HANGAR
                        }
                    )
                }

                // Pause Overlay Modal
                if (snapshot.paused) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize().background(CockpitAbyss.copy(alpha = 0.72f))
                    ) {
                        Surface(
                            color = CockpitSurface,
                            shape = RoundedCornerShape(18.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, SkyCyan),
                            modifier = Modifier.width(340.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Text("FLIGHT PAUSED", color = SkyCyan, fontFamily = DisplayFontFamily, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "${snapshot.world.depCode} → ${snapshot.world.arrCode} • ${snapshot.aircraft.phase.label}",
                                    color = InstrumentMuted, fontFamily = MonoFontFamily, fontSize = 11.sp
                                )
                                Button(
                                    onClick = { sim.setPaused(false) },
                                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Resume Flight")
                                }
                                OutlinedButton(
                                    onClick = { sim.startSession(snapshot.mode, snapshot.currentMission) },
                                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text("Restart Session")
                                }
                                OutlinedButton(
                                    onClick = { sim.setPaused(false); currentScreen = AppScreen.SETTINGS },
                                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text("Settings")
                                }
                                TextButton(
                                    onClick = { sim.setPaused(false); currentScreen = AppScreen.MAIN_MENU },
                                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text("Return to Main Menu", color = CriticalRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
