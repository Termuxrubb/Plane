package com.example.render

import com.example.core.*
import kotlin.math.*

/**
 * Multi-part GPU mesh bundle for a single commercial airliner class + livery.
 * Sub-meshes animate independently for spinning turbofan blades, retracting landing gear,
 * flaps, and exterior lighting.
 */
data class AircraftMeshSet(
    val airframe: GlMesh,
    val gear: GlMesh,
    val fans: GlMesh,
    val flaps: GlMesh,
    val cabinInterior: GlMesh,
    val cockpitInterior: GlMesh,
    val spec: AircraftSpec
) {
    fun dispose() {
        airframe.dispose()
        gear.dispose()
        fans.dispose()
        flaps.dispose()
        cabinInterior.dispose()
        cockpitInterior.dispose()
    }
}

/**
 * Articulated human rig meshes (used for player character & passengers — NO capsule/box humans!).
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
        val bodyCol = MatColor.fromHex(livery.fuselageHex, metallic = 0.22f, roughness = 0.24f)
        val bellyCol = MatColor.fromHex(livery.bellyHex, metallic = 0.30f, roughness = 0.32f)
        val accentCol = MatColor.fromHex(livery.accentHex, metallic = 0.18f, roughness = 0.25f)
        val tailCol = MatColor.fromHex(livery.tailHex, metallic = 0.18f, roughness = 0.28f)
        val stripeCol = MatColor.fromHex(livery.stripeHex, metallic = 0.22f, roughness = 0.22f)
        val wingTopCol = MatColor(0.84f, 0.87f, 0.90f, metallic = 0.28f, roughness = 0.26f)
        val wingBotCol = MatColor(0.68f, 0.72f, 0.77f, metallic = 0.28f, roughness = 0.32f)
        val chromeCol = MatColor(0.86f, 0.89f, 0.92f, metallic = 0.92f, roughness = 0.14f)
        val darkMetal = MatColor(0.14f, 0.16f, 0.20f, metallic = 0.65f, roughness = 0.42f)
        val glassCol = MatColor(0.06f, 0.11f, 0.18f, metallic = 0.85f, roughness = 0.08f)
        val winGlow = MatColor(0.95f, 0.88f, 0.68f, metallic = 0.1f, roughness = 0.2f, emissive = 0.65f)
        val tyreCol = MatColor(0.10f, 0.10f, 0.11f, metallic = 0.04f, roughness = 0.86f)
        val hubCol = MatColor(0.75f, 0.78f, 0.82f, metallic = 0.82f, roughness = 0.28f)

        val airframe = MeshAccumulator(48000)
        val r = spec.fuselageRadius
        val halfL = spec.fuselageLength * 0.5f
        val segs = 28
        val deckScaleY = if (spec.doubleDeck) 1.24f else 1.04f

        // 1. Sculpted Fuselage (multi-station lofted nose cone -> main barrel -> upswept tail cone)
        val stations = listOf(
            // (zFrac from -1 nose to +1 tail, rxScale, ryScale, yOffsetFrac)
            -1.00f to Triple(0.04f, 0.04f, -0.22f),
            -0.96f to Triple(0.32f, 0.28f, -0.18f),
            -0.90f to Triple(0.62f, 0.56f, -0.12f),
            -0.82f to Triple(0.86f, 0.82f, -0.05f),
            -0.72f to Triple(0.98f, 0.96f, 0.00f),
            -0.45f to Triple(1.00f, 1.00f, 0.00f),
            0.28f to Triple(1.00f, 1.00f, 0.00f),
            0.52f to Triple(0.92f, 0.92f, 0.06f),
            0.74f to Triple(0.64f, 0.66f, 0.18f),
            0.90f to Triple(0.32f, 0.36f, 0.29f),
            1.00f to Triple(0.09f, 0.12f, 0.34f)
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

                // Livery color bands across fuselage
                val col = when {
                    midSin < -0.34f -> bellyCol
                    midSin in -0.34f..-0.20f -> stripeCol
                    midSin in -0.20f..-0.07f -> accentCol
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
        // Radome nose tip & APU tail exhaust cap
        airframe.addEllipsoid(0f, -0.22f * r, -halfL, r * 0.14f, r * 0.13f, r * 0.25f, 12, 8, darkMetal)
        airframe.addCylinderZ(0f, 0.34f * r, halfL * 0.96f, halfL * 1.05f, r * 0.12f, r * 0.08f, 12, darkMetal, capBack = true)

        // Cockpit windshield wrap (dark bandit-style framing on A350/A380/787)
        val winZFront = -halfL * 0.875f
        val winZBack = -halfL * 0.775f
        val winY = r * (if (spec.doubleDeck) 0.50f else 0.42f)
        for (k in -3..2) {
            val a0 = k * 0.30f
            val a1 = (k + 1) * 0.30f
            val p0 = Vec3(sin(a0) * r * 0.78f, winY + cos(a0) * r * 0.22f, winZFront + abs(a0) * 1.35f)
            val p1 = Vec3(sin(a1) * r * 0.78f, winY + cos(a1) * r * 0.22f, winZFront + abs(a1) * 1.35f)
            val p2 = Vec3(sin(a1) * r * 0.96f, winY + 0.18f + cos(a1) * r * 0.18f, winZBack + abs(a1) * 1.25f)
            val p3 = Vec3(sin(a0) * r * 0.96f, winY + 0.18f + cos(a0) * r * 0.18f, winZBack + abs(a0) * 1.25f)
            airframe.addQuad(p0, p1, p2, p3, glassCol)
        }

        // Illuminated passenger window rows (lower deck + upper deck for A380)
        val numWin = (spec.fuselageLength * 0.88f).toInt().coerceIn(18, 44)
        for (side in listOf(-1f, 1f)) {
            for (w in 0 until numWin) {
                val z = -halfL * 0.64f + (w.toFloat() / numWin) * (spec.fuselageLength * 0.62f)
                val wy = r * 0.12f
                airframe.addBox(side * (r * 0.995f), wy, z, 0.05f, 0.34f, 0.24f, winGlow)
                if (spec.doubleDeck) {
                    airframe.addBox(side * (r * 0.88f), wy + r * 0.62f, z + 0.5f, 0.05f, 0.32f, 0.22f, winGlow)
                }
            }
            // Boarding doors outline (front & aft)
            airframe.addBox(side * (r * 0.99f), 0.1f, -halfL * 0.67f, 0.06f, 1.55f, 0.82f, accentCol)
            airframe.addBox(side * (r * 0.99f), 0.1f, halfL * 0.44f, 0.06f, 1.55f, 0.82f, accentCol)
        }

        // Wing-to-body belly fairing
        airframe.addEllipsoid(0f, -r * 0.68f, spec.wingZOffset, r * 1.18f, r * 0.56f, spec.wingRootChord * 0.82f, 18, 10, bellyCol)

        // 2. Swept Airfoil Wings + Signature Winglets per aircraft class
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
            // Inner wing
            val midX = side * (halfSpan * 0.48f)
            val midY = wingRootY + dihedralY * 0.45f
            val midZ = wingRootZ + sweepZ * 0.45f
            val midChord = MathUtil.lerp(spec.wingRootChord, spec.wingTipChord, 0.55f)
            airframe.addAirfoilWing(
                rx, wingRootY, wingRootZ, spec.wingRootChord, spec.wingRootChord * 0.12f,
                midX, midY, midZ, midChord, midChord * 0.10f,
                wingTopCol, wingBotCol, 8
            )
            // Outer wing
            airframe.addAirfoilWing(
                midX, midY, midZ, midChord, midChord * 0.10f,
                tx, ty, tz, spec.wingTipChord, spec.wingTipChord * 0.09f,
                wingTopCol, wingBotCol, 7
            )

            // Signature Wingtip Style
            when (spec.wingletStyle) {
                WingletStyle.SHARKLET -> {
                    airframe.addAirfoilWing(tx, ty, tz, spec.wingTipChord, 0.14f, tx + side * 0.55f, ty + 2.4f, tz + 1.05f, spec.wingTipChord * 0.46f, 0.07f, accentCol, accentCol, 5)
                }
                WingletStyle.SPLIT_SCIMITAR -> {
                    airframe.addAirfoilWing(tx, ty, tz, spec.wingTipChord, 0.14f, tx + side * 0.5f, ty + 2.3f, tz + 1.0f, spec.wingTipChord * 0.42f, 0.06f, accentCol, accentCol, 5)
                    airframe.addAirfoilWing(tx, ty, tz, spec.wingTipChord * 0.72f, 0.10f, tx + side * 0.4f, ty - 1.3f, tz + 0.75f, spec.wingTipChord * 0.28f, 0.05f, accentCol, accentCol, 4)
                }
                WingletStyle.CURVED_BLENDED -> {
                    airframe.addAirfoilWing(tx, ty, tz, spec.wingTipChord, 0.16f, tx + side * 1.4f, ty + 1.1f, tz + 1.35f, spec.wingTipChord * 0.65f, 0.10f, accentCol, wingBotCol, 5)
                    airframe.addAirfoilWing(tx + side * 1.4f, ty + 1.1f, tz + 1.35f, spec.wingTipChord * 0.65f, 0.10f, tx + side * 1.9f, ty + 3.2f, tz + 2.55f, spec.wingTipChord * 0.34f, 0.06f, accentCol, accentCol, 5)
                }
                WingletStyle.RAKED -> {
                    airframe.addAirfoilWing(tx, ty, tz, spec.wingTipChord, 0.14f, tx + side * 2.2f, ty + 0.55f, tz + 2.1f, spec.wingTipChord * 0.32f, 0.06f, wingTopCol, accentCol, 5)
                }
                WingletStyle.DOUBLE_FENCE -> {
                    airframe.addBox(tx, ty + 0.9f, tz + 0.2f, 0.14f, 1.9f, spec.wingTipChord * 0.9f, accentCol)
                    airframe.addBox(tx, ty - 0.5f, tz + 0.25f, 0.14f, 1.1f, spec.wingTipChord * 0.75f, accentCol)
                }
            }

            // Flap track fairings underneath wing
            for (ft in listOf(0.28f, 0.50f, 0.72f)) {
                val fx = side * (r + (halfSpan - r) * ft)
                val fy = wingRootY + dihedralY * ft - 0.32f
                val fz = wingRootZ + sweepZ * ft + MathUtil.lerp(spec.wingRootChord, spec.wingTipChord, ft) * 0.45f
                airframe.addEllipsoid(fx, fy, fz, 0.20f, 0.22f, 1.55f, 8, 6, bellyCol)
            }
        }

        // 3. Horizontal & Vertical Stabilizers
        val tailZ = halfL * 0.80f
        val hStabHalf = spec.tailSpan * 0.5f
        for (side in listOf(-1f, 1f)) {
            airframe.addAirfoilWing(
                side * r * 0.25f, r * 0.30f, tailZ, spec.tailSpan * 0.28f, 0.42f,
                side * hStabHalf, r * 0.30f + hStabHalf * 0.12f, tailZ + hStabHalf * 0.58f, spec.tailSpan * 0.11f, 0.18f,
                wingTopCol, wingBotCol, 5
            )
        }
        airframe.addVerticalStabilizer(
            baseY = r * 0.45f,
            baseZ = halfL * 0.78f,
            baseChord = spec.tailHeight * 0.62f,
            topY = spec.tailHeight - spec.gearHeight + r * 0.5f,
            topZ = halfL * 0.99f,
            topChord = spec.tailHeight * 0.26f,
            halfThickBase = r * 0.22f,
            halfThickTop = r * 0.08f,
            col = tailCol
        )

        // 4. Sculpted Turbofan Engines (2 or 4 depending on aircraft class!) + Separate Spinning Fan Meshes
        val fans = MeshAccumulator(4000)
        for (idx in 0 until spec.engineCount) {
            val ex = spec.enginePositionsX[idx]
            val frac = ((abs(ex) - r * 0.7f) / (halfSpan - r * 0.7f)).coerceIn(0f, 1f)
            val wy = wingRootY + dihedralY * frac
            val ey = wy - spec.engineDropY
            val ez = spec.enginePositionsZ[idx]
            val er = spec.engineRadius
            val el = spec.engineLength

            // Pylon connecting engine to wing underside
            airframe.addBox(ex, (ey + wy) * 0.5f + 0.15f, ez + el * 0.45f, er * 0.32f, spec.engineDropY * 1.15f, el * 0.85f, wingBotCol)
            // Sculpted hollow nacelle + chrome intake lip + exhaust cone
            airframe.addHollowNacelleZ(
                cx = ex, cy = ey, zFront = ez - el * 0.4f, zBack = ez + el * 0.6f,
                rOuterFront = er * 0.96f, rOuterMid = er * 1.04f, rOuterBack = er * 0.78f,
                rInner = er * 0.84f, segs = 22, outerCol = accentCol, lipCol = chromeCol, innerCol = darkMetal
            )
            // Spinner + fan blades (separate rotating mesh centered at engine axis? Actually translate-local rotating in renderer!)
            // Build fan blades in engine-centered local coords so renderer spins each engine cleanly!
            if (idx == 0) {
                fans.addEllipsoid(0f, 0f, -el * 0.24f, er * 0.24f, er * 0.24f, er * 0.36f, 10, 8, chromeCol)
                val bladeCount = 18
                for (b in 0 until bladeCount) {
                    val ang = (Math.PI * 2.0).toFloat() * b / bladeCount
                    val bx = cos(ang) * er * 0.50f
                    val by = sin(ang) * er * 0.50f
                    val bx2 = cos(ang + 0.12f) * er * 0.82f
                    val by2 = sin(ang + 0.12f) * er * 0.82f
                    fans.addTri(
                        Vec3(cos(ang) * er * 0.18f, sin(ang) * er * 0.18f, -el * 0.2f),
                        Vec3(bx2, by2, -el * 0.14f),
                        Vec3(bx, by, -el * 0.26f),
                        darkMetal
                    )
                }
            }
        }

        // 5. Animated Flaps mesh (positioned at trailing edge inner wings)
        val flaps = MeshAccumulator(4000)
        for (side in listOf(-1f, 1f)) {
            val fInX = side * r * 1.02f
            val fOutX = side * (halfSpan * 0.55f)
            val fInZ = wingRootZ + spec.wingRootChord * 0.62f
            val fOutZ = wingRootZ + sweepZ * 0.5f + MathUtil.lerp(spec.wingRootChord, spec.wingTipChord, 0.5f) * 0.55f
            val fInY = wingRootY - 0.15f
            val fOutY = wingRootY + dihedralY * 0.5f - 0.12f
            flaps.addAirfoilWing(fInX, fInY, fInZ, 1.35f, 0.22f, fOutX, fOutY, fOutZ, 0.95f, 0.15f, wingBotCol, wingBotCol, 4)
        }

        // 6. Articulated Landing Gear (nose + main struts, dual/bogie wheels with rounded tyres & rims)
        val gear = MeshAccumulator(8000)
        val strutTopY = -r * 0.55f
        val wheelY = -spec.gearHeight + 0.52f
        val wheelR = if (spec.doubleDeck) 0.70f else if (spec.fuselageRadius > 2.5f) 0.62f else 0.48f
        // Nose gear
        gear.addCylinderY(0f, wheelY, strutTopY, spec.noseGearZ, 0.13f, 0.15f, 10, chromeCol)
        gear.addCylinderX(-0.36f, -0.14f, wheelY, spec.noseGearZ, wheelR * 0.76f, wheelR * 0.76f, 16, tyreCol)
        gear.addCylinderX(0.14f, 0.36f, wheelY, spec.noseGearZ, wheelR * 0.76f, wheelR * 0.76f, 16, tyreCol)
        gear.addCylinderX(-0.38f, 0.38f, wheelY, spec.noseGearZ, wheelR * 0.32f, wheelR * 0.32f, 10, hubCol)
        // Main gears
        for (side in listOf(-1f, 1f)) {
            val gx = side * spec.mainGearTrackX
            gear.addCylinderY(gx, wheelY, strutTopY, spec.mainGearZ, 0.20f, 0.24f, 12, chromeCol)
            val bogieOffsets = if (spec.fuselageRadius > 2.5f) listOf(-0.72f, 0.72f) else listOf(0f)
            for (dz in bogieOffsets) {
                gear.addCylinderX(gx - 0.58f, gx - 0.22f, wheelY, spec.mainGearZ + dz, wheelR, wheelR, 16, tyreCol)
                gear.addCylinderX(gx + 0.22f, gx + 0.58f, wheelY, spec.mainGearZ + dz, wheelR, wheelR, 16, tyreCol)
                gear.addCylinderX(gx - 0.60f, gx + 0.60f, wheelY, spec.mainGearZ + dz, wheelR * 0.36f, wheelR * 0.36f, 10, hubCol)
            }
            if (bogieOffsets.size > 1) {
                gear.addBox(gx, wheelY, spec.mainGearZ, 0.34f, 0.24f, 1.8f, darkMetal)
            }
        }

        // 7. Walkable Cabin Interior (curved ceiling, overhead bins, rows of seats, carpet, galley)
        val cabin = buildCabinInterior(spec)
        // 8. Detailed Cockpit Interior (glareshield, seats, yoke/sidestick, throttle quadrant, overhead panel)
        val cockpit = buildCockpitInterior(spec)

        return AircraftMeshSet(
            airframe = airframe.build(),
            gear = gear.build(),
            fans = fans.build(),
            flaps = flaps.build(),
            cabinInterior = cabin,
            cockpitInterior = cockpit,
            spec = spec
        )
    }

    private fun buildCabinInterior(spec: AircraftSpec): GlMesh {
        val m = MeshAccumulator(24000)
        val carpet = MatColor(0.11f, 0.19f, 0.31f, metallic = 0.02f, roughness = 0.92f)
        val wallCol = MatColor(0.84f, 0.86f, 0.88f, metallic = 0.06f, roughness = 0.52f)
        val binCol = MatColor(0.76f, 0.79f, 0.83f, metallic = 0.08f, roughness = 0.45f)
        val ledWarm = MatColor(1.0f, 0.93f, 0.78f, metallic = 0.0f, roughness = 0.2f, emissive = 0.9f)
        val seatEcon = MatColor(0.14f, 0.31f, 0.52f, metallic = 0.04f, roughness = 0.78f)
        val seatBiz = MatColor(0.28f, 0.18f, 0.24f, metallic = 0.05f, roughness = 0.72f)
        val headrest = MatColor(0.85f, 0.88f, 0.92f, metallic = 0.02f, roughness = 0.75f)
        val winSky = MatColor(0.56f, 0.78f, 0.96f, metallic = 0.1f, roughness = 0.1f, emissive = 0.85f)

        val w = (spec.fuselageRadius * 1.75f).coerceIn(3.4f, 5.4f)
        val h = 2.45f
        val zStart = -spec.fuselageLength * 0.30f
        val zEnd = spec.fuselageLength * 0.30f
        val floorY = -0.3f

        // Floor carpet & side walls
        m.addBox(0f, floorY, 0f, w, 0.16f, zEnd - zStart, carpet)
        m.addBox(-w * 0.5f, floorY + h * 0.5f, 0f, 0.16f, h, zEnd - zStart, wallCol)
        m.addBox(w * 0.5f, floorY + h * 0.5f, 0f, 0.16f, h, zEnd - zStart, wallCol)
        // Curved ceiling + warm mood lighting strip
        m.addBox(0f, floorY + h, 0f, w * 0.92f, 0.16f, zEnd - zStart, wallCol)
        m.addBox(0f, floorY + h - 0.10f, 0f, 0.32f, 0.06f, zEnd - zStart - 1f, ledWarm)

        // Overhead bins + illuminated cabin windows
        for (side in listOf(-1f, 1f)) {
            m.addBox(side * (w * 0.34f), floorY + h - 0.42f, 0f, 0.88f, 0.48f, zEnd - zStart - 0.8f, binCol)
            var wz = zStart + 1.4f
            while (wz < zEnd - 1.0f) {
                m.addBox(side * (w * 0.48f - 0.08f), floorY + 1.25f, wz, 0.06f, 0.48f, 0.34f, winSky)
                wz += 1.45f
            }
        }

        // Rows of contoured passenger seats leaving generous walkable center aisle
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
                    m.addBox(sx, floorY + 1.22f, rz + 0.23f, 0.38f, 0.18f, 0.11f, headrest) // headrest
                }
            }
            rz += if (rowIdx < 2) 1.45f else 1.22f
            rowIdx++
        }
        // Galley counter aft
        m.addBox(-w * 0.32f, floorY + 0.65f, zEnd - 0.8f, 1.1f, 1.25f, 0.7f, binCol)
        m.addBox(w * 0.32f, floorY + 0.65f, zEnd - 0.8f, 1.1f, 1.25f, 0.7f, binCol)
        return m.build()
    }

    private fun buildCockpitInterior(spec: AircraftSpec): GlMesh {
        val m = MeshAccumulator(8000)
        val dash = MatColor(0.14f, 0.17f, 0.22f, metallic = 0.25f, roughness = 0.60f)
        val trim = MatColor(0.24f, 0.28f, 0.34f, metallic = 0.35f, roughness = 0.48f)
        val seatCol = MatColor(0.19f, 0.22f, 0.27f, metallic = 0.06f, roughness = 0.80f)
        val pfdGlow = MatColor(0.12f, 0.68f, 0.96f, metallic = 0.05f, roughness = 0.18f, emissive = 1.05f)
        val ndGlow = MatColor(0.18f, 0.86f, 0.54f, metallic = 0.05f, roughness = 0.18f, emissive = 0.95f)
        val ecamGlow = MatColor(0.95f, 0.68f, 0.20f, metallic = 0.05f, roughness = 0.18f, emissive = 0.85f)
        val floorCol = MatColor(0.10f, 0.12f, 0.16f, metallic = 0.08f, roughness = 0.85f)

        val cz = -spec.fuselageLength * 0.39f
        val fy = -0.30f
        // Floor & glareshield
        m.addBox(0f, fy, cz, 3.3f, 0.12f, 3.2f, floorCol)
        m.addBox(0f, fy + 0.92f, cz - 1.15f, 3.0f, 0.72f, 0.72f, dash)
        m.addBox(0f, fy + 1.32f, cz - 1.08f, 3.1f, 0.12f, 0.85f, trim)
        // Center pedestal & throttle quadrant
        m.addBox(0f, fy + 0.55f, cz - 0.35f, 0.56f, 0.88f, 1.35f, dash)
        m.addBox(-0.10f, fy + 1.10f, cz - 0.45f, 0.09f, 0.26f, 0.09f, trim)
        m.addBox(0.10f, fy + 1.10f, cz - 0.45f, 0.09f, 0.26f, 0.09f, trim)
        // Glass cockpit screens (PFD / ND / ECAM / ND / PFD)
        m.addBox(-0.98f, fy + 0.98f, cz - 0.78f, 0.42f, 0.34f, 0.04f, pfdGlow)
        m.addBox(-0.50f, fy + 0.98f, cz - 0.78f, 0.42f, 0.34f, 0.04f, ndGlow)
        m.addBox(0.00f, fy + 0.96f, cz - 0.78f, 0.44f, 0.36f, 0.04f, ecamGlow)
        m.addBox(0.50f, fy + 0.98f, cz - 0.78f, 0.42f, 0.34f, 0.04f, ndGlow)
        m.addBox(0.98f, fy + 0.98f, cz - 0.78f, 0.42f, 0.34f, 0.04f, pfdGlow)
        // Pilot & Co-pilot seats + overhead panel
        for (side in listOf(-0.68f, 0.68f)) {
            m.addBox(side, fy + 0.48f, cz + 0.28f, 0.58f, 0.14f, 0.56f, seatCol)
            m.addBox(side, fy + 0.96f, cz + 0.56f, 0.56f, 0.88f, 0.12f, seatCol)
            if (spec.stickType == ControlStickType.YOKE) {
                m.addCylinderY(side, fy + 0.2f, fy + 0.82f, cz - 0.55f, 0.05f, 0.05f, 8, trim)
                m.addBox(side, fy + 0.84f, cz - 0.55f, 0.42f, 0.06f, 0.06f, dash)
            } else {
                m.addCylinderY(side * 1.45f, fy + 0.68f, fy + 0.98f, cz - 0.30f, 0.04f, 0.03f, 8, dash)
            }
        }
        m.addBox(0f, fy + 2.02f, cz - 0.45f, 1.55f, 0.10f, 1.25f, dash)
        return m.build()
    }

    /**
     * Builds an articulated, sculpted human figure (captain or passenger) with head, eyes,
     * brows, nose, ears, hair cap, neck, jacket/shirt torso, arms, hands, legs & shoes.
     */
    fun buildHumanRig(shirtHex: Long, pantsHex: Long, skinHex: Long, hairHex: Long, isPilot: Boolean = false): HumanRigMeshes {
        val skin = MatColor.fromHex(skinHex, metallic = 0.02f, roughness = 0.62f)
        val hair = MatColor.fromHex(hairHex, metallic = 0.05f, roughness = 0.72f)
        val shirt = MatColor.fromHex(shirtHex, metallic = 0.04f, roughness = 0.75f)
        val pants = MatColor.fromHex(pantsHex, metallic = 0.04f, roughness = 0.78f)
        val eyeWhite = MatColor(0.95f, 0.96f, 0.98f, roughness = 0.2f)
        val eyeDark = MatColor(0.08f, 0.10f, 0.14f, roughness = 0.15f)
        val shoe = MatColor(0.11f, 0.11f, 0.13f, metallic = 0.12f, roughness = 0.55f)
        val goldStripe = MatColor(0.95f, 0.78f, 0.22f, metallic = 0.8f, roughness = 0.25f)

        val core = MeshAccumulator(8000)
        // Pelvis & tapered torso
        core.addEllipsoid(0f, 0.92f, 0f, 0.18f, 0.11f, 0.12f, 12, 8, pants)
        core.addCylinderY(0f, 0.96f, 1.42f, 0f, 0.17f, 0.21f, 14, shirt, capTop = true, capBot = true)
        core.addEllipsoid(0f, 1.38f, 0f, 0.22f, 0.10f, 0.13f, 14, 8, shirt)
        if (isPilot) {
            // Tie & shoulder epaulettes
            core.addBox(0f, 1.24f, -0.175f, 0.05f, 0.28f, 0.02f, eyeDark)
            core.addBox(-0.18f, 1.44f, 0f, 0.11f, 0.02f, 0.08f, goldStripe)
            core.addBox(0.18f, 1.44f, 0f, 0.11f, 0.02f, 0.08f, goldStripe)
        }
        // Neck
        core.addCylinderY(0f, 1.44f, 1.56f, 0f, 0.068f, 0.065f, 10, skin)
        // Sculpted Head + Ears + Nose + Eyes + Eyebrows + Lips + Hair
        core.addEllipsoid(0f, 1.66f, 0f, 0.108f, 0.132f, 0.116f, 14, 12, skin)
        core.addEllipsoid(-0.108f, 1.66f, 0.01f, 0.018f, 0.032f, 0.024f, 6, 6, skin) // left ear
        core.addEllipsoid(0.108f, 1.66f, 0.01f, 0.018f, 0.032f, 0.024f, 6, 6, skin)  // right ear
        core.addEllipsoid(0f, 1.65f, -0.118f, 0.018f, 0.028f, 0.026f, 8, 6, skin)   // nose
        // Eyes (facing -Z forward)
        for (ex in listOf(-0.042f, 0.042f)) {
            core.addEllipsoid(ex, 1.685f, -0.098f, 0.020f, 0.013f, 0.010f, 8, 6, eyeWhite)
            core.addEllipsoid(ex, 1.685f, -0.106f, 0.009f, 0.009f, 0.006f, 6, 6, eyeDark)
            core.addBox(ex, 1.712f, -0.100f, 0.038f, 0.009f, 0.012f, hair) // eyebrow
        }
        // Subtle lips
        core.addEllipsoid(0f, 1.605f, -0.104f, 0.028f, 0.008f, 0.010f, 8, 4, MatColor(0.68f, 0.36f, 0.34f, roughness = 0.55f))
        // Hair cap / Pilot cap
        core.addEllipsoid(0f, 1.715f, 0.015f, 0.116f, 0.095f, 0.122f, 14, 10, hair)
        if (isPilot) {
            core.addCylinderY(0f, 1.74f, 1.80f, 0f, 0.122f, 0.135f, 14, pants, capTop = true)
            core.addBox(0f, 1.74f, -0.125f, 0.16f, 0.02f, 0.10f, eyeDark) // visor
            core.addBox(0f, 1.775f, -0.126f, 0.045f, 0.035f, 0.02f, goldStripe) // badge
        }

        // Articulated Arms (pivoted at shoulder local origin 0,0,0)
        fun makeArm(): GlMesh {
            val a = MeshAccumulator(2000)
            a.addEllipsoid(0f, 0f, 0f, 0.068f, 0.068f, 0.068f, 10, 8, shirt)
            a.addCylinderY(0f, -0.32f, 0f, 0f, 0.052f, 0.064f, 10, shirt)
            a.addCylinderY(0f, -0.58f, -0.32f, 0f, 0.040f, 0.050f, 10, skin)
            a.addEllipsoid(0f, -0.62f, -0.01f, 0.040f, 0.056f, 0.032f, 8, 6, skin) // hand
            return a.build()
        }

        // Articulated Legs (pivoted at hip local origin 0,0,0)
        fun makeLeg(): GlMesh {
            val l = MeshAccumulator(2000)
            l.addCylinderY(0f, -0.44f, 0f, 0f, 0.078f, 0.095f, 10, pants)
            l.addCylinderY(0f, -0.84f, -0.44f, 0f, 0.056f, 0.076f, 10, pants)
            l.addEllipsoid(0f, -0.88f, -0.06f, 0.058f, 0.048f, 0.125f, 10, 6, shoe) // sculpted shoe
            return l.build()
        }

        return HumanRigMeshes(core.build(), makeArm(), makeArm(), makeLeg(), makeLeg())
    }
}
