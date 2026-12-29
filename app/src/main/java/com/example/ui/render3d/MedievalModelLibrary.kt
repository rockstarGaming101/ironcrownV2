package com.example.ui.render3d

import android.content.Context
import kotlin.math.*

/**
 * Medieval 3D mesh library backed by dedicated Iron Crown GLB 2.0 assets when [context] is available,
 * with procedural SculptMeshBuilder geometry as clean fallback.
 * Unified local axes: +X = forward/right, +Y = up.
 */
class MedievalModelLibrary(
    private val context: Context? = null,
    private val deferredUpload: Boolean = false
) {

    private class PendingMeshUpload(
        val slot: Int,
        val handle: MeshHandle,
        val buildCpu: () -> FloatArray
    )

    private var slotCounter = 0
    private val pendingUploads = ArrayDeque<PendingMeshUpload>()

    val isFullyUploaded: Boolean
        get() = pendingUploads.isEmpty()

    private fun uploadCached(activeInScenes: Boolean = true, buildCpu: () -> FloatArray): MeshHandle {
        val slot = slotCounter++
        if (deferredUpload) {
            val handle = MeshHandle.empty()
            if (activeInScenes) {
                pendingUploads.addLast(PendingMeshUpload(slot, handle, buildCpu))
            }
            return handle
        }
        val arr = getOrBuildCpuMesh(context != null, slot) { buildCpu() }
        return SculptMeshBuilder.uploadMeshArray(arr)
    }

    fun uploadNextBatch(maxMeshes: Int = 6, maxBudgetNs: Long = 5_000_000L): Boolean {
        if (pendingUploads.isEmpty()) return true
        val deadline = System.nanoTime() + maxBudgetNs
        var uploadedCount = 0
        while (pendingUploads.isNotEmpty() && uploadedCount < maxMeshes) {
            val item = pendingUploads.removeFirst()
            val arr = getOrBuildCpuMesh(context != null, item.slot, item.buildCpu)
            val uploaded = SculptMeshBuilder.uploadMeshArray(arr)
            item.handle.populateFrom(uploaded)
            uploadedCount++
            if (uploadedCount >= 1 && System.nanoTime() >= deadline) break
        }
        return pendingUploads.isEmpty()
    }

    // ---- Warhorses (legacy fallback slots; skipped in deferred scene pipeline) ----
    val horseBody: MeshHandle = uploadCached(activeInScenes = false) { buildHorseBody() }
    val horseCaparison: MeshHandle = uploadCached(activeInScenes = false) { buildHorseCaparison() }
    val horsePeytral: MeshHandle = uploadCached(activeInScenes = false) { buildHorsePeytral() }
    val horseNeckHead: MeshHandle = uploadCached(activeInScenes = false) { buildHorseNeckHead() }
    val horseChamfron: MeshHandle = uploadCached(activeInScenes = false) { buildHorseChamfron() }
    val horseTail: MeshHandle = uploadCached(activeInScenes = false) { buildHorseTail() }
    val horseLegUpper: MeshHandle = uploadCached(activeInScenes = false) { buildHorseLegUpper() }
    val horseLegLower: MeshHandle = uploadCached(activeInScenes = false) { buildHorseLegLower() }
    val horseHindLegUpper: MeshHandle = uploadCached(activeInScenes = false) { buildHorseHindLegUpper() }
    val horseHindLegLower: MeshHandle = uploadCached(activeInScenes = false) { buildHorseHindLegLower() }

    // ---- Soldiers & Nobles (legacy fallback slots; skipped in deferred scene pipeline) ----
    val torsoLevy: MeshHandle = uploadCached(activeInScenes = false) { buildSoldierTorso(tier = 0) }
    val torsoChainmail: MeshHandle = uploadCached(activeInScenes = false) { buildSoldierTorso(tier = 1) }
    val torsoPlate: MeshHandle = uploadCached(activeInScenes = false) { buildSoldierTorso(tier = 2) }

    val headLevy: MeshHandle = uploadCached(activeInScenes = false) { buildHeadHelmet(kind = 0) }
    val headKettle: MeshHandle = uploadCached(activeInScenes = false) { buildHeadHelmet(kind = 1) }
    val headKnight: MeshHandle = uploadCached(activeInScenes = false) { buildHeadHelmet(kind = 2) }
    val headCrown: MeshHandle = uploadCached(activeInScenes = false) { buildHeadHelmet(kind = 3) }

    val upperArmLevy: MeshHandle = uploadCached(activeInScenes = false) { buildUpperArm(armored = false) }
    val upperArmPlate: MeshHandle = uploadCached(activeInScenes = false) { buildUpperArm(armored = true) }
    val forearmLevy: MeshHandle = uploadCached(activeInScenes = false) { buildForearm(armored = false) }
    val forearmPlate: MeshHandle = uploadCached(activeInScenes = false) { buildForearm(armored = true) }

    val thighLevy: MeshHandle = uploadCached(activeInScenes = false) { buildThigh(armored = false) }
    val thighPlate: MeshHandle = uploadCached(activeInScenes = false) { buildThigh(armored = true) }
    val shinLevy: MeshHandle = uploadCached(activeInScenes = false) { buildShin(armored = false) }
    val shinPlate: MeshHandle = uploadCached(activeInScenes = false) { buildShin(armored = true) }

    // ---- Weapons & Shields (high-detail sculpted forged models) ----
    val weaponSword: MeshHandle = uploadCached { buildSword(twoHanded = false) }
    val weaponGreatsword: MeshHandle = uploadCached { buildSword(twoHanded = true) }
    val weaponAxe: MeshHandle = uploadCached { buildDaneAxe() }
    val weaponSpear: MeshHandle = uploadCached { buildSpear(isLance = false) }
    val weaponLance: MeshHandle = uploadCached { buildSpear(isLance = true) }
    val weaponBow: MeshHandle = uploadCached { buildWarbow() }
    val weaponCrossbow: MeshHandle = uploadCached { buildCrossbow() }
    val weaponScimitar: MeshHandle = uploadCached { buildScimitar() }
    val weaponGlaive: MeshHandle = uploadCached { buildGlaive() }
    val weaponFalx: MeshHandle = uploadCached { buildFalx() }
    val weaponMace: MeshHandle = uploadCached { buildFlangedMace() }
    val weaponHalberd: MeshHandle = uploadCached { buildHalberd() }
    val arrowMesh: MeshHandle = uploadCached { buildArrow() }

    val shieldHeater: MeshHandle = uploadCached { buildHeaterShield() }
    val shieldRound: MeshHandle = uploadCached { buildRoundShield() }
    val shieldPavise: MeshHandle = uploadCached { buildPaviseShield() }
    val shieldKite: MeshHandle = uploadCached { buildKiteShield() }
    val quiverMesh: MeshHandle = uploadCached { buildQuiver() }

    // ---- Flora, Grass, Rocks & Structures (pure stylized low-poly geometry) ----
    val treeOak: MeshHandle = uploadCached { buildTree(pine = false) }
    val treePine: MeshHandle = uploadCached { buildTree(pine = true) }
    val grassTuft: MeshHandle = uploadCached { buildGrassTuft() }
    val rockBoulder: MeshHandle = uploadCached { buildBoulder() }

    val siegeWallSection: MeshHandle = uploadCached { buildSiegeWall() }
    val siegeCornerTower: MeshHandle = uploadCached { buildSiegeCornerTower() }
    val siegeGateClosed: MeshHandle = uploadCached { buildSiegeGate(broken = false) }
    val siegeGateBroken: MeshHandle = uploadCached { buildSiegeGate(broken = true) }
    val siegeTower: MeshHandle = uploadCached { buildSiegeTower() }
    val batteringRam: MeshHandle = uploadCached { buildBatteringRam() }
    val longSiegeBanner: MeshHandle = uploadCached { buildLongSiegeBanner() }
    val smokeQuad: MeshHandle = uploadCached { buildSmokeQuad() }

    val campaignTown: MeshHandle = uploadCached { buildCampaignTown() }
    val campaignCastle: MeshHandle = uploadCached { buildCampaignCastle() }
    val campaignVillage: MeshHandle = uploadCached { buildCampaignVillage() }
    val campaignBridge: MeshHandle = uploadCached { buildCampaignBridge() }
    val campaignMountain: MeshHandle = uploadCached { buildCampaignMountain() }
    val bannerFlag: MeshHandle = uploadCached { buildBannerFlag() }

    // ---- Battlefield, Camp & Town Props ----
    val propBarrel: MeshHandle = uploadCached { buildCooperedBarrel() }
    val propCrate: MeshHandle = uploadCached { buildLowPolyCrate() }
    val propHayBale: MeshHandle = uploadCached { buildBundledHayBale() }
    val propCampfire: MeshHandle = uploadCached { buildCampfireRing() }
    val propMarketStall: MeshHandle = uploadCached { buildLowPolyMarketStall() }
    val propMarketCart: MeshHandle = uploadCached { buildSpokedMarketCart() }
    val propShrub: MeshHandle = uploadCached { buildShrubCluster() }
    val propFence: MeshHandle = uploadCached { buildLowPolyFence() }
    val propTrough: MeshHandle = uploadCached { buildLowPolyStoneTrough() }
    val propDock: MeshHandle = uploadCached { buildLowPolyWoodenDock() }
    val propPalisade: MeshHandle = uploadCached { buildLowPolyPalisade() }
    val propWell: MeshHandle = uploadCached { buildLowPolyVillageWell() }
    val boltMesh: MeshHandle = uploadCached { buildBolt() }
    val javelinMesh: MeshHandle = uploadCached { buildJavelin() }

    fun release() {
        pendingUploads.clear()
        horseBody.release(); horseCaparison.release(); horsePeytral.release()
        horseNeckHead.release(); horseChamfron.release(); horseTail.release()
        horseLegUpper.release(); horseLegLower.release()
        horseHindLegUpper.release(); horseHindLegLower.release()
        torsoLevy.release(); torsoChainmail.release(); torsoPlate.release()
        headLevy.release(); headKettle.release(); headKnight.release(); headCrown.release()
        upperArmLevy.release(); upperArmPlate.release()
        forearmLevy.release(); forearmPlate.release()
        thighLevy.release(); thighPlate.release()
        shinLevy.release(); shinPlate.release()
        weaponSword.release(); weaponGreatsword.release(); weaponAxe.release()
        weaponSpear.release(); weaponLance.release(); weaponBow.release(); weaponCrossbow.release()
        weaponScimitar.release(); weaponGlaive.release(); weaponFalx.release()
        weaponMace.release(); weaponHalberd.release(); arrowMesh.release()
        shieldHeater.release(); shieldRound.release(); shieldPavise.release(); shieldKite.release(); quiverMesh.release()
        treeOak.release(); treePine.release(); grassTuft.release(); rockBoulder.release()
        siegeWallSection.release(); siegeCornerTower.release()
        siegeGateClosed.release(); siegeGateBroken.release()
        siegeTower.release(); batteringRam.release(); longSiegeBanner.release(); smokeQuad.release()
        campaignTown.release(); campaignCastle.release(); campaignVillage.release()
        campaignBridge.release(); campaignMountain.release(); bannerFlag.release()
        propBarrel.release(); propCrate.release(); propHayBale.release(); propCampfire.release()
        propMarketStall.release(); propMarketCart.release(); propShrub.release(); propFence.release()
        propTrough.release(); propDock.release(); propPalisade.release(); propWell.release()
        boltMesh.release(); javelinMesh.release()
    }

    companion object {
        private const val MESH_SLOT_COUNT = 75
        private val cpuLock = Any()

        @Volatile
        private var cpuCache: Array<FloatArray?>? = null

        @Volatile
        private var cpuCacheWithContext: Boolean = false

        private fun getOrBuildCpuMesh(hasContext: Boolean, slot: Int, buildCpu: () -> FloatArray): FloatArray {
            val table = synchronized(cpuLock) {
                if (hasContext && !cpuCacheWithContext) {
                    cpuCache = null
                    cpuCacheWithContext = true
                }
                val existing = cpuCache ?: arrayOfNulls<FloatArray>(maxOf(MESH_SLOT_COUNT, slot + 1)).also { cpuCache = it }
                if (slot >= existing.size) {
                    existing.copyOf(slot + 1).also { cpuCache = it }
                } else {
                    existing
                }
            }
            table[slot]?.let { return it }
            val built = buildCpu()
            synchronized(cpuLock) {
                val latest = cpuCache ?: arrayOfNulls<FloatArray>(maxOf(MESH_SLOT_COUNT, slot + 1)).also { cpuCache = it }
                val target = if (slot >= latest.size) latest.copyOf(slot + 1).also { cpuCache = it } else latest
                target[slot] = built
            }
            return built
        }

        fun prewarm(context: Context? = null) {
            val ctx = context?.applicationContext ?: context
            val hasCtx = ctx != null
            var s = 25
            fun put(fn: () -> FloatArray) {
                val idx = s++
                getOrBuildCpuMesh(hasCtx, idx, fn)
            }
            put { buildSword(false) }
            put { buildSword(true) }
            put { buildDaneAxe() }
            put { buildSpear(false) }
            put { buildSpear(true) }
            put { buildWarbow() }
            put { buildCrossbow() }
            put { buildScimitar() }
            put { buildGlaive() }
            put { buildFalx() }
            put { buildFlangedMace() }
            put { buildHalberd() }
            put { buildArrow() }
            put { buildHeaterShield() }
            put { buildRoundShield() }
            put { buildPaviseShield() }
            put { buildKiteShield() }
            put { buildQuiver() }
            put { buildTree(false) }
            put { buildTree(true) }
            put { buildGrassTuft() }
            put { buildBoulder() }
            put { buildSiegeWall() }
            put { buildSiegeCornerTower() }
            put { buildSiegeGate(false) }
            put { buildSiegeGate(true) }
            put { buildSiegeTower() }
            put { buildBatteringRam() }
            put { buildLongSiegeBanner() }
            put { buildSmokeQuad() }
            put { buildCampaignTown() }
            put { buildCampaignCastle() }
            put { buildCampaignVillage() }
            put { buildCampaignBridge() }
            put { buildCampaignMountain() }
            put { buildBannerFlag() }
            put { buildCooperedBarrel() }
            put { buildLowPolyCrate() }
            put { buildBundledHayBale() }
            put { buildCampfireRing() }
            put { buildLowPolyMarketStall() }
            put { buildSpokedMarketCart() }
            put { buildShrubCluster() }
            put { buildLowPolyFence() }
            put { buildLowPolyStoneTrough() }
            put { buildLowPolyWoodenDock() }
            put { buildLowPolyPalisade() }
            put { buildLowPolyVillageWell() }
            put { buildBolt() }
            put { buildJavelin() }
        }

        private fun buildLowPolyCrate(): FloatArray {
            val mb = SculptMeshBuilder()
            mb.setMaterial(0.76f, 0.56f, 0.34f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addBox(0f, 0.52f, 0f, 0.50f, 0.50f, 0.50f, uvScale = 1.6f)
            mb.setMaterial(0.56f, 0.40f, 0.24f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addBox(0f, 0.98f, 0.48f, 0.54f, 0.06f, 0.06f)
            mb.addBox(0f, 0.98f, -0.48f, 0.54f, 0.06f, 0.06f)
            mb.addBox(0f, 0.08f, 0.48f, 0.54f, 0.06f, 0.06f)
            mb.addBox(0f, 0.08f, -0.48f, 0.54f, 0.06f, 0.06f)
            mb.addBox(0.48f, 0.52f, 0.48f, 0.07f, 0.52f, 0.07f)
            mb.addBox(-0.48f, 0.52f, 0.48f, 0.07f, 0.52f, 0.07f)
            mb.addBox(0.48f, 0.52f, -0.48f, 0.07f, 0.52f, 0.07f)
            mb.addBox(-0.48f, 0.52f, -0.48f, 0.07f, 0.52f, 0.07f)
            // Diagonal timber X-bracing slats on all four faces
            for (sz in floatArrayOf(-0.50f, 0.50f)) {
                mb.addSlantedPlate(0f, 0.52f, sz, 0.56f, 0.055f, 0.025f, pitchZRad = 0.78f)
            }
            for (sx in floatArrayOf(-0.50f, 0.50f)) {
                mb.addSlantedPlate(sx, 0.52f, 0f, 0.025f, 0.055f, 0.56f, rollXRad = 0.78f)
            }
            // Forged dark iron corner brackets & top nail studs
            mb.setMaterial(0.30f, 0.32f, 0.36f, PbrMaterialBank.MAT_DARK_IRON)
            for (sx in floatArrayOf(-0.52f, 0.52f)) {
                for (sz in floatArrayOf(-0.52f, 0.52f)) {
                    mb.addBox(sx, 0.98f, sz, 0.08f, 0.07f, 0.08f)
                    mb.addBox(sx, 0.08f, sz, 0.08f, 0.07f, 0.08f)
                }
            }
            return mb.buildVertexArray()
        }

        private fun buildLowPolyMarketStall(): FloatArray {
            val mb = SculptMeshBuilder()
            mb.setMaterial(0.56f, 0.39f, 0.23f, PbrMaterialBank.MAT_WOOD_LEATHER)
            // Timber counter, lower plank apron & corner upright posts
            mb.addBox(0f, 0.46f, 0f, 1.38f, 0.46f, 0.58f, uvScale = 1.6f)
            mb.addBox(0f, 0.94f, 0f, 1.44f, 0.05f, 0.64f, uvScale = 1.8f)
            for ((px, pz) in listOf(-1.28f to -0.48f, 1.28f to -0.48f, -1.28f to 0.48f, 1.28f to 0.48f)) {
                val ph = if (pz < 0f) 1.28f else 1.12f
                mb.addBox(px, ph, pz, 0.08f, ph, 0.08f)
            }
            // Angled timber corner knee braces supporting awning rafters
            for (sx in listOf(-1.12f, 1.12f)) {
                mb.addSlantedPlate(sx, 2.02f, -0.34f, 0.05f, 0.30f, 0.05f, rollXRad = 0.65f)
                mb.addSlantedPlate(sx, 1.94f,  0.34f, 0.05f, 0.28f, 0.05f, rollXRad = -0.65f)
            }
            // Gold-tipped front pavilion finial poles
            mb.setMaterial(0.86f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
            for (px in listOf(-1.28f, 1.28f)) {
                mb.addEllipsoid(px, 2.52f, -0.48f, 0.09f, 0.11f, 0.09f, stacks = 4, slices = 8)
                mb.addEllipsoid(px, 2.28f,  0.48f, 0.08f, 0.10f, 0.08f, stacks = 4, slices = 8)
            }
            // Striped royal cloth awning + scalloped hanging front valance flaps
            for (i in 0 until 5) {
                val sx = -1.16f + i * 0.58f
                if (i % 2 == 0) mb.setMaterial(0.86f, 0.26f, 0.22f, PbrMaterialBank.MAT_CLOTH)
                else mb.setMaterial(0.96f, 0.91f, 0.78f, PbrMaterialBank.MAT_CLOTH)
                mb.addSlantedPlate(sx, 2.34f, 0.02f, 0.30f, 0.07f, 0.76f, rollXRad = 0.22f)
                mb.addBox(sx, 2.06f, 0.70f, 0.28f, 0.16f, 0.03f, topScaleX = 0.84f)
            }
            // Gold trim strip along valance hem & heraldic side pennants
            mb.setMaterial(0.90f, 0.74f, 0.30f, PbrMaterialBank.MAT_GOLD)
            mb.addBox(0f, 1.92f, 0.71f, 1.44f, 0.03f, 0.035f)
            mb.setMaterial(0.86f, 0.26f, 0.22f, PbrMaterialBank.MAT_CLOTH)
            mb.addBox(-1.32f, 1.78f, 0.56f, 0.03f, 0.36f, 0.16f, topScaleZ = 0.6f)
            mb.addBox( 1.32f, 1.78f, 0.56f, 0.03f, 0.36f, 0.16f, topScaleZ = 0.6f)
            // Richer tiered counter wares: rolled cloth bolts, ochre sacks, brass vessel & herb crate
            mb.setMaterial(0.88f, 0.66f, 0.24f, PbrMaterialBank.MAT_OCHRE_WOOL)
            mb.addBox(-0.68f, 1.12f, 0.04f, 0.30f, 0.16f, 0.24f)
            mb.setMaterial(0.30f, 0.58f, 0.34f, PbrMaterialBank.MAT_FOREST_WOOL)
            mb.addBox(0.62f, 1.10f, -0.04f, 0.26f, 0.14f, 0.26f)
            mb.setMaterial(0.84f, 0.68f, 0.28f, PbrMaterialBank.MAT_GOLD)
            mb.addEllipsoid(-0.08f, 1.12f, 0.02f, 0.14f, 0.16f, 0.14f, stacks = 5, slices = 8)
            mb.setMaterial(0.76f, 0.24f, 0.22f, PbrMaterialBank.MAT_CLOTH)
            mb.addSmoothLoft(
                cx = 0.16f, cy = 1.07f, cz = 0.12f,
                rings = listOf(LoftRing(-0.20f, 0.09f, 0.09f), LoftRing(0.20f, 0.09f, 0.09f)),
                sides = 8, axisAlongX = true
            )
            return mb.buildVertexArray()
        }

        private fun buildLowPolyFence(): FloatArray {
            val mb = SculptMeshBuilder()
            mb.setMaterial(0.64f, 0.46f, 0.28f, PbrMaterialBank.MAT_WOOD_LEATHER)
            for (px in listOf(-1.2f, 0f, 1.2f)) {
                mb.addBox(px, 0.52f, 0f, 0.09f, 0.56f, 0.09f, topScaleX = 0.85f, topScaleZ = 0.85f)
                mb.addBox(px, 1.09f, 0f, 0.105f, 0.035f, 0.105f, topScaleX = 0.72f, topScaleZ = 0.72f)
            }
            mb.addBox(0f, 0.34f, 0f, 1.32f, 0.06f, 0.05f)
            mb.addBox(0f, 0.76f, 0f, 1.32f, 0.06f, 0.05f)
            // Diagonal brace bars & dark iron lashing straps
            mb.addSlantedPlate(-0.60f, 0.55f, 0.02f, 0.62f, 0.045f, 0.035f, pitchZRad = 0.34f)
            mb.addSlantedPlate( 0.60f, 0.55f, 0.02f, 0.62f, 0.045f, 0.035f, pitchZRad = -0.34f)
            mb.setMaterial(0.32f, 0.34f, 0.38f, PbrMaterialBank.MAT_DARK_IRON)
            for (px in listOf(-1.2f, 0f, 1.2f)) {
                mb.addBox(px, 0.34f, 0f, 0.105f, 0.025f, 0.105f)
                mb.addBox(px, 0.76f, 0f, 0.105f, 0.025f, 0.105f)
            }
            return mb.buildVertexArray()
        }

        private fun buildLowPolyStoneTrough(): FloatArray {
            val mb = SculptMeshBuilder()
            mb.setMaterial(0.76f, 0.74f, 0.70f, PbrMaterialBank.MAT_STONE)
            mb.addBox(0f, 0.18f, 0f, 0.92f, 0.18f, 0.46f)
            mb.addBox(0f, 0.44f, 0.38f, 0.92f, 0.18f, 0.08f)
            mb.addBox(0f, 0.44f, -0.38f, 0.92f, 0.18f, 0.08f)
            mb.addBox(-0.84f, 0.44f, 0f, 0.08f, 0.18f, 0.38f)
            mb.addBox(0.84f, 0.44f, 0f, 0.08f, 0.18f, 0.38f)
            // Carved stone plinth base, flared lip molding & corner bolsters
            mb.addBox(0f, 0.04f, 0f, 1.00f, 0.05f, 0.52f)
            mb.addBox(0f, 0.63f, 0.40f, 0.96f, 0.035f, 0.11f)
            mb.addBox(0f, 0.63f, -0.40f, 0.96f, 0.035f, 0.11f)
            for (sx in listOf(-0.88f, 0.88f)) {
                mb.addBox(sx, 0.34f,  0.42f, 0.10f, 0.32f, 0.10f)
                mb.addBox(sx, 0.34f, -0.42f, 0.10f, 0.32f, 0.10f)
            }
            mb.setMaterial(0.30f, 0.32f, 0.36f, PbrMaterialBank.MAT_DARK_IRON)
            mb.addBox(0.96f, 0.46f, 0f, 0.08f, 0.035f, 0.035f)
            mb.setMaterial(0.24f, 0.66f, 0.78f, PbrMaterialBank.MAT_BLUE_WOOL)
            mb.addBox(0f, 0.42f, 0f, 0.76f, 0.05f, 0.30f)
            return mb.buildVertexArray()
        }

        private fun buildLowPolyWoodenDock(): FloatArray {
            val mb = SculptMeshBuilder()
            mb.setMaterial(0.60f, 0.43f, 0.27f, PbrMaterialBank.MAT_WOOD_LEATHER)
            for (i in 0..5) {
                mb.addBox(-1.5f + i * 0.6f, 0.45f, 0f, 0.26f, 0.07f, 0.95f)
            }
            // Side stringer rails connecting pilings
            mb.addBox(0f, 0.34f, -0.82f, 1.82f, 0.08f, 0.08f)
            mb.addBox(0f, 0.34f,  0.82f, 1.82f, 0.08f, 0.08f)
            for (px in listOf(-1.6f, 0f, 1.6f)) {
                mb.addBox(px, 0.18f, -0.82f, 0.11f, 0.86f, 0.11f)
                mb.addBox(px, 0.18f,  0.82f, 0.11f, 0.86f, 0.11f)
            }
            // Forged iron mooring caps & coiled hemp rope on front bollards
            mb.setMaterial(0.32f, 0.34f, 0.38f, PbrMaterialBank.MAT_DARK_IRON)
            for (px in listOf(-1.6f, 1.6f)) {
                mb.addBox(px, 1.06f, 0.82f, 0.13f, 0.03f, 0.13f)
                mb.addBox(px, 1.06f, -0.82f, 0.13f, 0.03f, 0.13f)
            }
            mb.setMaterial(0.76f, 0.64f, 0.42f, PbrMaterialBank.MAT_LEATHER)
            mb.addSmoothLoft(
                cx = 1.6f, cy = 0.72f, cz = 0.82f,
                rings = listOf(LoftRing(-0.08f, 0.15f, 0.15f), LoftRing(0.08f, 0.15f, 0.15f)),
                sides = 10
            )
            mb.addSmoothLoft(
                cx = -1.6f, cy = 0.72f, cz = -0.82f,
                rings = listOf(LoftRing(-0.08f, 0.15f, 0.15f), LoftRing(0.08f, 0.15f, 0.15f)),
                sides = 10
            )
            return mb.buildVertexArray()
        }

        private fun buildLowPolyPalisade(): FloatArray {
            val mb = SculptMeshBuilder()
            mb.setMaterial(0.58f, 0.40f, 0.24f, PbrMaterialBank.MAT_WOOD_LEATHER)
            for (i in -4..4) {
                val h = 1.15f + (abs(i) % 2) * 0.16f
                mb.addSmoothLoft(
                    cx = i * 0.34f, cy = 0f, cz = (i % 2) * 0.04f,
                    rings = listOf(LoftRing(0f, 0.17f, 0.17f), LoftRing(h, 0.14f, 0.14f), LoftRing(h + 0.42f, 0.02f, 0.02f)),
                    sides = 6
                )
            }
            mb.addBox(0f, 0.62f, -0.14f, 1.55f, 0.08f, 0.08f)
            mb.addBox(0f, 1.02f, -0.14f, 1.55f, 0.08f, 0.08f)
            // Rear angled brace struts anchoring palisade against cavalry charges
            for (sx in listOf(-1.05f, 1.05f)) {
                mb.addSlantedPlate(sx, 0.52f, -0.46f, 0.07f, 0.58f, 0.07f, rollXRad = 0.54f)
            }
            // Forged iron lashing bands across timber crossbars
            mb.setMaterial(0.32f, 0.34f, 0.38f, PbrMaterialBank.MAT_DARK_IRON)
            for (sx in listOf(-1.35f, 0f, 1.35f)) {
                mb.addBox(sx, 0.62f, -0.08f, 0.06f, 0.10f, 0.18f)
                mb.addBox(sx, 1.02f, -0.08f, 0.06f, 0.10f, 0.18f)
            }
            return mb.buildVertexArray()
        }

        private fun buildLowPolyVillageWell(): FloatArray {
            val mb = SculptMeshBuilder()
            mb.setMaterial(0.78f, 0.75f, 0.68f, PbrMaterialBank.MAT_STONE)
            mb.addSmoothLoft(
                cx = 0f, cy = 0f, cz = 0f,
                rings = listOf(LoftRing(0f, 0.82f, 0.82f), LoftRing(0.86f, 0.78f, 0.78f), LoftRing(0.94f, 0.86f, 0.86f)),
                sides = 8
            )
            mb.setMaterial(0.20f, 0.56f, 0.70f, PbrMaterialBank.MAT_BLUE_WOOL)
            mb.addSmoothLoft(
                cx = 0f, cy = 0.62f, cz = 0f,
                rings = listOf(LoftRing(0f, 0.64f, 0.64f), LoftRing(0.06f, 0.64f, 0.64f)),
                sides = 8
            )
            mb.setMaterial(0.56f, 0.38f, 0.22f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addBox(-0.68f, 1.48f, 0f, 0.08f, 0.72f, 0.08f)
            mb.addBox(0.68f, 1.48f, 0f, 0.08f, 0.72f, 0.08f)
            // Angled timber roof knee braces + horizontal roller axle
            for (sx in listOf(-0.48f, 0.48f)) {
                mb.addSlantedPlate(sx, 1.94f, 0f, 0.05f, 0.26f, 0.05f, pitchZRad = if (sx < 0f) -0.78f else 0.78f)
            }
            mb.addSmoothLoft(
                cx = 0f, cy = 1.44f, cz = 0f,
                rings = listOf(LoftRing(-0.74f, 0.055f, 0.055f), LoftRing(0.74f, 0.055f, 0.055f)),
                sides = 8, axisAlongX = true
            )
            // Iron crank handle + hanging wooden bucket & rope
            mb.setMaterial(0.32f, 0.34f, 0.38f, PbrMaterialBank.MAT_DARK_IRON)
            mb.addBox(0.84f, 1.44f, 0f, 0.12f, 0.03f, 0.03f)
            mb.addBox(0.94f, 1.56f, 0f, 0.03f, 0.14f, 0.03f)
            mb.setMaterial(0.76f, 0.64f, 0.42f, PbrMaterialBank.MAT_LEATHER)
            mb.addBox(0f, 1.24f, 0f, 0.02f, 0.20f, 0.02f)
            mb.setMaterial(0.46f, 0.31f, 0.17f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addSmoothLoft(
                cx = 0f, cy = 0.96f, cz = 0f,
                rings = listOf(LoftRing(0f, 0.14f, 0.14f), LoftRing(0.22f, 0.17f, 0.17f)),
                sides = 10
            )
            mb.setMaterial(0.88f, 0.44f, 0.30f, PbrMaterialBank.MAT_ROOF_SHINGLE)
            mb.addSmoothLoft(
                cx = 0f, cy = 2.08f, cz = 0f,
                rings = listOf(LoftRing(0f, 1.05f, 0.82f), LoftRing(0.78f, 0.06f, 0.06f)),
                sides = 4
            )
            // Gilded ridge finial ball
            mb.setMaterial(0.88f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
            mb.addEllipsoid(0f, 2.90f, 0f, 0.09f, 0.10f, 0.09f, stacks = 4, slices = 8)
            return mb.buildVertexArray()
        }

    // =========================================================================
    // WARHORSE ANATOMY (+X forward, +Y up, +Z right)
    // Sleek athletic destrier proportions: ~1.56m withers, ~1.46m saddle, ~1.90m poll, y=0.00 hooves
    // =========================================================================
    private fun buildHorseBody(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.90f, 0.88f, 0.85f, PbrMaterialBank.MAT_HORSEHAIR)

        // 1) Athletic equine barrel (32 sides, 15 spine rings):
        //    rounded buttocks -> croup -> loin -> athletic flank tuck -> deep heart-girth ribcage -> saddle dip -> withers -> pectoral brisket
        mb.addSculptedLoft(
            cx = 0f, cy = 1.24f, cz = 0f,
            rings = listOf(
                SculptedRing(-1.00f, 0.042f, 0.040f, offsetY = 0.04f, aoShade = 0.78f),
                SculptedRing(-0.92f, 0.195f, 0.158f, offsetY = 0.08f, cleftTop = 0.015f, aoShade = 0.88f),
                SculptedRing(-0.78f, 0.258f, 0.214f, offsetY = 0.10f, pinchTop = 0.88f, cleftTop = 0.020f, aoShade = 0.96f),
                SculptedRing(-0.62f, 0.272f, 0.222f, offsetY = 0.08f, pinchTop = 0.90f, cleftTop = 0.016f, aoShade = 1.00f),
                SculptedRing(-0.44f, 0.246f, 0.198f, offsetY = 0.04f, pinchTop = 0.92f, cleftTop = 0.012f, aoShade = 0.98f),
                SculptedRing(-0.28f, 0.226f, 0.184f, offsetY = 0.01f, cleftTop = 0.008f, aoShade = 0.96f),
                SculptedRing(-0.08f, 0.246f, 0.192f, offsetY = -0.02f, cleftTop = 0.006f, aoShade = 0.96f),
                SculptedRing( 0.14f, 0.278f, 0.208f, offsetY = -0.02f, aoShade = 0.98f),
                SculptedRing( 0.36f, 0.302f, 0.216f, offsetY = 0.00f, pinchTop = 0.82f, cleftBottom = 0.016f, aoShade = 1.00f),
                SculptedRing( 0.50f, 0.304f, 0.212f, offsetY = 0.03f, pinchTop = 0.74f, cleftBottom = 0.028f, aoShade = 1.00f),
                SculptedRing( 0.65f, 0.278f, 0.200f, offsetY = 0.04f, pinchTop = 0.76f, cleftBottom = 0.038f, aoShade = 0.98f),
                SculptedRing( 0.80f, 0.214f, 0.166f, offsetY = 0.02f, pinchTop = 0.84f, cleftBottom = 0.032f, aoShade = 0.92f),
                SculptedRing( 0.89f, 0.126f, 0.106f, offsetY = 0.01f, cleftBottom = 0.014f, aoShade = 0.86f),
                SculptedRing( 0.93f, 0.048f, 0.044f, offsetY = 0.01f, aoShade = 0.82f)
            ),
            sides = 32, capBottom = true, capTop = true, axisAlongX = true, uvTileU = 2.6f, uvTileV = 2.4f,
            radialOffsetFn = { ringIdx, theta ->
                val ct = cos(theta)
                val st = sin(theta)
                val bellyTuck = if (ringIdx in 4..5 && ct < -0.28f) -0.030f * (-ct - 0.28f) else 0f
                val ribSprung = if (ringIdx in 7..9 && abs(st) > 0.55f && ct > -0.35f) 0.014f * abs(st) else 0f
                val withersCrest = if (ringIdx in 9..10 && ct > 0.78f) 0.022f * (ct - 0.78f) / 0.22f else 0f
                val pectoralSwell = if (ringIdx in 10..11 && ct < -0.15f && abs(st) in 0.25f..0.75f) 0.018f else 0f
                bellyTuck + ribSprung + withersCrest + pectoralSwell
            },
            aoFn = { ringIdx, theta ->
                val ct = cos(theta)
                val st = sin(theta)
                when {
                    ct < -0.52f -> 0.74f
                    ringIdx in 10..12 && ct < -0.05f && abs(st) < 0.24f -> 0.70f
                    ringIdx in 2..3 && ct > 0.75f && abs(st) < 0.18f -> 0.82f
                    else -> 1f
                }
            }
        )

        // 2) Integrated 45-deg sloped scapulae & gluteal quarters tapering smoothly into upper limbs
        for (side in listOf(-1f, 1f)) {
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(0.45f, 1.44f, side * 0.092f, 0.090f, 0.056f, aoShade = 0.90f),
                    SpineRing(0.58f, 1.30f, side * 0.128f, 0.155f, 0.088f, aoShade = 0.98f),
                    SpineRing(0.67f, 1.18f, side * 0.132f, 0.138f, 0.084f, aoShade = 1.00f),
                    SpineRing(0.58f, 1.08f, side * 0.146f, 0.108f, 0.074f, aoShade = 0.94f)
                ),
                sides = 16, capStart = true, capEnd = true, rightHintZ = 1f
            )
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(-0.74f, 1.41f, side * 0.102f, 0.135f, 0.082f, aoShade = 0.92f),
                    SpineRing(-0.66f, 1.29f, side * 0.140f, 0.182f, 0.096f, aoShade = 1.00f),
                    SpineRing(-0.62f, 1.14f, side * 0.155f, 0.142f, 0.088f, aoShade = 0.94f)
                ),
                sides = 16, capStart = true, capEnd = true, rightHintZ = 1f
            )
        }

        // 3) Quilted Wool Saddle Pad draped cleanly over dipped back
        mb.setMaterial(0.72f, 0.66f, 0.54f, PbrMaterialBank.MAT_GAMBESON)
        mb.addHorseDrapeShell(
            rings = listOf(
                SpineShellRing(-0.35f, 1.24f, 0.252f, 0.198f, ao = 0.92f),
                SpineShellRing(-0.20f, 1.22f, 0.256f, 0.200f, ao = 0.98f),
                SpineShellRing(-0.04f, 1.22f, 0.268f, 0.206f, ao = 1.00f),
                SpineShellRing( 0.10f, 1.22f, 0.286f, 0.216f, ao = 0.98f),
                SpineShellRing( 0.23f, 1.23f, 0.298f, 0.220f, ao = 0.94f)
            ),
            centerAngleRad = 0f,
            arcRad = 2.65f,
            thickness = 0.022f,
            segments = 20,
            uvTileU = 1.8f,
            uvTileV = 1.4f
        )

        // 4) Contoured Leather War Saddle: high cantle, bucket seat (~1.46m), pommel arch
        mb.setMaterial(0.36f, 0.22f, 0.13f, PbrMaterialBank.MAT_LEATHER)
        mb.addHorseDrapeShell(
            rings = listOf(
                SpineShellRing(-0.31f, 1.24f, 0.288f, 0.206f, ao = 0.94f),
                SpineShellRing(-0.22f, 1.23f, 0.268f, 0.204f, ao = 0.96f),
                SpineShellRing(-0.08f, 1.22f, 0.252f, 0.208f, ao = 0.90f),
                SpineShellRing( 0.06f, 1.22f, 0.274f, 0.216f, ao = 0.96f),
                SpineShellRing( 0.17f, 1.23f, 0.320f, 0.220f, ao = 1.00f)
            ),
            centerAngleRad = 0f,
            arcRad = 2.05f,
            thickness = 0.028f,
            segments = 18,
            uvTileU = 1.6f,
            uvTileV = 1.4f,
            radialOffsetFn = { ringIdx, angle ->
                val ca = cos(angle).coerceAtLeast(0f)
                when (ringIdx) {
                    0 -> 0.048f * ca * ca
                    4 -> 0.040f * ca * ca
                    2 -> -0.014f * ca
                    else -> 0f
                }
            }
        )
        for (side in listOf(-1f, 1f)) {
            mb.addHorseDrapeShell(
                rings = listOf(
                    SpineShellRing(-0.19f, 1.23f, 0.266f, 0.216f, ao = 0.92f),
                    SpineShellRing(-0.03f, 1.22f, 0.278f, 0.224f, ao = 0.98f),
                    SpineShellRing( 0.13f, 1.23f, 0.292f, 0.226f, ao = 0.94f)
                ),
                centerAngleRad = side * 1.18f,
                arcRad = 0.96f,
                thickness = 0.018f,
                segments = 10
            )
        }
        // Leather girth strap
        mb.addSmoothLoft(
            cx = 0f, cy = 1.22f, cz = 0f,
            rings = listOf(
                LoftRing(-0.01f, 0.288f, 0.220f, offsetY = -0.01f),
                LoftRing( 0.08f, 0.290f, 0.222f, offsetY = -0.01f)
            ),
            sides = 20, capBottom = false, capTop = false, axisAlongX = true
        )
        // Leather breastcollar harness & brass pectoral boss
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(0.15f, 1.40f, -0.185f, 0.014f, 0.011f),
                SpineRing(0.56f, 1.31f, -0.205f, 0.014f, 0.011f),
                SpineRing(0.84f, 1.25f, -0.125f, 0.014f, 0.011f),
                SpineRing(0.90f, 1.24f,  0.000f, 0.016f, 0.012f),
                SpineRing(0.84f, 1.25f,  0.125f, 0.014f, 0.011f),
                SpineRing(0.56f, 1.31f,  0.205f, 0.014f, 0.011f),
                SpineRing(0.15f, 1.40f,  0.185f, 0.014f, 0.011f)
            ),
            sides = 8, capStart = true, capEnd = true, rightHintX = 0f, rightHintY = 1f, rightHintZ = 0f
        )
        mb.setMaterial(0.82f, 0.66f, 0.30f, PbrMaterialBank.MAT_STEEL)
        mb.addMedallion(0.908f, 1.24f, 0f, 1f, 0f, 0f, radius = 0.032f, depth = 0.012f, sides = 12)

        // Hanging stirrup leathers + forged open D-stirrups
        for (side in listOf(-1f, 1f)) {
            val zStir = side * 0.228f
            mb.setMaterial(0.30f, 0.18f, 0.10f, PbrMaterialBank.MAT_LEATHER)
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(0.03f, 1.34f, side * 0.212f, 0.013f, 0.008f),
                    SpineRing(0.06f, 1.02f, side * 0.225f, 0.013f, 0.008f),
                    SpineRing(0.08f, 0.700f, zStir,        0.012f, 0.008f)
                ),
                sides = 8
            )
            mb.setMaterial(0.66f, 0.69f, 0.74f, PbrMaterialBank.MAT_STEEL)
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(0.08f, 0.700f, zStir, 0.008f, 0.008f),
                    SpineRing(0.08f, 0.646f, zStir - 0.052f, 0.007f, 0.007f),
                    SpineRing(0.08f, 0.584f, zStir - 0.044f, 0.009f, 0.007f),
                    SpineRing(0.08f, 0.582f, zStir,          0.016f, 0.007f),
                    SpineRing(0.08f, 0.584f, zStir + 0.044f, 0.009f, 0.007f),
                    SpineRing(0.08f, 0.646f, zStir + 0.052f, 0.007f, 0.007f),
                    SpineRing(0.08f, 0.700f, zStir, 0.008f, 0.008f)
                ),
                sides = 8
            )
        }
        return mb.buildVertexArray()
    }

    /**
     * Tailored heraldic warhorse caparison draped cleanly over croup and forequarters.
     */
    private fun buildHorseCaparison(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.90f, 0.89f, 0.86f, PbrMaterialBank.MAT_CLOTH)
        for (side in listOf(-1f, 1f)) {
            mb.addHorseDrapeShell(
                rings = listOf(
                    SpineShellRing(-0.94f, 1.31f, 0.19f, 0.165f, ao = 0.88f),
                    SpineShellRing(-0.74f, 1.31f, 0.275f, 0.225f, ao = 0.98f),
                    SpineShellRing(-0.52f, 1.29f, 0.282f, 0.230f, ao = 1.00f),
                    SpineShellRing(-0.33f, 1.25f, 0.256f, 0.206f, ao = 0.94f)
                ),
                centerAngleRad = side * 1.20f,
                arcRad = 1.32f,
                thickness = 0.016f,
                segments = 12,
                uvTileU = 1.6f,
                uvTileV = 1.4f
            )
            mb.addHorseDrapeShell(
                rings = listOf(
                    SpineShellRing(0.22f, 1.23f, 0.296f, 0.224f, ao = 0.94f),
                    SpineShellRing(0.48f, 1.27f, 0.312f, 0.224f, ao = 1.00f),
                    SpineShellRing(0.71f, 1.28f, 0.282f, 0.208f, ao = 0.98f),
                    SpineShellRing(0.87f, 1.25f, 0.208f, 0.162f, ao = 0.90f)
                ),
                centerAngleRad = side * 1.16f,
                arcRad = 1.28f,
                thickness = 0.016f,
                segments = 12,
                uvTileU = 1.6f,
                uvTileV = 1.4f
            )
        }
        mb.setMaterial(0.32f, 0.20f, 0.11f, PbrMaterialBank.MAT_LEATHER)
        for (side in listOf(-1f, 1f)) {
            mb.addHorseDrapeShell(
                rings = listOf(
                    SpineShellRing(-0.92f, 1.30f, 0.20f, 0.172f, ao = 0.88f),
                    SpineShellRing(-0.35f, 1.25f, 0.265f, 0.214f, ao = 0.90f)
                ),
                centerAngleRad = side * 1.84f,
                arcRad = 0.15f,
                thickness = 0.020f,
                segments = 4
            )
        }
        // Royal gold bullion hem trim along both forequarter and croup caparison skirts
        mb.setMaterial(0.88f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
        for (side in listOf(-1f, 1f)) {
            mb.addHorseDrapeShell(
                rings = listOf(
                    SpineShellRing(-0.93f, 1.30f, 0.194f, 0.168f, ao = 0.96f),
                    SpineShellRing(-0.34f, 1.25f, 0.260f, 0.210f, ao = 1.00f)
                ),
                centerAngleRad = side * 1.76f,
                arcRad = 0.10f,
                thickness = 0.022f,
                segments = 4
            )
            mb.addHorseDrapeShell(
                rings = listOf(
                    SpineShellRing(0.24f, 1.23f, 0.300f, 0.228f, ao = 0.98f),
                    SpineShellRing(0.85f, 1.25f, 0.212f, 0.166f, ao = 0.96f)
                ),
                centerAngleRad = side * 1.72f,
                arcRad = 0.10f,
                thickness = 0.022f,
                segments = 4
            )
        }
        // Crupper leather strap & gilded rear rosette boss anchoring barding
        mb.addMedallion(-0.95f, 1.33f, 0f, -1f, 0f, 0f, radius = 0.036f, depth = 0.016f, sides = 10)
        return mb.buildVertexArray()
    }

    /**
     * Steel lamellar peytral & croupiere wrapping around shoulders, front brisket, and hindquarters
     * (strictly dorsal + lateral + chest coverage; never hanging under the belly).
     */
    private fun buildHorsePeytral(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.86f, 0.82f, 0.78f, PbrMaterialBank.MAT_LAMELLAR)

        // Wrap-around curved chest plate spanning left shoulder -> brisket -> right shoulder
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(0.44f, 1.34f, -0.206f, 0.105f, 0.022f, aoShade = 0.86f),
                SpineRing(0.66f, 1.28f, -0.208f, 0.125f, 0.024f, aoShade = 0.96f),
                SpineRing(0.84f, 1.25f, -0.132f, 0.132f, 0.024f, aoShade = 1.00f),
                SpineRing(0.92f, 1.24f,  0.000f, 0.136f, 0.026f, aoShade = 1.00f),
                SpineRing(0.84f, 1.25f,  0.132f, 0.132f, 0.024f, aoShade = 1.00f),
                SpineRing(0.66f, 1.28f,  0.208f, 0.125f, 0.024f, aoShade = 0.96f),
                SpineRing(0.44f, 1.34f,  0.206f, 0.105f, 0.022f, aoShade = 0.86f)
            ),
            sides = 12, capStart = true, capEnd = true, rightHintX = 0f, rightHintY = 1f, rightHintZ = 0f
        )

        // Upper shoulder/withers lamellar apron (centerAngle = 0 -> top + sides)
        mb.addHorseDrapeShell(
            rings = listOf(
                SpineShellRing(0.40f, 1.27f, 0.312f, 0.224f, ao = 0.92f),
                SpineShellRing(0.62f, 1.28f, 0.296f, 0.214f, ao = 1.00f),
                SpineShellRing(0.80f, 1.26f, 0.236f, 0.178f, ao = 0.96f)
            ),
            centerAngleRad = 0f,
            arcRad = 3.10f,
            thickness = 0.024f,
            segments = 16,
            uvTileU = 2.0f,
            uvTileV = 1.4f
        )

        // Croupiere / hindquarters armor over rump & flanks
        mb.addHorseDrapeShell(
            rings = listOf(
                SpineShellRing(-0.94f, 1.31f, 0.202f, 0.174f, ao = 0.88f),
                SpineShellRing(-0.72f, 1.32f, 0.284f, 0.232f, ao = 0.98f),
                SpineShellRing(-0.46f, 1.28f, 0.278f, 0.222f, ao = 0.94f)
            ),
            centerAngleRad = 0f,
            arcRad = 2.95f,
            thickness = 0.024f,
            segments = 16,
            uvTileU = 1.8f,
            uvTileV = 1.4f
        )
        // Burnished gold chest medallion, flanking shoulder bosses & gilded brisket trim rib
        mb.setMaterial(0.88f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addMedallion(0.942f, 1.24f, 0f, 1f, 0f, 0f, radius = 0.064f, depth = 0.026f, sides = 14)
        mb.addMedallion(0.75f, 1.26f,  0.228f, 0.4f, 0.05f,  0.9f, radius = 0.042f, depth = 0.018f, sides = 10)
        mb.addMedallion(0.75f, 1.26f, -0.228f, 0.4f, 0.05f, -0.9f, radius = 0.042f, depth = 0.018f, sides = 10)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(0.86f, 1.13f, -0.11f, 0.012f, 0.010f),
                SpineRing(0.94f, 1.12f,  0.00f, 0.014f, 0.012f),
                SpineRing(0.86f, 1.13f,  0.11f, 0.012f, 0.010f)
            ),
            sides = 8
        )
        // Small central steel stud boss in the chest medallion
        mb.setMaterial(0.86f, 0.89f, 0.94f, PbrMaterialBank.MAT_STEEL)
        mb.addEllipsoid(0.962f, 1.24f, 0f, 0.018f, 0.024f, 0.024f, stacks = 4, slices = 8)
        return mb.buildVertexArray()
    }

    /**
     * Refined S-curved equine neck & chiseled skull:
     * balanced destrier neck height (poll ~1.91m world), throatlatch notch, prominent cheek jowl,
     * slender dished nasal bridge, brow ridge + recessed eyes, winged flared nostrils, parted muzzle/lips,
     * forward-hollowed alert ears, true crest-mounted mane + side locks + forelock, and snug bridle/reins.
     * Pivoted at (0.58f, 1.32f, 0f) in horse-local coordinates.
     */
    private fun buildHorseNeckHead(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.90f, 0.88f, 0.85f, PbrMaterialBank.MAT_HORSEHAIR)

        // 1) Balanced muscular arched neck emerging naturally from withers & chest
        val neckRings = listOf(
            SpineRing(-0.16f, -0.07f, 0f, 0.252f, 0.158f, pinchDorsal = 0.70f, aoShade = 0.86f),
            SpineRing(-0.02f,  0.04f, 0f, 0.224f, 0.140f, pinchDorsal = 0.68f, aoShade = 0.94f),
            SpineRing( 0.11f,  0.17f, 0f, 0.190f, 0.118f, pinchDorsal = 0.68f, aoShade = 0.98f),
            SpineRing( 0.23f,  0.31f, 0f, 0.156f, 0.098f, pinchDorsal = 0.70f, aoShade = 1.00f),
            SpineRing( 0.31f,  0.44f, 0f, 0.126f, 0.082f, pinchDorsal = 0.74f, aoShade = 0.98f),
            SpineRing( 0.35f,  0.53f, 0f, 0.104f, 0.070f, pinchDorsal = 0.78f, aoShade = 0.94f),
            SpineRing( 0.35f,  0.59f, 0f, 0.086f, 0.058f, pinchDorsal = 0.84f, aoShade = 0.90f)
        )
        mb.addLoftAlongSpine(
            rings = neckRings,
            sides = 28, capStart = true, capEnd = true, uvTileU = 1.8f, uvTileV = 1.8f,
            radialOffsetFn = { ringIdx, theta ->
                val st = sin(theta)
                val ct = cos(theta)
                val jugularGroove = if (ringIdx in 1..5 && abs(st) > 0.58f && ct in -0.68f..0.15f) -0.013f else 0f
                val windpipeRidge = if (ringIdx in 1..4 && ct < -0.78f) 0.010f * (-ct - 0.78f) / 0.22f else 0f
                val nuchalCrest = if (ct > 0.62f) 0.016f * (ct - 0.62f) / 0.38f else 0f
                jugularGroove + windpipeRidge + nuchalCrest
            },
            aoFn = { ringIdx, theta ->
                if (ringIdx in 1..5 && cos(theta) < -0.58f) 0.78f else 1f
            }
        )

        // 2) Chiseled Equine Skull (~0.56m poll-to-muzzle, 34 sides, 10 spine rings)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(0.32f, 0.615f, 0f, 0.048f, 0.038f, aoShade = 0.88f), // Occipital poll crest
                SpineRing(0.37f, 0.600f, 0f, 0.094f, 0.072f, aoShade = 0.96f), // Cranium
                SpineRing(0.43f, 0.550f, 0f, 0.114f, 0.080f, aoShade = 1.00f), // Cheek / Masseter jowl peak
                SpineRing(0.49f, 0.485f, 0f, 0.100f, 0.072f, aoShade = 1.00f), // Orbital sockets & brow arch
                SpineRing(0.55f, 0.415f, 0f, 0.078f, 0.054f, aoShade = 0.98f), // Mid-face taper
                SpineRing(0.62f, 0.340f, 0f, 0.064f, 0.044f, aoShade = 0.98f), // Slender nasal bridge
                SpineRing(0.68f, 0.275f, 0f, 0.058f, 0.042f, aoShade = 0.98f), // Pre-nostril taper
                SpineRing(0.73f, 0.225f, 0f, 0.062f, 0.050f, aoShade = 0.96f), // Winged nostrils
                SpineRing(0.77f, 0.190f, 0f, 0.050f, 0.042f, aoShade = 0.92f), // Parted lips & chin
                SpineRing(0.79f, 0.172f, 0f, 0.022f, 0.020f, aoShade = 0.84f)  // Muzzle tip
            ),
            sides = 34, capStart = true, capEnd = true, uvTileU = 1.5f, uvTileV = 1.5f,
            radialOffsetFn = { ringIdx, theta ->
                val ct = cos(theta)
                val absAng = abs(atan2(sin(theta), ct))
                var disp = 0f
                if (ringIdx in 3..6 && ct > 0.70f) disp -= 0.012f * (ct - 0.70f) / 0.30f
                if (ringIdx in 2..3 && absAng in 1.50f..2.45f) disp += 0.022f
                if (ringIdx in 3..6 && ct < -0.76f) disp -= 0.010f
                if (ringIdx == 4 && abs(absAng - 1.24f) < 0.24f) disp += 0.008f
                if (ringIdx == 3) {
                    val browDist = abs(absAng - 0.66f)
                    if (browDist < 0.26f) disp += 0.013f * (1f - browDist / 0.26f)
                    val eyeDist = abs(absAng - 1.06f)
                    if (eyeDist < 0.26f) disp -= 0.018f * (1f - eyeDist / 0.26f)
                }
                if (ringIdx == 7) {
                    val nosWing = abs(absAng - 0.90f)
                    if (nosWing < 0.34f) disp += 0.015f * (1f - nosWing / 0.34f)
                    val nosHole = abs(absAng - 0.88f)
                    if (nosHole < 0.14f) disp -= 0.020f * (1f - nosHole / 0.14f)
                }
                if (ringIdx == 8 && absAng in 1.25f..2.10f) disp -= 0.009f
                disp
            },
            aoFn = { ringIdx, theta ->
                val absAng = abs(atan2(sin(theta), cos(theta)))
                when {
                    ringIdx == 3 && abs(absAng - 1.06f) < 0.24f -> 0.50f
                    ringIdx == 7 && abs(absAng - 0.88f) < 0.18f -> 0.34f
                    ringIdx in 3..6 && cos(theta) < -0.60f -> 0.74f
                    else -> 1f
                }
            }
        )

        // Recessed dark glossy lateral eyes seated cleanly in orbital sockets
        mb.setMaterial(0.11f, 0.08f, 0.06f, PbrMaterialBank.MAT_HORSEHAIR)
        for (side in listOf(-1f, 1f)) {
            mb.addEllipsoid(0.495f, 0.498f, side * 0.056f, 0.012f, 0.010f, 0.007f, stacks = 6, slices = 10)
        }

        // Alert forward-angled equine ears with FRONT-facing inner pinna hollow (cos(theta) < -0.25)
        mb.setMaterial(0.76f, 0.72f, 0.68f, PbrMaterialBank.MAT_HORSEHAIR)
        for (side in listOf(-1f, 1f)) {
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(0.360f, 0.652f, side * 0.044f, 0.022f, 0.018f, aoShade = 0.88f),
                    SpineRing(0.382f, 0.725f, side * 0.052f, 0.019f, 0.014f, aoShade = 0.96f),
                    SpineRing(0.400f, 0.780f, side * 0.048f, 0.006f, 0.004f, aoShade = 1.00f)
                ),
                sides = 14, capStart = false, capEnd = true,
                radialOffsetFn = { ringIdx, theta -> if (ringIdx >= 1 && cos(theta) < -0.25f) -0.008f else 0f },
                aoFn = { ringIdx, theta -> if (ringIdx >= 1 && cos(theta) < -0.20f) 0.45f else 1f }
            )
        }

        // 3) True Dorsal-Crest Mane + Side Locks computed directly on outer nuchal ridge
        val maneCrest = ArrayList<SpineRing>(neckRings.size)
        for (i in neckRings.indices) {
            val prev = neckRings[(i - 1).coerceAtLeast(0)]
            val next = neckRings[(i + 1).coerceAtMost(neckRings.lastIndex)]
            val tx = next.px - prev.px
            val ty = next.py - prev.py
            val len = sqrt(tx * tx + ty * ty).coerceAtLeast(1e-4f)
            val ux = -ty / len
            val uy = tx / len
            val cur = neckRings[i]
            val crestOff = cur.rx * cur.pinchDorsal + 0.014f
            maneCrest.add(
                SpineRing(
                    cur.px + ux * crestOff,
                    cur.py + uy * crestOff,
                    0.006f,
                    0.028f + 0.012f * sin((i.toFloat() / neckRings.lastIndex) * PI.toFloat()),
                    0.014f,
                    pinchDorsal = 0.52f,
                    aoShade = 0.86f + 0.14f * sin((i.toFloat() / neckRings.lastIndex) * PI.toFloat())
                )
            )
        }
        mb.setMaterial(0.15f, 0.12f, 0.09f, PbrMaterialBank.MAT_HORSEHAIR)
        mb.addLoftAlongSpine(rings = maneCrest, sides = 12, capStart = true, capEnd = true)

        // Tapered mane locks draping naturally down +Z side of neck crest
        for (i in 1 until maneCrest.lastIndex) {
            val c = maneCrest[i]
            val cNext = maneCrest[i + 1]
            val mx = (c.px + cNext.px) * 0.5f
            val my = (c.py + cNext.py) * 0.5f
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(mx,         my,         0.010f, 0.022f, 0.010f, aoShade = 0.88f),
                    SpineRing(mx + 0.02f, my - 0.05f, 0.058f, 0.024f, 0.011f, aoShade = 0.96f),
                    SpineRing(mx + 0.03f, my - 0.11f, 0.088f, 0.006f, 0.005f, aoShade = 0.84f)
                ),
                sides = 8
            )
        }
        // Fitted forelock rooted at poll between ears, sweeping cleanly over upper forehead
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(0.375f, 0.658f, 0.000f, 0.016f, 0.014f, aoShade = 0.88f),
                SpineRing(0.435f, 0.630f, 0.008f, 0.015f, 0.011f, aoShade = 0.96f),
                SpineRing(0.495f, 0.568f, 0.012f, 0.005f, 0.004f, aoShade = 0.86f)
            ),
            sides = 8
        )

        // 4) Snug Leather Bridle: browband/throat, cheekpieces, cavesson noseband, brass bit & reins
        mb.setMaterial(0.30f, 0.18f, 0.10f, PbrMaterialBank.MAT_LEATHER)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(0.395f, 0.585f, 0f, 0.112f, 0.078f),
                SpineRing(0.415f, 0.568f, 0f, 0.118f, 0.082f),
                SpineRing(0.425f, 0.558f, 0f, 0.115f, 0.080f)
            ),
            sides = 22, capStart = true, capEnd = true
        )
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(0.665f, 0.295f, 0f, 0.064f, 0.048f),
                SpineRing(0.690f, 0.268f, 0f, 0.065f, 0.050f)
            ),
            sides = 22, capStart = true, capEnd = true
        )
        for (side in listOf(-1f, 1f)) {
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(0.415f, 0.575f, side * 0.076f, 0.008f, 0.006f),
                    SpineRing(0.555f, 0.420f, side * 0.062f, 0.008f, 0.006f),
                    SpineRing(0.718f, 0.235f, side * 0.052f, 0.008f, 0.006f)
                ),
                sides = 8
            )
        }
        mb.setMaterial(0.82f, 0.66f, 0.30f, PbrMaterialBank.MAT_STEEL)
        for (side in listOf(-1f, 1f)) {
            mb.addMedallion(0.728f, 0.228f, side * 0.054f, 0f, 0f, side, radius = 0.017f, depth = 0.006f, sides = 10)
            mb.addMedallion(0.422f, 0.562f, side * 0.084f, 0f, 0.2f, side, radius = 0.014f, depth = 0.005f, sides = 8)
        }
        mb.setMaterial(0.26f, 0.15f, 0.09f, PbrMaterialBank.MAT_LEATHER)
        for (side in listOf(-1f, 1f)) {
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing( 0.722f, 0.224f, side * 0.058f, 0.007f, 0.006f),
                    SpineRing( 0.500f, 0.245f, side * 0.098f, 0.007f, 0.006f),
                    SpineRing( 0.260f, 0.220f, side * 0.132f, 0.007f, 0.006f),
                    SpineRing( 0.040f, 0.200f, side * 0.150f, 0.007f, 0.006f),
                    SpineRing(-0.140f, 0.190f, side * 0.145f, 0.007f, 0.006f)
                ),
                sides = 8
            )
        }
        return mb.buildVertexArray()
    }

    /**
     * Steel chamfron fitted to the rebuilt skull with sculpted brass medial rib and open eye cutouts.
     */
    private fun buildHorseChamfron(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.84f, 0.87f, 0.91f, PbrMaterialBank.MAT_STEEL)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(0.42f, 0.56f, 0f, 0.118f, 0.082f, aoShade = 0.92f),
                SpineRing(0.52f, 0.45f, 0f, 0.094f, 0.064f, aoShade = 0.98f),
                SpineRing(0.68f, 0.28f, 0f, 0.068f, 0.050f, aoShade = 0.94f)
            ),
            sides = 22, capStart = false, capEnd = true,
            radialOffsetFn = { ringIdx, theta ->
                val ct = cos(theta)
                val absAng = abs(atan2(sin(theta), ct))
                when {
                    ct < -0.15f -> -0.022f // Keep lower jaw unencumbered
                    ringIdx == 1 && abs(absAng - 1.05f) < 0.26f -> -0.015f // Eye clearance
                    else -> 0f
                }
            }
        )
        // Gilded brass medial nasal ridge, forehead rondel & temple rivets
        mb.setMaterial(0.88f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(0.45f, 0.652f, 0f, 0.015f, 0.013f),
                SpineRing(0.67f, 0.352f, 0f, 0.013f, 0.011f)
            ),
            sides = 8
        )
        mb.addMedallion(0.485f, 0.592f, 0f, 0.72f, 0.69f, 0f, radius = 0.036f, depth = 0.016f, sides = 12)
        for (sz in floatArrayOf(-0.078f, 0.078f)) {
            mb.addEllipsoid(0.46f, 0.57f, sz, 0.012f, 0.012f, 0.012f, stacks = 3, slices = 6)
        }
        // Forged steel forehead spike emerging from center of gilded rondel
        mb.setMaterial(0.86f, 0.90f, 0.95f, PbrMaterialBank.MAT_STEEL)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(0.492f, 0.600f, 0f, 0.015f, 0.015f),
                SpineRing(0.556f, 0.662f, 0f, 0.003f, 0.003f)
            ),
            sides = 8
        )
        return mb.buildVertexArray()
    }

    /**
     * Pivoted at tail dock (0, 0, 0) = horse-local (-0.94f, 1.38f, 0f).
     */
    private fun buildHorseTail(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.15f, 0.12f, 0.10f, PbrMaterialBank.MAT_HORSEHAIR)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing( 0.00f,  0.00f, 0f, 0.042f, 0.036f),
                SpineRing(-0.14f, -0.15f, 0f, 0.068f, 0.054f),
                SpineRing(-0.24f, -0.48f, 0f, 0.072f, 0.058f),
                SpineRing(-0.20f, -0.84f, 0f, 0.016f, 0.014f)
            ),
            sides = 14, capStart = true, capEnd = false, rightHintZ = 1f
        )
        for (side in listOf(-0.030f, 0.030f)) {
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(-0.10f, -0.13f, side * 0.5f, 0.034f, 0.028f),
                    SpineRing(-0.22f, -0.44f, side,        0.044f, 0.034f),
                    SpineRing(-0.18f, -0.76f, side * 1.1f, 0.011f, 0.010f)
                ),
                sides = 10, capStart = false, capEnd = false
            )
        }
        return mb.buildVertexArray()
    }

    // Foreleg Upper: pivoted at (0.58f, 1.06f, +-0.148f); muscular shoulder/elbow tapering to carpal knee at (0f, -0.44f, 0f)
    private fun buildHorseLegUpper(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.90f, 0.88f, 0.85f, PbrMaterialBank.MAT_HORSEHAIR)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing( 0.04f,  0.11f, 0f, 0.124f, 0.082f, aoShade = 0.90f),
                SpineRing(-0.02f, -0.02f, 0f, 0.104f, 0.072f, aoShade = 0.96f), // Elbow / triceps
                SpineRing( 0.01f, -0.22f, 0f, 0.072f, 0.052f, aoShade = 1.00f), // Muscular forearm
                SpineRing( 0.00f, -0.40f, 0f, 0.048f, 0.040f, aoShade = 0.98f),
                SpineRing( 0.00f, -0.44f, 0f, 0.050f, 0.042f, aoShade = 0.96f)  // Carpal knee joint
            ),
            sides = 20, capStart = true, capEnd = true, rightHintZ = 1f
        )
        return mb.buildVertexArray()
    }

    // Foreleg Lower: knee (0,0,0) -> perpendicular spine-lofted cannon + flexor tendon -> fetlock -> sloped pastern -> flat hoof at y=-0.62
    private fun buildHorseLegLower(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.88f, 0.86f, 0.83f, PbrMaterialBank.MAT_HORSEHAIR)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing( 0.000f,  0.025f, 0f, 0.048f, 0.040f, aoShade = 0.96f), // Knee cap
                SpineRing(-0.006f, -0.060f, 0f, 0.039f, 0.029f, aoShade = 1.00f), // Upper cannon + tendon
                SpineRing(-0.009f, -0.340f, 0f, 0.036f, 0.028f, aoShade = 1.00f), // Lower cannon
                SpineRing(-0.014f, -0.400f, 0f, 0.044f, 0.038f, aoShade = 0.96f), // Rounded fetlock joint
                SpineRing( 0.028f, -0.505f, 0f, 0.039f, 0.036f, aoShade = 0.94f), // 50-deg sloped pastern
                SpineRing( 0.045f, -0.535f, 0f, 0.042f, 0.039f, aoShade = 0.92f)  // Coronet rim
            ),
            sides = 18, capStart = true, capEnd = true, rightHintZ = 1f,
            radialOffsetFn = { ringIdx, theta ->
                // Distinct flexor tendon ridge on rear (-X) aspect of cannon bone
                if (ringIdx in 1..2 && cos(theta) < -0.65f) 0.006f else 0f
            }
        )
        // Dark keratin hoof wall seated flush at y = -0.610f
        mb.setMaterial(0.16f, 0.14f, 0.13f, PbrMaterialBank.MAT_LEATHER)
        mb.addSculptedLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                SculptedRing(-0.528f, 0.045f, 0.042f, offsetY = 0.042f, aoShade = 0.92f),
                SculptedRing(-0.612f, 0.062f, 0.056f, offsetY = 0.060f, aoShade = 0.86f)
            ),
            sides = 18
        )
        // Steel horseshoe touching y = -0.620f exact (1.06 - 0.44 - 0.62 = 0.00)
        mb.setMaterial(0.58f, 0.61f, 0.66f, PbrMaterialBank.MAT_STEEL)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.610f, 0.063f, 0.057f, offsetY = 0.060f),
                LoftRing(-0.620f, 0.063f, 0.057f, offsetY = 0.060f)
            ),
            sides = 16
        )
        return mb.buildVertexArray()
    }

    // Hindleg Upper: pivoted at (-0.62f, 1.12f, +-0.158f); muscular thigh/stifle -> gaskin -> pointed hock at (-0.125f, -0.50f)
    private fun buildHorseHindLegUpper(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.90f, 0.88f, 0.85f, PbrMaterialBank.MAT_HORSEHAIR)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing( 0.020f,  0.110f, 0f, 0.162f, 0.104f, aoShade = 0.92f),
                SpineRing( 0.072f, -0.110f, 0f, 0.134f, 0.086f, aoShade = 1.00f), // Forward stifle crest
                SpineRing(-0.025f, -0.320f, 0f, 0.088f, 0.060f, aoShade = 0.98f), // Gaskin
                SpineRing(-0.125f, -0.500f, 0f, 0.056f, 0.042f, aoShade = 0.94f)  // Pointed hock (tuber calcis)
            ),
            sides = 22, capStart = true, capEnd = true, rightHintZ = 1f
        )
        return mb.buildVertexArray()
    }

    // Hindleg Lower: hock (0,0,0) -> vertical spine-lofted cannon -> fetlock -> sloped pastern -> flat hoof at y=-0.62
    private fun buildHorseHindLegLower(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.88f, 0.86f, 0.83f, PbrMaterialBank.MAT_HORSEHAIR)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing( 0.000f,  0.030f, 0f, 0.052f, 0.040f, aoShade = 0.96f), // Pointed hock cap
                SpineRing( 0.025f, -0.060f, 0f, 0.041f, 0.031f, aoShade = 1.00f), // Tarsus -> upper cannon
                SpineRing( 0.045f, -0.340f, 0f, 0.037f, 0.029f, aoShade = 1.00f), // Vertical hind cannon
                SpineRing( 0.038f, -0.400f, 0f, 0.044f, 0.038f, aoShade = 0.96f), // Fetlock
                SpineRing( 0.080f, -0.505f, 0f, 0.039f, 0.036f, aoShade = 0.94f), // Sloped pastern
                SpineRing( 0.096f, -0.535f, 0f, 0.042f, 0.039f, aoShade = 0.92f)  // Coronet
            ),
            sides = 18, capStart = true, capEnd = true, rightHintZ = 1f,
            radialOffsetFn = { ringIdx, theta ->
                if (ringIdx in 1..2 && cos(theta) < -0.65f) 0.006f else 0f
            }
        )
        mb.setMaterial(0.16f, 0.14f, 0.13f, PbrMaterialBank.MAT_LEATHER)
        mb.addSculptedLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                SculptedRing(-0.528f, 0.045f, 0.042f, offsetY = 0.094f, aoShade = 0.92f),
                SculptedRing(-0.612f, 0.062f, 0.056f, offsetY = 0.112f, aoShade = 0.86f)
            ),
            sides = 18
        )
        mb.setMaterial(0.58f, 0.61f, 0.66f, PbrMaterialBank.MAT_STEEL)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.610f, 0.063f, 0.057f, offsetY = 0.112f),
                LoftRing(-0.620f, 0.063f, 0.057f, offsetY = 0.112f)
            ),
            sides = 16
        )
        return mb.buildVertexArray()
    }

    // =========================================================================
    // SOLDIER ANATOMY & MEDIEVAL ARMOR TIERS (+X FORWARD, +Y UP, +Z RIGHT)
    // Authentic ~1.76m human ratios (~0.48m shoulders, 1:7.7 head-to-body ratio)
    // =========================================================================
    private fun SculptMeshBuilder.addPleatedSkirtWing(
        cx: Float,
        topY: Float,
        botY: Float,
        topR: Float,
        botR: Float,
        centerAngleRad: Float,
        arcRad: Float,
        thickness: Float,
        pleatCount: Float,
        pleatAmp: Float,
        rings: Int = 5,
        segs: Int = 18,
        rxScale: Float = 0.78f
    ) {
        val outerPts = Array(rings) { FloatArray((segs + 1) * 3) }
        val innerPts = Array(rings) { FloatArray((segs + 1) * 3) }
        val aoPts = Array(rings) { FloatArray(segs + 1) }

        for (i in 0 until rings) {
            val v = i.toFloat() / (rings - 1)
            val y = topY + (botY - topY) * v
            // Natural gravity flare with gentle knee drape curve
            val rBase = topR + (botR - topR) * (v * 0.72f + v * v * 0.28f)
            val foldGrow = 0.25f + 0.75f * v
            for (j in 0..segs) {
                val u = j.toFloat() / segs
                val ang = centerAngleRad - arcRad * 0.5f + u * arcRad
                val edgeTaper = sin(u * PI.toFloat()).coerceIn(0.25f, 1f)
                val pleatPhase = u * pleatCount * (2f * PI.toFloat())
                val fold = cos(pleatPhase) * pleatAmp * foldGrow * edgeTaper
                val rOut = rBase + fold + thickness * 0.5f
                val rIn = (rBase + fold * 0.65f - thickness * 0.5f).coerceAtLeast(0.05f)
                val ca = cos(ang); val sa = sin(ang)
                val idx = j * 3
                outerPts[i][idx] = cx + ca * rOut * rxScale
                outerPts[i][idx + 1] = y
                outerPts[i][idx + 2] = sa * rOut
                innerPts[i][idx] = cx + ca * rIn * rxScale
                innerPts[i][idx + 1] = y
                innerPts[i][idx + 2] = sa * rIn
                // Deepen shadow inside concave cloth fold troughs and top waist tuck
                val creaseAo = 0.80f + 0.20f * cos(pleatPhase)
                val topAo = 0.84f + 0.16f * v
                aoPts[i][j] = (creaseAo * topAo).coerceIn(0.62f, 1.0f)
            }
        }

        fun emitGrid(pts: Array<FloatArray>, flipNorm: Boolean) {
            for (i in 0 until rings - 1) {
                val v0 = i.toFloat() / (rings - 1)
                val v1 = (i + 1).toFloat() / (rings - 1)
                for (j in 0 until segs) {
                    val u0 = j.toFloat() / segs * 1.4f
                    val u1 = (j + 1).toFloat() / segs * 1.4f
                    val p00 = j * 3; val p10 = (j + 1) * 3
                    val ax = pts[i][p00]; val ay = pts[i][p00 + 1]; val az = pts[i][p00 + 2]
                    val bx = pts[i][p10]; val by = pts[i][p10 + 1]; val bz = pts[i][p10 + 2]
                    val cxp = pts[i + 1][p10]; val cyp = pts[i + 1][p10 + 1]; val czp = pts[i + 1][p10 + 2]
                    val dx = pts[i + 1][p00]; val dy = pts[i + 1][p00 + 1]; val dz = pts[i + 1][p00 + 2]

                    val e1x = bx - ax; val e1y = by - ay; val e1z = bz - az
                    val e2x = dx - ax; val e2y = dy - ay; val e2z = dz - az
                    var nx = e1y * e2z - e1z * e2y
                    var ny = e1z * e2x - e1x * e2z
                    var nz = e1x * e2y - e1y * e2x
                    val outDot = nx * ax + nz * az
                    if ((outDot < 0f && !flipNorm) || (outDot > 0f && flipNorm)) {
                        nx = -nx; ny = -ny; nz = -nz
                    }
                    val a00 = aoPts[i][j]; val a10 = aoPts[i][j + 1]
                    val a11 = aoPts[i + 1][j + 1]; val a01 = aoPts[i + 1][j]
                    if (!flipNorm) {
                        addVertex(ax, ay, az, nx, ny, nz, u0, v0, a00)
                        addVertex(cxp, cyp, czp, nx, ny, nz, u1, v1, a11)
                        addVertex(bx, by, bz, nx, ny, nz, u1, v0, a10)
                        addVertex(ax, ay, az, nx, ny, nz, u0, v0, a00)
                        addVertex(dx, dy, dz, nx, ny, nz, u0, v1, a01)
                        addVertex(cxp, cyp, czp, nx, ny, nz, u1, v1, a11)
                    } else {
                        addVertex(ax, ay, az, nx, ny, nz, u0, v0, a00 * 0.72f)
                        addVertex(bx, by, bz, nx, ny, nz, u1, v0, a10 * 0.72f)
                        addVertex(cxp, cyp, czp, nx, ny, nz, u1, v1, a11 * 0.72f)
                        addVertex(ax, ay, az, nx, ny, nz, u0, v0, a00 * 0.72f)
                        addVertex(cxp, cyp, czp, nx, ny, nz, u1, v1, a11 * 0.72f)
                        addVertex(dx, dy, dz, nx, ny, nz, u0, v1, a01 * 0.72f)
                    }
                }
            }
        }
        emitGrid(outerPts, flipNorm = false)
        emitGrid(innerPts, flipNorm = true)

        // Thickness caps along bottom hem and vertical front/back riding slits
        val bot = rings - 1
        for (j in 0 until segs) {
            val p0 = j * 3; val p1 = (j + 1) * 3
            val ox0 = outerPts[bot][p0]; val oy0 = outerPts[bot][p0 + 1]; val oz0 = outerPts[bot][p0 + 2]
            val ox1 = outerPts[bot][p1]; val oy1 = outerPts[bot][p1 + 1]; val oz1 = outerPts[bot][p1 + 2]
            val ix0 = innerPts[bot][p0]; val iy0 = innerPts[bot][p0 + 1]; val iz0 = innerPts[bot][p0 + 2]
            val ix1 = innerPts[bot][p1]; val iy1 = innerPts[bot][p1 + 1]; val iz1 = innerPts[bot][p1 + 2]
            addVertex(ox0, oy0, oz0, 0f, -1f, 0f, 0f, 0f, 0.78f)
            addVertex(ix1, iy1, iz1, 0f, -1f, 0f, 1f, 1f, 0.78f)
            addVertex(ox1, oy1, oz1, 0f, -1f, 0f, 1f, 0f, 0.78f)
            addVertex(ox0, oy0, oz0, 0f, -1f, 0f, 0f, 0f, 0.78f)
            addVertex(ix0, iy0, iz0, 0f, -1f, 0f, 0f, 1f, 0.78f)
            addVertex(ix1, iy1, iz1, 0f, -1f, 0f, 1f, 1f, 0.78f)
        }
        for (edgeJ in listOf(0, segs)) {
            val p = edgeJ * 3
            val sign = if (edgeJ == 0) -1f else 1f
            for (i in 0 until rings - 1) {
                val ox0 = outerPts[i][p]; val oy0 = outerPts[i][p + 1]; val oz0 = outerPts[i][p + 2]
                val ox1 = outerPts[i + 1][p]; val oy1 = outerPts[i + 1][p + 1]; val oz1 = outerPts[i + 1][p + 2]
                val ix0 = innerPts[i][p]; val iy0 = innerPts[i][p + 1]; val iz0 = innerPts[i][p + 2]
                val ix1 = innerPts[i + 1][p]; val iy1 = innerPts[i + 1][p + 1]; val iz1 = innerPts[i + 1][p + 2]
                val nx = -sin(centerAngleRad) * sign; val nz = cos(centerAngleRad) * sign
                addVertex(ox0, oy0, oz0, nx, 0f, nz, 0f, 0f, 0.82f)
                addVertex(ox1, oy1, oz1, nx, 0f, nz, 0f, 1f, 0.82f)
                addVertex(ix1, iy1, iz1, nx, 0f, nz, 1f, 1f, 0.82f)
                addVertex(ox0, oy0, oz0, nx, 0f, nz, 0f, 0f, 0.82f)
                addVertex(ix1, iy1, iz1, nx, 0f, nz, 1f, 1f, 0.82f)
                addVertex(ix0, iy0, iz0, nx, 0f, nz, 1f, 0f, 0.82f)
            }
        }
    }

    private fun buildSoldierTorso(tier: Int): FloatArray {
        val mb = SculptMeshBuilder()

        // 1) Tailored Pleated Kaftan Skirt (open front/back riding slits, vertical drape pleats, oiled leather trim)
        val coatBottomY = when (tier) {
            0 -> -0.45f
            1 -> -0.52f
            else -> -0.58f
        }
        mb.setMaterial(0.92f, 0.91f, 0.88f, PbrMaterialBank.MAT_CLOTH)
        for (side in listOf(-1f, 1f)) {
            mb.addPleatedSkirtWing(
                cx = 0f,
                topY = 0.03f,
                botY = coatBottomY,
                topR = 0.154f,
                botR = 0.206f,
                centerAngleRad = side * 0.53f * PI.toFloat(),
                arcRad = 0.86f * PI.toFloat(),
                thickness = 0.017f,
                pleatCount = 4.5f,
                pleatAmp = 0.0095f,
                rings = 6,
                segs = 18,
                rxScale = 0.78f
            )
        }
        // Oiled leather lower hem binding fitted to elliptical kaftan hem
        mb.setMaterial(0.28f, 0.17f, 0.10f, PbrMaterialBank.MAT_LEATHER)
        for (side in listOf(-1f, 1f)) {
            mb.addCurvedShell(
                cx = 0f, cy = coatBottomY + 0.016f, cz = 0f,
                radius = 0.206f * 0.78f, arcRad = 0.86f * PI.toFloat(), centerAngleRad = side * 0.53f * PI.toFloat(),
                height = 0.032f, thickness = 0.021f, topScale = 0.97f, bottomScale = 1.03f, segments = 12,
                rzRadius = 0.206f
            )
        }

        when (tier) {
            0 -> {
                // Levy / Archer: Sculpted quilted gambeson + leather cross-baldrics + brass buckle
                mb.setMaterial(0.88f, 0.84f, 0.76f, PbrMaterialBank.MAT_GAMBESON)
                mb.addSculptedLoft(
                    cx = 0f, cy = 0f, cz = 0f,
                    rings = listOf(
                        SculptedRing(-0.02f, 0.114f, 0.146f, aoShade = 0.88f),
                        SculptedRing( 0.10f, 0.118f, 0.156f, cleftTop = 0.004f, cleftBottom = 0.010f, aoShade = 0.95f),
                        SculptedRing( 0.23f, 0.130f, 0.174f, cleftTop = 0.006f, cleftBottom = 0.012f, aoShade = 1.00f),
                        SculptedRing( 0.36f, 0.130f, 0.188f, cleftTop = 0.006f, cleftBottom = 0.010f, aoShade = 1.00f),
                        SculptedRing( 0.44f, 0.116f, 0.182f, aoShade = 0.96f),
                        SculptedRing( 0.50f, 0.068f, 0.072f, aoShade = 0.86f)
                    ),
                    sides = 24, uvTileU = 2.4f, uvTileV = 2.2f
                )
                mb.setMaterial(0.32f, 0.20f, 0.12f, PbrMaterialBank.MAT_LEATHER)
                mb.addCurvedShell(0f, 0.405f, 0f, 0.128f, 3.8f, 0f, 0.064f, 0.018f, 0.86f, 1.06f, segments = 14, rzRadius = 0.172f)
                mb.addSlantedPlate(0.128f, 0.23f, 0f, 0.009f, 0.185f, 0.019f, pitchZRad = 0.04f, rollXRad = 0.42f)
                mb.addSlantedPlate(0.128f, 0.23f, 0f, 0.009f, 0.185f, 0.019f, pitchZRad = 0.04f, rollXRad = -0.42f)
                mb.setMaterial(0.80f, 0.65f, 0.28f, PbrMaterialBank.MAT_STEEL)
                mb.addMedallion(0.136f, 0.23f, 0f, 1f, 0f, 0f, radius = 0.017f, depth = 0.008f, sides = 8)
            }
            1 -> {
                // Veteran / Medium Infantry: Mail shirt + anatomical lamellar cuirass + elliptical tassets + brass medallions
                mb.setMaterial(0.74f, 0.76f, 0.80f, PbrMaterialBank.MAT_CHAINMAIL)
                mb.addSculptedLoft(
                    cx = 0f, cy = 0f, cz = 0f,
                    rings = listOf(
                        SculptedRing(-0.02f, 0.116f, 0.148f, aoShade = 0.88f),
                        SculptedRing( 0.22f, 0.134f, 0.178f, cleftBottom = 0.010f, aoShade = 1.00f),
                        SculptedRing( 0.43f, 0.128f, 0.194f, aoShade = 0.98f),
                        SculptedRing( 0.50f, 0.070f, 0.074f, aoShade = 0.86f)
                    ),
                    sides = 24, uvTileU = 2.6f, uvTileV = 2.2f
                )
                mb.setMaterial(0.84f, 0.78f, 0.74f, PbrMaterialBank.MAT_LAMELLAR)
                mb.addSculptedLoft(
                    cx = 0f, cy = 0f, cz = 0f,
                    rings = listOf(
                        SculptedRing(0.02f, 0.124f, 0.156f, aoShade = 0.90f),
                        SculptedRing(0.14f, 0.132f, 0.168f, cleftTop = 0.004f, cleftBottom = 0.008f, aoShade = 0.96f),
                        SculptedRing(0.27f, 0.142f, 0.184f, cleftTop = 0.005f, cleftBottom = 0.010f, aoShade = 1.00f),
                        SculptedRing(0.41f, 0.132f, 0.190f, aoShade = 0.96f)
                    ),
                    sides = 24, uvTileU = 2.5f, uvTileV = 1.8f
                )
                for (side in listOf(-1f, 1f)) {
                    mb.setMaterial(0.84f, 0.78f, 0.74f, PbrMaterialBank.MAT_LAMELLAR)
                    mb.addCurvedShell(
                        cx = 0f, cy = -0.155f, cz = 0f,
                        radius = 0.126f, arcRad = 0.72f * PI.toFloat(), centerAngleRad = side * 0.45f * PI.toFloat(),
                        height = 0.26f, thickness = 0.022f, topScale = 0.94f, bottomScale = 1.18f, segments = 12,
                        rzRadius = 0.160f
                    )
                    mb.setMaterial(0.28f, 0.17f, 0.10f, PbrMaterialBank.MAT_LEATHER)
                    mb.addCurvedShell(
                        cx = 0f, cy = -0.275f, cz = 0f,
                        radius = 0.149f, arcRad = 0.72f * PI.toFloat(), centerAngleRad = side * 0.45f * PI.toFloat(),
                        height = 0.024f, thickness = 0.025f, topScale = 0.98f, bottomScale = 1.02f, segments = 12,
                        rzRadius = 0.189f
                    )
                }
                mb.setMaterial(0.30f, 0.18f, 0.10f, PbrMaterialBank.MAT_LEATHER)
                mb.addCurvedShell(0f, 0.415f, 0f, 0.130f, 3.6f, 0f, 0.062f, 0.020f, 0.86f, 1.06f, segments = 14, rzRadius = 0.178f)
                mb.setMaterial(0.84f, 0.68f, 0.28f, PbrMaterialBank.MAT_STEEL)
                for (side in listOf(-1f, 1f)) {
                    mb.addMedallion(0.138f, 0.315f, side * 0.072f, 0.92f, 0.12f, side * 0.36f, radius = 0.020f, depth = 0.010f)
                }
            }
            else -> {
                // Hero / Elite Warlord: Fitted lamellar cuirass, twin pectoral bibs, etched brass medallions, knotted sash & elliptical tassets
                mb.setMaterial(0.86f, 0.80f, 0.76f, PbrMaterialBank.MAT_LAMELLAR)
                mb.addSculptedLoft(
                    cx = 0f, cy = 0f, cz = 0f,
                    rings = listOf(
                        SculptedRing(-0.02f, 0.124f, 0.154f, aoShade = 0.90f),
                        SculptedRing( 0.12f, 0.134f, 0.168f, cleftTop = 0.004f, cleftBottom = 0.009f, aoShade = 0.96f),
                        SculptedRing( 0.25f, 0.146f, 0.186f, cleftTop = 0.006f, cleftBottom = 0.011f, aoShade = 1.00f),
                        SculptedRing( 0.39f, 0.140f, 0.196f, cleftTop = 0.004f, cleftBottom = 0.008f, aoShade = 1.00f),
                        SculptedRing( 0.45f, 0.122f, 0.186f, aoShade = 0.95f),
                        SculptedRing( 0.50f, 0.074f, 0.078f, aoShade = 0.84f)
                    ),
                    sides = 24, uvTileU = 2.6f, uvTileV = 1.9f
                )
                // Oiled leather collar & throat guard
                mb.setMaterial(0.26f, 0.16f, 0.09f, PbrMaterialBank.MAT_LEATHER)
                mb.addSculptedLoft(
                    cx = 0f, cy = 0f, cz = 0f,
                    rings = listOf(
                        SculptedRing(0.435f, 0.134f, 0.188f, aoShade = 0.92f),
                        SculptedRing(0.505f, 0.079f, 0.085f, aoShade = 0.82f)
                    ),
                    sides = 20
                )

                // Twin rectangular lamellar pectoral bibs with stitched leather trim & shoulder straps
                for (side in listOf(-1f, 1f)) {
                    mb.setMaterial(0.86f, 0.80f, 0.76f, PbrMaterialBank.MAT_LAMELLAR)
                    mb.addSlantedPlate(
                        cx = 0.134f, cy = 0.345f, cz = side * 0.073f,
                        hx = 0.017f, hy = 0.098f, hz = 0.064f,
                        pitchZRad = -0.10f, rollXRad = -side * 0.04f, yawYRad = side * 0.18f, uvScale = 0.95f
                    )
                    mb.setMaterial(0.26f, 0.16f, 0.09f, PbrMaterialBank.MAT_LEATHER)
                    mb.addSlantedPlate(
                        cx = 0.140f, cy = 0.250f, cz = side * 0.073f,
                        hx = 0.015f, hy = 0.013f, hz = 0.067f,
                        pitchZRad = -0.10f, rollXRad = -side * 0.04f, yawYRad = side * 0.18f
                    )
                    mb.addLoftAlongSpine(
                        rings = listOf(
                            SpineRing(0.11f, 0.435f, side * 0.078f, 0.010f, 0.032f, aoShade = 0.90f),
                            SpineRing(0.02f, 0.468f, side * 0.088f, 0.010f, 0.032f, aoShade = 0.95f),
                            SpineRing(-0.09f, 0.420f, side * 0.080f, 0.010f, 0.030f, aoShade = 0.86f)
                        ),
                        sides = 10
                    )
                }

                // Embossed brass medallions across collar bibs & mid-sternum
                mb.setMaterial(0.88f, 0.72f, 0.29f, PbrMaterialBank.MAT_STEEL)
                for (cz in listOf(-0.096f, -0.042f, 0.042f, 0.096f)) {
                    mb.addMedallion(0.144f, 0.402f, cz, 0.92f, 0.16f, cz * 2.2f, radius = 0.021f, depth = 0.011f, sides = 10)
                }
                mb.addMedallion(0.136f, 0.408f, 0f, 0.94f, 0.20f, 0f, radius = 0.019f, depth = 0.009f, sides = 10)
                for (cz in listOf(-0.096f, -0.036f, 0.036f, 0.096f)) {
                    mb.addMedallion(0.148f, 0.205f, cz, 0.93f, 0.04f, cz * 2.4f, radius = 0.021f, depth = 0.010f, sides = 10)
                }

                // Split Flared Elliptical Lamellar Thigh Tasset Skirts + Leather Binding + Brass Rosette Clusters
                for (side in listOf(-1f, 1f)) {
                    mb.setMaterial(0.86f, 0.80f, 0.76f, PbrMaterialBank.MAT_LAMELLAR)
                    mb.addCurvedShell(
                        cx = 0f, cy = -0.185f, cz = 0f,
                        radius = 0.128f, arcRad = 0.72f * PI.toFloat(), centerAngleRad = side * 0.45f * PI.toFloat(),
                        height = 0.33f, thickness = 0.024f, topScale = 0.92f, bottomScale = 1.22f, segments = 12,
                        rzRadius = 0.162f
                    )
                    mb.setMaterial(0.26f, 0.16f, 0.09f, PbrMaterialBank.MAT_LEATHER)
                    mb.addCurvedShell(
                        cx = 0f, cy = -0.340f, cz = 0f,
                        radius = 0.156f, arcRad = 0.72f * PI.toFloat(), centerAngleRad = side * 0.45f * PI.toFloat(),
                        height = 0.030f, thickness = 0.028f, topScale = 0.98f, bottomScale = 1.02f, segments = 12,
                        rzRadius = 0.198f
                    )
                    mb.setMaterial(0.88f, 0.72f, 0.29f, PbrMaterialBank.MAT_STEEL)
                    for ((ry, rx, rz) in listOf(
                        Triple(-0.125f, 0.130f, side * 0.078f),
                        Triple(-0.125f, 0.092f, side * 0.136f),
                        Triple(-0.226f, 0.138f, side * 0.096f),
                        Triple(-0.226f, 0.098f, side * 0.152f)
                    )) {
                        mb.addMedallion(rx, ry, rz, rx, -0.14f, rz * 1.15f, radius = 0.019f, depth = 0.010f, sides = 10)
                    }
                }
            }
        }

        // Knotted Multi-Fold Cloth Waist Sash + Draped Tails
        mb.setMaterial(0.94f, 0.92f, 0.89f, PbrMaterialBank.MAT_CLOTH)
        mb.addSculptedLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                SculptedRing(-0.032f, 0.132f, 0.163f, aoShade = 0.86f),
                SculptedRing(-0.005f, 0.138f, 0.168f, aoShade = 0.98f),
                SculptedRing( 0.025f, 0.132f, 0.163f, aoShade = 0.88f)
            ),
            sides = 20,
            radialOffsetFn = { i, theta -> if (i == 1) 0.004f * cos(theta * 6f) else 0f }
        )
        mb.addEllipsoid(0.140f, -0.004f, 0f, 0.020f, 0.020f, 0.034f, stacks = 5, slices = 10)
        for (side in listOf(-1f, 1f)) {
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(0.140f, -0.012f, side * 0.020f, 0.010f, 0.018f, aoShade = 0.94f),
                    SpineRing(0.160f, -0.088f, side * 0.044f, 0.009f, 0.023f, aoShade = 0.98f),
                    SpineRing(0.172f, -0.162f, side * 0.058f, 0.007f, 0.019f, aoShade = 0.90f)
                ),
                sides = 8
            )
        }

        // Leather Sword Belt & Angled Scabbard at Left Hip
        if (tier >= 1) {
            mb.setMaterial(0.26f, 0.16f, 0.09f, PbrMaterialBank.MAT_LEATHER)
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(-0.28f, -0.26f, -0.195f, 0.016f, 0.012f, aoShade = 0.84f),
                    SpineRing(-0.06f, -0.11f, -0.190f, 0.022f, 0.015f, aoShade = 0.94f),
                    SpineRing( 0.14f,  0.02f, -0.176f, 0.026f, 0.018f, aoShade = 0.96f)
                ),
                sides = 10
            )
            mb.setMaterial(0.84f, 0.68f, 0.28f, PbrMaterialBank.MAT_STEEL)
            mb.addEllipsoid(0.145f, 0.022f, -0.176f, 0.028f, 0.020f, 0.020f, stacks = 4, slices = 8)
            mb.addEllipsoid(-0.285f, -0.264f, -0.195f, 0.018f, 0.014f, 0.014f, stacks = 4, slices = 8)
        }
        return mb.buildVertexArray()
    }

    /**
     * Real 1:7.7 head proportions (chin ~0.048f, crown ~0.268f -> 0.220m head height).
     * Single continuous 26-sided sculpted male cranium & face with carved orbital sockets, brow ridge,
     * sculpted nasal bridge & nostrils, cheekbones, parted lips, jawline, and recessed eyes (zero cartoon ovals).
     */
    private fun buildHeadHelmet(kind: Int): FloatArray {
        val mb = SculptMeshBuilder()

        // 1) Continuous 44-Sided Sculpted Male Neck & Anatomical Face Cranium
        mb.setMaterial(0.80f, 0.65f, 0.54f, PbrMaterialBank.MAT_SKIN)
        mb.addSculptedLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                SculptedRing(-0.045f, 0.056f, 0.056f, aoShade = 0.84f),
                SculptedRing( 0.015f, 0.052f, 0.051f, offsetY = 0.004f, aoShade = 0.88f),
                SculptedRing( 0.052f, 0.068f, 0.050f, offsetY = 0.014f, aoShade = 0.76f),
                SculptedRing( 0.078f, 0.085f, 0.066f, offsetY = 0.008f, aoShade = 0.90f),
                SculptedRing( 0.098f, 0.091f, 0.074f, offsetY = 0.005f, aoShade = 0.95f),
                SculptedRing( 0.122f, 0.095f, 0.078f, offsetY = 0.004f, aoShade = 0.98f),
                SculptedRing( 0.144f, 0.098f, 0.080f, offsetY = 0.003f, aoShade = 1.00f),
                SculptedRing( 0.160f, 0.097f, 0.080f, offsetY = 0.001f, aoShade = 0.96f),
                SculptedRing( 0.178f, 0.098f, 0.079f, offsetY = 0.000f, aoShade = 1.00f),
                SculptedRing( 0.214f, 0.093f, 0.076f, offsetY = -0.005f, aoShade = 0.98f),
                SculptedRing( 0.252f, 0.066f, 0.060f, offsetY = -0.008f, aoShade = 0.94f),
                SculptedRing( 0.268f, 0.024f, 0.024f, offsetY = -0.010f, aoShade = 0.90f)
            ),
            sides = 44,
            radialOffsetFn = { ringIdx, theta ->
                val a = abs(atan2(sin(theta), cos(theta)))
                var disp = 0f
                when (ringIdx) {
                    2 -> {
                        disp += 0.012f * exp(-((a / 0.36f).pow(2f)))
                        disp += 0.006f * exp(-(((a - 1.08f) / 0.26f).pow(2f)))
                    }
                    3 -> {
                        disp += 0.009f * exp(-((a / 0.34f).pow(2f)))
                    }
                    4 -> {
                        disp -= 0.006f * exp(-((a / 0.30f).pow(2f)))
                    }
                    5 -> {
                        disp += 0.022f * exp(-((a / 0.15f).pow(2f)))
                        disp += 0.006f * exp(-(((a - 0.22f) / 0.10f).pow(2f)))
                        disp -= 0.006f * exp(-(((a - 0.68f) / 0.24f).pow(2f)))
                    }
                    6 -> {
                        disp += 0.018f * exp(-((a / 0.14f).pow(2f)))
                        disp += 0.011f * exp(-(((a - 0.60f) / 0.24f).pow(2f)))
                        disp += 0.011f * exp(-(((a - 1.50f) / 0.14f).pow(2f)))
                    }
                    7 -> {
                        disp += 0.014f * exp(-((a / 0.14f).pow(2f)))
                        disp -= 0.015f * exp(-(((a - 0.42f) / 0.19f).pow(2f)))
                        disp += 0.010f * exp(-(((a - 1.50f) / 0.14f).pow(2f)))
                    }
                    8 -> {
                        disp += 0.014f * exp(-((a / 0.62f).pow(2f)))
                    }
                }
                disp
            },
            aoFn = { ringIdx, theta ->
                val a = abs(atan2(sin(theta), cos(theta)))
                var ao = 1f
                when (ringIdx) {
                    2 -> if (a < 0.75f) ao *= 0.68f
                    4 -> if (a < 0.32f) ao *= 0.60f
                    5 -> if (a in 0.15f..0.30f) ao *= 0.68f
                    7 -> if (a in 0.24f..0.60f) ao *= 0.44f
                    6 -> if (a in 1.38f..1.62f) ao *= 0.72f
                }
                ao
            }
        )

        // Realistic deeply seated eyes recessed inside orbital hollows
        for (side in listOf(-1f, 1f)) {
            mb.setMaterial(0.58f, 0.52f, 0.46f, PbrMaterialBank.MAT_CLOTH)
            mb.addEllipsoid(0.076f, 0.158f, side * 0.027f, 0.0085f, 0.0052f, 0.0105f, stacks = 5, slices = 10)
            mb.setMaterial(0.14f, 0.10f, 0.08f, PbrMaterialBank.MAT_HORSEHAIR)
            mb.addEllipsoid(0.0825f, 0.158f, side * 0.027f, 0.0038f, 0.0038f, 0.0044f, stacks = 4, slices = 8)
            mb.setMaterial(0.24f, 0.18f, 0.14f, PbrMaterialBank.MAT_HORSEHAIR)
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(0.097f, 0.174f, side * 0.014f, 0.004f, 0.004f, aoShade = 0.85f),
                    SpineRing(0.092f, 0.176f, side * 0.029f, 0.005f, 0.004f, aoShade = 0.90f),
                    SpineRing(0.082f, 0.172f, side * 0.044f, 0.003f, 0.003f, aoShade = 0.85f)
                ),
                sides = 6
            )
        }

        // Weathered beard / jawline stubble contoured to mandible
        mb.setMaterial(0.25f, 0.19f, 0.15f, PbrMaterialBank.MAT_HORSEHAIR)
        if (kind <= 1) {
            // Full sculpted warrior beard & mustache following jaw
            for (side in listOf(-1f, 1f)) {
                mb.addLoftAlongSpine(
                    rings = listOf(
                        SpineRing(0.056f, 0.114f, side * 0.046f, 0.012f, 0.010f, aoShade = 0.84f),
                        SpineRing(0.072f, 0.078f, side * 0.036f, 0.016f, 0.014f, aoShade = 0.90f),
                        SpineRing(0.082f, 0.042f, side * 0.016f, 0.015f, 0.014f, aoShade = 0.82f)
                    ),
                    sides = 8
                )
            }
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(0.095f, 0.106f, -0.028f, 0.006f, 0.006f, aoShade = 0.85f),
                    SpineRing(0.100f, 0.111f,  0.000f, 0.007f, 0.007f, aoShade = 0.92f),
                    SpineRing(0.095f, 0.106f,  0.028f, 0.006f, 0.006f, aoShade = 0.85f)
                ),
                sides = 6
            )
        } else {
            // Rugged veteran chin stubble & jaw shadow
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(0.052f, 0.082f, -0.044f, 0.010f, 0.009f, aoShade = 0.78f),
                    SpineRing(0.082f, 0.068f,  0.000f, 0.014f, 0.016f, aoShade = 0.88f),
                    SpineRing(0.052f, 0.082f,  0.044f, 0.010f, 0.009f, aoShade = 0.78f)
                ),
                sides = 8
            )
        }

        // 2) Close-Fitting Realistic Medieval Helmets
        when (kind) {
            0 -> {
                // Quilted Arming Coif + Leather Chinstrap
                mb.setMaterial(0.76f, 0.70f, 0.60f, PbrMaterialBank.MAT_GAMBESON)
                mb.addSculptedLoft(
                    cx = -0.012f, cy = 0.14f, cz = 0f,
                    rings = listOf(
                        SculptedRing(-0.085f, 0.099f, 0.088f, aoShade = 0.84f),
                        SculptedRing( 0.025f, 0.107f, 0.094f, aoShade = 0.98f),
                        SculptedRing( 0.125f, 0.079f, 0.072f, aoShade = 1.00f),
                        SculptedRing( 0.168f, 0.022f, 0.022f, aoShade = 0.92f)
                    ),
                    sides = 18,
                    radialOffsetFn = { _, theta -> if (abs(atan2(sin(theta), cos(theta))) < 0.72f) -0.024f else 0f }
                )
                mb.setMaterial(0.28f, 0.17f, 0.10f, PbrMaterialBank.MAT_LEATHER)
                mb.addLoftAlongSpine(
                    rings = listOf(
                        SpineRing(0.032f, 0.132f, -0.076f, 0.006f, 0.008f),
                        SpineRing(0.068f, 0.058f,  0.000f, 0.006f, 0.010f),
                        SpineRing(0.032f, 0.132f,  0.076f, 0.006f, 0.008f)
                    ),
                    sides = 6
                )
            }
            1 -> {
                // Draped Chainmail Coif + Beveled Steel Kettle Helm with Crown Rib
                mb.setMaterial(0.70f, 0.72f, 0.76f, PbrMaterialBank.MAT_CHAINMAIL)
                mb.addSculptedLoft(
                    cx = -0.004f, cy = 0.02f, cz = 0f,
                    rings = listOf(
                        SculptedRing(-0.055f, 0.106f, 0.096f, aoShade = 0.82f),
                        SculptedRing( 0.075f, 0.089f, 0.082f, aoShade = 0.94f)
                    ),
                    sides = 18, uvTileU = 2.2f
                )
                mb.setMaterial(0.56f, 0.59f, 0.64f, PbrMaterialBank.MAT_STEEL)
                mb.addSculptedLoft(
                    cx = 0f, cy = 0.19f, cz = 0f,
                    rings = listOf(
                        SculptedRing(-0.036f, 0.178f, 0.170f, aoShade = 0.78f),
                        SculptedRing(-0.012f, 0.174f, 0.166f, aoShade = 0.94f),
                        SculptedRing( 0.004f, 0.114f, 0.100f, aoShade = 0.98f),
                        SculptedRing( 0.084f, 0.096f, 0.084f, aoShade = 1.00f),
                        SculptedRing( 0.140f, 0.022f, 0.022f, aoShade = 0.96f)
                    ),
                    sides = 20,
                    radialOffsetFn = { rIdx, theta ->
                        val a = abs(atan2(sin(theta), cos(theta)))
                        if (rIdx >= 2 && (a < 0.10f || abs(a - PI.toFloat()) < 0.10f)) 0.006f else 0f
                    }
                )
            }
            2 -> {
                // Knight Segmented Spangenhelm + Nasal Bar + Elliptical Cheek Plates + Mail Aventail
                mb.setMaterial(0.68f, 0.70f, 0.74f, PbrMaterialBank.MAT_CHAINMAIL)
                mb.addCurvedShell(
                    cx = -0.008f, cy = 0.042f, cz = 0f,
                    radius = 0.106f, arcRad = 4.25f, centerAngleRad = PI.toFloat(),
                    height = 0.150f, thickness = 0.020f, topScale = 0.88f, bottomScale = 1.16f, segments = 16,
                    rzRadius = 0.086f
                )
                mb.setMaterial(0.56f, 0.59f, 0.64f, PbrMaterialBank.MAT_STEEL)
                mb.addSculptedLoft(
                    cx = -0.004f, cy = 0.162f, cz = 0f,
                    rings = listOf(
                        SculptedRing(0.00f, 0.114f, 0.096f, aoShade = 0.90f),
                        SculptedRing(0.09f, 0.101f, 0.086f, aoShade = 0.98f),
                        SculptedRing(0.16f, 0.062f, 0.056f, aoShade = 1.00f),
                        SculptedRing(0.21f, 0.014f, 0.014f, aoShade = 0.96f)
                    ),
                    sides = 24,
                    radialOffsetFn = { _, theta ->
                        val c4 = abs(cos(theta * 2f))
                        if (c4 > 0.96f) 0.005f else 0f
                    }
                )
                mb.addSmoothLoft(
                    cx = -0.004f, cy = 0.172f, cz = 0f,
                    rings = listOf(
                        LoftRing(-0.012f, 0.118f, 0.101f),
                        LoftRing( 0.014f, 0.118f, 0.101f)
                    ),
                    sides = 24
                )
                mb.addCurvedShell(
                    cx = 0.002f, cy = 0.104f, cz = 0f,
                    radius = 0.102f, arcRad = 4.10f, centerAngleRad = PI.toFloat(),
                    height = 0.142f, thickness = 0.018f, topScale = 0.96f, bottomScale = 1.04f, segments = 16,
                    rzRadius = 0.084f
                )
                mb.addLoftAlongSpine(
                    rings = listOf(
                        SpineRing(0.112f, 0.178f, 0f, 0.009f, 0.012f),
                        SpineRing(0.117f, 0.150f, 0f, 0.009f, 0.011f),
                        SpineRing(0.120f, 0.122f, 0f, 0.008f, 0.010f)
                    ),
                    sides = 8
                )
            }
            else -> {
                // Hero / Warlord Tall Dark-Forged Spangenhelm + Brass Rim + Connected Nasal Guard + Multi-Lock Horsehair Plume
                mb.setMaterial(0.68f, 0.70f, 0.74f, PbrMaterialBank.MAT_CHAINMAIL)
                mb.addCurvedShell(
                    cx = -0.010f, cy = 0.042f, cz = 0f,
                    radius = 0.108f, arcRad = 4.10f, centerAngleRad = PI.toFloat(),
                    height = 0.158f, thickness = 0.020f, topScale = 0.88f, bottomScale = 1.18f, segments = 16,
                    rzRadius = 0.088f
                )
                mb.setMaterial(0.36f, 0.38f, 0.42f, PbrMaterialBank.MAT_STEEL)
                mb.addSculptedLoft(
                    cx = -0.004f, cy = 0.166f, cz = 0f,
                    rings = listOf(
                        SculptedRing(0.000f, 0.115f, 0.099f, aoShade = 0.90f),
                        SculptedRing(0.092f, 0.100f, 0.086f, aoShade = 0.98f),
                        SculptedRing(0.168f, 0.058f, 0.052f, aoShade = 1.00f),
                        SculptedRing(0.224f, 0.015f, 0.015f, aoShade = 0.96f)
                    ),
                    sides = 24,
                    radialOffsetFn = { _, theta ->
                        val rib = abs(cos(theta * 2f))
                        if (rib > 0.96f) 0.0055f else 0f
                    }
                )
                mb.addSmoothLoft(
                    cx = -0.004f, cy = 0.173f, cz = 0f,
                    rings = listOf(
                        LoftRing(-0.014f, 0.119f, 0.103f),
                        LoftRing( 0.014f, 0.119f, 0.103f)
                    ),
                    sides = 24
                )
                mb.setMaterial(0.84f, 0.68f, 0.28f, PbrMaterialBank.MAT_STEEL)
                mb.addSmoothLoft(
                    cx = -0.004f, cy = 0.159f, cz = 0f,
                    rings = listOf(
                        LoftRing(-0.005f, 0.120f, 0.104f),
                        LoftRing( 0.005f, 0.120f, 0.104f)
                    ),
                    sides = 24
                )
                // Oiled leather cheek flaps hugged to jawline ellipse + connected steel nasal bar
                mb.setMaterial(0.28f, 0.17f, 0.10f, PbrMaterialBank.MAT_LEATHER)
                mb.addCurvedShell(
                    cx = 0.002f, cy = 0.104f, cz = 0f,
                    radius = 0.104f, arcRad = 4.10f, centerAngleRad = PI.toFloat(),
                    height = 0.148f, thickness = 0.018f, topScale = 0.95f, bottomScale = 1.05f, segments = 16,
                    rzRadius = 0.085f
                )
                mb.setMaterial(0.36f, 0.38f, 0.42f, PbrMaterialBank.MAT_STEEL)
                mb.addLoftAlongSpine(
                    rings = listOf(
                        SpineRing(0.114f, 0.180f, 0f, 0.009f, 0.013f),
                        SpineRing(0.118f, 0.152f, 0f, 0.009f, 0.011f),
                        SpineRing(0.122f, 0.124f, 0f, 0.008f, 0.010f)
                    ),
                    sides = 8
                )
                // Brass Finial Socket
                mb.setMaterial(0.84f, 0.68f, 0.28f, PbrMaterialBank.MAT_STEEL)
                mb.addSmoothLoft(
                    cx = -0.004f, cy = 0.386f, cz = 0f,
                    rings = listOf(
                        LoftRing(0.000f, 0.019f, 0.019f),
                        LoftRing(0.038f, 0.013f, 0.013f)
                    ),
                    sides = 12
                )
                // Multi-lock Flowing Horsehair Plume along curved spines
                mb.setMaterial(0.68f, 0.76f, 0.72f, PbrMaterialBank.MAT_HORSEHAIR)
                val plumeOffsets = listOf(0f to 1.0f, -0.018f to 0.78f, 0.018f to 0.78f)
                for ((zOff, scaleW) in plumeOffsets) {
                    mb.addLoftAlongSpine(
                        rings = listOf(
                            SpineRing(-0.004f, 0.415f, zOff * 0.4f, 0.014f * scaleW, 0.014f * scaleW, aoShade = 0.80f),
                            SpineRing(-0.018f, 0.505f, zOff * 0.8f, 0.030f * scaleW, 0.024f * scaleW, aoShade = 0.96f),
                            SpineRing(-0.088f, 0.555f, zOff * 1.1f, 0.034f * scaleW, 0.026f * scaleW, aoShade = 1.00f),
                            SpineRing(-0.175f, 0.460f, zOff * 1.2f, 0.024f * scaleW, 0.020f * scaleW, aoShade = 0.92f),
                            SpineRing(-0.228f, 0.338f, zOff * 1.1f, 0.012f * scaleW, 0.011f * scaleW, aoShade = 0.84f)
                        ),
                        sides = 12
                    )
                }
            }
        }
        return mb.buildVertexArray()
    }

    private fun buildUpperArm(armored: Boolean): FloatArray {
        val mb = SculptMeshBuilder()
        if (armored) {
            // Rounded shoulder socket cap so raised arms never expose flat rim seams
            mb.setMaterial(0.86f, 0.80f, 0.76f, PbrMaterialBank.MAT_LAMELLAR)
            mb.addEllipsoid(0f, 0.005f, 0f, 0.068f, 0.056f, 0.068f, stacks = 6, slices = 14)
            // 4-Tier Contoured Lamellar Pauldrons (compact inner clearance so chest never clips)
            val lameSpecs = listOf(
                Triple(0.036f, -0.014f, 0.072f),
                Triple(-0.004f, -0.054f, 0.077f),
                Triple(-0.044f, -0.094f, 0.082f),
                Triple(-0.084f, -0.136f, 0.087f)
            )
            for ((topY, botY, botR) in lameSpecs) {
                mb.addSculptedLoft(
                    cx = 0f, cy = 0f, cz = 0f,
                    rings = listOf(
                        SculptedRing(topY, botR * 0.84f, botR * 0.82f, aoShade = 0.80f),
                        SculptedRing(botY, botR * 0.96f, botR, aoShade = 1.00f)
                    ),
                    sides = 20, uvTileU = 1.8f, uvTileV = 0.5f
                )
            }
            mb.setMaterial(0.28f, 0.17f, 0.10f, PbrMaterialBank.MAT_LEATHER)
            mb.addSmoothLoft(
                cx = 0f, cy = 0f, cz = 0f,
                rings = listOf(
                    LoftRing(-0.128f, 0.085f, 0.088f),
                    LoftRing(-0.144f, 0.087f, 0.090f)
                ),
                sides = 20
            )
            mb.setMaterial(0.88f, 0.72f, 0.29f, PbrMaterialBank.MAT_STEEL)
            mb.addMedallion(0f, -0.004f, 0.070f, 0f, 0.30f, 0.95f, radius = 0.018f, depth = 0.009f, sides = 10)
            mb.addMedallion(0f, -0.004f, -0.070f, 0f, 0.30f, -0.95f, radius = 0.018f, depth = 0.009f, sides = 10)

            // Creased Wool Tunic Upper Sleeve + seamless elbow joint sphere
            mb.setMaterial(0.92f, 0.91f, 0.88f, PbrMaterialBank.MAT_CLOTH)
            mb.addSculptedLoft(
                cx = 0f, cy = 0f, cz = 0f,
                rings = listOf(
                    SculptedRing(-0.10f, 0.066f, 0.066f, aoShade = 0.82f),
                    SculptedRing(-0.18f, 0.061f, 0.061f, aoShade = 0.96f),
                    SculptedRing(-0.24f, 0.058f, 0.058f, aoShade = 0.90f),
                    SculptedRing(-0.30f, 0.061f, 0.061f, aoShade = 0.96f)
                ),
                sides = 18, uvTileU = 1.6f,
                radialOffsetFn = { i, theta -> if (i in 1..2) 0.004f * cos(theta * 5f) else 0f }
            )
            mb.addEllipsoid(0f, -0.292f, 0f, 0.058f, 0.050f, 0.058f, stacks = 5, slices = 12)
        } else {
            mb.setMaterial(0.88f, 0.84f, 0.78f, PbrMaterialBank.MAT_GAMBESON)
            mb.addEllipsoid(0f, 0.004f, 0f, 0.064f, 0.052f, 0.064f, stacks = 5, slices = 12)
            mb.addSmoothLoft(
                cx = 0f, cy = 0f, cz = 0f,
                rings = listOf(
                    LoftRing( 0.025f, 0.067f, 0.067f),
                    LoftRing(-0.105f, 0.061f, 0.061f)
                ),
                sides = 16
            )
            mb.setMaterial(0.90f, 0.88f, 0.84f, PbrMaterialBank.MAT_CLOTH)
            mb.addSculptedLoft(
                cx = 0f, cy = 0f, cz = 0f,
                rings = listOf(
                    SculptedRing(-0.09f, 0.060f, 0.060f, aoShade = 0.88f),
                    SculptedRing(-0.20f, 0.056f, 0.056f, aoShade = 0.96f),
                    SculptedRing(-0.30f, 0.053f, 0.053f, aoShade = 0.92f)
                ),
                sides = 16,
                radialOffsetFn = { i, theta -> if (i == 1) 0.003f * cos(theta * 4f) else 0f }
            )
            mb.addEllipsoid(0f, -0.292f, 0f, 0.052f, 0.044f, 0.052f, stacks = 5, slices = 12)
        }
        return mb.buildVertexArray()
    }

    private fun buildForearm(armored: Boolean): FloatArray {
        val mb = SculptMeshBuilder()
        // Creased Cloth Forearm Sleeve + rounded elbow overlap cap
        mb.setMaterial(0.92f, 0.91f, 0.88f, PbrMaterialBank.MAT_CLOTH)
        mb.addEllipsoid(0f, 0.012f, 0f, 0.057f, 0.046f, 0.057f, stacks = 5, slices = 12)
        mb.addSculptedLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                SculptedRing( 0.025f, 0.059f, 0.059f, aoShade = 0.92f),
                SculptedRing(-0.055f, 0.056f, 0.056f, aoShade = 0.98f),
                SculptedRing(-0.130f, 0.051f, 0.051f, aoShade = 0.92f),
                SculptedRing(-0.215f, 0.044f, 0.044f, aoShade = 0.86f)
            ),
            sides = 18,
            radialOffsetFn = { i, theta -> if (i in 1..2) 0.0035f * cos(theta * 5f) else 0f }
        )

        // Oiled Leather Vambrace / Wrist Bracer + Straps
        mb.setMaterial(0.30f, 0.19f, 0.11f, PbrMaterialBank.MAT_LEATHER)
        val bracerTop = if (armored) -0.085f else -0.145f
        val bracerTopR = if (armored) 0.055f else 0.047f
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(bracerTop, bracerTopR, bracerTopR),
                LoftRing(-0.246f, 0.036f, 0.036f)
            ),
            sides = 16
        )
        // Raised leather strap bands around bracer
        mb.setMaterial(0.22f, 0.13f, 0.08f, PbrMaterialBank.MAT_LEATHER)
        for (sy in if (armored) listOf(-0.11f, -0.16f, -0.21f) else listOf(-0.17f, -0.22f)) {
            val sr = if (sy > -0.15f) 0.054f else 0.045f
            mb.addSmoothLoft(
                cx = 0f, cy = sy, cz = 0f,
                rings = listOf(LoftRing(-0.007f, sr, sr), LoftRing(0.007f, sr, sr)),
                sides = 14
            )
        }
        if (armored) {
            mb.setMaterial(0.84f, 0.68f, 0.28f, PbrMaterialBank.MAT_STEEL)
            mb.addSmoothLoft(
                cx = 0f, cy = 0f, cz = 0f,
                rings = listOf(
                    LoftRing(-0.232f, 0.040f, 0.040f),
                    LoftRing(-0.246f, 0.039f, 0.039f)
                ),
                sides = 16
            )
        }

        // Sculpted 5-Digit Human Hand anchored around weapon/shield grip (0, -0.28, 0)
        mb.setMaterial(0.80f, 0.65f, 0.54f, PbrMaterialBank.MAT_SKIN)
        // Wrist -> Metacarpal Palm -> Knuckles
        mb.addSculptedLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                SculptedRing(-0.244f, 0.025f, 0.017f, aoShade = 0.84f),
                SculptedRing(-0.268f, 0.030f, 0.019f, aoShade = 0.96f),
                SculptedRing(-0.292f, 0.028f, 0.017f, aoShade = 0.92f)
            ),
            sides = 14
        )
        // 4 Distinct Curled Fingers (Index, Middle, Ring, Pinky)
        val fingerSpecs = listOf(
            Triple( 0.017f, 1.00f, 0.036f),
            Triple( 0.006f, 1.06f, 0.039f),
            Triple(-0.005f, 0.98f, 0.036f),
            Triple(-0.015f, 0.84f, 0.030f)
        )
        for ((xOff, thickScale, len) in fingerSpecs) {
            val rF = 0.0062f * thickScale
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(xOff, -0.288f,  0.004f, rF, rF, aoShade = 0.82f),
                    SpineRing(xOff, -0.288f - len * 0.45f, -0.002f, rF * 0.94f, rF * 0.94f, aoShade = 0.96f),
                    SpineRing(xOff, -0.288f - len * 0.85f, -0.013f, rF * 0.84f, rF * 0.84f, aoShade = 0.88f),
                    SpineRing(xOff, -0.288f - len * 0.96f, -0.021f, rF * 0.65f, rF * 0.65f, aoShade = 0.78f)
                ),
                sides = 8
            )
        }
        // Opposed Articulated Thumb curving inward around grip
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(0.022f, -0.262f,  0.006f, 0.0085f, 0.0085f, aoShade = 0.88f),
                SpineRing(0.030f, -0.278f, -0.005f, 0.0075f, 0.0075f, aoShade = 0.98f),
                SpineRing(0.024f, -0.292f, -0.016f, 0.0062f, 0.0062f, aoShade = 0.88f)
            ),
            sides = 8
        )
        return mb.buildVertexArray()
    }

    private fun buildThigh(armored: Boolean): FloatArray {
        val mb = SculptMeshBuilder()
        // Sculpted Baggy Riding Breeches / Trousers with vertical cloth folds & rounded hip/knee caps
        mb.setMaterial(0.32f, 0.38f, 0.34f, PbrMaterialBank.MAT_CLOTH)
        mb.addEllipsoid(0f, 0.015f, 0f, 0.086f, 0.068f, 0.086f, stacks = 5, slices = 12)
        mb.addSculptedLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                SculptedRing( 0.03f, 0.090f, 0.090f, aoShade = 0.84f),
                SculptedRing(-0.12f, 0.088f, 0.088f, aoShade = 0.98f),
                SculptedRing(-0.28f, 0.076f, 0.076f, aoShade = 0.96f),
                SculptedRing(-0.44f, 0.062f, 0.062f, aoShade = 0.86f)
            ),
            sides = 18, uvTileU = 1.6f,
            radialOffsetFn = { i, theta -> if (i in 1..2) 0.0045f * cos(theta * 5f) else 0f }
        )
        mb.addEllipsoid(0f, -0.435f, 0f, 0.060f, 0.048f, 0.060f, stacks = 5, slices = 12)
        if (armored) {
            mb.setMaterial(0.28f, 0.18f, 0.11f, PbrMaterialBank.MAT_LEATHER)
            mb.addEllipsoid(0.018f, -0.445f, 0f, 0.060f, 0.052f, 0.060f, stacks = 5, slices = 10)
            mb.setMaterial(0.84f, 0.68f, 0.28f, PbrMaterialBank.MAT_STEEL)
            mb.addMedallion(0.070f, -0.445f, 0f, 1f, 0f, 0f, radius = 0.015f, depth = 0.007f, sides = 8)
        }
        return mb.buildVertexArray()
    }

    private fun buildShin(armored: Boolean): FloatArray {
        val mb = SculptMeshBuilder()
        // Oiled Chestnut Leather Riding Boot Shaft with Anatomical Calf & V-Split Flared Cuff
        mb.setMaterial(0.46f, 0.28f, 0.16f, PbrMaterialBank.MAT_LEATHER)
        mb.addEllipsoid(0f, 0.018f, 0f, 0.060f, 0.044f, 0.060f, stacks = 5, slices = 10)
        mb.addSculptedLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                SculptedRing( 0.03f, 0.065f, 0.065f, aoShade = 0.90f),
                SculptedRing(-0.02f, 0.063f, 0.063f, aoShade = 0.94f),
                SculptedRing(-0.10f, 0.068f, 0.066f, offsetY = -0.004f, aoShade = 1.00f),
                SculptedRing(-0.24f, 0.055f, 0.053f, aoShade = 0.98f),
                SculptedRing(-0.37f, 0.047f, 0.045f, aoShade = 0.92f),
                SculptedRing(-0.44f, 0.046f, 0.045f, aoShade = 0.88f)
            ),
            sides = 16, uvTileU = 1.6f, uvTileV = 1.4f,
            radialOffsetFn = { i, theta ->
                val a = abs(atan2(sin(theta), cos(theta)))
                // V-split notch at top boot cuff + slight ankle leather creases
                if (i == 0 && a < 0.28f) -0.007f else if (i == 4) 0.003f * cos(theta * 4f) else 0f
            }
        )

        // Crisscrossed Dark Laced Leather Boot Straps along front shin
        mb.setMaterial(0.28f, 0.16f, 0.09f, PbrMaterialBank.MAT_LEATHER)
        for (wy in listOf(-0.11f, -0.21f, -0.31f)) {
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(-0.048f, wy - 0.032f, -0.045f, 0.007f, 0.007f, aoShade = 0.84f),
                    SpineRing( 0.056f, wy + 0.002f,  0.000f, 0.007f, 0.008f, aoShade = 0.98f),
                    SpineRing(-0.048f, wy + 0.032f,  0.045f, 0.007f, 0.007f, aoShade = 0.84f)
                ),
                sides = 8
            )
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(-0.048f, wy + 0.032f, -0.045f, 0.007f, 0.007f, aoShade = 0.84f),
                    SpineRing( 0.056f, wy - 0.002f,  0.000f, 0.007f, 0.008f, aoShade = 0.98f),
                    SpineRing(-0.048f, wy - 0.032f,  0.045f, 0.007f, 0.007f, aoShade = 0.84f)
                ),
                sides = 8
            )
        }
        if (armored) {
            mb.setMaterial(0.84f, 0.68f, 0.28f, PbrMaterialBank.MAT_STEEL)
            mb.addMedallion(0.062f, -0.105f, 0f, 1f, 0f, 0f, radius = 0.011f, depth = 0.005f, sides = 8)
        }

        // Sculpted Stitched Leather Foot Vamp + Grounded Heel & Welt Sole
        mb.setMaterial(0.42f, 0.25f, 0.14f, PbrMaterialBank.MAT_LEATHER)
        mb.addSculptedLoft(
            cx = 0f, cy = -0.456f, cz = 0f,
            rings = listOf(
                SculptedRing(-0.048f, 0.044f, 0.042f, offsetY = 0.000f, aoShade = 0.86f),
                SculptedRing( 0.035f, 0.043f, 0.045f, offsetY = -0.006f, aoShade = 0.96f),
                SculptedRing( 0.115f, 0.036f, 0.044f, offsetY = -0.010f, aoShade = 1.00f),
                SculptedRing( 0.185f, 0.022f, 0.032f, offsetY = -0.014f, aoShade = 0.94f),
                SculptedRing( 0.212f, 0.010f, 0.018f, offsetY = -0.015f, aoShade = 0.88f)
            ),
            sides = 14, axisAlongX = true
        )
        // Dark leather sole & riding heel
        mb.setMaterial(0.20f, 0.12f, 0.08f, PbrMaterialBank.MAT_LEATHER)
        mb.addSculptedLoft(
            cx = 0f, cy = -0.494f, cz = 0f,
            rings = listOf(
                SculptedRing(-0.048f, 0.012f, 0.043f, aoShade = 0.72f),
                SculptedRing( 0.012f, 0.012f, 0.044f, aoShade = 0.74f),
                SculptedRing( 0.055f, 0.007f, 0.042f, offsetY = 0.004f, aoShade = 0.76f),
                SculptedRing( 0.165f, 0.007f, 0.037f, offsetY = 0.002f, aoShade = 0.78f),
                SculptedRing( 0.210f, 0.006f, 0.020f, offsetY = 0.004f, aoShade = 0.76f)
            ),
            sides = 12, axisAlongX = true
        )
        return mb.buildVertexArray()
    }

    // =========================================================================
    // WEAPONS & SHIELDS (+X forward) — realistic tempered steel proportions
    // =========================================================================
    private fun buildSword(twoHanded: Boolean): FloatArray {
        val mb = SculptMeshBuilder()
        val gripLen = if (twoHanded) 0.30f else 0.16f
        val bladeLen = if (twoHanded) 1.24f else 0.88f
        val crossW = if (twoHanded) 0.175f else 0.125f

        // Corded dark leather grip with slight palm swell & brass spacer rings
        mb.setMaterial(0.24f, 0.14f, 0.08f, PbrMaterialBank.MAT_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-gripLen * 0.5f, 0.017f, 0.013f),
                LoftRing(-gripLen * 0.18f, 0.020f, 0.016f),
                LoftRing(0f, 0.021f, 0.017f),
                LoftRing(gripLen * 0.18f, 0.020f, 0.016f),
                LoftRing(gripLen * 0.5f, 0.018f, 0.014f)
            ),
            sides = 12
        )
        // Burnished brass wheel pommel + peen cap + grip riser collar
        mb.setMaterial(0.86f, 0.68f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addEllipsoid(0f, -gripLen * 0.5f - 0.025f, 0f, 0.034f, 0.030f, 0.022f, stacks = 6, slices = 12)
        mb.addEllipsoid(0f, -gripLen * 0.5f - 0.056f, 0f, 0.012f, 0.009f, 0.012f, stacks = 4, slices = 8)
        // Raised chiseled steel pommel bosses on both flat faces
        mb.setMaterial(0.82f, 0.86f, 0.91f, PbrMaterialBank.MAT_STEEL)
        mb.addEllipsoid(0f, -gripLen * 0.5f - 0.025f,  0.021f, 0.014f, 0.014f, 0.007f, stacks = 4, slices = 8)
        mb.addEllipsoid(0f, -gripLen * 0.5f - 0.025f, -0.021f, 0.014f, 0.014f, 0.007f, stacks = 4, slices = 8)
        // Grip brass spacer rings framing palm swell
        mb.setMaterial(0.86f, 0.68f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.012f, 0.0225f, 0.0185f),
                LoftRing( 0.012f, 0.0225f, 0.0185f)
            ),
            sides = 12
        )
        for (ry in floatArrayOf(-gripLen * 0.34f, gripLen * 0.34f)) {
            mb.addSmoothLoft(
                cx = 0f, cy = ry, cz = 0f,
                rings = listOf(
                    LoftRing(-0.006f, 0.0205f, 0.0168f),
                    LoftRing( 0.006f, 0.0205f, 0.0168f)
                ),
                sides = 12
            )
        }
        // Sculpted forged crossguard with flared quillon finials & central rain-guard collar
        mb.setMaterial(0.56f, 0.59f, 0.64f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addSmoothLoft(
            cx = 0f, cy = gripLen * 0.5f + 0.012f, cz = 0f,
            rings = listOf(
                LoftRing(-crossW, 0.013f, 0.013f, offsetY = 0.022f),
                LoftRing(-crossW * 0.5f, 0.014f, 0.015f, offsetY = 0.005f),
                LoftRing(0f, 0.020f, 0.024f, offsetY = -0.004f),
                LoftRing(crossW * 0.5f, 0.014f, 0.015f, offsetY = 0.005f),
                LoftRing(crossW, 0.013f, 0.013f, offsetY = 0.022f)
            ),
            sides = 12, axisAlongX = true
        )
        mb.setMaterial(0.84f, 0.66f, 0.28f, PbrMaterialBank.MAT_GOLD)
        mb.addEllipsoid(-crossW, gripLen * 0.5f + 0.034f, 0f, 0.016f, 0.016f, 0.016f, stacks = 4, slices = 8)
        mb.addEllipsoid( crossW, gripLen * 0.5f + 0.034f, 0f, 0.016f, 0.016f, 0.016f, stacks = 4, slices = 8)
        // Tapered diamond-section forged steel blade with dark central fuller groove & gold ricasso inlay
        mb.setMaterial(0.84f, 0.87f, 0.91f, PbrMaterialBank.MAT_STEEL)
        mb.addDiamondBlade(
            cx = 0f, baseY = gripLen * 0.5f + 0.015f, cz = 0f,
            baseWidth = if (twoHanded) 0.058f else 0.046f,
            tipWidth = 0.016f,
            thickness = 0.015f,
            length = bladeLen,
            tipPointLength = 0.17f
        )
        mb.setMaterial(0.46f, 0.49f, 0.55f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addSlantedPlate(
            cx = 0f, cy = gripLen * 0.5f + 0.015f + bladeLen * 0.34f, cz = 0f,
            hx = 0.0065f, hy = bladeLen * 0.30f, hz = 0.0085f
        )
        mb.setMaterial(0.88f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addSlantedPlate(
            cx = 0f, cy = gripLen * 0.5f + 0.042f, cz = 0f,
            hx = if (twoHanded) 0.022f else 0.018f, hy = 0.018f, hz = 0.0092f
        )
        if (twoHanded) {
            // Subtle side-parrying lugs on greatsword ricasso
            mb.setMaterial(0.52f, 0.55f, 0.60f, PbrMaterialBank.MAT_DARK_IRON)
            mb.addSmoothLoft(
                cx = 0f, cy = gripLen * 0.5f + 0.18f, cz = 0f,
                rings = listOf(
                    LoftRing(-0.075f, 0.008f, 0.008f, offsetY = 0.02f),
                    LoftRing(0f, 0.016f, 0.019f),
                    LoftRing(0.075f, 0.008f, 0.008f, offsetY = 0.02f)
                ),
                sides = 8, axisAlongX = true
            )
        }
        return mb.buildVertexArray()
    }

    private fun buildScimitar(): FloatArray {
        val mb = SculptMeshBuilder()
        // Curved eastern/desert sabre grip with brass bolster & hooked pommel
        mb.setMaterial(0.24f, 0.14f, 0.08f, PbrMaterialBank.MAT_LEATHER)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(-0.025f, -0.095f, 0f, 0.016f, 0.013f),
                SpineRing(-0.005f, -0.020f, 0f, 0.018f, 0.015f),
                SpineRing( 0.000f,  0.075f, 0f, 0.017f, 0.014f)
            ),
            sides = 10
        )
        mb.setMaterial(0.88f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addEllipsoid(-0.036f, -0.105f, 0f, 0.022f, 0.020f, 0.016f, stacks = 5, slices = 10)
        // Brass grip spacer collars
        mb.addSmoothLoft(
            cx = -0.012f, cy = -0.048f, cz = 0f,
            rings = listOf(LoftRing(-0.006f, 0.0195f, 0.0165f), LoftRing(0.006f, 0.0195f, 0.0165f)),
            sides = 10
        )
        mb.addSmoothLoft(
            cx = -0.002f, cy = 0.028f, cz = 0f,
            rings = listOf(LoftRing(-0.006f, 0.0195f, 0.0165f), LoftRing(0.006f, 0.0195f, 0.0165f)),
            sides = 10
        )
        // Sweeping brass S-guard + curved knuckle-bow protecting sword hand
        mb.addSmoothLoft(
            cx = 0f, cy = 0.082f, cz = 0f,
            rings = listOf(
                LoftRing(-0.088f, 0.010f, 0.010f, offsetY = -0.014f),
                LoftRing(0f, 0.017f, 0.020f),
                LoftRing( 0.088f, 0.010f, 0.010f, offsetY = 0.020f)
            ),
            sides = 10, axisAlongX = true
        )
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(-0.082f,  0.072f, 0f, 0.007f, 0.007f),
                SpineRing(-0.095f,  0.008f, 0f, 0.007f, 0.007f),
                SpineRing(-0.078f, -0.062f, 0f, 0.006f, 0.006f),
                SpineRing(-0.036f, -0.102f, 0f, 0.006f, 0.006f)
            ),
            sides = 8
        )
        // Sweeping curved single-edged Damascus steel blade
        mb.setMaterial(0.82f, 0.85f, 0.90f, PbrMaterialBank.MAT_STEEL)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(0.002f, 0.09f, 0f, 0.024f, 0.006f, aoShade = 0.92f),
                SpineRing(0.028f, 0.32f, 0f, 0.030f, 0.006f, aoShade = 0.98f),
                SpineRing(0.082f, 0.56f, 0f, 0.034f, 0.005f, aoShade = 1.00f),
                SpineRing(0.168f, 0.76f, 0f, 0.026f, 0.004f, aoShade = 1.00f),
                SpineRing(0.268f, 0.90f, 0f, 0.006f, 0.002f, aoShade = 1.00f)
            ),
            sides = 8
        )
        // Gilded Damascus spine fuller inlay near base of sabre
        mb.setMaterial(0.88f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(-0.014f, 0.095f, 0f, 0.006f, 0.0072f),
                SpineRing( 0.004f, 0.28f,  0f, 0.005f, 0.0070f),
                SpineRing( 0.042f, 0.44f,  0f, 0.003f, 0.0064f)
            ),
            sides = 6
        )
        return mb.buildVertexArray()
    }

    private fun buildDaneAxe(): FloatArray {
        val mb = SculptMeshBuilder()
        // Tapered ash haft
        mb.setMaterial(0.36f, 0.22f, 0.12f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.22f, 0.020f, 0.017f),
                LoftRing( 0.64f, 0.021f, 0.018f),
                LoftRing( 1.20f, 0.023f, 0.020f)
            ),
            sides = 12
        )
        // Dark leather wrap + brass grip ferrules + iron butt cap
        mb.setMaterial(0.22f, 0.13f, 0.08f, PbrMaterialBank.MAT_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.10f, 0.023f, 0.020f),
                LoftRing( 0.18f, 0.023f, 0.020f)
            ),
            sides = 12
        )
        mb.setMaterial(0.84f, 0.66f, 0.28f, PbrMaterialBank.MAT_GOLD)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(-0.115f, 0.025f, 0.022f), LoftRing(-0.095f, 0.025f, 0.022f)),
            sides = 12
        )
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(0.175f, 0.025f, 0.022f), LoftRing(0.195f, 0.025f, 0.022f)),
            sides = 12
        )
        // Dark iron butt-cap spike + socket collar + langet side-straps with brass rivets
        mb.setMaterial(0.46f, 0.49f, 0.54f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.295f, 0.004f, 0.004f),
                LoftRing(-0.205f, 0.022f, 0.019f)
            ),
            sides = 10
        )
        mb.addSmoothLoft(
            cx = 0f, cy = 1.06f, cz = 0f,
            rings = listOf(
                LoftRing(-0.09f, 0.029f, 0.027f),
                LoftRing( 0.07f, 0.033f, 0.031f)
            ),
            sides = 12
        )
        // Vertical iron langet reinforcement straps riveted along both sides of the ash haft
        for (sz in floatArrayOf(-0.022f, 0.022f)) {
            mb.addBox(0f, 0.85f, sz, 0.008f, 0.16f, 0.004f)
        }
        mb.setMaterial(0.86f, 0.68f, 0.30f, PbrMaterialBank.MAT_GOLD)
        for (sz in floatArrayOf(-0.026f, 0.026f)) {
            for (ry in floatArrayOf(0.73f, 0.85f, 0.96f)) {
                mb.addEllipsoid(0f, ry, sz, 0.006f, 0.006f, 0.005f, stacks = 3, slices = 6)
            }
        }
        // Forged steel bearded axe blade + armor-piercing rear spike poll
        mb.setMaterial(0.80f, 0.84f, 0.89f, PbrMaterialBank.MAT_STEEL)
        mb.addCurvedShell(
            cx = 0.03f, cy = 1.04f, cz = 0f,
            radius = 0.195f, arcRad = 1.45f, centerAngleRad = 0f,
            height = 0.24f, thickness = 0.017f, topScale = 1.08f, bottomScale = 1.18f, segments = 12
        )
        mb.addSlantedPlate(cx = -0.068f, cy = 1.07f, cz = 0f, hx = 0.045f, hy = 0.020f, hz = 0.010f, pitchZRad = -0.18f)
        return mb.buildVertexArray()
    }

    private fun buildSpear(isLance: Boolean): FloatArray {
        val mb = SculptMeshBuilder()
        val shaftTop = if (isLance) 2.45f else 1.82f
        val shaftBot = if (isLance) -0.90f else -0.55f
        mb.setMaterial(0.38f, 0.24f, 0.13f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(shaftBot, 0.020f, 0.020f),
                LoftRing(0.0f, 0.022f, 0.022f),
                LoftRing(shaftTop, 0.017f, 0.017f)
            ),
            sides = 12
        )
        mb.setMaterial(0.22f, 0.13f, 0.08f, PbrMaterialBank.MAT_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.14f, 0.025f, 0.025f),
                LoftRing( 0.14f, 0.025f, 0.025f)
            ),
            sides = 12
        )
        // Iron butt-spike (sauroter) at lower shaft
        mb.setMaterial(0.46f, 0.49f, 0.54f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(shaftBot - 0.10f, 0.004f, 0.004f),
                LoftRing(shaftBot + 0.02f, 0.022f, 0.022f)
            ),
            sides = 10
        )
        // Forged iron socket + brass retainer band under spearhead
        mb.addSmoothLoft(
            cx = 0f, cy = shaftTop - 0.09f, cz = 0f,
            rings = listOf(
                LoftRing(0f, 0.021f, 0.021f),
                LoftRing(0.11f, 0.025f, 0.025f)
            ),
            sides = 12
        )
        mb.setMaterial(0.84f, 0.66f, 0.28f, PbrMaterialBank.MAT_GOLD)
        // Brass grip ferrules framing the leather wrap
        for (ry in floatArrayOf(-0.145f, 0.145f)) {
            mb.addSmoothLoft(
                cx = 0f, cy = ry, cz = 0f,
                rings = listOf(LoftRing(-0.009f, 0.027f, 0.027f), LoftRing(0.009f, 0.027f, 0.027f)),
                sides = 12
            )
        }
        mb.addSmoothLoft(
            cx = 0f, cy = shaftTop - 0.10f, cz = 0f,
            rings = listOf(LoftRing(-0.01f, 0.024f, 0.024f), LoftRing(0.01f, 0.024f, 0.024f)),
            sides = 12
        )
        mb.setMaterial(0.82f, 0.86f, 0.90f, PbrMaterialBank.MAT_STEEL)
        if (!isLance) {
            // Forged boar-spear side-lugs under blade socket to prevent over-penetration
            mb.addSmoothLoft(
                cx = 0f, cy = shaftTop - 0.012f, cz = 0f,
                rings = listOf(
                    LoftRing(-0.068f, 0.007f, 0.007f, offsetY = 0.012f),
                    LoftRing(0f, 0.018f, 0.022f),
                    LoftRing( 0.068f, 0.007f, 0.007f, offsetY = 0.012f)
                ),
                sides = 8, axisAlongX = true
            )
        }
        if (isLance) {
            // Vamplate steel hand guard cone
            mb.addSmoothLoft(
                cx = 0f, cy = 0.15f, cz = 0f,
                rings = listOf(
                    LoftRing(-0.035f, 0.102f, 0.102f),
                    LoftRing( 0.068f, 0.030f, 0.030f)
                ),
                sides = 18
            )
            mb.setMaterial(0.84f, 0.66f, 0.28f, PbrMaterialBank.MAT_GOLD)
            mb.addSmoothLoft(
                cx = 0f, cy = 0.115f, cz = 0f,
                rings = listOf(LoftRing(-0.008f, 0.105f, 0.105f), LoftRing(0.008f, 0.105f, 0.105f)),
                sides = 18
            )
            mb.setMaterial(0.82f, 0.86f, 0.90f, PbrMaterialBank.MAT_STEEL)
        }
        mb.addDiamondBlade(
            cx = 0f, baseY = shaftTop, cz = 0f,
            baseWidth = if (isLance) 0.065f else 0.054f,
            tipWidth = 0.016f,
            thickness = 0.018f,
            length = if (isLance) 0.38f else 0.29f,
            tipPointLength = 0.21f
        )
        if (isLance) {
            // Heraldic swallowtail lance pennant (MAT_CLOTH receives faction tint dynamically while steel/gold/wood stay pure)
            mb.setMaterial(0.95f, 0.93f, 0.88f, PbrMaterialBank.MAT_CLOTH)
            mb.addSlantedPlate(
                cx = 0.145f, cy = shaftTop - 0.16f, cz = 0.008f,
                hx = 0.135f, hy = 0.092f, hz = 0.006f,
                rollXRad = 0.08f, yawYRad = 0.06f
            )
            // Upper & lower fluttering swallowtail streamers
            mb.addSlantedPlate(
                cx = 0.33f, cy = shaftTop - 0.105f, cz = 0.018f,
                hx = 0.095f, hy = 0.036f, hz = 0.005f,
                pitchZRad = 0.14f, yawYRad = -0.10f
            )
            mb.addSlantedPlate(
                cx = 0.33f, cy = shaftTop - 0.215f, cz = -0.012f,
                hx = 0.095f, hy = 0.036f, hz = 0.005f,
                pitchZRad = -0.14f, yawYRad = 0.10f
            )
            // Brass pennant crossbar collar
            mb.setMaterial(0.86f, 0.68f, 0.30f, PbrMaterialBank.MAT_GOLD)
            mb.addSmoothLoft(
                cx = 0f, cy = shaftTop - 0.16f, cz = 0f,
                rings = listOf(LoftRing(-0.098f, 0.025f, 0.025f), LoftRing(0.098f, 0.025f, 0.025f)),
                sides = 10
            )
        }
        return mb.buildVertexArray()
    }

    private fun buildCrossbow(): FloatArray {
        val mb = SculptMeshBuilder()
        // Sculpted walnut tiller stock extending forward along +Y (pitched forward by renderer)
        mb.setMaterial(0.36f, 0.22f, 0.12f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(0f, -0.28f, -0.04f, 0.024f, 0.036f, aoShade = 0.86f),
                SpineRing(0f, -0.04f, -0.01f, 0.028f, 0.042f, aoShade = 0.96f),
                SpineRing(0f,  0.22f,  0.00f, 0.030f, 0.036f, aoShade = 1.00f),
                SpineRing(0f,  0.56f,  0.00f, 0.028f, 0.030f, aoShade = 1.00f)
            ),
            sides = 10
        )
        // Brass buttplate, trigger tickler, bolt groove inlay & horn nut latch
        mb.setMaterial(0.86f, 0.68f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addBox(0f, 0.26f, 0.033f, 0.014f, 0.26f, 0.006f)
        mb.addSlantedPlate(0f, 0.02f, -0.058f, 0.006f, 0.095f, 0.007f, rollXRad = 0.16f)
        mb.addEllipsoid(0f, -0.29f, -0.042f, 0.026f, 0.014f, 0.038f, stacks = 4, slices = 8)
        mb.addEllipsoid(0f, 0.18f, 0.030f, 0.018f, 0.016f, 0.016f, stacks = 4, slices = 8)
        // Curved forged steel prod (crossbow arc across X at forward end) + brass tip caps
        mb.setMaterial(0.76f, 0.80f, 0.86f, PbrMaterialBank.MAT_STEEL)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(-0.44f, 0.42f, 0.01f, 0.010f, 0.018f, aoShade = 0.92f),
                SpineRing(-0.24f, 0.54f, 0.01f, 0.014f, 0.024f, aoShade = 0.98f),
                SpineRing( 0.00f, 0.58f, 0.01f, 0.018f, 0.030f, aoShade = 1.00f),
                SpineRing( 0.24f, 0.54f, 0.01f, 0.014f, 0.024f, aoShade = 0.98f),
                SpineRing( 0.44f, 0.42f, 0.01f, 0.010f, 0.018f, aoShade = 0.92f)
            ),
            sides = 8
        )
        mb.setMaterial(0.88f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addEllipsoid(-0.44f, 0.42f, 0.01f, 0.014f, 0.016f, 0.020f, stacks = 3, slices = 6)
        mb.addEllipsoid( 0.44f, 0.42f, 0.01f, 0.014f, 0.016f, 0.020f, stacks = 3, slices = 6)
        // Forged iron foot stirrup at front muzzle
        mb.setMaterial(0.42f, 0.45f, 0.50f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addSlantedPlate(-0.042f, 0.635f, 0.0f, 0.008f, 0.068f, 0.010f)
        mb.addSlantedPlate( 0.042f, 0.635f, 0.0f, 0.008f, 0.068f, 0.010f)
        mb.addSlantedPlate(0f, 0.702f, 0.0f, 0.050f, 0.009f, 0.011f)
        // Leather lashing collar binding prod to stock
        mb.setMaterial(0.24f, 0.14f, 0.08f, PbrMaterialBank.MAT_LEATHER)
        mb.addBox(0f, 0.56f, 0.004f, 0.036f, 0.038f, 0.038f)
        // Drawn hemp bowstring across prod tips to brass nut
        mb.setMaterial(0.84f, 0.80f, 0.72f, PbrMaterialBank.MAT_CLOTH)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(-0.43f, 0.42f, 0.020f, 0.0045f, 0.0045f),
                SpineRing( 0.00f, 0.18f, 0.028f, 0.0045f, 0.0045f),
                SpineRing( 0.43f, 0.42f, 0.020f, 0.0045f, 0.0045f)
            ),
            sides = 6
        )
        return mb.buildVertexArray()
    }

    private fun buildGlaive(): FloatArray {
        val mb = SculptMeshBuilder()
        // Iconic Imperial Menavlion / Khuzait Khan's Guard heavy glaive
        mb.setMaterial(0.36f, 0.22f, 0.12f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.62f, 0.020f, 0.020f),
                LoftRing( 0.25f, 0.022f, 0.022f),
                LoftRing( 1.38f, 0.021f, 0.021f)
            ),
            sides = 12
        )
        // Leather grip wraps & iron butt spike
        mb.setMaterial(0.22f, 0.13f, 0.08f, PbrMaterialBank.MAT_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(-0.16f, 0.025f, 0.025f), LoftRing(0.18f, 0.025f, 0.025f)),
            sides = 12
        )
        mb.setMaterial(0.46f, 0.49f, 0.54f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(-0.74f, 0.004f, 0.004f), LoftRing(-0.60f, 0.022f, 0.022f)),
            sides = 10
        )
        // Long reinforcing steel langets, brass collar ring & grip ferrules
        mb.addSmoothLoft(
            cx = 0f, cy = 1.28f, cz = 0f,
            rings = listOf(LoftRing(-0.12f, 0.024f, 0.024f), LoftRing(0.12f, 0.028f, 0.028f)),
            sides = 12
        )
        for (sz in floatArrayOf(-0.023f, 0.023f)) {
            mb.addBox(0f, 1.06f, sz, 0.008f, 0.14f, 0.004f)
        }
        mb.setMaterial(0.86f, 0.68f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addSmoothLoft(
            cx = 0f, cy = 1.39f, cz = 0f,
            rings = listOf(LoftRing(-0.022f, 0.032f, 0.032f), LoftRing(0.022f, 0.032f, 0.032f)),
            sides = 12
        )
        for (ry in floatArrayOf(-0.17f, 0.19f)) {
            mb.addSmoothLoft(
                cx = 0f, cy = ry, cz = 0f,
                rings = listOf(LoftRing(-0.009f, 0.027f, 0.027f), LoftRing(0.009f, 0.027f, 0.027f)),
                sides = 12
            )
        }
        // Crimson horsehair tassel beneath socket (classic Eastern/Byzantine silhouette)
        mb.setMaterial(0.76f, 0.16f, 0.14f, PbrMaterialBank.MAT_HORSEHAIR)
        mb.addSmoothLoft(
            cx = 0.045f, cy = 1.36f, cz = 0f,
            rings = listOf(
                LoftRing(0f, 0.016f, 0.016f),
                LoftRing(-0.12f, 0.036f, 0.036f),
                LoftRing(-0.24f, 0.010f, 0.010f)
            ),
            sides = 8
        )
        // Sweeping heavy curved single-edged glaive blade with gilded spine inlay
        mb.setMaterial(0.84f, 0.87f, 0.92f, PbrMaterialBank.MAT_STEEL)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(0.00f, 1.40f, 0f, 0.032f, 0.009f, aoShade = 0.92f),
                SpineRing(0.02f, 1.62f, 0f, 0.048f, 0.009f, aoShade = 0.98f),
                SpineRing(0.07f, 1.88f, 0f, 0.056f, 0.008f, aoShade = 1.00f),
                SpineRing(0.14f, 2.12f, 0f, 0.042f, 0.006f, aoShade = 1.00f),
                SpineRing(0.22f, 2.28f, 0f, 0.008f, 0.003f, aoShade = 1.00f)
            ),
            sides = 8
        )
        mb.setMaterial(0.88f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(-0.022f, 1.42f, 0f, 0.007f, 0.010f),
                SpineRing(-0.006f, 1.66f, 0f, 0.006f, 0.0095f),
                SpineRing( 0.036f, 1.88f, 0f, 0.004f, 0.0088f)
            ),
            sides = 6
        )
        return mb.buildVertexArray()
    }

    private fun buildFalx(): FloatArray {
        val mb = SculptMeshBuilder()
        // Battanian curved two-handed Dacian Falx (inward-curving scythe blade on long grip)
        mb.setMaterial(0.32f, 0.20f, 0.11f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.34f, 0.020f, 0.018f),
                LoftRing( 0.18f, 0.022f, 0.019f),
                LoftRing( 0.62f, 0.024f, 0.021f)
            ),
            sides = 12
        )
        // Dark leather grip cord + bronze collar bands
        mb.setMaterial(0.22f, 0.13f, 0.08f, PbrMaterialBank.MAT_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(-0.24f, 0.023f, 0.021f), LoftRing(0.20f, 0.024f, 0.022f)),
            sides = 10
        )
        // Forged iron langet straps & brass grip spacer rings
        mb.setMaterial(0.46f, 0.49f, 0.54f, PbrMaterialBank.MAT_DARK_IRON)
        for (sz in floatArrayOf(-0.022f, 0.022f)) {
            mb.addBox(0f, 0.44f, sz, 0.008f, 0.14f, 0.004f)
        }
        mb.setMaterial(0.84f, 0.66f, 0.28f, PbrMaterialBank.MAT_GOLD)
        mb.addSmoothLoft(
            cx = 0f, cy = 0.60f, cz = 0f,
            rings = listOf(LoftRing(-0.025f, 0.029f, 0.026f), LoftRing(0.025f, 0.029f, 0.026f)),
            sides = 10
        )
        for (ry in floatArrayOf(-0.245f, 0.205f)) {
            mb.addSmoothLoft(
                cx = 0f, cy = ry, cz = 0f,
                rings = listOf(LoftRing(-0.008f, 0.026f, 0.024f), LoftRing(0.008f, 0.026f, 0.024f)),
                sides = 10
            )
        }
        mb.addEllipsoid(0f, -0.36f, 0f, 0.028f, 0.022f, 0.024f, stacks = 4, slices = 8)
        // Forward-hooked gleaming steel falx blade
        mb.setMaterial(0.80f, 0.84f, 0.90f, PbrMaterialBank.MAT_STEEL)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing( 0.00f, 0.62f, 0f, 0.030f, 0.009f, aoShade = 0.92f),
                SpineRing( 0.01f, 0.88f, 0f, 0.036f, 0.008f, aoShade = 0.96f),
                SpineRing(-0.03f, 1.16f, 0f, 0.038f, 0.007f, aoShade = 1.00f),
                SpineRing(-0.12f, 1.40f, 0f, 0.032f, 0.006f, aoShade = 1.00f),
                SpineRing(-0.26f, 1.56f, 0f, 0.007f, 0.003f, aoShade = 1.00f)
            ),
            sides = 8
        )
        return mb.buildVertexArray()
    }

    private fun buildFlangedMace(): FloatArray {
        val mb = SculptMeshBuilder()
        // Knightly steel-hafted flanged war mace (armour-piercing Gothic flanges + brass pommel)
        mb.setMaterial(0.22f, 0.13f, 0.08f, PbrMaterialBank.MAT_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.18f, 0.018f, 0.018f),
                LoftRing( 0.06f, 0.021f, 0.021f)
            ),
            sides = 10
        )
        mb.setMaterial(0.48f, 0.51f, 0.56f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(0.06f, 0.019f, 0.019f),
                LoftRing(0.56f, 0.017f, 0.017f),
                LoftRing(0.68f, 0.026f, 0.026f)
            ),
            sides = 10
        )
        mb.setMaterial(0.86f, 0.68f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addEllipsoid(0f, -0.205f, 0f, 0.030f, 0.024f, 0.030f, stacks = 5, slices = 10)
        mb.addSmoothLoft(
            cx = 0f, cy = 0.07f, cz = 0f,
            rings = listOf(LoftRing(-0.016f, 0.025f, 0.025f), LoftRing(0.016f, 0.025f, 0.025f)),
            sides = 10
        )
        mb.addSmoothLoft(
            cx = 0f, cy = 0.56f, cz = 0f,
            rings = listOf(LoftRing(-0.018f, 0.028f, 0.028f), LoftRing(0.018f, 0.028f, 0.028f)),
            sides = 10
        )
        // Ribbed brass grip spacer ring & upper crown collar
        mb.addSmoothLoft(
            cx = 0f, cy = -0.06f, cz = 0f,
            rings = listOf(LoftRing(-0.008f, 0.0225f, 0.0225f), LoftRing(0.008f, 0.0225f, 0.0225f)),
            sides = 10
        )
        mb.addSmoothLoft(
            cx = 0f, cy = 0.77f, cz = 0f,
            rings = listOf(LoftRing(-0.012f, 0.036f, 0.036f), LoftRing(0.012f, 0.036f, 0.036f)),
            sides = 10
        )
        // Central steel mace head core + 6 sharp radiating Gothic flanges with brass corner rivets + crown spike
        mb.setMaterial(0.84f, 0.88f, 0.93f, PbrMaterialBank.MAT_STEEL)
        mb.addEllipsoid(0f, 0.69f, 0f, 0.046f, 0.095f, 0.046f, stacks = 6, slices = 12)
        for (i in 0 until 6) {
            val ang = (i.toFloat() / 6f) * PI.toFloat() * 2f
            mb.addSlantedPlate(
                cx = cos(ang) * 0.056f, cy = 0.695f, cz = sin(ang) * 0.056f,
                hx = 0.044f, hy = 0.088f, hz = 0.008f,
                yawYRad = -ang
            )
            mb.setMaterial(0.88f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
            mb.addEllipsoid(cos(ang) * 0.092f, 0.695f, sin(ang) * 0.092f, 0.010f, 0.010f, 0.010f, stacks = 3, slices = 6)
            mb.setMaterial(0.84f, 0.88f, 0.93f, PbrMaterialBank.MAT_STEEL)
        }
        mb.addDiamondBlade(
            cx = 0f, baseY = 0.775f, cz = 0f,
            baseWidth = 0.034f, tipWidth = 0.008f, thickness = 0.018f,
            length = 0.14f, tipPointLength = 0.10f
        )
        return mb.buildVertexArray()
    }

    private fun buildHalberd(): FloatArray {
        val mb = SculptMeshBuilder()
        // Vlandian Voulgier / Billman / Pikeman heavy halberd (ash pole, langets, axe blade, back fluke & long thrusting spike)
        mb.setMaterial(0.36f, 0.22f, 0.12f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.62f, 0.020f, 0.020f),
                LoftRing( 0.40f, 0.022f, 0.022f),
                LoftRing( 1.62f, 0.021f, 0.021f)
            ),
            sides = 12
        )
        mb.setMaterial(0.22f, 0.13f, 0.08f, PbrMaterialBank.MAT_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(-0.16f, 0.025f, 0.025f), LoftRing(0.18f, 0.025f, 0.025f)),
            sides = 12
        )
        // Forged iron socket, vertical langet side-straps, brass collar & butt spike
        mb.setMaterial(0.46f, 0.49f, 0.54f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addSmoothLoft(
            cx = 0f, cy = 1.48f, cz = 0f,
            rings = listOf(LoftRing(-0.22f, 0.024f, 0.024f), LoftRing(0.18f, 0.030f, 0.030f)),
            sides = 12
        )
        for (sz in floatArrayOf(-0.023f, 0.023f)) {
            mb.addBox(0f, 1.18f, sz, 0.008f, 0.16f, 0.004f)
        }
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(-0.74f, 0.004f, 0.004f), LoftRing(-0.60f, 0.022f, 0.022f)),
            sides = 10
        )
        mb.setMaterial(0.86f, 0.68f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addSmoothLoft(
            cx = 0f, cy = 1.42f, cz = 0f,
            rings = listOf(LoftRing(-0.018f, 0.032f, 0.032f), LoftRing(0.018f, 0.032f, 0.032f)),
            sides = 12
        )
        for (ry in floatArrayOf(-0.17f, 0.19f)) {
            mb.addSmoothLoft(
                cx = 0f, cy = ry, cz = 0f,
                rings = listOf(LoftRing(-0.008f, 0.027f, 0.027f), LoftRing(0.008f, 0.027f, 0.027f)),
                sides = 12
            )
        }
        for (sz in floatArrayOf(-0.027f, 0.027f)) {
            for (ry in floatArrayOf(1.06f, 1.18f, 1.30f)) {
                mb.addEllipsoid(0f, ry, sz, 0.006f, 0.006f, 0.005f, stacks = 3, slices = 6)
            }
        }
        // Forward broad crescent axe blade
        mb.setMaterial(0.82f, 0.86f, 0.91f, PbrMaterialBank.MAT_STEEL)
        mb.addCurvedShell(
            cx = 0.04f, cy = 1.56f, cz = 0f,
            radius = 0.19f, arcRad = 1.38f, centerAngleRad = 0f,
            height = 0.28f, thickness = 0.016f, topScale = 1.12f, bottomScale = 1.16f, segments = 12
        )
        // Rear curved armor-piercing fluke beak
        mb.addSlantedPlate(cx = -0.105f, cy = 1.56f, cz = 0f, hx = 0.088f, hy = 0.024f, hz = 0.009f, pitchZRad = -0.26f)
        // Long vertical diamond armor-piercing spike
        mb.addDiamondBlade(
            cx = 0f, baseY = 1.66f, cz = 0f,
            baseWidth = 0.048f, tipWidth = 0.010f, thickness = 0.018f,
            length = 0.56f, tipPointLength = 0.28f
        )
        return mb.buildVertexArray()
    }

    private fun buildWarbow(): FloatArray {
        val mb = SculptMeshBuilder()
        // Sculpted Recurve Warbow (laminated timber limbs + horn-tipped siyahs + leather grip)
        mb.setMaterial(0.46f, 0.30f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addLoftAlongSpine(
            rings = listOf(
                SpineRing(-0.14f, -0.60f, 0f, 0.011f, 0.010f, aoShade = 0.88f),
                SpineRing( 0.02f, -0.36f, 0f, 0.017f, 0.014f, aoShade = 0.98f),
                SpineRing( 0.11f,  0.00f, 0f, 0.019f, 0.016f, aoShade = 1.00f),
                SpineRing( 0.02f,  0.36f, 0f, 0.017f, 0.014f, aoShade = 0.98f),
                SpineRing(-0.14f,  0.60f, 0f, 0.011f, 0.010f, aoShade = 0.88f)
            ),
            sides = 10
        )
        // Bone / Horn Recurve Siyah Tips
        mb.setMaterial(0.84f, 0.78f, 0.66f, PbrMaterialBank.MAT_HORSEHAIR)
        for (sy in listOf(-1f, 1f)) {
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(-0.14f, sy * 0.59f, 0f, 0.012f, 0.011f),
                    SpineRing(-0.10f, sy * 0.65f, 0f, 0.008f, 0.008f)
                ),
                sides = 8
            )
        }
        // Leather Hand Grip with burnished brass riser & siyah nock bands
        mb.setMaterial(0.28f, 0.17f, 0.10f, PbrMaterialBank.MAT_LEATHER)
        mb.addSmoothLoft(
            cx = 0.11f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(-0.08f, 0.021f, 0.019f), LoftRing(0.08f, 0.021f, 0.019f)),
            sides = 10
        )
        mb.setMaterial(0.86f, 0.68f, 0.30f, PbrMaterialBank.MAT_GOLD)
        for (ry in floatArrayOf(-0.084f, 0.084f)) {
            mb.addSmoothLoft(
                cx = 0.11f, cy = ry, cz = 0f,
                rings = listOf(LoftRing(-0.006f, 0.023f, 0.021f), LoftRing(0.006f, 0.023f, 0.021f)),
                sides = 10
            )
        }
        for (sy in floatArrayOf(-0.59f, 0.59f)) {
            mb.addEllipsoid(-0.14f, sy, 0f, 0.014f, 0.012f, 0.014f, stacks = 3, slices = 6)
        }
        mb.setMaterial(0.80f, 0.76f, 0.68f, PbrMaterialBank.MAT_CLOTH)
        mb.addSmoothLoft(
            cx = -0.10f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.64f, 0.0045f, 0.0045f),
                LoftRing( 0.64f, 0.0045f, 0.0045f)
            ),
            sides = 6
        )
        return mb.buildVertexArray()
    }

    private fun buildArrow(): FloatArray {
        val mb = SculptMeshBuilder()
        // Tapered ash wood shaft (+X forward, tip at +0.62, nock at -0.56)
        mb.setMaterial(0.68f, 0.49f, 0.25f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.56f, 0.017f, 0.017f),
                LoftRing(-0.18f, 0.022f, 0.022f),
                LoftRing( 0.42f, 0.020f, 0.020f)
            ),
            sides = 8, axisAlongX = true
        )
        // Brass nock collar at tail
        mb.setMaterial(0.84f, 0.66f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(-0.58f, 0.024f, 0.020f), LoftRing(-0.52f, 0.022f, 0.022f)),
            sides = 8, axisAlongX = true
        )
        // Forged steel socket ferrule + sharp bodkin warhead
        mb.setMaterial(0.50f, 0.54f, 0.60f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(0.38f, 0.028f, 0.028f), LoftRing(0.45f, 0.026f, 0.026f)),
            sides = 8, axisAlongX = true
        )
        mb.setMaterial(0.92f, 0.95f, 0.99f, PbrMaterialBank.MAT_STEEL)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(0.44f, 0.048f, 0.024f),
                LoftRing(0.51f, 0.036f, 0.016f),
                LoftRing(0.64f, 0.003f, 0.003f)
            ),
            sides = 6, axisAlongX = true
        )
        // True 3D swept 3-vane goose-feather fletching at 0, 120, 240 degrees around -X tail
        mb.setMaterial(0.96f, 0.94f, 0.88f, PbrMaterialBank.MAT_CLOTH)
        val angles = floatArrayOf(0f, 2.0944f, 4.1888f)
        for (i in angles.indices) {
            val a = angles[i]
            val oy = cos(a)
            val oz = sin(a)
            val w = 0.072f
            val thick = 0.006f
            val ny = -oz * thick
            val nz = oy * thick
            val xTail = -0.53f
            val xMid = -0.40f
            val xFront = -0.26f
            val rIn = 0.017f
            mb.addSlantedPlate(
                cx = (xTail + xFront) * 0.5f,
                cy = oy * (rIn + w * 0.45f),
                cz = oz * (rIn + w * 0.45f),
                hx = (xFront - xTail) * 0.5f,
                hy = w * 0.48f,
                hz = 0.007f,
                rollXRad = a
            )
            // Subtle crimson cock-feather accent on vane 0
            if (i == 0) {
                mb.setMaterial(0.84f, 0.24f, 0.20f, PbrMaterialBank.MAT_CLOTH)
                mb.addSlantedPlate(
                    cx = xMid,
                    cy = oy * (rIn + w * 0.62f) + ny * 0.3f,
                    cz = oz * (rIn + w * 0.62f) + nz * 0.3f,
                    hx = 0.068f,
                    hy = w * 0.22f,
                    hz = 0.008f,
                    rollXRad = a
                )
                mb.setMaterial(0.96f, 0.94f, 0.88f, PbrMaterialBank.MAT_CLOTH)
            }
        }
        return mb.buildVertexArray()
    }

    private fun buildBolt(): FloatArray {
        val mb = SculptMeshBuilder()
        // Heavy short crossbow quarrel: thick dark-walnut shaft (+X forward, tip at +0.44, tail at -0.34)
        mb.setMaterial(0.46f, 0.31f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.34f, 0.032f, 0.032f),
                LoftRing( 0.24f, 0.034f, 0.034f)
            ),
            sides = 8, axisAlongX = true
        )
        // Brass rear collar band
        mb.setMaterial(0.88f, 0.70f, 0.32f, PbrMaterialBank.MAT_GOLD)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(-0.36f, 0.038f, 0.038f), LoftRing(-0.30f, 0.035f, 0.035f)),
            sides = 8, axisAlongX = true
        )
        // Thick 2-vane leather/parchment crossbow fletching fins
        mb.setMaterial(0.76f, 0.66f, 0.48f, PbrMaterialBank.MAT_LEATHER)
        for (sign in floatArrayOf(-1f, 1f)) {
            mb.addSlantedPlate(
                cx = -0.22f,
                cy = 0f,
                cz = sign * 0.056f,
                hx = 0.095f,
                hy = 0.008f,
                hz = 0.038f
            )
        }
        // Heavy pyramidal armor-piercing forged steel warhead
        mb.setMaterial(0.90f, 0.94f, 0.99f, PbrMaterialBank.MAT_STEEL)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(0.22f, 0.044f, 0.044f),
                LoftRing(0.28f, 0.068f, 0.068f),
                LoftRing(0.46f, 0.004f, 0.004f)
            ),
            sides = 4, axisAlongX = true
        )
        return mb.buildVertexArray()
    }

    private fun buildJavelin(): FloatArray {
        val mb = SculptMeshBuilder()
        // Long thrown ash war-javelin / pilum (+X forward, tip at +1.18, butt at -0.82)
        mb.setMaterial(0.56f, 0.39f, 0.21f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.76f, 0.026f, 0.026f),
                LoftRing(-0.10f, 0.036f, 0.036f),
                LoftRing( 0.56f, 0.030f, 0.030f)
            ),
            sides = 8, axisAlongX = true
        )
        // Wrapped dark-leather throwing grip at balance point
        mb.setMaterial(0.28f, 0.16f, 0.10f, PbrMaterialBank.MAT_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.16f, 0.041f, 0.041f),
                LoftRing( 0.10f, 0.041f, 0.041f)
            ),
            sides = 8, axisAlongX = true
        )
        // Conical iron butt cap
        mb.setMaterial(0.46f, 0.49f, 0.54f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.86f, 0.006f, 0.006f),
                LoftRing(-0.74f, 0.030f, 0.030f)
            ),
            sides = 8, axisAlongX = true
        )
        // Slender iron foreshaft neck + brass socket ring
        mb.setMaterial(0.86f, 0.68f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(0.52f, 0.036f, 0.036f), LoftRing(0.58f, 0.034f, 0.034f)),
            sides = 8, axisAlongX = true
        )
        mb.setMaterial(0.50f, 0.54f, 0.60f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(0.56f, 0.024f, 0.024f), LoftRing(0.84f, 0.020f, 0.020f)),
            sides = 6, axisAlongX = true
        )
        // Forged leaf-shaped steel spearhead
        mb.setMaterial(0.92f, 0.96f, 1.00f, PbrMaterialBank.MAT_STEEL)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(0.82f, 0.068f, 0.022f),
                LoftRing(0.94f, 0.056f, 0.018f),
                LoftRing(1.20f, 0.004f, 0.004f)
            ),
            sides = 6, axisAlongX = true
        )
        return mb.buildVertexArray()
    }

    private fun buildHeaterShield(): FloatArray {
        val mb = SculptMeshBuilder()
        // Outer painted heraldic linen/cloth shell (receives faction tint)
        mb.setMaterial(0.92f, 0.90f, 0.86f, PbrMaterialBank.MAT_CLOTH)
        mb.addCurvedShell(
            cx = -0.05f, cy = 0.02f, cz = 0f,
            radius = 0.22f, arcRad = 1.62f, centerAngleRad = 0f,
            height = 0.58f, thickness = 0.028f, topScale = 1.06f, bottomScale = 0.40f, segments = 16
        )
        // Timber plank inner core backing
        mb.setMaterial(0.42f, 0.28f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addCurvedShell(
            cx = -0.064f, cy = 0.02f, cz = 0f,
            radius = 0.214f, arcRad = 1.56f, centerAngleRad = 0f,
            height = 0.55f, thickness = 0.014f, topScale = 1.03f, bottomScale = 0.38f, segments = 14
        )
        // Forged iron top rim + lateral edge armor plates
        mb.setMaterial(0.44f, 0.47f, 0.52f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addCurvedShell(
            cx = -0.05f, cy = 0.30f, cz = 0f,
            radius = 0.233f, arcRad = 1.66f, centerAngleRad = 0f,
            height = 0.042f, thickness = 0.036f, topScale = 1.02f, bottomScale = 1.00f, segments = 16
        )
        // Raised knightly brass heraldic cross relief + central steel boss
        mb.setMaterial(0.88f, 0.70f, 0.32f, PbrMaterialBank.MAT_GOLD)
        mb.addSlantedPlate(0.178f, 0.04f, 0f, 0.012f, 0.255f, 0.022f)
        mb.addSlantedPlate(0.172f, 0.12f, 0f, 0.012f, 0.022f, 0.150f)
        mb.addMedallion(0.180f, 0.12f, 0f, 1f, 0f, 0f, radius = 0.072f, depth = 0.026f, sides = 14)
        mb.setMaterial(0.84f, 0.88f, 0.92f, PbrMaterialBank.MAT_STEEL)
        mb.addEllipsoid(0.194f, 0.12f, 0f, 0.030f, 0.046f, 0.046f, stacks = 5, slices = 10)
        // Forged conical boss finial protruding outward (+X) + heraldic gold cross corner bosses
        mb.addSmoothLoft(
            cx = 0.214f, cy = 0.12f, cz = 0f,
            rings = listOf(LoftRing(0f, 0.018f, 0.018f), LoftRing(0.032f, 0.003f, 0.003f)),
            sides = 10, axisAlongX = true
        )
        mb.setMaterial(0.90f, 0.72f, 0.34f, PbrMaterialBank.MAT_GOLD)
        mb.addEllipsoid(0.186f, 0.265f, 0f, 0.012f, 0.014f, 0.014f, stacks = 3, slices = 6)
        mb.addEllipsoid(0.184f, -0.175f, 0f, 0.012f, 0.014f, 0.014f, stacks = 3, slices = 6)
        mb.addEllipsoid(0.176f, 0.12f,  0.142f, 0.012f, 0.014f, 0.014f, stacks = 3, slices = 6)
        mb.addEllipsoid(0.176f, 0.12f, -0.142f, 0.012f, 0.014f, 0.014f, stacks = 3, slices = 6)
        // Perimeter brass rivets along upper rim & tapered sides
        mb.setMaterial(0.90f, 0.72f, 0.34f, PbrMaterialBank.MAT_GOLD)
        for (i in 0..6) {
            val ang = -0.74f + (i / 6f) * 1.48f
            mb.addEllipsoid(-0.05f + cos(ang) * 0.236f, 0.30f, sin(ang) * 0.236f, 0.012f, 0.012f, 0.012f, stacks = 3, slices = 6)
        }
        for (side in intArrayOf(-1, 1)) {
            for (i in 0..4) {
                val t = i / 4f
                val ang = side * (0.72f * (1f - t * 0.58f))
                val y = 0.24f - t * 0.44f
                mb.addEllipsoid(-0.05f + cos(ang) * 0.230f, y, sin(ang) * 0.230f, 0.011f, 0.011f, 0.011f, stacks = 3, slices = 6)
            }
        }
        // Rear leather arm straps & grip pad
        mb.setMaterial(0.24f, 0.14f, 0.08f, PbrMaterialBank.MAT_LEATHER)
        mb.addSlantedPlate(0.11f, 0.08f, 0f, 0.012f, 0.12f, 0.020f)
        mb.addSlantedPlate(0.11f, -0.06f, 0f, 0.012f, 0.08f, 0.020f)
        return mb.buildVertexArray()
    }

    private fun buildKiteShield(): FloatArray {
        val mb = SculptMeshBuilder()
        // Tall Norman/Byzantine almond-shaped kite shield with wood backing, vertical spine & brass chevron emblem
        mb.setMaterial(0.92f, 0.90f, 0.86f, PbrMaterialBank.MAT_CLOTH)
        mb.addCurvedShell(
            cx = -0.06f, cy = -0.04f, cz = 0f,
            radius = 0.23f, arcRad = 1.56f, centerAngleRad = 0f,
            height = 0.90f, thickness = 0.030f, topScale = 1.04f, bottomScale = 0.26f, segments = 16
        )
        // Reinforced timber backing core
        mb.setMaterial(0.42f, 0.28f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addCurvedShell(
            cx = -0.074f, cy = -0.04f, cz = 0f,
            radius = 0.224f, arcRad = 1.50f, centerAngleRad = 0f,
            height = 0.86f, thickness = 0.014f, topScale = 1.01f, bottomScale = 0.24f, segments = 14
        )
        // Forged iron top & bottom edge caps
        mb.setMaterial(0.44f, 0.47f, 0.52f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addCurvedShell(
            cx = -0.06f, cy = 0.39f, cz = 0f,
            radius = 0.242f, arcRad = 1.60f, centerAngleRad = 0f,
            height = 0.044f, thickness = 0.036f, topScale = 1.02f, bottomScale = 1.00f, segments = 16
        )
        // Raised Byzantine brass spine bar, chevron braces & large boss
        mb.setMaterial(0.88f, 0.70f, 0.32f, PbrMaterialBank.MAT_GOLD)
        mb.addSlantedPlate(0.178f, -0.02f, 0f, 0.013f, 0.40f, 0.020f)
        mb.addSlantedPlate(0.168f, 0.18f, 0.078f, 0.011f, 0.018f, 0.095f, rollXRad = -0.45f)
        mb.addSlantedPlate(0.168f, 0.18f, -0.078f, 0.011f, 0.018f, 0.095f, rollXRad = 0.45f)
        mb.addMedallion(0.180f, 0.12f, 0f, 1f, 0f, 0f, radius = 0.084f, depth = 0.030f, sides = 14)
        // Bottom iron chape tip cap protecting lower kite point
        mb.setMaterial(0.44f, 0.47f, 0.52f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addBox(0.14f, -0.455f, 0f, 0.024f, 0.042f, 0.040f)
        mb.setMaterial(0.84f, 0.88f, 0.92f, PbrMaterialBank.MAT_STEEL)
        mb.addEllipsoid(0.198f, 0.12f, 0f, 0.032f, 0.052f, 0.052f, stacks = 5, slices = 10)
        mb.addSmoothLoft(
            cx = 0.218f, cy = 0.12f, cz = 0f,
            rings = listOf(LoftRing(0f, 0.020f, 0.020f), LoftRing(0.036f, 0.004f, 0.004f)),
            sides = 10, axisAlongX = true
        )
        // Gold heraldic corner studs framing chevron arms
        mb.setMaterial(0.90f, 0.72f, 0.34f, PbrMaterialBank.MAT_GOLD)
        mb.addEllipsoid(0.184f, 0.34f, 0f, 0.013f, 0.013f, 0.013f, stacks = 3, slices = 6)
        mb.addEllipsoid(0.172f, 0.21f,  0.142f, 0.012f, 0.012f, 0.012f, stacks = 3, slices = 6)
        mb.addEllipsoid(0.172f, 0.21f, -0.142f, 0.012f, 0.012f, 0.012f, stacks = 3, slices = 6)
        mb.addEllipsoid(0.172f, -0.34f, 0f, 0.012f, 0.012f, 0.012f, stacks = 3, slices = 6)
        // Perimeter brass rivets along top rim & tapered sides
        mb.setMaterial(0.90f, 0.72f, 0.34f, PbrMaterialBank.MAT_GOLD)
        for (i in 0..6) {
            val ang = -0.70f + (i / 6f) * 1.40f
            mb.addEllipsoid(-0.06f + cos(ang) * 0.246f, 0.39f, sin(ang) * 0.246f, 0.012f, 0.012f, 0.012f, stacks = 3, slices = 6)
        }
        for (side in intArrayOf(-1, 1)) {
            for (i in 0..5) {
                val t = i / 5f
                val ang = side * (0.68f * (1f - t * 0.72f))
                val y = 0.32f - t * 0.72f
                mb.addEllipsoid(-0.06f + cos(ang) * 0.238f, y, sin(ang) * 0.238f, 0.011f, 0.011f, 0.011f, stacks = 3, slices = 6)
            }
        }
        mb.setMaterial(0.24f, 0.14f, 0.08f, PbrMaterialBank.MAT_LEATHER)
        mb.addSlantedPlate(0.12f, 0.08f, 0f, 0.012f, 0.14f, 0.022f)
        mb.addSlantedPlate(0.12f, -0.10f, 0f, 0.012f, 0.10f, 0.022f)
        return mb.buildVertexArray()
    }

    private fun buildRoundShield(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.90f, 0.88f, 0.84f, PbrMaterialBank.MAT_CLOTH)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.017f, 0.32f, 0.32f),
                LoftRing( 0.017f, 0.32f, 0.32f)
            ),
            sides = 24, axisAlongX = true
        )
        // Exposed wood plank back face
        mb.setMaterial(0.42f, 0.28f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.024f, 0.308f, 0.308f),
                LoftRing(-0.016f, 0.308f, 0.308f)
            ),
            sides = 20, axisAlongX = true
        )
        // Heavy riveted iron rim band
        mb.setMaterial(0.44f, 0.47f, 0.52f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(-0.026f, 0.340f, 0.340f),
                LoftRing( 0.026f, 0.340f, 0.340f)
            ),
            sides = 24, capBottom = false, capTop = false, axisAlongX = true
        )
        // 4 radiating forged brass spoke straps (iconic Viking/Steppe/Aserai sunburst look)
        mb.setMaterial(0.88f, 0.70f, 0.32f, PbrMaterialBank.MAT_GOLD)
        for (i in 0..3) {
            val rot = i * (PI.toFloat() * 0.25f)
            mb.addSlantedPlate(0.020f, 0f, 0f, 0.006f, 0.315f, 0.014f, rollXRad = rot)
        }
        // 12 perimeter iron/brass shield rim rivets
        for (i in 0 until 12) {
            val ang = (i / 12f) * PI.toFloat() * 2f
            mb.addEllipsoid(0.026f, sin(ang) * 0.312f, cos(ang) * 0.312f, 0.012f, 0.013f, 0.013f, stacks = 3, slices = 6)
        }
        // Flanged brass umbo collar + inner sunburst bezel + domed steel boss with conical iron spike
        mb.addMedallion(0.020f, 0f, 0f, 1f, 0f, 0f, radius = 0.108f, depth = 0.016f, sides = 16)
        mb.addSmoothLoft(
            cx = 0.024f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(-0.004f, 0.122f, 0.122f), LoftRing(0.005f, 0.114f, 0.114f)),
            sides = 16, capBottom = false, capTop = false, axisAlongX = true
        )
        mb.setMaterial(0.84f, 0.88f, 0.92f, PbrMaterialBank.MAT_STEEL)
        mb.addEllipsoid(0.030f, 0f, 0f, 0.058f, 0.078f, 0.078f, stacks = 6, slices = 14)
        mb.addSmoothLoft(
            cx = 0.068f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(0f, 0.026f, 0.026f), LoftRing(0.044f, 0.004f, 0.004f)),
            sides = 10, axisAlongX = true
        )
        // Rear center oak grip bar + leather wrap
        mb.setMaterial(0.26f, 0.16f, 0.09f, PbrMaterialBank.MAT_LEATHER)
        mb.addSlantedPlate(-0.030f, 0f, 0f, 0.014f, 0.16f, 0.024f)
        return mb.buildVertexArray()
    }

    private fun buildPaviseShield(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.90f, 0.88f, 0.84f, PbrMaterialBank.MAT_CLOTH)
        mb.addCurvedShell(
            cx = -0.08f, cy = 0.04f, cz = 0f,
            radius = 0.26f, arcRad = 1.56f, centerAngleRad = 0f,
            height = 0.88f, thickness = 0.036f, topScale = 0.98f, bottomScale = 0.94f, segments = 14
        )
        // Heavy timber plank backing inside crossbowman pavise
        mb.setMaterial(0.42f, 0.28f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addCurvedShell(
            cx = -0.098f, cy = 0.04f, cz = 0f,
            radius = 0.252f, arcRad = 1.50f, centerAngleRad = 0f,
            height = 0.84f, thickness = 0.018f, topScale = 0.95f, bottomScale = 0.92f, segments = 14
        )
        // Forged iron top/bottom edging + central vertical armored ridge + center iron brace
        mb.setMaterial(0.44f, 0.47f, 0.52f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addCurvedShell(
            cx = -0.08f, cy = 0.46f, cz = 0f,
            radius = 0.272f, arcRad = 1.60f, centerAngleRad = 0f,
            height = 0.044f, thickness = 0.042f, topScale = 1.00f, bottomScale = 1.00f, segments = 14
        )
        mb.addCurvedShell(
            cx = -0.08f, cy = -0.38f, cz = 0f,
            radius = 0.272f, arcRad = 1.60f, centerAngleRad = 0f,
            height = 0.044f, thickness = 0.042f, topScale = 1.00f, bottomScale = 1.00f, segments = 14
        )
        mb.addSlantedPlate(0.188f, 0.04f, 0f, 0.016f, 0.42f, 0.028f)
        mb.addCurvedShell(
            cx = -0.08f, cy = 0.04f, cz = 0f,
            radius = 0.268f, arcRad = 1.58f, centerAngleRad = 0f,
            height = 0.038f, thickness = 0.040f, topScale = 1.00f, bottomScale = 1.00f, segments = 14
        )
        // Ornate brass center emblem boss & perimeter rivets
        mb.setMaterial(0.88f, 0.70f, 0.32f, PbrMaterialBank.MAT_GOLD)
        mb.addMedallion(0.194f, 0.04f, 0f, 1f, 0f, 0f, radius = 0.078f, depth = 0.026f, sides = 12)
        for (ry in floatArrayOf(-0.38f, 0.04f, 0.46f)) {
            for (i in 0..4) {
                val ang = -0.66f + (i / 4f) * 1.32f
                mb.addEllipsoid(-0.08f + cos(ang) * 0.278f, ry, sin(ang) * 0.278f, 0.012f, 0.012f, 0.012f, stacks = 3, slices = 6)
            }
        }
        mb.setMaterial(0.24f, 0.14f, 0.08f, PbrMaterialBank.MAT_LEATHER)
        mb.addSlantedPlate(0.14f, 0.06f, 0f, 0.012f, 0.14f, 0.024f)
        return mb.buildVertexArray()
    }

    private fun buildQuiver(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.30f, 0.18f, 0.10f, PbrMaterialBank.MAT_LEATHER)
        mb.addSculptedLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                SculptedRing(-0.26f, 0.042f, 0.036f, aoShade = 0.86f),
                SculptedRing( 0.00f, 0.052f, 0.044f, aoShade = 0.96f),
                SculptedRing( 0.14f, 0.060f, 0.052f, aoShade = 1.00f)
            ),
            sides = 14
        )
        // Stitched leather collar cuff + brass ring
        mb.setMaterial(0.22f, 0.13f, 0.08f, PbrMaterialBank.MAT_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0.12f, cz = 0f,
            rings = listOf(LoftRing(-0.02f, 0.063f, 0.055f), LoftRing(0.02f, 0.065f, 0.057f)),
            sides = 14
        )
        mb.setMaterial(0.84f, 0.68f, 0.28f, PbrMaterialBank.MAT_STEEL)
        mb.addMedallion(0.056f, 0.08f, 0f, 1f, 0f, 0f, radius = 0.014f, depth = 0.006f, sides = 8)

        val offsets = listOf(0f to 0f, 0.024f to 0.015f, -0.024f to 0.015f, 0.015f to -0.022f, -0.015f to -0.022f)
        for ((ox, oz) in offsets) {
            mb.setMaterial(0.52f, 0.38f, 0.20f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addSmoothLoft(
                cx = ox, cy = 0.14f, cz = oz,
                rings = listOf(LoftRing(0f, 0.008f, 0.008f), LoftRing(0.20f, 0.008f, 0.008f)),
                sides = 6
            )
            mb.setMaterial(0.20f, 0.20f, 0.22f, PbrMaterialBank.MAT_CLOTH)
            mb.addSmoothLoft(
                cx = ox, cy = 0.29f, cz = oz,
                rings = listOf(LoftRing(0f, 0.020f, 0.008f), LoftRing(0.06f, 0.003f, 0.003f)),
                sides = 6
            )
        }
        return mb.buildVertexArray()
    }


    // =========================================================================
    // FLORA, GRASS BLADES & STRUCTURES
    // =========================================================================
    private fun buildTree(pine: Boolean): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.39f, 0.26f, 0.15f, PbrMaterialBank.MAT_WOOD_LEATHER)
        if (pine) {
            // Flared gnarled alpine pine trunk with deep bark ridges & sculpted buttress root spurs
            mb.addSculptedLoft(
                cx = 0f, cy = 0f, cz = 0f,
                rings = listOf(
                    SculptedRing(-0.22f, 0.84f, 0.84f, aoShade = 0.52f),
                    SculptedRing(0.50f, 0.38f, 0.38f, offsetY = 0.03f, aoShade = 0.74f),
                    SculptedRing(1.90f, 0.27f, 0.27f, offsetY = -0.02f, aoShade = 0.88f),
                    SculptedRing(4.80f, 0.16f, 0.16f, offsetZ = 0.03f, aoShade = 0.94f),
                    SculptedRing(7.90f, 0.07f, 0.07f, aoShade = 1.00f)
                ),
                sides = 12, uvTileU = 2.6f, uvTileV = 4.8f,
                radialOffsetFn = { i, theta ->
                    if (i == 0) cos(theta * 5f) * 0.20f else sin(theta * 4f + i * 0.7f) * 0.038f
                }
            )
            // 4 sculpted flaring alpine buttress roots gripping the soil
            for (rIdx in 0 until 4) {
                val a = rIdx * (PI.toFloat() * 0.5f) + 0.35f
                val ca = cos(a); val sa = sin(a)
                mb.addLoftAlongSpine(
                    listOf(
                        SpineRing(ca * 0.28f, 0.42f, sa * 0.28f, 0.15f, 0.18f, aoShade = 0.70f),
                        SpineRing(ca * 0.72f, 0.12f, sa * 0.72f, 0.11f, 0.12f, aoShade = 0.60f),
                        SpineRing(ca * 1.18f, -0.08f, sa * 1.18f, 0.06f, 0.07f, aoShade = 0.48f)
                    ),
                    sides = 6
                )
            }
            // Craggy mossy limestone rocks & root stubs nestled by the trunk
            mb.setMaterial(0.58f, 0.62f, 0.56f, PbrMaterialBank.MAT_ROCK_SAND)
            mb.addSculptedLoft(
                cx = 0.58f, cy = -0.05f, cz = 0.32f,
                rings = listOf(
                    SculptedRing(0.00f, 0.44f, 0.36f, aoShade = 0.64f),
                    SculptedRing(0.24f, 0.34f, 0.28f, aoShade = 0.88f),
                    SculptedRing(0.42f, 0.10f, 0.09f, aoShade = 1.00f)
                ),
                sides = 8,
                radialOffsetFn = { _, theta -> (abs(cos(theta * 3f)) - 0.5f) * 0.18f }
            )
            // Dead lower timber stubs beneath the canopy for authentic wild-forest silhouette
            mb.setMaterial(0.32f, 0.22f, 0.13f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addLoftAlongSpine(
                listOf(SpineRing(0.14f, 1.05f, 0.06f, 0.08f, 0.08f), SpineRing(0.92f, 0.90f, 0.40f, 0.025f, 0.025f)),
                sides = 5
            )
            mb.addLoftAlongSpine(
                listOf(SpineRing(-0.12f, 1.24f, -0.08f, 0.07f, 0.07f), SpineRing(-0.84f, 1.12f, -0.46f, 0.025f, 0.025f)),
                sides = 5
            )
            mb.addLoftAlongSpine(
                listOf(SpineRing(0.06f, 1.38f, -0.14f, 0.065f, 0.065f), SpineRing(0.36f, 1.26f, -0.78f, 0.022f, 0.022f)),
                sides = 5
            )

            // 11 asymmetric drooping scalloped alpine spruce bough whorls with deep shadowed undersides
            val tiers = listOf(
                Triple(1.18f, 3.45f, 1.98f),
                Triple(1.88f, 3.16f, 1.92f),
                Triple(2.58f, 2.86f, 1.86f),
                Triple(3.28f, 2.56f, 1.80f),
                Triple(3.96f, 2.26f, 1.74f),
                Triple(4.64f, 1.94f, 1.70f),
                Triple(5.30f, 1.62f, 1.64f),
                Triple(5.96f, 1.30f, 1.58f),
                Triple(6.60f, 0.98f, 1.52f),
                Triple(7.20f, 0.66f, 1.44f),
                Triple(7.74f, 0.36f, 1.32f)
            )
            tiers.forEachIndexed { idx, (yBase, rad, h) ->
                val tone = 0.42f + idx * 0.056f
                val phase = idx * 0.87f
                val leanX = cos(phase) * 0.09f
                val leanZ = sin(phase) * 0.09f
                mb.setMaterial(tone * 0.56f, tone * 0.90f, tone * 0.64f, PbrMaterialBank.MAT_PINE_FOLIAGE)
                mb.addSculptedLoft(
                    cx = leanX,
                    cy = yBase,
                    cz = leanZ,
                    rings = listOf(
                        SculptedRing(-0.38f, rad * 0.28f, rad * 0.28f, aoShade = 0.38f),
                        SculptedRing(-0.10f, rad * 1.12f, rad * 1.08f, aoShade = 0.64f),
                        SculptedRing(h * 0.34f, rad * 0.70f, rad * 0.68f, aoShade = 0.88f),
                        SculptedRing(h * 0.72f, rad * 0.32f, rad * 0.32f, aoShade = 0.98f),
                        SculptedRing(h, 0.03f, 0.03f, aoShade = 1.06f)
                    ),
                    sides = 16, uvTileU = 3.8f, uvTileV = 1.9f,
                    radialOffsetFn = { ringIdx, theta ->
                        val bough = sin(theta * 8f + phase) * 0.26f + cos(theta * 3f - phase) * 0.15f +
                            sin(theta * 11f + phase * 1.4f) * 0.09f
                        val scale = when (ringIdx) {
                            1 -> 1.0f
                            2 -> 0.64f
                            3 -> 0.30f
                            else -> 0.12f
                        }
                        bough * scale
                    }
                )
            }
        } else {
            // Ancient gnarled oak trunk with flared root buttresses & organic lean
            mb.addSculptedLoft(
                cx = 0f, cy = 0f, cz = 0f,
                rings = listOf(
                    SculptedRing(-0.24f, 0.98f, 0.92f, aoShade = 0.50f),
                    SculptedRing(0.62f, 0.50f, 0.48f, offsetY = 0.05f, aoShade = 0.74f),
                    SculptedRing(1.95f, 0.35f, 0.33f, offsetY = 0.08f, offsetZ = -0.04f, aoShade = 0.86f),
                    SculptedRing(3.30f, 0.28f, 0.27f, offsetY = 0.02f, offsetZ = -0.06f, aoShade = 0.92f),
                    SculptedRing(4.36f, 0.16f, 0.16f, aoShade = 0.98f)
                ),
                sides = 12, uvTileU = 2.6f, uvTileV = 3.8f,
                radialOffsetFn = { i, theta ->
                    if (i == 0) cos(theta * 5f) * 0.28f else sin(theta * 4f + i * 0.9f) * 0.045f
                }
            )
            // 4 thick ancient gnarled oak surface roots anchoring the trunk into the meadow
            for (rIdx in 0 until 4) {
                val a = rIdx * (PI.toFloat() * 0.5f) + 0.62f
                val ca = cos(a); val sa = sin(a)
                val perpX = -sa; val perpZ = ca
                mb.addLoftAlongSpine(
                    listOf(
                        SpineRing(ca * 0.36f, 0.56f, sa * 0.36f, 0.21f, 0.24f, aoShade = 0.68f),
                        SpineRing(ca * 0.94f + perpX * 0.14f, 0.16f, sa * 0.94f + perpZ * 0.14f, 0.15f, 0.16f, aoShade = 0.58f),
                        SpineRing(ca * 1.48f - perpX * 0.08f, -0.09f, sa * 1.48f - perpZ * 0.08f, 0.08f, 0.09f, aoShade = 0.46f)
                    ),
                    sides = 6
                )
            }
            // 5 sweeping primary oak boughs + 6 secondary forked sub-branches visible beneath canopy
            val primaryLimbs = listOf(
                Pair(SpineRing(0.04f, 2.25f, 0f, 0.23f, 0.23f), SpineRing(1.66f, 4.04f, 0.88f, 0.10f, 0.10f)),
                Pair(SpineRing(0.02f, 2.45f, 0f, 0.21f, 0.21f), SpineRing(-1.58f, 4.20f, -0.84f, 0.10f, 0.10f)),
                Pair(SpineRing(0f, 2.65f, 0f, 0.19f, 0.19f), SpineRing(-0.62f, 4.32f, 1.56f, 0.09f, 0.09f)),
                Pair(SpineRing(0f, 2.75f, 0f, 0.18f, 0.18f), SpineRing(1.02f, 4.26f, -1.40f, 0.09f, 0.09f)),
                Pair(SpineRing(0.02f, 3.15f, -0.04f, 0.16f, 0.16f), SpineRing(0.28f, 5.26f, -0.22f, 0.08f, 0.08f))
            )
            val secondaryLimbs = listOf(
                Pair(SpineRing(0.94f, 3.24f, 0.48f, 0.12f, 0.12f), SpineRing(2.14f, 3.92f, -0.18f, 0.06f, 0.06f)),
                Pair(SpineRing(-0.88f, 3.42f, -0.46f, 0.11f, 0.11f), SpineRing(-2.12f, 4.05f, 0.36f, 0.055f, 0.055f)),
                Pair(SpineRing(-0.34f, 3.56f, 0.86f, 0.10f, 0.10f), SpineRing(0.48f, 4.14f, 2.04f, 0.05f, 0.05f)),
                Pair(SpineRing(0.56f, 3.60f, -0.78f, 0.10f, 0.10f), SpineRing(-0.34f, 4.24f, -2.02f, 0.05f, 0.05f)),
                Pair(SpineRing(0.18f, 4.10f, -0.12f, 0.09f, 0.09f), SpineRing(-1.12f, 5.36f, 0.72f, 0.045f, 0.045f)),
                Pair(SpineRing(0.22f, 4.24f, -0.16f, 0.09f, 0.09f), SpineRing(1.26f, 5.22f, -0.68f, 0.045f, 0.045f))
            )
            for ((r0, r1) in primaryLimbs + secondaryLimbs) {
                mb.addLoftAlongSpine(rings = listOf(r0, r1), sides = 7)
            }
            // Grounded limestone fieldstone & mossy companion rock at root base
            mb.setMaterial(0.60f, 0.62f, 0.54f, PbrMaterialBank.MAT_ROCK_SAND)
            mb.addSculptedLoft(
                cx = -0.72f, cy = -0.05f, cz = 0.42f,
                rings = listOf(
                    SculptedRing(0.00f, 0.52f, 0.40f, aoShade = 0.62f),
                    SculptedRing(0.26f, 0.38f, 0.30f, aoShade = 0.88f),
                    SculptedRing(0.46f, 0.10f, 0.09f, aoShade = 0.98f)
                ),
                sides = 8,
                radialOffsetFn = { _, theta -> (abs(sin(theta * 3f + 0.5f)) - 0.5f) * 0.18f }
            )

            // 17 jagged multi-lobed sculpted oak leaf crowns + sunlit outer frond tufts
            val crowns = listOf(
                Triple(0.00f, 4.70f, 0.00f) to floatArrayOf(2.12f, 1.42f, 2.04f, 0.68f),
                Triple(1.66f, 4.10f, 0.90f) to floatArrayOf(1.52f, 1.08f, 1.48f, 0.76f),
                Triple(2.18f, 3.96f, -0.22f) to floatArrayOf(1.22f, 0.86f, 1.18f, 0.82f),
                Triple(-1.58f, 4.24f, -0.86f) to floatArrayOf(1.56f, 1.10f, 1.50f, 0.74f),
                Triple(-2.14f, 4.08f, 0.38f) to floatArrayOf(1.22f, 0.88f, 1.18f, 0.80f),
                Triple(-0.62f, 4.06f, 1.58f) to floatArrayOf(1.44f, 1.04f, 1.38f, 0.68f),
                Triple(0.52f, 4.18f, 2.08f) to floatArrayOf(1.14f, 0.82f, 1.08f, 0.78f),
                Triple(1.04f, 4.16f, -1.40f) to floatArrayOf(1.46f, 1.04f, 1.40f, 0.70f),
                Triple(-0.36f, 4.26f, -2.06f) to floatArrayOf(1.14f, 0.84f, 1.10f, 0.76f),
                Triple(0.32f, 6.18f, -0.22f) to floatArrayOf(1.62f, 1.16f, 1.54f, 0.98f),
                Triple(-0.88f, 5.68f, 0.66f) to floatArrayOf(1.34f, 0.94f, 1.28f, 0.90f),
                Triple(0.98f, 5.48f, 0.80f) to floatArrayOf(1.24f, 0.88f, 1.20f, 0.92f),
                Triple(-0.20f, 5.56f, -1.12f) to floatArrayOf(1.22f, 0.86f, 1.16f, 0.86f),
                Triple(1.42f, 5.26f, -0.76f) to floatArrayOf(1.12f, 0.82f, 1.08f, 0.94f),
                Triple(-1.38f, 5.20f, -0.34f) to floatArrayOf(1.10f, 0.80f, 1.06f, 0.88f),
                Triple(0.18f, 5.34f, 1.42f) to floatArrayOf(1.04f, 0.76f, 1.02f, 0.90f),
                Triple(-0.18f, 6.52f, 0.24f) to floatArrayOf(1.06f, 0.78f, 1.02f, 1.02f)
            )
            crowns.forEachIndexed { idx, (pos, p) ->
                val tone = p[3]
                val rx = p[0]; val ry = p[1]; val rz = p[2]
                val ph = idx * 1.27f
                mb.setMaterial(tone * 0.68f, tone * 0.92f, tone * 0.52f, PbrMaterialBank.MAT_FOLIAGE_CARD)
                mb.addSculptedLoft(
                    cx = pos.first, cy = pos.second - ry * 0.44f, cz = pos.third,
                    rings = listOf(
                        SculptedRing(0.0f, rx * 0.46f, rz * 0.46f, aoShade = 0.44f),
                        SculptedRing(ry * 0.34f, rx * 1.08f, rz * 1.04f, aoShade = 0.70f),
                        SculptedRing(ry * 0.76f, rx * 0.94f, rz * 0.96f, aoShade = 0.94f),
                        SculptedRing(ry * 1.14f, rx * 0.48f, rz * 0.48f, aoShade = 1.06f),
                        SculptedRing(ry * 1.38f, rx * 0.06f, rz * 0.06f, aoShade = 1.10f)
                    ),
                    sides = 12, uvTileU = 3.2f, uvTileV = 2.6f,
                    radialOffsetFn = { rIdx, theta ->
                        val lobe = sin(theta * 5f + ph) * 0.28f + cos(theta * 3f - ph * 0.7f) * 0.16f +
                            sin(theta * 7f + ph * 1.3f) * 0.10f
                        val env = sin((rIdx / 4f) * PI.toFloat()).coerceAtLeast(0.28f)
                        lobe * env
                    }
                )
            }
        }
        return mb.buildVertexArray()
    }

    private fun buildGrassTuft(): FloatArray {
        // Lush 9-fan layered meadow grass tuft: tall swaying plumes, mid splayed fans & low dense base blades
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.62f, 0.59f, 0.45f, PbrMaterialBank.MAT_GRASS_BLADE)
        mb.addAlphaCard(0.00f, 0.66f, 0.00f, 2.48f, 1.44f, 0.18f, tiltRad = 0.20f)
        mb.addAlphaCard(0.00f, 0.62f, 0.00f, 2.42f, 1.36f, 0.18f + PI.toFloat() / 3f, tiltRad = -0.19f)
        mb.addAlphaCard(0.00f, 0.68f, 0.00f, 2.46f, 1.48f, 0.18f + 2f * PI.toFloat() / 3f, tiltRad = 0.17f)
        mb.setMaterial(0.68f, 0.64f, 0.47f, PbrMaterialBank.MAT_GRASS_BLADE)
        mb.addAlphaCard(0.30f, 0.50f, 0.18f, 2.02f, 1.10f, 0.72f, tiltRad = 0.34f)
        mb.addAlphaCard(-0.28f, 0.48f, 0.20f, 1.96f, 1.04f, 1.88f, tiltRad = -0.32f)
        mb.addAlphaCard(0.05f, 0.52f, -0.32f, 2.08f, 1.14f, 2.65f, tiltRad = 0.30f)
        mb.setMaterial(0.54f, 0.52f, 0.40f, PbrMaterialBank.MAT_GRASS_BLADE)
        mb.addAlphaCard(-0.34f, 0.34f, -0.24f, 1.72f, 0.76f, 0.45f, tiltRad = -0.44f)
        mb.addAlphaCard(0.36f, 0.32f, -0.20f, 1.68f, 0.74f, 2.15f, tiltRad = 0.46f)
        mb.addAlphaCard(0.02f, 0.30f, 0.36f, 1.78f, 0.72f, 3.02f, tiltRad = 0.42f)
        return mb.buildVertexArray()
    }

    private fun buildBoulder(): FloatArray {
        val mb = SculptMeshBuilder()
        // Angular fractured limestone outcrop with stepped rock ledges & crisp cleaved ridge planes
        mb.setMaterial(0.76f, 0.76f, 0.73f, PbrMaterialBank.MAT_ROCK_SAND)
        mb.addSculptedLoft(
            cx = 0f, cy = -0.09f, cz = 0f,
            rings = listOf(
                SculptedRing(0.00f, 1.30f, 1.08f, aoShade = 0.56f),
                SculptedRing(0.30f, 1.18f, 0.96f, offsetZ = 0.06f, aoShade = 0.76f),
                SculptedRing(0.56f, 0.96f, 0.82f, offsetY = 0.08f, offsetZ = -0.02f, aoShade = 0.88f),
                SculptedRing(0.84f, 0.72f, 0.58f, offsetY = 0.06f, offsetZ = -0.06f, aoShade = 0.96f),
                SculptedRing(1.12f, 0.28f, 0.22f, offsetY = 0.04f, offsetZ = -0.08f, aoShade = 1.04f)
            ),
            sides = 9, uvTileU = 2.6f, uvTileV = 2.2f,
            radialOffsetFn = { i, theta ->
                val crag = (abs(cos(theta * 3f + 0.35f)) - 0.42f) * 0.34f + sin(theta * 5f - i * 0.7f) * 0.14f
                crag * (1f - i * 0.10f)
            }
        )
        // Secondary cleaved slate shard jutting asymmetrically
        mb.setMaterial(0.56f, 0.59f, 0.63f, PbrMaterialBank.MAT_ROCK_SAND)
        mb.addSculptedLoft(
            cx = 0.76f, cy = -0.06f, cz = 0.44f,
            rings = listOf(
                SculptedRing(0.00f, 0.70f, 0.58f, aoShade = 0.60f),
                SculptedRing(0.34f, 0.54f, 0.44f, offsetY = 0.06f, aoShade = 0.86f),
                SculptedRing(0.64f, 0.14f, 0.12f, offsetY = 0.10f, aoShade = 1.02f)
            ),
            sides = 7, uvTileU = 1.8f,
            radialOffsetFn = { _, theta -> (abs(sin(theta * 4f + 0.2f)) - 0.48f) * 0.26f }
        )
        // Low moss-flecked companion stones
        mb.setMaterial(0.70f, 0.74f, 0.64f, PbrMaterialBank.MAT_ROCK_SAND)
        mb.addSculptedLoft(
            cx = -0.66f, cy = -0.06f, cz = -0.38f,
            rings = listOf(
                SculptedRing(0.00f, 0.52f, 0.44f, aoShade = 0.64f),
                SculptedRing(0.30f, 0.30f, 0.24f, aoShade = 0.96f)
            ),
            sides = 7,
            radialOffsetFn = { _, theta -> cos(theta * 3f) * 0.16f }
        )
        mb.setMaterial(0.64f, 0.63f, 0.58f, PbrMaterialBank.MAT_ROCK_SAND)
        mb.addSculptedLoft(
            cx = -0.18f, cy = -0.05f, cz = 0.86f,
            rings = listOf(
                SculptedRing(0.00f, 0.34f, 0.28f, aoShade = 0.68f),
                SculptedRing(0.20f, 0.16f, 0.14f, aoShade = 0.96f)
            ),
            sides = 6,
            radialOffsetFn = { _, theta -> sin(theta * 3f + 0.6f) * 0.10f }
        )
        // Mossy crown cap shelf & sharp flanking scree shard
        mb.setMaterial(0.50f, 0.64f, 0.36f, PbrMaterialBank.MAT_GRASS)
        mb.addSculptedLoft(
            cx = -0.04f, cy = 0.78f, cz = -0.08f,
            rings = listOf(
                SculptedRing(0.00f, 0.52f, 0.42f, aoShade = 0.78f),
                SculptedRing(0.14f, 0.24f, 0.18f, aoShade = 1.02f)
            ),
            sides = 7,
            radialOffsetFn = { _, theta -> cos(theta * 4f + 0.5f) * 0.12f }
        )
        mb.setMaterial(0.60f, 0.59f, 0.56f, PbrMaterialBank.MAT_ROCK_SAND)
        mb.addSculptedLoft(
            cx = 0.42f, cy = -0.04f, cz = -0.82f,
            rings = listOf(
                SculptedRing(0.00f, 0.40f, 0.32f, aoShade = 0.62f),
                SculptedRing(0.24f, 0.22f, 0.18f, aoShade = 0.92f),
                SculptedRing(0.42f, 0.06f, 0.05f, aoShade = 1.00f)
            ),
            sides = 6
        )
        return mb.buildVertexArray()
    }

    private fun buildSiegeWall(): FloatArray {
        val mb = SculptMeshBuilder()
        // Heavy battered stone curtain wall base plinth
        mb.setMaterial(0.64f, 0.63f, 0.60f, PbrMaterialBank.MAT_STONE)
        mb.addBox(0f, 4.5f, 0f, 26f, 4.5f, 11.2f, topScaleX = 1.0f, topScaleZ = 0.86f, uvScale = 4f)
        // Main weathered ashlar curtain wall body
        mb.setMaterial(0.78f, 0.77f, 0.74f, PbrMaterialBank.MAT_STONE)
        mb.addBox(0f, 19.2f, 0f, 26f, 10.6f, 9.2f, topScaleX = 1.0f, topScaleZ = 0.94f, uvScale = 5f)
        // Corbelled machicolation ledge & stone parapet band
        mb.setMaterial(0.68f, 0.67f, 0.64f, PbrMaterialBank.MAT_STONE)
        mb.addBox(0f, 30.2f, 0.8f, 26.2f, 1.3f, 9.6f, uvScale = 4f)
        // Projecting corbel brackets along outer face
        for (xOff in listOf(-21f, -14f, -7f, 0f, 7f, 14f, 21f)) {
            mb.addBox(xOff, 28.4f, 9.5f, 0.95f, 1.4f, 1.1f, topScaleZ = 1.35f, uvScale = 1f)
        }
        // Crenellated merlons with sloped stone capstones & mounted defensive iron shields
        for (xOff in listOf(-21.5f, -13f, -4.5f, 4.5f, 13f, 21.5f)) {
            mb.setMaterial(0.80f, 0.79f, 0.75f, PbrMaterialBank.MAT_STONE)
            mb.addBox(xOff, 33.4f, 8.8f, 3.0f, 2.7f, 1.5f, uvScale = 1.2f)
            mb.addBox(xOff, 36.2f, 8.8f, 3.25f, 0.4f, 1.7f, uvScale = 1f)
            // Mounted painted wooden pavise shield with iron boss
            mb.setMaterial(0.34f, 0.24f, 0.15f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addBox(xOff, 33.2f, 10.45f, 1.25f, 1.55f, 0.18f, topScaleX = 0.86f)
            mb.setMaterial(0.68f, 0.70f, 0.74f, PbrMaterialBank.MAT_STEEL)
            mb.addEllipsoid(xOff, 33.2f, 10.65f, 0.38f, 0.38f, 0.16f, stacks = 4, slices = 8)
        }
        // Deep chamfered stone buttresses with sloped capstones & recessed arrow slits
        mb.setMaterial(0.68f, 0.66f, 0.63f, PbrMaterialBank.MAT_STONE)
        for (bx in listOf(-17f, 0f, 17f)) {
            mb.addBox(bx, 14.5f, 9.5f, 2.3f, 14.5f, 1.6f, topScaleZ = 0.55f, uvScale = 2f)
            mb.addBox(bx, 29.1f, 9.4f, 2.55f, 0.55f, 1.2f, topScaleZ = 0.65f, uvScale = 1f)
        }
        // Carved lower ashlar plinth molding band
        mb.setMaterial(0.58f, 0.57f, 0.54f, PbrMaterialBank.MAT_STONE)
        mb.addBox(0f, 9.1f, 9.6f, 26.2f, 0.65f, 0.75f, uvScale = 4f)
        mb.setMaterial(0.14f, 0.14f, 0.16f, PbrMaterialBank.MAT_DARK_IRON)
        for (sx in listOf(-8.5f, 8.5f)) {
            mb.addBox(sx, 20.5f, 9.1f, 0.42f, 2.2f, 0.25f)
            mb.addBox(sx, 20.5f, 9.25f, 0.86f, 0.22f, 0.16f) // Cross-slit bar
        }
        // Parapet iron torch brackets & warm ember sconces flanking wall bays
        for (tx in listOf(-13f, 0f, 13f)) {
            mb.setMaterial(0.18f, 0.18f, 0.20f, PbrMaterialBank.MAT_DARK_IRON)
            mb.addBox(tx, 31.8f, 10.6f, 0.30f, 1.35f, 0.30f)
            mb.addBox(tx, 33.1f, 10.6f, 0.52f, 0.22f, 0.52f)
            mb.setMaterial(0.95f, 0.54f, 0.16f, PbrMaterialBank.MAT_GOLD)
            mb.addEllipsoid(tx, 33.55f, 10.6f, 0.36f, 0.44f, 0.36f, stacks = 4, slices = 6)
        }
        // Rich oak hoarding walkway, balustrade posts & angled timber support braces behind parapet
        mb.setMaterial(0.42f, 0.28f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addBox(0f, 28.5f, -7.2f, 25.6f, 0.95f, 3.8f, uvScale = 3.5f)
        mb.addBox(0f, 32.0f, -10.5f, 25.6f, 0.55f, 0.55f, uvScale = 2.5f)
        mb.addBox(0f, 30.4f, -10.5f, 25.6f, 0.40f, 0.40f, uvScale = 2.5f)
        for (xOff in listOf(-18f, -6f, 6f, 18f)) {
            mb.addBox(xOff, 24.5f, -8.4f, 0.6f, 4.2f, 0.6f, uvScale = 1.5f)
            mb.addBox(xOff, 30.8f, -10.5f, 0.42f, 1.8f, 0.42f, uvScale = 1f)
            mb.addSlantedPlate(xOff, 26.2f, -7.8f, 0.42f, 2.4f, 0.42f, rollXRad = -0.58f)
        }
        return mb.buildVertexArray()
    }

    private fun buildSiegeCornerTower(): FloatArray {
        val mb = SculptMeshBuilder()
        // Heavy flared cylindrical bastion plinth + ashlar drum tower
        mb.setMaterial(0.64f, 0.63f, 0.60f, PbrMaterialBank.MAT_STONE)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                LoftRing(0f, 15.2f, 15.2f),
                LoftRing(8f, 12.6f, 12.6f)
            ),
            sides = 18, uvTileU = 5f, uvTileV = 1.5f
        )
        mb.setMaterial(0.78f, 0.77f, 0.74f, PbrMaterialBank.MAT_STONE)
        mb.addSmoothLoft(
            cx = 0f, cy = 8f, cz = 0f,
            rings = listOf(
                LoftRing(0f, 12.6f, 12.6f),
                LoftRing(28f, 11.9f, 11.9f),
                LoftRing(30f, 13.0f, 13.0f)
            ),
            sides = 18, uvTileU = 5f, uvTileV = 3.5f
        )
        // Recessed arrow slits facing outward
        mb.setMaterial(0.14f, 0.14f, 0.16f, PbrMaterialBank.MAT_DARK_IRON)
        for (k in 0 until 6) {
            val a = k * (2f * PI.toFloat() / 6f)
            mb.addSlantedPlate(cos(a) * 12.1f, 22f, sin(a) * 12.1f, 0.48f, 2.5f, 0.35f, yawYRad = -a + PI.toFloat() * 0.5f)
        }
        // Iconic overhanging timber-framed turret hoarding gallery (AoE4/Bannerlord style!)
        mb.setMaterial(0.40f, 0.27f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 38f, cz = 0f,
            rings = listOf(
                LoftRing(0f, 14.2f, 14.2f),
                LoftRing(9.5f, 14.6f, 14.6f)
            ),
            sides = 12, uvTileU = 6f, uvTileV = 1.8f
        )
        // Dark timber corner braces & shuttered arrow windows
        mb.setMaterial(0.24f, 0.16f, 0.10f, PbrMaterialBank.MAT_WOOD_LEATHER)
        for (k in 0 until 12) {
            val a = k * (2f * PI.toFloat() / 12f)
            mb.addSlantedPlate(cos(a) * 14.3f, 42.8f, sin(a) * 14.3f, 0.52f, 4.9f, 0.55f, yawYRad = -a + PI.toFloat() * 0.5f)
            mb.addSlantedPlate(cos(a + 0.26f) * 14.2f, 43.2f, sin(a + 0.26f) * 14.2f, 1.15f, 1.45f, 0.4f, yawYRad = -(a + 0.26f) + PI.toFloat() * 0.5f)
        }
        // Tall conical terracotta/copper shingle spire roof with timber finial
        mb.setMaterial(0.88f, 0.72f, 0.56f, PbrMaterialBank.MAT_ROOF_SHINGLE)
        mb.addSmoothLoft(
            cx = 0f, cy = 47.4f, cz = 0f,
            rings = listOf(
                LoftRing(0f, 16.0f, 16.0f),
                LoftRing(4.5f, 12.2f, 12.2f),
                LoftRing(14.0f, 5.4f, 5.4f),
                LoftRing(20.5f, 0.45f, 0.45f)
            ),
            sides = 12, uvTileU = 6f, uvTileV = 3f
        )
        mb.setMaterial(0.82f, 0.68f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addEllipsoid(0f, 67.6f, 0f, 1.05f, 0.95f, 1.05f, stacks = 6, slices = 10)
        mb.addSmoothLoft(
            cx = 0f, cy = 68.0f, cz = 0f,
            rings = listOf(LoftRing(0f, 0.52f, 0.52f), LoftRing(4.2f, 0.08f, 0.08f)),
            sides = 8
        )
        // Gilded swallowtail weather-vane pennant at turret spire apex
        mb.addBox(1.8f, 70.6f, 0f, 1.8f, 0.65f, 0.14f, topScaleX = 0.6f)
        // Dormer turret lookout gables around the lower spire roof
        mb.setMaterial(0.42f, 0.28f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
        for (k in 0 until 4) {
            val a = k * (PI.toFloat() * 0.5f) + 0.39f
            mb.addSlantedPlate(cos(a) * 10.6f, 52.8f, sin(a) * 10.6f, 1.8f, 2.1f, 2.4f, yawYRad = -a + PI.toFloat() * 0.5f)
            mb.setMaterial(0.92f, 0.62f, 0.24f, PbrMaterialBank.MAT_GOLD)
            mb.addSlantedPlate(cos(a) * 12.6f, 52.5f, sin(a) * 12.6f, 0.85f, 1.15f, 0.22f, yawYRad = -a + PI.toFloat() * 0.5f)
            mb.setMaterial(0.42f, 0.28f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
        }
        // Carved stone string-course belt molding & hoarding corbel brackets
        mb.setMaterial(0.62f, 0.61f, 0.58f, PbrMaterialBank.MAT_STONE)
        mb.addSmoothLoft(
            cx = 0f, cy = 17.5f, cz = 0f,
            rings = listOf(LoftRing(0f, 13.0f, 13.0f), LoftRing(1.1f, 13.0f, 13.0f)),
            sides = 18, uvTileU = 5f
        )
        mb.addSmoothLoft(
            cx = 0f, cy = 28.2f, cz = 0f,
            rings = listOf(LoftRing(0f, 12.9f, 12.9f), LoftRing(0.95f, 12.9f, 12.9f)),
            sides = 18, uvTileU = 5f
        )
        for (k in 0 until 12) {
            val a = k * (2f * PI.toFloat() / 12f)
            mb.addSlantedPlate(cos(a) * 13.2f, 36.8f, sin(a) * 13.2f, 0.72f, 1.45f, 0.95f, yawYRad = -a + PI.toFloat() * 0.5f)
        }
        // Flanking wrought-iron fire braziers glowing around the stone hoarding collar
        for (k in 0 until 4) {
            val a = k * (PI.toFloat() * 0.5f)
            val bx = cos(a) * 14.8f
            val bz = sin(a) * 14.8f
            mb.setMaterial(0.18f, 0.19f, 0.22f, PbrMaterialBank.MAT_DARK_IRON)
            mb.addBox(bx, 38.2f, bz, 0.65f, 1.1f, 0.65f)
            mb.setMaterial(0.98f, 0.60f, 0.18f, PbrMaterialBank.MAT_GOLD)
            mb.addEllipsoid(bx, 39.8f, bz, 0.72f, 0.75f, 0.72f, stacks = 4, slices = 8)
        }
        return mb.buildVertexArray()
    }

    private fun buildSiegeGate(broken: Boolean): FloatArray {
        val mb = SculptMeshBuilder()

        // Grand Twin Drum Gatehouse Towers with battered plinths, timber hoardings & conical shingle spires
        for (tx in listOf(-24f, 24f)) {
            mb.setMaterial(0.64f, 0.63f, 0.60f, PbrMaterialBank.MAT_STONE)
            mb.addSmoothLoft(
                cx = tx, cy = 0f, cz = 4f,
                rings = listOf(LoftRing(0f, 15.8f, 15.8f), LoftRing(7.5f, 13.5f, 13.5f)),
                sides = 18, uvTileU = 5f, uvTileV = 1.5f
            )
            mb.setMaterial(0.78f, 0.77f, 0.74f, PbrMaterialBank.MAT_STONE)
            mb.addSmoothLoft(
                cx = tx, cy = 7.5f, cz = 4f,
                rings = listOf(
                    LoftRing(0f, 13.5f, 13.5f),
                    LoftRing(28.5f, 12.6f, 12.6f),
                    LoftRing(31f, 13.9f, 13.9f)
                ),
                sides = 18, uvTileU = 5f, uvTileV = 3.8f
            )
            // Overhanging timber hoarding collar
            mb.setMaterial(0.42f, 0.28f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addSmoothLoft(
                cx = tx, cy = 38.5f, cz = 4f,
                rings = listOf(LoftRing(0f, 15.0f, 15.0f), LoftRing(8.2f, 15.2f, 15.2f)),
                sides = 12, uvTileU = 6f, uvTileV = 1.6f
            )
            // Conical shingle turret spire
            mb.setMaterial(0.90f, 0.74f, 0.58f, PbrMaterialBank.MAT_ROOF_SHINGLE)
            mb.addSmoothLoft(
                cx = tx, cy = 46.6f, cz = 4f,
                rings = listOf(
                    LoftRing(0f, 16.4f, 16.4f),
                    LoftRing(5.5f, 12.0f, 12.0f),
                    LoftRing(14.5f, 4.8f, 4.8f),
                    LoftRing(20.0f, 0.4f, 0.4f)
                ),
                sides = 12, uvTileU = 6f, uvTileV = 3f
            )
            // Recessed arrow slits & stone machicolation corbel brackets on drum tower
            mb.setMaterial(0.14f, 0.14f, 0.16f, PbrMaterialBank.MAT_DARK_IRON)
            for (k in 0 until 4) {
                val a = k * (PI.toFloat() * 0.5f) + 0.4f
                mb.addSlantedPlate(tx + cos(a) * 12.9f, 22f, 4f + sin(a) * 12.9f, 0.50f, 2.7f, 0.35f, yawYRad = -a + PI.toFloat() * 0.5f)
            }
            mb.setMaterial(0.62f, 0.60f, 0.57f, PbrMaterialBank.MAT_STONE)
            for (k in 0 until 12) {
                val a = k * (2f * PI.toFloat() / 12f)
                mb.addSlantedPlate(tx + cos(a) * 13.8f, 37.6f, 4f + sin(a) * 13.8f, 0.72f, 1.4f, 0.95f, yawYRad = -a + PI.toFloat() * 0.5f)
            }
            // Gilded spire finial & fluttering swallowtail tower pennant
            mb.setMaterial(0.84f, 0.68f, 0.30f, PbrMaterialBank.MAT_GOLD)
            mb.addSmoothLoft(
                cx = tx, cy = 66.2f, cz = 4f,
                rings = listOf(LoftRing(0f, 0.55f, 0.55f), LoftRing(5.5f, 0.08f, 0.08f)),
                sides = 8
            )
            mb.setMaterial(0.82f, 0.20f, 0.18f, PbrMaterialBank.MAT_CLOTH)
            mb.addBox(tx + 2.8f, 70.0f, 4f, 2.8f, 1.1f, 0.16f, topScaleX = 0.35f)
        }

        // Tall Dominant Citadel Keep behind the gatehouse
        mb.setMaterial(0.66f, 0.65f, 0.62f, PbrMaterialBank.MAT_STONE)
        mb.addSmoothLoft(
            cx = -32f, cy = 0f, cz = -28f,
            rings = listOf(LoftRing(0f, 24.5f, 24.5f), LoftRing(12f, 21.5f, 21.5f)),
            sides = 20, uvTileU = 6f, uvTileV = 2f
        )
        mb.setMaterial(0.80f, 0.79f, 0.76f, PbrMaterialBank.MAT_STONE)
        mb.addSmoothLoft(
            cx = -32f, cy = 12f, cz = -28f,
            rings = listOf(
                LoftRing(0f, 21.5f, 21.5f),
                LoftRing(40f, 20.4f, 20.4f),
                LoftRing(44f, 22.0f, 22.0f)
            ),
            sides = 20, uvTileU = 6f, uvTileV = 4.5f
        )
        for (k in 0 until 12) {
            val a = k * (2f * PI.toFloat() / 12f)
            mb.addBox(-32f + cos(a) * 20.4f, 58.6f, -28f + sin(a) * 20.4f, 2.7f, 2.6f, 2.7f, uvScale = 1f)
        }
        mb.setMaterial(0.86f, 0.70f, 0.54f, PbrMaterialBank.MAT_ROOF_SHINGLE)
        mb.addSmoothLoft(
            cx = -32f, cy = 56f, cz = -28f,
            rings = listOf(
                LoftRing(0f, 18.5f, 18.5f),
                LoftRing(14f, 8.5f, 8.5f),
                LoftRing(26f, 0.5f, 0.5f)
            ),
            sides = 16, uvTileU = 6f, uvTileV = 3f
        )
        // Dominant citadel keep spire pole & royal crimson pennant
        mb.setMaterial(0.86f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addEllipsoid(-32f, 82.2f, -28f, 1.2f, 1.0f, 1.2f, stacks = 5, slices = 8)
        mb.addSmoothLoft(
            cx = -32f, cy = 82.4f, cz = -28f,
            rings = listOf(LoftRing(0f, 0.56f, 0.56f), LoftRing(7.8f, 0.10f, 0.10f)),
            sides = 8
        )
        mb.setMaterial(0.84f, 0.20f, 0.18f, PbrMaterialBank.MAT_CLOTH)
        mb.addBox(-28.4f, 88.0f, -28f, 3.6f, 1.45f, 0.18f, topScaleX = 0.35f)

        // Gatehouse archway bridge, carved radial voussoir arch ring & upper machicolated battlements
        mb.setMaterial(0.78f, 0.77f, 0.74f, PbrMaterialBank.MAT_STONE)
        mb.addBox(0f, 34.5f, 3f, 16.5f, 6.8f, 11.8f, uvScale = 3.5f)
        for (xOff in listOf(-10f, -3.5f, 3.5f, 10f)) {
            mb.addBox(xOff, 42.8f, 13.4f, 2.4f, 2.4f, 1.5f, uvScale = 1f)
        }
        // Carved arch voussoirs framing the gate portal
        mb.setMaterial(0.68f, 0.66f, 0.62f, PbrMaterialBank.MAT_STONE)
        for (i in 0..8) {
            val ang = PI.toFloat() * (i / 8f)
            val vx = cos(ang) * 12.8f
            val vy = 16.5f + sin(ang) * 12.2f
            mb.addSlantedPlate(vx, vy, 5.2f, 1.85f, 1.95f, 1.8f, rollXRad = 0f, yawYRad = 0f)
        }
        // Flanking wrought-iron gatehouse lantern sconces with warm amber globes
        for (tx in listOf(-14.6f, 14.6f)) {
            mb.setMaterial(0.18f, 0.18f, 0.20f, PbrMaterialBank.MAT_DARK_IRON)
            mb.addBox(tx, 19.5f, 12.2f, 0.55f, 1.8f, 0.55f)
            mb.setMaterial(0.98f, 0.64f, 0.22f, PbrMaterialBank.MAT_GOLD)
            mb.addEllipsoid(tx, 21.8f, 12.2f, 0.78f, 0.92f, 0.78f, stacks = 4, slices = 8)
        }
        // Warm glowing arched upper keep windows
        mb.setMaterial(0.94f, 0.66f, 0.28f, PbrMaterialBank.MAT_GOLD)
        for (k in 0 until 4) {
            val a = k * (PI.toFloat() * 0.5f) + 0.55f
            mb.addSlantedPlate(-32f + cos(a) * 21.0f, 38f, -28f + sin(a) * 21.0f, 1.25f, 2.4f, 0.35f, yawYRad = -a + PI.toFloat() * 0.5f)
        }
        // Dark interior archway depth frame
        mb.setMaterial(0.14f, 0.12f, 0.12f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addBox(0f, 14f, -1.5f, 12.2f, 13.8f, 1.5f)

        if (!broken) {
            mb.setMaterial(0.34f, 0.22f, 0.12f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addBox(0f, 14f, 1.2f, 13.8f, 13.8f, 2.2f, uvScale = 2.5f)
            mb.setMaterial(0.56f, 0.60f, 0.66f, PbrMaterialBank.MAT_DARK_IRON)
            // Iron portcullis grid, sharp bottom teeth & forged brass door knockers
            for (yBar in listOf(6f, 13f, 20f, 26f)) {
                mb.addBox(0f, yBar, 3.5f, 13.6f, 0.8f, 0.45f)
            }
            for (xBar in listOf(-9.5f, -4.8f, 0f, 4.8f, 9.5f)) {
                mb.addBox(xBar, 14f, 3.5f, 0.55f, 13.5f, 0.45f)
                mb.addBox(xBar, 1.4f, 3.5f, 0.52f, 1.4f, 0.42f, topScaleX = 0.2f, topScaleZ = 0.2f)
            }
            mb.setMaterial(0.84f, 0.68f, 0.30f, PbrMaterialBank.MAT_GOLD)
            for (kx in listOf(-3.2f, 3.2f)) {
                mb.addEllipsoid(kx, 10.5f, 4.0f, 0.72f, 0.72f, 0.35f, stacks = 4, slices = 8)
            }
            // Forged iron studs across the reinforced oak gate leaves
            mb.setMaterial(0.32f, 0.34f, 0.38f, PbrMaterialBank.MAT_DARK_IRON)
            for (sx in listOf(-11.5f, -7.2f, -2.5f, 2.5f, 7.2f, 11.5f)) {
                for (sy in listOf(4.2f, 17.0f, 23.8f)) {
                    mb.addEllipsoid(sx, sy, 3.65f, 0.42f, 0.42f, 0.25f, stacks = 3, slices = 6)
                }
            }
        } else {
            mb.setMaterial(0.30f, 0.19f, 0.11f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addBox(-11.2f, 13f, -2f, 3.2f, 13f, 2.0f)
            mb.addBox( 11.2f, 13f, -2f, 3.2f, 13f, 2.0f)
            // Splintered fallen oak timbers & twisted iron bars scattered through the breach
            mb.addSlantedPlate(-4.5f, 1.2f, 5.5f, 4.2f, 0.8f, 1.0f, yawYRad = 0.42f, rollXRad = 0.15f)
            mb.addSlantedPlate( 3.8f, 1.0f, 3.2f, 3.8f, 0.7f, 0.9f, yawYRad = -0.55f, rollXRad = -0.12f)
            mb.setMaterial(0.42f, 0.44f, 0.48f, PbrMaterialBank.MAT_DARK_IRON)
            mb.addSlantedPlate(-1.8f, 1.5f, 7.2f, 0.45f, 3.4f, 0.45f, yawYRad = 0.3f, rollXRad = 1.1f)
            mb.addSlantedPlate( 5.4f, 1.3f, 6.4f, 0.45f, 3.0f, 0.45f, yawYRad = -0.6f, rollXRad = 1.25f)
        }
        return mb.buildVertexArray()
    }

    private fun buildSiegeTower(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.38f, 0.26f, 0.15f, PbrMaterialBank.MAT_WOOD_LEATHER)
        // Heavy timber chassis + plank-sheathed tower hull + corner upright posts
        mb.addBox(0f, 2.2f, 0f, 8.8f, 2.2f, 10.4f, uvScale = 2f)
        mb.addBox(0f, 21f, 0f, 7.6f, 18.5f, 8.2f, topScaleX = 0.84f, topScaleZ = 0.84f, uvScale = 4f)
        for ((bx, bz) in listOf(-7.8f to -8.4f, 7.8f to -8.4f, -7.8f to 8.4f, 7.8f to 8.4f)) {
            mb.addBox(bx, 22f, bz, 1.05f, 22f, 1.05f, uvScale = 2f)
        }
        // Darkened fire-resistant wet rawhide armor hides draped along the assault front
        mb.setMaterial(0.28f, 0.20f, 0.14f, PbrMaterialBank.MAT_LEATHER)
        mb.addBox(0f, 19.5f, -7.9f, 6.8f, 14.5f, 0.45f, topScaleX = 0.86f, uvScale = 3f)
        // Angled structural timber X-bracing framing both flanks
        mb.setMaterial(0.30f, 0.20f, 0.12f, PbrMaterialBank.MAT_WOOD_LEATHER)
        for (sx in listOf(-7.6f, 7.6f)) {
            for (tier in listOf(12f, 26f)) {
                mb.addSlantedPlate(sx, tier, 0f, 0.42f, 8.2f, 0.55f, rollXRad = 0.65f)
                mb.addSlantedPlate(sx, tier, 0f, 0.42f, 8.2f, 0.55f, rollXRad = -0.65f)
            }
        }
        // Top boarding gallery crenellations & raised hinged assault drawbridge ramp with grappling hooks
        mb.setMaterial(0.38f, 0.26f, 0.15f, PbrMaterialBank.MAT_WOOD_LEATHER)
        for (px in listOf(-5.6f, -1.9f, 1.9f, 5.6f)) {
            mb.addBox(px, 41.2f, 6.2f, 1.25f, 2.8f, 0.55f)
        }
        mb.addSlantedPlate(0f, 41.5f, -7.9f, 6.2f, 6.8f, 0.55f, rollXRad = -0.18f)
        mb.setMaterial(0.48f, 0.50f, 0.54f, PbrMaterialBank.MAT_DARK_IRON)
        for (hx in listOf(-4.5f, 4.5f)) {
            mb.addBox(hx, 47.2f, -9.2f, 0.45f, 1.6f, 0.85f)
            // Twin iron windlass hoisting chains connecting boarding bridge to turret gallery
            mb.addSlantedPlate(hx * 1.18f, 42.6f, -4.6f, 0.16f, 4.6f, 0.16f, rollXRad = 0.68f)
        }
        // Top boarding gallery brazier sconces glowing amber for night/dawn sieges
        for (bx in listOf(-6.4f, 6.4f)) {
            mb.setMaterial(0.18f, 0.19f, 0.22f, PbrMaterialBank.MAT_DARK_IRON)
            mb.addBox(bx, 41.2f, -6.4f, 0.55f, 1.6f, 0.55f)
            mb.setMaterial(0.98f, 0.60f, 0.18f, PbrMaterialBank.MAT_GOLD)
            mb.addEllipsoid(bx, 43.2f, -6.4f, 0.68f, 0.68f, 0.68f, stacks = 4, slices = 8)
        }
        // Rear assault ladder rails & horizontal wooden rungs
        mb.setMaterial(0.30f, 0.20f, 0.12f, PbrMaterialBank.MAT_WOOD_LEATHER)
        for (lx in listOf(-2.2f, 2.2f)) {
            mb.addBox(lx, 20.5f, 8.6f, 0.28f, 19.5f, 0.28f)
        }
        for (ry in 5..37 step 4) {
            mb.addBox(0f, ry.toFloat(), 8.75f, 2.2f, 0.20f, 0.20f)
        }
        // Forged iron corner straps
        mb.setMaterial(0.48f, 0.50f, 0.54f, PbrMaterialBank.MAT_DARK_IRON)
        for (hy in listOf(10f, 20f, 30f)) {
            mb.addBox(0f, hy, 8.0f - (hy - 10f) * 0.04f, 7.8f - (hy - 10f) * 0.04f, 0.55f, 0.32f)
            mb.addBox(0f, hy, -8.1f + (hy - 10f) * 0.04f, 7.8f - (hy - 10f) * 0.04f, 0.55f, 0.32f)
        }
        // Heavy iron-banded spoked siege wheels + cross-spokes + axles
        for ((wx, wz) in listOf(-9.0f to -6.5f, 9.0f to -6.5f, -9.0f to 6.5f, 9.0f to 6.5f)) {
            mb.setMaterial(0.26f, 0.17f, 0.10f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addSmoothLoft(
                cx = wx, cy = 2.7f, cz = wz,
                rings = listOf(LoftRing(-0.95f, 2.65f, 2.65f), LoftRing(0.95f, 2.65f, 2.65f)),
                sides = 14, axisAlongX = true
            )
            mb.setMaterial(0.38f, 0.40f, 0.44f, PbrMaterialBank.MAT_DARK_IRON)
            mb.addSmoothLoft(
                cx = wx, cy = 2.7f, cz = wz,
                rings = listOf(LoftRing(-1.02f, 2.78f, 2.78f), LoftRing(1.02f, 2.78f, 2.78f)),
                sides = 14, axisAlongX = true
            )
            mb.addEllipsoid(wx + if (wx > 0f) 1.0f else -1.0f, 2.7f, wz, 0.55f, 0.65f, 0.65f, stacks = 4, slices = 8)
            mb.setMaterial(0.34f, 0.22f, 0.13f, PbrMaterialBank.MAT_WOOD_LEATHER)
            val faceX = wx + if (wx > 0f) 0.98f else -0.98f
            mb.addBox(faceX, 2.7f, wz, 0.12f, 2.4f, 0.26f)
            mb.addBox(faceX, 2.7f, wz, 0.12f, 0.26f, 2.4f)
        }
        return mb.buildVertexArray()
    }

    private fun buildBatteringRam(): FloatArray {
        val mb = SculptMeshBuilder()
        // Sloped shingled timber penthouse roof with heavy ridge beam
        mb.setMaterial(0.46f, 0.30f, 0.18f, PbrMaterialBank.MAT_ROOF_SHINGLE)
        mb.addBox(0f, 10.7f, 0f, 7.6f, 2.5f, 11.4f, topScaleX = 0.24f, uvScale = 3.5f)
        mb.setMaterial(0.30f, 0.20f, 0.12f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addBox(0f, 13.3f, 0f, 0.72f, 0.58f, 11.8f)
        // Draped fire-resistant wet leather roof hides & forged iron ridge spikes
        mb.setMaterial(0.28f, 0.20f, 0.14f, PbrMaterialBank.MAT_LEATHER)
        mb.addBox(0f, 11.4f, 0f, 6.2f, 1.5f, 9.8f, topScaleX = 0.34f, uvScale = 2.5f)
        mb.setMaterial(0.38f, 0.40f, 0.44f, PbrMaterialBank.MAT_DARK_IRON)
        for (sz in listOf(-9.0f, -3.0f, 3.0f, 9.0f)) {
            mb.addBox(0f, 14.3f, sz, 0.28f, 0.72f, 0.28f, topScaleX = 0.18f, topScaleZ = 0.18f)
        }
        // Four corner timber legs + protective plank side skirts
        mb.setMaterial(0.30f, 0.20f, 0.12f, PbrMaterialBank.MAT_WOOD_LEATHER)
        for ((lx, lz) in listOf(-6.2f to -8.5f, 6.2f to -8.5f, -6.2f to 8.5f, 6.2f to 8.5f)) {
            mb.addBox(lx, 5.2f, lz, 0.92f, 5.2f, 0.92f)
        }
        mb.addBox(-6.4f, 6.2f, 0f, 0.42f, 2.4f, 9.0f, uvScale = 2.5f)
        mb.addBox( 6.4f, 6.2f, 0f, 0.42f, 2.4f, 9.0f, uvScale = 2.5f)
        // Twin heavy iron suspension chains hanging the oak ram beam
        mb.setMaterial(0.42f, 0.44f, 0.48f, PbrMaterialBank.MAT_DARK_IRON)
        for (cz in listOf(-5.5f, 5.5f)) {
            mb.addBox(-1.1f, 8.2f, cz, 0.22f, 2.4f, 0.22f)
            mb.addBox( 1.1f, 8.2f, cz, 0.22f, 2.4f, 0.22f)
        }
        // Suspended heavy oak ram beam with iron reinforcing bands
        mb.setMaterial(0.36f, 0.24f, 0.14f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 5.4f, cz = 0f,
            rings = listOf(
                LoftRing(-11.5f, 1.15f, 1.15f),
                LoftRing( 10.5f, 1.25f, 1.25f)
            ),
            sides = 12, axisAlongX = false
        )
        // Forged iron ram head collar, golden brow crest & sculpted flared ram horns
        mb.setMaterial(0.72f, 0.75f, 0.79f, PbrMaterialBank.MAT_STEEL)
        mb.addBox(0f, 5.4f, -11.5f, 1.5f, 1.48f, 2.0f, topScaleX = 0.78f, topScaleZ = 0.86f)
        mb.addSmoothLoft(
            cx = 0f, cy = 5.4f, cz = -7.8f,
            rings = listOf(LoftRing(-0.4f, 1.32f, 1.32f), LoftRing(0.4f, 1.32f, 1.32f)),
            sides = 12, axisAlongX = false
        )
        mb.setMaterial(0.88f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addBox(0f, 6.42f, -11.4f, 1.12f, 0.24f, 1.5f, topScaleX = 0.78f)
        for (side in listOf(-1f, 1f)) {
            mb.addEllipsoid(side * 1.45f, 5.8f, -10.8f, 0.65f, 0.55f, 0.95f, stacks = 4, slices = 8)
            mb.addEllipsoid(side * 0.78f, 5.6f, -13.1f, 0.26f, 0.26f, 0.22f, stacks = 3, slices = 6)
        }
        // Iron-rimmed heavy wooden carriage wheels with cross-spokes & axle hub caps
        for ((wx, wz) in listOf(-7.2f to -6.5f, 7.2f to -6.5f, -7.2f to 6.5f, 7.2f to 6.5f)) {
            mb.setMaterial(0.28f, 0.18f, 0.11f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addSmoothLoft(
                cx = wx, cy = 2.0f, cz = wz,
                rings = listOf(LoftRing(-0.65f, 1.95f, 1.95f), LoftRing(0.65f, 1.95f, 1.95f)),
                sides = 12, axisAlongX = true
            )
            mb.setMaterial(0.38f, 0.40f, 0.44f, PbrMaterialBank.MAT_DARK_IRON)
            mb.addSmoothLoft(
                cx = wx, cy = 2.0f, cz = wz,
                rings = listOf(LoftRing(-0.70f, 2.06f, 2.06f), LoftRing(0.70f, 2.06f, 2.06f)),
                sides = 12, axisAlongX = true
            )
            val faceX = wx + if (wx > 0f) 0.70f else -0.70f
            mb.addEllipsoid(faceX, 2.0f, wz, 0.36f, 0.42f, 0.42f, stacks = 3, slices = 8)
            mb.setMaterial(0.34f, 0.22f, 0.13f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addBox(faceX, 2.0f, wz, 0.10f, 1.75f, 0.22f)
            mb.addBox(faceX, 2.0f, wz, 0.10f, 0.22f, 1.75f)
        }
        return mb.buildVertexArray()
    }

    private fun buildLongSiegeBanner(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.40f, 0.26f, 0.14f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(-3.05f, 0.30f, 0.30f), LoftRing(3.05f, 0.30f, 0.30f)),
            sides = 10, axisAlongX = true
        )
        // Gilded crossbar finials, hanging brass rings & central spear crest
        mb.setMaterial(0.90f, 0.74f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addEllipsoid(-3.18f, 0f, 0f, 0.50f, 0.46f, 0.46f, stacks = 5, slices = 10)
        mb.addEllipsoid( 3.18f, 0f, 0f, 0.50f, 0.46f, 0.46f, stacks = 5, slices = 10)
        for (rx in listOf(-2.2f, -1.1f, 0f, 1.1f, 2.2f)) {
            mb.addEllipsoid(rx, -0.30f, 0f, 0.24f, 0.32f, 0.20f, stacks = 3, slices = 6)
        }
        mb.addDiamondBlade(0f, 0.55f, 0f, 0.42f, 0.14f, 0.14f, 1.55f, 0.58f)

        // Subdivided 12-row x 6-col double-sided royal tapestry cloth so wind ripples bend silky smooth
        val rows = 12
        val cols = 6
        val halfW = 2.48f
        val bodyH = 16.8f
        fun zDrape(u: Float, v: Float): Float {
            return sin(v * PI.toFloat() * 1.4f) * 0.26f * v + cos(u * PI.toFloat() * 2f) * 0.08f * v
        }
        mb.setMaterial(0.95f, 0.92f, 0.88f, PbrMaterialBank.MAT_CLOTH)
        for (r in 0 until rows) {
            val v0 = r.toFloat() / rows
            val v1 = (r + 1).toFloat() / rows
            val y0 = -0.25f - v0 * bodyH
            val y1 = -0.25f - v1 * bodyH
            val ao0 = 1.0f - v0 * 0.08f
            val ao1 = 1.0f - v1 * 0.08f
            for (c in 0 until cols) {
                val u0 = c.toFloat() / cols
                val u1 = (c + 1).toFloat() / cols
                val x0 = -halfW + u0 * halfW * 2f
                val x1 = -halfW + u1 * halfW * 2f
                val z00 = zDrape(u0, v0); val z10 = zDrape(u1, v0)
                val z01 = zDrape(u0, v1); val z11 = zDrape(u1, v1)
                // Front (+Z)
                mb.addVertex(x0, y0, z00 + 0.06f, 0f, 0f, 1f, u0 * 2f, v0 * 2f, ao0)
                mb.addVertex(x0, y1, z01 + 0.06f, 0f, 0f, 1f, u0 * 2f, v1 * 2f, ao1)
                mb.addVertex(x1, y1, z11 + 0.06f, 0f, 0f, 1f, u1 * 2f, v1 * 2f, ao1)
                mb.addVertex(x0, y0, z00 + 0.06f, 0f, 0f, 1f, u0 * 2f, v0 * 2f, ao0)
                mb.addVertex(x1, y1, z11 + 0.06f, 0f, 0f, 1f, u1 * 2f, v1 * 2f, ao1)
                mb.addVertex(x1, y0, z10 + 0.06f, 0f, 0f, 1f, u1 * 2f, v0 * 2f, ao0)
                // Back (-Z)
                mb.addVertex(x0, y0, z00 - 0.06f, 0f, 0f, -1f, u0 * 2f, v0 * 2f, ao0)
                mb.addVertex(x1, y1, z11 - 0.06f, 0f, 0f, -1f, u1 * 2f, v1 * 2f, ao1)
                mb.addVertex(x0, y1, z01 - 0.06f, 0f, 0f, -1f, u0 * 2f, v1 * 2f, ao1)
                mb.addVertex(x0, y0, z00 - 0.06f, 0f, 0f, -1f, u0 * 2f, v0 * 2f, ao0)
                mb.addVertex(x1, y0, z10 - 0.06f, 0f, 0f, -1f, u1 * 2f, v0 * 2f, ao0)
                mb.addVertex(x1, y1, z11 - 0.06f, 0f, 0f, -1f, u1 * 2f, v1 * 2f, ao1)
            }
        }
        // Flowing forked swallowtail pennon tails below main tapestry
        for (side in listOf(-1f, 1f)) {
            val baseX = side * 1.32f
            val tailTop = -0.25f - bodyH
            val tailRows = 4
            for (r in 0 until tailRows) {
                val t0 = r.toFloat() / tailRows
                val t1 = (r + 1).toFloat() / tailRows
                val y0 = tailTop - t0 * 4.2f
                val y1 = tailTop - t1 * 4.2f
                val hw0 = 1.08f * (1f - t0 * 0.72f)
                val hw1 = 1.08f * (1f - t1 * 0.72f)
                val z0 = zDrape(if (side < 0f) 0.25f else 0.75f, 1f + t0 * 0.25f)
                val z1 = zDrape(if (side < 0f) 0.25f else 0.75f, 1f + t1 * 0.25f)
                mb.addVertex(baseX - hw0, y0, z0 + 0.05f, 0f, 0f, 1f, 0f, t0, 0.90f)
                mb.addVertex(baseX - hw1, y1, z1 + 0.05f, 0f, 0f, 1f, 0f, t1, 0.84f)
                mb.addVertex(baseX + hw1, y1, z1 + 0.05f, 0f, 0f, 1f, 1f, t1, 0.84f)
                mb.addVertex(baseX - hw0, y0, z0 + 0.05f, 0f, 0f, 1f, 0f, t0, 0.90f)
                mb.addVertex(baseX + hw1, y1, z1 + 0.05f, 0f, 0f, 1f, 1f, t1, 0.84f)
                mb.addVertex(baseX + hw0, y0, z0 + 0.05f, 0f, 0f, 1f, 1f, t0, 0.90f)

                mb.addVertex(baseX - hw0, y0, z0 - 0.05f, 0f, 0f, -1f, 0f, t0, 0.90f)
                mb.addVertex(baseX + hw1, y1, z1 - 0.05f, 0f, 0f, -1f, 1f, t1, 0.84f)
                mb.addVertex(baseX - hw1, y1, z1 - 0.05f, 0f, 0f, -1f, 0f, t1, 0.84f)
                mb.addVertex(baseX - hw0, y0, z0 - 0.05f, 0f, 0f, -1f, 0f, t0, 0.90f)
                mb.addVertex(baseX + hw0, y0, z0 - 0.05f, 0f, 0f, -1f, 1f, t0, 0.90f)
                mb.addVertex(baseX + hw1, y1, z1 - 0.05f, 0f, 0f, -1f, 1f, t1, 0.84f)
            }
        }
        // Subdivided gold embroidered side trims & hanging tassels
        mb.setMaterial(0.92f, 0.76f, 0.30f, PbrMaterialBank.MAT_GOLD)
        for (side in listOf(-1f, 1f)) {
            val edgeX = side * halfW
            val uEdge = if (side < 0f) 0f else 1f
            for (r in 0 until rows) {
                val v0 = r.toFloat() / rows
                val v1 = (r + 1).toFloat() / rows
                val y0 = -0.25f - v0 * bodyH
                val y1 = -0.25f - v1 * bodyH
                val z0 = zDrape(uEdge, v0)
                val z1 = zDrape(uEdge, v1)
                mb.addBox(edgeX, (y0 + y1) * 0.5f, (z0 + z1) * 0.5f, 0.14f, (y0 - y1) * 0.52f, 0.16f)
            }
            val zEnd = zDrape(if (side < 0f) 0.25f else 0.75f, 1.25f)
            mb.addEllipsoid(side * 1.32f, -21.45f, zEnd, 0.34f, 0.62f, 0.30f, stacks = 4, slices = 8)
        }
        return mb.buildVertexArray()
    }

    private fun buildSmokeQuad(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.86f, 0.88f, 0.92f, PbrMaterialBank.MAT_SMOKE)
        mb.addAlphaCard(0f, 0f, 0f, 1.0f, 1.0f, 0f)
        mb.addAlphaCard(0f, 0f, 0f, 1.0f, 1.0f, PI.toFloat() * 0.5f)
        return mb.buildVertexArray()
    }

    private fun buildCampaignTown(): FloatArray {
        val mb = SculptMeshBuilder()
        // Outer battered 12-sided stone curtain wall & parapet walkway
        mb.setMaterial(0.68f, 0.66f, 0.62f, PbrMaterialBank.MAT_STONE)
        mb.addSmoothLoft(
            cx = 0f, cy = -0.10f, cz = 0f,
            rings = listOf(
                LoftRing(0.0f, 1.72f, 1.72f),
                LoftRing(0.32f, 1.56f, 1.56f),
                LoftRing(0.76f, 1.48f, 1.48f),
                LoftRing(0.88f, 1.56f, 1.56f)
            ),
            sides = 12, uvTileU = 6f, uvTileV = 2.2f
        )
        // Elevated stone cobblestone courtyard plinth
        mb.setMaterial(0.74f, 0.72f, 0.66f, PbrMaterialBank.MAT_STONE)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(0.0f, 1.52f, 1.52f), LoftRing(0.28f, 1.46f, 1.46f)),
            sides = 12, uvTileU = 4f
        )
        // Ring of 12 crenellated merlons
        mb.setMaterial(0.80f, 0.78f, 0.74f, PbrMaterialBank.MAT_STONE)
        for (i in 0 until 12) {
            val a = i * (2f * PI.toFloat() / 12f) + 0.26f
            mb.addSlantedPlate(cos(a) * 1.48f, 0.98f, sin(a) * 1.48f, 0.14f, 0.11f, 0.08f, yawYRad = -a + PI.toFloat() * 0.5f)
        }
        // Grand Central Octagonal Stone Citadel Keep + timber hoarding + steep shingle roof + gold finial
        mb.setMaterial(0.80f, 0.78f, 0.74f, PbrMaterialBank.MAT_STONE)
        mb.addSmoothLoft(
            cx = 0f, cy = 0.24f, cz = -0.10f,
            rings = listOf(
                LoftRing(0.0f, 0.64f, 0.64f),
                LoftRing(0.50f, 0.54f, 0.54f),
                LoftRing(1.96f, 0.50f, 0.50f),
                LoftRing(2.10f, 0.56f, 0.56f)
            ),
            sides = 8, uvTileU = 4f, uvTileV = 3f
        )
        mb.setMaterial(0.42f, 0.28f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 2.34f, cz = -0.10f,
            rings = listOf(LoftRing(0.0f, 0.60f, 0.60f), LoftRing(0.32f, 0.62f, 0.62f)),
            sides = 8, uvTileU = 4f
        )
        mb.setMaterial(0.92f, 0.78f, 0.62f, PbrMaterialBank.MAT_ROOF_SHINGLE)
        mb.addSmoothLoft(
            cx = 0f, cy = 2.66f, cz = -0.10f,
            rings = listOf(
                LoftRing(0.0f, 0.68f, 0.68f),
                LoftRing(0.42f, 0.42f, 0.42f),
                LoftRing(0.94f, 0.04f, 0.04f)
            ),
            sides = 8, uvTileU = 4f, uvTileV = 2.5f
        )
        mb.setMaterial(0.86f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addSmoothLoft(
            cx = 0f, cy = 3.56f, cz = -0.10f,
            rings = listOf(LoftRing(0f, 0.04f, 0.04f), LoftRing(0.24f, 0.01f, 0.01f)),
            sides = 6
        )

        // Twin Front Gatehouse Drum Towers with timber collars, conical shingle caps & dark archway
        for (gx in listOf(-0.34f, 0.34f)) {
            mb.setMaterial(0.76f, 0.74f, 0.70f, PbrMaterialBank.MAT_STONE)
            mb.addSmoothLoft(
                cx = gx, cy = 0f, cz = 1.50f,
                rings = listOf(LoftRing(0.0f, 0.28f, 0.28f), LoftRing(1.24f, 0.23f, 0.23f), LoftRing(1.32f, 0.26f, 0.26f)),
                sides = 12, uvTileU = 2.5f
            )
            mb.setMaterial(0.42f, 0.28f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addSmoothLoft(
                cx = gx, cy = 1.32f, cz = 1.50f,
                rings = listOf(LoftRing(0.0f, 0.28f, 0.28f), LoftRing(0.20f, 0.29f, 0.29f)),
                sides = 12
            )
            mb.setMaterial(0.92f, 0.78f, 0.62f, PbrMaterialBank.MAT_ROOF_SHINGLE)
            mb.addSmoothLoft(
                cx = gx, cy = 1.52f, cz = 1.50f,
                rings = listOf(LoftRing(0.0f, 0.32f, 0.32f), LoftRing(0.46f, 0.02f, 0.02f)),
                sides = 12, uvTileU = 2.5f
            )
        }
        mb.setMaterial(0.76f, 0.74f, 0.70f, PbrMaterialBank.MAT_STONE)
        mb.addBox(0f, 0.90f, 1.48f, 0.24f, 0.22f, 0.16f, uvScale = 1.5f)
        mb.setMaterial(0.20f, 0.15f, 0.11f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addBox(0f, 0.40f, 1.58f, 0.16f, 0.38f, 0.04f)
        // Iron gate portcullis grill across front archway
        mb.setMaterial(0.18f, 0.18f, 0.21f, PbrMaterialBank.MAT_DARK_IRON)
        for (px in listOf(-0.11f, -0.04f, 0.04f, 0.11f)) {
            mb.addBox(px, 0.42f, 1.61f, 0.014f, 0.36f, 0.016f)
        }
        mb.addBox(0f, 0.60f, 1.61f, 0.18f, 0.022f, 0.018f)
        mb.addBox(0f, 0.40f, 1.61f, 0.18f, 0.022f, 0.018f)

        // 4 Tall Perimeter Bastion Towers with timber hoarding galleries, conical shingle spires & gilded finials
        val corners = listOf(-1.14f to -1.10f, 1.14f to -1.10f, -1.14f to 1.10f, 1.14f to 1.10f)
        for ((tx, tz) in corners) {
            mb.setMaterial(0.76f, 0.74f, 0.70f, PbrMaterialBank.MAT_STONE)
            mb.addSmoothLoft(
                cx = tx, cy = 0f, cz = tz,
                rings = listOf(
                    LoftRing(0.0f, 0.34f, 0.34f),
                    LoftRing(1.30f, 0.27f, 0.27f),
                    LoftRing(1.40f, 0.30f, 0.30f)
                ),
                sides = 12, uvTileU = 2.5f
            )
            mb.setMaterial(0.42f, 0.28f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addSmoothLoft(
                cx = tx, cy = 1.40f, cz = tz,
                rings = listOf(LoftRing(0.0f, 0.33f, 0.33f), LoftRing(0.22f, 0.34f, 0.34f)),
                sides = 12
            )
            mb.setMaterial(0.92f, 0.78f, 0.62f, PbrMaterialBank.MAT_ROOF_SHINGLE)
            mb.addSmoothLoft(
                cx = tx, cy = 1.62f, cz = tz,
                rings = listOf(LoftRing(0.0f, 0.38f, 0.38f), LoftRing(0.56f, 0.02f, 0.02f)),
                sides = 12, uvTileU = 2.5f
            )
            mb.setMaterial(0.86f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
            mb.addSmoothLoft(
                cx = tx, cy = 2.16f, cz = tz,
                rings = listOf(LoftRing(0f, 0.028f, 0.028f), LoftRing(0.16f, 0.008f, 0.008f)),
                sides = 6
            )
        }
        // Recessed dark arrow slits & subtle warm amber keep windows around citadel keep
        for (i in 0 until 4) {
            val a = i * (PI.toFloat() * 0.5f)
            val wx = cos(a) * 0.52f
            val wz = -0.10f + sin(a) * 0.52f
            mb.setMaterial(0.14f, 0.14f, 0.16f, PbrMaterialBank.MAT_DARK_IRON)
            mb.addSlantedPlate(wx, 1.48f, wz, 0.06f, 0.18f, 0.04f, yawYRad = -a + PI.toFloat() * 0.5f)
            mb.setMaterial(0.88f, 0.62f, 0.24f, PbrMaterialBank.MAT_GOLD)
            mb.addSlantedPlate(wx * 1.01f, 1.48f, -0.10f + sin(a) * 0.525f, 0.03f, 0.11f, 0.03f, yawYRad = -a + PI.toFloat() * 0.5f)
        }
        // Dense Ring of Half-Timbered Townhouses with dark oak cross-beams, chimneys, warm windows & pitched shingle roofs
        val houses = listOf(
            Triple(-0.86f, -0.26f, 0.15f), Triple(0.86f, -0.32f, -0.25f),
            Triple(-0.80f, 0.56f, 0.45f), Triple(0.82f, 0.54f, -0.38f),
            Triple(0.04f, -0.94f, 0.08f), Triple(-0.54f, -0.82f, 0.32f),
            Triple(0.56f, -0.82f, -0.30f), Triple(0.02f, 0.88f, 0.0f)
        )
        for ((hx, hz, rot) in houses) {
            mb.setMaterial(0.82f, 0.77f, 0.68f, PbrMaterialBank.MAT_STONE)
            mb.addSlantedPlate(hx, 0.56f, hz, 0.24f, 0.28f, 0.17f, yawYRad = rot)
            // Dark oak half-timber belt beam & corner framing
            mb.setMaterial(0.30f, 0.20f, 0.12f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addSlantedPlate(hx, 0.58f, hz, 0.252f, 0.032f, 0.182f, yawYRad = rot)
            mb.addSlantedPlate(hx, 0.81f, hz, 0.255f, 0.035f, 0.185f, yawYRad = rot)
            mb.setMaterial(0.86f, 0.64f, 0.28f, PbrMaterialBank.MAT_GOLD)
            mb.addSlantedPlate(hx + sin(rot) * 0.175f, 0.64f, hz + cos(rot) * 0.175f, 0.045f, 0.055f, 0.025f, yawYRad = rot)
            mb.setMaterial(0.80f, 0.64f, 0.48f, PbrMaterialBank.MAT_ROOF_SHINGLE)
            mb.addSmoothLoft(
                cx = hx, cy = 0.84f, cz = hz,
                rings = listOf(LoftRing(0.0f, 0.32f, 0.24f), LoftRing(0.30f, 0.03f, 0.03f)),
                sides = 4, uvTileU = 2f
            )
            // Stone chimney stack
            mb.setMaterial(0.58f, 0.56f, 0.52f, PbrMaterialBank.MAT_STONE)
            mb.addBox(hx + 0.11f, 0.99f, hz - 0.06f, 0.038f, 0.14f, 0.038f)
        }
        // Colorful courtyard market awnings flanking the main gate square
        mb.setMaterial(0.82f, 0.24f, 0.20f, PbrMaterialBank.MAT_CLOTH)
        mb.addSlantedPlate(-0.44f, 0.46f, 0.72f, 0.19f, 0.03f, 0.12f, rollXRad = 0.28f)
        mb.setMaterial(0.24f, 0.46f, 0.78f, PbrMaterialBank.MAT_CLOTH)
        mb.addSlantedPlate(0.46f, 0.46f, 0.72f, 0.19f, 0.03f, 0.12f, rollXRad = 0.28f)
        // Cobblestone approach apron road & twin warm iron gatehouse lantern sconces
        mb.setMaterial(0.70f, 0.68f, 0.62f, PbrMaterialBank.MAT_STONE)
        mb.addBox(0f, 0.04f, 1.84f, 0.36f, 0.06f, 0.32f, uvScale = 2f)
        for (gx in listOf(-0.24f, 0.24f)) {
            mb.setMaterial(0.22f, 0.23f, 0.26f, PbrMaterialBank.MAT_DARK_IRON)
            mb.addBox(gx, 0.68f, 1.66f, 0.025f, 0.055f, 0.025f)
            mb.setMaterial(0.96f, 0.72f, 0.28f, PbrMaterialBank.MAT_GOLD)
            mb.addEllipsoid(gx, 0.68f, 1.69f, 0.032f, 0.042f, 0.032f, stacks = 4, slices = 8)
        }
        // Royal citadel waving banner pole & pennant atop central keep spire
        mb.setMaterial(0.42f, 0.28f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addBox(0f, 3.84f, -0.10f, 0.020f, 0.34f, 0.020f)
        mb.setMaterial(0.86f, 0.24f, 0.20f, PbrMaterialBank.MAT_CLOTH)
        mb.addBox(0.22f, 4.02f, -0.10f, 0.22f, 0.10f, 0.015f)
        // Stone machicolation corbels supporting central keep timber hoarding
        mb.setMaterial(0.64f, 0.62f, 0.58f, PbrMaterialBank.MAT_STONE)
        for (i in 0 until 8) {
            val a = i * (2f * PI.toFloat() / 8f)
            mb.addSlantedPlate(cos(a) * 0.56f, 2.24f, -0.10f + sin(a) * 0.56f, 0.06f, 0.09f, 0.06f, yawYRad = -a)
        }
        return mb.buildVertexArray()
    }

    private fun buildCampaignCastle(): FloatArray {
        val mb = SculptMeshBuilder()
        // Outer battered stone curtain bailey
        mb.setMaterial(0.68f, 0.67f, 0.64f, PbrMaterialBank.MAT_STONE)
        mb.addBox(0f, 0.44f, 0f, 1.08f, 0.48f, 1.08f, topScaleX = 0.90f, topScaleZ = 0.90f, uvScale = 3.5f)
        // Parapet rim & crenellations
        mb.setMaterial(0.80f, 0.78f, 0.74f, PbrMaterialBank.MAT_STONE)
        for (s in listOf(-0.68f, -0.22f, 0.22f, 0.68f)) {
            mb.addBox(s, 0.98f, 0.94f, 0.11f, 0.10f, 0.06f)
            mb.addBox(s, 0.98f, -0.94f, 0.11f, 0.10f, 0.06f)
            mb.addBox(0.94f, 0.98f, s, 0.06f, 0.10f, 0.11f)
            mb.addBox(-0.94f, 0.98f, s, 0.06f, 0.10f, 0.11f)
        }
        // Central stone donjon keep + overhanging timber gallery + steep shingle roof
        mb.setMaterial(0.78f, 0.76f, 0.72f, PbrMaterialBank.MAT_STONE)
        mb.addBox(0f, 1.38f, -0.05f, 0.46f, 0.96f, 0.46f, topScaleX = 0.92f, topScaleZ = 0.92f, uvScale = 2.5f)
        mb.setMaterial(0.42f, 0.28f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addBox(0f, 2.40f, -0.05f, 0.52f, 0.18f, 0.52f, uvScale = 2.5f)
        mb.setMaterial(0.88f, 0.70f, 0.52f, PbrMaterialBank.MAT_ROOF_SHINGLE)
        mb.addSmoothLoft(
            cx = 0f, cy = 2.58f, cz = -0.05f,
            rings = listOf(LoftRing(0.0f, 0.66f, 0.66f), LoftRing(0.72f, 0.03f, 0.03f)),
            sides = 4, uvTileU = 3f
        )
        // 4 Cylindrical Corner Drum Towers with timber collars & conical shingle spires
        for ((tx, tz) in listOf(-0.98f to -0.98f, 0.98f to -0.98f, -0.98f to 0.98f, 0.98f to 0.98f)) {
            mb.setMaterial(0.76f, 0.74f, 0.70f, PbrMaterialBank.MAT_STONE)
            mb.addSmoothLoft(
                cx = tx, cy = 0f, cz = tz,
                rings = listOf(
                    LoftRing(0.0f, 0.30f, 0.30f),
                    LoftRing(1.22f, 0.24f, 0.24f),
                    LoftRing(1.32f, 0.27f, 0.27f)
                ),
                sides = 12, uvTileU = 2.5f
            )
            mb.setMaterial(0.42f, 0.28f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addSmoothLoft(
                cx = tx, cy = 1.32f, cz = tz,
                rings = listOf(LoftRing(0.0f, 0.29f, 0.29f), LoftRing(0.18f, 0.30f, 0.30f)),
                sides = 12
            )
            mb.setMaterial(0.88f, 0.70f, 0.52f, PbrMaterialBank.MAT_ROOF_SHINGLE)
            mb.addSmoothLoft(
                cx = tx, cy = 1.50f, cz = tz,
                rings = listOf(LoftRing(0.0f, 0.34f, 0.34f), LoftRing(0.46f, 0.02f, 0.02f)),
                sides = 12, uvTileU = 2.5f
            )
            mb.setMaterial(0.86f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
            mb.addSmoothLoft(
                cx = tx, cy = 1.94f, cz = tz,
                rings = listOf(LoftRing(0f, 0.026f, 0.026f), LoftRing(0.14f, 0.008f, 0.008f)),
                sides = 6
            )
        }
        // Central donjon gilded spire finial & stone belt molding
        mb.setMaterial(0.86f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addSmoothLoft(
            cx = 0f, cy = 3.26f, cz = -0.05f,
            rings = listOf(LoftRing(0f, 0.04f, 0.04f), LoftRing(0.24f, 0.01f, 0.01f)),
            sides = 6
        )
        mb.setMaterial(0.62f, 0.61f, 0.58f, PbrMaterialBank.MAT_STONE)
        mb.addBox(0f, 1.38f, -0.05f, 0.49f, 0.06f, 0.49f, uvScale = 2f)
        // Dark recessed arrow slits, warm amber keep glow & iron-portcullis gatehouse hood on +Z wall
        mb.setMaterial(0.14f, 0.14f, 0.16f, PbrMaterialBank.MAT_DARK_IRON)
        for (wx in listOf(-0.22f, 0.22f)) {
            mb.addBox(wx, 1.72f, 0.42f, 0.04f, 0.18f, 0.03f)
            mb.addBox(wx, 1.72f, -0.52f, 0.04f, 0.18f, 0.03f)
        }
        mb.setMaterial(0.26f, 0.17f, 0.10f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addBox(0f, 0.36f, 1.04f, 0.18f, 0.34f, 0.04f)
        mb.setMaterial(0.18f, 0.18f, 0.20f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addBox(0f, 0.72f, 1.05f, 0.22f, 0.05f, 0.05f)
        for (bx in listOf(-0.12f, -0.04f, 0.04f, 0.12f)) {
            mb.addBox(bx, 0.38f, 1.08f, 0.014f, 0.30f, 0.016f)
        }
        mb.setMaterial(0.76f, 0.74f, 0.70f, PbrMaterialBank.MAT_STONE)
        mb.addBox(0f, 0.88f, 1.04f, 0.28f, 0.12f, 0.10f)
        // Warm amber keep window glow panes, entry lanterns, cobblestone apron & royal waving pennant
        mb.setMaterial(0.96f, 0.70f, 0.26f, PbrMaterialBank.MAT_GOLD)
        for (wx in listOf(-0.22f, 0.22f)) {
            mb.addBox(wx, 1.72f, 0.435f, 0.025f, 0.12f, 0.015f)
            mb.addBox(wx, 1.72f, -0.535f, 0.025f, 0.12f, 0.015f)
            mb.addEllipsoid(wx * 1.15f, 0.56f, 1.12f, 0.030f, 0.040f, 0.030f, stacks = 4, slices = 8)
        }
        mb.setMaterial(0.68f, 0.66f, 0.62f, PbrMaterialBank.MAT_STONE)
        mb.addBox(0f, 0.04f, 1.30f, 0.30f, 0.05f, 0.28f, uvScale = 2f)
        // Outer battered stone buttresses flanking East/West curtain walls
        for (sx in listOf(-1.08f, 1.08f)) {
            mb.addBox(sx, 0.36f, 0f, 0.10f, 0.38f, 0.14f, topScaleX = 0.65f)
        }
        // Royal donjon banner mast & pennant
        mb.setMaterial(0.42f, 0.28f, 0.16f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addBox(0f, 3.56f, -0.05f, 0.020f, 0.32f, 0.020f)
        mb.setMaterial(0.24f, 0.48f, 0.80f, PbrMaterialBank.MAT_CLOTH)
        mb.addBox(0.20f, 3.74f, -0.05f, 0.20f, 0.09f, 0.014f)
        return mb.buildVertexArray()
    }

    private fun buildCampaignVillage(): FloatArray {
        val mb = SculptMeshBuilder()
        // Low timber stake fence perimeter & hay bale cluster
        mb.setMaterial(0.42f, 0.29f, 0.17f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addBox(0f, 0.14f, -0.82f, 0.78f, 0.14f, 0.04f)
        mb.addBox(-0.86f, 0.14f, 0.0f, 0.04f, 0.14f, 0.70f)
        // Central stone granary windmill/well tower with conical shingle cap
        mb.setMaterial(0.76f, 0.74f, 0.68f, PbrMaterialBank.MAT_STONE)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = -0.05f,
            rings = listOf(LoftRing(0.0f, 0.26f, 0.26f), LoftRing(0.84f, 0.20f, 0.20f)),
            sides = 12, uvTileU = 2.5f
        )
        mb.setMaterial(0.78f, 0.56f, 0.32f, PbrMaterialBank.MAT_ROOF_SHINGLE)
        mb.addSmoothLoft(
            cx = 0f, cy = 0.84f, cz = -0.05f,
            rings = listOf(LoftRing(0.0f, 0.28f, 0.28f), LoftRing(0.36f, 0.02f, 0.02f)),
            sides = 12
        )
        // Iconic 4-blade timber & linen windmill sails mounted on the central granary hub
        mb.setMaterial(0.32f, 0.22f, 0.13f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addBox(0f, 0.76f, 0.21f, 0.05f, 0.05f, 0.09f)
        for (i in 0 until 4) {
            val ang = i * (PI.toFloat() * 0.5f) + 0.42f
            val dx = cos(ang) * 0.30f
            val dy = sin(ang) * 0.30f
            mb.setMaterial(0.32f, 0.22f, 0.13f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addSlantedPlate(dx, 0.76f + dy, 0.27f, 0.30f, 0.018f, 0.018f, pitchZRad = ang)
            mb.setMaterial(0.92f, 0.86f, 0.72f, PbrMaterialBank.MAT_CLOTH)
            mb.addSlantedPlate(dx + cos(ang) * 0.08f - sin(ang) * 0.048f, 0.76f + dy + sin(ang) * 0.08f + cos(ang) * 0.048f, 0.28f, 0.20f, 0.048f, 0.010f, pitchZRad = ang)
        }
        // Golden harvested hay bales beside the fence
        mb.setMaterial(0.84f, 0.70f, 0.32f, PbrMaterialBank.MAT_CLOTH)
        mb.addEllipsoid(-0.62f, 0.10f, 0.16f, 0.14f, 0.10f, 0.10f, stacks = 4, slices = 7)
        mb.addEllipsoid(-0.46f, 0.09f, 0.26f, 0.12f, 0.09f, 0.09f, stacks = 4, slices = 7)
        // 5 Half-Timber & Terracotta/Thatch Peasant Cottages with stone chimneys
        val huts = listOf(
            Triple(-0.58f, -0.38f, 0.25f),
            Triple(0.60f, -0.28f, -0.35f),
            Triple(-0.46f, 0.56f, -0.18f),
            Triple(0.48f, 0.54f, 0.40f),
            Triple(0.04f, -0.62f, 0.10f)
        )
        for ((hx, hz, yaw) in huts) {
            mb.setMaterial(0.80f, 0.75f, 0.65f, PbrMaterialBank.MAT_STONE)
            mb.addSlantedPlate(hx, 0.24f, hz, 0.29f, 0.24f, 0.22f, yawYRad = yaw)
            // Dark oak timber cross-beam & glowing cottage window
            mb.setMaterial(0.28f, 0.19f, 0.12f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addSlantedPlate(hx, 0.45f, hz, 0.305f, 0.035f, 0.235f, yawYRad = yaw)
            mb.setMaterial(0.88f, 0.66f, 0.28f, PbrMaterialBank.MAT_GOLD)
            mb.addSlantedPlate(hx + sin(yaw) * 0.225f, 0.26f, hz + cos(yaw) * 0.225f, 0.05f, 0.055f, 0.025f, yawYRad = yaw)
            mb.setMaterial(0.74f, 0.54f, 0.34f, PbrMaterialBank.MAT_ROOF_SHINGLE)
            mb.addSmoothLoft(
                cx = hx, cy = 0.48f, cz = hz,
                rings = listOf(LoftRing(0.0f, 0.40f, 0.34f), LoftRing(0.38f, 0.03f, 0.03f)),
                sides = 4, uvTileU = 2f
            )
            mb.setMaterial(0.56f, 0.54f, 0.50f, PbrMaterialBank.MAT_STONE)
            mb.addBox(hx + 0.12f, 0.64f, hz - 0.08f, 0.04f, 0.18f, 0.04f)
            mb.addBox(hx + 0.12f, 0.83f, hz - 0.08f, 0.056f, 0.024f, 0.056f)
        }
        // Gilded windmill roof finial + crimson market awning & lush village shade tree
        mb.setMaterial(0.88f, 0.70f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addSmoothLoft(
            cx = 0f, cy = 1.18f, cz = -0.05f,
            rings = listOf(LoftRing(0f, 0.028f, 0.028f), LoftRing(0.14f, 0.008f, 0.008f)),
            sides = 6
        )
        mb.setMaterial(0.84f, 0.28f, 0.22f, PbrMaterialBank.MAT_CLOTH)
        mb.addSlantedPlate(0.06f, 0.22f, 0.44f, 0.18f, 0.028f, 0.11f, rollXRad = 0.24f)
        mb.setMaterial(0.38f, 0.25f, 0.14f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addBox(-0.82f, 0.20f, 0.42f, 0.04f, 0.22f, 0.04f)
        mb.setMaterial(0.28f, 0.56f, 0.24f, PbrMaterialBank.MAT_FOLIAGE_CARD)
        mb.addEllipsoid(-0.82f, 0.52f, 0.42f, 0.22f, 0.20f, 0.22f, stacks = 5, slices = 8)
        return mb.buildVertexArray()
    }

    private fun buildCampaignBridge(): FloatArray {
        val mb = SculptMeshBuilder()
        // Arched cobblestone bridge deck with raised crown
        mb.setMaterial(0.78f, 0.76f, 0.72f, PbrMaterialBank.MAT_STONE)
        mb.addBox(0f, 0.40f, 0f, 0.52f, 0.14f, 0.52f, uvScale = 2.5f)
        // Stepped parapet walls with copings & corner stone bollards
        mb.setMaterial(0.82f, 0.80f, 0.75f, PbrMaterialBank.MAT_STONE)
        mb.addBox(0f, 0.64f,  0.46f, 0.52f, 0.16f, 0.06f, uvScale = 2f)
        mb.addBox(0f, 0.64f, -0.46f, 0.52f, 0.16f, 0.06f, uvScale = 2f)
        for (bx in listOf(-0.46f, 0.46f)) {
            for (bz in listOf(-0.46f, 0.46f)) {
                mb.addBox(bx, 0.72f, bz, 0.08f, 0.25f, 0.08f)
            }
        }
        // Tapered masonry piers & triangular river cutwaters dipping deep beneath water
        mb.setMaterial(0.64f, 0.62f, 0.58f, PbrMaterialBank.MAT_STONE)
        for (px in listOf(-0.36f, 0.36f)) {
            mb.addBox(px, -0.34f, 0f, 0.13f, 0.62f, 0.48f, topScaleX = 0.84f, uvScale = 2f)
            mb.addSmoothLoft(
                cx = px, cy = -0.78f, cz = 0.48f,
                rings = listOf(LoftRing(0f, 0.14f, 0.16f), LoftRing(1.0f, 0.10f, 0.10f)),
                sides = 4
            )
            mb.addSmoothLoft(
                cx = px, cy = -0.78f, cz = -0.48f,
                rings = listOf(LoftRing(0f, 0.14f, 0.16f), LoftRing(1.0f, 0.10f, 0.10f)),
                sides = 4
            )
        }
        // Entry arch keystones, coping caps & warm iron lantern bollards flanking both ends
        mb.setMaterial(0.86f, 0.84f, 0.78f, PbrMaterialBank.MAT_STONE)
        mb.addBox(0f, 0.58f,  0.46f, 0.10f, 0.20f, 0.08f)
        mb.addBox(0f, 0.58f, -0.46f, 0.10f, 0.20f, 0.08f)
        for (bx in listOf(-0.46f, 0.46f)) {
            for (bz in listOf(-0.46f, 0.46f)) {
                mb.setMaterial(0.24f, 0.25f, 0.28f, PbrMaterialBank.MAT_DARK_IRON)
                mb.addBox(bx, 1.00f, bz, 0.032f, 0.07f, 0.032f)
                mb.setMaterial(0.96f, 0.72f, 0.28f, PbrMaterialBank.MAT_GOLD)
                mb.addEllipsoid(bx, 1.06f, bz, 0.042f, 0.048f, 0.042f, stacks = 4, slices = 8)
            }
        }
        return mb.buildVertexArray()
    }

    private fun buildCampaignMountain(): FloatArray {
        val mb = SculptMeshBuilder()
        // Sculpted jagged alpine massif with deep eroded gullies & sharp ridge buttresses
        mb.setMaterial(0.54f, 0.52f, 0.48f, PbrMaterialBank.MAT_ROCK_SAND)
        mb.addSculptedLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                SculptedRing(0.00f, 1.12f, 1.00f, aoShade = 0.66f),
                SculptedRing(0.24f, 0.86f, 0.76f, offsetY = 0.05f, aoShade = 0.80f),
                SculptedRing(0.48f, 0.58f, 0.50f, offsetY = 0.06f, offsetZ = -0.03f, aoShade = 0.90f),
                SculptedRing(0.68f, 0.36f, 0.30f, offsetY = 0.08f, offsetZ = -0.05f, aoShade = 0.96f),
                SculptedRing(0.86f, 0.19f, 0.16f, offsetY = 0.06f, offsetZ = -0.06f, aoShade = 1.00f)
            ),
            sides = 20, uvTileU = 3f, uvTileV = 2.4f,
            radialOffsetFn = { i, theta ->
                val ridge = (abs(cos(theta * 5f + 0.3f)) - 0.45f) * 0.18f
                val asymmetry = sin(theta * 3f + i * 0.42f) * 0.09f
                val taper = (1f - i * 0.15f).coerceAtLeast(0.2f)
                (ridge + asymmetry) * taper
            }
        )
        // Flanking rocky ridge spurs
        val spurs = listOf(
            Triple(-0.56f, 0.30f, 0.68f),
            Triple(0.56f, -0.28f, 0.64f),
            Triple(-0.18f, -0.60f, 0.54f)
        )
        spurs.forEachIndexed { idx, (sx, sz, sh) ->
            mb.addSculptedLoft(
                cx = sx, cy = 0f, cz = sz,
                rings = listOf(
                    SculptedRing(0.00f, 0.64f, 0.58f, aoShade = 0.68f),
                    SculptedRing(sh * 0.48f, 0.36f, 0.32f, offsetY = -sx * 0.12f, offsetZ = -sz * 0.12f, aoShade = 0.86f),
                    SculptedRing(sh, 0.05f, 0.04f, offsetY = -sx * 0.18f, offsetZ = -sz * 0.18f, aoShade = 0.96f)
                ),
                sides = 14, uvTileU = 2f,
                radialOffsetFn = { i, theta ->
                    (abs(cos(theta * 4f + idx * 0.8f)) - 0.4f) * 0.11f * (1f - i * 0.3f)
                }
            )
        }
        // Ragged jagged alpine glacier & snowcap following the ridge gullies
        mb.setMaterial(0.95f, 0.96f, 0.99f, PbrMaterialBank.MAT_SNOW)
        mb.addSculptedLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                SculptedRing(0.76f, 0.30f, 0.25f, offsetY = 0.07f, offsetZ = -0.05f, aoShade = 0.90f),
                SculptedRing(0.94f, 0.13f, 0.11f, offsetY = 0.05f, offsetZ = -0.06f, aoShade = 0.98f),
                SculptedRing(1.08f, 0.025f, 0.020f, offsetY = 0.04f, offsetZ = -0.06f, aoShade = 1.00f)
            ),
            sides = 20, uvTileU = 2f,
            radialOffsetFn = { i, theta ->
                val ridge = (abs(cos(theta * 5f + 0.3f)) - 0.45f) * 0.14f
                val asymmetry = sin(theta * 3f + i * 0.35f) * 0.06f
                (ridge + asymmetry) * (1f - i * 0.38f)
            }
        )
        return mb.buildVertexArray()
    }

    private fun buildBannerFlag(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.40f, 0.26f, 0.14f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSmoothLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(LoftRing(0.0f, 0.038f, 0.038f), LoftRing(2.48f, 0.025f, 0.025f)),
            sides = 10
        )
        // Brass mounting collars & gilded spearhead finial
        mb.setMaterial(0.90f, 0.74f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addEllipsoid(0f, 1.72f, 0f, 0.055f, 0.042f, 0.055f, stacks = 4, slices = 8)
        mb.addEllipsoid(0f, 2.30f, 0f, 0.055f, 0.042f, 0.055f, stacks = 4, slices = 8)
        mb.addDiamondBlade(0f, 2.42f, 0f, 0.095f, 0.038f, 0.038f, 0.29f, 0.18f)

        // Subdivided 10-col x 4-row double-sided flowing forked swallowtail royal pennant
        val cols = 10
        val rows = 4
        val flagLen = 1.24f
        val yMid = 2.02f
        val halfHBase = 0.28f
        fun zRipple(u: Float, v: Float): Float = sin(u * PI.toFloat() * 1.9f) * 0.032f * u + (v - 0.5f) * 0.012f * u
        mb.setMaterial(0.96f, 0.94f, 0.90f, PbrMaterialBank.MAT_CLOTH)
        for (c in 0 until cols) {
            val u0 = c.toFloat() / cols
            val u1 = (c + 1).toFloat() / cols
            val x0 = 0.03f + u0 * flagLen
            val x1 = 0.03f + u1 * flagLen
            val taper0 = 1f - u0 * 0.16f
            val taper1 = 1f - u1 * 0.16f
            val ao0 = 0.96f + u0 * 0.04f
            val ao1 = 0.96f + u1 * 0.04f
            for (r in 0 until rows) {
                val v0 = r.toFloat() / rows
                val v1 = (r + 1).toFloat() / rows
                // Carve authentic swallowtail fork notch in the far right columns for the middle rows
                if (u0 >= 0.68f && (r == 1 || r == 2)) continue
                val y00 = yMid + (v0 - 0.5f) * 2f * halfHBase * taper0
                val y01 = yMid + (v1 - 0.5f) * 2f * halfHBase * taper0
                val y10 = yMid + (v0 - 0.5f) * 2f * halfHBase * taper1
                val y11 = yMid + (v1 - 0.5f) * 2f * halfHBase * taper1
                val z00 = zRipple(u0, v0); val z01 = zRipple(u0, v1)
                val z10 = zRipple(u1, v0); val z11 = zRipple(u1, v1)
                // Front (+Z)
                mb.addVertex(x0, y00, z00 + 0.010f, 0f, 0f, 1f, u0, v0, ao0)
                mb.addVertex(x1, y10, z10 + 0.010f, 0f, 0f, 1f, u1, v0, ao1)
                mb.addVertex(x1, y11, z11 + 0.010f, 0f, 0f, 1f, u1, v1, ao1)
                mb.addVertex(x0, y00, z00 + 0.010f, 0f, 0f, 1f, u0, v0, ao0)
                mb.addVertex(x1, y11, z11 + 0.010f, 0f, 0f, 1f, u1, v1, ao1)
                mb.addVertex(x0, y01, z01 + 0.010f, 0f, 0f, 1f, u0, v1, ao0)
                // Back (-Z)
                mb.addVertex(x0, y00, z00 - 0.010f, 0f, 0f, -1f, u0, v0, ao0)
                mb.addVertex(x1, y11, z11 - 0.010f, 0f, 0f, -1f, u1, v1, ao1)
                mb.addVertex(x1, y10, z10 - 0.010f, 0f, 0f, -1f, u1, v0, ao1)
                mb.addVertex(x0, y00, z00 - 0.010f, 0f, 0f, -1f, u0, v0, ao0)
                mb.addVertex(x0, y01, z01 - 0.010f, 0f, 0f, -1f, u0, v1, ao0)
                mb.addVertex(x1, y11, z11 - 0.010f, 0f, 0f, -1f, u1, v1, ao1)
            }
        }
        // Subdivided gold top & bottom hem trim strips riding seamlessly with the cloth wave
        mb.setMaterial(0.92f, 0.76f, 0.30f, PbrMaterialBank.MAT_GOLD)
        for (c in 0 until cols) {
            val u0 = c.toFloat() / cols
            val u1 = (c + 1).toFloat() / cols
            val xm = 0.03f + (u0 + u1) * 0.5f * flagLen
            val um = (u0 + u1) * 0.5f
            val taperM = 1f - um * 0.16f
            val hwSeg = (flagLen / cols) * 0.52f
            val zmTop = zRipple(um, 1f)
            val zmBot = zRipple(um, 0f)
            mb.addBox(xm, yMid + halfHBase * taperM, zmTop, hwSeg, 0.024f, 0.016f)
            mb.addBox(xm, yMid - halfHBase * taperM, zmBot, hwSeg, 0.024f, 0.016f)
        }
        return mb.buildVertexArray()
    }

    private fun buildCooperedBarrel(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.54f, 0.38f, 0.22f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSculptedLoft(
            cx = 0f, cy = 0f, cz = 0f,
            rings = listOf(
                SculptedRing(0.00f, 0.31f, 0.31f, aoShade = 0.78f),
                SculptedRing(0.24f, 0.37f, 0.37f, aoShade = 0.94f),
                SculptedRing(0.46f, 0.39f, 0.39f, aoShade = 1.00f),
                SculptedRing(0.68f, 0.37f, 0.37f, aoShade = 0.96f),
                SculptedRing(0.92f, 0.31f, 0.31f, aoShade = 0.88f)
            ),
            sides = 14, uvTileU = 2.0f, uvTileV = 1.4f
        )
        mb.setMaterial(0.34f, 0.36f, 0.40f, PbrMaterialBank.MAT_DARK_IRON)
        for (ry in listOf(0.08f, 0.28f, 0.64f, 0.84f)) {
            val rad = if (ry < 0.20f || ry > 0.72f) 0.338f else 0.382f
            mb.addSmoothLoft(
                cx = 0f, cy = ry, cz = 0f,
                rings = listOf(LoftRing(-0.022f, rad, rad), LoftRing(0.022f, rad, rad)),
                sides = 14
            )
        }
        // Wooden bung plug + brass spigot tap on barrel face
        mb.setMaterial(0.86f, 0.68f, 0.30f, PbrMaterialBank.MAT_GOLD)
        mb.addBox(0.39f, 0.22f, 0f, 0.06f, 0.03f, 0.03f)
        mb.addEllipsoid(0.39f, 0.46f, 0.04f, 0.025f, 0.032f, 0.032f, stacks = 3, slices = 6)
        return mb.buildVertexArray()
    }

    private fun buildBundledHayBale(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.92f, 0.82f, 0.46f, PbrMaterialBank.MAT_WOOD_LEATHER)
        mb.addSculptedLoft(
            cx = 0f, cy = 0.38f, cz = 0f,
            rings = listOf(
                SculptedRing(-0.56f, 0.38f, 0.40f, aoShade = 0.82f),
                SculptedRing(-0.26f, 0.42f, 0.44f, aoShade = 0.96f),
                SculptedRing( 0.00f, 0.41f, 0.43f, aoShade = 1.00f),
                SculptedRing( 0.26f, 0.42f, 0.44f, aoShade = 0.96f),
                SculptedRing( 0.56f, 0.38f, 0.40f, aoShade = 0.82f)
            ),
            sides = 12, axisAlongX = true, uvTileU = 2.2f, uvTileV = 1.5f
        )
        mb.setMaterial(0.44f, 0.30f, 0.16f, PbrMaterialBank.MAT_LEATHER)
        for (rx in listOf(-0.24f, 0.24f)) {
            mb.addSmoothLoft(
                cx = rx, cy = 0.38f, cz = 0f,
                rings = listOf(LoftRing(-0.02f, 0.445f, 0.445f), LoftRing(0.02f, 0.445f, 0.445f)),
                sides = 12, axisAlongX = true
            )
            mb.addEllipsoid(rx, 0.82f, 0f, 0.045f, 0.038f, 0.050f, stacks = 3, slices = 6)
        }
        // Loose golden straw tufts poking organically from bale ends
        mb.setMaterial(0.95f, 0.85f, 0.48f, PbrMaterialBank.MAT_WOOD_LEATHER)
        for (sx in listOf(-0.56f, 0.56f)) {
            mb.addSlantedPlate(sx, 0.44f,  0.14f, 0.08f, 0.03f, 0.03f, pitchZRad = 0.25f)
            mb.addSlantedPlate(sx, 0.32f, -0.16f, 0.09f, 0.03f, 0.03f, pitchZRad = -0.20f)
        }
        return mb.buildVertexArray()
    }

    private fun buildCampfireRing(): FloatArray {
        val mb = SculptMeshBuilder()
        // 12 staggered weathered river stones forming a sturdy double-rimmed fire ring
        mb.setMaterial(0.68f, 0.65f, 0.60f, PbrMaterialBank.MAT_ROCK_SAND)
        for (i in 0 until 12) {
            val a = i * (2f * PI.toFloat() / 12f) + (i % 2) * 0.06f
            val rx = cos(a) * (0.64f + (i % 2) * 0.03f)
            val rz = sin(a) * (0.64f + (i % 2) * 0.03f)
            val rr = 0.14f + (i % 3) * 0.026f
            mb.addEllipsoid(rx, 0.09f, rz, rr, 0.12f, rr * 0.86f, stacks = 4, slices = 8)
            if (i % 3 == 0) {
                mb.addEllipsoid(rx * 1.03f, 0.21f, rz * 1.03f, rr * 0.76f, 0.08f, rr * 0.68f, stacks = 3, slices = 7)
            }
        }
        // Forged iron tripod brazier stand & hanging iron cauldron pot over the embers
        mb.setMaterial(0.22f, 0.23f, 0.26f, PbrMaterialBank.MAT_DARK_IRON)
        for (i in 0 until 3) {
            val a = i * (2f * PI.toFloat() / 3f) + 0.4f
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(cos(a) * 0.58f, 0.02f, sin(a) * 0.58f, 0.028f, 0.028f),
                    SpineRing(0f, 1.14f, 0f, 0.022f, 0.022f)
                ),
                sides = 6
            )
        }
        mb.addEllipsoid(0f, 0.56f, 0f, 0.23f, 0.18f, 0.23f, stacks = 5, slices = 10)
        // Cauldron forged iron collar rim & hanging hook chain
        mb.addSmoothLoft(
            cx = 0f, cy = 0.68f, cz = 0f,
            rings = listOf(LoftRing(0f, 0.17f, 0.17f), LoftRing(0.04f, 0.19f, 0.19f)),
            sides = 10
        )
        mb.addBox(0f, 0.90f, 0f, 0.022f, 0.22f, 0.022f)
        // Scorched ash mound beneath the coals
        mb.setMaterial(0.24f, 0.22f, 0.21f, PbrMaterialBank.MAT_ROCK_SAND)
        mb.addEllipsoid(0f, 0.04f, 0f, 0.48f, 0.07f, 0.48f, stacks = 4, slices = 10)
        // Charred stacked timber logs
        mb.setMaterial(0.25f, 0.16f, 0.09f, PbrMaterialBank.MAT_WOOD_LEATHER)
        for (i in 0 until 6) {
            val a = i * (PI.toFloat() * 0.167f) + 0.2f
            mb.addLoftAlongSpine(
                rings = listOf(
                    SpineRing(cos(a) * 0.45f, 0.06f, sin(a) * 0.45f, 0.070f, 0.070f, aoShade = 0.85f),
                    SpineRing(cos(a) * 0.04f, 0.24f, sin(a) * 0.04f, 0.058f, 0.058f, aoShade = 0.96f),
                    SpineRing(-cos(a) * 0.40f, 0.07f, -sin(a) * 0.40f, 0.064f, 0.064f, aoShade = 0.85f)
                ),
                sides = 7
            )
        }
        // Rich glowing ember mound core + scattered hot coal chunks
        mb.setMaterial(0.98f, 0.44f, 0.12f, PbrMaterialBank.MAT_GOLD)
        mb.addEllipsoid(0f, 0.09f, 0f, 0.36f, 0.10f, 0.36f, stacks = 4, slices = 10)
        for (cIdx in 0 until 5) {
            val ca = cIdx * 1.2566f + 0.4f
            mb.addEllipsoid(cos(ca) * 0.20f, 0.16f, sin(ca) * 0.20f, 0.07f, 0.05f, 0.06f, stacks = 3, slices = 6)
        }
        return mb.buildVertexArray()
    }

    private fun buildSpokedMarketCart(): FloatArray {
        val mb = SculptMeshBuilder()
        mb.setMaterial(0.48f, 0.33f, 0.18f, PbrMaterialBank.MAT_WOOD_LEATHER)
        // Cart plank bed & slatted side rails
        mb.addBox(0f, 0.48f, 0f, 0.96f, 0.06f, 0.62f, uvScale = 2.0f)
        mb.addBox(0f, 0.72f,  0.58f, 0.94f, 0.18f, 0.04f, uvScale = 2.0f)
        mb.addBox(0f, 0.72f, -0.58f, 0.94f, 0.18f, 0.04f, uvScale = 2.0f)
        mb.addBox(-0.92f, 0.72f, 0f, 0.04f, 0.18f, 0.56f, uvScale = 2.0f)
        // Side-rail stakes, iron axle beam & front wooden prop stand leg
        for (sx in listOf(-0.88f, -0.32f, 0.32f, 0.88f)) {
            mb.addBox(sx, 0.76f,  0.60f, 0.04f, 0.26f, 0.04f)
            mb.addBox(sx, 0.76f, -0.60f, 0.04f, 0.26f, 0.04f)
        }
        mb.addBox(0.92f, 0.24f, 0.40f, 0.04f, 0.24f, 0.04f)
        mb.addBox(0.92f, 0.24f, -0.40f, 0.04f, 0.24f, 0.04f)
        mb.setMaterial(0.34f, 0.36f, 0.40f, PbrMaterialBank.MAT_DARK_IRON)
        mb.addBox(-0.05f, 0.42f, 0f, 0.055f, 0.055f, 0.76f)
        mb.setMaterial(0.48f, 0.33f, 0.18f, PbrMaterialBank.MAT_WOOD_LEATHER)
        // Draft shafts extending forward
        mb.addBox(1.42f, 0.48f,  0.42f, 0.56f, 0.045f, 0.045f)
        mb.addBox(1.42f, 0.48f, -0.42f, 0.56f, 0.045f, 0.045f)
        // Twin wooden wheels with iron rims & spokes
        for (wz in listOf(-0.68f, 0.68f)) {
            mb.setMaterial(0.38f, 0.26f, 0.14f, PbrMaterialBank.MAT_WOOD_LEATHER)
            mb.addSmoothLoft(
                cx = -0.05f, cy = 0.42f, cz = wz,
                rings = listOf(LoftRing(-0.05f, 0.42f, 0.42f), LoftRing(0.05f, 0.42f, 0.42f)),
                sides = 14, capBottom = false, capTop = false
            )
            mb.setMaterial(0.34f, 0.36f, 0.40f, PbrMaterialBank.MAT_DARK_IRON)
            mb.addSmoothLoft(
                cx = -0.05f, cy = 0.42f, cz = wz,
                rings = listOf(LoftRing(-0.06f, 0.435f, 0.435f), LoftRing(0.06f, 0.435f, 0.435f)),
                sides = 14, capBottom = false, capTop = false
            )
            mb.addEllipsoid(-0.05f, 0.42f, wz, 0.10f, 0.10f, 0.08f, stacks = 4, slices = 8)
            mb.setMaterial(0.46f, 0.32f, 0.18f, PbrMaterialBank.MAT_WOOD_LEATHER)
            for (sp in 0 until 4) {
                val ang = sp * (PI.toFloat() * 0.25f)
                val dx = cos(ang) * 0.40f
                val dy = sin(ang) * 0.40f
                mb.addLoftAlongSpine(
                    rings = listOf(
                        SpineRing(-0.05f - dx, 0.42f - dy, wz, 0.025f, 0.025f),
                        SpineRing(-0.05f + dx, 0.42f + dy, wz, 0.025f, 0.025f)
                    ),
                    sides = 6
                )
            }
        }
        // Grain sacks & rope tie-down cargo inside cart
        mb.setMaterial(0.84f, 0.78f, 0.64f, PbrMaterialBank.MAT_CLOTH)
        mb.addEllipsoid(-0.34f, 0.68f, -0.18f, 0.34f, 0.18f, 0.22f, stacks = 5, slices = 8)
        mb.addEllipsoid( 0.24f, 0.66f,  0.14f, 0.30f, 0.16f, 0.24f, stacks = 5, slices = 8)
        mb.setMaterial(0.76f, 0.64f, 0.42f, PbrMaterialBank.MAT_LEATHER)
        mb.addBox(-0.05f, 0.80f, 0f, 0.03f, 0.03f, 0.62f)
        return mb.buildVertexArray()
    }

    private fun buildShrubCluster(): FloatArray {
        val mb = SculptMeshBuilder()
        val blobs = listOf(
            Triple(0f, 0.46f, 0f) to floatArrayOf(0.92f, 0.60f, 0.86f, 0.78f),
            Triple(0.60f, 0.33f, 0.32f) to floatArrayOf(0.64f, 0.48f, 0.60f, 0.68f),
            Triple(-0.54f, 0.39f, -0.24f) to floatArrayOf(0.58f, 0.50f, 0.54f, 0.92f),
            Triple(-0.18f, 0.31f, 0.56f) to floatArrayOf(0.48f, 0.38f, 0.46f, 0.84f),
            // Lower splayed ground-hugging cushions for grounded silhouette
            Triple(0.32f, 0.22f, -0.58f) to floatArrayOf(0.56f, 0.30f, 0.52f, 0.64f),
            Triple(-0.68f, 0.20f, 0.26f) to floatArrayOf(0.50f, 0.28f, 0.48f, 0.72f),
            Triple(0.14f, 0.20f, 0.76f) to floatArrayOf(0.46f, 0.24f, 0.42f, 0.74f)
        )
        blobs.forEachIndexed { idx, (pos, p) ->
            val tone = p[3]
            val rx = p[0]; val ry = p[1]; val rz = p[2]
            val ph = idx * 1.4f
            mb.setMaterial(tone * 0.78f, tone * 0.98f, tone * 0.62f, PbrMaterialBank.MAT_FOLIAGE_CARD)
            mb.addSculptedLoft(
                cx = pos.first, cy = pos.second - ry * 0.45f, cz = pos.third,
                rings = listOf(
                    SculptedRing(0.0f, rx * 0.52f, rz * 0.52f, aoShade = 0.46f),
                    SculptedRing(ry * 0.42f, rx * 1.06f, rz * 1.04f, aoShade = 0.76f),
                    SculptedRing(ry * 0.90f, rx * 0.80f, rz * 0.78f, aoShade = 0.98f),
                    SculptedRing(ry * 1.24f, rx * 0.14f, rz * 0.14f, aoShade = 1.06f)
                ),
                sides = 9, uvTileU = 2.4f, uvTileV = 1.8f,
                radialOffsetFn = { rIdx, theta ->
                    val leaf = sin(theta * 5f + ph) * 0.24f + cos(theta * 3f - ph) * 0.14f
                    leaf * (if (rIdx == 1) 1f else 0.55f)
                }
            )
        }
        // Delicate wild berry & blossom flecks nestled on sun-facing shrub clusters
        val berries = listOf(
            floatArrayOf(0.24f, 0.70f, 0.54f, 0.88f, 0.22f, 0.20f),
            floatArrayOf(-0.36f, 0.64f, 0.26f, 0.96f, 0.82f, 0.34f),
            floatArrayOf(0.62f, 0.49f, -0.10f, 0.98f, 0.94f, 0.84f),
            floatArrayOf(-0.14f, 0.78f, -0.28f, 0.86f, 0.24f, 0.20f),
            floatArrayOf(0.42f, 0.53f, 0.42f, 0.96f, 0.86f, 0.38f),
            floatArrayOf(-0.56f, 0.54f, -0.44f, 0.98f, 0.92f, 0.80f),
            floatArrayOf(0.50f, 0.38f, -0.52f, 0.88f, 0.24f, 0.22f),
            floatArrayOf(-0.62f, 0.34f, 0.38f, 0.95f, 0.80f, 0.30f),
            floatArrayOf(0.18f, 0.36f, 0.76f, 0.98f, 0.96f, 0.88f)
        )
        for (b in berries) {
            mb.setMaterial(b[3], b[4], b[5], PbrMaterialBank.MAT_CLOTH)
            mb.addEllipsoid(b[0], b[1], b[2], 0.058f, 0.058f, 0.058f, stacks = 3, slices = 6)
        }
        return mb.buildVertexArray()
    }
    }
}
