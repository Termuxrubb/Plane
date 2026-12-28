package com.example.render

import com.example.core.*
import kotlin.math.*

data class AirportMeshSet(
    val staticWorld: GlMesh,
    val emissiveLights: GlMesh,
    val radarDish: GlMesh,
    val windsock: GlMesh
) {
    fun dispose() {
        staticWorld.dispose()
        emissiveLights.dispose()
        radarDish.dispose()
        windsock.dispose()
    }
}

object WorldAndAirportMeshes {

    /**
     * Builds a rich international airport environment centered at world origin (or translated to destination airport).
     * Runway runs along the Z axis from z = +runwayHalf (threshold behind player at spawn)
     * to z = -runwayHalf (departure end ahead toward -Z).
     * Terminal, control tower, hangars & apron sit cleanly on the west side (-X).
     */
    fun buildAirport(airport: AirportSpec): AirportMeshSet {
        val w = MeshAccumulator(64000)
        val lights = MeshAccumulator(18000)

        val accent = MatColor.fromHex(airport.terminalAccentHex, metallic = 0.28f, roughness = 0.30f)
        val asphalt = MatColor(0.14f, 0.15f, 0.17f, metallic = 0.04f, roughness = 0.84f)
        val taxiAsphalt = MatColor(0.19f, 0.20f, 0.22f, metallic = 0.04f, roughness = 0.80f)
        val apronConc = MatColor(0.46f, 0.47f, 0.49f, metallic = 0.03f, roughness = 0.86f)
        val whitePaint = MatColor(0.93f, 0.94f, 0.95f, metallic = 0.02f, roughness = 0.62f)
        val yellowPaint = MatColor(0.95f, 0.75f, 0.14f, metallic = 0.02f, roughness = 0.56f)
        val redPaint = MatColor(0.86f, 0.20f, 0.16f, metallic = 0.08f, roughness = 0.48f)
        val steelCol = MatColor(0.60f, 0.64f, 0.69f, metallic = 0.76f, roughness = 0.30f)
        val darkSteel = MatColor(0.24f, 0.27f, 0.31f, metallic = 0.72f, roughness = 0.40f)
        val roofCol = MatColor(0.78f, 0.81f, 0.85f, metallic = 0.48f, roughness = 0.34f)
        val glassTerminal = MatColor(0.12f, 0.28f, 0.42f, metallic = 0.84f, roughness = 0.08f)
        val warmWin = MatColor(0.98f, 0.87f, 0.60f, metallic = 0.10f, roughness = 0.18f, emissive = 1.05f)
        val concLight = MatColor(0.64f, 0.66f, 0.68f, metallic = 0.04f, roughness = 0.80f)
        val towerGlass = MatColor(0.10f, 0.29f, 0.38f, metallic = 0.78f, roughness = 0.07f, emissive = 0.35f)
        val hangarCol = MatColor(0.68f, 0.71f, 0.75f, metallic = 0.40f, roughness = 0.46f)
        val tyre = MatColor(0.08f, 0.08f, 0.09f, roughness = 0.88f)
        val grassBase = when (airport.biome) {
            AirportBiome.DESERT_ARID -> MatColor(0.72f, 0.60f, 0.42f, roughness = 0.95f)
            AirportBiome.COASTAL_HUMID, AirportBiome.TROPICAL_ISLAND -> MatColor(0.19f, 0.42f, 0.21f, roughness = 0.92f)
            AirportBiome.TEMPERATE_GREEN -> MatColor(0.23f, 0.44f, 0.23f, roughness = 0.92f)
            AirportBiome.URBAN_PLAINS -> MatColor(0.31f, 0.44f, 0.24f, roughness = 0.92f)
        }

        val rLen = airport.runwayLengthM.coerceIn(2200f, 4400f)
        val rHalf = rLen * 0.5f
        val rWid = airport.runwayWidthM.coerceIn(45f, 65f)

        // Flat plateau base pad
        w.addBox(-85f, -0.35f, 0f, 540f, 0.65f, rLen + 560f, grassBase)

        // Main Runway surface & shoulders
        w.addBox(0f, 0.02f, 0f, rWid, 0.08f, rLen, asphalt)
        w.addBox(-rWid * 0.58f, 0.0f, 0f, rWid * 0.16f, 0.06f, rLen, taxiAsphalt)
        w.addBox(rWid * 0.58f, 0.0f, 0f, rWid * 0.16f, 0.06f, rLen, taxiAsphalt)

        // Subtle dark rubber tire-skid touchdown zones
        val skidMat = MatColor(0.08f, 0.08f, 0.09f, roughness = 0.92f)
        for (endSign in listOf(-1f, 1f)) {
            w.addBox(0f, 0.066f, endSign * (rHalf - 340f), 14f, 0.01f, 220f, skidMat)
        }

        // Runway centerline dashes & side edge lines
        var zMark = -rHalf + 90f
        while (zMark < rHalf - 90f) {
            w.addBox(0f, 0.075f, zMark, 1.1f, 0.02f, 28f, whitePaint)
            zMark += 56f
        }
        for (sx in listOf(-rWid * 0.46f, rWid * 0.46f)) {
            w.addBox(sx, 0.075f, 0f, 0.95f, 0.02f, rLen - 40f, whitePaint)
        }
        // Threshold piano keys, aiming point giant blocks, touchdown zone bars & yellow blast pad chevrons
        for (endSign in listOf(-1f, 1f)) {
            val zEnd = endSign * (rHalf - 36f)
            for (k in -5..5) {
                if (k == 0) continue
                w.addBox(k * 4.2f, 0.076f, zEnd, 2.0f, 0.02f, 34f, whitePaint)
            }
            // Aiming point blocks (300m in from threshold)
            val aimZ = endSign * (rHalf - 300f)
            w.addBox(-12.5f, 0.077f, aimZ, 7.5f, 0.02f, 44f, whitePaint)
            w.addBox(12.5f, 0.077f, aimZ, 7.5f, 0.02f, 44f, whitePaint)
            // Touchdown zone bars
            for (td in listOf(180f, 440f)) {
                val tz = endSign * (rHalf - td)
                w.addBox(-11f, 0.076f, tz, 6f, 0.02f, 22f, whitePaint)
                w.addBox(11f, 0.076f, tz, 6f, 0.02f, 22f, whitePaint)
            }
            // Blast pad yellow chevron stripes beyond runway end
            for (b in 0..2) {
                val bz = endSign * (rHalf + 22f + b * 24f)
                w.addBox(-8f, 0.072f, bz, 16f, 0.02f, 2.2f, yellowPaint)
                w.addBox(8f, 0.072f, bz, 16f, 0.02f, 2.2f, yellowPaint)
            }
        }

        // Parallel Taxiway + connectors + hold-short double yellow bars + Apron ramp
        val taxiX = -115f
        w.addBox(taxiX, 0.02f, 0f, 32f, 0.08f, rLen * 0.86f, taxiAsphalt)
        w.addBox(taxiX, 0.07f, 0f, 0.65f, 0.02f, rLen * 0.84f, yellowPaint)
        for (cz in listOf(-rHalf * 0.72f, -260f, 260f, rHalf * 0.72f)) {
            w.addBox(taxiX * 0.5f, 0.02f, cz, 115f, 0.075f, 30f, taxiAsphalt)
            w.addBox(taxiX * 0.5f, 0.07f, cz, 108f, 0.02f, 0.6f, yellowPaint)
            // Runway hold-short double yellow bars
            w.addBox(-52f, 0.076f, cz, 0.75f, 0.02f, 28f, yellowPaint)
            w.addBox(-50f, 0.076f, cz, 0.75f, 0.02f, 28f, yellowPaint)
            // Illuminated yellow taxiway sign board
            w.addBox(-60f, 1.3f, cz - 18f, 1.2f, 1.4f, 4.2f, darkSteel)
            lights.addBox(-59.3f, 1.3f, cz - 18f, 0.1f, 0.95f, 3.6f, MatColor(0.95f, 0.72f, 0.10f, emissive = 1.4f))
        }
        w.addBox(-195f, 0.02f, 0f, 155f, 0.08f, 440f, apronConc)

        // Lead-in yellow gate lines + red safety stop boxes on apron
        for (gz in listOf(-120f, 0f, 120f)) {
            w.addBox(-175f, 0.072f, gz, 95f, 0.02f, 0.55f, yellowPaint)
            w.addBox(-208f, 0.072f, gz, 0.6f, 0.02f, 8f, yellowPaint)
            w.addBox(-186f, 0.071f, gz, 42f, 0.015f, 46f, MatColor(0.42f, 0.43f, 0.45f, roughness = 0.88f))
            w.addBox(-165f, 0.073f, gz, 0.5f, 0.02f, 46f, redPaint)
        }

        // Architectural Curved-Roof Glass Passenger Terminal Building (West of apron)
        val termX = -295f
        val termLen = 368f
        val termDep = 64f
        val termH = 20f
        w.addBox(termX, termH * 0.5f, 0f, termDep, termH, termLen, glassTerminal)
        w.addBox(termX + termDep * 0.51f, 5.5f, 0f, 0.5f, 6.4f, termLen - 16f, warmWin)
        w.addBox(termX + termDep * 0.51f, 13.8f, 0f, 0.5f, 4.8f, termLen - 22f, warmWin)
        // Exterior architectural steel mullion columns every 18m
        var mz = -termLen * 0.46f
        while (mz <= termLen * 0.46f) {
            w.addBox(termX + termDep * 0.525f, termH * 0.5f, mz, 1.35f, termH, 1.35f, steelCol)
            w.addCylinderY(termX + termDep * 0.62f, 0f, termH - 0.8f, mz, 0.42f, 0.52f, 8, darkSteel)
            mz += 18.5f
        }
        // Horizontal floor spandrel bands + overhanging cantilevered canopy
        w.addBox(termX + termDep * 0.52f, 9.8f, 0f, 1.8f, 1.4f, termLen + 2f, steelCol)
        w.addBox(termX + termDep * 0.66f, termH - 0.5f, 0f, 14f, 1.2f, termLen + 6f, roofCol)
        // Vaulted canopy roof + structural steel arch ribs + skylight strips
        for (i in 0 until 9) {
            val zOff = -termLen * 0.48f + i * (termLen * 0.96f / 8f)
            w.addCylinderZ(termX + 10f, termH - 3f, zOff - 1.3f, zOff + 1.3f, 44f, 44f, 18, steelCol)
        }
        w.addEllipsoid(termX + 6f, termH + 1.8f, 0f, termDep * 0.70f, 7.8f, termLen * 0.53f, 22, 10, roofCol)
        w.addBox(termX + 6f, termH + 9.2f, 0f, 9f, 0.8f, termLen * 0.76f, glassTerminal) // skylight spine
        w.addBox(termX + termDep * 0.55f, termH - 1.0f, 0f, 2.4f, 2.6f, termLen * 0.96f, accent)

        // Detailed Extendable Jet Bridges with corrugated bellows, glazing, rotunda & wheel bogies
        for (gz in listOf(-120f, 0f, 120f)) {
            w.addCylinderY(termX + 34f, 0f, 8.2f, gz, 3.6f, 3.6f, 12, steelCol) // rotunda
            w.addBox(termX + 54f, 4.4f, gz, 46f, 3.5f, 3.6f, steelCol)
            w.addBox(termX + 54f, 4.5f, gz + 1.85f, 42f, 1.4f, 0.1f, glassTerminal)
            w.addBox(termX + 54f, 4.5f, gz - 1.85f, 42f, 1.4f, 0.1f, glassTerminal)
            for (rib in -3..3) {
                w.addBox(termX + 54f + rib * 6.2f, 4.4f, gz, 0.35f, 3.7f, 3.9f, darkSteel)
            }
            // Bogie column + rubber wheels
            w.addCylinderY(termX + 75f, 0.55f, 4.2f, gz, 0.52f, 0.62f, 10, steelCol)
            w.addCylinderX(termX + 74.2f, termX + 75.8f, 0.55f, gz - 1.2f, 0.55f, 0.55f, 10, tyre)
            w.addCylinderX(termX + 74.2f, termX + 75.8f, 0.55f, gz + 1.2f, 0.55f, 0.55f, 10, tyre)
            // Accordion cab head
            w.addBox(termX + 79f, 4.5f, gz, 3.8f, 4.1f, 4.2f, accent)
            w.addBox(termX + 81.2f, 4.5f, gz, 0.9f, 4.2f, 4.3f, tyre)
        }

        // Flared Octagonal ATC Control Tower with vertical concrete fins, observation catwalk & cab mullions
        val twX = -268f
        val twZ = -245f
        w.addBox(twX, 4.2f, twZ, 26f, 8.4f, 24f, concLight) // base ops lobby
        w.addCylinderY(twX, 8f, 48f, twZ, 8.2f, 5.4f, 8, concLight)
        for (a in 0 until 4) {
            val ang = a * (Math.PI.toFloat() * 0.5f)
            w.addBox(twX + cos(ang) * 7.0f, 26f, twZ + sin(ang) * 7.0f, 1.4f, 38f, 1.4f, steelCol)
        }
        w.addCylinderY(twX, 46f, 50f, twZ, 6.2f, 10.6f, 8, steelCol) // catwalk flare
        w.addCylinderY(twX, 49.8f, 51.0f, twZ, 11.4f, 11.4f, 12, darkSteel) // railing rim
        w.addCylinderY(twX, 50.8f, 56.8f, twZ, 10.0f, 11.6f, 12, towerGlass) // angled observation cab
        for (i in 0 until 12) {
            val a = i * (Math.PI * 2.0).toFloat() / 12f
            w.addBox(twX + cos(a) * 10.8f, 53.8f, twZ + sin(a) * 10.8f, 0.42f, 6.1f, 0.42f, darkSteel)
        }
        w.addCylinderY(twX, 56.8f, 59.8f, twZ, 12.6f, 4.5f, 12, roofCol)
        w.addBox(twX, 49.5f, twZ, 22.0f, 1.1f, 22.0f, accent)

        // Arched Steel Maintenance Hangars with recessed bay door louvers
        for (hz in listOf(270f, 355f)) {
            val hx = -255f
            w.addBox(hx, 9.5f, hz, 74f, 19f, 56f, hangarCol)
            w.addEllipsoid(hx, 18.8f, hz, 39f, 9.5f, 29f, 18, 8, roofCol)
            for (rib in -2..2) {
                w.addCylinderX(hx - 37.5f, hx + 37.5f, 19f, hz + rib * 12f, 0.6f, 0.6f, 6, steelCol)
            }
            w.addBox(hx + 37.2f, 7.5f, hz, 0.6f, 14f, 44f, darkSteel)
            w.addBox(hx + 37.5f, 16.5f, hz, 0.9f, 2.0f, 48f, accent)
        }

        // Fuel Farm Cylindrical Tanks with catwalk ladder ring
        for (i in 0..2) {
            val fx = -280f
            val fz = 445f + i * 34f
            w.addCylinderY(fx, 0f, 13.5f, fz, 11.2f, 11.2f, 20, whitePaint)
            w.addEllipsoid(fx, 13.5f, fz, 11.2f, 2.9f, 11.2f, 16, 6, roofCol)
            w.addCylinderY(fx, 9.2f, 10.8f, fz, 11.35f, 11.35f, 20, accent)
            w.addBox(fx + 11.6f, 7f, fz, 0.45f, 13f, 0.9f, steelCol)
        }

        // Windsock Mast near runway edge (actual sock rotates with wind in renderer!)
        w.addCylinderY(56f, 0f, 7.2f, rHalf - 210f, 0.16f, 0.10f, 8, whitePaint)

        // Apron Floodlight Masts + Perimeter Fence Posts
        for (mzPost in listOf(-175f, -58f, 58f, 175f)) {
            w.addCylinderY(-240f, 0f, 25f, mzPost, 0.36f, 0.22f, 8, steelCol)
            w.addBox(-239f, 25.4f, mzPost, 2.8f, 1.3f, 5.6f, darkSteel)
            lights.addBox(-237.5f, 25.2f, mzPost, 0.4f, 0.9f, 4.9f, MatColor(1f, 0.96f, 0.86f, emissive = 1.95f))
        }
        var fz = -380f
        while (fz <= 380f) {
            w.addCylinderY(68f, 0f, 3.2f, fz, 0.10f, 0.10f, 5, darkSteel)
            fz += 38f
        }

        // Runway Lights (Edge white, Threshold green/red, Approach centerline, PAPI 4-bar)
        val whiteLight = MatColor(1.0f, 0.97f, 0.88f, emissive = 2.0f)
        val greenLight = MatColor(0.18f, 1.0f, 0.40f, emissive = 2.2f)
        val redLight = MatColor(1.0f, 0.22f, 0.18f, emissive = 2.2f)
        val blueLight = MatColor(0.18f, 0.56f, 1.0f, emissive = 1.9f)

        var lz = -rHalf + 20f
        while (lz <= rHalf - 20f) {
            lights.addEllipsoid(-rWid * 0.52f, 0.55f, lz, 0.55f, 0.55f, 0.55f, 6, 4, whiteLight)
            lights.addEllipsoid(rWid * 0.52f, 0.55f, lz, 0.55f, 0.55f, 0.55f, 6, 4, whiteLight)
            if (lz > -rHalf * 0.85f && lz < rHalf * 0.85f) {
                lights.addEllipsoid(taxiX - 16.5f, 0.45f, lz, 0.45f, 0.45f, 0.45f, 6, 4, blueLight)
                lights.addEllipsoid(taxiX + 16.5f, 0.45f, lz, 0.45f, 0.45f, 0.45f, 6, 4, blueLight)
            }
            lz += 110f
        }
        for (x in -24..24 step 6) {
            lights.addEllipsoid(x.toFloat(), 0.55f, rHalf - 4f, 0.65f, 0.55f, 0.65f, 6, 4, greenLight)
            lights.addEllipsoid(x.toFloat(), 0.55f, -rHalf + 4f, 0.65f, 0.55f, 0.65f, 6, 4, redLight)
        }
        for (step in 1..6) {
            val az = rHalf + step * 58f
            lights.addEllipsoid(0f, 1.8f, az, 0.9f, 0.7f, 0.9f, 6, 4, whiteLight)
            if (step % 2 == 0) {
                lights.addEllipsoid(-10f, 1.8f, az, 0.7f, 0.6f, 0.7f, 6, 4, whiteLight)
                lights.addEllipsoid(10f, 1.8f, az, 0.7f, 0.6f, 0.7f, 6, 4, whiteLight)
            }
        }
        for (pi in 0..3) {
            val pCol = if (pi < 2) whiteLight else redLight
            lights.addEllipsoid(-rWid * 0.68f - pi * 3.8f, 0.9f, rHalf - 290f, 0.75f, 0.65f, 0.75f, 6, 4, pCol)
        }
        lights.addEllipsoid(twX, 62.0f, twZ, 1.2f, 0.95f, 1.2f, 8, 6, greenLight)

        // Distant City Skyline with architectural setbacks, rooftop crowns & glowing window strips
        val bldMatA = MatColor(0.24f, 0.29f, 0.37f, metallic = 0.48f, roughness = 0.30f)
        val bldMatB = MatColor(0.32f, 0.36f, 0.44f, metallic = 0.52f, roughness = 0.28f)
        val seed = airport.code.hashCode()
        for (i in 0 until 28) {
            val ang = (i * 0.24f) + 0.35f
            val dist = 620f + MathUtil.hash2D(i, seed) * 780f
            val bx = -420f - abs(sin(ang)) * dist
            val bz = -720f + (i - 12) * 115f
            val bh = 42f + MathUtil.hash2D(seed, i * 3) * 155f
            val bw = 24f + MathUtil.hash2D(i * 5, seed) * 38f
            val bm = if (i % 2 == 0) bldMatA else bldMatB
            w.addBox(bx, bh * 0.5f, bz, bw, bh, bw * 0.85f, bm)
            // Architectural upper setback crown + spire
            if (bh > 80f) {
                w.addBox(bx, bh + 9f, bz, bw * 0.68f, 18f, bw * 0.58f, bm)
                w.addCylinderY(bx, bh + 18f, bh + 34f, bz, 0.6f, 0.15f, 6, steelCol)
                lights.addEllipsoid(bx, bh + 35f, bz, 0.95f, 0.95f, 0.95f, 6, 4, redLight)
            } else {
                lights.addEllipsoid(bx, bh + 2f, bz, 0.9f, 0.9f, 0.9f, 6, 4, redLight)
            }
            if (bh > 55f) {
                lights.addBox(bx + bw * 0.51f, bh * 0.55f, bz, 0.4f, bh * 0.62f, bw * 0.52f, MatColor(0.95f, 0.86f, 0.64f, emissive = 0.58f))
            }
        }

        // Branched Multi-Tier Trees around airport perimeter (trunk + limbs + asymmetric leaf canopy!)
        val trunkCol = MatColor(0.28f, 0.19f, 0.12f, roughness = 0.94f)
        val leafDark = when (airport.biome) {
            AirportBiome.DESERT_ARID -> MatColor(0.36f, 0.42f, 0.22f, roughness = 0.88f)
            else -> MatColor(0.13f, 0.33f, 0.14f, roughness = 0.86f)
        }
        val leafLit = when (airport.biome) {
            AirportBiome.DESERT_ARID -> MatColor(0.45f, 0.50f, 0.26f, roughness = 0.84f)
            else -> MatColor(0.22f, 0.47f, 0.19f, roughness = 0.82f)
        }
        val treeCount = if (airport.biome == AirportBiome.DESERT_ARID) 18 else 42
        for (t in 0 until treeCount) {
            val side = if (t % 2 == 0) 1f else -1f
            val tx = if (side > 0f) 95f + MathUtil.hash2D(t, 7) * 260f else -360f - MathUtil.hash2D(t, 13) * 180f
            val tz = -920f + t * 48f
            val h = 7.5f + MathUtil.hash2D(t, 29) * 8.5f
            // Tapered main trunk + secondary diverging branch stubs
            w.addCylinderY(tx, 0f, h * 0.56f, tz, 0.60f, 0.32f, 8, trunkCol)
            w.addBox(tx + 0.8f, h * 0.48f, tz - 0.5f, 1.8f, 0.28f, 0.28f, trunkCol)
            w.addBox(tx - 0.8f, h * 0.52f, tz + 0.4f, 1.6f, 0.26f, 0.26f, trunkCol)
            // Layered asymmetric foliage puffs
            w.addEllipsoid(tx, h * 0.66f, tz, 3.3f, 2.2f, 3.1f, 10, 6, leafDark)
            w.addEllipsoid(tx + 1.3f, h * 0.78f, tz - 0.8f, 2.4f, 1.9f, 2.3f, 10, 6, leafLit)
            w.addEllipsoid(tx - 1.1f, h * 0.82f, tz + 0.7f, 2.1f, 1.7f, 2.1f, 9, 6, leafDark)
            w.addEllipsoid(tx - 0.2f, h * 0.98f, tz + 0.2f, 1.9f, 1.5f, 1.8f, 8, 6, leafLit)
        }

        // Radar Dish mesh (rotates continuously on top of ATC Tower)
        val radar = MeshAccumulator(800)
        radar.addCylinderY(0f, 0f, 1.9f, 0f, 0.48f, 0.36f, 8, steelCol)
        radar.addBox(0f, 2.1f, 0f, 5.8f, 1.25f, 0.56f, whitePaint)
        radar.addBox(0f, 2.1f, 0.36f, 5.1f, 0.72f, 0.25f, accent)

        // Striped Aviation Windsock (rotates with wind direction in renderer)
        val sock = MeshAccumulator(1000)
        val orange = MatColor(0.96f, 0.36f, 0.08f, roughness = 0.72f)
        for (seg in 0..4) {
            val z0 = seg * 0.72f
            val z1 = (seg + 1) * 0.72f
            val r0 = 0.46f - seg * 0.058f
            val r1 = 0.46f - (seg + 1) * 0.058f
            sock.addCylinderZ(0f, -seg * 0.08f, z0, z1, r0, r1, 12, if (seg % 2 == 0) orange else whitePaint)
        }

        return AirportMeshSet(w.build(), lights.build(), radar.build(), sock.build())
    }

    /**
     * Builds detailed procedural airport service vehicles with wheel arches, fenders, sloped glass,
     * headlights, red brake taillights, amber rotating beacons & roof equipment.
     */
    fun buildVehicleMesh(kind: VehicleKind, colorHex: Long): GlMesh {
        val m = MeshAccumulator(5500)
        val paint = MatColor.fromHex(colorHex, metallic = 0.38f, roughness = 0.26f)
        val white = MatColor(0.93f, 0.95f, 0.96f, metallic = 0.24f, roughness = 0.32f)
        val glass = MatColor(0.08f, 0.17f, 0.26f, metallic = 0.86f, roughness = 0.08f)
        val dark = MatColor(0.14f, 0.15f, 0.17f, metallic = 0.42f, roughness = 0.62f)
        val tyre = MatColor(0.08f, 0.08f, 0.09f, roughness = 0.88f)
        val rim = MatColor(0.78f, 0.81f, 0.85f, metallic = 0.88f, roughness = 0.22f)
        val headL = MatColor(1f, 0.96f, 0.82f, emissive = 1.9f)
        val tailL = MatColor(0.98f, 0.16f, 0.12f, emissive = 1.4f)
        val amberBeacon = MatColor(1f, 0.68f, 0.10f, emissive = 2.0f)

        fun addWheel(wx: Float, wz: Float, r: Float) {
            m.addCylinderX(wx - 0.19f, wx + 0.19f, r, wz, r, r, 14, tyre)
            m.addCylinderX(wx - 0.21f, wx + 0.21f, r, wz, r * 0.48f, r * 0.48f, 10, rim)
        }

        when (kind) {
            VehicleKind.SHUTTLE_BUS -> {
                m.addEllipsoid(0f, 1.55f, 0f, 1.40f, 1.18f, 5.25f, 16, 10, paint)
                m.addBox(0f, 1.38f, 0f, 2.58f, 2.02f, 8.85f, paint)
                m.addBox(0f, 1.92f, 0f, 2.63f, 0.74f, 7.65f, glass)
                m.addBox(0f, 2.56f, 0f, 2.18f, 0.22f, 7.25f, white)
                // Roof HVAC pods + bumpers + mirrors
                m.addBox(0f, 2.75f, -1.5f, 1.3f, 0.28f, 1.8f, dark)
                m.addBox(0f, 2.75f, 1.8f, 1.3f, 0.28f, 1.6f, dark)
                m.addBox(0f, 0.54f, -4.65f, 2.5f, 0.28f, 0.35f, dark)
                m.addBox(-1.42f, 1.85f, -3.95f, 0.24f, 0.36f, 0.12f, dark)
                m.addBox(1.42f, 1.85f, -3.95f, 0.24f, 0.36f, 0.12f, dark)
                for (wz in listOf(-3.1f, 3.0f)) {
                    addWheel(-1.28f, wz, 0.48f); addWheel(1.28f, wz, 0.48f)
                }
                m.addEllipsoid(-0.88f, 0.78f, -4.78f, 0.18f, 0.14f, 0.14f, 8, 6, headL)
                m.addEllipsoid(0.88f, 0.78f, -4.78f, 0.18f, 0.14f, 0.14f, 8, 6, headL)
                m.addEllipsoid(-0.88f, 0.78f, 4.78f, 0.18f, 0.12f, 0.12f, 8, 6, tailL)
                m.addEllipsoid(0.88f, 0.78f, 4.78f, 0.18f, 0.12f, 0.12f, 8, 6, tailL)
            }
            VehicleKind.FUEL_TANKER -> {
                m.addBox(0f, 1.36f, -3.2f, 2.28f, 1.76f, 2.25f, white)
                m.addBox(0f, 1.74f, -4.08f, 1.98f, 0.68f, 0.62f, glass)
                m.addBox(0f, 0.56f, -4.35f, 2.34f, 0.28f, 0.28f, dark)
                m.addCylinderZ(0f, 1.65f, -1.6f, 4.15f, 1.20f, 1.20f, 18, white, capFront = true, capBack = true)
                m.addCylinderZ(0f, 1.65f, 0.5f, 2.3f, 1.23f, 1.23f, 18, paint)
                // Top safety walkway catwalk & rear hose cabinet
                m.addBox(0f, 2.90f, 1.2f, 0.72f, 0.08f, 4.8f, dark)
                m.addBox(0f, 1.25f, 4.35f, 1.65f, 0.95f, 0.55f, dark)
                m.addBox(0f, 0.62f, 0.4f, 2.15f, 0.35f, 8.3f, dark)
                for (wz in listOf(-3.1f, 1.4f, 3.1f)) {
                    addWheel(-1.19f, wz, 0.50f); addWheel(1.19f, wz, 0.50f)
                }
                m.addEllipsoid(0f, 2.38f, -3.2f, 0.17f, 0.14f, 0.17f, 8, 6, amberBeacon)
                m.addEllipsoid(-0.76f, 0.85f, -4.34f, 0.16f, 0.12f, 0.12f, 8, 6, headL)
                m.addEllipsoid(0.76f, 0.85f, -4.34f, 0.16f, 0.12f, 0.12f, 8, 6, headL)
                m.addEllipsoid(-0.82f, 0.85f, 4.66f, 0.15f, 0.10f, 0.10f, 6, 4, tailL)
                m.addEllipsoid(0.82f, 0.85f, 4.66f, 0.15f, 0.10f, 0.10f, 6, 4, tailL)
            }
            VehicleKind.BAGGAGE_TRACTOR -> {
                m.addBox(0f, 0.78f, 0f, 1.50f, 0.74f, 2.65f, paint)
                m.addBox(0f, 1.46f, 0.25f, 1.40f, 0.92f, 1.38f, glass)
                m.addBox(0f, 1.96f, 0.25f, 1.48f, 0.12f, 1.48f, white)
                m.addEllipsoid(0f, 2.14f, 0.25f, 0.15f, 0.12f, 0.15f, 6, 4, amberBeacon)
                m.addBox(0f, 0.62f, -1.42f, 1.52f, 0.20f, 0.24f, dark)
                for (wz in listOf(-0.95f, 0.95f)) {
                    addWheel(-0.78f, wz, 0.36f); addWheel(0.78f, wz, 0.36f)
                }
                // Tow hitch bar + luggage cart with colorful suitcases
                m.addBox(0f, 0.50f, 1.65f, 0.14f, 0.08f, 0.75f, dark)
                m.addBox(0f, 0.65f, 3.05f, 1.44f, 0.16f, 2.55f, dark)
                m.addBox(-0.28f, 0.98f, 2.65f, 0.62f, 0.48f, 0.88f, MatColor(0.78f, 0.22f, 0.24f, roughness = 0.62f))
                m.addBox(0.32f, 0.95f, 3.35f, 0.58f, 0.42f, 0.78f, MatColor(0.18f, 0.38f, 0.62f, roughness = 0.60f))
                m.addBox(0.05f, 1.35f, 2.95f, 0.78f, 0.36f, 0.66f, MatColor(0.24f, 0.52f, 0.36f, roughness = 0.64f))
                for (wz in listOf(2.25f, 3.85f)) {
                    addWheel(-0.74f, wz, 0.28f); addWheel(0.74f, wz, 0.28f)
                }
            }
            VehicleKind.OPS_VAN, VehicleKind.FOLLOW_ME -> {
                m.addEllipsoid(0f, 1.15f, 0f, 1.06f, 0.78f, 2.65f, 14, 8, paint)
                m.addBox(0f, 1.06f, 0.15f, 1.90f, 1.28f, 4.15f, paint)
                m.addBox(0f, 1.44f, -0.36f, 1.94f, 0.56f, 2.85f, glass)
                m.addBox(0f, 0.55f, -2.25f, 1.94f, 0.24f, 0.24f, dark)
                m.addBox(0f, 1.88f, -0.10f, 1.15f, 0.14f, 0.36f, dark)
                m.addEllipsoid(0f, 1.94f, -0.10f, 0.48f, 0.12f, 0.18f, 8, 6, amberBeacon)
                for (wz in listOf(-1.45f, 1.45f)) {
                    addWheel(-0.96f, wz, 0.38f); addWheel(0.96f, wz, 0.38f)
                }
                m.addEllipsoid(-0.62f, 0.68f, -2.30f, 0.14f, 0.10f, 0.10f, 6, 4, headL)
                m.addEllipsoid(0.62f, 0.68f, -2.30f, 0.14f, 0.10f, 0.10f, 6, 4, headL)
                m.addEllipsoid(-0.62f, 0.68f, 2.28f, 0.14f, 0.10f, 0.10f, 6, 4, tailL)
                m.addEllipsoid(0.62f, 0.68f, 2.28f, 0.14f, 0.10f, 0.10f, 6, 4, tailL)
            }
        }
        return m.build()
    }

    /** Volumetric-feel layered cloud puff cluster rendered overhead at cruise altitude. */
    fun buildCloudCluster(): GlMesh {
        val m = MeshAccumulator(3000)
        val cloudCol = MatColor(0.96f, 0.97f, 0.99f, metallic = 0.0f, roughness = 0.94f, emissive = 0.16f)
        m.addEllipsoid(0f, 0f, 0f, 190f, 40f, 130f, 12, 8, cloudCol)
        m.addEllipsoid(125f, -6f, 38f, 145f, 30f, 98f, 10, 7, cloudCol)
        m.addEllipsoid(-115f, -8f, -28f, 155f, 28f, 105f, 10, 7, cloudCol)
        m.addEllipsoid(22f, 26f, -15f, 100f, 34f, 78f, 10, 7, cloudCol)
        return m.build()
    }

    /** Simple glowing bulb sphere used for aircraft nav, strobe, beacon, and landing lights. */
    fun buildLightSphere(): GlMesh {
        val m = MeshAccumulator(800)
        m.addEllipsoid(0f, 0f, 0f, 1f, 1f, 1f, 8, 6, MatColor(1f, 1f, 1f, emissive = 2.6f))
        return m.build()
    }

    /** Soft dark ground contact shadow disc so aircraft, vehicles, and humans never appear floating. */
    fun buildShadowDisc(): GlMesh {
        val m = MeshAccumulator(320)
        val dark = MatColor(0.02f, 0.03f, 0.05f, metallic = 0f, roughness = 1f, emissive = 0f)
        val segs = 20
        val center = Vec3(0f, 0.06f, 0f)
        for (i in 0 until segs) {
            val a0 = (Math.PI * 2.0).toFloat() * i / segs
            val a1 = (Math.PI * 2.0).toFloat() * (i + 1) / segs
            val p0 = Vec3(cos(a0), 0.06f, sin(a0))
            val p1 = Vec3(cos(a1), 0.06f, sin(a1))
            m.addTri(center, p1, p0, dark, Vec3.UP, Vec3.UP, Vec3.UP)
        }
        return m.build()
    }

    /** Mobile passenger boarding airstairs with handrails parked at the forward left cabin door. */
    fun buildBoardingStairs(): GlMesh {
        val m = MeshAccumulator(2400)
        val rail = MatColor(0.88f, 0.90f, 0.92f, metallic = 0.65f, roughness = 0.28f)
        val stepCol = MatColor(0.24f, 0.27f, 0.31f, metallic = 0.4f, roughness = 0.65f)
        val accent = MatColor(0.05f, 0.65f, 0.91f, metallic = 0.2f, roughness = 0.3f)
        val tyre = MatColor(0.08f, 0.08f, 0.09f, roughness = 0.88f)
        m.addBox(0f, 0.55f, 0f, 1.9f, 0.55f, 4.8f, accent)
        for (wx in listOf(-0.98f, 0.98f)) {
            for (wz in listOf(-1.6f, 1.6f)) {
                m.addCylinderX(wx - 0.14f, wx + 0.14f, 0.35f, wz, 0.35f, 0.35f, 12, tyre)
            }
        }
        val steps = 11
        for (i in 0 until steps) {
            val t = i.toFloat() / (steps - 1)
            val sy = 0.6f + t * 2.8f
            val sx = -2.2f + t * 4.4f
            m.addBox(sx, sy, 0f, 0.44f, 0.12f, 1.65f, stepCol)
            m.addBox(sx, sy + 0.65f, -0.82f, 0.48f, 0.85f, 0.08f, rail)
            m.addBox(sx, sy + 0.65f, 0.82f, 0.48f, 0.85f, 0.08f, rail)
        }
        m.addBox(2.65f, 3.40f, 0f, 1.45f, 0.16f, 1.85f, stepCol)
        m.addBox(2.65f, 3.95f, -0.92f, 1.45f, 1.0f, 0.08f, rail)
        m.addBox(2.65f, 3.95f, 0.92f, 1.45f, 1.0f, 0.08f, rail)
        return m.build()
    }

    /** Translucent glowing approach glideslope ring guiding the player into destination runway. */
    fun buildApproachRing(): GlMesh {
        val m = MeshAccumulator(1600)
        val col = MatColor(0.18f, 0.96f, 0.56f, metallic = 0.1f, roughness = 0.2f, emissive = 1.9f)
        val segs = 24
        val rx = 42f; val ry = 22f
        val thick = 1.8f
        for (i in 0 until segs) {
            val a0 = (Math.PI * 2.0).toFloat() * i / segs
            val a1 = (Math.PI * 2.0).toFloat() * (i + 1) / segs
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val p00 = Vec3(c0 * (rx - thick), s0 * (ry - thick), 0f)
            val p10 = Vec3(c1 * (rx - thick), s1 * (ry - thick), 0f)
            val p11 = Vec3(c1 * rx, s1 * ry, 0f)
            val p01 = Vec3(c0 * rx, s0 * ry, 0f)
            m.addQuad(p00, p10, p11, p01, col, Vec3(0f, 0f, 1f), Vec3(0f, 0f, 1f), Vec3(0f, 0f, 1f), Vec3(0f, 0f, 1f))
            m.addQuad(p01, p11, p10, p00, col, Vec3(0f, 0f, -1f), Vec3(0f, 0f, -1f), Vec3(0f, 0f, -1f), Vec3(0f, 0f, -1f))
        }
        return m.build()
    }

    /** Large flat ocean mesh centered at origin, animated in OCEAN_VERT shader. */
    fun buildOceanGrid(): FloatArray {
        val grid = 40
        val half = 18000f
        val step = (half * 2f) / grid
        val verts = FloatArray(grid * grid * 6 * 3)
        var i = 0
        for (iz in 0 until grid) {
            val z0 = -half + iz * step
            val z1 = z0 + step
            for (ix in 0 until grid) {
                val x0 = -half + ix * step
                val x1 = x0 + step
                verts[i++] = x0; verts[i++] = -3.8f; verts[i++] = z0
                verts[i++] = x0; verts[i++] = -3.8f; verts[i++] = z1
                verts[i++] = x1; verts[i++] = -3.8f; verts[i++] = z1
                verts[i++] = x0; verts[i++] = -3.8f; verts[i++] = z0
                verts[i++] = x1; verts[i++] = -3.8f; verts[i++] = z1
                verts[i++] = x1; verts[i++] = -3.8f; verts[i++] = z0
            }
        }
        return verts
    }

    /** Unit cube vertices for sky dome rendering. */
    fun buildSkyCube(): FloatArray = floatArrayOf(
        -1f,  1f, -1f, -1f, -1f, -1f,  1f, -1f, -1f,  1f, -1f, -1f,  1f,  1f, -1f, -1f,  1f, -1f,
        -1f, -1f,  1f, -1f, -1f, -1f, -1f,  1f, -1f, -1f,  1f, -1f, -1f,  1f,  1f, -1f, -1f,  1f,
         1f, -1f, -1f,  1f, -1f,  1f,  1f,  1f,  1f,  1f,  1f,  1f,  1f,  1f, -1f,  1f, -1f, -1f,
        -1f, -1f,  1f, -1f,  1f,  1f,  1f,  1f,  1f,  1f,  1f,  1f,  1f, -1f,  1f, -1f, -1f,  1f,
        -1f,  1f, -1f,  1f,  1f, -1f,  1f,  1f,  1f,  1f,  1f,  1f, -1f,  1f,  1f, -1f,  1f, -1f,
        -1f, -1f, -1f, -1f, -1f,  1f,  1f, -1f, -1f,  1f, -1f, -1f, -1f, -1f,  1f,  1f, -1f,  1f
    )
}
