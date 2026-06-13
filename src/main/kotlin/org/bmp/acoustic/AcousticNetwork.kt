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
 * @param instanceId unique ID used to stop this specific playback instance
 * @param loopCount 0 = infinite, 1 = once, N = exactly N times
 * @param endOffset -1f = play until the end of the file
 * @param fadeIn volume fade-in duration in seconds (0 = immediate)
 * @param fadeOut fade-out duration before the segment ends (0 = immediate)
 * @param repeatFadeInOnLoop when true, fade-in is applied to every looped segment
 * @param repeatFadeOutOnLoop when true, fade-out is applied to every looped segment
 * @param exclusive when true, this sound blocks other Acoustic managed sounds until it ends
 * @param priority music arbitration priority; vanilla music has priority 0
 * @param priorityFadeOut fade-out duration in seconds for displaced music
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
    val repeatFadeInOnLoop: Boolean = true,
    val repeatFadeOutOnLoop: Boolean = true,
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
                    repeatFadeInOnLoop = buf.readBoolean(),
                    repeatFadeOutOnLoop = buf.readBoolean(),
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
                    buf.writeBoolean(v.repeatFadeInOnLoop)
                    buf.writeBoolean(v.repeatFadeOutOnLoop)
                }
            }
    }

    override fun type() = ID
}

/**
 * @param fadeOut fade-out duration in seconds; 0 = stop immediately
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

data class UpdateAcousticSoundPayload(
    val instanceId: String,
    val loopCount: Int?,
    val startOffset: Float?,
    val endOffset: Float?,
    val volume: AcousticFloatUpdate?,
    val pitch: AcousticFloatUpdate?,
    val fadeIn: Float?,
    val fadeOut: Float?,
    val exclusive: Boolean?,
    val priority: Int?,
    val priorityFadeOut: Float?,
    val repeatFadeInOnLoop: Boolean? = null,
    val repeatFadeOutOnLoop: Boolean? = null,
) : CustomPacketPayload {

    fun hasPlaybackSettingsUpdate(): Boolean =
        loopCount != null ||
            startOffset != null ||
            endOffset != null ||
            fadeIn != null ||
            fadeOut != null ||
            repeatFadeInOnLoop != null ||
            repeatFadeOutOnLoop != null

    companion object {
        val ID = CustomPacketPayload.Type<UpdateAcousticSoundPayload>(
            ResourceLocation.fromNamespaceAndPath("acoustic", "update_sound")
        )
        val CODEC: StreamCodec<RegistryFriendlyByteBuf, UpdateAcousticSoundPayload> =
            object : StreamCodec<RegistryFriendlyByteBuf, UpdateAcousticSoundPayload> {
                override fun decode(buf: RegistryFriendlyByteBuf) = UpdateAcousticSoundPayload(
                    instanceId = buf.readUtf(),
                    loopCount = buf.readNullableInt(),
                    startOffset = buf.readNullableFloat(),
                    endOffset = buf.readNullableFloat(),
                    volume = buf.readNullableFloatUpdate(),
                    pitch = buf.readNullableFloatUpdate(),
                    fadeIn = buf.readNullableFloat(),
                    fadeOut = buf.readNullableFloat(),
                    exclusive = buf.readNullableBoolean(),
                    priority = buf.readNullableInt(),
                    priorityFadeOut = buf.readNullableFloat(),
                    repeatFadeInOnLoop = buf.readNullableBoolean(),
                    repeatFadeOutOnLoop = buf.readNullableBoolean(),
                )

                override fun encode(buf: RegistryFriendlyByteBuf, v: UpdateAcousticSoundPayload) {
                    buf.writeUtf(v.instanceId)
                    buf.writeNullableInt(v.loopCount)
                    buf.writeNullableFloat(v.startOffset)
                    buf.writeNullableFloat(v.endOffset)
                    buf.writeNullableFloatUpdate(v.volume)
                    buf.writeNullableFloatUpdate(v.pitch)
                    buf.writeNullableFloat(v.fadeIn)
                    buf.writeNullableFloat(v.fadeOut)
                    buf.writeNullableBoolean(v.exclusive)
                    buf.writeNullableInt(v.priority)
                    buf.writeNullableFloat(v.priorityFadeOut)
                    buf.writeNullableBoolean(v.repeatFadeInOnLoop)
                    buf.writeNullableBoolean(v.repeatFadeOutOnLoop)
                }
            }
    }

    override fun type() = ID
}

private fun RegistryFriendlyByteBuf.readNullableInt(): Int? =
    if (readBoolean()) readInt() else null

private fun RegistryFriendlyByteBuf.writeNullableInt(value: Int?) {
    writeBoolean(value != null)
    if (value != null) writeInt(value)
}

private fun RegistryFriendlyByteBuf.readNullableFloat(): Float? =
    if (readBoolean()) readFloat() else null

private fun RegistryFriendlyByteBuf.writeNullableFloat(value: Float?) {
    writeBoolean(value != null)
    if (value != null) writeFloat(value)
}

private fun RegistryFriendlyByteBuf.readNullableBoolean(): Boolean? =
    if (readBoolean()) readBoolean() else null

private fun RegistryFriendlyByteBuf.writeNullableBoolean(value: Boolean?) {
    writeBoolean(value != null)
    if (value != null) writeBoolean(value)
}

private fun RegistryFriendlyByteBuf.readNullableFloatUpdate(): AcousticFloatUpdate? =
    if (readBoolean()) {
        AcousticFloatUpdate(
            value = readFloat(),
            transition = readFloat(),
        )
    } else {
        null
    }

private fun RegistryFriendlyByteBuf.writeNullableFloatUpdate(value: AcousticFloatUpdate?) {
    writeBoolean(value != null)
    if (value != null) {
        writeFloat(value.value)
        writeFloat(value.transition)
    }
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
        r.playToClient(UpdateAcousticSoundPayload.ID, UpdateAcousticSoundPayload.CODEC) { payload, ctx ->
            ctx.enqueueWork { AcousticClientManager.handleUpdateSound(payload) }
        }
    }
}
