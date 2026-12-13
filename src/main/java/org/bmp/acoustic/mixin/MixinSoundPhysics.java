package org.bmp.acoustic.mixin;

import org.bmp.acoustic.client.AcousticStreamMetadata;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Keep SPR's own processing, correcting only its last-sound fallback for asynchronous streams. */
@Pseudo
@Mixin(targets = "com.sonicether.soundphysics.SoundPhysics", remap = false)
public abstract class MixinSoundPhysics {
    @ModifyArgs(
        method = "onPlaySound(DDDI)V",
        at = @At(value = "INVOKE", target = "Lcom/sonicether/soundphysics/SoundPhysics;processSound(IDDDLnet/minecraft/sounds/SoundSource;Lnet/minecraft/resources/ResourceLocation;Z)Lnet/minecraft/world/phys/Vec3;"),
        require = 0,
        remap = false
    )
    private static void acoustic$identifyStream(Args args) {
        AcousticStreamMetadata metadata = AcousticStreamMetadata.lookup(args.get(0));
        if (metadata != null) {
            args.set(4, metadata.category());
            args.set(5, metadata.location());
        }
    }
}
