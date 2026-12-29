package com.example

import com.example.data.WorldCatalog
import com.example.engine.DiplomacyEngine
import com.example.engine.DiplomaticPactRequest
import com.example.engine.LegacyAndPoliticsEngine
import com.example.engine.NegotiationDeal
import com.example.model.*
import org.junit.Assert.*
import org.junit.Test

class DiplomacyPoliticsLegacyTest {

    private fun royalCampaign(): CampaignState {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "dip_test",
            campaignName = "Crown of Calradia",
            heroName = "Aurelian",
            culture = CultureId.EMPIRE,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.CROWN,
            bannerColorHex = 0xFF7B2B2BL,
            isFemale = false,
            startingAge = 24
        )
        val myFacId = "fac_player_test"
        val myFac = Faction(
            id = myFacId,
            name = "House Aurelian",
            culture = CultureId.EMPIRE,
            colorHex = 0xFF7B2B2BL,
            rulerName = "Aurelian",
            sigil = BannerSigil.CROWN,
            treasury = 15000,
            warsWith = listOf("fac_khuzaar")
        )
        val updatedFactions = base.factions.map { f ->
            if (f.id == "fac_khuzaar") f.copy(warsWith = (f.warsWith + myFacId).distinct(), warExhaustion = 65)
            else f
        } + myFac

        return base.copy(
            playerGold = 25000,
            factions = updatedFactions,
            hero = base.hero.copy(fame = 400, charisma = 7),
            clan = base.clan.copy(
                clanFounded = true,
                tier = 4,
                influence = 150,
                allegianceFactionId = myFacId,
                allegianceType = AllegianceType.RULER,
                diplomaticCredibility = 80,
                relationWithFactions = mapOf("fac_khuzaar" to 5, "fac_vlandir" to 30)
            )
        )
    }

    @Test
    fun prisonerExchangeBonusOnlyCountsActuallyFreedCaptives() {
        val state = royalCampaign().copy(capturedLords = emptyList())
        val deal = NegotiationDeal(
            pactRequest = DiplomaticPactRequest.PEACE,
            offeredGold = 12000,
            offeredPrisonerCount = 10 // Fake request with zero captives held
        )
        val eval = DiplomacyEngine.evaluateNegotiationDeal(state, "fac_khuzaar", deal)
        assertTrue(eval.accepted)

        val outcome = DiplomacyEngine.executeNegotiationDeal(state, "fac_khuzaar", deal)
        assertTrue(outcome.success)
        val relAfter = outcome.state.clan.relationWithFactions["fac_khuzaar"] ?: 0
        // Base relation 5 + peace delta 14 = 19 (NOT 19 + 60 = 79!)
        assertEquals("Must not grant phantom prisoner-release relation bonus", 19, relAfter)
    }

    @Test
    fun peaceAndTradeTreatiesUpdateStanceAndWarLists() {
        val state = royalCampaign()
        assertEquals(DiplomaticStance.WAR, DiplomacyEngine.getStance(state, "fac_player_test", "fac_khuzaar"))

        val peaceDeal = NegotiationDeal(pactRequest = DiplomaticPactRequest.PEACE, offeredGold = 8000)
        val peace = DiplomacyEngine.executeNegotiationDeal(state, "fac_khuzaar", peaceDeal)
        assertTrue(peace.success)
        assertEquals(DiplomaticStance.NON_AGGRESSION, DiplomacyEngine.getStance(peace.state, "fac_player_test", "fac_khuzaar"))
        assertFalse(peace.state.factions.first { it.id == "fac_player_test" }.warsWith.contains("fac_khuzaar"))

        val tradeDeal = NegotiationDeal(pactRequest = DiplomaticPactRequest.TRADE_PACT, offeredGold = 4000)
        val trade = DiplomacyEngine.executeNegotiationDeal(peace.state, "fac_vlandir", tradeDeal)
        assertTrue(trade.success)
        assertEquals(DiplomaticStance.TRADE_PACT, DiplomacyEngine.getStance(trade.state, "fac_player_test", "fac_vlandir"))
    }

    @Test
    fun giftNobleIncreasesFavorAndRejectsInsufficientGold() {
        val state = royalCampaign()
        val noble = state.nobles.first { it.alive && !it.isRuler }

        val fail = LegacyAndPoliticsEngine.giftNoble(state.copy(playerGold = 10), noble.id, 500)
        assertFalse(fail.success)

        val ok = LegacyAndPoliticsEngine.giftNoble(state, noble.id, 500)
        assertTrue(ok.success)
        val updatedNoble = ok.state.nobles.first { it.id == noble.id }
        assertTrue(updatedNoble.favorWithPlayer > noble.favorWithPlayer)
        assertEquals(state.playerGold - 500, ok.state.playerGold)
    }

    @Test
    fun marriageReadinessGatesUnprovenWandererAndAllowsRenownedHero() {
        val unproven = WorldCatalog.createInitialCampaign(
            saveId = "marry_gate",
            campaignName = "Wanderer",
            heroName = "Leo",
            culture = CultureId.VLANDIR,
            background = HeroBackground.STEPPE_OUTRIDER,
            sigil = BannerSigil.AXE,
            bannerColorHex = 0xFF3F5B78L
        ).let {
            it.copy(
                hero = it.hero.copy(fame = 10),
                clan = it.clan.copy(clanFounded = false, tier = 0)
            )
        }
        val target = unproven.nobles.first { it.alive && it.isFemale && it.spouseNobleId == null && it.age >= 18 }
        val gate = LegacyAndPoliticsEngine.evaluateMarriageReadiness(unproven, target.copy(favorWithPlayer = 0), null)
        assertFalse(gate.allowed)
        assertTrue(gate.refusalLine.isNotBlank())

        val renowned = royalCampaign()
        val okGate = LegacyAndPoliticsEngine.evaluateMarriageReadiness(renowned, target, null)
        assertTrue(okGate.allowed)
    }

    @Test
    fun weeklyPregnancyCheckAndNobleDeathTriggerWidowhoodAndSuccession() {
        val state = royalCampaign()
        val spouse = HeirMember(
            id = "heir_spouse_test",
            name = "Helena",
            relation = "Spouse",
            culture = CultureId.EMPIRE,
            age = 24,
            isFemale = true
        )
        val married = state.copy(
            day = 20,
            clan = state.clan.copy(spouse = spouse, marriageDay = 10, lastPregnancyRollDay = 10)
        )
        val conceived = LegacyAndPoliticsEngine.processWeeklyPregnancyCheck(married, forcedRoll = 0)
        assertTrue(conceived.clan.spousePregnant)
        assertTrue(conceived.clan.pregnancyDueDay > conceived.day)

        val ruler = state.nobles.first { it.alive && it.isRuler && it.factionId == "fac_khuzaar" }
        val afterDeath = LegacyAndPoliticsEngine.resolveNobleDeathOrExecution(
            state = state,
            victimNobleId = ruler.id,
            reasonSummary = "Slain in combat",
            isExecution = false
        )
        assertFalse(afterDeath.nobles.first { it.id == ruler.id }.alive)
        val newRuler = afterDeath.factions.first { it.id == "fac_khuzaar" }.rulerName
        assertNotEquals("New ruler should be elected after sovereign dies", ruler.name, newRuler)
    }
}
