package com.example.engine

import com.example.data.CalradiaNavGraph
import com.example.data.WorldCatalog
import com.example.model.*
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

enum class DiplomaticPactRequest(
    val label: String,
    val shortDescription: String
) {
    NONE("Pure barter", "Exchange Denars, tributes, or settlements without changing formal pacts."),
    PEACE("Sign peace treaty", "End hostilities and establish a 14-day truce."),
    NON_AGGRESSION("Non-aggression pact", "Pledge mutual non-aggression and raise realm trust."),
    TRADE_PACT("Trade agreement", "Open trade routes, boost caravan profits, and improve relations."),
    ALLIANCE("Military alliance", "Swear mutual defense and coordinate campaigns against foes."),
    COALITION("Grand coalition", "Unite realms in a supreme coalition against common enemies."),
    VASSALIZE("Subjugate as vassal", "Target kneels as your Vassal State, paying daily tribute and joining your wars."),
    ANNEX_REALM("Confederate & annex", "Absorb the entire realm—every fief, village, and chief—into your kingdom's banner."),
    THREATEN_FIEF("Ultimatum: cede fief", "Coerce target into ceding demanded fiefs through dread, or start immediate war."),
    THREATEN_VASSAL("Ultimatum: kneel or burn", "Force target to kneel as a vassal under threat of ruinous war."),
    INCITE_WAR("Proxy: incite war", "Persuade target realm to declare war against a third kingdom."),
    BROKER_PEACE("Proxy: broker peace", "Mediate peace between target realm and a third kingdom.")
}

data class NegotiationDeal(
    val pactRequest: DiplomaticPactRequest = DiplomaticPactRequest.NONE,
    val thirdPartyFactionId: String? = null,
    val offeredGold: Int = 0,
    val demandedGold: Int = 0,
    val offeredGoldPerDay: Int = 0,
    val demandedGoldPerDay: Int = 0,
    val offeredFoodPerDay: Int = 0,
    val demandedFoodPerDay: Int = 0,
    val offeredSettlementIds: List<String> = emptyList(),
    val demandedSettlementIds: List<String> = emptyList(),
    val influenceToSpend: Int = 0,
    val offeredHostages: Int = 0,
    val demandedHostages: Int = 0,
    val includeMarriagePact: Boolean = false,
    val offeredPrisonerCount: Int = 0
)

data class DealEvaluation(
    val netScore: Int,
    val threshold: Int = 0,
    val accepted: Boolean,
    val reasons: List<Pair<String, Int>>,
    val credibilityImpact: Int,
    val summary: String,
    val acceptanceChancePercent: Int = 50
)

data class DiplomatCandidate(
    val id: String,
    val name: String,
    val title: String,
    val culture: CultureId,
    val skill: Int,
    val hireCost: Int,
    val specialty: String,
    val bio: String
)

data class DiplomatRecommendation(
    val targetFactionId: String,
    val targetFactionName: String,
    val colorHex: Long,
    val headline: String,
    val rationale: String,
    val recommendedAction: String,
    val deal: NegotiationDeal?,
    val isWarDeclaration: Boolean = false,
    val acceptanceChancePct: Int = 50
)

enum class SovereignPolicyIntent(val label: String, val summary: String) {
    URGE_WAR("Counsel War", "Press your Sovereign to declare war on a rival kingdom."),
    URGE_PEACE("Counsel Peace", "Persuade your Sovereign to end an ongoing war."),
    URGE_PACT("Counsel Pact & Alliance", "Urge your Sovereign to sign a Trade Pact or Alliance.")
}

data class SovereignPersuasionReport(
    val chancePct: Int,
    val influenceCost: Int,
    val goldGiftSuggested: Int,
    val factors: List<Pair<String, Int>>,
    val blocker: String?,
    val summary: String
)

data class QuickDealOpportunity(
    val targetFactionId: String,
    val targetFactionName: String,
    val colorHex: Long,
    val title: String,
    val subtitle: String,
    val suggestedDeal: NegotiationDeal,
    val evaluation: DealEvaluation
)

object DiplomacyEngine {

    fun getTreaty(state: CampaignState, facA: String, facB: String): DiplomaticTreaty? =
        state.treaties.firstOrNull { it.involves(facA, facB) }

    fun getStance(state: CampaignState, facA: String?, facB: String?): DiplomaticStance {
        if (facA == null || facB == null || facA == facB) return DiplomaticStance.NEUTRAL
        val fA = state.factions.firstOrNull { it.id == facA }
        val fB = state.factions.firstOrNull { it.id == facB }
        if (fA?.vassalOfFactionId == facB || fB?.vassalOfFactionId == facA) return DiplomaticStance.VASSAL
        val t = getTreaty(state, facA, facB)
        if (t != null) return t.stance
        return if (fA?.warsWith?.contains(facB) == true) DiplomaticStance.WAR else DiplomaticStance.NEUTRAL
    }

    fun fameMultiplier(fame: Int): Int =
        CampaignEngine.fameTierInfo(fame).persuasionBonusPct

    fun persuasionChancePercent(hero: HeroStats, relation: Int, difficulty: Int): Int {
        val charmBonus = BannerlordProgressionEngine.skillLevel(hero, BannerSkill.CHARM) / 5
        val base = 42 + hero.charisma * 7 + charmBonus + fameMultiplier(hero.fame) + (relation / 3)
        return (base - difficulty).coerceIn(10, 96)
    }

    fun credibilityTitle(score: Int): String = when {
        score >= 90 -> "Pillar of Honor"
        score >= 70 -> "Trustworthy Sovereign"
        score >= 45 -> "Pragmatic Diplomat"
        score >= 25 -> "Dubious Schemer"
        else -> "Notorious Oathbreaker"
    }

    fun realmTotalPower(state: CampaignState, factionId: String): Int {
        val vassalIds = state.factions.filter { it.vassalOfFactionId == factionId }.map { it.id }.toSet()
        val groupIds = vassalIds + factionId
        var power = 0

        for (wp in state.worldParties) {
            if (wp.defeatedUntilDay <= state.day && wp.factionId in groupIds) {
                power += CampaignEngine.calculatePartyPower(wp.troops)
            }
        }
        for (s in state.settlements) {
            if (s.factionId in groupIds || (factionId == state.clan.allegianceFactionId && s.ownedByPlayer)) {
                power += CampaignEngine.calculatePartyPower(s.garrison)
                power += s.militia * 5
                power += when (s.type) {
                    SettlementType.TOWN -> 180
                    SettlementType.CASTLE -> 105
                    SettlementType.VILLAGE -> 22
                }
            }
        }
        if (factionId == state.clan.allegianceFactionId) {
            power += CampaignEngine.calculatePartyPower(state.playerTroops)
            power += CampaignEngine.calculateHeroPower(state.hero, state.forgedWeapons)
            power += (state.hero.fame / 4)
        }
        return power.coerceAtLeast(50)
    }

    fun settlementDiplomaticValue(state: CampaignState, s: Settlement): Int {
        val base = when (s.type) {
            SettlementType.TOWN -> 46 + (s.prosperity / 170)
            SettlementType.CASTLE -> 26 + (s.prosperity / 250)
            SettlementType.VILLAGE -> 12
        }
        val garrisonBonus = CampaignEngine.calculatePartyPower(s.garrison) / 65
        val wallBonus = s.wallLevel * 3
        val boundBonus = if (s.type != SettlementType.VILLAGE) {
            state.settlements.count { it.type == SettlementType.VILLAGE && it.boundTownId == s.id } * 5
        } else 0
        return (base + garrisonBonus + wallBonus + boundBonus).coerceIn(10, 120)
    }

    fun calculatePeaceTribute(state: CampaignState, myFacId: String, targetFacId: String): Int {
        val treaty = getTreaty(state, myFacId, targetFacId)
        val warScore = when {
            treaty == null -> 0
            treaty.factionA == myFacId -> treaty.warScoreAtoB
            else -> -treaty.warScoreAtoB
        }
        val chaReduction = state.hero.charisma * 18
        return (180 - warScore * 5 - chaReduction).coerceIn(-450, 520)
    }

    data class DiplomacyOutcome(
        val state: CampaignState,
        val message: String,
        val success: Boolean
    )

    fun evaluateNegotiationDeal(
        state: CampaignState,
        targetFactionId: String,
        deal: NegotiationDeal
    ): DealEvaluation {
        val myFacId = state.clan.allegianceFactionId
        val target = state.factions.firstOrNull { it.id == targetFactionId }
            ?: return DealEvaluation(
                netScore = -100,
                accepted = false,
                reasons = listOf("Target realm missing" to -100),
                credibilityImpact = 0,
                summary = "Target faction not found."
            )
        if (myFacId == null) {
            return DealEvaluation(
                netScore = -100,
                accepted = false,
                reasons = listOf("Must lead or serve a Kingdom" to -100),
                credibilityImpact = 0,
                summary = "Found your Kingdom or swear fealty first to sign royal treaties."
            )
        }
        if (myFacId == targetFactionId) {
            return DealEvaluation(
                netScore = -100,
                accepted = false,
                reasons = listOf("Cannot negotiate with self" to -100),
                credibilityImpact = 0,
                summary = "Cannot negotiate with your own realm."
            )
        }

        val reasons = mutableListOf<Pair<String, Int>>()
        var score = 0
        var credImpact = 0

        if (deal.offeredGold > state.playerGold) {
            reasons += "Insufficient player treasury" to -150
            score -= 150
        }
        if (deal.influenceToSpend > state.clan.influence) {
            reasons += "Insufficient Influence" to -120
            score -= 120
        }
        if (deal.demandedGold > target.treasury + 600) {
            reasons += "Exceeds ${target.name} treasury" to -85
            score -= 85
        }

        val curStance = getStance(state, myFacId, targetFactionId)
        val isAtWar = curStance == DiplomaticStance.WAR || targetFactionId in (state.factions.firstOrNull { it.id == myFacId }?.warsWith ?: emptyList())
        val isRuler = state.clan.allegianceType == AllegianceType.RULER
        val rel = state.clan.relationWithFactions[targetFactionId] ?: 0
        val trust = target.trustWithPlayer
        val cred = state.clan.diplomaticCredibility

        val myPower = realmTotalPower(state, myFacId).toFloat()
        val targetPower = realmTotalPower(state, targetFactionId).toFloat().coerceAtLeast(60f)
        val powerRatio = myPower / targetPower
        val targetMajorFiefs = state.settlements.count { it.factionId == targetFactionId && it.type != SettlementType.VILLAGE }

        val treaty = getTreaty(state, myFacId, targetFactionId)
        val playerWarScore = when {
            treaty == null -> 0
            treaty.factionA == myFacId -> treaty.warScoreAtoB
            else -> -treaty.warScoreAtoB
        }

        // Sovereign checks for deep Three-Kingdoms pacts
        val sovereignOnly = deal.pactRequest in setOf(
            DiplomaticPactRequest.ALLIANCE,
            DiplomaticPactRequest.COALITION,
            DiplomaticPactRequest.VASSALIZE,
            DiplomaticPactRequest.ANNEX_REALM,
            DiplomaticPactRequest.THREATEN_FIEF,
            DiplomaticPactRequest.THREATEN_VASSAL
        )
        if (sovereignOnly && !isRuler) {
            reasons += "Requires Sovereign Throne" to -120
            score -= 120
        }

        // Pact base appetite
        when (deal.pactRequest) {
            DiplomaticPactRequest.NONE -> Unit
            DiplomaticPactRequest.PEACE -> {
                if (!isAtWar) {
                    reasons += "Not currently at war" to -40
                    score -= 40
                } else {
                    val base = -14 + (playerWarScore / 2) + (target.warExhaustion / 2) + target.warsWith.size * 6
                    reasons += "War exhaustion & warscore" to base
                    score += base
                    credImpact += 3
                }
            }
            DiplomaticPactRequest.NON_AGGRESSION -> {
                if (isAtWar) {
                    reasons += "At active war (make Peace instead)" to -60
                    score -= 60
                } else {
                    val base = -6 + (rel / 4)
                    reasons += "Desire for border stability" to base
                    score += base
                    credImpact += 2
                }
            }
            DiplomaticPactRequest.TRADE_PACT -> {
                if (isAtWar) {
                    reasons += "Blocked by active war" to -65
                    score -= 65
                } else {
                    val base = -10 + (rel / 4)
                    reasons += "Trade profit interest" to base
                    score += base
                    credImpact += 2
                }
            }
            DiplomaticPactRequest.ALLIANCE, DiplomaticPactRequest.COALITION -> {
                if (isAtWar) {
                    reasons += "Cannot ally while at war" to -80
                    score -= 80
                } else {
                    val myFac = state.factions.firstOrNull { it.id == myFacId }
                    val commonEnemies = myFac?.warsWith?.count { it in target.warsWith } ?: 0
                    val base = (if (deal.pactRequest == DiplomaticPactRequest.COALITION) -20 else -24) +
                        (rel / 3) + commonEnemies * 14
                    reasons += "Shared strategic threats & ties" to base
                    score += base
                    credImpact += 4
                }
            }
            DiplomaticPactRequest.VASSALIZE -> {
                if (target.vassalOfFactionId == myFacId) {
                    reasons += "Already your vassal" to -100
                    score -= 100
                } else {
                    val powerAppetite = ((powerRatio - 1.25f) * 26f).roundToInt().coerceIn(-35, 72)
                    val fiefUrgency = when {
                        targetMajorFiefs <= 1 -> 24
                        targetMajorFiefs <= 2 -> 14
                        targetMajorFiefs <= 4 -> 2
                        else -> -(targetMajorFiefs - 4) * 5
                    }
                    val base = -48 + powerAppetite + fiefUrgency + (target.warExhaustion / 3) + (rel / 3)
                    reasons += "Vassalage & power balance" to base
                    score += base
                    credImpact += 3
                }
            }
            DiplomaticPactRequest.ANNEX_REALM -> {
                val vassalBonus = if (target.vassalOfFactionId == myFacId) 46 else 0
                val powerDom = ((powerRatio - 1.45f) * 30f).roundToInt().coerceIn(-40, 82)
                val sizeModifier = when {
                    targetMajorFiefs <= 1 -> 28
                    targetMajorFiefs <= 2 -> 16
                    targetMajorFiefs <= 4 -> 4
                    else -> -(targetMajorFiefs - 4) * 6
                }
                val base = -68 + vassalBonus + powerDom + sizeModifier + (rel / 3) + (target.warExhaustion / 3)
                reasons += "Dynastic Confederation & sovereignty" to base
                score += base
                credImpact += 5
            }
            DiplomaticPactRequest.THREATEN_FIEF -> {
                if (deal.demandedSettlementIds.isEmpty()) {
                    reasons += "Select fief(s) to demand" to -90
                    score -= 90
                }
                val mightBonus = ((powerRatio - 1.25f) * 38f).roundToInt().coerceIn(-30, 88)
                val dreadBonus = (state.dread / 3).coerceIn(0, 26)
                val base = -42 + mightBonus + dreadBonus + (target.warExhaustion / 3) - if (isAtWar) 12 else 0
                reasons += "Military coercion & Dread" to base
                score += base
                credImpact -= 10
            }
            DiplomaticPactRequest.THREATEN_VASSAL -> {
                if (target.vassalOfFactionId == myFacId) {
                    reasons += "Already your vassal" to -100
                    score -= 100
                } else {
                    val mightBonus = ((powerRatio - 1.35f) * 40f).roundToInt().coerceIn(-35, 92)
                    val dreadBonus = (state.dread / 3).coerceIn(0, 28)
                    val base = -50 + mightBonus + dreadBonus + (target.warExhaustion / 3)
                    reasons += "Overwhelming force ultimatum" to base
                    score += base
                    credImpact -= 12
                }
            }
            DiplomaticPactRequest.INCITE_WAR -> {
                val third = state.factions.firstOrNull { it.id == deal.thirdPartyFactionId }
                if (third == null || third.id == targetFactionId || third.id == myFacId) {
                    reasons += "Choose a third kingdom" to -100
                    score -= 100
                } else if (third.id in target.warsWith) {
                    reasons += "Already at war with ${third.name}" to -100
                    score -= 100
                } else {
                    val base = -26 + (rel / 5) + if (third.id == target.vassalOfFactionId) -40 else 4
                    reasons += "Appetite for war vs ${third.name}" to base
                    score += base
                    credImpact -= 4
                }
            }
            DiplomaticPactRequest.BROKER_PEACE -> {
                val third = state.factions.firstOrNull { it.id == deal.thirdPartyFactionId }
                if (third == null || third.id !in target.warsWith) {
                    reasons += "Target not at war with chosen realm" to -100
                    score -= 100
                } else {
                    val base = -16 + (target.warExhaustion / 2) + (rel / 4)
                    reasons += "Mediation peace appetite" to base
                    score += base
                    credImpact += 5
                }
            }
        }

        // Diplomatic Credibility, Trust & Charm
        val credMod = ((cred - 55) / 3).coerceIn(-22, 18)
        if (credMod != 0) {
            reasons += "Diplomatic Credibility (${cred}/100)" to credMod
            score += credMod
        }
        val trustMod = ((trust - 50) / 5).coerceIn(-12, 14)
        if (trustMod != 0) {
            reasons += "Realm Trust ($trust)" to trustMod
            score += trustMod
        }
        val charmLevel = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.CHARM)
        val charmMod = (charmLevel / 10) + (state.hero.charisma * 2) + (state.hero.fame / 90)
        if (charmMod > 0) {
            reasons += "Hero Charm & Fame" to charmMod
            score += charmMod
        }
        val myFacObj = state.factions.firstOrNull { it.id == myFacId }
        if (myFacObj != null && myFacObj.diplomatSkill > 0) {
            val dipPts = myFacObj.diplomatSkill * 4
            reasons += "Royal Diplomat (${myFacObj.diplomatName ?: "Chancery"})" to dipPts
            score += dipPts
        }
        if (deal.influenceToSpend > 0) {
            val infBonus = (deal.influenceToSpend / 3).coerceAtLeast(1)
            reasons += "Royal Envoys (${deal.influenceToSpend} Inf)" to infBonus
            score += infBonus
        }

        // Lump Gold
        if (deal.offeredGold > 0) {
            val pts = (deal.offeredGold / 280).coerceAtLeast(1)
            reasons += "Offer ${deal.offeredGold} Denars" to pts
            score += pts
        }
        if (deal.demandedGold > 0) {
            val pts = -(deal.demandedGold / 250).coerceAtLeast(1)
            reasons += "Demand ${deal.demandedGold} Denars" to pts
            score += pts
        }

        // Daily Gold Tribute
        if (deal.offeredGoldPerDay > 0) {
            val pts = (deal.offeredGoldPerDay / 24).coerceAtLeast(1)
            reasons += "Offer ${deal.offeredGoldPerDay}g/day Tribute" to pts
            score += pts
        }
        if (deal.demandedGoldPerDay > 0) {
            val pts = -(deal.demandedGoldPerDay / 20).coerceAtLeast(1)
            reasons += "Demand ${deal.demandedGoldPerDay}g/day Tribute" to pts
            score += pts
        }

        // Daily Grain Tribute
        if (deal.offeredFoodPerDay > 0) {
            val pts = (deal.offeredFoodPerDay / 2).coerceAtLeast(1)
            reasons += "Offer ${deal.offeredFoodPerDay} Grain/day" to pts
            score += pts
        }
        if (deal.demandedFoodPerDay > 0) {
            val pts = -(deal.demandedFoodPerDay / 2).coerceAtLeast(1)
            reasons += "Demand ${deal.demandedFoodPerDay} Grain/day" to pts
            score += pts
        }

        // Offered Settlements
        for (sid in deal.offeredSettlementIds) {
            val s = state.settlements.firstOrNull { it.id == sid } ?: continue
            val valPts = settlementDiplomaticValue(state, s) + if (s.culture == target.culture) 10 else 0
            reasons += "Cede ${s.name} to ${target.name}" to valPts
            score += valPts
        }

        // Demanded Settlements
        var remainingTargetMajor = targetMajorFiefs
        for (sid in deal.demandedSettlementIds) {
            val s = state.settlements.firstOrNull { it.id == sid && it.factionId == targetFactionId } ?: continue
            val isLast = s.type != SettlementType.VILLAGE && remainingTargetMajor <= 1
            if (s.type != SettlementType.VILLAGE) remainingTargetMajor--
            val penalty = -(settlementDiplomaticValue(state, s) + if (isLast && deal.pactRequest != DiplomaticPactRequest.THREATEN_FIEF) 28 else 0)
            reasons += "Demand ${s.name}" to penalty
            score += penalty
        }

        // Royal Wards / Diplomatic Hostages (medieval guarantee of truces)
        if (deal.offeredHostages > 0) {
            val pts = deal.offeredHostages * 16
            reasons += "Send ${deal.offeredHostages} Royal Ward Hostage(s)" to pts
            score += pts
            credImpact += 3
        }
        if (deal.demandedHostages > 0) {
            val pts = -(deal.demandedHostages * 20)
            reasons += "Demand ${deal.demandedHostages} Noble Hostage(s)" to pts
            score += pts
        }

        // Dynastic Marriage Alliance Clause
        if (deal.includeMarriagePact) {
            val marPts = if (rel >= -15) 22 + (state.hero.charisma * 2) else -15
            reasons += "Dynastic Marriage Bond" to marPts
            score += marPts
            credImpact += 4
        }

        // Captured Lord Prisoner Exchange
        val availableCaptives = state.capturedLords.count { it.factionId == targetFactionId }
        val validPrisoners = deal.offeredPrisonerCount.coerceIn(0, availableCaptives)
        if (validPrisoners > 0) {
            val pts = validPrisoners * 24
            reasons += "Release $validPrisoners Captive Noble(s)" to pts
            score += pts
            credImpact += 3
        }

        val accepted = score >= 0
        val chancePct = if (accepted) {
            (58 + (score * 1.35f)).roundToInt().coerceIn(56, 99)
        } else {
            (52 + (score * 0.95f)).roundToInt().coerceIn(4, 52)
        }
        val summary = when {
            accepted && deal.pactRequest in setOf(DiplomaticPactRequest.THREATEN_FIEF, DiplomaticPactRequest.THREATEN_VASSAL) ->
                "${target.rulerName} cowers before your might and yields to your ultimatum (${chancePct}% odds)."
            accepted ->
                "${target.rulerName} finds these terms favorable (${chancePct}% acceptance odds)."
            deal.pactRequest in setOf(DiplomaticPactRequest.THREATEN_FIEF, DiplomaticPactRequest.THREATEN_VASSAL) ->
                "${target.rulerName} defies your ultimatum (${chancePct}% odds) — pressing it will ignite WAR!"
            else ->
                "${target.rulerName} leans toward refusal (${chancePct}% odds). Add Denars, tributes, or diplomatic concessions."
        }

        return DealEvaluation(
            netScore = score,
            threshold = 0,
            accepted = accepted,
            reasons = reasons,
            credibilityImpact = credImpact,
            summary = summary,
            acceptanceChancePercent = chancePct
        )
    }

    fun executeNegotiationDeal(
        state: CampaignState,
        targetFactionId: String,
        deal: NegotiationDeal
    ): DiplomacyOutcome {
        val myFacId = state.clan.allegianceFactionId
            ?: return DiplomacyOutcome(state, "Found or rule a Kingdom to sign state treaties.", false)
        val target = state.factions.firstOrNull { it.id == targetFactionId }
            ?: return DiplomacyOutcome(state, "Target realm not found.", false)
        val eval = evaluateNegotiationDeal(state, targetFactionId, deal)

        if (!eval.accepted) {
            if (deal.pactRequest in setOf(DiplomaticPactRequest.THREATEN_FIEF, DiplomaticPactRequest.THREATEN_VASSAL)) {
                val warOut = declareWar(state, targetFactionId)
                val nextCred = (warOut.state.clan.diplomaticCredibility - 10).coerceIn(0, 100)
                val ultMsg = "${target.rulerName} defied your ultimatum! War breaks out with ${target.name}!"
                return DiplomacyOutcome(
                    warOut.state.copy(
                        clan = warOut.state.clan.copy(diplomaticCredibility = nextCred),
                        chronicle = (listOf(CampaignLogEntry(state.day, ultMsg, LogCategory.WAR)) + warOut.state.chronicle).take(40)
                    ),
                    ultMsg,
                    false
                )
            }
            return DiplomacyOutcome(state, eval.summary, false)
        }

        var working = state.copy(
            playerGold = (state.playerGold - deal.offeredGold + deal.demandedGold).coerceAtLeast(0),
            clan = state.clan.copy(
                influence = (state.clan.influence - deal.influenceToSpend).coerceAtLeast(0),
                diplomaticCredibility = (state.clan.diplomaticCredibility + eval.credibilityImpact).coerceIn(0, 100)
            )
        )

        val logs = working.chronicle.toMutableList()
        var nextFactions = working.factions.map { f ->
            when (f.id) {
                targetFactionId -> f.copy(
                    treasury = (f.treasury + deal.offeredGold - deal.demandedGold).coerceAtLeast(0),
                    trustWithPlayer = (f.trustWithPlayer + if (eval.credibilityImpact >= 0) 6 else -8).coerceIn(0, 100)
                )
                else -> f
            }
        }.toMutableList()
        var nextTreaties = working.treaties.toMutableList()
        var nextSettlements = working.settlements.toMutableList()
        var nextNobles = working.nobles.toMutableList()
        var nextParties = working.worldParties.toMutableList()

        // Transfer offered settlements (plus their bound villages) -> targetFactionId
        val offeredRoots = deal.offeredSettlementIds.toSet()
        if (offeredRoots.isNotEmpty()) {
            nextSettlements = nextSettlements.map { s ->
                if (s.id in offeredRoots || (s.type == SettlementType.VILLAGE && s.boundTownId in offeredRoots)) {
                    s.copy(
                        factionId = targetFactionId,
                        ownerName = target.rulerName,
                        ownedByPlayer = false,
                        isUnderSiege = false,
                        besiegerFactionId = null,
                        siegeProgress = 0f
                    )
                } else s
            }.toMutableList()
        }

        // Transfer demanded settlements (plus their bound villages) -> myFacId / Player
        val demandedRoots = deal.demandedSettlementIds.toSet()
        if (demandedRoots.isNotEmpty()) {
            nextSettlements = nextSettlements.map { s ->
                if (s.id in demandedRoots || (s.type == SettlementType.VILLAGE && s.boundTownId in demandedRoots)) {
                    s.copy(
                        factionId = myFacId,
                        ownerName = working.hero.name,
                        ownedByPlayer = true,
                        isUnderSiege = false,
                        besiegerFactionId = null,
                        siegeProgress = 0f
                    )
                } else s
            }.toMutableList()
        }

        // Compute net daily tributes from factionA=myFacId perspective (positive = myFac pays target; negative = target pays myFac)
        val netGoldPerDay = deal.offeredGoldPerDay - deal.demandedGoldPerDay
        val netFoodPerDay = deal.offeredFoodPerDay - deal.demandedFoodPerDay
        val hostageDurationBonus = (deal.offeredHostages + deal.demandedHostages) * 5 + if (deal.includeMarriagePact) 12 else 0

        // Prisoner Exchange: free up to offeredPrisonerCount captured lords belonging to targetFactionId
        var remainingCaptured = working.capturedLords
        var actualFreedCaptives = 0
        if (deal.offeredPrisonerCount > 0) {
            val toFree = working.capturedLords.filter { it.factionId == targetFactionId }.take(deal.offeredPrisonerCount)
            if (toFree.isNotEmpty()) {
                actualFreedCaptives = toFree.size
                val freedIds = toFree.map { it.id }.toSet()
                remainingCaptured = working.capturedLords.filterNot { it.id in freedIds }
                logs.add(0, CampaignLogEntry(working.day, "PRISONER EXCHANGE: Freed ${toFree.joinToString { it.name }} back to ${target.name}!", LogCategory.POLITICS))
            }
        }

        var summaryMsg = "Diplomatic agreement sealed with ${target.name}!"
        var fameGain = 15
        var renownGain = 12
        var infGain = 0

        when (deal.pactRequest) {
            DiplomaticPactRequest.NONE -> {
                if (netGoldPerDay != 0 || netFoodPerDay != 0 || deal.offeredHostages > 0 || deal.demandedHostages > 0 || deal.includeMarriagePact) {
                    val prev = nextTreaties.firstOrNull { it.involves(myFacId, targetFactionId) }
                    val stance = prev?.stance ?: DiplomaticStance.NEUTRAL
                    nextTreaties.removeAll { it.involves(myFacId, targetFactionId) }
                    nextTreaties.add(
                        DiplomaticTreaty(
                            factionA = myFacId,
                            factionB = targetFactionId,
                            stance = stance,
                            tributePerDay = netGoldPerDay,
                            foodPerDay = netFoodPerDay,
                            signedDay = working.day,
                            truceUntilDay = working.day + 14 + hostageDurationBonus,
                            hostageCountA = deal.offeredHostages,
                            hostageCountB = deal.demandedHostages,
                            marriagePact = deal.includeMarriagePact || (prev?.marriagePact == true)
                        )
                    )
                }
                summaryMsg = "Barter terms sealed with ${target.name}."
            }
            DiplomaticPactRequest.PEACE -> {
                nextFactions = nextFactions.map { f ->
                    when (f.id) {
                        myFacId -> f.copy(warsWith = f.warsWith - targetFactionId)
                        targetFactionId -> f.copy(warsWith = f.warsWith - myFacId, warExhaustion = (f.warExhaustion - 18).coerceAtLeast(0))
                        else -> f
                    }
                }.toMutableList()
                nextTreaties.removeAll { it.involves(myFacId, targetFactionId) }
                nextTreaties.add(
                    DiplomaticTreaty(
                        factionA = myFacId,
                        factionB = targetFactionId,
                        stance = DiplomaticStance.NON_AGGRESSION,
                        tributePerDay = netGoldPerDay,
                        foodPerDay = netFoodPerDay,
                        signedDay = working.day,
                        truceUntilDay = working.day + 14 + hostageDurationBonus,
                        hostageCountA = deal.offeredHostages,
                        hostageCountB = deal.demandedHostages,
                        marriagePact = deal.includeMarriagePact
                    )
                )
                summaryMsg = "Peace Treaty ratified with ${target.name} (${14 + hostageDurationBonus}-day truce)."
            }
            DiplomaticPactRequest.NON_AGGRESSION,
            DiplomaticPactRequest.TRADE_PACT,
            DiplomaticPactRequest.ALLIANCE,
            DiplomaticPactRequest.COALITION -> {
                val stance = when (deal.pactRequest) {
                    DiplomaticPactRequest.NON_AGGRESSION -> DiplomaticStance.NON_AGGRESSION
                    DiplomaticPactRequest.TRADE_PACT -> DiplomaticStance.TRADE_PACT
                    DiplomaticPactRequest.ALLIANCE -> DiplomaticStance.ALLIANCE
                    else -> DiplomaticStance.COALITION
                }
                nextFactions = nextFactions.map { f ->
                    when (f.id) {
                        myFacId -> f.copy(warsWith = f.warsWith - targetFactionId)
                        targetFactionId -> f.copy(warsWith = f.warsWith - myFacId)
                        else -> f
                    }
                }.toMutableList()
                nextTreaties.removeAll { it.involves(myFacId, targetFactionId) }
                nextTreaties.add(
                    DiplomaticTreaty(
                        factionA = myFacId,
                        factionB = targetFactionId,
                        stance = stance,
                        tributePerDay = netGoldPerDay,
                        foodPerDay = netFoodPerDay,
                        signedDay = working.day,
                        truceUntilDay = working.day + 20 + hostageDurationBonus,
                        hostageCountA = deal.offeredHostages,
                        hostageCountB = deal.demandedHostages,
                        marriagePact = deal.includeMarriagePact
                    )
                )
                fameGain = 22
                renownGain = 18
                summaryMsg = "${stance.label} forged with ${target.name}!"
            }
            DiplomaticPactRequest.VASSALIZE, DiplomaticPactRequest.THREATEN_VASSAL -> {
                val playerWars = nextFactions.firstOrNull { it.id == myFacId }?.warsWith.orEmpty()
                nextFactions = nextFactions.map { f ->
                    when (f.id) {
                        myFacId -> f.copy(warsWith = f.warsWith - targetFactionId)
                        targetFactionId -> f.copy(
                            vassalOfFactionId = myFacId,
                            warsWith = ((f.warsWith - myFacId) + playerWars).distinct().filterNot { it == targetFactionId },
                            warExhaustion = (f.warExhaustion - 15).coerceAtLeast(0)
                        )
                        in playerWars -> f.copy(warsWith = (f.warsWith + targetFactionId).distinct())
                        else -> f
                    }
                }.toMutableList()
                nextTreaties.removeAll { it.involves(myFacId, targetFactionId) }
                nextTreaties.add(
                    DiplomaticTreaty(
                        factionA = myFacId,
                        factionB = targetFactionId,
                        stance = DiplomaticStance.VASSAL,
                        tributePerDay = netGoldPerDay,
                        foodPerDay = netFoodPerDay,
                        signedDay = working.day,
                        truceUntilDay = working.day + 30 + hostageDurationBonus,
                        hostageCountA = deal.offeredHostages,
                        hostageCountB = deal.demandedHostages,
                        marriagePact = deal.includeMarriagePact
                    )
                )
                fameGain = 45
                renownGain = 35
                infGain = 20
                summaryMsg = "SUBJUGATION! ${target.name} bent the knee as your sworn Vassal State!"
            }
            DiplomaticPactRequest.ANNEX_REALM -> {
                val absorbedSettlementCount = nextSettlements.count { it.factionId == targetFactionId }
                val absorbedLordsCount = nextNobles.count { it.alive && it.factionId == targetFactionId }
                nextSettlements = nextSettlements.map { s ->
                    if (s.factionId == targetFactionId) {
                        s.copy(
                            factionId = myFacId,
                            ownerName = working.hero.name,
                            ownedByPlayer = true,
                            isUnderSiege = false,
                            besiegerFactionId = null,
                            siegeProgress = 0f
                        )
                    } else s
                }.toMutableList()
                nextNobles = nextNobles.map { n ->
                    if (n.factionId == targetFactionId) {
                        n.copy(
                            factionId = myFacId,
                            isRuler = false,
                            title = if (n.isFemale) "Lady" else "Warchief",
                            loyaltyToRuler = 84,
                            favorWithPlayer = (n.favorWithPlayer + 15).coerceAtMost(100)
                        )
                    } else n
                }.toMutableList()
                nextParties = nextParties.map { wp ->
                    if (wp.factionId == targetFactionId) {
                        wp.copy(
                            factionId = myFacId,
                            aiState = PartyAiState.PATROL
                        )
                    } else wp
                }.toMutableList()
                nextFactions = nextFactions.map { f ->
                    when (f.id) {
                        myFacId -> f.copy(
                            warsWith = f.warsWith - targetFactionId,
                            nobleClansCount = f.nobleClansCount + maxOf(1, absorbedLordsCount)
                        )
                        targetFactionId -> f.copy(
                            warsWith = emptyList(),
                            treasury = 0,
                            vassalOfFactionId = null,
                            nobleClansCount = 0
                        )
                        else -> f.copy(
                            warsWith = f.warsWith - targetFactionId,
                            vassalOfFactionId = if (f.vassalOfFactionId == targetFactionId) myFacId else f.vassalOfFactionId
                        )
                    }
                }.toMutableList()
                nextTreaties.removeAll { it.involves(targetFactionId, myFacId) || it.factionA == targetFactionId || it.factionB == targetFactionId }
                fameGain = 85
                renownGain = 65
                infGain = 35
                summaryMsg = "CONFEDERATION! ${target.name} peacefully united into your kingdom ($absorbedSettlementCount territories & $absorbedLordsCount chiefs absorbed)!"
            }
            DiplomaticPactRequest.THREATEN_FIEF -> {
                fameGain = 25
                renownGain = 15
                summaryMsg = "ULTIMATUM OBEYED! ${target.name} ceded the demanded territories without bloodshed."
            }
            DiplomaticPactRequest.INCITE_WAR -> {
                val thirdId = deal.thirdPartyFactionId
                val thirdName = nextFactions.firstOrNull { it.id == thirdId }?.name ?: "rival realm"
                if (thirdId != null) {
                    nextFactions = nextFactions.map { f ->
                        when (f.id) {
                            targetFactionId -> f.copy(warsWith = (f.warsWith + thirdId).distinct())
                            thirdId -> f.copy(warsWith = (f.warsWith + targetFactionId).distinct())
                            else -> f
                        }
                    }.toMutableList()
                    nextTreaties.removeAll { it.involves(targetFactionId, thirdId) }
                    nextTreaties.add(DiplomaticTreaty(targetFactionId, thirdId, DiplomaticStance.WAR, signedDay = working.day))
                    summaryMsg = "PROXY WAR! ${target.name} declared war on $thirdName at your instigation!"
                }
            }
            DiplomaticPactRequest.BROKER_PEACE -> {
                val thirdId = deal.thirdPartyFactionId
                val thirdName = nextFactions.firstOrNull { it.id == thirdId }?.name ?: "rival realm"
                if (thirdId != null) {
                    nextFactions = nextFactions.map { f ->
                        when (f.id) {
                            targetFactionId -> f.copy(warsWith = f.warsWith - thirdId)
                            thirdId -> f.copy(warsWith = f.warsWith - targetFactionId)
                            else -> f
                        }
                    }.toMutableList()
                    nextTreaties.removeAll { it.involves(targetFactionId, thirdId) }
                    nextTreaties.add(
                        DiplomaticTreaty(targetFactionId, thirdId, DiplomaticStance.NON_AGGRESSION, signedDay = working.day, truceUntilDay = working.day + 12)
                    )
                    summaryMsg = "MEDIATED PEACE! You brokered peace between ${target.name} and $thirdName."
                }
            }
        }

        val relMap = working.clan.relationWithFactions.toMutableMap()
        val marriageRelBonus = if (deal.includeMarriagePact) 10 else 0
        val prisonerRelBonus = actualFreedCaptives * 6
        val relDelta = (if (deal.pactRequest in setOf(DiplomaticPactRequest.THREATEN_FIEF, DiplomaticPactRequest.THREATEN_VASSAL)) -15 else 14) + marriageRelBonus + prisonerRelBonus
        relMap[targetFactionId] = ((relMap[targetFactionId] ?: 0) + relDelta).coerceIn(-100, 100)

        logs.add(0, CampaignLogEntry(working.day, summaryMsg, LogCategory.POLITICS))
        var result = working.copy(
            factions = nextFactions,
            treaties = nextTreaties,
            settlements = nextSettlements,
            nobles = nextNobles,
            worldParties = nextParties,
            capturedLords = remainingCaptured,
            hero = working.hero.copy(fame = working.hero.fame + fameGain, xp = working.hero.xp + 45),
            clan = working.clan.copy(
                relationWithFactions = relMap,
                renown = working.clan.renown + renownGain,
                influence = working.clan.influence + infGain
            ),
            chronicle = logs.take(40)
        )
        result = BannerlordProgressionEngine.grantSkillXp(result, BannerSkill.CHARM, 85)
        result = QuestAndStoryEngine.evaluateStoryProgress(result)
        return DiplomacyOutcome(result, summaryMsg, true)
    }

    fun findQuickDealOpportunities(state: CampaignState): List<QuickDealOpportunity> {
        val myFacId = state.clan.allegianceFactionId ?: return emptyList()
        if (state.clan.allegianceType != AllegianceType.RULER) return emptyList()
        val list = mutableListOf<QuickDealOpportunity>()
        val mySettlements = state.settlements.filter {
            (it.factionId == myFacId || it.ownedByPlayer) && it.type != SettlementType.VILLAGE
        }

        for (fac in state.factions) {
            if (fac.id == myFacId) continue
            val fiefs = state.settlements.filter { it.factionId == fac.id && it.type != SettlementType.VILLAGE }
            if (fiefs.isEmpty() && fac.vassalOfFactionId != myFacId) continue

            // 1. Peaceful Confederation / Annexation check
            val annexDeal = NegotiationDeal(pactRequest = DiplomaticPactRequest.ANNEX_REALM)
            val annexEval = evaluateNegotiationDeal(state, fac.id, annexDeal)
            if (annexEval.accepted) {
                list += QuickDealOpportunity(
                    targetFactionId = fac.id,
                    targetFactionName = fac.name,
                    colorHex = fac.colorHex,
                    title = "Confederate & Annex ${fac.name}",
                    subtitle = "${fac.rulerName} will unite their ${fiefs.size} fief(s) peacefully into your banner!",
                    suggestedDeal = annexDeal,
                    evaluation = annexEval
                )
                continue
            }

            // 2. Vassalization check
            if (fac.vassalOfFactionId != myFacId) {
                val vasDeal = NegotiationDeal(pactRequest = DiplomaticPactRequest.VASSALIZE)
                val vasEval = evaluateNegotiationDeal(state, fac.id, vasDeal)
                if (vasEval.accepted) {
                    list += QuickDealOpportunity(
                        targetFactionId = fac.id,
                        targetFactionName = fac.name,
                        colorHex = fac.colorHex,
                        title = "Vassalize ${fac.name}",
                        subtitle = "Make ${fac.name} a tributary vassal realm right now.",
                        suggestedDeal = vasDeal,
                        evaluation = vasEval
                    )
                    continue
                }
            }

            // 3. Affordable Peace if at war
            if (getStance(state, myFacId, fac.id) == DiplomaticStance.WAR) {
                val peaceDeal = NegotiationDeal(pactRequest = DiplomaticPactRequest.PEACE)
                val peaceEval = evaluateNegotiationDeal(state, fac.id, peaceDeal)
                if (peaceEval.accepted) {
                    list += QuickDealOpportunity(
                        targetFactionId = fac.id,
                        targetFactionName = fac.name,
                        colorHex = fac.colorHex,
                        title = "Sign Peace with ${fac.name}",
                        subtitle = "${fac.rulerName} is ready to end hostilities.",
                        suggestedDeal = peaceDeal,
                        evaluation = peaceEval
                    )
                    continue
                }
            }

            // 4. Buy a Border Castle/Town if player has plenty of gold
            val cheapestFief = fiefs.minByOrNull { settlementDiplomaticValue(state, it) }
            if (cheapestFief != null && state.playerGold >= 6000) {
                val fiefCost = (settlementDiplomaticValue(state, cheapestFief) * 280).coerceIn(3500, state.playerGold)
                val buyDeal = NegotiationDeal(
                    pactRequest = DiplomaticPactRequest.NONE,
                    offeredGold = fiefCost,
                    demandedSettlementIds = listOf(cheapestFief.id)
                )
                val buyEval = evaluateNegotiationDeal(state, fac.id, buyDeal)
                if (buyEval.accepted) {
                    list += QuickDealOpportunity(
                        targetFactionId = fac.id,
                        targetFactionName = fac.name,
                        colorHex = fac.colorHex,
                        title = "Acquire ${cheapestFief.name} (${fiefCost}g)",
                        subtitle = "Purchase ${cheapestFief.name} & bound villages diplomatically.",
                        suggestedDeal = buyDeal,
                        evaluation = buyEval
                    )
                    continue
                }
            }

            // 5. Trade Pact / Alliance if not already allied
            val st = getStance(state, myFacId, fac.id)
            if (st == DiplomaticStance.NEUTRAL || st == DiplomaticStance.NON_AGGRESSION) {
                val tradeDeal = NegotiationDeal(pactRequest = DiplomaticPactRequest.TRADE_PACT)
                val tradeEval = evaluateNegotiationDeal(state, fac.id, tradeDeal)
                if (tradeEval.accepted) {
                    list += QuickDealOpportunity(
                        targetFactionId = fac.id,
                        targetFactionName = fac.name,
                        colorHex = fac.colorHex,
                        title = "Sign Trade Pact (${fac.name})",
                        subtitle = "Boost caravan tariffs & trust with ${fac.name}.",
                        suggestedDeal = tradeDeal,
                        evaluation = tradeEval
                    )
                }
            } else if (st == DiplomaticStance.TRADE_PACT && mySettlements.isNotEmpty()) {
                val allyDeal = NegotiationDeal(pactRequest = DiplomaticPactRequest.ALLIANCE)
                val allyEval = evaluateNegotiationDeal(state, fac.id, allyDeal)
                if (allyEval.accepted) {
                    list += QuickDealOpportunity(
                        targetFactionId = fac.id,
                        targetFactionName = fac.name,
                        colorHex = fac.colorHex,
                        title = "Forge Alliance (${fac.name})",
                        subtitle = "Unite armies in a Military Alliance.",
                        suggestedDeal = allyDeal,
                        evaluation = allyEval
                    )
                }
            }
        }
        return list.take(5)
    }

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
        val nextFactions = state.factions.map { f ->
            if (f.id == targetFactionId) f.copy(trustWithPlayer = (f.trustWithPlayer + 4).coerceAtMost(100)) else f
        }
        val nextHero = state.hero.copy(
            fame = state.hero.fame + 3,
            xp = state.hero.xp + 18
        )
        val log = CampaignLogEntry(state.day, "${state.hero.name} sent a ${goldAmount}g diplomatic gift to ${target.name} (+$gain Rel).", LogCategory.POLITICS)
        return DiplomacyOutcome(
            state.copy(
                playerGold = state.playerGold - goldAmount,
                factions = nextFactions,
                hero = nextHero,
                clan = state.clan.copy(
                    relationWithFactions = nextMap,
                    renown = state.clan.renown + 3,
                    diplomaticCredibility = (state.clan.diplomaticCredibility + 1).coerceAtMost(100)
                ),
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
        val brokeActivePact = existing != null && (
            existing.truceUntilDay > state.day ||
                existing.stance in setOf(
                    DiplomaticStance.NON_AGGRESSION,
                    DiplomaticStance.TRADE_PACT,
                    DiplomaticStance.ALLIANCE,
                    DiplomaticStance.COALITION,
                    DiplomaticStance.VASSAL
                )
            )
        val trucePenalty = if (brokeActivePact) -24 else -10
        val credPenalty = if (brokeActivePact) -20 else 0

        val updatedFactions = state.factions.map { f ->
            when (f.id) {
                myFacId -> f.copy(warsWith = (f.warsWith + targetFactionId).distinct())
                targetFactionId -> f.copy(
                    warsWith = (f.warsWith + myFacId).distinct(),
                    vassalOfFactionId = if (f.vassalOfFactionId == myFacId) null else f.vassalOfFactionId,
                    trustWithPlayer = (f.trustWithPlayer + if (brokeActivePact) -20 else -8).coerceAtLeast(0)
                )
                else -> f
            }
        }
        val updatedNobles = if (brokeActivePact) {
            state.nobles.map { n ->
                if (n.alive && (n.honorTrait > 0 || n.personality == NoblePersonality.UPSTANDING)) {
                    n.copy(favorWithPlayer = (n.favorWithPlayer - 6).coerceIn(-100, 100))
                } else n
            }
        } else state.nobles

        val nextTreaties = state.treaties.filterNot { it.involves(myFacId, targetFactionId) } +
            DiplomaticTreaty(myFacId, targetFactionId, DiplomaticStance.WAR, warScoreAtoB = 0, signedDay = state.day)

        val relMap = state.clan.relationWithFactions.toMutableMap()
        relMap[targetFactionId] = ((relMap[targetFactionId] ?: 0) + trucePenalty).coerceIn(-100, 100)

        val infCost = if (state.clan.allegianceType == AllegianceType.RULER) 10 else 25
        val logText = if (brokeActivePact) {
            "OATHBREAKER WAR! ${state.hero.name} broke active treaty with ${target.name} ($credPenalty Credibility)!"
        } else {
            "WAR DECLARED: ${state.hero.name} sounded the horns of war against ${target.name}!"
        }
        val log = CampaignLogEntry(state.day, logText, LogCategory.WAR)

        return DiplomacyOutcome(
            state.copy(
                factions = updatedFactions,
                nobles = updatedNobles,
                treaties = nextTreaties,
                clan = state.clan.copy(
                    influence = (state.clan.influence - infCost).coerceAtLeast(0),
                    relationWithFactions = relMap,
                    diplomaticCredibility = (state.clan.diplomaticCredibility + credPenalty).coerceIn(0, 100)
                ),
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            if (brokeActivePact) "War declared on ${target.name} (broke active pact: $credPenalty Credibility)."
            else "War declared on ${target.name}!",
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
                clan = state.clan.copy(
                    influence = state.clan.influence - 15,
                    diplomaticCredibility = (state.clan.diplomaticCredibility + 2).coerceAtMost(100)
                ),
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
            DiplomaticStance.COALITION -> 40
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
            DiplomaticStance.COALITION -> 36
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
                    renown = state.clan.renown + 8,
                    diplomaticCredibility = (state.clan.diplomaticCredibility + 2).coerceAtMost(100)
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
        val alliedFacIds = setOf(myFacId) + state.factions.filter { it.vassalOfFactionId == myFacId }.map { it.id }
        var summonedCount = 0
        val updatedParties = state.worldParties.map { p ->
            if (p.type == WorldPartyType.LORD && p.factionId in alliedFacIds && p.defeatedUntilDay <= state.day) {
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
            "Summoned $summonedCount allied & vassal hosts to rally to your position!"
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

    fun grantFiefToCompanion(state: CampaignState, settlementId: String, companionId: String): DiplomacyOutcome {
        val myFacId = state.clan.allegianceFactionId
        if (state.clan.allegianceType != AllegianceType.RULER || myFacId == null) {
            return DiplomacyOutcome(state, "Only a Sovereign Ruler may elevate a companion to a landed Vassal Warchief.", false)
        }
        val fief = state.settlements.firstOrNull { it.id == settlementId && it.ownedByPlayer && it.type != SettlementType.VILLAGE }
            ?: return DiplomacyOutcome(state, "Select an owned Castle or Town to grant as a vassal fief.", false)
        if (companionId !in state.clan.companionIds) {
            return DiplomacyOutcome(state, "Companion is not currently in your clan.", false)
        }
        val comp = com.example.data.WorldCatalog.findCommander(state, companionId)
            ?: return DiplomacyOutcome(state, "Companion record not found.", false)

        val nobleId = "nob_vassal_${companionId}_${state.day}"
        val partyId = "lord_vassal_${companionId}_${state.day}"
        val clanName = "Clan ${comp.name}"
        val (sx, sy) = com.example.data.CalradiaNavGraph.clampToNearestLand(fief.x + 28f, fief.y + 22f)
        val vassalParty = WorldParty(
            id = partyId,
            name = "${comp.name}'s Host",
            type = WorldPartyType.LORD,
            factionId = myFacId,
            x = sx,
            y = sy,
            targetX = fief.x,
            targetY = fief.y,
            targetSettlementId = fief.id,
            troops = com.example.data.WorldCatalog.buildCultureGarrrison(comp.culture, 46),
            gold = 2600,
            speed = 92f,
            aiState = PartyAiState.PATROL,
            homeCulture = comp.culture
        )
        val vassalNoble = NoblePerson(
            id = nobleId,
            name = comp.name,
            clanName = clanName,
            factionId = myFacId,
            culture = comp.culture,
            age = 28,
            isFemale = false,
            isRuler = false,
            isEligibleForMarriage = true,
            favorWithPlayer = 55,
            loyaltyToRuler = 90,
            charisma = 4,
            prowess = (comp.attack / 8).coerceIn(3, 6),
            homeSettlementId = fief.id,
            partyId = partyId,
            title = "Warchief"
        )

        val oldDispatchedId = state.dispatchedCommanders[companionId]
        val nextParties = state.worldParties.filterNot { it.id == oldDispatchedId } + vassalParty
        val nextSettlements = state.settlements.map { s ->
            when {
                s.id == fief.id || (s.type == SettlementType.VILLAGE && s.boundTownId == fief.id) ->
                    s.copy(factionId = myFacId, ownerName = comp.name, ownedByPlayer = false)
                else -> s
            }
        }
        val nextFactions = state.factions.map { f ->
            if (f.id == myFacId) f.copy(nobleClansCount = f.nobleClansCount + 1) else f
        }
        val nextRoles = state.clan.clanRoles.filterValues { it != companionId }
        val nextCmdRoles = state.commanderRoles - companionId
        val nextDispatched = state.dispatchedCommanders - companionId

        val msg = "${comp.name} elevated to Vassal Warchief of ${fief.name} ($clanName)!"
        val log = CampaignLogEntry(state.day, "NEW VASSAL CLAN: $msg", LogCategory.POLITICS)
        val nextState = state.copy(
            settlements = nextSettlements,
            factions = nextFactions,
            nobles = state.nobles + vassalNoble,
            worldParties = nextParties,
            commanderRoles = nextCmdRoles,
            dispatchedCommanders = nextDispatched,
            clan = state.clan.copy(
                companionIds = state.clan.companionIds - companionId,
                clanRoles = nextRoles,
                influence = state.clan.influence + 25,
                renown = state.clan.renown + 30,
                vassalClansCreated = state.clan.vassalClansCreated + 1
            ),
            hero = state.hero.copy(fame = state.hero.fame + 35, xp = state.hero.xp + 60),
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
        return DiplomacyOutcome(QuestAndStoryEngine.evaluateStoryProgress(nextState), msg, true)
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
        val goods = state.inventoryGoods.toMutableMap()
        val logs = state.chronicle.toMutableList()

        // Sacred Majesty policy bonus
        val myFac = state.factions.firstOrNull { it.id == myFacId }
        if (myFac != null && KingdomPolicy.SACRED_MAJESTY in myFac.activePolicies) {
            influence += 3
            fame += 1
        }

        // Tribute & Grain payments involving player kingdom
        if (myFacId != null) {
            state.treaties.forEach { t ->
                if (t.factionA == myFacId || t.factionB == myFacId) {
                    if (t.tributePerDay != 0) {
                        val netGold = if (t.factionA == myFacId) -t.tributePerDay else t.tributePerDay
                        gold = (gold + netGold).coerceAtLeast(0)
                    }
                    if (t.foodPerDay != 0) {
                        val netFood = if (t.factionA == myFacId) -t.foodPerDay else t.foodPerDay
                        val curGrain = goods[TradeGoodId.GRAIN.name] ?: 0
                        goods[TradeGoodId.GRAIN.name] = (curGrain + netFood).coerceAtLeast(0)
                    }
                }
            }
            // Vassal states pay daily suzerain tribute & prestige
            val vassalFiefCount = state.factions.filter { it.vassalOfFactionId == myFacId }.sumOf { vf ->
                state.settlements.count { it.factionId == vf.id && it.type != SettlementType.VILLAGE }
            }
            if (vassalFiefCount > 0) {
                gold += vassalFiefCount * 75
                influence += 1
            }
        }

        // Active diplomacy evolution every 5 days (Alliances, Warscore Peace, Border Friction)
        val nextFactions = state.factions.map { f ->
            if (f.warsWith.isEmpty() && f.warExhaustion > 0) {
                f.copy(warExhaustion = (f.warExhaustion - 2).coerceAtLeast(0))
            } else f
        }.toMutableList()
        val nextTreaties = state.treaties.toMutableList()

        if (state.day % 5 == 0 && nextFactions.size >= 2) {
            val activeFactions = nextFactions.filter { fac ->
                state.settlements.any { it.factionId == fac.id } || fac.id == myFacId
            }
            if (activeFactions.size >= 2) {
                val fA = activeFactions.random()
                val fB = activeFactions.filter { it.id != fA.id }.random()
                val sameVassalTree = fA.vassalOfFactionId == fB.id ||
                    fB.vassalOfFactionId == fA.id ||
                    (fA.vassalOfFactionId != null && fA.vassalOfFactionId == fB.vassalOfFactionId)

                if (fA.id != myFacId && fB.id != myFacId && !sameVassalTree) {
                    val treaty = nextTreaties.firstOrNull { it.involves(fA.id, fB.id) }
                    val stance = treaty?.stance ?: if (fB.id in fA.warsWith) DiplomaticStance.WAR else DiplomaticStance.NEUTRAL
                    val warScore = treaty?.let { abs(it.warScoreAtoB) } ?: 0
                    val truceOver = treaty == null || treaty.truceUntilDay <= state.day

                    if (stance == DiplomaticStance.WAR && (fA.warExhaustion >= 36 || fB.warExhaustion >= 36 || warScore >= 35 || Random.nextFloat() < 0.30f)) {
                        val idxA = nextFactions.indexOfFirst { it.id == fA.id }
                        val idxB = nextFactions.indexOfFirst { it.id == fB.id }
                        nextFactions[idxA] = fA.copy(warsWith = fA.warsWith - fB.id, warExhaustion = (fA.warExhaustion - 28).coerceAtLeast(0))
                        nextFactions[idxB] = fB.copy(warsWith = fB.warsWith - fA.id, warExhaustion = (fB.warExhaustion - 28).coerceAtLeast(0))
                        nextTreaties.removeAll { it.involves(fA.id, fB.id) }
                        nextTreaties.add(DiplomaticTreaty(fA.id, fB.id, DiplomaticStance.NON_AGGRESSION, signedDay = state.day, truceUntilDay = state.day + 12))
                        logs.add(0, CampaignLogEntry(state.day, "${fA.name} and ${fB.name} signed a Peace Treaty (12-day truce).", LogCategory.POLITICS))
                    } else if (stance != DiplomaticStance.WAR && stance != DiplomaticStance.ALLIANCE && stance != DiplomaticStance.COALITION && truceOver && fA.warsWith.size < 2 && Random.nextFloat() < 0.50f) {
                        val idxA = nextFactions.indexOfFirst { it.id == fA.id }
                        val idxB = nextFactions.indexOfFirst { it.id == fB.id }
                        nextFactions[idxA] = fA.copy(warsWith = (fA.warsWith + fB.id).distinct())
                        nextFactions[idxB] = fB.copy(warsWith = (fB.warsWith + fA.id).distinct())
                        nextTreaties.removeAll { it.involves(fA.id, fB.id) }
                        nextTreaties.add(DiplomaticTreaty(fA.id, fB.id, DiplomaticStance.WAR, signedDay = state.day))
                        logs.add(0, CampaignLogEntry(state.day, "WAR! ${fA.name} declared war upon ${fB.name}!", LogCategory.WAR))

                        // Call-to-Arms for any Military Allies or Vassals of B
                        nextFactions.filter { ally ->
                            ally.id != fA.id && ally.id != fB.id && ally.id != myFacId &&
                                (ally.vassalOfFactionId == fB.id ||
                                    nextTreaties.any { t -> t.involves(ally.id, fB.id) && (t.stance == DiplomaticStance.ALLIANCE || t.stance == DiplomaticStance.COALITION) })
                        }.forEach { ally ->
                            val aIdx = nextFactions.indexOfFirst { it.id == ally.id }
                            val faCur = nextFactions[idxA]
                            nextFactions[aIdx] = ally.copy(warsWith = (ally.warsWith + fA.id).distinct())
                            nextFactions[idxA] = faCur.copy(warsWith = (faCur.warsWith + ally.id).distinct())
                            nextTreaties.removeAll { it.involves(ally.id, fA.id) }
                            nextTreaties.add(DiplomaticTreaty(ally.id, fA.id, DiplomaticStance.WAR, signedDay = state.day))
                            logs.add(0, CampaignLogEntry(state.day, "ALLIANCE HONORED: ${ally.name} joined ${fB.name} at war against ${fA.name}!", LogCategory.WAR))
                        }
                    } else if (stance == DiplomaticStance.NON_AGGRESSION && truceOver && Random.nextFloat() < 0.35f) {
                        nextTreaties.removeAll { it.involves(fA.id, fB.id) }
                        nextTreaties.add(DiplomaticTreaty(fA.id, fB.id, DiplomaticStance.TRADE_PACT, signedDay = state.day, truceUntilDay = state.day + 14))
                        logs.add(0, CampaignLogEntry(state.day, "${fA.name} & ${fB.name} ratified a Trade Pact.", LogCategory.TRADE))
                    } else if (stance == DiplomaticStance.TRADE_PACT && Random.nextFloat() < 0.25f) {
                        nextTreaties.removeAll { it.involves(fA.id, fB.id) }
                        nextTreaties.add(DiplomaticTreaty(fA.id, fB.id, DiplomaticStance.ALLIANCE, signedDay = state.day, truceUntilDay = state.day + 20))
                        logs.add(0, CampaignLogEntry(state.day, "ALLIANCE! ${fA.name} & ${fB.name} forged a Military Alliance!", LogCategory.POLITICS))
                    }
                }
            }
        }

        return state.copy(
            playerGold = gold,
            inventoryGoods = goods,
            hero = state.hero.copy(fame = fame),
            clan = state.clan.copy(influence = influence),
            factions = nextFactions,
            treaties = nextTreaties,
            chronicle = logs.take(40)
        )
    }

    // =========================================================================
    // Royal Diplomat Advisors, Physical Diplomatic Envoys & Sovereign Counsel
    // =========================================================================

    val diplomatCatalog: List<DiplomatCandidate> = listOf(
        DiplomatCandidate(
            id = "dip_cassius",
            name = "Cassius of Rhotae",
            title = "Imperial Legate",
            culture = CultureId.EMPIRE,
            skill = 4,
            hireCost = 1400,
            specialty = "Imperial Treaties & Confederations (+16 Score, Fast Envoys)",
            bio = "Veteran senate chancellor skilled at turning wary rivals into tributary vassals."
        ),
        DiplomatCandidate(
            id = "dip_ysabeau",
            name = "Lady Ysabeau",
            title = "Courtly Envoy",
            culture = CultureId.VLANDIR,
            skill = 3,
            hireCost = 950,
            specialty = "Marriage Alliances & Truce Brokering (+12 Score)",
            bio = "Knows every feudal lineage from Pravend to Jaculan and drafts ironclad truces."
        ),
        DiplomatCandidate(
            id = "dip_qasim",
            name = "Hakim al-Qasim",
            title = "Grand Vizier-Envoy",
            culture = CultureId.ASARAI,
            skill = 5,
            hireCost = 1950,
            specialty = "Master Statecraft & Swift Heralds (+20 Score, +70 Courier Speed)",
            bio = "Former Sultanate tariff minister who reads royal treasuries like an open ledger."
        ),
        DiplomatCandidate(
            id = "dip_orvar",
            name = "Orvar Silver-Tongue",
            title = "March Herald",
            culture = CultureId.STYRGJA,
            skill = 2,
            hireCost = 650,
            specialty = "Pragmatic Peace & Frontier Pacts (+8 Score)",
            bio = "A steady northern herald who rides hard through winter storms to deliver royal seals."
        )
    )

    fun hireKingdomDiplomat(state: CampaignState, candidateId: String): DiplomacyOutcome {
        val myFacId = state.clan.allegianceFactionId
        if (state.clan.allegianceType != AllegianceType.RULER || myFacId == null) {
            return DiplomacyOutcome(state, "Proclaim your own Kingdom first to appoint a Royal Diplomat.", false)
        }
        val cand = diplomatCatalog.firstOrNull { it.id == candidateId }
            ?: return DiplomacyOutcome(state, "Diplomat candidate not found.", false)
        if (state.playerGold < cand.hireCost) {
            return DiplomacyOutcome(state, "Need ${cand.hireCost} Denars to retain ${cand.name}.", false)
        }
        val nextFactions = state.factions.map { f ->
            if (f.id == myFacId) {
                f.copy(
                    diplomatId = cand.id,
                    diplomatName = cand.name,
                    diplomatTitle = cand.title,
                    diplomatSkill = cand.skill,
                    diplomatSpecialty = cand.specialty
                )
            } else f
        }
        val msg = "Appointed ${cand.name} (${cand.title}) as your Kingdom's Royal Diplomat!"
        val log = CampaignLogEntry(state.day, msg, LogCategory.POLITICS)
        return DiplomacyOutcome(
            state.copy(
                playerGold = state.playerGold - cand.hireCost,
                factions = nextFactions,
                clan = state.clan.copy(renown = state.clan.renown + 8),
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            msg,
            true
        )
    }

    /**
     * Royal Diplomat contextual geopolitical assessment: ranks the strongest stances
     * (Urgent Peace, Confederation/Vassalage, Alliances/Trade, or Just Wars) for the current realm state.
     */
    fun analyzeDiplomaticSituation(state: CampaignState): List<DiplomatRecommendation> {
        val myFacId = state.clan.allegianceFactionId ?: return emptyList()
        if (state.clan.allegianceType != AllegianceType.RULER) return emptyList()
        val myFac = state.factions.firstOrNull { it.id == myFacId } ?: return emptyList()
        if (myFac.diplomatId == null) return emptyList()

        val myPower = realmTotalPower(state, myFacId).toFloat().coerceAtLeast(80f)
        val recs = mutableListOf<Pair<Int, DiplomatRecommendation>>()

        state.factions.filter { it.id != myFacId }.forEach { fac ->
            val fiefCount = state.settlements.count { it.factionId == fac.id && it.type != SettlementType.VILLAGE }
            if (fiefCount == 0 && fac.vassalOfFactionId != myFacId) return@forEach
            val stance = getStance(state, myFacId, fac.id)
            val targetPower = realmTotalPower(state, fac.id).toFloat().coerceAtLeast(60f)
            val ratio = myPower / targetPower
            val rel = state.clan.relationWithFactions[fac.id] ?: 0

            // 1. Overextended on multiple fronts -> advise urgent peace with most favorable foe
            if (stance == DiplomaticStance.WAR && (myFac.warsWith.size >= 2 || myFac.warExhaustion >= 32 || ratio < 0.85f)) {
                val basePeace = NegotiationDeal(pactRequest = DiplomaticPactRequest.PEACE)
                val baseEval = evaluateNegotiationDeal(state, fac.id, basePeace)
                val adjustedDeal = if (!baseEval.accepted && state.playerGold >= 1200) {
                    val gapGold = ((-baseEval.netScore) * 260).coerceIn(300, minOf(state.playerGold, 3500))
                    basePeace.copy(offeredGold = gapGold)
                } else basePeace
                val finalEval = evaluateNegotiationDeal(state, fac.id, adjustedDeal)
                val priority = (if (myFac.warsWith.size >= 2) 95 else 75) + finalEval.acceptanceChancePercent / 4
                recs += priority to DiplomatRecommendation(
                    targetFactionId = fac.id,
                    targetFactionName = fac.name,
                    colorHex = fac.colorHex,
                    headline = "Secure Peace with ${fac.name}",
                    rationale = if (myFac.warsWith.size >= 2) {
                        "Your kingdom fights ${myFac.warsWith.size} fronts at once. Closing war with ${fac.name} frees armies to crush primary foes."
                    } else {
                        "War exhaustion (${myFac.warExhaustion}%) strains your realm; peace restores caravan commerce."
                    },
                    recommendedAction = "Send Peace Envoy (${finalEval.acceptanceChancePercent}%)",
                    deal = adjustedDeal,
                    isWarDeclaration = false,
                    acceptanceChancePct = finalEval.acceptanceChancePercent
                )
            }

            // 2. Ready for Confederation or Vassalization (Map painting through diplomacy!)
            val annexDeal = NegotiationDeal(pactRequest = DiplomaticPactRequest.ANNEX_REALM)
            val annexEval = evaluateNegotiationDeal(state, fac.id, annexDeal)
            if (annexEval.acceptanceChancePercent >= 48) {
                recs += (105 + annexEval.acceptanceChancePercent) to DiplomatRecommendation(
                    targetFactionId = fac.id,
                    targetFactionName = fac.name,
                    colorHex = fac.colorHex,
                    headline = "Confederate ${fac.name} Without Bloodshed",
                    rationale = "Power balance (${String.format(Locale.US, "%.1f", ratio)}x) and standing allow peaceful annexation of their $fiefCount fief(s).",
                    recommendedAction = "Dispatch Confederation Envoy (${annexEval.acceptanceChancePercent}%)",
                    deal = annexDeal,
                    acceptanceChancePct = annexEval.acceptanceChancePercent
                )
            } else if (fac.vassalOfFactionId != myFacId && ratio >= 1.35f) {
                val vasDeal = NegotiationDeal(pactRequest = DiplomaticPactRequest.VASSALIZE)
                val vasEval = evaluateNegotiationDeal(state, fac.id, vasDeal)
                if (vasEval.acceptanceChancePercent >= 45) {
                    recs += (88 + vasEval.acceptanceChancePercent) to DiplomatRecommendation(
                        targetFactionId = fac.id,
                        targetFactionName = fac.name,
                        colorHex = fac.colorHex,
                        headline = "Demand Vassalage from ${fac.name}",
                        rationale = "Your hosts dwarf ${fac.name}'s $fiefCount stronghold(s); make them a tributary vassal.",
                        recommendedAction = "Dispatch Vassal Envoy (${vasEval.acceptanceChancePercent}%)",
                        deal = vasDeal,
                        acceptanceChancePct = vasEval.acceptanceChancePercent
                    )
                }
            }

            // 3. Common enemies or friendly neighbor -> Trade Pact / Alliance
            if (stance != DiplomaticStance.WAR && stance != DiplomaticStance.ALLIANCE && stance != DiplomaticStance.COALITION && stance != DiplomaticStance.VASSAL) {
                val nextPact = if (stance == DiplomaticStance.TRADE_PACT) DiplomaticPactRequest.ALLIANCE else DiplomaticPactRequest.TRADE_PACT
                val pactDeal = NegotiationDeal(pactRequest = nextPact)
                val pactEval = evaluateNegotiationDeal(state, fac.id, pactDeal)
                val commonFoes = myFac.warsWith.count { it in fac.warsWith }
                if (pactEval.acceptanceChancePercent >= 50 || commonFoes > 0) {
                    recs += (70 + commonFoes * 15 + pactEval.acceptanceChancePercent / 2) to DiplomatRecommendation(
                        targetFactionId = fac.id,
                        targetFactionName = fac.name,
                        colorHex = fac.colorHex,
                        headline = "Forge ${nextPact.label} with ${fac.name}",
                        rationale = if (commonFoes > 0) {
                            "${fac.name} shares $commonFoes common warfront(s) with your crown—ideal time for a pact."
                        } else {
                            "Favorable relations ($rel) make ${fac.name} ripe for trade revenue and secured borders."
                        },
                        recommendedAction = "Dispatch ${nextPact.label} (${pactEval.acceptanceChancePercent}%)",
                        deal = pactDeal,
                        acceptanceChancePct = pactEval.acceptanceChancePercent
                    )
                }
            }

            // 4. Opportunistic Sandbox Campaign vs rival when realm is at peace & stronger
            if (stance != DiplomaticStance.WAR && fac.vassalOfFactionId != myFacId && myFac.warsWith.isEmpty() && ratio >= 1.2f) {
                if (rel <= 15) {
                    recs += 78 to DiplomatRecommendation(
                        targetFactionId = fac.id,
                        targetFactionName = fac.name,
                        colorHex = fac.colorHex,
                        headline = "Strike ${fac.name} while Armies Stand Ready",
                        rationale = "Your armies stand rested (${String.format(Locale.US, "%.1f", ratio)}x stronger) against ${fac.name}.",
                        recommendedAction = "Dispatch War Herald",
                        deal = null,
                        isWarDeclaration = true,
                        acceptanceChancePct = 100
                    )
                }
            }
        }

        return recs.sortedByDescending { it.first }.map { it.second }.take(5)
    }

    fun NegotiationDeal.toTerms(): DiplomaticDealTerms = DiplomaticDealTerms(
        pactRequestName = pactRequest.name,
        thirdPartyFactionId = thirdPartyFactionId,
        offeredGold = offeredGold,
        demandedGold = demandedGold,
        offeredGoldPerDay = offeredGoldPerDay,
        demandedGoldPerDay = demandedGoldPerDay,
        offeredFoodPerDay = offeredFoodPerDay,
        demandedFoodPerDay = demandedFoodPerDay,
        offeredSettlementIds = offeredSettlementIds,
        demandedSettlementIds = demandedSettlementIds,
        influenceToSpend = influenceToSpend,
        offeredHostages = offeredHostages,
        demandedHostages = demandedHostages,
        includeMarriagePact = includeMarriagePact,
        offeredPrisonerCount = offeredPrisonerCount
    )

    fun DiplomaticDealTerms.toNegotiationDeal(): NegotiationDeal = NegotiationDeal(
        pactRequest = pactRequestName?.let { name ->
            DiplomaticPactRequest.entries.firstOrNull { it.name == name }
        } ?: DiplomaticPactRequest.NONE,
        thirdPartyFactionId = thirdPartyFactionId,
        offeredGold = offeredGold,
        demandedGold = demandedGold,
        offeredGoldPerDay = offeredGoldPerDay,
        demandedGoldPerDay = demandedGoldPerDay,
        offeredFoodPerDay = offeredFoodPerDay,
        demandedFoodPerDay = demandedFoodPerDay,
        offeredSettlementIds = offeredSettlementIds,
        demandedSettlementIds = demandedSettlementIds,
        influenceToSpend = influenceToSpend,
        offeredHostages = offeredHostages,
        demandedHostages = demandedHostages,
        includeMarriagePact = includeMarriagePact,
        offeredPrisonerCount = offeredPrisonerCount
    )

    /**
     * Dispatch a physical Diplomatic Envoy courier across Calradia toward the target ruler/capital.
     * Enforces Sovereign-only diplomatic initiation; non-rulers must counsel their Faction Leader in person.
     */
    fun dispatchDiplomaticEnvoy(
        state: CampaignState,
        targetFactionId: String,
        purpose: EnvoyPurpose,
        deal: NegotiationDeal = NegotiationDeal()
    ): DiplomacyOutcome {
        val myFacId = state.clan.allegianceFactionId
        if (state.clan.allegianceType != AllegianceType.RULER || myFacId == null) {
            return DiplomacyOutcome(
                state,
                "Only a Sovereign Ruler can dispatch diplomatic envoys. Speak in person with your Faction Leader to sway realm policy.",
                false
            )
        }
        val myFac = state.factions.firstOrNull { it.id == myFacId }
            ?: return DiplomacyOutcome(state, "Your kingdom record was not found.", false)
        val target = state.factions.firstOrNull { it.id == targetFactionId }
            ?: return DiplomacyOutcome(state, "Target kingdom missing.", false)
        if (targetFactionId == myFacId) {
            return DiplomacyOutcome(state, "Cannot dispatch envoys to your own court.", false)
        }
        if (state.activeEnvoys.any { it.sourceFactionId == myFacId && it.targetFactionId == targetFactionId }) {
            return DiplomacyOutcome(state, "An envoy is already riding to ${target.name}!", false)
        }

        if (purpose == EnvoyPurpose.DECLARE_WAR) {
            if (getStance(state, myFacId, targetFactionId) == DiplomaticStance.WAR) {
                return DiplomacyOutcome(state, "Already at war with ${target.name}.", false)
            }
            if (state.clan.influence < 10) {
                return DiplomacyOutcome(state, "Need 10 Influence to send a War Declaration Herald.", false)
            }
        } else {
            if (deal.offeredGold > state.playerGold) {
                return DiplomacyOutcome(state, "Treasury holds ${state.playerGold}g; need ${deal.offeredGold}g for this offer.", false)
            }
            if (deal.influenceToSpend > state.clan.influence) {
                return DiplomacyOutcome(state, "Need ${deal.influenceToSpend} Influence for these envoy letters.", false)
            }
            if (purpose == EnvoyPurpose.PROPOSE_PEACE && state.clan.influence < 15) {
                return DiplomacyOutcome(state, "Need 15 Influence to dispatch a Peace Envoy.", false)
            }
            if (purpose == EnvoyPurpose.TREATY_DEAL && deal.pactRequest in setOf(
                    DiplomaticPactRequest.NON_AGGRESSION, DiplomaticPactRequest.TRADE_PACT,
                    DiplomaticPactRequest.ALLIANCE, DiplomaticPactRequest.COALITION
                ) && getStance(state, myFacId, targetFactionId) == DiplomaticStance.WAR
            ) {
                return DiplomacyOutcome(state, "Make Peace before sending a treaty envoy!", false)
            }
        }

        val rulerParty = state.worldParties.firstOrNull {
            it.type == WorldPartyType.LORD &&
                it.factionId == targetFactionId &&
                it.defeatedUntilDay <= state.day &&
                it.totalHealthy > 0 &&
                it.name.contains(target.rulerName, ignoreCase = true)
        }
        val capital = state.settlements.firstOrNull { it.factionId == targetFactionId && it.type != SettlementType.VILLAGE }
            ?: state.settlements.firstOrNull { it.factionId == targetFactionId }
        val (destX, destY) = when {
            rulerParty != null -> rulerParty.x to rulerParty.y
            capital != null -> capital.x to capital.y
            else -> CalradiaNavGraph.clampToNearestLand(WorldCatalog.MAP_WIDTH * 0.5f, WorldCatalog.MAP_HEIGHT * 0.5f)
        }

        val (startX, startY) = CalradiaNavGraph.clampToNearestLand(state.playerX, state.playerY)
        val route = CalradiaNavGraph.findLandRoute(startX, startY, destX, destY)
        val envoySpeed = 128f + (myFac.diplomatSkill * 14f)
        val heraldName = myFac.diplomatName ?: "Royal Herald"
        val envoy = DiplomaticEnvoy(
            id = "env_${state.day}_${targetFactionId}_${Random.nextInt(100, 999)}",
            sourceFactionId = myFacId,
            targetFactionId = targetFactionId,
            targetRulerName = target.rulerName,
            purpose = purpose,
            terms = deal.toTerms(),
            x = startX,
            y = startY,
            targetX = destX,
            targetY = destY,
            speed = envoySpeed,
            routeWaypoints = route,
            dispatchedDay = state.day,
            envoyName = heraldName
        )

        val actionDesc = when (purpose) {
            EnvoyPurpose.DECLARE_WAR -> "War Declaration herald"
            EnvoyPurpose.PROPOSE_PEACE -> "Peace Envoy"
            EnvoyPurpose.TREATY_DEAL -> "${deal.pactRequest.label} envoy"
        }
        val msg = "Dispatched $heraldName ($actionDesc) riding to ${target.rulerName} of ${target.name}!"
        val log = CampaignLogEntry(state.day, msg, LogCategory.POLITICS)
        return DiplomacyOutcome(
            state.copy(
                activeEnvoys = state.activeEnvoys + envoy,
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            msg,
            true
        )
    }

    /**
     * Advances overland Diplomatic Envoys along road waypoints toward their target court/ruler.
     * Upon arrival, delivers an ACCEPTED / REJECTED / COUNTER_OFFER EnvoyResponseOffer.
     */
    fun advanceDiplomaticEnvoys(state: CampaignState, simHours: Float): CampaignState {
        if (state.activeEnvoys.isEmpty() || state.pendingEnvoyResponse != null) return state

        val remainingEnvoys = mutableListOf<DiplomaticEnvoy>()
        var deliveredOffer: EnvoyResponseOffer? = null

        for (envoy in state.activeEnvoys) {
            if (deliveredOffer != null) {
                remainingEnvoys.add(envoy)
                continue
            }
            val target = state.factions.firstOrNull { it.id == envoy.targetFactionId }
            if (target == null) continue

            val rulerParty = state.worldParties.firstOrNull {
                it.type == WorldPartyType.LORD &&
                    it.factionId == envoy.targetFactionId &&
                    it.defeatedUntilDay <= state.day &&
                    it.totalHealthy > 0 &&
                    it.name.contains(target.rulerName, ignoreCase = true)
            }
            val capital = state.settlements.firstOrNull { it.factionId == envoy.targetFactionId && it.type != SettlementType.VILLAGE }
            val destX = rulerParty?.x ?: capital?.x ?: envoy.targetX
            val destY = rulerParty?.y ?: capital?.y ?: envoy.targetY

            var waypoints = envoy.routeWaypoints
            if (hypot(destX - envoy.targetX, destY - envoy.targetY) > 90f) {
                waypoints = CalradiaNavGraph.findLandRoute(envoy.x, envoy.y, destX, destY)
            }

            val goal = waypoints.firstOrNull()
            val gx = goal?.x ?: destX
            val gy = goal?.y ?: destY
            val dx = gx - envoy.x
            val dy = gy - envoy.y
            val distStepGoal = hypot(dx, dy)
            val step = envoy.speed * (simHours / 2.25f)

            val (nx, ny) = if (distStepGoal > 2f) {
                val sx = (dx / distStepGoal) * min(step, distStepGoal)
                val sy = (dy / distStepGoal) * min(step, distStepGoal)
                CalradiaNavGraph.stepLandSafe(envoy.x, envoy.y, sx, sy)
            } else envoy.x to envoy.y

            if (waypoints.isNotEmpty() && hypot(gx - nx, gy - ny) < 24f) {
                waypoints = waypoints.drop(1)
            }

            val distToTarget = hypot(destX - nx, destY - ny)
            if (distToTarget <= 36f) {
                deliveredOffer = buildEnvoyResponseOnArrival(state, envoy, target)
            } else {
                remainingEnvoys.add(
                    envoy.copy(
                        x = nx,
                        y = ny,
                        targetX = destX,
                        targetY = destY,
                        routeWaypoints = waypoints
                    )
                )
            }
        }

        return if (deliveredOffer != null) {
            state.copy(
                activeEnvoys = remainingEnvoys,
                pendingEnvoyResponse = deliveredOffer,
                isPaused = true
            )
        } else {
            state.copy(activeEnvoys = remainingEnvoys)
        }
    }

    private fun buildEnvoyResponseOnArrival(
        state: CampaignState,
        envoy: DiplomaticEnvoy,
        target: Faction
    ): EnvoyResponseOffer {
        val myFacId = envoy.sourceFactionId
        if (envoy.purpose == EnvoyPurpose.DECLARE_WAR) {
            val existingTreaty = getTreaty(state, myFacId, target.id)
            val brokeActivePact = existingTreaty != null && (existingTreaty.truceUntilDay > state.day ||
                existingTreaty.stance in setOf(DiplomaticStance.NON_AGGRESSION, DiplomaticStance.TRADE_PACT, DiplomaticStance.ALLIANCE, DiplomaticStance.COALITION))
            val myPower = realmTotalPower(state, myFacId).toFloat().coerceAtLeast(80f)
            val tPower = realmTotalPower(state, target.id).toFloat().coerceAtLeast(50f)
            val ratio = myPower / tPower

            // Much weaker kingdom may plead with a Tribute Counter-Offer to stave off war!
            if (ratio >= 1.55f && target.treasury >= 900 && !brokeActivePact) {
                val tributeGold = (target.treasury / 3).coerceIn(600, 3400)
                val counterDeal = DiplomaticDealTerms(
                    pactRequestName = DiplomaticPactRequest.NON_AGGRESSION.name,
                    demandedGold = tributeGold,
                    demandedGoldPerDay = 85
                )
                return EnvoyResponseOffer(
                    envoyId = envoy.id,
                    targetFactionId = target.id,
                    targetFactionName = target.name,
                    targetRulerName = target.rulerName,
                    purpose = envoy.purpose,
                    status = EnvoyOutcomeStatus.COUNTER_OFFER,
                    originalTerms = envoy.terms,
                    counterTerms = counterDeal,
                    netScore = 25,
                    acceptanceChancePct = 100,
                    summary = "${target.rulerName} trembles before your war herald and offers ${tributeGold}g + 85g/day tribute for a Non-Aggression Pact instead of war!",
                    reasons = listOf(
                        "Military Supremacy (${String.format(Locale.US, "%.1f", ratio)}x stronger)",
                        "Counter-Plea: ${tributeGold}g indemnity & 85g/day tribute"
                    )
                )
            }

            return EnvoyResponseOffer(
                envoyId = envoy.id,
                targetFactionId = target.id,
                targetFactionName = target.name,
                targetRulerName = target.rulerName,
                purpose = envoy.purpose,
                status = EnvoyOutcomeStatus.ACCEPTED,
                originalTerms = envoy.terms,
                netScore = 100,
                acceptanceChancePct = 100,
                summary = "${envoy.envoyName} delivered your sealed War Ultimatum to ${target.rulerName}. Horns of war sound across ${target.name}!",
                reasons = listOf(
                    "Realm Strength Ratio: ${String.format(Locale.US, "%.1f", ratio)}x",
                    "Formal War Declaration delivered to ${target.rulerName}"
                )
            )
        }

        val deal = envoy.terms.toNegotiationDeal().let { d ->
            if (envoy.purpose == EnvoyPurpose.PROPOSE_PEACE && d.pactRequest == DiplomaticPactRequest.NONE) {
                val trib = calculatePeaceTribute(state, myFacId, target.id)
                d.copy(
                    pactRequest = DiplomaticPactRequest.PEACE,
                    offeredGoldPerDay = if (trib > 0) trib else 0,
                    demandedGoldPerDay = if (trib < 0) -trib else 0
                )
            } else d
        }
        val eval = evaluateNegotiationDeal(state, target.id, deal)
        val reasonList = eval.reasons.map { "${it.first}: ${if (it.second >= 0) "+${it.second}" else "${it.second}"}" }

        if (eval.accepted) {
            return EnvoyResponseOffer(
                envoyId = envoy.id,
                targetFactionId = target.id,
                targetFactionName = target.name,
                targetRulerName = target.rulerName,
                purpose = envoy.purpose,
                status = EnvoyOutcomeStatus.ACCEPTED,
                originalTerms = deal.toTerms(),
                netScore = eval.netScore,
                acceptanceChancePct = eval.acceptanceChancePercent,
                summary = "${target.rulerName} received ${envoy.envoyName} and agreed to sign ${deal.pactRequest.label} (${eval.acceptanceChancePercent}% acceptance).",
                reasons = reasonList
            )
        }

        // Near-miss (-42..-1) OR Peace offer -> AI Ruler proposes realistic Counter-Terms!
        if (eval.netScore >= -42 || envoy.purpose == EnvoyPurpose.PROPOSE_PEACE) {
            val gap = (-eval.netScore).coerceAtLeast(6) + 4
            var counter = deal
            if (counter.demandedGold > 0) {
                val cut = minOf(counter.demandedGold, gap * 250)
                counter = counter.copy(demandedGold = counter.demandedGold - cut)
            }
            val reEval1 = evaluateNegotiationDeal(state, target.id, counter)
            if (!reEval1.accepted) {
                val addGold = ((-reEval1.netScore + 4) * 280).coerceIn(300, 6500)
                val addDaily = if (addGold > state.playerGold) {
                    ((-reEval1.netScore + 4) * 22).coerceIn(45, 320)
                } else 0
                counter = if (addDaily > 0) {
                    counter.copy(offeredGoldPerDay = counter.offeredGoldPerDay + addDaily)
                } else {
                    counter.copy(offeredGold = counter.offeredGold + addGold)
                }
            }
            val finalCounterEval = evaluateNegotiationDeal(state, target.id, counter)
            val counterSummary = buildString {
                append("${target.rulerName} refused your initial terms (${eval.acceptanceChancePercent}%), but sent counter-terms: ")
                if (counter.offeredGold > deal.offeredGold) append("pay ${counter.offeredGold}g ")
                if (counter.offeredGoldPerDay > deal.offeredGoldPerDay) append("tribute ${counter.offeredGoldPerDay}g/day ")
                if (counter.demandedGold < deal.demandedGold) append("reduce indemnity to ${counter.demandedGold}g ")
                append("for ${counter.pactRequest.label}.")
            }
            return EnvoyResponseOffer(
                envoyId = envoy.id,
                targetFactionId = target.id,
                targetFactionName = target.name,
                targetRulerName = target.rulerName,
                purpose = envoy.purpose,
                status = EnvoyOutcomeStatus.COUNTER_OFFER,
                originalTerms = deal.toTerms(),
                counterTerms = counter.toTerms(),
                netScore = finalCounterEval.netScore,
                acceptanceChancePct = eval.acceptanceChancePercent,
                summary = counterSummary,
                reasons = reasonList
            )
        }

        return EnvoyResponseOffer(
            envoyId = envoy.id,
            targetFactionId = target.id,
            targetFactionName = target.name,
            targetRulerName = target.rulerName,
            purpose = envoy.purpose,
            status = EnvoyOutcomeStatus.REJECTED,
            originalTerms = deal.toTerms(),
            netScore = eval.netScore,
            acceptanceChancePct = eval.acceptanceChancePercent,
            summary = "${target.rulerName} flatly rejected ${envoy.envoyName}'s proposals (${eval.acceptanceChancePercent}% odds).",
            reasons = reasonList
        )
    }

    fun resolveEnvoyResponse(state: CampaignState, accept: Boolean): DiplomacyOutcome {
        val offer = state.pendingEnvoyResponse
            ?: return DiplomacyOutcome(state, "No awaiting envoy response.", false)
        val cleared = state.copy(pendingEnvoyResponse = null)

        return when (offer.purpose) {
            EnvoyPurpose.DECLARE_WAR -> {
                if (offer.status == EnvoyOutcomeStatus.COUNTER_OFFER && accept && offer.counterTerms != null) {
                    executeNegotiationDeal(cleared, offer.targetFactionId, offer.counterTerms.toNegotiationDeal())
                } else if (offer.status == EnvoyOutcomeStatus.COUNTER_OFFER && !accept) {
                    declareWar(cleared, offer.targetFactionId)
                } else {
                    declareWar(cleared, offer.targetFactionId)
                }
            }
            EnvoyPurpose.PROPOSE_PEACE, EnvoyPurpose.TREATY_DEAL -> {
                when (offer.status) {
                    EnvoyOutcomeStatus.ACCEPTED -> {
                        if (accept) {
                            executeNegotiationDeal(cleared, offer.targetFactionId, offer.originalTerms.toNegotiationDeal())
                        } else {
                            val msg = "You recalled ${offer.targetFactionName}'s accord without signing."
                            DiplomacyOutcome(
                                cleared.copy(chronicle = (listOf(CampaignLogEntry(cleared.day, msg, LogCategory.POLITICS)) + cleared.chronicle).take(40)),
                                msg,
                                true
                            )
                        }
                    }
                    EnvoyOutcomeStatus.COUNTER_OFFER -> {
                        if (accept && offer.counterTerms != null) {
                            val counterDeal = offer.counterTerms.toNegotiationDeal()
                            if (counterDeal.offeredGold > cleared.playerGold) {
                                DiplomacyOutcome(cleared, "Need ${counterDeal.offeredGold}g in purse to accept ${offer.targetRulerName}'s counter-terms.", false)
                            } else {
                                executeNegotiationDeal(cleared, offer.targetFactionId, counterDeal)
                            }
                        } else if (!accept && offer.originalTerms.toNegotiationDeal().pactRequest in setOf(
                                DiplomaticPactRequest.THREATEN_FIEF, DiplomaticPactRequest.THREATEN_VASSAL
                            )
                        ) {
                            declareWar(cleared, offer.targetFactionId)
                        } else {
                            val msg = "Declined ${offer.targetRulerName}'s counter-offer; envoys returned."
                            DiplomacyOutcome(
                                cleared.copy(chronicle = (listOf(CampaignLogEntry(cleared.day, msg, LogCategory.POLITICS)) + cleared.chronicle).take(40)),
                                msg,
                                true
                            )
                        }
                    }
                    EnvoyOutcomeStatus.REJECTED -> {
                        val orig = offer.originalTerms.toNegotiationDeal()
                        if (accept && orig.pactRequest in setOf(DiplomaticPactRequest.THREATEN_FIEF, DiplomaticPactRequest.THREATEN_VASSAL)) {
                            declareWar(cleared, offer.targetFactionId)
                        } else {
                            val msg = "${offer.targetRulerName} rejected the diplomatic mission."
                            DiplomacyOutcome(
                                cleared.copy(chronicle = (listOf(CampaignLogEntry(cleared.day, msg, LogCategory.POLITICS)) + cleared.chronicle).take(40)),
                                msg,
                                false
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Medieval Sovereign Counsel: non-ruler vassals/mercenaries petition their Faction Leader in person
     * to shift royal war/peace/treaty policy based on kinship, patronage, merit, marshal office, CB, and personality.
     */
    fun evaluateSovereignPersuasion(
        state: CampaignState,
        sovereignNoble: NoblePerson,
        targetFactionId: String,
        intent: SovereignPolicyIntent,
        giftGold: Int = 0
    ): SovereignPersuasionReport {
        val myFacId = state.clan.allegianceFactionId
        val myFac = state.factions.firstOrNull { it.id == myFacId }
        val target = state.factions.firstOrNull { it.id == targetFactionId }
        val infCost = 20

        val stance = if (myFacId != null) getStance(state, myFacId, targetFactionId) else DiplomaticStance.NEUTRAL
        val blocker = when {
            myFacId == null || myFac == null -> "Swear fealty to a Kingdom first to counsel its Sovereign."
            state.clan.allegianceType == AllegianceType.RULER -> "You are Sovereign Ruler—send Royal Envoys directly from Diplomacy."
            !sovereignNoble.isRuler || sovereignNoble.factionId != myFacId -> "${sovereignNoble.name} is not your Faction Leader."
            target == null || target.id == myFacId -> "Choose another foreign kingdom."
            intent == SovereignPolicyIntent.URGE_WAR && stance == DiplomaticStance.WAR -> "Already at war with ${target.name}."
            intent == SovereignPolicyIntent.URGE_PEACE && stance != DiplomaticStance.WAR -> "Not currently at war with ${target.name}."
            intent == SovereignPolicyIntent.URGE_PACT && stance == DiplomaticStance.WAR -> "Must end the war with ${target.name} before seeking a pact."
            intent == SovereignPolicyIntent.URGE_PACT && stance in setOf(DiplomaticStance.ALLIANCE, DiplomaticStance.COALITION) ->
                "Already allied with ${target.name}."
            state.clan.influence < infCost -> "Need $infCost Influence to sway the Royal Council."
            giftGold > state.playerGold -> "Insufficient Denars for Crown treasury gift."
            else -> null
        }

        val factors = mutableListOf<Pair<String, Int>>()
        var score = 26
        factors += "Base Crown Caution" to 26

        val isKin = sovereignNoble.spouseNobleId == "PLAYER_HERO" ||
            state.nobles.any { it.id == sovereignNoble.parentNobleId && it.spouseNobleId == "PLAYER_HERO" } ||
            state.nobles.any { it.parentNobleId == sovereignNoble.id && it.spouseNobleId == "PLAYER_HERO" }
        if (isKin) {
            factors += "Royal Marriage & Kinship Tie" to 20
            score += 20
        }

        val favorMod = (sovereignNoble.favorWithPlayer / 2).coerceIn(-25, 35)
        if (favorMod != 0) {
            factors += "Sovereign's Personal Favor (${sovereignNoble.favorWithPlayer})" to favorMod
            score += favorMod
        }

        val isMarshal = myFac?.chiefOfWarId == "PLAYER"
        val meritMod = (state.clan.vassalMerit / 7).coerceIn(0, 20) + if (isMarshal) 14 else 0
        if (meritMod > 0) {
            factors += (if (isMarshal) "Chief of War & Vassal Merit" else "Vassal Merit (${state.clan.vassalMerit})") to meritMod
            score += meritMod
        }

        val patronSum = (myFac?.patronContributions?.get(state.clan.clanName) ?: 0) + giftGold
        val patronMod = (patronSum / 320).coerceIn(0, 18)
        if (patronMod > 0) {
            factors += "Crown Treasury Patronage" to patronMod
            score += patronMod
        }

        val charmBonus = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.CHARM) / 10 + state.hero.charisma * 2
        factors += "Hero Charm & Oratory" to charmBonus
        score += charmBonus

        if (myFac != null && target != null) {
            val myPower = realmTotalPower(state, myFac.id).toFloat().coerceAtLeast(60f)
            val tPower = realmTotalPower(state, target.id).toFloat().coerceAtLeast(60f)
            val ratio = myPower / tPower
            val targetRel = state.clan.relationWithFactions[target.id] ?: 0
            when (intent) {
                SovereignPolicyIntent.URGE_WAR -> {
                    if (ratio >= 1.15f) {
                        factors += "Realm Military Advantage (${String.format(Locale.US, "%.1f", ratio)}x)" to 12
                        score += 12
                    } else if (ratio < 0.8f) {
                        factors += "Target Too Strong (${String.format(Locale.US, "%.1f", ratio)}x)" to -10
                        score -= 10
                    }
                    if (targetRel <= -15) {
                        factors += "Hostile Rivalry ($targetRel)" to 8
                        score += 8
                    }
                    val persMod = when (sovereignNoble.personality) {
                        NoblePersonality.MARTIAL, NoblePersonality.CRUEL -> 12
                        NoblePersonality.UPSTANDING -> if (targetRel <= -15) 6 else 0
                        else -> if (ratio >= 1.25f) 8 else -4
                    }
                    factors += "${sovereignNoble.personality.label} Temperament" to persMod
                    score += persMod
                }
                SovereignPolicyIntent.URGE_PEACE -> {
                    val exhMod = (myFac.warExhaustion / 2).coerceIn(0, 26)
                    factors += "Realm War Exhaustion (${myFac.warExhaustion}%)" to exhMod
                    score += exhMod
                    val multiWarMod = if (myFac.warsWith.size >= 2) 14 else 0
                    if (multiWarMod > 0) {
                        factors += "Multi-Front Strain" to multiWarMod
                        score += multiWarMod
                    }
                    val persMod = when (sovereignNoble.personality) {
                        NoblePersonality.UPSTANDING, NoblePersonality.CALCULATING -> 10
                        NoblePersonality.CRUEL -> -8
                        else -> 0
                    }
                    if (persMod != 0) {
                        factors += "${sovereignNoble.personality.label} Temperament" to persMod
                        score += persMod
                    }
                }
                SovereignPolicyIntent.URGE_PACT -> {
                    val commonFoes = myFac.warsWith.count { it in target.warsWith }
                    if (commonFoes > 0) {
                        val cfPts = commonFoes * 14
                        factors += "Common Foes ($commonFoes)" to cfPts
                        score += cfPts
                    }
                    val persMod = if (sovereignNoble.personality in setOf(NoblePersonality.UPSTANDING, NoblePersonality.CALCULATING)) 10 else 0
                    if (persMod > 0) {
                        factors += "${sovereignNoble.personality.label} Statesmanship" to persMod
                        score += persMod
                    }
                }
            }
        }

        val chancePct = score.coerceIn(12, 95)
        val summary = when {
            blocker != null -> blocker
            chancePct >= 70 -> "${sovereignNoble.name} listens intently—strong council backing (${chancePct}% odds)."
            chancePct >= 45 -> "${sovereignNoble.name} weighs your counsel carefully (${chancePct}% odds)."
            else -> "${sovereignNoble.name} resists this course (${chancePct}% odds). Build Favor, Patronage, or Military Strength."
        }
        return SovereignPersuasionReport(
            chancePct = chancePct,
            influenceCost = infCost,
            goldGiftSuggested = if (chancePct < 60) 600 else 0,
            factors = factors,
            blocker = blocker,
            summary = summary
        )
    }

    fun persuadeSovereignPolicy(
        state: CampaignState,
        sovereignNobleId: String,
        targetFactionId: String,
        intent: SovereignPolicyIntent,
        giftGold: Int = 0,
        forcedRoll: Int? = null
    ): DiplomacyOutcome {
        val sovereign = state.nobles.firstOrNull { it.id == sovereignNobleId && it.alive }
            ?: return DiplomacyOutcome(state, "Sovereign not found.", false)
        val report = evaluateSovereignPersuasion(state, sovereign, targetFactionId, intent, giftGold)
        if (report.blocker != null) {
            return DiplomacyOutcome(state, report.blocker, false)
        }
        val myFacId = state.clan.allegianceFactionId ?: return DiplomacyOutcome(state, "No allegiance faction.", false)
        val target = state.factions.firstOrNull { it.id == targetFactionId }
            ?: return DiplomacyOutcome(state, "Target realm missing.", false)

        val cleanGift = giftGold.coerceIn(0, state.playerGold)
        var working = state.copy(
            playerGold = state.playerGold - cleanGift,
            factions = if (cleanGift > 0) {
                state.factions.map { f ->
                    if (f.id == myFacId) {
                        val patrons = f.patronContributions.toMutableMap()
                        patrons[state.clan.clanName] = (patrons[state.clan.clanName] ?: 0) + cleanGift
                        f.copy(treasury = f.treasury + cleanGift, patronContributions = patrons)
                    } else f
                }
            } else state.factions,
            clan = state.clan.copy(influence = (state.clan.influence - report.influenceCost).coerceAtLeast(0))
        )

        val roll = forcedRoll ?: Random.nextInt(100)
        if (roll >= report.chancePct) {
            val failMsg = "${sovereign.name} heard your counsel but declined (${report.chancePct}% odds)."
            return DiplomacyOutcome(
                BannerlordProgressionEngine.grantSkillXp(working, BannerSkill.CHARM, 25),
                failMsg,
                false
            )
        }

        // Sovereign adopts the player's policy!
        val nextFactions = working.factions.toMutableList()
        val nextTreaties = working.treaties.toMutableList()
        var msg = ""
        when (intent) {
            SovereignPolicyIntent.URGE_WAR -> {
                for (i in nextFactions.indices) {
                    val f = nextFactions[i]
                    if (f.id == myFacId) nextFactions[i] = f.copy(warsWith = (f.warsWith + targetFactionId).distinct())
                    else if (f.id == targetFactionId) nextFactions[i] = f.copy(warsWith = (f.warsWith + myFacId).distinct())
                }
                nextTreaties.removeAll { it.involves(myFacId, targetFactionId) }
                nextTreaties.add(DiplomaticTreaty(myFacId, targetFactionId, DiplomaticStance.WAR, signedDay = working.day))
                msg = "${sovereign.name} heeded your war counsel and proclaimed War against ${target.name}!"
            }
            SovereignPolicyIntent.URGE_PEACE -> {
                for (i in nextFactions.indices) {
                    val f = nextFactions[i]
                    if (f.id == myFacId) nextFactions[i] = f.copy(warsWith = f.warsWith - targetFactionId, warExhaustion = (f.warExhaustion - 18).coerceAtLeast(0))
                    else if (f.id == targetFactionId) nextFactions[i] = f.copy(warsWith = f.warsWith - myFacId, warExhaustion = (f.warExhaustion - 18).coerceAtLeast(0))
                }
                nextTreaties.removeAll { it.involves(myFacId, targetFactionId) }
                nextTreaties.add(DiplomaticTreaty(myFacId, targetFactionId, DiplomaticStance.NON_AGGRESSION, signedDay = working.day, truceUntilDay = working.day + 14))
                msg = "${sovereign.name} accepted your counsel and sealed Peace with ${target.name}!"
            }
            SovereignPolicyIntent.URGE_PACT -> {
                val cur = getStance(working, myFacId, targetFactionId)
                val newStance = if (cur == DiplomaticStance.TRADE_PACT) DiplomaticStance.ALLIANCE else DiplomaticStance.TRADE_PACT
                nextTreaties.removeAll { it.involves(myFacId, targetFactionId) }
                nextTreaties.add(DiplomaticTreaty(myFacId, targetFactionId, newStance, signedDay = working.day, truceUntilDay = working.day + 20))
                msg = "${sovereign.name} acted upon your counsel and ratified a ${newStance.label} with ${target.name}!"
            }
        }

        val updatedNobles = working.nobles.map { n ->
            if (n.id == sovereign.id) n.copy(favorWithPlayer = (n.favorWithPlayer + 6).coerceAtMost(100)) else n
        }
        val log = CampaignLogEntry(working.day, "COUNCIL COUNSEL: $msg", LogCategory.POLITICS)
        var outState = working.copy(
            factions = nextFactions,
            treaties = nextTreaties,
            nobles = updatedNobles,
            clan = working.clan.copy(vassalMerit = working.clan.vassalMerit + 6),
            hero = working.hero.copy(fame = working.hero.fame + 10),
            chronicle = (listOf(log) + working.chronicle).take(40)
        )
        outState = BannerlordProgressionEngine.grantSkillXp(outState, BannerSkill.CHARM, 65)
        return DiplomacyOutcome(outState, msg, true)
    }
}
