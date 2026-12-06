package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterBand;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;

final class HunterPortalJudge {
    private static final int RADIUS = HunterLinePortalZones.RADIUS_CHUNKS;
    private static final double COVERAGE = 0.9;
    private static final int HEADINGS = 16;

    record Result(HunterPortalVerdict verdict, int analysed, int cells, String reason, HunterLeadTarget target) {}

    private record Found(String reason, HunterLeadTarget target) {}

    private final HunterNavigation navigation;
    private final HunterSettings settings;

    HunterPortalJudge(HunterNavigation navigation, HunterSettings settings) {
        this.navigation = navigation;
        this.settings = settings;
    }

    Result judge(HunterGrid grid, HunterDimension dimension, long portal, HunterLinePortalZones.Zone zone) {
        int x = HunterCell.x(portal), z = HunterCell.z(portal);
        Found found = trail(grid, dimension, x, z);
        if (found != null) return new Result(HunterPortalVerdict.TRAIL, zone.analysed(), zone.cells(), found.reason(), found.target());
        if (zone.analysed() < zone.cells() * COVERAGE) return new Result(HunterPortalVerdict.INCOMPLETE, zone.analysed(), zone.cells(), "coverage", null);
        if (branchInDisk(grid, x, z)) return new Result(HunterPortalVerdict.INCOMPLETE, zone.analysed(), zone.cells(), "tip-unread", null);
        return new Result(HunterPortalVerdict.NOTHING_LOCAL, zone.analysed(), zone.cells(), "no-branch", null);
    }

    private Found trail(HunterGrid grid, HunterDimension dimension, int x, int z) {
        HunterSegment segment = segment(grid, dimension, x, z, 0, true, RADIUS);
        if (segment != null) return new Found("old-segment", HunterLeadTarget.segment(segment));
        Long modern = navigation.modernTrail(grid, dimension, x, z, RADIUS, navigation.tuning(), settings.integer("modern-highway-corridor"));
        if (modern != null) return new Found("modern-trail", HunterLeadTarget.modern(modern));
        for (int step = 0; step < HEADINGS; step++) {
            HunterBand band = navigation.center(grid, dimension, x, z, step * Math.PI / (HEADINGS / 2), RADIUS, navigation.tuning(), ChunkEra.OLD_112);
            if (band != null && Math.hypot(HunterCell.x(band.center()) - x, HunterCell.z(band.center()) - z) <= RADIUS) return new Found("band", HunterLeadTarget.band(band.center()));
        }
        return null;
    }

    HunterLeadTarget crossed(HunterGrid grid, HunterDimension dimension, long attach, long next, double heading, int radius) {
        HunterSegment segment = segment(grid, dimension, HunterCell.x(attach), HunterCell.z(attach), heading, false, radius);
        return segment != null ? HunterLeadTarget.segment(segment) : HunterLeadTarget.modern(next);
    }

    private HunterSegment segment(HunterGrid grid, HunterDimension dimension, int x, int z, double heading, boolean anyHeading, int radius) {
        return navigation.nearest(grid, dimension, x, z, heading, navigation.tuning(), ChunkEra.OLD_112, anyHeading, radius, radius);
    }

    private static boolean branchInDisk(HunterGrid grid, int x, int z) {
        for (int dx = -RADIUS; dx <= RADIUS; dx++) for (int dz = -RADIUS; dz <= RADIUS; dz++) {
            if (dx * dx + dz * dz > RADIUS * RADIUS) continue;
            long cell = HunterCell.key(x + dx, z + dz);
            if (grid.trailMap().owner(cell) != null) return true;
        }
        return false;
    }
}
