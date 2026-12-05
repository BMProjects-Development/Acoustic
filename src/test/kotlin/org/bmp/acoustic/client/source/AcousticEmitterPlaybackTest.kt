package org.bmp.acoustic.client.source

import com.mojang.serialization.Codec
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.phys.Vec3
import org.bmp.acoustic.source.AcousticEmitterType
import org.bmp.acoustic.source.AcousticEmitters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AcousticEmitterPlaybackTest {
    @Test
    fun `listener and custom independent sources work without a client level`() {
        val listener = AcousticEmitters.serialize(AcousticEmitters.listener())
        assertEquals(AcousticEmitterState.Relative, AcousticClientEmitters.create(listener)?.sample())

        val type = AcousticEmitterType(ResourceLocation.fromNamespaceAndPath("test", "menu"), Codec.STRING)
        AcousticClientEmitters.registerIndependent(type) { value ->
            AcousticEmitterTracker {
                if (value == "menu-track") AcousticEmitterState.Relative else AcousticEmitterState.Removed
            }
        }
        val emitter = AcousticEmitters.serialize(type.emitter("menu-track"))
        assertEquals(AcousticEmitterState.Relative, AcousticClientEmitters.create(emitter)?.sample())
    }

    @Test
    fun `switching from positional to listener clears the relative offset`() {
        val stateMachine = AcousticEmitterStateMachine()

        val positional = stateMachine.apply(
            AcousticEmitterState.Available(
                AcousticEmitterTransform(Vec3(12.0, 34.0, 56.0)),
            ),
        )
        assertFalse(positional.channelState.relative)
        assertTrue(positional.channelState.attenuated)
        assertEquals(Vec3(12.0, 34.0, 56.0), positional.channelState.position)

        val listener = stateMachine.apply(AcousticEmitterState.Relative)
        assertTrue(listener.channelStateChanged)
        assertTrue(listener.channelState.relative)
        assertFalse(listener.channelState.attenuated)
        assertEquals(Vec3.ZERO, listener.channelState.position)
    }

    @Test
    fun `initial sampling does not consume source timeout`() {
        val wait = AcousticSourceWait(1f)

        assertFalse(wait.hasExpired(advance = false))
        repeat(19) { assertFalse(wait.hasExpired(advance = true)) }
        assertTrue(wait.hasExpired(advance = true))
    }

    @Test
    fun `positive sub tick timeout expires while zero remains unlimited`() {
        val short = AcousticSourceWait(0.001f)
        val unlimited = AcousticSourceWait(0f)

        assertFalse(short.hasExpired(advance = false))
        assertTrue(short.hasExpired(advance = true))
        repeat(100) { assertFalse(unlimited.hasExpired(advance = true)) }
    }

    @Test
    fun `temporarily unavailable and invalid samples preserve last position`() {
        val stateMachine = AcousticEmitterStateMachine()
        val position = Vec3(3.0, 4.0, 5.0)
        stateMachine.apply(
            AcousticEmitterState.Available(AcousticEmitterTransform(position)),
        )

        val unavailable = stateMachine.apply(AcousticEmitterState.TemporarilyUnavailable)
        val invalid = stateMachine.apply(
            AcousticEmitterState.Available(
                AcousticEmitterTransform(Vec3(Double.NaN, 0.0, 0.0)),
            ),
        )

        assertEquals(position, unavailable.channelState.position)
        assertFalse(unavailable.channelStateChanged)
        assertEquals(AcousticEmitterState.TemporarilyUnavailable, invalid.lifecycle)
        assertEquals(position, invalid.channelState.position)
        assertFalse(invalid.channelStateChanged)
    }
}
