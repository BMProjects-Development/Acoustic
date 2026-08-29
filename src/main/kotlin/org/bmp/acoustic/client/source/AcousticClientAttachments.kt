package org.bmp.acoustic.client.source

import net.minecraft.resources.ResourceLocation
import net.minecraft.world.phys.Vec3
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.jvm.JvmStatic

internal class AttachmentSlot {
    private val currentState = AtomicReference<AcousticEmitterState>(AcousticEmitterState.Pending)

    val state: AcousticEmitterState
        get() = currentState.get()

    fun publish(state: AcousticEmitterState): Boolean {
        while (true) {
            val current = currentState.get()
            if (current === AcousticEmitterState.Removed) return false
            if (currentState.compareAndSet(current, state)) return true
        }
    }

    fun markRemoved() {
        currentState.set(AcousticEmitterState.Removed)
    }
}

/**
 * Push-based attachment registry for renderers that already calculate model or
 * bone transforms while rendering.
 */
object AcousticClientAttachments {
    private val slots = ConcurrentHashMap<ResourceLocation, AttachmentSlot>()

    /**
     * Register an attachment for an object's lifetime. Closing the returned
     * handle marks the attachment as removed for sounds following it.
     */
    @JvmStatic
    fun register(id: ResourceLocation): AcousticAttachmentHandle {
        val slot = AttachmentSlot()
        require(slots.putIfAbsent(id, slot) == null) {
            "Acoustic attachment $id is already registered"
        }
        return AcousticAttachmentHandle(id, slot)
    }

    /** Publish a position without retaining a handle. */
    @JvmStatic
    fun update(id: ResourceLocation, position: Vec3) {
        update(id, AcousticEmitterTransform(position))
    }

    /** Publish a transform without retaining a handle. */
    @JvmStatic
    fun update(id: ResourceLocation, transform: AcousticEmitterTransform) {
        slots.compute(id) { _, existing ->
            val slot = existing?.takeUnless { it.state === AcousticEmitterState.Removed }
                ?: AttachmentSlot()
            slot.publish(AcousticEmitterState.Available(transform))
            slot
        }
    }

    @JvmStatic
    fun markTemporarilyUnavailable(id: ResourceLocation) {
        slots.compute(id) { _, existing ->
            val slot = existing?.takeUnless { it.state === AcousticEmitterState.Removed }
                ?: AttachmentSlot()
            slot.publish(AcousticEmitterState.TemporarilyUnavailable)
            slot
        }
    }

    /** Remove an attachment previously managed through the static push API. */
    @JvmStatic
    fun remove(id: ResourceLocation) {
        slots.computeIfPresent(id) { _, slot ->
            slot.markRemoved()
            null
        }
    }

    internal fun state(id: ResourceLocation): AcousticEmitterState? = slots[id]?.state

    internal fun slot(id: ResourceLocation): AttachmentSlot? = slots[id]

    internal fun remove(id: ResourceLocation, slot: AttachmentSlot) {
        slots.compute(id) { _, current ->
            slot.markRemoved()
            current?.takeUnless { it === slot }
        }
    }

    internal fun clear() {
        for ((id, slot) in slots) remove(id, slot)
    }
}

class AcousticAttachmentHandle internal constructor(
    val id: ResourceLocation,
    private val slot: AttachmentSlot,
) : AutoCloseable {
    private val closed = AtomicBoolean(false)

    fun update(position: Vec3) {
        update(AcousticEmitterTransform(position))
    }

    fun update(transform: AcousticEmitterTransform) {
        checkOpen()
        check(slot.publish(AcousticEmitterState.Available(transform))) {
            "Acoustic attachment $id is already removed"
        }
    }

    fun markTemporarilyUnavailable() {
        checkOpen()
        check(slot.publish(AcousticEmitterState.TemporarilyUnavailable)) {
            "Acoustic attachment $id is already removed"
        }
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            AcousticClientAttachments.remove(id, slot)
        }
    }

    private fun checkOpen() {
        check(!closed.get()) { "Acoustic attachment $id is already closed" }
    }
}
