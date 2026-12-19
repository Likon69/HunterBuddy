package com.hunterbuddy.modules.rotationdetector;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

public final class DetectionEngine {
    private final Minecraft mc = Minecraft.getInstance();
    private final RotationDetectorOptions options;
    private final ChunkScanQueue queue = new ChunkScanQueue();
    private final DetectionCache cache = new DetectionCache();
    private final SidewaysBlockScanner scanner;

    public DetectionEngine(RotationDetectorOptions options) {
        this.options = options;
        this.scanner = new SidewaysBlockScanner(options);
    }

    DetectionCache cache() {
        return cache;
    }

    public void reset() {
        queue.clear();
        cache.clear();
    }

    public void queueViewChunks() {
        if (mc.level == null || mc.player == null) return;
        int view = mc.options.renderDistance().get();
        ChunkPos centre = mc.player.chunkPosition();
        for (int dx = -view; dx <= view; dx++) {
            for (int dz = -view; dz <= view; dz++) {
                queueIfLoaded(centre.x() + dx, centre.z() + dz);
            }
        }
    }

    private void queueIfLoaded(int chunkX, int chunkZ) {
        if (fullChunk(chunkX, chunkZ) != null) {
            queue.add(ChunkPos.pack(chunkX, chunkZ));
        }
    }

    public void requeue(LevelChunk chunk) {
        long key = chunk.getPos().toLong();
        cache.remove(key);
        queue.add(key);
    }

    public void tick() {
        if (queue.isEmpty()) return;
        scanQueuedChunks();
        cache.evictDownTo(options.maxCacheSize.get());
        cache.recountBlocks();
    }

    public int blockCount() {
        return cache.totalBlocks();
    }

    private void scanQueuedChunks() {
        int scanned = 0;
        while (scanned < options.chunksPerTick.get()) {
            Long key = queue.poll();
            if (key == null) return;
            LevelChunk chunk = fullChunk(ChunkPos.getX(key), ChunkPos.getZ(key));
            if (chunk == null) continue;
            cache.store(key, scanner.scan(chunk, mc.level));
            scanned++;
        }
    }

    private LevelChunk fullChunk(int chunkX, int chunkZ) {
        if (mc.level == null) return null;
        ChunkAccess chunk = mc.level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
        return chunk instanceof LevelChunk worldChunk ? worldChunk : null;
    }
}
