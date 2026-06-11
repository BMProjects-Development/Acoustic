package org.bmp.acoustic.client;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

public final class AcousticSoundContext {

    private static final ConcurrentHashMap<ResourceLocation, Deque<AcousticSoundInstance>>
            PENDING = new ConcurrentHashMap<>();

    private AcousticSoundContext() {}

    public static void register(AcousticSoundInstance instance) {
        PENDING.computeIfAbsent(instance.getSoundId(), k -> new ArrayDeque<>())
                .addLast(instance);
    }

    public static AcousticSoundInstance poll(ResourceLocation location) {
        Deque<AcousticSoundInstance> deque = PENDING.get(location);
        if (deque == null) return null;
        AcousticSoundInstance instance = deque.pollFirst();
        if (deque.isEmpty()) PENDING.remove(location);
        return instance;
    }
}