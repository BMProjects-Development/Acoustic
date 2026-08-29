package org.bmp.acoustic

import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityAttachment
import net.minecraft.world.phys.Vec3
import org.bmp.acoustic.source.AcousticAttachment
import org.bmp.acoustic.source.AcousticEmitter
import org.bmp.acoustic.source.AcousticEmitters
import org.bmp.acoustic.source.AcousticEntityAnchor
import kotlin.jvm.JvmOverloads

/** Shared spatial-source API for play and update builders. */
abstract class AcousticSourceBuilder<T : AcousticSourceBuilder<T>> {
    protected abstract val sourceBuilder: T

    protected abstract fun assignEmitter(value: AcousticEmitter<*>)

    protected abstract fun assignRange(value: Float)

    /** Use a custom emitter implementation registered on the receiving client. */
    fun source(value: AcousticEmitter<*>): T {
        assignEmitter(value)
        return sourceBuilder
    }

    /** Use listener-relative, non-positional playback. */
    fun listener(): T = source(AcousticEmitters.listener())

    /** Use a fixed world-space position. */
    fun at(position: Vec3): T = source(AcousticEmitters.at(position))

    /** Use a fixed world-space position. */
    fun at(x: Double, y: Double, z: Double): T = at(Vec3(x, y, z))

    /** Follow an entity without depending on its renderer or model library. */
    @JvmOverloads
    fun follow(
        entity: Entity,
        anchor: AcousticEntityAnchor = AcousticEntityAnchor.CENTER,
    ): T = source(AcousticEmitters.entity(entity, anchor))

    /** Follow a standard Minecraft entity attachment point. */
    @JvmOverloads
    fun attachTo(
        entity: Entity,
        attachment: EntityAttachment,
        index: Int = 0,
    ): T = source(AcousticEmitters.entityAttachment(entity, attachment, index))

    /** Follow a high-level Acoustic attachment. */
    fun attachTo(attachment: AcousticAttachment): T = source(attachment.emitter)

    /** Follow a named attachment published through AcousticClientAttachments. */
    fun attachTo(id: ResourceLocation): T = source(AcousticEmitters.namedAttachment(id))

    /** Set the maximum linear attenuation distance for positional emitters. */
    fun range(distance: Float): T {
        assignRange(soundRange(distance))
        return sourceBuilder
    }
}
