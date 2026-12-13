package org.bmp.acoustic.client

import org.bmp.acoustic.AcousticEffects
import java.nio.ShortBuffer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AcousticEffectProcessorTest {
    private fun AcousticEffectProcessor.process(vararg input: Short) =
        input.also { process(ShortBuffer.wrap(it)) }

    @Test
    fun `default preset is bit exact and nonfinite controls have safe defaults`() {
        val raw = shortArrayOf(-32768, 32767, 1, -3)
        val none = AcousticEffects().balance(Float.NaN).lowPass(Float.POSITIVE_INFINITY)
            .highPass(-1f).echo(-1f, Float.NaN).tremolo(-5f, -1f)
        assertEquals(AcousticEffects.NONE, none)
        assertContentEquals(raw, AcousticEffectProcessor(44100, 2, none).process(*raw))
        assertEquals(AcousticEffects(20000f, 20000f, 1f, 2f, 1f, 30f, 1f),
            AcousticEffects().highPass(1e8f).lowPass(1e8f).balance(8f).echo(60f, 2f).tremolo(90f, 3f))
    }

    @Test
    fun `echo remembers earlier buffers and never mixes left into right`() {
        val processor = AcousticEffectProcessor(1000, 2, AcousticEffects().echo(0.002f, 0.25f))
        assertContentEquals(shortArrayOf(750, 0), processor.process(1000, 0))
        assertContentEquals(shortArrayOf(0, 0, 250, 0), processor.process(0, 0, 0, 0))
    }

    @Test
    fun `balance leaves mono alone and tremolo carries its phase across reads`() {
        val processor = AcousticEffectProcessor(100, 1, AcousticEffects().balance(-1f).tremolo(25f, 1f))
        assertContentEquals(shortArrayOf(1000, 500), processor.process(1000, 1000))
        assertContentEquals(shortArrayOf(0, 500, 1000), processor.process(1000, 1000, 1000))
    }

    @Test
    fun `low pass smooths steps and high pass rejects steady levels`() {
        val input = ShortArray(200) { 10000 }
        val low = AcousticEffectProcessor(1000, 1, AcousticEffects().lowPass(20f)).process(*input)
        val high = AcousticEffectProcessor(1000, 1, AcousticEffects().highPass(20f)).process(*input)
        assertTrue(low.first() in 1..9999)
        assertEquals(10000, low.last().toInt())
        assertTrue(high.first() in 1..9999)
        assertEquals(0, high.last().toInt())
    }
}
