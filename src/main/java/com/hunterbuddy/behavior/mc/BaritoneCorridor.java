package com.hunterbuddy.behavior.mc;

import com.hunterbuddy.HunterBuddyAddon;
import java.util.Arrays;
import net.minecraft.util.math.ChunkPos;

final class BaritoneCorridor {
    private long[] sent = new long[0];
    private Object owner;

    void update(Object process, long[] cells) {
        if (process == null) return;
        long[] nativeKeys = Arrays.stream(cells).map(cell -> ChunkPos.toLong((int) (cell >> 32), (int) cell)).distinct().sorted().toArray();
        if (owner == process && Arrays.equals(sent, nativeKeys)) return;
        if (owner == null && nativeKeys.length == 0) return;
        owner = process;
        sent = nativeKeys;
        try {
            process.getClass().getMethod("setPathCorridor", long[].class, int.class).invoke(process, nativeKeys, 0);
            HunterBuddyAddon.LOG.info("HunterBot PATH_CORRIDOR chunks={} fallback=accepted", nativeKeys.length);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            HunterBuddyAddon.LOG.info("HunterBot PATH_CORRIDOR unavailable; native fallback accepted: {}", ex.getClass().getSimpleName());
        }
    }
}
