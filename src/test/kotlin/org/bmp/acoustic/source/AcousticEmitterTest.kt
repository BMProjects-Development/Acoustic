package org.bmp.acoustic.source

import com.mojang.serialization.Codec
import net.minecraft.nbt.NbtOps
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.EntityAttachment
import net.minecraft.world.phys.Vec3
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertIs

class AcousticEmitterTest {
    @Test
    fun `custom emitter keeps its type and codec data`() {
        val type = AcousticEmitterType(
            ResourceLocation.fromNamespaceAndPath("test", "custom"),
            Codec.STRING,
        )

        val serialized = type.emitter("model:engine/bone").serialize(NbtOps.INSTANCE)
        val decoded = type.codec.parse(NbtOps.INSTANCE, serialized.encodedData()).getOrThrow()

        assertEquals(type.id, serialized.typeId)
        assertEquals("model:engine/bone", decoded)
    }

    @Test
    fun `fixed position emitter serializes world coordinates`() {
        val emitter = AcousticEmitters.at(Vec3(1.25, -2.0, 9.5))
        val serialized = emitter.serialize(NbtOps.INSTANCE)
        val decoded = AcousticEmitters.POSITION_TYPE.codec
            .parse(NbtOps.INSTANCE, serialized.encodedData())
            .getOrThrow()

        assertIs<PositionEmitterData>(decoded)
        assertEquals(Vec3(1.25, -2.0, 9.5), decoded.position)
    }

    @Test
    fun `entity attachment codec rejects negative indexes`() {
        val invalid = EntityAttachmentEmitterData(
            entity = AcousticEntityReference(1, UUID.randomUUID()),
            attachment = EntityAttachment.PASSENGER,
            index = -1,
        )

        assertFails {
            EntityAttachmentEmitterData.CODEC.encodeStart(NbtOps.INSTANCE, invalid).getOrThrow()
        }
    }
}
