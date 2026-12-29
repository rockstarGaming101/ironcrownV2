package com.example.model

import com.squareup.moshi.JsonClass

enum class CultureId(
    val displayName: String,
    val bonusSummary: String,
    val colorHex: Long,
    val sigil: BannerSigil
) {
    EMPIRE("Calradian empire", "+15% Infantry Armor & +10% Siege Speed", 0xFF7B4E93, BannerSigil.CROWN),
    VLANDIR("Kingdom of vlandia", "+20% Heavy Cavalry Charge & +10% Battle XP", 0xFFB23A36, BannerSigil.LION),
    STYRGJA("Principality of sturgia", "+15% Infantry Melee & +20% Snow Speed", 0xFF538E9B, BannerSigil.AXE),
    KHUZAAR("Khuzait khanate", "+18% Map Speed & +15% Mounted Archery", 0xFF2B8C82, BannerSigil.DRAGON),
    ASARAI("Aserai sultanate", "+15% Trade Profit & +15% Caravan Income", 0xFFC29B48, BannerSigil.CRESCENT),
    BATTANIA("High kingdom of battania", "+20% Archer Damage & +20% Forest Speed", 0xFF3E7D54, BannerSigil.STAG)
}

enum class HeroBackground(val title: String, val description: String, val startingGold: Int) {
    NOBLE_SQUIRE("Dispossessed squire", "Trained in lance and command. Starts with +2 Leadership, +1 Charisma & Heavy Mail.", 1200),
    MERCHANT_CARAVANER("Caravan master", "Knows every tariff and trade road. Starts with +2 Trade, +2 Charisma & 2,400 Denars.", 2400),
    STEPPE_OUTRIDER("Steppe outrider", "Hardened border scout. Starts with +2 Tactics, +1 Prowess & Swift Steppe Mount.", 1400),
    SIEGE_ENGINEER("Master sapper", "Veteran of wall breaches. Starts with +2 Medicine, +1 Tactics & Balanced Troops.", 1500)
}

enum class BannerSigil(val label: String) {
    CROWN("Iron crown"),
    LION("Golden lion"),
    DRAGON("Crimson wyrm"),
    AXE("Twin axes"),
    CRESCENT("Desert crescent"),
    STAG("Highland stag")
}

enum class TroopFormation(val label: String) {
    INFANTRY("Infantry"),
    ARCHERS("Archers"),
    CAVALRY("Cavalry"),
    HORSE_ARCHERS("Horse archers")
}

enum class EquipmentSlot(val label: String) {
    WEAPON("Weapon"),
    ARMOR("Armor"),
    SHIELD("Shield"),
    MOUNT("Mount")
}

enum class WeaponKind(val label: String) {
    ONE_HANDED("One-handed"),
    TWO_HANDED("Two-handed"),
    POLEARM("Polearm"),
    BOW("Warbow")
}

enum class TradeGoodId(
    val displayName: String,
    val basePrice: Int,
    val isFood: Boolean,
    val weight: Float
) {
    GRAIN("Grain", 18, true, 1.0f),
    MEAT("Salted meat", 32, true, 1.0f),
    BEER("Ale & beer", 38, true, 1.2f),
    IRON_ORE("Iron ore", 46, false, 1.5f),
    HARDWOOD("Hardwood", 28, false, 1.5f),
    WOOL("Raw wool", 24, false, 1.0f),
    SALT("Rock salt", 42, false, 1.0f),
    FUR("Winter furs", 65, false, 1.0f),
    WINE("Vintage wine", 72, true, 1.2f),
    SILK("Raw silk", 96, false, 0.8f),
    SPICES("Eastern spices", 118, false, 0.7f),
    VELVET("Imperial velvet", 145, false, 0.8f)
}

enum class SettlementType(val label: String) {
    TOWN("Town"),
    CASTLE("Castle"),
    VILLAGE("Village")
}

enum class WorkshopType(val label: String, val inputGood: TradeGoodId, val baseDailyProfit: Int, val cost: Int) {
    BREWERY("Brewery", TradeGoodId.GRAIN, 115, 1800),
    SMITHY("Armorer smithy", TradeGoodId.IRON_ORE, 145, 2400),
    VELVET_WEAVERY("Velvet weavery", TradeGoodId.SILK, 175, 3200),
    TANNERY("Tannery", TradeGoodId.FUR, 130, 2100),
    WOOD_WORKSHOP("Bowyer & woodshop", TradeGoodId.HARDWOOD, 120, 1900)
}

enum class AllegianceType(val label: String) {
    INDEPENDENT("Independent clan"),
    MERCENARY("Mercenary company"),
    VASSAL("Sworn vassal"),
    RULER("Sovereign monarch")
}

enum class DiplomaticStance(val label: String) {
    NEUTRAL("Neutral"),
    NON_AGGRESSION("Non-aggression pact"),
    TRADE_PACT("Trade agreement"),
    ALLIANCE("Military alliance"),
    COALITION("Grand coalition"),
    VASSAL("Vassal realm"),
    WAR("At war")
}

enum class StrategicOrderType(val label: String, val summary: String) {
    NONE("Autonomous patrol", "Chiefs patrol borders and pursue targets of opportunity."),
    ATTACK_SETTLEMENT("Attack objective", "Allied chiefs muster and march to besiege the designated stronghold."),
    DEFEND_SETTLEMENT("Defend stronghold", "Allied chiefs converge to guard and relieve the designated fief."),
    RALLY_POINT("Muster at rally point", "Allied banners gather at the designated field position."),
    FOLLOW_MARSHAL("Follow marshal in battle", "Allied warbands ride closely with the marshal/sovereign and reinforce battles.")
}

enum class EnvoyPurpose(val label: String) {
    DECLARE_WAR("War declaration"),
    PROPOSE_PEACE("Peace offer"),
    TREATY_DEAL("Diplomatic accord")
}

enum class EnvoyOutcomeStatus(val label: String) {
    ACCEPTED("Accepted"),
    REJECTED("Rejected"),
    COUNTER_OFFER("Counter-terms proposed")
}

@JsonClass(generateAdapter = true)
data class DiplomaticDealTerms(
    val pactRequestName: String? = null,
    val thirdPartyFactionId: String? = null,
    val offeredGold: Int = 0,
    val demandedGold: Int = 0,
    val offeredGoldPerDay: Int = 0,
    val demandedGoldPerDay: Int = 0,
    val offeredFoodPerDay: Int = 0,
    val demandedFoodPerDay: Int = 0,
    val offeredSettlementIds: List<String> = emptyList(),
    val demandedSettlementIds: List<String> = emptyList(),
    val influenceToSpend: Int = 0,
    val offeredHostages: Int = 0,
    val demandedHostages: Int = 0,
    val includeMarriagePact: Boolean = false,
    val offeredPrisonerCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class DiplomaticEnvoy(
    val id: String,
    val sourceFactionId: String,
    val targetFactionId: String,
    val targetRulerName: String,
    val purpose: EnvoyPurpose,
    val terms: DiplomaticDealTerms,
    val x: Float,
    val y: Float,
    val targetX: Float,
    val targetY: Float,
    val speed: Float = 85f,
    val routeWaypoints: List<MapWaypoint> = emptyList(),
    val dispatchedDay: Int = 1,
    val envoyName: String = "Royal Herald"
)

@JsonClass(generateAdapter = true)
data class EnvoyResponseOffer(
    val envoyId: String,
    val targetFactionId: String,
    val targetFactionName: String,
    val targetRulerName: String,
    val purpose: EnvoyPurpose,
    val status: EnvoyOutcomeStatus,
    val originalTerms: DiplomaticDealTerms,
    val counterTerms: DiplomaticDealTerms? = null,
    val netScore: Int = 0,
    val acceptanceChancePct: Int = 50,
    val summary: String,
    val reasons: List<String> = emptyList()
)

enum class KingdomPolicy(
    val title: String,
    val effectSummary: String,
    val influenceCost: Int
) {
    FEUDAL_LEVIES("Feudal Levies", "+20% Max Party Capacity for your Clan", 25),
    SACRED_MAJESTY("Sacred Majesty", "+3 Daily Influence & +20% Fame Gain", 35),
    GUILD_CHARTER("Guild & Trade Charter", "+20% Fief Taxes & +10% Trade Margin", 30),
    MERCENARY_CHARTER("Mercenary Retainers", "-20% Daily Troop Wages", 25),
    TRIAL_BY_JURY("Trial by Jury", "+10 Settlement Loyalty & +15 Prosperity/day", 20)
}

enum class WorldPartyType {
    LORD, CARAVAN, BANDIT, COMMANDER
}

enum class PartyAiState {
    PATROL, MARCH_TO_SIEGE, RAID, TRADE, FLEE, ENGAGE, HUNT_ENEMIES
}

@JsonClass(generateAdapter = true)
data class MapWaypoint(
    val x: Float,
    val y: Float
)

enum class QuestType(val label: String) {
    HUNT_BANDITS("Hunt Marauders"),
    DELIVER_GRAIN("Supply Grain"),
    PATROL_AREA("Guard Trade Road"),
    BOUNTY_LORD("Defeat Enemy Party"),
    ESCORT_CARGO("Transport Guild Cargo"),
    RESCUE_CAPTIVE("Rescue Captive"),
    AID_IN_WAR("Aid Realm in War")
}

enum class LogCategory {
    WAR, TRADE, BATTLE, CLAN, POLITICS
}

@JsonClass(generateAdapter = true)
data class TroopType(
    val id: String,
    val name: String,
    val culture: CultureId?,
    val tier: Int,
    val formation: TroopFormation,
    val maxHp: Int,
    val attack: Int,
    val armor: Int,
    val speed: Float,
    val range: Float,
    val wage: Int,
    val recruitCost: Int,
    val upgradeCost: Int,
    val xpToUpgrade: Int,
    val upgradeOptions: List<String>,
    val hasShield: Boolean,
    val isMounted: Boolean,
    val isRanged: Boolean,
    val weaponKind: WeaponKind = WeaponKind.ONE_HANDED,
    val isAntiCavalry: Boolean = false,
    val hasThrowing: Boolean = false,
    val isCrossbow: Boolean = false
)

@JsonClass(generateAdapter = true)
data class PartyTroopStack(
    val troopId: String,
    val healthyCount: Int,
    val woundedCount: Int = 0,
    val xpPool: Int = 0
) {
    val totalCount: Int get() = healthyCount + woundedCount
}

@JsonClass(generateAdapter = true)
data class PrisonerStack(
    val troopId: String,
    val count: Int
)

@JsonClass(generateAdapter = true)
data class CompanionHero(
    val id: String,
    val name: String,
    val epithet: String,
    val culture: CultureId,
    val bio: String,
    val level: Int,
    val attack: Int,
    val armor: Int,
    val maxHp: Int,
    val leadershipBonus: Int,
    val medicineBonus: Int,
    val tradeBonus: Int,
    val tacticsBonus: Int,
    val hireCost: Int,
    val dailyWage: Int,
    val homeTownId: String,
    val specialty: TroopFormation = TroopFormation.INFANTRY,
    val isFormerLord: Boolean = false,
    val personalStory: String = "",
    val opinionLine: String = "",
    val personalityTag: String = "Seasoned"
)

@JsonClass(generateAdapter = true)
data class CapturedLord(
    val id: String,
    val sourcePartyId: String,
    val name: String,
    val factionId: String?,
    val culture: CultureId,
    val level: Int,
    val ransomValue: Int,
    val capturedDay: Int,
    val attack: Int = 34,
    val armor: Int = 26,
    val maxHp: Int = 145,
    val wasRuler: Boolean = false
)

@JsonClass(generateAdapter = true)
data class EquipmentItem(
    val id: String,
    val name: String,
    val slot: EquipmentSlot,
    val attackBonus: Int,
    val armorBonus: Int,
    val speedBonus: Float,
    val isRanged: Boolean = false,
    val range: Float = 45f,
    val price: Int,
    val tier: Int,
    val description: String,
    val weaponKind: WeaponKind = WeaponKind.ONE_HANDED
)

@JsonClass(generateAdapter = true)
data class MarketEntry(
    val goodId: TradeGoodId,
    val stock: Int,
    val price: Int,
    val dailySupply: Int = 0,
    val dailyDemand: Int = 0
)

@JsonClass(generateAdapter = true)
data class Workshop(
    val id: String,
    val type: WorkshopType,
    val townId: String,
    val townName: String,
    val dailyProfit: Int,
    val ownerName: String = "Player Clan",
    val isPlayerOwned: Boolean = true,
    val storedInput: Int = 0,
    val storedOutput: Int = 0,
    val storeOutputInWarehouse: Boolean = false,
    val haltedReason: String? = null
)

@JsonClass(generateAdapter = true)
data class Settlement(
    val id: String,
    val name: String,
    val type: SettlementType,
    val culture: CultureId,
    val factionId: String,
    val ownerName: String,
    val ownedByPlayer: Boolean = false,
    val x: Float,
    val y: Float,
    val prosperity: Int,
    val loyalty: Int,
    val militia: Int,
    val garrison: List<PartyTroopStack>,
    val market: Map<String, MarketEntry>,
    val boundTownId: String? = null,
    val primaryGoodId: TradeGoodId,
    val wallLevel: Int = 1,
    val recruitPool: Map<String, Int> = emptyMap(),
    val tavernCompanionIds: List<String> = emptyList(),
    val tavernMercenaries: List<PartyTroopStack> = emptyList(),
    val isUnderSiege: Boolean = false,
    val besiegerFactionId: String? = null,
    val siegeProgress: Float = 0f,
    val raidedUntilDay: Int = 0,
    val workshops: List<Workshop> = emptyList(),
    val lastSupplyNote: String = "",
    val security: Int = 70
)

@JsonClass(generateAdapter = true)
data class Faction(
    val id: String,
    val name: String,
    val culture: CultureId,
    val colorHex: Long,
    val rulerName: String,
    val sigil: BannerSigil,
    val treasury: Int,
    val warsWith: List<String> = emptyList(),
    val activePolicies: List<KingdomPolicy> = emptyList(),
    val warExhaustion: Int = 0,
    val nobleClansCount: Int = 3,
    val vassalOfFactionId: String? = null,
    val trustWithPlayer: Int = 50,
    val taxRatePct: Int = 15,
    val patronContributions: Map<String, Int> = emptyMap(),
    val lastTreasuryNote: String = "",
    val diplomatId: String? = null,
    val diplomatName: String? = null,
    val diplomatTitle: String? = null,
    val diplomatSkill: Int = 0,
    val diplomatSpecialty: String = "",
    val chiefOfWarId: String? = null,
    val chiefOfWarName: String? = null,
    val lastMarshalElectionDay: Int = 1,
    val strategicOrder: StrategicOrderType = StrategicOrderType.NONE,
    val strategicTargetSettlementId: String? = null,
    val strategicTargetX: Float? = null,
    val strategicTargetY: Float? = null,
    val strategicTargetLabel: String = ""
)

@JsonClass(generateAdapter = true)
data class DiplomaticTreaty(
    val factionA: String,
    val factionB: String,
    val stance: DiplomaticStance,
    val warScoreAtoB: Int = 0,
    val tributePerDay: Int = 0,
    val foodPerDay: Int = 0,
    val signedDay: Int = 1,
    val truceUntilDay: Int = 0,
    val hostageCountA: Int = 0,
    val hostageCountB: Int = 0,
    val marriagePact: Boolean = false,
    val scutageRate: Int = 0
) {
    fun involves(f1: String, f2: String): Boolean =
        (factionA == f1 && factionB == f2) || (factionA == f2 && factionB == f1)

    fun otherFaction(f: String): String = if (factionA == f) factionB else factionA
}

@JsonClass(generateAdapter = true)
data class WorldParty(
    val id: String,
    val name: String,
    val type: WorldPartyType,
    val factionId: String?,
    val x: Float,
    val y: Float,
    val targetX: Float,
    val targetY: Float,
    val targetSettlementId: String? = null,
    val troops: List<PartyTroopStack>,
    val prisoners: List<PrisonerStack> = emptyList(),
    val gold: Int,
    val speed: Float,
    val aiState: PartyAiState = PartyAiState.PATROL,
    val defeatedUntilDay: Int = 0,
    val routeWaypoints: List<MapWaypoint> = emptyList(),
    val commanderId: String? = null,
    val clashingWithName: String? = null,
    val clashAnimTicks: Int = 0,
    val homeCulture: CultureId? = null,
    val isPlayerCaravan: Boolean = false,
    val caravanId: String? = null,
    val cargo: Map<String, Int> = emptyMap(),
    val cargoCostBasis: Int = 0,
    val originSettlementName: String? = null,
    val restingSettlementId: String? = null,
    val restingUntilDay: Int = 0,
    val lastArmyExpansionDay: Int = 0
) {
    val totalHealthy: Int get() = troops.sumOf { it.healthyCount }
    val totalCount: Int get() = troops.sumOf { it.totalCount }
}

@JsonClass(generateAdapter = true)
data class PlayerCaravan(
    val id: String,
    val partyId: String,
    val leaderCompanionId: String,
    val leaderName: String,
    val isElite: Boolean = false,
    val formedDay: Int = 1,
    val originTownId: String,
    val currentTownId: String,
    val targetTownId: String,
    val totalProfitEarned: Int = 0,
    val lastArrivalProfit: Int = 0,
    val troopsCount: Int = 30,
    val isActive: Boolean = true
)

@JsonClass(generateAdapter = true)
data class ActiveQuest(
    val id: String,
    val type: QuestType,
    val title: String,
    val description: String,
    val giverSettlementId: String,
    val giverSettlementName: String,
    val targetFactionOrGoodId: String,
    val targetCount: Int,
    val progress: Int = 0,
    val rewardGold: Int,
    val rewardRenown: Int,
    val expiresDay: Int,
    val giverNobleId: String? = null,
    val giverNotableName: String? = null,
    val destinationSettlementId: String? = null,
    val targetPartyId: String? = null
)

@JsonClass(generateAdapter = true)
data class HeroStats(
    val name: String,
    val culture: CultureId,
    val background: HeroBackground,
    val sigil: BannerSigil,
    val bannerColorHex: Long,
    val age: Int = 22,
    val isFemale: Boolean = false,
    val alive: Boolean = true,
    val deathReason: String? = null,
    val level: Int = 1,
    val xp: Int = 0,
    val skillPoints: Int = 1,
    val attributePoints: Int = 1,
    val focusPointsAvailable: Int = 2,
    val attributes: Map<String, Int> = mapOf(
        "VIGOR" to 2, "CONTROL" to 2, "ENDURANCE" to 2,
        "CUNNING" to 2, "SOCIAL" to 2, "INTELLIGENCE" to 2
    ),
    val focusPoints: Map<String, Int> = mapOf(
        "ONE_HANDED" to 1, "RIDING" to 1, "LEADERSHIP" to 1, "CHARM" to 1
    ),
    val skillLevels: Map<String, Int> = mapOf(
        "ONE_HANDED" to 25, "TWO_HANDED" to 15, "POLEARM" to 15,
        "BOW" to 15, "CROSSBOW" to 10, "THROWING" to 10,
        "RIDING" to 20, "ATHLETICS" to 20, "SMITHING" to 10,
        "SCOUTING" to 15, "TACTICS" to 15, "ROGUERY" to 10,
        "CHARM" to 20, "LEADERSHIP" to 20, "TRADE" to 15,
        "STEWARD" to 15, "MEDICINE" to 15, "ENGINEERING" to 10
    ),
    val skillXp: Map<String, Int> = emptyMap(),
    val unlockedPerkIds: List<String> = emptyList(),
    val leadership: Int = 1,
    val tactics: Int = 1,
    val steward: Int = 1,
    val trade: Int = 1,
    val medicine: Int = 1,
    val prowess: Int = 1,
    val charisma: Int = 2,
    val fame: Int = 15,
    val tournamentWins: Int = 0,
    val currentHp: Int = 120,
    val maxHp: Int = 120,
    val weaponId: String = "wp_iron_spatha",
    val armorId: String = "ar_padded_gambeson",
    val shieldId: String? = "sh_oak_kite",
    val mountId: String? = null,
    val bannerSecondaryColorHex: Long = 0xFFD7AF5AL
)

@JsonClass(generateAdapter = true)
data class ClanState(
    val clanName: String = "Clan Ironhart",
    val tier: Int = 0,
    val renown: Int = 15,
    val influence: Int = 10,
    val allegianceType: AllegianceType = AllegianceType.INDEPENDENT,
    val allegianceFactionId: String? = null,
    val companionIds: List<String> = emptyList(),
    val workshops: List<Workshop> = emptyList(),
    val relationWithFactions: Map<String, Int> = emptyMap(),
    val spouse: HeirMember? = null,
    val children: List<HeirMember> = emptyList(),
    val clanRoles: Map<String, String> = emptyMap(), // ClanRole.name -> "HERO" / "SPOUSE" / companionId
    val spousePregnant: Boolean = false,
    val pregnancyDueDay: Int = 0,
    val marriageDay: Int = 0,
    val lastPregnancyRollDay: Int = 0,
    val diplomaticCredibility: Int = 75,
    val caravans: List<PlayerCaravan> = emptyList(),
    val bannerSecondaryColorHex: Long = 0xFFD7AF5AL,
    val bannerSigil: BannerSigil? = null,
    val vassalMerit: Int = 0,
    val clanFounded: Boolean = false,
    val siblings: List<HeirMember> = emptyList(),
    val vassalClansCreated: Int = 0,
    val clanTreasury: Int = 0,
    val factionContributions: Map<String, Int> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class CampaignLogEntry(
    val day: Int,
    val text: String,
    val category: LogCategory
)

@JsonClass(generateAdapter = true)
data class CampaignState(
    val saveId: String,
    val campaignName: String,
    val day: Int = 1,
    val hourOfDay: Float = 8f,
    val isPaused: Boolean = false,
    val timeSpeed: Int = 1,
    val playerX: Float,
    val playerY: Float,
    val targetX: Float,
    val targetY: Float,
    val targetWaypoints: List<MapWaypoint> = emptyList(),
    val targetSettlementId: String? = null,
    val targetPartyId: String? = null,
    val waitingInSettlementId: String? = null,
    val playerGold: Int = 1500,
    val playerMorale: Int = 65,
    val playerTroops: List<PartyTroopStack>,
    val playerPrisoners: List<PrisonerStack> = emptyList(),
    val capturedLords: List<CapturedLord> = emptyList(),
    val inventoryGoods: Map<String, Int> = emptyMap(),
    val ownedEquipmentIds: List<String> = listOf("wp_iron_spatha", "ar_padded_gambeson", "sh_oak_kite"),
    val hero: HeroStats,
    val clan: ClanState,
    val commanderRoles: Map<String, TroopFormation> = emptyMap(),
    val dispatchedCommanders: Map<String, String> = emptyMap(),
    val customRecruitedCommanders: List<CompanionHero> = emptyList(),
    val dynamicCompanions: List<CompanionHero> = emptyList(),
    val executedLords: List<String> = emptyList(),
    val dread: Int = 0,
    val nobles: List<NoblePerson> = emptyList(),
    val story: StoryState = StoryState(),
    val pendingElection: RoyalElectionState? = null,
    val battleDeathEnabled: Boolean = true,
    val factions: List<Faction>,
    val treaties: List<DiplomaticTreaty> = emptyList(),
    val settlements: List<Settlement>,
    val worldParties: List<WorldParty>,
    val activeQuests: List<ActiveQuest> = emptyList(),
    val chronicle: List<CampaignLogEntry> = emptyList(),
    val soundMuted: Boolean = false,
    val forgedWeapons: List<EquipmentItem> = emptyList(),
    val smithing: SmithingState = SmithingState(),
    val pendingMarriageProposal: IncomingMarriageProposal? = null,
    val lastWeddingMessage: String? = null,
    val pendingFiefDistribution: FiefDistributionVote? = null,
    val pendingCaptivity: PlayerCaptivityState? = null,
    val pendingRhagaeaLeadershipChoice: Boolean = false,
    val aiHeldPrisoners: List<AiHeldPrisoner> = emptyList(),
    val activeEnvoys: List<DiplomaticEnvoy> = emptyList(),
    val pendingEnvoyResponse: EnvoyResponseOffer? = null,
    val pendingMarshalElection: MarshalElectionState? = null
) {
    val currentYear: Int get() = 1084 + (day - 1) / 84
}
