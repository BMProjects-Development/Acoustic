package org.bmp.acoustic.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.audio.Channel;
import net.minecraft.client.Camera;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.bmp.acoustic.client.AcousticClientManager;
import org.bmp.acoustic.client.AcousticFadeState;
import org.bmp.acoustic.client.AcousticMinecraftMusic;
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

    @Invoker("getVolume")
    protected abstract float acoustic$categoryVolume(SoundSource category);

    @WrapOperation(
        method = "play",
        at = @At(
            value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/ClientHooks;playSound(Lnet/minecraft/client/sounds/SoundEngine;Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/resources/sounds/SoundInstance;"
        )
    )
    private SoundInstance acoustic$filterHookedSound(
        SoundEngine engine,
        SoundInstance requested,
        Operation<SoundInstance> original
    ) {
        SoundInstance selected = original.call(engine, requested);
        if (requested instanceof AcousticSoundInstance acoustic && selected != requested) {
            AcousticClientManager.INSTANCE.handleSoundHookReplacement(acoustic);
        }

        if (selected != null
                && !(selected instanceof AcousticSoundInstance)
                && AcousticMinecraftMusic.isMinecraftMusic(selected)
                && AcousticClientManager.INSTANCE.shouldBlockMinecraftMusic()) {
            return null;
        }
        return selected;
    }

    @Inject(method = "play", at = @At("TAIL"))
    private void acoustic$restoreUnclampedInitialVolume(SoundInstance soundInstance, CallbackInfo ci) {
        if (soundInstance instanceof AcousticSoundInstance acoustic) {
            boolean registered = instanceToChannel.containsKey(acoustic);
            AcousticClientManager.INSTANCE.handleSoundEnginePlayResult(acoustic, registered);
            acoustic$syncUnclampedVolume(acoustic);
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
            if (fade.isCompleteAt(tickCount)) {
                iterator.remove();
                soundsToStop.add(instance);
                continue;
            }

            float volume = acoustic$calculateVolume(instance) * fade.factorAt(tickCount);
            handle.execute(channel -> channel.setVolume(volume));
        }

        for (SoundInstance instance : soundsToStop) {
            stop(instance);
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void acoustic$syncFinishedSounds(boolean paused, CallbackInfo ci) {
        AcousticClientManager.INSTANCE.syncWithSoundEngine(instanceToChannel.keySet(), paused);
        if (!paused) {
            for (SoundInstance instance : instanceToChannel.keySet()) {
                if (instance instanceof AcousticSoundInstance acoustic) {
                    if (acoustic.consumePauseChange() && !acoustic.isStopped()) {
                        boolean pause = acoustic.isPlaybackPaused();
                        instanceToChannel.get(instance).execute(channel -> {
                            if (pause) channel.pause();
                            else channel.unpause();
                        });
                    }
                    acoustic$syncUnclampedVolume(acoustic);
                }
            }
        }
    }

    @Inject(method = "resume", at = @At("TAIL"))
    private void acoustic$restorePausedChannels(CallbackInfo ci) {
        instanceToChannel.forEach((instance, handle) -> {
            if (instance instanceof AcousticSoundInstance acoustic && acoustic.isPlaybackPaused()) {
                handle.execute(Channel::pause);
            }
        });
    }

    @Inject(method = "updateSource", at = @At("HEAD"))
    private void acoustic$refreshEmitterPositions(Camera camera, CallbackInfo ci) {
        AcousticClientManager.INSTANCE.refreshEmitterPositions();
    }

    @Inject(method = "updateSource", at = @At("TAIL"))
    private void acoustic$syncEmitterChannels(Camera camera, CallbackInfo ci) {
        for (Map.Entry<SoundInstance, ChannelAccess.ChannelHandle> entry : instanceToChannel.entrySet()) {
            if (!(entry.getKey() instanceof AcousticSoundInstance acoustic)) {
                continue;
            }

            if (acoustic.isStopped() || !acoustic.consumeChannelStateDirty()) {
                continue;
            }

            Vec3 position = new Vec3(acoustic.getX(), acoustic.getY(), acoustic.getZ());
            boolean relative = acoustic.isRelative();
            boolean linearAttenuation = acoustic.getAttenuation() == SoundInstance.Attenuation.LINEAR;
            float attenuationDistance = acoustic.getAttenuationDistance();

            entry.getValue().execute(channel -> {
                channel.setSelfPosition(position);
                channel.setRelative(relative);
                if (linearAttenuation) {
                    channel.linearAttenuation(attenuationDistance);
                } else {
                    channel.disableAttenuation();
                }
            });
        }
    }

    @Inject(method = "stopAll", at = @At("TAIL"))
    private void acoustic$clearManagedSounds(CallbackInfo ci) {
        acoustic$musicFades.clear();
        AcousticClientManager.INSTANCE.handleSoundEngineReset();
    }

    @Inject(method = "stop(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("HEAD"))
    private void acoustic$forgetMusicFade(SoundInstance soundInstance, CallbackInfo ci) {
        acoustic$musicFades.remove(soundInstance);
    }

    @Unique
    private void acoustic$fadeMinecraftMusic(float seconds) {
        int durationTicks = acoustic$durationTicks(seconds);
        for (SoundInstance instance : new ArrayList<>(instanceToChannel.keySet())) {
            if (instance instanceof AcousticSoundInstance) {
                continue;
            }
            if (AcousticMinecraftMusic.isMinecraftMusic(instance)) {
                if (durationTicks <= 0) {
                    stop(instance);
                } else {
                    AcousticFadeState current = acoustic$musicFades.get(instance);
                    AcousticFadeState next = current == null
                        ? new AcousticFadeState(tickCount, durationTicks)
                        : current.shortenedTo(tickCount, durationTicks);
                    acoustic$musicFades.put(instance, next);
                }
            }
        }
    }

    @Unique
    private static int acoustic$durationTicks(float seconds) {
        if (!Float.isFinite(seconds) || seconds <= 0.0F) {
            return 0;
        }
        float ticks = seconds * 20.0F;
        if (!Float.isFinite(ticks) || ticks >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return Math.max((int) Math.ceil(ticks), 1);
    }

    @Unique
    private void acoustic$syncUnclampedVolume(AcousticSoundInstance instance) {
        if (instance.isStopped()) {
            return;
        }
        float volume = instance.getVolume();
        if (volume <= 1.0F) {
            return;
        }
        ChannelAccess.ChannelHandle handle = instanceToChannel.get(instance);
        if (handle != null) {
            float gain = volume * acoustic$categoryVolume(instance.getSource());
            handle.execute(channel -> channel.setVolume(gain));
        }
    }
}
