package com.example.ui.render3d

import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLContext
import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/**
 * Pure procedural stylized low-poly material bank (zero external bitmap or asset dependencies).
 * Provides crisp, harmonious albedo & PBR response layers (matte wool/grass/stone, satin leather/coat,
 * glossy steel/iron/gold) with neutral tangent normals so flat-shaded faceted polygon planes read cleanly.
 */
class PbrMaterialBank(
    @Suppress("UNUSED_PARAMETER") private val context: Context? = null,
    deferredUpload: Boolean = false
) {

    companion object {
        const val TEX_SIZE = 128
        const val PBR_PARAM_SIZE = 128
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
            Thread(r, "ironcrown-lowpoly-mat-prep").apply { isDaemon = true }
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
                    10 -> fillFoliageCluster(buf, 104, 166, 72)                   // MAT_FOLIAGE_CARD (layered sunlit oak leaves)
                    11 -> fillSolidStylized(buf, 236, 198, 168, variance = 4)     // MAT_SKIN
                    12 -> fillGrassBladeAlpha(buf)                                // MAT_GRASS_BLADE
                    13 -> fillSmokePuffAlpha(buf)                                 // MAT_SMOKE
                    14 -> fillFoliageCluster(buf, 54, 124, 86)                    // MAT_PINE_FOLIAGE (alpine blue-spruce clusters)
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
                    0 -> Triple(0.86f, 0.0f, 0.8f)      // MAT_GRASS
                    1 -> Triple(0.88f, 0.0f, 1.3f)      // MAT_DIRT_ROAD
                    2 -> Triple(0.80f, 0.0f, 2.2f)      // MAT_STONE (ashlar bevels)
                    3 -> Triple(0.22f, 0.90f, 0.9f)     // MAT_STEEL (forged sheen)
                    4 -> Triple(0.70f, 0.0f, 1.9f)      // MAT_WOOD_LEATHER (oak plank seams)
                    5 -> Triple(0.84f, 0.0f, 1.6f)      // MAT_ROCK_SAND (limestone strata)
                    6 -> Triple(0.46f, 0.0f, 0.7f)      // MAT_SNOW (soft wind ripples)
                    7 -> Triple(0.34f, 0.0f, 0.8f)      // MAT_HORSEHAIR (healthy combed satin)
                    8 -> Triple(0.30f, 0.80f, 2.1f)     // MAT_CHAINMAIL (interlocking rings)
                    9 -> Triple(0.82f, 0.0f, 0.9f)      // MAT_CLOTH (woven linen)
                    10, 14 -> Triple(0.72f, 0.0f, 0.0f) // Foliage (clean sunlit planes)
                    11 -> Triple(0.55f, 0.0f, 0.0f)     // MAT_SKIN
                    12 -> Triple(0.70f, 0.0f, 0.0f)     // MAT_GRASS_BLADE
                    13 -> Triple(0.96f, 0.0f, 0.0f)     // MAT_SMOKE
                    15 -> Triple(0.32f, 0.68f, 2.2f)    // MAT_LAMELLAR (overlapping plates)
                    16 -> Triple(0.80f, 0.0f, 1.8f)     // MAT_GAMBESON (quilted diamonds)
                    17 -> Triple(0.44f, 0.0f, 1.0f)     // MAT_LEATHER (subtle hide grain)
                    18 -> Triple(0.30f, 0.84f, 1.0f)    // MAT_DARK_IRON
                    19 -> Triple(0.20f, 0.94f, 0.8f)    // MAT_GOLD
                    20, 21, 22, 23 -> Triple(0.82f, 0.0f, 0.9f)
                    24 -> Triple(0.36f, 0.0f, 0.7f)     // MAT_HORSE_NEUTRAL
                    25 -> Triple(0.68f, 0.0f, 2.4f)     // MAT_ROOF_SHINGLE (overlapping tiles)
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
                        val roughVar = (0.5f - h) * (if (layer == 2 || layer == 4 || layer == 25) 0.18f else 0.08f)
                        val rVal = (baseRough + roughVar).coerceIn(0.14f, 0.96f)
                        val mVal = (baseMetal - (if (layer == 8 || layer == 15) (0.5f - h).coerceAtLeast(0f) * 0.25f else 0f)).coerceIn(0f, 0.96f)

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
            return when (layer) {
                2 -> { // Ashlar stone blocks with recessed mortar bevels
                    val rowH = 32
                    val brickW = 64
                    val row = y / rowH
                    val offset = if ((row and 1) == 1) brickW / 2 else 0
                    val inRow = y % rowH
                    val bx = (x + offset) % brickW
                    val edgeY = min(inRow, rowH - 1 - inRow)
                    val edgeX = min(bx, brickW - 1 - bx)
                    val bevel = (min(edgeX, edgeY).toFloat() / 4f).coerceIn(0f, 1f)
                    val pebble = (hash01(x / 4, y / 4, 57) - 0.5f) * 0.12f
                    (0.18f + bevel * 0.72f + pebble).coerceIn(0f, 1f)
                }
                4 -> { // Oak wood planks with recessed seams & flowing grain
                    val plankH = 32
                    val inP = y % plankH
                    val edge = (min(inP, plankH - 1 - inP).toFloat() / 3f).coerceIn(0f, 1f)
                    val grain = sin(y * 0.36f + sin(x * 0.08f) * 1.6f) * 0.12f
                    (0.22f + edge * 0.62f + grain).coerceIn(0f, 1f)
                }
                5 -> { // Stratified limestone rock layers
                    val strata = sin(y * 0.15f + sin(x * 0.07f) * 1.5f) * 0.22f
                    val chip = (hash01(x / 4, y / 4, 81) - 0.5f) * 0.20f
                    (0.52f + strata + chip).coerceIn(0f, 1f)
                }
                6 -> { // Soft snow wind ripples
                    (0.5f + sin(x * 0.098f + sin(y * 0.049f) * 1.4f) * 0.18f).coerceIn(0f, 1f)
                }
                8 -> { // Interlocking chainmail rings
                    val cell = 12
                    val cx = (x % cell) - cell * 0.5f
                    val cy = (y % cell) - cell * 0.5f
                    val d = abs(sqrt(cx * cx + cy * cy) - 3.6f)
                    (1f - (d / 2.6f)).coerceIn(0f, 1f)
                }
                15 -> { // Overlapping lamellar armor plates
                    val rowH = 22
                    val colW = 14
                    val inR = y % rowH
                    val inC = x % colW
                    val seam = if (inR <= 1 || inC <= 1) 0.12f else 0.78f
                    val curve = sin((inR.toFloat() / rowH) * PI.toFloat()) * 0.20f
                    (seam + curve).coerceIn(0f, 1f)
                }
                16 -> { // Quilted gambeson diamond padding
                    val a = abs(((x + y) % 24) - 12) / 12f
                    val b = abs(((x - y + size * 4) % 24) - 12) / 12f
                    (0.18f + min(a, b) * 0.78f).coerceIn(0f, 1f)
                }
                25 -> { // Overlapping terracotta roof shingles
                    val rowH = 24
                    val tileW = 28
                    val row = y / rowH
                    val offset = if ((row and 1) == 1) tileW / 2 else 0
                    val inR = y % rowH
                    val inC = (x + offset) % tileW
                    val drop = (inR.toFloat() / rowH) * 0.68f
                    val sideBevel = (min(inC, tileW - 1 - inC).toFloat() / 2.5f).coerceIn(0f, 1f)
                    (0.16f + drop * sideBevel).coerceIn(0f, 1f)
                }
                3, 18, 19, 7, 24 -> { // Fine brushed metal / combed hair grain
                    val streak = sin(y * 0.65f + hash01(x / 8, y / 2, layer * 13) * 1.4f) * 0.12f
                    (0.50f + streak).coerceIn(0f, 1f)
                }
                9, 20, 21, 22, 23 -> { // Crisp woven wool/linen
                    val w = if (((x / 2 + y / 2) and 1) == 0) 0.60f else 0.40f
                    w
                }
                1 -> { // Soil pebbles
                    val coarse = hash01(x / 8, y / 8, 29) * 0.55f
                    val fine = hash01(x / 4, y / 4, 41) * 0.35f
                    (coarse + fine).coerceIn(0f, 1f)
                }
                17 -> { // Subtle pebbled leather
                    (0.35f + hash01(x / 4, y / 4, 67) * 0.45f).coerceIn(0f, 1f)
                }
                else -> { // Soft organic turf variance
                    (0.45f + sin(x * 0.14f) * cos(y * 0.14f) * 0.18f + (hash01(x / 4, y / 4, 17) - 0.5f) * 0.16f).coerceIn(0f, 1f)
                }
            }
        }

        private fun hash01(x: Int, y: Int, seed: Int): Float {
            var n = x * 374761393 + y * 668265263 + seed * 1442695041
            n = (n xor (n ushr 13)) * 1274126177
            return ((n xor (n ushr 16)) and 0xFFFF) / 65535f
        }

        private fun putPx(buf: ByteBuffer, r: Int, g: Int, b: Int, a: Int = 255) {
            buf.put(r.coerceIn(0, 255).toByte())
            buf.put(g.coerceIn(0, 255).toByte())
            buf.put(b.coerceIn(0, 255).toByte())
            buf.put(a.coerceIn(0, 255).toByte())
        }

        private fun fillSolidStylized(buf: ByteBuffer, r: Int, g: Int, b: Int, variance: Int) {
            for (y in 0 until TEX_SIZE) {
                for (x in 0 until TEX_SIZE) {
                    val v = ((hash01(x / 6, y / 6, r * 3 + g) - 0.5f) * variance).roundToInt()
                    putPx(buf, r + v, g + v, b + v)
                }
            }
        }

        private fun fillBrushedMetal(buf: ByteBuffer, r: Int, g: Int, b: Int, streakAmp: Int) {
            for (y in 0 until TEX_SIZE) {
                for (x in 0 until TEX_SIZE) {
                    val streak = (sin(y * 0.42f + hash01(x / 10, y / 2, r + b) * 1.6f) * streakAmp).roundToInt()
                    val mottle = ((hash01(x / 8, y / 8, g * 5 + r) - 0.5f) * 6f).roundToInt()
                    val d = streak + mottle
                    putPx(buf, r + d, g + d, b + d)
                }
            }
        }

        private fun fillStratifiedRock(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            for (y in 0 until TEX_SIZE) {
                for (x in 0 until TEX_SIZE) {
                    val strata = (sin(y * 0.14f + sin(x * 0.06f) * 1.6f) * 11f).roundToInt()
                    val block = ((hash01(x / 6, y / 6, 83) - 0.5f) * 12f).roundToInt()
                    val speck = if (hash01(x / 3, y / 3, 91) > 0.90f) 10 else 0
                    val d = strata + block + speck
                    putPx(buf, r + d, g + d, b + (d * 0.92f).roundToInt())
                }
            }
        }

        private fun fillSnowDrifts(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            for (y in 0 until TEX_SIZE) {
                for (x in 0 until TEX_SIZE) {
                    val ripple = (sin(x * 0.098f + sin(y * 0.049f) * 1.4f) * 6f).roundToInt()
                    val sparkle = if (hash01(x / 2, y / 2, 113) > 0.965f) 8 else 0
                    val d = ripple + sparkle
                    putPx(buf, r + d - 1, g + d, b + d + 2)
                }
            }
        }

        private fun fillFoliageCluster(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            for (y in 0 until TEX_SIZE) {
                for (x in 0 until TEX_SIZE) {
                    val cluster = sin(x * 0.15f) * cos(y * 0.15f) * 10f
                    val leaf = (hash01(x / 6, y / 6, r + g) - 0.5f) * 18f
                    val d = (cluster + leaf).roundToInt()
                    putPx(buf, r + (d * 0.75f).roundToInt(), g + d, b + (d * 0.55f).roundToInt())
                }
            }
        }

        private fun fillLeatherGrain(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            for (y in 0 until TEX_SIZE) {
                for (x in 0 until TEX_SIZE) {
                    val pore = ((hash01(x / 4, y / 4, 67) - 0.5f) * 10f).roundToInt()
                    val crease = if (((y + (x / 16)) % 32) == 0) -6 else 0
                    val d = pore + crease
                    putPx(buf, r + d, g + (d * 0.85f).roundToInt(), b + (d * 0.70f).roundToInt())
                }
            }
        }

        private fun fillMeadowGrass(buf: ByteBuffer) {
            // Soft clean sunlit base so vertex colors paint vivid emerald/olive/steppe biomes
            for (y in 0 until TEX_SIZE) {
                for (x in 0 until TEX_SIZE) {
                    val patch = sin(x * 0.11f) * cos(y * 0.11f) * 8f
                    val blade = (hash01(x / 4, y / 4, 17) - 0.5f) * 12f
                    val tip = if (hash01(x / 2, y / 2, 23) > 0.86f) 8f else 0f
                    val d = (patch + blade + tip).roundToInt()
                    putPx(buf, 230 + d, 238 + d, 222 + d)
                }
            }
        }

        private fun fillWarmSoil(buf: ByteBuffer) {
            for (y in 0 until TEX_SIZE) {
                for (x in 0 until TEX_SIZE) {
                    val dither = (hash01(x / 6, y / 6, 29) - 0.5f) * 18f
                    val pebble = if (hash01(x / 3, y / 3, 41) > 0.87f) 16f else if (hash01(x / 3, y / 3, 43) < 0.08f) -14f else 0f
                    val d = (dither + pebble).roundToInt()
                    putPx(buf, 198 + d, 166 + (d * 0.85f).roundToInt(), 126 + (d * 0.72f).roundToInt())
                }
            }
        }

        private fun fillAshlarStone(buf: ByteBuffer) {
            val rowH = 32
            val brickW = 64
            for (y in 0 until TEX_SIZE) {
                val row = y / rowH
                val offset = if ((row and 1) == 1) brickW / 2 else 0
                val inRow = y % rowH
                for (x in 0 until TEX_SIZE) {
                    val bx = (x + offset) % brickW
                    val mortar = inRow <= 2 || bx <= 2
                    val bevelLight = inRow in 3..5 || bx in 3..5
                    val bevelDark = inRow >= rowH - 2 || bx >= brickW - 2
                    val brickSeed = (x + offset) / brickW + row * 7
                    val shade = ((hash01(brickSeed, row, 53) - 0.5f) * 24f).roundToInt()
                    val grit = ((hash01(x / 4, y / 4, 59) - 0.5f) * 8f).roundToInt()
                    if (mortar) {
                        putPx(buf, 152 + grit, 146 + grit, 134 + grit)
                    } else {
                        val bv = (if (bevelLight) 10 else 0) + (if (bevelDark) -10 else 0)
                        putPx(buf, 214 + shade + grit + bv, 206 + shade + grit + bv, 192 + shade + grit + bv)
                    }
                }
            }
        }

        private fun fillWoodPlanks(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            for (y in 0 until TEX_SIZE) {
                val plank = y / 32
                val seam = (y % 32) <= 1
                val plankVar = ((hash01(plank, 3, 71) - 0.5f) * 20f).roundToInt()
                val nailX = ((plank * 37 + 19) % TEX_SIZE)
                for (x in 0 until TEX_SIZE) {
                    val grain = (sin(y * 0.36f + sin(x * 0.08f) * 1.6f) * 9f).roundToInt()
                    val isNail = ((y % 32) in 7..9 || (y % 32) in 22..24) && abs(x - nailX) <= 1
                    if (seam) {
                        putPx(buf, r - 38, g - 32, b - 24)
                    } else if (isNail) {
                        putPx(buf, 68, 70, 76)
                    } else {
                        putPx(buf, r + plankVar + grain, g + plankVar + grain, b + plankVar + grain)
                    }
                }
            }
        }

        private fun fillMailDiamond(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            val cell = 12
            for (y in 0 until TEX_SIZE) {
                val cy = (y % cell) - cell * 0.5f
                for (x in 0 until TEX_SIZE) {
                    val cx = (x % cell) - cell * 0.5f
                    val d = abs(sqrt(cx * cx + cy * cy) - 3.6f)
                    val delta = when {
                        d < 1.1f -> 22
                        d < 2.1f -> 4
                        else -> -28
                    }
                    putPx(buf, r + delta, g + delta, b + delta)
                }
            }
        }

        private fun fillLamellarBands(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            val rowH = 22
            val colW = 14
            for (y in 0 until TEX_SIZE) {
                val row = y % rowH
                for (x in 0 until TEX_SIZE) {
                    val col = x % colW
                    val seam = row <= 1 || col <= 1
                    val highlight = when {
                        row in 4..8 -> 18
                        row > 17 -> -14
                        else -> 0
                    }
                    val lacing = row == 11 && col in 5..8
                    if (seam) putPx(buf, r - 48, g - 50, b - 50)
                    else if (lacing) putPx(buf, 128, 76, 48)
                    else putPx(buf, r + highlight, g + highlight, b + highlight)
                }
            }
        }

        private fun fillQuiltedGambeson(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            for (y in 0 until TEX_SIZE) {
                for (x in 0 until TEX_SIZE) {
                    val stitch = ((x + y) % 24 <= 1) || ((x - y + TEX_SIZE * 4) % 24 <= 1)
                    val a = abs(((x + y) % 24) - 12) / 12f
                    val bb = abs(((x - y + TEX_SIZE * 4) % 24) - 12) / 12f
                    val puff = (min(a, bb) * 14f).roundToInt()
                    val d = if (stitch) -28 else puff
                    putPx(buf, r + d, g + d, b + d)
                }
            }
        }

        private fun fillSubtleFabric(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            for (y in 0 until TEX_SIZE) {
                for (x in 0 until TEX_SIZE) {
                    val weave = if (((x / 2 + y / 2) and 1) == 0) 6 else -5
                    val thread = (sin(x * 0.45f) + sin(y * 0.45f)) * 2.5f
                    val d = weave + thread.roundToInt()
                    putPx(buf, r + d, g + d, b + d)
                }
            }
        }

        private fun fillRoofShingles(buf: ByteBuffer, r: Int, g: Int, b: Int) {
            val rowH = 24
            val tileW = 28
            for (y in 0 until TEX_SIZE) {
                val row = y / rowH
                val offset = if ((row and 1) == 1) tileW / 2 else 0
                val inRow = y % rowH
                for (x in 0 until TEX_SIZE) {
                    val tile = (x + offset) / tileW
                    val inTile = (x + offset) % tileW
                    val edge = inRow <= 1 || inTile <= 1
                    val grad = ((inRow.toFloat() / rowH - 0.5f) * 20f).roundToInt()
                    val tint = ((hash01(tile, row, 97) - 0.5f) * 26f).roundToInt()
                    if (edge) putPx(buf, r - 42, g - 30, b - 22)
                    else putPx(buf, r + tint + grad, g + ((tint + grad) * 0.7f).roundToInt(), b + ((tint + grad) * 0.5f).roundToInt())
                }
            }
        }

        private fun fillGrassBladeAlpha(buf: ByteBuffer) {
            val centers = floatArrayOf(0.14f, 0.30f, 0.44f, 0.56f, 0.70f, 0.86f)
            val heights = floatArrayOf(0.66f, 0.88f, 0.96f, 0.90f, 0.82f, 0.62f)
            val lean = floatArrayOf(-0.09f, -0.04f, -0.01f, 0.02f, 0.05f, 0.10f)
            for (y in 0 until TEX_SIZE) {
                val v = 1f - (y.toFloat() / (TEX_SIZE - 1)) // 0 bottom, 1 top
                for (x in 0 until TEX_SIZE) {
                    val u = x.toFloat() / (TEX_SIZE - 1)
                    var cov = 0f
                    var shade = 1f
                    for (i in centers.indices) {
                        val h = heights[i]
                        if (v > h) continue
                        val t = v / h
                        val cx = centers[i] + lean[i] * t * t
                        val halfW = (1f - t) * 0.048f + 0.006f
                        if (abs(u - cx) <= halfW) {
                            cov = 1f
                            shade = 0.82f + (i % 3) * 0.09f
                        }
                    }
                    // Darker lush emerald roots fading up to warm sunlit sage-gold tips
                    val gVal = ((96f + v * 108f) * shade).roundToInt()
                    val rVal = ((62f + v * 84f) * shade).roundToInt()
                    val bVal = ((42f + v * 36f) * shade).roundToInt()
                    putPx(buf, rVal, gVal, bVal, if (cov > 0.5f) 255 else 0)
                }
            }
        }

        private fun fillSmokePuffAlpha(buf: ByteBuffer) {
            val half = (TEX_SIZE - 1) * 0.5f
            for (y in 0 until TEX_SIZE) {
                val dy = (y - half) / half
                for (x in 0 until TEX_SIZE) {
                    val dx = (x - half) / half
                    val dist = sqrt(dx * dx + dy * dy)
                    val wisp = (hash01(x / 6, y / 6, 131) - 0.5f) * 0.14f
                    val a = ((1f - dist + wisp) / 0.86f).coerceIn(0f, 1f)
                    val soft = a * a * (3f - 2f * a)
                    putPx(buf, 242, 240, 232, (soft * 224f).roundToInt())
                }
            }
        }
    }

    val textureArrayId: Int
    val pbrParamArrayId: Int
    private val ownerContext: EGLContext = EGL14.eglGetCurrentContext()
    private var released = false
    private var uploadStage = 0

    val isAlbedoReady: Boolean get() = uploadStage >= 6
    val isFullyUploaded: Boolean get() = uploadStage >= 12
    private var sharedUploadBuf: ByteBuffer? = null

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

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, textureArrayId)
        GLES30.glTexImage3D(
            GLES30.GL_TEXTURE_2D_ARRAY, 0, GLES30.GL_RGBA8,
            TEX_SIZE, TEX_SIZE, LAYER_COUNT, 0,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, pbrParamArrayId)
        GLES30.glTexImage3D(
            GLES30.GL_TEXTURE_2D_ARRAY, 0, GLES30.GL_RGBA8,
            PBR_PARAM_SIZE, PBR_PARAM_SIZE, LAYER_COUNT, 0,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, 0)

        if (!deferredUpload) {
            prewarm(null)
            while (!uploadNextStage()) {
                // Synchronous completion
            }
        }
    }

    fun uploadNextStage(): Boolean {
        if (released) return true
        when (uploadStage) {
            0 -> { uploadAlbedoRange(0, 6); uploadStage = 1 }
            1 -> { uploadAlbedoRange(6, 12); uploadStage = 2 }
            2 -> { uploadAlbedoRange(12, 18); uploadStage = 3 }
            3 -> { uploadAlbedoRange(18, 22); uploadStage = 4 }
            4 -> { uploadAlbedoRange(22, LAYER_COUNT); uploadStage = 5 }
            5 -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, textureArrayId)
                GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D_ARRAY)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, 0)
                uploadStage = 6
            }
            6 -> { uploadPbrRange(0, 6); uploadStage = 7 }
            7 -> { uploadPbrRange(6, 12); uploadStage = 8 }
            8 -> { uploadPbrRange(12, 18); uploadStage = 9 }
            9 -> { uploadPbrRange(18, 22); uploadStage = 10 }
            10 -> { uploadPbrRange(22, LAYER_COUNT); uploadStage = 11 }
            11 -> {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, pbrParamArrayId)
                GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D_ARRAY)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, 0)
                uploadStage = 12
            }
        }
        return uploadStage >= 12
    }

    private fun uploadAlbedoRange(startLayer: Int, endLayerExclusive: Int) {
        val layers = getOrBuildLayers(null)
        val buf = obtainUploadBuf(TEX_SIZE * TEX_SIZE * 4)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, textureArrayId)
        for (layer in startLayer until endLayerExclusive) {
            buf.clear()
            buf.put(layers[layer])
            buf.position(0)
            GLES30.glTexSubImage3D(
                GLES30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, layer,
                TEX_SIZE, TEX_SIZE, 1,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf
            )
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, 0)
    }

    private fun uploadPbrRange(startLayer: Int, endLayerExclusive: Int) {
        val pbrLayers = getOrBuildPbrParamLayers(null)
        val pbrBuf = obtainUploadBuf(PBR_PARAM_SIZE * PBR_PARAM_SIZE * 4)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, pbrParamArrayId)
        for (layer in startLayer until endLayerExclusive) {
            pbrBuf.clear()
            pbrBuf.put(pbrLayers[layer])
            pbrBuf.position(0)
            GLES30.glTexSubImage3D(
                GLES30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, layer,
                PBR_PARAM_SIZE, PBR_PARAM_SIZE, 1,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pbrBuf
            )
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, 0)
        if (endLayerExclusive >= LAYER_COUNT) {
            sharedUploadBuf = null
        }
    }

    fun release() {
        if (released) return
        released = true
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
