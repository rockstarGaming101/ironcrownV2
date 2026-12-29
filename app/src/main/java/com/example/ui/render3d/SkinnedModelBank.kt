package com.example.ui.render3d

import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLContext
import android.opengl.GLES30
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * GL-context-scoped GPU mesh & CPU skeleton cache backed purely by ProceduralRigBank +
 * MedievalCharacterSculptor (zero external .glb or texture files).
 */
class SkinnedModelBank(@Suppress("UNUSED_PARAMETER") private val appContext: Context? = null) {

    class GpuSkinnedMesh(
        val model: GlbSkinnedModel,
        var vaoId: Int,
        var vboId: Int,
        var iboId: Int,
        val indexCount: Int
    ) {
        private val ownerContext: EGLContext = EGL14.eglGetCurrentContext()

        fun release() {
            if (isSameValidGlContext(ownerContext)) {
                if (iboId != 0 && GLES30.glIsBuffer(iboId)) GLES30.glDeleteBuffers(1, intArrayOf(iboId), 0)
                if (vboId != 0 && GLES30.glIsBuffer(vboId)) GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
                if (vaoId != 0 && GLES30.glIsVertexArray(vaoId)) GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
            }
            iboId = 0
            vboId = 0
            vaoId = 0
        }
    }

    private val gpuMeshes = HashMap<String, GpuSkinnedMesh?>(64)
    private var uploadsThisFrame = 0
    private var maxUploadsPerFrame = 4

    fun beginFrame(maxUploads: Int = 4) {
        uploadsThisFrame = 0
        maxUploadsPerFrame = maxUploads
    }

    fun getOrLoad(
        assetPath: String,
        allowSyncParse: Boolean = true,
        fallbackAssetPath: String? = null
    ): GpuSkinnedMesh? {
        if (gpuMeshes.containsKey(assetPath)) {
            return gpuMeshes[assetPath]
        }
        val cachedCpu = cpuModelCache[assetPath]
        if (cachedCpu != null) {
            if (!allowSyncParse && uploadsThisFrame >= maxUploadsPerFrame) {
                return resolveFallbackGpu(fallbackAssetPath)
            }
            uploadsThisFrame++
            return uploadCpuModel(assetPath, cachedCpu)
        }
        if (!allowSyncParse) {
            enqueueAsyncLoad(appContext, assetPath)
            return resolveFallbackGpu(fallbackAssetPath)
        }
        val cpuModel = getOrLoadCpuModel(appContext, assetPath) ?: return null
        return uploadCpuModel(assetPath, cpuModel)
    }

    fun getOrLoadForUnit(
        spec: TroopModelSpec,
        baseAssetPath: String,
        allowSyncParse: Boolean = false,
        fallbackAssetPath: String? = null
    ): GpuSkinnedMesh? {
        val key = "unit:${spec.specKey}"
        if (gpuMeshes.containsKey(key)) return gpuMeshes[key]
        val cachedCpu = cpuModelCache[key]
        if (cachedCpu != null) {
            if (!allowSyncParse && uploadsThisFrame >= maxUploadsPerFrame) {
                return resolveFallbackGpu(fallbackAssetPath)
            }
            uploadsThisFrame++
            return uploadCpuModel(key, cachedCpu)
        }
        if (!allowSyncParse) {
            enqueueAsyncUnitBuild(key, baseAssetPath, humanoidSpec = spec, horseSpec = null)
            return resolveFallbackGpu(fallbackAssetPath ?: baseAssetPath)
        }
        val built = buildUnitCpuModel(key, baseAssetPath, humanoidSpec = spec, horseSpec = null)
        return uploadCpuModel(key, built)
    }

    fun getOrLoadHorseForUnit(
        spec: HorseModelSpec,
        baseAssetPath: String,
        allowSyncParse: Boolean = false,
        fallbackAssetPath: String? = null
    ): GpuSkinnedMesh? {
        val key = "horse:${spec.specKey}"
        if (gpuMeshes.containsKey(key)) return gpuMeshes[key]
        val cachedCpu = cpuModelCache[key]
        if (cachedCpu != null) {
            if (!allowSyncParse && uploadsThisFrame >= maxUploadsPerFrame) {
                return resolveFallbackGpu(fallbackAssetPath)
            }
            uploadsThisFrame++
            return uploadCpuModel(key, cachedCpu)
        }
        if (!allowSyncParse) {
            enqueueAsyncUnitBuild(key, baseAssetPath, humanoidSpec = null, horseSpec = spec)
            return resolveFallbackGpu(fallbackAssetPath ?: baseAssetPath)
        }
        val built = buildUnitCpuModel(key, baseAssetPath, humanoidSpec = null, horseSpec = spec)
        return uploadCpuModel(key, built)
    }

    private fun resolveFallbackGpu(fallbackAssetPath: String?): GpuSkinnedMesh? {
        if (fallbackAssetPath == null) return null
        gpuMeshes[fallbackAssetPath]?.let { return it }
        val fallbackCpu = cpuModelCache[fallbackAssetPath]
        if (fallbackCpu != null && uploadsThisFrame < maxUploadsPerFrame) {
            uploadsThisFrame++
            return uploadCpuModel(fallbackAssetPath, fallbackCpu)
        }
        enqueueAsyncLoad(appContext, fallbackAssetPath)
        return null
    }

    private fun uploadCpuModel(assetPath: String, cpuModel: GlbSkinnedModel): GpuSkinnedMesh {
        val vaoArr = IntArray(1)
        GLES30.glGenVertexArrays(1, vaoArr, 0)
        val vao = vaoArr[0]
        val vbo = MedievalShaders.uploadStaticFloatBuffer(cpuModel.vertices).first
        val (ibo, idxCount) = MedievalShaders.uploadStaticIndexBuffer(cpuModel.indices)

        val strideBytes = GlbAssetLoader.SKINNED_STRIDE_FLOATS * 4
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)

        GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, strideBytes, 0)
        GLES30.glEnableVertexAttribArray(1); GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, strideBytes, 12)
        GLES30.glEnableVertexAttribArray(2); GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, strideBytes, 24)
        GLES30.glEnableVertexAttribArray(3); GLES30.glVertexAttribPointer(3, 3, GLES30.GL_FLOAT, false, strideBytes, 32)
        GLES30.glEnableVertexAttribArray(4); GLES30.glVertexAttribPointer(4, 1, GLES30.GL_FLOAT, false, strideBytes, 44)
        GLES30.glEnableVertexAttribArray(5); GLES30.glVertexAttribPointer(5, 4, GLES30.GL_FLOAT, false, strideBytes, 48)
        GLES30.glEnableVertexAttribArray(6); GLES30.glVertexAttribPointer(6, 4, GLES30.GL_FLOAT, false, strideBytes, 64)

        GLES30.glBindVertexArray(0)

        val uploaded = GpuSkinnedMesh(cpuModel, vao, vbo, ibo, idxCount)
        gpuMeshes[assetPath] = uploaded
        return uploaded
    }

    fun release() {
        gpuMeshes.values.forEach { it?.release() }
        gpuMeshes.clear()
    }

    companion object {
        private val cpuModelCache = ConcurrentHashMap<String, GlbSkinnedModel>()
        private val pendingPaths = ConcurrentHashMap.newKeySet<String>()
        private val asyncParseExecutor = Executors.newFixedThreadPool(2) { r ->
            Thread(r, "ironcrown-lowpoly-rig").apply {
                isDaemon = true
                priority = (Thread.NORM_PRIORITY - 2).coerceAtLeast(Thread.MIN_PRIORITY)
            }
        }

        fun enqueueAsyncLoad(@Suppress("UNUSED_PARAMETER") context: Context?, assetPath: String) {
            if (cpuModelCache.containsKey(assetPath) || !pendingPaths.add(assetPath)) return
            asyncParseExecutor.execute {
                try {
                    getOrLoadCpuModel(null, assetPath)
                } finally {
                    pendingPaths.remove(assetPath)
                }
            }
        }

        private fun enqueueAsyncUnitBuild(
            specKey: String,
            baseAssetPath: String,
            humanoidSpec: TroopModelSpec?,
            horseSpec: HorseModelSpec?
        ) {
            if (cpuModelCache.containsKey(specKey) || !pendingPaths.add(specKey)) return
            asyncParseExecutor.execute {
                try {
                    buildUnitCpuModel(specKey, baseAssetPath, humanoidSpec, horseSpec)
                } finally {
                    pendingPaths.remove(specKey)
                }
            }
        }

        private fun buildUnitCpuModel(
            specKey: String,
            baseAssetPath: String,
            humanoidSpec: TroopModelSpec?,
            horseSpec: HorseModelSpec?
        ): GlbSkinnedModel {
            cpuModelCache[specKey]?.let { return it }
            val rig = if (horseSpec != null) {
                ProceduralRigBank.buildEquineRigTemplate(specKey)
            } else {
                ProceduralRigBank.buildHumanoidRigTemplate(specKey)
            }
            val (verts, indices) = if (horseSpec != null) {
                MedievalCharacterSculptor.buildHorseForSpec(
                    spec = horseSpec,
                    jointNames = rig.jointNames,
                    parentIndices = rig.parentIndices,
                    bindTranslations = rig.bindTranslations,
                    bindRotations = rig.bindRotations
                )
            } else {
                MedievalCharacterSculptor.buildHumanoidForSpec(
                    spec = humanoidSpec ?: TroopModelBlueprint.resolveFromAssetPath(baseAssetPath),
                    jointNames = rig.jointNames,
                    parentIndices = rig.parentIndices,
                    bindTranslations = rig.bindTranslations,
                    bindRotations = rig.bindRotations
                )
            }
            val built = rig.copy(
                assetPath = specKey,
                vertices = verts,
                indices = indices,
                hasBakedWeapon = false,
                hasBakedShield = false
            )
            cpuModelCache.putIfAbsent(specKey, built)
            return cpuModelCache[specKey] ?: built
        }

        fun getOrLoadCpuModel(@Suppress("UNUSED_PARAMETER") context: Context?, assetPath: String): GlbSkinnedModel? {
            cpuModelCache[assetPath]?.let { return it }
            val built = ProceduralRigBank.buildSkinnedModelForPath(assetPath)
            cpuModelCache.putIfAbsent(assetPath, built)
            return cpuModelCache[assetPath] ?: built
        }

        fun prewarmCommon(@Suppress("UNUSED_PARAMETER") context: Context? = null) {
            IroncrownAssetCatalog.horseFiles.forEach {
                getOrLoadCpuModel(null, it)
                Thread.yield()
            }
            IroncrownAssetCatalog.cultures.forEach { slug ->
                getOrLoadCpuModel(null, "ironcrown/characters/${slug}_heavy_infantry.glb")
                Thread.yield()
            }
        }
    }
}
