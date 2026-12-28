package com.example.render

import com.example.core.*
import kotlin.math.*

data class AirportMeshSet(
    val staticWorld: GlMesh,
    val emissiveLights: GlMesh,
    val radarDish: GlMesh
) {
    fun dispose() {
        staticWorld.dispose()
        emissiveLights.dispose()
        radarDish.dispose()
    }
}

object WorldAndAirportMeshes {

    /**
     * Builds a rich airport environment centered at world origin (or translated to destination airport).
     * Runway runs along the Z axis from z = +runwayHalf (threshold behind player at spawn)
     * to z = -runwayHalf (departure end ahead toward -Z).
     * Terminal & apron sit cleanly on the west side (-X).
     */
    fun buildAirport(airport: AirportSpec): AirportMeshSet {
        val w = MeshAccumulator(48000)
        val lights = MeshAccumulator(16000)

        val accent = MatColor.fromHex(airport.terminalAccentHex, metallic = 0.25f, roughness = 0.35f)
        val asphalt = MatColor(0.15f, 0.16f, 0.18f, metallic = 0.04f, roughness = 0.84f)
        val taxiAsphalt = MatColor(0.19f, 0.20f, 0.22f, metallic = 0.04f, roughness = 0.82f)
        val apronConc = MatColor(0.45f, 0.46f, 0.48f, metallic = 0.03f, roughness = 0.86f)
        val whitePaint = MatColor(0.92f, 0.93f, 0.94f, metallic = 0.02f, roughness = 0.65f)
        val yellowPaint = MatColor(0.94f, 0.74f, 0.14f, metallic = 0.02f, roughness = 0.60f)
        val steelCol = MatColor(0.58f, 0.62f, 0.67f, metallic = 0.72f, roughness = 0.34f)
        val roofCol = MatColor(0.76f, 0.79f, 0.83f, metallic = 0.45f, roughness = 0.38f)
        val glassTerminal = MatColor(0.14f, 0.29f, 0.42f, metallic = 0.78f, roughness = 0.10f)
        val warmWin = MatColor(0.98f, 0.86f, 0.58f, metallic = 0.1f, roughness = 0.2f, emissive = 1.1f)
        val concLight = MatColor(0.62f, 0.64f, 0.66f, metallic = 0.04f, roughness = 0.80f)
        val towerGlass = MatColor(0.10f, 0.28f, 0.36f, metallic = 0.7f, roughness = 0.08f, emissive = 0.35f)
        val hangarCol = MatColor(0.66f, 0.69f, 0.73f, metallic = 0.38f, roughness = 0.48f)
        val grassBase = when (airport.biome) {
            AirportBiome.DESERT_ARID -> MatColor(0.72f, 0.60f, 0.42f, roughness = 0.95f)
            AirportBiome.COASTAL_HUMID, AirportBiome.TROPICAL_ISLAND -> MatColor(0.20f, 0.42f, 0.22f, roughness = 0.92f)
            AirportBiome.TEMPERATE_GREEN -> MatColor(0.24f, 0.44f, 0.24f, roughness = 0.92f)
            AirportBiome.URBAN_PLAINS -> MatColor(0.32f, 0.44f, 0.25f, roughness = 0.92f)
        }

        val rLen = airport.runwayLengthM.coerceIn(2200f, 4400f)
        val rHalf = rLen * 0.5f
        val rWid = airport.runwayWidthM.coerceIn(45f, 65f)

        // Airport flat plateau base pad (prevents any Z-fighting or floating apron edges)
        w.addBox(-85f, -0.35f, 0f, 520f, 0.65f, rLen + 520f, grassBase)

        // Main Runway surface (+Y slightly above plateau)
        w.addBox(0f, 0.02f, 0f, rWid, 0.08f, rLen, asphalt)
        // Runway shoulders
        w.addBox(-rWid * 0.58f, 0.0f, 0f, rWid * 0.16f, 0.06f, rLen, taxiAsphalt)
        w.addBox(rWid * 0.58f, 0.0f, 0f, rWid * 0.16f, 0.06f, rLen, taxiAsphalt)

        // Runway centerline dashes & edge lines
        var zMark = -rHalf + 90f
        while (zMark < rHalf - 90f) {
            w.addBox(0f, 0.075f, zMark, 1.1f, 0.02f, 28f, whitePaint)
            zMark += 56f
        }
        for (sx in listOf(-rWid * 0.46f, rWid * 0.46f)) {
            w.addBox(sx, 0.075f, 0f, 0.95f, 0.02f, rLen - 40f, whitePaint)
        }
        // Threshold piano keys at both ends
        for (endSign in listOf(-1f, 1f)) {
            val zEnd = endSign * (rHalf - 36f)
            for (k in -4..4) {
                if (k == 0) continue
                w.addBox(k * 4.5f, 0.076f, zEnd, 2.2f, 0.02f, 34f, whitePaint)
            }
            // Touchdown zone bars
            for (td in listOf(180f, 320f)) {
                val tz = endSign * (rHalf - td)
                w.addBox(-11f, 0.076f, tz, 6f, 0.02f, 22f, whitePaint)
                w.addBox(11f, 0.076f, tz, 6f, 0.02f, 22f, whitePaint)
            }
        }

        // Parallel Taxiway + connectors + Apron ramp (West side -X)
        val taxiX = -115f
        w.addBox(taxiX, 0.02f, 0f, 32f, 0.08f, rLen * 0.86f, taxiAsphalt)
        w.addBox(taxiX, 0.07f, 0f, 0.65f, 0.02f, rLen * 0.84f, yellowPaint)
        for (cz in listOf(-rHalf * 0.72f, -260f, 260f, rHalf * 0.72f)) {
            w.addBox(taxiX * 0.5f, 0.02f, cz, 115f, 0.075f, 30f, taxiAsphalt)
            w.addBox(taxiX * 0.5f, 0.07f, cz, 108f, 0.02f, 0.6f, yellowPaint)
        }
        // Concrete Apron where player & aircraft spawn for gate operations
        w.addBox(-195f, 0.02f, 0f, 155f, 0.08f, 440f, apronConc)

        // Lead-in yellow gate lines on apron
        for (gz in listOf(-120f, 0f, 120f)) {
            w.addBox(-175f, 0.072f, gz, 95f, 0.02f, 0.55f, yellowPaint)
            w.addBox(-208f, 0.072f, gz, 0.6f, 0.02f, 8f, yellowPaint)
        }

        // Curved-roof Glass Passenger Terminal Building (West of apron)
        val termX = -295f
        val termLen = 360f
        val termDep = 62f
        val termH = 19f
        // Ground concourse core + glowing interior wall band
        w.addBox(termX, termH * 0.5f, 0f, termDep, termH, termLen, glassTerminal)
        w.addBox(termX + termDep * 0.51f, 5.5f, 0f, 0.5f, 6.2f, termLen - 16f, warmWin)
        w.addBox(termX + termDep * 0.51f, 13.5f, 0f, 0.5f, 4.6f, termLen - 22f, warmWin)
        // Curved vaulted canopy roof + structural steel arch ribs
        for (i in 0 until 8) {
            val zOff = -termLen * 0.48f + i * (termLen * 0.96f / 7f)
            w.addCylinderZ(termX + 10f, termH - 3f, zOff - 1.2f, zOff + 1.2f, 42f, 42f, 16, steelCol)
        }
        w.addEllipsoid(termX + 6f, termH + 1.5f, 0f, termDep * 0.68f, 7.5f, termLen * 0.53f, 20, 10, roofCol)
        // Terminal accent fascia strip facing apron
        w.addBox(termX + termDep * 0.55f, termH - 1.0f, 0f, 2.2f, 2.4f, termLen * 0.96f, accent)

        // Extendable Jet Bridges connecting Terminal gates to parked stands
        for (gz in listOf(-120f, 0f, 120f)) {
            w.addBox(termX + 54f, 4.4f, gz, 52f, 3.6f, 3.6f, steelCol)
            w.addBox(termX + 54f, 4.4f, gz + 1.85f, 48f, 1.3f, 0.1f, glassTerminal)
            w.addCylinderY(termX + 76f, 0f, 4.2f, gz, 0.55f, 0.65f, 10, steelCol)
            w.addBox(termX + 81f, 4.5f, gz, 3.2f, 4.0f, 4.0f, accent) // cab
        }

        // Flared Octagonal ATC Control Tower
        val twX = -268f
        val twZ = -245f
        w.addCylinderY(twX, 0f, 48f, twZ, 8.2f, 5.4f, 8, concLight)
        w.addCylinderY(twX, 46f, 50f, twZ, 6.2f, 10.2f, 8, steelCol) // catwalk flare
        w.addCylinderY(twX, 50f, 56.5f, twZ, 10.0f, 11.4f, 10, towerGlass) // angled observation cab
        w.addCylinderY(twX, 56.5f, 59.5f, twZ, 12.2f, 4.5f, 10, roofCol) // cab roof
        w.addBox(twX, 49.5f, twZ, 21.5f, 1.1f, 21.5f, accent) // accent ring

        // Arched Steel Maintenance Hangars (South-West apron)
        for (hz in listOf(270f, 350f)) {
            val hx = -255f
            w.addBox(hx, 9.5f, hz, 74f, 19f, 54f, hangarCol)
            w.addEllipsoid(hx, 18.5f, hz, 39f, 9f, 28f, 16, 8, roofCol)
            w.addBox(hx + 37.2f, 7.5f, hz, 0.6f, 14f, 42f, MatColor(0.20f, 0.24f, 0.29f, metallic = 0.5f, roughness = 0.48f))
            w.addBox(hx + 37.5f, 16.5f, hz, 0.8f, 1.8f, 46f, accent)
        }

        // Fuel Farm Cylindrical Tanks
        for (i in 0..2) {
            val fx = -280f
            val fz = 445f + i * 32f
            w.addCylinderY(fx, 0f, 13f, fz, 11f, 11f, 18, whitePaint)
            w.addEllipsoid(fx, 13f, fz, 11f, 2.8f, 11f, 16, 6, roofCol)
            w.addCylinderY(fx, 9f, 10.6f, fz, 11.15f, 11.15f, 18, accent)
        }

        // Apron Floodlight Masts
        for (mz in listOf(-175f, -58f, 58f, 175f)) {
            w.addCylinderY(-240f, 0f, 24f, mz, 0.35f, 0.22f, 8, steelCol)
            w.addBox(-239f, 24.5f, mz, 2.6f, 1.2f, 5.2f, steelCol)
            lights.addBox(-237.6f, 24.2f, mz, 0.4f, 0.9f, 4.6f, MatColor(1f, 0.96f, 0.86f, emissive = 1.9f))
        }

        // Runway Lights (Edge white, Threshold green/red, Approach centerline, PAPI 4-bar!)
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
        // Threshold bars & Approach lighting system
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
        // PAPI 4-light glide path indicator (2 white, 2 red visual cue)
        for (pi in 0..3) {
            val pCol = if (pi < 2) whiteLight else redLight
            lights.addEllipsoid(-rWid * 0.68f - pi * 3.8f, 0.9f, rHalf - 290f, 0.75f, 0.65f, 0.75f, 6, 4, pCol)
        }
        // Rotating beacon glow on ATC tower roof
        lights.addEllipsoid(twX, 61.5f, twZ, 1.1f, 0.9f, 1.1f, 8, 6, greenLight)

        // Distant City Skyline Cluster behind the terminal (gives rich depth & horizon parallax!)
        val bldMatA = MatColor(0.24f, 0.28f, 0.36f, metallic = 0.45f, roughness = 0.32f)
        val bldMatB = MatColor(0.32f, 0.36f, 0.43f, metallic = 0.48f, roughness = 0.30f)
        val seed = airport.code.hashCode()
        for (i in 0 until 26) {
            val ang = (i * 0.24f) + 0.35f
            val dist = 620f + MathUtil.hash2D(i, seed) * 780f
            val bx = -420f - abs(sin(ang)) * dist
            val bz = -680f + (i - 12) * 115f
            val bh = 38f + MathUtil.hash2D(seed, i * 3) * 145f
            val bw = 24f + MathUtil.hash2D(i * 5, seed) * 38f
            w.addBox(bx, bh * 0.5f, bz, bw, bh, bw * 0.85f, if (i % 2 == 0) bldMatA else bldMatB)
            // Illuminated rooftop beacon & scattered window glow
            lights.addEllipsoid(bx, bh + 1.8f, bz, 0.9f, 0.9f, 0.9f, 6, 4, redLight)
            if (bh > 55f) {
                lights.addBox(bx + bw * 0.51f, bh * 0.55f, bz, 0.4f, bh * 0.6f, bw * 0.55f, MatColor(0.95f, 0.86f, 0.65f, emissive = 0.55f))
            }
        }

        // Surrounding stylized multi-tier trees around airport perimeter (never crude cones/spheres!)
        val trunkCol = MatColor(0.30f, 0.20f, 0.13f, roughness = 0.92f)
        val leafDark = when (airport.biome) {
            AirportBiome.DESERT_ARID -> MatColor(0.36f, 0.42f, 0.22f, roughness = 0.88f)
            else -> MatColor(0.14f, 0.34f, 0.15f, roughness = 0.86f)
        }
        val leafLit = when (airport.biome) {
            AirportBiome.DESERT_ARID -> MatColor(0.45f, 0.50f, 0.26f, roughness = 0.84f)
            else -> MatColor(0.22f, 0.46f, 0.20f, roughness = 0.82f)
        }
        val treeCount = if (airport.biome == AirportBiome.DESERT_ARID) 18 else 40
        for (t in 0 until treeCount) {
            val side = if (t % 2 == 0) 1f else -1f
            val tx = if (side > 0f) 95f + MathUtil.hash2D(t, 7) * 260f else -360f - MathUtil.hash2D(t, 13) * 180f
            val tz = -900f + t * 48f
            val h = 7f + MathUtil.hash2D(t, 29) * 8f
            w.addCylinderY(tx, 0f, h * 0.52f, tz, 0.55f, 0.34f, 7, trunkCol)
            w.addEllipsoid(tx, h * 0.64f, tz, 3.2f, 2.2f, 3.2f, 10, 6, leafDark)
            w.addEllipsoid(tx + 0.9f, h * 0.84f, tz - 0.6f, 2.3f, 1.8f, 2.3f, 10, 6, leafLit)
            w.addEllipsoid(tx - 0.7f, h * 0.95f, tz + 0.5f, 1.8f, 1.5f, 1.8f, 8, 6, leafLit)
        }

        // Radar Dish mesh (rotates continuously on top of ATC Tower!)
        val radar = MeshAccumulator(800)
        radar.addCylinderY(0f, 0f, 1.8f, 0f, 0.45f, 0.35f, 8, steelCol)
        radar.addBox(0f, 2.0f, 0f, 5.4f, 1.15f, 0.55f, whitePaint)
        radar.addBox(0f, 2.0f, 0.35f, 4.8f, 0.7f, 0.25f, accent)

        return AirportMeshSet(w.build(), lights.build(), radar.build())
    }

    /**
     * Builds detailed procedural airport service vehicles (zero boxy final cars!).
     */
    fun buildVehicleMesh(kind: VehicleKind, colorHex: Long): GlMesh {
        val m = MeshAccumulator(4000)
        val paint = MatColor.fromHex(colorHex, metallic = 0.35f, roughness = 0.28f)
        val white = MatColor(0.92f, 0.94f, 0.95f, metallic = 0.22f, roughness = 0.34f)
        val glass = MatColor(0.10f, 0.19f, 0.28f, metallic = 0.82f, roughness = 0.10f)
        val dark = MatColor(0.14f, 0.15f, 0.17f, metallic = 0.4f, roughness = 0.65f)
        val tyre = MatColor(0.08f, 0.08f, 0.09f, roughness = 0.88f)
        val rim = MatColor(0.75f, 0.78f, 0.82f, metallic = 0.85f, roughness = 0.25f)
        val headL = MatColor(1f, 0.96f, 0.82f, emissive = 1.9f)
        val amberBeacon = MatColor(1f, 0.68f, 0.10f, emissive = 2.0f)

        fun addWheel(wx: Float, wz: Float, r: Float) {
            m.addCylinderX(wx - 0.18f, wx + 0.18f, r, wz, r, r, 12, tyre)
            m.addCylinderX(wx - 0.20f, wx + 0.20f, r, wz, r * 0.45f, r * 0.45f, 8, rim)
        }

        when (kind) {
            VehicleKind.SHUTTLE_BUS -> {
                m.addEllipsoid(0f, 1.55f, 0f, 1.38f, 1.15f, 5.2f, 14, 10, paint)
                m.addBox(0f, 1.40f, 0f, 2.55f, 2.05f, 8.8f, paint)
                m.addBox(0f, 1.88f, 0f, 2.60f, 0.72f, 7.6f, glass)
                m.addBox(0f, 2.55f, 0f, 2.15f, 0.22f, 7.2f, white)
                for (wz in listOf(-3.1f, 3.0f)) {
                    addWheel(-1.26f, wz, 0.48f); addWheel(1.26f, wz, 0.48f)
                }
                m.addEllipsoid(-0.85f, 0.78f, -4.75f, 0.18f, 0.14f, 0.14f, 8, 6, headL)
                m.addEllipsoid(0.85f, 0.78f, -4.75f, 0.18f, 0.14f, 0.14f, 8, 6, headL)
            }
            VehicleKind.FUEL_TANKER -> {
                // Cab + rounded cylindrical tank body
                m.addBox(0f, 1.35f, -3.2f, 2.25f, 1.75f, 2.2f, white)
                m.addBox(0f, 1.72f, -4.05f, 1.95f, 0.65f, 0.62f, glass)
                m.addCylinderZ(0f, 1.65f, -1.6f, 4.1f, 1.18f, 1.18f, 16, white, capFront = true, capBack = true)
                m.addCylinderZ(0f, 1.65f, 0.6f, 2.2f, 1.21f, 1.21f, 16, paint)
                m.addBox(0f, 0.62f, 0.4f, 2.1f, 0.35f, 8.2f, dark)
                for (wz in listOf(-3.1f, 1.4f, 3.1f)) {
                    addWheel(-1.18f, wz, 0.50f); addWheel(1.18f, wz, 0.50f)
                }
                m.addEllipsoid(0f, 2.38f, -3.2f, 0.16f, 0.14f, 0.16f, 8, 6, amberBeacon)
                m.addEllipsoid(-0.75f, 0.85f, -4.32f, 0.16f, 0.12f, 0.12f, 8, 6, headL)
                m.addEllipsoid(0.75f, 0.85f, -4.32f, 0.16f, 0.12f, 0.12f, 8, 6, headL)
            }
            VehicleKind.BAGGAGE_TRACTOR -> {
                m.addBox(0f, 0.78f, 0f, 1.48f, 0.72f, 2.6f, paint)
                m.addBox(0f, 1.45f, 0.25f, 1.38f, 0.90f, 1.35f, glass)
                m.addBox(0f, 1.94f, 0.25f, 1.45f, 0.12f, 1.45f, white)
                m.addEllipsoid(0f, 2.12f, 0.25f, 0.14f, 0.12f, 0.14f, 6, 4, amberBeacon)
                for (wz in listOf(-0.95f, 0.95f)) {
                    addWheel(-0.76f, wz, 0.36f); addWheel(0.76f, wz, 0.36f)
                }
                // Hitched baggage cart
                m.addBox(0f, 0.65f, 3.0f, 1.42f, 0.16f, 2.5f, dark)
                m.addBox(0f, 1.05f, 3.0f, 1.30f, 0.65f, 2.1f, MatColor(0.28f, 0.35f, 0.44f, roughness = 0.65f))
                for (wz in listOf(2.2f, 3.8f)) {
                    addWheel(-0.72f, wz, 0.28f); addWheel(0.72f, wz, 0.28f)
                }
            }
            VehicleKind.OPS_VAN, VehicleKind.FOLLOW_ME -> {
                m.addEllipsoid(0f, 1.15f, 0f, 1.05f, 0.75f, 2.6f, 12, 8, paint)
                m.addBox(0f, 1.05f, 0.15f, 1.88f, 1.28f, 4.1f, paint)
                m.addBox(0f, 1.42f, -0.35f, 1.92f, 0.54f, 2.8f, glass)
                m.addEllipsoid(0f, 1.88f, -0.1f, 0.22f, 0.14f, 0.42f, 8, 6, amberBeacon)
                for (wz in listOf(-1.45f, 1.45f)) {
                    addWheel(-0.95f, wz, 0.38f); addWheel(0.95f, wz, 0.38f)
                }
                m.addEllipsoid(-0.62f, 0.68f, -2.28f, 0.14f, 0.10f, 0.10f, 6, 4, headL)
                m.addEllipsoid(0.62f, 0.68f, -2.28f, 0.14f, 0.10f, 0.10f, 6, 4, headL)
            }
        }
        return m.build()
    }

    /**
     * Generates surrounding open-world terrain with biome blending (valleys, hills, snow peaks,
     * desert dunes, rocky slopes). Flat plateau inside airport footprints prevents runway clipping!
     */
    fun buildTerrainChunk(dep: AirportSpec, destWorldPos: Vec3): GlMesh {
        val m = MeshAccumulator(48000)
        val grid = 64
        val halfExtent = 16000f
        val step = (halfExtent * 2f) / grid

        fun heightAt(wx: Float, wz: Float): Float {
            // Keep departure & destination airport zones cleanly flat at y = -0.7m
            val dDep = hypot(wx, wz)
            val dDest = hypot(wx - destWorldPos.x, wz - destWorldPos.z)
            val flatDep = MathUtil.smoothStep(650f, 2800f, dDep)
            val flatDest = MathUtil.smoothStep(650f, 2800f, dDest)
            val flatMask = minOf(flatDep, flatDest)

            val n1 = MathUtil.fbm2D(wx * 0.00024f + 4.1f, wz * 0.00024f - 2.3f, 4)
            val n2 = MathUtil.fbm2D(wx * 0.00075f, wz * 0.00075f, 3)
            var h = (n1 * n1 * 480f + n2 * 65f) - 22f
            if (dep.hasMountains) {
                val proj = (wx * dep.mountainDirX + wz * dep.mountainDirZ)
                val ridge = MathUtil.smoothStep(1800f, 7500f, proj)
                h += ridge * (260f + n1 * 560f)
            }
            if (dep.hasOceanCoast) {
                val coast = MathUtil.smoothStep(1800f, 5200f, wx - 400f)
                h -= coast * 120f
            }
            return (h * flatMask) - 0.85f
        }

        fun colorAt(h: Float, slope: Float): MatColor {
            if (h < -2f) return MatColor(0.58f, 0.52f, 0.36f, roughness = 0.96f) // coastal sand bed
            if (h < 14f && dep.hasOceanCoast) return MatColor(0.74f, 0.66f, 0.46f, roughness = 0.94f) // beach
            if (h > 440f) return MatColor(0.90f, 0.93f, 0.97f, roughness = 0.72f) // snow peaks
            if (slope > 0.36f || h > 290f) return MatColor(0.42f, 0.40f, 0.38f, roughness = 0.92f) // rocky cliff
            return when (dep.biome) {
                AirportBiome.DESERT_ARID -> MatColor(0.76f, 0.62f, 0.42f, roughness = 0.95f)
                AirportBiome.TROPICAL_ISLAND -> MatColor(0.16f, 0.38f, 0.18f, roughness = 0.92f)
                AirportBiome.COASTAL_HUMID -> MatColor(0.20f, 0.41f, 0.21f, roughness = 0.92f)
                AirportBiome.TEMPERATE_GREEN -> MatColor(0.23f, 0.42f, 0.22f, roughness = 0.92f)
                AirportBiome.URBAN_PLAINS -> MatColor(0.31f, 0.43f, 0.24f, roughness = 0.92f)
            }
        }

        val heights = Array(grid + 1) { FloatArray(grid + 1) }
        for (iz in 0..grid) {
            val wz = -halfExtent + iz * step
            for (ix in 0..grid) {
                val wx = -halfExtent + ix * step
                heights[iz][ix] = heightAt(wx, wz)
            }
        }

        fun normalAt(ix: Int, iz: Int): Vec3 {
            val hl = heights[iz][(ix - 1).coerceAtLeast(0)]
            val hr = heights[iz][(ix + 1).coerceAtMost(grid)]
            val hd = heights[(iz - 1).coerceAtLeast(0)][ix]
            val hu = heights[(iz + 1).coerceAtMost(grid)][ix]
            return Vec3(hl - hr, 2f * step, hd - hu).normalized(Vec3.UP)
        }

        for (iz in 0 until grid) {
            val z0 = -halfExtent + iz * step
            val z1 = z0 + step
            for (ix in 0 until grid) {
                val x0 = -halfExtent + ix * step
                val x1 = x0 + step
                val p00 = Vec3(x0, heights[iz][ix], z0)
                val p10 = Vec3(x1, heights[iz][ix + 1], z0)
                val p11 = Vec3(x1, heights[iz + 1][ix + 1], z1)
                val p01 = Vec3(x0, heights[iz + 1][ix], z1)
                val n00 = normalAt(ix, iz)
                val n10 = normalAt(ix + 1, iz)
                val n11 = normalAt(ix + 1, iz + 1)
                val n01 = normalAt(ix, iz + 1)
                val avgH = (p00.y + p10.y + p11.y + p01.y) * 0.25f
                val slope = 1f - n00.y
                m.addQuad(p00, p01, p11, p10, colorAt(avgH, slope), n00, n01, n11, n10)
            }
        }
        return m.build()
    }

    /** Volumetric-feel layered cloud puff cluster rendered overhead at cruise altitude. */
    fun buildCloudCluster(): GlMesh {
        val m = MeshAccumulator(3000)
        val cloudCol = MatColor(0.95f, 0.96f, 0.98f, metallic = 0.0f, roughness = 0.95f, emissive = 0.12f)
        m.addEllipsoid(0f, 0f, 0f, 180f, 36f, 120f, 12, 8, cloudCol)
        m.addEllipsoid(120f, -6f, 35f, 140f, 28f, 95f, 10, 7, cloudCol)
        m.addEllipsoid(-110f, -8f, -25f, 150f, 26f, 100f, 10, 7, cloudCol)
        m.addEllipsoid(20f, 22f, -15f, 95f, 30f, 75f, 10, 7, cloudCol)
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
        val rail = MatColor(0.86f, 0.88f, 0.91f, metallic = 0.6f, roughness = 0.32f)
        val stepCol = MatColor(0.24f, 0.27f, 0.31f, metallic = 0.4f, roughness = 0.65f)
        val accent = MatColor(0.05f, 0.65f, 0.91f, metallic = 0.2f, roughness = 0.3f)
        val tyre = MatColor(0.08f, 0.08f, 0.09f, roughness = 0.88f)
        // Base rolling chassis
        m.addBox(0f, 0.55f, 0f, 1.9f, 0.55f, 4.8f, accent)
        for (wx in listOf(-0.98f, 0.98f)) {
            for (wz in listOf(-1.6f, 1.6f)) {
                m.addCylinderX(wx - 0.14f, wx + 0.14f, 0.35f, wz, 0.35f, 0.35f, 12, tyre)
            }
        }
        // Individual ascending stair steps + handrails
        val steps = 11
        for (i in 0 until steps) {
            val t = i.toFloat() / (steps - 1)
            val sy = 0.6f + t * 2.8f
            val sx = -2.2f + t * 4.4f
            m.addBox(sx, sy, 0f, 0.44f, 0.12f, 1.65f, stepCol)
            m.addBox(sx, sy + 0.65f, -0.82f, 0.48f, 0.85f, 0.08f, rail)
            m.addBox(sx, sy + 0.65f, 0.82f, 0.48f, 0.85f, 0.08f, rail)
        }
        // Top boarding landing platform flush with aircraft door
        m.addBox(2.65f, 3.40f, 0f, 1.45f, 0.16f, 1.85f, stepCol)
        m.addBox(2.65f, 3.95f, -0.92f, 1.45f, 1.0f, 0.08f, rail)
        m.addBox(2.65f, 3.95f, 0.92f, 1.45f, 1.0f, 0.08f, rail)
        return m.build()
    }

    /** Translucent glowing approach glideslope ring guiding the player into destination runway! */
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
        val grid = 36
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
