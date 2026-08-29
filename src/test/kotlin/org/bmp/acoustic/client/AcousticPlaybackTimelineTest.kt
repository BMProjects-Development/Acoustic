package org.bmp.acoustic.client

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AcousticPlaybackTimelineTest {
    @Test
    fun `uses requested start end and finite duration`() {
        val timeline = AcousticPlaybackTimeline(
            sampleRate = 1_000,
            totalSamples = 20_000,
            startSeconds = 5f,
            endSeconds = 10f,
            fadeInSeconds = 10f,
            fadeOutSeconds = 5f,
        )

        assertEquals(5_000, timeline.segmentStartSample)
        assertEquals(10_000, timeline.segmentEndSample)
        assertEquals(5_000, timeline.segmentLengthSamples)
        assertEquals(15f, timeline.finiteDurationSeconds(loopCount = 3))
    }

    @Test
    fun `keeps fade in and fade out anchored to every segment`() {
        val timeline = AcousticPlaybackTimeline(
            sampleRate = 1_000,
            totalSamples = 20_000,
            startSeconds = 5f,
            endSeconds = 10f,
            fadeInSeconds = 10f,
            fadeOutSeconds = 5f,
        )

        assertEquals(0f, timeline.volumeFactor(5_000))
        assertEquals(0.25f, timeline.volumeFactor(7_500), absoluteTolerance = 0.001f)
        assertEquals(0f, timeline.volumeFactor(9_999))
        assertEquals(0f, timeline.volumeFactor(5_000, segmentIndex = 1))
        assertEquals(0f, timeline.volumeFactor(10_000))
    }

    @Test
    fun `can keep fade in on first loop segment only`() {
        val timeline = AcousticPlaybackTimeline(
            sampleRate = 1_000,
            totalSamples = 10_000,
            startSeconds = 0f,
            endSeconds = 10f,
            fadeInSeconds = 2f,
            fadeOutSeconds = 0f,
            repeatFadeInOnLoop = false,
        )

        assertEquals(0f, timeline.volumeFactor(0, segmentIndex = 0))
        assertEquals(0.5f, timeline.volumeFactor(1_000, segmentIndex = 0), absoluteTolerance = 0.001f)
        assertEquals(1f, timeline.volumeFactor(0, segmentIndex = 1))
        assertEquals(1f, timeline.volumeFactor(1_000, segmentIndex = 1))
    }

    @Test
    fun `runtime fade in uses current segment as its one-shot origin`() {
        val loop = AcousticLoopState(loopCount = 4)
        assertTrue(loop.shouldRestart())
        assertEquals(1, loop.segmentIndex)

        val timeline = AcousticPlaybackTimeline(
            sampleRate = 1_000,
            totalSamples = 10_000,
            startSeconds = 0f,
            endSeconds = 10f,
            fadeInSeconds = 2f,
            fadeOutSeconds = 0f,
            repeatFadeInOnLoop = false,
            fadeInOriginSegmentIndex = loop.segmentIndex,
        )

        assertEquals(0f, timeline.volumeFactor(0, segmentIndex = 1))
        assertEquals(0.5f, timeline.volumeFactor(1_000, segmentIndex = 1), absoluteTolerance = 0.001f)
        assertEquals(1f, timeline.volumeFactor(0, segmentIndex = 2))

        assertTrue(loop.shouldRestart())
        assertEquals(2, loop.completedRestarts)
        assertEquals(2, loop.segmentIndex)
    }

    @Test
    fun `can keep fade out on final loop segment only`() {
        val timeline = AcousticPlaybackTimeline(
            sampleRate = 1_000,
            totalSamples = 10_000,
            startSeconds = 0f,
            endSeconds = 10f,
            fadeInSeconds = 0f,
            fadeOutSeconds = 2f,
            repeatFadeOutOnLoop = false,
        )

        assertEquals(1f, timeline.volumeFactor(9_999, segmentIndex = 0, isFinalSegment = false))
        assertEquals(0f, timeline.volumeFactor(9_999, segmentIndex = 2, isFinalSegment = true))
    }

    @Test
    fun `does not fade out infinite loops when fade out does not repeat`() {
        val timeline = AcousticPlaybackTimeline(
            sampleRate = 1_000,
            totalSamples = 10_000,
            startSeconds = 0f,
            endSeconds = 10f,
            fadeInSeconds = 0f,
            fadeOutSeconds = 2f,
            repeatFadeOutOnLoop = false,
        )

        assertEquals(1f, timeline.volumeFactor(9_999, segmentIndex = 10, isFinalSegment = false))
    }

    @Test
    fun `restarts exactly loop count minus one times`() {
        val loop = AcousticLoopState(loopCount = 3)

        assertTrue(loop.shouldRestart())
        assertEquals(1, loop.completedRestarts)
        assertEquals(1, loop.segmentIndex)
        assertFalse(loop.isFinalSegment)
        assertTrue(loop.shouldRestart())
        assertEquals(2, loop.completedRestarts)
        assertEquals(2, loop.segmentIndex)
        assertTrue(loop.isFinalSegment)
        assertFalse(loop.shouldRestart())
        assertEquals(2, loop.completedRestarts)
        assertEquals(2, loop.segmentIndex)
    }

    @Test
    fun `supports infinite loop count`() {
        val loop = AcousticLoopState(loopCount = 0)

        repeat(10) {
            assertTrue(loop.shouldRestart())
        }
        assertEquals(10, loop.completedRestarts)
        assertEquals(10, loop.segmentIndex)
    }

    @Test
    fun `negative loop count falls back to a single segment`() {
        val loop = AcousticLoopState(loopCount = -1)

        assertFalse(loop.shouldRestart())
        assertEquals(0, loop.completedRestarts)
    }

    @Test
    fun `uses eof when end offset is negative`() {
        val timeline = AcousticPlaybackTimeline(
            sampleRate = 1_000,
            totalSamples = 12_000,
            startSeconds = 5f,
            endSeconds = -1f,
            fadeInSeconds = 0f,
            fadeOutSeconds = 0f,
        )

        assertEquals(5_000, timeline.segmentStartSample)
        assertEquals(12_000, timeline.segmentEndSample)
        assertEquals(7_000, timeline.segmentLengthSamples)
        assertNull(timeline.finiteDurationSeconds(loopCount = 0))
    }

    @Test
    fun `finite duration does not overflow for large loop counts`() {
        val timeline = AcousticPlaybackTimeline(
            sampleRate = 1,
            totalSamples = Int.MAX_VALUE,
            startSeconds = 0f,
            endSeconds = -1f,
            fadeInSeconds = 0f,
            fadeOutSeconds = 0f,
        )

        val duration = assertNotNull(timeline.finiteDurationSeconds(Int.MAX_VALUE))
        assertTrue(duration.isFinite())
        assertTrue(duration > Int.MAX_VALUE.toFloat())
    }
}
