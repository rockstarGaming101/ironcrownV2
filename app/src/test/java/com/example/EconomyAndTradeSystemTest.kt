package com.example

import com.example.data.WorldCatalog
import com.example.engine.EconomyEngine
import com.example.engine.WorkshopAndCaravanEngine
import com.example.model.*
import org.junit.Assert.*
import org.junit.Test

class EconomyAndTradeSystemTest {

    private fun baseCampaign(culture: CultureId = CultureId.EMPIRE): CampaignState =
        WorldCatalog.createInitialCampaign(
            saveId = "econ_test",
            campaignName = "Merchant Guild",
            heroName = "Cassian",
            culture = culture,
            background = HeroBackground.MERCHANT_CARAVANER,
            sigil = BannerSigil.CROWN,
            bannerColorHex = 0xFF7B2B2BL
        )

    @Test
    fun sameMarketSellNeverExceedsBuyAtMaxTradeAndRelation() {
        val state = baseCampaign(CultureId.ASARAI)
        val town = state.settlements.first { it.type == SettlementType.TOWN }

        for (good in TradeGoodId.entries) {
            val entry = town.market.getValue(good.name)
            for (skill in listOf(0, 5, 10, 15, 25)) {
                for (rel in listOf(-50, 0, 50, 100)) {
                    val buy = EconomyEngine.calculateBuyPrice(entry, skill, CultureId.ASARAI, rel)
                    val sell = EconomyEngine.calculateSellPrice(entry, skill, CultureId.ASARAI, rel)
                    assertTrue("Infinite money exploit for ${good.name} at skill=$skill rel=$rel (buy=$buy, sell=$sell)", buy >= sell)
                    assertTrue(buy >= 6)
                    assertTrue(sell >= 5)
                }
            }
        }
    }

    @Test
    fun priceTagsAndSiegeInflationWorkAsExpected() {
        val entryBargain = MarketEntry(TradeGoodId.GRAIN, stock = 50, price = 10)
        val entryFair = MarketEntry(TradeGoodId.GRAIN, stock = 20, price = TradeGoodId.GRAIN.basePrice)
        val entryHigh = MarketEntry(TradeGoodId.GRAIN, stock = 3, price = (TradeGoodId.GRAIN.basePrice * 1.5f).toInt())

        assertEquals(EconomyEngine.PriceTag.BARGAIN, EconomyEngine.priceRatioTag(entryBargain))
        assertEquals(EconomyEngine.PriceTag.FAIR, EconomyEngine.priceRatioTag(entryFair))
        assertEquals(EconomyEngine.PriceTag.EXPENSIVE, EconomyEngine.priceRatioTag(entryHigh))

        val state = baseCampaign()
        val town = state.settlements.first { it.type == SettlementType.TOWN }
        val normalPrices = EconomyEngine.recalculateMarketPrices(town.copy(isUnderSiege = false))
        val siegePrices = EconomyEngine.recalculateMarketPrices(town.copy(isUnderSiege = true))
        val avgNormal = normalPrices.market.values.map { it.price }.average()
        val avgSiege = siegePrices.market.values.map { it.price }.average()
        assertTrue("Siege should inflate prices ($avgSiege vs $avgNormal)", avgSiege > avgNormal * 1.2)
    }

    @Test
    fun supplyChainTicksDeliveriesAndDisruptionFromRaidedVillages() {
        val state = baseCampaign()
        val town = state.settlements.first { it.type == SettlementType.TOWN }
        val boundVillages = state.settlements.filter { it.type == SettlementType.VILLAGE && it.boundTownId == town.id }
        assertTrue("Expected bound villages for ${town.name}", boundVillages.isNotEmpty())

        val normalWorld = EconomyEngine.tickSupplyChainWorld(state.settlements, day = 5)
        val updatedTown = normalWorld.first { it.id == town.id }
        assertTrue(updatedTown.lastSupplyNote.contains("Supplied by villages") || updatedTown.lastSupplyNote.contains("Local production"))

        val raidedWorld = state.settlements.map {
            if (it.boundTownId == town.id) it.copy(raidedUntilDay = 20) else it
        }
        val disrupted = EconomyEngine.tickSupplyChainWorld(raidedWorld, day = 5)
        val disruptedTown = disrupted.first { it.id == town.id }
        assertTrue(disruptedTown.lastSupplyNote.contains("raided", ignoreCase = true))
        assertTrue(disruptedTown.prosperity < town.prosperity)
    }

    @Test
    fun taxationRespectsSiegeBlockadeAndOverExtension() {
        val state = baseCampaign()
        val town = state.settlements.first { it.type == SettlementType.TOWN }
        val peacefulTax = EconomyEngine.calculateSettlementTaxBreakdown(state, town.copy(isUnderSiege = false))
        val siegeTax = EconomyEngine.calculateSettlementTaxBreakdown(state, town.copy(isUnderSiege = true))

        assertTrue(peacefulTax.grossBeforeUpkeep > 0)
        assertEquals(0, siegeTax.grossBeforeUpkeep)
        assertEquals(0, siegeTax.propertyTax)
        assertEquals(0, siegeTax.tradeTariffs)

        // Grant player 6 major fiefs to trigger over-extension inefficiency
        var count = 0
        val manyFiefs = state.settlements.map { s ->
            if (s.type != SettlementType.VILLAGE && count < 6) {
                count++
                s.copy(ownedByPlayer = true, factionId = state.clan.allegianceFactionId ?: s.factionId)
            } else s
        }
        val target = manyFiefs.first { it.ownedByPlayer && it.type == SettlementType.TOWN }
        val overextended = EconomyEngine.calculateSettlementTaxBreakdown(state.copy(settlements = manyFiefs), target)
        assertTrue("Expected inefficiency cut > 0 when holding 6 major fiefs", overextended.inefficiencyCutPct > 0)
    }

    @Test
    fun workshopConversionRejectsUnownedInvalidAndSameTypeWithoutChargingGold() {
        val state = baseCampaign().copy(playerGold = 5000)
        val town = state.settlements.first { it.type == SettlementType.TOWN && it.workshops.isNotEmpty() }
        val plot = town.workshops.first()

        // Unowned workshop must fail without spending 200g
        val unownedAttempt = WorkshopAndCaravanEngine.convertWorkshopType(state, town.id, plot.id, WorkshopType.BREWERY)
        assertFalse(unownedAttempt.success)
        assertEquals(5000, unownedAttempt.state.playerGold)

        // Invalid town must fail without spending 200g
        val badTown = WorkshopAndCaravanEngine.convertWorkshopType(state, "nonexistent", plot.id, WorkshopType.BREWERY)
        assertFalse(badTown.success)
        assertEquals(5000, badTown.state.playerGold)

        // Buy workshop, then verify converting to same type fails free of charge
        val bought = WorkshopAndCaravanEngine.buyWorkshopPlot(state, town.id, plot.id)
        assertTrue(bought.success)
        val goldAfterBuy = bought.state.playerGold
        val sameType = WorkshopAndCaravanEngine.convertWorkshopType(bought.state, town.id, plot.id, plot.type)
        assertFalse(sameType.success)
        assertEquals(goldAfterBuy, sameType.state.playerGold)

        // Convert to a different type succeeds and charges exactly 200g
        val differentType = WorkshopType.entries.first { it != plot.type }
        val converted = WorkshopAndCaravanEngine.convertWorkshopType(bought.state, town.id, plot.id, differentType)
        assertTrue(converted.success)
        assertEquals(goldAfterBuy - 200, converted.state.playerGold)
    }

    @Test
    fun workshopWarehouseDepositToggleAndSellRefundWorkProperly() {
        val state = baseCampaign().copy(
            playerGold = 6000,
            inventoryGoods = TradeGoodId.entries.associate { it.name to 6 }
        )
        val town = state.settlements.first { it.type == SettlementType.TOWN && it.workshops.isNotEmpty() }
        val ws = town.workshops.first()

        val bought = WorkshopAndCaravanEngine.buyWorkshopPlot(state, town.id, ws.id)
        assertTrue(bought.success)

        val deposited = WorkshopAndCaravanEngine.depositInputToWarehouse(bought.state, town.id, ws.id)
        assertTrue(deposited.success)

        val toggled = WorkshopAndCaravanEngine.toggleWorkshopWarehouseMode(deposited.state, town.id, ws.id)
        assertTrue(toggled.success)

        val (afterTick, autoGold) = WorkshopAndCaravanEngine.dailyWorkshopTick(toggled.state)
        assertEquals("Warehouse mode should store output instead of paying auto-sell gold", 0, autoGold)

        val collected = WorkshopAndCaravanEngine.collectWarehouseOutput(afterTick, town.id, ws.id)
        assertTrue(collected.success)
        assertTrue(collected.state.playerGold > afterTick.playerGold)

        val goldBeforeSell = collected.state.playerGold
        val sold = WorkshopAndCaravanEngine.sellWorkshopPlot(collected.state, town.id, ws.id)
        assertTrue(sold.success)
        assertTrue(sold.state.playerGold > goldBeforeSell)
        assertTrue(sold.state.clan.workshops.isEmpty())
    }
}
