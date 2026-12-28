package com.example.core

import kotlin.math.*

/**
 * Coordinate Convention (single source of truth across simulation, physics, camera, and OpenGL ES):
 * - Right-handed, Y-up:
 *   - +X = East / Right wing (local)
 *   - +Y = Up
 *   - -Z = North / Aircraft nose forward (at heading = 0 rad)
 * - Units: meters (m), meters/second (m/s), seconds (s), kilograms (kg), Newtons (N).
 * - Internal angles: radians (rad). Convert to degrees only at HUD/UI/ATC display boundaries.
 */
data class Vec3(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    operator fun div(s: Float): Vec3 = if (abs(s) > 1e-6f) Vec3(x / s, y / s, z / s) else ZERO

    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )

    fun lengthSq(): Float = x * x + y * y + z * z
    fun length(): Float = sqrt(lengthSq().coerceAtLeast(0f))
    fun normalized(fallback: Vec3 = FORWARD): Vec3 {
        val len = length()
        return if (len.isFinite() && len > 1e-5f) Vec3(x / len, y / len, z / len) else fallback
    }

    fun isFinite(): Boolean = x.isFinite() && y.isFinite() && z.isFinite()
    fun sanitized(fallback: Vec3 = ZERO): Vec3 = if (isFinite()) this else fallback

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
        val UP = Vec3(0f, 1f, 0f)
        val FORWARD = Vec3(0f, 0f, -1f)
        val RIGHT = Vec3(1f, 0f, 0f)
    }
}

object MathUtil {
    const val PI_F = Math.PI.toFloat()
    const val TWO_PI = (Math.PI * 2.0).toFloat()
    const val DEG_TO_RAD = (Math.PI / 180.0).toFloat()
    const val RAD_TO_DEG = (180.0 / Math.PI).toFloat()

    // Aviation conversion constants (display boundaries)
    const val MPS_TO_KNOTS = 1.943844f
    const val KNOTS_TO_MPS = 0.514444f
    const val METERS_TO_FEET = 3.28084f
    const val MPS_TO_FPM = 196.8504f

    fun clampFinite(v: Float, min: Float, max: Float, fallback: Float = min): Float {
        if (!v.isFinite()) return fallback
        return v.coerceIn(min, max)
    }

    fun lerp(a: Float, b: Float, t: Float): Float {
        val ct = clampFinite(t, 0f, 1f, 0f)
        return a + (b - a) * ct
    }

    fun lerpVec3(a: Vec3, b: Vec3, t: Float): Vec3 = Vec3(
        lerp(a.x, b.x, t),
        lerp(a.y, b.y, t),
        lerp(a.z, b.z, t)
    )

    fun wrapAngleRad(angle: Float): Float {
        if (!angle.isFinite()) return 0f
        var a = angle % TWO_PI
        if (a > PI_F) a -= TWO_PI
        if (a < -PI_F) a += TWO_PI
        return a
    }

    fun lerpAngleRad(a: Float, b: Float, t: Float): Float {
        val diff = wrapAngleRad(b - a)
        return wrapAngleRad(a + diff * clampFinite(t, 0f, 1f, 0f))
    }

    fun headingRadToCompassDeg(headingRad: Float): Float {
        var deg = -headingRad * RAD_TO_DEG
        deg %= 360f
        if (deg < 0f) deg += 360f
        return deg
    }

    fun forwardFromEuler(yaw: Float, pitch: Float): Vec3 {
        val cp = cos(pitch)
        val sp = sin(pitch)
        val cy = cos(yaw)
        val sy = sin(yaw)
        return Vec3(-sy * cp, sp, -cy * cp).normalized()
    }

    fun rotateLocalToWorld(local: Vec3, yaw: Float, pitch: Float, roll: Float): Vec3 {
        // Apply roll (Z), then pitch (X), then yaw (Y) — matches aircraft renderer transform order
        val cr = cos(roll); val sr = sin(roll)
        val x1 = local.x * cr - local.y * sr
        val y1 = local.x * sr + local.y * cr
        val z1 = local.z

        val cp = cos(pitch); val sp = sin(pitch)
        val x2 = x1
        val y2 = y1 * cp - z1 * sp
        val z2 = y1 * sp + z1 * cp

        val cy = cos(yaw); val sy = sin(yaw)
        val x3 = x2 * cy + z2 * sy
        val y3 = y2
        val z3 = -x2 * sy + z2 * cy
        return Vec3(x3, y3, z3)
    }

    fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = clampFinite((x - edge0) / (edge1 - edge0).coerceAtLeast(1e-5f), 0f, 1f, 0f)
        return t * t * (3f - 2f * t)
    }

    fun hash2D(ix: Int, iz: Int): Float {
        var n = ix * 374761393 + iz * 668265263
        n = (n xor (n shr 13)) * 1274126177
        n = n xor (n shr 16)
        return (n and 0x7fffffff).toFloat() / 0x7fffffff.toFloat()
    }

    fun valueNoise2D(x: Float, z: Float): Float {
        val ix = floor(x).toInt()
        val iz = floor(z).toInt()
        val fx = x - ix
        val fz = z - iz
        val ux = fx * fx * (3f - 2f * fx)
        val uz = fz * fz * (3f - 2f * fz)
        val a = hash2D(ix, iz)
        val b = hash2D(ix + 1, iz)
        val c = hash2D(ix, iz + 1)
        val d = hash2D(ix + 1, iz + 1)
        return lerp(lerp(a, b, ux), lerp(c, d, ux), uz)
    }

    fun fbm2D(x: Float, z: Float, octaves: Int = 4): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1f
        var norm = 0f
        for (i in 0 until octaves) {
            sum += valueNoise2D(x * freq, z * freq) * amp
            norm += amp
            amp *= 0.5f
            freq *= 2.03f
        }
        return if (norm > 0f) sum / norm else 0f
    }

    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2.0)
        return 2.0 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lon2 - lon1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        var brg = Math.toDegrees(atan2(y, x))
        brg = (brg + 360.0) % 360.0
        return brg.toFloat()
    }
}

/**
 * Allocation-light column-major 4x4 matrix utility matching OpenGL ES conventions.
 */
object Mat4Util {
    fun identity(out: FloatArray = FloatArray(16)): FloatArray {
        out.fill(0f)
        out[0] = 1f; out[5] = 1f; out[10] = 1f; out[15] = 1f
        return out
    }

    fun perspective(out: FloatArray, fovYRad: Float, aspect: Float, near: Float, far: Float) {
        val f = 1f / tan(fovYRad * 0.5f).coerceAtLeast(1e-4f)
        val safeAspect = aspect.coerceAtLeast(0.1f)
        out.fill(0f)
        out[0] = f / safeAspect
        out[5] = f
        out[10] = (far + near) / (near - far)
        out[11] = -1f
        out[14] = (2f * far * near) / (near - far)
    }

    fun lookAt(out: FloatArray, eye: Vec3, center: Vec3, up: Vec3) {
        val f = (center - eye).normalized(Vec3.FORWARD)
        val s = f.cross(up.normalized(Vec3.UP)).normalized(Vec3.RIGHT)
        val u = s.cross(f)

        out[0] = s.x;  out[4] = s.y;  out[8]  = s.z;  out[12] = -s.dot(eye)
        out[1] = u.x;  out[5] = u.y;  out[9]  = u.z;  out[13] = -u.dot(eye)
        out[2] = -f.x; out[6] = -f.y; out[10] = -f.z; out[14] = f.dot(eye)
        out[3] = 0f;   out[7] = 0f;   out[11] = 0f;   out[15] = 1f
    }

    fun multiply(out: FloatArray, a: FloatArray, b: FloatArray) {
        val res = FloatArray(16)
        for (c in 0..3) {
            val c4 = c * 4
            for (r in 0..3) {
                res[c4 + r] =
                    a[0 + r] * b[c4 + 0] +
                    a[4 + r] * b[c4 + 1] +
                    a[8 + r] * b[c4 + 2] +
                    a[12 + r] * b[c4 + 3]
            }
        }
        System.arraycopy(res, 0, out, 0, 16)
    }

    fun translate(out: FloatArray, x: Float, y: Float, z: Float) {
        out[12] += out[0] * x + out[4] * y + out[8] * z
        out[13] += out[1] * x + out[5] * y + out[9] * z
        out[14] += out[2] * x + out[6] * y + out[10] * z
        out[15] += out[3] * x + out[7] * y + out[11] * z
    }

    fun scale(out: FloatArray, sx: Float, sy: Float, sz: Float) {
        for (i in 0..3) {
            out[i] *= sx
            out[4 + i] *= sy
            out[8 + i] *= sz
        }
    }

    fun rotateAxis(out: FloatArray, rad: Float, ax: Float, ay: Float, az: Float) {
        val len = sqrt(ax * ax + ay * ay + az * az)
        if (len < 1e-6f) return
        val x = ax / len; val y = ay / len; val z = az / len
        val c = cos(rad); val s = sin(rad); val t = 1f - c
        val r = FloatArray(16)
        r[0] = t * x * x + c;     r[4] = t * x * y - s * z; r[8]  = t * x * z + s * y; r[12] = 0f
        r[1] = t * x * y + s * z; r[5] = t * y * y + c;     r[9]  = t * y * z - s * x; r[13] = 0f
        r[2] = t * x * z - s * y; r[6] = t * y * z + s * x; r[10] = t * z * z + c;     r[14] = 0f
        r[3] = 0f;                r[7] = 0f;                r[11] = 0f;                r[15] = 1f
        multiply(out, out, r)
    }

    fun composeEuler(out: FloatArray, pos: Vec3, yaw: Float, pitch: Float, roll: Float, sx: Float = 1f, sy: Float = 1f, sz: Float = 1f) {
        identity(out)
        translate(out, pos.x, pos.y, pos.z)
        rotateAxis(out, yaw, 0f, 1f, 0f)
        rotateAxis(out, pitch, 1f, 0f, 0f)
        rotateAxis(out, roll, 0f, 0f, 1f)
        if (sx != 1f || sy != 1f || sz != 1f) scale(out, sx, sy, sz)
    }
}
