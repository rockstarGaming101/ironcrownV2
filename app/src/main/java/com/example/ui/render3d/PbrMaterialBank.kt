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

class PbrMaterialBank(context: Context? = null) {

    companion object {
        const val TEX_SIZE = 512
        const val LAYER_COUNT = 18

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

        private val cacheLock = Any()

        @Volatile
        private var cachedLayers: Array<ByteArray>? = null

        fun prewarm(context: Context?) {
            getOrBuildLayers(context?.applicationContext ?: context)
        }

        fun getOrBuildLayers(context: Context?): Array<ByteArray> {
            cachedLayers?.let { return it }
            synchronized(cacheLock) {
                cachedLayers?.let { return it }
                val built = buildAllLayers(context)
                cachedLayers = built
                return built
            }
        }

        private fun buildAllLayers(context: Context?): Array<ByteArray> {
            val byteSize = TEX_SIZE * TEX_SIZE * 4
            val grassBase = decodeMeadowGrass(context, R.drawable.img_tex_grass_1797066821433)
            val stoneBase = decodeResourceSquare(context, R.drawable.img_tex_stone_wall_1797066819445)
            val steelBase = decodeBrightNeutralSteel(context, R.drawable.img_tex_dark_steel_1797066820867)

            return Array(LAYER_COUNT) { layer ->
                val out = ByteArray(byteSize)
                val buf = ByteBuffer.wrap(out)
                when (layer) {
                    0 -> writeRgbaPixels(buf, grassBase)
                    1 -> generateMedievalSoil(buf)
                    2 -> writeRgbaPixels(buf, stoneBase)
                    3 -> writeRgbaPixels(buf, steelBase)
                    4 -> generateWoodLeather(buf)
                    5 -> generateRockSand(buf, stoneBase)
                    6 -> generateSnow(buf)
                    7 -> generateHorseCoat(buf)
                    8 -> generateChainmail(buf)
                    9 -> generateWoolTwill(buf)
                    10 -> generateOakFoliage(buf)
                    11 -> generateSkinTone(buf)
                    12 -> generateGrassBlades(buf)
                    13 -> generateSmokePlume(buf)
                    14 -> generatePineFoliage(buf)
                    15 -> generateLamellarArmor(buf)
                    16 -> generateQuiltedGambeson(buf)
                    17 -> generateLeather(buf)
                }
                out
            }
        }

        private fun decodeResourceSquare(context: Context?, resId: Int): IntArray {
            val pixels = IntArray(TEX_SIZE * TEX_SIZE)
            if (context == null) {
                pixels.fill(0xFF7D8B64.toInt())
                return pixels
            }
            val opts = BitmapFactory.Options().apply { inScaled = false }
            val raw = BitmapFactory.decodeResource(context.resources, resId, opts) ?: return pixels
            val scaled = Bitmap.createScaledBitmap(raw, TEX_SIZE, TEX_SIZE, true)
            scaled.getPixels(pixels, 0, TEX_SIZE, 0, 0, TEX_SIZE, TEX_SIZE)
            if (scaled !== raw) scaled.recycle()
            raw.recycle()
            return pixels
        }

        private fun decodeMeadowGrass(context: Context?, resId: Int): IntArray {
            val src = decodeResourceSquare(context, resId)
            val out = IntArray(TEX_SIZE * TEX_SIZE)
            val half = TEX_SIZE / 2
            for (y in 0 until TEX_SIZE) {
                val wy = abs((y.toFloat() / TEX_SIZE) * 2f - 1f)
                val rowOff = y * TEX_SIZE
                val rowOffHalf = ((y + half) % TEX_SIZE) * TEX_SIZE
                for (x in 0 until TEX_SIZE) {
                    val wx = abs((x.toFloat() / TEX_SIZE) * 2f - 1f)
                    val edge = ((max(wx, wy) - 0.58f) / 0.42f).coerceIn(0f, 1f)
                    val pA = src[rowOff + x]
                    val pB = src[rowOffHalf + ((x + half) % TEX_SIZE)]
                    val blended = lerpArgb(pA, pB, edge * 0.5f)
                    val r = ((blended ushr 16) and 0xFF)
                    val g = ((blended ushr 8) and 0xFF)
                    val b = (blended and 0xFF)
                    val nr = (r * 1.05f + 16f).roundToInt().coerceIn(28, 226)
                    val ng = (g * 1.08f + 18f).roundToInt().coerceIn(36, 232)
                    val nb = (b * 0.98f + 12f).roundToInt().coerceIn(22, 200)
                    out[rowOff + x] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
                }
            }
            return out
        }

        private fun decodeBrightNeutralSteel(context: Context?, resId: Int): IntArray {
            val rawPx = decodeResourceSquare(context, resId)
            for (y in 0 until TEX_SIZE) {
                val rowOff = y * TEX_SIZE
                val cosY = cos(y * 0.06f)
                val cosY85 = cos(y * 0.085f)
                for (x in 0 until TEX_SIZE) {
                    val i = rowOff + x
                    val p = rawPx[i]
                    val r = (p ushr 16) and 0xFF
                    val g = (p ushr 8) and 0xFF
                    val b = p and 0xFF
                    val lum = (r * 0.299f + g * 0.587f + b * 0.114f) / 255f
                    val brushed = sin(x * 0.36f + y * 0.05f) * 8f + (hash(x / 4, y, 33) - 0.5f) * 18f
                    val hammerDimple = sin(x * 0.085f + cosY) * cosY85 * 14f
                    val pitNoise = (hash(x / 7, y / 7, 43) - 0.5f) * 14f
                    val forged = (92f + lum * 102f + brushed + hammerDimple + pitNoise).roundToInt().coerceIn(68, 212)
                    val coolB = (forged + 5).coerceAtMost(218)
                    rawPx[i] = (0xFF shl 24) or (forged shl 16) or ((forged + 2).coerceAtMost(215) shl 8) or coolB
                }
            }
            return rawPx
        }

        private fun writeRgbaPixels(buf: ByteBuffer, pixels: IntArray) {
            for (c in pixels) {
                buf.put(((c ushr 16) and 0xFF).toByte())
                buf.put(((c ushr 8) and 0xFF).toByte())
                buf.put((c and 0xFF).toByte())
                buf.put(((c ushr 24) and 0xFF).toByte())
            }
        }

        private fun generateMedievalSoil(buf: ByteBuffer) {
            val twoPi = 2f * PI.toFloat()
            val cellPx = FloatArray(256)
            val cellPy = FloatArray(256)
            val cellInvRad = FloatArray(256)
            val cellTint = FloatArray(256)
            for (cy in 0 until 16) {
                for (cx in 0 until 16) {
                    val idx = cy * 16 + cx
                    cellPx[idx] = 0.2f + hash(cx, cy, 401) * 0.6f
                    cellPy[idx] = 0.2f + hash(cx, cy, 409) * 0.6f
                    cellInvRad[idx] = 1f / (0.14f + hash(cx, cy, 419) * 0.22f)
                    cellTint[idx] = hash(cx, cy, 431)
                }
            }
            for (y in 0 until TEX_SIZE) {
                val v = y.toFloat() / TEX_SIZE
                val v16 = v * 16f
                val cellY = v16.toInt()
                val sinV2 = cos(v * twoPi * 2f) * 1.1f
                for (x in 0 until TEX_SIZE) {
                    val u = x.toFloat() / TEX_SIZE
                    val u16 = u * 16f
                    val clod1 = sin(u * twoPi * 3f + sinV2) *
                        cos(v * twoPi * 3f - sin(u * twoPi * 4f) * 0.8f)
                    val clod2 = sin((u * 7f + v * 5f) * twoPi) * cos((u * 6f - v * 8f) * twoPi)
                    val clod3 = sin((u * 15f - v * 13f) * twoPi + 0.7f) * 0.5f + 0.5f

                    val cellX = u16.toInt()
                    var minStoneDist = 9f
                    var stoneTint = 0.5f
                    for (oy in -1..1) {
                        val gy = cellY + oy
                        val cy = (gy + 16) and 15
                        for (ox in -1..1) {
                            val gx = cellX + ox
                            val cx = (gx + 16) and 15
                            val cIdx = (cy shl 4) or cx
                            val px = gx + cellPx[cIdx]
                            val py = gy + cellPy[cIdx]
                            val dx = u16 - px
                            val dy = v16 - py
                            val d = sqrt(dx * dx + dy * dy)
                            val normD = d * cellInvRad[cIdx]
                            if (normD < minStoneDist) {
                                minStoneDist = normD
                                stoneTint = cellTint[cIdx]
                            }
                        }
                    }
                    val isPebble = (1f - minStoneDist).coerceIn(0f, 1f)
                    val pebbleMask = if (stoneTint > 0.38f) ((isPebble - 0.12f) * 2.4f).coerceIn(0f, 1f) else 0f

                    val grit = (hash(x, y, 17) - 0.5f) * 18f + (hash(x shr 1, y shr 1, 29) - 0.5f) * 20f
                    val earthHeight = clod1 * 18f + clod2 * 11f + clod3 * 12f + grit

                    var r = 104f + earthHeight
                    var g = 84f + earthHeight * 0.84f
                    var b = 62f + earthHeight * 0.68f

                    if (pebbleMask > 0.01f) {
                        val pShade = 128f + stoneTint * 62f + isPebble * 28f
                        r = r * (1f - pebbleMask) + pShade * 1.03f * pebbleMask
                        g = g * (1f - pebbleMask) + pShade * 0.99f * pebbleMask
                        b = b * (1f - pebbleMask) + pShade * 0.91f * pebbleMask
                    }

                    buf.put(r.roundToInt().coerceIn(38, 224).toByte())
                    buf.put(g.roundToInt().coerceIn(30, 212).toByte())
                    buf.put(b.roundToInt().coerceIn(22, 196).toByte())
                    buf.put(255.toByte())
                }
            }
        }

    /**
     * Layer 4: Seasoned ash/oak timber plank & polearm shaft grain with subtle growth rings & knots.
     */
    private fun generateWoodLeather(buf: ByteBuffer) {
        val twoPi = 2f * PI.toFloat()
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val knot = exp(-((u - 0.35f) * (u - 0.35f) + (v - 0.55f) * (v - 0.55f)) / 0.008f) * 2.2f
                val rings = sin((u * 30f + sin(v * twoPi * 2f) * 1.1f + knot) * PI.toFloat()) * 0.5f + 0.5f
                val fibers = (hash(x / 2, y / 6, 23) - 0.5f) * 24f + (hash(x, y / 2, 41) - 0.5f) * 14f
                val plankGap = if ((x % 128) < 3) -32f else 0f
                val valBase = (128f + rings * 52f + fibers + plankGap).roundToInt().coerceIn(58, 224)
                buf.put(valBase.toByte())
                buf.put((valBase * 0.82f).roundToInt().toByte())
                buf.put((valBase * 0.64f).roundToInt().toByte())
                buf.put(255.toByte())
            }
        }
    }

    /**
     * Layer 17: Supple oiled saddle & riding-boot leather with pebbled hide pores, creases & border stitching.
     */
    private fun generateLeather(buf: ByteBuffer) {
        val twoPi = 2f * PI.toFloat()
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val cell = (hash(x / 3, y / 3, 701) - 0.5f) * 24f + (hash(x / 6, y / 6, 709) - 0.5f) * 18f
                val pore = (hash(x, y, 719) - 0.5f) * 12f
                val crease = sin(v * twoPi * 5f + sin(u * twoPi * 3f) * 0.85f) * 16f
                val wear = (hash(x / 18, y / 18, 727) - 0.5f) * 26f
                val edgeSeam = abs(((u * 4f) % 1f) - 0.5f)
                val stitch = if (edgeSeam in 0.43f..0.47f && ((y % 14) < 8)) 38f else if (edgeSeam > 0.475f) -28f else 0f
                val base = (152f + cell + pore + crease + wear + stitch).roundToInt().coerceIn(68, 236)
                buf.put(base.toByte())
                buf.put((base * 0.80f).roundToInt().coerceIn(50, 206).toByte())
                buf.put((base * 0.60f).roundToInt().coerceIn(36, 174).toByte())
                buf.put(255.toByte())
            }
        }
    }

    private fun generateRockSand(buf: ByteBuffer, stoneBase: IntArray) {
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val p = stoneBase[y * TEX_SIZE + x]
                val lum = (((p ushr 16) and 0xFF) * 0.35f + ((p ushr 8) and 0xFF) * 0.45f + (p and 0xFF) * 0.20f)
                val strata = sin((u * 6f + v * 12f) * 6.283f) * 10f
                val speckle = (hash(x, y, 31) - 0.5f) * 24f
                val valBase = (138f + lum * 0.36f + strata + speckle).roundToInt().coerceIn(92, 234)
                buf.put((valBase * 1.04f).roundToInt().coerceAtMost(246).toByte())
                buf.put((valBase * 0.99f).roundToInt().coerceAtMost(242).toByte())
                buf.put((valBase * 0.89f).roundToInt().coerceAtMost(230).toByte())
                buf.put(255.toByte())
            }
        }
    }

    private fun generateSnow(buf: ByteBuffer) {
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val drift = sin(x * 0.03f + y * 0.02f) * 5f + (hash(x, y, 47) - 0.5f) * 14f
                val v = (232f + drift).roundToInt().coerceIn(210, 250)
                buf.put((v - 4).coerceAtLeast(200).toByte())
                buf.put((v - 1).coerceAtLeast(205).toByte())
                buf.put(v.toByte())
                buf.put(255.toByte())
            }
        }
    }

    private fun generateHorseCoat(buf: ByteBuffer) {
        val twoPi = 2f * PI.toFloat()
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val hairStrand = (hash(x / 4, y, 13) - 0.5f) * 22f + sin(y * 1.35f + hash(x / 5, y / 2, 19) * 2.2f) * 10f
                val dapple = sin(u * twoPi * 4f + cos(v * twoPi * 3f)) * cos(v * twoPi * 4f) * 20f
                val muscleTone = (hash(x / 14, y / 14, 53) - 0.5f) * 18f
                val fine = (hash(x, y, 59) - 0.5f) * 12f
                val sheen = (188f + hairStrand + dapple + muscleTone + fine).roundToInt().coerceIn(124, 246)
                val shade = (sheen * (0.94f + 0.06f * sin(v * PI.toFloat()))).roundToInt()
                buf.put(shade.toByte())
                buf.put((shade * 0.96f).roundToInt().toByte())
                buf.put((shade * 0.91f).roundToInt().toByte())
                buf.put(255.toByte())
            }
        }
    }

    private fun generateChainmail(buf: ByteBuffer) {
        val period = 8.5f
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val row = (y / period).toInt()
                val ox = if (row % 2 == 1) period * 0.5f else 0f
                val fx = ((x + ox) % period) - period * 0.5f
                val fy = (y % period) - period * 0.5f
                val dist = hypot(fx, fy)
                val ring = exp(-((dist - 2.75f) * (dist - 2.75f)) / 0.85f)
                val bevel = ring * (0.76f + 0.24f * (-fy / max(dist, 0.1f)))
                val lum = (26f + bevel * 206f + (hash(x, y, 71) - 0.5f) * 18f).roundToInt().coerceIn(18, 240)
                buf.put(lum.toByte())
                buf.put((lum + 2).coerceAtMost(242).toByte())
                buf.put((lum + 6).coerceAtMost(246).toByte())
                buf.put(255.toByte())
            }
        }
    }

    private fun generateWoolTwill(buf: ByteBuffer) {
        val twoPi = 2f * PI.toFloat()
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val diag = ((x + y) % 5 < 2)
                val warp = sin(x * 1.15f) * 10f
                val weft = sin(y * 1.15f) * 10f
                val fold = sin(u * twoPi * 6f + sin(v * twoPi * 2f) * 1.2f) * 28f +
                    cos(u * twoPi * 12f - v * twoPi * 3f) * 12f
                val weatherPatch = (hash(x / 10, y / 10, 97) - 0.5f) * 32f + (hash(x / 4, y / 4, 131) - 0.5f) * 20f
                val twill = if (diag) 11f else -9f
                val grain = (hash(x, y, 89) - 0.5f) * 16f
                val valBase = (178f + (warp + weft) * 0.5f + twill + fold + weatherPatch + grain).roundToInt().coerceIn(88, 236)
                buf.put(valBase.toByte())
                buf.put((valBase - 2).coerceAtLeast(84).toByte())
                buf.put((valBase - 6).coerceAtLeast(78).toByte())
                buf.put(255.toByte())
            }
        }
    }

    /**
     * Bold overlapping dark oiled-iron & blackened-bronze lamellar scales with crisp stepped shadows,
     * twin lacing holes, rawhide stitching thongs & burnished brass rivets.
     */
    private fun generateLamellarArmor(buf: ByteBuffer) {
        val cols = 10f
        val rows = 10f
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val row = floor(v * rows).toInt()
                val shift = if (row % 2 == 1) 0.5f else 0f
                val cu = (u * cols + shift) % 1f
                val cv = (v * rows) % 1f

                val dx = abs(cu - 0.5f) * 2f
                val inPlate = (dx < 0.89f) && (cv > 0.08f && cv < 0.92f)
                val edgeBevel = min((0.89f - dx) * 5.2f, min((cv - 0.08f) * 6.0f, (0.92f - cv) * 6.0f)).coerceIn(0f, 1f)

                val laceUpper = hypot(abs(cu - 0.5f) - 0.22f, cv - 0.23f) < 0.068f
                val laceLower = hypot(abs(cu - 0.5f) - 0.22f, cv - 0.78f) < 0.068f
                val centerRivet = hypot(cu - 0.5f, cv - 0.50f)
                val isRivet = centerRivet < 0.105f
                val horizontalThong = (cv in 0.19f..0.27f || cv in 0.74f..0.82f) && dx < 0.72f

                val micro = (hash(x, y, 313) - 0.5f) * 14f + (hash(x / 3, y / 3, 317) - 0.5f) * 14f
                var r: Float; var g: Float; var b: Float
                if (inPlate) {
                    val topRim = exp(-((cv - 0.14f) * (cv - 0.14f)) / 0.006f) * 52f
                    val plateShade = 84f + edgeBevel * 56f + (1f - cv) * 32f + topRim + micro
                    r = plateShade * 1.07f
                    g = plateShade * 0.92f
                    b = plateShade * 0.79f

                    if (isRivet) {
                        val bRim = (1f - centerRivet / 0.105f) * 76f
                        r = 208f + bRim
                        g = 168f + bRim * 0.75f
                        b = 72f + bRim * 0.35f
                    } else if (laceUpper || laceLower) {
                        r = 26f; g = 20f; b = 15f
                    } else if (horizontalThong) {
                        r = plateShade * 0.68f + 22f
                        g = plateShade * 0.50f + 14f
                        b = plateShade * 0.36f + 8f
                    }
                } else {
                    r = 20f + micro * 0.2f
                    g = 17f + micro * 0.2f
                    b = 14f + micro * 0.2f
                }
                buf.put(r.roundToInt().coerceIn(16, 244).toByte())
                buf.put(g.roundToInt().coerceIn(14, 232).toByte())
                buf.put(b.roundToInt().coerceIn(12, 218).toByte())
                buf.put(255.toByte())
            }
        }
    }

    private fun generateQuiltedGambeson(buf: ByteBuffer) {
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val quiltX = abs(sin(u * 3.14159f * 14f))
                val quiltY = abs(sin(v * 3.14159f * 10f))
                val puff = (quiltX * 0.65f + quiltY * 0.35f)
                val stitch = if (quiltX < 0.08f || quiltY < 0.06f) -36f else 0f
                val weave = ((x xor y) and 1) * 7f
                val grime = (hash(x / 8, y / 8, 337) - 0.5f) * 26f
                val grain = (hash(x, y, 331) - 0.5f) * 16f
                val valBase = (144f + puff * 64f + stitch + weave + grime + grain).roundToInt().coerceIn(68, 232)
                buf.put(valBase.toByte())
                buf.put((valBase - 4).coerceAtLeast(64).toByte())
                buf.put((valBase - 10).coerceAtLeast(58).toByte())
                buf.put(255.toByte())
            }
        }
    }

    private fun generateSkinTone(buf: ByteBuffer) {
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val pore = (hash(x, y, 103) - 0.5f) * 14f
                val weather = (hash(x / 4, y / 4, 107) - 0.5f) * 14f + sin(u * 14f) * cos(v * 12f) * 6f
                val r = (206f + pore + weather).roundToInt().coerceIn(158, 236)
                val g = (174f + (pore + weather) * 0.85f).roundToInt().coerceIn(130, 210)
                val b = (152f + (pore + weather) * 0.76f).roundToInt().coerceIn(112, 190)
                buf.put(r.toByte()); buf.put(g.toByte()); buf.put(b.toByte()); buf.put(255.toByte())
            }
        }
    }

    private fun generateOakFoliage(buf: ByteBuffer) {
        val pxCount = TEX_SIZE * TEX_SIZE
        val bestCovArr = FloatArray(pxCount)
        val bestTintArr = FloatArray(pxCount) { 0.5f }
        val leafDepthArr = FloatArray(pxCount) { 0.5f }
        val maxIdx = TEX_SIZE - 1
        val invMax = 1f / maxIdx

        for (i in 0 until 48) {
            val ang = i * 2.39996f
            val rad = sqrt(i / 48f) * 0.36f
            val cx = 0.50f + cos(ang) * rad
            val cy = 0.50f + sin(ang) * rad
            val rx = 0.085f + hash(i, 1, 501) * 0.045f
            val ry = 0.055f + hash(i, 2, 509) * 0.032f
            val angle = ang + (hash(i, 3, 521) - 0.5f) * 1.1f
            val tint = hash(i, 4, 541)
            val ca = cos(angle)
            val sa = sin(angle)
            val invRx = 1f / rx
            val invRy = 1f / ry
            // Max rotated extent with 1.16 lobe * 1.08 cutoff margin
            val extU = (abs(ca) * rx + abs(sa) * ry) * 1.26f
            val extV = (abs(sa) * rx + abs(ca) * ry) * 1.26f
            val minX = ((cx - extU) * maxIdx).toInt().coerceIn(0, maxIdx)
            val maxX = ((cx + extU) * maxIdx + 1).toInt().coerceIn(0, maxIdx)
            val minY = ((cy - extV) * maxIdx).toInt().coerceIn(0, maxIdx)
            val maxY = ((cy + extV) * maxIdx + 1).toInt().coerceIn(0, maxIdx)

            for (y in minY..maxY) {
                val dy = y * invMax - cy
                val rowOff = y * TEX_SIZE
                for (x in minX..maxX) {
                    val dx = x * invMax - cx
                    val lx = (dx * ca + dy * sa) * invRx
                    val ly = (-dx * sa + dy * ca) * invRy
                    val r2 = lx * lx + ly * ly
                    if (r2 > 1.62f) continue
                    val lobe = 1f + 0.16f * sin(atan2(ly, lx) * 5f)
                    val dist = sqrt(r2) / lobe
                    if (dist < 1.08f) {
                        val cov = ((1.06f - dist) / 0.18f).coerceIn(0f, 1f)
                        val idx = rowOff + x
                        if (cov > bestCovArr[idx]) {
                            bestCovArr[idx] = cov
                            bestTintArr[idx] = tint
                            leafDepthArr[idx] = 1f - dist.coerceIn(0f, 1f) * 0.35f
                        }
                    }
                }
            }
        }
        var idx = 0
        for (y in 0 until TEX_SIZE) {
            for (x in 0 until TEX_SIZE) {
                val vein = (hash(x shr 1, y shr 1, 557) - 0.5f) * 14f
                val bestTint = bestTintArr[idx]
                val leafDepth = leafDepthArr[idx]
                val r = (56f + bestTint * 36f + leafDepth * 26f + vein).roundToInt().coerceIn(36, 138)
                val g = (84f + bestTint * 42f + leafDepth * 34f + vein).roundToInt().coerceIn(58, 168)
                val b = (38f + bestTint * 16f + leafDepth * 14f).roundToInt().coerceIn(24, 84)
                val a = (bestCovArr[idx] * 255f).roundToInt().coerceIn(0, 255)
                buf.put(r.toByte()); buf.put(g.toByte()); buf.put(b.toByte()); buf.put(a.toByte())
                idx++
            }
        }
    }

    private fun generatePineFoliage(buf: ByteBuffer) {
        val pxCount = TEX_SIZE * TEX_SIZE
        val bestCovArr = FloatArray(pxCount)
        val bestTintArr = FloatArray(pxCount) { 0.5f }
        val needleRibArr = FloatArray(pxCount)
        val maxIdx = TEX_SIZE - 1
        val invMax = 1f / maxIdx

        for (i in 0 until 56) {
            val ang = i * 2.39996f
            val rad = 0.06f + sqrt(i / 56f) * 0.34f
            val cx = 0.50f + cos(ang) * rad
            val cy = 0.50f + sin(ang) * rad
            val dirAngle = ang + (hash(i, 7, 601) - 0.5f) * 0.8f
            val len = 0.11f + hash(i, 9, 607) * 0.06f
            val invLen = 1f / len
            val tint = hash(i, 11, 613)
            val ca = cos(dirAngle)
            val sa = sin(dirAngle)
            val maxW = 0.072f
            val p0x = cx - 0.02f * ca; val p0y = cy - 0.02f * sa
            val p1x = cx + len * ca; val p1y = cy + len * sa
            val perpX = abs(sa) * maxW
            val perpY = abs(ca) * maxW
            val minX = ((min(p0x, p1x) - perpX) * maxIdx).toInt().coerceIn(0, maxIdx)
            val maxX = ((max(p0x, p1x) + perpX) * maxIdx + 1).toInt().coerceIn(0, maxIdx)
            val minY = ((min(p0y, p1y) - perpY) * maxIdx).toInt().coerceIn(0, maxIdx)
            val maxY = ((max(p0y, p1y) + perpY) * maxIdx + 1).toInt().coerceIn(0, maxIdx)

            for (y in minY..maxY) {
                val dy = y * invMax - cy
                val rowOff = y * TEX_SIZE
                for (x in minX..maxX) {
                    val dx = x * invMax - cx
                    val along = dx * ca + dy * sa
                    if (along in -0.02f..len) {
                        val perp = -dx * sa + dy * ca
                        val t = (along * invLen).coerceIn(0f, 1f)
                        val fanWidth = 0.018f + t * 0.052f
                        val absPerp = abs(perp)
                        if (absPerp < fanWidth) {
                            val needleWave = sin((perp / fanWidth) * 18f) * 0.5f + 0.5f
                            val cov = ((1f - absPerp / fanWidth) * (0.65f + 0.35f * needleWave) * (1f - t * 0.25f) * 2.2f).coerceIn(0f, 1f)
                            val idx = rowOff + x
                            if (cov > bestCovArr[idx]) {
                                bestCovArr[idx] = cov
                                bestTintArr[idx] = tint
                                needleRibArr[idx] = t * 0.5f + needleWave * 0.5f
                            }
                        }
                    }
                }
            }
        }
        for (idx in 0 until pxCount) {
            val bestTint = bestTintArr[idx]
            val needleRib = needleRibArr[idx]
            val r = (36f + bestTint * 24f + needleRib * 22f).roundToInt().coerceIn(26, 96)
            val g = (66f + bestTint * 32f + needleRib * 34f).roundToInt().coerceIn(48, 138)
            val b = (38f + bestTint * 14f + needleRib * 14f).roundToInt().coerceIn(28, 78)
            val a = (bestCovArr[idx] * 255f).roundToInt().coerceIn(0, 255)
            buf.put(r.toByte()); buf.put(g.toByte()); buf.put(b.toByte()); buf.put(a.toByte())
        }
    }

    private fun generateGrassBlades(buf: ByteBuffer) {
        data class Blade(val baseX: Float, val height: Float, val bend: Float, val halfW: Float, val hueShift: Float)
        val blades = listOf(
            Blade(0.06f, 0.62f, -0.04f, 0.024f, -0.05f),
            Blade(0.13f, 0.82f,  0.05f, 0.025f,  0.04f),
            Blade(0.20f, 0.58f, -0.03f, 0.022f,  0.00f),
            Blade(0.27f, 0.90f,  0.06f, 0.026f,  0.06f),
            Blade(0.34f, 0.72f, -0.04f, 0.024f, -0.04f),
            Blade(0.41f, 0.95f,  0.04f, 0.025f,  0.05f),
            Blade(0.48f, 0.66f, -0.05f, 0.022f,  0.02f),
            Blade(0.55f, 0.88f,  0.05f, 0.025f, -0.03f),
            Blade(0.62f, 0.74f, -0.04f, 0.023f,  0.04f),
            Blade(0.69f, 0.92f,  0.06f, 0.026f, -0.02f),
            Blade(0.76f, 0.64f, -0.03f, 0.022f,  0.01f),
            Blade(0.83f, 0.84f,  0.04f, 0.024f,  0.05f),
            Blade(0.90f, 0.69f, -0.04f, 0.022f, -0.03f),
            Blade(0.95f, 0.56f,  0.03f, 0.020f,  0.02f)
        )
        val pxCount = TEX_SIZE * TEX_SIZE
        val bestCovArr = FloatArray(pxCount)
        val tipArr = FloatArray(pxCount)
        val hueArr = FloatArray(pxCount)
        val ribArr = FloatArray(pxCount)
        val maxIdx = TEX_SIZE - 1
        val invMax = 1f / maxIdx

        for (b in blades) {
            val minY = ((1f - b.height) * maxIdx).toInt().coerceIn(0, maxIdx)
            val minU = min(b.baseX, b.baseX + b.bend) - b.halfW - 0.008f
            val maxU = max(b.baseX, b.baseX + b.bend) + b.halfW + 0.008f
            val minX = (minU * maxIdx).toInt().coerceIn(0, maxIdx)
            val maxX = (maxU * maxIdx + 1).toInt().coerceIn(0, maxIdx)
            val invH = 1f / b.height

            for (y in minY..maxIdx) {
                val hFromBottom = 1f - y * invMax
                if (hFromBottom > b.height) continue
                val t = (hFromBottom * invH).coerceIn(0f, 1f)
                val centerU = b.baseX + b.bend * (t * t)
                val widthHere = b.halfW * (1f - t * 0.88f)
                val limit = widthHere + 0.006f
                val rowOff = y * TEX_SIZE
                for (x in minX..maxX) {
                    val u = x * invMax
                    val dist = abs(u - centerU)
                    if (dist < limit) {
                        val cov = ((widthHere + 0.004f - dist) / 0.008f).coerceIn(0f, 1f)
                        val idx = rowOff + x
                        if (cov > bestCovArr[idx]) {
                            bestCovArr[idx] = cov
                            tipArr[idx] = t
                            hueArr[idx] = b.hueShift
                            ribArr[idx] = 1f - (dist / (widthHere + 0.001f)).coerceIn(0f, 1f)
                        }
                    }
                }
            }
        }
        for (idx in 0 until pxCount) {
            val tipFactor = tipArr[idx]
            val hueBias = hueArr[idx]
            val spineRib = ribArr[idx]
            val rootAo = 0.55f + 0.45f * sqrt(tipFactor)
            val r = ((68f + tipFactor * 62f + hueBias * 34f + spineRib * 10f) * rootAo).roundToInt().coerceIn(28, 152)
            val g = ((92f + tipFactor * 66f + hueBias * 28f + spineRib * 14f) * rootAo).roundToInt().coerceIn(42, 174)
            val bCh = ((40f + tipFactor * 22f) * rootAo).roundToInt().coerceIn(18, 82)
            val a = (bestCovArr[idx] * 255f).roundToInt().coerceIn(0, 255)
            buf.put(r.toByte()); buf.put(g.toByte()); buf.put(bCh.toByte()); buf.put(a.toByte())
        }
    }

    private fun generateSmokePlume(buf: ByteBuffer) {
        for (y in 0 until TEX_SIZE) {
            val v = (y.toFloat() / (TEX_SIZE - 1)) * 2f - 1f
            for (x in 0 until TEX_SIZE) {
                val u = (x.toFloat() / (TEX_SIZE - 1)) * 2f - 1f
                val dist = hypot(u * 1.15f, v)
                val n1 = sin(u * 4.5f + v * 3.1f) * cos(u * 3.2f - v * 5.0f)
                val n2 = hash(x / 4, y / 4, 211) - 0.5f
                val wisp = (1f - dist + n1 * 0.24f + n2 * 0.14f).coerceIn(0f, 1f)
                val alpha = (wisp * wisp * 235f).roundToInt().coerceIn(0, 235)
                val shade = (128f + wisp * 78f + n2 * 24f).roundToInt().coerceIn(82, 220)
                buf.put(shade.toByte())
                buf.put((shade + 2).coerceAtMost(224).toByte())
                buf.put((shade + 8).coerceAtMost(230).toByte())
                buf.put(alpha.toByte())
            }
        }
    }

    private fun hash(x: Int, y: Int, seed: Int): Float {
        var n = x * 374761393 + y * 668265263 + seed * 1442695041
        n = (n xor (n ushr 13)) * 1274126177
        return ((n xor (n ushr 16)) ushr 24) / 255f
    }

    private fun lerpArgb(a: Int, b: Int, t: Float): Int {
        val it = 1f - t
        val r = (((a ushr 16) and 0xFF) * it + ((b ushr 16) and 0xFF) * t).roundToInt()
        val g = (((a ushr 8) and 0xFF) * it + ((b ushr 8) and 0xFF) * t).roundToInt()
        val bl = ((a and 0xFF) * it + (b and 0xFF) * t).roundToInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }
    }

    val textureArrayId: Int
    private val ownerContext: EGLContext = EGL14.eglGetCurrentContext()
    private var released = false

    init {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        textureArrayId = ids[0]

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, textureArrayId)
        GLES30.glTexImage3D(
            GLES30.GL_TEXTURE_2D_ARRAY,
            0,
            GLES30.GL_RGBA8,
            TEX_SIZE,
            TEX_SIZE,
            LAYER_COUNT,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            null
        )

        val layers = getOrBuildLayers(context)
        val buf = ByteBuffer.allocateDirect(TEX_SIZE * TEX_SIZE * 4).order(ByteOrder.nativeOrder())

        for (layer in 0 until LAYER_COUNT) {
            buf.clear()
            buf.put(layers[layer])
            buf.position(0)
            GLES30.glTexSubImage3D(
                GLES30.GL_TEXTURE_2D_ARRAY,
                0,
                0,
                0,
                layer,
                TEX_SIZE,
                TEX_SIZE,
                1,
                GLES30.GL_RGBA,
                GLES30.GL_UNSIGNED_BYTE,
                buf
            )
        }

        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D_ARRAY)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, 0)
    }

    fun release() {
        if (released) return
        released = true
        if (textureArrayId != 0 && isSameValidGlContext(ownerContext) && GLES30.glIsTexture(textureArrayId)) {
            GLES30.glDeleteTextures(1, intArrayOf(textureArrayId), 0)
        }
    }
}
