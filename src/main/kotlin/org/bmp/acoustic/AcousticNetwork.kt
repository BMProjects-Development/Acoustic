package org.bmp.acoustic

import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.nbt.NbtOps
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundSource
import net.minecraft.world.phys.Vec3
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.fml.common.EventBusSubscriber
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent
import org.bmp.acoustic.client.AcousticClientManager
import org.bmp.acoustic.source.AcousticEmitters
import org.bmp.acoustic.source.SerializedAcousticEmitter
import kotlin.jvm.JvmStatic

private const val NETWORK_VERSION = "4"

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
 * @param category the Minecraft mixer category for this playback
 */
data class PlayAcousticSoundPayload @JvmOverloads constructor(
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
    val emitter: SerializedAcousticEmitter = AcousticEmitters.listener().serialize(NbtOps.INSTANCE),
    val range: Float = DEFAULT_SOUND_RANGE,
    val sourceTimeout: Float = DEFAULT_SOURCE_TIMEOUT,
    val category: SoundSource = SoundSource.MASTER,
    val effects: AcousticEffects = AcousticEffects.NONE,
    val group: ResourceLocation? = null,
    val startAtTick: Long? = null,
    val spatial: AcousticSpatialSettings? = null,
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
                    emitter = buf.readSerializedEmitter(),
                    range = buf.readFloat(),
                    sourceTimeout = buf.readFloat(),
                    category = buf.readEnum(SoundSource::class.java),
                    effects = buf.readEffects() ?: AcousticEffects.NONE,
                    group = if (buf.readBoolean()) buf.readResourceLocation() else null,
                    startAtTick = if (buf.readBoolean()) buf.readLong() else null,
                    spatial = buf.readSpatialSettings(),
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
                    buf.writeSerializedEmitter(v.emitter)
                    buf.writeFloat(v.range)
                    buf.writeFloat(v.sourceTimeout)
                    buf.writeEnum(v.category)
                    buf.writeEffects(v.effects.takeUnless { it == AcousticEffects.NONE })
                    buf.writeBoolean(v.group != null)
                    v.group?.let { buf.writeResourceLocation(it) }
                    buf.writeBoolean(v.startAtTick != null)
                    v.startAtTick?.let { buf.writeLong(it) }
                    buf.writeSpatialSettings(v.spatial)
                }
            }
    }

    override fun type() = ID
}

/**
 * @param fadeOut fade-out duration in seconds; 0 = stop immediately
 */
data class StopAcousticSoundPayload @JvmOverloads constructor(
    val instanceId: String,
    val fadeOut: Float,
    val targetGroup: Boolean = false,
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
                    targetGroup = buf.readBoolean(),
                )

                override fun encode(buf: RegistryFriendlyByteBuf, v: StopAcousticSoundPayload) {
                    buf.writeUtf(v.instanceId)
                    buf.writeFloat(v.fadeOut)
                    buf.writeBoolean(v.targetGroup)
                }
            }
    }

    override fun type() = ID
}

data class UpdateAcousticSoundPayload @JvmOverloads constructor(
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
    val emitter: SerializedAcousticEmitter? = null,
    val range: Float? = null,
    val effects: AcousticEffects? = null,
    val paused: Boolean? = null,
    val seekSeconds: Float? = null,
    val targetGroup: Boolean = false,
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
                    emitter = buf.readNullableSerializedEmitter(),
                    range = buf.readNullableFloat(),
                    effects = buf.readEffects(),
                    paused = buf.readNullableBoolean(),
                    seekSeconds = buf.readNullableFloat(),
                    targetGroup = buf.readBoolean(),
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
                    buf.writeNullableSerializedEmitter(v.emitter)
                    buf.writeNullableFloat(v.range)
                    buf.writeEffects(v.effects)
                    buf.writeNullableBoolean(v.paused)
                    buf.writeNullableFloat(v.seekSeconds)
                    buf.writeBoolean(v.targetGroup)
                }
            }
    }

    override fun type() = ID
}

private fun RegistryFriendlyByteBuf.readSpatialSettings(): AcousticSpatialSettings? =
    if (readBoolean()) AcousticSpatialSettings(
        doppler = readFloat(),
        innerDegrees = readFloat(),
        outerDegrees = readFloat(),
        outerGain = readFloat(),
        forward = if (readBoolean()) Vec3(readDouble(), readDouble(), readDouble()) else null,
    ) else null

private fun RegistryFriendlyByteBuf.writeSpatialSettings(value: AcousticSpatialSettings?) {
    writeBoolean(value != null)
    if (value == null) return
    writeFloat(value.doppler)
    writeFloat(value.innerDegrees)
    writeFloat(value.outerDegrees)
    writeFloat(value.outerGain)
    writeBoolean(value.forward != null)
    value.forward?.let {
        writeDouble(it.x)
        writeDouble(it.y)
        writeDouble(it.z)
    }
}

private fun RegistryFriendlyByteBuf.readEffects(): AcousticEffects? =
    if (readBoolean()) AcousticEffects(
        highPassHz = readFloat(),
        lowPassHz = readFloat(),
        balance = readFloat(),
        echoSeconds = readFloat(),
        echoMix = readFloat(),
        tremoloHz = readFloat(),
        tremoloDepth = readFloat(),
    ).normalized() else null

private fun RegistryFriendlyByteBuf.writeEffects(value: AcousticEffects?) {
    writeBoolean(value != null)
    if (value == null) return
    writeFloat(value.highPassHz)
    writeFloat(value.lowPassHz)
    writeFloat(value.balance)
    writeFloat(value.echoSeconds)
    writeFloat(value.echoMix)
    writeFloat(value.tremoloHz)
    writeFloat(value.tremoloDepth)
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

private fun RegistryFriendlyByteBuf.readSerializedEmitter(): SerializedAcousticEmitter =
    SerializedAcousticEmitter(
        typeId = readResourceLocation(),
        data = requireNotNull(readNbt()) { "Acoustic emitter data is missing" },
    )

private fun RegistryFriendlyByteBuf.writeSerializedEmitter(value: SerializedAcousticEmitter) {
    writeResourceLocation(value.typeId)
    writeNbt(value.data)
}

private fun RegistryFriendlyByteBuf.readNullableSerializedEmitter(): SerializedAcousticEmitter? =
    if (readBoolean()) readSerializedEmitter() else null

private fun RegistryFriendlyByteBuf.writeNullableSerializedEmitter(value: SerializedAcousticEmitter?) {
    writeBoolean(value != null)
    if (value != null) writeSerializedEmitter(value)
}

@EventBusSubscriber(modid = "acoustic")
class ModEvents private constructor() {
    companion object {
        @JvmStatic
        @SubscribeEvent
        fun registerPayloads(event: RegisterPayloadHandlersEvent) {
            val registrar = event.registrar(NETWORK_VERSION)

            registrar.playToClient(PlayAcousticSoundPayload.ID, PlayAcousticSoundPayload.CODEC) { payload, _ ->
                AcousticClientManager.handlePlaySound(payload)
            }
            registrar.playToClient(StopAcousticSoundPayload.ID, StopAcousticSoundPayload.CODEC) { payload, _ ->
                AcousticClientManager.handleStopSound(payload)
            }
            registrar.playToClient(UpdateAcousticSoundPayload.ID, UpdateAcousticSoundPayload.CODEC) { payload, _ ->
                AcousticClientManager.handleUpdateSound(payload)
            }
        }
    }
}
