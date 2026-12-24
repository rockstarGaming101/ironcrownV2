package com.example

import com.example.ui.render3d.PbrMaterialBank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PbrMaterialBankTest {

    @Test
    fun allAlbedoAndPbrLayersMatch128x128Spec() {
        val albedo = PbrMaterialBank.getOrBuildLayers(null)
        val pbr = PbrMaterialBank.getOrBuildPbrParamLayers(null)
        val expectedBytes = PbrMaterialBank.TEX_SIZE * PbrMaterialBank.TEX_SIZE * 4

        assertEquals(128, PbrMaterialBank.TEX_SIZE)
        assertEquals(128, PbrMaterialBank.PBR_PARAM_SIZE)
        assertEquals(PbrMaterialBank.LAYER_COUNT, albedo.size)
        assertEquals(PbrMaterialBank.LAYER_COUNT, pbr.size)

        for (i in 0 until PbrMaterialBank.LAYER_COUNT) {
            assertEquals("Albedo layer $i size", expectedBytes, albedo[i].size)
            assertEquals("PBR layer $i size", expectedBytes, pbr[i].size)
        }
    }

    @Test
    fun keyMaterialsEncodeTactileMicroNormals() {
        val pbr = PbrMaterialBank.getOrBuildPbrParamLayers(null)
        val texturedLayers = intArrayOf(
            PbrMaterialBank.MAT_STONE.toInt(),
            PbrMaterialBank.MAT_WOOD_LEATHER.toInt(),
            PbrMaterialBank.MAT_CHAINMAIL.toInt(),
            PbrMaterialBank.MAT_LAMELLAR.toInt(),
            PbrMaterialBank.MAT_GAMBESON.toInt(),
            PbrMaterialBank.MAT_ROOF_SHINGLE.toInt()
        )
        for (layer in texturedLayers) {
            val bytes = pbr[layer]
            var nonNeutralCount = 0
            var i = 0
            while (i < bytes.size) {
                val nx = bytes[i + 2].toInt() and 0xFF
                val ny = bytes[i + 3].toInt() and 0xFF
                if (kotlin.math.abs(nx - 128) > 4 || kotlin.math.abs(ny - 128) > 4) {
                    nonNeutralCount++
                }
                i += 4
            }
            assertTrue("Layer $layer should encode non-flat tangent micro-normals", nonNeutralCount > 500)
        }

        // Smoke & skin stay smooth/neutral so silhouettes remain clean
        val smoke = pbr[PbrMaterialBank.MAT_SMOKE.toInt()]
        assertEquals(128, smoke[2].toInt() and 0xFF)
        assertEquals(128, smoke[3].toInt() and 0xFF)
    }
}
