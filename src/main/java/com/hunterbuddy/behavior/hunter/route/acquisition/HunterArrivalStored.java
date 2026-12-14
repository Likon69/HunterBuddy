package com.hunterbuddy.behavior.hunter.route.acquisition;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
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

    private static List<HunterPortal> ownPortalsNear(HunterRoute route, HunterGrid grid, int x, int z) {
        int reach = 2 * route.player().viewDistance();
        HunterCrossing crossing = route.passageZones().openCrossing();
        int arrivalX = crossing == null ? x : Math.floorDiv(crossing.destination().block().getX(), 16);
        int arrivalZ = crossing == null ? z : Math.floorDiv(crossing.destination().block().getZ(), 16);
        return grid.portalIndex().query(x - reach, z - reach, x + reach, z + reach).stream()
            .filter(portal -> portal.source() == HunterPortal.Source.OWN || portal.treatedAsOwn())
            .filter(portal -> Math.max(Math.abs((int) Math.floor(portal.x() / 16) - arrivalX), Math.abs((int) Math.floor(portal.z() / 16) - arrivalZ))
                > HunterArrivalDisk.SEED_CHUNKS).toList();
    }

    private static boolean nearOwnPortal(List<HunterPortal> own, int chunkX, int chunkZ, int view) {
        for (HunterPortal portal : own) if (Math.hypot(portal.x() / 16 - chunkX, portal.z() / 16 - chunkZ) <= view) return true;
        return false;
    }

    public static Cells around(HunterRoute route, HunterGrid grid) {
        int radius = Math.max(0, route.player().viewDistance() - 1);
        int x = route.navigation().x();
        int z = route.navigation().z();
        int corridor = route.settings().integer("modern-highway-corridor");
        List<int[]> offsets = new ArrayList<>();
        Set<String> trails = new HashSet<>();
        int flownNear = 0;
        int generatedStored = 0;
        List<HunterPortal> own = ownPortalsNear(route, grid, x, z);
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            if (dx * dx + dz * dz > radius * radius) continue;
            long key = HunterCell.key(x + dx, z + dz);
            HunterCell cell = grid.cell(x + dx, z + dz);
            if (!route.navigation().modernStored(grid, route.session().dimension(), x + dx, z + dz, corridor)) continue;
            if (nearOwnPortal(own, x + dx, z + dz, radius + 1)) continue;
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
