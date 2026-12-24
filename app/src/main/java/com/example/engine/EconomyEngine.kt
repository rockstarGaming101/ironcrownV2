package com.example.engine

import com.example.data.WorldCatalog
import com.example.model.*
import kotlin.math.roundToInt
import kotlin.random.Random

object EconomyEngine {

    fun calculateBuyPrice(
        entry: MarketEntry,
        heroTradeSkill: Int,
        culture: CultureId,
        relation: Int
    ): Int {
        val tradeDiscount = (heroTradeSkill * 0.025f).coerceAtMost(0.28f)
        val cultureBonus = if (culture == CultureId.ASARAI) 0.08f else 0f
        val relationDiscount = (relation * 0.002f).coerceIn(-0.10f, 0.10f)
        val multiplier = (1.06f - tradeDiscount - cultureBonus - relationDiscount).coerceIn(0.68f, 1.25f)
        return (entry.price * multiplier).roundToInt().coerceAtLeast(6)
    }

    fun calculateSellPrice(
        entry: MarketEntry,
        heroTradeSkill: Int,
        culture: CultureId,
        relation: Int
    ): Int {
        val tradeBonus = (heroTradeSkill * 0.025f).coerceAtMost(0.28f)
        val cultureBonus = if (culture == CultureId.ASARAI) 0.08f else 0f
        val relationBonus = (relation * 0.002f).coerceIn(-0.10f, 0.10f)
        val multiplier = (0.86f + tradeBonus + cultureBonus + relationBonus).coerceIn(0.65f, 1.20f)
        val rawSell = (entry.price * multiplier).roundToInt().coerceAtLeast(5)
        val sameMarketBuy = calculateBuyPrice(entry, heroTradeSkill, culture, relation)
        return rawSell.coerceAtMost((sameMarketBuy - 1).coerceAtLeast(5))
    }

    fun priceRatioTag(entry: MarketEntry): PriceTag {
        val ratio = entry.price.toFloat() / entry.goodId.basePrice.toFloat()
        return when {
            ratio <= 0.85f -> PriceTag.BARGAIN
            ratio >= 1.25f -> PriceTag.EXPENSIVE
            else -> PriceTag.FAIR
        }
    }

    enum class PriceTag {
        BARGAIN, FAIR, EXPENSIVE
    }

    fun recalculateMarketPrices(settlement: Settlement): Settlement {
        val prosperityMod = (settlement.prosperity / 4500f).coerceIn(0.85f, 1.28f)
        val updated = settlement.market.mapValues { (_, entry) ->
            val stockTarget = maxOf(
                if (entry.goodId == settlement.primaryGoodId) 28f else 15f,
                entry.dailyDemand * 5.2f
            )
            val supplyPressure = ((stockTarget + entry.dailyDemand * 1.6f) / (entry.stock.coerceAtLeast(3) + entry.dailySupply * 0.8f))
                .coerceIn(0.48f, 2.15f)
            val siegePenalty = if (settlement.isUnderSiege) 1.38f else 1.0f
            val newPrice = (entry.goodId.basePrice * supplyPressure * prosperityMod * siegePenalty)
                .roundToInt()
                .coerceAtLeast(6)
            entry.copy(price = newPrice)
        }
        return settlement.copy(market = updated)
    }

    /**
     * Full Calradian Supply & Demand Chain:
     * 1) Bound villages produce raw staples & send deliveries to their parent Town (halted if raided or besieged!).
     * 2) Towns consume food/luxuries by prosperity & garrison, plus raw inputs for all Town Workshops.
     * 3) Scarcity hikes prices dynamically; bumper harvests drop prices.
     */
    fun tickSupplyChainWorld(
        settlements: List<Settlement>,
        day: Int
    ): List<Settlement> {
        // 1. Gather deliveries from healthy Villages into their Bound Town
        val deliveriesByTown = mutableMapOf<String, MutableMap<TradeGoodId, Int>>()
        val disruptedVillagesByTown = mutableMapOf<String, Int>()
        settlements.filter { it.type == SettlementType.VILLAGE }.forEach { village ->
            val townId = village.boundTownId ?: return@forEach
            val isRaided = village.raidedUntilDay > day || village.isUnderSiege
            if (isRaided) {
                disruptedVillagesByTown[townId] = (disruptedVillagesByTown[townId] ?: 0) + 1
            } else {
                val map = deliveriesByTown.getOrPut(townId) { mutableMapOf() }
                map[village.primaryGoodId] = (map[village.primaryGoodId] ?: 0) + 4
                map[TradeGoodId.GRAIN] = (map[TradeGoodId.GRAIN] ?: 0) + 1
            }
        }

        return settlements.map { s ->
            val updatedMarket = s.market.toMutableMap()
            val incomingFromVillages = deliveriesByTown[s.id].orEmpty()
            val workshopDemandByGood = mutableMapOf<TradeGoodId, Int>()
            val workshopOutputByGood = mutableMapOf<TradeGoodId, Int>()
            if (!s.isUnderSiege) {
                s.workshops.forEach { ws ->
                    workshopDemandByGood[ws.type.inputGood] = (workshopDemandByGood[ws.type.inputGood] ?: 0) + 2
                    when (ws.type) {
                        WorkshopType.BREWERY -> workshopOutputByGood[TradeGoodId.BEER] = (workshopOutputByGood[TradeGoodId.BEER] ?: 0) + 2
                        WorkshopType.VELVET_WEAVERY -> workshopOutputByGood[TradeGoodId.VELVET] = (workshopOutputByGood[TradeGoodId.VELVET] ?: 0) + 2
                        WorkshopType.TANNERY -> workshopOutputByGood[TradeGoodId.FUR] = (workshopOutputByGood[TradeGoodId.FUR] ?: 0) + 2
                        WorkshopType.WOOD_WORKSHOP -> workshopOutputByGood[TradeGoodId.HARDWOOD] = (workshopOutputByGood[TradeGoodId.HARDWOOD] ?: 0) + 1
                        WorkshopType.SMITHY -> Unit
                    }
                }
            }

            val garrisonCount = s.garrison.sumOf { it.healthyCount } + s.militia
            val prosperityBand = (s.prosperity / 1500).coerceIn(1, 5)
            val baseFoodDemand = if (s.type == SettlementType.VILLAGE) 1 else (1 + prosperityBand / 2 + garrisonCount / 55)

            TradeGoodId.entries.forEach { good ->
                val entry = updatedMarket[good.name] ?: return@forEach
                val villageIn = if (s.isUnderSiege) 0 else (incomingFromVillages[good] ?: 0)
                val localProd = when {
                    s.raidedUntilDay > day || s.isUnderSiege -> 0
                    good == s.primaryGoodId && s.type == SettlementType.VILLAGE -> 5
                    good == s.primaryGoodId && s.type == SettlementType.CASTLE -> 2
                    good == s.primaryGoodId && s.type == SettlementType.TOWN -> 3
                    else -> 0
                }
                val wsOut = workshopOutputByGood[good] ?: 0
                val dailySupply = localProd + villageIn + wsOut

                val wsDemand = workshopDemandByGood[good] ?: 0
                val consumerDemand = when {
                    good.isFood -> baseFoodDemand
                    good == TradeGoodId.VELVET || good == TradeGoodId.SPICES || good == TradeGoodId.SILK ->
                        if (s.type == SettlementType.TOWN && s.prosperity >= 4200) 2 else 1
                    else -> if (s.type == SettlementType.TOWN) 1 else 0
                }
                val dailyDemand = (consumerDemand + wsDemand).coerceAtLeast(1)

                val drift = when {
                    entry.stock < 6 -> 1
                    entry.stock > 52 -> -2
                    else -> 0
                }
                val nextStock = (entry.stock + dailySupply - dailyDemand + drift).coerceIn(2, 85)
                updatedMarket[good.name] = entry.copy(
                    stock = nextStock,
                    dailySupply = dailySupply,
                    dailyDemand = dailyDemand
                )
            }

            // Recruit pool recovery (Bannerlord Commoners + Noble Line at Castles, Castle-Villages, & Prosperous Towns)
            val recruitPool = s.recruitPool.toMutableMap()
            val recruitId = WorldCatalog.starterRecruitFor(s.culture)
            val currentRecruits = recruitPool[recruitId] ?: 0
            if (currentRecruits < 14 && Random.nextFloat() < 0.65f) {
                recruitPool[recruitId] = currentRecruits + 1
            }
            val castleIds = settlements.filter { it.type == SettlementType.CASTLE }.mapTo(mutableSetOf()) { it.id }
            val canSpawnNobles = s.type == SettlementType.CASTLE ||
                (s.type == SettlementType.VILLAGE && s.boundTownId in castleIds) ||
                (s.type == SettlementType.TOWN && s.prosperity >= 4800)
            if (canSpawnNobles && s.raidedUntilDay <= day && !s.isUnderSiege) {
                val nobleId = WorldCatalog.nobleRecruitFor(s.culture)
                val curNoble = recruitPool[nobleId] ?: 0
                if (curNoble < 5 && Random.nextFloat() < 0.35f) {
                    recruitPool[nobleId] = curNoble + 1
                }
            }

            val disruptedCount = disruptedVillagesByTown[s.id] ?: 0
            val prosperityShift = when {
                s.isUnderSiege -> -40
                s.raidedUntilDay > day -> -25
                disruptedCount > 0 -> -8 * disruptedCount
                else -> Random.nextInt(-6, 18)
            }
            val nextProsperity = (s.prosperity + prosperityShift).coerceIn(500, 9500)
            val garrisonStrength = s.garrison.sumOf { it.healthyCount } + s.militia
            val securityDelta = when {
                s.isUnderSiege -> -4
                s.raidedUntilDay > day -> -3
                disruptedCount > 0 -> -disruptedCount
                garrisonStrength >= 60 && s.security < 88 -> 1
                garrisonStrength < 20 && s.type != SettlementType.VILLAGE && s.security > 45 -> -1
                else -> 0
            }
            val nextSecurity = (s.security + securityDelta).coerceIn(15, 100)
            val supplyNote = when {
                s.isUnderSiege -> "Under Siege — village supply lines severed!"
                disruptedCount > 0 -> "$disruptedCount bound village(s) raided — local prices surging"
                incomingFromVillages.isNotEmpty() -> {
                    val goodsText = incomingFromVillages.keys.take(3).joinToString(", ") { it.displayName }
                    "Supplied by villages: $goodsText"
                }
                else -> "Local production: ${s.primaryGoodId.displayName}"
            }

            recalculateMarketPrices(
                s.copy(
                    prosperity = nextProsperity,
                    security = nextSecurity,
                    market = updatedMarket,
                    recruitPool = recruitPool,
                    lastSupplyNote = supplyNote
                )
            )
        }
    }

    fun dailyEconomyTick(settlement: Settlement): Settlement =
        tickSupplyChainWorld(listOf(settlement), 0).first()

    fun applyCaravanArrival(settlement: Settlement): Settlement =
        applyCaravanArrival(settlement, null).first

    fun applyCaravanArrival(settlement: Settlement, caravan: WorldParty?): Pair<Settlement, Map<String, Int>> {
        val updatedMarket = settlement.market.toMutableMap()
        // 1. Unload caravan cargo into settlement market (eases shortages & lowers inflated prices)
        caravan?.cargo?.forEach { (goodKey, qty) ->
            val existing = updatedMarket[goodKey] ?: return@forEach
            updatedMarket[goodKey] = existing.copy(stock = (existing.stock + qty).coerceAtMost(85))
        }
        // 2. General merchant restocking & buying up cheap surplus local goods
        val nextCargo = mutableMapOf<String, Int>()
        var loadedCount = 0
        TradeGoodId.entries.sortedBy { g ->
            val e = updatedMarket[g.name]
            if (e != null) e.price.toFloat() / g.basePrice.toFloat() else 1f
        }.forEach { good ->
            val entry = updatedMarket[good.name] ?: return@forEach
            val ratio = entry.price.toFloat() / good.basePrice.toFloat()
            if (caravan != null && loadedCount < 14 && entry.stock >= 12 && (ratio <= 0.96f || good == settlement.primaryGoodId)) {
                val buyQty = minOf(5, entry.stock - 6, 14 - loadedCount)
                if (buyQty > 0) {
                    nextCargo[good.name] = buyQty
                    loadedCount += buyQty
                    updatedMarket[good.name] = entry.copy(stock = entry.stock - buyQty)
                }
            } else if (caravan == null) {
                val nextStock = if (good == settlement.primaryGoodId && entry.stock > 18) {
                    (entry.stock - 5).coerceAtLeast(6)
                } else if (entry.stock < 14) {
                    entry.stock + 3
                } else {
                    entry.stock
                }
                updatedMarket[good.name] = entry.copy(stock = nextStock)
            }
        }
        val updated = recalculateMarketPrices(
            settlement.copy(
                prosperity = (settlement.prosperity + 22).coerceAtMost(9500),
                market = updatedMarket
            )
        )
        return updated to nextCargo
    }

    fun tradeHintForSettlement(campaign: CampaignState, settlement: Settlement): String {
        val towns = campaign.settlements.filter { it.type == SettlementType.TOWN && it.id != settlement.id }
        if (towns.isEmpty()) return ""
        var bestText = ""
        var bestSpread = 10
        TradeGoodId.entries.forEach { good ->
            val localEntry = settlement.market[good.name] ?: return@forEach
            if (localEntry.stock < 6) return@forEach
            val bestDest = towns.maxByOrNull { it.market[good.name]?.price ?: 0 } ?: return@forEach
            val destPrice = bestDest.market[good.name]?.price ?: 0
            val spread = destPrice - localEntry.price
            if (spread > bestSpread) {
                bestSpread = spread
                bestText = "Arbitrage Tip: Buy ${good.displayName} here (${localEntry.price}g) -> Sell in ${bestDest.name} (~${destPrice}g)"
            }
        }
        return bestText
    }

    data class MerchantHallGoodRow(
        val good: TradeGoodId,
        val localBuyPrice: Int,
        val localSellPrice: Int,
        val bestSellTownId: String,
        val bestSellTownName: String,
        val bestSellPrice: Int,
        val netProfitPerUnit: Int,
        val localStock: Int,
        val distance: Int
    )

    data class MerchantHallReport(
        val localProduct: TradeGoodId,
        val localProductBestSell: MerchantHallGoodRow?,
        val bestBuysHere: List<MerchantHallGoodRow>
    )

    data class SearchSellDestination(
        val good: TradeGoodId,
        val settlementId: String,
        val settlementName: String,
        val settlementType: SettlementType,
        val sellPrice: Int,
        val cheapestBuyOriginName: String,
        val cheapestBuyPrice: Int,
        val profitSpread: Int,
        val stock: Int,
        val distance: Int
    )

    fun analyzeMerchantHall(campaign: CampaignState, settlement: Settlement): MerchantHallReport {
        val tradeSkill = BannerlordProgressionEngine.skillLevel(campaign.hero, BannerSkill.TRADE) / 14
        val destinations = campaign.settlements.filter { it.id != settlement.id && it.type != SettlementType.VILLAGE }
            .ifEmpty { campaign.settlements.filter { it.id != settlement.id } }

        val rows = TradeGoodId.entries.mapNotNull { good ->
            val localEntry = settlement.market[good.name] ?: return@mapNotNull null
            val relOrigin = campaign.clan.relationWithFactions[settlement.factionId] ?: 0
            val localBuy = calculateBuyPrice(localEntry, tradeSkill, campaign.hero.culture, relOrigin)
            val localSell = calculateSellPrice(localEntry, tradeSkill, campaign.hero.culture, relOrigin)

            val bestDest = destinations.maxByOrNull { d ->
                val e = d.market[good.name] ?: return@maxByOrNull 0
                val dRel = campaign.clan.relationWithFactions[d.factionId] ?: 0
                calculateSellPrice(e, tradeSkill, campaign.hero.culture, dRel)
            } ?: return@mapNotNull null

            val destEntry = bestDest.market[good.name] ?: return@mapNotNull null
            val destRel = campaign.clan.relationWithFactions[bestDest.factionId] ?: 0
            val bestSellPrice = calculateSellPrice(destEntry, tradeSkill, campaign.hero.culture, destRel)
            val dist = kotlin.math.hypot(bestDest.x - settlement.x, bestDest.y - settlement.y).roundToInt()

            MerchantHallGoodRow(
                good = good,
                localBuyPrice = localBuy,
                localSellPrice = localSell,
                bestSellTownId = bestDest.id,
                bestSellTownName = bestDest.name,
                bestSellPrice = bestSellPrice,
                netProfitPerUnit = bestSellPrice - localBuy,
                localStock = localEntry.stock,
                distance = dist
            )
        }

        val localProductRow = rows.firstOrNull { it.good == settlement.primaryGoodId }
        val bestBuys = rows
            .filter { it.localStock >= 3 }
            .sortedByDescending { it.netProfitPerUnit }

        return MerchantHallReport(
            localProduct = settlement.primaryGoodId,
            localProductBestSell = localProductRow,
            bestBuysHere = bestBuys
        )
    }

    fun searchSellDestinations(
        campaign: CampaignState,
        originSettlement: Settlement?,
        query: String
    ): List<SearchSellDestination> {
        val trimmed = query.trim()
        val matchedGoods = if (trimmed.isEmpty()) {
            listOf(originSettlement?.primaryGoodId ?: TradeGoodId.GRAIN)
        } else {
            TradeGoodId.entries.filter {
                it.displayName.contains(trimmed, ignoreCase = true) || it.name.contains(trimmed, ignoreCase = true)
            }
        }
        val targetGood = matchedGoods.firstOrNull() ?: return emptyList()
        val tradeSkill = BannerlordProgressionEngine.skillLevel(campaign.hero, BannerSkill.TRADE) / 14

        // Reference buy origin: current settlement if available, else cheapest seller in Calradia
        val cheapestOrigin = originSettlement ?: campaign.settlements.minByOrNull { s ->
            val e = s.market[targetGood.name] ?: return@minByOrNull Int.MAX_VALUE
            val rel = campaign.clan.relationWithFactions[s.factionId] ?: 0
            calculateBuyPrice(e, tradeSkill, campaign.hero.culture, rel)
        }
        val originEntry = cheapestOrigin?.market?.get(targetGood.name)
        val originRel = cheapestOrigin?.let { campaign.clan.relationWithFactions[it.factionId] ?: 0 } ?: 0
        val buyCost = if (originEntry != null) {
            calculateBuyPrice(originEntry, tradeSkill, campaign.hero.culture, originRel)
        } else targetGood.basePrice

        return campaign.settlements
            .filter { it.type != SettlementType.VILLAGE && it.id != originSettlement?.id }
            .mapNotNull { dest ->
                val entry = dest.market[targetGood.name] ?: return@mapNotNull null
                val rel = campaign.clan.relationWithFactions[dest.factionId] ?: 0
                val sellPrice = calculateSellPrice(entry, tradeSkill, campaign.hero.culture, rel)
                val dist = if (originSettlement != null) {
                    kotlin.math.hypot(dest.x - originSettlement.x, dest.y - originSettlement.y).roundToInt()
                } else {
                    kotlin.math.hypot(dest.x - campaign.playerX, dest.y - campaign.playerY).roundToInt()
                }
                SearchSellDestination(
                    good = targetGood,
                    settlementId = dest.id,
                    settlementName = dest.name,
                    settlementType = dest.type,
                    sellPrice = sellPrice,
                    cheapestBuyOriginName = cheapestOrigin?.name ?: "Base Market",
                    cheapestBuyPrice = buyCost,
                    profitSpread = sellPrice - buyCost,
                    stock = entry.stock,
                    distance = dist
                )
            }
            .sortedByDescending { it.sellPrice }
    }

    data class SettlementTaxBreakdown(
        val settlementId: String,
        val settlementName: String,
        val settlementType: SettlementType,
        val propertyTax: Int,
        val tradeTariffs: Int,
        val villageDues: Int,
        val loyaltyMultiplier: Float,
        val securityMultiplier: Float,
        val taxRateMultiplier: Float,
        val policyAndStewardMultiplier: Float,
        val inefficiencyCutPct: Int,
        val grossBeforeUpkeep: Int,
        val garrisonUpkeep: Int,
        val netDailyIncome: Int,
        val boundVillageCount: Int,
        val raidedVillageCount: Int,
        val isUnderSiege: Boolean
    )

    /**
     * Realistic Bannerlord Taxation Engine:
     * Combines Town Prosperity Tax, Market Trade Tariffs, Bound Village Hearth Dues (0 if raided),
     * Loyalty & Security modifiers, Tax Levy rate, Guild Charter policy, Steward/Governor bonus,
     * Over-Extension Tax Inefficiency (>4 major fiefs), Siege blockade zeroing, and Garrison Upkeep.
     */
    fun calculateSettlementTaxBreakdown(
        state: CampaignState,
        settlement: Settlement
    ): SettlementTaxBreakdown {
        val ownerFac = state.factions.firstOrNull { it.id == settlement.factionId }
        val boundVillages = if (settlement.type != SettlementType.VILLAGE) {
            state.settlements.filter { it.type == SettlementType.VILLAGE && it.boundTownId == settlement.id }
        } else emptyList()
        val raidedVillages = boundVillages.count { it.raidedUntilDay > state.day || it.isUnderSiege }
        val healthyVillages = boundVillages.filter { it.raidedUntilDay <= state.day && !it.isUnderSiege }
        val isRaidedVillage = settlement.type == SettlementType.VILLAGE && settlement.raidedUntilDay > state.day
        val blockaded = settlement.isUnderSiege || isRaidedVillage

        val propertyTax = when {
            blockaded -> 0
            settlement.type == SettlementType.TOWN -> 120 + (settlement.prosperity * 0.082f).roundToInt()
            settlement.type == SettlementType.CASTLE -> 65 + (settlement.prosperity * 0.052f).roundToInt()
            else -> 32 + (settlement.prosperity / 45)
        }
        val marketSupplySum = settlement.market.values.sumOf { it.dailySupply }
        val tradeTariffs = when {
            blockaded -> 0
            settlement.type == SettlementType.TOWN -> 28 + marketSupplySum * 4 + settlement.workshops.size * 18
            else -> 0
        }
        val villageDues = when {
            blockaded -> 0
            settlement.type == SettlementType.TOWN -> healthyVillages.sumOf { 24 + (it.prosperity / 48) }
            settlement.type == SettlementType.CASTLE -> healthyVillages.sumOf { 20 + (it.prosperity / 52) }
            else -> 0
        }

        val loyaltyMult = when {
            settlement.loyalty < 25 -> 0.15f
            settlement.loyalty < 50 -> 0.55f
            settlement.loyalty < 75 -> 0.90f
            else -> 1.12f
        }
        val securityMult = (0.65f + settlement.security * 0.0045f).coerceIn(0.65f, 1.15f)
        val taxPct = ownerFac?.taxRatePct ?: 15
        val taxRateMult = (taxPct / 15f).coerceIn(0.45f, 2.0f)

        val guildBonus = if (ownerFac != null && KingdomPolicy.GUILD_CHARTER in ownerFac.activePolicies) 0.20f else 0f
        val stewardBonus = if (settlement.ownedByPlayer) {
            val qm = BannerlordProgressionEngine.clanRoleBonusRating(state, ClanRole.QUARTERMASTER)
            val eff = maxOf(state.hero.steward, qm / 14)
            (eff * 0.02f).coerceAtMost(0.30f)
        } else {
            val lordNoble = state.nobles.firstOrNull {
                it.alive && it.factionId == settlement.factionId && it.name.equals(settlement.ownerName, ignoreCase = true)
            }
            ((lordNoble?.charisma ?: 4) * 0.015f).coerceAtMost(0.22f)
        }
        val policyAndStewardMult = 1f + guildBonus + stewardBonus

        val ownerMajorFiefCount = if (settlement.ownedByPlayer) {
            state.settlements.count { it.ownedByPlayer && it.type != SettlementType.VILLAGE }
        } else {
            state.settlements.count {
                !it.ownedByPlayer &&
                    it.type != SettlementType.VILLAGE &&
                    it.factionId == settlement.factionId &&
                    it.ownerName.equals(settlement.ownerName, ignoreCase = true)
            }
        }
        val inefficiencyCutPct = if (ownerMajorFiefCount > 4) {
            ((ownerMajorFiefCount - 4) * 8).coerceAtMost(45)
        } else 0

        val grossBeforeUpkeep = if (blockaded) {
            0
        } else {
            ((propertyTax + tradeTariffs + villageDues) *
                loyaltyMult *
                securityMult *
                taxRateMult *
                policyAndStewardMult *
                (1f - inefficiencyCutPct / 100f)).roundToInt()
        }

        val garrisonUpkeep = settlement.garrison.sumOf { st ->
            (WorldCatalog.troops[st.troopId]?.wage ?: 2) * (st.healthyCount + st.woundedCount / 2)
        } / 2

        return SettlementTaxBreakdown(
            settlementId = settlement.id,
            settlementName = settlement.name,
            settlementType = settlement.type,
            propertyTax = propertyTax,
            tradeTariffs = tradeTariffs,
            villageDues = villageDues,
            loyaltyMultiplier = loyaltyMult,
            securityMultiplier = securityMult,
            taxRateMultiplier = taxRateMult,
            policyAndStewardMultiplier = policyAndStewardMult,
            inefficiencyCutPct = inefficiencyCutPct,
            grossBeforeUpkeep = grossBeforeUpkeep,
            garrisonUpkeep = garrisonUpkeep,
            netDailyIncome = grossBeforeUpkeep - garrisonUpkeep,
            boundVillageCount = boundVillages.size,
            raidedVillageCount = raidedVillages,
            isUnderSiege = settlement.isUnderSiege
        )
    }
}
