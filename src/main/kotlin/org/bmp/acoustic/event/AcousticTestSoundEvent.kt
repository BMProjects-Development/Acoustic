package org.bmp.acoustic.event

import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.block.Blocks
import net.neoforged.neoforge.event.level.BlockEvent
import org.bmp.acoustic.Acoustic
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object AcousticTestSoundEvent {
    private const val START_VOLUME = 0.2f
    private const val VOLUME_STEP = 0.2f
    private const val VOLUME_TRANSITION_SECONDS = 0.35f
    private const val STOP_FADE_OUT_SECONDS = 5f

    private val testSound = ResourceLocation.fromNamespaceAndPath("acoustic", "test")
    private val activeSounds = ConcurrentHashMap<UUID, TestSoundState>()

    fun onBlockBreak(event: BlockEvent.BreakEvent) {
        val player = event.player as? ServerPlayer ?: return

        when (event.state.block) {
            Blocks.STONE -> playOrIncreaseVolume(player)
            Blocks.COBBLESTONE -> stop(player)
        }
    }

    private fun playOrIncreaseVolume(player: ServerPlayer) {
        activeSounds.compute(player.uuid) { _, current ->
            if (current == null) {
                val instanceId = UUID.randomUUID().toString()
                Acoustic.soundManager
                    .play(testSound, player)
                    .loop()
                    .volume(START_VOLUME)
                    .exclusive()
                    .withId(instanceId)
                    .execute()

                TestSoundState(instanceId, START_VOLUME)
            } else {
                val nextVolume = current.volume + VOLUME_STEP
                Acoustic.soundManager
                    .update(current.instanceId, player)
                    .volume(nextVolume, transition = VOLUME_TRANSITION_SECONDS)
                    .execute()

                current.copy(volume = nextVolume)
            }
        }
    }

    private fun stop(player: ServerPlayer) {
        val current = activeSounds.remove(player.uuid) ?: return
        Acoustic.soundManager
            .stop(current.instanceId, player)
            .fadeOut(STOP_FADE_OUT_SECONDS)
            .execute()
    }
}

private data class TestSoundState(
    val instanceId: String,
    val volume: Float,
)
