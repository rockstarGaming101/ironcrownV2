package com.example

import com.example.data.WorldCatalog
import com.example.model.CultureId
import com.example.ui.render3d.TroopModelBlueprint
import com.example.ui.render3d.TroopPortraitRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Arrays

class TroopPortraitRendererTest {

    @Test
    fun allTroopsHaveUniqueBlueprintsAndDedicatedPortraits() {
        val troops = WorldCatalog.troops.values.toList()
        assertTrue("Expected at least 100 troops in WorldCatalog, got ${troops.size}", troops.size >= 100)

        val missingBlueprints = troops.filter { !TroopModelBlueprint.unitSpecs.containsKey(it.id) }.map { it.id }
        assertTrue("Missing TroopModelBlueprint entries for: $missingBlueprints", missingBlueprints.isEmpty())

        val hashes = mutableSetOf<Int>()
        val expectedPixels = TroopPortraitRenderer.PORTRAIT_WIDTH * TroopPortraitRenderer.PORTRAIT_HEIGHT

        for (troop in troops) {
            val pixels = TroopPortraitRenderer.getOrRenderPixels(troop)
            assertEquals("Unexpected pixel count for ${troop.id}", expectedPixels, pixels.size)

            // Verify portrait has meaningful tonal contrast (not blank/all-black/all-flat background)
            var minLum = 255
            var maxLum = 0
            for (i in pixels.indices step 7) {
                val c = pixels[i]
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val lum = (r * 3 + g * 6 + b) / 10
                if (lum < minLum) minLum = lum
                if (lum > maxLum) maxLum = lum
            }
            val contrast = maxLum - minLum
            assertTrue(
                "Portrait for ${troop.id} appears flat/blank (minLum=$minLum, maxLum=$maxLum)",
                contrast >= 45
            )

            // Verify every single unit generates a unique portrait
            val hash = Arrays.hashCode(pixels)
            assertTrue("Duplicate portrait hash detected for ${troop.id}", hashes.add(hash))
        }
        assertEquals(troops.size, hashes.size)
    }

    @Test
    fun allCultureUpgradeRootsAndTargetsExistInCatalog() {
        val catalog = WorldCatalog.troops
        for (culture in CultureId.entries) {
            val commonRoot = WorldCatalog.starterRecruitFor(culture)
            val nobleRoot = WorldCatalog.nobleRecruitFor(culture)
            assertTrue("Missing common root $commonRoot for $culture", catalog.containsKey(commonRoot))
            assertTrue("Missing noble root $nobleRoot for $culture", catalog.containsKey(nobleRoot))
        }
        for (troop in catalog.values) {
            for (targetId in troop.upgradeOptions) {
                assertTrue(
                    "Troop ${troop.id} upgrades to missing troop id $targetId",
                    catalog.containsKey(targetId)
                )
            }
        }
    }
}
