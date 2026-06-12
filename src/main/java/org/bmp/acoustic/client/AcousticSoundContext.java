package org.bmp.acoustic.client;

import net.minecraft.resources.ResourceLocation;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.Deque;

public final class AcousticSoundContext {

    private static final ConcurrentHashMap<ResourceLocation, ConcurrentLinkedDeque<AcousticSoundInstance>>
            PENDING = new ConcurrentHashMap<>();

    private AcousticSoundContext() {}

    public static void register(AcousticSoundInstance instance) {
        register(instance.getSoundId(), instance);

        ResourceLocation streamLocation = instance.getStreamLocation();
        if (!streamLocation.equals(instance.getSoundId())) {
            register(streamLocation, instance);
        }
    }

    public static AcousticSoundInstance poll(ResourceLocation location) {
        Deque<AcousticSoundInstance> deque = PENDING.get(location);
        if (deque == null) return null;

        AcousticSoundInstance instance = deque.pollFirst();
        if (deque.isEmpty()) {
            PENDING.remove(location, deque);
        }
        if (instance != null) {
            unregister(instance);
        }
        return instance;
    }

    public static void unregister(AcousticSoundInstance instance) {
        removeRegisteredCopies(instance);
    }

    private static void register(ResourceLocation location, AcousticSoundInstance instance) {
        PENDING.computeIfAbsent(location, k -> new ConcurrentLinkedDeque<>())
                .addLast(instance);
    }

    private static void removeRegisteredCopies(AcousticSoundInstance instance) {
        for (var entry : PENDING.entrySet()) {
            ConcurrentLinkedDeque<AcousticSoundInstance> deque = entry.getValue();
            if (deque.remove(instance) && deque.isEmpty()) {
                PENDING.remove(entry.getKey(), deque);
            }
        }
    }
}
