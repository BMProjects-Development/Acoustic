package org.bmp.acoustic.client

import net.minecraft.client.resources.sounds.Sound
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.client.sounds.SoundManager
import net.minecraft.client.sounds.WeighedSoundEvents
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.util.valueproviders.ConstantFloat
import org.bmp.acoustic.PlayAcousticSoundPayload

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
    val startOffset get() = payload.startOffset
    val endOffset get() = payload.endOffset
    val loopCount get() = payload.loopCount
    val fadeInSeconds get() = payload.fadeIn
    val fadeOutSeconds get() = payload.fadeOut
    val exclusive get() = payload.exclusive
    val priority get() = payload.priority.coerceAtLeast(0)
    val priorityFadeOutSeconds get() = payload.priorityFadeOut
    val blocksMinecraftMusic get() = payload.exclusive || priority > 0

    private val targetVolume = payload.volume
    private var stopFadeElapsedTicks = 0
    private var stopFadeTicks = 0
    private var stopFadeStartVolume = targetVolume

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
        this.volume = payload.volume
        this.pitch = payload.pitch
        this.delay = 0
        this.relative = true
        this.attenuation = SoundInstance.Attenuation.NONE

        initSoundField(dummySound)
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
            volume = (stopFadeStartVolume * (1f - progress)).coerceIn(0f, targetVolume)
            if (stopFadeElapsedTicks >= stopFadeTicks) {
                stopSound()
                finishOnce()
            }
        } else {
            volume = targetVolume
        }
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
}
