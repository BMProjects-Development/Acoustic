package org.bmp.acoustic

import kotlin.math.ceil

internal const val DEFAULT_SOUND_RANGE = 16f
internal const val DEFAULT_SOURCE_TIMEOUT = 10f

internal fun nonNegativeSeconds(seconds: Float): Float =
    if (seconds.isFinite()) seconds.coerceAtLeast(0f) else 0f

internal fun endOffsetSeconds(seconds: Float): Float =
    if (seconds.isFinite() && seconds >= 0f) seconds else -1f

internal fun unitVolume(volume: Float): Float =
    if (volume.isFinite()) volume.coerceAtLeast(0f) else 1f

internal fun playbackPitch(pitch: Float): Float =
    if (pitch.isFinite()) pitch.coerceIn(0.5f, 2f) else 1f

internal fun soundLoopCount(loopCount: Int): Int =
    if (loopCount >= 0) loopCount else 1

internal fun soundPriority(priority: Int): Int =
    priority.coerceAtLeast(0)

internal fun soundRange(distance: Float): Float =
    if (distance.isFinite() && distance > 0f) distance else DEFAULT_SOUND_RANGE

internal fun emitterResolveTimeout(seconds: Float): Float =
    if (seconds.isFinite() && seconds >= 0f) seconds else DEFAULT_SOURCE_TIMEOUT

internal fun durationTicks(seconds: Float): Int {
    if (!seconds.isFinite() || seconds <= 0f) return 0
    val ticks = seconds * 20f
    if (!ticks.isFinite() || ticks >= Int.MAX_VALUE.toFloat()) return Int.MAX_VALUE
    return ceil(ticks.toDouble()).toInt().coerceAtLeast(1)
}

internal fun emitterResolveTimeoutTicks(seconds: Float): Int {
    val normalized = emitterResolveTimeout(seconds)
    if (normalized == 0f) return 0
    return durationTicks(normalized)
}

data class AcousticFloatUpdate(
    val value: Float,
    val transition: Float,
)

data class AcousticPlaybackSettings(
    val loopCount: Int,
    val startOffset: Float,
    val endOffset: Float,
    val fadeIn: Float,
    val fadeOut: Float,
    val repeatFadeInOnLoop: Boolean = true,
    val repeatFadeOutOnLoop: Boolean = true,
) {
    fun updated(
        loopCount: Int? = null,
        startOffset: Float? = null,
        endOffset: Float? = null,
        fadeIn: Float? = null,
        fadeOut: Float? = null,
        repeatFadeInOnLoop: Boolean? = null,
        repeatFadeOutOnLoop: Boolean? = null,
    ): AcousticPlaybackSettings? {
        val next = copy(
            loopCount = loopCount?.let(::soundLoopCount) ?: this.loopCount,
            startOffset = startOffset?.let(::nonNegativeSeconds) ?: this.startOffset,
            endOffset = endOffset?.let(::endOffsetSeconds) ?: this.endOffset,
            fadeIn = fadeIn?.let(::nonNegativeSeconds) ?: this.fadeIn,
            fadeOut = fadeOut?.let(::nonNegativeSeconds) ?: this.fadeOut,
            repeatFadeInOnLoop = repeatFadeInOnLoop ?: this.repeatFadeInOnLoop,
            repeatFadeOutOnLoop = repeatFadeOutOnLoop ?: this.repeatFadeOutOnLoop,
        )
        return next.takeIf { it.hasValidRange() }
    }

    fun hasValidRange(): Boolean =
        endOffset !in 0f..startOffset

    companion object {
        fun from(payload: PlayAcousticSoundPayload) = AcousticPlaybackSettings(
            loopCount = soundLoopCount(payload.loopCount),
            startOffset = nonNegativeSeconds(payload.startOffset),
            endOffset = endOffsetSeconds(payload.endOffset),
            fadeIn = nonNegativeSeconds(payload.fadeIn),
            fadeOut = nonNegativeSeconds(payload.fadeOut),
            repeatFadeInOnLoop = payload.repeatFadeInOnLoop,
            repeatFadeOutOnLoop = payload.repeatFadeOutOnLoop,
        )
    }
}
