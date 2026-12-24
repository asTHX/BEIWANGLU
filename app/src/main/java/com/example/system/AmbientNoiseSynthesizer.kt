package com.example.system

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import androidx.annotation.RawRes
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Built-in focus soundscapes.
 *
 * Note: [AMBIENT_PAD] preserves its internal enum name and persisted `id = "pad"` for backward
 * compatibility with existing user SharedPreferences, while presenting the upgraded "暖炉微火"
 * hearth/fireplace soundscape in the UI.
 */
enum class AmbientSoundPreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val rawResName: String
) {
    WARM_DEEP_RAIN(
        id = "rain",
        label = "暖调深雨",
        subtitle = "双层温润雨幕与稀疏屋檐雨滴",
        rawResName = "ambient_rain"
    ),
    AMBIENT_PAD(
        id = "pad",
        label = "暖炉微火",
        subtitle = "壁炉暖流与轻柔柴火噼啪",
        rawResName = "ambient_fireplace"
    ),
    LATE_NIGHT_BREEZE(
        id = "wind",
        label = "深夜微风",
        subtitle = "双通道缓慢漂移风声，轻柔不抢耳",
        rawResName = "ambient_wind"
    ),
    QUIET_STUDY(
        id = "study",
        label = "静谧自习",
        subtitle = "柔和暖底噪与偶发轻柔翻页沙沙声",
        rawResName = "ambient_study"
    );

    companion object {
        fun fromId(id: String?): AmbientSoundPreset = when (id) {
            "rain", "pink" -> WARM_DEEP_RAIN
            "pad", "fireplace" -> AMBIENT_PAD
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
 * Computes equal-power crossfade gains `(outgoingGain, incomingGain)` for normalized progress
 * `t in [0f, 1f]`, satisfying `out^2 + in^2 == 1.0` so perceived loudness stays flat across loop seams.
 */
internal fun computeEqualPowerCrossfadeGains(progress: Float): Pair<Float, Float> {
    val t = progress.coerceIn(0f, 1f).toDouble()
    val angle = t * (PI * 0.5)
    return Pair(cos(angle).toFloat(), sin(angle).toFloat())
}

/**
 * Studio-grade 44.1kHz Stereo procedural ambient sound engine built on native [AudioTrack].
 *
 * Key acoustic & engineering characteristics:
 * - True stereo decorrelation via independent primitive XorShift64 PRNGs and per-channel filters.
 * - Zero heap allocations inside the real-time synthesis loop; audio thread elevated to
 *   [Process.THREAD_PRIORITY_AUDIO] with 4096-frame pre-allocated PCM chunks.
 * - Paul Kellet 7-pole pink noise, DC-blocked brown noise (~15Hz HPF), and standard 2nd-order
 *   Biquad LPF / BPF / HPF filters.
 * - Click-free 1.0s fade-in, 0.5s fade-out, smooth cross-ramped preset transitions, per-sample
 *   volume smoothing, and `tanh` soft-clipping with -3dB headroom.
 */
object AmbientNoiseSynthesizer {
    private const val TAG = "AmbientNoiseSynth"
    private const val SAMPLE_RATE = 44100
    private const val CHUNK_FRAMES = 4096
    private const val FADE_IN_FRAMES = SAMPLE_RATE       // 1.0s smooth fade-in
    private const val FADE_OUT_FRAMES = SAMPLE_RATE / 2  // 0.5s smooth fade-out
    private const val HEADROOM_PEAK = 0.70710678         // -3 dBFS headroom ceiling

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
            // Allow the synthesis loop to complete its 0.5s fade-out cleanly without clicks.
        }
    }

    /**
     * Immediately stops and releases the active [AudioTrack] and worker thread without waiting
     * for the fade-out ramp. Used during lifecycle teardown (Service.onDestroy / ViewModel.onCleared).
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
        runCatching {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        }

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

        // Pre-allocate ALL buffers, PRNGs, filters, and transient voice states outside the loop.
        val pcmBuffer = ShortArray(CHUNK_FRAMES * 2)
        val rngL = XorShift64(0x5E3779B97F4A7C15L)
        val rngR = XorShift64(0x3F58476D1CE4E5B9L)
        val rngEvt = XorShift64(0x64D049BB133111EBL)

        val twoPi = 2.0 * PI
        val twoPiOverSr = twoPi / SAMPLE_RATE
        val fadeInStep = 1.0 / FADE_IN_FRAMES.toDouble()
        val fadeOutStep = 1.0 / FADE_OUT_FRAMES.toDouble()
        val presetFadeOutStep = 1.0 / FADE_OUT_FRAMES.toDouble()
        val presetFadeInStep = 1.0 / (SAMPLE_RATE * 0.65)

        // Independent stereo noise beds
        val pinkL = PaulKelletPinkFilter()
        val pinkR = PaulKelletPinkFilter()
        val brownL = DcBlockedBrownNoise()
        val brownR = DcBlockedBrownNoise()

        // Main stereo filter banks (re-tuned cleanly on preset transitions)
        val bedFilterL1 = BiquadFilter()
        val bedFilterR1 = BiquadFilter()
        val bedFilterL2 = BiquadFilter()
        val bedFilterR2 = BiquadFilter()
        val silkHpfL = BiquadFilter().apply { setHighPass(280.0, 0.707) }
        val silkHpfR = BiquadFilter().apply { setHighPass(280.0, 0.707) }
        val silkLpfL = BiquadFilter().apply { setLowPass(1280.0, 0.707) }
        val silkLpfR = BiquadFilter().apply { setLowPass(1340.0, 0.707) }

        // Raindrop transient voice (damped BPF noise burst, no harsh sine ping)
        val dropBpf = BiquadFilter().apply { setBandPass(1050.0, 3.0) }
        var dropEnv = 0.0
        var dropDecay = 0.999
        var dropPanL = 0.5
        var dropPanR = 0.5
        val rainDropProb = 2.2 / SAMPLE_RATE.toDouble()

        // Fireplace crackle voices (2 independent Poisson voices for organic wood crackles)
        val crackleFilter1 = BiquadFilter().apply { setBandPass(2600.0, 1.8) }
        var crackleEnv1 = 0.0
        var crackleDecay1 = 0.995
        var cracklePanL1 = 0.5
        var cracklePanR1 = 0.5

        val crackleFilter2 = BiquadFilter().apply { setHighPass(2800.0, 0.9) }
        var crackleEnv2 = 0.0
        var crackleDecay2 = 0.993
        var cracklePanL2 = 0.5
        var cracklePanR2 = 0.5

        // Fireplace rare muted ember pop voice
        val emberLpf = BiquadFilter().apply { setLowPass(190.0, 0.85) }
        var emberEnv = 0.0
        var emberDecay = 0.9985
        var emberPanL = 0.5
        var emberPanR = 0.5

        val crackleProb1 = 1.15 / SAMPLE_RATE.toDouble()
        val crackleProb2 = 0.75 / SAMPLE_RATE.toDouble()
        val emberProb = 0.22 / SAMPLE_RATE.toDouble()

        // Quiet Study subtle distant page/pencil rustle voice (soft attack + decay)
        val rustleBpf = BiquadFilter().apply { setBandPass(980.0, 0.95) }
        var rustleAge = 0
        var rustleTotalSamples = 0
        var rustleGain = 0.0
        var rustlePanL = 0.5
        var rustlePanR = 0.5
        val rustleProb = 0.16 / SAMPLE_RATE.toDouble()

        // Asynchronous ultra-slow LFO phases (zero mechanical periodicity)
        var lfoA = 0.2
        var lfoB = 1.7
        var lfoC = 3.1
        var lfoD = 4.6
        var lfoE = 0.9

        var masterFade = 0.0
        var presetFade = 1.0
        var presetSwitchingOut = false
        var activePreset = currentPreset
        var smoothedVol = targetVolume.toDouble().coerceIn(0.0, 1.0)

        fun configureFiltersForPreset(preset: AmbientSoundPreset) {
            bedFilterL1.resetState()
            bedFilterR1.resetState()
            bedFilterL2.resetState()
            bedFilterR2.resetState()
            dropEnv = 0.0
            crackleEnv1 = 0.0
            crackleEnv2 = 0.0
            emberEnv = 0.0
            rustleAge = 0
            rustleTotalSamples = 0

            when (preset) {
                AmbientSoundPreset.WARM_DEEP_RAIN -> {
                    bedFilterL1.setLowPass(325.0, 0.707)
                    bedFilterR1.setLowPass(350.0, 0.707)
                    bedFilterL2.setLowPass(620.0, 0.707)
                    bedFilterR2.setLowPass(650.0, 0.707)
                }
                AmbientSoundPreset.AMBIENT_PAD -> {
                    bedFilterL1.setLowPass(120.0, 0.75)
                    bedFilterR1.setLowPass(135.0, 0.75)
                    bedFilterL2.setLowPass(240.0, 0.707)
                    bedFilterR2.setLowPass(255.0, 0.707)
                }
                AmbientSoundPreset.LATE_NIGHT_BREEZE -> {
                    bedFilterL1.setBandPass(280.0, 1.45)
                    bedFilterR1.setBandPass(310.0, 1.65)
                    bedFilterL2.setLowPass(860.0, 0.707)
                    bedFilterR2.setLowPass(860.0, 0.707)
                }
                AmbientSoundPreset.QUIET_STUDY -> {
                    bedFilterL1.setLowPass(230.0, 0.707)
                    bedFilterR1.setLowPass(245.0, 0.707)
                    bedFilterL2.setLowPass(420.0, 0.707)
                    bedFilterR2.setLowPass(420.0, 0.707)
                }
            }
        }

        configureFiltersForPreset(activePreset)

        try {
            track.play()
            while ((playing || (stopping && masterFade > 0.0)) && !Thread.currentThread().isInterrupted) {
                val requestedPreset = currentPreset
                if (requestedPreset != activePreset && !presetSwitchingOut) {
                    presetSwitchingOut = true
                }

                val desiredVol = targetVolume.toDouble().coerceIn(0.0, 1.0)

                for (frame in 0 until CHUNK_FRAMES) {
                    // 1.0s fade-in on start, 0.5s fade-out on stop
                    if (stopping || !playing) {
                        masterFade -= fadeOutStep
                        if (masterFade < 0.0) masterFade = 0.0
                    } else {
                        masterFade += fadeInStep
                        if (masterFade > 1.0) masterFade = 1.0
                    }

                    // Click-free preset transition cross-ramp
                    if (presetSwitchingOut) {
                        presetFade -= presetFadeOutStep
                        if (presetFade <= 0.0) {
                            presetFade = 0.0
                            activePreset = currentPreset
                            configureFiltersForPreset(activePreset)
                            presetSwitchingOut = false
                        }
                    } else if (presetFade < 1.0) {
                        presetFade += presetFadeInStep
                        if (presetFade > 1.0) presetFade = 1.0
                    }

                    // Smooth volume slider tracking (zero zipper noise)
                    smoothedVol += (desiredVol - smoothedVol) * 0.0012

                    // Advance asynchronous ultra-slow LFOs
                    lfoA += 0.055 * twoPiOverSr
                    lfoB += 0.072 * twoPiOverSr
                    lfoC += 0.032 * twoPiOverSr
                    lfoD += 0.041 * twoPiOverSr
                    lfoE += 0.089 * twoPiOverSr
                    if (lfoA > twoPi) lfoA -= twoPi
                    if (lfoB > twoPi) lfoB -= twoPi
                    if (lfoC > twoPi) lfoC -= twoPi
                    if (lfoD > twoPi) lfoD -= twoPi
                    if (lfoE > twoPi) lfoE -= twoPi

                    val wL = rngL.nextDoubleSigned()
                    val wR = rngR.nextDoubleSigned()

                    var outL = 0.0
                    var outR = 0.0

                    when (activePreset) {
                        AmbientSoundPreset.WARM_DEEP_RAIN -> {
                            val bL = brownL.process(wL)
                            val bR = brownR.process(wR)
                            val pL = pinkL.process(wL)
                            val pR = pinkR.process(wR)

                            // Layer 1: Deep rain curtain (low-passed brown noise with slow async LFOs)
                            val swellL = 0.86 + 0.14 * sin(lfoA)
                            val swellR = 0.86 + 0.14 * sin(lfoB + 1.3)
                            val curtainL = bedFilterL2.process(bedFilterL1.process(bL * 1.55)) * swellL
                            val curtainR = bedFilterR2.process(bedFilterR1.process(bR * 1.55)) * swellR

                            // Layer 2: Soft mid-range rain silk (band-limited pink noise)
                            val silkModL = 0.82 + 0.18 * sin(lfoB * 0.9 + 0.6)
                            val silkModR = 0.82 + 0.18 * sin(lfoA * 1.15 + 2.4)
                            val silkL = silkLpfL.process(silkHpfL.process(pL)) * 0.42 * silkModL
                            val silkR = silkLpfR.process(silkHpfR.process(pR)) * 0.42 * silkModR

                            // Layer 3: Sparse Poisson-distributed damped BPF raindrop transients
                            if (dropEnv < 0.0005 && rngEvt.nextDoubleUnit() < rainDropProb) {
                                val cutoff = 700.0 + rngEvt.nextDoubleUnit() * 900.0
                                val decaySec = 0.012 + rngEvt.nextDoubleUnit() * 0.016
                                dropBpf.setBandPass(cutoff, 3.2)
                                dropDecay = exp(-1.0 / (decaySec * SAMPLE_RATE))
                                dropEnv = 0.10 + rngEvt.nextDoubleUnit() * 0.12
                                val pan = 0.18 + rngEvt.nextDoubleUnit() * 0.64
                                dropPanL = cos(pan * PI * 0.5)
                                dropPanR = sin(pan * PI * 0.5)
                            }
                            var dropSample = 0.0
                            if (dropEnv >= 0.0005) {
                                dropSample = dropBpf.process(rngEvt.nextDoubleSigned()) * dropEnv
                                dropEnv *= dropDecay
                            }

                            outL = curtainL + silkL + dropSample * dropPanL
                            outR = curtainR + silkR + dropSample * dropPanR
                        }

                        AmbientSoundPreset.AMBIENT_PAD -> {
                            // 暖炉微火: Deep flickering low-pass brown hearth bed + sparse wood crackles
                            val bL = brownL.process(wL)
                            val bR = brownR.process(wR)
                            val pL = pinkL.process(wL)
                            val pR = pinkR.process(wR)

                            // Irregular multi-sine flicker (60Hz - 180Hz) updated every 64 samples
                            if ((frame and 63) == 0) {
                                val flickerL = 0.5 + 0.25 * sin(lfoA * 2.1) +
                                    0.15 * sin(lfoE * 3.0) + 0.10 * sin(lfoB * 6.2)
                                val flickerR = 0.5 + 0.25 * sin(lfoB * 2.1 + 1.1) +
                                    0.15 * sin(lfoE * 2.8 + 2.2) + 0.10 * sin(lfoA * 5.9 + 0.7)
                                val fcL = 65.0 + 110.0 * flickerL.coerceIn(0.0, 1.0)
                                val fcR = 65.0 + 110.0 * flickerR.coerceIn(0.0, 1.0)
                                bedFilterL1.setLowPass(fcL, 0.78)
                                bedFilterR1.setLowPass(fcR, 0.78)
                            }

                            val hearthL = bedFilterL1.process(bL * 1.95) + bedFilterL2.process(pL * 0.18)
                            val hearthR = bedFilterR1.process(bR * 1.95) + bedFilterR2.process(pR * 0.18)
                            val glowL = 0.84 + 0.16 * sin(lfoA * 1.8 + 0.4)
                            val glowR = 0.84 + 0.16 * sin(lfoB * 1.9 + 1.9)

                            // Sparse Poisson dry wood crackle voice 1 (2-14ms BPF burst, 1.5-5kHz)
                            if (crackleEnv1 < 0.0006 && rngEvt.nextDoubleUnit() < crackleProb1) {
                                val cutoff = 1550.0 + rngEvt.nextDoubleUnit() * 3450.0
                                val decaySec = 0.002 + rngEvt.nextDoubleUnit() * 0.012
                                crackleFilter1.setBandPass(cutoff, 1.4 + rngEvt.nextDoubleUnit() * 1.0)
                                crackleDecay1 = exp(-1.0 / (decaySec * SAMPLE_RATE))
                                crackleEnv1 = 0.12 + rngEvt.nextDoubleUnit() * 0.22
                                val pan = 0.15 + rngEvt.nextDoubleUnit() * 0.70
                                cracklePanL1 = cos(pan * PI * 0.5)
                                cracklePanR1 = sin(pan * PI * 0.5)
                            }
                            var crackle1 = 0.0
                            if (crackleEnv1 >= 0.0006) {
                                crackle1 = crackleFilter1.process(rngEvt.nextDoubleSigned()) * crackleEnv1
                                crackleEnv1 *= crackleDecay1
                            }

                            // Sparse Poisson dry wood crackle voice 2 (sharp crisp HPF spark, 2-8ms)
                            if (crackleEnv2 < 0.0006 && rngEvt.nextDoubleUnit() < crackleProb2) {
                                val cutoff = 2200.0 + rngEvt.nextDoubleUnit() * 2800.0
                                val decaySec = 0.002 + rngEvt.nextDoubleUnit() * 0.006
                                crackleFilter2.setHighPass(cutoff, 0.9)
                                crackleDecay2 = exp(-1.0 / (decaySec * SAMPLE_RATE))
                                crackleEnv2 = 0.07 + rngEvt.nextDoubleUnit() * 0.13
                                val pan = 0.15 + rngEvt.nextDoubleUnit() * 0.70
                                cracklePanL2 = cos(pan * PI * 0.5)
                                cracklePanR2 = sin(pan * PI * 0.5)
                            }
                            var crackle2 = 0.0
                            if (crackleEnv2 >= 0.0006) {
                                crackle2 = crackleFilter2.process(rngEvt.nextDoubleSigned()) * crackleEnv2
                                crackleEnv2 *= crackleDecay2
                            }

                            // Rare deeper muted ember pop (140-260Hz soft thump)
                            if (emberEnv < 0.0005 && rngEvt.nextDoubleUnit() < emberProb) {
                                val cutoff = 140.0 + rngEvt.nextDoubleUnit() * 120.0
                                val decaySec = 0.018 + rngEvt.nextDoubleUnit() * 0.017
                                emberLpf.setLowPass(cutoff, 0.9)
                                emberDecay = exp(-1.0 / (decaySec * SAMPLE_RATE))
                                emberEnv = 0.22 + rngEvt.nextDoubleUnit() * 0.18
                                val pan = 0.25 + rngEvt.nextDoubleUnit() * 0.50
                                emberPanL = cos(pan * PI * 0.5)
                                emberPanR = sin(pan * PI * 0.5)
                            }
                            var emberSample = 0.0
                            if (emberEnv >= 0.0005) {
                                emberSample = emberLpf.process(rngEvt.nextDoubleSigned()) * emberEnv
                                emberEnv *= emberDecay
                            }

                            outL = hearthL * glowL +
                                crackle1 * cracklePanL1 + crackle2 * cracklePanL2 + emberSample * emberPanL
                            outR = hearthR * glowR +
                                crackle1 * cracklePanR1 + crackle2 * cracklePanR2 + emberSample * emberPanR
                        }

                        AmbientSoundPreset.LATE_NIGHT_BREEZE -> {
                            // Decorrelated pink+brown through two low-Q BPFs drifting asynchronously 160-480Hz
                            val bL = brownL.process(wL)
                            val bR = brownR.process(wR)
                            val pL = pinkL.process(wL)
                            val pR = pinkR.process(wR)

                            val driftL = 0.5 + 0.30 * sin(lfoC) + 0.20 * sin(lfoB)
                            val driftR = 0.5 + 0.30 * sin(lfoD + 1.4) + 0.20 * sin(lfoE + 0.5)

                            if ((frame and 63) == 0) {
                                val fcL = 160.0 + 320.0 * driftL.coerceIn(0.0, 1.0)
                                val fcR = 160.0 + 320.0 * driftR.coerceIn(0.0, 1.0)
                                bedFilterL1.setBandPass(fcL, 1.45)
                                bedFilterR1.setBandPass(fcR, 1.65)
                            }

                            val srcL = pL * 0.65 + bL * 0.95
                            val srcR = pR * 0.65 + bR * 0.95

                            val windL = bedFilterL2.process(bedFilterL1.process(srcL))
                            val windR = bedFilterR2.process(bedFilterR1.process(srcR))

                            val gustL = 0.72 + 0.34 * driftL
                            val gustR = 0.72 + 0.34 * driftR

                            outL = windL * gustL * 1.45
                            outR = windR * gustR * 1.45
                        }

                        AmbientSoundPreset.QUIET_STUDY -> {
                            // Ultra-soft warm room air + ultra-sparse gentle page/pencil rustles
                            val bL = brownL.process(wL)
                            val bR = brownR.process(wR)
                            val pL = pinkL.process(wL)
                            val pR = pinkR.process(wR)

                            val roomL = bedFilterL2.process(bedFilterL1.process(bL * 0.72 + pL * 0.08))
                            val roomR = bedFilterR2.process(bedFilterR1.process(bR * 0.72 + pR * 0.08))

                            val breathL = 0.90 + 0.10 * sin(lfoC * 1.4)
                            val breathR = 0.90 + 0.10 * sin(lfoD * 1.3 + 2.0)

                            // Ultra-sparse gentle wideband rustle (soft Hann-like attack/release envelope)
                            if (rustleTotalSamples == 0 && rngEvt.nextDoubleUnit() < rustleProb) {
                                val cutoff = 650.0 + rngEvt.nextDoubleUnit() * 880.0
                                rustleBpf.setBandPass(cutoff, 0.95)
                                rustleTotalSamples = ((0.065 + rngEvt.nextDoubleUnit() * 0.075) * SAMPLE_RATE).toInt()
                                rustleAge = 0
                                rustleGain = 0.055 + rngEvt.nextDoubleUnit() * 0.055
                                val pan = 0.20 + rngEvt.nextDoubleUnit() * 0.60
                                rustlePanL = cos(pan * PI * 0.5)
                                rustlePanR = sin(pan * PI * 0.5)
                            }
                            var rustleSample = 0.0
                            if (rustleTotalSamples > 0) {
                                val u = rustleAge.toDouble() / rustleTotalSamples.toDouble()
                                // Soft bell envelope: zero click on attack and release
                                val env = 0.5 - 0.5 * cos(twoPi * u)
                                val softNoise = rustleBpf.process(rngEvt.nextDoubleSigned())
                                rustleSample = softNoise * env * rustleGain
                                rustleAge++
                                if (rustleAge >= rustleTotalSamples) {
                                    rustleTotalSamples = 0
                                    rustleAge = 0
                                }
                            }

                            outL = roomL * breathL + rustleSample * rustlePanL
                            outR = roomR * breathR + rustleSample * rustlePanR
                        }
                    }

                    // Smooth S-curve shaping for master & preset envelopes
                    val shapedMaster = masterFade * masterFade * (3.0 - 2.0 * masterFade)
                    val shapedPreset = presetFade * presetFade * (3.0 - 2.0 * presetFade)
                    val finalGain = smoothedVol * 0.72 * shapedMaster * shapedPreset

                    // Soft tanh saturation with -3dB headroom ceiling
                    val sampleL = HEADROOM_PEAK * tanh(outL * finalGain)
                    val sampleR = HEADROOM_PEAK * tanh(outR * finalGain)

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

                if (stopping && masterFade <= 0.0001) {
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

    /** Allocation-free 64-bit XorShift PRNG for independent stereo decorrelation. */
    private class XorShift64(initialSeed: Long) {
        private var state: Long = if (initialSeed != 0L) initialSeed else 0x2545F4914F6CDD1DL

        private fun nextLong(): Long {
            var x = state
            x = x xor (x shl 13)
            x = x xor (x ushr 7)
            x = x xor (x shl 17)
            state = x
            return x
        }

        /** Uniform random in [0.0, 1.0). */
        fun nextDoubleUnit(): Double {
            return ((nextLong() ushr 11) * (1.0 / (1L shl 53).toDouble()))
        }

        /** Uniform random in [-1.0, 1.0). */
        fun nextDoubleSigned(): Double {
            return nextDoubleUnit() * 2.0 - 1.0
        }
    }

    /** Paul Kellet 7-pole pink noise filter (-3 dB/octave). */
    private class PaulKelletPinkFilter {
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

    /** Leaky brown-noise integrator paired with a 1st-order ~15Hz DC-blocking high-pass filter. */
    private class DcBlockedBrownNoise {
        private var integrator = 0.0
        private var lastIn = 0.0
        private var lastOut = 0.0

        fun process(white: Double): Double {
            integrator = (integrator + white * 0.025) * 0.9972
            if (integrator > 1.25) integrator = 1.25 else if (integrator < -1.25) integrator = -1.25
            val dcBlocked = integrator - lastIn + 0.9978 * lastOut
            lastIn = integrator
            lastOut = dcBlocked
            return dcBlocked
        }
    }

    /** Standard RBJ 2nd-order Biquad filter supporting LPF, BPF (constant-skirt), and HPF modes. */
    private class BiquadFilter {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var z1 = 0.0
        private var z2 = 0.0

        fun resetState() {
            z1 = 0.0
            z2 = 0.0
        }

        fun setLowPass(cutoffHz: Double, q: Double = 0.70710678) {
            val fc = cutoffHz.coerceIn(40.0, 14000.0)
            val w0 = 2.0 * PI * fc / SAMPLE_RATE
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * q.coerceAtLeast(0.2))
            val a0 = 1.0 + alpha
            b0 = ((1.0 - cosW0) * 0.5) / a0
            b1 = (1.0 - cosW0) / a0
            b2 = b0
            a1 = (-2.0 * cosW0) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun setHighPass(cutoffHz: Double, q: Double = 0.70710678) {
            val fc = cutoffHz.coerceIn(40.0, 14000.0)
            val w0 = 2.0 * PI * fc / SAMPLE_RATE
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * q.coerceAtLeast(0.2))
            val a0 = 1.0 + alpha
            b0 = ((1.0 + cosW0) * 0.5) / a0
            b1 = (-(1.0 + cosW0)) / a0
            b2 = b0
            a1 = (-2.0 * cosW0) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun setBandPass(centerHz: Double, q: Double = 1.5) {
            val fc = centerHz.coerceIn(60.0, 14000.0)
            val w0 = 2.0 * PI * fc / SAMPLE_RATE
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * q.coerceAtLeast(0.2))
            val a0 = 1.0 + alpha
            b0 = alpha / a0
            b1 = 0.0
            b2 = -alpha / a0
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
 * Unified Ambient Audio Controller bridging:
 * 1. Optional pre-bundled `res/raw/ambient_*` audio assets (checked dynamically via `getIdentifier`)
 * 2. Built-in procedural [AmbientNoiseSynthesizer] DSP engine (zero-size fallback)
 * 3. User-imported SAF local audio files
 *
 * All [MediaPlayer]-backed playback (local SAF tracks and optional `res/raw/` tracks) uses a
 * **dual-MediaPlayer (A/B alternating) equal-power crossfade** (~1.8s) whenever track duration
 * exceeds 6 seconds, eliminating audible loop-seam pauses and clicks. Short clips (<= 6s) fall
 * back gracefully to standard native looping.
 */
object PomodoroAmbientAudioController {
    private const val TAG = "PomodoroAudioCtrl"
    private const val CROSSFADE_DURATION_MS = 1800L
    private const val PRE_PREPARE_LEAD_MS = 3500L
    private const val MIN_CROSSFADE_TRACK_DURATION_MS = 6000
    private const val MONITOR_INTERVAL_MS = 120L
    private const val CROSSFADE_STEP_MS = 40L

    private sealed class AudioSource {
        data class LocalUri(val uriString: String) : AudioSource()
        data class RawResource(@RawRes val resId: Int) : AudioSource()
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var appContextRef: Context? = null
    private var activeSource: AudioSource? = null
    private var activePlayer: MediaPlayer? = null
    private var standbyPlayer: MediaPlayer? = null
    private var standbyPrepared: Boolean = false
    private var isCrossfading: Boolean = false
    private var crossfadeProgress: Float = 0f
    private var generationToken: Long = 0L
    private var targetVolume: Float = 0.65f
    private var activeErrorCallback: ((String) -> Unit)? = null

    private var fadeRunnable: Runnable? = null
    private var monitorRunnable: Runnable? = null
    private var crossfadeRunnable: Runnable? = null

    fun isPlaying(): Boolean {
        val activeMp = runCatching { activePlayer?.isPlaying == true }.getOrDefault(false)
        val standbyMp = runCatching { standbyPlayer?.isPlaying == true }.getOrDefault(false)
        return AmbientNoiseSynthesizer.isPlaying() || activeMp || standbyMp
    }

    /**
     * Starts a built-in soundscape. If a matching `res/raw/ambient_*.ogg|mp3|wav` asset exists,
     * plays it through the dual-MediaPlayer equal-power seamless looper; otherwise seamlessly
     * synthesizes it in real time via [AmbientNoiseSynthesizer].
     */
    fun startBuiltIn(context: Context, preset: AmbientSoundPreset, volume: Float) {
        val appContext = context.applicationContext
        targetVolume = volume.coerceIn(0f, 1f)
        val rawResId = runCatching {
            appContext.resources.getIdentifier(preset.rawResName, "raw", appContext.packageName)
        }.getOrDefault(0)

        if (rawResId != 0) {
            AmbientNoiseSynthesizer.stop()
            startSeamlessSource(
                context = appContext,
                source = AudioSource.RawResource(rawResId),
                volume = targetVolume,
                onError = {
                    // Graceful fallback to DSP synthesizer if raw resource fails to decode
                    AmbientNoiseSynthesizer.start(preset, targetVolume)
                }
            )
        } else {
            stopDualPlayersImmediate()
            AmbientNoiseSynthesizer.start(preset, targetVolume)
        }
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

        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
        if (uri == null) {
            stopDualPlayersImmediate()
            onError("本地音频路径无效，已停止播放")
            return
        }

        startSeamlessSource(
            context = appContext,
            source = AudioSource.LocalUri(uriString),
            volume = targetVolume,
            onError = onError
        )
    }

    private fun startSeamlessSource(
        context: Context,
        source: AudioSource,
        volume: Float,
        onError: (String) -> Unit
    ) {
        val appContext = context.applicationContext
        appContextRef = appContext
        targetVolume = volume.coerceIn(0f, 1f)
        activeErrorCallback = onError

        val existing = activePlayer
        if (existing != null && activeSource == source && !isCrossfading) {
            runCatching {
                if (!existing.isPlaying) {
                    existing.setVolume(0f, 0f)
                    existing.start()
                    fadeSinglePlayerVolume(existing, 0f, targetVolume, 550L)
                    scheduleLoopMonitor(generationToken)
                } else {
                    existing.setVolume(targetVolume, targetVolume)
                }
                return
            }
        }

        stopDualPlayersImmediate()
        val token = ++generationToken
        activeSource = source

        val player = createConfiguredPlayer(
            context = appContext,
            source = source,
            token = token,
            onPrepared = { mp ->
                if (token != generationToken || activePlayer !== mp) {
                    safeReleasePlayer(mp)
                    return@createConfiguredPlayer
                }
                val duration = runCatching { mp.duration }.getOrDefault(-1)
                val useCrossfade = duration > MIN_CROSSFADE_TRACK_DURATION_MS
                runCatching {
                    mp.isLooping = !useCrossfade
                    mp.setVolume(0f, 0f)
                    mp.start()
                    fadeSinglePlayerVolume(mp, 0f, targetVolume, 600L)
                    if (useCrossfade) {
                        scheduleLoopMonitor(token)
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Failed to start prepared MediaPlayer", err)
                    stopDualPlayersImmediate()
                    onError("无法播放该本地音频文件")
                }
            },
            onError = {
                if (token == generationToken) {
                    stopDualPlayersImmediate()
                    onError("音频文件读取失败，请确认文件未被移动或删除")
                }
            }
        )

        if (player == null) {
            stopDualPlayersImmediate()
            onError("无法读取所选本地音频，请重新导入")
            return
        }
        activePlayer = player
    }

    private fun createConfiguredPlayer(
        context: Context,
        source: AudioSource,
        token: Long,
        onPrepared: (MediaPlayer) -> Unit,
        onError: () -> Unit
    ): MediaPlayer? {
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            when (source) {
                is AudioSource.LocalUri -> {
                    mp.setDataSource(context, Uri.parse(source.uriString))
                }
                is AudioSource.RawResource -> {
                    context.resources.openRawResourceFd(source.resId).use { afd ->
                        mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    }
                }
            }
            mp.setOnPreparedListener { prepared ->
                if (token != generationToken) {
                    safeReleasePlayer(prepared)
                } else {
                    onPrepared(prepared)
                }
            }
            mp.setOnErrorListener { failed, _, _ ->
                safeReleasePlayer(failed)
                onError()
                true
            }
            mp.prepareAsync()
            mp
        } catch (e: Exception) {
            Log.w(TAG, "Failed to configure MediaPlayer for source=$source", e)
            safeReleasePlayer(mp)
            null
        }
    }

    private fun scheduleLoopMonitor(token: Long) {
        cancelMonitor()
        val runnable = object : Runnable {
            override fun run() {
                if (token != generationToken) return
                val current = activePlayer ?: return
                val playingNow = runCatching { current.isPlaying }.getOrDefault(false)
                if (!playingNow) {
                    monitorRunnable = null
                    return
                }

                val duration = runCatching { current.duration }.getOrDefault(-1)
                val position = runCatching { current.currentPosition }.getOrDefault(0)
                if (duration <= MIN_CROSSFADE_TRACK_DURATION_MS) {
                    runCatching { current.isLooping = true }
                    monitorRunnable = null
                    return
                }

                val remainingMs = (duration - position).toLong()
                if (!isCrossfading) {
                    if (remainingMs <= PRE_PREPARE_LEAD_MS && standbyPlayer == null) {
                        prepareStandbyPlayer(token)
                    }
                    if (remainingMs <= CROSSFADE_DURATION_MS && standbyPlayer != null && standbyPrepared) {
                        beginEqualPowerCrossfade(token)
                        return
                    }
                }

                mainHandler.postDelayed(this, MONITOR_INTERVAL_MS)
            }
        }
        monitorRunnable = runnable
        mainHandler.postDelayed(runnable, MONITOR_INTERVAL_MS)
    }

    private fun prepareStandbyPlayer(token: Long) {
        val ctx = appContextRef ?: return
        val source = activeSource ?: return
        standbyPrepared = false
        val next = createConfiguredPlayer(
            context = ctx,
            source = source,
            token = token,
            onPrepared = { mp ->
                if (token != generationToken || standbyPlayer !== mp) {
                    safeReleasePlayer(mp)
                    return@createConfiguredPlayer
                }
                standbyPrepared = true
                runCatching {
                    mp.isLooping = false
                    mp.setVolume(0f, 0f)
                }
            },
            onError = {
                if (token == generationToken) {
                    standbyPlayer?.let { safeReleasePlayer(it) }
                    standbyPlayer = null
                    standbyPrepared = false
                    // Keep active playback alive by falling back to native looping
                    runCatching { activePlayer?.isLooping = true }
                }
            }
        )
        standbyPlayer = next
    }

    private fun beginEqualPowerCrossfade(token: Long) {
        val outgoing = activePlayer ?: return
        val incoming = standbyPlayer ?: return
        if (!standbyPrepared) return

        cancelFade()
        cancelCrossfade()
        isCrossfading = true
        crossfadeProgress = 0f

        val startedIncoming = runCatching {
            incoming.setVolume(0f, 0f)
            incoming.start()
            true
        }.getOrDefault(false)

        if (!startedIncoming) {
            safeReleasePlayer(incoming)
            standbyPlayer = null
            standbyPrepared = false
            isCrossfading = false
            runCatching { outgoing.isLooping = true }
            return
        }

        val totalSteps = (CROSSFADE_DURATION_MS / CROSSFADE_STEP_MS).toInt().coerceAtLeast(10)
        var step = 0
        val runnable = object : Runnable {
            override fun run() {
                if (token != generationToken || activePlayer !== outgoing || standbyPlayer !== incoming) {
                    return
                }
                step++
                val progress = (step.toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f)
                crossfadeProgress = progress
                val (outGain, inGain) = computeEqualPowerCrossfadeGains(progress)
                val vol = targetVolume

                runCatching { outgoing.setVolume(outGain * vol, outGain * vol) }
                runCatching { incoming.setVolume(inGain * vol, inGain * vol) }

                if (step < totalSteps) {
                    mainHandler.postDelayed(this, CROSSFADE_STEP_MS)
                } else {
                    crossfadeRunnable = null
                    isCrossfading = false
                    crossfadeProgress = 0f
                    activePlayer = incoming
                    standbyPlayer = null
                    standbyPrepared = false
                    runCatching { incoming.setVolume(targetVolume, targetVolume) }
                    safeReleasePlayer(outgoing)
                    scheduleLoopMonitor(token)
                }
            }
        }
        crossfadeRunnable = runnable
        mainHandler.post(runnable)
    }

    fun setVolume(volume: Float) {
        val safe = volume.coerceIn(0f, 1f)
        targetVolume = safe
        AmbientNoiseSynthesizer.setVolume(safe)
        cancelFade()
        if (isCrossfading) {
            val (outGain, inGain) = computeEqualPowerCrossfadeGains(crossfadeProgress)
            runCatching { activePlayer?.setVolume(outGain * safe, outGain * safe) }
            runCatching { standbyPlayer?.setVolume(inGain * safe, inGain * safe) }
        } else {
            runCatching { activePlayer?.setVolume(safe, safe) }
        }
    }

    fun stopAll() {
        AmbientNoiseSynthesizer.stop()
        cancelMonitor()
        cancelCrossfade()
        isCrossfading = false

        standbyPlayer?.let { safeReleasePlayer(it) }
        standbyPlayer = null
        standbyPrepared = false

        val mp = activePlayer ?: return
        val currentlyPlaying = runCatching { mp.isPlaying }.getOrDefault(false)
        if (!currentlyPlaying) {
            stopDualPlayersImmediate()
            return
        }
        val token = generationToken
        fadeSinglePlayerVolume(mp, targetVolume, 0f, 480L) {
            if (token == generationToken && activePlayer === mp) {
                stopDualPlayersImmediate()
            }
        }
    }

    /**
     * Immediately stops and releases both procedural [AudioTrack] and dual [MediaPlayer] (A/B)
     * resources without fade-out delay (used in Service.onDestroy / ViewModel.onCleared).
     */
    fun releaseAllImmediate() {
        AmbientNoiseSynthesizer.releaseImmediate()
        stopDualPlayersImmediate()
    }

    private fun stopDualPlayersImmediate() {
        generationToken++
        cancelFade()
        cancelMonitor()
        cancelCrossfade()
        isCrossfading = false
        crossfadeProgress = 0f
        standbyPrepared = false
        activeSource = null
        activeErrorCallback = null

        val p1 = activePlayer
        val p2 = standbyPlayer
        activePlayer = null
        standbyPlayer = null
        if (p1 != null) safeReleasePlayer(p1)
        if (p2 != null) safeReleasePlayer(p2)
    }

    private fun safeReleasePlayer(mp: MediaPlayer) {
        runCatching {
            if (mp.isPlaying) mp.stop()
        }
        runCatching { mp.reset() }
        runCatching { mp.release() }
    }

    private fun cancelFade() {
        fadeRunnable?.let { mainHandler.removeCallbacks(it) }
        fadeRunnable = null
    }

    private fun cancelMonitor() {
        monitorRunnable?.let { mainHandler.removeCallbacks(it) }
        monitorRunnable = null
    }

    private fun cancelCrossfade() {
        crossfadeRunnable?.let { mainHandler.removeCallbacks(it) }
        crossfadeRunnable = null
    }

    private fun fadeSinglePlayerVolume(
        mp: MediaPlayer,
        fromVol: Float,
        toVol: Float,
        durationMs: Long,
        onComplete: (() -> Unit)? = null
    ) {
        cancelFade()
        val steps = 14
        val intervalMs = (durationMs / steps).coerceAtLeast(16L)
        var step = 0
        val runnable = object : Runnable {
            override fun run() {
                if (activePlayer !== mp) return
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
