package com.example.data

import com.example.model.*
import kotlin.math.roundToInt
import kotlin.random.Random

object WorldCatalog {

    const val MAP_WIDTH = 3600f
    const val MAP_HEIGHT = 2400f

    val troops: Map<String, TroopType> = listOf(
        // ============================================================
        // SOUTHERN EMPIRE — Commoner & Vigla Noble Trees
        // ============================================================
        TroopType("emp_recruit", "Imperial Recruit", CultureId.EMPIRE, 1, TroopFormation.INFANTRY, 68, 12, 8, 92f, 34f, 2, 20, 30, 80, listOf("emp_infantry", "emp_archer"), false, false, false),
        TroopType("emp_infantry", "Imperial Infantryman", CultureId.EMPIRE, 2, TroopFormation.INFANTRY, 84, 16, 14, 91f, 36f, 4, 45, 55, 140, listOf("emp_trained_inf"), true, false, false),
        TroopType("emp_trained_inf", "Imperial Trained Infantryman", CultureId.EMPIRE, 3, TroopFormation.INFANTRY, 102, 22, 21, 90f, 37f, 6, 80, 90, 210, listOf("emp_menavliaton", "emp_legionary"), true, false, false),
        TroopType("emp_menavliaton", "Imperial Menavliaton", CultureId.EMPIRE, 4, TroopFormation.INFANTRY, 124, 32, 26, 92f, 46f, 9, 125, 130, 280, listOf("emp_elite_menavliaton"), false, false, false),
        TroopType("emp_elite_menavliaton", "Elite Menavliaton", CultureId.EMPIRE, 5, TroopFormation.INFANTRY, 148, 39, 34, 92f, 48f, 13, 210, 0, 9999, emptyList(), false, false, false),
        TroopType("emp_legionary", "Imperial Legionary", CultureId.EMPIRE, 5, TroopFormation.INFANTRY, 152, 34, 38, 88f, 38f, 13, 215, 0, 9999, emptyList(), true, false, false),
        TroopType("emp_archer", "Imperial Archer", CultureId.EMPIRE, 2, TroopFormation.ARCHERS, 74, 20, 12, 90f, 300f, 4, 48, 58, 150, listOf("emp_trained_archer", "emp_crossbowman"), false, false, true),
        TroopType("emp_trained_archer", "Imperial Trained Archer", CultureId.EMPIRE, 3, TroopFormation.ARCHERS, 88, 26, 16, 91f, 330f, 6, 85, 95, 220, listOf("emp_palatine"), false, false, true),
        TroopType("emp_palatine", "Imperial Palatine Guard", CultureId.EMPIRE, 5, TroopFormation.ARCHERS, 114, 36, 24, 92f, 370f, 12, 195, 160, 320, listOf("emp_bucellarii"), false, false, true),
        TroopType("emp_bucellarii", "Imperial Bucellarii", CultureId.EMPIRE, 5, TroopFormation.HORSE_ARCHERS, 128, 35, 26, 170f, 335f, 14, 225, 0, 9999, emptyList(), false, true, true),
        TroopType("emp_crossbowman", "Imperial Crossbowman", CultureId.EMPIRE, 3, TroopFormation.ARCHERS, 90, 29, 18, 86f, 335f, 7, 90, 110, 240, listOf("emp_sergeant_crossbow"), true, false, true),
        TroopType("emp_sergeant_crossbow", "Sergeant Crossbowman", CultureId.EMPIRE, 5, TroopFormation.ARCHERS, 120, 38, 28, 86f, 365f, 13, 200, 0, 9999, emptyList(), true, false, true),
        // Empire Noble Line
        TroopType("emp_vigla_recruit", "Imperial Vigla Recruit", CultureId.EMPIRE, 2, TroopFormation.INFANTRY, 88, 18, 16, 94f, 38f, 5, 75, 85, 160, listOf("emp_equite"), true, false, false),
        TroopType("emp_equite", "Imperial Equite", CultureId.EMPIRE, 3, TroopFormation.CAVALRY, 118, 25, 22, 168f, 42f, 8, 115, 130, 250, listOf("emp_heavy_horseman"), true, true, false),
        TroopType("emp_heavy_horseman", "Imperial Heavy Horseman", CultureId.EMPIRE, 4, TroopFormation.CAVALRY, 144, 32, 30, 166f, 44f, 12, 175, 165, 340, listOf("emp_cataphract"), true, true, false),
        TroopType("emp_cataphract", "Imperial Cataphract", CultureId.EMPIRE, 5, TroopFormation.CAVALRY, 168, 38, 38, 162f, 45f, 15, 250, 200, 420, listOf("emp_elite_cataphract"), true, true, false),
        TroopType("emp_elite_cataphract", "Elite Cataphract", CultureId.EMPIRE, 6, TroopFormation.CAVALRY, 194, 45, 45, 164f, 48f, 19, 340, 0, 9999, emptyList(), true, true, false),

        // ============================================================
        // VLANDIA — Commoner & Squire Noble Trees
        // ============================================================
        TroopType("vla_levy", "Vlandian Recruit", CultureId.VLANDIR, 1, TroopFormation.INFANTRY, 68, 13, 7, 94f, 34f, 2, 20, 30, 80, listOf("vla_footman", "vla_levy_crossbow"), false, false, false),
        TroopType("vla_footman", "Vlandian Footman", CultureId.VLANDIR, 2, TroopFormation.INFANTRY, 86, 18, 14, 92f, 38f, 4, 48, 60, 150, listOf("vla_infantry", "vla_spearman"), true, false, false),
        TroopType("vla_infantry", "Vlandian Infantry", CultureId.VLANDIR, 3, TroopFormation.INFANTRY, 104, 23, 20, 91f, 38f, 6, 82, 95, 220, listOf("vla_swordsman", "vla_voulgier"), true, false, false),
        TroopType("vla_swordsman", "Vlandian Swordsman", CultureId.VLANDIR, 4, TroopFormation.INFANTRY, 120, 27, 25, 91f, 38f, 8, 118, 130, 290, listOf("vla_sergeant"), true, false, false),
        TroopType("vla_sergeant", "Vlandian Sergeant", CultureId.VLANDIR, 5, TroopFormation.INFANTRY, 148, 33, 34, 90f, 38f, 12, 195, 0, 9999, emptyList(), true, false, false),
        TroopType("vla_spearman", "Vlandian Spearman", CultureId.VLANDIR, 3, TroopFormation.INFANTRY, 106, 24, 21, 90f, 46f, 6, 84, 110, 240, listOf("vla_pikeman"), true, false, false),
        TroopType("vla_pikeman", "Vlandian Pikeman", CultureId.VLANDIR, 5, TroopFormation.INFANTRY, 138, 35, 30, 89f, 52f, 12, 190, 0, 9999, emptyList(), false, false, false),
        TroopType("vla_voulgier", "Vlandian Voulgier", CultureId.VLANDIR, 5, TroopFormation.INFANTRY, 136, 41, 26, 94f, 48f, 13, 205, 0, 9999, emptyList(), false, false, false),
        TroopType("vla_levy_crossbow", "Vlandian Levy Crossbowman", CultureId.VLANDIR, 2, TroopFormation.ARCHERS, 74, 21, 11, 88f, 305f, 4, 48, 65, 160, listOf("vla_hardened_crossbow"), false, false, true),
        TroopType("vla_hardened_crossbow", "Hardened Crossbowman", CultureId.VLANDIR, 4, TroopFormation.ARCHERS, 96, 29, 18, 86f, 340f, 8, 110, 125, 270, listOf("vla_crossbow"), true, false, true),
        TroopType("vla_crossbow", "Vlandian Sharpshooter", CultureId.VLANDIR, 5, TroopFormation.ARCHERS, 114, 39, 24, 86f, 375f, 13, 200, 0, 9999, emptyList(), true, false, true),
        // Vlandia Noble Line
        TroopType("vla_squire", "Vlandian Squire", CultureId.VLANDIR, 2, TroopFormation.CAVALRY, 98, 22, 18, 166f, 42f, 6, 85, 95, 175, listOf("vla_gallant"), true, true, false),
        TroopType("vla_gallant", "Vlandian Gallant", CultureId.VLANDIR, 3, TroopFormation.CAVALRY, 124, 28, 23, 174f, 44f, 9, 130, 145, 260, listOf("vla_knight"), true, true, false),
        TroopType("vla_knight", "Vlandian Knight", CultureId.VLANDIR, 4, TroopFormation.CAVALRY, 148, 35, 30, 176f, 45f, 12, 185, 170, 340, listOf("vla_champion"), true, true, false),
        TroopType("vla_champion", "Vlandian Champion", CultureId.VLANDIR, 5, TroopFormation.CAVALRY, 168, 41, 35, 178f, 46f, 15, 255, 210, 420, listOf("vla_banner_knight"), true, true, false),
        TroopType("vla_banner_knight", "Vlandian Banner Knight", CultureId.VLANDIR, 6, TroopFormation.CAVALRY, 196, 48, 42, 180f, 48f, 19, 345, 0, 9999, emptyList(), true, true, false),

        // ============================================================
        // STURGIA — Commoner & Varyag Noble Trees
        // ============================================================
        TroopType("sty_woodsman", "Sturgian Recruit", CultureId.STYRGJA, 1, TroopFormation.INFANTRY, 72, 14, 7, 96f, 34f, 2, 22, 32, 80, listOf("sty_warrior", "sty_skirmisher"), false, false, false),
        TroopType("sty_warrior", "Sturgian Warrior", CultureId.STYRGJA, 2, TroopFormation.INFANTRY, 92, 19, 15, 93f, 36f, 4, 50, 65, 155, listOf("sty_soldier", "sty_brigand"), true, false, false),
        TroopType("sty_soldier", "Sturgian Soldier", CultureId.STYRGJA, 3, TroopFormation.INFANTRY, 112, 24, 22, 92f, 38f, 6, 86, 100, 225, listOf("sty_spearman", "sty_axeman"), true, false, false),
        TroopType("sty_spearman", "Sturgian Spearman", CultureId.STYRGJA, 4, TroopFormation.INFANTRY, 134, 29, 29, 90f, 44f, 9, 135, 140, 300, listOf("sty_heavy_spearman"), true, false, false),
        TroopType("sty_heavy_spearman", "Heavy Spearman", CultureId.STYRGJA, 5, TroopFormation.INFANTRY, 156, 35, 36, 90f, 46f, 13, 215, 0, 9999, emptyList(), true, false, false),
        TroopType("sty_axeman", "Sturgian Axeman", CultureId.STYRGJA, 4, TroopFormation.INFANTRY, 132, 33, 28, 92f, 38f, 10, 140, 145, 305, listOf("sty_huscarl"), true, false, false),
        TroopType("sty_huscarl", "Sturgian Heavy Axeman", CultureId.STYRGJA, 5, TroopFormation.INFANTRY, 162, 39, 37, 91f, 39f, 14, 225, 0, 9999, emptyList(), true, false, false),
        TroopType("sty_brigand", "Sturgian Brigand", CultureId.STYRGJA, 3, TroopFormation.INFANTRY, 102, 28, 14, 104f, 38f, 7, 90, 115, 240, listOf("sty_berserker"), false, false, false),
        TroopType("sty_berserker", "Heroic Line Breaker", CultureId.STYRGJA, 5, TroopFormation.INFANTRY, 140, 46, 22, 112f, 42f, 14, 215, 0, 9999, emptyList(), false, false, false),
        TroopType("sty_skirmisher", "Sturgian Woodsman", CultureId.STYRGJA, 2, TroopFormation.ARCHERS, 78, 22, 10, 96f, 285f, 4, 46, 65, 160, listOf("sty_hunter_archer"), false, false, true),
        TroopType("sty_hunter_archer", "Sturgian Veteran Bowman", CultureId.STYRGJA, 4, TroopFormation.ARCHERS, 100, 31, 16, 96f, 330f, 8, 120, 0, 9999, emptyList(), false, false, true),
        // Sturgia Noble Line
        TroopType("sty_varyag_youth", "Sturgian Varyag", CultureId.STYRGJA, 2, TroopFormation.INFANTRY, 96, 21, 18, 94f, 38f, 5, 80, 95, 180, listOf("sty_varyag_vet"), true, false, false),
        TroopType("sty_varyag_vet", "Varyag Veteran", CultureId.STYRGJA, 3, TroopFormation.INFANTRY, 122, 27, 24, 94f, 40f, 8, 125, 140, 265, listOf("sty_druzhinnik"), true, false, false),
        TroopType("sty_druzhinnik", "Sturgian Druzhinnik", CultureId.STYRGJA, 5, TroopFormation.CAVALRY, 154, 36, 32, 168f, 44f, 14, 220, 195, 390, listOf("sty_raider_cav"), true, true, false),
        TroopType("sty_raider_cav", "Druzhinnik Champion", CultureId.STYRGJA, 6, TroopFormation.CAVALRY, 186, 44, 40, 172f, 46f, 18, 325, 0, 9999, emptyList(), true, true, false),

        // ============================================================
        // KHUZAIT KHANATE — Commoner & Noble's Son Trees
        // ============================================================
        TroopType("khu_nomad", "Khuzait Nomad", CultureId.KHUZAAR, 1, TroopFormation.INFANTRY, 66, 12, 6, 100f, 34f, 2, 20, 35, 80, listOf("khu_tribesman", "khu_hunter"), false, false, false),
        TroopType("khu_tribesman", "Khuzait Footman", CultureId.KHUZAAR, 2, TroopFormation.INFANTRY, 82, 17, 13, 96f, 36f, 4, 46, 62, 155, listOf("khu_spearman", "khu_horseman"), true, false, false),
        TroopType("khu_spearman", "Khuzait Spearman", CultureId.KHUZAAR, 3, TroopFormation.INFANTRY, 104, 24, 21, 93f, 44f, 6, 86, 120, 250, listOf("khu_darkhan"), true, false, false),
        TroopType("khu_darkhan", "Khuzait Darkhan", CultureId.KHUZAAR, 5, TroopFormation.INFANTRY, 148, 34, 33, 92f, 42f, 13, 200, 0, 9999, emptyList(), true, false, false),
        TroopType("khu_horseman", "Khuzait Lancer", CultureId.KHUZAAR, 4, TroopFormation.CAVALRY, 126, 30, 22, 180f, 44f, 9, 130, 145, 275, listOf("khu_heavy_lancer"), true, true, false),
        TroopType("khu_heavy_lancer", "Khuzait Heavy Lancer", CultureId.KHUZAAR, 5, TroopFormation.CAVALRY, 156, 38, 32, 178f, 46f, 14, 220, 0, 9999, emptyList(), true, true, false),
        TroopType("khu_hunter", "Khuzait Hunter", CultureId.KHUZAAR, 2, TroopFormation.ARCHERS, 76, 21, 10, 98f, 300f, 4, 48, 70, 165, listOf("khu_raider_ha"), false, false, true),
        TroopType("khu_raider_ha", "Khuzait Horse Archer", CultureId.KHUZAAR, 3, TroopFormation.HORSE_ARCHERS, 102, 26, 14, 178f, 305f, 7, 98, 125, 255, listOf("khu_heavy_ha"), false, true, true),
        TroopType("khu_heavy_ha", "Heavy Horse Archer", CultureId.KHUZAAR, 5, TroopFormation.HORSE_ARCHERS, 134, 34, 22, 180f, 340f, 13, 205, 0, 9999, emptyList(), false, true, true),
        // Khuzait Noble Line
        TroopType("khu_noble_son", "Khuzait Noble's Son", CultureId.KHUZAAR, 2, TroopFormation.HORSE_ARCHERS, 96, 22, 14, 176f, 290f, 6, 85, 95, 175, listOf("khu_qangli"), false, true, true),
        TroopType("khu_qangli", "Khuzait Qangli", CultureId.KHUZAAR, 3, TroopFormation.HORSE_ARCHERS, 112, 27, 18, 180f, 315f, 9, 135, 140, 260, listOf("khu_torguud"), false, true, true),
        TroopType("khu_torguud", "Khuzait Torguud", CultureId.KHUZAAR, 4, TroopFormation.HORSE_ARCHERS, 128, 32, 22, 182f, 330f, 12, 185, 165, 330, listOf("khu_kheshig"), false, true, true),
        TroopType("khu_kheshig", "Khuzait Kheshig", CultureId.KHUZAAR, 5, TroopFormation.HORSE_ARCHERS, 144, 37, 26, 184f, 345f, 15, 245, 200, 410, listOf("khu_khan_guard"), false, true, true),
        TroopType("khu_khan_guard", "Khuzait Khan's Guard", CultureId.KHUZAAR, 6, TroopFormation.HORSE_ARCHERS, 168, 44, 32, 188f, 365f, 19, 340, 0, 9999, emptyList(), false, true, true),

        // ============================================================
        // ASERAI SULTANATE — Commoner & Aserai Youth Noble Trees
        // ============================================================
        TroopType("asa_tribesman", "Aserai Recruit", CultureId.ASARAI, 1, TroopFormation.INFANTRY, 68, 13, 6, 98f, 34f, 2, 20, 32, 80, listOf("asa_footman", "asa_mamluke_soldier"), false, false, false),
        TroopType("asa_footman", "Aserai Tribesman", CultureId.ASARAI, 2, TroopFormation.INFANTRY, 84, 17, 13, 97f, 36f, 4, 48, 60, 155, listOf("asa_infantry", "asa_skirmisher"), true, false, false),
        TroopType("asa_infantry", "Aserai Infantry", CultureId.ASARAI, 3, TroopFormation.INFANTRY, 108, 24, 21, 96f, 38f, 6, 86, 110, 235, listOf("asa_vet_infantry", "asa_palace_guard"), true, false, false),
        TroopType("asa_vet_infantry", "Aserai Veteran Infantry", CultureId.ASARAI, 5, TroopFormation.INFANTRY, 146, 34, 32, 95f, 39f, 13, 205, 0, 9999, emptyList(), true, false, false),
        TroopType("asa_palace_guard", "Mamluke Palace Guard", CultureId.ASARAI, 5, TroopFormation.INFANTRY, 142, 42, 28, 98f, 44f, 14, 220, 0, 9999, emptyList(), false, false, false),
        TroopType("asa_skirmisher", "Aserai Skirmisher", CultureId.ASARAI, 3, TroopFormation.ARCHERS, 84, 24, 12, 98f, 310f, 6, 80, 105, 225, listOf("asa_archer"), false, false, true),
        TroopType("asa_archer", "Aserai Master Archer", CultureId.ASARAI, 5, TroopFormation.ARCHERS, 112, 36, 18, 98f, 365f, 12, 195, 0, 9999, emptyList(), false, false, true),
        TroopType("asa_mamluke_soldier", "Mamluke Soldier", CultureId.ASARAI, 2, TroopFormation.INFANTRY, 86, 19, 15, 95f, 36f, 4, 52, 70, 165, listOf("asa_mamluke_regular"), true, false, false),
        TroopType("asa_mamluke_regular", "Mamluke Regular", CultureId.ASARAI, 3, TroopFormation.CAVALRY, 118, 26, 20, 170f, 42f, 8, 115, 130, 255, listOf("asa_mamluke"), true, true, false),
        TroopType("asa_mamluke", "Mamluke Heavy Cavalry", CultureId.ASARAI, 5, TroopFormation.CAVALRY, 160, 40, 32, 176f, 44f, 15, 240, 0, 9999, emptyList(), true, true, false),
        // Aserai Noble Line
        TroopType("asa_youth", "Aserai Youth", CultureId.ASARAI, 2, TroopFormation.CAVALRY, 96, 21, 15, 170f, 42f, 6, 82, 95, 175, listOf("asa_tribal_horse"), true, true, false),
        TroopType("asa_tribal_horse", "Aserai Tribal Horseman", CultureId.ASARAI, 3, TroopFormation.CAVALRY, 120, 27, 21, 174f, 44f, 9, 128, 140, 260, listOf("asa_faris"), true, true, false),
        TroopType("asa_faris", "Aserai Faris", CultureId.ASARAI, 4, TroopFormation.CAVALRY, 144, 34, 28, 178f, 45f, 12, 180, 165, 335, listOf("asa_vet_faris"), true, true, false),
        TroopType("asa_vet_faris", "Aserai Veteran Faris", CultureId.ASARAI, 5, TroopFormation.CAVALRY, 166, 40, 34, 180f, 46f, 15, 250, 200, 415, listOf("asa_vanguard_faris"), true, true, false),
        TroopType("asa_vanguard_faris", "Vanguard Faris", CultureId.ASARAI, 6, TroopFormation.CAVALRY, 192, 46, 40, 182f, 48f, 19, 340, 0, 9999, emptyList(), true, true, false),

        // ============================================================
        // BATTANIAN HIGHLANDS — Commoner & Highborn Noble Trees
        // ============================================================
        TroopType("bat_volunteer", "Battanian Volunteer", CultureId.BATTANIA, 1, TroopFormation.INFANTRY, 70, 13, 6, 102f, 34f, 2, 22, 34, 80, listOf("bat_clanwarrior", "bat_scout"), false, false, false),
        TroopType("bat_clanwarrior", "Battanian Clanwarrior", CultureId.BATTANIA, 2, TroopFormation.INFANTRY, 88, 18, 13, 100f, 36f, 4, 48, 62, 155, listOf("bat_trained_warrior", "bat_woodrunner"), true, false, false),
        TroopType("bat_trained_warrior", "Battanian Trained Warrior", CultureId.BATTANIA, 3, TroopFormation.INFANTRY, 108, 24, 19, 98f, 38f, 6, 86, 105, 225, listOf("bat_falx", "bat_oathsworn"), true, false, false),
        TroopType("bat_falx", "Battanian Falxman", CultureId.BATTANIA, 4, TroopFormation.INFANTRY, 122, 36, 18, 108f, 44f, 9, 125, 145, 290, listOf("bat_vet_falx"), false, false, false),
        TroopType("bat_vet_falx", "Veteran Falxman", CultureId.BATTANIA, 5, TroopFormation.INFANTRY, 144, 45, 24, 108f, 46f, 14, 215, 0, 9999, emptyList(), false, false, false),
        TroopType("bat_oathsworn", "Battanian Oathsworn", CultureId.BATTANIA, 5, TroopFormation.INFANTRY, 152, 34, 34, 96f, 38f, 13, 210, 0, 9999, emptyList(), true, false, false),
        TroopType("bat_woodrunner", "Battanian Woodrunner", CultureId.BATTANIA, 3, TroopFormation.INFANTRY, 96, 25, 16, 106f, 40f, 6, 84, 115, 245, listOf("bat_wildling"), true, false, false),
        TroopType("bat_wildling", "Battanian Wildling", CultureId.BATTANIA, 5, TroopFormation.INFANTRY, 136, 36, 27, 106f, 42f, 13, 200, 0, 9999, emptyList(), true, false, false),
        TroopType("bat_scout", "Battanian Scout", CultureId.BATTANIA, 2, TroopFormation.ARCHERS, 82, 24, 10, 102f, 320f, 4, 54, 85, 190, listOf("bat_horseman"), false, false, true),
        TroopType("bat_horseman", "Battanian Horseman", CultureId.BATTANIA, 4, TroopFormation.CAVALRY, 126, 29, 22, 174f, 44f, 10, 145, 0, 9999, emptyList(), true, true, false),
        // Battania Noble Line
        TroopType("bat_highborn_youth", "Highborn Youth", CultureId.BATTANIA, 2, TroopFormation.ARCHERS, 88, 25, 12, 102f, 335f, 5, 80, 95, 175, listOf("bat_highborn_warrior"), false, false, true),
        TroopType("bat_highborn_warrior", "Highborn Warrior", CultureId.BATTANIA, 3, TroopFormation.ARCHERS, 102, 31, 16, 102f, 360f, 8, 125, 135, 255, listOf("bat_hero"), false, false, true),
        TroopType("bat_hero", "Battanian Hero", CultureId.BATTANIA, 4, TroopFormation.ARCHERS, 118, 37, 21, 103f, 385f, 12, 180, 165, 335, listOf("bat_fiann"), false, false, true),
        TroopType("bat_fiann", "Battanian Fiann", CultureId.BATTANIA, 5, TroopFormation.ARCHERS, 134, 43, 25, 104f, 400f, 15, 250, 200, 415, listOf("bat_fiann_champion"), false, false, true),
        TroopType("bat_fiann_champion", "Fiann Champion", CultureId.BATTANIA, 6, TroopFormation.ARCHERS, 154, 52, 30, 106f, 420f, 19, 345, 0, 9999, emptyList(), false, false, true),

        // MERCENARIES & BANDITS
        TroopType("merc_sellsword", "Hired Sellsword", null, 3, TroopFormation.INFANTRY, 105, 25, 20, 94f, 36f, 9, 120, 110, 220, listOf("merc_watchman"), true, false, false),
        TroopType("merc_watchman", "Company Guard", null, 4, TroopFormation.CAVALRY, 135, 31, 26, 165f, 42f, 13, 195, 0, 9999, emptyList(), true, true, false),
        TroopType("bandit_looter", "Mountain Looter", null, 1, TroopFormation.INFANTRY, 56, 10, 4, 92f, 32f, 1, 15, 30, 90, listOf("bandit_raider"), false, false, false),
        TroopType("bandit_raider", "Sea & Forest Raider", null, 2, TroopFormation.ARCHERS, 76, 20, 10, 96f, 275f, 3, 40, 0, 9999, emptyList(), false, false, true)
    ).associateBy { it.id }

    fun starterRecruitFor(culture: CultureId): String = when (culture) {
        CultureId.EMPIRE -> "emp_recruit"
        CultureId.VLANDIR -> "vla_levy"
        CultureId.STYRGJA -> "sty_woodsman"
        CultureId.KHUZAAR -> "khu_nomad"
        CultureId.ASARAI -> "asa_tribesman"
        CultureId.BATTANIA -> "bat_volunteer"
    }

    fun nobleRecruitFor(culture: CultureId): String = when (culture) {
        CultureId.EMPIRE -> "emp_vigla_recruit"
        CultureId.VLANDIR -> "vla_squire"
        CultureId.STYRGJA -> "sty_varyag_youth"
        CultureId.KHUZAAR -> "khu_noble_son"
        CultureId.ASARAI -> "asa_youth"
        CultureId.BATTANIA -> "bat_highborn_youth"
    }

    val equipmentCatalog: Map<String, EquipmentItem> = listOf(
        // Weapons
        EquipmentItem("wp_iron_spatha", "Iron Spatha", EquipmentSlot.WEAPON, 18, 0, 0f, false, 44f, 220, 1, "Reliable legionary sidearm.", WeaponKind.ONE_HANDED),
        EquipmentItem("wp_vlandir_arming", "Fine Arming Sword", EquipmentSlot.WEAPON, 26, 0, 4f, false, 48f, 680, 2, "Balanced knightly blade.", WeaponKind.ONE_HANDED),
        EquipmentItem("wp_dane_greataxe", "Northern Dane Axe", EquipmentSlot.WEAPON, 38, 0, -4f, false, 56f, 1350, 3, "Heavy cleaving axe that shatters shields.", WeaponKind.TWO_HANDED),
        EquipmentItem("wp_imperial_lance", "Cataphract Lance & Blade", EquipmentSlot.WEAPON, 44, 0, 6f, false, 62f, 2400, 4, "Masterwork noble lance built for devastating mounted charges.", WeaponKind.POLEARM),
        EquipmentItem("wp_highland_bow", "Highland Yew Warbow", EquipmentSlot.WEAPON, 34, 0, 6f, true, 360f, 1600, 3, "Long-range warbow with armor-piercing bodkins.", WeaponKind.BOW),
        // Armor
        EquipmentItem("ar_padded_gambeson", "Padded Gambeson", EquipmentSlot.ARMOR, 0, 10, 0f, false, 0f, 180, 1, "Quilted cloth tunic."),
        EquipmentItem("ar_riveted_mail", "Riveted Mail Hauberk", EquipmentSlot.ARMOR, 0, 22, -2f, false, 0f, 750, 2, "Interlocking steel rings against slashes."),
        EquipmentItem("ar_lamellar", "Imperial Lamellar Coat", EquipmentSlot.ARMOR, 0, 32, -3f, false, 0f, 1650, 3, "Gilded bronze & iron scales."),
        EquipmentItem("ar_noble_plate", "Warchief's Brigandine & Plate", EquipmentSlot.ARMOR, 0, 44, -2f, false, 0f, 3400, 4, "Master-forged tournament & war plate."),
        // Shields
        EquipmentItem("sh_oak_kite", "Oak Kite Shield", EquipmentSlot.SHIELD, 0, 6, 0f, false, 0f, 160, 1, "Sturdy wooden shield."),
        EquipmentItem("sh_steel_pavise", "Steel-Rimmed Heater", EquipmentSlot.SHIELD, 0, 12, 2f, false, 0f, 640, 2, "Blocks heavy arrows and lance thrusts."),
        // Mounts
        EquipmentItem("mt_sumpter", "Sumpter Horse", EquipmentSlot.MOUNT, 0, 2, 42f, false, 0f, 380, 1, "Modest travel mount."),
        EquipmentItem("mt_steppe_courser", "Steppe Courser", EquipmentSlot.MOUNT, 4, 4, 68f, false, 0f, 920, 2, "Swift horse prized by outriders."),
        EquipmentItem("mt_royal_destrier", "Armored War Destrier", EquipmentSlot.MOUNT, 10, 10, 74f, false, 0f, 2200, 3, "Barded charger built for devastating charges.")
    ).associateBy { it.id }

    val companions: List<CompanionHero> = listOf(
        CompanionHero("cmp_aldric", "Aldric", "the Surgeon", CultureId.EMPIRE, "Former legionary medic. Cuts troop fatalities & bolsters Infantry.", 4, 26, 22, 125, 0, 4, 0, 1, 650, 12, "emp_epicrotea", TroopFormation.INFANTRY),
        CompanionHero("cmp_lucia", "Lucia", "of Lycaron", CultureId.EMPIRE, "Imperial tactician & siege captain who sharpens Palatine crossbows.", 5, 30, 22, 125, 1, 1, 1, 3, 760, 15, "emp_lycaron", TroopFormation.ARCHERS),
        CompanionHero("cmp_kara", "Kara", "Sharp-Eye", CultureId.BATTANIA, "Highland Fiann tracker who spots ambushes & rallies bowmen.", 5, 32, 18, 120, 1, 0, 0, 3, 780, 14, "bat_marunath", TroopFormation.ARCHERS),
        CompanionHero("cmp_finn", "Finn", "Oak-Cleaver", CultureId.BATTANIA, "Fearless falxman war-chief leading Highland shieldbreakers.", 5, 36, 24, 138, 2, 0, 0, 2, 820, 15, "bat_car_banseth", TroopFormation.INFANTRY),
        CompanionHero("cmp_boran", "Boran", "Ironhand", CultureId.STYRGJA, "Shieldwall veteran who inspires raw recruits and holds the line.", 5, 34, 26, 140, 3, 0, 0, 1, 820, 15, "sty_balgard", TroopFormation.INFANTRY),
        CompanionHero("cmp_astrid", "Astrid", "Shieldmaiden", CultureId.STYRGJA, "Northern raider captain skilled in flanking huscarl charges.", 5, 35, 25, 135, 2, 1, 0, 2, 840, 16, "sty_omor", TroopFormation.CAVALRY),
        CompanionHero("cmp_zaid", "Zaid", "the Quartermaster", CultureId.ASARAI, "Merchant prince turned warband steward & caravan commander.", 4, 24, 18, 115, 1, 1, 4, 0, 700, 12, "asa_quyazz", TroopFormation.ARCHERS),
        CompanionHero("cmp_tariq", "Tariq", "Sand-Lancer", CultureId.ASARAI, "Mamluke cavalry master of the Nahasa Oasis.", 6, 36, 28, 142, 2, 0, 1, 2, 920, 17, "asa_sanala", TroopFormation.CAVALRY),
        CompanionHero("cmp_temur", "Temur", "Wind-Rider", CultureId.KHUZAAR, "Horse archer champion of the eastern steppe.", 5, 32, 22, 125, 1, 0, 1, 2, 850, 16, "khu_makeb", TroopFormation.HORSE_ARCHERS),
        CompanionHero("cmp_noyan", "Batu", "the Hawk", CultureId.KHUZAAR, "Ruthless steppe outrider commander for flanking maneuvers.", 6, 35, 24, 132, 2, 0, 0, 3, 900, 17, "khu_baltakhand", TroopFormation.HORSE_ARCHERS),
        CompanionHero("cmp_gavin", "Gavin", "of Pravend", CultureId.VLANDIR, "Disinherited tournament knight leading heavy lance charges.", 6, 38, 28, 148, 2, 0, 0, 2, 950, 18, "vla_pravend", TroopFormation.CAVALRY),
        CompanionHero("cmp_roland", "Roland", "Iron-Bolt", CultureId.VLANDIR, "Veteran Vlandian arbalest sergeant & garrison captain.", 4, 28, 22, 120, 1, 1, 0, 2, 680, 13, "vla_ostican", TroopFormation.ARCHERS)
    )

    fun findEquipment(state: CampaignState, id: String?): EquipmentItem? {
        if (id == null) return null
        return equipmentCatalog[id] ?: state.forgedWeapons.firstOrNull { it.id == id }
    }

    fun allCommanders(state: CampaignState): List<CompanionHero> =
        companions + state.customRecruitedCommanders

    fun findCommander(state: CampaignState, id: String): CompanionHero? =
        companions.firstOrNull { it.id == id } ?: state.customRecruitedCommanders.firstOrNull { it.id == id }

    val initialFactions: List<Faction> = listOf(
        Faction("fac_empire", "Southern Empire", CultureId.EMPIRE, CultureId.EMPIRE.colorHex, "Empress Rhagaea", BannerSigil.CROWN, 28000, listOf("fac_khuzaar", "fac_battania")),
        Faction("fac_vlandir", "Kingdom of Vlandia", CultureId.VLANDIR, CultureId.VLANDIR.colorHex, "King Derthert", BannerSigil.LION, 26000, listOf("fac_styrgja")),
        Faction("fac_styrgja", "Principality of Sturgia", CultureId.STYRGJA, CultureId.STYRGJA.colorHex, "Grand Prince Raganvad", BannerSigil.AXE, 21000, listOf("fac_vlandir")),
        Faction("fac_khuzaar", "Khuzait Khanate", CultureId.KHUZAAR, CultureId.KHUZAAR.colorHex, "Monchug Khan", BannerSigil.DRAGON, 24000, listOf("fac_empire")),
        Faction("fac_asarai", "Aserai Sultanate", CultureId.ASARAI, CultureId.ASARAI.colorHex, "Sultan Unqid", BannerSigil.CRESCENT, 30000, emptyList()),
        Faction("fac_battania", "High Kingdom of Battania", CultureId.BATTANIA, CultureId.BATTANIA.colorHex, "High King Caladog", BannerSigil.STAG, 19500, listOf("fac_empire"))
    )

    fun createInitialCampaign(
        saveId: String,
        campaignName: String,
        heroName: String,
        culture: CultureId,
        background: HeroBackground,
        sigil: BannerSigil,
        bannerColorHex: Long,
        stageIds: List<String> = emptyList(),
        startingAge: Int = 22,
        isFemale: Boolean = false
    ): CampaignState {
        val settlements = buildInitialSettlements()
        val startSettlement = settlements.first { it.culture == culture && it.type == SettlementType.TOWN }

        var lead = 1
        var tac = 1
        var stew = 1
        var trd = 1
        var med = 1
        var prow = 1
        var cha = 2
        var weaponId = "wp_iron_spatha"
        var armorId = "ar_padded_gambeson"
        var shieldId: String? = "sh_oak_kite"
        var mountId: String? = null
        val ownedGear = mutableListOf("wp_iron_spatha", "ar_padded_gambeson", "sh_oak_kite")

        when (background) {
            HeroBackground.NOBLE_SQUIRE -> {
                lead += 2; prow += 1; cha += 1
                armorId = "ar_riveted_mail"; ownedGear.add("ar_riveted_mail")
                mountId = "mt_sumpter"; ownedGear.add("mt_sumpter")
            }
            HeroBackground.MERCHANT_CARAVANER -> {
                trd += 2; stew += 1; cha += 2
                mountId = "mt_sumpter"; ownedGear.add("mt_sumpter")
            }
            HeroBackground.STEPPE_OUTRIDER -> {
                tac += 2; prow += 1
                mountId = "mt_steppe_courser"; ownedGear.add("mt_steppe_courser")
            }
            HeroBackground.SIEGE_ENGINEER -> {
                med += 2; tac += 1
                weaponId = "wp_vlandir_arming"; ownedGear.add("wp_vlandir_arming")
            }
        }

        // Bannerlord 6 Attributes (base 2) & 18 Skills
        val attrMap = BannerAttribute.entries.associate { it.name to 2 }.toMutableMap()
        val focusMap = BannerSkill.entries.associate { it.name to 0 }.toMutableMap()
        val skillMap = BannerSkill.entries.associate { it.name to 10 }.toMutableMap()

        focusMap[BannerSkill.ONE_HANDED.name] = 1
        focusMap[BannerSkill.RIDING.name] = 1
        skillMap[BannerSkill.ONE_HANDED.name] = 22
        skillMap[BannerSkill.RIDING.name] = 18

        var stageGoldBonus = 0
        var stageFameBonus = 0
        val chosenStages = BannerlordRpgCatalog.creationStages.filter { it.id in stageIds }
        chosenStages.forEach { st ->
            st.attrBonuses.forEach { (attr, add) ->
                attrMap[attr.name] = ((attrMap[attr.name] ?: 2) + add).coerceAtMost(10)
            }
            st.focusBonuses.forEach { (sk, add) ->
                focusMap[sk.name] = ((focusMap[sk.name] ?: 0) + add).coerceAtMost(5)
                skillMap[sk.name] = (skillMap[sk.name] ?: 10) + add * 12
            }
            stageGoldBonus += st.startingGoldBonus
            stageFameBonus += st.startingFameBonus
        }

        // Sync derived summary stats with Bannerlord attributes/skills
        lead = maxOf(lead, (skillMap[BannerSkill.LEADERSHIP.name] ?: 10) / 10)
        tac = maxOf(tac, (skillMap[BannerSkill.TACTICS.name] ?: 10) / 10)
        stew = maxOf(stew, (skillMap[BannerSkill.STEWARD.name] ?: 10) / 10)
        trd = maxOf(trd, (skillMap[BannerSkill.TRADE.name] ?: 10) / 10)
        med = maxOf(med, (skillMap[BannerSkill.MEDICINE.name] ?: 10) / 10)
        prow = maxOf(prow, ((attrMap[BannerAttribute.VIGOR.name] ?: 2) + (skillMap[BannerSkill.ONE_HANDED.name] ?: 10) / 15))
        cha = maxOf(cha, (attrMap[BannerAttribute.SOCIAL.name] ?: 2))

        val starterTroop = starterRecruitFor(culture)
        val initialTroops = listOf(
            PartyTroopStack(starterTroop, healthyCount = 12),
            PartyTroopStack("merc_sellsword", healthyCount = 4)
        )

        val hero = HeroStats(
            name = heroName.ifBlank { "Alden" },
            culture = culture,
            background = background,
            sigil = sigil,
            bannerColorHex = bannerColorHex,
            age = startingAge.coerceIn(18, 40),
            isFemale = isFemale,
            attributes = attrMap,
            focusPoints = focusMap,
            skillLevels = skillMap,
            attributePoints = 1,
            focusPointsAvailable = 2,
            leadership = lead,
            tactics = tac,
            steward = stew,
            trade = trd,
            medicine = med,
            prowess = prow,
            charisma = cha,
            fame = 15 + stageFameBonus,
            weaponId = weaponId,
            armorId = armorId,
            shieldId = shieldId,
            mountId = mountId
        )

        val initialGoods = mutableMapOf(
            TradeGoodId.GRAIN.name to 10,
            TradeGoodId.MEAT.name to 4
        )
        if (background == HeroBackground.MERCHANT_CARAVANER) {
            initialGoods[TradeGoodId.SILK.name] = 4
            initialGoods[TradeGoodId.IRON_ORE.name] = 6
        }

        val parties = buildInitialWorldParties(settlements)
        val nobles = BannerlordRpgCatalog.buildInitialNobles(initialFactions, settlements)
        val relationMap = initialFactions.associate { fac ->
            fac.id to if (fac.culture == culture) 14 else 0
        }

        val initialTreaties = listOf(
            DiplomaticTreaty("fac_empire", "fac_khuzaar", DiplomaticStance.WAR, warScoreAtoB = -5, signedDay = 1),
            DiplomaticTreaty("fac_empire", "fac_battania", DiplomaticStance.WAR, warScoreAtoB = 8, signedDay = 1),
            DiplomaticTreaty("fac_vlandir", "fac_styrgja", DiplomaticStance.WAR, warScoreAtoB = 0, signedDay = 1),
            DiplomaticTreaty("fac_empire", "fac_asarai", DiplomaticStance.TRADE_PACT, signedDay = 1),
            DiplomaticTreaty("fac_vlandir", "fac_battania", DiplomaticStance.NON_AGGRESSION, signedDay = 1)
        )

        val (spawnX, spawnY) = CalradiaNavGraph.clampToNearestLand(startSettlement.x + 28f, startSettlement.y + 28f)

        return CampaignState(
            saveId = saveId,
            campaignName = campaignName,
            day = 1,
            hourOfDay = 8f,
            isPaused = true,
            timeSpeed = 1,
            playerX = spawnX,
            playerY = spawnY,
            targetX = spawnX,
            targetY = spawnY,
            playerGold = background.startingGold + stageGoldBonus,
            playerMorale = 68,
            playerTroops = initialTroops,
            inventoryGoods = initialGoods,
            ownedEquipmentIds = ownedGear.distinct(),
            hero = hero,
            clan = ClanState(
                clanName = "Clan ${hero.name}",
                tier = 0,
                renown = 15,
                influence = 15,
                relationWithFactions = relationMap,
                clanRoles = mapOf(
                    ClanRole.QUARTERMASTER.name to "HERO",
                    ClanRole.SCOUT.name to "HERO",
                    ClanRole.SURGEON.name to "HERO",
                    ClanRole.ENGINEER.name to "HERO"
                )
            ),
            nobles = nobles,
            factions = initialFactions,
            treaties = initialTreaties,
            settlements = settlements,
            worldParties = parties,
            smithing = SmithingState(
                staminaByChar = mapOf("HERO" to 100),
                unlockedPartIds = SmithingAndWorkshopCatalog.starterUnlockedPartIds
            ),
            chronicle = listOf(
                CampaignLogEntry(1, "${hero.name} raised a banner outside ${startSettlement.name} in Calradia.", LogCategory.CLAN),
                CampaignLogEntry(1, "Rumors of Emperor Neretzes' shattered Dragon Banner stir across the realm.", LogCategory.POLITICS)
            )
        )
    }

    private fun buildInitialSettlements(): List<Settlement> {
        return CalradiaMapData.buildSettlements(
            companions = companions,
            buildGarrison = ::buildCultureGarrrison,
            buildMarket = ::buildInitialMarket,
            starterRecruitFor = ::starterRecruitFor
        )
    }

    fun buildCultureGarrrison(culture: CultureId, targetCount: Int): List<PartyTroopStack> {
        val t1 = starterRecruitFor(culture)
        val t2 = when (culture) {
            CultureId.EMPIRE -> "emp_infantry"
            CultureId.VLANDIR -> "vla_footman"
            CultureId.STYRGJA -> "sty_warrior"
            CultureId.KHUZAAR -> "khu_hunter"
            CultureId.ASARAI -> "asa_footman"
            CultureId.BATTANIA -> "bat_scout"
        }
        val elite = when (culture) {
            CultureId.EMPIRE -> "emp_legionary"
            CultureId.VLANDIR -> "vla_sergeant"
            CultureId.STYRGJA -> "sty_huscarl"
            CultureId.KHUZAAR -> "khu_heavy_lancer"
            CultureId.ASARAI -> "asa_archer"
            CultureId.BATTANIA -> "bat_fiann"
        }
        val c1 = (targetCount * 0.45f).roundToInt()
        val c2 = (targetCount * 0.35f).roundToInt()
        val c3 = (targetCount - c1 - c2).coerceAtLeast(4)
        return listOf(
            PartyTroopStack(t1, c1),
            PartyTroopStack(t2, c2),
            PartyTroopStack(elite, c3)
        )
    }

    private fun buildInitialMarket(culture: CultureId, localGood: TradeGoodId): Map<String, MarketEntry> {
        return TradeGoodId.entries.associate { good ->
            var stock = 12 + Random.nextInt(14)
            if (good == localGood) stock += 22
            if (culture == CultureId.ASARAI && (good == TradeGoodId.SPICES || good == TradeGoodId.SALT)) stock += 12
            if (culture == CultureId.KHUZAAR && good == TradeGoodId.SILK) stock += 12
            if (culture == CultureId.STYRGJA && good == TradeGoodId.FUR) stock += 14
            if (culture == CultureId.BATTANIA && good == TradeGoodId.HARDWOOD) stock += 14
            if (culture == CultureId.VLANDIR && good == TradeGoodId.WINE) stock += 12
            if (culture == CultureId.EMPIRE && good == TradeGoodId.VELVET) stock += 8

            val ratio = 18f / stock.coerceAtLeast(4)
            val price = (good.basePrice * ratio.coerceIn(0.60f, 1.75f)).roundToInt().coerceAtLeast(8)
            good.name to MarketEntry(good, stock, price)
        }
    }

    private fun buildInitialWorldParties(settlements: List<Settlement>): List<WorldParty> {
        val list = mutableListOf<WorldParty>()
        val towns = settlements.filter { it.type == SettlementType.TOWN }

        // 3 Noble Lords per Faction across Calradia
        initialFactions.forEach { faction ->
            val factionTowns = towns.filter { it.factionId == faction.id }
            val homeA = factionTowns.firstOrNull() ?: settlements.first()
            val homeB = factionTowns.lastOrNull() ?: homeA
            val homeC = factionTowns.getOrNull(factionTowns.size / 2) ?: homeA
            val (ax, ay) = CalradiaNavGraph.clampToNearestLand(homeA.x + 28f, homeA.y - 20f)
            val (bx, by) = CalradiaNavGraph.clampToNearestLand(homeB.x - 28f, homeB.y + 22f)
            val (cx, cy) = CalradiaNavGraph.clampToNearestLand(homeC.x + 22f, homeC.y + 28f)
            list.add(
                WorldParty(
                    id = "lord_${faction.id}_1",
                    name = "${faction.rulerName}'s Host",
                    type = WorldPartyType.LORD,
                    factionId = faction.id,
                    x = ax,
                    y = ay,
                    targetX = homeB.x,
                    targetY = homeB.y,
                    troops = buildCultureGarrrison(faction.culture, 68),
                    gold = 4500,
                    speed = if (faction.culture == CultureId.KHUZAAR) 104f else 88f,
                    routeWaypoints = CalradiaNavGraph.findLandRoute(ax, ay, homeB.x, homeB.y),
                    homeCulture = faction.culture
                )
            )
            list.add(
                WorldParty(
                    id = "lord_${faction.id}_2",
                    name = "Vanguard of ${faction.name.split(" ").first()}",
                    type = WorldPartyType.LORD,
                    factionId = faction.id,
                    x = bx,
                    y = by,
                    targetX = homeA.x,
                    targetY = homeA.y,
                    troops = buildCultureGarrrison(faction.culture, 48),
                    gold = 2800,
                    speed = 92f,
                    routeWaypoints = CalradiaNavGraph.findLandRoute(bx, by, homeA.x, homeA.y),
                    homeCulture = faction.culture
                )
            )
            list.add(
                WorldParty(
                    id = "lord_${faction.id}_3",
                    name = "March Warden of ${homeC.name}",
                    type = WorldPartyType.LORD,
                    factionId = faction.id,
                    x = cx,
                    y = cy,
                    targetX = homeB.x,
                    targetY = homeB.y,
                    troops = buildCultureGarrrison(faction.culture, 40),
                    gold = 2200,
                    speed = 94f,
                    routeWaypoints = CalradiaNavGraph.findLandRoute(cx, cy, homeB.x, homeB.y),
                    homeCulture = faction.culture
                )
            )
        }

        // 12 Trade Caravans across major Calradian hubs (routed over land roads & bridges!)
        val step = (towns.size / 12).coerceAtLeast(1)
        towns.filterIndexed { i, _ -> i % step == 0 }.take(12).forEachIndexed { idx, town ->
            val dest = towns[(idx * 4 + 7) % towns.size]
            val (sx, sy) = CalradiaNavGraph.clampToNearestLand(town.x + 16f, town.y + 16f)
            list.add(
                WorldParty(
                    id = "caravan_$idx",
                    name = "${town.name} Caravan",
                    type = WorldPartyType.CARAVAN,
                    factionId = town.factionId,
                    x = sx,
                    y = sy,
                    targetX = dest.x,
                    targetY = dest.y,
                    targetSettlementId = dest.id,
                    troops = listOf(
                        PartyTroopStack("merc_sellsword", 12),
                        PartyTroopStack("merc_watchman", 6)
                    ),
                    gold = 1800,
                    speed = 84f,
                    aiState = PartyAiState.TRADE,
                    routeWaypoints = CalradiaNavGraph.findLandRoute(sx, sy, dest.x, dest.y),
                    homeCulture = town.culture
                )
            )
        }

        // 14 Bandit / Raider Parties spread across Calradia dry land wilds
        val banditSpots = listOf(
            620f to 550f, 890f to 680f, 1180f to 360f, 1460f to 660f,
            1650f to 1010f, 1980f to 750f, 2240f to 850f, 2490f to 650f,
            2850f to 550f, 2940f to 960f, 1250f to 1880f, 1780f to 1960f,
            2360f to 1840f, 700f to 1250f
        )
        banditSpots.forEachIndexed { idx, (rawBx, rawBy) ->
            val (bx, by) = CalradiaNavGraph.clampToNearestLand(rawBx, rawBy)
            val (tx, ty) = CalradiaNavGraph.clampToNearestLand(bx + 85f, by - 55f)
            val looterCount = 7 + (idx % 5) * 2
            val raiderCount = 2 + (idx % 4)
            val banditName = when {
                by < 440f -> "Sea Raiders"
                by > 1650f -> "Desert Bandits"
                bx > 2550f -> "Steppe Marauders"
                bx in 900f..1350f -> "Forest Bandits"
                else -> "Mountain Looters"
            }
            list.add(
                WorldParty(
                    id = "bandit_$idx",
                    name = banditName,
                    type = WorldPartyType.BANDIT,
                    factionId = null,
                    x = bx,
                    y = by,
                    targetX = tx,
                    targetY = ty,
                    troops = listOf(
                        PartyTroopStack("bandit_looter", looterCount),
                        PartyTroopStack("bandit_raider", raiderCount)
                    ),
                    gold = 160 + idx * 45,
                    speed = 80f,
                    aiState = PartyAiState.RAID
                )
            )
        }

        return list
    }
}
