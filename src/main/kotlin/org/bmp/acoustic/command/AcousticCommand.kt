package org.bmp.acoustic.command

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.FloatArgumentType
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.arguments.ResourceLocationArgument
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import org.bmp.acoustic.Acoustic

object AcousticCommand {

    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.register(
            Commands.literal("acoustic")
                .requires { it.hasPermission(2) }
                .then(playSubcommand())
                .then(stopSubcommand())
        )
    }

    private fun playSubcommand() = Commands.literal("play")
        .then(
            Commands.argument("sound", ResourceLocationArgument.id())
                .executes { ctx ->
                    play(ctx.source, ResourceLocationArgument.getId(ctx, "sound"))
                }
                .then(
                    Commands.argument("start", FloatArgumentType.floatArg(0f))
                        .executes { ctx ->
                            play(
                                ctx.source, ResourceLocationArgument.getId(ctx, "sound"),
                                start = FloatArgumentType.getFloat(ctx, "start")
                            )
                        }
                        .then(
                            Commands.argument("end", FloatArgumentType.floatArg(-1f))
                                .executes { ctx ->
                                    play(
                                        ctx.source, ResourceLocationArgument.getId(ctx, "sound"),
                                        start = FloatArgumentType.getFloat(ctx, "start"),
                                        end = FloatArgumentType.getFloat(ctx, "end")
                                    )
                                }
                                .then(
                                    Commands.argument("loops", IntegerArgumentType.integer(0))
                                        .executes { ctx ->
                                            play(
                                                ctx.source, ResourceLocationArgument.getId(ctx, "sound"),
                                                start = FloatArgumentType.getFloat(ctx, "start"),
                                                end = FloatArgumentType.getFloat(ctx, "end"),
                                                loops = IntegerArgumentType.getInteger(ctx, "loops")
                                            )
                                        }
                                        .then(
                                            Commands.argument("fadeIn", FloatArgumentType.floatArg(0f))
                                            .then(
                                                Commands.argument("fadeOut", FloatArgumentType.floatArg(0f))
                                                    .executes { ctx ->
                                                        play(
                                                            ctx.source,
                                                            ResourceLocationArgument.getId(ctx, "sound"),
                                                            start = FloatArgumentType.getFloat(ctx, "start"),
                                                            end = FloatArgumentType.getFloat(ctx, "end"),
                                                            loops = IntegerArgumentType.getInteger(ctx, "loops"),
                                                            fadeIn = FloatArgumentType.getFloat(ctx, "fadeIn"),
                                                            fadeOut = FloatArgumentType.getFloat(ctx, "fadeOut")
                                                        )
                                                    }
                                            )
                                        )
                                )
                        )
                )
        )

    private fun stopSubcommand() = Commands.literal("stop")
        .then(
            Commands.argument("id", StringArgumentType.string())
                .executes { ctx ->
                    stop(ctx.source, StringArgumentType.getString(ctx, "id"))
                }
                .then(
                    Commands.argument("fadeOut", FloatArgumentType.floatArg(0f))
                        .executes { ctx ->
                            stop(
                                ctx.source,
                                StringArgumentType.getString(ctx, "id"),
                                FloatArgumentType.getFloat(ctx, "fadeOut")
                            )
                        }
                )
        )

    private fun play(
        source: CommandSourceStack,
        sound: net.minecraft.resources.ResourceLocation,
        start: Float = 0f,
        end: Float = -1f,
        loops: Int = 1,
        fadeIn: Float = 0f,
        fadeOut: Float = 0f,
    ): Int {
        val targets = targets(source)
        val id = Acoustic.soundManager.play(sound, targets)
            .start(start).end(end).loop(loops)
            .fadeIn(fadeIn).fadeOut(fadeOut)
            .execute()

        source.sendSuccess({
            Component.literal(
                "§a[Acoustic] §fPlay §e$sound §7" + "(loops=$loops start=$start end=$end fadeIn=${fadeIn}s fadeOut=${fadeOut}s) " + "§fid=§b$id"
            )
        }, true)
        return 1
    }

    private fun stop(source: CommandSourceStack, id: String, fadeOut: Float = 0f): Int {
        val targets = targets(source)
        Acoustic.soundManager.stop(id, targets).fadeOut(fadeOut).execute()

        source.sendSuccess({
            Component.literal("§a[Acoustic] §fStop §bid §7(fade=${fadeOut}s)")
        }, true)
        return 1
    }

    private fun targets(source: CommandSourceStack): List<ServerPlayer> =
        source.player?.let { listOf(it) } ?: source.level.players()
}