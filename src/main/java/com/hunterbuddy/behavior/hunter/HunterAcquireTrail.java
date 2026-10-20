package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.List;

public final class HunterAcquireTrail extends Action {
    private static final List<ChunkEra> BAND_ERAS = List.of(ChunkEra.OLD_112, ChunkEra.MODERN_STORED);
    private final HunterRoute route;

    public HunterAcquireTrail(HunterRoute route) {
        super("acquire-trail");
        this.route = route;
        limit(route.settings.integer("acquire-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) { route.nothingToAcquire = false; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        route.nothingToAcquire = false;
        try {
            HunterGrid grid = route.runtime.regions().grid();
            if (grid == null || !route.memoryLoaded()) return waiting(ctx, "waiting for regional memory and perception");
            double heading = Math.toRadians(route.world.client().player.getYaw() + 90);
            HunterSegment segment = route.navigation.nearest(grid, route.dimension(), route.x(), route.z(), heading, route.tuning());
            if (segment != null) {
                HunterBand band = route.select(segment, heading);
                route.aim(band != null && !band.twoEdges()
                    ? route.navigation.ahead(HunterCell.key(route.x(), route.z()), heading, route.vd()) : route.lastKnown, ctx);
                route.acquired = true;
                route.waiting(null, ctx.tick());
                return Success.INSTANCE;
            }
            HunterBand band = band(grid, heading);
            if (band != null) {
                route.selectBand(band.center(), heading);
                route.aim(band.target(route.navigation.ahead(HunterCell.key(route.x(), route.z()), heading, route.vd())), ctx);
                route.acquired = true;
                route.waiting(null, ctx.tick());
                return Success.INSTANCE;
            }
            if (!route.frontierReady()) return waiting(ctx, "waiting for saved private frontier");
            if (route.next == null) {
                route.nothingToAcquire = true;
                route.retryFrontierRead();
                route.waiting("no private trail in sight (highway excluded)", ctx.tick());
                return new Running("no private trail band under the player in the look direction");
            }
            route.frontier = route.next;
            route.frontierExhausted = false;
            route.aim(route.frontier.target(), ctx);
            route.acquired = true;
            route.waiting(null, ctx.tick());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private HunterBand band(HunterGrid grid, double heading) {
        int vd = route.vd();
        int ahead = route.settings.integer("acquire-band-chunks");
        for (ChunkEra era : BAND_ERAS) {
            HunterBand center = route.navigation.center(grid, route.dimension(), route.x(), route.z(), heading, vd, route.tuning(), era);
            if (center == null || center.twoEdges() && route.distance(center.center()) > vd) continue;
            boolean continues = true;
            for (int step = 1; step <= ahead && continues; step++) {
                long probe = route.navigation.ahead(center.target(HunterCell.key(route.x(), route.z())), heading, step);
                continues = route.navigation.center(grid, route.dimension(), HunterCell.x(probe), HunterCell.z(probe), heading, vd,
                    route.tuning(), era) != null;
            }
            if (continues) return center;
        }
        return null;
    }

    private NodeResult waiting(TickContext ctx, String reason) {
        route.waiting(reason, ctx.tick());
        return new Running(reason);
    }
}
