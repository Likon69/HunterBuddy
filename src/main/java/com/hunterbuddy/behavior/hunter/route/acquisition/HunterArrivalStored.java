package com.hunterbuddy.behavior.hunter.route.acquisition;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class HunterArrivalStored {
    public record Cells(List<int[]> offsets, Set<String> trails, int viewRadius, int flownNear, int generatedStored) {}

    public static final int FLOWN_WIDTH_CHUNKS = 1;

    private HunterArrivalStored() {}

    public static Cells around(HunterRoute route, HunterGrid grid) {
        int radius = Math.max(0, route.player().viewDistance() - 1);
        int x = route.navigation().x();
        int z = route.navigation().z();
        int corridor = route.settings().integer("modern-highway-corridor");
        List<int[]> offsets = new ArrayList<>();
        Set<String> trails = new HashSet<>();
        int flownNear = 0;
        int generatedStored = 0;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            if (dx * dx + dz * dz > radius * radius) continue;
            long key = HunterCell.key(x + dx, z + dz);
            HunterCell cell = grid.cell(x + dx, z + dz);
            if (!route.navigation().modernStored(grid, route.session().dimension(), x + dx, z + dz, corridor)) continue;
            if (grid.wasFlown(key)) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) <= HunterArrivalDisk.SEED_CHUNKS) flownNear++;
                continue;
            }
            if (cell != null && cell.arrival() == HunterCell.Arrival.GEN) generatedStored++;
            offsets.add(new int[] {dx, dz});
            String owner = grid.trailMap().owner(key);
            if (owner != null) trails.add(owner);
        }
        return new Cells(offsets, trails, radius, flownNear, generatedStored);
    }
}
