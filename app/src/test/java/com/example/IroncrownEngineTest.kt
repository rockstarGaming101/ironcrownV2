package com.example

import com.example.data.CalradiaNavGraph
import com.example.data.SmithingAndWorkshopCatalog
import com.example.data.WorldCatalog
import com.example.engine.BattleEngine
import com.example.engine.CampaignEngine
import com.example.engine.CommanderAndPrisonerEngine
import com.example.engine.DiplomacyEngine
import com.example.engine.EconomyEngine
import com.example.engine.LegacyAndPoliticsEngine
import com.example.engine.QuestAndStoryEngine
import com.example.engine.SmithingEngine
import com.example.engine.WorkshopAndCaravanEngine
import com.example.model.*
import org.junit.Assert.*
import org.junit.Test

class IroncrownEngineTest {

    @Test
    fun initialCampaignAndEconomyWorkCorrectly() {
        val state = WorldCatalog.createInitialCampaign(
            saveId = "test_save",
            campaignName = "Test Chronicle",
            heroName = "Ragnar",
            culture = CultureId.STYRGJA,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.AXE,
            bannerColorHex = 0xFF538E9B
        )
        assertTrue(state.settlements.size >= 220)
        assertTrue(state.factions.size == 6)
        val ids = state.settlements.map { it.id }.toSet()
        assertEquals(state.settlements.size, ids.size)
        val villages = state.settlements.filter { it.type == SettlementType.VILLAGE }
        assertTrue(villages.all { it.boundTownId != null && it.boundTownId in ids })
        assertTrue(state.worldParties.isNotEmpty())
        assertTrue(CampaignEngine.totalHealthySize(state.playerTroops) == 16)

        val town = state.settlements.first { it.type == SettlementType.TOWN }
        val grainEntry = town.market[TradeGoodId.GRAIN.name]!!
        val buy = EconomyEngine.calculateBuyPrice(grainEntry, state.hero.trade, state.hero.culture, 0)
        val sell = EconomyEngine.calculateSellPrice(grainEntry, state.hero.trade, state.hero.culture, 0)
        assertTrue(buy >= sell)
    }

    @Test
    fun battleEngineStepsAndProducesValidResult() {
        val state = WorldCatalog.createInitialCampaign(
            saveId = "test_battle",
            campaignName = "Battle Chronicle",
            heroName = "Valen",
            culture = CultureId.VLANDIR,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.LION,
            bannerColorHex = 0xFFB23A36
        )
        val bandits = state.worldParties.first { it.type == WorldPartyType.BANDIT }
        val briefing = BattleBriefing(
            battleType = BattleType.BANDIT_AMBUSH,
            enemyName = bandits.name,
            enemyPartyId = bandits.id,
            settlementId = null,
            enemyFactionId = null,
            enemyTroops = bandits.troops,
            enemyTotalPower = CampaignEngine.calculatePartyPower(bandits.troops),
            playerTotalPower = CampaignEngine.calculatePartyPower(state.playerTroops)
        )

        var battle = BattleEngine.createBattle(state, briefing)
        assertTrue(battle.isDeploymentPhase)
        assertTrue(battle.playerAliveCount > 0)
        assertTrue(battle.enemyAliveCount > 0)

        // While in deployment phase, simulation stays paused and presets/repositioning work
        val presetBattle = BattleEngine.applyTacticalPreset(battle, TacticalPreset.HORSE_ARCHER_FLANK)
        assertEquals(FormationOrder.FLANK_RIGHT, presetBattle.orders[TroopFormation.HORSE_ARCHERS])
        assertEquals(FormationOrder.FLANK_LEFT, presetBattle.orders[TroopFormation.CAVALRY])
        val positioned = BattleEngine.deployFormationAt(presetBattle, FormationSelection.INFANTRY, 820f, 640f)
        assertEquals(820f, positioned.holdPoints[TroopFormation.INFANTRY]?.first ?: 0f, 0.1f)
        assertEquals(0f, BattleEngine.stepBattle(positioned, 0.033f).elapsedSeconds, 0.001f)

        // Begin live battle after deployment
        battle = positioned.copy(isDeploymentPhase = false)
        battle = BattleEngine.triggerRallyHorn(battle)
        battle = BattleEngine.triggerPlayerAttack(battle)
        repeat(60) {
            battle = BattleEngine.stepBattle(battle, 0.033f)
        }
        assertTrue(battle.elapsedSeconds > 1.5f)

        val result = BattleEngine.buildResultFromBattle(state, battle.copy(isFinished = true, playerWon = true))
        val updated = CampaignEngine.applyBattleResult(state, result)
        assertTrue(updated.playerGold >= state.playerGold)
        assertTrue(updated.clan.renown >= state.clan.renown)
    }

    @Test
    fun diplomacyAndFameCharismaWorkCorrectly() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_diplo",
            campaignName = "Diplomacy Chronicle",
            heroName = "Aurelia",
            culture = CultureId.EMPIRE,
            background = HeroBackground.MERCHANT_CARAVANER,
            sigil = BannerSigil.CROWN,
            bannerColorHex = 0xFF7B2CBF
        )
        val targetFac = base.factions.first { it.id != "empire" }
        val giftOut = DiplomacyEngine.sendGift(base, targetFac.id, 300)
        assertTrue(giftOut.success)
        assertEquals(base.playerGold - 300, giftOut.state.playerGold)
        assertTrue((giftOut.state.clan.relationWithFactions[targetFac.id] ?: 0) > 0)
        assertTrue(giftOut.state.hero.fame > base.hero.fame)

        // Proclaim kingdom & enact policy & declare war
        val sovereign = giftOut.state.copy(
            factions = giftOut.state.factions + Faction(
                id = "player_kingdom",
                name = "Kingdom of Aurelia",
                culture = CultureId.EMPIRE,
                colorHex = 0xFF7B2CBF,
                rulerName = "Aurelia",
                sigil = BannerSigil.CROWN,
                treasury = 5000
            ),
            clan = giftOut.state.clan.copy(
                allegianceType = AllegianceType.RULER,
                allegianceFactionId = "player_kingdom",
                influence = 100
            )
        )
        val policyOut = DiplomacyEngine.toggleKingdomPolicy(sovereign, KingdomPolicy.FEUDAL_LEVIES)
        assertTrue(policyOut.success)
        assertTrue(CampaignEngine.calculatePartyLimit(policyOut.state) > CampaignEngine.calculatePartyLimit(sovereign))

        val warOut = DiplomacyEngine.declareWar(policyOut.state, targetFac.id)
        assertTrue(warOut.success)
        assertEquals(DiplomaticStance.WAR, DiplomacyEngine.getStance(warOut.state, "player_kingdom", targetFac.id))

        assertEquals("Unknown Wanderer", CampaignEngine.fameRankTitle(10))
        assertEquals("Living Sovereign", CampaignEngine.fameRankTitle(1300))
    }

    @Test
    fun tournamentRoundsScaleProperly() {
        val state = WorldCatalog.createInitialCampaign(
            saveId = "test_tourney",
            campaignName = "Arena Chronicle",
            heroName = "Cael",
            culture = CultureId.BATTANIA,
            background = HeroBackground.STEPPE_OUTRIDER,
            sigil = BannerSigil.STAG,
            bannerColorHex = 0xFF2D6A4F
        )
        val r1 = BattleEngine.createTournamentRoundBattle(
            state,
            TournamentSession(townId = "t1", townName = "Ocs Hall", round = 1, loadout = TournamentLoadout.SWORD_AND_SHIELD)
        )
        assertEquals(2, r1.playerAliveCount)
        assertEquals(4, r1.enemyAliveCount)

        val r3 = BattleEngine.createTournamentRoundBattle(
            state,
            TournamentSession(townId = "t1", townName = "Ocs Hall", round = 3, loadout = TournamentLoadout.DANE_GREATAXE)
        )
        assertEquals(1, r3.playerAliveCount)
        assertEquals(1, r3.enemyAliveCount)
    }

    @Test
    fun mapMovementAndCaravanInteractionsWorkCorrectly() {
        val state = WorldCatalog.createInitialCampaign(
            saveId = "test_map",
            campaignName = "Map Chronicle",
            heroName = "Bryn",
            culture = CultureId.VLANDIR,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.LION,
            bannerColorHex = 0xFFB23A36
        )
        val marching = state.copy(
            isPaused = false,
            targetX = state.playerX + 180f,
            targetY = state.playerY + 120f
        )
        val stepped = CampaignEngine.stepCampaign(marching, 0.2f).state
        assertTrue(stepped.playerX > state.playerX)
        assertTrue(stepped.playerY > state.playerY)

        val caravan = state.worldParties.first { it.type == WorldPartyType.CARAVAN }
        val hostile = CampaignEngine.applyHostileActOnFaction(state, caravan.factionId, "Raided ${caravan.name}")
        assertTrue((hostile.clan.relationWithFactions[caravan.factionId] ?: 0) < 0)
    }

    @Test
    fun landNavigationAndBridgesAvoidOpenSea() {
        // Perassic Sea center should NOT be walkable
        assertFalse(CalradiaNavGraph.isWalkableLand(1600f, 1575f))

        // Ortysia-Quyaz Causeway midpoint MUST be walkable
        val quyazBridge = CalradiaNavGraph.bridges.first { it.id == "br_quyaz_strait" }
        val midX = (quyazBridge.x1 + quyazBridge.x2) / 2f
        val midY = (quyazBridge.y1 + quyazBridge.y2) / 2f
        assertTrue(CalradiaNavGraph.isWalkableLand(midX, midY))

        // Route between Ortysia and Quyaz must stay on land/bridges (crossing via bridge)
        val route = CalradiaNavGraph.findLandRoute(1075f, 1405f, 1145f, 1815f)
        assertTrue(route.size >= 3)
        assertTrue(route.all { wp -> CalradiaNavGraph.isWalkableLand(wp.x, wp.y) })
    }

    @Test
    fun commandersDispatchRecallCaptainAndPrisonerRansomExecuteWork() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_cmd",
            campaignName = "Warlord Chronicle",
            heroName = "Kaelen",
            culture = CultureId.EMPIRE,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.CROWN,
            bannerColorHex = 0xFF7B2CBF
        ).copy(
            playerGold = 6000,
            playerTroops = listOf(
                PartyTroopStack("emp_infantry", healthyCount = 16),
                PartyTroopStack("emp_archer", healthyCount = 8)
            )
        )
        val withCmd = base.copy(clan = base.clan.copy(companionIds = listOf("cmp_aldric")))

        // 1. Formation Captain boosts battle stats
        val capOut = CommanderAndPrisonerEngine.assignFormationCaptain(withCmd, "cmp_aldric", TroopFormation.INFANTRY)
        assertTrue(capOut.success)
        assertEquals(TroopFormation.INFANTRY, capOut.state.commanderRoles["cmp_aldric"])

        val bandits = capOut.state.worldParties.first { it.type == WorldPartyType.BANDIT }
        val briefing = BattleBriefing(
            battleType = BattleType.BANDIT_AMBUSH,
            enemyName = bandits.name,
            enemyPartyId = bandits.id,
            settlementId = null,
            enemyFactionId = null,
            enemyTroops = bandits.troops,
            enemyTotalPower = 100,
            playerTotalPower = 200
        )
        val baseBattle = BattleEngine.createBattle(withCmd, briefing)
        val capBattle = BattleEngine.createBattle(capOut.state, briefing)
        val baseInfAtk = baseBattle.units.first { it.isPlayerTeam && !it.isHero && !it.isCompanion && it.formation == TroopFormation.INFANTRY }.attack
        val capInfAtk = capBattle.units.first { it.isPlayerTeam && !it.isHero && !it.isCompanion && it.formation == TroopFormation.INFANTRY }.attack
        assertTrue(capInfAtk > baseInfAtk)

        // 2. Dispatch & Recall Commander Warband
        val dispOut = CommanderAndPrisonerEngine.dispatchCommanderParty(capOut.state, "cmp_aldric", transferCount = 10)
        assertTrue(dispOut.success)
        val cmdPartyId = dispOut.state.dispatchedCommanders["cmp_aldric"]
        assertNotNull(cmdPartyId)
        val spawned = dispOut.state.worldParties.first { it.id == cmdPartyId }
        assertEquals(WorldPartyType.COMMANDER, spawned.type)
        assertTrue(CalradiaNavGraph.isWalkableLand(spawned.x, spawned.y))
        assertEquals(14, CampaignEngine.totalHealthySize(dispOut.state.playerTroops))

        val recOut = CommanderAndPrisonerEngine.recallCommanderParty(dispOut.state, "cmp_aldric")
        assertTrue(recOut.success)
        assertFalse(recOut.state.dispatchedCommanders.containsKey("cmp_aldric"))
        assertEquals(24, CampaignEngine.totalHealthySize(recOut.state.playerTroops))

        // 3. Captive Lord Ransom, Release, and Execution
        val targetLord = base.worldParties.first { it.type == WorldPartyType.LORD }
        val prisoner1 = CapturedLord(
            id = "cap_1",
            sourcePartyId = targetLord.id,
            name = targetLord.name,
            factionId = targetLord.factionId,
            culture = targetLord.homeCulture ?: CultureId.VLANDIR,
            level = 6,
            ransomValue = 900,
            capturedDay = 2
        )
        val prisoner2 = prisoner1.copy(id = "cap_2", name = "Lord Vaelen")
        val prisoner3 = prisoner1.copy(id = "cap_3", name = "Lady Meris")
        val withPrisoners = recOut.state.copy(capturedLords = listOf(prisoner1, prisoner2, prisoner3))

        val ransomOut = CommanderAndPrisonerEngine.ransomCapturedLord(withPrisoners, "cap_1")
        assertTrue(ransomOut.success)
        assertTrue(ransomOut.state.playerGold > withPrisoners.playerGold)
        assertEquals(2, ransomOut.state.capturedLords.size)

        val releaseOut = CommanderAndPrisonerEngine.releaseCapturedLord(ransomOut.state, "cap_3")
        assertTrue(releaseOut.success)
        assertTrue(releaseOut.state.hero.fame > ransomOut.state.hero.fame)
        assertEquals(1, releaseOut.state.capturedLords.size)

        val execOut = CommanderAndPrisonerEngine.executeCapturedLord(releaseOut.state, "cap_2")
        assertTrue(execOut.success)
        assertTrue(execOut.state.capturedLords.isEmpty())
        assertEquals(withPrisoners.dread + 20, execOut.state.dread)
        assertTrue("Lord Vaelen" in execOut.state.executedLords)
        val affectedFac = execOut.state.factions.first { it.id == targetLord.factionId }
        assertTrue(affectedFac.warExhaustion >= 20)
    }

    @Test
    fun battlePowerStrikeGeneratesParticlesDamagePopsAndCooldown() {
        val state = WorldCatalog.createInitialCampaign(
            saveId = "test_power",
            campaignName = "Power Chronicle",
            heroName = "Torin",
            culture = CultureId.STYRGJA,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.AXE,
            bannerColorHex = 0xFF538E9B
        )
        val bandits = state.worldParties.first { it.type == WorldPartyType.BANDIT }
        val briefing = BattleBriefing(
            battleType = BattleType.BANDIT_AMBUSH,
            enemyName = bandits.name,
            enemyPartyId = bandits.id,
            settlementId = null,
            enemyFactionId = null,
            enemyTroops = bandits.troops,
            enemyTotalPower = 80,
            playerTotalPower = 150
        )
        var battle = BattleEngine.createBattle(state, briefing).copy(isDeploymentPhase = false)
        // Move hero right next to an enemy unit to guarantee AoE hit
        val hero = battle.heroUnit!!
        val foe = battle.units.first { !it.isPlayerTeam && it.alive }
        battle = battle.copy(
            units = battle.units.map {
                if (it.id == hero.id) it.copy(x = foe.x, y = foe.y + 24f, facingAngle = (-Math.PI / 2).toFloat()) else it
            }
        )
        val initialFoeHp = foe.hp
        val struck = BattleEngine.triggerPlayerPowerStrike(battle)
        assertTrue(struck.heroSpecialCooldown > 0f)
        assertTrue(struck.screenShakeTimer > 0f)
        assertTrue(struck.particles.isNotEmpty())
        assertTrue(struck.damagePops.isNotEmpty())
        val updatedFoe = struck.units.first { it.id == foe.id }
        assertTrue(!updatedFoe.alive || updatedFoe.hp < initialFoeHp)
    }

    @Test
    fun bannerlordCreationAttributesFocusAndPerksWork() {
        val state = WorldCatalog.createInitialCampaign(
            saveId = "test_rpg",
            campaignName = "RPG Chronicle",
            heroName = "Alaric",
            culture = CultureId.VLANDIR,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.LION,
            bannerColorHex = 0xFFB23A36L,
            stageIds = listOf("fam_retainers", "child_brawn", "youth_squire", "adult_commander"),
            startingAge = 24,
            isFemale = false
        )
        assertEquals(24, state.hero.age)
        assertTrue(com.example.engine.BannerlordProgressionEngine.attributeValue(state.hero, BannerAttribute.VIGOR) >= 4)
        assertTrue(com.example.engine.BannerlordProgressionEngine.focusLevel(state.hero, BannerSkill.ONE_HANDED) >= 1)

        val boostedAttr = com.example.engine.BannerlordProgressionEngine.investAttribute(state, BannerAttribute.SOCIAL)
        assertEquals(
            com.example.engine.BannerlordProgressionEngine.attributeValue(state.hero, BannerAttribute.SOCIAL) + 1,
            com.example.engine.BannerlordProgressionEngine.attributeValue(boostedAttr.hero, BannerAttribute.SOCIAL)
        )

        val trained = com.example.engine.BannerlordProgressionEngine.grantSkillXp(boostedAttr, BannerSkill.ONE_HANDED, 600)
        assertTrue(com.example.engine.BannerlordProgressionEngine.skillLevel(trained.hero, BannerSkill.ONE_HANDED) >= 25)
        val (perked, msg) = com.example.engine.BannerlordProgressionEngine.unlockPerk(trained, "perk_1h_basher")
        assertNotNull(msg)
        assertTrue(com.example.engine.BannerlordProgressionEngine.hasPerk(perked.hero, "perk_1h_basher"))
    }

    @Test
    fun marriageYearlyAgingHeirSuccessionAndRoyalElectionWork() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_legacy",
            campaignName = "Dynasty Chronicle",
            heroName = "Theron",
            culture = CultureId.EMPIRE,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.CROWN,
            bannerColorHex = 0xFF7B4E93L
        ).copy(playerGold = 12000)

        val maiden = base.nobles.first { it.isEligibleForMarriage && it.isFemale }
        var gifted = com.example.engine.LegacyAndPoliticsEngine.giftNoble(base, maiden.id, 1000).state
        // Ensure high favor & charm to verify marriage flow reliably
        gifted = gifted.copy(
            nobles = gifted.nobles.map { if (it.id == maiden.id) it.copy(favorWithPlayer = 80) else it },
            hero = gifted.hero.copy(fame = 600)
        )
        val wed = com.example.engine.LegacyAndPoliticsEngine.proposeMarriage(gifted, maiden.id)
        assertTrue(wed.success)
        assertNotNull(wed.state.clan.spouse)

        // Yearly aging advances age of hero & spouse
        val aged = com.example.engine.LegacyAndPoliticsEngine.processYearlyAgingAndPolitics(wed.state)
        assertEquals(base.hero.age + 1, aged.hero.age)
        assertEquals((wed.state.clan.spouse!!.age) + 1, aged.clan.spouse!!.age)

        // Heir succession restores alive hero
        val fallen = aged.copy(hero = aged.hero.copy(alive = false, deathReason = "Fell defending Ocs Hall"))
        val succeeded = com.example.engine.LegacyAndPoliticsEngine.continueCampaignAsHeir(fallen, null)
        assertTrue(succeeded.success)
        assertTrue(succeeded.state.hero.alive)

        // Royal election allows player to win crown with influence
        val electionState = succeeded.state.copy(
            clan = succeeded.state.clan.copy(allegianceType = AllegianceType.VASSAL, allegianceFactionId = "fac_empire", influence = 120),
            pendingElection = RoyalElectionState(
                factionId = "fac_empire",
                factionName = "Aurelian Empire",
                deceasedRulerName = "Empress Rhagaea",
                candidates = listOf(
                    RoyalElectionCandidate("PLAYER", succeeded.state.hero.name, succeeded.state.clan.clanName, true, 8),
                    RoyalElectionCandidate("nob_fac_empire_lord2", "Duke Orestes", "House Orestes", false, 6)
                )
            )
        )
        val voteOut = com.example.engine.LegacyAndPoliticsEngine.castRoyalElectionVote(electionState, "PLAYER", 60)
        assertTrue(voteOut.success)
        assertNull(voteOut.state.pendingElection)
        assertEquals(AllegianceType.RULER, voteOut.state.clan.allegianceType)
    }

    @Test
    fun storyCluesCargoHaulAnd200CapSiegeDefenseWork() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_200",
            campaignName = "Siege Chronicle",
            heroName = "Varian",
            culture = CultureId.VLANDIR,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.LION,
            bannerColorHex = 0xFFB23A36L
        ).let {
            it.copy(playerTroops = it.playerTroops + PartyTroopStack("vla_levy", healthyCount = 4))
        }
        val empTown = base.settlements.first { it.culture == CultureId.EMPIRE && it.type == SettlementType.TOWN }
        val vlaTown = base.settlements.first { it.culture == CultureId.VLANDIR && it.type == SettlementType.TOWN }
        val styTown = base.settlements.first { it.culture == CultureId.STYRGJA && it.type == SettlementType.TOWN }

        var s = com.example.engine.QuestAndStoryEngine.gatherStoryClueAtSettlement(base, empTown.id).state
        s = com.example.engine.QuestAndStoryEngine.gatherStoryClueAtSettlement(s, vlaTown.id).state
        val storyOut = com.example.engine.QuestAndStoryEngine.gatherStoryClueAtSettlement(s, styTown.id)
        assertTrue(storyOut.success)
        assertTrue(storyOut.state.story.dragonBannerAssembled)
        assertTrue(storyOut.state.story.chapter >= 2)

        // Freight cargo completion on destination arrival
        val freight = com.example.engine.QuestAndStoryEngine.acceptRichSettlementQuest(storyOut.state, empTown.id, QuestType.ESCORT_CARGO)
        assertTrue(freight.success)
        val destId = freight.state.activeQuests.first().destinationSettlementId!!
        val (arrivedState, cargoMsg) = com.example.engine.QuestAndStoryEngine.checkCargoArrival(freight.state, destId)
        assertNotNull(cargoMsg)
        assertTrue(arrivedState.playerGold > freight.state.playerGold)

        // 200-unit cap & reserve queues + SIEGE_DEFENSE
        val massiveCampaign = arrivedState.copy(
            playerTroops = listOf(PartyTroopStack("vla_sergeant", healthyCount = 140))
        )
        val hugeDefenseBriefing = BattleBriefing(
            battleType = BattleType.SIEGE_DEFENSE,
            enemyName = "Aurelian Siege Host",
            enemyPartyId = null,
            settlementId = vlaTown.id,
            enemyFactionId = "fac_empire",
            enemyTroops = listOf(PartyTroopStack("emp_legionary", healthyCount = 150)),
            enemyTotalPower = 2000,
            playerTotalPower = 1900
        )
        val battle = BattleEngine.createBattle(massiveCampaign, hugeDefenseBriefing)
        assertEquals(2400f, battle.arenaWidth, 0.1f)
        assertEquals(1500f, battle.arenaHeight, 0.1f)
        assertTrue(battle.activeFieldUnits <= 200)
        assertTrue(battle.playerReserveQueue.isNotEmpty())
        assertTrue(battle.enemyReserveQueue.isNotEmpty())
        assertNotNull(battle.siegeGate)
    }

    @Test
    fun bannerlordSlowMovementAndNightPenaltyApply() {
        val state = WorldCatalog.createInitialCampaign(
            saveId = "test_pace",
            campaignName = "March Chronicle",
            heroName = "Gavin",
            culture = CultureId.EMPIRE,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.CROWN,
            bannerColorHex = 0xFF7B4E93L
        )
        val dayMarch = state.copy(isPaused = false, hourOfDay = 12f, targetX = state.playerX + 400f, targetY = state.playerY)
        val nightMarch = state.copy(isPaused = false, hourOfDay = 23f, targetX = state.playerX + 400f, targetY = state.playerY)

        val dayMoved = CampaignEngine.stepCampaign(dayMarch, 0.5f).state
        val nightMoved = CampaignEngine.stepCampaign(nightMarch, 0.5f).state

        val dayDist = dayMoved.playerX - state.playerX
        val nightDist = nightMoved.playerX - state.playerX
        assertTrue(dayDist > 0f && dayDist < 30f) // realistic slow Calradian pace
        assertTrue(dayDist > nightDist) // night speed penalty applies cleanly
    }

    @Test
    fun proportional200CapSpawningAndHorseArchersWork() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_ratio",
            campaignName = "Steppe Chronicle",
            heroName = "Temuj",
            culture = CultureId.KHUZAAR,
            background = HeroBackground.STEPPE_OUTRIDER,
            sigil = BannerSigil.DRAGON,
            bannerColorHex = 0xFF3E8C84L
        ).copy(
            playerTroops = listOf(
                PartyTroopStack("khu_raider_ha", healthyCount = 120),
                PartyTroopStack("khu_hunter", healthyCount = 80)
            )
        )
        val briefing = BattleBriefing(
            battleType = BattleType.FIELD_BATTLE,
            enemyName = "Imperial Grand Army",
            enemyPartyId = null,
            settlementId = null,
            enemyFactionId = "fac_empire",
            enemyTroops = listOf(PartyTroopStack("emp_legionary", healthyCount = 400)),
            enemyTotalPower = 3800,
            playerTotalPower = 1900
        )
        val battle = BattleEngine.createBattle(base, briefing)
        assertEquals(200, battle.units.size)
        val playerOnField = battle.units.count { it.isPlayerTeam }
        val enemyOnField = battle.units.count { !it.isPlayerTeam }
        assertTrue("Enemy ($enemyOnField) should outnumber Player ($playerOnField) proportionally", enemyOnField > playerOnField * 1.55f)

        val horseArcher = battle.units.firstOrNull { it.isPlayerTeam && it.formation == TroopFormation.HORSE_ARCHERS }
        assertNotNull(horseArcher)
        assertTrue(horseArcher!!.isMounted)
        assertTrue(horseArcher.isRanged)
        assertTrue(horseArcher.ammo > 0)
    }

    @Test
    fun capturedRulerTriggersElectionAndReleaseBoostsFavor() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_capture_ruler",
            campaignName = "Sovereign Chronicle",
            heroName = "Cassian",
            culture = CultureId.EMPIRE,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.CROWN,
            bannerColorHex = 0xFF7B4E93L
        )
        val enemyFaction = base.factions.first { it.id != "fac_empire" }
        val rulerParty = base.worldParties.firstOrNull {
            it.type == WorldPartyType.LORD && it.factionId == enemyFaction.id &&
                enemyFaction.rulerName.split(" ").last() in it.name
        } ?: base.worldParties.first { it.type == WorldPartyType.LORD && it.factionId == enemyFaction.id }
        val rulerNoble = base.nobles.firstOrNull { it.factionId == enemyFaction.id && it.isRuler }
        val capturedLeader = CapturedLord(
            id = "cap_ruler_test",
            sourcePartyId = rulerParty.id,
            name = rulerNoble?.let { "${it.title} ${it.name}" } ?: enemyFaction.rulerName,
            factionId = enemyFaction.id,
            culture = enemyFaction.culture,
            level = 8,
            ransomValue = 2800,
            capturedDay = base.day
        )

        val winResult = BattleResult(
            victory = true,
            battleType = BattleType.FIELD_BATTLE,
            enemyName = capturedLeader.name,
            enemyPartyId = rulerParty.id,
            settlementId = null,
            enemyFactionId = enemyFaction.id,
            allyKills = 25,
            playerLossesKilled = emptyMap(),
            playerLossesWounded = emptyMap(),
            enemyCapturedPrisoners = emptyList(),
            lootGold = 450,
            lootGoods = emptyMap(),
            renownGained = 25,
            influenceGained = 12,
            heroXpGained = 120,
            troopXpGained = 180,
            capturedLord = capturedLeader
        )

        val afterBattle = CampaignEngine.applyBattleResult(
            base.copy(clan = base.clan.copy(allegianceType = AllegianceType.VASSAL, allegianceFactionId = enemyFaction.id)),
            winResult
        )
        assertTrue(afterBattle.capturedLords.isNotEmpty())
        if (rulerNoble != null) {
            assertNotNull(afterBattle.pendingElection)
            assertEquals(enemyFaction.id, afterBattle.pendingElection!!.factionId)
        }

        // Release prisoner and verify personal favor with NoblePerson increases
        val targetCap = afterBattle.capturedLords.first()
        val matchingNoble = afterBattle.nobles.firstOrNull { n ->
            n.factionId == targetCap.factionId &&
                (targetCap.name.contains(n.name, ignoreCase = true) || n.name.contains(targetCap.name.split(" ").last(), ignoreCase = true))
        }
        val prevFavor = matchingNoble?.favorWithPlayer ?: 0
        val released = CommanderAndPrisonerEngine.releaseCapturedLord(afterBattle, targetCap.id)
        assertTrue(released.success)
        if (matchingNoble != null) {
            val newFavor = released.state.nobles.first { it.id == matchingNoble.id }.favorWithPlayer
            assertTrue("Expected favor to increase ($prevFavor -> $newFavor)", newFavor > prevFavor)
        }
    }

    @Test
    fun intimacyPregnancyBirthAndChildGrowthStagesWork() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_family",
            campaignName = "Heir Chronicle",
            heroName = "Leon",
            culture = CultureId.VLANDIR,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.LION,
            bannerColorHex = 0xFFB23A36L
        ).copy(playerGold = 15000)

        val maiden = base.nobles.first { it.isEligibleForMarriage && it.isFemale }
        val wedState = base.copy(
            nobles = base.nobles.map { if (it.id == maiden.id) it.copy(favorWithPlayer = 90) else it },
            hero = base.hero.copy(fame = 900)
        )
        val wedOut = LegacyAndPoliticsEngine.proposeMarriage(wedState, maiden.id)
        assertTrue(wedOut.success)

        // Simulate pregnancy directly to verify birth + growth deterministically
        val expectant = wedOut.state.copy(
            clan = wedOut.state.clan.copy(
                lastIntimateDay = wedOut.state.day,
                spousePregnant = true,
                pregnancyDueDay = wedOut.state.day + 28
            )
        )
        val intimateBlocked = LegacyAndPoliticsEngine.spendIntimateTimeWithSpouse(expectant)
        assertFalse(intimateBlocked.success)

        // Advance day past pregnancyDueDay to deliver child
        val born = LegacyAndPoliticsEngine.processDailyFamilyTick(expectant.copy(day = expectant.day + 28))
        assertFalse(born.clan.spousePregnant)
        assertEquals(1, born.clan.children.size)
        assertEquals(0, born.clan.children.first().age)

        // Age child across Bannerlord stages (3 = Child, 8 = Adolescent, 14 = Squire/Ward, 18 = Adult)
        var aged = born
        repeat(3) { aged = LegacyAndPoliticsEngine.processYearlyAgingAndPolitics(aged) }
        assertTrue(aged.clan.children.first().educationStage >= 1)
        repeat(5) { aged = LegacyAndPoliticsEngine.processYearlyAgingAndPolitics(aged) }
        assertTrue(aged.clan.children.first().educationStage >= 2)
        repeat(6) { aged = LegacyAndPoliticsEngine.processYearlyAgingAndPolitics(aged) }
        assertTrue(aged.clan.children.first().educationStage >= 3)
        repeat(4) { aged = LegacyAndPoliticsEngine.processYearlyAgingAndPolitics(aged) }
        assertTrue(aged.clan.children.first().educationStage >= 4)
        assertTrue(aged.clan.children.first().age >= 18)
    }

    @Test
    fun bannerlordCaravanFormationAndTradeArrivalWork() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_caravan",
            campaignName = "Merchant Chronicle",
            heroName = "Tariq",
            culture = CultureId.ASARAI,
            background = HeroBackground.MERCHANT_CARAVANER,
            sigil = BannerSigil.CRESCENT,
            bannerColorHex = 0xFFC5963DL
        ).let {
            it.copy(
                playerGold = 12000,
                clan = it.clan.copy(companionIds = listOf("cmp_zaid"))
            )
        }
        val originTown = base.settlements.first { it.type == SettlementType.TOWN }
        val formOut = WorkshopAndCaravanEngine.formCaravan(base, originTown.id, "cmp_zaid", isElite = true)
        assertTrue(formOut.success)
        assertEquals(1, formOut.state.clan.caravans.size)
        val carParty = formOut.state.worldParties.firstOrNull { it.isPlayerCaravan }
        assertNotNull(carParty)
        assertTrue(CalradiaNavGraph.isWalkableLand(carParty!!.x, carParty.y))

        val towns = formOut.state.settlements.filter { it.type == SettlementType.TOWN }
        val targetTown = towns.first { it.id == formOut.state.clan.caravans.first().targetTownId }
        val (arrivedState, updatedParty) = WorkshopAndCaravanEngine.handlePlayerCaravanArrival(
            formOut.state, carParty, targetTown, towns
        )
        assertTrue(arrivedState.playerGold > formOut.state.playerGold)
        assertTrue(arrivedState.clan.caravans.first().totalProfitEarned > 0)
        assertNotEquals(targetTown.id, updatedParty.targetSettlementId)
    }

    @Test
    fun smithingAndCarbonCopyTownWorkshopsWork() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_smithy_ws",
            campaignName = "Forge Chronicle",
            heroName = "Goran",
            culture = CultureId.BATTANIA,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.STAG,
            bannerColorHex = 0xFF477849L
        ).copy(playerGold = 25000)

        // 1. Every TOWN starts with 3 workshop plots
        val town = base.settlements.first { it.type == SettlementType.TOWN }
        assertEquals(3, town.workshops.size)
        val plot = town.workshops.first()
        val buyWs = WorkshopAndCaravanEngine.buyWorkshopPlot(base, town.id, plot.id)
        assertTrue(buyWs.success)
        val convWs = WorkshopAndCaravanEngine.convertWorkshopType(buyWs.state, town.id, plot.id, WorkshopType.SMITHY)
        assertTrue(convWs.success)

        // Stock iron or ensure market has input and run dailyWorkshopTick
        val stocked = WorkshopAndCaravanEngine.depositInputToWarehouse(
            convWs.state.copy(inventoryGoods = mapOf(TradeGoodId.IRON_ORE.name to 5)),
            town.id,
            plot.id
        )
        assertTrue(stocked.success)
        val (afterTick, paidGold) = WorkshopAndCaravanEngine.dailyWorkshopTick(stocked.state)
        assertTrue(paidGold > 0)
        assertTrue(afterTick.playerGold > stocked.state.playerGold)

        // 2. Bannerlord Smithing: Buy supplies + Refine + Forge + Equip lookup
        val boughtSup = SmithingEngine.buySmithingSupplies(afterTick, SmithingMaterial.HARDWOOD, 4)
        assertTrue(boughtSup.success)
        val refineOut = SmithingEngine.refineMaterial(boughtSup.state, "HERO", "charcoal")
        assertTrue(refineOut.success)
        val starterSwordParts = listOf("p_1h_b1", "p_1h_g1", "p_1h_h1", "p_1h_p1")
        val forgeOut = SmithingEngine.forgeWeapon(
            refineOut.state.copy(
                smithing = refineOut.state.smithing.copy(
                    materials = refineOut.state.smithing.materials + mapOf(
                        SmithingMaterial.CHARCOAL.name to 10,
                        SmithingMaterial.CRUDE_IRON.name to 10,
                        SmithingMaterial.HARDWOOD.name to 10
                    )
                )
            ),
            "HERO",
            SmithingWeaponClass.ONE_HANDED_SWORD,
            starterSwordParts,
            customName = "Ironfang",
            sizeScale = 1.0f
        )
        assertTrue(forgeOut.success)
        assertNotNull(forgeOut.forgedItem)
        assertNotNull(WorldCatalog.findEquipment(forgeOut.state, forgeOut.forgedItem!!.id))
    }

    @Test
    fun supplyChainVillageDeliveriesAndCaravanArbitrageWork() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_supply",
            campaignName = "Supply Chronicle",
            heroName = "Ivar",
            culture = CultureId.STYRGJA,
            background = HeroBackground.MERCHANT_CARAVANER,
            sigil = BannerSigil.AXE,
            bannerColorHex = 0xFF427AA1L
        )
        val town = base.settlements.first { it.type == SettlementType.TOWN }
        val boundVillages = base.settlements.filter { it.type == SettlementType.VILLAGE && it.boundTownId == town.id }
        assertTrue(boundVillages.isNotEmpty())

        // Normal supply tick populates dailySupply, dailyDemand & village deliveries note
        val normalTick = EconomyEngine.tickSupplyChainWorld(base.settlements, 2)
        val normalTown = normalTick.first { it.id == town.id }
        assertTrue(normalTown.lastSupplyNote.isNotBlank())
        assertTrue(normalTown.market.values.any { it.dailySupply > 0 && it.dailyDemand > 0 })

        // Raiding bound villages severs village deliveries & lowers total daily supply at parent town
        val raidedInput = base.settlements.map { s ->
            if (s.boundTownId == town.id) s.copy(raidedUntilDay = 15) else s
        }
        val disruptedTick = EconomyEngine.tickSupplyChainWorld(raidedInput, 3)
        val disruptedTown = disruptedTick.first { it.id == town.id }
        assertTrue(disruptedTown.lastSupplyNote.contains("raided", ignoreCase = true))
        val normalSupplySum = normalTown.market.values.sumOf { it.dailySupply }
        val disruptedSupplySum = disruptedTown.market.values.sumOf { it.dailySupply }
        assertTrue("Disrupted town supply ($disruptedSupplySum) should drop below normal ($normalSupplySum)", disruptedSupplySum < normalSupplySum)

        // Caravan arrival unloads cargo and picks up surplus cargo
        val caravan = WorldParty(
            id = "car_test",
            name = "Test Caravan",
            type = WorldPartyType.CARAVAN,
            factionId = town.factionId,
            x = town.x,
            y = town.y,
            targetX = town.x,
            targetY = town.y,
            troops = listOf(PartyTroopStack("imp_legionary", 15)),
            gold = 600,
            speed = 45f,
            cargo = mapOf(TradeGoodId.SILK.name to 5)
        )
        val (arrivedTown, nextCargo) = EconomyEngine.applyCaravanArrival(normalTown, caravan)
        assertTrue((arrivedTown.market[TradeGoodId.SILK.name]?.stock ?: 0) >= (normalTown.market[TradeGoodId.SILK.name]?.stock ?: 0))
        assertTrue(nextCargo.isNotEmpty())
    }

    @Test
    fun arenaFreeForAllTargetsAllRivalTeamsAndUsesRealisticSpeed() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_arena",
            campaignName = "Champion Chronicle",
            heroName = "Arvid",
            culture = CultureId.VLANDIR,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.LION,
            bannerColorHex = 0xFFB23A36L
        )
        val town = base.settlements.first { it.type == SettlementType.TOWN }
        val session = TournamentSession(
            townId = town.id,
            townName = town.name,
            round = 1,
            loadout = TournamentLoadout.SWORD_AND_SHIELD
        )
        val battle = BattleEngine.createTournamentRoundBattle(base, session)
        assertFalse(battle.hasEscapeZones)
        val distinctTeams = battle.units.map { it.teamId }.toSet()
        assertTrue("Round 1 must have >= 3 distinct FFA teams, got $distinctTeams", distinctTeams.size >= 3)
        battle.units.forEach { u ->
            assertTrue("Arena speed (${u.baseSpeed}) must be realistic foot pace", u.baseSpeed in 55f..88f)
        }

        // Verify Fame tiers scale party cap and tournament purses
        val legend = CampaignEngine.fameTierInfo(800)
        assertEquals("Legend of Calradia", legend.rankTitle)
        assertTrue(legend.partyCapBonus >= 20)
        assertTrue(legend.tournamentPurseBonus >= 500)
        assertTrue(CampaignEngine.calculatePartyLimit(base.copy(hero = base.hero.copy(fame = 800))) > CampaignEngine.calculatePartyLimit(base))
    }

    @Test
    fun battleEscapeZonePreventsLordCaptureWhenCommanderEscapes() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_escape",
            campaignName = "Retreat Chronicle",
            heroName = "Kael",
            culture = CultureId.EMPIRE,
            background = HeroBackground.STEPPE_OUTRIDER,
            sigil = BannerSigil.CROWN,
            bannerColorHex = 0xFF7B3FA0L
        )
        val enemyLordParty = base.worldParties.first { it.type == WorldPartyType.LORD }
        val briefing = BattleBriefing(
            battleType = BattleType.FIELD_BATTLE,
            enemyName = enemyLordParty.name,
            enemyPartyId = enemyLordParty.id,
            settlementId = null,
            enemyFactionId = enemyLordParty.factionId,
            enemyTroops = enemyLordParty.troops,
            enemyTotalPower = 120,
            playerTotalPower = 200
        )
        val battle = BattleEngine.createBattle(base, briefing)
        assertTrue(battle.hasEscapeZones)
        val commander = battle.units.firstOrNull { !it.isPlayerTeam && it.isCommanderLord }
        assertNotNull(commander)

        // Simulate commander routing and escaping into Escape Zone
        val escapedBattle = battle.copy(
            units = battle.units.map { u ->
                when {
                    u.id == commander!!.id -> u.copy(alive = false, isRouting = true, escaped = true)
                    !u.isPlayerTeam -> u.copy(alive = false)
                    else -> u
                }
            },
            enemyReserveQueue = emptyList(),
            isFinished = true,
            playerWon = true
        )
        val escapedResult = BattleEngine.buildResultFromBattle(base, escapedBattle)
        assertTrue(escapedResult.enemyCommanderEscaped)

        val afterEscapedCamp = CampaignEngine.applyBattleResult(base, escapedResult)
        assertTrue("Escaped commander must NOT be captured!", afterEscapedCamp.capturedLords.isEmpty())

        // Compare against when commander falls on the field without escaping
        val capturedBattle = escapedBattle.copy(
            units = escapedBattle.units.map { u ->
                if (u.id == commander!!.id) u.copy(escaped = false, isRouting = false) else u
            }
        )
        val capturedResult = BattleEngine.buildResultFromBattle(base, capturedBattle)
        assertFalse(capturedResult.enemyCommanderEscaped)
        val afterCapturedCamp = CampaignEngine.applyBattleResult(base, capturedResult)
        assertEquals(1, afterCapturedCamp.capturedLords.size)
    }

    @Test
    fun npcMortalityOldAgeWidowhoodSingleSpouseAndChurchWeddingMessage() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_mortality_marriage",
            campaignName = "Dynasty Chronicle",
            heroName = "Alden",
            culture = CultureId.EMPIRE,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.CROWN,
            bannerColorHex = 0xFF7B3FA0L
        ).copy(playerGold = 25000)

        // 1. Marry a noblewoman & verify exact Church wedding message + single-spouse lock
        val maiden = base.nobles.first { it.isEligibleForMarriage && it.isFemale }
        val otherMaiden = base.nobles.first { it.isEligibleForMarriage && it.isFemale && it.id != maiden.id }
        val highFavorState = base.copy(
            nobles = base.nobles.map {
                if (it.id == maiden.id || it.id == otherMaiden.id) it.copy(favorWithPlayer = 95) else it
            },
            hero = base.hero.copy(fame = 1000)
        )
        val wedOut = LegacyAndPoliticsEngine.proposeMarriage(highFavorState, maiden.id)
        assertTrue(wedOut.success)
        assertEquals("Alden and ${maiden.name} are married at the Church.", wedOut.state.lastWeddingMessage)
        assertNotNull(wedOut.state.clan.spouse)

        // Second wife forbidden while living spouse exists
        val bigamyAttempt = LegacyAndPoliticsEngine.proposeMarriage(wedOut.state, otherMaiden.id)
        assertFalse(bigamyAttempt.success)

        // 2. Elderly AI noble death creates widowed surviving spouse who can remarry
        val oldHusband = NoblePerson(
            id = "test_old_lord",
            name = "Baron Olek",
            clanName = "Clan Olek",
            factionId = base.factions.first().id,
            culture = CultureId.VLANDIR,
            age = 110,
            isFemale = false,
            spouseNobleId = "test_young_widow",
            homeSettlementId = base.settlements.first().id,
            alive = true
        )
        val survivingWife = NoblePerson(
            id = "test_young_widow",
            name = "Lady Helena",
            clanName = "Clan Olek",
            factionId = base.factions.first().id,
            culture = CultureId.VLANDIR,
            age = 27,
            isFemale = true,
            isEligibleForMarriage = false,
            spouseNobleId = "test_old_lord",
            favorWithPlayer = 95,
            homeSettlementId = base.settlements.first().id,
            alive = true
        )
        val elderlyCamp = highFavorState.copy(nobles = listOf(oldHusband, survivingWife) + highFavorState.nobles)
        val afterAging = LegacyAndPoliticsEngine.processYearlyAgingAndPolitics(elderlyCamp)
        val deadHusband = afterAging.nobles.first { it.id == "test_old_lord" }
        val widowAfter = afterAging.nobles.first { it.id == "test_young_widow" }
        assertFalse(deadHusband.alive)
        assertTrue(widowAfter.alive)
        assertTrue(widowAfter.isWidowed)
        assertNull(widowAfter.spouseNobleId)
        assertTrue(widowAfter.isEligibleForMarriage)

        // Player (when unmarried) can propose and marry the widowed NPC
        val wedWidowOut = LegacyAndPoliticsEngine.proposeMarriage(afterAging, widowAfter.id)
        assertTrue(wedWidowOut.success)
        assertEquals("Alden and Lady Helena are married at the Church.", wedWidowOut.state.lastWeddingMessage)

        // Incoming AI marriage proposal acceptance also triggers Church wedding
        val suitor = otherMaiden.copy(isEligibleForMarriage = true, spouseNobleId = null)
        val proposalCamp = highFavorState.copy(
            nobles = highFavorState.nobles.map { if (it.id == suitor.id) suitor else it },
            pendingMarriageProposal = IncomingMarriageProposal(
                proposerNobleId = suitor.id,
                proposerName = suitor.name,
                proposerTitle = suitor.title,
                clanName = suitor.clanName,
                factionId = suitor.factionId,
                age = suitor.age,
                dowryOffered = 1200
            )
        )
        val accepted = LegacyAndPoliticsEngine.acceptIncomingMarriageProposal(proposalCamp)
        assertTrue(accepted.success)
        assertEquals("Alden and ${suitor.name} are married at the Church.", accepted.state.lastWeddingMessage)
        assertTrue(accepted.state.playerGold > proposalCamp.playerGold)
    }

    @Test
    fun bannerlordTroopTreesAndCastleNobleRecruitsWork() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_troop_trees",
            campaignName = "Banner Tree Chronicle",
            heroName = "Corwin",
            culture = CultureId.BATTANIA,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.STAG,
            bannerColorHex = 0xFF2D6A4FL
        )
        // Every culture has valid starter commoner and noble recruit IDs in WorldCatalog.troops
        CultureId.entries.forEach { c ->
            val commoner = WorldCatalog.troops[WorldCatalog.starterRecruitFor(c)]
            val noble = WorldCatalog.troops[WorldCatalog.nobleRecruitFor(c)]
            assertNotNull("Missing commoner starter for $c", commoner)
            assertNotNull("Missing noble starter for $c", noble)
            assertTrue("Commoner starter for $c must upgrade", commoner!!.upgradeOptions.isNotEmpty())
            assertTrue("Noble starter for $c must upgrade", noble!!.upgradeOptions.isNotEmpty())
        }
        // Verify Vlandia noble line ends at Banner Knight & Battania at Fiann Champion
        assertTrue("vla_banner_knight" in WorldCatalog.troops.keys)
        assertTrue("bat_fiann_champion" in WorldCatalog.troops.keys)
        assertTrue("emp_elite_cataphract" in WorldCatalog.troops.keys)
        assertTrue("khu_khan_guard" in WorldCatalog.troops.keys)

        // Castles seed noble recruits in their initial recruitPool
        val castle = base.settlements.first { it.type == SettlementType.CASTLE }
        val nobleTroopId = WorldCatalog.nobleRecruitFor(castle.culture)
        assertTrue((castle.recruitPool[nobleTroopId] ?: 0) > 0)
    }

    @Test
    fun merchantHallReportsLocalProductAndGrainSearchDestinations() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_merchant_hall",
            campaignName = "Guild Chronicle",
            heroName = "Soren",
            culture = CultureId.ASARAI,
            background = HeroBackground.MERCHANT_CARAVANER,
            sigil = BannerSigil.CRESCENT,
            bannerColorHex = 0xFFD49E35L
        )
        val town = base.settlements.first { it.type == SettlementType.TOWN }
        val report = EconomyEngine.analyzeMerchantHall(base, town)
        assertEquals(town.primaryGoodId, report.localProduct)
        assertNotNull(report.localProductBestSell)
        assertTrue(report.bestBuysHere.isNotEmpty())

        val grainResults = EconomyEngine.searchSellDestinations(base, town, "Grain")
        assertTrue(grainResults.isNotEmpty())
        assertTrue(grainResults.all { it.good == TradeGoodId.GRAIN })
        // Results are sorted descending by sellPrice
        for (i in 0 until grainResults.size - 1) {
            assertTrue(grainResults[i].sellPrice >= grainResults[i + 1].sellPrice)
        }
    }

    @Test
    fun zeroOldAgeMortalityBelowSixtyAndNobleQuestGiver() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_age60_quest",
            campaignName = "Longevity Chronicle",
            heroName = "Kaelen",
            culture = CultureId.VLANDIR,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.LION,
            bannerColorHex = 0xFFB23A36L
        )
        val youngCohort = base.copy(
            hero = base.hero.copy(age = 45),
            nobles = base.nobles.mapIndexed { idx, n -> n.copy(age = 20 + (idx % 30), alive = true) }
        )
        var stepped = youngCohort
        repeat(5) {
            stepped = LegacyAndPoliticsEngine.processYearlyAgingAndPolitics(stepped)
        }
        assertTrue(stepped.hero.alive)
        assertEquals(50, stepped.hero.age)
        assertTrue("All nobles under age 60 must survive old-age checks", stepped.nobles.all { it.alive })

        // Warchief personal quest grants +14 Favor on completion
        val warchief = stepped.nobles.first { it.alive }
        val startFavor = warchief.favorWithPlayer
        val accepted = QuestAndStoryEngine.acceptQuestFromNoble(stepped, warchief.id, QuestType.AID_IN_WAR)
        assertTrue(accepted.success)
        val quest = accepted.state.activeQuests.first { it.giverNobleId == warchief.id }
        val ready = accepted.state.copy(
            activeQuests = accepted.state.activeQuests.map {
                if (it.id == quest.id) it.copy(progress = it.targetCount) else it
            }
        )
        val claimed = QuestAndStoryEngine.claimQuestReward(ready, quest.id)
        assertTrue(claimed.success)
        val updatedWarchief = claimed.state.nobles.first { it.id == warchief.id }
        assertEquals((startFavor + 14).coerceAtMost(100), updatedWarchief.favorWithPlayer)
    }

    @Test
    fun playerBattleCapturesRulerAndPlayerLossTriggersCaptivityBribe() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_ruler_bribe",
            campaignName = "Ransom Chronicle",
            heroName = "Darian",
            culture = CultureId.VLANDIR,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.LION,
            bannerColorHex = 0xFFB23A36L
        ).copy(playerGold = 8000)

        val empRulerParty = base.worldParties.first {
            it.type == WorldPartyType.LORD && it.factionId == "fac_empire" && it.name.contains("Rhagaea")
        }
        val winAgainstRuler = BattleResult(
            victory = true,
            battleType = BattleType.FIELD_BATTLE,
            enemyName = empRulerParty.name,
            enemyPartyId = empRulerParty.id,
            settlementId = null,
            enemyFactionId = "fac_empire",
            allyKills = 40,
            playerLossesKilled = emptyMap(),
            playerLossesWounded = emptyMap(),
            enemyCapturedPrisoners = emptyList(),
            lootGold = 900,
            lootGoods = emptyMap(),
            renownGained = 35,
            influenceGained = 15,
            heroXpGained = 200,
            troopXpGained = 250,
            enemyCommanderEscaped = false,
            participatingRulerIds = listOf("nob_fac_empire_ruler")
        )
        val afterRulerCapture = CampaignEngine.applyBattleResult(base, winAgainstRuler)
        assertTrue(afterRulerCapture.capturedLords.any { it.wasRuler && it.factionId == "fac_empire" })
        // Since player is independent, fac_empire elects a successor AI sovereign immediately
        val newEmpireRuler = afterRulerCapture.factions.first { it.id == "fac_empire" }.rulerName
        assertNotEquals("Empress Rhagaea", newEmpireRuler)

        // When player is a sworn vassal of fac_empire and the ruler falls/is captured, Royal Council vote opens for player
        val vassalBase = base.copy(clan = base.clan.copy(allegianceType = AllegianceType.VASSAL, allegianceFactionId = "fac_empire"))
        val vassalElectionState = CampaignEngine.applyBattleResult(vassalBase, winAgainstRuler)
        assertNotNull(vassalElectionState.pendingElection)
        assertEquals("fac_empire", vassalElectionState.pendingElection!!.factionId)

        // Defeat in battle places Player into captivity with bribe dialog state
        val defeatResult = BattleResult(
            victory = false,
            battleType = BattleType.FIELD_BATTLE,
            enemyName = "Duke Orestes",
            enemyPartyId = null,
            settlementId = null,
            enemyFactionId = "fac_empire",
            allyKills = 5,
            playerLossesKilled = emptyMap(),
            playerLossesWounded = emptyMap(),
            enemyCapturedPrisoners = emptyList(),
            lootGold = 0,
            lootGoods = emptyMap(),
            renownGained = 2,
            influenceGained = 0,
            heroXpGained = 20,
            troopXpGained = 20
        )
        val captiveState = CampaignEngine.applyBattleResult(base, defeatResult)
        assertNotNull(captiveState.pendingCaptivity)
        val demand = captiveState.pendingCaptivity!!.ransomDemandGold
        assertTrue(demand in 250..4200)

        val (bribedState, bribeMsg) = CampaignEngine.payCaptivityBribe(captiveState)
        assertNull(bribedState.pendingCaptivity)
        assertEquals(base.playerGold - demand, bribedState.playerGold)
        assertTrue(bribeMsg.contains("bribe", ignoreCase = true))

        val (escapedState, escapeMsg) = CampaignEngine.endureCaptivityEscape(captiveState)
        assertNull(escapedState.pendingCaptivity)
        assertTrue(escapedState.day > captiveState.day)
        assertTrue(escapeMsg.contains("Slipped past", ignoreCase = true))
    }

    @Test
    fun dowryOppositeSexAdultChildAndEmpressRhagaeaMarriageRulesWork() {
        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_rhagaea",
            campaignName = "Imperial Match",
            heroName = "Marcus",
            culture = CultureId.EMPIRE,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.CROWN,
            bannerColorHex = 0xFF7B3FA0L,
            isFemale = false
        ).copy(playerGold = 30000)

        // 1. Empress Rhagaea starts widowed and AI aging will NOT marry her to any AI noble
        val rhagaeaStart = base.nobles.first { it.id == "nob_fac_empire_ruler" }
        assertTrue(rhagaeaStart.isWidowed)
        assertNull(rhagaeaStart.spouseNobleId)
        var aiCheck = base
        repeat(3) { aiCheck = LegacyAndPoliticsEngine.processYearlyAgingAndPolitics(aiCheck) }
        val rhagaeaAfterAi = aiCheck.nobles.first { it.id == "nob_fac_empire_ruler" }
        assertNull("AI must never marry Empress Rhagaea", rhagaeaAfterAi.spouseNobleId)

        // 2. Same-sex marriage is strictly blocked
        val maleNoble = base.nobles.first { !it.isFemale && it.isEligibleForMarriage }
        val sameSexAttempt = LegacyAndPoliticsEngine.proposeMarriage(
            base.copy(nobles = base.nobles.map { if (it.id == maleNoble.id) it.copy(favorWithPlayer = 95) else it }),
            targetNobleId = maleNoble.id,
            subjectId = "HERO",
            dowryGold = 5000
        )
        assertFalse(sameSexAttempt.success)

        // 3. Adult daughter can be married off to a male noble clan & pays dowry into treasury
        val withAdultDaughter = base.copy(
            clan = base.clan.copy(
                children = listOf(
                    HeirMember(
                        id = "child_elena",
                        name = "Elena",
                        relation = "Daughter",
                        culture = CultureId.EMPIRE,
                        age = 19,
                        isFemale = true
                    )
                )
            ),
            nobles = base.nobles.map { if (it.id == maleNoble.id) it.copy(favorWithPlayer = 95) else it },
            hero = base.hero.copy(fame = 800)
        )
        val daughterWed = LegacyAndPoliticsEngine.proposeMarriage(
            state = withAdultDaughter,
            targetNobleId = maleNoble.id,
            subjectId = "child_elena",
            dowryGold = 4000,
            transferMode = MarriageTransferMode.MARRY_OFF_TO_TARGET_CLAN
        )
        assertTrue(daughterWed.success)
        assertEquals("Elena and ${maleNoble.name} are married at the Church.", daughterWed.state.lastWeddingMessage)
        assertTrue(daughterWed.state.clan.children.none { it.id == "child_elena" })
        assertEquals(withAdultDaughter.playerGold + 4000, daughterWed.state.playerGold)

        // 4. Player marries Empress Rhagaea with 20,000 max dowry -> triggers Leadership Choice
        val readyForEmpress = base.copy(
            nobles = base.nobles.map { if (it.id == "nob_fac_empire_ruler") it.copy(favorWithPlayer = 100) else it },
            hero = base.hero.copy(fame = 1200)
        )
        val wedEmpress = LegacyAndPoliticsEngine.proposeMarriage(
            state = readyForEmpress,
            targetNobleId = "nob_fac_empire_ruler",
            subjectId = "HERO",
            dowryGold = 20000,
            transferMode = MarriageTransferMode.JOIN_PLAYER_CLAN
        )
        assertTrue(wedEmpress.success)
        assertEquals("Marcus and Empress Rhagaea are married at the Church.", wedEmpress.state.lastWeddingMessage)
        assertTrue(wedEmpress.state.pendingRhagaeaLeadershipChoice)
        assertEquals(readyForEmpress.playerGold - 20000, wedEmpress.state.playerGold)

        // Player declines crown -> Empress Rhagaea keeps rule
        val consortOutcome = LegacyAndPoliticsEngine.resolveRhagaeaLeadershipChoice(wedEmpress.state, assumeLeadership = false)
        assertTrue(consortOutcome.success)
        assertFalse(consortOutcome.state.pendingRhagaeaLeadershipChoice)
        assertTrue(consortOutcome.state.nobles.first { it.id == "nob_fac_empire_ruler" }.isRuler)

        // Player assumes crown -> Player becomes Southern Empire Ruler
        val emperorOutcome = LegacyAndPoliticsEngine.resolveRhagaeaLeadershipChoice(wedEmpress.state, assumeLeadership = true)
        assertTrue(emperorOutcome.success)
        assertEquals(AllegianceType.RULER, emperorOutcome.state.clan.allegianceType)
        assertEquals("fac_empire", emperorOutcome.state.clan.allegianceFactionId)
        assertEquals("Marcus", emperorOutcome.state.factions.first { it.id == "fac_empire" }.rulerName)
    }

    @Test
    fun vassalRankAndFiefDistributionCouncilVoteWork() {
        assertEquals("Sworn Retainer", CampaignEngine.vassalRankTitle(0))
        assertEquals("High Warchief", CampaignEngine.vassalRankTitle(250))

        val base = WorldCatalog.createInitialCampaign(
            saveId = "test_fief_council",
            campaignName = "Vassal Chronicle",
            heroName = "Torvald",
            culture = CultureId.STYRGJA,
            background = HeroBackground.NOBLE_SQUIRE,
            sigil = BannerSigil.AXE,
            bannerColorHex = 0xFF427AA1L
        ).let {
            it.copy(
                clan = it.clan.copy(
                    allegianceType = AllegianceType.VASSAL,
                    allegianceFactionId = "fac_styrgja",
                    influence = 150,
                    vassalMerit = 120
                )
            )
        }
        val targetCastle = base.settlements.first { it.type == SettlementType.CASTLE && it.factionId == "fac_vlandir" }
        val conqueredCastle = targetCastle.copy(factionId = "fac_styrgja", ownerName = "Grand Prince Raganvad", ownedByPlayer = false)
        val prep = base.copy(settlements = base.settlements.map { if (it.id == conqueredCastle.id) conqueredCastle else it })

        val vote = CampaignEngine.buildFiefDistributionVote(prep, conqueredCastle)
        assertTrue(vote.candidates.any { it.isPlayer })
        val withVote = prep.copy(pendingFiefDistribution = vote)

        val (awarded, msg) = CampaignEngine.resolveFiefDistribution(withVote, "PLAYER", extraInfluenceSpent = 60)
        assertNull(awarded.pendingFiefDistribution)
        assertTrue(msg.contains("FIEF AWARDED", ignoreCase = true))
        val updatedCastle = awarded.settlements.first { it.id == conqueredCastle.id }
        assertTrue(updatedCastle.ownedByPlayer)
        assertEquals("Torvald", updatedCastle.ownerName)
    }
}
