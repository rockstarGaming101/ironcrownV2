package com.example.ui.render3d

import android.opengl.Matrix
import com.example.data.CalradiaNavGraph
import com.example.data.WorldCatalog
import com.example.model.BattleBiome
import com.example.model.BattleType
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.*

object WorldMath {

    private val settlementHeightCache = ConcurrentHashMap<String, Float>(256)

    private const val CAMP_COLS = 240
    private const val CAMP_ROWS = 160
    private const val CAMP_DX = WorldCatalog.MAP_WIDTH / CAMP_COLS
    private const val CAMP_DZ = WorldCatalog.MAP_HEIGHT / CAMP_ROWS

    private const val BATTLE_COLS = 160
    private const val BATTLE_ROWS = 100

    private data class BattleGridKey(
        val type: BattleType,
        val arenaW: Float,
        val arenaH: Float,
        val biome: BattleBiome,
        val terrainSeed: Int
    )
    private class BattleHeightGrid(
        val arenaW: Float,
        val arenaH: Float,
        val dx: Float,
        val dz: Float,
        val data: FloatArray
    )

    private val battleHeightGrids = ConcurrentHashMap<BattleGridKey, BattleHeightGrid>(16)

    private val forestZones = listOf(
        595f to 530f, 650f to 620f, 745f to 560f, 930f to 545f,
        995f to 630f, 1095f to 575f, 1280f to 670f, 1140f to 895f,
        1005f to 810f, 1330f to 495f, 1620f to 360f, 1900f to 325f,
        2280f to 370f, 770f to 1120f, 610f to 1010f,
        480f to 680f, 720f to 960f, 1540f to 760f, 1780f to 430f, 2080f to 410f
    )

    fun resolveBattleBiome(worldX: Float, worldY: Float): BattleBiome {
        val x = worldX.coerceIn(0f, WorldCatalog.MAP_WIDTH)
        val z = worldY.coerceIn(0f, WorldCatalog.MAP_HEIGHT)
        if (distanceToRiver(x, z) < 58f) return BattleBiome.COASTAL_RIVER
        if (z < 430f && x in 600f..2650f) return BattleBiome.SNOW_TUNDRA
        if (z > 1490f) return BattleBiome.DESERT
        if (campaignGroundBedHeightExact(x, z) > 13.5f) return BattleBiome.HIGHLANDS
        for ((mx, mz, mr) in mountainRidges) {
            val dx = x - mx
            val dz = z - mz
            if (dx * dx + dz * dz < (mr * 0.95f) * (mr * 0.95f)) return BattleBiome.HIGHLANDS
        }
        if (x > 2440f && z < 1380f) return BattleBiome.STEPPE
        for ((fx, fz) in forestZones) {
            val dx = x - fx
            val dz = z - fz
            if (dx * dx + dz * dz < 125f * 125f) return BattleBiome.FOREST
        }
        return BattleBiome.PLAINS
    }

    fun terrainSeedForLocation(worldX: Float, worldY: Float): Int =
        (((worldX * 0.37f).toInt() * 73856093) xor ((worldY * 0.53f).toInt() * 19349663)) and 0x7FFF

    fun battleWaterLevel(battleType: BattleType, biome: BattleBiome): Float =
        if (battleType != BattleType.TOURNAMENT &&
            battleType != BattleType.SIEGE_ASSAULT &&
            battleType != BattleType.SIEGE_DEFENSE &&
            biome == BattleBiome.COASTAL_RIVER
        ) 1.65f else -99f

    private val campaignBedLut: FloatArray by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val stride = CAMP_COLS + 1
        val data = FloatArray(stride * (CAMP_ROWS + 1))
        for (iz in 0..CAMP_ROWS) {
            val z = iz * CAMP_DZ
            val rowOff = iz * stride
            for (ix in 0..CAMP_COLS) {
                val x = ix * CAMP_DX
                data[rowOff + ix] = campaignGroundBedHeightExact(x, z)
            }
        }
        data
    }

    fun prewarmCampaignTerrain() {
        campaignBedLut
    }

    private val mountainRidges = listOf(
        // Northern Sturgia-Battania alpine spine
        Triple(860f, 415f, 96f),
        Triple(1050f, 370f, 114f),
        Triple(1240f, 375f, 100f),
        Triple(1530f, 395f, 108f),
        Triple(1980f, 380f, 102f),
        Triple(2290f, 440f, 94f),
        Triple(2570f, 360f, 104f),
        // Western Battanian highlands
        Triple(875f, 695f, 88f),
        Triple(895f, 875f, 82f),
        Triple(945f, 1045f, 84f),
        // Central Imperial Massif
        Triple(1390f, 690f, 92f),
        Triple(1380f, 855f, 86f),
        Triple(1295f, 1020f, 80f),
        // Eastern Khuzait Steppe Escarpment
        Triple(2475f, 665f, 90f),
        Triple(2495f, 825f, 86f),
        Triple(2505f, 1035f, 88f),
        Triple(2610f, 1225f, 92f),
        // Southern Aserai Sand & Crag Range
        Triple(1330f, 1980f, 78f),
        Triple(1670f, 2110f, 84f),
        Triple(2060f, 1965f, 82f),
        Triple(2490f, 1995f, 86f),
        Triple(2820f, 1795f, 90f)
    )

    private val riverPolylines: List<List<Pair<Float, Float>>> = listOf(
        // Ocs / Pravend River (flows through br_pravend_river 785,775 -> 855,805)
        listOf(930f to 620f, 855f to 705f, 820f to 790f, 780f to 925f, 695f to 1090f, 555f to 1290f, 395f to 1475f),
        // Omor River (flows through br_omor_river 1435,340 -> 1515,370)
        listOf(1535f to 430f, 1475f to 355f, 1445f to 255f, 1435f to 165f),
        // Lycaron River (flows through br_lycaron_river 1915,1065 -> 2005,1095)
        listOf(1900f to 915f, 1945f to 995f, 1960f to 1080f, 1945f to 1225f, 1915f to 1410f),
        // Steppe River (flows through br_steppe_river 2875,595 -> 2955,625 to Salt Lake)
        listOf(2715f to 450f, 2835f to 525f, 2915f to 610f, 2975f to 730f, 2997f to 845f),
        // Odokh River (drains Salt Lake through br_odokh_river 2795,1135 -> 2875,1165 to Perassic Sea)
        listOf(2997f to 845f, 2910f to 1015f, 2835f to 1150f, 2735f to 1270f, 2660f to 1345f),
        // Sanala Oasis River (flows through br_sanala_oasis 1740,1855 -> 1825,1895)
        listOf(1685f to 2095f, 1740f to 1980f, 1782f to 1875f, 1745f to 1780f, 1710f to 1710f)
    )

    private val riverBounds: Array<FloatArray> = Array(riverPolylines.size) { rIdx ->
        val pts = riverPolylines[rIdx]
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minZ = Float.MAX_VALUE
        var maxZ = -Float.MAX_VALUE
        for ((px, pz) in pts) {
            if (px < minX) minX = px
            if (px > maxX) maxX = px
            if (pz < minZ) minZ = pz
            if (pz > maxZ) maxZ = pz
        }
        floatArrayOf(minX - 40f, maxX + 40f, minZ - 40f, maxZ + 40f)
    }

    private fun distanceToRiver(x: Float, z: Float): Float {
        var minD2 = 9999f * 9999f
        for (rIdx in riverPolylines.indices) {
            val b = riverBounds[rIdx]
            if (x < b[0] || x > b[1] || z < b[2] || z > b[3]) continue
            val river = riverPolylines[rIdx]
            for (i in 0 until river.lastIndex) {
                val (x1, z1) = river[i]
                val (x2, z2) = river[i + 1]
                val vx = x2 - x1
                val vz = z2 - z1
                val lenSq = vx * vx + vz * vz
                if (lenSq < 1e-3f) continue
                val t = (((x - x1) * vx + (z - z1) * vz) / lenSq).coerceIn(0f, 1f)
                val dx = x - (x1 + t * vx)
                val dz = z - (z1 + t * vz)
                val d2 = dx * dx + dz * dz
                if (d2 < minD2) minD2 = d2
            }
        }
        val meander = sin(x * 0.022f + z * 0.017f) * 7.5f
        return (sqrt(minD2) + meander * 0.45f).coerceAtLeast(0f)
    }

    /**
     * Terrain bed elevation used for rendering the landscape mesh (carves sea straits and river valleys
     * cleanly underneath every stone bridge). Backed by a precomputed bilinear LUT.
     */
    fun campaignGroundBedHeight(x: Float, z: Float): Float {
        val lut = campaignBedLut
        val fx = (x / CAMP_DX).coerceIn(0f, CAMP_COLS - 0.0001f)
        val fz = (z / CAMP_DZ).coerceIn(0f, CAMP_ROWS - 0.0001f)
        val ix = fx.toInt().coerceIn(0, CAMP_COLS - 1)
        val iz = fz.toInt().coerceIn(0, CAMP_ROWS - 1)
        val tx = fx - ix
        val tz = fz - iz
        val stride = CAMP_COLS + 1
        val idx00 = iz * stride + ix
        val h00 = lut[idx00]
        val h10 = lut[idx00 + 1]
        val h01 = lut[idx00 + stride]
        val h11 = lut[idx00 + stride + 1]
        val top = h00 + (h10 - h00) * tx
        val bot = h01 + (h11 - h01) * tx
        return top + (bot - top) * tz
    }

    fun campaignGroundBedHeightExact(x: Float, z: Float): Float {
        val onBridge = CalradiaNavGraph.isPointOnBridge(x, z)
        if (!CalradiaNavGraph.isWalkableLand(x, z) || (onBridge && CalradiaNavGraph.isPointNearRoad(x, z, 18f) && !isInteriorLand(x, z))) {
            return -2.8f
        }
        val roll = sin(x * 0.0052f) * cos(z * 0.0058f) * 2.5f +
            sin(x * 0.0115f + 0.8f) * sin(z * 0.0105f) * 1.25f +
            cos((x - z) * 0.021f) * 0.65f
        var ridge = 0f
        for ((mx, mz, mr) in mountainRidges) {
            val dx = x - mx
            val dz = z - mz
            val d2 = dx * dx + dz * dz
            val r2 = mr * mr * 1.65f
            if (d2 < r2) {
                val t = 1f - sqrt(d2 / r2)
                val crag = 0.78f + 0.22f * abs(sin(x * 0.045f + z * 0.038f))
                ridge += t * t * 25f * crag
            }
        }
        val roadFlatten = if (CalradiaNavGraph.isPointNearRoad(x, z, 28f)) 0.36f else 1.0f
        var plateau = 3.7f + max(0f, roll * 0.88f) + ridge * roadFlatten

        // Carve sinuous river valleys that pass cleanly under river bridges
        val rDist = distanceToRiver(x, z)
        if (rDist < 26f) {
            val protectRoad = !onBridge && CalradiaNavGraph.isPointNearRoad(x, z, 22f)
            if (!protectRoad) {
                val t = (1f - (rDist / 26f)).coerceIn(0f, 1f)
                val smooth = t * t * (3f - 2f * t)
                val riverBed = -1.7f
                plateau = plateau * (1f - smooth) + riverBed * smooth
                return plateau.coerceIn(-2.8f, 48f)
            }
        }
        return plateau.coerceIn(2.6f, 48f)
    }

    private fun isInteriorLand(x: Float, z: Float): Boolean {
        // Sea strait bridges (Ortysia-Quyaz & Danustica-Fulq) lie outside the interior river set
        return distanceToRiver(x, z) < 32f
    }

    /**
     * Walkable ground elevation for units, towns, trees, and parties (rides atop bridge decks at 3.5f).
     */
    fun campaignTerrainHeight(x: Float, z: Float): Float {
        if (CalradiaNavGraph.isPointOnBridge(x, z)) return 3.5f
        return campaignGroundBedHeight(x, z)
    }

    fun cachedSettlementTerrainHeight(settlementId: String, x: Float, z: Float): Float {
        settlementHeightCache[settlementId]?.let { return it }
        val h = campaignTerrainHeight(x, z)
        settlementHeightCache[settlementId] = h
        return h
    }

    private fun getOrBuildBattleGrid(
        battleType: BattleType,
        arenaW: Float,
        arenaH: Float,
        biome: BattleBiome,
        terrainSeed: Int
    ): BattleHeightGrid {
        val key = BattleGridKey(battleType, arenaW, arenaH, biome, terrainSeed)
        battleHeightGrids[key]?.let { return it }
        if (battleHeightGrids.size > 12) {
            battleHeightGrids.clear()
        }
        val dx = arenaW / BATTLE_COLS
        val dz = arenaH / BATTLE_ROWS
        val stride = BATTLE_COLS + 1
        val data = FloatArray(stride * (BATTLE_ROWS + 1))
        for (iz in 0..BATTLE_ROWS) {
            val z = iz * dz
            val rowOff = iz * stride
            for (ix in 0..BATTLE_COLS) {
                data[rowOff + ix] = battleTerrainHeightExact(battleType, ix * dx, z, arenaW, arenaH, biome, terrainSeed)
            }
        }
        val built = BattleHeightGrid(arenaW, arenaH, dx, dz, data)
        val prev = battleHeightGrids.putIfAbsent(key, built)
        return prev ?: built
    }

    fun battleTerrainHeight(
        battleType: BattleType,
        x: Float,
        z: Float,
        arenaW: Float,
        arenaH: Float,
        biome: BattleBiome = BattleBiome.PLAINS,
        terrainSeed: Int = 0
    ): Float {
        val grid = getOrBuildBattleGrid(battleType, arenaW, arenaH, biome, terrainSeed)
        val fx = (x / grid.dx).coerceIn(0f, BATTLE_COLS - 0.0001f)
        val fz = (z / grid.dz).coerceIn(0f, BATTLE_ROWS - 0.0001f)
        val ix = fx.toInt().coerceIn(0, BATTLE_COLS - 1)
        val iz = fz.toInt().coerceIn(0, BATTLE_ROWS - 1)
        val tx = fx - ix
        val tz = fz - iz
        val stride = BATTLE_COLS + 1
        val idx00 = iz * stride + ix
        val h00 = grid.data[idx00]
        val h10 = grid.data[idx00 + 1]
        val h01 = grid.data[idx00 + stride]
        val h11 = grid.data[idx00 + stride + 1]
        val top = h00 + (h10 - h00) * tx
        val bot = h01 + (h11 - h01) * tx
        return top + (bot - top) * tz
    }

    fun battleTerrainHeightExact(
        battleType: BattleType,
        x: Float,
        z: Float,
        arenaW: Float,
        arenaH: Float,
        biome: BattleBiome = BattleBiome.PLAINS,
        terrainSeed: Int = 0
    ): Float {
        val p1 = ((terrainSeed and 0xFF) / 255f) * 6.283f
        val p2 = (((terrainSeed ushr 8) and 0xFF) / 255f) * 6.283f
        val nx = (x - arenaW * 0.5f) / 480f
        val nz = (z - arenaH * 0.5f) / 340f
        return when (battleType) {
            BattleType.TOURNAMENT -> {
                val cx = arenaW * 0.5f
                val cz = arenaH * 0.5f
                val dist = hypot((x - cx) * 0.78f, z - cz)
                if (dist > 345f) ((dist - 345f) * 0.09f).coerceAtMost(24f) else 0f
            }
            BattleType.SIEGE_ASSAULT, BattleType.SIEGE_DEFENSE -> {
                val wallZ = arenaH * 0.36f
                val ridge = sin(x * 0.0065f + p1 * 0.25f) * 2.4f + cos(z * 0.0085f + p2 * 0.25f) * 1.5f
                val hillSlope = if (z < wallZ) {
                    15.5f
                } else {
                    val t = ((wallZ + 460f - z) / 460f).coerceIn(0f, 1f)
                    t * t * (3f - 2f * t) * 15.5f
                }
                (hillSlope + ridge * 0.40f).coerceIn(0f, 22f)
            }
            BattleType.BANDIT_AMBUSH -> {
                val valley = sin(x * 0.0058f + p1) * cos(z * 0.0062f + p2) * 8.2f +
                    sin((x + z) * 0.0085f + p1 * 0.5f) * 3.1f
                val flatten = exp(-(nz * nz))
                val bankBoost = if (biome == BattleBiome.HIGHLANDS) 5.2f else 0f
                (valley * (1.0f - flatten * 0.42f) + 3.4f + bankBoost * abs(nx).coerceIn(0f, 1.4f)).coerceIn(-2f, 26f)
            }
            BattleType.FIELD_BATTLE -> when (biome) {
                BattleBiome.COASTAL_RIVER -> {
                    val riverCenter = arenaH * 0.50f + sin(x * 0.0038f + p1) * 110f
                    val rd = abs(z - riverCenter)
                    val channel = if (rd < 98f) {
                        val t = (1f - rd / 98f).coerceIn(0f, 1f)
                        -2.9f * t * t * (3f - 2f * t)
                    } else 0f
                    val bank = sin(x * 0.0046f + p2) * cos(z * 0.0042f) * 5.8f +
                        (1f - exp(-((rd - 165f) / 140f).pow(2))) * 4.2f
                    (3.4f + bank + channel).coerceIn(-1.2f, 22f)
                }
                BattleBiome.HIGHLANDS -> {
                    val ridgeZ = arenaH * (0.34f + ((terrainSeed and 15) / 15f) * 0.28f)
                    val crest = exp(-((z - ridgeZ) / 210f).pow(2)) * 13.5f
                    val crags = sin(x * 0.0052f + p1) * cos(z * 0.0056f + p2) * 8.6f +
                        abs(sin(x * 0.011f - z * 0.009f + p1)) * 4.4f
                    (2.8f + crest + crags * 0.72f).coerceIn(0f, 30f)
                }
                BattleBiome.DESERT -> {
                    val dune1 = abs(sin((x * 0.0036f + z * 0.0022f) + p1)) * 9.5f
                    val dune2 = cos((x * 0.0068f - z * 0.0048f) + p2) * 3.4f
                    val flank = (nx * nx) * 3.8f
                    (1.5f + dune1 + dune2 + flank).coerceIn(0f, 24f)
                }
                BattleBiome.SNOW_TUNDRA -> {
                    val drift = sin(x * 0.0048f + p1) * cos(z * 0.0050f + p2) * 7.8f +
                        sin(x * 0.0092f + p2) * 2.9f
                    val shoulder = ((abs(nx) - 0.55f).coerceAtLeast(0f)) * 9.2f
                    (3.2f + drift + shoulder).coerceIn(0f, 26f)
                }
                BattleBiome.FOREST -> {
                    val knoll = sin(x * 0.0055f + p1) * cos(z * 0.0052f + p2) * 7.4f +
                        cos(x * 0.0098f + z * 0.0064f + p1) * 3.4f
                    val centerOpen = exp(-(nx * nx * 0.8f + nz * nz * 0.9f))
                    (3.0f + knoll * (1f - centerOpen * 0.38f)).coerceIn(0f, 22f)
                }
                BattleBiome.STEPPE -> {
                    val swell = sin(x * 0.0028f + p1) * cos(z * 0.0032f + p2) * 4.4f +
                        cos(x * 0.0062f - z * 0.0040f + p2) * 1.4f
                    (2.8f + swell).coerceIn(0.5f, 14f)
                }
                BattleBiome.PLAINS -> {
                    val crestX = arenaW * (0.28f + ((terrainSeed and 15) / 15f) * 0.44f)
                    val crestZ = arenaH * (0.36f + (((terrainSeed ushr 4) and 15) / 15f) * 0.28f)
                    val strategicHill = exp(-(((x - crestX) / 340f).pow(2) + ((z - crestZ) / 210f).pow(2))) * 8.2f
                    val hills = sin(x * 0.0044f + p1) * cos(z * 0.0048f + p2) * 6.8f +
                        cos(x * 0.0082f - z * 0.0054f + p1) * 2.4f
                    (hills + strategicHill + 2.8f).coerceIn(-0.5f, 24f)
                }
            }
        }
    }

    /**
     * Campaign strategic camera:
     * Calibrated campaign vista showing lord warband, roads, settlements, carved rivers & rivals clearly.
     */
    fun buildCampaignCameraMatrices(
        targetX: Float,
        targetZ: Float,
        zoom: Float,
        yawRad: Float,
        viewW: Float,
        viewH: Float,
        outView: FloatArray,
        outProj: FloatArray,
        outViewProj: FloatArray,
        outCamPos: FloatArray
    ) {
        val z = zoom.coerceIn(0.26f, 3.8f)
        val distance = (290f / z).coerceIn(78f, 1500f)
        val pitchDeg = (33f + (1f / z) * 9.5f).coerceIn(32f, 64f)
        val pitchRad = Math.toRadians(pitchDeg.toDouble()).toFloat()

        val groundY = campaignTerrainHeight(targetX, targetZ).coerceAtLeast(3f)
        val lookY = groundY + 5f

        val horiz = distance * cos(pitchRad)
        val camY = lookY + distance * sin(pitchRad)
        val camX = targetX + sin(yawRad) * horiz
        val camZ = targetZ + cos(yawRad) * horiz

        outCamPos[0] = camX
        outCamPos[1] = camY
        outCamPos[2] = camZ

        Matrix.setLookAtM(outView, 0, camX, camY, camZ, targetX, lookY, targetZ, 0f, 1f, 0f)
        val aspect = (viewW / viewH.coerceAtLeast(1f)).coerceAtLeast(0.4f)
        Matrix.perspectiveM(outProj, 0, 40f, aspect, 6f, 4400f)
        Matrix.multiplyMM(outViewProj, 0, outProj, 0, outView, 0)
    }

    /**
     * Battle camera:
     * 1) followHero == true -> Over-the-shoulder medieval 3rd-person combat view
     * 2) followHero == false -> Elevated tactical command view
     */
    fun buildBattleCameraMatrices(
        battleType: BattleType,
        arenaW: Float,
        arenaH: Float,
        followHero: Boolean,
        heroX: Float,
        heroZ: Float,
        userZoom: Float,
        overviewTargetX: Float,
        overviewTargetZ: Float,
        camYawRad: Float,
        shakeOffsetX: Float,
        shakeOffsetY: Float,
        viewW: Float,
        viewH: Float,
        outView: FloatArray,
        outProj: FloatArray,
        outViewProj: FloatArray,
        outCamPos: FloatArray,
        heroMounted: Boolean = true,
        heroFacingRad: Float = -PI.toFloat() * 0.5f
    ) {
        val aspect = (viewW / viewH.coerceAtLeast(1f)).coerceAtLeast(0.4f)
        if (followHero) {
            val groundY = battleTerrainHeight(battleType, heroX, heroZ, arenaW, arenaH)
            val zoomFactor = userZoom.coerceIn(0.65f, 1.65f)
            // True over-the-shoulder third-person arena duel camera (Bannerlord / gladiator style)
            val distPow = zoomFactor.toDouble().pow(0.35).toFloat()
            val distance = (if (heroMounted) 36f else 28f) / zoomFactor
            val camHeight = (if (heroMounted) 17.5f else 14.5f) / distPow
            val lookHeight = if (heroMounted) 12.0f else 10.5f
            val forwardLead = if (heroMounted) 40f else 34f
            val shoulderRight = if (heroMounted) 5.2f else 4.4f

            val forwardX = -sin(camYawRad)
            val forwardZ = -cos(camYawRad)
            val rightX = cos(camYawRad)
            val rightZ = -sin(camYawRad)

            val rawCamX = heroX - forwardX * distance + rightX * shoulderRight + shakeOffsetX * 0.25f
            val rawCamZ = heroZ - forwardZ * distance + rightZ * shoulderRight + shakeOffsetY * 0.25f
            val camTerrain = battleTerrainHeight(battleType, rawCamX, rawCamZ, arenaW, arenaH)
            val camY = max(groundY + camHeight, camTerrain + 6.0f)

            val lookX = heroX + forwardX * forwardLead + rightX * (shoulderRight * 0.45f)
            val lookZ = heroZ + forwardZ * forwardLead + rightZ * (shoulderRight * 0.45f)
            val lookY = groundY + lookHeight

            outCamPos[0] = rawCamX
            outCamPos[1] = camY
            outCamPos[2] = rawCamZ

            Matrix.setLookAtM(outView, 0, rawCamX, camY, rawCamZ, lookX, lookY, lookZ, 0f, 1f, 0f)
            Matrix.perspectiveM(outProj, 0, 48f, aspect, 1.2f, 2800f)
            Matrix.multiplyMM(outViewProj, 0, outProj, 0, outView, 0)
        } else {
            // Bold high-detail AoE4-style tactical isometric camera for field, siege, defense & skirmish battles
            val zoom = userZoom.coerceIn(0.42f, 2.4f)
            val dist = 185f / zoom
            val pitchRad = Math.toRadians(46.0).toFloat()
            val groundY = battleTerrainHeight(battleType, overviewTargetX, overviewTargetZ, arenaW, arenaH)
            val lookY = groundY + 7f
            val horiz = dist * cos(pitchRad)
            val camY = lookY + dist * sin(pitchRad)
            val camX = overviewTargetX + sin(camYawRad) * horiz + shakeOffsetX * 0.45f
            val camZ = overviewTargetZ + cos(camYawRad) * horiz + shakeOffsetY * 0.45f

            outCamPos[0] = camX
            outCamPos[1] = camY
            outCamPos[2] = camZ

            Matrix.setLookAtM(outView, 0, camX, camY, camZ, overviewTargetX, lookY, overviewTargetZ, 0f, 1f, 0f)
            Matrix.perspectiveM(outProj, 0, 38f, aspect, 10f, 4200f)
            Matrix.multiplyMM(outViewProj, 0, outProj, 0, outView, 0)
        }
    }

    fun buildSunLightVp(
        centerX: Float,
        centerY: Float,
        centerZ: Float,
        sunDir: FloatArray,
        orthoRadius: Float,
        outLightView: FloatArray,
        outLightProj: FloatArray,
        outLightVp: FloatArray
    ) {
        val eyeX = centerX + sunDir[0] * orthoRadius * 1.9f
        val eyeY = centerY + sunDir[1] * orthoRadius * 1.9f
        val eyeZ = centerZ + sunDir[2] * orthoRadius * 1.9f
        Matrix.setLookAtM(outLightView, 0, eyeX, eyeY, eyeZ, centerX, centerY, centerZ, 0f, 1f, 0f)
        Matrix.orthoM(
            outLightProj, 0,
            -orthoRadius, orthoRadius,
            -orthoRadius, orthoRadius,
            10f, orthoRadius * 4.4f
        )
        Matrix.multiplyMM(outLightVp, 0, outLightProj, 0, outLightView, 0)
    }

    fun extractFrustumPlanes(vp: FloatArray, planes: Array<FloatArray>) {
        for (i in 0 until 4) {
            planes[0][i] = vp[i * 4 + 3] + vp[i * 4 + 0]
            planes[1][i] = vp[i * 4 + 3] - vp[i * 4 + 0]
            planes[2][i] = vp[i * 4 + 3] + vp[i * 4 + 1]
            planes[3][i] = vp[i * 4 + 3] - vp[i * 4 + 1]
            planes[4][i] = vp[i * 4 + 3] + vp[i * 4 + 2]
            planes[5][i] = vp[i * 4 + 3] - vp[i * 4 + 2]
        }
        for (p in planes) {
            val len = sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]).coerceAtLeast(1e-6f)
            p[0] /= len; p[1] /= len; p[2] /= len; p[3] /= len
        }
    }

    fun isSphereInFrustum(planes: Array<FloatArray>, x: Float, y: Float, z: Float, radius: Float): Boolean {
        for (p in planes) {
            if (p[0] * x + p[1] * y + p[2] * z + p[3] < -radius) return false
        }
        return true
    }

    fun projectWorldToScreenOut(
        wx: Float,
        wy: Float,
        wz: Float,
        vp: FloatArray,
        viewW: Float,
        viewH: Float,
        tmpIn: FloatArray,
        tmpOut: FloatArray,
        outScreen: FloatArray
    ): Boolean {
        tmpIn[0] = wx; tmpIn[1] = wy; tmpIn[2] = wz; tmpIn[3] = 1f
        Matrix.multiplyMV(tmpOut, 0, vp, 0, tmpIn, 0)
        val w = tmpOut[3]
        if (w <= 0.05f) return false
        val ndcX = tmpOut[0] / w
        val ndcY = tmpOut[1] / w
        if (ndcX < -1.15f || ndcX > 1.15f || ndcY < -1.15f || ndcY > 1.15f) return false
        outScreen[0] = (ndcX * 0.5f + 0.5f) * viewW
        outScreen[1] = (1f - (ndcY * 0.5f + 0.5f)) * viewH
        return true
    }

    fun projectWorldToScreen(
        wx: Float,
        wy: Float,
        wz: Float,
        vp: FloatArray,
        viewW: Float,
        viewH: Float,
        tmpIn: FloatArray,
        tmpOut: FloatArray
    ): Pair<Float, Float>? {
        val out = FloatArray(2)
        return if (projectWorldToScreenOut(wx, wy, wz, vp, viewW, viewH, tmpIn, tmpOut, out)) {
            out[0] to out[1]
        } else null
    }

    private val rayScratch = ThreadLocal.withInitial { FloatArray(12) }

    fun raycastScreenToGround(
        sx: Float,
        sy: Float,
        viewW: Float,
        viewH: Float,
        viewProj: FloatArray,
        planeY: Float,
        scratchInvVp: FloatArray
    ): Pair<Float, Float>? {
        if (!Matrix.invertM(scratchInvVp, 0, viewProj, 0)) return null
        val ndcX = (sx / viewW) * 2f - 1f
        val ndcY = 1f - (sy / viewH) * 2f
        val buf = rayScratch.get() ?: FloatArray(12)
        buf[8] = ndcX; buf[9] = ndcY; buf[10] = -1f; buf[11] = 1f
        Matrix.multiplyMV(buf, 0, scratchInvVp, 0, buf, 8)
        buf[10] = 1f
        Matrix.multiplyMV(buf, 4, scratchInvVp, 0, buf, 8)
        if (abs(buf[3]) < 1e-5f || abs(buf[7]) < 1e-5f) return null
        val nx = buf[0] / buf[3]; val ny = buf[1] / buf[3]; val nz = buf[2] / buf[3]
        val fx = buf[4] / buf[7]; val fy = buf[5] / buf[7]; val fz = buf[6] / buf[7]
        val dy = fy - ny
        if (abs(dy) < 1e-5f) return null
        val t = (planeY - ny) / dy
        if (t < 0f) return null
        return (nx + (fx - nx) * t) to (nz + (fz - nz) * t)
    }

    fun setModelMatrix(
        out: FloatArray,
        offset: Int,
        tx: Float,
        ty: Float,
        tz: Float,
        yawRad: Float = 0f,
        pitchRad: Float = 0f,
        rollRad: Float = 0f,
        sx: Float = 1f,
        sy: Float = 1f,
        sz: Float = 1f
    ) {
        val cy = cos(yawRad); val syYaw = sin(yawRad)
        val cp = cos(pitchRad); val sp = sin(pitchRad)
        val cr = cos(rollRad); val sr = sin(rollRad)

        val r00 = cy * cr + syYaw * sp * sr
        val r01 = -cy * sr + syYaw * sp * cr
        val r02 = syYaw * cp

        val r10 = cp * sr
        val r11 = cp * cr
        val r12 = -sp

        val r20 = -syYaw * cr + cy * sp * sr
        val r21 = syYaw * sr + cy * sp * cr
        val r22 = cy * cp

        out[offset + 0] = r00 * sx
        out[offset + 1] = r10 * sx
        out[offset + 2] = r20 * sx
        out[offset + 3] = 0f

        out[offset + 4] = r01 * sy
        out[offset + 5] = r11 * sy
        out[offset + 6] = r21 * sy
        out[offset + 7] = 0f

        out[offset + 8] = r02 * sz
        out[offset + 9] = r12 * sz
        out[offset + 10] = r22 * sz
        out[offset + 11] = 0f

        out[offset + 12] = tx
        out[offset + 13] = ty
        out[offset + 14] = tz
        out[offset + 15] = 1f
    }

    fun localToWorldOut(
        tx: Float, ty: Float, tz: Float,
        yawRad: Float, pitchRad: Float, rollRad: Float, scale: Float,
        lx: Float, ly: Float, lz: Float,
        out: FloatArray
    ) {
        val cy = cos(yawRad); val sy = sin(yawRad)
        val cp = cos(pitchRad); val sp = sin(pitchRad)
        val cr = cos(rollRad); val sr = sin(rollRad)

        val r00 = cy * cr + sy * sp * sr
        val r01 = -cy * sr + sy * sp * cr
        val r02 = sy * cp

        val r10 = cp * sr
        val r11 = cp * cr
        val r12 = -sp

        val r20 = -sy * cr + cy * sp * sr
        val r21 = sy * sr + cy * sp * cr
        val r22 = cy * cp

        val sx = lx * scale; val syL = ly * scale; val sz = lz * scale
        out[0] = tx + r00 * sx + r01 * syL + r02 * sz
        out[1] = ty + r10 * sx + r11 * syL + r12 * sz
        out[2] = tz + r20 * sx + r21 * syL + r22 * sz
    }

    fun argbR(argb: Long): Float = ((argb ushr 16) and 0xFFL) / 255f
    fun argbG(argb: Long): Float = ((argb ushr 8) and 0xFFL) / 255f
    fun argbB(argb: Long): Float = (argb and 0xFFL) / 255f

    fun argbToRgb01(argb: Long): Triple<Float, Float, Float> {
        val r = argbR(argb)
        val g = argbG(argb)
        val b = argbB(argb)
        return Triple(r, g, b)
    }
}
