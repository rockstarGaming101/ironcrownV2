package com.example.ui.render3d

import kotlin.math.*

/**
 * Detailed anatomical sculpting routines for all 19 historical helmet styles, 10 crests,
 * facial hair, 8 pauldron styles, back accessories, belt/scabbard/pteruges gear,
 * and dedicated faction horse barding & tack.
 */
internal object UnitSculptorDetails {

    private val M_STEEL = PbrMaterialBank.MAT_STEEL
    private val M_MAIL = PbrMaterialBank.MAT_CHAINMAIL
    private val M_IRON = PbrMaterialBank.MAT_DARK_IRON
    private val M_LAMELLAR = PbrMaterialBank.MAT_LAMELLAR
    private val M_LEATHER = PbrMaterialBank.MAT_LEATHER
    private val M_CLOTH = PbrMaterialBank.MAT_CLOTH
    private val M_GOLD = PbrMaterialBank.MAT_GOLD
    private val M_WOOD = PbrMaterialBank.MAT_WOOD_LEATHER
    private val M_HORSEHAIR = PbrMaterialBank.MAT_HORSEHAIR

    fun addFaceAndHair(
        mb: MedievalCharacterSculptor.MeshBuilder,
        spec: TroopModelSpec,
        hx: Float, hy: Float, hz: Float,
        jHead: Int
    ) {
        val hR = spec.hairR; val hG = spec.hairG; val hB = spec.hairB
        // Mask veil for desert raiders / cataphracts / bandits
        if (spec.hasMaskVeil && spec.helmet != HelmetStyle.CATAPHRACT_MASKED) {
            mb.addLoft(rings = 4, segs = 12, matLayer = M_CLOTH, cr = spec.clothR * 0.85f, cg = spec.clothG * 0.85f, cb = spec.clothB * 0.82f, capBottom = false, capTop = false) { t, a, out ->
                val ca = cos(a); val sa = sin(a)
                val rx = 0.106f + (1f - t) * 0.008f
                val rz = 0.118f + (if (sa > 0f) 0.012f else 0f)
                out.x = hx + ca * rx
                out.y = hy - 0.115f + t * 0.115f
                out.z = hz + sa * rz
                out.nx = ca; out.ny = -0.15f; out.nz = sa
                out.ao = 0.84f + t * 0.10f
                out.j0 = jHead; out.w0 = 1f
            }
            return
        }

        // Facial hair sculpted cleanly over jaw/chin
        when (spec.face) {
            FaceStyle.FULL_BEARD, FaceStyle.LONG_BEARD_BRAID -> {
                val len = if (spec.face == FaceStyle.LONG_BEARD_BRAID) 0.19f else 0.11f
                mb.addLoft(rings = 6, segs = 12, matLayer = M_HORSEHAIR, cr = hR, cg = hG, cb = hB) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val taper = (1f - t * (if (spec.face == FaceStyle.LONG_BEARD_BRAID) 0.60f else 0.36f)).coerceAtLeast(0.25f)
                    val arc = (a / (PI.toFloat() * 2f) - 0.5f) * PI.toFloat() * 0.94f
                    val strandRipple = sin(arc * 7f) * 0.0045f * t
                    out.x = hx + sin(arc) * 0.084f * taper
                    out.y = hy - 0.028f - t * len
                    out.z = hz + cos(arc) * (0.105f * (0.85f + 0.25f * sin(t * PI.toFloat())) + strandRipple) + sa * 0.018f
                    out.nx = sin(arc) * 0.6f; out.ny = -0.35f; out.nz = cos(arc)
                    out.ao = 0.78f + (1f - t) * 0.18f + sin(arc * 7f) * 0.05f
                    out.j0 = jHead; out.w0 = 1f
                }
                // Connected sculpted sideburn cheek locks framing jaw cleanly
                for (side in intArrayOf(-1, 1)) {
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(hx + side * 0.088f, hy + 0.025f, hz + 0.036f),
                        MedievalCharacterSculptor.Vec3(hx + side * 0.068f, hy - 0.058f, hz + 0.068f),
                        0.015f, 0.010f, 0.013f, 0.009f,
                        jHead, jHead, M_HORSEHAIR, hR * 0.94f, hG * 0.94f, hB * 0.94f, rings = 2, segs = 6
                    )
                }
                // Forged bronze/gold beard clasp beads on braided veteran & Norse beards
                if (spec.face == FaceStyle.LONG_BEARD_BRAID) {
                    mb.addSculptedDome(
                        hx, hy - 0.135f, hz + 0.104f,
                        0.024f, 0.014f, 0.022f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                        3, 8, jHead, M_GOLD, spec.accentR, spec.accentG, spec.accentB
                    )
                    mb.addSculptedDome(
                        hx, hy - 0.185f, hz + 0.098f,
                        0.020f, 0.016f, 0.020f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                        3, 8, jHead, M_GOLD, spec.accentR, spec.accentG, spec.accentB
                    )
                }
            }
            FaceStyle.BRAIDED_MUSTACHE -> {
                for (side in intArrayOf(-1, 1)) {
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(hx + side * 0.01f, hy - 0.025f, hz + 0.112f),
                        MedievalCharacterSculptor.Vec3(hx + side * 0.072f, hy - 0.082f, hz + 0.095f),
                        0.016f, 0.014f, 0.008f, 0.008f,
                        jHead, jHead, M_HORSEHAIR, hR, hG, hB, rings = 3, segs = 6
                    )
                    mb.addSculptedDome(
                        hx + side * 0.070f, hy - 0.078f, hz + 0.096f,
                        0.011f, 0.011f, 0.011f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                        2, 6, jHead, M_GOLD, spec.accentR, spec.accentG, spec.accentB
                    )
                }
            }
            FaceStyle.BEARD_TRIM -> {
                mb.addSculptedDome(hx, hy - 0.068f, hz + 0.02f, 0.088f, 0.068f, 0.098f, -1.2f, 0.25f, -1.35f, 1.35f, 4, 10, jHead, M_HORSEHAIR, hR, hG, hB)
            }
            FaceStyle.STUBBLE -> {
                mb.addSculptedDome(hx, hy - 0.065f, hz + 0.018f, 0.084f, 0.056f, 0.094f, -1.1f, 0.1f, -1.25f, 1.25f, 3, 8, jHead, M_HORSEHAIR, hR * 0.85f + spec.skinR * 0.15f, hG * 0.85f + spec.skinG * 0.15f, hB * 0.85f + spec.skinB * 0.15f)
            }
            FaceStyle.CLEAN -> Unit
        }

        // Flowing long hair down back of head/neck with bronze tie ring clasp on long hair
        if (spec.hasLongHair || spec.helmet == HelmetStyle.NONE_HAIR) {
            mb.addLoft(rings = 6, segs = 12, matLayer = M_HORSEHAIR, cr = hR, cg = hG, cb = hB) { t, a, out ->
                val arc = PI.toFloat() * 0.72f + (a / (PI.toFloat() * 2f)) * (PI.toFloat() * 1.56f)
                val flare = 0.112f + t * 0.032f
                val wave = sin(arc * 6f) * 0.005f * t
                out.x = hx + sin(arc) * (flare + wave)
                out.y = hy + 0.09f - t * (if (spec.hasLongHair) 0.27f else 0.18f)
                out.z = hz + cos(arc) * (0.118f + t * 0.025f + wave)
                out.nx = sin(arc); out.ny = -0.15f; out.nz = cos(arc)
                out.ao = 0.84f - t * 0.14f + sin(arc * 6f) * 0.04f
                out.j0 = jHead; out.w0 = 1f
            }
            if (spec.hasLongHair) {
                mb.addSculptedDome(
                    hx, hy - 0.06f, hz - 0.128f,
                    0.022f, 0.016f, 0.018f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                    2, 8, jHead, M_GOLD, spec.accentR * 0.90f, spec.accentG * 0.84f, spec.accentB * 0.64f
                )
            }
        }
    }

    fun addHelmet(
        mb: MedievalCharacterSculptor.MeshBuilder,
        spec: TroopModelSpec,
        hx: Float, hy: Float, hz: Float,
        jHead: Int
    ) {
        val mR = spec.metalR; val mG = spec.metalG; val mB = spec.metalB
        val cR = spec.clothR; val cG = spec.clothG; val cB = spec.clothB
        val aR = spec.accentR; val aG = spec.accentG; val aB = spec.accentB
        val lR = spec.leatherR; val lG = spec.leatherG; val lB = spec.leatherB
        val s = spec.buildScale.coerceIn(0.95f, 1.08f)

        when (spec.helmet) {
            HelmetStyle.NONE_HAIR -> {
                // Full sculpted scalp cap of hair
                mb.addSculptedDome(hx, hy + 0.035f, hz - 0.006f, 0.108f, 0.122f, 0.118f, -0.05f, 1.54f, 0f, PI.toFloat() * 2f, 5, 12, jHead, M_HORSEHAIR, spec.hairR, spec.hairG, spec.hairB)
            }
            HelmetStyle.BANDIT_SCARF -> {
                // Tightly wrapped head scarf / keffiyeh with braided agal cord & trailing rear tail
                mb.addLoft(rings = 6, segs = 16, matLayer = M_CLOTH, cr = cR * 0.90f, cg = cG * 0.90f, cb = cB * 0.88f) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val r = 0.118f + sin(t * PI.toFloat()) * 0.018f
                    out.x = hx + ca * r
                    out.y = hy + 0.015f + t * 0.115f
                    out.z = hz + sa * (r * 1.06f) - t * 0.028f
                    out.nx = ca; out.ny = t * 0.6f; out.nz = sa
                    out.ao = 0.88f + sin(a * 4f) * 0.05f
                    out.j0 = jHead; out.w0 = 1f
                }
                mb.addTrimBand(hy + 0.072f, 0.014f, 0.130f, 0.138f, jHead, jHead, 0f, M_LEATHER, lR * 0.56f, lG * 0.46f, lB * 0.36f, segs = 14)
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx + 0.03f, hy + 0.045f, hz - 0.12f),
                    MedievalCharacterSculptor.Vec3(hx + 0.07f, hy - 0.12f, hz - 0.19f),
                    0.034f, 0.012f, 0.018f, 0.008f,
                    jHead, jHead, M_CLOTH, cR * 0.84f, cG * 0.84f, cB * 0.82f, rings = 3, segs = 6
                )
            }
            HelmetStyle.COIF_HOOD -> {
                // Padded medieval archer's chaperon/coif hood with drooping tail, brow hem & throat tie cord
                mb.addSculptedDome(hx, hy + 0.03f, hz - 0.005f, 0.118f, 0.136f, 0.126f, -0.22f, 1.54f, 0f, PI.toFloat() * 2f, 6, 16, jHead, M_CLOTH, cR, cG, cB)
                mb.addTrimBand(hy + 0.035f, 0.012f, 0.121f, 0.128f, jHead, jHead, 0f, M_LEATHER, lR * 0.72f, lG * 0.66f, lB * 0.58f, segs = 14)
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.11f, hz - 0.09f),
                    MedievalCharacterSculptor.Vec3(hx, hy - 0.05f, hz - 0.21f),
                    0.068f, 0.062f, 0.022f, 0.018f,
                    jHead, jHead, M_CLOTH, cR * 0.90f, cG * 0.90f, cB * 0.90f, rings = 4, segs = 8
                )
                mb.addSculptedDome(hx, hy - 0.09f, hz + 0.088f, 0.014f, 0.014f, 0.010f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jHead, M_GOLD, aR * 0.84f, aG * 0.78f, aB * 0.60f)
            }
            HelmetStyle.FUR_CAP -> {
                // Thick Northern/Steppe fur-brimmed conical cap with forged iron apex boss & leather brow strap
                mb.addSculptedDome(hx, hy + 0.04f, hz, 0.114f, 0.145f, 0.120f, 0.0f, 1.54f, 0f, PI.toFloat() * 2f, 6, 14, jHead, M_CLOTH, cR * 0.88f, cG * 0.84f, cB * 0.78f)
                mb.addSculptedDome(hx, hy + 0.175f, hz, 0.032f, 0.022f, 0.032f, -0.4f, 1.4f, 0f, PI.toFloat() * 2f, 3, 8, jHead, M_IRON, mR * 0.82f, mG * 0.82f, mB * 0.86f)
                mb.addLoft(rings = 4, segs = 16, matLayer = M_HORSEHAIR, cr = 0.44f, cg = 0.36f, cb = 0.28f) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val swell = 0.126f + sin(t * PI.toFloat()) * 0.024f + sin(a * 8f) * 0.009f
                    out.x = hx + ca * swell
                    out.y = hy + 0.015f + t * 0.078f
                    out.z = hz + sa * (swell * 1.04f)
                    out.nx = ca; out.ny = 0.18f; out.nz = sa
                    out.ao = 0.84f + sin(a * 8f) * 0.07f
                    out.j0 = jHead; out.w0 = 1f
                }
                mb.addTrimBand(hy + 0.068f, 0.010f, 0.132f, 0.138f, jHead, jHead, 0f, M_LEATHER, lR * 0.72f, lG * 0.64f, lB * 0.56f, segs = 14)
            }
            HelmetStyle.TARTAN_HOOD -> {
                // Highland wool hood with brow leather band, Celtic bronze forehead brooch & rear tail
                mb.addSculptedDome(hx, hy + 0.03f, hz, 0.120f, 0.138f, 0.126f, -0.18f, 1.54f, 0f, PI.toFloat() * 2f, 6, 16, jHead, M_CLOTH, cR, cG, cB)
                mb.addLoft(rings = 2, segs = 14, matLayer = M_LEATHER, cr = lR, cg = lG, cb = lB, capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    out.x = hx + ca * 0.122f
                    out.y = hy + 0.04f + t * 0.028f
                    out.z = hz + sa * 0.128f
                    out.nx = ca; out.ny = 0.1f; out.nz = sa; out.ao = 0.90f
                    out.j0 = jHead; out.w0 = 1f
                }
                mb.addSculptedDome(hx, hy + 0.056f, hz + 0.132f, 0.018f, 0.018f, 0.010f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jHead, M_GOLD, aR, aG, aB)
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.10f, hz - 0.10f),
                    MedievalCharacterSculptor.Vec3(hx, hy - 0.04f, hz - 0.21f),
                    0.058f, 0.046f, 0.018f, 0.014f,
                    jHead, jHead, M_CLOTH, cR * 0.90f, cG * 0.90f, cB * 0.88f, rings = 3, segs = 8
                )
            }
            HelmetStyle.SPANGEN_CAP -> {
                // Conical iron spangenhelm with forged spangen ribs, riveted brow band & nasal bar
                mb.addSculptedDome(hx, hy + 0.04f, hz, 0.116f, 0.148f, 0.122f, -0.04f, 1.54f, 0f, PI.toFloat() * 2f, 7, 16, jHead, M_IRON, mR * 0.80f, mG * 0.80f, mB * 0.82f, ridgeZ = 0.12f)
                mb.addLoft(rings = 3, segs = 16, matLayer = M_GOLD, cr = aR * 0.78f, cg = aG * 0.74f, cb = aB * 0.62f, capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val swell = 0.120f + sin(t * PI.toFloat()) * 0.005f
                    out.x = hx + ca * swell
                    out.y = hy + 0.036f + t * 0.024f
                    out.z = hz + sa * (swell * 1.05f)
                    out.nx = ca; out.ny = (t - 0.5f) * 0.6f; out.nz = sa; out.ao = 0.88f + 0.12f * sin(t * PI.toFloat())
                    out.j0 = jHead; out.w0 = 1f
                }
                mb.addRivetRing(hx, hy + 0.048f, hz, 0.124f, 0.130f, 12, 0.0055f, jHead, M_GOLD, aR * 0.9f, aG * 0.82f, aB * 0.62f)
                // Four forged cross-spangen strips meeting at apex
                for (i in 0 until 4) {
                    val ang = i * PI.toFloat() * 0.5f
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(hx + cos(ang) * 0.118f, hy + 0.048f, hz + sin(ang) * 0.124f),
                        MedievalCharacterSculptor.Vec3(hx, hy + 0.188f, hz),
                        0.011f, 0.006f, 0.008f, 0.005f,
                        jHead, jHead, M_STEEL, mR * 0.92f, mG * 0.92f, mB * 0.94f, rings = 3, segs = 6
                    )
                }
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.055f, hz + 0.124f),
                    MedievalCharacterSculptor.Vec3(hx, hy - 0.028f, hz + 0.134f),
                    0.015f, 0.008f, 0.012f, 0.007f,
                    jHead, jHead, M_IRON, mR * 0.84f, mG * 0.84f, mB * 0.86f, rings = 2, segs = 6
                )
                addMailAventail(mb, hx, hy + 0.036f, hz, jHead, 0.122f, 0.128f, 0.155f)
            }
            HelmetStyle.KETTLE_HAT -> {
                // Classic wide-brimmed 14th-century infantry kettle-hat with forged medial comb & riveted brim
                mb.addSculptedDome(hx, hy + 0.04f, hz, 0.118f, 0.144f, 0.126f, -0.04f, 1.54f, 0f, PI.toFloat() * 2f, 7, 18, jHead, M_STEEL, mR, mG, mB, ridgeZ = 0.20f)
                mb.addLoft(rings = 4, segs = 20, matLayer = M_STEEL, cr = mR * 0.92f, cg = mG * 0.92f, cb = mB * 0.94f, capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val r = 0.116f + t * 0.108f
                    val lip = if (t > 0.85f) -0.006f else 0f
                    out.x = hx + ca * r
                    out.y = hy + 0.036f - t * 0.052f + lip
                    out.z = hz + sa * (r * 1.07f)
                    out.nx = ca * 0.38f; out.ny = 0.92f; out.nz = sa * 0.38f
                    out.ao = 0.92f - t * 0.14f; out.j0 = jHead; out.w0 = 1f
                }
                // Riveted iron brow band & brim rivets + medial ridge comb
                mb.addRivetRing(hx, hy + 0.038f, hz, 0.126f, 0.134f, 14, 0.005f, jHead, M_GOLD, aR * 0.82f, aG * 0.76f, aB * 0.60f)
                mb.addRivetRing(hx, hy - 0.010f, hz, 0.214f, 0.229f, 16, 0.0045f, jHead, M_IRON, mR * 0.6f, mG * 0.6f, mB * 0.64f)
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.182f, hz + 0.08f),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.182f, hz - 0.08f),
                    0.010f, 0.018f, 0.010f, 0.018f,
                    jHead, jHead, M_STEEL, mR * 1.05f, mG * 1.05f, mB * 1.08f, rings = 3, segs = 6
                )
            }
            HelmetStyle.SALLET -> {
                // Swept Gothic sallet with elongated fluted lobster-tail neck guard & brass brow rivets
                mb.addSculptedDome(hx, hy + 0.035f, hz, 0.122f, 0.150f, 0.130f, -0.26f, 1.54f, 0f, PI.toFloat() * 2f, 7, 18, jHead, M_STEEL, mR, mG, mB, ridgeZ = 0.26f)
                // Raised medial comb
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.186f, hz + 0.01f),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.095f, hz - 0.11f),
                    0.012f, 0.018f, 0.010f, 0.012f,
                    jHead, jHead, M_STEEL, mR * 1.06f, mG * 1.06f, mB * 1.08f, rings = 3, segs = 6
                )
                // Dark visor slit
                mb.addSculptedDome(hx, hy + 0.032f, hz + 0.126f, 0.088f, 0.012f, 0.014f, -0.5f, 0.5f, -1.1f, 1.1f, 2, 8, jHead, M_IRON, 0.08f, 0.08f, 0.10f)
                mb.addRivetRing(hx, hy + 0.046f, hz, 0.128f, 0.136f, 10, 0.005f, jHead, M_GOLD, aR, aG, aB, startAngle = -0.2f, endAngle = PI.toFloat() + 0.2f)
                // Swept rear articulated tail lames with brass articulation rivets & leather chin strap
                mb.addLoft(rings = 5, segs = 14, matLayer = M_STEEL, cr = mR * 0.94f, cg = mG * 0.94f, cb = mB * 0.98f, capBottom = false, capTop = false) { t, a, out ->
                    val arc = PI.toFloat() * 0.58f + (a / (PI.toFloat() * 2f)) * (PI.toFloat() * 0.84f)
                    val rx = 0.122f + t * 0.028f
                    val lame = sin(t * PI.toFloat() * 4f) * 0.0045f
                    out.x = hx + sin(arc) * rx
                    out.y = hy - 0.01f - t * 0.105f
                    out.z = hz - 0.08f - t * 0.128f + cos(arc) * 0.06f + lame
                    out.nx = sin(arc) * 0.5f; out.ny = 0.45f; out.nz = -0.75f
                    out.ao = 0.88f - t * 0.14f + lame * 10f; out.j0 = jHead; out.w0 = 1f
                }
                mb.addRivetRing(hx, hy - 0.085f, hz - 0.075f, 0.144f, 0.130f, 6, 0.0048f, jHead, M_GOLD, aR, aG, aB, startAngle = PI.toFloat() * 0.65f, endAngle = PI.toFloat() * 1.35f)
                for (side in intArrayOf(-1, 1)) {
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(hx + side * 0.114f, hy - 0.01f, hz + 0.015f),
                        MedievalCharacterSculptor.Vec3(hx + side * 0.032f, hy - 0.098f, hz + 0.056f),
                        0.008f, 0.005f, 0.008f, 0.005f,
                        jHead, jHead, M_LEATHER, lR * 0.72f, lG * 0.68f, lB * 0.62f, rings = 2, segs = 5
                    )
                }
            }
            HelmetStyle.HOUNSKULL_BASCINET -> {
                // Iconic pointed knightly Hounskull (pig-face) bascinet + brass brow rim & vervelles
                mb.addSculptedDome(hx, hy + 0.035f, hz, 0.124f * s, 0.172f, 0.132f * s, -0.36f, 1.54f, 0f, PI.toFloat() * 2f, 8, 18, jHead, M_STEEL, mR, mG, mB, ridgeZ = 0.26f)
                // Brass vervelle brow band + rivets for mail aventail attachment
                mb.addLoft(rings = 2, segs = 16, matLayer = M_GOLD, cr = aR * 0.92f, cg = aG * 0.86f, cb = aB * 0.72f, capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    out.x = hx + ca * (0.126f * s)
                    out.y = hy + 0.018f + t * 0.018f
                    out.z = hz + sa * (0.134f * s)
                    out.nx = ca; out.ny = 0.1f; out.nz = sa; out.ao = 0.94f
                    out.j0 = jHead; out.w0 = 1f
                }
                mb.addRivetRing(hx, hy + 0.026f, hz, 0.130f * s, 0.138f * s, 14, 0.0052f, jHead, M_GOLD, aR, aG, aB)
                // Pointed snout visor with dark sight slits
                mb.addLoft(rings = 5, segs = 12, matLayer = M_STEEL, cr = mR * 1.02f, cg = mG * 1.02f, cb = mB * 1.04f) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val taper = (1f - t * 0.86f).coerceAtLeast(0.06f)
                    val keel = abs(ca).pow(3f) * 0.006f
                    out.x = hx + ca * (0.108f * taper + keel)
                    out.y = hy + 0.012f + sa * 0.074f * taper - t * 0.028f
                    out.z = hz + 0.095f + t * 0.126f
                    out.nx = ca * 0.8f; out.ny = sa * 0.8f; out.nz = 0.6f
                    out.ao = 0.86f + t * 0.14f; out.j0 = jHead; out.w0 = 1f
                }
                for (side in intArrayOf(-1, 1)) {
                    mb.addSculptedDome(hx + side * 0.036f, hy + 0.036f, hz + 0.134f, 0.024f, 0.007f, 0.010f, -0.5f, 0.5f, -0.9f, 0.9f, 2, 5, jHead, M_IRON, 0.08f, 0.08f, 0.10f)
                }
                // Pivoting brass temple hinges
                for (side in intArrayOf(-1, 1)) {
                    mb.addSculptedDome(hx + side * 0.128f * s, hy + 0.028f, hz + 0.018f, 0.015f, 0.015f, 0.015f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 3, 8, jHead, M_GOLD, aR, aG, aB)
                }
                addMailAventail(mb, hx, hy + 0.018f, hz, jHead, 0.130f * s, 0.136f * s, 0.165f)
            }
            HelmetStyle.GREAT_HELM_CREST -> {
                // Flat-topped Crusader / Tournament Great Helm with brass cross reinforcing bars & rivets
                mb.addLoft(rings = 7, segs = 18, matLayer = M_STEEL, cr = mR, cg = mG, cb = mB) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val rx = (0.128f - t * 0.008f) * s
                    val rz = (0.142f - t * 0.006f) * s + (if (sa > 0.3f) 0.022f * sa else 0f)
                    val browLip = if (t in 0.48f..0.56f && sa > 0.2f) 0.008f else 0f
                    out.x = hx + ca * rx
                    out.y = hy - 0.105f + t * 0.305f
                    out.z = hz + sa * (rz + browLip)
                    out.nx = ca; out.ny = if (t > 0.92f) 0.5f else 0f; out.nz = sa
                    out.ao = 0.82f + 0.18f * t; out.j0 = jHead; out.w0 = 1f
                }
                mb.addRivetRing(hx, hy - 0.075f, hz, 0.130f * s, 0.144f * s, 14, 0.005f, jHead, M_GOLD, aR, aG, aB)
                mb.addRivetRing(hx, hy + 0.175f, hz, 0.122f * s, 0.136f * s, 12, 0.005f, jHead, M_GOLD, aR, aG, aB)
                // Dark recessed eye-slit band
                mb.addSculptedDome(hx, hy + 0.052f, hz + 0.144f, 0.094f, 0.015f, 0.016f, -0.5f, 0.5f, -1.2f, 1.2f, 2, 8, jHead, M_IRON, 0.08f, 0.08f, 0.10f)
                // Brass vertical & horizontal face cross + breathing holes ring
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy - 0.08f, hz + 0.158f),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.178f, hz + 0.154f),
                    0.016f, 0.008f, 0.016f, 0.008f,
                    jHead, jHead, M_GOLD, aR, aG, aB, rings = 2, segs = 6
                )
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx - 0.096f, hy + 0.02f, hz + 0.138f),
                    MedievalCharacterSculptor.Vec3(hx + 0.096f, hy + 0.02f, hz + 0.138f),
                    0.014f, 0.010f, 0.014f, 0.010f,
                    jHead, jHead, M_GOLD, aR, aG, aB, rings = 2, segs = 6
                )
                mb.addRivetRing(hx, hy - 0.025f, hz, 0.134f * s, 0.150f * s, 8, 0.0048f, jHead, M_IRON, 0.08f, 0.08f, 0.10f, startAngle = 0.4f, endAngle = 2.74f)
            }
            HelmetStyle.IMPERIAL_BARBUTE -> {
                // Byzantine-Roman Barbute with T-face opening, gilded brow band & rivets
                mb.addSculptedDome(hx, hy + 0.03f, hz, 0.128f, 0.158f, 0.134f, -0.45f, 1.54f, 0f, PI.toFloat() * 2f, 8, 18, jHead, M_STEEL, mR, mG, mB, ridgeZ = 0.28f)
                mb.addLoft(rings = 3, segs = 18, matLayer = M_GOLD, cr = aR, cg = aG, cb = aB, capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val swell = 0.132f + sin(t * PI.toFloat()) * 0.004f
                    out.x = hx + ca * swell
                    out.y = hy + 0.046f + t * 0.024f
                    out.z = hz + sa * (swell + 0.007f)
                    out.nx = ca; out.ny = (t - 0.5f) * 0.5f; out.nz = sa; out.ao = 0.94f
                    out.j0 = jHead; out.w0 = 1f
                }
                mb.addRivetRing(hx, hy + 0.058f, hz, 0.136f, 0.143f, 14, 0.0052f, jHead, M_GOLD, aR * 1.05f, aG * 0.95f, aB * 0.72f)
                // Raised medial gilded crest comb & brow rosette
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.194f, hz + 0.01f),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.068f, hz + 0.138f),
                    0.013f, 0.011f, 0.011f, 0.009f,
                    jHead, jHead, M_GOLD, aR, aG, aB, rings = 3, segs = 6
                )
                mb.addSculptedDome(hx, hy + 0.062f, hz + 0.144f, 0.015f, 0.018f, 0.010f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jHead, M_CLOTH, 0.78f, 0.14f, 0.16f)
                addMailAventail(mb, hx, hy + 0.032f, hz, jHead, 0.134f, 0.140f, 0.155f)
            }
            HelmetStyle.CATAPHRACT_MASKED -> {
                // Iconic Byzantine/Cataphract gilded iron war-mask & full fluted spangen helm
                mb.addSculptedDome(hx, hy + 0.03f, hz, 0.130f, 0.172f, 0.136f, -0.42f, 1.54f, 0f, PI.toFloat() * 2f, 8, 18, jHead, M_STEEL, mR, mG, mB, ridgeZ = 0.26f)
                mb.addRivetRing(hx, hy + 0.044f, hz, 0.134f, 0.140f, 14, 0.0055f, jHead, M_GOLD, aR, aG, aB)
                // Full sculpted gilded iron face mask
                mb.addSculptedDome(hx, hy - 0.01f, hz + 0.028f, 0.104f, 0.118f, 0.112f, -1.05f, 0.72f, -1.25f, 1.25f, 6, 12, jHead, M_GOLD, aR, aG, aB, ridgeZ = 0.20f)
                // Dark eye-slits & sculpted nasal bridge
                for (side in intArrayOf(-1, 1)) {
                    mb.addSculptedDome(hx + side * 0.038f, hy + 0.022f, hz + 0.128f, 0.022f, 0.008f, 0.012f, -0.5f, 0.5f, -0.8f, 0.8f, 2, 4, jHead, M_IRON, 0.08f, 0.08f, 0.10f)
                    mb.addSculptedDome(hx + side * 0.072f, hy - 0.014f, hz + 0.108f, 0.008f, 0.008f, 0.007f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 5, jHead, M_GOLD, aR * 1.06f, aG * 0.96f, aB * 0.72f)
                }
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.042f, hz + 0.136f),
                    MedievalCharacterSculptor.Vec3(hx, hy - 0.024f, hz + 0.144f),
                    0.010f, 0.008f, 0.006f, 0.006f,
                    jHead, jHead, M_GOLD, aR * 1.05f, aG * 0.96f, aB * 0.74f, rings = 2, segs = 5
                )
                addMailAventail(mb, hx, hy + 0.020f, hz, jHead, 0.136f, 0.142f, 0.175f, openFrontHalfRad = 0.52f)
            }
            HelmetStyle.NORSE_SPECTACLE -> {
                // Vendel/Gjermundbu iron spectacle helm with riveted brow, eye guards & gilded comb
                mb.addSculptedDome(hx, hy + 0.032f, hz, 0.125f, 0.150f, 0.132f, -0.22f, 1.54f, 0f, PI.toFloat() * 2f, 8, 18, jHead, M_STEEL, mR, mG, mB, ridgeZ = 0.22f)
                mb.addRivetRing(hx, hy + 0.044f, hz, 0.129f, 0.136f, 14, 0.0052f, jHead, M_GOLD, aR * 0.90f, aG * 0.84f, aB * 0.68f)
                mb.addSculptedDome(hx, hy + 0.018f, hz + 0.118f, 0.092f, 0.052f, 0.028f, -0.8f, 0.8f, -1.25f, 1.25f, 4, 10, jHead, M_IRON, 0.30f, 0.32f, 0.35f)
                // Raised gilded eyebrow rim arcs & medial ridge
                for (side in intArrayOf(-1, 1)) {
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(hx + side * 0.012f, hy + 0.044f, hz + 0.132f),
                        MedievalCharacterSculptor.Vec3(hx + side * 0.072f, hy + 0.036f, hz + 0.114f),
                        0.008f, 0.006f, 0.007f, 0.005f,
                        jHead, jHead, M_GOLD, aR, aG, aB, rings = 2, segs = 5
                    )
                }
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.185f, hz + 0.02f),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.06f, hz + 0.13f),
                    0.014f, 0.012f, 0.012f, 0.010f,
                    jHead, jHead, M_GOLD, aR * 0.88f, aG * 0.84f, aB * 0.72f, rings = 3, segs = 6
                )
                addMailAventail(mb, hx, hy + 0.024f, hz, jHead, 0.130f, 0.136f, 0.162f)
            }
            HelmetStyle.WOLF_PELT_HELM -> {
                // Fierce Sturgian/Berserker wolf-head pelt hood with ears & snout over brow
                mb.addSculptedDome(hx, hy + 0.04f, hz - 0.01f, 0.136f, 0.158f, 0.142f, -0.18f, 1.54f, 0f, PI.toFloat() * 2f, 6, 14, jHead, M_HORSEHAIR, 0.34f, 0.31f, 0.28f)
                // Wolf snout protruding over forehead
                mb.addLoft(rings = 4, segs = 8, matLayer = M_HORSEHAIR, cr = 0.38f, cg = 0.35f, cb = 0.32f) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val taper = 1f - t * 0.65f
                    out.x = hx + ca * 0.072f * taper
                    out.y = hy + 0.125f - t * 0.025f + sa * 0.048f * taper
                    out.z = hz + 0.105f + t * 0.135f
                    out.nx = ca; out.ny = sa; out.nz = 0.5f; out.ao = 0.84f + 0.12f * t
                    out.j0 = jHead; out.w0 = 1f
                }
                // Pointed wolf ears, glinting amber wolf eyes & pale ivory fangs framing brow
                for (side in intArrayOf(-1, 1)) {
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(hx + side * 0.075f, hy + 0.15f, hz + 0.02f),
                        MedievalCharacterSculptor.Vec3(hx + side * 0.105f, hy + 0.26f, hz + 0.03f),
                        0.032f, 0.024f, 0.008f, 0.008f,
                        jHead, jHead, M_HORSEHAIR, 0.32f, 0.29f, 0.26f, rings = 3, segs = 6
                    )
                    mb.addSculptedDome(
                        hx + side * 0.042f, hy + 0.146f, hz + 0.155f,
                        0.012f, 0.009f, 0.010f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                        2, 6, jHead, M_GOLD, 0.94f, 0.68f, 0.20f
                    )
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(hx + side * 0.056f, hy + 0.104f, hz + 0.168f),
                        MedievalCharacterSculptor.Vec3(hx + side * 0.062f, hy + 0.068f, hz + 0.165f),
                        0.009f, 0.008f, 0.003f, 0.003f,
                        jHead, jHead, M_CLOTH, 0.94f, 0.90f, 0.80f, rings = 2, segs = 5
                    )
                }
                // Lower wolf-pelt neck ruff collar hugging shoulders
                mb.addLoft(rings = 3, segs = 14, matLayer = M_HORSEHAIR, cr = 0.30f, cg = 0.27f, cb = 0.24f, capBottom = false, capTop = false) { t, a, out ->
                    val arc = PI.toFloat() * 0.45f + (a / (PI.toFloat() * 2f)) * (PI.toFloat() * 1.10f)
                    val swell = 0.145f + t * 0.048f + sin(a * 7f) * 0.009f
                    out.x = hx + sin(arc) * swell
                    out.y = hy - 0.01f - t * 0.10f
                    out.z = hz + cos(arc) * (swell * 1.04f)
                    out.nx = sin(arc); out.ny = -0.15f; out.nz = cos(arc)
                    out.ao = 0.78f + (1f - t) * 0.14f; out.j0 = jHead; out.w0 = 1f
                }
            }
            HelmetStyle.TURBAN_NASAL -> {
                // Conical iron nasal helm wrapped tightly with layered silk/linen turban
                mb.addSculptedDome(hx, hy + 0.04f, hz, 0.120f, 0.178f, 0.126f, -0.10f, 1.54f, 0f, PI.toFloat() * 2f, 6, 14, jHead, M_STEEL, mR, mG, mB, ridgeZ = 0.12f)
                mb.addLoft(rings = 4, segs = 14, matLayer = M_CLOTH, cr = cR, cg = cG, cb = cB, capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val swell = 0.138f + sin(t * PI.toFloat()) * 0.024f
                    out.x = hx + ca * swell
                    out.y = hy + 0.025f + t * 0.075f
                    out.z = hz + sa * (swell * 1.05f)
                    out.nx = ca; out.ny = 0.25f; out.nz = sa; out.ao = 0.90f
                    out.j0 = jHead; out.w0 = 1f
                }
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.055f, hz + 0.132f),
                    MedievalCharacterSculptor.Vec3(hx, hy - 0.025f, hz + 0.138f),
                    0.013f, 0.007f, 0.011f, 0.006f,
                    jHead, jHead, M_STEEL, mR * 0.96f, mG * 0.96f, mB * 0.98f, rings = 2, segs = 6
                )
                mb.addSculptedDome(hx, hy + 0.072f, hz + 0.164f, 0.018f, 0.022f, 0.012f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 3, 8, jHead, M_GOLD, aR, aG, aB)
                mb.addSculptedDome(hx, hy + 0.072f, hz + 0.174f, 0.009f, 0.012f, 0.007f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jHead, M_CLOTH, 0.16f, 0.58f, 0.68f)
                mb.addRivetRing(hx, hy + 0.036f, hz, 0.132f, 0.140f, 10, 0.0048f, jHead, M_GOLD, aR * 0.96f, aG * 0.88f, aB * 0.68f)
                addMailAventail(mb, hx, hy + 0.024f, hz, jHead, 0.126f, 0.132f, 0.155f)
            }
            HelmetStyle.DESERT_SILK_HELM -> {
                // Tall fluted Mamluke / Aserai gilded spire helm with draped silk turban
                mb.addSculptedDome(hx, hy + 0.04f, hz, 0.124f, 0.198f, 0.128f, -0.20f, 1.55f, 0f, PI.toFloat() * 2f, 7, 16, jHead, M_STEEL, mR, mG, mB, ridgeZ = 0.16f)
                mb.addLoft(rings = 3, segs = 14, matLayer = M_CLOTH, cr = cR, cg = cG, cb = cB, capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val swell = 0.144f + sin(t * PI.toFloat()) * 0.022f
                    out.x = hx + ca * swell
                    out.y = hy + 0.022f + t * 0.068f
                    out.z = hz + sa * (swell * 1.05f)
                    out.nx = ca; out.ny = 0.2f; out.nz = sa; out.ao = 0.92f
                    out.j0 = jHead; out.w0 = 1f
                }
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.22f, hz),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.30f, hz),
                    0.022f, 0.022f, 0.005f, 0.005f,
                    jHead, jHead, M_GOLD, aR, aG, aB, rings = 3, segs = 8
                )
                mb.addSculptedDome(hx, hy + 0.065f, hz + 0.168f, 0.022f, 0.026f, 0.014f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 3, 8, jHead, M_GOLD, aR, aG, aB)
                mb.addSculptedDome(hx, hy + 0.065f, hz + 0.178f, 0.011f, 0.014f, 0.008f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jHead, M_CLOTH, 0.86f, 0.18f, 0.18f)
                addMailAventail(mb, hx, hy + 0.022f, hz, jHead, 0.130f, 0.136f, 0.162f)
            }
            HelmetStyle.GOLDEN_KHAN_HELM -> {
                // Ornate steppe Khan golden lamellar helm with upturned brim & mail aventail
                mb.addSculptedDome(hx, hy + 0.04f, hz, 0.128f, 0.190f, 0.132f, -0.24f, 1.55f, 0f, PI.toFloat() * 2f, 7, 16, jHead, M_GOLD, aR, aG, aB, ridgeZ = 0.18f)
                mb.addLoft(rings = 2, segs = 16, matLayer = M_LAMELLAR, cr = mR, cg = mG, cb = mB, capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val r = 0.130f + t * 0.028f
                    out.x = hx + ca * r
                    out.y = hy + 0.032f + t * 0.038f
                    out.z = hz + sa * (r * 1.05f)
                    out.nx = ca; out.ny = 0.45f; out.nz = sa; out.ao = 0.92f
                    out.j0 = jHead; out.w0 = 1f
                }
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.215f, hz),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.305f, hz),
                    0.020f, 0.020f, 0.006f, 0.006f,
                    jHead, jHead, M_GOLD, aR, aG, aB, rings = 3, segs = 8
                )
                // Flared spire collar, brow rivet ring, turquoise forehead cabochon & lamellar cheek guards
                mb.addSculptedDome(hx, hy + 0.222f, hz, 0.034f, 0.014f, 0.034f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 8, jHead, M_GOLD, aR * 1.05f, aG * 0.95f, aB * 0.72f)
                mb.addRivetRing(hx, hy + 0.052f, hz, 0.146f, 0.154f, 14, 0.0055f, jHead, M_GOLD, aR, aG, aB)
                mb.addSculptedDome(hx, hy + 0.068f, hz + 0.156f, 0.017f, 0.020f, 0.010f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jHead, M_CLOTH, 0.18f, 0.66f, 0.72f)
                for (side in intArrayOf(-1, 1)) {
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(hx + side * 0.126f, hy + 0.024f, hz + 0.026f),
                        MedievalCharacterSculptor.Vec3(hx + side * 0.106f, hy - 0.094f, hz + 0.044f),
                        0.034f, 0.012f, 0.028f, 0.010f,
                        jHead, jHead, M_LAMELLAR, mR, mG, mB, rings = 3, segs = 6
                    )
                }
                addMailAventail(mb, hx, hy + 0.028f, hz, jHead, 0.134f, 0.140f, 0.172f)
            }
            HelmetStyle.HIGHBORN_CORONET -> {
                // Highland Celtic bronze & iron open coronet circlet over hair with forehead gem boss
                mb.addSculptedDome(hx, hy + 0.03f, hz, 0.112f, 0.126f, 0.120f, -0.02f, 1.54f, 0f, PI.toFloat() * 2f, 5, 14, jHead, M_HORSEHAIR, spec.hairR, spec.hairG, spec.hairB)
                mb.addLoft(rings = 3, segs = 16, matLayer = M_GOLD, cr = aR, cg = aG, cb = aB, capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val spike = if (t > 0.7f) (0.5f + 0.5f * cos(a * 6f)) * 0.042f else 0f
                    out.x = hx + ca * 0.120f
                    out.y = hy + 0.055f + t * 0.032f + spike
                    out.z = hz + sa * 0.126f
                    out.nx = ca; out.ny = 0.2f; out.nz = sa; out.ao = 0.96f
                    out.j0 = jHead; out.w0 = 1f
                }
                mb.addSculptedDome(hx, hy + 0.072f, hz + 0.130f, 0.013f, 0.016f, 0.009f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jHead, M_CLOTH, 0.22f, 0.58f, 0.78f)
                mb.addRivetRing(hx, hy + 0.062f, hz, 0.123f, 0.129f, 12, 0.0044f, jHead, M_GOLD, aR * 1.05f, aG * 0.96f, aB * 0.74f)
            }
            HelmetStyle.CROWN_HELM -> {
                // Royal/Lord Crowned War Bascinet with tall gold spiked crown ring & cabochon jewels!
                mb.addSculptedDome(hx, hy + 0.035f, hz, 0.128f, 0.168f, 0.136f, -0.36f, 1.54f, 0f, PI.toFloat() * 2f, 7, 16, jHead, M_STEEL, mR, mG, mB, ridgeZ = 0.24f)
                mb.addLoft(rings = 3, segs = 18, matLayer = M_GOLD, cr = 1.0f, cg = 0.85f, cb = 0.38f, capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val fleur = if (t > 0.65f) (0.5f + 0.5f * cos(a * 8f)).pow(2.0f) * 0.068f else 0f
                    out.x = hx + ca * (0.130f + t * 0.012f)
                    out.y = hy + 0.05f + t * 0.042f + fleur
                    out.z = hz + sa * (0.138f + t * 0.012f)
                    out.nx = ca; out.ny = 0.25f; out.nz = sa; out.ao = 1.0f
                    out.j0 = jHead; out.w0 = 1f
                }
                mb.addRivetRing(hx, hy + 0.070f, hz, 0.139f, 0.147f, 8, 0.0082f, jHead, M_CLOTH, 0.84f, 0.16f, 0.18f)
                // Royal crimson velvet inner cap band & arched imperial crown ribs meeting at apex orb
                mb.addTrimBand(hy + 0.052f, 0.022f, 0.128f, 0.136f, jHead, jHead, 0f, M_CLOTH, 0.68f, 0.12f, 0.14f, segs = 16)
                for (ri in 0 until 4) {
                    val ang = ri * PI.toFloat() * 0.5f
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(hx + cos(ang) * 0.134f, hy + 0.092f, hz + sin(ang) * 0.142f),
                        MedievalCharacterSculptor.Vec3(hx, hy + 0.214f, hz),
                        0.009f, 0.006f, 0.008f, 0.005f,
                        jHead, jHead, M_GOLD, 1.0f, 0.86f, 0.38f, rings = 3, segs = 5
                    )
                }
                // Gilded fleur orb finials tipping each crown point
                mb.addRivetRing(hx, hy + 0.156f, hz, 0.143f, 0.151f, 8, 0.0075f, jHead, M_GOLD, 1.0f, 0.86f, 0.38f)
                addMailAventail(mb, hx, hy + 0.022f, hz, jHead, 0.134f, 0.140f, 0.168f)
            }
        }

        addCrest(mb, spec, hx, hy, hz, jHead)
    }

    private fun addMailAventail(
        mb: MedievalCharacterSculptor.MeshBuilder,
        hx: Float, topY: Float, hz: Float,
        jHead: Int,
        radiusX: Float,
        radiusZ: Float,
        dropY: Float,
        openFrontHalfRad: Float = 0.82f
    ) {
        val spanRad = PI.toFloat() * 2f - openFrontHalfRad * 2f
        // Start from right-front cheek sweeping around the back (+PI) to left-front cheek
        mb.addLoft(rings = 4, segs = 14, matLayer = M_MAIL, cr = 0.68f, cg = 0.70f, cb = 0.75f, uScale = 2.6f, vScale = 1.4f, capBottom = false, capTop = false) { t, a, out ->
            val u = a / (PI.toFloat() * 2f)
            val ang = openFrontHalfRad + u * spanRad
            val sx = sin(ang)
            val cz = cos(ang)
            val flare = 1f + t * 0.34f
            val ripple = sin(u * PI.toFloat() * 7f) * 0.006f * t
            out.x = hx + sx * (radiusX * flare + ripple)
            out.y = topY - t * dropY
            out.z = hz + cz * (radiusZ * flare + ripple)
            out.nx = sx; out.ny = -0.18f; out.nz = cz
            out.ao = (0.76f + (1f - t) * 0.16f + sin(u * PI.toFloat() * 7f) * 0.05f * t).coerceIn(0.55f, 1.0f)
            out.j0 = jHead; out.w0 = 1f
        }
    }

    private fun addCrest(
        mb: MedievalCharacterSculptor.MeshBuilder,
        spec: TroopModelSpec,
        hx: Float, hy: Float, hz: Float,
        jHead: Int
    ) {
        val cR = spec.clothR; val cG = spec.clothG; val cB = spec.clothB
        val aR = spec.accentR; val aG = spec.accentG; val aB = spec.accentB
        when (spec.crest) {
            CrestStyle.NONE -> Unit
            CrestStyle.SMALL_PLUME -> {
                mb.addSculptedDome(hx, hy + 0.20f, hz - 0.04f, 0.026f, 0.065f, 0.11f, -0.1f, 1.3f, 0f, PI.toFloat() * 2f, 4, 8, jHead, M_CLOTH, cR, cG, cB)
            }
            CrestStyle.SWEEPING_PLUME -> {
                mb.addLoft(rings = 6, segs = 8, matLayer = M_CLOTH, cr = cR, cg = cG, cb = cB) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val swell = 0.042f + sin(t * PI.toFloat()) * 0.038f
                    out.x = hx + ca * swell * 0.65f
                    out.y = hy + 0.20f + sin(t * 2.2f) * 0.085f - t * 0.11f + sa * swell
                    out.z = hz - 0.02f - t * 0.32f
                    out.nx = ca; out.ny = sa; out.nz = -0.35f; out.ao = 0.90f
                    out.j0 = jHead; out.w0 = 1f
                }
                // Secondary layered tail plume tuft in accent gold/ivory
                mb.addLoft(rings = 5, segs = 8, matLayer = M_CLOTH, cr = aR, cg = aG, cb = aB) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val swell = 0.024f + sin(t * PI.toFloat()) * 0.022f
                    out.x = hx + ca * swell * 0.55f
                    out.y = hy + 0.22f + sin(t * 2.4f) * 0.075f - t * 0.08f + sa * swell
                    out.z = hz - 0.05f - t * 0.24f
                    out.nx = ca; out.ny = sa; out.nz = -0.35f; out.ao = 0.96f
                    out.j0 = jHead; out.w0 = 1f
                }
            }
            CrestStyle.HORSEHAIR_COMB -> {
                // Gilded metal comb holder crest + sweeping dyed horsehair bristles
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.175f, hz + 0.11f),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.185f, hz - 0.11f),
                    0.014f, 0.020f, 0.014f, 0.020f,
                    jHead, jHead, M_GOLD, aR, aG, aB, rings = 3, segs = 6
                )
                mb.addLoft(rings = 7, segs = 8, matLayer = M_HORSEHAIR, cr = cR * 0.92f, cg = cG * 0.85f, cb = cB * 0.85f) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val arc = -0.95f + t * 2.15f
                    out.x = hx + ca * 0.022f
                    out.y = hy + 0.18f + cos(arc * 0.85f) * 0.068f + sa * 0.032f
                    out.z = hz + sin(arc) * 0.16f - (if (t > 0.7f) (t - 0.7f) * 0.14f else 0f)
                    out.nx = ca; out.ny = 0.6f; out.nz = sin(arc) * 0.4f; out.ao = 0.88f
                    out.j0 = jHead; out.w0 = 1f
                }
            }
            CrestStyle.WINGS_NOBLE -> {
                for (side in intArrayOf(-1, 1)) {
                    mb.addLoft(rings = 5, segs = 6, matLayer = M_GOLD, cr = aR, cg = aG, cb = aB) { t, a, out ->
                        val ca = cos(a); val sa = sin(a)
                        val w = 0.015f + (1f - t * 0.60f) * 0.018f
                        out.x = hx + side * (0.11f + t * 0.14f) + ca * w
                        out.y = hy + 0.12f + t * 0.27f
                        out.z = hz - 0.03f - t * 0.10f + sa * (0.056f * (1f - t * 0.50f))
                        out.nx = side.toFloat(); out.ny = 0.4f; out.nz = sa * 0.4f; out.ao = 0.96f
                        out.j0 = jHead; out.w0 = 1f
                    }
                    // Inner white-feathered secondary pinion tier
                    mb.addLoft(rings = 4, segs = 6, matLayer = M_CLOTH, cr = 0.94f, cg = 0.92f, cb = 0.88f) { t, a, out ->
                        val ca = cos(a); val sa = sin(a)
                        val w = 0.011f + (1f - t * 0.65f) * 0.013f
                        out.x = hx + side * (0.10f + t * 0.11f) + ca * w
                        out.y = hy + 0.11f + t * 0.21f
                        out.z = hz - 0.05f - t * 0.12f + sa * (0.042f * (1f - t * 0.55f))
                        out.nx = side.toFloat(); out.ny = 0.35f; out.nz = sa * 0.4f; out.ao = 0.98f
                        out.j0 = jHead; out.w0 = 1f
                    }
                }
            }
            CrestStyle.STAG_ANTLERS -> {
                for (side in intArrayOf(-1, 1)) {
                    val p0 = MedievalCharacterSculptor.Vec3(hx + side * 0.08f, hy + 0.12f, hz + 0.01f)
                    val p1 = MedievalCharacterSculptor.Vec3(hx + side * 0.19f, hy + 0.27f, hz - 0.02f)
                    val p2 = MedievalCharacterSculptor.Vec3(hx + side * 0.27f, hy + 0.37f, hz - 0.06f)
                    mb.addBoneTube(p0, p1, 0.020f, 0.018f, 0.015f, 0.014f, jHead, jHead, M_WOOD, 0.72f, 0.64f, 0.52f, rings = 3, segs = 6)
                    mb.addBoneTube(p1, p2, 0.015f, 0.014f, 0.006f, 0.006f, jHead, jHead, M_WOOD, 0.78f, 0.70f, 0.56f, rings = 3, segs = 6)
                    // Secondary antler tine
                    mb.addBoneTube(
                        p1,
                        MedievalCharacterSculptor.Vec3(hx + side * 0.17f, hy + 0.36f, hz + 0.04f),
                        0.012f, 0.011f, 0.005f, 0.005f,
                        jHead, jHead, M_WOOD, 0.80f, 0.72f, 0.58f, rings = 2, segs = 6
                    )
                }
            }
            CrestStyle.YAK_TAIL -> {
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.21f, hz),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.29f, hz),
                    0.018f, 0.018f, 0.008f, 0.008f,
                    jHead, jHead, M_GOLD, aR, aG, aB, rings = 2, segs = 6
                )
                mb.addLoft(rings = 5, segs = 8, matLayer = M_HORSEHAIR, cr = 0.82f, cg = 0.78f, cb = 0.70f) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val r = 0.024f + sin(t * PI.toFloat()) * 0.036f
                    out.x = hx + ca * r
                    out.y = hy + 0.28f - t * 0.22f
                    out.z = hz - t * 0.16f + sa * r
                    out.nx = ca; out.ny = -0.25f; out.nz = sa - 0.3f; out.ao = 0.88f
                    out.j0 = jHead; out.w0 = 1f
                }
            }
            CrestStyle.CRESCENT_FINIAL -> {
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.20f, hz),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.29f, hz),
                    0.015f, 0.015f, 0.010f, 0.010f,
                    jHead, jHead, M_GOLD, aR, aG, aB, rings = 2, segs = 6
                )
                mb.addSculptedDome(hx, hy + 0.31f, hz, 0.056f, 0.045f, 0.014f, -1.2f, 0.6f, 0f, PI.toFloat() * 2f, 3, 10, jHead, M_GOLD, aR, aG, aB)
                for (side in intArrayOf(-1, 1)) {
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(hx + side * 0.046f, hy + 0.315f, hz),
                        MedievalCharacterSculptor.Vec3(hx + side * 0.054f, hy + 0.372f, hz),
                        0.011f, 0.009f, 0.004f, 0.004f,
                        jHead, jHead, M_GOLD, aR, aG, aB, rings = 2, segs = 6
                    )
                }
            }
            CrestStyle.GOLD_SPIKE -> {
                mb.addSculptedDome(hx, hy + 0.172f, hz, 0.046f, 0.018f, 0.046f, -0.5f, 1.4f, 0f, PI.toFloat() * 2f, 3, 10, jHead, M_GOLD, aR, aG, aB)
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.17f, hz),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.32f, hz),
                    0.025f, 0.025f, 0.004f, 0.004f,
                    jHead, jHead, M_GOLD, aR, aG, aB, rings = 3, segs = 8
                )
            }
            CrestStyle.BRASS_CROSS -> {
                mb.addSculptedDome(hx, hy + 0.174f, hz, 0.036f, 0.014f, 0.036f, -0.5f, 1.4f, 0f, PI.toFloat() * 2f, 2, 8, jHead, M_GOLD, aR, aG, aB)
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.175f, hz),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.32f, hz),
                    0.016f, 0.012f, 0.014f, 0.010f,
                    jHead, jHead, M_GOLD, aR, aG, aB, rings = 2, segs = 6
                )
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx - 0.068f, hy + 0.268f, hz),
                    MedievalCharacterSculptor.Vec3(hx + 0.068f, hy + 0.268f, hz),
                    0.012f, 0.010f, 0.012f, 0.010f,
                    jHead, jHead, M_GOLD, aR, aG, aB, rings = 2, segs = 6
                )
                for (side in intArrayOf(-1, 1)) {
                    mb.addSculptedDome(hx + side * 0.072f, hy + 0.268f, hz, 0.016f, 0.016f, 0.016f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jHead, M_GOLD, aR, aG, aB)
                }
                mb.addSculptedDome(hx, hy + 0.325f, hz, 0.017f, 0.017f, 0.017f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jHead, M_GOLD, aR, aG, aB)
            }
        }
    }

    fun addPauldron(
        mb: MedievalCharacterSculptor.MeshBuilder,
        spec: TroopModelSpec,
        pUp: MedievalCharacterSculptor.Vec3,
        sSign: Float,
        jUp: Int
    ) {
        val mR = spec.metalR; val mG = spec.metalG; val mB = spec.metalB
        val lR = spec.leatherR; val lG = spec.leatherG; val lB = spec.leatherB
        when (spec.pauldrons) {
            PauldronStyle.NONE -> Unit
            PauldronStyle.LEATHER_PADS -> {
                // Double-tiered overlapping boiled leather shoulder lames + rivets + fastening strap
                for (lame in 0..1) {
                    val lOff = lame * 0.044f
                    val rx = 0.098f - lame * 0.009f
                    val rz = 0.106f - lame * 0.009f
                    mb.addSculptedDome(
                        pUp.x + sSign * (0.02f + lOff * 0.25f), pUp.y + 0.032f - lOff, pUp.z,
                        rx, 0.072f, rz, -0.25f, 1.35f, 0f, PI.toFloat() * 2f,
                        4, 12, jUp, M_LEATHER, lR * (1f - lame * 0.08f), lG * (1f - lame * 0.08f), lB * (1f - lame * 0.08f), yawRad = sSign * 0.22f
                    )
                    mb.addRivetRing(
                        pUp.x + sSign * (0.024f + lOff * 0.25f), pUp.y + 0.012f - lOff, pUp.z,
                        rx * 1.02f, rz * 1.02f, 5, 0.0056f,
                        jUp, M_GOLD, spec.accentR * 0.88f, spec.accentG * 0.82f, spec.accentB * 0.62f,
                        startAngle = -0.95f, endAngle = 0.95f
                    )
                }
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(pUp.x - sSign * 0.03f, pUp.y - 0.015f, pUp.z + 0.07f),
                    MedievalCharacterSculptor.Vec3(pUp.x + sSign * 0.05f, pUp.y - 0.06f, pUp.z + 0.02f),
                    0.010f, 0.006f, 0.010f, 0.006f,
                    jUp, jUp, M_LEATHER, lR * 0.72f, lG * 0.68f, lB * 0.64f, rings = 2, segs = 6
                )
            }
            PauldronStyle.MAIL_MANTLE -> {
                mb.addSculptedDome(
                    pUp.x + sSign * 0.02f, pUp.y + 0.04f, pUp.z,
                    0.108f, 0.094f, 0.114f, -0.35f, 1.35f, 0f, PI.toFloat() * 2f,
                    5, 12, jUp, M_MAIL, 0.76f, 0.78f, 0.80f
                )
                mb.addRivetRing(
                    pUp.x + sSign * 0.024f, pUp.y + 0.010f, pUp.z,
                    0.110f, 0.116f, 6, 0.0054f,
                    jUp, M_GOLD, spec.accentR * 0.86f, spec.accentG * 0.80f, spec.accentB * 0.58f,
                    startAngle = -1.0f, endAngle = 1.0f
                )
                mb.addTrimBand(pUp.y + 0.035f, 0.010f, 0.104f, 0.110f, jUp, jUp, 0f, M_LEATHER, lR * 0.78f, lG * 0.74f, lB * 0.68f, segs = 12)
            }
            PauldronStyle.LAYERED_PLATE -> {
                for (lame in 0..2) {
                    val lOff = lame * 0.052f
                    val rx = 0.108f - lame * 0.008f
                    val rz = 0.118f - lame * 0.01f
                    mb.addSculptedDome(
                        pUp.x + sSign * (0.02f + lOff * 0.32f), pUp.y + 0.04f - lOff, pUp.z,
                        rx, 0.084f, rz,
                        -0.28f, 1.38f, 0f, PI.toFloat() * 2f,
                        5, 14, jUp, M_STEEL, mR, mG, mB, ridgeZ = 0.12f, yawRad = sSign * 0.24f
                    )
                    // Outer brass rivet studs along lower articulated lame edges
                    mb.addRivetRing(
                        pUp.x + sSign * (0.024f + lOff * 0.32f), pUp.y + 0.016f - lOff, pUp.z,
                        rx * 1.02f, rz * 1.02f, 5, 0.0055f,
                        jUp, M_GOLD, spec.accentR, spec.accentG, spec.accentB,
                        startAngle = -0.95f, endAngle = 0.95f
                    )
                }
            }
            PauldronStyle.FLUTED_GOTHIC -> {
                for (lame in 0..2) {
                    val lOff = lame * 0.054f
                    val rx = 0.120f - lame * 0.01f
                    val rz = 0.130f - lame * 0.01f
                    mb.addSculptedDome(
                        pUp.x + sSign * (0.028f + lOff * 0.35f), pUp.y + 0.048f - lOff, pUp.z,
                        rx, 0.092f, rz,
                        -0.30f, 1.42f, 0f, PI.toFloat() * 2f,
                        5, 14, jUp, M_STEEL, mR, mG, mB, ridgeZ = 0.26f, yawRad = sSign * 0.28f
                    )
                    mb.addRivetRing(
                        pUp.x + sSign * (0.032f + lOff * 0.35f), pUp.y + 0.022f - lOff, pUp.z,
                        rx * 1.03f, rz * 1.03f, 6, 0.0058f,
                        jUp, M_GOLD, spec.accentR, spec.accentG, spec.accentB,
                        startAngle = -1.0f, endAngle = 1.0f
                    )
                }
                // High neck-guard haute-piece flange with brass trim
                mb.addSculptedDome(
                    pUp.x - sSign * 0.05f, pUp.y + 0.12f, pUp.z,
                    0.024f, 0.074f, 0.094f, -0.3f, 1.2f, 0f, PI.toFloat() * 2f,
                    4, 8, jUp, M_GOLD, spec.accentR, spec.accentG, spec.accentB
                )
            }
            PauldronStyle.SCALE_SHOULDERS -> {
                for (lame in 0..2) {
                    val lOff = lame * 0.050f
                    val rx = 0.114f - lame * 0.008f
                    val rz = 0.122f - lame * 0.008f
                    mb.addSculptedDome(
                        pUp.x + sSign * (0.02f + lOff * 0.36f), pUp.y + 0.042f - lOff, pUp.z,
                        rx, 0.088f, rz,
                        -0.30f, 1.38f, 0f, PI.toFloat() * 2f,
                        5, 14, jUp, M_LAMELLAR, spec.torsoR, spec.torsoG, spec.torsoB, yawRad = sSign * 0.22f
                    )
                    if (lame == 0) {
                        mb.addRivetRing(
                            pUp.x + sSign * 0.024f, pUp.y + 0.020f, pUp.z,
                            rx * 1.02f, rz * 1.02f, 6, 0.0055f,
                            jUp, M_GOLD, spec.accentR, spec.accentG, spec.accentB,
                            startAngle = -0.95f, endAngle = 0.95f
                        )
                    }
                }
            }
            PauldronStyle.FUR_PAULDRONS -> {
                mb.addSculptedDome(
                    pUp.x + sSign * 0.02f, pUp.y + 0.05f, pUp.z,
                    0.128f, 0.098f, 0.136f, -0.45f, 1.42f, 0f, PI.toFloat() * 2f,
                    5, 12, jUp, M_HORSEHAIR, 0.36f, 0.30f, 0.24f, ridgeZ = 0.16f
                )
                mb.addSculptedDome(
                    pUp.x - sSign * 0.03f, pUp.y + 0.07f, pUp.z + 0.105f,
                    0.020f, 0.020f, 0.012f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                    3, 8, jUp, M_GOLD, spec.accentR, spec.accentG, spec.accentB
                )
            }
            PauldronStyle.TARTAN_SHOULDER -> {
                mb.addSculptedDome(
                    pUp.x + sSign * 0.015f, pUp.y + 0.045f, pUp.z,
                    0.116f, 0.088f, 0.126f, -0.40f, 1.40f, 0f, PI.toFloat() * 2f,
                    4, 12, jUp, M_CLOTH, spec.clothR * 0.90f, spec.clothG * 0.95f, spec.clothB * 0.84f
                )
                // Celtic bronze penannular brooch pin fastening tartan plaid
                if (sSign < 0f) {
                    mb.addSculptedDome(
                        pUp.x + 0.06f, pUp.y + 0.06f, pUp.z + 0.105f,
                        0.026f, 0.026f, 0.012f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                        3, 8, jUp, M_GOLD, spec.accentR, spec.accentG, spec.accentB
                    )
                }
            }
        }
    }

    fun addBackAccessory(
        mb: MedievalCharacterSculptor.MeshBuilder,
        spec: TroopModelSpec,
        pelvisY: Float,
        neckY: Float,
        jChest: Int,
        jPelvis: Int
    ) {
        val cR = spec.clothR; val cG = spec.clothG; val cB = spec.clothB
        when (spec.back) {
            BackAccessory.NONE, BackAccessory.QUIVER -> Unit
            BackAccessory.CAPE_SHORT -> {
                addCapeArc(mb, neckY - 0.03f, 0.56f, 0.23f, 0.14f, M_CLOTH, cR * 0.90f, cG * 0.90f, cB * 0.90f, jChest, jPelvis)
            }
            BackAccessory.CAPE_FLOWING -> {
                addCapeArc(mb, neckY - 0.03f, 0.98f, 0.25f, 0.22f, M_CLOTH, cR * 0.88f, cG * 0.88f, cB * 0.88f, jChest, jPelvis)
            }
            BackAccessory.FUR_MANTLE -> {
                // Thick Northern fur pelt shoulders + long heavy cloak
                addCapeArc(mb, neckY - 0.02f, 0.86f, 0.28f, 0.18f, M_HORSEHAIR, 0.36f, 0.31f, 0.26f, jChest, jPelvis)
            }
            BackAccessory.BEDROLL -> {
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(-0.22f, neckY - 0.06f, -0.17f),
                    MedievalCharacterSculptor.Vec3(0.22f, pelvisY + 0.06f, -0.17f),
                    0.068f, 0.068f, 0.062f, 0.062f,
                    jChest, jPelvis, M_CLOTH, 0.62f, 0.54f, 0.42f, rings = 4, segs = 10
                )
                for (si in floatArrayOf(0.28f, 0.72f)) {
                    val bx = -0.22f + 0.44f * si
                    val by = (neckY - 0.06f) + ((pelvisY + 0.06f) - (neckY - 0.06f)) * si
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(bx - 0.018f, by + 0.016f, -0.17f),
                        MedievalCharacterSculptor.Vec3(bx + 0.018f, by - 0.016f, -0.17f),
                        0.072f, 0.072f, 0.072f, 0.072f,
                        jChest, jPelvis, M_LEATHER, spec.leatherR * 0.76f, spec.leatherG * 0.72f, spec.leatherB * 0.68f, rings = 2, segs = 8
                    )
                    mb.addSculptedDome(bx, by, -0.244f, 0.014f, 0.016f, 0.008f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jChest, M_GOLD, spec.accentR, spec.accentG, spec.accentB)
                }
            }
            BackAccessory.SLUNG_SHIELD_BACK -> {
                // Slung curved pavise shield on back for elite crossbowmen with central boss, iron rim & carrying sling
                mb.addLoft(rings = 6, segs = 12, matLayer = M_CLOTH, cr = cR, cg = cG, cb = cB) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val w = 0.22f * (0.85f + 0.15f * sin(t * PI.toFloat()))
                    out.x = ca * w
                    out.y = pelvisY - 0.18f + t * 0.66f
                    out.z = -0.185f + sa * 0.028f - (ca * ca) * 0.035f
                    out.nx = ca * 0.3f; out.ny = 0f; out.nz = -1f
                    out.ao = 0.90f; out.j0 = jChest; out.w0 = 0.65f; out.j1 = jPelvis; out.w1 = 0.35f
                }
                for (side in intArrayOf(-1, 1)) {
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(side * 0.20f, pelvisY - 0.16f, -0.21f),
                        MedievalCharacterSculptor.Vec3(side * 0.20f, pelvisY + 0.46f, -0.21f),
                        0.011f, 0.011f, 0.011f, 0.011f,
                        jChest, jPelvis, M_IRON, 0.52f, 0.54f, 0.58f, rings = 3, segs = 5
                    )
                    for (sy in floatArrayOf(-0.12f, 0.42f)) {
                        mb.addSculptedDome(side * 0.17f, pelvisY + sy, -0.218f, 0.010f, 0.010f, 0.008f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 5, jChest, M_GOLD, spec.accentR, spec.accentG, spec.accentB)
                    }
                }
                mb.addSculptedDome(0f, pelvisY + 0.15f, -0.220f, 0.056f, 0.068f, 0.032f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 3, 10, jChest, M_IRON, 0.56f, 0.58f, 0.62f)
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(0.18f, neckY - 0.06f, 0.09f),
                    MedievalCharacterSculptor.Vec3(-0.18f, pelvisY + 0.08f, -0.18f),
                    0.018f, 0.008f, 0.018f, 0.008f,
                    jChest, jPelvis, M_LEATHER, spec.leatherR * 0.78f, spec.leatherG * 0.74f, spec.leatherB * 0.70f, rings = 3, segs = 6
                )
            }
            BackAccessory.LORD_BANNER_CREST -> {
                addCapeArc(mb, neckY - 0.03f, 1.06f, 0.27f, 0.24f, M_CLOTH, cR * 0.94f, cG * 0.94f, cB * 0.94f, jChest, jPelvis)
                // Gilded back crest collar ornament
                mb.addSculptedDome(0f, neckY + 0.03f, -0.17f, 0.16f, 0.09f, 0.045f, -0.4f, 1.2f, 0f, PI.toFloat() * 2f, 4, 10, jChest, M_GOLD, spec.accentR, spec.accentG, spec.accentB)
            }
        }
        // Dedicated sculpted leather quiver with brass mouth collar, base cap, chest sling strap & 5 fanned fletched arrows!
        if (spec.hasQuiver || spec.back == BackAccessory.QUIVER) {
            val qBot = MedievalCharacterSculptor.Vec3(0.08f, pelvisY + 0.04f, -0.175f)
            val qTop = MedievalCharacterSculptor.Vec3(0.18f, neckY - 0.02f, -0.205f)
            mb.addBoneTube(
                qBot, qTop,
                0.044f, 0.038f, 0.056f, 0.048f,
                jPelvis, jChest, M_LEATHER, spec.leatherR, spec.leatherG, spec.leatherB, rings = 4, segs = 10
            )
            mb.addSculptedDome(qBot.x, qBot.y - 0.01f, qBot.z, 0.046f, 0.026f, 0.042f, -1.2f, 0.5f, 0f, PI.toFloat() * 2f, 2, 8, jPelvis, M_GOLD, spec.accentR, spec.accentG, spec.accentB)
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(qTop.x - 0.008f, qTop.y - 0.026f, qTop.z + 0.002f),
                MedievalCharacterSculptor.Vec3(qTop.x + 0.004f, qTop.y + 0.012f, qTop.z - 0.002f),
                0.059f, 0.051f, 0.060f, 0.052f,
                jChest, jChest, M_GOLD, spec.accentR, spec.accentG, spec.accentB, rings = 2, segs = 8
            )
            // Diagonal leather quiver sling strap over right shoulder across torso
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(qTop.x, qTop.y - 0.02f, qTop.z + 0.06f),
                MedievalCharacterSculptor.Vec3(0.16f, neckY - 0.05f, 0.11f),
                0.016f, 0.008f, 0.016f, 0.008f,
                jChest, jChest, M_LEATHER, spec.leatherR * 0.78f, spec.leatherG * 0.74f, spec.leatherB * 0.68f, rings = 2, segs = 5
            )
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(0.16f, neckY - 0.05f, 0.11f),
                MedievalCharacterSculptor.Vec3(-0.16f, pelvisY + 0.10f, 0.14f),
                0.016f, 0.008f, 0.016f, 0.008f,
                jChest, jPelvis, M_LEATHER, spec.leatherR * 0.78f, spec.leatherG * 0.74f, spec.leatherB * 0.68f, rings = 3, segs = 5
            )
            // 5 distinct angled arrow shafts & colorful fletching feathers fanned out of the quiver mouth
            for (ai in -2..2) {
                val fanX = ai * 0.019f
                val fanZ = ((ai and 1) - 0.5f) * 0.016f
                val sBase = MedievalCharacterSculptor.Vec3(qTop.x + fanX * 0.55f, qTop.y - 0.01f, qTop.z + fanZ * 0.55f)
                val sTip = MedievalCharacterSculptor.Vec3(qTop.x + 0.032f + fanX * 1.35f, qTop.y + 0.145f + (ai % 2) * 0.015f, qTop.z - 0.012f + fanZ * 1.35f)
                mb.addBoneTube(sBase, sTip, 0.0055f, 0.0055f, 0.0055f, 0.0055f, jChest, jChest, M_WOOD, 0.52f, 0.38f, 0.24f, rings = 2, segs = 5)
                val isAccentFeather = (ai == 0)
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(sTip.x - fanX * 0.16f, sTip.y - 0.055f, sTip.z),
                    sTip,
                    0.015f, 0.004f, 0.008f, 0.004f,
                    jChest, jChest, M_CLOTH,
                    if (isAccentFeather) spec.accentR else 0.90f,
                    if (isAccentFeather) spec.accentG * 0.45f else 0.87f,
                    if (isAccentFeather) spec.accentB * 0.40f else 0.78f,
                    rings = 2, segs = 4
                )
            }
        }
    }

    private fun addCapeArc(
        mb: MedievalCharacterSculptor.MeshBuilder,
        topY: Float, drop: Float, baseW: Float, flareW: Float,
        matLayer: Float, r: Float, g: Float, b: Float,
        jChest: Int, jPelvis: Int
    ) {
        mb.addLoft(rings = 8, segs = 14, matLayer = matLayer, cr = r, cg = g, cb = b, capBottom = false, capTop = false) { t, a, out ->
            val arc = PI.toFloat() * 0.94f + (a / (PI.toFloat() * 2f)) * (PI.toFloat() * 1.12f)
            val ca = cos(arc); val sa = sin(arc)
            val pleatWave = sin(arc * 6f)
            val drapeZ = -0.16f - t * 0.19f + pleatWave * 0.042f * (0.25f + t * 0.75f)
            val width = baseW + t * flareW
            val collarPinch = if (t < 0.14f) 0.78f else 1f
            out.x = ca * width
            out.y = topY - t * drop
            out.z = drapeZ + sa * 0.04f
            out.nx = ca * 0.35f + pleatWave * 0.24f; out.ny = 0.14f; out.nz = -1f
            out.ao = (0.90f - t * 0.22f + pleatWave * 0.14f) * collarPinch
            out.j0 = jChest; out.w0 = 1f - t * 0.7f
            out.j1 = jPelvis; out.w1 = t * 0.7f
        }
        // Embroidered gilded bottom hem edging along trailing cape edge
        mb.addLoft(rings = 2, segs = 14, matLayer = M_GOLD, cr = 0.92f, cg = 0.78f, cb = 0.38f, capBottom = false, capTop = false) { t, a, out ->
            val arc = PI.toFloat() * 0.94f + (a / (PI.toFloat() * 2f)) * (PI.toFloat() * 1.12f)
            val ca = cos(arc); val sa = sin(arc)
            val pleatWave = sin(arc * 6f)
            val tt = 0.95f + t * 0.05f
            val drapeZ = -0.16f - tt * 0.19f + pleatWave * 0.042f * (0.25f + tt * 0.75f)
            val width = baseW + tt * flareW
            out.x = ca * width
            out.y = topY - tt * drop
            out.z = drapeZ + sa * 0.04f - 0.005f
            out.nx = ca * 0.35f; out.ny = 0.10f; out.nz = -1f
            out.ao = 0.92f; out.j0 = jChest; out.w0 = 1f - tt * 0.7f; out.j1 = jPelvis; out.w1 = tt * 0.7f
        }
        // Forged brass cloak clasps & linking collarbone chain
        for (side in intArrayOf(-1, 1)) {
            mb.addSculptedDome(
                side * (baseW * 0.62f), topY - 0.02f, 0.085f,
                0.022f, 0.022f, 0.013f, -1.0f, 1.2f, 0f, PI.toFloat() * 2f,
                3, 8, jChest, M_GOLD, 0.92f, 0.78f, 0.38f
            )
        }
        mb.addBoneTube(
            MedievalCharacterSculptor.Vec3(-baseW * 0.56f, topY - 0.02f, 0.095f),
            MedievalCharacterSculptor.Vec3(baseW * 0.56f, topY - 0.02f, 0.095f),
            0.006f, 0.006f, 0.006f, 0.006f,
            jChest, jChest, M_GOLD, 0.92f, 0.78f, 0.38f, rings = 3, segs = 6
        )
    }

    fun addArmorExtras(
        mb: MedievalCharacterSculptor.MeshBuilder,
        spec: TroopModelSpec,
        pelvisY: Float,
        neckY: Float,
        jPelvis: Int,
        jSpine: Int,
        jChest: Int
    ) {
        val waistY = pelvisY + 0.10f
        // Imperial leather pteruges skirt strips with riveted bronze terminal studs
        if (spec.hasPteruges) {
            for (i in 0 until 10) {
                val ang = (i.toFloat() / 10f) * PI.toFloat() * 2f
                val ca = cos(ang); val sa = sin(ang)
                val pTop = MedievalCharacterSculptor.Vec3(ca * 0.195f, waistY - 0.02f, sa * 0.142f)
                val pBot = MedievalCharacterSculptor.Vec3(ca * 0.232f, waistY - 0.27f, sa * 0.170f)
                mb.addBoneTube(pTop, pBot, 0.036f, 0.014f, 0.034f, 0.012f, jPelvis, jPelvis, M_LEATHER, spec.leatherR, spec.leatherG, spec.leatherB, rings = 2, segs = 6)
                mb.addSculptedDome(pBot.x, pBot.y + 0.02f, pBot.z, 0.012f, 0.014f, 0.012f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jPelvis, M_GOLD, spec.accentR, spec.accentG, spec.accentB)
            }
        }
        // Diagonal silk/tartan baldric sash across chest with gilded heraldic brooch pin
        if (spec.hasSash || spec.tabardStyle == 3) {
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(-0.20f, neckY - 0.08f, 0.10f),
                MedievalCharacterSculptor.Vec3(0.18f, waistY + 0.02f, 0.12f),
                0.044f, 0.024f, 0.046f, 0.024f,
                jChest, jPelvis, M_CLOTH, spec.clothR * 0.92f, spec.clothG * 0.92f, spec.clothB * 0.88f, rings = 4, segs = 8
            )
            mb.addSculptedDome(-0.08f, neckY - 0.18f, 0.142f, 0.028f, 0.028f, 0.014f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 3, 8, jChest, M_GOLD, spec.accentR, spec.accentG, spec.accentB)
        }
        // Sword scabbard worn on left hip with brass locket collar, mid-band ring & chape
        if (spec.hasScabbard) {
            val sTop = MedievalCharacterSculptor.Vec3(-0.21f, waistY - 0.02f, 0.04f)
            val sMid = MedievalCharacterSculptor.Vec3(-0.235f, waistY - 0.28f, -0.11f)
            val sBot = MedievalCharacterSculptor.Vec3(-0.26f, waistY - 0.54f, -0.26f)
            mb.addBoneTube(sTop, sBot, 0.024f, 0.014f, 0.018f, 0.010f, jPelvis, jPelvis, M_LEATHER, 0.34f, 0.24f, 0.18f, rings = 3, segs = 6)
            mb.addSculptedDome(sTop.x, sTop.y, sTop.z, 0.026f, 0.022f, 0.016f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jPelvis, M_GOLD, spec.accentR, spec.accentG, spec.accentB)
            mb.addSculptedDome(sMid.x, sMid.y, sMid.z, 0.022f, 0.018f, 0.014f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jPelvis, M_GOLD, spec.accentR, spec.accentG, spec.accentB)
            mb.addSculptedDome(sBot.x, sBot.y, sBot.z, 0.020f, 0.028f, 0.014f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jPelvis, M_GOLD, spec.accentR, spec.accentG, spec.accentB)
        }
        // Diagonal leather sword-belt baldric with brass buckle on heavy armored troops
        if ((spec.hasTassets || spec.hasGorget) && !spec.hasSash && spec.tabardStyle != 3) {
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(0.19f, neckY - 0.08f, 0.11f),
                MedievalCharacterSculptor.Vec3(-0.18f, waistY + 0.02f, 0.125f),
                0.028f, 0.012f, 0.028f, 0.012f,
                jChest, jPelvis, M_LEATHER, spec.leatherR * 0.82f, spec.leatherG * 0.78f, spec.leatherB * 0.74f, rings = 4, segs = 6
            )
            mb.addSculptedDome(0.015f, (neckY + waistY) * 0.50f - 0.02f, 0.158f, 0.028f, 0.028f, 0.014f, -1.2f, 1.2f, -1.2f, 1.2f, 3, 8, jChest, M_GOLD, spec.accentR, spec.accentG, spec.accentB)
        }
        // Leather tasset suspension straps on hips
        if (spec.hasTassets) {
            for (side in intArrayOf(-1, 1)) {
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(side * 0.15f, waistY + 0.02f, 0.12f),
                    MedievalCharacterSculptor.Vec3(side * 0.16f, waistY - 0.18f, 0.14f),
                    0.016f, 0.008f, 0.014f, 0.008f,
                    jPelvis, jPelvis, M_LEATHER, spec.leatherR * 0.86f, spec.leatherG * 0.82f, spec.leatherB * 0.78f, rings = 2, segs = 6
                )
                mb.addSculptedDome(side * 0.155f, waistY + 0.01f, 0.132f, 0.013f, 0.013f, 0.009f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jPelvis, M_GOLD, spec.accentR, spec.accentG, spec.accentB)
            }
        }
        // Leather utility belt pouch on right hip with overlapping flap & brass clasp buckle
        if (spec.hasBeltPouch) {
            mb.addSculptedDome(0.20f, waistY - 0.02f, 0.05f, 0.042f, 0.058f, 0.036f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 3, 8, jPelvis, M_LEATHER, spec.leatherR * 0.92f, spec.leatherG * 0.88f, spec.leatherB * 0.84f)
            mb.addSculptedDome(0.236f, waistY - 0.018f, 0.05f, 0.010f, 0.016f, 0.014f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jPelvis, M_GOLD, spec.accentR, spec.accentG, spec.accentB)
        }
    }

    fun addHorseBardingAndTack(
        mb: MedievalCharacterSculptor.MeshBuilder,
        spec: HorseModelSpec,
        headBaseX: Float, headBaseY: Float,
        pWithers: MedievalCharacterSculptor.Vec3,
        jPelvis: Int, jSpine: Int, jWithers: Int, jNeck: Int, jHead: Int
    ) {
        val mR = spec.metalR; val mG = spec.metalG; val mB = spec.metalB
        val bR = spec.bardingR; val bG = spec.bardingG; val bB = spec.bardingB
        val bulk = spec.bulkScale
        val isCataphract = spec.armor == HorseArmorStyle.SCALE_CATAPHRACT
        val isGothic = spec.armor == HorseArmorStyle.GOTHIC_PLATE_BARDING
        val isSteppe = spec.armor == HorseArmorStyle.STEPPE_TACK
        val isDesert = spec.armor == HorseArmorStyle.DESERT_SILK
        val isHeavyLamellar = isCataphract || isSteppe || isDesert
        val armorMat = when {
            isCataphract || isSteppe -> M_LAMELLAR
            isGothic -> M_STEEL
            spec.armor == HorseArmorStyle.FUR_SADDLE -> M_HORSEHAIR
            else -> M_CLOTH
        }

        val headLenX = 0.42f
        val headDropY = 0.44f
        val tiltSin = 0.72f
        val tiltCos = 0.69f
        val muzzleX = headBaseX + headLenX * 0.88f
        val muzzleY = headBaseY - headDropY * 0.88f

        // 1) BRIDLE, BROWBAND, BIT RINGS, CRUPPER, STIRRUPS & SWEEPING CURVED REINS (Image 2!)
        // Noseband wrapping cleanly around upper muzzle
        mb.addLoft(rings = 3, segs = 16, matLayer = M_LEATHER, cr = 0.24f, cg = 0.16f, cb = 0.11f, capBottom = false, capTop = false) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            val ry = 0.106f
            val rz = 0.088f
            val cx = muzzleX - t * 0.025f
            val cy = muzzleY + t * 0.028f
            out.x = cx + sa * ry * tiltSin
            out.y = cy + sa * ry * tiltCos
            out.z = ca * rz
            out.nx = sa * tiltSin; out.ny = sa * tiltCos; out.nz = ca
            out.ao = 0.82f + sin(t * PI.toFloat()) * 0.10f
            out.j0 = jHead; out.w0 = 1f
        }
        // Brass brow-band across forehead
        mb.addRivetRing(headBaseX + 0.06f, headBaseY + 0.08f, 0f, 0.03f, 0.118f, 5, 0.0085f, jHead, M_GOLD, 0.92f, 0.76f, 0.36f, startAngle = -1.2f, endAngle = 1.2f)
        for (side in intArrayOf(-1, 1)) {
            val zS = side * 0.132f
            // Cheek straps linking noseband/bit up to poll
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(muzzleX - 0.01f, muzzleY, side * 0.088f),
                MedievalCharacterSculptor.Vec3(headBaseX + 0.04f, headBaseY + 0.06f, zS),
                0.011f, 0.007f, 0.011f, 0.007f,
                jHead, jHead, M_LEATHER, 0.26f, 0.17f, 0.11f, rings = 3, segs = 6
            )
            // Forged brass bit ring at mouth corners & temple bridle rosette boss
            mb.addSculptedDome(
                muzzleX + 0.01f, muzzleY - 0.035f, side * 0.088f,
                0.026f, 0.026f, 0.010f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                3, 8, jHead, M_GOLD, 0.90f, 0.74f, 0.34f
            )
            mb.addSculptedDome(
                headBaseX + 0.06f, headBaseY + 0.055f, side * 0.138f,
                0.020f, 0.020f, 0.010f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                3, 8, jHead, M_GOLD, 0.94f, 0.80f, 0.38f
            )
            // Natural slack sweeping leather reins curving gracefully below throatlatch (Image 2!)
            val r0 = MedievalCharacterSculptor.Vec3(muzzleX + 0.01f, muzzleY - 0.035f, side * 0.092f)
            val r1 = MedievalCharacterSculptor.Vec3(0.92f, 1.28f, side * 0.165f)
            val r2 = MedievalCharacterSculptor.Vec3(0.64f, 1.26f, side * 0.220f)
            val r3 = MedievalCharacterSculptor.Vec3(0.32f, 1.50f, side * 0.180f)
            mb.addBoneTube(r0, r1, 0.010f, 0.007f, 0.010f, 0.007f, jHead, jNeck, M_LEATHER, 0.24f, 0.16f, 0.10f, rings = 3, segs = 6)
            mb.addBoneTube(r1, r2, 0.010f, 0.007f, 0.010f, 0.007f, jNeck, jWithers, M_LEATHER, 0.24f, 0.16f, 0.10f, rings = 3, segs = 6)
            mb.addBoneTube(r2, r3, 0.010f, 0.007f, 0.010f, 0.007f, jWithers, jSpine, M_LEATHER, 0.24f, 0.16f, 0.10f, rings = 3, segs = 6)

            // Stirrup leathers hanging snugly along saddle fenders + forged iron open stirrup
            val zs = side * (0.330f * bulk)
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(0.02f, 1.28f, zs * 0.96f),
                MedievalCharacterSculptor.Vec3(0.02f, 0.72f, zs),
                0.014f, 0.008f, 0.014f, 0.008f,
                jSpine, jSpine, M_LEATHER, 0.30f, 0.20f, 0.14f, rings = 3, segs = 6
            )
            mb.addBoneTube(MedievalCharacterSculptor.Vec3(0.02f, 0.72f, zs), MedievalCharacterSculptor.Vec3(-0.048f, 0.62f, zs), 0.009f, 0.007f, 0.008f, 0.007f, jSpine, jSpine, M_IRON, 0.42f, 0.45f, 0.50f, rings = 2, segs = 6)
            mb.addBoneTube(MedievalCharacterSculptor.Vec3(0.02f, 0.72f, zs), MedievalCharacterSculptor.Vec3(0.088f, 0.62f, zs), 0.009f, 0.007f, 0.008f, 0.007f, jSpine, jSpine, M_IRON, 0.42f, 0.45f, 0.50f, rings = 2, segs = 6)
            mb.addBoneTube(MedievalCharacterSculptor.Vec3(-0.050f, 0.62f, zs), MedievalCharacterSculptor.Vec3(0.090f, 0.62f, zs), 0.012f, 0.022f, 0.012f, 0.022f, jSpine, jSpine, M_GOLD, 0.88f, 0.72f, 0.34f, rings = 2, segs = 6)
            // Throat-latch leather strap looping under jaw poll
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(headBaseX + 0.03f, headBaseY + 0.06f, zS),
                MedievalCharacterSculptor.Vec3(headBaseX - 0.03f, headBaseY - 0.14f, side * 0.06f),
                0.010f, 0.006f, 0.010f, 0.006f,
                jHead, jNeck, M_LEATHER, 0.25f, 0.16f, 0.10f, rings = 2, segs = 5
            )
            // Riveted leather pommel breast-tug strap
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(0.32f, 1.46f, side * 0.16f),
                MedievalCharacterSculptor.Vec3(0.38f, 1.24f, side * 0.28f * bulk),
                0.013f, 0.007f, 0.012f, 0.007f,
                jSpine, jWithers, M_LEATHER, 0.28f, 0.18f, 0.12f, rings = 2, segs = 5
            )
            // Crupper leather strap tying back of saddle to tail dock
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(-0.36f, 1.38f, side * 0.08f),
                MedievalCharacterSculptor.Vec3(-0.88f, 1.24f, side * 0.04f),
                0.012f, 0.007f, 0.011f, 0.007f,
                jSpine, jPelvis, M_LEATHER, 0.28f, 0.18f, 0.12f, rings = 3, segs = 6
            )
        }
        // Central chest martingale leather strap running between forelegs to girth
        mb.addBoneTube(
            MedievalCharacterSculptor.Vec3(0.14f, 0.68f, 0f),
            MedievalCharacterSculptor.Vec3(0.76f, 0.92f, 0f),
            0.013f, 0.007f, 0.013f, 0.007f,
            jSpine, jWithers, M_LEATHER, 0.25f, 0.16f, 0.10f, rings = 3, segs = 6
        )
        mb.addBoneTube(
            MedievalCharacterSculptor.Vec3(0.76f, 0.92f, 0f),
            MedievalCharacterSculptor.Vec3(muzzleX + 0.01f, muzzleY - 0.10f, 0f),
            0.011f, 0.006f, 0.010f, 0.006f,
            jWithers, jHead, M_LEATHER, 0.25f, 0.16f, 0.10f, rings = 3, segs = 6
        )

        // 2) FULL-COVERAGE BANNERLORD CHANFRON (Images 2 & 3: forehead plate, nasal ridge bar, hinged cheek-plates & circular eye-ring bezels!)
        if (spec.hasChanfron) {
            val maskMat = when {
                isCataphract || isGothic -> M_STEEL
                isSteppe || isDesert -> M_LAMELLAR
                else -> M_STEEL
            }
            val maskR = if (isSteppe) 0.34f else if (isCataphract) 0.78f else mR
            val maskG = if (isSteppe) 0.28f else if (isCataphract) 0.80f else mG
            val maskB = if (isSteppe) 0.22f else if (isCataphract) 0.84f else mB
            // Full wrapping face plate down nasal bridge
            mb.addLoft(rings = 9, segs = 16, matLayer = maskMat, cr = maskR, cg = maskG, cb = maskB, capBottom = false, capTop = false) { t, a, out ->
                val arc = -1.30f + (a / (PI.toFloat() * 2f)) * 2.60f
                val sa = cos(arc) // +1 at forehead/nasal top ridge, curving down sides
                val ca = sin(arc) // lateral Z
                val ft = 0.02f + t * 0.72f
                val ry = (0.168f * (1f - ft * 0.44f)) + 0.012f
                val rz = (0.156f * (1f - ft * 0.46f)) + (if (ft in 0.10f..0.34f) 0.018f else 0f) + 0.010f
                val cx = headBaseX + ft * headLenX
                val cy = headBaseY - ft * headDropY
                out.x = cx + sa * ry * tiltSin
                out.y = cy + sa * ry * tiltCos
                out.z = ca * rz
                out.nx = 0.32f + sa * tiltSin * 0.6f
                out.ny = sa * tiltCos * 0.85f
                out.nz = ca
                out.ao = 0.90f + sa * 0.08f
                out.j0 = jHead; out.w0 = 1f
            }
            // Gleaming polished steel central nasal ridge bar running from poll to muzzle tip (Image 3!)
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(headBaseX + 0.10f, headBaseY + 0.145f, 0f),
                MedievalCharacterSculptor.Vec3(headBaseX + 0.37f, headBaseY - 0.185f, 0f),
                0.032f, 0.012f, 0.024f, 0.010f,
                jHead, jHead, M_STEEL, 0.90f, 0.92f, 0.96f, rings = 5, segs = 8
            )
            // Forehead rondel boss + spike finial (Cataphract / Gothic)
            mb.addSculptedDome(
                headBaseX + 0.145f, headBaseY + 0.098f, 0f,
                0.042f, 0.042f, 0.020f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                3, 10, jHead, if (isSteppe || isDesert) M_GOLD else M_STEEL, 0.92f, 0.86f, 0.72f
            )
            if (isCataphract || isGothic) {
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(headBaseX + 0.155f, headBaseY + 0.108f, 0f),
                    MedievalCharacterSculptor.Vec3(headBaseX + 0.225f, headBaseY + 0.185f, 0f),
                    0.020f, 0.020f, 0.004f, 0.004f,
                    jHead, jHead, M_STEEL, 0.90f, 0.92f, 0.96f, rings = 3, segs = 8
                )
            }
            // Hinged sculpted steel cheek-plates (jowl guards) & circular riveted eye-ring bezels (Images 2 & 3!)
            for (side in intArrayOf(-1, 1)) {
                val eyeX = headBaseX + 0.145f
                val eyeY = headBaseY - 0.075f
                val eyeZ = side * 0.114f
                // Raised circular eye-ring armor bezel framing the dark living eye
                mb.addSculptedDome(
                    eyeX, eyeY, eyeZ,
                    0.042f, 0.036f, 0.012f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                    3, 12, jHead, if (isSteppe) M_GOLD else M_STEEL, 0.88f, 0.84f, 0.74f
                )
                // Re-stamp dark open eye recess cleanly inside bezel
                mb.addSculptedDome(
                    eyeX + 0.008f, eyeY, eyeZ + side * 0.007f,
                    0.022f, 0.019f, 0.010f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                    2, 8, jHead, M_IRON, 0.05f, 0.04f, 0.04f
                )
                // Rounded hinged steel cheek-guard over masseter jowl (Image 2!)
                mb.addSculptedDome(
                    headBaseX + 0.085f, headBaseY - 0.155f, side * 0.128f,
                    0.086f, 0.095f, 0.028f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                    4, 12, jHead, maskMat, maskR * 0.96f, maskG * 0.96f, maskB * 0.98f
                )
            }
        }

        // Noble poll plume rising proudly between ears
        if (spec.hasPlume) {
            mb.addLoft(rings = 6, segs = 8, matLayer = M_CLOTH, cr = 0.92f, cg = 0.88f, cb = 0.82f) { t, a, out ->
                val ca = cos(a); val sa = sin(a)
                val r = 0.026f + sin(t * PI.toFloat()) * 0.038f
                out.x = headBaseX - 0.03f - t * 0.12f + ca * r
                out.y = headBaseY + 0.22f + sin(t * 2.2f) * 0.14f - t * 0.08f
                out.z = sa * r
                out.nx = -0.35f; out.ny = 0.7f; out.nz = sa; out.ao = 0.94f
                out.j0 = jHead; out.w0 = 1f
            }
        }

        // 3) ARTICULATED 9-LAME OVERLAPPING CRINET NECK ARMOR (Image 2!)
        if (spec.hasCrinet) {
            val lames = 9
            for (li in 0 until lames) {
                val t0 = li.toFloat() / lames
                val t1 = ((li + 1.18f) / lames).coerceAtMost(1.0f)
                val crinetMat = if (isGothic) M_STEEL else if (isSteppe) M_LAMELLAR else M_STEEL
                val lr = if (isSteppe) 0.40f else if (isCataphract) (0.76f + (li % 2) * 0.05f) else mR
                val lg = if (isSteppe) 0.34f else if (isCataphract) (0.78f + (li % 2) * 0.05f) else mG
                val lb = if (isSteppe) 0.28f else if (isCataphract) (0.82f + (li % 2) * 0.05f) else mB
                mb.addLoft(rings = 2, segs = 14, matLayer = crinetMat, cr = lr, cg = lg, cb = lb, capBottom = false, capTop = false) { u, a, out ->
                    val t = t0 + u * (t1 - t0)
                    val arc = -1.70f + (a / (PI.toFloat() * 2f)) * 3.40f
                    val sa = cos(arc) // +1 top crest
                    val ca = sin(arc) // lateral Z
                    val nx = 0.46f + t * 0.48f + sin(t * PI.toFloat()) * 0.065f
                    val ny = 1.10f + t * 0.72f + sin(t * PI.toFloat() * 0.85f) * 0.085f
                    val lipOut = if (u < 0.25f) 0.012f else 0.002f
                    val ry = (0.348f * (1f - t * 0.56f) + sin(t * PI.toFloat()) * 0.032f) * bulk + lipOut
                    val rz = (0.246f * (1f - t * 0.48f)) * bulk + lipOut
                    out.x = nx - sa * (0.15f * (1f - t * 0.32f))
                    out.y = ny + sa * ry
                    out.z = ca * rz
                    out.nx = 0.46f; out.ny = sa * 0.85f; out.nz = ca
                    out.ao = (0.74f + u * 0.24f) * (0.84f + sa * 0.14f)
                    out.j0 = jNeck; out.w0 = (1f - t * 0.70f).coerceIn(0f, 1f); out.j1 = jHead; out.w1 = (t * 0.70f).coerceIn(0f, 1f)
                }
            }
            // Forged gilded dorsal crest spine bar linking all 9 crinet neck lames
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(0.32f, 1.44f, 0f),
                MedievalCharacterSculptor.Vec3(0.84f, 1.98f, 0f),
                0.018f, 0.012f, 0.016f, 0.010f,
                jNeck, jHead, M_GOLD, 0.90f, 0.76f, 0.36f, rings = 5, segs = 6
            )
        }

        // 4) HEROIC HEAVY FRONT PEYTRAL SKIRT, EMBOSSED SHIELD BOSSES & SHOULDER FLAPS (Images 2 & 3!)
        if (spec.hasPeytral || isHeavyLamellar || isGothic) {
            val peyR = when {
                isCataphract -> 0.42f
                isSteppe -> 0.34f
                isDesert -> 0.56f
                else -> mR * 0.86f
            }
            val peyG = when {
                isCataphract -> 0.44f
                isSteppe -> 0.27f
                isDesert -> 0.44f
                else -> mG * 0.86f
            }
            val peyB = when {
                isCataphract -> 0.48f
                isSteppe -> 0.21f
                isDesert -> 0.28f
                else -> mB * 0.88f
            }
            val skirtMat = if (isGothic) M_STEEL else M_LAMELLAR
            // Heavy draped square-fronted breast apron hanging straight down from chest to below elbows
            mb.addLoft(rings = 7, segs = 16, matLayer = skirtMat, cr = peyR, cg = peyG, cb = peyB, capBottom = false, capTop = false) { t, a, out ->
                val arc = -1.45f + (a / (PI.toFloat() * 2f)) * 2.90f
                val ca = cos(arc) // +1 straight forward (+X)
                val sa = sin(arc) // lateral Z
                val flare = 1f + t * 0.14f
                val ripple = sin(arc * 6f) * 0.010f * t
                out.x = 0.62f + ca * (0.31f * bulk * flare + ripple)
                out.y = 1.24f - t * 0.74f
                out.z = sa * (0.355f * bulk * flare)
                out.nx = ca * 0.88f; out.ny = -0.10f; out.nz = sa
                out.ao = (0.86f - t * 0.22f + sin(arc * 6f) * 0.05f).coerceIn(0.55f, 1.02f)
                out.j0 = jWithers; out.w0 = 1f
            }
            // Dark riveted leather / gold bottom fringe hem border on chest apron
            mb.addLoft(rings = 2, segs = 16, matLayer = if (isCataphract) M_STEEL else M_GOLD, cr = 0.76f, cg = 0.66f, cb = 0.46f, capBottom = false, capTop = false) { t, a, out ->
                val arc = -1.45f + (a / (PI.toFloat() * 2f)) * 2.90f
                val ca = cos(arc); val sa = sin(arc)
                val flare = 1.14f
                out.x = 0.62f + ca * (0.315f * bulk * flare)
                out.y = 0.50f - t * 0.055f
                out.z = sa * (0.360f * bulk * flare)
                out.nx = ca; out.ny = -0.15f; out.nz = sa; out.ao = 0.90f
                out.j0 = jWithers; out.w0 = 1f
            }

            if (isCataphract) {
                // Image 2: Large dead-center embossed circular shield medallion boss + vertical fluted lamellar shoulder drapes!
                mb.addSculptedDome(0.955f, 0.92f, 0f, 0.048f, 0.145f, 0.145f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 5, 16, jWithers, M_STEEL, 0.84f, 0.86f, 0.90f)
                mb.addSculptedDome(0.985f, 0.92f, 0f, 0.028f, 0.068f, 0.068f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 4, 12, jWithers, M_GOLD, 0.90f, 0.78f, 0.46f)
                // Vertical rectangular fluted steel lamellar shoulder/foreleg flank plates (Image 2!)
                for (side in intArrayOf(-1, 1)) {
                    for (row in 0..5) {
                        val ry = 1.18f - row * 0.115f
                        mb.addBoneTube(
                            MedievalCharacterSculptor.Vec3(0.32f, ry, side * (0.355f * bulk + 0.012f)),
                            MedievalCharacterSculptor.Vec3(0.68f, ry, side * (0.340f * bulk + 0.012f)),
                            0.016f, 0.062f, 0.016f, 0.062f,
                            jWithers, jWithers, M_STEEL, 0.76f + (row % 2) * 0.06f, 0.78f + (row % 2) * 0.06f, 0.82f + (row % 2) * 0.06f, rings = 2, segs = 6
                        )
                    }
                }
            } else {
                // Image 3: Twin embossed circular domed chest medallions flanking center + triple riveted horizontal brass straps!
                for (side in intArrayOf(-1, 1)) {
                    val mx = 0.895f
                    val my = 0.96f
                    val mz = side * (0.165f * bulk)
                    mb.addSculptedDome(mx, my, mz, 0.042f, 0.105f, 0.105f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 4, 14, jWithers, M_STEEL, 0.78f, 0.80f, 0.84f)
                    mb.addSculptedDome(mx + 0.025f, my, mz + side * 0.012f, 0.022f, 0.042f, 0.042f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 3, 10, jWithers, M_GOLD, 0.90f, 0.76f, 0.38f)
                }
                for (sy in floatArrayOf(1.10f, 0.96f, 0.80f)) {
                    mb.addLoft(rings = 2, segs = 14, matLayer = M_LEATHER, cr = 0.32f, cg = 0.22f, cb = 0.14f, capBottom = false, capTop = false) { t, a, out ->
                        val arc = -1.42f + (a / (PI.toFloat() * 2f)) * 2.84f
                        val ca = cos(arc); val sa = sin(arc)
                        out.x = 0.62f + ca * (0.338f * bulk)
                        out.y = sy - t * 0.028f
                        out.z = sa * (0.376f * bulk)
                        out.nx = ca; out.ny = 0f; out.nz = sa; out.ao = 0.92f
                        out.j0 = jWithers; out.w0 = 1f
                    }
                }
            }
        } else {
            // Image 3 (background right Western knight charger): sleek curved riveted leather breastplate with hanging brass medallions!
            for (side in intArrayOf(-1, 1)) {
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(0.36f, 1.24f, side * (0.31f * bulk)),
                    MedievalCharacterSculptor.Vec3(0.84f, 1.04f, side * 0.10f),
                    0.024f, 0.010f, 0.024f, 0.010f,
                    jSpine, jWithers, M_LEATHER, 0.28f, 0.18f, 0.12f, rings = 4, segs = 6
                )
                mb.addSculptedDome(0.76f, 1.08f, side * (0.20f * bulk), 0.028f, 0.036f, 0.036f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 3, 8, jWithers, M_GOLD, 0.92f, 0.76f, 0.36f)
            }
            mb.addSculptedDome(0.87f, 1.03f, 0f, 0.034f, 0.048f, 0.048f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 3, 10, jWithers, M_GOLD, 0.92f, 0.76f, 0.36f)
        }

        // 5) DRAPED CROUP / HAUNCH ARMOR & FULL CAPARISON CLOTH SKIRTS (Images 2 & 3!)
        when (spec.armor) {
            HorseArmorStyle.FULL_CAPARISON, HorseArmorStyle.GOTHIC_PLATE_BARDING -> {
                val drop = if (isGothic) 0.18f else 0.26f
                mb.addLoft(rings = 8, segs = 20, matLayer = if (isGothic) M_STEEL else M_CLOTH, cr = if (isGothic) mR else bR, cg = if (isGothic) mG else bG, cb = if (isGothic) mB else bB, capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val x = -0.94f + t * 1.62f
                    val skirtDrop = (-sa).coerceAtLeast(0f).pow(1.35f) * drop
                    val pleats = 1f + sin(t * 28f) * 0.024f * (-sa).coerceAtLeast(0f)
                    out.x = x
                    out.y = 1.09f + sa * 0.338f * bulk - skirtDrop
                    out.z = ca * (0.334f * bulk * pleats)
                    out.nx = 0f; out.ny = sa; out.nz = ca
                    out.ao = 0.90f - (-sa).coerceAtLeast(0f) * 0.16f + sin(t * 28f) * 0.05f * (-sa).coerceAtLeast(0f)
                    out.j0 = if (t < 0.5f) jPelvis else jSpine; out.w0 = 1f
                }
                for (side in intArrayOf(-1, 1)) {
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(-0.92f, 1.09f - 0.33f * bulk - drop * 0.85f, side * 0.338f * bulk),
                        MedievalCharacterSculptor.Vec3(0.66f, 1.09f - 0.33f * bulk - drop * 0.85f, side * 0.338f * bulk),
                        0.012f, 0.010f, 0.012f, 0.010f,
                        jPelvis, jSpine, M_GOLD, 0.92f, 0.76f, 0.36f, rings = 5, segs = 6
                    )
                }
            }
            HorseArmorStyle.SCALE_CATAPHRACT, HorseArmorStyle.STEPPE_TACK, HorseArmorStyle.DESERT_SILK -> {
                // Studded lamellar/mail croup armor draping cleanly across the hindquarters (Image 3!)
                val cR = if (isCataphract) 0.48f else if (isSteppe) 0.34f else 0.68f
                val cG = if (isCataphract) 0.50f else if (isSteppe) 0.27f else 0.56f
                val cB = if (isCataphract) 0.54f else if (isSteppe) 0.21f else 0.36f
                mb.addLoft(rings = 7, segs = 18, matLayer = M_LAMELLAR, cr = cR, cg = cG, cb = cB, capBottom = false, capTop = false) { t, a, out ->
                    val arc = -1.65f + (a / (PI.toFloat() * 2f)) * 3.30f
                    val sa = cos(arc); val ca = sin(arc)
                    val x = -0.96f + t * 0.62f
                    val croupRadY = 0.29f + sin(t * PI.toFloat() * 0.8f) * 0.06f
                    val croupRadZ = 0.31f + sin(t * PI.toFloat() * 0.8f) * 0.05f
                    out.x = x
                    out.y = 1.07f + sa * croupRadY * bulk
                    out.z = ca * croupRadZ * bulk
                    out.nx = -0.25f; out.ny = sa * 0.8f; out.nz = ca
                    out.ao = 0.84f + sa * 0.14f
                    out.j0 = jPelvis; out.w0 = 1f
                }
                // Brass trim edging across croup bottom hem
                for (side in intArrayOf(-1, 1)) {
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(-0.92f, 0.94f, side * (0.31f * bulk)),
                        MedievalCharacterSculptor.Vec3(-0.36f, 0.94f, side * (0.32f * bulk)),
                        0.011f, 0.009f, 0.011f, 0.009f,
                        jPelvis, jPelvis, M_GOLD, 0.88f, 0.72f, 0.34f, rings = 4, segs = 6
                    )
                }
            }
            HorseArmorStyle.FUR_SADDLE -> {
                mb.addLoft(rings = 7, segs = 18, matLayer = M_HORSEHAIR, cr = 0.36f, cg = 0.30f, cb = 0.24f, capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val x = -0.62f + t * 1.10f
                    val tuft = sin(a * 9f + t * 14f) * 0.008f
                    out.x = x
                    out.y = 1.08f + sa * (0.335f * bulk + tuft) - (-sa).coerceAtLeast(0f) * 0.10f
                    out.z = ca * (0.328f * bulk + tuft)
                    out.nx = 0f; out.ny = sa; out.nz = ca; out.ao = 0.88f + sin(a * 9f) * 0.06f
                    out.j0 = jSpine; out.w0 = 1f
                }
                for (side in intArrayOf(-1, 1)) {
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(-0.60f, 0.90f, side * (0.328f * bulk)),
                        MedievalCharacterSculptor.Vec3(0.46f, 0.90f, side * (0.328f * bulk)),
                        0.013f, 0.011f, 0.013f, 0.011f,
                        jSpine, jSpine, M_LEATHER, 0.28f, 0.19f, 0.13f, rings = 4, segs = 6
                    )
                }
            }
            else -> Unit
        }
        // Raider / horse archer leather saddlebags behind cantle with brass clasps & strap buckles
        if (spec.hasSaddleBags) {
            for (side in intArrayOf(-1, 1)) {
                mb.addSculptedDome(-0.50f, 1.14f, side * (0.33f * bulk), 0.14f, 0.12f, 0.072f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 3, 8, jPelvis, M_LEATHER, 0.42f, 0.30f, 0.20f)
                mb.addSculptedDome(-0.50f, 1.15f, side * (0.398f * bulk), 0.018f, 0.022f, 0.010f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jPelvis, M_GOLD, 0.90f, 0.74f, 0.34f)
            }
        }
    }
}
