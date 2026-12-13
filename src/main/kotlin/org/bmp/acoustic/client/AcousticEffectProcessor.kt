package org.bmp.acoustic.client

import org.bmp.acoustic.AcousticEffects
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt

/** Stateful, interleaved PCM16 processing. Owned by the decoder under its playback lock. */
internal class AcousticEffectProcessor(
    private val sampleRate: Int,
    private val channels: Int,
    effects: AcousticEffects,
) {
    private val preset = effects.normalized()
    private val low = FloatArray(channels)
    private val high = FloatArray(channels)
    private val lowAlpha = coefficient(preset.lowPassHz)
    private val highAlpha = coefficient(preset.highPassHz)
    private val delay = if (preset.echoMix > 0f && preset.echoSeconds > 0f) {
        FloatArray((preset.echoSeconds * sampleRate).roundToInt().coerceAtLeast(1) * channels)
    } else null
    private var cursor = 0
    private var phase = 0.0
    private val phaseStep = 2 * PI * preset.tremoloHz / sampleRate
    private val gains = if (channels == 2) {
        floatArrayOf(1f - preset.balance.coerceAtLeast(0f), 1f + preset.balance.coerceAtMost(0f))
    } else floatArrayOf(1f)

    private fun coefficient(hz: Float): Float =
        (1.0 - exp(-2 * PI * minOf(hz, sampleRate * 0.49f) / sampleRate)).toFloat()

    fun process(samples: ShortBuffer) {
        if (preset == AcousticEffects.NONE) return
        var index = samples.position()
        while (index + channels <= samples.limit()) {
            val modulation = if (phaseStep > 0 && preset.tremoloDepth > 0f) {
                val gain = 1f - preset.tremoloDepth * (0.5f - 0.5f * cos(phase).toFloat())
                phase += phaseStep
                if (phase >= 2 * PI) phase -= 2 * PI
                gain
            } else 1f
            for (channel in 0 until channels) {
                var value = samples[index].toFloat()
                if (highAlpha > 0f) {
                    high[channel] += highAlpha * (value - high[channel])
                    value -= high[channel]
                }
                if (lowAlpha > 0f) {
                    low[channel] += lowAlpha * (value - low[channel])
                    value = low[channel]
                }
                if (delay != null) {
                    val delayed = delay[cursor]
                    delay[cursor] = value
                    if (++cursor == delay.size) cursor = 0
                    value += preset.echoMix * (delayed - value)
                }
                val output = (value * modulation * gains[channel]).roundToInt()
                samples.put(index++, output.coerceIn(-32768, 32767).toShort())
            }
        }
    }
}
