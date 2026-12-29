package com.example.data

import com.example.model.*
import kotlin.random.Random

object SmithingAndWorkshopCatalog {

    // Tier I..V Weapon Parts across all 4 Bannerlord Forge Classes
    val parts: List<SmithingPart> = listOf(
        // === ONE_HANDED_SWORD ===
        SmithingPart("p_1h_b1", SmithingPartSlot.BLADE, SmithingWeaponClass.ONE_HANDED_SWORD, 1, "Crude Iron Spatha Blade", 16, 2f, 0f, 15, mapOf(SmithingMaterial.CRUDE_IRON to 2)),
        SmithingPart("p_1h_b2", SmithingPartSlot.BLADE, SmithingWeaponClass.ONE_HANDED_SWORD, 2, "Wrought Imperial Broadblade", 22, 1f, 3f, 35, mapOf(SmithingMaterial.WROUGHT_IRON to 2, SmithingMaterial.IRON to 1)),
        SmithingPart("p_1h_b3", SmithingPartSlot.BLADE, SmithingWeaponClass.ONE_HANDED_SWORD, 3, "Vlandian Arming Blade", 28, 3f, 5f, 65, mapOf(SmithingMaterial.IRON to 2, SmithingMaterial.STEEL to 1)),
        SmithingPart("p_1h_b4", SmithingPartSlot.BLADE, SmithingWeaponClass.ONE_HANDED_SWORD, 4, "Fine Steel Kaskara Blade", 35, 4f, 6f, 105, mapOf(SmithingMaterial.STEEL to 2, SmithingMaterial.FINE_STEEL to 1)),
        SmithingPart("p_1h_b5", SmithingPartSlot.BLADE, SmithingWeaponClass.ONE_HANDED_SWORD, 5, "Thamaskene Sovereign Blade", 44, 6f, 8f, 155, mapOf(SmithingMaterial.FINE_STEEL to 1, SmithingMaterial.THAMASKENE_STEEL to 2)),

        SmithingPart("p_1h_g1", SmithingPartSlot.GUARD, SmithingWeaponClass.ONE_HANDED_SWORD, 1, "Flat Iron Guard", 2, 0f, 0f, 10, mapOf(SmithingMaterial.CRUDE_IRON to 1)),
        SmithingPart("p_1h_g2", SmithingPartSlot.GUARD, SmithingWeaponClass.ONE_HANDED_SWORD, 3, "Gilded Crossguard", 4, 2f, 0f, 50, mapOf(SmithingMaterial.STEEL to 1)),
        SmithingPart("p_1h_g3", SmithingPartSlot.GUARD, SmithingWeaponClass.ONE_HANDED_SWORD, 5, "Engraved Royal Crossguard", 7, 3f, 0f, 125, mapOf(SmithingMaterial.FINE_STEEL to 1)),

        SmithingPart("p_1h_h1", SmithingPartSlot.GRIP, SmithingWeaponClass.ONE_HANDED_SWORD, 1, "Wrapped Leather Grip", 1, 1f, 0f, 10, mapOf(SmithingMaterial.HARDWOOD to 1)),
        SmithingPart("p_1h_h2", SmithingPartSlot.GRIP, SmithingWeaponClass.ONE_HANDED_SWORD, 3, "Shagreen Ribbed Grip", 3, 4f, 0f, 55, mapOf(SmithingMaterial.HARDWOOD to 1, SmithingMaterial.IRON to 1)),
        SmithingPart("p_1h_h3", SmithingPartSlot.GRIP, SmithingWeaponClass.ONE_HANDED_SWORD, 5, "Gold-Wire Noble Grip", 6, 6f, 0f, 120, mapOf(SmithingMaterial.HARDWOOD to 1, SmithingMaterial.FINE_STEEL to 1)),

        SmithingPart("p_1h_p1", SmithingPartSlot.POMMEL, SmithingWeaponClass.ONE_HANDED_SWORD, 1, "Iron Disc Pommel", 1, 1f, 0f, 10, mapOf(SmithingMaterial.CRUDE_IRON to 1)),
        SmithingPart("p_1h_p2", SmithingPartSlot.POMMEL, SmithingWeaponClass.ONE_HANDED_SWORD, 3, "Wheel Counterweight Pommel", 3, 3f, 0f, 50, mapOf(SmithingMaterial.STEEL to 1)),
        SmithingPart("p_1h_p3", SmithingPartSlot.POMMEL, SmithingWeaponClass.ONE_HANDED_SWORD, 5, "Lionhead Crown Pommel", 6, 5f, 0f, 125, mapOf(SmithingMaterial.FINE_STEEL to 1)),

        // === TWO_HANDED_AXE ===
        SmithingPart("p_2ha_b1", SmithingPartSlot.BLADE, SmithingWeaponClass.TWO_HANDED_AXE, 1, "Heavy Woodsman Head", 22, -2f, 2f, 20, mapOf(SmithingMaterial.WROUGHT_IRON to 2)),
        SmithingPart("p_2ha_b2", SmithingPartSlot.BLADE, SmithingWeaponClass.TWO_HANDED_AXE, 2, "Bearded Huscarl Head", 29, -1f, 4f, 48, mapOf(SmithingMaterial.IRON to 2, SmithingMaterial.WROUGHT_IRON to 1)),
        SmithingPart("p_2ha_b3", SmithingPartSlot.BLADE, SmithingWeaponClass.TWO_HANDED_AXE, 3, "Sturgian Bardiche Head", 37, 0f, 6f, 80, mapOf(SmithingMaterial.STEEL to 2)),
        SmithingPart("p_2ha_b4", SmithingPartSlot.BLADE, SmithingWeaponClass.TWO_HANDED_AXE, 4, "Wide Executioner Axehead", 46, 1f, 8f, 120, mapOf(SmithingMaterial.FINE_STEEL to 2)),
        SmithingPart("p_2ha_b5", SmithingPartSlot.BLADE, SmithingWeaponClass.TWO_HANDED_AXE, 5, "Thamaskene Crescent Head", 56, 3f, 10f, 165, mapOf(SmithingMaterial.THAMASKENE_STEEL to 2)),

        SmithingPart("p_2ha_g1", SmithingPartSlot.GUARD, SmithingWeaponClass.TWO_HANDED_AXE, 1, "Iron Socket Collar", 2, 0f, 0f, 10, mapOf(SmithingMaterial.CRUDE_IRON to 1)),
        SmithingPart("p_2ha_g2", SmithingPartSlot.GUARD, SmithingWeaponClass.TWO_HANDED_AXE, 3, "Studded Langet Collar", 5, 1f, 0f, 55, mapOf(SmithingMaterial.STEEL to 1)),
        SmithingPart("p_2ha_g3", SmithingPartSlot.GUARD, SmithingWeaponClass.TWO_HANDED_AXE, 5, "Runed Northman Collar", 8, 2f, 0f, 130, mapOf(SmithingMaterial.FINE_STEEL to 1)),

        SmithingPart("p_2ha_h1", SmithingPartSlot.GRIP, SmithingWeaponClass.TWO_HANDED_AXE, 1, "Ash Haft", 2, 0f, 2f, 12, mapOf(SmithingMaterial.HARDWOOD to 2)),
        SmithingPart("p_2ha_h2", SmithingPartSlot.GRIP, SmithingWeaponClass.TWO_HANDED_AXE, 3, "Iron-Banded Long Haft", 4, 2f, 6f, 55, mapOf(SmithingMaterial.HARDWOOD to 2, SmithingMaterial.IRON to 1)),
        SmithingPart("p_2ha_h3", SmithingPartSlot.GRIP, SmithingWeaponClass.TWO_HANDED_AXE, 5, "Reinforced Oak Warshaft", 7, 3f, 9f, 130, mapOf(SmithingMaterial.HARDWOOD to 2, SmithingMaterial.STEEL to 1)),

        SmithingPart("p_2ha_p1", SmithingPartSlot.POMMEL, SmithingWeaponClass.TWO_HANDED_AXE, 1, "Blunt Iron Spike", 1, 0f, 0f, 10, mapOf(SmithingMaterial.CRUDE_IRON to 1)),
        SmithingPart("p_2ha_p2", SmithingPartSlot.POMMEL, SmithingWeaponClass.TWO_HANDED_AXE, 4, "Flanged War Buttcap", 5, 2f, 0f, 95, mapOf(SmithingMaterial.STEEL to 1)),

        // === TWO_HANDED_SWORD ===
        SmithingPart("p_2hs_b1", SmithingPartSlot.BLADE, SmithingWeaponClass.TWO_HANDED_SWORD, 1, "Highland Claymore Blade", 24, 0f, 4f, 25, mapOf(SmithingMaterial.WROUGHT_IRON to 2, SmithingMaterial.IRON to 1)),
        SmithingPart("p_2hs_b2", SmithingPartSlot.BLADE, SmithingWeaponClass.TWO_HANDED_SWORD, 3, "Vlandian Falx Blade", 35, 2f, 7f, 75, mapOf(SmithingMaterial.STEEL to 2, SmithingMaterial.IRON to 1)),
        SmithingPart("p_2hs_b3", SmithingPartSlot.BLADE, SmithingWeaponClass.TWO_HANDED_SWORD, 4, "Star Falchion Greatsword", 44, 4f, 9f, 120, mapOf(SmithingMaterial.FINE_STEEL to 2, SmithingMaterial.STEEL to 1)),
        SmithingPart("p_2hs_b4", SmithingPartSlot.BLADE, SmithingWeaponClass.TWO_HANDED_SWORD, 5, "Thamaskene Zweihander Blade", 55, 5f, 12f, 175, mapOf(SmithingMaterial.THAMASKENE_STEEL to 2, SmithingMaterial.FINE_STEEL to 1)),

        SmithingPart("p_2hs_g1", SmithingPartSlot.GUARD, SmithingWeaponClass.TWO_HANDED_SWORD, 1, "Simple Highland Guard", 2, 0f, 0f, 12, mapOf(SmithingMaterial.CRUDE_IRON to 1)),
        SmithingPart("p_2hs_g2", SmithingPartSlot.GUARD, SmithingWeaponClass.TWO_HANDED_SWORD, 4, "Swept Twin-Quillon Guard", 6, 3f, 0f, 95, mapOf(SmithingMaterial.FINE_STEEL to 1)),

        SmithingPart("p_2hs_h1", SmithingPartSlot.GRIP, SmithingWeaponClass.TWO_HANDED_SWORD, 1, "Two-Hand Leather Hilt", 2, 1f, 0f, 12, mapOf(SmithingMaterial.HARDWOOD to 1)),
        SmithingPart("p_2hs_h2", SmithingPartSlot.GRIP, SmithingWeaponClass.TWO_HANDED_SWORD, 4, "Segmented Steel-Core Hilt", 6, 4f, 2f, 90, mapOf(SmithingMaterial.HARDWOOD to 1, SmithingMaterial.STEEL to 1)),

        SmithingPart("p_2hs_p1", SmithingPartSlot.POMMEL, SmithingWeaponClass.TWO_HANDED_SWORD, 1, "Teardrop Iron Pommel", 1, 1f, 0f, 10, mapOf(SmithingMaterial.CRUDE_IRON to 1)),
        SmithingPart("p_2hs_p2", SmithingPartSlot.POMMEL, SmithingWeaponClass.TWO_HANDED_SWORD, 4, "Fishtail Master Pommel", 5, 4f, 0f, 95, mapOf(SmithingMaterial.FINE_STEEL to 1)),

        // === POLEARM_LANCE ===
        SmithingPart("p_pol_b1", SmithingPartSlot.BLADE, SmithingWeaponClass.POLEARM_LANCE, 1, "Boar Spearhead", 20, 2f, 6f, 20, mapOf(SmithingMaterial.CRUDE_IRON to 1, SmithingMaterial.WROUGHT_IRON to 1)),
        SmithingPart("p_pol_b2", SmithingPartSlot.BLADE, SmithingWeaponClass.POLEARM_LANCE, 2, "Mamluke Lance Tip", 27, 3f, 10f, 48, mapOf(SmithingMaterial.IRON to 2)),
        SmithingPart("p_pol_b3", SmithingPartSlot.BLADE, SmithingWeaponClass.POLEARM_LANCE, 3, "Vlandian Couching Head", 35, 3f, 14f, 82, mapOf(SmithingMaterial.STEEL to 2)),
        SmithingPart("p_pol_b4", SmithingPartSlot.BLADE, SmithingWeaponClass.POLEARM_LANCE, 4, "Khuzait Long Glaive Head", 44, 5f, 16f, 125, mapOf(SmithingMaterial.FINE_STEEL to 2)),
        SmithingPart("p_pol_b5", SmithingPartSlot.BLADE, SmithingWeaponClass.POLEARM_LANCE, 5, "Cataphract Thamaskene Lance", 54, 6f, 20f, 175, mapOf(SmithingMaterial.THAMASKENE_STEEL to 2, SmithingMaterial.FINE_STEEL to 1)),

        SmithingPart("p_pol_g1", SmithingPartSlot.GUARD, SmithingWeaponClass.POLEARM_LANCE, 1, "Tied Pennon Ring", 2, 1f, 0f, 10, mapOf(SmithingMaterial.CRUDE_IRON to 1)),
        SmithingPart("p_pol_g2", SmithingPartSlot.GUARD, SmithingWeaponClass.POLEARM_LANCE, 4, "Vamplate Lance Shield", 6, 3f, 0f, 95, mapOf(SmithingMaterial.STEEL to 1)),

        SmithingPart("p_pol_h1", SmithingPartSlot.GRIP, SmithingWeaponClass.POLEARM_LANCE, 1, "Pine Lance Shaft", 2, 0f, 6f, 12, mapOf(SmithingMaterial.HARDWOOD to 2)),
        SmithingPart("p_pol_h2", SmithingPartSlot.GRIP, SmithingWeaponClass.POLEARM_LANCE, 3, "Seasoned Ash Cavalry Pole", 5, 2f, 12f, 65, mapOf(SmithingMaterial.HARDWOOD to 2, SmithingMaterial.IRON to 1)),
        SmithingPart("p_pol_h3", SmithingPartSlot.GRIP, SmithingWeaponClass.POLEARM_LANCE, 5, "Ironwood War Lance Shaft", 8, 4f, 18f, 135, mapOf(SmithingMaterial.HARDWOOD to 2, SmithingMaterial.STEEL to 1)),

        SmithingPart("p_pol_p1", SmithingPartSlot.POMMEL, SmithingWeaponClass.POLEARM_LANCE, 1, "Iron Butt Spike", 1, 0f, 0f, 10, mapOf(SmithingMaterial.CRUDE_IRON to 1)),
        SmithingPart("p_pol_p2", SmithingPartSlot.POMMEL, SmithingWeaponClass.POLEARM_LANCE, 4, "Balanced Lance Counterweight", 5, 4f, 0f, 90, mapOf(SmithingMaterial.FINE_STEEL to 1))
    )

    val starterUnlockedPartIds: List<String> =
        parts.filter { it.tier <= 1 }.map { it.id }

    fun defaultPartsFor(weaponClass: SmithingWeaponClass): Map<SmithingPartSlot, SmithingPart> =
        SmithingPartSlot.entries.associateWith { slot ->
            parts.first { it.weaponClass == weaponClass && it.slot == slot }
        }

    fun partById(id: String): SmithingPart? = parts.firstOrNull { it.id == id }

    /**
     * Carbon-copy Bannerlord Town Workshops: each major Town starts with 3 workshop plots
     * tailored to its bound village raw outputs, initially held by AI guilds/notables.
     */
    fun buildInitialTownWorkshops(townId: String, townName: String, culture: CultureId, localGood: TradeGoodId): List<Workshop> {
        val guildNames = when (culture) {
            CultureId.EMPIRE -> listOf("Imperial Artisans Guild", "Senatorial Silversmiths", "Lycaron Silk Looms")
            CultureId.VLANDIR -> listOf("Vlandian Ironwrights", "Crownland Brewers", "Ocs Merchant Guild")
            CultureId.STYRGJA -> listOf("Sturgian Furriers", "Balgard Bowyers", "Fjord Forgehouse")
            CultureId.KHUZAAR -> listOf("Steppe Silk Weavers", "Khuzait Tannery", "Makeb Armorers")
            CultureId.ASARAI -> listOf("Nahasa Spice & Looms", "Aserai Smithy", "Sanala Guildhouse")
            CultureId.BATTANIA -> listOf("Battanian Woodwrights", "Marunath Ironworks", "Car Banseth Brewery")
        }
        val firstType = when (localGood) {
            TradeGoodId.GRAIN -> WorkshopType.BREWERY
            TradeGoodId.IRON_ORE -> WorkshopType.SMITHY
            TradeGoodId.SILK -> WorkshopType.VELVET_WEAVERY
            TradeGoodId.FUR, TradeGoodId.WOOL -> WorkshopType.TANNERY
            TradeGoodId.HARDWOOD -> WorkshopType.WOOD_WORKSHOP
            else -> WorkshopType.BREWERY
        }
        val secondType = WorkshopType.entries.firstOrNull { it != firstType } ?: WorkshopType.SMITHY
        val thirdType = WorkshopType.entries.lastOrNull { it != firstType && it != secondType } ?: WorkshopType.VELVET_WEAVERY
        val types = listOf(firstType, secondType, thirdType)

        return types.mapIndexed { idx, wType ->
            Workshop(
                id = "ws_${townId}_$idx",
                type = wType,
                townId = townId,
                townName = townName,
                dailyProfit = wType.baseDailyProfit,
                ownerName = guildNames[idx % guildNames.size],
                isPlayerOwned = false,
                storedInput = 3 + Random.nextInt(4),
                storedOutput = 1,
                storeOutputInWarehouse = false
            )
        }
    }
}
