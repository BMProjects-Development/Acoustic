package org.bmp.acoustic.command

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.BoolArgumentType
import com.mojang.brigadier.arguments.FloatArgumentType
import com.mojang.brigadier.arguments.IntegerArgumentType
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import org.bmp.acoustic.Acoustic

object AcousticCommand {

    private val TEST_SOUND = ResourceLocation.fromNamespaceAndPath("acoustic", "test")

    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.register(
            Commands.literal("acoustic")
                .requires { it.hasPermission(2) }
                .then(testPlay())
        )
    }

    private fun testPlay() =
        Commands.literal("test")
            .executes { ctx ->
                play(ctx.source)
            }
            .then(
                Commands.argument("loops", IntegerArgumentType.integer(0))
                    .executes { ctx ->
                        play(
                            source = ctx.source,
                            loops = IntegerArgumentType.getInteger(ctx, "loops"),
                        )
                    }
                    .then(
                        Commands.argument("fadeIn", FloatArgumentType.floatArg(0f))
                            .then(
                                Commands.argument("fadeOut", FloatArgumentType.floatArg(0f))
                                    .executes { ctx ->
                                        play(
                                            source = ctx.source,
                                            loops = IntegerArgumentType.getInteger(ctx, "loops"),
                                            fadeIn = FloatArgumentType.getFloat(ctx, "fadeIn"),
                                            fadeOut = FloatArgumentType.getFloat(ctx, "fadeOut"),
                                        )
                                    }
                                    .then(
                                        Commands.argument("start", FloatArgumentType.floatArg(0f))
                                            .executes { ctx ->
                                                play(
                                                    source = ctx.source,
                                                    loops = IntegerArgumentType.getInteger(ctx, "loops"),
                                                    fadeIn = FloatArgumentType.getFloat(ctx, "fadeIn"),
                                                    fadeOut = FloatArgumentType.getFloat(ctx, "fadeOut"),
                                                    start = FloatArgumentType.getFloat(ctx, "start"),
                                                )
                                            }
                                            .then(
                                                Commands.argument("end", FloatArgumentType.floatArg(-1f))
                                                    .executes { ctx ->
                                                        play(
                                                            source = ctx.source,
                                                            loops = IntegerArgumentType.getInteger(ctx, "loops"),
                                                            fadeIn = FloatArgumentType.getFloat(ctx, "fadeIn"),
                                                            fadeOut = FloatArgumentType.getFloat(ctx, "fadeOut"),
                                                            start = FloatArgumentType.getFloat(ctx, "start"),
                                                            end = FloatArgumentType.getFloat(ctx, "end"),
                                                        )
                                                    }
                                                    .then(
                                                        Commands.argument("exclusive", BoolArgumentType.bool())
                                                            .executes { ctx ->
                                                                play(
                                                                    source = ctx.source,
                                                                    loops = IntegerArgumentType.getInteger(ctx, "loops"),
                                                                    fadeIn = FloatArgumentType.getFloat(ctx, "fadeIn"),
                                                                    fadeOut = FloatArgumentType.getFloat(ctx, "fadeOut"),
                                                                    start = FloatArgumentType.getFloat(ctx, "start"),
                                                                    end = FloatArgumentType.getFloat(ctx, "end"),
                                                                    exclusive = BoolArgumentType.getBool(ctx, "exclusive"),
                                                                )
                                                            }
                                                            .then(
                                                                Commands.argument("priority", IntegerArgumentType.integer(0))
                                                                    .executes { ctx ->
                                                                        play(
                                                                            source = ctx.source,
                                                                            loops = IntegerArgumentType.getInteger(ctx, "loops"),
                                                                            fadeIn = FloatArgumentType.getFloat(ctx, "fadeIn"),
                                                                            fadeOut = FloatArgumentType.getFloat(ctx, "fadeOut"),
                                                                            start = FloatArgumentType.getFloat(ctx, "start"),
                                                                            end = FloatArgumentType.getFloat(ctx, "end"),
                                                                            exclusive = BoolArgumentType.getBool(ctx, "exclusive"),
                                                                            priority = IntegerArgumentType.getInteger(ctx, "priority"),
                                                                        )
                                                                    }
                                                                    .then(
                                                                        Commands.argument("priorityFadeOut", FloatArgumentType.floatArg(0f))
                                                                            .executes { ctx ->
                                                                                play(
                                                                                    source = ctx.source,
                                                                                    loops = IntegerArgumentType.getInteger(ctx, "loops"),
                                                                                    fadeIn = FloatArgumentType.getFloat(ctx, "fadeIn"),
                                                                                    fadeOut = FloatArgumentType.getFloat(ctx, "fadeOut"),
                                                                                    start = FloatArgumentType.getFloat(ctx, "start"),
                                                                                    end = FloatArgumentType.getFloat(ctx, "end"),
                                                                                    exclusive = BoolArgumentType.getBool(ctx, "exclusive"),
                                                                                    priority = IntegerArgumentType.getInteger(ctx, "priority"),
                                                                                    priorityFadeOut = FloatArgumentType.getFloat(ctx, "priorityFadeOut"),
                                                                                )
                                                                            }
                                                                    )
                                                            )
                                                    )
                                            )
                                    )
                            )
                    )
            )

    private fun play(
        source: CommandSourceStack,
        loops: Int = 1,
        fadeIn: Float = 0f,
        fadeOut: Float = 0f,
        start: Float = 0f,
        end: Float = -1f,
        exclusive: Boolean = false,
        priority: Int = 0,
        priorityFadeOut: Float = 1f,
    ): Int {
        val targets = targets(source)

        if (end in 0f..start) {
            source.sendFailure(
                Component.literal("[Acoustic] end must be greater than start, or -1 to play until EOF")
            )
            return 0
        }

        val id = Acoustic.soundManager
            .play(TEST_SOUND, targets)
            .loop(loops)
            .fadeIn(fadeIn)
            .fadeOut(fadeOut)
            .start(start)
            .end(end)
            .exclusive(exclusive)
            .priority(priority)
            .priorityFadeOut(priorityFadeOut)
            .execute()

        val loopDesc = when (loops) {
            0 -> "∞ (infinite)"
            1 -> "1 (once)"
            else -> "$loops"
        }

        val endDesc = if (end < 0f) "EOF" else "${end}s"

        val durationDesc = if (end > 0f && start >= 0f) {
            val segSec = (end - start).coerceAtLeast(0f)
            val total = if (loops == 0) "∞" else "~${(segSec * loops).toInt()}s"
            "$total (${segSec}s × $loopDesc)"
        } else {
            "unknown (no end offset)"
        }

        val fadeInDesc  = if (fadeIn  > 0f) "${fadeIn}s"  else "none"
        val fadeOutDesc = if (fadeOut > 0f) "${fadeOut}s" else "none"
        val exclusiveDesc = if (exclusive) "true (blocks vanilla music)" else "false"
        val priorityDesc = "$priority (vanilla music = 0)"
        val priorityFadeOutDesc = if (priorityFadeOut > 0f) "${priorityFadeOut}s" else "instant"

        source.sendSuccess(
            {
                Component.literal(
                    """
                    [Acoustic] TEST SOUND started
                    ─────────────────────────────
                    id       = $id
                    sound    = $TEST_SOUND
                    targets  = ${targets.size} player(s)
                    ─── Playback ─────────────────
                    loops    = $loopDesc
                    start    = ${start}s
                    end      = $endDesc
                    duration = $durationDesc
                    ─── Fades ────────────────────
                    fadeIn   = $fadeInDesc
                    fadeOut  = $fadeOutDesc
                    exclusive= $exclusiveDesc
                    priority = $priorityDesc
                    replaceFadeOut = $priorityFadeOutDesc
                    ─────────────────────────────
                    stop cmd: /acoustic stop $id
                    """.trimIndent()
                )
            },
            true
        )

        return 1
    }

    private fun targets(source: CommandSourceStack): List<ServerPlayer> =
        source.player?.let(::listOf)
            ?: source.level.players()
}
