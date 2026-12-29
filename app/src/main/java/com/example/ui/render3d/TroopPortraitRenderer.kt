package com.example.ui.render3d

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.model.CultureId
import com.example.model.TroopFormation
import com.example.model.TroopType
import com.example.model.WeaponKind
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.*

/**
 * Pure-Kotlin 3D software PBR z-buffered bust portrait renderer.
 *
 * Uses each troop's ACTUAL 3D sculpted mesh from [MedievalCharacterSculptor] +
 * [TroopModelBlueprint] (and sculpted warhorse head/barding for mounted units) plus
 * 3D held weapons and heraldic shields, lit with a Bannerlord-style 3-point warm studio rig.
 *
 * Zero EGL context dependency: thread-safe, runs cleanly on Dispatchers.Default, never stalls
 * the UI or GL render thread, and renders identical unique portraits for all 115 TroopTypes.
 */
object TroopPortraitRenderer {

    const val PORTRAIT_WIDTH = 160
    const val PORTRAIT_HEIGHT = 120

    private val imageCache = ConcurrentHashMap<String, ImageBitmap>()
    private val pixelCache = ConcurrentHashMap<String, IntArray>()

    private val identityHumanoidQuats: FloatArray by lazy {
        FloatArray(ProceduralRigBank.humanoidJointNames.size * 4).also { arr ->
            for (i in ProceduralRigBank.humanoidJointNames.indices) arr[i * 4 + 3] = 1f
        }
    }

    private val identityEquineQuats: FloatArray by lazy {
        FloatArray(ProceduralRigBank.equineJointNames.size * 4).also { arr ->
            for (i in ProceduralRigBank.equineJointNames.indices) arr[i * 4 + 3] = 1f
        }
    }

    fun getCachedPortrait(troopId: String): ImageBitmap? = imageCache[troopId]

    fun getOrRenderPortrait(troop: TroopType): ImageBitmap {
        imageCache[troop.id]?.let { return it }
        val pixels = getOrRenderPixels(troop)
        val bmp = Bitmap.createBitmap(pixels, PORTRAIT_WIDTH, PORTRAIT_HEIGHT, Bitmap.Config.ARGB_8888)
        val img = bmp.asImageBitmap()
        imageCache[troop.id] = img
        return img
    }

    fun getOrRenderPixels(troop: TroopType): IntArray {
        pixelCache[troop.id]?.let { return it }
        val rendered = renderPortraitPixels(troop)
        pixelCache[troop.id] = rendered
        return rendered
    }

    /** Primary culture banner tint used on painted shields & studio backdrop accent. */
    fun cultureBannerRgb(culture: CultureId?): Triple<Float, Float, Float> = when (culture) {
        CultureId.EMPIRE -> Triple(0.48f, 0.24f, 0.44f)
        CultureId.VLANDIR -> Triple(0.56f, 0.16f, 0.14f)
        CultureId.STYRGJA -> Triple(0.16f, 0.30f, 0.48f)
        CultureId.KHUZAAR -> Triple(0.16f, 0.42f, 0.36f)
        CultureId.ASARAI -> Triple(0.72f, 0.52f, 0.20f)
        CultureId.BATTANIA -> Triple(0.22f, 0.40f, 0.20f)
        null -> Triple(0.36f, 0.30f, 0.24f)
    }

    /** Moody dark charcoal-bronze radial studio backdrop tailored to each culture (like Bannerlord). */
    private fun cultureBackdropRgb(culture: CultureId?): Triple<Float, Float, Float> = when (culture) {
        CultureId.EMPIRE -> Triple(0.20f, 0.14f, 0.15f)
        CultureId.VLANDIR -> Triple(0.22f, 0.15f, 0.11f)
        CultureId.STYRGJA -> Triple(0.14f, 0.17f, 0.19f)
        CultureId.KHUZAAR -> Triple(0.18f, 0.17f, 0.12f)
        CultureId.ASARAI -> Triple(0.24f, 0.18f, 0.11f)
        CultureId.BATTANIA -> Triple(0.14f, 0.18f, 0.12f)
        null -> Triple(0.16f, 0.14f, 0.12f)
    }

    private fun resolveHorseSpec(troop: TroopType): HorseModelSpec {
        val c = troop.culture ?: CultureId.VLANDIR
        val tier = troop.tier
        val isNoble = tier >= 6 || troop.id.contains("cataphract") || troop.id.contains("banner_knight") ||
            troop.id.contains("druzhinnik") || troop.id.contains("khan") || troop.id.contains("faris")
        val (coatR, coatG, coatB) = when (c) {
            CultureId.VLANDIR -> if (isNoble) Triple(0.18f, 0.15f, 0.15f) else if (tier >= 4) Triple(0.48f, 0.25f, 0.14f) else Triple(0.58f, 0.36f, 0.21f)
            CultureId.EMPIRE -> if (isNoble || troop.id.contains("cataphract")) Triple(0.78f, 0.78f, 0.75f) else if (tier >= 4) Triple(0.50f, 0.32f, 0.20f) else Triple(0.58f, 0.40f, 0.26f)
            CultureId.STYRGJA -> if (isNoble) Triple(0.74f, 0.75f, 0.73f) else Triple(0.38f, 0.28f, 0.21f)
            CultureId.KHUZAAR -> if (isNoble) Triple(0.70f, 0.58f, 0.42f) else Triple(0.56f, 0.43f, 0.30f)
            CultureId.ASARAI -> if (isNoble) Triple(0.84f, 0.72f, 0.52f) else Triple(0.72f, 0.54f, 0.36f)
            CultureId.BATTANIA -> if (isNoble) Triple(0.28f, 0.22f, 0.18f) else Triple(0.48f, 0.31f, 0.20f)
        }
        val (maneR, maneG, maneB) = when {
            coatR > 0.70f && c == CultureId.EMPIRE -> Triple(0.22f, 0.21f, 0.20f)
            c == CultureId.ASARAI -> Triple(0.22f, 0.14f, 0.09f)
            else -> Triple(0.10f, 0.09f, 0.08f)
        }
        val armorStyle = when {
            c == CultureId.EMPIRE && (isNoble || tier >= 5) -> HorseArmorStyle.SCALE_CATAPHRACT
            c == CultureId.VLANDIR && (isNoble || tier >= 5) -> HorseArmorStyle.GOTHIC_PLATE_BARDING
            c == CultureId.VLANDIR && tier >= 3 -> HorseArmorStyle.FULL_CAPARISON
            c == CultureId.STYRGJA && tier >= 4 -> HorseArmorStyle.FUR_SADDLE
            c == CultureId.ASARAI && (isNoble || tier >= 4) -> HorseArmorStyle.DESERT_SILK
            c == CultureId.KHUZAAR && (isNoble || tier >= 4) -> HorseArmorStyle.STEPPE_TACK
            tier >= 4 -> HorseArmorStyle.HALF_CAPARISON
            else -> HorseArmorStyle.LEATHER_BRIDLE
        }
        val metalRgb = when (c) {
            CultureId.EMPIRE -> Triple(0.88f, 0.89f, 0.93f)
            CultureId.KHUZAAR, CultureId.ASARAI -> if (isNoble) Triple(0.94f, 0.78f, 0.44f) else Triple(0.76f, 0.72f, 0.64f)
            else -> Triple(0.85f, 0.86f, 0.89f)
        }
        return HorseModelSpec(
            specKey = "portrait_horse_${troop.id}",
            coatR = coatR, coatG = coatG, coatB = coatB,
            maneR = maneR, maneG = maneG, maneB = maneB,
            armor = armorStyle,
            bulkScale = if (isNoble || tier >= 5) 1.06f else 1.0f,
            heightScale = if (isNoble) 1.04f else 1.0f,
            metalR = metalRgb.first, metalG = metalRgb.second, metalB = metalRgb.third,
            hasChanfron = armorStyle == HorseArmorStyle.SCALE_CATAPHRACT ||
                armorStyle == HorseArmorStyle.GOTHIC_PLATE_BARDING ||
                armorStyle == HorseArmorStyle.STEPPE_TACK ||
                armorStyle == HorseArmorStyle.DESERT_SILK,
            hasPlume = isNoble,
            hasPeytral = armorStyle != HorseArmorStyle.LEATHER_BRIDLE,
            hasCrinet = armorStyle == HorseArmorStyle.SCALE_CATAPHRACT ||
                armorStyle == HorseArmorStyle.GOTHIC_PLATE_BARDING ||
                armorStyle == HorseArmorStyle.STEPPE_TACK
        )
    }

    private fun renderPortraitPixels(troop: TroopType): IntArray {
        val outW = PORTRAIT_WIDTH
        val outH = PORTRAIT_HEIGHT
        // Render at 2x supersampling (320x240) then linear-light downsample to 160x120 for razor-sharp anti-aliased armor & plumes
        val w = outW * 2
        val h = outH * 2
        val out = IntArray(w * h)
        val zBuf = FloatArray(w * h) { Float.MAX_VALUE }

        val (bgR, bgG, bgB) = cultureBackdropRgb(troop.culture)
        val (banR, banG, banB) = cultureBannerRgb(troop.culture)
        val seed = troop.id.hashCode()

        // Paint moody textured Bannerlord studio backdrop (warm diagonal sun-shaft, elite halo, subtle dust motes & vignette)
        val eliteHalo = when {
            troop.tier >= 6 -> 1.55f
            troop.tier == 5 -> 1.28f
            troop.tier == 4 -> 1.08f
            else -> 0.96f
        }
        val isNobleUnit = troop.tier >= 5
        // Precompute 6 subtle drifting golden dust motes in the background canvas
        val moteCount = if (troop.tier >= 6) 8 else if (troop.tier >= 4) 5 else 3
        val moteU = FloatArray(moteCount)
        val moteV = FloatArray(moteCount)
        val moteR = FloatArray(moteCount)
        for (m in 0 until moteCount) {
            val h1 = ((seed * 1103515245 + m * 2654435761L).toInt() ushr 8) and 0xFF
            val h2 = ((seed * 1664525 + m * 1013904223 + 7919) ushr 8) and 0xFF
            moteU[m] = 0.08f + (h1 / 255f) * 0.84f
            moteV[m] = 0.08f + (h2 / 255f) * 0.68f
            moteR[m] = 0.00045f + (m % 3) * 0.00028f
        }
        for (py in 0 until h) {
            val v = py.toFloat() / (h - 1)
            val dy = (v - 0.36f) * 1.48f
            for (px in 0 until w) {
                val u = px.toFloat() / (w - 1)
                val dx = (u - 0.45f) * 1.56f
                val d2 = dx * dx + dy * dy
                val glow = exp(-d2 * 1.90f) * eliteHalo
                // Soft diagonal warm key-light shaft from upper-left studio window
                val shaftDist = (u * 0.78f + v * 0.62f - 0.44f)
                val shaft = exp(-shaftDist * shaftDist * 14.0f) * (1f - v * 0.55f).coerceIn(0f, 1f) * 0.14f
                val vignette = (1f - d2 * 0.62f).coerceIn(0.20f, 1.0f)
                // Fine woven oil-canvas grain
                val n = (((px * 374761393 + py * 668265263 + seed) xor (px * 1274126177)) and 0xFF) / 255f
                val weave = (sin(px * 1.57f) * sin(py * 1.57f)) * 0.006f
                val grain = (n - 0.5f) * 0.028f + weave
                var r = bgR * vignette + glow * 0.21f + banR * glow * 0.09f + shaft * 1.05f + grain
                var g = bgG * vignette + glow * 0.15f + banG * glow * 0.07f + shaft * 0.86f + grain
                var b = bgB * vignette + glow * 0.075f + banB * glow * 0.045f + shaft * 0.58f + grain
                if (isNobleUnit) {
                    // Subtle warm gilt rim behind noble/elite shoulders
                    val goldBand = exp(-d2 * 4.4f) * if (troop.tier >= 6) 0.11f else 0.055f
                    r += goldBand * 1.0f; g += goldBand * 0.78f; b += goldBand * 0.34f
                }
                for (m in 0 until moteCount) {
                    val mu = u - moteU[m]
                    val mv = (v - moteV[m]) * 0.75f
                    val md2 = mu * mu + mv * mv
                    if (md2 < moteR[m] * 5f) {
                        val spark = exp(-md2 / moteR[m]) * 0.22f
                        r += spark * 1.0f; g += spark * 0.84f; b += spark * 0.50f
                    }
                }
                out[py * w + px] = packArgb(r.coerceIn(0.025f, 0.96f), g.coerceIn(0.025f, 0.96f), b.coerceIn(0.025f, 0.96f))
            }
        }

        // Camera framing: heroic 3/4 bust crop (wider slightly for mounted/shielded/bow troops)
        val isMounted = troop.isMounted
        val isRanged = troop.isRanged || troop.isCrossbow
        val camDist = when {
            isMounted -> 1.58f
            troop.hasShield -> 1.32f
            isRanged -> 1.38f
            else -> 1.24f
        }
        // Alternate slight 3/4 head angle subtly by troop hash so adjacent tree cards feel alive
        val yawAngle = if (isMounted) 0.48f else if (isRanged) -0.44f else (0.34f + ((seed and 3) - 1.5f) * 0.08f)
        val camX = sin(yawAngle) * camDist
        val camZ = cos(yawAngle) * camDist
        val camY = if (isMounted) 1.56f else 1.58f

        val targetX = if (isMounted) 0.08f else if (isRanged) -0.05f else 0.0f
        val targetY = if (isMounted) 1.44f else 1.49f
        val targetZ = 0.0f

        val cam = CameraBasis(camX, camY, camZ, targetX, targetY, targetZ, fovYRad = 0.62f, w = w, h = h)
        val lightRig = StudioLightRig(cam)

        // 1. Build & rasterize real sculpted humanoid bust mesh
        val spec = TroopModelBlueprint.unitSpecs[troop.id]
            ?: TroopModelBlueprint.unitSpecs["merc_sellsword"]!!
        val (hVerts, hIndices) = MedievalCharacterSculptor.buildHumanoidForSpec(
            spec = spec,
            jointNames = ProceduralRigBank.humanoidJointNames,
            parentIndices = ProceduralRigBank.humanoidParents,
            bindTranslations = ProceduralRigBank.humanoidBindTranslations,
            bindRotations = identityHumanoidQuats
        )
        rasterizeSkinnedMesh(
            verts = hVerts, indices = hIndices,
            stride = GlbAssetLoader.SKINNED_STRIDE_FLOATS,
            minYClip = 0.90f,
            tx = 0f, ty = 0f, tz = 0f, yawRad = 0f, scale = 1.0f,
            cam = cam, light = lightRig, out = out, zBuf = zBuf, w = w, h = h,
            tintBannerR = banR, tintBannerG = banG, tintBannerB = banB
        )

        // 2. For mounted troops, render their ACTUAL sculpted warhorse head/neck/chanfron peeking beside them!
        if (isMounted) {
            val horseSpec = resolveHorseSpec(troop)
            val (eqVerts, eqIndices) = MedievalCharacterSculptor.buildHorseForSpec(
                spec = horseSpec,
                jointNames = ProceduralRigBank.equineJointNames,
                parentIndices = ProceduralRigBank.equineParents,
                bindTranslations = ProceduralRigBank.equineBindTranslations,
                bindRotations = identityEquineQuats
            )
            // Rotate horse slightly inward so its noble chiseled head & barding fill the lower-right frame
            rasterizeSkinnedMesh(
                verts = eqVerts, indices = eqIndices,
                stride = GlbAssetLoader.SKINNED_STRIDE_FLOATS,
                minYClip = 0.65f,
                tx = 0.36f, ty = -0.02f, tz = -0.28f, yawRad = -1.18f, scale = 0.88f,
                cam = cam, light = lightRig, out = out, zBuf = zBuf, w = w, h = h,
                tintBannerR = banR, tintBannerG = banG, tintBannerB = banB
            )
        }

        // 3. Render crisp 3D props: Shield, Polearm/Lance, Sword/Axe, Bow, or Crossbow
        val propBuf = PortraitPropBuilder()
        if (troop.hasShield) {
            val isRound = troop.culture == CultureId.STYRGJA || troop.culture == CultureId.ASARAI || troop.culture == CultureId.BATTANIA
            propBuf.addShield(
                cx = -0.26f, cy = 1.24f, cz = 0.24f,
                radius = if (isRound) 0.32f else 0.29f,
                isRound = isRound,
                yawRad = -0.26f, pitchRad = -0.08f,
                faceR = banR * 0.88f + 0.12f,
                faceG = banG * 0.88f + 0.12f,
                faceB = banB * 0.88f + 0.12f,
                rimR = 0.78f, rimG = 0.74f, rimB = 0.66f
            )
        }
        when {
            troop.isCrossbow -> {
                propBuf.addCrossbow(cx = 0.14f, cy = 1.28f, cz = 0.28f, yawRad = -0.35f)
            }
            troop.isRanged || troop.formation == TroopFormation.ARCHERS || troop.formation == TroopFormation.HORSE_ARCHERS -> {
                propBuf.addBow(cx = 0.26f, cy = 1.46f, cz = 0.22f, yawRad = -0.28f, tiltRad = 0.18f)
            }
            troop.weaponKind == WeaponKind.POLEARM -> {
                propBuf.addPolearm(
                    cx = 0.27f, cy = 1.42f, cz = 0.14f,
                    tiltZ = -0.28f, tiltX = 0.10f,
                    heavy = troop.tier >= 5,
                    bannerTip = troop.tier >= 6,
                    banR = banR, banG = banG, banB = banB
                )
            }
            troop.weaponKind == WeaponKind.TWO_HANDED -> {
                val isAxe = troop.id.contains("ax") || troop.id.contains("berserk") || troop.id.contains("ulfhednar") ||
                    troop.id.contains("falx") || troop.id.contains("voulge") || troop.id.contains("bill")
                if (isAxe) {
                    propBuf.addBattleAxe(cx = 0.27f, cy = 1.50f, cz = 0.14f, tiltZ = -0.22f)
                } else {
                    propBuf.addSword(cx = 0.25f, cy = 1.50f, cz = 0.16f, tiltZ = -0.26f, bladeLen = 0.62f, bladeW = 0.042f)
                }
            }
            else -> {
                propBuf.addSword(cx = 0.26f, cy = 1.48f, cz = 0.16f, tiltZ = -0.18f, bladeLen = 0.48f, bladeW = 0.032f)
            }
        }
        rasterizePropMesh(
            verts = propBuf.verts, indices = propBuf.indices,
            cam = cam, light = lightRig, out = out, zBuf = zBuf, w = w, h = h
        )

        // Subtle warm oval frame vignette to anchor the bust cleanly into the bronze card border
        for (py in 0 until h) {
            val ny = (py.toFloat() / (h - 1) - 0.44f) * 1.9f
            val bottomT = ((py - h * 0.72f) / (h * 0.28f)).coerceIn(0f, 1f)
            val bottomFade = 1f - bottomT * bottomT * 0.44f
            val rowOff = py * w
            for (px in 0 until w) {
                val nx = (px.toFloat() / (w - 1) - 0.5f) * 1.85f
                val edge = ((nx * nx + ny * ny) - 0.72f).coerceIn(0f, 1f)
                val fade = (1f - edge * 0.24f) * bottomFade
                val c = out[rowOff + px]
                val r = (((c ushr 16) and 0xFF) * fade).toInt().coerceIn(0, 255)
                val g = (((c ushr 8) and 0xFF) * fade).toInt().coerceIn(0, 255)
                val b = ((c and 0xFF) * fade).toInt().coerceIn(0, 255)
                out[rowOff + px] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        // Downsample 2x2 in linear light (gamma ~2.0) so bright steel glints & dark plumes anti-alias accurately
        val down = IntArray(outW * outH)
        for (dy in 0 until outH) {
            val row0 = (dy * 2) * w
            val row1 = row0 + w
            val dOff = dy * outW
            for (dx in 0 until outW) {
                val x0 = dx * 2
                val c00 = out[row0 + x0]; val c10 = out[row0 + x0 + 1]
                val c01 = out[row1 + x0]; val c11 = out[row1 + x0 + 1]

                val r00 = ((c00 ushr 16) and 0xFF); val r10 = ((c10 ushr 16) and 0xFF)
                val r01 = ((c01 ushr 16) and 0xFF); val r11 = ((c11 ushr 16) and 0xFF)
                val g00 = ((c00 ushr 8) and 0xFF);  val g10 = ((c10 ushr 8) and 0xFF)
                val g01 = ((c01 ushr 8) and 0xFF);  val g11 = ((c11 ushr 8) and 0xFF)
                val b00 = (c00 and 0xFF);           val b10 = (c10 and 0xFF)
                val b01 = (c01 and 0xFF);           val b11 = (c11 and 0xFF)

                val rLin = (r00 * r00 + r10 * r10 + r01 * r01 + r11 * r11) * 0.25f
                val gLin = (g00 * g00 + g10 * g10 + g01 * g01 + g11 * g11) * 0.25f
                val bLin = (b00 * b00 + b10 * b10 + b01 * b01 + b11 * b11) * 0.25f

                val r = sqrt(rLin).roundToInt().coerceIn(0, 255)
                val g = sqrt(gLin).roundToInt().coerceIn(0, 255)
                val b = sqrt(bLin).roundToInt().coerceIn(0, 255)
                down[dOff + dx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        // Delicate unsharp micro-contrast pass on downsampled HD bust (brings out rivets, eyes & mail links)
        val finalPixels = down.copyOf()
        for (py in 1 until (outH - 1)) {
            val rowOff = py * outW
            for (px in 1 until (outW - 1)) {
                val idx = rowOff + px
                val c0 = down[idx]
                val cL = down[idx - 1]; val cR = down[idx + 1]
                val cU = down[idx - outW]; val cD = down[idx + outW]
                val r0 = (c0 ushr 16) and 0xFF; val g0 = (c0 ushr 8) and 0xFF; val b0 = c0 and 0xFF
                val avgR = (((cL ushr 16) and 0xFF) + ((cR ushr 16) and 0xFF) + ((cU ushr 16) and 0xFF) + ((cD ushr 16) and 0xFF)) * 0.25f
                val avgG = (((cL ushr 8) and 0xFF) + ((cR ushr 8) and 0xFF) + ((cU ushr 8) and 0xFF) + ((cD ushr 8) and 0xFF)) * 0.25f
                val avgB = ((cL and 0xFF) + (cR and 0xFF) + (cU and 0xFF) + (cD and 0xFF)) * 0.25f
                val nr = (r0 + (r0 - avgR) * 0.28f).roundToInt().coerceIn(0, 255)
                val ng = (g0 + (g0 - avgG) * 0.28f).roundToInt().coerceIn(0, 255)
                val nb = (b0 + (b0 - avgB) * 0.28f).roundToInt().coerceIn(0, 255)
                finalPixels[idx] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }

        return finalPixels
    }

    private class CameraBasis(
        val ex: Float, val ey: Float, val ez: Float,
        tx: Float, ty: Float, tz: Float,
        fovYRad: Float,
        val w: Int, val h: Int
    ) {
        val fx: Float; val fy: Float; val fz: Float
        val rx: Float; val ry: Float; val rz: Float
        val ux: Float; val uy: Float; val uz: Float
        val focalY: Float

        init {
            var dfx = tx - ex; var dfy = ty - ey; var dfz = tz - ez
            val fLen = sqrt(dfx * dfx + dfy * dfy + dfz * dfz).coerceAtLeast(1e-5f)
            dfx /= fLen; dfy /= fLen; dfz /= fLen
            fx = dfx; fy = dfy; fz = dfz

            // right = normalize(cross(forward, worldUp(0,1,0)))
            var drx = -fz; var dry = 0f; var drz = fx
            val rLen = sqrt(drx * drx + drz * drz).coerceAtLeast(1e-5f)
            drx /= rLen; drz /= rLen
            rx = drx; ry = dry; rz = drz

            // up = cross(right, forward)
            ux = ry * fz - rz * fy
            uy = rz * fx - rx * fz
            uz = rx * fy - ry * fx

            focalY = (h * 0.5f) / tan(fovYRad * 0.5f)
        }
    }

    private class StudioLightRig(cam: CameraBasis) {
        // Strong warm golden key light from upper front-left (relative to camera)
        val kx: Float; val ky: Float; val kz: Float
        // Cool sky-steel fill from right side
        val fx: Float; val fy: Float; val fz: Float
        // Sharp rim light behind & above left shoulder
        val bx: Float; val by: Float; val bz: Float

        init {
            fun norm(x: Float, y: Float, z: Float): Triple<Float, Float, Float> {
                val l = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-5f)
                return Triple(x / l, y / l, z / l)
            }
            val k = norm(-0.62f * cam.rx + 0.68f * cam.ux - 0.58f * cam.fx, -0.62f * cam.ry + 0.68f * cam.uy - 0.58f * cam.fy, -0.62f * cam.rz + 0.68f * cam.uz - 0.58f * cam.fz)
            kx = k.first; ky = k.second; kz = k.third
            val f = norm(0.78f * cam.rx + 0.25f * cam.ux - 0.30f * cam.fx, 0.78f * cam.ry + 0.25f * cam.uy - 0.30f * cam.fy, 0.78f * cam.rz + 0.25f * cam.uz - 0.30f * cam.fz)
            fx = f.first; fy = f.second; fz = f.third
            val b = norm(-0.52f * cam.rx + 0.45f * cam.ux + 0.74f * cam.fx, -0.52f * cam.ry + 0.45f * cam.uy + 0.74f * cam.fy, -0.52f * cam.rz + 0.45f * cam.uz + 0.74f * cam.fz)
            bx = b.first; by = b.second; bz = b.third
        }
    }

    private fun shadeVertexPbr(
        nx: Float, ny: Float, nz: Float,
        vx: Float, vy: Float, vz: Float,
        ar: Float, ag: Float, ab: Float,
        u: Float, v: Float,
        matLayer: Float,
        outPbr: FloatArray
    ) {
        val mat = matLayer.roundToInt()
        val isSteel = mat == 3
        val isMail = mat == 8
        val isLamellar = mat == 15
        val isIron = mat == 18
        val isGold = mat == 19
        val isSkin = mat == 11
        val isHorse = mat == 7 || mat == 24
        val isLeather = mat == 17 || mat == 4
        val isGambeson = mat == 16

        // Procedural surface micro-relief modulation matching our upgraded PBR textures
        var micro = 1.0f
        if (isMail) {
            val ringA = abs(sin(u * 48f) * sin(v * 48f))
            val ringB = abs(sin(u * 48f + 1.57f) * sin(v * 48f + 1.57f))
            val link = max(ringA, ringB)
            micro = if (link < 0.28f) 0.50f else (0.72f + link * 0.58f)
        } else if (isLamellar) {
            val scaleV = abs(sin(v * 28f))
            val scaleU = abs(sin(u * 24f))
            val ridge = if (scaleU > 0.85f) 1.16f else 1.0f
            micro = (0.62f + scaleV * (0.34f + 0.24f * scaleU)) * ridge
        } else if (isSteel || isIron || isGold) {
            val brush = sin(u * 78f + v * 12f) * 0.045f + sin(v * 44f - u * 18f) * 0.03f
            val hammer = cos(u * 26f) * sin(v * 28f) * 0.04f
            micro = 1.0f + brush + hammer
        } else if (isGambeson) {
            val stitch = min(abs(sin((u + v) * 20f)), abs(sin((u - v) * 20f)))
            micro = if (stitch < 0.14f) 0.68f else (0.86f + stitch.pow(0.45f) * 0.22f)
        } else if (isHorse) {
            val dapple = sin(u * 26f) * cos(v * 22f) * 0.075f
            val coatSheen = (ny.coerceIn(0f, 1f)) * 0.06f
            micro = 0.98f + dapple + coatSheen
        } else if (isLeather) {
            val grain = sin(u * 62f + cos(v * 48f) * 1.4f) * 0.05f
            micro = 0.98f + grain
        } else if (mat == 9 || mat in 20..23) {
            val weave = sin(u * 58f) * sin(v * 58f) * 0.055f
            micro = 0.96f + weave
        }

        val metal = when {
            isGold -> 0.98f
            isSteel -> 0.95f
            isIron -> 0.89f
            isMail -> 0.88f
            isLamellar -> 0.86f
            else -> 0.0f
        }
        val gloss = when {
            isGold -> 56f
            isSteel -> 50f
            isIron -> 38f
            isMail -> 32f
            isLamellar -> 40f
            isHorse -> 26f
            isLeather -> 20f
            isSkin -> 12f
            else -> 6f
        }
        val specAmp = when {
            isGold -> 1.28f
            isSteel -> 1.18f
            isIron -> 0.82f
            isMail -> 0.86f
            isLamellar -> 1.00f
            isHorse -> 0.44f
            isLeather -> 0.34f
            isSkin -> 0.18f
            else -> 0.08f
        }
        outPbr[0] = ar * micro
        outPbr[1] = ag * micro
        outPbr[2] = ab * micro
        outPbr[3] = metal
        outPbr[4] = gloss
        outPbr[5] = specAmp
    }

    private fun rasterizeSkinnedMesh(
        verts: FloatArray,
        indices: IntArray,
        stride: Int,
        minYClip: Float,
        tx: Float, ty: Float, tz: Float,
        yawRad: Float, scale: Float,
        cam: CameraBasis, light: StudioLightRig,
        out: IntArray, zBuf: FloatArray,
        w: Int, h: Int,
        tintBannerR: Float, tintBannerG: Float, tintBannerB: Float
    ) {
        val cy = cos(yawRad); val sy = sin(yawRad)
        val triCount = indices.size / 3
        for (t in 0 until triCount) {
            val i0 = indices[t * 3] * stride
            val i1 = indices[t * 3 + 1] * stride
            val i2 = indices[t * 3 + 2] * stride

            val ly0 = verts[i0 + 1] * scale + ty
            val ly1 = verts[i1 + 1] * scale + ty
            val ly2 = verts[i2 + 1] * scale + ty
            if (ly0 < minYClip && ly1 < minYClip && ly2 < minYClip) continue

            val lx0 = verts[i0] * scale; val lz0 = verts[i0 + 2] * scale
            val wx0 = lx0 * cy + lz0 * sy + tx
            val wz0 = -lx0 * sy + lz0 * cy + tz

            val lx1 = verts[i1] * scale; val lz1 = verts[i1 + 2] * scale
            val wx1 = lx1 * cy + lz1 * sy + tx
            val wz1 = -lx1 * sy + lz1 * cy + tz

            val lx2 = verts[i2] * scale; val lz2 = verts[i2 + 2] * scale
            val wx2 = lx2 * cy + lz2 * sy + tx
            val wz2 = -lx2 * sy + lz2 * cy + tz

            val mat = verts[i0 + 11]
            val isCloth = mat.roundToInt() == 9
            val cr0 = if (isCloth) verts[i0 + 8] * (0.35f + tintBannerR * 0.85f) else verts[i0 + 8]
            val cg0 = if (isCloth) verts[i0 + 9] * (0.35f + tintBannerG * 0.85f) else verts[i0 + 9]
            val cb0 = if (isCloth) verts[i0 + 10] * (0.35f + tintBannerB * 0.85f) else verts[i0 + 10]

            val nx0 = verts[i0 + 3] * cy + verts[i0 + 5] * sy; val ny0 = verts[i0 + 4]; val nz0 = -verts[i0 + 3] * sy + verts[i0 + 5] * cy
            val nx1 = verts[i1 + 3] * cy + verts[i1 + 5] * sy; val ny1 = verts[i1 + 4]; val nz1 = -verts[i1 + 3] * sy + verts[i1 + 5] * cy
            val nx2 = verts[i2 + 3] * cy + verts[i2 + 5] * sy; val ny2 = verts[i2 + 4]; val nz2 = -verts[i2 + 3] * sy + verts[i2 + 5] * cy

            rasterizeTriangle(
                wx0, ly0, wz0, nx0, ny0, nz0, verts[i0 + 6], verts[i0 + 7],
                wx1, ly1, wz1, nx1, ny1, nz1, verts[i1 + 6], verts[i1 + 7],
                wx2, ly2, wz2, nx2, ny2, nz2, verts[i2 + 6], verts[i2 + 7],
                cr0, cg0, cb0, mat,
                cam, light, out, zBuf, w, h
            )
        }
    }

    private fun rasterizePropMesh(
        verts: FloatArrayList,
        indices: IntArrayList,
        cam: CameraBasis, light: StudioLightRig,
        out: IntArray, zBuf: FloatArray,
        w: Int, h: Int
    ) {
        val stride = 12 // x,y,z, nx,ny,nz, u,v, r,g,b, mat
        val triCount = indices.size / 3
        for (t in 0 until triCount) {
            val i0 = indices[t * 3] * stride
            val i1 = indices[t * 3 + 1] * stride
            val i2 = indices[t * 3 + 2] * stride
            rasterizeTriangle(
                verts[i0], verts[i0 + 1], verts[i0 + 2], verts[i0 + 3], verts[i0 + 4], verts[i0 + 5], verts[i0 + 6], verts[i0 + 7],
                verts[i1], verts[i1 + 1], verts[i1 + 2], verts[i1 + 3], verts[i1 + 4], verts[i1 + 5], verts[i1 + 6], verts[i1 + 7],
                verts[i2], verts[i2 + 1], verts[i2 + 2], verts[i2 + 3], verts[i2 + 4], verts[i2 + 5], verts[i2 + 6], verts[i2 + 7],
                verts[i0 + 8], verts[i0 + 9], verts[i0 + 10], verts[i0 + 11],
                cam, light, out, zBuf, w, h
            )
        }
    }

    private fun rasterizeTriangle(
        x0: Float, y0: Float, z0: Float, nx0: Float, ny0: Float, nz0: Float, u0: Float, v0: Float,
        x1: Float, y1: Float, z1: Float, nx1: Float, ny1: Float, nz1: Float, u1: Float, v1: Float,
        x2: Float, y2: Float, z2: Float, nx2: Float, ny2: Float, nz2: Float, u2: Float, v2: Float,
        baseR: Float, baseG: Float, baseB: Float, matLayer: Float,
        cam: CameraBasis, light: StudioLightRig,
        out: IntArray, zBuf: FloatArray, w: Int, h: Int
    ) {
        // Transform vertices into camera space
        val dx0 = x0 - cam.ex; val dy0 = y0 - cam.ey; val dz0 = z0 - cam.ez
        val cz0 = dx0 * cam.fx + dy0 * cam.fy + dz0 * cam.fz
        val dx1 = x1 - cam.ex; val dy1 = y1 - cam.ey; val dz1 = z1 - cam.ez
        val cz1 = dx1 * cam.fx + dy1 * cam.fy + dz1 * cam.fz
        val dx2 = x2 - cam.ex; val dy2 = y2 - cam.ey; val dz2 = z2 - cam.ez
        val cz2 = dx2 * cam.fx + dy2 * cam.fy + dz2 * cam.fz
        if (cz0 < 0.15f || cz1 < 0.15f || cz2 < 0.15f) return

        val cx0 = dx0 * cam.rx + dy0 * cam.ry + dz0 * cam.rz
        val cy0 = dx0 * cam.ux + dy0 * cam.uy + dz0 * cam.uz
        val cx1 = dx1 * cam.rx + dy1 * cam.ry + dz1 * cam.rz
        val cy1 = dx1 * cam.ux + dy1 * cam.uy + dz1 * cam.uz
        val cx2 = dx2 * cam.rx + dy2 * cam.ry + dz2 * cam.rz
        val cy2 = dx2 * cam.ux + dy2 * cam.uy + dz2 * cam.uz

        val sx0 = w * 0.5f + (cx0 / cz0) * cam.focalY
        val sy0 = h * 0.5f - (cy0 / cz0) * cam.focalY
        val sx1 = w * 0.5f + (cx1 / cz1) * cam.focalY
        val sy1 = h * 0.5f - (cy1 / cz1) * cam.focalY
        val sx2 = w * 0.5f + (cx2 / cz2) * cam.focalY
        val sy2 = h * 0.5f - (cy2 / cz2) * cam.focalY

        val area = (sx1 - sx0) * (sy2 - sy0) - (sx2 - sx0) * (sy1 - sy0)
        if (abs(area) < 0.2f) return
        val invArea = 1f / area

        val minX = max(0, floor(min(sx0, min(sx1, sx2))).toInt())
        val maxX = min(w - 1, ceil(max(sx0, max(sx1, sx2))).toInt())
        val minY = max(0, floor(min(sy0, min(sy1, sy2))).toInt())
        val maxY = min(h - 1, ceil(max(sy0, max(sy1, sy2))).toInt())
        if (minX > maxX || minY > maxY) return

        // Precompute view vector from triangle centroid toward camera
        val mx = (x0 + x1 + x2) * 0.3333f; val my = (y0 + y1 + y2) * 0.3333f; val mz = (z0 + z1 + z2) * 0.3333f
        var vx = cam.ex - mx; var vy = cam.ey - my; var vz = cam.ez - mz
        val vLen = sqrt(vx * vx + vy * vy + vz * vz).coerceAtLeast(1e-5f)
        vx /= vLen; vy /= vLen; vz /= vLen

        val isSkin = matLayer.roundToInt() == 11
        val matInfo = FloatArray(6)

        for (py in minY..maxY) {
            val fy = py + 0.5f
            val rowOff = py * w
            for (px in minX..maxX) {
                val fx = px + 0.5f
                val w0 = ((sx1 - fx) * (sy2 - fy) - (sx2 - fx) * (sy1 - fy)) * invArea
                val w1 = ((sx2 - fx) * (sy0 - fy) - (sx0 - fx) * (sy2 - fy)) * invArea
                val w2 = 1f - w0 - w1
                if (w0 < -0.001f || w1 < -0.001f || w2 < -0.001f) continue

                val z = w0 * cz0 + w1 * cz1 + w2 * cz2
                val idx = rowOff + px
                if (z >= zBuf[idx]) continue
                zBuf[idx] = z

                // Smoothly interpolated normal (flipped gently if backfacing double-sided capes/shields)
                var nx = w0 * nx0 + w1 * nx1 + w2 * nx2
                var ny = w0 * ny0 + w1 * ny1 + w2 * ny2
                var nz = w0 * nz0 + w1 * nz1 + w2 * nz2
                val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                nx /= nLen; ny /= nLen; nz /= nLen
                if (nx * vx + ny * vy + nz * vz < 0f) {
                    nx = -nx; ny = -ny; nz = -nz
                }

                val u = w0 * u0 + w1 * u1 + w2 * u2
                val v = w0 * v0 + w1 * v1 + w2 * v2
                shadeVertexPbr(nx, ny, nz, vx, vy, vz, baseR, baseG, baseB, u, v, matLayer, matInfo)
                val ar = matInfo[0]; val ag = matInfo[1]; val ab = matInfo[2]
                val metal = matInfo[3]; val gloss = matInfo[4]; val specAmp = matInfo[5]

                // 3-point Bannerlord studio lighting (warm golden key + cool steel fill + dramatic rim)
                val ndlKeyRaw = nx * light.kx + ny * light.ky + nz * light.kz
                val ndlKey = if (isSkin) ((ndlKeyRaw + 0.25f) / 1.25f).coerceIn(0f, 1f) else ndlKeyRaw.coerceIn(0f, 1f)
                val ndlFill = (nx * light.fx + ny * light.fy + nz * light.fz).coerceIn(0f, 1f)
                val ndlRim = (nx * light.bx + ny * light.by + nz * light.bz).coerceIn(0f, 1f)
                val ndv = (nx * vx + ny * vy + nz * vz).coerceIn(0f, 1f)
                val fresnel = (1f - ndv).pow(3.0f)
                val hemi = (ny * 0.5f + 0.5f)

                // Dual-lobe specular highlight (tight mirror core + broad soft sheen for realistic forged steel/gold)
                var hx = light.kx + vx; var hy = light.ky + vy; var hz = light.kz + vz
                val hLen = sqrt(hx * hx + hy * hy + hz * hz).coerceAtLeast(1e-5f)
                hx /= hLen; hy /= hLen; hz /= hLen
                val ndh = (nx * hx + ny * hy + nz * hz).coerceIn(0f, 1f)
                val specTight = ndh.pow(gloss) * specAmp * (0.45f + ndlKey * 0.90f)
                val specSheen = ndh.pow((gloss * 0.28f).coerceAtLeast(3f)) * specAmp * 0.22f * (0.35f + ndlKey * 0.65f)
                val spec = specTight + specSheen

                // Secondary cool sky-steel fill glint on armor, helmets & polished blades
                val fillSpec = if (metal > 0.35f) {
                    var hfx = light.fx + vx; var hfy = light.fy + vy; var hfz = light.fz + vz
                    val hfLen = sqrt(hfx * hfx + hfy * hfy + hfz * hfz).coerceAtLeast(1e-5f)
                    hfx /= hfLen; hfy /= hfLen; hfz /= hfLen
                    (nx * hfx + ny * hfy + nz * hfz).coerceIn(0f, 1f).pow(18f) * 0.32f * metal
                } else 0f

                val diffScale = 1f - metal * 0.50f
                val ambR = 0.22f + hemi * 0.15f
                val ambG = 0.20f + hemi * 0.14f
                val ambB = 0.20f + hemi * 0.18f

                val keyR = ndlKey * 1.24f
                val keyG = ndlKey * 1.07f
                val keyB = ndlKey * 0.82f

                val fillR = ndlFill * 0.20f
                val fillG = ndlFill * 0.27f
                val fillB = ndlFill * 0.40f

                val rimBase = (0.34f + ndlRim * 0.66f) * fresnel * (if (metal > 0.4f) 0.78f else 0.58f)

                val sR = (if (metal > 0.3f) ar * metal + (1f - metal) else 1f) * spec
                val sG = (if (metal > 0.3f) ag * metal + (1f - metal) else 1f) * spec
                val sB = (if (metal > 0.3f) ab * metal + (1f - metal) else 1f) * spec

                var r = ar * (ambR + (keyR + fillR) * diffScale) + sR * 1.15f + fillSpec * 0.78f + rimBase * 1.02f
                var g = ag * (ambG + (keyG + fillG) * diffScale) + sG * 1.04f + fillSpec * 0.88f + rimBase * 0.82f
                var b = ab * (ambB + (keyB + fillB) * diffScale) + sB * 0.90f + fillSpec * 1.08f + rimBase * 0.54f

                // Warm skin subsurface scatter bounce across cheek/brow shadow terminator
                if (isSkin) {
                    val sss = ((0.5f - abs(ndlKeyRaw)) * 2f).coerceIn(0f, 1f) * 0.16f
                    r += sss * 1.02f; g += sss * 0.40f; b += sss * 0.24f
                }

                // ACES-inspired filmic curve preserving deep rich blacks & radiant sunlit metal highlights
                r = ((r * (2.51f * r + 0.03f)) / (r * (2.43f * r + 0.59f) + 0.14f)).pow(0.88f).coerceIn(0f, 1f)
                g = ((g * (2.51f * g + 0.03f)) / (g * (2.43f * g + 0.59f) + 0.14f)).pow(0.88f).coerceIn(0f, 1f)
                b = ((b * (2.51f * b + 0.03f)) / (b * (2.43f * b + 0.59f) + 0.14f)).pow(0.88f).coerceIn(0f, 1f)

                out[idx] = packArgb(r, g, b)
            }
        }
    }

    private fun packArgb(r: Float, g: Float, b: Float): Int {
        val ri = (r * 255f).roundToInt().coerceIn(0, 255)
        val gi = (g * 255f).roundToInt().coerceIn(0, 255)
        val bi = (b * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    // Minimal primitive growable float/int arrays avoiding boxing overhead
    private class FloatArrayList(cap: Int = 512) {
        private var data = FloatArray(cap)
        var size = 0; private set
        fun add(v: Float) {
            if (size == data.size) data = data.copyOf(data.size * 2)
            data[size++] = v
        }
        operator fun get(i: Int): Float = data[i]
    }

    private class IntArrayList(cap: Int = 256) {
        private var data = IntArray(cap)
        var size = 0; private set
        fun add(v: Int) {
            if (size == data.size) data = data.copyOf(data.size * 2)
            data[size++] = v
        }
        operator fun get(i: Int): Int = data[i]
    }

    /** Lightweight sculpted 3D weapon & shield generator placed in portrait frame space. */
    private class PortraitPropBuilder {
        val verts = FloatArrayList(2048)
        val indices = IntArrayList(1024)

        private fun vtx(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float, r: Float, g: Float, b: Float, mat: Float): Int {
            val idx = verts.size / 12
            val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            verts.add(x); verts.add(y); verts.add(z)
            verts.add(nx / l); verts.add(ny / l); verts.add(nz / l)
            verts.add(u); verts.add(v)
            verts.add(r); verts.add(g); verts.add(b)
            verts.add(mat)
            return idx
        }

        private fun quad(a: Int, b: Int, c: Int, d: Int) {
            indices.add(a); indices.add(b); indices.add(c)
            indices.add(a); indices.add(c); indices.add(d)
        }

        private fun tri(a: Int, b: Int, c: Int) {
            indices.add(a); indices.add(b); indices.add(c)
        }

        private fun addOrientedBox(
            cx: Float, cy: Float, cz: Float,
            hx: Float, hy: Float, hz: Float,
            tiltZ: Float = 0f, tiltX: Float = 0f, yawY: Float = 0f,
            r: Float, g: Float, b: Float, mat: Float
        ) {
            val czR = cos(tiltZ); val szR = sin(tiltZ)
            val cxR = cos(tiltX); val sxR = sin(tiltX)
            val cyR = cos(yawY); val syR = sin(yawY)
            fun xform(lx: Float, ly: Float, lz: Float): Triple<Float, Float, Float> {
                val x1 = lx * czR - ly * szR
                val y1 = lx * szR + ly * czR
                val z1 = lz
                val y2 = y1 * cxR - z1 * sxR
                val z2 = y1 * sxR + z1 * cxR
                val x3 = x1 * cyR + z2 * syR
                val z3 = -x1 * syR + z2 * cyR
                return Triple(x3, y2, z3)
            }
            val faces = arrayOf(
                Triple(floatArrayOf(-hx, -hy, hz, hx, -hy, hz, hx, hy, hz, -hx, hy, hz), floatArrayOf(0f, 0f, 1f), 1f),
                Triple(floatArrayOf(hx, -hy, -hz, -hx, -hy, -hz, -hx, hy, -hz, hx, hy, -hz), floatArrayOf(0f, 0f, -1f), 1f),
                Triple(floatArrayOf(hx, -hy, hz, hx, -hy, -hz, hx, hy, -hz, hx, hy, hz), floatArrayOf(1f, 0f, 0f), 1f),
                Triple(floatArrayOf(-hx, -hy, -hz, -hx, -hy, hz, -hx, hy, hz, -hx, hy, -hz), floatArrayOf(-1f, 0f, 0f), 1f),
                Triple(floatArrayOf(-hx, hy, hz, hx, hy, hz, hx, hy, -hz, -hx, hy, -hz), floatArrayOf(0f, 1f, 0f), 1f),
                Triple(floatArrayOf(-hx, -hy, -hz, hx, -hy, -hz, hx, -hy, hz, -hx, -hy, hz), floatArrayOf(0f, -1f, 0f), 1f)
            )
            for ((pts, n, _) in faces) {
                val nn = xform(n[0], n[1], n[2])
                val i0 = xform(pts[0], pts[1], pts[2]); val a = vtx(cx + i0.first, cy + i0.second, cz + i0.third, nn.first, nn.second, nn.third, 0f, 0f, r, g, b, mat)
                val i1 = xform(pts[3], pts[4], pts[5]); val bb = vtx(cx + i1.first, cy + i1.second, cz + i1.third, nn.first, nn.second, nn.third, 1f, 0f, r, g, b, mat)
                val i2 = xform(pts[6], pts[7], pts[8]); val c = vtx(cx + i2.first, cy + i2.second, cz + i2.third, nn.first, nn.second, nn.third, 1f, 1f, r, g, b, mat)
                val i3 = xform(pts[9], pts[10], pts[11]); val d = vtx(cx + i3.first, cy + i3.second, cz + i3.third, nn.first, nn.second, nn.third, 0f, 1f, r, g, b, mat)
                quad(a, bb, c, d)
            }
        }

        fun addShield(
            cx: Float, cy: Float, cz: Float,
            radius: Float, isRound: Boolean,
            yawRad: Float, pitchRad: Float,
            faceR: Float, faceG: Float, faceB: Float,
            rimR: Float, rimG: Float, rimB: Float
        ) {
            val segs = 16
            val cyR = cos(yawRad); val syR = sin(yawRad)
            val cpR = cos(pitchRad); val spR = sin(pitchRad)
            fun xf(lx: Float, ly: Float, lz: Float): Triple<Float, Float, Float> {
                val y1 = ly * cpR - lz * spR
                val z1 = ly * spR + lz * cpR
                return Triple(cx + lx * cyR + z1 * syR, cy + y1, cz - lx * syR + z1 * cyR)
            }
            val nCenter = xf(0f, 0f, 1f)
            val nx = nCenter.first - cx; val ny = nCenter.second - cy; val nz = nCenter.third - cz
            val cPt = xf(0f, 0f, 0.045f)
            val cIdx = vtx(cPt.first, cPt.second, cPt.third, nx, ny, nz, 0.5f, 0.5f, 0.78f, 0.79f, 0.84f, PbrMaterialBank.MAT_STEEL)

            val bossRing = IntArray(segs)
            val outerRing = IntArray(segs)
            val rimRing = IntArray(segs)
            val oxArr = FloatArray(segs)
            val oyArr = FloatArray(segs)
            for (s in 0 until segs) {
                val a = s * (2f * PI.toFloat() / segs)
                var ox = cos(a) * radius
                var oy = sin(a) * radius
                if (!isRound) {
                    // Heater/kite shield taper below midline
                    if (oy < 0f) {
                        val t = (-oy / radius).coerceIn(0f, 1f)
                        ox *= (1f - t * 0.56f)
                        oy *= 1.18f
                    } else {
                        oy *= 0.82f
                    }
                }
                oxArr[s] = ox
                oyArr[s] = oy
                val bx = ox * 0.24f; val by = oy * 0.24f
                val pb = xf(bx, by, 0.032f)
                val po = xf(ox * 0.90f, oy * 0.90f, 0.012f)
                val pr = xf(ox, oy, 0.0f)
                bossRing[s] = vtx(pb.first, pb.second, pb.third, nx, ny, nz, 0.5f, 0.5f, 0.72f, 0.73f, 0.78f, PbrMaterialBank.MAT_STEEL)
                outerRing[s] = vtx(po.first, po.second, po.third, nx, ny, nz, 0.5f + cos(a) * 0.45f, 0.5f + sin(a) * 0.45f, faceR, faceG, faceB, PbrMaterialBank.MAT_WOOD_LEATHER)
                rimRing[s] = vtx(pr.first, pr.second, pr.third, nx, ny, nz, 0.5f + cos(a) * 0.5f, 0.5f + sin(a) * 0.5f, rimR, rimG, rimB, PbrMaterialBank.MAT_STEEL)
            }
            for (s in 0 until segs) {
                val sn = (s + 1) % segs
                tri(cIdx, bossRing[s], bossRing[sn])
                quad(bossRing[s], outerRing[s], outerRing[sn], bossRing[sn])
                quad(outerRing[s], rimRing[s], rimRing[sn], outerRing[sn])
                if (s % 2 == 0) {
                    val rp = xf(oxArr[s] * 0.94f, oyArr[s] * 0.94f, 0.022f)
                    addOrientedBox(rp.first, rp.second, rp.third, 0.011f, 0.011f, 0.008f, yawY = yawRad, r = 0.92f, g = 0.78f, b = 0.36f, mat = PbrMaterialBank.MAT_GOLD)
                }
            }
            // Raised brass/steel conical umbo rivet boss finial
            val tipPt = xf(0f, 0f, 0.064f)
            addOrientedBox(tipPt.first, tipPt.second, tipPt.third, 0.020f, 0.020f, 0.022f, yawY = yawRad, r = 0.92f, g = 0.93f, b = 0.96f, mat = PbrMaterialBank.MAT_STEEL)
        }

        fun addSword(cx: Float, cy: Float, cz: Float, tiltZ: Float, bladeLen: Float, bladeW: Float) {
            // Gleaming steel blade + central fuller ridge + golden crossguard + leather grip + brass ferrule & pommel
            val sinT = -sin(tiltZ); val cosT = cos(tiltZ)
            addOrientedBox(cx + sinT * bladeLen * 0.45f, cy + cosT * bladeLen * 0.45f, cz, bladeW, bladeLen * 0.5f, 0.008f, tiltZ = tiltZ, r = 0.88f, g = 0.90f, b = 0.95f, mat = PbrMaterialBank.MAT_STEEL)
            addOrientedBox(cx + sinT * bladeLen * 0.40f, cy + cosT * bladeLen * 0.40f, cz + 0.007f, bladeW * 0.28f, bladeLen * 0.36f, 0.004f, tiltZ = tiltZ, r = 0.58f, g = 0.62f, b = 0.68f, mat = PbrMaterialBank.MAT_DARK_IRON)
            addOrientedBox(cx, cy, cz, 0.115f, 0.019f, 0.018f, tiltZ = tiltZ, r = 0.90f, g = 0.72f, b = 0.30f, mat = PbrMaterialBank.MAT_GOLD)
            addOrientedBox(cx - sinT * 0.018f, cy - cosT * 0.018f, cz, 0.022f, 0.014f, 0.021f, tiltZ = tiltZ, r = 0.92f, g = 0.74f, b = 0.32f, mat = PbrMaterialBank.MAT_GOLD)
            addOrientedBox(cx - sinT * 0.11f, cy - cosT * 0.11f, cz, 0.017f, 0.095f, 0.017f, tiltZ = tiltZ, r = 0.34f, g = 0.20f, b = 0.12f, mat = PbrMaterialBank.MAT_LEATHER)
            addOrientedBox(cx - sinT * 0.22f, cy - cosT * 0.22f, cz, 0.032f, 0.028f, 0.022f, tiltZ = tiltZ, r = 0.92f, g = 0.74f, b = 0.32f, mat = PbrMaterialBank.MAT_GOLD)
        }

        fun addBattleAxe(cx: Float, cy: Float, cz: Float, tiltZ: Float) {
            val sinT = -sin(tiltZ); val cosT = cos(tiltZ)
            addOrientedBox(cx, cy, cz, 0.022f, 0.52f, 0.022f, tiltZ = tiltZ, r = 0.44f, g = 0.28f, b = 0.15f, mat = PbrMaterialBank.MAT_WOOD_LEATHER)
            // Forged steel blade + beveled cutting edge + rear spike poll + iron langet straps
            addOrientedBox(cx + sinT * 0.30f + cosT * 0.085f, cy + cosT * 0.30f - sinT * 0.085f, cz, 0.135f, 0.115f, 0.012f, tiltZ = tiltZ - 0.14f, r = 0.80f, g = 0.82f, b = 0.87f, mat = PbrMaterialBank.MAT_STEEL)
            addOrientedBox(cx + sinT * 0.30f + cosT * 0.195f, cy + cosT * 0.30f - sinT * 0.195f, cz, 0.026f, 0.125f, 0.008f, tiltZ = tiltZ - 0.14f, r = 0.95f, g = 0.96f, b = 0.99f, mat = PbrMaterialBank.MAT_STEEL)
            addOrientedBox(cx + sinT * 0.30f - cosT * 0.068f, cy + cosT * 0.30f + sinT * 0.068f, cz, 0.056f, 0.022f, 0.012f, tiltZ = tiltZ, r = 0.72f, g = 0.75f, b = 0.80f, mat = PbrMaterialBank.MAT_DARK_IRON)
            addOrientedBox(cx + sinT * 0.18f, cy + cosT * 0.18f, cz, 0.026f, 0.10f, 0.025f, tiltZ = tiltZ, r = 0.56f, g = 0.58f, b = 0.62f, mat = PbrMaterialBank.MAT_DARK_IRON)
            addOrientedBox(cx + sinT * 0.48f, cy + cosT * 0.48f, cz, 0.028f, 0.028f, 0.026f, tiltZ = tiltZ, r = 0.88f, g = 0.72f, b = 0.32f, mat = PbrMaterialBank.MAT_GOLD)
        }

        fun addPolearm(cx: Float, cy: Float, cz: Float, tiltZ: Float, tiltX: Float, heavy: Boolean, bannerTip: Boolean, banR: Float, banG: Float, banB: Float) {
            addOrientedBox(cx, cy, cz, 0.020f, 0.78f, 0.020f, tiltZ = tiltZ, tiltX = tiltX, r = 0.46f, g = 0.30f, b = 0.16f, mat = PbrMaterialBank.MAT_WOOD_LEATHER)
            val headW = if (heavy) 0.068f else 0.044f
            val tx = cx - sin(tiltZ) * 0.48f
            val ty = cy + cos(tiltZ) * 0.48f
            val tz = cz + sin(tiltX) * 0.48f
            // Brass socket collar + forged spearhead/halberd + boar lugs
            addOrientedBox(cx - sin(tiltZ) * 0.34f, cy + cos(tiltZ) * 0.34f, cz + sin(tiltX) * 0.34f, 0.028f, 0.032f, 0.028f, tiltZ = tiltZ, tiltX = tiltX, r = 0.90f, g = 0.72f, b = 0.30f, mat = PbrMaterialBank.MAT_GOLD)
            addOrientedBox(tx, ty, tz, headW, 0.17f, 0.010f, tiltZ = tiltZ, tiltX = tiltX, r = 0.90f, g = 0.92f, b = 0.96f, mat = PbrMaterialBank.MAT_STEEL)
            addOrientedBox(cx - sin(tiltZ) * 0.39f, cy + cos(tiltZ) * 0.39f, cz + sin(tiltX) * 0.39f, headW * 1.45f, 0.016f, 0.012f, tiltZ = tiltZ, tiltX = tiltX, r = 0.74f, g = 0.76f, b = 0.82f, mat = PbrMaterialBank.MAT_DARK_IRON)
            if (bannerTip) {
                addOrientedBox(tx - 0.065f, ty - 0.15f, cz + 0.04f, 0.088f, 0.145f, 0.008f, tiltZ = tiltZ + 0.25f, r = banR, g = banG, b = banB, mat = PbrMaterialBank.MAT_CLOTH)
                addOrientedBox(tx - 0.092f, ty - 0.22f, cz + 0.045f, 0.056f, 0.020f, 0.009f, tiltZ = tiltZ + 0.25f, r = 0.92f, g = 0.76f, b = 0.34f, mat = PbrMaterialBank.MAT_GOLD)
            }
        }

        fun addBow(cx: Float, cy: Float, cz: Float, yawRad: Float, tiltRad: Float) {
            val segs = 12
            val cyR = cos(yawRad); val syR = sin(yawRad)
            for (i in 0 until segs) {
                val t0 = -1f + 2f * (i.toFloat() / segs)
                val t1 = -1f + 2f * ((i + 1).toFloat() / segs)
                val x0 = -0.14f * (1f - t0 * t0) - 0.05f * sin(t0 * PI.toFloat()).pow(2)
                val x1 = -0.14f * (1f - t1 * t1) - 0.05f * sin(t1 * PI.toFloat()).pow(2)
                val y0 = t0 * 0.46f; val y1 = t1 * 0.46f
                val mx = (x0 + x1) * 0.5f; val my = (y0 + y1) * 0.5f
                val segAng = atan2(y1 - y0, x1 - x0) - PI.toFloat() * 0.5f + tiltRad
                val wx = cx + mx * cyR
                val wz = cz - mx * syR
                val isHornTip = i == 0 || i == segs - 1
                addOrientedBox(
                    wx, cy + my, wz, 0.016f, 0.052f, 0.016f, tiltZ = segAng, yawY = yawRad,
                    r = if (isHornTip) 0.88f else 0.50f,
                    g = if (isHornTip) 0.82f else 0.34f,
                    b = if (isHornTip) 0.66f else 0.18f,
                    mat = if (isHornTip) PbrMaterialBank.MAT_GOLD else PbrMaterialBank.MAT_WOOD_LEATHER
                )
            }
            // Bowstring
            addOrientedBox(cx + 0.02f, cy, cz, 0.004f, 0.45f, 0.004f, tiltZ = tiltRad, yawY = yawRad, r = 0.90f, g = 0.86f, b = 0.78f, mat = PbrMaterialBank.MAT_CLOTH)
        }

        fun addCrossbow(cx: Float, cy: Float, cz: Float, yawRad: Float) {
            // Wooden tiller stock + brass trigger nut + curved steel prod + iron stirrup + gleaming bolt tip
            addOrientedBox(cx, cy, cz, 0.026f, 0.032f, 0.28f, yawY = yawRad, tiltX = -0.18f, r = 0.48f, g = 0.30f, b = 0.16f, mat = PbrMaterialBank.MAT_WOOD_LEATHER)
            addOrientedBox(cx, cy + 0.024f, cz - 0.04f, 0.020f, 0.016f, 0.024f, yawY = yawRad, tiltX = -0.18f, r = 0.90f, g = 0.72f, b = 0.32f, mat = PbrMaterialBank.MAT_GOLD)
            addOrientedBox(cx, cy + 0.04f, cz + 0.16f, 0.28f, 0.018f, 0.018f, yawY = yawRad, tiltZ = 0.14f, r = 0.82f, g = 0.84f, b = 0.90f, mat = PbrMaterialBank.MAT_STEEL)
            addOrientedBox(cx, cy + 0.06f, cz + 0.24f, 0.014f, 0.014f, 0.14f, yawY = yawRad, tiltX = -0.18f, r = 0.92f, g = 0.94f, b = 0.98f, mat = PbrMaterialBank.MAT_STEEL)
            addOrientedBox(cx, cy + 0.045f, cz + 0.29f, 0.046f, 0.010f, 0.010f, yawY = yawRad, tiltX = -0.18f, r = 0.66f, g = 0.69f, b = 0.74f, mat = PbrMaterialBank.MAT_DARK_IRON)
        }
    }
}
