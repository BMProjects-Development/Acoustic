package org.bmp.acoustic.client

import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.client.sounds.AudioStream
import net.minecraft.resources.ResourceLocation
import org.bmp.acoustic.PlayAcousticSoundPayload
import org.bmp.acoustic.StopAcousticSoundPayload
import java.util.concurrent.ConcurrentHashMap

object AcousticClientManager {
    private val activeSounds = ConcurrentHashMap<String, AcousticSoundInstance>()

    fun handlePlaySound(payload: PlayAcousticSoundPayload) {
        val mc = Minecraft.getInstance()
        activeSounds.remove(payload.instanceId)?.let { stopSound(it) }

        val decision = AcousticMusicArbitration.planIncoming(
            activeSounds = activeMusicStates(),
            exclusive = payload.exclusive,
            priority = payload.priority,
        )
        if (!decision.shouldPlay) return
        fadeOutSounds(decision.fadeOutInstanceIds, payload.priorityFadeOut)

        val instance = AcousticSoundInstance(payload)
        activeSounds[payload.instanceId] = instance
        mc.soundManager.play(instance)
    }

    fun handleStopSound(payload: StopAcousticSoundPayload) {
        val instance = activeSounds[payload.instanceId] ?: return
        if (payload.fadeOut > 0f) {
            instance.beginFadeOut(payload.fadeOut)
        } else {
            instance.stopSound()
            AcousticSoundContext.unregister(instance)
            activeSounds.remove(payload.instanceId)
        }
    }

    fun onSoundFinished(instanceId: String) {
        activeSounds.remove(instanceId)
    }

    fun syncWithSoundEngine(liveInstances: Collection<SoundInstance>) {
        val liveAcousticInstances = liveInstances
            .filterIsInstance<AcousticSoundInstance>()
            .toSet()

        for ((instanceId, instance) in activeSounds) {
            if (instance !in liveAcousticInstances) {
                AcousticSoundContext.unregister(instance)
                activeSounds.remove(instanceId, instance)
            }
        }
    }

    fun createOpenALStream(location: ResourceLocation, instance: AcousticSoundInstance): AudioStream {
        val resource = Minecraft.getInstance().resourceManager.getResourceOrThrow(location)
        return OpenALAcousticStream(resource.open(), instance)
    }

    fun getActiveCount(): Int = activeSounds.size
    fun isPlaying(instanceId: String): Boolean = activeSounds.containsKey(instanceId)

    fun shouldBlockMinecraftMusic(): Boolean =
        AcousticMusicArbitration.shouldBlockMinecraftMusic(activeMusicStates())

    private fun activeMusicStates(): List<AcousticMusicState> =
        activeSounds.map { (instanceId, instance) ->
            AcousticMusicState(
                instanceId = instanceId,
                blocksMinecraftMusic = instance.blocksMinecraftMusic,
                priority = instance.priority,
            )
        }

    private fun fadeOutSounds(instanceIds: Set<String>, seconds: Float) {
        for (instanceId in instanceIds) {
            activeSounds[instanceId]?.beginFadeOut(seconds)
        }
    }

    private fun stopSound(instance: AcousticSoundInstance) {
        instance.stopSound()
        AcousticSoundContext.unregister(instance)
    }
}
