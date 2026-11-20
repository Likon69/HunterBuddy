package com.hunterbuddy.behavior.mc.flight;

import com.hunterbuddy.behavior.core.runtime.TickContext;
import net.minecraft.util.math.BlockPos;

public interface FlightKnowledge {
    String OWNER = "bot:world-knowledge";

    boolean biomeBounded();

    void biomeBounds(BlockPos home, int radius);

    void observeBiome(int chunkX, int chunkZ, String biome, long observedAt);

    void save(TickContext ctx);

    void saveNow(TickContext ctx);
}
