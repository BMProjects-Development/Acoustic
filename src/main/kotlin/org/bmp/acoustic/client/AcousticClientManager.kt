package org.bmp.acoustic.client

import com.mojang.logging.LogUtils
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.client.sounds.AudioStream
import net.minecraft.resources.ResourceLocation
import org.bmp.acoustic.PlayAcousticSoundPayload
import org.bmp.acoustic.StopAcousticSoundPayload
import org.bmp.acoustic.UpdateAcousticSoundPayload
import org.bmp.acoustic.client.source.AcousticClientAttachments
import org.bmp.acoustic.client.source.AcousticClientEmitters
import java.util.concurrent.ConcurrentHashMap

private val LOGGER = LogUtils.getLogger()

/** Snapshot membership before applying updates that can stop other sounds. */
internal inline fun <T : Any> Map<String, T>.selectTargets(
    id: String,
    targetGroup: Boolean,
    groupOf: (T) -> ResourceLocation?,
): List<T> {
    if (!targetGroup) return listOfNotNull(get(id))
    val group = ResourceLocation.tryParse(id) ?: return emptyList()
    return values.filter { groupOf(it) == group }
}

object AcousticClientManager {
    private val activeSounds = ConcurrentHashMap<String, AcousticSoundInstance>()

    fun handlePlaySound(payload: PlayAcousticSoundPayload) {
        val emitterTracker = AcousticClientEmitters.create(payload.emitter) ?: return
        val instance = AcousticSoundInstance(payload, emitterTracker)
        activeSounds.put(payload.instanceId, instance)?.let { disposeSound(it, stop = true) }

        when (instance.resolveStartState()) {
            AcousticSoundStartState.READY -> startSound(payload.instanceId, instance)
            AcousticSoundStartState.PENDING -> Unit
            AcousticSoundStartState.REMOVED -> removeSound(payload.instanceId, instance)
        }
    }

    private fun targets(id: String, targetGroup: Boolean) =
        activeSounds.selectTargets(id, targetGroup) { it.group }

    fun handleStopSound(payload: StopAcousticSoundPayload) {
        for (instance in targets(payload.instanceId, payload.targetGroup)) {
            if (!instance.hasStarted) {
                removeSound(instance.instanceId, instance)
            } else if (payload.fadeOut > 0f) {
                instance.beginFadeOut(payload.fadeOut)
            } else if (activeSounds.remove(instance.instanceId, instance)) {
                disposeSound(instance, stop = true)
            }
        }
    }

    fun handleUpdateSound(payload: UpdateAcousticSoundPayload) {
        val changed = targets(payload.instanceId, payload.targetGroup).filter {
            it.applyUpdate(payload).musicArbitrationChanged
        }
        for (instance in changed) {
            reconcileUpdatedSound(instance.instanceId, instance)
        }
    }

    fun onSoundFinished(instanceId: String, instance: AcousticSoundInstance) {
        removeSound(instanceId, instance)
    }

    fun handleSoundHookReplacement(instance: AcousticSoundInstance) {
        removeSound(instance.instanceId, instance)
    }

    fun handleSoundEnginePlayResult(instance: AcousticSoundInstance, registered: Boolean) {
        if (activeSounds[instance.instanceId] !== instance) return
        if (!registered) removeSound(instance.instanceId, instance)
    }

    fun handleStreamReady(instance: AcousticSoundInstance) {
        if (activeSounds[instance.instanceId] !== instance || !instance.isReadyForMusicArbitration) return
        reconcileUpdatedSound(instance.instanceId, instance)
    }

    fun syncWithSoundEngine(liveInstances: Collection<SoundInstance>, paused: Boolean) {
        val liveAcousticInstances = liveInstances
            .filterIsInstance<AcousticSoundInstance>()
            .toSet()

        for ((instanceId, instance) in activeSounds) {
            if (!instance.hasStarted) {
                if (paused) continue
                when (instance.tickStartState()) {
                    AcousticSoundStartState.READY -> startSound(instanceId, instance)
                    AcousticSoundStartState.PENDING -> Unit
                    AcousticSoundStartState.REMOVED -> removeSound(instanceId, instance)
                }
            } else if (instance !in liveAcousticInstances) {
                removeSound(instanceId, instance)
            }
        }
    }

    fun refreshEmitterPositions() {
        for (instance in activeSounds.values) {
            instance.refreshEmitterPosition()
        }
    }

    fun handleSoundEngineReset() {
        val instances = activeSounds.values.toList()
        activeSounds.clear()
        instances.forEach { disposeSound(it, stop = true) }
    }

    fun resetSession() {
        handleSoundEngineReset()
        AcousticClientAttachments.clear()
    }

    internal fun createOpenALStream(location: ResourceLocation, instance: AcousticSoundInstance): AudioStream {
        try {
            val resource = Minecraft.getInstance().resourceManager.getResourceOrThrow(location)
            val stream = OpenALAcousticStream(resource.open(), instance)
            if (instance.attachStream(stream)) {
                Minecraft.getInstance().execute { handleStreamReady(instance) }
            }
            return stream
        } catch (error: Exception) {
            instance.onStreamFailed()
            LOGGER.warn("Failed to load acoustic stream {}", location, error)
            throw error
        }
    }

    fun getActiveCount(): Int = activeSounds.values.count(AcousticSoundInstance::hasStarted)
    fun isPlaying(instanceId: String): Boolean =
        activeSounds[instanceId]?.let { it.hasStarted && !it.isPlaybackPaused } == true
    fun isPaused(instanceId: String): Boolean = activeSounds[instanceId]?.isPlaybackPaused == true
    fun groupMembers(group: ResourceLocation): List<String> =
        activeSounds.values.filter { it.group == group }.map { it.instanceId }

    fun shouldBlockMinecraftMusic(): Boolean =
        AcousticMusicArbitration.shouldBlockMinecraftMusic(activeMusicStates())

    fun minecraftMusicFadeOutSeconds(): Float? =
        activeSounds.values
            .filter { it.isReadyForMusicArbitration && it.blocksMinecraftMusic }
            .minOfOrNull { it.priorityFadeOutSeconds }

    private fun activeMusicStates(): List<AcousticMusicState> =
        activeSounds
            .filterValues { it.isReadyForMusicArbitration }
            .map { (instanceId, instance) ->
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

    private fun startSound(instanceId: String, instance: AcousticSoundInstance) {
        if (activeSounds[instanceId] !== instance) return

        val decision = AcousticMusicArbitration.planIncoming(
            activeSounds = activeMusicStates(),
            exclusive = instance.exclusive,
            priority = instance.priority,
        )
        if (!decision.shouldPlay) {
            removeSound(instanceId, instance)
            return
        }

        instance.markStarted()
        Minecraft.getInstance().soundManager.play(instance)
    }

    private fun reconcileUpdatedSound(instanceId: String, instance: AcousticSoundInstance) {
        if (activeSounds[instanceId] !== instance || !instance.isReadyForMusicArbitration) return

        val decision = AcousticMusicArbitration.planUpdate(
            activeSounds = activeMusicStates(),
            updatedSound = instance.musicState(instanceId),
        )
        if (activeSounds[instanceId] !== instance || !instance.isReadyForMusicArbitration) return

        if (!decision.shouldPlay) {
            if (activeSounds.remove(instanceId, instance)) {
                disposeSound(instance, stop = true)
            }
            return
        }

        fadeOutSounds(decision.fadeOutInstanceIds, instance.priorityFadeOutSeconds)
    }

    private fun removeSound(instanceId: String, instance: AcousticSoundInstance) {
        if (activeSounds.remove(instanceId, instance)) {
            disposeSound(instance)
        }
    }

    private fun disposeSound(instance: AcousticSoundInstance, stop: Boolean = false) {
        if (stop) instance.stopSound()
        instance.dispose()
    }

    private fun AcousticSoundInstance.musicState(instanceId: String) = AcousticMusicState(
        instanceId = instanceId,
        blocksMinecraftMusic = blocksMinecraftMusic,
        priority = priority,
    )
}
