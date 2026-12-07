package com.hunterbuddy.util;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.world.BlockUpdateEvent;
import meteordevelopment.meteorclient.events.world.ChunkDataEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.Blocks;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.WorldChunk;

public final class PortalBlocks {
    private static final PortalBlocks INSTANCE = new PortalBlocks();

    private final Map<Long, Set<BlockPos>> chunks = new HashMap<>();
    private final Set<Long> dirty = new HashSet<>();
    private ClientWorld world;

    private PortalBlocks() {
    }

    public static void init() {
        MeteorClient.EVENT_BUS.subscribe(INSTANCE);
    }

    public static void forEach(int centerX, int centerZ, int radius, Consumer<BlockPos> action) {
        INSTANCE.visit(centerX, centerZ, radius, action);
    }

    private ClientWorld current() {
        ClientWorld current = MeteorClient.mc.world;
        if (current != world) {
            world = current;
            chunks.clear();
            dirty.clear();
        }
        return current;
    }

    private void visit(int centerX, int centerZ, int radius, Consumer<BlockPos> action) {
        ClientWorld current = current();
        if (current == null) return;
        purgeUnloaded(current);
        for (Map.Entry<Long, Set<BlockPos>> entry : chunks.entrySet()) {
            if (Math.abs(ChunkPos.getPackedX(entry.getKey()) - centerX) > radius || Math.abs(ChunkPos.getPackedZ(entry.getKey()) - centerZ) > radius) continue;
            entry.getValue().forEach(action);
        }
    }

    private void purgeUnloaded(ClientWorld current) {
        Iterator<Long> keys = chunks.keySet().iterator();
        while (keys.hasNext()) {
            long key = keys.next();
            if (current.getChunkManager().getWorldChunk(ChunkPos.getPackedX(key), ChunkPos.getPackedZ(key)) == null) keys.remove();
        }
    }

    private void rescan(long key, WorldChunk chunk) {
        if (chunk == null) {
            chunks.remove(key);
            return;
        }
        Set<BlockPos> found = new HashSet<>();
        chunk.forEachBlockMatchingPredicate(state -> state.isOf(Blocks.NETHER_PORTAL), (pos, state) -> found.add(pos.toImmutable()));
        if (found.isEmpty()) chunks.remove(key);
        else chunks.put(key, found);
    }

    @EventHandler
    private void onChunkData(ChunkDataEvent event) {
        ClientWorld current = current();
        if (current == null) return;
        rescan(event.chunk().getPos().toLong(), event.chunk());
        purgeUnloaded(current);
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        ClientWorld current = current();
        if (current == null || dirty.isEmpty()) return;
        for (long key : dirty) rescan(key, current.getChunkManager().getWorldChunk(ChunkPos.getPackedX(key), ChunkPos.getPackedZ(key)));
        dirty.clear();
    }

    @EventHandler
    private void onBlockUpdate(BlockUpdateEvent event) {
        boolean was = event.oldState != null && event.oldState.isOf(Blocks.NETHER_PORTAL);
        boolean is = event.newState != null && event.newState.isOf(Blocks.NETHER_PORTAL);
        if (was == is) return;
        if (current() == null) return;
        dirty.add(ChunkPos.toLong(event.pos.getX() >> 4, event.pos.getZ() >> 4));
    }
}
