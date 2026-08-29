package org.bmp.acoustic

import kotlin.test.Test
import kotlin.test.assertEquals

class AcousticSoundSettingsTest {
    @Test
    fun `volume supports gain above one`() {
        assertEquals(2.5f, unitVolume(2.5f))
    }

    @Test
    fun `volume still rejects negative and non finite values`() {
        assertEquals(0f, unitVolume(-1f))
        assertEquals(1f, unitVolume(Float.NaN))
        assertEquals(1f, unitVolume(Float.POSITIVE_INFINITY))
    }

    @Test
    fun `range accepts positive values and rejects invalid values`() {
        assertEquals(48f, soundRange(48f))
        assertEquals(DEFAULT_SOUND_RANGE, soundRange(0f))
        assertEquals(DEFAULT_SOUND_RANGE, soundRange(Float.NaN))
    }

    @Test
    fun `only explicit zero enables infinite looping`() {
        assertEquals(0, soundLoopCount(0))
        assertEquals(3, soundLoopCount(3))
        assertEquals(1, soundLoopCount(-1))
    }

    @Test
    fun `zero source timeout means unlimited wait`() {
        assertEquals(0f, emitterResolveTimeout(0f))
        assertEquals(3f, emitterResolveTimeout(3f))
        assertEquals(DEFAULT_SOURCE_TIMEOUT, emitterResolveTimeout(-1f))
        assertEquals(DEFAULT_SOURCE_TIMEOUT, emitterResolveTimeout(Float.POSITIVE_INFINITY))

        assertEquals(0, emitterResolveTimeoutTicks(0f))
        assertEquals(1, emitterResolveTimeoutTicks(0.001f))
        assertEquals(1, emitterResolveTimeoutTicks(0.05f))
        assertEquals(20, emitterResolveTimeoutTicks(1f))
    }

    @Test
    fun `positive durations always occupy at least one tick and cannot overflow`() {
        assertEquals(0, durationTicks(0f))
        assertEquals(0, durationTicks(Float.NaN))
        assertEquals(1, durationTicks(0.001f))
        assertEquals(20, durationTicks(1f))
        assertEquals(Int.MAX_VALUE, durationTicks(Float.MAX_VALUE))
    }
}
