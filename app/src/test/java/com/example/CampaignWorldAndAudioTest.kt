package com.example

import com.example.audio.MusicMode
import com.example.audio.SoundManager
import com.example.data.CalradiaNavGraph
import com.example.data.WorldCatalog
import com.example.engine.CampaignEngine
import com.example.model.*
import org.junit.Assert.*
import org.junit.Test

class CampaignWorldAndAudioTest {

    private fun baseCampaign(): CampaignState =
        WorldCatalog.createInitialCampaign(
            saveId = "world_audio_test",
            campaignName = "Realm",
            heroName = "Soren",
            culture = CultureId.EMPIRE,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.DRAGON,
            bannerColorHex = 0xFF7B2B2BL
        )

    @Test
    fun campaignTimeIgnoresInvalidDeltaAndRespectsPauseAndSettlementWait() {
        val state = baseCampaign().copy(isPaused = false, timeSpeed = 1)
        assertEquals(state.hourOfDay, CampaignEngine.stepCampaign(state, 0f).state.hourOfDay, 0f)
        assertEquals(state.hourOfDay, CampaignEngine.stepCampaign(state, -5f).state.hourOfDay, 0f)
        assertEquals(state.hourOfDay, CampaignEngine.stepCampaign(state, Float.NaN).state.hourOfDay, 0f)

        val paused = state.copy(isPaused = true)
        assertEquals(paused.hourOfDay, CampaignEngine.stepCampaign(paused, 10f).state.hourOfDay, 0f)

        // Bannerlord-paced day/night cycle: 10 real seconds at 1x advances 1.4 in-game hours (NOT a full day)
        val stepped = CampaignEngine.stepCampaign(state, 10f).state
        val hourDelta = stepped.hourOfDay - state.hourOfDay + (stepped.day - state.day) * 24f
        assertTrue("Expected slow atmospheric day/night cycle (~1.4h per 10s), got $hourDelta", hourDelta in 1.0f..2.0f)

        // Waiting in settlement freezes player travel coordinates while time passes when unpaused
        val town = state.settlements.first { it.type == SettlementType.TOWN }
        val waiting = state.copy(
            waitingInSettlementId = town.id,
            playerX = town.x,
            playerY = town.y,
            targetX = town.x + 400f,
            targetY = town.y + 400f
        )
        val afterWait = CampaignEngine.stepCampaign(waiting, 5f).state
        assertEquals(town.x, afterWait.playerX, 0.01f)
        assertEquals(town.y, afterWait.playerY, 0.01f)
    }

    @Test
    fun landNavigationKeepsTownRoutesOnWalkableLand() {
        val state = baseCampaign()
        val towns = state.settlements.filter { it.type == SettlementType.TOWN }.take(4)
        for (i in 0 until towns.size - 1) {
            val a = towns[i]
            val b = towns[i + 1]
            val route = CalradiaNavGraph.findLandRoute(a.x, a.y, b.x, b.y)
            assertTrue("Expected non-empty route from ${a.name} to ${b.name}", route.isNotEmpty())
            assertTrue(
                "All waypoints from ${a.name} to ${b.name} must stay on walkable land or bridges",
                route.all { CalradiaNavGraph.isWalkableLand(it.x, it.y) || CalradiaNavGraph.isPointOnBridge(it.x, it.y) }
            )
        }
    }

    @Test
    fun troopPromotionDeductsGoldAndXpAndPreservesTotalCount() {
        val base = baseCampaign()
        val recruit = WorldCatalog.troops.getValue("emp_recruit")
        val targetId = recruit.upgradeOptions.first()
        val state = base.copy(
            playerGold = 1000,
            playerTroops = listOf(PartyTroopStack("emp_recruit", healthyCount = 5, xpPool = recruit.xpToUpgrade * 3))
        )

        val promoted = CampaignEngine.promoteTroop(state, "emp_recruit", targetId, count = 2)
        assertEquals(5, CampaignEngine.totalHealthySize(promoted.playerTroops))
        assertEquals(3, promoted.playerTroops.first { it.troopId == "emp_recruit" }.healthyCount)
        assertEquals(2, promoted.playerTroops.first { it.troopId == targetId }.healthyCount)
        assertEquals(1000 - recruit.upgradeCost * 2, promoted.playerGold)
    }

    @Test
    fun treasuryTransfersValidateBalancesAndRulerPermissions() {
        val state = baseCampaign().copy(
            playerGold = 2000,
            clan = baseCampaign().clan.copy(clanTreasury = 500)
        )
        val (deposited, _) = CampaignEngine.transferClanTreasury(state, toClan = true, amount = 800)
        assertEquals(1200, deposited.playerGold)
        assertEquals(1300, deposited.clan.clanTreasury)

        val (badWithdraw, _) = CampaignEngine.transferClanTreasury(deposited, toClan = false, amount = 5000)
        assertEquals(1300, badWithdraw.clan.clanTreasury)

        val (negAttempt, _) = CampaignEngine.transferClanTreasury(deposited, toClan = true, amount = -200)
        assertEquals(1200, negAttempt.playerGold)
    }

    @Test
    fun musicModeSwitchesBetweenCampaignAndSettlementWithoutOverridingTitleOrBattle() {
        // Pure JVM check (no MediaPlayer created since appContext is null)
        SoundManager.isMuted = true
        SoundManager.isInsideSettlement = false
        SoundManager.setMusicMode(MusicMode.TITLE)
        assertEquals(MusicMode.TITLE, SoundManager.desiredMode)

        // Entering settlement while on TITLE screen keeps TITLE music
        SoundManager.isInsideSettlement = true
        assertEquals(MusicMode.TITLE, SoundManager.desiredMode)

        // Switching to CAMPAIGN while inside a settlement resolves to SETTLEMENT tavern track
        SoundManager.setMusicMode(MusicMode.CAMPAIGN)
        assertEquals(MusicMode.SETTLEMENT, SoundManager.desiredMode)

        // Leaving settlement switches SETTLEMENT back to CAMPAIGN
        SoundManager.isInsideSettlement = false
        assertEquals(MusicMode.CAMPAIGN, SoundManager.desiredMode)

        // Entering settlement while on CAMPAIGN switches to SETTLEMENT
        SoundManager.isInsideSettlement = true
        assertEquals(MusicMode.SETTLEMENT, SoundManager.desiredMode)

        // BATTLE overrides SETTLEMENT
        SoundManager.setMusicMode(MusicMode.BATTLE)
        assertEquals(MusicMode.BATTLE, SoundManager.desiredMode)

        // Reset clean state
        SoundManager.isInsideSettlement = false
        SoundManager.setMusicMode(MusicMode.NONE)
    }
}
