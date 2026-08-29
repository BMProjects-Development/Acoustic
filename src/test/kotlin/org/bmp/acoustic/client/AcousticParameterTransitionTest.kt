package org.bmp.acoustic.client

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AcousticParameterTransitionTest {
    @Test
    fun `applies immediate update without interpolation`() {
        val transition = AcousticParameterTransition(1f)

        transition.update(target = 0.4f, transitionSeconds = 0f)

        assertEquals(0.4f, transition.current)
        assertEquals(0.4f, transition.tick())
    }

    @Test
    fun `interpolates value over requested ticks`() {
        val transition = AcousticParameterTransition(1f)

        transition.update(target = 0f, transitionSeconds = 1f)
        repeat(10) { transition.tick() }

        assertEquals(0.5f, transition.current, absoluteTolerance = 0.001f)

        repeat(10) { transition.tick() }

        assertEquals(0f, transition.current, absoluteTolerance = 0.001f)
        assertEquals(0f, transition.tick(), absoluteTolerance = 0.001f)
    }

    @Test
    fun `new transition starts from current interpolated value`() {
        val transition = AcousticParameterTransition(1f)

        transition.update(target = 0f, transitionSeconds = 1f)
        repeat(5) { transition.tick() }
        val valueBeforeReplacement = transition.current

        transition.update(target = 1f, transitionSeconds = 1f)
        transition.tick()

        assertTrue(transition.current > valueBeforeReplacement)
        assertTrue(transition.current < 1f)
    }

    @Test
    fun `very short positive transition is not applied immediately`() {
        val transition = AcousticParameterTransition(1f)

        transition.update(target = 0f, transitionSeconds = 0.001f)

        assertEquals(1f, transition.current)
        assertEquals(0f, transition.tick())
    }
}
