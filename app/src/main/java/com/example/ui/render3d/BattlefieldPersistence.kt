package com.example.ui.render3d

import android.opengl.GLES30
import com.example.model.BattleState
import com.example.model.BattleType
import java.nio.ByteBuffer
import kotlin.math.*

/**
 * Maintains persistent battlefield visual state across an entire battle:
 *  - 256x256 RGBA GPU Scar Map:
 *      R = trampled mud & churned hoofprints/boot ruts (permanent)
 *      G = arterial blood stains & battle gore (permanent)
 *      B = scorch / arrow-impact dirt marks (permanent)
 *      A = rain puddle mask (organic basins + boosted inside churned mud ruts)
 *  - Persistent death start times so fallen soldiers play their death animation
 *    immediately from t=0 and then remain permanently in the mud.
 *  - Persistent stuck arrows planted into the ground where volleys land.
 *  - Per-unit progressive mud grime & blood splatter accumulation for PBR weathering.
 */
class BattlefieldPersistence {

    companion object {
        const val TEX_SIZE = 512
        const val MAX_STUCK_ARROWS = 300
        const val MAX_PERSISTENT_CORPSES = 144
        private const val UPLOAD_INTERVAL_SEC = 0.085f
    }

    class StuckArrow(
        var x: Float = 0f,
        var y: Float = 0f,
        var z: Float = 0f,
        var yawRad: Float = 0f,
        var pitchRad: Float = 0f,
        var kind: Int = 0 // 0 = arrow, 1 = crossbow bolt, 2 = javelin
    )

    private class ActiveProjRecord(
        var x: Float = 0f,
        var y: Float = 0f,
        var zHeight: Float = 0f,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var vz: Float = 0f,
        var life: Float = 0f,
        var kind: Int = 0,
        var seenFrame: Int = 0
    )

    private class UnitWeather(
        var mud: Float = 0.08f,
        var blood: Float = 0f,
        var lastHitFlash: Float = 0f,
        var lastHp: Float = -1f,
        var alive: Boolean = true
    )

    var scarTexId: Int = 0
        private set

    private val pixels = ByteArray(TEX_SIZE * TEX_SIZE * 4)
    private val pixelBuffer: ByteBuffer = ByteBuffer.allocateDirect(TEX_SIZE * TEX_SIZE * 4)
    private var texDirty = true
    private var lastUploadSec = -10f
    private var currentKey = ""
    private var lastElapsedSec = -1f
    private var trackFrame = 0
    private var arenaW = 2400f
    private var arenaH = 1500f

    // Death tracking: preserves exact timeSec when each unit died, plus insertion order for capping
    private val deathStartSecMap = HashMap<String, Float>(160)
    private val deadOrder = ArrayList<String>(160)
    private val corpseRenderSet = HashSet<String>(160)

    // Progressive unit weathering (mud rising up boots/surcoat, blood on armor)
    private val weatherMap = HashMap<String, UnitWeather>(256)

    // Projectile tracking -> persistent stuck arrows
    private val trackedProjs = HashMap<String, ActiveProjRecord>(128)
    private val staleProjIds = ArrayList<String>(64)
    val stuckArrows = ArrayList<StuckArrow>(MAX_STUCK_ARROWS)
    private var stuckArrowWriteIdx = 0

    // Pre-seeded battle road/mud & puddle noise
    private fun hash2(x: Int, y: Int): Float {
        var n = x * 374761393 + y * 668265263
        n = (n xor (n ushr 13)) * 1274126177
        return ((n xor (n ushr 16)) and 0x7FFFFFFF).toFloat() / 2147483647f
    }

    private fun smoothNoise(fx: Float, fy: Float): Float {
        val ix = floor(fx).toInt()
        val iy = floor(fy).toInt()
        val tx = fx - ix
        val ty = fy - iy
        val ux = tx * tx * (3f - 2f * tx)
        val uy = ty * ty * (3f - 2f * ty)
        val a = hash2(ix, iy)
        val b = hash2(ix + 1, iy)
        val c = hash2(ix, iy + 1)
        val d = hash2(ix + 1, iy + 1)
        return a + (b - a) * ux + (c - a) * uy + (a - b - c + d) * ux * uy
    }

    private fun fbmNoise(fx: Float, fy: Float): Float {
        var v = 0f
        var amp = 0.55f
        var freq = 1f
        for (o in 0 until 3) {
            v += smoothNoise(fx * freq, fy * freq) * amp
            freq *= 2.08f
            amp *= 0.48f
        }
        return v
    }

    fun resetGl() {
        scarTexId = 0
        texDirty = true
        lastUploadSec = -10f
    }

    fun releaseGl() {
        if (scarTexId != 0 && GLES30.glIsTexture(scarTexId)) {
            GLES30.glDeleteTextures(1, intArrayOf(scarTexId), 0)
        }
        resetGl()
    }

    fun ensureResetForBattle(battle: BattleState) {
        val key = "${battle.battleType.name}_${battle.biome.name}_${battle.terrainSeed}_${battle.enemyName}_${battle.arenaWidth.toInt()}_${battle.arenaHeight.toInt()}"
        val restarted = battle.elapsedSeconds < lastElapsedSec - 0.5f
        if (key != currentKey || restarted) {
            currentKey = key
            arenaW = battle.arenaWidth.coerceAtLeast(100f)
            arenaH = battle.arenaHeight.coerceAtLeast(100f)
            deathStartSecMap.clear()
            deadOrder.clear()
            corpseRenderSet.clear()
            weatherMap.clear()
            trackedProjs.clear()
            stuckArrows.clear()
            stuckArrowWriteIdx = 0
            seedInitialBattlefield(battle)
            texDirty = true
            lastUploadSec = -10f
        }
        lastElapsedSec = battle.elapsedSeconds
    }

    private fun seedInitialBattlefield(battle: BattleState) {
        val isSiege = battle.battleType == BattleType.SIEGE_ASSAULT || battle.battleType == BattleType.SIEGE_DEFENSE
        val isArena = battle.battleType == BattleType.TOURNAMENT
        val wallZ = arenaH * 0.36f
        val seedOffset = (battle.battleType.ordinal + 1) * 19.3f + ((battle.terrainSeed and 0xFF) * 0.37f)

        for (py in 0 until TEX_SIZE) {
            val wz = (py + 0.5f) / TEX_SIZE * arenaH
            for (px in 0 until TEX_SIZE) {
                val wx = (px + 0.5f) / TEX_SIZE * arenaW
                val off = (py * TEX_SIZE + px) * 4

                val basin = fbmNoise(px * 0.0275f + seedOffset, py * 0.0275f - seedOffset * 0.4f)
                val fine = smoothNoise(px * 0.08f, py * 0.08f)

                var baseMud = 0f
                var puddle = 0f

                if (isArena) {
                    baseMud = ((basin - 0.45f) * 90f).coerceIn(0f, 55f)
                    puddle = 0f
                } else if (isSiege) {
                    val distCenter = abs(wx - arenaW * 0.5f)
                    val approach = (1f - ((distCenter - 45f) / 140f).coerceIn(0f, 1f)) *
                        (1f - ((wz - (wallZ + 520f)) / 120f).coerceIn(0f, 1f)) *
                        ((wz - wallZ) / 36f).coerceIn(0f, 1f)
                    baseMud = (approach * (115f + fine * 65f) + (basin - 0.48f).coerceAtLeast(0f) * 85f).coerceIn(0f, 195f)
                    puddle = (((basin - 0.52f) * 4.2f) + approach * 0.42f).coerceIn(0f, 1f) * 205f
                } else {
                    val roadZ = arenaH * 0.50f + sin(wx * 0.0042f) * 95f
                    val distRoad = abs(wz - roadZ)
                    val roadRut = (1f - ((distRoad - 14f) / 62f).coerceIn(0f, 1f))
                    val centerClash = exp(-((wz - arenaH * 0.5f) * (wz - arenaH * 0.5f)) / (260f * 260f))
                    baseMud = (roadRut * (120f + fine * 70f) + (basin - 0.50f).coerceAtLeast(0f) * 110f * centerClash).coerceIn(0f, 200f)
                    puddle = (((basin - 0.54f) * 4.6f) + roadRut * 0.36f * (fine - 0.32f).coerceAtLeast(0f) * 2.2f).coerceIn(0f, 1f) * 225f
                }

                pixels[off + 0] = baseMud.toInt().coerceIn(0, 255).toByte()
                pixels[off + 1] = 0
                pixels[off + 2] = 0
                pixels[off + 3] = puddle.toInt().coerceIn(0, 255).toByte()
            }
        }
    }

    fun update(battle: BattleState, timeSec: Float) {
        ensureResetForBattle(battle)
        trackFrame++

        val isArena = battle.battleType == BattleType.TOURNAMENT
        val isPausedOrDeploy = battle.isPaused || battle.isDeploymentPhase

        // 1) Units: death timestamps, mud ruts, hoofprints, blood stains & armor weathering
        for (i in battle.units.indices) {
            val u = battle.units[i]
            val wt = weatherMap.getOrPut(u.id) {
                UnitWeather(
                    mud = if (isArena) 0.06f else 0.14f + (abs(u.id.hashCode()) % 7) * 0.025f,
                    blood = 0f,
                    lastHitFlash = u.hitFlashTimer,
                    lastHp = u.hp,
                    alive = u.alive
                )
            }

            if (!u.alive) {
                if (wt.alive) {
                    wt.alive = false
                    if (!deathStartSecMap.containsKey(u.id)) {
                        deathStartSecMap[u.id] = timeSec
                        deadOrder.add(u.id)
                        rebuildCorpseRenderSet()
                    }
                    // Permanent gore pool & mud impact crater where the soldier fell
                    stampDisc(
                        u.x, u.y,
                        radiusWorld = if (u.isMounted) 28f else 19f,
                        mudAdd = if (isArena) 14 else 48,
                        bloodAdd = if (isArena) 32 else 118,
                        scorchAdd = 16,
                        puddleAdd = if (isArena) 0 else 28
                    )
                    wt.blood = (wt.blood + 0.52f).coerceAtMost(1f)
                    wt.mud = (wt.mud + 0.35f).coerceAtMost(1f)
                }
                continue
            } else if (!deathStartSecMap.containsKey(u.id)) {
                wt.alive = true
            }

            if (!isPausedOrDeploy) {
                val speedSq = u.vx * u.vx + u.vy * u.vy
                if (speedSq > 220f) {
                    val speed = sqrt(speedSq)
                    val stampStride = if (u.isMounted) 2 else 3
                    if ((trackFrame + i) % stampStride == 0) {
                        val isGallop = u.isMounted && speed > 72f
                        stampDisc(
                            u.x, u.y,
                            radiusWorld = when {
                                isGallop -> 22f
                                u.isMounted -> 16f
                                else -> 10.5f
                            },
                            mudAdd = when {
                                isArena -> 3
                                isGallop -> 20
                                u.isMounted -> 12
                                else -> 6
                            },
                            bloodAdd = 0,
                            scorchAdd = 0,
                            puddleAdd = if (isArena) 0 else if (isGallop) 14 else 5
                        )
                    }
                    wt.mud = (wt.mud + (if (isArena) 0.0005f else if (u.isMounted) 0.0022f else 0.0014f)).coerceAtMost(0.95f)
                }

                // Detect combat hit flash / HP drop -> permanent blood spatter on turf & armor
                val hpDropped = wt.lastHp > u.hp + 1.5f
                val flashTriggered = u.hitFlashTimer > wt.lastHitFlash + 0.04f
                if (hpDropped || flashTriggered) {
                    stampDisc(
                        u.x, u.y,
                        radiusWorld = 13f,
                        mudAdd = if (isArena) 4 else 14,
                        bloodAdd = if (isArena) 20 else 68,
                        scorchAdd = 0,
                        puddleAdd = if (isArena) 0 else 6
                    )
                    wt.blood = (wt.blood + (if (isArena) 0.08f else 0.22f)).coerceAtMost(1f)
                }
                if (u.swingAnimTimer > 0.22f) {
                    // Fighting in melee splashes grime & enemy blood on arms/surcoat
                    wt.blood = (wt.blood + 0.006f).coerceAtMost(0.92f)
                }
            }
            wt.lastHitFlash = u.hitFlashTimer
            wt.lastHp = u.hp
        }

        // 2) Persistent scorch/dirt dust stamps under fiery/impact particles
        if (!isPausedOrDeploy && battle.particles.isNotEmpty() && trackFrame % 3 == 0) {
            val step = (battle.particles.size / 6).coerceAtLeast(1)
            var idx = 0
            while (idx < battle.particles.size) {
                val pt = battle.particles[idx]
                if (pt.life > pt.maxLife * 0.72f) {
                    val r = ((pt.colorHex ushr 16) and 0xFF)
                    val g = ((pt.colorHex ushr 8) and 0xFF)
                    val isBlood = r > 140 && g < 70
                    val isFire = r > 190 && g > 110
                    if (isBlood) {
                        stampDisc(pt.x, pt.y, 9f, mudAdd = 4, bloodAdd = 38, scorchAdd = 0, puddleAdd = 0)
                    } else if (isFire) {
                        stampDisc(pt.x, pt.y, 12f, mudAdd = 6, bloodAdd = 0, scorchAdd = 22, puddleAdd = 0)
                    }
                }
                idx += step
            }
        }

        // 3) Track projectiles so fallen arrows, bolts & javelins remain planted accurately in the earth
        for (p in battle.projectiles) {
            val rec = trackedProjs.getOrPut(p.id) { ActiveProjRecord() }
            rec.x = p.x
            rec.y = p.y
            rec.zHeight = p.zHeight
            rec.vx = p.vx
            rec.vy = p.vy
            rec.vz = p.vz
            rec.life = p.lifeRemaining
            rec.kind = when {
                p.isJavelin -> 2
                p.isCrossbowBolt -> 1
                else -> 0
            }
            rec.seenFrame = trackFrame
        }
        staleProjIds.clear()
        for ((id, rec) in trackedProjs) {
            if (rec.seenFrame != trackFrame) staleProjIds.add(id)
        }
        for (id in staleProjIds) {
            val rec = trackedProjs.remove(id) ?: continue
            // Only plant projectiles that finished near the earth/targets (skip out-of-bounds/mid-sky expirations)
            if (rec.zHeight < 52f && rec.x > 25f && rec.x < arenaW - 25f && rec.y > 25f && rec.y < arenaH - 25f) {
                val gy = WorldMath.battleTerrainHeight(battle.battleType, rec.x, rec.y, arenaW, arenaH, battle.biome, battle.terrainSeed)
                val yaw = -atan2(rec.vy, rec.vx)
                val horiz = hypot(rec.vx, rec.vy).coerceAtLeast(1f)
                val pitch = atan2(rec.vz * 0.55f, horiz).coerceIn(-1.05f, -0.32f)
                val sa = if (stuckArrows.size < MAX_STUCK_ARROWS) {
                    StuckArrow().also { stuckArrows.add(it) }
                } else {
                    stuckArrows[stuckArrowWriteIdx].also {
                        stuckArrowWriteIdx = (stuckArrowWriteIdx + 1) % MAX_STUCK_ARROWS
                    }
                }
                val embedLift = when (rec.kind) {
                    2 -> 1.85f // Tall javelin shaft angled cleanly out of turf
                    1 -> 0.95f // Heavy short bolt embedded deep
                    else -> 1.25f // Feathered arrow shaft
                }
                sa.x = rec.x
                sa.y = gy + embedLift
                sa.z = rec.y
                sa.yawRad = yaw
                sa.pitchRad = pitch
                sa.kind = rec.kind
                stampDisc(rec.x, rec.y, if (rec.kind == 2) 8.5f else 6.0f, mudAdd = 8, bloodAdd = 0, scorchAdd = 16, puddleAdd = 0)
            }
        }

        // 4) Upload GPU scar texture (throttled ~12 Hz to keep frame times rock-solid)
        ensureGlTextureAndUpload(timeSec)
    }

    private fun rebuildCorpseRenderSet() {
        corpseRenderSet.clear()
        val start = (deadOrder.size - MAX_PERSISTENT_CORPSES).coerceAtLeast(0)
        for (i in start until deadOrder.size) {
            corpseRenderSet.add(deadOrder[i])
        }
    }

    fun shouldRenderCorpse(unitId: String): Boolean = corpseRenderSet.contains(unitId)

    fun deathElapsedSec(unitId: String, timeSec: Float): Float {
        val start = deathStartSecMap[unitId] ?: return 1.5f
        return (timeSec - start).coerceIn(0f, 3.0f)
    }

    fun mudOf(unitId: String): Float = weatherMap[unitId]?.mud ?: 0.14f

    fun bloodOf(unitId: String): Float = weatherMap[unitId]?.blood ?: 0f

    private fun stampDisc(
        wx: Float,
        wz: Float,
        radiusWorld: Float,
        mudAdd: Int,
        bloodAdd: Int,
        scorchAdd: Int,
        puddleAdd: Int
    ) {
        val cx = (wx / arenaW * TEX_SIZE).toInt()
        val cy = (wz / arenaH * TEX_SIZE).toInt()
        val rx = (radiusWorld / arenaW * TEX_SIZE).roundToInt().coerceIn(2, 14)
        val ry = (radiusWorld / arenaH * TEX_SIZE).roundToInt().coerceIn(2, 14)
        val x0 = (cx - rx).coerceAtLeast(0)
        val x1 = (cx + rx).coerceAtMost(TEX_SIZE - 1)
        val y0 = (cy - ry).coerceAtLeast(0)
        val y1 = (cy + ry).coerceAtMost(TEX_SIZE - 1)
        val invRx2 = 1f / (rx * rx + 0.5f)
        val invRy2 = 1f / (ry * ry + 0.5f)

        for (py in y0..y1) {
            val dy = (py - cy).toFloat()
            val ny2 = dy * dy * invRy2
            for (px in x0..x1) {
                val dx = (px - cx).toFloat()
                val d2 = dx * dx * invRx2 + ny2
                if (d2 > 1f) continue
                val falloff = (1f - d2) * (1f - d2 * 0.45f)
                val off = (py * TEX_SIZE + px) * 4

                if (mudAdd > 0) {
                    val cur = pixels[off + 0].toInt() and 0xFF
                    pixels[off + 0] = (cur + (mudAdd * falloff).toInt()).coerceAtMost(255).toByte()
                }
                if (bloodAdd > 0) {
                    val cur = pixels[off + 1].toInt() and 0xFF
                    pixels[off + 1] = (cur + (bloodAdd * falloff).toInt()).coerceAtMost(255).toByte()
                }
                if (scorchAdd > 0) {
                    val cur = pixels[off + 2].toInt() and 0xFF
                    pixels[off + 2] = (cur + (scorchAdd * falloff).toInt()).coerceAtMost(255).toByte()
                }
                if (puddleAdd > 0) {
                    val cur = pixels[off + 3].toInt() and 0xFF
                    pixels[off + 3] = (cur + (puddleAdd * falloff).toInt()).coerceAtMost(255).toByte()
                }
            }
        }
        texDirty = true
    }

    private fun ensureGlTextureAndUpload(timeSec: Float) {
        if (scarTexId == 0) {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            scarTexId = ids[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, scarTexId)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            pixelBuffer.clear()
            pixelBuffer.put(pixels)
            pixelBuffer.flip()
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA,
                TEX_SIZE, TEX_SIZE, 0,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixelBuffer
            )
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
            texDirty = false
            lastUploadSec = timeSec
            return
        }

        if (texDirty && (timeSec - lastUploadSec) >= UPLOAD_INTERVAL_SEC) {
            pixelBuffer.clear()
            pixelBuffer.put(pixels)
            pixelBuffer.flip()
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, scarTexId)
            GLES30.glTexSubImage2D(
                GLES30.GL_TEXTURE_2D, 0, 0, 0,
                TEX_SIZE, TEX_SIZE,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixelBuffer
            )
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
            texDirty = false
            lastUploadSec = timeSec
        }
    }
}
