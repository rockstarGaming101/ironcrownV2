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
        Triple(2820f, 1795f, 50f)
    )

    private val mountainHeights = FloatArray(mountainCoords.size)
    private val treeCoords = FloatArray(480 * 3)
    private val treeIsPine = BooleanArray(480)
    private var treeCount = 0
    private val factionColorMap = HashMap<String, Long>(16)
    private val factionCultureMap = HashMap<String, CultureId>(16)

    private val townBatch = InstanceBatch(32)
    private val castleBatch = InstanceBatch(32)
    private val villageBatch = InstanceBatch(64)
    private val bridgeBatch = InstanceBatch(64)
    private val mountainBatch = InstanceBatch(32)
    private val oakBatch = InstanceBatch(320)
    private val pineBatch = InstanceBatch(320)
    private val bannerBatch = InstanceBatch(128)
    private val waypointBatch = InstanceBatch(48)
    private val dockBatch = InstanceBatch(24)
    private val propCartBatch = InstanceBatch(48)
    private val propShrubBatch = InstanceBatch(128)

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
    private var glInitialized = false
    private var initStage = 0
    private var frameCounter = 0

    private val allBatches by lazy {
        listOf(
            townBatch, castleBatch, villageBatch, bridgeBatch, mountainBatch,
            oakBatch, pineBatch, bannerBatch, waypointBatch,
            dockBatch, propCartBatch, propShrubBatch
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
                shadowFbo = ShadowMapFbo(1024)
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
                uploadCachedCampaignTerrain()
                initStage = 7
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
        val shadowRadius = (440f / snap.zoom.coerceIn(0.3f, 3.0f)).coerceIn(180f, 920f)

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
        val sunR = if (!isNight) 2.05f + dayElev * 1.10f + twilight * 1.05f else 0.68f
        val sunG = if (!isNight) 1.50f + dayElev * 1.12f + twilight * 0.24f else 0.84f
        val sunB = if (!isNight) 1.12f + dayElev * 0.92f - twilight * 0.14f else 1.36f
        val dayFactor = if (!isNight) (0.36f + dayElev * 0.64f).coerceIn(0.36f, 1f) else 0.26f
        val ambSkyR = if (!isNight) 0.34f * dayFactor + twilight * 0.16f else 0.10f
        val ambSkyG = if (!isNight) 0.50f * dayFactor + twilight * 0.06f else 0.16f
        val ambSkyB = if (!isNight) 0.78f * dayFactor + 0.08f else 0.34f
        val ambGndR = if (!isNight) 0.13f * dayFactor + twilight * 0.04f else 0.05f
        val ambGndG = if (!isNight) 0.17f * dayFactor else 0.07f
        val ambGndB = if (!isNight) 0.20f * dayFactor + 0.03f else 0.12f
        val fogR = if (!isNight) 0.66f * dayFactor + twilight * 0.22f else 0.09f
        val fogG = if (!isNight) 0.74f * dayFactor + twilight * 0.04f else 0.12f
        val fogB = if (!isNight) 0.84f * dayFactor + 0.05f else 0.24f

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
            populateInstances(snap, timeSec)

            val camMoved = abs(snap.cameraTargetX - lastShadowCamX) > 3f ||
                abs(snap.cameraTargetZ - lastShadowCamZ) > 3f ||
                abs(snap.zoom - lastShadowZoom) > 0.03f
            val sunMoved = abs(camp.hourOfDay - lastShadowHour) > 0.10f
            shadowFrameCounter++
            val runShadow = shadowFrameCounter == 1 || camMoved || sunMoved ||
                (!camp.isPaused && shadowFrameCounter % 18 == 0)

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

        GLES30.glViewport(0, 0, viewW, viewH)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        if (sk != null && sk.programId != 0 && skyVao != 0 && Matrix.invertM(invVpMat, 0, vpMat, 0)) {
            GLES30.glDepthMask(false)
            GLES30.glDisable(GLES30.GL_CULL_FACE)
            GLES30.glUseProgram(sk.programId)
            GLES30.glUniformMatrix4fv(sk.uInvVpLoc, 1, false, invVpMat, 0)
            GLES30.glUniform3fv(sk.uSunDirLoc, 1, sunDir, 0)
            GLES30.glUniform3f(sk.uZenithColorLoc, 0.16f * dayFactor + 0.03f, 0.48f * dayFactor + 0.05f, 0.90f * dayFactor + 0.14f)
            GLES30.glUniform3f(sk.uHorizonColorLoc, 0.78f * dayFactor + twilight * 0.28f + 0.04f, 0.89f * dayFactor + twilight * 0.06f + 0.06f, 0.98f * dayFactor + 0.14f)
            GLES30.glUniform1f(sk.uTimeLoc, timeSec)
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
            GLES30.glUniform1f(tp.uFogDensityLoc, 0.00026f)
            GLES30.glUniform1f(tp.uUvScaleLoc, 0.036f)
            GLES30.glUniform1f(tp.uTimeLoc, timeSec)
            GLES30.glUniform1f(tp.uWaterLevelLoc, 0.25f)
            GLES30.glUniform1f(tp.uHasScarMapLoc, 0f)
            GLES30.glUniform1f(tp.uRainWetnessLoc, 0f)
            GLES30.glUniform2f(tp.uArenaSizeLoc, 1f, 1f)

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
                drawSkinnedMainPass(skn, bank!!, sfbo?.depthTexId ?: dummyScarTexId, sunR, sunG, sunB, ambSkyR, ambSkyG, ambSkyB, ambGndR, ambGndG, ambGndB, fogR, fogG, fogB)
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
                GLES30.glUniform1f(ip.uFogDensityLoc, 0.00026f)
                GLES30.glUniform1f(ip.uTimeLoc, timeSec)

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
            }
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
        fogB: Float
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

    private fun populateInstances(snap: CampaignRenderSnapshot, timeSec: Float) {
        val camp = snap.campaign
        allBatches.forEach { it.clear() }
        skinnedCmdCount = 0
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
            when (s.type) {
                SettlementType.TOWN -> {
                    val sc = 21.5f
                    val yaw = (s.x * 0.05f) % 6.28f
                    townBatch.add(s.x, gy - 0.5f, s.y, yawRad = yaw, sx = sc, sy = sc * 0.9f, sz = sc, tintR = fr, tintG = fg, tintB = fb, tintBlend = 0.12f)
                    propCartBatch.add(s.x + cos(yaw + 0.8f) * 26f, gy, s.y + sin(yaw + 0.8f) * 26f, yawRad = yaw + 0.4f, sx = 2.6f, sy = 2.6f, sz = 2.6f)
                    // Coastal harbor pier if town borders open water
                    for (dir in 0 until 8) {
                        val a = dir * (PI.toFloat() / 4f)
                        val wx = s.x + cos(a) * 34f
                        val wz = s.y + sin(a) * 34f
                        if (WorldMath.campaignGroundBedHeight(wx, wz) <= 0.35f) {
                            dockBatch.add(wx, 0.8f, wz, yawRad = -a, sx = 2.8f, sy = 2.4f, sz = 2.6f)
                            break
                        }
                    }
                    if (snap.showTerritoryOverlay) {
                        bannerBatch.add(s.x, gy + 58f, s.y, yawRad = sin(timeSec * 1.8f + s.x) * 0.14f, sx = 7.2f, sy = 7.2f, sz = 7.2f, tintR = fr, tintG = fg, tintB = fb, tintBlend = 0.88f)
                    }
                }
                SettlementType.CASTLE -> {
                    val sc = 15.8f
                    castleBatch.add(s.x, gy - 0.4f, s.y, yawRad = (s.y * 0.05f) % 6.28f, sx = sc, sy = sc * 0.92f, sz = sc, tintR = fr, tintG = fg, tintB = fb, tintBlend = 0.12f)
                    if (snap.showTerritoryOverlay) {
                        bannerBatch.add(s.x, gy + 40f, s.y, yawRad = sin(timeSec * 1.8f + s.y) * 0.14f, sx = 5.8f, sy = 5.8f, sz = 5.8f, tintR = fr, tintG = fg, tintB = fb, tintBlend = 0.88f)
                    }
                }
                SettlementType.VILLAGE -> {
                    val sc = 11.2f
                    val yaw = (s.x * 0.08f) % 6.28f
                    villageBatch.add(s.x, gy - 0.2f, s.y, yawRad = yaw, sx = sc, sy = sc, sz = sc)
                    propShrubBatch.add(s.x - 13f, gy - 0.1f, s.y + 11f, yawRad = yaw, sx = 2.2f, sy = 2.1f, sz = 2.2f, windPhase = s.x * 0.05f)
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
            val pScale = if (isLord) 4.4f else 3.7f
            addCampaignWarbandRider(
                x = p.x, gy = gy, z = p.y,
                headingRad = heading, scale = pScale,
                tr = fr, tg = fg, tb = fb,
                culture = partyCulture,
                isLord = isLord, isMoving = moving, timeSec = timeSec,
                horseSeed = p.id.hashCode(),
                hintName = p.id
            )
            if (isLord && snap.showTerritoryOverlay) {
                val fx = cos(heading); val fz = sin(heading)
                val rx = -fz; val rz = fx
                bannerBatch.add(
                    p.x - fx * (0.24f * pScale) - rx * (0.22f * pScale),
                    gy + 1.28f * pScale,
                    p.y - fz * (0.24f * pScale) - rz * (0.22f * pScale),
                    yawRad = -heading,
                    sx = pScale * 0.65f, sy = pScale * 0.72f, sz = pScale * 0.65f,
                    tintR = fr, tintG = fg, tintB = fb, tintBlend = 0.88f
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
        val playerScale = 4.9f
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
        run {
            val fx = cos(snap.playerHeadingRad); val fz = sin(snap.playerHeadingRad)
            val rx = -fz; val rz = fx
            bannerBatch.add(
                px - fx * (0.24f * playerScale) - rx * (0.22f * playerScale),
                pgy + 1.28f * playerScale,
                pz - fz * (0.24f * playerScale) - rz * (0.22f * playerScale),
                yawRad = -snap.playerHeadingRad,
                sx = playerScale * 0.68f, sy = playerScale * 0.75f, sz = playerScale * 0.68f,
                tintR = pr, tintG = pg, tintB = pb, tintBlend = 0.88f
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
            val ex = px + bx * (14f + rank * 11f) + sx * (lat * 8.5f)
            val ez = pz + bz * (14f + rank * 11f) + sz * (lat * 8.5f)
            val ey = WorldMath.campaignTerrainHeight(ex, ez)
            addCampaignWarbandRider(
                x = ex, gy = ey, z = ez,
                headingRad = snap.playerHeadingRad, scale = 3.5f,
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
            bannerBatch.add(tx, ty, tz, yawRad = timeSec * 1.4f, sx = 3.0f, sy = 3.4f, sz = 3.0f, tintR = 0.90f, tintG = 0.76f, tintB = 0.30f, tintBlend = 0.92f)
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
            Triple(2820f, 1795f, 50f)
        )

        private val forestClustersStatic = listOf(
            595f to 530f, 650f to 620f, 745f to 560f, 930f to 545f,
            995f to 630f, 1095f to 575f, 1280f to 670f, 1140f to 895f,
            1005f to 810f, 1330f to 495f, 1620f to 360f, 1900f to 325f,
            2280f to 370f, 770f to 1120f, 610f to 1010f,
            480f to 680f, 720f to 960f, 1540f to 760f, 1780f to 430f, 2080f to 410f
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

                        var r = 0.44f; var g = 0.52f; var b = 0.32f
                        var wGrass = 0.80f
                        var wSoil = 0.20f
                        var wRock = 0.0f
                        var wSnowSand = 0.0f

                        val minNeighbor = min(min(hL, hR), min(hD, hU))

                        when {
                            y <= 0.25f -> {
                                wGrass = 0.0f; wSoil = 0.35f; wRock = 0.65f
                                r = 0.08f; g = 0.24f; b = 0.38f
                            }
                            minNeighbor <= 0.25f -> {
                                wGrass = 0.10f; wSoil = 0.54f; wRock = 0.20f; wSnowSand = 0.16f
                                r = 0.56f; g = 0.50f; b = 0.38f
                            }
                            CalradiaNavGraph.isPointNearRoad(x, z, 28f) -> {
                                val roadCore = CalradiaNavGraph.isPointNearRoad(x, z, 14f)
                                wSoil = if (roadCore) 0.90f else 0.58f
                                wGrass = 1f - wSoil
                                r = 0.52f; g = 0.44f; b = 0.34f
                            }
                            z < 410f && x in 640f..2580f -> {
                                val snowFade = ((410f - z) / 90f).coerceIn(0.25f, 1f)
                                wSnowSand = snowFade * 0.72f
                                wRock = (1f - wSnowSand) * 0.68f
                                wGrass = (1f - wSnowSand - wRock).coerceAtLeast(0f)
                                r = 0.72f; g = 0.76f; b = 0.82f
                            }
                            z > 1520f -> {
                                val desertFade = ((z - 1520f) / 140f).coerceIn(0.2f, 1f)
                                wSoil = 0.44f; wSnowSand = desertFade * 0.44f; wRock = 0.12f; wGrass = (1f - desertFade) * 0.22f
                                r = 0.68f; g = 0.56f; b = 0.38f
                            }
                            y > 15f -> {
                                val rockFade = ((y - 15f) / 11f).coerceIn(0f, 1f)
                                wRock = 0.42f + rockFade * 0.50f
                                wSoil = 0.28f * (1f - rockFade * 0.5f)
                                wGrass = (1f - wRock - wSoil).coerceAtLeast(0f)
                                r = 0.48f; g = 0.47f; b = 0.44f
                            }
                            x > 2500f && z < 1300f -> {
                                wGrass = 0.64f; wSoil = 0.36f
                                r = 0.58f; g = 0.52f; b = 0.32f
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

                val mHeights = FloatArray(mountainCoordsStatic.size) { i ->
                    val (mx, mz, _) = mountainCoordsStatic[i]
                    WorldMath.campaignTerrainHeight(mx, mz)
                }
                val tCoords = FloatArray(480 * 3)
                val tPine = BooleanArray(480)
                var tCount = 0
                val rng = Random(1337)
                for ((fx, fz) in forestClustersStatic) {
                    for (i in 0 until 24) {
                        val ang = rng.nextFloat() * 6.283f
                        val dist = 14f + rng.nextFloat() * 68f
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
}
