package org.bmp.acoustic.mixin;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.bmp.acoustic.client.AcousticClientManager;
import org.bmp.acoustic.client.AcousticFadeState;
import org.bmp.acoustic.client.AcousticMinecraftMusic;
import org.bmp.acoustic.client.AcousticSoundContext;
import org.bmp.acoustic.client.AcousticSoundInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

@Mixin(SoundEngine.class)
public abstract class MixinSoundEngine {

    @Final
    @Shadow
    private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;

    @Shadow
    private int tickCount;

    @Shadow
    public abstract void stop(SoundInstance soundInstance);

    @Unique
    private final Map<SoundInstance, AcousticFadeState> acoustic$musicFades = new HashMap<>();

    @Invoker("calculateVolume")
    protected abstract float acoustic$calculateVolume(SoundInstance soundInstance);

    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void acoustic$beforePlay(SoundInstance soundInstance, CallbackInfo ci) {
        if (soundInstance instanceof AcousticSoundInstance acoustic) {
            if (acoustic.getBlocksMinecraftMusic()) {
                acoustic$fadeMinecraftMusic(acoustic.getPriorityFadeOutSeconds());
            }
            AcousticSoundContext.register(acoustic);
            return;
        }

        if (AcousticMinecraftMusic.isMinecraftMusic(soundInstance)
                && AcousticClientManager.INSTANCE.shouldBlockMinecraftMusic()) {
            ci.cancel();
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void acoustic$tickMusicFades(boolean paused, CallbackInfo ci) {
        if (paused) {
            return;
        }

        Float acousticFadeOut = AcousticClientManager.INSTANCE.minecraftMusicFadeOutSeconds();
        if (acousticFadeOut != null) {
            acoustic$fadeMinecraftMusic(acousticFadeOut);
        }

        if (acoustic$musicFades.isEmpty()) {
            return;
        }

        ArrayList<SoundInstance> soundsToStop = new ArrayList<>();
        Iterator<Map.Entry<SoundInstance, AcousticFadeState>> iterator = acoustic$musicFades.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<SoundInstance, AcousticFadeState> entry = iterator.next();
            SoundInstance instance = entry.getKey();
            ChannelAccess.ChannelHandle handle = instanceToChannel.get(instance);
            if (handle == null || handle.isStopped()) {
                iterator.remove();
                continue;
            }

            AcousticFadeState fade = entry.getValue();
            int elapsed = tickCount - fade.startTick();
            if (elapsed >= fade.durationTicks()) {
                iterator.remove();
                soundsToStop.add(instance);
                continue;
            }

            float progress = elapsed / (float) fade.durationTicks();
            float volume = acoustic$calculateVolume(instance) * (1.0F - progress);
            handle.execute(channel -> channel.setVolume(volume));
        }

        for (SoundInstance instance : soundsToStop) {
            stop(instance);
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void acoustic$syncFinishedSounds(boolean paused, CallbackInfo ci) {
        AcousticClientManager.INSTANCE.syncWithSoundEngine(instanceToChannel.keySet());
    }

    @Inject(method = "stop(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("HEAD"))
    private void acoustic$forgetMusicFade(SoundInstance soundInstance, CallbackInfo ci) {
        acoustic$musicFades.remove(soundInstance);
    }

    @Unique
    private void acoustic$fadeMinecraftMusic(float seconds) {
        int durationTicks = Math.round(seconds * 20.0F);
        for (SoundInstance instance : new ArrayList<>(instanceToChannel.keySet())) {
            if (instance instanceof AcousticSoundInstance) {
                continue;
            }
            if (AcousticMinecraftMusic.isMinecraftMusic(instance)) {
                if (durationTicks <= 0) {
                    stop(instance);
                } else if (!acoustic$musicFades.containsKey(instance)) {
                    acoustic$musicFades.put(instance, new AcousticFadeState(tickCount, durationTicks));
                }
            }
        }
    }
}
