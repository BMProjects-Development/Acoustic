package org.bmp.acoustic.client

class AcousticPlaybackTimeline(
    sampleRate: Int,
    totalSamples: Int,
    startSeconds: Float,
    endSeconds: Float,
    fadeInSeconds: Float,
    fadeOutSeconds: Float,
    private val repeatFadeInOnLoop: Boolean = true,
    private val repeatFadeOutOnLoop: Boolean = true,
) {
    val sampleRate: Int = sampleRate.coerceAtLeast(1)
    val totalSamples: Int = totalSamples.coerceAtLeast(0)
    val segmentStartSample: Int = secondsToSample(startSeconds).coerceIn(0, this.totalSamples)
    val segmentEndSample: Int = resolveEndSample(endSeconds).coerceIn(segmentStartSample, this.totalSamples)
    val segmentLengthSamples: Int = segmentEndSample - segmentStartSample
    val fadeInSamples: Int = secondsToSample(fadeInSeconds).coerceAtLeast(0)
    val fadeOutSamples: Int = secondsToSample(fadeOutSeconds).coerceAtLeast(0)

    fun volumeFactor(sample: Int, segmentIndex: Int = 0, isFinalSegment: Boolean = true): Float {
        val relativeSample = sample - segmentStartSample
        if (relativeSample !in 0 until segmentLengthSamples) return 0f

        var factor = 1f
        if (shouldApplyFadeIn(segmentIndex) && fadeInSamples > 0 && relativeSample < fadeInSamples) {
            factor = minOf(factor, relativeSample.toFloat() / fadeInSamples)
        }
        if (shouldApplyFadeOut(isFinalSegment) && fadeOutSamples > 0) {
            val remaining = (segmentLengthSamples - relativeSample - 1).coerceAtLeast(0)
            if (remaining < fadeOutSamples) {
                factor = minOf(factor, remaining.toFloat() / fadeOutSamples)
            }
        }
        return factor.coerceIn(0f, 1f)
    }

    fun finiteDurationSeconds(loopCount: Int): Float? {
        val normalizedLoopCount = loopCount.coerceAtLeast(0)
        if (normalizedLoopCount == 0) return null
        return segmentLengthSamples * normalizedLoopCount / sampleRate.toFloat()
    }

    private fun resolveEndSample(seconds: Float): Int =
        if (seconds.isFinite() && seconds > 0f) secondsToSample(seconds) else totalSamples

    private fun shouldApplyFadeIn(segmentIndex: Int): Boolean =
        repeatFadeInOnLoop || segmentIndex <= 0

    private fun shouldApplyFadeOut(isFinalSegment: Boolean): Boolean =
        repeatFadeOutOnLoop || isFinalSegment

    private fun secondsToSample(seconds: Float): Int {
        if (!seconds.isFinite() || seconds <= 0f) return 0
        return (seconds.toDouble() * sampleRate)
            .coerceIn(0.0, Int.MAX_VALUE.toDouble())
            .toInt()
    }
}

class AcousticLoopState(loopCount: Int) {
    private val loopCount = loopCount.coerceAtLeast(0)
    var completedRestarts: Int = 0
        private set
    var segmentIndex: Int = 0
        private set
    val isFinalSegment: Boolean
        get() = loopCount > 0 && segmentIndex >= loopCount - 1

    fun shouldRestart(): Boolean {
        if (loopCount > 0 && completedRestarts >= loopCount - 1) return false
        incrementRestartCounters()
        return true
    }

    private fun incrementRestartCounters() {
        if (completedRestarts < Int.MAX_VALUE) completedRestarts++
        if (segmentIndex < Int.MAX_VALUE) segmentIndex++
    }
}
