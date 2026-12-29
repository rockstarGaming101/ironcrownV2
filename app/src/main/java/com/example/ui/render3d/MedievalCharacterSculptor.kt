package com.example.ui.render3d

import kotlin.math.*

/**
 * High-detail procedural anatomical sculptor for 14th-century medieval soldiers and warhorses.
 *
 * Builds richly sculpted, unit-specific meshes driven by [TroopModelBlueprint] while preserving
 * 100% of each GLB's original bone hierarchy, inverseBindMatrices, and skeletal animations.
 *
 * Features sculpted facial anatomy (brow, sockets, glossy eyes, nose bridge/wings, lips, jaw, ears),
 * articulated hourglass gauntlets with fingers & thumb, rolled armor rims with brass rivet studs,
 * sabatons & rowel spurs, and chiseled equine skull/musculature/mane/hooves/stirrups with baked
 * per-vertex crevice ambient occlusion.
 *
 * Output vertex layout matches [GlbAssetLoader.SKINNED_STRIDE_FLOATS] = 20 floats:
 *   pos(3), norm(3), uv(2), color(3), matLayer(1), joints(4), weights(4)
 */
object MedievalCharacterSculptor {

    internal class Vec3(val x: Float, val y: Float, val z: Float)

    internal class LoftSample {
        var x = 0f; var y = 0f; var z = 0f
        var nx = 0f; var ny = 1f; var nz = 0f
        var ao = 1f
        var j0 = 0; var w0 = 1f
        var j1 = 0; var w1 = 0f
    }

    internal class FloatBuf(initialCap: Int) {
        private var data = FloatArray(initialCap)
        var size: Int = 0
            private set

        fun add(v: Float) {
            if (size == data.size) {
                data = data.copyOf(data.size + (data.size ushr 1).coerceAtLeast(256))
            }
            data[size++] = v
        }

        operator fun get(i: Int): Float = data[i]

        fun toFloatArray(): FloatArray = data.copyOf(size)
    }

    internal class IntBuf(initialCap: Int) {
        private var data = IntArray(initialCap)
        var size: Int = 0
            private set

        fun add(v: Int) {
            if (size == data.size) {
                data = data.copyOf(data.size + (data.size ushr 1).coerceAtLeast(256))
            }
            data[size++] = v
        }

        operator fun get(i: Int): Int = data[i]

        fun toIntArray(): IntArray = data.copyOf(size)
    }

    internal class MeshBuilder(val jCount: Int) {
        val verts = FloatBuf(6144 * GlbAssetLoader.SKINNED_STRIDE_FLOATS)
        val indices = IntBuf(12288 * 3)

        fun vtx(
            x: Float, y: Float, z: Float,
            nx: Float, ny: Float, nz: Float,
            u: Float, v: Float,
            cr: Float, cg: Float, cb: Float,
            matLayer: Float,
            j0: Int, w0: Float,
            j1: Int = j0, w1: Float = 0f,
            j2: Int = j0, w2: Float = 0f,
            j3: Int = j0, w3: Float = 0f
        ): Int {
            val idx = verts.size / GlbAssetLoader.SKINNED_STRIDE_FLOATS
            val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            val wSum = (w0 + w1 + w2 + w3).coerceAtLeast(1e-5f)
            val invW = 1f / wSum
            verts.add(x); verts.add(y); verts.add(z)
            verts.add(nx / nLen); verts.add(ny / nLen); verts.add(nz / nLen)
            verts.add(u); verts.add(v)
            verts.add(cr.coerceIn(0f, 1.3f)); verts.add(cg.coerceIn(0f, 1.3f)); verts.add(cb.coerceIn(0f, 1.3f))
            verts.add(matLayer)
            verts.add(j0.coerceIn(0, jCount - 1).toFloat())
            verts.add(j1.coerceIn(0, jCount - 1).toFloat())
            verts.add(j2.coerceIn(0, jCount - 1).toFloat())
            verts.add(j3.coerceIn(0, jCount - 1).toFloat())
            verts.add(w0 * invW); verts.add(w1 * invW); verts.add(w2 * invW); verts.add(w3 * invW)
            return idx
        }

        fun tri(a: Int, b: Int, c: Int) {
            indices.add(a); indices.add(b); indices.add(c)
        }

        fun quad(a: Int, b: Int, c: Int, d: Int) {
            indices.add(a); indices.add(b); indices.add(c)
            indices.add(a); indices.add(c); indices.add(d)
        }

        fun addLoft(
            rings: Int,
            segs: Int,
            matLayer: Float,
            cr: Float, cg: Float, cb: Float,
            uScale: Float = 1.8f,
            vScale: Float = 2.0f,
            capBottom: Boolean = true,
            capTop: Boolean = true,
            pointAndSkin: (t: Float, a: Float, out: LoftSample) -> Unit
        ) {
            val sample = LoftSample()
            val ringStart = IntArray(rings)
            for (r in 0 until rings) {
                val t = r.toFloat() / (rings - 1).coerceAtLeast(1)
                ringStart[r] = verts.size / GlbAssetLoader.SKINNED_STRIDE_FLOATS
                for (s in 0..segs) {
                    val uFrac = s.toFloat() / segs
                    val a = uFrac * (PI.toFloat() * 2f)
                    pointAndSkin(t, a, sample)
                    vtx(
                        sample.x, sample.y, sample.z,
                        sample.nx, sample.ny, sample.nz,
                        uFrac * uScale, t * vScale,
                        cr * sample.ao, cg * sample.ao, cb * sample.ao,
                        matLayer,
                        sample.j0, sample.w0, sample.j1, sample.w1
                    )
                }
            }
            for (r in 0 until rings - 1) {
                val a0 = ringStart[r]
                val b0 = ringStart[r + 1]
                for (s in 0 until segs) {
                    val i0 = a0 + s
                    val i1 = a0 + s + 1
                    val i2 = b0 + s + 1
                    val i3 = b0 + s
                    val ax = verts[i0 * 20]; val ay = verts[i0 * 20 + 1]; val az = verts[i0 * 20 + 2]
                    val e1x = verts[i1 * 20] - ax; val e1y = verts[i1 * 20 + 1] - ay; val e1z = verts[i1 * 20 + 2] - az
                    val e2x = verts[i2 * 20] - ax; val e2y = verts[i2 * 20 + 1] - ay; val e2z = verts[i2 * 20 + 2] - az
                    val fnx = e1y * e2z - e1z * e2y
                    val fny = e1z * e2x - e1x * e2z
                    val fnz = e1x * e2y - e1y * e2x
                    if (fnx * verts[i0 * 20 + 3] + fny * verts[i0 * 20 + 4] + fnz * verts[i0 * 20 + 5] >= 0f) {
                        quad(i0, i1, i2, i3)
                    } else {
                        quad(i0, i3, i2, i1)
                    }
                }
            }
            if (capBottom && rings >= 2) capRing(ringStart[0], segs, flip = true, cr, cg, cb, matLayer)
            if (capTop && rings >= 2) capRing(ringStart[rings - 1], segs, flip = false, cr, cg, cb, matLayer)
        }

        private fun capRing(start: Int, segs: Int, flip: Boolean, cr: Float, cg: Float, cb: Float, matLayer: Float) {
            var cx = 0f; var cy = 0f; var cz = 0f
            var j0 = 0; var w0 = 1f; var j1 = 0; var w1 = 0f
            for (s in 0 until segs) {
                val base = (start + s) * 20
                cx += verts[base]; cy += verts[base + 1]; cz += verts[base + 2]
                if (s == 0) {
                    j0 = verts[base + 12].toInt(); j1 = verts[base + 13].toInt()
                    w0 = verts[base + 16]; w1 = verts[base + 17]
                }
            }
            val inv = 1f / segs
            cx *= inv; cy *= inv; cz *= inv
            val b0 = start * 20
            val b1 = (start + (segs / 4).coerceAtLeast(1)) * 20
            val e1x = verts[b0] - cx; val e1y = verts[b0 + 1] - cy; val e1z = verts[b0 + 2] - cz
            val e2x = verts[b1] - cx; val e2y = verts[b1 + 1] - cy; val e2z = verts[b1 + 2] - cz
            var nx = e1y * e2z - e1z * e2y
            var ny = e1z * e2x - e1x * e2z
            var nz = e1x * e2y - e1y * e2x
            if (flip) { nx = -nx; ny = -ny; nz = -nz }
            val centerIdx = vtx(cx, cy, cz, nx, ny, nz, 0.5f, 0.5f, cr * 0.72f, cg * 0.72f, cb * 0.72f, matLayer, j0, w0, j1, w1)
            for (s in 0 until segs) {
                val i0 = start + s; val i1 = start + s + 1
                if (flip) tri(centerIdx, i1, i0) else tri(centerIdx, i0, i1)
            }
        }

        fun addBoneTube(
            pA: Vec3, pB: Vec3,
            rStartX: Float, rStartZ: Float,
            rEndX: Float, rEndZ: Float,
            jA: Int, jB: Int,
            matLayer: Float,
            cr: Float, cg: Float, cb: Float,
            rings: Int = 5,
            segs: Int = 12,
            bulgeAtMid: Float = 0f,
            bulgeCenter: Float = 0.45f,
            blendHalf: Float = 0.28f,
            uScale: Float = 1.6f,
            vScale: Float = 1.6f,
            capStart: Boolean = true,
            capEnd: Boolean = true
        ) {
            val dx = pB.x - pA.x; val dy = pB.y - pA.y; val dz = pB.z - pA.z
            val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f)
            val ux = dx / len; val uy = dy / len; val uz = dz / len
            val rx0 = 0f
            val ry0 = if (abs(uy) > 0.9f) 0f else 1f
            val rz0 = if (abs(uy) > 0.9f) 1f else 0f
            var sx = uy * rz0 - uz * ry0
            var sy = uz * rx0 - ux * rz0
            var sz = ux * ry0 - uy * rx0
            val sLen = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-4f)
            sx /= sLen; sy /= sLen; sz /= sLen
            val fx = sy * uz - sz * uy
            val fy = sz * ux - sx * uz
            val fz = sx * uy - sy * ux

            addLoft(rings, segs, matLayer, cr, cg, cb, uScale, vScale, capStart, capEnd) { t, a, out ->
                val cx = pA.x + dx * t
                val cy = pA.y + dy * t
                val cz = pA.z + dz * t
                val bell = exp(-((t - bulgeCenter) * (t - bulgeCenter)) / 0.12f) * bulgeAtMid
                val rx = (rStartX + (rEndX - rStartX) * t) * (1f + bell)
                val rz = (rStartZ + (rEndZ - rStartZ) * t) * (1f + bell * 1.15f)
                val ca = cos(a); val sa = sin(a)
                out.x = cx + sx * (ca * rx) + fx * (sa * rz)
                out.y = cy + sy * (ca * rx) + fy * (sa * rz)
                out.z = cz + sz * (ca * rx) + fz * (sa * rz)
                out.nx = sx * ca + fx * sa
                out.ny = sy * ca + fy * sa
                out.nz = sz * ca + fz * sa
                out.ao = (0.76f + 0.24f * ((out.ny + 1f) * 0.5f)) * (0.86f + 0.14f * sin(t * PI.toFloat()))
                val wB = ((t - (1f - blendHalf * 2f)) / (blendHalf * 2f)).coerceIn(0f, 1f)
                out.j0 = jA; out.w0 = 1f - wB
                out.j1 = jB; out.w1 = wB
            }
        }

        fun addSculptedDome(
            cx: Float, cy: Float, cz: Float,
            rx: Float, ry: Float, rz: Float,
            latStart: Float, latEnd: Float,
            lonStart: Float, lonEnd: Float,
            rings: Int, segs: Int,
            j0: Int, matLayer: Float,
            cr: Float, cg: Float, cb: Float,
            ridgeZ: Float = 0f,
            pitchRad: Float = 0f,
            yawRad: Float = 0f
        ) {
            val cp = cos(pitchRad); val sp = sin(pitchRad)
            val cyw = cos(yawRad); val syw = sin(yawRad)
            val start = verts.size / GlbAssetLoader.SKINNED_STRIDE_FLOATS
            for (r in 0 until rings) {
                val vt = r.toFloat() / (rings - 1).coerceAtLeast(1)
                val lat = latStart + (latEnd - latStart) * vt
                val cl = cos(lat); val sl = sin(lat)
                for (s in 0..segs) {
                    val ut = s.toFloat() / segs
                    val lon = lonStart + (lonEnd - lonStart) * ut
                    val cn = cos(lon); val sn = sin(lon)
                    val ridge = if (ridgeZ != 0f) exp(-(sn * sn) * 18f) * (if (cn > 0f) ridgeZ else ridgeZ * 0.45f) * cl else 0f
                    var lx = sn * cl * rx
                    var ly = sl * ry
                    var lz = (cn * cl + ridge) * rz
                    var nx = sn * cl / rx.coerceAtLeast(0.01f)
                    var ny = sl / ry.coerceAtLeast(0.01f)
                    var nz = cn * cl / rz.coerceAtLeast(0.01f)
                    if (pitchRad != 0f) {
                        val ty = ly * cp - lz * sp; val tz = ly * sp + lz * cp; ly = ty; lz = tz
                        val tny = ny * cp - nz * sp; val tnz = ny * sp + nz * cp; ny = tny; nz = tnz
                    }
                    if (yawRad != 0f) {
                        val tx = lx * cyw + lz * syw; val tz = -lx * syw + lz * cyw; lx = tx; lz = tz
                        val tnx = nx * cyw + nz * syw; val tnz = -nx * syw + nz * cyw; nx = tnx; nz = tnz
                    }
                    val ao = (0.72f + 0.30f * ((ny + 1f) * 0.5f)).coerceIn(0.60f, 1.04f)
                    vtx(cx + lx, cy + ly, cz + lz, nx, ny, nz, ut * 1.6f, vt * 1.6f, cr * ao, cg * ao, cb * ao, matLayer, j0, 1f)
                }
            }
            for (r in 0 until rings - 1) {
                val r0 = start + r * (segs + 1)
                val r1 = start + (r + 1) * (segs + 1)
                for (s in 0 until segs) {
                    val i0 = r0 + s; val i1 = r0 + s + 1; val i2 = r1 + s + 1; val i3 = r1 + s
                    val ax = verts[i0 * 20]; val ay = verts[i0 * 20 + 1]; val az = verts[i0 * 20 + 2]
                    val e1x = verts[i1 * 20] - ax; val e1y = verts[i1 * 20 + 1] - ay; val e1z = verts[i1 * 20 + 2] - az
                    val e2x = verts[i2 * 20] - ax; val e2y = verts[i2 * 20 + 1] - ay; val e2z = verts[i2 * 20 + 2] - az
                    val fnx = e1y * e2z - e1z * e2y; val fny = e1z * e2x - e1x * e2z; val fnz = e1x * e2y - e1y * e2x
                    if (fnx * verts[i0 * 20 + 3] + fny * verts[i0 * 20 + 4] + fnz * verts[i0 * 20 + 5] >= 0f) {
                        quad(i0, i1, i2, i3)
                    } else {
                        quad(i0, i3, i2, i1)
                    }
                }
            }
        }

        /** Adds a row of small metallic rivet studs around an ellipse for crisp close-up armor craftsmanship. */
        fun addRivetRing(
            cx: Float, cy: Float, cz: Float,
            rx: Float, rz: Float,
            count: Int, rivetRadius: Float,
            j0: Int, matLayer: Float,
            cr: Float, cg: Float, cb: Float,
            startAngle: Float = 0f, endAngle: Float = PI.toFloat() * 2f
        ) {
            val fullCircle = abs((endAngle - startAngle) - PI.toFloat() * 2f) < 0.05f
            val denom = if (fullCircle) count.toFloat() else (count - 1).coerceAtLeast(1).toFloat()
            for (i in 0 until count) {
                val a = startAngle + (i.toFloat() / denom) * (endAngle - startAngle)
                val px = cx + cos(a) * rx
                val pz = cz + sin(a) * rz
                addSculptedDome(
                    px, cy, pz,
                    rivetRadius, rivetRadius * 0.9f, rivetRadius,
                    -0.9f, 1.3f, 0f, PI.toFloat() * 2f,
                    2, 5, j0, matLayer, cr, cg, cb
                )
            }
        }

        /** Adds a small sculpted rolled trim band (collar/hem/border) for crisp silhouettes. */
        fun addTrimBand(
            yCenter: Float, halfH: Float, rx: Float, rz: Float,
            j0: Int, j1: Int, w1: Float,
            matLayer: Float, cr: Float, cg: Float, cb: Float,
            segs: Int = 18
        ) {
            addLoft(rings = 3, segs = segs, matLayer = matLayer, cr = cr, cg = cg, cb = cb, capBottom = false, capTop = false) { t, a, out ->
                val ca = cos(a); val sa = sin(a)
                val swell = 1f + sin(t * PI.toFloat()) * 0.032f
                out.x = ca * rx * swell
                out.y = yCenter - halfH + t * (halfH * 2f)
                out.z = sa * rz * swell
                out.nx = ca; out.ny = (t - 0.5f) * 0.8f; out.nz = sa
                out.ao = 0.86f + 0.16f * sin(t * PI.toFloat())
                out.j0 = j0; out.w0 = 1f - w1
                out.j1 = j1; out.w1 = w1
            }
        }
    }

    internal fun resolveJointWorldPositions(
        parentIndices: IntArray,
        bindTranslations: FloatArray,
        bindRotations: FloatArray
    ): Array<Vec3> {
        val jCount = parentIndices.size
        val local = FloatArray(16)
        val worlds = FloatArray(jCount * 16)
        for (ji in 0 until jCount) {
            composeTrs(
                bindTranslations[ji * 3], bindTranslations[ji * 3 + 1], bindTranslations[ji * 3 + 2],
                bindRotations[ji * 4], bindRotations[ji * 4 + 1], bindRotations[ji * 4 + 2], bindRotations[ji * 4 + 3],
                local
            )
            val p = parentIndices[ji]
            if (p < 0) local.copyInto(worlds, ji * 16) else mulMat4(worlds, p * 16, local, 0, worlds, ji * 16)
        }
        return Array(jCount) { ji ->
            Vec3(worlds[ji * 16 + 12], worlds[ji * 16 + 13], worlds[ji * 16 + 14])
        }
    }

    internal fun findJoint(names: Array<String>, target: String, fallback: Int = 0): Int {
        for (i in names.indices) if (names[i].equals(target, ignoreCase = true)) return i
        for (i in names.indices) if (names[i].contains(target, ignoreCase = true)) return i
        return fallback.coerceIn(0, (names.size - 1).coerceAtLeast(0))
    }

    private fun composeTrs(tx: Float, ty: Float, tz: Float, qx: Float, qy: Float, qz: Float, qw: Float, out: FloatArray) {
        val xx = qx * qx; val yy = qy * qy; val zz = qz * qz
        val xy = qx * qy; val xz = qx * qz; val yz = qy * qz
        val wx = qw * qx; val wy = qw * qy; val wz = qw * qz
        out[0] = 1f - 2f * (yy + zz); out[1] = 2f * (xy + wz); out[2] = 2f * (xz - wy); out[3] = 0f
        out[4] = 2f * (xy - wz); out[5] = 1f - 2f * (xx + zz); out[6] = 2f * (yz + wx); out[7] = 0f
        out[8] = 2f * (xz + wy); out[9] = 2f * (yz - wx); out[10] = 1f - 2f * (xx + yy); out[11] = 0f
        out[12] = tx; out[13] = ty; out[14] = tz; out[15] = 1f
    }

    private fun mulMat4(a: FloatArray, ao: Int, b: FloatArray, bo: Int, out: FloatArray, oo: Int) {
        for (c in 0 until 4) {
            val b0 = b[bo + c * 4 + 0]; val b1 = b[bo + c * 4 + 1]
            val b2 = b[bo + c * 4 + 2]; val b3 = b[bo + c * 4 + 3]
            out[oo + c * 4 + 0] = a[ao + 0] * b0 + a[ao + 4] * b1 + a[ao + 8] * b2 + a[ao + 12] * b3
            out[oo + c * 4 + 1] = a[ao + 1] * b0 + a[ao + 5] * b1 + a[ao + 9] * b2 + a[ao + 13] * b3
            out[oo + c * 4 + 2] = a[ao + 2] * b0 + a[ao + 6] * b1 + a[ao + 10] * b2 + a[ao + 14] * b3
            out[oo + c * 4 + 3] = a[ao + 3] * b0 + a[ao + 7] * b1 + a[ao + 11] * b2 + a[ao + 15] * b3
        }
    }

    fun buildHumanoid(
        assetPath: String,
        jointNames: Array<String>,
        parentIndices: IntArray,
        bindTranslations: FloatArray,
        bindRotations: FloatArray
    ): Pair<FloatArray, IntArray> = buildHumanoidForSpec(
        spec = TroopModelBlueprint.resolveFromAssetPath(assetPath),
        jointNames = jointNames,
        parentIndices = parentIndices,
        bindTranslations = bindTranslations,
        bindRotations = bindRotations
    )

    fun buildHumanoidForSpec(
        spec: TroopModelSpec,
        jointNames: Array<String>,
        parentIndices: IntArray,
        bindTranslations: FloatArray,
        bindRotations: FloatArray
    ): Pair<FloatArray, IntArray> {
        val mb = MeshBuilder(jointNames.size)
        val wp = resolveJointWorldPositions(parentIndices, bindTranslations, bindRotations)

        val jPelvis = findJoint(jointNames, "pelvis", 1)
        val jSpine = findJoint(jointNames, "spine", 2)
        val jChest = findJoint(jointNames, "chest", 3)
        val jNeck = findJoint(jointNames, "neck", 4)
        val jHead = findJoint(jointNames, "head", 5)
        val jClavL = findJoint(jointNames, "clavicle_l", 6)
        val jUpArmL = findJoint(jointNames, "upper_arm_l", 7)
        val jLoArmL = findJoint(jointNames, "lower_arm_l", 8)
        val jHandL = findJoint(jointNames, "hand_l", 9)
        val jClavR = findJoint(jointNames, "clavicle_r", 10)
        val jUpArmR = findJoint(jointNames, "upper_arm_r", 11)
        val jLoArmR = findJoint(jointNames, "lower_arm_r", 12)
        val jHandR = findJoint(jointNames, "hand_r", 13)
        val jUpLegL = findJoint(jointNames, "upper_leg_l", 14)
        val jLoLegL = findJoint(jointNames, "lower_leg_l", 15)
        val jFootL = findJoint(jointNames, "foot_l", 16)
        val jUpLegR = findJoint(jointNames, "upper_leg_r", 17)
        val jLoLegR = findJoint(jointNames, "lower_leg_r", 18)
        val jFootR = findJoint(jointNames, "foot_r", 19)

        val matSteel = PbrMaterialBank.MAT_STEEL
        val matMail = PbrMaterialBank.MAT_CHAINMAIL
        val matLeather = PbrMaterialBank.MAT_LEATHER
        val matCloth = PbrMaterialBank.MAT_CLOTH
        val matGold = PbrMaterialBank.MAT_GOLD
        val matSkin = PbrMaterialBank.MAT_SKIN
        val matIron = PbrMaterialBank.MAT_DARK_IRON

        val steelR = (spec.metalR * 1.04f).coerceAtMost(0.98f)
        val steelG = (spec.metalG * 1.04f).coerceAtMost(0.98f)
        val steelB = (spec.metalB * 1.06f).coerceAtMost(1.00f)
        val clothR = spec.clothR; val clothG = spec.clothG; val clothB = spec.clothB
        val leatherR = spec.leatherR; val leatherG = spec.leatherG; val leatherB = spec.leatherB
        val isPlateLike = spec.armor == ArmorStyle.GOTHIC_PLATE || spec.armor == ArmorStyle.NOBLE_CUIRASS || spec.armor == ArmorStyle.LORICA_SEGMENTATA
        val isHeavyArm = isPlateLike || spec.armor == ArmorStyle.LAMELLAR_SCALE
        val isMidArm = spec.armor == ArmorStyle.MAIL_HAUBERK || spec.armor == ArmorStyle.MAMLUK_SILK_MAIL ||
            spec.armor == ArmorStyle.HIGHLAND_TARTAN_MAIL || spec.armor == ArmorStyle.LEATHER_BRIGANDINE

        val pelvisP = wp[jPelvis]
        val chestP = wp[jChest]
        val neckP = wp[jNeck]
        val headP = wp[jHead]
        val bScale = spec.buildScale
        val shScale = spec.shoulderScale
        val waistY = pelvisP.y + 0.10f

        // 1) SCULPTED ANATOMICAL TORSO (globose chest, pectoral planes, medial keel, spine dip, trapezius slope, crevice AO)
        mb.addLoft(rings = 16, segs = 26, matLayer = spec.torsoMat, cr = spec.torsoR, cg = spec.torsoG, cb = spec.torsoB, uScale = 2.2f, vScale = 2.4f) { t, a, out ->
            val y = (pelvisP.y - 0.14f) + t * ((neckP.y - 0.01f) - (pelvisP.y - 0.14f))
            val rxBase = when {
                t < 0.22f -> 0.184f - t * 0.11f
                t < 0.44f -> 0.160f + (t - 0.22f) * 0.29f
                t < 0.80f -> 0.224f + sin((t - 0.44f) * 3.1f) * 0.026f
                else -> 0.236f - ((t - 0.80f) / 0.20f).pow(1.25f) * 0.118f
            }
            val rx = rxBase * (bScale * (1f - t * 0.35f) + shScale * (t * 0.35f))
            val rz = when {
                t < 0.24f -> 0.124f
                t < 0.66f -> 0.124f + sin((t - 0.24f) * 3.4f) * 0.048f
                else -> 0.148f - ((t - 0.66f) / 0.34f).pow(1.2f) * 0.068f
            } * bScale
            val ca = cos(a); val sa = sin(a)
            val pec = if (sa > 0.25f && t in 0.56f..0.82f) sin(((t - 0.56f) / 0.26f) * PI.toFloat()) * (1f - exp(-ca * ca * 26f)) * 0.015f else 0f
            val keel = if (isPlateLike && sa > 0f) exp(-ca * ca * 16f) * 0.036f * sin(t * PI.toFloat()) else 0f
            val banding = if (spec.armor == ArmorStyle.LORICA_SEGMENTATA) sin(t * 34f) * 0.0085f else if (isPlateLike && t in 0.28f..0.48f) sin(t * 42f) * 0.005f else 0f
            val backDip = if (sa < 0f && t > 0.30f) -exp(-ca * ca * 14f) * 0.014f else 0f
            val armpitAo = if (abs(ca) > 0.78f && t in 0.60f..0.82f) 0.74f else 1f
            val beltCreaseAo = 1f - 0.24f * exp(-((t - 0.30f) * (t - 0.30f)) / 0.008f)
            out.x = ca * (rx + banding)
            out.y = y
            out.z = sa * (rz + keel + pec + backDip + banding)
            out.nx = ca / rx
            out.ny = if (t > 0.84f) 0.44f else if (t < 0.12f) -0.25f else 0f
            out.nz = sa / rz
            out.ao = ((0.70f + 0.30f * sin(t * PI.toFloat() * 0.9f)) * (0.86f + 0.14f * sa) * armpitAo * beltCreaseAo).coerceIn(0.48f, 1.04f)
            val wChest = ((t - 0.30f) / 0.45f).coerceIn(0f, 1f)
            out.j0 = jPelvis; out.w0 = 1f - wChest
            out.j1 = jChest; out.w1 = wChest
        }

        // Rolled steel/brass neck collar rim + rivet studs on cuirass/plate chest
        val isNobleOrLord = spec.armor == ArmorStyle.NOBLE_CUIRASS ||
            spec.armor == ArmorStyle.GOTHIC_PLATE ||
            spec.helmet == HelmetStyle.CROWN_HELM ||
            spec.helmet == HelmetStyle.HIGHBORN_CORONET ||
            spec.back == BackAccessory.LORD_BANNER_CREST ||
            spec.crest == CrestStyle.WINGS_NOBLE
        if (isHeavyArm) {
            val trimMat = if (isNobleOrLord) matGold else matIron
            val trR = if (trimMat == matGold) spec.accentR else 0.36f
            val trG = if (trimMat == matGold) spec.accentG else 0.37f
            val trB = if (trimMat == matGold) spec.accentB else 0.40f
            mb.addTrimBand(neckP.y - 0.025f, 0.015f, 0.128f * shScale, 0.098f * bScale, jChest, jNeck, 0.35f, trimMat, trR, trG, trB, segs = 18)
            mb.addRivetRing(0f, neckP.y - 0.055f, 0.010f, 0.155f * shScale, 0.118f * bScale, count = 12, rivetRadius = 0.0085f, j0 = jChest, matLayer = matGold, cr = spec.accentR, cg = spec.accentG, cb = spec.accentB, startAngle = 0.22f, endAngle = PI.toFloat() - 0.22f)
            // Medial sternum ridge rib & embossed heraldic chest medallion on cuirass/plate breastplate
            if (isPlateLike) {
                mb.addBoneTube(
                    Vec3(0f, waistY + 0.11f, 0.172f * bScale),
                    Vec3(0f, neckP.y - 0.06f, 0.132f * bScale),
                    0.014f, 0.011f, 0.016f, 0.012f,
                    jSpine, jChest, trimMat, trR, trG, trB, rings = 4, segs = 6
                )
                // Sculpted dorsal spine ridge plate for crisp rear silhouette
                mb.addBoneTube(
                    Vec3(0f, waistY + 0.11f, -0.156f * bScale),
                    Vec3(0f, neckP.y - 0.06f, -0.118f * bScale),
                    0.013f, 0.010f, 0.015f, 0.011f,
                    jSpine, jChest, trimMat, trR, trG, trB, rings = 4, segs = 6
                )
                // Chevron collarbone armor flutes framing chest medallion
                for (side in intArrayOf(-1, 1)) {
                    mb.addBoneTube(
                        Vec3(side * 0.165f * shScale, neckP.y - 0.085f, 0.112f * bScale),
                        Vec3(0f, waistY + 0.26f, 0.178f * bScale),
                        0.009f, 0.007f, 0.009f, 0.007f,
                        jChest, jChest, trimMat, trR, trG, trB, rings = 3, segs = 6
                    )
                }
            }
            if (isNobleOrLord) {
                mb.addSculptedDome(
                    0f, waistY + 0.25f, 0.180f * bScale,
                    0.036f, 0.036f, 0.016f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                    3, 10, jChest, matGold, spec.accentR, spec.accentG, spec.accentB
                )
                mb.addSculptedDome(
                    0f, waistY + 0.25f, 0.190f * bScale,
                    0.016f, 0.016f, 0.010f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                    2, 8, jChest, matCloth, clothR * 1.1f, clothG * 1.1f, clothB * 1.1f
                )
            }
            // Twin side-buckle leather breastplate harness straps linking chest & backplate
            for (side in intArrayOf(-1, 1)) {
                mb.addBoneTube(
                    Vec3(side * 0.205f * bScale, waistY + 0.14f, 0.095f * bScale),
                    Vec3(side * 0.205f * bScale, waistY + 0.14f, -0.095f * bScale),
                    0.015f, 0.008f, 0.015f, 0.008f,
                    jSpine, jChest, matLeather, leatherR * 0.78f, leatherG * 0.76f, leatherB * 0.72f, rings = 3, segs = 6
                )
                mb.addSculptedDome(
                    side * 0.214f * bScale, waistY + 0.14f, 0.03f,
                    0.011f, 0.016f, 0.016f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                    2, 6, jSpine, matGold, spec.accentR, spec.accentG, spec.accentB
                )
            }
        } else {
            // Non-heavy units (Recruits, Archers, Brigandine, Mail, Berserkers): authentic medieval straps, collar folds & rivets!
            if (spec.armor == ArmorStyle.LEATHER_BRIGANDINE) {
                for (row in 0..2) {
                    val ry = waistY + 0.12f + row * 0.095f
                    val rx = (0.205f + row * 0.016f) * bScale
                    val rz = (0.148f + row * 0.010f) * bScale
                    mb.addRivetRing(0f, ry, 0f, rx, rz, count = 14, rivetRadius = 0.0072f, j0 = jChest, matLayer = matGold, cr = spec.accentR * 0.90f, cg = spec.accentG * 0.85f, cb = spec.accentB * 0.65f)
                }
            }
            // Folded linen under-tunic collar scarf framing the neck cleanly on non-gorget soldiers
            if (!spec.hasGorget) {
                mb.addTrimBand(neckP.y - 0.028f, 0.020f, 0.122f * shScale, 0.096f * bScale, jChest, jNeck, 0.35f, matCloth, clothR * 0.88f, clothG * 0.86f, clothB * 0.80f, segs = 16)
            }
            // Leather chest harness X-straps + brass buckle on gambeson, tunic, brigandine & mail infantry/archers
            if (!spec.hasSash && spec.tabardStyle != 3) {
                for (side in intArrayOf(-1, 1)) {
                    mb.addBoneTube(
                        Vec3(side * 0.165f * shScale, neckP.y - 0.06f, 0.118f * bScale),
                        Vec3(-side * 0.165f * bScale, waistY + 0.055f, 0.132f * bScale),
                        0.020f, 0.009f, 0.020f, 0.009f,
                        jChest, jPelvis, matLeather, leatherR * 0.80f, leatherG * 0.76f, leatherB * 0.72f, rings = 4, segs = 6
                    )
                }
                mb.addSculptedDome(
                    0f, (neckP.y + waistY) * 0.49f, 0.162f * bScale,
                    0.024f, 0.024f, 0.012f, -1.2f, 1.2f, -1.2f, 1.2f,
                    3, 8, jChest, if (isMidArm) matGold else matIron,
                    if (isMidArm) spec.accentR else 0.44f,
                    if (isMidArm) spec.accentG else 0.45f,
                    if (isMidArm) spec.accentB else 0.48f
                )
            }
            // Rear leather cross-harness X-straps + forged center ring so every soldier looks detailed from behind
            for (side in intArrayOf(-1, 1)) {
                mb.addBoneTube(
                    Vec3(side * 0.160f * shScale, neckP.y - 0.06f, -0.114f * bScale),
                    Vec3(-side * 0.160f * bScale, waistY + 0.055f, -0.128f * bScale),
                    0.018f, 0.008f, 0.018f, 0.008f,
                    jChest, jPelvis, matLeather, leatherR * 0.78f, leatherG * 0.74f, leatherB * 0.70f, rings = 4, segs = 6
                )
            }
            mb.addSculptedDome(
                0f, (neckP.y + waistY) * 0.50f, -0.146f * bScale,
                0.022f, 0.022f, 0.010f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                2, 8, jChest, if (isMidArm) matGold else matIron,
                if (isMidArm) spec.accentR else 0.44f,
                if (isMidArm) spec.accentG else 0.45f,
                if (isMidArm) spec.accentB else 0.48f
            )
        }

        // Articulated Waist Faulds & Tassets with rolled bottom edges & brass rivets
        if (spec.hasTassets) {
            for (lame in 0..2) {
                val ly = waistY - lame * 0.066f
                val flare = (1f + lame * 0.088f) * bScale
                val lameMat = if (isPlateLike) matSteel else spec.torsoMat
                mb.addLoft(rings = 3, segs = 20, matLayer = lameMat, cr = steelR * (0.94f - lame * 0.03f), cg = steelG * (0.94f - lame * 0.03f), cb = steelB * (0.96f - lame * 0.02f), capBottom = false, capTop = false) { t, a, out ->
                    val ca = cos(a); val sa = sin(a)
                    val rim = if (t > 0.85f) 0.007f else 0f
                    out.x = ca * (0.192f + t * 0.014f + rim) * flare
                    out.y = ly - t * 0.062f
                    out.z = sa * (0.136f + t * 0.010f + rim) * flare
                    out.nx = ca; out.ny = -0.18f; out.nz = sa
                    out.ao = (0.72f + t * 0.24f)
                    out.j0 = jPelvis; out.w0 = 0.85f; out.j1 = jSpine; out.w1 = 0.15f
                }
                if (isHeavyArm) {
                    mb.addRivetRing(0f, ly - 0.048f, 0f, 0.208f * flare, 0.148f * flare, count = 12, rivetRadius = if (lame == 2) 0.0082f else 0.0062f, j0 = jPelvis, matLayer = matGold, cr = spec.accentR, cg = spec.accentG, cb = spec.accentB)
                    if (lame == 2 && isNobleOrLord) {
                        mb.addTrimBand(ly - 0.058f, 0.008f, 0.212f * flare, 0.152f * flare, jPelvis, jSpine, 0.15f, matGold, spec.accentR, spec.accentG, spec.accentB, segs = 20)
                    }
                }
            }
        }

        // Oiled Leather War Belt with double straps, keeper rings & forged brass buckle
        mb.addLoft(rings = 3, segs = 20, matLayer = matLeather, cr = leatherR * 0.85f, cg = leatherG * 0.85f, cb = leatherB * 0.85f, capBottom = false, capTop = false) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            val bevel = 1f + sin(t * PI.toFloat()) * 0.025f
            out.x = ca * 0.188f * bScale * bevel; out.y = waistY + 0.008f + t * 0.060f; out.z = sa * 0.136f * bScale * bevel
            out.nx = ca; out.ny = (t - 0.5f) * 0.25f; out.nz = sa; out.ao = 0.78f + 0.18f * sin(t * PI.toFloat())
            out.j0 = jPelvis; out.w0 = 0.65f; out.j1 = jSpine; out.w1 = 0.35f
        }
        mb.addSculptedDome(0f, waistY + 0.038f, 0.144f * bScale, 0.044f, 0.036f, 0.022f, -1.2f, 1.2f, -1.3f, 1.3f, 4, 8, jPelvis, matGold, spec.accentR, spec.accentG, spec.accentB, ridgeZ = 0.14f)
        // Gilded buckle prong pin & rear waist belt keeper loop for crisp 360-degree silhouette
        mb.addBoneTube(
            Vec3(-0.024f, waistY + 0.038f, 0.164f * bScale),
            Vec3(0.024f, waistY + 0.038f, 0.164f * bScale),
            0.0055f, 0.0055f, 0.0055f, 0.0055f,
            jPelvis, jSpine, matIron, 0.62f, 0.64f, 0.68f, rings = 2, segs = 5
        )
        mb.addBoneTube(
            Vec3(0f, waistY + 0.006f, -0.136f * bScale),
            Vec3(0f, waistY + 0.070f, -0.136f * bScale),
            0.012f, 0.009f, 0.012f, 0.009f,
            jPelvis, jSpine, matGold, spec.accentR * 0.90f, spec.accentG * 0.84f, spec.accentB * 0.68f, rings = 2, segs = 6
        )
        for (side in intArrayOf(-1, 1)) {
            mb.addBoneTube(
                Vec3(side * 0.068f, waistY + 0.006f, 0.136f * bScale),
                Vec3(side * 0.068f, waistY + 0.070f, 0.136f * bScale),
                0.009f, 0.009f, 0.009f, 0.009f,
                jPelvis, jSpine, matGold, spec.accentR, spec.accentG, spec.accentB, rings = 2, segs = 6
            )
        }
        mb.addRivetRing(0f, waistY + 0.038f, 0f, 0.193f * bScale, 0.141f * bScale, count = 14, rivetRadius = 0.0068f, j0 = jPelvis, matLayer = matGold, cr = spec.accentR, cg = spec.accentG, cb = spec.accentB)
        // Hanging front leather belt tongue with forged brass chape tip + universal side D-rings
        mb.addBoneTube(
            Vec3(0.034f, waistY + 0.025f, 0.145f * bScale),
            Vec3(0.044f, waistY - 0.185f, 0.172f * bScale),
            0.019f, 0.008f, 0.016f, 0.007f,
            jPelvis, jPelvis, matLeather, leatherR * 0.80f, leatherG * 0.78f, leatherB * 0.75f, rings = 3, segs = 6
        )
        mb.addSculptedDome(
            0.044f, waistY - 0.192f, 0.173f * bScale,
            0.018f, 0.024f, 0.010f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
            2, 6, jPelvis, matGold, spec.accentR, spec.accentG, spec.accentB
        )
        for (side in intArrayOf(-1, 1)) {
            mb.addSculptedDome(
                side * 0.196f * bScale, waistY + 0.022f, 0.02f,
                0.011f, 0.018f, 0.018f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                2, 6, jPelvis, matGold, spec.accentR, spec.accentG, spec.accentB
            )
        }
        // Universal sidearm dagger/dirk on left hip (for soldiers without full sword scabbard)
        if (!spec.hasScabbard) {
            val dTop = Vec3(-0.195f * bScale, waistY + 0.01f, 0.075f)
            val dBot = Vec3(-0.228f * bScale, waistY - 0.255f, -0.065f)
            mb.addBoneTube(dTop, dBot, 0.016f, 0.009f, 0.010f, 0.006f, jPelvis, jPelvis, matLeather, 0.30f, 0.22f, 0.16f, rings = 3, segs = 6)
            mb.addBoneTube(
                Vec3(dTop.x, dTop.y + 0.005f, dTop.z + 0.005f),
                Vec3(dTop.x + 0.018f, dTop.y + 0.095f, dTop.z + 0.036f),
                0.011f, 0.010f, 0.013f, 0.012f,
                jPelvis, jPelvis, matLeather, 0.24f, 0.18f, 0.14f, rings = 2, segs = 6
            )
            mb.addBoneTube(
                Vec3(dTop.x - 0.030f, dTop.y + 0.006f, dTop.z + 0.014f),
                Vec3(dTop.x + 0.030f, dTop.y + 0.006f, dTop.z + 0.014f),
                0.007f, 0.007f, 0.007f, 0.007f,
                jPelvis, jPelvis, if (isHeavyArm) matGold else matIron,
                if (isHeavyArm) spec.accentR else 0.48f, if (isHeavyArm) spec.accentG else 0.50f, if (isHeavyArm) spec.accentB else 0.54f,
                rings = 2, segs = 5
            )
            mb.addSculptedDome(dBot.x, dBot.y, dBot.z, 0.012f, 0.018f, 0.009f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jPelvis, matGold, spec.accentR, spec.accentG, spec.accentB)
        }
        // Universal right-hip leather canteen/waterskin or riveted utility pouch
        if (!spec.hasBeltPouch) {
            val px = 0.198f * bScale
            mb.addSculptedDome(px, waistY - 0.035f, -0.025f, 0.036f, 0.056f, 0.044f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 3, 8, jPelvis, matLeather, leatherR * 0.86f, leatherG * 0.78f, leatherB * 0.68f)
            mb.addBoneTube(
                Vec3(px, waistY + 0.020f, -0.025f),
                Vec3(px, waistY + 0.042f, -0.025f),
                0.014f, 0.014f, 0.011f, 0.011f,
                jPelvis, jPelvis, matGold, spec.accentR, spec.accentG, spec.accentB, rings = 2, segs = 6
            )
        }

        // Draped Surcoat / Tunic Skirt (clears pelvis with deep vertical pleat folds & bottom hem AO)
        val skirtTop = pelvisP.y + 0.02f
        val skirtBot = pelvisP.y - spec.skirtLength
        mb.addLoft(rings = 9, segs = 24, matLayer = matCloth, cr = clothR, cg = clothG, cb = clothB, uScale = 2.6f, vScale = 1.8f, capBottom = false, capTop = false) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            val pleats = 1f + sin(a * 8f) * 0.056f * t + cos(a * 4f) * 0.024f * t
            val flare = (1f + t * 0.27f) * bScale
            out.x = ca * 0.204f * flare * pleats
            out.y = skirtTop + (skirtBot - skirtTop) * t
            out.z = sa * 0.148f * flare * pleats
            out.nx = ca + cos(a * 8f) * 0.24f * t; out.ny = 0.08f; out.nz = sa
            out.ao = (0.90f - t * 0.22f + sin(a * 8f) * 0.10f).coerceIn(0.54f, 1.04f)
            out.j0 = jPelvis; out.w0 = 1f - t * 0.42f
            out.j1 = if (ca < 0f) jUpLegL else jUpLegR; out.w1 = t * 0.42f
        }
        // Universal contrasting embroidered hem trim along EVERY unit's surcoat/tunic lower edge
        val endFlare = (1f + 0.27f) * bScale
        if (isHeavyArm || isNobleOrLord) {
            mb.addTrimBand(skirtBot + 0.018f, 0.024f, 0.208f * endFlare, 0.152f * endFlare, jPelvis, jPelvis, 0f, matGold, spec.accentR, spec.accentG, spec.accentB, segs = 24)
        } else {
            val hemMat = if (isMidArm) matGold else matLeather
            val hR = if (isMidArm) spec.accentR * 0.86f else leatherR * 0.82f
            val hG = if (isMidArm) spec.accentG * 0.80f else leatherG * 0.78f
            val hB = if (isMidArm) spec.accentB * 0.62f else leatherB * 0.70f
            mb.addTrimBand(skirtBot + 0.016f, 0.018f, 0.207f * endFlare, 0.151f * endFlare, jPelvis, jPelvis, 0f, hemMat, hR, hG, hB, segs = 24)
        }
        // Quilted under-tunic gambeson fringe peeking beneath skirt hem on all foot soldiers
        if (!spec.hasMailSkirt) {
            mb.addLoft(rings = 2, segs = 20, matLayer = matCloth, cr = clothR * 0.68f, cg = clothG * 0.66f, cb = clothB * 0.62f, capBottom = false, capTop = false) { t, a, out ->
                val ca = cos(a); val sa = sin(a)
                val quilt = 1f + sin(a * 12f) * 0.022f
                out.x = ca * (0.202f * endFlare * quilt)
                out.y = skirtBot + 0.012f - t * 0.048f
                out.z = sa * (0.146f * endFlare * quilt)
                out.nx = ca; out.ny = -0.15f; out.nz = sa; out.ao = 0.68f + (1f - t) * 0.14f
                out.j0 = jPelvis; out.w0 = 0.65f
                out.j1 = if (ca < 0f) jUpLegL else jUpLegR; out.w1 = 0.35f
            }
        }
        // Surcoat Tabard OVER chest with generous clearance (+0.024f) so zero z-fighting with breastplate!
        if (spec.hasSurcoatTabard) {
            val zMul = if (spec.tabardStyle == 2) 1.06f else 1.0f
            mb.addLoft(rings = 6, segs = 14, matLayer = matCloth, cr = clothR, cg = clothG, cb = clothB, capBottom = false, capTop = false) { t, a, out ->
                val ca = cos(a); val sa = sin(a)
                val pleat = sin(a * 4f) * 0.008f
                out.x = ca * (0.184f + t * 0.052f) * bScale
                out.y = (pelvisP.y + 0.06f) + t * (neckP.y - pelvisP.y - 0.09f)
                out.z = sa * (0.178f + t * 0.024f + pleat) * bScale * zMul
                out.nx = ca; out.ny = 0.06f; out.nz = sa
                out.ao = (0.86f + 0.14f * t + sin(a * 4f) * 0.06f).coerceIn(0.64f, 1.02f)
                out.j0 = jPelvis; out.w0 = 1f - t; out.j1 = jChest; out.w1 = t
            }
            // Gold-stitched collar hem trim & embroidered heraldic chest emblem cross/diamond on tabard
            mb.addTrimBand(neckP.y - 0.042f, 0.011f, 0.232f * bScale, 0.200f * bScale * zMul, jChest, jPelvis, 0.15f, matGold, spec.accentR, spec.accentG, spec.accentB, segs = 14)
            val emY = (pelvisP.y + neckP.y) * 0.50f + 0.03f
            val emZ = 0.198f * bScale * zMul
            mb.addBoneTube(Vec3(0f, emY - 0.085f, emZ), Vec3(0f, emY + 0.085f, emZ), 0.018f, 0.007f, 0.018f, 0.007f, jChest, jChest, matGold, spec.accentR, spec.accentG, spec.accentB, rings = 2, segs = 5)
            mb.addBoneTube(Vec3(-0.072f, emY + 0.012f, emZ), Vec3(0.072f, emY + 0.012f, emZ), 0.016f, 0.007f, 0.016f, 0.007f, jChest, jChest, matGold, spec.accentR, spec.accentG, spec.accentB, rings = 2, segs = 5)
        }
        if (spec.hasMailSkirt) {
            mb.addLoft(rings = 3, segs = 20, matLayer = matMail, cr = 0.68f, cg = 0.70f, cb = 0.74f, uScale = 2.8f, vScale = 1.2f, capBottom = false, capTop = false) { t, a, out ->
                val ca = cos(a); val sa = sin(a)
                out.x = ca * (0.222f + t * 0.016f) * bScale
                out.y = skirtBot + 0.065f - t * 0.115f
                out.z = sa * (0.158f + t * 0.012f) * bScale
                out.nx = ca; out.ny = -0.1f; out.nz = sa; out.ao = 0.66f + (1f - t) * 0.14f
                out.j0 = jPelvis; out.w0 = 0.6f
                out.j1 = if (ca < 0f) jUpLegL else jUpLegR; out.w1 = 0.4f
            }
        }

        // Dedicated Armor Gear Extras & Back Accessories
        UnitSculptorDetails.addArmorExtras(mb, spec, pelvisP.y, neckP.y, jPelvis, jSpine, jChest)
        UnitSculptorDetails.addBackAccessory(mb, spec, pelvisP.y, neckP.y, jChest, jPelvis)

        // 2) NECK, GORGET / AVENTAIL & ANATOMICALLY SCULPTED HUMAN HEAD + FACE
        mb.addBoneTube(
            Vec3(chestP.x, neckP.y - 0.05f, chestP.z),
            Vec3(headP.x, headP.y - 0.08f, headP.z),
            0.080f, 0.076f, 0.063f, 0.063f,
            jNeck, jHead,
            if (spec.hasGorget) matMail else matSkin,
            if (spec.hasGorget) 0.70f else spec.skinR * 0.92f,
            if (spec.hasGorget) 0.72f else spec.skinG * 0.90f,
            if (spec.hasGorget) 0.76f else spec.skinB * 0.88f,
            rings = 4, segs = 12, capStart = false, capEnd = false
        )
        if (spec.hasGorget) {
            mb.addLoft(rings = 4, segs = 20, matLayer = if (isPlateLike) matSteel else matMail, cr = steelR * 0.92f, cg = steelG * 0.92f, cb = steelB * 0.94f, capBottom = false, capTop = false) { t, a, out ->
                val ca = cos(a); val sa = sin(a)
                out.x = ca * (0.095f + t * 0.150f) * shScale
                out.y = (neckP.y + 0.055f) - t * 0.165f
                out.z = sa * (0.092f + t * 0.100f)
                out.nx = ca * 0.7f; out.ny = 0.65f; out.nz = sa * 0.7f
                out.ao = (0.90f - t * 0.20f); out.j0 = jNeck; out.w0 = 0.6f; out.j1 = jChest; out.w1 = 0.4f
            }
            if (isHeavyArm || isNobleOrLord) {
                mb.addTrimBand(neckP.y + 0.048f, 0.009f, 0.104f * shScale, 0.100f, jNeck, jChest, 0.2f, matGold, spec.accentR, spec.accentG, spec.accentB, segs = 16)
            }
        }

        val hx = headP.x; val hy = headP.y + 0.02f; val hz = headP.z
        mb.addLoft(rings = 14, segs = 24, matLayer = matSkin, cr = spec.skinR, cg = spec.skinG, cb = spec.skinB, uScale = 1.6f, vScale = 1.6f) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            val rx = when {
                t < 0.22f -> 0.064f + t * 0.17f
                t < 0.70f -> 0.101f + sin((t - 0.22f) * 3.4f) * 0.012f
                else -> 0.103f * (1f - ((t - 0.70f) / 0.30f).pow(1.6f))
            }.coerceAtLeast(0.014f)
            val rz = when {
                t < 0.22f -> 0.080f + t * 0.15f
                t < 0.70f -> 0.113f + sin((t - 0.22f) * 3.2f) * 0.013f
                else -> 0.115f * (1f - ((t - 0.70f) / 0.30f).pow(1.6f))
            }.coerceAtLeast(0.014f)
            val front = sa.coerceAtLeast(0f)
            val brow = if (t in 0.52f..0.68f) front.pow(2.4f) * 0.019f else 0f
            val cheekbones = if (t in 0.38f..0.52f && abs(ca) in 0.42f..0.78f && sa > 0.25f) 0.010f else 0f
            val eyeSocket = if (t in 0.46f..0.57f && abs(ca) in 0.19f..0.54f && sa > 0.35f) -0.016f else 0f
            val nose = if (t in 0.32f..0.58f) front.pow(7.5f) * 0.032f * sin(((t - 0.32f) / 0.26f) * PI.toFloat()) else 0f
            val lips = if (t in 0.22f..0.30f) front.pow(5.0f) * 0.012f * sin(((t - 0.22f) / 0.08f) * PI.toFloat()) else 0f
            val chin = if (t in 0.06f..0.21f) front.pow(3.2f) * 0.022f else 0f
            val underHelmAo = if (spec.helmet != HelmetStyle.NONE_HAIR && t > 0.58f) 0.72f else 1f
            out.x = hx + ca * (rx + cheekbones)
            out.y = hy - 0.11f + t * 0.24f
            out.z = hz + sa * rz + brow + nose + eyeSocket + lips + chin
            out.nx = ca / rx; out.ny = (t - 0.5f) * 0.85f; out.nz = sa / rz
            out.ao = ((0.80f + eyeSocket * 22f + (t - 0.18f) * 0.14f) * underHelmAo).coerceIn(0.46f, 1.04f)
            out.j0 = jHead; out.w0 = 1f
        }
        // Dark sculpted eyeballs + eyebrow ridges + subtle ears when face isn't fully sealed by mask/greathelm
        val isOpenFace = spec.helmet != HelmetStyle.GREAT_HELM_CREST &&
            spec.helmet != HelmetStyle.CATAPHRACT_MASKED &&
            spec.helmet != HelmetStyle.HOUNSKULL_BASCINET
        if (isOpenFace) {
            for (side in intArrayOf(-1, 1)) {
                // Warm ivory sclera cushion + darker iris/pupil dome for expressive living eyes
                mb.addSculptedDome(
                    hx + side * 0.034f, hy + 0.020f, hz + 0.095f,
                    0.015f, 0.010f, 0.008f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                    3, 8, jHead, matCloth, 0.90f, 0.87f, 0.83f
                )
                mb.addSculptedDome(
                    hx + side * 0.034f, hy + 0.020f, hz + 0.101f,
                    0.0085f, 0.0085f, 0.006f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                    3, 8, jHead, matIron, 0.10f, 0.09f, 0.08f
                )
                // Upper eyelid fold framing eye socket naturally for expressive close-ups
                mb.addBoneTube(
                    Vec3(hx + side * 0.020f, hy + 0.028f, hz + 0.098f),
                    Vec3(hx + side * 0.049f, hy + 0.025f, hz + 0.093f),
                    0.0038f, 0.0034f, 0.0034f, 0.0030f,
                    jHead, jHead, matSkin, spec.skinR * 0.78f, spec.skinG * 0.72f, spec.skinB * 0.68f, rings = 2, segs = 5
                )
                // Crisp sculpted brow ridge hair arc
                mb.addBoneTube(
                    Vec3(hx + side * 0.014f, hy + 0.037f, hz + 0.106f),
                    Vec3(hx + side * 0.056f, hy + 0.032f, hz + 0.093f),
                    0.0065f, 0.0052f, 0.0048f, 0.004f,
                    jHead, jHead, PbrMaterialBank.MAT_HORSEHAIR, spec.hairR, spec.hairG, spec.hairB, rings = 2, segs = 5
                )
                if (spec.helmet == HelmetStyle.NONE_HAIR || spec.helmet == HelmetStyle.HIGHBORN_CORONET || spec.helmet == HelmetStyle.KETTLE_HAT) {
                    mb.addSculptedDome(
                        hx + side * 0.106f, hy + 0.012f, hz - 0.008f,
                        0.014f, 0.028f, 0.020f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                        3, 6, jHead, matSkin, spec.skinR * 0.90f, spec.skinG * 0.86f, spec.skinB * 0.84f
                    )
                }
            }
            // Subtle warm lower lip plane on clean-shaven faces
            if (spec.face == FaceStyle.CLEAN || spec.face == FaceStyle.STUBBLE) {
                mb.addBoneTube(
                    Vec3(hx - 0.020f, hy - 0.032f, hz + 0.104f),
                    Vec3(hx + 0.020f, hy - 0.032f, hz + 0.104f),
                    0.005f, 0.0042f, 0.005f, 0.0042f,
                    jHead, jHead, matSkin, (spec.skinR * 0.86f).coerceAtLeast(0.2f), spec.skinG * 0.62f, spec.skinB * 0.58f, rings = 2, segs = 5
                )
            }
        }

        // Dedicated Face/Beard/Hair + Helmet + Crest
        UnitSculptorDetails.addFaceAndHair(mb, spec, hx, hy, hz, jHead)
        UnitSculptorDetails.addHelmet(mb, spec, hx, hy, hz, jHead)

        // 3) ARTICULATED ARMS, DEDICATED PAULDRONS, COUTERS, VAMBRACES & HOURGLASS GAUNTLETS WITH FINGERS
        for (side in 0..1) {
            val isLeft = side == 0
            val sSign = if (isLeft) -1f else 1f
            val jClav = if (isLeft) jClavL else jClavR
            val jUp = if (isLeft) jUpArmL else jUpArmR
            val jLo = if (isLeft) jLoArmL else jLoArmR
            val jHand = if (isLeft) jHandL else jHandR
            val pClav = wp[jClav]; val pUp = wp[jUp]; val pLo = wp[jLo]; val pHand = wp[jHand]

            val armMat = if (isPlateLike) matSteel else if (isHeavyArm || isMidArm) matMail else matCloth
            val armR = if (armMat == matSteel) steelR else if (armMat == matMail) 0.68f else clothR * 0.86f
            val armG = if (armMat == matSteel) steelG else if (armMat == matMail) 0.70f else clothG * 0.86f
            val armB = if (armMat == matSteel) steelB else if (armMat == matMail) 0.74f else clothB * 0.86f

            mb.addBoneTube(pClav, pUp, 0.095f * shScale, 0.095f, 0.072f, 0.072f, jChest, jUp, armMat, armR, armG, armB, rings = 4, segs = 14, capStart = false, capEnd = false)
            UnitSculptorDetails.addPauldron(mb, spec, pUp, sSign, jUp)
            mb.addBoneTube(pUp, pLo, 0.068f * bScale, 0.066f * bScale, 0.054f, 0.054f, jUp, jLo, armMat, armR, armG, armB, rings = 5, segs = 14, bulgeAtMid = 0.16f)
            if (isHeavyArm || isMidArm) {
                // Upper-arm rerebrace steel band & brass rivet
                val midArmX = (pUp.x + pLo.x) * 0.5f
                val midArmY = (pUp.y + pLo.y) * 0.5f
                val midArmZ = (pUp.z + pLo.z) * 0.5f
                mb.addBoneTube(
                    Vec3(midArmX, midArmY + 0.026f, midArmZ),
                    Vec3(midArmX, midArmY - 0.026f, midArmZ),
                    0.069f, 0.067f, 0.065f, 0.063f, jUp, jLo, matGold, spec.accentR, spec.accentG, spec.accentB, rings = 2, segs = 10
                )
                mb.addSculptedDome(pLo.x, pLo.y, pLo.z, 0.066f, 0.062f, 0.068f, -1.1f, 1.1f, 0f, PI.toFloat() * 2f, 5, 10, jLo, matSteel, steelR, steelG, steelB, ridgeZ = 0.14f)
                // Side wing fin on couter elbow guard
                mb.addSculptedDome(pLo.x + sSign * 0.058f, pLo.y, pLo.z - 0.01f, 0.016f, 0.044f, 0.048f, -1.0f, 1.0f, 0f, PI.toFloat() * 2f, 3, 6, jLo, matGold, spec.accentR, spec.accentG, spec.accentB)
            } else {
                // Padded leather elbow cop guard on light infantry, archers, skirmishers & recruits
                mb.addSculptedDome(pLo.x, pLo.y, pLo.z, 0.062f, 0.056f, 0.062f, -1.0f, 1.0f, 0f, PI.toFloat() * 2f, 4, 8, jLo, matLeather, leatherR * 0.88f, leatherG * 0.86f, leatherB * 0.82f)
            }
            val vamMat = if (isHeavyArm || isMidArm) matSteel else matLeather
            val vamR = if (vamMat == matSteel) steelR else leatherR
            val vamG = if (vamMat == matSteel) steelG else leatherG
            val vamB = if (vamMat == matSteel) steelB else leatherB
            mb.addBoneTube(pLo, pHand, 0.056f, 0.054f, 0.040f, 0.038f, jLo, jHand, vamMat, vamR, vamG, vamB, rings = 5, segs = 12, bulgeAtMid = 0.12f)
            // Three leather/brass forearm bracer lacing straps wrapping EVERY unit's vambrace
            for (bi in 0..2) {
                val bt = 0.24f + bi * 0.26f
                val bx = pLo.x + (pHand.x - pLo.x) * bt
                val by = pLo.y + (pHand.y - pLo.y) * bt
                val bz = pLo.z + (pHand.z - pLo.z) * bt
                val br = 0.058f - bt * 0.014f
                val bMat = if (isHeavyArm && bi == 1) matGold else matLeather
                val bR = if (bMat == matGold) spec.accentR else leatherR * 0.68f
                val bG = if (bMat == matGold) spec.accentG else leatherG * 0.65f
                val bB = if (bMat == matGold) spec.accentB else leatherB * 0.62f
                mb.addBoneTube(
                    Vec3(bx, by + 0.012f, bz), Vec3(bx, by - 0.012f, bz),
                    br, br, br, br, jLo, jHand, bMat, bR, bG, bB, rings = 2, segs = 8
                )
            }
            if (isHeavyArm) {
                // Raised lateral steel vambrace keel ridge + gilded gauntlet cuff rim
                mb.addBoneTube(
                    Vec3(pLo.x + sSign * 0.050f, pLo.y - 0.04f, pLo.z),
                    Vec3(pHand.x + sSign * 0.036f, pHand.y + 0.07f, pHand.z),
                    0.008f, 0.007f, 0.007f, 0.006f,
                    jLo, jHand, matGold, spec.accentR, spec.accentG, spec.accentB, rings = 2, segs = 6
                )
                mb.addBoneTube(
                    Vec3(pHand.x, pHand.y + 0.068f, pHand.z),
                    Vec3(pHand.x, pHand.y + 0.048f, pHand.z),
                    0.053f, 0.049f, 0.050f, 0.046f,
                    jHand, jHand, matGold, spec.accentR, spec.accentG, spec.accentB, rings = 2, segs = 10
                )
            }

            // Articulated Hourglass Gauntlet / Leather Glove (flared cuff + palm + knuckle ridge + fingers + thumb)
            val handMat = if (isPlateLike) matSteel else matLeather
            val hR = if (handMat == matSteel) steelR else leatherR * 0.90f
            val hG = if (handMat == matSteel) steelG else leatherG * 0.90f
            val hB = if (handMat == matSteel) steelB else leatherB * 0.90f
            mb.addBoneTube(
                Vec3(pHand.x, pHand.y + 0.06f, pHand.z),
                Vec3(pHand.x, pHand.y + 0.005f, pHand.z),
                0.050f, 0.046f, 0.036f, 0.030f, jHand, jHand, handMat, hR, hG, hB, rings = 3, segs = 10
            )
            mb.addBoneTube(
                Vec3(pHand.x, pHand.y + 0.005f, pHand.z),
                Vec3(pHand.x, pHand.y - 0.058f, pHand.z + 0.008f),
                0.039f, 0.025f, 0.036f, 0.022f, jHand, jHand, handMat, hR, hG, hB, rings = 3, segs = 10
            )
            // Knuckle plate ridge & wrist cuff band across EVERY unit's hand/glove
            if (isHeavyArm) {
                mb.addSculptedDome(pHand.x, pHand.y - 0.050f, pHand.z + 0.018f, 0.038f, 0.014f, 0.016f, -1.0f, 1.0f, 0f, PI.toFloat() * 2f, 2, 6, jHand, matGold, spec.accentR, spec.accentG, spec.accentB)
            } else {
                mb.addSculptedDome(pHand.x, pHand.y - 0.048f, pHand.z + 0.016f, 0.035f, 0.011f, 0.012f, -1.0f, 1.0f, 0f, PI.toFloat() * 2f, 2, 6, jHand, if (isMidArm) matIron else matLeather, if (isMidArm) 0.56f else leatherR * 0.72f, if (isMidArm) 0.58f else leatherG * 0.68f, if (isMidArm) 0.62f else leatherB * 0.62f)
                mb.addBoneTube(
                    Vec3(pHand.x, pHand.y + 0.058f, pHand.z),
                    Vec3(pHand.x, pHand.y + 0.040f, pHand.z),
                    0.050f, 0.047f, 0.048f, 0.045f,
                    jHand, jHand, matLeather, leatherR * 0.68f, leatherG * 0.64f, leatherB * 0.58f, rings = 2, segs = 10
                )
            }
            // Sculpted curled finger mass + opposed thumb
            for (fi in 0..3) {
                val fxOff = (fi - 1.5f) * 0.017f
                mb.addBoneTube(
                    Vec3(pHand.x + fxOff, pHand.y - 0.054f, pHand.z + 0.008f),
                    Vec3(pHand.x + fxOff, pHand.y - 0.098f, pHand.z - 0.010f),
                    0.008f, 0.0075f, 0.006f, 0.0055f, jHand, jHand, handMat, hR * 0.90f, hG * 0.90f, hB * 0.90f, rings = 3, segs = 6
                )
            }
            mb.addBoneTube(
                Vec3(pHand.x - sSign * 0.034f, pHand.y - 0.028f, pHand.z + 0.010f),
                Vec3(pHand.x - sSign * 0.042f, pHand.y - 0.070f, pHand.z + 0.022f),
                0.010f, 0.009f, 0.007f, 0.006f, jHand, jHand, handMat, hR * 0.92f, hG * 0.92f, hB * 0.92f, rings = 2, segs = 6
            )
        }

        // 4) ARTICULATED LEGS, WINGED POLEYNS, FLUTED GREAVES, SABATONS & CAVALRY SPURS
        for (side in 0..1) {
            val isLeft = side == 0
            val sSign = if (isLeft) -1f else 1f
            val jUp = if (isLeft) jUpLegL else jUpLegR
            val jLo = if (isLeft) jLoLegL else jLoLegR
            val jFt = if (isLeft) jFootL else jFootR
            val pUp = wp[jUp]; val pLo = wp[jLo]; val pFt = wp[jFt]

            val thighMat = if (spec.hasLegGreaves && isPlateLike) matSteel else matCloth
            val thighR = if (thighMat == matSteel) steelR * 0.94f else 0.36f
            val thighG = if (thighMat == matSteel) steelG * 0.94f else 0.30f
            val thighB = if (thighMat == matSteel) steelB * 0.96f else 0.25f
            mb.addBoneTube(pUp, pLo, 0.096f * bScale, 0.098f * bScale, 0.068f, 0.070f, jUp, jLo, thighMat, thighR, thighG, thighB, rings = 6, segs = 16, bulgeAtMid = 0.16f)

            if (spec.hasLegGreaves || isHeavyArm) {
                mb.addSculptedDome(pLo.x, pLo.y + 0.012f, pLo.z + 0.026f, 0.078f, 0.084f, 0.080f, -1.1f, 1.1f, -1.5f, 1.5f, 5, 12, jLo, matSteel, steelR, steelG, steelB, ridgeZ = 0.22f)
                mb.addSculptedDome(pLo.x + sSign * 0.068f, pLo.y + 0.01f, pLo.z + 0.01f, 0.018f, 0.056f, 0.052f, -1.0f, 1.0f, 0f, PI.toFloat() * 2f, 3, 6, jLo, matSteel, steelR * 0.95f, steelG * 0.95f, steelB * 0.98f)
                mb.addSculptedDome(pLo.x, pLo.y + 0.012f, pLo.z + 0.098f, 0.022f, 0.022f, 0.014f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jLo, matGold, spec.accentR, spec.accentG, spec.accentB)
            } else {
                // Reinforced stitched leather knee-cop pad & brass buckle strap on every light/mid soldier
                mb.addSculptedDome(pLo.x, pLo.y + 0.012f, pLo.z + 0.022f, 0.072f, 0.074f, 0.072f, -1.1f, 1.1f, -1.4f, 1.4f, 4, 10, jLo, matLeather, leatherR * 0.88f, leatherG * 0.84f, leatherB * 0.78f)
                mb.addBoneTube(Vec3(pLo.x, pLo.y + 0.008f, pLo.z), Vec3(pLo.x, pLo.y - 0.012f, pLo.z), 0.074f, 0.074f, 0.074f, 0.074f, jLo, jLo, matLeather, leatherR * 0.68f, leatherG * 0.64f, leatherB * 0.60f, rings = 2, segs = 10)
            }

            val shinMat = if (spec.hasLegGreaves) matSteel else matLeather
            val shR = if (shinMat == matSteel) steelR else leatherR
            val shG = if (shinMat == matSteel) steelG else leatherG
            val shB = if (shinMat == matSteel) steelB else leatherB
            mb.addBoneTube(pLo, Vec3(pFt.x, pFt.y + 0.09f, pFt.z - 0.06f), 0.070f, 0.074f, 0.048f, 0.052f, jLo, jFt, shinMat, shR, shG, shB, rings = 6, segs = 14, bulgeAtMid = 0.20f, bulgeCenter = 0.34f)
            // Universal turned-over boot cuff / calf strap & ankle buckle on EVERY unit's boots
            mb.addBoneTube(
                Vec3(pLo.x, pLo.y - 0.055f, pLo.z - 0.005f),
                Vec3(pLo.x, pLo.y - 0.105f, pLo.z - 0.010f),
                0.080f, 0.082f, 0.074f, 0.076f,
                jLo, jLo, if (spec.hasLegGreaves) matGold else matLeather,
                if (spec.hasLegGreaves) spec.accentR else leatherR * 0.72f,
                if (spec.hasLegGreaves) spec.accentG else leatherG * 0.66f,
                if (spec.hasLegGreaves) spec.accentB else leatherB * 0.60f,
                rings = 2, segs = 10
            )
            mb.addBoneTube(
                Vec3(pFt.x, pFt.y + 0.12f, pFt.z - 0.048f),
                Vec3(pFt.x, pFt.y + 0.09f, pFt.z - 0.052f),
                0.058f, 0.060f, 0.056f, 0.058f,
                jFt, jFt, matLeather, leatherR * 0.66f, leatherG * 0.60f, leatherB * 0.54f, rings = 2, segs = 10
            )
            mb.addSculptedDome(pFt.x + sSign * 0.056f, pFt.y + 0.105f, pFt.z - 0.040f, 0.010f, 0.015f, 0.015f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jFt, matGold, spec.accentR, spec.accentG, spec.accentB)
            if (spec.hasLegGreaves) {
                // Raised anterior shin keel + upper knee-trim rivets
                mb.addBoneTube(Vec3(pLo.x, pLo.y - 0.06f, pLo.z + 0.072f), Vec3(pFt.x, pFt.y + 0.11f, pFt.z - 0.008f), 0.012f, 0.012f, 0.010f, 0.010f, jLo, jFt, matGold, spec.accentR, spec.accentG, spec.accentB, rings = 3, segs = 6)
            }

            val footMat = if (isPlateLike && spec.hasLegGreaves) matSteel else matLeather
            val ftR = if (footMat == matSteel) steelR * 0.9f else leatherR * 0.80f
            val ftG = if (footMat == matSteel) steelG * 0.9f else leatherG * 0.80f
            val ftB = if (footMat == matSteel) steelB * 0.9f else leatherB * 0.80f
            mb.addLoft(rings = 8, segs = 14, matLayer = footMat, cr = ftR, cg = ftG, cb = ftB) { t, a, out ->
                val ca = cos(a); val sa = sin(a)
                val zPos = pFt.z - 0.11f + t * 0.26f
                val lameRipple = if (footMat == matSteel && t in 0.25f..0.78f) sin(t * 36f) * 0.004f else 0f
                val rx = 0.058f * (0.85f + 0.25f * sin(t * PI.toFloat())) * (1f - (t - 0.70f).coerceAtLeast(0f) * 2.0f).coerceAtLeast(0.32f)
                val ry = 0.048f * (1f - t * 0.56f).coerceAtLeast(0.28f) + lameRipple
                out.x = pFt.x + ca * rx
                out.y = (0.042f + sa * ry).coerceAtLeast(0f)
                out.z = zPos
                out.nx = ca; out.ny = sa; out.nz = if (t > 0.82f) 0.55f else 0f
                out.ao = (0.68f + 0.32f * ((sa + 1f) * 0.5f))
                out.j0 = jFt; out.w0 = 1f
            }
            // Reinforced heel cap & toe welt rim on every unit's boots/sabatons
            mb.addBoneTube(
                Vec3(pFt.x, 0.018f, pFt.z - 0.10f),
                Vec3(pFt.x, 0.018f, pFt.z - 0.04f),
                0.050f, 0.018f, 0.048f, 0.018f,
                jFt, jFt, matLeather, 0.20f, 0.15f, 0.12f, rings = 2, segs = 8
            )
            mb.addSculptedDome(
                pFt.x, 0.022f, pFt.z + 0.118f,
                0.036f, 0.024f, 0.038f, -0.4f, 1.2f, -1.2f, 1.2f,
                2, 6, jFt, if (isMidArm || isHeavyArm) matIron else matLeather,
                if (isMidArm || isHeavyArm) 0.56f else leatherR * 0.62f,
                if (isMidArm || isHeavyArm) 0.58f else leatherG * 0.56f,
                if (isMidArm || isHeavyArm) 0.62f else leatherB * 0.52f
            )
            // Forged brass rowel spur & star wheel disc on knights & lords
            if (isHeavyArm || isNobleOrLord) {
                mb.addBoneTube(
                    Vec3(pFt.x, 0.042f, pFt.z - 0.105f),
                    Vec3(pFt.x, 0.042f, pFt.z - 0.165f),
                    0.009f, 0.008f, 0.012f, 0.005f,
                    jFt, jFt, matGold, spec.accentR, spec.accentG, spec.accentB, rings = 2, segs = 6
                )
                mb.addSculptedDome(
                    pFt.x, 0.042f, pFt.z - 0.168f,
                    0.006f, 0.024f, 0.024f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                    2, 8, jFt, matGold, spec.accentR, spec.accentG, spec.accentB
                )
            }
        }

        // Apply per-unit height scale around grounded feet y=0
        val outVerts = mb.verts.toFloatArray()
        if (abs(spec.heightScale - 1f) > 0.002f) {
            var i = 0
            while (i < outVerts.size) {
                outVerts[i + 1] *= spec.heightScale
                i += GlbAssetLoader.SKINNED_STRIDE_FLOATS
            }
        }
        return outVerts to mb.indices.toIntArray()
    }

    fun buildHorse(
        assetPath: String,
        jointNames: Array<String>,
        parentIndices: IntArray,
        bindTranslations: FloatArray,
        bindRotations: FloatArray
    ): Pair<FloatArray, IntArray> = buildHorseForSpec(
        spec = TroopModelBlueprint.resolveHorseFromAssetPath(assetPath),
        jointNames = jointNames,
        parentIndices = parentIndices,
        bindTranslations = bindTranslations,
        bindRotations = bindRotations
    )

    fun buildHorseForSpec(
        spec: HorseModelSpec,
        jointNames: Array<String>,
        parentIndices: IntArray,
        bindTranslations: FloatArray,
        bindRotations: FloatArray
    ): Pair<FloatArray, IntArray> {
        val mb = MeshBuilder(jointNames.size)
        val wp = resolveJointWorldPositions(parentIndices, bindTranslations, bindRotations)

        val jPelvis = findJoint(jointNames, "pelvis", 1)
        val jSpine = findJoint(jointNames, "spine", 2)
        val jWithers = findJoint(jointNames, "withers", 3)
        val jNeck = findJoint(jointNames, "neck", 4)
        val jHead = findJoint(jointNames, "head", 5)
        val jMuzzle = findJoint(jointNames, "muzzle", 6)
        val jTail = findJoint(jointNames, "tail", 7)
        val jFLUp = findJoint(jointNames, "front_l_upper", 8)
        val jFLLo = findJoint(jointNames, "front_l_lower", 9)
        val jFRUp = findJoint(jointNames, "front_r_upper", 10)
        val jFRLo = findJoint(jointNames, "front_r_lower", 11)
        val jBLUp = findJoint(jointNames, "rear_l_upper", 12)
        val jBLLo = findJoint(jointNames, "rear_l_lower", 13)
        val jBRUp = findJoint(jointNames, "rear_r_upper", 14)
        val jBRLo = findJoint(jointNames, "rear_r_lower", 15)

        val coatMat = PbrMaterialBank.MAT_HORSE_NEUTRAL
        val coatR = spec.coatR; val coatG = spec.coatG; val coatB = spec.coatB
        val maneR = spec.maneR; val maneG = spec.maneG; val maneB = spec.maneB
        val matLeather = PbrMaterialBank.MAT_LEATHER
        val matIron = PbrMaterialBank.MAT_DARK_IRON
        val matGold = PbrMaterialBank.MAT_GOLD
        val matCloth = PbrMaterialBank.MAT_CLOTH
        val bulk = spec.bulkScale

        // Dark "points" shading (muzzle, lower legs, ears) like real Bannerlord dapple greys & bays
        val darkPointR = coatR * 0.36f + maneR * 0.24f
        val darkPointG = coatG * 0.34f + maneG * 0.24f
        val darkPointB = coatB * 0.34f + maneB * 0.24f

        // 1) NOBLE MUSCULAR EQUINE BARREL (broad rounded croup, tucked athletic flank, deep sternum chest keel, pectoral split, proud withers)
        mb.addLoft(rings = 22, segs = 28, matLayer = coatMat, cr = coatR, cg = coatG, cb = coatB, uScale = 2.6f, vScale = 2.6f) { t, a, out ->
            val x = -0.96f + t * 1.76f
            // Sweeping equestrian topline: high croup -> graceful saddle dip -> tall proud withers
            val yTop = when {
                t < 0.24f -> 1.12f + sin((t / 0.24f) * PI.toFloat() * 0.5f) * 0.24f
                t < 0.56f -> 1.36f - sin(((t - 0.24f) / 0.32f) * PI.toFloat()) * 0.095f
                t < 0.78f -> 1.36f + sin(((t - 0.56f) / 0.22f) * PI.toFloat() * 0.5f) * 0.075f
                else -> 1.435f - ((t - 0.78f) / 0.22f).pow(1.4f) * 0.24f
            }
            // Sweeping underline: rounded buttock -> tucked athletic flank -> deep barrel -> very deep chest keel
            val yBot = when {
                t < 0.16f -> 1.06f - (t / 0.16f) * 0.26f
                t < 0.38f -> 0.80f - ((t - 0.16f) / 0.22f) * 0.04f
                t < 0.68f -> 0.76f - sin(((t - 0.38f) / 0.30f) * PI.toFloat() * 0.5f) * 0.08f
                t < 0.88f -> 0.68f + ((t - 0.68f) / 0.20f) * 0.08f
                else -> 0.76f + ((t - 0.88f) / 0.12f).pow(1.3f) * 0.24f
            }
            val yCenter = (yTop + yBot) * 0.5f
            val ry = ((yTop - yBot) * 0.5f).coerceAtLeast(0.06f) * (0.94f + bulk * 0.06f)
            // Lateral width: muscular round haunches, leaner flank, broad sprung ribs, wide muscular chest/shoulders
            val rzProfile = when {
                t < 0.14f -> 0.12f + sin((t / 0.14f) * PI.toFloat() * 0.5f) * 0.20f
                t < 0.34f -> 0.32f - ((t - 0.14f) / 0.20f) * 0.04f
                t < 0.56f -> 0.28f + sin(((t - 0.34f) / 0.22f) * PI.toFloat()) * 0.032f
                t < 0.78f -> 0.28f + sin(((t - 0.56f) / 0.22f) * PI.toFloat()) * 0.048f
                else -> 0.28f * (1f - ((t - 0.78f) / 0.22f).pow(1.25f) * 0.58f)
            } * bulk
            val ca = cos(a); val sa = sin(a)
            val spineGroove = if (sa > 0.78f && t in 0.18f..0.72f) -0.018f * ((sa - 0.78f) / 0.22f) else 0f
            // Prominent front pectoral split (Image 1!)
            val pecSplit = if (t > 0.74f && sa in -0.55f..0.28f) {
                val pEnv = sin(((t - 0.74f) / 0.26f) * PI.toFloat())
                val lobe = (1f - exp(-ca * ca * 18f)) * 0.036f - exp(-ca * ca * 42f) * 0.016f
                lobe * pEnv
            } else 0f
            // Defined muscular shoulder scapula & rear quarter swell
            val scapula = if (t in 0.62f..0.84f && abs(ca) > 0.60f && sa > -0.25f) {
                0.026f * sin(((t - 0.62f) / 0.22f) * PI.toFloat()) * (1f - sa * 0.2f)
            } else 0f
            val haunchDapple = if (t in 0.08f..0.32f && abs(ca) > 0.52f && sa > -0.2f) {
                0.022f * sin(((t - 0.08f) / 0.24f) * PI.toFloat())
            } else 0f
            // Deep ribcage flattening & subtle sternum keel ridge
            val ribFlat = if (t in 0.34f..0.64f && abs(ca) > 0.70f) -0.010f else 0f
            val dappleShade = 1f + sin(x * 16f + ca * 9f) * cos(sa * 12f - x * 11f) * (if (coatR > 0.66f) 0.065f else 0.025f)

            out.x = x + pecSplit * 0.55f
            out.y = yCenter + sa * ry + spineGroove
            out.z = ca * (rzProfile + scapula + haunchDapple + ribFlat + pecSplit * 0.35f)
            out.nx = if (t < 0.12f) -0.70f else if (t > 0.86f) 0.76f else 0f
            out.ny = sa; out.nz = ca
            out.ao = ((0.62f + 0.40f * ((sa + 1f) * 0.5f)) * dappleShade).coerceIn(0.50f, 1.06f)
            if (t < 0.45f) {
                out.j0 = jPelvis; out.j1 = jSpine; out.w1 = (t / 0.45f).coerceIn(0f, 1f); out.w0 = 1f - out.w1
            } else {
                out.j0 = jSpine; out.j1 = jWithers; out.w1 = ((t - 0.45f) / 0.45f).coerceIn(0f, 1f); out.w0 = 1f - out.w1
            }
        }

        // 2) GRACEFUL ARCHED SWAN NECK (broad muscular base tapering sharply to refined throatlatch — Image 1!)
        val pWithers = wp[jWithers]
        mb.addLoft(rings = 16, segs = 24, matLayer = coatMat, cr = coatR, cg = coatG, cb = coatB, uScale = 2.0f, vScale = 2.2f) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            // Graceful S-curve spine climbing high from deep inside chest/withers to alert poll
            val nx = 0.50f + t * 0.48f + sin(t * PI.toFloat()) * 0.065f
            val ny = 1.08f + t * 0.72f + sin(t * PI.toFloat() * 0.85f) * 0.085f
            // Strong taper: broad deep base (0.33) -> sleek throatlatch (0.14)
            val ry = (0.335f * (1f - t * 0.58f) + sin(t * PI.toFloat()) * 0.032f) * bulk
            val rz = (0.232f * (1f - t * 0.50f)) * bulk
            // Distinct jugular groove, proud arched crest, windpipe underside curve
            val jugular = if (abs(ca) > 0.52f && sa in -0.68f..0.12f) -0.018f * sin(t * PI.toFloat()) else 0f
            val crest = if (sa > 0.60f) 0.028f * ((sa - 0.60f) / 0.40f) * sin(t * PI.toFloat() * 0.9f) else 0f
            val throatArch = if (t > 0.74f && sa < -0.25f) -0.018f * ((t - 0.74f) / 0.26f) else 0f
            val shade = 0.70f + 0.32f * ((sa + 1f) * 0.5f) - (if (jugular < -0.005f) 0.11f else 0f)
            val blendDark = (1f - smoothstepSimple(0.32f, 0.92f, sa)) * 0.06f
            out.x = nx - sa * (0.15f * (1f - t * 0.32f))
            out.y = ny + sa * (ry + crest + throatArch)
            out.z = ca * (rz + jugular)
            out.nx = 0.48f; out.ny = sa * 0.85f; out.nz = ca
            out.ao = (shade - blendDark).coerceIn(0.56f, 1.05f)
            out.j0 = jNeck; out.w0 = (1f - t * 0.72f).coerceIn(0f, 1f); out.j1 = jHead; out.w1 = (t * 0.72f).coerceIn(0f, 1f)
        }

        // 3) CHISELED BANNERLORD EQUINE HEAD (noble ~50° angle, rounded jowl, concave nasal dish, eye sockets, velvety dark muzzle, flared nostrils, curved cupped ears!)
        val headBaseX = 0.94f
        val headBaseY = 1.79f
        val headLenX = 0.42f
        val headDropY = 0.44f
        mb.addLoft(rings = 18, segs = 26, matLayer = coatMat, cr = coatR, cg = coatG, cb = coatB, uScale = 1.8f, vScale = 2.0f) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            val absZ = abs(ca)
            // Classic equine silhouette: wide rounded cheek/jowl -> tapered nasal bridge -> subtly flared soft muzzle
            val jowl = if (t in 0.06f..0.38f && sa < 0.05f) {
                0.064f * sin(((t - 0.06f) / 0.32f) * PI.toFloat()) * (1f - sa * 0.3f)
            } else 0f
            val forehead = if (t in 0.06f..0.34f && sa > 0.42f) {
                0.024f * sin(((t - 0.06f) / 0.28f) * PI.toFloat())
            } else 0f
            // Subtle warmblood/Arabian concave dish across mid-nose bridge
            val nasalDish = if (t in 0.34f..0.78f && sa > 0.52f) {
                -0.018f * sin(((t - 0.34f) / 0.44f) * PI.toFloat())
            } else 0f
            // Distinct brow ridge & hollowed eye sockets around t=0.22..0.38
            val browArch = if (t in 0.18f..0.36f && absZ in 0.42f..0.82f && sa > 0.38f) 0.018f else 0f
            val eyeSocket = if (t in 0.22f..0.38f && absZ > 0.68f && sa in -0.05f..0.52f) -0.024f else 0f
            // Sculpted flared nostrils & chin/muzzle fullness
            val nostrilFlare = if (t in 0.72f..0.92f && absZ > 0.38f && sa in -0.35f..0.48f) {
                0.028f * sin(((t - 0.72f) / 0.20f) * PI.toFloat())
            } else 0f
            val muzzleSoft = if (t in 0.80f..0.98f) 0.018f * sin(((t - 0.80f) / 0.18f) * PI.toFloat()) else 0f
            // Taper cleanly along the nose while keeping strong rectangular-oval cranial cheekbones
            val baseRz = (0.148f * (1f - t * 0.48f)) + (if (t in 0.10f..0.34f) 0.018f else 0f) + nostrilFlare + eyeSocket * 0.55f + muzzleSoft * 0.6f
            val baseRy = (0.165f * (1f - t * 0.46f)) + (if (sa < 0f && t < 0.36f) jowl else 0f) + forehead + nasalDish + browArch + muzzleSoft
            // Rotate cross-section along downward head tilt (~46° forward-down)
            val cx = headBaseX + t * headLenX
            val cy = headBaseY - t * headDropY
            val tiltSin = 0.72f
            val tiltCos = 0.69f
            out.x = cx + sa * baseRy * tiltSin
            out.y = cy + sa * baseRy * tiltCos
            out.z = ca * baseRz
            out.nx = (if (t > 0.84f) 0.78f else 0.32f) + sa * tiltSin * 0.65f
            out.ny = sa * tiltCos * 0.88f
            out.nz = ca
            // Darken muzzle & eye rings naturally like Image 1!
            val muzzleDark = smoothstepSimple(0.60f, 0.90f, t) * 0.50f
            val eyeDark = if (eyeSocket < -0.008f) 0.26f else 0f
            out.ao = (0.86f + 0.18f * ((sa + 1f) * 0.5f) - muzzleDark - eyeDark).coerceIn(0.32f, 1.05f)
            out.j0 = jHead; out.w0 = (1f - t * 0.65f).coerceIn(0f, 1f); out.j1 = jMuzzle; out.w1 = (t * 0.65f).coerceIn(0f, 1f)
        }
        // Soft velvety dark muzzle cap & lip groove
        mb.addSculptedDome(
            headBaseX + headLenX * 0.96f, headBaseY - headDropY * 0.96f, 0f,
            0.068f, 0.072f, 0.088f, -1.2f, 1.2f, -1.4f, 1.4f,
            5, 12, jMuzzle, coatMat, darkPointR * 0.72f, darkPointG * 0.68f, darkPointB * 0.68f
        )
        // Glossy obsidian eyeballs, eyelids, dark nostril cavities, and curved hollow-cupped forward ears!
        for (side in intArrayOf(-1, 1)) {
            val eyeX = headBaseX + 0.145f
            val eyeY = headBaseY - 0.075f
            val eyeZ = side * 0.106f
            // Dark eyelid bezel rim
            mb.addSculptedDome(
                eyeX, eyeY, eyeZ,
                0.028f, 0.022f, 0.015f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                3, 10, jHead, matLeather, 0.11f, 0.09f, 0.08f
            )
            // Living glossy dark eye lens
            mb.addSculptedDome(
                eyeX + 0.008f, eyeY, eyeZ + side * 0.008f,
                0.018f, 0.016f, 0.012f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                3, 8, jHead, PbrMaterialBank.MAT_STEEL, 0.06f, 0.05f, 0.05f
            )
            // Recessed flared dark nostrils
            mb.addSculptedDome(
                headBaseX + 0.375f, headBaseY - 0.335f, side * 0.068f,
                0.018f, 0.026f, 0.012f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                3, 8, jMuzzle, matIron, 0.05f, 0.04f, 0.04f
            )
            // Sculpted curved, tapered, laterally cupped alert horse ear (Image 1!)
            mb.addLoft(rings = 6, segs = 10, matLayer = coatMat, cr = darkPointR * 1.15f, cg = darkPointG * 1.15f, cb = darkPointB * 1.15f) { t, a, out ->
                val ca = cos(a); val sa = sin(a)
                val taper = (1f - t * 0.86f).coerceAtLeast(0.08f)
                val cup = if (sa > 0.15f) -0.012f * sin(t * PI.toFloat()) else 0f // Forward-facing ear hollow
                val earCurveX = headBaseX - 0.02f + t * 0.068f + sin(t * PI.toFloat()) * 0.014f
                val earCurveY = headBaseY + 0.115f + t * 0.175f
                val earCurveZ = side * (0.072f + t * 0.046f - t * t * 0.016f)
                out.x = earCurveX + sa * (0.022f * taper + cup)
                out.y = earCurveY
                out.z = earCurveZ + ca * (0.036f * taper)
                out.nx = sa * 0.7f; out.ny = 0.25f; out.nz = ca * 0.8f
                out.ao = (if (sa > 0.15f) 0.56f else 0.94f) - t * 0.16f
                out.j0 = jHead; out.w0 = 1f
            }
        }
        // Full crest mane ridge + 9 layered silky locks draping down the neck crest
        mb.addLoft(rings = 12, segs = 10, matLayer = PbrMaterialBank.MAT_HORSEHAIR, cr = maneR, cg = maneG, cb = maneB) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            val mx = 0.34f + t * 0.56f + sin(t * PI.toFloat()) * 0.045f
            val my = 1.40f + t * 0.46f + sin(t * PI.toFloat() * 0.85f) * 0.085f
            val hRad = 0.048f + sin(t * PI.toFloat()) * 0.026f
            out.x = mx - sa * 0.035f
            out.y = my + sa * hRad
            out.z = ca * (0.044f + sin(t * PI.toFloat()) * 0.022f)
            out.nx = -0.35f; out.ny = 0.75f; out.nz = ca
            out.ao = 0.76f + 0.18f * ((sa + 1f) * 0.5f)
            out.j0 = jNeck; out.w0 = 1f - t * 0.55f; out.j1 = jHead; out.w1 = t * 0.55f
        }
        for (li in 0..11) {
            val lt = 0.05f + li * 0.082f
            val mx = 0.34f + lt * 0.56f + sin(lt * PI.toFloat()) * 0.045f
            val my = 1.38f + lt * 0.46f + sin(lt * PI.toFloat() * 0.85f) * 0.085f
            val sideOff = if (li % 4 == 2) -1f else 1f
            val drop = 0.16f + (li % 3) * 0.042f
            mb.addBoneTube(
                Vec3(mx, my + 0.02f, sideOff * 0.02f),
                Vec3(mx + 0.022f, my - drop, sideOff * (0.148f + (1f - lt) * 0.045f)),
                0.032f, 0.017f, 0.008f, 0.006f,
                jNeck, jNeck, PbrMaterialBank.MAT_HORSEHAIR, maneR * 0.90f, maneG * 0.90f, maneB * 0.90f, rings = 3, segs = 6
            )
            // Small gilded mane-braid ribbon tie rings on warhorses
            if (li % 2 == 1) {
                mb.addSculptedDome(
                    mx + 0.008f, my + 0.026f, sideOff * 0.040f,
                    0.015f, 0.015f, 0.014f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                    2, 6, jNeck, matGold, 0.90f, 0.74f, 0.34f
                )
            }
        }
        // Wispy swept forelock cascading cleanly between the ears over the forehead (Image 1!)
        for (fi in -1..1) {
            mb.addBoneTube(
                Vec3(headBaseX + 0.04f, headBaseY + 0.145f, fi * 0.024f),
                Vec3(headBaseX + 0.15f, headBaseY - 0.005f - abs(fi) * 0.018f, fi * 0.056f),
                0.022f, 0.012f, 0.006f, 0.005f,
                jHead, jHead, PbrMaterialBank.MAT_HORSEHAIR, maneR, maneG, maneB, rings = 3, segs = 6
            )
        }
        // High-set arching silky Bannerlord horse tail + layered cascading outer locks
        val pTail = wp[jTail]
        mb.addLoft(rings = 12, segs = 14, matLayer = PbrMaterialBank.MAT_HORSEHAIR, cr = maneR, cg = maneG, cb = maneB) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            val archOut = sin(t * PI.toFloat() * 0.65f) * 0.18f + t * 0.14f
            val rad = (0.058f + sin(t * PI.toFloat() * 0.72f) * 0.068f) * (1f - t * 0.30f)
            val wave = sin(a * 4f + t * 2f) * 0.14f * t
            out.x = pTail.x + 0.08f - archOut + ca * rad
            out.y = pTail.y + 0.24f - t * 0.88f
            out.z = sa * rad * (1f + wave)
            out.nx = -0.45f; out.ny = -0.15f; out.nz = sa
            out.ao = 0.78f - t * 0.18f + wave * 0.2f
            out.j0 = jTail; out.w0 = 1f
        }
        for (ti in -1..1) {
            val tz = ti * 0.048f
            val drop = 0.90f + (if (ti == 0) 0.08f else 0f)
            mb.addBoneTube(
                Vec3(pTail.x - 0.04f, pTail.y + 0.08f, tz * 0.6f),
                Vec3(pTail.x - 0.29f, pTail.y + 0.24f - drop, tz * 1.65f),
                0.028f, 0.020f, 0.008f, 0.006f,
                jTail, jTail, PbrMaterialBank.MAT_HORSEHAIR, maneR * 0.88f, maneG * 0.88f, maneB * 0.88f, rings = 4, segs = 6
            )
        }

        // 4) ATHLETIC ANATOMICAL LEGS (muscular forearm/thigh, bony knees, true angled rear hock, forward-sloped pasterns, grounded trapezoidal hooves & dark points!)
        for (side in 0..1) {
            val zSign = if (side == 0) -1f else 1f
            val zPos = zSign * 0.175f * bulk
            val jFUp = if (side == 0) jFLUp else jFRUp
            val jFLo = if (side == 0) jFLLo else jFRLo
            val jBUp = if (side == 0) jBLUp else jBRUp
            val jBLo = if (side == 0) jBLLo else jBRLo

            // --- FRONT LEG: muscular upper shoulder -> forearm -> bony knee/carpus -> slender cannon -> fetlock -> sloped pastern -> hoof ---
            val fHip = Vec3(0.54f, 0.96f, zPos)
            val fElbow = Vec3(0.50f, 0.74f, zPos)
            val fKnee = Vec3(0.57f, 0.50f, zPos)
            val fFetlock = Vec3(0.57f, 0.17f, zPos)
            val fCoronet = Vec3(0.64f, 0.082f, zPos)

            mb.addBoneTube(
                fHip, fElbow,
                0.106f * bulk, 0.092f * bulk, 0.074f * bulk, 0.064f * bulk,
                jFUp, jFUp, coatMat, coatR, coatG, coatB, rings = 4, segs = 12, bulgeAtMid = 0.14f
            )
            mb.addBoneTube(
                fElbow, fKnee,
                0.074f * bulk, 0.064f * bulk, 0.044f, 0.044f,
                jFUp, jFLo, coatMat, coatR * 0.92f, coatG * 0.92f, coatB * 0.92f, rings = 4, segs = 12, bulgeAtMid = 0.12f
            )
            // Distinct bony carpus (knee) joint
            mb.addSculptedDome(
                fKnee.x + 0.008f, fKnee.y, fKnee.z,
                0.048f, 0.046f, 0.042f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                3, 10, jFLo, coatMat, coatR * 0.76f, coatG * 0.74f, coatB * 0.74f
            )
            // Slender dark-shaded cannon bone + crisp rear flexor tendon ridge -> fetlock bulge
            mb.addBoneTube(
                fKnee, fFetlock,
                0.039f, 0.036f, 0.031f, 0.029f,
                jFLo, jFLo, coatMat, darkPointR * 1.18f, darkPointG * 1.18f, darkPointB * 1.18f, rings = 4, segs = 10
            )
            mb.addBoneTube(
                Vec3(fKnee.x - 0.024f, fKnee.y - 0.02f, fKnee.z),
                Vec3(fFetlock.x - 0.022f, fFetlock.y + 0.02f, fFetlock.z),
                0.015f, 0.012f, 0.013f, 0.011f,
                jFLo, jFLo, coatMat, darkPointR * 0.94f, darkPointG * 0.94f, darkPointB * 0.94f, rings = 3, segs = 6
            )
            mb.addSculptedDome(
                fFetlock.x, fFetlock.y, fFetlock.z,
                0.038f, 0.035f, 0.034f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                3, 8, jFLo, coatMat, darkPointR, darkPointG, darkPointB
            )
            mb.addBoneTube(
                fFetlock, fCoronet,
                0.032f, 0.030f, 0.040f, 0.038f,
                jFLo, jFLo, coatMat, darkPointR * 0.92f, darkPointG * 0.92f, darkPointB * 0.92f, rings = 3, segs = 10
            )
            // Silky destrier fetlock feathering tuft cascading behind lower pastern
            mb.addBoneTube(
                Vec3(fFetlock.x - 0.022f, fFetlock.y + 0.02f, fFetlock.z),
                Vec3(fCoronet.x - 0.056f, 0.035f, fCoronet.z),
                0.028f, 0.022f, 0.014f, 0.012f,
                jFLo, jFLo, PbrMaterialBank.MAT_HORSEHAIR, maneR * 0.92f + 0.08f, maneG * 0.92f + 0.08f, maneB * 0.92f + 0.08f, rings = 2, segs = 6
            )
            addHoof(mb, fCoronet, jFLo, matLeather, matIron)

            // --- HIND LEG: broad sculpted haunch/thigh -> stifle -> tapering gaskin -> angular backward hock -> cannon -> fetlock -> sloped pastern -> hoof ---
            val bHip = Vec3(-0.56f, 1.06f, zPos * 1.04f)
            val bStifle = Vec3(-0.48f, 0.78f, zPos * 1.02f)
            val bHock = Vec3(-0.74f, 0.49f, zPos)
            val bFetlock = Vec3(-0.70f, 0.17f, zPos)
            val bCoronet = Vec3(-0.63f, 0.082f, zPos)

            mb.addBoneTube(
                bHip, bStifle,
                0.156f * bulk, 0.128f * bulk, 0.104f * bulk, 0.088f * bulk,
                jBUp, jBUp, coatMat, coatR, coatG, coatB, rings = 4, segs = 14, bulgeAtMid = 0.16f
            )
            mb.addBoneTube(
                bStifle, bHock,
                0.102f * bulk, 0.084f * bulk, 0.048f, 0.042f,
                jBUp, jBLo, coatMat, coatR * 0.90f, coatG * 0.90f, coatB * 0.90f, rings = 5, segs = 12, bulgeAtMid = 0.12f
            )
            // Pointed backward-jutting equine hock joint
            mb.addSculptedDome(
                bHock.x - 0.018f, bHock.y + 0.012f, bHock.z,
                0.056f, 0.054f, 0.040f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                3, 10, jBLo, coatMat, coatR * 0.74f, coatG * 0.72f, coatB * 0.72f
            )
            mb.addBoneTube(
                bHock, bFetlock,
                0.041f, 0.036f, 0.031f, 0.029f,
                jBLo, jBLo, coatMat, darkPointR * 1.18f, darkPointG * 1.18f, darkPointB * 1.18f, rings = 4, segs = 10
            )
            mb.addBoneTube(
                Vec3(bHock.x - 0.026f, bHock.y - 0.02f, bHock.z),
                Vec3(bFetlock.x - 0.022f, bFetlock.y + 0.02f, bFetlock.z),
                0.016f, 0.012f, 0.013f, 0.011f,
                jBLo, jBLo, coatMat, darkPointR * 0.94f, darkPointG * 0.94f, darkPointB * 0.94f, rings = 3, segs = 6
            )
            mb.addSculptedDome(
                bFetlock.x, bFetlock.y, bFetlock.z,
                0.038f, 0.035f, 0.034f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                3, 8, jBLo, coatMat, darkPointR, darkPointG, darkPointB
            )
            mb.addBoneTube(
                bFetlock, bCoronet,
                0.032f, 0.030f, 0.040f, 0.038f,
                jBLo, jBLo, coatMat, darkPointR * 0.92f, darkPointG * 0.92f, darkPointB * 0.92f, rings = 3, segs = 10
            )
            mb.addBoneTube(
                Vec3(bFetlock.x - 0.022f, bFetlock.y + 0.02f, bFetlock.z),
                Vec3(bCoronet.x - 0.054f, 0.035f, bCoronet.z),
                0.028f, 0.022f, 0.014f, 0.012f,
                jBLo, jBLo, PbrMaterialBank.MAT_HORSEHAIR, maneR * 0.92f + 0.08f, maneG * 0.92f + 0.08f, maneB * 0.92f + 0.08f, rings = 2, segs = 6
            )
            addHoof(mb, bCoronet, jBLo, matLeather, matIron)
        }

        // 5) THICK QUILTED SADDLE SHABRACK PAD & DEEP HIGH-CANTLE MEDIEVAL WAR SADDLE (Images 2 & 3!)
        // Soft draped quilted wool saddle-blanket (MAT_CLOTH receives subtle faction heraldry!)
        mb.addLoft(rings = 8, segs = 18, matLayer = matCloth, cr = 0.88f, cg = 0.84f, cb = 0.76f, capBottom = false, capTop = false) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            val angSpan = (-0.30f + (a / (PI.toFloat() * 2f)) * (PI.toFloat() + 0.60f))
            val cs = cos(angSpan); val ss = sin(angSpan)
            val x = -0.44f + t * 0.84f
            out.x = x
            out.y = 1.07f + ss * 0.305f - (-ss).coerceAtLeast(0f) * 0.14f
            out.z = cs * 0.320f * bulk
            out.nx = 0f; out.ny = ss * 0.7f; out.nz = cs
            out.ao = 0.86f + ss * 0.10f
            out.j0 = jSpine; out.w0 = 1f
        }
        // Sculpted deep medieval leather war saddle with high supportive cantle & forward pommel bow
        mb.addLoft(rings = 10, segs = 18, matLayer = matLeather, cr = 0.36f, cg = 0.24f, cb = 0.16f) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            val cantleRise = if (t < 0.24f) ((0.24f - t) / 0.24f).pow(1.4f) * 0.24f else 0f
            val pommelRise = if (t > 0.78f) ((t - 0.78f) / 0.22f).pow(1.3f) * 0.22f else 0f
            val seatWidth = 0.285f * bulk * (1f + (if (t < 0.25f) 0.12f else 0f))
            out.x = -0.36f + t * 0.72f
            out.y = 1.32f + cantleRise + pommelRise + sa * 0.088f
            out.z = ca * seatWidth
            out.nx = (t - 0.5f) * 0.5f; out.ny = sa; out.nz = ca
            out.ao = 0.78f + 0.22f * ((sa + 1f) * 0.5f)
            out.j0 = jSpine; out.w0 = 1f
        }
        // Brass pommel & high cantle trim arcs
        mb.addSculptedDome(0.35f, 1.54f, 0f, 0.044f, 0.068f, 0.20f, -0.5f, 1.3f, 0f, PI.toFloat() * 2f, 3, 10, jSpine, matGold, 0.88f, 0.72f, 0.34f)
        mb.addSculptedDome(-0.35f, 1.56f, 0f, 0.046f, 0.074f, 0.23f, -0.5f, 1.3f, 0f, PI.toFloat() * 2f, 3, 10, jSpine, matGold, 0.88f, 0.72f, 0.34f)
        // Side leather saddle fenders/flaps & cinch girth belt
        for (side in intArrayOf(-1, 1)) {
            mb.addLoft(rings = 4, segs = 10, matLayer = matLeather, cr = 0.30f, cg = 0.20f, cb = 0.13f, capBottom = true, capTop = true) { t, a, out ->
                val ca = cos(a); val sa = sin(a)
                out.x = 0.02f + ca * (0.16f - t * 0.025f)
                out.y = 1.24f - t * 0.34f
                out.z = side * (0.312f * bulk + sa * 0.016f)
                out.nx = 0f; out.ny = -0.15f; out.nz = side.toFloat()
                out.ao = 0.86f - t * 0.16f; out.j0 = jSpine; out.w0 = 1f
            }
        }
        mb.addLoft(rings = 3, segs = 20, matLayer = matLeather, cr = 0.28f, cg = 0.19f, cb = 0.13f, capBottom = false, capTop = false) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            out.x = 0.06f + t * 0.08f
            out.y = 1.03f + sa * 0.345f * bulk
            out.z = ca * 0.322f * bulk
            out.nx = 0f; out.ny = sa; out.nz = ca; out.ao = 0.72f; out.j0 = jSpine; out.w0 = 1f
        }
        // Gilded saddle-blanket gold trim border, brass girth buckles & rolled canvas bedroll behind cantle
        for (side in intArrayOf(-1, 1)) {
            mb.addBoneTube(
                Vec3(-0.42f, 0.89f, side * (0.318f * bulk)),
                Vec3(0.38f, 0.89f, side * (0.318f * bulk)),
                0.011f, 0.011f, 0.011f, 0.011f,
                jSpine, jSpine, matGold, 0.90f, 0.74f, 0.34f, rings = 4, segs = 6
            )
            mb.addSculptedDome(0.10f, 0.96f, side * (0.332f * bulk), 0.022f, 0.026f, 0.012f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f, 2, 6, jSpine, matGold, 0.92f, 0.76f, 0.36f)
        }
        mb.addBoneTube(
            Vec3(-0.46f, 1.44f, -0.22f * bulk),
            Vec3(-0.46f, 1.44f, 0.22f * bulk),
            0.056f, 0.056f, 0.056f, 0.056f,
            jSpine, jPelvis, matCloth, 0.56f, 0.48f, 0.38f, rings = 4, segs = 8
        )
        for (side in intArrayOf(-1, 1)) {
            mb.addBoneTube(
                Vec3(-0.46f, 1.44f, side * 0.13f * bulk),
                Vec3(-0.46f, 1.44f, side * 0.16f * bulk),
                0.062f, 0.062f, 0.062f, 0.062f,
                jSpine, jPelvis, matLeather, 0.28f, 0.19f, 0.12f, rings = 2, segs = 8
            )
        }

        UnitSculptorDetails.addHorseBardingAndTack(mb, spec, headBaseX, headBaseY, pWithers, jPelvis, jSpine, jWithers, jNeck, jHead)

        val outVerts = mb.verts.toFloatArray()
        if (abs(spec.heightScale - 1f) > 0.002f) {
            var i = 0
            while (i < outVerts.size) {
                outVerts[i + 1] *= spec.heightScale
                i += GlbAssetLoader.SKINNED_STRIDE_FLOATS
            }
        }
        return outVerts to mb.indices.toIntArray()
    }

    private fun addHoof(
        mb: MeshBuilder,
        coronet: Vec3,
        joint: Int,
        matHoof: Float,
        matShoe: Float
    ) {
        // Coronet hair tuft rim + sloped dark keratin hoof wall grounded flush on y = 0 + forged steel horseshoe rim
        mb.addBoneTube(
            Vec3(coronet.x, coronet.y + 0.014f, coronet.z), Vec3(coronet.x + 0.005f, coronet.y - 0.004f, coronet.z),
            0.046f, 0.044f, 0.044f, 0.042f,
            joint, joint, matHoof, 0.22f, 0.19f, 0.17f, rings = 2, segs = 10
        )
        mb.addBoneTube(
            coronet, Vec3(coronet.x + 0.026f, 0.012f, coronet.z),
            0.042f, 0.040f, 0.060f, 0.056f,
            joint, joint, matHoof, 0.12f, 0.11f, 0.10f, rings = 3, segs = 12
        )
        mb.addBoneTube(
            Vec3(coronet.x + 0.026f, 0.013f, coronet.z), Vec3(coronet.x + 0.026f, 0.0f, coronet.z),
            0.062f, 0.058f, 0.062f, 0.058f,
            joint, joint, matShoe, 0.36f, 0.38f, 0.42f, rings = 2, segs = 10
        )
    }

    private fun smoothstepSimple(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
