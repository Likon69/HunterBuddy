package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterChooseCrossingTarget extends Action {
    private static final int NETHER_MIN_Y = 40;
    private static final int NETHER_MAX_Y = 116;
    private static final double MIN_ARRIVAL_SPEED = 0.05;
    private final HunterCheckContext check;

    public HunterChooseCrossingTarget(HunterCheckContext check) { super("choose-crossing-target"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterGrid grid = check.route.runtime.regions().grid(check.originDimension);
            if (grid != null) new HunterPortalFrames(check.route.world, check.route.runtime::log, check.route.userPortals).refresh(grid);
            HunterTrailChunks trail = check.route.navigation.trailChunks();
            if (check.aim.untried()) beginFlight(ctx.sensors());
            chooseReusedPortal(grid, trail);
            BlockPos target = check.reused.present() ? aboveReusedPortal(grid, trail) : shiftedTarget(grid, trail);
            if (target == null) return fail(FailureCode.UNREACHABLE, "no untried loaded trail cell with dry solid ground");
            check.aim.aimAt(target);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void beginFlight(Sensors sensors) {
        int altitude = check.originDimension == HunterDimension.NETHER ? Math.clamp(sensors.feetY(), NETHER_MIN_Y, NETHER_MAX_Y) : sensors.feetY();
        double heading = Math.hypot(sensors.velocityX(), sensors.velocityZ()) > MIN_ARRIVAL_SPEED
            ? Math.atan2(sensors.velocityZ(), sensors.velocityX()) : check.route.heading;
        check.aim.beginFlight(altitude, heading);
    }

    private void chooseReusedPortal(HunterGrid grid, HunterTrailChunks trail) {
        check.reused.resumeRetry();
        if (!check.reused.present() && check.returning()) reuseReturnPortal();
        if (!check.reused.present()) {
            check.reused.reuse(HunterCrossingTargets.choosePortal(grid, check.originDimension, check.source, this::reusable, trail));
        }
    }

    private boolean reusable(HunterPortal portal) {
        if (check.skipNode != null && check.skipNode.square == HunterNode.Square.SEEN_PORTAL
            && !HunterPortalGeometry.matchesFrame(check.skipNode, portal,
                check.route.runtime.regions().grid(check.originDimension).portalReadings.shape(portal.id()))) return false;
        if (portal.marker() == HunterPortal.Marker.FLOATING && portal.source() != HunterPortal.Source.OWN) return false;
        if (portal.source() == HunterPortal.Source.OWN && !check.returning()
            && (check.skipNode == null || check.skipNode.square != HunterNode.Square.OWN_PORTAL)) return false;
        return !check.route.failedPortals.contains(HunterPortalGeometry.portalKey(check.originDimension, portal))
            && !check.route.userPortals.isUser(check.originDimension, portal);
    }

    private void reuseReturnPortal() {
        HunterPortalShape shape = HunterPortalShape.nearby(check.route.world, check.source.block());
        HunterPortal returning = new HunterPortal(shape == null ? "return:" + check.returnCrossing.id() : HunterPortalGeometry.frameId(shape), check.source.x(), check.source.y(), check.source.z(),
            HunterPortal.Source.OWN, check.startedAt);
        if (!check.route.failedPortals.contains(HunterPortalGeometry.portalKey(check.originDimension, returning))) check.reused.reuse(returning);
    }

    private BlockPos aboveReusedPortal(HunterGrid grid, HunterTrailChunks trail) {
        HunterPortal portal = check.reused.portal();
        BlockPos point = HunterPortalGeometry.portalPoint(portal);
        check.flags.add("REUSED_SOURCE");
        check.route.runtime.log("PORTAL_REUSED check=" + check.id + " portal=" + portal.id()
            + " distance=" + HunterCrossingTargets.portalDistance(check.source, portal)
            + " trail=" + HunterCrossingTargets.trailDistance(grid, check.originDimension, portal, trail));
        return new BlockPos(point.getX(), check.aim.flightY(), point.getZ());
    }

    private BlockPos shiftedTarget(HunterGrid grid, HunterTrailChunks trail) {
        int y = check.originDimension == HunterDimension.NETHER ? Math.max(NETHER_MIN_Y, check.aim.flightY()) : check.aim.flightY();
        BlockPos source = check.source.block();
        boolean sourceOnTrail = check.aim.first() && trail.era(grid, check.originDimension, source.getX() >> 4, source.getZ() >> 4).trail();
        BlockPos candidate = new BlockPos(source.getX(), y, source.getZ());
        if (sourceOnTrail && HunterGroundBelow.drySolid(HunterGroundBelow.scan(check.route.world, candidate))) return candidate;
        return new HunterCrossingTargets(grid, check.originDimension, trail, check.route.world)
            .shiftTarget(source, check.aim.tried(), check.aim.arrivalHeading(), y,
                point -> HunterGroundBelow.drySolid(HunterGroundBelow.scan(check.route.world, point)));
    }
}
