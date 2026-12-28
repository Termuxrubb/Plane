package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Analog auto-centering virtual joystick tracking its own pointer ID cleanly
 * so simultaneous multi-touch (stick + throttle + camera look) never steals pointers.
 */
@Composable
fun VirtualJoystick(
    label: String,
    size: Dp,
    opacity: Float,
    deadzone: Float = 0.08f,
    onAxisChanged: (x: Float, y: Float) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "virtual_joystick"
) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    val currentCallback by rememberUpdatedState(onAxisChanged)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .alpha(opacity)
            .clip(CircleShape)
            .background(CockpitAbyss.copy(alpha = 0.45f))
            .border(1.5.dp, SkyCyan.copy(alpha = 0.55f), CircleShape)
            .testTag(testTag)
            .pointerInput(size, deadzone) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
                    val maxRadius = (minOf(this.size.width, this.size.height) * 0.40f).coerceAtLeast(10f)

                    fun emit(pos: Offset) {
                        val delta = pos - center
                        val len = hypot(delta.x, delta.y)
                        val clamped = if (len > maxRadius) delta * (maxRadius / len) else delta
                        knob = clamped
                        val nx = (clamped.x / maxRadius).let { if (kotlin.math.abs(it) < deadzone) 0f else it }
                        val ny = (clamped.y / maxRadius).let { if (kotlin.math.abs(it) < deadzone) 0f else it }
                        currentCallback(nx, ny)
                    }

                    emit(down.position)
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (change.pressed) {
                            emit(change.position)
                            change.consume()
                        } else {
                            break
                        }
                    } while (true)

                    knob = Offset.Zero
                    currentCallback(0f, 0f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
            val r = minOf(this.size.width, this.size.height) * 0.40f
            drawCircle(CockpitBorder.copy(alpha = 0.7f), radius = r * 0.52f, center = c, style = Stroke(1.2f))
            drawLine(CockpitBorder, Offset(c.x - r, c.y), Offset(c.x + r, c.y), strokeWidth = 1f)
            drawLine(CockpitBorder, Offset(c.x, c.y - r), Offset(c.x, c.y + r), strokeWidth = 1f)
            drawCircle(SkyCyan.copy(alpha = 0.85f), radius = r * 0.34f, center = c + knob)
            drawCircle(InstrumentWhite, radius = r * 0.14f, center = c + knob)
        }
        Text(
            text = label,
            color = InstrumentMuted,
            fontFamily = MonoFontFamily,
            fontSize = 8.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
        )
    }
}

/**
 * Dedicated camera-look drag pad tracking its own pointer ID without stealing flight controls.
 */
@Composable
fun CameraLookPad(
    size: Dp,
    opacity: Float,
    onDelta: (dx: Float, dy: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val cb by rememberUpdatedState(onDelta)
    var active by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .alpha(opacity)
            .clip(CircleShape)
            .background(if (active) SkyCyan.copy(alpha = 0.22f) else CockpitAbyss.copy(alpha = 0.38f))
            .border(1.dp, if (active) SkyCyan else CockpitBorder, CircleShape)
            .testTag("camera_look_pad")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val id = down.id
                    var prev = down.position
                    active = true
                    do {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == id } ?: break
                        if (!ch.pressed) break
                        val d = ch.position - prev
                        prev = ch.position
                        cb(d.x, d.y)
                        ch.consume()
                    } while (true)
                    active = false
                }
            }
    ) {
        Text("LOOK", color = InstrumentMuted, fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * Vertical Throttle Lever (0–100% or REV indicator) with direct touch scrubbing.
 */
@Composable
fun ThrottleSlider(
    value: Float,
    reverse: Boolean,
    height: Dp,
    opacity: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val cb by rememberUpdatedState(onValueChange)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .width(54.dp)
            .height(height)
            .alpha(opacity)
            .clip(RoundedCornerShape(14.dp))
            .background(CockpitAbyss.copy(alpha = 0.72f))
            .border(1.dp, if (reverse) CautionAmber else CockpitBorder, RoundedCornerShape(14.dp))
            .testTag("throttle_slider")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val id = down.id
                    fun update(y: Float) {
                        val pad = 18f
                        val avail = (this.size.height - pad * 2f).coerceAtLeast(10f)
                        val norm = 1f - ((y - pad) / avail).coerceIn(0f, 1f)
                        cb(norm)
                    }
                    update(down.position.y)
                    do {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == id } ?: break
                        if (!ch.pressed) break
                        update(ch.position.y)
                        ch.consume()
                    } while (true)
                }
            }
    ) {
        val barColor = if (reverse) CautionAmber else if (value > 0.85f) CriticalRed else SkyCyan
        Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 12.dp, horizontal = 10.dp)) {
            val fillH = size.height * value.coerceIn(0f, 1f)
            drawRect(CockpitSurfaceElevated, Offset(size.width * 0.35f, 0f), androidx.compose.ui.geometry.Size(size.width * 0.3f, size.height))
            drawRect(barColor, Offset(size.width * 0.30f, size.height - fillH), androidx.compose.ui.geometry.Size(size.width * 0.4f, fillH))
            val handleY = (size.height - fillH).coerceIn(6f, size.height - 6f)
            drawRoundRect(
                InstrumentWhite,
                topLeft = Offset(0f, handleY - 7f),
                size = androidx.compose.ui.geometry.Size(size.width, 14f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
            )
        }
        Text(
            text = if (reverse) "REV" else "${(value * 100).roundToInt()}%",
            color = if (reverse) CautionAmber else InstrumentWhite,
            fontFamily = MonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 2.dp)
        )
    }
}

/**
 * Compact 48dp-minimum aviation switch chip for gear, flaps, brakes, AP, engines, lights.
 */
@Composable
fun CockpitSwitchButton(
    label: String,
    active: Boolean,
    activeColor: Color = StatusGreen,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (active) activeColor.copy(alpha = 0.24f) else CockpitAbyss.copy(alpha = 0.72f),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (active) activeColor else CockpitBorder),
        modifier = modifier
            .defaultMinSize(minWidth = 52.dp, minHeight = 48.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text(
                text = label,
                color = if (active) activeColor else InstrumentWhite,
                fontFamily = DisplayFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
        }
    }
}
