package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.*
import com.example.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: GameSettings,
    onUpdateSettings: (GameSettings) -> Unit,
    onResetSave: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var confirmReset by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(14.dp)
    ) {
        SubScreenTopBar("SETTINGS & ACCESSIBILITY", "OFFLINE READY", onBack)
        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
            // Left: Graphics, Audio, Language
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .background(CockpitSurface, RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) {
                Text("GRAPHICS QUALITY", color = SkyCyan, fontFamily = DisplayFontFamily, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GraphicsQuality.entries.forEach { q ->
                        FilterChip(
                            selected = settings.graphicsQuality == q,
                            onClick = { onUpdateSettings(settings.copy(graphicsQuality = q)) },
                            label = { Text(q.label, fontSize = 10.sp) }
                        )
                    }
                }
                Text("Ultra increases particle/passenger density and may warm older phones.", color = InstrumentMuted, fontSize = 10.sp)

                HorizontalDivider(color = CockpitBorder)
                Text("AUDIO MIXER", color = SkyCyan, fontFamily = DisplayFontFamily, fontSize = 12.sp)
                SliderRow("Master Volume", settings.masterVolume) { onUpdateSettings(settings.copy(masterVolume = it)) }
                SliderRow("Engine Volume", settings.engineVolume) { onUpdateSettings(settings.copy(engineVolume = it)) }
                SliderRow("Environment / Rain", settings.environmentVolume) { onUpdateSettings(settings.copy(environmentVolume = it)) }
                SliderRow("ATC & Cabin Voice", settings.voiceVolume) { onUpdateSettings(settings.copy(voiceVolume = it)) }
                SliderRow("Warning Alerts", settings.alertVolume) { onUpdateSettings(settings.copy(alertVolume = it)) }

                HorizontalDivider(color = CockpitBorder)
                Text("ATC SUBTITLES & LANGUAGE", color = SkyCyan, fontFamily = DisplayFontFamily, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = settings.language == "EN", onClick = { onUpdateSettings(settings.copy(language = "EN")) }, label = { Text("English") })
                    FilterChip(selected = settings.language == "HI", onClick = { onUpdateSettings(settings.copy(language = "HI")) }, label = { Text("हिन्दी (Hindi)") })
                    Spacer(Modifier.weight(1f))
                    Text("Subtitles", fontSize = 11.sp, color = InstrumentMuted)
                    Switch(checked = settings.subtitlesEnabled, onCheckedChange = { onUpdateSettings(settings.copy(subtitlesEnabled = it)) })
                }
            }

            // Right: Controls, Accessibility, Defaults & Reset
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .background(CockpitSurface, RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) {
                Text("FLIGHT CONTROL LAYOUT", color = SkyCyan, fontFamily = DisplayFontFamily, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ControlLayoutPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.controlLayout == preset,
                            onClick = { onUpdateSettings(settings.copy(controlLayout = preset)) },
                            label = { Text(preset.label, fontSize = 10.sp) }
                        )
                    }
                }
                SliderRow("Control Size", settings.controlSizeScale, 0.75f..1.30f) { onUpdateSettings(settings.copy(controlSizeScale = it)) }
                SliderRow("Control Opacity", settings.controlOpacity, 0.35f..1.0f) { onUpdateSettings(settings.copy(controlOpacity = it)) }
                SliderRow("Stick Sensitivity", settings.sensitivity, 0.5f..1.8f) { onUpdateSettings(settings.copy(sensitivity = it)) }

                ToggleRow("Left-Handed Controls", settings.leftHanded) { onUpdateSettings(settings.copy(leftHanded = it)) }
                ToggleRow("Invert Pitch Axis", settings.invertPitch) { onUpdateSettings(settings.copy(invertPitch = it)) }
                ToggleRow("Reduced Camera Shake", settings.reducedCameraShake) { onUpdateSettings(settings.copy(reducedCameraShake = it)) }

                HorizontalDivider(color = CockpitBorder)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { onUpdateSettings(GameSettings()) }, modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)) {
                        Text("Restore Defaults", fontSize = 11.sp)
                    }
                    Button(
                        onClick = { confirmReset = true },
                        colors = ButtonDefaults.buttonColors(containerColor = CriticalRed),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Reset Save", fontSize = 11.sp, color = InstrumentWhite)
                    }
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = CockpitSurfaceElevated,
            title = { Text("Reset All Progress?", color = InstrumentWhite, fontFamily = DisplayFontFamily) },
            text = { Text("This clears your XP, credits, completed missions, and saved flight replays. This cannot be undone.", color = InstrumentMuted) },
            confirmButton = {
                Button(
                    onClick = { confirmReset = false; onResetSave() },
                    colors = ButtonDefaults.buttonColors(containerColor = CriticalRed)
                ) { Text("Confirm Reset") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float> = 0f..1f, onChange: (Float) -> Unit) {
    Column {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(label, color = InstrumentWhite, fontSize = 11.sp)
            Text("${(value * 100).roundToInt()}%", color = SkyCyan, fontFamily = MonoFontFamily, fontSize = 10.sp)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = InstrumentWhite, fontSize = 12.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
