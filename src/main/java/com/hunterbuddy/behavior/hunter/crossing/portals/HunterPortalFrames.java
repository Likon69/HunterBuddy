package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;

public final class HunterPortalFrames {
    private static final int FRAME_CORNERS = 4;
    private static final int NO_RANK = -1;
    private static final int OBSERVED_RANK = 0;
    private static final int BORROWED_RANK = 1;
    private static final int OWN_RANK = 2;
    private final WorldReader world;
    private final Consumer<String> log;
    private final HunterUserPortals users;

    public HunterPortalFrames(WorldReader world, Consumer<String> log, HunterUserPortals users) {
        this.world = world; this.log = log; this.users = users;
    }

    public static void rememberOwn(HunterRoute route, HunterDimension dimension, HunterPortalShape shape) {
        BlockPos base = shape.base();
        route.ownPortals().userPortals().migrate(dimension, shape);
        HunterGrid grid = route.runtime().regions().grid(dimension);
        if (grid != null) replaceWithin(route, dimension, grid, shape, OWN_RANK);
        route.runtime().checks().rememberPortal(dimension, new HunterPortal(HunterPortalGeometry.frameId(shape),
            base.getX(), base.getY(), base.getZ(), HunterPortal.Source.OWN, System.currentTimeMillis()));
    }

    private static int rank(HunterPortal portal) {
        return switch (portal.source()) {
            case OWN -> OWN_RANK;
            case BORROWED -> BORROWED_RANK;
            case OBSERVED -> OBSERVED_RANK;
            case INFERRED -> NO_RANK;
        };
    }

    private static void replaceWithin(HunterRoute route, HunterDimension dimension, HunterGrid grid, HunterPortalShape shape, int rank) {
        String id = HunterPortalGeometry.frameId(shape);
        if (!route.runtime().regions().regionReady(dimension, shape.base().getX(), shape.base().getZ())) return;
        for (HunterPortal portal : List.copyOf(grid.portals().values())) {
            if (portal.id().equals(id)) continue;
            if (rank(portal) >= OBSERVED_RANK && rank(portal) <= rank && shape.contains(HunterPortalGeometry.portalPoint(portal))) grid.replacePortal(portal.id(), id);
        }
    }

    public static void rememberReturn(HunterRoute route, HunterDimension dimension, HunterPortalShape departure, HunterPortalShape exit, HunterCheckRecord.Result result) {
        if (exit == null) {
            if (departure != null) rememberOwn(route, dimension, departure);
            return;
        }
        if (departure != null && !HunterPortalGeometry.frameId(departure).equals(HunterPortalGeometry.frameId(exit))) rememberOwn(route, dimension, departure);
        if (result == HunterCheckRecord.Result.CREATED_NEW_PORTAL) rememberOwn(route, dimension, exit);
        else rememberBorrowed(route, dimension, exit);
        route.runtime().log("PORTAL_EXIT id=" + HunterPortalGeometry.frameId(exit) + " dim=" + dimension + " result=" + result);
    }

    public static void rememberBorrowed(HunterRoute route, HunterDimension dimension, HunterPortalShape shape) {
        route.ownPortals().userPortals().migrate(dimension, shape);
        HunterGrid grid = route.runtime().regions().grid(dimension);
        String id = HunterPortalGeometry.frameId(shape);
        if (grid != null) {
            if (grid.portals().values().stream().anyMatch(portal -> rank(portal) > BORROWED_RANK && shape.contains(HunterPortalGeometry.portalPoint(portal)))) return;
            replaceWithin(route, dimension, grid, shape, BORROWED_RANK);
        }
        BlockPos base = shape.base();
        route.runtime().checks().rememberPortal(dimension, new HunterPortal(id, base.getX(), base.getY(), base.getZ(), HunterPortal.Source.BORROWED, System.currentTimeMillis()));
    }

    public HunterPortal observe(HunterGrid grid, BlockPos point, long now) {
        long clock = System.nanoTime() / 1_000_000;
        HunterPortal cached = grid.portalReadings().cached(grid, point, clock);
        if (cached != null) {
            HunterPortalShape shape = grid.portalReadings().shape(cached.id());
            migrate(shape);
            if (shape != null) note(grid.portalReadings(), cached, shape);
            return cached;
        }
        HunterPortalShape shape = HunterPortalShape.nearby(world, point);
        if (shape != null) return adopt(grid, shape, point, now);
        HunterPortal portal = unread(grid, point, now);
        grid.portalReadings().read(portal, point, null, clock);
        return portal;
    }

    HunterPortal adopt(HunterGrid grid, HunterPortalShape shape, BlockPos point, long now) {
        HunterPortal portal = measured(grid, shape, now);
        grid.portalReadings().read(portal, point, shape, System.nanoTime() / 1_000_000);
        note(grid.portalReadings(), portal, shape);
        return portal;
    }

    private HunterPortal measured(HunterGrid grid, HunterPortalShape shape, long now) {
        String id = HunterPortalGeometry.frameId(shape);
        HunterPortal known = grid.portals().get(id);
        if (known != null && known.source() == HunterPortal.Source.OBSERVED && known.marker() != HunterPortal.Marker.FLOATING) {
            grid.portalReadings().rememberSeen(id, shape);
        }
        HunterPortal.Source kept = grid.portals().values().stream().filter(portal -> portal.treatedAsOwn()
            && shape.contains(HunterPortalGeometry.portalPoint(portal))).map(HunterPortal::source).min(java.util.Comparator.naturalOrder()).orElse(HunterPortal.Source.OBSERVED);
        HunterPortal.Marker marker = shape.corners() < FRAME_CORNERS ? HunterPortal.Marker.FLOATING
            : known == null || known.marker() == HunterPortal.Marker.FLOATING ? HunterPortal.Marker.UNREAD : known.marker();
        BlockPos base = shape.base();
        HunterPortal portal = new HunterPortal(id, base.getX(), base.getY(), base.getZ(),
            kept, now, marker, known == null ? null : known.origin());
        migrate(shape);
        grid.putPortal(portal);
        return portal;
    }

    private HunterPortal unread(HunterGrid grid, BlockPos point, long now) {
        HunterPortal known = grid.portalReadings().known(grid, point);
        String id = known == null ? "seen:" + (point.getX() >> 4) + ":" + (point.getZ() >> 4) : known.id();
        HunterPortal portal = known == null
            ? new HunterPortal(id, point.getX(), point.getY(), point.getZ(), HunterPortal.Source.OBSERVED, now)
            : known.withVerdict(HunterPortal.Marker.UNREAD, known.origin());
        grid.putPortal(portal);
        return portal;
    }

    public void refresh(HunterGrid grid) {
        for (HunterPortal portal : List.copyOf(grid.portals().values())) {
            migrate(grid.portalReadings().shape(portal.id()));
            BlockPos point = HunterPortalGeometry.portalPoint(portal);
            if (portal.source() != HunterPortal.Source.OBSERVED || !world.loaded(point)) continue;
            HunterPortal frame = observe(grid, point, portal.seenAt());
            if (!frame.id().equals(portal.id())) grid.replacePortal(portal.id(), frame.id());
        }
    }

    private void migrate(HunterPortalShape shape) {
        if (users != null && shape != null) users.migrate(HunterDimension.from(world.identity().dimensionKey()), shape);
    }

    private void note(HunterPortalReadings readings, HunterPortal portal, HunterPortalShape shape) {
        if (portal.treatedAsOwn()) {
            if (readings.noteOwn(portal.id())) log.accept("PORTAL_OWN_IGNORED id=" + portal.id());
        } else if (portal.marker() == HunterPortal.Marker.FLOATING) {
            if (readings.noteFloating(portal.id())) log.accept("PORTAL_HUNTER_FRAME_IGNORED id=" + portal.id() + " corners=" + shape.corners()
                + " pos=" + HunterPortalGeometry.portalPoint(portal).toShortString());
        } else if (readings.noteSeen(portal.id(), shape)) {
            log.accept("PORTAL_SEEN id=" + portal.id() + " dim=" + HunterDimension.from(world.identity().dimensionKey())
                + " pos=" + HunterPortalGeometry.portalPoint(portal).toShortString());
        }
    }
}
