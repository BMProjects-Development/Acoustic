package org.bmp.acoustic

import net.neoforged.fml.common.Mod
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.RegisterCommandsEvent
import org.bmp.acoustic.command.AcousticCommand
import org.bmp.acoustic.event.AcousticTestSoundEvent

@Mod("acoustic")
class Acoustic {
    companion object {
        val soundManager by lazy { AcousticSoundManager() }
    }

    init {
        NeoForge.EVENT_BUS.addListener(this::onCommands)
        NeoForge.EVENT_BUS.addListener(AcousticTestSoundEvent::onBlockBreak)
    }

    private fun onCommands(event: RegisterCommandsEvent) {
        AcousticCommand.register(event.dispatcher)
    }
}