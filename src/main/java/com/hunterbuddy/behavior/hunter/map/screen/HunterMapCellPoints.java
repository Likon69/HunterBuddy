package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterScreenBox;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.Comparator;
import java.util.Set;
import java.util.function.Supplier;

final class HunterMapCellPoints {
    private static final int CELL_SEARCH_LIMIT = 48;

    private record Area(double minX, double maxX, double minZ, double maxZ) {
        boolean contains(long cell) {
            double x = HunterCell.x(cell) + 0.5, z = HunterCell.z(cell) + 0.5;
            return x >= minX && x < maxX && z >= minZ && z < maxZ;
        }

        double centerX() { return (minX + maxX) / 2; }

        double centerZ() { return (minZ + maxZ) / 2; }

        boolean tooWide() { return maxX - minX > CELL_SEARCH_LIMIT || maxZ - minZ > CELL_SEARCH_LIMIT; }

        int reach() { return (int) Math.ceil(Math.max(maxX - minX, maxZ - minZ) / 2); }
    }

    private final HunterMapViewport viewport;
    private final Supplier<HunterMapGrid> grid;
    private final Supplier<HunterMapViewport.Frame> frame;
    private final String server;
    private final Supplier<HunterDimension> dimension;
    private final HunterMapVisits visits;

    HunterMapCellPoints(HunterMapViewport viewport, Supplier<HunterMapGrid> grid, Supplier<HunterMapViewport.Frame> frame, String server,
                        Supplier<HunterDimension> dimension, HunterMapVisits visits) {
        this.viewport = viewport;
        this.grid = grid;
        this.frame = frame;
        this.server = server;
        this.dimension = dimension;
        this.visits = visits;
    }

    String point(String cell) {
        var parsed = HunterMapGrid.parse(cell);
        if (parsed.isEmpty()) return "bad-cell";
        Area area = area(parsed.get());
        if (area.tooWide()) return "zoom-in-first";
        var trail = HunterMapTrail.of(server, dimension.get());
        Long target = HunterCell.nearest((int) Math.floor(area.centerX()), (int) Math.floor(area.centerZ()), area.reach(), candidate -> area.contains(candidate) && trail.test(candidate));
        if (target == null) return "not-trail-in-cell";
        visits.add(target);
        return null;
    }

    String unpoint(String cell) {
        var parsed = HunterMapGrid.parse(cell);
        if (parsed.isEmpty()) return "bad-cell";
        Area area = area(parsed.get());
        if (area.tooWide()) return "zoom-in-first";
        Set<Long> placed = HunterAtlasMaps.atlas(server, dimension.get()).visits();
        Long nearest = placed.stream().filter(area::contains)
            .min(Comparator.comparingDouble(candidate -> Math.hypot(HunterCell.x(candidate) + 0.5 - area.centerX(), HunterCell.z(candidate) + 0.5 - area.centerZ()))).orElse(null);
        if (nearest == null) return "no-point-in-cell";
        visits.remove(nearest);
        return null;
    }

    private Area area(HunterMapGrid.Cell cell) {
        HunterScreenBox box = grid.get().rectangle(cell);
        HunterGroundPoint from = viewport.worldAt(box.left(), box.top(), frame.get()), to = viewport.worldAt(box.right(), box.bottom(), frame.get());
        return new Area(Math.min(from.x(), to.x()), Math.max(from.x(), to.x()), Math.min(from.z(), to.z()), Math.max(from.z(), to.z()));
    }
}
