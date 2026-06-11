package org.bmp.acoustic

import net.neoforged.fml.common.Mod
import net.neoforged.neoforge.event.RegisterCommandsEvent
import org.bmp.acoustic.command.AcousticCommand

@Mod("acoustic")
class Acoustic {
    companion object {
        val soundManager by lazy { AcousticSoundManager() }
    }

    init {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(this::onCommands)
    }

    private fun onCommands(event: RegisterCommandsEvent) {
        AcousticCommand.register(event.dispatcher)
    }
}