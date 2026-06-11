package org.bmp.acoustic.client

import net.minecraft.client.Minecraft
import net.minecraft.client.sounds.AudioStream
import net.minecraft.resources.ResourceLocation
import org.bmp.acoustic.PlayAcousticSoundPayload
import org.bmp.acoustic.StopAcousticSoundPayload
import java.util.concurrent.ConcurrentHashMap

object AcousticClientManager {
    private val activeSounds = ConcurrentHashMap<String, AcousticSoundInstance>()

    fun handlePlaySound(payload: PlayAcousticSoundPayload) {
        val mc = Minecraft.getInstance()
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
            activeSounds.remove(payload.instanceId)
        }
    }

    fun onSoundFinished(instanceId: String) {
        activeSounds.remove(instanceId)
    }

    fun createOpenALStream(location: ResourceLocation, instance: AcousticSoundInstance): AudioStream {
        val resource = Minecraft.getInstance().resourceManager.getResourceOrThrow(location)
        return OpenALAcousticStream(resource.open(), instance)
    }

    fun getActiveCount(): Int = activeSounds.size
    fun isPlaying(instanceId: String): Boolean = activeSounds.containsKey(instanceId)
}