package com.example.data

import com.example.model.*

object BannerlordRpgCatalog {

    val creationStages: List<CharacterOriginStage> = listOf(
        // Stage 0: Family Origin
        CharacterOriginStage(
            id = "fam_retainers",
            stageIndex = 0,
            title = "Baronial retainers",
            description = "Raised among armored bannermen in a border keep.",
            attrBonuses = mapOf(BannerAttribute.VIGOR to 1, BannerAttribute.SOCIAL to 1),
            focusBonuses = mapOf(BannerSkill.ONE_HANDED to 1, BannerSkill.LEADERSHIP to 1),
            startingGoldBonus = 300,
            startingFameBonus = 10
        ),
        CharacterOriginStage(
            id = "fam_merchants",
            stageIndex = 0,
            title = "Urban guild merchants",
            description = "Grew up tallying silver tariffs and spice caravans.",
            attrBonuses = mapOf(BannerAttribute.SOCIAL to 1, BannerAttribute.INTELLIGENCE to 1),
            focusBonuses = mapOf(BannerSkill.TRADE to 1, BannerSkill.CHARM to 1),
            startingGoldBonus = 950
        ),
        CharacterOriginStage(
            id = "fam_nomads",
            stageIndex = 0,
            title = "Steppe horse-clans",
            description = "Born in the saddle beneath endless autumn skies.",
            attrBonuses = mapOf(BannerAttribute.CONTROL to 1, BannerAttribute.ENDURANCE to 1),
            focusBonuses = mapOf(BannerSkill.BOW to 1, BannerSkill.RIDING to 1),
            startingGoldBonus = 250
        ),
        CharacterOriginStage(
            id = "fam_scholars",
            stageIndex = 0,
            title = "Healers & siegecrafters",
            description = "Trained in herbcraft, ballista torsion, and logistics.",
            attrBonuses = mapOf(BannerAttribute.INTELLIGENCE to 1, BannerAttribute.CUNNING to 1),
            focusBonuses = mapOf(BannerSkill.MEDICINE to 1, BannerSkill.ENGINEERING to 1),
            startingGoldBonus = 350
        ),

        // Stage 1: Early Childhood
        CharacterOriginStage(
            id = "child_attention",
            stageIndex = 1,
            title = "Led childhood games",
            description = "Other youths naturally rallied behind your wooden banner.",
            attrBonuses = mapOf(BannerAttribute.SOCIAL to 1),
            focusBonuses = mapOf(BannerSkill.CHARM to 1, BannerSkill.LEADERSHIP to 1)
        ),
        CharacterOriginStage(
            id = "child_brawn",
            stageIndex = 1,
            title = "Prowess & heavy staves",
            description = "Spent dawn hours sparring at the practice pell.",
            attrBonuses = mapOf(BannerAttribute.VIGOR to 1),
            focusBonuses = mapOf(BannerSkill.TWO_HANDED to 1, BannerSkill.ATHLETICS to 1)
        ),
        CharacterOriginStage(
            id = "child_sharp_eye",
            stageIndex = 1,
            title = "Tracked forest game",
            description = "Hunted stags and spotted tracks through mist.",
            attrBonuses = mapOf(BannerAttribute.CONTROL to 1),
            focusBonuses = mapOf(BannerSkill.BOW to 1, BannerSkill.SCOUTING to 1)
        ),
        CharacterOriginStage(
            id = "child_cunning",
            stageIndex = 1,
            title = "Studied sieges & ledgers",
            description = "Obsessed over fortress blueprints and supply tallies.",
            attrBonuses = mapOf(BannerAttribute.INTELLIGENCE to 1),
            focusBonuses = mapOf(BannerSkill.STEWARD to 1, BannerSkill.TACTICS to 1)
        ),

        // Stage 2: Youth Training
        CharacterOriginStage(
            id = "youth_squire",
            stageIndex = 2,
            title = "Squired for a knightly host",
            description = "Couched lances and polished warhorse barding on campaign.",
            attrBonuses = mapOf(BannerAttribute.ENDURANCE to 1),
            focusBonuses = mapOf(BannerSkill.POLEARM to 1, BannerSkill.RIDING to 1),
            startingGoldBonus = 200
        ),
        CharacterOriginStage(
            id = "youth_caravan",
            stageIndex = 2,
            title = "Guarded overland caravans",
            description = "Outsmarted highwaymen along mountain passes.",
            attrBonuses = mapOf(BannerAttribute.CUNNING to 1),
            focusBonuses = mapOf(BannerSkill.CROSSBOW to 1, BannerSkill.ROGUERY to 1),
            startingGoldBonus = 450
        ),
        CharacterOriginStage(
            id = "youth_smith",
            stageIndex = 2,
            title = "Worked a garrison forge",
            description = "Tempered spatha blades and hammered rivets until dusk.",
            attrBonuses = mapOf(BannerAttribute.VIGOR to 1),
            focusBonuses = mapOf(BannerSkill.SMITHING to 1, BannerSkill.ONE_HANDED to 1),
            startingGoldBonus = 300
        ),
        CharacterOriginStage(
            id = "youth_envoy",
            stageIndex = 2,
            title = "Served as heraldic page",
            description = "Learned courtly etiquette, royal law, and diplomacy.",
            attrBonuses = mapOf(BannerAttribute.SOCIAL to 1),
            focusBonuses = mapOf(BannerSkill.CHARM to 1, BannerSkill.TRADE to 1),
            startingFameBonus = 10
        ),

        // Stage 3: Adulthood Calling
        CharacterOriginStage(
            id = "adult_commander",
            stageIndex = 3,
            title = "Defeated a raider band",
            description = "Took command after ambushing looters threatening your kin.",
            attrBonuses = mapOf(BannerAttribute.CUNNING to 1),
            focusBonuses = mapOf(BannerSkill.TACTICS to 1, BannerSkill.LEADERSHIP to 1),
            startingFameBonus = 15
        ),
        CharacterOriginStage(
            id = "adult_duelist",
            stageIndex = 3,
            title = "Won a local arena melee",
            description = "Dropped three rivals with a heavy weapon and earned a purse.",
            attrBonuses = mapOf(BannerAttribute.VIGOR to 1),
            focusBonuses = mapOf(BannerSkill.ONE_HANDED to 1, BannerSkill.TWO_HANDED to 1),
            startingGoldBonus = 400,
            startingFameBonus = 12
        ),
        CharacterOriginStage(
            id = "adult_outrider",
            stageIndex = 3,
            title = "Rode as border scout",
            description = "Outpaced warparties across rivers and deserts.",
            attrBonuses = mapOf(BannerAttribute.ENDURANCE to 1),
            focusBonuses = mapOf(BannerSkill.SCOUTING to 1, BannerSkill.THROWING to 1),
            startingGoldBonus = 250
        ),
        CharacterOriginStage(
            id = "adult_sapper",
            stageIndex = 3,
            title = "Tended wounded & breaches",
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
        SkillPerk("perk_rid_charger", BannerSkill.RIDING, 50, "Full Speed", 0, "+20% Mounted Charge Impact in 3D Battle"),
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

        val rulerLoreByFac = mapOf(
            "fac_empire" to Triple(
                NoblePersonality.CALCULATING,
                "Since Emperor Arenicos's murder, I have held the Southern provinces together through law, lineage, and hard silver.",
                "Restore imperial legitimacy and ensure my daughter Ira inherits an unbroken crown."
            ),
            "fac_north_empire" to Triple(
                NoblePersonality.UPSTANDING,
                "As Senator and Archon, I stood against tyranny when Arenicos died; only the Senate's ancient constitution can save Calradia from warchiefs.",
                "Preserve republican Senate law across the northern cities and rally patrician houses."
            ),
            "fac_west_empire" to Triple(
                NoblePersonality.MARTIAL,
                "I marched twenty years with the frontier legions while Senate bureaucrats grew fat in marble villas. Soldiers, not senators, bleed for the Empire.",
                "Crush border invaders and forge a soldier's Empire under iron discipline."
            ),
            "fac_vlandir" to Triple(
                NoblePersonality.CUNNING,
                "My banner knights crushed border rebellions for twenty years, yet every baronial council tests my grip on the realm.",
                "Keep proud barons obedient while expanding into the rich central valleys."
            ),
            "fac_styrgja" to Triple(
                NoblePersonality.CRUEL,
                "I buried rivals beneath northern snow to win the Grand Principality; mercy only invites knives in the dark.",
                "Break Vlandian border castles and keep northern boyars in check."
            ),
            "fac_khuzaar" to Triple(
                NoblePersonality.MARTIAL,
                "From youth I rode across the eastern plains, uniting rival steppe hordes beneath the dragon standard.",
                "Sweep over imperial cities and prove steppe horse-chiefs answer to none."
            ),
            "fac_asarai" to Triple(
                NoblePersonality.UPSTANDING,
                "Before taking the Sultan's seal, I judged caravan disputes and forged treaties between desert tribes by fair weight.",
                "Guard southern trade roads and uphold oaths signed in my court."
            ),
            "fac_battania" to Triple(
                NoblePersonality.MARTIAL,
                "I rose from highland war-chieftain to High King by winning blood-feuds and ambushing invading legions in the mist.",
                "Defend our mountain valleys and win lasting glory for the clans."
            )
        )

        factions.forEachIndexed { facIdx, fac ->
            val fiefs = townsByFac[fac.id].orEmpty()
            val capital = fiefs.firstOrNull()?.id ?: settlements.first().id
            val fiefB = fiefs.getOrNull(1)?.id ?: capital
            val fiefC = fiefs.getOrNull(2)?.id ?: capital

            val rulerFemale = fac.rulerName.contains("Empress") || fac.rulerName.contains("Queen")
            val isRhagaea = fac.id == "fac_empire"
            val rulerId = "nob_${fac.id}_ruler"
            val rulerCruel = if (facIdx % 3 == 1) 1 else if (facIdx % 3 == 2) -1 else 0
            val rulerHonor = if (facIdx % 2 == 0) 1 else 0
            val rLore = rulerLoreByFac[fac.id] ?: Triple(
                NoblePersonality.CALCULATING,
                "I forged my crown through war and council alike across ${fac.name}.",
                "Secure my dynasty's borders."
            )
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
                    isEligibleForMarriage = true,
                    favorWithPlayer = 5,
                    loyaltyToRuler = 100,
                    charisma = 5,
                    prowess = 4,
                    homeSettlementId = capital,
                    partyId = "lord_${fac.id}_1",
                    title = if (rulerFemale) "Empress" else "Sovereign",
                    isWidowed = isRhagaea,
                    deceasedSpouseName = if (isRhagaea) "Emperor Arenicos" else null,
                    currentLocationId = capital,
                    cruelTrait = rulerCruel,
                    honorTrait = rulerHonor,
                    personality = rLore.first,
                    personalStory = rLore.second,
                    ambitionNote = rLore.third,
                    treasuryGold = 4500,
                    lastSeenSettlementId = capital,
                    lastSeenDay = 1,
                    restingSettlementId = capital,
                    restingUntilDay = 2
                )
            )

            // Heir / Daughter or Son eligible for marriage!
            val heirNames = when (fac.id) {
                "fac_empire" -> listOf("Ira" to true, "Orestes" to false, "Nadea" to true, "Porphyrion" to false)
                "fac_north_empire" -> listOf("Sora" to true, "Penton" to false, "Chason" to true, "Tynops" to false)
                "fac_west_empire" -> listOf("Zena" to true, "Comnos" to false, "Dionicos" to true, "Apys" to false)
                else -> when (fac.culture) {
                    CultureId.EMPIRE -> listOf("Ira" to true, "Orestes" to false, "Nadea" to true, "Porphyrion" to false)
                    CultureId.VLANDIR -> listOf("Liena" to true, "Aldenric" to false, "Silvind" to true, "Vartin" to false)
                    CultureId.STYRGJA -> listOf("Svana" to true, "Vyldar" to false, "Siga" to true, "Ragnarok" to false)
                    CultureId.KHUZAAR -> listOf("Abagai" to true, "Mesui" to true, "Hurunag" to false, "Tulag" to false)
                    CultureId.ASARAI -> listOf("Arwa" to true, "Ziyad" to false, "Soraia" to true, "Adram" to false)
                    CultureId.BATTANIA -> listOf("Corein" to true, "Mengus" to false, "Ladogual" to true, "Ergeon" to false)
                }
            }

            // Two Senior Clan Warchiefs (all single adults >= 18 are eligible for marriage equally)
            val l2Personality = if (facIdx % 2 == 0) NoblePersonality.CUNNING else NoblePersonality.UPSTANDING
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
                    isEligibleForMarriage = true,
                    favorWithPlayer = 0,
                    loyaltyToRuler = 72,
                    charisma = 4,
                    prowess = 4,
                    homeSettlementId = fiefB,
                    partyId = "lord_${fac.id}_2",
                    title = "Warchief",
                    isWidowed = true,
                    currentLocationId = null,
                    cruelTrait = if (facIdx % 2 == 0) 1 else -1,
                    honorTrait = if (facIdx % 2 == 0) -1 else 1,
                    personality = l2Personality,
                    personalStory = "I lost my first wife during the frontier wars and raised my house's retainers alone. Our clan remembers who brings victory—and who breaks promises.",
                    ambitionNote = "Protect House ${heirNames[1].first}'s fiefs and secure a worthy match for my kin.",
                    treasuryGold = 2800,
                    lastSeenSettlementId = fiefB,
                    lastSeenDay = 1
                )
            )
            val l3Personality = if (facIdx % 2 == 1) NoblePersonality.CRUEL else NoblePersonality.MARTIAL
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
                    title = "Warchief",
                    currentLocationId = null,
                    cruelTrait = if (facIdx % 2 == 1) 2 else 0,
                    honorTrait = if (facIdx % 2 == 1) -1 else 1,
                    personality = l3Personality,
                    personalStory = "I spent my youth riding vanguard patrols while older chiefs grew fat in keeps. Show me steel and war-spoils, not hollow etiquette.",
                    ambitionNote = "Win greater fiefs and command of the realm's forward host.",
                    treasuryGold = 2200,
                    lastSeenSettlementId = fiefC,
                    lastSeenDay = 1
                )
            )

            // Two Eligible Royal / Noble Scions holding court in their keeps' Great Halls!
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
                    currentLocationId = capital,
                    title = if (heirNames[0].second) "Lady" else "Warchief",
                    cruelTrait = -1,
                    honorTrait = 1,
                    personality = NoblePersonality.UPSTANDING,
                    personalStory = "Raised inside the Great Hall amid envoys and war-maps, I judge suitors by deeds rather than gilded armor. A true banner rises through trial.",
                    ambitionNote = "Uphold the prestige of Clan ${fac.name.split(" ").last()} in court and alliance.",
                    treasuryGold = 1800,
                    lastSeenSettlementId = capital,
                    lastSeenDay = 1,
                    restingSettlementId = capital,
                    restingUntilDay = 9999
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
                    currentLocationId = fiefB,
                    title = if (heirNames[2].second) "Lady" else "Warchief",
                    cruelTrait = 0,
                    honorTrait = 1,
                    personality = NoblePersonality.MARTIAL,
                    personalStory = "I grew up watching our keep's garrison drill at dawn and reading chronicles of heroes who began as nameless riders.",
                    ambitionNote = "Forge a noble match that strengthens House ${heirNames[1].first}.",
                    treasuryGold = 1600,
                    lastSeenSettlementId = fiefB,
                    lastSeenDay = 1,
                    restingSettlementId = fiefB,
                    restingUntilDay = 9999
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
            "Chapter I: Ashes of the Caravan",
            "Raiders shattered your family caravan. Ride beside your elder brother on the practice field or skip straight to the hunt.",
            "Defeat 1 Marauder band or win an Arena round (or press Skip Tutorial in Story Log)."
        ),
        StoryChapterMeta(
            2,
            "Chapter II: Blood of Our Blood",
            "Radagos's slavers drag your sister in chains across the borderlands. Track down their warband and bring her home.",
            "Hunt down and defeat Radagos's Slave-Train near your home town to free your sister."
        ),
        StoryChapterMeta(
            3,
            "Chapter III: A Name Upon a Banner",
            "A wanderer with steel and kin is still nameless in Calradia's courts. Rally followers and proclaim your Clan Banner.",
            "Reach 10+ troops, 500+ Denars, and 50+ Renown, then press Establish Clan."
        ),
        StoryChapterMeta(
            4,
            "Chapter IV: Echoes of Pendraic",
            "Veterans of the Great Battle whisper that fragments of Emperor Neretzes' Dragon Banner lie hidden in Calradian towns.",
            "Investigate Notables or Warchiefs across 3 towns or castles to recover 3 Banner Fragments."
        ),
        StoryChapterMeta(
            5,
            "Chapter V: Reforging the Dragon Banner",
            "With three ancient shards in hand, bind the Dragon Banner of Neretzes and awaken the eyes of rival kings.",
            "Complete the 3 Dragon Banner fragments to reforge the Imperial Standard."
        ),
        StoryChapterMeta(
            6,
            "Chapter VI: Whispers of the Conspiracy",
            "Secret agents rally outlaw warbands to silence your rising house. Crush Conspiracy Warbands across the provinces.",
            "Defeat 2 Conspiracy Warbands or win 4+ field battles against hostile forces."
        ),
        StoryChapterMeta(
            7,
            "Chapter VII: Crown or Oath",
            "The Dragon Banner demands a throne. Claim a fortified Castle or Town as Sovereign Monarch or sworn High Vassal.",
            "Hold at least 1 Castle/Town and raise your Clan to Tier 2+."
        ),
        StoryChapterMeta(
            8,
            "Chapter VIII: Breaking the Coalition",
            "Coalition marshals test your frontier garrisons. Expand your dynasty's renown, allies, and officer corps.",
            "Reach Clan Tier 3+ and command 2+ Commanders or Caravans alongside an owned Fief."
        ),
        StoryChapterMeta(
            9,
            "Chapter IX: Forge of Sovereignty",
            "Realms endure through law as much as steel. Enact royal charters and command a network of strongholds.",
            "Control 4+ fortified Fiefs (or serve a kingdom holding 8+) and enact 2+ Kingdom Policies."
        ),
        StoryChapterMeta(
            10,
            "Chapter X: Twilight of Rivals",
            "Great kingdoms yield before your marshals. Let your Fame echo from Battanian highlands to Aserai sands.",
            "Hold 6+ Fiefs and reach 600+ Hero Fame."
        ),
        StoryChapterMeta(
            11,
            "Chapter XI: Heart of Calradia",
            "Nearly the entire continent bows to your house. Secure your lineage through marriage, heirs, or elevated vassal clans.",
            "Hold 9+ Fiefs and secure a Spouse, Heir, or Vassal Warchief."
        ),
        StoryChapterMeta(
            12,
            "Chapter XII: Eternal Dynasty",
            "Your dynasty is carved in Calradian marble across generations. Rule forever in Endless Chronicle Mode!",
            "Grand Campaign Complete (+300 Fame, +50 Influence & Endless Dynastic Sandbox Unlocked)."
        )
    )
}
