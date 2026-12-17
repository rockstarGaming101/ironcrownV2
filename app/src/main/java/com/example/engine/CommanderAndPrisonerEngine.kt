package com.example.engine

import com.example.data.CalradiaNavGraph
import com.example.data.WorldCatalog
import com.example.model.*
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

object CommanderAndPrisonerEngine {

    data class ActionOutcome(
        val state: CampaignState,
        val message: String,
        val success: Boolean
    )

    fun assignFormationCaptain(
        state: CampaignState,
        companionId: String,
        formation: TroopFormation?
    ): ActionOutcome {
        val cmd = WorldCatalog.findCommander(state, companionId)
            ?: return ActionOutcome(state, "Commander not found.", false)
        val nextRoles = state.commanderRoles.toMutableMap()
        if (formation == null) {
            nextRoles.remove(companionId)
            return ActionOutcome(
                state.copy(commanderRoles = nextRoles),
                "${cmd.name} relieved from formation command.",
                true
            )
        }
        // Only one captain per formation
        nextRoles.entries.removeAll { it.value == formation }
        nextRoles[companionId] = formation
        return ActionOutcome(
            state.copy(commanderRoles = nextRoles),
            "${cmd.name} appointed Captain of ${formation.label} (+18% Combat Power)!",
            true
        )
    }

    fun dispatchCommanderParty(
        state: CampaignState,
        companionId: String,
        transferCount: Int = 12
    ): ActionOutcome {
        val cmd = WorldCatalog.findCommander(state, companionId)
            ?: return ActionOutcome(state, "Commander not found.", false)
        if (state.dispatchedCommanders.containsKey(companionId)) {
            return ActionOutcome(state, "${cmd.name} is already leading a warband in the field.", false)
        }
        val healthyTotal = CampaignEngine.totalHealthySize(state.playerTroops)
        if (healthyTotal < 8) {
            return ActionOutcome(state, "Keep at least 8 healthy troops in your main warband before splitting off a commander.", false)
        }

        val desired = min(transferCount, healthyTotal - 4).coerceAtLeast(4)
        var remainingToGive = desired
        val givenTroops = mutableListOf<PartyTroopStack>()
        val updatedPlayerTroops = mutableListOf<PartyTroopStack>()

        state.playerTroops.forEach { stack ->
            if (remainingToGive > 0 && stack.healthyCount > 0) {
                val take = min(remainingToGive, stack.healthyCount)
                remainingToGive -= take
                givenTroops.add(PartyTroopStack(stack.troopId, healthyCount = take))
                val remHealthy = stack.healthyCount - take
                if (remHealthy + stack.woundedCount > 0) {
                    updatedPlayerTroops.add(stack.copy(healthyCount = remHealthy))
                }
            } else {
                updatedPlayerTroops.add(stack)
            }
        }

        val (sx, sy) = CalradiaNavGraph.clampToNearestLand(state.playerX + 26f, state.playerY + 18f)
        val partyId = "cmd_party_${companionId}_${state.day}"
        val myFac = state.clan.allegianceFactionId ?: "player_clan"
        val party = WorldParty(
            id = partyId,
            name = "${cmd.name}'s Detachment",
            type = WorldPartyType.COMMANDER,
            factionId = myFac,
            x = sx,
            y = sy,
            targetX = sx + 90f,
            targetY = sy - 50f,
            troops = givenTroops,
            gold = 400,
            speed = 96f,
            aiState = PartyAiState.HUNT_ENEMIES,
            commanderId = companionId,
            homeCulture = cmd.culture
        )

        val log = CampaignLogEntry(
            state.day,
            "Dispatched ${cmd.name} ${cmd.epithet} with ${givenTroops.sumOf { it.healthyCount }} soldiers to patrol Calradia.",
            LogCategory.CLAN
        )
        val nextRoles = state.commanderRoles.toMutableMap().apply { remove(companionId) }
        return ActionOutcome(
            state.copy(
                playerTroops = updatedPlayerTroops,
                worldParties = state.worldParties + party,
                commanderRoles = nextRoles,
                dispatchedCommanders = state.dispatchedCommanders + (companionId to partyId),
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            "${cmd.name} rode out with ${givenTroops.sumOf { it.healthyCount }} troops to hunt enemies!",
            true
        )
    }

    fun recallCommanderParty(state: CampaignState, companionId: String): ActionOutcome {
        val cmd = WorldCatalog.findCommander(state, companionId)
            ?: return ActionOutcome(state, "Commander not found.", false)
        val partyId = state.dispatchedCommanders[companionId]
            ?: return ActionOutcome(state, "${cmd.name} is already with your main party.", false)
        val fieldParty = state.worldParties.firstOrNull { it.id == partyId }

        val mergedMap = state.playerTroops.associateBy { it.troopId }.toMutableMap()
        var lootGold = 0
        if (fieldParty != null) {
            fieldParty.troops.forEach { st ->
                val ex = mergedMap[st.troopId]
                mergedMap[st.troopId] = if (ex != null) {
                    ex.copy(healthyCount = ex.healthyCount + st.healthyCount, woundedCount = ex.woundedCount + st.woundedCount)
                } else st
            }
            lootGold = (fieldParty.gold - 400).coerceAtLeast(0)
        }

        val log = CampaignLogEntry(state.day, "Recalled ${cmd.name}'s detachment back to your main banner.", LogCategory.CLAN)
        return ActionOutcome(
            state.copy(
                playerGold = state.playerGold + lootGold,
                playerTroops = mergedMap.values.toList(),
                worldParties = state.worldParties.filterNot { it.id == partyId },
                dispatchedCommanders = state.dispatchedCommanders - companionId,
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            "${cmd.name} rejoined your warband${if (lootGold > 0) " (+${lootGold}g spoils)" else ""}!",
            true
        )
    }

    fun ransomCapturedLord(state: CampaignState, lordId: String): ActionOutcome {
        val lord = state.capturedLords.firstOrNull { it.id == lordId }
            ?: return ActionOutcome(state, "Prisoner not found.", false)
        val chaMult = 1f + state.hero.charisma * 0.05f
        val gold = (lord.ransomValue * chaMult).roundToInt()
        val relMap = state.clan.relationWithFactions.toMutableMap()
        if (lord.factionId != null) {
            relMap[lord.factionId] = ((relMap[lord.factionId] ?: 0) + 5).coerceIn(-100, 100)
        }
        val log = CampaignLogEntry(state.day, "Ransomed captive ${lord.name} for $gold Denars.", LogCategory.POLITICS)
        return ActionOutcome(
            state.copy(
                playerGold = state.playerGold + gold,
                capturedLords = state.capturedLords.filterNot { it.id == lordId },
                hero = state.hero.copy(fame = state.hero.fame + 4),
                clan = state.clan.copy(relationWithFactions = relMap),
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            "Received +$gold Denars ransom for ${lord.name}.",
            true
        )
    }

    fun releaseCapturedLord(state: CampaignState, lordId: String): ActionOutcome {
        val lord = state.capturedLords.firstOrNull { it.id == lordId }
            ?: return ActionOutcome(state, "Prisoner not found.", false)
        val relMap = state.clan.relationWithFactions.toMutableMap()
        if (lord.factionId != null) {
            relMap[lord.factionId] = ((relMap[lord.factionId] ?: 0) + 16).coerceIn(-100, 100)
        }
        val cleanName = lord.name.removeSuffix("'s Host").trim()
        val charmMult = if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_chm_likable")) 1.25f else 1f
        val favorGain = (22 * charmMult).roundToInt()
        var matchedNobleName: String? = null
        val nextNobles = state.nobles.map { n ->
            if (n.alive && (n.partyId == lord.sourcePartyId || n.name.equals(cleanName, ignoreCase = true))) {
                matchedNobleName = "${n.title} ${n.name}"
                n.copy(favorWithPlayer = (n.favorWithPlayer + favorGain).coerceIn(-100, 100))
            } else n
        }
        val nobleNote = matchedNobleName?.let { " & +$favorGain personal Favor with $it" } ?: ""
        val log = CampaignLogEntry(
            state.day,
            "${state.hero.name} chivalrously released ${lord.name} without ransom (+18 Fame$nobleNote).",
            LogCategory.POLITICS
        )
        var next = state.copy(
            capturedLords = state.capturedLords.filterNot { it.id == lordId },
            nobles = nextNobles,
            hero = state.hero.copy(fame = state.hero.fame + 18, xp = state.hero.xp + 35),
            clan = state.clan.copy(renown = state.clan.renown + 14, relationWithFactions = relMap),
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
        next = BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.CHARM, 45)
        return ActionOutcome(
            next,
            "Released ${lord.name}! +18 Fame, +16 Faction Relation$nobleNote.",
            true
        )
    }

    fun persuadeCapturedLord(state: CampaignState, lordId: String): ActionOutcome {
        val lord = state.capturedLords.firstOrNull { it.id == lordId }
            ?: return ActionOutcome(state, "Prisoner not found.", false)
        val maxCmd = CampaignEngine.maxCompanionLimit(state)
        if (state.clan.companionIds.size >= maxCmd) {
            return ActionOutcome(state, "Commander cap reached ($maxCmd). Raise Clan Tier or Charisma first.", false)
        }
        val bribe = 1400
        if (state.playerGold < bribe) {
            return ActionOutcome(state, "Requires $bribe Denars signing oath to sway ${lord.name}.", false)
        }

        val rel = lord.factionId?.let { state.clan.relationWithFactions[it] ?: 0 } ?: 0
        val chance = DiplomacyEngine.persuasionChancePercent(state.hero, rel, difficulty = 20)
        if (Random.nextInt(100) >= chance) {
            return ActionOutcome(
                state.copy(playerGold = state.playerGold - 350),
                "${lord.name} refused your oath (${chance}% chance). Raise Charisma/Fame or execute/ransom instead.",
                false
            )
        }

        val newCmdId = "cmd_lord_${lord.id}"
        val cleanName = lord.name.removeSuffix("'s Host").trim()
        val specialty = when (lord.culture) {
            CultureId.VLANDIR -> TroopFormation.CAVALRY
            CultureId.KHUZAAR -> TroopFormation.HORSE_ARCHERS
            CultureId.BATTANIA -> TroopFormation.ARCHERS
            else -> TroopFormation.INFANTRY
        }
        val recruited = CompanionHero(
            id = newCmdId,
            name = cleanName,
            epithet = "Sworn Captain",
            culture = lord.culture,
            bio = "Former noble Warchief won over by ${state.hero.name}'s renown.",
            level = lord.level,
            attack = lord.attack,
            armor = lord.armor,
            maxHp = lord.maxHp,
            leadershipBonus = 2,
            medicineBonus = 1,
            tradeBonus = 0,
            tacticsBonus = 3,
            hireCost = 0,
            dailyWage = 18,
            homeTownId = "emp_lycaron",
            specialty = specialty,
            isFormerLord = true
        )
        val log = CampaignLogEntry(state.day, "${lord.name} swore fealty to serve as ${state.hero.name}'s Field Commander!", LogCategory.CLAN)
        return ActionOutcome(
            state.copy(
                playerGold = state.playerGold - bribe,
                capturedLords = state.capturedLords.filterNot { it.id == lordId },
                customRecruitedCommanders = state.customRecruitedCommanders + recruited,
                clan = state.clan.copy(
                    companionIds = state.clan.companionIds + newCmdId,
                    renown = state.clan.renown + 15
                ),
                hero = state.hero.copy(fame = state.hero.fame + 15),
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            "$cleanName bent the knee and joined as an NPC Commander!",
            true
        )
    }

    fun executeCapturedLord(state: CampaignState, lordId: String): ActionOutcome {
        val lord = state.capturedLords.firstOrNull { it.id == lordId }
            ?: return ActionOutcome(state, "Prisoner not found.", false)
        val cleanName = lord.name.removeSuffix("'s Host").trim()
        val matchingNoble = state.nobles.firstOrNull { n ->
            n.alive && (n.partyId == lord.sourcePartyId ||
                n.name.equals(cleanName, ignoreCase = true) ||
                "${n.title} ${n.name}".equals(cleanName, ignoreCase = true))
        }

        val relMap = state.clan.relationWithFactions.toMutableMap()
        state.factions.forEach { fac ->
            if (fac.id == lord.factionId) {
                relMap[fac.id] = ((relMap[fac.id] ?: 0) - 45).coerceIn(-100, 100)
            } else if (fac.id != state.clan.allegianceFactionId) {
                relMap[fac.id] = ((relMap[fac.id] ?: 0) - 10).coerceIn(-100, 100)
            }
        }

        var updated = if (matchingNoble != null) {
            LegacyAndPoliticsEngine.resolveNobleDeathOrExecution(
                state = state.copy(
                    capturedLords = state.capturedLords.filterNot { it.id == lordId },
                    clan = state.clan.copy(relationWithFactions = relMap)
                ),
                victimNobleId = matchingNoble.id,
                reasonSummary = "Executed by ${state.hero.name}",
                killerName = state.hero.name,
                killerNobleId = null,
                killerFactionId = state.clan.allegianceFactionId,
                isExecution = true
            ).let { post ->
                post.copy(
                    executedLords = (post.executedLords + lord.name).distinct()
                )
            }
        } else {
            val nextFactions = state.factions.map { fac ->
                if (fac.id == lord.factionId) {
                    fac.copy(
                        warExhaustion = (fac.warExhaustion + 20).coerceAtMost(100),
                        nobleClansCount = (fac.nobleClansCount - 1).coerceAtLeast(1)
                    )
                } else fac
            }
            val nextParties = state.worldParties.map { wp ->
                if (wp.id == lord.sourcePartyId) {
                    wp.copy(
                        name = "Heir of ${lord.name.removeSuffix("'s Host").take(14)}",
                        troops = emptyList(),
                        defeatedUntilDay = state.day + 22
                    )
                } else wp
            }
            val log = CampaignLogEntry(
                state.day,
                "EXECUTION! ${state.hero.name} put ${lord.name} to the headsman's axe across Calradia!",
                LogCategory.WAR
            )
            state.copy(
                capturedLords = state.capturedLords.filterNot { it.id == lordId },
                executedLords = (state.executedLords + lord.name).distinct(),
                dread = state.dread + 20,
                factions = nextFactions,
                worldParties = nextParties,
                clan = state.clan.copy(relationWithFactions = relMap),
                chronicle = (listOf(log) + state.chronicle).take(40)
            )
        }

        if (lord.factionId != null) {
            updated = CampaignEngine.applyHostileActOnFaction(updated, lord.factionId, "Executed ${lord.name}")
        }
        return ActionOutcome(
            updated,
            "${lord.name} was executed! +20 Dread, Enemy War Exhaustion +20, Relations plummeted.",
            true
        )
    }
}
