package org.bmp.acoustic.client.source

import com.mojang.logging.LogUtils
import com.mojang.serialization.DynamicOps
import net.minecraft.client.Minecraft
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.phys.Vec3
import org.bmp.acoustic.source.AcousticEmitterType
import org.bmp.acoustic.source.AcousticEmitters
import org.bmp.acoustic.source.AcousticEntityAnchor
import org.bmp.acoustic.source.AcousticEntityReference
import org.bmp.acoustic.source.EntityAttachmentEmitterData
import org.bmp.acoustic.source.EntityEmitterData
import org.bmp.acoustic.source.ListenerEmitterData
import org.bmp.acoustic.source.NamedAttachmentEmitterData
import org.bmp.acoustic.source.PositionEmitterData
import org.bmp.acoustic.source.SerializedAcousticEmitter
import java.util.concurrent.ConcurrentHashMap
import kotlin.jvm.JvmStatic

private val LOGGER = LogUtils.getLogger()

/** Factory for emitters that can run before the client enters a world. */
fun interface AcousticIndependentEmitterFactory<T : Any> {
    fun create(data: T): AcousticEmitterTracker
}

/** Client registry that binds serializable emitter types to runtime trackers. */
object AcousticClientEmitters {
    private val registrations = ConcurrentHashMap<ResourceLocation, EmitterRegistration>()

    init {
        registerBuiltIns()
    }

    @JvmStatic
    fun <T : Any> register(
        type: AcousticEmitterType<T>,
        factory: AcousticEmitterFactory<T>,
    ) {
        registerType(type.id) { encoded ->
            val minecraft = Minecraft.getInstance()
            val level = minecraft?.level
            if (level == null) {
                LOGGER.warn("Cannot create acoustic emitter {} without a client level", type.id)
                null
            } else {
                val ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE)
                val context = AcousticEmitterContext(minecraft, level)
                createTracker(type, encoded, ops) { factory.create(it, context) }
            }
        }
    }

    /** Registers an emitter whose codec and tracker need no client level or registries. */
    @JvmStatic
    fun <T : Any> registerIndependent(
        type: AcousticEmitterType<T>,
        factory: AcousticIndependentEmitterFactory<T>,
    ) {
        registerType(type.id) { encoded ->
            createTracker(type, encoded, NbtOps.INSTANCE, factory::create)
        }
    }

    private fun registerType(id: ResourceLocation, registration: EmitterRegistration) {
        require(registrations.putIfAbsent(id, registration) == null) {
            "Acoustic emitter type $id is already registered on the client"
        }
    }

    internal fun create(serialized: SerializedAcousticEmitter): AcousticEmitterTracker? {
        val registration = registrations[serialized.typeId]
        if (registration == null) {
            LOGGER.warn("No client tracker is registered for acoustic emitter {}", serialized.typeId)
            return null
        }
        return registration.create(serialized.encodedData())
    }

    private fun registerBuiltIns() {
        registerIndependent(AcousticEmitters.LISTENER_TYPE) { _: ListenerEmitterData ->
            ConstantEmitterTracker(AcousticEmitterState.Relative)
        }
        register(AcousticEmitters.POSITION_TYPE) { data: PositionEmitterData, _ ->
            ConstantEmitterTracker(data.position.available())
        }
        register(AcousticEmitters.ENTITY_TYPE) { data: EntityEmitterData, context ->
            EntityEmitterTracker(data.entity, context) { entity, partialTick ->
                when (data.anchor) {
                    AcousticEntityAnchor.FEET -> entity.getPosition(partialTick)
                    AcousticEntityAnchor.CENTER -> entity.getPosition(partialTick)
                        .add(0.0, entity.bbHeight.toDouble() / 2.0, 0.0)
                    AcousticEntityAnchor.EYES -> entity.getEyePosition(partialTick)
                }
            }
        }
        register(AcousticEmitters.ENTITY_ATTACHMENT_TYPE) { data: EntityAttachmentEmitterData, context ->
            EntityEmitterTracker(data.entity, context) { entity, partialTick ->
                val offset = entity.attachments.getNullable(
                    data.attachment,
                    data.index,
                    entity.getViewYRot(partialTick),
                ) ?: return@EntityEmitterTracker null
                entity.getPosition(partialTick).add(offset)
            }
        }
        register(AcousticEmitters.NAMED_ATTACHMENT_TYPE) { data: NamedAttachmentEmitterData, _ ->
            NamedAttachmentTracker(data.id)
        }
    }
}

private fun interface EmitterRegistration {
    fun create(encodedData: Tag): AcousticEmitterTracker?
}

private fun <T : Any> createTracker(
    type: AcousticEmitterType<T>,
    encodedData: Tag,
    ops: DynamicOps<Tag>,
    factory: (T) -> AcousticEmitterTracker,
): AcousticEmitterTracker? {
    return try {
        val result = type.codec.parse(ops, encodedData)
        result.error().ifPresent { error ->
            LOGGER.error("Failed to decode acoustic emitter {}: {}", type.id, error.message())
        }
        val data = result.result().orElse(null) ?: return null
        requireNotNull(factory(data)) { "Acoustic emitter factory ${type.id} returned null" }
    } catch (error: Exception) {
        LOGGER.error("Failed to decode or create tracker for acoustic emitter {}", type.id, error)
        null
    }
}

private class ConstantEmitterTracker(
    private val state: AcousticEmitterState,
) : AcousticEmitterTracker {
    override fun sample(): AcousticEmitterState = state
}

private class EntityEmitterTracker(
    private val reference: AcousticEntityReference,
    private val context: AcousticEmitterContext,
    private val position: (Entity, Float) -> Vec3?,
) : AcousticEmitterTracker {
    private var entity: Entity? = null
    private var foundEntity = false
    private var foundPosition = false
    private var lastUuidLookupTick = Long.MIN_VALUE

    override fun sample(): AcousticEmitterState {
        val previous = entity
        if (previous?.isPermanentlyRemoved() == true) {
            return AcousticEmitterState.Removed
        }
        if (previous != null && previous.isRemoved) {
            // ClientboundRemoveEntities uses DISCARDED both for destruction and
            // ordinary tracking-range unloads, so it is not a permanent signal.
            entity = null
        }

        val resolved = resolveEntity()
        if (resolved == null) {
            return if (foundEntity) {
                AcousticEmitterState.TemporarilyUnavailable
            } else {
                AcousticEmitterState.Pending
            }
        }

        if (resolved.isPermanentlyRemoved()) return AcousticEmitterState.Removed
        entity = resolved
        foundEntity = true
        val resolvedPosition = position(resolved, context.partialTick)
            ?: return if (foundPosition) {
                AcousticEmitterState.TemporarilyUnavailable
            } else {
                AcousticEmitterState.Pending
            }
        foundPosition = true
        return AcousticEmitterState.Available(
            AcousticEmitterTransform(resolvedPosition, resolved.deltaMovement, resolved.getViewVector(context.partialTick))
        )
    }

    private fun resolveEntity(): Entity? {
        entity?.takeUnless(Entity::isRemoved)?.let { return it }

        context.level.getEntity(reference.entityId)
            ?.takeIf { it.uuid == reference.entityUuid }
            ?.let { return it }

        val gameTime = context.level.gameTime
        if (lastUuidLookupTick == gameTime) return null
        lastUuidLookupTick = gameTime
        return context.level.entitiesForRendering()
            .firstOrNull { it.uuid == reference.entityUuid && !it.isRemoved }
    }
}

private fun Entity.isPermanentlyRemoved(): Boolean =
    removalReason == Entity.RemovalReason.KILLED || this is LivingEntity && isDeadOrDying

internal class NamedAttachmentTracker(
    private val id: ResourceLocation,
) : AcousticEmitterTracker {
    private var slot: AttachmentSlot? = null

    override fun sample(): AcousticEmitterState {
        val resolved = slot ?: AcousticClientAttachments.slot(id)?.also { slot = it }
        return resolved?.state ?: AcousticEmitterState.Pending
    }
}

private fun Vec3.available(
    velocity: Vec3 = Vec3.ZERO,
): AcousticEmitterState.Available = AcousticEmitterState.Available(
    AcousticEmitterTransform(this, velocity),
)
