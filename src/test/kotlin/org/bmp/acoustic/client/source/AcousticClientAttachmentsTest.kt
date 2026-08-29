package org.bmp.acoustic.client.source

import net.minecraft.resources.ResourceLocation
import net.minecraft.world.phys.Vec3
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class AcousticClientAttachmentsTest {
    private val id = ResourceLocation.fromNamespaceAndPath("test", "model/engine/bone")

    @Test
    fun `handle publishes temporary and available states`() {
        val handle = AcousticClientAttachments.register(id)
        try {
            assertEquals(AcousticEmitterState.Pending, AcousticClientAttachments.state(id))

            handle.update(Vec3(1.0, 2.0, 3.0))
            val available = assertIs<AcousticEmitterState.Available>(
                AcousticClientAttachments.state(id),
            )
            assertEquals(Vec3(1.0, 2.0, 3.0), available.transform.position)

            handle.markTemporarilyUnavailable()
            assertEquals(
                AcousticEmitterState.TemporarilyUnavailable,
                AcousticClientAttachments.state(id),
            )
        } finally {
            handle.close()
        }

        assertNull(AcousticClientAttachments.state(id))
    }

    @Test
    fun `static push API supports attachment lifecycle`() {
        AcousticClientAttachments.update(id, Vec3(4.0, 5.0, 6.0))
        val available = assertIs<AcousticEmitterState.Available>(
            AcousticClientAttachments.state(id),
        )
        assertEquals(Vec3(4.0, 5.0, 6.0), available.transform.position)

        AcousticClientAttachments.remove(id)
        assertNull(AcousticClientAttachments.state(id))
    }

    @Test
    fun `tracker remains bound to the attachment generation it observed`() {
        val oldHandle = AcousticClientAttachments.register(id)
        val oldTracker = NamedAttachmentTracker(id)
        assertEquals(AcousticEmitterState.Pending, oldTracker.sample())

        oldHandle.close()
        val newHandle = AcousticClientAttachments.register(id)
        try {
            newHandle.update(Vec3(7.0, 8.0, 9.0))

            assertEquals(AcousticEmitterState.Removed, oldTracker.sample())
            val newState = assertIs<AcousticEmitterState.Available>(
                NamedAttachmentTracker(id).sample(),
            )
            assertEquals(Vec3(7.0, 8.0, 9.0), newState.transform.position)
        } finally {
            newHandle.close()
        }
    }

    @Test
    fun `session clear removes bound generations and invalidates old handles`() {
        val handle = AcousticClientAttachments.register(id)
        val tracker = NamedAttachmentTracker(id)
        assertEquals(AcousticEmitterState.Pending, tracker.sample())

        AcousticClientAttachments.clear()

        assertNull(AcousticClientAttachments.state(id))
        assertEquals(AcousticEmitterState.Removed, tracker.sample())
        assertFailsWith<IllegalStateException> {
            handle.update(Vec3.ZERO)
        }
        handle.close()
    }
}
