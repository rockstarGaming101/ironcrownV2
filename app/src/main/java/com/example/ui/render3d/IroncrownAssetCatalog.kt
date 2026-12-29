package com.example.ui.render3d

import com.example.model.BattleUnit
import com.example.model.CultureId
import com.example.model.TroopFormation
import com.example.model.WeaponKind
import kotlin.math.abs

/**
 * Deterministic resolver mapping Iron Crown factions, troop roles, tiers, and scene props
 * to the bundled assets/ironcrown/ GLB 2.0 asset pack.
 */
object IroncrownAssetCatalog {

    const val ASSET_ROOT = "ironcrown/"
    const val MANIFEST_PATH = "ironcrown/catalog/asset_manifest.json"

    val cultures = listOf(
        "vlandia",
        "sturgia",
        "aserai",
        "battania",
        "khuzait",
        "northern_empire",
        "southern_empire",
        "western_empire"
    )

    val roles = listOf(
        "light_infantry",
        "spearman",
        "archer",
        "crossbowman",
        "scout",
        "cavalry",
        "horse_archer"
    )

    val tiers = listOf(2, 4, 6)

    val horseFiles = listOf(
        "ironcrown/horses/warhorse_bay.glb",
        "ironcrown/horses/warhorse_black.glb",
        "ironcrown/horses/warhorse_grey.glb",
        "ironcrown/horses/desert_horse.glb",
        "ironcrown/horses/steppe_horse.glb"
    )

    fun resolveCultureSlug(culture: CultureId?, unitIdOrName: String = "", colorHex: Long = 0L): String {
        return when (culture) {
            CultureId.VLANDIR -> "vlandia"
            CultureId.STYRGJA -> "sturgia"
            CultureId.ASARAI -> "aserai"
            CultureId.BATTANIA -> "battania"
            CultureId.KHUZAAR -> "khuzait"
            CultureId.EMPIRE -> {
                val hint = unitIdOrName.lowercase()
                when {
                    hint.contains("north") -> "northern_empire"
                    hint.contains("west") -> "western_empire"
                    hint.contains("south") -> "southern_empire"
                    colorHex == 0xFF7B4E93L -> "northern_empire"
                    colorHex == 0xFF8C5A48L -> "western_empire"
                    else -> "southern_empire"
                }
            }
            null -> {
                val h = abs(unitIdOrName.hashCode())
                cultures[h % cultures.size]
            }
        }
    }

    fun resolveCharacterGlbPath(
        culture: CultureId?,
        formation: TroopFormation,
        tier: Int,
        isHero: Boolean = false,
        isCommanderLord: Boolean = false,
        isCrossbow: Boolean = false,
        isAntiCavalry: Boolean = false,
        weaponKind: WeaponKind = WeaponKind.ONE_HANDED,
        unitIdOrName: String = "",
        colorHex: Long = 0L
    ): String {
        val slug = resolveCultureSlug(culture, unitIdOrName, colorHex)

        if (isHero || isCommanderLord) {
            return if (formation == TroopFormation.HORSE_ARCHERS) {
                "ironcrown/characters/${slug}_horse_archer_tier6.glb"
            } else if (formation == TroopFormation.ARCHERS) {
                "ironcrown/characters/${slug}_archer_tier6.glb"
            } else if (formation == TroopFormation.CAVALRY) {
                "ironcrown/characters/${slug}_cavalry_tier6.glb"
            } else {
                "ironcrown/characters/${slug}_heavy_infantry.glb"
            }
        }

        val mappedTier = when {
            tier >= 5 -> 6
            tier >= 3 -> 4
            else -> 2
        }

        val role = when (formation) {
            TroopFormation.INFANTRY -> when {
                tier >= 5 && weaponKind != WeaponKind.POLEARM && !isAntiCavalry -> return "ironcrown/characters/${slug}_heavy_infantry.glb"
                isAntiCavalry || weaponKind == WeaponKind.POLEARM -> "spearman"
                else -> "light_infantry"
            }
            TroopFormation.ARCHERS -> if (isCrossbow) "crossbowman" else "archer"
            TroopFormation.CAVALRY -> if (tier <= 2) "scout" else "cavalry"
            TroopFormation.HORSE_ARCHERS -> "horse_archer"
        }

        return "ironcrown/characters/${slug}_${role}_tier${mappedTier}.glb"
    }

    fun resolveCharacterGlbPath(u: BattleUnit): String = resolveCharacterGlbPath(
        culture = u.culture,
        formation = u.formation,
        tier = u.tier,
        isHero = u.isHero,
        isCommanderLord = u.isCommanderLord,
        isCrossbow = u.isCrossbow,
        isAntiCavalry = u.isAntiCavalry,
        weaponKind = u.weaponKind,
        unitIdOrName = "${u.troopId}_${u.name}",
        colorHex = u.colorHex
    )

    fun resolveHorseGlbPath(culture: CultureId?, seed: Int, tier: Int = 4): String {
        return when (culture) {
            CultureId.ASARAI -> "ironcrown/horses/desert_horse.glb"
            CultureId.KHUZAAR -> "ironcrown/horses/steppe_horse.glb"
            CultureId.VLANDIR -> if (tier >= 5) "ironcrown/horses/warhorse_black.glb" else "ironcrown/horses/warhorse_bay.glb"
            CultureId.STYRGJA -> if (abs(seed) % 2 == 0) "ironcrown/horses/warhorse_grey.glb" else "ironcrown/horses/warhorse_bay.glb"
            CultureId.EMPIRE -> when (abs(seed) % 3) {
                0 -> "ironcrown/horses/warhorse_grey.glb"
                1 -> "ironcrown/horses/warhorse_bay.glb"
                else -> "ironcrown/horses/warhorse_black.glb"
            }
            CultureId.BATTANIA -> if (abs(seed) % 2 == 0) "ironcrown/horses/warhorse_bay.glb" else "ironcrown/horses/steppe_horse.glb"
            null -> horseFiles[abs(seed) % horseFiles.size]
        }
    }

    fun selectHumanoidClip(
        alive: Boolean,
        isMounted: Boolean,
        isMoving: Boolean,
        moveSpeedRatio: Float,
        isRanged: Boolean,
        isCrossbow: Boolean,
        isBlocking: Boolean,
        hitFlashTimer: Float,
        swingAnimTimer: Float,
        weaponKind: WeaponKind,
        isBraced: Boolean = false,
        isChargingLance: Boolean = false,
        isThrowing: Boolean = false
    ): String {
        if (!alive) return "death"
        if (hitFlashTimer > 0.04f) return "hit"
        if (swingAnimTimer > 0f) {
            return when {
                isThrowing -> "javelin_throw"
                isRanged && isCrossbow -> "crossbow"
                isRanged -> "bow"
                isMounted && weaponKind == WeaponKind.POLEARM -> "cavalry_couch"
                isMounted -> "cavalry_slash"
                weaponKind == WeaponKind.POLEARM -> "spear_thrust"
                weaponKind == WeaponKind.TWO_HANDED -> "overhead_strike"
                else -> "sword_slash"
            }
        }
        if (isBlocking) return "block"
        if (isBraced && !isMounted && !isRanged) return "brace_spear"
        if (isChargingLance && isMounted && !isRanged) return "cavalry_couch"
        if (isMounted) return if (isRanged && isCrossbow) "crossbow" else if (isRanged) "bow" else "mount"
        if (isMoving && moveSpeedRatio > 0.48f) return "run"
        if (isMoving && moveSpeedRatio > 0.05f) return "walk"
        return "idle"
    }

    fun selectHorseClip(alive: Boolean, moveSpeedRatio: Float, hitFlashTimer: Float = 0f): String {
        if (!alive) return "death"
        if (hitFlashTimer > 0.05f) return "hit"
        return when {
            moveSpeedRatio > 0.65f -> "gallop"
            moveSpeedRatio > 0.35f -> "canter"
            moveSpeedRatio > 0.14f -> "trot"
            moveSpeedRatio > 0.04f -> "walk"
            else -> "idle"
        }
    }
}
