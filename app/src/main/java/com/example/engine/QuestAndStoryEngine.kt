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

    fun evaluateStoryProgress(state: CampaignState): CampaignState {
        var st = state.story
        val logs = state.chronicle.toMutableList()
        var fameGain = 0
        var renownGain = 0
        var influenceGain = 0

        val ownedMajor = state.settlements.count { it.ownedByPlayer && it.type != SettlementType.VILLAGE }
        val armyCount = CampaignEngine.totalHealthySize(state.playerTroops)
        val favoredNobles = state.nobles.count { it.alive && it.favorWithPlayer >= 15 }

        // Chapter 1 -> 2
        if (st.chapter == 1 && (state.clan.tier >= 1 || armyCount >= 18) && st.cluesGathered >= 3) {
            st = st.copy(
                chapter = 2,
                completedChapters = (st.completedChapters + 1).distinct()
            )
            fameGain += 20; renownGain += 15
            logs.add(0, CampaignLogEntry(state.day, "STORY CH.II: Learned of the three Dragon Banner fragments!", LogCategory.CLAN))
        }

        // Chapter 2 -> 3
        if (st.chapter == 2 && (st.dragonBannerAssembled || (st.cluesGathered >= 3 && favoredNobles >= 2))) {
            st = st.copy(
                chapter = 3,
                dragonBannerAssembled = true,
                completedChapters = (st.completedChapters + 2).distinct()
            )
            fameGain += 35; renownGain += 25; influenceGain += 15
            logs.add(0, CampaignLogEntry(state.day, "STORY CH.III: Assembled Neretzes' Dragon Banner!", LogCategory.CLAN))
        }

        // Chapter 3 -> 4
        if (st.chapter == 3 && (ownedMajor >= 1 || (state.clan.allegianceType == AllegianceType.RULER && state.clan.tier >= 2))) {
            st = st.copy(
                chapter = 4,
                completedChapters = (st.completedChapters + 3).distinct()
            )
            fameGain += 45; renownGain += 30; influenceGain += 25
            logs.add(0, CampaignLogEntry(state.day, "STORY CH.IV: Claimed the Ironcrown mandate across Calradia!", LogCategory.POLITICS))
        }

        // Chapter 4 -> 5
        if (st.chapter == 4 && ownedMajor >= 4) {
            st = st.copy(
                chapter = 5,
                completedChapters = (st.completedChapters + 4 + 5).distinct()
            )
            fameGain += 150; renownGain += 80; influenceGain += 50
            logs.add(0, CampaignLogEntry(state.day, "EPILOGUE: Sovereign of Calradia! Your dynasty reigns supreme.", LogCategory.POLITICS))
        }

        return if (fameGain > 0 || st != state.story) {
            state.copy(
                story = st,
                hero = state.hero.copy(fame = state.hero.fame + fameGain),
                clan = state.clan.copy(renown = state.clan.renown + renownGain, influence = state.clan.influence + influenceGain),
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

    fun acceptRichSettlementQuest(state: CampaignState, settlementId: String, preferredType: QuestType? = null): QuestOutcome {
        val s = state.settlements.firstOrNull { it.id == settlementId }
            ?: return QuestOutcome(state, "Settlement not found.", false)
        if (state.activeQuests.any { it.giverSettlementId == settlementId }) {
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
            QuestType.AID_IN_WAR -> {
                val fac = state.factions.firstOrNull { it.id == s.factionId }
                val warEnemyId = fac?.warsWith?.firstOrNull()
                    ?: state.factions.firstOrNull { it.id != s.factionId }?.id
                    ?: "fac_khuzaar"
                val enemyName = state.factions.firstOrNull { it.id == warEnemyId }?.name ?: "Enemy Realm"
                val giverNoble = state.nobles.firstOrNull { it.factionId == s.factionId && it.alive }
                ActiveQuest(
                    id = "q_${UUID.randomUUID().toString().take(6)}",
                    type = QuestType.AID_IN_WAR,
                    title = "Aid ${fac?.name ?: "Realm"} vs $enemyName",
                    description = "Defeat 2 enemy warbands or caravans of $enemyName (+14 Noble Favor & Influence!).",
                    giverSettlementId = s.id,
                    giverSettlementName = s.name,
                    targetFactionOrGoodId = warEnemyId,
                    targetCount = 2,
                    rewardGold = 1150,
                    rewardRenown = 24,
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

        val infGain = if (q.type == QuestType.AID_IN_WAR) 16 else 4
        var next = state.copy(
            playerGold = state.playerGold + q.rewardGold,
            nobles = nextNobles,
            hero = state.hero.copy(fame = state.hero.fame + q.rewardRenown),
            clan = state.clan.copy(renown = state.clan.renown + q.rewardRenown, influence = state.clan.influence + infGain),
            activeQuests = state.activeQuests - q
        )
        next = BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.CHARM, 42)
        next = evaluateStoryProgress(next)
        val extraFavorMsg = if (q.giverNobleId != null) " (+14 Noble Favor!)" else ""
        return QuestOutcome(next, "Contract Fulfilled! +${q.rewardGold} Denars, +${q.rewardRenown} Fame$extraFavorMsg.", true)
    }

    fun acceptQuestFromNoble(state: CampaignState, nobleId: String, questType: QuestType): QuestOutcome {
        val noble = state.nobles.firstOrNull { it.id == nobleId && it.alive }
            ?: return QuestOutcome(state, "Warchief is unavailable.", false)
        if (state.activeQuests.any { it.giverNobleId == nobleId }) {
            return QuestOutcome(state, "You already carry an active task for ${noble.title} ${noble.name}.", false)
        }
        val home = state.settlements.firstOrNull { it.id == noble.homeSettlementId } ?: state.settlements.firstOrNull()
        val fac = state.factions.firstOrNull { it.id == noble.factionId }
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
            else -> {
                val warEnemyId = fac?.warsWith?.firstOrNull()
                    ?: state.factions.firstOrNull { it.id != noble.factionId }?.id
                    ?: "fac_khuzaar"
                val enemyName = state.factions.firstOrNull { it.id == warEnemyId }?.name ?: "Enemy Realm"
                ActiveQuest(
                    id = "q_${UUID.randomUUID().toString().take(6)}",
                    type = QuestType.AID_IN_WAR,
                    title = "War Aid for ${noble.title} ${noble.name} vs $enemyName",
                    description = "Defeat 2 warbands or caravans of $enemyName (+14 Favor with ${noble.name} & +16 Influence!).",
                    giverSettlementId = home?.id ?: "",
                    giverSettlementName = home?.name ?: "Court",
                    targetFactionOrGoodId = warEnemyId,
                    targetCount = 2,
                    rewardGold = 1250,
                    rewardRenown = 25,
                    expiresDay = state.day + 28,
                    giverNobleId = noble.id
                )
            }
        }
        return QuestOutcome(
            state.copy(activeQuests = state.activeQuests + quest),
            "Accepted Contract: ${quest.title}",
            true
        )
    }
}
