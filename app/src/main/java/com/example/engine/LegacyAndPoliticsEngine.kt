package com.example.engine

import com.example.data.WorldCatalog
import com.example.model.*
import kotlin.math.roundToInt
import kotlin.random.Random

object LegacyAndPoliticsEngine {

    const val DAYS_PER_YEAR = 84

    data class Outcome(
        val state: CampaignState,
        val message: String,
        val success: Boolean
    )

    fun giftNoble(state: CampaignState, nobleId: String, gold: Int): Outcome {
        if (state.playerGold < gold) {
            return Outcome(state, "Need $gold Denars for a gift.", false)
        }
        val noble = state.nobles.firstOrNull { it.id == nobleId && it.alive }
            ?: return Outcome(state, "Noble not found.", false)
        val charmMult = if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_chm_likable")) 1.25f else 1f
        val baseGain = (gold / 55) + 2 + BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.CHARM) / 20
        val gain = (baseGain * charmMult).roundToInt().coerceAtLeast(2)
        val nextFavor = (noble.favorWithPlayer + gain).coerceIn(-100, 100)

        val nextNobles = state.nobles.map {
            if (it.id == nobleId) it.copy(favorWithPlayer = nextFavor) else it
        }
        val facRelMap = state.clan.relationWithFactions.toMutableMap()
        facRelMap[noble.factionId] = ((facRelMap[noble.factionId] ?: 0) + gain / 2).coerceIn(-100, 100)

        val log = CampaignLogEntry(
            state.day,
            "Gifted ${gold}g to ${noble.title} ${noble.name} (+$gain Favor, now $nextFavor).",
            LogCategory.POLITICS
        )
        var next = state.copy(
            playerGold = state.playerGold - gold,
            nobles = nextNobles,
            clan = state.clan.copy(relationWithFactions = facRelMap),
            hero = state.hero.copy(fame = state.hero.fame + 3),
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
        next = BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.CHARM, 38)
        return Outcome(next, "${noble.title} ${noble.name} appreciates your gift (+$gain Favor, total $nextFavor).", true)
    }

    /**
     * Live acceptance odds calculator for Marriage Proposals (Bannerlord + Dowry 1..20,000 + Favor).
     */
    fun marriageAcceptanceChance(
        state: CampaignState,
        target: NoblePerson,
        parent: NoblePerson?,
        dowryGold: Int,
        transferMode: MarriageTransferMode
    ): Int {
        val clampedDowry = dowryGold.coerceIn(1, 20000)
        val effectiveFavor = maxOf(target.favorWithPlayer, parent?.favorWithPlayer ?: 0)
        val charm = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.CHARM)
        val suitorBonus = if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_chm_suitor")) 15 else 0
        val rulerMod = if (target.id == "nob_fac_empire_ruler") -12 else if (target.isRuler) -15 else 0
        val dowryTerm = if (transferMode == MarriageTransferMode.JOIN_PLAYER_CLAN) {
            (kotlin.math.ln(clampedDowry.toDouble() + 1.0) * 5.8).roundToInt()
        } else {
            // Receiving dowry: small request is neutral, demanding up to 20,000g reduces odds unless Favor/Fame compensate
            -((clampedDowry - 1000).coerceAtLeast(0) / 360) + 18
        }
        val favorTerm = (effectiveFavor * 1.15f).roundToInt() + if (effectiveFavor >= 30) 15 else 0
        val raw = 28 + favorTerm + dowryTerm + (charm / 3) + (state.hero.fame / 35) + suitorBonus + rulerMod
        return raw.coerceIn(5, 100)
    }

    /**
     * Propose marriage for Self OR an adult unmarried child/clan member, with opposite-sex rule,
     * 1 living spouse limit, widowed remarriage, Dowry (1..20,000), and Join vs Marry-Off mode.
     */
    fun proposeMarriage(state: CampaignState, targetNobleId: String): Outcome =
        proposeMarriage(
            state = state,
            targetNobleId = targetNobleId,
            dowryGold = 1500,
            subjectId = "HERO",
            transferMode = MarriageTransferMode.JOIN_PLAYER_CLAN
        )

    fun proposeMarriage(
        state: CampaignState,
        targetNobleId: String,
        dowryGold: Int = 1500,
        subjectId: String = "HERO",
        transferMode: MarriageTransferMode = MarriageTransferMode.JOIN_PLAYER_CLAN
    ): Outcome {
        val clampedDowry = dowryGold.coerceIn(1, 20000)
        val target = state.nobles.firstOrNull { it.id == targetNobleId && it.alive }
            ?: return Outcome(state, "Noble not found.", false)
        val isRhagaea = target.id == "nob_fac_empire_ruler"

        val subjectIsHero = subjectId == "HERO"
        val childSubject = if (!subjectIsHero) state.clan.children.firstOrNull { it.id == subjectId } else null

        if (subjectIsHero) {
            if (state.clan.spouse != null) {
                return Outcome(state, "Only one spouse is allowed — you are already wed to ${state.clan.spouse.name}.", false)
            }
        } else {
            if (childSubject == null) {
                return Outcome(state, "Selected clan member not found.", false)
            }
            if (childSubject.age < 18) {
                return Outcome(state, "${childSubject.name} must reach adulthood (18+) before wedlock.", false)
            }
            if (childSubject.traitTag.startsWith("Wed ", ignoreCase = true)) {
                return Outcome(state, "${childSubject.name} is already wed.", false)
            }
        }

        val subjectName = if (subjectIsHero) state.hero.name else childSubject!!.name
        val subjectIsFemale = if (subjectIsHero) state.hero.isFemale else childSubject!!.isFemale

        if (subjectIsFemale == target.isFemale) {
            return Outcome(state, "Marriage may only take place between a man and a woman.", false)
        }
        if (target.spouseNobleId != null) {
            return Outcome(state, "${target.name} is already married.", false)
        }
        if (target.age < 18 || (!target.isEligibleForMarriage && !target.isWidowed && !isRhagaea)) {
            return Outcome(state, "${target.name} is not eligible for marriage.", false)
        }

        val parent = target.parentNobleId?.let { pid -> state.nobles.firstOrNull { it.id == pid && it.alive } }
        val effectiveFavor = maxOf(target.favorWithPlayer, parent?.favorWithPlayer ?: 0)
        if (effectiveFavor < -15) {
            return Outcome(
                state,
                "${target.name}'s house refuses parley at $effectiveFavor Favor. Improve relations first!",
                false
            )
        }
        if (transferMode == MarriageTransferMode.JOIN_PLAYER_CLAN && state.playerGold < clampedDowry) {
            return Outcome(state, "Need $clampedDowry Denars to pay the agreed dowry.", false)
        }

        val chance = marriageAcceptanceChance(state, target, parent, clampedDowry, transferMode)
        if (Random.nextInt(100) >= chance) {
            val consolationCost = if (transferMode == MarriageTransferMode.JOIN_PLAYER_CLAN) {
                minOf(250, clampedDowry / 2)
            } else 0
            return Outcome(
                state.copy(playerGold = (state.playerGold - consolationCost).coerceAtLeast(0)),
                "${parent?.name ?: target.name} politely declined the match (${chance}% odds). Increase Favor or adjust dowry!",
                false
            )
        }

        val goldDelta = if (transferMode == MarriageTransferMode.JOIN_PLAYER_CLAN) -clampedDowry else clampedDowry
        var next = completeMarriageMatch(
            state = state,
            subjectId = subjectId,
            subjectName = subjectName,
            childSubject = childSubject,
            target = target,
            parent = parent,
            goldDelta = goldDelta,
            transferMode = transferMode
        )

        if (isRhagaea && transferMode == MarriageTransferMode.JOIN_PLAYER_CLAN && subjectIsHero) {
            next = next.copy(pendingRhagaeaLeadershipChoice = true)
        } else if (target.isRuler && transferMode == MarriageTransferMode.JOIN_PLAYER_CLAN) {
            next = triggerRulerSuccessionElection(
                next,
                target.factionId,
                target.name,
                "Wed into ${state.clan.clanName}"
            )
        }

        val weddingMsg = "$subjectName and ${target.name} are married at the Church."
        return Outcome(next, weddingMsg, true)
    }

    fun resolveRhagaeaLeadershipChoice(state: CampaignState, assumeLeadership: Boolean): Outcome {
        if (!state.pendingRhagaeaLeadershipChoice) {
            return Outcome(state, "No imperial succession choice pending.", false)
        }
        val facId = "fac_empire"
        val logs = state.chronicle.toMutableList()
        val nextNobles = state.nobles.map { n ->
            if (n.id == "nob_fac_empire_ruler") {
                if (assumeLeadership) n.copy(isRuler = false, title = "Empress Consort")
                else n.copy(isRuler = true, title = "Empress")
            } else n
        }
        val nextFactions = state.factions.map { f ->
            if (f.id == facId) {
                if (assumeLeadership) f.copy(rulerName = state.hero.name) else f
            } else f
        }
        val nextClan = if (assumeLeadership) {
            state.clan.copy(
                allegianceFactionId = facId,
                allegianceType = AllegianceType.RULER,
                renown = state.clan.renown + 55,
                influence = state.clan.influence + 40
            )
        } else {
            val newType = if (state.clan.allegianceFactionId == null) AllegianceType.VASSAL else state.clan.allegianceType
            val newFac = state.clan.allegianceFactionId ?: facId
            state.clan.copy(
                allegianceFactionId = newFac,
                allegianceType = newType,
                renown = state.clan.renown + 35,
                influence = state.clan.influence + 25
            )
        }
        val msg = if (assumeLeadership) {
            "IMPERIAL CORONATION! ${state.hero.name} ascended the throne of the Southern Empire alongside Empress Rhagaea!"
        } else {
            "IMPERIAL CONSORT! Empress Rhagaea retains the Southern Empire throne with ${state.hero.name} at her side!"
        }
        logs.add(0, CampaignLogEntry(state.day, msg, LogCategory.POLITICS))
        return Outcome(
            state.copy(
                nobles = nextNobles,
                factions = nextFactions,
                clan = nextClan,
                hero = state.hero.copy(fame = state.hero.fame + if (assumeLeadership) 50 else 30),
                pendingRhagaeaLeadershipChoice = false,
                chronicle = logs.take(40)
            ),
            msg,
            true
        )
    }

    private fun completeMarriageMatch(
        state: CampaignState,
        subjectId: String,
        subjectName: String,
        childSubject: HeirMember?,
        target: NoblePerson,
        parent: NoblePerson?,
        goldDelta: Int,
        transferMode: MarriageTransferMode
    ): CampaignState {
        val playerFacId = state.clan.allegianceFactionId
        val nextNobles = state.nobles.map { n ->
            when (n.id) {
                target.id -> n.copy(
                    isEligibleForMarriage = false,
                    isWidowed = false,
                    spouseNobleId = if (subjectId == "HERO") "PLAYER_HERO" else subjectId,
                    factionId = if (transferMode == MarriageTransferMode.JOIN_PLAYER_CLAN && playerFacId != null && !n.isRuler) playerFacId else n.factionId,
                    favorWithPlayer = (n.favorWithPlayer + 30).coerceAtMost(100)
                )
                parent?.id -> n.copy(favorWithPlayer = (n.favorWithPlayer + 20).coerceAtMost(100))
                else -> n
            }
        }

        val updatedClan = if (subjectId == "HERO") {
            val spouseMember = HeirMember(
                id = "heir_spouse_${target.id}",
                name = target.name,
                relation = "Spouse",
                culture = target.culture,
                age = target.age,
                isFemale = target.isFemale,
                vigor = target.prowess,
                control = 3,
                endurance = 3,
                cunning = 3,
                social = target.charisma,
                intelligence = 3,
                attackBonus = 24 + target.prowess * 3,
                armorBonus = 22
            )
            state.clan.copy(spouse = spouseMember)
        } else {
            val updatedChildren = if (transferMode == MarriageTransferMode.MARRY_OFF_TO_TARGET_CLAN) {
                state.clan.children.filterNot { it.id == subjectId }
            } else {
                state.clan.children.map { ch ->
                    if (ch.id == subjectId) {
                        ch.copy(
                            relation = "${ch.relation} (${target.clanName})",
                            traitTag = "Wed to ${target.name}"
                        )
                    } else ch
                }
            }
            state.clan.copy(children = updatedChildren)
        }

        val facRelMap = updatedClan.relationWithFactions.toMutableMap()
        facRelMap[target.factionId] = ((facRelMap[target.factionId] ?: 0) + 20).coerceIn(-100, 100)

        val weddingMsg = "$subjectName and ${target.name} are married at the Church."
        val log = CampaignLogEntry(state.day, weddingMsg, LogCategory.CLAN)
        val next = state.copy(
            playerGold = (state.playerGold + goldDelta).coerceAtLeast(0),
            nobles = nextNobles,
            clan = updatedClan.copy(
                renown = updatedClan.renown + 35,
                relationWithFactions = facRelMap
            ),
            hero = state.hero.copy(fame = state.hero.fame + 35),
            pendingMarriageProposal = null,
            lastWeddingMessage = weddingMsg,
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
        return BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.CHARM, 85)
    }

    fun acceptIncomingMarriageProposal(state: CampaignState): Outcome {
        if (state.clan.spouse != null) {
            return Outcome(
                state.copy(pendingMarriageProposal = null),
                "Only one spouse is allowed — declined because you are already married.",
                false
            )
        }
        val prop = state.pendingMarriageProposal ?: return Outcome(state, "No active proposal.", false)
        val target = state.nobles.firstOrNull {
            it.id == prop.proposerNobleId && it.alive && it.spouseNobleId == null && it.isFemale != state.hero.isFemale
        } ?: return Outcome(state.copy(pendingMarriageProposal = null), "${prop.proposerName} is no longer available.", false)
        val parent = target.parentNobleId?.let { pid -> state.nobles.firstOrNull { it.id == pid && it.alive } }
        val wedState = completeMarriageMatch(
            state = state,
            subjectId = "HERO",
            subjectName = state.hero.name,
            childSubject = null,
            target = target,
            parent = parent,
            goldDelta = prop.dowryOffered.coerceIn(1, 20000),
            transferMode = MarriageTransferMode.JOIN_PLAYER_CLAN
        )
        return Outcome(wedState, "${state.hero.name} and ${target.name} are married at the Church.", true)
    }

    fun declineIncomingMarriageProposal(state: CampaignState): CampaignState {
        val prop = state.pendingMarriageProposal ?: return state
        val log = CampaignLogEntry(state.day, "You politely declined ${prop.proposerTitle} ${prop.proposerName}'s marriage proposal.", LogCategory.CLAN)
        return state.copy(
            pendingMarriageProposal = null,
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
    }

    fun dismissWeddingAnnouncement(state: CampaignState): CampaignState =
        state.copy(lastWeddingMessage = null)

    /**
     * Persuade an AI Warchief to defect into the Player's Kingdom using personal Favor & Loyalty!
     */
    fun persuadeNobleToDefect(state: CampaignState, nobleId: String): Outcome {
        val myFacId = state.clan.allegianceFactionId
        if (state.clan.allegianceType != AllegianceType.RULER || myFacId == null) {
            return Outcome(state, "Proclaim your own Kingdom first before recruiting rival Warchiefs.", false)
        }
        val noble = state.nobles.firstOrNull { it.id == nobleId && it.alive }
            ?: return Outcome(state, "Warchief not found.", false)
        if (noble.factionId == myFacId) {
            return Outcome(state, "${noble.name} already serves your crown.", false)
        }
        if (noble.isRuler) {
            return Outcome(state, "A reigning Sovereign will never bend the knee cleanly—defeat their realm!", false)
        }
        if (noble.favorWithPlayer < 12) {
            return Outcome(state, "Need +12 Favor with ${noble.name} first (currently ${noble.favorWithPlayer}).", false)
        }
        val bribe = 2200
        if (state.playerGold < bribe || state.clan.influence < 25) {
            return Outcome(state, "Requires $bribe Denars and 25 Influence.", false)
        }
        val chance = (42 + noble.favorWithPlayer + (100 - noble.loyaltyToRuler) / 2 + state.hero.charisma * 4).coerceIn(20, 96)
        if (Random.nextInt(100) >= chance) {
            return Outcome(
                state.copy(clan = state.clan.copy(influence = state.clan.influence - 10)),
                "${noble.name} remained loyal to their Liege (${chance}% chance). Raise Favor or lower their loyalty!",
                false
            )
        }

        val oldFacId = noble.factionId
        val nextNobles = state.nobles.map { n ->
            if (n.id == nobleId) n.copy(factionId = myFacId, loyaltyToRuler = 78, favorWithPlayer = (n.favorWithPlayer + 15).coerceAtMost(100))
            else n
        }
        val nextParties = state.worldParties.map { p ->
            if (p.id == noble.partyId || (p.factionId == oldFacId && p.name.contains(noble.name.split(" ").last()))) {
                p.copy(factionId = myFacId)
            } else p
        }
        val nextSettlements = state.settlements.map { s ->
            if (s.id == noble.homeSettlementId && s.factionId == oldFacId) {
                s.copy(factionId = myFacId, ownerName = noble.name)
            } else s
        }
        val nextFactions = state.factions.map { f ->
            when (f.id) {
                myFacId -> f.copy(nobleClansCount = f.nobleClansCount + 1)
                oldFacId -> f.copy(nobleClansCount = (f.nobleClansCount - 1).coerceAtLeast(1))
                else -> f
            }
        }
        val log = CampaignLogEntry(state.day, "DEFECTION! ${noble.title} ${noble.name} swore allegiance to ${state.hero.name}'s Kingdom!", LogCategory.POLITICS)
        var next = state.copy(
            playerGold = state.playerGold - bribe,
            nobles = nextNobles,
            worldParties = nextParties,
            settlements = nextSettlements,
            factions = nextFactions,
            clan = state.clan.copy(influence = state.clan.influence - 25, renown = state.clan.renown + 20),
            hero = state.hero.copy(fame = state.hero.fame + 22),
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
        next = BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.CHARM, 75)
        return Outcome(next, "${noble.name} defected to your Kingdom with their warband!", true)
    }

    /**
     * Spend intimate time with married spouse: raises household morale and rolls conception for pregnancy.
     */
    fun spendIntimateTimeWithSpouse(state: CampaignState): Outcome {
        val spouse = state.clan.spouse
            ?: return Outcome(state, "You are not yet married.", false)
        if (state.clan.spousePregnant) {
            val daysLeft = (state.clan.pregnancyDueDay - state.day).coerceAtLeast(1)
            return Outcome(
                state,
                "${spouse.name} is already expecting a child (~$daysLeft days remaining).",
                false
            )
        }
        if (state.clan.children.size >= 5) {
            return Outcome(state, "Your noble house already has 5 children.", false)
        }
        val daysSince = state.day - state.clan.lastIntimateDay
        if (daysSince < 7) {
            return Outcome(state, "Wait ${7 - daysSince} more days before sharing another private evening.", false)
        }

        val conceiveChance = when {
            spouse.age <= 32 -> 68
            spouse.age <= 40 -> 46
            spouse.age <= 46 -> 22
            else -> 6
        }
        val conceived = Random.nextInt(100) < conceiveChance
        val nextClan = state.clan.copy(
            lastIntimateDay = state.day,
            spousePregnant = conceived,
            pregnancyDueDay = if (conceived) state.day + 28 else 0
        )
        val msg = if (conceived) {
            "Joyful tidings! ${spouse.name} is with child (expected in ~28 days)!"
        } else {
            "You spent a warm evening with ${spouse.name} (+5 Morale & +15 Charm XP)."
        }
        val log = CampaignLogEntry(
            state.day,
            if (conceived) "EXPECTING HEIR: ${spouse.name} is pregnant with ${state.hero.name}'s child!" else "${state.hero.name} spent peaceful hours with ${spouse.name}.",
            LogCategory.CLAN
        )
        var next = state.copy(
            clan = nextClan,
            playerMorale = (state.playerMorale + 5).coerceAtMost(100),
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
        next = BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.CHARM, 20)
        return Outcome(next, msg, true)
    }

    /**
     * Daily pregnancy check -> births an Infant (age 0) on due day!
     */
    fun processDailyFamilyTick(state: CampaignState): CampaignState {
        val spouse = state.clan.spouse ?: return state
        if (!state.clan.spousePregnant || state.day < state.clan.pregnancyDueDay) return state

        val isDaughter = Random.nextBoolean()
        val boyNames = listOf("Caelum", "Alaric", "Damon", "Alden", "Theron", "Varian", "Corin")
        val girlNames = listOf("Aelia", "Lyra", "Freya", "Helena", "Sora", "Valeria", "Nadea")
        val existingNames = state.clan.children.map { it.name }.toSet()
        val pool = if (isDaughter) girlNames else boyNames
        val childName = pool.firstOrNull { it !in existingNames } ?: "${pool.random()} II"
        val newborn = HeirMember(
            id = "child_${state.day}_${state.clan.children.size}",
            name = childName,
            relation = if (isDaughter) "Daughter" else "Son",
            culture = state.hero.culture,
            age = 0,
            isFemale = isDaughter,
            vigor = maxOf(2, (BannerlordProgressionEngine.attributeValue(state.hero, BannerAttribute.VIGOR) + spouse.vigor) / 2),
            control = 2,
            endurance = 2,
            cunning = maxOf(2, BannerlordProgressionEngine.attributeValue(state.hero, BannerAttribute.CUNNING) / 2),
            social = maxOf(2, (BannerlordProgressionEngine.attributeValue(state.hero, BannerAttribute.SOCIAL) + spouse.social) / 2),
            intelligence = 2,
            educationStage = 0,
            traitTag = "Infant"
        )
        val log = CampaignLogEntry(
            state.day,
            "BIRTH OF AN HEIR! ${spouse.name} gave birth to $childName (${newborn.relation})!",
            LogCategory.CLAN
        )
        return state.copy(
            clan = state.clan.copy(
                spousePregnant = false,
                pregnancyDueDay = 0,
                children = state.clan.children + newborn,
                renown = state.clan.renown + 15
            ),
            hero = state.hero.copy(fame = state.hero.fame + 15),
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
    }

    /**
     * Trigger a Bannerlord Royal Succession Election whenever a Faction Ruler dies OR is captured!
     */
    fun triggerRulerSuccessionElection(
        state: CampaignState,
        factionId: String,
        formerRulerName: String,
        reasonSummary: String
    ): CampaignState {
        val facIdx = state.factions.indexOfFirst { it.id == factionId }
        if (facIdx < 0) return state
        val fac = state.factions[facIdx]
        val logs = state.chronicle.toMutableList()
        val updatedNobles = state.nobles.toMutableList()

        // Demote current captured/deceased ruler so a successor takes the throne (and exclude them from candidacy)
        val deposedIds = mutableSetOf<String>()
        updatedNobles.forEachIndexed { idx, n ->
            if (n.factionId == factionId && (n.isRuler || n.name.equals(formerRulerName, ignoreCase = true))) {
                deposedIds.add(n.id)
                updatedNobles[idx] = n.copy(isRuler = false, title = "Deposed")
            }
        }
        val facNobles = updatedNobles.filter {
            it.alive && it.factionId == fac.id && !it.isRuler && it.id !in deposedIds
        }
        val playerInFaction = state.clan.allegianceFactionId == fac.id &&
            state.clan.allegianceType != AllegianceType.INDEPENDENT

        var nextPending = state.pendingElection
        var nextFactions = state.factions

        if (playerInFaction && nextPending == null) {
            val cands = mutableListOf(
                RoyalElectionCandidate(
                    candidateId = "PLAYER",
                    name = state.hero.name,
                    clanName = state.clan.clanName,
                    isPlayer = true,
                    baseSupportVotes = (state.hero.fame / 40) + (state.clan.tier * 2) +
                        facNobles.count { it.favorWithPlayer >= 10 }
                )
            )
            facNobles.take(2).forEach { rival ->
                cands.add(
                    RoyalElectionCandidate(
                        candidateId = rival.id,
                        name = rival.name,
                        clanName = rival.clanName,
                        isPlayer = false,
                        baseSupportVotes = 3 + rival.charisma + (rival.loyaltyToRuler / 20)
                    )
                )
            }
            nextPending = RoyalElectionState(
                factionId = fac.id,
                factionName = fac.name,
                deceasedRulerName = "$formerRulerName ($reasonSummary)",
                candidates = cands
            )
            logs.add(0, CampaignLogEntry(state.day, "SUCCESSION CRISIS in ${fac.name}: $formerRulerName ($reasonSummary)! Royal Council summoned.", LogCategory.POLITICS))
        } else {
            val heirOrWarchief = facNobles.maxByOrNull { it.loyaltyToRuler + it.charisma * 8 }
            if (heirOrWarchief != null) {
                val hIdx = updatedNobles.indexOfFirst { it.id == heirOrWarchief.id }
                if (hIdx >= 0) updatedNobles[hIdx] = heirOrWarchief.copy(isRuler = true, title = "Sovereign")
                nextFactions = nextFactions.toMutableList().also {
                    it[facIdx] = fac.copy(rulerName = heirOrWarchief.name)
                }
                logs.add(0, CampaignLogEntry(state.day, "ROYAL ELECTION: ${heirOrWarchief.name} crowned ruler of ${fac.name} after $formerRulerName ($reasonSummary)!", LogCategory.POLITICS))
            }
        }

        return state.copy(
            nobles = updatedNobles,
            factions = nextFactions,
            pendingElection = nextPending,
            chronicle = logs.take(40)
        )
    }

    /**
     * Yearly Aging Tick (every 84 in-game days = 1 Calradian Year):
     * Ages Hero, Spouse, Children (with Bannerlord growth stages!), and all Nobles;
     * Old-age death rolls STRICTLY begin at age >= 60.
     */
    fun processYearlyAgingAndPolitics(state: CampaignState): CampaignState {
        val logs = state.chronicle.toMutableList()
        val newAge = state.hero.age + 1
        var nextHero = state.hero.copy(age = newAge)

        var nextSpouse = state.clan.spouse?.let { it.copy(age = it.age + 1) }
        val nextChildren = state.clan.children.map { child ->
            val na = child.age + 1
            val (stage, trait, atkAdd, attrBoost) = when {
                na < 3 -> listOf(0, "Infant", 0, 0)
                na < 8 -> listOf(1, "Child", 0, if (na == 4) 1 else 0)
                na < 14 -> listOf(2, "Adolescent", 2, if (na == 8 || na == 12) 1 else 0)
                na < 18 -> listOf(3, "Squire / Ward", 4, if (na == 16) 1 else 0)
                else -> listOf(4, "Adult Heir", 6, if (na == 18) 1 else 0)
            }
            val stageNum = stage as Int
            val traitStr = trait as String
            val atkB = atkAdd as Int
            val statB = attrBoost as Int
            if (na == 8 || na == 14 || na == 18) {
                logs.add(0, CampaignLogEntry(state.day, "${child.name} reached age $na ($traitStr) and gained martial & courtly training!", LogCategory.CLAN))
            }
            child.copy(
                age = na,
                educationStage = stageNum,
                traitTag = traitStr,
                vigor = (child.vigor + if (statB > 0 && Random.nextBoolean()) 1 else 0).coerceAtMost(8),
                cunning = (child.cunning + if (statB > 0 && Random.nextBoolean()) 1 else 0).coerceAtMost(8),
                social = (child.social + if (statB > 0) 1 else 0).coerceAtMost(8),
                attackBonus = (child.attackBonus + atkB).coerceAtMost(48)
            )
        }.toMutableList()

        // Age all AI Nobles & apply Bannerlord progressive old-age death roll starting STRICTLY at age >= 60!
        val newlyDeceasedIds = mutableSetOf<String>()
        var nextPregnant = state.clan.spousePregnant
        var nextDueDay = state.clan.pregnancyDueDay

        var agedNobles = state.nobles.map { n ->
            if (!n.alive) return@map n
            val aged = n.copy(age = n.age + 1)
            val dieChance = when {
                aged.age >= 100 -> 1.0f
                aged.age >= 90 -> 0.72f
                aged.age >= 80 -> 0.38f
                aged.age >= 70 -> 0.14f
                aged.age >= 60 -> 0.04f
                else -> 0f
            }
            if (dieChance > 0f && Random.nextFloat() < dieChance) {
                newlyDeceasedIds.add(aged.id)
                logs.add(0, CampaignLogEntry(state.day, "${aged.title} ${aged.name} passed away of old age at ${aged.age}.", LogCategory.POLITICS))
                if (aged.spouseNobleId == "PLAYER_HERO") {
                    nextSpouse = null
                    nextPregnant = false
                    nextDueDay = 0
                    logs.add(0, CampaignLogEntry(state.day, "${aged.name} passed away of old age; ${state.hero.name} is now widowed.", LogCategory.CLAN))
                }
                aged.copy(alive = false, isEligibleForMarriage = false)
            } else {
                aged
            }
        }.toMutableList()

        // Mark surviving spouses of newly deceased nobles as Widowed & eligible to remarry!
        val newlyWidowedIds = mutableSetOf<String>()
        if (newlyDeceasedIds.isNotEmpty()) {
            agedNobles = agedNobles.map { n ->
                if (n.alive && n.spouseNobleId in newlyDeceasedIds) {
                    val deadSpouse = agedNobles.firstOrNull { it.id == n.spouseNobleId }
                    newlyWidowedIds.add(n.id)
                    n.copy(
                        spouseNobleId = null,
                        isWidowed = true,
                        deceasedSpouseName = deadSpouse?.name,
                        isEligibleForMarriage = n.id != "nob_fac_empire_ruler"
                    )
                } else n
            }.toMutableList()
        }

        // AI marriage proposals between unmarried or widowed nobles (Empress Rhagaea is strictly immune to AI matches!)
        val unmarried = agedNobles.filter {
            it.alive &&
                it.id != "nob_fac_empire_ruler" &&
                it.id !in newlyWidowedIds &&
                (it.isEligibleForMarriage || it.isWidowed) &&
                it.spouseNobleId == null &&
                it.age >= 20
        }
        if (unmarried.size >= 2 && Random.nextFloat() < 0.42f) {
            val bride = unmarried.firstOrNull { it.isFemale }
            val groom = unmarried.firstOrNull { !it.isFemale && it.id != bride?.id }
            if (bride != null && groom != null) {
                val bIdx = agedNobles.indexOfFirst { it.id == bride.id }
                val gIdx = agedNobles.indexOfFirst { it.id == groom.id }
                if (bIdx >= 0 && gIdx >= 0) {
                    agedNobles[bIdx] = bride.copy(isEligibleForMarriage = false, isWidowed = false, spouseNobleId = groom.id)
                    agedNobles[gIdx] = groom.copy(isEligibleForMarriage = false, isWidowed = false, spouseNobleId = bride.id)
                    logs.add(0, CampaignLogEntry(state.day, "${groom.name} and ${bride.name} are married at the Church.", LogCategory.POLITICS))
                }
            }
        }

        // Player Old Age Death Check (strictly starting age >= 60)
        if (newAge >= 60 && Random.nextFloat() < ((newAge - 58) * 0.03f).coerceAtMost(0.55f)) {
            nextHero = nextHero.copy(
                alive = false,
                deathReason = "Passed peacefully of old age at $newAge after a storied reign."
            )
            logs.add(0, CampaignLogEntry(state.day, "${nextHero.name} has died of old age at $newAge!", LogCategory.CLAN))
        } else {
            logs.add(0, CampaignLogEntry(state.day, "A new year dawns (${state.currentYear}). ${nextHero.name} turns $newAge.", LogCategory.CLAN))
        }

        var resState = state.copy(
            hero = nextHero,
            clan = state.clan.copy(
                spouse = nextSpouse,
                spousePregnant = nextPregnant,
                pregnancyDueDay = nextDueDay,
                children = nextChildren
            ),
            nobles = agedNobles,
            chronicle = logs.take(40)
        )

        // Trigger Royal Succession Elections for any Faction Rulers who died of old age!
        val deadRulers = agedNobles.filter { !it.alive && it.isRuler }
        deadRulers.forEach { deadRuler ->
            resState = triggerRulerSuccessionElection(resState, deadRuler.factionId, deadRuler.name, "Died of Old Age")
        }
        return resState
    }

    /**
     * Player casts Influence votes to claim the throne during a Royal Succession Election!
     */
    fun castRoyalElectionVote(state: CampaignState, candidateId: String, extraInfluenceSpent: Int): Outcome {
        val election = state.pendingElection ?: return Outcome(state, "No active election.", false)
        if (state.clan.influence < extraInfluenceSpent) {
            return Outcome(state, "Not enough Influence.", false)
        }
        val extraVotes = extraInfluenceSpent / 15
        val ranked = election.candidates.map { c ->
            val bonus = if (c.candidateId == candidateId) extraVotes + 2 else 0
            c to (c.baseSupportVotes + bonus)
        }
        val winnerPair = ranked.maxByOrNull { it.second }!!
        val winner = winnerPair.first

        val nextFactions = state.factions.map { f ->
            if (f.id == election.factionId) f.copy(rulerName = winner.name) else f
        }
        val nextNobles = state.nobles.map { n ->
            if (n.id == winner.candidateId) n.copy(isRuler = true, title = "Sovereign") else n
        }
        val nextClan = if (winner.isPlayer) {
            state.clan.copy(
                allegianceType = AllegianceType.RULER,
                influence = state.clan.influence - extraInfluenceSpent + 25,
                renown = state.clan.renown + 40
            )
        } else {
            state.clan.copy(influence = state.clan.influence - extraInfluenceSpent)
        }

        val msg = if (winner.isPlayer) {
            "HAIL SOVEREIGN ${winner.name.uppercase()}! Elected ruler of ${election.factionName}!"
        } else {
            "${winner.name} won the royal council vote (${winnerPair.second} votes) to rule ${election.factionName}."
        }
        val log = CampaignLogEntry(state.day, msg, LogCategory.POLITICS)
        return Outcome(
            state.copy(
                factions = nextFactions,
                nobles = nextNobles,
                clan = nextClan,
                hero = if (winner.isPlayer) state.hero.copy(fame = state.hero.fame + 45) else state.hero,
                pendingElection = null,
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            msg,
            winner.isPlayer
        )
    }

    /**
     * Weekly/Daily AI Politics: Low-loyalty nobles get banished or defect between AI realms.
     */
    fun tickFactionPolitics(state: CampaignState): CampaignState {
        if (state.day % 14 != 0 || state.nobles.isEmpty()) return state
        val logs = state.chronicle.toMutableList()
        var nextNobles = state.nobles.toMutableList()
        val nextFactions = state.factions.toMutableList()

        val myFacId = state.clan.allegianceFactionId
        // Shift loyalty based on faction war exhaustion
        nextNobles = nextNobles.map { n ->
            if (!n.alive || n.isRuler) return@map n
            val fac = nextFactions.firstOrNull { it.id == n.factionId }
            val exh = fac?.warExhaustion ?: 0
            val delta = if (exh > 35) -4 else if (Random.nextBoolean()) 1 else -1
            n.copy(loyaltyToRuler = (n.loyaltyToRuler + delta).coerceIn(5, 100))
        }.toMutableList()

        var nextPendingProp = state.pendingMarriageProposal

        // Banishment / Defection of unhappy AI nobles (loyalty < 22)
        val unhappy = nextNobles.firstOrNull { it.alive && !it.isRuler && it.loyaltyToRuler < 22 && it.factionId != myFacId }
        if (unhappy != null && nextFactions.size >= 2) {
            val newFac = nextFactions.filter { it.id != unhappy.factionId && it.id != myFacId }.randomOrNull()
            if (newFac != null) {
                val idx = nextNobles.indexOfFirst { it.id == unhappy.id }
                nextNobles[idx] = unhappy.copy(factionId = newFac.id, loyaltyToRuler = 68)
                logs.add(0, CampaignLogEntry(state.day, "${unhappy.name} was banished & joined ${newFac.name}!", LogCategory.POLITICS))
            }
        }

        // Periodic AI-to-AI and AI-to-Player marriage proposals (Empress Rhagaea never proposes to anyone & never marries AI!)
        if (state.clan.spouse == null && nextPendingProp == null && Random.nextFloat() < 0.32f) {
            val suitor = nextNobles.filter {
                it.alive &&
                    it.id != "nob_fac_empire_ruler" &&
                    (it.isEligibleForMarriage || it.isWidowed) &&
                    it.spouseNobleId == null &&
                    it.isFemale != state.hero.isFemale &&
                    (it.favorWithPlayer >= 5 || state.hero.fame >= 75)
            }.maxByOrNull { it.favorWithPlayer }
            if (suitor != null) {
                nextPendingProp = IncomingMarriageProposal(
                    proposerNobleId = suitor.id,
                    proposerName = suitor.name,
                    proposerTitle = suitor.title,
                    clanName = suitor.clanName,
                    factionId = suitor.factionId,
                    age = suitor.age,
                    dowryOffered = (750 + suitor.charisma * 150).coerceIn(1, 20000),
                    isWidowed = suitor.isWidowed
                )
            }
        } else {
            val aiPool = nextNobles.filter {
                it.alive &&
                    it.id != "nob_fac_empire_ruler" &&
                    (it.isEligibleForMarriage || it.isWidowed) &&
                    it.spouseNobleId == null &&
                    it.age >= 20
            }
            if (aiPool.size >= 2 && Random.nextFloat() < 0.28f) {
                val bride = aiPool.firstOrNull { it.isFemale }
                val groom = aiPool.firstOrNull { !it.isFemale && it.id != bride?.id }
                if (bride != null && groom != null) {
                    val bIdx = nextNobles.indexOfFirst { it.id == bride.id }
                    val gIdx = nextNobles.indexOfFirst { it.id == groom.id }
                    if (bIdx >= 0 && gIdx >= 0) {
                        nextNobles[bIdx] = bride.copy(isEligibleForMarriage = false, isWidowed = false, spouseNobleId = groom.id)
                        nextNobles[gIdx] = groom.copy(isEligibleForMarriage = false, isWidowed = false, spouseNobleId = bride.id)
                        logs.add(0, CampaignLogEntry(state.day, "${groom.name} and ${bride.name} are married at the Church.", LogCategory.POLITICS))
                    }
                }
            }
        }

        return state.copy(
            nobles = nextNobles,
            factions = nextFactions,
            pendingMarriageProposal = nextPendingProp,
            chronicle = logs.take(40)
        )
    }

    /**
     * Heir Legacy Succession: When the player dies of old age or in battle, continue playing as Child Heir or Spouse!
     */
    fun continueCampaignAsHeir(state: CampaignState, heirId: String?): Outcome {
        val adultChildren = state.clan.children.filter { it.age >= 16 }
        val chosenHeir = state.clan.children.firstOrNull { it.id == heirId }
            ?: adultChildren.firstOrNull()
            ?: state.clan.spouse
            ?: return Outcome(state, "No living family heir remains. Your line endures as a Cadet cousin.", false).let {
                // Fallback cadet kinsman so campaign never dead-ends unexpectedly
                val cadet = HeirMember("cadet_${state.day}", "Alden II", "Kinsman", state.hero.culture, 21, false)
                performSuccession(state, cadet)
            }
        return performSuccession(state, chosenHeir)
    }

    private fun performSuccession(state: CampaignState, heir: HeirMember): Outcome {
        val nextAttrs = mapOf(
            BannerAttribute.VIGOR.name to heir.vigor.coerceIn(2, 8),
            BannerAttribute.CONTROL.name to heir.control.coerceIn(2, 8),
            BannerAttribute.ENDURANCE.name to heir.endurance.coerceIn(2, 8),
            BannerAttribute.CUNNING.name to heir.cunning.coerceIn(2, 8),
            BannerAttribute.SOCIAL.name to heir.social.coerceIn(2, 8),
            BannerAttribute.INTELLIGENCE.name to heir.intelligence.coerceIn(2, 8)
        )
        val newHero = BannerlordProgressionEngine.syncDerivedStats(
            state.hero.copy(
                name = heir.name,
                culture = heir.culture,
                age = heir.age.coerceAtLeast(18),
                isFemale = heir.isFemale,
                alive = true,
                deathReason = null,
                level = maxOf(3, state.hero.level / 2),
                xp = 0,
                attributePoints = 2,
                focusPointsAvailable = 4,
                attributes = nextAttrs,
                fame = (state.hero.fame * 0.65f).roundToInt().coerceAtLeast(30),
                currentHp = 135,
                maxHp = 135
            )
        )
        val remainingChildren = state.clan.children.filterNot { it.id == heir.id }
        val nextSpouse = if (state.clan.spouse?.id == heir.id) null else state.clan.spouse
        val log = CampaignLogEntry(
            state.day,
            "DYNASTY SUCCESSION: ${heir.name} took up ${state.clan.clanName}'s ancestral banner!",
            LogCategory.CLAN
        )
        return Outcome(
            state.copy(
                hero = newHero,
                clan = state.clan.copy(
                    spouse = nextSpouse,
                    children = remainingChildren
                ),
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            "${heir.name} inherited ${state.clan.clanName} and continues the chronicle!",
            true
        )
    }
}
