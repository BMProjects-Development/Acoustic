package org.bmp.acoustic.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

import java.util.concurrent.ConcurrentHashMap;

/** Loading audio streams completes in the wrong order. Maintaining the actual audio identification for each OpenAL source. */
public record AcousticStreamMetadata(SoundSource category, ResourceLocation location) {
    private static final ConcurrentHashMap<Integer, AcousticStreamMetadata> CHANNELS = new ConcurrentHashMap<>();

    public void attach(int source) {
        CHANNELS.put(source, this);
    }

    public void detach(int source) {
        CHANNELS.remove(source, this);
    }

    public static AcousticStreamMetadata lookup(int source) {
        return CHANNELS.get(source);
    }
}
