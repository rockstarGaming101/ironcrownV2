package com.example

import com.example.data.BannerlordRpgCatalog
import com.example.data.WorldCatalog
import com.example.model.BannerSigil
import com.example.model.CultureId
import com.example.ui.screens.HdAssetRegistry
import com.example.ui.screens.LowPolyScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HdAssetRegistryTest {

    private fun createCampaign() = WorldCatalog.createInitialCampaign(
        saveId = "test_hd_assets",
        campaignName = "HD Test",
        heroName = "Alden",
        culture = CultureId.VLANDIR,
        background = com.example.model.HeroBackground.NOBLE_SQUIRE,
        sigil = BannerSigil.CROWN,
        bannerColorHex = 0xFFB23A36L
    )

    @Test
    fun allNamedNoblesReceiveDistinctHdPortraits() {
        val campaign = createCampaign()
        val nobles = campaign.nobles

        assertTrue("Expected at least 40 nobles", nobles.size >= 40)

        val assignedResIds = nobles.map { noble ->
            HdAssetRegistry.resolvePortraitResId(
                uniqueKey = noble.id,
                culture = noble.culture,
                isFemale = noble.isFemale,
                seed = noble.id.hashCode()
            )
        }
        assertEquals(
            "Every named noble must have a strictly unique HD portrait drawable",
            nobles.size,
            assignedResIds.toSet().size
        )
    }

    @Test
    fun proceduralNpcsReceiveDistinctNonNobleHdPortraits() {
        val campaign = createCampaign()
        val nobles = campaign.nobles

        val nobleIds = nobles.map { noble ->
            HdAssetRegistry.resolvePortraitResId(noble.id, noble.culture, noble.isFemale, noble.id.hashCode())
        }.toSet()

        val proceduralMaleIds = (0 until 12).map { i ->
            HdAssetRegistry.resolvePortraitResId(
                uniqueKey = "test_proc_male_$i",
                culture = CultureId.entries[i % CultureId.entries.size],
                isFemale = false,
                seed = i * 31
            )
        }
        val proceduralFemaleIds = (0 until 8).map { i ->
            HdAssetRegistry.resolvePortraitResId(
                uniqueKey = "test_proc_female_$i",
                culture = CultureId.entries[i % CultureId.entries.size],
                isFemale = true,
                seed = i * 37
            )
        }

        val combined = nobleIds + proceduralMaleIds + proceduralFemaleIds
        assertEquals(
            "All nobles + 20 procedural NPCs must have zero duplicate portraits",
            nobleIds.size + proceduralMaleIds.size + proceduralFemaleIds.size,
            combined.size
        )
    }

    @Test
    fun allEightKingdomsHaveUniqueHdShields() {
        val factions = WorldCatalog.initialFactions
        assertEquals(8, factions.size)
        val shieldIds = factions.map { fac ->
            val shield = HdAssetRegistry.factionShieldResOrNull(fac.id)
            assertNotNull("Missing HD shield for ${fac.id}", shield)
            shield!!
        }
        assertEquals(
            "Every major faction must have a distinct HD shield drawable",
            factions.size,
            shieldIds.toSet().size
        )
    }

    @Test
    fun allSigilsAndScenesAreDistinctHdAssets() {
        val sigilIds = BannerSigil.entries.map { HdAssetRegistry.sigilRes(it) }
        assertEquals(BannerSigil.entries.size, sigilIds.toSet().size)

        val sceneIds = LowPolyScene.entries.map { HdAssetRegistry.sceneBannerRes(it) }
        assertEquals(LowPolyScene.entries.size, sceneIds.toSet().size)
    }

    @Test
    fun nobleAliasPreservesSpousePortraitIdentity() {
        HdAssetRegistry.registerNobleAlias("TestEmpress", "nob_fac_empire_ruler", isFemale = true)
        val rulerRes = HdAssetRegistry.resolvePortraitResId("nob_fac_empire_ruler", CultureId.EMPIRE, true)
        val spouseRes = HdAssetRegistry.resolvePortraitResId("TestEmpress|EMPIRE|F|123", CultureId.EMPIRE, true)
        assertEquals(rulerRes, spouseRes)
    }

    @Test
    fun protagonistPortraitChangesWithAgeAcrossCultures() {
        for (culture in CultureId.entries) {
            for (isFemale in listOf(false, true)) {
                val young = HdAssetRegistry.resolveProtagonistPortraitResId(culture, isFemale, age = 22)
                val prime = HdAssetRegistry.resolveProtagonistPortraitResId(culture, isFemale, age = 40)
                val veteran = HdAssetRegistry.resolveProtagonistPortraitResId(culture, isFemale, age = 54)
                val elder = HdAssetRegistry.resolveProtagonistPortraitResId(culture, isFemale, age = 68)

                assertTrue(
                    "Young portrait must differ from elder portrait for $culture isFemale=$isFemale",
                    young != elder
                )
                assertTrue(
                    "Young portrait must differ from prime portrait for $culture isFemale=$isFemale",
                    young != prime
                )
                assertTrue(
                    "Young portrait must differ from veteran portrait for $culture isFemale=$isFemale",
                    young != veteran
                )
            }
        }
        val empireYoung = HdAssetRegistry.resolveProtagonistPortraitResId(CultureId.EMPIRE, isFemale = false, age = 22)
        val empireElder = HdAssetRegistry.resolveProtagonistPortraitResId(CultureId.EMPIRE, isFemale = false, age = 68)
        assertTrue("Empire male protagonist must start young, not with the elder portrait", empireYoung != empireElder)
        assertTrue("Empire male young protagonist must not use old index 34 portrait", empireYoung != R.drawable.img_portrait_m_34)
    }
}
