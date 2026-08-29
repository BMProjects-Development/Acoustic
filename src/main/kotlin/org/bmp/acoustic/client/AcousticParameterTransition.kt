package org.bmp.acoustic.client

import org.bmp.acoustic.durationTicks

class AcousticParameterTransition(initialValue: Float) {
    var current: Float = initialValue
        private set

    private var startValue: Float = initialValue
    private var targetValue: Float = initialValue
    private var elapsedTicks: Int = 0
    private var durationTicks: Int = 0

    fun update(target: Float, transitionSeconds: Float) {
        val ticks = durationTicks(transitionSeconds)
        if (ticks <= 0) {
            current = target
            startValue = target
            targetValue = target
            elapsedTicks = 0
            durationTicks = 0
            return
        }

        startValue = current
        targetValue = target
        elapsedTicks = 0
        durationTicks = ticks
    }

    fun tick(): Float {
        if (durationTicks <= 0) return current

        elapsedTicks++
        val progress = (elapsedTicks.toFloat() / durationTicks).coerceIn(0f, 1f)
        current = startValue + (targetValue - startValue) * progress

        if (elapsedTicks >= durationTicks) {
            current = targetValue
            startValue = targetValue
            elapsedTicks = 0
            durationTicks = 0
        }

        return current
    }
}
