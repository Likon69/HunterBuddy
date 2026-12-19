package com.hunterbuddy.hud.cards;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.systems.friends.Friends;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerSkin;

public final class PlayerTracker {
    private static final long GHOST_MS = 10_000L;

    private final Map<UUID, PlayerTrack> tracks = new HashMap<>();
    private final List<PlayerTrack> ordered = new ArrayList<>();

    public void clear() {
        tracks.clear();
    }

    public void update(boolean includeFriends, long now) {
        Minecraft mc = MeteorClient.mc;
        if (mc.player == null || mc.level == null) {
            tracks.clear();
            return;
        }
        for (Player player : mc.level.players()) {
            if (player.getUUID().equals(mc.player.getUUID())) continue;
            if (!includeFriends && Friends.get().isFriend(player)) continue;
            tracks.computeIfAbsent(player.getUUID(), uuid -> new PlayerTrack())
                .observe(player, skin(mc, player.getUUID()), mc.player.distanceTo(player), now);
        }
        tracks.values().removeIf(track -> now - track.lastSeenAt() > GHOST_MS);
    }

    public List<PlayerTrack> nearest(int limit, long now) {
        ordered.clear();
        ordered.addAll(tracks.values());
        ordered.sort((a, b) -> {
            boolean ghostA = !a.present(now);
            boolean ghostB = !b.present(now);
            if (ghostA != ghostB) return ghostA ? 1 : -1;
            return Double.compare(a.distance(), b.distance());
        });
        return ordered.size() > limit ? ordered.subList(0, limit) : ordered;
    }

    public int presentCount(long now) {
        int count = 0;
        for (PlayerTrack track : tracks.values()) {
            if (track.present(now)) count++;
        }
        return count;
    }

    private static PlayerSkin skin(Minecraft mc, UUID uuid) {
        ClientPacketListener handler = mc.getConnection();
        PlayerInfo entry = handler == null ? null : handler.getPlayerInfo(uuid);
        return entry == null ? DefaultPlayerSkin.get(uuid) : entry.getSkin();
    }
}
