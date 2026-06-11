package org.bmp.acoustic.client

import net.minecraft.client.sounds.AudioStream
import org.lwjgl.stb.STBVorbis
import org.lwjgl.stb.STBVorbisInfo
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import java.io.InputStream
import java.nio.ByteBuffer
import javax.sound.sampled.AudioFormat

class OpenALAcousticStream(
    inputStream: InputStream,
    private val instance: AcousticSoundInstance,
) : AudioStream {

    private var handle: Long = 0L
    private lateinit var format: AudioFormat
    private var sampleRate: Int = 0
    private var channels: Int = 0
    private var fileBuffer: ByteBuffer? = null
    private var isClosed = false

    private var loopsCompleted = 0

    init {
        try {
            val bytes = inputStream.readBytes()
            inputStream.close()

            fileBuffer = MemoryUtil.memAlloc(bytes.size).apply {
                put(bytes)
                flip()
            }

            MemoryStack.stackPush().use { stack ->
                val error = stack.mallocInt(1)
                handle = STBVorbis.stb_vorbis_open_memory(fileBuffer!!, error, null)
                check(handle != 0L) { "STB vorbis open failed, error=${error[0]}" }

                val info = STBVorbisInfo.malloc(stack)
                STBVorbis.stb_vorbis_get_info(handle, info)
                channels = info.channels()
                sampleRate = info.sample_rate()
                format = AudioFormat(sampleRate.toFloat(), 16, channels, true, false)
            }

            seekToStart()
        } catch (e: Exception) {
            e.printStackTrace()
            isClosed = true
            if (!::format.isInitialized)
                format = AudioFormat(48000f, 16, 2, true, false)
        }
    }

    override fun getFormat(): AudioFormat = format

    override fun read(size: Int): ByteBuffer {
        val result = MemoryUtil.memAlloc(size)

        if (isClosed || handle == 0L) {
            result.limit(0)
            return result
        }

        var bytesWritten = 0

        while (bytesWritten < size) {
            val currentSample = STBVorbis.stb_vorbis_get_sample_offset(handle)
            var maxSamples = (size - bytesWritten) / (2 * channels)
            if (maxSamples <= 0) break

            if (instance.endOffset > 0f) {
                val endSample = (instance.endOffset * sampleRate).toInt()
                val remaining = endSample - currentSample
                if (remaining <= 0) {
                    if (tryLoop()) continue else break
                }
                maxSamples = minOf(maxSamples, remaining)
            }

            val tempShorts = MemoryUtil.memAllocShort(maxSamples * channels)

            val samplesRead = STBVorbis.stb_vorbis_get_samples_short_interleaved(handle, channels, tempShorts)

            if (samplesRead <= 0) {
                MemoryUtil.memFree(tempShorts)
                if (tryLoop()) continue else break
            }

            val shortsCount = samplesRead * channels
            tempShorts.limit(shortsCount)
            result.position(bytesWritten)
            result.asShortBuffer().put(tempShorts)
            bytesWritten += shortsCount * 2
            MemoryUtil.memFree(tempShorts)
        }

        result.position(0)
        result.limit(bytesWritten)
        return result
    }

    private fun tryLoop(): Boolean {
        val count = instance.loopCount
        if (count == 0) {
            seekToStart()
            return true
        }
        if (loopsCompleted >= count - 1) return false
        loopsCompleted++
        seekToStart()
        return true
    }

    private fun seekToStart() {
        val startSample = (instance.startOffset * sampleRate).toInt().coerceAtLeast(0)
        STBVorbis.stb_vorbis_seek(handle, startSample)
    }

    override fun close() {
        if (!isClosed) {
            isClosed = true
            if (handle != 0L) {
                STBVorbis.stb_vorbis_close(handle)
                handle = 0L
            }
            fileBuffer?.let { MemoryUtil.memFree(it) }
            fileBuffer = null
        }
    }
}