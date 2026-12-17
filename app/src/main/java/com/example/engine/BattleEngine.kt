package com.example.engine

import com.example.audio.SoundManager
import com.example.data.WorldCatalog
import com.example.model.*
import kotlin.math.*
import kotlin.random.Random
import java.util.concurrent.atomic.AtomicLong

object BattleEngine {

    private const val ARENA_W = 2400f
    private const val ARENA_H = 1500f
    private const val MAX_TOTAL_BATTLE_UNITS = 200
    private const val TOURNEY_W = 1600f
    private const val TOURNEY_H = 1000f
    private const val GRID_CELL_SIZE = 64f
    private val nextProjSeq = AtomicLong(1L)

    private fun nextProjectileId(prefix: String): String =
        "${prefix}_${nextProjSeq.getAndIncrement()}"

    private class BattleStepScratch {
        var cols = 0
        var rows = 0
        var cellHead = IntArray(0)
        var nextInCell = IntArray(256)
        var team0Alive = IntArray(256)
        var team1Alive = IntArray(256)
        var allAlive = IntArray(256)
        var team0Count = 0
        var team1Count = 0
        var allAliveCount = 0
        val resolveOut = FloatArray(2)

        fun prepare(unitCount: Int, arenaW: Float, arenaH: Float) {
            val c = max(1, ceil(arenaW / GRID_CELL_SIZE).toInt())
            val r = max(1, ceil(arenaH / GRID_CELL_SIZE).toInt())
            cols = c
            rows = r
            val totalCells = c * r
            if (cellHead.size < totalCells) {
                cellHead = IntArray(totalCells)
            }
            cellHead.fill(-1, 0, totalCells)
            if (nextInCell.size < unitCount) {
                val cap = max(unitCount, nextInCell.size * 2)
                nextInCell = IntArray(cap)
                team0Alive = IntArray(cap)
                team1Alive = IntArray(cap)
                allAlive = IntArray(cap)
            }
            team0Count = 0
            team1Count = 0
            allAliveCount = 0
        }

        fun insert(unitIdx: Int, x: Float, y: Float, teamId: Int) {
            val cx = (x / GRID_CELL_SIZE).toInt().coerceIn(0, cols - 1)
            val cy = (y / GRID_CELL_SIZE).toInt().coerceIn(0, rows - 1)
            val cell = cy * cols + cx
            nextInCell[unitIdx] = cellHead[cell]
            cellHead[cell] = unitIdx

            allAlive[allAliveCount++] = unitIdx
            if (teamId == 0) team0Alive[team0Count++] = unitIdx
            else if (teamId == 1) team1Alive[team1Count++] = unitIdx
        }
    }

    private val stepScratch = ThreadLocal.withInitial { BattleStepScratch() }

    fun createTournamentRoundBattle(state: CampaignState, session: TournamentSession): BattleState {
        val playerUnits = mutableListOf<BattleUnit>()
        val enemyUnits = mutableListOf<BattleUnit>()
        val loadout = session.loadout
        val playerColor = state.hero.bannerColorHex
        val rivalColors = listOf(0xFF9C3636L, 0xFF3E6F9EL, 0xFF7B4E93L, 0xFFD9A64AL)

        val oneHand = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.ONE_HANDED)
        val twoHand = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.TWO_HANDED)
        val bowSkill = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.BOW)
        val athSkill = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.ATHLETICS)

        val heroAtk = when (loadout) {
            TournamentLoadout.SWORD_AND_SHIELD -> 28f + state.hero.prowess * 3.5f + oneHand * 0.16f
            TournamentLoadout.DANE_GREATAXE -> 40f + state.hero.prowess * 4f + twoHand * 0.20f
            TournamentLoadout.WARBOW_SKIRMISH -> 32f + state.hero.prowess * 3.5f + bowSkill * 0.18f
        }
        val heroRange = when (loadout) {
            TournamentLoadout.SWORD_AND_SHIELD -> 46f
            TournamentLoadout.DANE_GREATAXE -> 56f
            TournamentLoadout.WARBOW_SKIRMISH -> 380f
        }

        val heroWeaponKind = when (loadout) {
            TournamentLoadout.SWORD_AND_SHIELD -> WeaponKind.ONE_HANDED
            TournamentLoadout.DANE_GREATAXE -> WeaponKind.TWO_HANDED
            TournamentLoadout.WARBOW_SKIRMISH -> WeaponKind.BOW
        }
        playerUnits.add(
            BattleUnit(
                id = "hero_player",
                troopId = "hero",
                name = state.hero.name,
                isPlayerTeam = true,
                isHero = true,
                formation = if (loadout.isRanged) TroopFormation.ARCHERS else TroopFormation.INFANTRY,
                tier = 6,
                x = TOURNEY_W / 2f,
                y = 780f,
                facingAngle = -PI.toFloat() / 2f,
                hp = state.hero.maxHp.toFloat(),
                maxHp = state.hero.maxHp.toFloat(),
                attack = heroAtk,
                armor = 20f,
                baseSpeed = (66f + athSkill * 0.10f).coerceIn(66f, 82f),
                attackRange = heroRange,
                isRanged = loadout.isRanged,
                isMounted = false,
                hasShield = loadout.hasShield,
                colorHex = playerColor,
                culture = state.hero.culture,
                ammo = if (loadout.isRanged) 30 else 0,
                maxAmmo = if (loadout.isRanged) 30 else 0,
                weaponKind = heroWeaponKind,
                teamId = 0
            )
        )

        when (session.round) {
            1 -> {
                // Round 1: 4-Team Free-For-All Grand Melee (every team attacks every other team!)
                playerUnits.add(
                    BattleUnit(
                        id = "tourney_ally_0", troopId = "merc_sellsword", name = "Arena Partner",
                        isPlayerTeam = true, formation = if (loadout.isRanged) TroopFormation.ARCHERS else TroopFormation.INFANTRY,
                        tier = 3, x = TOURNEY_W / 2f + 120f, y = 790f, facingAngle = -PI.toFloat() / 2f,
                        hp = 115f, maxHp = 115f, attack = 24f, armor = 16f, baseSpeed = 68f,
                        attackRange = heroRange, isRanged = loadout.isRanged, isMounted = false,
                        hasShield = loadout.hasShield, colorHex = playerColor, teamId = 0
                    )
                )
                val rNames = listOf("Squire Brann", "Gorgor", "Veyra", "Tolan")
                val rSpawns = listOf(
                    330f to 220f,
                    1270f to 220f,
                    310f to 580f,
                    1290f to 580f
                )
                repeat(4) { i ->
                    enemyUnits.add(
                        BattleUnit(
                            id = "tourney_r1_$i", troopId = "vla_footman", name = rNames[i],
                            isPlayerTeam = false, formation = if (loadout.isRanged) TroopFormation.ARCHERS else TroopFormation.INFANTRY,
                            tier = 3, x = rSpawns[i].first, y = rSpawns[i].second, facingAngle = PI.toFloat() / 2f,
                            hp = 105f, maxHp = 105f, attack = 21f, armor = 15f, baseSpeed = 66f,
                            attackRange = heroRange, isRanged = loadout.isRanged, isMounted = false,
                            hasShield = loadout.hasShield, colorHex = rivalColors[i % rivalColors.size],
                            teamId = i + 1
                        )
                    )
                }
            }
            2 -> {
                // Round 2: Semifinal 2v2
                playerUnits.add(
                    BattleUnit(
                        id = "tourney_ally_semi", troopId = "vla_sergeant", name = "Tournament Ally",
                        isPlayerTeam = true, formation = if (loadout.isRanged) TroopFormation.ARCHERS else TroopFormation.INFANTRY,
                        tier = 4, x = TOURNEY_W / 2f + 120f, y = 770f, facingAngle = -PI.toFloat() / 2f,
                        hp = 128f, maxHp = 128f, attack = 27f, armor = 20f, baseSpeed = 70f,
                        attackRange = heroRange, isRanged = loadout.isRanged, isMounted = false,
                        hasShield = loadout.hasShield, colorHex = playerColor, teamId = 0
                    )
                )
                val semiNames = listOf("Sir Calen", "Baroness Astrid")
                repeat(2) { i ->
                    enemyUnits.add(
                        BattleUnit(
                            id = "tourney_r2_$i", troopId = "vla_sergeant", name = semiNames[i],
                            isPlayerTeam = false, formation = if (loadout.isRanged) TroopFormation.ARCHERS else TroopFormation.INFANTRY,
                            tier = 4, x = 660f + i * 280f, y = 230f, facingAngle = PI.toFloat() / 2f,
                            hp = 142f, maxHp = 142f, attack = 28f, armor = 22f, baseSpeed = 70f,
                            attackRange = heroRange, isRanged = loadout.isRanged, isMounted = false,
                            hasShield = loadout.hasShield, colorHex = rivalColors[i], teamId = 1
                        )
                    )
                }
            }
            else -> {
                // Round 3: 1v1 Championship Final
                enemyUnits.add(
                    BattleUnit(
                        id = "tourney_champ", troopId = "emp_cataphract", name = "Reigning Champion Vaelor",
                        isPlayerTeam = false, formation = if (loadout.isRanged) TroopFormation.ARCHERS else TroopFormation.INFANTRY,
                        tier = 5, x = TOURNEY_W / 2f, y = 220f, facingAngle = PI.toFloat() / 2f,
                        hp = 205f, maxHp = 205f, attack = 34f, armor = 26f, baseSpeed = 74f,
                        attackRange = heroRange, isRanged = loadout.isRanged, isMounted = false,
                        hasShield = loadout.hasShield, colorHex = 0xFFB23A36L, teamId = 1
                    )
                )
            }
        }

        val pillars = listOf(
            BattleObstacle(480f, 500f, 26f, ObstacleKind.ROCK),
            BattleObstacle(1120f, 500f, 26f, ObstacleKind.ROCK)
        )
        return BattleState(
            battleType = BattleType.TOURNAMENT,
            enemyName = "${session.townName} — ${session.roundTitle}",
            enemyPartyId = null,
            settlementId = session.townId,
            enemyFactionId = null,
            arenaWidth = TOURNEY_W,
            arenaHeight = TOURNEY_H,
            units = playerUnits + enemyUnits,
            obstacles = pillars,
            orders = TroopFormation.entries.associateWith { FormationOrder.CHARGE },
            holdPoints = emptyMap(),
            playerColorHex = playerColor,
            playerCulture = state.hero.culture,
            hasEscapeZones = false
        )
    }

    fun createBattle(state: CampaignState, briefing: BattleBriefing): BattleState {
        val playerUnits = mutableListOf<BattleUnit>()
        val enemyUnits = mutableListOf<BattleUnit>()

        val playerColor = state.hero.bannerColorHex
        val enemyColor = state.factions.firstOrNull { it.id == briefing.enemyFactionId }?.colorHex ?: 0xFF8C3B2B
        val enemyFactionCulture = state.factions.firstOrNull { it.id == briefing.enemyFactionId }?.culture

        val isDefense = briefing.battleType == BattleType.SIEGE_DEFENSE
        val isAssault = briefing.battleType == BattleType.SIEGE_ASSAULT
        val isAnySiege = isDefense || isAssault

        // 1. Spawn Player Hero with Bannerlord Skills, Forged Weapons & Perks
        val weapon = WorldCatalog.findEquipment(state, state.hero.weaponId)
        val armor = WorldCatalog.findEquipment(state, state.hero.armorId)
        val shield = WorldCatalog.findEquipment(state, state.hero.shieldId)
        val mount = WorldCatalog.findEquipment(state, state.hero.mountId)

        val oneHand = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.ONE_HANDED)
        val twoHand = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.TWO_HANDED)
        val polearmSkill = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.POLEARM)
        val bowSkill = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.BOW)
        val ridingSkill = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.RIDING)
        val athSkill = BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.ATHLETICS)
        val engRating = BannerlordProgressionEngine.clanRoleBonusRating(state, ClanRole.ENGINEER)

        val heroMounted = mount != null && briefing.battleType != BattleType.TOURNAMENT && !isDefense
        val heroSpeed = if (mount != null && briefing.battleType != BattleType.TOURNAMENT && !isDefense) {
            118f + mount.speedBonus * 0.48f + ridingSkill * 0.16f + (weapon?.speedBonus ?: 0f) * 0.35f
        } else {
            76f + athSkill * 0.15f + (weapon?.speedBonus ?: 0f) * 0.35f + (armor?.speedBonus ?: 0f) * 0.4f
        }

        val heroWeaponKind = weapon?.weaponKind ?: when {
            weapon?.isRanged == true -> WeaponKind.BOW
            weapon?.name?.contains("Lance", ignoreCase = true) == true -> WeaponKind.POLEARM
            weapon?.name?.contains("Dane", ignoreCase = true) == true || weapon?.name?.contains("Great", ignoreCase = true) == true -> WeaponKind.TWO_HANDED
            else -> WeaponKind.ONE_HANDED
        }

        val weaponSkillVal = when (heroWeaponKind) {
            WeaponKind.BOW -> bowSkill
            WeaponKind.POLEARM -> polearmSkill
            WeaponKind.TWO_HANDED -> twoHand
            WeaponKind.ONE_HANDED -> oneHand
        }
        val perkAtkMult = when {
            heroWeaponKind == WeaponKind.BOW && BannerlordProgressionEngine.hasPerk(state.hero, "perk_bow_archery") -> 1.18f
            heroWeaponKind == WeaponKind.POLEARM && BannerlordProgressionEngine.hasPerk(state.hero, "perk_pol_pike") -> 1.15f
            heroWeaponKind == WeaponKind.TWO_HANDED && BannerlordProgressionEngine.hasPerk(state.hero, "perk_2h_cleaver") -> 1.15f
            BannerlordProgressionEngine.hasPerk(state.hero, "perk_1h_swift") -> 1.15f
            else -> 1f
        }
        val heroAttack = (24f + state.hero.prowess * 4.2f + weaponSkillVal * 0.20f + (weapon?.attackBonus ?: 16)) *
            perkAtkMult *
            (if (state.hero.culture == CultureId.VLANDIR && heroMounted) 1.15f else 1f)
        val heroArmor = (10f + (armor?.armorBonus ?: 10) + (shield?.armorBonus ?: 0) + (mount?.armorBonus ?: 0))
        val heroRanged = heroWeaponKind == WeaponKind.BOW && briefing.battleType != BattleType.TOURNAMENT

        playerUnits.add(
            BattleUnit(
                id = "hero_player",
                troopId = "hero",
                name = state.hero.name,
                isPlayerTeam = true,
                isHero = true,
                formation = if (heroMounted) TroopFormation.CAVALRY else TroopFormation.INFANTRY,
                tier = 6,
                x = ARENA_W / 2f,
                y = when {
                    isDefense -> 270f
                    isAssault -> 1240f
                    else -> 1180f
                },
                facingAngle = if (isDefense) PI.toFloat() / 2f else -PI.toFloat() / 2f,
                hp = state.hero.currentHp.toFloat().coerceAtLeast(if (briefing.battleType == BattleType.TOURNAMENT) 65f else 18f),
                maxHp = state.hero.maxHp.toFloat(),
                attack = heroAttack,
                armor = heroArmor,
                baseSpeed = heroSpeed.coerceIn(68f, 168f),
                attackRange = weapon?.range ?: if (heroWeaponKind == WeaponKind.POLEARM) 62f else 46f,
                isRanged = heroRanged,
                isMounted = heroMounted,
                hasShield = shield != null && !heroRanged && heroWeaponKind != WeaponKind.TWO_HANDED,
                colorHex = playerColor,
                culture = state.hero.culture,
                ammo = if (heroRanged) 36 else 0,
                maxAmmo = if (heroRanged) 36 else 0,
                weaponKind = heroWeaponKind,
                isAntiCavalry = heroWeaponKind == WeaponKind.POLEARM && !heroMounted,
                secondaryColorHex = state.hero.bannerSecondaryColorHex,
                bannerSigil = state.clan.bannerSigil ?: state.hero.culture.sigil
            )
        )

        var playerReserves: List<String> = emptyList()
        var enemyReserves: List<String> = emptyList()
        var playerTotalPool = 1
        var enemyTotalPool = 0

        if (briefing.battleType == BattleType.TOURNAMENT) {
            repeat(3) { i ->
                playerUnits.add(
                    BattleUnit(
                        id = "tourney_ally_$i",
                        troopId = "merc_sellsword",
                        name = "Arena Teammate",
                        isPlayerTeam = true,
                        formation = TroopFormation.INFANTRY,
                        tier = 3,
                        x = 580f + i * 210f,
                        y = 780f,
                        facingAngle = -PI.toFloat() / 2f,
                        hp = 115f, maxHp = 115f, attack = 24f, armor = 18f, baseSpeed = 104f,
                        attackRange = 40f, isRanged = false, isMounted = false, hasShield = true,
                        colorHex = playerColor
                    )
                )
            }
            val champNames = listOf("Sir Calen", "Gorgor the Bold", "Veyra Blade", "Tournament Champion")
            repeat(4) { i ->
                enemyUnits.add(
                    BattleUnit(
                        id = "tourney_enemy_$i",
                        troopId = "vla_sergeant",
                        name = champNames[i],
                        isPlayerTeam = false,
                        formation = TroopFormation.INFANTRY,
                        tier = 4,
                        x = 500f + i * 200f,
                        y = 220f,
                        facingAngle = PI.toFloat() / 2f,
                        hp = 120f + i * 15f, maxHp = 120f + i * 15f, attack = 25f + i * 2f, armor = 20f,
                        baseSpeed = 104f, attackRange = 42f, isRanged = false, isMounted = false, hasShield = true,
                        colorHex = enemyColor
                    )
                )
            }
            playerTotalPool = 4
            enemyTotalPool = 4
        } else {
            // Spawn Companions & Formation Captains (skip those dispatched on the overworld map)
            val activeCaptains = state.commanderRoles.filterKeys { !state.dispatchedCommanders.containsKey(it) }
            val boostedFormations = activeCaptains.values.toSet()

            var spawnedCaptains = 0
            state.clan.companionIds.forEachIndexed { idx, cid ->
                if (state.dispatchedCommanders.containsKey(cid)) return@forEachIndexed
                val cmp = WorldCatalog.findCommander(state, cid) ?: return@forEachIndexed
                spawnedCaptains++
                val assignedForm = state.commanderRoles[cid] ?: cmp.specialty
                val isMountedCap = !isDefense && (assignedForm == TroopFormation.CAVALRY || assignedForm == TroopFormation.HORSE_ARCHERS)
                val isRangedCap = assignedForm == TroopFormation.ARCHERS || assignedForm == TroopFormation.HORSE_ARCHERS
                playerUnits.add(
                    BattleUnit(
                        id = "cmp_$cid",
                        troopId = "companion",
                        name = cmp.name,
                        isPlayerTeam = true,
                        isCompanion = true,
                        formation = assignedForm,
                        tier = 5,
                        x = ARENA_W / 2f - 120f + (spawnedCaptains - 1) * 50f,
                        y = if (isDefense) 275f else 1200f,
                        facingAngle = if (isDefense) PI.toFloat() / 2f else -PI.toFloat() / 2f,
                        hp = cmp.maxHp.toFloat(),
                        maxHp = cmp.maxHp.toFloat(),
                        attack = cmp.attack.toFloat(),
                        armor = cmp.armor.toFloat(),
                        baseSpeed = if (isMountedCap) 132f else 78f,
                        attackRange = if (isRangedCap) 320f else if (isMountedCap) 56f else 44f,
                        isRanged = isRangedCap,
                        isMounted = isMountedCap,
                        hasShield = !isRangedCap,
                        colorHex = playerColor,
                        culture = cmp.culture,
                        ammo = if (isRangedCap) 28 else 0,
                        maxAmmo = if (isRangedCap) 28 else 0,
                        weaponKind = when {
                            isRangedCap -> WeaponKind.BOW
                            isMountedCap -> WeaponKind.POLEARM
                            else -> WeaponKind.ONE_HANDED
                        },
                        volleyPhaseOffset = Random.nextFloat() * 0.45f,
                        secondaryColorHex = state.hero.bannerSecondaryColorHex,
                        bannerSigil = state.clan.bannerSigil ?: state.hero.culture.sigil
                    )
                )
            }

            // Proportional Bannerlord 200-cap distribution (e.g. 200 vs 400 -> ~67 vs 133 active on field!)
            val expandedPlayerIds = expandStacksToTroopIds(state.playerTroops)
            val expandedEnemyIds = expandStacksToTroopIds(briefing.enemyTroops)
            val heroesAndCaptains = 1 + spawnedCaptains
            playerTotalPool = expandedPlayerIds.size + heroesAndCaptains
            enemyTotalPool = expandedEnemyIds.size

            val combinedPool = (playerTotalPool + enemyTotalPool).coerceAtLeast(1)
            val (maxPlayerTroopsSpawn, maxEnemyTroopsSpawn) = if (combinedPool <= MAX_TOTAL_BATTLE_UNITS) {
                expandedPlayerIds.size to expandedEnemyIds.size
            } else {
                val minP = min(playerTotalPool, 20)
                val minE = min(enemyTotalPool, 20)
                val pTotalBudget = ((MAX_TOTAL_BATTLE_UNITS * playerTotalPool.toFloat()) / combinedPool)
                    .roundToInt()
                    .coerceIn(minP, MAX_TOTAL_BATTLE_UNITS - minE)
                val eTotalBudget = MAX_TOTAL_BATTLE_UNITS - pTotalBudget
                (pTotalBudget - heroesAndCaptains).coerceAtLeast(0) to eTotalBudget.coerceAtLeast(1)
            }

            val pInitialIds = expandedPlayerIds.take(maxPlayerTroopsSpawn)
            playerReserves = expandedPlayerIds.drop(maxPlayerTroopsSpawn)

            val eInitialIds = expandedEnemyIds.take(maxEnemyTroopsSpawn)
            enemyReserves = expandedEnemyIds.drop(maxEnemyTroopsSpawn)

            playerUnits.addAll(
                spawnUnitsFromIds(
                    troopIds = pInitialIds,
                    isPlayer = true,
                    colorHex = playerColor,
                    culture = state.hero.culture,
                    battleType = briefing.battleType,
                    boostedFormations = boostedFormations,
                    idOffset = 0,
                    isReinforcement = false
                )
            )
            val spawnedEnemies = spawnUnitsFromIds(
                troopIds = eInitialIds,
                isPlayer = false,
                colorHex = enemyColor,
                culture = enemyFactionCulture,
                battleType = briefing.battleType,
                boostedFormations = emptySet(),
                idOffset = 0,
                isReinforcement = false
            )
            val isLordHost = briefing.enemyPartyId?.startsWith("lord_") == true || briefing.enemyFactionId != null
            enemyUnits.addAll(
                spawnedEnemies.mapIndexed { idx, unit ->
                    if (idx == 0 && isLordHost) {
                        unit.copy(
                            isCommanderLord = true,
                            secondaryColorHex = 0xFFD7AF5AL,
                            bannerSigil = enemyFactionCulture?.sigil
                        )
                    } else unit
                }
            )

            // Spawn Allied Marshal / Vassal Reinforcements joining the battle!
            if (briefing.alliedTroops.isNotEmpty()) {
                val roomLeft = (MAX_TOTAL_BATTLE_UNITS - (playerUnits.size + enemyUnits.size)).coerceAtLeast(0)
                val allyIds = expandStacksToTroopIds(briefing.alliedTroops).take(minOf(42, roomLeft.coerceAtLeast(10)))
                val allyUnits = spawnUnitsFromIds(
                    troopIds = allyIds,
                    isPlayer = true,
                    colorHex = 0xFF3E8E63L,
                    culture = state.hero.culture,
                    battleType = briefing.battleType,
                    boostedFormations = emptySet(),
                    idOffset = 5000,
                    isReinforcement = true
                ).mapIndexed { idx, u ->
                    val lordName = briefing.alliedLordNames.getOrNull(idx)
                    u.copy(
                        isAlliedReinforcement = true,
                        name = if (lordName != null) "$lordName (Ally)" else "${u.name} (Ally)",
                        secondaryColorHex = 0xFFD7AF5AL
                    )
                }
                playerUnits.addAll(allyUnits)
                playerTotalPool += allyUnits.size
            }
        }

        // Obstacles & Siege Walls scaled across 2400x1500
        val obstacles = mutableListOf<BattleObstacle>()
        var siegeGate: SiegeGateState? = null
        val gateY = 430f

        if (isAnySiege) {
            val baseGateHp = if (isDefense) 780f + engRating * 4f else 720f
            siegeGate = SiegeGateState(x = ARENA_W / 2f, y = gateY, width = 180f, hp = baseGateHp, maxHp = baseGateHp)
            // Wall segments spanning 2400f width, leaving breach gaps at x=480, x=1200 (gate), and x=1920
            val wallXs = listOf(
                80f, 175f, 270f, 365f,
                595f, 690f, 785f, 880f, 975f, 1060f,
                1340f, 1425f, 1520f, 1615f, 1710f, 1805f,
                2035f, 2130f, 2225f, 2320f
            )
            wallXs.forEach { wx ->
                obstacles.add(BattleObstacle(wx, gateY, 46f, ObstacleKind.CASTLE_WALL))
            }
        } else if (briefing.battleType != BattleType.TOURNAMENT) {
            repeat(18) { i ->
                val ox = 180f + (i * 122f) + Random.nextInt(-35, 35)
                val oy = 470f + (i % 4) * 145f + Random.nextInt(-30, 30)
                obstacles.add(
                    BattleObstacle(
                        ox.coerceIn(100f, ARENA_W - 100f),
                        oy.coerceIn(360f, ARENA_H - 360f),
                        radius = if (i % 3 == 0) 30f else 24f,
                        kind = if (i % 3 == 0) ObstacleKind.ROCK else ObstacleKind.TREE
                    )
                )
            }
        }

        val defaultHoldPoints = if (isDefense) {
            mapOf(
                TroopFormation.INFANTRY to (ARENA_W / 2f to 310f),
                TroopFormation.ARCHERS to (ARENA_W / 2f to 220f),
                TroopFormation.CAVALRY to (ARENA_W * 0.25f to 260f),
                TroopFormation.HORSE_ARCHERS to (ARENA_W * 0.75f to 260f)
            )
        } else {
            mapOf(
                TroopFormation.INFANTRY to (ARENA_W / 2f to 1010f),
                TroopFormation.ARCHERS to (ARENA_W / 2f to 1160f),
                TroopFormation.CAVALRY to (ARENA_W * 0.18f to 1100f),
                TroopFormation.HORSE_ARCHERS to (ARENA_W * 0.82f to 1100f)
            )
        }

        val defaultOrders = when {
            isDefense -> mapOf(
                TroopFormation.INFANTRY to FormationOrder.SHIELD_WALL,
                TroopFormation.ARCHERS to FormationOrder.HOLD_POSITION,
                TroopFormation.CAVALRY to FormationOrder.HOLD_POSITION,
                TroopFormation.HORSE_ARCHERS to FormationOrder.HOLD_POSITION
            )
            isAssault -> mapOf(
                TroopFormation.INFANTRY to FormationOrder.CHARGE,
                TroopFormation.ARCHERS to FormationOrder.HOLD_POSITION,
                TroopFormation.CAVALRY to FormationOrder.CHARGE,
                TroopFormation.HORSE_ARCHERS to FormationOrder.SKIRMISH
            )
            else -> mapOf(
                TroopFormation.INFANTRY to FormationOrder.SHIELD_WALL,
                TroopFormation.ARCHERS to FormationOrder.HOLD_POSITION,
                TroopFormation.CAVALRY to FormationOrder.FOLLOW_ME,
                TroopFormation.HORSE_ARCHERS to FormationOrder.SKIRMISH
            )
        }

        val arenaW = if (briefing.battleType == BattleType.TOURNAMENT) TOURNEY_W else ARENA_W
        val arenaH = if (briefing.battleType == BattleType.TOURNAMENT) TOURNEY_H else ARENA_H

        // Record any Faction Leader participating alongside OR against the Player in this battle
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
                    rulerNobles.firstOrNull { r ->
                        r.partyId == wp.id || wp.name.startsWith(r.name, ignoreCase = true)
                    }?.id
                }
                .distinct()
        } else emptyList()

        val initialBattle = BattleState(
            battleType = briefing.battleType,
            enemyName = briefing.enemyName,
            enemyPartyId = briefing.enemyPartyId,
            settlementId = briefing.settlementId,
            enemyFactionId = briefing.enemyFactionId,
            arenaWidth = arenaW,
            arenaHeight = arenaH,
            units = playerUnits + enemyUnits,
            obstacles = obstacles,
            siegeGate = siegeGate,
            orders = defaultOrders,
            holdPoints = defaultHoldPoints,
            isDeploymentPhase = briefing.battleType != BattleType.TOURNAMENT,
            initialEnemyStacks = briefing.enemyTroops,
            initialPlayerStacks = state.playerTroops,
            playerReserveQueue = playerReserves,
            enemyReserveQueue = enemyReserves,
            reinforcementWaveTimer = 5.5f,
            enemyTotalPoolCount = enemyTotalPool,
            playerTotalPoolCount = playerTotalPool,
            enemyFactionColorHex = enemyColor,
            enemyCulture = enemyFactionCulture,
            playerColorHex = playerColor,
            playerCulture = state.hero.culture,
            hasEscapeZones = briefing.battleType != BattleType.TOURNAMENT,
            participatingRulerIds = involvedRulerIds
        )
        return repositionPlayerFormationsToHoldPoints(initialBattle)
    }

    fun deployFormationAt(
        state: BattleState,
        selection: FormationSelection,
        arenaX: Float,
        arenaY: Float
    ): BattleState {
        val minDeployY = if (state.battleType == BattleType.SIEGE_DEFENSE) 80f else state.arenaHeight * 0.50f
        val maxDeployY = if (state.battleType == BattleType.SIEGE_DEFENSE) 390f else state.arenaHeight - 75f
        val clampedY = if (state.isDeploymentPhase) {
            arenaY.coerceIn(minDeployY, maxDeployY)
        } else {
            arenaY.coerceIn(80f, state.arenaHeight - 80f)
        }
        val clampedX = arenaX.coerceIn(90f, state.arenaWidth - 90f)
        val nextPoints = state.holdPoints.toMutableMap()
        val nextOrders = state.orders.toMutableMap()
        val targetFormations = formationsForSelection(selection)

        targetFormations.forEachIndexed { idx, f ->
            val offsetX = if (targetFormations.size > 1) (idx - 1.5f) * 180f else 0f
            nextPoints[f] = (clampedX + offsetX).coerceIn(90f, state.arenaWidth - 90f) to clampedY
            val existing = nextOrders[f]
            if (existing != FormationOrder.SHIELD_WALL &&
                existing != FormationOrder.FLANK_LEFT &&
                existing != FormationOrder.FLANK_RIGHT
            ) {
                nextOrders[f] = FormationOrder.HOLD_POSITION
            }
        }
        val updated = state.copy(holdPoints = nextPoints, orders = nextOrders)
        return if (state.isDeploymentPhase) {
            repositionPlayerFormationsToHoldPoints(updated, targetFormations.toSet())
        } else updated
    }

    fun applyTacticalPreset(state: BattleState, preset: TacticalPreset): BattleState {
        val cx = state.arenaWidth / 2f
        val isDef = state.battleType == BattleType.SIEGE_DEFENSE
        val frontY = if (isDef) 310f else state.arenaHeight * 0.67f
        val rearY = if (isDef) 200f else state.arenaHeight * 0.79f
        val wingY = if (isDef) 250f else state.arenaHeight * 0.72f

        val (orders, points) = when (preset) {
            TacticalPreset.BALANCED -> Pair(
                mapOf(
                    TroopFormation.INFANTRY to FormationOrder.SHIELD_WALL,
                    TroopFormation.ARCHERS to FormationOrder.HOLD_POSITION,
                    TroopFormation.CAVALRY to FormationOrder.FOLLOW_ME,
                    TroopFormation.HORSE_ARCHERS to FormationOrder.SKIRMISH
                ),
                mapOf(
                    TroopFormation.INFANTRY to (cx to frontY),
                    TroopFormation.ARCHERS to (cx to rearY),
                    TroopFormation.CAVALRY to (cx - 560f to wingY),
                    TroopFormation.HORSE_ARCHERS to (cx + 560f to wingY)
                )
            )
            TacticalPreset.HORSE_ARCHER_FLANK -> Pair(
                mapOf(
                    TroopFormation.INFANTRY to FormationOrder.SHIELD_WALL,
                    TroopFormation.ARCHERS to FormationOrder.HOLD_POSITION,
                    TroopFormation.CAVALRY to FormationOrder.FLANK_LEFT,
                    TroopFormation.HORSE_ARCHERS to FormationOrder.FLANK_RIGHT
                ),
                mapOf(
                    TroopFormation.INFANTRY to (cx to frontY),
                    TroopFormation.ARCHERS to (cx to rearY),
                    TroopFormation.CAVALRY to (260f to wingY),
                    TroopFormation.HORSE_ARCHERS to (state.arenaWidth - 260f to wingY)
                )
            )
            TacticalPreset.HAMMER_AND_ANVIL -> Pair(
                mapOf(
                    TroopFormation.INFANTRY to FormationOrder.SHIELD_WALL,
                    TroopFormation.ARCHERS to FormationOrder.HOLD_POSITION,
                    TroopFormation.CAVALRY to FormationOrder.FLANK_RIGHT,
                    TroopFormation.HORSE_ARCHERS to FormationOrder.FLANK_LEFT
                ),
                mapOf(
                    TroopFormation.INFANTRY to (cx to frontY - 40f),
                    TroopFormation.ARCHERS to (cx to rearY - 30f),
                    TroopFormation.CAVALRY to (state.arenaWidth - 260f to wingY),
                    TroopFormation.HORSE_ARCHERS to (260f to wingY)
                )
            )
            TacticalPreset.SHIELD_FORTRESS -> Pair(
                mapOf(
                    TroopFormation.INFANTRY to FormationOrder.SHIELD_WALL,
                    TroopFormation.ARCHERS to FormationOrder.HOLD_POSITION,
                    TroopFormation.CAVALRY to FormationOrder.HOLD_POSITION,
                    TroopFormation.HORSE_ARCHERS to FormationOrder.HOLD_POSITION
                ),
                mapOf(
                    TroopFormation.INFANTRY to (cx to frontY + 20f),
                    TroopFormation.ARCHERS to (cx to rearY - 20f),
                    TroopFormation.CAVALRY to (cx - 320f to wingY + 30f),
                    TroopFormation.HORSE_ARCHERS to (cx + 320f to wingY + 30f)
                )
            )
        }
        val next = state.copy(orders = orders, holdPoints = points)
        return if (state.isDeploymentPhase) repositionPlayerFormationsToHoldPoints(next) else next
    }

    private fun formationsForSelection(sel: FormationSelection): List<TroopFormation> = when (sel) {
        FormationSelection.ALL -> TroopFormation.entries
        FormationSelection.INFANTRY -> listOf(TroopFormation.INFANTRY)
        FormationSelection.ARCHERS -> listOf(TroopFormation.ARCHERS)
        FormationSelection.CAVALRY -> listOf(TroopFormation.CAVALRY)
        FormationSelection.HORSE_ARCHERS -> listOf(TroopFormation.HORSE_ARCHERS)
    }

    private fun repositionPlayerFormationsToHoldPoints(
        state: BattleState,
        onlyFormations: Set<TroopFormation> = TroopFormation.entries.toSet()
    ): BattleState {
        if (state.battleType == BattleType.TOURNAMENT) return state
        val isDef = state.battleType == BattleType.SIEGE_DEFENSE
        val groupedIndices = mutableMapOf<TroopFormation, MutableList<Int>>()
        state.units.forEachIndexed { idx, unit ->
            if (unit.isPlayerTeam && unit.alive && !unit.isHero && unit.formation in onlyFormations) {
                groupedIndices.getOrPut(unit.formation) { mutableListOf() }.add(idx)
            }
        }
        val updated = state.units.toMutableList()
        groupedIndices.forEach { (formation, indices) ->
            val anchor = state.holdPoints[formation] ?: return@forEach
            val cols = min(12, max(4, indices.size))
            indices.forEachIndexed { k, unitIdx ->
                val col = k % cols
                val row = k / cols
                val ux = (anchor.first + (col - (cols - 1) / 2f) * 38f).coerceIn(70f, state.arenaWidth - 70f)
                val uy = if (isDef) {
                    (anchor.second - row * 36f).coerceIn(70f, 390f)
                } else {
                    (anchor.second + row * 36f).coerceIn(state.arenaHeight * 0.52f, state.arenaHeight - 60f)
                }
                updated[unitIdx] = updated[unitIdx].copy(
                    x = ux,
                    y = uy,
                    facingAngle = if (isDef) PI.toFloat() / 2f else -PI.toFloat() / 2f
                )
            }
        }
        return state.copy(units = updated)
    }

    private fun expandStacksToTroopIds(stacks: List<PartyTroopStack>): List<String> {
        val list = mutableListOf<String>()
        stacks.forEach { st ->
            repeat(st.healthyCount.coerceAtLeast(0)) {
                list.add(st.troopId)
            }
        }
        return list
    }

    private fun spawnUnitsFromIds(
        troopIds: List<String>,
        isPlayer: Boolean,
        colorHex: Long,
        culture: CultureId?,
        battleType: BattleType,
        boostedFormations: Set<TroopFormation> = emptySet(),
        idOffset: Int = 0,
        isReinforcement: Boolean = false
    ): List<BattleUnit> {
        val isSiegeDefense = battleType == BattleType.SIEGE_DEFENSE
        val isSiegeAssault = battleType == BattleType.SIEGE_ASSAULT
        val spawnSouth = if (isSiegeDefense) !isPlayer else isPlayer

        return troopIds.mapIndexedNotNull { idx, tid ->
            val type = WorldCatalog.troops[tid] ?: return@mapIndexedNotNull null
            val col = idx % 20
            val row = idx / 20
            val baseX = 280f + col * 92f + Random.nextInt(-14, 15)
            val baseY = if (isReinforcement) {
                if (spawnSouth) ARENA_H - 70f - row * 28f else 70f + row * 28f
            } else if (spawnSouth) {
                if (isSiegeDefense) {
                    // Enemy siege attackers start south marching north
                    when (type.formation) {
                        TroopFormation.INFANTRY -> 1080f + row * 40f
                        TroopFormation.ARCHERS -> 1210f + row * 38f
                        else -> 1150f + row * 40f
                    }
                } else {
                    when (type.formation) {
                        TroopFormation.INFANTRY -> 1000f + row * 38f
                        TroopFormation.ARCHERS -> 1160f + row * 38f
                        TroopFormation.CAVALRY -> 1080f + row * 42f
                        TroopFormation.HORSE_ARCHERS -> 1110f + row * 42f
                    }
                }
            } else {
                if (isSiegeAssault || isSiegeDefense) {
                    // Defenders behind castle battlements (y=120..320)
                    when (type.formation) {
                        TroopFormation.ARCHERS, TroopFormation.HORSE_ARCHERS -> 305f - row * 28f
                        else -> 225f - row * 34f
                    }
                } else {
                    when (type.formation) {
                        TroopFormation.INFANTRY -> 380f - row * 38f
                        TroopFormation.ARCHERS -> 220f - row * 38f
                        TroopFormation.CAVALRY -> 310f - row * 40f
                        TroopFormation.HORSE_ARCHERS -> 280f - row * 40f
                    }
                }
            }

            val archerMult = if (isPlayer && culture == CultureId.BATTANIA && type.isRanged) 1.2f else 1f
            val armorMult = if (isPlayer && culture == CultureId.EMPIRE && type.formation == TroopFormation.INFANTRY) 1.15f else 1f
            val infantryAtkMult = if (isPlayer && culture == CultureId.STYRGJA && type.formation == TroopFormation.INFANTRY) 1.15f else 1f
            val captainMult = if (isPlayer && type.formation in boostedFormations) 1.18f else 1f
            val isUnitMounted = type.isMounted && !(isSiegeDefense && isPlayer)
            // Realistic tactical Bannerlord speeds
            val scaledSpeed = if (isUnitMounted) (type.speed * 0.76f).coerceIn(115f, 146f) else (type.speed * 0.72f).coerceIn(58f, 84f)
            val quiverMax = when {
                !type.isRanged -> 0
                type.formation == TroopFormation.HORSE_ARCHERS -> 28
                type.id == "bandit_raider" -> 16
                else -> 26
            }
            val wKind = type.weaponKind
            val throwCount = if (type.hasThrowing) 4 else 0

            BattleUnit(
                id = "${if (isPlayer) "p" else "e"}_${type.id}_${idOffset + idx}",
                troopId = type.id,
                name = type.name,
                isPlayerTeam = isPlayer,
                formation = type.formation,
                tier = type.tier,
                x = baseX.coerceIn(70f, ARENA_W - 70f),
                y = baseY.coerceIn(60f, ARENA_H - 60f),
                facingAngle = if (spawnSouth) -PI.toFloat() / 2f else PI.toFloat() / 2f,
                hp = type.maxHp.toFloat(),
                maxHp = type.maxHp.toFloat(),
                attack = type.attack * archerMult * infantryAtkMult * captainMult,
                armor = type.armor * armorMult * captainMult,
                baseSpeed = scaledSpeed,
                attackRange = if (wKind == WeaponKind.POLEARM) max(type.range, 54f) else type.range,
                isRanged = type.isRanged,
                isMounted = isUnitMounted,
                hasShield = type.hasShield,
                colorHex = colorHex,
                culture = type.culture ?: culture,
                ammo = quiverMax,
                maxAmmo = quiverMax,
                weaponKind = wKind,
                volleyPhaseOffset = (idx % 6) * 0.08f,
                isAntiCavalry = type.isAntiCavalry,
                throwingAmmo = throwCount,
                isCrossbow = type.isCrossbow
            )
        }
    }

    private fun angleDeltaAbs(a: Float, b: Float): Float {
        var d = abs(a - b)
        while (d > PI) d = abs(d - 2f * PI.toFloat())
        return d
    }

    fun triggerPlayerAttack(state: BattleState): BattleState {
        if (state.isFinished) return state
        val hero = state.heroUnit ?: return state
        if (!hero.alive || hero.attackCooldown > 0f) return state

        val newUnits = state.units.toMutableList()
        val newProjectiles = state.projectiles.toMutableList()
        val newParticles = state.particles.toMutableList()
        val newPops = state.damagePops.toMutableList()
        val killFeed = state.killFeed.toMutableList()
        var gate = state.siegeGate

        val heroIdx = newUnits.indexOfFirst { it.id == hero.id }
        if (heroIdx < 0) return state

        var hitAny = false
        var blockedAny = false
        var shake = state.screenShakeTimer
        var nextAmmo = hero.ammo
        var nextRanged = hero.isRanged

        if (hero.isRanged && nextAmmo > 0) {
            SoundManager.playArrowShoot()
            nextAmmo = (nextAmmo - 1).coerceAtLeast(0)
            if (nextAmmo == 0) {
                nextRanged = false
                newPops.add(DamagePop("OUT OF ARROWS!", hero.x, hero.y - 28f, 0xFFF3D58DL))
            }
            val arrowSpeed = 540f
            val vx = cos(hero.facingAngle) * arrowSpeed
            val vy = sin(hero.facingAngle) * arrowSpeed
            newProjectiles.add(
                BattleProjectile(
                    id = nextProjectileId("ph"),
                    isPlayerTeam = true,
                    x = hero.x + cos(hero.facingAngle) * 20f,
                    y = hero.y + sin(hero.facingAngle) * 20f,
                    vx = vx,
                    vy = vy,
                    damage = hero.attack,
                    lifeRemaining = 1.15f,
                    startX = hero.x,
                    startY = hero.y,
                    zHeight = if (hero.isMounted) 20f else 13f,
                    vz = 75f,
                    teamId = hero.teamId
                )
            )
        } else {
            // Directional Bannerlord weapon arcs: Polearm thrust, 2H 2-target cleave, or 1H crisp front duel!
            val speedMag = hypot(hero.vx, hero.vy)
            val isGallopCharge = hero.isMounted && hero.weaponKind == WeaponKind.POLEARM && speedMag > 85f
            val momentumMult = when (hero.weaponKind) {
                WeaponKind.POLEARM -> 1f + (speedMag / 98f).coerceAtMost(1.35f)
                else -> 1f + (speedMag / 160f).coerceAtMost(0.45f)
            }
            val (strikeReach, maxConeRad, maxTargets) = when (hero.weaponKind) {
                WeaponKind.POLEARM -> Triple(hero.attackRange + 36f, 0.50f, 1)
                WeaponKind.TWO_HANDED -> Triple(hero.attackRange + 24f, 1.12f, 2)
                else -> Triple(48f + 16f, 0.85f, 1)
            }

            if (gate != null && !gate.isBreached && abs(hero.x - gate.x) < gate.width / 2f + 30f && abs(hero.y - gate.y) < 58f) {
                val dmg = hero.attack * 1.35f
                gate = gate.copy(hp = (gate.hp - dmg).coerceAtLeast(0f))
                hitAny = true
                spawnSparks(newParticles, hero.x, gate.y, 0xFFD9A64AL, 6)
                newPops.add(DamagePop("-${dmg.toInt()}", gate.x, gate.y - 20f, 0xFFF3D58DL))
                if (gate.isBreached) killFeed.add(0, "${hero.name} shattered the fortress gate!")
            }

            val candidates = newUnits.mapIndexedNotNull { idx, t ->
                if (!t.alive || t.teamId == hero.teamId) return@mapIndexedNotNull null
                val d = hypot(t.x - hero.x, t.y - hero.y)
                if (d > strikeReach) return@mapIndexedNotNull null
                val dirAng = atan2(t.y - hero.y, t.x - hero.x)
                val angDiff = angleDeltaAbs(dirAng, hero.facingAngle)
                if (angDiff <= maxConeRad) Triple(idx, t, d) else null
            }.sortedBy { it.third }.take(maxTargets)

            candidates.forEach { (idx, target, _) ->
                hitAny = true
                if (target.isBlocking) blockedAny = true
                val isFlank = isFlankingStrike(hero.x, hero.y, target)
                val flankMult = if (isFlank) 1.30f else 1f
                val rawDmg = hero.attack * momentumMult * flankMult
                val blockPenalty = when {
                    target.isBlocking && !isFlank && hero.weaponKind == WeaponKind.TWO_HANDED -> 0.62f
                    target.isBlocking && !isFlank -> 0.38f
                    else -> 1f
                }
                val mitigated = (rawDmg - target.armor * 0.35f).coerceAtLeast(7f) * blockPenalty
                val nextHp = target.hp - mitigated
                spawnSparks(newParticles, target.x, target.y, if (target.isBlocking) 0xFFF3D58DL else 0xFFB82B2BL, 5)
                val label = when {
                    isGallopCharge -> "COUCHED LANCE -${mitigated.toInt()}!"
                    isFlank -> "FLANK -${mitigated.toInt()}!"
                    else -> "-${mitigated.toInt()}"
                }
                newPops.add(
                    DamagePop(
                        text = label,
                        x = target.x,
                        y = target.y - 22f,
                        colorHex = if (isGallopCharge || isFlank) 0xFFFFD166L else 0xFFF5ECE0L
                    )
                )
                if (isGallopCharge || isFlank) shake = max(shake, 0.16f)
                if (nextHp <= 0f) {
                    val slain = target.isCommanderLord && state.battleType != BattleType.TOURNAMENT && Random.nextFloat() < 0.14f
                    newUnits[idx] = target.copy(hp = 0f, alive = false, hitFlashTimer = 0.2f, hitRecoilTimer = 0.24f, deathTimer = 6.5f, slainInBattle = slain)
                    killFeed.add(0, if (slain) "CRITICAL! ${hero.name} slew ${target.name} in battle!" else "${hero.name} slew ${target.name}")
                } else {
                    newUnits[idx] = target.copy(hp = nextHp, hitFlashTimer = 0.16f, hitRecoilTimer = 0.20f)
                }
            }
            when {
                blockedAny -> SoundManager.playShieldBlock()
                hitAny -> SoundManager.playSwordClash()
                else -> SoundManager.playSwordSwing()
            }
        }

        val cooldown = when (hero.weaponKind) {
            WeaponKind.BOW -> 0.56f
            WeaponKind.TWO_HANDED -> 0.58f
            WeaponKind.POLEARM -> 0.54f
            WeaponKind.ONE_HANDED -> 0.42f
        }
        val swingDur = when (hero.weaponKind) {
            WeaponKind.BOW -> 0.30f
            WeaponKind.TWO_HANDED -> 0.44f
            WeaponKind.POLEARM -> 0.40f
            WeaponKind.ONE_HANDED -> 0.36f
        }
        newUnits[heroIdx] = hero.copy(
            ammo = nextAmmo,
            isRanged = nextRanged,
            attackCooldown = cooldown,
            swingAnimTimer = swingDur
        )
        return state.copy(
            units = newUnits,
            projectiles = newProjectiles,
            particles = newParticles.takeLast(90),
            damagePops = newPops.takeLast(24),
            siegeGate = gate,
            screenShakeTimer = shake,
            killFeed = killFeed.take(6)
        )
    }

    /**
     * Tactical Guard-Break / Shield Shove (Single Target Front Cone — NO cheap AoE damage!):
     * Staggers the single closest front enemy, breaks their guard, and pushes them back cleanly.
     * For Bow users, looses a high-velocity Piercing Bodkin Shot.
     */
    fun triggerPlayerPowerStrike(state: BattleState): BattleState {
        if (state.isFinished || state.isDeploymentPhase || state.heroSpecialCooldown > 0f) return state
        val hero = state.heroUnit ?: return state
        if (!hero.alive) return state

        val newUnits = state.units.toMutableList()
        val newProjectiles = state.projectiles.toMutableList()
        val newParticles = state.particles.toMutableList()
        val newPops = state.damagePops.toMutableList()
        val killFeed = state.killFeed.toMutableList()
        var gate = state.siegeGate
        val heroIdx = newUnits.indexOfFirst { it.id == hero.id }
        if (heroIdx < 0) return state

        var nextAmmo = hero.ammo
        if (hero.isRanged && nextAmmo > 0) {
            SoundManager.playArrowShoot()
            nextAmmo = (nextAmmo - 1).coerceAtLeast(0)
            val ang = hero.facingAngle
            newProjectiles.add(
                BattleProjectile(
                    id = nextProjectileId("pp"),
                    isPlayerTeam = true,
                    x = hero.x + cos(ang) * 20f,
                    y = hero.y + sin(ang) * 20f,
                    vx = cos(ang) * 680f,
                    vy = sin(ang) * 680f,
                    damage = hero.attack * 1.65f,
                    lifeRemaining = 1.1f,
                    startX = hero.x,
                    startY = hero.y,
                    zHeight = if (hero.isMounted) 20f else 14f,
                    vz = 55f,
                    teamId = hero.teamId
                )
            )
            newPops.add(DamagePop("PIERCING SHOT!", hero.x, hero.y - 26f, 0xFFF3D58DL))
        } else {
            SoundManager.playHeavyBash()
            val reach = 74f
            if (gate != null && !gate.isBreached && abs(hero.x - gate.x) < gate.width / 2f + 40f && abs(hero.y - gate.y) < 65f) {
                val gDmg = hero.attack * 1.85f
                gate = gate.copy(hp = (gate.hp - gDmg).coerceAtLeast(0f))
                spawnSparks(newParticles, gate.x, gate.y, 0xFFD9A64AL, 10)
                newPops.add(DamagePop("RAM -${gDmg.toInt()}!", gate.x, gate.y - 24f, 0xFFFFD166L))
            }

            // Narrow front cone (<= 0.70 rad), SINGLE closest enemy only (NO 360 AoE!)
            val closestFront = newUnits.mapIndexedNotNull { idx, t ->
                if (!t.alive || t.teamId == hero.teamId) return@mapIndexedNotNull null
                val d = hypot(t.x - hero.x, t.y - hero.y)
                if (d > reach) return@mapIndexedNotNull null
                val dirAng = atan2(t.y - hero.y, t.x - hero.x)
                if (angleDeltaAbs(dirAng, hero.facingAngle) <= 0.72f) Triple(idx, t, d) else null
            }.minByOrNull { it.third }

            if (closestFront != null) {
                val (idx, target, d) = closestFront
                val staggerDmg = (hero.attack * 0.75f - target.armor * 0.15f).coerceAtLeast(8f)
                val nextHp = target.hp - staggerDmg
                val dirX = if (d > 1f) (target.x - hero.x) / d else cos(hero.facingAngle)
                val dirY = if (d > 1f) (target.y - hero.y) / d else sin(hero.facingAngle)
                val px = (target.x + dirX * 36f).coerceIn(30f, state.arenaWidth - 30f)
                val py = (target.y + dirY * 36f).coerceIn(30f, state.arenaHeight - 30f)
                spawnSparks(newParticles, target.x, target.y, 0xFFD9A64AL, 7)
                newPops.add(DamagePop("GUARD BREAK -${staggerDmg.toInt()}!", target.x, target.y - 24f, 0xFFFFD166L))
                if (nextHp <= 0f) {
                    val slain = target.isCommanderLord && state.battleType != BattleType.TOURNAMENT && Random.nextFloat() < 0.14f
                    newUnits[idx] = target.copy(hp = 0f, alive = false, hitFlashTimer = 0.25f, hitRecoilTimer = 0.28f, deathTimer = 6.5f, slainInBattle = slain)
                    killFeed.add(0, if (slain) "CRITICAL! ${hero.name} felled ${target.name} permanently!" else "${hero.name} staggered & felled ${target.name}!")
                } else {
                    newUnits[idx] = target.copy(
                        x = px, y = py,
                        hp = nextHp,
                        isBlocking = false,
                        attackCooldown = 1.3f,
                        hitFlashTimer = 0.22f,
                        hitRecoilTimer = 0.28f
                    )
                }
            } else {
                spawnSparks(newParticles, hero.x + cos(hero.facingAngle) * 28f, hero.y + sin(hero.facingAngle) * 28f, 0xFFF3D58DL, 5)
            }
        }

        newUnits[heroIdx] = hero.copy(ammo = nextAmmo, attackCooldown = 0.45f, swingAnimTimer = 0.30f)
        return state.copy(
            units = newUnits,
            projectiles = newProjectiles,
            particles = newParticles.takeLast(90),
            damagePops = newPops.takeLast(24),
            siegeGate = gate,
            heroSpecialCooldown = 5.0f,
            screenShakeTimer = 0.16f,
            killFeed = killFeed.take(6)
        )
    }

    fun triggerRallyHorn(state: BattleState): BattleState {
        if (state.isFinished || state.rallyCooldown > 0f) return state
        val hero = state.heroUnit ?: return state
        if (!hero.alive) return state
        SoundManager.playWarHorn()
        val feed = (listOf("${hero.name} sounded the War Horn! (+25% Attack & Speed)") + state.killFeed).take(6)
        val pops = (state.damagePops + DamagePop("WAR HORN!", hero.x, hero.y - 28f, 0xFFF3D58DL)).takeLast(24)
        return state.copy(
            rallyCooldown = 14f,
            rallyActiveTimer = 5f,
            damagePops = pops,
            killFeed = feed
        )
    }

    private fun isFlankingStrike(attackerX: Float, attackerY: Float, target: BattleUnit): Boolean {
        val toAttackerAng = atan2(attackerY - target.y, attackerX - target.x)
        var diff = abs(toAttackerAng - target.facingAngle)
        while (diff > PI) diff = abs(diff - 2f * PI.toFloat())
        return diff > 1.35f // Outside ~77 deg front cone
    }

    private fun spawnSparks(list: MutableList<BattleParticle>, x: Float, y: Float, colorHex: Long, count: Int) {
        repeat(count) {
            val ang = Random.nextFloat() * 2f * PI.toFloat()
            val spd = 45f + Random.nextFloat() * 110f
            val life = 0.25f + Random.nextFloat() * 0.25f
            list.add(
                BattleParticle(
                    x = x,
                    y = y,
                    vx = cos(ang) * spd,
                    vy = sin(ang) * spd,
                    colorHex = colorHex,
                    radius = 2.5f + Random.nextFloat() * 2.5f,
                    life = life,
                    maxLife = life
                )
            )
        }
    }

    fun stepBattle(state: BattleState, rawDt: Float): BattleState {
        if (state.isFinished || state.isDeploymentPhase) return state
        val dt = (rawDt * state.battleSpeed).coerceAtMost(0.05f)

        val units = state.units.toMutableList()
        val projectiles = state.projectiles.toMutableList()
        val nextParticles = if (state.particles.isEmpty()) {
            mutableListOf()
        } else {
            ArrayList<BattleParticle>(state.particles.size).apply {
                for (pt in state.particles) {
                    val rem = pt.life - dt
                    if (rem > 0f) add(pt.copy(x = pt.x + pt.vx * dt, y = pt.y + pt.vy * dt, life = rem))
                }
            }
        }
        val nextPops = if (state.damagePops.isEmpty()) {
            mutableListOf()
        } else {
            ArrayList<DamagePop>(state.damagePops.size).apply {
                for (dp in state.damagePops) {
                    val rem = dp.life - dt
                    if (rem > 0f) add(dp.copy(y = dp.y - 26f * dt, life = rem))
                }
            }
        }
        val killFeed = state.killFeed.toMutableList()
        var gate = state.siegeGate
        val rallyActive = state.rallyActiveTimer > 0f

        val scratch = stepScratch.get() ?: BattleStepScratch()
        val resolveOut = scratch.resolveOut

        val heroIdx = units.indexOfFirst { it.isHero }
        val hero = if (heroIdx >= 0) units[heroIdx] else null

        val nextVolleyTimer = (state.volleySyncTimer + dt) % 2.8f

        // 1. Update Hero movement & facing: horses always steer cleanly into travel direction;
        // on foot, face movement direction when running freely, or lock onto camera aim when blocking/aiming/striking.
        if (hero != null && hero.alive) {
            val joyMag = hypot(state.joystickDx, state.joystickDy)
            val aimAngle = state.heroAimAngle
            val moveAng = if (joyMag > 0.08f) atan2(state.joystickDy, state.joystickDx) else hero.facingAngle
            val aimDiff = if (aimAngle != null && joyMag > 0.08f) angleDeltaAbs(moveAng, aimAngle) else 0f
            val dirSpeedMult = when {
                hero.isMounted && joyMag > 0.08f -> {
                    val turnRatio = (angleDeltaAbs(hero.facingAngle, moveAng) / PI.toFloat()).coerceIn(0f, 1f)
                    1f - turnRatio * 0.28f
                }
                aimAngle == null || joyMag <= 0.08f -> 1f
                state.heroBlocking && aimDiff > 2.05f -> 0.78f
                state.heroBlocking && aimDiff > 0.90f -> 0.88f
                else -> 1f
            }
            val speedFactor = (if (state.heroBlocking) 0.54f else 1f) * (if (rallyActive) 1.18f else 1f) * dirSpeedMult
            val targetVx = if (joyMag > 0.08f) state.joystickDx * hero.baseSpeed * speedFactor else 0f
            val targetVy = if (joyMag > 0.08f) state.joystickDy * hero.baseSpeed * speedFactor else 0f
            val accel = if (hero.isMounted) min(1f, dt * 5.2f) else min(1f, dt * 11.5f)
            val vx = hero.vx + (targetVx - hero.vx) * accel
            val vy = hero.vy + (targetVy - hero.vy) * accel
            var nx = (hero.x + vx * dt).coerceIn(30f, state.arenaWidth - 30f)
            var ny = (hero.y + vy * dt).coerceIn(30f, state.arenaHeight - 30f)

            val desiredFacing = when {
                hero.isMounted && joyMag > 0.08f -> moveAng
                hero.isMounted -> if (hero.isRanged && aimAngle != null) aimAngle else hero.facingAngle
                aimAngle != null && (state.heroBlocking || hero.isRanged || hero.swingAnimTimer > 0f) -> aimAngle
                joyMag > 0.08f -> moveAng
                else -> hero.facingAngle
            }
            val turnAlpha = min(1f, dt * (if (hero.isMounted) 7.4f else 13.0f))
            val angle = lerpAngleRad(hero.facingAngle, desiredFacing, turnAlpha)

            resolveCollisionsOut(nx, ny, 16f, state.obstacles, gate, resolveOut)
            nx = resolveOut[0]
            ny = resolveOut[1]

            units[heroIdx] = hero.copy(
                x = nx, y = ny, vx = vx, vy = vy,
                facingAngle = angle,
                isBlocking = state.heroBlocking && hero.hasShield,
                attackCooldown = (hero.attackCooldown - dt).coerceAtLeast(0f),
                swingAnimTimer = (hero.swingAnimTimer - dt).coerceAtLeast(0f),
                hitFlashTimer = (hero.hitFlashTimer - dt).coerceAtLeast(0f),
                hitRecoilTimer = (hero.hitRecoilTimer - dt).coerceAtLeast(0f)
            )
        } else if (hero != null && !hero.alive && hero.deathTimer > 0f) {
            units[heroIdx] = hero.copy(
                vx = hero.vx * 0.85f,
                vy = hero.vy * 0.85f,
                hitFlashTimer = (hero.hitFlashTimer - dt).coerceAtLeast(0f),
                hitRecoilTimer = (hero.hitRecoilTimer - dt).coerceAtLeast(0f),
                deathTimer = (hero.deathTimer - dt).coerceAtLeast(0f)
            )
        }

        // Single-pass alive stats + spatial hash grid & team index population
        scratch.prepare(units.size, state.arenaWidth, state.arenaHeight)
        var alivePlayerTotal = 0
        var aliveEnemyTotal = 0
        var enemySumX = 0f
        var enemySumY = 0f
        var enemyInfFrontY = Float.NEGATIVE_INFINITY
        var hasInfFront = false
        var hasMultiTeam = false
        for (idx in units.indices) {
            val u = units[idx]
            if (!u.alive) continue
            if (u.teamId != 0 && u.teamId != 1) hasMultiTeam = true
            scratch.insert(idx, u.x, u.y, u.teamId)
            if (u.isPlayerTeam) {
                alivePlayerTotal++
            } else {
                aliveEnemyTotal++
                enemySumX += u.x
                enemySumY += u.y
                if (u.formation == TroopFormation.INFANTRY && u.y > enemyInfFrontY) {
                    enemyInfFrontY = u.y
                    hasInfFront = true
                }
            }
        }
        val curPlayerCount = alivePlayerTotal + state.playerReserveQueue.size
        val curEnemyCount = aliveEnemyTotal + state.enemyReserveQueue.size
        val massEnemyRout = state.hasEscapeZones && state.enemyReserveQueue.isEmpty() && curEnemyCount > 0 && state.elapsedSeconds > 1.5f && (
            (curEnemyCount <= max(2, (state.enemyTotalPoolCount * 0.22f).toInt()) && curPlayerCount > curEnemyCount) ||
                (curPlayerCount >= curEnemyCount * 3 && curEnemyCount <= 8)
            )
        val enemyCenterX = if (aliveEnemyTotal > 0) enemySumX / aliveEnemyTotal else state.arenaWidth / 2f
        val enemyCenterY = if (aliveEnemyTotal > 0) enemySumY / aliveEnemyTotal else 260f
        if (!hasInfFront) enemyInfFrontY = enemyCenterY

        var announcedRout = false

        // 2. Update AI Units
        for (i in units.indices) {
            val u = units[i]
            if (u.isHero) continue
            if (!u.alive) {
                if (u.deathTimer > 0f) {
                    units[i] = u.copy(
                        vx = u.vx * 0.84f,
                        vy = u.vy * 0.84f,
                        hitFlashTimer = (u.hitFlashTimer - dt).coerceAtLeast(0f),
                        hitRecoilTimer = (u.hitRecoilTimer - dt).coerceAtLeast(0f),
                        deathTimer = (u.deathTimer - dt).coerceAtLeast(0f)
                    )
                }
                continue
            }

            val nextCd = (u.attackCooldown - dt).coerceAtLeast(0f)
            val nextSwing = (u.swingAnimTimer - dt).coerceAtLeast(0f)
            val nextFlash = (u.hitFlashTimer - dt).coerceAtLeast(0f)
            val nextRecoil = (u.hitRecoilTimer - dt).coerceAtLeast(0f)

            val lordLowHpRout = state.hasEscapeZones && !u.isPlayerTeam && u.isCommanderLord &&
                u.hp < u.maxHp * 0.35f && curEnemyCount <= curPlayerCount
            val nowRouting = u.isRouting || (!u.isPlayerTeam && (massEnemyRout || lordLowHpRout))
            if (nowRouting && !u.isRouting && !announcedRout && killFeed.size < 6) {
                announcedRout = true
                killFeed.add(0, "Enemy morale breaks — troops flee toward the Escape Zone!")
            }

            val nearestEnemyIdx = if (!hasMultiTeam && (u.teamId == 0 || u.teamId == 1)) {
                val candArr = if (u.teamId == 0) scratch.team1Alive else scratch.team0Alive
                val candCount = if (u.teamId == 0) scratch.team1Count else scratch.team0Count
                findNearestEnemyFromIndices(u, units, candArr, candCount)
            } else {
                findNearestEnemyFromIndices(u, units, scratch.allAlive, scratch.allAliveCount)
            }
            val enemy = if (nearestEnemyIdx >= 0) units[nearestEnemyIdx] else null

            val order = if (u.isPlayerTeam) {
                state.orders[u.formation] ?: FormationOrder.CHARGE
            } else {
                when {
                    state.battleType == BattleType.SIEGE_ASSAULT && u.isRanged -> FormationOrder.HOLD_POSITION
                    u.formation == TroopFormation.HORSE_ARCHERS && u.isRanged -> FormationOrder.SKIRMISH
                    u.formation == TroopFormation.ARCHERS && u.isRanged -> FormationOrder.SKIRMISH
                    u.formation == TroopFormation.CAVALRY && u.isMounted -> FormationOrder.FLANK_RIGHT
                    else -> FormationOrder.CHARGE
                }
            }

            var moveX = 0f
            var moveY = 0f
            var blocking = false
            var facing = u.facingAngle
            var usedAttack = false
            var curAmmo = u.ammo
            var curThrowAmmo = u.throwingAmmo
            var curRanged = u.isRanged
            var curRange = u.attackRange
            var curWeaponKind = u.weaponKind
            var bracedNow = false
            var horseHaltedByPike = false
            var selfHpAfterBrace = u.hp

            if (nowRouting) {
                val escapeTargetY = if (state.battleType == BattleType.SIEGE_DEFENSE) state.arenaHeight - 24f else 24f
                val edx = 0f
                val edy = escapeTargetY - u.y
                val edist = abs(edy).coerceAtLeast(1f)
                moveX = edx
                moveY = edy / edist
                facing = atan2(moveY, moveX)
            } else if (enemy != null) {
                val dx = enemy.x - u.x
                val dy = enemy.y - u.y
                val dist = hypot(dx, dy)
                facing = atan2(dy, dx)

                val curGate = gate
                val isSiegeAttacker = (state.battleType == BattleType.SIEGE_ASSAULT && u.isPlayerTeam) ||
                    (state.battleType == BattleType.SIEGE_DEFENSE && !u.isPlayerTeam)
                if (curGate != null && !curGate.isBreached && isSiegeAttacker && !u.isRanged &&
                    u.y > curGate.y + 18f && abs(u.x - curGate.x) < 170f
                ) {
                    val gDist = hypot(curGate.x - u.x, curGate.y - u.y)
                    if (gDist < 62f) {
                        if (nextCd <= 0f) {
                            val nextGate = curGate.copy(hp = (curGate.hp - u.attack * 0.85f).coerceAtLeast(0f))
                            gate = nextGate
                            usedAttack = true
                            SoundManager.playHeavyBash()
                            if (nextGate.isBreached) killFeed.add(0, "The fortress gate is breached!")
                        }
                    } else {
                        moveX = (curGate.x - u.x) / gDist
                        moveY = (curGate.y - u.y) / gDist
                    }
                } else {
                    when (order) {
                        FormationOrder.FOLLOW_ME -> {
                            val anchor = hero?.takeIf { it.alive }
                            if (anchor != null) {
                                val adx = anchor.x - u.x
                                val ady = anchor.y + 52f - u.y
                                val adist = hypot(adx, ady)
                                if (adist > 75f) {
                                    moveX = adx / adist; moveY = ady / adist
                                }
                            }
                        }
                        FormationOrder.HOLD_POSITION, FormationOrder.SHIELD_WALL -> {
                            blocking = (order == FormationOrder.SHIELD_WALL && u.hasShield)
                            val hold = if (u.isPlayerTeam) state.holdPoints[u.formation] else null
                            if (hold != null) {
                                val hdx = hold.first - u.x
                                val hdy = hold.second - u.y
                                val hdist = hypot(hdx, hdy)
                                if (hdist > 65f) {
                                    moveX = hdx / hdist; moveY = hdy / hdist
                                }
                            }
                            if (dist <= curRange + 22f && !curRanged) {
                                moveX = dx / dist.coerceAtLeast(1f)
                                moveY = dy / dist.coerceAtLeast(1f)
                            }
                        }
                        FormationOrder.SKIRMISH -> {
                            if (curRanged && u.isMounted) {
                                // Cantabrian Circle & active kiting evade if enemies close inside 148f
                                val invD = 1f / dist.coerceAtLeast(1f)
                                val radX = dx * invD
                                val radY = dy * invD
                                val tanX = -radY
                                val tanY = radX
                                if (dist < 148f) {
                                    moveX = -radX * 0.88f + tanX * 0.45f
                                    moveY = -radY * 0.88f + tanY * 0.45f
                                } else {
                                    val idealDist = 245f
                                    val radialPush = when {
                                        dist < idealDist - 35f -> -0.78f
                                        dist > idealDist + 55f -> 0.72f
                                        else -> 0.04f
                                    }
                                    moveX = tanX * 0.86f + radX * radialPush
                                    moveY = tanY * 0.86f + radY * radialPush
                                }
                                val mNorm = hypot(moveX, moveY).coerceAtLeast(1f)
                                moveX /= mNorm
                                moveY /= mNorm
                            } else if (curRanged) {
                                // Foot Archers keep standoff behind infantry line & pull back if melee rushes
                                val desiredLineY = if (!u.isPlayerTeam) (enemyInfFrontY - 115f).coerceAtLeast(90f) else u.y
                                if (dist < 165f) {
                                    moveX = -dx / dist.coerceAtLeast(1f)
                                    moveY = -dy / dist.coerceAtLeast(1f)
                                } else if (dist > curRange * 0.92f) {
                                    moveX = dx / dist.coerceAtLeast(1f)
                                    moveY = dy / dist.coerceAtLeast(1f)
                                } else if (!u.isPlayerTeam && abs(u.y - desiredLineY) > 70f) {
                                    moveY = if (u.y > desiredLineY) -0.45f else 0.45f
                                }
                            } else {
                                // Out of ammo -> switch to charge!
                                moveX = dx / dist.coerceAtLeast(1f)
                                moveY = dy / dist.coerceAtLeast(1f)
                            }
                        }
                        FormationOrder.CHARGE -> {
                            val minEngageDist = if (u.isMounted) curRange * 0.72f else max(22f, curRange * 0.78f)
                            if (dist > minEngageDist) {
                                moveX = dx / dist.coerceAtLeast(1f)
                                moveY = dy / dist.coerceAtLeast(1f)
                            } else if (!u.isMounted && dist > 14f && nextCd > 0.25f) {
                                val strafeSign = if ((u.id.hashCode() and 1) == 0) 1f else -1f
                                moveX = (-dy / dist) * 0.28f * strafeSign
                                moveY = (dx / dist) * 0.28f * strafeSign
                            }
                            if (!curRanged && u.hasShield && ((dist in 60f..340f) || (dist <= curRange + 16f && nextCd > 0.28f))) {
                                blocking = true
                            }
                        }
                        FormationOrder.FLANK_LEFT, FormationOrder.FLANK_RIGHT -> {
                            val dir = if (order == FormationOrder.FLANK_LEFT) -1f else 1f
                            val flankX = (enemyCenterX + dir * 470f).coerceIn(110f, state.arenaWidth - 110f)
                            val flankY = (enemyCenterY + if (u.isPlayerTeam) -15f else 15f).coerceIn(95f, state.arenaHeight - 140f)
                            val pastMid = if (u.isPlayerTeam) u.y > enemyCenterY + 55f else u.y < enemyCenterY - 55f
                            val stillSweeping = abs(u.x - flankX) > 140f && pastMid
                            if (stillSweeping) {
                                val fdx = flankX - u.x
                                val fdy = flankY - u.y
                                val fdist = hypot(fdx, fdy).coerceAtLeast(1f)
                                moveX = fdx / fdist
                                moveY = fdy / fdist
                            } else if (curRanged) {
                                if (u.isMounted) {
                                    val invD = 1f / dist.coerceAtLeast(1f)
                                    val radX = dx * invD; val radY = dy * invD
                                    val tanX = -radY * dir; val tanY = radX * dir
                                    val push = if (dist < 148f) -0.92f else if (dist < 200f) -0.65f else if (dist > 290f) 0.7f else 0f
                                    moveX = tanX + radX * push
                                    moveY = tanY + radY * push
                                    val mn = hypot(moveX, moveY).coerceAtLeast(1f)
                                    moveX /= mn; moveY /= mn
                                } else if (dist < 175f) {
                                    moveX = -dx / dist.coerceAtLeast(1f)
                                    moveY = -dy / dist.coerceAtLeast(1f)
                                } else if (dist > curRange * 0.85f) {
                                    moveX = dx / dist.coerceAtLeast(1f)
                                    moveY = dy / dist.coerceAtLeast(1f)
                                }
                            } else if (dist > curRange * 0.80f) {
                                moveX = dx / dist.coerceAtLeast(1f)
                                moveY = dy / dist.coerceAtLeast(1f)
                            }
                        }
                    }

                    // Pike & Spear Anti-Cavalry Brace State
                    if (!u.isMounted && !curRanged && (u.isAntiCavalry || curWeaponKind == WeaponKind.POLEARM) &&
                        enemy.isMounted && dist < 175f
                    ) {
                        bracedNow = true
                        if (order == FormationOrder.HOLD_POSITION || order == FormationOrder.SHIELD_WALL) {
                            moveX *= 0.25f
                            moveY *= 0.25f
                        }
                    }

                    // Throwing Skirmisher Volley (Wildlings, Brigands, Aserai Skirmishers, Legionaries, Faris)
                    if (!usedAttack && !curRanged && curThrowAmmo > 0 && dist in 58f..215f && nextCd <= 0f) {
                        usedAttack = true
                        curThrowAmmo -= 1
                        SoundManager.playArrowShoot()
                        val javSpeed = 455f
                        val ang = facing + (Random.nextFloat() - 0.5f) * 0.07f
                        val flightTime = (dist / javSpeed).coerceIn(0.10f, 0.65f)
                        val javVz = (110f * flightTime + 4f).coerceIn(16f, 82f)
                        projectiles.add(
                            BattleProjectile(
                                id = nextProjectileId("j"),
                                isPlayerTeam = u.isPlayerTeam,
                                x = u.x + cos(ang) * 14f,
                                y = u.y + sin(ang) * 14f,
                                vx = cos(ang) * javSpeed,
                                vy = sin(ang) * javSpeed,
                                damage = u.attack * 1.24f,
                                lifeRemaining = flightTime + 0.25f,
                                startX = u.x,
                                startY = u.y,
                                zHeight = if (u.isMounted) 19f else 14f,
                                vz = javVz,
                                teamId = u.teamId,
                                isJavelin = true,
                                armorPierce = 0.22f
                            )
                        )
                    }

                    // Combat Attack & Volley Check
                    val volleyWindowOpen = if (!u.isMounted && u.formation == TroopFormation.ARCHERS) {
                        ((nextVolleyTimer + u.volleyPhaseOffset) % 2.8f) < 0.42f || dist < 175f
                    } else true

                    if (!usedAttack && dist <= curRange && nextCd <= 0f && (!curRanged || volleyWindowOpen)) {
                        usedAttack = true
                        if (!curRanged) blocking = false
                        val atkBuff = if (u.isPlayerTeam && rallyActive) 1.25f else 1f
                        if (curRanged && curAmmo > 0) {
                            curAmmo -= 1
                            SoundManager.playArrowShoot()
                            val projSpeed = when {
                                u.isCrossbow -> 595f
                                u.isMounted -> 485f
                                else -> 515f
                            }
                            val haSkillBonus = if (u.isMounted && u.isPlayerTeam && u.tier >= 4) 0.04f else 0.085f
                            val spread = (Random.nextFloat() - 0.5f) * (if (u.isCrossbow) 0.045f else haSkillBonus)
                            val ang = facing + spread
                            val flightTime = (dist / projSpeed).coerceIn(0.10f, 1.0f)
                            val arcVz = (110f * flightTime + (if (u.isCrossbow) 2f else 6f)).coerceIn(18f, 118f)
                            projectiles.add(
                                BattleProjectile(
                                    id = nextProjectileId("p"),
                                    isPlayerTeam = u.isPlayerTeam,
                                    x = u.x + cos(ang) * 14f,
                                    y = u.y + sin(ang) * 14f,
                                    vx = cos(ang) * projSpeed,
                                    vy = sin(ang) * projSpeed,
                                    damage = u.attack * atkBuff,
                                    lifeRemaining = flightTime + 0.28f,
                                    startX = u.x,
                                    startY = u.y,
                                    zHeight = if (u.isMounted) 19f else 13f,
                                    vz = arcVz,
                                    teamId = u.teamId,
                                    isJavelin = false,
                                    armorPierce = if (u.isCrossbow) 0.35f else 0f
                                )
                            )
                            if (curAmmo <= 0) {
                                curRanged = false
                                curRange = if (u.troopId == "khu_khan_guard") 48f else 38f
                                curWeaponKind = if (u.troopId == "khu_khan_guard" || u.troopId == "bat_fiann" || u.troopId == "bat_fiann_champion") {
                                    if (u.troopId == "khu_khan_guard") WeaponKind.POLEARM else WeaponKind.TWO_HANDED
                                } else WeaponKind.ONE_HANDED
                                if (u.isPlayerTeam && nextPops.size < 20 && Random.nextFloat() < 0.25f) {
                                    nextPops.add(DamagePop("NO ARROWS -> MELEE!", u.x, u.y - 20f, 0xFFF3D58DL))
                                }
                            }
                        } else if (nearestEnemyIdx >= 0 && dist <= curRange) {
                            val currentSpeed = hypot(u.vx, u.vy)
                            val enemySpeed = hypot(enemy.vx, enemy.vy)
                            val chargeBonus = if (u.isMounted && currentSpeed > 85f) {
                                if (curWeaponKind == WeaponKind.POLEARM) 1.65f else 1.38f
                            } else 1f
                            val isAntiCavHit = !u.isMounted && (u.isAntiCavalry || curWeaponKind == WeaponKind.POLEARM) && enemy.isMounted
                            val antiCavMult = if (isAntiCavHit) 1.70f else 1f
                            val braceSpeedDmg = if (isAntiCavHit && enemySpeed > 75f) enemySpeed * 0.14f else 0f
                            val isFlank = isFlankingStrike(u.x, u.y, enemy)
                            val flankBonus = if (isFlank) 1.32f else 1f
                            val dmg = (u.attack * atkBuff * chargeBonus * antiCavMult * flankBonus) + braceSpeedDmg
                            val blocked = enemy.isBlocking && !isFlank
                            val blockFactor = when {
                                !blocked -> 1f
                                curWeaponKind == WeaponKind.TWO_HANDED -> 0.58f // 2H weapons break/bleed through shields
                                else -> 0.34f
                            }
                            val mitigated = (dmg - enemy.armor * 0.34f).coerceAtLeast(5f) * blockFactor
                            val newHp = enemy.hp - mitigated
                            if (blocked) SoundManager.playShieldBlock() else SoundManager.playSwordClash()

                            if (nextParticles.size < 85 && Random.nextFloat() < 0.42f) {
                                spawnSparks(nextParticles, enemy.x, enemy.y, if (enemy.isBlocking) 0xFFF3D58DL else 0xFFA62626L, 2)
                            }
                            if ((isFlank || isAntiCavHit) && nextPops.size < 20 && Random.nextFloat() < 0.35f) {
                                val lbl = if (isAntiCavHit) "PIKE COUNTER -${mitigated.toInt()}!" else "FLANK -${mitigated.toInt()}"
                                nextPops.add(DamagePop(lbl, enemy.x, enemy.y - 18f, if (isAntiCavHit) 0xFF7BE0AD else 0xFFFFD166L))
                            }
                            if (newHp <= 0f) {
                                SoundManager.playDeathToll()
                                val slain = enemy.isCommanderLord && state.battleType != BattleType.TOURNAMENT && Random.nextFloat() < 0.12f
                                units[nearestEnemyIdx] = enemy.copy(hp = 0f, alive = false, hitFlashTimer = 0.2f, hitRecoilTimer = 0.24f, deathTimer = 6.5f, slainInBattle = slain)
                                if (units[nearestEnemyIdx].isHero || slain) {
                                    killFeed.add(0, if (slain) "CRITICAL! ${enemy.name} was slain in battle!" else "${enemy.name} fell in battle!")
                                }
                            } else {
                                units[nearestEnemyIdx] = enemy.copy(
                                    hp = newHp,
                                    vx = if (isAntiCavHit && enemySpeed > 75f) enemy.vx * 0.15f else enemy.vx,
                                    vy = if (isAntiCavHit && enemySpeed > 75f) enemy.vy * 0.15f else enemy.vy,
                                    hitFlashTimer = 0.14f,
                                    hitRecoilTimer = if (isAntiCavHit) 0.34f else 0.18f
                                )
                            }
                        }
                    }
                }
            }

            // O(N) spatial-grid personal-space separation + cavalry charge trample vs Pike Wall counter
            var sepX = 0f
            var sepY = 0f
            val uSpeed = hypot(u.vx, u.vy)
            val uCellX = (u.x / GRID_CELL_SIZE).toInt().coerceIn(0, scratch.cols - 1)
            val uCellY = (u.y / GRID_CELL_SIZE).toInt().coerceIn(0, scratch.rows - 1)
            val minCx = (uCellX - 1).coerceAtLeast(0)
            val maxCx = (uCellX + 1).coerceAtMost(scratch.cols - 1)
            val minCy = (uCellY - 1).coerceAtLeast(0)
            val maxCy = (uCellY + 1).coerceAtMost(scratch.rows - 1)
            for (cy in minCy..maxCy) {
                val rowOff = cy * scratch.cols
                for (cx in minCx..maxCx) {
                    var j = scratch.cellHead[rowOff + cx]
                    while (j >= 0) {
                        if (j != i) {
                            val other = units[j]
                            if (other.alive) {
                                val sdx = u.x - other.x
                                val sdy = u.y - other.y
                                val minSep = if (u.isMounted || other.isMounted) 28f else 20f
                                val sd2 = sdx * sdx + sdy * sdy
                                if (sd2 in 0.05f..(minSep * minSep)) {
                                    val sd = sqrt(sd2)
                                    val overlap = (minSep - sd) / minSep
                                    sepX += (sdx / sd) * overlap * 3.6f
                                    sepY += (sdy / sd) * overlap * 3.6f
                                    if (u.isMounted && !other.isMounted && other.teamId != u.teamId && uSpeed > 82f && other.hitRecoilTimer <= 0.02f) {
                                        if ((other.isBraced || other.isAntiCavalry) && !other.isRouting) {
                                            // Pike/Spear Wall halts cavalry charge and wounds the charging horseman!
                                            horseHaltedByPike = true
                                            val counterDmg = (other.attack * 1.45f + uSpeed * 0.14f - u.armor * 0.22f).coerceAtLeast(14f)
                                            selfHpAfterBrace -= counterDmg
                                            SoundManager.playHeavyBash()
                                            if (nextPops.size < 20) {
                                                nextPops.add(DamagePop("PIKE BRACE -${counterDmg.toInt()}!", u.x, u.y - 22f, 0xFF7BE0AD))
                                            }
                                        } else {
                                            val trampleDmg = (4f + uSpeed * 0.045f - other.armor * 0.12f).coerceAtLeast(2f)
                                            val nhp = other.hp - trampleDmg
                                            if (nhp <= 0f) {
                                                units[j] = other.copy(hp = 0f, alive = false, hitFlashTimer = 0.2f, hitRecoilTimer = 0.26f, deathTimer = 6.5f)
                                            } else {
                                                units[j] = other.copy(
                                                    hp = nhp,
                                                    x = (other.x - (sdx / sd) * 14f).coerceIn(28f, state.arenaWidth - 28f),
                                                    y = (other.y - (sdy / sd) * 14f).coerceIn(28f, state.arenaHeight - 28f),
                                                    hitFlashTimer = 0.14f,
                                                    hitRecoilTimer = 0.28f
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        j = scratch.nextInCell[j]
                    }
                }
            }

            if (selfHpAfterBrace <= 0f) {
                SoundManager.playDeathToll()
                val slain = u.isCommanderLord && state.battleType != BattleType.TOURNAMENT && Random.nextFloat() < 0.12f
                units[i] = u.copy(hp = 0f, alive = false, hitFlashTimer = 0.2f, hitRecoilTimer = 0.26f, deathTimer = 6.5f, slainInBattle = slain)
                continue
            }

            val unshieldedRushBoost = if (!u.hasShield && !curRanged && !u.isMounted && enemy?.isRanged == true) 1.12f else 1f
            val spdMult = (if (nowRouting) 1.15f else if (blocking) 0.56f else 1f) * unshieldedRushBoost * (if (u.isPlayerTeam && rallyActive) 1.18f else 1f)
            val vx = if (horseHaltedByPike) 0f else (moveX * u.baseSpeed * spdMult) + sepX * 48f
            val vy = if (horseHaltedByPike) 0f else (moveY * u.baseSpeed * spdMult) + sepY * 48f
            if (u.isMounted && (vx * vx + vy * vy) > 11664f && Random.nextFloat() < 0.02f) {
                SoundManager.playCavalryCharge()
            }
            val rawNx = (u.x + vx * dt).coerceIn(28f, state.arenaWidth - 28f)
            val rawNy = (u.y + vy * dt).coerceIn(28f, state.arenaHeight - 28f)
            resolveCollisionsOut(rawNx, rawNy, 12f, state.obstacles, gate, resolveOut)
            val nx = resolveOut[0]
            val ny = resolveOut[1]

            val reachedEnemyEscape = nowRouting && (
                if (state.battleType == BattleType.SIEGE_DEFENSE) ny >= state.arenaHeight - 62f else ny <= 62f
                )
            if (reachedEnemyEscape) {
                killFeed.add(
                    0,
                    if (u.isCommanderLord) "${state.enemyName}'s commander escaped the battlefield!" else "${u.name} escaped!"
                )
            }

            val moveMag = hypot(moveX, moveY)
            val desiredFacing = if (u.isMounted && moveMag > 0.15f) {
                atan2(moveY, moveX)
            } else if (!nowRouting && enemy != null && (blocking || curRanged || moveMag < 0.1f || hypot(enemy.x - u.x, enemy.y - u.y) < 165f)) {
                facing
            } else if (moveMag > 0.1f) {
                atan2(moveY, moveX)
            } else {
                facing
            }
            val smoothFacing = lerpAngleRad(u.facingAngle, desiredFacing, min(1f, dt * (if (u.isMounted) 6.5f else 10.5f)))

            val aiCooldown = if (curRanged) {
                if (u.isCrossbow) 1.95f else 1.38f
            } else when (curWeaponKind) {
                WeaponKind.TWO_HANDED -> 1.15f
                WeaponKind.POLEARM -> 1.05f
                else -> 0.92f
            }
            val aiSwingDur = if (curRanged) 0.30f else if (curWeaponKind == WeaponKind.TWO_HANDED) 0.42f else 0.36f
            units[i] = u.copy(
                x = nx,
                y = ny,
                vx = vx,
                vy = vy,
                hp = selfHpAfterBrace,
                facingAngle = smoothFacing,
                isBlocking = blocking && u.hasShield,
                isBraced = bracedNow,
                ammo = curAmmo,
                throwingAmmo = curThrowAmmo,
                isRanged = curRanged,
                attackRange = curRange,
                weaponKind = curWeaponKind,
                attackCooldown = if (usedAttack) aiCooldown else nextCd,
                swingAnimTimer = if (usedAttack) aiSwingDur else nextSwing,
                hitFlashTimer = if (horseHaltedByPike) 0.22f else nextFlash,
                hitRecoilTimer = if (horseHaltedByPike) 0.40f else nextRecoil,
                isRouting = nowRouting,
                escaped = u.escaped || reachedEnemyEscape,
                alive = if (reachedEnemyEscape) false else u.alive
            )
        }

        // 3. Step Parabolic Projectiles (spatial-grid hit test + Bannerlord Shield vs Unshielded Vulnerability!)
        val survivingProjectiles = if (projectiles.isEmpty()) mutableListOf() else ArrayList<BattleProjectile>(projectiles.size)
        for (p in projectiles) {
            val rem = p.lifeRemaining - dt
            if (rem <= 0f) continue
            val px = p.x + p.vx * dt
            val py = p.y + p.vy * dt
            val nextVz = p.vz - 220f * dt
            val nextZ = (p.zHeight + p.vz * dt).coerceAtLeast(0f)
            if (px < 0f || px > state.arenaWidth || py < 0f || py > state.arenaHeight) continue

            var hitWall = false
            if (nextZ < 42f) {
                for (obs in state.obstacles) {
                    if (obs.kind == ObstacleKind.TREE) continue
                    val odx = px - obs.x
                    val ody = py - obs.y
                    if (odx * odx + ody * ody < obs.radius * obs.radius) {
                        hitWall = true
                        break
                    }
                }
            }
            if (hitWall) continue

            var hitTarget = false
            if (nextZ <= 34f) {
                val pCellX = (px / GRID_CELL_SIZE).toInt().coerceIn(0, scratch.cols - 1)
                val pCellY = (py / GRID_CELL_SIZE).toInt().coerceIn(0, scratch.rows - 1)
                val minCx = (pCellX - 1).coerceAtLeast(0)
                val maxCx = (pCellX + 1).coerceAtMost(scratch.cols - 1)
                val minCy = (pCellY - 1).coerceAtLeast(0)
                val maxCy = (pCellY + 1).coerceAtMost(scratch.rows - 1)
                cellSearch@ for (cy in minCy..maxCy) {
                    val rowOff = cy * scratch.cols
                    for (cx in minCx..maxCx) {
                        var uIdx = scratch.cellHead[rowOff + cx]
                        while (uIdx >= 0) {
                            val u = units[uIdx]
                            if (u.alive && u.teamId != p.teamId) {
                                val udx = px - u.x
                                val udy = py - u.y
                                if (udx * udx + udy * udy < 256f) {
                                    val incomingAng = atan2(p.startY - u.y, p.startX - u.x)
                                    val isFrontal = angleDeltaAbs(incomingAng, u.facingAngle) <= 1.75f
                                    val blocked = u.hasShield && isFrontal && (u.isBlocking || Random.nextFloat() < 0.34f)
                                    val shieldCut = when {
                                        !blocked -> if (!u.hasShield) 1.25f else 1f // Unshielded units take +25% exposed ranged damage!
                                        p.isJavelin -> 0.55f // Javelins punch hard into shields
                                        u.isBlocking -> 0.18f // Active Shield Wall / Block stops most arrows
                                        else -> 0.30f
                                    }
                                    val effArmor = u.armor * (1f - p.armorPierce.coerceIn(0f, 0.7f))
                                    val dmg = ((p.damage - effArmor * 0.28f).coerceAtLeast(6f)) * shieldCut
                                    val nextHp = u.hp - dmg
                                    if (blocked) SoundManager.playShieldBlock() else SoundManager.playSwordClash()
                                    if (nextParticles.size < 85) {
                                        spawnSparks(nextParticles, u.x, u.y, if (blocked) 0xFFF3D58DL else 0xFFA62626L, 3)
                                    }
                                    if (nextHp <= 0f) {
                                        SoundManager.playDeathToll()
                                        val slain = u.isCommanderLord && state.battleType != BattleType.TOURNAMENT && Random.nextFloat() < 0.12f
                                        units[uIdx] = u.copy(hp = 0f, alive = false, hitFlashTimer = 0.2f, hitRecoilTimer = 0.24f, deathTimer = 6.5f, slainInBattle = slain)
                                        if (u.isHero || slain) {
                                            killFeed.add(0, if (slain) "CRITICAL! ${u.name} was slain by a missile!" else "${u.name} was struck down by a missile!")
                                        }
                                    } else {
                                        units[uIdx] = u.copy(hp = nextHp, hitFlashTimer = 0.12f, hitRecoilTimer = 0.16f)
                                    }
                                    hitTarget = true
                                    break@cellSearch
                                }
                            }
                            uIdx = scratch.nextInCell[uIdx]
                        }
                    }
                }
            }
            if (!hitTarget && (nextZ > 0f || nextVz > 0f)) {
                survivingProjectiles.add(p.copy(x = px, y = py, zHeight = nextZ, vz = nextVz, lifeRemaining = rem))
            }
        }

        // 4. Proportional Reinforcement Waves respecting global 200 simultaneous soldier cap!
        var nextPlayerReserves = state.playerReserveQueue
        var nextEnemyReserves = state.enemyReserveQueue
        var waveTimer = state.reinforcementWaveTimer - dt
        if (waveTimer <= 0f && (nextPlayerReserves.isNotEmpty() || nextEnemyReserves.isNotEmpty())) {
            waveTimer = 5.5f
            val curPlayerAlive = units.count { it.isPlayerTeam && it.alive }
            val curEnemyAlive = units.count { !it.isPlayerTeam && it.alive }
            val openSlots = (MAX_TOTAL_BATTLE_UNITS - (curPlayerAlive + curEnemyAlive)).coerceAtLeast(0)

            var pAdded = 0
            var eAdded = 0
            if (openSlots > 0) {
                val pPool = nextPlayerReserves.size + curPlayerAlive
                val ePool = nextEnemyReserves.size + curEnemyAlive
                val totalRemaining = (pPool + ePool).coerceAtLeast(1)
                val reserveForEnemy = if (curEnemyAlive == 0 && nextEnemyReserves.isNotEmpty()) {
                    min(openSlots, min(6, nextEnemyReserves.size)).let { need ->
                        if (nextPlayerReserves.isNotEmpty() && openSlots > 1) min(need, openSlots - 1) else need
                    }
                } else 0
                val maxPlayerBatch = (openSlots - reserveForEnemy).coerceAtLeast(0)
                val targetActiveP = (MAX_TOTAL_BATTLE_UNITS * pPool.toFloat() / totalRemaining).roundToInt()
                val desiredP = (targetActiveP - curPlayerAlive).coerceIn(0, min(maxPlayerBatch, nextPlayerReserves.size))
                val batchP = min(desiredP, 18)
                val batchE = min(openSlots - batchP, min(nextEnemyReserves.size, 18))

                if (batchP > 0) {
                    val spawnIds = nextPlayerReserves.take(batchP)
                    nextPlayerReserves = nextPlayerReserves.drop(batchP)
                    val spawned = spawnUnitsFromIds(
                        troopIds = spawnIds,
                        isPlayer = true,
                        colorHex = state.playerColorHex,
                        culture = state.playerCulture,
                        battleType = state.battleType,
                        idOffset = units.size + 10,
                        isReinforcement = true
                    )
                    units.addAll(spawned)
                    pAdded = spawned.size
                }
                if (batchE > 0) {
                    val spawnIds = nextEnemyReserves.take(batchE)
                    nextEnemyReserves = nextEnemyReserves.drop(batchE)
                    val spawned = spawnUnitsFromIds(
                        troopIds = spawnIds,
                        isPlayer = false,
                        colorHex = state.enemyFactionColorHex,
                        culture = state.enemyCulture,
                        battleType = state.battleType,
                        idOffset = units.size + 100,
                        isReinforcement = true
                    )
                    units.addAll(spawned)
                    eAdded = spawned.size
                }
            }
            if (pAdded > 0 || eAdded > 0) {
                SoundManager.playWarHorn()
                killFeed.add(0, "Reinforcements arrive (+$pAdded Allies, +$eAdded Foes)!")
            }
        }

        // 5. Victory / Defeat Check & Escape Zone Proximity (single pass)
        var heroAfter: BattleUnit? = null
        var activePlayerCount = 0
        var activeEnemyCount = 0
        for (u in units) {
            if (u.isHero) heroAfter = u
            if (u.alive) {
                if (u.isPlayerTeam) activePlayerCount++ else activeEnemyCount++
            }
        }
        val playerInEscapeZone = state.hasEscapeZones && heroAfter != null && heroAfter.alive && (
            if (state.battleType == BattleType.SIEGE_DEFENSE) heroAfter.y <= 76f else heroAfter.y >= state.arenaHeight - 76f
            )
        val playerAlive = activePlayerCount + nextPlayerReserves.size
        val enemyAlive = activeEnemyCount + nextEnemyReserves.size
        val heroDead = heroAfter?.alive == false
        val finished = enemyAlive == 0 || playerAlive == 0 || (state.battleType == BattleType.TOURNAMENT && heroDead)
        val playerWon = enemyAlive == 0 && !(state.battleType == BattleType.TOURNAMENT && heroDead)

        return state.copy(
            units = units,
            projectiles = survivingProjectiles,
            particles = nextParticles,
            damagePops = nextPops,
            siegeGate = gate,
            playerReserveQueue = nextPlayerReserves,
            enemyReserveQueue = nextEnemyReserves,
            reinforcementWaveTimer = waveTimer,
            rallyCooldown = (state.rallyCooldown - dt).coerceAtLeast(0f),
            rallyActiveTimer = (state.rallyActiveTimer - dt).coerceAtLeast(0f),
            heroSpecialCooldown = (state.heroSpecialCooldown - dt).coerceAtLeast(0f),
            screenShakeTimer = (state.screenShakeTimer - dt).coerceAtLeast(0f),
            elapsedSeconds = state.elapsedSeconds + dt,
            volleySyncTimer = nextVolleyTimer,
            isFinished = finished,
            playerWon = playerWon,
            playerInEscapeZone = playerInEscapeZone,
            killFeed = killFeed.take(6)
        )
    }

    private fun resolveCollisionsOut(
        x: Float,
        y: Float,
        unitRadius: Float,
        obstacles: List<BattleObstacle>,
        gate: SiegeGateState?,
        outBuf: FloatArray
    ) {
        var rx = x
        var ry = y
        for (i in obstacles.indices) {
            val obs = obstacles[i]
            val dx = rx - obs.x
            val dy = ry - obs.y
            val minD = obs.radius + unitRadius
            val d2 = dx * dx + dy * dy
            if (d2 < minD * minD && d2 > 0.0001f) {
                val dist = sqrt(d2)
                rx = obs.x + (dx / dist) * minD
                ry = obs.y + (dy / dist) * minD
            }
        }
        if (gate != null && !gate.isBreached) {
            if (abs(rx - gate.x) < gate.width * 0.5f + unitRadius && abs(ry - gate.y) < 18f + unitRadius) {
                ry = if (ry >= gate.y) gate.y + 18f + unitRadius else gate.y - 18f - unitRadius
            }
        }
        outBuf[0] = rx
        outBuf[1] = ry
    }

    private fun findNearestEnemyFromIndices(
        unit: BattleUnit,
        units: List<BattleUnit>,
        indices: IntArray,
        count: Int
    ): Int {
        var bestIdx = -1
        var bestDist = Float.MAX_VALUE
        var k = 0
        while (k < count) {
            val i = indices[k++]
            val other = units[i]
            if (!other.alive || other.teamId == unit.teamId) continue
            val dx = other.x - unit.x
            val dy = other.y - unit.y
            val d = dx * dx + dy * dy
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return bestIdx
    }

    private fun lerpAngleRad(from: Float, to: Float, alpha: Float): Float {
        var diff = to - from
        while (diff > PI.toFloat()) diff -= 2f * PI.toFloat()
        while (diff < -PI.toFloat()) diff += 2f * PI.toFloat()
        return from + diff * alpha.coerceIn(0f, 1f)
    }

    fun buildResultFromBattle(campaign: CampaignState, battle: BattleState): BattleResult {
        val surgeonSkill = BannerlordProgressionEngine.clanRoleBonusRating(campaign, ClanRole.SURGEON)
        val effMed = CampaignEngine.effectiveSkill(campaign, { it.medicineBonus }, max(campaign.hero.medicine, surgeonSkill / 14))
        val medPerk = if (BannerlordProgressionEngine.hasPerk(campaign.hero, "perk_med_prev")) 0.14f else 0f
        val survivalChance = (0.38f + effMed * 0.055f + medPerk).coerceAtMost(0.84f)

        val killedMap = mutableMapOf<String, Int>()
        val woundedMap = mutableMapOf<String, Int>()

        if (battle.battleType != BattleType.TOURNAMENT) {
            val deadCounts = battle.units
                .filter { it.isPlayerTeam && !it.isHero && !it.isCompanion && !it.isAlliedReinforcement && !it.alive }
                .groupingBy { it.troopId }
                .eachCount()

            battle.initialPlayerStacks.forEach { stack ->
                val fallen = (deadCounts[stack.troopId] ?: 0).coerceAtMost(stack.healthyCount)
                var w = 0
                var k = 0
                repeat(fallen) {
                    if (Random.nextFloat() < survivalChance) w++ else k++
                }
                if (w > 0) woundedMap[stack.troopId] = w
                if (k > 0) killedMap[stack.troopId] = k
            }
        }

        val enemyTotal = battle.initialEnemyStacks.sumOf { it.healthyCount }.coerceAtLeast(4)
        val allyKills = if (battle.playerWon) enemyTotal else battle.units.count { !it.isPlayerTeam && !it.alive }

        val prisoners = if (battle.playerWon && battle.battleType != BattleType.TOURNAMENT) {
            battle.initialEnemyStacks.mapNotNull { st ->
                val cap = (st.healthyCount * 0.30f).roundToInt()
                if (cap > 0) PrisonerStack(st.troopId, cap) else null
            }
        } else emptyList()

        val rogueryMult = 1f + BannerlordProgressionEngine.skillLevel(campaign.hero, BannerSkill.ROGUERY) * 0.005f +
            if (BannerlordProgressionEngine.hasPerk(campaign.hero, "perk_rog_loot")) 0.25f else 0f
        val lootGold = if (battle.playerWon) {
            if (battle.battleType == BattleType.TOURNAMENT) 750 else ((140 + enemyTotal * 20) * rogueryMult).roundToInt()
        } else 0

        val lootGoods = if (battle.playerWon && battle.battleType != BattleType.TOURNAMENT) {
            mapOf(
                TradeGoodId.GRAIN.name to 2 + Random.nextInt(4),
                TradeGoodId.MEAT.name to 1 + Random.nextInt(3)
            )
        } else emptyMap()

        val renown = if (battle.playerWon) {
            when (battle.battleType) {
                BattleType.TOURNAMENT -> 12
                BattleType.SIEGE_ASSAULT -> 32
                BattleType.SIEGE_DEFENSE -> 30
                else -> (8 + enemyTotal / 2).coerceIn(8, 38)
            }
        } else 0

        val heroFatal = battle.battleType != BattleType.TOURNAMENT &&
            !battle.playerWon &&
            battle.heroUnit?.alive == false &&
            Random.nextFloat() < 0.25f

        val commanderEscaped = battle.units.any { it.isCommanderLord && it.escaped }
        val commanderSlain = campaign.battleDeathEnabled &&
            battle.battleType != BattleType.TOURNAMENT &&
            battle.units.any { it.isCommanderLord && !it.escaped && it.slainInBattle }
        val troopXpMult = if (BannerlordProgressionEngine.hasPerk(campaign.hero, "perk_ldr_inspire")) 1.25f else 1f
        return BattleResult(
            victory = battle.playerWon,
            battleType = battle.battleType,
            enemyName = battle.enemyName,
            enemyPartyId = battle.enemyPartyId,
            settlementId = battle.settlementId,
            enemyFactionId = battle.enemyFactionId,
            allyKills = allyKills,
            playerLossesKilled = killedMap,
            playerLossesWounded = woundedMap,
            enemyCapturedPrisoners = prisoners,
            lootGold = lootGold,
            lootGoods = lootGoods,
            renownGained = renown,
            influenceGained = if (battle.playerWon && campaign.clan.allegianceFactionId != null) renown / 2 + 3 else 0,
            heroXpGained = if (battle.playerWon) 60 + enemyTotal * 3 else 20,
            troopXpGained = ((if (battle.playerWon) 70 + enemyTotal * 7 else 25) * troopXpMult).roundToInt(),
            heroFatalBlow = heroFatal,
            enemyCommanderEscaped = commanderEscaped,
            enemyCommanderSlainInBattle = commanderSlain,
            participatingRulerIds = battle.participatingRulerIds
        )
    }
}
