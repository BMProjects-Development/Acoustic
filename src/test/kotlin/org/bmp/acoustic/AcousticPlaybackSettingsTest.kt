package org.bmp.acoustic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AcousticPlaybackSettingsTest {
    @Test
    fun `merges partial playback updates`() {
        val settings = AcousticPlaybackSettings(
            loopCount = 1,
            startOffset = 2f,
            endOffset = 12f,
            fadeIn = 0.5f,
            fadeOut = 1f,
        )

        val updated = settings.updated(
            loopCount = 0,
            fadeOut = 2.5f,
        )

        requireNotNull(updated)
        assertEquals(0, updated.loopCount)
        assertEquals(2f, updated.startOffset)
        assertEquals(12f, updated.endOffset)
        assertEquals(0.5f, updated.fadeIn)
        assertEquals(2.5f, updated.fadeOut)
    }

    @Test
    fun `merges fade loop mode updates`() {
        val settings = AcousticPlaybackSettings(
            loopCount = 1,
            startOffset = 0f,
            endOffset = -1f,
            fadeIn = 1f,
            fadeOut = 0f,
        )

        val updated = settings.updated(
            repeatFadeInOnLoop = false,
            repeatFadeOutOnLoop = false,
        )

        requireNotNull(updated)
        assertEquals(1f, updated.fadeIn)
        assertEquals(false, updated.repeatFadeInOnLoop)
        assertEquals(false, updated.repeatFadeOutOnLoop)
    }

    @Test
    fun `rejects invalid merged playback range`() {
        val settings = AcousticPlaybackSettings(
            loopCount = 1,
            startOffset = 2f,
            endOffset = 12f,
            fadeIn = 0f,
            fadeOut = 0f,
        )

        assertNull(settings.updated(endOffset = 1f))
        assertNull(settings.updated(startOffset = 12f))
    }

    @Test
    fun `accepts negative end offset as eof`() {
        val settings = AcousticPlaybackSettings(
            loopCount = 1,
            startOffset = 5f,
            endOffset = 12f,
            fadeIn = 0f,
            fadeOut = 0f,
        )

        val updated = settings.updated(endOffset = -1f)

        requireNotNull(updated)
        assertEquals(-1f, updated.endOffset)
    }
}
