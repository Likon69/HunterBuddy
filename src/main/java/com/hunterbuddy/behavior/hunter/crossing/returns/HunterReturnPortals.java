package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalGeometry;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailChunks;
import java.util.Comparator;

public final class HunterReturnPortals {
    private HunterReturnPortals() {}

    public static double chunks(HunterRoute route, double x, double z) {
        return Math.hypot(route.player().x() - x, route.player().z() - z) / 16;
    }

    public static double chunks(HunterRoute route, HunterPortal portal) { return chunks(route, portal.x(), portal.z()); }

    public static HunterPortal nearest(HunterRoute route, HunterDimension dimension, double limitChunks) {
        return nearestTo(route, dimension, route.player().x() / 16, route.player().z() / 16, limitChunks);
    }

    public static HunterPortal nearestTo(HunterRoute route, HunterDimension dimension, double centreChunkX, double centreChunkZ, double limitChunks) {
        HunterGrid grid = route.runtime().regions().grid(dimension);
        if (grid == null) return null;
        HunterTrailChunks trail = route.navigation().trailChunks();
        int reach = (int) Math.ceil(limitChunks);
        int cx = (int) Math.floor(centreChunkX);
        int cz = (int) Math.floor(centreChunkZ);
        return grid.portalIndex().query(cx - reach, cz - reach, cx + reach, cz + reach).stream()
            .filter(portal -> portal.source() == HunterPortal.Source.OBSERVED || portal.treatedAsOwn())
            .filter(portal -> usable(route, dimension, portal))
            .filter(portal -> Math.hypot(portal.x() / 16 - centreChunkX, portal.z() / 16 - centreChunkZ) < limitChunks)
            .filter(portal -> trail.allowed(grid, dimension, (int) Math.floor(portal.x() / 16), (int) Math.floor(portal.z() / 16)))
            .min(Comparator.comparingDouble((HunterPortal portal) -> Math.hypot(portal.x() / 16 - centreChunkX, portal.z() / 16 - centreChunkZ))
                .thenComparing(HunterPortal::id)).orElse(null);
    }

    private static boolean usable(HunterRoute route, HunterDimension dimension, HunterPortal portal) {
        return !(portal.marker() == HunterPortal.Marker.FLOATING && !portal.treatedAsOwn())
            && !route.skipMemory().portalFailed(HunterPortalGeometry.portalKey(dimension, portal))
            && !route.ownPortals().userPortals().isUser(dimension, portal);
    }
}
