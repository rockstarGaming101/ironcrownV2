package com.example.ui.render3d

import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLContext
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.model.BattleBiome
import com.example.model.BattleObstacle
import com.example.model.BattleState
import com.example.model.BattleType
import com.example.model.BattleUnit
import com.example.model.CultureId
import com.example.model.FormationSelection
import com.example.model.ObstacleKind
import com.example.model.TroopFormation
import com.example.model.WeaponKind
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*
import kotlin.random.Random

data class BattleRenderSnapshot(
    val battle: BattleState,
    val followHero: Boolean,
    val userZoom: Float,
    val overviewTargetX: Float,
    val overviewTargetZ: Float,
    val camYawRad: Float
)

class Battle3DRenderer(private val appContext: Context) : GLSurfaceView.Renderer {

    @Volatile
    var snapshot: BattleRenderSnapshot? = null

    private var skyProg: MedievalShaders.SkyProgram? = null
    private var terrainProg: MedievalShaders.TerrainProgram? = null
    private var instProg: MedievalShaders.InstancedProgram? = null
    private var shadowInstProg: MedievalShaders.ShadowInstancedProgram? = null
    private var skinnedProg: MedievalShaders.SkinnedProgram? = null
    private var shadowSkinnedProg: MedievalShaders.ShadowSkinnedProgram? = null

    private var texBank: PbrMaterialBank? = null
    private var meshes: MedievalModelLibrary? = null
    private var skinnedBank: SkinnedModelBank? = null
    private var shadowFbo: ShadowMapFbo? = null
    private val postProcess = PostProcessPipeline()
    private val persistence = BattlefieldPersistence()

    // Up to 12 closest flickering dynamic fire/brazier/torch point lights illuminating armor, walls & ground
    private val ptLightPosRad = FloatArray(12 * 4)
    private val ptLightCol = FloatArray(12 * 4)
    private val ptLightDistSq = FloatArray(12)
    private var ptLightCount = 0
    private var curFocusX = 0f
    private var curFocusZ = 0f

    private var skyVao = 0
    private var skyVbo = 0
    private var terrainVao = 0
    private var terrainVbo = 0
    private var terrainIbo = 0
    private var terrainIndexCount = 0
    private var glContext: EGLContext = EGL14.EGL_NO_CONTEXT
    @Volatile
    var isSceneFullyReady = false
        private set
    private var glInitialized = false
    private var initStage = 0
    private var frameCounter = 0

    private var lastTerrainType: BattleType? = null
    private var lastTerrainBiome: BattleBiome? = null
    private var lastTerrainSeed: Int = 0
    private var lastTerrainW: Int = -1
    private var lastTerrainH: Int = -1
    private var cachedObstaclesRef: List<BattleObstacle>? = null
    private var cachedObstacleHeights = FloatArray(0)
    private val grassScatterData = FloatArray(7600 * 4)
    private var grassScatterCount = 0

    // Reusable per-frame instance batches (weapons, shields, projectiles, structures, props & flora)
    private val swordBatch = InstanceBatch(64)
    private val scimitarBatch = InstanceBatch(64)
    private val greatswordBatch = InstanceBatch(64)
    private val axeBatch = InstanceBatch(64)
    private val spearBatch = InstanceBatch(128)
    private val lanceBatch = InstanceBatch(96)
    private val bowBatch = InstanceBatch(64)
    private val crossbowBatch = InstanceBatch(64)
    private val glaiveBatch = InstanceBatch(64)
    private val falxBatch = InstanceBatch(48)
    private val maceBatch = InstanceBatch(64)
    private val halberdBatch = InstanceBatch(64)
    private val arrowBatch = InstanceBatch(480)
    private val boltBatch = InstanceBatch(240)
    private val javelinBatch = InstanceBatch(192)

    private val shieldHeaterBatch = InstanceBatch(128)
    private val shieldRoundBatch = InstanceBatch(128)
    private val shieldPaviseBatch = InstanceBatch(64)
    private val shieldKiteBatch = InstanceBatch(96)
    private val quiverBatch = InstanceBatch(64)

    private val treeOakBatch = InstanceBatch(128)
    private val treePineBatch = InstanceBatch(128)
    private val grassBatch = InstanceBatch(8400)
    private val rockBatch = InstanceBatch(960)
    private val propBarrelBatch = InstanceBatch(96)
    private val propCrateBatch = InstanceBatch(96)
    private val propHayBatch = InstanceBatch(72)
    private val propCampfireBatch = InstanceBatch(64)
    private val propCartBatch = InstanceBatch(28)
    private val propShrubBatch = InstanceBatch(144)
    private val propFenceBatch = InstanceBatch(96)
    private val propPalisadeBatch = InstanceBatch(96)
    private val marketStallBatch = InstanceBatch(72)
    private val troughBatch = InstanceBatch(28)
    private val wellBatch = InstanceBatch(16)
    private val dockBatch = InstanceBatch(16)
    private val bridgeBatch = InstanceBatch(32)
    private val villageBatch = InstanceBatch(32)
    private val castleBatch = InstanceBatch(24)
    private val townBatch = InstanceBatch(20)
    private val mountainBatch = InstanceBatch(68)

    private val siegeWallBatch = InstanceBatch(64)
    private val siegeCornerTowerBatch = InstanceBatch(40)
    private val siegeGateClosedBatch = InstanceBatch(4)
    private val siegeGateBrokenBatch = InstanceBatch(4)
    private val siegeTowerBatch = InstanceBatch(8)
    private val batteringRamBatch = InstanceBatch(4)
    private val longBannerBatch = InstanceBatch(64)
    private val bannerBatch = InstanceBatch(96)
    private val smokeBatch = InstanceBatch(5800)

    // Reusable pool of skeletal draw commands (populated once per frame; shared by shadow & main pass)
    private class SkinnedDrawCmd {
        var mesh: SkinnedModelBank.GpuSkinnedMesh? = null
        val modelMat = FloatArray(16)
        val jointMats = FloatArray(GlbAssetLoader.MAX_JOINTS * 16)
        var tintR = 1f
        var tintG = 1f
        var tintB = 1f
        var tintA = 0f
        var hitFlash = 0f
        var rimGlow = 0f
        var mudGrime = 0f
        var bloodStain = 0f
        var castShadow = true
    }

    private class UnitAnimState(
        var curClip: String = "idle",
        var curStartSec: Float = 0f,
        var curLoop: Boolean = true,
        var curRate: Float = 1f,
        var prevClip: String? = null,
        var prevStartSec: Float = 0f,
        var prevLoop: Boolean = true,
        var prevRate: Float = 1f,
        var blendDur: Float = 0.14f,
        var lastSeenSec: Float = 0f
    )

    private val humanoidAnimStates = HashMap<String, UnitAnimState>(256)
    private val horseAnimStates = HashMap<String, UnitAnimState>(128)

    private val skinnedCmds = ArrayList<SkinnedDrawCmd>(256)
    private var skinnedCmdCount = 0
    private var skinnedSortIdx = IntArray(256)

    private val scratchJointLocal = FloatArray(16)
    private val scratchJointWorld = FloatArray(GlbAssetLoader.MAX_JOINTS * 16)
    private val tmpHandRMat = FloatArray(16)
    private val tmpHandLMat = FloatArray(16)
    private val tmpMatA = FloatArray(16)
    private val tmpMatB = FloatArray(16)
    private val tmpMatC = FloatArray(16)

    private val viewMat = FloatArray(16)
    private val projMat = FloatArray(16)
    private val vpMat = FloatArray(16)
    private val invVpMat = FloatArray(16)
    private val lightViewMat = FloatArray(16)
    private val lightProjMat = FloatArray(16)
    private val lightVpMat = FloatArray(16)
    private val camPos = FloatArray(3)
    // Crisp golden-hour raking sun for dramatic directional shadows across terrain and armor facets
    private val sunDir = floatArrayOf(0.72f, 0.44f, 0.54f)
    private val frustumPlanes = Array(6) { FloatArray(4) }

    private var viewW = 1920
    private var viewH = 1080
    private val startNs = System.nanoTime()
    private var shadowRenderedOnce = false
    private var lastShadowFocusX = -9999f
    private var lastShadowFocusZ = -9999f
    private var lastShadowRadius = -1f
    private var dummyScarTexId = 0
    private val tmpA = FloatArray(3)
    private val tmpB = FloatArray(3)
    private val tmpVecA = FloatArray(4)
    private val tmpVecB = FloatArray(4)
    private val tmpVecC = FloatArray(4)

    private val earthClothPalette = floatArrayOf(
        0.42f, 0.36f, 0.28f,
        0.37f, 0.50f, 0.47f,
        0.48f, 0.34f, 0.26f,
        0.27f, 0.29f, 0.33f,
        0.52f, 0.45f, 0.33f,
        0.39f, 0.27f, 0.24f
    )
    private val siegeTownOffsets = floatArrayOf(-520f, -380f, -195f, 195f, 380f, 520f)
    private val signPair = floatArrayOf(-1f, 1f)
    private val bridgeFractions = floatArrayOf(0.30f, 0.50f, 0.70f)

    // Preallocated per-biome photorealistic golden-hour lighting tables (zenithRGB, horizonRGB, sunRGB, ambientSkyRGB, fogRGB)
    private val litSnowTundra = floatArrayOf(0.28f, 0.42f, 0.64f, 0.72f, 0.78f, 0.86f, 2.05f, 2.00f, 1.96f, 0.44f, 0.50f, 0.62f, 0.68f, 0.74f, 0.82f)
    private val litDesert = floatArrayOf(0.30f, 0.46f, 0.68f, 0.82f, 0.74f, 0.60f, 2.35f, 2.00f, 1.56f, 0.44f, 0.46f, 0.54f, 0.78f, 0.70f, 0.58f)
    private val litHighlands = floatArrayOf(0.28f, 0.42f, 0.62f, 0.68f, 0.74f, 0.82f, 2.10f, 1.94f, 1.68f, 0.42f, 0.48f, 0.58f, 0.64f, 0.70f, 0.78f)
    private val litForest = floatArrayOf(0.26f, 0.42f, 0.60f, 0.68f, 0.74f, 0.80f, 2.08f, 1.92f, 1.66f, 0.42f, 0.49f, 0.58f, 0.64f, 0.71f, 0.76f)
    private val litSteppe = floatArrayOf(0.28f, 0.44f, 0.66f, 0.80f, 0.76f, 0.64f, 2.28f, 1.98f, 1.58f, 0.42f, 0.48f, 0.58f, 0.76f, 0.71f, 0.62f)
    private val litCoastalRiver = floatArrayOf(0.26f, 0.44f, 0.66f, 0.70f, 0.76f, 0.84f, 2.16f, 1.96f, 1.68f, 0.44f, 0.50f, 0.62f, 0.66f, 0.73f, 0.80f)
    private val litPlains = floatArrayOf(0.26f, 0.44f, 0.66f, 0.72f, 0.77f, 0.84f, 2.25f, 1.98f, 1.62f, 0.42f, 0.48f, 0.60f, 0.66f, 0.72f, 0.79f)

    private val allBatches by lazy {
        listOf(
            swordBatch, scimitarBatch, greatswordBatch, axeBatch, spearBatch, lanceBatch, bowBatch, crossbowBatch,
            glaiveBatch, falxBatch, maceBatch, halberdBatch, arrowBatch, boltBatch, javelinBatch,
            shieldHeaterBatch, shieldRoundBatch, shieldPaviseBatch, shieldKiteBatch, quiverBatch,
            treeOakBatch, treePineBatch, grassBatch, rockBatch,
            propBarrelBatch, propCrateBatch, propHayBatch, propCampfireBatch, propCartBatch, propShrubBatch, propFenceBatch, propPalisadeBatch,
            marketStallBatch, troughBatch, wellBatch, dockBatch, bridgeBatch, villageBatch, castleBatch, townBatch, mountainBatch,
            siegeWallBatch, siegeCornerTowerBatch, siegeGateClosedBatch, siegeGateBrokenBatch,
            siegeTowerBatch, batteringRamBatch, longBannerBatch, bannerBatch, smokeBatch
        )
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val curCtx = EGL14.eglGetCurrentContext()
        if (curCtx == EGL14.EGL_NO_CONTEXT) return
        if (curCtx == glContext) {
            releaseGlResources()
        } else {
            resetGlReferences()
        }
        glContext = curCtx
        glInitialized = false
        initStage = 0
        frameCounter = 0

        GLES30.glClearColor(0.38f, 0.64f, 0.88f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
    }

    private fun stepGlInit(battleForTerrain: BattleState?) {
        if (glInitialized) return
        when (initStage) {
            0 -> {
                skyProg = MedievalShaders.SkyProgram()
                dummyScarTexId = MedievalShaders.createDummy2DTexture()
                shadowRenderedOnce = false
                lastShadowFocusX = -9999f

                val quad = floatArrayOf(-1f, -1f, 1f, -1f, 1f, 1f, -1f, -1f, 1f, 1f, -1f, 1f)
                val vao = IntArray(1)
                GLES30.glGenVertexArrays(1, vao, 0)
                skyVao = vao[0]
                skyVbo = MedievalShaders.uploadStaticFloatBuffer(quad).first
                GLES30.glBindVertexArray(skyVao)
                GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, skyVbo)
                GLES30.glEnableVertexAttribArray(0)
                GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
                GLES30.glBindVertexArray(0)

                val sl = sqrt(sunDir[0] * sunDir[0] + sunDir[1] * sunDir[1] + sunDir[2] * sunDir[2])
                sunDir[0] /= sl; sunDir[1] /= sl; sunDir[2] /= sl
                initStage = 1
            }
            1 -> {
                shadowFbo = ShadowMapFbo(2048)
                initStage = 2
            }
            2 -> {
                terrainProg = MedievalShaders.TerrainProgram()
                initStage = 3
            }
            3 -> {
                instProg = MedievalShaders.InstancedProgram()
                shadowInstProg = MedievalShaders.ShadowInstancedProgram()
                initStage = 4
            }
            4 -> {
                skinnedProg = MedievalShaders.SkinnedProgram()
                shadowSkinnedProg = MedievalShaders.ShadowSkinnedProgram()
                initStage = 5
            }
            5 -> {
                texBank = PbrMaterialBank(appContext, deferredUpload = true)
                initStage = 6
            }
            6 -> {
                meshes = MedievalModelLibrary(appContext, deferredUpload = true)
                skinnedBank = SkinnedModelBank(appContext)
                initStage = 7
            }
            7 -> {
                if (texBank?.uploadNextStage() != false) {
                    initStage = 8
                }
            }
            8 -> {
                if (battleForTerrain != null) {
                    rebuildTerrainAndScatter(battleForTerrain)
                    lastTerrainType = battleForTerrain.battleType
                    lastTerrainBiome = battleForTerrain.biome
                    lastTerrainSeed = battleForTerrain.terrainSeed
                    lastTerrainW = battleForTerrain.arenaWidth.toInt()
                    lastTerrainH = battleForTerrain.arenaHeight.toInt()
                    initStage = 9
                }
            }
            9 -> {
                if (meshes?.uploadNextBatch(maxMeshes = 2, maxBudgetNs = 2_500_000L) != false) {
                    initStage = 10
                    glInitialized = true
                }
            }
        }
    }

    private fun resetGlReferences() {
        allBatches.forEach { it.resetGl() }
        skinnedCmdCount = 0
        terrainVao = 0; terrainVbo = 0; terrainIbo = 0; terrainIndexCount = 0
        lastTerrainType = null; lastTerrainBiome = null; lastTerrainW = -1; lastTerrainH = -1
        cachedObstaclesRef = null
        shadowRenderedOnce = false
        skyVao = 0; skyVbo = 0
        dummyScarTexId = 0
        skyProg = null
        terrainProg = null
        instProg = null
        shadowInstProg = null
        skinnedProg = null
        shadowSkinnedProg = null
        texBank = null
        meshes = null
        skinnedBank = null
        shadowFbo = null
        postProcess.resetGl()
        persistence.resetGl()
        isSceneFullyReady = false
        glInitialized = false
        initStage = 0
        frameCounter = 0
        glContext = EGL14.EGL_NO_CONTEXT
    }

    fun releaseGlResources() {
        val sameCtx = isSameValidGlContext(glContext)
        if (sameCtx) {
            allBatches.forEach { it.release() }
            if (terrainVao != 0 && GLES30.glIsVertexArray(terrainVao)) GLES30.glDeleteVertexArrays(1, intArrayOf(terrainVao), 0)
            if (terrainVbo != 0 && GLES30.glIsBuffer(terrainVbo)) GLES30.glDeleteBuffers(1, intArrayOf(terrainVbo), 0)
            if (terrainIbo != 0 && GLES30.glIsBuffer(terrainIbo)) GLES30.glDeleteBuffers(1, intArrayOf(terrainIbo), 0)
            if (skyVao != 0 && GLES30.glIsVertexArray(skyVao)) GLES30.glDeleteVertexArrays(1, intArrayOf(skyVao), 0)
            if (skyVbo != 0 && GLES30.glIsBuffer(skyVbo)) GLES30.glDeleteBuffers(1, intArrayOf(skyVbo), 0)
            MedievalShaders.deleteTexture(dummyScarTexId)
            skyProg?.let { MedievalShaders.deleteProgram(it.programId) }
            terrainProg?.let { MedievalShaders.deleteProgram(it.programId) }
            instProg?.let { MedievalShaders.deleteProgram(it.programId) }
            shadowInstProg?.let { MedievalShaders.deleteProgram(it.programId) }
            skinnedProg?.let { MedievalShaders.deleteProgram(it.programId) }
            shadowSkinnedProg?.let { MedievalShaders.deleteProgram(it.programId) }
            texBank?.release()
            meshes?.release()
            skinnedBank?.release()
            shadowFbo?.release()
            postProcess.release()
            persistence.releaseGl()
        }
        resetGlReferences()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewW = width.coerceAtLeast(1)
        viewH = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewW, viewH)
    }

    override fun onDrawFrame(gl: GL10?) {
        val frameStartNs = System.nanoTime()
        if (!hasValidGlContext()) return
        if (frameCounter < 2) {
            frameCounter++
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            return
        }
        frameCounter++
        val snap = snapshot
        if (!glInitialized) {
            stepGlInit(snap?.battle)
        }
        if (snap == null) {
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            return
        }
        val battle = snap.battle
        val timeSec = (frameStartNs - startNs) / 1_000_000_000f

        val hero = battle.heroUnit
        val shakeAmp = if (battle.screenShakeTimer > 0f) (battle.screenShakeTimer * 18f).coerceAtMost(7f) else 0f
        val shakeX = if (shakeAmp > 0f) (Random.nextFloat() * 2f - 1f) * shakeAmp else 0f
        val shakeY = if (shakeAmp > 0f) (Random.nextFloat() * 2f - 1f) * shakeAmp else 0f

        WorldMath.buildBattleCameraMatrices(
            battleType = battle.battleType,
            arenaW = battle.arenaWidth,
            arenaH = battle.arenaHeight,
            followHero = snap.followHero,
            heroX = hero?.x ?: (battle.arenaWidth * 0.5f),
            heroZ = hero?.y ?: (battle.arenaHeight * 0.5f),
            userZoom = snap.userZoom,
            overviewTargetX = snap.overviewTargetX,
            overviewTargetZ = snap.overviewTargetZ,
            camYawRad = snap.camYawRad,
            shakeOffsetX = shakeX,
            shakeOffsetY = shakeY,
            viewW = viewW.toFloat(),
            viewH = viewH.toFloat(),
            outView = viewMat,
            outProj = projMat,
            outViewProj = vpMat,
            outCamPos = camPos,
            heroMounted = hero?.isMounted ?: true,
            heroFacingRad = hero?.facingAngle ?: -PI.toFloat() * 0.5f
        )
        WorldMath.extractFrustumPlanes(vpMat, frustumPlanes)

        val focusX = if (snap.followHero && hero != null) hero.x else snap.overviewTargetX
        val focusZ = if (snap.followHero && hero != null) hero.y else snap.overviewTargetZ
        val focusY = WorldMath.battleTerrainHeight(battle.battleType, focusX, focusZ, battle.arenaWidth, battle.arenaHeight, battle.biome, battle.terrainSeed)
        val shadowRadius = if (snap.followHero) 102f else (162f / snap.userZoom.coerceIn(0.38f, 2.4f)).coerceIn(72f, 255f)
        val animTimeSec = if (battle.isPaused) battle.elapsedSeconds else timeSec

        val sfbo = shadowFbo
        val bank = texBank
        val lib = meshes
        val sp = shadowInstProg
        val skp = shadowSkinnedProg
        val sk = skyProg
        val tp = terrainProg
        val ip = instProg
        val skn = skinnedProg

        val fullSceneReady = glInitialized && bank != null && bank.isFullyUploaded && lib != null && lib.isFullyUploaded
        isSceneFullyReady = fullSceneReady
        if (fullSceneReady) {
            val tw = battle.arenaWidth.toInt()
            val th = battle.arenaHeight.toInt()
            if (battle.battleType != lastTerrainType ||
                battle.biome != lastTerrainBiome ||
                battle.terrainSeed != lastTerrainSeed ||
                tw != lastTerrainW ||
                th != lastTerrainH
            ) {
                rebuildTerrainAndScatter(battle)
                lastTerrainType = battle.battleType
                lastTerrainBiome = battle.biome
                lastTerrainSeed = battle.terrainSeed
                lastTerrainW = tw
                lastTerrainH = th
                cachedObstaclesRef = null
                shadowRenderedOnce = false
                humanoidAnimStates.clear()
                horseAnimStates.clear()
            }

            persistence.update(battle, animTimeSec)
            populateSceneInstances(battle, animTimeSec, snap.followHero, focusX, focusZ)

            val runShadow = false
            shadowRenderedOnce = true

            // 1) Shadow Pass disabled (all shadows removed)
            if (runShadow && sfbo != null && sfbo.isValid && sp != null && sp.programId != 0) {
                WorldMath.buildSunLightVp(focusX, focusY, focusZ, sunDir, shadowRadius, lightViewMat, lightProjMat, lightVpMat)
                lastShadowFocusX = focusX
                lastShadowFocusZ = focusZ
                lastShadowRadius = shadowRadius
                shadowRenderedOnce = true

                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, sfbo.fboId)
                GLES30.glViewport(0, 0, sfbo.size, sfbo.size)
                GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
                GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
                GLES30.glPolygonOffset(2.0f, 3.0f)

                GLES30.glUseProgram(sp.programId)
                GLES30.glUniformMatrix4fv(sp.uLightVpLoc, 1, false, lightVpMat, 0)
                GLES30.glUniform1f(sp.uTimeLoc, animTimeSec)
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, bank!!.textureArrayId)
                GLES30.glUniform1i(sp.uTexArrayLoc, 0)

                drawOpaqueBatches(lib!!, includeColor = false)
                GLES30.glDisable(GLES30.GL_CULL_FACE)
                treeOakBatch.drawInstanced(lib.treeOak, false)
                treePineBatch.drawInstanced(lib.treePine, false)
                propShrubBatch.drawInstanced(lib.propShrub, false)
                GLES30.glEnable(GLES30.GL_CULL_FACE)

                if (skp != null && skp.programId != 0 && skinnedCmdCount > 0) {
                    drawSkinnedShadowPass(skp)
                }

                GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            }
        }

        // 2) Main Forward Pass (true linear HDR into PostProcessPipeline FBO once scene is ready, else direct SDR fallback)
        val useHdr = if (fullSceneReady) postProcess.stepInit(viewW, viewH) else false
        if (useHdr) {
            postProcess.beginSceneCapture()
        } else {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, viewW, viewH)
        }
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val isOvercastBiome = battle.biome == BattleBiome.FOREST ||
            battle.biome == BattleBiome.HIGHLANDS ||
            battle.biome == BattleBiome.COASTAL_RIVER
        // zenithRGB, horizonRGB, sunRGB, ambientSkyRGB, fogRGB
        val biomeLit = when (battle.biome) {
            BattleBiome.SNOW_TUNDRA -> litSnowTundra
            BattleBiome.DESERT -> litDesert
            BattleBiome.HIGHLANDS -> litHighlands
            BattleBiome.FOREST -> litForest
            BattleBiome.STEPPE -> litSteppe
            BattleBiome.COASTAL_RIVER -> litCoastalRiver
            BattleBiome.PLAINS -> litPlains
        }

        if (sk != null && sk.programId != 0 && skyVao != 0 && Matrix.invertM(invVpMat, 0, vpMat, 0)) {
            GLES30.glDepthMask(false)
            GLES30.glDisable(GLES30.GL_CULL_FACE)
            GLES30.glUseProgram(sk.programId)
            GLES30.glUniformMatrix4fv(sk.uInvVpLoc, 1, false, invVpMat, 0)
            GLES30.glUniform3fv(sk.uSunDirLoc, 1, sunDir, 0)
            GLES30.glUniform3f(sk.uZenithColorLoc, biomeLit[0], biomeLit[1], biomeLit[2])
            GLES30.glUniform3f(sk.uHorizonColorLoc, biomeLit[3], biomeLit[4], biomeLit[5])
            GLES30.glUniform1f(sk.uTimeLoc, animTimeSec)
            GLES30.glUniform1f(sk.uLinearHdrLoc, if (useHdr) 1f else 0f)
            GLES30.glBindVertexArray(skyVao)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
            GLES30.glBindVertexArray(0)
            GLES30.glDepthMask(true)
            GLES30.glEnable(GLES30.GL_CULL_FACE)
        }

        val fogDens = if (isOvercastBiome) {
            if (snap.followHero) 0.00062f else 0.00020f
        } else {
            if (snap.followHero) 0.00038f else 0.00014f
        }
        val isSiege = battle.battleType == BattleType.SIEGE_ASSAULT || battle.battleType == BattleType.SIEGE_DEFENSE
        val rainWetness = if (snap.followHero) {
            if (isOvercastBiome) 0.16f else if (isSiege) 0.08f else 0.0f
        } else {
            if (isOvercastBiome) 0.10f else if (isSiege) 0.05f else 0.0f
        }
        val waterLevel = WorldMath.battleWaterLevel(battle.battleType, battle.biome)

        // Terrain (with crisp flat-shaded facets + subtle persistent combat scar tint)
        if (bank != null && bank.isAlbedoReady && tp != null && tp.programId != 0 && terrainVao != 0 && terrainIndexCount > 0) {
            GLES30.glUseProgram(tp.programId)
            GLES30.glUniformMatrix4fv(tp.uVpLoc, 1, false, vpMat, 0)
            GLES30.glUniformMatrix4fv(tp.uLightVpLoc, 1, false, lightVpMat, 0)
            GLES30.glUniform3fv(tp.uCamPosLoc, 1, camPos, 0)
            GLES30.glUniform3fv(tp.uSunDirLoc, 1, sunDir, 0)
            GLES30.glUniform3f(tp.uSunColorLoc, biomeLit[6], biomeLit[7], biomeLit[8])
            GLES30.glUniform3f(tp.uAmbientSkyLoc, biomeLit[9], biomeLit[10], biomeLit[11])
            GLES30.glUniform3f(tp.uAmbientGroundLoc, 0.18f, 0.19f, 0.18f)
            GLES30.glUniform3f(tp.uFogColorLoc, biomeLit[12], biomeLit[13], biomeLit[14])
            GLES30.glUniform1f(tp.uFogDensityLoc, fogDens)
            GLES30.glUniform1f(tp.uUvScaleLoc, 0.122f)
            GLES30.glUniform1f(tp.uTimeLoc, animTimeSec)
            GLES30.glUniform1f(tp.uWaterLevelLoc, waterLevel)
            GLES30.glUniform2f(tp.uArenaSizeLoc, battle.arenaWidth, battle.arenaHeight)
            GLES30.glUniform1f(tp.uHasScarMapLoc, if (persistence.scarTexId != 0) 1f else 0f)
            GLES30.glUniform1f(tp.uRainWetnessLoc, rainWetness)
            GLES30.glUniform1f(tp.uLinearHdrLoc, if (useHdr) 1f else 0f)
            GLES30.glUniform1i(tp.uPointLightCountLoc, ptLightCount)
            if (ptLightCount > 0) {
                GLES30.glUniform4fv(tp.uPointLightPosRadLoc, 12, ptLightPosRad, 0)
                GLES30.glUniform4fv(tp.uPointLightColLoc, 12, ptLightCol, 0)
            }

            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, bank.textureArrayId)
            GLES30.glUniform1i(tp.uTexArrayLoc, 0)

            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sfbo?.depthTexId ?: dummyScarTexId)
            GLES30.glUniform1i(tp.uShadowMapLoc, 1)

            GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, bank.pbrParamArrayId)
            GLES30.glUniform1i(tp.uPbrArrayLoc, 2)

            // CRITICAL: Always bind uScarMap to unit 3 so sampler2D never collides with sampler2DArray on unit 0
            GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (persistence.scarTexId != 0) persistence.scarTexId else dummyScarTexId)
            GLES30.glUniform1i(tp.uScarMapLoc, 3)

            GLES30.glBindVertexArray(terrainVao)
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, terrainIndexCount, GLES30.GL_UNSIGNED_INT, 0)
            GLES30.glBindVertexArray(0)
        }

        if (fullSceneReady) {
            // Rigged Skinned Soldiers & Warhorses
            if (skn != null && skn.programId != 0 && skinnedCmdCount > 0) {
                drawSkinnedMainPass(skn, bank!!, sfbo?.depthTexId ?: dummyScarTexId, fogDens, biomeLit, useHdr, animTimeSec, rainWetness)
            }
            // Instanced Weapons, Shields, Siege Structures, Props & Flora
            if (ip != null && ip.programId != 0 && lib != null) {
                GLES30.glUseProgram(ip.programId)
                GLES30.glUniformMatrix4fv(ip.uVpLoc, 1, false, vpMat, 0)
                GLES30.glUniformMatrix4fv(ip.uLightVpLoc, 1, false, lightVpMat, 0)
                GLES30.glUniform3fv(ip.uCamPosLoc, 1, camPos, 0)
                GLES30.glUniform3fv(ip.uSunDirLoc, 1, sunDir, 0)
                GLES30.glUniform3f(ip.uSunColorLoc, biomeLit[6], biomeLit[7], biomeLit[8])
                GLES30.glUniform3f(ip.uAmbientSkyLoc, biomeLit[9], biomeLit[10], biomeLit[11])
                GLES30.glUniform3f(ip.uAmbientGroundLoc, 0.18f, 0.19f, 0.18f)
                GLES30.glUniform3f(ip.uFogColorLoc, biomeLit[12], biomeLit[13], biomeLit[14])
                GLES30.glUniform1f(ip.uFogDensityLoc, fogDens)
                GLES30.glUniform1f(ip.uTimeLoc, animTimeSec)
                GLES30.glUniform1f(ip.uRainWetnessLoc, rainWetness)
                GLES30.glUniform1f(ip.uLinearHdrLoc, if (useHdr) 1f else 0f)
                GLES30.glUniform1i(ip.uPointLightCountLoc, ptLightCount)
                if (ptLightCount > 0) {
                    GLES30.glUniform4fv(ip.uPointLightPosRadLoc, 12, ptLightPosRad, 0)
                    GLES30.glUniform4fv(ip.uPointLightColLoc, 12, ptLightCol, 0)
                }

                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, bank!!.textureArrayId)
                GLES30.glUniform1i(ip.uTexArrayLoc, 0)

                GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sfbo?.depthTexId ?: dummyScarTexId)
                GLES30.glUniform1i(ip.uShadowMapLoc, 1)

                GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, bank.pbrParamArrayId)
                GLES30.glUniform1i(ip.uPbrArrayLoc, 2)

                drawOpaqueBatches(lib, includeColor = true)

                GLES30.glDisable(GLES30.GL_CULL_FACE)
                treeOakBatch.drawInstanced(lib.treeOak, true)
                treePineBatch.drawInstanced(lib.treePine, true)
                propShrubBatch.drawInstanced(lib.propShrub, true)
                grassBatch.drawInstanced(lib.grassTuft, true)
                arrowBatch.drawInstanced(lib.arrowMesh, true)
                boltBatch.drawInstanced(lib.boltMesh, true)
                javelinBatch.drawInstanced(lib.javelinMesh, true)

                if (smokeBatch.count > 0) {
                    GLES30.glEnable(GLES30.GL_BLEND)
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                    GLES30.glDepthMask(false)
                    smokeBatch.drawInstanced(lib.smokeQuad, true)
                    GLES30.glDepthMask(true)
                    GLES30.glDisable(GLES30.GL_BLEND)
                }
                GLES30.glEnable(GLES30.GL_CULL_FACE)
            }
        }

        // 3) Full-Frame Linear HDR Composite: Contact SSAO + 4-Level Dual-Kawase Bloom + Local Clarity + ACES Film Grade + CAS Sharpening
        if (useHdr) {
            postProcess.endAndComposite(
                bloomStrength = if (isOvercastBiome) 0.06f else 0.08f,
                sharpenStrength = 0.25f,
                exposure = 0.92f,
                nightFactor = 0f,
                aoStrength = 0f,
                clarityStrength = 0.04f,
                nearPlane = if (snap.followHero) 1.2f else 10f,
                farPlane = if (snap.followHero) 2800f else 4200f
            )
        }
    }

    private fun drawOpaqueBatches(lib: MedievalModelLibrary, includeColor: Boolean) {
        swordBatch.drawInstanced(lib.weaponSword, includeColor)
        scimitarBatch.drawInstanced(lib.weaponScimitar, includeColor)
        greatswordBatch.drawInstanced(lib.weaponGreatsword, includeColor)
        axeBatch.drawInstanced(lib.weaponAxe, includeColor)
        spearBatch.drawInstanced(lib.weaponSpear, includeColor)
        lanceBatch.drawInstanced(lib.weaponLance, includeColor)
        bowBatch.drawInstanced(lib.weaponBow, includeColor)
        crossbowBatch.drawInstanced(lib.weaponCrossbow, includeColor)
        glaiveBatch.drawInstanced(lib.weaponGlaive, includeColor)
        falxBatch.drawInstanced(lib.weaponFalx, includeColor)
        maceBatch.drawInstanced(lib.weaponMace, includeColor)
        halberdBatch.drawInstanced(lib.weaponHalberd, includeColor)

        shieldHeaterBatch.drawInstanced(lib.shieldHeater, includeColor)
        shieldRoundBatch.drawInstanced(lib.shieldRound, includeColor)
        shieldPaviseBatch.drawInstanced(lib.shieldPavise, includeColor)
        shieldKiteBatch.drawInstanced(lib.shieldKite, includeColor)
        quiverBatch.drawInstanced(lib.quiverMesh, includeColor)

        rockBatch.drawInstanced(lib.rockBoulder, includeColor)
        propBarrelBatch.drawInstanced(lib.propBarrel, includeColor)
        propCrateBatch.drawInstanced(lib.propCrate, includeColor)
        propHayBatch.drawInstanced(lib.propHayBale, includeColor)
        propCampfireBatch.drawInstanced(lib.propCampfire, includeColor)
        propCartBatch.drawInstanced(lib.propMarketCart, includeColor)
        propFenceBatch.drawInstanced(lib.propFence, includeColor)
        propPalisadeBatch.drawInstanced(lib.propPalisade, includeColor)
        marketStallBatch.drawInstanced(lib.propMarketStall, includeColor)
        troughBatch.drawInstanced(lib.propTrough, includeColor)
        wellBatch.drawInstanced(lib.propWell, includeColor)
        dockBatch.drawInstanced(lib.propDock, includeColor)
        bridgeBatch.drawInstanced(lib.campaignBridge, includeColor)
        villageBatch.drawInstanced(lib.campaignVillage, includeColor)
        castleBatch.drawInstanced(lib.campaignCastle, includeColor)
        townBatch.drawInstanced(lib.campaignTown, includeColor)
        mountainBatch.drawInstanced(lib.campaignMountain, includeColor)

        siegeWallBatch.drawInstanced(lib.siegeWallSection, includeColor)
        siegeCornerTowerBatch.drawInstanced(lib.siegeCornerTower, includeColor)
        siegeGateClosedBatch.drawInstanced(lib.siegeGateClosed, includeColor)
        siegeGateBrokenBatch.drawInstanced(lib.siegeGateBroken, includeColor)
        siegeTowerBatch.drawInstanced(lib.siegeTower, includeColor)
        batteringRamBatch.drawInstanced(lib.batteringRam, includeColor)
        longBannerBatch.drawInstanced(lib.longSiegeBanner, includeColor)
        bannerBatch.drawInstanced(lib.bannerFlag, includeColor)
    }

    private fun sortSkinnedCommandsByVao() {
        val n = skinnedCmdCount
        if (n <= 1) return
        if (skinnedSortIdx.size < n) {
            skinnedSortIdx = IntArray(n.coerceAtLeast(256))
        }
        for (i in 0 until n) skinnedSortIdx[i] = i
        // Fast insertion sort on small per-frame list
        for (i in 1 until n) {
            val keyIdx = skinnedSortIdx[i]
            val keyVao = skinnedCmds[keyIdx].mesh?.vaoId ?: 0
            var j = i - 1
            while (j >= 0 && (skinnedCmds[skinnedSortIdx[j]].mesh?.vaoId ?: 0) > keyVao) {
                skinnedSortIdx[j + 1] = skinnedSortIdx[j]
                j--
            }
            skinnedSortIdx[j + 1] = keyIdx
        }
    }

    private fun drawSkinnedShadowPass(sp: MedievalShaders.ShadowSkinnedProgram) {
        GLES30.glUseProgram(sp.programId)
        GLES30.glUniformMatrix4fv(sp.uLightVpLoc, 1, false, lightVpMat, 0)
        var boundVao = -1
        for (k in 0 until skinnedCmdCount) {
            val cmd = skinnedCmds[skinnedSortIdx[k]]
            if (!cmd.castShadow) continue
            val m = cmd.mesh ?: continue
            if (m.vaoId == 0 || m.indexCount <= 0) continue
            if (m.vaoId != boundVao) {
                GLES30.glBindVertexArray(m.vaoId)
                boundVao = m.vaoId
            }
            GLES30.glUniformMatrix4fv(sp.uModelLoc, 1, false, cmd.modelMat, 0)
            GLES30.glUniformMatrix4fv(sp.uJointMatsLoc, m.model.jointCount, false, cmd.jointMats, 0)
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, m.indexCount, GLES30.GL_UNSIGNED_INT, 0)
        }
        if (boundVao != -1) GLES30.glBindVertexArray(0)
    }

    private fun drawSkinnedMainPass(
        prog: MedievalShaders.SkinnedProgram,
        bank: PbrMaterialBank,
        shadowTexId: Int,
        fogDens: Float,
        biomeLit: FloatArray,
        useHdr: Boolean,
        animTimeSec: Float,
        rainWetness: Float
    ) {
        GLES30.glUseProgram(prog.programId)
        GLES30.glUniformMatrix4fv(prog.uVpLoc, 1, false, vpMat, 0)
        GLES30.glUniformMatrix4fv(prog.uLightVpLoc, 1, false, lightVpMat, 0)
        GLES30.glUniform3fv(prog.uCamPosLoc, 1, camPos, 0)
        GLES30.glUniform3fv(prog.uSunDirLoc, 1, sunDir, 0)
        GLES30.glUniform3f(prog.uSunColorLoc, biomeLit[6], biomeLit[7], biomeLit[8])
        GLES30.glUniform3f(prog.uAmbientSkyLoc, biomeLit[9], biomeLit[10], biomeLit[11])
        GLES30.glUniform3f(prog.uAmbientGroundLoc, 0.18f, 0.19f, 0.18f)
        GLES30.glUniform3f(prog.uFogColorLoc, biomeLit[12], biomeLit[13], biomeLit[14])
        GLES30.glUniform1f(prog.uFogDensityLoc, fogDens)
        GLES30.glUniform1f(prog.uTimeLoc, animTimeSec)
        GLES30.glUniform1f(prog.uRainWetnessLoc, rainWetness)
        GLES30.glUniform1f(prog.uLinearHdrLoc, if (useHdr) 1f else 0f)
        GLES30.glUniform1i(prog.uPointLightCountLoc, ptLightCount)
        if (ptLightCount > 0) {
            GLES30.glUniform4fv(prog.uPointLightPosRadLoc, 12, ptLightPosRad, 0)
            GLES30.glUniform4fv(prog.uPointLightColLoc, 12, ptLightCol, 0)
        }

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, bank.textureArrayId)
        GLES30.glUniform1i(prog.uTexArrayLoc, 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (shadowTexId != 0) shadowTexId else dummyScarTexId)
        GLES30.glUniform1i(prog.uShadowMapLoc, 1)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, bank.pbrParamArrayId)
        GLES30.glUniform1i(prog.uPbrArrayLoc, 2)

        var boundVao = -1
        for (k in 0 until skinnedCmdCount) {
            val cmd = skinnedCmds[skinnedSortIdx[k]]
            val m = cmd.mesh ?: continue
            if (m.vaoId == 0 || m.indexCount <= 0) continue
            if (m.vaoId != boundVao) {
                GLES30.glBindVertexArray(m.vaoId)
                boundVao = m.vaoId
            }
            GLES30.glUniformMatrix4fv(prog.uModelLoc, 1, false, cmd.modelMat, 0)
            GLES30.glUniformMatrix4fv(prog.uJointMatsLoc, m.model.jointCount, false, cmd.jointMats, 0)
            GLES30.glUniform4f(prog.uTintLoc, cmd.tintR, cmd.tintG, cmd.tintB, cmd.tintA)
            GLES30.glUniform4f(prog.uFxLoc, cmd.hitFlash, cmd.rimGlow, cmd.mudGrime, cmd.bloodStain)
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, m.indexCount, GLES30.GL_UNSIGNED_INT, 0)
        }
        if (boundVao != -1) GLES30.glBindVertexArray(0)
    }

    private fun acquireSkinnedCmd(): SkinnedDrawCmd {
        val idx = skinnedCmdCount++
        if (idx < skinnedCmds.size) return skinnedCmds[idx]
        return SkinnedDrawCmd().also { skinnedCmds.add(it) }
    }

    private fun populateSceneInstances(battle: BattleState, timeSec: Float, followHero: Boolean, focusX: Float, focusZ: Float) {
        allBatches.forEach { it.clear() }
        skinnedCmdCount = 0
        ptLightCount = 0
        curFocusX = focusX
        curFocusZ = focusZ
        skinnedBank?.beginFrame(maxUploads = 6)

        val w = battle.arenaWidth
        val h = battle.arenaHeight

        // Obstacles (trees & boulders) with cached terrain heights + subtle adjacent shrubs
        val obstacles = battle.obstacles
        if (cachedObstaclesRef !== obstacles || cachedObstacleHeights.size != obstacles.size) {
            cachedObstaclesRef = obstacles
            cachedObstacleHeights = FloatArray(obstacles.size) { idx ->
                val obs = obstacles[idx]
                WorldMath.battleTerrainHeight(battle.battleType, obs.x, obs.y, w, h, battle.biome, battle.terrainSeed)
            }
        }
        val obsHeights = cachedObstacleHeights
        for (idx in obstacles.indices) {
            val obs = obstacles[idx]
            val gy = obsHeights[idx]
            when (obs.kind) {
                ObstacleKind.TREE -> {
                    if (WorldMath.isSphereInFrustum(frustumPlanes, obs.x, gy + 18f, obs.y, 28f)) {
                        val sc = (obs.radius / 18f).coerceIn(3.6f, 6.2f)
                        val rot = ((obs.x * 0.13f + obs.y * 0.07f) % 6.28f)
                        if ((obs.x.toInt() + obs.y.toInt()) % 3 == 0) {
                            treePineBatch.add(obs.x, gy - 0.5f, obs.y, yawRad = rot, sx = sc, sy = sc * 1.12f, sz = sc, windPhase = obs.x * 0.05f, alphaFlag = 1f)
                        } else {
                            treeOakBatch.add(obs.x, gy - 0.5f, obs.y, yawRad = rot, sx = sc, sy = sc, sz = sc, windPhase = obs.y * 0.05f, alphaFlag = 1f)
                        }
                        smokeBatch.add(obs.x, gy + 0.25f, obs.y, yawRad = rot, sx = sc * 4.4f, sy = 1f, sz = sc * 4.4f, rimGlow = -1.0f, alphaFlag = 0.40f)
                        if (idx % 2 == 0) {
                            val sx = obs.x + cos(rot + 1.2f) * 9f
                            val sz = obs.y + sin(rot + 1.2f) * 9f
                            val sy = WorldMath.battleTerrainHeight(battle.battleType, sx, sz, w, h, battle.biome, battle.terrainSeed)
                            propShrubBatch.add(sx, sy - 0.15f, sz, yawRad = rot * 1.7f, sx = 3.2f, sy = 3.0f, sz = 3.2f, windPhase = sx * 0.06f)
                        }
                    }
                }
                ObstacleKind.ROCK -> {
                    if (WorldMath.isSphereInFrustum(frustumPlanes, obs.x, gy + 5f, obs.y, 16f)) {
                        val sc = (obs.radius / 7.5f).coerceIn(2.8f, 6.2f)
                        rockBatch.add(obs.x, gy - 0.4f, obs.y, yawRad = obs.x * 0.2f, sx = sc * 1.2f, sy = sc * 0.85f, sz = sc)
                        smokeBatch.add(obs.x, gy + 0.22f, obs.y, yawRad = obs.x * 0.2f, sx = sc * 2.8f, sy = 1f, sz = sc * 2.4f, rimGlow = -1.0f, alphaFlag = 0.36f)
                        if (idx % 3 == 0) {
                            val sx = obs.x - 6f
                            val sz = obs.y + 5f
                            val sy = WorldMath.battleTerrainHeight(battle.battleType, sx, sz, w, h, battle.biome, battle.terrainSeed)
                            propShrubBatch.add(sx, sy - 0.15f, sz, yawRad = obs.x * 0.4f, sx = 2.6f, sy = 2.4f, sz = 2.6f, windPhase = sx * 0.06f)
                        }
                    }
                }
                else -> {}
            }
        }

        // Dual-ring sculpted alpine massif & foothill horizon framing EVERY battle map (zero empty horizon voids!)
        run {
            val isArenaMap = battle.battleType == BattleType.TOURNAMENT
            val mCount = if (isArenaMap) 18 else 24
            val ringRx = if (isArenaMap) w * 0.68f else w * 0.72f
            val ringRz = if (isArenaMap) h * 0.74f else h * 0.78f
            val baseSeed = (battle.terrainSeed xor battle.battleType.ordinal * 97) and 0xFFFF
            for (i in 0 until mCount) {
                val ang = i * (PI.toFloat() * 2f / mCount) + ((baseSeed % 17) * 0.03f)
                val mx = w * 0.5f + cos(ang) * ringRx
                val mz = h * 0.5f + sin(ang) * ringRz
                val mHeight = (if (battle.biome == BattleBiome.HIGHLANDS) 178f else if (isArenaMap) 136f else 156f) +
                    ((i * 37 + baseSeed) % 62)
                val mWidth = mHeight * (1.32f + ((i * 19) % 5) * 0.14f)
                if (!WorldMath.isSphereInFrustum(frustumPlanes, mx, mHeight * 0.45f, mz, mWidth * 1.4f)) continue
                mountainBatch.add(
                    mx, -14f, mz,
                    yawRad = ang + 0.7f,
                    sx = mWidth, sy = mHeight, sz = mWidth * 0.94f
                )
            }
            // Inner foothill crag ridge tucked seamlessly between outer massif peaks
            val innerCount = if (isArenaMap) 14 else 20
            val innerRx = ringRx * 0.86f
            val innerRz = ringRz * 0.86f
            for (i in 0 until innerCount) {
                val ang = (i + 0.5f) * (PI.toFloat() * 2f / innerCount) + ((baseSeed % 13) * 0.04f)
                val mx = w * 0.5f + cos(ang) * innerRx
                val mz = h * 0.5f + sin(ang) * innerRz
                val mHeight = (if (isArenaMap) 68f else 86f) + ((i * 29 + baseSeed) % 34)
                val mWidth = mHeight * (1.42f + ((i * 11) % 4) * 0.12f)
                if (!WorldMath.isSphereInFrustum(frustumPlanes, mx, mHeight * 0.42f, mz, mWidth * 1.4f)) continue
                mountainBatch.add(
                    mx, -12f, mz,
                    yawRad = ang - 0.5f,
                    sx = mWidth, sy = mHeight, sz = mWidth * 0.90f
                )
            }
        }

        // Monumental Stone Fortress, Inner Bailey Town, Corner Towers, Banners, Siege Engines & Staging Camp Props
        if (battle.battleType == BattleType.SIEGE_ASSAULT || battle.battleType == BattleType.SIEGE_DEFENSE) {
            val isDefense = battle.battleType == BattleType.SIEGE_DEFENSE
            val wallZ = h * 0.36f
            val gateX = battle.siegeGate?.x ?: (w * 0.5f)
            // Defender banner color pops blue-gold when player defends, crimson when assaulting
            val defR = if (isDefense) 0.18f else 0.66f
            val defG = if (isDefense) 0.44f else 0.13f
            val defB = if (isDefense) 0.84f else 0.11f
            val atkR = if (isDefense) 0.66f else 0.20f
            val atkG = if (isDefense) 0.13f else 0.52f
            val atkB = if (isDefense) 0.11f else 0.88f

            val wallStart = 60f
            val wallEnd = w - 60f
            var wx = wallStart
            var sectionIdx = 0
            while (wx <= wallEnd) {
                if (abs(wx - gateX) > 48f) {
                    val gy = WorldMath.battleTerrainHeight(battle.battleType, wx, wallZ, w, h, battle.biome, battle.terrainSeed)
                    if (WorldMath.isSphereInFrustum(frustumPlanes, wx, gy + 24f, wallZ, 68f)) {
                        if (sectionIdx % 4 == 0) {
                            siegeCornerTowerBatch.add(wx, gy - 1f, wallZ)
                            bannerBatch.add(
                                wx, gy + 45f, wallZ,
                                yawRad = sin(timeSec * 2.2f + wx) * 0.16f,
                                sx = 5.8f, sy = 5.8f, sz = 5.8f,
                                tintR = defR, tintG = defG, tintB = defB, tintBlend = 0.95f,
                                windPhase = -1f - ((wx * 0.17f) % 6.28f)
                            )
                            // Warm glowing wall-top parapet braziers lighting every bastion tower along the skyline
                            propCampfireBatch.add(wx, gy + 38.2f, wallZ + 2f, sx = 2.6f, sy = 2.6f, sz = 2.6f)
                            addSmokeColumn(wx, gy + 39.2f, wallZ + 2f, timeSec + wx * 0.04f, scale = 9.0f, fiery = true, groundGlow = false)
                        } else {
                            siegeWallBatch.add(wx, gy - 1f, wallZ)
                            if (sectionIdx % 2 == 0) {
                                longBannerBatch.add(
                                    wx, gy + 26f, wallZ + 11.2f,
                                    tintR = defR, tintG = defG, tintB = defB, tintBlend = 0.92f,
                                    windPhase = -12f - ((wx * 0.13f) % 6.28f)
                                )
                            } else if (abs(wx - gateX) < 360f) {
                                // Flank parapet fire braziers illuminating the castle wall skyline
                                propCampfireBatch.add(wx, gy + 26.8f, wallZ + 4f, sx = 2.2f, sy = 2.2f, sz = 2.2f)
                                addSmokeColumn(wx, gy + 27.6f, wallZ + 4f, timeSec + wx * 0.05f, scale = 6.8f, fiery = true, groundGlow = false)
                            }
                        }
                    }
                }
                wx += 52f
                sectionIdx++
            }

            // Dense Inner Bailey Town Quarters, Keeps & Living Settlement Props behind the fortress wall
            for (ti in siegeTownOffsets.indices) {
                val tx = gateX + siegeTownOffsets[ti]
                val tz = wallZ - 165f - (ti % 2) * 85f
                if (tx < 80f || tx > w - 80f || tz < 65f) continue
                val ty = WorldMath.battleTerrainHeight(battle.battleType, tx, tz, w, h, battle.biome, battle.terrainSeed)
                if (!WorldMath.isSphereInFrustum(frustumPlanes, tx, ty + 22f, tz, 95f)) continue
                if (ti == 1 || ti == 2) {
                    townBatch.add(
                        tx, ty - 1.5f, tz,
                        yawRad = (ti * 1.4f),
                        sx = 44f, sy = 38f, sz = 44f,
                        tintR = defR * 0.72f + 0.24f, tintG = defG * 0.72f + 0.24f, tintB = defB * 0.72f + 0.24f, tintBlend = 0.16f
                    )
                    addSmokeColumn(tx + 12f, ty + 26f, tz - 8f, timeSec + ti * 0.9f, scale = 12f, fiery = false)
                } else {
                    villageBatch.add(tx, ty - 1.0f, tz, yawRad = ti * 0.9f, sx = 34f, sy = 32f, sz = 34f)
                    addSmokeColumn(tx - 6f, ty + 18f, tz + 4f, timeSec + ti * 1.3f, scale = 9.5f, fiery = true, groundGlow = false)
                }
            }

            // Flanking inner bailey armorer stalls, cobblestone well, horse troughs & supply depots
            val innerWellX = gateX - 88f
            val innerWellZ = wallZ - 110f
            val innerWellY = WorldMath.battleTerrainHeight(battle.battleType, innerWellX, innerWellZ, w, h, battle.biome, battle.terrainSeed)
            if (WorldMath.isSphereInFrustum(frustumPlanes, innerWellX, innerWellY + 8f, innerWellZ, 38f)) {
                wellBatch.add(innerWellX, innerWellY - 0.2f, innerWellZ, sx = 6.2f, sy = 6.2f, sz = 6.2f)
                troughBatch.add(innerWellX + 20f, innerWellY, innerWellZ + 12f, yawRad = 0.4f, sx = 5.4f, sy = 5.4f, sz = 5.4f)
                marketStallBatch.add(innerWellX - 24f, innerWellY, innerWellZ - 14f, yawRad = 0.2f, sx = 6.8f, sy = 6.8f, sz = 6.8f, tintR = defR, tintG = defG, tintB = defB, tintBlend = 0.55f)
                propBarrelBatch.add(innerWellX + 12f, innerWellY, innerWellZ - 18f, sx = 4.2f, sy = 4.2f, sz = 4.2f)
                propCrateBatch.add(innerWellX + 18f, innerWellY, innerWellZ - 16f, yawRad = 0.4f, sx = 4.0f, sy = 4.0f, sz = 4.0f)
            }
            val innerDepX = gateX + 96f
            val innerDepZ = wallZ - 104f
            val innerDepY = WorldMath.battleTerrainHeight(battle.battleType, innerDepX, innerDepZ, w, h, battle.biome, battle.terrainSeed)
            if (WorldMath.isSphereInFrustum(frustumPlanes, innerDepX, innerDepY + 8f, innerDepZ, 38f)) {
                marketStallBatch.add(innerDepX, innerDepY, innerDepZ, yawRad = -0.35f, sx = 6.8f, sy = 6.8f, sz = 6.8f, tintR = defR, tintG = defG, tintB = defB, tintBlend = 0.55f)
                propCartBatch.add(innerDepX + 22f, innerDepY, innerDepZ + 14f, yawRad = 0.6f, sx = 4.4f, sy = 4.4f, sz = 4.4f)
                propHayBatch.add(innerDepX - 18f, innerDepY, innerDepZ + 14f, yawRad = 0.2f, sx = 4.2f, sy = 4.2f, sz = 4.2f)
                propCampfireBatch.add(innerDepX - 8f, innerDepY, innerDepZ + 28f, sx = 3.6f, sy = 3.6f, sz = 3.6f)
                addSmokeColumn(innerDepX - 8f, innerDepY + 2.5f, innerDepZ + 28f, timeSec + 0.6f, scale = 9.5f, fiery = true)
            }

            // Extra interior defensive barricades & braziers lining the breached gatehouse on Siege Defense
            if (isDefense) {
                for (si in -1..1 step 2) {
                    val bx = gateX + si * 58f
                    val bz = wallZ - 54f
                    val by = WorldMath.battleTerrainHeight(battle.battleType, bx, bz, w, h, battle.biome, battle.terrainSeed)
                    propPalisadeBatch.add(bx, by - 0.3f, bz, yawRad = si * 0.28f, sx = 5.2f, sy = 4.6f, sz = 4.8f)
                    propCampfireBatch.add(bx - si * 18f, by, bz + 12f, sx = 3.4f, sy = 3.4f, sz = 3.4f)
                    addSmokeColumn(bx - si * 18f, by + 2.2f, bz + 12f, timeSec + si * 0.8f, scale = 8.8f, fiery = true)
                    bannerBatch.add(bx + si * 12f, by + 18f, bz - 10f, yawRad = sin(timeSec * 2.5f + si) * 0.14f, sx = 5.6f, sy = 5.6f, sz = 5.6f, tintR = defR, tintG = defG, tintB = defB, tintBlend = 0.94f, windPhase = -1f - (if (si > 0) 2.1f else 0.7f))
                }
            }

            battle.siegeGate?.let { gate ->
                val gy = WorldMath.battleTerrainHeight(battle.battleType, gate.x, gate.y, w, h, battle.biome, battle.terrainSeed)
                if (gate.isBreached) {
                    siegeGateBrokenBatch.add(gate.x, gy - 1f, gate.y)
                    // Procedural charred soot & glowing pulsing ember bed across breached gatehouse
                    smokeBatch.add(gate.x, gy + 0.34f, gate.y + 8f, yawRad = 0f, sx = 42f, sy = 1f, sz = 34f, tintR = 0.95f, tintG = 0.34f, tintB = 0.08f, tintBlend = 1f, rimGlow = -4.0f, windPhase = 4f, alphaFlag = 0.84f)
                    propBarrelBatch.add(gate.x - 16f, gy, gate.y + 18f, yawRad = 0.6f, sx = 4.2f, sy = 4.2f, sz = 4.2f)
                    propCrateBatch.add(gate.x + 15f, gy, gate.y + 15f, yawRad = -0.4f, sx = 4.0f, sy = 4.0f, sz = 4.0f)
                    addSmokeColumn(gate.x - 16f, gy + 5f, gate.y + 8f, timeSec + 0.4f, scale = 15.5f, fiery = true, groundGlow = true)
                    addSmokeColumn(gate.x + 16f, gy + 5f, gate.y + 8f, timeSec + 1.1f, scale = 13.5f, fiery = true, groundGlow = true)
                } else {
                    siegeGateClosedBatch.add(gate.x, gy - 1f, gate.y)
                }
                longBannerBatch.add(gate.x - 10.5f, gy + 35f, gate.y + 15.2f, tintR = defR, tintG = defG, tintB = defB, tintBlend = 0.95f, windPhase = -12.4f)
                longBannerBatch.add(gate.x + 10.5f, gy + 35f, gate.y + 15.2f, tintR = defR, tintG = defG, tintB = defB, tintBlend = 0.95f, windPhase = -14.1f)
                bannerBatch.add(gate.x - 32f, gy + 58f, gate.y - 28f, yawRad = sin(timeSec * 2.4f) * 0.14f, sx = 6.6f, sy = 6.6f, sz = 6.6f, tintR = defR, tintG = defG, tintB = defB, tintBlend = 0.95f, windPhase = -1.6f)
                bannerBatch.add(gate.x + 24f, gy + 45f, gate.y + 4f, yawRad = sin(timeSec * 2.1f + 1.2f) * 0.14f, sx = 5.8f, sy = 5.8f, sz = 5.8f, tintR = defR, tintG = defG, tintB = defB, tintBlend = 0.95f, windPhase = -3.4f)
                // Twin warm gatehouse entrance braziers
                propCampfireBatch.add(gate.x - 32f, gy, gate.y + 28f, sx = 3.8f, sy = 3.8f, sz = 3.8f)
                propCampfireBatch.add(gate.x + 32f, gy, gate.y + 28f, sx = 3.8f, sy = 3.8f, sz = 3.8f)
                addSmokeColumn(gate.x - 32f, gy + 2.5f, gate.y + 28f, timeSec + 0.2f, scale = 9.0f, fiery = true)
                addSmokeColumn(gate.x + 32f, gy + 2.5f, gate.y + 28f, timeSec + 1.4f, scale = 9.0f, fiery = true)

                // Boiling oil ember cascade flash & scorched ground glow above the gatehouse
                if (gate.oilFlashTimer > 0f) {
                    smokeBatch.add(gate.x, gy + 0.40f, gate.y + 20f, yawRad = 0f, sx = 38f, sy = 1f, sz = 30f, tintR = 1.0f, tintG = 0.46f, tintB = 0.10f, tintBlend = 1f, rimGlow = -4.0f, windPhase = 3f, alphaFlag = 0.66f)
                    addSmokeColumn(gate.x, gy + 12f, gate.y + 18f, timeSec * 1.9f, scale = 28f, fiery = true, groundGlow = false)
                    addSmokeColumn(gate.x - 14f, gy + 8f, gate.y + 24f, timeSec * 2.1f + 0.8f, scale = 22f, fiery = true, groundGlow = false)
                    addSmokeColumn(gate.x + 14f, gy + 8f, gate.y + 24f, timeSec * 2.1f + 1.7f, scale = 22f, fiery = true, groundGlow = false)
                }

                // Monumental Inner Keep Citadel, Twin Ward Towers & Capture Banner
                val keepX = gate.x
                val keepZ = 165f
                val keepY = WorldMath.battleTerrainHeight(battle.battleType, keepX, keepZ, w, h, battle.biome, battle.terrainSeed)
                if (WorldMath.isSphereInFrustum(frustumPlanes, keepX, keepY + 34f, keepZ, 120f)) {
                    castleBatch.add(
                        keepX, keepY - 2.0f, keepZ - 42f,
                        yawRad = 0f, sx = 54f, sy = 50f, sz = 46f,
                        tintR = defR * 0.72f + 0.24f, tintG = defG * 0.72f + 0.24f, tintB = defB * 0.72f + 0.24f, tintBlend = 0.16f
                    )
                    siegeCornerTowerBatch.add(keepX - 66f, keepY - 1f, keepZ + 12f, sx = 1.25f, sy = 1.32f, sz = 1.25f)
                    siegeCornerTowerBatch.add(keepX + 66f, keepY - 1f, keepZ + 12f, sx = 1.25f, sy = 1.32f, sz = 1.25f)
                    siegeCornerTowerBatch.add(keepX, keepY - 1f, keepZ, sx = 1.68f, sy = 1.60f, sz = 1.68f)
                    val kProg = ((gate.keepCaptureProgress + 1f) * 0.5f).coerceIn(0f, 1f)
                    val flagR = defR * (1f - kProg) + atkR * kProg
                    val flagG = defG * (1f - kProg) + atkG * kProg
                    val flagB = defB * (1f - kProg) + atkB * kProg
                    bannerBatch.add(
                        keepX, keepY + 72f, keepZ,
                        yawRad = sin(timeSec * 2.6f) * 0.20f,
                        sx = 9.5f, sy = 9.5f, sz = 9.5f,
                        tintR = flagR, tintG = flagG, tintB = flagB, tintBlend = 0.95f,
                        windPhase = -2.2f
                    )
                    // Twin inner-keep courtyard braziers framing the citadel capture plaza
                    propCampfireBatch.add(keepX - 28f, keepY, keepZ + 26f, sx = 3.6f, sy = 3.6f, sz = 3.6f)
                    propCampfireBatch.add(keepX + 28f, keepY, keepZ + 26f, sx = 3.6f, sy = 3.6f, sz = 3.6f)
                    addSmokeColumn(keepX - 28f, keepY + 2.4f, keepZ + 26f, timeSec + 0.3f, scale = 9.5f, fiery = true, groundGlow = true)
                    addSmokeColumn(keepX + 28f, keepY + 2.4f, keepZ + 26f, timeSec + 1.7f, scale = 9.5f, fiery = true, groundGlow = true)
                    // Subtle glowing ground capture zone ring at the keep plaza
                    smokeBatch.add(
                        keepX, keepY + 0.6f, keepZ + 38f,
                        yawRad = 0f, sx = 42f, sy = 1f, sz = 42f,
                        tintR = flagR, tintG = flagG, tintB = flagB, tintBlend = 1f,
                        rimGlow = -4.0f, windPhase = 1f, alphaFlag = 0.42f
                    )
                }

                // Animated Battering Ram rolling toward the main gate with dust wheel-trails
                if (gate.ramAlive) {
                    val ramX = gate.x
                    val ramZ = gate.y + 340f - gate.batteringRamProgress * 288f
                    val ramY = WorldMath.battleTerrainHeight(battle.battleType, ramX, ramZ, w, h, battle.biome, battle.terrainSeed)
                    val ramJolt = if (gate.ramDocked) sin(timeSec * 6.0f).coerceAtLeast(0f) * -6.5f else 0f
                    batteringRamBatch.add(ramX, ramY - 0.5f, ramZ + ramJolt, yawRad = 0f)
                    if (!gate.ramDocked && gate.batteringRamProgress < 0.99f) {
                        addWheelDust(ramX - 8f, ramY + 1.4f, ramZ + 14f, timeSec + 0.2f, scale = 9.5f)
                        addWheelDust(ramX + 8f, ramY + 1.4f, ramZ + 14f, timeSec + 1.3f, scale = 9.5f)
                    }
                    if (gate.batteringRamHp < gate.batteringRamMaxHp * 0.75f || gate.oilFlashTimer > 0f) {
                        addSmokeColumn(ramX + 4f, ramY + 9f, ramZ + 6f, timeSec, scale = 15f, fiery = true, groundGlow = false)
                    }
                }

                // Animated West & East Flank Siege Towers with live gallery braziers & rolling dust trails
                if (gate.leftTowerHp > 0f) {
                    val leftTowerX = 480f
                    val lTowerZ = gate.y + 360f - gate.leftTowerProgress * 318f
                    val leftTy = WorldMath.battleTerrainHeight(battle.battleType, leftTowerX, lTowerZ, w, h, battle.biome, battle.terrainSeed)
                    if (WorldMath.isSphereInFrustum(frustumPlanes, leftTowerX, leftTy + 20f, lTowerZ, 60f)) {
                        siegeTowerBatch.add(leftTowerX, leftTy - 0.5f, lTowerZ)
                        bannerBatch.add(leftTowerX, leftTy + 43f, lTowerZ + 4f, yawRad = sin(timeSec * 2.5f) * 0.16f, sx = 5.4f, sy = 5.4f, sz = 5.4f, tintR = atkR, tintG = atkG, tintB = atkB, tintBlend = 0.95f, windPhase = -1.9f)
                        addSmokeColumn(leftTowerX - 7.5f, leftTy + 41.8f, lTowerZ - 2f, timeSec + 0.4f, scale = 6.2f, fiery = true, groundGlow = false)
                        addSmokeColumn(leftTowerX + 7.5f, leftTy + 41.8f, lTowerZ - 2f, timeSec + 1.9f, scale = 6.2f, fiery = true, groundGlow = false)
                        if (gate.leftTowerProgress < 0.99f) {
                            addWheelDust(leftTowerX - 11f, leftTy + 1.5f, lTowerZ + 16f, timeSec + 0.6f, scale = 11.5f)
                            addWheelDust(leftTowerX + 11f, leftTy + 1.5f, lTowerZ + 16f, timeSec + 1.8f, scale = 11.5f)
                        }
                        if (gate.leftTowerHp < gate.leftTowerMaxHp * 0.65f) {
                            addSmokeColumn(leftTowerX, leftTy + 14f, lTowerZ, timeSec + 0.5f, scale = 14f, fiery = true, groundGlow = false)
                        }
                    }
                }
                if (gate.rightTowerHp > 0f) {
                    val rightTowerX = 1920f
                    val rTowerZ = gate.y + 360f - gate.rightTowerProgress * 318f
                    val rightTy = WorldMath.battleTerrainHeight(battle.battleType, rightTowerX, rTowerZ, w, h, battle.biome, battle.terrainSeed)
                    if (WorldMath.isSphereInFrustum(frustumPlanes, rightTowerX, rightTy + 20f, rTowerZ, 60f)) {
                        siegeTowerBatch.add(rightTowerX, rightTy - 0.5f, rTowerZ)
                        bannerBatch.add(rightTowerX, rightTy + 43f, rTowerZ + 4f, yawRad = sin(timeSec * 2.3f + 1.1f) * 0.16f, sx = 5.4f, sy = 5.4f, sz = 5.4f, tintR = atkR, tintG = atkG, tintB = atkB, tintBlend = 0.95f, windPhase = -4.1f)
                        addSmokeColumn(rightTowerX - 7.5f, rightTy + 41.8f, rTowerZ - 2f, timeSec + 0.9f, scale = 6.2f, fiery = true, groundGlow = false)
                        addSmokeColumn(rightTowerX + 7.5f, rightTy + 41.8f, rTowerZ - 2f, timeSec + 2.4f, scale = 6.2f, fiery = true, groundGlow = false)
                        if (gate.rightTowerProgress < 0.99f) {
                            addWheelDust(rightTowerX - 11f, rightTy + 1.5f, rTowerZ + 16f, timeSec + 1.1f, scale = 11.5f)
                            addWheelDust(rightTowerX + 11f, rightTy + 1.5f, rTowerZ + 16f, timeSec + 2.3f, scale = 11.5f)
                        }
                        if (gate.rightTowerHp < gate.rightTowerMaxHp * 0.65f) {
                            addSmokeColumn(rightTowerX, rightTy + 14f, rTowerZ, timeSec + 1.2f, scale = 14f, fiery = true, groundGlow = false)
                        }
                    }
                }

                // Attacker Forward Siege Camp: Pavilions, Wagons, Troughs, Supplies & Bonfires on both flanks!
                for (side in -1..1 step 2) {
                    val campX = gate.x + side * 145f
                    val campZ = gate.y + 275f
                    val campY = WorldMath.battleTerrainHeight(battle.battleType, campX, campZ, w, h, battle.biome, battle.terrainSeed)
                    if (WorldMath.isSphereInFrustum(frustumPlanes, campX, campY + 8f, campZ, 52f)) {
                        marketStallBatch.add(campX, campY, campZ - 14f, yawRad = side * 0.25f, sx = 7.4f, sy = 7.2f, sz = 7.4f, tintR = atkR, tintG = atkG, tintB = atkB, tintBlend = 0.72f)
                        bannerBatch.add(campX + side * 18f, campY + 20f, campZ - 16f, yawRad = sin(timeSec * 2.1f + side) * 0.16f, sx = 5.8f, sy = 5.8f, sz = 5.8f, tintR = atkR, tintG = atkG, tintB = atkB, tintBlend = 0.94f, windPhase = -1f - (if (side > 0) 3.1f else 0.9f))
                        propCartBatch.add(campX - side * 18f, campY, campZ + 8f, yawRad = side * 0.45f, sx = 4.4f, sy = 4.4f, sz = 4.4f)
                        propCampfireBatch.add(campX + side * 14f, campY, campZ + 12f, sx = 4.2f, sy = 4.2f, sz = 4.2f)
                        propCrateBatch.add(campX - side * 10f, campY, campZ + 14f, yawRad = 0.2f, sx = 4.0f, sy = 4.0f, sz = 4.0f)
                        propBarrelBatch.add(campX - side * 5f, campY, campZ + 18f, sx = 4.0f, sy = 4.0f, sz = 4.0f)
                        propHayBatch.add(campX + side * 24f, campY, campZ + 4f, yawRad = 0.5f, sx = 4.0f, sy = 4.0f, sz = 4.0f)
                        troughBatch.add(campX - side * 26f, campY, campZ - 4f, yawRad = side * 0.35f, sx = 5.2f, sy = 5.2f, sz = 5.2f)
                        propFenceBatch.add(campX - side * 22f, campY, campZ - 26f, yawRad = side * 0.35f, sx = 4.8f, sy = 4.4f, sz = 4.4f)
                        smokeBatch.add(campX - side * 18f, campY + 0.24f, campZ + 8f, yawRad = side * 0.45f, sx = 24f, sy = 1f, sz = 16f, rimGlow = -1.0f, alphaFlag = 0.46f)
                        addSmokeColumn(campX + side * 14f, campY + 3f, campZ + 12f, timeSec + side * 0.7f, scale = 11.5f, fiery = true)
                    }
                }

                // Weathered timber palisade stakes & defensive barricades flanking the siege approach
                for (i in 0 until 8) {
                    val side = if (i % 2 == 0) -1f else 1f
                    val row = i / 2
                    val px = gate.x + side * (86f + row * 104f)
                    val pz = gate.y + 110f + row * 46f
                    val py = WorldMath.battleTerrainHeight(battle.battleType, px, pz, w, h, battle.biome, battle.terrainSeed)
                    if (WorldMath.isSphereInFrustum(frustumPlanes, px, py + 5f, pz, 28f)) {
                        propPalisadeBatch.add(px, py - 0.3f, pz, yawRad = side * -0.18f, pitchRad = 0.12f, sx = 4.9f, sy = 4.5f, sz = 4.6f)
                        if (row % 2 == 0) {
                            bannerBatch.add(px + side * 12f, py + 15f, pz + 6f, yawRad = sin(timeSec * 2.2f + i) * 0.16f, sx = 4.8f, sy = 4.8f, sz = 4.8f, tintR = atkR, tintG = atkG, tintB = atkB, tintBlend = 0.94f, windPhase = -1f - ((i * 1.1f) % 6.28f))
                            propCrateBatch.add(px - side * 10f, py, pz + 10f, yawRad = side * 0.3f, sx = 3.6f, sy = 3.6f, sz = 3.6f)
                            propBarrelBatch.add(px - side * 4f, py, pz + 14f, sx = 3.6f, sy = 3.6f, sz = 3.6f)
                        }
                    }
                }
                addSmokeColumn(gate.x - 140f, gy + 36f, wallZ, timeSec + 1.7f, scale = 22f, fiery = false)
                addSmokeColumn(gate.x + 155f, gy + 34f, wallZ, timeSec + 3.4f, scale = 20f, fiery = false)
            }
        } else if (battle.battleType == BattleType.TOURNAMENT) {
            // Monumental Royal Medieval Amphitheater surrounded by a living walled capital city skyline!
            val cx = w * 0.5f
            val cz = h * 0.5f
            val rx = 342f
            val rz = 272f
            val segCount = 24
            // Subtle crisp ceremonial center ring & outer gallop track markings on the golden sand
            smokeBatch.add(cx, 0.42f, cz, yawRad = 0f, sx = 68f, sy = 1f, sz = 68f, tintR = 0.90f, tintG = 0.74f, tintB = 0.38f, tintBlend = 1f, rimGlow = -4.0f, windPhase = 2f, alphaFlag = 0.24f)
            smokeBatch.add(cx, 0.40f, cz, yawRad = 0f, sx = 185f, sy = 1f, sz = 185f, tintR = 0.84f, tintG = 0.68f, tintB = 0.40f, tintBlend = 1f, rimGlow = -4.0f, windPhase = 0f, alphaFlag = 0.18f)

            // Encircling 12-building medieval capital city silhouette framing the royal arena!
            for (ci in 0 until 12) {
                val cAng = ci * (PI.toFloat() * 2f / 12f) + 0.18f
                val radiusBoost = if (ci % 2 == 0) 205f else 265f
                val cityX = cx + cos(cAng) * (rx + radiusBoost)
                val cityZ = cz + sin(cAng) * (rz + radiusBoost - 15f)
                val cityY = WorldMath.battleTerrainHeight(battle.battleType, cityX, cityZ, w, h, battle.biome, battle.terrainSeed)
                if (!WorldMath.isSphereInFrustum(frustumPlanes, cityX, cityY + 34f, cityZ, 130f)) continue
                when (ci % 3) {
                    0 -> townBatch.add(cityX, cityY - 2f, cityZ, yawRad = -cAng, sx = 66f, sy = 56f, sz = 66f)
                    1 -> castleBatch.add(cityX, cityY - 2f, cityZ, yawRad = -cAng, sx = 54f, sy = 52f, sz = 54f)
                    else -> villageBatch.add(cityX, cityY - 1f, cityZ, yawRad = -cAng, sx = 46f, sy = 40f, sz = 46f)
                }
            }

            // Ceremonial flanking royal wells, troughs & monumental North/South gatepost turrets!
            val nGateY = WorldMath.battleTerrainHeight(battle.battleType, cx, cz - rz + 28f, w, h, battle.biome, battle.terrainSeed)
            wellBatch.add(cx - 58f, nGateY - 0.1f, cz - rz + 32f, sx = 6.2f, sy = 6.2f, sz = 6.2f)
            troughBatch.add(cx + 58f, nGateY, cz - rz + 32f, yawRad = 0f, sx = 5.6f, sy = 5.6f, sz = 5.6f)
            for (endSign in signPair) {
                val gZ = cz + endSign * (rz + 10f)
                val gYaw = if (endSign < 0f) 0f else PI.toFloat()
                val gR = if (endSign < 0f) 0.18f else 0.72f
                val gG = if (endSign < 0f) 0.38f else 0.16f
                val gB = if (endSign < 0f) 0.80f else 0.14f
                for (side in signPair) {
                    val tx = cx + side * 42f
                    val ty = WorldMath.battleTerrainHeight(battle.battleType, tx, gZ, w, h, battle.biome, battle.terrainSeed)
                    siegeCornerTowerBatch.add(tx, ty - 1.5f, gZ, yawRad = gYaw, sx = 0.60f, sy = 0.66f, sz = 0.60f)
                    longBannerBatch.add(tx - side * 7.5f, ty + 23f, gZ - endSign * 6f, yawRad = gYaw, tintR = gR, tintG = gG, tintB = gB, tintBlend = 0.95f, windPhase = -12f - (if (side > 0f) 1.5f else 0.2f) - (if (endSign > 0f) 2.2f else 0f))
                    propCampfireBatch.add(tx - side * 12f, ty, gZ - endSign * 14f, sx = 3.6f, sy = 3.6f, sz = 3.6f)
                    addSmokeColumn(tx - side * 12f, ty + 2.5f, gZ - endSign * 14f, timeSec + side * 0.5f + endSign, scale = 9.5f, fiery = true)
                }
            }

            for (i in 0 until segCount) {
                val ang = i * (PI.toFloat() * 2f / segCount)
                val px = cx + cos(ang) * rx
                val pz = cz + sin(ang) * rz
                val py = WorldMath.battleTerrainHeight(battle.battleType, px, pz, w, h, battle.biome, battle.terrainSeed)
                val faceYaw = -ang + PI.toFloat() * 0.5f
                if (WorldMath.isSphereInFrustum(frustumPlanes, px, py + 12f, pz, 56f)) {
                    val isBlue = (i / 2) % 2 == 0
                    val bR = if (isBlue) 0.18f else 0.72f
                    val bG = if (isBlue) 0.38f else 0.16f
                    val bB = if (isBlue) 0.80f else 0.14f
                    // Continuous enclosed timber spectator barricade
                    propFenceBatch.add(px, py - 0.4f, pz, yawRad = faceYaw, sx = 7.8f, sy = 6.4f, sz = 5.4f)
                    if (i % 6 == 0) {
                        // Monumental corner watchtowers crowned with long royal banners & braziers
                        val tx = cx + cos(ang) * (rx + 46f)
                        val tz = cz + sin(ang) * (rz + 46f)
                        val ty = WorldMath.battleTerrainHeight(battle.battleType, tx, tz, w, h, battle.biome, battle.terrainSeed)
                        siegeCornerTowerBatch.add(tx, ty - 2f, tz, yawRad = faceYaw, sx = 0.92f, sy = 0.98f, sz = 0.92f)
                        longBannerBatch.add(px + cos(ang) * 28f, ty + 32f, pz + sin(ang) * 28f, yawRad = faceYaw, tintR = bR, tintG = bG, tintB = bB, tintBlend = 0.95f, windPhase = -12f - ((i * 0.85f) % 6.28f))
                        bannerBatch.add(tx, ty + 44f, tz, yawRad = faceYaw + sin(timeSec * 2.1f + i) * 0.16f, sx = 6.4f, sy = 6.4f, sz = 6.4f, tintR = bR, tintG = bG, tintB = bB, tintBlend = 0.95f, windPhase = -1f - ((i * 0.9f) % 6.28f))
                        propCampfireBatch.add(tx, ty + 37.6f, tz, sx = 2.6f, sy = 2.6f, sz = 2.6f)
                        addSmokeColumn(tx, ty + 38.8f, tz, timeSec + i * 0.9f, scale = 9.0f, fiery = true, groundGlow = false)
                    } else if (i % 2 == 0) {
                        // Striped royal spectator pavilion grandstands & heraldic standards around the arena!
                        val sx = cx + cos(ang) * (rx + 36f)
                        val sz = cz + sin(ang) * (rz + 36f)
                        val sy = WorldMath.battleTerrainHeight(battle.battleType, sx, sz, w, h, battle.biome, battle.terrainSeed)
                        marketStallBatch.add(
                            sx, sy - 0.4f, sz,
                            yawRad = faceYaw, sx = 12.5f, sy = 10.5f, sz = 9.5f,
                            tintR = bR, tintG = bG, tintB = bB, tintBlend = 0.72f
                        )
                        bannerBatch.add(
                            px + cos(ang) * 14f, py + 16f, pz + sin(ang) * 14f,
                            yawRad = faceYaw + sin(timeSec * 2.4f + i) * 0.14f,
                            sx = 5.6f, sy = 5.6f, sz = 5.6f,
                            tintR = bR, tintG = bG, tintB = bB, tintBlend = 0.95f,
                            windPhase = -1f - ((i * 0.7f) % 6.28f)
                        )
                    }
                    // Warm glowing perimeter torch braziers & soft firelight pools illuminating tournament sand
                    if (i % 2 == 0) {
                        val bx = cx + cos(ang) * (rx - 14f)
                        val bz = cz + sin(ang) * (rz - 14f)
                        propCampfireBatch.add(bx, py, bz, sx = 3.4f, sy = 3.4f, sz = 3.4f)
                        smokeBatch.add(bx, py + 0.24f, bz, yawRad = 0f, sx = 13f, sy = 1f, sz = 13f, rimGlow = -1.0f, alphaFlag = 0.44f)
                        addSmokeColumn(bx, py + 2.5f, bz, timeSec + i * 0.7f, scale = 10.0f, fiery = true, groundGlow = true)
                    }
                    val ix = cx + cos(ang + 0.10f) * (rx - 19f)
                    val iz = cz + sin(ang + 0.10f) * (rz - 19f)
                    when (i % 4) {
                        0 -> propBarrelBatch.add(ix, py, iz, sx = 4.2f, sy = 4.2f, sz = 4.2f)
                        1 -> propCrateBatch.add(ix, py, iz, yawRad = faceYaw, sx = 4.0f, sy = 4.0f, sz = 4.0f)
                        2 -> propHayBatch.add(ix, py, iz, yawRad = faceYaw, sx = 4.0f, sy = 3.8f, sz = 4.0f)
                        else -> propPalisadeBatch.add(ix, py - 0.3f, iz, yawRad = faceYaw, sx = 3.8f, sy = 3.6f, sz = 3.8f)
                    }
                    smokeBatch.add(ix, py + 0.24f, iz, yawRad = faceYaw, sx = 10f, sy = 1f, sz = 10f, rimGlow = -1.0f, alphaFlag = 0.38f)
                }
            }
        } else {
            // Open Field Battle / Ambush: Opposing fortified war-camps, distant hilltop castle & hamlet, coastal river bridges & docks!
            val isRiver = battle.biome == BattleBiome.COASTAL_RIVER
            val isDesert = battle.biome == BattleBiome.DESERT
            val p1 = ((battle.terrainSeed and 0xFF) / 255f) * 6.283f

            // Arched cobblestone bridges & wooden river piers spanning Coastal River battlefields!
            if (isRiver) {
                for (frac in bridgeFractions) {
                    val bx = w * frac
                    val riverCenter = h * 0.50f + sin(bx * 0.0038f + p1) * 110f
                    if (WorldMath.isSphereInFrustum(frustumPlanes, bx, 4f, riverCenter, 95f)) {
                        for (seg in -3..3) {
                            val sz = riverCenter + seg * 26f
                            bridgeBatch.add(bx, 1.35f, sz, yawRad = PI.toFloat() * 0.5f, sx = 29f, sy = 6.2f, sz = 22f)
                        }
                        // Flanking dock pier & moored barrels beside the main ford
                        val dockX = bx + 54f
                        val dockZ = riverCenter + 74f
                        val bankY = WorldMath.battleTerrainHeight(battle.battleType, dockX + 10f, dockZ + 12f, w, h, battle.biome, battle.terrainSeed)
                        dockBatch.add(dockX, 0.85f, dockZ, yawRad = -1.57f, sx = 5.2f, sy = 4.2f, sz = 4.8f)
                        propBarrelBatch.add(dockX + 8f, bankY, dockZ + 12f, sx = 3.8f, sy = 3.8f, sz = 3.8f)
                        propCrateBatch.add(dockX + 14f, bankY, dockZ + 14f, yawRad = 0.4f, sx = 3.8f, sy = 3.8f, sz = 3.8f)
                    }
                }
            }

            // Scenic distant medieval hilltop castle & village framing the battle valley
            val castleX = w * 0.84f
            val castleZ = h * 0.16f
            val castleY = WorldMath.battleTerrainHeight(battle.battleType, castleX, castleZ, w, h, battle.biome, battle.terrainSeed)
            if (WorldMath.isSphereInFrustum(frustumPlanes, castleX, castleY + 26f, castleZ, 150f)) {
                castleBatch.add(castleX, castleY - 2f, castleZ, yawRad = -0.5f, sx = 46f, sy = 44f, sz = 46f)
                siegeCornerTowerBatch.add(castleX - 52f, castleY - 2f, castleZ + 22f, sx = 0.95f, sy = 1.05f, sz = 0.95f)
                siegeCornerTowerBatch.add(castleX + 46f, castleY - 2f, castleZ - 18f, sx = 0.95f, sy = 1.05f, sz = 0.95f)
                villageBatch.add(castleX - 88f, castleY - 1.5f, castleZ + 48f, yawRad = 0.4f, sx = 28f, sy = 25f, sz = 28f)
                bannerBatch.add(castleX, castleY + 48f, castleZ, yawRad = sin(timeSec * 2.0f) * 0.16f, sx = 7.2f, sy = 7.2f, sz = 7.2f, tintR = 0.68f, tintG = 0.16f, tintB = 0.14f, tintBlend = 0.94f, windPhase = -1.8f)
                addSmokeColumn(castleX - 18f, castleY + 34f, castleZ + 12f, timeSec + 0.5f, scale = 12f, fiery = true, groundGlow = false)
            }
            val vilX = w * 0.14f
            val vilZ = h * 0.22f
            val vilY = WorldMath.battleTerrainHeight(battle.battleType, vilX, vilZ, w, h, battle.biome, battle.terrainSeed)
            if (WorldMath.isSphereInFrustum(frustumPlanes, vilX, vilY + 18f, vilZ, 95f)) {
                villageBatch.add(vilX, vilY - 1.5f, vilZ, yawRad = 0.6f, sx = 38f, sy = 34f, sz = 38f)
                addSmokeColumn(vilX - 5f, vilY + 18f, vilZ + 6f, timeSec + 1.1f, scale = 12f, fiery = false)
            }

            // Two opposing medieval war-camps (player west-south vs enemy east-north) grounding the tactical lines!
            for (ci in 0..1) {
                val supX = if (ci == 0) w * 0.20f else w * 0.80f
                val supZ = if (ci == 0) h * 0.72f else h * 0.28f
                val cR = if (ci == 0) 0.20f else 0.72f
                val cG = if (ci == 0) 0.50f else 0.16f
                val cB = if (ci == 0) 0.86f else 0.14f
                val cYaw = if (ci == 0) -0.35f else 2.75f
                val supY = WorldMath.battleTerrainHeight(battle.battleType, supX, supZ, w, h, battle.biome, battle.terrainSeed)
                if (WorldMath.isSphereInFrustum(frustumPlanes, supX, supY + 10f, supZ, 68f)) {
                    marketStallBatch.add(supX, supY, supZ - 14f, yawRad = cYaw, sx = 7.6f, sy = 7.4f, sz = 7.6f, tintR = cR, tintG = cG, tintB = cB, tintBlend = 0.72f)
                    bannerBatch.add(supX + 12f, supY + 20f, supZ - 12f, yawRad = sin(timeSec * 2.2f + ci) * 0.16f, sx = 6.2f, sy = 6.2f, sz = 6.2f, tintR = cR, tintG = cG, tintB = cB, tintBlend = 0.94f, windPhase = -1f - ci * 2.4f)
                    propCartBatch.add(supX - 18f, supY, supZ + 6f, yawRad = cYaw, sx = 4.4f, sy = 4.4f, sz = 4.4f)
                    propHayBatch.add(supX + 16f, supY, supZ + 8f, yawRad = cYaw + 0.5f, sx = 4.2f, sy = 4.2f, sz = 4.2f)
                    propCrateBatch.add(supX - 9f, supY, supZ + 12f, yawRad = 0.2f, sx = 4.0f, sy = 4.0f, sz = 4.0f)
                    propBarrelBatch.add(supX - 4f, supY, supZ + 16f, sx = 4.0f, sy = 4.0f, sz = 4.0f)
                    troughBatch.add(supX + 24f, supY, supZ - 4f, yawRad = cYaw + 0.3f, sx = 5.4f, sy = 5.4f, sz = 5.4f)
                    propFenceBatch.add(supX - 24f, supY, supZ - 18f, yawRad = cYaw + 0.42f, sx = 4.8f, sy = 4.4f, sz = 4.4f)
                    propCampfireBatch.add(supX + 4f, supY, supZ + 18f, sx = 3.8f, sy = 3.8f, sz = 3.8f)
                    smokeBatch.add(supX - 18f, supY + 0.24f, supZ + 6f, yawRad = cYaw, sx = 24f, sy = 1f, sz = 16f, rimGlow = -1.0f, alphaFlag = 0.46f)
                    smokeBatch.add(supX + 16f, supY + 0.24f, supZ + 8f, yawRad = 0.5f, sx = 12f, sy = 1f, sz = 12f, rimGlow = -1.0f, alphaFlag = 0.40f)
                    addSmokeColumn(supX + 4f, supY + 2.5f, supZ + 18f, timeSec + ci * 1.4f, scale = 12.5f, fiery = true, groundGlow = true)
                    propCampfireBatch.add(supX - 16f, supY, supZ + 24f, sx = 3.0f, sy = 3.0f, sz = 3.0f)
                    addSmokeColumn(supX - 16f, supY + 2.0f, supZ + 24f, timeSec + ci * 2.1f + 0.7f, scale = 8.5f, fiery = true, groundGlow = true)
                    if (!isDesert && ci == 0) {
                        wellBatch.add(supX - 30f, supY - 0.1f, supZ + 14f, sx = 5.6f, sy = 5.6f, sz = 5.6f)
                    }
                }
            }

            // Midfield atmospheric beacon fires framing the clash zone & weathered defensive flank stakes
            val midY = WorldMath.battleTerrainHeight(battle.battleType, w * 0.36f, h * 0.38f, w, h, battle.biome, battle.terrainSeed)
            propCampfireBatch.add(w * 0.36f, midY, h * 0.38f, sx = 4.2f, sy = 4.2f, sz = 4.2f)
            addSmokeColumn(w * 0.36f, midY + 3.0f, h * 0.38f, timeSec + 0.9f, scale = 15.5f, fiery = true, groundGlow = true)
            val midY2 = WorldMath.battleTerrainHeight(battle.battleType, w * 0.64f, h * 0.62f, w, h, battle.biome, battle.terrainSeed)
            propCampfireBatch.add(w * 0.64f, midY2, h * 0.62f, sx = 4.0f, sy = 4.0f, sz = 4.0f)
            addSmokeColumn(w * 0.64f, midY2 + 2.8f, h * 0.62f, timeSec + 2.1f, scale = 14.0f, fiery = true, groundGlow = true)
            for (i in 0 until 8) {
                val px = w * (0.24f + (i % 4) * 0.17f)
                val pz = if (i < 4) h * 0.26f else h * 0.74f
                val py = WorldMath.battleTerrainHeight(battle.battleType, px, pz, w, h, battle.biome, battle.terrainSeed)
                if (WorldMath.isSphereInFrustum(frustumPlanes, px, py + 5f, pz, 28f)) {
                    val yaw = ((i * 1.1f) - 0.55f) * 0.35f
                    propPalisadeBatch.add(px, py - 0.3f, pz, yawRad = yaw, pitchRad = if (i < 4) 0.14f else -0.14f, sx = 4.6f, sy = 4.2f, sz = 4.4f)
                    if (i % 2 == 0) {
                        propFenceBatch.add(px + 22f, py, pz + 4f, yawRad = yaw, sx = 4.6f, sy = 4.2f, sz = 4.2f)
                    }
                }
            }
        }

        // Dense Meadow Grass Blades
        val isSiegeMap = battle.battleType == BattleType.SIEGE_ASSAULT || battle.battleType == BattleType.SIEGE_DEFENSE
        val wallZ = h * 0.36f
        val grassRangeSq = if (followHero) 300f * 300f else 640f * 640f
        var gIdx = 0
        while (gIdx < grassScatterCount) {
            val base = gIdx * 4
            val gx = grassScatterData[base]
            val gy = grassScatterData[base + 1]
            val gz = grassScatterData[base + 2]
            val gYaw = grassScatterData[base + 3]
            gIdx++
            val dx = gx - focusX
            val dz = gz - focusZ
            if (dx * dx + dz * dz > grassRangeSq) continue
            if (WorldMath.isSphereInFrustum(frustumPlanes, gx, gy + 3f, gz, 8f)) {
                val sc = 2.05f + ((gx.toInt() xor gz.toInt()) and 3) * 0.36f
                grassBatch.add(
                    gx, gy - 0.08f, gz,
                    yawRad = gYaw,
                    sx = sc, sy = sc * 0.94f, sz = sc,
                    windPhase = gx * 0.08f + gz * 0.06f,
                    alphaFlag = 1f
                )
            }
        }
        // Dense foreground meadow grass around active camera focus (both Arena edges and Isometric battles!)
        if (battle.battleType != BattleType.TOURNAMENT && battle.biome != BattleBiome.DESERT) {
            val step = if (followHero) 5.8f else 9.2f
            val gridSpan = if (followHero) 12 else 12
            val baseCx = floor(focusX / step).toInt()
            val baseCz = floor(focusZ / step).toInt()
            for (dzCell in -gridSpan..gridSpan) {
                for (dxCell in -gridSpan..gridSpan) {
                    val cxCell = baseCx + dxCell
                    val czCell = baseCz + dzCell
                    val hSeed = (cxCell * 73856093) xor (czCell * 19349663)
                    val jx = ((hSeed and 0xFF) / 255f - 0.5f) * step * 0.88f
                    val jz = (((hSeed ushr 8) and 0xFF) / 255f - 0.5f) * step * 0.88f
                    val gx = cxCell * step + jx
                    val gz = czCell * step + jz
                    if (gx < 30f || gx > w - 30f || gz < 30f || gz > h - 30f) continue
                    if (isSiegeMap && gz < wallZ + 12f) continue
                    if (isSiegeMap && abs(gx - w * 0.5f) < 38f && gz in wallZ..wallZ + 440f) continue
                    val roadZ = h * 0.50f + sin(gx * 0.0042f) * 95f
                    if (!isSiegeMap && abs(gz - roadZ) < 18f) continue
                    val gy = WorldMath.battleTerrainHeight(battle.battleType, gx, gz, w, h, battle.biome, battle.terrainSeed)
                    if (!WorldMath.isSphereInFrustum(frustumPlanes, gx, gy + 2f, gz, 6f)) continue
                    val sc = 2.0f + ((hSeed ushr 16) and 3) * 0.36f
                    grassBatch.add(
                        gx, gy - 0.08f, gz,
                        yawRad = ((hSeed ushr 20) and 0xFF) * 0.025f,
                        sx = sc, sy = sc * 1.15f, sz = sc,
                        windPhase = gx * 0.08f + gz * 0.06f,
                        alphaFlag = 1f
                    )
                }
            }
        }

        // Scattered photorealistic pebbles & field stones grounding roads, meadows & siege approaches
        if (battle.battleType != BattleType.TOURNAMENT) {
            val stoneRangeSq = if (followHero) 360f * 360f else 780f * 780f
            val baseRng = (battle.battleType.ordinal * 31 + battle.terrainSeed) and 0xFFFF
            for (sIdx in 0 until 900) {
                val hSeed = ((sIdx + 17) * 73856093) xor (baseRng * 19349663)
                val sx = 45f + ((hSeed and 0xFFF) / 4095f) * (w - 90f)
                val sz = 45f + (((hSeed ushr 12) and 0xFFF) / 4095f) * (h - 90f)
                val dx = sx - focusX
                val dz = sz - focusZ
                if (dx * dx + dz * dz > stoneRangeSq) continue
                if (isSiegeMap && sz < wallZ + 8f) continue
                val sy = WorldMath.battleTerrainHeight(battle.battleType, sx, sz, w, h, battle.biome, battle.terrainSeed)
                if (!WorldMath.isSphereInFrustum(frustumPlanes, sx, sy + 2f, sz, 10f)) continue
                val rScale = 0.55f + ((hSeed ushr 24) and 0xF) / 15f * 0.95f
                rockBatch.add(
                    sx, sy - 0.18f, sz,
                    yawRad = ((hSeed ushr 8) and 0xFF) * 0.025f,
                    sx = rScale * 1.25f, sy = rScale * 0.52f, sz = rScale * 0.95f
                )
            }
        }

        // Airborne Arrows, Crossbow Bolts & Spinning Javelins matching exact ballistic arc
        for (p in battle.projectiles) {
            val gy = WorldMath.battleTerrainHeight(battle.battleType, p.x, p.y, w, h, battle.biome, battle.terrainSeed)
            val ay = gy + 2.2f + p.zHeight * 0.55f
            if (!WorldMath.isSphereInFrustum(frustumPlanes, p.x, ay, p.y, 16f)) continue
            val yaw = -atan2(p.vy, p.vx)
            val horizSpeed = hypot(p.vx, p.vy).coerceAtLeast(1f)
            val pitch = atan2(p.vz * 0.55f, horizSpeed).coerceIn(-1.15f, 1.15f)
            when {
                p.isJavelin -> {
                    val jScale = 4.2f
                    val spin = (timeSec * 14f + (p.id.hashCode() and 0xFF) * 0.1f)
                    WorldMath.setModelMatrix(tmpMatA, 0, p.x, ay, p.y, yawRad = yaw, pitchRad = 0f, rollRad = pitch, sx = jScale, sy = jScale, sz = jScale)
                    WorldMath.setModelMatrix(tmpMatB, 0, 0f, 0f, 0f, yawRad = 0f, pitchRad = spin, rollRad = 0f)
                    Matrix.multiplyMM(tmpMatC, 0, tmpMatA, 0, tmpMatB, 0)
                    javelinBatch.addMatrix(tmpMatC)
                }
                p.isCrossbowBolt -> {
                    val bScale = 3.1f
                    boltBatch.add(p.x, ay, p.y, yawRad = yaw, pitchRad = 0f, rollRad = pitch, sx = bScale, sy = bScale, sz = bScale)
                }
                else -> {
                    val aScale = 3.6f
                    arrowBatch.add(p.x, ay, p.y, yawRad = yaw, pitchRad = 0f, rollRad = pitch, sx = aScale, sy = aScale, sz = aScale)
                }
            }
            // Tapered velocity-aligned air trail tuned per projectile type
            val trailLen = when {
                p.isJavelin -> 32f
                p.isCrossbowBolt -> 24f
                else -> 26f
            }
            val trailW = when {
                p.isJavelin -> 3.8f
                p.isCrossbowBolt -> 2.1f
                else -> 2.7f
            }
            val trR = 1.0f
            val trG = when {
                p.isJavelin -> 0.88f
                p.isCrossbowBolt -> 0.96f
                else -> 0.97f
            }
            val trB = when {
                p.isJavelin -> 0.68f
                p.isCrossbowBolt -> 1.0f
                else -> 0.80f
            }
            val trailAlpha = when {
                p.isJavelin -> 0.72f
                p.isCrossbowBolt -> 0.82f
                else -> 0.76f
            }
            smokeBatch.add(
                p.x, ay, p.y,
                yawRad = yaw, pitchRad = 0f, rollRad = pitch,
                sx = trailLen, sy = trailW, sz = 1f,
                tintR = trR, tintG = trG, tintB = trB, tintBlend = 1f,
                rimGlow = -3.0f,
                alphaFlag = trailAlpha
            )
            // Vertical cross-streak so trail stays crisp from isometric cameras too
            smokeBatch.add(
                p.x, ay, p.y,
                yawRad = yaw, pitchRad = 1.57f, rollRad = pitch,
                sx = trailLen * 0.92f, sy = trailW * 0.88f, sz = 1f,
                tintR = trR, tintG = trG, tintB = trB, tintBlend = 1f,
                rimGlow = -3.0f,
                alphaFlag = trailAlpha * 0.78f
            )
        }

        // Persistent Stuck Arrows, Bolts & Javelins planted cleanly in the earth
        val stuck = persistence.stuckArrows
        for (i in stuck.indices) {
            val sa = stuck[i]
            if (!WorldMath.isSphereInFrustum(frustumPlanes, sa.x, sa.y, sa.z, 10f)) continue
            when (sa.kind) {
                2 -> javelinBatch.add(sa.x, sa.y, sa.z, yawRad = sa.yawRad, pitchRad = 0f, rollRad = sa.pitchRad, sx = 3.9f, sy = 3.9f, sz = 3.9f)
                1 -> boltBatch.add(sa.x, sa.y, sa.z, yawRad = sa.yawRad, pitchRad = 0f, rollRad = sa.pitchRad, sx = 2.9f, sy = 2.9f, sz = 2.9f)
                else -> arrowBatch.add(sa.x, sa.y, sa.z, yawRad = sa.yawRad, pitchRad = 0f, rollRad = sa.pitchRad, sx = 3.3f, sy = 3.3f, sz = 3.3f)
            }
        }

        // Crisp diagonal rain streaks matching overcast/wet biomes & sieges (in both hero & tactical views)
        val hasRain = battle.battleType != BattleType.TOURNAMENT && (
            battle.biome == BattleBiome.FOREST ||
                battle.biome == BattleBiome.HIGHLANDS ||
                battle.biome == BattleBiome.COASTAL_RIVER ||
                isSiegeMap
            )
        if (hasRain) {
            val rainCount = if (followHero) 420 else 320
            val camDirYaw = atan2(camPos[0] - focusX, camPos[2] - focusZ)
            val rainBaseY = if (followHero) {
                camPos[1] + 58f
            } else {
                WorldMath.battleTerrainHeight(battle.battleType, focusX, focusZ, w, h, battle.biome, battle.terrainSeed) + 115f
            }
            for (rIdx in 0 until rainCount) {
                val seed = rIdx * 1.618034f
                val isNear = (rIdx and 1) == 0
                val fallCycle = (timeSec * (if (isNear) 3.4f else 2.6f) + seed * 3.7f) % 1.0f
                val spread = if (followHero) (if (isNear) 82f else 138f) else (if (isNear) 165f else 245f)
                val rx = (if (followHero) camPos[0] else focusX) + sin(seed * 19.3f) * spread - fallCycle * 34f
                val rz = (if (followHero) camPos[2] else focusZ) + cos(seed * 31.7f) * spread - fallCycle * 13f
                val ry = rainBaseY - fallCycle * 132f
                smokeBatch.add(
                    rx, ry, rz,
                    yawRad = camDirYaw,
                    pitchRad = 0.09f,
                    rollRad = 0.26f,
                    sx = if (isNear) 1.75f else 1.25f,
                    sy = if (isNear) 4.1f else 2.9f,
                    sz = if (isNear) 1.75f else 1.25f,
                    rimGlow = -2.0f,
                    alphaFlag = (if (isNear) 0.26f else 0.16f + (rIdx % 3) * 0.05f) * (1f - abs(fallCycle - 0.5f) * 1.35f).coerceAtLeast(0f)
                )
            }
        }

        // Biome-authentic atmosphere: dual-layer snow flurries, desert wind-swept sand wisps, falling leaves, pollen & siege embers
        run {
            val isSnow = battle.biome == BattleBiome.SNOW_TUNDRA
            val isDesert = battle.biome == BattleBiome.DESERT
            val isForest = battle.biome == BattleBiome.FOREST || battle.biome == BattleBiome.HIGHLANDS
            val moteCount = when {
                isSnow -> if (followHero) 300 else 240
                isDesert -> if (followHero) 240 else 190
                else -> if (followHero) 210 else 160
            }
            for (mIdx in 0 until moteCount) {
                val seed = mIdx * 2.39996f
                val isNear = (mIdx and 1) == 0
                val isLeaf = isForest && (mIdx % 4 == 0)
                val isSandWisp = isDesert && (mIdx % 3 != 0)
                val isEmber = isSiegeMap && (mIdx % 3 == 0)
                val layerSpread = when {
                    isSnow -> if (isNear) (if (followHero) 120f else 245f) else (if (followHero) 230f else 440f)
                    isDesert -> if (followHero) 195f else 390f
                    else -> if (followHero) 175f else 375f
                }
                val driftRate = when {
                    isSnow -> if (isNear) 0.78f else 0.44f
                    isDesert -> if (isSandWisp) 1.35f else 0.52f
                    isLeaf -> 0.42f
                    else -> 0.24f
                }
                val drift = timeSec * driftRate + seed
                val windAdvance = if (isSandWisp) {
                    (((timeSec * (if (isNear) 68f else 46f) + mIdx * 19.7f) % (layerSpread * 2f)) - layerSpread)
                } else {
                    0f
                }
                val mx = focusX + (if (isSandWisp) windAdvance else sin(seed * 7.3f) * layerSpread) + sin(drift * (if (isSnow) 0.95f else 0.7f)) * (if (isSnow) (if (isNear) 38f else 24f) else 32f)
                val mz = focusZ + cos(seed * 11.1f) * layerSpread + cos(drift * 0.5f) * (if (isSandWisp) 18f else 28f)
                val mgy = WorldMath.battleTerrainHeight(battle.battleType, mx, mz, w, h, battle.biome, battle.terrainSeed)
                val rise = when {
                    isSnow -> {
                        val fallSpeed = if (isNear) 0.23f else 0.12f
                        val ceiling = if (isNear) (if (followHero) 56f else 72f) else (if (followHero) 92f else 118f)
                        (1f - ((timeSec * fallSpeed + mIdx * 0.13f) % 1f)) * ceiling
                    }
                    isLeaf -> (1f - ((timeSec * 0.12f + mIdx * 0.13f) % 1f)) * (if (followHero) 68f else 84f)
                    isSandWisp -> 1.8f + ((sin(drift * 0.85f + seed) * 0.5f + 0.5f) * (if (isNear) 12f else 24f))
                    else -> 3.5f + ((timeSec * 0.13f + mIdx * 0.19f) % 1f) * (if (followHero) 44f else 64f)
                }
                val my = mgy + rise
                if (!WorldMath.isSphereInFrustum(frustumPlanes, mx, my, mz, if (isSandWisp) 18f else 8f)) continue
                val mScaleX = when {
                    isSnow -> (if (isNear) 2.25f else 1.25f) + (mIdx % 3) * 0.48f
                    isSandWisp -> (if (isNear) 9.5f else 13.5f) + (mIdx % 3) * 3.2f
                    isLeaf -> 2.15f + (mIdx % 3) * 0.55f
                    isEmber -> 1.50f + (mIdx % 2) * 0.55f
                    else -> 2.65f + (mIdx % 3) * 1.15f
                }
                val mScaleY = when {
                    isSandWisp -> 1.85f + (mIdx % 3) * 0.55f
                    isLeaf -> mScaleX * 0.52f
                    else -> mScaleX
                }
                val mAlpha = when {
                    isSnow -> (if (isNear) 0.72f else 0.44f) + 0.22f * sin(drift * 2.1f)
                    isSandWisp -> (if (isNear) 0.22f else 0.14f) + 0.08f * sin(drift * 1.4f)
                    else -> 0.62f + 0.34f * sin(drift * 2.2f)
                }
                smokeBatch.add(
                    mx, my, mz,
                    yawRad = when {
                        isSandWisp -> 0.08f * sin(drift * 0.9f)
                        isLeaf -> drift * 2.2f
                        else -> drift
                    },
                    pitchRad = if (isLeaf) sin(drift * 3.1f) * 0.8f else 0f,
                    sx = mScaleX, sy = mScaleY, sz = if (isSandWisp) mScaleX * 0.65f else mScaleX,
                    tintR = when {
                        isSnow -> if (isNear) 0.98f else 0.86f
                        isSandWisp -> 0.92f
                        isLeaf -> if ((mIdx and 1) == 0) 0.82f else 0.42f
                        else -> 1.0f
                    },
                    tintG = when {
                        isSnow -> if (isNear) 0.99f else 0.91f
                        isSandWisp -> 0.76f
                        isLeaf -> if ((mIdx and 1) == 0) 0.58f else 0.64f
                        isEmber -> 0.54f
                        else -> 0.90f
                    },
                    tintB = when {
                        isSnow -> 1.0f
                        isSandWisp -> 0.50f
                        isLeaf -> if ((mIdx and 1) == 0) 0.18f else 0.22f
                        isEmber -> 0.16f
                        else -> 0.62f
                    },
                    tintBlend = 1f,
                    rimGlow = when {
                        isEmber -> 1.95f
                        isSandWisp -> 0.14f
                        else -> 0.22f
                    },
                    windPhase = if (isEmber) 6f else seed,
                    alphaFlag = mAlpha.coerceIn(0.05f, 0.96f)
                )
            }
        }

        // Clash Sparks & Combat Impact Particles (paired bright core flash + flying warm embers)
        for (pt in battle.particles) {
            val gy = WorldMath.battleTerrainHeight(battle.battleType, pt.x, pt.y, w, h, battle.biome, battle.terrainSeed)
            val ageFrac = (1f - (pt.life / pt.maxLife.coerceAtLeast(0.05f))).coerceIn(0f, 1f)
            val py = gy + 5.8f + (1f - ageFrac) * 2.2f + sin(ageFrac * PI.toFloat()) * 3.2f
            if (!WorldMath.isSphereInFrustum(frustumPlanes, pt.x, py, pt.y, 10f)) continue
            val pr = WorldMath.argbR(pt.colorHex)
            val pg = WorldMath.argbG(pt.colorHex)
            val pb = WorldMath.argbB(pt.colorHex)
            val isSpark = (pr + pg) > 1.32f
            val pScale = if (isSpark) pt.radius * 0.90f else pt.radius * (1.10f + ageFrac * 0.85f)
            val yaw = atan2(pt.vy, pt.vx) + ageFrac * 1.4f
            smokeBatch.add(
                pt.x, py, pt.y,
                yawRad = yaw,
                sx = pScale, sy = pScale, sz = pScale,
                tintR = pr, tintG = pg, tintB = pb, tintBlend = 1f,
                rimGlow = if (isSpark) 2.4f * (1f - ageFrac) else 0f,
                windPhase = if (isSpark) 6f else pt.x * 0.1f,
                alphaFlag = ageFrac
            )
            if (isSpark && ageFrac < 0.45f) {
                // Crisp hot white-gold steel impact flash core on fresh melee hits
                val coreS = pt.radius * (1.45f - ageFrac * 1.6f)
                smokeBatch.add(
                    pt.x, py, pt.y,
                    yawRad = yaw + 0.7f,
                    sx = coreS, sy = coreS, sz = coreS,
                    tintR = 1.0f, tintG = 0.95f, tintB = 0.76f, tintBlend = 1f,
                    rimGlow = 3.0f * (1f - ageFrac * 2.0f),
                    windPhase = 6f,
                    alphaFlag = 0.20f + ageFrac * 0.8f
                )
            }
        }

        // Ground move-order waypoint and rally rings removed for a cleaner, natural battlefield view.

        // Rigged Soldiers, Cavalry, Heroes & Persistent Fallen Corpses
        for (u in battle.units) {
            if (!u.alive && !persistence.shouldRenderCorpse(u.id)) continue
            val gy = WorldMath.battleTerrainHeight(battle.battleType, u.x, u.y, w, h, battle.biome, battle.terrainSeed)
            if (!WorldMath.isSphereInFrustum(frustumPlanes, u.x, gy + 12f, u.y, 28f)) continue
            val isFormationSelected = !followHero && u.isPlayerTeam && (
                battle.selectedFormation == FormationSelection.ALL ||
                    battle.selectedFormation.name == u.formation.name
                )
            addUnitInstances(u, gy, timeSec, followHero, focusX, focusZ, isFormationSelected)
        }

        sortSkinnedCommandsByVao()
    }

    private fun addWheelDust(x: Float, baseY: Float, z: Float, timeSec: Float, scale: Float) {
        for (p in 0 until 3) {
            val cycle = (timeSec * 0.52f + p * 0.33f) % 1.0f
            val px = x + sin(timeSec * 1.1f + p * 1.9f) * scale * 0.26f
            val py = baseY + cycle * scale * 0.95f
            val pz = z + cycle * scale * 1.25f
            val s = scale * (0.48f + cycle * 0.92f)
            smokeBatch.add(
                px, py, pz,
                yawRad = timeSec * 0.16f + p,
                sx = s, sy = s * 0.78f, sz = s,
                tintR = 0.76f, tintG = 0.67f, tintB = 0.52f, tintBlend = 1f,
                rimGlow = 0f,
                windPhase = p * 1.7f,
                alphaFlag = 0.34f + cycle * 0.62f
            )
        }
    }

    private fun addSmokeColumn(
        x: Float,
        baseY: Float,
        z: Float,
        timeSec: Float,
        scale: Float,
        fiery: Boolean,
        groundGlow: Boolean = true
    ) {
        val flicker = 0.88f + 0.12f * sin(timeSec * 9.5f + x * 0.13f) + 0.07f * cos(timeSec * 16.3f + z * 0.17f)
        if (fiery) {
            considerPointLight(
                x = x, y = baseY + scale * 0.45f, z = z,
                radius = (scale * 9.2f).coerceIn(58f, 165f),
                r = 1.0f, g = 0.50f, b = 0.14f,
                intensity = (0.78f + (scale / 16f).coerceIn(0f, 0.90f)) * flicker
            )
            // Soft flickering firelight pool painting amber-gold illumination onto sand, stone & grass beneath the fire
            if (groundGlow) {
                val poolScale = scale * (2.65f * flicker)
                smokeBatch.add(
                    x, baseY - 1.9f, z,
                    yawRad = 0f,
                    sx = poolScale, sy = 1f, sz = poolScale,
                    tintR = 1.0f, tintG = 0.54f, tintB = 0.14f, tintBlend = 1f,
                    rimGlow = -4.0f,
                    windPhase = 3f,
                    alphaFlag = 0.46f * flicker
                )
            }
            // Layered procedural flickering teardrop flames anchored cleanly inside the brazier/hearth
            for (fl in 0 until 3) {
                val fYaw = fl * 1.047f + sin(timeSec * 0.9f + fl) * 0.18f
                val fOffX = if (fl == 0) 0f else cos(fl * 2.2f + x) * scale * 0.14f
                val fOffZ = if (fl == 0) 0f else sin(fl * 2.2f + z) * scale * 0.14f
                val fH = scale * (if (fl == 0) 1.55f else 1.18f) * flicker
                val fW = scale * (if (fl == 0) 1.12f else 0.92f) * flicker
                smokeBatch.add(
                    x + fOffX, baseY + fH * 0.42f, z + fOffZ,
                    yawRad = fYaw,
                    sx = fW, sy = fH, sz = fW,
                    tintR = 1.0f, tintG = if (fl == 0) 0.80f else 0.44f, tintB = if (fl == 0) 0.28f else 0.08f, tintBlend = 1f,
                    rimGlow = 1.95f * flicker,
                    windPhase = 5f,
                    alphaFlag = (fl * 0.31f + x * 0.05f) % 1.0f
                )
            }
            // Rising pinpoint incandescent sparks with soft golden bloom halos
            for (em in 0 until 4) {
                val cycle = (timeSec * (0.48f + em * 0.07f) + em * 0.25f) % 1.0f
                val ey = baseY + scale * 0.45f + cycle * scale * 2.95f
                val ex = x + sin(timeSec * 1.85f + em * 1.7f) * scale * 0.36f + cycle * scale * 0.48f
                val ez = z + cos(timeSec * 1.45f + em * 1.3f) * scale * 0.28f
                val es = scale * (0.20f + (em and 1) * 0.08f)
                smokeBatch.add(
                    ex, ey, ez,
                    yawRad = 0f,
                    sx = es, sy = es, sz = es,
                    tintR = 1.0f, tintG = 0.62f, tintB = 0.14f, tintBlend = 1f,
                    rimGlow = 2.6f * flicker,
                    windPhase = 6f,
                    alphaFlag = cycle * 0.82f
                )
            }
        }
        val smokeCount = if (fiery) 4 else 6
        for (p in 0 until smokeCount) {
            val cycle = ((timeSec * 0.24f + p * (1f / smokeCount)) % 1.0f)
            val py = baseY + (if (fiery) scale * 0.65f else 0f) + cycle * scale * 2.45f
            val px = x + sin(timeSec * 0.72f + p * 1.3f) * scale * 0.30f + cycle * scale * 0.68f
            val pz = z + cos(timeSec * 0.58f + p * 1.1f) * scale * 0.22f
            val s = scale * (0.58f + cycle * 1.36f)
            smokeBatch.add(
                px, py, pz,
                yawRad = timeSec * 0.18f + p * 1.1f,
                sx = s, sy = s, sz = s,
                tintR = if (fiery) 0.24f else 0.36f,
                tintG = if (fiery) 0.23f else 0.38f,
                tintB = if (fiery) 0.26f else 0.44f,
                tintBlend = 1f,
                rimGlow = 0f,
                windPhase = p * 1.3f,
                alphaFlag = cycle
            )
        }
    }

    private fun considerPointLight(x: Float, y: Float, z: Float, radius: Float, r: Float, g: Float, b: Float, intensity: Float) {
        val dx = x - curFocusX
        val dz = z - curFocusZ
        val dSq = dx * dx + dz * dz
        if (dSq > 360f * 360f) return
        var slot = -1
        if (ptLightCount < 12) {
            slot = ptLightCount++
        } else {
            var worstIdx = 0
            var worstD = ptLightDistSq[0]
            for (i in 1 until 12) {
                if (ptLightDistSq[i] > worstD) {
                    worstD = ptLightDistSq[i]
                    worstIdx = i
                }
            }
            if (dSq < worstD) slot = worstIdx
        }
        if (slot < 0) return
        ptLightDistSq[slot] = dSq
        val o = slot * 4
        ptLightPosRad[o] = x
        ptLightPosRad[o + 1] = y
        ptLightPosRad[o + 2] = z
        ptLightPosRad[o + 3] = radius
        ptLightCol[o] = r
        ptLightCol[o + 1] = g
        ptLightCol[o + 2] = b
        ptLightCol[o + 3] = intensity
    }

    private fun addUnitInstances(
        u: BattleUnit,
        gy: Float,
        timeSec: Float,
        followHero: Boolean,
        focusX: Float,
        focusZ: Float,
        isFormationSelected: Boolean
    ) {
        val skBank = skinnedBank ?: return

        val rawTr = WorldMath.argbR(u.colorHex)
        val rawTg = WorldMath.argbG(u.colorHex)
        val rawTb = WorldMath.argbB(u.colorHex)
        // Vivid Definitive Edition heraldry tint so friend vs foe reads instantly
        val tr = (rawTr * 0.90f + 0.10f).coerceIn(0f, 1f)
        val tg = (rawTg * 0.90f + 0.10f).coerceIn(0f, 1f)
        val tb = (rawTb * 0.90f + 0.10f).coerceIn(0f, 1f)

        val palOff = (abs(u.id.hashCode()) % 6) * 3
        val er = earthClothPalette[palOff]
        val eg = earthClothPalette[palOff + 1]
        val eb = earthClothPalette[palOff + 2]
        val clothBlend = when {
            u.isHero || u.isCommanderLord -> if (followHero) 0.58f else 0.78f
            u.tier >= 3 -> if (followHero) 0.40f else 0.60f
            else -> if (followHero) 0.28f else 0.48f
        }
        val cr = er * (1f - clothBlend) + tr * clothBlend
        val cg = eg * (1f - clothBlend) + tg * clothBlend
        val cb = eb * (1f - clothBlend) + tb * clothBlend

        val tierStature = when {
            u.isHero || u.isCommanderLord -> 1.0f
            u.tier >= 6 -> 1.07f
            u.tier == 5 -> 1.04f
            u.tier == 4 -> 1.01f
            u.tier == 3 -> 0.99f
            u.tier == 2 -> 0.97f
            else -> 0.95f
        }
        val baseScale = if (followHero) {
            when {
                u.isHero -> 6.8f
                u.isCommanderLord -> 6.5f
                else -> 6.1f
            }
        } else {
            // Bold high-detail tactical scale so armor, crests, shields, and horses read sharply
            when {
                u.isHero -> 8.5f
                u.isCommanderLord -> 8.15f
                else -> 7.6f
            }
        }
        val scale = baseScale * tierStature
        val modelYaw = -u.facingAngle
        val humanoidYaw = modelYaw + PI.toFloat() * 0.5f
        val unitSeed = (u.id.hashCode() and 0xFFFF) * 0.013f

        val speed = hypot(u.vx, u.vy)
        val maxRefSpeed = if (u.isMounted) 118f else 62f
        val moveWeight = if (u.alive) (speed / maxRefSpeed).coerceIn(0f, 1.18f) else 0f
        val isMoving = moveWeight > 0.04f && u.alive

        var relStrafe = 0f
        if (isMoving) {
            val moveAngle = atan2(u.vy, u.vx)
            relStrafe = sin(moveAngle - u.facingAngle)
        }

        val walkFreq = if (u.isMounted) 8.8f else 6.6f
        val phase = timeSec * walkFreq + unitSeed
        val hitFlash = (u.hitFlashTimer / 0.18f).coerceIn(0f, 1f)
        val deathElapsed = if (!u.alive) persistence.deathElapsedSec(u.id, timeSec) else 0f
        val mudGrime = persistence.mudOf(u.id)
        val bloodStain = persistence.bloodOf(u.id)
        val verticalBob = if (isMoving) abs(sin(phase)) * (if (u.isMounted) 0.09f else 0.03f) * moveWeight else 0f
        val rimGlow = when {
            u.isHero -> 0.28f
            u.isCommanderLord -> 0.18f
            isFormationSelected -> 0.10f
            else -> 0f
        }

        var gallopRoll = 0f
        val mountedActive = u.isMounted && u.alive

        // Grounded Contact Shadow Disc + AoE2:DE Team / Selection / Hero Ground Rings (culled relative to camera focus)
        val cdx = u.x - focusX
        val cdz = u.y - focusZ
        val cullSq = if (followHero) 460f * 460f else 900f * 900f
        if (cdx * cdx + cdz * cdz < cullSq) {
            val shRx = when {
                !u.alive -> scale * 1.18f
                mountedActive -> scale * 1.48f
                else -> scale * 0.86f
            }
            val shRz = when {
                !u.alive -> scale * 0.90f
                mountedActive -> scale * 0.94f
                else -> scale * 0.86f
            }
            smokeBatch.add(
                u.x, gy + 0.24f, u.y,
                yawRad = modelYaw,
                sx = shRx, sy = 1f, sz = shRz,
                rimGlow = -1.0f,
                alphaFlag = when {
                    !u.alive -> 0.52f
                    mountedActive -> 0.62f
                    else -> 0.54f
                }
            )
        }

        // 1) Rigged Warhorse / Steed (stays collapsed on battlefield when rider falls!)
        if (u.isMounted) {
            val horsePath = IroncrownAssetCatalog.resolveHorseGlbPath(u.culture, u.id.hashCode(), u.tier)
            val horseSpec = TroopModelBlueprint.resolveHorseForUnit(u)
            val horseGpu = skBank.getOrLoadHorseForUnit(
                spec = horseSpec,
                baseAssetPath = horsePath,
                allowSyncParse = false,
                fallbackAssetPath = "ironcrown/horses/warhorse_bay.glb"
            )
            if (horseGpu != null) {
                val horseY = if (u.alive) gy + verticalBob * 0.45f * scale else gy + 0.10f * scale
                gallopRoll = if (u.alive) sin(phase) * 0.048f * moveWeight else 0f
                val horseBank = if (u.alive) -relStrafe * 0.07f * moveWeight else 0f
                val horseClip = IroncrownAssetCatalog.selectHorseClip(
                    alive = u.alive,
                    moveSpeedRatio = moveWeight,
                    hitFlashTimer = if (u.alive) u.hitFlashTimer else 0f
                )
                val hLoop = u.alive && horseClip != "hit"
                val hRate = if (u.alive && isMoving && hLoop) (0.70f + moveWeight * 0.58f).coerceIn(0.60f, 1.38f) else 1f
                val hAnim = updateAnimState(horseAnimStates, u.id, horseClip, hLoop, hRate, timeSec)
                val hEvalTime = when {
                    !u.alive -> deathElapsed
                    horseClip == "hit" -> ((0.20f - u.hitFlashTimer).coerceAtLeast(0f) / 0.20f) *
                        (horseGpu.model.animations[horseClip]?.duration ?: 0.34f)
                    else -> timeSec + unitSeed
                }
                val hBlendW = if (hAnim.prevClip != null) ((timeSec - hAnim.curStartSec) / hAnim.blendDur).coerceIn(0f, 1f) else 1f
                val hCmd = acquireSkinnedCmd()
                hCmd.mesh = horseGpu
                WorldMath.setModelMatrix(
                    hCmd.modelMat, 0,
                    u.x, horseY, u.y,
                    yawRad = modelYaw, pitchRad = horseBank, rollRad = gallopRoll,
                    sx = scale, sy = scale, sz = scale
                )
                GlbAssetLoader.evaluateJointMatrices(
                    model = horseGpu.model,
                    clipName = horseClip,
                    timeSec = hEvalTime,
                    loop = hLoop,
                    scratchLocal = scratchJointLocal,
                    scratchWorld = scratchJointWorld,
                    outSkinMats = hCmd.jointMats,
                    playbackRate = hRate,
                    prevClipName = hAnim.prevClip,
                    prevTimeSec = if (hAnim.prevLoop) timeSec + unitSeed else (timeSec - hAnim.prevStartSec).coerceAtLeast(0f),
                    prevLoop = hAnim.prevLoop,
                    blendWeight = hBlendW,
                    prevPlaybackRate = hAnim.prevRate
                )
                hCmd.tintR = tr; hCmd.tintG = tg; hCmd.tintB = tb; hCmd.tintA = if (followHero) 0.34f else 0.48f
                hCmd.hitFlash = hitFlash; hCmd.rimGlow = if (u.isHero && u.alive) 0.16f else 0f
                hCmd.mudGrime = mudGrime; hCmd.bloodStain = bloodStain * 0.55f
                hCmd.castShadow = u.alive
            }

            if (mountedActive && moveWeight > 0.48f) {
                val dxF = u.x - focusX
                val dzF = u.y - focusZ
                val dustRangeSq = if (followHero) 260f * 260f else 600f * 600f
                if (dxF * dxF + dzF * dzF < dustRangeSq) {
                    val curBiome = snapshot?.battle?.biome
                    val dustR = if (curBiome == BattleBiome.SNOW_TUNDRA) 0.92f else if (curBiome == BattleBiome.DESERT) 0.84f else 0.68f
                    val dustG = if (curBiome == BattleBiome.SNOW_TUNDRA) 0.95f else if (curBiome == BattleBiome.DESERT) 0.74f else 0.60f
                    val dustB = if (curBiome == BattleBiome.SNOW_TUNDRA) 1.00f else if (curBiome == BattleBiome.DESERT) 0.54f else 0.46f
                    WorldMath.localToWorldOut(u.x, gy, u.y, modelYaw, 0f, 0f, scale, -0.82f, 0.24f, 0f, tmpA)
                    val puffCycle = (timeSec * 3.8f + unitSeed) % 1.0f
                    smokeBatch.add(
                        tmpA[0], tmpA[1] + puffCycle * 3.6f, tmpA[2],
                        yawRad = modelYaw + puffCycle * 1.6f,
                        sx = 4.6f + puffCycle * 4.4f, sy = 3.4f + puffCycle * 3.0f, sz = 4.6f + puffCycle * 4.4f,
                        tintR = dustR, tintG = dustG, tintB = dustB, tintBlend = 1f,
                        rimGlow = 0.08f,
                        windPhase = unitSeed,
                        alphaFlag = 0.46f + puffCycle * 0.50f
                    )
                    // Secondary lower trailing dust cloud for thunderous cavalry charges
                    val trailCycle = (timeSec * 3.2f + unitSeed + 0.5f) % 1.0f
                    smokeBatch.add(
                        tmpA[0] - cos(modelYaw) * 2.8f, tmpA[1] + trailCycle * 2.2f, tmpA[2] + sin(modelYaw) * 2.8f,
                        yawRad = modelYaw - trailCycle * 1.2f,
                        sx = 3.6f + trailCycle * 3.8f, sy = 2.6f + trailCycle * 2.4f, sz = 3.6f + trailCycle * 3.8f,
                        tintR = dustR, tintG = dustG, tintB = dustB, tintBlend = 1f,
                        windPhase = unitSeed + 0.7f,
                        alphaFlag = 0.54f + trailCycle * 0.44f
                    )
                }
            }
        } else if (u.alive && moveWeight > 0.72f) {
            // Subtle marching boot dust / snow spray behind sprinting infantry
            val dxF = u.x - focusX
            val dzF = u.y - focusZ
            val dustRangeSq = if (followHero) 180f * 180f else 360f * 360f
            if (dxF * dxF + dzF * dzF < dustRangeSq && ((u.id.hashCode() and 1) == 0)) {
                val curBiome = snapshot?.battle?.biome
                val dustR = if (curBiome == BattleBiome.SNOW_TUNDRA) 0.90f else 0.66f
                val dustG = if (curBiome == BattleBiome.SNOW_TUNDRA) 0.94f else 0.58f
                val dustB = if (curBiome == BattleBiome.SNOW_TUNDRA) 0.98f else 0.46f
                val puffCycle = (timeSec * 3.0f + unitSeed) % 1.0f
                smokeBatch.add(
                    u.x, gy + 0.6f + puffCycle * 1.8f, u.y,
                    yawRad = modelYaw + puffCycle,
                    sx = 2.4f + puffCycle * 2.0f, sy = 1.8f + puffCycle * 1.5f, sz = 2.4f + puffCycle * 2.0f,
                    tintR = dustR, tintG = dustG, tintB = dustB, tintBlend = 1f,
                    windPhase = unitSeed,
                    alphaFlag = 0.64f + puffCycle * 0.36f
                )
            }
        }

        // 2) Rigged Soldier / Knight / Lord / Hero (GLB local forward is +Z -> yaw = modelYaw + PI/2)
        val charPath = IroncrownAssetCatalog.resolveCharacterGlbPath(u)
        val unitSpec = TroopModelBlueprint.resolveForBattleUnit(u)
        val fallbackChar = "ironcrown/characters/${
            IroncrownAssetCatalog.resolveCultureSlug(u.culture, "${u.troopId}_${u.name}", u.colorHex)
        }_heavy_infantry.glb"
        val charGpu = skBank.getOrLoadForUnit(
            spec = unitSpec,
            baseAssetPath = charPath,
            allowSyncParse = false,
            fallbackAssetPath = fallbackChar
        ) ?: return
        val unitIsCrossbow = u.isCrossbow || u.troopId.contains("crossbow")
        val isChargingLance = mountedActive && !u.isRanged && u.weaponKind == WeaponKind.POLEARM && (moveWeight > 0.48f || u.chargeMomentum > 0.30f)
        val isThrowing = u.alive && u.swingAnimTimer > 0f && u.lastAttackWasThrow
        val maxSwingDur = when {
            isThrowing -> 0.48f
            u.isRanged && unitIsCrossbow -> 0.52f
            u.isRanged -> 0.56f
            mountedActive && u.weaponKind == WeaponKind.POLEARM -> 0.44f
            mountedActive -> 0.50f
            u.weaponKind == WeaponKind.TWO_HANDED -> 0.56f
            u.weaponKind == WeaponKind.POLEARM -> 0.44f
            else -> 0.48f
        }
        val swingT = if (u.swingAnimTimer > 0f && u.alive) (1f - (u.swingAnimTimer / maxSwingDur).coerceIn(0f, 1f)) else -1f
        val clipName = IroncrownAssetCatalog.selectHumanoidClip(
            alive = u.alive,
            isMounted = mountedActive,
            isMoving = isMoving,
            moveSpeedRatio = moveWeight,
            isRanged = u.isRanged,
            isCrossbow = unitIsCrossbow,
            isBlocking = u.isBlocking,
            hitFlashTimer = u.hitFlashTimer,
            swingAnimTimer = u.swingAnimTimer,
            weaponKind = u.weaponKind,
            isBraced = u.isBraced,
            isChargingLance = isChargingLance,
            isThrowing = isThrowing
        )

        val clipLoop = u.alive && swingT < 0f && u.hitFlashTimer <= 0.04f
        val animTime = when {
            !u.alive -> deathElapsed
            swingT >= 0f -> {
                val clipDur = charGpu.model.animations[clipName]?.duration ?: 0.5f
                swingT * clipDur
            }
            u.hitFlashTimer > 0.04f -> ((0.20f - u.hitFlashTimer).coerceAtLeast(0f) / 0.20f) *
                (charGpu.model.animations[clipName]?.duration ?: 0.32f)
            else -> timeSec + unitSeed
        }
        val playbackRate = when {
            !clipLoop -> 1f
            clipName == "run" -> (0.85f + moveWeight * 0.55f)
            clipName == "walk" -> (0.78f + moveWeight * 0.65f)
            clipName == "mount" || clipName == "cavalry_couch" -> (0.75f + moveWeight * 0.65f)
            else -> 1f
        }
        val animState = updateAnimState(humanoidAnimStates, u.id, clipName, clipLoop, playbackRate, timeSec)
        val blendW = if (animState.prevClip != null) ((timeSec - animState.curStartSec) / animState.blendDur).coerceIn(0f, 1f) else 1f
        val prevEvalT = if (animState.prevLoop) timeSec + unitSeed else (timeSec - animState.prevStartSec).coerceAtLeast(0f)

        val recoilAmt = if (u.alive && u.hitRecoilTimer > 0f) (u.hitRecoilTimer / 0.30f).coerceIn(0f, 1f) else 0f
        val recoilPitch = -sin(recoilAmt * PI.toFloat()) * 0.26f
        val recoilRoll = sin(unitSeed * 13f) * recoilAmt * 0.16f

        val uCmd = acquireSkinnedCmd()
        uCmd.mesh = charGpu
        if (mountedActive) {
            WorldMath.localToWorldOut(
                u.x, gy + verticalBob * 0.45f * scale, u.y,
                modelYaw, -relStrafe * 0.07f * moveWeight, gallopRoll,
                scale, -0.02f, 0.54f, 0f, tmpA
            )
            WorldMath.setModelMatrix(
                uCmd.modelMat, 0,
                tmpA[0], tmpA[1], tmpA[2],
                yawRad = humanoidYaw,
                pitchRad = gallopRoll * 0.45f + recoilPitch * 0.6f,
                rollRad = -relStrafe * 0.07f * moveWeight + recoilRoll * 0.6f,
                sx = scale, sy = scale, sz = scale
            )
        } else {
            val deadOffset = if (!u.alive && u.isMounted) 0.56f * scale else 0f
            val deadDx = if (!u.alive && u.isMounted) -sin(modelYaw) * deadOffset else 0f
            val deadDz = if (!u.alive && u.isMounted) cos(modelYaw) * deadOffset else 0f
            val riderYaw = humanoidYaw + (if (u.isBlocking && !u.isRanged) -0.14f else 0f)
            WorldMath.setModelMatrix(
                uCmd.modelMat, 0,
                u.x + deadDx, gy + verticalBob * scale, u.y + deadDz,
                yawRad = riderYaw,
                pitchRad = (if (isMoving) 0.08f * moveWeight else 0f) + recoilPitch,
                rollRad = recoilRoll,
                sx = scale, sy = scale, sz = scale
            )
        }

        GlbAssetLoader.evaluateJointMatrices(
            model = charGpu.model,
            clipName = clipName,
            timeSec = animTime,
            loop = clipLoop,
            scratchLocal = scratchJointLocal,
            scratchWorld = scratchJointWorld,
            outSkinMats = uCmd.jointMats,
            mountedRider = mountedActive,
            gallopRollRad = gallopRoll,
            playbackRate = playbackRate,
            outRightHandMat = tmpHandRMat,
            outLeftHandMat = tmpHandLMat,
            prevClipName = animState.prevClip,
            prevTimeSec = prevEvalT,
            prevLoop = animState.prevLoop,
            blendWeight = blendW,
            prevPlaybackRate = animState.prevRate
        )
        uCmd.tintR = cr; uCmd.tintG = cg; uCmd.tintB = cb; uCmd.tintA = if (followHero) 0.30f else 0.42f
        uCmd.hitFlash = hitFlash; uCmd.rimGlow = rimGlow
        uCmd.mudGrime = mudGrime; uCmd.bloodStain = bloodStain
        uCmd.castShadow = u.alive

        if (!u.alive) return

        // 3) Dedicated Equipment Attachments (hand-locked via outRightHandMat / outLeftHandMat skin matrices)
        if (isThrowing) {
            // Hold gleaming javelin poised in throwing hand until release at swingT = 0.60
            if (swingT < 0.60f) {
                WorldMath.setModelMatrix(
                    tmpMatA, 0,
                    tx = 0.73f, ty = 1.03f, tz = 0.04f,
                    yawRad = -1.57f, pitchRad = 0f, rollRad = 0.14f - swingT * 0.42f,
                    sx = 0.92f, sy = 0.92f, sz = 0.92f
                )
                Matrix.multiplyMM(tmpMatB, 0, tmpHandRMat, 0, tmpMatA, 0)
                Matrix.multiplyMM(tmpMatC, 0, uCmd.modelMat, 0, tmpMatB, 0)
                javelinBatch.addMatrix(tmpMatC, hitFlash = hitFlash, rimGlow = rimGlow)
            }
        } else if (!u.isRanged) {
            val attachWeaponBatch = resolveWeaponBatch(u, mountedActive, charGpu.model.hasBakedWeapon)
            if (attachWeaponBatch != null) {
                val weapPitchX = when {
                    clipName == "cavalry_couch" -> 1.54f
                    clipName == "brace_spear" -> 1.08f
                    clipName == "spear_thrust" && swingT >= 0f -> 0.78f + sin(swingT * PI.toFloat()) * 0.72f
                    clipName == "overhead_strike" && swingT >= 0f -> 0.28f + swingT * 0.95f
                    clipName == "sword_slash" && swingT >= 0f -> 0.42f + swingT * 0.58f
                    clipName == "cavalry_slash" && swingT >= 0f -> 0.55f + swingT * 0.68f
                    attachWeaponBatch === lanceBatch -> if (mountedActive && (moveWeight > 0.45f || swingT >= 0f)) 1.50f else 0.70f
                    attachWeaponBatch === glaiveBatch || attachWeaponBatch === halberdBatch -> 0.54f
                    attachWeaponBatch === spearBatch -> 0.70f
                    attachWeaponBatch === falxBatch || attachWeaponBatch === greatswordBatch || attachWeaponBatch === axeBatch -> 0.50f
                    else -> 0.64f
                }
                WorldMath.setModelMatrix(
                    tmpMatA, 0,
                    tx = 0.73f, ty = 1.03f, tz = 0.04f,
                    yawRad = 0f, pitchRad = weapPitchX, rollRad = 0f
                )
                Matrix.multiplyMM(tmpMatB, 0, tmpHandRMat, 0, tmpMatA, 0)
                Matrix.multiplyMM(tmpMatC, 0, uCmd.modelMat, 0, tmpMatB, 0)
                if (attachWeaponBatch === lanceBatch) {
                    // Faction-tinted heraldic swallowtail pennant while lance steel/wood/gold stay pure
                    attachWeaponBatch.addMatrix(tmpMatC, tintR = tr, tintG = tg, tintB = tb, tintBlend = 0.90f, hitFlash = hitFlash, rimGlow = rimGlow)
                } else {
                    attachWeaponBatch.addMatrix(tmpMatC, hitFlash = hitFlash, rimGlow = rimGlow)
                }
                // Crisp melee slash motion streak mid-strike (amber flare for heavy chopping/crushing arms, steel-white for blades/lances)
                if (swingT in 0.28f..0.72f) {
                    val slashFade = sin(((swingT - 0.28f) / 0.44f) * PI.toFloat())
                    val isHeavyCleaver = attachWeaponBatch === axeBatch || attachWeaponBatch === glaiveBatch ||
                        attachWeaponBatch === falxBatch || attachWeaponBatch === maceBatch || attachWeaponBatch === halberdBatch
                    val tipDist = if (u.weaponKind == WeaponKind.POLEARM) 12.5f else if (u.weaponKind == WeaponKind.TWO_HANDED) 11f else 8.4f
                    WorldMath.localToWorldOut(u.x, gy + (if (mountedActive) 0.42f else 0f) * scale, u.y, humanoidYaw, 0f, 0f, scale, 0.25f, 1.25f, 0.85f, tmpA)
                    smokeBatch.add(
                        tmpA[0], tmpA[1], tmpA[2],
                        yawRad = modelYaw + (swingT - 0.5f) * 1.4f,
                        pitchRad = if (u.weaponKind == WeaponKind.TWO_HANDED || isHeavyCleaver) 0.85f else 0.12f,
                        rollRad = -0.35f,
                        sx = tipDist * 1.85f, sy = if (isHeavyCleaver) 6.0f else 5.2f, sz = 1f,
                        tintR = 1.0f,
                        tintG = if (isHeavyCleaver) 0.72f else 0.96f,
                        tintB = if (isHeavyCleaver) 0.34f else 0.84f,
                        tintBlend = 1f,
                        rimGlow = -3.0f,
                        alphaFlag = slashFade * 0.86f
                    )
                }
            }
        } else if (!charGpu.model.hasBakedWeapon) {
            if (unitIsCrossbow) {
                // Crossbowmen hold forged steel-prod arbalests horizontally forward!
                WorldMath.setModelMatrix(
                    tmpMatA, 0,
                    tx = 0.62f, ty = 1.05f, tz = 0.16f,
                    yawRad = 0f, pitchRad = 1.48f, rollRad = 0f
                )
                Matrix.multiplyMM(tmpMatB, 0, tmpHandRMat, 0, tmpMatA, 0)
                Matrix.multiplyMM(tmpMatC, 0, uCmd.modelMat, 0, tmpMatB, 0)
                crossbowBatch.addMatrix(tmpMatC, hitFlash = hitFlash, rimGlow = rimGlow)
                // Seated heavy crossbow quarrel resting right on the arbalest rail during aim
                if (swingT in 0.24f..0.72f) {
                    tmpVecA[0] = 0.73f; tmpVecA[1] = 1.05f; tmpVecA[2] = 0.22f; tmpVecA[3] = 1f
                    Matrix.multiplyMV(tmpVecB, 0, tmpHandRMat, 0, tmpVecA, 0)
                    Matrix.multiplyMV(tmpVecC, 0, uCmd.modelMat, 0, tmpVecB, 0)
                    boltBatch.add(tmpVecC[0], tmpVecC[1], tmpVecC[2], yawRad = modelYaw, sx = 2.8f, sy = 2.8f, sz = 2.8f)
                }
            } else {
                WorldMath.setModelMatrix(
                    tmpMatA, 0,
                    tx = -0.73f, ty = 1.05f, tz = 0.14f,
                    yawRad = 0f, pitchRad = 0.15f, rollRad = 0f
                )
                Matrix.multiplyMM(tmpMatB, 0, tmpHandLMat, 0, tmpMatA, 0)
                Matrix.multiplyMM(tmpMatC, 0, uCmd.modelMat, 0, tmpMatB, 0)
                bowBatch.addMatrix(tmpMatC, hitFlash = hitFlash, rimGlow = rimGlow)
                // Nocked feathered arrow tracked directly between animated bow hand (L) and draw hand (R)!
                if (swingT in 0.04f..0.72f) {
                    tmpVecA[0] = -0.73f; tmpVecA[1] = 1.03f; tmpVecA[2] = 0.04f; tmpVecA[3] = 1f
                    Matrix.multiplyMV(tmpVecB, 0, tmpHandLMat, 0, tmpVecA, 0)
                    Matrix.multiplyMV(tmpVecC, 0, uCmd.modelMat, 0, tmpVecB, 0)
                    val bx = tmpVecC[0]; val by = tmpVecC[1]; val bz = tmpVecC[2]
                    tmpVecA[0] = 0.73f; tmpVecA[1] = 1.03f; tmpVecA[2] = 0.04f; tmpVecA[3] = 1f
                    Matrix.multiplyMV(tmpVecB, 0, tmpHandRMat, 0, tmpVecA, 0)
                    Matrix.multiplyMV(tmpVecC, 0, uCmd.modelMat, 0, tmpVecB, 0)
                    val dx = bx - tmpVecC[0]; val dy = by - tmpVecC[1]; val dz = bz - tmpVecC[2]
                    val aimYaw = -atan2(dz, dx)
                    val horiz = hypot(dx, dz).coerceAtLeast(0.01f)
                    val aimPitch = atan2(dy, horiz).coerceIn(-0.6f, 0.6f)
                    arrowBatch.add(
                        (bx + tmpVecC[0]) * 0.5f,
                        (by + tmpVecC[1]) * 0.5f,
                        (bz + tmpVecC[2]) * 0.5f,
                        yawRad = aimYaw,
                        pitchRad = 0f,
                        rollRad = aimPitch,
                        sx = 3.2f, sy = 3.2f, sz = 3.2f
                    )
                }
            }
        }

        // Left hand shield (locked cleanly to sculpted forearm/gauntlet bone!)
        if (!u.isRanged && u.hasShield && !charGpu.model.hasBakedShield) {
            val sBatch = when {
                u.formation == TroopFormation.ARCHERS -> shieldPaviseBatch
                u.culture == CultureId.STYRGJA || u.culture == CultureId.BATTANIA ||
                    u.culture == CultureId.ASARAI || u.culture == CultureId.KHUZAAR -> shieldRoundBatch
                u.tier >= 4 -> shieldKiteBatch
                else -> shieldHeaterBatch
            }
            WorldMath.setModelMatrix(
                tmpMatA, 0,
                tx = -0.71f, ty = 1.04f, tz = 0.15f,
                yawRad = if (u.isBlocking) 1.48f else 2.82f,
                pitchRad = if (u.isBlocking) -0.08f else 0.06f,
                rollRad = 0f
            )
            Matrix.multiplyMM(tmpMatB, 0, tmpHandLMat, 0, tmpMatA, 0)
            Matrix.multiplyMM(tmpMatC, 0, uCmd.modelMat, 0, tmpMatB, 0)
            sBatch.addMatrix(tmpMatC, tintR = tr, tintG = tg, tintB = tb, tintBlend = 0.75f, hitFlash = hitFlash, rimGlow = rimGlow)
        }

        // Back bow (hero melee backup) / quiver (only if unit uses arrows) / Lord standard banner
        if (u.isHero && !u.isRanged) {
            WorldMath.localToWorldOut(u.x, gy + (if (mountedActive) 0.46f else 0f) * scale, u.y, humanoidYaw, 0f, 0f, scale, -0.06f, 1.24f, -0.22f, tmpA)
            bowBatch.add(tmpA[0], tmpA[1], tmpA[2], yawRad = humanoidYaw, pitchRad = 0.18f, rollRad = 0.35f, sx = scale, sy = scale, sz = scale)
        }
        if ((u.isHero || u.isRanged) && !charGpu.model.hasBakedWeapon) {
            WorldMath.localToWorldOut(u.x, gy + (if (mountedActive) 0.46f else 0f) * scale, u.y, humanoidYaw, 0f, 0f, scale, 0.12f, 1.18f, -0.20f, tmpA)
            quiverBatch.add(tmpA[0], tmpA[1], tmpA[2], yawRad = humanoidYaw, pitchRad = -0.32f, rollRad = 0.12f, sx = scale, sy = scale, sz = scale)
        }
        if (u.isCommanderLord) {
            WorldMath.localToWorldOut(u.x, gy + (if (mountedActive) 0.46f else 0f) * scale, u.y, humanoidYaw, 0f, 0f, scale, -0.18f, 1.26f, -0.24f, tmpA)
            bannerBatch.add(
                tmpA[0], tmpA[1], tmpA[2],
                yawRad = modelYaw + sin(timeSec * 2.4f + unitSeed) * 0.10f,
                sx = scale * 0.85f, sy = scale * 0.95f, sz = scale * 0.85f,
                tintR = tr, tintG = tg, tintB = tb, tintBlend = 0.88f,
                windPhase = -1f - (unitSeed % 6.28f)
            )
        }
    }

    private fun updateAnimState(
        map: HashMap<String, UnitAnimState>,
        unitId: String,
        newClip: String,
        newLoop: Boolean,
        newRate: Float,
        timeSec: Float
    ): UnitAnimState {
        val st = map[unitId]
        if (st == null) {
            return UnitAnimState(
                curClip = newClip,
                curStartSec = timeSec,
                curLoop = newLoop,
                curRate = newRate,
                lastSeenSec = timeSec
            ).also { map[unitId] = it }
        }
        if (st.curClip != newClip) {
            st.prevClip = st.curClip
            st.prevStartSec = st.curStartSec
            st.prevLoop = st.curLoop
            st.prevRate = st.curRate
            st.curClip = newClip
            st.curStartSec = timeSec
            st.curLoop = newLoop
            st.curRate = newRate
            st.blendDur = when (newClip) {
                "hit", "death" -> 0.07f
                "sword_slash", "overhead_strike", "spear_thrust", "cavalry_slash", "javelin_throw" -> 0.09f
                "block", "brace_spear", "cavalry_couch" -> 0.12f
                else -> 0.18f
            }
        } else {
            st.curLoop = newLoop
            st.curRate = newRate
        }
        st.lastSeenSec = timeSec
        return st
    }

    private fun resolveWeaponBatch(
        u: BattleUnit,
        mountedActive: Boolean,
        hasBakedWeapon: Boolean
    ): InstanceBatch? {
        val id = u.troopId
        return when (id) {
            "emp_menavliaton", "emp_elite_menavliaton",
            "khu_khan_guard", "khu_kheshig", "khu_darkhan" -> glaiveBatch
            "bat_falx", "bat_vet_falx" -> falxBatch
            "vla_billman", "vla_voulgier", "vla_pikeman", "sty_heavy_spearman" -> halberdBatch
            "asa_mamluke_axeman", "asa_mamluke_guard", "asa_palace_guard",
            "sty_axeman", "sty_huscarl", "sty_ulfhednar", "sty_berserker",
            "bat_wildling", "bat_picked_warrior" -> axeBatch
            "vla_sergeant", "emp_legionary", "asa_mamluke", "asa_mamluke_regular",
            "khu_torguud" -> maceBatch
            "khu_heavy_lancer" -> if (mountedActive) lanceBatch else glaiveBatch
            else -> when (u.weaponKind) {
                WeaponKind.POLEARM -> if (mountedActive) lanceBatch else spearBatch
                WeaponKind.TWO_HANDED -> when (u.culture) {
                    CultureId.STYRGJA -> axeBatch
                    CultureId.BATTANIA -> if (id.contains("falx")) falxBatch else greatswordBatch
                    CultureId.KHUZAAR -> glaiveBatch
                    CultureId.ASARAI -> axeBatch
                    else -> greatswordBatch
                }
                else -> if (!hasBakedWeapon) {
                    if (u.culture == CultureId.ASARAI || u.culture == CultureId.KHUZAAR) scimitarBatch else swordBatch
                } else null
            }
        }
    }

    private fun rebuildTerrainAndScatter(battle: BattleState) {
        if (isSameValidGlContext(glContext)) {
            if (terrainVao != 0 && GLES30.glIsVertexArray(terrainVao)) {
                GLES30.glDeleteVertexArrays(1, intArrayOf(terrainVao), 0)
            }
            if (terrainVbo != 0 && GLES30.glIsBuffer(terrainVbo)) {
                GLES30.glDeleteBuffers(1, intArrayOf(terrainVbo), 0)
            }
            if (terrainIbo != 0 && GLES30.glIsBuffer(terrainIbo)) {
                GLES30.glDeleteBuffers(1, intArrayOf(terrainIbo), 0)
            }
        }
        terrainVao = 0; terrainVbo = 0; terrainIbo = 0

        val w = battle.arenaWidth
        val h = battle.arenaHeight
        val cols = 272
        val rows = 192
        val dx = w / cols
        val dz = h / rows

        val verts = FloatArray((cols + 1) * (rows + 1) * 13)
        val indices = IntArray(cols * rows * 6)

        val hs = FloatArray((cols + 1) * (rows + 1))
        for (iz in 0..rows) {
            val z = iz * dz
            for (ix in 0..cols) {
                val x = ix * dx
                hs[iz * (cols + 1) + ix] = WorldMath.battleTerrainHeight(battle.battleType, x, z, w, h, battle.biome, battle.terrainSeed)
            }
        }

        val isSiege = battle.battleType == BattleType.SIEGE_ASSAULT || battle.battleType == BattleType.SIEGE_DEFENSE
        val isArena = battle.battleType == BattleType.TOURNAMENT
        val wallZ = h * 0.36f

        for (iz in 0..rows) {
            val z = iz * dz
            for (ix in 0..cols) {
                val x = ix * dx
                val idx = iz * (cols + 1) + ix
                val y = hs[idx]

                val hL = hs[iz * (cols + 1) + (ix - 1).coerceAtLeast(0)]
                val hR = hs[iz * (cols + 1) + (ix + 1).coerceAtMost(cols)]
                val hD = hs[(iz - 1).coerceAtLeast(0) * (cols + 1) + ix]
                val hU = hs[(iz + 1).coerceAtMost(rows) * (cols + 1) + ix]
                val nx = hL - hR
                val ny = 2f * dx
                val nz = hD - hU
                val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)

                var r = 0.62f; var g = 0.68f; var b = 0.50f
                var wGrass = 0.84f
                var wSoil = 0.16f
                var wRock = 0.0f
                var wSnowSand = 0.0f

                if (isArena) {
                    val dist = hypot((x - w * 0.5f) * 0.78f, z - h * 0.5f)
                    val edgeBlend = ((dist - 275f) / 48f).coerceIn(0f, 1f)
                    val ringRut = exp(-((dist - 140f) * (dist - 140f)) / 2400f)
                    val pitCenter = (1f - (dist / 120f).coerceIn(0f, 1f))
                    val outerApron = ((dist - 210f) / 65f).coerceIn(0f, 1f) * (1f - edgeBlend)
                    wGrass = 0.05f * (1f - edgeBlend)
                    wSoil = (0.50f + ringRut * 0.32f - pitCenter * 0.16f + outerApron * 0.14f) * (1f - edgeBlend) + 0.10f * edgeBlend
                    wSnowSand = (0.45f + pitCenter * 0.18f - ringRut * 0.24f) * (1f - edgeBlend)
                    wRock = edgeBlend * 0.90f
                    r = (0.80f - ringRut * 0.14f - outerApron * 0.08f) * (1f - edgeBlend) + 0.58f * edgeBlend
                    g = (0.67f - ringRut * 0.12f - outerApron * 0.07f) * (1f - edgeBlend) + 0.56f * edgeBlend
                    b = (0.44f - ringRut * 0.09f) * (1f - edgeBlend) + 0.52f * edgeBlend
                } else if (isSiege) {
                    val castleInside = ((wallZ - z) / 26f).coerceIn(0f, 1f)
                    val approachDist = abs(x - w * 0.5f)
                    val approachSoil = (1f - ((approachDist - 36f) / 76f).coerceIn(0f, 1f)) *
                        (1f - ((z - (wallZ + 440f)) / 95f).coerceIn(0f, 1f)) *
                        (1f - castleInside)
                    // Twin churned mud wheel-tracks carved by East/West flank siege towers
                    val leftLane = (1f - (abs(x - 480f) / 36f).coerceIn(0f, 1f)) * (1f - ((z - (wallZ + 410f)) / 80f).coerceIn(0f, 1f)) * (1f - castleInside)
                    val rightLane = (1f - (abs(x - 1920f) / 36f).coerceIn(0f, 1f)) * (1f - ((z - (wallZ + 410f)) / 80f).coerceIn(0f, 1f)) * (1f - castleInside)
                    val towerRut = max(leftLane, rightLane)
                    // Scorched soot apron directly outside the gatehouse
                    val gateScorch = exp(-((x - w * 0.5f) * (x - w * 0.5f) + (z - wallZ - 32f) * (z - wallZ - 32f)) / 6500f)
                    wRock = castleInside * 0.86f
                    wSoil = (0.20f + approachSoil * 0.76f + towerRut * 0.58f + castleInside * 0.14f).coerceIn(0f, 1f)
                    wGrass = ((1f - approachSoil * 0.86f - towerRut * 0.66f) * (1f - castleInside)).coerceIn(0f, 1f)
                    r = (0.65f + approachSoil * 0.05f - towerRut * 0.06f - gateScorch * 0.20f).coerceAtLeast(0.28f)
                    g = (0.60f - approachSoil * 0.06f - towerRut * 0.08f - gateScorch * 0.22f).coerceAtLeast(0.25f)
                    b = (0.45f + castleInside * 0.14f - gateScorch * 0.14f).coerceAtLeast(0.22f)
                } else {
                    val roadZ = h * 0.50f + sin(x * 0.0042f) * 95f
                    val distRoad = abs(z - roadZ)
                    val roadFactor = 1f - ((distRoad - 18f) / 48f).coerceIn(0f, 1f)
                    when (battle.biome) {
                        BattleBiome.SNOW_TUNDRA -> {
                            val rockSlope = ((y - 12.5f) / 8f).coerceIn(0f, 1f)
                            wSnowSand = (0.82f - rockSlope * 0.45f).coerceIn(0f, 1f)
                            wRock = rockSlope * 0.65f
                            wSoil = roadFactor * 0.35f
                            wGrass = (1f - wSnowSand - wRock - wSoil).coerceAtLeast(0f)
                            r = 0.86f; g = 0.90f; b = 0.96f
                        }
                        BattleBiome.DESERT -> {
                            val ridgeRock = ((y - 15f) / 8f).coerceIn(0f, 1f)
                            wSnowSand = 0.86f - ridgeRock * 0.35f
                            wRock = ridgeRock * 0.45f
                            wSoil = 0.14f + roadFactor * 0.28f
                            wGrass = 0f
                            r = 0.86f; g = 0.74f; b = 0.48f
                        }
                        BattleBiome.HIGHLANDS -> {
                            val cragRock = ((y - 9.0f) / 9f).coerceIn(0f, 1f)
                            wRock = 0.24f + cragRock * 0.68f
                            wSoil = 0.22f + roadFactor * 0.45f
                            wGrass = (1f - wRock - wSoil * 0.6f).coerceIn(0f, 1f)
                            r = 0.61f + cragRock * 0.07f; g = 0.58f; b = 0.46f + cragRock * 0.08f
                        }
                        BattleBiome.FOREST -> {
                            val hillRock = ((y - 13f) / 9f).coerceIn(0f, 1f)
                            wGrass = (0.76f - roadFactor * 0.62f - hillRock * 0.45f).coerceAtLeast(0f)
                            wSoil = 0.24f + roadFactor * 0.60f
                            wRock = hillRock * 0.45f
                            r = 0.56f + roadFactor * 0.10f; g = 0.55f - roadFactor * 0.05f; b = 0.41f
                        }
                        BattleBiome.STEPPE -> {
                            wGrass = 0.48f * (1f - roadFactor * 0.6f)
                            wSoil = 0.36f + roadFactor * 0.52f
                            wSnowSand = 0.16f
                            wRock = ((y - 10f) / 9f).coerceIn(0f, 0.35f)
                            r = 0.74f; g = 0.65f; b = 0.46f
                        }
                        BattleBiome.COASTAL_RIVER -> {
                            val p1 = ((battle.terrainSeed and 0xFF) / 255f) * 6.283f
                            val riverCenter = h * 0.50f + sin(x * 0.0038f + p1) * 110f
                            val bankFactor = (1f - ((abs(z - riverCenter) - 85f) / 65f).coerceIn(0f, 1f))
                            wSnowSand = bankFactor * 0.68f
                            wSoil = 0.22f + bankFactor * 0.20f
                            wGrass = (1f - bankFactor * 0.85f).coerceAtLeast(0f)
                            r = 0.63f + bankFactor * 0.20f; g = 0.60f + bankFactor * 0.06f; b = 0.45f + bankFactor * 0.16f
                        }
                        BattleBiome.PLAINS -> {
                            val hillRock = ((y - 11.5f) / 9f).coerceIn(0f, 1f)
                            wSoil = 0.30f + roadFactor * 0.68f
                            wRock = hillRock * 0.54f
                            wGrass = (1f - roadFactor * 0.86f) * (1f - hillRock * 0.58f)
                            r = 0.64f + roadFactor * 0.08f
                            g = 0.59f - roadFactor * 0.05f
                            b = 0.43f + hillRock * 0.14f
                        }
                    }
                }

                val vOff = idx * 13
                verts[vOff + 0] = x
                verts[vOff + 1] = y
                verts[vOff + 2] = z
                verts[vOff + 3] = nx / nLen
                verts[vOff + 4] = ny / nLen
                verts[vOff + 5] = nz / nLen
                verts[vOff + 6] = r
                verts[vOff + 7] = g
                verts[vOff + 8] = b
                verts[vOff + 9] = wGrass
                verts[vOff + 10] = wSoil
                verts[vOff + 11] = wRock
                verts[vOff + 12] = wSnowSand
            }
        }

        var ptr = 0
        for (iz in 0 until rows) {
            for (ix in 0 until cols) {
                val a = iz * (cols + 1) + ix
                val b = a + 1
                val c = (iz + 1) * (cols + 1) + ix
                val d = c + 1
                indices[ptr++] = a; indices[ptr++] = c; indices[ptr++] = b
                indices[ptr++] = b; indices[ptr++] = c; indices[ptr++] = d
            }
        }

        val vao = IntArray(1)
        GLES30.glGenVertexArrays(1, vao, 0)
        terrainVao = vao[0]
        terrainVbo = MedievalShaders.uploadStaticFloatBuffer(verts).first
        val (ibo, ic) = MedievalShaders.uploadStaticIndexBuffer(indices)
        terrainIbo = ibo
        terrainIndexCount = ic

        GLES30.glBindVertexArray(terrainVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, terrainVbo)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, terrainIbo)
        val stride = 13 * 4
        GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1); GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 12)
        GLES30.glEnableVertexAttribArray(2); GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 24)
        GLES30.glEnableVertexAttribArray(3); GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, stride, 36)
        GLES30.glBindVertexArray(0)

        grassScatterCount = 0
        if (!isArena) {
            val rng = Random(4201 + battle.battleType.ordinal * 31 + battle.terrainSeed)
            for (i in 0 until 7600) {
                val gx = 40f + rng.nextFloat() * (w - 80f)
                val gz = 40f + rng.nextFloat() * (h - 80f)
                if (isSiege && gz < wallZ + 12f) continue
                if (isSiege && abs(gx - w * 0.5f) < 38f && gz in wallZ..wallZ + 440f) continue
                val roadZ = h * 0.50f + sin(gx * 0.0042f) * 95f
                if (!isSiege && abs(gz - roadZ) < 22f) continue
                val gy = WorldMath.battleTerrainHeight(battle.battleType, gx, gz, w, h, battle.biome, battle.terrainSeed)
                val base = grassScatterCount * 4
                grassScatterData[base] = gx
                grassScatterData[base + 1] = gy
                grassScatterData[base + 2] = gz
                grassScatterData[base + 3] = rng.nextFloat() * 6.283f
                grassScatterCount++
            }
        }
    }
}

class BattleGLSurfaceView(context: Context) : EglTextureView(context) {
    val renderer = Battle3DRenderer(context.applicationContext)

    init {
        setRenderer(renderer, onReleaseGl = { renderer.releaseGlResources() })
    }

    fun updatePowerState(
        pausedOrDeploy: Boolean,
        followHero: Boolean,
        zoom: Float,
        targetX: Float,
        targetZ: Float,
        yawRad: Float
    ) {
        setTargetFrameIntervalMs(33L)
    }
}
