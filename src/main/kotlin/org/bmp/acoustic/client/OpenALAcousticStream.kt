package org.bmp.acoustic.client

import net.minecraft.client.sounds.AudioStream
import org.bmp.acoustic.AcousticEffects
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

private val EMPTY_BUFFER = ByteBuffer.allocateDirect(0)

class OpenALAcousticStream internal constructor(
    inputStream: InputStream,
    initialSettings: AcousticPlaybackSettings,
    private val spatialize: Boolean = false,
    val metadata: AcousticStreamMetadata? = null,
) : AudioStream {
    constructor(inputStream: InputStream, instance: AcousticSoundInstance) :
        this(inputStream, instance.playbackSnapshot(), instance.isSpatialStream,
            AcousticStreamMetadata(instance.source, instance.soundId))

    private var handle: Long = 0L
    private lateinit var format: AudioFormat
    private var sampleRate: Int = 0
    private var channels: Int = 0
    private var fileChannels: Int = 0
    private var fileBuffer: ByteBuffer? = null
    private var isClosed = false
    private val playbackLock = Any()

    private var timeline: AcousticPlaybackTimeline? = null
    private var loopState: AcousticLoopState? = null
    private var decodedEndReached = false
    // Vorbis may have decoded part of a frame ahead of the samples returned to us.
    private var nextSample = 0
    private var preset = AcousticEffects.NONE
    private lateinit var processor: AcousticEffectProcessor

    init {
        try {
            val bytes = inputStream.use(InputStream::readBytes)

            val encoded = MemoryUtil.memAlloc(bytes.size).apply {
                put(bytes)
                flip()
            }
            fileBuffer = encoded

            MemoryStack.stackPush().use { stack ->
                val error = stack.mallocInt(1)
                handle = STBVorbis.stb_vorbis_open_memory(encoded, error, null)
                check(handle != 0L) { "STB vorbis open failed, error=${error[0]}" }

                val info = STBVorbisInfo.malloc(stack)
                STBVorbis.stb_vorbis_get_info(handle, info)
                fileChannels = info.channels()
                sampleRate = info.sample_rate()
                require(fileChannels in 1..2 && sampleRate in 1..384000) {
                    "Unsupported OGG format: $fileChannels channels, $sampleRate Hz"
                }
                channels = if (spatialize) 1 else fileChannels
                processor = AcousticEffectProcessor(sampleRate, channels, preset)
                format = AudioFormat(sampleRate.toFloat(), 16, channels, true, false)
            }

            updatePlaybackSettings(initialSettings)
        } catch (e: Exception) {
            releaseNativeResources()
            isClosed = true
            decodedEndReached = true
            throw e
        }
    }

    override fun getFormat(): AudioFormat = format

    fun updatePlaybackSettings(
        settings: AcousticPlaybackSettings,
        restartLoopCount: Boolean = true,
        restartFadeInCycle: Boolean = true,
    ) {
        synchronized(playbackLock) {
            if (isClosed || handle == 0L) return

            val currentLoopState = loopState
            val nextLoopState = if (restartLoopCount || currentLoopState == null) {
                AcousticLoopState(settings.loopCount)
            } else {
                currentLoopState
            }
            val fadeInOriginSegmentIndex = if (restartFadeInCycle) {
                nextLoopState.segmentIndex
            } else {
                timeline?.fadeInOriginSegmentIndex ?: nextLoopState.segmentIndex
            }
            val nextTimeline = AcousticPlaybackTimeline(
                sampleRate = sampleRate,
                totalSamples = STBVorbis.stb_vorbis_stream_length_in_samples(handle),
                startSeconds = settings.startOffset,
                endSeconds = settings.endOffset,
                fadeInSeconds = settings.fadeIn,
                fadeOutSeconds = settings.fadeOut,
                repeatFadeInOnLoop = settings.repeatFadeInOnLoop,
                repeatFadeOutOnLoop = settings.repeatFadeOutOnLoop,
                fadeInOriginSegmentIndex = fadeInOriginSegmentIndex,
            )

            timeline = nextTimeline
            loopState = nextLoopState

            if (nextTimeline.segmentLengthSamples <= 0) {
                markDecodedEnd()
                return
            }

            if (currentLoopState == null) {
                check(seekToStart()) { "STB vorbis seek to playback start failed" }
                decodedEndReached = false
            } else if (nextSample !in nextTimeline.segmentStartSample until nextTimeline.segmentEndSample) {
                if (!restartLoopCount && nextSample == nextTimeline.segmentEndSample) return
                decodedEndReached = !seekToStart()
            } else {
                decodedEndReached = false
            }
        }
    }

    internal fun hasPlayableSegment(): Boolean = synchronized(playbackLock) {
        !isClosed && !decodedEndReached && (timeline?.segmentLengthSamples ?: 0) > 0
    }

    internal fun updateProcessing(effects: AcousticEffects, seekSeconds: Float?) {
        synchronized(playbackLock) {
            if (isClosed || handle == 0L) return
            if (effects != preset || seekSeconds != null) {
                preset = effects
                processor = AcousticEffectProcessor(sampleRate, channels, preset)
            }
            if (seekSeconds == null) return
            val current = timeline ?: return
            decodedEndReached = current.segmentLengthSamples == 0 || !seek(current.seekSample(seekSeconds))
        }
    }

    override fun read(size: Int): ByteBuffer = synchronized(playbackLock) {
        val playbackTimeline = timeline
        if (isClosed || handle == 0L || decodedEndReached ||
            playbackTimeline == null || playbackTimeline.segmentLengthSamples <= 0
        ) return@synchronized EMPTY_BUFFER.duplicate()

        // Minecraft queues four buffers. Limit lookahead to roughly half a second at pitch 1.
        val frameBytes = Short.SIZE_BYTES * channels
        val frames = minOf(size / frameBytes, (sampleRate / 8).coerceAtLeast(1))
        if (frames <= 0) return@synchronized EMPTY_BUFFER.duplicate()

        // SoundBuffer drops the ByteBuffer reference after upload without calling memFree.
        val result = ByteBuffer.allocateDirect(frames * fileChannels * Short.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        val output = result.asShortBuffer()
        var written = 0
        var retriedAfterEmptyDecode = false
        while (written < frames && !decodedEndReached) {
            val remaining = playbackTimeline.segmentEndSample - nextSample
            if (remaining <= 0) {
                if (tryLoop()) continue
                markDecodedEnd()
                break
            }

            val count = minOf(frames - written, remaining)
            output.position(written * channels)
            val samples = output.slice().limit(count * fileChannels)
            val read = STBVorbis.stb_vorbis_get_samples_short_interleaved(handle, fileChannels, samples)
            if (read <= 0) {
                if (!retriedAfterEmptyDecode && tryLoop()) {
                    retriedAfterEmptyDecode = true
                    continue
                }
                markDecodedEnd()
                break
            }

            retriedAfterEmptyDecode = false
            // Compact L/R frames in place before effects. Summing in Int avoids PCM16 overflow.
            if (fileChannels == 2 && channels == 1) {
                for (i in 0 until read) {
                    samples.put(i, ((samples[i * 2] + samples[i * 2 + 1]) / 2).toShort())
                }
            }
            samples.limit(read * channels)
            processor.process(samples)
            applyPlaybackEnvelope(samples, playbackTimeline, nextSample, read)
            nextSample += read
            written += read
        }
        result.limit(written * frameBytes)
    }

    private fun tryLoop(): Boolean {
        val loop = loopState ?: return false
        if (!loop.shouldRestart()) return false
        return seekToStart().also { succeeded ->
            if (!succeeded) markDecodedEnd()
        }
    }

    private fun seekToStart(): Boolean =
        seek(timeline?.segmentStartSample ?: 0)

    private fun seek(sample: Int): Boolean {
        if (!STBVorbis.stb_vorbis_seek(handle, sample)) return false
        nextSample = sample
        return true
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
        if (playbackTimeline.fadeInSamples == 0 && playbackTimeline.fadeOutSamples == 0) return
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
                releaseNativeResources()
            }
        }
    }

    private fun releaseNativeResources() {
        if (handle != 0L) {
            STBVorbis.stb_vorbis_close(handle)
            handle = 0L
        }
        fileBuffer?.let(MemoryUtil::memFree)
        fileBuffer = null
    }
}
