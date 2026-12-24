package com.example

import com.example.data.SmithingAndWorkshopCatalog
import com.example.data.WorldCatalog
import com.example.engine.BannerlordProgressionEngine
import com.example.engine.CommanderAndPrisonerEngine
import com.example.engine.QuestAndStoryEngine
import com.example.engine.SmithingEngine
import com.example.model.*
import org.junit.Assert.*
import org.junit.Test

class ProgressionSmithingQuestTest {

    private fun baseCampaign(): CampaignState =
        WorldCatalog.createInitialCampaign(
            saveId = "prog_test",
            campaignName = "Iron Forge",
            heroName = "Theron",
            culture = CultureId.STYRGJA,
            background = HeroBackground.SIEGE_ENGINEER,
            sigil = BannerSigil.AXE,
            bannerColorHex = 0xFF2B5B78L
        )

    @Test
    fun bannerlordProgressionScalesLearningLimitLevelsSkillsAndAttributes() {
        val state = baseCampaign().copy(
            hero = baseCampaign().hero.copy(attributePoints = 2, focusPointsAvailable = 2)
        )
        val initialLimit = BannerlordProgressionEngine.learningLimit(state.hero, BannerSkill.ONE_HANDED)
        val afterAttr = BannerlordProgressionEngine.investAttribute(state, BannerAttribute.VIGOR)
        val afterFocus = BannerlordProgressionEngine.investFocus(afterAttr, BannerSkill.ONE_HANDED)
        val raisedLimit = BannerlordProgressionEngine.learningLimit(afterFocus.hero, BannerSkill.ONE_HANDED)

        assertTrue("Investing attribute and focus must raise learning limit ($raisedLimit vs $initialLimit)", raisedLimit > initialLimit)
        assertEquals(1, afterFocus.hero.attributePoints)
        assertEquals(1, afterFocus.hero.focusPointsAvailable)

        val leveled = BannerlordProgressionEngine.grantSkillXp(afterFocus, BannerSkill.ONE_HANDED, rawXp = 1200, alsoHeroXp = 600)
        assertTrue(BannerlordProgressionEngine.skillLevel(leveled.hero, BannerSkill.ONE_HANDED) > BannerlordProgressionEngine.skillLevel(afterFocus.hero, BannerSkill.ONE_HANDED))
        assertTrue(leveled.hero.level > afterFocus.hero.level)
        assertEquals(BannerlordProgressionEngine.maxHeroHp(leveled.hero), leveled.hero.maxHp)
    }

    @Test
    fun smithingGuardsNonPositiveQtyAndExpiredOrdersAndForgesSuccessfully() {
        var state = baseCampaign().copy(playerGold = 8000)

        // Non-positive supply qty must fail without mutating gold or materials
        val badQty = SmithingEngine.buySmithingSupplies(state, SmithingMaterial.HARDWOOD, qty = 0)
        assertFalse(badQty.success)
        assertEquals(8000, badQty.state.playerGold)

        val negQty = SmithingEngine.buySmithingSupplies(state, SmithingMaterial.HARDWOOD, qty = -5)
        assertFalse(negQty.success)
        assertEquals(8000, negQty.state.playerGold)

        // Valid supply purchase + charcoal refine
        val bought = SmithingEngine.buySmithingSupplies(state, SmithingMaterial.HARDWOOD, qty = 4)
        assertTrue(bought.success)
        state = bought.state

        val refined = SmithingEngine.refineMaterial(state, "HERO", "charcoal")
        assertTrue(refined.success)
        state = refined.state

        // Forge a weapon with starter unlocked parts
        val defaults = SmithingAndWorkshopCatalog.defaultPartsFor(SmithingWeaponClass.ONE_HANDED_SWORD)
        val partIds = defaults.values.map { it.id }
        val mats = state.smithing.materials.toMutableMap()
        SmithingMaterial.entries.forEach { mats[it.name] = 20 }
        state = state.copy(smithing = state.smithing.copy(materials = mats, staminaByChar = mapOf("HERO" to 100)))

        val forged = SmithingEngine.forgeWeapon(state, "HERO", SmithingWeaponClass.ONE_HANDED_SWORD, partIds, customName = "Frostbite")
        assertTrue(forged.success)
        assertNotNull(forged.forgedItem)
        assertTrue(forged.forgedItem!!.name.contains("Frostbite"))

        // Expired smithing order must be rejected
        val town = state.settlements.first { it.type == SettlementType.TOWN }
        val withOrders = SmithingEngine.ensureOrdersForTown(forged.state, town.id)
        val order = withOrders.smithing.ordersByTown.getValue(town.id).first()
        val expiredState = withOrders.copy(day = order.expiresDay)
        val expiredAttempt = SmithingEngine.fulfillSmithingOrder(expiredState, "HERO", town.id, order.id, partIds)
        assertFalse("Expired order must be rejected", expiredAttempt.success)
    }

    @Test
    fun storyCluesQuestRewardsAndProsperityCapWorkCorrectly() {
        var state = baseCampaign()
        val tut = QuestAndStoryEngine.completeTutorialStep(state, skipped = false)
        assertTrue(tut.success)
        assertTrue(tut.state.story.tutorialCompleted)
        state = tut.state

        val distinctCultureTowns = state.settlements
            .filter { it.type == SettlementType.TOWN }
            .distinctBy { it.culture }
            .take(3)
        for (town in distinctCultureTowns) {
            val out = QuestAndStoryEngine.gatherStoryClueAtSettlement(state, town.id)
            assertTrue(out.success)
            state = out.state
        }
        assertEquals(3, state.story.cluesGathered)
        assertTrue(state.story.dragonBannerAssembled)

        // Ensure claiming notable quest clamps prosperity at 9500
        val town = distinctCultureTowns.first()
        val cappedSettlements = state.settlements.map {
            if (it.id == town.id) it.copy(prosperity = 9495) else it
        }
        val quest = ActiveQuest(
            id = "q_cap_test",
            type = QuestType.HUNT_BANDITS,
            title = "Clear Brigands",
            description = "Test cap",
            giverSettlementId = town.id,
            giverSettlementName = town.name,
            targetFactionOrGoodId = "bandit",
            targetCount = 1,
            progress = 1,
            rewardGold = 300,
            rewardRenown = 5,
            expiresDay = state.day + 10,
            giverNotableName = "Guildmaster"
        )
        val readyState = state.copy(settlements = cappedSettlements, activeQuests = listOf(quest))
        val claimed = QuestAndStoryEngine.claimQuestReward(readyState, quest.id)
        assertTrue(claimed.success)
        assertEquals(9500, claimed.state.settlements.first { it.id == town.id }.prosperity)
    }

    @Test
    fun commanderDispatchRecallAndPrisonerRansomWorkCleanly() {
        val base = baseCampaign()
        val comp = WorldCatalog.companions.first()
        val state = base.copy(
            clan = base.clan.copy(companionIds = listOf(comp.id)),
            playerTroops = listOf(PartyTroopStack("sty_woodsman", 16)),
            capturedLords = listOf(
                CapturedLord(
                    id = "cap_1",
                    sourcePartyId = "party_garios",
                    name = "Lord Garios",
                    factionId = "fac_west_empire",
                    culture = CultureId.EMPIRE,
                    level = 8,
                    ransomValue = 1200,
                    capturedDay = base.day,
                    attack = 24,
                    armor = 22,
                    maxHp = 160
                )
            )
        )

        val assigned = CommanderAndPrisonerEngine.assignFormationCaptain(state, comp.id, TroopFormation.INFANTRY)
        assertTrue(assigned.success)
        assertEquals(TroopFormation.INFANTRY, assigned.state.commanderRoles[comp.id])

        val dispatched = CommanderAndPrisonerEngine.dispatchCommanderParty(assigned.state, comp.id, transferCount = 8)
        assertTrue(dispatched.success)
        assertTrue(dispatched.state.dispatchedCommanders.containsKey(comp.id))

        val recalled = CommanderAndPrisonerEngine.recallCommanderParty(dispatched.state, comp.id)
        assertTrue(recalled.success)
        assertFalse(recalled.state.dispatchedCommanders.containsKey(comp.id))
        assertEquals(16, recalled.state.playerTroops.sumOf { it.healthyCount })

        val ransomed = CommanderAndPrisonerEngine.ransomCapturedLord(recalled.state, "cap_1")
        assertTrue(ransomed.success)
        assertTrue(ransomed.state.capturedLords.isEmpty())
        assertTrue(ransomed.state.playerGold > recalled.state.playerGold)
    }
}
