package org.bmp.acoustic

import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import net.neoforged.neoforge.network.PacketDistributor
import java.util.function.Predicate
import java.util.UUID
import kotlin.jvm.JvmName
import kotlin.jvm.JvmOverloads
import kotlin.jvm.JvmSynthetic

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
 *
 * // обновить активный экземпляр без смены ResourceLocation:
 * Acoustic.soundManager
 *     .update(id, players)
 *     .volume(0.4f, transition = 1.5f)
 *     .pitch(0.8f, transition = 0.25f)
 *     .execute()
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

    fun update(instanceId: String, vararg players: ServerPlayer): UpdateBuilder =
        UpdateBuilder(instanceId, players.toList())

    fun update(instanceId: String, players: List<ServerPlayer>): UpdateBuilder =
        UpdateBuilder(instanceId, players)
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
    fun loop(times: Int) = apply { loopCount = soundLoopCount(times) }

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
    @JvmOverloads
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
    @JvmSynthetic
    fun condition(predicate: (ServerPlayer) -> Boolean) = apply { condition = predicate }

    @JvmName("condition")
    fun conditionPredicate(predicate: Predicate<ServerPlayer>) = apply {
        condition = { player -> predicate.test(player) }
    }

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

class UpdateBuilder(
    val instanceId: String,
    val players: List<ServerPlayer>,
) {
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
    var exclusive: Boolean? = null
        private set
    var priority: Int? = null
        private set
    var priorityFadeOut: Float? = null
        private set

    /** Зациклить бесконечно (loopCount = 0). */
    fun loop() = apply { loopCount = 0 }

    /**
     * Обновить число повторов.
     * - `loop(0)` → бесконечно
     * - `loop(1)` → один раз
     * - `loop(N)` → ровно N раз с момента обновления
     */
    fun loop(times: Int) = apply { loopCount = soundLoopCount(times) }

    /** Явно указать "один раз" (без зацикливания). */
    fun once() = apply { loopCount = 1 }

    /** Обновить начало воспроизведения в секундах. */
    fun start(seconds: Float) = apply { startOffset = nonNegativeSeconds(seconds) }

    /** Обновить конец воспроизведения; -1 = до конца файла. */
    fun end(seconds: Float) = apply { endOffset = endOffsetSeconds(seconds) }

    /** Плавно изменить громкость до [v] за [transition] секунд. */
    @JvmOverloads
    fun volume(v: Float, transition: Float = 0f) = apply {
        volume = AcousticFloatUpdate(
            value = unitVolume(v),
            transition = nonNegativeSeconds(transition),
        )
    }

    /** Плавно изменить pitch до [p] за [transition] секунд. */
    @JvmOverloads
    fun pitch(p: Float, transition: Float = 0f) = apply {
        pitch = AcousticFloatUpdate(
            value = playbackPitch(p),
            transition = nonNegativeSeconds(transition),
        )
    }

    /** Обновить fade-in активного сегмента. */
    fun fadeIn(seconds: Float) = apply { fadeIn = nonNegativeSeconds(seconds) }

    /** Обновить fade-out активного сегмента. */
    fun fadeOut(seconds: Float) = apply { fadeOut = nonNegativeSeconds(seconds) }

    /** Обновить участие звука в музыкальном арбитраже. */
    @JvmOverloads
    fun exclusive(enabled: Boolean = true) = apply { exclusive = enabled }

    /** Обновить приоритет музыкального арбитража. */
    fun priority(value: Int) = apply { priority = soundPriority(value) }

    /** Обновить длительность затухания вытесняемой vanilla music. */
    fun priorityFadeOut(seconds: Float) = apply { priorityFadeOut = nonNegativeSeconds(seconds) }

    fun execute() {
        val start = startOffset
        val end = endOffset
        require(start == null || end == null || end !in 0f..start) {
            "endOffset must be greater than startOffset or negative for EOF"
        }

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
        )
        for (player in players) {
            PacketDistributor.sendToPlayer(player, payload)
        }
    }
}
