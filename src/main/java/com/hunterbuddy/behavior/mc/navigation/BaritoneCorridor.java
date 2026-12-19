package com.hunterbuddy.behavior.mc.navigation;

import com.hunterbuddy.HunterBuddyAddon;
import java.lang.reflect.Method;
import java.util.Arrays;
import net.minecraft.world.level.ChunkPos;

final class BaritoneCorridor {
    private long[] sent = new long[0];
    private Object owner;
    private Method setter;
    private Capability capability = Capability.UNPROBED;

    private enum Capability { UNPROBED, AVAILABLE, UNAVAILABLE }

    void update(Object process, long[] cells) {
        if (process == null || capability == Capability.UNAVAILABLE) return;
        if (capability == Capability.UNPROBED) {
            try {
                setter = process.getClass().getMethod("setPathCorridor", long[].class, int.class);
                capability = Capability.AVAILABLE;
            } catch (ReflectiveOperationException | RuntimeException ex) { unavailable(); return; }
        }
        long[] nativeKeys = Arrays.stream(cells).map(cell -> ChunkPos.asLong((int) (cell >> 32), (int) cell)).distinct().sorted().toArray();
        if (owner == process && Arrays.equals(sent, nativeKeys)) return;
        if (owner == null && nativeKeys.length == 0) return;
        owner = process;
        sent = nativeKeys;
        try {
            setter.invoke(process, nativeKeys, 0);
            HunterBuddyAddon.LOG.info("HunterBot PATH_CORRIDOR chunks={} fallback=accepted", nativeKeys.length);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            unavailable();
        }
    }

    private void unavailable() {
        if (capability == Capability.UNAVAILABLE) return;
        capability = Capability.UNAVAILABLE;
        HunterBuddyAddon.LOG.info("HunterBot PATH_CORRIDOR unavailable");
    }
}
