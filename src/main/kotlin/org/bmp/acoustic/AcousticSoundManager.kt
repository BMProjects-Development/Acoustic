package org.bmp.acoustic

import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import net.neoforged.neoforge.network.PacketDistributor
import java.util.UUID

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
    fun start(seconds: Float) = apply { startOffset = seconds.coerceAtLeast(0f) }

    /** Конец воспроизведения; -1 = до конца файла. */
    fun end(seconds: Float) = apply { endOffset = seconds }

    fun volume(v: Float) = apply { volume = v.coerceIn(0f, 1f) }
    fun pitch(p: Float)  = apply { pitch  = p.coerceIn(0.5f, 2f) }

    /** Плавное нарастание громкости: 0 → target за [seconds] секунд. */
    fun fadeIn(seconds: Float)  = apply { fadeIn  = seconds.coerceAtLeast(0f) }

    /** Плавное затухание перед концом трека/цикла за [seconds] секунд. */
    fun fadeOut(seconds: Float) = apply { fadeOut = seconds.coerceAtLeast(0f) }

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
        val targets = condition?.let { players.filter(it) } ?: players
        if (targets.isEmpty()) return instanceId

        val payload = PlayAcousticSoundPayload(
            instanceId  = instanceId,
            location    = sound,
            loopCount   = loopCount,
            startOffset = startOffset,
            endOffset   = endOffset,
            volume      = volume,
            pitch       = pitch,
            fadeIn      = fadeIn,
            fadeOut     = fadeOut,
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

    fun fadeOut(seconds: Float) = apply { fadeOut = seconds.coerceAtLeast(0f) }

    fun execute() {
        val payload = StopAcousticSoundPayload(instanceId, fadeOut)
        for (player in players) {
            PacketDistributor.sendToPlayer(player, payload)
        }
    }
}