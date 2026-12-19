package com.hunterbuddy.behavior.mc.flight;

import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import com.hunterbuddy.behavior.mc.world.LoadedChunks;
import com.hunterbuddy.behavior.mc.world.WorldReader;

public final class FlightBiomes {
    private final WorldReader world;
    private final FlightKnowledge memory;
    private final Map<LevelChunk, Long> sampled = new WeakHashMap<>();
    private long savedAt;
    private boolean dirty;

    public FlightBiomes(WorldReader world, FlightKnowledge memory, TickContext ctx) {
        this.world = world;
        this.memory = memory;
        savedAt = ctx.tick();
    }

    public void sample(TickContext ctx) {
        if (!ctx.sensors().gliding()) return;
        long now = System.currentTimeMillis();
        for (LevelChunk chunk : LoadedChunks.read(world)) {
            Long previous = sampled.get(chunk);
            if (previous != null && ctx.tick() - previous < 200) continue;
            int x = chunk.getPos().getMinBlockX() + 8;
            int z = chunk.getPos().getMinBlockZ() + 8;
            int y = Math.clamp(chunk.getHeight(Heightmap.Types.WORLD_SURFACE, 8, 8), world.bottomY(), world.topY());
            BlockPos point = new BlockPos(x, y, z);
            String biome = world.client().level.getBiome(point).getRegisteredName();
            memory.observeBiome(chunk.getPos().x(), chunk.getPos().z(), biome, now);
            sampled.put(chunk, ctx.tick());
            dirty = true;
        }
        if (ctx.tick() - savedAt >= 1200) {
            if (dirty) memory.save(ctx);
            savedAt = ctx.tick();
            dirty = false;
        }
    }

    public void save(TickContext ctx) {
        memory.saveNow(ctx);
        savedAt = ctx.tick();
        dirty = false;
    }
}
