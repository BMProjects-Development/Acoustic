package org.bmp.acoustic.client

import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundSource
import net.minecraft.world.phys.Vec3
import org.bmp.acoustic.AcousticSource3D
import org.bmp.acoustic.AcousticSpatialSettings
import org.bmp.acoustic.client.source.AcousticEmitterTransform
import org.bmp.acoustic.source.AcousticEmitters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AcousticSpatialMixTest {
    private val east = Vec3(1.0, 0.0, 0.0)
    private val west = east.scale(-1.0)
    private val source = AcousticEmitterTransform(Vec3.ZERO, forward = east)
    private val config = AcousticSpatialSettings(1f, 45f, 135f, 0.2f)

    @Test
    fun `cone follows emitter orientation unless a fixed direction overrides it`() {
        fun gain(listener: Vec3, settings: AcousticSpatialSettings = config) =
            AcousticSpatialMix.calculate(settings, source, listener, Vec3.ZERO).gain
        assertEquals(1f, gain(east))
        assertEquals(0.2f, gain(west))
        assertEquals(0.6f, gain(Vec3(0.0, 0.0, 1.0)), 1e-5f)
        assertEquals(1f, gain(west, config.copy(forward = west)))
        assertEquals(1f, gain(Vec3.ZERO))
        assertEquals(0.2f, gain(west, config.copy(innerDegrees = 90f, outerDegrees = 90f)))
    }

    @Test
    fun `doppler responds only to radial motion and rejects invalid speeds`() {
        fun pitch(velocity: Vec3, listener: Vec3 = Vec3.ZERO, settings: AcousticSpatialSettings = config) =
            AcousticSpatialMix.calculate(settings, source.copy(velocity = velocity), east, listener).pitch
        assertTrue(pitch(east) > 1f)
        assertTrue(pitch(west) < 1f)
        assertTrue(pitch(Vec3.ZERO, west) > 1f)
        assertEquals(1f, pitch(east, east))
        assertEquals(1f, pitch(Vec3(0.0, 0.0, 1.0)))
        assertEquals(1f, pitch(Vec3(Double.NaN, 0.0, 0.0)))
        assertEquals(2f, pitch(east.scale(1000.0)))
        assertEquals(1f, pitch(east, settings = AcousticSpatialSettings()))
    }

    @Test
    fun `3D settings reject unusable directions angles and listener-only sources`() {
        val point = AcousticSource3D.at(Vec3.ZERO)
        assertFailsWith<IllegalArgumentException> { point.cone(90f, 20f, 0.1f) }
        assertFailsWith<IllegalArgumentException> { point.cone(0f, 90f, 0f, Vec3.ZERO) }
        assertFailsWith<IllegalArgumentException> { point.doppler(Float.NaN) }
        assertFailsWith<IllegalArgumentException> { AcousticSource3D.from(AcousticEmitters.listener()) }
    }

    @Test
    fun `async sound identities follow OpenAL source ids and survive unrelated cleanup`() {
        val a = AcousticStreamMetadata(SoundSource.BLOCKS, ResourceLocation.parse("acoustic:a"))
        val b = AcousticStreamMetadata(SoundSource.PLAYERS, ResourceLocation.parse("acoustic:b"))
        try {
            b.attach(22)
            a.attach(11)
            assertEquals(b, AcousticStreamMetadata.lookup(22))
            assertEquals(a, AcousticStreamMetadata.lookup(11))
            b.attach(11)
            a.detach(11)
            assertEquals(b, AcousticStreamMetadata.lookup(11))
        } finally {
            a.detach(11)
            b.detach(11)
            b.detach(22)
        }
        assertNull(AcousticStreamMetadata.lookup(11))
        assertNull(AcousticStreamMetadata.lookup(22))
    }
}
