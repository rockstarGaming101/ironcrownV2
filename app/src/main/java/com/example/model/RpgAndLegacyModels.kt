package com.example.model

import com.squareup.moshi.JsonClass

enum class BannerAttribute(
    val code: String,
    val title: String,
    val description: String
) {
    VIGOR("VIG", "Vigor", "Physical strength governing melee weapons (One-Handed, Two-Handed, Polearm)."),
    CONTROL("CTR", "Control", "Aim and steadiness governing ranged mastery (Bow, Crossbow, Throwing)."),
    ENDURANCE("END", "Endurance", "Stamina and horsemanship (Riding, Athletics, Smithing)."),
    CUNNING("CNG", "Cunning", "Battlefield guile and instinct (Scouting, Tactics, Roguery)."),
    SOCIAL("SOC", "Social", "Presence and persuasion (Charm, Leadership, Trade)."),
    INTELLIGENCE("INT", "Intelligence", "Logistics, medicine, and engineering (Steward, Medicine, Engineering).")
}

enum class BannerSkill(
    val title: String,
    val attribute: BannerAttribute,
    val summary: String
) {
    ONE_HANDED("One-Handed", BannerAttribute.VIGOR, "Increases one-handed sword/axe damage & swing speed."),
    TWO_HANDED("Two-Handed", BannerAttribute.VIGOR, "Boosts heavy axe/greatsword cleave & Bash power."),
    POLEARM("Polearm", BannerAttribute.VIGOR, "Strengthens lance thrusts and anti-cavalry reach."),
    BOW("Bow", BannerAttribute.CONTROL, "Increases warbow damage, draw speed & mounted accuracy."),
    CROSSBOW("Crossbow", BannerAttribute.CONTROL, "Improves crossbow reload speed & bolt penetration."),
    THROWING("Throwing", BannerAttribute.CONTROL, "Boosts skirmish javelins and shield-breaking throws."),
    RIDING("Riding", BannerAttribute.ENDURANCE, "Increases mount charge speed & party cavalry pace."),
    ATHLETICS("Athletics", BannerAttribute.ENDURANCE, "Boosts foot speed, Hero HP & dodge stamina."),
    SMITHING("Smithing", BannerAttribute.ENDURANCE, "Unlocks masterwork weapon forging & smithing profit."),
    SCOUTING("Scouting", BannerAttribute.CUNNING, "Boosts campaign map travel speed, night vision & spot range."),
    TACTICS("Tactics", BannerAttribute.CUNNING, "Increases auto-resolve power, starting deployment edge & flanks."),
    ROGUERY("Roguery", BannerAttribute.CUNNING, "Increases battle loot, extortion odds & bandit ransom."),
    CHARM("Charm", BannerAttribute.SOCIAL, "Boosts noble Favor gain, persuasion, marriage & election votes."),
    LEADERSHIP("Leadership", BannerAttribute.SOCIAL, "Raises warband morale, party cap & troop XP gain."),
    TRADE("Trade", BannerAttribute.SOCIAL, "Cuts market tariff spread & boosts workshop/caravan income."),
    STEWARD("Steward", BannerAttribute.INTELLIGENCE, "Increases party size limit & reduces troop daily wages."),
    MEDICINE("Medicine", BannerAttribute.INTELLIGENCE, "Saves wounded soldiers from death & speeds daily healing."),
    ENGINEERING("Engineering", BannerAttribute.INTELLIGENCE, "Speeds siege ram/wall assault & improves gatehouse defense.")
}

data class SkillPerk(
    val id: String,
    val skill: BannerSkill,
    val requiredLevel: Int,
    val name: String,
    val branch: Int, // 0 or 1 choice at this tier
    val effectSummary: String
)

data class CharacterOriginStage(
    val id: String,
    val stageIndex: Int, // 0=Family, 1=Childhood, 2=Youth, 3=Adulthood
    val title: String,
    val description: String,
    val attrBonuses: Map<BannerAttribute, Int>,
    val focusBonuses: Map<BannerSkill, Int>,
    val startingGoldBonus: Int = 0,
    val startingFameBonus: Int = 0
)

enum class ClanRole(val label: String, val skill: BannerSkill, val summary: String) {
    QUARTERMASTER("Quartermaster", BannerSkill.STEWARD, "Governs Party Capacity, Food & Wages"),
    SCOUT("Scout", BannerSkill.SCOUTING, "Governs Map Speed & Night Vision"),
    SURGEON("Surgeon", BannerSkill.MEDICINE, "Governs Wounded Survival & Daily Healing"),
    ENGINEER("Engineer", BannerSkill.ENGINEERING, "Governs Siege Speed & Wall Assault")
}

enum class NoblePersonality(val label: String, val summary: String) {
    UPSTANDING("Upstanding", "Values honor, chivalry, and lawful oaths; despises unprovoked wars."),
    MARTIAL("Martial", "Respects battlefield courage, fame, and decisive commanders."),
    CALCULATING("Calculating", "Weighs power, silver, and security before pledging loyalty."),
    CUNNING("Cunning", "Pragmatic schemer who respects strength and timely leverage."),
    CRUEL("Ruthless", "Yields mainly to dread and overwhelming steel; quick to raid.")
}

@JsonClass(generateAdapter = true)
data class NoblePerson(
    val id: String,
    val name: String,
    val clanName: String,
    val factionId: String,
    val culture: CultureId,
    val age: Int,
    val isFemale: Boolean = false,
    val isRuler: Boolean = false,
    val isEligibleForMarriage: Boolean = false,
    val parentNobleId: String? = null,
    val spouseNobleId: String? = null,
    val favorWithPlayer: Int = 0, // -100..100
    val loyaltyToRuler: Int = 65, // 0..100
    val charisma: Int = 3,
    val prowess: Int = 3,
    val homeSettlementId: String,
    val partyId: String? = null,
    val alive: Boolean = true,
    val title: String = "Warchief",
    val isWidowed: Boolean = false,
    val deceasedSpouseName: String? = null,
    val currentLocationId: String? = null,
    val deathReason: String? = null,
    val spouseDisplayName: String? = null,
    val cruelTrait: Int = 0, // -2 merciful .. +2 cruel
    val honorTrait: Int = 0,  // -2 devious .. +2 honorable
    val personality: NoblePersonality = NoblePersonality.CALCULATING,
    val personalStory: String = "",
    val ambitionNote: String = "",
    val treasuryGold: Int = 2200,
    val lastSeenSettlementId: String? = null,
    val lastSeenDay: Int = 1,
    val restingSettlementId: String? = null,
    val restingUntilDay: Int = 0
)

@JsonClass(generateAdapter = true)
data class AiHeldPrisoner(
    val id: String,
    val prisonerNobleId: String,
    val prisonerName: String,
    val prisonerFactionId: String,
    val captorNobleId: String?,
    val captorName: String,
    val captorFactionId: String?,
    val capturedDay: Int,
    val wasRuler: Boolean = false
)

data class SettlementNotable(
    val id: String,
    val name: String,
    val roleTitle: String,
    val factionTraitLabel: String,
    val settlementId: String,
    val culture: CultureId,
    val isFemale: Boolean,
    val greeting: String,
    val offeredQuests: List<QuestType>
)

enum class MarriageTransferMode(val label: String) {
    JOIN_PLAYER_CLAN("Join Your Clan (Pay Dowry)"),
    MARRY_OFF_TO_TARGET_CLAN("Marry Off / Wed Into Their Clan")
}

@JsonClass(generateAdapter = true)
data class FiefCandidate(
    val candidateId: String,
    val name: String,
    val clanName: String,
    val isPlayer: Boolean,
    val existingFiefCount: Int = 0,
    val meritScore: Int,
    val baseVotes: Int,
    val wasCaptor: Boolean = false,
    val performanceScore: Int = 0,
    val performanceNote: String = "",
    val isCrownKeep: Boolean = false
)

@JsonClass(generateAdapter = true)
data class FiefDistributionVote(
    val settlementId: String,
    val settlementName: String,
    val factionId: String,
    val factionName: String = "",
    val candidates: List<FiefCandidate>,
    val playerMeritScore: Int = 0,
    val canKeepInCrown: Boolean = false,
    val rulerName: String = "",
    val capturedByName: String = ""
)

@JsonClass(generateAdapter = true)
data class PlayerCaptivityState(
    val captorName: String,
    val captorFactionId: String?,
    val ransomDemandGold: Int,
    val capturedDay: Int,
    val captorPartyId: String? = null,
    val daysInCaptivity: Int = 0,
    val escapeAttempts: Int = 0,
    val rescueProgress: Int = 0,
    val rescueBannerActive: Boolean = false,
    val rescueSourceLabel: String? = null,
    val statusNote: String = "Bound in the enemy's baggage train."
)

@JsonClass(generateAdapter = true)
data class IncomingMarriageProposal(
    val proposerNobleId: String,
    val proposerName: String,
    val proposerTitle: String,
    val clanName: String,
    val factionId: String,
    val age: Int,
    val dowryOffered: Int,
    val isWidowed: Boolean = false
)

@JsonClass(generateAdapter = true)
data class HeirMember(
    val id: String,
    val name: String,
    val relation: String, // "Spouse", "Son", "Daughter", "Brother", "Sister"
    val culture: CultureId,
    val age: Int,
    val isFemale: Boolean,
    val vigor: Int = 2,
    val control: Int = 2,
    val endurance: Int = 2,
    val cunning: Int = 2,
    val social: Int = 3,
    val intelligence: Int = 2,
    val attackBonus: Int = 26,
    val armorBonus: Int = 22,
    val educationStage: Int = 0,
    val traitTag: String = ""
)

enum class SmithingMaterial(
    val displayName: String,
    val tier: Int,
    val baseValue: Int
) {
    HARDWOOD("Hardwood", 1, 28),
    CHARCOAL("Charcoal", 1, 32),
    CRUDE_IRON("Crude Iron", 1, 26),
    WROUGHT_IRON("Wrought Iron", 2, 44),
    IRON("Iron Ingot", 3, 68),
    STEEL("Steel Ingot", 4, 115),
    FINE_STEEL("Fine Steel", 5, 195),
    THAMASKENE_STEEL("Thamaskene Steel", 6, 360)
}

enum class SmithingWeaponClass(
    val label: String,
    val weaponKind: WeaponKind,
    val baseDamage: Int,
    val baseSpeed: Float,
    val reach: Float
) {
    ONE_HANDED_SWORD("One-Handed Sword", WeaponKind.ONE_HANDED, 22, 4f, 48f),
    TWO_HANDED_AXE("Two-Handed Great Axe", WeaponKind.TWO_HANDED, 34, -4f, 56f),
    TWO_HANDED_SWORD("Two-Handed Greatsword", WeaponKind.TWO_HANDED, 32, 0f, 54f),
    POLEARM_LANCE("Cavalry Lance / Glaive", WeaponKind.POLEARM, 36, 4f, 62f)
}

enum class SmithingPartSlot(val label: String) {
    BLADE("Blade / Head"),
    GUARD("Crossguard / Collar"),
    GRIP("Grip / Haft"),
    POMMEL("Pommel / Buttcap")
}

enum class SmithingQuality(
    val label: String,
    val damageMult: Float,
    val priceMult: Float,
    val speedMod: Float
) {
    CRACKED("Cracked", 0.84f, 0.65f, -3f),
    COMMON("Standard", 1.00f, 1.00f, 0f),
    FINE("Fine", 1.12f, 1.45f, 2f),
    MASTERWORK("Masterwork", 1.24f, 2.25f, 4f),
    LEGENDARY("Legendary", 1.38f, 3.60f, 6f)
}

data class SmithingPart(
    val id: String,
    val slot: SmithingPartSlot,
    val weaponClass: SmithingWeaponClass,
    val tier: Int, // 1..5
    val name: String,
    val damageBonus: Int,
    val speedBonus: Float,
    val reachBonus: Float,
    val difficulty: Int,
    val materialCosts: Map<SmithingMaterial, Int>
)

@JsonClass(generateAdapter = true)
data class SmithingOrder(
    val id: String,
    val townId: String,
    val clientName: String,
    val nobleId: String? = null,
    val weaponClass: SmithingWeaponClass,
    val minTier: Int,
    val minDamage: Int,
    val difficulty: Int,
    val rewardGold: Int,
    val rewardFavor: Int,
    val expiresDay: Int
)

@JsonClass(generateAdapter = true)
data class SmithingState(
    val staminaByChar: Map<String, Int> = mapOf("HERO" to 100),
    val materials: Map<String, Int> = mapOf(
        SmithingMaterial.CHARCOAL.name to 6,
        SmithingMaterial.CRUDE_IRON.name to 6,
        SmithingMaterial.WROUGHT_IRON.name to 4,
        SmithingMaterial.IRON.name to 2
    ),
    val unlockedPartIds: List<String> = emptyList(),
    val ordersByTown: Map<String, List<SmithingOrder>> = emptyMap(),
    val totalWeaponsForged: Int = 0
)

@JsonClass(generateAdapter = true)
data class RoyalElectionCandidate(
    val candidateId: String,
    val name: String,
    val clanName: String,
    val isPlayer: Boolean,
    val baseSupportVotes: Int
)

@JsonClass(generateAdapter = true)
data class RoyalElectionState(
    val factionId: String,
    val factionName: String,
    val deceasedRulerName: String,
    val candidates: List<RoyalElectionCandidate>,
    val playerBonusVotes: Int = 0
)

@JsonClass(generateAdapter = true)
data class MarshalElectionCandidate(
    val candidateId: String,
    val name: String,
    val clanName: String,
    val isPlayer: Boolean,
    val prowess: Int = 3,
    val leadership: Int = 3,
    val tactics: Int = 3,
    val meritScore: Int = 0,
    val baseSupportVotes: Int = 1,
    val summary: String = ""
)

@JsonClass(generateAdapter = true)
data class MarshalElectionState(
    val factionId: String,
    val factionName: String,
    val reason: String,
    val nextElectionDay: Int,
    val candidates: List<MarshalElectionCandidate>
)

enum class ProfessionKind(val title: String, val subtitle: String) {
    BARTENDER("Tavern Barkeep", "Pour ales & wines rapidly for thirsty patrons to earn tips and Charm XP."),
    CARGO_HAULER("Goods Transporter", "Haul guild freight overland to another town for a rich payout & Trade XP."),
    VILLAGE_FARMER("Village Harvester", "Gather ripe golden harvests while clearing weeds for Denars & Athletics XP."),
    BLACKSMITH("Master Blacksmith", "Strike heated steel on the anvil sweet-spot to forge blades for Denars & Smithing XP.")
}

@JsonClass(generateAdapter = true)
data class StoryState(
    val chapter: Int = 1, // 1..12
    val cluesGathered: Int = 0, // 0..3 for Dragon Banner fragments
    val spokeWithCultureIds: List<String> = emptyList(),
    val dragonBannerAssembled: Boolean = false,
    val completedChapters: List<Int> = emptyList(),
    val tutorialCompleted: Boolean = false,
    val tutorialSkipped: Boolean = false,
    val sisterRescued: Boolean = false,
    val sisterName: String = "Alina",
    val brotherName: String = "Nogand",
    val brotherCompanionId: String? = null,
    val clanEstablished: Boolean = false,
    val conspiracyStrength: Int = 0,
    val conspiracyRaidsDefeated: Int = 0
)
