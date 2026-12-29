package com.example.ui.render3d

import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLContext
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.CalradiaNavGraph
import com.example.data.WorldCatalog
import com.example.model.CampaignState
import com.example.model.CultureId
import com.example.model.SettlementType
import com.example.model.TroopFormation
import com.example.model.WeaponKind
import com.example.model.WorldPartyType
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*
import kotlin.random.Random

data class CampaignRenderSnapshot(
    val campaign: CampaignState,
    val cameraTargetX: Float,
    val cameraTargetZ: Float,
    val zoom: Float,
    val yawRad: Float,
    val showTerritoryOverlay: Boolean,
    val playerHeadingRad: Float
)

class CampaignMap3DRenderer(private val appContext: Context) : GLSurfaceView.Renderer {

    @Volatile
    var snapshot: CampaignRenderSnapshot? = null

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

    // Up to 12 closest flickering hearth/torch settlement point lights illuminating dusk/night terrain & armies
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
    private var dummyScarTexId = 0
    private var glContext: EGLContext = EGL14.EGL_NO_CONTEXT

    private val mountainCoords = listOf(
        Triple(860f, 415f, 54f), Triple(1050f, 370f, 64f), Triple(1240f, 375f, 56f),
        Triple(1530f, 395f, 60f), Triple(1980f, 380f, 58f), Triple(2290f, 440f, 52f),
        Triple(2570f, 360f, 58f), Triple(875f, 695f, 48f), Triple(895f, 875f, 44f),
        Triple(945f, 1045f, 46f), Triple(1390f, 690f, 52f), Triple(1380f, 855f, 46f),
        Triple(1295f, 1020f, 44f), Triple(2475f, 665f, 50f), Triple(2495f, 825f, 48f),
        Triple(2505f, 1035f, 48f), Triple(2610f, 1225f, 52f), Triple(1330f, 1980f, 44f),
        Triple(1670f, 2110f, 48f), Triple(2060f, 1965f, 46f), Triple(2490f, 1995f, 48f),
        Triple(2820f, 1795f, 50f),
        // Secondary flanking massif peaks for continuous alpine silhouettes
        Triple(955f, 392f, 46f), Triple(1145f, 368f, 50f), Triple(1385f, 382f, 49f),
        Triple(1755f, 386f, 52f), Triple(2135f, 408f, 47f), Triple(2430f, 398f, 46f),
        Triple(885f, 785f, 40f), Triple(1385f, 772f, 43f), Triple(2485f, 745f, 44f),
        Triple(1865f, 2045f, 42f)
    )

    private val mountainHeights = FloatArray(mountainCoords.size)
    private val treeCoords = FloatArray(960 * 3)
    private val treeIsPine = BooleanArray(960)
    private var treeCount = 0
    private val factionColorMap = HashMap<String, Long>(16)
    private val factionCultureMap = HashMap<String, CultureId>(16)

    private val townBatch = InstanceBatch(32)
    private val castleBatch = InstanceBatch(32)
    private val villageBatch = InstanceBatch(64)
    private val bridgeBatch = InstanceBatch(64)
    private val mountainBatch = InstanceBatch(48)
    private val oakBatch = InstanceBatch(600)
    private val pineBatch = InstanceBatch(600)
    private val bannerBatch = InstanceBatch(128)
    private val waypointBatch = InstanceBatch(48)
    private val dockBatch = InstanceBatch(24)
    private val propCartBatch = InstanceBatch(48)
    private val propShrubBatch = InstanceBatch(128)
    private val smokeBatch = InstanceBatch(960)

    private class SkinnedDrawCmd {
        var mesh: SkinnedModelBank.GpuSkinnedMesh? = null
        val modelMat = FloatArray(16)
        val jointMats = FloatArray(GlbAssetLoader.MAX_JOINTS * 16)
        var tintR = 1f
        var tintG = 1f
        var tintB = 1f
        var tintA = 0f
    }

    private val skinnedCmds = ArrayList<SkinnedDrawCmd>(192)
    private var skinnedCmdCount = 0
    private var skinnedSortIdx = IntArray(192)
    private val scratchJointLocal = FloatArray(16)
    private val scratchJointWorld = FloatArray(GlbAssetLoader.MAX_JOINTS * 16)

    private val viewMat = FloatArray(16)
    private val projMat = FloatArray(16)
    private val vpMat = FloatArray(16)
    private val invVpMat = FloatArray(16)
    private val lightViewMat = FloatArray(16)
    private val lightProjMat = FloatArray(16)
    private val lightVpMat = FloatArray(16)
    private val camPos = FloatArray(3)
    private val tmpA = FloatArray(3)
    private val sunDir = floatArrayOf(0.60f, 0.56f, 0.57f)
    private val frustumPlanes = Array(6) { FloatArray(4) }

    private var viewW = 1920
    private var viewH = 1080
    private val startNs = System.nanoTime()
    private var shadowFrameCounter = 0
    private var lastShadowCamX = -9999f
    private var lastShadowCamZ = -9999f
    private var lastShadowZoom = -1f
    private var lastShadowHour = -99f
    @Volatile
    var isSceneFullyReady = false
        private set
    private var glInitialized = false
    private var initStage = 0
    private var frameCounter = 0

    private val allBatches by lazy {
        listOf(
            townBatch, castleBatch, villageBatch, bridgeBatch, mountainBatch,
            oakBatch, pineBatch, bannerBatch, waypointBatch,
            dockBatch, propCartBatch, propShrubBatch, smokeBatch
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

        GLES30.glClearColor(0.32f, 0.58f, 0.84f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
    }

    private fun stepGlInit() {
        if (glInitialized) return
        when (initStage) {
            0 -> {
                skyProg = MedievalShaders.SkyProgram()
                dummyScarTexId = MedievalShaders.createDummy2DTexture()
                shadowFrameCounter = 0
                lastShadowCamX = -9999f
                lastShadowHour = -99f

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
                uploadCachedCampaignTerrain()
                initStage = 9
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
        skyVao = 0; skyVbo = 0; terrainVao = 0; terrainVbo = 0; terrainIbo = 0; terrainIndexCount = 0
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
        if (!glInitialized) {
            stepGlInit()
        }
        val snap = snapshot
        if (snap == null) {
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            return
        }
        val camp = snap.campaign
        val timeSec = (frameStartNs - startNs) / 1_000_000_000f

        WorldMath.buildCampaignCameraMatrices(
            targetX = snap.cameraTargetX,
            targetZ = snap.cameraTargetZ,
            zoom = snap.zoom,
            yawRad = snap.yawRad,
            viewW = viewW.toFloat(),
            viewH = viewH.toFloat(),
            outView = viewMat,
            outProj = projMat,
            outViewProj = vpMat,
            outCamPos = camPos
        )
        WorldMath.extractFrustumPlanes(vpMat, frustumPlanes)

        val targetY = WorldMath.campaignTerrainHeight(snap.cameraTargetX, snap.cameraTargetZ)
        val shadowRadius = (265f / snap.zoom.coerceIn(0.3f, 3.0f)).coerceIn(110f, 640f)

        val hour = camp.hourOfDay
        val isNight = hour < 5f || hour >= 20.5f
        val sunPhase = if (!isNight) {
            ((hour - 5f) / 15.5f).coerceIn(0f, 1f)
        } else {
            val nh = if (hour >= 20.5f) hour - 20.5f else hour + 3.5f
            (nh / 8.5f).coerceIn(0f, 1f)
        }
        val arcAngle = sunPhase * PI.toFloat()
        val rawSx = cos(arcAngle) * 0.85f
        val rawSy = (0.24f + sin(arcAngle) * 0.68f).coerceAtLeast(0.24f)
        val rawSz = 0.48f
        val sl = sqrt(rawSx * rawSx + rawSy * rawSy + rawSz * rawSz).coerceAtLeast(1e-4f)
        sunDir[0] = rawSx / sl; sunDir[1] = rawSy / sl; sunDir[2] = rawSz / sl

        val dayElev = if (!isNight) sin(arcAngle).coerceIn(0f, 1f) else 0f
        val twilight = when {
            hour in 5f..8f -> sin(((hour - 5f) / 3f) * PI.toFloat()).coerceIn(0f, 1f)
            hour in 17f..20.5f -> sin(((hour - 17f) / 3.5f) * PI.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
        val sunR = if (!isNight) 1.75f + dayElev * 0.55f + twilight * 0.48f else 0.55f
        val sunG = if (!isNight) 1.52f + dayElev * 0.50f + twilight * 0.16f else 0.64f
        val sunB = if (!isNight) 1.24f + dayElev * 0.42f - twilight * 0.08f else 0.92f
        val dayFactor = if (!isNight) (0.50f + dayElev * 0.50f).coerceIn(0.50f, 1f) else 0.32f
        val ambSkyR = if (!isNight) 0.36f * dayFactor + twilight * 0.08f else 0.12f
        val ambSkyG = if (!isNight) 0.44f * dayFactor + twilight * 0.04f else 0.16f
        val ambSkyB = if (!isNight) 0.58f * dayFactor + 0.04f else 0.28f
        val ambGndR = if (!isNight) 0.16f * dayFactor + twilight * 0.02f else 0.06f
        val ambGndG = if (!isNight) 0.17f * dayFactor else 0.07f
        val ambGndB = if (!isNight) 0.16f * dayFactor + 0.01f else 0.10f
        val fogR = if (!isNight) 0.62f * dayFactor + twilight * 0.12f else 0.10f
        val fogG = if (!isNight) 0.68f * dayFactor + twilight * 0.03f else 0.13f
        val fogB = if (!isNight) 0.76f * dayFactor + 0.03f else 0.22f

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
            populateInstances(snap, timeSec)

            shadowFrameCounter++
            val runShadow = false

            if (runShadow && sfbo != null && sfbo.isValid && sp != null && sp.programId != 0) {
                WorldMath.buildSunLightVp(snap.cameraTargetX, targetY, snap.cameraTargetZ, sunDir, shadowRadius, lightViewMat, lightProjMat, lightVpMat)
                lastShadowCamX = snap.cameraTargetX
                lastShadowCamZ = snap.cameraTargetZ
                lastShadowZoom = snap.zoom
                lastShadowHour = camp.hourOfDay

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
                drawAllBatches(lib, includeColor = false)

                if (skp != null && skp.programId != 0 && skinnedCmdCount > 0) {
                    drawSkinnedShadowPass(skp)
                }

                GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            }
        }

        val useHdr = if (fullSceneReady) postProcess.stepInit(viewW, viewH) else false
        if (useHdr) {
            postProcess.beginSceneCapture()
        } else {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, viewW, viewH)
        }
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        if (sk != null && sk.programId != 0 && skyVao != 0 && Matrix.invertM(invVpMat, 0, vpMat, 0)) {
            GLES30.glDepthMask(false)
            GLES30.glDisable(GLES30.GL_CULL_FACE)
            GLES30.glUseProgram(sk.programId)
            GLES30.glUniformMatrix4fv(sk.uInvVpLoc, 1, false, invVpMat, 0)
            GLES30.glUniform3fv(sk.uSunDirLoc, 1, sunDir, 0)
            GLES30.glUniform3f(sk.uZenithColorLoc, 0.28f * dayFactor + 0.04f, 0.42f * dayFactor + 0.05f, 0.62f * dayFactor + 0.08f)
            GLES30.glUniform3f(sk.uHorizonColorLoc, 0.64f * dayFactor + twilight * 0.14f + 0.05f, 0.70f * dayFactor + twilight * 0.04f + 0.06f, 0.78f * dayFactor + 0.08f)
            GLES30.glUniform1f(sk.uTimeLoc, timeSec)
            GLES30.glUniform1f(sk.uLinearHdrLoc, if (useHdr) 1f else 0f)
            GLES30.glBindVertexArray(skyVao)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
            GLES30.glBindVertexArray(0)
            GLES30.glDepthMask(true)
            GLES30.glEnable(GLES30.GL_CULL_FACE)
        }

        if (bank != null && bank.isAlbedoReady && tp != null && tp.programId != 0 && terrainVao != 0 && terrainIndexCount > 0) {
            GLES30.glUseProgram(tp.programId)
            GLES30.glUniformMatrix4fv(tp.uVpLoc, 1, false, vpMat, 0)
            GLES30.glUniformMatrix4fv(tp.uLightVpLoc, 1, false, lightVpMat, 0)
            GLES30.glUniform3fv(tp.uCamPosLoc, 1, camPos, 0)
            GLES30.glUniform3fv(tp.uSunDirLoc, 1, sunDir, 0)
            GLES30.glUniform3f(tp.uSunColorLoc, sunR, sunG, sunB)
            GLES30.glUniform3f(tp.uAmbientSkyLoc, ambSkyR, ambSkyG, ambSkyB)
            GLES30.glUniform3f(tp.uAmbientGroundLoc, ambGndR, ambGndG, ambGndB)
            GLES30.glUniform3f(tp.uFogColorLoc, fogR, fogG, fogB)
            GLES30.glUniform1f(tp.uFogDensityLoc, 0.000115f)
            GLES30.glUniform1f(tp.uUvScaleLoc, 0.062f)
            GLES30.glUniform1f(tp.uTimeLoc, timeSec)
            GLES30.glUniform1f(tp.uWaterLevelLoc, 0.25f)
            GLES30.glUniform1f(tp.uHasScarMapLoc, 0f)
            GLES30.glUniform1f(tp.uRainWetnessLoc, 0f)
            GLES30.glUniform2f(tp.uArenaSizeLoc, 1f, 1f)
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
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, dummyScarTexId)
            GLES30.glUniform1i(tp.uScarMapLoc, 3)

            GLES30.glBindVertexArray(terrainVao)
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, terrainIndexCount, GLES30.GL_UNSIGNED_INT, 0)
            GLES30.glBindVertexArray(0)
        }

        if (fullSceneReady) {
            if (skn != null && skn.programId != 0 && skinnedCmdCount > 0) {
                drawSkinnedMainPass(skn, bank!!, sfbo?.depthTexId ?: dummyScarTexId, sunR, sunG, sunB, ambSkyR, ambSkyG, ambSkyB, ambGndR, ambGndG, ambGndB, fogR, fogG, fogB, useHdr, timeSec)
            }

            if (ip != null && ip.programId != 0 && lib != null) {
                GLES30.glUseProgram(ip.programId)
                GLES30.glUniformMatrix4fv(ip.uVpLoc, 1, false, vpMat, 0)
                GLES30.glUniformMatrix4fv(ip.uLightVpLoc, 1, false, lightVpMat, 0)
                GLES30.glUniform3fv(ip.uCamPosLoc, 1, camPos, 0)
                GLES30.glUniform3fv(ip.uSunDirLoc, 1, sunDir, 0)
                GLES30.glUniform3f(ip.uSunColorLoc, sunR, sunG, sunB)
                GLES30.glUniform3f(ip.uAmbientSkyLoc, ambSkyR, ambSkyG, ambSkyB)
                GLES30.glUniform3f(ip.uAmbientGroundLoc, ambGndR, ambGndG, ambGndB)
                GLES30.glUniform3f(ip.uFogColorLoc, fogR, fogG, fogB)
                GLES30.glUniform1f(ip.uFogDensityLoc, 0.000115f)
                GLES30.glUniform1f(ip.uTimeLoc, timeSec)
                GLES30.glUniform1f(ip.uRainWetnessLoc, 0f)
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

                drawAllBatches(lib, includeColor = true)

                if (smokeBatch.count > 0) {
                    GLES30.glDisable(GLES30.GL_CULL_FACE)
                    GLES30.glEnable(GLES30.GL_BLEND)
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                    GLES30.glDepthMask(false)
                    smokeBatch.drawInstanced(lib.smokeQuad, true)
                    GLES30.glDepthMask(true)
                    GLES30.glDisable(GLES30.GL_BLEND)
                    GLES30.glEnable(GLES30.GL_CULL_FACE)
                }
            }
        }

        if (useHdr) {
            val nightBlend = if (isNight) 0.92f else (twilight * 0.25f)
            postProcess.endAndComposite(
                bloomStrength = if (isNight) 0.14f else 0.07f,
                sharpenStrength = 0.24f,
                exposure = if (isNight) 1.05f else 0.92f,
                nightFactor = nightBlend,
                aoStrength = 0f,
                clarityStrength = 0.04f,
                nearPlane = 6f,
                farPlane = 4400f
            )
        }
    }

    private fun drawAllBatches(lib: MedievalModelLibrary, includeColor: Boolean) {
        townBatch.drawInstanced(lib.campaignTown, includeColor)
        castleBatch.drawInstanced(lib.campaignCastle, includeColor)
        villageBatch.drawInstanced(lib.campaignVillage, includeColor)
        bridgeBatch.drawInstanced(lib.campaignBridge, includeColor)
        mountainBatch.drawInstanced(lib.campaignMountain, includeColor)
        bannerBatch.drawInstanced(lib.bannerFlag, includeColor)
        waypointBatch.drawInstanced(lib.rockBoulder, includeColor)
        dockBatch.drawInstanced(lib.propDock, includeColor)
        propCartBatch.drawInstanced(lib.propMarketCart, includeColor)

        GLES30.glDisable(GLES30.GL_CULL_FACE)
        oakBatch.drawInstanced(lib.treeOak, includeColor)
        pineBatch.drawInstanced(lib.treePine, includeColor)
        propShrubBatch.drawInstanced(lib.propShrub, includeColor)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun sortSkinnedCommandsByVao() {
        val n = skinnedCmdCount
        if (n <= 1) return
        if (skinnedSortIdx.size < n) {
            skinnedSortIdx = IntArray(n.coerceAtLeast(192))
        }
        for (i in 0 until n) skinnedSortIdx[i] = i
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
        sunR: Float,
        sunG: Float,
        sunB: Float,
        ambSkyR: Float,
        ambSkyG: Float,
        ambSkyB: Float,
        ambGndR: Float,
        ambGndG: Float,
        ambGndB: Float,
        fogR: Float,
        fogG: Float,
        fogB: Float,
        useHdr: Boolean,
        timeSec: Float
    ) {
        GLES30.glUseProgram(prog.programId)
        GLES30.glUniformMatrix4fv(prog.uVpLoc, 1, false, vpMat, 0)
        GLES30.glUniformMatrix4fv(prog.uLightVpLoc, 1, false, lightVpMat, 0)
        GLES30.glUniform3fv(prog.uCamPosLoc, 1, camPos, 0)
        GLES30.glUniform3fv(prog.uSunDirLoc, 1, sunDir, 0)
        GLES30.glUniform3f(prog.uSunColorLoc, sunR, sunG, sunB)
        GLES30.glUniform3f(prog.uAmbientSkyLoc, ambSkyR, ambSkyG, ambSkyB)
        GLES30.glUniform3f(prog.uAmbientGroundLoc, ambGndR, ambGndG, ambGndB)
        GLES30.glUniform3f(prog.uFogColorLoc, fogR, fogG, fogB)
        GLES30.glUniform1f(prog.uFogDensityLoc, 0.00026f)
        GLES30.glUniform1f(prog.uTimeLoc, timeSec)
        GLES30.glUniform1f(prog.uRainWetnessLoc, 0f)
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
            GLES30.glUniform4f(prog.uFxLoc, 0f, 0f, 0f, 0f)
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, m.indexCount, GLES30.GL_UNSIGNED_INT, 0)
        }
        if (boundVao != -1) GLES30.glBindVertexArray(0)
    }

    private fun acquireSkinnedCmd(): SkinnedDrawCmd {
        val idx = skinnedCmdCount++
        if (idx < skinnedCmds.size) return skinnedCmds[idx]
        return SkinnedDrawCmd().also { skinnedCmds.add(it) }
    }

    private fun considerPointLight(x: Float, y: Float, z: Float, radius: Float, r: Float, g: Float, b: Float, intensity: Float) {
        val dx = x - curFocusX
        val dz = z - curFocusZ
        val dSq = dx * dx + dz * dz
        if (dSq > 620f * 620f) return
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

    private fun populateInstances(snap: CampaignRenderSnapshot, timeSec: Float) {
        val camp = snap.campaign
        allBatches.forEach { it.clear() }
        skinnedCmdCount = 0
        ptLightCount = 0
        curFocusX = snap.cameraTargetX
        curFocusZ = snap.cameraTargetZ
        skinnedBank?.beginFrame(maxUploads = 3)

        for (i in mountainCoords.indices) {
            val (mx, mz, mh) = mountainCoords[i]
            val baseY = mountainHeights[i] - 6f
            if (!WorldMath.isSphereInFrustum(frustumPlanes, mx, baseY + mh * 0.5f, mz, mh * 1.6f)) continue
            mountainBatch.add(mx, baseY, mz, yawRad = mx * 0.05f, sx = mh * 0.96f, sy = mh * 1.05f, sz = mh * 0.92f)
        }

        for (br in CalradiaNavGraph.bridges) {
            val midX = (br.x1 + br.x2) * 0.5f
            val midZ = (br.y1 + br.y2) * 0.5f
            val dx = br.x2 - br.x1
            val dz = br.y2 - br.y1
            val len = hypot(dx, dz).coerceAtLeast(10f)
            if (!WorldMath.isSphereInFrustum(frustumPlanes, midX, 6f, midZ, len * 0.7f + 40f)) continue
            val yaw = -atan2(dz, dx)
            val segments = (len / 28f).toInt().coerceAtLeast(2)
            val segLen = len / segments
            for (k in 0 until segments) {
                val t = (k + 0.5f) / segments
                val bx = br.x1 + dx * t
                val bz = br.y1 + dz * t
                bridgeBatch.add(bx, 1.9f, bz, yawRad = yaw, sx = segLen * 1.05f, sy = 7.2f, sz = 17f)
            }
        }

        var tIdx = 0
        while (tIdx < treeCount) {
            val base = tIdx * 3
            val tx = treeCoords[base]
            val gy = treeCoords[base + 1]
            val tz = treeCoords[base + 2]
            val isPine = treeIsPine[tIdx]
            tIdx++
            if (!WorldMath.isSphereInFrustum(frustumPlanes, tx, gy + 8f, tz, 18f)) continue
            val sc = 2.65f + ((tx.toInt() xor tz.toInt()) and 3) * 0.18f
            val wind = tx * 0.04f + tz * 0.05f
            if (isPine) pineBatch.add(tx, gy, tz, yawRad = tx * 0.2f, sx = sc, sy = sc * 1.08f, sz = sc, windPhase = wind, alphaFlag = 1f)
            else oakBatch.add(tx, gy, tz, yawRad = tz * 0.2f, sx = sc, sy = sc, sz = sc, windPhase = wind, alphaFlag = 1f)
        }

        factionColorMap.clear()
        factionCultureMap.clear()
        for (f in camp.factions) {
            factionColorMap[f.id] = f.colorHex
            factionCultureMap[f.id] = f.culture
        }

        // Settlements (Fortified Walled Towns, Stone Castles, Villages + Harbor Docks & Trade Carts)
        for (s in camp.settlements) {
            val gy = WorldMath.cachedSettlementTerrainHeight(s.id, s.x, s.y)
            if (!WorldMath.isSphereInFrustum(frustumPlanes, s.x, gy + 16f, s.y, 70f)) continue
            val colHex = factionColorMap[s.factionId] ?: 0xFFB0A898L
            val fr = WorldMath.argbR(colHex) * 0.72f + 0.16f
            val fg = WorldMath.argbG(colHex) * 0.72f + 0.16f
            val fb = WorldMath.argbB(colHex) * 0.72f + 0.16f
            val nightGlow = when {
                camp.hourOfDay < 5.5f || camp.hourOfDay >= 20.0f -> 1.0f
                camp.hourOfDay < 7.5f -> ((7.5f - camp.hourOfDay) / 2.0f).coerceIn(0f, 1f)
                camp.hourOfDay > 17.5f -> ((camp.hourOfDay - 17.5f) / 2.5f).coerceIn(0f, 1f)
                else -> 0.0f
            }
            when (s.type) {
                SettlementType.TOWN -> {
                    val sc = 25.5f
                    val yaw = (s.x * 0.05f) % 6.28f
                    townBatch.add(s.x, gy - 0.5f, s.y, yawRad = yaw, sx = sc, sy = sc * 0.92f, sz = sc, tintR = fr, tintG = fg, tintB = fb, tintBlend = 0.14f)
                    smokeBatch.add(s.x, gy + 0.35f, s.y, yawRad = yaw, sx = 54f, sy = 1f, sz = 54f, rimGlow = -1.0f, alphaFlag = 0.42f)
                    addCampaignSmoke(s.x + 8f, gy + 16f, s.y - 6f, timeSec + s.x * 0.02f, scale = 9.5f, nightGlow = nightGlow)
                    if (nightGlow > 0.05f) {
                        val pulse = 0.85f + 0.15f * sin(timeSec * 3.8f + s.x)
                        smokeBatch.add(s.x + cos(yaw) * 14f, gy + 9.5f, s.y + sin(yaw) * 14f, yawRad = 0f, sx = 18f * pulse, sy = 18f * pulse, sz = 18f * pulse, tintR = 1.0f, tintG = 0.68f, tintB = 0.24f, tintBlend = 1f, rimGlow = 2.1f * nightGlow, windPhase = 6f, alphaFlag = 0.24f)
                        smokeBatch.add(s.x - cos(yaw) * 12f, gy + 12f, s.y - sin(yaw) * 12f, yawRad = 0f, sx = 14f * pulse, sy = 14f * pulse, sz = 14f * pulse, tintR = 1.0f, tintG = 0.62f, tintB = 0.20f, tintBlend = 1f, rimGlow = 1.8f * nightGlow, windPhase = 6f, alphaFlag = 0.30f)
                        // Soft flickering warm hearth glow pool washing across the town square
                        smokeBatch.add(s.x, gy + 0.52f, s.y, yawRad = 0f, sx = 46f * pulse, sy = 1f, sz = 46f * pulse, tintR = 1.0f, tintG = 0.62f, tintB = 0.20f, tintBlend = 1f, rimGlow = -4.0f, windPhase = 3f, alphaFlag = 0.42f * nightGlow)
                        considerPointLight(s.x, gy + 14f, s.y, 140f, 1.0f, 0.58f, 0.20f, 1.35f * nightGlow * pulse)
                    }
                    propCartBatch.add(s.x + cos(yaw + 0.8f) * 30f, gy, s.y + sin(yaw + 0.8f) * 30f, yawRad = yaw + 0.4f, sx = 3.1f, sy = 3.1f, sz = 3.1f)
                    propShrubBatch.add(s.x + cos(yaw - 0.9f) * 29f, gy - 0.1f, s.y + sin(yaw - 0.9f) * 29f, yawRad = yaw, sx = 3.0f, sy = 2.7f, sz = 3.0f, windPhase = s.x * 0.04f)
                    propShrubBatch.add(s.x + cos(yaw + 2.4f) * 31f, gy - 0.1f, s.y + sin(yaw + 2.4f) * 31f, yawRad = yaw + 1.2f, sx = 2.6f, sy = 2.4f, sz = 2.6f, windPhase = s.y * 0.04f)
                    // Coastal harbor pier if town borders open water
                    for (dir in 0 until 8) {
                        val a = dir * (PI.toFloat() / 4f)
                        val wx = s.x + cos(a) * 38f
                        val wz = s.y + sin(a) * 38f
                        if (WorldMath.campaignGroundBedHeight(wx, wz) <= 0.35f) {
                            dockBatch.add(wx, 0.8f, wz, yawRad = -a, sx = 3.2f, sy = 2.6f, sz = 3.0f)
                            if (nightGlow > 0.05f) {
                                val shimmer = 0.82f + 0.18f * sin(timeSec * 4.6f + wx)
                                smokeBatch.add(wx, 4.4f, wz, yawRad = 0f, sx = 10.5f * shimmer, sy = 10.5f * shimmer, sz = 10.5f * shimmer, tintR = 1.0f, tintG = 0.72f, tintB = 0.30f, tintBlend = 1f, rimGlow = 2.3f * nightGlow, windPhase = 6f, alphaFlag = 0.22f)
                                // Soft shimmering lantern reflection pool on the harbor water below the pier
                                smokeBatch.add(wx, 0.52f, wz, yawRad = 0f, sx = 24f * shimmer, sy = 1f, sz = 24f * shimmer, tintR = 1.0f, tintG = 0.64f, tintB = 0.22f, tintBlend = 1f, rimGlow = -4.0f, windPhase = 3f, alphaFlag = 0.48f * nightGlow)
                                considerPointLight(wx, 5.2f, wz, 82f, 1.0f, 0.62f, 0.24f, 0.95f * nightGlow * shimmer)
                            }
                            break
                        }
                    }
                    if (snap.showTerritoryOverlay) {
                        bannerBatch.add(s.x, gy + 66f, s.y, yawRad = sin(timeSec * 1.8f + s.x) * 0.14f, sx = 8.4f, sy = 8.4f, sz = 8.4f, tintR = fr, tintG = fg, tintB = fb, tintBlend = 0.90f, windPhase = -1f - (kotlin.math.abs(s.x * 0.05f) % 6.28f))
                    }
                }
                SettlementType.CASTLE -> {
                    val sc = 18.8f
                    val yaw = (s.y * 0.05f) % 6.28f
                    castleBatch.add(s.x, gy - 0.4f, s.y, yawRad = yaw, sx = sc, sy = sc * 0.95f, sz = sc, tintR = fr, tintG = fg, tintB = fb, tintBlend = 0.14f)
                    smokeBatch.add(s.x, gy + 0.35f, s.y, yawRad = yaw, sx = 40f, sy = 1f, sz = 40f, rimGlow = -1.0f, alphaFlag = 0.42f)
                    addCampaignSmoke(s.x - 5f, gy + 15f, s.y + 4f, timeSec + s.y * 0.03f, scale = 7.8f, nightGlow = nightGlow)
                    if (nightGlow > 0.05f) {
                        val pulse = 0.86f + 0.14f * sin(timeSec * 4.2f + s.y)
                        smokeBatch.add(s.x, gy + 13f, s.y, yawRad = 0f, sx = 16f * pulse, sy = 16f * pulse, sz = 16f * pulse, tintR = 1.0f, tintG = 0.60f, tintB = 0.22f, tintBlend = 1f, rimGlow = 2.0f * nightGlow, windPhase = 6f, alphaFlag = 0.26f)
                        smokeBatch.add(s.x, gy + 0.50f, s.y, yawRad = 0f, sx = 34f * pulse, sy = 1f, sz = 34f * pulse, tintR = 1.0f, tintG = 0.60f, tintB = 0.20f, tintBlend = 1f, rimGlow = -4.0f, windPhase = 3f, alphaFlag = 0.38f * nightGlow)
                        considerPointLight(s.x, gy + 12f, s.y, 110f, 1.0f, 0.54f, 0.18f, 1.15f * nightGlow * pulse)
                    }
                    propShrubBatch.add(s.x + cos(yaw + 1.1f) * 23f, gy - 0.1f, s.y + sin(yaw + 1.1f) * 23f, yawRad = yaw, sx = 2.8f, sy = 2.5f, sz = 2.8f, windPhase = s.y * 0.04f)
                    if (snap.showTerritoryOverlay) {
                        bannerBatch.add(s.x, gy + 48f, s.y, yawRad = sin(timeSec * 1.8f + s.y) * 0.14f, sx = 6.8f, sy = 6.8f, sz = 6.8f, tintR = fr, tintG = fg, tintB = fb, tintBlend = 0.90f, windPhase = -1f - (kotlin.math.abs(s.y * 0.05f) % 6.28f))
                    }
                }
                SettlementType.VILLAGE -> {
                    val sc = 13.2f
                    val yaw = (s.x * 0.08f) % 6.28f
                    villageBatch.add(s.x, gy - 0.2f, s.y, yawRad = yaw, sx = sc, sy = sc, sz = sc)
                    smokeBatch.add(s.x, gy + 0.32f, s.y, yawRad = yaw, sx = 28f, sy = 1f, sz = 28f, rimGlow = -1.0f, alphaFlag = 0.38f)
                    addCampaignSmoke(s.x + 3f, gy + 7f, s.y - 2f, timeSec + s.x * 0.05f, scale = 5.4f, nightGlow = nightGlow)
                    if (nightGlow > 0.05f) {
                        val pulse = 0.86f + 0.14f * sin(timeSec * 3.4f + s.x)
                        smokeBatch.add(s.x, gy + 5.2f, s.y, yawRad = 0f, sx = 10.5f * pulse, sy = 10.5f * pulse, sz = 10.5f * pulse, tintR = 1.0f, tintG = 0.66f, tintB = 0.24f, tintBlend = 1f, rimGlow = 1.7f * nightGlow, windPhase = 6f, alphaFlag = 0.28f)
                        smokeBatch.add(s.x, gy + 0.46f, s.y, yawRad = 0f, sx = 24f * pulse, sy = 1f, sz = 24f * pulse, tintR = 1.0f, tintG = 0.62f, tintB = 0.22f, tintBlend = 1f, rimGlow = -4.0f, windPhase = 3f, alphaFlag = 0.36f * nightGlow)
                        considerPointLight(s.x, gy + 7.5f, s.y, 76f, 1.0f, 0.58f, 0.20f, 0.82f * nightGlow * pulse)
                    }
                    propShrubBatch.add(s.x - 15f, gy - 0.1f, s.y + 13f, yawRad = yaw, sx = 2.6f, sy = 2.4f, sz = 2.6f, windPhase = s.x * 0.05f)
                    propShrubBatch.add(s.x + 14f, gy - 0.1f, s.y - 12f, yawRad = yaw + 1.6f, sx = 2.4f, sy = 2.2f, sz = 2.4f, windPhase = s.y * 0.05f)
                }
            }
        }

        // Rival Parties & Caravans (Rigged Equine + Mounted Noble/Scout GLBs)
        for (p in camp.worldParties) {
            if (p.defeatedUntilDay > camp.day || p.totalHealthy <= 0) continue
            val gy = WorldMath.campaignTerrainHeight(p.x, p.y)
            if (!WorldMath.isSphereInFrustum(frustumPlanes, p.x, gy + 10f, p.y, 44f)) continue
            val colHex = p.factionId?.let { factionColorMap[it] } ?: when (p.type) {
                WorldPartyType.BANDIT -> 0xFF8A3832L
                WorldPartyType.CARAVAN -> 0xFFC89B4BL
                else -> 0xFF7B8E9EL
            }
            val partyCulture = p.factionId?.let { factionCultureMap[it] }
            val fr = WorldMath.argbR(colHex) * 0.72f + 0.16f
            val fg = WorldMath.argbG(colHex) * 0.72f + 0.16f
            val fb = WorldMath.argbB(colHex) * 0.72f + 0.16f
            val nextWp = p.routeWaypoints.firstOrNull()
            val aimX = nextWp?.x ?: p.targetX
            val aimY = nextWp?.y ?: p.targetY
            val moving = hypot(aimX - p.x, aimY - p.y) > 4f && !camp.isPaused
            val heading = if (hypot(aimX - p.x, aimY - p.y) > 1f) atan2(aimY - p.y, aimX - p.x) else 0f
            val isLord = p.type == WorldPartyType.COMMANDER || p.type == WorldPartyType.LORD
            val pScale = if (isLord) 6.6f else 5.6f
            addCampaignWarbandRider(
                x = p.x, gy = gy, z = p.y,
                headingRad = heading, scale = pScale,
                tr = fr, tg = fg, tb = fb,
                culture = partyCulture,
                isLord = isLord, isMoving = moving, timeSec = timeSec,
                horseSeed = p.id.hashCode(),
                hintName = p.id
            )
            if (moving) {
                val puff = (timeSec * 2.2f + (p.id.hashCode() and 0xFF) * 0.05f) % 1.0f
                val bx = p.x - cos(heading) * (8f + puff * 10f)
                val bz = p.y - sin(heading) * (8f + puff * 10f)
                smokeBatch.add(bx, gy + 1.2f + puff * 2.6f, bz, yawRad = heading + puff, sx = 5.5f + puff * 4.5f, sy = 4.0f + puff * 3.0f, sz = 5.5f + puff * 4.5f, tintR = 0.78f, tintG = 0.70f, tintB = 0.54f, tintBlend = 1f, alphaFlag = 0.55f + puff * 0.42f)
            }
            if (isLord && snap.showTerritoryOverlay) {
                val fx = cos(heading); val fz = sin(heading)
                val rx = -fz; val rz = fx
                bannerBatch.add(
                    p.x - fx * (0.24f * pScale) - rx * (0.22f * pScale),
                    gy + 1.28f * pScale,
                    p.y - fz * (0.24f * pScale) - rz * (0.22f * pScale),
                    yawRad = -heading,
                    sx = pScale * 0.65f, sy = pScale * 0.72f, sz = pScale * 0.65f,
                    tintR = fr, tintG = fg, tintB = fb, tintBlend = 0.88f,
                    windPhase = -1f - (((p.id.hashCode() and 0xFF) * 0.025f) % 6.28f)
                )
            }
        }

        // Player Warband Hero & Escorts
        val px = camp.playerX
        val pz = camp.playerY
        val pgy = WorldMath.campaignTerrainHeight(px, pz)
        val pr = WorldMath.argbR(camp.hero.bannerColorHex) * 0.72f + 0.16f
        val pg = WorldMath.argbG(camp.hero.bannerColorHex) * 0.72f + 0.16f
        val pb = WorldMath.argbB(camp.hero.bannerColorHex) * 0.72f + 0.16f
        val isPlayerMarching = !camp.isPaused && camp.waitingInSettlementId == null &&
            hypot(camp.targetX - px, camp.targetY - pz) > 8f
        val playerScale = 7.4f
        val playerCulture = camp.hero.culture

        addCampaignWarbandRider(
            x = px, gy = pgy, z = pz,
            headingRad = snap.playerHeadingRad, scale = playerScale,
            tr = pr, tg = pg, tb = pb,
            culture = playerCulture,
            isLord = true, isMoving = isPlayerMarching, timeSec = timeSec,
            horseSeed = 99,
            hintName = camp.hero.name
        )
        if (isPlayerMarching) {
            val puff = (timeSec * 2.5f) % 1.0f
            val tx = px - cos(snap.playerHeadingRad) * (10f + puff * 12f)
            val tz = pz - sin(snap.playerHeadingRad) * (10f + puff * 12f)
            smokeBatch.add(tx, pgy + 1.5f + puff * 3.0f, tz, yawRad = snap.playerHeadingRad + puff, sx = 7.0f + puff * 5.0f, sy = 5.0f + puff * 3.2f, sz = 7.0f + puff * 5.0f, tintR = 0.82f, tintG = 0.72f, tintB = 0.56f, tintBlend = 1f, alphaFlag = 0.52f + puff * 0.44f)
        }
        run {
            val fx = cos(snap.playerHeadingRad); val fz = sin(snap.playerHeadingRad)
            val rx = -fz; val rz = fx
            bannerBatch.add(
                px - fx * (0.24f * playerScale) - rx * (0.22f * playerScale),
                pgy + 1.28f * playerScale,
                pz - fz * (0.24f * playerScale) - rz * (0.22f * playerScale),
                yawRad = -snap.playerHeadingRad,
                sx = playerScale * 0.68f, sy = playerScale * 0.75f, sz = playerScale * 0.68f,
                tintR = pr, tintG = pg, tintB = pb, tintBlend = 0.88f,
                windPhase = -1.7f
            )
        }

        val escortTotal = (camp.playerTroops.sumOf { it.healthyCount } / 8).coerceIn(1, 5)
        val bx = -cos(snap.playerHeadingRad)
        val bz = -sin(snap.playerHeadingRad)
        val sx = -bz
        val sz = bx
        for (i in 0 until escortTotal) {
            val rank = (i / 2) + 1
            val lat = if (i % 2 == 0) -1f else 1f
            val ex = px + bx * (18f + rank * 15f) + sx * (lat * 11.5f)
            val ez = pz + bz * (18f + rank * 15f) + sz * (lat * 11.5f)
            val ey = WorldMath.campaignTerrainHeight(ex, ez)
            addCampaignWarbandRider(
                x = ex, gy = ey, z = ez,
                headingRad = snap.playerHeadingRad, scale = 5.2f,
                tr = pr, tg = pg, tb = pb,
                culture = playerCulture,
                isLord = false, isMoving = isPlayerMarching, timeSec = timeSec,
                horseSeed = i + 3
            )
        }

        if (camp.targetWaypoints.isNotEmpty() || hypot(camp.targetX - px, camp.targetY - pz) > 16f) {
            val tx = camp.targetWaypoints.lastOrNull()?.x ?: camp.targetX
            val tz = camp.targetWaypoints.lastOrNull()?.y ?: camp.targetY
            val ty = WorldMath.campaignTerrainHeight(tx, tz)
            bannerBatch.add(tx, ty, tz, yawRad = timeSec * 1.4f, sx = 3.0f, sy = 3.4f, sz = 3.0f, tintR = 0.90f, tintG = 0.76f, tintB = 0.30f, tintBlend = 0.92f, windPhase = -2.9f)
        }

        // Drifting golden sunlit motes & soft high-altitude valley cloud wisps around the camera focus
        val isNightCamp = camp.hourOfDay < 5f || camp.hourOfDay >= 20.5f
        for (mIdx in 0 until 24) {
            val seed = mIdx * 2.39996f
            val drift = timeSec * 0.14f + seed
            val mx = snap.cameraTargetX + sin(seed * 5.7f) * 290f + sin(drift * 0.6f) * 32f
            val mz = snap.cameraTargetZ + cos(seed * 8.3f) * 290f + cos(drift * 0.45f) * 28f
            val mgy = WorldMath.campaignTerrainHeight(mx, mz)
            val my = mgy + 16f + ((timeSec * 0.08f + mIdx * 0.21f) % 1f) * 58f
            if (!WorldMath.isSphereInFrustum(frustumPlanes, mx, my, mz, 18f)) continue
            val mScale = 3.4f + (mIdx % 3) * 1.4f
            smokeBatch.add(
                mx, my, mz,
                yawRad = drift,
                sx = mScale, sy = mScale, sz = mScale,
                tintR = if (isNightCamp) 0.74f else 1.0f,
                tintG = if (isNightCamp) 0.84f else 0.90f,
                tintB = if (isNightCamp) 1.0f else 0.64f,
                tintBlend = 1f,
                rimGlow = if (isNightCamp) 0.45f else 0.28f,
                windPhase = seed,
                alphaFlag = 0.60f + 0.28f * sin(drift * 1.9f)
            )
        }
        for (cIdx in 0 until 10) {
            val seed = cIdx * 3.17f
            val cx = snap.cameraTargetX + sin(seed * 4.3f) * 420f + ((timeSec * 6.5f + cIdx * 90f) % 680f) - 340f
            val cz = snap.cameraTargetZ + cos(seed * 6.1f) * 380f
            val cy = 112f + (cIdx % 3) * 26f
            if (!WorldMath.isSphereInFrustum(frustumPlanes, cx, cy, cz, 90f)) continue
            val cScale = 64f + (cIdx % 3) * 22f
            smokeBatch.add(
                cx, cy, cz,
                yawRad = seed + timeSec * 0.02f,
                sx = cScale * 1.35f, sy = cScale * 0.48f, sz = cScale,
                tintR = if (isNightCamp) 0.34f else 0.98f,
                tintG = if (isNightCamp) 0.40f else 0.95f,
                tintB = if (isNightCamp) 0.56f else 0.89f,
                tintBlend = 1f,
                windPhase = seed,
                alphaFlag = 0.84f
            )
        }

        sortSkinnedCommandsByVao()
    }

    private fun addCampaignWarbandRider(
        x: Float, gy: Float, z: Float,
        headingRad: Float, scale: Float,
        tr: Float, tg: Float, tb: Float,
        culture: CultureId?,
        isLord: Boolean, isMoving: Boolean, timeSec: Float,
        horseSeed: Int,
        hintName: String = ""
    ) {
        val skBank = skinnedBank ?: return
        val modelYaw = -headingRad
        val humanoidYaw = modelYaw + PI.toFloat() * 0.5f
        val seedTime = (abs(horseSeed) and 0xFF) * 0.13f
        val phase = timeSec * 8.5f + seedTime
        val bob = if (isMoving) abs(sin(phase)) * 0.08f * scale else 0f
        val hy = gy + bob - 0.105f * scale
        val gallopRoll = if (isMoving) sin(phase) * 0.045f else 0f

        val horsePath = IroncrownAssetCatalog.resolveHorseGlbPath(culture, horseSeed, if (isLord) 6 else 4)
        val horseGpu = skBank.getOrLoad(
            assetPath = horsePath,
            allowSyncParse = false,
            fallbackAssetPath = "ironcrown/horses/warhorse_bay.glb"
        )
        if (horseGpu != null) {
            val hCmd = acquireSkinnedCmd()
            hCmd.mesh = horseGpu
            WorldMath.setModelMatrix(hCmd.modelMat, 0, x, hy, z, yawRad = modelYaw, pitchRad = 0f, rollRad = gallopRoll, sx = scale, sy = scale, sz = scale)
            GlbAssetLoader.evaluateJointMatrices(
                model = horseGpu.model,
                clipName = if (isMoving) "gallop" else "idle",
                timeSec = timeSec + seedTime,
                loop = true,
                scratchLocal = scratchJointLocal,
                scratchWorld = scratchJointWorld,
                outSkinMats = hCmd.jointMats,
                playbackRate = if (isMoving) 1.25f else 0.85f
            )
            hCmd.tintR = tr; hCmd.tintG = tg; hCmd.tintB = tb; hCmd.tintA = if (isLord) 0.25f else 0.15f
        }
        // Soft grounded contact shadow + warm trailing hoof dust behind marching armies & caravans
        smokeBatch.add(x, gy + 0.30f, z, yawRad = modelYaw, sx = scale * 1.65f, sy = 1f, sz = scale * 1.15f, rimGlow = -1.0f, alphaFlag = 0.44f)
        if (isMoving) {
            val puff = (timeSec * 2.2f + seedTime) % 1.0f
            val bx = -cos(headingRad) * (0.95f * scale + puff * 6.5f)
            val bz = -sin(headingRad) * (0.95f * scale + puff * 6.5f)
            smokeBatch.add(
                x + bx, gy + 0.8f + puff * 2.8f, z + bz,
                yawRad = modelYaw + puff,
                sx = 3.2f + puff * 3.8f, sy = 2.4f + puff * 2.6f, sz = 3.2f + puff * 3.8f,
                tintR = 0.72f, tintG = 0.64f, tintB = 0.50f, tintBlend = 1f,
                windPhase = seedTime,
                alphaFlag = 0.55f + puff * 0.45f
            )
        }

        val charPath = IroncrownAssetCatalog.resolveCharacterGlbPath(
            culture = culture,
            formation = TroopFormation.CAVALRY,
            tier = if (isLord) 6 else 4,
            isHero = isLord,
            isCommanderLord = isLord,
            weaponKind = WeaponKind.ONE_HANDED,
            unitIdOrName = hintName
        )
        val fallbackChar = "ironcrown/characters/${IroncrownAssetCatalog.resolveCultureSlug(culture, hintName)}_heavy_infantry.glb"
        val charGpu = skBank.getOrLoad(
            assetPath = charPath,
            allowSyncParse = false,
            fallbackAssetPath = fallbackChar
        ) ?: return
        val rCmd = acquireSkinnedCmd()
        rCmd.mesh = charGpu
        WorldMath.localToWorldOut(x, hy, z, modelYaw, 0f, gallopRoll, scale, -0.06f, 0.42f, 0f, tmpA)
        WorldMath.setModelMatrix(
            rCmd.modelMat, 0,
            tmpA[0], tmpA[1], tmpA[2],
            yawRad = humanoidYaw, pitchRad = gallopRoll * 0.45f, rollRad = 0f,
            sx = scale, sy = scale, sz = scale
        )
        GlbAssetLoader.evaluateJointMatrices(
            model = charGpu.model,
            clipName = "mount",
            timeSec = timeSec + seedTime,
            loop = true,
            scratchLocal = scratchJointLocal,
            scratchWorld = scratchJointWorld,
            outSkinMats = rCmd.jointMats,
            mountedRider = true,
            gallopRollRad = gallopRoll
        )
        rCmd.tintR = tr; rCmd.tintG = tg; rCmd.tintB = tb; rCmd.tintA = if (isLord) 0.42f else 0.28f
    }

    private fun addCampaignSmoke(x: Float, baseY: Float, z: Float, timeSec: Float, scale: Float, nightGlow: Float = 0f) {
        for (p in 0 until 3) {
            val cycle = (timeSec * 0.20f + p * 0.333f) % 1.0f
            val py = baseY + cycle * scale * 2.6f
            val px = x + sin(timeSec * 0.6f + p) * scale * 0.24f + cycle * scale * 0.7f
            val pz = z + cos(timeSec * 0.45f + p) * scale * 0.16f
            val s = scale * (0.48f + cycle * 1.1f)
            val emberMix = if (p == 0) nightGlow * 0.65f else nightGlow * 0.18f
            smokeBatch.add(
                px, py, pz,
                yawRad = timeSec * 0.12f + p,
                sx = s, sy = s, sz = s,
                tintR = 0.76f + emberMix * 0.24f,
                tintG = 0.76f - emberMix * 0.18f,
                tintB = 0.80f - emberMix * 0.56f,
                tintBlend = 1f,
                rimGlow = emberMix * 1.2f,
                windPhase = p * 1.1f,
                alphaFlag = 0.38f + cycle * 0.62f
            )
        }
    }

    private fun uploadCachedCampaignTerrain() {
        val cached = getOrBuildTerrainData()
        cached.mountainHeights.copyInto(mountainHeights)
        cached.treeCoords.copyInto(treeCoords)
        cached.treeIsPine.copyInto(treeIsPine)
        treeCount = cached.treeCount

        val vao = IntArray(1)
        GLES30.glGenVertexArrays(1, vao, 0)
        terrainVao = vao[0]
        terrainVbo = MedievalShaders.uploadStaticFloatBuffer(cached.verts).first
        val (ibo, ic) = MedievalShaders.uploadStaticIndexBuffer(cached.indices)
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
    }

    companion object {
        private class CachedTerrainData(
            val verts: FloatArray,
            val indices: IntArray,
            val mountainHeights: FloatArray,
            val treeCoords: FloatArray,
            val treeIsPine: BooleanArray,
            val treeCount: Int
        )

        private val terrainLock = Any()

        @Volatile
        private var cachedTerrainData: CachedTerrainData? = null

        private val mountainCoordsStatic = listOf(
            Triple(860f, 415f, 54f), Triple(1050f, 370f, 64f), Triple(1240f, 375f, 56f),
            Triple(1530f, 395f, 60f), Triple(1980f, 380f, 58f), Triple(2290f, 440f, 52f),
            Triple(2570f, 360f, 58f), Triple(875f, 695f, 48f), Triple(895f, 875f, 44f),
            Triple(945f, 1045f, 46f), Triple(1390f, 690f, 52f), Triple(1380f, 855f, 46f),
            Triple(1295f, 1020f, 44f), Triple(2475f, 665f, 50f), Triple(2495f, 825f, 48f),
            Triple(2505f, 1035f, 48f), Triple(2610f, 1225f, 52f), Triple(1330f, 1980f, 44f),
            Triple(1670f, 2110f, 48f), Triple(2060f, 1965f, 46f), Triple(2490f, 1995f, 48f),
            Triple(2820f, 1795f, 50f),
            // Secondary flanking massif peaks for continuous alpine silhouettes
            Triple(955f, 392f, 46f), Triple(1145f, 368f, 50f), Triple(1385f, 382f, 49f),
            Triple(1755f, 386f, 52f), Triple(2135f, 408f, 47f), Triple(2430f, 398f, 46f),
            Triple(885f, 785f, 40f), Triple(1385f, 772f, 43f), Triple(2485f, 745f, 44f),
            Triple(1865f, 2045f, 42f)
        )

        private val forestClustersStatic = listOf(
            595f to 530f, 650f to 620f, 745f to 560f, 930f to 545f,
            995f to 630f, 1095f to 575f, 1280f to 670f, 1140f to 895f,
            1005f to 810f, 1330f to 495f, 1620f to 360f, 1900f to 325f,
            2280f to 370f, 770f to 1120f, 610f to 1010f,
            480f to 680f, 720f to 960f, 1540f to 760f, 1780f to 430f, 2080f to 410f,
            1180f to 440f, 1460f to 520f, 1720f to 620f, 1890f to 740f,
            2150f to 640f, 2380f to 760f, 1640f to 980f, 1960f to 1090f,
            840f to 1290f, 1160f to 1240f, 2240f to 1260f, 1480f to 1320f
        )

        fun prewarm() {
            WorldMath.prewarmCampaignTerrain()
            getOrBuildTerrainData()
        }

        private fun getOrBuildTerrainData(): CachedTerrainData {
            cachedTerrainData?.let { return it }
            synchronized(terrainLock) {
                cachedTerrainData?.let { return it }
                val w = WorldCatalog.MAP_WIDTH
                val h = WorldCatalog.MAP_HEIGHT
                val cols = 256
                val rows = 176
                val dx = w / cols
                val dz = h / rows

                val verts = FloatArray((cols + 1) * (rows + 1) * 13)
                val indices = IntArray(cols * rows * 6)
                val hs = FloatArray((cols + 1) * (rows + 1))

                for (iz in 0..rows) {
                    val z = iz * dz
                    for (ix in 0..cols) {
                        val x = ix * dx
                        hs[iz * (cols + 1) + ix] = WorldMath.campaignGroundBedHeight(x, z)
                    }
                }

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

                        var r = 0.62f; var g = 0.72f; var b = 0.44f
                        var wGrass = 0.86f
                        var wSoil = 0.14f
                        var wRock = 0.0f
                        var wSnowSand = 0.0f

                        val minNeighbor = min(min(hL, hR), min(hD, hU))

                        if (y <= 0.25f) {
                            wGrass = 0.0f; wSoil = 0.35f; wRock = 0.65f
                            r = 0.14f; g = 0.36f; b = 0.52f
                        } else {
                            // Smooth steppe golden meadow tint on the eastern plains
                            val eastSteppe = ((x - 2350f) / 380f).coerceIn(0f, 1f) * ((1480f - z) / 320f).coerceIn(0f, 1f)
                            if (eastSteppe > 0f) {
                                wSoil = wSoil + eastSteppe * 0.24f
                                wGrass = (1f - wSoil).coerceAtLeast(0.1f)
                                r = r + eastSteppe * 0.14f
                                g = g + eastSteppe * 0.02f
                                b = b - eastSteppe * 0.04f
                            }

                            // Smooth southern desert / warm sand blend
                            val southDesert = ((z - 1440f) / 280f).coerceIn(0f, 1f)
                            if (southDesert > 0f) {
                                val d = southDesert * southDesert * (3f - 2f * southDesert)
                                wGrass *= (1f - d * 0.90f)
                                wSoil = wSoil * (1f - d) + d * 0.38f
                                wSnowSand = wSnowSand * (1f - d) + d * 0.52f
                                wRock = wRock * (1f - d) + d * 0.10f
                                r = r * (1f - d) + 0.84f * d
                                g = g * (1f - d) + 0.70f * d
                                b = b * (1f - d) + 0.44f * d
                            }

                            // Smooth highland rock & alpine scree blend by elevation
                            val rockSlope = ((y - 11f) / 14f).coerceIn(0f, 1f)
                            if (rockSlope > 0f) {
                                val rs = rockSlope * rockSlope * (3f - 2f * rockSlope)
                                wRock = (wRock + rs * 0.78f).coerceAtMost(0.92f)
                                wGrass *= (1f - rs * 0.82f)
                                wSoil *= (1f - rs * 0.45f)
                                r = r * (1f - rs) + 0.68f * rs
                                g = g * (1f - rs) + 0.66f * rs
                                b = b * (1f - rs) + 0.62f * rs
                            }

                            // Smooth northern alpine snowline blend
                            val northSnow = ((470f - z) / 150f).coerceIn(0f, 1f) *
                                (((x - 560f) / 180f).coerceIn(0f, 1f)) *
                                (((2680f - x) / 180f).coerceIn(0f, 1f))
                            if (northSnow > 0f) {
                                val sn = northSnow * northSnow * (3f - 2f * northSnow)
                                wSnowSand = (wSnowSand + sn * 0.78f).coerceAtMost(0.86f)
                                wRock = wRock * (1f - sn * 0.35f) + sn * 0.18f
                                wGrass *= (1f - sn * 0.92f)
                                wSoil *= (1f - sn * 0.85f)
                                r = r * (1f - sn) + 0.88f * sn
                                g = g * (1f - sn) + 0.91f * sn
                                b = b * (1f - sn) + 0.96f * sn
                            }

                            // Smooth shoreline sandy/pebble beach band right along the water
                            if (minNeighbor <= 0.25f) {
                                val shore = ((1.8f - y) / 1.6f).coerceIn(0.35f, 1f)
                                wGrass *= (1f - shore * 0.88f)
                                wSoil = wSoil * (1f - shore) + shore * 0.56f
                                wRock = wRock * (1f - shore) + shore * 0.18f
                                wSnowSand = wSnowSand * (1f - shore) + shore * 0.26f
                                r = r * (1f - shore) + 0.76f * shore
                                g = g * (1f - shore) + 0.68f * shore
                                b = b * (1f - shore) + 0.50f * shore
                            }

                            // Softly feathered 3-band ochre dirt & pebble road network
                            val roadAmt = when {
                                CalradiaNavGraph.isPointNearRoad(x, z, 13f) -> 0.92f
                                CalradiaNavGraph.isPointNearRoad(x, z, 24f) -> 0.64f
                                CalradiaNavGraph.isPointNearRoad(x, z, 36f) -> 0.30f
                                else -> 0f
                            }
                            if (roadAmt > 0f) {
                                wSoil = wSoil * (1f - roadAmt) + roadAmt * 0.94f
                                wGrass *= (1f - roadAmt * 0.92f)
                                wRock *= (1f - roadAmt * 0.80f)
                                wSnowSand *= (1f - roadAmt * 0.75f)
                                r = r * (1f - roadAmt) + 0.72f * roadAmt
                                g = g * (1f - roadAmt) + 0.60f * roadAmt
                                b = b * (1f - roadAmt) + 0.44f * roadAmt
                            }

                            val wSum = (wGrass + wSoil + wRock + wSnowSand).coerceAtLeast(1e-4f)
                            wGrass /= wSum; wSoil /= wSum; wRock /= wSum; wSnowSand /= wSum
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

                val mHeights = FloatArray(mountainCoordsStatic.size) { i ->
                    val (mx, mz, _) = mountainCoordsStatic[i]
                    WorldMath.campaignTerrainHeight(mx, mz)
                }
                val tCoords = FloatArray(960 * 3)
                val tPine = BooleanArray(960)
                var tCount = 0
                val rng = Random(1337)
                for ((fx, fz) in forestClustersStatic) {
                    for (i in 0 until 32) {
                        val ang = rng.nextFloat() * 6.283f
                        val dist = 12f + rng.nextFloat() * 78f
                        val tx = fx + cos(ang) * dist
                        val tz = fz + sin(ang) * dist
                        if (CalradiaNavGraph.isWalkableLand(tx, tz) &&
                            !CalradiaNavGraph.isPointNearRoad(tx, tz, 30f)
                        ) {
                            val bedH = WorldMath.campaignGroundBedHeight(tx, tz)
                            if (bedH > 0.8f && tCount < tPine.size) {
                                val isPine = tz < 560f || rng.nextFloat() < 0.35f
                                val base = tCount * 3
                                tCoords[base] = tx
                                tCoords[base + 1] = bedH - 0.3f
                                tCoords[base + 2] = tz
                                tPine[tCount] = isPine
                                tCount++
                            }
                        }
                    }
                }

                val result = CachedTerrainData(verts, indices, mHeights, tCoords, tPine, tCount)
                cachedTerrainData = result
                return result
            }
        }
    }
}

class CalradiaGLSurfaceView(context: Context) : EglTextureView(context) {
    val renderer = CampaignMap3DRenderer(context.applicationContext)

    init {
        setRenderer(renderer, onReleaseGl = { renderer.releaseGlResources() })
    }

    fun updatePowerState(paused: Boolean, targetX: Float, targetZ: Float, zoom: Float, yawRad: Float) {
        setTargetFrameIntervalMs(33L)
    }
}
