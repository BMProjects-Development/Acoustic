package org.bmp.acoustic

import net.neoforged.fml.common.Mod
import kotlin.jvm.JvmStatic

@Mod("acoustic")
class Acoustic {
    companion object {
        @JvmStatic
        val soundManager by lazy { AcousticSoundManager() }
    }
}
