package com.example.data

import com.example.model.*

object BannerlordRpgCatalog {

    val creationStages: List<CharacterOriginStage> = listOf(
        // Stage 0: Family Origin
        CharacterOriginStage(
            id = "fam_retainers",
            stageIndex = 0,
            title = "Baronial Retainers",
            description = "Raised among armored bannermen in a border keep.",
            attrBonuses = mapOf(BannerAttribute.VIGOR to 1, BannerAttribute.SOCIAL to 1),
            focusBonuses = mapOf(BannerSkill.ONE_HANDED to 1, BannerSkill.LEADERSHIP to 1),
            startingGoldBonus = 300,
            startingFameBonus = 10
        ),
        CharacterOriginStage(
            id = "fam_merchants",
            stageIndex = 0,
            title = "Urban Guild Merchants",
            description = "Grew up tallying silver tariffs and spice caravans.",
            attrBonuses = mapOf(BannerAttribute.SOCIAL to 1, BannerAttribute.INTELLIGENCE to 1),
            focusBonuses = mapOf(BannerSkill.TRADE to 1, BannerSkill.CHARM to 1),
            startingGoldBonus = 950
        ),
        CharacterOriginStage(
            id = "fam_nomads",
            stageIndex = 0,
            title = "Steppe Horse-Clans",
            description = "Born in the saddle beneath endless autumn skies.",
            attrBonuses = mapOf(BannerAttribute.CONTROL to 1, BannerAttribute.ENDURANCE to 1),
            focusBonuses = mapOf(BannerSkill.BOW to 1, BannerSkill.RIDING to 1),
            startingGoldBonus = 250
        ),
        CharacterOriginStage(
            id = "fam_scholars",
            stageIndex = 0,
            title = "Healers & Siegecrafters",
            description = "Trained in herbcraft, ballista torsion, and logistics.",
            attrBonuses = mapOf(BannerAttribute.INTELLIGENCE to 1, BannerAttribute.CUNNING to 1),
            focusBonuses = mapOf(BannerSkill.MEDICINE to 1, BannerSkill.ENGINEERING to 1),
            startingGoldBonus = 350
        ),

        // Stage 1: Early Childhood
        CharacterOriginStage(
            id = "child_attention",
            stageIndex = 1,
            title = "Led Childhood Games",
            description = "Other youths naturally rallied behind your wooden banner.",
            attrBonuses = mapOf(BannerAttribute.SOCIAL to 1),
            focusBonuses = mapOf(BannerSkill.CHARM to 1, BannerSkill.LEADERSHIP to 1)
        ),
        CharacterOriginStage(
            id = "child_brawn",
            stageIndex = 1,
            title = "Prowess & Heavy Staves",
            description = "Spent dawn hours sparring at the practice pell.",
            attrBonuses = mapOf(BannerAttribute.VIGOR to 1),
            focusBonuses = mapOf(BannerSkill.TWO_HANDED to 1, BannerSkill.ATHLETICS to 1)
        ),
        CharacterOriginStage(
            id = "child_sharp_eye",
            stageIndex = 1,
            title = "Tracked Forest Game",
            description = "Hunted stags and spotted tracks through mist.",
            attrBonuses = mapOf(BannerAttribute.CONTROL to 1),
            focusBonuses = mapOf(BannerSkill.BOW to 1, BannerSkill.SCOUTING to 1)
        ),
        CharacterOriginStage(
            id = "child_cunning",
            stageIndex = 1,
            title = "Studied Sieges & Ledgers",
            description = "Obsessed over fortress blueprints and supply tallies.",
            attrBonuses = mapOf(BannerAttribute.INTELLIGENCE to 1),
            focusBonuses = mapOf(BannerSkill.STEWARD to 1, BannerSkill.TACTICS to 1)
        ),

        // Stage 2: Youth Training
        CharacterOriginStage(
            id = "youth_squire",
            stageIndex = 2,
            title = "Squired for a Knightly Host",
            description = "Couched lances and polished warhorse barding on campaign.",
            attrBonuses = mapOf(BannerAttribute.ENDURANCE to 1),
            focusBonuses = mapOf(BannerSkill.POLEARM to 1, BannerSkill.RIDING to 1),
            startingGoldBonus = 200
        ),
        CharacterOriginStage(
            id = "youth_caravan",
            stageIndex = 2,
            title = "Guarded Overland Caravans",
            description = "Outsmarted highwaymen along mountain passes.",
            attrBonuses = mapOf(BannerAttribute.CUNNING to 1),
            focusBonuses = mapOf(BannerSkill.CROSSBOW to 1, BannerSkill.ROGUERY to 1),
            startingGoldBonus = 450
        ),
        CharacterOriginStage(
            id = "youth_smith",
            stageIndex = 2,
            title = "Worked a Garrison Forge",
            description = "Tempered spatha blades and hammered rivets until dusk.",
            attrBonuses = mapOf(BannerAttribute.VIGOR to 1),
            focusBonuses = mapOf(BannerSkill.SMITHING to 1, BannerSkill.ONE_HANDED to 1),
            startingGoldBonus = 300
        ),
        CharacterOriginStage(
            id = "youth_envoy",
            stageIndex = 2,
            title = "Served as Heraldic Page",
            description = "Learned courtly etiquette, royal law, and diplomacy.",
            attrBonuses = mapOf(BannerAttribute.SOCIAL to 1),
            focusBonuses = mapOf(BannerSkill.CHARM to 1, BannerSkill.TRADE to 1),
            startingFameBonus = 10
        ),

        // Stage 3: Adulthood Calling
        CharacterOriginStage(
            id = "adult_commander",
            stageIndex = 3,
            title = "Defeated a Raider Band",
            description = "Took command after ambushing looters threatening your kin.",
            attrBonuses = mapOf(BannerAttribute.CUNNING to 1),
            focusBonuses = mapOf(BannerSkill.TACTICS to 1, BannerSkill.LEADERSHIP to 1),
            startingFameBonus = 15
        ),
        CharacterOriginStage(
            id = "adult_duelist",
            stageIndex = 3,
            title = "Won a Local Arena Melee",
            description = "Dropped three rivals with a heavy weapon and earned a purse.",
            attrBonuses = mapOf(BannerAttribute.VIGOR to 1),
            focusBonuses = mapOf(BannerSkill.ONE_HANDED to 1, BannerSkill.TWO_HANDED to 1),
            startingGoldBonus = 400,
            startingFameBonus = 12
        ),
        CharacterOriginStage(
            id = "adult_outrider",
            stageIndex = 3,
            title = "Rode as Border Scout",
            description = "Outpaced warparties across rivers and deserts.",
            attrBonuses = mapOf(BannerAttribute.ENDURANCE to 1),
            focusBonuses = mapOf(BannerSkill.SCOUTING to 1, BannerSkill.THROWING to 1),
            startingGoldBonus = 250
        ),
        CharacterOriginStage(
            id = "adult_sapper",
            stageIndex = 3,
            title = "Tended Wounded & Breaches",
            description = "Pulled iron bolts under siege fire and rebuilt palisades.",
            attrBonuses = mapOf(BannerAttribute.INTELLIGENCE to 1),
            focusBonuses = mapOf(BannerSkill.MEDICINE to 1, BannerSkill.ENGINEERING to 1)
        )
    )

    val perks: List<SkillPerk> = listOf(
        // One-Handed
        SkillPerk("perk_1h_basher", BannerSkill.ONE_HANDED, 25, "Basher", 0, "+20% Shield Bash / Power Strike damage"),
        SkillPerk("perk_1h_deflect", BannerSkill.ONE_HANDED, 25, "Deflect", 1, "+10% Hero Shield & Melee Armor"),
        SkillPerk("perk_1h_swift", BannerSkill.ONE_HANDED, 50, "Swift Strike", 0, "+15% Hero Sword Attack Speed & Damage"),
        SkillPerk("perk_1h_steel_core", BannerSkill.ONE_HANDED, 75, "Steel Core", 0, "+18 Hero Max HP & +5 Infantry Armor"),

        // Two-Handed
        SkillPerk("perk_2h_cleaver", BannerSkill.TWO_HANDED, 25, "Strong Grip", 0, "+15% Heavy Melee Damage"),
        SkillPerk("perk_2h_terror", BannerSkill.TWO_HANDED, 50, "Baptised in Blood", 0, "+3 Dread & +15% Morale Shock on kills"),

        // Polearm
        SkillPerk("perk_pol_pike", BannerSkill.POLEARM, 25, "Pike Bracing", 0, "+15% Cavalry & Lance Charge Damage"),
        SkillPerk("perk_pol_phalanx", BannerSkill.POLEARM, 50, "Phalanx Drill", 0, "+10% Infantry & Cavalry Armor"),

        // Bow
        SkillPerk("perk_bow_archery", BannerSkill.BOW, 25, "Dead Aim", 0, "+18% Bow & Archer Unit Damage"),
        SkillPerk("perk_bow_nomad", BannerSkill.BOW, 50, "Mounted Archer", 0, "+15% Horse Archer Skirmish Accuracy"),

        // Crossbow & Throwing
        SkillPerk("perk_xbow_bolts", BannerSkill.CROSSBOW, 25, "Bolt Piercer", 0, "+20% Crossbow Armor Penetration"),
        SkillPerk("perk_thr_skirmish", BannerSkill.THROWING, 25, "Skirmisher Pouch", 0, "+15% Battle Hero Ranged Speed"),

        // Riding & Athletics & Smithing
        SkillPerk("perk_rid_nomad", BannerSkill.RIDING, 25, "Nomadic Traditions", 0, "+12% Campaign Map Cavalry Speed"),
        SkillPerk("perk_rid_charger", BannerSkill.RIDING, 50, "Full Speed", 0, "+20% Mounted Charge Impact in 2D Battle"),
        SkillPerk("perk_ath_sturdy", BannerSkill.ATHLETICS, 25, "Mighty Blow", 0, "+25 Hero Max HP & +10% Foot Speed"),
        SkillPerk("perk_ath_wellbuilt", BannerSkill.ATHLETICS, 50, "Peak Form", 0, "+35 Hero Max HP & +15% Stamina"),
        SkillPerk("perk_smi_forger", BannerSkill.SMITHING, 25, "Efficient Smelter", 0, "+30% Forge Minigame Earnings"),
        SkillPerk("perk_smi_master", BannerSkill.SMITHING, 50, "Masterwork Steel", 0, "+8 Hero Weapon Bonus Damage"),

        // Scouting, Tactics, Roguery
        SkillPerk("perk_sct_tracker", BannerSkill.SCOUTING, 25, "Keen Sight", 0, "+15% Map Speed & Night Vision"),
        SkillPerk("perk_sct_pathfinder", BannerSkill.SCOUTING, 50, "Pathfinder", 0, "+25% Road & Forest March Bonus"),
        SkillPerk("perk_tac_tight", BannerSkill.TACTICS, 25, "Tactical Superiority", 0, "+12% Auto-Resolve & Flank Bonus"),
        SkillPerk("perk_tac_horde", BannerSkill.TACTICS, 50, "Pre-Battle Ambush", 0, "+10% All Allied Formation Damage"),
        SkillPerk("perk_rog_loot", BannerSkill.ROGUERY, 25, "Deep Pockets", 0, "+25% Battle Loot & Ransom Gold"),
        SkillPerk("perk_rog_extort", BannerSkill.ROGUERY, 50, "Highway Toll", 0, "+20% Caravan Extortion & Minigame Cut"),

        // Charm, Leadership, Trade
        SkillPerk("perk_chm_likable", BannerSkill.CHARM, 25, "Diplomacy Envoy", 0, "+25% Noble Favor Gain & Persuasion"),
        SkillPerk("perk_chm_suitor", BannerSkill.CHARM, 50, "Courtly Silver Tongue", 0, "+15% Marriage & Election Vote Power"),
        SkillPerk("perk_ldr_inspire", BannerSkill.LEADERSHIP, 25, "Inspiring Leader", 0, "+20% Post-Battle Troop XP & +10 Morale"),
        SkillPerk("perk_ldr_authority", BannerSkill.LEADERSHIP, 50, "Authority", 0, "+15 Party Size Cap & +1 Daily Influence"),
        SkillPerk("perk_trd_appraiser", BannerSkill.TRADE, 25, "Appraiser", 0, "+12% Trade Sell Margins"),
        SkillPerk("perk_trd_artisan", BannerSkill.TRADE, 50, "Artisan Community", 0, "+25% Workshop & Freight Minigame Profit"),

        // Steward, Medicine, Engineering
        SkillPerk("perk_stw_frugal", BannerSkill.STEWARD, 25, "Frugal Quartermaster", 0, "-15% Daily Troop Wages"),
        SkillPerk("perk_stw_muster", BannerSkill.STEWARD, 50, "Garrison Muster", 0, "+18 Max Party Size Limit"),
        SkillPerk("perk_med_prev", BannerSkill.MEDICINE, 25, "Preventive Medicine", 0, "+15% Wounded Survival After Battle"),
        SkillPerk("perk_med_vet", BannerSkill.MEDICINE, 50, "Physician of War", 0, "+50% Faster Daily Troop & Hero Healing"),
        SkillPerk("perk_eng_sapper", BannerSkill.ENGINEERING, 25, "Wall Breacher", 0, "+30% Siege Gate & Wall Breach Damage"),
        SkillPerk("perk_eng_mason", BannerSkill.ENGINEERING, 50, "Foreman Mason", 0, "+30% Castle Defense Gate & Garrison Strength")
    )

    fun buildInitialNobles(factions: List<Faction>, settlements: List<Settlement>): List<NoblePerson> {
        val list = mutableListOf<NoblePerson>()
        val townsByFac = settlements.filter { it.type != SettlementType.VILLAGE }.groupBy { it.factionId }

        factions.forEach { fac ->
            val fiefs = townsByFac[fac.id].orEmpty()
            val capital = fiefs.firstOrNull()?.id ?: settlements.first().id
            val fiefB = fiefs.getOrNull(1)?.id ?: capital
            val fiefC = fiefs.getOrNull(2)?.id ?: capital

            val rulerFemale = fac.rulerName.contains("Empress") || fac.rulerName.contains("Queen")
            val isRhagaea = fac.id == "fac_empire"
            val rulerId = "nob_${fac.id}_ruler"
            list.add(
                NoblePerson(
                    id = rulerId,
                    name = fac.rulerName,
                    clanName = "Clan ${fac.name.split(" ").last()}",
                    factionId = fac.id,
                    culture = fac.culture,
                    age = if (isRhagaea) 44 else 46,
                    isFemale = rulerFemale,
                    isRuler = true,
                    isEligibleForMarriage = false,
                    favorWithPlayer = 5,
                    loyaltyToRuler = 100,
                    charisma = 5,
                    prowess = 4,
                    homeSettlementId = capital,
                    partyId = "lord_${fac.id}_1",
                    title = if (rulerFemale) "Empress" else "Sovereign",
                    isWidowed = isRhagaea,
                    deceasedSpouseName = if (isRhagaea) "Emperor Arenicos" else null
                )
            )

            // Heir / Daughter or Son eligible for marriage!
            val heirNames = when (fac.culture) {
                CultureId.EMPIRE -> listOf("Ira" to true, "Orestes" to false, "Nadea" to true, "Lucon" to false)
                CultureId.VLANDIR -> listOf("Liena" to true, "Aldenric" to false, "Silvind" to true, "Vartin" to false)
                CultureId.STYRGJA -> listOf("Svana" to true, "Vyldar" to false, "Siga" to true, "Ragnarok" to false)
                CultureId.KHUZAAR -> listOf("Abagai" to true, "Mesui" to true, "Hurunag" to false, "Tulag" to false)
                CultureId.ASARAI -> listOf("Arwa" to true, "Ziyad" to false, "Sora" to true, "Adram" to false)
                CultureId.BATTANIA -> listOf("Corein" to true, "Mengus" to false, "Ladogual" to true, "Ergeon" to false)
            }

            // Two Senior Clan Warchiefs
            list.add(
                NoblePerson(
                    id = "nob_${fac.id}_lord2",
                    name = heirNames[1].first,
                    clanName = "House ${heirNames[1].first}",
                    factionId = fac.id,
                    culture = fac.culture,
                    age = 41,
                    isFemale = false,
                    isRuler = false,
                    isEligibleForMarriage = false,
                    favorWithPlayer = 0,
                    loyaltyToRuler = 72,
                    charisma = 4,
                    prowess = 4,
                    homeSettlementId = fiefB,
                    partyId = "lord_${fac.id}_2",
                    title = "Warchief"
                )
            )
            list.add(
                NoblePerson(
                    id = "nob_${fac.id}_lord3",
                    name = heirNames[3].first,
                    clanName = "House ${heirNames[3].first}",
                    factionId = fac.id,
                    culture = fac.culture,
                    age = 34,
                    isFemale = false,
                    isRuler = false,
                    isEligibleForMarriage = true,
                    favorWithPlayer = 0,
                    loyaltyToRuler = 64,
                    charisma = 3,
                    prowess = 5,
                    homeSettlementId = fiefC,
                    partyId = "lord_${fac.id}_3",
                    title = "Warchief"
                )
            )

            // Two Eligible Royal / Noble Scions (Daughters & Sons to court & marry!)
            list.add(
                NoblePerson(
                    id = "nob_${fac.id}_scion1",
                    name = heirNames[0].first,
                    clanName = "Clan ${fac.name.split(" ").last()}",
                    factionId = fac.id,
                    culture = fac.culture,
                    age = 21,
                    isFemale = heirNames[0].second,
                    isRuler = false,
                    isEligibleForMarriage = true,
                    parentNobleId = rulerId,
                    favorWithPlayer = 2,
                    loyaltyToRuler = 90,
                    charisma = 4,
                    prowess = 3,
                    homeSettlementId = capital,
                    title = if (heirNames[0].second) "Lady" else "Warchief"
                )
            )
            list.add(
                NoblePerson(
                    id = "nob_${fac.id}_scion2",
                    name = heirNames[2].first,
                    clanName = "House ${heirNames[1].first}",
                    factionId = fac.id,
                    culture = fac.culture,
                    age = 23,
                    isFemale = heirNames[2].second,
                    isRuler = false,
                    isEligibleForMarriage = true,
                    parentNobleId = "nob_${fac.id}_lord2",
                    favorWithPlayer = 0,
                    loyaltyToRuler = 78,
                    charisma = 4,
                    prowess = 3,
                    homeSettlementId = fiefB,
                    title = if (heirNames[2].second) "Lady" else "Warchief"
                )
            )
        }
        return list
    }

    data class StoryChapterMeta(
        val chapter: Int,
        val title: String,
        val summary: String,
        val objectiveHint: String
    )

    val storyChapters: List<StoryChapterMeta> = listOf(
        StoryChapterMeta(
            1,
            "Chapter I: Ashes of Pendraic",
            "Survivors whisper that three fragments of Emperor Neretzes' Dragon Banner remain hidden across Calradia's great courts.",
            "Raise your Clan to Tier 1, muster 18 soldiers, and gather 3 clues from Nobles or Town Notables."
        ),
        StoryChapterMeta(
            2,
            "Chapter II: Forge the Dragon Banner",
            "Old warlords across Vlandia, the Southern Empire, and Battania hold pieces of the imperial standard.",
            "Win Favor (+15+) with 2 Nobles or complete 2 Quests to uncover all 3 Banner Fragments."
        ),
        StoryChapterMeta(
            3,
            "Chapter III: Claiming a Destiny",
            "With the Dragon Banner restored, declare yourself a Sovereign King or swear fealty as High Vassal and hold a castle or town.",
            "Own at least 1 Castle/Town or lead a Realm with Clan Tier 2+."
        ),
        StoryChapterMeta(
            4,
            "Chapter IV: War for the Ironcrown",
            "Rival crowns tremble before your dynasty. Unite 4+ fortified Towns or Castles under your kingdom's rule.",
            "Hold 4 fortified Fiefs across Calradia to ascend as High Emperor!"
        ),
        StoryChapterMeta(
            5,
            "Epilogue: Sovereign of Calradia",
            "Your dynasty's name is carved into Calradian marble. Rule through your heirs across generations!",
            "Sandbox Dynasty Mode Unlocked (+250 Fame & +40 Influence)."
        )
    )
}
