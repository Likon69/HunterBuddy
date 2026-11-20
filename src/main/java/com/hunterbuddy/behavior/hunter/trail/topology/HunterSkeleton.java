package com.hunterbuddy.behavior.hunter.trail.topology;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class HunterSkeleton {
    private static final int[] DX = {0, 1, 1, 1, 0, -1, -1, -1};
    private static final int[] DZ = {-1, -1, 0, 1, 1, 1, 0, -1};

    public Set<Long> thin(Set<Long> mask) {
        Set<Long> pixels = new HashSet<>(mask);
        boolean changed;
        do {
            changed = remove(pixels, false);
            changed |= remove(pixels, true);
        } while (changed && !Thread.currentThread().isInterrupted());
        return pixels;
    }

    private boolean remove(Set<Long> pixels, boolean second) {
        List<Long> removed = new ArrayList<>();
        for (long key : pixels) {
            boolean[] p = new boolean[8];
            int count = 0;
            for (int i = 0; i < 8; i++) {
                p[i] = pixels.contains(HunterCell.key(HunterCell.x(key) + DX[i], HunterCell.z(key) + DZ[i]));
                if (p[i]) count++;
            }
            if (count < 2 || count > 6) continue;
            int transitions = 0;
            for (int i = 0; i < 8; i++) if (!p[i] && p[(i + 1) % 8]) transitions++;
            if (transitions != 1) continue;
            boolean firstTriplet = second ? p[0] && p[2] && p[6] : p[0] && p[2] && p[4];
            boolean secondTriplet = second ? p[0] && p[4] && p[6] : p[2] && p[4] && p[6];
            if (!firstTriplet && !secondTriplet) removed.add(key);
        }
        pixels.removeAll(removed);
        return !removed.isEmpty();
    }

    public List<Long> neighbors(Set<Long> pixels, long key) {
        List<Long> result = new ArrayList<>(4);
        int x = HunterCell.x(key);
        int z = HunterCell.z(key);
        for (int i = 0; i < 8; i++) {
            long next = HunterCell.key(x + DX[i], z + DZ[i]);
            if (!pixels.contains(next)) continue;
            if (DX[i] != 0 && DZ[i] != 0 && (pixels.contains(HunterCell.key(x + DX[i], z))
                || pixels.contains(HunterCell.key(x, z + DZ[i])))) continue;
            result.add(next);
        }
        return result;
    }
}
