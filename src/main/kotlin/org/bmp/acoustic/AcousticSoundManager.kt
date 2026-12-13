package org.bmp.acoustic

import net.minecraft.nbt.NbtOps
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundSource
import net.neoforged.neoforge.network.PacketDistributor
import org.bmp.acoustic.source.AcousticEmitter
import org.bmp.acoustic.source.AcousticEmitters
import java.util.function.Predicate
import java.util.UUID
import kotlin.jvm.JvmName
import kotlin.jvm.JvmOverloads
import kotlin.jvm.JvmSynthetic

/**
 * Server-side sound playback manager.
 *
 * Usage example:
 * ```kotlin
 * val id = Acoustic.soundManager
 *     .play(rl("mymod:ambient/cave"), players)
 *     .loop()
 *     .fadeIn(2f)
 *     .fadeOut(3f)
 *     .volume(0.8f)
 *     .condition { player -> player.isUnderWater }
 *     .execute()
 *
 * // later:
 * Acoustic.soundManager.stop(id, players).fadeOut(2f).execute()
 *
 * // update an active instance without changing its ResourceLocation:
 * Acoustic.soundManager
 *     .update(id, players)
 *     .volume(0.4f, transition = 1.5f)
 *     .pitch(0.8f, transition = 0.25f)
 *     .execute()
 * ```
 */
class AcousticSoundManager {
    fun play3D(sound: ResourceLocation, source: AcousticSource3D, vararg players: ServerPlayer) =
        play(sound, *players).source3D(source)

    fun play3D(sound: ResourceLocation, source: AcousticSource3D, players: List<ServerPlayer>) =
        play(sound, players).source3D(source)

    fun play(sound: ResourceLocation, vararg players: ServerPlayer): SoundBuilder =
        SoundBuilder(sound, players.toList())

    fun play(sound: ResourceLocation, players: List<ServerPlayer>): SoundBuilder =
        SoundBuilder(sound, players.toList())

    fun stop(instanceId: String, vararg players: ServerPlayer): StopBuilder =
        StopBuilder(instanceId, players.toList())

    fun stop(instanceId: String, players: List<ServerPlayer>): StopBuilder =
        StopBuilder(instanceId, players.toList())

    fun update(instanceId: String, vararg players: ServerPlayer): UpdateBuilder =
        UpdateBuilder(instanceId, players.toList())

    fun update(instanceId: String, players: List<ServerPlayer>): UpdateBuilder =
        UpdateBuilder(instanceId, players.toList())

    fun updateGroup(group: ResourceLocation, vararg players: ServerPlayer) =
        updateGroup(group, players.toList())

    fun updateGroup(group: ResourceLocation, players: List<ServerPlayer>) =
        UpdateBuilder(group.toString(), players.toList(), targetGroup = true)

    fun stopGroup(group: ResourceLocation, vararg players: ServerPlayer) =
        stopGroup(group, players.toList())

    fun stopGroup(group: ResourceLocation, players: List<ServerPlayer>) =
        StopBuilder(group.toString(), players.toList(), targetGroup = true)
}

class SoundBuilder(
    val sound: ResourceLocation,
    val players: List<ServerPlayer>,
) : AcousticSourceBuilder<SoundBuilder>() {
    /** 0 = infinite, 1 = once (default), N = exactly N times. */
    var loopCount: Int = 1
        private set

    var startOffset: Float = 0f
        private set
    var endOffset: Float = -1f
        private set
    var volume: Float = 1f
        private set
    var category: SoundSource = SoundSource.MASTER
        private set
    var pitch: Float = 1f
        private set
    var fadeIn: Float = 0f
        private set
    var fadeOut: Float = 0f
        private set
    var fadeInRepeatsOnLoop: Boolean = true
        private set
    var fadeOutRepeatsOnLoop: Boolean = true
        private set
    var exclusive: Boolean = false
        private set
    var priority: Int = 0
        private set
    var priorityFadeOut: Float = 1f
        private set
    var emitter: AcousticEmitter<*> = AcousticEmitters.listener()
        private set
    var range: Float = DEFAULT_SOUND_RANGE
        private set
    var sourceResolveTimeout: Float = DEFAULT_SOURCE_TIMEOUT
        private set
    var instanceId: String = UUID.randomUUID().toString()
        private set
    var effects = AcousticEffects.NONE
        private set
    var group: ResourceLocation? = null
        private set
    var startAtTick: Long? = null
        private set
    var spatial: AcousticSpatialSettings? = null
        private set

    fun source3D(source: AcousticSource3D) = apply {
        emitter = source.emitter
        range = source.range
        spatial = source.spatial
    }

    fun effects(value: AcousticEffects) = apply { effects = value.normalized() }

    fun group(id: ResourceLocation) = apply { group = id }

    /** Earliest client level game time to start. Late packets start immediately. */
    fun startAt(gameTime: Long) = apply { startAtTick = gameTime.coerceAtLeast(0L) }

    override val sourceBuilder: SoundBuilder
        get() = this

    override fun assignEmitter(value: AcousticEmitter<*>) {
        emitter = value
        spatial = null
    }

    override fun assignRange(value: Float) {
        range = value
    }

    private var condition: ((ServerPlayer) -> Boolean)? = null

    /** Loop forever (loopCount = 0). */
    fun loop() = apply { loopCount = 0 }

    /**
     * Loop exactly [times] times.
     * - `loop(0)` -> infinite
     * - `loop(1)` -> once (same as once())
     * - `loop(3)` -> three times
     */
    fun loop(times: Int) = apply { loopCount = soundLoopCount(times) }

    /** Explicitly play once without looping. */
    fun once() = apply { loopCount = 1 }

    /** Playback start offset in seconds. */
    fun start(seconds: Float) = apply { startOffset = nonNegativeSeconds(seconds) }

    /** Playback end offset in seconds; -1 = end of file. */
    fun end(seconds: Float) = apply { endOffset = endOffsetSeconds(seconds) }

    fun volume(v: Float) = apply { volume = unitVolume(v) }

    /** Use the chosen Minecraft sound slider for this playback. */
    fun category(value: SoundSource) = apply { category = value }
    fun pitch(p: Float) = apply { pitch = playbackPitch(p) }

    /** Fade volume from 0 to the target value over [seconds] seconds. */
    fun fadeIn(seconds: Float) = apply { fadeIn = nonNegativeSeconds(seconds) }

    /**
     * Fade volume from 0 to the target value over [seconds] seconds.
     *
     * Set [repeatOnLoop] to false to apply fade-in only to the first loop cycle.
     */
    fun fadeIn(seconds: Float, repeatOnLoop: Boolean) = apply {
        fadeIn = nonNegativeSeconds(seconds)
        fadeInRepeatsOnLoop = repeatOnLoop
    }

    /** Fade out before the track or loop segment ends over [seconds] seconds. */
    fun fadeOut(seconds: Float) = apply { fadeOut = nonNegativeSeconds(seconds) }

    /**
     * Fade out before the track or loop segment ends over [seconds] seconds.
     *
     * Set [repeatOnLoop] to false to apply fade-out only to the final loop cycle.
     */
    fun fadeOut(seconds: Float, repeatOnLoop: Boolean) = apply {
        fadeOut = nonNegativeSeconds(seconds)
        fadeOutRepeatsOnLoop = repeatOnLoop
    }

    /**
     * When enabled, the sound participates in music arbitration and blocks
     * vanilla music until it ends or is stopped.
     */
    @JvmOverloads
    fun exclusive(enabled: Boolean = true) = apply { exclusive = enabled }

    /** Music arbitration priority. Vanilla music has priority 0. */
    fun priority(value: Int) = apply { priority = soundPriority(value) }

    /** Fade-out duration for music displaced by this sound's priority. */
    fun priorityFadeOut(seconds: Float) = apply { priorityFadeOut = nonNegativeSeconds(seconds) }

    /**
     * Maximum time to wait for an initially unavailable source. A value of zero
     * waits indefinitely. This timeout does not interrupt an already playing sound.
     */
    fun sourceTimeout(seconds: Float) = apply {
        sourceResolveTimeout = emitterResolveTimeout(seconds)
    }

    /** Set a custom ID for stopping this sound later. */
    fun withId(id: String) = apply { instanceId = id }

    /**
     * DSL predicate: the sound plays only for players accepted by [predicate].
     *
     * Evaluated **on the server** when [execute] is called.
     *
     * ```kotlin
     * .condition { player ->
     *     player.level().isNight && player.isInWater
     * }
     * ```
     */
    @JvmSynthetic
    fun condition(predicate: (ServerPlayer) -> Boolean) = apply { condition = predicate }

    @JvmName("condition")
    fun conditionPredicate(predicate: Predicate<ServerPlayer>) = apply {
        condition = { player -> predicate.test(player) }
    }

    /**
     * Send the playback packet to target players.
     *
     * @return [instanceId], which can be used later with [AcousticSoundManager.stop].
     */
    fun execute(): String {
        require(endOffset !in 0f..startOffset) {
            "endOffset must be greater than startOffset or negative for EOF"
        }

        val uniquePlayers = players.distinctBy(ServerPlayer::getUUID)
        val targets = condition?.let { uniquePlayers.filter(it) } ?: uniquePlayers
        if (targets.isEmpty()) return instanceId

        val serializationOps = targets.first().registryAccess()
            .createSerializationContext(NbtOps.INSTANCE)

        val payload = PlayAcousticSoundPayload(
            instanceId = instanceId,
            location = sound,
            loopCount = loopCount,
            startOffset = startOffset,
            endOffset = endOffset,
            volume = volume,
            pitch = pitch,
            fadeIn = fadeIn,
            fadeOut = fadeOut,
            exclusive = exclusive,
            priority = priority,
            priorityFadeOut = priorityFadeOut,
            repeatFadeInOnLoop = fadeInRepeatsOnLoop,
            repeatFadeOutOnLoop = fadeOutRepeatsOnLoop,
            emitter = emitter.serialize(serializationOps),
            range = range,
            sourceTimeout = sourceResolveTimeout,
            category = category,
            effects = effects,
            group = group,
            startAtTick = startAtTick,
            spatial = spatial,
        )
        for (player in targets) {
            PacketDistributor.sendToPlayer(player, payload)
        }
        return instanceId
    }
}

class StopBuilder @JvmOverloads constructor(
    val instanceId: String,
    val players: List<ServerPlayer>,
    private val targetGroup: Boolean = false,
) {
    private var condition: Predicate<ServerPlayer>? = null
    fun condition(predicate: Predicate<ServerPlayer>) = apply { condition = predicate }

    var fadeOut: Float = 0f
        private set

    fun fadeOut(seconds: Float) = apply { fadeOut = nonNegativeSeconds(seconds) }

    fun execute() {
        val payload = StopAcousticSoundPayload(instanceId, fadeOut, targetGroup)
        for (player in players.distinctBy(ServerPlayer::getUUID)) {
            if (condition?.test(player) == false) continue
            PacketDistributor.sendToPlayer(player, payload)
        }
    }
}

class UpdateBuilder @JvmOverloads constructor(
    val instanceId: String,
    val players: List<ServerPlayer>,
    private val targetGroup: Boolean = false,
) : AcousticSourceBuilder<UpdateBuilder>() {
    private var condition: Predicate<ServerPlayer>? = null
    var effects: AcousticEffects? = null
        private set
    var paused: Boolean? = null
        private set
    var seekSeconds: Float? = null
        private set

    fun condition(predicate: Predicate<ServerPlayer>) = apply { condition = predicate }

    /** Replace the entire effect preset. Omit to keep the current effects. */
    fun effects(value: AcousticEffects) = apply { effects = value.normalized() }
    fun clearEffects() = effects(AcousticEffects.NONE)
    fun pause() = apply { paused = true }
    fun resume() = apply { paused = false }

    /** File time in seconds, clamped to the active segment. Loop bounds stay unchanged. */
    fun seek(seconds: Float) = apply { seekSeconds = nonNegativeSeconds(seconds) }
    fun rewind() = seek(0f)

    var loopCount: Int? = null
        private set
    var startOffset: Float? = null
        private set
    var endOffset: Float? = null
        private set
    var volume: AcousticFloatUpdate? = null
        private set
    var pitch: AcousticFloatUpdate? = null
        private set
    var fadeIn: Float? = null
        private set
    var fadeOut: Float? = null
        private set
    var fadeInRepeatsOnLoop: Boolean? = null
        private set
    var fadeOutRepeatsOnLoop: Boolean? = null
        private set
    var exclusive: Boolean? = null
        private set
    var priority: Int? = null
        private set
    var priorityFadeOut: Float? = null
        private set
    var emitter: AcousticEmitter<*>? = null
        private set
    var range: Float? = null
        private set

    override val sourceBuilder: UpdateBuilder
        get() = this

    override fun assignEmitter(value: AcousticEmitter<*>) {
        emitter = value
    }

    override fun assignRange(value: Float) {
        range = value
    }

    /** Loop forever (loopCount = 0). */
    fun loop() = apply { loopCount = 0 }

    /**
     * Update the repeat count.
     * - `loop(0)` -> infinite
     * - `loop(1)` -> once
     * - `loop(N)` -> exactly N times from the update point
     */
    fun loop(times: Int) = apply { loopCount = soundLoopCount(times) }

    /** Explicitly play once without looping. */
    fun once() = apply { loopCount = 1 }

    /** Update the playback start offset in seconds. */
    fun start(seconds: Float) = apply { startOffset = nonNegativeSeconds(seconds) }

    /** Update the playback end offset in seconds; -1 = end of file. */
    fun end(seconds: Float) = apply { endOffset = endOffsetSeconds(seconds) }

    /** Transition volume to [v] over [transition] seconds. */
    @JvmOverloads
    fun volume(v: Float, transition: Float = 0f) = apply {
        volume = AcousticFloatUpdate(
            value = unitVolume(v),
            transition = nonNegativeSeconds(transition),
        )
    }

    /** Transition pitch to [p] over [transition] seconds. */
    @JvmOverloads
    fun pitch(p: Float, transition: Float = 0f) = apply {
        pitch = AcousticFloatUpdate(
            value = playbackPitch(p),
            transition = nonNegativeSeconds(transition),
        )
    }

    /** Update fade-in for the active segment. */
    fun fadeIn(seconds: Float) = apply { fadeIn = nonNegativeSeconds(seconds) }

    /**
     * Update fade-in for the active segment.
     *
     * Set [repeatOnLoop] to false to apply fade-in only to the first loop cycle
     * after this update.
     */
    fun fadeIn(seconds: Float, repeatOnLoop: Boolean) = apply {
        fadeIn = nonNegativeSeconds(seconds)
        fadeInRepeatsOnLoop = repeatOnLoop
    }

    /** Update fade-out for the active segment. */
    fun fadeOut(seconds: Float) = apply { fadeOut = nonNegativeSeconds(seconds) }

    /**
     * Update fade-out for the active segment.
     *
     * Set [repeatOnLoop] to false to apply fade-out only to the final loop cycle
     * after this update.
     */
    fun fadeOut(seconds: Float, repeatOnLoop: Boolean) = apply {
        fadeOut = nonNegativeSeconds(seconds)
        fadeOutRepeatsOnLoop = repeatOnLoop
    }

    /** Update whether the sound participates in music arbitration. */
    @JvmOverloads
    fun exclusive(enabled: Boolean = true) = apply { exclusive = enabled }

    /** Update the music arbitration priority. */
    fun priority(value: Int) = apply { priority = soundPriority(value) }

    /** Update the fade-out duration for displaced vanilla music. */
    fun priorityFadeOut(seconds: Float) = apply { priorityFadeOut = nonNegativeSeconds(seconds) }

    fun execute() {
        val start = startOffset
        val end = endOffset
        require(start == null || end == null || end !in 0f..start) {
            "endOffset must be greater than startOffset or negative for EOF"
        }
        val targets = players.distinctBy(ServerPlayer::getUUID).filter { condition?.test(it) != false }
        if (targets.isEmpty()) return

        val serializationOps = targets.first().registryAccess()
            .createSerializationContext(NbtOps.INSTANCE)

        val payload = UpdateAcousticSoundPayload(
            instanceId = instanceId,
            loopCount = loopCount,
            startOffset = startOffset,
            endOffset = endOffset,
            volume = volume,
            pitch = pitch,
            fadeIn = fadeIn,
            fadeOut = fadeOut,
            exclusive = exclusive,
            priority = priority,
            priorityFadeOut = priorityFadeOut,
            repeatFadeInOnLoop = fadeInRepeatsOnLoop,
            repeatFadeOutOnLoop = fadeOutRepeatsOnLoop,
            emitter = emitter?.serialize(serializationOps),
            range = range,
            effects = effects,
            paused = paused,
            seekSeconds = seekSeconds,
            targetGroup = targetGroup,
        )
        for (player in targets) {
            PacketDistributor.sendToPlayer(player, payload)
        }
    }
}
