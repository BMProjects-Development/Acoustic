package org.bmp.acoustic.client

import org.bmp.acoustic.AcousticEffects
import org.bmp.acoustic.AcousticPlaybackSettings
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OpenALAcousticStreamTest {
    private val segment = AcousticPlaybackSettings(1, 1f, 1.25f, 0f, 0f)

    private fun open(settings: AcousticPlaybackSettings = segment, spatialize: Boolean = false) = OpenALAcousticStream(
        requireNotNull(javaClass.getResourceAsStream("/assets/acoustic/sounds/test.ogg")),
        settings,
        spatialize,
    )

    @Test
    fun `3D stream mixes both stereo channels to mono across loop boundaries`() {
        val loops = segment.copy(loopCount = 3, endOffset = 1.015625f)
        open(loops).use { stereo ->
            open(loops, spatialize = true).use { mono ->
                assertEquals(2, stereo.format.channels)
                assertEquals(1, mono.format.channels)
                assertEquals(stereo.format.sampleRate, mono.format.sampleRate)
                val pairs = stereo.read(65536).asShortBuffer()
                val samples = mono.read(65536).asShortBuffer()
                assertTrue(samples.remaining() > 0)
                assertEquals(samples.remaining() * 2, pairs.remaining())
                while (samples.hasRemaining()) {
                    assertEquals((pairs.get() + pairs.get()) / 2, samples.get().toInt())
                }
                assertEquals(0, mono.read(65536).remaining())
            }
        }
    }

    @Test
    fun `real OGG repeats the exact segment across unaligned reads without extending EOF`() {
        open(segment.copy(loopCount = 3)).use { stream ->
            val frameSize = stream.format.frameSize
            val cycle = stream.format.sampleRate.toInt() / 4 * frameSize
            val pcm = java.io.ByteArrayOutputStream()
            repeat(256) {
                val chunk = stream.read(1001)
                assertEquals(0, chunk.remaining() % frameSize)
                pcm.write(ByteArray(chunk.remaining()).also { chunk.get(it) })
            }
            val bytes = pcm.toByteArray()
            assertEquals(3 * cycle, bytes.size)
            assertContentEquals(bytes.copyOfRange(0, cycle), bytes.copyOfRange(2 * cycle, 3 * cycle))
            stream.updatePlaybackSettings(segment.copy(fadeOut = 1f), false, false)
            assertEquals(0, stream.read(512).remaining())
        }
    }

    @Test
    fun `one read can span many short loops and a seek preserves the remaining count`() {
        open(segment.copy(loopCount = 5, endOffset = 1.015625f)).use { stream ->
            val frameSize = stream.format.frameSize
            val framesPerLoop = (stream.format.sampleRate.toInt() / 64)
            val first = stream.read((framesPerLoop + 10) * frameSize)
            assertEquals((framesPerLoop + 10) * frameSize, first.remaining())
            stream.updateProcessing(AcousticEffects.NONE, 0f)
            val remaining = stream.read(65536)
            assertEquals(4 * framesPerLoop * frameSize, remaining.remaining())
            val cycle = ByteArray(framesPerLoop * frameSize)
            first.get(cycle)
            repeat(4) {
                assertContentEquals(cycle, ByteArray(cycle.size).also { remaining.get(it) })
            }
            assertEquals(0, stream.read(65536).remaining())
        }
    }

    @Test
    fun `seek repositions the real decoder and effects can be cleared after EOF`() {
        open().use { stream ->
            val original = stream.read(4096)
            assertTrue(original.remaining() > 0)
            stream.updateProcessing(AcousticEffects.NONE, 1.125f)
            var remaining = 0
            repeat(10) { remaining += stream.read(65536).remaining() }
            val rate = stream.format.sampleRate.toInt()
            assertEquals((rate * 5 / 4 - rate * 9 / 8) * stream.format.frameSize, remaining)
            stream.updateProcessing(AcousticEffects().balance(-1f), 0f)
            val leftOnly = stream.read(4096).asShortBuffer()
            assertTrue((0 until leftOnly.limit() step 2).any { leftOnly[it].toInt() != 0 })
            assertTrue((1 until leftOnly.limit() step 2).all { leftOnly[it].toInt() == 0 })
            stream.updateProcessing(AcousticEffects.NONE, 0f)
            assertEquals(original, stream.read(4096))
        }
    }
}
