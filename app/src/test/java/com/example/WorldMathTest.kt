package com.example

import com.example.model.BattleType
import com.example.ui.render3d.WorldMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldMathTest {

    @Test
    fun `campaign terrain height is finite and elevated on walkable land`() {
        val centerH = WorldMath.campaignTerrainHeight(1600f, 1400f)
        assertTrue("Expected terrain height to be finite and >= -3, got $centerH", centerH.isFinite() && centerH >= -3f)
    }

    @Test
    fun `battle terrain height varies realistically without NaNs`() {
        for (type in BattleType.entries) {
            val h1 = WorldMath.battleTerrainHeight(type, 800f, 600f, 1600f, 1200f)
            val h2 = WorldMath.battleTerrainHeight(type, 250f, 250f, 1600f, 1200f)
            assertTrue("Expected finite height for $type", h1.isFinite() && h2.isFinite())
        }
    }

    @Test
    fun `campaign and battle terrain LUTs match exact heights cleanly`() {
        WorldMath.prewarmCampaignTerrain()
        val campSamples = listOf(
            600f to 960f,   // Vlandia
            1600f to 1400f, // Central / sea
            1135f to 675f,  // Battania
            2890f to 620f,  // Khuzait
            1782f to 1875f  // Aserai oasis river
        )
        for ((x, z) in campSamples) {
            val lutH = WorldMath.campaignGroundBedHeight(x, z)
            val exactH = WorldMath.campaignGroundBedHeightExact(x, z)
            assertTrue("Campaign LUT height at ($x,$z) must be finite", lutH.isFinite() && exactH.isFinite())
            assertEquals("Campaign LUT deviation too high at ($x,$z)", exactH, lutH, 2.5f)
        }

        val battleSamples = listOf(
            800f to 600f,
            320f to 450f,
            1240f to 920f
        )
        for (type in BattleType.entries) {
            for ((x, z) in battleSamples) {
                val lutH = WorldMath.battleTerrainHeight(type, x, z, 1600f, 1200f)
                val exactH = WorldMath.battleTerrainHeightExact(type, x, z, 1600f, 1200f)
                assertTrue("Battle LUT height for $type must be finite", lutH.isFinite() && exactH.isFinite())
                assertEquals("Battle LUT deviation too high for $type at ($x,$z)", exactH, lutH, 0.75f)
            }
        }
    }

    @Test
    fun `argbToRgb01 converts packed hex accurately`() {
        val (r, g, b) = WorldMath.argbToRgb01(0xFF8040C0L)
        assertEquals(128f / 255f, r, 0.01f)
        assertEquals(64f / 255f, g, 0.01f)
        assertEquals(192f / 255f, b, 0.01f)
        assertEquals(r, WorldMath.argbR(0xFF8040C0L), 0.0001f)
        assertEquals(g, WorldMath.argbG(0xFF8040C0L), 0.0001f)
        assertEquals(b, WorldMath.argbB(0xFF8040C0L), 0.0001f)
    }

    @Test
    fun `warhorse foreleg and hindleg skeletal chains rest cleanly at ground level and match setModelMatrix`() {
        val out = FloatArray(3)
        val mat = FloatArray(16)
        val scale = 6.05f
        val yaw = -0.85f
        val gy = 4.2f

        // Foreleg: shoulder (0.58, 1.06, +0.148) -> knee (0, -0.44, 0) -> hoof (0, -0.62, 0)
        WorldMath.localToWorldOut(10f, gy, 20f, yaw, 0f, 0f, scale, 0.58f, 1.06f, 0.148f, out)
        WorldMath.localToWorldOut(out[0], out[1], out[2], yaw, 0f, 0f, scale, 0f, -0.44f, 0f, out)
        WorldMath.localToWorldOut(out[0], out[1], out[2], yaw, 0f, 0f, scale, 0f, -0.62f, 0f, out)
        assertEquals(gy, out[1], 0.005f)

        // Hindleg: hip (-0.62, 1.12, -0.158) -> hock (-0.125, -0.500, 0) -> hoof (0, -0.620, 0)
        WorldMath.localToWorldOut(10f, gy, 20f, yaw, 0f, 0f, scale, -0.62f, 1.12f, -0.158f, out)
        WorldMath.localToWorldOut(out[0], out[1], out[2], yaw, 0f, 0f, scale, -0.125f, -0.500f, 0f, out)
        WorldMath.localToWorldOut(out[0], out[1], out[2], yaw, 0f, 0f, scale, 0f, -0.620f, 0f, out)
        assertEquals(gy, out[1], 0.005f)

        // Verify localToWorldOut matches setModelMatrix rotation/translation/scale exactly
        val pitch = 0.18f
        val roll = -0.27f
        val lx = 0.43f; val ly = -0.29f; val lz = 0.19f
        WorldMath.setModelMatrix(mat, 0, 12f, 3f, -8f, yaw, pitch, roll, scale, scale, scale)
        val expectedX = mat[0] * lx + mat[4] * ly + mat[8] * lz + mat[12]
        val expectedY = mat[1] * lx + mat[5] * ly + mat[9] * lz + mat[13]
        val expectedZ = mat[2] * lx + mat[6] * ly + mat[10] * lz + mat[14]
        WorldMath.localToWorldOut(12f, 3f, -8f, yaw, pitch, roll, scale, lx, ly, lz, out)
        assertEquals(expectedX, out[0], 0.002f)
        assertEquals(expectedY, out[1], 0.002f)
        assertEquals(expectedZ, out[2], 0.002f)
    }
}
