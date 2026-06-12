package org.bmp.acoustic

import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.ResourceLocation
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.fml.common.EventBusSubscriber
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent
import org.bmp.acoustic.client.AcousticClientManager

/**
 * @param instanceId  уникальный ID для остановки конкретного экземпляра
 * @param loopCount   0 = бесконечно, 1 = один раз, N = N раз
 * @param endOffset   -1f = до конца файла
 * @param fadeIn      секунд нарастания громкости (0 = мгновенно)
 * @param fadeOut     секунд затухания перед концом (0 = мгновенно)
 * @param exclusive   если true, звук блокирует запуск других Acoustic-звуков до завершения
 * @param priority    приоритет музыкального арбитража; vanilla music имеет приоритет 0
 * @param priorityFadeOut секунд затухания вытесняемой музыки
 */
data class PlayAcousticSoundPayload(
    val instanceId: String,
    val location: ResourceLocation,
    val loopCount: Int,
    val startOffset: Float,
    val endOffset: Float,
    val volume: Float,
    val pitch: Float,
    val fadeIn: Float,
    val fadeOut: Float,
    val exclusive: Boolean,
    val priority: Int,
    val priorityFadeOut: Float,
) : CustomPacketPayload {

    companion object {
        val ID = CustomPacketPayload.Type<PlayAcousticSoundPayload>(
            ResourceLocation.fromNamespaceAndPath("acoustic", "play_sound")
        )
        val CODEC: StreamCodec<RegistryFriendlyByteBuf, PlayAcousticSoundPayload> =
            object : StreamCodec<RegistryFriendlyByteBuf, PlayAcousticSoundPayload> {
                override fun decode(buf: RegistryFriendlyByteBuf) = PlayAcousticSoundPayload(
                    instanceId = buf.readUtf(),
                    location = buf.readResourceLocation(),
                    loopCount = buf.readInt(),
                    startOffset = buf.readFloat(),
                    endOffset = buf.readFloat(),
                    volume = buf.readFloat(),
                    pitch = buf.readFloat(),
                    fadeIn = buf.readFloat(),
                    fadeOut = buf.readFloat(),
                    exclusive = buf.readBoolean(),
                    priority = buf.readInt(),
                    priorityFadeOut = buf.readFloat(),
                )

                override fun encode(buf: RegistryFriendlyByteBuf, v: PlayAcousticSoundPayload) {
                    buf.writeUtf(v.instanceId)
                    buf.writeResourceLocation(v.location)
                    buf.writeInt(v.loopCount)
                    buf.writeFloat(v.startOffset)
                    buf.writeFloat(v.endOffset)
                    buf.writeFloat(v.volume)
                    buf.writeFloat(v.pitch)
                    buf.writeFloat(v.fadeIn)
                    buf.writeFloat(v.fadeOut)
                    buf.writeBoolean(v.exclusive)
                    buf.writeInt(v.priority)
                    buf.writeFloat(v.priorityFadeOut)
                }
            }
    }

    override fun type() = ID
}

/**
 * @param fadeOut секунд плавного затухания; 0 = мгновенная остановка
 */
data class StopAcousticSoundPayload(
    val instanceId: String,
    val fadeOut: Float,
) : CustomPacketPayload {

    companion object {
        val ID = CustomPacketPayload.Type<StopAcousticSoundPayload>(
            ResourceLocation.fromNamespaceAndPath("acoustic", "stop_sound")
        )
        val CODEC: StreamCodec<RegistryFriendlyByteBuf, StopAcousticSoundPayload> =
            object : StreamCodec<RegistryFriendlyByteBuf, StopAcousticSoundPayload> {
                override fun decode(buf: RegistryFriendlyByteBuf) = StopAcousticSoundPayload(
                    instanceId = buf.readUtf(),
                    fadeOut = buf.readFloat(),
                )

                override fun encode(buf: RegistryFriendlyByteBuf, v: StopAcousticSoundPayload) {
                    buf.writeUtf(v.instanceId)
                    buf.writeFloat(v.fadeOut)
                }
            }
    }

    override fun type() = ID
}

@EventBusSubscriber(modid = "acoustic", bus = EventBusSubscriber.Bus.MOD)
object ModEvents {
    @SubscribeEvent
    fun registerPayloads(event: RegisterPayloadHandlersEvent) {
        val r = event.registrar("acoustic")

        r.playToClient(PlayAcousticSoundPayload.ID, PlayAcousticSoundPayload.CODEC) { payload, ctx ->
            ctx.enqueueWork { AcousticClientManager.handlePlaySound(payload) }
        }
        r.playToClient(StopAcousticSoundPayload.ID, StopAcousticSoundPayload.CODEC) { payload, ctx ->
            ctx.enqueueWork { AcousticClientManager.handleStopSound(payload) }
        }
    }
}
