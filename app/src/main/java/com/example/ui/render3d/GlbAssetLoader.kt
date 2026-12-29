package com.example.ui.render3d

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

data class GlbAnimChannel(
    val jointIdx: Int,
    val times: FloatArray,
    val rotations: FloatArray,
    val duration: Float
)

data class GlbAnimClip(
    val name: String,
    val duration: Float,
    val channelsByJoint: Array<GlbAnimChannel?>
)

data class GlbSkinnedModel(
    val assetPath: String,
    val vertices: FloatArray,
    val indices: IntArray,
    val jointNames: Array<String>,
    val parentIndices: IntArray,
    val bindTranslations: FloatArray,
    val bindRotations: FloatArray,
    val inverseBindMatrices: FloatArray,
    val animations: Map<String, GlbAnimClip>,
    val isHorse: Boolean,
    val hasBakedWeapon: Boolean = false,
    val hasBakedShield: Boolean = false
) {
    val jointCount: Int get() = jointNames.size
}

/**
 * Pure-Kotlin glTF 2.0 binary (.glb) loader & skeletal animation evaluator.
 * - Computes smooth (organic) or crease-split (architectural/weapon) vertex normals when NORMAL is absent.
 * - Generates seamless meter-scale triplanar UVs when TEXCOORD_0 is absent.
 * - Computes exact inverseBindMatrices from the node hierarchy for robust skeletal skinning.
 */
object GlbAssetLoader {

    const val STATIC_STRIDE_FLOATS = 12
    const val SKINNED_STRIDE_FLOATS = 20
    const val MAX_JOINTS = 24

    // Precomputed mounted saddle pose quaternions (eliminates per-frame Quat4 allocations)
    private val MOUNT_LEG_L = eulerQuat(-0.34f, 0f, -0.44f)
    private val MOUNT_LEG_L_QX = MOUNT_LEG_L.x
    private val MOUNT_LEG_L_QY = MOUNT_LEG_L.y
    private val MOUNT_LEG_L_QZ = MOUNT_LEG_L.z
    private val MOUNT_LEG_L_QW = MOUNT_LEG_L.w

    private val MOUNT_LEG_R = eulerQuat(-0.34f, 0f, 0.44f)
    private val MOUNT_LEG_R_QX = MOUNT_LEG_R.x
    private val MOUNT_LEG_R_QY = MOUNT_LEG_R.y
    private val MOUNT_LEG_R_QZ = MOUNT_LEG_R.z
    private val MOUNT_LEG_R_QW = MOUNT_LEG_R.w

    private val MOUNT_KNEE = eulerQuat(0.52f, 0f, 0f)
    private val MOUNT_KNEE_QX = MOUNT_KNEE.x
    private val MOUNT_KNEE_QW = MOUNT_KNEE.w

    private val moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    private class ParsedGlb(
        val root: Map<String, Any>,
        val bin: ByteBuffer
    )

    private fun parseContainer(bytes: ByteArray): ParsedGlb {
        require(bytes.size >= 20) { "GLB too small: ${bytes.size}" }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.getInt(0)
        require(magic == 0x46546C67) { "Invalid GLB magic: 0x${magic.toString(16)}" }
        val jsonLen = buf.getInt(12)
        val jsonType = buf.getInt(16)
        require(jsonType == 0x4E4F534A) { "Expected JSON chunk first" }
        val jsonStr = String(bytes, 20, jsonLen, Charsets.UTF_8)
        val root = mapAdapter.fromJson(jsonStr) ?: emptyMap()

        var offset = 20 + jsonLen
        var binSlice = ByteBuffer.allocate(0).order(ByteOrder.LITTLE_ENDIAN)
        while (offset + 8 <= bytes.size) {
            val cLen = buf.getInt(offset)
            val cType = buf.getInt(offset + 4)
            val cStart = offset + 8
            if (cType == 0x004E4942 && cStart + cLen <= bytes.size) {
                binSlice = ByteBuffer.wrap(bytes, cStart, cLen).slice().order(ByteOrder.LITTLE_ENDIAN)
                break
            }
            offset = cStart + cLen
        }
        return ParsedGlb(root, binSlice)
    }

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any>.objList(key: String): List<Map<String, Any>> =
        (this[key] as? List<Map<String, Any>>) ?: emptyList()

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any>.obj(key: String): Map<String, Any>? =
        this[key] as? Map<String, Any>

    private fun Map<String, Any>.intVal(key: String, default: Int = 0): Int =
        (this[key] as? Number)?.toInt() ?: default

    private fun Map<String, Any>.intList(key: String): List<Int> {
        val raw = this[key] as? List<*> ?: return emptyList()
        return raw.mapNotNull { (it as? Number)?.toInt() }
    }

    private fun Map<String, Any>.floatList(key: String): FloatArray? {
        val raw = this[key] as? List<*> ?: return null
        val out = FloatArray(raw.size)
        for (i in raw.indices) {
            out[i] = (raw[i] as? Number)?.toFloat() ?: 0f
        }
        return out
    }

    private fun accessorByteOffset(
        accessors: List<Map<String, Any>>,
        bufferViews: List<Map<String, Any>>,
        accIdx: Int
    ): Triple<Int, Int, Int> {
        val acc = accessors[accIdx]
        val bvIdx = acc.intVal("bufferView", 0)
        val bv = bufferViews[bvIdx]
        val bvOff = bv.intVal("byteOffset", 0)
        val accOff = acc.intVal("byteOffset", 0)
        val compType = acc.intVal("componentType", 5126)
        val count = acc.intVal("count", 0)
        val byteStride = bv.intVal("byteStride", 0)
        val start = bvOff + accOff
        return Triple(start, compType, count or (byteStride shl 20))
    }

    private fun readVec3Array(
        bin: ByteBuffer,
        accessors: List<Map<String, Any>>,
        bufferViews: List<Map<String, Any>>,
        accIdx: Int
    ): FloatArray {
        val acc = accessors[accIdx]
        val bv = bufferViews[acc.intVal("bufferView", 0)]
        val count = acc.intVal("count", 0)
        val start = bv.intVal("byteOffset", 0) + acc.intVal("byteOffset", 0)
        val stride = bv.intVal("byteStride", 0).let { if (it <= 0) 12 else it }
        val out = FloatArray(count * 3)
        for (i in 0 until count) {
            val o = start + i * stride
            out[i * 3] = bin.getFloat(o)
            out[i * 3 + 1] = bin.getFloat(o + 4)
            out[i * 3 + 2] = bin.getFloat(o + 8)
        }
        return out
    }

    private fun readFloatArray(
        bin: ByteBuffer,
        accessors: List<Map<String, Any>>,
        bufferViews: List<Map<String, Any>>,
        accIdx: Int,
        components: Int
    ): FloatArray {
        val acc = accessors[accIdx]
        val bv = bufferViews[acc.intVal("bufferView", 0)]
        val count = acc.intVal("count", 0)
        val start = bv.intVal("byteOffset", 0) + acc.intVal("byteOffset", 0)
        val stride = bv.intVal("byteStride", 0).let { if (it <= 0) components * 4 else it }
        val out = FloatArray(count * components)
        for (i in 0 until count) {
            val o = start + i * stride
            for (c in 0 until components) {
                out[i * components + c] = bin.getFloat(o + c * 4)
            }
        }
        return out
    }

    private fun readJointIndicesArray(
        bin: ByteBuffer,
        accessors: List<Map<String, Any>>,
        bufferViews: List<Map<String, Any>>,
        accIdx: Int
    ): FloatArray {
        val acc = accessors[accIdx]
        val bv = bufferViews[acc.intVal("bufferView", 0)]
        val count = acc.intVal("count", 0)
        val compType = acc.intVal("componentType", 5123)
        val start = bv.intVal("byteOffset", 0) + acc.intVal("byteOffset", 0)
        val defaultStride = if (compType == 5121) 4 else 8
        val stride = bv.intVal("byteStride", 0).let { if (it <= 0) defaultStride else it }
        val out = FloatArray(count * 4)
        for (i in 0 until count) {
            val o = start + i * stride
            for (c in 0 until 4) {
                val j = if (compType == 5121) {
                    (bin.get(o + c).toInt() and 0xFF)
                } else {
                    (bin.getShort(o + c * 2).toInt() and 0xFFFF)
                }
                out[i * 4 + c] = j.toFloat()
            }
        }
        return out
    }

    private fun readIndicesArray(
        bin: ByteBuffer,
        accessors: List<Map<String, Any>>,
        bufferViews: List<Map<String, Any>>,
        accIdx: Int
    ): IntArray {
        val acc = accessors[accIdx]
        val bv = bufferViews[acc.intVal("bufferView", 0)]
        val count = acc.intVal("count", 0)
        val compType = acc.intVal("componentType", 5125)
        val start = bv.intVal("byteOffset", 0) + acc.intVal("byteOffset", 0)
        val out = IntArray(count)
        when (compType) {
            5125 -> for (i in 0 until count) out[i] = bin.getInt(start + i * 4)
            5123 -> for (i in 0 until count) out[i] = bin.getShort(start + i * 2).toInt() and 0xFFFF
            5121 -> for (i in 0 until count) out[i] = bin.get(start + i).toInt() and 0xFF
        }
        return out
    }

    private fun computeNodeWorldMatrices(nodes: List<Map<String, Any>>): Array<FloatArray> {
        val n = nodes.size
        val parent = IntArray(n) { -1 }
        for (i in 0 until n) {
            for (c in nodes[i].intList("children")) {
                if (c in 0 until n) parent[c] = i
            }
        }
        val locals = Array(n) { i ->
            val node = nodes[i]
            val explicitMat = node.floatList("matrix")
            if (explicitMat != null && explicitMat.size == 16) {
                explicitMat
            } else {
                val t = node.floatList("translation")
                val r = node.floatList("rotation")
                val s = node.floatList("scale")
                composeTrs(
                    t?.getOrNull(0) ?: 0f, t?.getOrNull(1) ?: 0f, t?.getOrNull(2) ?: 0f,
                    r?.getOrNull(0) ?: 0f, r?.getOrNull(1) ?: 0f, r?.getOrNull(2) ?: 0f, r?.getOrNull(3) ?: 1f,
                    s?.getOrNull(0) ?: 1f, s?.getOrNull(1) ?: 1f, s?.getOrNull(2) ?: 1f
                )
            }
        }
        val worlds = arrayOfNulls<FloatArray>(n)
        fun resolve(idx: Int): FloatArray {
            worlds[idx]?.let { return it }
            val p = parent[idx]
            val res = if (p < 0) {
                locals[idx].copyOf()
            } else {
                val out = FloatArray(16)
                mulMat4(resolve(p), locals[idx], out)
                out
            }
            worlds[idx] = res
            return res
        }
        return Array(n) { resolve(it) }
    }

    fun loadStaticGlb(
        bytes: ByteArray,
        smoothOrganic: Boolean = false,
        uvScale: Float = 0.55f,
        overrideMatLayer: Float? = null,
        colorMulR: Float = 1f,
        colorMulG: Float = 1f,
        colorMulB: Float = 1f,
        assetHint: String = ""
    ): FloatArray {
        val out = ArrayList<Float>(2048)
        appendStaticGlb(
            outVerts = out,
            bytes = bytes,
            smoothOrganic = smoothOrganic,
            uvScale = uvScale,
            overrideMatLayer = overrideMatLayer,
            colorMulR = colorMulR,
            colorMulG = colorMulG,
            colorMulB = colorMulB,
            assetHint = assetHint
        )
        return out.toFloatArray()
    }

    fun appendStaticGlb(
        outVerts: MutableList<Float>,
        bytes: ByteArray,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        offsetZ: Float = 0f,
        yawRad: Float = 0f,
        pitchRad: Float = 0f,
        rollRad: Float = 0f,
        scaleX: Float = 1f,
        scaleY: Float = 1f,
        scaleZ: Float = 1f,
        uvScale: Float = 0.55f,
        smoothOrganic: Boolean = false,
        overrideMatLayer: Float? = null,
        colorMulR: Float = 1f,
        colorMulG: Float = 1f,
        colorMulB: Float = 1f,
        assetHint: String = ""
    ) {
        val parsed = parseContainer(bytes)
        val root = parsed.root
        val bin = parsed.bin
        val nodes = root.objList("nodes")
        val meshes = root.objList("meshes")
        val accessors = root.objList("accessors")
        val bufferViews = root.objList("bufferViews")
        val materials = root.objList("materials")
        val worldMats = computeNodeWorldMatrices(nodes)

        // Compose placement transform: translate * rotY(yaw) * rotX(pitch) * rotZ(roll) * scale
        val placeMat = composeEulerTransform(offsetX, offsetY, offsetZ, yawRad, pitchRad, rollRad, scaleX, scaleY, scaleZ)
        val combinedMat = FloatArray(16)

        val meshNodePairs = ArrayList<Pair<Int, FloatArray>>()
        for (ni in nodes.indices) {
            val meshIdx = nodes[ni]["mesh"] as? Number ?: continue
            mulMat4(placeMat, worldMats[ni], combinedMat)
            meshNodePairs.add(meshIdx.toInt() to combinedMat.copyOf())
        }
        if (meshNodePairs.isEmpty() && meshes.isNotEmpty()) {
            for (mi in meshes.indices) {
                meshNodePairs.add(mi to placeMat.copyOf())
            }
        }

        // Accumulate smooth normals across vertex positions if organic
        val smoothNormalMap = if (smoothOrganic) HashMap<Long, FloatArray>(1024) else null

        data class TriPrim(
            val positions: FloatArray,
            val indices: IntArray,
            val matLayer: Float,
            val nodeMat: FloatArray
        )

        val primList = ArrayList<TriPrim>(16)
        for ((meshIdx, nodeMat) in meshNodePairs) {
            val mesh = meshes.getOrNull(meshIdx) ?: continue
            val prims = mesh.objList("primitives")
            for (prim in prims) {
                val attrs = prim.obj("attributes") ?: continue
                val posAccIdx = attrs["POSITION"] as? Number ?: continue
                val rawPos = readVec3Array(bin, accessors, bufferViews, posAccIdx.toInt())
                val vCount = rawPos.size / 3
                val worldPos = FloatArray(rawPos.size)
                for (vi in 0 until vCount) {
                    transformPoint(nodeMat, rawPos[vi * 3], rawPos[vi * 3 + 1], rawPos[vi * 3 + 2], worldPos, vi * 3)
                }
                val idxAccNum = prim["indices"] as? Number
                val idxArr = if (idxAccNum != null) {
                    readIndicesArray(bin, accessors, bufferViews, idxAccNum.toInt())
                } else {
                    IntArray(vCount) { it }
                }

                val matIdx = (prim["material"] as? Number)?.toInt()
                val matName = if (matIdx != null) materials.getOrNull(matIdx)?.get("name") as? String else null
                val layer = overrideMatLayer ?: when {
                    matName == null && assetHint.contains("rock", ignoreCase = true) -> PbrMaterialBank.MAT_ROCK_SAND
                    matName == "limestone" && assetHint.contains("rock", ignoreCase = true) -> PbrMaterialBank.MAT_ROCK_SAND
                    (matName == "red_wool" || matName == "ochre_wool") && assetHint.contains("buildings/", ignoreCase = true) -> PbrMaterialBank.MAT_ROOF_SHINGLE
                    assetHint.contains("shield", ignoreCase = true) && matName?.endsWith("_wool", ignoreCase = true) == true -> PbrMaterialBank.MAT_CLOTH
                    else -> PbrMaterialBank.matLayerForGlbMaterial(matName)
                }

                if (smoothNormalMap != null) {
                    var t = 0
                    while (t + 2 < idxArr.size) {
                        val i0 = idxArr[t]; val i1 = idxArr[t + 1]; val i2 = idxArr[t + 2]
                        t += 3
                        val ax = worldPos[i0 * 3]; val ay = worldPos[i0 * 3 + 1]; val az = worldPos[i0 * 3 + 2]
                        val bx = worldPos[i1 * 3]; val by = worldPos[i1 * 3 + 1]; val bz = worldPos[i1 * 3 + 2]
                        val cx = worldPos[i2 * 3]; val cy = worldPos[i2 * 3 + 1]; val cz = worldPos[i2 * 3 + 2]
                        val e1x = bx - ax; val e1y = by - ay; val e1z = bz - az
                        val e2x = cx - ax; val e2y = cy - ay; val e2z = cz - az
                        val fnx = e1y * e2z - e1z * e2y
                        val fny = e1z * e2x - e1x * e2z
                        val fnz = e1x * e2y - e1y * e2x
                        for (vIdx in intArrayOf(i0, i1, i2)) {
                            val key = posKey(worldPos[vIdx * 3], worldPos[vIdx * 3 + 1], worldPos[vIdx * 3 + 2])
                            val acc = smoothNormalMap.getOrPut(key) { FloatArray(3) }
                            acc[0] += fnx; acc[1] += fny; acc[2] += fnz
                        }
                    }
                }
                primList.add(TriPrim(worldPos, idxArr, layer, nodeMat))
            }
        }

        // For non-organic architectural/weapon meshes, perform crease-angle smoothing (dot >= 0.58)
        for (prim in primList) {
            val pos = prim.positions
            val idxArr = prim.indices
            val triCount = idxArr.size / 3
            val faceNormals = FloatArray(triCount * 3)
            for (ti in 0 until triCount) {
                val i0 = idxArr[ti * 3]; val i1 = idxArr[ti * 3 + 1]; val i2 = idxArr[ti * 3 + 2]
                val ax = pos[i0 * 3]; val ay = pos[i0 * 3 + 1]; val az = pos[i0 * 3 + 2]
                val bx = pos[i1 * 3]; val by = pos[i1 * 3 + 1]; val bz = pos[i1 * 3 + 2]
                val cx = pos[i2 * 3]; val cy = pos[i2 * 3 + 1]; val cz = pos[i2 * 3 + 2]
                val e1x = bx - ax; val e1y = by - ay; val e1z = bz - az
                val e2x = cx - ax; val e2y = cy - ay; val e2z = cz - az
                var nx = e1y * e2z - e1z * e2y
                var ny = e1z * e2x - e1x * e2z
                var nz = e1x * e2y - e1y * e2x
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
                faceNormals[ti * 3] = nx / len
                faceNormals[ti * 3 + 1] = ny / len
                faceNormals[ti * 3 + 2] = nz / len
            }

            // Group triangles per vertex key for crease smoothing
            val vertToTris = if (!smoothOrganic) HashMap<Long, MutableList<Int>>(pos.size / 3) else null
            if (vertToTris != null) {
                for (ti in 0 until triCount) {
                    for (k in 0 until 3) {
                        val vi = idxArr[ti * 3 + k]
                        val key = posKey(pos[vi * 3], pos[vi * 3 + 1], pos[vi * 3 + 2])
                        vertToTris.getOrPut(key) { ArrayList(4) }.add(ti)
                    }
                }
            }

            for (ti in 0 until triCount) {
                val fnx = faceNormals[ti * 3]
                val fny = faceNormals[ti * 3 + 1]
                val fnz = faceNormals[ti * 3 + 2]
                val ax = abs(fnx); val ay = abs(fny); val az = abs(fnz)

                for (k in 0 until 3) {
                    val vi = idxArr[ti * 3 + k]
                    val px = pos[vi * 3]
                    val py = pos[vi * 3 + 1]
                    val pz = pos[vi * 3 + 2]

                    var nx = fnx; var ny = fny; var nz = fnz
                    if (smoothNormalMap != null) {
                        val s = smoothNormalMap[posKey(px, py, pz)]
                        if (s != null) {
                            val len = sqrt(s[0] * s[0] + s[1] * s[1] + s[2] * s[2]).coerceAtLeast(1e-6f)
                            nx = s[0] / len; ny = s[1] / len; nz = s[2] / len
                        }
                    } else if (vertToTris != null) {
                        val neighbors = vertToTris[posKey(px, py, pz)]
                        if (neighbors != null && neighbors.size > 1) {
                            var sx = 0f; var sy = 0f; var sz = 0f
                            for (nti in neighbors) {
                                val nfx = faceNormals[nti * 3]
                                val nfy = faceNormals[nti * 3 + 1]
                                val nfz = faceNormals[nti * 3 + 2]
                                if (nfx * fnx + nfy * fny + nfz * fnz >= 0.58f) {
                                    sx += nfx; sy += nfy; sz += nfz
                                }
                            }
                            val len = sqrt(sx * sx + sy * sy + sz * sz)
                            if (len > 1e-5f) {
                                nx = sx / len; ny = sy / len; nz = sz / len
                            }
                        }
                    }

                    // Dominant triplanar UV in meter-scale world/local space
                    val u: Float; val v: Float
                    if (ay >= ax && ay >= az) {
                        u = px * uvScale; v = pz * uvScale
                    } else if (ax >= az) {
                        u = pz * uvScale; v = -py * uvScale
                    } else {
                        u = px * uvScale; v = -py * uvScale
                    }

                    val normalAo = (0.76f + 0.24f * ((ny + 1f) * 0.5f)).coerceIn(0.74f, 1.02f)
                    outVerts.add(px); outVerts.add(py); outVerts.add(pz)
                    outVerts.add(nx); outVerts.add(ny); outVerts.add(nz)
                    outVerts.add(u); outVerts.add(v)
                    outVerts.add(colorMulR * normalAo); outVerts.add(colorMulG * normalAo); outVerts.add(colorMulB * normalAo)
                    outVerts.add(prim.matLayer)
                }
            }
        }
    }

    fun loadSkinnedGlb(bytes: ByteArray, assetPath: String): GlbSkinnedModel {
        val parsed = parseContainer(bytes)
        val root = parsed.root
        val bin = parsed.bin
        val nodes = root.objList("nodes")
        val meshes = root.objList("meshes")
        val accessors = root.objList("accessors")
        val bufferViews = root.objList("bufferViews")
        val materials = root.objList("materials")
        val skins = root.objList("skins")
        val animationsList = root.objList("animations")

        val isHorse = assetPath.contains("horses/")
        val skin = skins.firstOrNull() ?: error("No skin in $assetPath")
        val jointNodeIndices = skin.intList("joints")
        val jCount = jointNodeIndices.size.coerceAtMost(MAX_JOINTS)

        val nodeToJoint = HashMap<Int, Int>(jCount * 2)
        val jointNames = Array(jCount) { ji ->
            val ni = jointNodeIndices[ji]
            nodeToJoint[ni] = ji
            (nodes[ni]["name"] as? String) ?: "joint_$ji"
        }

        val parentIndices = IntArray(jCount) { -1 }
        for (ji in 0 until jCount) {
            val ni = jointNodeIndices[ji]
            for (childNi in nodes[ni].intList("children")) {
                val childJi = nodeToJoint[childNi]
                if (childJi != null) {
                    parentIndices[childJi] = ji
                }
            }
        }

        val bindTranslations = FloatArray(jCount * 3)
        val bindRotations = FloatArray(jCount * 4)
        for (ji in 0 until jCount) {
            val node = nodes[jointNodeIndices[ji]]
            val t = node.floatList("translation")
            val r = node.floatList("rotation")
            bindTranslations[ji * 3] = t?.getOrNull(0) ?: 0f
            bindTranslations[ji * 3 + 1] = t?.getOrNull(1) ?: 0f
            bindTranslations[ji * 3 + 2] = t?.getOrNull(2) ?: 0f
            bindRotations[ji * 4] = r?.getOrNull(0) ?: 0f
            bindRotations[ji * 4 + 1] = r?.getOrNull(1) ?: 0f
            bindRotations[ji * 4 + 2] = r?.getOrNull(2) ?: 0f
            bindRotations[ji * 4 + 3] = r?.getOrNull(3) ?: 1f
        }

        // Compute exact inverseBindMatrices directly from joint hierarchy bind pose
        val bindLocal = FloatArray(16)
        val bindWorlds = FloatArray(jCount * 16)
        val inverseBindMatrices = FloatArray(jCount * 16)
        for (ji in 0 until jCount) {
            composeTrsInto(
                bindTranslations[ji * 3], bindTranslations[ji * 3 + 1], bindTranslations[ji * 3 + 2],
                bindRotations[ji * 4], bindRotations[ji * 4 + 1], bindRotations[ji * 4 + 2], bindRotations[ji * 4 + 3],
                1f, 1f, 1f,
                bindLocal, 0
            )
            val p = parentIndices[ji]
            if (p < 0) {
                bindLocal.copyInto(bindWorlds, ji * 16)
            } else {
                mulMat4Off(bindWorlds, p * 16, bindLocal, 0, bindWorlds, ji * 16)
            }
            invertRigidAffineMat4(bindWorlds, ji * 16, inverseBindMatrices, ji * 16)
        }

        // Parse animations (rotation channels)
        val animMap = LinkedHashMap<String, GlbAnimClip>(animationsList.size)
        for (anim in animationsList) {
            val animName = (anim["name"] as? String) ?: continue
            val samplers = anim.objList("samplers")
            val channels = anim.objList("channels")
            val byJoint = arrayOfNulls<GlbAnimChannel>(jCount)
            var maxDur = 0f
            for (ch in channels) {
                val target = ch.obj("target") ?: continue
                val path = target["path"] as? String ?: continue
                if (path != "rotation") continue
                val nodeIdx = (target["node"] as? Number)?.toInt() ?: continue
                val ji = nodeToJoint[nodeIdx] ?: continue
                val samplerIdx = (ch["sampler"] as? Number)?.toInt() ?: continue
                val sampler = samplers.getOrNull(samplerIdx) ?: continue
                val inAcc = (sampler["input"] as? Number)?.toInt() ?: continue
                val outAcc = (sampler["output"] as? Number)?.toInt() ?: continue
                val times = readFloatArray(bin, accessors, bufferViews, inAcc, 1)
                val rots = readFloatArray(bin, accessors, bufferViews, outAcc, 4)
                val dur = if (times.isNotEmpty()) times.maxOrNull() ?: 0f else 0f
                if (dur > maxDur) maxDur = dur
                byJoint[ji] = GlbAnimChannel(ji, times, rots, dur)
            }
            animMap[animName] = GlbAnimClip(animName, maxDur.coerceAtLeast(0.01f), byJoint)
        }

        // Replace the bundled GLBs' primitive box-and-sphere meshes with anatomically sculpted
        // 14th-century medieval soldiers and paired-leg warhorses bound directly to this skeleton.
        val (sculptedVerts, sculptedIndices) = if (isHorse) {
            MedievalCharacterSculptor.buildHorse(
                assetPath = assetPath,
                jointNames = jointNames,
                parentIndices = parentIndices,
                bindTranslations = bindTranslations,
                bindRotations = bindRotations
            )
        } else {
            MedievalCharacterSculptor.buildHumanoid(
                assetPath = assetPath,
                jointNames = jointNames,
                parentIndices = parentIndices,
                bindTranslations = bindTranslations,
                bindRotations = bindRotations
            )
        }

        return GlbSkinnedModel(
            assetPath = assetPath,
            vertices = sculptedVerts,
            indices = sculptedIndices,
            jointNames = jointNames,
            parentIndices = parentIndices,
            bindTranslations = bindTranslations,
            bindRotations = bindRotations,
            inverseBindMatrices = inverseBindMatrices,
            animations = animMap,
            isHorse = isHorse,
            hasBakedWeapon = false,
            hasBakedShield = false
        )
    }

    /**
     * Zero-allocation skeletal animation evaluator.
     * Computes `outSkinMats[j] = worldJoint[j] * inverseBindMatrix[j]` for every joint (column-major mat4).
     * When [mountedRider] is true on a humanoid rig, applies natural equestrian straddle & knee bend.
     */
    fun evaluateJointMatrices(
        model: GlbSkinnedModel,
        clipName: String,
        timeSec: Float,
        loop: Boolean,
        scratchLocal: FloatArray,
        scratchWorld: FloatArray,
        outSkinMats: FloatArray,
        mountedRider: Boolean = false,
        gallopRollRad: Float = 0f,
        playbackRate: Float = 1f,
        outRightHandMat: FloatArray? = null,
        outLeftHandMat: FloatArray? = null,
        prevClipName: String? = null,
        prevTimeSec: Float = 0f,
        prevLoop: Boolean = true,
        blendWeight: Float = 1f,
        prevPlaybackRate: Float = 1f
    ) {
        val jCount = model.jointCount
        val clip = model.animations[clipName]
            ?: model.animations["idle"]
            ?: model.animations.values.firstOrNull()

        val dur = clip?.duration ?: 1f
        val rawT = timeSec * playbackRate
        val evalTime = if (loop) {
            val m = rawT % dur
            if (m < 0f) m + dur else m
        } else {
            rawT.coerceIn(0f, dur)
        }

        val doBlend = prevClipName != null && prevClipName != clipName && blendWeight < 0.999f
        val prevClip = if (doBlend) {
            model.animations[prevClipName] ?: model.animations["idle"]
        } else null
        val prevDur = prevClip?.duration ?: 1f
        val prevRawT = prevTimeSec * prevPlaybackRate
        val prevEvalTime = if (prevLoop) {
            val m = prevRawT % prevDur
            if (m < 0f) m + prevDur else m
        } else {
            prevRawT.coerceIn(0f, prevDur)
        }
        val bw = if (prevClip != null) blendWeight.coerceIn(0f, 1f) else 1f
        val invBw = 1f - bw

        for (ji in 0 until jCount) {
            var tx = model.bindTranslations[ji * 3]
            var ty = model.bindTranslations[ji * 3 + 1]
            var tz = model.bindTranslations[ji * 3 + 2]
            var qx = model.bindRotations[ji * 4]
            var qy = model.bindRotations[ji * 4 + 1]
            var qz = model.bindRotations[ji * 4 + 2]
            var qw = model.bindRotations[ji * 4 + 3]

            val ch = clip?.channelsByJoint?.getOrNull(ji)
            if (ch != null && ch.times.isNotEmpty()) {
                val ts = ch.times
                val rs = ch.rotations
                if (ts.size == 1 || evalTime <= ts[0]) {
                    qx = rs[0]; qy = rs[1]; qz = rs[2]; qw = rs[3]
                } else if (evalTime >= ts[ts.lastIndex]) {
                    val last = (ts.lastIndex) * 4
                    qx = rs[last]; qy = rs[last + 1]; qz = rs[last + 2]; qw = rs[last + 3]
                } else {
                    var k = 0
                    while (k + 1 < ts.size && evalTime > ts[k + 1]) k++
                    val t0 = ts[k]; val t1 = ts[k + 1]
                    val f = ((evalTime - t0) / (t1 - t0).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
                    val a = k * 4; val b = (k + 1) * 4
                    var bx = rs[b]; var by = rs[b + 1]; var bz = rs[b + 2]; var bwq = rs[b + 3]
                    val dot = rs[a] * bx + rs[a + 1] * by + rs[a + 2] * bz + rs[a + 3] * bwq
                    if (dot < 0f) {
                        bx = -bx; by = -by; bz = -bz; bwq = -bwq
                    }
                    qx = rs[a] + (bx - rs[a]) * f
                    qy = rs[a + 1] + (by - rs[a + 1]) * f
                    qz = rs[a + 2] + (bz - rs[a + 2]) * f
                    qw = rs[a + 3] + (bwq - rs[a + 3]) * f
                    val qLen = sqrt(qx * qx + qy * qy + qz * qz + qw * qw).coerceAtLeast(1e-6f)
                    qx /= qLen; qy /= qLen; qz /= qLen; qw /= qLen
                }
            }

            if (prevClip != null) {
                var pqx = model.bindRotations[ji * 4]
                var pqy = model.bindRotations[ji * 4 + 1]
                var pqz = model.bindRotations[ji * 4 + 2]
                var pqw = model.bindRotations[ji * 4 + 3]
                val pch = prevClip.channelsByJoint.getOrNull(ji)
                if (pch != null && pch.times.isNotEmpty()) {
                    val ts = pch.times
                    val rs = pch.rotations
                    if (ts.size == 1 || prevEvalTime <= ts[0]) {
                        pqx = rs[0]; pqy = rs[1]; pqz = rs[2]; pqw = rs[3]
                    } else if (prevEvalTime >= ts[ts.lastIndex]) {
                        val last = ts.lastIndex * 4
                        pqx = rs[last]; pqy = rs[last + 1]; pqz = rs[last + 2]; pqw = rs[last + 3]
                    } else {
                        var k = 0
                        while (k + 1 < ts.size && prevEvalTime > ts[k + 1]) k++
                        val t0 = ts[k]; val t1 = ts[k + 1]
                        val f = ((prevEvalTime - t0) / (t1 - t0).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
                        val a = k * 4; val b = (k + 1) * 4
                        var bx = rs[b]; var by = rs[b + 1]; var bz = rs[b + 2]; var bwq = rs[b + 3]
                        if (rs[a] * bx + rs[a + 1] * by + rs[a + 2] * bz + rs[a + 3] * bwq < 0f) {
                            bx = -bx; by = -by; bz = -bz; bwq = -bwq
                        }
                        pqx = rs[a] + (bx - rs[a]) * f
                        pqy = rs[a + 1] + (by - rs[a + 1]) * f
                        pqz = rs[a + 2] + (bz - rs[a + 2]) * f
                        pqw = rs[a + 3] + (bwq - rs[a + 3]) * f
                        val qLen = sqrt(pqx * pqx + pqy * pqy + pqz * pqz + pqw * pqw).coerceAtLeast(1e-6f)
                        pqx /= qLen; pqy /= qLen; pqz /= qLen; pqw /= qLen
                    }
                }
                if (pqx * qx + pqy * qy + pqz * qz + pqw * qw < 0f) {
                    pqx = -pqx; pqy = -pqy; pqz = -pqz; pqw = -pqw
                }
                qx = pqx * invBw + qx * bw
                qy = pqy * invBw + qy * bw
                qz = pqz * invBw + qz * bw
                qw = pqw * invBw + qw * bw
                val qLen = sqrt(qx * qx + qy * qy + qz * qz + qw * qw).coerceAtLeast(1e-6f)
                qx /= qLen; qy /= qLen; qz /= qLen; qw /= qLen
            }

            if (ji == 1 && clip != null) {
                val u = (evalTime / dur.coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
                var dx = 0f; var dy = 0f; var dz = 0f
                val piF = PI.toFloat()
                val twoPi = (PI * 2.0).toFloat()
                if (!model.isHorse) {
                    when (clipName) {
                        "walk" -> {
                            dy = -abs(cos(u * twoPi)) * 0.036f + 0.012f
                            dx = sin(u * twoPi) * 0.022f
                        }
                        "run" -> {
                            dy = sin(u * twoPi * 2f - 0.8f) * 0.058f
                            dx = sin(u * twoPi) * 0.026f
                            dz = 0.03f
                        }
                        "sword_slash", "attack" -> {
                            val lunge = sin(u * piF)
                            dz = lunge * 0.14f
                            dy = -lunge * 0.055f
                        }
                        "cavalry_slash" -> {
                            val lunge = sin(u * piF)
                            dx = lunge * 0.06f
                            dy = -lunge * 0.03f
                        }
                        "cavalry_couch" -> {
                            dy = -0.04f + sin(u * twoPi) * 0.018f
                            dz = 0.06f
                        }
                        "overhead_strike" -> {
                            if (u < 0.42f) {
                                dy = (u / 0.42f) * 0.045f
                                dz = -(u / 0.42f) * 0.05f
                            } else {
                                val s = ((u - 0.42f) / 0.58f)
                                dy = -sin(s * piF) * 0.095f
                                dz = sin(s * piF) * 0.15f
                            }
                        }
                        "spear_thrust" -> {
                            val lunge = if (u < 0.30f) -(u / 0.30f) * 0.06f else sin(((u - 0.30f) / 0.70f) * piF) * 0.22f
                            dz = lunge
                            dy = -max(0f, lunge) * 0.28f
                        }
                        "brace_spear" -> {
                            dy = -0.18f
                            dz = 0.04f
                        }
                        "javelin_throw" -> {
                            val snap = if (u < 0.42f) -(u / 0.42f) * 0.08f else sin(((u - 0.42f) / 0.58f) * piF) * 0.16f
                            dz = snap
                            dy = -abs(snap) * 0.25f
                        }
                        "block" -> {
                            dy = -0.065f
                            dz = -0.03f
                        }
                        "bow" -> {
                            dy = -0.025f
                            if (u > 0.72f) dz = -sin(((u - 0.72f) / 0.28f) * piF) * 0.035f
                        }
                        "crossbow" -> {
                            dy = if (u < 0.34f) -0.08f * sin((u / 0.34f) * piF) else -0.03f
                            if (u > 0.72f) dz = -sin(((u - 0.72f) / 0.28f) * piF) * 0.07f
                        }
                        "hit" -> {
                            val flinch = sin(u * piF)
                            dz = -flinch * 0.14f
                            dy = -flinch * 0.05f
                        }
                        "death" -> {
                            val drop = u.pow(0.85f)
                            dy = -drop * 0.78f
                            dz = -drop * 0.18f
                        }
                        "mount" -> {
                            dy = sin(u * twoPi) * 0.022f
                        }
                    }
                } else {
                    when (clipName) {
                        "walk" -> dy = sin(u * twoPi * 2f) * 0.022f
                        "trot" -> dy = sin(u * twoPi * 2f) * 0.048f
                        "canter" -> dy = sin(u * twoPi) * 0.068f
                        "gallop" -> {
                            dy = sin(u * twoPi) * 0.095f
                            dx = cos(u * twoPi) * 0.045f
                        }
                        "hit" -> {
                            val flinch = sin(u * piF)
                            dy = flinch * 0.06f
                            dx = -flinch * 0.08f
                        }
                        "death" -> {
                            val drop = u.pow(0.85f)
                            dy = -drop * 0.64f
                            dz = -drop * 0.10f
                        }
                    }
                }
                if (prevClip != null) {
                    val pu = (prevEvalTime / prevDur.coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
                    var pdy = 0f; var pdz = 0f
                    if (!model.isHorse) {
                        when (prevClipName) {
                            "brace_spear" -> { pdy = -0.18f; pdz = 0.04f }
                            "block" -> { pdy = -0.065f; pdz = -0.03f }
                            "hit" -> { pdz = -sin(pu * piF) * 0.14f; pdy = -sin(pu * piF) * 0.05f }
                            "cavalry_couch" -> { pdy = -0.04f; pdz = 0.06f }
                        }
                    }
                    dx *= bw
                    dy = pdy * invBw + dy * bw
                    dz = pdz * invBw + dz * bw
                }
                tx += dx; ty += dy; tz += dz
            }

            if (mountedRider && !model.isHorse) {
                // Humanoid rig (+Z forward, +X lateral): apply realistic saddle posture & straddle
                when (ji) {
                    1 -> {
                        // pelvis: lower slightly onto horse saddle and lean subtly with gallop roll
                        ty -= 0.14f
                        val half = gallopRollRad * 0.45f
                        val sx = sin(half); val cx = cos(half)
                        val nx = qx * cx + qw * sx
                        val ny = qy * cx + qz * sx
                        val nz = qz * cx - qy * sx
                        val nw = qw * cx - qx * sx
                        qx = nx; qy = ny; qz = nz; qw = nw
                    }
                    14 -> {
                        // upper_leg_l (-X side): splay outward (rotZ -0.44) & forward (-0.34 around X)
                        qx = MOUNT_LEG_L_QX; qy = MOUNT_LEG_L_QY; qz = MOUNT_LEG_L_QZ; qw = MOUNT_LEG_L_QW
                    }
                    17 -> {
                        // upper_leg_r (+X side): splay outward (rotZ +0.44) & forward (-0.34 around X)
                        qx = MOUNT_LEG_R_QX; qy = MOUNT_LEG_R_QY; qz = MOUNT_LEG_R_QZ; qw = MOUNT_LEG_R_QW
                    }
                    15, 18 -> {
                        // lower_leg_l/r: bend knees backward cleanly into stirrups (+0.52 around X)
                        qx = MOUNT_KNEE_QX; qy = 0f; qz = 0f; qw = MOUNT_KNEE_QW
                    }
                }
            }

            composeTrsInto(tx, ty, tz, qx, qy, qz, qw, 1f, 1f, 1f, scratchLocal, 0)
            val parent = model.parentIndices[ji]
            if (parent < 0) {
                scratchLocal.copyInto(scratchWorld, ji * 16, 0, 16)
            } else {
                mulMat4Off(scratchWorld, parent * 16, scratchLocal, 0, scratchWorld, ji * 16)
            }
            mulMat4Off(scratchWorld, ji * 16, model.inverseBindMatrices, ji * 16, outSkinMats, ji * 16)
        }
        if (outRightHandMat != null && jCount > 13) {
            outSkinMats.copyInto(outRightHandMat, 0, 13 * 16, 14 * 16)
        }
        if (outLeftHandMat != null && jCount > 9) {
            outSkinMats.copyInto(outLeftHandMat, 0, 9 * 16, 10 * 16)
        }
    }

    private fun posKey(x: Float, y: Float, z: Float): Long {
        val ix = (x * 2000f).roundToLong() and 0x1FFFFFL
        val iy = (y * 2000f).roundToLong() and 0x1FFFFFL
        val iz = (z * 2000f).roundToLong() and 0x1FFFFFL
        return (ix shl 42) or (iy shl 21) or iz
    }

    private data class Quat4(val x: Float, val y: Float, val z: Float, val w: Float)

    private fun eulerQuat(rx: Float, ry: Float, rz: Float): Quat4 {
        val cx = cos(rx * 0.5f); val sx = sin(rx * 0.5f)
        val cy = cos(ry * 0.5f); val sy = sin(ry * 0.5f)
        val cz = cos(rz * 0.5f); val sz = sin(rz * 0.5f)
        return Quat4(
            sx * cy * cz - cx * sy * sz,
            cx * sy * cz + sx * cy * sz,
            cx * cy * sz - sx * sy * cz,
            cx * cy * cz + sx * sy * sz
        )
    }

    private fun composeTrs(
        tx: Float, ty: Float, tz: Float,
        qx: Float, qy: Float, qz: Float, qw: Float,
        sx: Float, sy: Float, sz: Float
    ): FloatArray {
        val m = FloatArray(16)
        composeTrsInto(tx, ty, tz, qx, qy, qz, qw, sx, sy, sz, m, 0)
        return m
    }

    private fun composeTrsInto(
        tx: Float, ty: Float, tz: Float,
        qx: Float, qy: Float, qz: Float, qw: Float,
        sx: Float, sy: Float, sz: Float,
        m: FloatArray, off: Int
    ) {
        val x2 = qx + qx; val y2 = qy + qy; val z2 = qz + qz
        val xx = qx * x2; val xy = qx * y2; val xz = qx * z2
        val yy = qy * y2; val yz = qy * z2; val zz = qz * z2
        val wx = qw * x2; val wy = qw * y2; val wz = qw * z2

        m[off + 0] = (1f - (yy + zz)) * sx
        m[off + 1] = (xy + wz) * sx
        m[off + 2] = (xz - wy) * sx
        m[off + 3] = 0f

        m[off + 4] = (xy - wz) * sy
        m[off + 5] = (1f - (xx + zz)) * sy
        m[off + 6] = (yz + wx) * sy
        m[off + 7] = 0f

        m[off + 8] = (xz + wy) * sz
        m[off + 9] = (yz - wx) * sz
        m[off + 10] = (1f - (xx + yy)) * sz
        m[off + 11] = 0f

        m[off + 12] = tx
        m[off + 13] = ty
        m[off + 14] = tz
        m[off + 15] = 1f
    }

    private fun composeEulerTransform(
        tx: Float, ty: Float, tz: Float,
        yawY: Float, pitchX: Float, rollZ: Float,
        sx: Float, sy: Float, sz: Float
    ): FloatArray {
        val cy = cos(yawY); val syaw = sin(yawY)
        val cp = cos(pitchX); val sp = sin(pitchX)
        val cr = cos(rollZ); val sr = sin(rollZ)
        val m = FloatArray(16)
        // R = Ry * Rx * Rz * S
        val r00 = cy * cr + syaw * sp * sr
        val r01 = -cy * sr + syaw * sp * cr
        val r02 = syaw * cp

        val r10 = cp * sr
        val r11 = cp * cr
        val r12 = -sp

        val r20 = -syaw * cr + cy * sp * sr
        val r21 = syaw * sr + cy * sp * cr
        val r22 = cy * cp

        m[0] = r00 * sx; m[1] = r10 * sx; m[2] = r20 * sx; m[3] = 0f
        m[4] = r01 * sy; m[5] = r11 * sy; m[6] = r21 * sy; m[7] = 0f
        m[8] = r02 * sz; m[9] = r12 * sz; m[10] = r22 * sz; m[11] = 0f
        m[12] = tx; m[13] = ty; m[14] = tz; m[15] = 1f
        return m
    }

    private fun mulMat4(a: FloatArray, b: FloatArray, out: FloatArray) =
        mulMat4Off(a, 0, b, 0, out, 0)

    private fun mulMat4Off(a: FloatArray, ao: Int, b: FloatArray, bo: Int, out: FloatArray, oo: Int) {
        for (c in 0 until 4) {
            val b0 = b[bo + c * 4]
            val b1 = b[bo + c * 4 + 1]
            val b2 = b[bo + c * 4 + 2]
            val b3 = b[bo + c * 4 + 3]
            out[oo + c * 4 + 0] = a[ao + 0] * b0 + a[ao + 4] * b1 + a[ao + 8] * b2 + a[ao + 12] * b3
            out[oo + c * 4 + 1] = a[ao + 1] * b0 + a[ao + 5] * b1 + a[ao + 9] * b2 + a[ao + 13] * b3
            out[oo + c * 4 + 2] = a[ao + 2] * b0 + a[ao + 6] * b1 + a[ao + 10] * b2 + a[ao + 14] * b3
            out[oo + c * 4 + 3] = a[ao + 3] * b0 + a[ao + 7] * b1 + a[ao + 11] * b2 + a[ao + 15] * b3
        }
    }

    private fun transformPoint(m: FloatArray, x: Float, y: Float, z: Float, out: FloatArray, off: Int) {
        out[off] = m[0] * x + m[4] * y + m[8] * z + m[12]
        out[off + 1] = m[1] * x + m[5] * y + m[9] * z + m[13]
        out[off + 2] = m[2] * x + m[6] * y + m[10] * z + m[14]
    }

    private fun invertRigidAffineMat4(src: FloatArray, sOff: Int, dst: FloatArray, dOff: Int) {
        // Transpose upper-left 3x3 and invert translation for orthonormal bind pose matrices
        val r00 = src[sOff + 0]; val r10 = src[sOff + 1]; val r20 = src[sOff + 2]
        val r01 = src[sOff + 4]; val r11 = src[sOff + 5]; val r21 = src[sOff + 6]
        val r02 = src[sOff + 8]; val r12 = src[sOff + 9]; val r22 = src[sOff + 10]
        val tx = src[sOff + 12]; val ty = src[sOff + 13]; val tz = src[sOff + 14]

        dst[dOff + 0] = r00; dst[dOff + 1] = r01; dst[dOff + 2] = r02; dst[dOff + 3] = 0f
        dst[dOff + 4] = r10; dst[dOff + 5] = r11; dst[dOff + 6] = r12; dst[dOff + 7] = 0f
        dst[dOff + 8] = r20; dst[dOff + 9] = r21; dst[dOff + 10] = r22; dst[dOff + 11] = 0f
        dst[dOff + 12] = -(r00 * tx + r10 * ty + r20 * tz)
        dst[dOff + 13] = -(r01 * tx + r11 * ty + r21 * tz)
        dst[dOff + 14] = -(r02 * tx + r12 * ty + r22 * tz)
        dst[dOff + 15] = 1f
    }
}
