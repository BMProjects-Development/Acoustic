package org.bmp.acoustic.mixin;

import com.mojang.blaze3d.audio.Channel;
import net.minecraft.client.sounds.AudioStream;
import net.neoforged.fml.ModList;
import org.bmp.acoustic.client.AcousticStreamMetadata;
import org.bmp.acoustic.client.OpenALAcousticStream;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Channel.class)
public abstract class MixinAcousticChannel {
    @Shadow @Final private int source;
    @Unique private AcousticStreamMetadata acoustic$metadata;

    @Inject(method = "attachBufferStream", at = @At("RETURN"))
    private void acoustic$bindStream(AudioStream stream, CallbackInfo ci) {
        if (acoustic$metadata != null) acoustic$metadata.detach(source);
        acoustic$metadata = stream instanceof OpenALAcousticStream acoustic
                && ModList.get().isLoaded("sound_physics_remastered") ? acoustic.getMetadata() : null;
        if (acoustic$metadata != null) acoustic$metadata.attach(source);
    }

    @Inject(method = "destroy", at = @At("HEAD"))
    private void acoustic$unbindStream(CallbackInfo ci) {
        if (acoustic$metadata != null) {
            acoustic$metadata.detach(source);
            acoustic$metadata = null;
        }
    }
}
