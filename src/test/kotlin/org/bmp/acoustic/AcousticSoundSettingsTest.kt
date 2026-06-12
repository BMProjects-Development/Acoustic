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
}
