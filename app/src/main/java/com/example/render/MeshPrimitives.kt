package com.example.render

import android.opengl.GLES30
import com.example.core.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.*

/**
 * GPU-backed interleaved mesh (position3, normal3, color3, mat3 = 12 floats / 48 bytes per vertex).
 */
class GlMesh(vertices: FloatArray, val drawMode: Int = GLES30.GL_TRIANGLES) {
    val vertexCount: Int = vertices.size / 12
    private val vao: Int
    private val vbo: Int
    private var disposed = false

    init {
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        vao = vaos[0]
        vbo = vbos[0]

        val buf: FloatBuffer = ByteBuffer
            .allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        buf.put(vertices).position(0)

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.size * 4, buf, GLES30.GL_STATIC_DRAW)

        val stride = 12 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 6 * 4)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 3, GLES30.GL_FLOAT, false, stride, 9 * 4)

        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    fun draw() {
        if (disposed || vertexCount <= 0) return
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawArrays(drawMode, 0, vertexCount)
        GLES30.glBindVertexArray(0)
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        GLES30.glDeleteBuffers(1, intArrayOf(vbo), 0)
        GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
    }
}

data class MatColor(
    val r: Float,
    val g: Float,
    val b: Float,
    val metallic: Float = 0.08f,
    val roughness: Float = 0.55f,
    val emissive: Float = 0f
) {
    companion object {
        fun fromHex(hex: Long, metallic: Float = 0.08f, roughness: Float = 0.55f, emissive: Float = 0f): MatColor {
            val r = ((hex shr 16) and 0xFF) / 255f
            val g = ((hex shr 8) and 0xFF) / 255f
            val b = (hex and 0xFF) / 255f
            return MatColor(r, g, b, metallic, roughness, emissive)
        }
    }
}

/**
 * Procedural geometry sculpting accumulator with smooth-shaded lathe rings,
 * swept airfoil sections, beveled arches, rounded domes, and cylinders.
 */
class MeshAccumulator(initialCapacityFloats: Int = 16384) {
    private var data = FloatArray(initialCapacityFloats)
    private var size = 0

    private fun ensure(extra: Int) {
        if (size + extra > data.size) {
            var next = data.size * 2
            while (next < size + extra) next *= 2
            data = data.copyOf(next)
        }
    }

    fun pushVert(p: Vec3, n: Vec3, c: MatColor) {
        ensure(12)
        val nn = n.normalized(Vec3.UP)
        data[size++] = p.x; data[size++] = p.y; data[size++] = p.z
        data[size++] = nn.x; data[size++] = nn.y; data[size++] = nn.z
        data[size++] = c.r; data[size++] = c.g; data[size++] = c.b
        data[size++] = c.metallic; data[size++] = c.roughness; data[size++] = c.emissive
    }

    fun addTri(a: Vec3, b: Vec3, c: Vec3, col: MatColor, na: Vec3? = null, nb: Vec3? = null, nc: Vec3? = null) {
        val fn = ((b - a).cross(c - a)).normalized(Vec3.UP)
        pushVert(a, na ?: fn, col)
        pushVert(b, nb ?: fn, col)
        pushVert(c, nc ?: fn, col)
    }

    fun addQuad(a: Vec3, b: Vec3, c: Vec3, d: Vec3, col: MatColor, na: Vec3? = null, nb: Vec3? = null, nc: Vec3? = null, nd: Vec3? = null) {
        addTri(a, b, c, col, na, nb, nc)
        addTri(a, c, d, col, na, nc, nd)
    }

    fun addFlatQuad(a: Vec3, b: Vec3, c: Vec3, d: Vec3, n: Vec3, col: MatColor) {
        pushVert(a, n, col); pushVert(b, n, col); pushVert(c, n, col)
        pushVert(a, n, col); pushVert(c, n, col); pushVert(d, n, col)
    }

    /** Oriented box helper strictly for structural trim/runway markings/rails/struts (never final characters/aircraft/cars). */
    fun addBox(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, col: MatColor) {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        val p000 = Vec3(cx - hx, cy - hy, cz - hz)
        val p100 = Vec3(cx + hx, cy - hy, cz - hz)
        val p110 = Vec3(cx + hx, cy + hy, cz - hz)
        val p010 = Vec3(cx - hx, cy + hy, cz - hz)
        val p001 = Vec3(cx - hx, cy - hy, cz + hz)
        val p101 = Vec3(cx + hx, cy - hy, cz + hz)
        val p111 = Vec3(cx + hx, cy + hy, cz + hz)
        val p011 = Vec3(cx - hx, cy + hy, cz + hz)
        addFlatQuad(p001, p101, p111, p011, Vec3(0f, 0f, 1f), col)   // +Z
        addFlatQuad(p100, p000, p010, p110, Vec3(0f, 0f, -1f), col)  // -Z
        addFlatQuad(p011, p111, p110, p010, Vec3(0f, 1f, 0f), col)   // +Y
        addFlatQuad(p000, p100, p101, p001, Vec3(0f, -1f, 0f), col)  // -Y
        addFlatQuad(p101, p100, p110, p111, Vec3(1f, 0f, 0f), col)   // +X
        addFlatQuad(p000, p001, p011, p010, Vec3(-1f, 0f, 0f), col)  // -X
    }

    /** Smoothly shaded ellipsoid (used for sculpted heads, domes, radar radomes, rounded tires, foliage tufts). */
    fun addEllipsoid(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, segU: Int, segV: Int, col: MatColor) {
        for (iv in 0 until segV) {
            val v0 = -Math.PI.toFloat() * 0.5f + Math.PI.toFloat() * iv / segV
            val v1 = -Math.PI.toFloat() * 0.5f + Math.PI.toFloat() * (iv + 1) / segV
            for (iu in 0 until segU) {
                val u0 = (Math.PI * 2.0).toFloat() * iu / segU
                val u1 = (Math.PI * 2.0).toFloat() * (iu + 1) / segU

                fun pt(u: Float, v: Float): Pair<Vec3, Vec3> {
                    val cv = cos(v); val sv = sin(v)
                    val cu = cos(u); val su = sin(u)
                    val nx = cv * cu; val ny = sv; val nz = cv * su
                    return Vec3(cx + nx * rx, cy + ny * ry, cz + nz * rz) to
                        Vec3(nx / rx.coerceAtLeast(1e-4f), ny / ry.coerceAtLeast(1e-4f), nz / rz.coerceAtLeast(1e-4f)).normalized()
                }
                val (a, na) = pt(u0, v0)
                val (b, nb) = pt(u1, v0)
                val (c, nc) = pt(u1, v1)
                val (d, nd) = pt(u0, v1)
                addQuad(a, d, c, b, col, na, nd, nc, nb)
            }
        }
    }

    /** Smooth cylinder/frustum aligned along Y axis. */
    fun addCylinderY(cx: Float, y0: Float, y1: Float, cz: Float, r0: Float, r1: Float, segs: Int, col: MatColor, capTop: Boolean = true, capBot: Boolean = true) {
        val slope = (r0 - r1) / (y1 - y0).coerceAtLeast(1e-4f)
        for (i in 0 until segs) {
            val a0 = (Math.PI * 2.0).toFloat() * i / segs
            val a1 = (Math.PI * 2.0).toFloat() * (i + 1) / segs
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val p00 = Vec3(cx + c0 * r0, y0, cz + s0 * r0)
            val p10 = Vec3(cx + c1 * r0, y0, cz + s1 * r0)
            val p11 = Vec3(cx + c1 * r1, y1, cz + s1 * r1)
            val p01 = Vec3(cx + c0 * r1, y1, cz + s0 * r1)
            val n0 = Vec3(c0, slope, s0).normalized()
            val n1 = Vec3(c1, slope, s1).normalized()
            addQuad(p00, p01, p11, p10, col, n0, n0, n1, n1)
            if (capTop && r1 > 0.001f) addTri(Vec3(cx, y1, cz), p11, p01, col, Vec3.UP, Vec3.UP, Vec3.UP)
            if (capBot && r0 > 0.001f) addTri(Vec3(cx, y0, cz), p00, p10, col, Vec3(0f, -1f, 0f), Vec3(0f, -1f, 0f), Vec3(0f, -1f, 0f))
        }
    }

    /** Smooth cylinder/frustum aligned along X axis (wheels/axles/wingspins). */
    fun addCylinderX(x0: Float, x1: Float, cy: Float, cz: Float, r0: Float, r1: Float, segs: Int, col: MatColor, capEnds: Boolean = true) {
        val slope = (r0 - r1) / (x1 - x0).coerceAtLeast(1e-4f)
        for (i in 0 until segs) {
            val a0 = (Math.PI * 2.0).toFloat() * i / segs
            val a1 = (Math.PI * 2.0).toFloat() * (i + 1) / segs
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val p00 = Vec3(x0, cy + c0 * r0, cz + s0 * r0)
            val p10 = Vec3(x0, cy + c1 * r0, cz + s1 * r0)
            val p11 = Vec3(x1, cy + c1 * r1, cz + s1 * r1)
            val p01 = Vec3(x1, cy + c0 * r1, cz + s0 * r1)
            val n0 = Vec3(slope, c0, s0).normalized()
            val n1 = Vec3(slope, c1, s1).normalized()
            addQuad(p00, p10, p11, p01, col, n0, n1, n1, n0)
            if (capEnds && r1 > 0.001f) addTri(Vec3(x1, cy, cz), p01, p11, col, Vec3.RIGHT, Vec3.RIGHT, Vec3.RIGHT)
            if (capEnds && r0 > 0.001f) addTri(Vec3(x0, cy, cz), p10, p00, col, Vec3(-1f, 0f, 0f), Vec3(-1f, 0f, 0f), Vec3(-1f, 0f, 0f))
        }
    }

    /** Smooth cylinder/nacelle along Z axis (fuselage rings, engine cowlings, tank bodies). */
    fun addCylinderZ(cx: Float, cy: Float, z0: Float, z1: Float, r0: Float, r1: Float, segs: Int, col: MatColor, capFront: Boolean = false, capBack: Boolean = false) {
        val slope = (r0 - r1) / (z1 - z0).coerceAtLeast(1e-4f)
        for (i in 0 until segs) {
            val a0 = (Math.PI * 2.0).toFloat() * i / segs
            val a1 = (Math.PI * 2.0).toFloat() * (i + 1) / segs
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val p00 = Vec3(cx + c0 * r0, cy + s0 * r0, z0)
            val p10 = Vec3(cx + c1 * r0, cy + s1 * r0, z0)
            val p11 = Vec3(cx + c1 * r1, cy + s1 * r1, z1)
            val p01 = Vec3(cx + c0 * r1, cy + s0 * r1, z1)
            val n0 = Vec3(c0, s0, slope).normalized()
            val n1 = Vec3(c1, s1, slope).normalized()
            addQuad(p00, p10, p11, p01, col, n0, n1, n1, n0)
            if (capBack && r1 > 0.001f) addTri(Vec3(cx, cy, z1), p01, p11, col, Vec3(0f, 0f, 1f), Vec3(0f, 0f, 1f), Vec3(0f, 0f, 1f))
            if (capFront && r0 > 0.001f) addTri(Vec3(cx, cy, z0), p10, p00, col, Vec3(0f, 0f, -1f), Vec3(0f, 0f, -1f), Vec3(0f, 0f, -1f))
        }
    }

    /** Lofted hollow annular ring (engine nacelle lip + inner intake duct). */
    fun addHollowNacelleZ(cx: Float, cy: Float, zFront: Float, zBack: Float, rOuterFront: Float, rOuterMid: Float, rOuterBack: Float, rInner: Float, segs: Int, outerCol: MatColor, lipCol: MatColor, innerCol: MatColor) {
        val zMid = (zFront + zBack) * 0.42f
        val zLip = zFront + (zBack - zFront) * 0.09f
        // Chrome intake lip
        addCylinderZ(cx, cy, zFront, zLip, rOuterFront * 0.94f, rOuterFront, segs, lipCol)
        // Outer barrel front->mid
        addCylinderZ(cx, cy, zLip, zMid, rOuterFront, rOuterMid, segs, outerCol)
        // Outer barrel mid->back taper
        addCylinderZ(cx, cy, zMid, zBack, rOuterMid, rOuterBack, segs, outerCol)
        // Inner dark duct wall (inward normals)
        for (i in 0 until segs) {
            val a0 = (Math.PI * 2.0).toFloat() * i / segs
            val a1 = (Math.PI * 2.0).toFloat() * (i + 1) / segs
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val o0 = Vec3(cx + c0 * rOuterFront * 0.94f, cy + s0 * rOuterFront * 0.94f, zFront)
            val o1 = Vec3(cx + c1 * rOuterFront * 0.94f, cy + s1 * rOuterFront * 0.94f, zFront)
            val i0 = Vec3(cx + c0 * rInner, cy + s0 * rInner, zFront + 0.12f)
            val i1 = Vec3(cx + c1 * rInner, cy + s1 * rInner, zFront + 0.12f)
            val b0 = Vec3(cx + c0 * rInner, cy + s0 * rInner, zBack - 0.15f)
            val b1 = Vec3(cx + c1 * rInner, cy + s1 * rInner, zBack - 0.15f)
            addQuad(o0, i0, i1, o1, lipCol, Vec3(0f, 0f, -1f), Vec3(0f, 0f, -1f), Vec3(0f, 0f, -1f), Vec3(0f, 0f, -1f))
            val nIn0 = Vec3(-c0, -s0, 0f)
            val nIn1 = Vec3(-c1, -s1, 0f)
            addQuad(i0, b0, b1, i1, innerCol, nIn0, nIn0, nIn1, nIn1)
        }
        // Exhaust tail cone
        addCylinderZ(cx, cy, zBack - 0.2f, zBack + (zBack - zFront) * 0.24f, rInner * 0.65f, 0.08f, 12, innerCol, capBack = true)
    }

    /** Lofted airfoil-section wing panel between root and tip stations (supports sweep, dihedral, taper). */
    fun addAirfoilWing(
        rootX: Float, rootY: Float, rootZ: Float, rootChord: Float, rootThick: Float,
        tipX: Float, tipY: Float, tipZ: Float, tipChord: Float, tipThick: Float,
        colTop: MatColor, colBot: MatColor,
        segmentsChord: Int = 10
    ) {
        val profile = ArrayList<Pair<Float, Float>>(segmentsChord * 2 + 1)
        // Upper camber from trailing (1) to leading (0)
        for (i in segmentsChord downTo 0) {
            val u = i.toFloat() / segmentsChord
            val yt = 5f * (0.2969f * sqrt(u) - 0.1260f * u - 0.3516f * u * u + 0.2843f * u.pow(3) - 0.1036f * u.pow(4))
            val yc = 0.03f * sin(u * Math.PI.toFloat())
            profile.add(u to (yc + yt))
        }
        // Lower surface from leading (0) to trailing (1)
        for (i in 1..segmentsChord) {
            val u = i.toFloat() / segmentsChord
            val yt = 5f * (0.2969f * sqrt(u) - 0.1260f * u - 0.3516f * u * u + 0.2843f * u.pow(3) - 0.1036f * u.pow(4))
            val yc = 0.03f * sin(u * Math.PI.toFloat())
            profile.add(u to (yc - yt * 0.72f))
        }

        val flip = tipX < rootX
        for (i in 0 until profile.size - 1) {
            val (u0, y0) = profile[i]
            val (u1, y1) = profile[i + 1]
            val r0 = Vec3(rootX, rootY + y0 * rootThick, rootZ + (u0 - 0.35f) * rootChord)
            val r1 = Vec3(rootX, rootY + y1 * rootThick, rootZ + (u1 - 0.35f) * rootChord)
            val t0 = Vec3(tipX, tipY + y0 * tipThick, tipZ + (u0 - 0.35f) * tipChord)
            val t1 = Vec3(tipX, tipY + y1 * tipThick, tipZ + (u1 - 0.35f) * tipChord)
            val isUpper = i < segmentsChord
            val col = if (isUpper) colTop else colBot
            if (!flip) addQuad(r0, t0, t1, r1, col) else addQuad(r0, r1, t1, t0, col)
        }
        // Tip cap
        val tCenter = Vec3(tipX, tipY, tipZ + tipChord * 0.15f)
        for (i in 0 until profile.size - 1) {
            val (u0, y0) = profile[i]
            val (u1, y1) = profile[i + 1]
            val t0 = Vec3(tipX, tipY + y0 * tipThick, tipZ + (u0 - 0.35f) * tipChord)
            val t1 = Vec3(tipX, tipY + y1 * tipThick, tipZ + (u1 - 0.35f) * tipChord)
            val n = if (!flip) Vec3.RIGHT else Vec3(-1f, 0f, 0f)
            if (!flip) addTri(tCenter, t1, t0, colTop, n, n, n) else addTri(tCenter, t0, t1, colTop, n, n, n)
        }
    }

    /** Swept vertical tail fin with airfoil thickness. */
    fun addVerticalStabilizer(
        baseY: Float, baseZ: Float, baseChord: Float,
        topY: Float, topZ: Float, topChord: Float,
        halfThickBase: Float, halfThickTop: Float, col: MatColor
    ) {
        val bLead = Vec3(0f, baseY, baseZ - baseChord * 0.5f)
        val bMidL = Vec3(-halfThickBase, baseY, baseZ - baseChord * 0.1f)
        val bMidR = Vec3(halfThickBase, baseY, baseZ - baseChord * 0.1f)
        val bTail = Vec3(0f, baseY, baseZ + baseChord * 0.5f)

        val tLead = Vec3(0f, topY, topZ - topChord * 0.5f)
        val tMidL = Vec3(-halfThickTop, topY, topZ - topChord * 0.1f)
        val tMidR = Vec3(halfThickTop, topY, topZ - topChord * 0.1f)
        val tTail = Vec3(0f, topY, topZ + topChord * 0.5f)

        addQuad(bLead, tLead, tMidL, bMidL, col)
        addQuad(bMidL, tMidL, tTail, bTail, col)
        addQuad(bLead, bMidR, tMidR, tLead, col)
        addQuad(bMidR, bTail, tTail, tMidR, col)
        addQuad(tLead, tMidR, tTail, tMidL, col)
    }

    fun build(drawMode: Int = GLES30.GL_TRIANGLES): GlMesh = GlMesh(data.copyOf(size), drawMode)
    fun toFloatArray(): FloatArray = data.copyOf(size)
}
