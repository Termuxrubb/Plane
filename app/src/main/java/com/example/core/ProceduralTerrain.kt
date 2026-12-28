package com.example.core

import kotlin.math.*

/**
 * Shared deterministic world terrain generator (Single Source of Truth for BOTH
 * open-world chunk mesh rendering AND aircraft/player collision queries).
 * Combines:
 * - Domain-warped Fractional Brownian Motion (fBm)
 * - Ridged Multifractal erosion-inspired mountain ridges
 * - Coastal shelf / ocean basins & flat airport plateau masks
 * - Biome classification for grass, forest, sand, rock, and snow peaks
 */
object ProceduralTerrain {

    const val CHUNK_SIZE = 1600f
    const val CHUNK_GRID = 18 // 18x18 quads per chunk = smooth & fast on mid-range Android
    const val VIEW_RADIUS_CHUNKS = 4 // 9x9 streamed area (~14.4km x 14.4km centered on camera!)

    /**
     * Evaluates continuous world terrain elevation (meters, Y-up) at any (wx, wz).
     * Guaranteed seam-free across chunk boundaries and safely flattened around both airports.
     */
    fun heightAt(
        wx: Float,
        wz: Float,
        dep: AirportSpec,
        destWorldPos: Vec3
    ): Float {
        // Perfectly flat airport plateaus with wide gradual apron/approach blend
        val dDep = hypot(wx, wz)
        val dDest = hypot(wx - destWorldPos.x, wz - destWorldPos.z)
        val flatDep = MathUtil.smoothStep(680f, 2400f, dDep)
        val flatDest = MathUtil.smoothStep(680f, 2400f, dDest)
        val flatMask = minOf(flatDep, flatDest)

        // Subtle seed shift per departure hub
        val sx = (dep.code.hashCode() and 0xFF) * 0.17f
        val sz = ((dep.code.hashCode() shr 8) and 0xFF) * 0.17f

        // Domain warping for natural river-carved valleys & sweeping coastal peninsulas
        val warpX = (MathUtil.fbm2D(wx * 0.00018f + sx, wz * 0.00018f + sz, 3) - 0.5f) * 1450f
        val warpZ = (MathUtil.fbm2D(wx * 0.00018f - sz + 3.7f, wz * 0.00018f + sx - 2.1f, 3) - 0.5f) * 1450f
        val qx = wx + warpX
        val qz = wz + warpZ

        // Base continental elevation via fBm
        val base = MathUtil.fbm2D(qx * 0.00022f + 1.3f, qz * 0.00022f - 4.2f, 4)
        // Ridged multifractal for dramatic erosion-inspired alpine peaks
        val rRaw = MathUtil.fbm2D(qx * 0.00038f + 9.2f, qz * 0.00038f + 2.8f, 4)
        val ridge = (1f - abs(rRaw * 2f - 1f)).pow(2.4f)
        // Fine terrain micro-relief
        val detail = (MathUtil.fbm2D(wx * 0.0014f, wz * 0.0014f, 2) - 0.5f) * 28f

        var h = (base * base * 380f) + (ridge * 460f) + detail - 38f

        // Carve gentle river/valley winding channels
        val riverWave = abs(sin((wx + warpZ * 0.45f) * 0.00055f))
        if (riverWave < 0.08f) {
            val carve = (1f - riverWave / 0.08f)
            h -= carve * carve * 42f
        }

        // Airport biome-inspired major ranges & ocean coastlines
        if (dep.hasMountains) {
            val proj = wx * dep.mountainDirX + wz * dep.mountainDirZ
            val mMask = MathUtil.smoothStep(1700f, 6800f, proj)
            h += mMask * (240f + ridge * 620f)
        }
        if (dep.hasOceanCoast) {
            val coastMask = MathUtil.smoothStep(1400f, 4400f, wx - 250f)
            h -= coastMask * 165f
        }

        // Keep gentle far islands visible even across the sea
        if (h < -25f && ridge > 0.56f) {
            h += (ridge - 0.56f) * 260f
        }

        return (h * flatMask) - 0.85f
    }

    /** Returns surface normal computed with finite differences for smooth PBR shading. */
    fun normalAt(wx: Float, wz: Float, step: Float, dep: AirportSpec, destWorldPos: Vec3): Vec3 {
        val hl = heightAt(wx - step, wz, dep, destWorldPos)
        val hr = heightAt(wx + step, wz, dep, destWorldPos)
        val hd = heightAt(wx, wz - step, dep, destWorldPos)
        val hu = heightAt(wx, wz + step, dep, destWorldPos)
        return Vec3(hl - hr, 2f * step, hd - hu).normalized(Vec3.UP)
    }
}
