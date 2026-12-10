package com.example.data

import com.example.model.*
import kotlin.random.Random

/**
 * Complete Bannerlord Calradia world layout mapped onto a 3600 x 2400 tactical campaign map:
 * - West Coast & NW Headlands: Vlandir Crownlands (Vlandia)
 * - Central-West Highlands & Loch: Batannian Highlands (Battania)
 * - Northern Fjords, Peninsula & Archipelago: Styrgja Northmen (Sturgia)
 * - Central Imperial Heartland & Perassic Gulfs: Aurelian Empire (Northern / Western / Southern)
 * - Eastern Steppes & Steppe Sea: Khuzaar Khanate (Khuzait)
 * - Southern Perassic Coast & Nahasa Desert: Asarai Sultanate (Aserai)
 */
object CalradiaMapData {

    private data class Seed(
        val id: String,
        val name: String,
        val type: SettlementType,
        val culture: CultureId,
        val factionId: String,
        val owner: String,
        val x: Float,
        val y: Float,
        val good: TradeGoodId,
        val boundTown: String? = null
    )

    fun buildSettlements(
        companions: List<CompanionHero>,
        buildGarrison: (CultureId, Int) -> List<PartyTroopStack>,
        buildMarket: (CultureId, TradeGoodId) -> Map<String, MarketEntry>,
        starterRecruitFor: (CultureId) -> String
    ): List<Settlement> {
        val seeds = listOf(
            // =========================================================
            // VLANDIR CROWNLANDS (Vlandia - West Coast & Wine Valleys)
            // =========================================================
            Seed("vla_rovalt", "Rovalt", SettlementType.TOWN, CultureId.VLANDIR, "fac_vlandir", "Baron Thomund", 370f, 340f, TradeGoodId.FUR),
            Seed("vla_ostican", "Ostican", SettlementType.TOWN, CultureId.VLANDIR, "fac_vlandir", "Baron Vartin", 545f, 430f, TradeGoodId.SALT),
            Seed("vla_pravend", "Pravend", SettlementType.TOWN, CultureId.VLANDIR, "fac_vlandir", "King Derthert", 560f, 825f, TradeGoodId.WINE),
            Seed("vla_ocshall", "Ocs Hall", SettlementType.TOWN, CultureId.VLANDIR, "fac_vlandir", "Baron Aldric", 845f, 795f, TradeGoodId.HARDWOOD),
            Seed("vla_galend", "Galend", SettlementType.TOWN, CultureId.VLANDIR, "fac_vlandir", "Baroness Silvind", 435f, 1085f, TradeGoodId.WINE),
            Seed("vla_jaculan", "Jaculan", SettlementType.TOWN, CultureId.VLANDIR, "fac_vlandir", "Baron Ingalther", 650f, 1170f, TradeGoodId.GRAIN),
            Seed("vla_sargot", "Sargot", SettlementType.TOWN, CultureId.VLANDIR, "fac_vlandir", "Baron Unthery", 805f, 1320f, TradeGoodId.WOOL),
            Seed("vla_charas", "Charas", SettlementType.TOWN, CultureId.VLANDIR, "fac_vlandir", "Baron Belgrad", 495f, 1435f, TradeGoodId.SALT),

            // Vlandia Castles
            Seed("vla_caleus", "Caleus Castle", SettlementType.CASTLE, CultureId.VLANDIR, "fac_vlandir", "Sir Beric", 485f, 275f, TradeGoodId.WOOL),
            Seed("vla_tirby", "Tirby Castle", SettlementType.CASTLE, CultureId.VLANDIR, "fac_vlandir", "Sir Servic", 725f, 470f, TradeGoodId.IRON_ORE),
            Seed("vla_ormanfard", "Ormanfard Castle", SettlementType.CASTLE, CultureId.VLANDIR, "fac_vlandir", "Dame Calatild", 510f, 625f, TradeGoodId.MEAT),
            Seed("vla_talivel", "Talivel Castle", SettlementType.CASTLE, CultureId.VLANDIR, "fac_vlandir", "Sir Morcon", 795f, 625f, TradeGoodId.IRON_ORE),
            Seed("vla_drapand", "Drapand Castle", SettlementType.CASTLE, CultureId.VLANDIR, "fac_vlandir", "Sir Romund", 740f, 995f, TradeGoodId.GRAIN),
            Seed("vla_hongard", "Hongard Castle", SettlementType.CASTLE, CultureId.VLANDIR, "fac_vlandir", "Sir Ecarand", 970f, 955f, TradeGoodId.HARDWOOD),
            Seed("vla_veron", "Veron Castle", SettlementType.CASTLE, CultureId.VLANDIR, "fac_vlandir", "Sir Belgir", 565f, 1275f, TradeGoodId.WINE),
            Seed("vla_usanc", "Usanc Castle", SettlementType.CASTLE, CultureId.VLANDIR, "fac_vlandir", "Sir Alary", 665f, 1430f, TradeGoodId.WOOL),

            // Vlandia Villages
            Seed("vla_v_brisca", "Brisca", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Bris", 325f, 415f, TradeGoodId.MEAT, "vla_rovalt"),
            Seed("vla_v_tiel", "Tiel", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Tyn", 440f, 365f, TradeGoodId.GRAIN, "vla_rovalt"),
            Seed("vla_v_caleus", "Caleus", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Cal", 550f, 240f, TradeGoodId.WOOL, "vla_caleus"),
            Seed("vla_v_alantas", "Alantas", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Alan", 615f, 390f, TradeGoodId.HARDWOOD, "vla_ostican"),
            Seed("vla_v_vort", "Vort", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Vor", 495f, 485f, TradeGoodId.GRAIN, "vla_ostican"),
            Seed("vla_v_tirby", "Tirby", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Tir", 785f, 415f, TradeGoodId.IRON_ORE, "vla_tirby"),
            Seed("vla_v_bergh", "Bergh", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Berg", 695f, 540f, TradeGoodId.GRAIN, "vla_tirby"),
            Seed("vla_v_ormanfard", "Ormanfard", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Orm", 445f, 675f, TradeGoodId.MEAT, "vla_ormanfard"),
            Seed("vla_v_gerse", "Gerse", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Ger", 590f, 680f, TradeGoodId.BEER, "vla_ormanfard"),
            Seed("vla_v_glunmar", "Glunmar", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Glun", 470f, 835f, TradeGoodId.GRAIN, "vla_pravend"),
            Seed("vla_v_etir", "Etir", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Etir", 640f, 785f, TradeGoodId.WINE, "vla_pravend"),
            Seed("vla_v_maren", "Maren", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Maren", 605f, 905f, TradeGoodId.WOOL, "vla_pravend"),
            Seed("vla_v_talivel", "Talivel", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Tal", 865f, 575f, TradeGoodId.IRON_ORE, "vla_talivel"),
            Seed("vla_v_rul", "Rul", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Rul", 775f, 750f, TradeGoodId.GRAIN, "vla_ocshall"),
            Seed("vla_v_morn", "Morn", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Morn", 885f, 870f, TradeGoodId.HARDWOOD, "vla_ocshall"),
            Seed("vla_v_uryas", "Urya", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Urya", 925f, 750f, TradeGoodId.BEER, "vla_ocshall"),
            Seed("vla_v_drapand", "Drapand", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Drap", 675f, 1020f, TradeGoodId.GRAIN, "vla_drapand"),
            Seed("vla_v_hongard", "Hongard", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Hon", 930f, 1025f, TradeGoodId.HARDWOOD, "vla_hongard"),
            Seed("vla_v_tebandra", "Tebandra", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Teb", 375f, 1140f, TradeGoodId.WINE, "vla_galend"),
            Seed("vla_v_verc", "Verc", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Verc", 505f, 1020f, TradeGoodId.GRAIN, "vla_galend"),
            Seed("vla_v_breg", "Breg", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Breg", 575f, 1135f, TradeGoodId.WINE, "vla_jaculan"),
            Seed("vla_v_cire", "Cire", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Cire", 735f, 1185f, TradeGoodId.GRAIN, "vla_jaculan"),
            Seed("vla_v_veron", "Veron", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Ver", 485f, 1295f, TradeGoodId.MEAT, "vla_veron"),
            Seed("vla_v_sardin", "Sardin", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Sard", 870f, 1275f, TradeGoodId.WOOL, "vla_sargot"),
            Seed("vla_v_rodis", "Rodis", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Rod", 785f, 1395f, TradeGoodId.GRAIN, "vla_sargot"),
            Seed("vla_v_usanc", "Usanc", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Harl", 685f, 1345f, TradeGoodId.MEAT, "vla_usanc"),
            Seed("vla_v_iber", "Iber", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Iber", 425f, 1465f, TradeGoodId.SALT, "vla_charas"),
            Seed("vla_v_larna", "Larna", SettlementType.VILLAGE, CultureId.VLANDIR, "fac_vlandir", "Elder Larn", 560f, 1495f, TradeGoodId.GRAIN, "vla_charas"),

            // =========================================================
            // BATANNIAN HIGHLANDS (Battania - Central-West Loch & Forests)
            // =========================================================
            Seed("bat_car_banseth", "Car Banseth", SettlementType.TOWN, CultureId.BATTANIA, "fac_battania", "Chieftain Luichan", 1075f, 495f, TradeGoodId.HARDWOOD),
            Seed("bat_seonon", "Seonon", SettlementType.TOWN, CultureId.BATTANIA, "fac_battania", "Chieftain Aeron", 1225f, 575f, TradeGoodId.IRON_ORE),
            Seed("bat_dunglanys", "Dunglanys", SettlementType.TOWN, CultureId.BATTANIA, "fac_battania", "Chieftain Ergeon", 1020f, 735f, TradeGoodId.IRON_ORE),
            Seed("bat_marunath", "Marunath", SettlementType.TOWN, CultureId.BATTANIA, "fac_battania", "High King Caladog", 1205f, 790f, TradeGoodId.HARDWOOD),
            Seed("bat_pen_cannoc", "Pen Cannoc", SettlementType.TOWN, CultureId.BATTANIA, "fac_battania", "Chieftain Pryndor", 1070f, 975f, TradeGoodId.WOOL),

            // Battania Castles
            Seed("bat_pendraic", "Pendraic Castle", SettlementType.CASTLE, CultureId.BATTANIA, "fac_battania", "Warchief Mengus", 945f, 460f, TradeGoodId.HARDWOOD),
            Seed("bat_llanoc_hen", "Llanoc Hen Castle", SettlementType.CASTLE, CultureId.BATTANIA, "fac_battania", "Warchief Aradun", 1165f, 405f, TradeGoodId.FUR),
            Seed("bat_rhemtoil", "Rhemtoil Castle", SettlementType.CASTLE, CultureId.BATTANIA, "fac_battania", "Warchief Branoc", 930f, 620f, TradeGoodId.WOOL),
            Seed("bat_flintolg", "Flintolg Castle", SettlementType.CASTLE, CultureId.BATTANIA, "fac_battania", "Warchief Melidir", 1345f, 635f, TradeGoodId.IRON_ORE),
            Seed("bat_ab_comer", "Ab Comer Castle", SettlementType.CASTLE, CultureId.BATTANIA, "fac_battania", "Warchief Fergus", 965f, 860f, TradeGoodId.HARDWOOD),
            Seed("bat_uthelaim", "Uthelaim Castle", SettlementType.CASTLE, CultureId.BATTANIA, "fac_battania", "Warchief Seor", 1360f, 765f, TradeGoodId.WOOL),
            Seed("bat_druimmor", "Druimmor Castle", SettlementType.CASTLE, CultureId.BATTANIA, "fac_battania", "Warchief Muir", 1290f, 895f, TradeGoodId.GRAIN),
            Seed("bat_aster", "Aster Castle", SettlementType.CASTLE, CultureId.BATTANIA, "fac_battania", "Warchief Gwyn", 1190f, 995f, TradeGoodId.IRON_ORE),

            // Battania Villages
            Seed("bat_v_pendraic", "Pendraic", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Pen", 895f, 520f, TradeGoodId.HARDWOOD, "bat_pendraic"),
            Seed("bat_v_llanoc", "Llanoc Hen", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Llan", 1235f, 445f, TradeGoodId.FUR, "bat_llanoc_hen"),
            Seed("bat_v_druim", "Druim", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Dru", 1015f, 540f, TradeGoodId.HARDWOOD, "bat_car_banseth"),
            Seed("bat_v_duns", "Duns", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Dun", 1110f, 565f, TradeGoodId.MEAT, "bat_car_banseth"),
            Seed("bat_v_senn", "Senn", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Senn", 1290f, 535f, TradeGoodId.HARDWOOD, "bat_seonon"),
            Seed("bat_v_swenryn", "Swenryn", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Swen", 1175f, 640f, TradeGoodId.IRON_ORE, "bat_seonon"),
            Seed("bat_v_flintolg", "Flintolg", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Flint", 1405f, 680f, TradeGoodId.IRON_ORE, "bat_flintolg"),
            Seed("bat_v_rhemtoil", "Rhemtoil", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Rhem", 885f, 685f, TradeGoodId.WOOL, "bat_rhemtoil"),
            Seed("bat_v_cairn", "Cairn", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Cairn", 1065f, 675f, TradeGoodId.GRAIN, "bat_dunglanys"),
            Seed("bat_v_kinn", "Kinn", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Kinn", 965f, 775f, TradeGoodId.IRON_ORE, "bat_dunglanys"),
            Seed("bat_v_ebereth", "Ebereth", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Bran", 1255f, 735f, TradeGoodId.HARDWOOD, "bat_marunath"),
            Seed("bat_v_cantrec", "Cantrec", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Gwyn", 1140f, 835f, TradeGoodId.GRAIN, "bat_marunath"),
            Seed("bat_v_bogbeth", "Bog Beth", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Beth", 1280f, 815f, TradeGoodId.MEAT, "bat_marunath"),
            Seed("bat_v_uthelaim", "Uthelaim", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Uth", 1400f, 830f, TradeGoodId.WOOL, "bat_uthelaim"),
            Seed("bat_v_comer", "Ab Comer", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Com", 910f, 905f, TradeGoodId.HARDWOOD, "bat_ab_comer"),
            Seed("bat_v_carnyx", "Carnyx", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Carn", 1030f, 915f, TradeGoodId.WOOL, "bat_pen_cannoc"),
            Seed("bat_v_gwynd", "Gwynd", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Gwynd", 1095f, 1035f, TradeGoodId.GRAIN, "bat_pen_cannoc"),
            Seed("bat_v_druimmor", "Druimmor", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Muir", 1345f, 925f, TradeGoodId.GRAIN, "bat_druimmor"),
            Seed("bat_v_aster", "Aster", SettlementType.VILLAGE, CultureId.BATTANIA, "fac_battania", "Elder Ast", 1240f, 1040f, TradeGoodId.IRON_ORE, "bat_aster"),

            // =========================================================
            // STYRGJA NORTHMEN (Sturgia - Northern Snows, Fjords & Peninsula)
            // =========================================================
            Seed("sty_revyl", "Revyl", SettlementType.TOWN, CultureId.STYRGJA, "fac_styrgja", "Boyar Vyshka", 785f, 205f, TradeGoodId.FUR),
            Seed("sty_varcheg", "Varcheg", SettlementType.TOWN, CultureId.STYRGJA, "fac_styrgja", "Boyar Olek", 1040f, 255f, TradeGoodId.IRON_ORE),
            Seed("sty_omor", "Omor", SettlementType.TOWN, CultureId.STYRGJA, "fac_styrgja", "Boyar Tovir", 1390f, 290f, TradeGoodId.HARDWOOD),
            Seed("sty_balgard", "Balgard", SettlementType.TOWN, CultureId.STYRGJA, "fac_styrgja", "Grand Prince Raganvad", 1745f, 255f, TradeGoodId.FUR),
            Seed("sty_sibir", "Sibir", SettlementType.TOWN, CultureId.STYRGJA, "fac_styrgja", "Boyar Godun", 2135f, 240f, TradeGoodId.FUR),
            Seed("sty_tyal", "Tyal", SettlementType.TOWN, CultureId.STYRGJA, "fac_styrgja", "Boyar Rolan", 2445f, 305f, TradeGoodId.IRON_ORE),

            // Sturgia Castles
            Seed("sty_takor", "Takor Castle", SettlementType.CASTLE, CultureId.STYRGJA, "fac_styrgja", "Knyaz Lek", 875f, 325f, TradeGoodId.MEAT),
            Seed("sty_nevyansk", "Nevyansk Castle", SettlementType.CASTLE, CultureId.STYRGJA, "fac_styrgja", "Knyaz Simir", 1205f, 235f, TradeGoodId.SALT),
            Seed("sty_ov", "Ov Castle", SettlementType.CASTLE, CultureId.STYRGJA, "fac_styrgja", "Knyaz Mimir", 1425f, 415f, TradeGoodId.HARDWOOD),
            Seed("sty_urikskala", "Urikskala Castle", SettlementType.CASTLE, CultureId.STYRGJA, "fac_styrgja", "Knyaz Vash", 1565f, 260f, TradeGoodId.FUR),
            Seed("sty_mazhadan", "Mazhadan Castle", SettlementType.CASTLE, CultureId.STYRGJA, "fac_styrgja", "Knyaz Kostor", 1770f, 405f, TradeGoodId.HARDWOOD),
            Seed("sty_kranirog", "Kranirog Castle", SettlementType.CASTLE, CultureId.STYRGJA, "fac_styrgja", "Knyaz Yorgi", 1955f, 230f, TradeGoodId.SALT),
            Seed("sty_dinar", "Dinar Castle", SettlementType.CASTLE, CultureId.STYRGJA, "fac_styrgja", "Knyaz Borcha", 2165f, 385f, TradeGoodId.IRON_ORE),
            Seed("sty_vladiv", "Vladiv Castle", SettlementType.CASTLE, CultureId.STYRGJA, "fac_styrgja", "Knyaz Radul", 2315f, 275f, TradeGoodId.FUR),

            // Sturgia Villages
            Seed("sty_v_syrak", "Syrak", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Syr", 715f, 165f, TradeGoodId.FUR, "sty_revyl"),
            Seed("sty_v_karbur", "Karbur", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Kar", 855f, 185f, TradeGoodId.MEAT, "sty_revyl"),
            Seed("sty_v_takor", "Takor", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Tak", 935f, 360f, TradeGoodId.GRAIN, "sty_takor"),
            Seed("sty_v_kvol", "Kvol", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Yrsa", 965f, 240f, TradeGoodId.MEAT, "sty_varcheg"),
            Seed("sty_v_rodob", "Rodob", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Rod", 1085f, 325f, TradeGoodId.IRON_ORE, "sty_varcheg"),
            Seed("sty_v_nevyansk", "Nevyansk", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Nev", 1275f, 220f, TradeGoodId.SALT, "sty_nevyansk"),
            Seed("sty_v_skorin", "Skorin", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Hakon", 1310f, 320f, TradeGoodId.FUR, "sty_omor"),
            Seed("sty_v_kras", "Kras", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Kras", 1470f, 295f, TradeGoodId.HARDWOOD, "sty_omor"),
            Seed("sty_v_ov", "Ov", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Ov", 1355f, 445f, TradeGoodId.HARDWOOD, "sty_ov"),
            Seed("sty_v_urikskala", "Urikskala", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Urik", 1640f, 235f, TradeGoodId.FUR, "sty_urikskala"),
            Seed("sty_v_dvor", "Dvor", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Dvor", 1705f, 325f, TradeGoodId.GRAIN, "sty_balgard"),
            Seed("sty_v_vlad", "Vlad", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Vlad", 1835f, 225f, TradeGoodId.FUR, "sty_balgard"),
            Seed("sty_v_mazhadan", "Mazhadan", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Maz", 1855f, 385f, TradeGoodId.HARDWOOD, "sty_mazhadan"),
            Seed("sty_v_kranirog", "Kranirog", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Kran", 2020f, 210f, TradeGoodId.SALT, "sty_kranirog"),
            Seed("sty_v_zem", "Zem", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Zem", 2060f, 310f, TradeGoodId.FUR, "sty_sibir"),
            Seed("sty_v_tism", "Tism", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Tism", 2215f, 200f, TradeGoodId.MEAT, "sty_sibir"),
            Seed("sty_v_dinar", "Dinar", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Dinar", 2245f, 415f, TradeGoodId.IRON_ORE, "sty_dinar"),
            Seed("sty_v_vladiv", "Vladiv", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Rad", 2365f, 235f, TradeGoodId.FUR, "sty_vladiv"),
            Seed("sty_v_ustak", "Ustak", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Ust", 2520f, 270f, TradeGoodId.IRON_ORE, "sty_tyal"),
            Seed("sty_v_kriv", "Kriv", SettlementType.VILLAGE, CultureId.STYRGJA, "fac_styrgja", "Elder Kriv", 2425f, 380f, TradeGoodId.HARDWOOD, "sty_tyal"),

            // =========================================================
            // AURELIAN EMPIRE (Central Plains, Inland Gulfs & Crossroads)
            // =========================================================
            // Northern Imperial Towns
            Seed("emp_epicrotea", "Epicrotea", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Archon Lucon", 1535f, 540f, TradeGoodId.VELVET),
            Seed("emp_argoron", "Argoron", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Senator Penton", 1715f, 645f, TradeGoodId.GRAIN),
            Seed("emp_diathma", "Diathma", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Archon Tasynor", 1885f, 505f, TradeGoodId.BEER),
            Seed("emp_sanaea", "Sanaea", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Senator Phadon", 2015f, 620f, TradeGoodId.WINE),
            Seed("emp_marathea", "Marathea", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Legate Chason", 2190f, 535f, TradeGoodId.IRON_ORE),
            Seed("emp_amprela", "Amprela", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Archon Oros", 2395f, 565f, TradeGoodId.WOOL),
            // Western Imperial Towns
            Seed("emp_lageta", "Lageta", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Legate Garios", 1135f, 1140f, TradeGoodId.WINE),
            Seed("emp_rhotae", "Rhotae", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Senator Dionicos", 1335f, 975f, TradeGoodId.IRON_ORE),
            Seed("emp_jalmarys", "Jalmarys", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Legate Comnos", 1450f, 1135f, TradeGoodId.GRAIN),
            Seed("emp_ortysia", "Ortysia", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Consul Serandon", 1075f, 1405f, TradeGoodId.VELVET),
            Seed("emp_amitatys", "Amitatys", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Senator Apys", 1585f, 920f, TradeGoodId.GRAIN),
            Seed("emp_zeonica", "Zeonica", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Consul Achios", 1565f, 1320f, TradeGoodId.SALT),
            // Southern Imperial Towns
            Seed("emp_myzea", "Myzea", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Archon Soren", 2155f, 795f, TradeGoodId.GRAIN),
            Seed("emp_syronea", "Syronea", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Senator Erothea", 1895f, 880f, TradeGoodId.WINE),
            Seed("emp_phycaon", "Phycaon", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Legate Temeon", 1845f, 1085f, TradeGoodId.WOOL),
            Seed("emp_poros", "Poros", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Consul Ira", 1745f, 1285f, TradeGoodId.SALT),
            Seed("emp_lycaron", "Lycaron", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Empress Rhagaea", 2045f, 1140f, TradeGoodId.VELVET),
            Seed("emp_onira", "Onira", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Archon Porphyrion", 2305f, 1030f, TradeGoodId.IRON_ORE),
            Seed("emp_vostrum", "Vostrum", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Consul Olekos", 2085f, 1365f, TradeGoodId.SPICES),
            Seed("emp_danustica", "Danustica", SettlementType.TOWN, CultureId.EMPIRE, "fac_empire", "Legate Valla", 2385f, 1295f, TradeGoodId.SILK),

            // Imperial Castles (16)
            Seed("emp_mecalovea", "Mecalovea Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Tynops", 1470f, 730f, TradeGoodId.GRAIN),
            Seed("emp_gersegos", "Gersegos Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Manteos", 1630f, 495f, TradeGoodId.WOOL),
            Seed("emp_ataconia", "Ataconia Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Varos", 1790f, 540f, TradeGoodId.IRON_ORE),
            Seed("emp_verecsand", "Verecsand Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Dorion", 965f, 1220f, TradeGoodId.WINE),
            Seed("emp_hertogea", "Hertogea Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Nicor", 1275f, 1150f, TradeGoodId.GRAIN),
            Seed("emp_garontor", "Garontor Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Zeno", 1220f, 1320f, TradeGoodId.SALT),
            Seed("emp_gaos", "Gaos Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Phasis", 1365f, 1265f, TradeGoodId.WINE),
            Seed("emp_thractorae", "Thractorae Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Coros", 1790f, 760f, TradeGoodId.IRON_ORE),
            Seed("emp_thorios", "Thorios Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Marios", 1710f, 1015f, TradeGoodId.WOOL),
            Seed("emp_rhesos", "Rhesos Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Lycos", 1595f, 1110f, TradeGoodId.GRAIN),
            Seed("emp_calsea", "Calsea Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Pelos", 2095f, 675f, TradeGoodId.BEER),
            Seed("emp_syratos", "Syratos Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Arion", 2290f, 710f, TradeGoodId.IRON_ORE),
            Seed("emp_lavenia", "Lavenia Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Oris", 2310f, 910f, TradeGoodId.GRAIN),
            Seed("emp_morenia", "Morenia Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Caron", 1930f, 1280f, TradeGoodId.WINE),
            Seed("emp_jogurys", "Jogurys Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Tychon", 2230f, 1170f, TradeGoodId.WOOL),
            Seed("emp_odrysa", "Odrysa Castle", SettlementType.CASTLE, CultureId.EMPIRE, "fac_empire", "Legate Patrys", 2515f, 1185f, TradeGoodId.SALT),

            // Imperial Villages
            Seed("emp_v_epicrotea1", "Attis", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Attis", 1465f, 565f, TradeGoodId.GRAIN, "emp_epicrotea"),
            Seed("emp_v_epicrotea2", "Zac", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Zac", 1565f, 610f, TradeGoodId.VELVET, "emp_epicrotea"),
            Seed("emp_v_gersegos", "Gersegos", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Gers", 1685f, 460f, TradeGoodId.WOOL, "emp_gersegos"),
            Seed("emp_v_argoron1", "Thapsos", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Thap", 1665f, 700f, TradeGoodId.GRAIN, "emp_argoron"),
            Seed("emp_v_argoron2", "Kalyx", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Kalyx", 1775f, 665f, TradeGoodId.WINE, "emp_argoron"),
            Seed("emp_v_ataconia", "Ataconia", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Atac", 1825f, 595f, TradeGoodId.IRON_ORE, "emp_ataconia"),
            Seed("emp_v_diathma1", "Echeion", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Ech", 1875f, 435f, TradeGoodId.SALT, "emp_diathma"),
            Seed("emp_v_diathma2", "Phaea", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Phaea", 1965f, 520f, TradeGoodId.BEER, "emp_diathma"),
            Seed("emp_v_sanaea1", "Sestadaim", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Sesta", 1955f, 680f, TradeGoodId.WINE, "emp_sanaea"),
            Seed("emp_v_calsea", "Calsea", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Calsea", 2150f, 645f, TradeGoodId.GRAIN, "emp_calsea"),
            Seed("emp_v_marathea1", "Laven", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Lav", 2145f, 480f, TradeGoodId.IRON_ORE, "emp_marathea"),
            Seed("emp_v_marathea2", "Pelion", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Pel", 2265f, 560f, TradeGoodId.GRAIN, "emp_marathea"),
            Seed("emp_v_amprela1", "Tyrus", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Tyrus", 2365f, 495f, TradeGoodId.WOOL, "emp_amprela"),
            Seed("emp_v_amprela2", "Choros", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Choros", 2460f, 600f, TradeGoodId.MEAT, "emp_amprela"),
            Seed("emp_v_mecalovea", "Mecalovea", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Livia", 1500f, 795f, TradeGoodId.WINE, "emp_mecalovea"),
            Seed("emp_v_thractorae", "Thractorae", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Thrac", 1845f, 795f, TradeGoodId.IRON_ORE, "emp_thractorae"),
            Seed("emp_v_myzea1", "Corenia", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Coren", 2085f, 825f, TradeGoodId.GRAIN, "emp_myzea"),
            Seed("emp_v_syratos", "Syratos", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Syrat", 2350f, 745f, TradeGoodId.IRON_ORE, "emp_syratos"),
            Seed("emp_v_rhotae1", "Poria", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Poria", 1270f, 1020f, TradeGoodId.GRAIN, "emp_rhotae"),
            Seed("emp_v_rhotae2", "Geron", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Geron", 1390f, 925f, TradeGoodId.IRON_ORE, "emp_rhotae"),
            Seed("emp_v_amitatys1", "Veld", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Veld", 1630f, 855f, TradeGoodId.GRAIN, "emp_amitatys"),
            Seed("emp_v_syronea1", "Oron", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Cassius", 1955f, 930f, TradeGoodId.WINE, "emp_syronea"),
            Seed("emp_v_lavenia", "Lavenia", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Laven", 2375f, 920f, TradeGoodId.GRAIN, "emp_lavenia"),
            Seed("emp_v_verecsand", "Verecsand", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Ver", 920f, 1170f, TradeGoodId.WINE, "emp_verecsand"),
            Seed("emp_v_lageta1", "Aten", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Aten", 1075f, 1190f, TradeGoodId.WINE, "emp_lageta"),
            Seed("emp_v_lageta2", "Dros", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Dros", 1195f, 1095f, TradeGoodId.GRAIN, "emp_lageta"),
            Seed("emp_v_hertogea", "Hertogea", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Hert", 1315f, 1195f, TradeGoodId.GRAIN, "emp_hertogea"),
            Seed("emp_v_jalmarys1", "Vasil", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Vasil", 1485f, 1065f, TradeGoodId.GRAIN, "emp_jalmarys"),
            Seed("emp_v_rhesos", "Rhesos", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Rhes", 1640f, 1165f, TradeGoodId.GRAIN, "emp_rhesos"),
            Seed("emp_v_thorios", "Thorios", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Thor", 1765f, 980f, TradeGoodId.WOOL, "emp_thorios"),
            Seed("emp_v_phycaon1", "Meles", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Meles", 1895f, 1140f, TradeGoodId.WOOL, "emp_phycaon"),
            Seed("emp_v_lycaron1", "Alis", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Alis", 2095f, 1085f, TradeGoodId.VELVET, "emp_lycaron"),
            Seed("emp_v_onira1", "Melion", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Titus", 2245f, 975f, TradeGoodId.WOOL, "emp_onira"),
            Seed("emp_v_onira2", "Kall", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Kall", 2385f, 1055f, TradeGoodId.IRON_ORE, "emp_onira"),
            Seed("emp_v_ortysia1", "Tebea", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Tebea", 1010f, 1370f, TradeGoodId.VELVET, "emp_ortysia"),
            Seed("emp_v_ortysia2", "Nym", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Nym", 1135f, 1440f, TradeGoodId.SALT, "emp_ortysia"),
            Seed("emp_v_garontor", "Garontor", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Gar", 1255f, 1375f, TradeGoodId.SALT, "emp_garontor"),
            Seed("emp_v_gaos", "Gaos", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Gaos", 1425f, 1295f, TradeGoodId.WINE, "emp_gaos"),
            Seed("emp_v_zeonica1", "Cherson", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Cher", 1525f, 1385f, TradeGoodId.SALT, "emp_zeonica"),
            Seed("emp_v_poros1", "Kyr", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Kyr", 1790f, 1345f, TradeGoodId.SALT, "emp_poros"),
            Seed("emp_v_morenia", "Morenia", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Mor", 1980f, 1230f, TradeGoodId.WINE, "emp_morenia"),
            Seed("emp_v_vostrum1", "Parn", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Parn", 2135f, 1420f, TradeGoodId.SPICES, "emp_vostrum"),
            Seed("emp_v_jogurys", "Jogurys", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Jog", 2270f, 1225f, TradeGoodId.WOOL, "emp_jogurys"),
            Seed("emp_v_danustica1", "Lacon", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Lac", 2435f, 1355f, TradeGoodId.SILK, "emp_danustica"),
            Seed("emp_v_odrysa", "Odrysa", SettlementType.VILLAGE, CultureId.EMPIRE, "fac_empire", "Elder Odrys", 2565f, 1235f, TradeGoodId.SALT, "emp_odrysa"),

            // =========================================================
            // KHUZAAR KHANATE (Khuzait - Eastern Steppes & Steppe Sea)
            // =========================================================
            Seed("khu_baltakhand", "Baltakhand", SettlementType.TOWN, CultureId.KHUZAAR, "fac_khuzaar", "Noyan Solun", 2860f, 385f, TradeGoodId.FUR),
            Seed("khu_makeb", "Makeb", SettlementType.TOWN, CultureId.KHUZAAR, "fac_khuzaar", "Monchug Khan", 2625f, 545f, TradeGoodId.SILK),
            Seed("khu_chaikand", "Chaikand", SettlementType.TOWN, CultureId.KHUZAAR, "fac_khuzaar", "Noyan Mesui", 3045f, 645f, TradeGoodId.SALT),
            Seed("khu_akkalat", "Akkalat", SettlementType.TOWN, CultureId.KHUZAAR, "fac_khuzaar", "Noyan Hurunag", 2685f, 825f, TradeGoodId.WOOL),
            Seed("khu_ortongard", "Ortongard", SettlementType.TOWN, CultureId.KHUZAAR, "fac_khuzaar", "Noyan Tulag", 3165f, 895f, TradeGoodId.SILK),
            Seed("khu_odokh", "Odokh", SettlementType.TOWN, CultureId.KHUZAAR, "fac_khuzaar", "Noyan Bagai", 2785f, 1085f, TradeGoodId.MEAT),

            // Khuzait Castles
            Seed("khu_tepes", "Tepes Castle", SettlementType.CASTLE, CultureId.KHUZAAR, "fac_khuzaar", "Baghatur Esen", 2690f, 335f, TradeGoodId.MEAT),
            Seed("khu_kaysar", "Kaysar Castle", SettlementType.CASTLE, CultureId.KHUZAAR, "fac_khuzaar", "Baghatur Chagan", 2545f, 455f, TradeGoodId.WOOL),
            Seed("khu_uqba", "Uqba Castle", SettlementType.CASTLE, CultureId.KHUZAAR, "fac_khuzaar", "Baghatur Temuj", 3180f, 495f, TradeGoodId.SALT),
            Seed("khu_erzenur", "Erzenur Castle", SettlementType.CASTLE, CultureId.KHUZAAR, "fac_khuzaar", "Baghatur Aljin", 2865f, 695f, TradeGoodId.MEAT),
            Seed("khu_simira", "Simira Castle", SettlementType.CASTLE, CultureId.KHUZAAR, "fac_khuzaar", "Baghatur Kuyuk", 2565f, 945f, TradeGoodId.WOOL),
            Seed("khu_usek", "Usek Castle", SettlementType.CASTLE, CultureId.KHUZAAR, "fac_khuzaar", "Baghatur Ilken", 2965f, 980f, TradeGoodId.SILK),
            Seed("khu_khashar", "Khashar Castle", SettlementType.CASTLE, CultureId.KHUZAAR, "fac_khuzaar", "Baghatur Torgut", 3010f, 1185f, TradeGoodId.GRAIN),

            // Khuzait Villages
            Seed("khu_v_tepes", "Tepes", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Borte", 2745f, 285f, TradeGoodId.MEAT, "khu_tepes"),
            Seed("khu_v_baltakhand1", "Urik", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Urik", 2925f, 325f, TradeGoodId.FUR, "khu_baltakhand"),
            Seed("khu_v_baltakhand2", "Khul", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Khul", 2820f, 455f, TradeGoodId.MEAT, "khu_baltakhand"),
            Seed("khu_v_kaysar", "Kaysar", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Kay", 2585f, 405f, TradeGoodId.WOOL, "khu_kaysar"),
            Seed("khu_v_makeb1", "Karakh", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Subotai", 2675f, 610f, TradeGoodId.SILK, "khu_makeb"),
            Seed("khu_v_makeb2", "Alag", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Alag", 2560f, 615f, TradeGoodId.GRAIN, "khu_makeb"),
            Seed("khu_v_uqba", "Uqba", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Uqba", 3230f, 435f, TradeGoodId.SALT, "khu_uqba"),
            Seed("khu_v_chaikand1", "Chai", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Chai", 3105f, 590f, TradeGoodId.SILK, "khu_chaikand"),
            Seed("khu_v_chaikand2", "Noy", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Noy", 2990f, 705f, TradeGoodId.SALT, "khu_chaikand"),
            Seed("khu_v_erzenur", "Erzenur", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Erz", 2895f, 760f, TradeGoodId.MEAT, "khu_erzenur"),
            Seed("khu_v_akkalat1", "Akka", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Akka", 2740f, 770f, TradeGoodId.WOOL, "khu_akkalat"),
            Seed("khu_v_akkalat2", "Turg", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Turg", 2645f, 885f, TradeGoodId.GRAIN, "khu_akkalat"),
            Seed("khu_v_simira", "Simira", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Sim", 2515f, 995f, TradeGoodId.WOOL, "khu_simira"),
            Seed("khu_v_ortongard1", "Orton", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Ort", 3230f, 845f, TradeGoodId.SILK, "khu_ortongard"),
            Seed("khu_v_ortongard2", "Sar", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Sar", 3125f, 955f, TradeGoodId.MEAT, "khu_ortongard"),
            Seed("khu_v_usek", "Usek", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Usek", 2920f, 1030f, TradeGoodId.SILK, "khu_usek"),
            Seed("khu_v_odokh1", "Sube", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Sube", 2740f, 1140f, TradeGoodId.MEAT, "khu_odokh"),
            Seed("khu_v_odokh2", "Mung", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Mung", 2850f, 1140f, TradeGoodId.GRAIN, "khu_odokh"),
            Seed("khu_v_khashar", "Khashar", SettlementType.VILLAGE, CultureId.KHUZAAR, "fac_khuzaar", "Elder Khash", 3060f, 1235f, TradeGoodId.GRAIN, "khu_khashar"),

            // =========================================================
            // ASARAI SULTANATE (Aserai - Southern Coast & Nahasa Desert)
            // =========================================================
            Seed("asa_quyazz", "Quyaz", SettlementType.TOWN, CultureId.ASARAI, "fac_asarai", "Sultan Unqid", 1145f, 1815f, TradeGoodId.SPICES),
            Seed("asa_sanala", "Sanala", SettlementType.TOWN, CultureId.ASARAI, "fac_asarai", "Emir Nuwas", 1695f, 1825f, TradeGoodId.SALT),
            Seed("asa_askar", "Askar", SettlementType.TOWN, CultureId.ASARAI, "fac_asarai", "Emir Adram", 1885f, 2060f, TradeGoodId.SPICES),
            Seed("asa_hubyar", "Hubyar", SettlementType.TOWN, CultureId.ASARAI, "fac_asarai", "Emir Tais", 2295f, 1945f, TradeGoodId.IRON_ORE),
            Seed("asa_iyakis", "Iyakis", SettlementType.TOWN, CultureId.ASARAI, "fac_asarai", "Emir Haqim", 2445f, 1745f, TradeGoodId.SILK),
            Seed("asa_razih", "Razih", SettlementType.TOWN, CultureId.ASARAI, "fac_asarai", "Emir Ayyam", 2725f, 1665f, TradeGoodId.SPICES),
            Seed("asa_husn_fulq", "Husn Fulq", SettlementType.TOWN, CultureId.ASARAI, "fac_asarai", "Emir Suran", 2925f, 1445f, TradeGoodId.IRON_ORE),

            // Aserai Castles
            Seed("asa_shibal_zumr", "Shibal Zumr Castle", SettlementType.CASTLE, CultureId.ASARAI, "fac_asarai", "Sheikh Uqais", 915f, 1845f, TradeGoodId.SALT),
            Seed("asa_tubilis", "Tubilis Castle", SettlementType.CASTLE, CultureId.ASARAI, "fac_asarai", "Sheikh Rukan", 1015f, 1695f, TradeGoodId.SPICES),
            Seed("asa_saqqa", "Saqqa Castle", SettlementType.CASTLE, CultureId.ASARAI, "fac_asarai", "Sheikh Talas", 1425f, 1805f, TradeGoodId.GRAIN),
            Seed("asa_medeni", "Medeni Castle", SettlementType.CASTLE, CultureId.ASARAI, "fac_asarai", "Sheikh Karim", 1485f, 2045f, TradeGoodId.GRAIN),
            Seed("asa_tamnuh", "Tamnuh Castle", SettlementType.CASTLE, CultureId.ASARAI, "fac_asarai", "Sheikh Munir", 2015f, 1805f, TradeGoodId.SPICES),
            Seed("asa_barihal", "Barihal Castle", SettlementType.CASTLE, CultureId.ASARAI, "fac_asarai", "Sheikh Dawud", 2125f, 2090f, TradeGoodId.IRON_ORE),
            Seed("asa_ain_baliq", "Ain Baliq Castle", SettlementType.CASTLE, CultureId.ASARAI, "fac_asarai", "Sheikh Ziyad", 2585f, 1865f, TradeGoodId.SALT),
            Seed("asa_jamayeh", "Jamayeh Castle", SettlementType.CASTLE, CultureId.ASARAI, "fac_asarai", "Sheikh Qusay", 2945f, 1685f, TradeGoodId.SPICES),

            // Aserai Villages
            Seed("asa_v_shibal", "Shibal Zumr", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Shib", 855f, 1885f, TradeGoodId.SALT, "asa_shibal_zumr"),
            Seed("asa_v_tubilis", "Tubilis", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Tub", 970f, 1745f, TradeGoodId.SPICES, "asa_tubilis"),
            Seed("asa_v_quyazz1", "Qas", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Tariq", 1185f, 1875f, TradeGoodId.SPICES, "asa_quyazz"),
            Seed("asa_v_quyazz2", "Zay", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Zay", 1250f, 1790f, TradeGoodId.GRAIN, "asa_quyazz"),
            Seed("asa_v_saqqa", "Saqqa", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Saq", 1470f, 1860f, TradeGoodId.GRAIN, "asa_saqqa"),
            Seed("asa_v_medeni", "Medeni", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Med", 1550f, 2095f, TradeGoodId.GRAIN, "asa_medeni"),
            Seed("asa_v_sanala1", "Oasis", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Nadia", 1650f, 1890f, TradeGoodId.SALT, "asa_sanala"),
            Seed("asa_v_sanala2", "Riha", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Riha", 1770f, 1875f, TradeGoodId.GRAIN, "asa_sanala"),
            Seed("asa_v_askar1", "Nahr", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Nahr", 1825f, 2115f, TradeGoodId.SPICES, "asa_askar"),
            Seed("asa_v_askar2", "Wadi", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Wadi", 1965f, 2095f, TradeGoodId.WOOL, "asa_askar"),
            Seed("asa_v_tamnuh", "Tamnuh", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Tamnuh", 2060f, 1865f, TradeGoodId.SPICES, "asa_tamnuh"),
            Seed("asa_v_barihal", "Barihal", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Bari", 2180f, 2135f, TradeGoodId.IRON_ORE, "asa_barihal"),
            Seed("asa_v_hubyar1", "Shama", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Shama", 2245f, 1995f, TradeGoodId.IRON_ORE, "asa_hubyar"),
            Seed("asa_v_hubyar2", "Qat", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Qat", 2365f, 1985f, TradeGoodId.GRAIN, "asa_hubyar"),
            Seed("asa_v_iyakis1", "Saf", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Saf", 2405f, 1805f, TradeGoodId.SILK, "asa_iyakis"),
            Seed("asa_v_ainbaliq", "Ain Baliq", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Baliq", 2645f, 1905f, TradeGoodId.SALT, "asa_ain_baliq"),
            Seed("asa_v_razih1", "Har", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Har", 2775f, 1720f, TradeGoodId.SPICES, "asa_razih"),
            Seed("asa_v_husn1", "Fulq", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Fulq", 2875f, 1505f, TradeGoodId.IRON_ORE, "asa_husn_fulq"),
            Seed("asa_v_husn2", "Tariq", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Malik", 2995f, 1495f, TradeGoodId.GRAIN, "asa_husn_fulq"),
            Seed("asa_v_jamayeh", "Jamayeh", SettlementType.VILLAGE, CultureId.ASARAI, "fac_asarai", "Elder Jam", 2990f, 1740f, TradeGoodId.SPICES, "asa_jamayeh")
        )

        return seeds.map { seed ->
            val prosperity = when (seed.type) {
                SettlementType.TOWN -> 4400 + Random.nextInt(1700)
                SettlementType.CASTLE -> 1900 + Random.nextInt(650)
                SettlementType.VILLAGE -> 950 + Random.nextInt(450)
            }
            val garrison = when (seed.type) {
                SettlementType.TOWN -> buildGarrison(seed.culture, 78)
                SettlementType.CASTLE -> buildGarrison(seed.culture, 54)
                SettlementType.VILLAGE -> listOf(PartyTroopStack(starterRecruitFor(seed.culture), 14))
            }
            val market = buildMarket(seed.culture, seed.good)
            val tavernCompanions = if (seed.type == SettlementType.TOWN) {
                companions.filter { it.homeTownId == seed.id }.map { it.id }
            } else emptyList()
            val tavernMercs = if (seed.type == SettlementType.TOWN) {
                listOf(PartyTroopStack("merc_sellsword", 5 + Random.nextInt(5)))
            } else emptyList()
            val baseRecruit = starterRecruitFor(seed.culture)
            val nobleRecruit = WorldCatalog.nobleRecruitFor(seed.culture)
            val tier2Regional = WorldCatalog.troops[baseRecruit]?.upgradeOptions?.firstOrNull()
            val isCastleBoundVillage = seed.type == SettlementType.VILLAGE && seed.boundTown?.let { bId ->
                seeds.firstOrNull { it.id == bId }?.type == SettlementType.CASTLE
            } == true
            val recruitPool = buildMap<String, Int> {
                put(baseRecruit, 5 + Random.nextInt(6))
                if (tier2Regional != null && seed.type != SettlementType.VILLAGE) {
                    put(tier2Regional, 2 + Random.nextInt(3))
                }
                if (seed.type == SettlementType.CASTLE || isCastleBoundVillage || (seed.type == SettlementType.TOWN && prosperity >= 5000)) {
                    put(nobleRecruit, 2 + Random.nextInt(3))
                }
            }

            val workshops = if (seed.type == SettlementType.TOWN) {
                SmithingAndWorkshopCatalog.buildInitialTownWorkshops(seed.id, seed.name, seed.culture, seed.good)
            } else emptyList()

            Settlement(
                id = seed.id,
                name = seed.name,
                type = seed.type,
                culture = seed.culture,
                factionId = seed.factionId,
                ownerName = seed.owner,
                x = seed.x,
                y = seed.y,
                prosperity = prosperity,
                loyalty = 65 + Random.nextInt(20),
                militia = when (seed.type) {
                    SettlementType.TOWN -> 45
                    SettlementType.CASTLE -> 30
                    SettlementType.VILLAGE -> 14
                },
                garrison = garrison,
                market = market,
                boundTownId = seed.boundTown,
                primaryGoodId = seed.good,
                wallLevel = if (seed.type == SettlementType.TOWN) 2 else 1,
                recruitPool = recruitPool,
                tavernCompanionIds = tavernCompanions,
                tavernMercenaries = tavernMercs,
                workshops = workshops
            )
        }
    }
}
