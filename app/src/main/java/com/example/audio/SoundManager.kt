package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import com.example.R
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

enum class MusicMode {
    NONE,
    TITLE,
    CAMPAIGN,
    SETTLEMENT,
    BATTLE
}

/**
 * Clean 44.1 kHz stereo medieval audio engine.
 * Features warm loudness-matched orchestral Ogg music playback with smooth cross-fades,
 * gentle stereo-panned acoustic SFX with natural wood/leather/parchment/steel modeling,
 * smooth per-sample filter interpolation, subtle low-passed early reflections (no metallic
 * comb ringing), and clean peak-safe limiting so combat stays visceral without fatigue.
 */
object SoundManager {

    private const val SAMPLE_RATE = 44100
    private const val MAX_VOICES = 14
    private const val MIX_CHUNK_FRAMES = 512

    private val sfxExecutor = Executors.newFixedThreadPool(2) { r ->
        Thread(r, "ironcrown-sfx-prep").apply { isDaemon = true }
    }
    private val musicExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ironcrown-music").apply { isDaemon = true }
    }
    private val musicFadeExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ironcrown-music-fade").apply { isDaemon = true }
    }
    private val musicLock = Any()

    private class ActiveVoice(
        var samples: ShortArray? = null,
        var pos: Int = 0,
        var gainL: Float = 1f,
        var gainR: Float = 1f,
        var active: Boolean = false
    )

    private val voiceLock = Object()
    private val voices = Array(MAX_VOICES) { ActiveVoice() }
    @Volatile private var mixerRunning = false
    @Volatile private var hasPendingVoices = false
    private var mixerThread: Thread? = null
    private var lastAudioInitFailMs = 0L
    @Volatile private var musicFadeGeneration = 0L

    private val pcmCache = ConcurrentHashMap<String, Array<ShortArray>>()

    private var appContext: Context? = null
    private var mediaPlayer: MediaPlayer? = null
    private var activeResId: Int = 0

    private val lastClashMs = AtomicLong(0L)
    private val lastArrowMs = AtomicLong(0L)
    private val lastBlockMs = AtomicLong(0L)
    private val lastSwingMs = AtomicLong(0L)
    private val lastBashMs = AtomicLong(0L)
    private val lastDeathMs = AtomicLong(0L)
    private val lastChargeMs = AtomicLong(0L)
    private val lastHornMs = AtomicLong(0L)
    private val lastDrumMs = AtomicLong(0L)
    private val lastUiMs = AtomicLong(0L)

    @Volatile
    var isPlayerMarching: Boolean = false

    @Volatile
    var isInsideSettlement: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (value && desiredMode == MusicMode.CAMPAIGN) {
                desiredMode = MusicMode.SETTLEMENT
                if (!isMuted && !isAppBackgrounded) ensureMusicRunning()
            } else if (!value && desiredMode == MusicMode.SETTLEMENT) {
                desiredMode = MusicMode.CAMPAIGN
                if (!isMuted && !isAppBackgrounded) ensureMusicRunning()
            } else {
                updateMusicVolume()
            }
        }

    @Volatile
    var isMuted: Boolean = false
        set(value) {
            field = value
            if (value) {
                stopMusicLoopOnly()
                clearAllVoices()
            } else if (desiredMode != MusicMode.NONE && !isAppBackgrounded) {
                synchronized(voiceLock) { voiceLock.notifyAll() }
                ensureMusicRunning()
            }
        }

    @Volatile
    var desiredMode: MusicMode = MusicMode.NONE
        private set

    @Volatile
    private var isAppBackgrounded: Boolean = false

    fun init(context: Context) {
        val ctx = context.applicationContext ?: context
        val needsStart = appContext == null
        appContext = ctx
        if (needsStart) {
            sfxExecutor.execute {
                prewarmSfxCache()
            }
        }
        if (needsStart && !isMuted && !isAppBackgrounded && desiredMode != MusicMode.NONE) {
            ensureMusicRunning()
        }
    }

    private fun prewarmSfxCache() {
        try {
            getOrBuildVariants("ui_click", 3) { v -> synthUiClick(v) }
            getOrBuildVariants("tab_switch", 2) { v -> synthTabSwitch(v) }
            getOrBuildVariants("map_march", 3) { v -> synthMapMarch(v) }
            getOrBuildVariants("sword_swing", 3) { v -> synthSwordSwing(v) }
            getOrBuildVariants("sword_clash", 5) { v -> synthSwordClash(v) }
            getOrBuildVariants("shield_block", 4) { v -> synthShieldBlock(v) }
            getOrBuildVariants("arrow_shoot", 4) { v -> synthArrowShoot(v) }
            getOrBuildVariants("heavy_bash", 3) { v -> synthHeavyBash(v) }
            getOrBuildVariants("order_drum", 3) { v -> synthOrderDrum(v) }
            getOrBuildVariants("war_horn", 2) { v -> synthWarHorn(v) }
            getOrBuildVariants("cavalry_charge", 2) { v -> synthCavalryCharge(v) }
            getOrBuildVariants("death_toll", 3) { v -> synthDeathFall(v) }
        } catch (_: Throwable) {
        }
    }

    fun setMusicMode(mode: MusicMode) {
        val resolvedMode = if (mode == MusicMode.CAMPAIGN && isInsideSettlement) {
            MusicMode.SETTLEMENT
        } else {
            mode
        }
        desiredMode = resolvedMode
        if (resolvedMode == MusicMode.NONE || isMuted || isAppBackgrounded) {
            stopMusicLoopOnly()
        } else {
            ensureMusicRunning()
        }
    }

    fun onAppPaused() {
        isAppBackgrounded = true
        isPlayerMarching = false
        clearAllVoices()
        musicExecutor.execute {
            synchronized(musicLock) {
                try {
                    if (mediaPlayer?.isPlaying == true) {
                        mediaPlayer?.pause()
                    }
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun onAppResumed() {
        isAppBackgrounded = false
        synchronized(voiceLock) { voiceLock.notifyAll() }
        if (!isMuted && desiredMode != MusicMode.NONE) {
            ensureMusicRunning()
        }
    }

    private fun resIdForMode(mode: MusicMode): Int = when (mode) {
        MusicMode.TITLE -> R.raw.music_title
        MusicMode.CAMPAIGN -> R.raw.music_campaign
        MusicMode.SETTLEMENT -> R.raw.music_settlement
        MusicMode.BATTLE -> R.raw.music_battle
        MusicMode.NONE -> 0
    }

    private fun targetMusicVolume(): Float = when (desiredMode) {
        MusicMode.TITLE -> 0.78f
        MusicMode.CAMPAIGN -> 0.76f
        MusicMode.SETTLEMENT -> 0.72f
        MusicMode.BATTLE -> 0.68f
        MusicMode.NONE -> 0f
    }

    private fun applyMusicVolumeLocked() {
        val vol = targetMusicVolume()
        try {
            mediaPlayer?.setVolume(vol, vol)
        } catch (_: Throwable) {
        }
    }

    private fun updateMusicVolume() {
        musicExecutor.execute {
            synchronized(musicLock) {
                applyMusicVolumeLocked()
            }
        }
    }

    private fun ensureMusicRunning() {
        musicExecutor.execute {
            val ctx = appContext ?: return@execute
            synchronized(musicLock) {
                if (isMuted || isAppBackgrounded || desiredMode == MusicMode.NONE) {
                    stopMusicLocked()
                    return@execute
                }
                val targetRes = resIdForMode(desiredMode)
                if (targetRes == 0) {
                    stopMusicLocked()
                    return@execute
                }
                try {
                    if (mediaPlayer != null && activeResId == targetRes) {
                        if (mediaPlayer?.isPlaying != true) {
                            mediaPlayer?.start()
                        }
                        applyMusicVolumeLocked()
                        return@execute
                    }
                    stopMusicLocked()

                    val player = MediaPlayer.create(ctx, targetRes) ?: return@execute
                    if (isMuted || isAppBackgrounded || resIdForMode(desiredMode) != targetRes) {
                        try {
                            player.release()
                        } catch (_: Throwable) {
                        }
                        return@execute
                    }
                    player.isLooping = true
                    val targetVol = targetMusicVolume()
                    val gen = ++musicFadeGeneration
                    player.setVolume(targetVol * 0.12f, targetVol * 0.12f)
                    player.start()
                    mediaPlayer = player
                    activeResId = targetRes

                    // Smooth 900ms cross-fade in
                    musicFadeExecutor.execute {
                        val steps = 9
                        for (s in 1..steps) {
                            try {
                                Thread.sleep(100L)
                            } catch (_: InterruptedException) {
                                return@execute
                            }
                            if (musicFadeGeneration != gen || isMuted || isAppBackgrounded) return@execute
                            val frac = 0.12f + 0.88f * (s.toFloat() / steps)
                            synchronized(musicLock) {
                                if (musicFadeGeneration == gen && mediaPlayer === player) {
                                    try {
                                        val v = targetVol * frac
                                        player.setVolume(v, v)
                                    } catch (_: Throwable) {
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Throwable) {
                    activeResId = 0
                    mediaPlayer = null
                }
            }
        }
    }

    private fun stopMusicLocked() {
        try {
            mediaPlayer?.let { p ->
                if (p.isPlaying) p.stop()
                p.release()
            }
        } catch (_: Throwable) {
        } finally {
            mediaPlayer = null
            activeResId = 0
        }
    }

    private fun stopMusicLoopOnly() {
        musicExecutor.execute {
            synchronized(musicLock) {
                stopMusicLocked()
            }
        }
    }

    private fun canPlayThrottled(stamp: AtomicLong, minIntervalMs: Long): Boolean {
        val now = System.currentTimeMillis()
        val prev = stamp.get()
        if (now - prev < minIntervalMs) return false
        return stamp.compareAndSet(prev, now)
    }

    private fun getOrBuildVariants(key: String, count: Int, builder: (Int) -> ShortArray): Array<ShortArray> {
        pcmCache[key]?.let { return it }
        val arr = Array(count) { v -> builder(v) }
        return pcmCache.putIfAbsent(key, arr) ?: arr
    }

    // ---- Clean 44.1 kHz DSP Primitives ----

    private class Biquad(
        var b0: Float = 1f, var b1: Float = 0f, var b2: Float = 0f,
        var a1: Float = 0f, var a2: Float = 0f
    ) {
        private var z1 = 0f
        private var z2 = 0f

        fun process(x: Float): Float {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }

        fun setLowPass(freqHz: Float, q: Float) {
            val w0 = (2.0 * PI * freqHz.coerceIn(30f, SAMPLE_RATE * 0.44f) / SAMPLE_RATE)
            val cosW = cos(w0).toFloat()
            val alpha = (sin(w0) / (2.0 * q.coerceAtLeast(0.15f))).toFloat()
            val a0 = 1f + alpha
            b0 = ((1f - cosW) * 0.5f) / a0
            b1 = (1f - cosW) / a0
            b2 = ((1f - cosW) * 0.5f) / a0
            a1 = (-2f * cosW) / a0
            a2 = (1f - alpha) / a0
        }

        fun setBandPass(freqHz: Float, q: Float) {
            val w0 = (2.0 * PI * freqHz.coerceIn(45f, SAMPLE_RATE * 0.44f) / SAMPLE_RATE)
            val cosW = cos(w0).toFloat()
            val alpha = (sin(w0) / (2.0 * q.coerceAtLeast(0.2f))).toFloat()
            val a0 = 1f + alpha
            b0 = alpha / a0
            b1 = 0f
            b2 = -alpha / a0
            a1 = (-2f * cosW) / a0
            a2 = (1f - alpha) / a0
        }

        fun setHighPass(freqHz: Float, q: Float) {
            val w0 = (2.0 * PI * freqHz.coerceIn(30f, SAMPLE_RATE * 0.44f) / SAMPLE_RATE)
            val cosW = cos(w0).toFloat()
            val alpha = (sin(w0) / (2.0 * q.coerceAtLeast(0.15f))).toFloat()
            val a0 = 1f + alpha
            b0 = ((1f + cosW) * 0.5f) / a0
            b1 = -(1f + cosW) / a0
            b2 = ((1f + cosW) * 0.5f) / a0
            a1 = (-2f * cosW) / a0
            a2 = (1f - alpha) / a0
        }
    }

    private fun pinkNoise(rng: Random, state: FloatArray): Float {
        val white = rng.nextFloat() * 2f - 1f
        state[0] = 0.99886f * state[0] + white * 0.0555179f
        state[1] = 0.99332f * state[1] + white * 0.0750759f
        state[2] = 0.96900f * state[2] + white * 0.1538520f
        state[3] = 0.86650f * state[3] + white * 0.3104856f
        val out = state[0] + state[1] + state[2] + state[3] + white * 0.5362f
        return (out * 0.22f).coerceIn(-1f, 1f)
    }

    /**
     * Smooth, warm early-reflection + low-passed diffuse ambience.
     * Avoids harsh metallic comb-filter ringing completely.
     */
    private fun applyWarmAmbience(buf: FloatArray, wet: Float, roomMs: Int = 26, dampingHz: Float = 2600f) {
        if (wet <= 0.01f || buf.size < 256) return
        val tapMs = floatArrayOf(0.51f, 0.89f, 1.37f, 1.93f, 2.71f, 3.63f)
        val tapGains = floatArrayOf(0.32f, 0.25f, 0.20f, 0.15f, 0.11f, 0.07f)
        val lp = Biquad().apply { setLowPass(dampingHz, 0.707f) }
        val wetBuf = FloatArray(buf.size)
        for (k in tapMs.indices) {
            val d = (SAMPLE_RATE * roomMs * tapMs[k] / 1000f).toInt()
            if (d <= 0 || d >= buf.size) continue
            val g = tapGains[k]
            for (i in d until buf.size) {
                wetBuf[i] += buf[i - d] * g
            }
        }
        // Single gentle velvet smoothing pass
        for (i in buf.indices) {
            val smooth = lp.process(wetBuf[i])
            buf[i] = buf[i] * (1f - wet * 0.45f) + smooth * wet
        }
    }

    /**
     * Normalizes peak cleanly with zero harsh digital fuzz distortion.
     */
    private fun finalizePcm(buf: FloatArray, gain: Float = 0.82f, fadeOutMs: Float = 8f): ShortArray {
        var peak = 0.0001f
        for (x in buf) {
            val a = kotlin.math.abs(x)
            if (a > peak) peak = a
        }
        val scale = (gain / peak).coerceAtMost(gain * 2.2f)
        val fadeSamples = (SAMPLE_RATE * fadeOutMs / 1000f).toInt().coerceAtLeast(32)
        val fadeInSamples = (SAMPLE_RATE * 1.5f / 1000f).toInt().coerceAtLeast(16)
        val out = ShortArray(buf.size)
        for (i in buf.indices) {
            val fin = if (i < fadeInSamples) i.toFloat() / fadeInSamples else 1f
            val fout = if (i > buf.size - fadeSamples) (buf.size - i).toFloat() / fadeSamples else 1f
            val s = tanh((buf[i] * scale).toDouble()).toFloat() * fin * fout
            out[i] = (s * 32000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // ---- UI & Map SFX (Warm tactile wood, leather & parchment — zero harsh beeps) ----

    fun playUiClick() {
        if (isMuted || !canPlayThrottled(lastUiMs, 55L)) return
        playCached("ui_click", 3, volume = 0.28f, panSpread = 0.08f) { synthUiClick(it) }
    }

    private fun synthUiClick(variant: Int): ShortArray {
        val rng = Random(1101 + variant * 73)
        val len = (SAMPLE_RATE * 0.048f).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(4)
        val bp = Biquad().apply { setBandPass(540f + variant * 85f, 2.2f) }
        val lp = Biquad().apply { setLowPass(1750f, 0.72f) }
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val woodTap = sin(2.0 * PI * (190.0 * exp(-t * 58f) + 92.0) * t).toFloat() * exp(-t * 115f) * 0.60f
            val grain = bp.process(pinkNoise(rng, pink)) * exp(-t * 175f) * 0.90f
            buf[i] = lp.process(woodTap + grain)
        }
        return finalizePcm(buf, gain = 0.66f, fadeOutMs = 6f)
    }

    fun playTabSwitch() {
        if (isMuted || !canPlayThrottled(lastUiMs, 65L)) return
        playCached("tab_switch", 2, volume = 0.30f, panSpread = 0.14f) { synthTabSwitch(it) }
    }

    private fun synthTabSwitch(variant: Int): ShortArray {
        val rng = Random(2039 + variant * 41)
        val len = (SAMPLE_RATE * 0.11f).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(4)
        val bp = Biquad().apply { setBandPass(1150f + variant * 140f, 1.15f) }
        val lp = Biquad().apply { setLowPass(2800f, 0.7f) }
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val p = t / 0.11f
            val slideEnv = sin(PI * p).toFloat() * exp(-t * 10f)
            val parchment = bp.process(pinkNoise(rng, pink)) * slideEnv * 0.95f
            val softThumb = sin(2.0 * PI * (135.0 * exp(-t * 28f)) * t).toFloat() * exp(-t * 70f) * 0.18f
            buf[i] = lp.process(parchment + softThumb)
        }
        return finalizePcm(buf, gain = 0.68f, fadeOutMs = 10f)
    }

    fun playMapMarch() {
        if (isMuted || !canPlayThrottled(lastUiMs, 140L)) return
        playCached("map_march", 3, volume = 0.34f, panSpread = 0.22f) { synthMapMarch(it) }
    }

    private fun synthMapMarch(variant: Int): ShortArray {
        val rng = Random(3083 + variant * 97)
        val len = (SAMPLE_RATE * 0.22f).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(4)
        val bpDirt = Biquad().apply { setBandPass(680f + variant * 95f, 1.35f) }
        val lpThud = Biquad().apply { setLowPass(320f, 0.85f) }
        val beats = floatArrayOf(0.0f, 0.092f, 0.145f)
        val weights = floatArrayOf(0.85f, 0.62f, 0.44f)
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val pn = pinkNoise(rng, pink)
            var sum = 0f
            for (b in beats.indices) {
                val dt = t - beats[b]
                if (dt >= 0f && dt < 0.08f) {
                    val dirt = bpDirt.process(pn) * exp(-dt * 72f) * 0.95f
                    val turf = lpThud.process(pn) * exp(-dt * 38f) * 1.15f
                    sum += (dirt + turf) * weights[b]
                }
            }
            buf[i] = sum
        }
        applyWarmAmbience(buf, wet = 0.20f, roomMs = 20, dampingHz = 2200f)
        return finalizePcm(buf, gain = 0.72f, fadeOutMs = 14f)
    }

    // ---- Combat SFX (Natural acoustic steel, oak, leather, turf & brass) ----

    fun playSwordSwing() {
        if (isMuted || !canPlayThrottled(lastSwingMs, 150L)) return
        playCached("sword_swing", 3, volume = 0.34f, panSpread = 0.45f) { synthSwordSwing(it) }
    }

    private fun synthSwordSwing(variant: Int): ShortArray {
        val rng = Random(4001 + variant * 131)
        val dur = 0.19f
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(4)
        val bp = Biquad()
        val hp = Biquad().apply { setHighPass(180f, 0.7f) }
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val p = t / dur
            val sweepHz = 340f + (1520f + variant * 210f) * sin(p * PI).toFloat()
            bp.setBandPass(sweepHz, 1.8f)
            val env = sin(p * PI).toFloat().let { it * it }
            buf[i] = hp.process(bp.process(pinkNoise(rng, pink)) * env * 1.3f)
        }
        return finalizePcm(buf, gain = 0.70f, fadeOutMs = 12f)
    }

    fun playSwordClash() {
        if (isMuted || !canPlayThrottled(lastClashMs, 140L)) return
        playCached("sword_clash", 5, volume = 0.44f, panSpread = 0.65f) { synthSwordClash(it) }
    }

    private fun synthSwordClash(variant: Int): ShortArray {
        val rng = Random(5021 + variant * 197)
        val dur = 0.32f
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val baseFreq = 1120.0 + variant * 145.0
        // Crisp forged-steel natural modal overtones (clean transient, quick natural ring)
        val ratios = doubleArrayOf(1.0, 1.97, 2.83, 4.11)
        val amps = floatArrayOf(0.24f, 0.19f, 0.13f, 0.08f)
        val decays = floatArrayOf(16.0f, 22.0f, 29.0f, 38.0f)
        val hpSpark = Biquad().apply { setHighPass(2100f, 0.75f) }
        val bpScrape = Biquad().apply { setBandPass(3400f + variant * 320f, 1.4f) }
        val lpWarm = Biquad().apply { setLowPass(5800f, 0.707f) }
        val pink = FloatArray(4)

        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            var steel = 0f
            for (k in ratios.indices) {
                val f = baseFreq * ratios[k]
                steel += sin(2.0 * PI * f * t).toFloat() * amps[k] * exp(-t * decays[k])
            }
            val n = pinkNoise(rng, pink)
            val click = hpSpark.process(n) * exp(-t * 145f) * 1.45f
            val scrape = bpScrape.process(n) * exp(-t * 36f) * 0.72f
            buf[i] = lpWarm.process(steel + click + scrape)
        }
        applyWarmAmbience(buf, wet = 0.24f, roomMs = 24, dampingHz = 3600f)
        return finalizePcm(buf, gain = 0.78f, fadeOutMs = 18f)
    }

    fun playHeavyBash() {
        if (isMuted || !canPlayThrottled(lastBashMs, 180L)) return
        playCached("heavy_bash", 3, volume = 0.50f, panSpread = 0.50f) { synthHeavyBash(it) }
    }

    private fun synthHeavyBash(variant: Int): ShortArray {
        val rng = Random(6073 + variant * 149)
        val dur = 0.34f
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(4)
        val lpBody = Biquad().apply { setLowPass(240f + variant * 30f, 0.9f) }
        val bpArmor = Biquad().apply { setBandPass(920f + variant * 150f, 1.2f) }
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val n = pinkNoise(rng, pink)
            val sub = sin(2.0 * PI * (92.0 * exp(-t * 12f) + 46.0) * t).toFloat() * exp(-t * 14f) * 0.72f
            val leather = lpBody.process(n) * exp(-t * 13f) * 1.35f
            val crunch = bpArmor.process(n) * exp(-t * 32f) * 0.85f
            buf[i] = sub + leather + crunch
        }
        applyWarmAmbience(buf, wet = 0.26f, roomMs = 28, dampingHz = 2200f)
        return finalizePcm(buf, gain = 0.82f, fadeOutMs = 20f)
    }

    fun playCavalryCharge() {
        if (isMuted || !canPlayThrottled(lastChargeMs, 520L)) return
        playCached("cavalry_charge", 2, volume = 0.48f, panSpread = 0.55f) { synthCavalryCharge(it) }
    }

    private fun synthCavalryCharge(variant: Int): ShortArray {
        val rng = Random(7013 + variant * 211)
        val dur = 0.78f
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(4)
        val lpTurf = Biquad().apply { setLowPass(220f, 0.9f) }
        val bpDirt = Biquad().apply { setBandPass(640f, 1.5f) }
        val hoofTimes = floatArrayOf(0.00f, 0.11f, 0.20f, 0.36f, 0.47f, 0.56f, 0.06f, 0.16f, 0.29f, 0.42f, 0.52f, 0.64f)
        val hoofWeights = floatArrayOf(0.95f, 0.72f, 0.88f, 0.92f, 0.74f, 0.84f, 0.48f, 0.42f, 0.50f, 0.46f, 0.44f, 0.36f)
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val n = pinkNoise(rng, pink)
            var sum = 0f
            for (h in hoofTimes.indices) {
                val dt = t - hoofTimes[h]
                if (dt >= 0f && dt < 0.095f) {
                    val dirtSnap = bpDirt.process(n) * exp(-dt * 74f) * 0.78f
                    val turfThud = lpTurf.process(n) * exp(-dt * 42f) * 1.15f
                    sum += (turfThud + dirtSnap) * hoofWeights[h]
                }
            }
            val env = sin(PI * (t / dur)).toFloat().coerceAtLeast(0f)
            buf[i] = sum * 0.75f + lpTurf.process(n) * 0.42f * env
        }
        applyWarmAmbience(buf, wet = 0.24f, roomMs = 30, dampingHz = 1900f)
        return finalizePcm(buf, gain = 0.80f, fadeOutMs = 28f)
    }

    fun playDeathToll() {
        if (isMuted || !canPlayThrottled(lastDeathMs, 260L)) return
        playCached("death_toll", 3, volume = 0.34f, panSpread = 0.60f) { synthDeathFall(it) }
    }

    private fun synthDeathFall(variant: Int): ShortArray {
        val rng = Random(8009 + variant * 89)
        val dur = 0.30f
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(4)
        val lp = Biquad().apply { setLowPass(260f + variant * 40f, 0.9f) }
        val bpArmor = Biquad().apply { setBandPass(760f + variant * 110f, 1.5f) }
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val n = pinkNoise(rng, pink)
            val thud = lp.process(n) * exp(-t * 14f) * 1.35f
            val dt2 = (t - 0.045f).coerceAtLeast(0f)
            val mail = if (t >= 0.045f) bpArmor.process(n) * exp(-dt2 * 28f) * 0.48f else 0f
            buf[i] = thud + mail
        }
        applyWarmAmbience(buf, wet = 0.22f, roomMs = 24, dampingHz = 1800f)
        return finalizePcm(buf, gain = 0.72f, fadeOutMs = 18f)
    }

    fun playShieldBlock() {
        if (isMuted || !canPlayThrottled(lastBlockMs, 140L)) return
        playCached("shield_block", 4, volume = 0.46f, panSpread = 0.55f) { synthShieldBlock(it) }
    }

    private fun synthShieldBlock(variant: Int): ShortArray {
        val rng = Random(9011 + variant * 157)
        val dur = 0.22f
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(4)
        val bpWood = Biquad().apply { setBandPass(260f + variant * 35f, 2.0f) }
        val lpThump = Biquad().apply { setLowPass(520f, 0.85f) }
        val bpBoss = Biquad().apply { setBandPass(1650f + variant * 180f, 2.1f) }
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val n = pinkNoise(rng, pink)
            val plank = sin(2.0 * PI * (148.0 * exp(-t * 18f) + 72.0) * t).toFloat() * exp(-t * 28f) * 0.68f
            val oak = bpWood.process(n) * exp(-t * 36f) * 1.2f
            val boss = bpBoss.process(n) * exp(-t * 88f) * 0.55f
            buf[i] = lpThump.process(plank + oak) + boss
        }
        applyWarmAmbience(buf, wet = 0.20f, roomMs = 22, dampingHz = 2400f)
        return finalizePcm(buf, gain = 0.78f, fadeOutMs = 16f)
    }

    fun playArrowShoot() {
        if (isMuted || !canPlayThrottled(lastArrowMs, 160L)) return
        playCached("arrow_shoot", 4, volume = 0.40f, panSpread = 0.70f) { synthArrowShoot(it) }
    }

    private fun synthArrowShoot(variant: Int): ShortArray {
        val rng = Random(10007 + variant * 163)
        val dur = 0.24f
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(4)
        val bpWhistle = Biquad()
        val lpStr = Biquad().apply { setLowPass(1400f, 0.7f) }
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val n = pinkNoise(rng, pink)
            // Warm wooden bowstring pluck
            val strFreq = (195.0 + variant * 20.0) * (1.0 + 0.22 * exp(-t * 34f))
            val twang = (sin(2.0 * PI * strFreq * t).toFloat() * 0.60f +
                sin(2.0 * PI * strFreq * 2.01 * t).toFloat() * 0.22f) * exp(-t * 24f)
            // Feathered shaft air zip sweeping gently downward
            val wFreq = (2400f + variant * 260f) - t * 5200f
            bpWhistle.setBandPass(wFreq.coerceAtLeast(850f), 2.8f)
            val shaftEnv = exp(-((t - 0.065f) * (t - 0.065f)) / 0.0046f)
            val zip = bpWhistle.process(n) * shaftEnv * 1.15f
            buf[i] = lpStr.process(twang) * 0.75f + zip
        }
        return finalizePcm(buf, gain = 0.74f, fadeOutMs = 14f)
    }

    fun playWarHorn() {
        if (isMuted || !canPlayThrottled(lastHornMs, 420L)) return
        playCached("war_horn", 2, volume = 0.52f, panSpread = 0.12f) { synthWarHorn(it) }
    }

    /** Warm distant medieval brass horn — smooth band-limited harmonics, zero buzzy saw wave! */
    private fun synthWarHorn(variant: Int): ShortArray {
        val rng = Random(11057 + variant * 223)
        val dur = 1.65f
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(4)
        val lp = Biquad()
        val bpBreath = Biquad().apply { setBandPass(560f, 1.4f) }
        val baseF = if (variant == 0) 146.83 else 130.81 // Noble D3 / C3 horn
        var phase1 = 0.0
        var phase2 = 0.0
        val harmAmps = floatArrayOf(0.56f, 0.28f, 0.16f, 0.08f, 0.04f)

        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val atk = (1f - exp(-t * 6.5f))
            val rel = if (t < 0.85f) 1f else exp(-(t - 0.85f) * 2.4f)
            val env = atk * rel
            val vibrato = 1.0 + 0.005 * sin(2.0 * PI * 4.5 * t) * (1.0 - exp(-t * 3.0))
            val scoop = 1.0 - 0.022 * exp(-t * 9.0)
            phase1 += (baseF * scoop * vibrato) / SAMPLE_RATE
            phase2 += (baseF * 1.498 * scoop * vibrato) / SAMPLE_RATE // Warm natural fifth harmony entering gently
            var horn = 0f
            for (h in harmAmps.indices) {
                val n = h + 1
                horn += sin(2.0 * PI * phase1 * n).toFloat() * harmAmps[h]
                if (t > 0.18f) {
                    val fifthMix = ((t - 0.18f) / 0.35f).coerceIn(0f, 1f) * 0.32f
                    horn += sin(2.0 * PI * phase2 * n).toFloat() * harmAmps[h] * fifthMix
                }
            }
            val breath = bpBreath.process(pinkNoise(rng, pink)) * (0.09f + 0.08f * (1f - atk))
            lp.setLowPass(420f + env * 680f, 0.85f)
            buf[i] = lp.process(horn + breath) * env
        }
        applyWarmAmbience(buf, wet = 0.42f, roomMs = 46, dampingHz = 1850f)
        return finalizePcm(buf, gain = 0.78f, fadeOutMs = 120f)
    }

    fun playCoins() {
        if (isMuted || !canPlayThrottled(lastUiMs, 80L)) return
        playCached("coins", 2, volume = 0.34f, panSpread = 0.16f) { synthCoins(it) }
    }

    private fun synthCoins(variant: Int): ShortArray {
        val dur = 0.30f
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val lp = Biquad().apply { setLowPass(5400f, 0.7f) }
        val times = floatArrayOf(0.0f, 0.052f, 0.11f)
        val freqs = doubleArrayOf(2860.0 + variant * 140.0, 3420.0, 2620.0)
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            var s = 0f
            for (k in times.indices) {
                val dt = t - times[k]
                if (dt >= 0f) {
                    val f = freqs[k]
                    val clink = (sin(2.0 * PI * f * dt).toFloat() * 0.50f +
                        sin(2.0 * PI * f * 1.62 * dt).toFloat() * 0.25f) * exp(-dt * 36f)
                    s += clink * (0.68f + 0.08f * k)
                }
            }
            buf[i] = lp.process(s * 0.5f)
        }
        applyWarmAmbience(buf, wet = 0.16f, roomMs = 18, dampingHz = 3800f)
        return finalizePcm(buf, gain = 0.68f, fadeOutMs = 18f)
    }

    fun playOrderDrum() {
        if (isMuted || !canPlayThrottled(lastDrumMs, 180L)) return
        playCached("order_drum", 3, volume = 0.48f, panSpread = 0.18f) { synthOrderDrum(it) }
    }

    private fun synthOrderDrum(variant: Int): ShortArray {
        val rng = Random(12011 + variant * 101)
        val dur = 0.48f
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(4)
        val lpSkin = Biquad().apply { setLowPass(260f, 1.0f) }
        val bpRim = Biquad().apply { setBandPass(480f + variant * 55f, 1.8f) }
        val beats = floatArrayOf(0f, 0.125f)
        val amps = floatArrayOf(1.0f, 0.72f)
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val n = pinkNoise(rng, pink)
            var sum = 0f
            for (b in beats.indices) {
                val dt = t - beats[b]
                if (dt >= 0f) {
                    val f = (84.0 + variant * 6.0) * (1.0 + 0.48 * exp(-dt * 26f))
                    val membrane = sin(2.0 * PI * f * dt).toFloat() * exp(-dt * 10.5f) * 0.85f
                    val felt = lpSkin.process(n) * exp(-dt * 36f) * 0.88f
                    val shell = bpRim.process(n) * exp(-dt * 68f) * 0.36f
                    sum += (membrane + felt + shell) * amps[b]
                }
            }
            buf[i] = sum * 0.78f
        }
        applyWarmAmbience(buf, wet = 0.32f, roomMs = 34, dampingHz = 1600f)
        return finalizePcm(buf, gain = 0.80f, fadeOutMs = 28f)
    }

    // ---- RPG & Profession SFX ----

    fun playLevelUp() {
        if (isMuted) return
        playCached("level_up", 1, volume = 0.52f, panSpread = 0.0f) { synthBrassCadence(major = true, dur = 1.15f) }
    }

    fun playForgeHammer() {
        if (isMuted) return
        playCached("forge_hammer", 2, volume = 0.46f, panSpread = 0.18f) { synthForgeHammer(it) }
    }

    private fun synthForgeHammer(variant: Int): ShortArray {
        val rng = Random(13007 + variant * 71)
        val dur = 0.58f
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(4)
        val f0 = 860.0 + variant * 60.0
        val ratios = doubleArrayOf(1.0, 2.38, 3.62, 5.14)
        val amps = floatArrayOf(0.28f, 0.20f, 0.12f, 0.06f)
        val dec = floatArrayOf(6.8f, 9.2f, 13.5f, 18.0f)
        val lp = Biquad().apply { setLowPass(340f, 0.9f) }
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            var anvil = 0f
            for (k in ratios.indices) {
                anvil += sin(2.0 * PI * f0 * ratios[k] * t).toFloat() * amps[k] * exp(-t * dec[k])
            }
            val thud = lp.process(pinkNoise(rng, pink)) * exp(-t * 36f) * 0.72f
            buf[i] = anvil + thud
        }
        applyWarmAmbience(buf, wet = 0.34f, roomMs = 34, dampingHz = 2800f)
        return finalizePcm(buf, gain = 0.76f, fadeOutMs = 30f)
    }

    fun playAlePour() {
        if (isMuted) return
        playCached("ale_pour", 2, volume = 0.34f, panSpread = 0.15f) { synthAlePour(it) }
    }

    private fun synthAlePour(variant: Int): ShortArray {
        val rng = Random(14011 + variant * 53)
        val dur = 0.36f
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(4)
        val bp = Biquad()
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val env = sin(PI * (t / dur)).toFloat()
            val bubbleFreq = 380f + 380f * (t / dur) + 140f * sin(t * 44f)
            bp.setBandPass(bubbleFreq, 3.2f)
            buf[i] = bp.process(pinkNoise(rng, pink)) * env * 1.25f
        }
        return finalizePcm(buf, gain = 0.72f, fadeOutMs = 20f)
    }

    fun playHarvest() {
        if (isMuted) return
        playCached("harvest", 2, volume = 0.36f, panSpread = 0.25f) { synthHarvest(it) }
    }

    private fun synthHarvest(variant: Int): ShortArray {
        val rng = Random(15013 + variant * 43)
        val dur = 0.18f
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val bp = Biquad().apply { setBandPass(1650f + variant * 240f, 1.5f) }
        val pink = FloatArray(4)
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            buf[i] = bp.process(pinkNoise(rng, pink)) * exp(-t * 16f) * 1.05f
        }
        return finalizePcm(buf, gain = 0.68f, fadeOutMs = 12f)
    }

    fun playMarriageBells() {
        if (isMuted) return
        playCached("marriage_bells", 1, volume = 0.50f, panSpread = 0.0f) { synthBronzeBells() }
    }

    private fun synthBronzeBells(): ShortArray {
        val dur = 1.65f
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val hits = floatArrayOf(0.0f, 0.30f, 0.62f, 0.92f)
        val freqs = doubleArrayOf(392.0, 493.88, 587.33, 783.99)
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            var s = 0f
            for (k in hits.indices) {
                val dt = t - hits[k]
                if (dt >= 0f) {
                    val f = freqs[k]
                    val bell = sin(2.0 * PI * f * 0.5 * dt).toFloat() * 0.22f +
                        sin(2.0 * PI * f * dt).toFloat() * 0.38f +
                        sin(2.0 * PI * f * 1.2 * dt).toFloat() * 0.16f +
                        sin(2.0 * PI * f * 2.0 * dt).toFloat() * 0.18f
                    s += bell * exp(-dt * 2.4f)
                }
            }
            buf[i] = s * 0.52f
        }
        applyWarmAmbience(buf, wet = 0.44f, roomMs = 50, dampingHz = 2600f)
        return finalizePcm(buf, gain = 0.78f, fadeOutMs = 120f)
    }

    fun playVictoryFanfare() {
        if (isMuted) return
        playCached("victory_fanfare", 1, volume = 0.58f, panSpread = 0.0f) { synthBrassCadence(major = true, dur = 1.65f) }
    }

    fun playDefeatToll() {
        if (isMuted) return
        playCached("defeat_toll", 1, volume = 0.54f, panSpread = 0.0f) { synthBrassCadence(major = false, dur = 1.75f) }
    }

    /** Regal band-limited French horn ensemble chord — zero harsh sawtooth buzzing! */
    private fun synthBrassCadence(major: Boolean, dur: Float): ShortArray {
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val lp = Biquad()
        val freqs = if (major) {
            doubleArrayOf(146.83, 220.00, 293.66, 369.99) // Warm D-A-D-F# horn fanfare
        } else {
            doubleArrayOf(110.00, 130.81, 164.81, 220.00) // Solemn Am brass cadence
        }
        val harmAmps = floatArrayOf(0.58f, 0.26f, 0.14f, 0.06f)
        val phases = DoubleArray(freqs.size)

        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val env = (1f - exp(-t * 5.2f)) * exp(-((t - dur * 0.36f).coerceAtLeast(0f)) * 2.2f)
            var s = 0f
            for (k in freqs.indices) {
                val delay = k * (if (major) 0.09f else 0.18f)
                if (t >= delay) {
                    val lt = t - delay
                    val vib = 1.0 + 0.004 * sin(2.0 * PI * 4.4 * lt)
                    phases[k] += (freqs[k] * vib) / SAMPLE_RATE
                    var voice = 0f
                    for (h in harmAmps.indices) {
                        voice += sin(2.0 * PI * phases[k] * (h + 1)).toFloat() * harmAmps[h]
                    }
                    s += voice * (1f - exp(-lt * 8f))
                }
            }
            lp.setLowPass(340f + env * (if (major) 980f else 560f), 0.9f)
            buf[i] = lp.process(s / freqs.size) * env
        }
        applyWarmAmbience(buf, wet = 0.45f, roomMs = 52, dampingHz = 2100f)
        return finalizePcm(buf, gain = 0.80f, fadeOutMs = 140f)
    }

    // ---- 44.1 kHz Stereo Software-Mixed Low-Latency Playback ----

    private fun clearAllVoices() {
        synchronized(voiceLock) {
            for (v in voices) {
                v.active = false
                v.samples = null
                v.pos = 0
            }
            hasPendingVoices = false
            voiceLock.notifyAll()
        }
    }

    private fun ensureMixerStarted() {
        if (mixerRunning) return
        synchronized(voiceLock) {
            if (mixerRunning) return
            val now = System.currentTimeMillis()
            if (now - lastAudioInitFailMs < 4000L) return
            mixerRunning = true
            mixerThread = Thread({ runMixerLoop() }, "ironcrown-sfx-mixer").apply {
                isDaemon = true
                priority = Thread.NORM_PRIORITY + 2
                start()
            }
        }
    }

    private fun runMixerLoop() {
        var track: AudioTrack? = null
        val mixL = FloatArray(MIX_CHUNK_FRAMES)
        val mixR = FloatArray(MIX_CHUNK_FRAMES)
        val outStereo = ShortArray(MIX_CHUNK_FRAMES * 2)
        try {
            val minBufBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBufBytes <= 0) {
                lastAudioInitFailMs = System.currentTimeMillis()
                return
            }
            val bufBytes = maxOf(minBufBytes, MIX_CHUNK_FRAMES * 4 * 4)
            val built = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            if (built.state != AudioTrack.STATE_INITIALIZED) {
                try {
                    built.release()
                } catch (_: Throwable) {
                }
                lastAudioInitFailMs = System.currentTimeMillis()
                return
            }
            track = built
            var isPlaying = false
            var idleChunks = 0

            while (mixerRunning) {
                if (isMuted || isAppBackgrounded) {
                    if (isPlaying) {
                        try {
                            track.pause()
                            track.flush()
                        } catch (_: Throwable) {
                        }
                        isPlaying = false
                    }
                    synchronized(voiceLock) {
                        if (mixerRunning && (isMuted || isAppBackgrounded)) {
                            try {
                                voiceLock.wait()
                            } catch (_: InterruptedException) {
                                return
                            }
                        }
                    }
                    continue
                }

                var anyActive = false
                for (i in 0 until MIX_CHUNK_FRAMES) {
                    mixL[i] = 0f
                    mixR[i] = 0f
                }

                synchronized(voiceLock) {
                    for (v in voices) {
                        if (!v.active) continue
                        val s = v.samples
                        if (s == null || v.pos >= s.size) {
                            v.active = false
                            v.samples = null
                            continue
                        }
                        anyActive = true
                        val count = min(MIX_CHUNK_FRAMES, s.size - v.pos)
                        val gl = v.gainL
                        val gr = v.gainR
                        var p = v.pos
                        for (i in 0 until count) {
                            val sample = s[p] / 32767f
                            mixL[i] += sample * gl
                            mixR[i] += sample * gr
                            p++
                        }
                        v.pos = p
                        if (p >= s.size) {
                            v.active = false
                            v.samples = null
                        }
                    }
                    hasPendingVoices = anyActive
                }

                if (!anyActive) {
                    idleChunks++
                    if (isPlaying && idleChunks >= 8) {
                        try {
                            track.pause()
                            track.flush()
                        } catch (_: Throwable) {
                        }
                        isPlaying = false
                    }
                    synchronized(voiceLock) {
                        if (mixerRunning && !hasPendingVoices) {
                            try {
                                if (isPlaying) voiceLock.wait(20L) else voiceLock.wait()
                            } catch (_: InterruptedException) {
                                return
                            }
                        }
                    }
                    continue
                }

                idleChunks = 0
                for (i in 0 until MIX_CHUNK_FRAMES) {
                    val l = tanh((mixL[i] * 0.90f).toDouble()).toFloat()
                    val r = tanh((mixR[i] * 0.90f).toDouble()).toFloat()
                    val idx = i * 2
                    outStereo[idx] = (l * 32000f).toInt().coerceIn(-32767, 32767).toShort()
                    outStereo[idx + 1] = (r * 32000f).toInt().coerceIn(-32767, 32767).toShort()
                }
                if (!isPlaying) {
                    track.play()
                    isPlaying = true
                }
                val written = track.write(outStereo, 0, outStereo.size)
                if (written < 0) {
                    lastAudioInitFailMs = System.currentTimeMillis()
                    break
                }
            }
        } catch (_: Throwable) {
            lastAudioInitFailMs = System.currentTimeMillis()
        } finally {
            mixerRunning = false
            try {
                track?.stop()
                track?.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun enqueueVoice(samples: ShortArray, volume: Float, panSpread: Float) {
        if (isMuted || isAppBackgrounded || samples.isEmpty()) return
        ensureMixerStarted()
        val gain = volume.coerceIn(0f, 1f)
        // Constant-power gentle stereo panning so clashes spread naturally across headphones/speakers
        val pan = ((Random.nextFloat() * 2f - 1f) * panSpread.coerceIn(0f, 0.85f))
        val angle = (pan + 1f) * (PI.toFloat() * 0.25f)
        val gainL = gain * cos(angle) * 1.15f
        val gainR = gain * sin(angle) * 1.15f
        synchronized(voiceLock) {
            var chosen = voices[0]
            var bestScore = -1f
            for (v in voices) {
                if (!v.active) {
                    chosen = v
                    break
                }
                val s = v.samples
                val progress = if (s != null && s.isNotEmpty()) v.pos.toFloat() / s.size else 1f
                if (progress > bestScore) {
                    bestScore = progress
                    chosen = v
                }
            }
            chosen.samples = samples
            chosen.pos = 0
            chosen.gainL = gainL
            chosen.gainR = gainR
            chosen.active = true
            hasPendingVoices = true
            voiceLock.notifyAll()
        }
    }

    private fun playCached(
        key: String,
        variants: Int,
        volume: Float,
        panSpread: Float = 0.2f,
        builder: (Int) -> ShortArray
    ) {
        if (isMuted || isAppBackgrounded) return
        val cached = pcmCache[key]
        if (cached != null) {
            enqueueVoice(cached[Random.nextInt(cached.size)], volume, panSpread)
            return
        }
        sfxExecutor.execute {
            if (isMuted || isAppBackgrounded) return@execute
            try {
                val pool = getOrBuildVariants(key, variants, builder)
                enqueueVoice(pool[Random.nextInt(pool.size)], volume, panSpread)
            } catch (_: Throwable) {
            }
        }
    }
}
