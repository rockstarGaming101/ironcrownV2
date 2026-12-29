package com.example.engine

import com.example.data.BannerlordRpgCatalog
import com.example.data.WorldCatalog
import com.example.model.*
import kotlin.math.max
import kotlin.math.roundToInt

object BannerlordProgressionEngine {

    fun skillLevel(hero: HeroStats, skill: BannerSkill): Int =
        hero.skillLevels[skill.name] ?: 10

    fun focusLevel(hero: HeroStats, skill: BannerSkill): Int =
        hero.focusPoints[skill.name] ?: 0

    fun attributeValue(hero: HeroStats, attr: BannerAttribute): Int =
        hero.attributes[attr.name] ?: 2

    fun hasPerk(hero: HeroStats, perkId: String): Boolean =
        perkId in hero.unlockedPerkIds

    /**
     * Exact Bannerlord formula concept:
     * Learning Limit scales with Attribute (x15) and Focus Points (x30).
     */
    fun learningLimit(hero: HeroStats, skill: BannerSkill): Int {
        val attr = attributeValue(hero, skill.attribute)
        val focus = focusLevel(hero, skill)
        return (attr - 1) * 14 + focus * 34
    }

    /**
     * Bannerlord Learning Rate multiplier (green bar -> gold soft-cap taper).
     */
    fun learningRate(hero: HeroStats, skill: BannerSkill): Float {
        val attr = attributeValue(hero, skill.attribute)
        val focus = focusLevel(hero, skill)
        val level = skillLevel(hero, skill)
        val limit = learningLimit(hero, skill)
        val baseRate = (1.0f + attr * 0.45f + focus * 1.15f)
        return when {
            level < limit -> baseRate
            level < limit + 30 -> (baseRate * 0.35f).coerceAtLeast(0.25f)
            else -> 0.10f
        }
    }

    fun xpForNextSkillPoint(currentSkillLevel: Int): Int =
        25 + currentSkillLevel * 3

    fun xpForNextHeroLevel(level: Int): Int =
        95 + level * 70

    fun maxHeroHp(hero: HeroStats): Int {
        var hp = 105 + hero.level * 5 + (skillLevel(hero, BannerSkill.ATHLETICS) / 4)
        if (hasPerk(hero, "perk_1h_steel_core")) hp += 18
        if (hasPerk(hero, "perk_ath_sturdy")) hp += 25
        if (hasPerk(hero, "perk_ath_wellbuilt")) hp += 35
        return hp
    }

    /**
     * Resolves which party member governs a Clan Role (Quartermaster, Scout, Surgeon, Engineer)
     * and returns the governing skill rating (0..330 scaled to equivalent tier).
     */
    fun clanRoleBonusRating(state: CampaignState, role: ClanRole): Int {
        val assigned = state.clan.clanRoles[role.name] ?: "HERO"
        if (assigned == "HERO") {
            return skillLevel(state.hero, role.skill)
        }
        if (assigned == "SPOUSE" && state.clan.spouse != null) {
            val sp = state.clan.spouse
            val baseAttr = when (role.skill.attribute) {
                BannerAttribute.CUNNING -> sp.cunning
                BannerAttribute.INTELLIGENCE -> sp.intelligence
                BannerAttribute.SOCIAL -> sp.social
                else -> sp.endurance
            }
            return maxOf(skillLevel(state.hero, role.skill), 35 + baseAttr * 18)
        }
        val comp = WorldCatalog.findCommander(state, assigned)
        if (comp != null) {
            val bonusStat = when (role) {
                ClanRole.QUARTERMASTER -> comp.leadershipBonus * 14 + comp.tradeBonus * 10
                ClanRole.SCOUT -> comp.tacticsBonus * 16
                ClanRole.SURGEON -> comp.medicineBonus * 22
                ClanRole.ENGINEER -> comp.tacticsBonus * 12 + comp.leadershipBonus * 10
            }
            return maxOf(skillLevel(state.hero, role.skill) / 2, 35 + bonusStat)
        }
        return skillLevel(state.hero, role.skill)
    }

    fun grantSkillXp(
        state: CampaignState,
        skill: BannerSkill,
        rawXp: Int,
        alsoHeroXp: Int = rawXp / 2
    ): CampaignState {
        if (rawXp <= 0 && alsoHeroXp <= 0) return state
        val hero = state.hero
        val rate = learningRate(hero, skill)
        val effectiveSkillXp = (rawXp * rate).roundToInt().coerceAtLeast(if (rawXp > 0) 1 else 0)

        val nextSkillXp = hero.skillXp.toMutableMap()
        val nextSkillLevels = hero.skillLevels.toMutableMap()

        var curLevel = nextSkillLevels[skill.name] ?: 10
        var curPool = (nextSkillXp[skill.name] ?: 0) + effectiveSkillXp
        var heroLevelUpsFromSkill = 0

        while (curLevel < 330 && curPool >= xpForNextSkillPoint(curLevel)) {
            curPool -= xpForNextSkillPoint(curLevel)
            curLevel++
            heroLevelUpsFromSkill += 18 + (curLevel / 8)
        }
        nextSkillLevels[skill.name] = curLevel
        nextSkillXp[skill.name] = curPool

        var heroXp = hero.xp + alsoHeroXp + heroLevelUpsFromSkill
        var heroLevel = hero.level
        var attrPts = hero.attributePoints
        var focusPts = hero.focusPointsAvailable
        var legacySkillPts = hero.skillPoints

        while (heroXp >= xpForNextHeroLevel(heroLevel)) {
            heroXp -= xpForNextHeroLevel(heroLevel)
            heroLevel++
            focusPts++
            legacySkillPts++
            if (heroLevel % 3 == 0) {
                attrPts++
            }
        }

        val updatedPreSync = hero.copy(
            level = heroLevel,
            xp = heroXp,
            skillPoints = legacySkillPts,
            attributePoints = attrPts,
            focusPointsAvailable = focusPts,
            skillLevels = nextSkillLevels,
            skillXp = nextSkillXp
        )
        val synced = syncDerivedStats(updatedPreSync)
        return state.copy(hero = synced)
    }

    fun investAttribute(state: CampaignState, attribute: BannerAttribute): CampaignState {
        val h = state.hero
        val cur = attributeValue(h, attribute)
        if (h.attributePoints <= 0 || cur >= 10) return state
        val nextAttrs = h.attributes.toMutableMap().apply { put(attribute.name, cur + 1) }
        val nextHero = syncDerivedStats(h.copy(attributes = nextAttrs, attributePoints = h.attributePoints - 1))
        return state.copy(hero = nextHero)
    }

    fun investFocus(state: CampaignState, skill: BannerSkill): CampaignState {
        val h = state.hero
        val cur = focusLevel(h, skill)
        if (h.focusPointsAvailable <= 0 || cur >= 5) return state
        val nextFocus = h.focusPoints.toMutableMap().apply { put(skill.name, cur + 1) }
        val nextHero = syncDerivedStats(h.copy(focusPoints = nextFocus, focusPointsAvailable = h.focusPointsAvailable - 1))
        return state.copy(hero = nextHero)
    }

    fun unlockPerk(state: CampaignState, perkId: String): Pair<CampaignState, String?> {
        val h = state.hero
        val perk = BannerlordRpgCatalog.perks.firstOrNull { it.id == perkId }
            ?: return state to "Perk not found."
        if (perkId in h.unlockedPerkIds) return state to "Perk already unlocked."
        val curSkill = skillLevel(h, perk.skill)
        if (curSkill < perk.requiredLevel) {
            return state to "Requires ${perk.skill.title} Level ${perk.requiredLevel} (Currently $curSkill)."
        }
        // Only one perk per (skill, requiredLevel) tier
        val conflicting = BannerlordRpgCatalog.perks
            .filter { it.skill == perk.skill && it.requiredLevel == perk.requiredLevel }
            .map { it.id }
            .toSet()
        val cleaned = h.unlockedPerkIds.filterNot { it in conflicting } + perkId
        val nextHero = syncDerivedStats(h.copy(unlockedPerkIds = cleaned))
        return state.copy(hero = nextHero) to "Unlocked Perk: ${perk.name} (${perk.effectSummary})"
    }

    fun assignClanRole(state: CampaignState, role: ClanRole, memberId: String): CampaignState {
        val nextRoles = state.clan.clanRoles.toMutableMap()
        nextRoles[role.name] = memberId
        return state.copy(clan = state.clan.copy(clanRoles = nextRoles))
    }

    fun syncDerivedStats(h: HeroStats): HeroStats {
        val hp = maxHeroHp(h)
        return h.copy(
            leadership = max(1, skillLevel(h, BannerSkill.LEADERSHIP) / 14),
            tactics = max(1, skillLevel(h, BannerSkill.TACTICS) / 14),
            steward = max(1, skillLevel(h, BannerSkill.STEWARD) / 14),
            trade = max(1, skillLevel(h, BannerSkill.TRADE) / 14),
            medicine = max(1, skillLevel(h, BannerSkill.MEDICINE) / 14),
            charisma = max(1, attributeValue(h, BannerAttribute.SOCIAL) + skillLevel(h, BannerSkill.CHARM) / 25),
            prowess = max(
                1,
                attributeValue(h, BannerAttribute.VIGOR) +
                    maxOf(
                        skillLevel(h, BannerSkill.ONE_HANDED),
                        skillLevel(h, BannerSkill.TWO_HANDED),
                        skillLevel(h, BannerSkill.BOW)
                    ) / 22
            ),
            maxHp = hp,
            currentHp = h.currentHp.coerceAtMost(hp)
        )
    }
}
