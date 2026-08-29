package org.bmp.acoustic.source

import com.mojang.serialization.Codec
import com.mojang.serialization.DynamicOps
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.EndTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation

private const val EMITTER_DATA_KEY = "data"

/**
 * Defines the serializable data used by a custom sound emitter.
 *
 * The same type ID and codec must be available on both logical sides. A client
 * integration supplies the positional behavior separately through
 * `AcousticClientEmitters.register`.
 */
class AcousticEmitterType<T : Any>(
    val id: ResourceLocation,
    val codec: Codec<T>,
) {
    fun emitter(data: T): AcousticEmitter<T> = AcousticEmitter(this, data)
}

/** A typed, network-serializable description of a sound emitter. */
class AcousticEmitter<T : Any>(
    val type: AcousticEmitterType<T>,
    val data: T,
) {
    internal fun serialize(ops: DynamicOps<Tag>): SerializedAcousticEmitter {
        val encoded = type.codec.encodeStart(ops, data).getOrThrow { message ->
            IllegalArgumentException("Failed to encode acoustic emitter ${type.id}: $message")
        }
        return SerializedAcousticEmitter(
            typeId = type.id,
            data = CompoundTag().apply {
                // EndTag represents DynamicOps.empty(), but byte 0 is also the
                // compound terminator and cannot be stored as a named value.
                if (encoded !== EndTag.INSTANCE) put(EMITTER_DATA_KEY, encoded)
            },
        )
    }
}

/** Serialized emitter representation carried by Acoustic network payloads. */
data class SerializedAcousticEmitter(
    val typeId: ResourceLocation,
    val data: CompoundTag,
) {
    internal fun encodedData(): Tag = data.get(EMITTER_DATA_KEY) ?: EndTag.INSTANCE
}
