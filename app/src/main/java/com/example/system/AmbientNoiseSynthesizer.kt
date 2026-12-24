package com.example.system

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

enum class AmbientSoundPreset(
    val id: String,
    val label: String,
    val subtitle: String
) {
    WARM_DEEP_RAIN(
        id = "rain",
        label = "暖调深雨",
        subtitle = "隔窗闷声雨幕，二阶低通滤除高频杂音"
    ),
    AMBIENT_PAD(
        id = "pad",
        label = "冥想暖和弦",
        subtitle = "Cmaj9 与 Fmaj7 每 8 秒平滑过渡的氛围和弦"
    ),
    LATE_NIGHT_BREEZE(
        id = "wind",
        label = "深夜微风",
        subtitle = "慢速滤波扫频立体声低频风声，轻柔不抢耳"
    ),
    QUIET_STUDY(
        id = "study",
        label = "静谧自习",
        subtitle = "极微弱暖底噪与柔和低沉木质钟表轻敲"
    );

    companion object {
        fun fromId(id: String?): AmbientSoundPreset = when (id) {
            "rain", "pink" -> WARM_DEEP_RAIN
            "pad" -> AMBIENT_PAD
            "wind" -> LATE_NIGHT_BREEZE
            "study" -> QUIET_STUDY
            else -> WARM_DEEP_RAIN
        }
    }
}

data class ImportedAmbientTrack(
    val id: String,
    val uriString: String,
    val title: String,
    val addedAtMillis: Long = System.currentTimeMillis()
)

/**
 * High-warmth 44.1kHz Stereo procedural ambient sound engine built on native [AudioTrack].
 *
 * Eliminates harsh electrical hiss via:
 * - 500ms linear/cosine fade-in & fade-out ramps on start/stop to avoid clicks/pops
 * - Strict 2nd-order Butterworth Biquad Low-Pass Filtering (350Hz–750Hz) on noise beds
 * - Slow 0.08Hz–0.15Hz sinusoidal LFO stereo breathing modulation
 */
object AmbientNoiseSynthesizer {
    private const val TAG = "AmbientNoiseSynth"
    private const val SAMPLE_RATE = 44100
    private const val CHUNK_FRAMES = 2048
    private const val FADE_FRAMES = SAMPLE_RATE / 2 // 500ms at 44100Hz = 22,050 frames

    @Volatile
    private var playing: Boolean = false

    @Volatile
    private var stopping: Boolean = false

    @Volatile
    private var currentPreset: AmbientSoundPreset = AmbientSoundPreset.WARM_DEEP_RAIN

    @Volatile
    private var targetVolume: Float = 0.65f

    private var audioThread: Thread? = null
    @Volatile
    private var activeTrack: AudioTrack? = null
    private val lock = Any()

    fun isPlaying(): Boolean = playing && !stopping

    fun setPreset(preset: AmbientSoundPreset) {
        currentPreset = preset
    }

    fun setVolume(volume: Float) {
        targetVolume = volume.coerceIn(0f, 1f)
    }

    fun start(preset: AmbientSoundPreset = currentPreset, volume: Float = targetVolume) {
        currentPreset = preset
        targetVolume = volume.coerceIn(0f, 1f)
        synchronized(lock) {
            stopping = false
            playing = true
            if (audioThread?.isAlive == true) return
            audioThread = Thread(::runSynthesisLoop, "PomodoroAmbientAudio").apply {
                isDaemon = true
                priority = Thread.NORM_PRIORITY
                start()
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            if (!playing && audioThread?.isAlive != true) {
                stopping = false
                return
            }
            playing = false
            stopping = true
            // Do NOT interrupt the thread here; allow it to complete its 500ms fade-out cleanly.
        }
    }

    /**
     * Immediately stops and releases the active [AudioTrack] and worker thread without waiting
     * for the 500ms fade-out ramp. Used during lifecycle teardown (Service.onDestroy / ViewModel.onCleared).
     */
    fun releaseImmediate() {
        val threadToInterrupt: Thread?
        val trackToRelease: AudioTrack?
        synchronized(lock) {
            playing = false
            stopping = false
            threadToInterrupt = audioThread
            audioThread = null
            trackToRelease = activeTrack
            activeTrack = null
        }
        threadToInterrupt?.interrupt()
        if (trackToRelease != null) {
            runCatching {
                if (trackToRelease.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    trackToRelease.pause()
                    trackToRelease.flush()
                    trackToRelease.stop()
                }
            }
            runCatching { trackToRelease.release() }
        }
    }

    private fun runSynthesisLoop() {
        val minBufBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(CHUNK_FRAMES * 4)

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes((minBufBytes * 2).coerceAtLeast(CHUNK_FRAMES * 4 * 2))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to initialize Stereo AudioTrack", e)
            playing = false
            stopping = false
            return
        }
        synchronized(lock) {
            activeTrack = track
        }

        val pcmBuffer = ShortArray(CHUNK_FRAMES * 2)
        val rng = Random()
        val twoPi = 2.0 * PI
        val twoPiOverSr = twoPi / SAMPLE_RATE
        val fadeStep = 1.0 / FADE_FRAMES.toDouble()

        // Decorrelated stereo pink & brown noise states
        val pinkL = PinkNoiseFilter()
        val pinkR = PinkNoiseFilter()
        var brownL = 0.0
        var brownR = 0.0

        // Strict 2nd-order Biquad low-pass filters (cascaded for rain warmth, swept for wind)
        val lpfL1 = BiquadLowPass().apply { updateCutoff(430.0) }
        val lpfR1 = BiquadLowPass().apply { updateCutoff(430.0) }
        val lpfL2 = BiquadLowPass().apply { updateCutoff(580.0) }
        val lpfR2 = BiquadLowPass().apply { updateCutoff(580.0) }

        // Ambient Pad harmonic chord synthesizer states (Cmaj9 <-> Fmaj7 every 8s = 16s full cycle)
        val cmaj9Freqs = doubleArrayOf(130.81, 196.00, 246.94, 293.66, 329.63) // C3, G3, B3, D4, E4
        val fmaj7Freqs = doubleArrayOf(87.31, 174.61, 220.00, 261.63, 329.63)  // F2, F3, A3, C4, E4
        val padPhasesAL = DoubleArray(5)
        val padPhasesAR = DoubleArray(5)
        val padPhasesBL = DoubleArray(5)
        val padPhasesBR = DoubleArray(5)
        var padMorphPhase = 0.0 // 16s full period (0..8s Cmaj9->Fmaj7, 8..16s Fmaj7->Cmaj9)

        // Quiet Study wooden clock tap synthesizer state (warm damped resonance)
        var clockSampleCounter = 0
        var tapPhase = 0.0
        var tapFreq = 168.0
        var tapEnv = 0.0
        var tapIsTock = false
        val clockPeriodSamples = SAMPLE_RATE // 1.0s interval

        // Slow LFO phases (0.08Hz – 0.15Hz) for stereo breathing and wind filter sweep
        var lfoPhaseBreathing = 0.0 // 0.10 Hz
        var lfoPhaseSweep = 1.1     // 0.085 Hz
        var lfoPhaseSecondary = 2.4 // 0.135 Hz

        var fadeEnv = 0.0
        var smoothedVol = targetVolume.toDouble()
        var lastPreset = currentPreset

        try {
            track.play()
            while ((playing || (stopping && fadeEnv > 0.0)) && !Thread.currentThread().isInterrupted) {
                val preset = currentPreset
                if (preset != lastPreset) {
                    lastPreset = preset
                    when (preset) {
                        AmbientSoundPreset.WARM_DEEP_RAIN -> {
                            lpfL1.updateCutoff(420.0)
                            lpfR1.updateCutoff(420.0)
                            lpfL2.updateCutoff(580.0)
                            lpfR2.updateCutoff(580.0)
                        }
                        AmbientSoundPreset.AMBIENT_PAD -> {
                            lpfL1.updateCutoff(720.0)
                            lpfR1.updateCutoff(720.0)
                        }
                        AmbientSoundPreset.LATE_NIGHT_BREEZE -> {
                            lpfL1.updateCutoff(480.0)
                            lpfR1.updateCutoff(480.0)
                            lpfL2.updateCutoff(650.0)
                            lpfR2.updateCutoff(650.0)
                        }
                        AmbientSoundPreset.QUIET_STUDY -> {
                            lpfL1.updateCutoff(380.0)
                            lpfR1.updateCutoff(380.0)
                            lpfL2.updateCutoff(520.0)
                            lpfR2.updateCutoff(520.0)
                        }
                    }
                }

                val desiredVol = targetVolume.toDouble().coerceIn(0.0, 1.0)

                for (frame in 0 until CHUNK_FRAMES) {
                    // 500ms smooth linear fade-in / fade-out envelope
                    if (stopping || !playing) {
                        fadeEnv = (fadeEnv - fadeStep).coerceAtLeast(0.0)
                    } else {
                        fadeEnv = (fadeEnv + fadeStep).coerceAtMost(1.0)
                    }

                    // Smooth user volume slider changes
                    smoothedVol += (desiredVol - smoothedVol) * 0.0012

                    // Advance slow LFOs (0.08Hz – 0.15Hz)
                    lfoPhaseBreathing += 0.10 * twoPiOverSr
                    lfoPhaseSweep += 0.085 * twoPiOverSr
                    lfoPhaseSecondary += 0.135 * twoPiOverSr
                    if (lfoPhaseBreathing > twoPi) lfoPhaseBreathing -= twoPi
                    if (lfoPhaseSweep > twoPi) lfoPhaseSweep -= twoPi
                    if (lfoPhaseSecondary > twoPi) lfoPhaseSecondary -= twoPi

                    // Gentle stereo breathing gain modulation
                    val breathL = 0.88 + 0.12 * sin(lfoPhaseBreathing)
                    val breathR = 0.88 + 0.12 * sin(lfoPhaseBreathing + 2.1)

                    var outL = 0.0
                    var outR = 0.0

                    when (preset) {
                        AmbientSoundPreset.WARM_DEEP_RAIN -> {
                            val wL = rng.nextDouble() * 2.0 - 1.0
                            val wR = rng.nextDouble() * 2.0 - 1.0
                            val pL = pinkL.process(wL)
                            val pR = pinkR.process(wR)

                            brownL = (brownL + wL * 0.024) * 0.9968
                            brownR = (brownR + wR * 0.024) * 0.9968
                            if (brownL > 1.2) brownL = 1.2 else if (brownL < -1.2) brownL = -1.2
                            if (brownR > 1.2) brownR = 1.2 else if (brownR < -1.2) brownR = -1.2

                            val bedL = brownL * 1.45 + pL * 0.22
                            val bedR = brownR * 1.45 + pR * 0.22

                            // Two cascaded 2nd-order Biquad low-pass filters (420Hz -> 580Hz)
                            val rainL = lpfL2.process(lpfL1.process(bedL))
                            val rainR = lpfR2.process(lpfR1.process(bedR))

                            val rainSwell = 0.90 + 0.10 * sin(lfoPhaseSweep)
                            outL = rainL * 1.15 * rainSwell * breathL
                            outR = rainR * 1.15 * rainSwell * breathR
                        }

                        AmbientSoundPreset.AMBIENT_PAD -> {
                            // 16-second smooth cosine crossfade (8s transition between Cmaj9 and Fmaj7)
                            padMorphPhase += (1.0 / 16.0) * twoPiOverSr
                            if (padMorphPhase > twoPi) padMorphPhase -= twoPi
                            val mixB = 0.5 - 0.5 * cos(padMorphPhase)
                            val mixA = 1.0 - mixB

                            var sumAL = 0.0
                            var sumAR = 0.0
                            var sumBL = 0.0
                            var sumBR = 0.0

                            for (v in 0 until 5) {
                                val fA = cmaj9Freqs[v]
                                val fB = fmaj7Freqs[v]
                                // Subtle ±0.15% stereo chorus detune for warm spatial width
                                padPhasesAL[v] = (padPhasesAL[v] + (fA * 0.9986) * twoPiOverSr) % twoPi
                                padPhasesAR[v] = (padPhasesAR[v] + (fA * 1.0014) * twoPiOverSr) % twoPi
                                padPhasesBL[v] = (padPhasesBL[v] + (fB * 0.9986) * twoPiOverSr) % twoPi
                                padPhasesBR[v] = (padPhasesBR[v] + (fB * 1.0014) * twoPiOverSr) % twoPi

                                val voiceWeight = if (v == 0) 0.24 else 0.18
                                sumAL += (sin(padPhasesAL[v]) + 0.10 * sin(2.0 * padPhasesAL[v])) * voiceWeight
                                sumAR += (sin(padPhasesAR[v]) + 0.10 * sin(2.0 * padPhasesAR[v])) * voiceWeight
                                sumBL += (sin(padPhasesBL[v]) + 0.10 * sin(2.0 * padPhasesBL[v])) * voiceWeight
                                sumBR += (sin(padPhasesBR[v]) + 0.10 * sin(2.0 * padPhasesBR[v])) * voiceWeight
                            }

                            val padRawL = (sumAL * mixA + sumBL * mixB) * 0.72
                            val padRawR = (sumAR * mixA + sumBR * mixB) * 0.72

                            outL = lpfL1.process(padRawL) * breathL
                            outR = lpfR1.process(padRawR) * breathR
                        }

                        AmbientSoundPreset.LATE_NIGHT_BREEZE -> {
                            val wL = rng.nextDouble() * 2.0 - 1.0
                            val wR = rng.nextDouble() * 2.0 - 1.0
                            val pL = pinkL.process(wL)
                            val pR = pinkR.process(wR)

                            brownL = (brownL + wL * 0.022) * 0.9965
                            brownR = (brownR + wR * 0.022) * 0.9965
                            if (brownL > 1.2) brownL = 1.2 else if (brownL < -1.2) brownL = -1.2
                            if (brownR > 1.2) brownR = 1.2 else if (brownR < -1.2) brownR = -1.2

                            // Update filter sweep every 32 samples (350Hz - 720Hz)
                            val sweepMod = 0.5 + 0.30 * sin(lfoPhaseSweep) + 0.20 * sin(lfoPhaseSecondary)
                            if ((frame and 31) == 0) {
                                val cutoff = 350.0 + 370.0 * sweepMod.coerceIn(0.0, 1.0)
                                lpfL1.updateCutoff(cutoff, q = 0.78)
                                lpfR1.updateCutoff(cutoff * 0.96, q = 0.78)
                            }

                            val sourceL = brownL * 1.15 + pL * 0.45
                            val sourceR = brownR * 1.15 + pR * 0.45

                            val windL = lpfL2.process(lpfL1.process(sourceL))
                            val windR = lpfR2.process(lpfR1.process(sourceR))

                            val gustGain = 0.65 + 0.50 * sweepMod
                            outL = windL * gustGain * breathL
                            outR = windR * gustGain * breathR
                        }

                        AmbientSoundPreset.QUIET_STUDY -> {
                            val wL = rng.nextDouble() * 2.0 - 1.0
                            val wR = rng.nextDouble() * 2.0 - 1.0

                            brownL = (brownL + wL * 0.018) * 0.9970
                            brownR = (brownR + wR * 0.018) * 0.9970
                            if (brownL > 1.0) brownL = 1.0 else if (brownL < -1.0) brownL = -1.0
                            if (brownR > 1.0) brownR = 1.0 else if (brownR < -1.0) brownR = -1.0

                            val warmFloorL = lpfL1.process(brownL * 0.72)
                            val warmFloorR = lpfR1.process(brownR * 0.72)

                            // Soft wooden clock tap every 1.0s with exponential decay envelope
                            clockSampleCounter++
                            if (clockSampleCounter >= clockPeriodSamples) {
                                clockSampleCounter = 0
                                tapIsTock = !tapIsTock
                                tapFreq = if (tapIsTock) 152.0 else 176.0
                                tapPhase = 0.0
                                tapEnv = 0.24
                            }

                            val woodyTap = if (tapEnv > 0.0002) {
                                tapPhase += tapFreq * twoPiOverSr
                                if (tapPhase > twoPi) tapPhase -= twoPi
                                // Smooth exponential decay (~18ms time constant at 44100Hz)
                                tapEnv *= exp(-1.0 / (0.018 * SAMPLE_RATE))
                                val body = sin(tapPhase) + 0.22 * sin(1.85 * tapPhase)
                                lpfL2.process(body * tapEnv)
                            } else {
                                0.0
                            }

                            outL = warmFloorL * breathL + woodyTap * 0.85
                            outR = warmFloorR * breathR + woodyTap * 0.80
                        }
                    }

                    // Smooth fade-in/fade-out curve (squared sine-like softness)
                    val shapedFade = fadeEnv * fadeEnv * (3.0 - 2.0 * fadeEnv)
                    val finalGain = smoothedVol * 0.56 * shapedFade

                    val sampleL = tanh(outL * finalGain * 1.45)
                    val sampleR = tanh(outR * finalGain * 1.45)

                    val baseIdx = frame * 2
                    pcmBuffer[baseIdx] = (sampleL * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                    pcmBuffer[baseIdx + 1] = (sampleR * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                }

                val written = track.write(pcmBuffer, 0, pcmBuffer.size)
                if (written < 0) break

                if (stopping && fadeEnv <= 0.0001) {
                    break
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Ambient audio synthesis interrupted", e)
        } finally {
            var shouldReleaseHere = false
            synchronized(lock) {
                if (stopping) {
                    stopping = false
                }
                if (audioThread === Thread.currentThread()) {
                    audioThread = null
                }
                if (activeTrack === track) {
                    activeTrack = null
                    shouldReleaseHere = true
                }
            }
            if (shouldReleaseHere) {
                runCatching {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause()
                        track.flush()
                        track.stop()
                    }
                    track.release()
                }
            }
        }
    }

    private class PinkNoiseFilter {
        private var b0 = 0.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var b3 = 0.0
        private var b4 = 0.0
        private var b5 = 0.0
        private var b6 = 0.0

        fun process(white: Double): Double {
            b0 = 0.99886 * b0 + white * 0.0555179
            b1 = 0.99332 * b1 + white * 0.0750759
            b2 = 0.96900 * b2 + white * 0.1538520
            b3 = 0.86650 * b3 + white * 0.3104856
            b4 = 0.55000 * b4 + white * 0.5329522
            b5 = -0.7616 * b5 - white * 0.0168980
            val out = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.11
            b6 = white * 0.115926
            return out
        }
    }

    private class BiquadLowPass {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var z1 = 0.0
        private var z2 = 0.0

        fun updateCutoff(cutoffHz: Double, q: Double = 0.70710678) {
            val fc = cutoffHz.coerceIn(120.0, 12000.0)
            val w0 = 2.0 * PI * fc / SAMPLE_RATE
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * q)
            val a0 = 1.0 + alpha
            b0 = ((1.0 - cosW0) * 0.5) / a0
            b1 = (1.0 - cosW0) / a0
            b2 = b0
            a1 = (-2.0 * cosW0) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }
    }
}

/**
 * Unified Ambient Audio Controller bridging both built-in procedural [AmbientNoiseSynthesizer]
 * and user-imported local audio files played via seamless looping [MediaPlayer].
 */
object PomodoroAmbientAudioController {
    private const val TAG = "PomodoroAudioCtrl"
    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var activeLocalUri: String? = null
    private var targetVolume: Float = 0.65f
    private var fadeRunnable: Runnable? = null

    fun isPlaying(): Boolean {
        val mpPlaying = runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)
        return AmbientNoiseSynthesizer.isPlaying() || mpPlaying
    }

    fun startBuiltIn(preset: AmbientSoundPreset, volume: Float) {
        stopLocalMediaPlayerImmediate()
        targetVolume = volume.coerceIn(0f, 1f)
        AmbientNoiseSynthesizer.start(preset, targetVolume)
    }

    fun startLocalAudio(
        context: Context,
        uriString: String,
        volume: Float,
        onError: (String) -> Unit
    ) {
        val appContext = context.applicationContext
        targetVolume = volume.coerceIn(0f, 1f)
        AmbientNoiseSynthesizer.stop()

        val existing = mediaPlayer
        if (existing != null && activeLocalUri == uriString) {
            runCatching {
                existing.isLooping = true
                if (!existing.isPlaying) {
                    existing.setVolume(0f, 0f)
                    existing.start()
                    fadeMediaPlayerVolume(existing, 0f, targetVolume, 450L)
                } else {
                    existing.setVolume(targetVolume, targetVolume)
                }
                return
            }
        }

        stopLocalMediaPlayerImmediate()

        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
        if (uri == null) {
            onError("本地音频路径无效，已停止播放")
            return
        }

        val player = MediaPlayer()
        mediaPlayer = player
        activeLocalUri = uriString

        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            player.setDataSource(appContext, uri)
            player.isLooping = true
            player.setOnPreparedListener { mp ->
                if (mediaPlayer !== mp) {
                    runCatching { mp.release() }
                    return@setOnPreparedListener
                }
                runCatching {
                    mp.isLooping = true
                    mp.setVolume(0f, 0f)
                    mp.start()
                    fadeMediaPlayerVolume(mp, 0f, targetVolume, 450L)
                }.onFailure { err ->
                    Log.w(TAG, "Failed to start prepared MediaPlayer", err)
                    stopLocalMediaPlayerImmediate()
                    onError("无法播放该本地音频文件")
                }
            }
            player.setOnErrorListener { mp, _, _ ->
                if (mediaPlayer === mp) {
                    stopLocalMediaPlayerImmediate()
                } else {
                    runCatching { mp.release() }
                }
                onError("音频文件读取失败，请确认文件未被移动或删除")
                true
            }
            player.prepareAsync()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to prepare local audio URI: $uriString", e)
            stopLocalMediaPlayerImmediate()
            onError("无法读取所选本地音频，请重新导入")
        }
    }

    fun setVolume(volume: Float) {
        val safe = volume.coerceIn(0f, 1f)
        targetVolume = safe
        AmbientNoiseSynthesizer.setVolume(safe)
        cancelPendingFade()
        runCatching {
            mediaPlayer?.setVolume(safe, safe)
        }
    }

    fun stopAll() {
        AmbientNoiseSynthesizer.stop()
        val mp = mediaPlayer ?: return
        val currentlyPlaying = runCatching { mp.isPlaying }.getOrDefault(false)
        if (!currentlyPlaying) {
            stopLocalMediaPlayerImmediate()
            return
        }
        fadeMediaPlayerVolume(mp, targetVolume, 0f, 380L) {
            if (mediaPlayer === mp) {
                stopLocalMediaPlayerImmediate()
            }
        }
    }

    /**
     * Immediately stops and releases both procedural [AudioTrack] and local [MediaPlayer]
     * resources without fade-out delay (used in lifecycle teardown hooks).
     */
    fun releaseAllImmediate() {
        AmbientNoiseSynthesizer.releaseImmediate()
        stopLocalMediaPlayerImmediate()
    }

    private fun stopLocalMediaPlayerImmediate() {
        cancelPendingFade()
        val mp = mediaPlayer
        mediaPlayer = null
        activeLocalUri = null
        if (mp != null) {
            runCatching {
                if (mp.isPlaying) mp.stop()
            }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
    }

    private fun cancelPendingFade() {
        fadeRunnable?.let { mainHandler.removeCallbacks(it) }
        fadeRunnable = null
    }

    private fun fadeMediaPlayerVolume(
        mp: MediaPlayer,
        fromVol: Float,
        toVol: Float,
        durationMs: Long,
        onComplete: (() -> Unit)? = null
    ) {
        cancelPendingFade()
        val steps = 12
        val intervalMs = (durationMs / steps).coerceAtLeast(16L)
        var step = 0
        val runnable = object : Runnable {
            override fun run() {
                if (mediaPlayer !== mp) return
                step++
                val fraction = (step.toFloat() / steps.toFloat()).coerceIn(0f, 1f)
                val v = fromVol + (toVol - fromVol) * fraction
                val ok = runCatching {
                    mp.setVolume(v, v)
                }.isSuccess
                if (ok && step < steps) {
                    mainHandler.postDelayed(this, intervalMs)
                } else {
                    fadeRunnable = null
                    onComplete?.invoke()
                }
            }
        }
        fadeRunnable = runnable
        mainHandler.post(runnable)
    }
}
