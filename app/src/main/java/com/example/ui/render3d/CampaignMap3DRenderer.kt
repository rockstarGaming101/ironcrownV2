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

    private val forestClusters = listOf(
        595f to 530f, 650f to 620f, 745f to 560f, 930f to 545f,
        995f to 630f, 1095f to 575f, 1280f to 670f, 1140f to 895f,
        1005f to 810f, 1330f to 495f, 1620f to 360f, 1900f to 325f,
        2280f to 370f, 770f to 1120f, 610f to 1010f,
        480f to 680f, 720f to 960f, 1540f to 760f, 1780f to 430f, 2080f to 410f
    )
    private val mountainHeights = FloatArray(mountainCoords.size)
    private val treeCoords = FloatArray(480 * 3)
    private val treeIsPine = BooleanArray(480)
    private var treeCount = 0
    private val factionColorMap = HashMap<String, Long>(16)

    private val townBatch = InstanceBatch(32)
    private val castleBatch = InstanceBatch(32)
    private val villageBatch = InstanceBatch(64)
    private val bridgeBatch = InstanceBatch(64)
    private val mountainBatch = InstanceBatch(32)
    private val oakBatch = InstanceBatch(320)
    private val pineBatch = InstanceBatch(320)
    private val bannerBatch = InstanceBatch(128)
    private val waypointBatch = InstanceBatch(48)

    private val horseBodyBatch = InstanceBatch(96)
    private val horseCapBatch = InstanceBatch(96)
    private val horseNeckBatch = InstanceBatch(96)
    private val horseTailBatch = InstanceBatch(96)
    private val horseLegUpperBatch = InstanceBatch(192)
    private val horseLegLowerBatch = InstanceBatch(192)
    private val horseHindLegUpperBatch = InstanceBatch(192)
    private val horseHindLegLowerBatch = InstanceBatch(192)
    private val torsoBatch = InstanceBatch(192)
    private val headCrownBatch = InstanceBatch(64)
    private val headMailBatch = InstanceBatch(128)
    private val thighBatch = InstanceBatch(256)
    private val shinBatch = InstanceBatch(256)
    private val shieldBatch = InstanceBatch(128)

    private val viewMat = FloatArray(16)
    private val projMat = FloatArray(16)
    private val vpMat = FloatArray(16)
    private val invVpMat = FloatArray(16)
    private val lightViewMat = FloatArray(16)
    private val lightProjMat = FloatArray(16)
    private val lightVpMat = FloatArray(16)
    private val camPos = FloatArray(3)
    private val tmpA = FloatArray(3)
    private val tmpB = FloatArray(3)
    private val sunDir = floatArrayOf(0.52f, 0.76f, 0.39f)
    private val frustumPlanes = Array(6) { FloatArray(4) }

    private var viewW = 1920
    private var viewH = 1080
    private val startNs = System.nanoTime()
    private val frameBudgetNs = 15_400_000L
    private var shadowFrameCounter = 0
    private var lastShadowCamX = -9999f
    private var lastShadowCamZ = -9999f
    private var lastShadowZoom = -1f
    private var glInitialized = false
    private var frameCounter = 0

    private val allBatches by lazy {
        listOf(
            townBatch, castleBatch, villageBatch, bridgeBatch, mountainBatch,
            oakBatch, pineBatch, bannerBatch, waypointBatch,
            horseBodyBatch, horseCapBatch, horseNeckBatch, horseTailBatch,
            horseLegUpperBatch, horseLegLowerBatch, horseHindLegUpperBatch, horseHindLegLowerBatch,
            torsoBatch, headCrownBatch, headMailBatch, thighBatch, shinBatch, shieldBatch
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
        frameCounter = 0

        GLES30.glClearColor(0.08f, 0.16f, 0.23f, 1f)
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
        shadowFrameCounter = 0
        lastShadowCamX = -9999f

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

        uploadCachedCampaignTerrain()
        glInitialized = true
    }

    private fun resetGlReferences() {
        allBatches.forEach { it.resetGl() }
        skyVao = 0; skyVbo = 0; terrainVao = 0; terrainVbo = 0; terrainIbo = 0; terrainIndexCount = 0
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
            val shadowRadius = (560f / snap.zoom.coerceIn(0.3f, 3.0f)).coerceIn(220f, 1250f)

            // Day/Night sky & light color
            val hour = camp.hourOfDay
            val dayFactor = when {
                hour in 7f..17f -> 1f
                hour > 17f && hour <= 20.5f -> 1f - ((hour - 17f) / 3.5f) * 0.65f
                hour >= 5f && hour < 7f -> 0.35f + ((hour - 5f) / 2f) * 0.65f
                else -> 0.35f
            }
            val sunR = 2.25f * dayFactor
            val sunG = (2.05f - (1f - dayFactor) * 0.45f) * dayFactor
            val sunB = (1.75f + (1f - dayFactor) * 0.35f) * dayFactor

            populateInstances(snap, timeSec)

            val sfbo = shadowFbo
            val bank = texBank
            val lib = meshes
            val sp = shadowInstProg
            val sk = skyProg
            val tp = terrainProg
            val ip = instProg
            if (bank == null || lib == null || bank.textureArrayId == 0) return

            val camMoved = abs(snap.cameraTargetX - lastShadowCamX) > 3f ||
                abs(snap.cameraTargetZ - lastShadowCamZ) > 3f ||
                abs(snap.zoom - lastShadowZoom) > 0.03f
            shadowFrameCounter++
            val runShadow = shadowFrameCounter == 1 || camMoved || (!camp.isPaused && (shadowFrameCounter % 2 == 1))

            if (runShadow && sfbo != null && sfbo.isValid && sp != null && sp.programId != 0) {
                WorldMath.buildSunLightVp(snap.cameraTargetX, targetY, snap.cameraTargetZ, sunDir, shadowRadius, lightViewMat, lightProjMat, lightVpMat)
                lastShadowCamX = snap.cameraTargetX
                lastShadowCamZ = snap.cameraTargetZ
                lastShadowZoom = snap.zoom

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

                GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            }

            GLES30.glViewport(0, 0, viewW, viewH)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

            if (sk != null && sk.programId != 0 && skyVao != 0 && Matrix.invertM(invVpMat, 0, vpMat, 0)) {
                GLES30.glDepthMask(false)
                GLES30.glDisable(GLES30.GL_CULL_FACE)
                GLES30.glUseProgram(sk.programId)
                GLES30.glUniformMatrix4fv(sk.uInvVpLoc, 1, false, invVpMat, 0)
                GLES30.glUniform3fv(sk.uSunDirLoc, 1, sunDir, 0)
                GLES30.glUniform3f(sk.uZenithColorLoc, 0.24f * dayFactor + 0.05f, 0.44f * dayFactor + 0.09f, 0.74f * dayFactor + 0.16f)
                GLES30.glUniform3f(sk.uHorizonColorLoc, 0.70f * dayFactor + 0.08f, 0.78f * dayFactor + 0.10f, 0.86f * dayFactor + 0.14f)
                GLES30.glUniform1f(sk.uTimeLoc, timeSec)
                GLES30.glBindVertexArray(skyVao)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
                GLES30.glBindVertexArray(0)
                GLES30.glDepthMask(true)
                GLES30.glEnable(GLES30.GL_CULL_FACE)
            }

            if (tp != null && tp.programId != 0 && terrainVao != 0 && terrainIndexCount > 0) {
                GLES30.glUseProgram(tp.programId)
                GLES30.glUniformMatrix4fv(tp.uVpLoc, 1, false, vpMat, 0)
                GLES30.glUniformMatrix4fv(tp.uLightVpLoc, 1, false, lightVpMat, 0)
                GLES30.glUniform3fv(tp.uCamPosLoc, 1, camPos, 0)
                GLES30.glUniform3fv(tp.uSunDirLoc, 1, sunDir, 0)
                GLES30.glUniform3f(tp.uSunColorLoc, sunR, sunG, sunB)
                GLES30.glUniform3f(tp.uAmbientSkyLoc, 0.44f * dayFactor + 0.10f, 0.56f * dayFactor + 0.14f, 0.76f * dayFactor + 0.22f)
                GLES30.glUniform3f(tp.uAmbientGroundLoc, 0.26f * dayFactor + 0.05f, 0.24f * dayFactor + 0.05f, 0.19f * dayFactor + 0.06f)
                GLES30.glUniform3f(tp.uFogColorLoc, 0.70f * dayFactor + 0.08f, 0.78f * dayFactor + 0.10f, 0.86f * dayFactor + 0.14f)
                GLES30.glUniform1f(tp.uFogDensityLoc, 0.00032f)
                GLES30.glUniform1f(tp.uUvScaleLoc, 0.036f)
                GLES30.glUniform1f(tp.uTimeLoc, timeSec)
                GLES30.glUniform1f(tp.uWaterLevelLoc, 0.25f)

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

            if (ip != null && ip.programId != 0) {
                GLES30.glUseProgram(ip.programId)
                GLES30.glUniformMatrix4fv(ip.uVpLoc, 1, false, vpMat, 0)
                GLES30.glUniformMatrix4fv(ip.uLightVpLoc, 1, false, lightVpMat, 0)
                GLES30.glUniform3fv(ip.uCamPosLoc, 1, camPos, 0)
                GLES30.glUniform3fv(ip.uSunDirLoc, 1, sunDir, 0)
                GLES30.glUniform3f(ip.uSunColorLoc, sunR, sunG, sunB)
                GLES30.glUniform3f(ip.uAmbientSkyLoc, 0.44f * dayFactor + 0.10f, 0.56f * dayFactor + 0.14f, 0.76f * dayFactor + 0.22f)
                GLES30.glUniform3f(ip.uAmbientGroundLoc, 0.26f * dayFactor + 0.05f, 0.24f * dayFactor + 0.05f, 0.19f * dayFactor + 0.06f)
                GLES30.glUniform3f(ip.uFogColorLoc, 0.70f * dayFactor + 0.08f, 0.78f * dayFactor + 0.10f, 0.86f * dayFactor + 0.14f)
                GLES30.glUniform1f(ip.uFogDensityLoc, 0.00032f)
                GLES30.glUniform1f(ip.uTimeLoc, timeSec)

                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, bank.textureArrayId)
                GLES30.glUniform1i(ip.uTexArrayLoc, 0)

                GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sfbo?.depthTexId ?: 0)
                GLES30.glUniform1i(ip.uShadowMapLoc, 1)

                drawAllBatches(lib, includeColor = true)
            }
        } finally {
            val elapsedNs = System.nanoTime() - frameStartNs
            val remainingNs = frameBudgetNs - elapsedNs
            if (frameCounter > 2 && remainingNs > 1_200_000L) {
                try {
                    Thread.sleep(remainingNs / 1_000_000L, (remainingNs % 1_000_000L).toInt())
                } catch (_: InterruptedException) {
                }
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

        horseBodyBatch.drawInstanced(lib.horseBody, includeColor)
        horseCapBatch.drawInstanced(lib.horseCaparison, includeColor)
        horseNeckBatch.drawInstanced(lib.horseNeckHead, includeColor)
        horseTailBatch.drawInstanced(lib.horseTail, includeColor)
        horseLegUpperBatch.drawInstanced(lib.horseLegUpper, includeColor)
        horseLegLowerBatch.drawInstanced(lib.horseLegLower, includeColor)
        horseHindLegUpperBatch.drawInstanced(lib.horseHindLegUpper, includeColor)
        horseHindLegLowerBatch.drawInstanced(lib.horseHindLegLower, includeColor)
        torsoBatch.drawInstanced(lib.torsoPlate, includeColor)
        headCrownBatch.drawInstanced(lib.headCrown, includeColor)
        headMailBatch.drawInstanced(lib.headKnight, includeColor)
        thighBatch.drawInstanced(lib.thighPlate, includeColor)
        shinBatch.drawInstanced(lib.shinPlate, includeColor)
        shieldBatch.drawInstanced(lib.shieldHeater, includeColor)

        GLES30.glDisable(GLES30.GL_CULL_FACE)
        oakBatch.drawInstanced(lib.treeOak, includeColor)
        pineBatch.drawInstanced(lib.treePine, includeColor)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun populateInstances(snap: CampaignRenderSnapshot, timeSec: Float) {
        val camp = snap.campaign
        townBatch.clear(); castleBatch.clear(); villageBatch.clear()
        bridgeBatch.clear(); mountainBatch.clear(); oakBatch.clear(); pineBatch.clear()
        bannerBatch.clear(); waypointBatch.clear()

        horseBodyBatch.clear(); horseCapBatch.clear(); horseNeckBatch.clear()
        horseTailBatch.clear(); horseLegUpperBatch.clear(); horseLegLowerBatch.clear()
        horseHindLegUpperBatch.clear(); horseHindLegLowerBatch.clear()
        torsoBatch.clear(); headCrownBatch.clear(); headMailBatch.clear()
        thighBatch.clear(); shinBatch.clear(); shieldBatch.clear()

        // Mountain ranges seated cleanly into highland ridges (precomputed gy)
        for (i in mountainCoords.indices) {
            val (mx, mz, mh) = mountainCoords[i]
            val baseY = mountainHeights[i] - 6f
            if (!WorldMath.isSphereInFrustum(frustumPlanes, mx, baseY + mh * 0.5f, mz, mh * 1.6f)) continue
            mountainBatch.add(mx, baseY, mz, yawRad = mx * 0.05f, sx = mh * 0.96f, sy = mh * 1.05f, sz = mh * 0.92f)
        }

        // Arched stone bridges spanning rivers and sea straits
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

        // Forests (precomputed gy, primitive arrays)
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
        for (f in camp.factions) {
            factionColorMap[f.id] = f.colorHex
        }

        // Settlements (Fortified Walled Towns, Stone Castles & Timber Villages)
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
                    townBatch.add(s.x, gy - 0.5f, s.y, yawRad = (s.x * 0.05f) % 6.28f, sx = sc, sy = sc * 0.9f, sz = sc, tintR = fr, tintG = fg, tintB = fb, tintBlend = 0.48f)
                    if (snap.showTerritoryOverlay) {
                        bannerBatch.add(s.x, gy + 58f, s.y, yawRad = sin(timeSec * 1.8f + s.x) * 0.14f, sx = 7.2f, sy = 7.2f, sz = 7.2f, tintR = fr, tintG = fg, tintB = fb, tintBlend = 0.88f)
                    }
                }
                SettlementType.CASTLE -> {
                    val sc = 15.8f
                    castleBatch.add(s.x, gy - 0.4f, s.y, yawRad = (s.y * 0.05f) % 6.28f, sx = sc, sy = sc * 0.92f, sz = sc, tintR = fr, tintG = fg, tintB = fb, tintBlend = 0.45f)
                    if (snap.showTerritoryOverlay) {
                        bannerBatch.add(s.x, gy + 40f, s.y, yawRad = sin(timeSec * 1.8f + s.y) * 0.14f, sx = 5.8f, sy = 5.8f, sz = 5.8f, tintR = fr, tintG = fg, tintB = fb, tintBlend = 0.88f)
                    }
                }
                SettlementType.VILLAGE -> {
                    val sc = 11.2f
                    villageBatch.add(s.x, gy - 0.2f, s.y, yawRad = (s.x * 0.08f) % 6.28f, sx = sc, sy = sc, sz = sc)
                }
            }
        }

        // Rival Parties & Caravans (follow immediate route waypoint for accurate travel heading)
        for (p in camp.worldParties) {
            if (p.defeatedUntilDay > camp.day || p.totalHealthy <= 0) continue
            val gy = WorldMath.campaignTerrainHeight(p.x, p.y)
            if (!WorldMath.isSphereInFrustum(frustumPlanes, p.x, gy + 10f, p.y, 44f)) continue
            val colHex = p.factionId?.let { factionColorMap[it] } ?: when (p.type) {
                WorldPartyType.BANDIT -> 0xFF8A3832L
                WorldPartyType.CARAVAN -> 0xFFC89B4BL
                else -> 0xFF7B8E9EL
            }
            val fr = WorldMath.argbR(colHex) * 0.72f + 0.16f
            val fg = WorldMath.argbG(colHex) * 0.72f + 0.16f
            val fb = WorldMath.argbB(colHex) * 0.72f + 0.16f
            val nextWp = p.routeWaypoints.firstOrNull()
            val aimX = nextWp?.x ?: p.targetX
            val aimY = nextWp?.y ?: p.targetY
            val moving = hypot(aimX - p.x, aimY - p.y) > 4f && !camp.isPaused
            val heading = if (hypot(aimX - p.x, aimY - p.y) > 1f) atan2(aimY - p.y, aimX - p.x) else 0f
            val isLord = p.type == WorldPartyType.COMMANDER || p.type == WorldPartyType.LORD
            val pScale = if (isLord) 4.8f else 4.0f
            addCampaignWarbandRider(
                x = p.x, gy = gy, z = p.y,
                headingRad = heading, scale = pScale,
                tr = fr, tg = fg, tb = fb,
                isLord = isLord, isMoving = moving, timeSec = timeSec,
                horseSeed = p.id.hashCode()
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

        // Player Warband Hero & Escorts (Crisp Bannerlord-scale party)
        val px = camp.playerX
        val pz = camp.playerY
        val pgy = WorldMath.campaignTerrainHeight(px, pz)
        val pr = WorldMath.argbR(camp.hero.bannerColorHex) * 0.72f + 0.16f
        val pg = WorldMath.argbG(camp.hero.bannerColorHex) * 0.72f + 0.16f
        val pb = WorldMath.argbB(camp.hero.bannerColorHex) * 0.72f + 0.16f
        val isPlayerMarching = !camp.isPaused && camp.waitingInSettlementId == null &&
            hypot(camp.targetX - px, camp.targetY - pz) > 8f
        val playerScale = 5.4f

        addCampaignWarbandRider(
            x = px, gy = pgy, z = pz,
            headingRad = snap.playerHeadingRad, scale = playerScale,
            tr = pr, tg = pg, tb = pb,
            isLord = true, isMoving = isPlayerMarching, timeSec = timeSec,
            horseSeed = 99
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

        // Trailing mounted escorts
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
                headingRad = snap.playerHeadingRad, scale = 3.8f,
                tr = pr, tg = pg, tb = pb,
                isLord = false, isMoving = isPlayerMarching, timeSec = timeSec,
                horseSeed = i + 3
            )
        }

        // Route Destination Waypoint Marker
        if (camp.targetWaypoints.isNotEmpty() || hypot(camp.targetX - px, camp.targetY - pz) > 16f) {
            val tx = camp.targetWaypoints.lastOrNull()?.x ?: camp.targetX
            val tz = camp.targetWaypoints.lastOrNull()?.y ?: camp.targetY
            val ty = WorldMath.campaignTerrainHeight(tx, tz)
            bannerBatch.add(tx, ty, tz, yawRad = timeSec * 1.4f, sx = 3.0f, sy = 3.4f, sz = 3.0f, tintR = 0.90f, tintG = 0.76f, tintB = 0.30f, tintBlend = 0.92f)
        }
    }

    private fun addCampaignWarbandRider(
        x: Float, gy: Float, z: Float,
        headingRad: Float, scale: Float,
        tr: Float, tg: Float, tb: Float,
        isLord: Boolean, isMoving: Boolean, timeSec: Float,
        horseSeed: Int
    ) {
        val modelYaw = -headingRad
        val phase = timeSec * 8.5f + horseSeed * 0.7f
        val bob = if (isMoving) abs(sin(phase)) * 0.11f * scale else 0f

        val hr: Float; val hg: Float; val hb: Float
        when (abs(horseSeed) % 5) {
            0 -> { hr = 0.52f; hg = 0.30f; hb = 0.18f }
            1 -> { hr = 0.60f; hg = 0.36f; hb = 0.21f }
            2 -> { hr = 0.30f; hg = 0.27f; hb = 0.25f }
            3 -> { hr = 0.70f; hg = 0.67f; hb = 0.63f }
            else -> { hr = 0.76f; hg = 0.66f; hb = 0.50f }
        }
        val hy = gy + bob
        val gallopRoll = if (isMoving) sin(phase) * 0.045f else 0f
        val neckNod = if (isMoving) sin(phase - 0.55f) * 0.12f else sin(timeSec * 1.6f + horseSeed) * 0.03f
        val tailLift = if (isMoving) -0.42f - abs(sin(phase)) * 0.16f else -0.14f

        horseBodyBatch.add(x, hy, z, yawRad = modelYaw, rollRad = gallopRoll, sx = scale, sy = scale, sz = scale, tintR = hr, tintG = hg, tintB = hb, tintBlend = 0.88f)
        WorldMath.localToWorldOut(x, hy, z, modelYaw, 0f, gallopRoll, scale, 0.58f, 1.32f, 0f, tmpA)
        horseNeckBatch.add(
            tmpA[0], tmpA[1], tmpA[2],
            yawRad = modelYaw, rollRad = gallopRoll + neckNod,
            sx = scale, sy = scale, sz = scale,
            tintR = hr, tintG = hg, tintB = hb, tintBlend = 0.88f
        )
        WorldMath.localToWorldOut(x, hy, z, modelYaw, 0f, gallopRoll, scale, -0.94f, 1.38f, 0f, tmpB)
        horseTailBatch.add(
            tmpB[0], tmpB[1], tmpB[2],
            yawRad = modelYaw, rollRad = gallopRoll + tailLift,
            sx = scale, sy = scale, sz = scale,
            tintR = hr * 0.48f, tintG = hg * 0.48f, tintB = hb * 0.48f, tintBlend = 0.8f
        )
        horseCapBatch.add(x, hy, z, yawRad = modelYaw, rollRad = gallopRoll, sx = scale, sy = scale, sz = scale, tintR = tr, tintG = tg, tintB = tb, tintBlend = 0.62f)

        // Forelegs anchored at (0.58f, 1.06f, +-0.148f) -> knee at (0f, -0.44f, 0f)
        for (sideIdx in 0..1) {
            val lz = if (sideIdx == 0) 0.148f else -0.148f
            val lp = if (sideIdx == 0) phase else phase + 0.85f
            WorldMath.localToWorldOut(x, hy, z, modelYaw, 0f, gallopRoll, scale, 0.58f, 1.06f, lz, tmpA)
            val sw = if (isMoving) sin(lp) * 0.50f else 0f
            val bend = if (isMoving) -max(0f, -cos(lp)) * 0.60f - 0.08f else 0f
            horseLegUpperBatch.add(tmpA[0], tmpA[1], tmpA[2], yawRad = modelYaw, rollRad = sw, sx = scale, sy = scale, sz = scale, tintR = hr, tintG = hg, tintB = hb, tintBlend = 0.88f)
            WorldMath.localToWorldOut(tmpA[0], tmpA[1], tmpA[2], modelYaw, 0f, sw, scale, 0f, -0.44f, 0f, tmpB)
            horseLegLowerBatch.add(
                tmpB[0], tmpB[1], tmpB[2],
                yawRad = modelYaw, rollRad = sw + bend,
                sx = scale, sy = scale, sz = scale,
                tintR = hr, tintG = hg, tintB = hb, tintBlend = 0.88f
            )
        }

        // Hindlegs with anatomical hock at (-0.62f, 1.12f, +-0.158f) -> lower (-0.125f, -0.500f, 0f)
        for (sideIdx in 0..1) {
            val lz = if (sideIdx == 0) 0.158f else -0.158f
            val lp = if (sideIdx == 0) phase + 2.75f else phase + 3.55f
            WorldMath.localToWorldOut(x, hy, z, modelYaw, 0f, gallopRoll, scale, -0.62f, 1.12f, lz, tmpA)
            val sw = if (isMoving) sin(lp) * 0.48f else 0f
            val flex = if (isMoving) max(0f, cos(lp)) * 0.40f else 0f
            horseHindLegUpperBatch.add(tmpA[0], tmpA[1], tmpA[2], yawRad = modelYaw, rollRad = sw, sx = scale, sy = scale, sz = scale, tintR = hr, tintG = hg, tintB = hb, tintBlend = 0.88f)
            WorldMath.localToWorldOut(tmpA[0], tmpA[1], tmpA[2], modelYaw, 0f, sw, scale, -0.125f, -0.500f, 0f, tmpB)
            horseHindLegLowerBatch.add(
                tmpB[0], tmpB[1], tmpB[2],
                yawRad = modelYaw, rollRad = sw + flex,
                sx = scale, sy = scale, sz = scale,
                tintR = hr, tintG = hg, tintB = hb, tintBlend = 0.88f
            )
        }

        val riderY = hy + 1.46f * scale
        val riderRoll = if (isMoving) -0.08f - gallopRoll * 0.45f else 0f
        torsoBatch.add(x, riderY, z, yawRad = modelYaw, rollRad = riderRoll, sx = scale, sy = scale, sz = scale, tintR = tr, tintG = tg, tintB = tb, tintBlend = 0.44f)
        WorldMath.localToWorldOut(x, riderY, z, modelYaw, 0f, riderRoll, scale, 0f, 0.50f, 0f, tmpA)
        if (isLord) headCrownBatch.add(tmpA[0], tmpA[1], tmpA[2], yawRad = modelYaw, sx = scale, sy = scale, sz = scale, tintR = tr, tintG = tg, tintB = tb, tintBlend = 0f)
        else headMailBatch.add(tmpA[0], tmpA[1], tmpA[2], yawRad = modelYaw, sx = scale, sy = scale, sz = scale, tintR = tr, tintG = tg, tintB = tb, tintBlend = 0f)

        val thighPitchMag = -0.14f
        val thighRoll = 0.36f - gallopRoll * 0.5f
        for (sideIdx in 0..1) {
            val side = if (sideIdx == 0) -1f else 1f
            val tp = thighPitchMag * side
            WorldMath.localToWorldOut(x, riderY, z, modelYaw, 0f, 0f, scale, 0f, -0.02f, 0.195f * side, tmpA)
            thighBatch.add(tmpA[0], tmpA[1], tmpA[2], yawRad = modelYaw, pitchRad = tp, rollRad = thighRoll, sx = scale, sy = scale, sz = scale, tintR = tr, tintG = tg, tintB = tb, tintBlend = 0.36f)
            WorldMath.localToWorldOut(tmpA[0], tmpA[1], tmpA[2], modelYaw, tp, thighRoll, scale, 0f, -0.44f, 0f, tmpB)
            shinBatch.add(
                tmpB[0], tmpB[1], tmpB[2],
                yawRad = modelYaw, pitchRad = 0.04f * side, rollRad = -0.28f, sx = scale, sy = scale, sz = scale
            )
        }
        WorldMath.localToWorldOut(x, riderY, z, modelYaw, 0f, riderRoll, scale, 0f, 0.20f, -0.24f, tmpA)
        shieldBatch.add(tmpA[0], tmpA[1], tmpA[2], yawRad = modelYaw + 0.85f, sx = scale, sy = scale, sz = scale, tintR = tr, tintG = tg, tintB = tb, tintBlend = 0.62f)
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
                val cols = 240
                val rows = 168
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

                        var r = 0.60f; var g = 0.66f; var b = 0.48f
                        var wGrass = 0.80f
                        var wSoil = 0.20f
                        var wRock = 0.0f
                        var wSnowSand = 0.0f

                        val minNeighbor = min(min(hL, hR), min(hD, hU))

                        when {
                            y <= 0.25f -> {
                                wGrass = 0.0f; wSoil = 0.35f; wRock = 0.65f
                                r = 0.14f; g = 0.34f; b = 0.48f
                            }
                            minNeighbor <= 0.25f -> {
                                wGrass = 0.10f; wSoil = 0.54f; wRock = 0.20f; wSnowSand = 0.16f
                                r = 0.72f; g = 0.67f; b = 0.53f
                            }
                            CalradiaNavGraph.isPointNearRoad(x, z, 28f) -> {
                                val roadCore = CalradiaNavGraph.isPointNearRoad(x, z, 14f)
                                wSoil = if (roadCore) 0.90f else 0.58f
                                wGrass = 1f - wSoil
                                r = 0.70f; g = 0.64f; b = 0.54f
                            }
                            z < 410f && x in 640f..2580f -> {
                                val snowFade = ((410f - z) / 90f).coerceIn(0.25f, 1f)
                                wSnowSand = snowFade * 0.85f
                                wRock = (1f - wSnowSand) * 0.65f
                                wGrass = (1f - wSnowSand - wRock).coerceAtLeast(0f)
                                r = 0.92f; g = 0.94f; b = 0.97f
                            }
                            z > 1520f -> {
                                val desertFade = ((z - 1520f) / 140f).coerceIn(0.2f, 1f)
                                wSoil = 0.42f; wSnowSand = desertFade * 0.48f; wRock = 0.10f; wGrass = (1f - desertFade) * 0.25f
                                r = 0.88f; g = 0.77f; b = 0.54f
                            }
                            y > 15f -> {
                                val rockFade = ((y - 15f) / 11f).coerceIn(0f, 1f)
                                wRock = 0.38f + rockFade * 0.54f
                                wSoil = 0.32f * (1f - rockFade * 0.5f)
                                wGrass = (1f - wRock - wSoil).coerceAtLeast(0f)
                                r = 0.72f; g = 0.70f; b = 0.64f
                            }
                            x > 2500f && z < 1300f -> {
                                wGrass = 0.64f; wSoil = 0.36f
                                r = 0.80f; g = 0.74f; b = 0.48f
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

class CalradiaGLSurfaceView(context: Context) : GLSurfaceView(context) {
    val renderer = CampaignMap3DRenderer(context.applicationContext)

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
