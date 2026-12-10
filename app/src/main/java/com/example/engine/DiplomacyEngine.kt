package com.example.engine

import com.example.model.*
import kotlin.math.roundToInt
import kotlin.random.Random

object DiplomacyEngine {

    fun getTreaty(state: CampaignState, facA: String, facB: String): DiplomaticTreaty? =
        state.treaties.firstOrNull { it.involves(facA, facB) }

    fun getStance(state: CampaignState, facA: String?, facB: String?): DiplomaticStance {
        if (facA == null || facB == null || facA == facB) return DiplomaticStance.NEUTRAL
        val t = getTreaty(state, facA, facB)
        if (t != null) return t.stance
        val fA = state.factions.firstOrNull { it.id == facA }
        return if (fA?.warsWith?.contains(facB) == true) DiplomaticStance.WAR else DiplomaticStance.NEUTRAL
    }

    fun fameMultiplier(fame: Int): Int =
        CampaignEngine.fameTierInfo(fame).persuasionBonusPct

    fun persuasionChancePercent(hero: HeroStats, relation: Int, difficulty: Int): Int {
        val base = 42 + hero.charisma * 7 + fameMultiplier(hero.fame) + (relation / 3)
        return (base - difficulty).coerceIn(10, 96)
    }

    fun calculatePeaceTribute(state: CampaignState, myFacId: String, targetFacId: String): Int {
        val treaty = getTreaty(state, myFacId, targetFacId)
        val warScore = when {
            treaty == null -> 0
            treaty.factionA == myFacId -> treaty.warScoreAtoB
            else -> -treaty.warScoreAtoB
        }
        val chaReduction = state.hero.charisma * 18
        val raw = (180 - warScore * 5 - chaReduction).coerceIn(-450, 520)
        return raw
    }

    data class DiplomacyOutcome(
        val state: CampaignState,
        val message: String,
        val success: Boolean
    )

    fun sendGift(state: CampaignState, targetFactionId: String, goldAmount: Int): DiplomacyOutcome {
        if (state.playerGold < goldAmount) {
            return DiplomacyOutcome(state, "Not enough Denars for an envoy gift.", false)
        }
        val target = state.factions.firstOrNull { it.id == targetFactionId }
            ?: return DiplomacyOutcome(state, "Faction not found.", false)
        val curRel = state.clan.relationWithFactions[targetFactionId] ?: 0
        val gain = (goldAmount / 60) + state.hero.charisma + (fameMultiplier(state.hero.fame) / 4)
        val nextRel = (curRel + gain).coerceIn(-100, 100)
        val nextMap = state.clan.relationWithFactions.toMutableMap().apply { put(targetFactionId, nextRel) }
        val nextHero = state.hero.copy(
            fame = state.hero.fame + 3,
            xp = state.hero.xp + 18
        )
        val log = CampaignLogEntry(state.day, "${state.hero.name} sent a ${goldAmount}g diplomatic gift to ${target.name} (+$gain Rel).", LogCategory.POLITICS)
        return DiplomacyOutcome(
            state.copy(
                playerGold = state.playerGold - goldAmount,
                hero = nextHero,
                clan = state.clan.copy(relationWithFactions = nextMap, renown = state.clan.renown + 3),
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            "${target.name} relation improved by +$gain (now $nextRel).",
            true
        )
    }

    fun declareWar(state: CampaignState, targetFactionId: String): DiplomacyOutcome {
        val myFacId = state.clan.allegianceFactionId
            ?: return DiplomacyOutcome(state, "Found or rule a Kingdom to declare war formally.", false)
        if (state.clan.allegianceType != AllegianceType.RULER && state.clan.influence < 25) {
            return DiplomacyOutcome(state, "Need 25 Influence to sway the Royal Council to War.", false)
        }
        val target = state.factions.firstOrNull { it.id == targetFactionId }
            ?: return DiplomacyOutcome(state, "Target kingdom missing.", false)
        val existing = getTreaty(state, myFacId, targetFactionId)
        val trucePenalty = if (existing != null && existing.truceUntilDay > state.day) -20 else -10

        val updatedFactions = state.factions.map { f ->
            when (f.id) {
                myFacId -> f.copy(warsWith = (f.warsWith + targetFactionId).distinct())
                targetFactionId -> f.copy(warsWith = (f.warsWith + myFacId).distinct())
                else -> f
            }
        }
        val nextTreaties = state.treaties.filterNot { it.involves(myFacId, targetFactionId) } +
            DiplomaticTreaty(myFacId, targetFactionId, DiplomaticStance.WAR, warScoreAtoB = 0, signedDay = state.day)

        val relMap = state.clan.relationWithFactions.toMutableMap()
        relMap[targetFactionId] = ((relMap[targetFactionId] ?: 0) + trucePenalty).coerceIn(-100, 100)

        val infCost = if (state.clan.allegianceType == AllegianceType.RULER) 10 else 25
        val log = CampaignLogEntry(state.day, "War horns! ${target.name} and your realm are now AT WAR!", LogCategory.WAR)

        return DiplomacyOutcome(
            state.copy(
                factions = updatedFactions,
                treaties = nextTreaties,
                clan = state.clan.copy(
                    influence = (state.clan.influence - infCost).coerceAtLeast(0),
                    relationWithFactions = relMap
                ),
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            "War declared against ${target.name}!",
            true
        )
    }

    fun proposePeace(state: CampaignState, targetFactionId: String): DiplomacyOutcome {
        val myFacId = state.clan.allegianceFactionId
            ?: return DiplomacyOutcome(state, "You must lead a Kingdom to sign state peace.", false)
        val target = state.factions.firstOrNull { it.id == targetFactionId }
            ?: return DiplomacyOutcome(state, "Target kingdom missing.", false)
        if (state.clan.influence < 15) {
            return DiplomacyOutcome(state, "Need 15 Influence to dispatch a peace envoy.", false)
        }

        val tribute = calculatePeaceTribute(state, myFacId, targetFactionId)
        val upfrontCost = if (tribute > 0) tribute * 3 else 0
        if (state.playerGold < upfrontCost) {
            return DiplomacyOutcome(state, "Peace indemnity requires ${upfrontCost}g upfront.", false)
        }

        val rel = state.clan.relationWithFactions[targetFactionId] ?: 0
        val chance = persuasionChancePercent(state.hero, rel, difficulty = if (tribute > 0) 5 else 22)
        val rolled = Random.nextInt(100) < chance || tribute >= 200
        if (!rolled) {
            return DiplomacyOutcome(
                state.copy(clan = state.clan.copy(influence = state.clan.influence - 10)),
                "${target.rulerName} rejected peace (${chance}% chance). Raise Charisma or win more battles!",
                false
            )
        }

        val updatedFactions = state.factions.map { f ->
            when (f.id) {
                myFacId -> f.copy(warsWith = f.warsWith - targetFactionId)
                targetFactionId -> f.copy(warsWith = f.warsWith - myFacId)
                else -> f
            }
        }
        val nextTreaties = state.treaties.filterNot { it.involves(myFacId, targetFactionId) } +
            DiplomaticTreaty(
                factionA = myFacId,
                factionB = targetFactionId,
                stance = DiplomaticStance.NON_AGGRESSION,
                tributePerDay = tribute,
                signedDay = state.day,
                truceUntilDay = state.day + 14
            )
        val logText = if (tribute > 0) {
            "Peace signed with ${target.name} (You pay ${tribute}g/day tribute for 14 days)."
        } else if (tribute < 0) {
            "Glorious Peace! ${target.name} pays ${-tribute}g/day tribute to your realm!"
        } else {
            "White Peace & 14-day Truce signed with ${target.name}."
        }
        return DiplomacyOutcome(
            state.copy(
                playerGold = state.playerGold - upfrontCost,
                factions = updatedFactions,
                treaties = nextTreaties,
                hero = state.hero.copy(fame = state.hero.fame + 8, xp = state.hero.xp + 25),
                clan = state.clan.copy(influence = state.clan.influence - 15),
                chronicle = (listOf(CampaignLogEntry(state.day, logText, LogCategory.POLITICS)) + state.chronicle).take(40)
            ),
            logText,
            true
        )
    }

    fun proposeTreaty(state: CampaignState, targetFactionId: String, stance: DiplomaticStance): DiplomacyOutcome {
        val myFacId = state.clan.allegianceFactionId
            ?: return DiplomacyOutcome(state, "Proclaim your own Kingdom first to sign treaties.", false)
        val target = state.factions.firstOrNull { it.id == targetFactionId }
            ?: return DiplomacyOutcome(state, "Target kingdom missing.", false)
        if (getStance(state, myFacId, targetFactionId) == DiplomaticStance.WAR) {
            return DiplomacyOutcome(state, "Make Peace before negotiating a pact!", false)
        }
        val infCost = when (stance) {
            DiplomaticStance.TRADE_PACT -> 15
            DiplomaticStance.NON_AGGRESSION -> 20
            DiplomaticStance.ALLIANCE -> 35
            else -> 15
        }
        if (state.clan.influence < infCost) {
            return DiplomacyOutcome(state, "Need $infCost Influence for ${stance.label}.", false)
        }
        val rel = state.clan.relationWithFactions[targetFactionId] ?: 0
        val difficulty = when (stance) {
            DiplomaticStance.TRADE_PACT -> 10
            DiplomaticStance.NON_AGGRESSION -> 18
            DiplomaticStance.ALLIANCE -> 34
            else -> 15
        }
        val chance = persuasionChancePercent(state.hero, rel, difficulty)
        if (Random.nextInt(100) >= chance) {
            return DiplomacyOutcome(
                state.copy(clan = state.clan.copy(influence = state.clan.influence - 8)),
                "${target.rulerName} declined ${stance.label} (${chance}% chance). Send gifts or boost Charisma!",
                false
            )
        }

        val nextTreaties = state.treaties.filterNot { it.involves(myFacId, targetFactionId) } +
            DiplomaticTreaty(myFacId, targetFactionId, stance, signedDay = state.day, truceUntilDay = state.day + 20)
        val relMap = state.clan.relationWithFactions.toMutableMap()
        relMap[targetFactionId] = (rel + 12).coerceIn(-100, 100)

        val msg = "${stance.label} ratified with ${target.name}!"
        return DiplomacyOutcome(
            state.copy(
                treaties = nextTreaties,
                hero = state.hero.copy(fame = state.hero.fame + 10, xp = state.hero.xp + 30),
                clan = state.clan.copy(
                    influence = state.clan.influence - infCost,
                    relationWithFactions = relMap,
                    renown = state.clan.renown + 8
                ),
                chronicle = (listOf(CampaignLogEntry(state.day, msg, LogCategory.POLITICS)) + state.chronicle).take(40)
            ),
            msg,
            true
        )
    }

    fun recruitRivalNoble(state: CampaignState, sourceFactionId: String): DiplomacyOutcome {
        val myFacId = state.clan.allegianceFactionId
        if (state.clan.allegianceType != AllegianceType.RULER || myFacId == null) {
            return DiplomacyOutcome(state, "Only a Sovereign Ruler can persuade rival warchiefs to defect.", false)
        }
        if (state.clan.influence < 30 || state.playerGold < 2500) {
            return DiplomacyOutcome(state, "Requires 30 Influence and 2,500 Denars to sway a noble clan.", false)
        }
        val rivalWarchief = state.worldParties.firstOrNull {
            it.type == WorldPartyType.LORD && it.factionId == sourceFactionId && it.defeatedUntilDay <= state.day
        } ?: return DiplomacyOutcome(state, "No active rival noble warchief available to defect right now.", false)

        val rel = state.clan.relationWithFactions[sourceFactionId] ?: 0
        val chance = persuasionChancePercent(state.hero, rel, difficulty = 28)
        if (Random.nextInt(100) >= chance) {
            return DiplomacyOutcome(
                state.copy(clan = state.clan.copy(influence = state.clan.influence - 12)),
                "Persuasion failed (${chance}% chance). Raise Charisma & Fame first!",
                false
            )
        }

        val nextParties = state.worldParties.map { p ->
            if (p.id == rivalWarchief.id) p.copy(factionId = myFacId, name = "Warchief ${rivalWarchief.name.take(12)} (Allied)") else p
        }
        val nextFactions = state.factions.map { f ->
            when (f.id) {
                myFacId -> f.copy(nobleClansCount = f.nobleClansCount + 1)
                sourceFactionId -> f.copy(nobleClansCount = (f.nobleClansCount - 1).coerceAtLeast(1))
                else -> f
            }
        }
        val msg = "${rivalWarchief.name} defected to your banner!"
        return DiplomacyOutcome(
            state.copy(
                playerGold = state.playerGold - 2500,
                worldParties = nextParties,
                factions = nextFactions,
                hero = state.hero.copy(fame = state.hero.fame + 18, xp = state.hero.xp + 45),
                clan = state.clan.copy(influence = state.clan.influence - 30, renown = state.clan.renown + 15),
                chronicle = (listOf(CampaignLogEntry(state.day, msg, LogCategory.POLITICS)) + state.chronicle).take(40)
            ),
            msg,
            true
        )
    }

    fun toggleKingdomPolicy(state: CampaignState, policy: KingdomPolicy): DiplomacyOutcome {
        val myFacId = state.clan.allegianceFactionId
            ?: return DiplomacyOutcome(state, "Must belong to a Kingdom to vote on Realm Laws.", false)
        if (state.clan.influence < policy.influenceCost) {
            return DiplomacyOutcome(state, "Need ${policy.influenceCost} Influence to enact/repeal ${policy.title}.", false)
        }
        val myFac = state.factions.firstOrNull { it.id == myFacId }
            ?: return DiplomacyOutcome(state, "Kingdom not found.", false)
        val active = policy in myFac.activePolicies
        val nextPolicies = if (active) myFac.activePolicies - policy else myFac.activePolicies + policy
        val nextFactions = state.factions.map {
            if (it.id == myFacId) it.copy(activePolicies = nextPolicies) else it
        }
        val actionWord = if (active) "Repealed" else "Enacted"
        val msg = "$actionWord Realm Law: ${policy.title}."
        return DiplomacyOutcome(
            state.copy(
                factions = nextFactions,
                clan = state.clan.copy(influence = state.clan.influence - policy.influenceCost),
                chronicle = (listOf(CampaignLogEntry(state.day, msg, LogCategory.POLITICS)) + state.chronicle).take(40)
            ),
            msg,
            true
        )
    }

    fun assembleRoyalArmy(state: CampaignState): DiplomacyOutcome {
        val myFacId = state.clan.allegianceFactionId
            ?: return DiplomacyOutcome(state, "Join or found a Kingdom to summon allied warchiefs.", false)
        if (state.clan.influence < 30) {
            return DiplomacyOutcome(state, "Need 30 Influence to summon a Royal Army.", false)
        }
        var summonedCount = 0
        val updatedParties = state.worldParties.map { p ->
            if (p.type == WorldPartyType.LORD && p.factionId == myFacId && p.defeatedUntilDay <= state.day) {
                summonedCount++
                p.copy(targetX = state.playerX, targetY = state.playerY, aiState = PartyAiState.ENGAGE)
            } else p
        }
        val bonusTroops = if (summonedCount == 0) 6 else 0
        val nextTroops = if (bonusTroops > 0) {
            val starter = com.example.data.WorldCatalog.starterRecruitFor(state.hero.culture)
            val map = state.playerTroops.associateBy { it.troopId }.toMutableMap()
            val ex = map[starter]
            map[starter] = if (ex != null) ex.copy(healthyCount = ex.healthyCount + bonusTroops) else PartyTroopStack(starter, bonusTroops)
            map.values.toList()
        } else state.playerTroops

        val msg = if (summonedCount > 0) {
            "Summoned $summonedCount allied warchief hosts to rally to your position!"
        } else {
            "Royal Call to Arms! +6 retainers rallied to your banner."
        }
        return DiplomacyOutcome(
            state.copy(
                worldParties = updatedParties,
                playerTroops = nextTroops,
                clan = state.clan.copy(influence = state.clan.influence - 30),
                chronicle = (listOf(CampaignLogEntry(state.day, msg, LogCategory.WAR)) + state.chronicle).take(40)
            ),
            msg,
            true
        )
    }

    fun recordBattleWarScore(state: CampaignState, enemyFactionId: String?, won: Boolean): CampaignState {
        val myFacId = state.clan.allegianceFactionId ?: return state
        if (enemyFactionId == null || enemyFactionId == myFacId) return state
        val delta = if (won) 12 else -12
        val updated = state.treaties.map { t ->
            if (t.involves(myFacId, enemyFactionId) && t.stance == DiplomaticStance.WAR) {
                val signedDelta = if (t.factionA == myFacId) delta else -delta
                t.copy(warScoreAtoB = (t.warScoreAtoB + signedDelta).coerceIn(-100, 100))
            } else t
        }
        return state.copy(treaties = updated)
    }

    fun dailyDiplomacyTick(state: CampaignState): CampaignState {
        val myFacId = state.clan.allegianceFactionId
        var gold = state.playerGold
        var influence = state.clan.influence
        var fame = state.hero.fame
        val logs = state.chronicle.toMutableList()

        // Sacred Majesty policy bonus
        val myFac = state.factions.firstOrNull { it.id == myFacId }
        if (myFac != null && KingdomPolicy.SACRED_MAJESTY in myFac.activePolicies) {
            influence += 3
            fame += 1
        }

        // Tribute payments involving player kingdom
        if (myFacId != null) {
            state.treaties.forEach { t ->
                if (t.tributePerDay != 0 && (t.factionA == myFacId || t.factionB == myFacId)) {
                    val net = if (t.factionA == myFacId) -t.tributePerDay else t.tributePerDay
                    gold = (gold + net).coerceAtLeast(0)
                }
            }
        }

        // Active Bannerlord diplomacy evolution every 6 days
        val nextFactions = state.factions.map { f ->
            if (f.warsWith.isEmpty() && f.warExhaustion > 0) {
                f.copy(warExhaustion = (f.warExhaustion - 2).coerceAtLeast(0))
            } else f
        }.toMutableList()
        val nextTreaties = state.treaties.toMutableList()

        if (state.day % 6 == 0 && nextFactions.size >= 2) {
            val fA = nextFactions.random()
            val fB = nextFactions.filter { it.id != fA.id }.random()
            if (fA.id != myFacId && fB.id != myFacId) {
                val stance = getStance(state, fA.id, fB.id)
                if (stance == DiplomaticStance.WAR && (fA.warExhaustion >= 40 || Random.nextFloat() < 0.35f)) {
                    val idxA = nextFactions.indexOfFirst { it.id == fA.id }
                    val idxB = nextFactions.indexOfFirst { it.id == fB.id }
                    nextFactions[idxA] = fA.copy(warsWith = fA.warsWith - fB.id, warExhaustion = (fA.warExhaustion - 25).coerceAtLeast(0))
                    nextFactions[idxB] = fB.copy(warsWith = fB.warsWith - fA.id, warExhaustion = (fB.warExhaustion - 25).coerceAtLeast(0))
                    nextTreaties.removeAll { it.involves(fA.id, fB.id) }
                    nextTreaties.add(DiplomaticTreaty(fA.id, fB.id, DiplomaticStance.NON_AGGRESSION, signedDay = state.day, truceUntilDay = state.day + 10))
                    logs.add(0, CampaignLogEntry(state.day, "${fA.name} and ${fB.name} signed a Peace Treaty.", LogCategory.POLITICS))
                } else if (stance != DiplomaticStance.WAR && fA.warsWith.size < 2 && Random.nextFloat() < 0.55f) {
                    val idxA = nextFactions.indexOfFirst { it.id == fA.id }
                    val idxB = nextFactions.indexOfFirst { it.id == fB.id }
                    nextFactions[idxA] = fA.copy(warsWith = (fA.warsWith + fB.id).distinct())
                    nextFactions[idxB] = fB.copy(warsWith = (fB.warsWith + fA.id).distinct())
                    nextTreaties.removeAll { it.involves(fA.id, fB.id) }
                    nextTreaties.add(DiplomaticTreaty(fA.id, fB.id, DiplomaticStance.WAR, signedDay = state.day))
                    logs.add(0, CampaignLogEntry(state.day, "${fA.name} declared WAR upon ${fB.name}!", LogCategory.WAR))
                } else if (stance == DiplomaticStance.NON_AGGRESSION && Random.nextFloat() < 0.35f) {
                    nextTreaties.removeAll { it.involves(fA.id, fB.id) }
                    nextTreaties.add(DiplomaticTreaty(fA.id, fB.id, DiplomaticStance.TRADE_PACT, signedDay = state.day))
                    logs.add(0, CampaignLogEntry(state.day, "${fA.name} & ${fB.name} ratified a Trade Pact.", LogCategory.TRADE))
                }
            }
        }

        return state.copy(
            playerGold = gold,
            hero = state.hero.copy(fame = fame),
            clan = state.clan.copy(influence = influence),
            factions = nextFactions,
            treaties = nextTreaties,
            chronicle = logs.take(40)
        )
    }
}
