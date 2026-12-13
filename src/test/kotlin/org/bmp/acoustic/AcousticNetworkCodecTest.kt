package org.bmp.acoustic

import io.netty.buffer.Unpooled
import net.minecraft.core.RegistryAccess
import net.minecraft.nbt.NbtOps
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundSource
import net.minecraft.world.phys.Vec3
import net.neoforged.neoforge.network.connection.ConnectionType
import org.bmp.acoustic.source.AcousticEmitters
import org.bmp.acoustic.source.ListenerEmitterData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AcousticNetworkCodecTest {
    @Test
    fun `listener emitter preserves following fields during network round trip`() {
        val payload = PlayAcousticSoundPayload(
            instanceId = "listener-network-test",
            location = ResourceLocation.fromNamespaceAndPath("acoustic", "test"),
            loopCount = 1,
            startOffset = 0f,
            endOffset = -1f,
            volume = 1f,
            pitch = 1f,
            fadeIn = 0f,
            fadeOut = 0f,
            exclusive = false,
            priority = 0,
            priorityFadeOut = 0f,
            range = 31f,
            sourceTimeout = 0.025f,
        )

        val decoded = roundTrip(payload, PlayAcousticSoundPayload.CODEC)
        val emitterData = AcousticEmitters.LISTENER_TYPE.codec
            .parse(NbtOps.INSTANCE, decoded.emitter.encodedData())
            .getOrThrow()

        assertEquals(ListenerEmitterData, emitterData)
        assertEquals(31f, decoded.range)
        assertEquals(0.025f, decoded.sourceTimeout)
        assertEquals(SoundSource.MASTER, decoded.category)
        assertEquals(AcousticEffects.NONE, decoded.effects)
        assertNull(decoded.group)
        assertNull(decoded.startAtTick)
        assertNull(decoded.spatial)
    }

    @Test
    fun `play payload preserves emitter and spatial settings`() {
        val emitter = AcousticEmitters.at(Vec3(1.0, 2.0, 3.0)).serialize(NbtOps.INSTANCE)
        val payload = PlayAcousticSoundPayload(
            instanceId = "network-test",
            location = ResourceLocation.fromNamespaceAndPath("acoustic", "test"),
            loopCount = 2,
            startOffset = 1f,
            endOffset = 4f,
            volume = 0.8f,
            pitch = 1.1f,
            fadeIn = 0.2f,
            fadeOut = 0.3f,
            exclusive = false,
            priority = 1,
            priorityFadeOut = 0.5f,
            emitter = emitter,
            range = 48f,
            sourceTimeout = 7f,
            category = SoundSource.PLAYERS,
            group = ResourceLocation.fromNamespaceAndPath("acoustic", "music"),
            effects = AcousticEffects.RADIO.echo(0.25f, 0.4f).tremolo(5f, 0.2f).balance(-0.2f),
            startAtTick = 8_000_000_000L,
            spatial = AcousticSpatialSettings(1.5f, 20f, 60f, 0.25f, Vec3(1.0, 0.0, 1.0)),
        )

        val decoded = roundTrip(payload, PlayAcousticSoundPayload.CODEC)
        val emitterData = AcousticEmitters.POSITION_TYPE.codec
            .parse(NbtOps.INSTANCE, decoded.emitter.encodedData())
            .getOrThrow()

        assertEquals("network-test", decoded.instanceId)
        assertEquals(Vec3(1.0, 2.0, 3.0), emitterData.position)
        assertEquals(48f, decoded.range)
        assertEquals(7f, decoded.sourceTimeout)
        assertEquals(SoundSource.PLAYERS, decoded.category)
        assertEquals(payload.effects, decoded.effects)
        assertEquals(payload.group, decoded.group)
        assertEquals(payload.startAtTick, decoded.startAtTick)
        assertEquals(payload.spatial, decoded.spatial)
    }

    @Test
    fun `update payload preserves optional emitter and range`() {
        val attachmentId = ResourceLocation.fromNamespaceAndPath("acoustic", "test/attachment")
        val emitter = AcousticEmitters.namedAttachment(attachmentId).serialize(NbtOps.INSTANCE)
        val payload = UpdateAcousticSoundPayload(
            instanceId = "network-test",
            loopCount = null,
            startOffset = null,
            endOffset = null,
            volume = null,
            pitch = null,
            fadeIn = null,
            fadeOut = null,
            exclusive = null,
            priority = null,
            priorityFadeOut = null,
            emitter = emitter,
            range = 64f,
        )

        val decoded = roundTrip(payload, UpdateAcousticSoundPayload.CODEC)

        assertNotNull(decoded.emitter)
        assertEquals(emitter.typeId, decoded.emitter.typeId)
        assertEquals(64f, decoded.range)
        assertNull(decoded.effects)
        assertNull(decoded.paused)
        assertNull(decoded.seekSeconds)
        assertEquals(false, decoded.targetGroup)
        val controls = payload.copy(
            effects = AcousticEffects.NONE,
            paused = false,
            seekSeconds = 0f,
            targetGroup = true,
        )
        val updated = roundTrip(controls, UpdateAcousticSoundPayload.CODEC)
        assertEquals(AcousticEffects.NONE, updated.effects)
        assertEquals(false, updated.paused)
        assertEquals(0f, updated.seekSeconds)
        assertEquals(true, updated.targetGroup)
    }

    @Test
    fun `group stop cannot be confused with an identically named sound`() {
        for (group in listOf(true, false)) {
            val stop = StopAcousticSoundPayload("acoustic:music", 1.5f, group)
            assertEquals(stop, roundTrip(stop, StopAcousticSoundPayload.CODEC))
        }
    }

    private fun <T : Any> roundTrip(
        value: T,
        codec: StreamCodec<RegistryFriendlyByteBuf, T>,
    ): T {
        val buffer = RegistryFriendlyByteBuf(
            Unpooled.buffer(),
            RegistryAccess.EMPTY,
            ConnectionType.NEOFORGE,
        )
        return try {
            codec.encode(buffer, value)
            codec.decode(buffer).also { assertEquals(0, buffer.readableBytes()) }
        } finally {
            buffer.release()
        }
    }
}
