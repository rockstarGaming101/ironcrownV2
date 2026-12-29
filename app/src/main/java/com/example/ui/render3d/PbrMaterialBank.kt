package com.example.ui.render3d

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.EGL14
import android.opengl.EGLContext
import android.opengl.GLES30
import com.example.R
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/**
 * Photorealistic PBR material bank combining bundled 512x512 seamless photographic albedo maps
 * (meadow grass, compacted dirt/pebbles, limestone ashlar stone, terracotta roof tiles, cliff rock)
 * with derived Sobel tangent-space normal maps & roughness maps, plus crisp procedural layers for
 * metals, fabrics, leather, wood, foliage, skin, and particle effects.
 */
class PbrMaterialBank(
    private val context: Context? = null,
    deferredUpload: Boolean = false
) {

    companion object {
        const val TEX_SIZE = 256
        const val PBR_PARAM_SIZE = 256
        const val RUNTIME_TEX_SIZE = 512
        const val LAYER_COUNT = 26

        const val MAT_GRASS = 0f
        const val MAT_DIRT_ROAD = 1f
        const val MAT_STONE = 2f
        const val MAT_STEEL = 3f
        const val MAT_WOOD_LEATHER = 4f
        const val MAT_ROCK_SAND = 5f
        const val MAT_SNOW = 6f
        const val MAT_HORSEHAIR = 7f
        const val MAT_CHAINMAIL = 8f
        const val MAT_CLOTH = 9f
        const val MAT_FOLIAGE_CARD = 10f
        const val MAT_SKIN = 11f
        const val MAT_GRASS_BLADE = 12f
        const val MAT_SMOKE = 13f
        const val MAT_PINE_FOLIAGE = 14f
        const val MAT_LAMELLAR = 15f
        const val MAT_GAMBESON = 16f
        const val MAT_LEATHER = 17f
        const val MAT_DARK_IRON = 18f
        const val MAT_GOLD = 19f
        const val MAT_BLUE_WOOL = 20f
        const val MAT_FOREST_WOOL = 21f
        const val MAT_OCHRE_WOOL = 22f
        const val MAT_RED_WOOL = 23f
        const val MAT_HORSE_NEUTRAL = 24f
        const val MAT_ROOF_SHINGLE = 25f

        fun matLayerForGlbMaterial(materialName: String?): Float = when (materialName?.lowercase()) {
            "limestone" -> MAT_STONE
            "worn_steel" -> MAT_STEEL
            "oak" -> MAT_WOOD_LEATHER
            "horse_bay" -> MAT_HORSEHAIR
            "chainmail" -> MAT_CHAINMAIL
            "leather" -> MAT_LEATHER
            "dark_iron" -> MAT_DARK_IRON
            "gold" -> MAT_GOLD
            "blue_wool" -> MAT_BLUE_WOOL
            "forest_wool" -> MAT_FOREST_WOOL
            "ochre_wool" -> MAT_OCHRE_WOOL
            "red_wool" -> MAT_RED_WOOL
            else -> MAT_STONE
        }

        private val albedoLock = Any()
        private val pbrParamLock = Any()
        private val prewarmStarted = java.util.concurrent.atomic.AtomicBoolean(false)

        @Volatile
        private var cachedLayers: Array<ByteArray>? = null

        @Volatile
        private var cachedPbrParamLayers: Array<ByteArray>? = null

        private val asyncPrepExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread(r, "ironcrown-lowpoly-mat-prep").apply {
                isDaemon = true
                priority = (Thread.NORM_PRIORITY - 2).coerceAtLeast(Thread.MIN_PRIORITY)
            }
        }

        fun prewarm(@Suppress("UNUSED_PARAMETER") context: Context? = null) {
            getOrBuildLayers(null)
            getOrBuildPbrParamLayers(null)
        }

        fun ensurePrewarmStarted(@Suppress("UNUSED_PARAMETER") context: Context? = null) {
            if (cachedLayers != null && cachedPbrParamLayers != null) return
            if (prewarmStarted.compareAndSet(false, true)) {
                asyncPrepExecutor.execute {
                    try {
                        getOrBuildLayers(null)
                        getOrBuildPbrParamLayers(null)
                    } catch (_: Throwable) {
                    } finally {
                        prewarmStarted.set(false)
                    }
                }
            }
        }

        fun getOrBuildLayers(@Suppress("UNUSED_PARAMETER") context: Context? = null): Array<ByteArray> {
            cachedLayers?.let { return it }
            synchronized(albedoLock) {
                cachedLayers?.let { return it }
                val built = buildAllLayers()
                cachedLayers = built
                return built
            }
        }

        fun getOrBuildPbrParamLayers(@Suppress("UNUSED_PARAMETER") context: Context? = null): Array<ByteArray> {
            cachedPbrParamLayers?.let { return it }
            synchronized(pbrParamLock) {
                cachedPbrParamLayers?.let { return it }
                val built = buildAllPbrParamLayers()
                cachedPbrParamLayers = built
                return built
            }
        }

        private fun buildAllLayers(): Array<ByteArray> {
            val byteSize = TEX_SIZE * TEX_SIZE * 4
            return Array(LAYER_COUNT) { layer ->
                val out = ByteArray(byteSize)
                val buf = ByteBuffer.wrap(out)
                when (layer) {
                    0 -> fillMeadowGrass(buf)
                    1 -> fillWarmSoil(buf)
                    2 -> fillAshlarStone(buf)
                    3 -> fillBrushedMetal(buf, 224, 232, 244, streakAmp = 8)       // MAT_STEEL (crisp forged steel grain)
                    4 -> fillWoodPlanks(buf, 152, 102, 62)                        // MAT_WOOD_LEATHER (warm sunlit oak planks)
                    5 -> fillStratifiedRock(buf, 200, 198, 192)                   // MAT_ROCK_SAND (layered warm limestone)
                    6 -> fillSnowDrifts(buf, 244, 249, 255)                       // MAT_SNOW (soft wind-rippled snow)
                    7 -> fillBrushedMetal(buf, 146, 88, 52, streakAmp = 10)       // MAT_HORSEHAIR (sleek combed coat)
                    8 -> fillMailDiamond(buf, 174, 184, 198)                      // MAT_CHAINMAIL
                    9 -> fillSubtleFabric(buf, 246, 244, 238)                     // MAT_CLOTH (luminous neutral for faction tints)
                    10 -> fillFoliageCluster(buf, 116, 124, 86)                   // MAT_FOLIAGE_CARD (natural muted olive oak leaves)
                    11 -> fillSolidStylized(buf, 236, 198, 168, variance = 4)     // MAT_SKIN
                    12 -> fillGrassBladeAlpha(buf)                                // MAT_GRASS_BLADE
                    13 -> fillSmokePuffAlpha(buf)                                 // MAT_SMOKE
                    14 -> fillFoliageCluster(buf, 74, 90, 72)                     // MAT_PINE_FOLIAGE (muted alpine spruce clusters)
                    15 -> fillLamellarBands(buf, 168, 176, 186)                   // MAT_LAMELLAR
                    16 -> fillQuiltedGambeson(buf, 226, 210, 184)                 // MAT_GAMBESON
                    17 -> fillLeatherGrain(buf, 156, 98, 56)                      // MAT_LEATHER (subtle pebbled hide)
                    18 -> fillBrushedMetal(buf, 92, 102, 118, streakAmp = 7)      // MAT_DARK_IRON (forged charcoal iron)
                    19 -> fillBrushedMetal(buf, 250, 206, 86, streakAmp = 9)      // MAT_GOLD (burnished gilded trim)
                    20 -> fillSubtleFabric(buf, 62, 122, 198)                     // MAT_BLUE_WOOL
                    21 -> fillSubtleFabric(buf, 72, 142, 78)                      // MAT_FOREST_WOOL
                    22 -> fillSubtleFabric(buf, 232, 176, 62)                     // MAT_OCHRE_WOOL
                    23 -> fillSubtleFabric(buf, 204, 56, 52)                      // MAT_RED_WOOL
                    24 -> fillBrushedMetal(buf, 238, 235, 228, streakAmp = 6)     // MAT_HORSE_NEUTRAL
                    25 -> fillRoofShingles(buf, 212, 98, 62)                      // MAT_ROOF_SHINGLE (vivid terracotta tiles)
                    else -> fillSolidStylized(buf, 228, 224, 218, variance = 4)
                }
                out
            }
        }

        private fun buildAllPbrParamLayers(): Array<ByteArray> {
            val size = PBR_PARAM_SIZE
            val byteSize = size * size * 4
            val heights = FloatArray(size * size)
            return Array(LAYER_COUNT) { layer ->
                val out = ByteArray(byteSize)
                val (baseRough, baseMetal, normalStrength) = when (layer) {
                    0 -> Triple(0.84f, 0.0f, 3.2f)      // MAT_GRASS (lush micro-blade & turf bump)
                    1 -> Triple(0.87f, 0.0f, 3.9f)      // MAT_DIRT_ROAD (gravel, pebbles & ruts)
                    2 -> Triple(0.66f, 0.0f, 5.2f)      // MAT_STONE (crisp ashlar masonry bevels)
                    3 -> Triple(0.09f, 0.99f, 3.6f)     // MAT_STEEL (mirror-brushed forged plate with hammer micro-relief)
                    4 -> Triple(0.60f, 0.0f, 4.3f)      // MAT_WOOD_LEATHER (deep oak plank seams & grain)
                    5 -> Triple(0.78f, 0.0f, 4.6f)      // MAT_ROCK_SAND (craggy limestone strata)
                    6 -> Triple(0.34f, 0.0f, 1.8f)      // MAT_SNOW (soft wind ripples)
                    7 -> Triple(0.19f, 0.0f, 2.5f)      // MAT_HORSEHAIR (glossy combed coat & mane sheen)
                    8 -> Triple(0.13f, 0.98f, 5.5f)     // MAT_CHAINMAIL (razor-sharp interlocking 4-in-1 rings)
                    9 -> Triple(0.72f, 0.0f, 3.2f)      // MAT_CLOTH (crisp woven medieval linen/twill)
                    10, 14 -> Triple(0.62f, 0.0f, 3.2f) // Foliage (crisp leaf cluster & vein bump)
                    11 -> Triple(0.43f, 0.0f, 0.0f)     // MAT_SKIN
                    12 -> Triple(0.60f, 0.0f, 2.8f)     // MAT_GRASS_BLADE (curved blade rib micro-relief)
                    13 -> Triple(0.96f, 0.0f, 0.0f)     // MAT_SMOKE
                    15 -> Triple(0.13f, 0.95f, 5.5f)    // MAT_LAMELLAR (domed riveted steel/brass plates & lacing)
                    16 -> Triple(0.70f, 0.0f, 4.9f)     // MAT_GAMBESON (deep sculpted quilted diamonds & stitching)
                    17 -> Triple(0.22f, 0.0f, 3.9f)     // MAT_LEATHER (rich oiled pebbled hide & creases)
                    18 -> Triple(0.14f, 0.97f, 3.7f)    // MAT_DARK_IRON (blued hammered charcoal steel)
                    19 -> Triple(0.08f, 0.99f, 3.4f)    // MAT_GOLD (burnished gilded brass/gold plate)
                    20, 21, 22, 23 -> Triple(0.72f, 0.0f, 3.2f)
                    24 -> Triple(0.18f, 0.0f, 2.4f)     // MAT_HORSE_NEUTRAL (sunlit dappled glossy coat)
                    25 -> Triple(0.46f, 0.22f, 5.1f)    // MAT_ROOF_SHINGLE (weathered copper/terracotta tiles)
                    else -> Triple(0.80f, 0.0f, 0.0f)
                }

                // Compute subtle wrapping heightfield for tactile tangent-space micro-normals (packed in B/A)
                if (normalStrength > 0.01f) {
                    for (y in 0 until size) {
                        for (x in 0 until size) {
                            heights[y * size + x] = sampleMaterialHeight(layer, x, y, size)
                        }
                    }
                }

                var oi = 0
                for (y in 0 until size) {
                    val yUp = (y - 1 + size) % size
                    val yDn = (y + 1) % size
                    for (x in 0 until size) {
                        val h = if (normalStrength > 0.01f) heights[y * size + x] else 0.5f
                        var nx = 0f
                        var ny = 0f
                        if (normalStrength > 0.01f) {
                            val xLt = (x - 1 + size) % size
                            val xRt = (x + 1) % size
                            val dX = (heights[y * size + xRt] - heights[y * size + xLt]) * normalStrength
                            val dY = (heights[yDn * size + x] - heights[yUp * size + x]) * normalStrength
                            val invLen = 1f / sqrt(dX * dX + dY * dY + 1f)
                            nx = (-dX * invLen).coerceIn(-0.98f, 0.98f)
                            ny = (-dY * invLen).coerceIn(-0.98f, 0.98f)
                        }
                        // Slight roughness variation in mortar/crevices for crisp specular breakup
                        val roughVar = (0.5f - h) * (if (layer == 2 || layer == 4 || layer == 25) 0.20f else 0.09f)
                        val rVal = (baseRough + roughVar).coerceIn(0.09f, 0.96f)
                        val mVal = (baseMetal - (if (layer == 8 || layer == 15) (0.5f - h).coerceAtLeast(0f) * 0.26f else 0f)).coerceIn(0f, 0.99f)

                        out[oi++] = (rVal * 255f).roundToInt().coerceIn(0, 255).toByte()
                        out[oi++] = (mVal * 255f).roundToInt().coerceIn(0, 255).toByte()
                        out[oi++] = ((nx * 0.5f + 0.5f) * 255f).roundToInt().coerceIn(0, 255).toByte()
                        out[oi++] = ((ny * 0.5f + 0.5f) * 255f).roundToInt().coerceIn(0, 255).toByte()
                    }
                }
                out
            }
        }

        private fun sampleMaterialHeight(layer: Int, x: Int, y: Int, size: Int): Float {
            val u = x.toFloat() / size
            val v = y.toFloat() / size
            val s = size / 128
            return when (layer) {
                2 -> { // Beveled ashlar stone masonry with subtle chisel relief & moss recesses
                    val rowH = 32 * s
                    val brickW = 64 * s
                    val row = y / rowH
                    val offset = if ((row and 1) == 1) brickW / 2 else 0
                    val inRow = y % rowH
                    val bx = (x + offset) % brickW
                    val jitter = (tileFbm(u, v, 8, 51, 2) - 0.5f) * 3.0f * s
                    val edgeY = min(inRow.toFloat(), (rowH - 1 - inRow).toFloat()) + jitter * 0.45f
                    val edgeX = min(bx.toFloat(), (brickW - 1 - bx).toFloat()) + jitter * 0.45f
                    val bevel = (min(edgeX, edgeY) / (4.5f * s)).coerceIn(0f, 1f)
                    val smoothB = bevel * bevel * (3f - 2f * bevel)
                    val chisel = (tileFbm(u, v, 16, 57, 3) - 0.5f) * 0.24f
                    val blockTilt = (hashWrap( ((x + offset) / brickW) % (size / brickW), row % (size / rowH), size / brickW, size / rowH, 53) - 0.5f) * 0.16f
                    (0.07f + smoothB * (0.76f + blockTilt) + chisel).coerceIn(0f, 1f)
                }
                4 -> { // Aged oak timber planks with staggered end-joints, wood knots, deep bevels & grain fibers
                    val plankH = 32 * s
                    val plank = y / plankH
                    val inP = y % plankH
                    val jointX = (x + plank * 53 * s + 19 * s) % (size / 2)
                    val endEdge = min(jointX, size / 2 - 1 - jointX).toFloat()
                    val edgeY = min(inP, plankH - 1 - inP).toFloat()
                    val edge = (min(edgeY, endEdge) / (3.2f * s)).coerceIn(0f, 1f)
                    val warp = tileFbm(u, v, 4, 71, 2) * 2.4f
                    val knotU = ((u + plank * 0.37f) % 1f) - 0.5f
                    val knotV = (inP.toFloat() / plankH) - 0.5f
                    val knotDist = sqrt(knotU * knotU * 6.5f + knotV * knotV * 1.4f)
                    val knotRing = sin(knotDist * 18f) * smoothstep(0.45f, 0.06f, knotDist) * 0.14f
                    val grain = sin((v * 28f + plank * 1.7f + warp) * PI.toFloat() * 2f) * 0.12f
                    val fiber = (tileValueNoise(u * 6f, v * 56f, 6, 56, 73) - 0.5f) * 0.15f
                    (0.14f + edge * 0.68f + grain + fiber + knotRing).coerceIn(0f, 1f)
                }
                5 -> { // Craggy stratified limestone & alpine slate cliffs
                    val warp = tileFbm(u, v, 4, 79, 3)
                    val strata = sin((v * 6f + warp * 1.15f) * PI.toFloat() * 2f) * 0.24f
                    val ridge = 1f - abs(tileFbm(u, v, 8, 83, 3) * 2f - 1f)
                    val grit = (tileValueNoise(u * 32f, v * 32f, 32, 32, 89) - 0.5f) * 0.16f
                    (0.32f + strata * 0.7f + ridge * 0.44f + grit).coerceIn(0f, 1f)
                }
                6 -> { // Soft wind-swept snow dunes with crisp crystalline micro-relief
                    val warp = tileFbm(u, v, 4, 107, 2)
                    val dune = sin((u * 3f + v * 1f + warp * 0.6f) * PI.toFloat() * 2f) * 0.22f
                    val micro = (tileFbm(u, v, 16, 113, 2) - 0.5f) * 0.10f
                    (0.50f + dune + micro).coerceIn(0f, 1f)
                }
                8 -> { // Tighter crisp 4-in-1 interlocking riveted steel chainmail rings with deep shadow holes
                    val cell = 8 * s
                    val half = cell * 0.5f
                    val ringR = 2.75f * s
                    val cx = (x % cell) - half
                    val cy = (y % cell) - half
                    val r1 = abs(sqrt(cx * cx + cy * cy) - ringR)
                    val ox = ((x + cell / 2) % cell) - half
                    val oy = ((y + cell / 2) % cell) - half
                    val r2 = abs(sqrt(ox * ox + oy * oy) - ringR)
                    val d = min(r1, r2)
                    val wire = (1f - (d / (1.30f * s))).coerceIn(0f, 1f)
                    val crown = sin(wire * PI.toFloat() * 0.5f)
                    val grain = (tileValueNoise(u * 28f, v * 28f, 28, 28, 88) - 0.5f) * 0.09f
                    (0.02f + crown * 0.96f + grain).coerceIn(0f, 1f)
                }
                15 -> { // Overlapping domed lamellar plates with raised central ribs, lacing cords & rivets
                    val rowH = 18 * s
                    val colW = 12 * s
                    val row = y / rowH
                    val stagger = if ((row and 1) == 1) colW / 2 else 0
                    val inR = y % rowH
                    val inC = (x + stagger) % colW
                    val uP = inC.toFloat() / colW
                    val vP = inR.toFloat() / rowH
                    val seam = inR <= s || inC <= s || inR == rowH - 1
                    if (seam) 0.05f
                    else {
                        val archX = sin(uP * PI.toFloat())
                        val ridge = smoothstep(0.22f, 0.0f, abs(uP - 0.5f)) * 0.14f
                        val archY = 0.22f + vP * 0.78f
                        val bevel = (0.28f + archX * 0.44f * archY + ridge + (if (vP > 0.76f) -0.24f else 0f))
                        val dxR = (uP - 0.5f) * 2f
                        val dyR = (vP - 0.42f) * 2.5f
                        val rivet = if (dxR * dxR + dyR * dyR < 0.055f) 0.28f else 0f
                        (bevel + rivet).coerceIn(0f, 1f)
                    }
                }
                16 -> { // Deep diamond-quilted padded gambeson linen with tucked stitch seams
                    val period = 20 * s
                    val half = 10f * s
                    val a = abs(((x + y) % period) - half) / half
                    val b = abs(((x - y + size * 4) % period) - half) / half
                    val cushion = min(a, b)
                    val stitch = if (cushion < 0.09f) -0.18f else 0f
                    val weave = (sin(u * size * 0.72f) * sin(v * size * 0.72f)) * 0.06f
                    (0.11f + cushion.pow(0.50f) * 0.84f + stitch + weave).coerceIn(0f, 1f)
                }
                25 -> { // Overlapping curved barrel terracotta/slate shingles
                    val rowH = 24 * s
                    val tileW = 28 * s
                    val row = y / rowH
                    val offset = if ((row and 1) == 1) tileW / 2 else 0
                    val inR = y % rowH
                    val inC = (x + offset) % tileW
                    val uT = inC.toFloat() / tileW
                    val arch = sin(uT * PI.toFloat())
                    val vT = inR.toFloat() / rowH
                    val scallop = if (vT > 0.76f) ((vT - 0.76f) / 0.24f) * (1f - arch * 0.55f) else 0f
                    val drop = (0.28f + vT * 0.56f) * (0.45f + arch * 0.55f) - scallop * 0.45f
                    val grain = (tileFbm(u, v, 16, 97, 2) - 0.5f) * 0.10f
                    (drop + grain).coerceIn(0f, 1f)
                }
                3, 18, 19 -> { // Armorer's forged steel / blued iron / burnished gold with hammered dimple patina & fine brushing
                    val streak = (tileValueNoise(u * 6f, v * 56f, 6, 56, layer * 13) - 0.5f) * 0.25f
                    val crossScratch = (tileValueNoise(u * 40f, v * 14f, 40, 14, layer * 31) - 0.5f) * 0.16f
                    val hammer = abs(tileFbm(u, v, 14, layer * 19, 3) * 2f - 1f) * 0.28f - 0.12f
                    (0.50f + streak + crossScratch + hammer).coerceIn(0f, 1f)
                }
                7, 24 -> { // Glossy combed horse coat hair with subtle organic dappling
                    val flow = (tileValueNoise(u * 8f, v * 44f, 8, 44, layer * 17) - 0.5f) * 0.28f
                    val sheen = (tileFbm(u, v, 8, layer * 23, 3) - 0.5f) * 0.18f
                    (0.50f + flow + sheen).coerceIn(0f, 1f)
                }
                9, 20, 21, 22, 23 -> { // Tactile woven medieval wool/linen twill with yarn slubs
                    val warpThread = sin(u * size * 0.72f) * 0.16f
                    val weftThread = sin(v * size * 0.72f + (if (((x / (2 * s)) and 1) == 0) 0f else PI.toFloat())) * 0.16f
                    val slub = (tileFbm(u, v, 12, layer * 7, 2) - 0.5f) * 0.14f
                    (0.50f + warpThread + weftThread + slub).coerceIn(0f, 1f)
                }
                1 -> { // Compacted earth road with wheel ruts, loam & scattered river pebbles
                    val coarse = tileFbm(u, v, 6, 29, 3) * 0.48f
                    val pebble = smoothstep(0.58f, 0.86f, tileValueNoise(u * 22f, v * 22f, 22, 22, 41)) * 0.36f
                    val grit = (tileValueNoise(u * 48f, v * 48f, 48, 48, 47) - 0.5f) * 0.16f
                    (0.18f + coarse + pebble + grit).coerceIn(0f, 1f)
                }
                17 -> { // Rich oiled pebbled saddle leather hide with organic creases & stitched border
                    val pore = tileFbm(u, v, 24, 67, 2) * 0.52f
                    val crease = (1f - abs(tileFbm(u, v, 6, 73, 2) * 2f - 1f)) * 0.30f
                    (0.28f + pore - crease * 0.36f).coerceIn(0f, 1f)
                }
                10, 14 -> { // Layered foliage leaf clusters with crisp central vein ridges
                    val cluster = tileFbm(u, v, 8, layer * 17, 3) * 0.56f
                    val microLeaf = (1f - abs(tileFbm(u, v, 20, layer * 29, 2) * 2f - 1f)) * 0.30f
                    val vein = abs(sin((u * 14f + v * 6f + tileFbm(u, v, 6, layer * 11, 2) * 0.8f) * PI.toFloat())) * 0.14f
                    (0.14f + cluster + microLeaf + vein).coerceIn(0f, 1f)
                }
                12 -> { // Vertical grass blades with central midrib crease & fibrous ridges
                    val bladeWarp = sin(v * PI.toFloat() * 2f) * 0.06f
                    val bladeFreq = 18f
                    val phase = ((u + bladeWarp) * bladeFreq) % 1f
                    val pNorm = if (phase < 0f) phase + 1f else phase
                    val crown = sin(pNorm * PI.toFloat())
                    val midrib = smoothstep(0.22f, 0.0f, abs(pNorm - 0.5f)) * 0.24f
                    val fiber = (tileValueNoise(u * 44f, v * 10f, 44, 10, 127) - 0.5f) * 0.16f
                    (0.16f + crown * 0.62f + midrib + fiber).coerceIn(0f, 1f)
                }
                else -> { // Dense meadow turf clumps & fine organic grass blades
                    val macro = tileFbm(u, v, 5, 17, 3) * 0.38f
                    val clump = tileFbm(u, v, 16, 23, 2) * 0.34f
                    val blade = tileValueNoise(u * 48f, v * 24f, 48, 24, 31) * 0.28f
                    (macro + clump + blade).coerceIn(0f, 1f)
                }
            }
        }

        private fun hash01(x: Int, y: Int, seed: Int): Float {
            var n = x * 374761393 + y * 668265263 + seed * 1442695041
            n = (n xor (n ushr 13)) * 1274126177
            return ((n xor (n ushr 16)) and 0xFFFF) / 65535f
        }

        private fun hashWrap(x: Int, y: Int, px: Int, py: Int, seed: Int): Float {
            val wx = ((x % px) + px) % px
            val wy = ((y % py) + py) % py
            return hash01(wx, wy, seed)
        }

        private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
            val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        private fun tileValueNoise(ux: Float, uy: Float, periodX: Int, periodY: Int, seed: Int): Float {
            val x0 = floor(ux).toInt()
            val y0 = floor(uy).toInt()
            val fx = ux - x0
            val fy = uy - y0
            val sx = fx * fx * (3f - 2f * fx)
            val sy = fy * fy * (3f - 2f * fy)
            val n00 = hashWrap(x0, y0, periodX, periodY, seed)
            val n10 = hashWrap(x0 + 1, y0, periodX, periodY, seed)
            val n01 = hashWrap(x0, y0 + 1, periodX, periodY, seed)
            val n11 = hashWrap(x0 + 1, y0 + 1, periodX, periodY, seed)
            val nx0 = n00 + (n10 - n00) * sx
            val nx1 = n01 + (n11 - n01) * sx
            return nx0 + (nx1 - nx0) * sy
        }

        private fun tileFbm(u: Float, v: Float, baseFreq: Int, seed: Int, octaves: Int = 4): Float {
            var sum = 0f
            var amp = 0.5f
            var norm = 0f
            var freq = baseFreq
            var s = seed
            for (o in 0 until octaves) {
                sum += tileValueNoise(u * freq, v * freq, freq, freq, s) * amp
                norm += amp
                amp *= 0.5f
                freq *= 2
                s += 137
            }
            return sum / norm.coerceAtLeast(1e-4f)
        }

        private fun putPx(buf: ByteBuffer, r: Int, g: Int, b: Int, a: Int = 255) {
            buf.put(r.coerceIn(0, 255).toByte())
            buf.put(g.coerceIn(0, 255).toByte())
            buf.put(b.coerceIn(0, 255).toByte())
            buf.put(a.coerceIn(0, 255).toByte())
        }

        private fun fillSolidStylized(buf: ByteBuffer, r: Int, g: Int, b: Int, variance: Int) {
            val inv = 1f / TEX_SIZE
            for (y in 0 until TEX_SIZE) {
                val v = y * inv
                for (x in 0 until TEX_SIZE) {
                    val u = x * inv
                    val n = ((tileFbm(u, v, 6, r * 3 + g, 2) - 0.5f) * variance * 1.4f).roundToInt()
                    putPx(buf, r + n, g + n, b + n)
                }
            }
        }

        private fun fillBrushedMetal(buf: ByteBuffer, r: Int, g: Int, b: Int, streakAmp: Int) {
            val inv = 1f / TEX_SIZE
            val isWarmMetal = r > b + 24
            for (y in 0 until TEX_SIZE) {
                val v = y * inv
                for (x in 0 until TEX_SIZE) {
                    val u = x * inv
                    val streak = ((tileValueNoise(u * 6f, v * 64f, 6, 64, r + b) - 0.5f) * streakAmp * 3.0f).roundToInt()
                    val cross = ((tileValueNoise(u * 44f, v * 16f, 44, 16, r * 3 + g) - 0.5f) * 14f).roundToInt()
                    val hammer = ((abs(tileFbm(u, v, 14, g * 5 + r, 3) * 2f - 1f) - 0.44f) * 34f).roundToInt()
                    val patina = ((tileFbm(u, v, 6, r * 7 + b, 2) - 0.5f) * 22f).roundToInt()
                    val gleam = if (hammer > 8) 8 else 0
                    val d = streak + cross + hammer + patina + gleam
                    if (isWarmMetal) {
                        putPx(buf, r + d + (if (gleam > 0) 6 else 0), g + d, b + d - (if (patina < -6) 6 else 0))
                    } else {
                        putPx(buf, r + d - (if (patina < -6) 4 else 0), g + d, b + d + (if (gleam > 0) 7 else 2))
                    }
                }
            }
        }

        private fun fillStratifiedRock(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            val inv = 1f / TEX_SIZE
            for (y in 0 until TEX_SIZE) {
                val v = y * inv
                for (x in 0 until TEX_SIZE) {
                    val u = x * inv
                    val warp = tileFbm(u, v, 4, 79, 3)
                    val strata = sin((v * 7f + warp * 1.4f) * PI.toFloat() * 2f) * 22f
                    val ironBand = smoothstep(0.55f, 0.85f, sin((v * 3f + warp * 0.9f) * PI.toFloat() * 2f) * 0.5f + 0.5f)
                    val crack = smoothstep(0.09f, 0.0f, abs(tileFbm(u, v, 7, 83, 3) * 2f - 1f)) * -38f
                    val grain = (tileFbm(u, v, 18, 91, 2) - 0.5f) * 26f
                    val lichen = smoothstep(0.64f, 0.80f, tileFbm(u, v, 9, 101, 2))
                    val d = (strata + crack + grain).roundToInt()
                    val rr = r + d + (ironBand * 12f).roundToInt() - (lichen * 24f).roundToInt()
                    val gg = g + d + (ironBand * 3f).roundToInt() + (lichen * 10f).roundToInt()
                    val bb = b + (d * 0.94f).roundToInt() - (ironBand * 6f).roundToInt() - (lichen * 30f).roundToInt()
                    putPx(buf, rr, gg, bb)
                }
            }
        }

        private fun fillSnowDrifts(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            val inv = 1f / TEX_SIZE
            for (y in 0 until TEX_SIZE) {
                val v = y * inv
                for (x in 0 until TEX_SIZE) {
                    val u = x * inv
                    val warp = tileFbm(u, v, 4, 107, 2)
                    val drift = sin((u * 3f + v * 1.5f + warp * 0.7f) * PI.toFloat() * 2f) * 14f
                    val ripple = sin((u * 12f - v * 4f + warp * 1.1f) * PI.toFloat() * 2f) * 4f
                    val shadowTint = (-drift * 0.65f).roundToInt()
                    val glint = if (hash01(x, y, 113) > 0.978f) 18 else 0
                    val crest = (drift + ripple).roundToInt()
                    putPx(buf, r + crest - shadowTint / 2 + glint, g + crest + glint, b + crest + shadowTint + glint)
                }
            }
        }

        private fun fillFoliageCluster(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            val inv = 1f / TEX_SIZE
            val isPine = g < 140
            for (y in 0 until TEX_SIZE) {
                val v = y * inv
                for (x in 0 until TEX_SIZE) {
                    val u = x * inv
                    // High-contrast overlapping leaf/needle silhouettes with deep canopy pockets & sunlit warm leaf edges
                    val macro = tileFbm(u, v, 5, r + g, 3)
                    val leafFreq = if (isPine) 24 else 18
                    val leafA = tileFbm(u, v, leafFreq, r * 3 + b, 3)
                    val leafB = tileValueNoise(
                        u * (if (isPine) 38f else 28f),
                        v * (if (isPine) 18f else 28f),
                        if (isPine) 38 else 28,
                        if (isPine) 18 else 28,
                        g + 19
                    )
                    val vein = abs(tileValueNoise(u * 34f, v * (if (isPine) 16f else 34f), 34, if (isPine) 16 else 34, b + 41) * 2f - 1f)
                    val voidMask = smoothstep(0.24f, 0.54f, leafA * 0.58f + macro * 0.24f + leafB * 0.18f)
                    val sunRim = smoothstep(0.52f, 0.84f, leafA * 0.50f + leafB * 0.30f + macro * 0.20f)
                    val twigShadow = smoothstep(0.22f, 0.04f, vein) * 0.10f
                    val shade = (0.62f + voidMask * 0.36f + sunRim * 0.22f - twigShadow).coerceIn(0.50f, 1.15f)
                    val warmR = (r * shade + sunRim * (if (isPine) 10f else 22f)).roundToInt()
                    val warmG = (g * shade + sunRim * (if (isPine) 12f else 18f)).roundToInt()
                    val warmB = (b * shade - sunRim * 6f).roundToInt()
                    putPx(buf, warmR, warmG, warmB)
                }
            }
        }

        private fun fillLeatherGrain(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            val inv = 1f / TEX_SIZE
            for (y in 0 until TEX_SIZE) {
                val v = y * inv
                for (x in 0 until TEX_SIZE) {
                    val u = x * inv
                    val hide = (tileFbm(u, v, 6, 67, 3) - 0.5f) * 32f
                    val pebble = (tileValueNoise(u * 38f, v * 38f, 38, 38, 71) - 0.5f) * 18f
                    val crease = smoothstep(0.11f, 0.0f, abs(tileFbm(u, v, 5, 73, 2) * 2f - 1f)) * -24f
                    val oilSheen = smoothstep(0.68f, 0.90f, tileFbm(u, v, 4, 89, 2)) * 12f
                    val d = (hide + pebble + crease + oilSheen).roundToInt()
                    putPx(buf, r + d + (oilSheen * 0.3f).roundToInt(), g + (d * 0.84f).roundToInt(), b + (d * 0.68f).roundToInt())
                }
            }
        }

        private fun fillMeadowGrass(buf: ByteBuffer) {
            // Painterly photorealistic seamless meadow turf with lush clover patches, dry straw tufts & subtle wildflower flecks
            val inv = 1f / TEX_SIZE
            for (y in 0 until TEX_SIZE) {
                val v = y * inv
                for (x in 0 until TEX_SIZE) {
                    val u = x * inv
                    val macro = tileFbm(u, v, 4, 11, 3)
                    val turf = tileFbm(u, v, 12, 23, 3)
                    val blade = tileValueNoise(u * 48f, v * 22f, 48, 22, 31)
                    val straw = smoothstep(0.64f, 0.88f, turf * 0.58f + blade * 0.42f)
                    val lush = smoothstep(0.28f, 0.68f, macro)
                    val rootAo = 0.78f + smoothstep(0.14f, 0.44f, blade) * 0.22f
                    val d = ((turf - 0.5f) * 32f + (blade - 0.5f) * 24f - (1f - rootAo) * 14f).roundToInt()
                    val rr = 196 + d + (straw * 24f).roundToInt() - (lush * 8f).roundToInt()
                    val gg = 188 + d + (straw * 16f).roundToInt() + (lush * 4f).roundToInt()
                    val bb = 148 + d - (straw * 8f).roundToInt() - (lush * 4f).roundToInt()
                    val speck = hash01(x, y, 47)
                    if (speck > 0.996f) {
                        putPx(buf, 212, 198, 138) // subtle dry seed fleck
                    } else {
                        putPx(buf, rr, gg, bb)
                    }
                }
            }
        }

        private fun fillWarmSoil(buf: ByteBuffer) {
            // Natural compacted dirt road with organic loam mottling, warm ochre grit, damp silt & rounded quartz pebbles
            val inv = 1f / TEX_SIZE
            for (y in 0 until TEX_SIZE) {
                val v = y * inv
                for (x in 0 until TEX_SIZE) {
                    val u = x * inv
                    val loam = tileFbm(u, v, 5, 29, 3)
                    val fine = tileFbm(u, v, 16, 37, 2)
                    val pebble = smoothstep(0.60f, 0.84f, tileValueNoise(u * 24f, v * 24f, 24, 24, 41))
                    val dark = smoothstep(0.32f, 0.08f, fine)
                    val ochre = smoothstep(0.56f, 0.84f, loam)
                    val d = ((loam - 0.5f) * 44f + (fine - 0.5f) * 28f - dark * 22f).roundToInt()
                    val pAdd = (pebble * 36f).roundToInt()
                    putPx(
                        buf,
                        184 + d + pAdd + (ochre * 12f).roundToInt(),
                        150 + (d * 0.85f).roundToInt() + pAdd + (ochre * 4f).roundToInt(),
                        110 + (d * 0.72f).roundToInt() + (pAdd * 0.92f).roundToInt()
                    )
                }
            }
        }

        private fun fillAshlarStone(buf: ByteBuffer) {
            // Crisp medieval ashlar masonry with warm limestone variation, deep mortar, weathering streaks & base moss
            val s = TEX_SIZE / 128
            val rowH = 32 * s
            val brickW = 64 * s
            val inv = 1f / TEX_SIZE
            val colsCount = TEX_SIZE / brickW
            val rowsCount = TEX_SIZE / rowH
            for (y in 0 until TEX_SIZE) {
                val v = y * inv
                val row = y / rowH
                val offset = if ((row and 1) == 1) brickW / 2 else 0
                val inRow = y % rowH
                for (x in 0 until TEX_SIZE) {
                    val u = x * inv
                    val bx = (x + offset) % brickW
                    val jitter = ((tileFbm(u, v, 8, 51, 2) - 0.5f) * 2.5f * s).roundToInt()
                    val effY = inRow + jitter / 2
                    val effX = bx + jitter / 2
                    val mortar = effY <= 2 * s || effX <= 2 * s || effY >= rowH - s || effX >= brickW - s
                    val bevelLight = effY in (3 * s)..(5 * s) || effX in (3 * s)..(5 * s)
                    val bevelDark = effY >= rowH - 3 * s || effX >= brickW - 3 * s
                    val bCol = ((x + offset) / brickW) % colsCount
                    val bRow = row % rowsCount
                    val bSeed = hashWrap(bCol, bRow, colsCount, rowsCount, 53)
                    val blockTone = ((bSeed - 0.5f) * 46f).roundToInt()
                    val warmShift = if (bSeed > 0.62f) 12 else if (bSeed < 0.30f) -8 else 0
                    val grit = ((tileFbm(u, v, 14, 59, 3) - 0.5f) * 32f).roundToInt()
                    val moss = smoothstep(0.60f, 0.84f, tileFbm(u, v, 6, 67, 2)) * (if (mortar) 0.95f else 0.30f)
                    if (mortar) {
                        val mr = 104 + grit - (moss * 34f).roundToInt()
                        val mg = 104 + grit + (moss * 18f).roundToInt()
                        val mb = 92 + grit - (moss * 34f).roundToInt()
                        putPx(buf, mr, mg, mb)
                    } else {
                        val bv = (if (bevelLight) 20 else 0) + (if (bevelDark) -20 else 0)
                        val rr = 206 + blockTone + warmShift + grit + bv - (moss * 30f).roundToInt()
                        val gg = 198 + blockTone + (warmShift / 2) + grit + bv + (moss * 12f).roundToInt()
                        val bb = 184 + blockTone - warmShift / 2 + grit + bv - (moss * 30f).roundToInt()
                        putPx(buf, rr, gg, bb)
                    }
                }
            }
        }

        private fun fillWoodPlanks(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            // Rich weathered oak planks with staggered vertical end-joints, knots, bevel shadows & rusted iron nails
            val s = TEX_SIZE / 128
            val plankH = 32 * s
            val inv = 1f / TEX_SIZE
            for (y in 0 until TEX_SIZE) {
                val v = y * inv
                val plank = y / plankH
                val inP = y % plankH
                val seamY = inP <= s || inP >= plankH - 1
                val bevelTop = inP in (2 * s)..(3 * s)
                val bevelBot = inP in (plankH - 3 * s)..(plankH - 2 * s)
                val plankVar = ((hash01(plank, 3, 71) - 0.5f) * 34f).roundToInt()
                val jointOffset = plank * 53 * s + 19 * s
                val nailX1 = ((plank * 53 * s + 19 * s + 5 * s) % TEX_SIZE)
                val nailX2 = ((nailX1 + TEX_SIZE / 2 - 10 * s) % TEX_SIZE)
                for (x in 0 until TEX_SIZE) {
                    val u = x * inv
                    val jx = (x + jointOffset) % (TEX_SIZE / 2)
                    val seamX = jx <= s
                    val warp = tileFbm(u, v, 4, 71, 2) * 2.4f
                    val knotU = ((u + plank * 0.37f) % 1f) - 0.5f
                    val knotV = (inP.toFloat() / plankH) - 0.5f
                    val knotDist = sqrt(knotU * knotU * 6.5f + knotV * knotV * 1.4f)
                    val knot = smoothstep(0.45f, 0.05f, knotDist)
                    val knotDark = (knot * -34f + sin(knotDist * 20f) * knot * 15f).roundToInt()
                    val grain = (sin((v * 30f + plank * 1.7f + warp) * PI.toFloat() * 2f) * 20f).roundToInt()
                    val fiber = ((tileValueNoise(u * 6f, v * 60f, 6, 60, 73) - 0.5f) * 22f).roundToInt()
                    val wear = ((tileFbm(u, v, 9, 77, 2) - 0.5f) * 20f).roundToInt()
                    val nearNail = (inP in (6 * s)..(10 * s) || inP in (21 * s)..(25 * s)) &&
                        (abs(x - nailX1) <= 2 * s || abs(x - nailX2) <= 2 * s)
                    val isNail = (inP in (7 * s)..(9 * s) || inP in (22 * s)..(24 * s)) &&
                        (abs(x - nailX1) <= s || abs(x - nailX2) <= s)
                    if (seamY || seamX) {
                        putPx(buf, r - 76, g - 60, b - 44)
                    } else if (isNail) {
                        putPx(buf, 44, 48, 56)
                    } else if (nearNail) {
                        putPx(buf, r - 24, g - 36, b - 38)
                    } else {
                        val bv = (if (bevelTop) 18 else 0) + (if (bevelBot) -20 else 0)
                        val d = plankVar + grain + fiber + wear + knotDark + bv
                        putPx(buf, r + d, g + (d * 0.87f).roundToInt(), b + (d * 0.70f).roundToInt())
                    }
                }
            }
        }

        private fun fillMailDiamond(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            // Dense razor-sharp 4-in-1 riveted chainmail links with directional top-arc sheen & deep interstitial holes
            val s = TEX_SIZE / 128
            val cell = 8 * s
            val half = cell * 0.5f
            val ringR = 2.75f * s
            val inv = 1f / TEX_SIZE
            for (y in 0 until TEX_SIZE) {
                val cy = (y % cell) - half
                val oy = ((y + cell / 2) % cell) - half
                val v = y * inv
                for (x in 0 until TEX_SIZE) {
                    val u = x * inv
                    val cx = (x % cell) - half
                    val ox = ((x + cell / 2) % cell) - half
                    val dist1 = sqrt(cx * cx + cy * cy)
                    val dist2 = sqrt(ox * ox + oy * oy)
                    val d1 = abs(dist1 - ringR)
                    val d2 = abs(dist2 - ringR)
                    val useFirst = d1 <= d2
                    val d = if (useFirst) d1 else d2
                    val ry = if (useFirst) cy else oy
                    val topSheen = (-ry / ringR).coerceIn(-0.4f, 1.0f)
                    val patina = ((tileFbm(u, v, 7, 81, 2) - 0.5f) * 22f).roundToInt()
                    val delta = when {
                        d < 0.68f * s -> 62 + (topSheen * 32f).roundToInt() + patina
                        d < 1.32f * s -> 10 + (topSheen * 14f).roundToInt() + patina
                        else -> -92 + patina / 2
                    }
                    putPx(buf, r + delta, g + delta, b + delta + (if (delta > 28) 14 else 0))
                }
            }
        }

        private fun fillLamellarBands(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            val s = TEX_SIZE / 128
            val rowH = 18 * s
            val colW = 12 * s
            for (y in 0 until TEX_SIZE) {
                val rowIdx = y / rowH
                val stagger = if ((rowIdx and 1) == 1) colW / 2 else 0
                val row = y % rowH
                val vP = row.toFloat() / rowH
                for (x in 0 until TEX_SIZE) {
                    val col = (x + stagger) % colW
                    val uP = col.toFloat() / colW
                    val seam = row <= s || col <= s || row == rowH - 1
                    val dxR = (uP - 0.5f) * 2f
                    val dyR = (vP - 0.42f) * 2.5f
                    val rivet = dxR * dxR + dyR * dyR < 0.060f
                    val lacing = row in (8 * s)..(10 * s) && col in (4 * s)..(7 * s) && !rivet
                    val centerRib = smoothstep(0.18f, 0.0f, abs(uP - 0.5f)) * 32f
                    val bevel = ((sin(uP * PI.toFloat()) - 0.35f) * 34f + centerRib +
                        (if (vP < 0.28f) 28f else if (vP > 0.74f) -44f else 0f)).roundToInt()
                    val plateVar = ((hashWrap((x + stagger) / colW, rowIdx, TEX_SIZE / colW + 1, TEX_SIZE / rowH + 1, 15) - 0.5f) * 22f).roundToInt()
                    when {
                        seam -> putPx(buf, r - 96, g - 92, b - 84)
                        rivet -> putPx(buf, 250, 214, 122)
                        lacing -> putPx(buf, 148, 72, 34)
                        else -> putPx(buf, r + bevel + plateVar, g + bevel + plateVar, b + bevel + plateVar + (if (bevel > 20) 9 else 0))
                    }
                }
            }
        }

        private fun fillQuiltedGambeson(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            val s = TEX_SIZE / 128
            val period = 20 * s
            val half = 10f * s
            val inv = 1f / TEX_SIZE
            for (y in 0 until TEX_SIZE) {
                val v = y * inv
                for (x in 0 until TEX_SIZE) {
                    val u = x * inv
                    val a = abs(((x + y) % period) - half) / half
                    val bb = abs(((x - y + TEX_SIZE * 4) % period) - half) / half
                    val edge = min(a, bb)
                    val stitch = edge < 0.09f
                    val puff = (edge.pow(0.50f) * 40f).roundToInt()
                    val linen = ((tileValueNoise(u * 56f, v * 56f, 56, 56, 16) - 0.5f) * 16f).roundToInt()
                    val wear = ((tileFbm(u, v, 8, 22, 2) - 0.5f) * 18f).roundToInt()
                    val d = if (stitch) -54 + wear / 2 else (puff + linen + wear - 16)
                    putPx(buf, r + d, g + d, b + d)
                }
            }
        }

        private fun fillSubtleFabric(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            val inv = 1f / TEX_SIZE
            for (y in 0 until TEX_SIZE) {
                val v = y * inv
                for (x in 0 until TEX_SIZE) {
                    val u = x * inv
                    val twill = (sin((x + y) * 1.1f) * 8f).roundToInt()
                    val weave = ((sin(x * 0.95f) * sin(y * 0.95f)) * 13f).roundToInt()
                    val slub = ((tileFbm(u, v, 10, r + g, 3) - 0.5f) * 24f).roundToInt()
                    val d = weave + twill + slub
                    putPx(buf, r + d, g + d, b + d)
                }
            }
        }

        private fun fillRoofShingles(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            // Overlapping curved terracotta/copper tiles with deep shadow undersides, kiln variation & soft moss flecks
            val s = TEX_SIZE / 128
            val rowH = 24 * s
            val tileW = 28 * s
            val colsCount = TEX_SIZE / tileW
            val rowsCount = TEX_SIZE / rowH
            val inv = 1f / TEX_SIZE
            for (y in 0 until TEX_SIZE) {
                val v = y * inv
                val row = y / rowH
                val offset = if ((row and 1) == 1) tileW / 2 else 0
                val inRow = y % rowH
                val vT = inRow.toFloat() / rowH
                for (x in 0 until TEX_SIZE) {
                    val u = x * inv
                    val inTile = (x + offset) % tileW
                    val uT = inTile.toFloat() / tileW
                    val arch = sin(uT * PI.toFloat())
                    val edge = inRow <= s || inTile <= s
                    val underShadow = vT < 0.24f
                    val tSeed = hashWrap(((x + offset) / tileW) % colsCount, row % rowsCount, colsCount, rowsCount, 97)
                    val tint = ((tSeed - 0.5f) * 46f).roundToInt()
                    val weather = ((tileFbm(u, v, 10, 103, 2) - 0.5f) * 24f).roundToInt()
                    val highlight = ((arch - 0.52f) * 40f + (vT - 0.44f) * 22f).roundToInt()
                    val moss = smoothstep(0.64f, 0.86f, tileFbm(u, v, 7, 109, 2))
                    if (edge) {
                        putPx(buf, r - 68, g - 48, b - 34)
                    } else {
                        val sh = if (underShadow) -30 else 0
                        val rr = r + tint + highlight + weather + sh - (moss * 50f).roundToInt()
                        val gg = g + (tint * 0.72f).roundToInt() + highlight + weather + sh + (moss * 18f).roundToInt()
                        val bb = b + (tint * 0.48f).roundToInt() + (highlight * 0.7f).roundToInt() + sh - (moss * 26f).roundToInt()
                        putPx(buf, rr, gg, bb)
                    }
                }
            }
        }

        private fun fillGrassBladeAlpha(buf: ByteBuffer) {
            // 11 organic arching meadow blades with varied heights, midrib highlights, root AO & golden seed-head tips
            val centers = floatArrayOf(0.06f, 0.14f, 0.23f, 0.32f, 0.41f, 0.50f, 0.59f, 0.68f, 0.77f, 0.86f, 0.94f)
            val heights = floatArrayOf(0.54f, 0.78f, 0.68f, 0.95f, 0.84f, 0.99f, 0.76f, 0.92f, 0.66f, 0.80f, 0.50f)
            val lean = floatArrayOf(-0.14f, -0.09f, -0.06f, -0.04f, 0.02f, -0.02f, 0.05f, 0.03f, 0.08f, 0.10f, 0.14f)
            val widths = floatArrayOf(0.030f, 0.034f, 0.028f, 0.038f, 0.032f, 0.040f, 0.030f, 0.036f, 0.028f, 0.034f, 0.028f)
            for (y in 0 until TEX_SIZE) {
                val v = 1f - (y.toFloat() / (TEX_SIZE - 1)) // 0 bottom, 1 top
                for (x in 0 until TEX_SIZE) {
                    val u = x.toFloat() / (TEX_SIZE - 1)
                    var cov = 0f
                    var shade = 1f
                    var rib = 0f
                    var seedHead = 0f
                    for (i in centers.indices) {
                        val h = heights[i]
                        if (v > h) continue
                        val t = v / h
                        val cx = centers[i] + lean[i] * t * t * (0.7f + 0.3f * t)
                        var halfW = (1f - t * t) * widths[i] + 0.003f
                        // Slender golden-wheat seed plumes on select tall blades
                        val isPlume = (i == 3 || i == 5 || i == 7) && t > 0.78f
                        if (isPlume) {
                            val pt = (t - 0.78f) / 0.22f
                            halfW += sin(pt * PI.toFloat()) * 0.014f
                        }
                        val dx = abs(u - cx)
                        if (dx <= halfW) {
                            cov = 1f
                            shade = 0.72f + (i % 4) * 0.09f
                            rib = (1f - dx / halfW) * 0.18f
                            seedHead = if (isPlume) 1f else 0f
                        }
                    }
                    // Natural muted dry olive/sage grass blades with golden seed plumes and soft root transition
                    val rootAo = (0.84f + smoothstep(0.0f, 0.38f, v) * 0.16f)
                    val tipGlow = smoothstep(0.62f, 1.0f, v)
                    val rVal = (((88f + v * 66f + tipGlow * 22f) * (shade + rib) + seedHead * 42f) * rootAo).roundToInt()
                    val gVal = (((92f + v * 64f + tipGlow * 14f) * (shade + rib) + seedHead * 28f) * rootAo).roundToInt()
                    val bVal = (((64f + v * 36f) * shade + seedHead * 10f) * rootAo).roundToInt()
                    putPx(buf, rVal, gVal, bVal, if (cov > 0.5f) 255 else 0)
                }
            }
        }

        private fun fillSmokePuffAlpha(buf: ByteBuffer) {
            val half = (TEX_SIZE - 1) * 0.5f
            val inv = 1f / TEX_SIZE
            for (y in 0 until TEX_SIZE) {
                val dy = (y - half) / half
                val v = y * inv
                for (x in 0 until TEX_SIZE) {
                    val dx = (x - half) / half
                    val u = x * inv
                    val dist = sqrt(dx * dx + dy * dy)
                    val billow = tileFbm(u, v, 5, 131, 4)
                    val a = ((1f - dist + (billow - 0.5f) * 0.34f) / 0.88f).coerceIn(0f, 1f)
                    val soft = a * a * (3f - 2f * a)
                    val shade = (212 + (billow * 42f).roundToInt()).coerceIn(190, 252)
                    putPx(buf, shade, shade - 3, shade - 10, (soft * 228f).roundToInt())
                }
            }
        }
    }

    val textureArrayId: Int
    val pbrParamArrayId: Int
    private val ownerContext: EGLContext = EGL14.eglGetCurrentContext()
    private var released = false
    private var uploadPhase = 0
    private var uploadCursor = 0
    private val gpuTexSize: Int = if (context != null) RUNTIME_TEX_SIZE else TEX_SIZE

    val isAlbedoReady: Boolean get() = uploadPhase >= 2
    val isFullyUploaded: Boolean get() = uploadPhase >= 4
    private var sharedUploadBuf: ByteBuffer? = null
    private var upscaleHorizScratch: FloatArray? = null
    private val photoAlbedoCache = HashMap<Int, ByteArray>(5)
    private val photoPbrCache = HashMap<Int, ByteArray>(5)

    private fun obtainUploadBuf(byteCount: Int): ByteBuffer {
        val cur = sharedUploadBuf
        if (cur != null && cur.capacity() >= byteCount) return cur
        return ByteBuffer.allocateDirect(byteCount).order(ByteOrder.nativeOrder()).also {
            sharedUploadBuf = it
        }
    }

    init {
        val ids = IntArray(2)
        GLES30.glGenTextures(2, ids, 0)
        textureArrayId = ids[0]
        pbrParamArrayId = ids[1]

        val maxAniso = queryMaxAnisotropy()

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, textureArrayId)
        GLES30.glTexImage3D(
            GLES30.GL_TEXTURE_2D_ARRAY, 0, GLES30.GL_RGBA8,
            gpuTexSize, gpuTexSize, LAYER_COUNT, 0,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        if (maxAniso > 1f) {
            GLES30.glTexParameterf(GLES30.GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAX_ANISOTROPY_EXT, maxAniso)
        }

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, pbrParamArrayId)
        GLES30.glTexImage3D(
            GLES30.GL_TEXTURE_2D_ARRAY, 0, GLES30.GL_RGBA8,
            gpuTexSize, gpuTexSize, LAYER_COUNT, 0,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        if (maxAniso > 1f) {
            GLES30.glTexParameterf(GLES30.GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAX_ANISOTROPY_EXT, maxAniso)
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, 0)

        if (!deferredUpload) {
            prewarm(null)
            while (!uploadNextStage()) {
                // Synchronous completion
            }
        }
    }

    private fun queryMaxAnisotropy(): Float {
        return try {
            val exts = GLES30.glGetString(GLES30.GL_EXTENSIONS) ?: return 1f
            if (exts.contains("GL_EXT_texture_filter_anisotropic")) {
                val buf = FloatArray(1)
                GLES30.glGetFloatv(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT, buf, 0)
                buf[0].coerceIn(1f, 16f)
            } else 1f
        } catch (_: Throwable) {
            1f
        }
    }

    fun uploadNextStage(): Boolean {
        if (released) return true
        when (uploadPhase) {
            0 -> {
                val start = uploadCursor
                val end = if (photoSpecForLayer(start) != null && context != null) {
                    (start + 1).coerceAtMost(LAYER_COUNT)
                } else {
                    var e = start + 1
                    if (e < LAYER_COUNT && (photoSpecForLayer(e) == null || context == null)) {
                        e++
                    }
                    e.coerceAtMost(LAYER_COUNT)
                }
                uploadAlbedoRange(start, end)
                uploadCursor = end
                if (uploadCursor >= LAYER_COUNT) {
                    uploadPhase = 1
                    uploadCursor = 0
                }
            }
            1 -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, textureArrayId)
                GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D_ARRAY)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, 0)
                uploadPhase = 2
                uploadCursor = 0
            }
            2 -> {
                val start = uploadCursor
                val end = (start + 2).coerceAtMost(LAYER_COUNT)
                uploadPbrRange(start, end)
                uploadCursor = end
                if (uploadCursor >= LAYER_COUNT) {
                    uploadPhase = 3
                }
            }
            3 -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, pbrParamArrayId)
                GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D_ARRAY)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, 0)
                photoAlbedoCache.clear()
                photoPbrCache.clear()
                sharedUploadBuf = null
                upscaleHorizScratch = null
                uploadPhase = 4
            }
        }
        return uploadPhase >= 4
    }

    private fun photoSpecForLayer(layer: Int): PhotoLayerSpec? = when (layer) {
        0 -> PhotoLayerSpec(R.drawable.img_tex_meadow_grass, baseRough = 0.84f, baseMetal = 0.0f, normalStrength = 3.8f, roughVar = 0.16f)
        1 -> PhotoLayerSpec(R.drawable.img_tex_dirt_earth, baseRough = 0.86f, baseMetal = 0.0f, normalStrength = 4.3f, roughVar = 0.20f)
        2 -> PhotoLayerSpec(R.drawable.img_tex_castle_stone, baseRough = 0.74f, baseMetal = 0.0f, normalStrength = 4.9f, roughVar = 0.25f)
        5 -> PhotoLayerSpec(R.drawable.img_tex_cliff_rock, baseRough = 0.78f, baseMetal = 0.0f, normalStrength = 5.2f, roughVar = 0.25f)
        25 -> PhotoLayerSpec(R.drawable.img_tex_roof_shingles, baseRough = 0.56f, baseMetal = 0.14f, normalStrength = 5.0f, roughVar = 0.25f)
        else -> null
    }

    private fun ensurePhotoLayerDecoded(layer: Int, spec: PhotoLayerSpec) {
        if (photoAlbedoCache.containsKey(layer)) return
        val ctx = context ?: return
        try {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inScaled = false
                inSampleSize = 1 // Keep full 1024x1024 photographic source for crisp area-averaged downsampling
            }
            val raw = BitmapFactory.decodeResource(ctx.resources, spec.resId, opts) ?: return
            val srcW = raw.width
            val srcH = raw.height
            val sz = gpuTexSize
            val count = sz * sz

            val rF = FloatArray(count)
            val gF = FloatArray(count)
            val bF = FloatArray(count)

            if (srcW == sz * 2 && srcH == sz * 2) {
                // High-quality 2x2 box-filter area downsample preserving all 4 source pixels (zero aliasing/blur skip)
                val row0 = IntArray(srcW)
                val row1 = IntArray(srcW)
                for (y in 0 until sz) {
                    raw.getPixels(row0, 0, srcW, 0, y * 2, srcW, 1)
                    raw.getPixels(row1, 0, srcW, 0, y * 2 + 1, srcW, 1)
                    val dstRow = y * sz
                    for (x in 0 until sz) {
                        val sx = x * 2
                        val p00 = row0[sx]; val p01 = row0[sx + 1]
                        val p10 = row1[sx]; val p11 = row1[sx + 1]
                        val idx = dstRow + x
                        rF[idx] = (((p00 ushr 16) and 0xFF) + ((p01 ushr 16) and 0xFF) + ((p10 ushr 16) and 0xFF) + ((p11 ushr 16) and 0xFF)) * 0.25f
                        gF[idx] = (((p00 ushr 8) and 0xFF) + ((p01 ushr 8) and 0xFF) + ((p10 ushr 8) and 0xFF) + ((p11 ushr 8) and 0xFF)) * 0.25f
                        bF[idx] = ((p00 and 0xFF) + (p01 and 0xFF) + (p10 and 0xFF) + (p11 and 0xFF)) * 0.25f
                    }
                }
                raw.recycle()
            } else {
                val bmp = if (srcW != sz || srcH != sz) {
                    Bitmap.createScaledBitmap(raw, sz, sz, true).also {
                        if (it !== raw) raw.recycle()
                    }
                } else raw
                val pixels = IntArray(count)
                bmp.getPixels(pixels, 0, sz, 0, 0, sz, sz)
                bmp.recycle()
                for (i in 0 until count) {
                    val c = pixels[i]
                    rF[i] = ((c ushr 16) and 0xFF).toFloat()
                    gF[i] = ((c ushr 8) and 0xFF).toFloat()
                    bF[i] = (c and 0xFF).toFloat()
                }
            }

            // Gentle wrapping unsharp micro-contrast pass so stone mortar, shingles, pebbles & turf pop razor-sharp
            val albedoBytes = ByteArray(count * 4)
            val lum = FloatArray(count)
            val sharpAmt = 0.28f
            var oi = 0
            for (y in 0 until sz) {
                val yU = ((y - 1 + sz) % sz) * sz
                val yC = y * sz
                val yD = ((y + 1) % sz) * sz
                for (x in 0 until sz) {
                    val xL = (x - 1 + sz) % sz
                    val xR = (x + 1) % sz
                    val idx = yC + x
                    val blurR = (rF[yU + x] + rF[yD + x] + rF[yC + xL] + rF[yC + xR]) * 0.25f
                    val blurG = (gF[yU + x] + gF[yD + x] + gF[yC + xL] + gF[yC + xR]) * 0.25f
                    val blurB = (bF[yU + x] + bF[yD + x] + bF[yC + xL] + bF[yC + xR]) * 0.25f
                    val r = (rF[idx] + (rF[idx] - blurR) * sharpAmt).roundToInt().coerceIn(0, 255)
                    val g = (gF[idx] + (gF[idx] - blurG) * sharpAmt).roundToInt().coerceIn(0, 255)
                    val b = (bF[idx] + (bF[idx] - blurB) * sharpAmt).roundToInt().coerceIn(0, 255)
                    albedoBytes[oi++] = r.toByte()
                    albedoBytes[oi++] = g.toByte()
                    albedoBytes[oi++] = b.toByte()
                    albedoBytes[oi++] = 255.toByte()
                    lum[idx] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                }
            }

            Thread.yield()
            // Dual-scale wrapping Sobel tangent-space normal map (fine 3x3 micro-grain + macro 2-px bevel relief)
            val pbrBytes = ByteArray(count * 4)
            val str = spec.normalStrength * 1.18f
            var pi = 0
            for (y in 0 until sz) {
                val yU = (y - 1 + sz) % sz
                val yD = (y + 1) % sz
                val yU2 = (y - 2 + sz) % sz
                val yD2 = (y + 2) % sz
                for (x in 0 until sz) {
                    val xL = (x - 1 + sz) % sz
                    val xR = (x + 1) % sz
                    val xL2 = (x - 2 + sz) % sz
                    val xR2 = (x + 2) % sz
                    val hTL = lum[yU * sz + xL]; val hTC = lum[yU * sz + x]; val hTR = lum[yU * sz + xR]
                    val hML = lum[y * sz + xL];                               val hMR = lum[y * sz + xR]
                    val hBL = lum[yD * sz + xL]; val hBC = lum[yD * sz + x]; val hBR = lum[yD * sz + xR]
                    val fineX = ((hTR + 2f * hMR + hBR) - (hTL + 2f * hML + hBL)) * 0.25f
                    val fineY = ((hBL + 2f * hBC + hBR) - (hTL + 2f * hTC + hTR)) * 0.25f
                    val macroX = (lum[y * sz + xR2] - lum[y * sz + xL2]) * 0.5f
                    val macroY = (lum[yD2 * sz + x] - lum[yU2 * sz + x]) * 0.5f
                    val dX = (fineX * 0.68f + macroX * 0.42f) * str
                    val dY = (fineY * 0.68f + macroY * 0.42f) * str
                    val invLen = 1f / sqrt(dX * dX + dY * dY + 1f)
                    val nx = (-dX * invLen).coerceIn(-0.98f, 0.98f)
                    val ny = (-dY * invLen).coerceIn(-0.98f, 0.98f)
                    val h = lum[y * sz + x]
                    val rVal = (spec.baseRough + (0.5f - h) * spec.roughVar).coerceIn(0.18f, 0.96f)
                    pbrBytes[pi++] = (rVal * 255f).roundToInt().coerceIn(0, 255).toByte()
                    pbrBytes[pi++] = (spec.baseMetal * 255f).roundToInt().coerceIn(0, 255).toByte()
                    pbrBytes[pi++] = ((nx * 0.5f + 0.5f) * 255f).roundToInt().coerceIn(0, 255).toByte()
                    pbrBytes[pi++] = ((ny * 0.5f + 0.5f) * 255f).roundToInt().coerceIn(0, 255).toByte()
                }
            }
            photoAlbedoCache[layer] = albedoBytes
            photoPbrCache[layer] = pbrBytes
        } catch (_: Throwable) {
            // Gracefully fall back to procedural layer if resource decode fails
        }
    }

    private fun cubicWeight(t: Float, out: FloatArray) {
        val t2 = t * t
        val t3 = t2 * t
        // Sharp Catmull-Rom spline preserving rivets, mail rings, threads & wood bevels without bilinear blur
        out[0] = -0.5f * t + t2 - 0.5f * t3
        out[1] = 1.0f - 2.5f * t2 + 1.5f * t3
        out[2] = 0.5f * t + 2.0f * t2 - 1.5f * t3
        out[3] = -0.5f * t2 + 0.5f * t3
    }

    private fun bilinearUpscaleRgba(src: ByteArray, srcSize: Int, dstSize: Int, dst: ByteBuffer) {
        dst.clear()
        val horizLen = srcSize * dstSize * 4
        val horiz = upscaleHorizScratch?.takeIf { it.size >= horizLen } ?: FloatArray(horizLen).also {
            upscaleHorizScratch = it
        }
        val scale = srcSize.toFloat() / dstSize
        val wTmp = FloatArray(4)

        // Precompute horizontal indices and sharp Catmull-Rom weights once per output column
        val xIdx = IntArray(dstSize * 4)
        val xWt = FloatArray(dstSize * 4)
        for (x in 0 until dstSize) {
            val fx = (x + 0.5f) * scale - 0.5f
            val x0 = floor(fx).toInt()
            cubicWeight(fx - x0, wTmp)
            val b = x * 4
            for (k in 0 until 4) {
                xIdx[b + k] = ((((x0 + k - 1) % srcSize) + srcSize) % srcSize) * 4
                xWt[b + k] = wTmp[k]
            }
        }

        // Pass 1: Horizontal separable Catmull-Rom (srcSize rows x dstSize cols)
        val srcRowStride = srcSize * 4
        val dstRowStride = dstSize * 4
        for (sy in 0 until srcSize) {
            val sRow = sy * srcRowStride
            val hRow = sy * dstRowStride
            for (x in 0 until dstSize) {
                val b = x * 4
                val i0 = sRow + xIdx[b];     val w0 = xWt[b]
                val i1 = sRow + xIdx[b + 1]; val w1 = xWt[b + 1]
                val i2 = sRow + xIdx[b + 2]; val w2 = xWt[b + 2]
                val i3 = sRow + xIdx[b + 3]; val w3 = xWt[b + 3]
                val o = hRow + b
                horiz[o]     = (src[i0].toInt() and 0xFF) * w0 + (src[i1].toInt() and 0xFF) * w1 + (src[i2].toInt() and 0xFF) * w2 + (src[i3].toInt() and 0xFF) * w3
                horiz[o + 1] = (src[i0 + 1].toInt() and 0xFF) * w0 + (src[i1 + 1].toInt() and 0xFF) * w1 + (src[i2 + 1].toInt() and 0xFF) * w2 + (src[i3 + 1].toInt() and 0xFF) * w3
                horiz[o + 2] = (src[i0 + 2].toInt() and 0xFF) * w0 + (src[i1 + 2].toInt() and 0xFF) * w1 + (src[i2 + 2].toInt() and 0xFF) * w2 + (src[i3 + 2].toInt() and 0xFF) * w3
                horiz[o + 3] = (src[i0 + 3].toInt() and 0xFF) * w0 + (src[i1 + 3].toInt() and 0xFF) * w1 + (src[i2 + 3].toInt() and 0xFF) * w2 + (src[i3 + 3].toInt() and 0xFF) * w3
            }
        }

        // Pass 2: Vertical separable Catmull-Rom (dstSize rows x dstSize cols)
        for (y in 0 until dstSize) {
            val fy = (y + 0.5f) * scale - 0.5f
            val y0 = floor(fy).toInt()
            cubicWeight(fy - y0, wTmp)
            val r0 = ((((y0 - 1) % srcSize) + srcSize) % srcSize) * dstRowStride
            val r1 = (((y0 % srcSize) + srcSize) % srcSize) * dstRowStride
            val r2 = ((((y0 + 1) % srcSize) + srcSize) % srcSize) * dstRowStride
            val r3 = ((((y0 + 2) % srcSize) + srcSize) % srcSize) * dstRowStride
            val wy0 = wTmp[0]; val wy1 = wTmp[1]; val wy2 = wTmp[2]; val wy3 = wTmp[3]
            var col = 0
            while (col < dstRowStride) {
                val vr = horiz[r0 + col] * wy0 + horiz[r1 + col] * wy1 + horiz[r2 + col] * wy2 + horiz[r3 + col] * wy3
                val vg = horiz[r0 + col + 1] * wy0 + horiz[r1 + col + 1] * wy1 + horiz[r2 + col + 1] * wy2 + horiz[r3 + col + 1] * wy3
                val vb = horiz[r0 + col + 2] * wy0 + horiz[r1 + col + 2] * wy1 + horiz[r2 + col + 2] * wy2 + horiz[r3 + col + 2] * wy3
                val va = horiz[r0 + col + 3] * wy0 + horiz[r1 + col + 3] * wy1 + horiz[r2 + col + 3] * wy2 + horiz[r3 + col + 3] * wy3
                dst.put(vr.roundToInt().coerceIn(0, 255).toByte())
                dst.put(vg.roundToInt().coerceIn(0, 255).toByte())
                dst.put(vb.roundToInt().coerceIn(0, 255).toByte())
                dst.put(va.roundToInt().coerceIn(0, 255).toByte())
                col += 4
            }
        }
        dst.position(0)
    }

    private fun uploadAlbedoRange(startLayer: Int, endLayerExclusive: Int) {
        val layers = getOrBuildLayers(null)
        val buf = obtainUploadBuf(gpuTexSize * gpuTexSize * 4)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, textureArrayId)
        for (layer in startLayer until endLayerExclusive) {
            val spec = photoSpecForLayer(layer)
            if (spec != null && context != null) {
                ensurePhotoLayerDecoded(layer, spec)
            }
            val photoBytes = photoAlbedoCache[layer]
            if (photoBytes != null) {
                buf.clear()
                buf.put(photoBytes)
                buf.position(0)
            } else if (gpuTexSize != TEX_SIZE) {
                bilinearUpscaleRgba(layers[layer], TEX_SIZE, gpuTexSize, buf)
            } else {
                buf.clear()
                buf.put(layers[layer])
                buf.position(0)
            }
            GLES30.glTexSubImage3D(
                GLES30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, layer,
                gpuTexSize, gpuTexSize, 1,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf
            )
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, 0)
    }

    private fun uploadPbrRange(startLayer: Int, endLayerExclusive: Int) {
        val pbrLayers = getOrBuildPbrParamLayers(null)
        val pbrBuf = obtainUploadBuf(gpuTexSize * gpuTexSize * 4)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, pbrParamArrayId)
        for (layer in startLayer until endLayerExclusive) {
            val photoPbr = photoPbrCache[layer]
            if (photoPbr != null) {
                pbrBuf.clear()
                pbrBuf.put(photoPbr)
                pbrBuf.position(0)
            } else if (gpuTexSize != PBR_PARAM_SIZE) {
                bilinearUpscaleRgba(pbrLayers[layer], PBR_PARAM_SIZE, gpuTexSize, pbrBuf)
            } else {
                pbrBuf.clear()
                pbrBuf.put(pbrLayers[layer])
                pbrBuf.position(0)
            }
            GLES30.glTexSubImage3D(
                GLES30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, layer,
                gpuTexSize, gpuTexSize, 1,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pbrBuf
            )
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, 0)
        if (endLayerExclusive >= LAYER_COUNT) {
            sharedUploadBuf = null
        }
    }

    private class PhotoLayerSpec(
        val resId: Int,
        val baseRough: Float,
        val baseMetal: Float,
        val normalStrength: Float,
        val roughVar: Float
    )

    fun release() {
        if (released) return
        released = true
        photoAlbedoCache.clear()
        photoPbrCache.clear()
        sharedUploadBuf = null
        upscaleHorizScratch = null
        if (isSameValidGlContext(ownerContext)) {
            if (textureArrayId != 0 && GLES30.glIsTexture(textureArrayId)) {
                GLES30.glDeleteTextures(1, intArrayOf(textureArrayId), 0)
            }
            if (pbrParamArrayId != 0 && GLES30.glIsTexture(pbrParamArrayId)) {
                GLES30.glDeleteTextures(1, intArrayOf(pbrParamArrayId), 0)
            }
        }
    }
}

private const val GL_TEXTURE_MAX_ANISOTROPY_EXT = 0x84FE
private const val GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT = 0x84FF
