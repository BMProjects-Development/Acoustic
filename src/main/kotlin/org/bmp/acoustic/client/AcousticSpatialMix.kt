package org.bmp.acoustic.client

import net.minecraft.world.phys.Vec3
import org.bmp.acoustic.AcousticSpatialSettings
import org.bmp.acoustic.client.source.AcousticEmitterTransform
import kotlin.math.acos

/** OpenAL handles panning and distance. Apply only directionality and radial motion here. */
internal data class AcousticSpatialMix(val gain: Float, val pitch: Float) {
    companion object {
        val NEUTRAL = AcousticSpatialMix(1f, 1f)

        fun calculate(
            settings: AcousticSpatialSettings,
            source: AcousticEmitterTransform,
            listener: Vec3,
            listenerVelocity: Vec3,
        ): AcousticSpatialMix {
            val offset = listener.subtract(source.position)
            if (!offset.lengthSqr().isFinite() || offset.lengthSqr() < 1e-8) return NEUTRAL
            val axis = offset.normalize()
            val forward = settings.forward ?: source.forward
            val gain = if (settings.outerGain == 1f || forward == null ||
                !forward.lengthSqr().isFinite() || forward.lengthSqr() < 1e-8
            ) 1f else {
                val angle = Math.toDegrees(acos(axis.dot(forward.normalize()).coerceIn(-1.0, 1.0))).toFloat()
                when {
                    angle <= settings.innerDegrees -> 1f
                    angle >= settings.outerDegrees -> settings.outerGain
                    else -> {
                        val t = (angle - settings.innerDegrees) / (settings.outerDegrees - settings.innerDegrees)
                        1f + (settings.outerGain - 1f) * t
                    }
                }
            }
            fun radial(velocity: Vec3): Double {
                val speed = velocity.dot(axis) * 20.0 * settings.doppler
                return if (speed.isFinite()) speed.coerceIn(-171.5, 171.5) else 0.0
            }
            val pitch = (343.0 - radial(listenerVelocity)) / (343.0 - radial(source.velocity))
            return AcousticSpatialMix(gain, pitch.toFloat().coerceIn(0.5f, 2f))
        }
    }
}
