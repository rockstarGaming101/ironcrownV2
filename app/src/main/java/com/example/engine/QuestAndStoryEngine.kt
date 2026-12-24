package com.example.engine

import com.example.data.BannerlordRpgCatalog
import com.example.data.CalradiaNavGraph
import com.example.data.WorldCatalog
import com.example.model.*
import java.util.UUID
import kotlin.random.Random

object QuestAndStoryEngine {

    data class QuestOutcome(
        val state: CampaignState,
        val message: String,
        val success: Boolean
    )

    fun completeTutorialStep(state: CampaignState, skipped: Boolean): QuestOutcome {
        if (state.story.tutorialCompleted) {
            return QuestOutcome(state, "Prologue tutorial is already complete.", false)
        }
        val remQuests = state.activeQuests.filterNot { it.id == "q_story_tutorial" || it.targetFactionOrGoodId == "TUTORIAL" }
        val goldGain = if (skipped) 150 else 280
        val fameGain = if (skipped) 15 else 18
        val renownGain = if (skipped) 10 else 18
        val msg = if (skipped) {
            "Skipped prologue drills (+150g & +15 Fame). Track Radagos's Slave-Train to rescue ${state.story.sisterName}!"
        } else {
            "Prologue Completed! (+280g & +18 Fame). Now rescue your sister ${state.story.sisterName}!"
        }
        val log = CampaignLogEntry(state.day, msg, LogCategory.CLAN)
        var next = state.copy(
            playerGold = state.playerGold + goldGain,
            activeQuests = remQuests,
            hero = state.hero.copy(fame = state.hero.fame + fameGain, xp = state.hero.xp + 30),
            clan = state.clan.copy(renown = state.clan.renown + renownGain),
            story = state.story.copy(
                chapter = maxOf(state.story.chapter, 2),
                tutorialCompleted = true,
                tutorialSkipped = skipped,
                completedChapters = (state.story.completedChapters + 1).distinct()
            ),
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
        next = evaluateStoryProgress(next)
        return QuestOutcome(next, msg, true)
    }

    fun establishClanFromWanderer(state: CampaignState): QuestOutcome {
        if (state.clan.clanFounded) {
            return QuestOutcome(state, "${state.clan.clanName} is already formally recognized across Calradia.", false)
        }
        val troops = CampaignEngine.totalHealthySize(state.playerTroops)
        val readyNormal = troops >= 10 && state.playerGold >= 500 && state.clan.renown >= 50
        val readyAfterRescue = state.story.sisterRescued && troops >= 8 && state.playerGold >= 350
        if (!readyNormal && !readyAfterRescue) {
            return QuestOutcome(
                state,
                "To establish your Clan Banner you need 10+ troops, 500 Denars & 50 Renown (or rescue your sister first with 8 troops & 350g).",
                false
            )
        }
        val charterCost = if (readyNormal) 250 else 150
        val log = CampaignLogEntry(
            state.day,
            "CLAN ESTABLISHED! ${state.hero.name} proclaimed ${state.clan.clanName} (Tier 1) before Calradia!",
            LogCategory.CLAN
        )
        var next = state.copy(
            playerGold = (state.playerGold - charterCost).coerceAtLeast(0),
            hero = state.hero.copy(fame = state.hero.fame + 25, xp = state.hero.xp + 45),
            clan = state.clan.copy(
                clanFounded = true,
                tier = maxOf(1, state.clan.tier),
                renown = maxOf(50, state.clan.renown) + 15,
                influence = state.clan.influence + 10
            ),
            story = state.story.copy(clanEstablished = true),
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
        next = evaluateStoryProgress(next)
        return QuestOutcome(
            next,
            "${next.clan.clanName} established (Clan Tier ${next.clan.tier})! +25 Fame & +10 Influence.",
            true
        )
    }

    fun evaluateStoryProgress(state: CampaignState): CampaignState {
        var st = state.story
        val logs = state.chronicle.toMutableList()
        var fameGain = 0
        var renownGain = 0
        var influenceGain = 0
        var nextParties = state.worldParties

        val ownedMajor = state.settlements.count { it.ownedByPlayer && it.type != SettlementType.VILLAGE }
        val armyCount = CampaignEngine.totalHealthySize(state.playerTroops)
        val favoredNobles = state.nobles.count { it.alive && it.favorWithPlayer >= 15 }
        val myFac = state.factions.firstOrNull { it.id == state.clan.allegianceFactionId }
        val realmGroupIds = if (myFac != null) {
            setOf(myFac.id) + state.factions.filter { it.vassalOfFactionId == myFac.id }.map { it.id }
        } else emptySet()
        val factionMajorFiefs = if (realmGroupIds.isNotEmpty()) {
            state.settlements.count { it.factionId in realmGroupIds && it.type != SettlementType.VILLAGE }
        } else 0
        val completedCh = st.completedChapters.toMutableSet()

        // Chapter 1 -> 2 (Tutorial / Practice Field or First Skirmish or Clues)
        if (st.chapter == 1 && (st.tutorialCompleted || st.tutorialSkipped || armyCount >= 18 || st.cluesGathered >= 3)) {
            completedCh.add(1)
            st = st.copy(
                chapter = 2,
                tutorialCompleted = true,
                completedChapters = completedCh.toList()
            )
            fameGain += 15; renownGain += 12
            logs.add(0, CampaignLogEntry(state.day, "STORY CH.II: Blood of Our Blood — hunt Radagos's Slave-Train to rescue ${st.sisterName}!", LogCategory.CLAN))
        }

        // Chapter 2 -> 3 (Rescue Sister or gather all 3 Banner clues)
        val sisterQuestDone = state.activeQuests.any { it.id == "q_story_sister_hostage" && it.progress >= it.targetCount }
        if (st.chapter == 2 && (st.sisterRescued || sisterQuestDone || st.cluesGathered >= 3)) {
            completedCh.add(2)
            st = st.copy(
                chapter = 3,
                sisterRescued = st.sisterRescued || sisterQuestDone,
                completedChapters = completedCh.toList()
            )
            fameGain += 25; renownGain += 18
            logs.add(0, CampaignLogEntry(state.day, "STORY CH.III: Family reunited! Rally your followers and Establish Your Clan Banner.", LogCategory.CLAN))
        }

        // Chapter 3 -> 4 (Found Clan / Tier 1+)
        if (st.chapter == 3 && (state.clan.clanFounded || state.clan.tier >= 1 || st.cluesGathered >= 3)) {
            completedCh.add(3)
            st = st.copy(
                chapter = 4,
                clanEstablished = true,
                completedChapters = completedCh.toList()
            )
            fameGain += 25; renownGain += 20; influenceGain += 10
            logs.add(0, CampaignLogEntry(state.day, "STORY CH.IV: Clan Banner raised! Seek the 3 fragments of Neretzes' Dragon Banner.", LogCategory.CLAN))
        }

        // Chapter 4 -> 5 (Gather 3 Pendraic Clues)
        if (st.chapter == 4 && (st.dragonBannerAssembled || st.cluesGathered >= 3)) {
            completedCh.add(4)
            st = st.copy(
                chapter = 5,
                dragonBannerAssembled = true,
                completedChapters = completedCh.toList()
            )
            fameGain += 35; renownGain += 25; influenceGain += 15
            logs.add(0, CampaignLogEntry(state.day, "STORY CH.V: Reforged Emperor Neretzes' Dragon Banner!", LogCategory.CLAN))
        }

        // Chapter 5 -> 6 (Unleash Conspiracy Arc)
        if (st.chapter == 5 && st.dragonBannerAssembled && (favoredNobles >= 1 || state.clan.tier >= 1 || ownedMajor >= 1)) {
            completedCh.add(5)
            st = st.copy(
                chapter = 6,
                conspiracyStrength = maxOf(st.conspiracyStrength, 25),
                completedChapters = completedCh.toList()
            )
            // Spawn 2 Conspiracy Warbands across Calradia
            val spawn1 = CalradiaNavGraph.clampToNearestLand(state.playerX + 165f, state.playerY + 110f)
            val spawn2 = CalradiaNavGraph.clampToNearestLand(state.playerX - 180f, state.playerY - 125f)
            val c1 = WorldParty(
                id = "party_conspiracy_${state.day}_1",
                name = "Conspiracy Warband",
                type = WorldPartyType.BANDIT,
                factionId = null,
                x = spawn1.first, y = spawn1.second,
                targetX = state.playerX, targetY = state.playerY,
                troops = listOf(PartyTroopStack("merc_sellsword", 14), PartyTroopStack("bandit_raider", 10)),
                gold = 850, speed = 82f, aiState = PartyAiState.HUNT_ENEMIES
            )
            val c2 = WorldParty(
                id = "party_conspiracy_${state.day}_2",
                name = "Conspiracy Assassins",
                type = WorldPartyType.BANDIT,
                factionId = null,
                x = spawn2.first, y = spawn2.second,
                targetX = state.playerX, targetY = state.playerY,
                troops = listOf(PartyTroopStack("merc_sellsword", 12), PartyTroopStack("merc_watchman", 6)),
                gold = 920, speed = 84f, aiState = PartyAiState.HUNT_ENEMIES
            )
            nextParties = nextParties + c1 + c2
            fameGain += 40; renownGain += 25; influenceGain += 15
            logs.add(0, CampaignLogEntry(state.day, "STORY CH.VI: Whispers of the Conspiracy! Hostile Conspiracy Warbands march against your house.", LogCategory.WAR))
        }

        // Chapter 6 -> 7 (Crush Conspiracy or Claim Standing)
        if (st.chapter == 6 && (st.conspiracyRaidsDefeated >= 2 || ownedMajor >= 1 || state.hero.fame >= 220)) {
            completedCh.add(6)
            st = st.copy(chapter = 7, completedChapters = completedCh.toList())
            fameGain += 45; renownGain += 30; influenceGain += 20
            logs.add(0, CampaignLogEntry(state.day, "STORY CH.VII: Crown or Oath — seize a fortress or swear high fealty at Tier 2+!", LogCategory.POLITICS))
        }

        // Chapter 7 -> 8 (Crown or Oath)
        if (st.chapter == 7 && (ownedMajor >= 1 || state.clan.allegianceType != AllegianceType.INDEPENDENT) && state.clan.tier >= 2) {
            completedCh.add(7)
            st = st.copy(chapter = 8, completedChapters = completedCh.toList())
            fameGain += 55; renownGain += 35; influenceGain += 25
            logs.add(0, CampaignLogEntry(state.day, "STORY CH.VIII: Breaking the Coalition — expand your officer corps and warbands!", LogCategory.POLITICS))
        }

        // Chapter 8 -> 9 (Breaking the Coalition)
        if (st.chapter == 8 && state.clan.tier >= 3 &&
            (state.clan.companionIds.size >= 2 || state.clan.caravans.isNotEmpty() || ownedMajor >= 2)
        ) {
            completedCh.add(8)
            st = st.copy(chapter = 9, completedChapters = completedCh.toList())
            fameGain += 70; renownGain += 45; influenceGain += 30
            logs.add(0, CampaignLogEntry(state.day, "STORY CH.IX: Forge of Sovereignty — govern 4+ fiefs and enact Kingdom Policies!", LogCategory.POLITICS))
        }

        // Chapter 9 -> 10 (Forge of Sovereignty)
        if (st.chapter == 9 && (ownedMajor >= 4 || factionMajorFiefs >= 8) && ((myFac?.activePolicies?.size ?: 0) >= 2 || state.clan.tier >= 4)) {
            completedCh.add(9)
            st = st.copy(chapter = 10, completedChapters = completedCh.toList())
            fameGain += 90; renownGain += 55; influenceGain += 35
            logs.add(0, CampaignLogEntry(state.day, "STORY CH.X: Twilight of Rivals — Calradia's old thrones tremble before your realm!", LogCategory.WAR))
        }

        // Chapter 10 -> 11 (Twilight of Rivals)
        if (st.chapter == 10 && (ownedMajor >= 6 || factionMajorFiefs >= 11) && state.hero.fame >= 600) {
            completedCh.add(10)
            st = st.copy(chapter = 11, completedChapters = completedCh.toList())
            fameGain += 120; renownGain += 70; influenceGain += 40
            logs.add(0, CampaignLogEntry(state.day, "STORY CH.XI: Heart of Calradia — unite 9+ strongholds and secure your noble lineage!", LogCategory.POLITICS))
        }

        // Chapter 11 -> 12 (Heart of Calradia -> Eternal Dynasty)
        if (st.chapter == 11 && (ownedMajor >= 9 || factionMajorFiefs >= 15) &&
            (state.clan.spouse != null || state.clan.children.isNotEmpty() || state.clan.vassalClansCreated > 0)
        ) {
            completedCh.add(11)
            completedCh.add(12)
            st = st.copy(chapter = 12, completedChapters = completedCh.toList())
            fameGain += 300; renownGain += 120; influenceGain += 50
            logs.add(0, CampaignLogEntry(state.day, "ETERNAL DYNASTY: Sovereign of Calradia! Endless multi-generation rule unlocked!", LogCategory.POLITICS))
        }

        return if (fameGain > 0 || st != state.story || nextParties != state.worldParties) {
            state.copy(
                story = st,
                hero = state.hero.copy(fame = state.hero.fame + fameGain),
                clan = state.clan.copy(renown = state.clan.renown + renownGain, influence = state.clan.influence + influenceGain),
                worldParties = nextParties,
                chronicle = logs.take(40)
            )
        } else state
    }

    fun gatherStoryClueAtSettlement(state: CampaignState, settlementId: String): QuestOutcome {
        val s = state.settlements.firstOrNull { it.id == settlementId }
            ?: return QuestOutcome(state, "Settlement not found.", false)
        val st = state.story
        if (st.cluesGathered >= 3) {
            val next = evaluateStoryProgress(state.copy(story = st.copy(dragonBannerAssembled = true)))
            return QuestOutcome(next, "All 3 Dragon Banner fragments have already been uncovered!", true)
        }
        val tag = s.culture.name
        if (tag in st.spokeWithCultureIds) {
            return QuestOutcome(
                state,
                "You already questioned ${s.culture.displayName} elders about the Battle of Pendraic. Speak to another realm's town!",
                false
            )
        }
        val nextClues = st.cluesGathered + 1
        val assembled = nextClues >= 3
        val msg = when (nextClues) {
            1 -> "Elders of ${s.name} recalled the Dragon Banner's golden finial lost near Battanian hills! (1/3)"
            2 -> "Veterans of ${s.name} revealed the shaft fragment's vault! One clue remains! (2/3)"
            else -> "You uncovered the final shard of Emperor Neretzes' Dragon Banner in ${s.name}! (3/3)"
        }
        val log = CampaignLogEntry(state.day, msg, LogCategory.CLAN)
        var next = state.copy(
            story = st.copy(
                cluesGathered = nextClues,
                spokeWithCultureIds = st.spokeWithCultureIds + tag,
                dragonBannerAssembled = assembled
            ),
            hero = state.hero.copy(fame = state.hero.fame + 10),
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
        next = BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.CHARM, 40)
        next = evaluateStoryProgress(next)
        return QuestOutcome(next, msg, true)
    }

    fun notablesForSettlement(settlement: Settlement): List<SettlementNotable> {
        val femaleNamesByCulture = mapOf(
            CultureId.EMPIRE to listOf("Zoana", "Cassia", "Aurelia", "Euphemia", "Theodora"),
            CultureId.VLANDIR to listOf("Maren", "Isabeau", "Giselle", "Melisande", "Aveline"),
            CultureId.STYRGJA to listOf("Svana", "Astrid", "Sigrun", "Freya", "Yrsa"),
            CultureId.BATTANIA to listOf("Morgain", "Brynna", "Rhiannon", "Isolde", "Maev"),
            CultureId.KHUZAAR to listOf("Sura", "Altani", "Borte", "Tuya", "Nergui"),
            CultureId.ASARAI to listOf("Layla", "Nadia", "Zahara", "Safiya", "Salma")
        )
        val maleNamesByCulture = mapOf(
            CultureId.EMPIRE to listOf("Nikephoros", "Photios", "Andronikos", "Basilios", "Kyriakos"),
            CultureId.VLANDIR to listOf("Gerrard", "Aldric", "Bertrand", "Godwin", "Thibaut"),
            CultureId.STYRGJA to listOf("Halvar", "Torgil", "Ragnar", "Biorn", "Eirik"),
            CultureId.BATTANIA to listOf("Cormac", "Taranis", "Brennus", "Gareth", "Cian"),
            CultureId.KHUZAAR to listOf("Subotai", "Temur", "Bayar", "Chagan", "Arban"),
            CultureId.ASARAI to listOf("Tariq", "Zayd", "Farid", "Karim", "Rashid")
        )
        val seed = kotlin.math.abs(settlement.id.hashCode())
        val fNames = femaleNamesByCulture[settlement.culture] ?: femaleNamesByCulture.getValue(CultureId.EMPIRE)
        val mNames = maleNamesByCulture[settlement.culture] ?: maleNamesByCulture.getValue(CultureId.EMPIRE)
        val condNote = when {
            settlement.isUnderSiege -> "These walls shudder under siege engines — every blade and loaf counts."
            settlement.raidedUntilDay > 0 -> "Raiders scorched our outskirts, yet folk still cling to stone and hearth."
            settlement.prosperity >= 4200 -> "Caravans pack our gates daily; coin flows freely through ${settlement.name}."
            else -> "Times are lean in ${settlement.name}, Warchief, though honest work awaits those with nerve."
        }

        return when (settlement.type) {
            SettlementType.TOWN -> listOf(
                SettlementNotable(
                    id = "notable_${settlement.id}_guild",
                    name = mNames[seed % mNames.size],
                    roleTitle = "Merchant Guildmaster",
                    factionTraitLabel = "Mercantile Guild • Honest",
                    settlementId = settlement.id,
                    culture = settlement.culture,
                    isFemale = false,
                    greeting = "Welcome to ${settlement.name}'s Guildhall. $condNote Need a trade or grain contract?",
                    offeredQuests = listOf(QuestType.ESCORT_CARGO, QuestType.DELIVER_GRAIN)
                ),
                SettlementNotable(
                    id = "notable_${settlement.id}_alder",
                    name = fNames[(seed + 1) % fNames.size],
                    roleTitle = "Town Alderman",
                    factionTraitLabel = "Civic Burgher • Charitable",
                    settlementId = settlement.id,
                    culture = settlement.culture,
                    isFemale = true,
                    greeting = "Well met, Warchief. Outlaws haunt the roads outside ${settlement.name}. Will you hear a civic plea?",
                    offeredQuests = listOf(QuestType.RESCUE_CAPTIVE, QuestType.HUNT_BANDITS)
                ),
                SettlementNotable(
                    id = "notable_${settlement.id}_watch",
                    name = mNames[(seed + 2) % mNames.size],
                    roleTitle = "Garrison Watch-Captain",
                    factionTraitLabel = "Veteran Levy • Bold",
                    settlementId = settlement.id,
                    culture = settlement.culture,
                    isFemale = false,
                    greeting = "Stand tall on the ramparts of ${settlement.name}. We need battle-tested banners for war patrols.",
                    offeredQuests = listOf(QuestType.AID_IN_WAR, QuestType.BOUNTY_LORD)
                )
            )
            SettlementType.CASTLE -> listOf(
                SettlementNotable(
                    id = "notable_${settlement.id}_castellan",
                    name = mNames[seed % mNames.size],
                    roleTitle = "Castle Castellan",
                    factionTraitLabel = "Keeper of Stores • Prudent",
                    settlementId = settlement.id,
                    culture = settlement.culture,
                    isFemale = false,
                    greeting = "The keep of ${settlement.name} holds fast, though our granaries and scouts need reinforcement.",
                    offeredQuests = listOf(QuestType.DELIVER_GRAIN, QuestType.AID_IN_WAR)
                ),
                SettlementNotable(
                    id = "notable_${settlement.id}_arms",
                    name = fNames[(seed + 1) % fNames.size],
                    roleTitle = "Master-at-Arms",
                    factionTraitLabel = "Garrison Marshal • Valor",
                    settlementId = settlement.id,
                    culture = settlement.culture,
                    isFemale = true,
                    greeting = "Scouts spotted brigands circling ${settlement.name}. Sharpen your steel and take a garrison writ.",
                    offeredQuests = listOf(QuestType.HUNT_BANDITS, QuestType.RESCUE_CAPTIVE)
                )
            )
            SettlementType.VILLAGE -> listOf(
                SettlementNotable(
                    id = "notable_${settlement.id}_headman",
                    name = mNames[seed % mNames.size],
                    roleTitle = "Village Headman",
                    factionTraitLabel = "Elder of ${settlement.name} • Stoic",
                    settlementId = settlement.id,
                    culture = settlement.culture,
                    isFemale = false,
                    greeting = "Blessings upon your banner, Warchief. $condNote Our cottages need aid.",
                    offeredQuests = listOf(QuestType.DELIVER_GRAIN, QuestType.HUNT_BANDITS)
                ),
                SettlementNotable(
                    id = "notable_${settlement.id}_crofter",
                    name = fNames[(seed + 2) % fNames.size],
                    roleTitle = "Master Crofter",
                    factionTraitLabel = "Rural Artisan • Hopeful",
                    settlementId = settlement.id,
                    culture = settlement.culture,
                    isFemale = true,
                    greeting = "My kin and neighbors depend on the harvest road from ${settlement.name}. Could you lend your sword?",
                    offeredQuests = listOf(QuestType.RESCUE_CAPTIVE, QuestType.ESCORT_CARGO)
                )
            )
        }
    }

    fun tavernKeeperForTown(settlement: Settlement): SettlementNotable {
        val keeperNames = mapOf(
            CultureId.EMPIRE to listOf("Constans", "Theophanes", "Eudoxia", "Stephanos"),
            CultureId.VLANDIR to listOf("Bram", "Gaston", "Odette", "Hector"),
            CultureId.STYRGJA to listOf("Rolf", "Snorri", "Hilda", "Torben"),
            CultureId.BATTANIA to listOf("Donal", "Finbar", "Maeve", "Cathal"),
            CultureId.KHUZAAR to listOf("Temujin", "Noyan", "Altun", "Erdene"),
            CultureId.ASARAI to listOf("Idris", "Marwan", "Samira", "Jafar")
        )
        val seed = kotlin.math.abs(settlement.id.hashCode())
        val pool = keeperNames[settlement.culture] ?: keeperNames.getValue(CultureId.EMPIRE)
        val keeperName = pool[(seed + 3) % pool.size]
        val rumor = when {
            settlement.isUnderSiege -> "Ale casks run dry while siege horns blow outside the walls!"
            settlement.tavernCompanionIds.isNotEmpty() -> "A scarred traveler sat by the hearth earlier—speak with them before they ride on."
            settlement.prosperity >= 4200 -> "Caravanners spend freely tonight; bounty rumors travel fast down the bar."
            else -> "Folks whisper of brigands along the trade road and nobles gathering in the Great Hall."
        }
        return SettlementNotable(
            id = "tavern_${settlement.id}_keeper",
            name = keeperName,
            roleTitle = "Tavernkeeper",
            factionTraitLabel = "Innkeeper • Well-Informed",
            settlementId = settlement.id,
            culture = settlement.culture,
            isFemale = false,
            greeting = "Pull up a bench in ${settlement.name}'s Tavern! $rumor Care for local work or road gossip?",
            offeredQuests = listOf(QuestType.HUNT_BANDITS, QuestType.RESCUE_CAPTIVE, QuestType.DELIVER_GRAIN)
        )
    }

    fun acceptQuestFromNotable(
        state: CampaignState,
        settlementId: String,
        notable: SettlementNotable,
        questType: QuestType
    ): QuestOutcome {
        val out = acceptRichSettlementQuest(state, settlementId, questType)
        if (!out.success) return out
        val latest = out.state.activeQuests.lastOrNull() ?: return out
        val updated = latest.copy(
            title = "${notable.name}'s Request: ${latest.title}",
            description = "[${notable.roleTitle} ${notable.name}] ${latest.description}",
            giverNotableName = notable.name
        )
        return out.copy(
            state = out.state.copy(
                activeQuests = out.state.activeQuests.dropLast(1) + updated
            ),
            message = "${notable.name} (${notable.roleTitle}): Accepted ${latest.title}"
        )
    }

    fun acceptRichSettlementQuest(state: CampaignState, settlementId: String, preferredType: QuestType? = null): QuestOutcome {
        val s = state.settlements.firstOrNull { it.id == settlementId }
            ?: return QuestOutcome(state, "Settlement not found.", false)
        if (state.activeQuests.any { it.giverSettlementId == settlementId && !it.id.startsWith("q_story_") }) {
            return QuestOutcome(state, "You already hold an active contract from ${s.name}.", false)
        }

        val towns = state.settlements.filter { it.type == SettlementType.TOWN && it.id != s.id }
        val chosenType = preferredType ?: listOf(
            QuestType.HUNT_BANDITS,
            QuestType.DELIVER_GRAIN,
            QuestType.ESCORT_CARGO,
            QuestType.RESCUE_CAPTIVE,
            QuestType.AID_IN_WAR
        ).random()

        var nextParties = state.worldParties
        val quest: ActiveQuest = when (chosenType) {
            QuestType.ESCORT_CARGO -> {
                val dest = towns.randomOrNull() ?: s
                ActiveQuest(
                    id = "q_${UUID.randomUUID().toString().take(6)}",
                    type = QuestType.ESCORT_CARGO,
                    title = "Transport Caravan Cargo -> ${dest.name}",
                    description = "Deliver guild freight safely from ${s.name} to ${dest.name} overland.",
                    giverSettlementId = s.id,
                    giverSettlementName = s.name,
                    targetFactionOrGoodId = dest.id,
                    targetCount = 1,
                    rewardGold = 780,
                    rewardRenown = 14,
                    expiresDay = state.day + 22,
                    destinationSettlementId = dest.id
                )
            }
            QuestType.RESCUE_CAPTIVE -> {
                val (rx, ry) = CalradiaNavGraph.clampToNearestLand(s.x + Random.nextInt(-190, 191), s.y + Random.nextInt(-190, 191))
                val pid = "bandit_kidnap_${UUID.randomUUID().toString().take(5)}"
                val kidnapper = WorldParty(
                    id = pid,
                    name = "Ransom Kidnappers (${s.name})",
                    type = WorldPartyType.BANDIT,
                    factionId = null,
                    x = rx,
                    y = ry,
                    targetX = rx + 60f,
                    targetY = ry - 45f,
                    troops = listOf(
                        PartyTroopStack("bandit_looter", 10),
                        PartyTroopStack("bandit_raider", 5)
                    ),
                    gold = 350,
                    speed = 78f,
                    aiState = PartyAiState.RAID
                )
                nextParties = nextParties + kidnapper
                ActiveQuest(
                    id = "q_${UUID.randomUUID().toString().take(6)}",
                    type = QuestType.RESCUE_CAPTIVE,
                    title = "Rescue Kidnapped Kin near ${s.name}",
                    description = "Hunt down the 'Ransom Kidnappers (${s.name})' camp and free the notable's daughter!",
                    giverSettlementId = s.id,
                    giverSettlementName = s.name,
                    targetFactionOrGoodId = pid,
                    targetCount = 1,
                    rewardGold = 920,
                    rewardRenown = 18,
                    expiresDay = state.day + 24,
                    targetPartyId = pid
                )
            }
            QuestType.AID_IN_WAR, QuestType.BOUNTY_LORD -> {
                val fac = state.factions.firstOrNull { it.id == s.factionId }
                val warEnemyId = fac?.warsWith?.firstOrNull()
                    ?: state.factions.firstOrNull { it.id != s.factionId }?.id
                    ?: "fac_khuzaar"
                val enemyName = state.factions.firstOrNull { it.id == warEnemyId }?.name ?: "Enemy Realm"
                val giverNoble = state.nobles.firstOrNull { it.factionId == s.factionId && it.alive }
                val isBounty = chosenType == QuestType.BOUNTY_LORD
                ActiveQuest(
                    id = "q_${UUID.randomUUID().toString().take(6)}",
                    type = chosenType,
                    title = if (isBounty) "Break $enemyName Raiders" else "Aid ${fac?.name ?: "Realm"} vs $enemyName",
                    description = if (isBounty) {
                        "Strike a war party of $enemyName on the march (+14 Noble Favor & 1,100g!)."
                    } else {
                        "Defeat 2 enemy warbands or caravans of $enemyName (+14 Noble Favor & Influence!)."
                    },
                    giverSettlementId = s.id,
                    giverSettlementName = s.name,
                    targetFactionOrGoodId = warEnemyId,
                    targetCount = if (isBounty) 1 else 2,
                    rewardGold = if (isBounty) 1100 else 1150,
                    rewardRenown = if (isBounty) 22 else 24,
                    expiresDay = state.day + 28,
                    giverNobleId = giverNoble?.id
                )
            }
            QuestType.DELIVER_GRAIN -> ActiveQuest(
                id = "q_${UUID.randomUUID().toString().take(6)}",
                type = QuestType.DELIVER_GRAIN,
                title = "Grain Shipment for ${s.name}",
                description = "Sell 8 units of Grain at ${s.name}'s market.",
                giverSettlementId = s.id,
                giverSettlementName = s.name,
                targetFactionOrGoodId = TradeGoodId.GRAIN.name,
                targetCount = 8,
                rewardGold = 520,
                rewardRenown = 10,
                expiresDay = state.day + 18
            )
            else -> ActiveQuest(
                id = "q_${UUID.randomUUID().toString().take(6)}",
                type = QuestType.HUNT_BANDITS,
                title = "Clear Marauders near ${s.name}",
                description = "Defeat 2 bandit or raider bands threatening local roads.",
                giverSettlementId = s.id,
                giverSettlementName = s.name,
                targetFactionOrGoodId = "bandit",
                targetCount = 2,
                rewardGold = 680,
                rewardRenown = 14,
                expiresDay = state.day + 20
            )
        }

        return QuestOutcome(
            state.copy(
                worldParties = nextParties,
                activeQuests = state.activeQuests + quest
            ),
            "Accepted Contract: ${quest.title}",
            true
        )
    }

    fun checkCargoArrival(state: CampaignState, settlementId: String): Pair<CampaignState, String?> {
        val completed = state.activeQuests.filter {
            it.type == QuestType.ESCORT_CARGO && it.destinationSettlementId == settlementId
        }
        if (completed.isEmpty()) return state to null

        val gold = completed.sumOf { it.rewardGold }
        val renown = completed.sumOf { it.rewardRenown }
        val remaining = state.activeQuests.filterNot { it in completed }
        val log = CampaignLogEntry(state.day, "Completed Guild Cargo Haul! +${gold}g & +${renown} Fame.", LogCategory.TRADE)
        var next = state.copy(
            playerGold = state.playerGold + gold,
            activeQuests = remaining,
            hero = state.hero.copy(fame = state.hero.fame + renown),
            clan = state.clan.copy(renown = state.clan.renown + renown),
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
        next = BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.TRADE, 55)
        next = BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.RIDING, 35)
        next = evaluateStoryProgress(next)
        return next to "Cargo Delivered! +${gold} Denars & +${renown} Fame!"
    }

    fun claimQuestReward(state: CampaignState, questId: String): QuestOutcome {
        val q = state.activeQuests.firstOrNull { it.id == questId && it.progress >= it.targetCount }
            ?: return QuestOutcome(state, "Quest not yet ready to claim.", false)

        val nextNobles = if (q.giverNobleId != null) {
            state.nobles.map { n ->
                if (n.id == q.giverNobleId) n.copy(favorWithPlayer = (n.favorWithPlayer + 14).coerceAtMost(100)) else n
            }
        } else state.nobles

        val nextSettlements = if (q.giverNotableName != null && q.giverSettlementId.isNotBlank()) {
            state.settlements.map { s ->
                if (s.id == q.giverSettlementId) {
                    s.copy(
                        prosperity = (s.prosperity + 15).coerceAtMost(9500),
                        loyalty = (s.loyalty + 4).coerceAtMost(100)
                    )
                } else s
            }
        } else state.settlements

        var nextStory = state.story
        var nextSiblings = state.clan.siblings
        if (q.id == "q_story_sister_hostage" || q.targetFactionOrGoodId == "STORY_SISTER") {
            nextStory = nextStory.copy(sisterRescued = true)
            if (nextSiblings.none { it.id == "sib_sister" }) {
                nextSiblings = nextSiblings + HeirMember(
                    id = "sib_sister",
                    name = state.story.sisterName,
                    relation = "Sister",
                    culture = state.hero.culture,
                    age = 19,
                    isFemale = true,
                    vigor = 3,
                    control = 3,
                    endurance = 3,
                    cunning = 4,
                    social = 5,
                    intelligence = 4,
                    educationStage = 4,
                    traitTag = "Rescued Kin",
                    attackBonus = 16,
                    armorBonus = 12
                )
            }
        } else if (q.id == "q_story_tutorial" || q.targetFactionOrGoodId == "TUTORIAL") {
            nextStory = nextStory.copy(tutorialCompleted = true)
        }

        val reunionLog = if (q.id == "q_story_sister_hostage" || q.targetFactionOrGoodId == "STORY_SISTER") {
            listOf(CampaignLogEntry(state.day, "FAMILY REUNION: ${state.story.sisterName} freed from Radagos's slavers!", LogCategory.CLAN))
        } else emptyList()

        val infGain = if (q.type == QuestType.AID_IN_WAR || q.type == QuestType.BOUNTY_LORD) 16 else 6
        var next = state.copy(
            playerGold = state.playerGold + q.rewardGold,
            nobles = nextNobles,
            settlements = nextSettlements,
            hero = state.hero.copy(fame = state.hero.fame + q.rewardRenown),
            clan = state.clan.copy(
                renown = state.clan.renown + q.rewardRenown,
                influence = state.clan.influence + infGain,
                siblings = nextSiblings
            ),
            story = nextStory,
            activeQuests = state.activeQuests - q,
            chronicle = (reunionLog + state.chronicle).take(40)
        )
        next = BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.CHARM, 42)
        next = evaluateStoryProgress(next)
        val extraFavorMsg = if (q.giverNobleId != null) " (+14 Noble Favor!)" else ""
        val extraNotableMsg = if (q.giverNotableName != null) " (+15 Prosperity & +4 Loyalty in ${q.giverSettlementName}!)" else ""
        val extraReunionMsg = if (q.id == "q_story_sister_hostage" || q.targetFactionOrGoodId == "STORY_SISTER") {
            " ${state.story.sisterName} reunited with your household!"
        } else ""
        return QuestOutcome(next, "Contract Fulfilled! +${q.rewardGold} Denars, +${q.rewardRenown} Fame$extraFavorMsg$extraNotableMsg$extraReunionMsg.", true)
    }

    fun acceptQuestFromNoble(state: CampaignState, nobleId: String, questType: QuestType): QuestOutcome {
        val noble = state.nobles.firstOrNull { it.id == nobleId && it.alive }
            ?: return QuestOutcome(state, "Warchief is unavailable.", false)
        if (state.activeQuests.any { it.giverNobleId == nobleId }) {
            return QuestOutcome(state, "You already carry an active task for ${noble.title} ${noble.name}.", false)
        }
        val home = state.settlements.firstOrNull { it.id == noble.homeSettlementId } ?: state.settlements.firstOrNull()
        val fac = state.factions.firstOrNull { it.id == noble.factionId }
        var nextParties = state.worldParties
        val quest = when (questType) {
            QuestType.DELIVER_GRAIN -> ActiveQuest(
                id = "q_${UUID.randomUUID().toString().take(6)}",
                type = QuestType.DELIVER_GRAIN,
                title = "${noble.name}'s Grain Levy (${home?.name ?: "Fief"})",
                description = "Sell 8 units of Grain at ${home?.name ?: "home town"} (+14 Favor with ${noble.name}).",
                giverSettlementId = home?.id ?: "",
                giverSettlementName = home?.name ?: "Court",
                targetFactionOrGoodId = TradeGoodId.GRAIN.name,
                targetCount = 8,
                rewardGold = 580,
                rewardRenown = 12,
                expiresDay = state.day + 20,
                giverNobleId = noble.id
            )
            QuestType.HUNT_BANDITS -> ActiveQuest(
                id = "q_${UUID.randomUUID().toString().take(6)}",
                type = QuestType.HUNT_BANDITS,
                title = "Clear Roads for ${noble.name}",
                description = "Defeat 2 bandit hosts raiding ${home?.name ?: "Calradian"} roads (+14 Favor).",
                giverSettlementId = home?.id ?: "",
                giverSettlementName = home?.name ?: "Court",
                targetFactionOrGoodId = "bandit",
                targetCount = 2,
                rewardGold = 720,
                rewardRenown = 15,
                expiresDay = state.day + 22,
                giverNobleId = noble.id
            )
            QuestType.RESCUE_CAPTIVE -> {
                val baseX = home?.x ?: state.playerX
                val baseY = home?.y ?: state.playerY
                val (rx, ry) = CalradiaNavGraph.clampToNearestLand(baseX + Random.nextInt(-180, 181), baseY + Random.nextInt(-180, 181))
                val pid = "bandit_noble_kidnap_${UUID.randomUUID().toString().take(5)}"
                val kidnapper = WorldParty(
                    id = pid,
                    name = "Ransom Brigands (${noble.name})",
                    type = WorldPartyType.BANDIT,
                    factionId = null,
                    x = rx,
                    y = ry,
                    targetX = rx + 50f,
                    targetY = ry - 40f,
                    troops = listOf(
                        PartyTroopStack("bandit_looter", 11),
                        PartyTroopStack("bandit_raider", 6)
                    ),
                    gold = 420,
                    speed = 78f,
                    aiState = PartyAiState.RAID
                )
                nextParties = nextParties + kidnapper
                ActiveQuest(
                    id = "q_${UUID.randomUUID().toString().take(6)}",
                    type = QuestType.RESCUE_CAPTIVE,
                    title = "Rescue ${noble.name}'s Kin",
                    description = "Defeat 'Ransom Brigands (${noble.name})' and return their captive kinsman (+14 Favor!).",
                    giverSettlementId = home?.id ?: "",
                    giverSettlementName = home?.name ?: "Court",
                    targetFactionOrGoodId = pid,
                    targetCount = 1,
                    rewardGold = 980,
                    rewardRenown = 20,
                    expiresDay = state.day + 24,
                    targetPartyId = pid,
                    giverNobleId = noble.id
                )
            }
            else -> {
                val warEnemyId = fac?.warsWith?.firstOrNull()
                    ?: state.factions.firstOrNull { it.id != noble.factionId }?.id
                    ?: "fac_khuzaar"
                val enemyName = state.factions.firstOrNull { it.id == warEnemyId }?.name ?: "Enemy Realm"
                val isBounty = questType == QuestType.BOUNTY_LORD
                ActiveQuest(
                    id = "q_${UUID.randomUUID().toString().take(6)}",
                    type = if (isBounty) QuestType.BOUNTY_LORD else QuestType.AID_IN_WAR,
                    title = if (isBounty) "Bounty for ${noble.name}: $enemyName" else "War Aid for ${noble.title} ${noble.name} vs $enemyName",
                    description = if (isBounty) {
                        "Defeat a war party of $enemyName on the field (+14 Favor with ${noble.name} & +16 Influence!)."
                    } else {
                        "Defeat 2 warbands or caravans of $enemyName (+14 Favor with ${noble.name} & +16 Influence!)."
                    },
                    giverSettlementId = home?.id ?: "",
                    giverSettlementName = home?.name ?: "Court",
                    targetFactionOrGoodId = warEnemyId,
                    targetCount = if (isBounty) 1 else 2,
                    rewardGold = if (isBounty) 1150 else 1250,
                    rewardRenown = if (isBounty) 22 else 25,
                    expiresDay = state.day + 28,
                    giverNobleId = noble.id
                )
            }
        }
        return QuestOutcome(
            state.copy(
                worldParties = nextParties,
                activeQuests = state.activeQuests + quest
            ),
            "Accepted Contract: ${quest.title}",
            true
        )
    }
}
