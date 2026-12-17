package com.example.ui.render3d

import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLContext
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.model.BattleObstacle
import com.example.model.BattleState
import com.example.model.BattleType
import com.example.model.BattleUnit
import com.example.model.ObstacleKind
import com.example.model.TroopFormation
import com.example.model.WeaponKind
import java.nio.FloatBuffer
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

    private var texBank: PbrMaterialBank? = null
    private var meshes: MedievalModelLibrary? = null
    private var shadowFbo: ShadowMapFbo? = null

    private var skyVao = 0
    private var skyVbo = 0
    private var terrainVao = 0
    private var terrainVbo = 0
    private var terrainIbo = 0
    private var terrainIndexCount = 0
    private var glContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var glInitialized = false
    private var frameCounter = 0

    private var lastTerrainKey = ""
    private var cachedObstaclesRef: List<BattleObstacle>? = null
    private var cachedObstacleHeights = FloatArray(0)
    private val grassScatterData = FloatArray(1200 * 4)
    private var grassScatterCount = 0
    private val roadCurves = ArrayList<Pair<Float, Float>>()

    // Reusable per-frame instance batches
    private val horseBodyBatch = InstanceBatch(128)
    private val horseCaparisonBatch = InstanceBatch(128)
    private val horsePeytralBatch = InstanceBatch(96)
    private val horseNeckBatch = InstanceBatch(128)
    private val horseChamfronBatch = InstanceBatch(96)
    private val horseTailBatch = InstanceBatch(128)
    private val horseLegUpperBatch = InstanceBatch(256)
    private val horseLegLowerBatch = InstanceBatch(256)
    private val horseHindLegUpperBatch = InstanceBatch(256)
    private val horseHindLegLowerBatch = InstanceBatch(256)

    private val torsoLevyBatch = InstanceBatch(160)
    private val torsoMailBatch = InstanceBatch(160)
    private val torsoPlateBatch = InstanceBatch(128)
    private val headLevyBatch = InstanceBatch(160)
    private val headKettleBatch = InstanceBatch(160)
    private val headKnightBatch = InstanceBatch(128)
    private val headCrownBatch = InstanceBatch(32)

    private val upperArmLevyBatch = InstanceBatch(320)
    private val upperArmPlateBatch = InstanceBatch(256)
    private val forearmLevyBatch = InstanceBatch(320)
    private val forearmPlateBatch = InstanceBatch(256)
    private val thighLevyBatch = InstanceBatch(320)
    private val thighPlateBatch = InstanceBatch(256)
    private val shinLevyBatch = InstanceBatch(320)
    private val shinPlateBatch = InstanceBatch(256)

    private val swordBatch = InstanceBatch(192)
    private val greatswordBatch = InstanceBatch(64)
    private val axeBatch = InstanceBatch(64)
    private val spearBatch = InstanceBatch(128)
    private val lanceBatch = InstanceBatch(96)
    private val bowBatch = InstanceBatch(128)
    private val arrowBatch = InstanceBatch(160)

    private val shieldHeaterBatch = InstanceBatch(160)
    private val shieldRoundBatch = InstanceBatch(128)
    private val shieldPaviseBatch = InstanceBatch(64)
    private val quiverBatch = InstanceBatch(192)

    private val treeOakBatch = InstanceBatch(128)
    private val treePineBatch = InstanceBatch(128)
    private val grassBatch = InstanceBatch(1200)
    private val rockBatch = InstanceBatch(96)
    private val siegeWallBatch = InstanceBatch(48)
    private val siegeCornerTowerBatch = InstanceBatch(16)
    private val siegeGateClosedBatch = InstanceBatch(4)
    private val siegeGateBrokenBatch = InstanceBatch(4)
    private val siegeTowerBatch = InstanceBatch(8)
    private val batteringRamBatch = InstanceBatch(4)
    private val longBannerBatch = InstanceBatch(16)
    private val bannerBatch = InstanceBatch(24)
    private val smokeBatch = InstanceBatch(96)

    private val viewMat = FloatArray(16)
    private val projMat = FloatArray(16)
    private val vpMat = FloatArray(16)
    private val invVpMat = FloatArray(16)
    private val lightViewMat = FloatArray(16)
    private val lightProjMat = FloatArray(16)
    private val lightVpMat = FloatArray(16)
    private val camPos = FloatArray(3)
    private val sunDir = floatArrayOf(0.56f, 0.68f, 0.44f)
    private val frustumPlanes = Array(6) { FloatArray(4) }

    private var viewW = 1920
    private var viewH = 1080
    private val startNs = System.nanoTime()
    private val frameBudgetNs = 15_400_000L
    private var shadowRenderedOnce = false
    private var lastShadowFocusX = -9999f
    private var lastShadowFocusZ = -9999f
    private var lastShadowRadius = -1f
    private val tmpA = FloatArray(3)
    private val tmpB = FloatArray(3)
    private val tmpC = FloatArray(3)

    private val earthClothPalette = floatArrayOf(
        0.42f, 0.36f, 0.28f,
        0.37f, 0.50f, 0.47f,
        0.48f, 0.34f, 0.26f,
        0.27f, 0.29f, 0.33f,
        0.52f, 0.45f, 0.33f,
        0.39f, 0.27f, 0.24f
    )

    private val allBatches by lazy {
        listOf(
            horseBodyBatch, horseCaparisonBatch, horsePeytralBatch, horseNeckBatch, horseChamfronBatch,
            horseTailBatch, horseLegUpperBatch, horseLegLowerBatch, horseHindLegUpperBatch, horseHindLegLowerBatch,
            torsoLevyBatch, torsoMailBatch, torsoPlateBatch,
            headLevyBatch, headKettleBatch, headKnightBatch, headCrownBatch,
            upperArmLevyBatch, upperArmPlateBatch, forearmLevyBatch, forearmPlateBatch,
            thighLevyBatch, thighPlateBatch, shinLevyBatch, shinPlateBatch,
            swordBatch, greatswordBatch, axeBatch, spearBatch, lanceBatch, bowBatch, arrowBatch,
            shieldHeaterBatch, shieldRoundBatch, shieldPaviseBatch, quiverBatch,
            treeOakBatch, treePineBatch, grassBatch, rockBatch,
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

        GLES30.glClearColor(0.46f, 0.54f, 0.66f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
    }

    private fun ensureGlResourcesInitialized() {
        if (glInitialized) return
        skyProg = MedievalShaders.SkyProgram()
        terrainProg = MedievalShaders.TerrainProgram()
        instProg = MedievalShaders.InstancedProgram()
        shadowInstProg = MedievalShaders.ShadowInstancedProgram()
        texBank = PbrMaterialBank(appContext)
        meshes = MedievalModelLibrary()
        shadowFbo = ShadowMapFbo(1024)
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

        // Normalize sun direction
        val sl = sqrt(sunDir[0] * sunDir[0] + sunDir[1] * sunDir[1] + sunDir[2] * sunDir[2])
        sunDir[0] /= sl; sunDir[1] /= sl; sunDir[2] /= sl
        glInitialized = true
    }

    private fun resetGlReferences() {
        allBatches.forEach { it.resetGl() }
        terrainVao = 0; terrainVbo = 0; terrainIbo = 0; terrainIndexCount = 0; lastTerrainKey = ""
        cachedObstaclesRef = null
        shadowRenderedOnce = false
        skyVao = 0; skyVbo = 0
        skyProg = null
        terrainProg = null
        instProg = null
        shadowInstProg = null
        texBank = null
        meshes = null
        shadowFbo = null
        glInitialized = false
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
            skyProg?.let { MedievalShaders.deleteProgram(it.programId) }
            terrainProg?.let { MedievalShaders.deleteProgram(it.programId) }
            instProg?.let { MedievalShaders.deleteProgram(it.programId) }
            shadowInstProg?.let { MedievalShaders.deleteProgram(it.programId) }
            texBank?.release()
            meshes?.release()
            shadowFbo?.release()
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
        if (frameCounter == 0) {
            frameCounter = 1
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            return
        }
        frameCounter++
        try {
            if (!glInitialized) {
                ensureGlResourcesInitialized()
            }
            val snap = snapshot
            if (snap == null) {
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
                return
            }
            val battle = snap.battle
            val timeSec = (frameStartNs - startNs) / 1_000_000_000f

            val tKey = "${battle.battleType.name}_${battle.arenaWidth.toInt()}_${battle.arenaHeight.toInt()}"
            if (tKey != lastTerrainKey) {
                rebuildTerrainAndScatter(battle)
                lastTerrainKey = tKey
            }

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
            val focusY = WorldMath.battleTerrainHeight(battle.battleType, focusX, focusZ, battle.arenaWidth, battle.arenaHeight)
            val shadowRadius = if (snap.followHero) 170f else 420f

            populateSceneInstances(battle, timeSec, snap.followHero)

            val sfbo = shadowFbo
            val bank = texBank
            val lib = meshes
            val sp = shadowInstProg
            val sk = skyProg
            val tp = terrainProg
            val ip = instProg
            if (bank == null || lib == null || bank.textureArrayId == 0) return

            val focusMoved = abs(focusX - lastShadowFocusX) > 2.5f ||
                abs(focusZ - lastShadowFocusZ) > 2.5f ||
                abs(shadowRadius - lastShadowRadius) > 5f
            val sceneStatic = battle.isPaused || battle.isDeploymentPhase
            val runShadow = !shadowRenderedOnce || focusMoved || !sceneStatic

            // 1) Shadow Pass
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
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, bank.textureArrayId)
                GLES30.glUniform1i(sp.uTexArrayLoc, 0)

                drawOpaqueBatches(lib, includeColor = false)
                GLES30.glDisable(GLES30.GL_CULL_FACE)
                treeOakBatch.drawInstanced(lib.treeOak, false)
                treePineBatch.drawInstanced(lib.treePine, false)
                GLES30.glEnable(GLES30.GL_CULL_FACE)

                GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            }

            // 2) Main Forward Pass
            GLES30.glViewport(0, 0, viewW, viewH)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

            if (sk != null && sk.programId != 0 && skyVao != 0 && Matrix.invertM(invVpMat, 0, vpMat, 0)) {
                GLES30.glDepthMask(false)
                GLES30.glDisable(GLES30.GL_CULL_FACE)
                GLES30.glUseProgram(sk.programId)
                GLES30.glUniformMatrix4fv(sk.uInvVpLoc, 1, false, invVpMat, 0)
                GLES30.glUniform3fv(sk.uSunDirLoc, 1, sunDir, 0)
                GLES30.glUniform3f(sk.uZenithColorLoc, 0.30f, 0.48f, 0.72f)
                GLES30.glUniform3f(sk.uHorizonColorLoc, 0.72f, 0.78f, 0.86f)
                GLES30.glUniform1f(sk.uTimeLoc, timeSec)
                GLES30.glBindVertexArray(skyVao)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
                GLES30.glBindVertexArray(0)
                GLES30.glDepthMask(true)
                GLES30.glEnable(GLES30.GL_CULL_FACE)
            }

            val fogDens = if (snap.followHero) 0.00135f else 0.00044f

            // Terrain
            if (tp != null && tp.programId != 0 && terrainVao != 0 && terrainIndexCount > 0) {
                GLES30.glUseProgram(tp.programId)
                GLES30.glUniformMatrix4fv(tp.uVpLoc, 1, false, vpMat, 0)
                GLES30.glUniformMatrix4fv(tp.uLightVpLoc, 1, false, lightVpMat, 0)
                GLES30.glUniform3fv(tp.uCamPosLoc, 1, camPos, 0)
                GLES30.glUniform3fv(tp.uSunDirLoc, 1, sunDir, 0)
                GLES30.glUniform3f(tp.uSunColorLoc, 2.38f, 2.22f, 1.98f)
                GLES30.glUniform3f(tp.uAmbientSkyLoc, 0.46f, 0.57f, 0.74f)
                GLES30.glUniform3f(tp.uAmbientGroundLoc, 0.26f, 0.24f, 0.19f)
                GLES30.glUniform3f(tp.uFogColorLoc, 0.72f, 0.78f, 0.86f)
                GLES30.glUniform1f(tp.uFogDensityLoc, fogDens)
                GLES30.glUniform1f(tp.uUvScaleLoc, 0.085f)
                GLES30.glUniform1f(tp.uTimeLoc, timeSec)
                GLES30.glUniform1f(tp.uWaterLevelLoc, -99f)

                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, bank.textureArrayId)
                GLES30.glUniform1i(tp.uTexArrayLoc, 0)

                GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sfbo?.depthTexId ?: 0)
                GLES30.glUniform1i(tp.uShadowMapLoc, 1)

                GLES30.glBindVertexArray(terrainVao)
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, terrainIndexCount, GLES30.GL_UNSIGNED_INT, 0)
                GLES30.glBindVertexArray(0)
            }

            // Instanced Units, Weapons, Props & Flora
            if (ip != null && ip.programId != 0) {
                GLES30.glUseProgram(ip.programId)
                GLES30.glUniformMatrix4fv(ip.uVpLoc, 1, false, vpMat, 0)
                GLES30.glUniformMatrix4fv(ip.uLightVpLoc, 1, false, lightVpMat, 0)
                GLES30.glUniform3fv(ip.uCamPosLoc, 1, camPos, 0)
                GLES30.glUniform3fv(ip.uSunDirLoc, 1, sunDir, 0)
                GLES30.glUniform3f(ip.uSunColorLoc, 2.38f, 2.22f, 1.98f)
                GLES30.glUniform3f(ip.uAmbientSkyLoc, 0.46f, 0.57f, 0.74f)
                GLES30.glUniform3f(ip.uAmbientGroundLoc, 0.26f, 0.24f, 0.19f)
                GLES30.glUniform3f(ip.uFogColorLoc, 0.72f, 0.78f, 0.86f)
                GLES30.glUniform1f(ip.uFogDensityLoc, fogDens)
                GLES30.glUniform1f(ip.uTimeLoc, timeSec)

                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, bank.textureArrayId)
                GLES30.glUniform1i(ip.uTexArrayLoc, 0)

                GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sfbo?.depthTexId ?: 0)
                GLES30.glUniform1i(ip.uShadowMapLoc, 1)

                drawOpaqueBatches(lib, includeColor = true)

                GLES30.glDisable(GLES30.GL_CULL_FACE)
                treeOakBatch.drawInstanced(lib.treeOak, true)
                treePineBatch.drawInstanced(lib.treePine, true)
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
        } finally {
            if (frameCounter > 2) {
                val elapsedNs = System.nanoTime() - frameStartNs
                val remainingNs = frameBudgetNs - elapsedNs
                if (remainingNs > 1_200_000L) {
                    try {
                        Thread.sleep(remainingNs / 1_000_000L, (remainingNs % 1_000_000L).toInt())
                    } catch (_: InterruptedException) {
                    }
                }
            }
        }
    }

    private fun drawOpaqueBatches(lib: MedievalModelLibrary, includeColor: Boolean) {
        horseBodyBatch.drawInstanced(lib.horseBody, includeColor)
        horseCaparisonBatch.drawInstanced(lib.horseCaparison, includeColor)
        horsePeytralBatch.drawInstanced(lib.horsePeytral, includeColor)
        horseNeckBatch.drawInstanced(lib.horseNeckHead, includeColor)
        horseChamfronBatch.drawInstanced(lib.horseChamfron, includeColor)
        horseTailBatch.drawInstanced(lib.horseTail, includeColor)
        horseLegUpperBatch.drawInstanced(lib.horseLegUpper, includeColor)
        horseLegLowerBatch.drawInstanced(lib.horseLegLower, includeColor)
        horseHindLegUpperBatch.drawInstanced(lib.horseHindLegUpper, includeColor)
        horseHindLegLowerBatch.drawInstanced(lib.horseHindLegLower, includeColor)

        torsoLevyBatch.drawInstanced(lib.torsoLevy, includeColor)
        torsoMailBatch.drawInstanced(lib.torsoChainmail, includeColor)
        torsoPlateBatch.drawInstanced(lib.torsoPlate, includeColor)
        headLevyBatch.drawInstanced(lib.headLevy, includeColor)
        headKettleBatch.drawInstanced(lib.headKettle, includeColor)
        headKnightBatch.drawInstanced(lib.headKnight, includeColor)
        headCrownBatch.drawInstanced(lib.headCrown, includeColor)

        upperArmLevyBatch.drawInstanced(lib.upperArmLevy, includeColor)
        upperArmPlateBatch.drawInstanced(lib.upperArmPlate, includeColor)
        forearmLevyBatch.drawInstanced(lib.forearmLevy, includeColor)
        forearmPlateBatch.drawInstanced(lib.forearmPlate, includeColor)
        thighLevyBatch.drawInstanced(lib.thighLevy, includeColor)
        thighPlateBatch.drawInstanced(lib.thighPlate, includeColor)
        shinLevyBatch.drawInstanced(lib.shinLevy, includeColor)
        shinPlateBatch.drawInstanced(lib.shinPlate, includeColor)

        swordBatch.drawInstanced(lib.weaponSword, includeColor)
        greatswordBatch.drawInstanced(lib.weaponGreatsword, includeColor)
        axeBatch.drawInstanced(lib.weaponAxe, includeColor)
        spearBatch.drawInstanced(lib.weaponSpear, includeColor)
        lanceBatch.drawInstanced(lib.weaponLance, includeColor)
        bowBatch.drawInstanced(lib.weaponBow, includeColor)

        shieldHeaterBatch.drawInstanced(lib.shieldHeater, includeColor)
        shieldRoundBatch.drawInstanced(lib.shieldRound, includeColor)
        shieldPaviseBatch.drawInstanced(lib.shieldPavise, includeColor)
        quiverBatch.drawInstanced(lib.quiverMesh, includeColor)

        rockBatch.drawInstanced(lib.rockBoulder, includeColor)
        siegeWallBatch.drawInstanced(lib.siegeWallSection, includeColor)
        siegeCornerTowerBatch.drawInstanced(lib.siegeCornerTower, includeColor)
        siegeGateClosedBatch.drawInstanced(lib.siegeGateClosed, includeColor)
        siegeGateBrokenBatch.drawInstanced(lib.siegeGateBroken, includeColor)
        siegeTowerBatch.drawInstanced(lib.siegeTower, includeColor)
        batteringRamBatch.drawInstanced(lib.batteringRam, includeColor)
        longBannerBatch.drawInstanced(lib.longSiegeBanner, includeColor)
        bannerBatch.drawInstanced(lib.bannerFlag, includeColor)
    }

    private fun populateSceneInstances(battle: BattleState, timeSec: Float, followHero: Boolean) {
        horseBodyBatch.clear(); horseCaparisonBatch.clear(); horsePeytralBatch.clear()
        horseNeckBatch.clear(); horseChamfronBatch.clear(); horseTailBatch.clear()
        horseLegUpperBatch.clear(); horseLegLowerBatch.clear()
        horseHindLegUpperBatch.clear(); horseHindLegLowerBatch.clear()

        torsoLevyBatch.clear(); torsoMailBatch.clear(); torsoPlateBatch.clear()
        headLevyBatch.clear(); headKettleBatch.clear(); headKnightBatch.clear(); headCrownBatch.clear()
        upperArmLevyBatch.clear(); upperArmPlateBatch.clear()
        forearmLevyBatch.clear(); forearmPlateBatch.clear()
        thighLevyBatch.clear(); thighPlateBatch.clear()
        shinLevyBatch.clear(); shinPlateBatch.clear()

        swordBatch.clear(); greatswordBatch.clear(); axeBatch.clear()
        spearBatch.clear(); lanceBatch.clear(); bowBatch.clear(); arrowBatch.clear()
        shieldHeaterBatch.clear(); shieldRoundBatch.clear(); shieldPaviseBatch.clear(); quiverBatch.clear()

        treeOakBatch.clear(); treePineBatch.clear(); grassBatch.clear()
        rockBatch.clear(); siegeWallBatch.clear(); siegeCornerTowerBatch.clear()
        siegeGateClosedBatch.clear(); siegeGateBrokenBatch.clear()
        siegeTowerBatch.clear(); batteringRamBatch.clear()
        longBannerBatch.clear(); bannerBatch.clear(); smokeBatch.clear()

        val w = battle.arenaWidth
        val h = battle.arenaHeight

        // Obstacles (trees & boulders) with cached terrain heights
        val obstacles = battle.obstacles
        if (cachedObstaclesRef !== obstacles || cachedObstacleHeights.size != obstacles.size) {
            cachedObstaclesRef = obstacles
            cachedObstacleHeights = FloatArray(obstacles.size) { idx ->
                val obs = obstacles[idx]
                WorldMath.battleTerrainHeight(battle.battleType, obs.x, obs.y, w, h)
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
                    }
                }
                ObstacleKind.ROCK -> {
                    if (WorldMath.isSphereInFrustum(frustumPlanes, obs.x, gy + 5f, obs.y, 16f)) {
                        val sc = (obs.radius / 7.5f).coerceIn(2.8f, 6.2f)
                        rockBatch.add(obs.x, gy - 0.4f, obs.y, yawRad = obs.x * 0.2f, sx = sc * 1.2f, sy = sc * 0.85f, sz = sc)
                    }
                }
                else -> {}
            }
        }

        // Monumental Stone Fortress, Corner Towers, Banners, Siege Towers, Ram & Smoke
        if (battle.battleType == BattleType.SIEGE_ASSAULT || battle.battleType == BattleType.SIEGE_DEFENSE) {
            val wallZ = h * 0.36f
            val gateX = battle.siegeGate?.x ?: (w * 0.5f)
            val wallStart = 60f
            val wallEnd = w - 60f
            var wx = wallStart
            var sectionIdx = 0
            while (wx <= wallEnd) {
                if (abs(wx - gateX) > 48f) {
                    val gy = WorldMath.battleTerrainHeight(battle.battleType, wx, wallZ, w, h)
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
                val gy = WorldMath.battleTerrainHeight(battle.battleType, gate.x, gate.y, w, h)
                if (gate.isBreached) {
                    siegeGateBrokenBatch.add(gate.x, gy - 1f, gate.y)
                } else {
                    siegeGateClosedBatch.add(gate.x, gy - 1f, gate.y)
                }
                // Twin hanging crimson-black siege banners down the gatehouse towers
                longBannerBatch.add(gate.x - 10.5f, gy + 35f, gate.y + 15.2f, tintR = 0.62f, tintG = 0.12f, tintB = 0.10f, tintBlend = 0.95f)
                longBannerBatch.add(gate.x + 10.5f, gy + 35f, gate.y + 15.2f, tintR = 0.62f, tintG = 0.12f, tintB = 0.10f, tintBlend = 0.95f)
                // Fluttering keep & drum-tower standards
                bannerBatch.add(gate.x - 32f, gy + 58f, gate.y - 28f, yawRad = sin(timeSec * 2.4f) * 0.14f, sx = 6.5f, sy = 6.5f, sz = 6.5f, tintR = 0.62f, tintG = 0.12f, tintB = 0.10f, tintBlend = 0.95f)
                bannerBatch.add(gate.x + 24f, gy + 45f, gate.y + 4f, yawRad = sin(timeSec * 2.1f + 1.2f) * 0.14f, sx = 5.5f, sy = 5.5f, sz = 5.5f, tintR = 0.62f, tintG = 0.12f, tintB = 0.10f, tintBlend = 0.95f)

                // Wooden Battering Ram on approach before the gate
                val ramX = gate.x - 28f
                val ramZ = gate.y + 72f
                val ramY = WorldMath.battleTerrainHeight(battle.battleType, ramX, ramZ, w, h)
                batteringRamBatch.add(ramX, ramY - 0.5f, ramZ, yawRad = 0.18f)
                addSmokeColumn(ramX + 6f, ramY + 9f, ramZ + 6f, timeSec, scale = 14f, fiery = true)

                // Twin Flanking Wooden Siege Towers
                val leftTowerX = gate.x - 210f
                val rightTowerX = gate.x + 210f
                val towerZ = gate.y + 92f
                val leftTy = WorldMath.battleTerrainHeight(battle.battleType, leftTowerX, towerZ, w, h)
                if (WorldMath.isSphereInFrustum(frustumPlanes, leftTowerX, leftTy + 20f, towerZ, 50f)) {
                    siegeTowerBatch.add(leftTowerX, leftTy - 0.5f, towerZ)
                }
                val rightTy = WorldMath.battleTerrainHeight(battle.battleType, rightTowerX, towerZ, w, h)
                if (WorldMath.isSphereInFrustum(frustumPlanes, rightTowerX, rightTy + 20f, towerZ, 50f)) {
                    siegeTowerBatch.add(rightTowerX, rightTy - 0.5f, towerZ)
                }
                // Rising distant artillery smoke plumes on battlements
                addSmokeColumn(gate.x - 140f, gy + 36f, wallZ, timeSec + 1.7f, scale = 22f, fiery = false)
                addSmokeColumn(gate.x + 155f, gy + 34f, wallZ, timeSec + 3.4f, scale = 20f, fiery = false)
            }
        } else {
            // Subtle atmospheric skirmish smoke on flanks in field battles
            val midY = WorldMath.battleTerrainHeight(battle.battleType, w * 0.35f, h * 0.38f, w, h)
            addSmokeColumn(w * 0.35f, midY + 4f, h * 0.38f, timeSec + 0.9f, scale = 18f, fiery = false)
        }

        // Dense Meadow Grass Blades: static field tufts (precomputed gy) + tight grid-snapped foreground carpet around hero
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
        if (followHero && hero != null && battle.battleType != BattleType.TOURNAMENT) {
            val step = 11.0f
            val baseCx = floor(hero.x / step).toInt()
            val baseCz = floor(hero.y / step).toInt()
            for (dzCell in -5..5) {
                for (dxCell in -5..5) {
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
                    val gy = WorldMath.battleTerrainHeight(battle.battleType, gx, gz, w, h)
                    if (!WorldMath.isSphereInFrustum(frustumPlanes, gx, gy + 2f, gz, 6f)) continue
                    val sc = 1.65f + ((hSeed ushr 16) and 3) * 0.28f
                    grassBatch.add(
                        gx, gy - 0.08f, gz,
                        yawRad = ((hSeed ushr 20) and 0xFF) * 0.025f,
                        sx = sc, sy = sc * 0.86f, sz = sc,
                        windPhase = gx * 0.08f + gz * 0.06f,
                        alphaFlag = 1f
                    )
                }
            }
        }

        // Airborne Arrows
        for (p in battle.projectiles) {
            val gy = WorldMath.battleTerrainHeight(battle.battleType, p.x, p.y, w, h)
            val ay = gy + 9.5f + p.zHeight * 0.5f
            if (!WorldMath.isSphereInFrustum(frustumPlanes, p.x, ay, p.y, 12f)) continue
            val yaw = -atan2(p.vy, p.vx)
            val horizSpeed = hypot(p.vx, p.vy).coerceAtLeast(1f)
            val pitch = atan2(p.vz, horizSpeed).coerceIn(-0.9f, 0.9f)
            arrowBatch.add(p.x, ay, p.y, yawRad = yaw, pitchRad = 0f, rollRad = pitch, sx = 3.2f, sy = 3.2f, sz = 3.2f)
        }

        // Clash Sparks & Combat Impact Particles
        for (pt in battle.particles) {
            val gy = WorldMath.battleTerrainHeight(battle.battleType, pt.x, pt.y, w, h)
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

        // Soldiers, Cavalry & Heroes
        for (u in battle.units) {
            if (!u.alive && u.deathTimer <= 0.01f) continue
            val gy = WorldMath.battleTerrainHeight(battle.battleType, u.x, u.y, w, h)
            if (!WorldMath.isSphereInFrustum(frustumPlanes, u.x, gy + 12f, u.y, 26f)) continue
            addUnitInstances(u, gy, timeSec)
        }
    }

    private fun addSmokeColumn(x: Float, baseY: Float, z: Float, timeSec: Float, scale: Float, fiery: Boolean) {
        for (p in 0 until 5) {
            val cycle = ((timeSec * 0.24f + p * 0.2f) % 1.0f)
            val py = baseY + cycle * scale * 2.2f
            val px = x + sin(timeSec * 0.7f + p) * scale * 0.25f + cycle * scale * 0.6f
            val pz = z + cos(timeSec * 0.5f + p) * scale * 0.18f
            val s = scale * (0.55f + cycle * 1.15f)
            val isFlame = fiery && p == 0
            smokeBatch.add(
                px, py, pz,
                yawRad = timeSec * 0.15f + p * 1.1f,
                sx = s, sy = s, sz = s,
                tintR = if (isFlame) 0.95f else 0.45f,
                tintG = if (isFlame) 0.52f else 0.48f,
                tintB = if (isFlame) 0.18f else 0.54f,
                tintBlend = 1f,
                windPhase = p * 1.3f,
                alphaFlag = cycle
            )
        }
    }


    private fun addUnitInstances(u: BattleUnit, gy: Float, timeSec: Float) {
        val rawTr = WorldMath.argbR(u.colorHex)
        val rawTg = WorldMath.argbG(u.colorHex)
        val rawTb = WorldMath.argbB(u.colorHex)
        // Desaturate and ground banner dye into realistic medieval vegetable/mineral fabric hues
        val tr = rawTr * 0.72f + 0.16f
        val tg = rawTg * 0.72f + 0.16f
        val tb = rawTb * 0.72f + 0.16f
        val palOff = (abs(u.id.hashCode()) % 6) * 3
        val er = earthClothPalette[palOff]
        val eg = earthClothPalette[palOff + 1]
        val eb = earthClothPalette[palOff + 2]
        val clothBlend = when {
            u.isHero || u.isCommanderLord -> 0.42f
            u.tier >= 3 -> 0.24f
            else -> 0.14f
        }
        val cr = er * (1f - clothBlend) + tr * clothBlend
        val cg = eg * (1f - clothBlend) + tg * clothBlend
        val cb = eb * (1f - clothBlend) + tb * clothBlend

        val scale = when {
            u.isHero -> 6.45f
            u.isCommanderLord -> 6.35f
            else -> 6.05f
        }
        val modelYaw = -u.facingAngle
        val unitSeed = (u.id.hashCode() and 0xFFFF) * 0.013f

        val speed = hypot(u.vx, u.vy)
        val maxRefSpeed = if (u.isMounted) 122f else 72f
        val moveWeight = if (u.alive) ((speed - 4f) / maxRefSpeed).coerceIn(0f, 1.15f) else 0f
        val isMoving = moveWeight > 0.04f && u.alive

        var relForward = 1f
        var relStrafe = 0f
        if (isMoving) {
            val moveAngle = atan2(u.vy, u.vx)
            val rel = moveAngle - u.facingAngle
            relForward = cos(rel)
            relStrafe = sin(rel)
        }

        val walkFreq = if (u.isMounted) 10.2f else 8.4f
        val phase = timeSec * walkFreq + unitSeed
        val idleBreath = if (u.alive) sin(timeSec * 2.1f + unitSeed) * 0.022f else 0f

        val hitFlash = (u.hitFlashTimer / 0.18f).coerceIn(0f, 1f)
        val hitRecoil = if (u.alive) hitFlash * 0.22f else 0f
        val deathProgress = if (!u.alive) (1f - (u.deathTimer / 1.4f).coerceIn(0f, 1f)) else 0f
        val deathCollapse = deathProgress * deathProgress * (3f - 2f * deathProgress)
        val deathPitch = deathCollapse * (PI.toFloat() * 0.46f)
        val sinkY = deathCollapse * (if (u.isMounted) 1.30f else 0.78f) * scale

        val backpedalScale = if (relForward < 0f) 0.78f else 1f
        val strideSwing = sin(phase) * (if (u.isMounted) 0.56f else 0.54f) * relForward * moveWeight * backpedalScale
        val verticalBob = if (isMoving) abs(sin(phase)) * (if (u.isMounted) 0.12f else 0.065f) * moveWeight else 0f

        val armorTier = when {
            u.isHero || u.isCommanderLord || u.tier >= 5 -> 2
            u.tier >= 3 -> 1
            else -> 0
        }

        val maxSwingDur = when {
            u.isRanged -> 0.30f
            u.weaponKind == WeaponKind.TWO_HANDED -> 0.44f
            u.weaponKind == WeaponKind.POLEARM -> 0.40f
            else -> 0.36f
        }
        val swingT = if (u.swingAnimTimer > 0f && u.alive) (1f - (u.swingAnimTimer / maxSwingDur).coerceIn(0f, 1f)) else -1f

        // 1) Mount (True Equine Destrier/Courser with articulated forelegs & hocked hindlegs)
        var gallopRoll = 0f
        if (u.isMounted && u.alive) {
            val hr: Float; val hg: Float; val hb: Float
            when (abs(u.id.hashCode()) % 5) {
                0 -> { hr = 0.52f; hg = 0.30f; hb = 0.18f } // Bay
                1 -> { hr = 0.60f; hg = 0.36f; hb = 0.21f } // Chestnut
                2 -> { hr = 0.30f; hg = 0.27f; hb = 0.25f } // Dark Raven
                3 -> { hr = 0.70f; hg = 0.67f; hb = 0.63f } // Dapple Grey
                else -> { hr = 0.76f; hg = 0.66f; hb = 0.50f } // Buckskin
            }
            val horseY = gy + verticalBob * 0.75f * scale
            gallopRoll = sin(phase) * 0.052f * moveWeight
            val horseBank = -relStrafe * 0.075f * moveWeight
            val neckNod = sin(phase - 0.55f) * 0.13f * moveWeight + idleBreath * 0.6f
            val tailStream = -0.14f - moveWeight * 0.40f - abs(sin(phase)) * 0.14f * moveWeight

            horseBodyBatch.add(u.x, horseY, u.y, yawRad = modelYaw, pitchRad = horseBank, rollRad = gallopRoll, sx = scale, sy = scale, sz = scale, tintR = hr, tintG = hg, tintB = hb, tintBlend = 0.88f, hitFlash = hitFlash)

            WorldMath.localToWorldOut(u.x, horseY, u.y, modelYaw, horseBank, gallopRoll, scale, 0.58f, 1.32f, 0f, tmpA)
            horseNeckBatch.add(tmpA[0], tmpA[1], tmpA[2], yawRad = modelYaw, pitchRad = horseBank * 0.6f, rollRad = gallopRoll + neckNod, sx = scale, sy = scale, sz = scale, tintR = hr, tintG = hg, tintB = hb, tintBlend = 0.88f, hitFlash = hitFlash)

            WorldMath.localToWorldOut(u.x, horseY, u.y, modelYaw, horseBank, gallopRoll, scale, -0.94f, 1.38f, 0f, tmpB)
            horseTailBatch.add(tmpB[0], tmpB[1], tmpB[2], yawRad = modelYaw, pitchRad = horseBank, rollRad = gallopRoll + tailStream, sx = scale, sy = scale, sz = scale, tintR = hr * 0.48f, tintG = hg * 0.48f, tintB = hb * 0.48f, tintBlend = 0.8f)

            if (armorTier >= 1) {
                horseCaparisonBatch.add(u.x, horseY, u.y, yawRad = modelYaw, pitchRad = horseBank, rollRad = gallopRoll, sx = scale, sy = scale, sz = scale, tintR = tr, tintG = tg, tintB = tb, tintBlend = 0.65f)
            }
            if (armorTier >= 2) {
                horsePeytralBatch.add(u.x, horseY, u.y, yawRad = modelYaw, pitchRad = horseBank, rollRad = gallopRoll, sx = scale, sy = scale, sz = scale)
                horseChamfronBatch.add(tmpA[0], tmpA[1], tmpA[2], yawRad = modelYaw, pitchRad = horseBank * 0.6f, rollRad = gallopRoll + neckNod, sx = scale, sy = scale, sz = scale)
            }

            // Forelegs (shoulder/elbow -> carpus knee at y=-0.44 -> cannon -> hoof at y=0)
            for (sideIdx in 0..1) {
                val lz = if (sideIdx == 0) 0.148f else -0.148f
                val lPhase = if (sideIdx == 0) phase else phase + 0.85f
                WorldMath.localToWorldOut(u.x, horseY, u.y, modelYaw, horseBank, gallopRoll, scale, 0.58f, 1.06f, lz, tmpA)
                val upperSwing = sin(lPhase) * 0.54f * moveWeight * relForward
                val lowerBend = -max(0f, -cos(lPhase)) * 0.66f * moveWeight - 0.08f * moveWeight
                horseLegUpperBatch.add(
                    tmpA[0], tmpA[1], tmpA[2],
                    yawRad = modelYaw, pitchRad = horseBank, rollRad = upperSwing,
                    sx = scale, sy = scale, sz = scale,
                    tintR = hr, tintG = hg, tintB = hb, tintBlend = 0.88f
                )
                WorldMath.localToWorldOut(tmpA[0], tmpA[1], tmpA[2], modelYaw, horseBank, upperSwing, scale, 0f, -0.44f, 0f, tmpB)
                horseLegLowerBatch.add(
                    tmpB[0], tmpB[1], tmpB[2],
                    yawRad = modelYaw, pitchRad = horseBank, rollRad = upperSwing + lowerBend,
                    sx = scale, sy = scale, sz = scale,
                    tintR = hr, tintG = hg, tintB = hb, tintBlend = 0.88f
                )
            }

            // Hindlegs (croup thigh -> angled hock at (-0.125, -0.500) -> vertical cannon -> hoof at y=0)
            for (sideIdx in 0..1) {
                val lz = if (sideIdx == 0) 0.158f else -0.158f
                val lPhase = if (sideIdx == 0) phase + 2.75f else phase + 3.55f
                WorldMath.localToWorldOut(u.x, horseY, u.y, modelYaw, horseBank, gallopRoll, scale, -0.62f, 1.12f, lz, tmpA)
                val upperSwing = sin(lPhase) * 0.50f * moveWeight * relForward
                val lowerFlex = max(0f, cos(lPhase)) * 0.42f * moveWeight
                horseHindLegUpperBatch.add(
                    tmpA[0], tmpA[1], tmpA[2],
                    yawRad = modelYaw, pitchRad = horseBank, rollRad = upperSwing,
                    sx = scale, sy = scale, sz = scale,
                    tintR = hr, tintG = hg, tintB = hb, tintBlend = 0.88f
                )
                WorldMath.localToWorldOut(tmpA[0], tmpA[1], tmpA[2], modelYaw, horseBank, upperSwing, scale, -0.125f, -0.500f, 0f, tmpB)
                horseHindLegLowerBatch.add(
                    tmpB[0], tmpB[1], tmpB[2],
                    yawRad = modelYaw, pitchRad = horseBank, rollRad = upperSwing + lowerFlex,
                    sx = scale, sy = scale, sz = scale,
                    tintR = hr, tintG = hg, tintB = hb, tintBlend = 0.88f
                )
            }

            // Subtle earthen hoof dust trail for fast-galloping mounts near camera
            if (moveWeight > 0.55f) {
                val dxCam = u.x - camPos[0]
                val dzCam = u.y - camPos[2]
                if (dxCam * dxCam + dzCam * dzCam < 220f * 220f) {
                    WorldMath.localToWorldOut(u.x, gy, u.y, modelYaw, 0f, 0f, scale, -0.82f, 0.28f, 0f, tmpA)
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

        // 2) Torso & Head kinematics (authentic human proportions anchored to saddle/ground)
        val horseSeatY = if (u.isMounted) gy + (1.46f + verticalBob) * scale - sinkY else gy + (0.90f + verticalBob) * scale - sinkY
        val swingTorsoTwist = when {
            swingT < 0f -> 0f
            swingT < 0.34f -> -(swingT / 0.34f) * 0.42f
            swingT < 0.72f -> -0.42f + ((swingT - 0.34f) / 0.38f) * 0.88f
            else -> 0.46f * (1f - (swingT - 0.72f) / 0.28f)
        }
        val swingTorsoLean = when {
            swingT < 0f -> 0f
            swingT < 0.34f -> -(swingT / 0.34f) * 0.14f
            swingT < 0.72f -> -0.14f + ((swingT - 0.34f) / 0.38f) * 0.40f
            else -> 0.26f * (1f - (swingT - 0.72f) / 0.28f)
        }
        val blockTwist = if (u.isBlocking && !u.isRanged) -0.18f else 0f
        val torsoYaw = modelYaw + swingTorsoTwist + blockTwist + (if (isMoving && swingT < 0f) sin(phase) * 0.06f * relForward * moveWeight else 0f)
        val forwardLean = -(0.12f * relForward.coerceAtLeast(0f) - 0.06f * (-relForward).coerceAtLeast(0f)) * moveWeight
        val torsoRoll = forwardLean - swingTorsoLean + (if (u.isBlocking) -0.10f else 0f) + hitRecoil - gallopRoll * 0.45f - idleBreath * 0.5f
        val torsoPitch = -relStrafe * 0.11f * moveWeight + deathPitch

        val rimGlow = if (u.isHero) 0.12f else 0f
        val torsoBatch = when (armorTier) {
            2 -> torsoPlateBatch
            1 -> torsoMailBatch
            else -> torsoLevyBatch
        }
        torsoBatch.add(
            u.x, horseSeatY, u.y,
            yawRad = torsoYaw, pitchRad = torsoPitch, rollRad = torsoRoll,
            sx = scale, sy = scale, sz = scale,
            tintR = cr, tintG = cg, tintB = cb, tintBlend = 0.74f,
            hitFlash = hitFlash, rimGlow = rimGlow
        )

        val headBatch = when {
            u.isHero || u.isCommanderLord -> headCrownBatch
            armorTier == 2 -> headKnightBatch
            armorTier == 1 -> headKettleBatch
            else -> headLevyBatch
        }
        WorldMath.localToWorldOut(u.x, horseSeatY, u.y, torsoYaw, torsoPitch, torsoRoll, scale, 0f, 0.50f, 0f, tmpA)
        headBatch.add(
            tmpA[0], tmpA[1], tmpA[2],
            yawRad = modelYaw + swingTorsoTwist * 0.35f, pitchRad = torsoPitch * 0.5f + deathPitch * 0.2f, rollRad = torsoRoll * 0.45f + hitRecoil * 0.5f,
            sx = scale, sy = scale, sz = scale,
            tintR = cr, tintG = cg, tintB = cb, tintBlend = if (armorTier == 0) 0.62f else 0f,
            hitFlash = hitFlash, rimGlow = rimGlow
        )

        if ((u.isHero || u.isRanged) && u.alive) {
            WorldMath.localToWorldOut(u.x, horseSeatY, u.y, torsoYaw, torsoPitch, torsoRoll, scale, -0.16f, 0.28f, 0.10f, tmpA)
            quiverBatch.add(
                tmpA[0], tmpA[1], tmpA[2],
                yawRad = torsoYaw, pitchRad = torsoPitch - 0.35f, rollRad = torsoRoll + 0.14f,
                sx = scale, sy = scale, sz = scale
            )
        }
        if (u.isHero && !u.isRanged && u.alive) {
            WorldMath.localToWorldOut(u.x, horseSeatY, u.y, torsoYaw, torsoPitch, torsoRoll, scale, -0.17f, 0.30f, -0.11f, tmpA)
            bowBatch.add(
                tmpA[0], tmpA[1], tmpA[2],
                yawRad = torsoYaw + PI.toFloat() * 0.5f, pitchRad = torsoPitch + 0.36f, rollRad = torsoRoll,
                sx = scale, sy = scale, sz = scale
            )
        }
        if (u.isCommanderLord && u.alive) {
            WorldMath.localToWorldOut(u.x, horseSeatY, u.y, torsoYaw, torsoPitch, torsoRoll, scale, -0.20f, 0.24f, -0.18f, tmpA)
            bannerBatch.add(
                tmpA[0], tmpA[1], tmpA[2],
                yawRad = torsoYaw, pitchRad = torsoPitch, rollRad = torsoRoll,
                sx = scale * 0.85f, sy = scale * 0.95f, sz = scale * 0.85f,
                tintR = tr, tintG = tg, tintB = tb, tintBlend = 0.85f
            )
        }

        // 3) Articulated Legs (Hip -> Knee -> Shin/Boot locked with WorldMath.localToWorldOut)
        val thighBatch = if (armorTier >= 2) thighPlateBatch else thighLevyBatch
        val shinBatch = if (armorTier >= 2) shinPlateBatch else shinLevyBatch
        for (sideIdx in 0..1) {
            val side = if (sideIdx == 0) -1f else 1f
            val hipLat = if (u.isMounted) 0.195f * side else 0.095f * side
            WorldMath.localToWorldOut(u.x, horseSeatY, u.y, modelYaw, deathPitch * 0.4f, 0f, scale, 0f, -0.02f, hipLat, tmpA)
            if (u.isMounted) {
                val thighPitch = -0.14f * side
                val thighRoll = 0.36f - gallopRoll * 0.5f
                thighBatch.add(tmpA[0], tmpA[1], tmpA[2], yawRad = modelYaw, pitchRad = thighPitch, rollRad = thighRoll, sx = scale, sy = scale, sz = scale, tintR = cr, tintG = cg, tintB = cb, tintBlend = 0.72f)
                WorldMath.localToWorldOut(tmpA[0], tmpA[1], tmpA[2], modelYaw, thighPitch, thighRoll, scale, 0f, -0.44f, 0f, tmpB)
                shinBatch.add(tmpB[0], tmpB[1], tmpB[2], yawRad = modelYaw, pitchRad = 0.04f * side, rollRad = -0.28f, sx = scale, sy = scale, sz = scale)
            } else {
                val stridePhase = phase + (if (side > 0f) 0f else PI.toFloat())
                val legSwing = if (!u.alive) -deathCollapse * 0.55f else sin(stridePhase) * 0.56f * relForward * moveWeight * backpedalScale
                val legPitch = if (!u.alive) 0.12f * side else sin(stridePhase) * 0.28f * relStrafe * moveWeight * side + torsoPitch * 0.4f
                thighBatch.add(tmpA[0], tmpA[1], tmpA[2], yawRad = modelYaw, pitchRad = legPitch, rollRad = legSwing, sx = scale, sy = scale, sz = scale, tintR = cr, tintG = cg, tintB = cb, tintBlend = 0.72f)

                WorldMath.localToWorldOut(tmpA[0], tmpA[1], tmpA[2], modelYaw, legPitch, legSwing, scale, 0f, -0.44f, 0f, tmpB)
                val kneeBend = if (!u.alive) {
                    deathCollapse * 1.15f
                } else {
                    max(0f, -sin(stridePhase - 0.45f)) * 0.62f * moveWeight
                }
                shinBatch.add(tmpB[0], tmpB[1], tmpB[2], yawRad = modelYaw, pitchRad = legPitch * 0.85f, rollRad = legSwing - kneeBend, sx = scale, sy = scale, sz = scale)
            }
        }

        // 4) Articulated Arms, Weapons & Shields (Authentic 0.39m shoulder spacing)
        val upArmBatch = if (armorTier >= 1) upperArmPlateBatch else upperArmLevyBatch
        val loArmBatch = if (armorTier >= 1) forearmPlateBatch else forearmLevyBatch

        val shoulderLat = if (armorTier >= 1) 0.208f else 0.194f
        // --- RIGHT ARM (+Z) ---
        WorldMath.localToWorldOut(u.x, horseSeatY, u.y, torsoYaw, torsoPitch, torsoRoll, scale, 0f, 0.43f, shoulderLat, tmpA)
        var rUpRoll: Float
        var rUpPitch: Float
        var rForeRoll: Float
        var rForePitch: Float

        if (!u.alive) {
            rUpRoll = 0.15f; rUpPitch = -0.25f; rForeRoll = 0.25f; rForePitch = 0f
        } else if (u.isRanged) {
            val drawAmt = if (swingT in 0f..0.35f) 1f - swingT / 0.35f else 0.92f
            rUpRoll = 1.24f - (1f - drawAmt) * 0.35f
            rUpPitch = -0.18f
            rForeRoll = 2.48f - (1f - drawAmt) * 0.55f
            rForePitch = 0.38f * drawAmt
        } else if (swingT >= 0f) {
            when (u.weaponKind) {
                WeaponKind.POLEARM -> {
                    if (swingT < 0.32f) {
                        val p = swingT / 0.32f
                        rUpRoll = 0.35f - p * 0.55f; rUpPitch = -0.15f
                        rForeRoll = 1.35f - p * 0.35f; rForePitch = 0.12f
                    } else {
                        val p = ((swingT - 0.32f) / 0.40f).coerceIn(0f, 1f)
                        val rec = if (swingT > 0.72f) (swingT - 0.72f) / 0.28f else 0f
                        val lunge = sin(p * PI.toFloat() * 0.5f) * (1f - rec)
                        rUpRoll = -0.20f + lunge * 1.28f; rUpPitch = -0.12f + lunge * 0.18f
                        rForeRoll = 1.00f + lunge * 0.52f; rForePitch = 0.14f
                    }
                }
                else -> {
                    if (swingT < 0.34f) {
                        val p = swingT / 0.34f
                        rUpRoll = 0.65f + p * 0.95f
                        rUpPitch = -0.25f - p * 0.22f
                        rForeRoll = 1.35f + p * 0.85f
                        rForePitch = 0.12f
                    } else if (swingT < 0.74f) {
                        val p = (swingT - 0.34f) / 0.40f
                        rUpRoll = 1.60f - p * 1.48f
                        rUpPitch = -0.47f + p * 0.85f
                        rForeRoll = 2.20f - p * 1.55f
                        rForePitch = 0.12f + p * 0.32f
                    } else {
                        val rec = (swingT - 0.74f) / 0.26f
                        rUpRoll = 0.12f + rec * 0.46f
                        rUpPitch = 0.38f - rec * 0.54f
                        rForeRoll = 0.65f + rec * 0.65f
                        rForePitch = 0.44f - rec * 0.32f
                    }
                }
            }
        } else {
            when (u.weaponKind) {
                WeaponKind.POLEARM -> {
                    val couched = u.isMounted && moveWeight > 0.45f
                    rUpRoll = if (couched) 0.26f else 0.42f - strideSwing * 0.25f
                    rUpPitch = -0.14f
                    rForeRoll = if (couched) 1.52f else 1.32f
                    rForePitch = 0.12f
                }
                WeaponKind.TWO_HANDED -> {
                    rUpRoll = 0.52f - strideSwing * 0.30f
                    rUpPitch = 0.16f
                    rForeRoll = 1.38f
                    rForePitch = 0.24f
                }
                else -> {
                    if (u.isHero) {
                        rUpRoll = 0.72f - strideSwing * 0.18f + idleBreath
                        rUpPitch = -0.18f
                        rForeRoll = 1.54f
                        rForePitch = 0.08f
                    } else {
                        rUpRoll = 0.46f - strideSwing * 0.40f
                        rUpPitch = -0.14f
                        rForeRoll = 1.22f - strideSwing * 0.20f
                        rForePitch = 0.10f
                    }
                }
            }
        }

        upArmBatch.add(tmpA[0], tmpA[1], tmpA[2], yawRad = torsoYaw, pitchRad = rUpPitch, rollRad = rUpRoll, sx = scale, sy = scale, sz = scale, tintR = cr, tintG = cg, tintB = cb, tintBlend = 0.72f)
        WorldMath.localToWorldOut(tmpA[0], tmpA[1], tmpA[2], torsoYaw, rUpPitch, rUpRoll, scale, 0f, -0.29f, 0f, tmpB)
        loArmBatch.add(tmpB[0], tmpB[1], tmpB[2], yawRad = torsoYaw, pitchRad = rForePitch, rollRad = rForeRoll, sx = scale, sy = scale, sz = scale, tintR = cr, tintG = cg, tintB = cb, tintBlend = 0.72f)
        WorldMath.localToWorldOut(tmpB[0], tmpB[1], tmpB[2], torsoYaw, rForePitch, rForeRoll, scale, 0f, -0.28f, 0f, tmpC)

        if (u.alive && !u.isRanged) {
            val weapRoll = when (u.weaponKind) {
                WeaponKind.POLEARM -> when {
                    u.isMounted && (moveWeight > 0.45f || swingT >= 0f) -> -PI.toFloat() * 0.49f
                    u.isMounted -> -0.34f
                    swingT >= 0f -> -PI.toFloat() * 0.48f
                    else -> -0.58f
                }
                WeaponKind.TWO_HANDED -> {
                    val wristSnap = when {
                        swingT < 0f -> 0.12f
                        swingT < 0.34f -> 0.12f + (swingT / 0.34f) * 0.24f
                        swingT < 0.74f -> 0.36f - ((swingT - 0.34f) / 0.40f) * 0.64f
                        else -> -0.28f + ((swingT - 0.74f) / 0.26f) * 0.40f
                    }
                    rForeRoll - 1.56f + wristSnap
                }
                else -> {
                    val baseOffset = if (swingT < 0f && u.isHero) 0.14f else 0.04f
                    val wristSnap = when {
                        swingT < 0f -> baseOffset
                        swingT < 0.34f -> baseOffset + (swingT / 0.34f) * 0.22f
                        swingT < 0.74f -> (baseOffset + 0.22f) - ((swingT - 0.34f) / 0.40f) * 0.56f
                        else -> (baseOffset - 0.34f) + ((swingT - 0.74f) / 0.26f) * 0.34f
                    }
                    rForeRoll - 1.56f + wristSnap
                }
            }
            val weapPitch = when {
                swingT in 0.34f..0.74f -> -0.35f * ((swingT - 0.34f) / 0.40f)
                u.weaponKind == WeaponKind.TWO_HANDED && swingT < 0f -> -0.28f
                else -> 0.04f
            }
            when (u.weaponKind) {
                WeaponKind.TWO_HANDED -> {
                    if (u.formation == TroopFormation.INFANTRY && (u.culture?.name == "STYRGJA" || u.culture?.name == "BATTANIA")) {
                        axeBatch.add(tmpC[0], tmpC[1], tmpC[2], yawRad = torsoYaw, pitchRad = weapPitch, rollRad = weapRoll, sx = scale, sy = scale, sz = scale)
                    } else {
                        greatswordBatch.add(tmpC[0], tmpC[1], tmpC[2], yawRad = torsoYaw, pitchRad = weapPitch, rollRad = weapRoll, sx = scale, sy = scale, sz = scale)
                    }
                }
                WeaponKind.POLEARM -> {
                    val b = if (u.isMounted) lanceBatch else spearBatch
                    b.add(tmpC[0], tmpC[1], tmpC[2], yawRad = torsoYaw, pitchRad = weapPitch, rollRad = weapRoll, sx = scale, sy = scale, sz = scale)
                }
                else -> swordBatch.add(tmpC[0], tmpC[1], tmpC[2], yawRad = torsoYaw, pitchRad = weapPitch, rollRad = weapRoll, sx = scale, sy = scale, sz = scale)
            }
        }

        // --- LEFT ARM (-Z): Shield Guard, Bow Aim, or Two-Handed Hilt Support ---
        WorldMath.localToWorldOut(u.x, horseSeatY, u.y, torsoYaw, torsoPitch, torsoRoll, scale, 0f, 0.43f, -shoulderLat, tmpA)
        var lUpRoll: Float
        var lUpPitch: Float
        var lForeRoll: Float
        var lForePitch: Float

        if (!u.alive) {
            lUpRoll = 0.10f; lUpPitch = 0.22f; lForeRoll = 0.20f; lForePitch = 0f
        } else if (u.isRanged) {
            lUpRoll = 1.48f
            lUpPitch = -0.18f
            lForeRoll = 1.54f
            lForePitch = -0.12f
        } else if (u.isBlocking && u.hasShield) {
            lUpRoll = 0.98f
            lUpPitch = -0.38f
            lForeRoll = 1.92f
            lForePitch = -0.52f
        } else if (u.weaponKind == WeaponKind.TWO_HANDED) {
            lUpRoll = rUpRoll * 0.92f
            lUpPitch = -0.36f
            lForeRoll = rForeRoll * 0.96f
            lForePitch = -0.32f
        } else if (u.weaponKind == WeaponKind.POLEARM && !u.isMounted && !u.hasShield) {
            lUpRoll = 0.78f + (if (swingT in 0.32f..0.72f) 0.45f else 0f)
            lUpPitch = -0.28f
            lForeRoll = 1.38f
            lForePitch = -0.24f
        } else {
            lUpRoll = 0.34f + strideSwing * 0.45f
            lUpPitch = 0.14f
            lForeRoll = 0.94f + strideSwing * 0.22f
            lForePitch = -0.12f
        }

        upArmBatch.add(tmpA[0], tmpA[1], tmpA[2], yawRad = torsoYaw, pitchRad = lUpPitch, rollRad = lUpRoll, sx = scale, sy = scale, sz = scale, tintR = cr, tintG = cg, tintB = cb, tintBlend = 0.72f)
        WorldMath.localToWorldOut(tmpA[0], tmpA[1], tmpA[2], torsoYaw, lUpPitch, lUpRoll, scale, 0f, -0.29f, 0f, tmpB)
        loArmBatch.add(tmpB[0], tmpB[1], tmpB[2], yawRad = torsoYaw, pitchRad = lForePitch, rollRad = lForeRoll, sx = scale, sy = scale, sz = scale, tintR = cr, tintG = cg, tintB = cb, tintBlend = 0.72f)
        WorldMath.localToWorldOut(tmpB[0], tmpB[1], tmpB[2], torsoYaw, lForePitch, lForeRoll, scale, 0f, -0.28f, 0f, tmpC)

        if (u.alive) {
            if (u.isRanged) {
                bowBatch.add(tmpC[0], tmpC[1], tmpC[2], yawRad = torsoYaw, pitchRad = 0f, rollRad = -0.08f, sx = scale, sy = scale, sz = scale)
                if (u.ammo > 0 && (swingT < 0f || swingT > 0.45f)) {
                    arrowBatch.add(tmpC[0], tmpC[1], tmpC[2], yawRad = torsoYaw, pitchRad = 0f, rollRad = 0.04f, sx = scale, sy = scale, sz = scale)
                }
            } else if (u.hasShield) {
                val shieldYaw = if (u.isBlocking) torsoYaw + 0.10f else torsoYaw + 1.05f
                val shieldRoll = if (u.isBlocking) 0.08f else -0.12f
                val sBatch = when {
                    u.formation == TroopFormation.ARCHERS -> shieldPaviseBatch
                    u.culture?.name == "STYRGJA" || u.culture?.name == "BATTANIA" || u.culture?.name == "ASARAI" -> shieldRoundBatch
                    else -> shieldHeaterBatch
                }
                WorldMath.localToWorldOut(tmpC[0], tmpC[1], tmpC[2], shieldYaw, 0f, shieldRoll, scale, 0.03f, 0.06f, -0.04f, tmpA)
                sBatch.add(
                    tmpA[0], tmpA[1], tmpA[2],
                    yawRad = shieldYaw,
                    rollRad = shieldRoll,
                    sx = scale, sy = scale, sz = scale,
                    tintR = tr, tintG = tg, tintB = tb, tintBlend = 0.68f
                )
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
        val cols = 160
        val rows = 112
        val dx = w / cols
        val dz = h / rows

        val verts = FloatArray((cols + 1) * (rows + 1) * 13)
        val indices = IntArray(cols * rows * 6)

        val hs = FloatArray((cols + 1) * (rows + 1))
        for (iz in 0..rows) {
            val z = iz * dz
            for (ix in 0..cols) {
                val x = ix * dx
                hs[iz * (cols + 1) + ix] = WorldMath.battleTerrainHeight(battle.battleType, x, z, w, h)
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
                    r = 0.84f * (1f - edgeBlend) + 0.68f * edgeBlend
                    g = 0.75f * (1f - edgeBlend) + 0.67f * edgeBlend
                    b = 0.60f * (1f - edgeBlend) + 0.65f * edgeBlend
                } else if (isSiege) {
                    val castleInside = ((wallZ - z) / 28f).coerceIn(0f, 1f)
                    val approachDist = abs(x - w * 0.5f)
                    val approachSoil = (1f - ((approachDist - 36f) / 72f).coerceIn(0f, 1f)) *
                        (1f - ((z - (wallZ + 440f)) / 90f).coerceIn(0f, 1f)) *
                        (1f - castleInside)
                    wRock = castleInside * 0.82f
                    wSoil = 0.18f + approachSoil * 0.74f + castleInside * 0.14f
                    wGrass = (1f - approachSoil * 0.82f) * (1f - castleInside)
                    r = 0.62f + approachSoil * 0.10f
                    g = 0.67f - approachSoil * 0.05f
                    b = 0.50f + castleInside * 0.12f
                } else {
                    // Organic winding dirt trail across valley with smooth feathered edges
                    val roadZ = h * 0.50f + sin(x * 0.0042f) * 95f
                    val distRoad = abs(z - roadZ)
                    val roadFactor = 1f - ((distRoad - 18f) / 48f).coerceIn(0f, 1f)
                    val hillRock = ((y - 11.5f) / 9f).coerceIn(0f, 1f)
                    wSoil = 0.16f + roadFactor * 0.78f
                    wRock = hillRock * 0.62f
                    wGrass = (1f - roadFactor * 0.88f) * (1f - hillRock * 0.58f)
                    r = 0.63f + roadFactor * 0.08f
                    g = 0.68f - roadFactor * 0.05f
                    b = 0.51f + hillRock * 0.08f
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

        // Scatter natural meadow grass blades outside stone/sand/road centers (precomputed gy for 60 FPS perf)
        grassScatterCount = 0
        if (!isArena) {
            val rng = Random(4201 + battle.battleType.ordinal)
            for (i in 0 until 1200) {
                val gx = 40f + rng.nextFloat() * (w - 80f)
                val gz = 40f + rng.nextFloat() * (h - 80f)
                if (isSiege && gz < wallZ + 12f) continue
                if (isSiege && abs(gx - w * 0.5f) < 38f && gz in wallZ..wallZ + 440f) continue
                val roadZ = h * 0.50f + sin(gx * 0.0042f) * 95f
                if (!isSiege && abs(gz - roadZ) < 22f) continue
                val gy = WorldMath.battleTerrainHeight(battle.battleType, gx, gz, w, h)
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

class BattleGLSurfaceView(context: Context) : GLSurfaceView(context) {
    val renderer = Battle3DRenderer(context.applicationContext)

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(AdrenoMsaaConfigChooser())
        preserveEGLContextOnPause = false
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun surfaceCreated(holder: android.view.SurfaceHolder) {
        super.surfaceCreated(holder)
        holder.lock60HzFrameRate()
    }

    override fun onPause() {
        try {
            super.onPause()
        } catch (_: Throwable) {
        }
    }

    override fun onResume() {
        try {
            super.onResume()
        } catch (_: Throwable) {
        }
    }

    override fun onDetachedFromWindow() {
        try {
            queueEvent { renderer.releaseGlResources() }
        } catch (_: Throwable) {
        }
        try {
            super.onDetachedFromWindow()
        } catch (_: Throwable) {
        }
    }
}
