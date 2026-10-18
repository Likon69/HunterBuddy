package com.hunterbuddy.behavior.hunter;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.BiConsumer;
import meteordevelopment.meteorclient.events.world.ChunkDataEvent;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.MinecraftClient;
import net.minecraft.world.chunk.WorldChunk;

public final class HunterChunkSource {
    private final MinecraftClient client;
    private final BiConsumer<WorldChunk, Boolean> receiver;
    private final Deque<WorldChunk> bootstrap = new ArrayDeque<>();

    public HunterChunkSource(MinecraftClient client, BiConsumer<WorldChunk, Boolean> receiver) {
        this.client = client;
        this.receiver = receiver;
    }

    @EventHandler
    private void received(ChunkDataEvent event) {
        if (client.world == null || client.player == null || HunterDimension.from(client.world.getRegistryKey().getValue().toString()) == null) return;
        receiver.accept(event.chunk(), true);
    }

    public void bootstrap() {
        bootstrap.clear();
        if (client.world == null || client.player == null) return;
        var chunks = client.world.getChunkManager().chunks.chunks;
        for (int i = 0; i < chunks.length(); i++) {
            WorldChunk chunk = chunks.get(i);
            if (chunk != null) bootstrap.add(chunk);
        }
    }

    public void poll() {
        for (int i = 0; i < 4 && !bootstrap.isEmpty(); i++) receiver.accept(bootstrap.removeFirst(), false);
    }

    public void clear() {
        bootstrap.clear();
    }
}
