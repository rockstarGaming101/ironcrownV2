package com.example.data

import com.example.model.*
import kotlin.math.roundToInt
import kotlin.random.Random

object WorldCatalog {

    const val MAP_WIDTH = 3600f
    const val MAP_HEIGHT = 2400f

    val troops: Map<String, TroopType> = listOf(
        // ============================================================
        // CALRADIAN EMPIRE — Commoner & Vigla Noble Trees
        // ============================================================
        TroopType("emp_recruit", "Imperial Recruit", CultureId.EMPIRE, 1, TroopFormation.INFANTRY, 68, 12, 8, 92f, 34f, 2, 20, 30, 80, listOf("emp_infantry", "emp_archer"), false, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("emp_infantry", "Imperial Infantryman", CultureId.EMPIRE, 2, TroopFormation.INFANTRY, 84, 16, 15, 91f, 36f, 4, 45, 55, 140, listOf("emp_trained_inf"), true, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("emp_trained_inf", "Imperial Trained Infantryman", CultureId.EMPIRE, 3, TroopFormation.INFANTRY, 104, 22, 22, 90f, 38f, 6, 80, 90, 210, listOf("emp_vet_infantry", "emp_menavliaton"), true, false, false, WeaponKind.ONE_HANDED, false, true, false),
        TroopType("emp_vet_infantry", "Imperial Veteran Infantryman", CultureId.EMPIRE, 4, TroopFormation.INFANTRY, 126, 28, 30, 89f, 38f, 9, 130, 140, 290, listOf("emp_legionary"), true, false, false, WeaponKind.ONE_HANDED, false, true, false),
        TroopType("emp_menavliaton", "Imperial Menavliaton", CultureId.EMPIRE, 4, TroopFormation.INFANTRY, 124, 33, 26, 92f, 52f, 9, 125, 135, 285, listOf("emp_elite_menavliaton"), false, false, false, WeaponKind.POLEARM, true, false, false),
        TroopType("emp_elite_menavliaton", "Elite Menavliaton", CultureId.EMPIRE, 5, TroopFormation.INFANTRY, 148, 40, 34, 92f, 56f, 13, 210, 0, 9999, emptyList(), false, false, false, WeaponKind.POLEARM, true, false, false),
        TroopType("emp_legionary", "Imperial Legionary", CultureId.EMPIRE, 5, TroopFormation.INFANTRY, 156, 34, 40, 88f, 39f, 13, 215, 0, 9999, emptyList(), true, false, false, WeaponKind.ONE_HANDED, true, true, false),
        TroopType("emp_archer", "Imperial Archer", CultureId.EMPIRE, 2, TroopFormation.ARCHERS, 74, 20, 12, 90f, 300f, 4, 48, 58, 150, listOf("emp_trained_archer", "emp_crossbowman"), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("emp_trained_archer", "Imperial Trained Archer", CultureId.EMPIRE, 3, TroopFormation.ARCHERS, 88, 25, 16, 91f, 330f, 6, 85, 95, 220, listOf("emp_vet_archer"), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("emp_vet_archer", "Imperial Veteran Archer", CultureId.EMPIRE, 4, TroopFormation.ARCHERS, 102, 30, 20, 91f, 350f, 9, 135, 135, 290, listOf("emp_palatine", "emp_bucellarii"), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("emp_palatine", "Imperial Palatine Guard", CultureId.EMPIRE, 5, TroopFormation.ARCHERS, 118, 36, 26, 92f, 375f, 12, 195, 160, 320, listOf("emp_bucellarii"), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("emp_bucellarii", "Imperial Bucellarii", CultureId.EMPIRE, 5, TroopFormation.HORSE_ARCHERS, 130, 35, 27, 170f, 340f, 14, 225, 0, 9999, emptyList(), false, true, true, WeaponKind.BOW, false, false, false),
        TroopType("emp_crossbowman", "Imperial Crossbowman", CultureId.EMPIRE, 3, TroopFormation.ARCHERS, 90, 29, 18, 86f, 335f, 7, 90, 110, 240, listOf("emp_vet_crossbow"), true, false, true, WeaponKind.BOW, false, false, true),
        TroopType("emp_vet_crossbow", "Imperial Veteran Crossbowman", CultureId.EMPIRE, 4, TroopFormation.ARCHERS, 105, 34, 23, 86f, 350f, 10, 140, 145, 305, listOf("emp_sergeant_crossbow"), true, false, true, WeaponKind.BOW, false, false, true),
        TroopType("emp_sergeant_crossbow", "Sergeant Crossbowman", CultureId.EMPIRE, 5, TroopFormation.ARCHERS, 124, 39, 29, 86f, 365f, 13, 205, 0, 9999, emptyList(), true, false, true, WeaponKind.BOW, false, false, true),
        // Empire Noble Line
        TroopType("emp_vigla_recruit", "Imperial Vigla Recruit", CultureId.EMPIRE, 2, TroopFormation.INFANTRY, 88, 18, 17, 94f, 38f, 5, 75, 85, 160, listOf("emp_equite"), true, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("emp_equite", "Imperial Equite", CultureId.EMPIRE, 3, TroopFormation.CAVALRY, 118, 25, 22, 168f, 44f, 8, 115, 130, 250, listOf("emp_heavy_horseman"), true, true, false, WeaponKind.POLEARM, false, false, false),
        TroopType("emp_heavy_horseman", "Imperial Heavy Horseman", CultureId.EMPIRE, 4, TroopFormation.CAVALRY, 144, 32, 31, 166f, 46f, 12, 175, 165, 340, listOf("emp_cataphract"), true, true, false, WeaponKind.POLEARM, false, false, false),
        TroopType("emp_cataphract", "Imperial Cataphract", CultureId.EMPIRE, 5, TroopFormation.CAVALRY, 170, 38, 39, 162f, 48f, 15, 250, 200, 420, listOf("emp_elite_cataphract"), true, true, false, WeaponKind.POLEARM, false, false, false),
        TroopType("emp_elite_cataphract", "Elite Cataphract", CultureId.EMPIRE, 6, TroopFormation.CAVALRY, 198, 45, 46, 164f, 50f, 19, 345, 0, 9999, emptyList(), true, true, false, WeaponKind.POLEARM, false, false, false),

        // ============================================================
        // VLANDIA — Commoner & Squire Noble Trees
        // ============================================================
        TroopType("vla_levy", "Vlandian Recruit", CultureId.VLANDIR, 1, TroopFormation.INFANTRY, 68, 13, 7, 94f, 34f, 2, 20, 30, 80, listOf("vla_footman", "vla_levy_crossbow"), false, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("vla_footman", "Vlandian Footman", CultureId.VLANDIR, 2, TroopFormation.INFANTRY, 86, 18, 14, 92f, 42f, 4, 48, 60, 150, listOf("vla_infantry", "vla_spearman"), true, false, false, WeaponKind.POLEARM, true, false, false),
        TroopType("vla_infantry", "Vlandian Infantry", CultureId.VLANDIR, 3, TroopFormation.INFANTRY, 104, 23, 20, 91f, 42f, 6, 82, 95, 220, listOf("vla_swordsman", "vla_billman"), true, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("vla_swordsman", "Vlandian Swordsman", CultureId.VLANDIR, 4, TroopFormation.INFANTRY, 122, 28, 26, 91f, 39f, 8, 118, 130, 290, listOf("vla_sergeant"), true, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("vla_sergeant", "Vlandian Sergeant", CultureId.VLANDIR, 5, TroopFormation.INFANTRY, 150, 34, 35, 90f, 40f, 12, 195, 0, 9999, emptyList(), true, false, false, WeaponKind.ONE_HANDED, true, false, false),
        TroopType("vla_spearman", "Vlandian Spearman", CultureId.VLANDIR, 3, TroopFormation.INFANTRY, 106, 25, 21, 90f, 50f, 6, 84, 110, 240, listOf("vla_pikeman", "vla_billman"), true, false, false, WeaponKind.POLEARM, true, false, false),
        TroopType("vla_billman", "Vlandian Billman", CultureId.VLANDIR, 4, TroopFormation.INFANTRY, 120, 34, 22, 92f, 52f, 9, 130, 140, 295, listOf("vla_voulgier", "vla_pikeman"), false, false, false, WeaponKind.POLEARM, true, false, false),
        TroopType("vla_pikeman", "Vlandian Pikeman", CultureId.VLANDIR, 5, TroopFormation.INFANTRY, 140, 37, 30, 89f, 58f, 12, 195, 0, 9999, emptyList(), false, false, false, WeaponKind.POLEARM, true, false, false),
        TroopType("vla_voulgier", "Vlandian Voulgier", CultureId.VLANDIR, 5, TroopFormation.INFANTRY, 136, 43, 26, 94f, 50f, 13, 210, 0, 9999, emptyList(), false, false, false, WeaponKind.TWO_HANDED, true, false, false),
        TroopType("vla_levy_crossbow", "Vlandian Levy Crossbowman", CultureId.VLANDIR, 2, TroopFormation.ARCHERS, 74, 22, 11, 88f, 305f, 4, 48, 65, 160, listOf("vla_crossbowman"), false, false, true, WeaponKind.BOW, false, false, true),
        TroopType("vla_crossbowman", "Vlandian Crossbowman", CultureId.VLANDIR, 3, TroopFormation.ARCHERS, 86, 26, 15, 87f, 325f, 6, 82, 95, 225, listOf("vla_hardened_crossbow"), true, false, true, WeaponKind.BOW, false, false, true),
        TroopType("vla_hardened_crossbow", "Hardened Crossbowman", CultureId.VLANDIR, 4, TroopFormation.ARCHERS, 98, 31, 19, 86f, 345f, 8, 118, 130, 275, listOf("vla_crossbow"), true, false, true, WeaponKind.BOW, false, false, true),
        TroopType("vla_crossbow", "Vlandian Sharpshooter", CultureId.VLANDIR, 5, TroopFormation.ARCHERS, 118, 41, 25, 86f, 385f, 13, 205, 0, 9999, emptyList(), true, false, true, WeaponKind.BOW, false, false, true),
        // Vlandia Noble Line
        TroopType("vla_squire", "Vlandian Squire", CultureId.VLANDIR, 2, TroopFormation.CAVALRY, 98, 22, 18, 168f, 42f, 6, 85, 95, 175, listOf("vla_gallant"), true, true, false, WeaponKind.POLEARM, false, false, false),
        TroopType("vla_gallant", "Vlandian Gallant", CultureId.VLANDIR, 3, TroopFormation.CAVALRY, 124, 28, 23, 174f, 45f, 9, 130, 145, 260, listOf("vla_light_cav", "vla_knight"), true, true, false, WeaponKind.POLEARM, false, false, false),
        TroopType("vla_light_cav", "Vlandian Vanguard", CultureId.VLANDIR, 4, TroopFormation.CAVALRY, 138, 33, 25, 182f, 46f, 11, 165, 160, 320, listOf("vla_champion"), true, true, false, WeaponKind.POLEARM, false, false, false),
        TroopType("vla_knight", "Vlandian Knight", CultureId.VLANDIR, 4, TroopFormation.CAVALRY, 148, 35, 30, 176f, 46f, 12, 185, 170, 340, listOf("vla_champion"), true, true, false, WeaponKind.POLEARM, false, false, false),
        TroopType("vla_champion", "Vlandian Champion", CultureId.VLANDIR, 5, TroopFormation.CAVALRY, 168, 41, 35, 178f, 48f, 15, 255, 210, 420, listOf("vla_banner_knight"), true, true, false, WeaponKind.POLEARM, false, false, false),
        TroopType("vla_banner_knight", "Vlandian Banner Knight", CultureId.VLANDIR, 6, TroopFormation.CAVALRY, 196, 49, 43, 182f, 50f, 19, 345, 0, 9999, emptyList(), true, true, false, WeaponKind.POLEARM, false, false, false),

        // ============================================================
        // STURGIA — Commoner & Varyag Noble Trees
        // ============================================================
        TroopType("sty_woodsman", "Sturgian Recruit", CultureId.STYRGJA, 1, TroopFormation.INFANTRY, 72, 14, 7, 96f, 34f, 2, 22, 32, 80, listOf("sty_warrior", "sty_skirmisher"), false, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("sty_warrior", "Sturgian Warrior", CultureId.STYRGJA, 2, TroopFormation.INFANTRY, 92, 19, 15, 93f, 36f, 4, 50, 65, 155, listOf("sty_soldier", "sty_brigand"), true, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("sty_soldier", "Sturgian Soldier", CultureId.STYRGJA, 3, TroopFormation.INFANTRY, 114, 24, 22, 92f, 38f, 6, 86, 100, 225, listOf("sty_spearman", "sty_axeman"), true, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("sty_spearman", "Sturgian Spearman", CultureId.STYRGJA, 4, TroopFormation.INFANTRY, 136, 30, 29, 90f, 48f, 9, 135, 140, 300, listOf("sty_heavy_spearman"), true, false, false, WeaponKind.POLEARM, true, false, false),
        TroopType("sty_heavy_spearman", "Heavy Spearman", CultureId.STYRGJA, 5, TroopFormation.INFANTRY, 158, 36, 37, 90f, 50f, 13, 215, 0, 9999, emptyList(), true, false, false, WeaponKind.POLEARM, true, false, false),
        TroopType("sty_axeman", "Sturgian Axeman", CultureId.STYRGJA, 4, TroopFormation.INFANTRY, 134, 33, 28, 92f, 38f, 10, 140, 145, 305, listOf("sty_huscarl"), true, false, false, WeaponKind.ONE_HANDED, false, true, false),
        TroopType("sty_huscarl", "Sturgian Heavy Axeman", CultureId.STYRGJA, 5, TroopFormation.INFANTRY, 164, 39, 38, 91f, 39f, 14, 225, 0, 9999, emptyList(), true, false, false, WeaponKind.ONE_HANDED, false, true, false),
        TroopType("sty_brigand", "Sturgian Brigand", CultureId.STYRGJA, 3, TroopFormation.INFANTRY, 104, 28, 15, 104f, 38f, 7, 90, 115, 240, listOf("sty_ulfhednar", "sty_berserker"), false, false, false, WeaponKind.TWO_HANDED, false, true, false),
        TroopType("sty_ulfhednar", "Sturgian Ulfhednar", CultureId.STYRGJA, 4, TroopFormation.INFANTRY, 122, 38, 18, 108f, 41f, 10, 145, 150, 310, listOf("sty_berserker"), false, false, false, WeaponKind.TWO_HANDED, false, false, false),
        TroopType("sty_berserker", "Heroic Line Breaker", CultureId.STYRGJA, 5, TroopFormation.INFANTRY, 144, 47, 23, 112f, 44f, 14, 220, 0, 9999, emptyList(), false, false, false, WeaponKind.TWO_HANDED, false, true, false),
        TroopType("sty_skirmisher", "Sturgian Woodsman", CultureId.STYRGJA, 2, TroopFormation.ARCHERS, 78, 22, 10, 96f, 285f, 4, 46, 65, 160, listOf("sty_archer"), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("sty_archer", "Sturgian Archer", CultureId.STYRGJA, 3, TroopFormation.ARCHERS, 88, 26, 13, 96f, 310f, 6, 82, 100, 230, listOf("sty_hunter_archer"), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("sty_hunter_archer", "Sturgian Veteran Bowman", CultureId.STYRGJA, 4, TroopFormation.ARCHERS, 104, 31, 17, 96f, 335f, 8, 125, 0, 9999, emptyList(), false, false, true, WeaponKind.BOW, false, false, false),
        // Sturgia Noble Line
        TroopType("sty_varyag_youth", "Sturgian Varyag", CultureId.STYRGJA, 2, TroopFormation.INFANTRY, 96, 21, 18, 94f, 38f, 5, 80, 95, 180, listOf("sty_varyag_vet"), true, false, false, WeaponKind.ONE_HANDED, false, true, false),
        TroopType("sty_varyag_vet", "Varyag Veteran", CultureId.STYRGJA, 3, TroopFormation.INFANTRY, 124, 27, 24, 94f, 40f, 8, 125, 140, 265, listOf("sty_druzhinnik"), true, false, false, WeaponKind.ONE_HANDED, true, true, false),
        TroopType("sty_druzhinnik", "Sturgian Druzhinnik", CultureId.STYRGJA, 5, TroopFormation.CAVALRY, 156, 36, 33, 168f, 45f, 14, 220, 195, 390, listOf("sty_raider_cav"), true, true, false, WeaponKind.POLEARM, false, false, false),
        TroopType("sty_raider_cav", "Druzhinnik Champion", CultureId.STYRGJA, 6, TroopFormation.CAVALRY, 188, 44, 41, 172f, 48f, 18, 325, 0, 9999, emptyList(), true, true, false, WeaponKind.POLEARM, false, false, false),

        // ============================================================
        // KHUZAIT KHANATE — Commoner & Noble's Son Trees
        // ============================================================
        TroopType("khu_nomad", "Khuzait Nomad", CultureId.KHUZAAR, 1, TroopFormation.INFANTRY, 66, 12, 6, 100f, 34f, 2, 20, 35, 80, listOf("khu_tribal_warrior", "khu_hunter"), false, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("khu_tribal_warrior", "Khuzait Tribal Warrior", CultureId.KHUZAAR, 2, TroopFormation.INFANTRY, 80, 16, 11, 98f, 36f, 3, 40, 58, 145, listOf("khu_tribesman", "khu_raider"), true, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("khu_tribesman", "Khuzait Footman", CultureId.KHUZAAR, 2, TroopFormation.INFANTRY, 84, 17, 13, 96f, 38f, 4, 46, 62, 155, listOf("khu_spearman", "khu_raider"), true, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("khu_spearman", "Khuzait Spearman", CultureId.KHUZAAR, 3, TroopFormation.INFANTRY, 106, 25, 22, 93f, 48f, 6, 86, 120, 250, listOf("khu_darkhan"), true, false, false, WeaponKind.POLEARM, true, false, false),
        TroopType("khu_darkhan", "Khuzait Darkhan", CultureId.KHUZAAR, 5, TroopFormation.INFANTRY, 150, 34, 34, 92f, 46f, 13, 200, 0, 9999, emptyList(), true, false, false, WeaponKind.POLEARM, true, false, false),
        TroopType("khu_raider", "Khuzait Raider", CultureId.KHUZAAR, 3, TroopFormation.CAVALRY, 106, 24, 16, 182f, 43f, 7, 92, 115, 230, listOf("khu_horseman"), true, true, false, WeaponKind.POLEARM, false, false, false),
        TroopType("khu_horseman", "Khuzait Lancer", CultureId.KHUZAAR, 4, TroopFormation.CAVALRY, 128, 31, 23, 180f, 46f, 9, 135, 145, 275, listOf("khu_heavy_lancer"), true, true, false, WeaponKind.POLEARM, false, false, false),
        TroopType("khu_heavy_lancer", "Khuzait Heavy Lancer", CultureId.KHUZAAR, 5, TroopFormation.CAVALRY, 158, 38, 32, 178f, 48f, 14, 225, 0, 9999, emptyList(), true, true, false, WeaponKind.POLEARM, false, false, false),
        TroopType("khu_hunter", "Khuzait Hunter", CultureId.KHUZAAR, 2, TroopFormation.ARCHERS, 76, 21, 10, 98f, 300f, 4, 48, 70, 165, listOf("khu_raider_ha", "khu_marksman"), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("khu_marksman", "Khuzait Marksman", CultureId.KHUZAAR, 4, TroopFormation.ARCHERS, 96, 30, 16, 98f, 340f, 8, 120, 0, 9999, emptyList(), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("khu_raider_ha", "Khuzait Horse Archer", CultureId.KHUZAAR, 3, TroopFormation.HORSE_ARCHERS, 104, 26, 14, 180f, 310f, 7, 98, 125, 255, listOf("khu_heavy_ha"), false, true, true, WeaponKind.BOW, false, false, false),
        TroopType("khu_heavy_ha", "Heavy Horse Archer", CultureId.KHUZAAR, 5, TroopFormation.HORSE_ARCHERS, 136, 34, 22, 182f, 345f, 13, 205, 0, 9999, emptyList(), false, true, true, WeaponKind.BOW, false, false, false),
        // Khuzait Noble Line
        TroopType("khu_noble_son", "Khuzait Noble's Son", CultureId.KHUZAAR, 2, TroopFormation.HORSE_ARCHERS, 96, 22, 14, 178f, 295f, 6, 85, 95, 175, listOf("khu_qangli"), false, true, true, WeaponKind.BOW, false, false, false),
        TroopType("khu_qangli", "Khuzait Qangli", CultureId.KHUZAAR, 3, TroopFormation.HORSE_ARCHERS, 112, 27, 18, 180f, 315f, 9, 135, 140, 260, listOf("khu_torguud"), false, true, true, WeaponKind.BOW, false, false, false),
        TroopType("khu_torguud", "Khuzait Torguud", CultureId.KHUZAAR, 4, TroopFormation.HORSE_ARCHERS, 128, 32, 22, 182f, 330f, 12, 185, 165, 330, listOf("khu_kheshig"), false, true, true, WeaponKind.BOW, false, false, false),
        TroopType("khu_kheshig", "Khuzait Kheshig", CultureId.KHUZAAR, 5, TroopFormation.HORSE_ARCHERS, 146, 37, 26, 184f, 345f, 15, 245, 200, 410, listOf("khu_khan_guard"), false, true, true, WeaponKind.BOW, false, false, false),
        TroopType("khu_khan_guard", "Khuzait Khan's Guard", CultureId.KHUZAAR, 6, TroopFormation.HORSE_ARCHERS, 170, 45, 32, 188f, 365f, 19, 345, 0, 9999, emptyList(), false, true, true, WeaponKind.BOW, true, false, false),

        // ============================================================
        // ASERAI SULTANATE — Commoner & Aserai Youth Noble Trees
        // ============================================================
        TroopType("asa_tribesman", "Aserai Recruit", CultureId.ASARAI, 1, TroopFormation.INFANTRY, 68, 13, 6, 98f, 34f, 2, 20, 32, 80, listOf("asa_footman", "asa_mamluke_soldier"), false, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("asa_footman", "Aserai Tribesman", CultureId.ASARAI, 2, TroopFormation.INFANTRY, 84, 17, 13, 97f, 36f, 4, 48, 60, 155, listOf("asa_infantry", "asa_skirmisher"), true, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("asa_infantry", "Aserai Infantry", CultureId.ASARAI, 3, TroopFormation.INFANTRY, 108, 24, 21, 96f, 42f, 6, 86, 110, 235, listOf("asa_vet_infantry"), true, false, false, WeaponKind.ONE_HANDED, true, true, false),
        TroopType("asa_vet_infantry", "Aserai Veteran Infantry", CultureId.ASARAI, 5, TroopFormation.INFANTRY, 148, 34, 33, 95f, 42f, 13, 205, 0, 9999, emptyList(), true, false, false, WeaponKind.ONE_HANDED, true, true, false),
        TroopType("asa_skirmisher", "Aserai Skirmisher", CultureId.ASARAI, 3, TroopFormation.INFANTRY, 96, 25, 16, 102f, 40f, 6, 80, 105, 225, listOf("asa_veteran_skirmisher", "asa_archer_t3"), true, false, false, WeaponKind.ONE_HANDED, false, true, false),
        TroopType("asa_veteran_skirmisher", "Aserai Veteran Skirmisher", CultureId.ASARAI, 4, TroopFormation.INFANTRY, 116, 30, 22, 102f, 40f, 9, 130, 140, 290, listOf("asa_vet_infantry", "asa_archer"), true, false, false, WeaponKind.ONE_HANDED, false, true, false),
        TroopType("asa_archer_t3", "Aserai Archer", CultureId.ASARAI, 3, TroopFormation.ARCHERS, 84, 24, 12, 98f, 315f, 6, 82, 100, 220, listOf("asa_archer_t4"), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("asa_archer_t4", "Aserai Veteran Archer", CultureId.ASARAI, 4, TroopFormation.ARCHERS, 98, 30, 15, 98f, 345f, 9, 135, 140, 295, listOf("asa_archer"), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("asa_archer", "Aserai Master Archer", CultureId.ASARAI, 5, TroopFormation.ARCHERS, 114, 37, 19, 98f, 375f, 12, 200, 0, 9999, emptyList(), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("asa_mamluke_soldier", "Mamluke Soldier", CultureId.ASARAI, 2, TroopFormation.INFANTRY, 86, 19, 15, 95f, 36f, 4, 52, 70, 165, listOf("asa_mamluke_axeman", "asa_mamluke_regular"), true, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("asa_mamluke_axeman", "Mamluke Axeman", CultureId.ASARAI, 3, TroopFormation.INFANTRY, 108, 28, 19, 96f, 40f, 7, 92, 115, 240, listOf("asa_mamluke_guard"), false, false, false, WeaponKind.TWO_HANDED, false, false, false),
        TroopType("asa_mamluke_guard", "Mamluke Guard", CultureId.ASARAI, 4, TroopFormation.INFANTRY, 126, 35, 24, 97f, 43f, 10, 145, 150, 310, listOf("asa_palace_guard"), false, false, false, WeaponKind.TWO_HANDED, false, false, false),
        TroopType("asa_palace_guard", "Mamluke Palace Guard", CultureId.ASARAI, 5, TroopFormation.INFANTRY, 144, 44, 28, 98f, 46f, 14, 220, 0, 9999, emptyList(), false, false, false, WeaponKind.TWO_HANDED, false, false, false),
        TroopType("asa_mamluke_regular", "Mamluke Regular", CultureId.ASARAI, 3, TroopFormation.CAVALRY, 118, 26, 20, 172f, 44f, 8, 115, 130, 255, listOf("asa_mamluke"), true, true, false, WeaponKind.POLEARM, false, false, false),
        TroopType("asa_mamluke", "Mamluke Heavy Cavalry", CultureId.ASARAI, 5, TroopFormation.CAVALRY, 162, 40, 32, 176f, 46f, 15, 240, 0, 9999, emptyList(), true, true, false, WeaponKind.POLEARM, false, false, false),
        // Aserai Noble Line
        TroopType("asa_youth", "Aserai Youth", CultureId.ASARAI, 2, TroopFormation.CAVALRY, 96, 21, 15, 170f, 42f, 6, 82, 95, 175, listOf("asa_tribal_horse"), true, true, false, WeaponKind.POLEARM, false, true, false),
        TroopType("asa_tribal_horse", "Aserai Tribal Horseman", CultureId.ASARAI, 3, TroopFormation.CAVALRY, 120, 27, 21, 174f, 44f, 9, 128, 140, 260, listOf("asa_faris"), true, true, false, WeaponKind.POLEARM, false, true, false),
        TroopType("asa_faris", "Aserai Faris", CultureId.ASARAI, 4, TroopFormation.CAVALRY, 144, 34, 28, 178f, 45f, 12, 180, 165, 335, listOf("asa_vet_faris"), true, true, false, WeaponKind.POLEARM, false, true, false),
        TroopType("asa_vet_faris", "Aserai Veteran Faris", CultureId.ASARAI, 5, TroopFormation.CAVALRY, 166, 40, 34, 180f, 46f, 15, 250, 200, 415, listOf("asa_vanguard_faris"), true, true, false, WeaponKind.POLEARM, false, true, false),
        TroopType("asa_vanguard_faris", "Vanguard Faris", CultureId.ASARAI, 6, TroopFormation.CAVALRY, 194, 47, 40, 184f, 48f, 19, 340, 0, 9999, emptyList(), true, true, false, WeaponKind.POLEARM, false, true, false),

        // ============================================================
        // BATTANIAN HIGHLANDS — Commoner & Highborn Noble Trees
        // ============================================================
        TroopType("bat_volunteer", "Battanian Volunteer", CultureId.BATTANIA, 1, TroopFormation.INFANTRY, 70, 13, 6, 102f, 34f, 2, 22, 34, 80, listOf("bat_clanwarrior", "bat_skirmisher"), false, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("bat_clanwarrior", "Battanian Clanwarrior", CultureId.BATTANIA, 2, TroopFormation.INFANTRY, 88, 18, 13, 100f, 36f, 4, 48, 62, 155, listOf("bat_trained_warrior", "bat_woodrunner"), true, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("bat_trained_warrior", "Battanian Trained Warrior", CultureId.BATTANIA, 3, TroopFormation.INFANTRY, 108, 24, 19, 98f, 39f, 6, 86, 105, 225, listOf("bat_picked_warrior", "bat_falx"), true, false, false, WeaponKind.ONE_HANDED, false, true, false),
        TroopType("bat_picked_warrior", "Battanian Picked Warrior", CultureId.BATTANIA, 4, TroopFormation.INFANTRY, 128, 29, 27, 97f, 42f, 9, 135, 145, 300, listOf("bat_oathsworn"), true, false, false, WeaponKind.POLEARM, true, true, false),
        TroopType("bat_oathsworn", "Battanian Oathsworn", CultureId.BATTANIA, 5, TroopFormation.INFANTRY, 154, 34, 35, 96f, 44f, 13, 210, 0, 9999, emptyList(), true, false, false, WeaponKind.POLEARM, true, true, false),
        TroopType("bat_falx", "Battanian Falxman", CultureId.BATTANIA, 4, TroopFormation.INFANTRY, 124, 38, 18, 108f, 46f, 9, 128, 145, 290, listOf("bat_vet_falx"), false, false, false, WeaponKind.TWO_HANDED, false, false, false),
        TroopType("bat_vet_falx", "Veteran Falxman", CultureId.BATTANIA, 5, TroopFormation.INFANTRY, 146, 47, 24, 108f, 48f, 14, 218, 0, 9999, emptyList(), false, false, false, WeaponKind.TWO_HANDED, false, false, false),
        TroopType("bat_skirmisher", "Battanian Skirmisher", CultureId.BATTANIA, 2, TroopFormation.INFANTRY, 82, 20, 12, 104f, 37f, 4, 46, 65, 155, listOf("bat_woodrunner", "bat_scout"), true, false, false, WeaponKind.ONE_HANDED, false, true, false),
        TroopType("bat_woodrunner", "Battanian Woodrunner", CultureId.BATTANIA, 3, TroopFormation.INFANTRY, 98, 25, 16, 106f, 40f, 6, 84, 115, 245, listOf("bat_wildling"), true, false, false, WeaponKind.ONE_HANDED, false, true, false),
        TroopType("bat_wildling", "Battanian Wildling", CultureId.BATTANIA, 5, TroopFormation.INFANTRY, 138, 36, 27, 106f, 42f, 13, 205, 0, 9999, emptyList(), true, false, false, WeaponKind.ONE_HANDED, false, true, false),
        TroopType("bat_scout", "Battanian Scout", CultureId.BATTANIA, 2, TroopFormation.ARCHERS, 82, 24, 10, 102f, 320f, 4, 54, 85, 190, listOf("bat_raider"), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("bat_raider", "Battanian Raider", CultureId.BATTANIA, 3, TroopFormation.CAVALRY, 106, 25, 17, 174f, 43f, 7, 96, 125, 250, listOf("bat_horseman"), true, true, false, WeaponKind.POLEARM, false, true, false),
        TroopType("bat_horseman", "Battanian Horseman", CultureId.BATTANIA, 4, TroopFormation.CAVALRY, 128, 30, 22, 176f, 45f, 10, 145, 0, 9999, emptyList(), true, true, false, WeaponKind.POLEARM, false, true, false),
        // Battania Noble Line
        TroopType("bat_highborn_youth", "Highborn Youth", CultureId.BATTANIA, 2, TroopFormation.ARCHERS, 88, 25, 12, 102f, 335f, 5, 80, 95, 175, listOf("bat_highborn_warrior"), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("bat_highborn_warrior", "Highborn Warrior", CultureId.BATTANIA, 3, TroopFormation.ARCHERS, 102, 31, 16, 102f, 360f, 8, 125, 135, 255, listOf("bat_hero"), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("bat_hero", "Battanian Hero", CultureId.BATTANIA, 4, TroopFormation.ARCHERS, 118, 37, 21, 103f, 385f, 12, 180, 165, 335, listOf("bat_fiann"), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("bat_fiann", "Battanian Fiann", CultureId.BATTANIA, 5, TroopFormation.ARCHERS, 136, 44, 25, 104f, 400f, 15, 250, 200, 415, listOf("bat_fiann_champion"), false, false, true, WeaponKind.BOW, false, false, false),
        TroopType("bat_fiann_champion", "Fiann Champion", CultureId.BATTANIA, 6, TroopFormation.ARCHERS, 156, 53, 30, 106f, 425f, 19, 345, 0, 9999, emptyList(), false, false, true, WeaponKind.BOW, false, false, false),

        // MERCENARIES & BANDITS
        TroopType("merc_sellsword", "Hired Sellsword", null, 3, TroopFormation.INFANTRY, 105, 25, 20, 94f, 36f, 9, 120, 110, 220, listOf("merc_watchman"), true, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("merc_watchman", "Company Guard", null, 4, TroopFormation.CAVALRY, 135, 31, 26, 165f, 42f, 13, 195, 0, 9999, emptyList(), true, true, false, WeaponKind.POLEARM, false, false, false),
        TroopType("bandit_looter", "Mountain Looter", null, 1, TroopFormation.INFANTRY, 56, 10, 4, 92f, 32f, 1, 15, 30, 90, listOf("bandit_raider"), false, false, false, WeaponKind.ONE_HANDED, false, false, false),
        TroopType("bandit_raider", "Sea & Forest Raider", null, 2, TroopFormation.ARCHERS, 76, 20, 10, 96f, 275f, 3, 40, 0, 9999, emptyList(), false, false, true, WeaponKind.BOW, false, false, false)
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
        CompanionHero("cmp_aldric", "Aldric", "the Surgeon", CultureId.EMPIRE, "Former legionary medic. Cuts troop fatalities & bolsters Infantry.", 4, 26, 22, 125, 0, 4, 0, 1, 650, 12, "emp_epicrotea", TroopFormation.INFANTRY, false, "I tended bleeding legionaries after Pendraic while nobles argued over spoils. Since then I vowed no brave soldier should die from a dirty bandage.", "A captain who spares the wounded earns twice the loyalty of one who only counts swords.", "Compassionate"),
        CompanionHero("cmp_lucia", "Lucia", "of Lycaron", CultureId.EMPIRE, "Imperial tactician & siege captain who sharpens Palatine crossbows.", 5, 30, 22, 125, 1, 1, 1, 3, 760, 15, "emp_lycaron", TroopFormation.ARCHERS, false, "My father commanded siege engines along the northern marches until Senate intrigue stripped our estate. I keep his range tables stitched inside my coat.", "Imperial chiefs mistake pomp for discipline. Give me steady arbalests over gilded cloaks any day.", "Disciplined"),
        CompanionHero("cmp_kara", "Kara", "Sharp-Eye", CultureId.BATTANIA, "Highland Fiann tracker who spots ambushes & rallies bowmen.", 5, 32, 18, 120, 1, 0, 0, 3, 780, 14, "bat_marunath", TroopFormation.ARCHERS, false, "I grew up tracking white stags in misty valleys before warbands burned our hunting lodges. No scout slips past my bowshot.", "Flatland knights thunder in iron, yet fall in quiet ravines. Watch the treelines before trusting any truce.", "Observant"),
        CompanionHero("cmp_finn", "Finn", "Oak-Cleaver", CultureId.BATTANIA, "Fearless falxman war-chief leading Highland shieldbreakers.", 5, 36, 24, 138, 2, 0, 0, 2, 820, 15, "bat_car_banseth", TroopFormation.INFANTRY, false, "Twice I broke an Imperial testudo with a two-handed falx, and twice my kin paid in blood. Now I hire only with leaders who march in the van.", "A warband smells cowardice faster than smoke. Stand in front and they will follow you through stone gates.", "Fierce"),
        CompanionHero("cmp_boran", "Boran", "Ironhand", CultureId.STYRGJA, "Shieldwall veteran who inspires raw recruits and holds the line.", 5, 34, 26, 140, 3, 0, 0, 1, 820, 15, "sty_balgard", TroopFormation.INFANTRY, false, "I held a frozen bridge with twelve huscarls for three days until my shield shattered. Coin fades, but steel brothers remember who stood firm.", "Sturgian princes bicker over furs and silver while raiders winter on our coasts. A strong banner is sorely needed.", "Stalwart"),
        CompanionHero("cmp_astrid", "Astrid", "Shieldmaiden", CultureId.STYRGJA, "Northern raider captain skilled in flanking huscarl charges.", 5, 35, 25, 135, 2, 1, 0, 2, 840, 16, "sty_omor", TroopFormation.CAVALRY, false, "My brother drowned on a winter raid, leaving me his longship axe and debts. I rode south seeking fair wages and honest battle.", "Treat your camp followers poorly and half the host will melt before frost. Pay well and keep grain wagons full.", "Bold"),
        CompanionHero("cmp_zaid", "Zaid", "the Quartermaster", CultureId.ASARAI, "Merchant prince turned warband steward & caravan commander.", 4, 24, 18, 115, 1, 1, 4, 0, 700, 12, "asa_quyazz", TroopFormation.ARCHERS, false, "Salt pirates sank my third trading dhow off Quyaz. I traded silk ledgers for supply manifests and never missed a payroll since.", "Great chiefs boast of blades, yet lose whole campaigns when the oat sacks run dry. Guard the treasury first.", "Prudent"),
        CompanionHero("cmp_tariq", "Tariq", "Sand-Lancer", CultureId.ASARAI, "Mamluke cavalry master of the Nahasa Oasis.", 6, 36, 28, 142, 2, 0, 1, 2, 920, 17, "asa_sanala", TroopFormation.CAVALRY, false, "Trained from boyhood in the Sultan's horse-yards, I left when court sycophants bought promotions over seasoned riders.", "Speed wins the desert and the plain alike. Never spend heavy horse on a spear wall without softening it first.", "Chivalrous"),
        CompanionHero("cmp_temur", "Temur", "Wind-Rider", CultureId.KHUZAAR, "Horse archer champion of the eastern steppe.", 5, 32, 22, 125, 1, 0, 1, 2, 850, 16, "khu_makeb", TroopFormation.HORSE_ARCHERS, false, "My clan lost grazing pastures in a blood feud under Monchug's gaze. Now the saddle is my only tent and the horizon my border.", "Walled towns breed soft legs and loud boasts. Yet even steppe khans need silver for bowstrings and mail.", "Restless"),
        CompanionHero("cmp_noyan", "Batu", "the Hawk", CultureId.KHUZAAR, "Ruthless steppe outrider commander for flanking maneuvers.", 6, 35, 24, 132, 2, 0, 0, 3, 900, 17, "khu_baltakhand", TroopFormation.HORSE_ARCHERS, false, "I burned three caravan camps before twenty winters, then watched my own brothers fall in an ambush. Now I plan every ride twice.", "Do not spare defeated foes who keep their pride intact—take hostages or break their purse.", "Calculating"),
        CompanionHero("cmp_gavin", "Gavin", "of Pravend", CultureId.VLANDIR, "Disinherited tournament knight leading heavy lance charges.", 6, 38, 28, 148, 2, 0, 0, 2, 950, 18, "vla_pravend", TroopFormation.CAVALRY, false, "An elder cousin forged a land writ and took my father's manor. I won six tourney purses with a borrowed lance just to keep my spurs.", "Vlandian barons talk endlessly of ancient honor while trading fiefs behind closed doors. Earn gold and fame before trusting any oath.", "Proud"),
        CompanionHero("cmp_roland", "Roland", "Iron-Bolt", CultureId.VLANDIR, "Veteran Vlandian arbalest sergeant & garrison captain.", 4, 28, 22, 120, 1, 1, 0, 2, 680, 13, "vla_ostican", TroopFormation.ARCHERS, false, "Twenty sieges I have manned battlements with a heavy windlass crossbow. Nobles ride home to banquets; sergeants mend the gates.", "Walls hold only as long as the garrison's bread and wages arrive on time.", "Stoic")
    )

    fun findEquipment(state: CampaignState, id: String?): EquipmentItem? {
        if (id == null) return null
        return equipmentCatalog[id] ?: state.forgedWeapons.firstOrNull { it.id == id }
    }

    fun allCommanders(state: CampaignState): List<CompanionHero> =
        (companions + state.dynamicCompanions + state.customRecruitedCommanders).distinctBy { it.id }

    fun findCommander(state: CampaignState, id: String): CompanionHero? =
        companions.firstOrNull { it.id == id }
            ?: state.dynamicCompanions.firstOrNull { it.id == id }
            ?: state.customRecruitedCommanders.firstOrNull { it.id == id }

    fun brotherNameForCulture(culture: CultureId): String = when (culture) {
        CultureId.EMPIRE -> "Nogand"
        CultureId.VLANDIR -> "Aldenric"
        CultureId.STYRGJA -> "Halvar"
        CultureId.KHUZAAR -> "Korgil"
        CultureId.ASARAI -> "Faris"
        CultureId.BATTANIA -> "Morin"
    }

    fun sisterNameForCulture(culture: CultureId): String = when (culture) {
        CultureId.EMPIRE -> "Alina"
        CultureId.VLANDIR -> "Sybilla"
        CultureId.STYRGJA -> "Freya"
        CultureId.KHUZAAR -> "Altani"
        CultureId.ASARAI -> "Yasmin"
        CultureId.BATTANIA -> "Brigid"
    }

    fun createBrotherCompanion(heroName: String, culture: CultureId, startTownId: String): CompanionHero {
        val brotherName = brotherNameForCulture(culture)
        val specialty = when (culture) {
            CultureId.VLANDIR, CultureId.ASARAI -> TroopFormation.CAVALRY
            CultureId.KHUZAAR -> TroopFormation.HORSE_ARCHERS
            CultureId.BATTANIA -> TroopFormation.ARCHERS
            else -> TroopFormation.INFANTRY
        }
        return CompanionHero(
            id = "cmp_brother_kin",
            name = brotherName,
            epithet = "Elder Brother",
            culture = culture,
            bio = "Your steadfast elder brother and co-founder of ${heroName}'s house, riding beside you to rescue your captive sister.",
            level = 5,
            attack = 32,
            armor = 24,
            maxHp = 135,
            leadershipBonus = 2,
            medicineBonus = 1,
            tradeBonus = 1,
            tacticsBonus = 2,
            hireCost = 0,
            dailyWage = 0,
            homeTownId = startTownId,
            specialty = specialty,
            personalStory = "When slavers burned our parents' homestead, we swore by blood to recover ${sisterNameForCulture(culture)} and rebuild our house name from nothing.",
            opinionLine = "Every step we take must build our renown before proud chiefs will heed us.",
            personalityTag = "Loyal Kin"
        )
    }

    fun generateProceduralRunCompanions(
        towns: List<Settlement>,
        seed: Long = System.currentTimeMillis(),
        count: Int = 12,
        daySuffix: Int = 1
    ): List<CompanionHero> {
        if (towns.isEmpty()) return emptyList()
        val rng = Random(seed)
        val firstNamesByCulture = mapOf(
            CultureId.EMPIRE to listOf("Cassia", "Varro", "Helena", "Titus", "Livia", "Quintus", "Justina"),
            CultureId.VLANDIR to listOf("Gerrard", "Ysabeau", "Bertram", "Mathilde", "Cedric", "Aelis", "Percival"),
            CultureId.STYRGJA to listOf("Torsten", "Astrid", "Ulfrik", "Runa", "Bjorne", "Helga", "Soren"),
            CultureId.KHUZAAR to listOf("Arslan", "Borte", "Subutai", "Tuya", "Jebe", "Naran", "Chagatai"),
            CultureId.ASARAI to listOf("Hakim", "Leila", "Mansur", "Nadia", "Qasim", "Salma", "Yusuf"),
            CultureId.BATTANIA to listOf("Eogan", "Niamh", "Cormac", "Aoife", "Fergus", "Grainne", "Tadhg")
        )
        val epithets = listOf(
            "the Wanderer", "Iron-Tongue", "the Coalbiter", "Sharp-Blade", "of the Wastes",
            "Golden-Hand", "the Swift", "Storm-Born", "the Falcon", "Oak-Shield",
            "Red-Cloak", "the Tinker", "Silver-Spear", "the Quiet"
        )
        val bios = listOf(
            "A seasoned wanderer seeking coin, glory, and a worthy clan banner.",
            "Exiled from a distant border keep, now lending steel and counsel to rising captains.",
            "Former caravan scout who knows every pass and smuggler's ford across Calradia.",
            "Veteran of frontier skirmishes looking for a warband that rewards courage."
        )
        val stories = listOf(
            "I marched three winters under a mercenary captain who cheated us of our last silver. Now I seek a banner that keeps its word.",
            "My family tended orchards outside a border castle until constant sieges turned the fields to mud. Steel pays steadier than plows.",
            "I learned to read maps beside a caravan factor and survived four highway ambushes along the passes.",
            "Displaced by clan feuds in my youth, I earned my keep in tavern brawls and frontier patrols across Calradia."
        )
        val opinions = listOf(
            "Kingdoms talk of noble bloodlines, yet in battle a sharp spear cares little for titles.",
            "A captain who balances wages, grain, and boldness can carve a realm out of chaos.",
            "Never marry into a proud house empty-handed—they respect renown, land, and silver first.",
            "Chiefs rest behind stone walls while mercenaries bleed on the roads; choose allies wisely."
        )
        val tags = listOf("Honorable", "Pragmatic", "Brave", "Shrewd")
        val formations = TroopFormation.entries
        val shuffledTowns = towns.shuffled(rng)
        val usedNames = companions.map { it.name }.toMutableSet()

        return (0 until count).map { idx ->
            val town = shuffledTowns[idx % shuffledTowns.size]
            val pool = firstNamesByCulture[town.culture] ?: listOf("Aurelian", "Kael")
            var chosen = pool[rng.nextInt(pool.size)]
            if (chosen in usedNames) {
                chosen = "$chosen ${('A' + (idx % 6))}"
            }
            usedNames.add(chosen)
            val epithet = epithets[rng.nextInt(epithets.size)]
            val specialty = formations[rng.nextInt(formations.size)]
            val level = 3 + rng.nextInt(4)
            CompanionHero(
                id = "dyn_cmp_${daySuffix}_${idx}_${(seed and 0xFFFL)}",
                name = chosen,
                epithet = epithet,
                culture = town.culture,
                bio = bios[rng.nextInt(bios.size)],
                level = level,
                attack = 24 + rng.nextInt(14),
                armor = 18 + rng.nextInt(12),
                maxHp = 112 + rng.nextInt(30),
                leadershipBonus = if (specialty == TroopFormation.INFANTRY) 2 else rng.nextInt(3),
                medicineBonus = rng.nextInt(4),
                tradeBonus = rng.nextInt(4),
                tacticsBonus = 1 + rng.nextInt(3),
                hireCost = 580 + rng.nextInt(360),
                dailyWage = 11 + rng.nextInt(7),
                homeTownId = town.id,
                specialty = specialty,
                personalStory = stories[rng.nextInt(stories.size)],
                opinionLine = opinions[rng.nextInt(opinions.size)],
                personalityTag = tags[rng.nextInt(tags.size)]
            )
        }
    }

    val initialFactions: List<Faction> = listOf(
        Faction("fac_empire", "Southern Empire", CultureId.EMPIRE, CultureId.EMPIRE.colorHex, "Empress Rhagaea", BannerSigil.CROWN, 28000, listOf("fac_khuzaar", "fac_battania"), chiefOfWarId = "nob_fac_empire_lord3", chiefOfWarName = "Porphyrion", lastMarshalElectionDay = 1),
        Faction("fac_north_empire", "Northern Empire", CultureId.EMPIRE, 0xFF9362B8L, "Archon Lucon", BannerSigil.CROWN, 25500, listOf("fac_styrgja", "fac_khuzaar"), chiefOfWarId = "nob_fac_north_empire_lord3", chiefOfWarName = "Tynops", lastMarshalElectionDay = 1),
        Faction("fac_west_empire", "Western Empire", CultureId.EMPIRE, 0xFFA84A6AL, "Emperor Garios", BannerSigil.CROWN, 26500, listOf("fac_vlandir", "fac_battania"), chiefOfWarId = "nob_fac_west_empire_lord3", chiefOfWarName = "Apys", lastMarshalElectionDay = 1),
        Faction("fac_vlandir", "Kingdom of Vlandia", CultureId.VLANDIR, CultureId.VLANDIR.colorHex, "King Derthert", BannerSigil.LION, 26000, listOf("fac_styrgja", "fac_west_empire"), chiefOfWarId = "nob_fac_vlandir_lord3", chiefOfWarName = "Vartin", lastMarshalElectionDay = 1),
        Faction("fac_styrgja", "Principality of Sturgia", CultureId.STYRGJA, CultureId.STYRGJA.colorHex, "Grand Prince Raganvad", BannerSigil.AXE, 21000, listOf("fac_vlandir", "fac_north_empire"), chiefOfWarId = "nob_fac_styrgja_lord3", chiefOfWarName = "Ragnarok", lastMarshalElectionDay = 1),
        Faction("fac_khuzaar", "Khuzait Khanate", CultureId.KHUZAAR, CultureId.KHUZAAR.colorHex, "Monchug Khan", BannerSigil.DRAGON, 24000, listOf("fac_empire", "fac_north_empire"), chiefOfWarId = "nob_fac_khuzaar_lord3", chiefOfWarName = "Tulag", lastMarshalElectionDay = 1),
        Faction("fac_asarai", "Aserai Sultanate", CultureId.ASARAI, CultureId.ASARAI.colorHex, "Sultan Unqid", BannerSigil.CRESCENT, 30000, emptyList(), chiefOfWarId = "nob_fac_asarai_lord3", chiefOfWarName = "Adram", lastMarshalElectionDay = 1),
        Faction("fac_battania", "High Kingdom of Battania", CultureId.BATTANIA, CultureId.BATTANIA.colorHex, "High King Caladog", BannerSigil.STAG, 19500, listOf("fac_empire", "fac_west_empire"), chiefOfWarId = "nob_fac_battania_lord3", chiefOfWarName = "Ergeon", lastMarshalElectionDay = 1)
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
        isFemale: Boolean = false,
        skipTutorial: Boolean = false
    ): CampaignState {
        val baseSettlements = buildInitialSettlements()
        val towns = baseSettlements.filter { it.type == SettlementType.TOWN }
        val runSeed = saveId.hashCode().toLong() * 31L + heroName.hashCode().toLong() + System.nanoTime()
        val dynamicCompanions = generateProceduralRunCompanions(towns, seed = runSeed, count = 12, daySuffix = 1)
        val dynByTown = dynamicCompanions.groupBy { it.homeTownId }
        val settlements = baseSettlements.map { s ->
            val extraIds = dynByTown[s.id]?.map { it.id }.orEmpty()
            if (extraIds.isEmpty()) s else s.copy(tavernCompanionIds = (s.tavernCompanionIds + extraIds).distinct())
        }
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

        // 6 Attributes (base 2) & 18 Skills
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

        // Sync derived summary stats with attributes/skills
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

        val cleanHeroName = heroName.ifBlank { "Alden" }
        val hero = HeroStats(
            name = cleanHeroName,
            culture = culture,
            background = background,
            sigil = sigil,
            bannerColorHex = bannerColorHex,
            age = startingAge.coerceIn(18, 40),
            isFemale = isFemale,
            attributes = attrMap,
            focusPoints = focusMap,
            skillLevels = skillMap,
            xp = if (skipTutorial) 40 else 0,
            attributePoints = 1,
            focusPointsAvailable = 2,
            leadership = lead,
            tactics = tac,
            steward = stew,
            trade = trd,
            medicine = med,
            prowess = prow,
            charisma = cha,
            fame = 15 + stageFameBonus + if (skipTutorial) 15 else 0,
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

        val (slaverX, slaverY) = CalradiaNavGraph.clampToNearestLand(startSettlement.x + 118f, startSettlement.y - 78f)
        val sisterName = sisterNameForCulture(culture)
        val brotherName = brotherNameForCulture(culture)
        val brotherComp = createBrotherCompanion(cleanHeroName, culture, startSettlement.id)
        val slaverParty = WorldParty(
            id = "party_sister_captors",
            name = "Radagos's Slave-Train",
            type = WorldPartyType.BANDIT,
            factionId = null,
            x = slaverX,
            y = slaverY,
            targetX = startSettlement.x + 140f,
            targetY = startSettlement.y - 50f,
            troops = listOf(
                PartyTroopStack("bandit_looter", 9),
                PartyTroopStack("bandit_raider", 5)
            ),
            gold = 650,
            speed = 76f,
            aiState = PartyAiState.PATROL
        )

        val parties = buildInitialWorldParties(settlements) + slaverParty
        val nobles = BannerlordRpgCatalog.buildInitialNobles(initialFactions, settlements)
        val relationMap = initialFactions.associate { fac ->
            fac.id to if (fac.culture == culture) 14 else 0
        }

        val initialTreaties = listOf(
            DiplomaticTreaty("fac_empire", "fac_khuzaar", DiplomaticStance.WAR, warScoreAtoB = -5, signedDay = 1),
            DiplomaticTreaty("fac_empire", "fac_battania", DiplomaticStance.WAR, warScoreAtoB = 8, signedDay = 1),
            DiplomaticTreaty("fac_north_empire", "fac_styrgja", DiplomaticStance.WAR, warScoreAtoB = 4, signedDay = 1),
            DiplomaticTreaty("fac_north_empire", "fac_khuzaar", DiplomaticStance.WAR, warScoreAtoB = -4, signedDay = 1),
            DiplomaticTreaty("fac_west_empire", "fac_vlandir", DiplomaticStance.WAR, warScoreAtoB = -3, signedDay = 1),
            DiplomaticTreaty("fac_west_empire", "fac_battania", DiplomaticStance.WAR, warScoreAtoB = 5, signedDay = 1),
            DiplomaticTreaty("fac_vlandir", "fac_styrgja", DiplomaticStance.WAR, warScoreAtoB = 0, signedDay = 1),
            DiplomaticTreaty("fac_empire", "fac_asarai", DiplomaticStance.TRADE_PACT, signedDay = 1),
            DiplomaticTreaty("fac_vlandir", "fac_battania", DiplomaticStance.NON_AGGRESSION, signedDay = 1)
        )

        val sisterQuest = ActiveQuest(
            id = "q_story_sister_hostage",
            type = QuestType.RESCUE_CAPTIVE,
            title = "Rescue Sister $sisterName",
            description = "Raiders under Radagos seized your sister $sisterName near ${startSettlement.name}. Hunt down Radagos's Slave-Train to free her!",
            giverSettlementId = startSettlement.id,
            giverSettlementName = startSettlement.name,
            targetFactionOrGoodId = "STORY_SISTER",
            targetCount = 1,
            progress = 0,
            rewardGold = 650,
            rewardRenown = 35,
            expiresDay = 120,
            targetPartyId = slaverParty.id
        )
        val tutorialQuest = if (!skipTutorial) {
            ActiveQuest(
                id = "q_story_tutorial",
                type = QuestType.HUNT_BANDITS,
                title = "Prologue: Practice Field & First Skirmish",
                description = "Train with your brother $brotherName by defeating any Marauder band or claiming a Tournament round.",
                giverSettlementId = startSettlement.id,
                giverSettlementName = startSettlement.name,
                targetFactionOrGoodId = "TUTORIAL",
                targetCount = 1,
                progress = 0,
                rewardGold = 280,
                rewardRenown = 18,
                expiresDay = 90
            )
        } else null

        val brotherHeir = HeirMember(
            id = "sib_brother",
            name = brotherName,
            relation = "Brother",
            culture = culture,
            age = (startingAge + 3).coerceAtMost(45),
            isFemale = false,
            vigor = 3,
            control = 3,
            endurance = 3,
            cunning = 2,
            social = 3,
            intelligence = 2,
            attackBonus = 28,
            armorBonus = 24,
            educationStage = 4,
            traitTag = "Elder Brother • Loyal Kinsman"
        )

        val (spawnX, spawnY) = CalradiaNavGraph.clampToNearestLand(startSettlement.x + 28f, startSettlement.y + 28f)

        return CampaignState(
            saveId = saveId,
            campaignName = campaignName,
            day = 1,
            hourOfDay = 8f,
            isPaused = false,
            timeSpeed = 1,
            playerX = spawnX,
            playerY = spawnY,
            targetX = spawnX,
            targetY = spawnY,
            playerGold = background.startingGold + stageGoldBonus + if (skipTutorial) 150 else 0,
            playerMorale = 68,
            playerTroops = initialTroops,
            inventoryGoods = initialGoods,
            ownedEquipmentIds = ownedGear.distinct(),
            hero = hero,
            clan = ClanState(
                clanName = "Clan $cleanHeroName",
                tier = 0,
                renown = 15 + if (skipTutorial) 10 else 0,
                influence = 15,
                companionIds = listOf(brotherComp.id),
                relationWithFactions = relationMap,
                clanRoles = mapOf(
                    ClanRole.QUARTERMASTER.name to "HERO",
                    ClanRole.SCOUT.name to brotherComp.id,
                    ClanRole.SURGEON.name to "HERO",
                    ClanRole.ENGINEER.name to "HERO"
                ),
                clanFounded = false,
                siblings = listOf(brotherHeir),
                clanTreasury = 250
            ),
            customRecruitedCommanders = listOf(brotherComp),
            dynamicCompanions = dynamicCompanions,
            nobles = nobles,
            story = StoryState(
                chapter = if (skipTutorial) 2 else 1,
                completedChapters = if (skipTutorial) listOf(1) else emptyList(),
                tutorialCompleted = skipTutorial,
                tutorialSkipped = skipTutorial,
                sisterRescued = false,
                sisterName = sisterName,
                brotherName = brotherName,
                brotherCompanionId = brotherComp.id,
                clanEstablished = false
            ),
            factions = initialFactions,
            treaties = initialTreaties,
            settlements = settlements,
            worldParties = parties,
            activeQuests = listOfNotNull(sisterQuest, tutorialQuest),
            smithing = SmithingState(
                staminaByChar = mapOf("HERO" to 100),
                unlockedPartIds = SmithingAndWorkshopCatalog.starterUnlockedPartIds
            ),
            chronicle = buildList {
                add(CampaignLogEntry(1, "$cleanHeroName and elder brother $brotherName set out from ${startSettlement.name} to rescue sister $sisterName and forge a clan.", LogCategory.CLAN))
                if (skipTutorial) {
                    add(CampaignLogEntry(1, "Skipped field drills (+150g & +10 Renown). Hunt Radagos's Slave-Train near ${startSettlement.name}.", LogCategory.CLAN))
                }
                add(CampaignLogEntry(1, "Rumors of Emperor Neretzes' shattered Dragon Banner stir across the realm.", LogCategory.POLITICS))
            }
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
            CultureId.EMPIRE -> "emp_trained_inf"
            CultureId.VLANDIR -> "vla_spearman"
            CultureId.STYRGJA -> "sty_soldier"
            CultureId.KHUZAAR -> "khu_spearman"
            CultureId.ASARAI -> "asa_infantry"
            CultureId.BATTANIA -> "bat_trained_warrior"
        }
        val ranged = when (culture) {
            CultureId.EMPIRE -> "emp_crossbowman"
            CultureId.VLANDIR -> "vla_crossbowman"
            CultureId.STYRGJA -> "sty_archer"
            CultureId.KHUZAAR -> "khu_raider_ha"
            CultureId.ASARAI -> "asa_archer_t3"
            CultureId.BATTANIA -> "bat_highborn_warrior"
        }
        val elite = when (culture) {
            CultureId.EMPIRE -> "emp_legionary"
            CultureId.VLANDIR -> "vla_sergeant"
            CultureId.STYRGJA -> "sty_heavy_spearman"
            CultureId.KHUZAAR -> "khu_heavy_lancer"
            CultureId.ASARAI -> "asa_vet_infantry"
            CultureId.BATTANIA -> "bat_fiann"
        }
        val c1 = (targetCount * 0.36f).roundToInt().coerceAtLeast(1)
        val c2 = (targetCount * 0.28f).roundToInt().coerceAtLeast(1)
        val c3 = (targetCount * 0.22f).roundToInt().coerceAtLeast(1)
        val c4 = (targetCount - c1 - c2 - c3).coerceAtLeast(1)
        return listOf(
            PartyTroopStack(t1, c1),
            PartyTroopStack(t2, c2),
            PartyTroopStack(ranged, c3),
            PartyTroopStack(elite, c4)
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
                    homeCulture = faction.culture,
                    restingSettlementId = homeA.id,
                    restingUntilDay = 2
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
