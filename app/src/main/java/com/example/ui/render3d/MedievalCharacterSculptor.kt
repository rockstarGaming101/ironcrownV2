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

    internal class MeshBuilder(val jCount: Int) {
        val verts = ArrayList<Float>(6144 * GlbAssetLoader.SKINNED_STRIDE_FLOATS)
        val indices = ArrayList<Int>(12288 * 3)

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
                val rz = (rEndZ + (rEndZ - rStartZ) * t) * (1f + bell * 1.15f)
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

        val steelR = spec.metalR * 0.88f; val steelG = spec.metalG * 0.89f; val steelB = spec.metalB * 0.92f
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
        mb.addLoft(rings = 14, segs = 22, matLayer = spec.torsoMat, cr = spec.torsoR, cg = spec.torsoG, cb = spec.torsoB, uScale = 2.2f, vScale = 2.4f) { t, a, out ->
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
            mb.addTrimBand(neckP.y - 0.025f, 0.014f, 0.125f * shScale, 0.095f * bScale, jChest, jNeck, 0.35f, trimMat, trR, trG, trB, segs = 18)
            mb.addRivetRing(0f, neckP.y - 0.055f, 0.010f, 0.155f * shScale, 0.118f * bScale, count = 10, rivetRadius = 0.0085f, j0 = jChest, matLayer = matGold, cr = spec.accentR, cg = spec.accentG, cb = spec.accentB, startAngle = 0.25f, endAngle = PI.toFloat() - 0.25f)
            // Medial sternum ridge rib for plate breastplate
            if (isPlateLike) {
                mb.addBoneTube(
                    Vec3(0f, waistY + 0.11f, 0.172f * bScale),
                    Vec3(0f, neckP.y - 0.06f, 0.132f * bScale),
                    0.013f, 0.011f, 0.015f, 0.012f,
                    jSpine, jChest, trimMat, trR, trG, trB, rings = 4, segs = 6
                )
            }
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
                if (lame == 2 && isHeavyArm) {
                    mb.addRivetRing(0f, ly - 0.048f, 0f, 0.208f * flare, 0.148f * flare, count = 12, rivetRadius = 0.008f, j0 = jPelvis, matLayer = matGold, cr = spec.accentR, cg = spec.accentG, cb = spec.accentB)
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
        mb.addSculptedDome(0f, waistY + 0.038f, 0.144f * bScale, 0.042f, 0.034f, 0.020f, -1.2f, 1.2f, -1.3f, 1.3f, 4, 8, jPelvis, matGold, spec.accentR, spec.accentG, spec.accentB, ridgeZ = 0.14f)
        mb.addRivetRing(0f, waistY + 0.038f, 0f, 0.193f * bScale, 0.141f * bScale, count = 10, rivetRadius = 0.0068f, j0 = jPelvis, matLayer = matGold, cr = spec.accentR, cg = spec.accentG, cb = spec.accentB)

        // Draped Surcoat / Tunic Skirt (clears pelvis with deep vertical pleat folds & bottom hem AO)
        val skirtTop = pelvisP.y + 0.02f
        val skirtBot = pelvisP.y - spec.skirtLength
        mb.addLoft(rings = 7, segs = 22, matLayer = matCloth, cr = clothR, cg = clothG, cb = clothB, uScale = 2.6f, vScale = 1.8f, capBottom = false, capTop = false) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            val pleats = 1f + sin(a * 7f) * 0.052f * t + cos(a * 3f) * 0.022f * t
            val flare = (1f + t * 0.26f) * bScale
            out.x = ca * 0.204f * flare * pleats
            out.y = skirtTop + (skirtBot - skirtTop) * t
            out.z = sa * 0.148f * flare * pleats
            out.nx = ca + cos(a * 7f) * 0.22f * t; out.ny = 0.08f; out.nz = sa
            out.ao = (0.90f - t * 0.22f + sin(a * 7f) * 0.09f).coerceIn(0.55f, 1.04f)
            out.j0 = jPelvis; out.w0 = 1f - t * 0.42f
            out.j1 = if (ca < 0f) jUpLegL else jUpLegR; out.w1 = t * 0.42f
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
        }

        val hx = headP.x; val hy = headP.y + 0.02f; val hz = headP.z
        mb.addLoft(rings = 12, segs = 20, matLayer = matSkin, cr = spec.skinR, cg = spec.skinG, cb = spec.skinB, uScale = 1.6f, vScale = 1.6f) { t, a, out ->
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
                mb.addSculptedDome(
                    hx + side * 0.034f, hy + 0.020f, hz + 0.098f,
                    0.012f, 0.009f, 0.009f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                    3, 8, jHead, matIron, 0.09f, 0.08f, 0.07f
                )
                mb.addBoneTube(
                    Vec3(hx + side * 0.016f, hy + 0.036f, hz + 0.106f),
                    Vec3(hx + side * 0.056f, hy + 0.032f, hz + 0.094f),
                    0.006f, 0.005f, 0.0045f, 0.004f,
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

            mb.addBoneTube(pClav, pUp, 0.095f * shScale, 0.095f, 0.072f, 0.072f, jChest, jUp, armMat, armR, armG, armB, rings = 4, segs = 12, capStart = false, capEnd = false)
            UnitSculptorDetails.addPauldron(mb, spec, pUp, sSign, jUp)
            mb.addBoneTube(pUp, pLo, 0.068f * bScale, 0.066f * bScale, 0.054f, 0.054f, jUp, jLo, armMat, armR, armG, armB, rings = 5, segs = 12, bulgeAtMid = 0.16f)
            if (isHeavyArm || isMidArm) {
                mb.addSculptedDome(pLo.x, pLo.y, pLo.z, 0.066f, 0.062f, 0.068f, -1.1f, 1.1f, 0f, PI.toFloat() * 2f, 5, 10, jLo, matSteel, steelR, steelG, steelB, ridgeZ = 0.14f)
                // Side wing fin on couter elbow guard
                mb.addSculptedDome(pLo.x + sSign * 0.058f, pLo.y, pLo.z - 0.01f, 0.016f, 0.044f, 0.048f, -1.0f, 1.0f, 0f, PI.toFloat() * 2f, 3, 6, jLo, matGold, spec.accentR, spec.accentG, spec.accentB)
            }
            val vamMat = if (isHeavyArm || isMidArm) matSteel else matLeather
            val vamR = if (vamMat == matSteel) steelR else leatherR
            val vamG = if (vamMat == matSteel) steelG else leatherG
            val vamB = if (vamMat == matSteel) steelB else leatherB
            mb.addBoneTube(pLo, pHand, 0.056f, 0.054f, 0.040f, 0.038f, jLo, jHand, vamMat, vamR, vamG, vamB, rings = 5, segs = 12, bulgeAtMid = 0.12f)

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
            // Knuckle plate ridge
            if (isHeavyArm) {
                mb.addSculptedDome(pHand.x, pHand.y - 0.050f, pHand.z + 0.018f, 0.038f, 0.014f, 0.016f, -1.0f, 1.0f, 0f, PI.toFloat() * 2f, 2, 6, jHand, matGold, spec.accentR, spec.accentG, spec.accentB)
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
            mb.addBoneTube(pUp, pLo, 0.096f * bScale, 0.098f * bScale, 0.068f, 0.070f, jUp, jLo, thighMat, thighR, thighG, thighB, rings = 6, segs = 14, bulgeAtMid = 0.16f)

            if (spec.hasLegGreaves || isHeavyArm) {
                mb.addSculptedDome(pLo.x, pLo.y + 0.012f, pLo.z + 0.026f, 0.078f, 0.084f, 0.080f, -1.1f, 1.1f, -1.5f, 1.5f, 5, 12, jLo, matSteel, steelR, steelG, steelB, ridgeZ = 0.22f)
                mb.addSculptedDome(pLo.x + sSign * 0.068f, pLo.y + 0.01f, pLo.z + 0.01f, 0.018f, 0.056f, 0.052f, -1.0f, 1.0f, 0f, PI.toFloat() * 2f, 3, 6, jLo, matSteel, steelR * 0.95f, steelG * 0.95f, steelB * 0.98f)
            }

            val shinMat = if (spec.hasLegGreaves) matSteel else matLeather
            val shR = if (shinMat == matSteel) steelR else leatherR
            val shG = if (shinMat == matSteel) steelG else leatherG
            val shB = if (shinMat == matSteel) steelB else leatherB
            mb.addBoneTube(pLo, Vec3(pFt.x, pFt.y + 0.09f, pFt.z - 0.06f), 0.070f, 0.074f, 0.048f, 0.052f, jLo, jFt, shinMat, shR, shG, shB, rings = 6, segs = 12, bulgeAtMid = 0.20f, bulgeCenter = 0.34f)
            if (spec.hasLegGreaves) {
                // Raised anterior shin keel + ankle rim collar
                mb.addBoneTube(Vec3(pLo.x, pLo.y - 0.06f, pLo.z + 0.072f), Vec3(pFt.x, pFt.y + 0.11f, pFt.z - 0.008f), 0.012f, 0.012f, 0.010f, 0.010f, jLo, jFt, matGold, spec.accentR, spec.accentG, spec.accentB, rings = 3, segs = 6)
            }

            val footMat = if (isPlateLike && spec.hasLegGreaves) matSteel else matLeather
            val ftR = if (footMat == matSteel) steelR * 0.9f else leatherR * 0.80f
            val ftG = if (footMat == matSteel) steelG * 0.9f else leatherG * 0.80f
            val ftB = if (footMat == matSteel) steelB * 0.9f else leatherB * 0.80f
            mb.addLoft(rings = 7, segs = 12, matLayer = footMat, cr = ftR, cg = ftG, cb = ftB) { t, a, out ->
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
            // Forged brass rowel spur on knights & lords
            if (isHeavyArm || isNobleOrLord) {
                mb.addBoneTube(
                    Vec3(pFt.x, 0.042f, pFt.z - 0.105f),
                    Vec3(pFt.x, 0.042f, pFt.z - 0.165f),
                    0.009f, 0.008f, 0.012f, 0.005f,
                    jFt, jFt, matGold, spec.accentR, spec.accentG, spec.accentB, rings = 2, segs = 6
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
        val bulk = spec.bulkScale

        // 1) MUSCULAR EQUINE BARREL (pectorals, ribcage barrel, lumbar arch, croup/haunches, darkened belly AO)
        mb.addLoft(rings = 14, segs = 22, matLayer = coatMat, cr = coatR, cg = coatG, cb = coatB, uScale = 2.2f, vScale = 2.4f) { t, a, out ->
            val x = -0.96f + t * 1.78f
            val yCenter = when {
                t < 0.22f -> 0.96f + t * 0.28f
                t < 0.62f -> 1.02f - sin((t - 0.22f) * 3.1f) * 0.065f
                else -> 1.04f + (t - 0.62f) * 0.17f
            }
            val profile = when {
                t < 0.12f -> 0.56f + t * 3.8f
                t < 0.35f -> 1.02f + sin((t - 0.12f) * 6f) * 0.085f
                t < 0.65f -> 0.94f + sin((t - 0.35f) * 3.8f) * 0.105f
                t < 0.88f -> 1.08f - (t - 0.65f) * 0.54f
                else -> 0.95f * (1f - ((t - 0.88f) / 0.12f).pow(1.35f))
            }.coerceAtLeast(0.18f) * bulk
            val ca = cos(a); val sa = sin(a)
            val spineCrease = if (sa > 0.72f && t in 0.20f..0.72f) -0.015f * ((sa - 0.72f) / 0.28f) else 0f
            val pectoral = if (t > 0.76f && sa in -0.55f..0.35f) 0.025f * sin((t - 0.76f) / 0.24f * PI.toFloat()) * (1f - exp(-ca * ca * 14f)) else 0f
            val shoulderMuscle = if (t in 0.62f..0.82f && abs(ca) > 0.65f) 0.020f * sin((t - 0.62f) / 0.20f * PI.toFloat()) else 0f
            out.x = x; out.y = yCenter + sa * (0.318f * profile) + spineCrease
            out.z = ca * (0.298f * profile + pectoral + shoulderMuscle)
            out.nx = if (t < 0.12f) -0.65f else if (t > 0.88f) 0.72f else 0f
            out.ny = sa; out.nz = ca
            out.ao = (0.64f + 0.36f * ((sa + 1f) * 0.5f)).coerceIn(0.56f, 1.04f)
            if (t < 0.45f) {
                out.j0 = jPelvis; out.j1 = jSpine; out.w1 = (t / 0.45f).coerceIn(0f, 1f); out.w0 = 1f - out.w1
            } else {
                out.j0 = jSpine; out.j1 = jWithers; out.w1 = ((t - 0.45f) / 0.45f).coerceIn(0f, 1f); out.w0 = 1f - out.w1
            }
        }

        // 2) ARCHED CRESTED NECK (jugular groove, windpipe ridge & nuchal crest)
        val pWithers = wp[jWithers]
        mb.addLoft(rings = 10, segs = 18, matLayer = coatMat, cr = coatR, cg = coatG, cb = coatB, uScale = 1.8f, vScale = 2.0f) { t, a, out ->
            val x = pWithers.x + 0.20f + t * 0.46f
            val y = pWithers.y - 0.02f + t * 0.52f + sin(t * PI.toFloat()) * 0.085f
            val ca = cos(a); val sa = sin(a)
            val jugularGroove = if (abs(ca) > 0.55f && sa in -0.65f..0.15f) -0.016f * sin(t * PI.toFloat()) else 0f
            val nuchalCrest = if (sa > 0.65f) 0.020f * ((sa - 0.65f) / 0.35f) else 0f
            out.x = x - sa * 0.09f
            out.y = y + sa * (0.285f * (1f - t * 0.42f) * bulk + nuchalCrest)
            out.z = ca * (0.214f * (1f - t * 0.44f) * bulk + jugularGroove)
            out.nx = 0.42f; out.ny = sa; out.nz = ca
            out.ao = (0.72f + 0.28f * ((sa + 1f) * 0.5f) - (if (jugularGroove < -0.004f) 0.10f else 0f)).coerceIn(0.60f, 1.04f)
            out.j0 = jNeck; out.w0 = 1f - t * 0.65f; out.j1 = jHead; out.w1 = t * 0.65f
        }

        // 3) CHISELED EQUINE SKULL (jowl, dished nasal bridge, brow, eye sockets, glossy eyes, winged nostrils, hollowed ears)
        val headBaseX = pWithers.x + 0.64f
        val headBaseY = pWithers.y + 0.50f
        mb.addLoft(rings = 10, segs = 20, matLayer = coatMat, cr = coatR, cg = coatG, cb = coatB) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            val absZ = abs(ca)
            val jowl = if (t in 0.08f..0.34f && sa < -0.15f) 0.036f * sin(((t - 0.08f) / 0.26f) * PI.toFloat()) else 0f
            val nasalDish = if (t in 0.35f..0.78f && sa > 0.62f) -0.015f * sin(((t - 0.35f) / 0.43f) * PI.toFloat()) else 0f
            val eyeSocket = if (t in 0.24f..0.44f && absZ > 0.72f && sa in 0.05f..0.55f) -0.022f else 0f
            val browArch = if (t in 0.22f..0.42f && absZ in 0.35f..0.78f && sa > 0.48f) 0.014f else 0f
            val nostrilFlare = if (t in 0.72f..0.90f && absZ > 0.45f && sa in -0.25f..0.45f) 0.020f else 0f
            val rz = 0.148f * (1f - t * 0.52f) + nostrilFlare + eyeSocket * 0.6f
            val ry = (0.168f * (1f - t * 0.45f)) * (if (sa < 0f && t < 0.38f) 1.24f else 1f) + jowl + nasalDish + browArch
            out.x = headBaseX + t * 0.48f
            out.y = headBaseY - t * 0.27f + sa * ry
            out.z = ca * rz
            out.nx = if (t > 0.8f) 0.72f else 0.15f; out.ny = sa; out.nz = ca
            out.ao = (0.78f + 0.22f * ((sa + 1f) * 0.5f) + (if (eyeSocket < -0.005f) -0.24f else 0f)).coerceIn(0.46f, 1.04f)
            out.j0 = jHead; out.w0 = 1f - t * 0.6f; out.j1 = jMuzzle; out.w1 = t * 0.6f
        }
        // Dark glossy lateral eyeballs seated cleanly in sockets + nostril dark recesses + alert ears
        for (side in intArrayOf(-1, 1)) {
            mb.addSculptedDome(
                headBaseX + 0.175f, headBaseY - 0.045f, side * 0.095f,
                0.016f, 0.014f, 0.012f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                3, 8, jHead, matIron, 0.06f, 0.05f, 0.05f
            )
            mb.addSculptedDome(
                headBaseX + 0.415f, headBaseY - 0.220f, side * 0.062f,
                0.014f, 0.018f, 0.010f, -1.2f, 1.2f, 0f, PI.toFloat() * 2f,
                2, 6, jMuzzle, matIron, 0.07f, 0.05f, 0.05f
            )
            mb.addBoneTube(
                Vec3(headBaseX + 0.02f, headBaseY + 0.135f, side * 0.082f),
                Vec3(headBaseX + 0.065f, headBaseY + 0.280f, side * 0.112f),
                0.038f, 0.028f, 0.008f, 0.008f,
                jHead, jHead, coatMat, coatR * 0.9f, coatG * 0.9f, coatB * 0.9f, rings = 4, segs = 8
            )
        }
        // Dorsal crest mane + draping side locks + forehead forelock
        mb.addLoft(rings = 8, segs = 8, matLayer = coatMat, cr = maneR, cg = maneG, cb = maneB) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            out.x = pWithers.x + 0.12f + t * 0.48f
            out.y = pWithers.y + 0.18f + t * 0.47f + sin(t * PI.toFloat()) * 0.095f + sa * 0.064f
            out.z = ca * (0.044f + (1f - abs(t - 0.5f) * 2f) * 0.030f)
            out.nx = -0.35f; out.ny = 0.7f; out.nz = ca; out.ao = 0.80f + 0.14f * ((sa + 1f) * 0.5f)
            out.j0 = jNeck; out.w0 = 1f - t * 0.5f; out.j1 = jHead; out.w1 = t * 0.5f
        }
        for (li in 0..4) {
            val lt = 0.16f + li * 0.16f
            val mx = pWithers.x + 0.16f + lt * 0.44f
            val my = pWithers.y + 0.22f + lt * 0.44f + sin(lt * PI.toFloat()) * 0.09f
            mb.addBoneTube(
                Vec3(mx, my + 0.03f, 0.02f),
                Vec3(mx + 0.02f, my - 0.11f, 0.12f + (li % 2) * 0.02f),
                0.028f, 0.016f, 0.008f, 0.006f,
                jNeck, jNeck, coatMat, maneR * 0.92f, maneG * 0.92f, maneB * 0.92f, rings = 3, segs = 6
            )
        }
        // Forelock sweeping between ears
        mb.addBoneTube(
            Vec3(headBaseX + 0.05f, headBaseY + 0.16f, 0f),
            Vec3(headBaseX + 0.20f, headBaseY + 0.07f, 0.015f),
            0.028f, 0.016f, 0.007f, 0.006f,
            jHead, jHead, coatMat, maneR, maneG, maneB, rings = 3, segs = 6
        )
        // Fuller multi-strand flowing horse tail
        val pTail = wp[jTail]
        mb.addLoft(rings = 8, segs = 10, matLayer = coatMat, cr = maneR, cg = maneG, cb = maneB) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            val rad = (0.060f + sin(t * PI.toFloat() * 0.72f) * 0.056f) * (1f - t * 0.35f)
            out.x = pTail.x + 0.08f - t * 0.25f + ca * rad
            out.y = pTail.y + 0.08f - t * 0.72f
            out.z = sa * rad * (1f + sin(a * 3f) * 0.14f * t)
            out.nx = -0.45f; out.ny = -0.2f; out.nz = sa; out.ao = 0.78f - t * 0.18f
            out.j0 = jTail; out.w0 = 1f
        }

        // 4) FOUR PAIRED MUSCULAR EQUINE LEGS, FEATHERED FETLOCKS, KERATIN HOOVES & HORSESHOES
        val legDefs = arrayOf(
            Triple(jFLUp, jFLLo, true), Triple(jFRUp, jFRLo, true),
            Triple(jBLUp, jBLLo, false), Triple(jBRUp, jBRLo, false)
        )
        for ((jUp, jLo, isFront) in legDefs) {
            val pUp = wp[jUp]; val pLo = wp[jLo]
            val footP = Vec3(pLo.x + (if (isFront) 0.02f else -0.02f), 0.08f, pLo.z)
            mb.addBoneTube(
                Vec3(pUp.x, pUp.y + 0.04f, pUp.z), pLo,
                (if (isFront) 0.092f else 0.124f) * bulk, (if (isFront) 0.078f else 0.094f) * bulk,
                0.046f, 0.046f, jUp, jLo, coatMat, coatR, coatG, coatB,
                rings = 6, segs = 12, bulgeAtMid = 0.18f, bulgeCenter = 0.30f
            )
            mb.addBoneTube(pLo, footP, 0.045f, 0.044f, 0.036f, 0.036f, jLo, jLo, coatMat, coatR * 0.84f, coatG * 0.84f, coatB * 0.84f, rings = 5, segs = 10)
            // Feathered fetlock hair tuft above hoof
            mb.addBoneTube(
                Vec3(footP.x - 0.02f, footP.y + 0.11f, footP.z),
                Vec3(footP.x - 0.04f, footP.y + 0.02f, footP.z),
                0.042f, 0.040f, 0.056f, 0.048f, jLo, jLo, coatMat, maneR, maneG, maneB, rings = 3, segs = 8
            )
            // Dark keratin hoof + forged steel horseshoe rim
            mb.addBoneTube(footP, Vec3(footP.x + 0.03f, 0.012f, footP.z), 0.043f, 0.043f, 0.058f, 0.056f, jLo, jLo, matLeather, 0.16f, 0.14f, 0.12f, rings = 3, segs = 10)
            mb.addBoneTube(Vec3(footP.x + 0.03f, 0.014f, footP.z), Vec3(footP.x + 0.03f, 0f, footP.z), 0.060f, 0.058f, 0.060f, 0.058f, jLo, jLo, matIron, 0.36f, 0.38f, 0.42f, rings = 2, segs = 10)
        }

        // 5) HIGH-CANTLE WAR SADDLE, BRASS TRIM, GIRTH & DEDICATED FACTION BARDING / TACK
        mb.addLoft(rings = 7, segs = 16, matLayer = matLeather, cr = 0.44f, cg = 0.30f, cb = 0.20f) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            val archRise = if (t < 0.18f || t > 0.82f) 0.15f else 0.0f
            out.x = -0.34f + t * 0.66f; out.y = 1.24f + archRise + sa * 0.095f; out.z = ca * 0.285f
            out.nx = (t - 0.5f) * 0.4f; out.ny = sa; out.nz = ca; out.ao = 0.78f + 0.20f * ((sa + 1f) * 0.5f)
            out.j0 = jSpine; out.w0 = 1f
        }
        // Brass pommel & cantle accent caps
        mb.addSculptedDome(0.30f, 1.40f, 0f, 0.038f, 0.055f, 0.18f, -0.5f, 1.3f, 0f, PI.toFloat() * 2f, 3, 10, jSpine, matGold, 0.86f, 0.70f, 0.32f)
        mb.addSculptedDome(-0.32f, 1.41f, 0f, 0.042f, 0.062f, 0.21f, -0.5f, 1.3f, 0f, PI.toFloat() * 2f, 3, 10, jSpine, matGold, 0.86f, 0.70f, 0.32f)
        mb.addLoft(rings = 3, segs = 18, matLayer = matLeather, cr = 0.36f, cg = 0.24f, cb = 0.16f, capBottom = false, capTop = false) { t, a, out ->
            val ca = cos(a); val sa = sin(a)
            out.x = 0.06f + t * 0.08f; out.y = 1.02f + sa * 0.328f * bulk; out.z = ca * 0.312f * bulk
            out.nx = 0f; out.ny = sa; out.nz = ca; out.ao = 0.76f; out.j0 = jSpine; out.w0 = 1f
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
}
