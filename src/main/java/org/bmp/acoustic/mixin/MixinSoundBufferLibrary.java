package org.bmp.acoustic.mixin;

import net.minecraft.Util;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import org.bmp.acoustic.client.AcousticClientManager;
import org.bmp.acoustic.client.AcousticSoundContext;
import org.bmp.acoustic.client.AcousticSoundInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

@Mixin(SoundBufferLibrary.class)
public class MixinSoundBufferLibrary {

    @Inject(
            method = "getStream(Lnet/minecraft/resources/ResourceLocation;Z)Ljava/util/concurrent/CompletableFuture;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void acoustic$overrideGetStream(
            ResourceLocation id,
            boolean looping,
            CallbackInfoReturnable<CompletableFuture<AudioStream>> cir
    ) {
        AcousticSoundInstance acoustic = AcousticSoundContext.poll(id);
        if (acoustic == null) return;

        CompletableFuture<AudioStream> future = CompletableFuture.supplyAsync(
                () -> AcousticClientManager.INSTANCE.createOpenALStream(id, acoustic),
                Util.nonCriticalIoPool()
        );
        cir.setReturnValue(future);
    }
}
