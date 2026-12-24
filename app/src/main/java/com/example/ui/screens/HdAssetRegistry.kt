package com.example.ui.screens

import com.example.R
import com.example.model.BannerSigil
import com.example.model.CultureId
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Central HD painted artwork registry.
 * Guarantees:
 * - Zero low-poly placeholders for portraits, crests, sigils, logos, or scene banners.
 * - Distinct HD shield crests for all 8 kingdoms + blank filigree frame for custom player banners.
 * - Deterministic, collision-free unique HD oil-painted portrait allocation across all
 *   40 named nobles and every procedurally generated NPC (up to 36 male + 27 female distinct faces).
 */
object HdAssetRegistry {

    val malePortraits: IntArray = intArrayOf(
        R.drawable.img_portrait_m_00, // 00: Empire elder emperor
        R.drawable.img_portrait_m_01, // 01: Empire scarred general
        R.drawable.img_portrait_m_02, // 02: Empire young patrician
        R.drawable.img_portrait_m_03, // 03: Vlandia feudal king
        R.drawable.img_portrait_m_04, // 04: Vlandia young squire
        R.drawable.img_portrait_m_05, // 05: Vlandia veteran baron
        R.drawable.img_portrait_m_06, // 06: Grey-haired chancellor
        R.drawable.img_portrait_m_07, // 07: Battania red-bearded chieftain
        R.drawable.img_portrait_m_08, // 08: Battania young archer
        R.drawable.img_portrait_m_09, // 09: Sturgia grand prince
        R.drawable.img_portrait_m_10, // 10: Sturgia scarred warlord
        R.drawable.img_portrait_m_11, // 11: Sturgia young boyar
        R.drawable.img_portrait_m_12, // 12: Khuzait khan
        R.drawable.img_portrait_m_13, // 13: Khuzait young horse-archer
        R.drawable.img_portrait_m_14, // 14: Khuzait veteran darkhan
        R.drawable.img_portrait_m_15, // 15: Aserai sultan
        R.drawable.img_portrait_m_16, // 16: Aserai young prince
        R.drawable.img_portrait_m_17, // 17: Aserai elder emir
        R.drawable.img_portrait_m_18, // 18: Dark knight
        R.drawable.img_portrait_m_19, // 19: Blacksmith
        R.drawable.img_portrait_m_20, // 20: Hooded spymaster
        R.drawable.img_portrait_m_21, // 21: Eyepatch mercenary
        R.drawable.img_portrait_m_22, // 22: Scholar-physician
        R.drawable.img_portrait_m_23, // 23: Jolly merchant
        R.drawable.img_portrait_m_24, // 24: Battania scarred warrior
        R.drawable.img_portrait_m_25, // 25: Aserai bronze lancer
        R.drawable.img_portrait_m_26, // 26: Khuzait wolf-hood tracker
        R.drawable.img_portrait_m_27, // 27: Empire senator
        R.drawable.img_portrait_m_28, // 28: Tavern innkeeper
        R.drawable.img_portrait_m_29, // 29: Sturgia berserker
        R.drawable.img_portrait_m_30, // 30: Aserai caravan master
        R.drawable.img_portrait_m_31, // 31: Vlandia paladin captain
        R.drawable.img_portrait_m_32, // 32: Khuzait elder shaman
        R.drawable.img_portrait_m_33, // 33: Crossbow sergeant
        R.drawable.img_portrait_m_34, // 34: Royal herald knight
        R.drawable.img_portrait_m_35  // 35: Battania clan elder
    )

    val femalePortraits: IntArray = intArrayOf(
        R.drawable.img_portrait_f_00, // 00: Empire Empress Rhagaea
        R.drawable.img_portrait_f_01, // 01: Empire young princess Ira
        R.drawable.img_portrait_f_02, // 02: Vlandia blonde noblewoman
        R.drawable.img_portrait_f_03, // 03: Vlandia shield-lady
        R.drawable.img_portrait_f_04, // 04: Older matron in wimple
        R.drawable.img_portrait_f_05, // 05: Battania copper-red warrior maiden
        R.drawable.img_portrait_f_06, // 06: Dark-haired heiress
        R.drawable.img_portrait_f_07, // 07: Stern patrician
        R.drawable.img_portrait_f_08, // 08: Battania freckled ranger
        R.drawable.img_portrait_f_09, // 09: Sturgia ash-blonde shieldmaiden
        R.drawable.img_portrait_f_10, // 10: Sturgia northern princess
        R.drawable.img_portrait_f_11, // 11: Sturgia auburn warrior
        R.drawable.img_portrait_f_12, // 12: Khuzait noble khana
        R.drawable.img_portrait_f_13, // 13: Khuzait young archer princess
        R.drawable.img_portrait_f_14, // 14: Khuzait elder matriarch
        R.drawable.img_portrait_f_15, // 15: Aserai desert princess
        R.drawable.img_portrait_f_16, // 16: Aserai merchant lady
        R.drawable.img_portrait_f_17, // 17: Aserai blue-veil scholar
        R.drawable.img_portrait_f_18, // 18: Scarred mercenary
        R.drawable.img_portrait_f_19, // 19: Tavern innkeeper woman
        R.drawable.img_portrait_f_20, // 20: Herbalist healer
        R.drawable.img_portrait_f_21, // 21: Bowyer scout
        R.drawable.img_portrait_f_22, // 22: Older duchess
        R.drawable.img_portrait_f_23, // 23: Strawberry-blonde debutante
        R.drawable.img_portrait_f_24, // 24: Aserai desert warrior
        R.drawable.img_portrait_f_25, // 25: Sturgia furrier artisan
        R.drawable.img_portrait_f_26  // 26: Khuzait steppe courier
    )

    // Curated unique face bindings for all 40 named nobles (23 male, 17 female).
    // Pre-reserved on init so procedural NPCs can never duplicate a noble's portrait.
    private val curatedMaleNobles: Map<String, Int> = mapOf(
        // Southern Empire (2 male)
        "nob_fac_empire_lord2" to 2,
        "nob_fac_empire_lord3" to 27,
        // Northern Empire (3 male)
        "nob_fac_north_empire_ruler" to 0,
        "nob_fac_north_empire_lord2" to 6,
        "nob_fac_north_empire_lord3" to 22,
        // Western Empire (3 male)
        "nob_fac_west_empire_ruler" to 1,
        "nob_fac_west_empire_lord2" to 18,
        "nob_fac_west_empire_lord3" to 21,
        // Vlandir (3 male)
        "nob_fac_vlandir_ruler" to 3,
        "nob_fac_vlandir_lord2" to 5,
        "nob_fac_vlandir_lord3" to 31,
        // Styrgja (3 male)
        "nob_fac_styrgja_ruler" to 9,
        "nob_fac_styrgja_lord2" to 10,
        "nob_fac_styrgja_lord3" to 29,
        // Khuzaar (3 male)
        "nob_fac_khuzaar_ruler" to 12,
        "nob_fac_khuzaar_lord2" to 14,
        "nob_fac_khuzaar_lord3" to 26,
        // Aserai (3 male)
        "nob_fac_asarai_ruler" to 15,
        "nob_fac_asarai_lord2" to 17,
        "nob_fac_asarai_lord3" to 25,
        // Battania (3 male)
        "nob_fac_battania_ruler" to 7,
        "nob_fac_battania_lord2" to 24,
        "nob_fac_battania_lord3" to 35
    )

    private val curatedFemaleNobles: Map<String, Int> = mapOf(
        // Southern Empire (3 female)
        "nob_fac_empire_ruler" to 0,
        "nob_fac_empire_scion1" to 1,
        "nob_fac_empire_scion2" to 7,
        // Northern Empire (2 female)
        "nob_fac_north_empire_scion1" to 6,
        "nob_fac_north_empire_scion2" to 22,
        // Western Empire (2 female)
        "nob_fac_west_empire_scion1" to 18,
        "nob_fac_west_empire_scion2" to 4,
        // Vlandir (2 female)
        "nob_fac_vlandir_scion1" to 2,
        "nob_fac_vlandir_scion2" to 3,
        // Styrgja (2 female)
        "nob_fac_styrgja_scion1" to 9,
        "nob_fac_styrgja_scion2" to 10,
        // Khuzaar (2 female)
        "nob_fac_khuzaar_scion1" to 12,
        "nob_fac_khuzaar_scion2" to 13,
        // Aserai (2 female)
        "nob_fac_asarai_scion1" to 15,
        "nob_fac_asarai_scion2" to 16,
        // Battania (2 female)
        "nob_fac_battania_scion1" to 5,
        "nob_fac_battania_scion2" to 8
    )

    // Remaining unreserved portrait pools prioritized per culture for procedural NPCs & hero
    private val cultureMalePriority: Map<CultureId, IntArray> = mapOf(
        CultureId.EMPIRE to intArrayOf(33, 20, 23, 19, 28, 4, 16, 11, 8, 13, 30, 34, 32),
        CultureId.VLANDIR to intArrayOf(4, 33, 23, 19, 28, 20, 11, 8, 13, 16, 30, 34, 32),
        CultureId.STYRGJA to intArrayOf(11, 19, 28, 33, 20, 23, 4, 8, 13, 16, 30, 34, 32),
        CultureId.KHUZAAR to intArrayOf(13, 20, 28, 23, 19, 30, 16, 33, 4, 8, 11, 34, 32),
        CultureId.ASARAI to intArrayOf(16, 30, 23, 28, 20, 19, 13, 33, 4, 8, 11, 34, 32),
        CultureId.BATTANIA to intArrayOf(8, 19, 28, 33, 23, 20, 11, 4, 13, 16, 30, 34, 32)
    )

    private val cultureFemalePriority: Map<CultureId, IntArray> = mapOf(
        CultureId.EMPIRE to intArrayOf(23, 20, 19, 21, 11, 14, 17, 24, 25, 26),
        CultureId.VLANDIR to intArrayOf(23, 19, 20, 21, 11, 17, 25, 14, 24, 26),
        CultureId.STYRGJA to intArrayOf(11, 25, 19, 20, 21, 23, 14, 17, 24, 26),
        CultureId.KHUZAAR to intArrayOf(14, 26, 21, 19, 20, 17, 24, 25, 11, 23),
        CultureId.ASARAI to intArrayOf(17, 24, 19, 20, 21, 23, 14, 26, 11, 25),
        CultureId.BATTANIA to intArrayOf(21, 20, 19, 11, 23, 25, 14, 17, 24, 26)
    )

    private val maleAllocations = ConcurrentHashMap<String, Int>()
    private val femaleAllocations = ConcurrentHashMap<String, Int>()
    private val maleNameAliases = ConcurrentHashMap<String, String>()
    private val femaleNameAliases = ConcurrentHashMap<String, String>()
    private val usedMaleIndices = mutableSetOf<Int>()
    private val usedFemaleIndices = mutableSetOf<Int>()
    private val allocLock = Any()

    init {
        curatedMaleNobles.forEach { (id, idx) ->
            maleAllocations[id] = idx
            usedMaleIndices.add(idx)
        }
        curatedFemaleNobles.forEach { (id, idx) ->
            femaleAllocations[id] = idx
            usedFemaleIndices.add(idx)
        }
    }

    /** Links a noble's display name to their noble ID so spouse/marriage dialogs reuse their exact face. */
    fun registerNobleAlias(name: String, nobleId: String, isFemale: Boolean) {
        val cleanName = name.trim().lowercase()
        if (cleanName.isNotEmpty()) {
            if (isFemale) femaleNameAliases[cleanName] = nobleId else maleNameAliases[cleanName] = nobleId
        }
    }

    // 4-stage age progression [Young <=32, Prime 33..47, Veteran 48..60, Elder 61+]
    private val protagonistMaleByAge: Map<CultureId, IntArray> = mapOf(
        CultureId.EMPIRE to intArrayOf(2, 1, 34, 0),
        CultureId.VLANDIR to intArrayOf(4, 31, 5, 6),
        CultureId.STYRGJA to intArrayOf(11, 10, 29, 9),
        CultureId.KHUZAAR to intArrayOf(13, 12, 14, 32),
        CultureId.ASARAI to intArrayOf(16, 30, 15, 17),
        CultureId.BATTANIA to intArrayOf(8, 24, 7, 35)
    )

    private val protagonistFemaleByAge: Map<CultureId, IntArray> = mapOf(
        CultureId.EMPIRE to intArrayOf(1, 0, 7, 4),
        CultureId.VLANDIR to intArrayOf(23, 2, 19, 22),
        CultureId.STYRGJA to intArrayOf(9, 25, 10, 20),
        CultureId.KHUZAAR to intArrayOf(13, 12, 12, 14),
        CultureId.ASARAI to intArrayOf(15, 24, 16, 4),
        CultureId.BATTANIA to intArrayOf(5, 8, 19, 20)
    )

    /**
     * Resolves the protagonist's HD portrait according to culture, gender, and current age
     * so young heroes start youthful and visibly mature into prime, veteran, and elder stages.
     */
    fun resolveProtagonistPortraitResId(
        culture: CultureId,
        isFemale: Boolean,
        age: Int
    ): Int {
        val stage = when {
            age <= 32 -> 0
            age <= 47 -> 1
            age <= 60 -> 2
            else -> 3
        }
        val pool = if (isFemale) femalePortraits else malePortraits
        val stages = (if (isFemale) protagonistFemaleByAge[culture] else protagonistMaleByAge[culture])
            ?: return pool[0]
        return pool[stages[stage].coerceIn(0, pool.lastIndex)]
    }

    /**
     * Resolves a unique, high-definition oil-painted portrait drawable for any noble or NPC.
     * Identical keys always return the same portrait; distinct keys receive distinct portraits
     * until the entire gender pool (36 male / 27 female) is exhausted.
     */
    fun resolvePortraitResId(
        uniqueKey: String,
        culture: CultureId,
        isFemale: Boolean,
        seed: Int = 0
    ): Int {
        val pool = if (isFemale) femalePortraits else malePortraits
        val map = if (isFemale) femaleAllocations else maleAllocations
        val aliases = if (isFemale) femaleNameAliases else maleNameAliases

        // Direct ID lookup (all 40 named nobles & previously allocated NPCs)
        map[uniqueKey]?.let { return pool[it] }

        // Check if this key begins with a known noble name (e.g., "Ira|EMPIRE|F|...")
        val candidateName = uniqueKey.substringBefore('|').trim().lowercase()
        aliases[candidateName]?.let { nobleId ->
            map[nobleId]?.let { return pool[it] }
        }

        synchronized(allocLock) {
            map[uniqueKey]?.let { return pool[it] }
            aliases[candidateName]?.let { nobleId ->
                map[nobleId]?.let { return pool[it] }
            }

            val used = if (isFemale) usedFemaleIndices else usedMaleIndices
            val priority = (if (isFemale) cultureFemalePriority[culture] else cultureMalePriority[culture])
                ?: IntArray(pool.size) { it }

            // 1. First pick an unreserved portrait matching culture preference
            val chosenPriority = priority.firstOrNull { it !in used }
            // 2. Otherwise pick any unreserved portrait in the entire gender pool
            val chosenIdx = chosenPriority
                ?: (0 until pool.size).firstOrNull { it !in used }
                // 3. Last-resort deterministic fallback only after all 36M / 27F unique faces are used
                ?: abs(uniqueKey.hashCode() xor seed) % pool.size

            used.add(chosenIdx)
            map[uniqueKey] = chosenIdx
            return pool[chosenIdx]
        }
    }

    /** Returns the HD embossed kingdom shield PNG if this matches a major realm, else null. */
    fun factionShieldResOrNull(factionId: String?): Int? = when (factionId) {
        "fac_empire" -> R.drawable.img_crest_empire_south
        "fac_north_empire" -> R.drawable.img_crest_empire_north
        "fac_west_empire" -> R.drawable.img_crest_empire_west
        "fac_vlandir" -> R.drawable.img_crest_vlandir
        "fac_styrgja" -> R.drawable.img_crest_styrgja
        "fac_khuzaar" -> R.drawable.img_crest_khuzaar
        "fac_asarai" -> R.drawable.img_crest_asarai
        "fac_battania" -> R.drawable.img_crest_battania
        else -> null
    }

    /** Default HD culture shield PNG for non-custom realm selectors. */
    fun cultureShieldRes(culture: CultureId): Int = when (culture) {
        CultureId.EMPIRE -> R.drawable.img_crest_empire_south
        CultureId.VLANDIR -> R.drawable.img_crest_vlandir
        CultureId.STYRGJA -> R.drawable.img_crest_styrgja
        CultureId.KHUZAAR -> R.drawable.img_crest_khuzaar
        CultureId.ASARAI -> R.drawable.img_crest_asarai
        CultureId.BATTANIA -> R.drawable.img_crest_battania
    }

    /** Blank gold-filigree heater shield frame for custom player banners. */
    val blankCrestFrameRes: Int = R.drawable.img_crest_blank_frame

    /** Official HD circular medallion game logo. */
    val gameLogoRes: Int = R.drawable.img_ironcrown_logo

    /** High-definition metallic sigil charge PNG for custom banners & heraldic icons. */
    fun sigilRes(sigil: BannerSigil): Int = when (sigil) {
        BannerSigil.CROWN -> R.drawable.img_sigil_crown
        BannerSigil.LION -> R.drawable.img_sigil_lion
        BannerSigil.DRAGON -> R.drawable.img_sigil_dragon
        BannerSigil.AXE -> R.drawable.img_sigil_axe
        BannerSigil.CRESCENT -> R.drawable.img_sigil_crescent
        BannerSigil.STAG -> R.drawable.img_sigil_stag
    }

    /** High-definition painted 16:9 scene banner artwork. */
    fun sceneBannerRes(scene: LowPolyScene): Int = when (scene) {
        LowPolyScene.CAMPAIGN_HERO -> R.drawable.img_title_hero
        LowPolyScene.SIEGE_ASSAULT -> R.drawable.img_scene_siege
        LowPolyScene.TAVERN_HALL -> R.drawable.img_scene_tavern
        LowPolyScene.TOURNAMENT_ARENA -> R.drawable.img_scene_arena
    }
}
