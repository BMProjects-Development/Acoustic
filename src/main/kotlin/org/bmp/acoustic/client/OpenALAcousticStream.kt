package org.bmp.acoustic.client

import com.mojang.logging.LogUtils
import net.minecraft.client.sounds.AudioStream
import org.bmp.acoustic.AcousticPlaybackSettings
import org.lwjgl.stb.STBVorbis
import org.lwjgl.stb.STBVorbisInfo
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import javax.sound.sampled.AudioFormat

private val LOGGER = LogUtils.getLogger()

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
    private val playbackLock = Any()

    private var timeline: AcousticPlaybackTimeline? = null
    private var loopState: AcousticLoopState? = null
    private var decodedEndReached = false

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

            timeline = AcousticPlaybackTimeline(
                sampleRate = sampleRate,
                totalSamples = STBVorbis.stb_vorbis_stream_length_in_samples(handle),
                startSeconds = instance.startOffset,
                endSeconds = instance.endOffset,
                fadeInSeconds = instance.fadeInSeconds,
                fadeOutSeconds = instance.fadeOutSeconds,
                repeatFadeInOnLoop = instance.repeatFadeInOnLoop,
                repeatFadeOutOnLoop = instance.repeatFadeOutOnLoop,
            )
            loopState = AcousticLoopState(instance.loopCount)

            seekToStart()
        } catch (e: Exception) {
            LOGGER.warn("Failed to open acoustic stream {}", instance.soundId, e)
            isClosed = true
            decodedEndReached = true
            instance.onStreamFailed()
            if (!::format.isInitialized)
                format = AudioFormat(48000f, 16, 2, true, false)
        }
    }

    override fun getFormat(): AudioFormat = format

    fun updatePlaybackSettings(settings: AcousticPlaybackSettings) {
        synchronized(playbackLock) {
            if (isClosed || handle == 0L) return

            val nextTimeline = AcousticPlaybackTimeline(
                sampleRate = sampleRate,
                totalSamples = STBVorbis.stb_vorbis_stream_length_in_samples(handle),
                startSeconds = settings.startOffset,
                endSeconds = settings.endOffset,
                fadeInSeconds = settings.fadeIn,
                fadeOutSeconds = settings.fadeOut,
                repeatFadeInOnLoop = settings.repeatFadeInOnLoop,
                repeatFadeOutOnLoop = settings.repeatFadeOutOnLoop,
            )

            timeline = nextTimeline
            loopState = AcousticLoopState(settings.loopCount)

            if (nextTimeline.segmentLengthSamples <= 0) {
                markDecodedEnd()
                return
            }

            val currentSample = STBVorbis.stb_vorbis_get_sample_offset(handle)
            if (currentSample !in nextTimeline.segmentStartSample until nextTimeline.segmentEndSample) {
                seekToStart()
            }
        }
    }

    override fun read(size: Int): ByteBuffer {
        return synchronized(playbackLock) {
            val result = MemoryUtil.memAlloc(size).order(ByteOrder.nativeOrder())
            val playbackTimeline = timeline

            if (isClosed || handle == 0L || decodedEndReached ||
                playbackTimeline == null || playbackTimeline.segmentLengthSamples <= 0
            ) {
                markDecodedEnd()
                result.limit(0)
                result
            } else {
                var bytesWritten = 0

                while (bytesWritten < size && !decodedEndReached) {
                    val currentSample = STBVorbis.stb_vorbis_get_sample_offset(handle)
                    var maxSamples = (size - bytesWritten) / (Short.SIZE_BYTES * channels)
                    if (maxSamples <= 0) break

                    val remaining = playbackTimeline.segmentEndSample - currentSample
                    if (remaining <= 0) {
                        if (tryLoop()) continue

                        markDecodedEnd()
                        break
                    }
                    maxSamples = minOf(maxSamples, remaining)

                    val tempShorts = MemoryUtil.memAllocShort(maxSamples * channels)
                    try {
                        val samplesRead = STBVorbis.stb_vorbis_get_samples_short_interleaved(handle, channels, tempShorts)

                        if (samplesRead <= 0) {
                            if (tryLoop()) continue

                            markDecodedEnd()
                            break
                        }

                        val shortsCount = samplesRead * channels
                        tempShorts.limit(shortsCount)
                        applyPlaybackEnvelope(tempShorts, playbackTimeline, currentSample, samplesRead)
                        result.position(bytesWritten)
                        result.asShortBuffer().put(tempShorts)
                        bytesWritten += shortsCount * Short.SIZE_BYTES
                    } finally {
                        MemoryUtil.memFree(tempShorts)
                    }
                }

                result.position(0)
                result.limit(bytesWritten)
                result
            }
        }
    }

    private fun tryLoop(): Boolean {
        val loop = loopState ?: return false
        if (!loop.shouldRestart()) return false
        seekToStart()
        return true
    }

    private fun seekToStart() {
        STBVorbis.stb_vorbis_seek(handle, timeline?.segmentStartSample ?: 0)
    }

    private fun applyPlaybackEnvelope(
        samples: ShortBuffer,
        playbackTimeline: AcousticPlaybackTimeline,
        firstSample: Int,
        samplesRead: Int,
    ) {
        val loop = loopState
        val segmentIndex = loop?.segmentIndex ?: 0
        val isFinalSegment = loop?.isFinalSegment ?: true
        for (sampleIndex in 0 until samplesRead) {
            val factor = playbackTimeline.volumeFactor(
                sample = firstSample + sampleIndex,
                segmentIndex = segmentIndex,
                isFinalSegment = isFinalSegment,
            )
            if (factor >= 0.9999f) continue

            val frameOffset = sampleIndex * channels
            for (channel in 0 until channels) {
                val index = frameOffset + channel
                val scaled = (samples[index].toFloat() * factor).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                samples.put(index, scaled.toShort())
            }
        }
    }

    private fun markDecodedEnd() {
        decodedEndReached = true
    }

    override fun close() {
        synchronized(playbackLock) {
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
}
