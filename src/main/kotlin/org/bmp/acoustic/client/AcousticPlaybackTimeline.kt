package org.bmp.acoustic.client

class AcousticPlaybackTimeline(
    sampleRate: Int,
    totalSamples: Int,
    startSeconds: Float,
    endSeconds: Float,
    fadeInSeconds: Float,
    fadeOutSeconds: Float,
) {
    val sampleRate: Int = sampleRate.coerceAtLeast(1)
    val totalSamples: Int = totalSamples.coerceAtLeast(0)
    val segmentStartSample: Int = secondsToSample(startSeconds).coerceIn(0, this.totalSamples)
    val segmentEndSample: Int = resolveEndSample(endSeconds).coerceIn(segmentStartSample, this.totalSamples)
    val segmentLengthSamples: Int = segmentEndSample - segmentStartSample
    val fadeInSamples: Int = secondsToSample(fadeInSeconds).coerceAtLeast(0)
    val fadeOutSamples: Int = secondsToSample(fadeOutSeconds).coerceAtLeast(0)

    fun volumeFactor(sample: Int): Float {
        val relativeSample = sample - segmentStartSample
        if (relativeSample !in 0 until segmentLengthSamples) return 0f

        var factor = 1f
        if (fadeInSamples > 0 && relativeSample < fadeInSamples) {
            factor = minOf(factor, relativeSample.toFloat() / fadeInSamples)
        }
        if (fadeOutSamples > 0) {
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

    fun shouldRestart(): Boolean {
        if (loopCount == 0) return true
        if (completedRestarts >= loopCount - 1) return false
        completedRestarts++
        return true
    }
}
