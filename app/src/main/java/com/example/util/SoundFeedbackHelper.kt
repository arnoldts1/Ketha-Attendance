package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Audio feedback helper for RFID and NFC card interactions.
 * - Plays high frequency tone (1800 Hz) for 400ms when a valid card is sensed & processed.
 * - Plays error tone (350 Hz buzz) for 400ms when a card is unknown, unaccepted (cooldown delay), or on error.
 */
object SoundFeedbackHelper {
    private const val TAG = "SoundFeedbackHelper"
    private const val SAMPLE_RATE = 44100
    const val TONE_DURATION_MS = 400

    private val audioScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val trackLock = Any()
    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var lastToneTime = 0L
    @Volatile
    private var lastToneType = 0 // 1 for high, 2 for error

    // High frequency tone for successful card sensing (~1800 Hz)
    private const val HIGH_FREQUENCY_HZ = 1800.0

    // Low error frequency tone for unknown card, delayed/cooldown, or errors (~320 Hz with sub-harmonic)
    private const val ERROR_FREQUENCY_HZ = 320.0

    private val highTonePcm: ByteArray by lazy {
        generateSineWavePcm(HIGH_FREQUENCY_HZ, TONE_DURATION_MS)
    }

    private val errorTonePcm: ByteArray by lazy {
        generateErrorTonePcm(ERROR_FREQUENCY_HZ, TONE_DURATION_MS)
    }

    /**
     * Plays a high frequency tone (1800 Hz) for 400ms when a card is recognized and accepted.
     */
    fun playHighFrequencyTone(context: Context? = null, durationMs: Int = TONE_DURATION_MS) {
        val now = System.currentTimeMillis()
        if (lastToneType == 1 && (now - lastToneTime) < 300L) {
            return
        }
        lastToneTime = now
        lastToneType = 1

        audioScope.launch {
            try {
                playPcmTone(highTonePcm, durationMs)
            } catch (e: Exception) {
                Log.w(TAG, "AudioTrack high tone failed, using ToneGenerator fallback: ${e.message}")
                fallbackTone(ToneGenerator.TONE_CDMA_HIGH_L, durationMs)
            }
        }
        context?.let { triggerHaptic(it, isError = false) }
    }

    /**
     * Plays an error tone (deeper frequency 320 Hz) for 400ms when a card is unknown, unaccepted due to delay/cooldown, or on failure.
     */
    fun playErrorTone(context: Context? = null, durationMs: Int = TONE_DURATION_MS) {
        val now = System.currentTimeMillis()
        if (lastToneType == 2 && (now - lastToneTime) < 300L) {
            return
        }
        lastToneTime = now
        lastToneType = 2

        audioScope.launch {
            try {
                playPcmTone(errorTonePcm, durationMs)
            } catch (e: Exception) {
                Log.w(TAG, "AudioTrack error tone failed, using ToneGenerator fallback: ${e.message}")
                fallbackTone(ToneGenerator.TONE_CDMA_LOW_L, durationMs)
            }
        }
        context?.let { triggerHaptic(it, isError = true) }
    }

    private fun playPcmTone(pcmData: ByteArray, durationMs: Int) {
        val minBufferSize = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = maxOf(minBufferSize, pcmData.size)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val audioFormat = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .build()

        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(audioAttributes)
            .setAudioFormat(audioFormat)
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        synchronized(trackLock) {
            try {
                activeTrack?.stop()
                activeTrack?.release()
            } catch (_: Exception) {}
            activeTrack = audioTrack
        }

        try {
            audioTrack.setVolume(1.0f)
        } catch (_: Exception) {}

        audioTrack.write(pcmData, 0, pcmData.size)
        audioTrack.play()

        try {
            Thread.sleep(durationMs.toLong() + 20L)
            synchronized(trackLock) {
                if (activeTrack == audioTrack) {
                    try {
                        audioTrack.stop()
                        audioTrack.release()
                    } catch (_: Exception) {}
                    activeTrack = null
                }
            }
        } catch (_: Exception) {
            try {
                audioTrack.release()
            } catch (_: Exception) {}
        }
    }

    private fun generateSineWavePcm(freq: Double, durationMs: Int): ByteArray {
        val totalSamples = (SAMPLE_RATE * (durationMs / 1000.0)).toInt()
        val pcm = ByteArray(totalSamples * 2)
        val fadeSamples = (SAMPLE_RATE * 0.015).toInt() // 15ms fade-in/fade-out to eliminate audio clicking

        for (i in 0 until totalSamples) {
            val angle = 2.0 * PI * i / (SAMPLE_RATE / freq)
            var sample = sin(angle)

            if (i < fadeSamples) {
                sample *= (i.toDouble() / fadeSamples)
            } else if (i > totalSamples - fadeSamples) {
                sample *= ((totalSamples - i).toDouble() / fadeSamples)
            }

            val pcmSample = (sample * 28000.0).toInt().coerceIn(-32768, 32767).toShort()
            pcm[i * 2] = (pcmSample.toInt() and 0xFF).toByte()
            pcm[i * 2 + 1] = ((pcmSample.toInt() shr 8) and 0xFF).toByte()
        }
        return pcm
    }

    private fun generateErrorTonePcm(primaryFreq: Double, durationMs: Int): ByteArray {
        val totalSamples = (SAMPLE_RATE * (durationMs / 1000.0)).toInt()
        val pcm = ByteArray(totalSamples * 2)
        val fadeSamples = (SAMPLE_RATE * 0.015).toInt()
        val secondaryFreq = primaryFreq * 0.78 // e.g. 350Hz & ~273Hz for distinct error texture

        for (i in 0 until totalSamples) {
            val sample1 = sin(2.0 * PI * i / (SAMPLE_RATE / primaryFreq))
            val sample2 = sin(2.0 * PI * i / (SAMPLE_RATE / secondaryFreq))
            var combined = (sample1 * 0.65 + sample2 * 0.35)

            // Shape with slight saturation for clear error buzz
            if (combined > 0.45) combined = 0.85 else if (combined < -0.45) combined = -0.85

            if (i < fadeSamples) {
                combined *= (i.toDouble() / fadeSamples)
            } else if (i > totalSamples - fadeSamples) {
                combined *= ((totalSamples - i).toDouble() / fadeSamples)
            }

            val pcmSample = (combined * 27000.0).toInt().coerceIn(-32768, 32767).toShort()
            pcm[i * 2] = (pcmSample.toInt() and 0xFF).toByte()
            pcm[i * 2 + 1] = ((pcmSample.toInt() shr 8) and 0xFF).toByte()
        }
        return pcm
    }

    private fun fallbackTone(toneType: Int, durationMs: Int) {
        try {
            val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100)
            toneGen.startTone(toneType, durationMs)
            Thread.sleep(durationMs.toLong() + 30L)
            toneGen.release()
        } catch (e: Exception) {
            Log.e(TAG, "ToneGenerator fallback error: ${e.message}")
        }
    }

    private fun triggerHaptic(context: Context, isError: Boolean) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    if (isError) {
                        val timings = longArrayOf(0, 140, 80, 160)
                        val amplitudes = intArrayOf(0, 255, 0, 255)
                        vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
                    } else {
                        vibrator.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
                    }
                } else {
                    @Suppress("DEPRECATION")
                    if (isError) {
                        vibrator.vibrate(longArrayOf(0, 140, 80, 160), -1)
                    } else {
                        vibrator.vibrate(120)
                    }
                }
            }
        } catch (_: Exception) {}
    }
}
