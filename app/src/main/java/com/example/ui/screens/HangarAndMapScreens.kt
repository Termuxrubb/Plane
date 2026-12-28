package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.*
import com.example.data.GameCatalog
import com.example.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun HangarScreen(
    saveData: SaveDataV1,
    onSelectAircraft: (String) -> Unit,
    onSelectLivery: (String) -> Unit,
    onSelectOutfit: (String) -> Unit,
    onRepairAircraft: (String, Int) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val sel = GameCatalogData.aircraftById(saveData.selectedAircraftId)
    val cond = saveData.aircraftConditions[sel.id] ?: AircraftCondition()
    val repairCost = ((100f - cond.minHealthPct) * 8f).roundToInt().coerceAtLeast(if (cond.needsInspection) 120 else 0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(14.dp)
    ) {
        SubScreenTopBar("HANGAR, FLEET & MAINTENANCE", "${saveData.coins} CR", onBack)
        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
            // Left: Fleet list
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                items(GameCatalogData.aircraftFleet) { ac ->
                    val isSel = ac.id == sel.id
                    val acCond = saveData.aircraftConditions[ac.id] ?: AircraftCondition()
                    Surface(
                        color = if (isSel) CockpitSurfaceElevated else CockpitSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (isSel) SkyCyan else CockpitBorder),
                        modifier = Modifier.fillMaxWidth().clickable { onSelectAircraft(ac.id) }.testTag("ac_${ac.id}")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                            Icon(Icons.Rounded.Flight, contentDescription = null, tint = if (isSel) SkyCyan else InstrumentMuted)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ac.displayName, color = InstrumentWhite, fontFamily = DisplayFontFamily, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text("${ac.category} • ${ac.engineCount} Engines • ${ac.passengerCapacity} PAX", color = InstrumentMuted, fontSize = 10.sp)
                            }
                            if (acCond.groundedForMaintenance) {
                                Text("HOLD", color = CriticalRed, fontFamily = MonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            } else {
                                Text("${acCond.minHealthPct.roundToInt()}%", color = StatusGreen, fontFamily = MonoFontFamily, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }

            // Right: Selected Aircraft specs, fictional liveries, outfits & maintenance bay
            Surface(
                color = CockpitSurface,
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, CockpitBorder),
                modifier = Modifier.weight(1.3f).fillMaxHeight()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    Text(sel.displayName, color = SkyCyan, fontFamily = DisplayFontFamily, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(sel.description, color = InstrumentMuted, fontSize = 12.sp)

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        SpecChip("SPAN", "${sel.wingspan.toInt()}m", Modifier.weight(1f))
                        SpecChip("LENGTH", "${sel.fuselageLength.toInt()}m", Modifier.weight(1f))
                        SpecChip("CRUISE", "${sel.cruiseSpeedKnots.toInt()}kt", Modifier.weight(1f))
                        SpecChip("MIN RWY", "${sel.minRunwayLengthM.toInt()}m", Modifier.weight(1f))
                    }

                    Text("FICTIONAL LIVERY", color = InstrumentMuted, fontFamily = DisplayFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(GameCatalogData.liveries) { liv ->
                            val isSel = liv.id == saveData.selectedLiveryId
                            Surface(
                                color = if (isSel) CockpitSurfaceElevated else CockpitAbyss,
                                shape = RoundedCornerShape(10.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, if (isSel) SkyCyan else CockpitBorder),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).clickable { onSelectLivery(liv.id) }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Box(Modifier.size(16.dp).clip(CircleShape).background(Color(liv.accentHex)))
                                    Spacer(Modifier.width(6.dp))
                                    Text(liv.name, color = InstrumentWhite, fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    Text("PILOT / EXPLORER OUTFIT (3D CHARACTER)", color = InstrumentMuted, fontFamily = DisplayFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PlayerOutfit.entries) { outfit ->
                            val isSel = outfit.id == saveData.selectedOutfitId
                            Surface(
                                color = if (isSel) CockpitSurfaceElevated else CockpitAbyss,
                                shape = RoundedCornerShape(10.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, if (isSel) StatusGreen else CockpitBorder),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).clickable { onSelectOutfit(outfit.id) }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Box(Modifier.size(14.dp).clip(CircleShape).background(Color(outfit.shirtHex)))
                                    Spacer(Modifier.width(6.dp))
                                    Text(outfit.label, color = InstrumentWhite, fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = CockpitBorder)
                    Text("AIRCRAFT CONDITION (GAME MANAGEMENT)", color = CautionAmber, fontFamily = DisplayFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    ConditionBar("Airframe", cond.airframePct)
                    ConditionBar("Engines", cond.enginePct)
                    ConditionBar("Hydraulics", cond.hydraulicsPct)

                    Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (cond.groundedForMaintenance) "Grounded — inspection required" else "Airworthy for missions",
                            color = if (cond.groundedForMaintenance) CriticalRed else StatusGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Button(
                            onClick = { onRepairAircraft(sel.id, repairCost) },
                            enabled = repairCost > 0 && saveData.coins >= repairCost,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(if (repairCost > 0) "Inspect & Repair ($repairCost CR)" else "100% Ready")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MapPlannerScreen(
    saveData: SaveDataV1,
    onSetRoute: (dep: String, arr: String) -> Unit,
    onLaunchRoute: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var query by remember { mutableStateOf("") }
    var selectingDep by remember { mutableStateOf(false) }
    val ac = GameCatalogData.aircraftById(saveData.selectedAircraftId)
    val validation = GameCatalogData.validateRoute(saveData.selectedDepCode, saveData.selectedArrCode, ac)
    val dep = GameCatalogData.airportByCode(saveData.selectedDepCode)
    val arr = GameCatalogData.airportByCode(saveData.selectedArrCode)

    val filtered = remember(query) {
        if (query.isBlank()) GameCatalogData.airports
        else GameCatalogData.airports.filter {
            it.code.contains(query, true) || it.name.contains(query, true) || it.city.contains(query, true) || it.country.contains(query, true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(14.dp)
    ) {
        SubScreenTopBar("GLOBAL AIRPORT MAP & ROUTE PLANNER", "${ac.displayName}", onBack)
        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
            // Left: Search & Airport picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = selectingDep, onClick = { selectingDep = true }, label = { Text("DEP: ${dep.code}") })
                    FilterChip(selected = !selectingDep, onClick = { selectingDep = false }, label = { Text("ARR: ${arr.code}") })
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search code or city…", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(filtered) { ap ->
                        val isDep = ap.code == dep.code
                        val isArr = ap.code == arr.code
                        Surface(
                            color = if (isDep || isArr) CockpitSurfaceElevated else CockpitSurface,
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (isDep) SkyCyan else if (isArr) MagentaNav else CockpitBorder),
                            modifier = Modifier.fillMaxWidth().clickable {
                                if (selectingDep) onSetRoute(ap.code, arr.code) else onSetRoute(dep.code, ap.code)
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                                Text(ap.code, color = if (isDep) SkyCyan else if (isArr) MagentaNav else InstrumentWhite, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${ap.city}, ${ap.country}", color = InstrumentWhite, fontSize = 12.sp)
                                    Text("RWY ${ap.runwayId} • ${ap.runwayLengthM.toInt()}m • ${ap.defaultWeather.label}", color = InstrumentMuted, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }

            // Right: Stylized World Route Preview Canvas + Validation
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1.25f)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CockpitAbyss)
                        .border(1.dp, CockpitBorder, RoundedCornerShape(14.dp))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                        fun toPt(lat: Double, lon: Double): Offset {
                            val x = ((lon + 180.0) / 360.0).toFloat() * size.width
                            val y = ((90.0 - lat) / 180.0).toFloat() * size.height
                            return Offset(x, y)
                        }
                        // Latitude/Longitude graticule
                        for (gx in 1..5) drawLine(CockpitBorder.copy(alpha = 0.35f), Offset(size.width * gx / 6f, 0f), Offset(size.width * gx / 6f, size.height))
                        for (gy in 1..3) drawLine(CockpitBorder.copy(alpha = 0.35f), Offset(0f, size.height * gy / 4f), Offset(size.width, size.height * gy / 4f))

                        val pDep = toPt(dep.lat, dep.lon)
                        val pArr = toPt(arr.lat, arr.lon)
                        drawLine(
                            color = MagentaNav,
                            start = pDep,
                            end = pArr,
                            strokeWidth = 3f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                        )
                        GameCatalogData.airports.forEach { ap ->
                            val pt = toPt(ap.lat, ap.lon)
                            val col = when (ap.code) {
                                dep.code -> SkyCyan
                                arr.code -> MagentaNav
                                else -> InstrumentMuted.copy(alpha = 0.7f)
                            }
                            drawCircle(col, radius = if (ap.code == dep.code || ap.code == arr.code) 8f else 4f, center = pt)
                        }
                    }
                    Text(
                        "Approximate Game Route Preview (not live flight data)",
                        color = InstrumentMuted,
                        fontSize = 9.sp,
                        modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                    )
                }

                Surface(
                    color = CockpitSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (validation.valid) StatusGreen else CriticalRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(validation.message, color = if (validation.valid) StatusGreen else CriticalRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        validation.warning?.let { Text(it, color = CautionAmber, fontSize = 10.sp) }
                        Text("Runway note: All airport layouts are approximate game-generated representations.", color = InstrumentMuted, fontSize = 9.sp)
                    }
                }
                Button(
                    onClick = onLaunchRoute,
                    enabled = validation.valid,
                    colors = ButtonDefaults.buttonColors(containerColor = SkyCyan, contentColor = CockpitAbyss),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("START GATE-TO-GATE (${dep.code} → ${arr.code})", fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun CareerMissionsScreen(
    saveData: SaveDataV1,
    onStartMission: (MissionSpec) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(14.dp)
    ) {
        SubScreenTopBar("CAREER MISSIONS & SCENARIOS", "${saveData.completedMissionIds.size}/${GameCatalog.missions.size} DONE", onBack)
        Spacer(Modifier.height(10.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(GameCatalog.missions) { m ->
                val done = saveData.completedMissionIds.contains(m.id)
                Surface(
                    color = CockpitSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (done) StatusGreen else if (m.emergencyNote != null) CautionAmber else CockpitBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(m.category.uppercase(), color = if (m.emergencyNote != null) CautionAmber else SkyCyan, fontFamily = MonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text("${m.depCode} → ${m.arrCode}", color = InstrumentWhite, fontFamily = MonoFontFamily, fontSize = 10.sp)
                                if (done) Text("COMPLETED", color = StatusGreen, fontFamily = MonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(m.title, color = InstrumentWhite, fontFamily = DisplayFontFamily, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(m.subtitle, color = InstrumentMuted, fontSize = 11.sp)
                            Text("+${m.rewardXp} XP • +${m.rewardCoins} CR • ${m.weather.label} • ${m.timeOfDay.label}", color = StatusGreen, fontFamily = MonoFontFamily, fontSize = 10.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Button(
                            onClick = { onStartMission(m) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(if (done) "Replay" else "Fly")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReplayListScreen(
    saveData: SaveDataV1,
    onPlayReplay: (FlightRecord) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(14.dp)
    ) {
        SubScreenTopBar("FLIGHT HISTORY & REPLAYS", "${saveData.flightHistory.size} RECORDS", onBack)
        Spacer(Modifier.height(10.dp))

        if (saveData.flightHistory.isEmpty()) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.FlightLand, contentDescription = null, tint = InstrumentMuted, modifier = Modifier.size(48.dp))
                    Text("No saved flights yet.", color = InstrumentWhite, fontFamily = DisplayFontFamily, fontSize = 18.sp)
                    Text("Complete a flight from departure to destination to record a replay.", color = InstrumentMuted, fontSize = 12.sp)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(saveData.flightHistory) { rec ->
                    Surface(
                        color = CockpitSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, CockpitBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${rec.depCode} → ${rec.arrCode}  •  ${GameCatalogData.aircraftById(rec.aircraftId).displayName}", color = InstrumentWhite, fontFamily = DisplayFontFamily, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text("${rec.grade} (${rec.landingFpm.roundToInt()} FPM) • ${rec.durationSec.roundToInt()}s • ${rec.frames.size} frames", color = InstrumentMuted, fontFamily = MonoFontFamily, fontSize = 10.sp)
                            }
                            Button(
                                onClick = { onPlayReplay(rec) },
                                enabled = rec.frames.isNotEmpty(),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("Watch")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SubScreenTopBar(title: String, trailing: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .background(CockpitSurface, RoundedCornerShape(10.dp))
                .border(1.dp, CockpitBorder, RoundedCornerShape(10.dp))
                .testTag("back_button")
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = InstrumentWhite)
        }
        Spacer(Modifier.width(12.dp))
        Text(title, color = InstrumentWhite, fontFamily = DisplayFontFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text(trailing, color = SkyCyan, fontFamily = MonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SpecChip(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .background(CockpitAbyss, RoundedCornerShape(8.dp))
            .border(1.dp, CockpitBorder, RoundedCornerShape(8.dp))
            .padding(vertical = 6.dp)
    ) {
        Text(label, color = InstrumentMuted, fontFamily = MonoFontFamily, fontSize = 9.sp)
        Text(value, color = InstrumentWhite, fontFamily = MonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ConditionBar(label: String, pct: Float) {
    val col = when {
        pct < 40f -> CriticalRed
        pct < 70f -> CautionAmber
        else -> StatusGreen
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = InstrumentMuted, fontSize = 11.sp, modifier = Modifier.width(74.dp))
        LinearProgressIndicator(progress = { (pct / 100f).coerceIn(0f, 1f) }, color = col, trackColor = CockpitBorder, modifier = Modifier.weight(1f).height(8.dp))
        Text("${pct.roundToInt()}%", color = col, fontFamily = MonoFontFamily, fontSize = 10.sp, modifier = Modifier.width(34.dp))
    }
}
