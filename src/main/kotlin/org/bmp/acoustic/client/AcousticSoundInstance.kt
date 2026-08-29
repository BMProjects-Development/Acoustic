package org.bmp.acoustic.client

import com.mojang.logging.LogUtils
import net.minecraft.Util
import net.minecraft.client.resources.sounds.Sound
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.client.sounds.AudioStream
import net.minecraft.client.sounds.SoundBufferLibrary
import net.minecraft.client.sounds.SoundManager
import net.minecraft.client.sounds.WeighedSoundEvents
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.util.valueproviders.ConstantFloat
import org.bmp.acoustic.AcousticPlaybackSettings
import org.bmp.acoustic.PlayAcousticSoundPayload
import org.bmp.acoustic.UpdateAcousticSoundPayload
import org.bmp.acoustic.client.source.AcousticClientEmitters
import org.bmp.acoustic.client.source.AcousticEmitterState
import org.bmp.acoustic.client.source.AcousticEmitterStateMachine
import org.bmp.acoustic.client.source.AcousticEmitterTracker
import org.bmp.acoustic.client.source.AcousticSourceWait
import org.bmp.acoustic.durationTicks
import org.bmp.acoustic.nonNegativeSeconds
import org.bmp.acoustic.playbackPitch
import org.bmp.acoustic.soundRange
import org.bmp.acoustic.soundPriority
import org.bmp.acoustic.source.SerializedAcousticEmitter
import org.bmp.acoustic.unitVolume
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.ceil

private val LOGGER = LogUtils.getLogger()

class AcousticSoundInstance(
    private val payload: PlayAcousticSoundPayload,
    initialEmitterTracker: AcousticEmitterTracker,
) : AcousticSoundBase(
    SoundEvent.createVariableRangeEvent(payload.location),
    SoundSource.MASTER,
    SoundInstance.createUnseededRandom(),
) {
    val instanceId get() = payload.instanceId
    val soundId get() = payload.location
    val startOffset get() = playbackSettings.startOffset
    val endOffset get() = playbackSettings.endOffset
    val loopCount get() = playbackSettings.loopCount
    val fadeInSeconds get() = playbackSettings.fadeIn
    val fadeOutSeconds get() = playbackSettings.fadeOut
    val repeatFadeInOnLoop get() = playbackSettings.repeatFadeInOnLoop
    val repeatFadeOutOnLoop get() = playbackSettings.repeatFadeOutOnLoop
    val blocksMinecraftMusic get() = exclusive || priority > 0
    val hasStarted get() = started
    val isReadyForMusicArbitration get() = started && streamReady

    @Volatile
    var attenuationDistance: Float = soundRange(payload.range)
        private set

    @Volatile
    var exclusive: Boolean = payload.exclusive
        private set

    @Volatile
    var priority: Int = soundPriority(payload.priority)
        private set

    @Volatile
    var priorityFadeOutSeconds: Float = nonNegativeSeconds(payload.priorityFadeOut)
        private set

    @Volatile
    private var playbackSettings = AcousticPlaybackSettings.from(payload)

    @Volatile
    private var stream: OpenALAcousticStream? = null

    @Volatile
    private var streamReady = false

    @Volatile
    private var emitterTracker: AcousticEmitterTracker = initialEmitterTracker

    private val lifecycleLock = Any()

    private val volumeTransition = AcousticParameterTransition(unitVolume(payload.volume))
    private val pitchTransition = AcousticParameterTransition(playbackPitch(payload.pitch))
    private var stopFadeElapsedTicks = 0
    private var stopFadeTicks = 0
    private var stopFadeStartVolume = volumeTransition.current

    @Volatile
    private var streamFailed = false

    private var finished = false
    private var started = false
    @Volatile
    private var disposed = false
    private var invalidPositionReported = false
    private var emitterFailureReported = false
    private val channelStateDirty = AtomicBoolean(true)
    private val emitterStateMachine = AcousticEmitterStateMachine()
    private val sourceWait = AcousticSourceWait(payload.sourceTimeout)

    private val dummySound = Sound(
        soundId,
        ConstantFloat.of(1f),
        ConstantFloat.of(1f),
        1,
        Sound.Type.FILE,
        true,
        false,
        ceil(attenuationDistance.toDouble()).toInt().coerceAtLeast(1),
    )

    init {
        this.looping = false
        this.volume = volumeTransition.current
        this.pitch = pitchTransition.current
        this.delay = 0
        this.relative = true
        this.attenuation = SoundInstance.Attenuation.NONE

        initSoundField(dummySound)
    }

    fun attachStream(stream: OpenALAcousticStream): Boolean {
        val attached = synchronized(lifecycleLock) {
            if (disposed) {
                false
            } else {
                this.stream = stream
                stream.updatePlaybackSettings(
                    settings = playbackSettings,
                    restartLoopCount = true,
                    restartFadeInCycle = true,
                )
                streamReady = true
                true
            }
        }
        if (!attached) stream.close()
        return attached
    }

    internal fun applyUpdate(update: UpdateAcousticSoundPayload): AcousticSoundUpdateImpact {
        val blockedMinecraftMusicBefore = blocksMinecraftMusic
        val priorityBefore = priority
        applyPlaybackUpdate(update)

        update.range?.let {
            val nextRange = soundRange(it)
            if (attenuationDistance != nextRange) {
                attenuationDistance = nextRange
                channelStateDirty.set(true)
            }
        }
        update.emitter?.let(::replaceEmitter)
        update.exclusive?.let { exclusive = it }
        update.priority?.let { priority = soundPriority(it) }
        update.priorityFadeOut?.let {
            priorityFadeOutSeconds = nonNegativeSeconds(it)
        }
        update.volume?.let {
            volumeTransition.update(
                target = unitVolume(it.value),
                transitionSeconds = nonNegativeSeconds(it.transition),
            )
        }
        update.pitch?.let {
            pitchTransition.update(
                target = playbackPitch(it.value),
                transitionSeconds = nonNegativeSeconds(it.transition),
            )
        }
        return AcousticSoundUpdateImpact(
            musicArbitrationChanged =
                blockedMinecraftMusicBefore != blocksMinecraftMusic || priorityBefore != priority,
        )
    }

    fun beginFadeOut(seconds: Float) {
        val ticks = durationTicks(seconds)
        if (ticks == 0) {
            stopSound()
            finishOnce()
            return
        }

        stopFadeElapsedTicks = 0
        stopFadeTicks = ticks
        stopFadeStartVolume = volume
    }

    fun onStreamFailed() {
        streamFailed = true
    }

    fun resolveStartState(): AcousticSoundStartState = evaluateStartState(advanceTimeout = false)

    fun tickStartState(): AcousticSoundStartState = evaluateStartState(advanceTimeout = true)

    private fun evaluateStartState(advanceTimeout: Boolean): AcousticSoundStartState {
        if (isStopped) return AcousticSoundStartState.REMOVED

        return when (refreshEmitter()) {
            AcousticEmitterState.Relative,
            is AcousticEmitterState.Available,
            -> AcousticSoundStartState.READY

            AcousticEmitterState.Pending,
            AcousticEmitterState.TemporarilyUnavailable,
            -> {
                if (sourceWait.hasExpired(advanceTimeout)) {
                    AcousticSoundStartState.REMOVED
                } else {
                    AcousticSoundStartState.PENDING
                }
            }

            AcousticEmitterState.Removed -> AcousticSoundStartState.REMOVED
        }
    }

    fun markStarted() {
        started = true
    }

    /** Refresh positions from render-driven attachments without touching playback time. */
    fun refreshEmitterPosition() {
        if (!started || isStopped) return
        if (refreshEmitter() === AcousticEmitterState.Removed) {
            stopSound()
            finishOnce()
        }
    }

    fun consumeChannelStateDirty(): Boolean = channelStateDirty.compareAndSet(true, false)

    fun dispose() {
        val attachedStream = synchronized(lifecycleLock) {
            if (disposed) return
            disposed = true
            streamReady = false
            stream.also { stream = null }
        }
        runCatching { emitterTracker.close() }
            .onFailure { error ->
                LOGGER.warn("Failed to close acoustic emitter for {}", payload.instanceId, error)
            }
        runCatching { attachedStream?.close() }
            .onFailure { error ->
                LOGGER.warn("Failed to close acoustic stream for {}", payload.instanceId, error)
            }
    }

    override fun tick() {
        if (isStopped) {
            finishOnce()
            return
        }

        if (streamFailed) {
            stopSound()
            finishOnce()
            return
        }

        if (stopFadeTicks > 0) {
            stopFadeElapsedTicks++
            val progress = stopFadeElapsedTicks.toFloat() / stopFadeTicks
            volume = (stopFadeStartVolume * (1f - progress)).coerceAtLeast(0f)
            if (stopFadeElapsedTicks >= stopFadeTicks) {
                stopSound()
                finishOnce()
            }
        } else {
            volume = volumeTransition.tick()
        }
        pitch = pitchTransition.tick()
    }

    override fun resolve(manager: SoundManager): WeighedSoundEvents {
        val events = WeighedSoundEvents(soundId, null)
        events.addSound(dummySound)
        initSoundField(dummySound)
        return events
    }

    override fun getSound(): Sound = dummySound

    override fun canStartSilent(): Boolean = true

    override fun getStream(
        soundBuffers: SoundBufferLibrary,
        sound: Sound,
        looping: Boolean,
    ): CompletableFuture<AudioStream> = CompletableFuture.supplyAsync(
        { AcousticClientManager.createOpenALStream(sound.path, this) },
        Util.nonCriticalIoPool(),
    )

    private fun finishOnce() {
        if (!finished) {
            finished = true
            AcousticClientManager.onSoundFinished(payload.instanceId, this)
        }
    }

    private fun applyPlaybackUpdate(update: UpdateAcousticSoundPayload) {
        if (!update.hasPlaybackSettingsUpdate()) return

        val applied = synchronized(lifecycleLock) {
            val next = playbackSettings.updated(
                loopCount = update.loopCount,
                startOffset = update.startOffset,
                endOffset = update.endOffset,
                fadeIn = update.fadeIn,
                fadeOut = update.fadeOut,
                repeatFadeInOnLoop = update.repeatFadeInOnLoop,
                repeatFadeOutOnLoop = update.repeatFadeOutOnLoop,
            ) ?: return@synchronized false

            playbackSettings = next
            stream?.updatePlaybackSettings(
                settings = next,
                restartLoopCount = update.loopCount != null,
                restartFadeInCycle =
                    update.loopCount != null ||
                        update.fadeIn != null ||
                        update.repeatFadeInOnLoop != null,
            )
            true
        }

        if (!applied) {
            LOGGER.warn(
                "Ignoring invalid acoustic playback update for {}: end offset must be greater than start offset or negative",
                payload.instanceId,
            )
        }
    }

    private fun replaceEmitter(serialized: SerializedAcousticEmitter) {
        val replacement = AcousticClientEmitters.create(serialized) ?: return
        val previous = emitterTracker
        emitterTracker = replacement
        sourceWait.reset()
        invalidPositionReported = false
        runCatching { previous.close() }
            .onFailure { error ->
                LOGGER.warn("Failed to close replaced acoustic emitter for {}", payload.instanceId, error)
            }
        if (started) refreshEmitterPosition()
    }

    private fun refreshEmitter(): AcousticEmitterState {
        val sampled = runCatching { requireNotNull(emitterTracker.sample()) }
        val state = sampled.getOrElse { error ->
            if (!emitterFailureReported) {
                LOGGER.error("Acoustic emitter failed for {}", payload.instanceId, error)
            }
            emitterFailureReported = true
            AcousticEmitterState.TemporarilyUnavailable
        }
        if (sampled.isSuccess) emitterFailureReported = false

        val evaluation = emitterStateMachine.apply(state)
        evaluation.invalidPosition?.let { position ->
            if (!invalidPositionReported) {
                invalidPositionReported = true
                LOGGER.warn(
                    "Ignoring non-finite acoustic emitter position for {}: {}",
                    payload.instanceId,
                    position,
                )
            }
        }
        if (evaluation.invalidPosition == null &&
            (state === AcousticEmitterState.Relative || state is AcousticEmitterState.Available)
        ) {
            invalidPositionReported = false
        }

        if (evaluation.channelStateChanged) {
            val channelState = evaluation.channelState
            x = channelState.position.x
            y = channelState.position.y
            z = channelState.position.z
            relative = channelState.relative
            attenuation = if (channelState.attenuated) {
                SoundInstance.Attenuation.LINEAR
            } else {
                SoundInstance.Attenuation.NONE
            }
            channelStateDirty.set(true)
        }
        return evaluation.lifecycle
    }
}

enum class AcousticSoundStartState {
    READY,
    PENDING,
    REMOVED,
}

internal data class AcousticSoundUpdateImpact(
    val musicArbitrationChanged: Boolean,
)
