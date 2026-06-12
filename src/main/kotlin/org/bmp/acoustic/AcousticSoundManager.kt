package org.bmp.acoustic

import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import net.neoforged.neoforge.network.PacketDistributor
import java.util.UUID

private fun nonNegativeSeconds(seconds: Float): Float =
    if (seconds.isFinite()) seconds.coerceAtLeast(0f) else 0f

private fun endOffsetSeconds(seconds: Float): Float =
    if (seconds.isFinite() && seconds >= 0f) seconds else -1f

private fun unitVolume(volume: Float): Float =
    if (volume.isFinite()) volume.coerceIn(0f, 1f) else 1f

private fun playbackPitch(pitch: Float): Float =
    if (pitch.isFinite()) pitch.coerceIn(0.5f, 2f) else 1f

private fun soundPriority(priority: Int): Int =
    priority.coerceAtLeast(0)

/**
 * Серверный менеджер воспроизведения звуков.
 *
 * Пример использования:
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
 * // позже:
 * Acoustic.soundManager.stop(id, players).fadeOut(2f).execute()
 * ```
 */
class AcousticSoundManager {
    fun play(sound: ResourceLocation, vararg players: ServerPlayer): SoundBuilder =
        SoundBuilder(sound, players.toList())

    fun play(sound: ResourceLocation, players: List<ServerPlayer>): SoundBuilder =
        SoundBuilder(sound, players)

    fun stop(instanceId: String, vararg players: ServerPlayer): StopBuilder =
        StopBuilder(instanceId, players.toList())

    fun stop(instanceId: String, players: List<ServerPlayer>): StopBuilder =
        StopBuilder(instanceId, players)
}

class SoundBuilder(
    val sound: ResourceLocation,
    val players: List<ServerPlayer>,
) {
    /** 0 = бесконечно, 1 = один раз (по умолчанию), N = ровно N раз. */
    var loopCount: Int = 1
        private set

    var startOffset: Float = 0f
        private set
    var endOffset: Float = -1f
        private set
    var volume: Float = 1f
        private set
    var pitch: Float = 1f
        private set
    var fadeIn: Float = 0f
        private set
    var fadeOut: Float = 0f
        private set
    var exclusive: Boolean = false
        private set
    var priority: Int = 0
        private set
    var priorityFadeOut: Float = 1f
        private set
    var instanceId: String = UUID.randomUUID().toString()
        private set

    private var condition: ((ServerPlayer) -> Boolean)? = null

    /** Зациклить бесконечно (loopCount = 0). */
    fun loop() = apply { loopCount = 0 }

    /**
     * Зациклить ровно [times] раз.
     * - `loop(0)` → бесконечно
     * - `loop(1)` → один раз (то же что once())
     * - `loop(3)` → трижды
     */
    fun loop(times: Int) = apply { loopCount = times.coerceAtLeast(0) }

    /** Явно указать «один раз» (без зацикливания). */
    fun once() = apply { loopCount = 1 }

    /** Начало воспроизведения в секундах. */
    fun start(seconds: Float) = apply { startOffset = nonNegativeSeconds(seconds) }

    /** Конец воспроизведения; -1 = до конца файла. */
    fun end(seconds: Float) = apply { endOffset = endOffsetSeconds(seconds) }

    fun volume(v: Float) = apply { volume = unitVolume(v) }
    fun pitch(p: Float) = apply { pitch = playbackPitch(p) }

    /** Плавное нарастание громкости: 0 → target за [seconds] секунд. */
    fun fadeIn(seconds: Float) = apply { fadeIn = nonNegativeSeconds(seconds) }

    /** Плавное затухание перед концом трека/цикла за [seconds] секунд. */
    fun fadeOut(seconds: Float) = apply { fadeOut = nonNegativeSeconds(seconds) }

    /**
     * Если включено, звук участвует в музыкальном арбитраже и блокирует
     * vanilla music до завершения или остановки.
     */
    fun exclusive(enabled: Boolean = true) = apply { exclusive = enabled }

    /** Приоритет музыкального арбитража. Vanilla music имеет приоритет 0. */
    fun priority(value: Int) = apply { priority = soundPriority(value) }

    /** За сколько секунд затухает музыка, вытесненная этим звуком по приоритету. */
    fun priorityFadeOut(seconds: Float) = apply { priorityFadeOut = nonNegativeSeconds(seconds) }

    /** Задать пользовательский ID для последующей остановки звука. */
    fun withId(id: String) = apply { instanceId = id }

    /**
     * DSL-условие: звук воспроизводится только для игроков, удовлетворяющих [predicate].
     *
     * Вычисляется **на сервере** в момент вызова [execute].
     *
     * ```kotlin
     * .condition { player ->
     *     player.level().isNight && player.isInWater
     * }
     * ```
     */
    fun condition(predicate: (ServerPlayer) -> Boolean) = apply { condition = predicate }

    /**
     * Отправить пакет воспроизведения целевым игрокам.
     *
     * @return [instanceId] — используй его для последующего [AcousticSoundManager.stop].
     */
    fun execute(): String {
        require(endOffset !in 0f..startOffset) {
            "endOffset must be greater than startOffset or negative for EOF"
        }

        val targets = condition?.let { players.filter(it) } ?: players
        if (targets.isEmpty()) return instanceId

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
        )
        for (player in targets) {
            PacketDistributor.sendToPlayer(player, payload)
        }
        return instanceId
    }
}

class StopBuilder(
    val instanceId: String,
    val players: List<ServerPlayer>,
) {
    var fadeOut: Float = 0f
        private set

    fun fadeOut(seconds: Float) = apply { fadeOut = nonNegativeSeconds(seconds) }

    fun execute() {
        val payload = StopAcousticSoundPayload(instanceId, fadeOut)
        for (player in players) {
            PacketDistributor.sendToPlayer(player, payload)
        }
    }
}
