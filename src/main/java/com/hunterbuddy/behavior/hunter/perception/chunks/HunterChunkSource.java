package com.hunterbuddy.behavior.hunter.perception.chunks;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.function.BiConsumer;
import meteordevelopment.meteorclient.events.world.ChunkDataEvent;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.chunk.LevelChunk;

public final class HunterChunkSource {
    private final Minecraft client;
    private final BiConsumer<LevelChunk, Boolean> receiver;
    private final Deque<Long> bootstrap = new ArrayDeque<>();

    public HunterChunkSource(Minecraft client, BiConsumer<LevelChunk, Boolean> receiver) {
        this.client = client;
        this.receiver = receiver;
    }

    @EventHandler
    private void received(ChunkDataEvent event) {
        if (client.level != null && client.player != null) receiver.accept(event.chunk(), true);
    }

    public void bootstrap() {
        bootstrap.clear();
        if (client.level == null || client.player == null) return;
        int playerX = client.player.getBlockX() >> 4;
        int playerZ = client.player.getBlockZ() >> 4;
        List<Long> keys = new ArrayList<>();
        var chunks = client.level.getChunkSource().storage.chunks;
        for (int i = 0; i < chunks.length(); i++) {
            LevelChunk chunk = chunks.get(i);
            if (chunk != null) keys.add(HunterCell.key(chunk.getPos().x(), chunk.getPos().z()));
        }
        keys.sort(Comparator.comparingLong(key -> {
            long dx = HunterCell.x(key) - playerX;
            long dz = HunterCell.z(key) - playerZ;
            return dx * dx + dz * dz;
        }));
        bootstrap.addAll(keys);
    }

    public void poll() {
        if (client.level == null) return;
        for (int i = 0; i < 4 && !bootstrap.isEmpty(); i++) {
            long key = bootstrap.removeFirst();
            LevelChunk chunk = client.level.getChunkSource().getChunkNow(HunterCell.x(key), HunterCell.z(key));
            if (chunk != null) receiver.accept(chunk, false);
        }
    }

    public void clear() { bootstrap.clear(); }
}
