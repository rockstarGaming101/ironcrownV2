package com.example.ui.render3d

import kotlin.math.*

/**
 * Pure-Kotlin skeletal rig & procedural animation clip library replacing all external .glb files.
 * Provides the exact 20-bone humanoid hierarchy (+Z forward, +Y up) and 16-bone equine hierarchy
 * (+X forward, +Y up) expected by MedievalCharacterSculptor and GlbAssetLoader.evaluateJointMatrices.
 */
object ProceduralRigBank {

    val humanoidJointNames = arrayOf(
        "root", "pelvis", "spine", "chest", "neck", "head",
        "clavicle_l", "upper_arm_l", "lower_arm_l", "hand_l",
        "clavicle_r", "upper_arm_r", "lower_arm_r", "hand_r",
        "upper_leg_l", "lower_leg_l", "foot_l",
        "upper_leg_r", "lower_leg_r", "foot_r"
    )

    val humanoidParents = intArrayOf(
        -1, 0, 1, 2, 3, 4,
        3, 6, 7, 8,
        3, 10, 11, 12,
        1, 14, 15,
        1, 17, 18
    )

    val humanoidBindTranslations = floatArrayOf(
        0f, 0f, 0f,          // 0 root
        0f, 0.90f, 0f,       // 1 pelvis
        0f, 0.20f, 0f,       // 2 spine
        0f, 0.23f, 0f,       // 3 chest
        0f, 0.18f, 0f,       // 4 neck
        0f, 0.16f, 0f,       // 5 head
        -0.18f, 0.12f, 0f,   // 6 clavicle_l
        -0.18f, -0.02f, 0f,  // 7 upper_arm_l
        -0.24f, -0.22f, 0f,  // 8 lower_arm_l
        -0.13f, -0.18f, 0f,  // 9 hand_l
        0.18f, 0.12f, 0f,    // 10 clavicle_r
        0.18f, -0.02f, 0f,   // 11 upper_arm_r
        0.24f, -0.22f, 0f,   // 12 lower_arm_r
        0.13f, -0.18f, 0f,   // 13 hand_r
        -0.12f, -0.10f, 0f,  // 14 upper_leg_l
        0f, -0.40f, 0f,      // 15 lower_leg_l
        0f, -0.40f, 0.08f,   // 16 foot_l
        0.12f, -0.10f, 0f,   // 17 upper_leg_r
        0f, -0.40f, 0f,      // 18 lower_leg_r
        0f, -0.40f, 0.08f    // 19 foot_r
    )

    val equineJointNames = arrayOf(
        "horse_root", "pelvis", "spine", "withers", "neck", "head", "muzzle", "tail",
        "front_l_upper", "front_l_lower", "front_r_upper", "front_r_lower",
        "rear_l_upper", "rear_l_lower", "rear_r_upper", "rear_r_lower"
    )

    val equineParents = intArrayOf(
        -1, 0, 1, 2, 3, 4, 5, 1,
        3, 8, 3, 10,
        1, 12, 1, 14
    )

    val equineBindTranslations = floatArrayOf(
        0f, 0f, 0f,            // 0 horse_root
        -0.48f, 0.95f, 0f,     // 1 pelvis
        0.48f, 0.05f, 0f,      // 2 spine
        0.38f, 0.10f, 0f,      // 3 withers
        0.38f, 0.10f, 0f,      // 4 neck
        0.35f, 0.02f, 0f,      // 5 head
        0.20f, -0.02f, 0f,     // 6 muzzle
        -0.55f, 0.02f, 0f,     // 7 tail
        0.18f, -0.12f, -0.16f, // 8 front_l_upper
        0.02f, -0.40f, 0f,     // 9 front_l_lower
        0.18f, -0.12f, 0.16f,  // 10 front_r_upper
        0.02f, -0.40f, 0f,     // 11 front_r_lower
        -0.10f, -0.12f, -0.16f,// 12 rear_l_upper
        -0.04f, -0.40f, 0f,    // 13 rear_l_lower
        -0.10f, -0.12f, 0.16f, // 14 rear_r_upper
        -0.04f, -0.40f, 0f     // 15 rear_r_lower
    )

    private fun identityQuats(jointCount: Int): FloatArray {
        val out = FloatArray(jointCount * 4)
        for (i in 0 until jointCount) out[i * 4 + 3] = 1f
        return out
    }

    private fun computeInverseBindMatrices(parents: IntArray, bindTrans: FloatArray): FloatArray {
        val jCount = parents.size
        val local = FloatArray(16)
        val worlds = FloatArray(jCount * 16)
        val inv = FloatArray(jCount * 16)
        for (ji in 0 until jCount) {
            val tx = bindTrans[ji * 3]
            val ty = bindTrans[ji * 3 + 1]
            val tz = bindTrans[ji * 3 + 2]
            local.fill(0f)
            local[0] = 1f; local[5] = 1f; local[10] = 1f; local[15] = 1f
            local[12] = tx; local[13] = ty; local[14] = tz
            val p = parents[ji]
            if (p < 0) {
                local.copyInto(worlds, ji * 16)
            } else {
                mulMat4(worlds, p * 16, local, 0, worlds, ji * 16)
            }
            // Bind rotations are identity, so inverse is simply negated world translation
            val dst = ji * 16
            inv[dst + 0] = 1f; inv[dst + 5] = 1f; inv[dst + 10] = 1f; inv[dst + 15] = 1f
            inv[dst + 12] = -worlds[dst + 12]
            inv[dst + 13] = -worlds[dst + 13]
            inv[dst + 14] = -worlds[dst + 14]
        }
        return inv
    }

    private fun mulMat4(a: FloatArray, ao: Int, b: FloatArray, bo: Int, out: FloatArray, oo: Int) {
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

    private fun eulerToQuat(rx: Float, ry: Float, rz: Float, out: FloatArray, off: Int) {
        val cx = cos(rx * 0.5f); val sx = sin(rx * 0.5f)
        val cy = cos(ry * 0.5f); val sy = sin(ry * 0.5f)
        val cz = cos(rz * 0.5f); val sz = sin(rz * 0.5f)
        out[off + 0] = sx * cy * cz - cx * sy * sz
        out[off + 1] = cx * sy * cz + sx * cy * sz
        out[off + 2] = cx * cy * sz - sx * sy * cz
        out[off + 3] = cx * cy * cz + sx * sy * sz
    }

    private fun sampleChannel(
        jointIdx: Int,
        duration: Float,
        steps: Int,
        angleFn: (tNorm: Float) -> Triple<Float, Float, Float>
    ): GlbAnimChannel {
        val times = FloatArray(steps + 1)
        val rots = FloatArray((steps + 1) * 4)
        for (i in 0..steps) {
            val u = i.toFloat() / steps
            times[i] = u * duration
            val (rx, ry, rz) = angleFn(u)
            eulerToQuat(rx, ry, rz, rots, i * 4)
        }
        return GlbAnimChannel(jointIdx, times, rots, duration)
    }

    private fun makeClip(
        name: String,
        jointCount: Int,
        duration: Float,
        channels: List<GlbAnimChannel>
    ): GlbAnimClip {
        val byJoint = arrayOfNulls<GlbAnimChannel>(jointCount)
        for (c in channels) {
            if (c.jointIdx in 0 until jointCount) byJoint[c.jointIdx] = c
        }
        return GlbAnimClip(name, duration, byJoint)
    }

    private val twoPi = (PI * 2.0).toFloat()

    val humanoidAnimations: Map<String, GlbAnimClip> by lazy {
        val jc = humanoidJointNames.size
        val piF = PI.toFloat()
        val slashClip = makeClip("sword_slash", jc, 0.48f, listOf(
            // Pelvis twists into strike; spine/chest whip explosively across the body
            sampleChannel(1, 0.48f, 8) { u ->
                val coil = if (u < 0.34f) u / 0.34f else 1f - ((u - 0.34f) / 0.66f) * 2.15f
                Triple(0.06f + sin(u * piF) * 0.08f, coil * 0.28f, -coil * 0.06f)
            },
            sampleChannel(2, 0.48f, 8) { u ->
                val twist = if (u < 0.34f) (u / 0.34f) * 0.46f else 0.46f - ((u - 0.34f) / 0.66f) * 1.12f
                Triple(0.10f + sin(u * piF) * 0.14f, twist, 0f)
            },
            sampleChannel(3, 0.48f, 8) { u ->
                val twist = if (u < 0.34f) (u / 0.34f) * 0.24f else 0.24f - ((u - 0.34f) / 0.66f) * 0.54f
                Triple(0.06f, twist, 0f)
            },
            sampleChannel(5, 0.48f, 8) { u ->
                val look = if (u < 0.34f) -(u / 0.34f) * 0.34f else -0.34f + ((u - 0.34f) / 0.66f) * 0.66f
                Triple(-0.08f, look, 0f)
            },
            // Right clavicle + arm + forearm + wrist: wide diagonal windup -> brutal cross-slash -> follow-through
            sampleChannel(10, 0.48f, 8) { u ->
                val y = if (u < 0.34f) (u / 0.34f) * 0.16f else 0.16f - ((u - 0.34f) / 0.66f) * 0.42f
                Triple(0f, y, 0f)
            },
            sampleChannel(11, 0.48f, 8) { u ->
                when {
                    u < 0.34f -> {
                        val w = u / 0.34f
                        Triple(-2.05f * w, 0.42f * w, 0.38f * w)
                    }
                    u < 0.62f -> {
                        val s = (u - 0.34f) / 0.28f
                        val e = s * s * (3f - 2f * s)
                        Triple(-2.05f + 2.55f * e, 0.42f - 1.28f * e, 0.38f - 0.88f * e)
                    }
                    else -> {
                        val r = (u - 0.62f) / 0.38f
                        Triple(0.50f * (1f - r) - 0.12f * r, -0.86f * (1f - r), -0.50f * (1f - r) - 0.28f * r)
                    }
                }
            },
            sampleChannel(12, 0.48f, 8) { u ->
                val bend = when {
                    u < 0.34f -> -0.92f * (u / 0.34f)
                    u < 0.62f -> -0.92f + ((u - 0.34f) / 0.28f) * 0.78f
                    else -> -0.14f - ((u - 0.62f) / 0.38f) * 0.28f
                }
                Triple(bend, 0f, 0f)
            },
            sampleChannel(13, 0.48f, 8) { u ->
                val snap = if (u < 0.34f) -0.35f * (u / 0.34f) else -0.35f + ((u - 0.34f) / 0.66f) * 0.90f
                Triple(snap, 0f, 0f)
            },
            // Left shield arm counter-balances and guards chest
            sampleChannel(7, 0.48f, 8) { u -> Triple(-0.78f + sin(u * piF) * 0.20f, 0.38f, 0.22f) },
            sampleChannel(8, 0.48f, 8) { _ -> Triple(-0.74f, 0.26f, 0f) },
            // Braced lunging stance
            sampleChannel(14, 0.48f, 8) { u -> Triple(-0.34f - sin(u * piF) * 0.18f, 0f, 0.06f) },
            sampleChannel(15, 0.48f, 8) { u -> Triple(0.32f + sin(u * piF) * 0.18f, 0f, 0f) },
            sampleChannel(17, 0.48f, 8) { u -> Triple(0.28f + sin(u * piF) * 0.16f, 0f, -0.06f) },
            sampleChannel(18, 0.48f, 8) { u -> Triple(0.22f, 0f, 0f) }
        ))

        linkedMapOf(
            "idle" to makeClip("idle", jc, 2.2f, listOf(
                // Subtle weight shift, breathing chest, relaxed arms (kept within bind tolerance at t=0!)
                sampleChannel(1, 2.2f, 8) { u -> Triple(0f, sin(u * twoPi) * 0.04f, sin(u * twoPi) * 0.025f) },
                sampleChannel(2, 2.2f, 8) { u -> Triple(sin(u * twoPi) * 0.035f, -sin(u * twoPi) * 0.03f, 0f) },
                sampleChannel(3, 2.2f, 8) { u -> Triple(sin(u * twoPi) * 0.045f, 0f, 0f) },
                sampleChannel(4, 2.2f, 8) { u -> Triple(-sin(u * twoPi) * 0.02f, 0f, 0f) },
                sampleChannel(5, 2.2f, 8) { u -> Triple(sin(u * twoPi) * 0.035f, sin(u * twoPi * 0.5f) * 0.08f, 0f) },
                sampleChannel(7, 2.2f, 8) { u ->
                    val env = (1f - cos(u * twoPi)) * 0.5f
                    Triple(-0.04f * env + sin(u * twoPi) * 0.04f, 0f, 0.14f * env + sin(u * twoPi) * 0.03f)
                },
                sampleChannel(8, 2.2f, 8) { u ->
                    val env = (1f - cos(u * twoPi)) * 0.5f
                    Triple(-0.18f * env - sin(u * twoPi) * 0.05f, 0f, 0f)
                },
                sampleChannel(11, 2.2f, 8) { u ->
                    val env = (1f - cos(u * twoPi)) * 0.5f
                    Triple(-0.06f * env - sin(u * twoPi) * 0.04f, 0f, -0.14f * env - sin(u * twoPi) * 0.03f)
                },
                sampleChannel(12, 2.2f, 8) { u ->
                    val env = (1f - cos(u * twoPi)) * 0.5f
                    Triple(-0.22f * env - sin(u * twoPi) * 0.05f, 0f, 0f)
                }
            )),
            "walk" to makeClip("walk", jc, 0.88f, listOf(
                // Full natural human gait: hip yaw/sway, counter-rotating chest, knee recovery, ankle push-off, dropped arms
                sampleChannel(1, 0.88f, 10) { u ->
                    val s = sin(u * twoPi)
                    Triple(0.03f, -s * 0.12f, s * 0.055f)
                },
                sampleChannel(2, 0.88f, 10) { u -> Triple(0.06f, sin(u * twoPi) * 0.14f, -sin(u * twoPi) * 0.04f) },
                sampleChannel(3, 0.88f, 10) { u -> Triple(0.03f, sin(u * twoPi) * 0.08f, 0f) },
                sampleChannel(5, 0.88f, 10) { u -> Triple(-0.05f, -sin(u * twoPi) * 0.12f, 0f) },
                sampleChannel(14, 0.88f, 10) { u -> Triple(sin(u * twoPi) * 0.48f - 0.06f, 0f, 0.02f) },
                sampleChannel(15, 0.88f, 10) { u ->
                    val bend = max(0f, -cos(u * twoPi - 0.45f)) * 0.72f + 0.05f
                    Triple(bend, 0f, 0f)
                },
                sampleChannel(16, 0.88f, 10) { u -> Triple(-sin(u * twoPi) * 0.28f + 0.08f, 0f, 0f) },
                sampleChannel(17, 0.88f, 10) { u -> Triple(-sin(u * twoPi) * 0.48f - 0.06f, 0f, -0.02f) },
                sampleChannel(18, 0.88f, 10) { u ->
                    val bend = max(0f, cos(u * twoPi - 0.45f)) * 0.72f + 0.05f
                    Triple(bend, 0f, 0f)
                },
                sampleChannel(19, 0.88f, 10) { u -> Triple(sin(u * twoPi) * 0.28f + 0.08f, 0f, 0f) },
                sampleChannel(7, 0.88f, 10) { u -> Triple(-sin(u * twoPi) * 0.42f, 0f, 0.34f) },
                sampleChannel(8, 0.88f, 10) { u -> Triple(-0.36f - max(0f, sin(u * twoPi)) * 0.26f, 0f, 0f) },
                sampleChannel(11, 0.88f, 10) { u -> Triple(sin(u * twoPi) * 0.42f, 0f, -0.34f) },
                sampleChannel(12, 0.88f, 10) { u -> Triple(-0.36f - max(0f, -sin(u * twoPi)) * 0.26f, 0f, 0f) }
            )),
            "run" to makeClip("run", jc, 0.56f, listOf(
                // Athletic sprint: deep forward lean, strong hip drive, high knee recovery, pumping elbows
                sampleChannel(1, 0.56f, 10) { u ->
                    val s = sin(u * twoPi)
                    Triple(0.10f, -s * 0.16f, s * 0.07f)
                },
                sampleChannel(2, 0.56f, 10) { u -> Triple(0.18f, sin(u * twoPi) * 0.20f, -sin(u * twoPi) * 0.05f) },
                sampleChannel(3, 0.56f, 10) { u -> Triple(0.08f, sin(u * twoPi) * 0.12f, 0f) },
                sampleChannel(5, 0.56f, 10) { u -> Triple(-0.18f, -sin(u * twoPi) * 0.18f, 0f) },
                sampleChannel(14, 0.56f, 10) { u -> Triple(sin(u * twoPi) * 0.82f - 0.12f, 0f, 0.03f) },
                sampleChannel(15, 0.56f, 10) { u ->
                    val bend = max(0f, -cos(u * twoPi - 0.55f)) * 1.12f + 0.14f
                    Triple(bend, 0f, 0f)
                },
                sampleChannel(16, 0.56f, 10) { u -> Triple(-sin(u * twoPi) * 0.38f + 0.12f, 0f, 0f) },
                sampleChannel(17, 0.56f, 10) { u -> Triple(-sin(u * twoPi) * 0.82f - 0.12f, 0f, -0.03f) },
                sampleChannel(18, 0.56f, 10) { u ->
                    val bend = max(0f, cos(u * twoPi - 0.55f)) * 1.12f + 0.14f
                    Triple(bend, 0f, 0f)
                },
                sampleChannel(19, 0.56f, 10) { u -> Triple(sin(u * twoPi) * 0.38f + 0.12f, 0f, 0f) },
                sampleChannel(7, 0.56f, 10) { u -> Triple(-sin(u * twoPi) * 0.78f - 0.12f, 0f, 0.36f) },
                sampleChannel(8, 0.56f, 10) { _ -> Triple(-0.98f, 0f, 0f) },
                sampleChannel(11, 0.56f, 10) { u -> Triple(sin(u * twoPi) * 0.78f - 0.12f, 0f, -0.36f) },
                sampleChannel(12, 0.56f, 10) { _ -> Triple(-0.98f, 0f, 0f) }
            )),
            "sword_slash" to slashClip,
            "attack" to slashClip,
            "overhead_strike" to makeClip("overhead_strike", jc, 0.56f, listOf(
                // Two-handed greatsword / heavy axe high windup -> devastating downward cleave
                sampleChannel(1, 0.56f, 8) { u ->
                    val lean = if (u < 0.42f) -0.14f * (u / 0.42f) else -0.14f + ((u - 0.42f) / 0.58f) * 0.34f
                    Triple(lean, sin(u * piF) * 0.12f, 0f)
                },
                sampleChannel(2, 0.56f, 8) { u ->
                    val arch = if (u < 0.42f) -0.30f * (u / 0.42f) else -0.30f + ((u - 0.42f) / 0.58f) * 0.78f
                    Triple(arch, 0.10f * (1f - u), 0f)
                },
                sampleChannel(5, 0.56f, 8) { u ->
                    val head = if (u < 0.42f) 0.24f * (u / 0.42f) else 0.24f - ((u - 0.42f) / 0.58f) * 0.46f
                    Triple(head, 0f, 0f)
                },
                sampleChannel(11, 0.56f, 8) { u ->
                    when {
                        u < 0.42f -> {
                            val w = u / 0.42f
                            Triple(-2.65f * w, 0.18f * w, -0.22f * w)
                        }
                        u < 0.68f -> {
                            val s = (u - 0.42f) / 0.26f
                            val e = s * s * (3f - 2f * s)
                            Triple(-2.65f + 3.05f * e, 0.18f - 0.55f * e, -0.22f - 0.18f * e)
                        }
                        else -> {
                            val r = (u - 0.68f) / 0.32f
                            Triple(0.40f * (1f - r), -0.37f * (1f - r), -0.40f * (1f - r) - 0.28f * r)
                        }
                    }
                },
                sampleChannel(12, 0.56f, 8) { u ->
                    val bend = if (u < 0.42f) -0.78f * (u / 0.42f) else -0.78f + ((u - 0.42f) / 0.58f) * 0.65f
                    Triple(bend, 0f, 0f)
                },
                sampleChannel(7, 0.56f, 8) { u ->
                    when {
                        u < 0.42f -> {
                            val w = u / 0.42f
                            Triple(-2.35f * w, -0.22f * w, 0.34f * w)
                        }
                        u < 0.68f -> {
                            val s = (u - 0.42f) / 0.26f
                            val e = s * s * (3f - 2f * s)
                            Triple(-2.35f + 2.75f * e, -0.22f + 0.58f * e, 0.34f)
                        }
                        else -> {
                            val r = (u - 0.68f) / 0.32f
                            Triple(0.40f * (1f - r), 0.36f * (1f - r), 0.34f)
                        }
                    }
                },
                sampleChannel(8, 0.56f, 8) { u ->
                    Triple(if (u < 0.42f) -0.82f * (u / 0.42f) else -0.82f + ((u - 0.42f) / 0.58f) * 0.56f, 0f, 0f)
                },
                sampleChannel(14, 0.56f, 8) { u -> Triple(-0.36f - sin(u * piF) * 0.20f, 0f, 0.05f) },
                sampleChannel(15, 0.56f, 8) { _ -> Triple(0.38f, 0f, 0f) },
                sampleChannel(17, 0.56f, 8) { _ -> Triple(0.32f, 0f, -0.05f) },
                sampleChannel(18, 0.56f, 8) { _ -> Triple(0.24f, 0f, 0f) }
            )),
            "spear_thrust" to makeClip("spear_thrust", jc, 0.44f, listOf(
                // Coil back shoulder then drive spear sharply forward with full hip lunge
                sampleChannel(2, 0.44f, 8) { u ->
                    val twist = if (u < 0.30f) (u / 0.30f) * 0.44f else 0.44f - sin(((u - 0.30f) / 0.70f) * piF) * 0.92f
                    Triple(0.14f + sin(u * piF) * 0.14f, twist, 0f)
                },
                sampleChannel(11, 0.44f, 8) { u ->
                    val p = if (u < 0.30f) 0.35f * (u / 0.30f) else 0.35f - sin(((u - 0.30f) / 0.70f) * piF) * 1.92f
                    Triple(p, 0.08f, -0.28f)
                },
                sampleChannel(12, 0.44f, 8) { u ->
                    val bend = if (u < 0.30f) -1.25f * (u / 0.30f) else -1.25f + sin(((u - 0.30f) / 0.70f) * piF) * 1.15f
                    Triple(bend, 0f, 0f)
                },
                sampleChannel(7, 0.44f, 8) { u -> Triple(-0.92f - sin(u * piF) * 0.18f, 0.42f, 0.24f) },
                sampleChannel(8, 0.44f, 8) { _ -> Triple(-0.62f, 0.24f, 0f) },
                sampleChannel(14, 0.44f, 8) { u -> Triple(-0.30f - sin(u * piF) * 0.32f, 0f, 0.04f) },
                sampleChannel(15, 0.44f, 8) { u -> Triple(0.32f + sin(u * piF) * 0.28f, 0f, 0f) },
                sampleChannel(17, 0.44f, 8) { u -> Triple(0.24f + sin(u * piF) * 0.28f, 0f, -0.04f) },
                sampleChannel(18, 0.44f, 8) { _ -> Triple(0.18f, 0f, 0f) }
            )),
            "block" to makeClip("block", jc, 0.42f, listOf(
                sampleChannel(2, 0.42f, 4) { _ -> Triple(0.14f, 0.34f, 0f) },
                sampleChannel(5, 0.42f, 4) { _ -> Triple(-0.10f, -0.28f, 0f) },
                sampleChannel(7, 0.42f, 4) { _ -> Triple(-1.05f, 0.62f, 0.20f) },
                sampleChannel(8, 0.42f, 4) { _ -> Triple(-0.78f, 0.45f, 0f) },
                sampleChannel(11, 0.42f, 4) { _ -> Triple(-0.62f, -0.28f, -0.26f) },
                sampleChannel(12, 0.42f, 4) { _ -> Triple(-0.74f, 0f, 0f) },
                sampleChannel(14, 0.42f, 4) { _ -> Triple(-0.28f, 0f, 0.06f) },
                sampleChannel(15, 0.42f, 4) { _ -> Triple(0.36f, 0f, 0f) },
                sampleChannel(17, 0.42f, 4) { _ -> Triple(0.26f, 0f, -0.06f) },
                sampleChannel(18, 0.42f, 4) { _ -> Triple(0.32f, 0f, 0f) }
            )),
            "bow" to makeClip("bow", jc, 0.56f, listOf(
                // Sideways archer stance: left arm locked straight out holding bow, right arm pulls string back to cheek & snaps loose!
                sampleChannel(2, 0.56f, 8) { _ -> Triple(0.04f, -0.78f, 0f) },
                sampleChannel(3, 0.56f, 8) { _ -> Triple(0.02f, -0.18f, 0f) },
                sampleChannel(5, 0.56f, 8) { _ -> Triple(-0.04f, 0.88f, 0f) },
                sampleChannel(7, 0.56f, 8) { u ->
                    val recoil = if (u > 0.72f) sin(((u - 0.72f) / 0.28f) * piF) * 0.14f else 0f
                    Triple(-1.52f + recoil, 0.78f, 0.16f)
                },
                sampleChannel(8, 0.56f, 8) { _ -> Triple(-0.12f, 0f, 0f) },
                sampleChannel(11, 0.56f, 8) { u ->
                    val draw = when {
                        u < 0.68f -> u / 0.68f
                        else -> 1f - ((u - 0.68f) / 0.32f) * 0.45f
                    }
                    Triple(-1.42f, -0.20f + draw * 0.92f, -0.24f)
                },
                sampleChannel(12, 0.56f, 8) { u ->
                    val pull = when {
                        u < 0.68f -> -0.65f - (u / 0.68f) * 1.15f
                        else -> -1.80f + ((u - 0.68f) / 0.32f) * 1.25f
                    }
                    Triple(pull, 0f, 0f)
                },
                sampleChannel(14, 0.56f, 8) { _ -> Triple(-0.18f, 0f, 0.08f) },
                sampleChannel(17, 0.56f, 8) { _ -> Triple(0.16f, 0f, -0.08f) }
            )),
            "crossbow" to makeClip("crossbow", jc, 0.52f, listOf(
                // Reload dip & draw (0..0.38) -> steady shoulder aim (0.38..0.72) -> crisp bolt kick recoil (0.72..1.0)
                sampleChannel(2, 0.52f, 10) { u ->
                    val lean = when {
                        u < 0.34f -> 0.22f * sin((u / 0.34f) * piF)
                        u < 0.72f -> 0.12f
                        else -> 0.12f - sin(((u - 0.72f) / 0.28f) * piF) * 0.20f
                    }
                    Triple(lean, -0.18f, 0f)
                },
                sampleChannel(5, 0.52f, 10) { u ->
                    val nod = if (u < 0.34f) 0.24f * sin((u / 0.34f) * piF) else 0.06f
                    Triple(nod, 0.18f, 0f)
                },
                sampleChannel(7, 0.52f, 10) { u ->
                    val pitch = when {
                        u < 0.34f -> -0.78f - 0.54f * (u / 0.34f)
                        u < 0.72f -> -1.32f
                        else -> -1.32f - sin(((u - 0.72f) / 0.28f) * piF) * 0.20f
                    }
                    Triple(pitch, 0.46f, 0.18f)
                },
                sampleChannel(8, 0.52f, 10) { u ->
                    Triple(if (u < 0.34f) -0.72f + 0.30f * (u / 0.34f) else -0.42f, 0f, 0f)
                },
                sampleChannel(11, 0.52f, 10) { u ->
                    val pitch = when {
                        u < 0.34f -> -0.68f - 0.50f * (u / 0.34f)
                        u < 0.72f -> -1.18f
                        else -> -1.18f - sin(((u - 0.72f) / 0.28f) * piF) * 0.26f
                    }
                    Triple(pitch, -0.28f, -0.18f)
                },
                sampleChannel(12, 0.52f, 10) { u ->
                    val pull = when {
                        u < 0.34f -> -1.25f + 0.37f * (u / 0.34f)
                        else -> -0.88f
                    }
                    Triple(pull, 0f, 0f)
                },
                sampleChannel(14, 0.52f, 10) { _ -> Triple(-0.22f, 0f, 0.06f) },
                sampleChannel(15, 0.52f, 10) { _ -> Triple(0.24f, 0f, 0f) },
                sampleChannel(17, 0.52f, 10) { _ -> Triple(0.20f, 0f, -0.06f) }
            )),
            "brace_spear" to makeClip("brace_spear", jc, 1.4f, listOf(
                // Low kneeling anti-cavalry spear/pike wall brace angled steeply forward-upward
                sampleChannel(1, 1.4f, 6) { u -> Triple(0.18f, -0.22f, sin(u * twoPi) * 0.015f) },
                sampleChannel(2, 1.4f, 6) { u -> Triple(0.22f + sin(u * twoPi) * 0.025f, 0.16f, 0f) },
                sampleChannel(5, 1.4f, 6) { _ -> Triple(-0.26f, 0.08f, 0f) },
                sampleChannel(11, 1.4f, 6) { u -> Triple(-0.76f + sin(u * twoPi) * 0.02f, -0.18f, -0.24f) },
                sampleChannel(12, 1.4f, 6) { _ -> Triple(-0.62f, 0f, 0f) },
                sampleChannel(7, 1.4f, 6) { _ -> Triple(-1.02f, 0.56f, 0.18f) },
                sampleChannel(8, 1.4f, 6) { _ -> Triple(-0.56f, 0.34f, 0f) },
                sampleChannel(14, 1.4f, 6) { _ -> Triple(-0.56f, 0f, 0.06f) },
                sampleChannel(15, 1.4f, 6) { _ -> Triple(0.68f, 0f, 0f) },
                sampleChannel(17, 1.4f, 6) { _ -> Triple(0.42f, 0f, -0.06f) },
                sampleChannel(18, 1.4f, 6) { _ -> Triple(0.48f, 0f, 0f) }
            )),
            "cavalry_couch" to makeClip("cavalry_couch", jc, 0.62f, listOf(
                // Forward tucked lancer charge posture with right arm locked horizontally couching lance straight ahead
                sampleChannel(2, 0.62f, 8) { u -> Triple(0.32f + sin(u * twoPi) * 0.05f, 0.24f, sin(u * twoPi) * 0.025f) },
                sampleChannel(3, 0.62f, 8) { u -> Triple(0.12f + sin(u * twoPi) * 0.03f, 0.10f, 0f) },
                sampleChannel(5, 0.62f, 8) { u -> Triple(-0.34f - sin(u * twoPi) * 0.04f, -0.28f, 0f) },
                sampleChannel(11, 0.62f, 8) { u -> Triple(-1.18f + sin(u * twoPi) * 0.04f, 0.04f, -0.14f) },
                sampleChannel(12, 0.62f, 8) { _ -> Triple(-0.36f, 0f, 0f) },
                sampleChannel(13, 0.62f, 8) { _ -> Triple(0.18f, 0f, 0f) },
                sampleChannel(7, 0.62f, 8) { u -> Triple(-0.92f + sin(u * twoPi) * 0.04f, 0.50f, 0.20f) },
                sampleChannel(8, 0.62f, 8) { _ -> Triple(-0.78f, 0.28f, 0f) }
            )),
            "cavalry_slash" to makeClip("cavalry_slash", jc, 0.50f, listOf(
                // Leaning out over saddle flank to sweep downward side-cut against infantry
                sampleChannel(2, 0.50f, 8) { u ->
                    val twist = if (u < 0.36f) (u / 0.36f) * 0.54f else 0.54f - ((u - 0.36f) / 0.64f) * 1.18f
                    Triple(0.24f + sin(u * piF) * 0.14f, twist, 0.16f * sin(u * piF))
                },
                sampleChannel(3, 0.50f, 8) { u ->
                    val twist = if (u < 0.36f) (u / 0.36f) * 0.28f else 0.28f - ((u - 0.36f) / 0.64f) * 0.60f
                    Triple(0.08f, twist, 0f)
                },
                sampleChannel(5, 0.50f, 8) { u ->
                    val look = if (u < 0.36f) -(u / 0.36f) * 0.36f else -0.36f + ((u - 0.36f) / 0.64f) * 0.64f
                    Triple(-0.18f, look, 0f)
                },
                sampleChannel(11, 0.50f, 8) { u ->
                    when {
                        u < 0.36f -> {
                            val w = u / 0.36f
                            Triple(-2.15f * w, 0.58f * w, 0.42f * w)
                        }
                        u < 0.64f -> {
                            val s = (u - 0.36f) / 0.28f
                            val e = s * s * (3f - 2f * s)
                            Triple(-2.15f + 2.88f * e, 0.58f - 1.38f * e, 0.42f - 0.94f * e)
                        }
                        else -> {
                            val r = (u - 0.64f) / 0.36f
                            Triple(0.73f * (1f - r) - 0.28f * r, -0.80f * (1f - r), -0.52f * (1f - r) - 0.26f * r)
                        }
                    }
                },
                sampleChannel(12, 0.50f, 8) { u ->
                    val bend = if (u < 0.36f) -0.88f * (u / 0.36f) else -0.88f + ((u - 0.36f) / 0.64f) * 0.68f
                    Triple(bend, 0f, 0f)
                },
                sampleChannel(7, 0.50f, 8) { _ -> Triple(-0.82f, 0.36f, 0.22f) },
                sampleChannel(8, 0.50f, 8) { _ -> Triple(-0.72f, 0.22f, 0f) }
            )),
            "javelin_throw" to makeClip("javelin_throw", jc, 0.48f, listOf(
                // Full overhand javelin hurl: coil back far behind shoulder -> explosive whip release -> follow-through
                sampleChannel(1, 0.48f, 8) { u ->
                    val twist = if (u < 0.42f) (u / 0.42f) * 0.36f else 0.36f - ((u - 0.42f) / 0.58f) * 0.72f
                    Triple(0.06f + sin(u * piF) * 0.08f, twist, 0f)
                },
                sampleChannel(2, 0.48f, 8) { u ->
                    val twist = if (u < 0.42f) (u / 0.42f) * 0.48f else 0.48f - ((u - 0.42f) / 0.58f) * 1.05f
                    Triple(if (u < 0.42f) -0.18f * (u / 0.42f) else -0.18f + ((u - 0.42f) / 0.58f) * 0.52f, twist, 0f)
                },
                sampleChannel(5, 0.48f, 8) { u ->
                    val look = if (u < 0.42f) -(u / 0.42f) * 0.40f else -0.40f + ((u - 0.42f) / 0.58f) * 0.62f
                    Triple(-0.08f, look, 0f)
                },
                sampleChannel(11, 0.48f, 8) { u ->
                    when {
                        u < 0.42f -> {
                            val w = u / 0.42f
                            Triple(-2.45f * w, 0.35f * w, -0.30f * w)
                        }
                        u < 0.68f -> {
                            val s = (u - 0.42f) / 0.26f
                            val e = s * s * (3f - 2f * s)
                            Triple(-2.45f + 2.95f * e, 0.35f - 0.65f * e, -0.30f + 0.14f * e)
                        }
                        else -> {
                            val r = (u - 0.68f) / 0.32f
                            Triple(0.50f * (1f - r) - 0.15f * r, -0.30f * (1f - r), -0.16f - 0.14f * r)
                        }
                    }
                },
                sampleChannel(12, 0.48f, 8) { u ->
                    val bend = when {
                        u < 0.42f -> -1.05f * (u / 0.42f)
                        u < 0.68f -> -1.05f + ((u - 0.42f) / 0.26f) * 0.92f
                        else -> -0.13f - ((u - 0.68f) / 0.32f) * 0.22f
                    }
                    Triple(bend, 0f, 0f)
                },
                sampleChannel(7, 0.48f, 8) { u ->
                    Triple(-0.88f + if (u > 0.42f) 0.42f * ((u - 0.42f) / 0.58f) else 0f, 0.34f, 0.24f)
                },
                sampleChannel(8, 0.48f, 8) { _ -> Triple(-0.54f, 0.18f, 0f) },
                sampleChannel(14, 0.48f, 8) { u -> Triple(-0.32f - sin(u * piF) * 0.26f, 0f, 0.05f) },
                sampleChannel(15, 0.48f, 8) { _ -> Triple(0.28f, 0f, 0f) },
                sampleChannel(17, 0.48f, 8) { u -> Triple(0.32f + sin(u * piF) * 0.18f, 0f, -0.05f) }
            )),
            "mount" to makeClip("mount", jc, 0.72f, listOf(
                // Grounded riding posture: leaning forward into gallop, reins arm forward, weapon arm ready
                sampleChannel(2, 0.72f, 8) { u -> Triple(0.18f + sin(u * twoPi) * 0.06f, 0.08f, sin(u * twoPi) * 0.03f) },
                sampleChannel(3, 0.72f, 8) { u -> Triple(0.06f + sin(u * twoPi) * 0.04f, 0f, 0f) },
                sampleChannel(5, 0.72f, 8) { u -> Triple(-0.18f - sin(u * twoPi) * 0.05f, 0f, 0f) },
                sampleChannel(7, 0.72f, 8) { u -> Triple(-0.78f + sin(u * twoPi) * 0.06f, 0.32f, 0.22f) },
                sampleChannel(8, 0.72f, 8) { _ -> Triple(-0.68f, 0.18f, 0f) },
                sampleChannel(11, 0.72f, 8) { u -> Triple(-0.34f + sin(u * twoPi) * 0.08f, 0f, -0.28f) },
                sampleChannel(12, 0.72f, 8) { _ -> Triple(-0.56f, 0f, 0f) }
            )),
            "hit" to makeClip("hit", jc, 0.32f, listOf(
                // Dramatic stagger flinch back + raised guard arms
                sampleChannel(1, 0.32f, 6) { u -> Triple(-sin(u * piF) * 0.24f, sin(u * piF) * 0.18f, sin(u * piF) * 0.14f) },
                sampleChannel(2, 0.32f, 6) { u -> Triple(-sin(u * piF) * 0.42f, -sin(u * piF) * 0.22f, 0f) },
                sampleChannel(5, 0.32f, 6) { u -> Triple(-sin(u * piF) * 0.38f, sin(u * piF) * 0.28f, 0f) },
                sampleChannel(7, 0.32f, 6) { u -> Triple(-sin(u * piF) * 0.85f, 0f, 0.45f * sin(u * piF)) },
                sampleChannel(11, 0.32f, 6) { u -> Triple(-sin(u * piF) * 0.70f, 0f, -0.55f * sin(u * piF)) }
            )),
            "death" to makeClip("death", jc, 0.78f, listOf(
                // Stagger -> knee buckle -> collapse flat on ground with splayed limbs
                sampleChannel(1, 0.78f, 8) { u ->
                    val p = u.pow(0.82f)
                    Triple(-p * 1.54f, p * 0.22f, p * 0.16f)
                },
                sampleChannel(2, 0.78f, 8) { u -> Triple(-sin(u * piF) * 0.28f, u * 0.14f, 0f) },
                sampleChannel(5, 0.78f, 8) { u -> Triple(-u * 0.35f, u * 0.42f, 0f) },
                sampleChannel(7, 0.78f, 8) { u -> Triple(-0.35f * u, 0f, 0.92f * u) },
                sampleChannel(8, 0.78f, 8) { u -> Triple(-0.42f * u, 0f, 0f) },
                sampleChannel(11, 0.78f, 8) { u -> Triple(-0.28f * u, 0f, -0.88f * u) },
                sampleChannel(12, 0.78f, 8) { u -> Triple(-0.34f * u, 0f, 0f) },
                sampleChannel(14, 0.78f, 8) { u -> Triple(0.18f * u, 0f, 0.26f * u) },
                sampleChannel(15, 0.78f, 8) { u -> Triple(0.45f * sin(u * piF), 0f, 0f) },
                sampleChannel(17, 0.78f, 8) { u -> Triple(0.24f * u, 0f, -0.26f * u) },
                sampleChannel(18, 0.78f, 8) { u -> Triple(0.30f * u, 0f, 0f) }
            ))
        )
    }

    val equineAnimations: Map<String, GlbAnimClip> by lazy {
        val jc = equineJointNames.size
        linkedMapOf(
            "idle" to makeClip("idle", jc, 2.2f, listOf(
                sampleChannel(4, 2.2f, 6) { u -> Triple(0f, sin(u * twoPi * 0.5f) * 0.05f, sin(u * twoPi) * 0.07f) },
                sampleChannel(5, 2.2f, 6) { u -> Triple(0f, 0f, -sin(u * twoPi) * 0.06f) },
                sampleChannel(7, 2.2f, 6) { u -> Triple(sin(u * twoPi) * 0.14f, sin(u * twoPi * 2f) * 0.10f, 0f) }
            )),
            "walk" to makeClip("walk", jc, 0.96f, listOf(
                sampleChannel(1, 0.96f, 8) { u -> Triple(0f, sin(u * twoPi) * 0.03f, sin(u * twoPi * 2f) * 0.025f) },
                sampleChannel(4, 0.96f, 8) { u -> Triple(0f, 0f, sin(u * twoPi * 2f) * 0.08f) },
                sampleChannel(5, 0.96f, 8) { u -> Triple(0f, 0f, -sin(u * twoPi * 2f) * 0.05f) },
                sampleChannel(7, 0.96f, 8) { u -> Triple(0f, sin(u * twoPi) * 0.12f, 0.10f) },
                sampleChannel(8, 0.96f, 8) { u -> Triple(0f, 0f, sin(u * twoPi) * 0.42f) },
                sampleChannel(9, 0.96f, 8) { u -> Triple(0f, 0f, -max(0f, cos(u * twoPi)) * 0.52f) },
                sampleChannel(10, 0.96f, 8) { u -> Triple(0f, 0f, -sin(u * twoPi) * 0.42f) },
                sampleChannel(11, 0.96f, 8) { u -> Triple(0f, 0f, -max(0f, -cos(u * twoPi)) * 0.52f) },
                sampleChannel(12, 0.96f, 8) { u -> Triple(0f, 0f, -sin(u * twoPi + 0.3f) * 0.36f) },
                sampleChannel(13, 0.96f, 8) { u -> Triple(0f, 0f, max(0f, cos(u * twoPi + 0.3f)) * 0.40f) },
                sampleChannel(14, 0.96f, 8) { u -> Triple(0f, 0f, sin(u * twoPi + 0.3f) * 0.36f) },
                sampleChannel(15, 0.96f, 8) { u -> Triple(0f, 0f, max(0f, -cos(u * twoPi + 0.3f)) * 0.40f) }
            )),
            "trot" to makeClip("trot", jc, 0.64f, listOf(
                sampleChannel(1, 0.64f, 8) { u -> Triple(0f, sin(u * twoPi) * 0.03f, sin(u * twoPi * 2f) * 0.045f) },
                sampleChannel(4, 0.64f, 8) { u -> Triple(0f, 0f, sin(u * twoPi * 2f) * 0.11f) },
                sampleChannel(7, 0.64f, 8) { u -> Triple(0f, sin(u * twoPi) * 0.16f, 0.22f) },
                sampleChannel(8, 0.64f, 8) { u -> Triple(0f, 0f, sin(u * twoPi) * 0.62f) },
                sampleChannel(9, 0.64f, 8) { u -> Triple(0f, 0f, -max(0f, cos(u * twoPi)) * 0.72f) },
                sampleChannel(10, 0.64f, 8) { u -> Triple(0f, 0f, -sin(u * twoPi) * 0.62f) },
                sampleChannel(11, 0.64f, 8) { u -> Triple(0f, 0f, -max(0f, -cos(u * twoPi)) * 0.72f) },
                sampleChannel(12, 0.64f, 8) { u -> Triple(0f, 0f, -sin(u * twoPi) * 0.56f) },
                sampleChannel(13, 0.64f, 8) { u -> Triple(0f, 0f, max(0f, cos(u * twoPi)) * 0.60f) },
                sampleChannel(14, 0.64f, 8) { u -> Triple(0f, 0f, sin(u * twoPi) * 0.56f) },
                sampleChannel(15, 0.64f, 8) { u -> Triple(0f, 0f, max(0f, -cos(u * twoPi)) * 0.60f) }
            )),
            "canter" to makeClip("canter", jc, 0.54f, listOf(
                sampleChannel(1, 0.54f, 8) { u -> Triple(0f, 0f, sin(u * twoPi) * 0.085f) },
                sampleChannel(2, 0.54f, 8) { u -> Triple(0f, 0f, -sin(u * twoPi) * 0.055f) },
                sampleChannel(4, 0.54f, 8) { u -> Triple(0f, 0f, -0.05f + sin(u * twoPi + 0.6f) * 0.14f) },
                sampleChannel(7, 0.54f, 8) { u -> Triple(0f, sin(u * twoPi) * 0.10f, 0.36f + sin(u * twoPi * 2f) * 0.10f) },
                sampleChannel(8, 0.54f, 8) { u -> Triple(0f, 0f, sin(u * twoPi) * 0.70f) },
                sampleChannel(9, 0.54f, 8) { u -> Triple(0f, 0f, -max(0f, cos(u * twoPi)) * 0.80f) },
                sampleChannel(10, 0.54f, 8) { u -> Triple(0f, 0f, sin(u * twoPi + 0.70f) * 0.70f) },
                sampleChannel(11, 0.54f, 8) { u -> Triple(0f, 0f, -max(0f, cos(u * twoPi + 0.70f)) * 0.80f) },
                sampleChannel(12, 0.54f, 8) { u -> Triple(0f, 0f, -sin(u * twoPi + 0.25f) * 0.66f) },
                sampleChannel(13, 0.54f, 8) { u -> Triple(0f, 0f, max(0f, cos(u * twoPi + 0.25f)) * 0.68f) },
                sampleChannel(14, 0.54f, 8) { u -> Triple(0f, 0f, -sin(u * twoPi + 0.90f) * 0.66f) },
                sampleChannel(15, 0.54f, 8) { u -> Triple(0f, 0f, max(0f, cos(u * twoPi + 0.90f)) * 0.68f) }
            )),
            "gallop" to makeClip("gallop", jc, 0.42f, listOf(
                sampleChannel(1, 0.42f, 10) { u -> Triple(0f, 0f, sin(u * twoPi) * 0.125f) },
                sampleChannel(2, 0.42f, 10) { u -> Triple(0f, 0f, -sin(u * twoPi) * 0.08f) },
                sampleChannel(4, 0.42f, 10) { u -> Triple(0f, 0f, -0.10f + sin(u * twoPi + 0.8f) * 0.18f) },
                sampleChannel(5, 0.42f, 10) { u -> Triple(0f, 0f, -sin(u * twoPi + 0.9f) * 0.10f) },
                sampleChannel(7, 0.42f, 10) { u -> Triple(0f, sin(u * twoPi) * 0.12f, 0.56f + sin(u * twoPi * 2f) * 0.15f) },
                sampleChannel(8, 0.42f, 10) { u -> Triple(0f, 0f, sin(u * twoPi) * 0.88f) },
                sampleChannel(9, 0.42f, 10) { u -> Triple(0f, 0f, -max(0f, cos(u * twoPi)) * 0.98f) },
                sampleChannel(10, 0.42f, 10) { u -> Triple(0f, 0f, sin(u * twoPi + 0.55f) * 0.88f) },
                sampleChannel(11, 0.42f, 10) { u -> Triple(0f, 0f, -max(0f, cos(u * twoPi + 0.55f)) * 0.98f) },
                sampleChannel(12, 0.42f, 10) { u -> Triple(0f, 0f, -sin(u * twoPi + 0.25f) * 0.84f) },
                sampleChannel(13, 0.42f, 10) { u -> Triple(0f, 0f, max(0f, cos(u * twoPi + 0.25f)) * 0.86f) },
                sampleChannel(14, 0.42f, 10) { u -> Triple(0f, 0f, -sin(u * twoPi + 0.75f) * 0.84f) },
                sampleChannel(15, 0.42f, 10) { u -> Triple(0f, 0f, max(0f, cos(u * twoPi + 0.75f)) * 0.86f) }
            )),
            "hit" to makeClip("hit", jc, 0.34f, listOf(
                // Startled head toss & forehand flinch on impact
                sampleChannel(1, 0.34f, 6) { u -> Triple(0f, 0f, sin(u * PI.toFloat()) * 0.14f) },
                sampleChannel(4, 0.34f, 6) { u -> Triple(0f, sin(u * PI.toFloat()) * 0.12f, sin(u * PI.toFloat()) * 0.30f) },
                sampleChannel(5, 0.34f, 6) { u -> Triple(0f, 0f, -sin(u * PI.toFloat()) * 0.24f) },
                sampleChannel(7, 0.34f, 6) { u -> Triple(0f, 0f, 0.35f + sin(u * PI.toFloat()) * 0.28f) },
                sampleChannel(8, 0.34f, 6) { u -> Triple(0f, 0f, sin(u * PI.toFloat()) * 0.34f) },
                sampleChannel(10, 0.34f, 6) { u -> Triple(0f, 0f, sin(u * PI.toFloat()) * 0.26f) }
            )),
            "death" to makeClip("death", jc, 0.84f, listOf(
                // Dramatic stumble & sideways collapse onto the battlefield
                sampleChannel(1, 0.84f, 8) { u ->
                    val p = u.pow(0.82f)
                    Triple(-p * 1.48f, p * 0.12f, p * 0.18f)
                },
                sampleChannel(2, 0.84f, 8) { u -> Triple(0f, 0f, -sin(u * PI.toFloat()) * 0.16f) },
                sampleChannel(4, 0.84f, 8) { u -> Triple(0f, u * 0.18f, -u * 0.38f) },
                sampleChannel(5, 0.84f, 8) { u -> Triple(0f, 0f, -u * 0.28f) },
                sampleChannel(7, 0.84f, 8) { u -> Triple(u * 0.28f, 0f, 0.24f) },
                sampleChannel(8, 0.84f, 8) { u -> Triple(0f, 0f, 0.56f * u) },
                sampleChannel(9, 0.84f, 8) { u -> Triple(0f, 0f, -0.78f * u) },
                sampleChannel(10, 0.84f, 8) { u -> Triple(0f, 0f, 0.22f * u) },
                sampleChannel(11, 0.84f, 8) { u -> Triple(0f, 0f, -0.52f * u) },
                sampleChannel(12, 0.84f, 8) { u -> Triple(0f, 0f, -0.42f * u) },
                sampleChannel(13, 0.84f, 8) { u -> Triple(0f, 0f, 0.65f * u) },
                sampleChannel(14, 0.84f, 8) { u -> Triple(0f, 0f, -0.20f * u) },
                sampleChannel(15, 0.84f, 8) { u -> Triple(0f, 0f, 0.48f * u) }
            ))
        )
    }

    private val humanoidInvBind by lazy { computeInverseBindMatrices(humanoidParents, humanoidBindTranslations) }
    private val equineInvBind by lazy { computeInverseBindMatrices(equineParents, equineBindTranslations) }
    private val humanoidBindRot by lazy { identityQuats(humanoidJointNames.size) }
    private val equineBindRot by lazy { identityQuats(equineJointNames.size) }

    fun buildHumanoidRigTemplate(assetPath: String = "procedural/humanoid"): GlbSkinnedModel {
        return GlbSkinnedModel(
            assetPath = assetPath,
            vertices = FloatArray(0),
            indices = IntArray(0),
            jointNames = humanoidJointNames,
            parentIndices = humanoidParents,
            bindTranslations = humanoidBindTranslations,
            bindRotations = humanoidBindRot,
            inverseBindMatrices = humanoidInvBind,
            animations = humanoidAnimations,
            isHorse = false,
            hasBakedWeapon = false,
            hasBakedShield = false
        )
    }

    fun buildEquineRigTemplate(assetPath: String = "procedural/equine"): GlbSkinnedModel {
        return GlbSkinnedModel(
            assetPath = assetPath,
            vertices = FloatArray(0),
            indices = IntArray(0),
            jointNames = equineJointNames,
            parentIndices = equineParents,
            bindTranslations = equineBindTranslations,
            bindRotations = equineBindRot,
            inverseBindMatrices = equineInvBind,
            animations = equineAnimations,
            isHorse = true,
            hasBakedWeapon = false,
            hasBakedShield = false
        )
    }

    fun buildSkinnedModelForPath(assetPath: String): GlbSkinnedModel {
        val lower = assetPath.lowercase()
        val isHorse = lower.contains("/horses/") ||
            (lower.contains("warhorse") && !lower.contains("/characters/")) ||
            lower.startsWith("horse_") ||
            lower.startsWith("desert_horse") ||
            lower.startsWith("steppe_horse")
        return if (isHorse) {
            val rig = buildEquineRigTemplate(assetPath)
            val (verts, idx) = MedievalCharacterSculptor.buildHorse(
                assetPath = assetPath,
                jointNames = rig.jointNames,
                parentIndices = rig.parentIndices,
                bindTranslations = rig.bindTranslations,
                bindRotations = rig.bindRotations
            )
            rig.copy(vertices = verts, indices = idx)
        } else {
            val rig = buildHumanoidRigTemplate(assetPath)
            val (verts, idx) = MedievalCharacterSculptor.buildHumanoid(
                assetPath = assetPath,
                jointNames = rig.jointNames,
                parentIndices = rig.parentIndices,
                bindTranslations = rig.bindTranslations,
                bindRotations = rig.bindRotations
            )
            rig.copy(vertices = verts, indices = idx)
        }
    }
}
