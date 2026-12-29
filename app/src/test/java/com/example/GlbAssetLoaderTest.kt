package com.example

import com.example.data.WorldCatalog
import com.example.model.CultureId
import com.example.model.TroopFormation
import com.example.model.WeaponKind
import com.example.ui.render3d.GlbAssetLoader
import com.example.ui.render3d.IroncrownAssetCatalog
import com.example.ui.render3d.MedievalCharacterSculptor
import com.example.ui.render3d.MedievalModelLibrary
import com.example.ui.render3d.PbrMaterialBank
import com.example.ui.render3d.ProceduralRigBank
import com.example.ui.render3d.TroopModelBlueprint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

class GlbAssetLoaderTest {

    @Test
    fun legacyGraphicAndMeshAssetsAreCompletelyRemoved() {
        val drawableDir = listOf(
            File("app/src/main/res/drawable"),
            File("src/main/res/drawable"),
            File("../app/src/main/res/drawable")
        ).firstOrNull { it.isDirectory }
        assertNotNull("Could not locate res/drawable directory", drawableDir)
        val remainingDrawables = drawableDir!!.listFiles()?.map { it.name }?.sorted() ?: emptyList()
        assertEquals(
            "Only adaptive launcher icon XMLs should remain in res/drawable",
            listOf("ic_launcher_background.xml", "ic_launcher_foreground.xml"),
            remainingDrawables
        )

        val nodpiDir = File(drawableDir.parentFile, "drawable-nodpi")
        assertTrue("Expected res/drawable-nodpi directory for pure HD images", nodpiDir.isDirectory)
        val nodpiFiles = nodpiDir.listFiles()?.map { it.name }?.sorted() ?: emptyList()
        val unexpectedNodpi = nodpiFiles.filterNot { name ->
            name.startsWith("img_") && (name.endsWith(".jpg") || name.endsWith(".png"))
        }
        assertTrue(
            "Only pure HD img_* drawables should exist in res/drawable-nodpi, found: $unexpectedNodpi",
            unexpectedNodpi.isEmpty()
        )
        assertTrue("Expected HD img_* drawables in res/drawable-nodpi", nodpiFiles.isNotEmpty())

        val assetsDir = listOf(
            File("app/src/main/assets"),
            File("src/main/assets"),
            File("../app/src/main/assets")
        ).firstOrNull { it.isDirectory }
        if (assetsDir != null) {
            val ironcrownDir = File(assetsDir, "ironcrown")
            assertFalse("Legacy assets/ironcrown directory must be deleted", ironcrownDir.exists())
        }
    }

    @Test
    fun proceduralRigBankBuildsAllCharactersAndHorsesWithoutAssets() {
        val checkedPaths = LinkedHashSet<String>()
        val empireHints = listOf("north_guard", "south_palatine", "west_legionary")

        for (culture in CultureId.entries) {
            val hints = if (culture == CultureId.EMPIRE) empireHints else listOf("${culture.name.lowercase()}_unit")
            for (hint in hints) {
                for (formation in TroopFormation.entries) {
                    for (tier in listOf(1, 3, 5)) {
                        for (wk in WeaponKind.entries) {
                            checkedPaths += IroncrownAssetCatalog.resolveCharacterGlbPath(
                                culture = culture,
                                formation = formation,
                                tier = tier,
                                isHero = false,
                                isCommanderLord = false,
                                isCrossbow = formation == TroopFormation.ARCHERS && tier == 3,
                                isAntiCavalry = wk == WeaponKind.POLEARM,
                                weaponKind = wk,
                                unitIdOrName = hint
                            )
                        }
                        checkedPaths += IroncrownAssetCatalog.resolveCharacterGlbPath(
                            culture = culture,
                            formation = formation,
                            tier = 6,
                            isHero = true,
                            isCommanderLord = true,
                            unitIdOrName = hint
                        )
                    }
                }
            }
        }

        assertTrue("Expected broad set of procedural unit keys, got ${checkedPaths.size}", checkedPaths.size >= 48)
        for (path in checkedPaths) {
            val model = ProceduralRigBank.buildSkinnedModelForPath(path)
            assertTrue("No vertices for $path", model.vertices.isNotEmpty())
            assertEquals("Vertices must align to 20-float skinned stride for $path", 0, model.vertices.size % GlbAssetLoader.SKINNED_STRIDE_FLOATS)
            assertTrue("No indices for $path", model.indices.isNotEmpty())
            assertEquals("Expected 20-bone humanoid rig for $path", 20, model.jointCount)
            assertTrue("Expected run and attack clips for $path", model.animations.containsKey("run") && model.animations.containsKey("attack"))
        }

        // Verify all 5 procedural warhorse variants
        assertEquals(5, IroncrownAssetCatalog.horseFiles.size)
        for (hPath in IroncrownAssetCatalog.horseFiles) {
            val horse = ProceduralRigBank.buildSkinnedModelForPath(hPath)
            assertTrue("Horse flag false for $hPath", horse.isHorse)
            assertEquals("Expected 16-bone equine rig for $hPath", 16, horse.jointCount)
            assertTrue("Missing gallop animation for $hPath", horse.animations.containsKey("gallop"))
            assertFalse("Horse should not report baked weapon", horse.hasBakedWeapon)
            assertFalse("Horse should not report baked shield", horse.hasBakedShield)
        }
    }

    @Test
    fun skeletalEvaluatorProducesValidBindAndAnimatedTransforms() {
        val heavy = ProceduralRigBank.buildSkinnedModelForPath("ironcrown/characters/vlandia_heavy_infantry.glb")
        assertFalse("Procedural knight attaches dedicated weapon mesh", heavy.hasBakedWeapon)
        assertFalse("Procedural knight attaches dedicated shield mesh", heavy.hasBakedShield)
        assertTrue("Sculpted heavy knight should have detailed geometry", heavy.vertices.size / GlbAssetLoader.SKINNED_STRIDE_FLOATS > 1500)

        val scratchLocal = FloatArray(16)
        val scratchWorld = FloatArray(GlbAssetLoader.MAX_JOINTS * 16)
        val outSkin = FloatArray(GlbAssetLoader.MAX_JOINTS * 16)
        val handR = FloatArray(16)
        val handL = FloatArray(16)

        // Idle pose at t=0 yields finite near-bind skinning matrices
        GlbAssetLoader.evaluateJointMatrices(
            model = heavy,
            clipName = "idle",
            timeSec = 0f,
            loop = true,
            scratchLocal = scratchLocal,
            scratchWorld = scratchWorld,
            outSkinMats = outSkin,
            mountedRider = false,
            outRightHandMat = handR,
            outLeftHandMat = handL
        )
        assertTrue(outSkin.all { it.isFinite() })
        for (j in 0 until heavy.jointCount) {
            val o = j * 16
            assertEquals("diag[0] on joint $j", 1f, outSkin[o + 0], 0.05f)
            assertEquals("diag[5] on joint $j", 1f, outSkin[o + 5], 0.05f)
            assertEquals("diag[10] on joint $j", 1f, outSkin[o + 10], 0.05f)
            assertEquals("transX on joint $j", 0f, outSkin[o + 12], 0.15f)
            assertEquals("transY on joint $j", 0f, outSkin[o + 13], 0.15f)
            assertEquals("transZ on joint $j", 0f, outSkin[o + 14], 0.15f)
        }

        // Active run cycle + mounted straddle produces finite non-zero joint displacement
        GlbAssetLoader.evaluateJointMatrices(
            model = heavy,
            clipName = "run",
            timeSec = 0.25f,
            loop = true,
            scratchLocal = scratchLocal,
            scratchWorld = scratchWorld,
            outSkinMats = outSkin,
            mountedRider = true,
            gallopRollRad = 0.04f,
            outRightHandMat = handR,
            outLeftHandMat = handL
        )
        assertTrue(outSkin.all { it.isFinite() })
        val pelvisDrop = outSkin[1 * 16 + 13]
        assertTrue("Mounted pelvis should lower onto saddle (got $pelvisDrop)", pelvisDrop < -0.05f)
        val rightHandMoved = abs(handR[12]) + abs(handR[13]) + abs(handR[14]) + abs(handR[0] - 1f)
        assertTrue("Run animation should move right hand", rightHandMoved > 0.01f)
    }

    @Test
    fun stylizedMaterialBankAndLowPolyModelLibraryPrewarmWithoutAssets() {
        val albedoLayers = PbrMaterialBank.getOrBuildLayers(null)
        val pbrLayers = PbrMaterialBank.getOrBuildPbrParamLayers(null)
        assertEquals(26, albedoLayers.size)
        assertEquals(26, pbrLayers.size)
        assertNotNull(PbrMaterialBank.matLayerForGlbMaterial("worn_steel"))
        for (i in albedoLayers.indices) {
            assertEquals(
                "Layer $i albedo size must match TEX_SIZE RGBA",
                PbrMaterialBank.TEX_SIZE * PbrMaterialBank.TEX_SIZE * 4,
                albedoLayers[i].size
            )
            assertEquals(
                "Layer $i PBR param size must match PBR_PARAM_SIZE RGBA",
                PbrMaterialBank.PBR_PARAM_SIZE * PbrMaterialBank.PBR_PARAM_SIZE * 4,
                pbrLayers[i].size
            )
        }
        // Solid low-poly canopy layers must be opaque (alpha == 255)
        assertEquals(255, albedoLayers[PbrMaterialBank.MAT_FOLIAGE_CARD.toInt()][3].toInt() and 0xFF)
        assertEquals(255, albedoLayers[PbrMaterialBank.MAT_PINE_FOLIAGE.toInt()][3].toInt() and 0xFF)

        // Ensure procedural prop/building library prewarms with zero Context or asset reads
        MedievalModelLibrary.prewarm(null)
    }

    @Test
    fun everyTroopInWorldCatalogHasDedicatedValid3DModel() {
        val troops = WorldCatalog.troops
        assertTrue("Expected at least 115 troops, got ${troops.size}", troops.size >= 115)

        val charRig = ProceduralRigBank.buildHumanoidRigTemplate()
        val horseRig = ProceduralRigBank.buildEquineRigTemplate()

        val signatures = HashSet<String>()
        for ((troopId, troop) in troops) {
            val spec = TroopModelBlueprint.unitSpecs[troopId]
            assertNotNull("Missing dedicated TroopModelSpec for $troopId (${troop.name})", spec)
            spec!!
            val sig = "${spec.helmet}|${spec.crest}|${spec.armor}|${spec.pauldrons}|${spec.back}|${spec.face}|${spec.torsoMat}|${spec.hasPteruges}|${spec.hasTassets}|${spec.hasQuiver}|${spec.hasSash}|${spec.tabardStyle}|${spec.skirtLength}|${spec.heightScale}"
            signatures.add(sig)

            val (verts, indices) = MedievalCharacterSculptor.buildHumanoidForSpec(
                spec = spec,
                jointNames = charRig.jointNames,
                parentIndices = charRig.parentIndices,
                bindTranslations = charRig.bindTranslations,
                bindRotations = charRig.bindRotations
            )
            assertTrue("Empty vertices for $troopId", verts.isNotEmpty())
            assertTrue("Empty indices for $troopId", indices.isNotEmpty())
            assertEquals("Stride mismatch for $troopId", 0, verts.size % GlbAssetLoader.SKINNED_STRIDE_FLOATS)
            val vCount = verts.size / GlbAssetLoader.SKINNED_STRIDE_FLOATS
            assertTrue("Expected detailed sculpted mesh for $troopId, got $vCount verts", vCount >= 1000)

            val step = (vCount / 10).coerceAtLeast(1)
            for (vi in 0 until vCount step step) {
                val b = vi * GlbAssetLoader.SKINNED_STRIDE_FLOATS
                assertTrue("Non-finite pos in $troopId", verts[b].isFinite() && verts[b + 1].isFinite() && verts[b + 2].isFinite())
                val nLen = sqrt(verts[b + 3] * verts[b + 3] + verts[b + 4] * verts[b + 4] + verts[b + 5] * verts[b + 5])
                assertEquals("Non-unit normal in $troopId", 1f, nLen, 0.02f)
                val wSum = verts[b + 16] + verts[b + 17] + verts[b + 18] + verts[b + 19]
                assertEquals("Weights must sum to 1 in $troopId", 1f, wSum, 0.01f)
            }

            if (troop.isMounted) {
                val hSpec = TroopModelBlueprint.resolveHorseFromAssetPath("warhorse_bay")
                val (hVerts, hIdx) = MedievalCharacterSculptor.buildHorseForSpec(
                    spec = hSpec,
                    jointNames = horseRig.jointNames,
                    parentIndices = horseRig.parentIndices,
                    bindTranslations = horseRig.bindTranslations,
                    bindRotations = horseRig.bindRotations
                )
                assertTrue("Empty horse mesh for $troopId", hVerts.isNotEmpty() && hIdx.isNotEmpty())
            }
        }

        // Verify all 6 culture Heroes and Lords build cleanly too
        for (c in CultureId.entries) {
            for (spec in listOf(
                TroopModelBlueprint.heroSpecForCulture(c),
                TroopModelBlueprint.lordSpecForCulture(c)
            )) {
                val (verts, indices) = MedievalCharacterSculptor.buildHumanoidForSpec(
                    spec = spec,
                    jointNames = charRig.jointNames,
                    parentIndices = charRig.parentIndices,
                    bindTranslations = charRig.bindTranslations,
                    bindRotations = charRig.bindRotations
                )
                assertTrue("Empty hero/lord mesh for ${spec.specKey}", verts.isNotEmpty() && indices.isNotEmpty())
            }
        }
        assertTrue("Expected highly varied distinct silhouettes across ${troops.size} units, got ${signatures.size}", signatures.size >= troops.size - 2)
    }
}
