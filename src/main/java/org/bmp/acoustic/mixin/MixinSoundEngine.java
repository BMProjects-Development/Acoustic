package org.bmp.acoustic.mixin;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.bmp.acoustic.client.AcousticSoundContext;
import org.bmp.acoustic.client.AcousticSoundInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundEngine.class)
public class MixinSoundEngine {

    @Inject(method = "play", at = @At("HEAD"))
    private void acoustic$registerInstance(SoundInstance soundInstance, CallbackInfo ci) {
        if (soundInstance instanceof AcousticSoundInstance acoustic) {
            AcousticSoundContext.register(acoustic);
        }
    }
}