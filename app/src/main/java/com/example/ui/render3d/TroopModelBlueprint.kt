package com.example.ui.render3d

import com.example.model.BattleUnit
import com.example.model.CultureId

enum class HelmetStyle {
    NONE_HAIR,
    BANDIT_SCARF,
    COIF_HOOD,
    FUR_CAP,
    SPANGEN_CAP,
    KETTLE_HAT,
    SALLET,
    HOUNSKULL_BASCINET,
    GREAT_HELM_CREST,
    IMPERIAL_BARBUTE,
    CATAPHRACT_MASKED,
    NORSE_SPECTACLE,
    WOLF_PELT_HELM,
    TURBAN_NASAL,
    DESERT_SILK_HELM,
    GOLDEN_KHAN_HELM,
    HIGHBORN_CORONET,
    TARTAN_HOOD,
    CROWN_HELM
}

enum class CrestStyle {
    NONE,
    SMALL_PLUME,
    SWEEPING_PLUME,
    HORSEHAIR_COMB,
    WINGS_NOBLE,
    STAG_ANTLERS,
    YAK_TAIL,
    CRESCENT_FINIAL,
    GOLD_SPIKE,
    BRASS_CROSS
}

enum class ArmorStyle {
    PEASANT_TUNIC,
    QUILTED_GAMBESON,
    LEATHER_BRIGANDINE,
    MAIL_HAUBERK,
    LAMELLAR_SCALE,
    LORICA_SEGMENTATA,
    GOTHIC_PLATE,
    FUR_BERSERKER,
    MAMLUK_SILK_MAIL,
    HIGHLAND_TARTAN_MAIL,
    NOBLE_CUIRASS
}

enum class PauldronStyle {
    NONE,
    LEATHER_PADS,
    MAIL_MANTLE,
    LAYERED_PLATE,
    FLUTED_GOTHIC,
    SCALE_SHOULDERS,
    FUR_PAULDRONS,
    TARTAN_SHOULDER
}

enum class BackAccessory {
    NONE,
    QUIVER,
    CAPE_SHORT,
    CAPE_FLOWING,
    FUR_MANTLE,
    BEDROLL,
    SLUNG_SHIELD_BACK,
    LORD_BANNER_CREST
}

enum class FaceStyle {
    CLEAN,
    STUBBLE,
    FULL_BEARD,
    BRAIDED_MUSTACHE,
    LONG_BEARD_BRAID,
    BEARD_TRIM
}

enum class HorseArmorStyle {
    NONE,
    LEATHER_BRIDLE,
    STEPPE_TACK,
    DESERT_SILK,
    FUR_SADDLE,
    HALF_CAPARISON,
    FULL_CAPARISON,
    SCALE_CATAPHRACT,
    GOTHIC_PLATE_BARDING
}

/**
 * Dedicated anatomical & equipment sculpture blueprint for a single unit type, hero, or lord.
 * Every one of the 115 TroopTypes in WorldCatalog has its own distinct blueprint entry.
 */
data class TroopModelSpec(
    val specKey: String,
    val heightScale: Float = 1.0f,
    val shoulderScale: Float = 1.0f,
    val buildScale: Float = 1.0f,
    val torsoMat: Float = PbrMaterialBank.MAT_GAMBESON,
    val torsoR: Float = 0.78f,
    val torsoG: Float = 0.74f,
    val torsoB: Float = 0.66f,
    val clothR: Float = 0.88f,
    val clothG: Float = 0.86f,
    val clothB: Float = 0.82f,
    val accentMat: Float = PbrMaterialBank.MAT_GOLD,
    val accentR: Float = 0.90f,
    val accentG: Float = 0.76f,
    val accentB: Float = 0.42f,
    val metalR: Float = 0.76f,
    val metalG: Float = 0.77f,
    val metalB: Float = 0.80f,
    val leatherR: Float = 0.62f,
    val leatherG: Float = 0.46f,
    val leatherB: Float = 0.34f,
    val skinR: Float = 0.92f,
    val skinG: Float = 0.80f,
    val skinB: Float = 0.72f,
    val hairR: Float = 0.24f,
    val hairG: Float = 0.17f,
    val hairB: Float = 0.12f,
    val helmet: HelmetStyle = HelmetStyle.SPANGEN_CAP,
    val crest: CrestStyle = CrestStyle.NONE,
    val armor: ArmorStyle = ArmorStyle.QUILTED_GAMBESON,
    val pauldrons: PauldronStyle = PauldronStyle.NONE,
    val back: BackAccessory = BackAccessory.NONE,
    val face: FaceStyle = FaceStyle.STUBBLE,
    val hasGorget: Boolean = false,
    val hasSurcoatTabard: Boolean = false,
    val hasPteruges: Boolean = false,
    val hasTassets: Boolean = false,
    val hasScabbard: Boolean = false,
    val hasBeltPouch: Boolean = false,
    val hasLegGreaves: Boolean = false,
    val hasMailSkirt: Boolean = false,
    val hasSash: Boolean = false,
    val hasMaskVeil: Boolean = false,
    val hasLongHair: Boolean = false,
    val hasQuiver: Boolean = false,
    val skirtLength: Float = 0.30f,
    val tabardStyle: Int = 0 // 0=none, 1=full, 2=split, 3=diagonal sash
)

data class HorseModelSpec(
    val specKey: String,
    val coatR: Float = 0.46f,
    val coatG: Float = 0.28f,
    val coatB: Float = 0.17f,
    val maneR: Float = 0.12f,
    val maneG: Float = 0.10f,
    val maneB: Float = 0.09f,
    val armor: HorseArmorStyle = HorseArmorStyle.LEATHER_BRIDLE,
    val bulkScale: Float = 1.0f,
    val heightScale: Float = 1.0f,
    val bardingR: Float = 0.88f,
    val bardingG: Float = 0.85f,
    val bardingB: Float = 0.80f,
    val metalR: Float = 0.78f,
    val metalG: Float = 0.79f,
    val metalB: Float = 0.82f,
    val hasChanfron: Boolean = false,
    val hasPlume: Boolean = false,
    val hasPeytral: Boolean = false,
    val hasCrinet: Boolean = false,
    val hasSaddleBags: Boolean = false
)

object TroopModelBlueprint {

    private val M_STEEL = PbrMaterialBank.MAT_STEEL
    private val M_MAIL = PbrMaterialBank.MAT_CHAINMAIL
    private val M_IRON = PbrMaterialBank.MAT_DARK_IRON
    private val M_LAMELLAR = PbrMaterialBank.MAT_LAMELLAR
    private val M_GAMBESON = PbrMaterialBank.MAT_GAMBESON
    private val M_LEATHER = PbrMaterialBank.MAT_LEATHER
    private val M_GOLD = PbrMaterialBank.MAT_GOLD
    private val M_CLOTH = PbrMaterialBank.MAT_CLOTH

    // Distinct historical skin & hair palettes per culture
    private val empSkin = Triple(0.88f, 0.74f, 0.64f)
    private val vlaSkin = Triple(0.93f, 0.81f, 0.74f)
    private val stySkin = Triple(0.95f, 0.83f, 0.77f)
    private val khuSkin = Triple(0.84f, 0.68f, 0.54f)
    private val asaSkin = Triple(0.74f, 0.56f, 0.42f)
    private val batSkin = Triple(0.92f, 0.79f, 0.71f)

    private fun spec(
        id: String,
        helmet: HelmetStyle,
        armor: ArmorStyle,
        torsoMat: Float,
        pauldrons: PauldronStyle = PauldronStyle.NONE,
        back: BackAccessory = BackAccessory.NONE,
        crest: CrestStyle = CrestStyle.NONE,
        face: FaceStyle = FaceStyle.STUBBLE,
        skin: Triple<Float, Float, Float> = vlaSkin,
        hair: Triple<Float, Float, Float> = Triple(0.24f, 0.17f, 0.12f),
        torsoRgb: Triple<Float, Float, Float> = Triple(0.76f, 0.74f, 0.70f),
        clothRgb: Triple<Float, Float, Float> = Triple(0.88f, 0.85f, 0.80f),
        accentMat: Float = M_GOLD,
        accentRgb: Triple<Float, Float, Float> = Triple(0.92f, 0.76f, 0.42f),
        metalRgb: Triple<Float, Float, Float> = Triple(0.78f, 0.79f, 0.82f),
        leatherRgb: Triple<Float, Float, Float> = Triple(0.58f, 0.43f, 0.31f),
        h: Float = 1.0f,
        sh: Float = 1.0f,
        b: Float = 1.0f,
        gorget: Boolean = false,
        tabard: Int = 0,
        pteruges: Boolean = false,
        tassets: Boolean = false,
        scabbard: Boolean = false,
        pouch: Boolean = false,
        greaves: Boolean = false,
        mailSkirt: Boolean = false,
        sash: Boolean = false,
        maskVeil: Boolean = false,
        longHair: Boolean = false,
        quiver: Boolean = false,
        skirt: Float = 0.30f
    ) = TroopModelSpec(
        specKey = id,
        heightScale = h, shoulderScale = sh, buildScale = b,
        torsoMat = torsoMat, torsoR = torsoRgb.first, torsoG = torsoRgb.second, torsoB = torsoRgb.third,
        clothR = clothRgb.first, clothG = clothRgb.second, clothB = clothRgb.third,
        accentMat = accentMat, accentR = accentRgb.first, accentG = accentRgb.second, accentB = accentRgb.third,
        metalR = metalRgb.first, metalG = metalRgb.second, metalB = metalRgb.third,
        leatherR = leatherRgb.first, leatherG = leatherRgb.second, leatherB = leatherRgb.third,
        skinR = skin.first, skinG = skin.second, skinB = skin.third,
        hairR = hair.first, hairG = hair.second, hairB = hair.third,
        helmet = helmet, crest = crest, armor = armor, pauldrons = pauldrons, back = back, face = face,
        hasGorget = gorget, hasSurcoatTabard = tabard > 0, hasPteruges = pteruges, hasTassets = tassets,
        hasScabbard = scabbard, hasBeltPouch = pouch, hasLegGreaves = greaves, hasMailSkirt = mailSkirt,
        hasSash = sash, hasMaskVeil = maskVeil, hasLongHair = longHair, hasQuiver = quiver,
        skirtLength = skirt, tabardStyle = tabard
    )

    val unitSpecs: Map<String, TroopModelSpec> = listOf(
        // ============================================================
        // CALRADIAN EMPIRE (20 dedicated models)
        // ============================================================
        spec("emp_recruit", HelmetStyle.NONE_HAIR, ArmorStyle.PEASANT_TUNIC, M_GAMBESON,
            face = FaceStyle.CLEAN, skin = empSkin, torsoRgb = Triple(0.68f, 0.62f, 0.54f), clothRgb = Triple(0.76f, 0.64f, 0.56f),
            h = 0.97f, sh = 0.95f, b = 0.94f, pouch = true, skirt = 0.28f),
        spec("emp_infantry", HelmetStyle.SPANGEN_CAP, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            pauldrons = PauldronStyle.LEATHER_PADS, face = FaceStyle.STUBBLE, skin = empSkin,
            torsoRgb = Triple(0.74f, 0.66f, 0.58f), clothRgb = Triple(0.78f, 0.62f, 0.56f), metalRgb = Triple(0.66f, 0.66f, 0.68f),
            h = 0.99f, sh = 0.98f, pteruges = true, pouch = true, skirt = 0.29f),
        spec("emp_trained_inf", HelmetStyle.SPANGEN_CAP, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.LEATHER_PADS, back = BackAccessory.CAPE_SHORT, face = FaceStyle.BEARD_TRIM, skin = empSkin,
            torsoRgb = Triple(0.66f, 0.52f, 0.42f), metalRgb = Triple(0.72f, 0.72f, 0.74f),
            h = 1.00f, sh = 1.01f, b = 1.02f, gorget = true, pteruges = true, scabbard = true, skirt = 0.31f),
        spec("emp_vet_infantry", HelmetStyle.IMPERIAL_BARBUTE, ArmorStyle.MAIL_HAUBERK, M_MAIL,
            pauldrons = PauldronStyle.MAIL_MANTLE, back = BackAccessory.CAPE_SHORT, crest = CrestStyle.SMALL_PLUME, face = FaceStyle.STUBBLE, skin = empSkin,
            torsoRgb = Triple(0.76f, 0.76f, 0.80f), metalRgb = Triple(0.78f, 0.79f, 0.82f),
            h = 1.01f, sh = 1.03f, b = 1.04f, gorget = true, pteruges = true, mailSkirt = true, scabbard = true, greaves = true, skirt = 0.32f),
        spec("emp_menavliaton", HelmetStyle.KETTLE_HAT, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.CAPE_SHORT, face = FaceStyle.BRAIDED_MUSTACHE, skin = empSkin,
            torsoRgb = Triple(0.80f, 0.72f, 0.58f), metalRgb = Triple(0.76f, 0.74f, 0.72f),
            h = 1.02f, sh = 1.04f, b = 1.05f, gorget = true, pteruges = true, tassets = true, tabard = 2, greaves = true, skirt = 0.33f),
        spec("emp_elite_menavliaton", HelmetStyle.IMPERIAL_BARBUTE, ArmorStyle.LORICA_SEGMENTATA, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.HORSEHAIR_COMB, face = FaceStyle.FULL_BEARD, skin = empSkin,
            torsoRgb = Triple(0.86f, 0.78f, 0.62f), metalRgb = Triple(0.84f, 0.82f, 0.78f),
            h = 1.04f, sh = 1.08f, b = 1.08f, gorget = true, pteruges = true, tassets = true, mailSkirt = true, scabbard = true, greaves = true, tabard = 2, skirt = 0.36f),
        spec("emp_legionary", HelmetStyle.IMPERIAL_BARBUTE, ArmorStyle.LORICA_SEGMENTATA, M_LAMELLAR,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.GOLD_SPIKE, face = FaceStyle.CLEAN, skin = empSkin,
            torsoRgb = Triple(0.84f, 0.79f, 0.68f), metalRgb = Triple(0.86f, 0.85f, 0.84f), accentRgb = Triple(0.96f, 0.80f, 0.42f),
            h = 1.03f, sh = 1.09f, b = 1.09f, gorget = true, pteruges = true, tassets = true, mailSkirt = true, scabbard = true, greaves = true, tabard = 1, skirt = 0.35f),
        spec("emp_archer", HelmetStyle.COIF_HOOD, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            back = BackAccessory.QUIVER, face = FaceStyle.CLEAN, skin = empSkin,
            torsoRgb = Triple(0.72f, 0.66f, 0.56f), clothRgb = Triple(0.74f, 0.58f, 0.50f),
            h = 0.98f, sh = 0.96f, b = 0.93f, pouch = true, quiver = true, skirt = 0.27f),
        spec("emp_trained_archer", HelmetStyle.SPANGEN_CAP, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            pauldrons = PauldronStyle.LEATHER_PADS, back = BackAccessory.QUIVER, face = FaceStyle.STUBBLE, skin = empSkin,
            torsoRgb = Triple(0.70f, 0.62f, 0.52f), clothRgb = Triple(0.80f, 0.66f, 0.58f),
            h = 0.99f, sh = 0.97f, b = 0.95f, pouch = true, quiver = true, sash = true, skirt = 0.28f),
        spec("emp_vet_archer", HelmetStyle.KETTLE_HAT, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.LEATHER_PADS, back = BackAccessory.QUIVER, face = FaceStyle.BEARD_TRIM, skin = empSkin,
            torsoRgb = Triple(0.68f, 0.56f, 0.46f), metalRgb = Triple(0.74f, 0.74f, 0.76f),
            h = 1.00f, sh = 0.99f, b = 0.97f, pteruges = true, scabbard = true, pouch = true, quiver = true, skirt = 0.29f),
        spec("emp_palatine", HelmetStyle.IMPERIAL_BARBUTE, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.QUIVER, crest = CrestStyle.SMALL_PLUME, face = FaceStyle.STUBBLE, skin = empSkin,
            torsoRgb = Triple(0.84f, 0.76f, 0.60f), metalRgb = Triple(0.82f, 0.80f, 0.78f),
            h = 1.02f, sh = 1.03f, b = 1.02f, gorget = true, pteruges = true, tabard = 3, scabbard = true, quiver = true, greaves = true, skirt = 0.33f),
        spec("emp_bucellarii", HelmetStyle.CATAPHRACT_MASKED, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.CAPE_SHORT, crest = CrestStyle.HORSEHAIR_COMB, face = FaceStyle.CLEAN, skin = empSkin,
            torsoRgb = Triple(0.88f, 0.78f, 0.58f), metalRgb = Triple(0.86f, 0.82f, 0.74f),
            h = 1.03f, sh = 1.05f, b = 1.04f, gorget = true, pteruges = true, tassets = true, quiver = true, scabbard = true, greaves = true, maskVeil = true, skirt = 0.34f),
        spec("emp_crossbowman", HelmetStyle.KETTLE_HAT, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            pauldrons = PauldronStyle.LEATHER_PADS, back = BackAccessory.BEDROLL, face = FaceStyle.STUBBLE, skin = empSkin,
            torsoRgb = Triple(0.74f, 0.68f, 0.60f), metalRgb = Triple(0.70f, 0.71f, 0.74f),
            h = 0.99f, sh = 1.00f, b = 1.01f, pouch = true, quiver = true, skirt = 0.29f),
        spec("emp_vet_crossbow", HelmetStyle.SALLET, ArmorStyle.MAIL_HAUBERK, M_MAIL,
            pauldrons = PauldronStyle.MAIL_MANTLE, back = BackAccessory.SLUNG_SHIELD_BACK, face = FaceStyle.BEARD_TRIM, skin = empSkin,
            torsoRgb = Triple(0.74f, 0.74f, 0.78f), metalRgb = Triple(0.76f, 0.77f, 0.80f),
            h = 1.00f, sh = 1.02f, b = 1.03f, gorget = true, pouch = true, quiver = true, scabbard = true, mailSkirt = true, skirt = 0.31f),
        spec("emp_sergeant_crossbow", HelmetStyle.IMPERIAL_BARBUTE, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.SLUNG_SHIELD_BACK, crest = CrestStyle.SMALL_PLUME, face = FaceStyle.FULL_BEARD, skin = empSkin,
            torsoRgb = Triple(0.84f, 0.78f, 0.64f), metalRgb = Triple(0.82f, 0.82f, 0.84f),
            h = 1.02f, sh = 1.05f, b = 1.05f, gorget = true, pteruges = true, tassets = true, tabard = 1, quiver = true, greaves = true, skirt = 0.34f),
        // Empire Noble Line
        spec("emp_vigla_recruit", HelmetStyle.SPANGEN_CAP, ArmorStyle.MAIL_HAUBERK, M_MAIL,
            pauldrons = PauldronStyle.LEATHER_PADS, back = BackAccessory.CAPE_SHORT, face = FaceStyle.CLEAN, skin = empSkin,
            torsoRgb = Triple(0.78f, 0.78f, 0.82f), accentRgb = Triple(0.90f, 0.74f, 0.40f),
            h = 1.00f, sh = 1.01f, b = 1.00f, gorget = true, pteruges = true, scabbard = true, skirt = 0.31f),
        spec("emp_equite", HelmetStyle.IMPERIAL_BARBUTE, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.CAPE_SHORT, face = FaceStyle.STUBBLE, skin = empSkin,
            torsoRgb = Triple(0.82f, 0.76f, 0.62f), metalRgb = Triple(0.80f, 0.80f, 0.82f),
            h = 1.01f, sh = 1.04f, b = 1.03f, gorget = true, pteruges = true, tabard = 2, greaves = true, scabbard = true, skirt = 0.33f),
        spec("emp_heavy_horseman", HelmetStyle.IMPERIAL_BARBUTE, ArmorStyle.LORICA_SEGMENTATA, M_LAMELLAR,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.SMALL_PLUME, face = FaceStyle.BEARD_TRIM, skin = empSkin,
            torsoRgb = Triple(0.85f, 0.78f, 0.64f), metalRgb = Triple(0.84f, 0.83f, 0.80f),
            h = 1.03f, sh = 1.07f, b = 1.06f, gorget = true, pteruges = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, tabard = 1, skirt = 0.35f),
        spec("emp_cataphract", HelmetStyle.CATAPHRACT_MASKED, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.HORSEHAIR_COMB, face = FaceStyle.CLEAN, skin = empSkin,
            torsoRgb = Triple(0.88f, 0.80f, 0.62f), metalRgb = Triple(0.88f, 0.86f, 0.82f), accentRgb = Triple(0.96f, 0.80f, 0.42f),
            h = 1.04f, sh = 1.10f, b = 1.10f, gorget = true, pteruges = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, maskVeil = true, skirt = 0.37f),
        spec("emp_elite_cataphract", HelmetStyle.CATAPHRACT_MASKED, ArmorStyle.NOBLE_CUIRASS, M_LAMELLAR,
            pauldrons = PauldronStyle.FLUTED_GOTHIC, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.WINGS_NOBLE, face = FaceStyle.CLEAN, skin = empSkin,
            torsoRgb = Triple(0.94f, 0.84f, 0.58f), metalRgb = Triple(0.92f, 0.88f, 0.80f), accentRgb = Triple(1.0f, 0.84f, 0.44f),
            h = 1.06f, sh = 1.14f, b = 1.13f, gorget = true, pteruges = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, maskVeil = true, tabard = 1, skirt = 0.39f),

        // ============================================================
        // VLANDIA (19 dedicated models)
        // ============================================================
        spec("vla_levy", HelmetStyle.COIF_HOOD, ArmorStyle.PEASANT_TUNIC, M_GAMBESON,
            face = FaceStyle.STUBBLE, skin = vlaSkin, torsoRgb = Triple(0.68f, 0.64f, 0.56f), clothRgb = Triple(0.76f, 0.72f, 0.64f),
            h = 0.98f, sh = 0.96f, b = 0.95f, pouch = true, skirt = 0.28f),
        spec("vla_footman", HelmetStyle.SPANGEN_CAP, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            pauldrons = PauldronStyle.LEATHER_PADS, face = FaceStyle.CLEAN, skin = vlaSkin,
            torsoRgb = Triple(0.74f, 0.68f, 0.58f), metalRgb = Triple(0.68f, 0.69f, 0.72f),
            h = 1.00f, sh = 0.99f, b = 0.98f, tabard = 1, pouch = true, skirt = 0.30f),
        spec("vla_infantry", HelmetStyle.KETTLE_HAT, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.MAIL_MANTLE, face = FaceStyle.BEARD_TRIM, skin = vlaSkin,
            torsoRgb = Triple(0.62f, 0.48f, 0.38f), metalRgb = Triple(0.74f, 0.75f, 0.78f),
            h = 1.01f, sh = 1.02f, b = 1.02f, gorget = true, tabard = 1, mailSkirt = true, scabbard = true, skirt = 0.32f),
        spec("vla_swordsman", HelmetStyle.SALLET, ArmorStyle.MAIL_HAUBERK, M_MAIL,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.CAPE_SHORT, face = FaceStyle.STUBBLE, skin = vlaSkin,
            torsoRgb = Triple(0.76f, 0.77f, 0.80f), metalRgb = Triple(0.80f, 0.81f, 0.84f),
            h = 1.02f, sh = 1.04f, b = 1.04f, gorget = true, tabard = 2, tassets = true, mailSkirt = true, greaves = true, scabbard = true, skirt = 0.33f),
        spec("vla_sergeant", HelmetStyle.HOUNSKULL_BASCINET, ArmorStyle.GOTHIC_PLATE, M_STEEL,
            pauldrons = PauldronStyle.FLUTED_GOTHIC, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.SMALL_PLUME, face = FaceStyle.FULL_BEARD, skin = vlaSkin,
            torsoRgb = Triple(0.84f, 0.85f, 0.88f), metalRgb = Triple(0.86f, 0.87f, 0.90f),
            h = 1.04f, sh = 1.08f, b = 1.08f, gorget = true, tabard = 1, tassets = true, mailSkirt = true, greaves = true, scabbard = true, skirt = 0.35f),
        spec("vla_spearman", HelmetStyle.KETTLE_HAT, ArmorStyle.MAIL_HAUBERK, M_MAIL,
            pauldrons = PauldronStyle.LEATHER_PADS, face = FaceStyle.STUBBLE, skin = vlaSkin,
            torsoRgb = Triple(0.72f, 0.73f, 0.76f), metalRgb = Triple(0.74f, 0.75f, 0.78f),
            h = 1.01f, sh = 1.01f, b = 1.01f, gorget = true, tabard = 1, mailSkirt = true, pouch = true, skirt = 0.31f),
        spec("vla_billman", HelmetStyle.SALLET, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.BEDROLL, face = FaceStyle.BRAIDED_MUSTACHE, skin = vlaSkin,
            torsoRgb = Triple(0.58f, 0.44f, 0.34f), metalRgb = Triple(0.76f, 0.77f, 0.80f),
            h = 1.03f, sh = 1.05f, b = 1.05f, gorget = true, tabard = 2, tassets = true, greaves = true, skirt = 0.32f),
        spec("vla_pikeman", HelmetStyle.KETTLE_HAT, ArmorStyle.GOTHIC_PLATE, M_STEEL,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.CAPE_SHORT, crest = CrestStyle.GOLD_SPIKE, face = FaceStyle.BEARD_TRIM, skin = vlaSkin,
            torsoRgb = Triple(0.80f, 0.81f, 0.84f), metalRgb = Triple(0.82f, 0.83f, 0.86f),
            h = 1.04f, sh = 1.06f, b = 1.06f, gorget = true, tabard = 1, tassets = true, mailSkirt = true, greaves = true, skirt = 0.34f),
        spec("vla_voulgier", HelmetStyle.GREAT_HELM_CREST, ArmorStyle.GOTHIC_PLATE, M_STEEL,
            pauldrons = PauldronStyle.FLUTED_GOTHIC, back = BackAccessory.CAPE_SHORT, crest = CrestStyle.BRASS_CROSS, face = FaceStyle.FULL_BEARD, skin = vlaSkin,
            torsoRgb = Triple(0.82f, 0.82f, 0.85f), metalRgb = Triple(0.84f, 0.84f, 0.88f),
            h = 1.05f, sh = 1.11f, b = 1.11f, gorget = true, tabard = 2, tassets = true, mailSkirt = true, greaves = true, scabbard = true, skirt = 0.35f),
        spec("vla_levy_crossbow", HelmetStyle.COIF_HOOD, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            back = BackAccessory.QUIVER, face = FaceStyle.CLEAN, skin = vlaSkin,
            torsoRgb = Triple(0.76f, 0.70f, 0.58f), clothRgb = Triple(0.80f, 0.74f, 0.62f),
            h = 0.98f, sh = 0.96f, b = 0.94f, pouch = true, quiver = true, skirt = 0.28f),
        spec("vla_crossbowman", HelmetStyle.KETTLE_HAT, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            pauldrons = PauldronStyle.LEATHER_PADS, back = BackAccessory.SLUNG_SHIELD_BACK, face = FaceStyle.STUBBLE, skin = vlaSkin,
            torsoRgb = Triple(0.72f, 0.66f, 0.56f), metalRgb = Triple(0.72f, 0.73f, 0.76f),
            h = 0.99f, sh = 0.99f, b = 0.99f, tabard = 1, pouch = true, quiver = true, skirt = 0.29f),
        spec("vla_hardened_crossbow", HelmetStyle.SALLET, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.MAIL_MANTLE, back = BackAccessory.SLUNG_SHIELD_BACK, face = FaceStyle.BEARD_TRIM, skin = vlaSkin,
            torsoRgb = Triple(0.60f, 0.46f, 0.36f), metalRgb = Triple(0.76f, 0.77f, 0.80f),
            h = 1.00f, sh = 1.02f, b = 1.02f, gorget = true, tabard = 2, pouch = true, quiver = true, scabbard = true, skirt = 0.31f),
        spec("vla_crossbow", HelmetStyle.HOUNSKULL_BASCINET, ArmorStyle.MAIL_HAUBERK, M_MAIL,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.SLUNG_SHIELD_BACK, crest = CrestStyle.SMALL_PLUME, face = FaceStyle.FULL_BEARD, skin = vlaSkin,
            torsoRgb = Triple(0.80f, 0.81f, 0.84f), metalRgb = Triple(0.84f, 0.85f, 0.88f),
            h = 1.02f, sh = 1.05f, b = 1.04f, gorget = true, tabard = 1, tassets = true, quiver = true, greaves = true, scabbard = true, skirt = 0.33f),
        // Vlandia Noble Line
        spec("vla_squire", HelmetStyle.SPANGEN_CAP, ArmorStyle.MAIL_HAUBERK, M_MAIL,
            pauldrons = PauldronStyle.LEATHER_PADS, back = BackAccessory.CAPE_SHORT, face = FaceStyle.CLEAN, skin = vlaSkin,
            torsoRgb = Triple(0.78f, 0.79f, 0.82f), h = 1.00f, sh = 1.02f, b = 1.00f, gorget = true, tabard = 1, scabbard = true, skirt = 0.32f),
        spec("vla_gallant", HelmetStyle.SALLET, ArmorStyle.MAIL_HAUBERK, M_MAIL,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.CAPE_SHORT, crest = CrestStyle.SMALL_PLUME, face = FaceStyle.STUBBLE, skin = vlaSkin,
            torsoRgb = Triple(0.80f, 0.81f, 0.85f), metalRgb = Triple(0.82f, 0.83f, 0.86f),
            h = 1.02f, sh = 1.05f, b = 1.04f, gorget = true, tabard = 2, mailSkirt = true, greaves = true, scabbard = true, skirt = 0.34f),
        spec("vla_light_cav", HelmetStyle.HOUNSKULL_BASCINET, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.SWEEPING_PLUME, face = FaceStyle.BRAIDED_MUSTACHE, skin = vlaSkin,
            torsoRgb = Triple(0.64f, 0.48f, 0.38f), metalRgb = Triple(0.84f, 0.85f, 0.88f),
            h = 1.03f, sh = 1.06f, b = 1.05f, gorget = true, tabard = 1, tassets = true, greaves = true, scabbard = true, skirt = 0.35f),
        spec("vla_knight", HelmetStyle.GREAT_HELM_CREST, ArmorStyle.GOTHIC_PLATE, M_STEEL,
            pauldrons = PauldronStyle.FLUTED_GOTHIC, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.BRASS_CROSS, face = FaceStyle.CLEAN, skin = vlaSkin,
            torsoRgb = Triple(0.86f, 0.87f, 0.90f), metalRgb = Triple(0.88f, 0.89f, 0.92f),
            h = 1.04f, sh = 1.10f, b = 1.09f, gorget = true, tabard = 1, tassets = true, mailSkirt = true, greaves = true, scabbard = true, skirt = 0.36f),
        spec("vla_champion", HelmetStyle.HOUNSKULL_BASCINET, ArmorStyle.GOTHIC_PLATE, M_STEEL,
            pauldrons = PauldronStyle.FLUTED_GOTHIC, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.SWEEPING_PLUME, face = FaceStyle.CLEAN, skin = vlaSkin,
            torsoRgb = Triple(0.90f, 0.91f, 0.94f), metalRgb = Triple(0.90f, 0.91f, 0.95f), accentRgb = Triple(0.98f, 0.82f, 0.42f),
            h = 1.05f, sh = 1.12f, b = 1.11f, gorget = true, tabard = 2, tassets = true, mailSkirt = true, greaves = true, scabbard = true, skirt = 0.37f),
        spec("vla_banner_knight", HelmetStyle.GREAT_HELM_CREST, ArmorStyle.NOBLE_CUIRASS, M_STEEL,
            pauldrons = PauldronStyle.FLUTED_GOTHIC, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.WINGS_NOBLE, face = FaceStyle.CLEAN, skin = vlaSkin,
            torsoRgb = Triple(0.94f, 0.94f, 0.96f), metalRgb = Triple(0.94f, 0.94f, 0.98f), accentRgb = Triple(1.0f, 0.85f, 0.44f),
            h = 1.07f, sh = 1.15f, b = 1.14f, gorget = true, tabard = 1, tassets = true, mailSkirt = true, greaves = true, scabbard = true, skirt = 0.40f),

        // ============================================================
        // STURGIA (17 dedicated models)
        // ============================================================
        spec("sty_woodsman", HelmetStyle.FUR_CAP, ArmorStyle.PEASANT_TUNIC, M_GAMBESON,
            face = FaceStyle.STUBBLE, skin = stySkin, hair = Triple(0.62f, 0.42f, 0.24f),
            torsoRgb = Triple(0.64f, 0.58f, 0.50f), clothRgb = Triple(0.70f, 0.72f, 0.76f),
            h = 1.01f, sh = 1.00f, b = 0.98f, pouch = true, skirt = 0.29f),
        spec("sty_warrior", HelmetStyle.SPANGEN_CAP, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            pauldrons = PauldronStyle.FUR_PAULDRONS, face = FaceStyle.FULL_BEARD, skin = stySkin, hair = Triple(0.56f, 0.36f, 0.20f),
            torsoRgb = Triple(0.68f, 0.64f, 0.58f), metalRgb = Triple(0.68f, 0.70f, 0.74f),
            h = 1.02f, sh = 1.04f, b = 1.03f, pouch = true, scabbard = true, skirt = 0.31f),
        spec("sty_soldier", HelmetStyle.NORSE_SPECTACLE, ArmorStyle.MAIL_HAUBERK, M_MAIL,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.FUR_MANTLE, face = FaceStyle.FULL_BEARD, skin = stySkin, hair = Triple(0.46f, 0.30f, 0.18f),
            torsoRgb = Triple(0.74f, 0.76f, 0.80f), metalRgb = Triple(0.74f, 0.76f, 0.80f),
            h = 1.03f, sh = 1.06f, b = 1.06f, gorget = true, mailSkirt = true, scabbard = true, skirt = 0.33f),
        spec("sty_spearman", HelmetStyle.NORSE_SPECTACLE, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.MAIL_MANTLE, back = BackAccessory.CAPE_SHORT, face = FaceStyle.BRAIDED_MUSTACHE, skin = stySkin, hair = Triple(0.36f, 0.26f, 0.18f),
            torsoRgb = Triple(0.56f, 0.44f, 0.34f), metalRgb = Triple(0.78f, 0.80f, 0.84f),
            h = 1.03f, sh = 1.07f, b = 1.07f, gorget = true, tabard = 2, mailSkirt = true, greaves = true, skirt = 0.34f),
        spec("sty_heavy_spearman", HelmetStyle.NORSE_SPECTACLE, ArmorStyle.GOTHIC_PLATE, M_LAMELLAR,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.FUR_MANTLE, crest = CrestStyle.GOLD_SPIKE, face = FaceStyle.LONG_BEARD_BRAID, skin = stySkin, hair = Triple(0.54f, 0.38f, 0.22f),
            torsoRgb = Triple(0.78f, 0.78f, 0.82f), metalRgb = Triple(0.84f, 0.86f, 0.90f),
            h = 1.05f, sh = 1.11f, b = 1.11f, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, skirt = 0.36f),
        spec("sty_axeman", HelmetStyle.SPANGEN_CAP, ArmorStyle.MAIL_HAUBERK, M_MAIL,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.FUR_MANTLE, face = FaceStyle.LONG_BEARD_BRAID, skin = stySkin, hair = Triple(0.66f, 0.38f, 0.18f),
            torsoRgb = Triple(0.72f, 0.74f, 0.78f), metalRgb = Triple(0.76f, 0.78f, 0.82f),
            h = 1.04f, sh = 1.09f, b = 1.09f, gorget = true, mailSkirt = true, scabbard = true, greaves = true, skirt = 0.34f),
        spec("sty_huscarl", HelmetStyle.NORSE_SPECTACLE, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.FUR_MANTLE, crest = CrestStyle.HORSEHAIR_COMB, face = FaceStyle.LONG_BEARD_BRAID, skin = stySkin, hair = Triple(0.52f, 0.34f, 0.20f),
            torsoRgb = Triple(0.82f, 0.82f, 0.86f), metalRgb = Triple(0.86f, 0.88f, 0.92f),
            h = 1.06f, sh = 1.13f, b = 1.13f, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, tabard = 1, skirt = 0.37f),
        spec("sty_brigand", HelmetStyle.FUR_CAP, ArmorStyle.FUR_BERSERKER, M_LEATHER,
            pauldrons = PauldronStyle.FUR_PAULDRONS, face = FaceStyle.FULL_BEARD, skin = stySkin, hair = Triple(0.42f, 0.24f, 0.14f),
            torsoRgb = Triple(0.54f, 0.42f, 0.32f), longHair = true,
            h = 1.03f, sh = 1.08f, b = 1.07f, pouch = true, sash = true, skirt = 0.30f),
        spec("sty_ulfhednar", HelmetStyle.WOLF_PELT_HELM, ArmorStyle.FUR_BERSERKER, M_LEATHER,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.FUR_MANTLE, face = FaceStyle.LONG_BEARD_BRAID, skin = stySkin, hair = Triple(0.58f, 0.36f, 0.20f),
            torsoRgb = Triple(0.48f, 0.44f, 0.40f), longHair = true,
            h = 1.05f, sh = 1.12f, b = 1.12f, sash = true, scabbard = true, skirt = 0.33f),
        spec("sty_berserker", HelmetStyle.WOLF_PELT_HELM, ArmorStyle.FUR_BERSERKER, M_MAIL,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.FUR_MANTLE, crest = CrestStyle.STAG_ANTLERS, face = FaceStyle.LONG_BEARD_BRAID, skin = stySkin, hair = Triple(0.72f, 0.34f, 0.16f),
            torsoRgb = Triple(0.62f, 0.62f, 0.66f), longHair = true,
            h = 1.08f, sh = 1.15f, b = 1.15f, mailSkirt = true, greaves = true, sash = true, skirt = 0.35f),
        spec("sty_skirmisher", HelmetStyle.FUR_CAP, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            back = BackAccessory.QUIVER, face = FaceStyle.STUBBLE, skin = stySkin, hair = Triple(0.58f, 0.42f, 0.26f),
            torsoRgb = Triple(0.66f, 0.62f, 0.56f), clothRgb = Triple(0.66f, 0.72f, 0.78f),
            h = 1.00f, sh = 0.99f, b = 0.96f, quiver = true, pouch = true, skirt = 0.29f),
        spec("sty_archer", HelmetStyle.SPANGEN_CAP, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.QUIVER, face = FaceStyle.BEARD_TRIM, skin = stySkin, hair = Triple(0.44f, 0.30f, 0.18f),
            torsoRgb = Triple(0.58f, 0.46f, 0.36f),
            h = 1.01f, sh = 1.01f, b = 0.99f, quiver = true, pouch = true, scabbard = true, skirt = 0.30f),
        spec("sty_hunter_archer", HelmetStyle.NORSE_SPECTACLE, ArmorStyle.MAIL_HAUBERK, M_MAIL,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.QUIVER, face = FaceStyle.FULL_BEARD, skin = stySkin, hair = Triple(0.60f, 0.44f, 0.26f),
            torsoRgb = Triple(0.72f, 0.74f, 0.78f),
            h = 1.02f, sh = 1.04f, b = 1.02f, gorget = true, quiver = true, scabbard = true, greaves = true, skirt = 0.32f),
        // Sturgia Noble Line
        spec("sty_varyag_youth", HelmetStyle.SPANGEN_CAP, ArmorStyle.MAIL_HAUBERK, M_MAIL,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.CAPE_SHORT, face = FaceStyle.STUBBLE, skin = stySkin, hair = Triple(0.64f, 0.48f, 0.28f),
            torsoRgb = Triple(0.74f, 0.76f, 0.80f), h = 1.02f, sh = 1.04f, b = 1.03f, gorget = true, scabbard = true, skirt = 0.32f),
        spec("sty_varyag_vet", HelmetStyle.NORSE_SPECTACLE, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.FUR_MANTLE, face = FaceStyle.BRAIDED_MUSTACHE, skin = stySkin, hair = Triple(0.52f, 0.36f, 0.22f),
            torsoRgb = Triple(0.80f, 0.80f, 0.84f), metalRgb = Triple(0.82f, 0.84f, 0.88f),
            h = 1.04f, sh = 1.08f, b = 1.07f, gorget = true, mailSkirt = true, greaves = true, scabbard = true, skirt = 0.34f),
        spec("sty_druzhinnik", HelmetStyle.NORSE_SPECTACLE, ArmorStyle.NOBLE_CUIRASS, M_LAMELLAR,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.FUR_MANTLE, crest = CrestStyle.HORSEHAIR_COMB, face = FaceStyle.FULL_BEARD, skin = stySkin, hair = Triple(0.46f, 0.30f, 0.18f),
            torsoRgb = Triple(0.84f, 0.82f, 0.78f), metalRgb = Triple(0.86f, 0.88f, 0.92f),
            h = 1.05f, sh = 1.11f, b = 1.10f, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, tabard = 1, skirt = 0.36f),
        spec("sty_raider_cav", HelmetStyle.CROWN_HELM, ArmorStyle.NOBLE_CUIRASS, M_STEEL,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.FUR_MANTLE, crest = CrestStyle.WINGS_NOBLE, face = FaceStyle.LONG_BEARD_BRAID, skin = stySkin, hair = Triple(0.62f, 0.44f, 0.24f),
            torsoRgb = Triple(0.88f, 0.88f, 0.92f), metalRgb = Triple(0.90f, 0.92f, 0.96f), accentRgb = Triple(0.98f, 0.84f, 0.46f),
            h = 1.07f, sh = 1.14f, b = 1.14f, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, tabard = 2, skirt = 0.39f),

        // ============================================================
        // KHUZAIT KHANATE (17 dedicated models)
        // ============================================================
        spec("khu_nomad", HelmetStyle.FUR_CAP, ArmorStyle.PEASANT_TUNIC, M_GAMBESON,
            face = FaceStyle.BRAIDED_MUSTACHE, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.66f, 0.56f, 0.44f), clothRgb = Triple(0.76f, 0.68f, 0.52f),
            h = 0.97f, sh = 0.98f, b = 0.96f, sash = true, pouch = true, skirt = 0.32f),
        spec("khu_tribal_warrior", HelmetStyle.FUR_CAP, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            pauldrons = PauldronStyle.LEATHER_PADS, face = FaceStyle.STUBBLE, skin = khuSkin, hair = Triple(0.14f, 0.11f, 0.10f),
            torsoRgb = Triple(0.68f, 0.54f, 0.42f), sash = true, pouch = true, skirt = 0.33f),
        spec("khu_tribesman", HelmetStyle.SPANGEN_CAP, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.FUR_PAULDRONS, face = FaceStyle.BRAIDED_MUSTACHE, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.58f, 0.44f, 0.32f), metalRgb = Triple(0.72f, 0.70f, 0.66f),
            h = 0.99f, sh = 1.00f, b = 1.00f, sash = true, scabbard = true, skirt = 0.34f),
        spec("khu_spearman", HelmetStyle.GOLDEN_KHAN_HELM, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.CAPE_SHORT, face = FaceStyle.BRAIDED_MUSTACHE, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.78f, 0.68f, 0.52f), metalRgb = Triple(0.78f, 0.74f, 0.68f),
            h = 1.01f, sh = 1.04f, b = 1.04f, gorget = true, sash = true, greaves = true, scabbard = true, skirt = 0.35f),
        spec("khu_darkhan", HelmetStyle.GOLDEN_KHAN_HELM, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.FUR_MANTLE, crest = CrestStyle.YAK_TAIL, face = FaceStyle.FULL_BEARD, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.86f, 0.76f, 0.56f), metalRgb = Triple(0.86f, 0.80f, 0.68f),
            h = 1.03f, sh = 1.09f, b = 1.09f, gorget = true, tassets = true, mailSkirt = true, sash = true, greaves = true, maskVeil = true, skirt = 0.37f),
        spec("khu_raider", HelmetStyle.FUR_CAP, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.LEATHER_PADS, back = BackAccessory.QUIVER, face = FaceStyle.BRAIDED_MUSTACHE, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.62f, 0.46f, 0.34f), h = 0.99f, sh = 1.01f, b = 1.00f, sash = true, scabbard = true, skirt = 0.34f),
        spec("khu_horseman", HelmetStyle.TURBAN_NASAL, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.CAPE_SHORT, face = FaceStyle.BEARD_TRIM, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.80f, 0.70f, 0.52f), metalRgb = Triple(0.78f, 0.76f, 0.72f),
            h = 1.01f, sh = 1.04f, b = 1.04f, gorget = true, sash = true, greaves = true, scabbard = true, skirt = 0.35f),
        spec("khu_heavy_lancer", HelmetStyle.GOLDEN_KHAN_HELM, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.GOLD_SPIKE, face = FaceStyle.BRAIDED_MUSTACHE, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.86f, 0.76f, 0.54f), metalRgb = Triple(0.84f, 0.80f, 0.70f),
            h = 1.03f, sh = 1.08f, b = 1.08f, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, skirt = 0.37f),
        spec("khu_hunter", HelmetStyle.FUR_CAP, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            back = BackAccessory.QUIVER, face = FaceStyle.CLEAN, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.72f, 0.62f, 0.48f), quiver = true, sash = true, pouch = true, skirt = 0.31f),
        spec("khu_marksman", HelmetStyle.SPANGEN_CAP, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.QUIVER, crest = CrestStyle.YAK_TAIL, face = FaceStyle.BRAIDED_MUSTACHE, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.80f, 0.70f, 0.54f), quiver = true, sash = true, scabbard = true, greaves = true, skirt = 0.33f),
        spec("khu_raider_ha", HelmetStyle.FUR_CAP, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.QUIVER, face = FaceStyle.BRAIDED_MUSTACHE, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.64f, 0.48f, 0.34f), quiver = true, sash = true, scabbard = true, skirt = 0.33f),
        spec("khu_heavy_ha", HelmetStyle.GOLDEN_KHAN_HELM, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.QUIVER, crest = CrestStyle.YAK_TAIL, face = FaceStyle.FULL_BEARD, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.84f, 0.74f, 0.54f), quiver = true, gorget = true, tassets = true, sash = true, greaves = true, skirt = 0.35f),
        // Khuzait Noble Line
        spec("khu_noble_son", HelmetStyle.FUR_CAP, ArmorStyle.MAIL_HAUBERK, M_MAIL,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.QUIVER, crest = CrestStyle.SMALL_PLUME, face = FaceStyle.CLEAN, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.76f, 0.74f, 0.72f), quiver = true, sash = true, scabbard = true, skirt = 0.33f),
        spec("khu_qangli", HelmetStyle.TURBAN_NASAL, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.QUIVER, face = FaceStyle.BRAIDED_MUSTACHE, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.82f, 0.72f, 0.54f), quiver = true, gorget = true, sash = true, scabbard = true, skirt = 0.34f),
        spec("khu_torguud", HelmetStyle.GOLDEN_KHAN_HELM, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.CAPE_SHORT, crest = CrestStyle.YAK_TAIL, face = FaceStyle.BEARD_TRIM, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.86f, 0.76f, 0.56f), quiver = true, gorget = true, tassets = true, greaves = true, scabbard = true, skirt = 0.35f),
        spec("khu_kheshig", HelmetStyle.GOLDEN_KHAN_HELM, ArmorStyle.NOBLE_CUIRASS, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.FUR_MANTLE, crest = CrestStyle.GOLD_SPIKE, face = FaceStyle.BRAIDED_MUSTACHE, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.92f, 0.80f, 0.54f), accentRgb = Triple(0.98f, 0.82f, 0.40f),
            h = 1.03f, sh = 1.07f, b = 1.06f, quiver = true, gorget = true, tassets = true, mailSkirt = true, greaves = true, maskVeil = true, skirt = 0.37f),
        spec("khu_khan_guard", HelmetStyle.GOLDEN_KHAN_HELM, ArmorStyle.NOBLE_CUIRASS, M_GOLD,
            pauldrons = PauldronStyle.FLUTED_GOTHIC, back = BackAccessory.FUR_MANTLE, crest = CrestStyle.WINGS_NOBLE, face = FaceStyle.FULL_BEARD, skin = khuSkin, hair = Triple(0.12f, 0.10f, 0.09f),
            torsoRgb = Triple(0.96f, 0.82f, 0.46f), metalRgb = Triple(0.94f, 0.84f, 0.52f), accentRgb = Triple(1.0f, 0.86f, 0.46f),
            h = 1.06f, sh = 1.12f, b = 1.11f, quiver = true, gorget = true, tassets = true, mailSkirt = true, greaves = true, maskVeil = true, tabard = 1, skirt = 0.39f),

        // ============================================================
        // ASERAI SULTANATE (20 dedicated models)
        // ============================================================
        spec("asa_tribesman", HelmetStyle.BANDIT_SCARF, ArmorStyle.PEASANT_TUNIC, M_GAMBESON,
            face = FaceStyle.STUBBLE, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.84f, 0.76f, 0.62f), clothRgb = Triple(0.88f, 0.80f, 0.64f),
            h = 0.98f, sh = 0.96f, b = 0.94f, sash = true, pouch = true, maskVeil = true, skirt = 0.34f),
        spec("asa_footman", HelmetStyle.TURBAN_NASAL, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            pauldrons = PauldronStyle.LEATHER_PADS, face = FaceStyle.BEARD_TRIM, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.82f, 0.74f, 0.60f), sash = true, pouch = true, skirt = 0.35f),
        spec("asa_infantry", HelmetStyle.DESERT_SILK_HELM, ArmorStyle.MAMLUK_SILK_MAIL, M_MAIL,
            pauldrons = PauldronStyle.MAIL_MANTLE, back = BackAccessory.CAPE_SHORT, face = FaceStyle.FULL_BEARD, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.78f, 0.76f, 0.74f), metalRgb = Triple(0.80f, 0.78f, 0.72f),
            h = 1.01f, sh = 1.02f, b = 1.02f, gorget = true, tabard = 1, mailSkirt = true, sash = true, scabbard = true, skirt = 0.36f),
        spec("asa_vet_infantry", HelmetStyle.DESERT_SILK_HELM, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.CRESCENT_FINIAL, face = FaceStyle.FULL_BEARD, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.88f, 0.78f, 0.56f), metalRgb = Triple(0.88f, 0.84f, 0.74f),
            h = 1.03f, sh = 1.07f, b = 1.07f, gorget = true, tassets = true, mailSkirt = true, tabard = 1, greaves = true, scabbard = true, skirt = 0.38f),
        spec("asa_skirmisher", HelmetStyle.BANDIT_SCARF, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.LEATHER_PADS, face = FaceStyle.STUBBLE, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.72f, 0.56f, 0.40f), maskVeil = true, sash = true, pouch = true, skirt = 0.33f),
        spec("asa_veteran_skirmisher", HelmetStyle.TURBAN_NASAL, ArmorStyle.MAMLUK_SILK_MAIL, M_MAIL,
            pauldrons = PauldronStyle.MAIL_MANTLE, back = BackAccessory.CAPE_SHORT, face = FaceStyle.BRAIDED_MUSTACHE, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.80f, 0.76f, 0.72f), gorget = true, sash = true, scabbard = true, greaves = true, skirt = 0.35f),
        spec("asa_archer_t3", HelmetStyle.TURBAN_NASAL, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            back = BackAccessory.QUIVER, face = FaceStyle.BEARD_TRIM, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.86f, 0.78f, 0.62f), quiver = true, sash = true, maskVeil = true, skirt = 0.34f),
        spec("asa_archer_t4", HelmetStyle.DESERT_SILK_HELM, ArmorStyle.MAMLUK_SILK_MAIL, M_MAIL,
            pauldrons = PauldronStyle.LEATHER_PADS, back = BackAccessory.QUIVER, face = FaceStyle.FULL_BEARD, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.82f, 0.78f, 0.72f), quiver = true, sash = true, scabbard = true, skirt = 0.35f),
        spec("asa_archer", HelmetStyle.DESERT_SILK_HELM, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.QUIVER, crest = CrestStyle.CRESCENT_FINIAL, face = FaceStyle.FULL_BEARD, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.90f, 0.80f, 0.58f), quiver = true, gorget = true, sash = true, greaves = true, scabbard = true, skirt = 0.36f),
        spec("asa_mamluke_soldier", HelmetStyle.TURBAN_NASAL, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.LEATHER_PADS, face = FaceStyle.STUBBLE, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.68f, 0.52f, 0.38f), tabard = 3, scabbard = true, skirt = 0.34f),
        spec("asa_mamluke_axeman", HelmetStyle.DESERT_SILK_HELM, ArmorStyle.MAMLUK_SILK_MAIL, M_MAIL,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, face = FaceStyle.BRAIDED_MUSTACHE, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.82f, 0.78f, 0.72f), gorget = true, sash = true, greaves = true, skirt = 0.35f),
        spec("asa_mamluke_guard", HelmetStyle.DESERT_SILK_HELM, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.CAPE_SHORT, crest = CrestStyle.GOLD_SPIKE, face = FaceStyle.FULL_BEARD, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.90f, 0.80f, 0.56f), metalRgb = Triple(0.88f, 0.82f, 0.70f),
            h = 1.03f, sh = 1.08f, b = 1.08f, gorget = true, tassets = true, mailSkirt = true, greaves = true, skirt = 0.37f),
        spec("asa_palace_guard", HelmetStyle.CROWN_HELM, ArmorStyle.NOBLE_CUIRASS, M_GOLD,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.CRESCENT_FINIAL, face = FaceStyle.LONG_BEARD_BRAID, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.96f, 0.84f, 0.52f), metalRgb = Triple(0.94f, 0.86f, 0.58f),
            h = 1.05f, sh = 1.11f, b = 1.10f, gorget = true, tassets = true, mailSkirt = true, tabard = 1, greaves = true, maskVeil = true, skirt = 0.39f),
        spec("asa_mamluke_regular", HelmetStyle.TURBAN_NASAL, ArmorStyle.MAMLUK_SILK_MAIL, M_MAIL,
            pauldrons = PauldronStyle.MAIL_MANTLE, back = BackAccessory.CAPE_SHORT, face = FaceStyle.BEARD_TRIM, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.80f, 0.78f, 0.76f), gorget = true, sash = true, scabbard = true, skirt = 0.35f),
        spec("asa_mamluke", HelmetStyle.DESERT_SILK_HELM, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.GOLD_SPIKE, face = FaceStyle.FULL_BEARD, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.90f, 0.80f, 0.58f), metalRgb = Triple(0.88f, 0.84f, 0.74f),
            h = 1.04f, sh = 1.08f, b = 1.07f, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, skirt = 0.37f),
        // Aserai Noble Line
        spec("asa_youth", HelmetStyle.BANDIT_SCARF, ArmorStyle.MAMLUK_SILK_MAIL, M_MAIL,
            pauldrons = PauldronStyle.LEATHER_PADS, back = BackAccessory.CAPE_SHORT, face = FaceStyle.CLEAN, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.84f, 0.80f, 0.72f), sash = true, scabbard = true, skirt = 0.34f),
        spec("asa_tribal_horse", HelmetStyle.TURBAN_NASAL, ArmorStyle.MAMLUK_SILK_MAIL, M_MAIL,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.CAPE_SHORT, face = FaceStyle.STUBBLE, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.84f, 0.78f, 0.68f), gorget = true, tabard = 2, scabbard = true, skirt = 0.35f),
        spec("asa_faris", HelmetStyle.DESERT_SILK_HELM, ArmorStyle.LAMELLAR_SCALE, M_LAMELLAR,
            pauldrons = PauldronStyle.SCALE_SHOULDERS, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.CRESCENT_FINIAL, face = FaceStyle.BEARD_TRIM, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.90f, 0.80f, 0.56f), gorget = true, tassets = true, greaves = true, scabbard = true, maskVeil = true, skirt = 0.37f),
        spec("asa_vet_faris", HelmetStyle.DESERT_SILK_HELM, ArmorStyle.NOBLE_CUIRASS, M_LAMELLAR,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.GOLD_SPIKE, face = FaceStyle.FULL_BEARD, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.94f, 0.84f, 0.54f), metalRgb = Triple(0.92f, 0.86f, 0.72f),
            h = 1.04f, sh = 1.09f, b = 1.08f, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, maskVeil = true, skirt = 0.38f),
        spec("asa_vanguard_faris", HelmetStyle.CROWN_HELM, ArmorStyle.NOBLE_CUIRASS, M_GOLD,
            pauldrons = PauldronStyle.FLUTED_GOTHIC, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.WINGS_NOBLE, face = FaceStyle.FULL_BEARD, skin = asaSkin, hair = Triple(0.10f, 0.08f, 0.07f),
            torsoRgb = Triple(0.98f, 0.86f, 0.50f), metalRgb = Triple(0.96f, 0.88f, 0.58f),
            h = 1.06f, sh = 1.13f, b = 1.12f, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, maskVeil = true, tabard = 1, skirt = 0.40f),

        // ============================================================
        // BATTANIAN HIGHLANDS (18 dedicated models)
        // ============================================================
        spec("bat_volunteer", HelmetStyle.NONE_HAIR, ArmorStyle.PEASANT_TUNIC, M_GAMBESON,
            face = FaceStyle.STUBBLE, skin = batSkin, hair = Triple(0.46f, 0.24f, 0.14f),
            torsoRgb = Triple(0.56f, 0.58f, 0.48f), clothRgb = Triple(0.50f, 0.62f, 0.46f),
            h = 0.99f, sh = 0.98f, b = 0.96f, pouch = true, longHair = true, skirt = 0.31f),
        spec("bat_clanwarrior", HelmetStyle.TARTAN_HOOD, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            pauldrons = PauldronStyle.TARTAN_SHOULDER, face = FaceStyle.BEARD_TRIM, skin = batSkin, hair = Triple(0.58f, 0.28f, 0.14f),
            torsoRgb = Triple(0.54f, 0.56f, 0.46f), clothRgb = Triple(0.46f, 0.60f, 0.42f), sash = true, pouch = true, skirt = 0.32f),
        spec("bat_trained_warrior", HelmetStyle.SPANGEN_CAP, ArmorStyle.HIGHLAND_TARTAN_MAIL, M_MAIL,
            pauldrons = PauldronStyle.TARTAN_SHOULDER, back = BackAccessory.CAPE_SHORT, face = FaceStyle.FULL_BEARD, skin = batSkin, hair = Triple(0.52f, 0.26f, 0.14f),
            torsoRgb = Triple(0.72f, 0.72f, 0.74f), sash = true, scabbard = true, skirt = 0.33f),
        spec("bat_picked_warrior", HelmetStyle.NORSE_SPECTACLE, ArmorStyle.HIGHLAND_TARTAN_MAIL, M_MAIL,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.CAPE_FLOWING, face = FaceStyle.BRAIDED_MUSTACHE, skin = batSkin, hair = Triple(0.38f, 0.20f, 0.12f),
            torsoRgb = Triple(0.76f, 0.74f, 0.72f), gorget = true, mailSkirt = true, greaves = true, scabbard = true, skirt = 0.34f),
        spec("bat_oathsworn", HelmetStyle.HIGHBORN_CORONET, ArmorStyle.NOBLE_CUIRASS, M_LAMELLAR,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.FUR_MANTLE, crest = CrestStyle.STAG_ANTLERS, face = FaceStyle.FULL_BEARD, skin = batSkin, hair = Triple(0.62f, 0.30f, 0.16f),
            torsoRgb = Triple(0.78f, 0.72f, 0.56f), metalRgb = Triple(0.84f, 0.80f, 0.68f),
            h = 1.04f, sh = 1.09f, b = 1.08f, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, tabard = 3, skirt = 0.36f),
        spec("bat_falx", HelmetStyle.TARTAN_HOOD, ArmorStyle.FUR_BERSERKER, M_LEATHER,
            pauldrons = PauldronStyle.FUR_PAULDRONS, face = FaceStyle.FULL_BEARD, skin = batSkin, hair = Triple(0.66f, 0.30f, 0.14f),
            torsoRgb = Triple(0.56f, 0.44f, 0.32f), longHair = true, sash = true, skirt = 0.32f),
        spec("bat_vet_falx", HelmetStyle.WOLF_PELT_HELM, ArmorStyle.HIGHLAND_TARTAN_MAIL, M_MAIL,
            pauldrons = PauldronStyle.TARTAN_SHOULDER, back = BackAccessory.FUR_MANTLE, face = FaceStyle.LONG_BEARD_BRAID, skin = batSkin, hair = Triple(0.54f, 0.24f, 0.12f),
            torsoRgb = Triple(0.74f, 0.72f, 0.70f), h = 1.04f, sh = 1.10f, b = 1.09f, mailSkirt = true, greaves = true, sash = true, skirt = 0.35f),
        spec("bat_skirmisher", HelmetStyle.COIF_HOOD, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.TARTAN_SHOULDER, face = FaceStyle.STUBBLE, skin = batSkin, hair = Triple(0.42f, 0.24f, 0.14f),
            torsoRgb = Triple(0.58f, 0.46f, 0.34f), pouch = true, sash = true, skirt = 0.31f),
        spec("bat_woodrunner", HelmetStyle.TARTAN_HOOD, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.CAPE_SHORT, face = FaceStyle.BEARD_TRIM, skin = batSkin, hair = Triple(0.56f, 0.32f, 0.16f),
            torsoRgb = Triple(0.54f, 0.44f, 0.32f), sash = true, scabbard = true, skirt = 0.32f),
        spec("bat_wildling", HelmetStyle.WOLF_PELT_HELM, ArmorStyle.HIGHLAND_TARTAN_MAIL, M_MAIL,
            pauldrons = PauldronStyle.TARTAN_SHOULDER, back = BackAccessory.CAPE_FLOWING, face = FaceStyle.FULL_BEARD, skin = batSkin, hair = Triple(0.48f, 0.22f, 0.12f),
            torsoRgb = Triple(0.74f, 0.74f, 0.72f), gorget = true, greaves = true, sash = true, scabbard = true, skirt = 0.34f),
        spec("bat_scout", HelmetStyle.TARTAN_HOOD, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            back = BackAccessory.QUIVER, face = FaceStyle.CLEAN, skin = batSkin, hair = Triple(0.44f, 0.28f, 0.16f),
            torsoRgb = Triple(0.52f, 0.56f, 0.42f), quiver = true, pouch = true, skirt = 0.30f),
        spec("bat_raider", HelmetStyle.SPANGEN_CAP, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.TARTAN_SHOULDER, back = BackAccessory.CAPE_SHORT, face = FaceStyle.BRAIDED_MUSTACHE, skin = batSkin, hair = Triple(0.58f, 0.30f, 0.14f),
            torsoRgb = Triple(0.58f, 0.44f, 0.34f), scabbard = true, sash = true, skirt = 0.33f),
        spec("bat_horseman", HelmetStyle.NORSE_SPECTACLE, ArmorStyle.HIGHLAND_TARTAN_MAIL, M_MAIL,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.CAPE_FLOWING, face = FaceStyle.FULL_BEARD, skin = batSkin, hair = Triple(0.46f, 0.26f, 0.14f),
            torsoRgb = Triple(0.76f, 0.76f, 0.74f), gorget = true, greaves = true, scabbard = true, skirt = 0.35f),
        // Battania Noble Line (Fiann)
        spec("bat_highborn_youth", HelmetStyle.TARTAN_HOOD, ArmorStyle.QUILTED_GAMBESON, M_GAMBESON,
            pauldrons = PauldronStyle.TARTAN_SHOULDER, back = BackAccessory.QUIVER, face = FaceStyle.CLEAN, skin = batSkin, hair = Triple(0.58f, 0.32f, 0.16f),
            torsoRgb = Triple(0.50f, 0.58f, 0.44f), quiver = true, sash = true, longHair = true, skirt = 0.32f),
        spec("bat_highborn_warrior", HelmetStyle.HIGHBORN_CORONET, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.TARTAN_SHOULDER, back = BackAccessory.QUIVER, face = FaceStyle.STUBBLE, skin = batSkin, hair = Triple(0.62f, 0.34f, 0.16f),
            torsoRgb = Triple(0.56f, 0.44f, 0.32f), quiver = true, sash = true, scabbard = true, skirt = 0.33f),
        spec("bat_hero", HelmetStyle.HIGHBORN_CORONET, ArmorStyle.HIGHLAND_TARTAN_MAIL, M_MAIL,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.QUIVER, crest = CrestStyle.SMALL_PLUME, face = FaceStyle.BEARD_TRIM, skin = batSkin, hair = Triple(0.48f, 0.26f, 0.14f),
            torsoRgb = Triple(0.78f, 0.76f, 0.72f), quiver = true, gorget = true, scabbard = true, greaves = true, skirt = 0.35f),
        spec("bat_fiann", HelmetStyle.HIGHBORN_CORONET, ArmorStyle.HIGHLAND_TARTAN_MAIL, M_LAMELLAR,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.GOLD_SPIKE, face = FaceStyle.FULL_BEARD, skin = batSkin, hair = Triple(0.54f, 0.28f, 0.14f),
            torsoRgb = Triple(0.82f, 0.76f, 0.60f), quiver = true, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, skirt = 0.36f),
        spec("bat_fiann_champion", HelmetStyle.CROWN_HELM, ArmorStyle.NOBLE_CUIRASS, M_LAMELLAR,
            pauldrons = PauldronStyle.FUR_PAULDRONS, back = BackAccessory.CAPE_FLOWING, crest = CrestStyle.STAG_ANTLERS, face = FaceStyle.LONG_BEARD_BRAID, skin = batSkin, hair = Triple(0.66f, 0.32f, 0.14f),
            torsoRgb = Triple(0.88f, 0.80f, 0.56f), metalRgb = Triple(0.88f, 0.84f, 0.70f), accentRgb = Triple(0.98f, 0.82f, 0.42f),
            h = 1.06f, sh = 1.12f, b = 1.10f, quiver = true, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, tabard = 3, skirt = 0.39f),

        // ============================================================
        // MERCENARIES & BANDITS (4 dedicated models)
        // ============================================================
        spec("merc_sellsword", HelmetStyle.KETTLE_HAT, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.BEDROLL, face = FaceStyle.FULL_BEARD, skin = vlaSkin, hair = Triple(0.32f, 0.22f, 0.14f),
            torsoRgb = Triple(0.54f, 0.44f, 0.36f), clothRgb = Triple(0.68f, 0.58f, 0.44f), metalRgb = Triple(0.72f, 0.72f, 0.74f),
            h = 1.02f, sh = 1.04f, b = 1.04f, gorget = true, scabbard = true, pouch = true, skirt = 0.31f),
        spec("merc_watchman", HelmetStyle.SALLET, ArmorStyle.GOTHIC_PLATE, M_STEEL,
            pauldrons = PauldronStyle.LAYERED_PLATE, back = BackAccessory.CAPE_SHORT, crest = CrestStyle.SMALL_PLUME, face = FaceStyle.BRAIDED_MUSTACHE, skin = vlaSkin, hair = Triple(0.28f, 0.20f, 0.14f),
            torsoRgb = Triple(0.78f, 0.78f, 0.80f), clothRgb = Triple(0.72f, 0.56f, 0.38f), metalRgb = Triple(0.80f, 0.80f, 0.84f),
            h = 1.03f, sh = 1.07f, b = 1.07f, gorget = true, tabard = 2, tassets = true, greaves = true, scabbard = true, skirt = 0.34f),
        spec("bandit_looter", HelmetStyle.BANDIT_SCARF, ArmorStyle.PEASANT_TUNIC, M_GAMBESON,
            face = FaceStyle.STUBBLE, skin = vlaSkin, hair = Triple(0.20f, 0.16f, 0.12f),
            torsoRgb = Triple(0.46f, 0.42f, 0.36f), clothRgb = Triple(0.42f, 0.38f, 0.32f),
            h = 0.96f, sh = 0.94f, b = 0.92f, maskVeil = true, pouch = true, longHair = true, skirt = 0.27f),
        spec("bandit_raider", HelmetStyle.FUR_CAP, ArmorStyle.LEATHER_BRIGANDINE, M_LEATHER,
            pauldrons = PauldronStyle.LEATHER_PADS, back = BackAccessory.QUIVER, face = FaceStyle.FULL_BEARD, skin = batSkin, hair = Triple(0.30f, 0.20f, 0.12f),
            torsoRgb = Triple(0.48f, 0.40f, 0.32f), clothRgb = Triple(0.44f, 0.42f, 0.36f),
            h = 1.00f, sh = 1.00f, b = 0.99f, quiver = true, pouch = true, scabbard = true, skirt = 0.30f)
    ).associateBy { it.specKey }

    fun heroSpecForCulture(culture: CultureId?): TroopModelSpec {
        val c = culture ?: CultureId.VLANDIR
        val key = "hero_${c.name.lowercase()}"
        val skin = when (c) {
            CultureId.EMPIRE -> empSkin; CultureId.VLANDIR -> vlaSkin; CultureId.STYRGJA -> stySkin
            CultureId.KHUZAAR -> khuSkin; CultureId.ASARAI -> asaSkin; CultureId.BATTANIA -> batSkin
        }
        return when (c) {
            CultureId.EMPIRE -> spec(key, HelmetStyle.CATAPHRACT_MASKED, ArmorStyle.NOBLE_CUIRASS, M_LAMELLAR,
                PauldronStyle.FLUTED_GOTHIC, BackAccessory.CAPE_FLOWING, CrestStyle.WINGS_NOBLE, FaceStyle.CLEAN, skin,
                torsoRgb = Triple(0.96f, 0.86f, 0.56f), metalRgb = Triple(0.94f, 0.90f, 0.82f), accentRgb = Triple(1f, 0.86f, 0.44f),
                h = 1.08f, sh = 1.15f, b = 1.12f, gorget = true, pteruges = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, tabard = 1, skirt = 0.40f)
            CultureId.VLANDIR -> spec(key, HelmetStyle.CROWN_HELM, ArmorStyle.NOBLE_CUIRASS, M_STEEL,
                PauldronStyle.FLUTED_GOTHIC, BackAccessory.CAPE_FLOWING, CrestStyle.WINGS_NOBLE, FaceStyle.STUBBLE, skin,
                torsoRgb = Triple(0.95f, 0.95f, 0.98f), metalRgb = Triple(0.96f, 0.96f, 1.0f), accentRgb = Triple(1f, 0.86f, 0.44f),
                h = 1.08f, sh = 1.15f, b = 1.12f, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, tabard = 1, skirt = 0.40f)
            CultureId.STYRGJA -> spec(key, HelmetStyle.CROWN_HELM, ArmorStyle.NOBLE_CUIRASS, M_LAMELLAR,
                PauldronStyle.FUR_PAULDRONS, BackAccessory.FUR_MANTLE, CrestStyle.STAG_ANTLERS, FaceStyle.LONG_BEARD_BRAID, skin,
                hair = Triple(0.66f, 0.46f, 0.24f), torsoRgb = Triple(0.88f, 0.88f, 0.92f), metalRgb = Triple(0.92f, 0.94f, 0.98f),
                h = 1.09f, sh = 1.16f, b = 1.14f, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, tabard = 2, skirt = 0.39f)
            CultureId.KHUZAAR -> spec(key, HelmetStyle.GOLDEN_KHAN_HELM, ArmorStyle.NOBLE_CUIRASS, M_GOLD,
                PauldronStyle.SCALE_SHOULDERS, BackAccessory.FUR_MANTLE, CrestStyle.YAK_TAIL, FaceStyle.BRAIDED_MUSTACHE, skin,
                hair = Triple(0.12f, 0.10f, 0.09f), torsoRgb = Triple(0.98f, 0.84f, 0.48f), metalRgb = Triple(0.96f, 0.86f, 0.54f),
                h = 1.07f, sh = 1.13f, b = 1.11f, quiver = true, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, tabard = 1, skirt = 0.40f)
            CultureId.ASARAI -> spec(key, HelmetStyle.CROWN_HELM, ArmorStyle.NOBLE_CUIRASS, M_GOLD,
                PauldronStyle.SCALE_SHOULDERS, BackAccessory.CAPE_FLOWING, CrestStyle.CRESCENT_FINIAL, FaceStyle.FULL_BEARD, skin,
                hair = Triple(0.10f, 0.08f, 0.07f), torsoRgb = Triple(0.98f, 0.88f, 0.52f), metalRgb = Triple(0.96f, 0.88f, 0.60f),
                h = 1.07f, sh = 1.13f, b = 1.10f, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, maskVeil = true, tabard = 1, skirt = 0.41f)
            CultureId.BATTANIA -> spec(key, HelmetStyle.HIGHBORN_CORONET, ArmorStyle.NOBLE_CUIRASS, M_LAMELLAR,
                PauldronStyle.FUR_PAULDRONS, BackAccessory.CAPE_FLOWING, CrestStyle.STAG_ANTLERS, FaceStyle.FULL_BEARD, skin,
                hair = Triple(0.62f, 0.30f, 0.14f), torsoRgb = Triple(0.90f, 0.82f, 0.56f), metalRgb = Triple(0.90f, 0.86f, 0.72f),
                h = 1.08f, sh = 1.14f, b = 1.11f, quiver = true, gorget = true, tassets = true, mailSkirt = true, greaves = true, scabbard = true, tabard = 3, skirt = 0.40f)
        }
    }

    fun lordSpecForCulture(culture: CultureId?): TroopModelSpec {
        val base = heroSpecForCulture(culture)
        return base.copy(
            specKey = "lord_${(culture ?: CultureId.VLANDIR).name.lowercase()}",
            heightScale = base.heightScale - 0.01f,
            helmet = HelmetStyle.CROWN_HELM,
            back = BackAccessory.LORD_BANNER_CREST
        )
    }

    fun resolveForBattleUnit(u: BattleUnit): TroopModelSpec {
        if (u.isHero) return heroSpecForCulture(u.culture)
        if (u.isCommanderLord) return lordSpecForCulture(u.culture)
        unitSpecs[u.troopId]?.let { return it }
        // Fallback synthesis for any dynamic/companion unit ID
        val c = u.culture ?: CultureId.VLANDIR
        val base = when {
            u.tier >= 5 -> when (c) {
                CultureId.EMPIRE -> unitSpecs["emp_legionary"]!!
                CultureId.VLANDIR -> unitSpecs["vla_banner_knight"]!!
                CultureId.STYRGJA -> unitSpecs["sty_huscarl"]!!
                CultureId.KHUZAAR -> unitSpecs["khu_darkhan"]!!
                CultureId.ASARAI -> unitSpecs["asa_vet_infantry"]!!
                CultureId.BATTANIA -> unitSpecs["bat_oathsworn"]!!
            }
            u.isRanged -> unitSpecs["vla_crossbowman"]!!
            else -> unitSpecs["merc_sellsword"]!!
        }
        return base.copy(specKey = "${u.troopId}_t${u.tier}")
    }

    fun resolveFromAssetPath(assetPath: String): TroopModelSpec {
        val lower = assetPath.lowercase()
        val isHeavy = lower.contains("heavy_infantry") || lower.contains("tier6")
        val isMid = lower.contains("tier4") || lower.contains("cavalry") || lower.contains("spearman")
        val isRanged = lower.contains("archer") || lower.contains("crossbow")
        return when {
            lower.contains("empire") && isHeavy -> unitSpecs["emp_elite_cataphract"]!!
            lower.contains("empire") && isRanged -> unitSpecs["emp_palatine"]!!
            lower.contains("empire") && isMid -> unitSpecs["emp_vet_infantry"]!!
            lower.contains("empire") -> unitSpecs["emp_infantry"]!!
            lower.contains("vlandia") && isHeavy -> unitSpecs["vla_banner_knight"]!!
            lower.contains("vlandia") && isRanged -> unitSpecs["vla_crossbowman"]!!
            lower.contains("vlandia") && isMid -> unitSpecs["vla_swordsman"]!!
            lower.contains("vlandia") -> unitSpecs["vla_footman"]!!
            lower.contains("sturgia") && isHeavy -> unitSpecs["sty_huscarl"]!!
            lower.contains("sturgia") && isRanged -> unitSpecs["sty_hunter_archer"]!!
            lower.contains("sturgia") && isMid -> unitSpecs["sty_spearman"]!!
            lower.contains("sturgia") -> unitSpecs["sty_warrior"]!!
            lower.contains("khuzait") && isHeavy -> unitSpecs["khu_khan_guard"]!!
            lower.contains("khuzait") && isRanged -> unitSpecs["khu_marksman"]!!
            lower.contains("khuzait") && isMid -> unitSpecs["khu_horseman"]!!
            lower.contains("khuzait") -> unitSpecs["khu_tribal_warrior"]!!
            lower.contains("aserai") && isHeavy -> unitSpecs["asa_vanguard_faris"]!!
            lower.contains("aserai") && isRanged -> unitSpecs["asa_archer"]!!
            lower.contains("aserai") && isMid -> unitSpecs["asa_infantry"]!!
            lower.contains("aserai") -> unitSpecs["asa_footman"]!!
            lower.contains("battania") && isHeavy -> unitSpecs["bat_fiann_champion"]!!
            lower.contains("battania") && isRanged -> unitSpecs["bat_highborn_warrior"]!!
            lower.contains("battania") && isMid -> unitSpecs["bat_picked_warrior"]!!
            lower.contains("battania") -> unitSpecs["bat_clanwarrior"]!!
            else -> unitSpecs["merc_sellsword"]!!
        }
    }

    fun resolveHorseForUnit(u: BattleUnit): HorseModelSpec {
        val c = u.culture ?: CultureId.VLANDIR
        val key = when {
            u.isHero -> "horse_hero_${c.name.lowercase()}"
            u.isCommanderLord -> "horse_lord_${c.name.lowercase()}"
            else -> "horse_${u.troopId}"
        }
        val tier = u.tier
        val isNoble = u.isHero || u.isCommanderLord || tier >= 6
        val (coatR, coatG, coatB) = when (c) {
            CultureId.VLANDIR -> if (isNoble) Triple(0.16f, 0.14f, 0.14f) else if (tier >= 4) Triple(0.46f, 0.24f, 0.14f) else Triple(0.56f, 0.34f, 0.20f)
            CultureId.EMPIRE -> if (isNoble || u.troopId.contains("cataphract")) Triple(0.76f, 0.76f, 0.74f) else if (tier >= 4) Triple(0.48f, 0.30f, 0.20f) else Triple(0.56f, 0.38f, 0.26f)
            CultureId.STYRGJA -> if (isNoble) Triple(0.72f, 0.73f, 0.72f) else Triple(0.36f, 0.26f, 0.20f)
            CultureId.KHUZAAR -> if (isNoble) Triple(0.68f, 0.56f, 0.40f) else Triple(0.54f, 0.42f, 0.30f)
            CultureId.ASARAI -> if (isNoble) Triple(0.84f, 0.72f, 0.52f) else Triple(0.72f, 0.54f, 0.36f)
            CultureId.BATTANIA -> if (isNoble) Triple(0.26f, 0.20f, 0.16f) else Triple(0.46f, 0.30f, 0.19f)
        }
        val (maneR, maneG, maneB) = when {
            coatR > 0.70f && c == CultureId.EMPIRE -> Triple(0.22f, 0.21f, 0.20f)
            c == CultureId.ASARAI -> Triple(0.22f, 0.14f, 0.09f)
            else -> Triple(0.09f, 0.08f, 0.07f)
        }
        val armorStyle = when {
            c == CultureId.EMPIRE && (isNoble || tier >= 5 || u.troopId.contains("cataphract")) -> HorseArmorStyle.SCALE_CATAPHRACT
            c == CultureId.VLANDIR && (isNoble || tier >= 5) -> HorseArmorStyle.GOTHIC_PLATE_BARDING
            c == CultureId.VLANDIR && tier >= 3 -> HorseArmorStyle.FULL_CAPARISON
            c == CultureId.STYRGJA && tier >= 4 -> HorseArmorStyle.FUR_SADDLE
            c == CultureId.ASARAI && (isNoble || tier >= 4) -> HorseArmorStyle.DESERT_SILK
            c == CultureId.KHUZAAR && (isNoble || tier >= 4) -> HorseArmorStyle.STEPPE_TACK
            tier >= 4 -> HorseArmorStyle.HALF_CAPARISON
            else -> HorseArmorStyle.LEATHER_BRIDLE
        }
        val metalRgb = when (c) {
            CultureId.EMPIRE -> Triple(0.86f, 0.88f, 0.92f)
            CultureId.KHUZAAR, CultureId.ASARAI -> if (isNoble) Triple(0.92f, 0.78f, 0.44f) else Triple(0.74f, 0.70f, 0.62f)
            else -> Triple(0.84f, 0.85f, 0.88f)
        }
        return HorseModelSpec(
            specKey = key,
            coatR = coatR, coatG = coatG, coatB = coatB,
            maneR = maneR, maneG = maneG, maneB = maneB,
            armor = armorStyle,
            bulkScale = if (isNoble || tier >= 5) 1.06f else if (c == CultureId.ASARAI || c == CultureId.KHUZAAR) 0.97f else 1.0f,
            heightScale = if (isNoble) 1.04f else 1.0f,
            metalR = metalRgb.first, metalG = metalRgb.second, metalB = metalRgb.third,
            hasChanfron = armorStyle == HorseArmorStyle.SCALE_CATAPHRACT ||
                armorStyle == HorseArmorStyle.GOTHIC_PLATE_BARDING ||
                armorStyle == HorseArmorStyle.STEPPE_TACK ||
                armorStyle == HorseArmorStyle.DESERT_SILK,
            hasPlume = isNoble,
            hasPeytral = armorStyle == HorseArmorStyle.SCALE_CATAPHRACT ||
                armorStyle == HorseArmorStyle.GOTHIC_PLATE_BARDING ||
                armorStyle == HorseArmorStyle.STEPPE_TACK ||
                armorStyle == HorseArmorStyle.DESERT_SILK ||
                tier >= 5,
            hasCrinet = armorStyle == HorseArmorStyle.SCALE_CATAPHRACT ||
                armorStyle == HorseArmorStyle.GOTHIC_PLATE_BARDING ||
                armorStyle == HorseArmorStyle.STEPPE_TACK,
            hasSaddleBags = u.troopId.contains("raider") || u.troopId.contains("scout") || u.troopId.contains("horse_archer") || u.troopId.contains("ha")
        )
    }

    fun resolveHorseFromAssetPath(assetPath: String): HorseModelSpec {
        val lower = assetPath.lowercase()
        val isBlack = lower.contains("black")
        val isGrey = lower.contains("grey")
        val isDesert = lower.contains("desert")
        val isSteppe = lower.contains("steppe")
        val isWarhorse = lower.contains("warhorse")
        val (r, g, b) = when {
            isBlack -> Triple(0.16f, 0.15f, 0.16f)
            isGrey -> Triple(0.76f, 0.75f, 0.72f)
            isDesert -> Triple(0.78f, 0.62f, 0.42f)
            isSteppe -> Triple(0.68f, 0.56f, 0.42f)
            else -> Triple(0.46f, 0.28f, 0.17f)
        }
        return HorseModelSpec(
            specKey = assetPath,
            coatR = r, coatG = g, coatB = b,
            maneR = if (isGrey) 0.62f else 0.12f,
            maneG = if (isGrey) 0.60f else 0.10f,
            maneB = if (isGrey) 0.58f else 0.09f,
            armor = when {
                isWarhorse && isBlack -> HorseArmorStyle.GOTHIC_PLATE_BARDING
                isWarhorse && isGrey -> HorseArmorStyle.SCALE_CATAPHRACT
                isWarhorse -> HorseArmorStyle.FULL_CAPARISON
                isDesert -> HorseArmorStyle.DESERT_SILK
                isSteppe -> HorseArmorStyle.STEPPE_TACK
                else -> HorseArmorStyle.LEATHER_BRIDLE
            },
            hasChanfron = isWarhorse,
            hasPlume = isWarhorse && isBlack,
            hasPeytral = isWarhorse,
            hasCrinet = isWarhorse && (isBlack || isGrey)
        )
    }
}
