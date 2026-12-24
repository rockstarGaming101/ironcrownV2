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
                mb.addLoft(rings = 5, segs = 10, matLayer = M_HORSEHAIR, cr = hR, cg = hG, cb = hB) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val taper = (1f - t * (if (spec.face == FaceStyle.LONG_BEARD_BRAID) 0.62f else 0.38f)).coerceAtLeast(0.25f)
                    val arc = (a / (PI.toFloat() * 2f) - 0.5f) * PI.toFloat() * 0.92f
                    out.x = hx + sin(arc) * 0.082f * taper
                    out.y = hy - 0.03f - t * len
                    out.z = hz + cos(arc) * 0.104f * (0.85f + 0.25f * sin(t * PI.toFloat())) + sa * 0.018f
                    out.nx = sin(arc) * 0.6f; out.ny = -0.35f; out.nz = cos(arc)
                    out.ao = 0.78f + (1f - t) * 0.18f
                    out.j0 = jHead; out.w0 = 1f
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
                }
            }
            FaceStyle.BEARD_TRIM -> {
                mb.addSculptedDome(hx, hy - 0.068f, hz + 0.02f, 0.088f, 0.068f, 0.098f, -1.2f, 0.25f, -1.35f, 1.35f, 4, 8, jHead, M_HORSEHAIR, hR, hG, hB)
            }
            FaceStyle.STUBBLE -> {
                mb.addSculptedDome(hx, hy - 0.065f, hz + 0.018f, 0.084f, 0.056f, 0.094f, -1.1f, 0.1f, -1.25f, 1.25f, 3, 6, jHead, M_HORSEHAIR, hR * 0.85f + spec.skinR * 0.15f, hG * 0.85f + spec.skinG * 0.15f, hB * 0.85f + spec.skinB * 0.15f)
            }
            FaceStyle.CLEAN -> Unit
        }

        // Flowing long hair down back of head/neck
        if (spec.hasLongHair || spec.helmet == HelmetStyle.NONE_HAIR) {
            mb.addLoft(rings = 5, segs = 10, matLayer = M_HORSEHAIR, cr = hR, cg = hG, cb = hB) { t, a, out ->
                val arc = PI.toFloat() * 0.72f + (a / (PI.toFloat() * 2f)) * (PI.toFloat() * 1.56f)
                val ca = cos(arc); val sa = sin(arc)
                val flare = 0.112f + t * 0.032f
                out.x = hx + sin(arc) * flare
                out.y = hy + 0.09f - t * (if (spec.hasLongHair) 0.27f else 0.18f)
                out.z = hz + cos(arc) * (0.118f + t * 0.025f)
                out.nx = sin(arc); out.ny = -0.15f; out.nz = cos(arc)
                out.ao = 0.84f - t * 0.14f
                out.j0 = jHead; out.w0 = 1f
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
                // Tightly wrapped head scarf / keffiyeh
                mb.addLoft(rings = 5, segs = 14, matLayer = M_CLOTH, cr = cR * 0.90f, cg = cG * 0.90f, cb = cB * 0.88f) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val r = 0.118f + sin(t * PI.toFloat()) * 0.018f
                    out.x = hx + ca * r
                    out.y = hy + 0.015f + t * 0.115f
                    out.z = hz + sa * (r * 1.06f) - t * 0.028f
                    out.nx = ca; out.ny = t * 0.6f; out.nz = sa
                    out.ao = 0.88f + sin(a * 4f) * 0.05f
                    out.j0 = jHead; out.w0 = 1f
                }
            }
            HelmetStyle.COIF_HOOD -> {
                // Padded medieval archer's chaperon/coif hood with drooping tail
                mb.addSculptedDome(hx, hy + 0.03f, hz - 0.005f, 0.118f, 0.136f, 0.126f, -0.22f, 1.54f, 0f, PI.toFloat() * 2f, 5, 14, jHead, M_CLOTH, cR, cG, cB)
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.11f, hz - 0.09f),
                    MedievalCharacterSculptor.Vec3(hx, hy - 0.04f, hz - 0.20f),
                    0.068f, 0.062f, 0.022f, 0.018f,
                    jHead, jHead, M_CLOTH, cR * 0.90f, cG * 0.90f, cB * 0.90f, rings = 4, segs = 8
                )
            }
            HelmetStyle.FUR_CAP -> {
                // Thick Northern/Steppe fur-brimmed conical cap
                mb.addSculptedDome(hx, hy + 0.04f, hz, 0.114f, 0.145f, 0.120f, 0.0f, 1.54f, 0f, PI.toFloat() * 2f, 5, 12, jHead, M_CLOTH, cR * 0.88f, cG * 0.84f, cB * 0.78f)
                mb.addLoft(rings = 3, segs = 14, matLayer = M_HORSEHAIR, cr = 0.44f, cg = 0.36f, cb = 0.28f) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val swell = 0.126f + sin(t * PI.toFloat()) * 0.022f + sin(a * 7f) * 0.008f
                    out.x = hx + ca * swell
                    out.y = hy + 0.015f + t * 0.078f
                    out.z = hz + sa * (swell * 1.04f)
                    out.nx = ca; out.ny = 0.18f; out.nz = sa
                    out.ao = 0.84f + sin(a * 7f) * 0.07f
                    out.j0 = jHead; out.w0 = 1f
                }
            }
            HelmetStyle.TARTAN_HOOD -> {
                // Highland wool hood with brow brooch band
                mb.addSculptedDome(hx, hy + 0.03f, hz, 0.120f, 0.138f, 0.126f, -0.18f, 1.54f, 0f, PI.toFloat() * 2f, 5, 14, jHead, M_CLOTH, cR, cG, cB)
                mb.addLoft(rings = 2, segs = 14, matLayer = M_LEATHER, cr = lR, cg = lG, cb = lB, capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    out.x = hx + ca * 0.122f
                    out.y = hy + 0.04f + t * 0.028f
                    out.z = hz + sa * 0.128f
                    out.nx = ca; out.ny = 0.1f; out.nz = sa; out.ao = 0.90f
                    out.j0 = jHead; out.w0 = 1f
                }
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
                // Riveted iron brow band & brim rivets
                mb.addRivetRing(hx, hy + 0.038f, hz, 0.126f, 0.134f, 14, 0.005f, jHead, M_GOLD, aR * 0.82f, aG * 0.76f, aB * 0.60f)
                mb.addRivetRing(hx, hy - 0.010f, hz, 0.214f, 0.229f, 16, 0.0045f, jHead, M_IRON, mR * 0.6f, mG * 0.6f, mB * 0.64f)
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
                // Swept rear articulated tail lames
                mb.addLoft(rings = 5, segs = 12, matLayer = M_STEEL, cr = mR * 0.94f, cg = mG * 0.94f, cb = mB * 0.98f, capBottom = false, capTop = false) { t, a, out ->
                    val arc = PI.toFloat() * 0.58f + (a / (PI.toFloat() * 2f)) * (PI.toFloat() * 0.84f)
                    val rx = 0.122f + t * 0.028f
                    val lame = sin(t * PI.toFloat() * 4f) * 0.004f
                    out.x = hx + sin(arc) * rx
                    out.y = hy - 0.01f - t * 0.105f
                    out.z = hz - 0.08f - t * 0.128f + cos(arc) * 0.06f + lame
                    out.nx = sin(arc) * 0.5f; out.ny = 0.45f; out.nz = -0.75f
                    out.ao = 0.88f - t * 0.14f + lame * 10f; out.j0 = jHead; out.w0 = 1f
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
            }
            HelmetStyle.CATAPHRACT_MASKED -> {
                // Iconic Byzantine/Cataphract gilded iron war-mask & full fluted spangen helm
                mb.addSculptedDome(hx, hy + 0.03f, hz, 0.130f, 0.172f, 0.136f, -0.42f, 1.54f, 0f, PI.toFloat() * 2f, 8, 18, jHead, M_STEEL, mR, mG, mB, ridgeZ = 0.26f)
                mb.addRivetRing(hx, hy + 0.044f, hz, 0.134f, 0.140f, 14, 0.0055f, jHead, M_GOLD, aR, aG, aB)
                // Full sculpted gilded iron face mask
                mb.addSculptedDome(hx, hy - 0.01f, hz + 0.028f, 0.104f, 0.118f, 0.112f, -1.05f, 0.72f, -1.25f, 1.25f, 6, 12, jHead, M_GOLD, aR, aG, aB, ridgeZ = 0.20f)
                // Dark eye-slits
                for (side in intArrayOf(-1, 1)) {
                    mb.addSculptedDome(hx + side * 0.038f, hy + 0.022f, hz + 0.128f, 0.022f, 0.008f, 0.012f, -0.5f, 0.5f, -0.8f, 0.8f, 2, 4, jHead, M_IRON, 0.08f, 0.08f, 0.10f)
                }
            }
            HelmetStyle.NORSE_SPECTACLE -> {
                // Vendel/Gjermundbu iron spectacle helm with riveted brow, eye guards & gilded comb
                mb.addSculptedDome(hx, hy + 0.032f, hz, 0.125f, 0.150f, 0.132f, -0.22f, 1.54f, 0f, PI.toFloat() * 2f, 8, 18, jHead, M_STEEL, mR, mG, mB, ridgeZ = 0.22f)
                mb.addRivetRing(hx, hy + 0.044f, hz, 0.129f, 0.136f, 14, 0.0052f, jHead, M_GOLD, aR * 0.90f, aG * 0.84f, aB * 0.68f)
                mb.addSculptedDome(hx, hy + 0.018f, hz + 0.118f, 0.092f, 0.052f, 0.028f, -0.8f, 0.8f, -1.25f, 1.25f, 4, 10, jHead, M_IRON, 0.30f, 0.32f, 0.35f)
                // Raised brass medial ridge
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.185f, hz + 0.02f),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.06f, hz + 0.13f),
                    0.014f, 0.012f, 0.012f, 0.010f,
                    jHead, jHead, M_GOLD, aR * 0.88f, aG * 0.84f, aB * 0.72f, rings = 3, segs = 6
                )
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
                // Pointed wolf ears
                for (side in intArrayOf(-1, 1)) {
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(hx + side * 0.075f, hy + 0.15f, hz + 0.02f),
                        MedievalCharacterSculptor.Vec3(hx + side * 0.105f, hy + 0.26f, hz + 0.03f),
                        0.032f, 0.024f, 0.008f, 0.008f,
                        jHead, jHead, M_HORSEHAIR, 0.32f, 0.29f, 0.26f, rings = 3, segs = 6
                    )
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
            }
            HelmetStyle.HIGHBORN_CORONET -> {
                // Highland Celtic bronze & iron open coronet circlet over hair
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
            }
            HelmetStyle.CROWN_HELM -> {
                // Royal/Lord Crowned War Bascinet with tall gold spiked crown ring!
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
            }
        }

        addCrest(mb, spec, hx, hy, hz, jHead)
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
                    val swell = 0.036f + sin(t * PI.toFloat()) * 0.032f
                    out.x = hx + ca * swell * 0.6f
                    out.y = hy + 0.19f + sin(t * 2.2f) * 0.07f - t * 0.09f + sa * swell
                    out.z = hz - 0.02f - t * 0.28f
                    out.nx = ca; out.ny = sa; out.nz = -0.35f; out.ao = 0.90f
                    out.j0 = jHead; out.w0 = 1f
                }
            }
            CrestStyle.HORSEHAIR_COMB -> {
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
                        val w = 0.014f + (1f - t * 0.65f) * 0.016f
                        out.x = hx + side * (0.11f + t * 0.12f) + ca * w
                        out.y = hy + 0.12f + t * 0.24f
                        out.z = hz - 0.03f - t * 0.09f + sa * (0.048f * (1f - t * 0.55f))
                        out.nx = side.toFloat(); out.ny = 0.4f; out.nz = sa * 0.4f; out.ao = 0.96f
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
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.21f, hz),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.29f, hz),
                    0.014f, 0.014f, 0.010f, 0.010f,
                    jHead, jHead, M_GOLD, aR, aG, aB, rings = 2, segs = 6
                )
                mb.addSculptedDome(hx, hy + 0.31f, hz, 0.052f, 0.045f, 0.014f, -1.2f, 0.6f, 0f, PI.toFloat() * 2f, 3, 10, jHead, M_GOLD, aR, aG, aB)
            }
            CrestStyle.GOLD_SPIKE -> {
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.17f, hz),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.30f, hz),
                    0.026f, 0.026f, 0.005f, 0.005f,
                    jHead, jHead, M_GOLD, aR, aG, aB, rings = 3, segs = 8
                )
            }
            CrestStyle.BRASS_CROSS -> {
                mb.addBoneTube(
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.18f, hz),
                    MedievalCharacterSculptor.Vec3(hx, hy + 0.28f, hz),
                    0.016f, 0.012f, 0.016f, 0.012f,
                    jHead, jHead, M_GOLD, aR, aG, aB, rings = 2, segs = 6
                )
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
                mb.addSculptedDome(
                    pUp.x + sSign * 0.02f, pUp.y + 0.03f, pUp.z,
                    0.095f, 0.072f, 0.104f, -0.25f, 1.35f, 0f, PI.toFloat() * 2f,
                    4, 10, jUp, M_LEATHER, lR, lG, lB, yawRad = sSign * 0.22f
                )
            }
            PauldronStyle.MAIL_MANTLE -> {
                mb.addSculptedDome(
                    pUp.x + sSign * 0.02f, pUp.y + 0.04f, pUp.z,
                    0.105f, 0.092f, 0.112f, -0.35f, 1.35f, 0f, PI.toFloat() * 2f,
                    4, 10, jUp, M_MAIL, 0.76f, 0.78f, 0.80f
                )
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
            }
            PauldronStyle.TARTAN_SHOULDER -> {
                mb.addSculptedDome(
                    pUp.x + sSign * 0.015f, pUp.y + 0.045f, pUp.z,
                    0.116f, 0.088f, 0.126f, -0.40f, 1.40f, 0f, PI.toFloat() * 2f,
                    4, 12, jUp, M_CLOTH, spec.clothR * 0.90f, spec.clothG * 0.95f, spec.clothB * 0.84f
                )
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
            }
            BackAccessory.SLUNG_SHIELD_BACK -> {
                // Slung curved pavise shield on back for elite crossbowmen
                mb.addLoft(rings = 5, segs = 10, matLayer = M_CLOTH, cr = cR, cg = cG, cb = cB) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val w = 0.22f * (0.85f + 0.15f * sin(t * PI.toFloat()))
                    out.x = ca * w
                    out.y = pelvisY - 0.18f + t * 0.66f
                    out.z = -0.185f + sa * 0.028f - (ca * ca) * 0.035f
                    out.nx = ca * 0.3f; out.ny = 0f; out.nz = -1f
                    out.ao = 0.90f; out.j0 = jChest; out.w0 = 0.65f; out.j1 = jPelvis; out.w1 = 0.35f
                }
            }
            BackAccessory.LORD_BANNER_CREST -> {
                addCapeArc(mb, neckY - 0.03f, 1.06f, 0.27f, 0.24f, M_CLOTH, cR * 0.94f, cG * 0.94f, cB * 0.94f, jChest, jPelvis)
                // Gilded back crest collar ornament
                mb.addSculptedDome(0f, neckY + 0.03f, -0.17f, 0.16f, 0.09f, 0.045f, -0.4f, 1.2f, 0f, PI.toFloat() * 2f, 4, 10, jChest, M_GOLD, spec.accentR, spec.accentG, spec.accentB)
            }
        }
        // Always add dedicated sculpted quiver on back for units flagged hasQuiver
        if (spec.hasQuiver || spec.back == BackAccessory.QUIVER) {
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(0.08f, pelvisY + 0.04f, -0.175f),
                MedievalCharacterSculptor.Vec3(0.18f, neckY - 0.02f, -0.205f),
                0.044f, 0.038f, 0.056f, 0.048f,
                jPelvis, jChest, M_LEATHER, spec.leatherR, spec.leatherG, spec.leatherB, rings = 4, segs = 8
            )
            // Arrow fletching tips peeking out of quiver
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(0.18f, neckY - 0.02f, -0.205f),
                MedievalCharacterSculptor.Vec3(0.21f, neckY + 0.12f, -0.215f),
                0.042f, 0.038f, 0.030f, 0.026f,
                jChest, jChest, M_CLOTH, 0.88f, 0.84f, 0.72f, rings = 2, segs = 6
            )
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
        // Forged brass cloak clasps on both clavicles
        for (side in intArrayOf(-1, 1)) {
            mb.addSculptedDome(
                side * (baseW * 0.62f), topY - 0.02f, 0.085f,
                0.020f, 0.020f, 0.012f, -1.0f, 1.2f, 0f, PI.toFloat() * 2f,
                3, 8, jChest, M_GOLD, 0.92f, 0.78f, 0.38f
            )
        }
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
        // Imperial leather pteruges skirt strips
        if (spec.hasPteruges) {
            for (i in 0 until 10) {
                val ang = (i.toFloat() / 10f) * PI.toFloat() * 2f
                val ca = cos(ang); val sa = sin(ang)
                val pTop = MedievalCharacterSculptor.Vec3(ca * 0.195f, waistY - 0.02f, sa * 0.142f)
                val pBot = MedievalCharacterSculptor.Vec3(ca * 0.232f, waistY - 0.27f, sa * 0.170f)
                mb.addBoneTube(pTop, pBot, 0.036f, 0.014f, 0.034f, 0.012f, jPelvis, jPelvis, M_LEATHER, spec.leatherR, spec.leatherG, spec.leatherB, rings = 2, segs = 6)
            }
        }
        // Diagonal silk/tartan baldric sash across chest
        if (spec.hasSash || spec.tabardStyle == 3) {
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(-0.20f, neckY - 0.08f, 0.10f),
                MedievalCharacterSculptor.Vec3(0.18f, waistY + 0.02f, 0.12f),
                0.044f, 0.024f, 0.046f, 0.024f,
                jChest, jPelvis, M_CLOTH, spec.clothR * 0.92f, spec.clothG * 0.92f, spec.clothB * 0.88f, rings = 4, segs = 8
            )
        }
        // Sword scabbard worn on left hip with brass chape
        if (spec.hasScabbard) {
            val sTop = MedievalCharacterSculptor.Vec3(-0.21f, waistY - 0.02f, 0.04f)
            val sBot = MedievalCharacterSculptor.Vec3(-0.26f, waistY - 0.54f, -0.26f)
            mb.addBoneTube(sTop, sBot, 0.024f, 0.014f, 0.018f, 0.010f, jPelvis, jPelvis, M_LEATHER, 0.34f, 0.24f, 0.18f, rings = 3, segs = 6)
            mb.addSculptedDome(sBot.x, sBot.y, sBot.z, 0.020f, 0.028f, 0.014f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jPelvis, M_GOLD, spec.accentR, spec.accentG, spec.accentB)
        }
        // Leather utility belt pouch on right hip
        if (spec.hasBeltPouch) {
            mb.addSculptedDome(0.20f, waistY - 0.02f, 0.05f, 0.042f, 0.058f, 0.036f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 3, 8, jPelvis, M_LEATHER, spec.leatherR * 0.92f, spec.leatherG * 0.88f, spec.leatherB * 0.84f)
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
        val armorMat = when (spec.armor) {
            HorseArmorStyle.SCALE_CATAPHRACT -> M_LAMELLAR
            HorseArmorStyle.GOTHIC_PLATE_BARDING -> M_STEEL
            HorseArmorStyle.FUR_SADDLE -> M_HORSEHAIR
            else -> M_CLOTH
        }

        // Leather bridle straps along horse head, brass cheek rosettes, bit rings, reins & forged stirrup irons
        mb.addLoft(rings = 3, segs = 14, matLayer = M_LEATHER, cr = 0.34f, cg = 0.22f, cb = 0.14f, capBottom = false, capTop = false) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            out.x = headBaseX + 0.34f + t * 0.038f
            out.y = headBaseY - 0.19f + sa * 0.095f
            out.z = ca * 0.085f
            out.nx = 0f; out.ny = sa; out.nz = ca; out.ao = 0.82f + sin(t * PI.toFloat()) * 0.10f
            out.j0 = jHead; out.w0 = 1f
        }
        // Brass brow-band rivets
        mb.addRivetRing(headBaseX + 0.11f, headBaseY + 0.09f, 0f, 0.03f, 0.105f, 5, 0.009f, jHead, M_GOLD, 0.92f, 0.76f, 0.36f, startAngle = -1.2f, endAngle = 1.2f)
        for (side in intArrayOf(-1, 1)) {
            // Cheek rosette medallion
            mb.addSculptedDome(
                headBaseX + 0.08f, headBaseY + 0.02f, side * 0.118f,
                0.026f, 0.026f, 0.014f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                3, 8, jHead, M_GOLD, 0.92f, 0.76f, 0.36f
            )
            // Forged brass bit ring at muzzle corners
            mb.addSculptedDome(
                headBaseX + 0.35f, headBaseY - 0.20f, side * 0.092f,
                0.024f, 0.024f, 0.010f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                3, 8, jHead, M_GOLD, 0.88f, 0.72f, 0.34f
            )
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(headBaseX + 0.34f, headBaseY - 0.20f, side * 0.085f),
                MedievalCharacterSculptor.Vec3(0.28f, 1.32f, side * 0.20f),
                0.010f, 0.008f, 0.010f, 0.008f,
                jHead, jSpine, M_LEATHER, 0.32f, 0.21f, 0.14f, rings = 4, segs = 6
            )
            // Stirrup leathers hanging below saddle
            mb.addBoneTube(
                MedievalCharacterSculptor.Vec3(0.02f, 1.24f, side * 0.31f),
                MedievalCharacterSculptor.Vec3(0.02f, 0.72f, side * 0.32f),
                0.014f, 0.008f, 0.014f, 0.008f,
                jSpine, jSpine, M_LEATHER, 0.36f, 0.24f, 0.16f, rings = 3, segs = 6
            )
            // Forged iron stirrup iron (open U-frame + flat tread)
            val zs = side * 0.32f
            mb.addBoneTube(MedievalCharacterSculptor.Vec3(0.02f, 0.72f, zs), MedievalCharacterSculptor.Vec3(-0.046f, 0.62f, zs), 0.009f, 0.007f, 0.008f, 0.007f, jSpine, jSpine, M_IRON, 0.42f, 0.44f, 0.48f, rings = 2, segs = 6)
            mb.addBoneTube(MedievalCharacterSculptor.Vec3(0.02f, 0.72f, zs), MedievalCharacterSculptor.Vec3(0.086f, 0.62f, zs), 0.009f, 0.007f, 0.008f, 0.007f, jSpine, jSpine, M_IRON, 0.42f, 0.44f, 0.48f, rings = 2, segs = 6)
            mb.addBoneTube(MedievalCharacterSculptor.Vec3(-0.048f, 0.62f, zs), MedievalCharacterSculptor.Vec3(0.088f, 0.62f, zs), 0.011f, 0.022f, 0.011f, 0.022f, jSpine, jSpine, M_IRON, 0.48f, 0.50f, 0.54f, rings = 2, segs = 6)
        }

        // Chanfron (armored face plate)
        if (spec.hasChanfron) {
            mb.addLoft(rings = 4, segs = 10, matLayer = if (spec.armor == HorseArmorStyle.SCALE_CATAPHRACT) M_GOLD else M_STEEL, cr = mR, cg = mG, cb = mB, capBottom = false, capTop = true) { t, a, out ->
                val ca = cos(a); val sa = sin(a).coerceAtLeast(-0.15f)
                out.x = headBaseX + 0.04f + t * 0.35f
                out.y = headBaseY + 0.02f - t * 0.19f
                out.z = ca * 0.128f * (1f - t * 0.44f)
                out.y += sa * 0.152f * (1f - t * 0.40f)
                out.nx = 0.25f; out.ny = sa.coerceAtLeast(0.2f); out.nz = ca
                out.ao = 0.94f; out.j0 = jHead; out.w0 = 1f
            }
        }
        // Noble poll plume on horse forehead
        if (spec.hasPlume) {
            mb.addLoft(rings = 5, segs = 8, matLayer = M_CLOTH, cr = 0.92f, cg = 0.88f, cb = 0.84f) { t, a, out ->
                val ca = cos(a); val sa = sin(a)
                val r = 0.024f + sin(t * PI.toFloat()) * 0.032f
                out.x = headBaseX - 0.02f - t * 0.10f + ca * r
                out.y = headBaseY + 0.20f + sin(t * 2.2f) * 0.12f - t * 0.06f
                out.z = sa * r
                out.nx = -0.3f; out.ny = 0.7f; out.nz = sa; out.ao = 0.94f
                out.j0 = jHead; out.w0 = 1f
            }
        }
        // Armored neck crinet (articulated lames along arched neck)
        if (spec.hasCrinet) {
            mb.addLoft(rings = 6, segs = 12, matLayer = armorMat, cr = mR, cg = mG, cb = mB, capBottom = false, capTop = false) { t, a, out ->
                val ca = cos(a); val sa = sin(a)
                val x = pWithers.x + 0.20f + t * 0.44f
                val y = pWithers.y + 0.02f + t * 0.50f + sin(t * PI.toFloat()) * 0.08f
                out.x = x - sa * 0.09f
                out.y = y + sa * (0.295f * (1f - t * 0.42f))
                out.z = ca * (0.228f * (1f - t * 0.44f))
                out.nx = 0.4f; out.ny = sa; out.nz = ca; out.ao = 0.92f
                out.j0 = jNeck; out.w0 = 1f - t * 0.65f; out.j1 = jHead; out.w1 = t * 0.65f
            }
        }
        // Armored chest peytral breastplate
        if (spec.hasPeytral) {
            mb.addSculptedDome(0.68f, 1.02f, 0f, 0.24f, 0.29f, 0.34f, -0.75f, 0.65f, -1.35f, 1.35f, 5, 12, jWithers, armorMat, mR, mG, mB, yawRad = PI.toFloat() * 0.5f)
        }
        // Flank/Barrel Barding & Saddle Blankets
        when (spec.armor) {
            HorseArmorStyle.FULL_CAPARISON, HorseArmorStyle.SCALE_CATAPHRACT, HorseArmorStyle.GOTHIC_PLATE_BARDING, HorseArmorStyle.DESERT_SILK -> {
                val drop = if (spec.armor == HorseArmorStyle.DESERT_SILK) 0.16f else 0.22f
                val cr = if (spec.armor == HorseArmorStyle.SCALE_CATAPHRACT || spec.armor == HorseArmorStyle.GOTHIC_PLATE_BARDING) mR else bR
                val cg = if (spec.armor == HorseArmorStyle.SCALE_CATAPHRACT || spec.armor == HorseArmorStyle.GOTHIC_PLATE_BARDING) mG else bG
                val cb = if (spec.armor == HorseArmorStyle.SCALE_CATAPHRACT || spec.armor == HorseArmorStyle.GOTHIC_PLATE_BARDING) mB else bB
                mb.addLoft(rings = 8, segs = 18, matLayer = armorMat, cr = cr, cg = cg, cb = cb, capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val x = -0.92f + t * 1.66f
                    val skirtDrop = (-sa).coerceAtLeast(0f).pow(1.4f) * drop
                    val pleats = 1f + sin(t * 28f) * 0.028f * (-sa).coerceAtLeast(0f)
                    out.x = x
                    out.y = 1.04f + sa * 0.335f - skirtDrop
                    out.z = ca * (0.320f * pleats)
                    out.nx = 0f; out.ny = sa; out.nz = ca
                    out.ao = 0.90f - (-sa).coerceAtLeast(0f) * 0.18f + sin(t * 28f) * 0.05f * (-sa).coerceAtLeast(0f)
                    out.j0 = if (t < 0.5f) jPelvis else jSpine; out.w0 = 1f
                }
                // Brass hem trim piping along both lower flanks of caparison
                for (side in intArrayOf(-1, 1)) {
                    mb.addBoneTube(
                        MedievalCharacterSculptor.Vec3(-0.90f, 1.04f - 0.33f - drop * 0.85f, side * 0.326f),
                        MedievalCharacterSculptor.Vec3(0.72f, 1.04f - 0.33f - drop * 0.85f, side * 0.326f),
                        0.012f, 0.010f, 0.012f, 0.010f,
                        jPelvis, jSpine, M_GOLD, 0.90f, 0.74f, 0.34f, rings = 5, segs = 6
                    )
                }
            }
            HorseArmorStyle.HALF_CAPARISON, HorseArmorStyle.STEPPE_TACK, HorseArmorStyle.FUR_SADDLE -> {
                val mat = if (spec.armor == HorseArmorStyle.FUR_SADDLE) M_HORSEHAIR else M_CLOTH
                val r = if (mat == M_HORSEHAIR) 0.38f else bR
                val g = if (mat == M_HORSEHAIR) 0.32f else bG
                val b = if (mat == M_HORSEHAIR) 0.26f else bB
                mb.addLoft(rings = 6, segs = 16, matLayer = mat, cr = r, cg = g, cb = b, capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val x = -0.58f + t * 1.08f
                    out.x = x
                    out.y = 1.06f + sa * 0.330f - (-sa).coerceAtLeast(0f) * 0.08f
                    out.z = ca * 0.318f
                    out.nx = 0f; out.ny = sa; out.nz = ca; out.ao = 0.88f
                    out.j0 = jSpine; out.w0 = 1f
                }
                if (mat == M_CLOTH) {
                    for (side in intArrayOf(-1, 1)) {
                        mb.addBoneTube(
                            MedievalCharacterSculptor.Vec3(-0.56f, 0.70f, side * 0.322f),
                            MedievalCharacterSculptor.Vec3(0.48f, 0.70f, side * 0.322f),
                            0.010f, 0.008f, 0.010f, 0.008f,
                            jSpine, jSpine, M_GOLD, 0.86f, 0.70f, 0.32f, rings = 4, segs = 6
                        )
                    }
                }
            }
            else -> Unit
        }
        // Raider / horse archer leather saddlebags
        if (spec.hasSaddleBags) {
            for (side in intArrayOf(-1, 1)) {
                mb.addSculptedDome(-0.46f, 1.06f, side * 0.32f, 0.14f, 0.13f, 0.07f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 3, 8, jPelvis, M_LEATHER, 0.44f, 0.32f, 0.22f)
            }
        }
    }
}
