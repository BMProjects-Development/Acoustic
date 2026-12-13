package org.bmp.acoustic.client

import net.minecraft.resources.ResourceLocation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AcousticPlaybackControlTest {
    @Test
    fun `scheduled playback waits for level time and pause takes precedence`() {
        assertFalse(AcousticPlaybackControl(null).waiting(null))
        val control = AcousticPlaybackControl(100L)
        assertTrue(control.waiting(null))
        assertTrue(control.waiting(99L))
        assertFalse(control.waiting(100L))
        control.setPaused(true)
        assertTrue(control.waiting(102L))
        assertTrue(control.consumePauseChange())
        control.setPaused(true)
        assertFalse(control.consumePauseChange())
        control.setPaused(false)
        assertTrue(control.consumePauseChange())
        assertFalse(control.waiting(103L))
    }

    @Test
    fun `group pause isolates pending members from a matching instance id`() {
        val group = ResourceLocation.fromNamespaceAndPath("acoustic", "music")
        val first = AcousticPlaybackControl(100L)
        val second = AcousticPlaybackControl(120L)
        val separate = AcousticPlaybackControl(100L)
        val controls = mapOf("first" to first, "second" to second, group.toString() to separate)
        val members = controls.selectTargets(group.toString(), targetGroup = true) {
            if (it === separate) null else group
        }
        members.forEach { it.setPaused(true) }
        assertTrue(first.waiting(150L))
        assertTrue(second.waiting(150L))
        assertFalse(separate.waiting(150L))
        val single = controls.selectTargets(group.toString(), targetGroup = false) { group }
        assertEquals(listOf(separate), single)
        assertTrue(controls.selectTargets("invalid id", true) { null }.isEmpty())
    }
}
