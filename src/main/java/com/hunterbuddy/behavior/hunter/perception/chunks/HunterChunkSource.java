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
import net.minecraft.client.MinecraftClient;
import net.minecraft.world.chunk.WorldChunk;

public final class HunterChunkSource {
    private final MinecraftClient client;
    private final BiConsumer<WorldChunk, Boolean> receiver;
    private final Deque<Long> bootstrap = new ArrayDeque<>();

    public HunterChunkSource(MinecraftClient client, BiConsumer<WorldChunk, Boolean> receiver) {
        this.client = client;
        this.receiver = receiver;
    }

    @EventHandler
    private void received(ChunkDataEvent event) {
        if (client.world != null && client.player != null) receiver.accept(event.chunk(), true);
    }

    public void bootstrap() {
        bootstrap.clear();
        if (client.world == null || client.player == null) return;
        int playerX = client.player.getBlockX() >> 4;
        int playerZ = client.player.getBlockZ() >> 4;
        List<Long> keys = new ArrayList<>();
        var chunks = client.world.getChunkManager().chunks.chunks;
        for (int i = 0; i < chunks.length(); i++) {
            WorldChunk chunk = chunks.get(i);
            if (chunk != null) keys.add(HunterCell.key(chunk.getPos().x, chunk.getPos().z));
        }
        keys.sort(Comparator.comparingLong(key -> {
            long dx = HunterCell.x(key) - playerX;
            long dz = HunterCell.z(key) - playerZ;
            return dx * dx + dz * dz;
        }));
        bootstrap.addAll(keys);
    }

    public void poll() {
        if (client.world == null) return;
        for (int i = 0; i < 4 && !bootstrap.isEmpty(); i++) {
            long key = bootstrap.removeFirst();
            WorldChunk chunk = client.world.getChunkManager().getWorldChunk(HunterCell.x(key), HunterCell.z(key));
            if (chunk != null) receiver.accept(chunk, false);
        }
    }

    public void clear() { bootstrap.clear(); }
}
