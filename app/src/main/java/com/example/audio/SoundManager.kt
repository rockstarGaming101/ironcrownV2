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
 * Gritty, layered physical-modeling medieval audio engine.
 * Replaces simple sine beeps with filtered noise bursts, inharmonic steel partials,
 * resonant brass warhorns with echo tails, leather/wood impacts, gravel hooves,
 * bowstring twang + shaft whistle, soft saturation limiting, and cached variant pools.
 */
object SoundManager {

    private const val SAMPLE_RATE = 22050
    private const val MAX_VOICES = 12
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
        var gain: Float = 1f,
        var active: Boolean = false
    )

    private val voiceLock = Object()
    private val voices = Array(MAX_VOICES) { ActiveVoice() }
    @Volatile private var mixerRunning = false
    @Volatile private var hasPendingVoices = false
    private var mixerThread: Thread? = null
    private var lastAudioInitFailMs = 0L
    @Volatile private var musicFadeGeneration = 0L

    // Cached synthesized PCM variants so combat sounds visceral with zero CPU spike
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
            // Defer heavy PCM synthesis slightly so Frame 1 renders immediately without CPU contention
            sfxExecutor.execute {
                try {
                    Thread.sleep(1600L)
                } catch (_: InterruptedException) {
                    return@execute
                }
                prewarmSfxCache()
            }
        }
        if (needsStart && !isMuted && !isAppBackgrounded && desiredMode != MusicMode.NONE) {
            ensureMusicRunning()
        }
    }

    private fun prewarmSfxCache() {
        try {
            getOrBuildVariants("ui_click", 2) { v -> synthUiClick(v) }
            getOrBuildVariants("sword_clash", 4) { v -> synthSwordClash(v) }
            getOrBuildVariants("shield_block", 3) { v -> synthShieldBlock(v) }
            getOrBuildVariants("sword_swing", 3) { v -> synthSwordSwing(v) }
            getOrBuildVariants("arrow_shoot", 3) { v -> synthArrowShoot(v) }
            getOrBuildVariants("heavy_bash", 3) { v -> synthHeavyBash(v) }
            getOrBuildVariants("order_drum", 2) { v -> synthOrderDrum(v) }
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
        MusicMode.BATTLE -> 0.42f
        MusicMode.SETTLEMENT -> 0.40f
        MusicMode.TITLE -> 0.48f
        MusicMode.CAMPAIGN -> 0.46f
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
                    player.setVolume(targetVol * 0.15f, targetVol * 0.15f)
                    player.start()
                    mediaPlayer = player
                    activeResId = targetRes
                    // Gentle 700ms fade-in for seamless medieval track transitions
                    musicFadeExecutor.execute {
                        val steps = 7
                        for (s in 1..steps) {
                            try {
                                Thread.sleep(100L)
                            } catch (_: InterruptedException) {
                                return@execute
                            }
                            if (musicFadeGeneration != gen || isMuted || isAppBackgrounded) return@execute
                            val frac = 0.15f + 0.85f * (s.toFloat() / steps)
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

    // ---- DSP Primitives ----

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
            val w0 = (2.0 * PI * freqHz.coerceIn(40f, SAMPLE_RATE * 0.45f) / SAMPLE_RATE)
            val cosW = cos(w0).toFloat()
            val alpha = (sin(w0) / (2.0 * q.coerceAtLeast(0.1f))).toFloat()
            val a0 = 1f + alpha
            b0 = ((1f - cosW) * 0.5f) / a0
            b1 = (1f - cosW) / a0
            b2 = ((1f - cosW) * 0.5f) / a0
            a1 = (-2f * cosW) / a0
            a2 = (1f - alpha) / a0
        }

        fun setBandPass(freqHz: Float, q: Float) {
            val w0 = (2.0 * PI * freqHz.coerceIn(50f, SAMPLE_RATE * 0.45f) / SAMPLE_RATE)
            val cosW = cos(w0).toFloat()
            val alpha = (sin(w0) / (2.0 * q.coerceAtLeast(0.1f))).toFloat()
            val a0 = 1f + alpha
            b0 = alpha / a0
            b1 = 0f
            b2 = -alpha / a0
            a1 = (-2f * cosW) / a0
            a2 = (1f - alpha) / a0
        }

        fun setHighPass(freqHz: Float, q: Float) {
            val w0 = (2.0 * PI * freqHz.coerceIn(40f, SAMPLE_RATE * 0.45f) / SAMPLE_RATE)
            val cosW = cos(w0).toFloat()
            val alpha = (sin(w0) / (2.0 * q.coerceAtLeast(0.1f))).toFloat()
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
        state[0] = 0.99765f * state[0] + white * 0.0990460f
        state[1] = 0.96300f * state[1] + white * 0.2965164f
        state[2] = 0.57000f * state[2] + white * 1.0526913f
        val out = state[0] + state[1] + state[2] + white * 0.1848f
        return (out * 0.28f).coerceIn(-1f, 1f)
    }

    private fun applyShortReverb(buf: FloatArray, wet: Float, delayMs: Int = 46, feedback: Float = 0.34f) {
        val d1 = (SAMPLE_RATE * delayMs / 1000).coerceIn(32, buf.size / 2)
        val d2 = (d1 * 1.47f).toInt().coerceIn(32, buf.size / 2)
        val d3 = (d1 * 2.13f).toInt().coerceIn(32, buf.size - 1)
        val comb1 = FloatArray(buf.size)
        val comb2 = FloatArray(buf.size)
        val comb3 = FloatArray(buf.size)
        for (i in buf.indices) {
            val s1 = if (i >= d1) comb1[i - d1] * feedback else 0f
            val s2 = if (i >= d2) comb2[i - d2] * (feedback * 0.85f) else 0f
            val s3 = if (i >= d3) comb3[i - d3] * (feedback * 0.72f) else 0f
            comb1[i] = buf[i] + s1
            comb2[i] = buf[i] + s2
            comb3[i] = buf[i] + s3
            buf[i] = buf[i] * (1f - wet) + ((s1 + s2 + s3) * 0.45f) * wet
        }
    }

    private fun finalizePcm(buf: FloatArray, drive: Float = 1.35f, gain: Float = 0.90f): ShortArray {
        val out = ShortArray(buf.size)
        val norm = tanh(drive.toDouble()).toFloat().coerceAtLeast(0.1f)
        for (i in buf.indices) {
            // Warm analog-style soft clipping keeps medieval clashes thick without harsh digital clipping
            val shaped = tanh((buf[i] * drive).toDouble()).toFloat() / norm
            // Gentle 2ms micro fade-out to avoid click artifacts
            val tailFade = if (i > buf.size - 48) (buf.size - i) / 48f else 1f
            out[i] = (shaped * gain * tailFade * 31500f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // ---- UI & Map SFX (Crisp wood/parchment/iron taps, never electronic beeps) ----

    fun playUiClick() {
        if (isMuted || !canPlayThrottled(lastUiMs, 42L)) return
        playCached("ui_click", 2, volume = 0.62f) { synthUiClick(it) }
    }

    private fun synthUiClick(variant: Int): ShortArray {
        val rng = Random(1101 + variant * 73)
        val len = (SAMPLE_RATE * 0.055f).toInt()
        val buf = FloatArray(len)
        val bp = Biquad().apply { setBandPass(if (variant == 0) 920f else 1040f, 3.2f) }
        val lp = Biquad().apply { setLowPass(2400f, 0.9f) }
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val knock = sin(2.0 * PI * (240.0 * exp(-t * 48f)) * t).toFloat() * exp(-t * 95f) * 0.45f
            val latchNoise = bp.process(rng.nextFloat() * 2f - 1f) * exp(-t * 140f) * 0.85f
            val ring = sin(2.0 * PI * (1820.0 + variant * 90.0) * t).toFloat() * exp(-t * 130f) * 0.14f
            buf[i] = lp.process(knock + latchNoise + ring)
        }
        return finalizePcm(buf, drive = 1.15f, gain = 0.62f)
    }

    fun playTabSwitch() {
        if (isMuted) return
        playCached("tab_switch", 2, volume = 0.64f) { synthTabSwitch(it) }
    }

    private fun synthTabSwitch(variant: Int): ShortArray {
        val rng = Random(2039 + variant * 41)
        val len = (SAMPLE_RATE * 0.105f).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(3)
        val bp = Biquad().apply { setBandPass(1650f + variant * 180f, 1.4f) }
        val lp = Biquad().apply { setLowPass(3200f, 0.8f) }
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val slideEnv = sin(PI * (t / 0.105f)).toFloat() * exp(-t * 14f)
            val parchment = bp.process(pinkNoise(rng, pink)) * slideEnv * 0.82f
            val clasp = sin(2.0 * PI * (215.0 * exp(-t * 25f)) * t).toFloat() * exp(-t * 58f) * 0.34f
            buf[i] = lp.process(parchment + clasp)
        }
        return finalizePcm(buf, drive = 1.1f, gain = 0.65f)
    }

    fun playMapMarch() {
        if (isMuted) return
        playCached("map_march", 2, volume = 0.72f) { synthMapMarch(it) }
    }

    private fun synthMapMarch(variant: Int): ShortArray {
        val rng = Random(3083 + variant * 97)
        val len = (SAMPLE_RATE * 0.19f).toInt()
        val buf = FloatArray(len)
        val bp = Biquad().apply { setBandPass(420f + variant * 60f, 1.6f) }
        val lp = Biquad().apply { setLowPass(1600f, 0.9f) }
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val step1 = exp(-t * 42f) * (sin(2.0 * PI * (128.0 * exp(-t * 14f)) * t).toFloat() * 0.70f + bp.process(rng.nextFloat() * 2f - 1f) * 0.55f)
            val t2 = (t - 0.085f).coerceAtLeast(0f)
            val step2 = if (t >= 0.085f) {
                exp(-t2 * 45f) * (sin(2.0 * PI * (112.0 * exp(-t2 * 16f)) * t2).toFloat() * 0.60f + bp.process(rng.nextFloat() * 2f - 1f) * 0.45f)
            } else 0f
            buf[i] = lp.process(step1 + step2)
        }
        applyShortReverb(buf, wet = 0.18f, delayMs = 34, feedback = 0.25f)
        return finalizePcm(buf, drive = 1.25f, gain = 0.76f)
    }

    // ---- Combat SFX (Layered physical synthesis, throttled for large battles) ----

    fun playSwordSwing() {
        if (isMuted || !canPlayThrottled(lastSwingMs, 95L)) return
        playCached("sword_swing", 3, volume = 0.75f) { synthSwordSwing(it) }
    }

    private fun synthSwordSwing(variant: Int): ShortArray {
        val rng = Random(4001 + variant * 131)
        val len = (SAMPLE_RATE * 0.17f).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(3)
        val bp = Biquad()
        val hp = Biquad().apply { setHighPass(220f, 0.8f) }
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val p = t / 0.17f
            // Sweeping bandpass models steel blade slicing air
            val sweepHz = 360f + (1850f + variant * 240f) * sin(p * PI).toFloat()
            if ((i and 7) == 0) bp.setBandPass(sweepHz, 2.3f)
            val env = (sin(p * PI).toFloat()).let { it * it } * (0.85f + 0.15f * exp(-t * 8f))
            val air = bp.process(pinkNoise(rng, pink)) * 1.45f
            val whistle = sin(2.0 * PI * (680.0 + variant * 85.0 - p * 310.0) * t).toFloat() * 0.08f
            buf[i] = hp.process((air + whistle) * env)
        }
        return finalizePcm(buf, drive = 1.2f, gain = 0.74f)
    }

    fun playSwordClash() {
        if (isMuted || !canPlayThrottled(lastClashMs, 85L)) return
        playCached("sword_clash", 4, volume = 0.88f) { synthSwordClash(it) }
    }

    private fun synthSwordClash(variant: Int): ShortArray {
        val rng = Random(5021 + variant * 197)
        val len = (SAMPLE_RATE * 0.34f).toInt()
        val buf = FloatArray(len)
        val baseFreq = 610.0 + variant * 95.0
        // Inharmonic steel blade modal ratios (authentic sword ring, not pure musical sine)
        val ratios = doubleArrayOf(1.0, 2.31, 3.84, 5.19, 6.72)
        val amps = floatArrayOf(0.32f, 0.28f, 0.22f, 0.16f, 0.10f)
        val decays = floatArrayOf(11.5f, 15.0f, 19.5f, 26.0f, 34.0f)
        val bpScrape = Biquad().apply { setBandPass(3100f + variant * 420f, 1.9f) }
        val hpTransient = Biquad().apply { setHighPass(1400f, 0.9f) }

        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            var metal = 0f
            val fmMod = sin(2.0 * PI * (baseFreq * 1.47) * t).toFloat() * exp(-t * 36f) * 0.85f
            for (k in ratios.indices) {
                val freq = baseFreq * ratios[k]
                val beating = 1f + 0.008f * sin(2.0 * PI * (11.0 + k * 7.0) * t).toFloat()
                metal += sin(2.0 * PI * freq * beating * t + fmMod).toFloat() * amps[k] * exp(-t * decays[k])
            }
            // Crisp initial white-noise impact transient + steel scrape tail
            val rawNoise = rng.nextFloat() * 2f - 1f
            val impact = hpTransient.process(rawNoise) * exp(-t * 115f) * 1.35f
            val scrape = bpScrape.process(rawNoise) * exp(-t * 32f) * 0.65f
            val hiltThud = sin(2.0 * PI * (185.0 * exp(-t * 18f)) * t).toFloat() * exp(-t * 44f) * 0.36f
            buf[i] = metal + impact + scrape + hiltThud
        }
        applyShortReverb(buf, wet = 0.22f, delayMs = 38, feedback = 0.30f)
        return finalizePcm(buf, drive = 1.55f, gain = 0.88f)
    }

    fun playHeavyBash() {
        if (isMuted || !canPlayThrottled(lastBashMs, 125L)) return
        playCached("heavy_bash", 3, volume = 0.95f) { synthHeavyBash(it) }
    }

    private fun synthHeavyBash(variant: Int): ShortArray {
        val rng = Random(6073 + variant * 149)
        val len = (SAMPLE_RATE * 0.36f).toInt()
        val buf = FloatArray(len)
        val lpBody = Biquad().apply { setLowPass(320f + variant * 40f, 1.3f) }
        val bpCrack = Biquad().apply { setBandPass(1150f + variant * 210f, 1.2f) }
        val pink = FloatArray(3)
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val sub = sin(2.0 * PI * (108.0 * exp(-t * 7.5f) + 42.0) * t).toFloat() * exp(-t * 10.5f) * 0.95f
            val noise = pinkNoise(rng, pink)
            val armorCrunch = bpCrack.process(rng.nextFloat() * 2f - 1f) * exp(-t * 30f) * 1.15f
            val lowDust = lpBody.process(noise) * exp(-t * 12f) * 1.3f
            val plateRattle = sin(2.0 * PI * (410.0 + variant * 55.0) * t).toFloat() * exp(-t * 28f) * 0.18f
            buf[i] = sub + armorCrunch + lowDust + plateRattle
        }
        applyShortReverb(buf, wet = 0.28f, delayMs = 48, feedback = 0.36f)
        return finalizePcm(buf, drive = 1.75f, gain = 0.92f)
    }

    fun playCavalryCharge() {
        if (isMuted || !canPlayThrottled(lastChargeMs, 340L)) return
        playCached("cavalry_charge", 2, volume = 0.92f) { synthCavalryCharge(it) }
    }

    private fun synthCavalryCharge(variant: Int): ShortArray {
        val rng = Random(7013 + variant * 211)
        val len = (SAMPLE_RATE * 0.62f).toInt()
        val buf = FloatArray(len)
        val lpTurf = Biquad().apply { setLowPass(260f, 1.5f) }
        val bpGravel = Biquad().apply { setBandPass(980f, 1.8f) }
        val pink = FloatArray(3)
        // Triple-beat horse gallop cadence across two overlapping warhorses
        val hoofTimes = floatArrayOf(0.00f, 0.095f, 0.175f, 0.31f, 0.405f, 0.485f, 0.06f, 0.145f, 0.25f, 0.37f, 0.45f)
        val hoofWeights = floatArrayOf(1.0f, 0.78f, 0.92f, 0.96f, 0.74f, 0.88f, 0.48f, 0.42f, 0.50f, 0.46f, 0.40f)
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val n = pinkNoise(rng, pink)
            var sum = 0f
            for (h in hoofTimes.indices) {
                val dt = t - hoofTimes[h]
                if (dt >= 0f && dt < 0.11f) {
                    val f = 135.0 - dt * 620.0 + (h % 3) * 18.0
                    val thump = sin(2.0 * PI * f.coerceAtLeast(45.0) * dt).toFloat() * exp(-dt * 42f)
                    val turfSnap = bpGravel.process(rng.nextFloat() * 2f - 1f) * exp(-dt * 65f) * 0.62f
                    sum += (thump * 0.78f + turfSnap) * hoofWeights[h]
                }
            }
            val groundRumble = lpTurf.process(n) * 0.85f * sin(PI * (t / 0.62f)).toFloat()
            buf[i] = sum * 0.68f + groundRumble
        }
        applyShortReverb(buf, wet = 0.26f, delayMs = 52, feedback = 0.34f)
        return finalizePcm(buf, drive = 1.50f, gain = 0.90f)
    }

    fun playDeathToll() {
        if (isMuted || !canPlayThrottled(lastDeathMs, 175L)) return
        playCached("death_toll", 3, volume = 0.74f) { synthDeathFall(it) }
    }

    private fun synthDeathFall(variant: Int): ShortArray {
        val rng = Random(8009 + variant * 89)
        val len = (SAMPLE_RATE * 0.28f).toInt()
        val buf = FloatArray(len)
        val lp = Biquad().apply { setLowPass(340f + variant * 60f, 1.2f) }
        val bpArmor = Biquad().apply { setBandPass(880f + variant * 130f, 2.2f) }
        val pink = FloatArray(3)
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val bodyDrop = sin(2.0 * PI * (128.0 * exp(-t * 11f) + 38.0) * t).toFloat() * exp(-t * 13f) * 0.65f
            val soil = lp.process(pinkNoise(rng, pink)) * exp(-t * 11f) * 0.9f
            val clatterT = (t - 0.04f).coerceAtLeast(0f)
            val armorClatter = if (t >= 0.04f) bpArmor.process(rng.nextFloat() * 2f - 1f) * exp(-clatterT * 26f) * 0.72f else 0f
            buf[i] = bodyDrop + soil + armorClatter
        }
        applyShortReverb(buf, wet = 0.22f, delayMs = 40, feedback = 0.26f)
        return finalizePcm(buf, drive = 1.35f, gain = 0.78f)
    }

    fun playShieldBlock() {
        if (isMuted || !canPlayThrottled(lastBlockMs, 90L)) return
        playCached("shield_block", 3, volume = 0.88f) { synthShieldBlock(it) }
    }

    private fun synthShieldBlock(variant: Int): ShortArray {
        val rng = Random(9011 + variant * 157)
        val len = (SAMPLE_RATE * 0.24f).toInt()
        val buf = FloatArray(len)
        val bpWood = Biquad().apply { setBandPass(285f + variant * 45f, 3.2f) }
        val bpBoss = Biquad().apply { setBandPass(1620f + variant * 210f, 2.8f) }
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val n = rng.nextFloat() * 2f - 1f
            // Heavy oak plank resonance + steel shield boss ring
            val plank = sin(2.0 * PI * (162.0 * exp(-t * 14f) + 74.0) * t).toFloat() * exp(-t * 21f) * 0.82f
            val splinter = bpWood.process(n) * exp(-t * 36f) * 1.35f
            val ironBoss = (sin(2.0 * PI * (940.0 + variant * 80.0) * t).toFloat() * 0.24f +
                sin(2.0 * PI * (1710.0 + variant * 110.0) * t).toFloat() * 0.14f) * exp(-t * 24f)
            val snap = bpBoss.process(n) * exp(-t * 80f) * 0.90f
            buf[i] = plank + splinter + ironBoss + snap
        }
        applyShortReverb(buf, wet = 0.20f, delayMs = 36, feedback = 0.28f)
        return finalizePcm(buf, drive = 1.60f, gain = 0.88f)
    }

    fun playArrowShoot() {
        if (isMuted || !canPlayThrottled(lastArrowMs, 105L)) return
        playCached("arrow_shoot", 3, volume = 0.80f) { synthArrowShoot(it) }
    }

    private fun synthArrowShoot(variant: Int): ShortArray {
        val rng = Random(10007 + variant * 163)
        val len = (SAMPLE_RATE * 0.23f).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(3)
        val bpWhistle = Biquad()
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            // Taut bowstring pluck + rapid pitch decay
            val strFreq = (240.0 + variant * 28.0) * (1.0 + 0.35 * exp(-t * 32f))
            val twang = (sin(2.0 * PI * strFreq * t).toFloat() * 0.65f +
                sin(2.0 * PI * strFreq * 2.04 * t).toFloat() * 0.30f +
                sin(2.0 * PI * strFreq * 3.12 * t).toFloat() * 0.14f) * exp(-t * 26f)
            // Wood riser thump
            val riser = sin(2.0 * PI * (140.0 * exp(-t * 20f)) * t).toFloat() * exp(-t * 50f) * 0.35f
            // Airy feathered shaft whistle sweeping down via Doppler
            val wFreq = (2900f + variant * 320f) - t * 6500f
            if ((i and 7) == 0) bpWhistle.setBandPass(wFreq.coerceAtLeast(950f), 3.6f)
            val shaftEnv = exp(-((t - 0.055f) * (t - 0.055f)) / 0.0042f)
            val whistle = bpWhistle.process(pinkNoise(rng, pink)) * shaftEnv * 1.45f
            buf[i] = twang * 0.65f + riser + whistle
        }
        return finalizePcm(buf, drive = 1.25f, gain = 0.80f)
    }

    fun playWarHorn() {
        if (isMuted) return
        playCached("war_horn", 2, volume = 0.92f) { synthWarHorn(it) }
    }

    private fun synthWarHorn(variant: Int): ShortArray {
        val rng = Random(11057 + variant * 223)
        val duration = 1.35f
        val len = (SAMPLE_RATE * duration).toInt()
        val buf = FloatArray(len)
        val lp = Biquad()
        val bpBreath = Biquad().apply { setBandPass(740f, 1.8f) }
        val baseF = if (variant == 0) 110.0 else 98.0 // Deep gritty A2 / G2 battle horn
        var phase = 0.0
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val attack = (1f - exp(-t * 14f))
            val sustain = if (t < 0.72f) 1f else exp(-(t - 0.72f) * 3.2f)
            val env = attack * sustain
            // Natural lip pitch sag on start & organic vibrato
            val pitchBend = 1.0 - 0.032 * exp(-t * 12f) + 0.007 * sin(2.0 * PI * 4.8 * t)
            phase += (baseF * pitchBend) / SAMPLE_RATE
            val p = (phase % 1.0).toFloat()
            // Rich brass waveform (band-limited saw + second harmonic bite)
            val saw = (p * 2f - 1f) * 0.62f + sin(2.0 * PI * phase * 2.0).toFloat() * 0.28f +
                sin(2.0 * PI * phase * 3.0).toFloat() * 0.22f
            val cutoff = 380f + env * (920f + 180f * sin(2.0 * PI * 3.2 * t).toFloat())
            if ((i and 7) == 0) lp.setLowPass(cutoff, 1.6f)
            val breath = bpBreath.process(rng.nextFloat() * 2f - 1f) * (0.14f + 0.16f * (1f - attack))
            buf[i] = lp.process(saw + breath) * env * 1.15f
        }
        applyShortReverb(buf, wet = 0.42f, delayMs = 74, feedback = 0.48f)
        return finalizePcm(buf, drive = 1.55f, gain = 0.90f)
    }

    fun playCoins() {
        if (isMuted) return
        playCached("coins", 2, volume = 0.78f) { synthCoins(it) }
    }

    private fun synthCoins(variant: Int): ShortArray {
        val len = (SAMPLE_RATE * 0.36f).toInt()
        val buf = FloatArray(len)
        val times = floatArrayOf(0.0f, 0.055f, 0.125f, 0.19f)
        val freqs = doubleArrayOf(3120.0 + variant * 180.0, 3890.0, 2780.0, 4210.0)
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            var s = 0f
            for (k in times.indices) {
                val dt = t - times[k]
                if (dt >= 0f) {
                    val f = freqs[k]
                    val clink = (sin(2.0 * PI * f * dt).toFloat() * 0.55f +
                        sin(2.0 * PI * f * 1.71 * dt).toFloat() * 0.35f +
                        sin(2.0 * PI * f * 2.53 * dt).toFloat() * 0.22f) * exp(-dt * 28f)
                    s += clink * (0.65f + 0.1f * k)
                }
            }
            buf[i] = s * 0.55f
        }
        applyShortReverb(buf, wet = 0.18f, delayMs = 28, feedback = 0.22f)
        return finalizePcm(buf, drive = 1.18f, gain = 0.76f)
    }

    fun playOrderDrum() {
        if (isMuted) return
        playCached("order_drum", 2, volume = 0.90f) { synthOrderDrum(it) }
    }

    private fun synthOrderDrum(variant: Int): ShortArray {
        val rng = Random(12011 + variant * 101)
        val len = (SAMPLE_RATE * 0.44f).toInt()
        val buf = FloatArray(len)
        val bpRim = Biquad().apply { setBandPass(640f + variant * 90f, 2.5f) }
        val lpSkin = Biquad().apply { setLowPass(320f, 1.4f) }
        val pink = FloatArray(3)
        val beats = floatArrayOf(0f, 0.115f)
        val amps = floatArrayOf(1.0f, 0.78f)
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            var sum = 0f
            for (b in beats.indices) {
                val dt = t - beats[b]
                if (dt >= 0f) {
                    val f = (96.0 + variant * 8.0) * (1.0 + 0.65 * exp(-dt * 24f))
                    val membrane = sin(2.0 * PI * f * dt).toFloat() * exp(-dt * 11f) * 0.88f
                    val beater = lpSkin.process(pinkNoise(rng, pink)) * exp(-dt * 34f) * 0.95f
                    val rim = bpRim.process(rng.nextFloat() * 2f - 1f) * exp(-dt * 72f) * 0.55f
                    sum += (membrane + beater + rim) * amps[b]
                }
            }
            buf[i] = sum * 0.82f
        }
        applyShortReverb(buf, wet = 0.34f, delayMs = 62, feedback = 0.40f)
        return finalizePcm(buf, drive = 1.48f, gain = 0.90f)
    }

    // ---- RPG & Profession SFX ----

    fun playLevelUp() {
        if (isMuted) return
        playCached("level_up", 1, volume = 0.85f) { synthFanfareChord(major = true, dur = 0.95f) }
    }

    fun playForgeHammer() {
        if (isMuted) return
        playCached("forge_hammer", 2, volume = 0.90f) { synthForgeHammer(it) }
    }

    private fun synthForgeHammer(variant: Int): ShortArray {
        val rng = Random(13007 + variant * 71)
        val len = (SAMPLE_RATE * 0.56f).toInt()
        val buf = FloatArray(len)
        val f0 = 780.0 + variant * 55.0
        val ratios = doubleArrayOf(1.0, 2.756, 4.18, 5.404, 7.12)
        val amps = floatArrayOf(0.30f, 0.28f, 0.16f, 0.14f, 0.08f)
        val dec = floatArrayOf(5.8f, 7.6f, 11.2f, 14.5f, 19.0f)
        val lp = Biquad().apply { setLowPass(380f, 1.2f) }
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            var anvil = 0f
            for (k in ratios.indices) {
                anvil += sin(2.0 * PI * f0 * ratios[k] * t).toFloat() * amps[k] * exp(-t * dec[k])
            }
            val thud = sin(2.0 * PI * (135.0 * exp(-t * 16f)) * t).toFloat() * exp(-t * 24f) * 0.55f
            val spark = lp.process(rng.nextFloat() * 2f - 1f) * exp(-t * 50f) * 0.7f
            buf[i] = anvil + thud + spark
        }
        applyShortReverb(buf, wet = 0.34f, delayMs = 54, feedback = 0.42f)
        return finalizePcm(buf, drive = 1.50f, gain = 0.88f)
    }

    fun playAlePour() {
        if (isMuted) return
        playCached("ale_pour", 2, volume = 0.74f) { synthAlePour(it) }
    }

    private fun synthAlePour(variant: Int): ShortArray {
        val rng = Random(14011 + variant * 53)
        val len = (SAMPLE_RATE * 0.34f).toInt()
        val buf = FloatArray(len)
        val pink = FloatArray(3)
        val bp = Biquad()
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val env = sin(PI * (t / 0.34f)).toFloat()
            val bubbleFreq = 360f + 420f * (t / 0.34f) + 180f * sin(t * 58f)
            if ((i and 7) == 0) bp.setBandPass(bubbleFreq, 4.2f)
            buf[i] = bp.process(pinkNoise(rng, pink)) * env * 1.55f
        }
        return finalizePcm(buf, drive = 1.15f, gain = 0.76f)
    }

    fun playHarvest() {
        if (isMuted) return
        playCached("harvest", 2, volume = 0.75f) { synthHarvest(it) }
    }

    private fun synthHarvest(variant: Int): ShortArray {
        val rng = Random(15013 + variant * 43)
        val len = (SAMPLE_RATE * 0.16f).toInt()
        val buf = FloatArray(len)
        val bp = Biquad().apply { setBandPass(1950f + variant * 280f, 1.8f) }
        val pink = FloatArray(3)
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val swish = bp.process(pinkNoise(rng, pink)) * exp(-t * 18f) * 1.1f
            val snap = sin(2.0 * PI * (310.0 * exp(-t * 20f)) * t).toFloat() * exp(-t * 46f) * 0.36f
            buf[i] = swish + snap
        }
        return finalizePcm(buf, drive = 1.2f, gain = 0.74f)
    }

    fun playMarriageBells() {
        if (isMuted) return
        playCached("marriage_bells", 1, volume = 0.85f) { synthBronzeBells() }
    }

    private fun synthBronzeBells(): ShortArray {
        val len = (SAMPLE_RATE * 1.35f).toInt()
        val buf = FloatArray(len)
        val hits = floatArrayOf(0.0f, 0.28f, 0.56f, 0.82f)
        val freqs = doubleArrayOf(392.0, 493.88, 587.33, 783.99)
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            var s = 0f
            for (k in hits.indices) {
                val dt = t - hits[k]
                if (dt >= 0f) {
                    val f = freqs[k]
                    val bell = sin(2.0 * PI * f * dt).toFloat() * 0.42f +
                        sin(2.0 * PI * f * 2.0 * dt).toFloat() * 0.26f +
                        sin(2.0 * PI * f * 2.40 * dt).toFloat() * 0.16f +
                        sin(2.0 * PI * f * 3.0 * dt).toFloat() * 0.10f
                    s += bell * exp(-dt * 2.6f)
                }
            }
            buf[i] = s * 0.55f
        }
        applyShortReverb(buf, wet = 0.40f, delayMs = 78, feedback = 0.46f)
        return finalizePcm(buf, drive = 1.25f, gain = 0.85f)
    }

    fun playVictoryFanfare() {
        if (isMuted) return
        playCached("victory_fanfare", 1, volume = 0.92f) { synthFanfareChord(major = true, dur = 1.35f) }
    }

    fun playDefeatToll() {
        if (isMuted) return
        playCached("defeat_toll", 1, volume = 0.88f) { synthFanfareChord(major = false, dur = 1.40f) }
    }

    private fun synthFanfareChord(major: Boolean, dur: Float): ShortArray {
        val len = (SAMPLE_RATE * dur).toInt()
        val buf = FloatArray(len)
        val lp = Biquad()
        val freqs = if (major) {
            doubleArrayOf(146.83, 220.00, 293.66) // Warm D5-A-D brass fifth
        } else {
            doubleArrayOf(110.00, 130.81, 164.81) // Somber Am horn dirge
        }
        val phases = DoubleArray(freqs.size)
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val env = (1f - exp(-t * 8f)) * exp(-((t - dur * 0.35f).coerceAtLeast(0f)) * 2.6f)
            var s = 0f
            for (k in freqs.indices) {
                val delay = k * (if (major) 0.08f else 0.16f)
                if (t >= delay) {
                    phases[k] += freqs[k] / SAMPLE_RATE
                    val p = (phases[k] % 1.0).toFloat()
                    s += ((p * 2f - 1f) * 0.45f + sin(2.0 * PI * phases[k] * 2.0).toFloat() * 0.25f) *
                        (1f - exp(-(t - delay) * 10f))
                }
            }
            if ((i and 7) == 0) lp.setLowPass(320f + env * (if (major) 1280f else 680f), 1.3f)
            buf[i] = lp.process(s / freqs.size) * env * 1.45f
        }
        applyShortReverb(buf, wet = 0.44f, delayMs = 82, feedback = 0.48f)
        return finalizePcm(buf, drive = 1.40f, gain = 0.88f)
    }

    // ---- Single-Track Software-Mixed Low-Latency Playback ----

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
                priority = Thread.MAX_PRIORITY - 1
                start()
            }
        }
    }

    private fun runMixerLoop() {
        var track: AudioTrack? = null
        val mixFloat = FloatArray(MIX_CHUNK_FRAMES)
        val outShort = ShortArray(MIX_CHUNK_FRAMES)
        try {
            val minBufBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBufBytes <= 0) {
                lastAudioInitFailMs = System.currentTimeMillis()
                return
            }
            val bufBytes = maxOf(minBufBytes, MIX_CHUNK_FRAMES * 2 * 4)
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
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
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
                                voiceLock.wait(250L)
                            } catch (_: InterruptedException) {
                                return
                            }
                        }
                    }
                    continue
                }

                var anyActive = false
                for (i in 0 until MIX_CHUNK_FRAMES) mixFloat[i] = 0f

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
                        val g = v.gain
                        var p = v.pos
                        for (i in 0 until count) {
                            mixFloat[i] += (s[p] / 32767f) * g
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
                    if (isPlaying && idleChunks >= 6) {
                        try {
                            track.pause()
                            track.flush()
                        } catch (_: Throwable) {
                        }
                        isPlaying = false
                    }
                    // Park thread cleanly at 0% CPU until enqueueVoice() wakes it
                    synchronized(voiceLock) {
                        if (mixerRunning && !hasPendingVoices) {
                            try {
                                voiceLock.wait(if (isPlaying) 24L else 500L)
                            } catch (_: InterruptedException) {
                                return
                            }
                        }
                    }
                    continue
                }

                idleChunks = 0
                for (i in 0 until MIX_CHUNK_FRAMES) {
                    val limited = tanh((mixFloat[i] * 0.92f).toDouble()).toFloat()
                    outShort[i] = (limited * 32767f).toInt().coerceIn(-32767, 32767).toShort()
                }
                if (!isPlaying) {
                    track.play()
                    isPlaying = true
                }
                val written = track.write(outShort, 0, MIX_CHUNK_FRAMES)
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

    private fun enqueueVoice(samples: ShortArray, volume: Float) {
        if (isMuted || isAppBackgrounded || samples.isEmpty()) return
        ensureMixerStarted()
        val gain = volume.coerceIn(0f, 1f)
        synchronized(voiceLock) {
            // Find an inactive slot, or steal the furthest-along voice so new hits always ring out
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
            chosen.gain = gain
            chosen.active = true
            hasPendingVoices = true
            voiceLock.notifyAll()
        }
    }

    private fun playCached(key: String, variants: Int, volume: Float, builder: (Int) -> ShortArray) {
        if (isMuted || isAppBackgrounded) return
        val cached = pcmCache[key]
        if (cached != null) {
            enqueueVoice(cached[Random.nextInt(cached.size)], volume)
            return
        }
        sfxExecutor.execute {
            if (isMuted || isAppBackgrounded) return@execute
            try {
                val pool = getOrBuildVariants(key, variants, builder)
                enqueueVoice(pool[Random.nextInt(pool.size)], volume)
            } catch (_: Throwable) {
            }
        }
    }
}
