package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import com.example.R
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class MusicMode {
    NONE,
    TITLE,
    CAMPAIGN,
    BATTLE
}

object SoundManager {

    private const val SAMPLE_RATE = 22050
    private val sfxExecutor = Executors.newFixedThreadPool(3)
    private val musicExecutor = Executors.newSingleThreadExecutor()
    private val activeSfxCount = AtomicInteger(0)
    private val musicLock = Any()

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

    @Volatile
    var isPlayerMarching: Boolean = false

    @Volatile
    var isInsideSettlement: Boolean = false
        set(value) {
            field = value
            updateMusicVolume()
        }

    @Volatile
    var isMuted: Boolean = false
        set(value) {
            field = value
            if (value) {
                stopMusicLoopOnly()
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
        if (needsStart && !isMuted && !isAppBackgrounded && desiredMode != MusicMode.NONE) {
            ensureMusicRunning()
        }
    }

    fun setMusicMode(mode: MusicMode) {
        desiredMode = mode
        if (mode == MusicMode.NONE || isMuted || isAppBackgrounded) {
            stopMusicLoopOnly()
        } else {
            ensureMusicRunning()
        }
    }

    fun onAppPaused() {
        isAppBackgrounded = true
        isPlayerMarching = false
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
        MusicMode.BATTLE -> R.raw.music_battle
        MusicMode.NONE -> 0
    }

    private fun applyMusicVolumeLocked() {
        val vol = when {
            desiredMode == MusicMode.BATTLE -> 0.34f
            isInsideSettlement -> 0.28f
            else -> 0.42f
        }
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
                    val vol = when {
                        desiredMode == MusicMode.BATTLE -> 0.34f
                        isInsideSettlement -> 0.28f
                        else -> 0.42f
                    }
                    player.setVolume(vol, vol)
                    player.start()
                    mediaPlayer = player
                    activeResId = targetRes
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

    // ---- UI & Map SFX ----

    fun playUiClick() {
        if (isMuted) return
        playAsync {
            val len = (SAMPLE_RATE * 0.045f).toInt()
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val env = exp(-t * 68f)
                val tone = sin(2.0 * PI * (740.0 - t * 2400.0) * t).toFloat()
                (tone * env * 12000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playTabSwitch() {
        if (isMuted) return
        playAsync {
            val len = (SAMPLE_RATE * 0.07f).toInt()
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val env = exp(-t * 42f)
                val tone = sin(2.0 * PI * 540.0 * t).toFloat() + 0.4f * sin(2.0 * PI * 810.0 * t).toFloat()
                (tone * 0.6f * env * 11000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playMapMarch() {
        if (isMuted) return
        playAsync {
            val len = (SAMPLE_RATE * 0.08f).toInt()
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val env = exp(-t * 36f)
                val thump = sin(2.0 * PI * (180.0 - t * 600.0) * t).toFloat()
                val grit = (Random.nextFloat() * 2f - 1f) * 0.2f
                ((thump * 0.8f + grit) * env * 12000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    // ---- Combat & Campaign SFX (Throttled for 200-unit clashes) ----

    fun playSwordSwing() {
        if (isMuted || !canPlayThrottled(lastSwingMs, 110L)) return
        playAsync {
            val len = (SAMPLE_RATE * 0.14f).toInt()
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val env = exp(-t * 18f)
                val whoosh = (Random.nextFloat() * 2f - 1f) * 0.45f
                val pitch = sin(2.0 * PI * (420.0 - t * 1800.0) * t).toFloat() * 0.35f
                ((whoosh + pitch) * env * 14000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playSwordClash() {
        if (isMuted || !canPlayThrottled(lastClashMs, 95L)) return
        playAsync {
            val len = (SAMPLE_RATE * 0.18f).toInt()
            val detune = 0.92 + Random.nextDouble() * 0.18
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val env = exp(-t * 14f)
                val ring1 = sin(2.0 * PI * 1420.0 * detune * t).toFloat()
                val ring2 = sin(2.0 * PI * 2180.0 * detune * t).toFloat() * 0.6f
                val burst = if (t < 0.03f) (Random.nextFloat() * 2f - 1f) * 0.6f else 0f
                (((ring1 + ring2) * 0.45f + burst) * env * 15500f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playHeavyBash() {
        if (isMuted || !canPlayThrottled(lastBashMs, 140L)) return
        playAsync {
            val len = (SAMPLE_RATE * 0.22f).toInt()
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val env = exp(-t * 14f)
                val boom = sin(2.0 * PI * (120.0 * exp(-t * 5f)) * t).toFloat()
                val crunch = (Random.nextFloat() * 2f - 1f) * exp(-t * 28f) * 0.55f
                ((boom * 0.85f + crunch) * env * 20000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playCavalryCharge() {
        if (isMuted || !canPlayThrottled(lastChargeMs, 350L)) return
        playAsync {
            val len = (SAMPLE_RATE * 0.34f).toInt()
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val beat = (t % 0.09f)
                val hoof = sin(2.0 * PI * 150.0 * beat).toFloat() * exp(-beat * 34f)
                val rumble = sin(2.0 * PI * 75.0 * t).toFloat() * 0.4f
                ((hoof * 0.75f + rumble) * exp(-t * 4f) * 16500f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playDeathToll() {
        if (isMuted || !canPlayThrottled(lastDeathMs, 180L)) return
        playAsync {
            val len = (SAMPLE_RATE * 0.14f).toInt()
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val env = exp(-t * 20f)
                val groan = sin(2.0 * PI * (165.0 - t * 420.0) * t).toFloat()
                (groan * env * 13000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playShieldBlock() {
        if (isMuted || !canPlayThrottled(lastBlockMs, 100L)) return
        playAsync {
            val len = (SAMPLE_RATE * 0.16f).toInt()
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val env = exp(-t * 22f)
                val thud = sin(2.0 * PI * (135.0 - t * 240.0) * t).toFloat()
                val clack = sin(2.0 * PI * 520.0 * t).toFloat() * 0.3f
                ((thud * 0.8f + clack) * env * 18000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playArrowShoot() {
        if (isMuted || !canPlayThrottled(lastArrowMs, 115L)) return
        playAsync {
            val len = (SAMPLE_RATE * 0.13f).toInt()
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val env = exp(-t * 24f)
                val twang = sin(2.0 * PI * (310.0 + sin(t * 50f) * 40.0) * t).toFloat()
                val air = (Random.nextFloat() * 2f - 1f) * 0.3f
                ((twang * 0.65f + air) * env * 13000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playWarHorn() {
        if (isMuted) return
        playAsync {
            val len = (SAMPLE_RATE * 0.62f).toInt()
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val attack = (t / 0.08f).coerceAtMost(1f)
                val decay = exp(-((t - 0.12f).coerceAtLeast(0f)) * 3.8f)
                val env = attack * decay
                val f1 = sin(2.0 * PI * 146.83 * t).toFloat()
                val f2 = sin(2.0 * PI * 220.0 * t).toFloat() * 0.65f
                val f3 = sin(2.0 * PI * 293.66 * t).toFloat() * 0.35f
                ((f1 + f2 + f3) * 0.45f * env * 18000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playCoins() {
        if (isMuted) return
        playAsync {
            val len = (SAMPLE_RATE * 0.22f).toInt()
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val clink1 = sin(2.0 * PI * 2450.0 * t).toFloat() * exp(-t * 22f)
                val clink2 = if (t > 0.06f) {
                    val t2 = t - 0.06f
                    sin(2.0 * PI * 3120.0 * t2).toFloat() * exp(-t2 * 22f)
                } else 0f
                ((clink1 + clink2) * 0.5f * 15000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playOrderDrum() {
        if (isMuted) return
        playAsync {
            val len = (SAMPLE_RATE * 0.18f).toInt()
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val env = exp(-t * 16f)
                val drum = sin(2.0 * PI * (110.0 * exp(-t * 6f)) * t).toFloat()
                (drum * env * 19000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    // ---- RPG & Profession Minigame SFX ----

    fun playLevelUp() {
        if (isMuted) return
        playAsync {
            val notes = listOf(329.63, 440.00, 523.25, 659.25)
            val noteDur = 0.09f
            val totalLen = (SAMPLE_RATE * 0.45f).toInt()
            ShortArray(totalLen) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val idx = (t / noteDur).toInt().coerceAtMost(notes.lastIndex)
                val localT = t - idx * noteDur
                val wave = sin(2.0 * PI * notes[idx] * t).toFloat() + 0.35f * sin(2.0 * PI * notes[idx] * 2.0 * t).toFloat()
                (wave * 0.5f * exp(-localT * 8f) * 15000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playForgeHammer() {
        if (isMuted) return
        playAsync {
            val len = (SAMPLE_RATE * 0.28f).toInt()
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val ring = sin(2.0 * PI * 1980.0 * t).toFloat() + 0.6f * sin(2.0 * PI * 2970.0 * t).toFloat()
                val anvil = sin(2.0 * PI * 420.0 * t).toFloat() * exp(-t * 18f)
                ((ring * 0.45f + anvil * 0.6f) * exp(-t * 9f) * 17000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playAlePour() {
        if (isMuted) return
        playAsync {
            val len = (SAMPLE_RATE * 0.16f).toInt()
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val bubbleFreq = 320.0 + sin(t * 90f) * 140.0 + t * 900.0
                val glug = sin(2.0 * PI * bubbleFreq * t).toFloat()
                (glug * exp(-t * 14f) * 12500f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playHarvest() {
        if (isMuted) return
        playAsync {
            val len = (SAMPLE_RATE * 0.11f).toInt()
            ShortArray(len) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val swish = (Random.nextFloat() * 2f - 1f) * 0.5f
                val snap = sin(2.0 * PI * (600.0 + t * 1400.0) * t).toFloat() * 0.5f
                ((swish + snap) * exp(-t * 25f) * 13500f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playMarriageBells() {
        if (isMuted) return
        playAsync {
            val notes = listOf(440.00, 554.37, 659.25, 880.00)
            val noteDur = 0.16f
            val totalLen = (SAMPLE_RATE * 0.85f).toInt()
            ShortArray(totalLen) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val idx = (t / noteDur).toInt().coerceAtMost(notes.lastIndex)
                val localT = t - idx * noteDur
                val bell = sin(2.0 * PI * notes[idx] * t).toFloat() + 0.5f * sin(2.0 * PI * notes[idx] * 2.0 * t).toFloat()
                (bell * 0.45f * exp(-localT * 4.5f) * 15500f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playVictoryFanfare() {
        if (isMuted) return
        playAsync {
            val notes = listOf(261.63, 329.63, 392.00, 523.25)
            val noteDur = 0.13f
            val totalLen = (SAMPLE_RATE * 0.65f).toInt()
            ShortArray(totalLen) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val idx = (t / noteDur).toInt().coerceAtMost(notes.lastIndex)
                val localT = t - idx * noteDur
                val freq = notes[idx]
                val env = exp(-localT * if (idx == notes.lastIndex) 4f else 9f)
                val wave = sin(2.0 * PI * freq * t).toFloat() + 0.4f * sin(2.0 * PI * freq * 1.5 * t).toFloat()
                (wave * 0.45f * env * 16000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    fun playDefeatToll() {
        if (isMuted) return
        playAsync {
            val notes = listOf(196.0, 174.6, 146.8)
            val noteDur = 0.18f
            val totalLen = (SAMPLE_RATE * 0.60f).toInt()
            ShortArray(totalLen) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val idx = (t / noteDur).toInt().coerceAtMost(notes.lastIndex)
                val localT = t - idx * noteDur
                val env = exp(-localT * 6f)
                val wave = sin(2.0 * PI * notes[idx] * t).toFloat()
                (wave * 0.6f * env * 16000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    private fun playAsync(generator: () -> ShortArray) {
        if (isMuted || isAppBackgrounded) return
        if (activeSfxCount.get() >= 3) return
        sfxExecutor.execute {
            if (isMuted || isAppBackgrounded) return@execute
            if (activeSfxCount.incrementAndGet() > 3) {
                activeSfxCount.decrementAndGet()
                return@execute
            }
            var track: AudioTrack? = null
            try {
                val samples = generator()
                val rawMinBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (rawMinBuf <= 0) return@execute
                val bufferBytes = maxOf(samples.size * 2, rawMinBuf.coerceAtLeast(2048))

                track = AudioTrack.Builder()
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
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    return@execute
                }
                track.play()
                track.write(samples, 0, samples.size)
                val durationMs = ((samples.size * 1000L) / SAMPLE_RATE + 30L).coerceAtMost(900L)
                Thread.sleep(durationMs)
            } catch (_: Throwable) {
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Throwable) {
                }
                activeSfxCount.decrementAndGet()
            }
        }
    }
}
