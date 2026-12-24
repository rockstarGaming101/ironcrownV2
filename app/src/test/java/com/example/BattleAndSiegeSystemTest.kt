package com.example

import com.example.data.WorldCatalog
import com.example.engine.BattleEngine
import com.example.engine.CampaignEngine
import com.example.model.*
import org.junit.Assert.*
import org.junit.Test

class BattleAndSiegeSystemTest {

    private fun baseCampaign(): CampaignState =
        WorldCatalog.createInitialCampaign(
            saveId = "battle_sys_test",
            campaignName = "Warband",
            heroName = "Aldric",
            culture = CultureId.VLANDIR,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.LION,
            bannerColorHex = 0xFF8C2424L
        ).copy(
            playerTroops = listOf(
                PartyTroopStack("vla_footman", 10),
                PartyTroopStack("vla_crossbowman", 6),
                PartyTroopStack("vla_knight", 4)
            )
        )

    private fun fieldBriefing(biome: BattleBiome, seed: Int = 42): BattleBriefing =
        BattleBriefing(
            battleType = BattleType.FIELD_BATTLE,
            enemyName = "Steppe Raiders",
            enemyPartyId = "enemy_1",
            settlementId = null,
            enemyFactionId = "fac_khuzaar",
            enemyTroops = listOf(
                PartyTroopStack("khu_nomad", 8),
                PartyTroopStack("khu_horse_archer", 5)
            ),
            enemyTotalPower = 180,
            playerTotalPower = 260,
            biome = biome,
            terrainSeed = seed
        )

    @Test
    fun pausedBattleAndInvalidDtFreezeSimulationCompletely() {
        val campaign = baseCampaign()
        var battle = BattleEngine.createBattle(campaign, fieldBriefing(BattleBiome.PLAINS))
            .copy(isDeploymentPhase = false, isPaused = true)
        val snapshot = battle.units.map { it.x to it.y }

        val afterPaused = BattleEngine.stepBattle(battle, 0.033f)
        assertEquals(snapshot, afterPaused.units.map { it.x to it.y })
        assertEquals(battle.elapsedSeconds, afterPaused.elapsedSeconds, 0f)

        val unpaused = battle.copy(isPaused = false)
        assertEquals(unpaused, BattleEngine.stepBattle(unpaused, Float.NaN))
        assertEquals(unpaused, BattleEngine.stepBattle(unpaused, -0.5f))
        assertEquals(unpaused, BattleEngine.stepBattle(unpaused, 0f))
    }

    @Test
    fun dynamicBiomeMapsGenerateDistinctBattlefieldsForDifferentBiomesAndSeeds() {
        val campaign = baseCampaign()
        val plains = BattleEngine.createBattle(campaign, fieldBriefing(BattleBiome.PLAINS, seed = 101))
        val forest = BattleEngine.createBattle(campaign, fieldBriefing(BattleBiome.FOREST, seed = 101))
        val desert = BattleEngine.createBattle(campaign, fieldBriefing(BattleBiome.DESERT, seed = 202))
        val snow = BattleEngine.createBattle(campaign, fieldBriefing(BattleBiome.SNOW_TUNDRA, seed = 303))

        assertEquals(BattleBiome.PLAINS, plains.biome)
        assertEquals(BattleBiome.FOREST, forest.biome)
        assertEquals(BattleBiome.DESERT, desert.biome)
        assertEquals(BattleBiome.SNOW_TUNDRA, snow.biome)

        // Forest and other biomes should produce distinct obstacle/terrain layouts
        assertNotEquals(
            forest.obstacles.map { Triple(it.kind, it.x.toInt(), it.y.toInt()) },
            desert.obstacles.map { Triple(it.kind, it.x.toInt(), it.y.toInt()) }
        )
        assertTrue("Forest glade should contain trees", forest.obstacles.any { it.kind == ObstacleKind.TREE })
    }

    @Test
    fun tacticalPresetsAndOrdersReassignFormationsCorrectly() {
        val campaign = baseCampaign()
        val initial = BattleEngine.createBattle(campaign, fieldBriefing(BattleBiome.HIGHLANDS))
        assertTrue(initial.isDeploymentPhase)

        val hammer = BattleEngine.applyTacticalPreset(initial, TacticalPreset.HAMMER_AND_ANVIL)
        assertEquals(FormationOrder.FLANK_RIGHT, hammer.orders[TroopFormation.CAVALRY])
        assertEquals(FormationOrder.SHIELD_WALL, hammer.orders[TroopFormation.INFANTRY])

        val deployed = BattleEngine.deployFormationAt(hammer, FormationSelection.ARCHERS, 900f, 600f)
        assertEquals(FormationOrder.HOLD_POSITION, deployed.orders[TroopFormation.ARCHERS])
        assertEquals(900f, deployed.holdPoints[TroopFormation.ARCHERS]?.first ?: -1f, 0.1f)
    }

    @Test
    fun siegeAssaultAndDefenseInitializeWallsGateAndEngines() {
        val campaign = baseCampaign()
        val town = campaign.settlements.first { it.type == SettlementType.TOWN }

        val assaultBriefing = BattleBriefing(
            battleType = BattleType.SIEGE_ASSAULT,
            enemyName = town.name,
            enemyPartyId = null,
            settlementId = town.id,
            enemyFactionId = town.factionId,
            enemyTroops = listOf(PartyTroopStack("emp_infantry", 12), PartyTroopStack("emp_archer", 6)),
            enemyTotalPower = 200,
            playerTotalPower = 260
        )
        val assault = BattleEngine.createBattle(campaign, assaultBriefing)
        val gate = assault.siegeGate
        assertNotNull(gate)
        assertTrue(assault.obstacles.any { it.kind == ObstacleKind.CASTLE_WALL })
        assertTrue(gate!!.maxHp > 0f)
        assertTrue(gate.batteringRamMaxHp > 0f)
        assertFalse(gate.isBreached)

        val defense = BattleEngine.createBattle(campaign, assaultBriefing.copy(battleType = BattleType.SIEGE_DEFENSE))
        assertNotNull(defense.siegeGate)
        val activeDefense = defense.copy(isDeploymentPhase = false)
        val stepped = BattleEngine.stepBattle(activeDefense, 0.03f)
        assertTrue(stepped.units.all { it.x.isFinite() && it.y.isFinite() && it.hp.isFinite() })
    }

    @Test
    fun battleResolvesCleanlyWithValidResultAndAppliesPostBattleState() {
        val campaign = baseCampaign()
        var battle = BattleEngine.createBattle(campaign, fieldBriefing(BattleBiome.STEPPE))
            .copy(
                isDeploymentPhase = false,
                orders = TroopFormation.entries.associateWith { FormationOrder.CHARGE }
            )

        battle = BattleEngine.triggerRallyHorn(battle)
        assertTrue(battle.rallyActiveTimer > 0f)

        var ticks = 0
        while (!battle.isFinished && ticks < 1200) {
            battle = BattleEngine.stepBattle(battle, 0.04f)
            ticks++
        }
        assertTrue("Expected finite coordinates throughout combat", battle.units.all { it.x.isFinite() && it.y.isFinite() })

        val result = BattleEngine.buildResultFromBattle(campaign, battle)
        assertEquals(BattleType.FIELD_BATTLE, result.battleType)
        assertTrue(result.lootGold >= 0)
        assertTrue(result.heroXpGained >= 0)

        val postCampaign = CampaignEngine.applyBattleResult(campaign, result)
        assertTrue(postCampaign.playerGold >= 0)
        if (result.victory) {
            assertTrue(postCampaign.playerGold >= campaign.playerGold)
        }
    }

    @Test
    fun tournamentArenaCreatesFourTeamFreeForAllAndScalesRounds() {
        val campaign = baseCampaign()
        val town = campaign.settlements.first { it.type == SettlementType.TOWN }

        val r1 = TournamentSession(town.id, town.name, round = 1, loadout = TournamentLoadout.SWORD_AND_SHIELD)
        val b1 = BattleEngine.createTournamentRoundBattle(campaign, r1)
        assertEquals(BattleType.TOURNAMENT, b1.battleType)
        assertTrue("Round 1 should spawn multiple rival teams", b1.units.map { it.teamId }.distinct().size >= 3)

        val r3 = r1.copy(round = 3)
        val b3 = BattleEngine.createTournamentRoundBattle(campaign, r3)
        assertEquals(2, b3.units.size)
        assertEquals(2, b3.units.map { it.teamId }.distinct().size)
    }
}
