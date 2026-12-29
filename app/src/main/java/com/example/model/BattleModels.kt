package com.example.model

enum class BattleType(val label: String) {
    FIELD_BATTLE("Open Field Battle"),
    SIEGE_ASSAULT("Siege Assault"),
    SIEGE_DEFENSE("Castle & Town Defense"),
    BANDIT_AMBUSH("Raider Skirmish"),
    TOURNAMENT("Grand Arena Tournament")
}

enum class TournamentLoadout(val label: String, val weaponName: String, val isRanged: Boolean, val hasShield: Boolean) {
    SWORD_AND_SHIELD("Knightly Sword & Shield", "Practice Arming Sword", false, true),
    DANE_GREATAXE("Northern Two-Handed Axe", "Blunted Dane Axe", false, false),
    WARBOW_SKIRMISH("Highland Yew Bow", "Tournament Warbow", true, false)
}

data class TournamentSession(
    val townId: String,
    val townName: String,
    val round: Int = 1,
    val maxRounds: Int = 3,
    val currentBet: Int = 0,
    val totalBetProfit: Int = 0,
    val loadout: TournamentLoadout = TournamentLoadout.SWORD_AND_SHIELD,
    val prizeItemId: String = "ar_noble_plate",
    val prizeGold: Int = 1200,
    val prizeFame: Int = 24,
    val awaitingRoundStart: Boolean = true,
    val eliminated: Boolean = false,
    val champion: Boolean = false,
    val roundSummary: String? = null
) {
    val roundTitle: String
        get() = when (round) {
            1 -> "Round 1 — 4-Team Grand Melee"
            2 -> "Round 2 — Semifinal 2v2 Duel"
            else -> "Round 3 — Championship 1v1 Final"
        }

    val betOddsMultiplier: Float
        get() = when (round) {
            1 -> 1.6f
            2 -> 1.9f
            else -> 2.3f
        }
}

enum class FormationOrder(val label: String, val code: String) {
    CHARGE("Charge", "F1"),
    FOLLOW_ME("Follow Me", "F2"),
    HOLD_POSITION("Hold Ground", "F3"),
    SHIELD_WALL("Shield Wall", "F4"),
    SKIRMISH("Skirmish", "F5"),
    FLANK_LEFT("Flank Left", "F6"),
    FLANK_RIGHT("Flank Right", "F7")
}

enum class TacticalPreset(val label: String, val subtitle: String) {
    BALANCED("Balanced Line", "Shield wall center, archers rear"),
    HORSE_ARCHER_FLANK("Horse Archer Flank", "Horse archers sweep right, cav left"),
    HAMMER_AND_ANVIL("Hammer & Anvil", "Infantry pin center, cav flanks"),
    SHIELD_FORTRESS("Shield Square", "Tight defensive formation")
}

enum class FormationSelection(val label: String) {
    ALL("All Troops"),
    INFANTRY("Infantry"),
    ARCHERS("Archers"),
    CAVALRY("Cavalry"),
    HORSE_ARCHERS("Horse Archers")
}

data class BattleUnit(
    val id: String,
    val troopId: String,
    val name: String,
    val isPlayerTeam: Boolean,
    val isHero: Boolean = false,
    val isCompanion: Boolean = false,
    val formation: TroopFormation,
    val tier: Int,
    val x: Float,
    val y: Float,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val facingAngle: Float = 0f,
    val hp: Float,
    val maxHp: Float,
    val attack: Float,
    val armor: Float,
    val baseSpeed: Float,
    val attackRange: Float,
    val isRanged: Boolean,
    val isMounted: Boolean,
    val hasShield: Boolean,
    val isBlocking: Boolean = false,
    val attackCooldown: Float = 0f,
    val swingAnimTimer: Float = 0f,
    val hitFlashTimer: Float = 0f,
    val hitRecoilTimer: Float = 0f,
    val deathTimer: Float = 0f,
    val colorHex: Long,
    val alive: Boolean = true,
    val culture: CultureId? = null,
    val ammo: Int = 0,
    val maxAmmo: Int = 0,
    val weaponKind: WeaponKind = WeaponKind.ONE_HANDED,
    val volleyPhaseOffset: Float = 0f,
    val teamId: Int = if (isPlayerTeam) 0 else 1,
    val isCommanderLord: Boolean = false,
    val isRouting: Boolean = false,
    val escaped: Boolean = false,
    val slainInBattle: Boolean = false,
    val secondaryColorHex: Long = 0xFFD7AF5AL,
    val bannerSigil: BannerSigil? = null,
    val isAlliedReinforcement: Boolean = false,
    val isAntiCavalry: Boolean = false,
    val throwingAmmo: Int = 0,
    val isCrossbow: Boolean = false,
    val isBraced: Boolean = false,
    val mass: Float = if (isMounted) 4.2f else if (tier >= 4) 1.25f else 1.0f,
    val chargeMomentum: Float = 0f,
    val knockbackTimer: Float = 0f,
    val staggerTimer: Float = 0f,
    val elevation: Float = 0f,
    val lastAttackWasThrow: Boolean = false
)

data class BattleParticle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val colorHex: Long,
    val radius: Float,
    val life: Float,
    val maxLife: Float
)

data class DamagePop(
    val text: String,
    val x: Float,
    val y: Float,
    val colorHex: Long,
    val life: Float = 0.85f
)

data class BattleProjectile(
    val id: String,
    val isPlayerTeam: Boolean,
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val damage: Float,
    val lifeRemaining: Float,
    val startX: Float = x,
    val startY: Float = y,
    val zHeight: Float = 0f,
    val vz: Float = 0f,
    val teamId: Int = if (isPlayerTeam) 0 else 1,
    val isJavelin: Boolean = false,
    val isCrossbowBolt: Boolean = false,
    val armorPierce: Float = 0f,
    val drag: Float = if (isJavelin) 0.14f else if (isCrossbowBolt) 0.05f else 0.08f
)

data class BattleObstacle(
    val x: Float,
    val y: Float,
    val radius: Float,
    val kind: ObstacleKind
)

enum class ObstacleKind {
    TREE, ROCK, CASTLE_WALL, GATE_BROKEN, GATE_INTACT
}

enum class BattleBiome(val displayName: String) {
    PLAINS("Meadow Plains"),
    FOREST("Forest Glade"),
    DESERT("Desert Dunes"),
    SNOW_TUNDRA("Snow Tundra"),
    HIGHLANDS("Highland Pass"),
    STEPPE("Khuzait Steppe"),
    COASTAL_RIVER("River Ford")
}

data class SiegeGateState(
    val x: Float,
    val y: Float,
    val width: Float,
    val hp: Float,
    val maxHp: Float,
    val batteringRamHp: Float = 480f,
    val batteringRamMaxHp: Float = 480f,
    val batteringRamProgress: Float = 0f,
    val leftTowerProgress: Float = 0f,
    val leftTowerHp: Float = 400f,
    val leftTowerMaxHp: Float = 400f,
    val rightTowerProgress: Float = 0f,
    val rightTowerHp: Float = 400f,
    val rightTowerMaxHp: Float = 400f,
    val keepCaptureProgress: Float = -1f,
    val boilingOilCooldown: Float = 4.5f,
    val oilFlashTimer: Float = 0f
) {
    val isBreached: Boolean get() = hp <= 0f
    val ramAlive: Boolean get() = batteringRamHp > 0f
    val ramDocked: Boolean get() = ramAlive && batteringRamProgress >= 0.98f
    val leftTowerDeployed: Boolean get() = leftTowerHp > 0f && leftTowerProgress >= 0.98f
    val rightTowerDeployed: Boolean get() = rightTowerHp > 0f && rightTowerProgress >= 0.98f
    val anyWallAccess: Boolean get() = isBreached || leftTowerDeployed || rightTowerDeployed
    val phaseLabel: String
        get() = when {
            keepCaptureProgress > -0.85f && anyWallAccess -> "COURTYARD"
            isBreached -> "BREACHED"
            ramDocked || leftTowerDeployed || rightTowerDeployed -> "ASSAULT"
            else -> "APPROACH"
        }
}

data class BattleBriefing(
    val battleType: BattleType,
    val enemyName: String,
    val enemyPartyId: String?,
    val settlementId: String?,
    val enemyFactionId: String?,
    val enemyTroops: List<PartyTroopStack>,
    val enemyTotalPower: Int,
    val playerTotalPower: Int,
    val canRetreat: Boolean = true,
    val alliedTroops: List<PartyTroopStack> = emptyList(),
    val alliedLordNames: List<String> = emptyList(),
    val biome: BattleBiome = BattleBiome.PLAINS,
    val terrainSeed: Int = 0
)

data class BattleResult(
    val victory: Boolean,
    val battleType: BattleType,
    val enemyName: String,
    val enemyPartyId: String?,
    val settlementId: String?,
    val enemyFactionId: String?,
    val allyKills: Int,
    val playerLossesKilled: Map<String, Int>,
    val playerLossesWounded: Map<String, Int>,
    val enemyCapturedPrisoners: List<PrisonerStack>,
    val lootGold: Int,
    val lootGoods: Map<String, Int>,
    val renownGained: Int,
    val influenceGained: Int,
    val heroXpGained: Int,
    val troopXpGained: Int,
    val capturedLord: CapturedLord? = null,
    val heroFatalBlow: Boolean = false,
    val enemyCommanderEscaped: Boolean = false,
    val enemyCommanderSlainInBattle: Boolean = false,
    val participatingRulerIds: List<String> = emptyList()
)

data class BattleState(
    val battleType: BattleType,
    val enemyName: String,
    val enemyPartyId: String?,
    val settlementId: String?,
    val enemyFactionId: String?,
    val arenaWidth: Float = 2400f,
    val arenaHeight: Float = 1500f,
    val units: List<BattleUnit>,
    val projectiles: List<BattleProjectile> = emptyList(),
    val particles: List<BattleParticle> = emptyList(),
    val damagePops: List<DamagePop> = emptyList(),
    val obstacles: List<BattleObstacle> = emptyList(),
    val siegeGate: SiegeGateState? = null,
    val orders: Map<TroopFormation, FormationOrder> = TroopFormation.entries.associateWith { FormationOrder.HOLD_POSITION },
    val holdPoints: Map<TroopFormation, Pair<Float, Float>> = emptyMap(),
    val selectedFormation: FormationSelection = FormationSelection.ALL,
    val joystickDx: Float = 0f,
    val joystickDy: Float = 0f,
    val heroAimAngle: Float? = null,
    val heroBlocking: Boolean = false,
    val rallyCooldown: Float = 0f,
    val rallyActiveTimer: Float = 0f,
    val heroSpecialCooldown: Float = 0f,
    val screenShakeTimer: Float = 0f,
    val battleSpeed: Int = 1,
    val isPaused: Boolean = false,
    val elapsedSeconds: Float = 0f,
    val isDeploymentPhase: Boolean = false,
    val isFinished: Boolean = false,
    val playerWon: Boolean = false,
    val killFeed: List<String> = emptyList(),
    val initialEnemyStacks: List<PartyTroopStack> = emptyList(),
    val initialPlayerStacks: List<PartyTroopStack> = emptyList(),
    val playerReserveQueue: List<String> = emptyList(),
    val enemyReserveQueue: List<String> = emptyList(),
    val reinforcementWaveTimer: Float = 6.0f,
    val enemyTotalPoolCount: Int = 0,
    val playerTotalPoolCount: Int = 0,
    val tacticalOverview: Boolean = true,
    val enemyFactionColorHex: Long = 0xFFB23A36L,
    val enemyCulture: CultureId? = null,
    val playerColorHex: Long = 0xFF3E6F9EL,
    val playerCulture: CultureId? = null,
    val arenaZoom: Float = 1.0f,
    val volleySyncTimer: Float = 0f,
    val hasEscapeZones: Boolean = false,
    val playerInEscapeZone: Boolean = false,
    val participatingRulerIds: List<String> = emptyList(),
    val biome: BattleBiome = BattleBiome.PLAINS,
    val terrainSeed: Int = 0
) {
    val isArenaDuel: Boolean get() = battleType == BattleType.TOURNAMENT
    val playerAliveCount: Int get() = units.count { it.isPlayerTeam && it.alive } + playerReserveQueue.size
    val enemyAliveCount: Int get() = units.count { !it.isPlayerTeam && it.alive } + enemyReserveQueue.size
    val activeFieldUnits: Int get() = units.count { it.alive }
    val heroUnit: BattleUnit? get() = units.firstOrNull { it.isHero }
}
