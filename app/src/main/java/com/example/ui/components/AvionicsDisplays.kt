package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.MathUtil
import com.example.core.SimSnapshot
import com.example.ui.theme.*
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Glass Cockpit Primary Flight Display (PFD) driven directly from the single authoritative SimSnapshot.
 */
@Composable
fun PrimaryFlightDisplay(
    snapshot: SimSnapshot,
    modifier: Modifier = Modifier
) {
    val ac = snapshot.aircraft
    val speedKt = ac.airspeedMps * MathUtil.MPS_TO_KNOTS
    val altFt = ac.altitudeAglM * MathUtil.METERS_TO_FEET
    val vsFpm = ac.verticalSpeedMps * MathUtil.MPS_TO_FPM
    val hdgDeg = MathUtil.headingRadToCompassDeg(ac.yaw)
    val pitchDeg = ac.pitch * MathUtil.RAD_TO_DEG
    val rollDeg = ac.roll * MathUtil.RAD_TO_DEG

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(CockpitAbyss.copy(alpha = 0.86f))
            .border(1.dp, CockpitBorder, RoundedCornerShape(10.dp))
            .padding(4.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f
            val pxPerDeg = h / 46f

            // Horizon clipped center box
            val boxLeft = w * 0.20f
            val boxRight = w * 0.80f
            val boxW = boxRight - boxLeft

            withTransform({
                clipRect(left = boxLeft, top = 8f, right = boxRight, bottom = h - 18f)
                translate(left = cx, top = cy)
                rotate(degrees = rollDeg, pivot = Offset.Zero)
                translate(left = 0f, top = pitchDeg * pxPerDeg)
            }) {
                // Sky & Ground halves
                drawRect(HorizonBlue, topLeft = Offset(-w, -h * 2f), size = Size(w * 2f, h * 2f))
                drawRect(GroundAmber, topLeft = Offset(-w, 0f), size = Size(w * 2f, h * 2f))
                drawLine(Color.White, Offset(-w, 0f), Offset(w, 0f), strokeWidth = 2.2f)

                // Pitch ladder (-20 to +20 deg)
                for (deg in -20..20 step 5) {
                    if (deg == 0) continue
                    val y = -deg * pxPerDeg
                    val halfLen = if (deg % 10 == 0) boxW * 0.22f else boxW * 0.11f
                    drawLine(Color.White.copy(alpha = 0.85f), Offset(-halfLen, y), Offset(halfLen, y), strokeWidth = 1.6f)
                }
            }

            // Fixed aircraft center reference wings
            drawLine(CautionAmber, Offset(cx - 22f, cy), Offset(cx - 7f, cy), strokeWidth = 3f)
            drawLine(CautionAmber, Offset(cx + 7f, cy), Offset(cx + 22f, cy), strokeWidth = 3f)
            drawCircle(CautionAmber, radius = 3.2f, center = Offset(cx, cy))

            // Speed & Altitude tapes
            drawRect(CockpitBackground.copy(alpha = 0.78f), Offset(0f, 0f), Size(boxLeft, h))
            drawRect(CockpitBackground.copy(alpha = 0.78f), Offset(boxRight, 0f), Size(w - boxRight, h))
            drawLine(CockpitBorder, Offset(boxLeft, 0f), Offset(boxLeft, h), strokeWidth = 1.5f)
            drawLine(CockpitBorder, Offset(boxRight, 0f), Offset(boxRight, h), strokeWidth = 1.5f)

            // Bank pointer arc at top
            drawArc(
                Color.White.copy(alpha = 0.65f),
                startAngle = 215f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(cx - h * 0.36f, 12f),
                size = Size(h * 0.72f, h * 0.72f),
                style = Stroke(1.5f)
            )
            // Vertical speed needle
            val vsNorm = (vsFpm / 2500f).coerceIn(-1f, 1f)
            val vsY = cy - vsNorm * (h * 0.36f)
            drawLine(
                if (vsFpm >= 0f) StatusGreen else CautionAmber,
                Offset(w - 5f, cy),
                Offset(w - 5f, vsY),
                strokeWidth = 3.5f
            )
        }

        // Numeric readouts (tabular Mono font)
        Text(
            text = "${speedKt.roundToInt()}",
            color = SkyCyan,
            fontFamily = MonoFontFamily,
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp)
                .background(CockpitAbyss, RoundedCornerShape(3.dp))
                .padding(horizontal = 3.dp, vertical = 1.dp)
        )
        Text(
            text = "${altFt.roundToInt()}",
            color = StatusGreen,
            fontFamily = MonoFontFamily,
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp)
                .background(CockpitAbyss, RoundedCornerShape(3.dp))
                .padding(horizontal = 3.dp, vertical = 1.dp)
        )
        Text(
            text = "HDG ${hdgDeg.roundToInt().toString().padStart(3, '0')}°",
            color = InstrumentWhite,
            fontFamily = MonoFontFamily,
            fontSize = 9.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 2.dp)
        )
        Text(
            text = if (snapshot.controls.autopilotEnabled) "AP ON" else "MAN",
            color = if (snapshot.controls.autopilotEnabled) StatusGreen else InstrumentMuted,
            fontFamily = MonoFontFamily,
            fontSize = 9.sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 2.dp)
        )
    }
}

/**
 * Navigation Display (ND) compass rose with magenta destination bearing marker & distance.
 */
@Composable
fun NavigationDisplay(
    snapshot: SimSnapshot,
    modifier: Modifier = Modifier
) {
    val hdgDeg = MathUtil.headingRadToCompassDeg(snapshot.aircraft.yaw)
    val brgDeg = snapshot.world.bearingToDestDeg
    val relBrgDeg = brgDeg - hdgDeg
    val distKm = snapshot.world.distanceToDestM / 1000f

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(CockpitAbyss.copy(alpha = 0.86f))
            .border(1.dp, CockpitBorder, RoundedCornerShape(10.dp))
            .padding(6.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.54f
            val r = minOf(size.width, size.height) * 0.40f

            // Outer range rings
            drawCircle(CockpitBorder, radius = r, center = Offset(cx, cy), style = Stroke(1.5f))
            drawCircle(CockpitBorder.copy(alpha = 0.55f), radius = r * 0.5f, center = Offset(cx, cy), style = Stroke(1f))

            // Rotating compass ticks
            for (deg in 0 until 360 step 30) {
                val a = (deg - hdgDeg - 90f) * MathUtil.DEG_TO_RAD
                val x0 = cx + cos(a) * (r * 0.85f)
                val y0 = cy + sin(a) * (r * 0.85f)
                val x1 = cx + cos(a) * r
                val y1 = cy + sin(a) * r
                drawLine(Color.White.copy(alpha = 0.5f), Offset(x0, y0), Offset(x1, y1), strokeWidth = 1.4f)
            }

            // Magenta bearing needle & route line to destination airport
            rotate(degrees = relBrgDeg, pivot = Offset(cx, cy)) {
                drawLine(MagentaNav, Offset(cx, cy), Offset(cx, cy - r * 0.94f), strokeWidth = 2.4f)
                val diamond = Path().apply {
                    moveTo(cx, cy - r * 0.96f - 5f)
                    lineTo(cx + 5f, cy - r * 0.96f)
                    lineTo(cx, cy - r * 0.96f + 5f)
                    lineTo(cx - 5f, cy - r * 0.96f)
                    close()
                }
                drawPath(diamond, MagentaNav)
            }

            // Fixed own-aircraft symbol
            drawLine(CautionAmber, Offset(cx - 8f, cy), Offset(cx + 8f, cy), strokeWidth = 2.4f)
            drawLine(CautionAmber, Offset(cx, cy - 9f), Offset(cx, cy + 7f), strokeWidth = 2.4f)
            drawLine(CautionAmber, Offset(cx - 4f, cy + 5f), Offset(cx + 4f, cy + 5f), strokeWidth = 2f)
        }

        Text(
            text = "${snapshot.world.arrCode} ${String.format("%.1f", distKm)}km",
            color = MagentaNav,
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            modifier = Modifier.align(Alignment.TopStart)
        )
        Text(
            text = "${brgDeg.roundToInt()}°",
            color = InstrumentMuted,
            fontFamily = MonoFontFamily,
            fontSize = 9.sp,
            modifier = Modifier.align(Alignment.TopEnd)
        )
    }
}

/**
 * Compact live Mini-Map Radar displaying departure & destination runway axes,
 * route corridor line, and player/aircraft directional marker.
 */
@Composable
fun MiniMapRadar(
    snapshot: SimSnapshot,
    modifier: Modifier = Modifier
) {
    val ac = snapshot.aircraft
    val dest = snapshot.world.destWorldPos
    val maxRange = (kotlin.math.abs(dest.z) * 1.15f).coerceAtLeast(3500f)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(CockpitAbyss.copy(alpha = 0.84f))
            .border(1.dp, SkyCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(6.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f

            fun mapPt(wx: Float, wz: Float): Offset {
                val x = cx + (wx / (maxRange * 0.48f)) * (w * 0.44f)
                val y = h * 0.86f + (wz / maxRange) * (h * 0.72f)
                return Offset(x.coerceIn(6f, w - 6f), y.coerceIn(6f, h - 6f))
            }

            // Corridor dashed-feel line
            val pDep = mapPt(0f, 0f)
            val pArr = mapPt(dest.x, dest.z)
            drawLine(MagentaNav.copy(alpha = 0.65f), pDep, pArr, strokeWidth = 2f)

            // Airport runway markers
            drawCircle(SkyCyan, radius = 4.5f, center = pDep)
            drawCircle(MagentaNav, radius = 5.5f, center = pArr)

            // Player / Aircraft live blip
            val me = mapPt(ac.pos.x, ac.pos.z)
            drawCircle(StatusGreen, radius = 4.5f, center = me)
            val hdgRad = ac.yaw
            val tip = Offset(me.x - sin(hdgRad) * 9f, me.y - cos(hdgRad) * 9f)
            drawLine(StatusGreen, me, tip, strokeWidth = 2.4f)
        }
        Text(
            text = snapshot.world.arrCode,
            color = MagentaNav,
            fontFamily = MonoFontFamily,
            fontSize = 8.sp,
            modifier = Modifier.align(Alignment.TopCenter)
        )
        Text(
            text = snapshot.world.depCode,
            color = SkyCyan,
            fontFamily = MonoFontFamily,
            fontSize = 8.sp,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
