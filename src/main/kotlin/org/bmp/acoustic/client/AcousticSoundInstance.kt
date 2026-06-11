package org.bmp.acoustic.client

import net.minecraft.client.resources.sounds.Sound
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.client.sounds.SoundManager
import net.minecraft.client.sounds.WeighedSoundEvents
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
    val startOffset get() = payload.startOffset
    val endOffset get() = payload.endOffset
    val loopCount get() = payload.loopCount
    val fadeInSeconds get() = payload.fadeIn
    val fadeOutSeconds get() = payload.fadeOut

    private val targetVolume = payload.volume
    private val fadeInTicks = (payload.fadeIn * 20f).toInt()
    private val fadeOutTicks = (payload.fadeOut * 20f).toInt()

    private val totalExpectedTicks: Int = run {
        if (payload.loopCount > 0 && payload.endOffset > 0f) {
            val loopDuration = (payload.endOffset - payload.startOffset).coerceAtLeast(0f)
            (loopDuration * payload.loopCount * 20f).toInt()
        } else -1
    }

    private var ticksElapsed = 0
    private var fadeOutEndTick = -1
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
        val ticks = (seconds * 20f).toInt().coerceAtLeast(1)
        fadeOutEndTick = ticksElapsed + ticks
    }

    override fun tick() {
        if (isStopped) {
            if (!finished) {
                finished = true
                AcousticClientManager.onSoundFinished(payload.instanceId)
            }
            return
        }

        ticksElapsed++

        val finalTick: Int = when {
            fadeOutEndTick > 0 -> fadeOutEndTick
            totalExpectedTicks > 0 -> totalExpectedTicks
            else -> -1
        }

        volume = computeVolume(ticksElapsed, finalTick)

        if (fadeOutEndTick in 1..ticksElapsed) {
            stopSound()
            finished = true
            AcousticClientManager.onSoundFinished(payload.instanceId)
        }
    }

    override fun resolve(manager: SoundManager): WeighedSoundEvents {
        val events = WeighedSoundEvents(soundId, null)
        events.addSound(dummySound)
        initSoundField(dummySound)
        return events
    }

    override fun getSound(): Sound = dummySound

    private fun computeVolume(elapsed: Int, total: Int): Float {
        var vol = targetVolume

        if (fadeInTicks > 0 && elapsed < fadeInTicks) {
            vol *= elapsed.toFloat() / fadeInTicks
        }

        if (fadeOutTicks > 0 && total > 0) {
            val remaining = total - elapsed
            if (remaining in 0 until fadeOutTicks) {
                vol *= remaining.toFloat() / fadeOutTicks
            }
        }

        return vol.coerceIn(0f, targetVolume)
    }
}