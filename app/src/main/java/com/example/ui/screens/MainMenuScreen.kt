package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.*
import com.example.ui.theme.*

private data class MenuTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val tag: String,
    val onClick: () -> Unit
)

@Composable
fun MainMenuScreen(
    saveData: SaveDataV1,
    saveStatus: String,
    onLaunchMode: (GameMode) -> Unit,
    onNavigate: (AppScreen) -> Unit
) {
    val selectedAc = GameCatalogData.aircraftById(saveData.selectedAircraftId)
    val selectedDep = GameCatalogData.airportByCode(saveData.selectedDepCode)
    val selectedArr = GameCatalogData.airportByCode(saveData.selectedArrCode)
    val level = (saveData.xp / 500) + 1
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_menu_hero_1798451539521) else null

    val primaryTiles = listOf(
        MenuTile("Free Flight", "Runway start • ready to fly", Icons.Rounded.FlightTakeoff, SkyCyan, "mode_free_flight") {
            onLaunchMode(GameMode.FREE_FLIGHT)
        },
        MenuTile("Gate to Gate", "Walk, board, taxi & land", Icons.Rounded.ConnectingAirports, StatusGreen, "mode_gate_to_gate") {
            onLaunchMode(GameMode.AIRPORT_TO_AIRPORT)
        },
        MenuTile("Career Missions", "${saveData.completedMissionIds.size} completed • scenarios", Icons.Rounded.EmojiEvents, CautionAmber, "open_career") {
            onNavigate(AppScreen.CAREER)
        },
        MenuTile("Passenger Mode", "Cabin view & boarding sim", Icons.Rounded.AirlineSeatReclineExtra, MagentaNav, "mode_passenger") {
            onLaunchMode(GameMode.PASSENGER_MODE)
        },
        MenuTile("Free World", "Walk airport ramp on foot", Icons.Rounded.DirectionsWalk, SkyCyan, "mode_free_world") {
            onLaunchMode(GameMode.FREE_WORLD)
        },
        MenuTile("Flight Replay", "${saveData.flightHistory.size} saved recordings", Icons.Rounded.ReplayCircleFilled, StatusGreen, "open_replays") {
            onNavigate(AppScreen.REPLAY_LIST)
        }
    )

    Box(modifier = Modifier.fillMaxSize().background(CockpitAbyss)) {
        // Dramatic generated hero art backdrop
        AsyncImage(
            model = R.drawable.img_menu_hero_1798451539521,
            contentDescription = "Commercial jet soaring over sunlit clouds and mountains",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // Rich diagonal cockpit gradient scrim for sharp legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.0f to CockpitAbyss.copy(alpha = 0.94f),
                            0.55f to CockpitAbyss.copy(alpha = 0.72f),
                            1.0f to CockpitAbyss.copy(alpha = 0.42f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Top bar: Brand + Pilot stats
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = "AEROWORLD 3D",
                        color = InstrumentWhite,
                        fontFamily = DisplayFontFamily,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                    Text(
                        text = "${selectedAc.displayName}  •  ${selectedDep.code} → ${selectedArr.code}  •  $saveStatus",
                        color = SkyCyan,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatBadge("LVL $level", SkyCyan)
                    StatBadge("${saveData.xp} XP", StatusGreen)
                    StatBadge("${saveData.coins} CR", CautionAmber)
                    IconButton(
                        onClick = { onNavigate(AppScreen.SETTINGS) },
                        modifier = Modifier
                            .background(CockpitSurface.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                            .border(1.dp, CockpitBorder, RoundedCornerShape(10.dp))
                            .testTag("open_settings")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = InstrumentWhite)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Left column: Primary playable modes grid
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1.55f).fillMaxHeight()
                ) {
                    items(primaryTiles) { tile ->
                        Surface(
                            color = CockpitSurface.copy(alpha = 0.86f),
                            shape = RoundedCornerShape(14.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, tile.accent.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .height(84.dp)
                                .clickable(onClick = tile.onClick)
                                .testTag(tile.tag)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(tile.accent.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                ) {
                                    Icon(tile.icon, contentDescription = tile.title, tint = tile.accent, modifier = Modifier.size(22.dp))
                                }
                                Column {
                                    Text(tile.title, color = InstrumentWhite, fontFamily = DisplayFontFamily, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text(tile.subtitle, color = InstrumentMuted, fontSize = 10.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Right column: Fleet Hangar, Route Planner & Launch CTA
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                    Surface(
                        color = CockpitSurface.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, CockpitBorder),
                        modifier = Modifier.fillMaxWidth().clickable { onNavigate(AppScreen.HANGAR) }.testTag("open_hangar")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                            Icon(Icons.Rounded.Airlines, contentDescription = null, tint = SkyCyan, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("HANGAR & FLEET", color = SkyCyan, fontFamily = DisplayFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("${selectedAc.displayName} • ${GameCatalogData.liveryById(saveData.selectedLiveryId).name}", color = InstrumentWhite, fontSize = 11.sp)
                                Text("6 Airliners • Liveries • Repair", color = InstrumentMuted, fontSize = 10.sp)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = InstrumentMuted)
                        }
                    }

                    Surface(
                        color = CockpitSurface.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, CockpitBorder),
                        modifier = Modifier.fillMaxWidth().clickable { onNavigate(AppScreen.MAP_PLANNER) }.testTag("open_map_planner")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                            Icon(Icons.Rounded.Public, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("AIRPORTS & ROUTE", color = StatusGreen, fontFamily = DisplayFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("${selectedDep.city} → ${selectedArr.city}", color = InstrumentWhite, fontSize = 11.sp)
                                Text("10 Global Hubs • Route Validator", color = InstrumentMuted, fontSize = 10.sp)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = InstrumentMuted)
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    Button(
                        onClick = { onLaunchMode(GameMode.FREE_FLIGHT) },
                        colors = ButtonDefaults.buttonColors(containerColor = SkyCyan, contentColor = CockpitAbyss),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(54.dp).testTag("quick_fly_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("LAUNCH FLIGHT", fontFamily = DisplayFontFamily, fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    }
                    Text(
                        text = "Native OpenGL ES 3.0 Engine • Entertainment Flight Simulator (Offline Ready)",
                        color = InstrumentMuted,
                        fontSize = 9.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatBadge(text: String, color: Color) {
    Surface(
        color = CockpitSurface.copy(alpha = 0.85f),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Text(
            text = text,
            color = color,
            fontFamily = MonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}
