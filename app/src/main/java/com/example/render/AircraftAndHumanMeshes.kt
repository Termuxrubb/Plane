package com.example.render

import com.example.core.*
import kotlin.math.*

/**
 * Multi-part GPU mesh bundle for a single commercial airliner class + livery.
 * Sub-meshes animate independently for spinning turbofan blades, retracting landing gear,
 * flaps, ailerons, elevators, rudder, speedbrake spoilers, and live cockpit yoke & throttle levers.
 */
data class AircraftMeshSet(
    val airframe: GlMesh,
    val gear: GlMesh,
    val fans: GlMesh,
    val flaps: GlMesh,
    val aileronLeft: GlMesh,
    val aileronRight: GlMesh,
    val elevators: GlMesh,
    val rudder: GlMesh,
    val spoilers: GlMesh,
    val cabinInterior: GlMesh,
    val cockpitInterior: GlMesh,
    val yokeLeft: GlMesh,
    val yokeRight: GlMesh,
    val throttleLever: GlMesh,
    // Hinge pivots in aircraft local space for accurate rotation animations
    val aileronLeftPivot: Vec3,
    val aileronRightPivot: Vec3,
    val elevatorPivot: Vec3,
    val rudderPivot: Vec3,
    val spoilerPivot: Vec3,
    val yokeLeftPivot: Vec3,
    val yokeRightPivot: Vec3,
    val throttlePivot: Vec3,
    val spec: AircraftSpec
) {
    fun dispose() {
        airframe.dispose()
        gear.dispose()
        fans.dispose()
        flaps.dispose()
        aileronLeft.dispose()
        aileronRight.dispose()
        elevators.dispose()
        rudder.dispose()
        spoilers.dispose()
        cabinInterior.dispose()
        cockpitInterior.dispose()
        yokeLeft.dispose()
        yokeRight.dispose()
        throttleLever.dispose()
    }
}

/**
 * Articulated human rig meshes (used for player character & passengers — sculpted anatomy, NO boxes/capsules!).
 */
data class HumanRigMeshes(
    val torsoAndHead: GlMesh,
    val armLeft: GlMesh,
    val armRight: GlMesh,
    val legLeft: GlMesh,
    val legRight: GlMesh
) {
    fun dispose() {
        torsoAndHead.dispose()
        armLeft.dispose()
        armRight.dispose()
        legLeft.dispose()
        legRight.dispose()
    }
}

object AircraftAndHumanMeshes {

    fun buildAircraft(spec: AircraftSpec, livery: LiverySpec): AircraftMeshSet {
        val bodyCol = MatColor.fromHex(livery.fuselageHex, metallic = 0.24f, roughness = 0.22f)
        val bellyCol = MatColor.fromHex(livery.bellyHex, metallic = 0.34f, roughness = 0.30f)
        val accentCol = MatColor.fromHex(livery.accentHex, metallic = 0.20f, roughness = 0.22f)
        val tailCol = MatColor.fromHex(livery.tailHex, metallic = 0.20f, roughness = 0.26f)
        val stripeCol = MatColor.fromHex(livery.stripeHex, metallic = 0.26f, roughness = 0.20f)
        val wingTopCol = MatColor(0.86f, 0.89f, 0.92f, metallic = 0.32f, roughness = 0.24f)
        val wingBotCol = MatColor(0.68f, 0.72f, 0.78f, metallic = 0.30f, roughness = 0.30f)
        val leadEdgeCol = MatColor(0.84f, 0.87f, 0.91f, metallic = 0.88f, roughness = 0.16f)
        val chromeCol = MatColor(0.90f, 0.92f, 0.95f, metallic = 0.94f, roughness = 0.12f)
        val darkMetal = MatColor(0.14f, 0.16f, 0.20f, metallic = 0.70f, roughness = 0.38f)
        val titaniumCol = MatColor(0.38f, 0.36f, 0.35f, metallic = 0.82f, roughness = 0.32f)
        val glassCol = MatColor(0.05f, 0.10f, 0.18f, metallic = 0.88f, roughness = 0.06f)
        val frameDark = MatColor(0.10f, 0.12f, 0.15f, metallic = 0.55f, roughness = 0.35f)
        val winGlow = MatColor(0.96f, 0.90f, 0.72f, metallic = 0.10f, roughness = 0.18f, emissive = 0.68f)
        val tyreCol = MatColor(0.09f, 0.09f, 0.10f, metallic = 0.04f, roughness = 0.88f)
        val hubCol = MatColor(0.78f, 0.81f, 0.85f, metallic = 0.86f, roughness = 0.22f)
        val seamCol = MatColor(0.56f, 0.60f, 0.66f, metallic = 0.40f, roughness = 0.48f)

        val airframe = MeshAccumulator(64000)
        val r = spec.fuselageRadius
        val halfL = spec.fuselageLength * 0.5f
        val segs = 32
        val deckScaleY = if (spec.doubleDeck) 1.24f else 1.04f

        // 1. High-resolution Lofted Fuselage (nose radome -> smooth cockpit crown -> barrel -> upswept tail)
        val stations = listOf(
            -1.00f to Triple(0.04f, 0.04f, -0.22f),
            -0.97f to Triple(0.28f, 0.25f, -0.19f),
            -0.92f to Triple(0.54f, 0.50f, -0.14f),
            -0.86f to Triple(0.76f, 0.72f, -0.08f),
            -0.78f to Triple(0.92f, 0.89f, -0.03f),
            -0.70f to Triple(0.99f, 0.97f, 0.00f),
            -0.45f to Triple(1.00f, 1.00f, 0.00f),
            0.00f to Triple(1.00f, 1.00f, 0.00f),
            0.30f to Triple(1.00f, 1.00f, 0.00f),
            0.52f to Triple(0.92f, 0.92f, 0.06f),
            0.70f to Triple(0.71f, 0.73f, 0.16f),
            0.85f to Triple(0.45f, 0.48f, 0.26f),
            0.94f to Triple(0.24f, 0.27f, 0.31f),
            1.00f to Triple(0.10f, 0.13f, 0.34f)
        )

        for (s in 0 until stations.size - 1) {
            val (zf0, tr0) = stations[s]
            val (zf1, tr1) = stations[s + 1]
            val z0 = zf0 * halfL; val z1 = zf1 * halfL
            val rx0 = tr0.first * r; val ry0 = tr0.second * r * deckScaleY; val yo0 = tr0.third * r
            val rx1 = tr1.first * r; val ry1 = tr1.second * r * deckScaleY; val yo1 = tr1.third * r

            for (i in 0 until segs) {
                val a0 = (Math.PI * 2.0).toFloat() * i / segs
                val a1 = (Math.PI * 2.0).toFloat() * (i + 1) / segs
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val midSin = (s0 + s1) * 0.5f
                val midZ = (zf0 + zf1) * 0.5f

                val col = when {
                    midZ < -0.94f -> darkMetal // weather radar nose cone
                    midSin < -0.34f -> bellyCol
                    midSin in -0.34f..-0.22f -> stripeCol
                    midSin in -0.22f..-0.09f -> accentCol
                    midZ > 0.62f -> tailCol
                    else -> bodyCol
                }

                val p00 = Vec3(c0 * rx0, yo0 + s0 * ry0, z0)
                val p10 = Vec3(c1 * rx0, yo0 + s1 * ry0, z0)
                val p11 = Vec3(c1 * rx1, yo1 + s1 * ry1, z1)
                val p01 = Vec3(c0 * rx1, yo1 + s0 * ry1, z1)
                val n0 = Vec3(c0 / rx0.coerceAtLeast(0.05f), s0 / ry0.coerceAtLeast(0.05f), 0f).normalized()
                val n1 = Vec3(c1 / rx1.coerceAtLeast(0.05f), s1 / ry1.coerceAtLeast(0.05f), 0f).normalized()
                airframe.addQuad(p00, p10, p11, p01, col, n0, n1, n1, n0)
            }
        }

        // Radome metallic lightning diverter strips, APU tail exhaust & dorsal/ventral antennas
        airframe.addEllipsoid(0f, -0.22f * r, -halfL, r * 0.14f, r * 0.12f, r * 0.28f, 12, 8, darkMetal)
        airframe.addCylinderZ(0f, 0.34f * r, halfL * 0.94f, halfL * 1.07f, r * 0.15f, r * 0.08f, 14, titaniumCol, capBack = true)
        // Dorsal SATCOM hump & VHF blade antennas
        airframe.addEllipsoid(0f, r * deckScaleY * 1.01f, -halfL * 0.12f, r * 0.28f, r * 0.13f, r * 0.95f, 12, 8, bodyCol)
        for (az in listOf(-halfL * 0.42f, halfL * 0.22f)) {
            airframe.addBox(0f, r * deckScaleY * 1.05f, az, 0.04f, 0.42f, 0.36f, bodyCol)
        }
        // Subtle fuselage circumferential panel ring bands
        for (pz in listOf(-0.48f, -0.18f, 0.14f, 0.44f)) {
            airframe.addCylinderZ(0f, 0f, pz * halfL - 0.03f, pz * halfL + 0.03f, r * 1.003f, r * 1.003f, 24, seamCol)
        }

        // Cockpit windshield with dark bandit mask & crisp mullion dividers
        val winZFront = -halfL * 0.885f
        val winZBack = -halfL * 0.772f
        val winY = r * (if (spec.doubleDeck) 0.50f else 0.40f)
        for (k in -3..2) {
            val a0 = k * 0.29f
            val a1 = (k + 1) * 0.29f
            val p0 = Vec3(sin(a0) * r * 0.79f, winY + cos(a0) * r * 0.23f, winZFront + abs(a0) * 1.38f)
            val p1 = Vec3(sin(a1) * r * 0.79f, winY + cos(a1) * r * 0.23f, winZFront + abs(a1) * 1.38f)
            val p2 = Vec3(sin(a1) * r * 0.97f, winY + 0.20f + cos(a1) * r * 0.18f, winZBack + abs(a1) * 1.28f)
            val p3 = Vec3(sin(a0) * r * 0.97f, winY + 0.20f + cos(a0) * r * 0.18f, winZBack + abs(a0) * 1.28f)
            airframe.addQuad(p0, p1, p2, p3, glassCol)
            // Vertical mullion window pillar
            val mA = Vec3(sin(a0) * r * 0.80f, winY + cos(a0) * r * 0.24f, winZFront + abs(a0) * 1.38f - 0.03f)
            val mB = Vec3(sin(a0 + 0.035f) * r * 0.80f, winY + cos(a0 + 0.035f) * r * 0.24f, winZFront + abs(a0) * 1.38f - 0.03f)
            val mC = Vec3(sin(a0 + 0.035f) * r * 0.98f, winY + 0.21f + cos(a0 + 0.035f) * r * 0.19f, winZBack + abs(a0) * 1.28f - 0.03f)
            val mD = Vec3(sin(a0) * r * 0.98f, winY + 0.21f + cos(a0) * r * 0.19f, winZBack + abs(a0) * 1.28f - 0.03f)
            airframe.addQuad(mA, mB, mC, mD, frameDark)
        }
        // Pitot probes below cockpit nose
        for (side in listOf(-1f, 1f)) {
            airframe.addBox(side * r * 0.62f, -r * 0.12f, -halfL * 0.82f, 0.14f, 0.04f, 0.28f, chromeCol)
        }

        // Illuminated passenger window rows with crisp dark bezel frames
        val numWin = (spec.fuselageLength * 0.92f).toInt().coerceIn(20, 46)
        for (side in listOf(-1f, 1f)) {
            for (w in 0 until numWin) {
                val z = -halfL * 0.64f + (w.toFloat() / numWin) * (spec.fuselageLength * 0.62f)
                val wy = r * 0.12f
                airframe.addBox(side * (r * 0.990f), wy, z, 0.04f, 0.40f, 0.30f, frameDark)
                airframe.addBox(side * (r * 0.998f), wy, z, 0.04f, 0.30f, 0.21f, winGlow)
                if (spec.doubleDeck) {
                    airframe.addBox(side * (r * 0.875f), wy + r * 0.62f, z + 0.48f, 0.04f, 0.36f, 0.27f, frameDark)
                    airframe.addBox(side * (r * 0.883f), wy + r * 0.62f, z + 0.48f, 0.04f, 0.27f, 0.19f, winGlow)
                }
            }
            // Forward & Aft boarding doors with metallic frame + peephole window
            for (dz in listOf(-halfL * 0.67f, halfL * 0.44f)) {
                airframe.addBox(side * (r * 0.985f), 0.10f, dz, 0.05f, 1.66f, 0.92f, frameDark)
                airframe.addBox(side * (r * 0.992f), 0.10f, dz, 0.05f, 1.54f, 0.80f, bodyCol)
                airframe.addBox(side * (r * 0.999f), 0.42f, dz, 0.04f, 0.26f, 0.18f, glassCol)
            }
        }

        // Sculpted Wing-to-Body Belly Fairing & Air Conditioning Ram Scoops
        airframe.addEllipsoid(0f, -r * 0.68f, spec.wingZOffset, r * 1.24f, r * 0.58f, spec.wingRootChord * 0.88f, 20, 12, bellyCol)
        for (side in listOf(-1f, 1f)) {
            airframe.addBox(side * r * 0.52f, -r * 1.05f, spec.wingZOffset - spec.wingRootChord * 0.42f, 0.46f, 0.22f, 0.95f, darkMetal)
        }

        // 2. Swept Airfoil Wings + Bright Polished Leading-Edge Slats + Signature Winglets
        val halfSpan = spec.wingspan * 0.5f
        val sweepZ = tan(spec.wingSweepDeg * MathUtil.DEG_TO_RAD) * (halfSpan - r * 0.8f)
        val dihedralY = tan(spec.wingDihedralDeg * MathUtil.DEG_TO_RAD) * (halfSpan - r * 0.8f)
        val wingRootY = -r * 0.58f
        val wingRootZ = spec.wingZOffset - spec.wingRootChord * 0.12f

        for (side in listOf(-1f, 1f)) {
            val rx = side * r * 0.72f
            val tx = side * halfSpan
            val ty = wingRootY + dihedralY
            val tz = wingRootZ + sweepZ
            val midX = side * (halfSpan * 0.48f)
            val midY = wingRootY + dihedralY * 0.45f
            val midZ = wingRootZ + sweepZ * 0.45f
            val midChord = MathUtil.lerp(spec.wingRootChord, spec.wingTipChord, 0.55f)

            airframe.addAirfoilWing(
                rx, wingRootY, wingRootZ, spec.wingRootChord, spec.wingRootChord * 0.125f,
                midX, midY, midZ, midChord, midChord * 0.105f,
                wingTopCol, wingBotCol, 10
            )
            airframe.addAirfoilWing(
                midX, midY, midZ, midChord, midChord * 0.105f,
                tx, ty, tz, spec.wingTipChord, spec.wingTipChord * 0.09f,
                wingTopCol, wingBotCol, 8
            )
            // Polished aluminum leading-edge anti-ice lip
            airframe.addAirfoilWing(
                rx, wingRootY + 0.01f, wingRootZ - spec.wingRootChord * 0.28f, spec.wingRootChord * 0.16f, spec.wingRootChord * 0.075f,
                tx, ty + 0.01f, tz - spec.wingTipChord * 0.28f, spec.wingTipChord * 0.16f, spec.wingTipChord * 0.055f,
                leadEdgeCol, leadEdgeCol, 5
            )

            // Signature Wingtip Style
            when (spec.wingletStyle) {
                WingletStyle.SHARKLET -> {
                    airframe.addAirfoilWing(tx, ty, tz, spec.wingTipChord, 0.14f, tx + side * 0.58f, ty + 2.5f, tz + 1.08f, spec.wingTipChord * 0.44f, 0.07f, accentCol, accentCol, 6)
                }
                WingletStyle.SPLIT_SCIMITAR -> {
                    airframe.addAirfoilWing(tx, ty, tz, spec.wingTipChord, 0.14f, tx + side * 0.52f, ty + 2.4f, tz + 1.02f, spec.wingTipChord * 0.42f, 0.06f, accentCol, accentCol, 6)
                    airframe.addAirfoilWing(tx, ty, tz, spec.wingTipChord * 0.72f, 0.10f, tx + side * 0.42f, ty - 1.35f, tz + 0.75f, spec.wingTipChord * 0.28f, 0.05f, accentCol, accentCol, 5)
                }
                WingletStyle.CURVED_BLENDED -> {
                    airframe.addAirfoilWing(tx, ty, tz, spec.wingTipChord, 0.16f, tx + side * 1.45f, ty + 1.15f, tz + 1.35f, spec.wingTipChord * 0.65f, 0.10f, accentCol, wingBotCol, 6)
                    airframe.addAirfoilWing(tx + side * 1.45f, ty + 1.15f, tz + 1.35f, spec.wingTipChord * 0.65f, 0.10f, tx + side * 1.95f, ty + 3.3f, tz + 2.6f, spec.wingTipChord * 0.34f, 0.06f, accentCol, accentCol, 6)
                }
                WingletStyle.RAKED -> {
                    airframe.addAirfoilWing(tx, ty, tz, spec.wingTipChord, 0.14f, tx + side * 2.3f, ty + 0.58f, tz + 2.15f, spec.wingTipChord * 0.32f, 0.06f, wingTopCol, accentCol, 6)
                }
                WingletStyle.DOUBLE_FENCE -> {
                    airframe.addAirfoilWing(tx, ty, tz, spec.wingTipChord, 0.14f, tx + side * 0.18f, ty + 1.95f, tz + 0.45f, spec.wingTipChord * 0.65f, 0.08f, accentCol, accentCol, 5)
                    airframe.addAirfoilWing(tx, ty, tz, spec.wingTipChord * 0.8f, 0.10f, tx + side * 0.12f, ty - 1.15f, tz + 0.42f, spec.wingTipChord * 0.50f, 0.06f, accentCol, accentCol, 5)
                }
            }

            // Flap track canoe fairings underneath wing + static discharge wicks
            for (ft in listOf(0.24f, 0.44f, 0.64f, 0.80f)) {
                val fx = side * (r + (halfSpan - r) * ft)
                val fy = wingRootY + dihedralY * ft - 0.30f
                val fz = wingRootZ + sweepZ * ft + MathUtil.lerp(spec.wingRootChord, spec.wingTipChord, ft) * 0.48f
                val scale = if (ft > 0.7f) 0.72f else 1.0f
                airframe.addEllipsoid(fx, fy, fz, 0.20f * scale, 0.22f * scale, 1.65f * scale, 10, 6, bellyCol)
            }
            for (wt in listOf(0.86f, 0.94f)) {
                val wx = side * (r + (halfSpan - r) * wt)
                val wy = wingRootY + dihedralY * wt
                val wz = wingRootZ + sweepZ * wt + spec.wingTipChord * 0.78f
                airframe.addBox(wx, wy, wz, 0.03f, 0.03f, 0.55f, darkMetal)
            }
        }

        // 3. Horizontal & Vertical Stabilizers + dorsal fin fillet
        val tailZ = halfL * 0.80f
        val hStabHalf = spec.tailSpan * 0.5f
        for (side in listOf(-1f, 1f)) {
            airframe.addAirfoilWing(
                side * r * 0.22f, r * 0.30f, tailZ, spec.tailSpan * 0.28f, 0.44f,
                side * hStabHalf, r * 0.30f + hStabHalf * 0.12f, tailZ + hStabHalf * 0.58f, spec.tailSpan * 0.11f, 0.18f,
                wingTopCol, wingBotCol, 6
            )
            // Leading edge chrome strip on h-stab
            airframe.addAirfoilWing(
                side * r * 0.22f, r * 0.31f, tailZ - spec.tailSpan * 0.08f, spec.tailSpan * 0.055f, 0.18f,
                side * hStabHalf, r * 0.31f + hStabHalf * 0.12f, tailZ + hStabHalf * 0.58f - spec.tailSpan * 0.035f, spec.tailSpan * 0.032f, 0.08f,
                leadEdgeCol, leadEdgeCol, 4
            )
        }
        val vTopY = spec.tailHeight - spec.gearHeight + r * 0.5f
        airframe.addVerticalStabilizer(
            baseY = r * 0.45f,
            baseZ = halfL * 0.78f,
            baseChord = spec.tailHeight * 0.62f,
            topY = vTopY,
            topZ = halfL * 0.99f,
            topChord = spec.tailHeight * 0.26f,
            halfThickBase = r * 0.22f,
            halfThickTop = r * 0.08f,
            col = tailCol
        )
        // Accent diagonal stripe across vertical tail fin
        airframe.addVerticalStabilizer(
            baseY = r * 0.85f,
            baseZ = halfL * 0.81f,
            baseChord = spec.tailHeight * 0.28f,
            topY = vTopY * 0.82f,
            topZ = halfL * 0.95f,
            topChord = spec.tailHeight * 0.14f,
            halfThickBase = r * 0.18f,
            halfThickTop = r * 0.10f,
            col = stripeCol
        )

        // 4. Sculpted High-Bypass Turbofan Engines + Spiral Spinner + 20 Curved Blades
        val fans = MeshAccumulator(6000)
        for (idx in 0 until spec.engineCount) {
            val ex = spec.enginePositionsX[idx]
            val frac = ((abs(ex) - r * 0.7f) / (halfSpan - r * 0.7f)).coerceIn(0f, 1f)
            val wy = wingRootY + dihedralY * frac
            val ey = wy - spec.engineDropY
            val ez = spec.enginePositionsZ[idx]
            val er = spec.engineRadius
            val el = spec.engineLength

            // Aerodynamic pylon connecting engine to wing underside
            airframe.addVerticalStabilizer(
                baseY = ey + er * 0.78f,
                baseZ = ez + el * 0.35f,
                baseChord = el * 0.92f,
                topY = wy + 0.18f,
                topZ = ez + el * 0.55f,
                topChord = el * 0.76f,
                halfThickBase = er * 0.20f,
                halfThickTop = er * 0.14f,
                col = wingBotCol
            )
            // Hollow nacelle + chrome lip + titanium exhaust core ring + thrust reverser seam
            airframe.addHollowNacelleZ(
                cx = ex, cy = ey, zFront = ez - el * 0.42f, zBack = ez + el * 0.60f,
                rOuterFront = er * 0.96f, rOuterMid = er * 1.05f, rOuterBack = er * 0.78f,
                rInner = er * 0.85f, segs = 26, outerCol = accentCol, lipCol = chromeCol, innerCol = darkMetal
            )
            airframe.addCylinderZ(ex, ey, ez + el * 0.18f, ez + el * 0.22f, er * 1.058f, er * 1.058f, 24, seamCol)
            airframe.addCylinderZ(ex, ey, ez + el * 0.56f, ez + el * 0.72f, er * 0.66f, er * 0.52f, 20, titaniumCol)

            if (idx == 0) {
                fans.addEllipsoid(0f, 0f, -el * 0.26f, er * 0.24f, er * 0.24f, er * 0.38f, 12, 8, darkMetal)
                fans.addBox(0f, er * 0.13f, -el * 0.42f, er * 0.06f, er * 0.18f, er * 0.08f, chromeCol) // swirl mark
                val bladeCount = 20
                for (b in 0 until bladeCount) {
                    val ang = (Math.PI * 2.0).toFloat() * b / bladeCount
                    val bx = cos(ang) * er * 0.52f
                    val by = sin(ang) * er * 0.52f
                    val bx2 = cos(ang + 0.16f) * er * 0.84f
                    val by2 = sin(ang + 0.16f) * er * 0.84f
                    fans.addTri(
                        Vec3(cos(ang) * er * 0.19f, sin(ang) * er * 0.19f, -el * 0.22f),
                        Vec3(bx2, by2, -el * 0.14f),
                        Vec3(bx, by, -el * 0.28f),
                        titaniumCol
                    )
                    fans.addTri(
                        Vec3(cos(ang + 0.06f) * er * 0.19f, sin(ang + 0.06f) * er * 0.19f, -el * 0.24f),
                        Vec3(bx, by, -el * 0.28f),
                        Vec3(bx2, by2, -el * 0.14f),
                        darkMetal
                    )
                }
            }
        }

        // 5. Animated Flaps, Ailerons, Elevators, Rudder & Spoilers (all separated & pivoted!)
        val flaps = MeshAccumulator(4000)
        val spoilers = MeshAccumulator(3000)
        for (side in listOf(-1f, 1f)) {
            val fInX = side * r * 1.02f
            val fOutX = side * (halfSpan * 0.56f)
            val fInZ = wingRootZ + spec.wingRootChord * 0.62f
            val fOutZ = wingRootZ + sweepZ * 0.52f + MathUtil.lerp(spec.wingRootChord, spec.wingTipChord, 0.52f) * 0.56f
            val fInY = wingRootY - 0.14f
            val fOutY = wingRootY + dihedralY * 0.52f - 0.10f
            flaps.addAirfoilWing(fInX, fInY, fInZ, 1.45f, 0.22f, fOutX, fOutY, fOutZ, 1.00f, 0.15f, wingBotCol, wingBotCol, 5)
            // Upper-surface speedbrake spoilers
            val spX = side * (halfSpan * 0.34f)
            val spZ = wingRootZ + sweepZ * 0.30f + MathUtil.lerp(spec.wingRootChord, spec.wingTipChord, 0.30f) * 0.36f
            spoilers.addBox(spX, 0.28f, spZ - (wingRootZ + sweepZ * 0.30f), halfSpan * 0.26f, 0.08f, 0.95f, darkMetal)
        }
        val spoilerPivot = Vec3(0f, wingRootY + dihedralY * 0.30f, wingRootZ + sweepZ * 0.30f)

        // Left & Right Ailerons (in local hinge coords centered at each aileron hinge!)
        fun buildAileron(side: Float): Pair<GlMesh, Vec3> {
            val a = MeshAccumulator(1200)
            val tIn = 0.62f; val tOut = 0.92f
            val xIn = side * (halfSpan * tIn); val xOut = side * (halfSpan * tOut)
            val yIn = wingRootY + dihedralY * tIn; val yOut = wingRootY + dihedralY * tOut
            val zIn = wingRootZ + sweepZ * tIn + MathUtil.lerp(spec.wingRootChord, spec.wingTipChord, tIn) * 0.58f
            val zOut = wingRootZ + sweepZ * tOut + MathUtil.lerp(spec.wingRootChord, spec.wingTipChord, tOut) * 0.54f
            val pivot = Vec3((xIn + xOut) * 0.5f, (yIn + yOut) * 0.5f, (zIn + zOut) * 0.5f)
            a.addAirfoilWing(
                xIn - pivot.x, yIn - pivot.y, zIn - pivot.z + 0.32f, 0.92f, 0.14f,
                xOut - pivot.x, yOut - pivot.y, zOut - pivot.z + 0.24f, 0.65f, 0.10f,
                accentCol, wingBotCol, 4
            )
            return a.build() to pivot
        }
        val (aileronLeft, aileronLeftPivot) = buildAileron(-1f)
        val (aileronRight, aileronRightPivot) = buildAileron(1f)

        // Elevators (local coords at horizontal stabilizer hinge)
        val elevatorPivot = Vec3(0f, r * 0.34f + hStabHalf * 0.04f, tailZ + hStabHalf * 0.34f)
        val elevMesh = MeshAccumulator(1600)
        for (side in listOf(-1f, 1f)) {
            elevMesh.addAirfoilWing(
                side * r * 0.30f, 0f, 0.25f, spec.tailSpan * 0.10f, 0.16f,
                side * (hStabHalf * 0.94f), hStabHalf * 0.09f, hStabHalf * 0.30f, spec.tailSpan * 0.055f, 0.09f,
                wingTopCol, wingBotCol, 4
            )
        }

        // Rudder (local coords along vertical tail trailing edge)
        val rudderPivot = Vec3(0f, r * 0.45f, halfL * 0.99f)
        val rudMesh = MeshAccumulator(1000)
        rudMesh.addVerticalStabilizer(
            baseY = 0.05f, baseZ = 0.35f, baseChord = spec.tailHeight * 0.20f,
            topY = (vTopY - rudderPivot.y) * 0.96f, topZ = 0.72f, topChord = spec.tailHeight * 0.11f,
            halfThickBase = r * 0.11f, halfThickTop = r * 0.05f, col = accentCol
        )

        // 6. Articulated Landing Gear with torque scissor links, taxi light housing & multi-bogie wheels
        val gear = MeshAccumulator(10000)
        val strutTopY = -r * 0.55f
        val wheelY = -spec.gearHeight + 0.52f
        val wheelR = if (spec.doubleDeck) 0.70f else if (spec.fuselageRadius > 2.5f) 0.62f else 0.48f
        // Nose gear + scissor link + taxi lamp bar
        gear.addCylinderY(0f, wheelY, strutTopY, spec.noseGearZ, 0.13f, 0.16f, 12, chromeCol)
        gear.addBox(0f, (wheelY + strutTopY) * 0.5f, spec.noseGearZ - 0.18f, 0.10f, 0.48f, 0.28f, darkMetal)
        gear.addBox(0f, wheelY + 0.85f, spec.noseGearZ - 0.22f, 0.48f, 0.16f, 0.16f, chromeCol)
        gear.addCylinderX(-0.36f, -0.14f, wheelY, spec.noseGearZ, wheelR * 0.76f, wheelR * 0.76f, 18, tyreCol)
        gear.addCylinderX(0.14f, 0.36f, wheelY, spec.noseGearZ, wheelR * 0.76f, wheelR * 0.76f, 18, tyreCol)
        gear.addCylinderX(-0.39f, 0.39f, wheelY, spec.noseGearZ, wheelR * 0.34f, wheelR * 0.34f, 12, hubCol)
        // Main gears + diagonal drag brace + bogie beam
        for (side in listOf(-1f, 1f)) {
            val gx = side * spec.mainGearTrackX
            gear.addCylinderY(gx, wheelY, strutTopY, spec.mainGearZ, 0.20f, 0.25f, 14, chromeCol)
            gear.addBox(gx - side * 0.38f, (wheelY + strutTopY) * 0.55f, spec.mainGearZ, 0.75f, 0.12f, 0.14f, darkMetal)
            val bogieOffsets = if (spec.fuselageRadius > 2.5f) listOf(-0.74f, 0.74f) else listOf(0f)
            for (dz in bogieOffsets) {
                gear.addCylinderX(gx - 0.58f, gx - 0.22f, wheelY, spec.mainGearZ + dz, wheelR, wheelR, 18, tyreCol)
                gear.addCylinderX(gx + 0.22f, gx + 0.58f, wheelY, spec.mainGearZ + dz, wheelR, wheelR, 18, tyreCol)
                gear.addCylinderX(gx - 0.61f, gx + 0.61f, wheelY, spec.mainGearZ + dz, wheelR * 0.38f, wheelR * 0.38f, 12, hubCol)
            }
            if (bogieOffsets.size > 1) {
                gear.addBox(gx, wheelY, spec.mainGearZ, 0.36f, 0.26f, 1.85f, darkMetal)
            }
        }

        // 7. Detailed Walkable Passenger Cabin
        val cabin = buildCabinInterior(spec)
        // 8. Detailed Commercial Cockpit + Separate Animated Yokes & Throttle Levers
        val cockpitParts = buildCockpitInterior(spec)

        return AircraftMeshSet(
            airframe = airframe.build(),
            gear = gear.build(),
            fans = fans.build(),
            flaps = flaps.build(),
            aileronLeft = aileronLeft,
            aileronRight = aileronRight,
            elevators = elevMesh.build(),
            rudder = rudMesh.build(),
            spoilers = spoilers.build(),
            cabinInterior = cabin,
            cockpitInterior = cockpitParts.shell,
            yokeLeft = cockpitParts.yokeLeft,
            yokeRight = cockpitParts.yokeRight,
            throttleLever = cockpitParts.throttleLever,
            aileronLeftPivot = aileronLeftPivot,
            aileronRightPivot = aileronRightPivot,
            elevatorPivot = elevatorPivot,
            rudderPivot = rudderPivot,
            spoilerPivot = spoilerPivot,
            yokeLeftPivot = cockpitParts.yokeLeftPivot,
            yokeRightPivot = cockpitParts.yokeRightPivot,
            throttlePivot = cockpitParts.throttlePivot,
            spec = spec
        )
    }

    private data class CockpitParts(
        val shell: GlMesh,
        val yokeLeft: GlMesh,
        val yokeRight: GlMesh,
        val throttleLever: GlMesh,
        val yokeLeftPivot: Vec3,
        val yokeRightPivot: Vec3,
        val throttlePivot: Vec3
    )

    private fun buildCabinInterior(spec: AircraftSpec): GlMesh {
        val m = MeshAccumulator(32000)
        val carpet = MatColor(0.10f, 0.18f, 0.30f, metallic = 0.02f, roughness = 0.94f)
        val aisleTrim = MatColor(0.06f, 0.11f, 0.19f, metallic = 0.02f, roughness = 0.92f)
        val wallCol = MatColor(0.86f, 0.88f, 0.90f, metallic = 0.08f, roughness = 0.48f)
        val binCol = MatColor(0.77f, 0.80f, 0.85f, metallic = 0.10f, roughness = 0.42f)
        val ledWarm = MatColor(1.0f, 0.93f, 0.78f, metallic = 0.0f, roughness = 0.2f, emissive = 0.95f)
        val ledBlue = MatColor(0.32f, 0.64f, 1.0f, metallic = 0.0f, roughness = 0.2f, emissive = 0.65f)
        val seatEcon = MatColor(0.14f, 0.32f, 0.54f, metallic = 0.04f, roughness = 0.78f)
        val seatBiz = MatColor(0.30f, 0.17f, 0.24f, metallic = 0.05f, roughness = 0.70f)
        val armrest = MatColor(0.18f, 0.20f, 0.24f, metallic = 0.25f, roughness = 0.55f)
        val ifeScreen = MatColor(0.16f, 0.56f, 0.86f, emissive = 0.62f)
        val headrest = MatColor(0.88f, 0.90f, 0.94f, metallic = 0.02f, roughness = 0.72f)
        val winSky = MatColor(0.56f, 0.78f, 0.96f, metallic = 0.10f, roughness = 0.10f, emissive = 0.88f)
        val chrome = MatColor(0.82f, 0.85f, 0.88f, metallic = 0.85f, roughness = 0.24f)

        val w = (spec.fuselageRadius * 1.75f).coerceIn(3.4f, 5.4f)
        val h = 2.48f
        val zStart = -spec.fuselageLength * 0.30f
        val zEnd = spec.fuselageLength * 0.30f
        val floorY = -0.30f

        // Floor carpet + dark aisle runner + side walls
        m.addBox(0f, floorY, 0f, w, 0.16f, zEnd - zStart, carpet)
        m.addBox(0f, floorY + 0.085f, 0f, 0.66f, 0.02f, zEnd - zStart - 0.6f, aisleTrim)
        m.addBox(-w * 0.5f, floorY + h * 0.5f, 0f, 0.16f, h, zEnd - zStart, wallCol)
        m.addBox(w * 0.5f, floorY + h * 0.5f, 0f, 0.16f, h, zEnd - zStart, wallCol)
        // Curved ceiling mood strip + structural arch ribs
        m.addBox(0f, floorY + h, 0f, w * 0.90f, 0.16f, zEnd - zStart, wallCol)
        m.addBox(0f, floorY + h - 0.10f, 0f, 0.34f, 0.06f, zEnd - zStart - 1f, ledWarm)
        m.addBox(-0.62f, floorY + h - 0.12f, 0f, 0.08f, 0.04f, zEnd - zStart - 1f, ledBlue)
        m.addBox(0.62f, floorY + h - 0.12f, 0f, 0.08f, 0.04f, zEnd - zStart - 1f, ledBlue)

        // Overhead luggage bins with chrome latches + recessed oval-feel glowing windows
        for (side in listOf(-1f, 1f)) {
            m.addBox(side * (w * 0.34f), floorY + h - 0.42f, 0f, 0.90f, 0.48f, zEnd - zStart - 0.8f, binCol)
            var wz = zStart + 1.4f
            while (wz < zEnd - 1.0f) {
                m.addBox(side * (w * 0.48f - 0.10f), floorY + 1.25f, wz, 0.05f, 0.54f, 0.40f, armrest)
                m.addBox(side * (w * 0.48f - 0.07f), floorY + 1.25f, wz, 0.05f, 0.46f, 0.32f, winSky)
                m.addBox(side * (w * 0.32f), floorY + h - 0.66f, wz, 0.16f, 0.03f, 0.24f, chrome)
                wz += 1.45f
            }
        }

        // Contoured rows of seats with armrests, headrests & seatback IFE monitors
        var rz = zStart + 2.0f
        var rowIdx = 0
        while (rz < zEnd - 2.0f) {
            val col = if (rowIdx < 2) seatBiz else seatEcon
            for (side in listOf(-1f, 1f)) {
                val seatOffsets = if (w > 4.4f) listOf(0.85f, 1.48f, 2.05f) else listOf(0.88f, 1.42f)
                for (ox in seatOffsets) {
                    val sx = side * ox
                    m.addBox(sx, floorY + 0.46f, rz, 0.48f, 0.12f, 0.50f, col) // cushion
                    m.addBox(sx, floorY + 0.84f, rz + 0.22f, 0.46f, 0.72f, 0.10f, col) // backrest
                    m.addBox(sx, floorY + 1.22f, rz + 0.23f, 0.38f, 0.18f, 0.12f, headrest) // headrest
                    m.addBox(sx, floorY + 0.96f, rz + 0.28f, 0.26f, 0.16f, 0.02f, ifeScreen) // IFE screen
                    m.addBox(sx - 0.23f, floorY + 0.62f, rz, 0.05f, 0.06f, 0.42f, armrest)
                    m.addBox(sx + 0.23f, floorY + 0.62f, rz, 0.05f, 0.06f, 0.42f, armrest)
                }
            }
            rz += if (rowIdx < 2) 1.48f else 1.22f
            rowIdx++
        }
        // Aft Galley counters & service cart
        m.addBox(-w * 0.32f, floorY + 0.65f, zEnd - 0.8f, 1.15f, 1.28f, 0.72f, binCol)
        m.addBox(w * 0.32f, floorY + 0.65f, zEnd - 0.8f, 1.15f, 1.28f, 0.72f, binCol)
        m.addBox(0f, floorY + 0.52f, zEnd - 0.95f, 0.45f, 0.92f, 0.62f, chrome)
        return m.build()
    }

    private fun buildCockpitInterior(spec: AircraftSpec): CockpitParts {
        val m = MeshAccumulator(14000)
        val dash = MatColor(0.13f, 0.16f, 0.21f, metallic = 0.28f, roughness = 0.58f)
        val trim = MatColor(0.24f, 0.28f, 0.35f, metallic = 0.40f, roughness = 0.44f)
        val seatCol = MatColor(0.18f, 0.22f, 0.28f, metallic = 0.06f, roughness = 0.78f)
        val fleece = MatColor(0.68f, 0.66f, 0.62f, roughness = 0.94f)
        val pfdGlow = MatColor(0.12f, 0.70f, 0.98f, metallic = 0.05f, roughness = 0.18f, emissive = 1.15f)
        val ndGlow = MatColor(0.18f, 0.88f, 0.54f, metallic = 0.05f, roughness = 0.18f, emissive = 1.05f)
        val ecamGlow = MatColor(0.96f, 0.68f, 0.20f, metallic = 0.05f, roughness = 0.18f, emissive = 0.92f)
        val switchGlow = MatColor(0.85f, 0.92f, 1.0f, emissive = 0.65f)
        val floorCol = MatColor(0.10f, 0.12f, 0.16f, metallic = 0.08f, roughness = 0.85f)
        val mcpGreen = MatColor(0.20f, 1.0f, 0.52f, emissive = 1.35f)
        val redBtn = MatColor(0.95f, 0.22f, 0.18f, emissive = 0.8f)

        val cz = -spec.fuselageLength * 0.39f
        val fy = -0.30f

        // Floor, side consoles & contoured glareshield visor
        m.addBox(0f, fy, cz, 3.4f, 0.12f, 3.3f, floorCol)
        m.addBox(0f, fy + 0.92f, cz - 1.18f, 3.1f, 0.74f, 0.74f, dash)
        m.addBox(0f, fy + 1.33f, cz - 1.08f, 3.2f, 0.12f, 0.92f, trim)
        // Autopilot MCP readout strip
        for (ox in listOf(-0.46f, -0.18f, 0.18f, 0.46f)) {
            m.addBox(ox, fy + 1.24f, cz - 0.79f, 0.16f, 0.07f, 0.04f, mcpGreen)
        }
        // Center pedestal with twin FMS screens & radio stacks
        m.addBox(0f, fy + 0.55f, cz - 0.36f, 0.58f, 0.88f, 1.42f, dash)
        m.addBox(-0.14f, fy + 1.00f, cz - 0.72f, 0.18f, 0.04f, 0.24f, ndGlow)
        m.addBox(0.14f, fy + 1.00f, cz - 0.72f, 0.18f, 0.04f, 0.24f, ndGlow)
        // Fire/Master Warning buttons on glareshield
        m.addBox(-0.82f, fy + 1.24f, cz - 0.78f, 0.07f, 0.06f, 0.05f, redBtn)
        m.addBox(0.82f, fy + 1.24f, cz - 0.78f, 0.07f, 0.06f, 0.05f, redBtn)

        // Five crisp glass cockpit screens (PFD / ND / ECAM / ND / PFD) with bezel borders
        val screens = listOf(
            -0.98f to pfdGlow, -0.50f to ndGlow, 0.00f to ecamGlow, 0.50f to ndGlow, 0.98f to pfdGlow
        )
        for ((sx, scol) in screens) {
            m.addBox(sx, fy + 0.98f, cz - 0.80f, 0.45f, 0.37f, 0.04f, floorCol)
            m.addBox(sx, fy + 0.98f, cz - 0.77f, 0.39f, 0.31f, 0.03f, scol)
        }
        // Overhead panel with rows of backlit aviation switches
        m.addBox(0f, fy + 2.02f, cz - 0.46f, 1.62f, 0.11f, 1.28f, dash)
        for (row in 0..3) {
            for (col in -3..3) {
                m.addBox(col * 0.18f, fy + 1.95f, cz - 0.84f + row * 0.24f, 0.06f, 0.03f, 0.07f, switchGlow)
            }
        }
        // Pilot & Co-pilot seats with lambskin cushion + headrest bolster + armrests
        for (side in listOf(-0.68f, 0.68f)) {
            m.addBox(side, fy + 0.48f, cz + 0.28f, 0.58f, 0.14f, 0.56f, fleece)
            m.addBox(side, fy + 0.96f, cz + 0.56f, 0.56f, 0.90f, 0.14f, seatCol)
            m.addBox(side, fy + 1.48f, cz + 0.58f, 0.40f, 0.22f, 0.12f, fleece)
            m.addBox(side - 0.29f, fy + 0.72f, cz + 0.22f, 0.08f, 0.08f, 0.44f, trim)
            m.addBox(side + 0.29f, fy + 0.72f, cz + 0.22f, 0.08f, 0.08f, 0.44f, trim)
        }

        // Animated Control Yokes or Sidesticks (in local pivot coords!)
        fun buildControlStick(): GlMesh {
            val y = MeshAccumulator(800)
            if (spec.stickType == ControlStickType.YOKE) {
                y.addCylinderY(0f, 0f, 0.56f, 0f, 0.048f, 0.044f, 10, trim)
                y.addBox(0f, 0.58f, 0f, 0.44f, 0.06f, 0.06f, dash)
                y.addCylinderY(-0.20f, 0.56f, 0.74f, 0f, 0.036f, 0.032f, 8, floorCol)
                y.addCylinderY(0.20f, 0.56f, 0.74f, 0f, 0.036f, 0.032f, 8, floorCol)
                y.addBox(0f, 0.62f, -0.02f, 0.11f, 0.09f, 0.04f, redBtn)
            } else {
                y.addCylinderY(0f, 0f, 0.30f, 0f, 0.042f, 0.030f, 10, dash)
                y.addEllipsoid(0f, 0.31f, 0.02f, 0.045f, 0.055f, 0.048f, 8, 6, floorCol)
                y.addBox(0f, 0.34f, -0.03f, 0.02f, 0.02f, 0.02f, redBtn)
            }
            return y.build()
        }
        val yokeLeftPivot = if (spec.stickType == ControlStickType.YOKE) Vec3(-0.68f, fy + 0.24f, cz - 0.56f) else Vec3(-1.04f, fy + 0.68f, cz - 0.30f)
        val yokeRightPivot = if (spec.stickType == ControlStickType.YOKE) Vec3(0.68f, fy + 0.24f, cz - 0.56f) else Vec3(1.04f, fy + 0.68f, cz - 0.30f)

        // Animated Throttle Quadrant Levers (pivot at center pedestal)
        val throttlePivot = Vec3(0f, fy + 0.96f, cz - 0.44f)
        val thr = MeshAccumulator(600)
        val leverOffsets = if (spec.engineCount == 4) listOf(-0.15f, -0.05f, 0.05f, 0.15f) else listOf(-0.08f, 0.08f)
        for (lx in leverOffsets) {
            thr.addBox(lx, 0.14f, 0f, 0.035f, 0.28f, 0.035f, trim)
            thr.addCylinderX(lx - 0.045f, lx + 0.045f, 0.28f, 0f, 0.042f, 0.042f, 8, floorCol)
        }

        return CockpitParts(
            shell = m.build(),
            yokeLeft = buildControlStick(),
            yokeRight = buildControlStick(),
            throttleLever = thr.build(),
            yokeLeftPivot = yokeLeftPivot,
            yokeRightPivot = yokeRightPivot,
            throttlePivot = throttlePivot
        )
    }

    /**
     * Builds a richly sculpted, properly proportioned human rig:
     * oval skull & jaw, ears, bridge nose, eyelids/brows/eyes, contoured lips, neck collar,
     * tapered jacket torso, lapels, tie/epaulettes/gold cuff bands, belt & metallic buckle,
     * wristwatch, articulated arms/hands with thumb, cuffed trousers & dress shoes with soles.
     */
    fun buildHumanRig(shirtHex: Long, pantsHex: Long, skinHex: Long, hairHex: Long, isPilot: Boolean = false): HumanRigMeshes {
        val skin = MatColor.fromHex(skinHex, metallic = 0.02f, roughness = 0.58f)
        val hair = MatColor.fromHex(hairHex, metallic = 0.06f, roughness = 0.68f)
        val shirt = MatColor.fromHex(shirtHex, metallic = 0.04f, roughness = 0.72f)
        val whiteCollar = MatColor(0.95f, 0.96f, 0.98f, roughness = 0.65f)
        val pants = MatColor.fromHex(pantsHex, metallic = 0.04f, roughness = 0.76f)
        val eyeWhite = MatColor(0.96f, 0.97f, 0.99f, roughness = 0.16f)
        val irisCol = MatColor(0.18f, 0.14f, 0.10f, roughness = 0.14f)
        val eyeDark = MatColor(0.06f, 0.07f, 0.09f, roughness = 0.12f)
        val shoe = MatColor(0.10f, 0.10f, 0.12f, metallic = 0.18f, roughness = 0.42f)
        val shoeSole = MatColor(0.20f, 0.19f, 0.18f, roughness = 0.85f)
        val goldStripe = MatColor(0.96f, 0.80f, 0.24f, metallic = 0.86f, roughness = 0.20f)
        val lipCol = MatColor(0.68f, 0.36f, 0.34f, roughness = 0.52f)

        val core = MeshAccumulator(14000)
        // Pelvis, leather belt & brass buckle
        core.addEllipsoid(0f, 0.91f, 0f, 0.175f, 0.105f, 0.118f, 14, 8, pants)
        core.addCylinderY(0f, 0.96f, 1.00f, 0f, 0.176f, 0.178f, 16, eyeDark)
        core.addBox(0f, 0.98f, -0.176f, 0.06f, 0.042f, 0.02f, goldStripe)

        // Sculpted athletic upper torso + shoulder deltoid transition + shirt collar
        core.addCylinderY(0f, 1.00f, 1.24f, 0f, 0.168f, 0.195f, 16, shirt, capTop = false, capBot = true)
        core.addCylinderY(0f, 1.24f, 1.44f, 0f, 0.195f, 0.215f, 16, shirt, capTop = true, capBot = false)
        core.addEllipsoid(0f, 1.39f, 0f, 0.228f, 0.095f, 0.132f, 16, 10, shirt)
        core.addCylinderY(0f, 1.43f, 1.49f, 0f, 0.088f, 0.082f, 12, whiteCollar)

        if (isPilot) {
            // Crisp dark tie, blazer V-lapels, brass buttons & 4-bar captain epaulettes
            core.addBox(0f, 1.26f, -0.185f, 0.048f, 0.30f, 0.022f, eyeDark)
            core.addBox(-0.07f, 1.32f, -0.175f, 0.06f, 0.22f, 0.02f, pants)
            core.addBox(0.07f, 1.32f, -0.175f, 0.06f, 0.22f, 0.02f, pants)
            core.addBox(-0.185f, 1.455f, 0f, 0.115f, 0.022f, 0.085f, goldStripe)
            core.addBox(0.185f, 1.455f, 0f, 0.115f, 0.022f, 0.085f, goldStripe)
            for (by in listOf(1.12f, 1.20f)) {
                core.addEllipsoid(0f, by, -0.190f, 0.014f, 0.014f, 0.010f, 6, 4, goldStripe)
            }
        }

        // Tapered neck
        core.addCylinderY(0f, 1.46f, 1.56f, 0f, 0.066f, 0.060f, 12, skin)

        // Sculpted Head: cranium + slightly tapered jawline + cheek volume + ears + bridge nose
        core.addEllipsoid(0f, 1.675f, 0.008f, 0.106f, 0.128f, 0.114f, 18, 14, skin)
        core.addEllipsoid(0f, 1.605f, -0.024f, 0.076f, 0.068f, 0.086f, 14, 10, skin)
        core.addEllipsoid(-0.108f, 1.665f, 0.010f, 0.018f, 0.034f, 0.024f, 8, 6, skin) // left ear
        core.addEllipsoid(0.108f, 1.665f, 0.010f, 0.018f, 0.034f, 0.024f, 8, 6, skin)  // right ear
        core.addCylinderY(0f, 1.640f, 1.692f, -0.106f, 0.016f, 0.011f, 8, skin)      // nose bridge
        core.addEllipsoid(0f, 1.640f, -0.118f, 0.018f, 0.014f, 0.018f, 8, 6, skin)   // nose tip

        // Eyes with sclera, iris, pupil, eyelid ridge & contoured brows (facing -Z)
        for (ex in listOf(-0.041f, 0.041f)) {
            core.addEllipsoid(ex, 1.686f, -0.097f, 0.021f, 0.013f, 0.010f, 10, 6, eyeWhite)
            core.addEllipsoid(ex, 1.686f, -0.105f, 0.011f, 0.010f, 0.006f, 8, 6, irisCol)
            core.addEllipsoid(ex, 1.686f, -0.108f, 0.005f, 0.005f, 0.004f, 6, 4, eyeDark)
            core.addBox(ex, 1.701f, -0.100f, 0.034f, 0.005f, 0.012f, skin) // upper eyelid crease
            core.addBox(ex, 1.714f, -0.102f, 0.040f, 0.009f, 0.013f, hair) // eyebrow
        }
        // Contoured upper & lower lips
        core.addEllipsoid(0f, 1.608f, -0.103f, 0.026f, 0.007f, 0.010f, 10, 4, lipCol)
        core.addEllipsoid(0f, 1.599f, -0.101f, 0.022f, 0.006f, 0.010f, 10, 4, lipCol)

        // Layered Hair Cap + sideburns
        core.addEllipsoid(0f, 1.720f, 0.018f, 0.115f, 0.096f, 0.122f, 16, 12, hair)
        core.addEllipsoid(0f, 1.745f, -0.032f, 0.095f, 0.052f, 0.075f, 12, 8, hair)
        core.addBox(-0.101f, 1.680f, 0.002f, 0.012f, 0.058f, 0.026f, hair)
        core.addBox(0.101f, 1.680f, 0.002f, 0.012f, 0.058f, 0.026f, hair)

        // Peaked Captain Cap with gold braid band, glossy visor & metallic wing emblem
        if (isPilot) {
            core.addCylinderY(0f, 1.742f, 1.798f, 0f, 0.120f, 0.136f, 16, pants, capTop = true)
            core.addCylinderY(0f, 1.738f, 1.756f, 0f, 0.123f, 0.123f, 16, goldStripe)
            core.addBox(0f, 1.738f, -0.125f, 0.165f, 0.018f, 0.105f, eyeDark) // glossy visor
            core.addBox(0f, 1.778f, -0.128f, 0.052f, 0.036f, 0.020f, goldStripe) // crest badge
        }

        // Articulated Arms (pivoted at shoulder 0,0,0) with sleeves, gold cuffs, watch & thumb-hand
        fun makeArm(isLeft: Boolean): GlMesh {
            val a = MeshAccumulator(2800)
            a.addEllipsoid(0f, 0f, 0f, 0.070f, 0.070f, 0.070f, 12, 8, shirt)
            a.addCylinderY(0f, -0.31f, 0f, 0f, 0.054f, 0.066f, 12, shirt)
            if (isPilot) {
                a.addCylinderY(0f, -0.52f, -0.31f, 0f, 0.044f, 0.053f, 12, shirt)
                a.addCylinderY(0f, -0.50f, -0.47f, 0f, 0.047f, 0.048f, 12, goldStripe)
            } else {
                a.addCylinderY(0f, -0.56f, -0.31f, 0f, 0.041f, 0.052f, 12, skin)
                if (isLeft) a.addCylinderY(0f, -0.54f, -0.52f, 0f, 0.045f, 0.045f, 10, goldStripe) // watch
            }
            // Sculpted hand + thumb
            a.addEllipsoid(0f, -0.605f, -0.010f, 0.038f, 0.058f, 0.028f, 10, 8, skin)
            a.addEllipsoid(if (isLeft) 0.034f else -0.034f, -0.585f, -0.026f, 0.013f, 0.024f, 0.014f, 6, 4, skin)
            return a.build()
        }

        // Articulated Legs (pivoted at hip 0,0,0) with knee taper, trouser cuff & structured leather shoes
        fun makeLeg(): GlMesh {
            val l = MeshAccumulator(2800)
            l.addCylinderY(0f, -0.44f, 0f, 0f, 0.079f, 0.098f, 12, pants)
            l.addCylinderY(0f, -0.84f, -0.44f, 0f, 0.056f, 0.077f, 12, pants)
            l.addCylinderY(0f, -0.855f, -0.82f, 0f, 0.062f, 0.060f, 10, pants) // cuff
            l.addEllipsoid(0f, -0.880f, -0.058f, 0.058f, 0.046f, 0.128f, 12, 8, shoe) // leather upper
            l.addBox(0f, -0.922f, -0.054f, 0.106f, 0.020f, 0.235f, shoeSole) // sole & heel
            return l.build()
        }

        return HumanRigMeshes(core.build(), makeArm(true), makeArm(false), makeLeg(), makeLeg())
    }
}
