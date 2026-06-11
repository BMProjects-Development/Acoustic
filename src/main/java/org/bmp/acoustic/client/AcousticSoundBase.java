package org.bmp.acoustic.client;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

public abstract class AcousticSoundBase extends AbstractTickableSoundInstance {

    protected AcousticSoundBase(SoundEvent event, SoundSource source, RandomSource random) {
        super(event, source, random);
    }

    protected final void initSoundField(Sound s) {
        this.sound = s;
    }

    public final void stopSound() {
        this.stop();
    }
}