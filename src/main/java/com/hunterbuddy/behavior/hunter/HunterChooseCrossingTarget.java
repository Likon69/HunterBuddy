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
    private static final int NETHER_MIN_BUILD_Y = 80;
    private static final int NETHER_MAX_Y = 116;
    private static final double MIN_ARRIVAL_SPEED = 0.05;
    private final HunterCheckContext check;
    private BlockPos lastCandidate;
    private int examined;
    private int dry;

    public HunterChooseCrossingTarget(HunterCheckContext check) { super("choose-crossing-target"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterGrid grid = check.route.runtime.regions().grid(check.originDimension);
            if (grid != null) new HunterPortalFrames(check.route.world, check.route.runtime::log, check.route.userPortals).refresh(grid);
            HunterTrailChunks trail = check.route.navigation.trailChunks();
            if (check.aim.untried()) beginFlight(ctx.sensors());
            chooseReusedPortal(grid, trail);
            BlockPos target = check.reused.present() ? aboveReusedPortal(grid, trail) : shiftedTarget(grid, trail, ctx.sensors());
            boolean unloaded = target == null && lastCandidate != null && HunterGroundBelow.scan(check.route.world, lastCandidate) == null;
            boolean inView = unloaded && chunksFromPlayer(lastCandidate) <= (grid == null ? check.route.player.viewDistance() : HunterTrailFronts.radius(grid, check.route.player.viewDistance()));
            check.unloadedPoint = inView ? lastCandidate : null;
            if (target == null) {
                String refusal = unloaded && !inView ? HunterCrossingDiag.OUT_OF_VIEW : HunterCrossingDiag.refusal(check.route.world, lastCandidate);
                check.diag = HunterCrossingDiag.line(refusal, lastCandidate, check.route.player.feet(), examined, dry,
                    lastCandidate == null ? "none" : HunterCrossingDiag.under(check.route.world, lastCandidate), HunterCrossingDiag.bot(ctx.sensors()));
                return fail(FailureCode.UNREACHABLE, refusal);
            }
            check.aim.aimAt(target);
            return Success.INSTANCE;
        } catch (OperationFailure ex) {
            check.diag = HunterCrossingDiag.line(ex.getMessage(), lastCandidate, check.route.player.feet(), examined, dry, "unknown", HunterCrossingDiag.bot(ctx.sensors()));
            return fail(ex.code(), ex.getMessage());
        } catch (RuntimeException ex) {
            String reason = java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName());
            check.diag = HunterCrossingDiag.line(reason, lastCandidate, check.route.player.feet(), examined, dry, "unknown", HunterCrossingDiag.bot(ctx.sensors()));
            return fail(FailureCode.REFUSED, reason);
        }
    }

    private double chunksFromPlayer(BlockPos point) {
        return Math.hypot(point.getX() + 0.5 - check.route.player.x(), point.getZ() + 0.5 - check.route.player.z()) / 16;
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
        if (portal.marker() == HunterPortal.Marker.FLOATING && !portal.treatedAsOwn()) return false;
        if (portal.treatedAsOwn() && !check.returning()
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

    private BlockPos shiftedTarget(HunterGrid grid, HunterTrailChunks trail, Sensors sensors) {
        int y = check.originDimension == HunterDimension.NETHER ? Math.max(NETHER_MIN_BUILD_Y, check.aim.flightY()) : check.aim.flightY();
        BlockPos source = check.source.block();
        boolean sourceOnTrail = check.aim.first() && trail.era(grid, check.originDimension, source.getX() >> 4, source.getZ() >> 4).trail();
        BlockPos candidate = new BlockPos(source.getX(), y, source.getZ());
        lastCandidate = candidate;
        examined = 0;
        dry = 0;
        int margin = check.route.settings.integer("lava-anchor-margin");
        double fall = HunterDropPhysics.predict(sensors).fall();
        if (sourceOnTrail && HunterGroundBelow.targetCuttable(check.route.world, candidate, fall, margin)) return candidate;
        HunterCrossingTargets targets = new HunterCrossingTargets(grid, check.originDimension, trail, check.route.world);
        BlockPos shifted = targets.shiftTarget(source, check.aim.tried(), check.aim.arrivalHeading(), y,
            point -> HunterGroundBelow.targetCuttable(check.route.world, point, fall, margin));
        examined = targets.examined();
        dry = targets.dry();
        return shifted;
    }
}
