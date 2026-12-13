package org.bmp.acoustic.client

import net.neoforged.api.distmarker.Dist
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.fml.common.EventBusSubscriber
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent
import net.neoforged.neoforge.event.level.LevelEvent
import kotlin.jvm.JvmStatic

@EventBusSubscriber(modid = "acoustic", value = [Dist.CLIENT])
class AcousticClientEvents private constructor() {
    companion object {
        @JvmStatic
        @SubscribeEvent
        fun onStreamStarted(event: PlayStreamingSourceEvent) {
            val instance = event.sound as? AcousticSoundInstance ?: return
            if (instance.isPlaybackPaused) event.channel.pause()
        }

        @JvmStatic
        @SubscribeEvent
        fun onLevelUnload(event: LevelEvent.Unload) {
            if (event.level.isClientSide) AcousticClientManager.resetSession()
        }

        @JvmStatic
        @SubscribeEvent
        fun onLoggingOut(event: ClientPlayerNetworkEvent.LoggingOut) {
            AcousticClientManager.resetSession()
        }
    }
}
