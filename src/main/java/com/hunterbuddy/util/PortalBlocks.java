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
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;

public final class PortalBlocks {
    private static final PortalBlocks INSTANCE = new PortalBlocks();

    private final Map<Long, Set<BlockPos>> chunks = new HashMap<>();
    private final Set<Long> dirty = new HashSet<>();
    private ClientLevel world;

    private PortalBlocks() {
    }

    public static void init() {
        MeteorClient.EVENT_BUS.subscribe(INSTANCE);
    }

    public static void forEach(int centerX, int centerZ, int radius, Consumer<BlockPos> action) {
        INSTANCE.visit(centerX, centerZ, radius, action);
    }

    private ClientLevel current() {
        ClientLevel current = MeteorClient.mc.level;
        if (current != world) {
            world = current;
            chunks.clear();
            dirty.clear();
        }
        return current;
    }

    private void visit(int centerX, int centerZ, int radius, Consumer<BlockPos> action) {
        ClientLevel current = current();
        if (current == null) return;
        purgeUnloaded(current);
        for (Map.Entry<Long, Set<BlockPos>> entry : chunks.entrySet()) {
            if (Math.abs(ChunkPos.getX(entry.getKey()) - centerX) > radius || Math.abs(ChunkPos.getZ(entry.getKey()) - centerZ) > radius) continue;
            entry.getValue().forEach(action);
        }
    }

    private void purgeUnloaded(ClientLevel current) {
        Iterator<Long> keys = chunks.keySet().iterator();
        while (keys.hasNext()) {
            long key = keys.next();
            if (current.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key)) == null) keys.remove();
        }
    }

    private void rescan(long key, LevelChunk chunk) {
        if (chunk == null) {
            chunks.remove(key);
            return;
        }
        Set<BlockPos> found = new HashSet<>();
        chunk.findBlocks(state -> state.is(Blocks.NETHER_PORTAL), (pos, state) -> found.add(pos.immutable()));
        if (found.isEmpty()) chunks.remove(key);
        else chunks.put(key, found);
    }

    @EventHandler
    private void onChunkData(ChunkDataEvent event) {
        ClientLevel current = current();
        if (current == null) return;
        rescan(event.chunk().getPos().toLong(), event.chunk());
        purgeUnloaded(current);
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        ClientLevel current = current();
        if (current == null || dirty.isEmpty()) return;
        for (long key : dirty) rescan(key, current.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key)));
        dirty.clear();
    }

    @EventHandler
    private void onBlockUpdate(BlockUpdateEvent event) {
        boolean was = event.oldState != null && event.oldState.is(Blocks.NETHER_PORTAL);
        boolean is = event.newState != null && event.newState.is(Blocks.NETHER_PORTAL);
        if (was == is) return;
        if (current() == null) return;
        dirty.add(ChunkPos.asLong(event.pos.getX() >> 4, event.pos.getZ() >> 4));
    }
}
