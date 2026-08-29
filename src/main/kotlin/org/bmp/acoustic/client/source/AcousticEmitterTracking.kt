package org.bmp.acoustic.client.source

import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.world.phys.Vec3

/**
 * World-space transform reported by a positional emitter. [position] controls
 * the current point source. [velocity] and [forward] are retained for custom
 * integrations and future directional/Doppler processing; Acoustic does not
 * currently apply them to OpenAL.
 */
data class AcousticEmitterTransform(
    val position: Vec3,
    val velocity: Vec3 = Vec3.ZERO,
    val forward: Vec3? = null,
)

/** Current lifecycle state of an emitter or attachment. */
sealed interface AcousticEmitterState {
    data object Relative : AcousticEmitterState

    data class Available(
        val transform: AcousticEmitterTransform,
    ) : AcousticEmitterState

    data object Pending : AcousticEmitterState

    data object TemporarilyUnavailable : AcousticEmitterState

    data object Removed : AcousticEmitterState
}

class AcousticEmitterContext internal constructor(
    val minecraft: Minecraft,
    val level: ClientLevel,
) {
    val partialTick: Float
        get() = minecraft.timer.getGameTimeDeltaPartialTick(true)
}

fun interface AcousticEmitterFactory<T : Any> {
    fun create(data: T, context: AcousticEmitterContext): AcousticEmitterTracker
}
