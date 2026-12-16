package com.vibeon.app.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class AudioMode(val label: String, val description: String) {
    Normal("Normal", "Original studio sound"),
    Clear("Clear", "Crisp vocals & high clarity"),
    Bass("Bass", "Deep punchy bass boost"),
    Spatial360("360", "360° spatial surround")
}

object AudioModeEngine {
    val processor: AudioModeProcessor = AudioModeProcessor()

    fun setMode(mode: AudioMode) {
        processor.setMode(mode)
    }

    fun currentMode(): AudioMode = processor.currentMode()
}

@UnstableApi
class AudioModeProcessor : BaseAudioProcessor() {
    @Volatile
    private var requestedMode: AudioMode = AudioMode.Normal
    private var activeMode: AudioMode = AudioMode.Normal

    private var sampleRate: Int = 44100
    private var channelCount: Int = 2
    private var encoding: Int = C.ENCODING_PCM_16BIT

    // Biquad filter banks (allocated per channel up to 2 channels)
    private val filterA = Array(2) { Biquad() }
    private val filterB = Array(2) { Biquad() }
    private val filterC = Array(2) { Biquad() }

    // 360° spatial reflection delay ring buffers (~50ms max)
    private var delayLeft = FloatArray(1)
    private var delayRight = FloatArray(1)
    private var delayWriteIndex = 0
    private var lpLeft = 0f
    private var lpRight = 0f

    fun setMode(mode: AudioMode) {
        requestedMode = mode
    }

    fun currentMode(): AudioMode = requestedMode

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        channelCount = inputAudioFormat.channelCount
        encoding = inputAudioFormat.encoding
        initBuffersAndFilters(requestedMode)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val mode = requestedMode
        if (mode != activeMode) {
            initBuffersAndFilters(mode)
        }

        val outputBuffer = replaceOutputBuffer(remaining)
        if (mode == AudioMode.Normal || (channelCount != 1 && channelCount != 2)) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        if (encoding == C.ENCODING_PCM_16BIT) {
            processPcm16(inputBuffer, outputBuffer, mode)
        } else {
            processPcmFloat(inputBuffer, outputBuffer, mode)
        }
        outputBuffer.flip()
    }

    private fun processPcm16(input: ByteBuffer, output: ByteBuffer, mode: AudioMode) {
        if (channelCount == 1) {
            while (input.remaining() >= 2) {
                val sample = input.short.toFloat() / 32768f
                val processed = processMonoSample(sample, mode)
                output.putShort((softLimit(processed) * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            }
        } else {
            while (input.remaining() >= 4) {
                val left = input.short.toFloat() / 32768f
                val right = input.short.toFloat() / 32768f
                val (outL, outR) = processStereoFrame(left, right, mode)
                output.putShort((softLimit(outL) * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                output.putShort((softLimit(outR) * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            }
        }
    }

    private fun processPcmFloat(input: ByteBuffer, output: ByteBuffer, mode: AudioMode) {
        if (channelCount == 1) {
            while (input.remaining() >= 4) {
                val sample = input.float
                output.putFloat(softLimit(processMonoSample(sample, mode)))
            }
        } else {
            while (input.remaining() >= 8) {
                val left = input.float
                val right = input.float
                val (outL, outR) = processStereoFrame(left, right, mode)
                output.putFloat(softLimit(outL))
                output.putFloat(softLimit(outR))
            }
        }
    }

    private fun processMonoSample(sample: Float, mode: AudioMode): Float = when (mode) {
        AudioMode.Normal -> sample
        AudioMode.Clear -> {
            val s = sample * 0.85f
            filterC[0].process(filterB[0].process(filterA[0].process(s)))
        }
        AudioMode.Bass -> {
            val s = sample * 0.64f
            filterB[0].process(filterA[0].process(s))
        }
        AudioMode.Spatial360 -> {
            val s = sample * 0.82f
            val eq = filterB[0].process(filterA[0].process(s))
            val len = delayLeft.size
            val tap1 = delayLeft[(delayWriteIndex - msToSamples(15) + len) % len]
            val tap2 = delayLeft[(delayWriteIndex - msToSamples(31) + len) % len]
            delayLeft[delayWriteIndex] = eq
            delayWriteIndex = (delayWriteIndex + 1) % len
            eq * 0.84f + tap1 * 0.18f + tap2 * 0.10f
        }
    }

    private fun processStereoFrame(left: Float, right: Float, mode: AudioMode): Pair<Float, Float> {
        return when (mode) {
            AudioMode.Normal -> left to right
            AudioMode.Clear -> {
                val l = filterC[0].process(filterB[0].process(filterA[0].process(left * 0.85f)))
                val r = filterC[1].process(filterB[1].process(filterA[1].process(right * 0.85f)))
                l to r
            }
            AudioMode.Bass -> {
                val l = filterB[0].process(filterA[0].process(left * 0.64f))
                val r = filterB[1].process(filterA[1].process(right * 0.64f))
                l to r
            }
            AudioMode.Spatial360 -> {
                val lEq = filterB[0].process(filterA[0].process(left * 0.82f))
                val rEq = filterB[1].process(filterA[1].process(right * 0.82f))

                // Mid/Side stereo widening opens up the soundstage.
                val mid = 0.5f * (lEq + rEq)
                val side = 0.5f * (lEq - rEq)
                val wideL = mid * 0.86f + side * 1.48f
                val wideR = mid * 0.86f - side * 1.48f

                // Cross-channel early reflections (Haas + ambient tail) for 360° depth.
                val len = delayLeft.size
                val rTap13 = delayRight[(delayWriteIndex - msToSamples(13) + len) % len]
                val lTap19 = delayLeft[(delayWriteIndex - msToSamples(19) + len) % len]
                val lTap29 = delayLeft[(delayWriteIndex - msToSamples(29) + len) % len]
                val rTap37 = delayRight[(delayWriteIndex - msToSamples(37) + len) % len]

                // One-pole low-pass damping on room reflections so highs stay natural.
                lpLeft = lpLeft + 0.35f * (rTap13 - lpLeft)
                lpRight = lpRight + 0.35f * (lTap19 - lpRight)

                delayLeft[delayWriteIndex] = wideL
                delayRight[delayWriteIndex] = wideR
                delayWriteIndex = (delayWriteIndex + 1) % len

                val outL = wideL * 0.84f + lpLeft * 0.22f + lTap29 * 0.11f
                val outR = wideR * 0.84f + lpRight * 0.22f + rTap37 * 0.11f
                outL to outR
            }
        }
    }

    private fun softLimit(x: Float): Float {
        val ax = abs(x)
        if (ax <= 0.88f) return x
        val sign = if (x >= 0f) 1f else -1f
        val excess = ax - 0.88f
        val compressed = 0.88f + (0.12f * excess) / (0.12f + excess)
        return sign * compressed.coerceAtMost(0.995f)
    }

    private fun initBuffersAndFilters(mode: AudioMode) {
        activeMode = mode
        val maxDelaySamples = msToSamples(45).coerceAtLeast(64)
        if (delayLeft.size != maxDelaySamples) {
            delayLeft = FloatArray(maxDelaySamples)
            delayRight = FloatArray(maxDelaySamples)
        } else {
            delayLeft.fill(0f)
            delayRight.fill(0f)
        }
        delayWriteIndex = 0
        lpLeft = 0f
        lpRight = 0f

        for (ch in 0..1) {
            filterA[ch].reset()
            filterB[ch].reset()
            filterC[ch].reset()
            when (mode) {
                AudioMode.Normal -> Unit
                AudioMode.Clear -> {
                    // Trim boxiness around 280 Hz, boost vocal presence & airy highs.
                    filterA[ch].configurePeaking(sampleRate, 280.0, 1.0, -2.0)
                    filterB[ch].configurePeaking(sampleRate, 3200.0, 0.9, 3.5)
                    filterC[ch].configureHighShelf(sampleRate, 8500.0, 0.707, 3.5)
                }
                AudioMode.Bass -> {
                    // Deep sub-bass shelf + warm punch at 160 Hz.
                    filterA[ch].configureLowShelf(sampleRate, 95.0, 0.707, 7.5)
                    filterB[ch].configurePeaking(sampleRate, 160.0, 1.1, 2.5)
                }
                AudioMode.Spatial360 -> {
                    // Subtle warm low & open air contour to support spatial reflections.
                    filterA[ch].configureLowShelf(sampleRate, 100.0, 0.707, 2.0)
                    filterB[ch].configureHighShelf(sampleRate, 9000.0, 0.707, 2.5)
                }
            }
        }
    }

    private fun msToSamples(ms: Int): Int = ((sampleRate * ms) / 1000).coerceAtLeast(1)

    override fun onFlush() {
        initBuffersAndFilters(requestedMode)
    }

    override fun onReset() {
        initBuffersAndFilters(requestedMode)
    }

    private class Biquad {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0

        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun reset() {
            x1 = 0.0
            x2 = 0.0
            y1 = 0.0
            y2 = 0.0
        }

        fun process(input: Float): Float {
            val x0 = input.toDouble()
            val y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x0
            y2 = y1
            y1 = y0
            return y0.toFloat()
        }

        fun configurePeaking(sampleRate: Int, freqHz: Double, q: Double, gainDb: Double) {
            val clampedFreq = freqHz.coerceIn(20.0, sampleRate * 0.45)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * clampedFreq / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)

            val rawB0 = 1.0 + alpha * a
            val rawB1 = -2.0 * cosW0
            val rawB2 = 1.0 - alpha * a
            val a0 = 1.0 + alpha / a
            val rawA1 = -2.0 * cosW0
            val rawA2 = 1.0 - alpha / a
            setNormalized(rawB0, rawB1, rawB2, a0, rawA1, rawA2)
        }

        fun configureLowShelf(sampleRate: Int, freqHz: Double, q: Double, gainDb: Double) {
            val clampedFreq = freqHz.coerceIn(20.0, sampleRate * 0.45)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * clampedFreq / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val sqrtA2Alpha = 2.0 * sqrt(a) * alpha

            val rawB0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + sqrtA2Alpha)
            val rawB1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
            val rawB2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - sqrtA2Alpha)
            val a0 = (a + 1.0) + (a - 1.0) * cosW0 + sqrtA2Alpha
            val rawA1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
            val rawA2 = (a + 1.0) + (a - 1.0) * cosW0 - sqrtA2Alpha
            setNormalized(rawB0, rawB1, rawB2, a0, rawA1, rawA2)
        }

        fun configureHighShelf(sampleRate: Int, freqHz: Double, q: Double, gainDb: Double) {
            val clampedFreq = freqHz.coerceIn(20.0, sampleRate * 0.45)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * clampedFreq / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val sqrtA2Alpha = 2.0 * sqrt(a) * alpha

            val rawB0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + sqrtA2Alpha)
            val rawB1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
            val rawB2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - sqrtA2Alpha)
            val a0 = (a + 1.0) - (a - 1.0) * cosW0 + sqrtA2Alpha
            val rawA1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
            val rawA2 = (a + 1.0) - (a - 1.0) * cosW0 - sqrtA2Alpha
            setNormalized(rawB0, rawB1, rawB2, a0, rawA1, rawA2)
        }

        private fun setNormalized(
            rawB0: Double,
            rawB1: Double,
            rawB2: Double,
            a0: Double,
            rawA1: Double,
            rawA2: Double
        ) {
            b0 = rawB0 / a0
            b1 = rawB1 / a0
            b2 = rawB2 / a0
            a1 = rawA1 / a0
            a2 = rawA2 / a0
        }
    }
}
