package org.bmp.acoustic

/** Immutable PCM effect preset. Zero disables each filter, echo or modulation. */
data class AcousticEffects @JvmOverloads constructor(
    val highPassHz: Float = 0f,
    val lowPassHz: Float = 0f,
    val balance: Float = 0f,
    val echoSeconds: Float = 0f,
    val echoMix: Float = 0f,
    val tremoloHz: Float = 0f,
    val tremoloDepth: Float = 0f,
) {
    fun highPass(hz: Float) = copy(highPassHz = hz).normalized()
    fun lowPass(hz: Float) = copy(lowPassHz = hz).normalized()
    fun balance(value: Float) = copy(balance = value).normalized()
    fun echo(seconds: Float, mix: Float) = copy(echoSeconds = seconds, echoMix = mix).normalized()
    fun tremolo(hz: Float, depth: Float) = copy(tremoloHz = hz, tremoloDepth = depth).normalized()

    internal fun normalized() = AcousticEffects(
        highPassHz.bounded(20_000f),
        lowPassHz.bounded(20_000f),
        balance.bounded(1f, -1f),
        echoSeconds.bounded(2f),
        echoMix.bounded(1f),
        tremoloHz.bounded(30f),
        tremoloDepth.bounded(1f),
    )

    private fun Float.bounded(max: Float, min: Float = 0f) =
        if (isFinite()) coerceIn(min, max) else 0f

    companion object {
        @JvmField val NONE = AcousticEffects()
        @JvmField val RADIO = AcousticEffects(highPassHz = 350f, lowPassHz = 3200f)
        @JvmField val UNDERWATER = AcousticEffects(lowPassHz = 700f)
        @JvmField val CAVE = AcousticEffects(lowPassHz = 6000f, echoSeconds = 0.22f, echoMix = 0.3f)
    }
}
