package com.example.engine

import com.example.data.CalradiaNavGraph
import com.example.data.WorldCatalog
import com.example.model.*
import kotlin.math.*
import kotlin.random.Random

object CampaignEngine {

    fun effectiveSkill(state: CampaignState, selector: (CompanionHero) -> Int, base: Int): Int {
        val compBonus = state.clan.companionIds
            .mapNotNull { id -> WorldCatalog.findCommander(state, id) }
            .sumOf(selector)
        return base + compBonus
    }

    data class FameTierInfo(
        val tier: Int,
        val rankTitle: String,
        val minFame: Int,
        val nextFame: Int,
        val partyCapBonus: Int,
        val dailyInfluenceBonus: Int,
        val persuasionBonusPct: Int,
        val tournamentPurseBonus: Int
    )

    fun fameTierInfo(fame: Int): FameTierInfo = when {
        fame >= 1250 -> FameTierInfo(5, "Living Sovereign", 1250, 2500, 35, 3, 25, 900)
        fame >= 700 -> FameTierInfo(4, "Legend of Calradia", 700, 1250, 24, 2, 18, 600)
        fame >= 350 -> FameTierInfo(3, "Hero of the Realm", 350, 700, 16, 2, 12, 400)
        fame >= 160 -> FameTierInfo(2, "Renowned Warlord", 160, 350, 10, 1, 7, 250)
        fame >= 60 -> FameTierInfo(1, "Noted Captain", 60, 160, 5, 1, 3, 120)
        else -> FameTierInfo(0, "Unknown Wanderer", 0, 60, 0, 0, 0, 0)
    }

    fun fameRankTitle(fame: Int): String = fameTierInfo(fame).rankTitle

    fun vassalRankTitle(merit: Int): String = when {
        merit >= 150 -> "High Warchief"
        merit >= 75 -> "Shield-Captain"
        merit >= 25 -> "Banneret"
        else -> "Sworn Retainer"
    }

    fun maxCompanionLimit(state: CampaignState): Int =
        1 + state.clan.tier + (state.hero.charisma / 3)

    fun calculatePartyLimit(state: CampaignState): Int {
        val effLead = effectiveSkill(state, { it.leadershipBonus }, state.hero.leadership)
        val stewardSkill = BannerlordProgressionEngine.clanRoleBonusRating(state, ClanRole.QUARTERMASTER)
        val effSteward = effectiveSkill(state, { it.stewardBonusCompat() }, max(state.hero.steward, stewardSkill / 12))
        val fiefBonus = state.settlements.count { it.ownedByPlayer } * 12
        val perkBonus = (if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_stw_muster")) 15 else 0) +
            (if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_ldr_authority")) 10 else 0)
        val fameCapBonus = fameTierInfo(state.hero.fame).partyCapBonus
        val base = 22 + state.clan.tier * 22 + effLead * 6 + effSteward * 3 + state.hero.charisma * 2 + fiefBonus + perkBonus + fameCapBonus
        val myFac = state.factions.firstOrNull { it.id == state.clan.allegianceFactionId }
        val policyMult = if (myFac != null && KingdomPolicy.FEUDAL_LEVIES in myFac.activePolicies) 1.20f else 1f
        return (base * policyMult).roundToInt()
    }

    private fun CompanionHero.stewardBonusCompat(): Int = tradeBonus / 2

    fun totalPartySize(troops: List<PartyTroopStack>): Int = troops.sumOf { it.totalCount }
    fun totalHealthySize(troops: List<PartyTroopStack>): Int = troops.sumOf { it.healthyCount }
    fun totalPrisonerSize(prisoners: List<PrisonerStack>): Int = prisoners.sumOf { it.count }
    fun maxPrisonerLimit(state: CampaignState): Int = 10 + state.clan.tier * 10 + state.hero.leadership * 2

    fun calculateDailyWages(state: CampaignState): Int {
        val stewardSkill = BannerlordProgressionEngine.clanRoleBonusRating(state, ClanRole.QUARTERMASTER)
        val effSteward = effectiveSkill(state, { it.tradeBonus / 2 }, max(state.hero.steward, stewardSkill / 14))
        val myFac = state.factions.firstOrNull { it.id == state.clan.allegianceFactionId }
        val policyCut = if (myFac != null && KingdomPolicy.MERCENARY_CHARTER in myFac.activePolicies) 0.20f else 0f
        val perkCut = if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_stw_frugal")) 0.15f else 0f
        val discount = (1f - effSteward * 0.025f - policyCut - perkCut).coerceIn(0.45f, 1.0f)
        val troopWages = state.playerTroops.sumOf { stack ->
            val type = WorldCatalog.troops[stack.troopId]
            (type?.wage ?: 2) * stack.totalCount
        }
        val companionWages = state.clan.companionIds.sumOf { id ->
            WorldCatalog.findCommander(state, id)?.dailyWage ?: 0
        }
        val garrisonWages = state.settlements.filter { it.ownedByPlayer }.sumOf { settlement ->
            settlement.garrison.sumOf { (WorldCatalog.troops[it.troopId]?.wage ?: 2) * it.totalCount } / 2
        }
        return ((troopWages + companionWages + garrisonWages) * discount).roundToInt()
    }

    fun calculateFoodStock(state: CampaignState): Int =
        TradeGoodId.entries.filter { it.isFood }.sumOf { state.inventoryGoods[it.name] ?: 0 }

    fun calculateFoodVariety(state: CampaignState): Int =
        TradeGoodId.entries.count { it.isFood && (state.inventoryGoods[it.name] ?: 0) > 0 }

    fun calculateDailyFoodNeed(state: CampaignState): Int {
        val count = totalPartySize(state.playerTroops) + 1
        return ceil(count / 10.0).toInt().coerceAtLeast(1)
    }

    fun calculateMapSpeed(state: CampaignState): Float {
        val total = totalPartySize(state.playerTroops).coerceAtLeast(1)
        val mounted = state.playerTroops.sumOf { stack ->
            val t = WorldCatalog.troops[stack.troopId]
            if (t?.isMounted == true) stack.totalCount else 0
        }
        val cavRatio = mounted.toFloat() / total
        val hasMount = state.hero.mountId != null
        val sizePenalty = (total * 0.14f).coerceAtMost(24f)
        val cargoWeight = state.inventoryGoods.entries.sumOf { (k, qty) ->
            val g = TradeGoodId.entries.firstOrNull { it.name == k }
            ((g?.weight ?: 1f) * qty).toDouble()
        }.toFloat()
        val cargoPenalty = ((cargoWeight - 40f).coerceAtLeast(0f) * 0.08f).coerceAtMost(18f)
        val cultureBonus = if (state.hero.culture == CultureId.KHUZAAR) 14f else 0f
        val scoutRating = BannerlordProgressionEngine.clanRoleBonusRating(state, ClanRole.SCOUT)
        val ridingLevel = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.RIDING)
        val cavPerkMult = if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_rid_nomad")) 1.12f else 1f
        val skillBonus = (scoutRating * 0.08f) + (ridingLevel * 0.04f)
        return (84f + (cavRatio * 24f * cavPerkMult) + (if (hasMount) 8f else 0f) + cultureBonus + skillBonus - sizePenalty - cargoPenalty)
            .coerceIn(46f, 148f)
    }

    fun calculatePartyPower(troops: List<PartyTroopStack>): Int {
        return troops.sumOf { stack ->
            val t = WorldCatalog.troops[stack.troopId]
            val unitPower = if (t == null) 8 else (t.tier * 8 + t.attack / 3 + t.armor / 3 + if (t.isMounted) 6 else 0)
            stack.healthyCount * unitPower
        }
    }

    fun calculateHeroPower(hero: HeroStats, forgedWeapons: List<EquipmentItem> = emptyList()): Int {
        val weapon = WorldCatalog.equipmentCatalog[hero.weaponId] ?: forgedWeapons.firstOrNull { it.id == hero.weaponId }
        val armor = WorldCatalog.equipmentCatalog[hero.armorId]
        return 18 + hero.level * 5 + hero.prowess * 4 + (weapon?.attackBonus ?: 16) / 2 + (armor?.armorBonus ?: 10) / 2
    }

    fun isHostileToFaction(state: CampaignState, factionId: String?): Boolean {
        if (factionId == null) return true // Bandits always hostile
        val playerFacId = state.clan.allegianceFactionId
        if (playerFacId != null) {
            val playerFaction = state.factions.firstOrNull { it.id == playerFacId }
            if (playerFaction?.warsWith?.contains(factionId) == true) return true
        }
        val rel = state.clan.relationWithFactions[factionId] ?: 0
        return rel <= -25
    }

    fun seasonForDay(day: Int): String = when (((day - 1) / 21) % 4) {
        0 -> "Spring"
        1 -> "Summer"
        2 -> "Autumn"
        else -> "Winter"
    }

    fun renownForNextClanTier(tier: Int): Int = when (tier) {
        0 -> 50
        1 -> 150
        2 -> 350
        3 -> 700
        4 -> 1250
        5 -> 2000
        else -> 9999
    }

    fun xpForNextHeroLevel(level: Int): Int = 100 + level * 75

    data class SimulationStepResult(
        val state: CampaignState,
        val triggeredEncounter: BattleBriefing? = null,
        val arrivedAtSettlementId: String? = null,
        val arrivedAtPartyId: String? = null
    )

    fun stepCampaign(state: CampaignState, deltaSeconds: Float): SimulationStepResult {
        if (state.isPaused || !state.hero.alive) return SimulationStepResult(state)

        // Realistic Bannerlord travel pace: crossing Calradia takes ~4 to 7 in-game days
        val simHours = deltaSeconds * 0.72f * state.timeSpeed
        var nextHour = state.hourOfDay + simHours
        var nextDay = state.day
        var crossedDay = false
        while (nextHour >= 24f) {
            nextHour -= 24f
            nextDay += 1
            crossedDay = true
        }
        val crossedYear = ((nextDay - 1) / LegacyAndPoliticsEngine.DAYS_PER_YEAR) >
            ((state.day - 1) / LegacyAndPoliticsEngine.DAYS_PER_YEAR)

        // 1. Move player party along land road waypoints (never in sea!)
        var px = state.playerX
        var py = state.playerY
        var tx = state.targetX
        var ty = state.targetY
        var waypoints = state.targetWaypoints
        var targetSettlementId = state.targetSettlementId
        var targetPartyId = state.targetPartyId
        var arrivedSettlementId: String? = null
        var arrivedPartyId: String? = null
        var encounteredBriefing: BattleBriefing? = null

        if (state.waitingInSettlementId == null) {
            if (targetPartyId != null) {
                val chased = state.worldParties.firstOrNull { it.id == targetPartyId && it.defeatedUntilDay <= nextDay && it.totalHealthy > 0 }
                if (chased != null) {
                    tx = chased.x
                    ty = chased.y
                    if (hypot(tx - px, ty - py) > 260f && !CalradiaNavGraph.isSegmentWalkable(px, py, tx, ty)) {
                        waypoints = CalradiaNavGraph.findLandRoute(px, py, tx, ty)
                    }
                } else {
                    targetPartyId = null
                    waypoints = emptyList()
                }
            }

            val curGoal = waypoints.firstOrNull()
            val gx = curGoal?.x ?: tx
            val gy = curGoal?.y ?: ty
            val dx = gx - px
            val dy = gy - py
            val dist = hypot(dx, dy)

            val isNight = state.hourOfDay < 6f || state.hourOfDay >= 20f
            val scoutSkill = BannerlordProgressionEngine.clanRoleBonusRating(state, ClanRole.SCOUT)
            val nightMult = if (isNight) {
                val trackerBonus = if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_sct_tracker")) 0.12f else 0f
                (0.80f + scoutSkill * 0.0008f + trackerBonus).coerceAtMost(0.96f)
            } else 1.0f
            val onRoad = CalradiaNavGraph.isPointNearRoad(px, py) || CalradiaNavGraph.isPointOnBridge(px, py)
            val roadMult = if (onRoad) {
                if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_sct_pathfinder")) 1.35f else 1.25f
            } else 1.0f
            val effectiveSpeed = calculateMapSpeed(state) * nightMult * roadMult
            val moveDist = effectiveSpeed * (simHours / 2.25f)

            if (dist <= moveDist.coerceAtLeast(1.6f) && (waypoints.isNotEmpty() || dist <= 6f)) {
                val (safeX, safeY) = CalradiaNavGraph.clampToNearestLand(gx, gy)
                px = safeX
                py = safeY
                if (waypoints.isNotEmpty()) {
                    waypoints = waypoints.drop(1)
                }
                if (waypoints.isEmpty() && targetSettlementId != null && hypot(tx - px, ty - py) < 28f) {
                    arrivedSettlementId = targetSettlementId
                    targetSettlementId = null
                }
            } else if (dist > 1f) {
                val stepX = (dx / dist) * min(moveDist, dist)
                val stepY = (dy / dist) * min(moveDist, dist)
                val (nx, ny) = CalradiaNavGraph.stepLandSafe(px, py, stepX, stepY)
                px = nx
                py = ny
                if (waypoints.isEmpty() && targetSettlementId != null && hypot(tx - px, ty - py) < 24f) {
                    arrivedSettlementId = targetSettlementId
                    targetSettlementId = null
                }
            }
        }

        // 2. Move AI World Parties & Player Dispatched Commanders
        val updatedSettlements = state.settlements.toMutableList()
        val logs = state.chronicle.toMutableList()

        val movedParties = state.worldParties.mapNotNull { party ->
            if (party.defeatedUntilDay > nextDay || party.totalHealthy <= 0) {
                if (party.id.startsWith("bandit_kidnap_") && party.totalHealthy <= 0) {
                    null
                } else if (party.defeatedUntilDay <= nextDay && party.totalHealthy <= 0 && party.type != WorldPartyType.COMMANDER) {
                    respawnParty(party, updatedSettlements, state.factions)
                } else {
                    party.copy(clashAnimTicks = 0, clashingWithName = null)
                }
            } else {
                moveAndTickWorldParty(party, state, updatedSettlements, px, py, simHours)
            }
        }.toMutableList()

        // 2B. AI vs AI Faction & Bandit Real-Time Map Clashes!
        var bonusCommanderFame = 0
        var bonusCommanderRenown = 0
        for (i in movedParties.indices) {
            val a = movedParties[i]
            if (a.defeatedUntilDay > nextDay || a.totalHealthy <= 0) continue
            for (j in i + 1 until movedParties.size) {
                val b = movedParties[j]
                if (b.defeatedUntilDay > nextDay || b.totalHealthy <= 0) continue
                if (!arePartiesHostile(state.factions, a, b)) continue
                val d = hypot(a.x - b.x, a.y - b.y)
                if (d < 28f) {
                    val pA = calculatePartyPower(a.troops).toFloat().coerceAtLeast(10f)
                    val pB = calculatePartyPower(b.troops).toFloat().coerceAtLeast(10f)
                    val lossA = if (Random.nextFloat() < pB / (pA + pB)) 1 else 0
                    val lossB = if (Random.nextFloat() < pA / (pA + pB)) 1 else 0
                    val remA = applyQuickSkirmishCasualties(a.troops, lossA)
                    val remB = applyQuickSkirmishCasualties(b.troops, lossB)
                    val aLost = remA.sumOf { it.healthyCount } <= 0
                    val bLost = remB.sumOf { it.healthyCount } <= 0

                    val aIsRuler = state.nobles.any { it.alive && it.isRuler && (it.partyId == a.id || a.name.startsWith(it.name, ignoreCase = true)) }
                    val bIsRuler = state.nobles.any { it.alive && it.isRuler && (it.partyId == b.id || b.name.startsWith(it.name, ignoreCase = true)) }

                    var nextA = a.copy(
                        troops = remA,
                        clashingWithName = b.name,
                        clashAnimTicks = 8,
                        defeatedUntilDay = if (aLost) (if (aIsRuler) nextDay + 5 else nextDay + 7) else 0
                    )
                    var nextB = b.copy(
                        troops = remB,
                        clashingWithName = a.name,
                        clashAnimTicks = 8,
                        defeatedUntilDay = if (bLost) (if (bIsRuler) nextDay + 5 else nextDay + 7) else 0
                    )

                    if (aLost && !bLost) {
                        val spoils = (a.gold / 3).coerceIn(60, 420)
                        nextB = nextB.copy(gold = b.gold + spoils, clashingWithName = null)
                        if (aIsRuler) {
                            // Faction Leaders ALWAYS escape AI-vs-AI battles when the Player is not present
                            val safeHome = updatedSettlements.firstOrNull { it.factionId == a.factionId }
                            if (safeHome != null) {
                                val (hx, hy) = CalradiaNavGraph.clampToNearestLand(safeHome.x + 24f, safeHome.y + 18f)
                                nextA = nextA.copy(x = hx, y = hy, targetX = hx, targetY = hy, routeWaypoints = emptyList())
                            }
                            logs.add(0, CampaignLogEntry(nextDay, "Sovereign ${a.name.removeSuffix("'s Host")} fought clear of ${b.name} and escaped to regroup!", LogCategory.WAR))
                        } else if (b.type == WorldPartyType.COMMANDER) {
                            bonusCommanderFame += 5
                            bonusCommanderRenown += 4
                            logs.add(0, CampaignLogEntry(nextDay, "${b.name} defeated ${a.name} (+${spoils}g spoils)!", LogCategory.BATTLE))
                        } else if (a.type == WorldPartyType.LORD || b.type == WorldPartyType.LORD) {
                            logs.add(0, CampaignLogEntry(nextDay, "${b.name} routed ${a.name} in Calradia!", LogCategory.WAR))
                        }
                    } else if (bLost && !aLost) {
                        val spoils = (b.gold / 3).coerceIn(60, 420)
                        nextA = nextA.copy(gold = a.gold + spoils, clashingWithName = null)
                        if (bIsRuler) {
                            val safeHome = updatedSettlements.firstOrNull { it.factionId == b.factionId }
                            if (safeHome != null) {
                                val (hx, hy) = CalradiaNavGraph.clampToNearestLand(safeHome.x + 24f, safeHome.y + 18f)
                                nextB = nextB.copy(x = hx, y = hy, targetX = hx, targetY = hy, routeWaypoints = emptyList())
                            }
                            logs.add(0, CampaignLogEntry(nextDay, "Sovereign ${b.name.removeSuffix("'s Host")} fought clear of ${a.name} and escaped to regroup!", LogCategory.WAR))
                        } else if (a.type == WorldPartyType.COMMANDER) {
                            bonusCommanderFame += 5
                            bonusCommanderRenown += 4
                            logs.add(0, CampaignLogEntry(nextDay, "${a.name} defeated ${b.name} (+${spoils}g spoils)!", LogCategory.BATTLE))
                        } else if (a.type == WorldPartyType.LORD || b.type == WorldPartyType.LORD) {
                            logs.add(0, CampaignLogEntry(nextDay, "${a.name} routed ${b.name} in Calradia!", LogCategory.WAR))
                        }
                    }
                    movedParties[i] = nextA
                    movedParties[j] = nextB
                    break
                }
            }
        }
        val updatedParties = movedParties
        val playerCaravanArrivals = mutableListOf<Pair<Int, Settlement>>()

        // Apply caravan arrivals to town markets (via land routes!)
        updatedParties.forEachIndexed { idx, p ->
            if (p.type == WorldPartyType.CARAVAN && p.targetSettlementId != null && p.defeatedUntilDay <= nextDay && p.totalHealthy > 0) {
                val destIdx = updatedSettlements.indexOfFirst { it.id == p.targetSettlementId }
                if (destIdx >= 0) {
                    val dest = updatedSettlements[destIdx]
                    if (hypot(p.x - dest.x, p.y - dest.y) < 24f) {
                        val (arrivedTown, newCargo) = EconomyEngine.applyCaravanArrival(dest, p)
                        updatedSettlements[destIdx] = arrivedTown
                        if (p.isPlayerCaravan) {
                            playerCaravanArrivals.add(idx to arrivedTown)
                        } else {
                            val towns = updatedSettlements.filter { it.type == SettlementType.TOWN }
                            val nextTown = towns.filter { it.id != dest.id }.randomOrNull() ?: dest
                            updatedParties[idx] = p.copy(
                                targetX = nextTown.x,
                                targetY = nextTown.y,
                                targetSettlementId = nextTown.id,
                                routeWaypoints = CalradiaNavGraph.findLandRoute(p.x, p.y, nextTown.x, nextTown.y),
                                cargo = newCargo,
                                originSettlementName = dest.name
                            )
                        }
                    }
                }
            }
        }

        // 3. Check if player encounters target party or hostile bandit nearby
        if (state.waitingInSettlementId == null && arrivedSettlementId == null) {
            val engagedParty = updatedParties.firstOrNull { p ->
                p.type != WorldPartyType.COMMANDER && !p.isPlayerCaravan &&
                    p.defeatedUntilDay <= nextDay && p.totalHealthy > 0 &&
                    (p.id == targetPartyId || (isHostileToFaction(state, p.factionId) && hypot(p.x - px, p.y - py) < 26f)) &&
                    hypot(p.x - px, p.y - py) < 34f
            }
            if (engagedParty != null) {
                val hostile = isHostileToFaction(state, engagedParty.factionId)
                if (hostile && (engagedParty.id == targetPartyId || engagedParty.totalHealthy <= totalHealthySize(state.playerTroops) * 2 + 8)) {
                    encounteredBriefing = BattleBriefing(
                        battleType = if (engagedParty.type == WorldPartyType.BANDIT) BattleType.BANDIT_AMBUSH else BattleType.FIELD_BATTLE,
                        enemyName = engagedParty.name,
                        enemyPartyId = engagedParty.id,
                        settlementId = null,
                        enemyFactionId = engagedParty.factionId,
                        enemyTroops = engagedParty.troops,
                        enemyTotalPower = calculatePartyPower(engagedParty.troops),
                        playerTotalPower = calculatePartyPower(state.playerTroops) + calculateHeroPower(state.hero, state.forgedWeapons)
                    )
                } else if (!hostile && engagedParty.id == targetPartyId) {
                    arrivedPartyId = engagedParty.id
                }
            }
        }

        // Sync defeated player caravans
        val defeatedCaravanIds = updatedParties.filter { it.isPlayerCaravan && (it.defeatedUntilDay > nextDay || it.totalHealthy <= 0) }
            .mapNotNull { it.caravanId }.toSet()
        val syncedCaravans = if (defeatedCaravanIds.isNotEmpty()) {
            state.clan.caravans.filterNot { it.id in defeatedCaravanIds }
        } else state.clan.caravans
        val finalPartyList = updatedParties.filterNot { it.isPlayerCaravan && (it.defeatedUntilDay > nextDay || it.totalHealthy <= 0) }.toMutableList()

        var intermediateState = state.copy(
            day = nextDay,
            hourOfDay = nextHour,
            isPaused = if (encounteredBriefing != null || arrivedSettlementId != null || arrivedPartyId != null) true else state.isPaused,
            playerX = px.coerceIn(40f, WorldCatalog.MAP_WIDTH - 40f),
            playerY = py.coerceIn(40f, WorldCatalog.MAP_HEIGHT - 40f),
            targetX = tx,
            targetY = ty,
            targetWaypoints = waypoints,
            targetSettlementId = targetSettlementId,
            targetPartyId = if (encounteredBriefing != null || arrivedPartyId != null) null else targetPartyId,
            hero = state.hero.copy(fame = state.hero.fame + bonusCommanderFame),
            clan = state.clan.copy(renown = state.clan.renown + bonusCommanderRenown, caravans = syncedCaravans),
            settlements = updatedSettlements,
            worldParties = finalPartyList,
            chronicle = logs.take(40)
        )

        if (playerCaravanArrivals.isNotEmpty()) {
            val towns = intermediateState.settlements.filter { it.type == SettlementType.TOWN }
            val mutParties = intermediateState.worldParties.toMutableList()
            playerCaravanArrivals.forEach { (_, destTown) ->
                val pIdx = mutParties.indexOfFirst { it.isPlayerCaravan && it.targetSettlementId == destTown.id }
                if (pIdx >= 0) {
                    val (afterCarState, updatedCarParty) = WorkshopAndCaravanEngine.handlePlayerCaravanArrival(
                        intermediateState, mutParties[pIdx], destTown, towns
                    )
                    mutParties[pIdx] = updatedCarParty
                    intermediateState = afterCarState.copy(worldParties = mutParties.toList())
                }
            }
        }

        // 4. Daily Economy, Wages, Food, Healing, Sieges, Diplomacy & Yearly Aging
        if (crossedDay) {
            intermediateState = processDailyTick(intermediateState)
        }
        if (crossedYear) {
            intermediateState = LegacyAndPoliticsEngine.processYearlyAgingAndPolitics(intermediateState)
        }

        return SimulationStepResult(
            state = intermediateState,
            triggeredEncounter = encounteredBriefing,
            arrivedAtSettlementId = arrivedSettlementId,
            arrivedAtPartyId = arrivedPartyId
        )
    }

    private fun arePartiesHostile(factions: List<Faction>, a: WorldParty, b: WorldParty): Boolean {
        if (a.type == WorldPartyType.BANDIT && b.type == WorldPartyType.BANDIT) return false
        if (a.type == WorldPartyType.BANDIT || b.type == WorldPartyType.BANDIT) return true
        if (a.factionId == null || b.factionId == null || a.factionId == b.factionId) return false
        if (a.type == WorldPartyType.CARAVAN && b.type == WorldPartyType.CARAVAN) return false
        if ((a.isPlayerCaravan && b.type == WorldPartyType.COMMANDER) || (b.isPlayerCaravan && a.type == WorldPartyType.COMMANDER)) return false
        val facA = factions.firstOrNull { it.id == a.factionId }
        val facB = factions.firstOrNull { it.id == b.factionId }
        return facA?.warsWith?.contains(b.factionId) == true || facB?.warsWith?.contains(a.factionId) == true
    }

    private fun applyQuickSkirmishCasualties(troops: List<PartyTroopStack>, count: Int): List<PartyTroopStack> {
        if (count <= 0) return troops
        var rem = count
        return troops.mapNotNull { stack ->
            if (rem > 0 && stack.healthyCount > 0) {
                val drop = min(rem, stack.healthyCount)
                rem -= drop
                val left = stack.healthyCount - drop
                if (left + stack.woundedCount <= 0) null else stack.copy(healthyCount = left)
            } else stack
        }
    }

    private fun respawnParty(
        party: WorldParty,
        settlements: List<Settlement>,
        factions: List<Faction>
    ): WorldParty {
        return when (party.type) {
            WorldPartyType.BANDIT -> {
                val anchor = settlements.random()
                val (rx, ry) = CalradiaNavGraph.clampToNearestLand(
                    anchor.x + Random.nextInt(-140, 141),
                    anchor.y + Random.nextInt(-120, 121)
                )
                val (tx, ty) = CalradiaNavGraph.clampToNearestLand(rx + 80f, ry + 50f)
                party.copy(
                    x = rx, y = ry, targetX = tx, targetY = ty,
                    troops = listOf(
                        PartyTroopStack("bandit_looter", 7 + Random.nextInt(8)),
                        PartyTroopStack("bandit_raider", 2 + Random.nextInt(4))
                    ),
                    defeatedUntilDay = 0,
                    routeWaypoints = emptyList(),
                    clashingWithName = null,
                    clashAnimTicks = 0
                )
            }
            WorldPartyType.LORD -> {
                val fac = factions.firstOrNull { it.id == party.factionId }
                val home = settlements.firstOrNull { it.factionId == party.factionId } ?: settlements.first()
                val (hx, hy) = CalradiaNavGraph.clampToNearestLand(home.x + 25f, home.y + 25f)
                party.copy(
                    x = hx, y = hy,
                    targetX = home.x, targetY = home.y,
                    troops = WorldCatalog.buildCultureGarrrison(fac?.culture ?: CultureId.EMPIRE, 45 + Random.nextInt(25)),
                    defeatedUntilDay = 0,
                    routeWaypoints = emptyList(),
                    clashingWithName = null,
                    clashAnimTicks = 0
                )
            }
            WorldPartyType.CARAVAN -> {
                val town = settlements.filter { it.type == SettlementType.TOWN && it.factionId == party.factionId }.randomOrNull()
                    ?: settlements.first { it.type == SettlementType.TOWN }
                val dest = settlements.filter { it.type == SettlementType.TOWN && it.id != town.id }.randomOrNull() ?: town
                val (tx, ty) = CalradiaNavGraph.clampToNearestLand(town.x, town.y)
                party.copy(
                    x = tx, y = ty,
                    targetX = dest.x, targetY = dest.y,
                    targetSettlementId = dest.id,
                    routeWaypoints = CalradiaNavGraph.findLandRoute(tx, ty, dest.x, dest.y),
                    troops = listOf(PartyTroopStack("merc_sellsword", 12), PartyTroopStack("merc_watchman", 6)),
                    defeatedUntilDay = 0,
                    clashingWithName = null,
                    clashAnimTicks = 0
                )
            }
            WorldPartyType.COMMANDER -> party
        }
    }

    private fun moveAndTickWorldParty(
        party: WorldParty,
        state: CampaignState,
        settlements: List<Settlement>,
        playerX: Float,
        playerY: Float,
        simHours: Float
    ): WorldParty {
        val nextAnim = (party.clashAnimTicks - 1).coerceAtLeast(0)
        val nextClashName = if (nextAnim > 0) party.clashingWithName else null
        var tx = party.targetX
        var ty = party.targetY
        var targetSid = party.targetSettlementId
        var aiState = party.aiState
        var waypoints = party.routeWaypoints

        val goal = waypoints.firstOrNull()
        val gx = goal?.x ?: tx
        val gy = goal?.y ?: ty
        val distToWaypoint = hypot(gx - party.x, gy - party.y)

        if (waypoints.isNotEmpty() && distToWaypoint < 22f) {
            waypoints = waypoints.drop(1)
        }

        val distToFinal = hypot(tx - party.x, ty - party.y)
        if ((waypoints.isEmpty() && distToFinal < 24f) || Random.nextFloat() < 0.014f) {
            when (party.type) {
                WorldPartyType.BANDIT -> {
                    val distPlayer = hypot(playerX - party.x, playerY - party.y)
                    if (distPlayer < 220f && party.totalHealthy < 12) {
                        val (fx, fy) = CalradiaNavGraph.clampToNearestLand(
                            party.x + (party.x - playerX) * 0.7f,
                            party.y + (party.y - playerY) * 0.7f
                        )
                        tx = fx; ty = fy; aiState = PartyAiState.FLEE
                    } else {
                        val (rx, ry) = CalradiaNavGraph.clampToNearestLand(
                            party.x + Random.nextInt(-180, 181),
                            party.y + Random.nextInt(-150, 151)
                        )
                        tx = rx; ty = ry; aiState = PartyAiState.RAID
                    }
                    waypoints = emptyList()
                }
                WorldPartyType.LORD -> {
                    val fac = state.factions.firstOrNull { it.id == party.factionId }
                    val besiegedOwn = settlements.firstOrNull {
                        it.factionId == party.factionId && it.isUnderSiege && it.type != SettlementType.VILLAGE
                    }
                    val enemyTargets = if (fac != null && fac.warsWith.isNotEmpty()) {
                        settlements.filter { it.factionId in fac.warsWith && it.type != SettlementType.VILLAGE }
                    } else emptyList()

                    if (besiegedOwn != null && party.totalHealthy >= 26) {
                        tx = besiegedOwn.x; ty = besiegedOwn.y; targetSid = besiegedOwn.id
                        aiState = PartyAiState.ENGAGE
                        waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                    } else if (enemyTargets.isNotEmpty() && party.totalHealthy >= 30 && Random.nextFloat() < 0.65f) {
                        val target = enemyTargets.minByOrNull { hypot(it.x - party.x, it.y - party.y) * (0.65f + Random.nextFloat() * 0.6f) }
                            ?: enemyTargets.random()
                        tx = target.x; ty = target.y; targetSid = target.id
                        aiState = PartyAiState.MARCH_TO_SIEGE
                        waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                    } else {
                        val own = settlements.filter { it.factionId == party.factionId }.ifEmpty { settlements }
                        val patrolTarget = own.random()
                        val (px2, py2) = CalradiaNavGraph.clampToNearestLand(
                            patrolTarget.x + Random.nextInt(-45, 46),
                            patrolTarget.y + Random.nextInt(-45, 46)
                        )
                        tx = px2; ty = py2; targetSid = patrolTarget.id
                        aiState = PartyAiState.PATROL
                        waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                    }
                }
                WorldPartyType.CARAVAN -> {
                    val town = settlements.filter { it.type == SettlementType.TOWN && it.id != targetSid }.randomOrNull()
                        ?: settlements.first { it.type == SettlementType.TOWN }
                    tx = town.x; ty = town.y; targetSid = town.id
                    waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                }
                WorldPartyType.COMMANDER -> {
                    // Hunt nearby bandits or warring enemies, or patrol near player
                    val nearbyEnemy = state.worldParties
                        .filter { it.defeatedUntilDay <= state.day && it.totalHealthy > 0 && arePartiesHostile(state.factions, party, it) }
                        .minByOrNull { hypot(it.x - party.x, it.y - party.y) }
                    if (nearbyEnemy != null && hypot(nearbyEnemy.x - party.x, nearbyEnemy.y - party.y) < 520f) {
                        tx = nearbyEnemy.x; ty = nearbyEnemy.y
                        aiState = PartyAiState.HUNT_ENEMIES
                        waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                    } else {
                        val (patX, patY) = CalradiaNavGraph.clampToNearestLand(
                            playerX + Random.nextInt(-180, 181),
                            playerY + Random.nextInt(-160, 161)
                        )
                        tx = patX; ty = patY; aiState = PartyAiState.PATROL
                        waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                    }
                }
            }
        }

        val activeGoal = waypoints.firstOrNull()
        val destX = activeGoal?.x ?: tx
        val destY = activeGoal?.y ?: ty
        val dx = destX - party.x
        val dy = destY - party.y
        val dist = hypot(dx, dy)
        val step = party.speed * (simHours / 2.5f)
        val (nx, ny) = if (dist > 2f) {
            val sx = (dx / dist) * min(step, dist)
            val sy = (dy / dist) * min(step, dist)
            CalradiaNavGraph.stepLandSafe(party.x, party.y, sx, sy)
        } else {
            party.x to party.y
        }

        return party.copy(
            x = nx,
            y = ny,
            targetX = tx,
            targetY = ty,
            targetSettlementId = targetSid,
            aiState = aiState,
            routeWaypoints = waypoints,
            clashAnimTicks = nextAnim,
            clashingWithName = nextClashName
        )
    }

    private fun processDailyTick(state: CampaignState): CampaignState {
        val day = state.day
        val logs = state.chronicle.toMutableList()
        var gold = state.playerGold
        var morale = state.playerMorale

        // 1. Wages & Fief/Mercenary Income (Workshop profit runs via dailyWorkshopTick below)
        val wages = calculateDailyWages(state)
        val myFac = state.factions.firstOrNull { it.id == state.clan.allegianceFactionId }
        val guildTaxBonus = if (myFac != null && KingdomPolicy.GUILD_CHARTER in myFac.activePolicies) 1.20f else 1f
        val fiefTaxes = (state.settlements.filter { it.ownedByPlayer }.sumOf { s ->
            val base = when (s.type) {
                SettlementType.TOWN -> 420 + s.prosperity / 18
                SettlementType.CASTLE -> 210 + s.prosperity / 25
                SettlementType.VILLAGE -> 95
            }
            if (s.isUnderSiege) base / 4 else base
        } * guildTaxBonus).roundToInt()
        val mercenaryPay = if (state.clan.allegianceType == AllegianceType.MERCENARY) {
            state.clan.influence * 2 + 120
        } else 0

        val netGold = fiefTaxes + mercenaryPay - wages
        gold = (gold + netGold).coerceAtLeast(0)
        if (gold == 0 && wages > 0) {
            morale = (morale - 8).coerceIn(10, 100)
            logs.add(0, CampaignLogEntry(day, "Treasury empty! Unpaid troops lose morale.", LogCategory.CLAN))
        }

        // 2. Food Consumption
        val foodNeeded = calculateDailyFoodNeed(state)
        var remainingNeed = foodNeeded
        val updatedGoods = state.inventoryGoods.toMutableMap()
        val foodOrder = listOf(TradeGoodId.GRAIN, TradeGoodId.MEAT, TradeGoodId.BEER, TradeGoodId.WINE)
        for (fg in foodOrder) {
            if (remainingNeed <= 0) break
            val have = updatedGoods[fg.name] ?: 0
            if (have > 0) {
                val eat = min(have, remainingNeed)
                val left = have - eat
                if (left <= 0) updatedGoods.remove(fg.name) else updatedGoods[fg.name] = left
                remainingNeed -= eat
            }
        }
        val variety = TradeGoodId.entries.count { it.isFood && (updatedGoods[it.name] ?: 0) > 0 }
        if (remainingNeed > 0) {
            morale = (morale - 10).coerceIn(5, 100)
            logs.add(0, CampaignLogEntry(day, "Your warband is starving! Buy Grain or Meat in a town.", LogCategory.CLAN))
        } else {
            val targetMorale = 55 + variety * 6 + state.hero.leadership * 2
            morale = when {
                morale < targetMorale -> (morale + 2).coerceAtMost(100)
                morale > targetMorale -> (morale - 1).coerceAtLeast(15)
                else -> morale
            }
        }

        // 3. Heal Wounded Troops & Hero HP
        val surgeonSkill = BannerlordProgressionEngine.clanRoleBonusRating(state, ClanRole.SURGEON)
        val effMed = effectiveSkill(state, { it.medicineBonus }, max(state.hero.medicine, surgeonSkill / 14))
        val vetHealBonus = if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_med_vet")) 2 else 0
        val healRate = (if (state.waitingInSettlementId != null) 2 else 1) + effMed / 2 + vetHealBonus
        var healBudget = healRate
        val healedTroops = state.playerTroops.map { stack ->
            if (stack.woundedCount > 0 && healBudget > 0) {
                val healNow = min(stack.woundedCount, healBudget)
                healBudget -= healNow
                stack.copy(healthyCount = stack.healthyCount + healNow, woundedCount = stack.woundedCount - healNow)
            } else stack
        }
        val heroHeal = if (state.waitingInSettlementId != null) 25 + effMed * 4 else 10 + effMed * 2
        val nextHero = state.hero.copy(
            currentHp = (state.hero.currentHp + heroHeal).coerceAtMost(state.hero.maxHp)
        )

        // 4. Supply-Chain Economy & Siege ticks across all settlements
        val nextFactions = state.factions.toMutableList()
        var nextSettlements = EconomyEngine.tickSupplyChainWorld(state.settlements, day).toMutableList()

        // AI Siege Resolution + Bound Village Conquest Transfer + Allied Fief Vote Check
        val newlyCapturedOwners = mutableMapOf<String, Pair<String, String>>()
        val capturedSettlementsForPlayerFac = mutableListOf<Settlement>()
        nextSettlements = nextSettlements.map { s ->
            if (s.type == SettlementType.VILLAGE) return@map s
            val fac = nextFactions.firstOrNull { it.id == s.factionId }
            val nearbyEnemyWarchief = state.worldParties.firstOrNull { wp ->
                wp.type == WorldPartyType.LORD &&
                    wp.defeatedUntilDay <= day &&
                    wp.totalHealthy >= 30 &&
                    fac?.warsWith?.contains(wp.factionId) == true &&
                    hypot(wp.x - s.x, wp.y - s.y) < 52f
            }
            if (nearbyEnemyWarchief != null) {
                val progress = s.siegeProgress + 0.38f
                if (progress >= 1.0f && nearbyEnemyWarchief.factionId != null) {
                    val attackerFac = nextFactions.firstOrNull { it.id == nearbyEnemyWarchief.factionId }
                    val newOwner = attackerFac?.rulerName ?: nearbyEnemyWarchief.name
                    newlyCapturedOwners[s.id] = nearbyEnemyWarchief.factionId to newOwner
                    logs.add(0, CampaignLogEntry(day, "${attackerFac?.name ?: "An army"} stormed and conquered ${s.name}!", LogCategory.WAR))
                    val captured = s.copy(
                        factionId = nearbyEnemyWarchief.factionId,
                        ownerName = newOwner,
                        ownedByPlayer = false,
                        isUnderSiege = false,
                        besiegerFactionId = null,
                        siegeProgress = 0f,
                        garrison = WorldCatalog.buildCultureGarrrison(attackerFac?.culture ?: s.culture, 42)
                    )
                    if (nearbyEnemyWarchief.factionId == state.clan.allegianceFactionId &&
                        state.clan.allegianceType == AllegianceType.VASSAL
                    ) {
                        capturedSettlementsForPlayerFac.add(captured)
                    }
                    captured
                } else {
                    s.copy(isUnderSiege = true, besiegerFactionId = nearbyEnemyWarchief.factionId, siegeProgress = progress)
                }
            } else {
                if (s.isUnderSiege) s.copy(isUnderSiege = false, besiegerFactionId = null, siegeProgress = 0f) else s
            }
        }.map { s ->
            val parentCapture = s.boundTownId?.let { newlyCapturedOwners[it] }
            if (s.type == SettlementType.VILLAGE && parentCapture != null) {
                s.copy(factionId = parentCapture.first, ownerName = parentCapture.second, ownedByPlayer = false)
            } else s
        }.toMutableList()

        // Sync live whereabouts for every living Noble for the Calradia Encyclopedia
        val syncedNobles = state.nobles.map { n ->
            if (!n.alive) n
            else {
                val wp = state.worldParties.firstOrNull { it.id == n.partyId && it.defeatedUntilDay <= day && it.totalHealthy > 0 }
                val locId = if (wp != null) {
                    nextSettlements.minByOrNull { hypot(it.x - wp.x, it.y - wp.y) }?.id ?: n.homeSettlementId
                } else {
                    n.homeSettlementId
                }
                n.copy(currentLocationId = locId)
            }
        }

        // Expire old quests
        val activeQuests = state.activeQuests.filter { it.expiresDay >= day }

        val infBonus = (if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_ldr_authority")) 1 else 0) +
            fameTierInfo(state.hero.fame).dailyInfluenceBonus
        var updatedPreDiplo = state.copy(
            playerGold = gold,
            playerMorale = morale,
            playerTroops = healedTroops,
            inventoryGoods = updatedGoods,
            hero = nextHero,
            clan = state.clan.copy(influence = state.clan.influence + infBonus),
            nobles = syncedNobles,
            factions = nextFactions,
            settlements = nextSettlements,
            activeQuests = activeQuests,
            chronicle = logs.take(40)
        )
        if (updatedPreDiplo.pendingFiefDistribution == null && capturedSettlementsForPlayerFac.isNotEmpty()) {
            updatedPreDiplo = updatedPreDiplo.copy(
                pendingFiefDistribution = buildFiefDistributionVote(updatedPreDiplo, capturedSettlementsForPlayerFac.first())
            )
        }
        // Daily Bannerlord Skill XP
        if (state.waitingInSettlementId == null) {
            updatedPreDiplo = BannerlordProgressionEngine.grantSkillXp(updatedPreDiplo, BannerSkill.SCOUTING, 12, alsoHeroXp = 4)
            if (state.hero.mountId != null) {
                updatedPreDiplo = BannerlordProgressionEngine.grantSkillXp(updatedPreDiplo, BannerSkill.RIDING, 10, alsoHeroXp = 4)
            }
        }
        updatedPreDiplo = BannerlordProgressionEngine.grantSkillXp(updatedPreDiplo, BannerSkill.STEWARD, 10, alsoHeroXp = 4)
        updatedPreDiplo = BannerlordProgressionEngine.grantSkillXp(updatedPreDiplo, BannerSkill.LEADERSHIP, 8, alsoHeroXp = 4)

        val afterWorkshops = WorkshopAndCaravanEngine.dailyWorkshopTick(updatedPreDiplo).first
        val afterFamily = LegacyAndPoliticsEngine.processDailyFamilyTick(afterWorkshops)
        val afterStamina = SmithingEngine.recoverStamina(
            afterFamily,
            if (state.waitingInSettlementId != null) 85 else 45
        )
        val afterDiplo = DiplomacyEngine.dailyDiplomacyTick(afterStamina)
        val afterPolitics = LegacyAndPoliticsEngine.tickFactionPolitics(afterDiplo)
        return QuestAndStoryEngine.evaluateStoryProgress(afterPolitics)
    }

    fun autoResolveBattle(state: CampaignState, briefing: BattleBriefing): BattleResult {
        val tacticsLevel = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.TACTICS)
        val effTactics = effectiveSkill(state, { it.tacticsBonus }, max(state.hero.tactics, tacticsLevel / 14))
        val surgeonLevel = BannerlordProgressionEngine.clanRoleBonusRating(state, ClanRole.SURGEON)
        val effMed = effectiveSkill(state, { it.medicineBonus }, max(state.hero.medicine, surgeonLevel / 14))
        val tightBonus = if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_tac_tight")) 1.10f else 1f
        val playerPower = (briefing.playerTotalPower * (1f + effTactics * 0.04f) * tightBonus).roundToInt()
        val enemyPower = briefing.enemyTotalPower.coerceAtLeast(10)
        val ratio = playerPower.toFloat() / enemyPower.toFloat()
        val winChance = (0.5f + (ratio - 1f) * 0.45f).coerceIn(0.08f, 0.96f)
        val won = Random.nextFloat() <= winChance

        val lossFraction = if (won) {
            (0.22f / ratio.coerceAtLeast(0.6f)).coerceIn(0.04f, 0.45f)
        } else {
            (0.65f).coerceIn(0.45f, 0.85f)
        }

        val killedMap = mutableMapOf<String, Int>()
        val woundedMap = mutableMapOf<String, Int>()
        val medPerk = if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_med_prev")) 0.14f else 0f
        val deathSurvivalChance = (0.35f + effMed * 0.055f + medPerk).coerceAtMost(0.84f)

        state.playerTroops.forEach { stack ->
            val casualties = (stack.healthyCount * lossFraction * (0.7f + Random.nextFloat() * 0.6f)).roundToInt()
                .coerceAtMost(stack.healthyCount)
            var wounded = 0
            var killed = 0
            repeat(casualties) {
                if (Random.nextFloat() < deathSurvivalChance) wounded++ else killed++
            }
            if (killed > 0) killedMap[stack.troopId] = killed
            if (wounded > 0) woundedMap[stack.troopId] = wounded
        }

        val totalEnemySoldiers = briefing.enemyTroops.sumOf { it.healthyCount }
        val allyKills = if (won) totalEnemySoldiers else (totalEnemySoldiers * 0.4f).roundToInt()
        val prisoners = if (won) {
            briefing.enemyTroops.mapNotNull { stack ->
                val cap = (stack.healthyCount * 0.28f).roundToInt()
                if (cap > 0) PrisonerStack(stack.troopId, cap) else null
            }
        } else emptyList()

        val rogueryMult = 1f + BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.ROGUERY) * 0.005f +
            if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_rog_loot")) 0.25f else 0f
        val isCaravan = briefing.enemyName.contains("Caravan", ignoreCase = true)
        val lootGold = if (won) {
            (((if (isCaravan) 340 else 120) + totalEnemySoldiers * 18 + Random.nextInt(90)) * rogueryMult).roundToInt()
        } else 0
        val lootGoods = if (won) {
            if (isCaravan) {
                mapOf(
                    TradeGoodId.SILK.name to 2 + Random.nextInt(3),
                    TradeGoodId.SPICES.name to 1 + Random.nextInt(3),
                    TradeGoodId.GRAIN.name to 2 + Random.nextInt(3)
                )
            } else {
                mapOf(
                    TradeGoodId.GRAIN.name to 2 + Random.nextInt(4),
                    TradeGoodId.IRON_ORE.name to Random.nextInt(3)
                ).filterValues { it > 0 }
            }
        } else emptyMap()

        val renown = if (won) (6 + (enemyPower / playerPower.coerceAtLeast(1)) * 6).coerceIn(5, 35) else 0
        val influence = if (won && state.clan.allegianceFactionId != null) renown / 2 + 2 else 0
        val troopXpMult = if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_ldr_inspire")) 1.25f else 1f

        val rulerNobles = state.nobles.filter { it.alive && it.isRuler }
        val involvedRulerIds = if (briefing.battleType != BattleType.TOURNAMENT) {
            state.worldParties
                .filter { wp ->
                    wp.type == WorldPartyType.LORD &&
                        wp.defeatedUntilDay <= state.day &&
                        wp.totalHealthy > 0 &&
                        (wp.id == briefing.enemyPartyId || hypot(wp.x - state.playerX, wp.y - state.playerY) < 185f)
                }
                .mapNotNull { wp ->
                    rulerNobles.firstOrNull { r -> r.partyId == wp.id || wp.name.startsWith(r.name, ignoreCase = true) }?.id
                }
                .distinct()
        } else emptyList()

        return BattleResult(
            victory = won,
            battleType = briefing.battleType,
            enemyName = briefing.enemyName,
            enemyPartyId = briefing.enemyPartyId,
            settlementId = briefing.settlementId,
            enemyFactionId = briefing.enemyFactionId,
            allyKills = allyKills,
            playerLossesKilled = killedMap,
            playerLossesWounded = woundedMap,
            enemyCapturedPrisoners = prisoners,
            lootGold = lootGold,
            lootGoods = lootGoods,
            renownGained = renown,
            influenceGained = influence,
            heroXpGained = if (won) 45 + totalEnemySoldiers * 3 else 15,
            troopXpGained = ((if (won) 55 + totalEnemySoldiers * 6 else 20) * troopXpMult).roundToInt(),
            heroFatalBlow = !won && briefing.battleType != BattleType.TOURNAMENT && Random.nextFloat() < 0.08f,
            participatingRulerIds = involvedRulerIds
        )
    }

    fun applyBattleResult(state: CampaignState, result: BattleResult): CampaignState {
        // Update player troop counts and distribute battle XP
        val totalHealthyBefore = totalHealthySize(state.playerTroops).coerceAtLeast(1)
        val nextTroops = state.playerTroops.mapNotNull { stack ->
            val killed = result.playerLossesKilled[stack.troopId] ?: 0
            val wounded = result.playerLossesWounded[stack.troopId] ?: 0
            val remainingHealthy = (stack.healthyCount - killed - wounded).coerceAtLeast(0)
            val newWounded = stack.woundedCount + wounded
            if (remainingHealthy + newWounded <= 0) null
            else {
                val shareXp = ((result.troopXpGained.toFloat() * stack.healthyCount) / totalHealthyBefore).roundToInt()
                stack.copy(
                    healthyCount = remainingHealthy,
                    woundedCount = newWounded,
                    xpPool = stack.xpPool + shareXp
                )
            }
        }

        // Prisoners up to cap
        val pCap = maxPrisonerLimit(state)
        var currentPrisoners = totalPrisonerSize(state.playerPrisoners)
        val nextPrisoners = state.playerPrisoners.associateBy { it.troopId }.toMutableMap()
        if (result.victory) {
            result.enemyCapturedPrisoners.forEach { cap ->
                val space = (pCap - currentPrisoners).coerceAtLeast(0)
                val add = min(space, cap.count)
                if (add > 0) {
                    val existing = nextPrisoners[cap.troopId]
                    nextPrisoners[cap.troopId] = PrisonerStack(cap.troopId, (existing?.count ?: 0) + add)
                    currentPrisoners += add
                }
            }
        }

        // Loot goods
        val nextGoods = state.inventoryGoods.toMutableMap()
        result.lootGoods.forEach { (k, v) ->
            nextGoods[k] = (nextGoods[k] ?: 0) + v
        }

        // Hero Fame & Fatal Battle Blow Check
        val myFac = state.factions.firstOrNull { it.id == state.clan.allegianceFactionId }
        val fameBonusMult = if (myFac != null && KingdomPolicy.SACRED_MAJESTY in myFac.activePolicies) 1.2f else 1f
        val fameEarned = (result.renownGained * fameBonusMult).roundToInt()
        val fatalDeath = result.heroFatalBlow && state.battleDeathEnabled && result.battleType != BattleType.TOURNAMENT

        val nextHero = state.hero.copy(
            fame = state.hero.fame + fameEarned,
            alive = if (fatalDeath) false else state.hero.alive,
            deathReason = if (fatalDeath) "Slain in combat against ${result.enemyName}." else state.hero.deathReason,
            currentHp = if (fatalDeath) 0 else if (result.victory) state.hero.currentHp.coerceAtLeast(25) else (state.hero.maxHp * 0.35f).roundToInt()
        )

        // Clan Renown, Tier, Influence & Vassal Merit
        val nextRenown = state.clan.renown + result.renownGained
        var nextTier = state.clan.tier
        while (nextTier < 6 && nextRenown >= renownForNextClanTier(nextTier)) {
            nextTier++
        }
        val meritEarned = if (result.victory &&
            (state.clan.allegianceType == AllegianceType.VASSAL || state.clan.allegianceType == AllegianceType.MERCENARY)
        ) {
            when (result.battleType) {
                BattleType.SIEGE_ASSAULT -> 18
                BattleType.SIEGE_DEFENSE -> 16
                BattleType.FIELD_BATTLE -> 8 + (result.allyKills / 8).coerceAtMost(10)
                else -> 3
            }
        } else 0
        val nextClan = state.clan.copy(
            renown = nextRenown,
            tier = nextTier,
            influence = state.clan.influence + result.influenceGained,
            vassalMerit = state.clan.vassalMerit + meritEarned
        )

        // Defeat enemy world party, capture noble Warchief (including Faction Leader when Player is present!), or capture/defend besieged settlement
        val defeatedParty = state.worldParties.firstOrNull { it.id == result.enemyPartyId }
        val nextParties = state.worldParties.mapNotNull { wp ->
            if (wp.id == result.enemyPartyId && result.victory) {
                if (wp.id.startsWith("bandit_kidnap_")) null
                else wp.copy(troops = emptyList(), defeatedUntilDay = state.day + 10)
            } else wp
        }

        val logs = state.chronicle.toMutableList()
        if (fatalDeath) {
            logs.add(0, CampaignLogEntry(state.day, "TRAGEDY! ${state.hero.name} fell fatally in battle against ${result.enemyName}!", LogCategory.CLAN))
        }
        var nextCapturedLords = state.capturedLords
        var capturedRulerInfo: Triple<String, String, String>? = null
        if (result.victory && defeatedParty != null && defeatedParty.type == WorldPartyType.LORD) {
            val cleanWarchiefName = defeatedParty.name.removeSuffix("'s Host").trim()
            if (result.enemyCommanderEscaped) {
                logs.add(0, CampaignLogEntry(state.day, "$cleanWarchiefName reached the Escape Zone and evaded capture!", LogCategory.WAR))
            } else {
                val enemyFac = state.factions.firstOrNull { it.id == defeatedParty.factionId }
                val matchedRuler = state.nobles.firstOrNull {
                    it.alive && it.isRuler && (it.partyId == defeatedParty.id || it.name.equals(cleanWarchiefName, ignoreCase = true))
                }
                val wasRuler = matchedRuler != null || (enemyFac != null && cleanWarchiefName.equals(enemyFac.rulerName, ignoreCase = true))
                val captured = CapturedLord(
                    id = "cap_${defeatedParty.id}_${state.day}",
                    sourcePartyId = defeatedParty.id,
                    name = cleanWarchiefName,
                    factionId = defeatedParty.factionId,
                    culture = enemyFac?.culture ?: defeatedParty.homeCulture ?: CultureId.EMPIRE,
                    level = 8 + (defeatedParty.totalCount / 10).coerceIn(1, 10),
                    ransomValue = if (wasRuler) 3200 + defeatedParty.totalCount * 28 else 1400 + defeatedParty.totalCount * 24,
                    capturedDay = state.day,
                    wasRuler = wasRuler
                )
                if (nextCapturedLords.none { it.sourcePartyId == defeatedParty.id }) {
                    nextCapturedLords = nextCapturedLords + captured
                    logs.add(0, CampaignLogEntry(state.day, "Captured ${if (wasRuler) "Sovereign " else "noble warchief "}${captured.name} in chains!", LogCategory.WAR))
                    if (wasRuler && defeatedParty.factionId != null) {
                        capturedRulerInfo = Triple(defeatedParty.factionId, matchedRuler?.name ?: captured.name, "Captured in Battle")
                    }
                }
            }
        }

        // If the Player fought alongside their Faction Leader and LOST, the allied Faction Leader can be captured -> triggering succession election!
        if (!result.victory && result.battleType != BattleType.TOURNAMENT && result.participatingRulerIds.isNotEmpty() && myFac != null) {
            val alliedRuler = state.nobles.firstOrNull {
                it.id in result.participatingRulerIds && it.alive && it.isRuler && it.factionId == myFac.id
            }
            if (alliedRuler != null && Random.nextFloat() < 0.60f) {
                capturedRulerInfo = Triple(alliedRuler.factionId, alliedRuler.name, "Captured in Battle")
                logs.add(0, CampaignLogEntry(state.day, "${alliedRuler.name} fell into enemy hands during the defeat!", LogCategory.WAR))
            }
        }

        var nextSettlements = state.settlements
        var fiefVoteToCreate: FiefDistributionVote? = state.pendingFiefDistribution
        if (result.victory && result.settlementId != null && result.battleType == BattleType.SIEGE_ASSAULT) {
            val playerFac = state.clan.allegianceFactionId ?: "player_kingdom"
            val isVassalOfKing = state.clan.allegianceType == AllegianceType.VASSAL && myFac != null
            val defaultOwnerName = if (isVassalOfKing) myFac!!.rulerName else state.hero.name
            val directPlayerOwned = !isVassalOfKing
            nextSettlements = state.settlements.map { s ->
                if (s.id == result.settlementId) {
                    logs.add(0, CampaignLogEntry(state.day, "${state.hero.name} stormed and captured ${s.name}!", LogCategory.WAR))
                    s.copy(
                        factionId = playerFac,
                        ownerName = defaultOwnerName,
                        ownedByPlayer = directPlayerOwned,
                        isUnderSiege = false,
                        siegeProgress = 0f,
                        garrison = WorldCatalog.buildCultureGarrrison(state.hero.culture, 28)
                    )
                } else if (s.type == SettlementType.VILLAGE && s.boundTownId == result.settlementId) {
                    s.copy(factionId = playerFac, ownerName = defaultOwnerName, ownedByPlayer = directPlayerOwned)
                } else s
            }
            if (isVassalOfKing) {
                val capSettlement = nextSettlements.firstOrNull { it.id == result.settlementId }
                if (capSettlement != null && fiefVoteToCreate == null) {
                    fiefVoteToCreate = buildFiefDistributionVote(state.copy(settlements = nextSettlements, clan = nextClan), capSettlement)
                }
            }
        } else if (result.victory && result.settlementId != null && result.battleType == BattleType.SIEGE_DEFENSE) {
            nextSettlements = state.settlements.map { s ->
                if (s.id == result.settlementId) {
                    logs.add(0, CampaignLogEntry(state.day, "${state.hero.name} defended ${s.name} and broke the siege!", LogCategory.WAR))
                    s.copy(isUnderSiege = false, besiegerFactionId = null, siegeProgress = 0f)
                } else s
            }
        } else if (result.victory) {
            logs.add(0, CampaignLogEntry(state.day, "Victory against ${result.enemyName}! (+${result.renownGained} Renown, +${result.lootGold} Denars)", LogCategory.BATTLE))
        } else {
            logs.add(0, CampaignLogEntry(state.day, "Defeated by ${result.enemyName}. Regroup and recover.", LogCategory.BATTLE))
        }

        // Player Capture & Bribe upon defeat in non-tournament battle (if still alive)
        val newCaptivity = if (!result.victory && result.battleType != BattleType.TOURNAMENT && !fatalDeath) {
            val roguery = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.ROGUERY)
            val baseDemand = 380 + state.hero.level * 65 + state.clan.tier * 130 - roguery * 2
            val fairDemand = baseDemand.coerceIn(250, 4200)
            PlayerCaptivityState(
                captorName = result.enemyName,
                captorFactionId = result.enemyFactionId,
                ransomDemandGold = fairDemand,
                capturedDay = state.day
            )
        } else state.pendingCaptivity

        // Update Active Quests
        val nextQuests = state.activeQuests.map { q ->
            when {
                result.victory && q.type == QuestType.HUNT_BANDITS && result.battleType == BattleType.BANDIT_AMBUSH ->
                    q.copy(progress = (q.progress + 1).coerceAtMost(q.targetCount))
                result.victory && q.type == QuestType.BOUNTY_LORD && result.enemyFactionId == q.targetFactionOrGoodId ->
                    q.copy(progress = (q.progress + 1).coerceAtMost(q.targetCount))
                result.victory && q.type == QuestType.RESCUE_CAPTIVE && result.enemyPartyId == q.targetPartyId ->
                    q.copy(progress = q.targetCount)
                result.victory && q.type == QuestType.AID_IN_WAR && result.enemyFactionId == q.targetFactionOrGoodId ->
                    q.copy(progress = (q.progress + 1).coerceAtMost(q.targetCount))
                else -> q
            }
        }

        var postResult = state.copy(
            playerGold = state.playerGold + result.lootGold,
            playerMorale = (state.playerMorale + if (result.victory) 8 else -14).coerceIn(10, 100),
            playerTroops = if (nextTroops.isEmpty()) listOf(PartyTroopStack(WorldCatalog.starterRecruitFor(state.hero.culture), 4)) else nextTroops,
            playerPrisoners = nextPrisoners.values.toList(),
            capturedLords = nextCapturedLords,
            inventoryGoods = nextGoods,
            hero = nextHero,
            clan = nextClan,
            worldParties = nextParties,
            settlements = nextSettlements,
            activeQuests = nextQuests,
            pendingFiefDistribution = fiefVoteToCreate,
            pendingCaptivity = newCaptivity,
            chronicle = logs.take(40)
        )

        // Distribute Bannerlord Skill XP from Battle!
        val weaponItem = WorldCatalog.findEquipment(state, state.hero.weaponId)
        val weaponSkill = when (weaponItem?.weaponKind) {
            WeaponKind.BOW -> BannerSkill.BOW
            WeaponKind.POLEARM -> BannerSkill.POLEARM
            WeaponKind.TWO_HANDED -> BannerSkill.TWO_HANDED
            else -> BannerSkill.ONE_HANDED
        }
        val xpBase = result.heroXpGained
        postResult = BannerlordProgressionEngine.grantSkillXp(postResult, weaponSkill, (xpBase * 0.7f).roundToInt(), alsoHeroXp = xpBase)
        postResult = BannerlordProgressionEngine.grantSkillXp(postResult, BannerSkill.TACTICS, (xpBase * 0.45f).roundToInt(), alsoHeroXp = 0)
        postResult = BannerlordProgressionEngine.grantSkillXp(postResult, BannerSkill.LEADERSHIP, (xpBase * 0.40f).roundToInt(), alsoHeroXp = 0)
        if (result.playerLossesWounded.isNotEmpty() || result.playerLossesKilled.isNotEmpty()) {
            postResult = BannerlordProgressionEngine.grantSkillXp(postResult, BannerSkill.MEDICINE, 32, alsoHeroXp = 0)
        }
        if (result.victory) {
            postResult = BannerlordProgressionEngine.grantSkillXp(postResult, BannerSkill.ROGUERY, 22, alsoHeroXp = 0)
        }
        if (result.battleType == BattleType.SIEGE_ASSAULT || result.battleType == BattleType.SIEGE_DEFENSE) {
            postResult = BannerlordProgressionEngine.grantSkillXp(postResult, BannerSkill.ENGINEERING, 55, alsoHeroXp = 0)
        }

        // Trigger Royal Election immediately if an involved Faction Ruler was captured!
        if (capturedRulerInfo != null) {
            postResult = LegacyAndPoliticsEngine.triggerRulerSuccessionElection(
                postResult,
                capturedRulerInfo.first,
                capturedRulerInfo.second,
                capturedRulerInfo.third
            )
        }

        val afterDiplo = DiplomacyEngine.recordBattleWarScore(postResult, result.enemyFactionId, result.victory)
        return QuestAndStoryEngine.evaluateStoryProgress(afterDiplo)
    }

    fun payCaptivityBribe(state: CampaignState): Pair<CampaignState, String> {
        val cap = state.pendingCaptivity ?: return state to "You are not held captive."
        if (state.playerGold < cap.ransomDemandGold) {
            return state to "Need ${cap.ransomDemandGold} Denars to bribe ${cap.captorName}'s guards!"
        }
        val nearestTown = state.settlements
            .filter { it.type == SettlementType.TOWN }
            .minByOrNull { hypot(it.x - state.playerX, it.y - state.playerY) }
        val (rx, ry) = if (nearestTown != null) {
            CalradiaNavGraph.clampToNearestLand(nearestTown.x + 28f, nearestTown.y + 18f)
        } else {
            CalradiaNavGraph.clampToNearestLand(state.playerX, state.playerY)
        }
        val log = CampaignLogEntry(
            state.day,
            "BRIBE & FREEDOM: ${state.hero.name} paid ${cap.ransomDemandGold} Denars to buy release from ${cap.captorName}.",
            LogCategory.CLAN
        )
        return state.copy(
            playerGold = state.playerGold - cap.ransomDemandGold,
            playerX = rx,
            playerY = ry,
            targetX = rx,
            targetY = ry,
            targetWaypoints = emptyList(),
            pendingCaptivity = null,
            hero = state.hero.copy(currentHp = maxOf(45, state.hero.currentHp)),
            chronicle = (listOf(log) + state.chronicle).take(40)
        ) to "Paid ${cap.ransomDemandGold} Denars bribe and regained your freedom near ${nearestTown?.name ?: "friendly lands"}!"
    }

    fun endureCaptivityEscape(state: CampaignState): Pair<CampaignState, String> {
        val cap = state.pendingCaptivity ?: return state to "You are not held captive."
        val daysHeld = 3 + Random.nextInt(3)
        val nearestFriendly = state.settlements
            .filter { it.factionId == state.clan.allegianceFactionId || it.type == SettlementType.VILLAGE }
            .minByOrNull { hypot(it.x - state.playerX, it.y - state.playerY) }
        val (rx, ry) = if (nearestFriendly != null) {
            CalradiaNavGraph.clampToNearestLand(nearestFriendly.x + 24f, nearestFriendly.y + 18f)
        } else {
            CalradiaNavGraph.clampToNearestLand(state.playerX, state.playerY)
        }
        val log = CampaignLogEntry(
            state.day + daysHeld,
            "ESCAPED CAPTIVITY: After $daysHeld days in ${cap.captorName}'s train, ${state.hero.name} slipped away at night!",
            LogCategory.CLAN
        )
        return state.copy(
            day = state.day + daysHeld,
            playerX = rx,
            playerY = ry,
            targetX = rx,
            targetY = ry,
            targetWaypoints = emptyList(),
            pendingCaptivity = null,
            hero = state.hero.copy(currentHp = maxOf(50, state.hero.currentHp)),
            chronicle = (listOf(log) + state.chronicle).take(40)
        ) to "Slipped past ${cap.captorName}'s sentries after $daysHeld days in captivity!"
    }

    fun buildFiefDistributionVote(state: CampaignState, settlement: Settlement): FiefDistributionVote {
        val facId = settlement.factionId
        val fac = state.factions.firstOrNull { it.id == facId }
        val playerFiefCount = state.settlements.count { it.ownedByPlayer && it.type != SettlementType.VILLAGE }
        val rulerFavor = state.nobles.firstOrNull { it.alive && it.isRuler && it.factionId == facId }?.favorWithPlayer ?: 0
        val playerVotes = (1 + state.clan.tier + (state.clan.vassalMerit / 30) + (rulerFavor / 15) + if (playerFiefCount == 0) 2 else 0)
            .coerceAtLeast(1)

        val candidates = mutableListOf(
            FiefCandidate(
                candidateId = "PLAYER",
                name = state.hero.name,
                clanName = state.clan.clanName,
                isPlayer = true,
                existingFiefCount = playerFiefCount,
                meritScore = state.clan.vassalMerit,
                baseVotes = playerVotes
            )
        )
        state.nobles
            .filter { it.alive && it.factionId == facId }
            .sortedByDescending { if (it.isRuler) 10 else it.charisma }
            .take(2)
            .forEach { warchief ->
                val fCount = state.settlements.count { it.type != SettlementType.VILLAGE && it.ownerName.equals(warchief.name, ignoreCase = true) }
                candidates.add(
                    FiefCandidate(
                        candidateId = warchief.id,
                        name = warchief.name,
                        clanName = warchief.clanName,
                        isPlayer = false,
                        existingFiefCount = fCount,
                        meritScore = warchief.loyaltyToRuler + warchief.prowess * 5,
                        baseVotes = (1 + warchief.charisma / 2 + if (fCount == 0) 2 else 0).coerceAtLeast(1)
                    )
                )
            }
        return FiefDistributionVote(
            settlementId = settlement.id,
            settlementName = settlement.name,
            factionId = facId,
            factionName = fac?.name ?: "Kingdom",
            candidates = candidates,
            playerMeritScore = state.clan.vassalMerit
        )
    }

    fun resolveFiefDistribution(state: CampaignState, candidateId: String, extraInfluenceSpent: Int): Pair<CampaignState, String> {
        val vote = state.pendingFiefDistribution ?: return state to "No active fief council."
        val spent = extraInfluenceSpent.coerceIn(0, state.clan.influence)
        val bonusVotes = spent / 12
        val ranked = vote.candidates.map { c ->
            c to (c.baseVotes + if (c.candidateId == candidateId) bonusVotes + 2 else 0)
        }
        val winner = ranked.maxByOrNull { it.second }!!.first

        val nextSettlements = state.settlements.map { s ->
            when {
                s.id == vote.settlementId -> s.copy(
                    ownerName = winner.name,
                    ownedByPlayer = winner.isPlayer
                )
                s.type == SettlementType.VILLAGE && s.boundTownId == vote.settlementId -> s.copy(
                    ownerName = winner.name,
                    ownedByPlayer = winner.isPlayer
                )
                else -> s
            }
        }
        val msg = if (winner.isPlayer) {
            "FIEF AWARDED! ${vote.factionName}'s Council granted ${vote.settlementName} to ${state.hero.name}'s clan!"
        } else {
            "${vote.factionName}'s Council awarded ${vote.settlementName} to Warchief ${winner.name}."
        }
        val log = CampaignLogEntry(state.day, msg, LogCategory.POLITICS)
        return state.copy(
            settlements = nextSettlements,
            clan = state.clan.copy(
                influence = state.clan.influence - spent,
                renown = state.clan.renown + if (winner.isPlayer) 25 else 5
            ),
            hero = state.hero.copy(fame = state.hero.fame + if (winner.isPlayer) 20 else 4),
            pendingFiefDistribution = null,
            chronicle = (listOf(log) + state.chronicle).take(40)
        ) to msg
    }

    fun promoteTroop(state: CampaignState, fromId: String, toId: String, count: Int = 1): CampaignState {
        val fromType = WorldCatalog.troops[fromId] ?: return state
        val toType = WorldCatalog.troops[toId] ?: return state
        if (toId !in fromType.upgradeOptions) return state
        val stack = state.playerTroops.firstOrNull { it.troopId == fromId } ?: return state

        val maxByCount = stack.healthyCount
        val maxByXp = stack.xpPool / fromType.xpToUpgrade.coerceAtLeast(1)
        val maxByGold = state.playerGold / fromType.upgradeCost.coerceAtLeast(1)
        val actualCount = minOf(count, maxByCount, maxByXp, maxByGold)
        if (actualCount <= 0) return state

        val updatedMap = state.playerTroops.associateBy { it.troopId }.toMutableMap()
        val remHealthy = stack.healthyCount - actualCount
        val remXp = stack.xpPool - actualCount * fromType.xpToUpgrade
        if (remHealthy + stack.woundedCount <= 0) {
            updatedMap.remove(fromId)
        } else {
            updatedMap[fromId] = stack.copy(healthyCount = remHealthy, xpPool = remXp)
        }

        val targetStack = updatedMap[toId]
        updatedMap[toId] = if (targetStack != null) {
            targetStack.copy(healthyCount = targetStack.healthyCount + actualCount)
        } else {
            PartyTroopStack(toId, healthyCount = actualCount)
        }

        return state.copy(
            playerGold = state.playerGold - actualCount * fromType.upgradeCost,
            playerTroops = updatedMap.values.toList()
        )
    }

    data class CaravanExtortOutcome(
        val state: CampaignState,
        val succeeded: Boolean,
        val message: String,
        val fallbackBriefing: BattleBriefing? = null
    )

    fun applyHostileActOnFaction(state: CampaignState, targetFactionId: String?, reason: String): CampaignState {
        if (targetFactionId == null) return state
        val relMap = state.clan.relationWithFactions.toMutableMap()
        val curRel = relMap[targetFactionId] ?: 0
        relMap[targetFactionId] = (curRel - 25).coerceIn(-100, 100)
        val myFacId = state.clan.allegianceFactionId
        var nextFactions = state.factions
        var nextTreaties = state.treaties
        if (myFacId != null && myFacId != targetFactionId) {
            nextFactions = state.factions.map { f ->
                when (f.id) {
                    myFacId -> f.copy(warsWith = (f.warsWith + targetFactionId).distinct())
                    targetFactionId -> f.copy(warsWith = (f.warsWith + myFacId).distinct())
                    else -> f
                }
            }
            nextTreaties = state.treaties.filterNot { it.involves(myFacId, targetFactionId) } +
                DiplomaticTreaty(myFacId, targetFactionId, DiplomaticStance.WAR, signedDay = state.day)
        }
        val facName = state.factions.firstOrNull { it.id == targetFactionId }?.name ?: targetFactionId
        val log = CampaignLogEntry(state.day, "$reason ($facName relation -25).", LogCategory.WAR)
        return state.copy(
            factions = nextFactions,
            treaties = nextTreaties,
            clan = state.clan.copy(relationWithFactions = relMap),
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
    }

    fun extortCaravan(state: CampaignState, partyId: String): CaravanExtortOutcome {
        val party = state.worldParties.firstOrNull { it.id == partyId }
            ?: return CaravanExtortOutcome(state, false, "Caravan is no longer nearby.")
        val chance = (40 + state.hero.charisma * 6 + state.hero.prowess * 3).coerceIn(25, 92)
        val rolled = Random.nextInt(100) < chance
        if (!rolled) {
            val hostileState = applyHostileActOnFaction(state, party.factionId, "Caravan guards resisted extortion!")
            val briefing = BattleBriefing(
                battleType = BattleType.FIELD_BATTLE,
                enemyName = party.name,
                enemyPartyId = party.id,
                settlementId = null,
                enemyFactionId = party.factionId,
                enemyTroops = party.troops,
                enemyTotalPower = calculatePartyPower(party.troops),
                playerTotalPower = calculatePartyPower(state.playerTroops) + calculateHeroPower(state.hero)
            )
            return CaravanExtortOutcome(
                state = hostileState.copy(isPaused = true),
                succeeded = false,
                message = "${party.name} refused your demand (${chance}% chance) and drew steel!",
                fallbackBriefing = briefing
            )
        }

        val goldGain = 220 + Random.nextInt(180) + state.hero.charisma * 15
        val nextGoods = state.inventoryGoods.toMutableMap()
        nextGoods[TradeGoodId.SILK.name] = (nextGoods[TradeGoodId.SILK.name] ?: 0) + 2
        nextGoods[TradeGoodId.SPICES.name] = (nextGoods[TradeGoodId.SPICES.name] ?: 0) + 1

        val relMap = state.clan.relationWithFactions.toMutableMap()
        if (party.factionId != null) {
            relMap[party.factionId] = ((relMap[party.factionId] ?: 0) - 10).coerceIn(-100, 100)
        }
        val nextParties = state.worldParties.map { p ->
            if (p.id == party.id) p.copy(defeatedUntilDay = state.day + 4) else p
        }
        val log = CampaignLogEntry(state.day, "Extorted ${party.name} for ${goldGain}g & Silk/Spices.", LogCategory.WAR)
        return CaravanExtortOutcome(
            state = state.copy(
                playerGold = state.playerGold + goldGain,
                inventoryGoods = nextGoods,
                hero = state.hero.copy(fame = state.hero.fame + 5, xp = state.hero.xp + 25),
                clan = state.clan.copy(relationWithFactions = relMap),
                worldParties = nextParties,
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            succeeded = true,
            message = "Caravan yielded +${goldGain} Denars, 2 Silk & 1 Spices!"
        )
    }
}
