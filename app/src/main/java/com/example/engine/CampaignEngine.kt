package com.example.engine

import com.example.data.CalradiaNavGraph
import com.example.data.WorldCatalog
import com.example.model.*
import com.example.ui.render3d.WorldMath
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
        fame >= 1250 -> FameTierInfo(5, "Living sovereign", 1250, 2500, 35, 3, 25, 900)
        fame >= 700 -> FameTierInfo(4, "Legend of calradia", 700, 1250, 24, 2, 18, 600)
        fame >= 350 -> FameTierInfo(3, "Hero of the realm", 350, 700, 16, 2, 12, 400)
        fame >= 160 -> FameTierInfo(2, "Renowned warchief", 160, 350, 10, 1, 7, 250)
        fame >= 60 -> FameTierInfo(1, "Noted captain", 60, 160, 5, 1, 3, 120)
        else -> FameTierInfo(0, "Unknown wanderer", 0, 60, 0, 0, 0, 0)
    }

    fun fameRankTitle(fame: Int): String = fameTierInfo(fame).rankTitle

    fun vassalRankTitle(merit: Int): String = when {
        merit >= 150 -> "High warchief"
        merit >= 75 -> "Shield-captain"
        merit >= 25 -> "Banneret"
        else -> "Sworn retainer"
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
            if (factionId == playerFacId) return false
            val playerFaction = state.factions.firstOrNull { it.id == playerFacId }
            val targetFaction = state.factions.firstOrNull { it.id == factionId }
            if (targetFaction?.vassalOfFactionId == playerFacId || playerFaction?.vassalOfFactionId == factionId) {
                return false
            }
            if (playerFaction?.warsWith?.contains(factionId) == true) return true
            val treaty = state.treaties.firstOrNull { it.involves(playerFacId, factionId) }
            if (treaty?.stance == DiplomaticStance.WAR) return true
            if (treaty != null && treaty.stance != DiplomaticStance.NEUTRAL) return false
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
        if (state.isPaused || !state.hero.alive || !deltaSeconds.isFinite() || deltaSeconds <= 0f) return SimulationStepResult(state)

        // Slow, atmospheric Bannerlord-paced day/night cycle (~2m50s per full day at 1x, ~57s at 3x)
        val simHours = deltaSeconds * 0.14f * state.timeSpeed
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

        if (state.pendingCaptivity != null) {
            val captor = state.pendingCaptivity.captorPartyId?.let { cid ->
                state.worldParties.firstOrNull { it.id == cid && it.defeatedUntilDay <= nextDay && it.totalHealthy > 0 }
            }
            if (captor != null) {
                px = captor.x
                py = captor.y
                tx = captor.x
                ty = captor.y
            }
            waypoints = emptyList()
            targetSettlementId = null
            targetPartyId = null
        } else if (state.waitingInSettlementId == null) {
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
            // Brisk, responsive Bannerlord-style travel speed across the 3200x2160 Calradia map
            val moveDist = effectiveSpeed * (simHours / 1.35f)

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
        val settlementById = HashMap<String, Settlement>(updatedSettlements.size)
        for (s in updatedSettlements) settlementById[s.id] = s
        val factionById = HashMap<String, Faction>(state.factions.size)
        for (f in state.factions) factionById[f.id] = f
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
                moveAndTickWorldParty(party, state, updatedSettlements, settlementById, factionById, px, py, simHours)
            }
        }.toMutableList()

        // 2B. AI vs AI Faction & Bandit Real-Time Map Clashes (All Warchiefs & Faction Leaders treated identically!)
        var bonusCommanderFame = 0
        var bonusCommanderRenown = 0
        val pendingAiDefeats = mutableListOf<Pair<WorldParty, WorldParty>>() // defeated to victor
        for (i in movedParties.indices) {
            val a = movedParties[i]
            if (a.defeatedUntilDay > nextDay || a.totalHealthy <= 0) continue
            for (j in i + 1 until movedParties.size) {
                val b = movedParties[j]
                if (b.defeatedUntilDay > nextDay || b.totalHealthy <= 0) continue
                val dx = a.x - b.x
                val dy = a.y - b.y
                if (dx * dx + dy * dy >= 784f) continue
                if (!arePartiesHostile(factionById, a, b)) continue
                run {
                    val pA = calculatePartyPower(a.troops).toFloat().coerceAtLeast(10f)
                    val pB = calculatePartyPower(b.troops).toFloat().coerceAtLeast(10f)
                    val lossA = if (Random.nextFloat() < pB / (pA + pB)) 1 else 0
                    val lossB = if (Random.nextFloat() < pA / (pA + pB)) 1 else 0
                    var remA = applyQuickSkirmishCasualties(a.troops, lossA)
                    var remB = applyQuickSkirmishCasualties(b.troops, lossB)
                    val aLost = remA.sumOf { it.healthyCount } <= 0
                    val bLost = remB.sumOf { it.healthyCount } <= 0

                    // Authentic Bannerlord combat XP: skirmishes & victories feed real xpPool for troop upgrades
                    if (!aLost) remA = grantTroopXpProportionally(remA, 14)
                    if (!bLost) remB = grantTroopXpProportionally(remB, 14)

                    var nextA = a.copy(
                        troops = remA,
                        clashingWithName = b.name,
                        clashAnimTicks = 8,
                        defeatedUntilDay = if (aLost) nextDay + 8 else 0
                    )
                    var nextB = b.copy(
                        troops = remB,
                        clashingWithName = a.name,
                        clashAnimTicks = 8,
                        defeatedUntilDay = if (bLost) nextDay + 8 else 0
                    )

                    if (aLost && !bLost) {
                        val spoils = if (a.type == WorldPartyType.BANDIT) Random.nextInt(55, 115) else (a.gold / 3).coerceIn(60, 420)
                        val winXp = (a.totalHealthy * 6 + 90).coerceIn(90, 280)
                        nextB = nextB.copy(
                            gold = b.gold + spoils,
                            troops = grantTroopXpProportionally(remB, winXp),
                            clashingWithName = null
                        )
                        if (b.type == WorldPartyType.COMMANDER) {
                            bonusCommanderFame += 5
                            bonusCommanderRenown += 4
                            logs.add(0, CampaignLogEntry(nextDay, "${b.name} defeated ${a.name} (+${spoils}g spoils)!", LogCategory.BATTLE))
                        }
                        if (a.type == WorldPartyType.LORD) {
                            pendingAiDefeats.add(nextA to nextB)
                        }
                    } else if (bLost && !aLost) {
                        val spoils = if (b.type == WorldPartyType.BANDIT) Random.nextInt(55, 115) else (b.gold / 3).coerceIn(60, 420)
                        val winXp = (b.totalHealthy * 6 + 90).coerceIn(90, 280)
                        nextA = nextA.copy(
                            gold = a.gold + spoils,
                            troops = grantTroopXpProportionally(remA, winXp),
                            clashingWithName = null
                        )
                        if (a.type == WorldPartyType.COMMANDER) {
                            bonusCommanderFame += 5
                            bonusCommanderRenown += 4
                            logs.add(0, CampaignLogEntry(nextDay, "${a.name} defeated ${b.name} (+${spoils}g spoils)!", LogCategory.BATTLE))
                        }
                        if (b.type == WorldPartyType.LORD) {
                            pendingAiDefeats.add(nextB to nextA)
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
        val cachedTowns by lazy(LazyThreadSafetyMode.NONE) {
            updatedSettlements.filter { it.type == SettlementType.TOWN }
        }
        val settlementIdxById = HashMap<String, Int>(updatedSettlements.size)
        for (i in updatedSettlements.indices) settlementIdxById[updatedSettlements[i].id] = i
        updatedParties.forEachIndexed { idx, p ->
            if (p.type == WorldPartyType.CARAVAN && p.targetSettlementId != null && p.defeatedUntilDay <= nextDay && p.totalHealthy > 0) {
                val destIdx = settlementIdxById[p.targetSettlementId] ?: -1
                if (destIdx >= 0) {
                    val dest = updatedSettlements[destIdx]
                    val dxC = p.x - dest.x
                    val dyC = p.y - dest.y
                    if (dxC * dxC + dyC * dyC < 576f) {
                        val (arrivedTown, newCargo) = EconomyEngine.applyCaravanArrival(dest, p)
                        updatedSettlements[destIdx] = arrivedTown
                        if (p.isPlayerCaravan) {
                            playerCaravanArrivals.add(idx to arrivedTown)
                        } else {
                            val towns = cachedTowns
                            var nextTown = dest
                            if (towns.size > 1) {
                                var pick = towns[Random.nextInt(towns.size)]
                                if (pick.id == dest.id) {
                                    pick = towns[(towns.indexOf(pick) + 1) % towns.size]
                                }
                                nextTown = pick
                            }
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

        // 3. Check if player encounters target party or hostile bandit nearby (skip while captive)
        if (state.pendingCaptivity == null && state.waitingInSettlementId == null && arrivedSettlementId == null) {
            val engagedParty = updatedParties.firstOrNull { p ->
                p.type != WorldPartyType.COMMANDER && !p.isPlayerCaravan &&
                    p.defeatedUntilDay <= nextDay && p.totalHealthy > 0 &&
                    (p.id == targetPartyId || (isHostileToFaction(state, p.factionId) && hypot(p.x - px, p.y - py) < 26f)) &&
                    hypot(p.x - px, p.y - py) < 34f
            }
            if (engagedParty != null) {
                val hostile = isHostileToFaction(state, engagedParty.factionId)
                if (hostile && (engagedParty.id == targetPartyId || engagedParty.totalHealthy <= totalHealthySize(state.playerTroops) * 2 + 8)) {
                    val (allyTroops, allyNames) = gatherNearbyAlliedReinforcements(state)
                    val allyPower = calculatePartyPower(allyTroops)
                    encounteredBriefing = BattleBriefing(
                        battleType = if (engagedParty.type == WorldPartyType.BANDIT) BattleType.BANDIT_AMBUSH else BattleType.FIELD_BATTLE,
                        enemyName = engagedParty.name,
                        enemyPartyId = engagedParty.id,
                        settlementId = null,
                        enemyFactionId = engagedParty.factionId,
                        enemyTroops = engagedParty.troops,
                        enemyTotalPower = calculatePartyPower(engagedParty.troops),
                        playerTotalPower = calculatePartyPower(state.playerTroops) + calculateHeroPower(state.hero, state.forgedWeapons) + allyPower,
                        alliedTroops = allyTroops,
                        alliedLordNames = allyNames,
                        biome = WorldMath.resolveBattleBiome(px, py),
                        terrainSeed = WorldMath.terrainSeedForLocation(px, py)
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
            isPaused = if (encounteredBriefing != null || arrivedSettlementId != null) true else state.isPaused,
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

        pendingAiDefeats.forEach { (defeatedParty, victorParty) ->
            intermediateState = resolveAiLordDefeat(intermediateState, defeatedParty, victorParty)
        }

        // Advance Diplomatic Envoys overland across Calradia
        intermediateState = DiplomacyEngine.advanceDiplomaticEnvoys(intermediateState, simHours)

        // 4. Daily Economy, Wages, Food, Healing, Sieges, AI Captives, Diplomacy, Marshal Council & Yearly Aging
        if (crossedDay) {
            intermediateState = processDailyTick(intermediateState)
            intermediateState = LegacyAndPoliticsEngine.triggerMarshalElectionIfDue(intermediateState)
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
        if (facA?.vassalOfFactionId == b.factionId || facB?.vassalOfFactionId == a.factionId) return false
        if (facA?.vassalOfFactionId != null && facA.vassalOfFactionId == facB?.vassalOfFactionId) return false
        return facA?.warsWith?.contains(b.factionId) == true || facB?.warsWith?.contains(a.factionId) == true
    }

    private fun arePartiesHostile(factionById: Map<String, Faction>, a: WorldParty, b: WorldParty): Boolean {
        if (a.type == WorldPartyType.BANDIT && b.type == WorldPartyType.BANDIT) return false
        if (a.type == WorldPartyType.BANDIT || b.type == WorldPartyType.BANDIT) return true
        if (a.factionId == null || b.factionId == null || a.factionId == b.factionId) return false
        if (a.type == WorldPartyType.CARAVAN && b.type == WorldPartyType.CARAVAN) return false
        if ((a.isPlayerCaravan && b.type == WorldPartyType.COMMANDER) || (b.isPlayerCaravan && a.type == WorldPartyType.COMMANDER)) return false
        val facA = factionById[a.factionId]
        val facB = factionById[b.factionId]
        if (facA?.vassalOfFactionId == b.factionId || facB?.vassalOfFactionId == a.factionId) return false
        if (facA?.vassalOfFactionId != null && facA.vassalOfFactionId == facB?.vassalOfFactionId) return false
        return facA?.warsWith?.contains(b.factionId) == true || facB?.warsWith?.contains(a.factionId) == true
    }

    private fun applyQuickSkirmishCasualties(
        troops: List<PartyTroopStack>,
        count: Int,
        woundRatio: Float = 0.58f
    ): List<PartyTroopStack> {
        if (count <= 0) return troops
        var rem = count
        return troops.mapNotNull { stack ->
            if (rem > 0 && stack.healthyCount > 0) {
                val drop = min(rem, stack.healthyCount)
                rem -= drop
                val left = stack.healthyCount - drop
                var wounded = 0
                repeat(drop) {
                    if (Random.nextFloat() < woundRatio) wounded++
                }
                val nextWounded = stack.woundedCount + wounded
                if (left + nextWounded <= 0) null
                else stack.copy(healthyCount = left, woundedCount = nextWounded)
            } else stack
        }
    }

    private fun healTroopStacks(troops: List<PartyTroopStack>, healBudget: Int): List<PartyTroopStack> {
        if (healBudget <= 0 || troops.none { it.woundedCount > 0 }) return troops
        var budget = healBudget
        return troops.map { stack ->
            if (stack.woundedCount > 0 && budget > 0) {
                val healNow = min(stack.woundedCount, budget)
                budget -= healNow
                stack.copy(healthyCount = stack.healthyCount + healNow, woundedCount = stack.woundedCount - healNow)
            } else stack
        }
    }

    internal fun grantTroopXpProportionally(
        troops: List<PartyTroopStack>,
        totalXp: Int
    ): List<PartyTroopStack> {
        if (totalXp <= 0 || troops.isEmpty()) return troops
        var eligibleHealthy = 0
        for (st in troops) {
            if (st.healthyCount > 0 && WorldCatalog.troops[st.troopId]?.upgradeOptions?.isNotEmpty() == true) {
                eligibleHealthy += st.healthyCount
            }
        }
        if (eligibleHealthy <= 0) return troops
        var remaining = totalXp
        var firstEligibleIdx = -1
        val out = troops.mapIndexed { idx, st ->
            val canUpgrade = st.healthyCount > 0 && WorldCatalog.troops[st.troopId]?.upgradeOptions?.isNotEmpty() == true
            if (!canUpgrade) {
                st
            } else {
                if (firstEligibleIdx < 0) firstEligibleIdx = idx
                val share = ((totalXp.toLong() * st.healthyCount) / eligibleHealthy).toInt().coerceAtLeast(1)
                val grant = min(remaining, share)
                remaining -= grant
                val cap = (WorldCatalog.troops[st.troopId]?.xpToUpgrade ?: 200) * st.healthyCount
                st.copy(xpPool = (st.xpPool + grant).coerceAtMost(cap))
            }
        }.toMutableList()
        if (remaining > 0 && firstEligibleIdx >= 0) {
            val st = out[firstEligibleIdx]
            val cap = (WorldCatalog.troops[st.troopId]?.xpToUpgrade ?: 200) * st.healthyCount
            out[firstEligibleIdx] = st.copy(xpPool = (st.xpPool + remaining).coerceAtMost(cap))
        }
        return out
    }

    private fun culturalDoctrineRatio(culture: CultureId, formation: TroopFormation): Float = when (culture) {
        CultureId.KHUZAAR -> when (formation) {
            TroopFormation.INFANTRY -> 0.25f
            TroopFormation.ARCHERS -> 0.15f
            TroopFormation.CAVALRY -> 0.20f
            TroopFormation.HORSE_ARCHERS -> 0.40f
        }
        CultureId.BATTANIA -> when (formation) {
            TroopFormation.INFANTRY -> 0.45f
            TroopFormation.ARCHERS -> 0.40f
            TroopFormation.CAVALRY -> 0.15f
            TroopFormation.HORSE_ARCHERS -> 0.00f
        }
        CultureId.VLANDIR -> when (formation) {
            TroopFormation.INFANTRY -> 0.40f
            TroopFormation.ARCHERS -> 0.30f
            TroopFormation.CAVALRY -> 0.30f
            TroopFormation.HORSE_ARCHERS -> 0.00f
        }
        CultureId.ASARAI -> when (formation) {
            TroopFormation.INFANTRY -> 0.40f
            TroopFormation.ARCHERS -> 0.25f
            TroopFormation.CAVALRY -> 0.35f
            TroopFormation.HORSE_ARCHERS -> 0.00f
        }
        CultureId.STYRGJA -> when (formation) {
            TroopFormation.INFANTRY -> 0.65f
            TroopFormation.ARCHERS -> 0.15f
            TroopFormation.CAVALRY -> 0.20f
            TroopFormation.HORSE_ARCHERS -> 0.00f
        }
        CultureId.EMPIRE -> when (formation) {
            TroopFormation.INFANTRY -> 0.45f
            TroopFormation.ARCHERS -> 0.25f
            TroopFormation.CAVALRY -> 0.25f
            TroopFormation.HORSE_ARCHERS -> 0.05f
        }
    }

    internal fun promoteAiTroopsWithXp(
        troops: List<PartyTroopStack>,
        gold: Int,
        culture: CultureId,
        maxPromotionsPerDay: Int = 4
    ): Triple<List<PartyTroopStack>, Int, Boolean> {
        if (troops.isEmpty() || maxPromotionsPerDay <= 0) return Triple(troops, gold, false)
        val map = LinkedHashMap<String, PartyTroopStack>(troops.size + 4)
        for (st in troops) map[st.troopId] = st

        var curGold = gold
        var remainingPromotions = maxPromotionsPerDay
        var didPromote = false

        val totalSoldiers = troops.sumOf { it.healthyCount }.coerceAtLeast(1).toFloat()
        var infCount = 0
        var arcCount = 0
        var cavCount = 0
        var haCount = 0
        for (st in troops) {
            when (WorldCatalog.troops[st.troopId]?.formation) {
                TroopFormation.INFANTRY -> infCount += st.healthyCount
                TroopFormation.ARCHERS -> arcCount += st.healthyCount
                TroopFormation.CAVALRY -> cavCount += st.healthyCount
                TroopFormation.HORSE_ARCHERS -> haCount += st.healthyCount
                null -> Unit
            }
        }

        // Iterate deterministic snapshot so newly created upgraded stacks don't double-upgrade same day
        val snapshot = troops.toList()
        for (st in snapshot) {
            if (remainingPromotions <= 0) break
            val curStack = map[st.troopId] ?: continue
            if (curStack.healthyCount <= 0) continue
            val fromT = WorldCatalog.troops[curStack.troopId] ?: continue
            if (fromT.upgradeOptions.isEmpty()) continue
            val xpNeeded = fromT.xpToUpgrade.coerceAtLeast(1)
            if (curStack.xpPool < xpNeeded) continue
            val upgCost = fromT.upgradeCost.coerceAtLeast(0)
            if (curGold < upgCost) continue

            val byXp = curStack.xpPool / xpNeeded
            val byGold = if (upgCost > 0) curGold / upgCost else curStack.healthyCount
            val qty = minOf(curStack.healthyCount, byXp, byGold, remainingPromotions)
            if (qty <= 0) continue

            val nextId = if (fromT.upgradeOptions.size == 1) {
                fromT.upgradeOptions.first()
            } else {
                fromT.upgradeOptions.maxByOrNull { candId ->
                    val candT = WorldCatalog.troops[candId] ?: return@maxByOrNull -999f
                    val curRatio = when (candT.formation) {
                        TroopFormation.INFANTRY -> infCount / totalSoldiers
                        TroopFormation.ARCHERS -> arcCount / totalSoldiers
                        TroopFormation.CAVALRY -> cavCount / totalSoldiers
                        TroopFormation.HORSE_ARCHERS -> haCount / totalSoldiers
                    }
                    val targetRatio = culturalDoctrineRatio(culture, candT.formation)
                    val deficitScore = (targetRatio - curRatio) * 100f
                    val shieldAntiCavTieBreak = (if (candT.hasShield) 0.4f else 0f) + (if (candT.isAntiCavalry) 0.3f else 0f)
                    deficitScore + shieldAntiCavTieBreak
                } ?: fromT.upgradeOptions.first()
            }
            val nextT = WorldCatalog.troops[nextId] ?: continue

            curGold -= qty * upgCost
            remainingPromotions -= qty
            didPromote = true

            val remHealthy = curStack.healthyCount - qty
            val remXp = (curStack.xpPool - qty * xpNeeded).coerceAtLeast(0)
            if (remHealthy + curStack.woundedCount <= 0) {
                map.remove(curStack.troopId)
            } else {
                map[curStack.troopId] = curStack.copy(healthyCount = remHealthy, xpPool = remXp)
            }

            val exUp = map[nextId]
            map[nextId] = if (exUp != null) {
                exUp.copy(healthyCount = exUp.healthyCount + qty)
            } else {
                PartyTroopStack(nextId, qty)
            }

            when (fromT.formation) {
                TroopFormation.INFANTRY -> infCount = (infCount - qty).coerceAtLeast(0)
                TroopFormation.ARCHERS -> arcCount = (arcCount - qty).coerceAtLeast(0)
                TroopFormation.CAVALRY -> cavCount = (cavCount - qty).coerceAtLeast(0)
                TroopFormation.HORSE_ARCHERS -> haCount = (haCount - qty).coerceAtLeast(0)
            }
            when (nextT.formation) {
                TroopFormation.INFANTRY -> infCount += qty
                TroopFormation.ARCHERS -> arcCount += qty
                TroopFormation.CAVALRY -> cavCount += qty
                TroopFormation.HORSE_ARCHERS -> haCount += qty
            }
        }

        return Triple(if (didPromote) map.values.toList() else troops, curGold, didPromote)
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
                val cul = fac?.culture ?: party.homeCulture ?: CultureId.EMPIRE
                val home = settlements
                    .filter { it.factionId == party.factionId && it.type != SettlementType.VILLAGE && !it.isUnderSiege }
                    .randomOrNull()
                    ?: settlements.firstOrNull { it.factionId == party.factionId && !it.isUnderSiege }
                    ?: settlements.first()
                val (hx, hy) = CalradiaNavGraph.clampToNearestLand(home.x + 12f, home.y + 12f)
                val starterId = WorldCatalog.starterRecruitFor(cul)
                val t2Id = WorldCatalog.troops[starterId]?.upgradeOptions?.firstOrNull() ?: starterId
                // Defeated lords escape with only 3-5 personal household retainers (no magical full army respawn!)
                val guardT1 = 2 + Random.nextInt(2)
                val guardT2 = 1 + Random.nextInt(2)
                val retinue = buildList {
                    add(PartyTroopStack(starterId, guardT1))
                    if (t2Id != starterId) add(PartyTroopStack(t2Id, guardT2))
                }
                party.copy(
                    x = hx, y = hy,
                    targetX = home.x, targetY = home.y,
                    targetSettlementId = home.id,
                    gold = maxOf(party.gold, 240),
                    troops = retinue,
                    defeatedUntilDay = 0,
                    routeWaypoints = emptyList(),
                    clashingWithName = null,
                    clashAnimTicks = 0,
                    restingSettlementId = home.id,
                    restingUntilDay = 0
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
        settlementById: Map<String, Settlement>,
        factionById: Map<String, Faction>,
        playerX: Float,
        playerY: Float,
        simHours: Float
    ): WorldParty {
        val nextAnim = (party.clashAnimTicks - 1).coerceAtLeast(0)
        val nextClashName = if (nextAnim > 0) party.clashingWithName else null
        var restingSid = party.restingSettlementId
        var restingUntil = party.restingUntilDay

        // Lords resting in a Great Hall hold position inside their host Town/Castle
        if (party.type == WorldPartyType.LORD && restingSid != null) {
            val restTown = settlementById[restingSid]
            val stillResting = restingUntil > state.day && restTown != null && restTown.factionId == party.factionId && !restTown.isUnderSiege
            if (stillResting) {
                return party.copy(
                    x = restTown.x,
                    y = restTown.y,
                    targetX = restTown.x,
                    targetY = restTown.y,
                    routeWaypoints = emptyList(),
                    clashAnimTicks = nextAnim,
                    clashingWithName = nextClashName
                )
            } else {
                restingSid = null
                restingUntil = 0
            }
        }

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
                    if (party.id == "party_sister_captors" || party.id.startsWith("party_conspiracy_")) {
                        val anchorX = if (party.id.startsWith("party_conspiracy_")) playerX else 520f
                        val anchorY = if (party.id.startsWith("party_conspiracy_")) playerY else 385f
                        val (rx, ry) = CalradiaNavGraph.clampToNearestLand(
                            anchorX + Random.nextInt(-95, 96),
                            anchorY + Random.nextInt(-85, 86)
                        )
                        tx = rx; ty = ry; aiState = PartyAiState.PATROL
                    } else if (distPlayer < 220f && party.totalHealthy < 12) {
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
                    val fac = party.factionId?.let { factionById[it] }
                    val suzerainFac = fac?.vassalOfFactionId?.let { sid -> factionById[sid] }
                    val governingFac = suzerainFac?.takeIf { it.strategicOrder != StrategicOrderType.NONE } ?: fac

                    // Strategic War Directive (issued by Faction Leader or Chief of War!)
                    if (governingFac != null && governingFac.strategicOrder != StrategicOrderType.NONE && party.totalHealthy >= 14) {
                        val orderSettlement = governingFac.strategicTargetSettlementId?.let { oid -> settlementById[oid] }
                        when (governingFac.strategicOrder) {
                            StrategicOrderType.FOLLOW_MARSHAL -> {
                                val distToLeader = hypot(playerX - party.x, playerY - party.y)
                                val followPlayer = governingFac.id == state.clan.allegianceFactionId &&
                                    (state.clan.allegianceType == AllegianceType.RULER || governingFac.chiefOfWarId == "PLAYER")
                                if (followPlayer) {
                                    if (distToLeader > 48f && (hypot(tx - playerX, ty - playerY) > 42f || waypoints.isEmpty())) {
                                        val (fx, fy) = CalradiaNavGraph.clampToNearestLand(playerX, playerY)
                                        tx = fx; ty = fy; targetSid = null
                                        aiState = PartyAiState.ENGAGE
                                        waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                                    }
                                    // Jump straight to movement integration using updated target
                                    val g = waypoints.firstOrNull()
                                    val destX2 = g?.x ?: tx
                                    val destY2 = g?.y ?: ty
                                    val dx2 = destX2 - party.x
                                    val dy2 = destY2 - party.y
                                    val dist2 = hypot(dx2, dy2)
                                    val step2 = party.speed * (simHours / 1.50f)
                                    val (nx2, ny2) = if (dist2 > 36f) {
                                        CalradiaNavGraph.stepLandSafe(party.x, party.y, (dx2 / dist2) * min(step2, dist2), (dy2 / dist2) * min(step2, dist2))
                                    } else party.x to party.y
                                    return party.copy(
                                        x = nx2, y = ny2, targetX = tx, targetY = ty, targetSettlementId = null,
                                        aiState = PartyAiState.ENGAGE, routeWaypoints = waypoints,
                                        clashAnimTicks = nextAnim, clashingWithName = nextClashName,
                                        restingSettlementId = null, restingUntilDay = 0
                                    )
                                }
                            }
                            StrategicOrderType.ATTACK_SETTLEMENT -> {
                                if (orderSettlement != null && orderSettlement.factionId != party.factionId) {
                                    tx = orderSettlement.x; ty = orderSettlement.y; targetSid = orderSettlement.id
                                    aiState = PartyAiState.MARCH_TO_SIEGE
                                    if (waypoints.isEmpty() && hypot(tx - party.x, ty - party.y) > 45f) {
                                        waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                                    }
                                }
                            }
                            StrategicOrderType.DEFEND_SETTLEMENT -> {
                                if (orderSettlement != null) {
                                    tx = orderSettlement.x; ty = orderSettlement.y; targetSid = orderSettlement.id
                                    aiState = PartyAiState.ENGAGE
                                    if (waypoints.isEmpty() && hypot(tx - party.x, ty - party.y) > 42f) {
                                        waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                                    }
                                }
                            }
                            StrategicOrderType.RALLY_POINT -> {
                                val rx = governingFac.strategicTargetX
                                val ry = governingFac.strategicTargetY
                                if (rx != null && ry != null) {
                                    tx = rx; ty = ry; targetSid = governingFac.strategicTargetSettlementId
                                    aiState = PartyAiState.ENGAGE
                                    if (waypoints.isEmpty() && hypot(tx - party.x, ty - party.y) > 45f) {
                                        waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                                    }
                                }
                            }
                            StrategicOrderType.NONE -> Unit
                        }
                    }

                    // If lord arrived at a friendly Town/Castle while depleted or patrolling, enter Great Hall to rest & muster!
                    val arrivedFriendly = targetSid?.let { tid ->
                        settlementById[tid]?.takeIf {
                            it.type != SettlementType.VILLAGE && it.factionId == party.factionId && !it.isUnderSiege
                        }
                    }
                    if (governingFac?.strategicOrder == StrategicOrderType.NONE &&
                        waypoints.isEmpty() && distToFinal < 24f && arrivedFriendly != null &&
                        (party.totalHealthy < 44 || Random.nextFloat() < 0.34f)
                    ) {
                        return party.copy(
                            x = arrivedFriendly.x,
                            y = arrivedFriendly.y,
                            targetX = arrivedFriendly.x,
                            targetY = arrivedFriendly.y,
                            targetSettlementId = arrivedFriendly.id,
                            restingSettlementId = arrivedFriendly.id,
                            restingUntilDay = state.day + 2,
                            aiState = PartyAiState.PATROL,
                            routeWaypoints = emptyList(),
                            clashAnimTicks = nextAnim,
                            clashingWithName = nextClashName
                        )
                    }

                    val besiegedOwn = if (party.totalHealthy >= 24) {
                        settlements.firstOrNull {
                            it.factionId == party.factionId && it.isUnderSiege && it.type != SettlementType.VILLAGE
                        }
                    } else null

                    // Army Rally: allied Warchiefs coalesce into multi-lord Kingdom Armies around an active besieging Marshal/Lord
                    val rallyMarshal = if (besiegedOwn == null && party.totalHealthy >= 20) {
                        state.worldParties.firstOrNull { ally ->
                            ally.id != party.id &&
                                ally.type == WorldPartyType.LORD &&
                                ally.factionId == party.factionId &&
                                ally.defeatedUntilDay <= state.day &&
                                ally.totalHealthy >= 30 &&
                                ally.aiState == PartyAiState.MARCH_TO_SIEGE &&
                                ally.targetSettlementId != null
                        }
                    } else null

                    // If depleted (< 34 healthy troops), march to friendly non-raided villages/towns with recruits first
                    val recruitStop = if (party.totalHealthy < 34) {
                        var bestRecruit: Settlement? = null
                        var bestRecruitScore = Float.MAX_VALUE
                        for (s in settlements) {
                            if (s.factionId != party.factionId || s.isUnderSiege || s.raidedUntilDay > state.day) continue
                            var poolSum = 0
                            for (cnt in s.recruitPool.values) poolSum += cnt
                            if (poolSum < 2) continue
                            val dxR = s.x - party.x
                            val dyR = s.y - party.y
                            val weight = if (s.type == SettlementType.VILLAGE) 0.81f else 1.0f
                            val d2 = (dxR * dxR + dyR * dyR) * weight
                            if (d2 < bestRecruitScore) {
                                bestRecruitScore = d2
                                bestRecruit = s
                            }
                        }
                        bestRecruit
                    } else null

                    // Rebuilding / leveling lords opportunistically hunt nearby Bandit warbands for combat XP & spoils
                    val nearbyBandit = if (besiegedOwn == null && party.totalHealthy in 12..40 && (recruitStop == null || party.totalHealthy >= 18)) {
                        var bestBandit: WorldParty? = null
                        var bestDistSq = 240f * 240f
                        for (cand in state.worldParties) {
                            if (cand.type != WorldPartyType.BANDIT || cand.defeatedUntilDay > state.day || cand.totalHealthy < 5) continue
                            if (cand.totalHealthy > party.totalHealthy + 4) continue
                            val dxB = cand.x - party.x
                            val dyB = cand.y - party.y
                            val d2 = dxB * dxB + dyB * dyB
                            if (d2 < bestDistSq) {
                                bestDistSq = d2
                                bestBandit = cand
                            }
                        }
                        bestBandit
                    } else null

                    if (besiegedOwn != null) {
                        tx = besiegedOwn.x; ty = besiegedOwn.y; targetSid = besiegedOwn.id
                        aiState = PartyAiState.ENGAGE
                        waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                    } else if (recruitStop != null && (governingFac?.strategicOrder == StrategicOrderType.NONE || party.totalHealthy < 20)) {
                        tx = recruitStop.x; ty = recruitStop.y; targetSid = recruitStop.id
                        aiState = PartyAiState.PATROL
                        waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                    } else if (governingFac?.strategicOrder == StrategicOrderType.ATTACK_SETTLEMENT && governingFac.strategicTargetSettlementId != null) {
                        val ordFief = settlementById[governingFac.strategicTargetSettlementId]
                        if (ordFief != null && ordFief.factionId != party.factionId) {
                            tx = ordFief.x; ty = ordFief.y; targetSid = ordFief.id
                            aiState = PartyAiState.MARCH_TO_SIEGE
                            waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                        }
                    } else if (governingFac?.strategicOrder == StrategicOrderType.DEFEND_SETTLEMENT && governingFac.strategicTargetSettlementId != null) {
                        val ordFief = settlementById[governingFac.strategicTargetSettlementId]
                        if (ordFief != null) {
                            tx = ordFief.x; ty = ordFief.y; targetSid = ordFief.id
                            aiState = PartyAiState.ENGAGE
                            waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                        }
                    } else if (nearbyBandit != null && Random.nextFloat() < 0.72f) {
                        tx = nearbyBandit.x; ty = nearbyBandit.y; targetSid = null
                        aiState = PartyAiState.HUNT_ENEMIES
                        waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                    } else if (rallyMarshal != null && Random.nextFloat() < 0.68f) {
                        tx = rallyMarshal.targetX; ty = rallyMarshal.targetY; targetSid = rallyMarshal.targetSettlementId
                        aiState = PartyAiState.MARCH_TO_SIEGE
                        waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                    } else {
                        var chosenMajor: Settlement? = null
                        if (fac != null && fac.warsWith.isNotEmpty() && party.totalHealthy >= 28 && Random.nextFloat() < 0.62f) {
                            var bestScore = Float.MAX_VALUE
                            for (s in settlements) {
                                if (s.type == SettlementType.VILLAGE || s.factionId !in fac.warsWith) continue
                                val d2 = (s.x - party.x) * (s.x - party.x) + (s.y - party.y) * (s.y - party.y)
                                val sc = d2 * (0.45f + Random.nextFloat() * 0.90f)
                                if (sc < bestScore) {
                                    bestScore = sc
                                    chosenMajor = s
                                }
                            }
                        }

                        if (chosenMajor != null) {
                            tx = chosenMajor.x; ty = chosenMajor.y; targetSid = chosenMajor.id
                            aiState = PartyAiState.MARCH_TO_SIEGE
                            waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                        } else {
                            var chosenVillage: Settlement? = null
                            if (fac != null && fac.warsWith.isNotEmpty() && party.totalHealthy in 16..42 && Random.nextFloat() < 0.55f) {
                                var bestD2 = Float.MAX_VALUE
                                for (s in settlements) {
                                    if (s.type != SettlementType.VILLAGE || s.raidedUntilDay > state.day || s.factionId !in fac.warsWith) continue
                                    val d2 = (s.x - party.x) * (s.x - party.x) + (s.y - party.y) * (s.y - party.y)
                                    if (d2 < bestD2) {
                                        bestD2 = d2
                                        chosenVillage = s
                                    }
                                }
                            }
                            if (chosenVillage != null) {
                                tx = chosenVillage.x; ty = chosenVillage.y; targetSid = chosenVillage.id
                                aiState = PartyAiState.RAID
                                waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                            } else {
                                val own = settlements.filter { it.factionId == party.factionId && !it.isUnderSiege }.ifEmpty { settlements }
                                val patrolTarget = own.random()
                                val (px2, py2) = CalradiaNavGraph.clampToNearestLand(
                                    patrolTarget.x + Random.nextInt(-30, 31),
                                    patrolTarget.y + Random.nextInt(-30, 31)
                                )
                                tx = px2; ty = py2; targetSid = patrolTarget.id
                                aiState = PartyAiState.PATROL
                                waypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, tx, ty)
                            }
                        }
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
                    var nearbyEnemy: WorldParty? = null
                    var bestDistSq = 520f * 520f
                    for (cand in state.worldParties) {
                        if (cand.defeatedUntilDay > state.day || cand.totalHealthy <= 0) continue
                        val dx = cand.x - party.x
                        val dy = cand.y - party.y
                        val d2 = dx * dx + dy * dy
                        if (d2 < bestDistSq && arePartiesHostile(state.factions, party, cand)) {
                            bestDistSq = d2
                            nearbyEnemy = cand
                        }
                    }
                    if (nearbyEnemy != null) {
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
        val step = party.speed * (simHours / 1.50f)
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
            clashingWithName = nextClashName,
            restingSettlementId = restingSid,
            restingUntilDay = restingUntil
        )
    }

    private fun processDailyTick(state: CampaignState): CampaignState {
        val day = state.day
        val logs = state.chronicle.toMutableList()
        var gold = state.playerGold
        var morale = state.playerMorale

        // 1. Wages & Bannerlord Fief Taxation (Town tax + Tariffs + Village Hearth Dues - Siege/Raid/Inefficiency)
        val wages = calculateDailyWages(state)
        val fiefTaxes = state.settlements
            .filter { it.ownedByPlayer }
            .sumOf { s -> EconomyEngine.calculateSettlementTaxBreakdown(state, s).grossBeforeUpkeep }
        val clanTreasuryTaxCut = (fiefTaxes * 0.20f).roundToInt()
        val personalTaxShare = fiefTaxes - clanTreasuryTaxCut
        val mercenaryPay = if (state.clan.allegianceType == AllegianceType.MERCENARY) {
            state.clan.influence * 2 + 120
        } else 0

        val netGold = personalTaxShare + mercenaryPay - wages
        gold = (gold + netGold).coerceAtLeast(0)
        var nextClanTreasury = state.clan.clanTreasury + clanTreasuryTaxCut
        if (gold == 0 && wages > 0) {
            morale = (morale - 8).coerceIn(10, 100)
            logs.add(0, CampaignLogEntry(day, "Personal purse empty! Unpaid troops lose morale (transfer funds from Clan Treasury if stocked).", LogCategory.CLAN))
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

        // 3. Gradual Wounded Healing (Hero & Party Troops — never instant)
        val surgeonSkill = BannerlordProgressionEngine.clanRoleBonusRating(state, ClanRole.SURGEON)
        val effMed = effectiveSkill(state, { it.medicineBonus }, max(state.hero.medicine, surgeonSkill / 14))
        val vetHealBonus = if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_med_vet")) 2 else 0
        val healRate = (if (state.waitingInSettlementId != null) 2 else 1) + effMed / 2 + vetHealBonus
        val healedTroops = healTroopStacks(state.playerTroops, healRate)
        val heroHeal = if (state.waitingInSettlementId != null) 18 + effMed * 3 else 7 + effMed * 2
        val nextHero = state.hero.copy(
            currentHp = (state.hero.currentHp + heroHeal).coerceAtMost(state.hero.maxHp)
        )

        // 4. Supply-Chain Economy, Garrison Wounded Recovery, Garrison XP Drills & Realistic Kingdom Taxation
        val nextFactions = state.factions.toMutableList()
        val factionIdxById = HashMap<String, Int>(nextFactions.size)
        for (i in nextFactions.indices) factionIdxById[nextFactions[i].id] = i
        var nextSettlements = EconomyEngine.tickSupplyChainWorld(state.settlements, day)
            .map { s ->
                val garrHeal = if (s.isUnderSiege) 1 else 3
                var curGar = healTroopStacks(s.garrison, garrHeal)
                if (s.type != SettlementType.VILLAGE && !s.isUnderSiege && curGar.isNotEmpty()) {
                    val garHealthy = curGar.sumOf { it.healthyCount }
                    if (garHealthy > 0) {
                        curGar = grantTroopXpProportionally(curGar, garHealthy * 6)
                        val fIdx = factionIdxById[s.factionId]
                        if (fIdx != null && nextFactions[fIdx].treasury >= 200) {
                            val (upGar, nextFacTreasury, didGarProm) = promoteAiTroopsWithXp(
                                troops = curGar,
                                gold = (nextFactions[fIdx].treasury - 150).coerceAtLeast(0),
                                culture = s.culture,
                                maxPromotionsPerDay = 2
                            )
                            if (didGarProm) {
                                curGar = upGar
                                val spent = ((nextFactions[fIdx].treasury - 150).coerceAtLeast(0)) - nextFacTreasury
                                if (spent > 0) {
                                    nextFactions[fIdx] = nextFactions[fIdx].copy(
                                        treasury = (nextFactions[fIdx].treasury - spent).coerceAtLeast(0)
                                    )
                                }
                            }
                        }
                    }
                }
                if (curGar !== s.garrison) s.copy(garrison = curGar) else s
            }
            .toMutableList()

        val taxEvalState = state.copy(settlements = nextSettlements, factions = nextFactions)
        val nonVillageByFaction = HashMap<String, MutableList<Settlement>>(nextFactions.size)
        for (s in nextSettlements) {
            if (s.type != SettlementType.VILLAGE) {
                nonVillageByFaction.getOrPut(s.factionId) { mutableListOf() }.add(s)
            }
        }
        val settlementTaxDeltas = HashMap<String, Triple<Int, Int, Int>>(nextFactions.size)
        // Kingdom Treasury Daily Tax Collection + Loyalty/Security response to Tax Rate & Policies
        for (i in nextFactions.indices) {
            val fac = nextFactions[i]
            val realmFiefs = nonVillageByFaction[fac.id]
            if (!realmFiefs.isNullOrEmpty()) {
                var realmGross = 0
                for (s in realmFiefs) {
                    realmGross += EconomyEngine.calculateSettlementTaxBreakdown(taxEvalState, s).grossBeforeUpkeep
                }
                val crownShare = (realmGross * 0.25f).roundToInt().coerceAtLeast(if (realmGross > 0) 30 else 0)
                nextFactions[i] = fac.copy(treasury = fac.treasury + crownShare)

                val highTaxPenalty = fac.taxRatePct >= 23
                val lowTaxBonus = fac.taxRatePct <= 11
                val hasTrialByJury = KingdomPolicy.TRIAL_BY_JURY in fac.activePolicies
                if (highTaxPenalty || lowTaxBonus || hasTrialByJury) {
                    val loyalDelta = (if (highTaxPenalty) -1 else 0) +
                        (if (lowTaxBonus) 1 else 0) +
                        (if (hasTrialByJury) 1 else 0)
                    val secDelta = (if (highTaxPenalty) -1 else 0) +
                        (if (hasTrialByJury) 1 else 0)
                    val prospDelta = if (highTaxPenalty) -6 else if (lowTaxBonus) 4 else 0
                    settlementTaxDeltas[fac.id] = Triple(loyalDelta, secDelta, prospDelta)
                }
            }
        }
        if (settlementTaxDeltas.isNotEmpty()) {
            for (idx in nextSettlements.indices) {
                val s = nextSettlements[idx]
                if (s.type == SettlementType.VILLAGE) continue
                val deltas = settlementTaxDeltas[s.factionId] ?: continue
                val fac = factionIdxById[s.factionId]?.let { nextFactions[it] } ?: continue
                val highTaxPenalty = fac.taxRatePct >= 23
                val lowTaxBonus = fac.taxRatePct <= 11
                val hasTrialByJury = KingdomPolicy.TRIAL_BY_JURY in fac.activePolicies
                val loyalDelta = (if (highTaxPenalty) -1 else 0) +
                    (if (lowTaxBonus && s.loyalty < 88) 1 else 0) +
                    (if (hasTrialByJury && s.loyalty < 92) 1 else 0)
                val secDelta = (if (highTaxPenalty) -1 else 0) +
                    (if (hasTrialByJury && s.security < 92) 1 else 0)
                val prospDelta = deltas.third
                if (loyalDelta != 0 || secDelta != 0 || prospDelta != 0) {
                    nextSettlements[idx] = s.copy(
                        loyalty = (s.loyalty + loyalDelta).coerceIn(15, 100),
                        security = (s.security + secDelta).coerceIn(15, 100),
                        prosperity = (s.prosperity + prospDelta).coerceIn(500, 9500)
                    )
                }
            }
        }

        // AI Siege Resolution + Multi-Lord Army Assault + Village Raids + Warscore Updates
        val newlyCapturedOwners = mutableMapOf<String, Pair<String, String>>()
        val capturedSettlementsForPlayerFac = mutableListOf<Settlement>()
        val conquestPairs = mutableListOf<Pair<String, String>>() // attackerFacId to defenderFacId
        val activeDailyLords = state.worldParties.filter {
            it.type == WorldPartyType.LORD && it.defeatedUntilDay <= day && it.totalHealthy >= 12
        }
        nextSettlements = nextSettlements.map { s ->
            val fac = factionIdxById[s.factionId]?.let { nextFactions[it] }
            if (s.type == SettlementType.VILLAGE) {
                val raider = if (s.raidedUntilDay < day) {
                    activeDailyLords.firstOrNull { wp ->
                        wp.totalHealthy >= 18 &&
                            fac?.warsWith?.contains(wp.factionId) == true &&
                            (wp.x - s.x) * (wp.x - s.x) + (wp.y - s.y) * (wp.y - s.y) < 1024f
                    }
                } else null
                return@map if (raider != null) {
                    logs.add(0, CampaignLogEntry(day, "RAID: ${raider.name} plundered the village of ${s.name}!", LogCategory.WAR))
                    s.copy(
                        raidedUntilDay = day + 6,
                        prosperity = (s.prosperity - 90).coerceAtLeast(350),
                        loyalty = (s.loyalty - 5).coerceAtLeast(10)
                    )
                } else s
            }
            val attackingLords = activeDailyLords.filter { wp ->
                wp.totalHealthy >= 20 &&
                    fac?.warsWith?.contains(wp.factionId) == true &&
                    (wp.x - s.x) * (wp.x - s.x) + (wp.y - s.y) * (wp.y - s.y) < 3364f
            }
            val defendingLords = activeDailyLords.filter { wp ->
                wp.factionId == s.factionId &&
                    (wp.x - s.x) * (wp.x - s.x) + (wp.y - s.y) * (wp.y - s.y) < 3136f
            }
            val leadBesieger = attackingLords.maxByOrNull { it.totalHealthy }
            val netAttackTroops = attackingLords.sumOf { it.totalHealthy } - (defendingLords.sumOf { it.totalHealthy } / 2)

            if (leadBesieger != null && netAttackTroops >= 24) {
                val progressStep = (0.28f + attackingLords.size * 0.14f + (attackingLords.sumOf { it.totalHealthy } / 240f)).coerceIn(0.32f, 0.72f)
                val progress = s.siegeProgress + progressStep
                if (progress >= 1.0f && leadBesieger.factionId != null) {
                    val attackerFac = factionIdxById[leadBesieger.factionId]?.let { nextFactions[it] }
                    val cleanCaptorName = leadBesieger.name.removeSuffix("'s Host").trim()
                    val rulerNoble = state.nobles.firstOrNull { it.alive && it.isRuler && it.factionId == leadBesieger.factionId }
                    val rulerFiefs = nextSettlements.count { it.type != SettlementType.VILLAGE && it.factionId == leadBesieger.factionId && it.ownerName.equals(attackerFac?.rulerName, ignoreCase = true) }
                    val facNobles = state.nobles.filter { it.alive && it.factionId == leadBesieger.factionId }
                    // Performance-based AI Fief Distribution: top captor/merit lord vs Crown Demesne retention
                    val bestVassal = facNobles
                        .filter { !it.isRuler }
                        .maxByOrNull { n ->
                            val existing = nextSettlements.count { it.type != SettlementType.VILLAGE && it.ownerName.equals(n.name, ignoreCase = true) }
                            val captorBonus = if (n.partyId == leadBesieger.id || n.name.equals(cleanCaptorName, ignoreCase = true)) 35 else 0
                            captorBonus + n.loyaltyToRuler / 2 + n.prowess * 6 + ((2 - existing).coerceAtLeast(0) * 18) - existing * 10
                        }
                    val keepInCrown = (rulerNoble?.cruelTrait ?: 0) > 0 && rulerFiefs < 2 || bestVassal == null
                    val newOwner = if (keepInCrown) (attackerFac?.rulerName ?: cleanCaptorName) else bestVassal.name
                    newlyCapturedOwners[s.id] = leadBesieger.factionId to newOwner
                    conquestPairs.add(leadBesieger.factionId to s.factionId)
                    logs.add(
                        0,
                        CampaignLogEntry(
                            day,
                            if (keepInCrown) {
                                "${attackerFac?.name ?: "An army"} conquered ${s.name}; retained in ${newOwner}'s Crown Demesne!"
                            } else {
                                "${attackerFac?.name ?: "An army"} conquered ${s.name} and awarded it to $newOwner for siege performance!"
                            },
                            LogCategory.WAR
                        )
                    )
                    val captured = s.copy(
                        factionId = leadBesieger.factionId,
                        ownerName = newOwner,
                        ownedByPlayer = false,
                        isUnderSiege = false,
                        besiegerFactionId = null,
                        siegeProgress = 0f,
                        loyalty = (s.loyalty - 10).coerceAtLeast(25),
                        garrison = WorldCatalog.buildCultureGarrrison(attackerFac?.culture ?: s.culture, 42)
                    )
                    if (leadBesieger.factionId == state.clan.allegianceFactionId &&
                        state.clan.allegianceType != AllegianceType.INDEPENDENT &&
                        state.clan.allegianceType != AllegianceType.MERCENARY
                    ) {
                        capturedSettlementsForPlayerFac.add(captured)
                    }
                    captured
                } else {
                    val nextGarrison = applyQuickSkirmishCasualties(s.garrison, 3 + attackingLords.size * 2)
                    s.copy(
                        isUnderSiege = true,
                        besiegerFactionId = leadBesieger.factionId,
                        siegeProgress = progress,
                        garrison = nextGarrison
                    )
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

        // Apply Warscore & Exhaustion from conquered fiefs
        var updatedTreatiesForConquest = state.treaties
        conquestPairs.forEach { (attFacId, defFacId) ->
            val dIdx = nextFactions.indexOfFirst { it.id == defFacId }
            if (dIdx >= 0) {
                nextFactions[dIdx] = nextFactions[dIdx].copy(
                    warExhaustion = (nextFactions[dIdx].warExhaustion + 10).coerceAtMost(100)
                )
            }
            updatedTreatiesForConquest = updatedTreatiesForConquest.map { t ->
                if (t.involves(attFacId, defFacId) && t.stance == DiplomaticStance.WAR) {
                    val delta = if (t.factionA == attFacId) 14 else -14
                    t.copy(warScoreAtoB = (t.warScoreAtoB + delta).coerceIn(-100, 100))
                } else t
            }
        }

        // Non-Magical AI Army Recovery, Wages, Daily XP Drills & Physical Recruitment from Settlement Pools!
        val dailyTaxState = state.copy(settlements = nextSettlements, factions = nextFactions)
        val noblesByPartyId = state.nobles.filter { it.alive && it.partyId != null }.associateBy { it.partyId!! }
        val expandedParties = state.worldParties.map { party ->
            if (party.defeatedUntilDay > day) return@map party

            // Gradual daily wounded healing for ALL world parties (no instant post-battle healing)
            val partyHealRate = when {
                party.type == WorldPartyType.BANDIT -> 1
                party.restingSettlementId != null -> 4
                else -> 2
            }
            var curTroops = healTroopStacks(party.troops, partyHealRate)

            if (party.type != WorldPartyType.LORD && party.type != WorldPartyType.COMMANDER) {
                return@map party.copy(troops = curTroops)
            }

            val matchingNoble = if (party.type == WorldPartyType.LORD) noblesByPartyId[party.id] else null
            val lordFiefs = if (matchingNoble != null) {
                nextSettlements.filter {
                    it.factionId == party.factionId &&
                        it.type != SettlementType.VILLAGE &&
                        it.ownerName.equals(matchingNoble.name, ignoreCase = true)
                }
            } else emptyList()
            val desiredCap = when {
                party.type == WorldPartyType.COMMANDER -> 54
                matchingNoble?.isRuler == true -> (68 + lordFiefs.size * 5).coerceAtMost(98)
                else -> (40 + lordFiefs.size * 7).coerceAtMost(80)
            }

            // Daily Fief Net Income & Daily Troop Wages for AI Lords/Commanders
            val lordFiefIncome = lordFiefs.sumOf { fief ->
                EconomyEngine.calculateSettlementTaxBreakdown(dailyTaxState, fief).netDailyIncome.coerceAtLeast(0)
            } / 2
            val dailyTroopWage = curTroops.sumOf { st ->
                (WorldCatalog.troops[st.troopId]?.wage ?: 2) * (st.healthyCount + st.woundedCount / 2)
            }
            var curGold = (party.gold + lordFiefIncome - dailyTroopWage).coerceAtLeast(0)

            // Draw emergency stipend from Kingdom Treasury (Lords) or Clan Treasury (Player Commanders) when low on gold
            if (curTroops.sumOf { it.healthyCount } < desiredCap || (curGold == 0 && dailyTroopWage > lordFiefIncome)) {
                if (party.type == WorldPartyType.COMMANDER && curGold < 360 && nextClanTreasury >= 450) {
                    val draw = minOf(500, nextClanTreasury)
                    nextClanTreasury -= draw
                    curGold += draw
                } else if (party.type == WorldPartyType.LORD && party.factionId != null && curGold < 420) {
                    val fIdx = factionIdxById[party.factionId]
                    if (fIdx != null && nextFactions[fIdx].treasury >= 1400) {
                        val draw = minOf(650, nextFactions[fIdx].treasury - 800)
                        if (draw > 0) {
                            curGold += draw
                            nextFactions[fIdx] = nextFactions[fIdx].copy(
                                treasury = nextFactions[fIdx].treasury - draw,
                                lastTreasuryNote = "${party.name} drew ${draw}g from royal coffers to fund recruitment."
                            )
                        }
                    }
                }
            }

            // Unpaid Desertion: bankrupt AI lords who cannot cover troop wages gradually shed soldiers
            var healthyBeforeRecruit = curTroops.sumOf { it.healthyCount }
            if (party.type == WorldPartyType.LORD && curGold == 0 && dailyTroopWage > lordFiefIncome && healthyBeforeRecruit > 4) {
                val desertCount = minOf(2, healthyBeforeRecruit - 3)
                if (desertCount > 0) {
                    curTroops = applyQuickSkirmishCasualties(curTroops, desertCount, woundRatio = 0f)
                    healthyBeforeRecruit = curTroops.sumOf { it.healthyCount }
                }
            }

            // Physical Settlement Recruitment: AI ONLY recruits when at/near a friendly non-raided settlement with available recruitPool!
            var didExpand = false
            if (healthyBeforeRecruit < desiredCap && curGold >= 60) {
                val nearbyFriendlyIdx = nextSettlements.indexOfFirst { s ->
                    val sameRealm = party.factionId != null && s.factionId == party.factionId
                    val commanderFriendly = party.type == WorldPartyType.COMMANDER &&
                        (s.ownedByPlayer || s.factionId == state.clan.allegianceFactionId || s.factionId == party.factionId)
                    (sameRealm || commanderFriendly) &&
                        !s.isUnderSiege &&
                        s.raidedUntilDay <= day &&
                        s.recruitPool.values.sum() > 0 &&
                        (party.restingSettlementId == s.id || hypot(party.x - s.x, party.y - s.y) < 58f)
                }
                if (nearbyFriendlyIdx >= 0) {
                    val hostSettlement = nextSettlements[nearbyFriendlyIdx]
                    val updatedPool = hostSettlement.recruitPool.toMutableMap()
                    val troopMap = curTroops.associateBy { it.troopId }.toMutableMap()
                    var remainingNeed = (desiredCap - healthyBeforeRecruit).coerceIn(0, 6)
                    for ((tid, avail) in hostSettlement.recruitPool) {
                        if (remainingNeed <= 0 || avail <= 0) break
                        val tCost = WorldCatalog.troops[tid]?.recruitCost ?: 20
                        val take = minOf(avail, remainingNeed, curGold / tCost.coerceAtLeast(1))
                        if (take > 0) {
                            curGold -= take * tCost
                            remainingNeed -= take
                            val leftInPool = avail - take
                            if (leftInPool <= 0) updatedPool.remove(tid) else updatedPool[tid] = leftInPool
                            val ex = troopMap[tid]
                            troopMap[tid] = if (ex != null) ex.copy(healthyCount = ex.healthyCount + take) else PartyTroopStack(tid, take)
                            didExpand = true
                        }
                    }
                    // Also allow Lords resting inside a well-garrisoned friendly Town/Castle (>55 defenders) to draw up to 3 surplus garrison troops
                    if (party.type == WorldPartyType.LORD &&
                        party.restingSettlementId == hostSettlement.id &&
                        hostSettlement.type != SettlementType.VILLAGE &&
                        hostSettlement.garrison.sumOf { it.healthyCount } > 55 &&
                        remainingNeed > 0
                    ) {
                        var drawn = 0
                        val nextGar = hostSettlement.garrison.mapNotNull { gst ->
                            if (drawn < minOf(3, remainingNeed) && gst.healthyCount > 4) {
                                val take = minOf(minOf(3, remainingNeed) - drawn, gst.healthyCount - 2)
                                drawn += take
                                remainingNeed -= take
                                val ex = troopMap[gst.troopId]
                                troopMap[gst.troopId] = if (ex != null) ex.copy(healthyCount = ex.healthyCount + take) else PartyTroopStack(gst.troopId, take)
                                didExpand = true
                                val leftG = gst.healthyCount - take
                                if (leftG + gst.woundedCount <= 0) null else gst.copy(healthyCount = leftG)
                            } else gst
                        }
                        if (drawn > 0) {
                            nextSettlements[nearbyFriendlyIdx] = hostSettlement.copy(recruitPool = updatedPool, garrison = nextGar)
                        } else if (didExpand) {
                            nextSettlements[nearbyFriendlyIdx] = hostSettlement.copy(recruitPool = updatedPool)
                        }
                    } else if (didExpand) {
                        nextSettlements[nearbyFriendlyIdx] = hostSettlement.copy(recruitPool = updatedPool)
                    }
                    curTroops = troopMap.values.toList()
                }
            }

            // Daily Bannerlord Camp/Keep Drills + Strict XP-Gated Cultural Troop Tree Progression
            val partyHealthyNow = curTroops.sumOf { it.healthyCount }
            if (partyHealthyNow > 0) {
                val drillPerSoldier = (if (party.restingSettlementId != null) 18 else 9) + (matchingNoble?.prowess ?: 3)
                curTroops = grantTroopXpProportionally(curTroops, partyHealthyNow * drillPerSoldier)
                val facCulture = party.factionId?.let { fid -> factionIdxById[fid]?.let { nextFactions[it].culture } }
                    ?: party.homeCulture
                    ?: CultureId.EMPIRE
                val (promotedTroops, goldAfterProm, didProm) = promoteAiTroopsWithXp(
                    troops = curTroops,
                    gold = curGold,
                    culture = facCulture,
                    maxPromotionsPerDay = 4
                )
                if (didProm) {
                    curTroops = promotedTroops
                    curGold = goldAfterProm
                    didExpand = true
                }
            }

            party.copy(
                gold = curGold,
                troops = curTroops,
                lastArmyExpansionDay = if (didExpand) day else party.lastArmyExpansionDay
            )
        }

        // Daily Tavern Wanderer Arrival Rotation (every 2 days an unhired companion travels to a Town Tavern)
        if (day % 2 == 0) {
            val towns = nextSettlements.filter { it.type == SettlementType.TOWN && !it.isUnderSiege }
            val unhiredIds = WorldCatalog.allCommanders(state)
                .filter { it.id !in state.clan.companionIds && it.id !in state.dispatchedCommanders.keys && it.id != state.story.brotherCompanionId }
                .map { it.id }
            if (towns.isNotEmpty() && unhiredIds.isNotEmpty()) {
                val pickCompId = unhiredIds[(day / 2) % unhiredIds.size]
                val destTown = towns[(day + pickCompId.hashCode().let { kotlin.math.abs(it) }) % towns.size]
                nextSettlements = nextSettlements.map { s ->
                    if (s.type != SettlementType.TOWN) s
                    else if (s.id == destTown.id) {
                        s.copy(tavernCompanionIds = (s.tavernCompanionIds + pickCompId).distinct().take(5))
                    } else {
                        s.copy(tavernCompanionIds = s.tavernCompanionIds - pickCompId)
                    }
                }.toMutableList()
                val comp = WorldCatalog.findCommander(state, pickCompId)
                if (comp != null && day % 4 == 0) {
                    logs.add(0, CampaignLogEntry(day, "Tavern Word: ${comp.name} ${comp.epithet} arrived at ${destTown.name}'s Tavern.", LogCategory.CLAN))
                }
            }
        }

        // Sync realistic whereabouts (Great Hall resting vs Last Seen near settlement on march) for every living Noble
        val syncedNobles = state.nobles.map { n ->
            if (!n.alive) n
            else {
                val wp = expandedParties.firstOrNull { it.id == n.partyId && it.defeatedUntilDay <= day && it.totalHealthy > 0 }
                if (wp == null) {
                    val restLoc = n.restingSettlementId ?: n.homeSettlementId
                    n.copy(
                        currentLocationId = restLoc,
                        lastSeenSettlementId = restLoc,
                        lastSeenDay = day
                    )
                } else if (wp.restingSettlementId != null && wp.restingUntilDay > day) {
                    n.copy(
                        currentLocationId = wp.restingSettlementId,
                        restingSettlementId = wp.restingSettlementId,
                        restingUntilDay = wp.restingUntilDay,
                        lastSeenSettlementId = wp.restingSettlementId,
                        lastSeenDay = day,
                        treasuryGold = wp.gold
                    )
                } else {
                    val nearest = nextSettlements.minByOrNull { s ->
                        val dx = s.x - wp.x
                        val dy = s.y - wp.y
                        dx * dx + dy * dy
                    }
                    val seenNear = if (nearest != null) {
                        val dx = nearest.x - wp.x
                        val dy = nearest.y - wp.y
                        if (dx * dx + dy * dy <= 78400f) nearest.id else n.lastSeenSettlementId
                    } else n.lastSeenSettlementId
                    n.copy(
                        currentLocationId = null,
                        restingSettlementId = null,
                        restingUntilDay = 0,
                        lastSeenSettlementId = seenNear ?: n.homeSettlementId,
                        lastSeenDay = if (seenNear != null) day else n.lastSeenDay,
                        treasuryGold = wp.gold
                    )
                }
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
            clan = state.clan.copy(
                influence = state.clan.influence + infBonus,
                clanTreasury = nextClanTreasury
            ),
            nobles = syncedNobles,
            factions = nextFactions,
            treaties = updatedTreatiesForConquest,
            settlements = nextSettlements,
            worldParties = expandedParties,
            activeQuests = activeQuests,
            chronicle = logs.take(40)
        )
        if (updatedPreDiplo.pendingFiefDistribution == null && capturedSettlementsForPlayerFac.isNotEmpty()) {
            val wonFief = capturedSettlementsForPlayerFac.first()
            updatedPreDiplo = updatedPreDiplo.copy(
                pendingFiefDistribution = buildFiefDistributionVote(
                    updatedPreDiplo,
                    wonFief,
                    capturedByPlayer = false,
                    captorLordName = wonFief.ownerName
                )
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
        val afterCaptives = LegacyAndPoliticsEngine.processAiCaptivesTick(afterFamily)
        val afterStamina = SmithingEngine.recoverStamina(
            afterCaptives,
            if (state.waitingInSettlementId != null) 85 else 45
        )
        val afterDiplo = DiplomacyEngine.dailyDiplomacyTick(afterStamina)
        val afterPolitics = LegacyAndPoliticsEngine.tickFactionPolitics(afterDiplo)
        return QuestAndStoryEngine.evaluateStoryProgress(afterPolitics)
    }

    /**
     * AI-vs-AI Lord defeat handler: Faction Leaders & normal Warchiefs follow exact same rules:
     * ~20% escape, ~9% slain in battle (when battleDeathEnabled), otherwise captured by AI victor.
     * Captured or slain Faction Leaders immediately trigger Royal Succession Election!
     */
    fun resolveAiLordDefeat(
        state: CampaignState,
        defeatedParty: WorldParty,
        victorParty: WorldParty,
        forcedOutcome: String? = null // null = RNG; "ESCAPED", "SLAIN", "CAPTURED" for testing
    ): CampaignState {
        val cleanDefeated = defeatedParty.name.removeSuffix("'s Host").trim()
        val defeatedNoble = state.nobles.firstOrNull {
            it.alive && (it.partyId == defeatedParty.id || it.name.equals(cleanDefeated, ignoreCase = true))
        } ?: return state

        val cleanVictor = victorParty.name.removeSuffix("'s Host").trim()
        val victorNoble = state.nobles.firstOrNull {
            it.alive && (it.partyId == victorParty.id || it.name.equals(cleanVictor, ignoreCase = true))
        }

        val outcome = forcedOutcome ?: run {
            val r = Random.nextFloat()
            when {
                r < 0.20f -> "ESCAPED"
                state.battleDeathEnabled && r < 0.29f -> "SLAIN"
                else -> "CAPTURED"
            }
        }

        // Defeated AI party loses its scattered host, 40% of its war-chest, and goes on recovery cooldown
        val strippedParties = state.worldParties.map { p ->
            if (p.id == defeatedParty.id) {
                p.copy(
                    troops = emptyList(),
                    gold = (p.gold * 0.60f).roundToInt(),
                    defeatedUntilDay = state.day + 8,
                    clashingWithName = null,
                    clashAnimTicks = 0
                )
            } else p
        }
        val baseWithStripped = state.copy(worldParties = strippedParties)

        return when (outcome) {
            "ESCAPED" -> {
                val log = CampaignLogEntry(
                    baseWithStripped.day,
                    "${defeatedNoble.title} ${defeatedNoble.name} escaped after defeat by ${victorParty.name}.",
                    LogCategory.WAR
                )
                baseWithStripped.copy(chronicle = (listOf(log) + baseWithStripped.chronicle).take(40))
            }
            "SLAIN" -> {
                LegacyAndPoliticsEngine.resolveNobleDeathOrExecution(
                    state = baseWithStripped,
                    victimNobleId = defeatedNoble.id,
                    reasonSummary = "Fell in Battle vs ${victorParty.name}",
                    killerName = victorNoble?.name ?: victorParty.name,
                    killerNobleId = victorNoble?.id,
                    killerFactionId = victorParty.factionId,
                    isExecution = false
                )
            }
            else -> {
                val alreadyHeld = baseWithStripped.aiHeldPrisoners.any { it.prisonerNobleId == defeatedNoble.id }
                if (alreadyHeld) return baseWithStripped
                val capRecord = AiHeldPrisoner(
                    id = "aicap_${defeatedNoble.id}_${baseWithStripped.day}",
                    prisonerNobleId = defeatedNoble.id,
                    prisonerName = defeatedNoble.name,
                    prisonerFactionId = defeatedNoble.factionId,
                    captorNobleId = victorNoble?.id,
                    captorName = victorNoble?.let { "${it.title} ${it.name}" } ?: victorParty.name,
                    captorFactionId = victorParty.factionId,
                    capturedDay = baseWithStripped.day,
                    wasRuler = defeatedNoble.isRuler
                )
                val log = CampaignLogEntry(
                    baseWithStripped.day,
                    "${victorParty.name} defeated and captured ${defeatedNoble.title} ${defeatedNoble.name}!",
                    LogCategory.WAR
                )
                var next = baseWithStripped.copy(
                    aiHeldPrisoners = baseWithStripped.aiHeldPrisoners + capRecord,
                    chronicle = (listOf(log) + baseWithStripped.chronicle).take(40)
                )
                if (defeatedNoble.isRuler) {
                    next = LegacyAndPoliticsEngine.triggerRulerSuccessionElection(
                        next,
                        defeatedNoble.factionId,
                        defeatedNoble.name,
                        "Captured by ${victorParty.name}"
                    )
                }
                next
            }
        }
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
            enemyCommanderSlainInBattle = won && state.battleDeathEnabled && briefing.battleType != BattleType.TOURNAMENT && Random.nextFloat() < 0.09f,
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

        // Prisoners up to cap (on defeat, all carried prisoners escape or are freed!)
        val pCap = maxPrisonerLimit(state)
        var currentPrisoners = totalPrisonerSize(state.playerPrisoners)
        val nextPrisoners = if (!result.victory && result.battleType != BattleType.TOURNAMENT) {
            mutableMapOf()
        } else {
            state.playerPrisoners.associateBy { it.troopId }.toMutableMap()
        }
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

        // Loot goods or Defeat Plunder (lose ~30% Denars, ~35% carried goods, prisoners & Renown)
        val nextGoods = state.inventoryGoods.toMutableMap()
        var plunderedGold = 0
        var plunderedGoodsCount = 0
        val freedPrisonersCount = if (!result.victory && result.battleType != BattleType.TOURNAMENT) totalPrisonerSize(state.playerPrisoners) else 0
        if (result.victory) {
            result.lootGoods.forEach { (k, v) ->
                nextGoods[k] = (nextGoods[k] ?: 0) + v
            }
        } else if (result.battleType != BattleType.TOURNAMENT) {
            plunderedGold = if (state.playerGold > 0) {
                (state.playerGold * 0.30f).roundToInt().coerceAtLeast(minOf(state.playerGold, 60))
            } else 0
            state.inventoryGoods.forEach { (k, qty) ->
                val drop = (qty * 0.35f).roundToInt().coerceAtLeast(1).coerceAtMost(qty)
                plunderedGoodsCount += drop
                val left = qty - drop
                if (left <= 0) nextGoods.remove(k) else nextGoods[k] = left
            }
        }

        // Hero Fame & Fatal Battle Blow Check (no free instant heal on defeat!)
        val myFac = state.factions.firstOrNull { it.id == state.clan.allegianceFactionId }
        val fameBonusMult = if (myFac != null && KingdomPolicy.SACRED_MAJESTY in myFac.activePolicies) 1.2f else 1f
        val fameEarned = (result.renownGained * fameBonusMult).roundToInt()
        val fatalDeath = result.heroFatalBlow && state.battleDeathEnabled && result.battleType != BattleType.TOURNAMENT

        val nextHero = state.hero.copy(
            fame = state.hero.fame + fameEarned,
            alive = if (fatalDeath) false else state.hero.alive,
            deathReason = if (fatalDeath) "Slain in combat against ${result.enemyName}." else state.hero.deathReason,
            currentHp = when {
                fatalDeath -> 0
                result.victory -> state.hero.currentHp.coerceAtLeast(18)
                else -> (state.hero.maxHp * 0.22f).roundToInt().coerceAtLeast(12)
            }
        )

        // Clan Renown, Tier, Influence & Vassal Merit
        val renownLostOnDefeat = if (!result.victory && result.battleType != BattleType.TOURNAMENT) {
            (4 + state.clan.tier * 2).coerceAtMost(state.clan.renown)
        } else 0
        val nextRenown = (state.clan.renown + result.renownGained - renownLostOnDefeat).coerceAtLeast(0)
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
        var slainLordNobleInfo: Pair<String, String>? = null
        if (result.victory && defeatedParty != null && defeatedParty.type == WorldPartyType.LORD) {
            val cleanWarchiefName = defeatedParty.name.removeSuffix("'s Host").trim()
            val matchedNoble = state.nobles.firstOrNull {
                it.alive && (it.partyId == defeatedParty.id || it.name.equals(cleanWarchiefName, ignoreCase = true))
            }
            if (result.enemyCommanderEscaped) {
                logs.add(0, CampaignLogEntry(state.day, "$cleanWarchiefName reached the Escape Zone and evaded capture!", LogCategory.WAR))
            } else if (result.enemyCommanderSlainInBattle && state.battleDeathEnabled && matchedNoble != null) {
                slainLordNobleInfo = matchedNoble.id to "Slain in Battle vs ${state.hero.name}"
            } else {
                val enemyFac = state.factions.firstOrNull { it.id == defeatedParty.factionId }
                val matchedRuler = matchedNoble?.takeIf { it.isRuler }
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

        // If the Player fought alongside their Faction Leader and LOST, the allied Faction Leader can be slain or captured -> triggering succession election!
        if (!result.victory && result.battleType != BattleType.TOURNAMENT && result.participatingRulerIds.isNotEmpty() && myFac != null) {
            val alliedRuler = state.nobles.firstOrNull {
                it.id in result.participatingRulerIds && it.alive && it.isRuler && it.factionId == myFac.id
            }
            if (alliedRuler != null) {
                val roll = Random.nextFloat()
                if (state.battleDeathEnabled && roll < 0.14f) {
                    slainLordNobleInfo = alliedRuler.id to "Fell in Battle vs ${result.enemyName}"
                } else if (roll < 0.65f) {
                    capturedRulerInfo = Triple(alliedRuler.factionId, alliedRuler.name, "Captured in Battle")
                    logs.add(0, CampaignLogEntry(state.day, "${alliedRuler.name} fell into enemy hands during the defeat!", LogCategory.WAR))
                }
            }
        }

        var nextSettlements = state.settlements
        var fiefVoteToCreate: FiefDistributionVote? = state.pendingFiefDistribution
        if (result.victory && result.settlementId != null && result.battleType == BattleType.SIEGE_ASSAULT) {
            val playerFac = state.clan.allegianceFactionId ?: "player_kingdom"
            val isVassalOfKing = state.clan.allegianceType == AllegianceType.VASSAL && myFac != null
            val defaultOwnerName = if (state.clan.allegianceType == AllegianceType.VASSAL && myFac != null) myFac.rulerName else state.hero.name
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
            val hasPlayerVassals = state.nobles.any { it.alive && !it.isRuler && it.factionId == playerFac }
            if (isVassalOfKing || (state.clan.allegianceType == AllegianceType.RULER && hasPlayerVassals)) {
                val capSettlement = nextSettlements.firstOrNull { it.id == result.settlementId }
                if (capSettlement != null && fiefVoteToCreate == null) {
                    fiefVoteToCreate = buildFiefDistributionVote(
                        state.copy(settlements = nextSettlements, clan = nextClan),
                        capSettlement,
                        capturedByPlayer = true,
                        captorLordName = state.hero.name
                    )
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

        // Player Capture & Family/Kingdom Rescue Banner upon defeat in non-tournament battle (if still alive)
        val newCaptivity = if (!result.victory && result.battleType != BattleType.TOURNAMENT && !fatalDeath) {
            val roguery = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.ROGUERY)
            val baseDemand = 380 + state.hero.level * 65 + state.clan.tier * 130 - roguery * 2
            val fairDemand = baseDemand.coerceIn(250, 4200)

            val rescueSources = mutableListOf<String>()
            val brotherAlive = state.clan.companionIds.contains(state.story.brotherCompanionId) ||
                state.clan.siblings.any { it.id == "sib_brother" }
            if (brotherAlive) rescueSources.add("${state.story.brotherName} (Brother)")
            state.clan.spouse?.let { rescueSources.add("${it.name} (Spouse)") }
            val adultHeirs = state.clan.children.count { it.age >= 16 }
            if (adultHeirs > 0) rescueSources.add("$adultHeirs Adult Heir(s)")
            if (state.dispatchedCommanders.isNotEmpty()) rescueSources.add("${state.dispatchedCommanders.size} Commander(s)")
            if (state.clan.allegianceFactionId != null && myFac != null) {
                val allyCount = state.nobles.count { it.alive && it.factionId == myFac.id }
                if (allyCount > 0) rescueSources.add("${myFac.name} Warchiefs")
            }

            val rescueActive = rescueSources.isNotEmpty()
            val labelText = if (rescueActive) {
                rescueSources.joinToString(", ")
            } else {
                "Loyal Retainers & Caravan Stragglers"
            }
            val noteText = if (rescueActive) {
                "Riders carry word of your chains! $labelText raised a rescue banner to hunt ${result.enemyName}."
            } else {
                "You are marched in chains by ${result.enemyName}. Attempt a break-out, await stragglers, or bribe the sentries."
            }
            if (rescueActive) {
                logs.add(0, CampaignLogEntry(state.day, "RESCUE BANNER: $labelText rode out to free ${state.hero.name} from ${result.enemyName}!", LogCategory.WAR))
            }
            PlayerCaptivityState(
                captorName = result.enemyName,
                captorFactionId = result.enemyFactionId,
                captorPartyId = result.enemyPartyId,
                ransomDemandGold = fairDemand,
                capturedDay = state.day,
                daysInCaptivity = 0,
                escapeAttempts = 0,
                rescueProgress = if (rescueActive) 15 else 5,
                rescueBannerActive = rescueActive,
                rescueSourceLabel = labelText,
                statusNote = noteText
            )
        } else state.pendingCaptivity

        // Update Active Quests & Conspiracy Counter
        val defeatedSisterCaptors = result.victory &&
            (result.enemyPartyId == "party_sister_captors" || result.enemyName.contains("Radagos", ignoreCase = true))
        val defeatedConspiracy = result.victory &&
            (result.enemyName.contains("Conspiracy", ignoreCase = true) || result.enemyPartyId?.startsWith("party_conspiracy_") == true)
        val nextConspiracyDefeated = state.story.conspiracyRaidsDefeated + if (defeatedConspiracy) 1 else 0
        if (defeatedSisterCaptors) {
            logs.add(0, CampaignLogEntry(state.day, "VICTORY AT RADAGOS'S CAMP! Claim the quest reward to reunite with ${state.story.sisterName}!", LogCategory.CLAN))
        }

        val nextQuests = state.activeQuests.map { q ->
            when {
                defeatedSisterCaptors && (q.id == "q_story_sister_hostage" || q.targetFactionOrGoodId == "STORY_SISTER") ->
                    q.copy(progress = q.targetCount)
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

        if (!result.victory && result.battleType != BattleType.TOURNAMENT) {
            val penaltyParts = buildList {
                if (plunderedGold > 0) add("-${plunderedGold}g plundered")
                if (plunderedGoodsCount > 0) add("-$plunderedGoodsCount cargo lost")
                if (freedPrisonersCount > 0) add("$freedPrisonersCount captives escaped")
                if (renownLostOnDefeat > 0) add("-$renownLostOnDefeat Renown")
            }
            if (penaltyParts.isNotEmpty()) {
                logs.add(0, CampaignLogEntry(state.day, "Defeat Cost (${result.enemyName}): ${penaltyParts.joinToString(", ")}.", LogCategory.BATTLE))
            }
        }

        var postResult = state.copy(
            playerGold = (state.playerGold + result.lootGold - plunderedGold).coerceAtLeast(0),
            playerMorale = (state.playerMorale + if (result.victory) 8 else -22).coerceIn(10, 100),
            playerTroops = nextTroops,
            playerPrisoners = nextPrisoners.values.toList(),
            capturedLords = nextCapturedLords,
            inventoryGoods = nextGoods,
            hero = nextHero,
            clan = nextClan,
            story = state.story.copy(conspiracyRaidsDefeated = nextConspiracyDefeated),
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

        // Trigger Battle Death (and Succession Election if Ruler!) or Capture Election
        if (slainLordNobleInfo != null) {
            postResult = LegacyAndPoliticsEngine.resolveNobleDeathOrExecution(
                state = postResult,
                victimNobleId = slainLordNobleInfo.first,
                reasonSummary = slainLordNobleInfo.second,
                killerName = if (result.victory) state.hero.name else result.enemyName,
                killerFactionId = if (result.victory) state.clan.allegianceFactionId else result.enemyFactionId,
                isExecution = false
            )
        } else if (capturedRulerInfo != null) {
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
            hero = state.hero.copy(currentHp = maxOf(18, state.hero.currentHp)),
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
            hero = state.hero.copy(currentHp = maxOf(26, state.hero.currentHp)),
            chronicle = (listOf(log) + state.chronicle).take(40)
        ) to "Slipped past ${cap.captorName}'s sentries after $daysHeld days in captivity!"
    }

    /**
     * Endure 2 days in chains while Family (Elder Brother/Spouse/Heirs), Dispatched Commanders,
     * and Allied Kingdom Warchiefs march under a Rescue Banner to ambush the captor camp!
     */
    fun awaitCaptiveRescue(state: CampaignState): Pair<CampaignState, String> {
        val cap = state.pendingCaptivity ?: return state to "You are not held captive."
        var working = state
        repeat(2) {
            working = processDailyTick(working.copy(day = working.day + 1))
        }

        val myFac = working.factions.firstOrNull { it.id == working.clan.allegianceFactionId }
        val brotherAlive = working.clan.companionIds.contains(working.story.brotherCompanionId) ||
            working.clan.siblings.any { it.id == "sib_brother" }
        var gain = 14
        if (brotherAlive) gain += 26
        if (working.clan.spouse != null) gain += 18
        gain += working.clan.children.count { it.age >= 16 } * 12
        gain += working.dispatchedCommanders.size * 15
        if (myFac != null && working.nobles.any { it.alive && it.factionId == myFac.id }) gain += 24

        val nextProgress = (cap.rescueProgress + gain).coerceAtMost(100)
        if (nextProgress >= 100) {
            val safeSettlement = working.settlements
                .filter { it.factionId == working.clan.allegianceFactionId || it.type == SettlementType.TOWN }
                .minByOrNull { hypot(it.x - working.playerX, it.y - working.playerY) }
            val (rx, ry) = if (safeSettlement != null) {
                CalradiaNavGraph.clampToNearestLand(safeSettlement.x + 26f, safeSettlement.y + 18f)
            } else {
                CalradiaNavGraph.clampToNearestLand(working.playerX, working.playerY)
            }
            val bannerName = cap.rescueSourceLabel.orEmpty().ifBlank { "Family & Allied Retainers" }
            val log = CampaignLogEntry(
                working.day,
                "RESCUE BANNER TRIUMPH! $bannerName ambushed ${cap.captorName} and freed ${working.hero.name}!",
                LogCategory.WAR
            )
            val bonusRecruit = PartyTroopStack(WorldCatalog.starterRecruitFor(working.hero.culture), 6)
            return working.copy(
                playerX = rx,
                playerY = ry,
                targetX = rx,
                targetY = ry,
                targetWaypoints = emptyList(),
                pendingCaptivity = null,
                playerTroops = working.playerTroops + bonusRecruit,
                hero = working.hero.copy(
                    currentHp = maxOf(35, working.hero.currentHp),
                    fame = working.hero.fame + 18
                ),
                clan = working.clan.copy(renown = working.clan.renown + 12),
                chronicle = (listOf(log) + working.chronicle).take(40)
            ) to "$bannerName shattered ${cap.captorName}'s camp and rescued you (+18 Fame, +6 loyal recruits)!"
        }

        val updatedCap = cap.copy(
            daysInCaptivity = cap.daysInCaptivity + 2,
            rescueProgress = nextProgress,
            rescueBannerActive = true,
            statusNote = "${cap.rescueSourceLabel} closed distance (+${gain}%). Rescue readiness at ${nextProgress}%."
        )
        return working.copy(pendingCaptivity = updatedCap) to
            "Your rescue column draws closer (+2 days, ${nextProgress}% ready)!"
    }

    /**
     * Skill-checked midnight jailbreak attempt using Roguery, Tactics, and Athletics.
     */
    fun attemptCaptiveEscape(state: CampaignState): Pair<CampaignState, String> {
        val cap = state.pendingCaptivity ?: return state to "You are not held captive."
        val roguery = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.ROGUERY)
        val tactics = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.TACTICS)
        val athletics = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.ATHLETICS)
        val chance = (34 + roguery / 3 + tactics / 5 + athletics / 5 - cap.escapeAttempts * 8).coerceIn(15, 88)

        if (Random.nextInt(100) < chance) {
            val safeSettlement = state.settlements
                .filter { it.factionId == state.clan.allegianceFactionId || it.type == SettlementType.VILLAGE }
                .minByOrNull { hypot(it.x - state.playerX, it.y - state.playerY) }
            val (rx, ry) = if (safeSettlement != null) {
                CalradiaNavGraph.clampToNearestLand(safeSettlement.x + 22f, safeSettlement.y + 18f)
            } else {
                CalradiaNavGraph.clampToNearestLand(state.playerX, state.playerY)
            }
            val log = CampaignLogEntry(
                state.day,
                "JAILBREAK: ${state.hero.name} picked their chains and vanished from ${cap.captorName}'s camp!",
                LogCategory.CLAN
            )
            var escaped = state.copy(
                playerX = rx,
                playerY = ry,
                targetX = rx,
                targetY = ry,
                targetWaypoints = emptyList(),
                pendingCaptivity = null,
                hero = state.hero.copy(currentHp = maxOf(22, state.hero.currentHp), fame = state.hero.fame + 6),
                chronicle = (listOf(log) + state.chronicle).take(40)
            )
            escaped = BannerlordProgressionEngine.grantSkillXp(escaped, BannerSkill.ROGUERY, 30)
            escaped = BannerlordProgressionEngine.grantSkillXp(escaped, BannerSkill.TACTICS, 15)
            return escaped to "Escape succeeded ($chance% odds)! You slipped past ${cap.captorName}'s watchfires."
        }

        val afterDay = processDailyTick(state.copy(day = state.day + 1))
        val boostedRescue = (cap.rescueProgress + 18).coerceAtMost(99)
        val nextCap = cap.copy(
            daysInCaptivity = cap.daysInCaptivity + 1,
            escapeAttempts = cap.escapeAttempts + 1,
            rescueProgress = boostedRescue,
            statusNote = "Escape foiled ($chance% odds), yet your guards scattered clues (+18% Rescue Banner)."
        )
        return afterDay.copy(pendingCaptivity = nextCap) to
            "Guards caught you slipping the perimeter ($chance% odds). Rescue Banner reaches $boostedRescue%!"
    }

    fun gatherNearbyAlliedReinforcements(
        state: CampaignState,
        extraRadius: Float = 0f
    ): Pair<List<PartyTroopStack>, List<String>> {
        val myFacId = state.clan.allegianceFactionId ?: return emptyList<PartyTroopStack>() to emptyList()
        val myFac = state.factions.firstOrNull { it.id == myFacId }
        val isFollowingOrder = myFac?.strategicOrder == StrategicOrderType.FOLLOW_MARSHAL &&
            (state.clan.allegianceType == AllegianceType.RULER || myFac.chiefOfWarId == "PLAYER")
        val radius = (if (isFollowingOrder) 275f else 145f) + extraRadius

        val alliedFacIds = state.factions.filter { f ->
            f.id == myFacId ||
                f.vassalOfFactionId == myFacId ||
                f.id == myFac?.vassalOfFactionId ||
                DiplomacyEngine.getStance(state, myFacId, f.id) in setOf(DiplomaticStance.ALLIANCE, DiplomaticStance.COALITION)
        }.map { it.id }.toSet()

        val nearbyAllies = state.worldParties.filter { wp ->
            wp.defeatedUntilDay <= state.day &&
                wp.totalHealthy > 0 &&
                !wp.isPlayerCaravan &&
                (wp.type == WorldPartyType.COMMANDER || (wp.type == WorldPartyType.LORD && wp.factionId in alliedFacIds)) &&
                hypot(wp.x - state.playerX, wp.y - state.playerY) <= radius
        }
        val combined = mutableMapOf<String, PartyTroopStack>()
        nearbyAllies.forEach { ally ->
            ally.troops.forEach { st ->
                if (st.healthyCount > 0) {
                    val prev = combined[st.troopId]
                    combined[st.troopId] = if (prev != null) prev.copy(healthyCount = prev.healthyCount + st.healthyCount)
                    else st.copy(woundedCount = 0, xpPool = 0)
                }
            }
        }
        return combined.values.toList() to nearbyAllies.map { it.name.removeSuffix("'s Host").trim() }
    }

    fun buildFiefDistributionVote(
        state: CampaignState,
        settlement: Settlement,
        capturedByPlayer: Boolean = true,
        captorLordName: String? = null
    ): FiefDistributionVote {
        val facId = settlement.factionId
        val fac = state.factions.firstOrNull { it.id == facId }
        val isPlayerRuler = state.clan.allegianceType == AllegianceType.RULER && state.clan.allegianceFactionId == facId
        val playerFiefCount = state.settlements.count { it.ownedByPlayer && it.type != SettlementType.VILLAGE }
        val rulerNoble = state.nobles.firstOrNull { it.alive && it.isRuler && it.factionId == facId }
        val rulerFavor = rulerNoble?.favorWithPlayer ?: 0

        val playerCaptorBonus = if (capturedByPlayer) 38 else 0
        val playerScarcityBonus = ((2 - playerFiefCount).coerceAtLeast(0)) * 18
        val playerPerfScore = playerCaptorBonus + (state.clan.vassalMerit / 2) + playerScarcityBonus - (playerFiefCount * 10)
        val playerVotes = (1 + state.clan.tier + (state.clan.vassalMerit / 30) + (rulerFavor / 15) +
            (if (capturedByPlayer) 3 else 0) + (if (playerFiefCount == 0) 2 else 0)).coerceAtLeast(1)

        val candidates = mutableListOf<FiefCandidate>()
        if (!isPlayerRuler) {
            candidates.add(
                FiefCandidate(
                    candidateId = "PLAYER",
                    name = state.hero.name,
                    clanName = state.clan.clanName,
                    isPlayer = true,
                    existingFiefCount = playerFiefCount,
                    meritScore = state.clan.vassalMerit,
                    baseVotes = playerVotes,
                    wasCaptor = capturedByPlayer,
                    performanceScore = playerPerfScore,
                    performanceNote = buildString {
                        if (capturedByPlayer) append("Led Siege Capture (+38) • ")
                        append("Merit ${state.clan.vassalMerit}")
                        if (playerFiefCount == 0) append(" • Landless Clan (+36)")
                    },
                    isCrownKeep = false
                )
            )
        }

        state.nobles
            .filter { it.alive && it.factionId == facId && !it.isRuler }
            .sortedByDescending { n ->
                val fCount = state.settlements.count { it.type != SettlementType.VILLAGE && it.ownerName.equals(n.name, ignoreCase = true) }
                val captorB = if (!capturedByPlayer && captorLordName != null && n.name.equals(captorLordName, ignoreCase = true)) 35 else 0
                captorB + n.loyaltyToRuler + n.prowess * 6 + ((2 - fCount).coerceAtLeast(0) * 18) - fCount * 12
            }
            .take(2)
            .forEach { warchief ->
                val fCount = state.settlements.count { it.type != SettlementType.VILLAGE && it.ownerName.equals(warchief.name, ignoreCase = true) }
                val wasCap = !capturedByPlayer && captorLordName != null && warchief.name.equals(captorLordName, ignoreCase = true)
                val perf = (if (wasCap) 35 else 0) + (warchief.loyaltyToRuler / 2) + (warchief.prowess * 6) +
                    ((2 - fCount).coerceAtLeast(0) * 18) - (fCount * 10)
                candidates.add(
                    FiefCandidate(
                        candidateId = warchief.id,
                        name = warchief.name,
                        clanName = warchief.clanName,
                        isPlayer = false,
                        existingFiefCount = fCount,
                        meritScore = warchief.loyaltyToRuler + warchief.prowess * 5,
                        baseVotes = (1 + warchief.charisma / 2 + (if (wasCap) 2 else 0) + if (fCount == 0) 2 else 0).coerceAtLeast(1),
                        wasCaptor = wasCap,
                        performanceScore = perf,
                        performanceNote = buildString {
                            if (wasCap) append("Led Siege Assault (+35) • ")
                            append("Loyalty ${warchief.loyaltyToRuler} • Prowess ${warchief.prowess}")
                            if (fCount == 0) append(" • Landless (+36)")
                        },
                        isCrownKeep = false
                    )
                )
            }

        // Sovereign Crown Demesne Retention option (retain directly in Royal Crown hands)
        val rulerDisplay = if (isPlayerRuler) state.hero.name else (fac?.rulerName ?: "Sovereign")
        val crownFiefs = state.settlements.count {
            it.type != SettlementType.VILLAGE &&
                (if (isPlayerRuler) it.ownedByPlayer else it.ownerName.equals(rulerDisplay, ignoreCase = true))
        }
        val crownPerf = (if (capturedByPlayer && isPlayerRuler) 35 else 14) + (fac?.nobleClansCount ?: 3) * 4 - crownFiefs * 8
        candidates.add(
            FiefCandidate(
                candidateId = "CROWN_KEEP",
                name = "$rulerDisplay (Crown Demesne)",
                clanName = "${fac?.name ?: "Royal"} Crown",
                isPlayer = isPlayerRuler,
                existingFiefCount = crownFiefs,
                meritScore = 80,
                baseVotes = (2 + (fac?.nobleClansCount ?: 2) / 2).coerceAtLeast(2),
                wasCaptor = capturedByPlayer && isPlayerRuler,
                performanceScore = crownPerf,
                performanceNote = "Retain directly in Royal Crown hands (Crown taxes & garrison)",
                isCrownKeep = true
            )
        )

        return FiefDistributionVote(
            settlementId = settlement.id,
            settlementName = settlement.name,
            factionId = facId,
            factionName = fac?.name ?: "Kingdom",
            candidates = candidates.sortedByDescending { it.performanceScore },
            playerMeritScore = state.clan.vassalMerit,
            canKeepInCrown = true,
            rulerName = rulerDisplay,
            capturedByName = captorLordName ?: if (capturedByPlayer) state.hero.name else rulerDisplay
        )
    }

    fun resolveFiefDistribution(state: CampaignState, candidateId: String, extraInfluenceSpent: Int): Pair<CampaignState, String> {
        val vote = state.pendingFiefDistribution ?: return state to "No active fief council."
        val spent = extraInfluenceSpent.coerceIn(0, state.clan.influence)
        val isPlayerRuler = state.clan.allegianceType == AllegianceType.RULER && state.clan.allegianceFactionId == vote.factionId

        val winner = if (isPlayerRuler) {
            // A Sovereign Monarch has decisive royal prerogative over fief grants or Crown retention!
            vote.candidates.firstOrNull { it.candidateId == candidateId } ?: vote.candidates.first()
        } else {
            val bonusVotes = spent / 12
            val ranked = vote.candidates.map { c ->
                c to (c.baseVotes + if (c.candidateId == candidateId) bonusVotes + 2 else 0)
            }
            ranked.maxByOrNull { it.second }?.first ?: return state to "No fief council candidates available."
        }

        val cleanOwnerName = if (winner.isCrownKeep) vote.rulerName.ifBlank { winner.name.substringBefore(" (") } else winner.name
        val grantedToPlayer = winner.isPlayer

        val nextSettlements = state.settlements.map { s ->
            when {
                s.id == vote.settlementId -> s.copy(
                    ownerName = cleanOwnerName,
                    ownedByPlayer = grantedToPlayer
                )
                s.type == SettlementType.VILLAGE && s.boundTownId == vote.settlementId -> s.copy(
                    ownerName = cleanOwnerName,
                    ownedByPlayer = grantedToPlayer
                )
                else -> s
            }
        }
        val nextNobles = state.nobles.map { n ->
            if (!winner.isCrownKeep && !winner.isPlayer && n.id == winner.candidateId) {
                n.copy(
                    favorWithPlayer = (n.favorWithPlayer + 14).coerceAtMost(100),
                    loyaltyToRuler = (n.loyaltyToRuler + 12).coerceAtMost(100)
                )
            } else n
        }
        val msg = when {
            winner.isCrownKeep ->
                "CROWN DEMESNE: ${vote.settlementName} retained under direct Royal Crown administration by $cleanOwnerName!"
            winner.isPlayer ->
                "FIEF AWARDED! ${vote.factionName}'s Council granted ${vote.settlementName} to ${state.hero.name}'s clan!"
            else ->
                "FIEF AWARDED! ${vote.settlementName} granted to ${winner.name} (${winner.performanceNote.ifBlank { "Merit & Service" }})."
        }
        val log = CampaignLogEntry(state.day, msg, LogCategory.POLITICS)
        return state.copy(
            settlements = nextSettlements,
            nobles = nextNobles,
            clan = state.clan.copy(
                influence = state.clan.influence - spent,
                renown = state.clan.renown + if (winner.isPlayer) 25 else 8
            ),
            hero = state.hero.copy(fame = state.hero.fame + if (winner.isPlayer) 20 else 6),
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
                playerTotalPower = calculatePartyPower(state.playerTroops) + calculateHeroPower(state.hero),
                biome = WorldMath.resolveBattleBiome(party.x, party.y),
                terrainSeed = WorldMath.terrainSeedForLocation(party.x, party.y)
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

    // =========================================================================
    // Multi-Tier Treasury System (Personal Purse, Clan Treasury, Kingdom Coffers)
    // =========================================================================

    fun transferClanTreasury(state: CampaignState, toClan: Boolean, amount: Int): Pair<CampaignState, String> {
        val clean = amount.coerceAtLeast(0)
        if (clean <= 0) return state to "Enter a positive Denar amount."
        return if (toClan) {
            if (state.playerGold < clean) {
                state to "Need $clean Denars in your personal purse."
            } else {
                state.copy(
                    playerGold = state.playerGold - clean,
                    clan = state.clan.copy(clanTreasury = state.clan.clanTreasury + clean)
                ) to "Deposited ${clean}g into ${state.clan.clanName} Treasury."
            }
        } else {
            if (state.clan.clanTreasury < clean) {
                state to "Clan Treasury only holds ${state.clan.clanTreasury}g."
            } else {
                state.copy(
                    playerGold = state.playerGold + clean,
                    clan = state.clan.copy(clanTreasury = state.clan.clanTreasury - clean)
                ) to "Withdrew ${clean}g from ${state.clan.clanName} Treasury to your purse."
            }
        }
    }

    fun manageKingdomTreasury(state: CampaignState, deposit: Boolean, amount: Int): Pair<CampaignState, String> {
        val myFacId = state.clan.allegianceFactionId
            ?: return state to "Join or found a Kingdom to access a Kingdom Treasury."
        if (!deposit && state.clan.allegianceType != AllegianceType.RULER) {
            return state to "Only the Sovereign Ruler may withdraw from the Kingdom Treasury."
        }
        val clean = amount.coerceAtLeast(0)
        if (clean <= 0) return state to "Enter a positive Denar amount."
        val fac = state.factions.firstOrNull { it.id == myFacId }
            ?: return state to "Kingdom not found."

        return if (deposit) {
            contributeToFactionTreasury(state, myFacId, clean)
        } else {
            if (fac.treasury < clean) {
                state to "${fac.name} Treasury only holds ${fac.treasury}g."
            } else {
                val nextFactions = state.factions.map { f ->
                    if (f.id == myFacId) {
                        f.copy(
                            treasury = f.treasury - clean,
                            lastTreasuryNote = "${state.hero.name} drew ${clean}g from the Crown Treasury."
                        )
                    } else f
                }
                state.copy(
                    playerGold = state.playerGold + clean,
                    factions = nextFactions
                ) to "Withdrew ${clean}g from ${fac.name} Treasury."
            }
        }
    }

    fun contributeToFactionTreasury(state: CampaignState, factionId: String, amount: Int): Pair<CampaignState, String> {
        val clean = amount.coerceAtLeast(0)
        if (clean <= 0) return state to "Contribution must be greater than zero."
        if (state.playerGold < clean) return state to "Need $clean Denars in your purse."
        val fac = state.factions.firstOrNull { it.id == factionId }
            ?: return state to "Faction not found."

        val isMember = state.clan.allegianceFactionId == factionId
        val isRuler = isMember && state.clan.allegianceType == AllegianceType.RULER
        val infGain = if (isMember && !isRuler) (clean / 120).coerceAtLeast(1) else if (!isMember) (clean / 250) else 0
        val meritGain = if (isMember && !isRuler) (clean / 150).coerceAtLeast(1) else 0
        val relGain = (clean / 150).coerceIn(1, 15)

        val contribMap = state.clan.factionContributions.toMutableMap()
        contribMap[factionId] = (contribMap[factionId] ?: 0) + clean
        val relMap = state.clan.relationWithFactions.toMutableMap()
        relMap[factionId] = ((relMap[factionId] ?: 0) + relGain).coerceIn(-100, 100)

        val nextFactions = state.factions.map { f ->
            if (f.id == factionId) {
                val patrons = f.patronContributions.toMutableMap()
                patrons[state.clan.clanName] = (patrons[state.clan.clanName] ?: 0) + clean
                f.copy(
                    treasury = f.treasury + clean,
                    patronContributions = patrons,
                    lastTreasuryNote = "${state.clan.clanName} contributed ${clean}g to the war-chest."
                )
            } else f
        }
        val nextNobles = if (!isRuler) {
            state.nobles.map { n ->
                if (n.alive && n.factionId == factionId && n.isRuler) {
                    n.copy(favorWithPlayer = (n.favorWithPlayer + (clean / 200).coerceIn(1, 10)).coerceAtMost(100))
                } else n
            }
        } else state.nobles

        val bonusText = buildList {
            if (infGain > 0) add("+$infGain Influence")
            if (meritGain > 0) add("+$meritGain Merit")
            if (!isRuler) add("+$relGain ${fac.name} Rel")
        }.joinToString(", ")

        val log = CampaignLogEntry(
            state.day,
            "${state.clan.clanName} contributed ${clean}g into ${fac.name}'s Treasury${if (bonusText.isNotEmpty()) " ($bonusText)" else ""}.",
            LogCategory.POLITICS
        )
        return state.copy(
            playerGold = state.playerGold - clean,
            factions = nextFactions,
            nobles = nextNobles,
            clan = state.clan.copy(
                influence = state.clan.influence + infGain,
                vassalMerit = state.clan.vassalMerit + meritGain,
                factionContributions = contribMap,
                relationWithFactions = relMap
            ),
            chronicle = (listOf(log) + state.chronicle).take(40)
        ) to "Contributed ${clean}g to ${fac.name} Treasury${if (bonusText.isNotEmpty()) " ($bonusText)" else ""}!"
    }

    fun setKingdomTaxRate(state: CampaignState, pct: Int): Pair<CampaignState, String> {
        val myFacId = state.clan.allegianceFactionId
        if (state.clan.allegianceType != AllegianceType.RULER || myFacId == null) {
            return state to "Only the Sovereign Ruler can adjust kingdom tax rates."
        }
        val clamped = pct.coerceIn(5, 30)
        val nextFactions = state.factions.map { f ->
            if (f.id == myFacId) f.copy(taxRatePct = clamped, lastTreasuryNote = "Crown tax rate set to $clamped%.") else f
        }
        return state.copy(factions = nextFactions) to "Kingdom Treasury tax levy set to $clamped%."
    }

    /**
     * Ruler or Clan Head sends Denars from Kingdom/Clan Treasury directly to a Lord or Commander party,
     * immediately letting that NPC captain expand and upgrade their warband!
     */
    fun allocateTreasuryStipend(state: CampaignState, partyId: String, amount: Int): Pair<CampaignState, String> {
        val clean = amount.coerceAtLeast(0)
        if (clean <= 0) return state to "Enter a positive stipend amount."
        val party = state.worldParties.firstOrNull { it.id == partyId }
            ?: return state to "Target warband not found."
        val myFacId = state.clan.allegianceFactionId

        val fromClan = party.type == WorldPartyType.COMMANDER
        if (fromClan) {
            if (state.clan.clanTreasury < clean) {
                return state to "Clan Treasury lacks ${clean}g (holds ${state.clan.clanTreasury}g)."
            }
        } else {
            if (state.clan.allegianceType != AllegianceType.RULER || myFacId == null || party.factionId != myFacId) {
                return state to "Only a Sovereign Ruler may disburse Royal Treasury stipends to realm hosts."
            }
            val fac = state.factions.firstOrNull { it.id == myFacId }
                ?: return state to "Kingdom missing."
            if (fac.treasury < clean) {
                return state to "${fac.name} Treasury only holds ${fac.treasury}g."
            }
        }

        // Recruit from an actual friendly settlement recruitPool near the party (no thin-air troop spawning)
        val updatedTroopsMap = party.troops.associateBy { it.troopId }.toMutableMap()
        var hiredFromPool = 0
        var budgetForRecruits = clean
        var nextSettlements = state.settlements
        val sourceIdx = state.settlements.indexOfFirst { s ->
            val friendly = s.factionId == party.factionId || s.ownedByPlayer
            friendly && !s.isUnderSiege && s.raidedUntilDay <= state.day &&
                s.recruitPool.values.sum() > 0 &&
                (party.restingSettlementId == s.id || hypot(party.x - s.x, party.y - s.y) < 120f)
        }
        if (sourceIdx >= 0) {
            val s = state.settlements[sourceIdx]
            val pool = s.recruitPool.toMutableMap()
            var cap = 6
            for ((tid, avail) in s.recruitPool) {
                if (cap <= 0 || avail <= 0) break
                val cost = WorldCatalog.troops[tid]?.recruitCost ?: 20
                val take = minOf(avail, cap, budgetForRecruits / cost.coerceAtLeast(1))
                if (take > 0) {
                    budgetForRecruits -= take * cost
                    cap -= take
                    hiredFromPool += take
                    val left = avail - take
                    if (left <= 0) pool.remove(tid) else pool[tid] = left
                    val ex = updatedTroopsMap[tid]
                    updatedTroopsMap[tid] = if (ex != null) ex.copy(healthyCount = ex.healthyCount + take) else PartyTroopStack(tid, take)
                }
            }
            if (hiredFromPool > 0) {
                nextSettlements = state.settlements.mapIndexed { idx, item ->
                    if (idx == sourceIdx) item.copy(recruitPool = pool) else item
                }
            }
        }

        val nextParties = state.worldParties.map { p ->
            if (p.id == partyId) {
                p.copy(
                    gold = p.gold + budgetForRecruits,
                    troops = updatedTroopsMap.values.toList(),
                    lastArmyExpansionDay = state.day
                )
            } else p
        }
        val nextNobles = state.nobles.map { n ->
            if (n.partyId == partyId) {
                n.copy(
                    treasuryGold = n.treasuryGold + budgetForRecruits,
                    favorWithPlayer = (n.favorWithPlayer + 8).coerceAtMost(100),
                    loyaltyToRuler = (n.loyaltyToRuler + 6).coerceAtMost(100)
                )
            } else n
        }
        val stipendSummary = if (hiredFromPool > 0) {
            "Granted ${clean}g war-chest to ${party.name} (mustered +$hiredFromPool from local levies)."
        } else {
            "Granted ${clean}g war-chest to ${party.name} for recruitment and wages."
        }
        val nextFactions = if (!fromClan && myFacId != null) {
            state.factions.map { f ->
                if (f.id == myFacId) {
                    f.copy(
                        treasury = f.treasury - clean,
                        lastTreasuryNote = stipendSummary
                    )
                } else f
            }
        } else state.factions
        val nextClan = if (fromClan) state.clan.copy(clanTreasury = state.clan.clanTreasury - clean) else state.clan

        val msg = if (hiredFromPool > 0) {
            "Dispatched ${clean}g stipend to ${party.name}; captain mustered +$hiredFromPool troops from local levies!"
        } else {
            "Dispatched ${clean}g war-chest to ${party.name} for wages & upcoming village musters!"
        }
        val log = CampaignLogEntry(state.day, msg, LogCategory.POLITICS)
        return state.copy(
            settlements = nextSettlements,
            worldParties = nextParties,
            nobles = nextNobles,
            factions = nextFactions,
            clan = nextClan,
            chronicle = (listOf(log) + state.chronicle).take(40)
        ) to msg
    }
}
