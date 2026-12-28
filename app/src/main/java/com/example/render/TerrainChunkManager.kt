package com.example.render

import com.example.core.*
import kotlin.math.*

/**
 * Dynamic infinite open-world terrain chunk streamer with LRU/distance eviction.
 * Generates at most 1 chunk per frame to guarantee smooth, stutter-free flight
 * and disposes distant chunk GPU buffers immediately when out of range.
 */
class TerrainChunkManager {

    private data class ChunkKey(val cx: Int, val cz: Int)

    private data class StreamedChunk(
        val terrainMesh: GlMesh,
        val treeMesh: GlMesh?
    ) {
        fun dispose() {
            terrainMesh.dispose()
            treeMesh?.dispose()
        }
    }

    private val chunks = LinkedHashMap<ChunkKey, StreamedChunk>()
    private var currentConfigKey = ""

    fun reset() {
        chunks.values.forEach { it.dispose() }
        chunks.clear()
        currentConfigKey = ""
    }

    fun updateAndDraw(
        pbr: GlShaderProgram,
        camPos: Vec3,
        dep: AirportSpec,
        destWorldPos: Vec3,
        graphics: GraphicsQuality,
        drawFn: (GlMesh, FloatArray) -> Unit
    ) {
        val cfgKey = "${dep.code}_${destWorldPos.z.toInt()}_${graphics.name}"
        if (cfgKey != currentConfigKey) {
            reset()
            currentConfigKey = cfgKey
        }

        val cs = ProceduralTerrain.CHUNK_SIZE
        val centerCx = floor(camPos.x / cs).toInt()
        val centerCz = floor(camPos.z / cs).toInt()
        val radius = when (graphics) {
            GraphicsQuality.LOW -> 2
            GraphicsQuality.MEDIUM -> 3
            GraphicsQuality.HIGH -> 4
            GraphicsQuality.ULTRA -> 4
        }

        // 1. Evict distant chunks safely to prevent memory leaks
        val evictIter = chunks.entries.iterator()
        while (evictIter.hasNext()) {
            val (k, v) = evictIter.next()
            if (abs(k.cx - centerCx) > radius + 1 || abs(k.cz - centerCz) > radius + 1) {
                v.dispose()
                evictIter.remove()
            }
        }

        // 2. Build missing chunks incrementally (build nearest chunk first, max 2 per frame at start)
        val needed = mutableListOf<Pair<ChunkKey, Int>>()
        for (dz in -radius..radius) {
            for (dx in -radius..radius) {
                val key = ChunkKey(centerCx + dx, centerCz + dz)
                if (!chunks.containsKey(key)) {
                    needed.add(key to (dx * dx + dz * dz))
                }
            }
        }
        if (needed.isNotEmpty()) {
            needed.sortBy { it.second }
            val buildBudget = if (chunks.size < 9) 4 else 1
            for (i in 0 until minOf(buildBudget, needed.size)) {
                val k = needed[i].first
                chunks[k] = buildChunk(k.cx, k.cz, dep, destWorldPos, graphics)
            }
        }

        // 3. Draw all active chunks (terrain + organic hillside forest clusters)
        val identity = Mat4Util.identity()
        for ((k, chunk) in chunks) {
            // Simple horizontal distance cull
            val wx = (k.cx + 0.5f) * cs
            val wz = (k.cz + 0.5f) * cs
            val dist = hypot(wx - camPos.x, wz - camPos.z)
            if (dist > (radius + 1.5f) * cs) continue
            drawFn(chunk.terrainMesh, identity)
            if (chunk.treeMesh != null && dist < cs * 2.6f) {
                drawFn(chunk.treeMesh, identity)
            }
        }
    }

    private fun buildChunk(
        cx: Int,
        cz: Int,
        dep: AirportSpec,
        destWorldPos: Vec3,
        graphics: GraphicsQuality
    ): StreamedChunk {
        val cs = ProceduralTerrain.CHUNK_SIZE
        val grid = if (graphics == GraphicsQuality.LOW) 12 else ProceduralTerrain.CHUNK_GRID
        val step = cs / grid
        val startX = cx * cs
        val startZ = cz * cs

        val verts = MeshAccumulator(grid * grid * 6 * 12)
        val heights = Array(grid + 1) { FloatArray(grid + 1) }
        val normals = Array(grid + 1) { Array(grid + 1) { Vec3.UP } }

        for (iz in 0..grid) {
            val wz = startZ + iz * step
            for (ix in 0..grid) {
                val wx = startX + ix * step
                heights[iz][ix] = ProceduralTerrain.heightAt(wx, wz, dep, destWorldPos)
                normals[iz][ix] = ProceduralTerrain.normalAt(wx, wz, step * 0.5f, dep, destWorldPos)
            }
        }

        fun biomeColor(h: Float, slope: Float, wx: Float, wz: Float): MatColor {
            val nVar = (MathUtil.valueNoise2D(wx * 0.002f, wz * 0.002f) - 0.5f) * 0.07f
            if (h < -2.2f) return MatColor(0.46f + nVar, 0.42f + nVar, 0.30f, roughness = 0.96f)
            if (h < 16f && dep.hasOceanCoast) return MatColor(0.76f + nVar, 0.67f + nVar, 0.46f, roughness = 0.94f)
            if (h > 410f - slope * 140f) return MatColor(0.92f, 0.95f, 0.98f, metallic = 0.04f, roughness = 0.68f)
            if (slope > 0.34f || h > 270f) return MatColor(0.42f + nVar, 0.39f + nVar, 0.36f, roughness = 0.92f)
            val altBlend = MathUtil.smoothStep(60f, 240f, h)
            return when (dep.biome) {
                AirportBiome.DESERT_ARID -> MatColor(0.76f - altBlend * 0.14f + nVar, 0.61f - altBlend * 0.10f + nVar, 0.40f - altBlend * 0.05f, roughness = 0.95f)
                AirportBiome.TROPICAL_ISLAND -> MatColor(0.14f + altBlend * 0.14f + nVar, 0.38f - altBlend * 0.06f + nVar, 0.17f, roughness = 0.90f)
                AirportBiome.COASTAL_HUMID -> MatColor(0.18f + altBlend * 0.14f + nVar, 0.42f - altBlend * 0.06f + nVar, 0.20f, roughness = 0.90f)
                AirportBiome.TEMPERATE_GREEN -> MatColor(0.22f + altBlend * 0.15f + nVar, 0.45f - altBlend * 0.08f + nVar, 0.21f, roughness = 0.90f)
                AirportBiome.URBAN_PLAINS -> MatColor(0.29f + altBlend * 0.14f + nVar, 0.44f - altBlend * 0.08f + nVar, 0.23f, roughness = 0.92f)
            }
        }

        for (iz in 0 until grid) {
            val z0 = startZ + iz * step
            val z1 = z0 + step
            for (ix in 0 until grid) {
                val x0 = startX + ix * step
                val x1 = x0 + step
                val p00 = Vec3(x0, heights[iz][ix], z0)
                val p10 = Vec3(x1, heights[iz][ix + 1], z0)
                val p11 = Vec3(x1, heights[iz + 1][ix + 1], z1)
                val p01 = Vec3(x0, heights[iz + 1][ix], z1)
                val n00 = normals[iz][ix]
                val n10 = normals[iz][ix + 1]
                val n11 = normals[iz + 1][ix + 1]
                val n01 = normals[iz + 1][ix]
                val avgH = (p00.y + p10.y + p11.y + p01.y) * 0.25f
                val slope = 1f - n00.y
                verts.addQuad(p00, p01, p11, p10, biomeColor(avgH, slope, x0, z0), n00, n01, n11, n10)
            }
        }

        // Populate organic multi-tier trees on hills/valleys outside airports (never blocking runways!)
        val trees = if (graphics != GraphicsQuality.LOW && dep.biome != AirportBiome.DESERT_ARID) {
            val tm = MeshAccumulator(3000)
            val trunk = MatColor(0.28f, 0.19f, 0.12f, roughness = 0.95f)
            val leafA = MatColor(0.12f, 0.31f, 0.14f, roughness = 0.88f)
            val leafB = MatColor(0.20f, 0.43f, 0.18f, roughness = 0.85f)
            val maxTrees = if (graphics == GraphicsQuality.ULTRA) 14 else 9
            var placed = 0
            for (i in 0 until maxTrees * 2) {
                if (placed >= maxTrees) break
                val tx = startX + MathUtil.hash2D(cx * 31 + i, cz * 17 + i) * cs
                val tz = startZ + MathUtil.hash2D(cx * 13 + i, cz * 43 + i) * cs
                val dDep = hypot(tx, tz)
                val dDest = hypot(tx - destWorldPos.x, tz - destWorldPos.z)
                if (dDep < 820f && abs(tx) < 420f) continue
                if (dDest < 820f && abs(tx - destWorldPos.x) < 420f) continue
                val th = ProceduralTerrain.heightAt(tx, tz, dep, destWorldPos)
                if (th < 6f || th > 265f) continue
                val scale = 1.0f + MathUtil.hash2D(i, cx + cz) * 1.15f
                val h = 11f * scale
                tm.addCylinderY(tx, th - 0.5f, th + h * 0.48f, tz, 0.7f * scale, 0.4f * scale, 6, trunk)
                tm.addEllipsoid(tx, th + h * 0.62f, tz, 4.8f * scale, 3.0f * scale, 4.8f * scale, 7, 5, leafA)
                tm.addEllipsoid(tx + 1.2f * scale, th + h * 0.85f, tz - 0.8f * scale, 3.5f * scale, 2.6f * scale, 3.5f * scale, 7, 5, leafB)
                placed++
            }
            if (placed > 0) tm.build() else null
        } else null

        return StreamedChunk(verts.build(), trees)
    }
}
