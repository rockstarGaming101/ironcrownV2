package com.example.engine

import com.example.data.SmithingAndWorkshopCatalog
import com.example.data.WorldCatalog
import com.example.model.*
import kotlin.math.roundToInt
import kotlin.random.Random

object SmithingEngine {

    data class SmithOutcome(
        val state: CampaignState,
        val message: String,
        val success: Boolean,
        val forgedItem: EquipmentItem? = null,
        val forgedQuality: SmithingQuality? = null,
        val unlockedPartName: String? = null
    )

    fun staminaFor(state: CampaignState, charId: String): Int =
        state.smithing.staminaByChar[charId] ?: 100

    fun smithingSkillFor(state: CampaignState, charId: String): Int {
        if (charId == "HERO") {
            return BannerlordProgressionEngine.skillLevel(state.hero, BannerSkill.SMITHING)
        }
        val cmd = WorldCatalog.findCommander(state, charId) ?: return 25
        return (20 + cmd.level * 12 + cmd.tacticsBonus * 4 + cmd.leadershipBonus * 3).coerceIn(20, 260)
    }

    fun smithDisplayName(state: CampaignState, charId: String): String {
        if (charId == "HERO") return state.hero.name
        return WorldCatalog.findCommander(state, charId)?.name ?: "Companion"
    }

    fun availableSmithCharacters(state: CampaignState): List<Pair<String, String>> {
        val list = mutableListOf("HERO" to "${state.hero.name} (Hero)")
        state.clan.companionIds.forEach { id ->
            if (!state.dispatchedCommanders.containsKey(id) &&
                state.clan.caravans.none { it.isActive && it.leaderCompanionId == id }
            ) {
                WorldCatalog.findCommander(state, id)?.let { cmd ->
                    list.add(id to cmd.name)
                }
            }
        }
        return list
    }

    fun effectiveUnlockedParts(state: CampaignState): Set<String> =
        (SmithingAndWorkshopCatalog.starterUnlockedPartIds + state.smithing.unlockedPartIds).toSet()

    fun recoverStamina(state: CampaignState, amount: Int): CampaignState {
        val ids = (listOf("HERO") + state.clan.companionIds + state.smithing.staminaByChar.keys).distinct()
        val updated = ids.associateWith { id ->
            ((state.smithing.staminaByChar[id] ?: 100) + amount).coerceIn(0, 100)
        }
        return state.copy(smithing = state.smithing.copy(staminaByChar = updated))
    }

    fun buySmithingSupplies(state: CampaignState, material: SmithingMaterial, qty: Int): SmithOutcome {
        if (qty <= 0) {
            return SmithOutcome(state, "Quantity must be at least 1.", false)
        }
        val cost = (material.baseValue * 1.15f).roundToInt() * qty
        if (state.playerGold < cost) {
            return SmithOutcome(state, "Need $cost Denars for $qty ${material.displayName}.", false)
        }
        val mats = state.smithing.materials.toMutableMap()
        mats[material.name] = (mats[material.name] ?: 0) + qty
        return SmithOutcome(
            state.copy(
                playerGold = state.playerGold - cost,
                smithing = state.smithing.copy(materials = mats)
            ),
            "Purchased $qty ${material.displayName} for ${cost}g.",
            true
        )
    }

    fun refineMaterial(state: CampaignState, charId: String, recipeId: String): SmithOutcome {
        val stamina = staminaFor(state, charId)
        val (costStamina, inputs, outputs, xpGain, label) = when (recipeId) {
            "charcoal" -> RefineSpec(
                12,
                mapOf(SmithingMaterial.HARDWOOD to 2),
                mapOf(SmithingMaterial.CHARCOAL to 3),
                20,
                "2 Hardwood -> 3 Charcoal"
            )
            "wrought" -> RefineSpec(
                12,
                mapOf(SmithingMaterial.CRUDE_IRON to 2, SmithingMaterial.CHARCOAL to 1),
                mapOf(SmithingMaterial.WROUGHT_IRON to 1),
                24,
                "2 Crude Iron + 1 Charcoal -> 1 Wrought Iron"
            )
            "iron" -> RefineSpec(
                14,
                mapOf(SmithingMaterial.WROUGHT_IRON to 2, SmithingMaterial.CHARCOAL to 1),
                mapOf(SmithingMaterial.IRON to 1),
                32,
                "2 Wrought Iron + 1 Charcoal -> 1 Iron Ingot"
            )
            "steel" -> RefineSpec(
                16,
                mapOf(SmithingMaterial.IRON to 2, SmithingMaterial.CHARCOAL to 1),
                mapOf(SmithingMaterial.STEEL to 1),
                42,
                "2 Iron Ingots + 1 Charcoal -> 1 Steel Ingot"
            )
            "fine_steel" -> RefineSpec(
                18,
                mapOf(SmithingMaterial.STEEL to 2, SmithingMaterial.CHARCOAL to 1),
                mapOf(SmithingMaterial.FINE_STEEL to 1),
                56,
                "2 Steel Ingots + 1 Charcoal -> 1 Fine Steel"
            )
            "thamaskene" -> RefineSpec(
                22,
                mapOf(SmithingMaterial.FINE_STEEL to 2, SmithingMaterial.CHARCOAL to 1),
                mapOf(SmithingMaterial.THAMASKENE_STEEL to 1),
                78,
                "2 Fine Steel + 1 Charcoal -> 1 Thamaskene Steel"
            )
            else -> return SmithOutcome(state, "Unknown refining recipe.", false)
        }

        if (stamina < costStamina) {
            return SmithOutcome(state, "${smithDisplayName(state, charId)} needs $costStamina Smithing Stamina (rest to recover).", false)
        }
        val mats = state.smithing.materials.toMutableMap()
        inputs.forEach { (mat, req) ->
            val have = mats[mat.name] ?: 0
            if (have < req) {
                return SmithOutcome(state, "Need $req ${mat.displayName} (have $have).", false)
            }
        }
        inputs.forEach { (mat, req) ->
            mats[mat.name] = ((mats[mat.name] ?: 0) - req).coerceAtLeast(0)
        }
        outputs.forEach { (mat, add) ->
            mats[mat.name] = (mats[mat.name] ?: 0) + add
        }
        val nextStamina = state.smithing.staminaByChar.toMutableMap().apply {
            this[charId] = (stamina - costStamina).coerceAtLeast(0)
        }
        var next = state.copy(
            smithing = state.smithing.copy(staminaByChar = nextStamina, materials = mats)
        )
        if (charId == "HERO") {
            next = BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.SMITHING, xpGain)
        }
        return SmithOutcome(next, "Refined: $label (+$xpGain Smithing XP).", true)
    }

    private data class RefineSpec(
        val stamina: Int,
        val inputs: Map<SmithingMaterial, Int>,
        val outputs: Map<SmithingMaterial, Int>,
        val xp: Int,
        val label: String
    )

    fun smeltWeapon(state: CampaignState, charId: String, weaponId: String): SmithOutcome {
        val stamina = staminaFor(state, charId)
        if (stamina < 15) {
            return SmithOutcome(state, "${smithDisplayName(state, charId)} is too exhausted (need 15 Stamina).", false)
        }
        if (state.hero.weaponId == weaponId) {
            return SmithOutcome(state, "Unequip this weapon before smelting it down.", false)
        }
        val item = WorldCatalog.findEquipment(state, weaponId)
            ?: return SmithOutcome(state, "Weapon not found in inventory.", false)
        if (item.slot != EquipmentSlot.WEAPON) {
            return SmithOutcome(state, "Only weapons can be smelted at the forge.", false)
        }
        val charcoalHave = state.smithing.materials[SmithingMaterial.CHARCOAL.name] ?: 0
        if (charcoalHave < 1) {
            return SmithOutcome(state, "Need 1 Charcoal to heat the smelter.", false)
        }

        val mats = state.smithing.materials.toMutableMap()
        mats[SmithingMaterial.CHARCOAL.name] = charcoalHave - 1
        mats[SmithingMaterial.HARDWOOD.name] = (mats[SmithingMaterial.HARDWOOD.name] ?: 0) + 1
        when (item.tier.coerceIn(1, 5)) {
            1 -> mats[SmithingMaterial.CRUDE_IRON.name] = (mats[SmithingMaterial.CRUDE_IRON.name] ?: 0) + 2
            2 -> {
                mats[SmithingMaterial.WROUGHT_IRON.name] = (mats[SmithingMaterial.WROUGHT_IRON.name] ?: 0) + 2
                mats[SmithingMaterial.CRUDE_IRON.name] = (mats[SmithingMaterial.CRUDE_IRON.name] ?: 0) + 1
            }
            3 -> {
                mats[SmithingMaterial.IRON.name] = (mats[SmithingMaterial.IRON.name] ?: 0) + 2
                mats[SmithingMaterial.STEEL.name] = (mats[SmithingMaterial.STEEL.name] ?: 0) + 1
            }
            4 -> {
                mats[SmithingMaterial.STEEL.name] = (mats[SmithingMaterial.STEEL.name] ?: 0) + 2
                mats[SmithingMaterial.FINE_STEEL.name] = (mats[SmithingMaterial.FINE_STEEL.name] ?: 0) + 1
            }
            else -> {
                mats[SmithingMaterial.FINE_STEEL.name] = (mats[SmithingMaterial.FINE_STEEL.name] ?: 0) + 2
                mats[SmithingMaterial.THAMASKENE_STEEL.name] = (mats[SmithingMaterial.THAMASKENE_STEEL.name] ?: 0) + 1
            }
        }

        val unlocked = effectiveUnlockedParts(state).toMutableSet()
        val lockedPool = SmithingAndWorkshopCatalog.parts.filter { it.id !in unlocked }
        var unlockedPartName: String? = null
        val unlockChance = 0.45f + item.tier * 0.10f + if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_smi_forger")) 0.25f else 0f
        if (lockedPool.isNotEmpty() && Random.nextFloat() < unlockChance) {
            val picked = lockedPool.filter { it.tier <= item.tier + 1 }.randomOrNull() ?: lockedPool.random()
            unlocked.add(picked.id)
            unlockedPartName = picked.name
        }

        // Remove ONE copy of the smelted weapon
        val ownedMutable = state.ownedEquipmentIds.toMutableList()
        val rmIdx = ownedMutable.indexOfFirst { it == weaponId }
        if (rmIdx >= 0) ownedMutable.removeAt(rmIdx)
        val nextForged = state.forgedWeapons.filterNot { it.id == weaponId }
        val nextStamina = state.smithing.staminaByChar.toMutableMap().apply {
            this[charId] = (stamina - 15).coerceAtLeast(0)
        }

        var next = state.copy(
            ownedEquipmentIds = ownedMutable,
            forgedWeapons = nextForged,
            smithing = state.smithing.copy(
                staminaByChar = nextStamina,
                materials = mats,
                unlockedPartIds = unlocked.toList()
            )
        )
        val xp = 22 + item.tier * 11
        if (charId == "HERO") {
            next = BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.SMITHING, xp)
        }
        val unlockMsg = unlockedPartName?.let { " Unlocked blueprint: $it!" } ?: ""
        return SmithOutcome(next, "Smelted ${item.name} into ingots (+$xp Smithing XP).$unlockMsg", true, unlockedPartName = unlockedPartName)
    }

    fun calculateForgePreview(
        weaponClass: SmithingWeaponClass,
        selectedParts: List<SmithingPart>,
        sizeScale: Float = 1.0f
    ): Triple<Int, Int, Map<SmithingMaterial, Int>> {
        val rawDmg = (weaponClass.baseDamage + selectedParts.sumOf { it.damageBonus }) * sizeScale
        val difficulty = (selectedParts.sumOf { it.difficulty } * 0.72f).roundToInt().coerceAtLeast(15)
        val matTotals = mutableMapOf<SmithingMaterial, Int>()
        matTotals[SmithingMaterial.CHARCOAL] = 1
        selectedParts.forEach { part ->
            part.materialCosts.forEach { (mat, qty) ->
                matTotals[mat] = (matTotals[mat] ?: 0) + qty
            }
        }
        return Triple(rawDmg.roundToInt(), difficulty, matTotals)
    }

    fun forgeWeapon(
        state: CampaignState,
        charId: String,
        weaponClass: SmithingWeaponClass,
        partIds: List<String>,
        customName: String = "",
        sizeScale: Float = 1.0f
    ): SmithOutcome {
        val stamina = staminaFor(state, charId)
        if (stamina < 22) {
            return SmithOutcome(state, "${smithDisplayName(state, charId)} needs 22 Smithing Stamina to forge.", false)
        }
        val parts = partIds.mapNotNull { SmithingAndWorkshopCatalog.partById(it) }
        if (parts.size < 4) {
            return SmithOutcome(state, "Select Blade, Guard, Grip, and Pommel parts.", false)
        }
        val unlocked = effectiveUnlockedParts(state)
        val lockedPart = parts.firstOrNull { it.id !in unlocked }
        if (lockedPart != null) {
            return SmithOutcome(state, "Part '${lockedPart.name}' is still locked. Smelt or forge weapons to discover blueprints.", false)
        }

        val scale = sizeScale.coerceIn(0.85f, 1.15f)
        val (baseDmg, difficulty, matCost) = calculateForgePreview(weaponClass, parts, scale)
        val mats = state.smithing.materials.toMutableMap()
        matCost.forEach { (mat, req) ->
            val have = mats[mat.name] ?: 0
            if (have < req) {
                return SmithOutcome(state, "Need $req ${mat.displayName} (have $have).", false)
            }
        }
        matCost.forEach { (mat, req) ->
            mats[mat.name] = ((mats[mat.name] ?: 0) - req).coerceAtLeast(0)
        }

        // Authentic Bannerlord Smithing RNG based on Skill vs Difficulty
        val skill = smithingSkillFor(state, charId)
        val masterPerk = if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_smi_master")) 12 else 0
        val diffGap = skill - difficulty
        val roll = Random.nextInt(100)
        val quality = when {
            diffGap < -25 -> when {
                roll < 45 -> SmithingQuality.CRACKED
                roll < 94 -> SmithingQuality.COMMON
                else -> SmithingQuality.FINE
            }
            diffGap <= 15 -> when {
                roll < 12 -> SmithingQuality.CRACKED
                roll < 74 -> SmithingQuality.COMMON
                roll < 94 - masterPerk / 2 -> SmithingQuality.FINE
                else -> SmithingQuality.MASTERWORK
            }
            diffGap <= 65 -> when {
                roll < 38 -> SmithingQuality.COMMON
                roll < 78 - masterPerk -> SmithingQuality.FINE
                roll < 95 - masterPerk / 3 -> SmithingQuality.MASTERWORK
                else -> SmithingQuality.LEGENDARY
            }
            else -> when {
                roll < 16 -> SmithingQuality.COMMON
                roll < 56 -> SmithingQuality.FINE
                roll < 86 -> SmithingQuality.MASTERWORK
                else -> SmithingQuality.LEGENDARY
            }
        }

        val avgTier = (parts.map { it.tier }.average()).roundToInt().coerceIn(1, 5)
        val masterworkFlatBonus = if (BannerlordProgressionEngine.hasPerk(state.hero, "perk_smi_master")) 5 else 0
        val finalDmg = (baseDmg * quality.damageMult).roundToInt() + masterworkFlatBonus
        val finalSpeed = weaponClass.baseSpeed + parts.sumOf { it.speedBonus.toDouble() }.toFloat() +
            quality.speedMod + ((1.0f - scale) * 14f)
        val finalReach = (weaponClass.reach + parts.sumOf { it.reachBonus.toDouble() }.toFloat()) * scale
        val materialValue = matCost.entries.sumOf { (m, q) -> m.baseValue * q }
        val finalPrice = ((materialValue * 2.2f + avgTier * 260) * quality.priceMult).roundToInt().coerceAtLeast(180)

        val bladeName = parts.firstOrNull { it.slot == SmithingPartSlot.BLADE }?.name?.split(" ")?.lastOrNull() ?: "Blade"
        val cleanCustom = customName.trim()
        val finalName = if (cleanCustom.isNotBlank()) {
            "${quality.label} $cleanCustom"
        } else {
            "${quality.label} ${weaponClass.label} ($bladeName)"
        }

        val weaponId = "forged_${state.day}_${state.smithing.totalWeaponsForged + 1}_${Random.nextInt(100, 999)}"
        val forgedItem = EquipmentItem(
            id = weaponId,
            name = finalName,
            slot = EquipmentSlot.WEAPON,
            attackBonus = finalDmg,
            armorBonus = 0,
            speedBonus = finalSpeed,
            isRanged = false,
            range = finalReach.coerceIn(42f, 78f),
            price = finalPrice,
            tier = avgTier,
            description = "Forged by ${smithDisplayName(state, charId)} (${quality.label}, Difficulty $difficulty).",
            weaponKind = weaponClass.weaponKind
        )

        // Chance to unlock a new blueprint on forge!
        val nextUnlocked = unlocked.toMutableSet()
        var unlockedName: String? = null
        val lockedPool = SmithingAndWorkshopCatalog.parts.filter { it.id !in nextUnlocked }
        val unlockOdds = 0.55f + (difficulty / 220f)
        if (lockedPool.isNotEmpty() && Random.nextFloat() < unlockOdds) {
            val sameClass = lockedPool.filter { it.weaponClass == weaponClass }
            val picked = (sameClass.ifEmpty { lockedPool }).minByOrNull { it.tier } ?: lockedPool.random()
            nextUnlocked.add(picked.id)
            unlockedName = picked.name
        }

        val nextStamina = state.smithing.staminaByChar.toMutableMap().apply {
            this[charId] = (stamina - 22).coerceAtLeast(0)
        }
        val xp = (35 + difficulty * 0.45f + quality.ordinal * 14).roundToInt()

        var next = state.copy(
            forgedWeapons = state.forgedWeapons + forgedItem,
            ownedEquipmentIds = state.ownedEquipmentIds + forgedItem.id,
            smithing = state.smithing.copy(
                staminaByChar = nextStamina,
                materials = mats,
                unlockedPartIds = nextUnlocked.toList(),
                totalWeaponsForged = state.smithing.totalWeaponsForged + 1
            ),
            hero = state.hero.copy(fame = state.hero.fame + if (quality.ordinal >= 3) 4 else 1)
        )
        if (charId == "HERO") {
            next = BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.SMITHING, xp)
        }
        val unlockTxt = unlockedName?.let { " Discovered blueprint: $it!" } ?: ""
        return SmithOutcome(
            next,
            "Forged ${forgedItem.name} (ATK +${forgedItem.attackBonus}, Value ${forgedItem.price}g)!$unlockTxt",
            true,
            forgedItem = forgedItem,
            forgedQuality = quality,
            unlockedPartName = unlockedName
        )
    }

    fun ensureOrdersForTown(state: CampaignState, townId: String): CampaignState {
        val current = state.smithing.ordersByTown[townId].orEmpty().filter { it.expiresDay > state.day }
        if (current.size >= 3) return state

        val townNobles = state.nobles.filter { it.alive && it.homeSettlementId == townId }
        val generated = current.toMutableList()
        while (generated.size < 3) {
            val idx = generated.size
            val wClass = SmithingWeaponClass.entries[(townId.hashCode().let { kotlin.math.abs(it) } + state.day + idx) % SmithingWeaponClass.entries.size]
            val tier = (1 + (state.hero.level / 2) + idx).coerceIn(1, 5)
            val minDmg = wClass.baseDamage + tier * 7
            val diff = 20 + tier * 26
            val noble = townNobles.getOrNull(idx % townNobles.size.coerceAtLeast(1))
            val client = noble?.let { "${it.title} ${it.name}" } ?: listOf("Guild Master", "Caravan Captain", "Garrison Commander")[idx % 3]
            generated.add(
                SmithingOrder(
                    id = "ord_${townId}_${state.day}_$idx",
                    townId = townId,
                    clientName = client,
                    nobleId = noble?.id,
                    weaponClass = wClass,
                    minTier = tier,
                    minDamage = minDmg,
                    difficulty = diff,
                    rewardGold = 480 + tier * 420,
                    rewardFavor = if (noble != null) 6 + tier * 2 else 3,
                    expiresDay = state.day + 14
                )
            )
        }
        val nextMap = state.smithing.ordersByTown.toMutableMap()
        nextMap[townId] = generated
        return state.copy(smithing = state.smithing.copy(ordersByTown = nextMap))
    }

    fun fulfillSmithingOrder(
        state: CampaignState,
        charId: String,
        townId: String,
        orderId: String,
        partIds: List<String>
    ): SmithOutcome {
        val order = state.smithing.ordersByTown[townId].orEmpty().firstOrNull { it.id == orderId }
            ?: return SmithOutcome(state, "Smithing order has expired.", false)
        if (order.expiresDay <= state.day) {
            return SmithOutcome(state, "Smithing order has expired.", false)
        }

        val forgeRes = forgeWeapon(state, charId, order.weaponClass, partIds, customName = "Commission", sizeScale = 1.05f)
        if (!forgeRes.success || forgeRes.forgedItem == null) return forgeRes

        val item = forgeRes.forgedItem
        // Remove the commissioned weapon from player inventory (handed over to client!)
        val ownedMutable = forgeRes.state.ownedEquipmentIds.toMutableList().apply { remove(item.id) }
        val nextForgedList = forgeRes.state.forgedWeapons.filterNot { it.id == item.id }

        val qualityTip = if (item.attackBonus >= order.minDamage + 8) (order.rewardGold * 0.25f).roundToInt() else 0
        val metSpec = item.attackBonus >= order.minDamage
        val payout = if (metSpec) order.rewardGold + qualityTip else (order.rewardGold * 0.65f).roundToInt()

        val nextOrdersMap = forgeRes.state.smithing.ordersByTown.toMutableMap()
        nextOrdersMap[townId] = nextOrdersMap[townId].orEmpty().filterNot { it.id == orderId }

        val nextNobles = if (order.nobleId != null && metSpec) {
            forgeRes.state.nobles.map { n ->
                if (n.id == order.nobleId) n.copy(favorWithPlayer = (n.favorWithPlayer + order.rewardFavor).coerceAtMost(100))
                else n
            }
        } else forgeRes.state.nobles

        val msg = if (metSpec) {
            "Order completed for ${order.clientName}! +${payout}g" +
                (if (order.nobleId != null) " & +${order.rewardFavor} Noble Favor!" else "!")
        } else {
            "Blade delivered slightly below spec (${item.attackBonus} vs ${order.minDamage} DMG): paid ${payout}g."
        }
        val log = CampaignLogEntry(forgeRes.state.day, "Smithy Order: $msg", LogCategory.TRADE)
        var next = forgeRes.state.copy(
            playerGold = forgeRes.state.playerGold + payout,
            ownedEquipmentIds = ownedMutable,
            forgedWeapons = nextForgedList,
            nobles = nextNobles,
            smithing = forgeRes.state.smithing.copy(ordersByTown = nextOrdersMap),
            hero = forgeRes.state.hero.copy(fame = forgeRes.state.hero.fame + if (metSpec) 3 else 1),
            chronicle = (listOf(log) + forgeRes.state.chronicle).take(40)
        )
        if (charId == "HERO") {
            next = BannerlordProgressionEngine.grantSkillXp(next, BannerSkill.SMITHING, 45)
        }
        return SmithOutcome(next, msg, true, forgedQuality = forgeRes.forgedQuality, unlockedPartName = forgeRes.unlockedPartName)
    }
}
