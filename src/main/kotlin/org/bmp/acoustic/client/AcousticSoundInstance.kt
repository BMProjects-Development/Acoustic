package org.bmp.acoustic.client

import com.mojang.logging.LogUtils
import net.minecraft.client.resources.sounds.Sound
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.client.sounds.SoundManager
import net.minecraft.client.sounds.WeighedSoundEvents
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.util.valueproviders.ConstantFloat
import org.bmp.acoustic.AcousticPlaybackSettings
import org.bmp.acoustic.PlayAcousticSoundPayload
import org.bmp.acoustic.UpdateAcousticSoundPayload
import org.bmp.acoustic.nonNegativeSeconds
import org.bmp.acoustic.playbackPitch
import org.bmp.acoustic.soundPriority
import org.bmp.acoustic.unitVolume

private val LOGGER = LogUtils.getLogger()

class AcousticSoundInstance(
    private val payload: PlayAcousticSoundPayload,
) : AcousticSoundBase(
    SoundEvent.createVariableRangeEvent(payload.location),
    SoundSource.MASTER,
    SoundInstance.createUnseededRandom(),
) {
    val soundId get() = payload.location
    val streamLocation: ResourceLocation = ResourceLocation.fromNamespaceAndPath(
        payload.location.namespace,
        "sounds/${payload.location.path}.ogg",
    )
    val startOffset get() = playbackSettings.startOffset
    val endOffset get() = playbackSettings.endOffset
    val loopCount get() = playbackSettings.loopCount
    val fadeInSeconds get() = playbackSettings.fadeIn
    val fadeOutSeconds get() = playbackSettings.fadeOut
    val repeatFadeInOnLoop get() = playbackSettings.repeatFadeInOnLoop
    val repeatFadeOutOnLoop get() = playbackSettings.repeatFadeOutOnLoop
    val blocksMinecraftMusic get() = exclusive || priority > 0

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

    private val volumeTransition = AcousticParameterTransition(unitVolume(payload.volume))
    private val pitchTransition = AcousticParameterTransition(playbackPitch(payload.pitch))
    private var stopFadeElapsedTicks = 0
    private var stopFadeTicks = 0
    private var stopFadeStartVolume = volumeTransition.current

    @Volatile
    private var streamFailed = false

    private var finished = false

    private val dummySound = Sound(
        soundId,
        ConstantFloat.of(1f),
        ConstantFloat.of(1f),
        1,
        Sound.Type.FILE,
        true,
        false,
        16,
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

    fun attachStream(stream: OpenALAcousticStream) {
        this.stream = stream
        stream.updatePlaybackSettings(playbackSettings)
    }

    fun applyUpdate(update: UpdateAcousticSoundPayload) {
        applyPlaybackUpdate(update)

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
    }

    fun beginFadeOut(seconds: Float) {
        if (seconds <= 0f) {
            stopSound()
            finishOnce()
            return
        }

        stopFadeElapsedTicks = 0
        stopFadeTicks = (seconds * 20f).toInt().coerceAtLeast(1)
        stopFadeStartVolume = volume
    }

    fun onStreamFailed() {
        streamFailed = true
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

    private fun finishOnce() {
        if (!finished) {
            finished = true
            AcousticClientManager.onSoundFinished(payload.instanceId)
        }
    }

    private fun applyPlaybackUpdate(update: UpdateAcousticSoundPayload) {
        if (!update.hasPlaybackSettingsUpdate()) return

        val next = playbackSettings.updated(
            loopCount = update.loopCount,
            startOffset = update.startOffset,
            endOffset = update.endOffset,
            fadeIn = update.fadeIn,
            fadeOut = update.fadeOut,
            repeatFadeInOnLoop = update.repeatFadeInOnLoop,
            repeatFadeOutOnLoop = update.repeatFadeOutOnLoop,
        )

        if (next == null) {
            LOGGER.warn(
                "Ignoring invalid acoustic playback update for {}: end offset must be greater than start offset or negative",
                payload.instanceId,
            )
            return
        }

        playbackSettings = next
        stream?.updatePlaybackSettings(next)
    }
}
