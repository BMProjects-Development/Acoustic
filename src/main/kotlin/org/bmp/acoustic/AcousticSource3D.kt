package org.bmp.acoustic

import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.Entity
import net.minecraft.world.phys.Vec3
import org.bmp.acoustic.source.AcousticEmitter
import org.bmp.acoustic.source.AcousticEmitters
import org.bmp.acoustic.source.AcousticEntityAnchor

/** Reusable world-space source. All configuration methods return a new source. */
class AcousticSource3D private constructor(
    val emitter: AcousticEmitter<*>,
    val range: Float = DEFAULT_SOUND_RANGE,
    val spatial: AcousticSpatialSettings = AcousticSpatialSettings(),
) {
    fun range(blocks: Float) = AcousticSource3D(emitter, soundRange(blocks), spatial)

    /** Sound speed is 343 blocks per second at strength 1. Zero disables Doppler. */
    @JvmOverloads
    fun doppler(strength: Float = 1f) =
        AcousticSource3D(emitter, range, spatial.copy(doppler = strength))

    /** Angles are measured from the forward axis. Uses entity or attachment orientation by default. */
    @JvmOverloads
    fun cone(innerDegrees: Float, outerDegrees: Float, outerGain: Float, forward: Vec3? = null) =
        AcousticSource3D(emitter, range, spatial.copy(
            innerDegrees = innerDegrees, outerDegrees = outerDegrees, outerGain = outerGain, forward = forward,
        ))

    companion object {
        @JvmStatic fun at(position: Vec3) = AcousticSource3D(AcousticEmitters.at(position))
        @JvmStatic fun at(x: Double, y: Double, z: Double) = at(Vec3(x, y, z))

        @JvmStatic @JvmOverloads
        fun follow(entity: Entity, anchor: AcousticEntityAnchor = AcousticEntityAnchor.CENTER) =
            AcousticSource3D(AcousticEmitters.entity(entity, anchor))

        @JvmStatic fun attachTo(id: ResourceLocation) = AcousticSource3D(AcousticEmitters.namedAttachment(id))

        @JvmStatic fun from(emitter: AcousticEmitter<*>): AcousticSource3D {
            require(emitter.type.id != AcousticEmitters.LISTENER_TYPE.id) { "A 3D source needs a world position" }
            return AcousticSource3D(emitter)
        }
    }
}

data class AcousticSpatialSettings @JvmOverloads constructor(
    val doppler: Float = 0f,
    val innerDegrees: Float = 0f,
    val outerDegrees: Float = 180f,
    val outerGain: Float = 1f,
    val forward: Vec3? = null,
) {
    init {
        require(doppler in 0f..4f) { "Doppler strength must be in 0..4" }
        require(innerDegrees in 0f..180f && outerDegrees in innerDegrees..180f) {
            "Cone angles must satisfy 0 <= inner <= outer <= 180"
        }
        require(outerGain in 0f..1f) { "Outer gain must be in 0..1" }
        require(forward == null || forward.lengthSqr().let { it.isFinite() && it >= 1e-8 }) {
            "Forward direction must be finite and non-zero"
        }
    }
}
