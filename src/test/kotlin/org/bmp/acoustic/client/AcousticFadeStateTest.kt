package org.bmp.acoustic.client

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AcousticFadeStateTest {
    @Test
    fun `shorter request preserves current gain and advances the deadline`() {
        val original = AcousticFadeState(100, 200)
        val factorBefore = original.factorAt(150)

        val shortened = original.shortenedTo(150, 20)

        assertEquals(factorBefore, shortened.factorAt(150), absoluteTolerance = 0.0001f)
        assertFalse(shortened.isCompleteAt(169))
        assertTrue(shortened.isCompleteAt(170))
    }

    @Test
    fun `longer repeated request never restarts or extends a fade`() {
        val original = AcousticFadeState(100, 20)

        val unchanged = original.shortenedTo(105, 20)

        assertSame(original, unchanged)
        assertTrue(unchanged.factorAt(105) < 1f)
        assertTrue(unchanged.isCompleteAt(120))
    }
}
