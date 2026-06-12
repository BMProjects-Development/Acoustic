package org.bmp.acoustic.client;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

public final class AcousticMinecraftMusic {
    private static final String MINECRAFT_NAMESPACE = "minecraft";
    private static final String MUSIC_PATH_PREFIX = "music.";

    private AcousticMinecraftMusic() {
    }

    public static boolean isMinecraftMusic(SoundInstance instance) {
        return isMinecraftMusic(instance.getSource(), instance.getLocation());
    }

    public static boolean isMinecraftMusic(SoundSource source, ResourceLocation location) {
        if (source == SoundSource.MUSIC) {
            return true;
        }

        return isMinecraftMusicId(location.getNamespace(), location.getPath());
    }

    public static boolean isMinecraftMusicId(String namespace, String path) {
        return namespace.equals(MINECRAFT_NAMESPACE) && path.startsWith(MUSIC_PATH_PREFIX);
    }
}
