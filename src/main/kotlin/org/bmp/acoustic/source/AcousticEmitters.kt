package org.bmp.acoustic.source

import com.mojang.serialization.Codec
import com.mojang.serialization.DataResult
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.core.UUIDUtil
import net.minecraft.nbt.NbtOps
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityAttachment
import net.minecraft.world.phys.Vec3
import java.util.Locale
import java.util.UUID
import kotlin.jvm.JvmOverloads
import kotlin.jvm.JvmStatic

enum class AcousticEntityAnchor {
    FEET,
    CENTER,
    EYES,
}

data class AcousticEntityReference(
    val entityId: Int,
    val entityUuid: UUID,
)

/** High-level attachment point backed by an Acoustic emitter. */
class AcousticAttachment private constructor(
    val emitter: AcousticEmitter<*>,
) {
    companion object {
        @JvmStatic
        fun fromEmitter(emitter: AcousticEmitter<*>): AcousticAttachment = AcousticAttachment(emitter)

        internal fun builtIn(emitter: AcousticEmitter<*>): AcousticAttachment = AcousticAttachment(emitter)
    }
}

/** Built-in and custom emitter factories. */
object AcousticEmitters {
    internal val LISTENER_TYPE = AcousticEmitterType(
        acousticId("listener"),
        Codec.unit(ListenerEmitterData),
    )
    internal val POSITION_TYPE = AcousticEmitterType(
        acousticId("position"),
        Vec3.CODEC.xmap(::PositionEmitterData, PositionEmitterData::position),
    )
    internal val ENTITY_TYPE = AcousticEmitterType(
        acousticId("entity"),
        EntityEmitterData.CODEC,
    )
    internal val ENTITY_ATTACHMENT_TYPE = AcousticEmitterType(
        acousticId("entity_attachment"),
        EntityAttachmentEmitterData.CODEC,
    )
    internal val NAMED_ATTACHMENT_TYPE = AcousticEmitterType(
        acousticId("named_attachment"),
        ResourceLocation.CODEC.xmap(::NamedAttachmentEmitterData, NamedAttachmentEmitterData::id),
    )

    /** Serializes a registry-independent emitter for direct client playback. */
    @JvmStatic
    fun serialize(emitter: AcousticEmitter<*>): SerializedAcousticEmitter = emitter.serialize(NbtOps.INSTANCE)

    @JvmStatic
    fun listener(): AcousticEmitter<*> = LISTENER_TYPE.emitter(ListenerEmitterData)

    @JvmStatic
    fun at(position: Vec3): AcousticEmitter<*> = POSITION_TYPE.emitter(PositionEmitterData(position))

    @JvmStatic
    fun at(x: Double, y: Double, z: Double): AcousticEmitter<*> = at(Vec3(x, y, z))

    @JvmStatic
    @JvmOverloads
    fun entity(
        entity: Entity,
        anchor: AcousticEntityAnchor = AcousticEntityAnchor.CENTER,
    ): AcousticEmitter<*> = ENTITY_TYPE.emitter(
        EntityEmitterData(entity.reference(), anchor),
    )

    @JvmStatic
    @JvmOverloads
    fun entityAttachment(
        entity: Entity,
        attachment: EntityAttachment,
        index: Int = 0,
    ): AcousticEmitter<*> {
        require(index >= 0) { "Attachment index must be non-negative" }
        return ENTITY_ATTACHMENT_TYPE.emitter(
            EntityAttachmentEmitterData(
                entity = entity.reference(),
                attachment = attachment,
                index = index,
            ),
        )
    }

    @JvmStatic
    fun namedAttachment(id: ResourceLocation): AcousticEmitter<*> =
        NAMED_ATTACHMENT_TYPE.emitter(NamedAttachmentEmitterData(id))

    @JvmStatic
    fun <T : Any> custom(type: AcousticEmitterType<T>, data: T): AcousticEmitter<T> =
        type.emitter(data)
}

/** Convenience factories for attachments understood by Acoustic itself. */
object AcousticAttachments {
    @JvmStatic
    @JvmOverloads
    fun entity(
        entity: Entity,
        anchor: AcousticEntityAnchor = AcousticEntityAnchor.CENTER,
    ): AcousticAttachment = AcousticAttachment.builtIn(AcousticEmitters.entity(entity, anchor))

    @JvmStatic
    @JvmOverloads
    fun entity(
        entity: Entity,
        attachment: EntityAttachment,
        index: Int = 0,
    ): AcousticAttachment = AcousticAttachment.builtIn(
        AcousticEmitters.entityAttachment(entity, attachment, index),
    )

    @JvmStatic
    fun named(id: ResourceLocation): AcousticAttachment =
        AcousticAttachment.builtIn(AcousticEmitters.namedAttachment(id))
}

internal data object ListenerEmitterData

internal data class PositionEmitterData(val position: Vec3)

internal data class EntityEmitterData(
    val entity: AcousticEntityReference,
    val anchor: AcousticEntityAnchor,
) {
    companion object {
        val CODEC: Codec<EntityEmitterData> = RecordCodecBuilder.create { instance ->
            instance.group(
                ENTITY_REFERENCE_CODEC.fieldOf("entity").forGetter(EntityEmitterData::entity),
                ENTITY_ANCHOR_CODEC.fieldOf("anchor").forGetter(EntityEmitterData::anchor),
            ).apply(instance, ::EntityEmitterData)
        }
    }
}

internal data class EntityAttachmentEmitterData(
    val entity: AcousticEntityReference,
    val attachment: EntityAttachment,
    val index: Int,
) {
    companion object {
        val CODEC: Codec<EntityAttachmentEmitterData> = RecordCodecBuilder.create { instance ->
            instance.group(
                ENTITY_REFERENCE_CODEC.fieldOf("entity").forGetter(EntityAttachmentEmitterData::entity),
                ENTITY_ATTACHMENT_CODEC.fieldOf("attachment").forGetter(EntityAttachmentEmitterData::attachment),
                NON_NEGATIVE_INT_CODEC.fieldOf("index").forGetter(EntityAttachmentEmitterData::index),
            ).apply(instance, ::EntityAttachmentEmitterData)
        }
    }
}

internal data class NamedAttachmentEmitterData(val id: ResourceLocation)

private val ENTITY_REFERENCE_CODEC: Codec<AcousticEntityReference> = RecordCodecBuilder.create { instance ->
    instance.group(
        Codec.INT.fieldOf("id").forGetter(AcousticEntityReference::entityId),
        UUIDUtil.CODEC.fieldOf("uuid").forGetter(AcousticEntityReference::entityUuid),
    ).apply(instance, ::AcousticEntityReference)
}

private val NON_NEGATIVE_INT_CODEC: Codec<Int> = Codec.INT.validate { value ->
    if (value >= 0) {
        DataResult.success(value)
    } else {
        DataResult.error { "Expected a non-negative attachment index, got $value" }
    }
}

private val ENTITY_ANCHOR_CODEC: Codec<AcousticEntityAnchor> = enumCodec(
    values = AcousticEntityAnchor.entries.toTypedArray(),
    name = { it.name.lowercase(Locale.ROOT) },
)

private val ENTITY_ATTACHMENT_CODEC: Codec<EntityAttachment> = enumCodec(
    values = EntityAttachment.entries.toTypedArray(),
    name = { it.name.lowercase(Locale.ROOT) },
)

private fun Entity.reference() = AcousticEntityReference(id, uuid)

private fun acousticId(path: String): ResourceLocation =
    ResourceLocation.fromNamespaceAndPath("acoustic", path)

private fun <T : Any> enumCodec(
    values: Array<T>,
    name: (T) -> String,
): Codec<T> = Codec.STRING.comapFlatMap(
    { serializedName ->
        values.firstOrNull { name(it) == serializedName }
            ?.let { value -> DataResult.success(value) }
            ?: DataResult.error { "Unknown value: $serializedName" }
    },
    name,
)
