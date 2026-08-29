package org.bmp.acoustic.client.source

import net.minecraft.world.phys.Vec3
import org.bmp.acoustic.emitterResolveTimeoutTicks

internal data class AcousticEmitterChannelState(
    val position: Vec3 = Vec3.ZERO,
    val relative: Boolean = true,
    val attenuated: Boolean = false,
)

internal data class AcousticEmitterEvaluation(
    val lifecycle: AcousticEmitterState,
    val channelState: AcousticEmitterChannelState,
    val channelStateChanged: Boolean,
    val invalidPosition: Vec3? = null,
)

internal class AcousticEmitterStateMachine {
    var channelState = AcousticEmitterChannelState()
        private set

    fun apply(state: AcousticEmitterState): AcousticEmitterEvaluation {
        if (state is AcousticEmitterState.Available && !state.transform.position.isFinite()) {
            return AcousticEmitterEvaluation(
                lifecycle = AcousticEmitterState.TemporarilyUnavailable,
                channelState = channelState,
                channelStateChanged = false,
                invalidPosition = state.transform.position,
            )
        }

        val nextState = when (state) {
            AcousticEmitterState.Relative -> AcousticEmitterChannelState()
            is AcousticEmitterState.Available -> AcousticEmitterChannelState(
                position = state.transform.position,
                relative = false,
                attenuated = true,
            )
            AcousticEmitterState.Pending,
            AcousticEmitterState.TemporarilyUnavailable,
            AcousticEmitterState.Removed,
            -> null
        }

        val changed = nextState != null && nextState != channelState
        if (nextState != null) channelState = nextState
        return AcousticEmitterEvaluation(
            lifecycle = state,
            channelState = channelState,
            channelStateChanged = changed,
        )
    }
}

internal class AcousticSourceWait(timeoutSeconds: Float) {
    private val timeoutTicks = emitterResolveTimeoutTicks(timeoutSeconds)
    private var elapsedTicks = 0

    fun reset() {
        elapsedTicks = 0
    }

    fun hasExpired(advance: Boolean): Boolean {
        if (timeoutTicks == 0) return false
        if (advance && elapsedTicks < timeoutTicks) elapsedTicks++
        return elapsedTicks >= timeoutTicks
    }
}

private fun Vec3.isFinite(): Boolean = x.isFinite() && y.isFinite() && z.isFinite()
