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
    private val persistence = BattlefieldPersistence()

    private var skyVao = 0
    private var skyVbo = 0
    private var terrainVao = 0
    private var terrainVbo = 0
    private var terrainIbo = 0
    private var terrainIndexCount = 0
    private var glContext: EGLContext = EGL14.EGL_NO_CONTEXT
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
    private val grassScatterData = FloatArray(1200 * 4)
    private var grassScatterCount = 0

    // Reusable per-frame instance batches (weapons, shields, projectiles, structures, props & flora)
    private val swordBatch = InstanceBatch(64)
    private val scimitarBatch = InstanceBatch(64)
    private val greatswordBatch = InstanceBatch(64)
    private val axeBatch = InstanceBatch(64)
    private val spearBatch = InstanceBatch(128)
    private val lanceBatch = InstanceBatch(96)
    private val bowBatch = InstanceBatch(64)
    private val arrowBatch = InstanceBatch(320)

    private val shieldHeaterBatch = InstanceBatch(128)
    private val shieldRoundBatch = InstanceBatch(128)
    private val shieldPaviseBatch = InstanceBatch(64)
    private val shieldKiteBatch = InstanceBatch(96)
    private val quiverBatch = InstanceBatch(64)

    private val treeOakBatch = InstanceBatch(128)
    private val treePineBatch = InstanceBatch(128)
    private val grassBatch = InstanceBatch(1200)
    private val rockBatch = InstanceBatch(96)
    private val propBarrelBatch = InstanceBatch(64)
    private val propCrateBatch = InstanceBatch(64)
    private val propHayBatch = InstanceBatch(48)
    private val propCampfireBatch = InstanceBatch(16)
    private val propCartBatch = InstanceBatch(16)
    private val propShrubBatch = InstanceBatch(128)
    private val propFenceBatch = InstanceBatch(64)
    private val propPalisadeBatch = InstanceBatch(64)

    private val siegeWallBatch = InstanceBatch(48)
    private val siegeCornerTowerBatch = InstanceBatch(16)
    private val siegeGateClosedBatch = InstanceBatch(4)
    private val siegeGateBrokenBatch = InstanceBatch(4)
    private val siegeTowerBatch = InstanceBatch(8)
    private val batteringRamBatch = InstanceBatch(4)
    private val longBannerBatch = InstanceBatch(16)
    private val bannerBatch = InstanceBatch(24)
    private val smokeBatch = InstanceBatch(1024)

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

    private val earthClothPalette = floatArrayOf(
        0.42f, 0.36f, 0.28f,
        0.37f, 0.50f, 0.47f,
        0.48f, 0.34f, 0.26f,
        0.27f, 0.29f, 0.33f,
        0.52f, 0.45f, 0.33f,
        0.39f, 0.27f, 0.24f
    )

    // Preallocated per-biome lighting tables (zenithRGB, horizonRGB, sunRGB, ambientSkyRGB, fogRGB)
    private val litSnowTundra = floatArrayOf(0.24f, 0.40f, 0.66f, 0.74f, 0.82f, 0.92f, 2.70f, 2.78f, 2.95f, 0.44f, 0.56f, 0.80f, 0.74f, 0.82f, 0.92f)
    private val litDesert = floatArrayOf(0.20f, 0.44f, 0.82f, 0.92f, 0.80f, 0.64f, 3.65f, 2.90f, 2.02f, 0.42f, 0.48f, 0.68f, 0.88f, 0.77f, 0.62f)
    private val litHighlands = floatArrayOf(0.32f, 0.34f, 0.44f, 0.62f, 0.64f, 0.74f, 2.15f, 2.08f, 2.10f, 0.42f, 0.46f, 0.58f, 0.60f, 0.62f, 0.72f)
    private val litForest = floatArrayOf(0.29f, 0.32f, 0.41f, 0.58f, 0.61f, 0.70f, 2.05f, 2.02f, 1.98f, 0.38f, 0.44f, 0.54f, 0.56f, 0.59f, 0.68f)
    private val litSteppe = floatArrayOf(0.22f, 0.44f, 0.78f, 0.86f, 0.83f, 0.72f, 3.35f, 2.82f, 2.08f, 0.40f, 0.52f, 0.76f, 0.80f, 0.78f, 0.70f)
    private val litCoastalRiver = floatArrayOf(0.30f, 0.34f, 0.45f, 0.62f, 0.65f, 0.76f, 2.25f, 2.18f, 2.18f, 0.42f, 0.48f, 0.62f, 0.60f, 0.64f, 0.75f)
    private val litPlains = floatArrayOf(0.20f, 0.42f, 0.76f, 0.74f, 0.82f, 0.92f, 3.20f, 2.74f, 2.08f, 0.36f, 0.52f, 0.82f, 0.72f, 0.80f, 0.88f)

    private val allBatches by lazy {
        listOf(
            swordBatch, scimitarBatch, greatswordBatch, axeBatch, spearBatch, lanceBatch, bowBatch, arrowBatch,
            shieldHeaterBatch, shieldRoundBatch, shieldPaviseBatch, shieldKiteBatch, quiverBatch,
            treeOakBatch, treePineBatch, grassBatch, rockBatch,
            propBarrelBatch, propCrateBatch, propHayBatch, propCampfireBatch, propCartBatch, propShrubBatch, propFenceBatch, propPalisadeBatch,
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
                shadowFbo = ShadowMapFbo(1024)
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
                terrainProg = MedievalShaders.TerrainProgram()
                initStage = 2
            }
            2 -> {
                instProg = MedievalShaders.InstancedProgram()
                shadowInstProg = MedievalShaders.ShadowInstancedProgram()
                initStage = 3
            }
            3 -> {
                skinnedProg = MedievalShaders.SkinnedProgram()
                shadowSkinnedProg = MedievalShaders.ShadowSkinnedProgram()
                initStage = 4
            }
            4 -> {
                texBank = PbrMaterialBank(appContext, deferredUpload = true)
                meshes = MedievalModelLibrary(appContext, deferredUpload = true)
                skinnedBank = SkinnedModelBank(appContext)
                initStage = 5
            }
            5 -> {
                if (texBank?.uploadNextStage() != false) {
                    initStage = 6
                }
            }
            6 -> {
                if (battleForTerrain != null) {
                    rebuildTerrainAndScatter(battleForTerrain)
                    lastTerrainType = battleForTerrain.battleType
                    lastTerrainBiome = battleForTerrain.biome
                    lastTerrainSeed = battleForTerrain.terrainSeed
                    lastTerrainW = battleForTerrain.arenaWidth.toInt()
                    lastTerrainH = battleForTerrain.arenaHeight.toInt()
                    initStage = 7
                }
            }
            7 -> {
                if (meshes?.uploadNextBatch(maxMeshes = 6, maxBudgetNs = 5_000_000L) != false) {
                    initStage = 8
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
        persistence.resetGl()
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
        val shadowRadius = if (snap.followHero) 125f else 320f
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
            }

            persistence.update(battle, animTimeSec)
            populateSceneInstances(battle, animTimeSec, snap.followHero)

            val focusMoved = abs(focusX - lastShadowFocusX) > 2.5f ||
                abs(focusZ - lastShadowFocusZ) > 2.5f ||
                abs(shadowRadius - lastShadowRadius) > 5f
            val sceneStatic = battle.isPaused || battle.isDeploymentPhase
            val runShadow = !shadowRenderedOnce || (!battle.isPaused && (focusMoved || (!sceneStatic && frameCounter % 2 == 0)))

            // 1) Shadow Pass (static/instanced + rigged skinned units)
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
                GLES30.glUniform1f(sp.uTimeLoc, timeSec)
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

        // 2) Main Forward Pass
        GLES30.glViewport(0, 0, viewW, viewH)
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
            GLES30.glBindVertexArray(skyVao)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
            GLES30.glBindVertexArray(0)
            GLES30.glDepthMask(true)
            GLES30.glEnable(GLES30.GL_CULL_FACE)
        }

        val fogDens = if (isOvercastBiome) {
            if (snap.followHero) 0.00092f else 0.00046f
        } else {
            if (snap.followHero) 0.00054f else 0.00028f
        }
        val isSiege = battle.battleType == BattleType.SIEGE_ASSAULT || battle.battleType == BattleType.SIEGE_DEFENSE
        val isWetWeather = battle.battleType != BattleType.TOURNAMENT && (isOvercastBiome || isSiege)
        val rainWetness = if (isOvercastBiome) 0.48f else if (isSiege) 0.24f else 0.0f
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
            GLES30.glUniform3f(tp.uAmbientGroundLoc, 0.14f, 0.19f, 0.22f)
            GLES30.glUniform3f(tp.uFogColorLoc, biomeLit[12], biomeLit[13], biomeLit[14])
            GLES30.glUniform1f(tp.uFogDensityLoc, fogDens)
            GLES30.glUniform1f(tp.uUvScaleLoc, 0.088f)
            GLES30.glUniform1f(tp.uTimeLoc, animTimeSec)
            GLES30.glUniform1f(tp.uWaterLevelLoc, waterLevel)
            GLES30.glUniform2f(tp.uArenaSizeLoc, battle.arenaWidth, battle.arenaHeight)
            GLES30.glUniform1f(tp.uHasScarMapLoc, if (persistence.scarTexId != 0) 1f else 0f)
            GLES30.glUniform1f(tp.uRainWetnessLoc, rainWetness)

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
                drawSkinnedMainPass(skn, bank!!, sfbo?.depthTexId ?: dummyScarTexId, fogDens, biomeLit)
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
                GLES30.glUniform3f(ip.uAmbientGroundLoc, 0.14f, 0.19f, 0.22f)
                GLES30.glUniform3f(ip.uFogColorLoc, biomeLit[12], biomeLit[13], biomeLit[14])
                GLES30.glUniform1f(ip.uFogDensityLoc, fogDens)
                GLES30.glUniform1f(ip.uTimeLoc, animTimeSec)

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
    }

    private fun drawOpaqueBatches(lib: MedievalModelLibrary, includeColor: Boolean) {
        swordBatch.drawInstanced(lib.weaponSword, includeColor)
        scimitarBatch.drawInstanced(lib.weaponScimitar, includeColor)
        greatswordBatch.drawInstanced(lib.weaponGreatsword, includeColor)
        axeBatch.drawInstanced(lib.weaponAxe, includeColor)
        spearBatch.drawInstanced(lib.weaponSpear, includeColor)
        lanceBatch.drawInstanced(lib.weaponLance, includeColor)
        bowBatch.drawInstanced(lib.weaponBow, includeColor)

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
        biomeLit: FloatArray
    ) {
        GLES30.glUseProgram(prog.programId)
        GLES30.glUniformMatrix4fv(prog.uVpLoc, 1, false, vpMat, 0)
        GLES30.glUniformMatrix4fv(prog.uLightVpLoc, 1, false, lightVpMat, 0)
        GLES30.glUniform3fv(prog.uCamPosLoc, 1, camPos, 0)
        GLES30.glUniform3fv(prog.uSunDirLoc, 1, sunDir, 0)
        GLES30.glUniform3f(prog.uSunColorLoc, biomeLit[6], biomeLit[7], biomeLit[8])
        GLES30.glUniform3f(prog.uAmbientSkyLoc, biomeLit[9], biomeLit[10], biomeLit[11])
        GLES30.glUniform3f(prog.uAmbientGroundLoc, 0.14f, 0.19f, 0.22f)
        GLES30.glUniform3f(prog.uFogColorLoc, biomeLit[12], biomeLit[13], biomeLit[14])
        GLES30.glUniform1f(prog.uFogDensityLoc, fogDens)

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

    private fun populateSceneInstances(battle: BattleState, timeSec: Float, followHero: Boolean) {
        allBatches.forEach { it.clear() }
        skinnedCmdCount = 0
        skinnedBank?.beginFrame(maxUploads = 4)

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

        // Monumental Stone Fortress, Corner Towers, Banners, Siege Engines & Staging Camp Props
        if (battle.battleType == BattleType.SIEGE_ASSAULT || battle.battleType == BattleType.SIEGE_DEFENSE) {
            val wallZ = h * 0.36f
            val gateX = battle.siegeGate?.x ?: (w * 0.5f)
            val wallStart = 60f
            val wallEnd = w - 60f
            var wx = wallStart
            var sectionIdx = 0
            while (wx <= wallEnd) {
                if (abs(wx - gateX) > 48f) {
                    val gy = WorldMath.battleTerrainHeight(battle.battleType, wx, wallZ, w, h, battle.biome, battle.terrainSeed)
                    if (WorldMath.isSphereInFrustum(frustumPlanes, wx, gy + 24f, wallZ, 64f)) {
                        if (sectionIdx % 4 == 0) {
                            siegeCornerTowerBatch.add(wx, gy - 1f, wallZ)
                            bannerBatch.add(wx, gy + 45f, wallZ, yawRad = sin(timeSec * 2.2f + wx) * 0.16f, sx = 5.5f, sy = 5.5f, sz = 5.5f, tintR = 0.62f, tintG = 0.12f, tintB = 0.10f, tintBlend = 0.95f)
                        } else {
                            siegeWallBatch.add(wx, gy - 1f, wallZ)
                        }
                    }
                }
                wx += 52f
                sectionIdx++
            }
            battle.siegeGate?.let { gate ->
                val gy = WorldMath.battleTerrainHeight(battle.battleType, gate.x, gate.y, w, h, battle.biome, battle.terrainSeed)
                if (gate.isBreached) {
                    siegeGateBrokenBatch.add(gate.x, gy - 1f, gate.y)
                } else {
                    siegeGateClosedBatch.add(gate.x, gy - 1f, gate.y)
                }
                longBannerBatch.add(gate.x - 10.5f, gy + 35f, gate.y + 15.2f, tintR = 0.62f, tintG = 0.12f, tintB = 0.10f, tintBlend = 0.95f)
                longBannerBatch.add(gate.x + 10.5f, gy + 35f, gate.y + 15.2f, tintR = 0.62f, tintG = 0.12f, tintB = 0.10f, tintBlend = 0.95f)
                bannerBatch.add(gate.x - 32f, gy + 58f, gate.y - 28f, yawRad = sin(timeSec * 2.4f) * 0.14f, sx = 6.5f, sy = 6.5f, sz = 6.5f, tintR = 0.62f, tintG = 0.12f, tintB = 0.10f, tintBlend = 0.95f)
                bannerBatch.add(gate.x + 24f, gy + 45f, gate.y + 4f, yawRad = sin(timeSec * 2.1f + 1.2f) * 0.14f, sx = 5.5f, sy = 5.5f, sz = 5.5f, tintR = 0.62f, tintG = 0.12f, tintB = 0.10f, tintBlend = 0.95f)

                // Boiling oil ember cascade flash above the gatehouse
                if (gate.oilFlashTimer > 0f) {
                    addSmokeColumn(gate.x, gy + 12f, gate.y + 18f, timeSec * 1.9f, scale = 28f, fiery = true)
                    addSmokeColumn(gate.x - 14f, gy + 8f, gate.y + 24f, timeSec * 2.1f + 0.8f, scale = 22f, fiery = true)
                    addSmokeColumn(gate.x + 14f, gy + 8f, gate.y + 24f, timeSec * 2.1f + 1.7f, scale = 22f, fiery = true)
                }

                // Inner Keep Citadel Tower & Capture Banner (transitions defender -> contested -> attacker)
                val keepX = gate.x
                val keepZ = 165f
                val keepY = WorldMath.battleTerrainHeight(battle.battleType, keepX, keepZ, w, h, battle.biome, battle.terrainSeed)
                if (WorldMath.isSphereInFrustum(frustumPlanes, keepX, keepY + 34f, keepZ, 95f)) {
                    siegeCornerTowerBatch.add(keepX, keepY - 1f, keepZ, sx = 1.65f, sy = 1.55f, sz = 1.65f)
                    val kProg = ((gate.keepCaptureProgress + 1f) * 0.5f).coerceIn(0f, 1f)
                    val defR = 0.72f; val defG = 0.16f; val defB = 0.14f
                    val atkR = 0.22f; val atkG = 0.56f; val atkB = 0.90f
                    val flagR = defR * (1f - kProg) + atkR * kProg
                    val flagG = defG * (1f - kProg) + atkG * kProg
                    val flagB = defB * (1f - kProg) + atkB * kProg
                    bannerBatch.add(
                        keepX, keepY + 70f, keepZ,
                        yawRad = sin(timeSec * 2.6f) * 0.20f,
                        sx = 9.0f, sy = 9.0f, sz = 9.0f,
                        tintR = flagR, tintG = flagG, tintB = flagB, tintBlend = 0.95f
                    )
                }

                // Animated Battering Ram rolling toward the main gate
                if (gate.ramAlive) {
                    val ramX = gate.x
                    val ramZ = gate.y + 340f - gate.batteringRamProgress * 288f
                    val ramY = WorldMath.battleTerrainHeight(battle.battleType, ramX, ramZ, w, h, battle.biome, battle.terrainSeed)
                    val ramJolt = if (gate.ramDocked) sin(timeSec * 6.0f).coerceAtLeast(0f) * -6.5f else 0f
                    batteringRamBatch.add(ramX, ramY - 0.5f, ramZ + ramJolt, yawRad = 0f)
                    if (gate.batteringRamHp < gate.batteringRamMaxHp * 0.75f || gate.oilFlashTimer > 0f) {
                        addSmokeColumn(ramX + 4f, ramY + 9f, ramZ + 6f, timeSec, scale = 15f, fiery = true)
                    }
                }

                // Animated West & East Flank Siege Towers rolling along breach lanes (480f, 1920f)
                if (gate.leftTowerHp > 0f) {
                    val leftTowerX = 480f
                    val lTowerZ = gate.y + 360f - gate.leftTowerProgress * 318f
                    val leftTy = WorldMath.battleTerrainHeight(battle.battleType, leftTowerX, lTowerZ, w, h, battle.biome, battle.terrainSeed)
                    if (WorldMath.isSphereInFrustum(frustumPlanes, leftTowerX, leftTy + 20f, lTowerZ, 60f)) {
                        siegeTowerBatch.add(leftTowerX, leftTy - 0.5f, lTowerZ)
                        if (gate.leftTowerHp < gate.leftTowerMaxHp * 0.65f) {
                            addSmokeColumn(leftTowerX, leftTy + 14f, lTowerZ, timeSec + 0.5f, scale = 14f, fiery = true)
                        }
                    }
                }
                if (gate.rightTowerHp > 0f) {
                    val rightTowerX = 1920f
                    val rTowerZ = gate.y + 360f - gate.rightTowerProgress * 318f
                    val rightTy = WorldMath.battleTerrainHeight(battle.battleType, rightTowerX, rTowerZ, w, h, battle.biome, battle.terrainSeed)
                    if (WorldMath.isSphereInFrustum(frustumPlanes, rightTowerX, rightTy + 20f, rTowerZ, 60f)) {
                        siegeTowerBatch.add(rightTowerX, rightTy - 0.5f, rTowerZ)
                        if (gate.rightTowerHp < gate.rightTowerMaxHp * 0.65f) {
                            addSmokeColumn(rightTowerX, rightTy + 14f, rTowerZ, timeSec + 1.2f, scale = 14f, fiery = true)
                        }
                    }
                }

                // Attacker siege camp supply depot on flank
                val campX = gate.x - 115f
                val campZ = gate.y + 245f
                val campY = WorldMath.battleTerrainHeight(battle.battleType, campX, campZ, w, h, battle.biome, battle.terrainSeed)
                if (WorldMath.isSphereInFrustum(frustumPlanes, campX, campY + 6f, campZ, 40f)) {
                    propCartBatch.add(campX, campY, campZ, yawRad = 0.45f, sx = 4.2f, sy = 4.2f, sz = 4.2f)
                    propCampfireBatch.add(campX + 14f, campY, campZ + 8f, sx = 4.2f, sy = 4.2f, sz = 4.2f)
                    propCrateBatch.add(campX - 10f, campY, campZ + 6f, yawRad = 0.2f, sx = 3.8f, sy = 3.8f, sz = 3.8f)
                    propBarrelBatch.add(campX - 6f, campY, campZ + 11f, sx = 3.8f, sy = 3.8f, sz = 3.8f)
                    propBarrelBatch.add(campX - 2f, campY, campZ + 12f, sx = 3.8f, sy = 3.8f, sz = 3.8f)
                    propFenceBatch.add(campX - 18f, campY, campZ - 12f, yawRad = 0.35f, sx = 4.2f, sy = 4.2f, sz = 4.2f)
                }

                // Weathered timber palisade stakes & defensive barricades flanking the siege approach
                for (i in 0 until 6) {
                    val side = if (i % 2 == 0) -1f else 1f
                    val row = i / 2
                    val px = gate.x + side * (86f + row * 112f)
                    val pz = gate.y + 115f + row * 48f
                    val py = WorldMath.battleTerrainHeight(battle.battleType, px, pz, w, h, battle.biome, battle.terrainSeed)
                    if (WorldMath.isSphereInFrustum(frustumPlanes, px, py + 5f, pz, 28f)) {
                        propPalisadeBatch.add(px, py - 0.3f, pz, yawRad = side * -0.18f, pitchRad = 0.12f, sx = 4.8f, sy = 4.4f, sz = 4.6f)
                    }
                }
                addSmokeColumn(campX + 14f, campY + 3f, campZ + 8f, timeSec + 0.3f, scale = 11f, fiery = true)
                addSmokeColumn(gate.x - 140f, gy + 36f, wallZ, timeSec + 1.7f, scale = 22f, fiery = false)
                addSmokeColumn(gate.x + 155f, gy + 34f, wallZ, timeSec + 3.4f, scale = 20f, fiery = false)
            }
        } else if (battle.battleType == BattleType.TOURNAMENT) {
            // Arena rim barrels, crates & spectator barricades
            val cx = w * 0.5f
            val cz = h * 0.5f
            for (i in 0 until 8) {
                val ang = i * (PI.toFloat() * 2f / 8f) + 0.2f
                val px = cx + cos(ang) * 335f
                val pz = cz + sin(ang) * 265f
                val py = WorldMath.battleTerrainHeight(battle.battleType, px, pz, w, h, battle.biome, battle.terrainSeed)
                if (!WorldMath.isSphereInFrustum(frustumPlanes, px, py + 4f, pz, 22f)) continue
                propFenceBatch.add(px, py, pz, yawRad = -ang + PI.toFloat() * 0.5f, sx = 5.2f, sy = 4.5f, sz = 5.2f)
                if (i % 2 == 0) {
                    propBarrelBatch.add(px + cos(ang + 0.1f) * 8f, py, pz + sin(ang + 0.1f) * 8f, sx = 4.2f, sy = 4.2f, sz = 4.2f)
                } else {
                    propCrateBatch.add(px + cos(ang + 0.1f) * 8f, py, pz + sin(ang + 0.1f) * 8f, yawRad = ang, sx = 4.0f, sy = 4.0f, sz = 4.0f)
                }
            }
        } else {
            // Skirmish supply wagon, campfire & tactical flank stakes grounding the field
            val midY = WorldMath.battleTerrainHeight(battle.battleType, w * 0.35f, h * 0.38f, w, h, battle.biome, battle.terrainSeed)
            addSmokeColumn(w * 0.35f, midY + 4f, h * 0.38f, timeSec + 0.9f, scale = 18f, fiery = true)
            val supX = w * 0.22f
            val supZ = h * 0.72f
            val supY = WorldMath.battleTerrainHeight(battle.battleType, supX, supZ, w, h, battle.biome, battle.terrainSeed)
            if (WorldMath.isSphereInFrustum(frustumPlanes, supX, supY + 4f, supZ, 30f)) {
                propCartBatch.add(supX, supY, supZ, yawRad = -0.35f, sx = 4.4f, sy = 4.4f, sz = 4.4f)
                propHayBatch.add(supX + 12f, supY, supZ + 4f, yawRad = 0.5f, sx = 4.0f, sy = 4.0f, sz = 4.0f)
                propCrateBatch.add(supX - 9f, supY, supZ + 6f, yawRad = 0.2f, sx = 4.0f, sy = 4.0f, sz = 4.0f)
                propBarrelBatch.add(supX - 5f, supY, supZ + 9f, sx = 4.0f, sy = 4.0f, sz = 4.0f)
                propFenceBatch.add(supX - 18f, supY, supZ - 6f, yawRad = 0.42f, sx = 4.4f, sy = 4.2f, sz = 4.4f)
            }
            for (i in 0 until 6) {
                val px = w * (0.28f + (i % 3) * 0.22f)
                val pz = if (i < 3) h * 0.28f else h * 0.74f
                val py = WorldMath.battleTerrainHeight(battle.battleType, px, pz, w, h, battle.biome, battle.terrainSeed)
                if (WorldMath.isSphereInFrustum(frustumPlanes, px, py + 5f, pz, 28f)) {
                    val yaw = ((i * 1.1f) - 0.55f) * 0.35f
                    propPalisadeBatch.add(px, py - 0.3f, pz, yawRad = yaw, pitchRad = if (i < 3) 0.14f else -0.14f, sx = 4.6f, sy = 4.2f, sz = 4.4f)
                }
            }
        }

        // Dense Meadow Grass Blades
        val isSiegeMap = battle.battleType == BattleType.SIEGE_ASSAULT || battle.battleType == BattleType.SIEGE_DEFENSE
        val wallZ = h * 0.36f
        val grassRangeSq = if (followHero) 260f * 260f else 480f * 480f
        var gIdx = 0
        while (gIdx < grassScatterCount) {
            val base = gIdx * 4
            val gx = grassScatterData[base]
            val gy = grassScatterData[base + 1]
            val gz = grassScatterData[base + 2]
            val gYaw = grassScatterData[base + 3]
            gIdx++
            val dx = gx - camPos[0]
            val dz = gz - camPos[2]
            if (dx * dx + dz * dz > grassRangeSq) continue
            if (WorldMath.isSphereInFrustum(frustumPlanes, gx, gy + 3f, gz, 8f)) {
                val sc = 1.95f + ((gx.toInt() xor gz.toInt()) and 3) * 0.32f
                grassBatch.add(
                    gx, gy - 0.08f, gz,
                    yawRad = gYaw,
                    sx = sc, sy = sc * 0.88f, sz = sc,
                    windPhase = gx * 0.08f + gz * 0.06f,
                    alphaFlag = 1f
                )
            }
        }
        val hero = battle.heroUnit
        if (followHero && hero != null && battle.battleType != BattleType.TOURNAMENT && battle.biome != BattleBiome.DESERT) {
            val step = 10.5f
            val baseCx = floor(hero.x / step).toInt()
            val baseCz = floor(hero.y / step).toInt()
            for (dzCell in -6..6) {
                for (dxCell in -6..6) {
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
                    val sc = 1.80f + ((hSeed ushr 16) and 3) * 0.30f
                    grassBatch.add(
                        gx, gy - 0.08f, gz,
                        yawRad = ((hSeed ushr 20) and 0xFF) * 0.025f,
                        sx = sc, sy = sc * 1.18f, sz = sc,
                        windPhase = gx * 0.08f + gz * 0.06f,
                        alphaFlag = 1f
                    )
                }
            }
        }

        // Airborne Arrows with crisp velocity-aligned luminous air-streak trails
        for (p in battle.projectiles) {
            val gy = WorldMath.battleTerrainHeight(battle.battleType, p.x, p.y, w, h, battle.biome, battle.terrainSeed)
            val ay = gy + 9.5f + p.zHeight * 0.5f
            if (!WorldMath.isSphereInFrustum(frustumPlanes, p.x, ay, p.y, 16f)) continue
            val yaw = -atan2(p.vy, p.vx)
            val horizSpeed = hypot(p.vx, p.vy).coerceAtLeast(1f)
            val pitch = atan2(p.vz, horizSpeed).coerceIn(-0.95f, 0.95f)
            val aScale = if (p.isJavelin) 5.8f else 4.4f
            arrowBatch.add(p.x, ay, p.y, yawRad = yaw, pitchRad = 0f, rollRad = pitch, sx = aScale, sy = aScale, sz = aScale)
            // Tapered glowing streak trailing behind arrow tail
            val trailLen = if (p.isJavelin) 26f else 22f
            smokeBatch.add(
                p.x, ay, p.y,
                yawRad = yaw, pitchRad = 0f, rollRad = pitch,
                sx = trailLen, sy = if (p.isJavelin) 3.8f else 2.8f, sz = 1f,
                tintR = 1.0f, tintG = if (p.isJavelin) 0.86f else 0.96f, tintB = 0.72f, tintBlend = 1f,
                rimGlow = -3.0f,
                alphaFlag = 0.72f
            )
            // Vertical cross-streak so trail stays crisp from top-down tactical cameras too
            smokeBatch.add(
                p.x, ay, p.y,
                yawRad = yaw, pitchRad = 1.57f, rollRad = pitch,
                sx = trailLen * 0.92f, sy = if (p.isJavelin) 3.4f else 2.4f, sz = 1f,
                tintR = 1.0f, tintG = 0.96f, tintB = 0.78f, tintBlend = 1f,
                rimGlow = -3.0f,
                alphaFlag = 0.56f
            )
        }

        // Persistent Stuck Arrows planted in the earth across the battlefield
        val stuck = persistence.stuckArrows
        for (i in stuck.indices) {
            val sa = stuck[i]
            if (!WorldMath.isSphereInFrustum(frustumPlanes, sa.x, sa.y, sa.z, 10f)) continue
            arrowBatch.add(sa.x, sa.y, sa.z, yawRad = sa.yawRad, pitchRad = 0f, rollRad = sa.pitchRad, sx = 4.0f, sy = 4.0f, sz = 4.0f)
        }

        // Crisp diagonal rain streaks matching overcast/wet biomes & sieges
        val hasRain = followHero && battle.battleType != BattleType.TOURNAMENT && (
            battle.biome == BattleBiome.FOREST ||
                battle.biome == BattleBiome.HIGHLANDS ||
                battle.biome == BattleBiome.COASTAL_RIVER ||
                isSiegeMap
            )
        if (hasRain) {
            val rainCount = 128
            val camDirYaw = atan2(camPos[0] - (battle.heroUnit?.x ?: (w * 0.5f)), camPos[2] - (battle.heroUnit?.y ?: (h * 0.5f)))
            for (rIdx in 0 until rainCount) {
                val seed = rIdx * 1.618034f
                val fallCycle = (timeSec * 3.1f + seed * 3.7f) % 1.0f
                val rx = camPos[0] + sin(seed * 19.3f) * 98f - fallCycle * 32f
                val rz = camPos[2] + cos(seed * 31.7f) * 98f - fallCycle * 12f
                val ry = camPos[1] + 58f - fallCycle * 122f
                smokeBatch.add(
                    rx, ry, rz,
                    yawRad = camDirYaw,
                    pitchRad = 0.09f,
                    rollRad = 0.26f,
                    sx = 1.65f, sy = 3.2f, sz = 1.65f,
                    rimGlow = -2.0f,
                    alphaFlag = (0.20f + (rIdx % 3) * 0.07f) * (1f - abs(fallCycle - 0.5f) * 1.35f).coerceAtLeast(0f)
                )
            }
        }

        // Clash Sparks & Combat Impact Particles
        for (pt in battle.particles) {
            val gy = WorldMath.battleTerrainHeight(battle.battleType, pt.x, pt.y, w, h, battle.biome, battle.terrainSeed)
            val ageFrac = (1f - (pt.life / pt.maxLife.coerceAtLeast(0.05f))).coerceIn(0f, 1f)
            val py = gy + 5.8f + (1f - ageFrac) * 2.2f + sin(ageFrac * PI.toFloat()) * 3.0f
            if (!WorldMath.isSphereInFrustum(frustumPlanes, pt.x, py, pt.y, 10f)) continue
            val pr = WorldMath.argbR(pt.colorHex)
            val pg = WorldMath.argbG(pt.colorHex)
            val pb = WorldMath.argbB(pt.colorHex)
            val isSpark = (pr + pg) > 1.32f
            val pScale = if (isSpark) pt.radius * 0.78f else pt.radius * (1.05f + ageFrac * 0.75f)
            val yaw = atan2(pt.vy, pt.vx) + ageFrac * 1.4f
            smokeBatch.add(
                pt.x, py, pt.y,
                yawRad = yaw,
                sx = pScale, sy = pScale, sz = pScale,
                tintR = pr, tintG = pg, tintB = pb, tintBlend = 1f,
                rimGlow = if (isSpark) 1.6f * (1f - ageFrac) else 0f,
                windPhase = pt.x * 0.1f,
                alphaFlag = ageFrac
            )
        }

        // Rigged Soldiers, Cavalry, Heroes & Persistent Fallen Corpses
        for (u in battle.units) {
            if (!u.alive && !persistence.shouldRenderCorpse(u.id)) continue
            val gy = WorldMath.battleTerrainHeight(battle.battleType, u.x, u.y, w, h, battle.biome, battle.terrainSeed)
            if (!WorldMath.isSphereInFrustum(frustumPlanes, u.x, gy + 12f, u.y, 26f)) continue
            addUnitInstances(u, gy, timeSec)
        }

        sortSkinnedCommandsByVao()
    }

    private fun addSmokeColumn(x: Float, baseY: Float, z: Float, timeSec: Float, scale: Float, fiery: Boolean) {
        for (p in 0 until 5) {
            val cycle = ((timeSec * 0.24f + p * 0.2f) % 1.0f)
            val py = baseY + cycle * scale * 2.2f
            val px = x + sin(timeSec * 0.7f + p) * scale * 0.25f + cycle * scale * 0.6f
            val pz = z + cos(timeSec * 0.5f + p) * scale * 0.18f
            val s = scale * (0.55f + cycle * 1.15f)
            val isCoreFlame = fiery && p == 0
            val isOuterFlame = fiery && p == 1
            smokeBatch.add(
                px, py, pz,
                yawRad = timeSec * 0.15f + p * 1.1f,
                sx = s, sy = s, sz = s,
                tintR = when {
                    isCoreFlame -> 1.0f
                    isOuterFlame -> 0.98f
                    else -> 0.36f
                },
                tintG = when {
                    isCoreFlame -> 0.72f
                    isOuterFlame -> 0.36f
                    else -> 0.38f
                },
                tintB = when {
                    isCoreFlame -> 0.22f
                    isOuterFlame -> 0.10f
                    else -> 0.44f
                },
                tintBlend = 1f,
                rimGlow = when {
                    isCoreFlame -> 1.55f
                    isOuterFlame -> 0.85f
                    else -> 0f
                },
                windPhase = p * 1.3f,
                alphaFlag = cycle
            )
        }
    }

    private fun addUnitInstances(u: BattleUnit, gy: Float, timeSec: Float) {
        val skBank = skinnedBank ?: return

        val rawTr = WorldMath.argbR(u.colorHex)
        val rawTg = WorldMath.argbG(u.colorHex)
        val rawTb = WorldMath.argbB(u.colorHex)
        val tr = rawTr * 0.72f + 0.16f
        val tg = rawTg * 0.72f + 0.16f
        val tb = rawTb * 0.72f + 0.16f

        val palOff = (abs(u.id.hashCode()) % 6) * 3
        val er = earthClothPalette[palOff]
        val eg = earthClothPalette[palOff + 1]
        val eb = earthClothPalette[palOff + 2]
        val clothBlend = when {
            u.isHero || u.isCommanderLord -> 0.55f
            u.tier >= 3 -> 0.36f
            else -> 0.24f
        }
        val cr = er * (1f - clothBlend) + tr * clothBlend
        val cg = eg * (1f - clothBlend) + tg * clothBlend
        val cb = eb * (1f - clothBlend) + tb * clothBlend

        val scale = when {
            u.isHero -> 5.85f
            u.isCommanderLord -> 5.75f
            else -> 5.45f
        }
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
        val rimGlow = if (u.isHero) 0.14f else 0f

        var gallopRoll = 0f
        val mountedActive = u.isMounted && u.alive

        // Grounded Contact Shadow Disc (distance-culled when far from camera to save fillrate)
        val cdx = u.x - camPos[0]
        val cdz = u.y - camPos[2]
        if (cdx * cdx + cdz * cdz < 460f * 460f) {
            val shRx = when {
                !u.alive -> scale * 1.18f
                mountedActive -> scale * 1.40f
                else -> scale * 0.80f
            }
            val shRz = when {
                !u.alive -> scale * 0.90f
                mountedActive -> scale * 0.88f
                else -> scale * 0.80f
            }
            smokeBatch.add(
                u.x, gy + 0.22f, u.y,
                yawRad = modelYaw,
                sx = shRx, sy = 1f, sz = shRz,
                rimGlow = -1.0f,
                alphaFlag = when {
                    !u.alive -> 0.50f
                    mountedActive -> 0.58f
                    else -> 0.50f
                }
            )
        }

        // 1) Rigged Warhorse / Steed (GLB local forward is +X -> yaw = modelYaw)
        if (mountedActive) {
            val horsePath = IroncrownAssetCatalog.resolveHorseGlbPath(u.culture, u.id.hashCode(), u.tier)
            val horseSpec = TroopModelBlueprint.resolveHorseForUnit(u)
            val horseGpu = skBank.getOrLoadHorseForUnit(
                spec = horseSpec,
                baseAssetPath = horsePath,
                allowSyncParse = false,
                fallbackAssetPath = "ironcrown/horses/warhorse_bay.glb"
            )
            if (horseGpu != null) {
                val horseY = gy + verticalBob * 0.5f * scale - 0.105f * scale
                gallopRoll = sin(phase) * 0.048f * moveWeight
                val horseBank = -relStrafe * 0.07f * moveWeight
                val horseClip = IroncrownAssetCatalog.selectHorseClip(alive = true, moveSpeedRatio = moveWeight)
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
                    timeSec = timeSec + unitSeed,
                    loop = true,
                    scratchLocal = scratchJointLocal,
                    scratchWorld = scratchJointWorld,
                    outSkinMats = hCmd.jointMats,
                    playbackRate = if (isMoving) (0.70f + moveWeight * 0.58f).coerceIn(0.60f, 1.38f) else 1f
                )
                hCmd.tintR = tr; hCmd.tintG = tg; hCmd.tintB = tb; hCmd.tintA = 0.22f
                hCmd.hitFlash = hitFlash; hCmd.rimGlow = 0f
                hCmd.mudGrime = mudGrime; hCmd.bloodStain = bloodStain * 0.55f
                hCmd.castShadow = true
            }

            if (moveWeight > 0.55f) {
                val dxCam = u.x - camPos[0]
                val dzCam = u.y - camPos[2]
                if (dxCam * dxCam + dzCam * dzCam < 220f * 220f) {
                    WorldMath.localToWorldOut(u.x, gy, u.y, modelYaw, 0f, 0f, scale, -0.82f, 0.24f, 0f, tmpA)
                    val puffCycle = (timeSec * 3.4f + unitSeed) % 1.0f
                    smokeBatch.add(
                        tmpA[0], tmpA[1] + puffCycle * 2.2f, tmpA[2],
                        yawRad = modelYaw + puffCycle * 1.6f,
                        sx = 2.8f + puffCycle * 2.4f, sy = 2.4f + puffCycle * 1.8f, sz = 2.8f + puffCycle * 2.4f,
                        tintR = 0.56f, tintG = 0.50f, tintB = 0.40f, tintBlend = 1f,
                        windPhase = unitSeed,
                        alphaFlag = 0.55f + puffCycle * 0.45f
                    )
                }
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
        val maxSwingDur = when {
            u.isRanged && u.isCrossbow -> 0.52f
            u.isRanged -> 0.56f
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
            isCrossbow = u.isCrossbow,
            isBlocking = u.isBlocking,
            hitFlashTimer = u.hitFlashTimer,
            swingAnimTimer = u.swingAnimTimer,
            weaponKind = u.weaponKind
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
            clipName == "mount" -> (0.75f + moveWeight * 0.65f)
            else -> 1f
        }

        val recoilAmt = if (u.alive && u.hitRecoilTimer > 0f) (u.hitRecoilTimer / 0.30f).coerceIn(0f, 1f) else 0f
        val recoilPitch = -sin(recoilAmt * PI.toFloat()) * 0.26f
        val recoilRoll = sin(unitSeed * 13f) * recoilAmt * 0.16f

        val uCmd = acquireSkinnedCmd()
        uCmd.mesh = charGpu
        if (mountedActive) {
            WorldMath.localToWorldOut(
                u.x, gy + verticalBob * 0.5f * scale, u.y,
                modelYaw, -relStrafe * 0.07f * moveWeight, gallopRoll,
                scale, -0.06f, 0.42f, 0f, tmpA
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
            val riderYaw = humanoidYaw + (if (u.isBlocking && !u.isRanged) -0.14f else 0f)
            WorldMath.setModelMatrix(
                uCmd.modelMat, 0,
                u.x, gy + verticalBob * scale, u.y,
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
            outLeftHandMat = tmpHandLMat
        )
        uCmd.tintR = cr; uCmd.tintG = cg; uCmd.tintB = cb; uCmd.tintA = 0.42f
        uCmd.hitFlash = hitFlash; uCmd.rimGlow = rimGlow
        uCmd.mudGrime = mudGrime; uCmd.bloodStain = bloodStain
        uCmd.castShadow = u.alive

        if (!u.alive) return

        // 3) Dedicated Equipment Attachments (hand-locked via outRightHandMat / outLeftHandMat skin matrices)
        // Right hand weapon: attach long polearms/greatswords/axes unconditionally when needed, or 1H/bow if not baked
        if (!u.isRanged) {
            val attachWeaponBatch = when (u.weaponKind) {
                WeaponKind.POLEARM -> if (mountedActive) lanceBatch else spearBatch
                WeaponKind.TWO_HANDED -> if (u.formation == TroopFormation.INFANTRY &&
                    (u.culture == CultureId.STYRGJA || u.culture == CultureId.BATTANIA)
                ) axeBatch else greatswordBatch
                else -> if (!charGpu.model.hasBakedWeapon) {
                    if (u.culture == CultureId.ASARAI || u.culture == CultureId.KHUZAAR) scimitarBatch else swordBatch
                } else null
            }
            if (attachWeaponBatch != null) {
                val weapPitchX = when (u.weaponKind) {
                    WeaponKind.POLEARM -> if (mountedActive && (moveWeight > 0.45f || swingT >= 0f)) 1.48f else 0.72f
                    WeaponKind.TWO_HANDED -> 0.52f
                    else -> 0.65f
                }
                WorldMath.setModelMatrix(
                    tmpMatA, 0,
                    tx = 0.73f, ty = 1.03f, tz = 0.04f,
                    yawRad = 0f, pitchRad = weapPitchX, rollRad = 0f
                )
                Matrix.multiplyMM(tmpMatB, 0, tmpHandRMat, 0, tmpMatA, 0)
                Matrix.multiplyMM(tmpMatC, 0, uCmd.modelMat, 0, tmpMatB, 0)
                attachWeaponBatch.addMatrix(tmpMatC, hitFlash = hitFlash, rimGlow = rimGlow)
                // Crisp melee slash motion streak mid-strike so combat blows read vividly
                if (swingT in 0.34f..0.68f) {
                    val slashFade = sin(((swingT - 0.34f) / 0.34f) * PI.toFloat())
                    val tipDist = if (u.weaponKind == WeaponKind.POLEARM) 11f else if (u.weaponKind == WeaponKind.TWO_HANDED) 9.5f else 7.2f
                    WorldMath.localToWorldOut(u.x, gy + (if (mountedActive) 0.42f else 0f) * scale, u.y, humanoidYaw, 0f, 0f, scale, 0.25f, 1.25f, 0.85f, tmpA)
                    smokeBatch.add(
                        tmpA[0], tmpA[1], tmpA[2],
                        yawRad = modelYaw + (swingT - 0.5f) * 1.4f,
                        pitchRad = if (u.weaponKind == WeaponKind.TWO_HANDED) 0.85f else 0.12f,
                        rollRad = -0.35f,
                        sx = tipDist * 1.65f, sy = 4.6f, sz = 1f,
                        tintR = 1.0f, tintG = 0.94f, tintB = 0.72f, tintBlend = 1f,
                        rimGlow = -3.0f,
                        alphaFlag = slashFade * 0.72f
                    )
                }
            }
        } else if (!charGpu.model.hasBakedWeapon) {
            WorldMath.setModelMatrix(
                tmpMatA, 0,
                tx = -0.73f, ty = 1.05f, tz = 0.14f,
                yawRad = 0f, pitchRad = 0.15f, rollRad = 0f
            )
            Matrix.multiplyMM(tmpMatB, 0, tmpHandLMat, 0, tmpMatA, 0)
            Matrix.multiplyMM(tmpMatC, 0, uCmd.modelMat, 0, tmpMatB, 0)
            bowBatch.addMatrix(tmpMatC, hitFlash = hitFlash, rimGlow = rimGlow)
            // Render nocked gleaming arrow while archer is drawing & aiming!
            if (swingT in 0.06f..0.74f) {
                WorldMath.localToWorldOut(u.x, gy + (if (mountedActive) 0.42f else 0f) * scale, u.y, humanoidYaw, 0f, 0f, scale, -0.04f, 1.38f, 0.56f, tmpA)
                arrowBatch.add(tmpA[0], tmpA[1], tmpA[2], yawRad = modelYaw, sx = 3.8f, sy = 3.8f, sz = 3.8f)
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
                tintR = tr, tintG = tg, tintB = tb, tintBlend = 0.88f
            )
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
        val cols = 120
        val rows = 84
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
                    val edgeBlend = ((dist - 315f) / 50f).coerceIn(0f, 1f)
                    wGrass = 0.05f * (1f - edgeBlend)
                    wSoil = 0.68f * (1f - edgeBlend)
                    wSnowSand = 0.27f * (1f - edgeBlend)
                    wRock = edgeBlend
                    r = 0.80f * (1f - edgeBlend) + 0.64f * edgeBlend
                    g = 0.68f * (1f - edgeBlend) + 0.63f * edgeBlend
                    b = 0.48f * (1f - edgeBlend) + 0.60f * edgeBlend
                } else if (isSiege) {
                    val castleInside = ((wallZ - z) / 28f).coerceIn(0f, 1f)
                    val approachDist = abs(x - w * 0.5f)
                    val approachSoil = (1f - ((approachDist - 36f) / 72f).coerceIn(0f, 1f)) *
                        (1f - ((z - (wallZ + 440f)) / 90f).coerceIn(0f, 1f)) *
                        (1f - castleInside)
                    wRock = castleInside * 0.82f
                    wSoil = 0.18f + approachSoil * 0.74f + castleInside * 0.14f
                    wGrass = (1f - approachSoil * 0.82f) * (1f - castleInside)
                    r = 0.54f + approachSoil * 0.14f
                    g = 0.70f - approachSoil * 0.08f
                    b = 0.38f + castleInside * 0.20f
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
                            r = 0.90f; g = 0.76f; b = 0.48f
                        }
                        BattleBiome.HIGHLANDS -> {
                            val cragRock = ((y - 9.0f) / 9f).coerceIn(0f, 1f)
                            wRock = 0.24f + cragRock * 0.68f
                            wSoil = 0.22f + roadFactor * 0.45f
                            wGrass = (1f - wRock - wSoil * 0.6f).coerceIn(0f, 1f)
                            r = 0.52f + cragRock * 0.12f; g = 0.58f; b = 0.46f + cragRock * 0.14f
                        }
                        BattleBiome.FOREST -> {
                            val hillRock = ((y - 13f) / 9f).coerceIn(0f, 1f)
                            wGrass = (0.86f - roadFactor * 0.65f - hillRock * 0.45f).coerceAtLeast(0f)
                            wSoil = 0.14f + roadFactor * 0.62f
                            wRock = hillRock * 0.45f
                            r = 0.38f + roadFactor * 0.16f; g = 0.62f - roadFactor * 0.12f; b = 0.30f
                        }
                        BattleBiome.STEPPE -> {
                            wGrass = 0.58f * (1f - roadFactor * 0.6f)
                            wSoil = 0.28f + roadFactor * 0.52f
                            wSnowSand = 0.14f
                            wRock = ((y - 10f) / 9f).coerceIn(0f, 0.35f)
                            r = 0.76f; g = 0.72f; b = 0.42f
                        }
                        BattleBiome.COASTAL_RIVER -> {
                            val p1 = ((battle.terrainSeed and 0xFF) / 255f) * 6.283f
                            val riverCenter = h * 0.50f + sin(x * 0.0038f + p1) * 110f
                            val bankFactor = (1f - ((abs(z - riverCenter) - 85f) / 65f).coerceIn(0f, 1f))
                            wSnowSand = bankFactor * 0.72f
                            wSoil = 0.14f + bankFactor * 0.22f
                            wGrass = (1f - bankFactor * 0.85f).coerceAtLeast(0f)
                            r = 0.50f + bankFactor * 0.34f; g = 0.70f + bankFactor * 0.08f; b = 0.38f + bankFactor * 0.24f
                        }
                        BattleBiome.PLAINS -> {
                            val hillRock = ((y - 11.5f) / 9f).coerceIn(0f, 1f)
                            wSoil = 0.20f + roadFactor * 0.76f
                            wRock = hillRock * 0.62f
                            wGrass = (1f - roadFactor * 0.88f) * (1f - hillRock * 0.58f)
                            r = 0.50f + roadFactor * 0.18f
                            g = 0.72f - roadFactor * 0.10f
                            b = 0.34f + hillRock * 0.24f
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
            for (i in 0 until 1200) {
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
}
