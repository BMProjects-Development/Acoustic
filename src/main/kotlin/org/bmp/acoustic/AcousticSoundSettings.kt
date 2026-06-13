package org.bmp.acoustic

internal fun nonNegativeSeconds(seconds: Float): Float =
    if (seconds.isFinite()) seconds.coerceAtLeast(0f) else 0f

internal fun endOffsetSeconds(seconds: Float): Float =
    if (seconds.isFinite() && seconds >= 0f) seconds else -1f

internal fun unitVolume(volume: Float): Float =
    if (volume.isFinite()) volume.coerceAtLeast(0f) else 1f

internal fun playbackPitch(pitch: Float): Float =
    if (pitch.isFinite()) pitch.coerceIn(0.5f, 2f) else 1f

internal fun soundLoopCount(loopCount: Int): Int =
    loopCount.coerceAtLeast(0)

internal fun soundPriority(priority: Int): Int =
    priority.coerceAtLeast(0)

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
