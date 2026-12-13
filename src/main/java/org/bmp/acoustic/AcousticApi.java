package org.bmp.acoustic;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

public final class AcousticApi {
    private AcousticApi() {
    }

    public static AcousticSoundManager soundManager() {
        return Acoustic.getSoundManager();
    }

    public static SoundBuilder play(ResourceLocation sound, ServerPlayer... players) {
        Objects.requireNonNull(sound, "sound");
        return soundManager().play(sound, copyPlayers(players));
    }

    public static SoundBuilder play3D(ResourceLocation sound, AcousticSource3D source, ServerPlayer... players) {
        return soundManager().play3D(sound, source, copyPlayers(players));
    }

    public static SoundBuilder play3D(ResourceLocation sound, AcousticSource3D source, Collection<? extends ServerPlayer> players) {
        return soundManager().play3D(sound, source, copyPlayers(players));
    }

    public static SoundBuilder play(ResourceLocation sound, Collection<? extends ServerPlayer> players) {
        Objects.requireNonNull(sound, "sound");
        return soundManager().play(sound, copyPlayers(players));
    }

    public static StopBuilder stop(String instanceId, ServerPlayer... players) {
        Objects.requireNonNull(instanceId, "instanceId");
        return soundManager().stop(instanceId, copyPlayers(players));
    }

    public static StopBuilder stop(String instanceId, Collection<? extends ServerPlayer> players) {
        Objects.requireNonNull(instanceId, "instanceId");
        return soundManager().stop(instanceId, copyPlayers(players));
    }

    public static UpdateBuilder update(String instanceId, ServerPlayer... players) {
        Objects.requireNonNull(instanceId, "instanceId");
        return soundManager().update(instanceId, copyPlayers(players));
    }

    public static UpdateBuilder update(String instanceId, Collection<? extends ServerPlayer> players) {
        Objects.requireNonNull(instanceId, "instanceId");
        return soundManager().update(instanceId, copyPlayers(players));
    }

    public static UpdateBuilder updateGroup(ResourceLocation group, ServerPlayer... players) {
        return soundManager().updateGroup(group, copyPlayers(players));
    }

    public static UpdateBuilder updateGroup(ResourceLocation group, Collection<? extends ServerPlayer> players) {
        return soundManager().updateGroup(group, copyPlayers(players));
    }

    public static StopBuilder stopGroup(ResourceLocation group, ServerPlayer... players) {
        return soundManager().stopGroup(group, copyPlayers(players));
    }

    public static StopBuilder stopGroup(ResourceLocation group, Collection<? extends ServerPlayer> players) {
        return soundManager().stopGroup(group, copyPlayers(players));
    }

    private static List<ServerPlayer> copyPlayers(ServerPlayer[] players) {
        Objects.requireNonNull(players, "players");
        return copyPlayers(Arrays.asList(players));
    }

    private static List<ServerPlayer> copyPlayers(Collection<? extends ServerPlayer> players) {
        Objects.requireNonNull(players, "players");

        ArrayList<ServerPlayer> copy = new ArrayList<>(players.size());
        int index = 0;
        for (ServerPlayer player : players) {
            copy.add(Objects.requireNonNull(player, "players[" + index + "]"));
            index++;
        }
        return copy;
    }
}
