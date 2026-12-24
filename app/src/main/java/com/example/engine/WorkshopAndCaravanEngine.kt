package com.example.engine

import com.example.data.CalradiaNavGraph
import com.example.data.SmithingAndWorkshopCatalog
import com.example.data.WorldCatalog
import com.example.model.*
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

object WorkshopAndCaravanEngine {

    data class Outcome(
        val state: CampaignState,
        val message: String,
        val success: Boolean
    )

    fun maxWorkshops(state: CampaignState): Int = 1 + state.clan.tier

    fun syncWorkshopsList(settlements: List<Settlement>, heroClanName: String): List<Workshop> =
        settlements.flatMap { it.workshops }.filter { it.isPlayerOwned || it.ownerName == heroClanName }

    fun buyWorkshopPlot(state: CampaignState, townId: String, workshopId: String): Outcome {
        val currentOwned = syncWorkshopsList(state.settlements, state.clan.clanName)
        val cap = maxWorkshops(state)
        if (currentOwned.size >= cap) {
            return Outcome(state, "Workshop limit reached ($cap). Raise Clan Tier for more slots.", false)
        }
        val town = state.settlements.firstOrNull { it.id == townId }
            ?: return Outcome(state, "Town not found.", false)
        val plot = town.workshops.firstOrNull { it.id == workshopId }
            ?: return Outcome(state, "Workshop plot not found.", false)
        if (plot.isPlayerOwned) {
            return Outcome(state, "You already own this workshop.", false)
        }
        val cost = plot.type.cost
        if (state.playerGold < cost) {
            return Outcome(state, "Need $cost Denars to purchase ${plot.type.label}.", false)
        }

        val updatedTowns = state.settlements.map { s ->
            if (s.id != townId) s else s.copy(
                workshops = s.workshops.map { w ->
                    if (w.id == workshopId) {
                        w.copy(isPlayerOwned = true, ownerName = state.clan.clanName, haltedReason = null)
                    } else w
                }
            )
        }
        val ownedList = syncWorkshopsList(updatedTowns, state.clan.clanName)
        val log = CampaignLogEntry(state.day, "Purchased ${plot.type.label} in ${town.name} for ${cost}g.", LogCategory.TRADE)
        return Outcome(
            state.copy(
                playerGold = state.playerGold - cost,
                settlements = updatedTowns,
                clan = state.clan.copy(workshops = ownedList),
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            "Bought ${plot.type.label} in ${town.name}! It will buy ${plot.type.inputGood.displayName} locally.",
            true
        )
    }

    fun convertWorkshopType(state: CampaignState, townId: String, workshopId: String, newType: WorkshopType): Outcome {
        val town = state.settlements.firstOrNull { it.id == townId }
            ?: return Outcome(state, "Town not found.", false)
        val existing = town.workshops.firstOrNull { it.id == workshopId && it.isPlayerOwned }
            ?: return Outcome(state, "You do not own this workshop.", false)
        if (existing.type == newType) {
            return Outcome(state, "Workshop is already a ${newType.label}.", false)
        }
        val convertCost = 200
        if (state.playerGold < convertCost) {
            return Outcome(state, "Need $convertCost Denars to retool workshop.", false)
        }
        val updatedTowns = state.settlements.map { s ->
            if (s.id != townId) s else s.copy(
                workshops = s.workshops.map { w ->
                    if (w.id == workshopId && w.isPlayerOwned) {
                        w.copy(type = newType, dailyProfit = newType.baseDailyProfit, haltedReason = null)
                    } else w
                }
            )
        }
        val ownedList = syncWorkshopsList(updatedTowns, state.clan.clanName)
        return Outcome(
            state.copy(
                playerGold = state.playerGold - convertCost,
                settlements = updatedTowns,
                clan = state.clan.copy(workshops = ownedList)
            ),
            "Converted workshop to ${newType.label} (Input: ${newType.inputGood.displayName}).",
            true
        )
    }

    fun toggleWorkshopWarehouseMode(state: CampaignState, townId: String, workshopId: String): Outcome {
        var nowWarehouse = false
        val updatedTowns = state.settlements.map { s ->
            if (s.id != townId) s else s.copy(
                workshops = s.workshops.map { w ->
                    if (w.id == workshopId && w.isPlayerOwned) {
                        nowWarehouse = !w.storeOutputInWarehouse
                        w.copy(storeOutputInWarehouse = nowWarehouse)
                    } else w
                }
            )
        }
        val ownedList = syncWorkshopsList(updatedTowns, state.clan.clanName)
        return Outcome(
            state.copy(settlements = updatedTowns, clan = state.clan.copy(workshops = ownedList)),
            if (nowWarehouse) "Workshop set to Store Output in Warehouse." else "Workshop set to Auto-Sell Output for daily Denars.",
            true
        )
    }

    fun depositInputToWarehouse(state: CampaignState, townId: String, workshopId: String): Outcome {
        val town = state.settlements.firstOrNull { it.id == townId } ?: return Outcome(state, "Town not found.", false)
        val ws = town.workshops.firstOrNull { it.id == workshopId && it.isPlayerOwned }
            ?: return Outcome(state, "Workshop not found.", false)
        val goodKey = ws.type.inputGood.name
        val have = state.inventoryGoods[goodKey] ?: 0
        if (have <= 0) {
            return Outcome(state, "You carry no ${ws.type.inputGood.displayName} to stock.", false)
        }
        val move = minOf(have, 5)
        val nextInv = state.inventoryGoods.toMutableMap()
        if (have - move <= 0) nextInv.remove(goodKey) else nextInv[goodKey] = have - move

        val updatedTowns = state.settlements.map { s ->
            if (s.id != townId) s else s.copy(
                workshops = s.workshops.map { w ->
                    if (w.id == workshopId) w.copy(storedInput = w.storedInput + move, haltedReason = null) else w
                }
            )
        }
        return Outcome(
            state.copy(
                inventoryGoods = nextInv,
                settlements = updatedTowns,
                clan = state.clan.copy(workshops = syncWorkshopsList(updatedTowns, state.clan.clanName))
            ),
            "Stocked +$move ${ws.type.inputGood.displayName} into workshop warehouse.",
            true
        )
    }

    fun collectWarehouseOutput(state: CampaignState, townId: String, workshopId: String): Outcome {
        val town = state.settlements.firstOrNull { it.id == townId } ?: return Outcome(state, "Town not found.", false)
        val ws = town.workshops.firstOrNull { it.id == workshopId && it.isPlayerOwned }
            ?: return Outcome(state, "Workshop not found.", false)
        if (ws.storedOutput <= 0) {
            return Outcome(state, "Warehouse output bin is empty.", false)
        }
        val unitValue = (ws.type.baseDailyProfit * 1.15f).roundToInt()
        val payout = ws.storedOutput * unitValue
        val updatedTowns = state.settlements.map { s ->
            if (s.id != townId) s else s.copy(
                workshops = s.workshops.map { w ->
                    if (w.id == workshopId) w.copy(storedOutput = 0) else w
                }
            )
        }
        return Outcome(
            state.copy(
                playerGold = state.playerGold + payout,
                settlements = updatedTowns,
                clan = state.clan.copy(workshops = syncWorkshopsList(updatedTowns, state.clan.clanName))
            ),
            "Sold ${ws.storedOutput} warehoused batches from ${ws.type.label} for +${payout}g!",
            true
        )
    }

    fun sellWorkshopPlot(state: CampaignState, townId: String, workshopId: String): Outcome {
        val town = state.settlements.firstOrNull { it.id == townId } ?: return Outcome(state, "Town not found.", false)
        val ws = town.workshops.firstOrNull { it.id == workshopId && it.isPlayerOwned }
            ?: return Outcome(state, "Workshop not found.", false)
        val refund = (ws.type.cost * 0.65f).roundToInt()
        val updatedTowns = state.settlements.map { s ->
            if (s.id != townId) s else s.copy(
                workshops = s.workshops.map { w ->
                    if (w.id == workshopId) {
                        w.copy(isPlayerOwned = false, ownerName = "${town.name} Merchant Guild", haltedReason = null)
                    } else w
                }
            )
        }
        return Outcome(
            state.copy(
                playerGold = state.playerGold + refund,
                settlements = updatedTowns,
                clan = state.clan.copy(workshops = syncWorkshopsList(updatedTowns, state.clan.clanName))
            ),
            "Sold ${ws.type.label} back to ${town.name} Guild for +${refund}g.",
            true
        )
    }

    /**
     * Daily carbon-copy Bannerlord Workshop economic tick:
     * Consumes Town Market / Warehouse raw inputs, reacts to Town Prosperity & Siege/War, outputs profit or warehouse goods.
     */
    fun dailyWorkshopTick(state: CampaignState): Pair<CampaignState, Int> {
        var totalWorkshopGold = 0
        val artisanBonus = if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_trd_artisan")) 1.25f else 1f
        val myFac = state.factions.firstOrNull { it.id == state.clan.allegianceFactionId }
        val tradeSkill = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.TRADE)
        val guildPolicyBonus = if (myFac != null && KingdomPolicy.GUILD_CHARTER in myFac.activePolicies) 1.15f else 1f

        val nextSettlements = state.settlements.map { town ->
            if (town.type != SettlementType.TOWN || town.workshops.isEmpty()) return@map town
            var market = town.market.toMutableMap()
            var townProsperity = town.prosperity
            val hostileTown = CampaignEngine.isHostileToFaction(state, town.factionId)

            val updatedPlots = town.workshops.map { ws ->
                if (!ws.isPlayerOwned) {
                    val mEntry = market[ws.type.inputGood.name]
                    if (!town.isUnderSiege && mEntry != null && mEntry.stock >= 5) {
                        market[ws.type.inputGood.name] = mEntry.copy(stock = mEntry.stock - 1)
                    }
                    return@map ws
                }
                if (town.isUnderSiege) {
                    return@map ws.copy(dailyProfit = 0, haltedReason = "Town Under Siege")
                }
                if (hostileTown) {
                    return@map ws.copy(dailyProfit = 0, haltedReason = "Faction at War")
                }

                var nextStoredIn = ws.storedInput
                var inputMarketCost = ws.type.inputGood.basePrice
                val marketEntry = market[ws.type.inputGood.name]
                if (nextStoredIn > 0) {
                    nextStoredIn -= 1
                    inputMarketCost = (ws.type.inputGood.basePrice * 0.7f).roundToInt()
                } else if (marketEntry != null && marketEntry.stock >= 2) {
                    market[ws.type.inputGood.name] = marketEntry.copy(stock = marketEntry.stock - 1)
                    inputMarketCost = marketEntry.price
                } else {
                    return@map ws.copy(dailyProfit = 0, haltedReason = "Needs ${ws.type.inputGood.displayName}")
                }

                val prospFactor = (townProsperity / 4500f).coerceIn(0.65f, 1.55f)
                val cheapInputBonus = (ws.type.inputGood.basePrice - inputMarketCost) * 2
                val rawProfit = ((ws.type.baseDailyProfit + cheapInputBonus) * prospFactor *
                    (1f + tradeSkill * 0.002f) * artisanBonus * guildPolicyBonus).roundToInt().coerceIn(35, 420)

                townProsperity = (townProsperity + 2).coerceAtMost(9500)
                if (ws.storeOutputInWarehouse) {
                    ws.copy(
                        storedInput = nextStoredIn,
                        storedOutput = (ws.storedOutput + 1).coerceAtMost(40),
                        dailyProfit = rawProfit,
                        haltedReason = null
                    )
                } else {
                    totalWorkshopGold += rawProfit
                    ws.copy(
                        storedInput = nextStoredIn,
                        dailyProfit = rawProfit,
                        haltedReason = null
                    )
                }
            }
            EconomyEngine.recalculateMarketPrices(town.copy(market = market, prosperity = townProsperity, workshops = updatedPlots))
        }

        val updatedOwned = syncWorkshopsList(nextSettlements, state.clan.clanName)
        return state.copy(
            playerGold = state.playerGold + totalWorkshopGold,
            settlements = nextSettlements,
            clan = state.clan.copy(workshops = updatedOwned)
        ) to totalWorkshopGold
    }

    // =========================================================================
    // BANNERLORD CARAVANS
    // =========================================================================

    fun availableCaravanLeaders(state: CampaignState): List<CompanionHero> {
        val activeLeaderIds = state.clan.caravans.filter { it.isActive }.map { it.leaderCompanionId }.toSet()
        return state.clan.companionIds.mapNotNull { id ->
            if (state.dispatchedCommanders.containsKey(id) || id in activeLeaderIds) null
            else WorldCatalog.findCommander(state, id)
        }
    }

    fun formCaravan(state: CampaignState, townId: String, companionId: String, isElite: Boolean): Outcome {
        val maxCaravans = 1 + state.clan.tier
        val activeCount = state.clan.caravans.count { it.isActive }
        if (activeCount >= maxCaravans) {
            return Outcome(state, "Caravan limit reached ($maxCaravans). Raise Clan Tier for more.", false)
        }
        val town = state.settlements.firstOrNull { it.id == townId && it.type == SettlementType.TOWN }
            ?: return Outcome(state, "Caravans must be formed in a Town.", false)
        val leader = availableCaravanLeaders(state).firstOrNull { it.id == companionId }
            ?: return Outcome(state, "Companion is unavailable to lead a caravan.", false)
        val cost = if (isElite) 4500 else 2800
        if (state.playerGold < cost) {
            return Outcome(state, "Forming a ${if (isElite) "Elite Guarded" else "Standard"} Caravan costs $cost Denars.", false)
        }

        // Buy initial undervalued cargo from origin town market
        val initialCargo = mutableMapOf<String, Int>()
        var initialCostBasis = 0
        var loadedUnits = 0
        TradeGoodId.entries.sortedBy { g ->
            val e = town.market[g.name]
            if (e != null) e.price.toFloat() / g.basePrice.toFloat() else 1f
        }.forEach { good ->
            val e = town.market[good.name] ?: return@forEach
            if (loadedUnits < 14 && e.stock >= 8) {
                val qty = minOf(5, e.stock - 4, 14 - loadedUnits)
                if (qty > 0) {
                    initialCargo[good.name] = qty
                    initialCostBasis += qty * e.price
                    loadedUnits += qty
                }
            }
        }

        val otherTowns = state.settlements.filter { it.type == SettlementType.TOWN && it.id != townId && !CampaignEngine.isHostileToFaction(state, it.factionId) }
            .ifEmpty { state.settlements.filter { it.type == SettlementType.TOWN && it.id != townId } }
        val destTown = otherTowns.maxByOrNull { cand ->
            initialCargo.entries.sumOf { (k, q) -> (cand.market[k]?.price ?: 30) * q }
        } ?: town

        val (sx, sy) = CalradiaNavGraph.clampToNearestLand(town.x + 18f, town.y + 18f)
        val carId = "pcar_${state.day}_${state.clan.caravans.size + 1}"
        val partyId = "party_$carId"

        val escortTroops = if (isElite) {
            listOf(PartyTroopStack("merc_watchman", 16), PartyTroopStack("merc_sellsword", 18))
        } else {
            listOf(PartyTroopStack("merc_watchman", 8), PartyTroopStack("merc_sellsword", 16))
        }
        val caravanRecord = PlayerCaravan(
            id = carId,
            partyId = partyId,
            leaderCompanionId = leader.id,
            leaderName = leader.name,
            isElite = isElite,
            formedDay = state.day,
            originTownId = town.id,
            currentTownId = town.id,
            targetTownId = destTown.id,
            troopsCount = escortTroops.sumOf { it.healthyCount },
            isActive = true
        )
        val worldCaravan = WorldParty(
            id = partyId,
            name = "${leader.name}'s Caravan",
            type = WorldPartyType.CARAVAN,
            factionId = state.clan.allegianceFactionId ?: "player_clan",
            x = sx,
            y = sy,
            targetX = destTown.x,
            targetY = destTown.y,
            targetSettlementId = destTown.id,
            troops = escortTroops,
            gold = 2200,
            speed = if (isElite) 98f else 88f,
            aiState = PartyAiState.TRADE,
            routeWaypoints = CalradiaNavGraph.findLandRoute(sx, sy, destTown.x, destTown.y),
            commanderId = leader.id,
            homeCulture = state.hero.culture,
            isPlayerCaravan = true,
            caravanId = carId,
            cargo = initialCargo,
            cargoCostBasis = initialCostBasis,
            originSettlementName = town.name
        )

        val nextRoles = state.commanderRoles.toMutableMap().apply { remove(leader.id) }
        val log = CampaignLogEntry(
            state.day,
            "${leader.name} set out from ${town.name} with trade cargo bound for ${destTown.name}!",
            LogCategory.TRADE
        )
        var next = state.copy(
            playerGold = state.playerGold - cost,
            commanderRoles = nextRoles,
            worldParties = state.worldParties + worldCaravan,
            clan = state.clan.copy(caravans = state.clan.caravans + caravanRecord, renown = state.clan.renown + 5),
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
        next = BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.TRADE, 55)
        return Outcome(next, "${leader.name}'s Caravan departed for ${destTown.name}!", true)
    }

    fun handlePlayerCaravanArrival(
        state: CampaignState,
        party: WorldParty,
        arrivedTown: Settlement,
        allTowns: List<Settlement>
    ): Pair<CampaignState, WorldParty> {
        val caravan = state.clan.caravans.firstOrNull { it.partyId == party.id && it.isActive }
            ?: return state to party

        val leader = WorldCatalog.findCommander(state, caravan.leaderCompanionId)
        val tradeSkill = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.TRADE)
        val asaraiBonus = if (state.hero.culture == CultureId.ASARAI) 1.15f else 1f
        val eliteBonus = if (caravan.isElite) 1.25f else 1f
        val leaderTrade = 1f + (leader?.tradeBonus ?: 0) * 0.06f

        // Real Supply/Demand Arbitrage Profit from selling loaded cargo at arrivedTown's prices!
        val cargoSaleRevenue = if (party.cargo.isNotEmpty()) {
            party.cargo.entries.sumOf { (k, qty) ->
                val price = arrivedTown.market[k]?.price ?: 35
                price * qty
            }
        } else {
            Random.nextInt(210, 340)
        }
        val netArbitrage = (cargoSaleRevenue - (party.cargoCostBasis * 0.45f).roundToInt()).coerceAtLeast(135)
        val profit = (netArbitrage * (1f + tradeSkill * 0.0025f) * asaraiBonus * eliteBonus * leaderTrade).roundToInt()

        // Exchange cargo in arrivedTown market (sell carried goods, buy new cheap local surpluses)
        val (updatedTown, newCargo) = EconomyEngine.applyCaravanArrival(arrivedTown, party)
        val newCostBasis = newCargo.entries.sumOf { (k, qty) -> (updatedTown.market[k]?.price ?: 30) * qty }

        val candidateTowns = allTowns.filter { it.id != arrivedTown.id && !CampaignEngine.isHostileToFaction(state, it.factionId) }
            .ifEmpty { allTowns.filter { it.id != arrivedTown.id } }
        val nextTown = candidateTowns.maxByOrNull { cand ->
            val saleEst = newCargo.entries.sumOf { (k, qty) -> (cand.market[k]?.price ?: 32) * qty }
            val distPenalty = hypot(cand.x - arrivedTown.x, cand.y - arrivedTown.y) * 0.05f
            saleEst - distPenalty
        } ?: arrivedTown

        val updatedCaravans = state.clan.caravans.map { c ->
            if (c.id == caravan.id) {
                c.copy(
                    currentTownId = arrivedTown.id,
                    targetTownId = nextTown.id,
                    totalProfitEarned = c.totalProfitEarned + profit,
                    lastArrivalProfit = profit,
                    troopsCount = party.totalHealthy
                )
            } else c
        }
        val nextSettlements = state.settlements.map { s -> if (s.id == updatedTown.id) updatedTown else s }
        val nextParty = party.copy(
            targetX = nextTown.x,
            targetY = nextTown.y,
            targetSettlementId = nextTown.id,
            routeWaypoints = CalradiaNavGraph.findLandRoute(party.x, party.y, nextTown.x, nextTown.y),
            cargo = newCargo,
            cargoCostBasis = newCostBasis,
            originSettlementName = arrivedTown.name
        )
        val log = CampaignLogEntry(
            state.day,
            "${caravan.leaderName}'s Caravan sold cargo in ${arrivedTown.name} (+${profit}g arbitrage profit), bound for ${nextTown.name}.",
            LogCategory.TRADE
        )
        var nextState = state.copy(
            playerGold = state.playerGold + profit,
            settlements = nextSettlements,
            clan = state.clan.copy(caravans = updatedCaravans),
            chronicle = (listOf(log) + state.chronicle).take(40)
        )
        nextState = BannerlordProgressionEngine.grantSkillXp(nextState, BannerSkill.TRADE, 26)
        return nextState to nextParty
    }

    fun recallCaravan(state: CampaignState, caravanId: String): Outcome {
        val car = state.clan.caravans.firstOrNull { it.id == caravanId && it.isActive }
            ?: return Outcome(state, "Caravan not active.", false)
        val liquidation = if (car.isElite) 900 else 550
        val log = CampaignLogEntry(state.day, "Recalled ${car.leaderName}'s Caravan (+${liquidation}g goods liquidated).", LogCategory.TRADE)
        return Outcome(
            state.copy(
                playerGold = state.playerGold + liquidation,
                worldParties = state.worldParties.filterNot { it.id == car.partyId },
                clan = state.clan.copy(
                    caravans = state.clan.caravans.filterNot { it.id == caravanId }
                ),
                chronicle = (listOf(log) + state.chronicle).take(40)
            ),
            "${car.leaderName} disbanded the caravan (+${liquidation}g recovered) and rejoined your roster.",
            true
        )
    }
}
