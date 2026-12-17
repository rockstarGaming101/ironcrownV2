package com.example.engine

import com.example.data.CalradiaNavGraph
import com.example.data.WorldCatalog
import com.example.model.*
import kotlin.math.roundToInt
import kotlin.random.Random

object LegacyAndPoliticsEngine {

    const val DAYS_PER_YEAR = 84
    const val MARSHAL_TERM_DAYS = DAYS_PER_YEAR * 2 // Elected every 2 in-game years (168 days)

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
     * Find all living unmarried adult sons/daughters/wards under a Guardian/Parent Noble.
     */
    fun eligibleWardsForGuardian(state: CampaignState, guardianNobleId: String): List<NoblePerson> {
        return state.nobles.filter {
            it.alive &&
                it.parentNobleId == guardianNobleId &&
                it.spouseNobleId == null &&
                it.age >= 18
        }
    }

    data class MarriageReadinessResult(
        val allowed: Boolean,
        val refusalLine: String,
        val requirementHint: String
    )

    /**
     * Warband-inspired marriage readiness check:
     * An unproven wanderer with negligible Fame, no founded clan, and low standing
     * is told their journey has scarcely begun before a noble house will even entertain wedlock.
     */
    fun evaluateMarriageReadiness(
        state: CampaignState,
        target: NoblePerson,
        parent: NoblePerson?
    ): MarriageReadinessResult {
        val effectiveFavor = maxOf(target.favorWithPlayer, parent?.favorWithPlayer ?: 0)
        val hasStanding = state.hero.fame >= 80 ||
            state.clan.clanFounded ||
            state.clan.tier >= 1 ||
            effectiveFavor >= 25
        if (!hasStanding) {
            val speaker = parent ?: target
            val line = if (parent != null) {
                "${speaker.title} ${speaker.name} regards you coolly: \"Your journey has scarcely begun, ${state.hero.name}. You have yet to experience the world, prove your blade, and earn a name worthy of ${target.clanName} before asking for ${target.name}'s hand.\""
            } else {
                "${target.title} ${target.name} answers gently yet firmly: \"Your journey has scarcely begun, ${state.hero.name}. You have yet to experience the world—win renown, establish your clan banner, or earn deep trust in court first.\""
            }
            return MarriageReadinessResult(
                allowed = false,
                refusalLine = line,
                requirementHint = "Reach 80+ Fame, Found Your Clan (Tier 1+), or gain +25 Favor."
            )
        }
        return MarriageReadinessResult(
            allowed = true,
            refusalLine = "",
            requirementHint = "Your standing warrants a formal marriage parley."
        )
    }

    /**
     * Live acceptance odds calculator for Marriage Proposals (Bannerlord + Dowry 1..20,000 + Favor).
     * All Faction Leaders use the exact same rule — no special exception for Empress Rhagaea.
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
        val rulerMod = if (target.isRuler) -12 else 0
        val dowryTerm = if (transferMode == MarriageTransferMode.JOIN_PLAYER_CLAN) {
            (kotlin.math.ln(clampedDowry.toDouble() + 1.0) * 5.8).roundToInt()
        } else {
            -((clampedDowry - 1000).coerceAtLeast(0) / 360) + 18
        }
        val favorTerm = (effectiveFavor * 1.15f).roundToInt() + if (effectiveFavor >= 30) 15 else 0
        val raw = 28 + favorTerm + dowryTerm + (charm / 3) + (state.hero.fame / 35) + suitorBonus + rulerMod
        return raw.coerceIn(5, 100)
    }

    /**
     * Propose marriage for Self OR an adult unmarried child/clan member.
     * Every unmarried/widowed adult NPC (age >= 18, spouseNobleId == null) — including Faction Leaders —
     * follows identical rules. If a Faction Leader marries off into another clan, a succession election triggers.
     * If a Faction Leader takes a spouse into their own clan, no election triggers.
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
        if (target.age < 18) {
            return Outcome(state, "${target.name} must be 18 or older to marry.", false)
        }

        val parent = target.parentNobleId?.let { pid -> state.nobles.firstOrNull { it.id == pid && it.alive } }
        if (subjectIsHero) {
            val readiness = evaluateMarriageReadiness(state, target, parent)
            if (!readiness.allowed) {
                return Outcome(state, readiness.refusalLine, false)
            }
        }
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
        val targetMarriesOff = transferMode == MarriageTransferMode.JOIN_PLAYER_CLAN
        val formerRulerFactionId = if (target.isRuler && targetMarriesOff) target.factionId else null
        val formerRulerName = target.name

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

        // If a Faction Leader married off into Player's clan (instead of taking a spouse into their own),
        // an election triggers for their vacated throne!
        if (formerRulerFactionId != null) {
            next = triggerRulerSuccessionElection(
                next,
                formerRulerFactionId,
                formerRulerName,
                "Wed into ${state.clan.clanName}"
            )
        }

        val weddingMsg = "$subjectName and ${target.name} are married at the Church."
        return Outcome(next, weddingMsg, true)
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
        val targetMarriesOff = transferMode == MarriageTransferMode.JOIN_PLAYER_CLAN

        val nextNobles = state.nobles.map { n ->
            when (n.id) {
                target.id -> n.copy(
                    isEligibleForMarriage = false,
                    isWidowed = false,
                    spouseNobleId = if (subjectId == "HERO") "PLAYER_HERO" else subjectId,
                    spouseDisplayName = if (subjectId == "HERO") state.hero.name else "$subjectName (${state.clan.clanName})",
                    clanName = if (targetMarriesOff) state.clan.clanName else n.clanName,
                    factionId = if (targetMarriesOff && playerFacId != null) playerFacId else n.factionId,
                    isRuler = if (targetMarriesOff) false else n.isRuler,
                    favorWithPlayer = (n.favorWithPlayer + 30).coerceAtMost(100)
                )
                parent?.id -> n.copy(favorWithPlayer = (n.favorWithPlayer + 20).coerceAtMost(100))
                else -> n
            }
        }

        val nextParties = if (targetMarriesOff && playerFacId != null && target.partyId != null) {
            state.worldParties.map { wp ->
                if (wp.id == target.partyId) wp.copy(factionId = playerFacId) else wp
            }
        } else state.worldParties

        var updatedClan = if (subjectId == "HERO") {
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
            // If Hero marries into a Faction Leader's house (Ruler takes Hero as spouse),
            // align independent/mercenary Hero with the Ruler's faction cleanly.
            val alignToRulerFaction = !targetMarriesOff &&
                target.isRuler &&
                state.clan.allegianceType != AllegianceType.RULER &&
                state.clan.allegianceFactionId == null
            state.clan.copy(
                spouse = spouseMember,
                marriageDay = state.day,
                lastPregnancyRollDay = state.day,
                allegianceFactionId = if (alignToRulerFaction) target.factionId else state.clan.allegianceFactionId,
                allegianceType = if (alignToRulerFaction) AllegianceType.VASSAL else state.clan.allegianceType
            )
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
        updatedClan = updatedClan.copy(
            renown = updatedClan.renown + 35,
            relationWithFactions = facRelMap
        )

        val weddingMsg = "$subjectName and ${target.name} are married at the Church."
        val log = CampaignLogEntry(state.day, weddingMsg, LogCategory.CLAN)
        val next = state.copy(
            playerGold = (state.playerGold + goldDelta).coerceAtLeast(0),
            nobles = nextNobles,
            worldParties = nextParties,
            clan = updatedClan,
            hero = state.hero.copy(fame = state.hero.fame + 35),
            pendingMarriageProposal = null,
            pendingRhagaeaLeadershipChoice = false,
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
        val wasRuler = target.isRuler
        val formerFacId = target.factionId
        val formerName = target.name
        var wedState = completeMarriageMatch(
            state = state,
            subjectId = "HERO",
            subjectName = state.hero.name,
            childSubject = null,
            target = target,
            parent = parent,
            goldDelta = prop.dowryOffered.coerceIn(1, 20000),
            transferMode = MarriageTransferMode.JOIN_PLAYER_CLAN
        )
        if (wasRuler) {
            wedState = triggerRulerSuccessionElection(
                wedState,
                formerFacId,
                formerName,
                "Wed into ${state.clan.clanName}"
            )
        }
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
     * Execute an AI-to-AI marriage match between two single/widowed adult nobles (>= 18).
     * Faction leaders have no special immunity: they can marry, take a spouse (keep throne),
     * or marry off into their spouse's clan (triggering an election for their former realm).
     */
    fun performAiMarriageMatch(
        state: CampaignState,
        bride: NoblePerson,
        groom: NoblePerson,
        forceRulerMarryOff: Boolean? = null
    ): CampaignState {
        if (!bride.alive || !groom.alive || bride.spouseNobleId != null || groom.spouseNobleId != null) return state
        if (bride.age < 18 || groom.age < 18 || bride.isFemale == groom.isFemale) return state

        // Determine who stays in their clan ("takes a spouse") vs who joins the spouse's clan ("marries off")
        val brideMarriesOff: Boolean
        val groomMarriesOff: Boolean
        when {
            bride.isRuler && groom.isRuler -> {
                // Two rulers: one must marry off into the other's clan (triggering election for the marrying-off side)
                val pickBrideOff = forceRulerMarryOff ?: Random.nextBoolean()
                brideMarriesOff = pickBrideOff
                groomMarriesOff = !pickBrideOff
            }
            bride.isRuler -> {
                val rulerLeaves = forceRulerMarryOff ?: (Random.nextFloat() < 0.35f)
                brideMarriesOff = rulerLeaves
                groomMarriesOff = !rulerLeaves
            }
            groom.isRuler -> {
                val rulerLeaves = forceRulerMarryOff ?: (Random.nextFloat() < 0.35f)
                groomMarriesOff = rulerLeaves
                brideMarriesOff = !rulerLeaves
            }
            else -> {
                // Non-rulers: bride joins groom's clan
                brideMarriesOff = true
                groomMarriesOff = false
            }
        }

        val vacatedFactionId: String? = when {
            bride.isRuler && brideMarriesOff -> bride.factionId
            groom.isRuler && groomMarriesOff -> groom.factionId
            else -> null
        }
        val vacatedRulerName: String? = when {
            bride.isRuler && brideMarriesOff -> bride.name
            groom.isRuler && groomMarriesOff -> groom.name
            else -> null
        }

        val brideTargetClan = if (brideMarriesOff) groom.clanName else bride.clanName
        val brideTargetFac = if (brideMarriesOff) groom.factionId else bride.factionId
        val groomTargetClan = if (groomMarriesOff) bride.clanName else groom.clanName
        val groomTargetFac = if (groomMarriesOff) bride.factionId else groom.factionId

        val nextNobles = state.nobles.map { n ->
            when (n.id) {
                bride.id -> n.copy(
                    isEligibleForMarriage = false,
                    isWidowed = false,
                    spouseNobleId = groom.id,
                    spouseDisplayName = groom.name,
                    clanName = brideTargetClan,
                    factionId = brideTargetFac,
                    isRuler = if (brideMarriesOff) false else n.isRuler
                )
                groom.id -> n.copy(
                    isEligibleForMarriage = false,
                    isWidowed = false,
                    spouseNobleId = bride.id,
                    spouseDisplayName = bride.name,
                    clanName = groomTargetClan,
                    factionId = groomTargetFac,
                    isRuler = if (groomMarriesOff) false else n.isRuler
                )
                else -> n
            }
        }

        val nextParties = state.worldParties.map { wp ->
            when {
                bride.partyId == wp.id && brideMarriesOff -> wp.copy(factionId = brideTargetFac)
                groom.partyId == wp.id && groomMarriesOff -> wp.copy(factionId = groomTargetFac)
                else -> wp
            }
        }

        val msg = "${groom.name} and ${bride.name} are married at the Church."
        var nextState = state.copy(
            nobles = nextNobles,
            worldParties = nextParties,
            chronicle = (listOf(CampaignLogEntry(state.day, msg, LogCategory.POLITICS)) + state.chronicle).take(40)
        )

        if (vacatedFactionId != null && vacatedRulerName != null) {
            val joinedClanName = if (brideMarriesOff && bride.isRuler) groom.clanName else bride.clanName
            nextState = triggerRulerSuccessionElection(
                nextState,
                vacatedFactionId,
                vacatedRulerName,
                "Married into $joinedClanName"
            )
        }
        return nextState
    }

    /**
     * Unified Bannerlord Noble Death / Execution processor:
     * Handles Faction Leaders AND regular Warchiefs equally:
     * - Marks noble alive = false + deathReason
     * - Widows surviving spouse (and makes them eligible to remarry)
     * - Handles player widowhood if victim was Player's spouse
     * - Applies Bannerlord execution relation/honor penalties if executed
     * - Triggers Royal Succession Election if victim was a reigning Faction Leader
     */
    fun resolveNobleDeathOrExecution(
        state: CampaignState,
        victimNobleId: String,
        reasonSummary: String,
        killerName: String? = null,
        killerNobleId: String? = null,
        killerFactionId: String? = null,
        isExecution: Boolean = false
    ): CampaignState {
        val victim = state.nobles.firstOrNull { it.id == victimNobleId && it.alive } ?: return state
        val wasRuler = victim.isRuler
        val victimFactionId = victim.factionId
        val logs = state.chronicle.toMutableList()
        var nextClan = state.clan
        var nextHero = state.hero
        var nextPregnant = state.clan.spousePregnant
        var nextDueDay = state.clan.pregnancyDueDay

        val detailedReason = if (isExecution && killerName != null) {
            "Executed by $killerName"
        } else {
            reasonSummary
        }

        var updatedNobles = state.nobles.map { n ->
            when {
                n.id == victim.id -> n.copy(
                    alive = false,
                    isEligibleForMarriage = false,
                    deathReason = detailedReason
                )
                n.alive && n.spouseNobleId == victim.id -> {
                    n.copy(
                        spouseNobleId = null,
                        spouseDisplayName = null,
                        isWidowed = true,
                        deceasedSpouseName = victim.name,
                        isEligibleForMarriage = n.age >= 18
                    )
                }
                else -> n
            }
        }

        // Player spouse check
        if (victim.spouseNobleId == "PLAYER_HERO" || nextClan.spouse?.id == "heir_spouse_${victim.id}") {
            nextClan = nextClan.copy(spouse = null, spousePregnant = false, pregnancyDueDay = 0)
            nextPregnant = false
            nextDueDay = 0
            logs.add(0, CampaignLogEntry(state.day, "TRAGEDY! Your spouse ${victim.name} perished ($detailedReason).", LogCategory.CLAN))
        }

        // Execution diplomatic & honor penalties (Bannerlord-style!)
        var nextFactions = state.factions
        var nextExecuted = state.executedLords
        var nextDread = state.dread
        var nextWorldParties = state.worldParties

        if (isExecution) {
            val cleanKiller = killerName ?: "Unknown Executioner"
            nextExecuted = (nextExecuted + victim.name).distinct()
            if (killerNobleId == null && cleanKiller == state.hero.name) {
                nextDread += 20
            }

            // Update killer's traits if killer is an AI noble
            if (killerNobleId != null) {
                updatedNobles = updatedNobles.map { n ->
                    if (n.id == killerNobleId && n.alive) {
                        n.copy(
                            cruelTrait = (n.cruelTrait + 1).coerceAtMost(2),
                            honorTrait = (n.honorTrait - 1).coerceAtLeast(-2)
                        )
                    } else n
                }
            }

            // Victim's clan & allies resent the execution; killer loses honor across realms
            val playerExecuted = cleanKiller == state.hero.name
            val victimRelatedToPlayer = victim.spouseNobleId == "PLAYER_HERO" ||
                victim.favorWithPlayer >= 12 ||
                victim.factionId == state.clan.allegianceFactionId

            if (playerExecuted) {
                updatedNobles = updatedNobles.map { n ->
                    if (!n.alive) n
                    else if (n.factionId == victimFactionId || n.id == victim.parentNobleId || n.parentNobleId == victim.id) {
                        n.copy(favorWithPlayer = (n.favorWithPlayer - 35).coerceIn(-100, 100))
                    } else if (n.honorTrait > 0) {
                        n.copy(favorWithPlayer = (n.favorWithPlayer - 10).coerceIn(-100, 100))
                    } else n
                }
            } else if (victimRelatedToPlayer && killerFactionId != null) {
                val facRel = nextClan.relationWithFactions.toMutableMap()
                facRel[killerFactionId] = ((facRel[killerFactionId] ?: 0) - 25).coerceIn(-100, 100)
                nextClan = nextClan.copy(relationWithFactions = facRel)
                if (killerNobleId != null) {
                    updatedNobles = updatedNobles.map { n ->
                        if (n.id == killerNobleId) n.copy(favorWithPlayer = (n.favorWithPlayer - 30).coerceIn(-100, 100))
                        else n
                    }
                }
            }

            // Victim's faction suffers war exhaustion and noble count adjusts
            nextFactions = nextFactions.map { fac ->
                if (fac.id == victimFactionId) {
                    fac.copy(
                        warExhaustion = (fac.warExhaustion + 20).coerceAtMost(100),
                        nobleClansCount = (fac.nobleClansCount - 1).coerceAtLeast(1)
                    )
                } else fac
            }

            // Delay/rebrand victim's field party for heir takeover
            if (victim.partyId != null) {
                nextWorldParties = nextWorldParties.map { wp ->
                    if (wp.id == victim.partyId) {
                        wp.copy(
                            name = "Heir of ${victim.name.take(14)}",
                            troops = emptyList(),
                            defeatedUntilDay = state.day + 22
                        )
                    } else wp
                }
            }

            logs.add(0, CampaignLogEntry(state.day, "EXECUTION! $cleanKiller executed ${victim.title} ${victim.name}!", LogCategory.WAR))
        } else {
            logs.add(0, CampaignLogEntry(state.day, "${victim.title} ${victim.name} perished ($detailedReason).", LogCategory.WAR))
            if (victim.partyId != null) {
                nextWorldParties = nextWorldParties.map { wp ->
                    if (wp.id == victim.partyId) {
                        wp.copy(
                            name = "Heir of ${victim.name.take(14)}",
                            troops = emptyList(),
                            defeatedUntilDay = state.day + 16
                        )
                    } else wp
                }
            }
        }

        // Remove any AI captive records for this now-dead noble
        val remainingAiPrisoners = state.aiHeldPrisoners.filterNot { it.prisonerNobleId == victim.id }

        var nextState = state.copy(
            nobles = updatedNobles,
            factions = nextFactions,
            worldParties = nextWorldParties,
            executedLords = nextExecuted,
            dread = nextDread,
            aiHeldPrisoners = remainingAiPrisoners,
            hero = nextHero,
            clan = nextClan.copy(spousePregnant = nextPregnant, pregnancyDueDay = nextDueDay),
            chronicle = logs.take(40)
        )

        if (wasRuler) {
            nextState = triggerRulerSuccessionElection(
                nextState,
                victimFactionId,
                victim.name,
                detailedReason
            )
        }
        return nextState
    }

    /**
     * Bannerlord-style daily AI captive processing:
     * Captor Warchiefs/Leaders decide whether to Execute (based on cruelty, honor, war exhaustion, & bloodshed),
     * accept Ransom, or have the captive Escape.
     */
    fun processAiCaptivesTick(state: CampaignState): CampaignState {
        if (state.aiHeldPrisoners.isEmpty()) return state
        var working = state
        val logs = state.chronicle.toMutableList()
        val kept = mutableListOf<AiHeldPrisoner>()

        for (cap in state.aiHeldPrisoners) {
            val victim = working.nobles.firstOrNull { it.id == cap.prisonerNobleId && it.alive }
            if (victim == null) continue

            val daysHeld = working.day - cap.capturedDay
            val captor = cap.captorNobleId?.let { cid -> working.nobles.firstOrNull { it.id == cid && it.alive } }
            val victimFac = working.factions.firstOrNull { it.id == cap.prisonerFactionId }
            val exhaustion = victimFac?.warExhaustion ?: 0
            val bloodshed = working.executedLords.size

            // Bannerlord AI execution chance
            val cruelty = captor?.cruelTrait ?: 1
            val honor = captor?.honorTrait ?: -1
            val baseExecPct = if (captor == null) {
                // Bandit captors have steady risk of executing hostages
                if (daysHeld >= 2) 14 else 4
            } else {
                var pct = 4 + cruelty * 8 - honor * 6 + (exhaustion / 6) + (bloodshed * 3)
                if (cap.wasRuler) pct += 4
                pct.coerceIn(0, 42)
            }

            if (daysHeld >= 1 && Random.nextInt(100) < baseExecPct) {
                working = resolveNobleDeathOrExecution(
                    state = working,
                    victimNobleId = victim.id,
                    reasonSummary = "Executed by ${cap.captorName}",
                    killerName = cap.captorName,
                    killerNobleId = cap.captorNobleId,
                    killerFactionId = cap.captorFactionId,
                    isExecution = true
                )
            } else if (daysHeld >= 6 && Random.nextFloat() < 0.45f) {
                // Ransom or escape
                if (victimFac != null && victimFac.treasury >= 900 && Random.nextFloat() < 0.65f) {
                    val ransom = if (cap.wasRuler) 2200 else 950
                    working = working.copy(
                        factions = working.factions.map { f ->
                            when (f.id) {
                                victimFac.id -> f.copy(treasury = (f.treasury - ransom).coerceAtLeast(0))
                                cap.captorFactionId -> f.copy(treasury = f.treasury + ransom)
                                else -> f
                            }
                        }
                    )
                    logs.add(0, CampaignLogEntry(working.day, "${victim.title} ${victim.name} was ransomed for ${ransom}g from ${cap.captorName}.", LogCategory.POLITICS))
                } else {
                    logs.add(0, CampaignLogEntry(working.day, "${victim.title} ${victim.name} escaped captivity from ${cap.captorName}!", LogCategory.WAR))
                }
            } else {
                kept.add(cap)
            }
        }

        return working.copy(
            aiHeldPrisoners = kept,
            chronicle = (logs + working.chronicle).distinct().take(40)
        )
    }

    /**
     * Warband-depth NPC reflection on the player's Fame, Honor, Dread, Credibility, and shared wars.
     */
    fun generateNobleOpinionOfPlayer(state: CampaignState, noble: NoblePerson): String {
        val myFacId = state.clan.allegianceFactionId
        val atWar = myFacId != null && state.factions.firstOrNull { it.id == noble.factionId }?.warsWith?.contains(myFacId) == true
        val executedAny = state.executedLords.isNotEmpty()
        return when {
            noble.spouseNobleId == "PLAYER_HERO" ->
                "\"Our houses are bound in wedlock, ${state.hero.name}. My heart and banner stand beside ${state.clan.clanName}.\""
            atWar ->
                "\"Our realms cross blades upon the field, ${state.hero.name}. Speak swiftly before we meet beneath raised lances.\""
            executedAny && noble.personality == NoblePersonality.UPSTANDING ->
                "\"Men whisper of lords put to the headsman's block by your order (${state.dread} Dread). An honorable knight wins realms without staining oaths.\""
            state.clan.diplomaticCredibility < 40 ->
                "\"Envoys warn that your word bends like dry reeds (${state.clan.diplomaticCredibility}/100 Credibility). Prove your faith in deeds, not ink.\""
            state.hero.fame < 65 && !state.clan.clanFounded ->
                "\"Your journey has scarcely begun, ${state.hero.name}. Few songs carry your name yet—win skirmishes, raise your clan banner, and return with tales of valor.\""
            noble.favorWithPlayer >= 35 ->
                "\"You have proven yourself a steadfast friend to ${noble.clanName}. Whenever our horns sound, know you have an ear in my hall.\""
            state.hero.fame >= 250 && noble.personality == NoblePersonality.MARTIAL ->
                "\"Bards sing of your victories across the marches! A commander of ${state.hero.fame} Fame earns respect in any Great Hall.\""
            state.dread >= 30 && noble.personality == NoblePersonality.CRUEL ->
                "\"Smart folk stay clear of a warlord feared as you are. Strength speaks louder than council parchment.\""
            else ->
                "\"Your house grows steadier by the season (${state.clan.renown} Renown). Let time and silver show whether ${state.clan.clanName} stands the storm.\""
        }
    }

    /**
     * Warband-depth NPC reflection on their Liege, Realm War Exhaustion, and Ambition.
     */
    fun generateNobleOpinionOfLiege(state: CampaignState, noble: NoblePerson): String {
        val fac = state.factions.firstOrNull { it.id == noble.factionId }
        val rulerName = fac?.rulerName ?: "the Sovereign"
        val exh = fac?.warExhaustion ?: 0
        val warsCount = fac?.warsWith?.size ?: 0
        if (noble.isRuler) {
            return "\"I wear the crown of ${fac?.name ?: "this realm"}. My vassals look to me to fill the war-chest (${fac?.treasury ?: 0}g) and hold ${if (warsCount > 0) "$warsCount active warfront(s)" else "hard-won peace"}.\""
        }
        return when {
            noble.loyaltyToRuler < 35 || exh >= 55 ->
                "\"${rulerName} drives our banners into ruin—${exh}% war exhaustion and empty granaries! A wise lord keeps one eye on other thrones.\""
            noble.loyaltyToRuler >= 80 ->
                "\"Long may ${rulerName} reign over ${fac?.name ?: "our realm"}. My sword and levies remain sworn to the throne.\""
            warsCount >= 2 ->
                "\"Fighting $warsCount realms at once bleeds our fiefs dry. Still, duty binds House ${noble.clanName} unless fate turns harsher.\""
            else ->
                "\"${rulerName} holds the realm steady enough (${noble.loyaltyToRuler}% Loyalty), though every house watches how fiefs and stipends are shared.\""
        }
    }

    data class DefectionBreakdown(
        val chancePct: Int,
        val bribeGold: Int,
        val influenceCost: Int,
        val reasons: List<Pair<String, Int>>,
        val blocker: String?
    )

    fun persuadeDefectionBreakdown(state: CampaignState, noble: NoblePerson): DefectionBreakdown {
        val myFacId = state.clan.allegianceFactionId
        val bribe = 2200
        val infCost = 25
        val blocker = when {
            state.clan.allegianceType != AllegianceType.RULER || myFacId == null ->
                "Proclaim your own Kingdom first before persuading lords to swear fealty."
            noble.factionId == myFacId ->
                "${noble.name} already serves your crown."
            noble.isRuler ->
                "A reigning Sovereign will not defect in parley—defeat or confederate their realm."
            noble.favorWithPlayer < 12 ->
                "Need +12 Favor with ${noble.name} first (currently ${noble.favorWithPlayer})."
            state.playerGold < bribe || state.clan.influence < infCost ->
                "Requires $bribe Denars and $infCost Influence."
            else -> null
        }
        val fac = state.factions.firstOrNull { it.id == noble.factionId }
        val exhBonus = ((fac?.warExhaustion ?: 0) / 5)
        val credMod = ((state.clan.diplomaticCredibility - 60) / 4)
        val reasons = listOf(
            "Base Noble Ambition" to 38,
            "Personal Favor (${noble.favorWithPlayer})" to noble.favorWithPlayer,
            "Discontent vs Liege (${100 - noble.loyaltyToRuler}%)" to ((100 - noble.loyaltyToRuler) / 2),
            "Realm War Exhaustion (${fac?.warExhaustion ?: 0}%)" to exhBonus,
            "Hero Charisma (${state.hero.charisma})" to (state.hero.charisma * 4),
            "Diplomatic Credibility" to credMod
        )
        val chance = reasons.sumOf { it.second }.coerceIn(18, 96)
        return DefectionBreakdown(chance, bribe, infCost, reasons, blocker)
    }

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
        val breakdown = persuadeDefectionBreakdown(state, noble)
        if (breakdown.blocker != null) {
            return Outcome(state, breakdown.blocker, false)
        }
        val chance = breakdown.chancePct
        if (Random.nextInt(100) >= chance) {
            return Outcome(
                state.copy(clan = state.clan.copy(influence = (state.clan.influence - 10).coerceAtLeast(0))),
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
            playerGold = state.playerGold - breakdown.bribeGold,
            nobles = nextNobles,
            worldParties = nextParties,
            settlements = nextSettlements,
            factions = nextFactions,
            clan = state.clan.copy(influence = (state.clan.influence - breakdown.influenceCost).coerceAtLeast(0), renown = state.clan.renown + 20),
            hero = state.hero.copy(fame = state.hero.fame + 22),
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
        next = BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.CHARM, 75)
        return Outcome(next, "${noble.name} defected to your Kingdom with their warband!", true)
    }

    /**
     * Automated 7-day fertility check after marriage:
     * - If the main hero is male, rolls using wife's age (`spouse.age`).
     * - If the main hero is female, rolls using main hero's own age (`hero.age`).
     */
    fun processWeeklyPregnancyCheck(state: CampaignState, forcedRoll: Int? = null): CampaignState {
        val spouse = state.clan.spouse ?: return state
        if (state.clan.spousePregnant || state.clan.children.size >= 5) return state
        val anchorDay = maxOf(state.clan.marriageDay, state.clan.lastPregnancyRollDay)
        if (state.day - anchorDay < 7) return state

        val motherIsHero = state.hero.isFemale
        val motherAge = if (motherIsHero) state.hero.age else spouse.age
        val motherName = if (motherIsHero) state.hero.name else spouse.name
        val conceiveChance = when {
            motherAge <= 32 -> 68
            motherAge <= 40 -> 46
            motherAge <= 46 -> 22
            else -> 6
        }
        val roll = forcedRoll ?: Random.nextInt(100)
        val conceived = roll < conceiveChance
        val nextClan = state.clan.copy(
            lastPregnancyRollDay = state.day,
            spousePregnant = conceived,
            pregnancyDueDay = if (conceived) state.day + 28 else 0
        )
        val nextChronicle = if (conceived) {
            val log = CampaignLogEntry(
                state.day,
                "EXPECTING HEIR: $motherName is expecting a child (expected in ~28 days)!",
                LogCategory.CLAN
            )
            (listOf(log) + state.chronicle).take(40)
        } else state.chronicle

        return state.copy(
            clan = nextClan,
            chronicle = nextChronicle
        )
    }

    /**
     * Daily family check: resolves scheduled birth on due day, then runs the automated 7-day pregnancy roll.
     */
    fun processDailyFamilyTick(state: CampaignState): CampaignState {
        val spouse = state.clan.spouse ?: return state
        if (state.clan.spousePregnant) {
            if (state.day < state.clan.pregnancyDueDay) return state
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
            val motherName = if (state.hero.isFemale) state.hero.name else spouse.name
            val log = CampaignLogEntry(
                state.day,
                "BIRTH OF AN HEIR! $motherName gave birth to $childName (${newborn.relation})!",
                LogCategory.CLAN
            )
            return state.copy(
                clan = state.clan.copy(
                    spousePregnant = false,
                    pregnancyDueDay = 0,
                    lastPregnancyRollDay = state.day,
                    children = state.clan.children + newborn,
                    renown = state.clan.renown + 15
                ),
                hero = state.hero.copy(fame = state.hero.fame + 15),
                chronicle = (listOf(log) + state.chronicle).take(40)
            )
        }
        return processWeeklyPregnancyCheck(state)
    }

    /**
     * Trigger a Bannerlord Royal Succession Election whenever a Faction Ruler dies, is executed,
     * is captured, OR marries off into another clan!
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

        // Demote current captured/deceased/married-off ruler so a successor takes the throne
        val deposedIds = mutableSetOf<String>()
        updatedNobles.forEachIndexed { idx, n ->
            if (n.factionId == factionId && (n.isRuler || n.name.equals(formerRulerName, ignoreCase = true))) {
                deposedIds.add(n.id)
                updatedNobles[idx] = n.copy(isRuler = false, title = if (n.isFemale) "Lady" else "Warchief")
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
     * Every unmarried/widowed adult NPC (including Faction Leaders and Rhagaea) can marry AI or Player equally.
     */
    fun processYearlyAgingAndPolitics(state: CampaignState): CampaignState {
        val logs = state.chronicle.toMutableList()
        val newAge = state.hero.age + 1
        var nextHero = state.hero.copy(age = newAge)

        var nextSpouse = state.clan.spouse?.let { it.copy(age = it.age + 1) }
        val nextSiblings = state.clan.siblings.map { it.copy(age = it.age + 1) }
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
                aged.copy(
                    alive = false,
                    isEligibleForMarriage = false,
                    deathReason = "Died of old age at ${aged.age}"
                )
            } else if (aged.age == 18 && n.age < 18) {
                logs.add(0, CampaignLogEntry(state.day, "${aged.name} of ${aged.clanName} came of age (18) and entered Calradian politics!", LogCategory.POLITICS))
                aged.copy(
                    title = if (aged.isFemale) "Lady" else "Warchief",
                    isEligibleForMarriage = aged.spouseNobleId == null
                )
            } else {
                aged
            }
        }.toMutableList()

        // Mark surviving spouses of newly deceased nobles as Widowed & eligible to remarry (all nobles equal!)
        val newlyWidowedIds = mutableSetOf<String>()
        if (newlyDeceasedIds.isNotEmpty()) {
            agedNobles = agedNobles.map { n ->
                if (n.alive && n.spouseNobleId in newlyDeceasedIds) {
                    val deadSpouse = agedNobles.firstOrNull { it.id == n.spouseNobleId }
                    newlyWidowedIds.add(n.id)
                    n.copy(
                        spouseNobleId = null,
                        spouseDisplayName = null,
                        isWidowed = true,
                        deceasedSpouseName = deadSpouse?.name,
                        isEligibleForMarriage = n.age >= 18
                    )
                } else n
            }.toMutableList()
        }

        // Newly adult (18+) unlanded nobles raise warbands onto the campaign map
        val extraParties = mutableListOf<WorldParty>()
        agedNobles = agedNobles.map { n ->
            if (n.alive && n.age >= 18 && n.partyId == null && n.spouseNobleId != "PLAYER_HERO") {
                val home = state.settlements.firstOrNull { it.id == n.homeSettlementId }
                    ?: state.settlements.firstOrNull { it.factionId == n.factionId }
                if (home != null) {
                    val pid = "lord_gen_${n.id}"
                    if (state.worldParties.none { it.id == pid }) {
                        val (hx, hy) = com.example.data.CalradiaNavGraph.clampToNearestLand(home.x + 28f, home.y - 22f)
                        extraParties.add(
                            WorldParty(
                                id = pid,
                                name = "${n.name}'s Host",
                                type = WorldPartyType.LORD,
                                factionId = n.factionId,
                                homeCulture = n.culture,
                                x = hx, y = hy,
                                targetX = home.x, targetY = home.y,
                                troops = WorldCatalog.buildCultureGarrrison(n.culture, 32),
                                gold = 900,
                                speed = 64f,
                                aiState = PartyAiState.PATROL
                            )
                        )
                    }
                    n.copy(partyId = pid)
                } else n
            } else n
        }.toMutableList()

        // AI Noble Births (married living female nobles age 18..42 may bear children into the world!)
        val maleNames = listOf("Tybalt", "Dragan", "Caelan", "Batu", "Faris", "Julian", "Orvar", "Aethel", "Karim", "Ronan")
        val femaleNames = listOf("Isolde", "Mira", "Astrid", "Sana", "Vespera", "Eleni", "Yana", "Liora", "Bryn", "Soraya")
        val existingNobleNames = agedNobles.map { it.name }.toMutableSet()
        val newborns = mutableListOf<NoblePerson>()
        agedNobles.filter {
            it.alive && it.isFemale && it.spouseNobleId != null && it.spouseNobleId != "PLAYER_HERO" && it.age in 18..42
        }.forEach { mother ->
            val currentKids = agedNobles.count { it.parentNobleId == mother.id || it.parentNobleId == mother.spouseNobleId }
            if (currentKids < 3 && Random.nextFloat() < 0.28f && newborns.size < 3) {
                val isGirl = Random.nextBoolean()
                val pool = if (isGirl) femaleNames else maleNames
                val childName = pool.firstOrNull { it !in existingNobleNames } ?: "${pool.random()} II"
                existingNobleNames.add(childName)
                val facName = state.factions.firstOrNull { it.id == mother.factionId }?.name ?: mother.clanName
                newborns.add(
                    NoblePerson(
                        id = "nob_born_${state.currentYear + 1}_${mother.id.takeLast(6)}_${Random.nextInt(100, 999)}",
                        name = childName,
                        title = if (isGirl) "Lady" else "Young Warchief",
                        clanName = mother.clanName,
                        factionId = mother.factionId,
                        culture = mother.culture,
                        homeSettlementId = mother.homeSettlementId,
                        currentLocationId = mother.currentLocationId,
                        isFemale = isGirl,
                        age = 0,
                        isEligibleForMarriage = false,
                        isRuler = false,
                        favorWithPlayer = (mother.favorWithPlayer / 2).coerceIn(-20, 40),
                        charisma = (mother.charisma).coerceIn(2, 7),
                        prowess = (mother.prowess).coerceIn(2, 7),
                        loyaltyToRuler = 72,
                        parentNobleId = mother.spouseNobleId ?: mother.id
                    )
                )
                logs.add(0, CampaignLogEntry(state.day, "NOBLE BIRTH: ${mother.title} ${mother.name} ($facName) gave birth to $childName!", LogCategory.POLITICS))
            }
        }
        agedNobles.addAll(newborns)

        // Yearly dynamic wanderers arriving in Calradian Taverns
        val nextHeroAgeCheck = newAge
        val towns = state.settlements.filter { it.type == SettlementType.TOWN }
        val newWanderers = if (towns.isNotEmpty()) {
            WorldCatalog.generateProceduralRunCompanions(
                towns = towns,
                seed = state.day.toLong() + state.currentYear * 97L,
                count = 2,
                daySuffix = state.currentYear + 1
            )
        } else emptyList()
        val hiredDyn = state.dynamicCompanions.filter { it.id in state.clan.companionIds }
        val unhiredDyn = (state.dynamicCompanions.filter { it.id !in state.clan.companionIds } + newWanderers).takeLast(22)
        val nextDynamicCompanions = (hiredDyn + unhiredDyn).distinctBy { it.id }
        val dynIdsByTown = nextDynamicCompanions
            .filter { it.id !in state.clan.companionIds }
            .groupBy { it.homeTownId }
            .mapValues { (_, list) -> list.map { it.id } }
        val nextSettlementsWithTavern = state.settlements.map { s ->
            if (s.type == SettlementType.TOWN) {
                val baseIds = s.tavernCompanionIds.filter { id -> WorldCatalog.companions.any { it.id == id } }
                val dynForTown = dynIdsByTown[s.id].orEmpty()
                s.copy(tavernCompanionIds = (baseIds + dynForTown).distinct())
            } else s
        }

        // Player Old Age Death Check (strictly starting age >= 60)
        if (nextHeroAgeCheck >= 60 && Random.nextFloat() < ((nextHeroAgeCheck - 58) * 0.03f).coerceAtMost(0.55f)) {
            nextHero = nextHero.copy(
                alive = false,
                deathReason = "Passed peacefully of old age at $nextHeroAgeCheck after a storied reign."
            )
            logs.add(0, CampaignLogEntry(state.day, "${nextHero.name} has died of old age at $nextHeroAgeCheck!", LogCategory.CLAN))
        } else {
            logs.add(0, CampaignLogEntry(state.day, "A new year dawns (${state.currentYear}). ${nextHero.name} turns $nextHeroAgeCheck.", LogCategory.CLAN))
        }

        var resState = state.copy(
            hero = nextHero,
            clan = state.clan.copy(
                spouse = nextSpouse,
                spousePregnant = nextPregnant,
                pregnancyDueDay = nextDueDay,
                children = nextChildren,
                siblings = nextSiblings
            ),
            nobles = agedNobles,
            worldParties = state.worldParties + extraParties,
            dynamicCompanions = nextDynamicCompanions,
            settlements = nextSettlementsWithTavern,
            chronicle = logs.take(40)
        )

        // Trigger Royal Succession Elections for any Faction Rulers who died of old age!
        val deadRulers = agedNobles.filter { !it.alive && it.isRuler }
        deadRulers.forEach { deadRuler ->
            resState = triggerRulerSuccessionElection(resState, deadRuler.factionId, deadRuler.name, "Died of Old Age")
        }

        // AI-to-AI marriages across ALL single/widowed nobles >= 18 (including Faction Leaders!)
        val unmarried = resState.nobles.filter {
            it.alive &&
                it.id !in newlyWidowedIds &&
                it.spouseNobleId == null &&
                it.age >= 18
        }
        if (unmarried.size >= 2 && Random.nextFloat() < 0.45f) {
            val bride = unmarried.filter { it.isFemale }.randomOrNull()
            val groom = unmarried.filter { !it.isFemale && it.id != bride?.id }.randomOrNull()
            if (bride != null && groom != null) {
                resState = performAiMarriageMatch(resState, bride, groom)
            }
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
        val winnerPair = ranked.maxByOrNull { it.second } ?: return Outcome(state, "No eligible election candidates.", false)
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
     * Weekly/Daily AI Politics: Low-loyalty nobles get banished or defect between AI realms,
     * and ALL single/widowed adult nobles (including Faction Leaders!) can propose or wed equally.
     */
    fun tickFactionPolitics(state: CampaignState): CampaignState {
        if (state.day % 14 != 0 || state.nobles.isEmpty()) return state
        val logs = state.chronicle.toMutableList()
        var nextNobles = state.nobles.toMutableList()
        val nextFactions = state.factions.toMutableList()

        val myFacId = state.clan.allegianceFactionId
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

        var working = state.copy(
            nobles = nextNobles,
            factions = nextFactions,
            pendingMarriageProposal = nextPendingProp,
            chronicle = logs.take(40)
        )

        // Periodic AI-to-AI and AI-to-Player marriage proposals (ALL single/widowed nobles >= 18 treated identically!)
        if (working.clan.spouse == null && working.pendingMarriageProposal == null && Random.nextFloat() < 0.32f) {
            val suitor = working.nobles.filter {
                it.alive &&
                    it.spouseNobleId == null &&
                    it.age >= 18 &&
                    it.isFemale != working.hero.isFemale &&
                    (it.favorWithPlayer >= 5 || working.hero.fame >= 75)
            }.maxByOrNull { it.favorWithPlayer }
            if (suitor != null) {
                working = working.copy(
                    pendingMarriageProposal = IncomingMarriageProposal(
                        proposerNobleId = suitor.id,
                        proposerName = suitor.name,
                        proposerTitle = suitor.title,
                        clanName = suitor.clanName,
                        factionId = suitor.factionId,
                        age = suitor.age,
                        dowryOffered = (750 + suitor.charisma * 150).coerceIn(1, 20000),
                        isWidowed = suitor.isWidowed
                    )
                )
            }
        } else {
            val aiPool = working.nobles.filter {
                it.alive &&
                    it.spouseNobleId == null &&
                    it.age >= 18
            }
            if (aiPool.size >= 2 && Random.nextFloat() < 0.28f) {
                val bride = aiPool.filter { it.isFemale }.randomOrNull()
                val groom = aiPool.filter { !it.isFemale && it.id != bride?.id }.randomOrNull()
                if (bride != null && groom != null) {
                    working = performAiMarriageMatch(working, bride, groom)
                }
            }
        }

        return working
    }

    /**
     * Heir Legacy Succession: When the player dies of old age or in battle, continue playing as Child Heir or Spouse!
     */
    fun continueCampaignAsHeir(state: CampaignState, heirId: String?): Outcome {
        val adultChildren = state.clan.children.filter { it.age >= 16 }
        val chosenHeir = state.clan.children.firstOrNull { it.id == heirId }
            ?: adultChildren.firstOrNull()
            ?: state.clan.spouse
            ?: HeirMember("cadet_${state.day}", "Alden II", "Kinsman", state.hero.culture, 21, false)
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

    // =========================================================================
    // Chief of War (Marshal) — 2-Year Election Cycle & Strategic War Directives
    // =========================================================================

    fun triggerMarshalElectionIfDue(
        state: CampaignState,
        forceFactionId: String? = null,
        reason: String = "Biennial Chief of War Council (2-Year Term)"
    ): CampaignState {
        var working = state
        val nextFactions = working.factions.toMutableList()
        val logs = working.chronicle.toMutableList()
        var spawnedElection = working.pendingMarshalElection

        for (i in nextFactions.indices) {
            val fac = nextFactions[i]
            val fiefCount = working.settlements.count { it.factionId == fac.id && it.type != SettlementType.VILLAGE }
            val hasPlayer = working.clan.allegianceFactionId == fac.id && working.clan.allegianceType != AllegianceType.INDEPENDENT
            if (fiefCount == 0 && !hasPlayer) continue

            val marshalAlive = fac.chiefOfWarId == "PLAYER" && hasPlayer ||
                working.nobles.any { it.alive && it.id == fac.chiefOfWarId && it.factionId == fac.id }
            val termExpired = (working.day - fac.lastMarshalElectionDay) >= MARSHAL_TERM_DAYS
            val isForced = forceFactionId == fac.id
            if (!termExpired && marshalAlive && !isForced) continue

            val activeReason = when {
                isForced -> reason
                !marshalAlive -> "Chief of War Seat Vacant"
                else -> reason
            }

            val facNobles = working.nobles.filter { it.alive && it.factionId == fac.id }
            if (hasPlayer && spawnedElection == null) {
                val playerTactics = BannerlordProgressionEngine.skillLevel(working.hero, BannerSkill.TACTICS) / 25
                val playerLead = BannerlordProgressionEngine.skillLevel(working.hero, BannerSkill.LEADERSHIP) / 25
                val playerBaseVotes = (2 + working.clan.tier + (working.clan.vassalMerit / 22) + (working.hero.fame / 90) +
                    facNobles.count { it.favorWithPlayer >= 10 }).coerceAtLeast(2)
                val candidates = mutableListOf(
                    MarshalElectionCandidate(
                        candidateId = "PLAYER",
                        name = working.hero.name,
                        clanName = working.clan.clanName,
                        isPlayer = true,
                        prowess = working.hero.prowess,
                        leadership = maxOf(working.hero.leadership, playerLead),
                        tactics = maxOf(working.hero.tactics, playerTactics),
                        meritScore = working.clan.vassalMerit + working.hero.fame / 5,
                        baseSupportVotes = playerBaseVotes,
                        summary = if (working.clan.allegianceType == AllegianceType.RULER) {
                            "Reigning Sovereign • ${working.hero.fame} Fame"
                        } else {
                            "Renown ${working.clan.renown} • Merit ${working.clan.vassalMerit}"
                        }
                    )
                )
                facNobles
                    .filter { !it.isRuler }
                    .sortedByDescending { it.prowess * 8 + it.charisma * 4 + it.loyaltyToRuler / 3 }
                    .take(3)
                    .forEach { n ->
                        candidates.add(
                            MarshalElectionCandidate(
                                candidateId = n.id,
                                name = n.name,
                                clanName = n.clanName,
                                isPlayer = false,
                                prowess = n.prowess,
                                leadership = n.charisma,
                                tactics = (n.prowess + 1).coerceAtMost(6),
                                meritScore = n.loyaltyToRuler + n.prowess * 12,
                                baseSupportVotes = (2 + n.prowess + n.charisma / 2 + n.loyaltyToRuler / 28).coerceAtLeast(2),
                                summary = "${n.personality.label} • Prowess ${n.prowess} • Loyalty ${n.loyaltyToRuler}"
                            )
                        )
                    }
                spawnedElection = MarshalElectionState(
                    factionId = fac.id,
                    factionName = fac.name,
                    reason = activeReason,
                    nextElectionDay = working.day + MARSHAL_TERM_DAYS,
                    candidates = candidates
                )
                logs.add(0, CampaignLogEntry(working.day, "WAR COUNCIL: ${fac.name} summoned a Chief of War election ($activeReason)!", LogCategory.POLITICS))
            } else if (!hasPlayer) {
                val chosen = facNobles
                    .filter { !it.isRuler }
                    .maxByOrNull { it.prowess * 12 + it.charisma * 6 + it.loyaltyToRuler / 2 }
                    ?: facNobles.firstOrNull()
                if (chosen != null) {
                    nextFactions[i] = fac.copy(
                        chiefOfWarId = chosen.id,
                        chiefOfWarName = chosen.name,
                        lastMarshalElectionDay = working.day
                    )
                    logs.add(0, CampaignLogEntry(working.day, "${chosen.name} elected Chief of War of ${fac.name}.", LogCategory.POLITICS))
                }
            }
        }

        return working.copy(
            factions = nextFactions,
            pendingMarshalElection = spawnedElection,
            isPaused = if (spawnedElection != null && working.pendingMarshalElection == null) true else working.isPaused,
            chronicle = logs.take(40)
        )
    }

    fun castMarshalElectionVote(state: CampaignState, candidateId: String, extraInfluenceSpent: Int): Outcome {
        val election = state.pendingMarshalElection
            ?: return Outcome(state, "No active Chief of War election.", false)
        val cleanSpent = extraInfluenceSpent.coerceIn(0, state.clan.influence)
        val extraVotes = cleanSpent / 10
        val ranked = election.candidates.map { c ->
            val bonus = if (c.candidateId == candidateId) extraVotes + 2 else 0
            c to (c.baseSupportVotes + bonus)
        }
        val winnerPair = ranked.maxByOrNull { it.second }
            ?: return Outcome(state, "No candidates available for Marshal.", false)
        val winner = winnerPair.first

        val nextFactions = state.factions.map { f ->
            if (f.id == election.factionId) {
                f.copy(
                    chiefOfWarId = winner.candidateId,
                    chiefOfWarName = winner.name,
                    lastMarshalElectionDay = state.day
                )
            } else f
        }
        val msg = if (winner.isPlayer) {
            "MARSHAL OF THE REALM! ${winner.name} elected Chief of War of ${election.factionName} (${winnerPair.second} votes, 2-year term)!"
        } else {
            "${winner.name} elected Chief of War of ${election.factionName} (${winnerPair.second} votes)."
        }
        val log = CampaignLogEntry(state.day, msg, LogCategory.POLITICS)
        return Outcome(
            state.copy(
                factions = nextFactions,
                pendingMarshalElection = null,
                clan = state.clan.copy(
                    influence = state.clan.influence - cleanSpent + if (winner.isPlayer) 10 else 0,
                    renown = state.clan.renown + if (winner.isPlayer) 25 else 0
                ),
                hero = state.hero.copy(fame = state.hero.fame + if (winner.isPlayer) 20 else 0),
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            msg,
            winner.isPlayer
        )
    }

    fun isPlayerFactionCommander(state: CampaignState): Boolean {
        val myFacId = state.clan.allegianceFactionId ?: return false
        val myFac = state.factions.firstOrNull { it.id == myFacId } ?: return false
        return state.clan.allegianceType == AllegianceType.RULER || myFac.chiefOfWarId == "PLAYER"
    }

    /**
     * Faction Leader or elected Chief of War sets a realm-wide military directive:
     * Attack Settlement, Defend Stronghold, Rally/Muster Point, or Follow Marshal in Battle.
     */
    fun issueStrategicOrder(
        state: CampaignState,
        orderType: StrategicOrderType,
        settlementId: String? = null,
        targetX: Float? = null,
        targetY: Float? = null
    ): Outcome {
        val myFacId = state.clan.allegianceFactionId
            ?: return Outcome(state, "Join or rule a Kingdom to issue strategic directives.", false)
        val myFac = state.factions.firstOrNull { it.id == myFacId }
            ?: return Outcome(state, "Kingdom record not found.", false)
        if (!isPlayerFactionCommander(state)) {
            return Outcome(state, "Only the Faction Leader or elected Chief of War may issue realm war directives.", false)
        }

        val settlement = settlementId?.let { id -> state.settlements.firstOrNull { it.id == id } }
        var resolvedX = settlement?.x ?: targetX ?: state.playerX
        var resolvedY = settlement?.y ?: targetY ?: state.playerY
        if (orderType == StrategicOrderType.RALLY_POINT || orderType == StrategicOrderType.FOLLOW_MARSHAL) {
            val (clampedX, clampedY) = CalradiaNavGraph.clampToNearestLand(resolvedX, resolvedY)
            resolvedX = clampedX
            resolvedY = clampedY
        }

        val label = when (orderType) {
            StrategicOrderType.NONE -> ""
            StrategicOrderType.ATTACK_SETTLEMENT -> settlement?.name ?: "Target Stronghold"
            StrategicOrderType.DEFEND_SETTLEMENT -> settlement?.name ?: "Friendly Hold"
            StrategicOrderType.RALLY_POINT -> settlement?.name?.let { "Near $it" } ?: "Field Muster Point"
            StrategicOrderType.FOLLOW_MARSHAL -> "${state.hero.name}'s Banner"
        }

        val alliedFacIds = setOf(myFacId) + state.factions.filter { it.vassalOfFactionId == myFacId }.map { it.id }
        var redirected = 0
        val nextParties = state.worldParties.map { p ->
            if (p.type == WorldPartyType.LORD && p.factionId in alliedFacIds && p.defeatedUntilDay <= state.day && p.totalHealthy > 0) {
                redirected++
                when (orderType) {
                    StrategicOrderType.NONE -> p.copy(restingSettlementId = null, restingUntilDay = 0)
                    StrategicOrderType.ATTACK_SETTLEMENT -> {
                        val destX = settlement?.x ?: resolvedX
                        val destY = settlement?.y ?: resolvedY
                        p.copy(
                            targetX = destX,
                            targetY = destY,
                            targetSettlementId = settlement?.id,
                            aiState = PartyAiState.MARCH_TO_SIEGE,
                            restingSettlementId = null,
                            restingUntilDay = 0,
                            routeWaypoints = CalradiaNavGraph.findLandRoute(p.x, p.y, destX, destY)
                        )
                    }
                    StrategicOrderType.DEFEND_SETTLEMENT, StrategicOrderType.RALLY_POINT -> {
                        p.copy(
                            targetX = resolvedX,
                            targetY = resolvedY,
                            targetSettlementId = settlement?.id,
                            aiState = PartyAiState.ENGAGE,
                            restingSettlementId = null,
                            restingUntilDay = 0,
                            routeWaypoints = CalradiaNavGraph.findLandRoute(p.x, p.y, resolvedX, resolvedY)
                        )
                    }
                    StrategicOrderType.FOLLOW_MARSHAL -> {
                        val (fx, fy) = CalradiaNavGraph.clampToNearestLand(state.playerX, state.playerY)
                        p.copy(
                            targetX = fx,
                            targetY = fy,
                            targetSettlementId = null,
                            aiState = PartyAiState.ENGAGE,
                            restingSettlementId = null,
                            restingUntilDay = 0,
                            routeWaypoints = CalradiaNavGraph.findLandRoute(p.x, p.y, fx, fy)
                        )
                    }
                }
            } else p
        }

        val nextFactions = state.factions.map { f ->
            if (f.id == myFacId) {
                f.copy(
                    strategicOrder = orderType,
                    strategicTargetSettlementId = settlement?.id,
                    strategicTargetX = if (orderType == StrategicOrderType.NONE) null else resolvedX,
                    strategicTargetY = if (orderType == StrategicOrderType.NONE) null else resolvedY,
                    strategicTargetLabel = label
                )
            } else f
        }

        val msg = when (orderType) {
            StrategicOrderType.NONE -> "Released realm lords to autonomous frontier patrols."
            StrategicOrderType.ATTACK_SETTLEMENT -> "War Directive: Ordered $redirected warband(s) to besiege $label!"
            StrategicOrderType.DEFEND_SETTLEMENT -> "Defense Directive: Ordered $redirected warband(s) to defend $label!"
            StrategicOrderType.RALLY_POINT -> "Muster Directive: Summoned $redirected warband(s) to rally at $label!"
            StrategicOrderType.FOLLOW_MARSHAL -> "Marshal Call: Commanded $redirected warband(s) to follow ${state.hero.name} into battle!"
        }
        val log = CampaignLogEntry(state.day, msg, LogCategory.WAR)
        return Outcome(
            state.copy(
                factions = nextFactions,
                worldParties = nextParties,
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            msg,
            true
        )
    }
}
