package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCrossingDiag;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalAccess;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalFrames;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalGeometry;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.crossing.returns.HunterReturnPortals;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropPhysics;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailChunks;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import java.util.List;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.OptionalInt;
import net.minecraft.util.math.BlockPos;

public final class HunterChooseCrossingTarget extends Action {
    private static final int NETHER_MIN_BUILD_Y = 80;
    private static final int NETHER_MIN_Y = 40;
    public static final int NETHER_MAX_Y = 116;
    private static final double MIN_ARRIVAL_SPEED = 0.05;
    private final HunterCheckContext check;
    private BlockPos lastCandidate;
    private int examined;
    private int dry;

    public HunterChooseCrossingTarget(HunterCheckContext check) { super("choose-crossing-target"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterGrid grid = check.route().runtime().regions().grid(check.originDimension());
            if (grid != null) new HunterPortalFrames(check.route().world(), check.route().runtime()::log, check.route().ownPortals().userPortals()).refresh(grid);
            HunterTrailChunks trail = check.route().navigation().trailChunks();
            if (check.aim().untried()) beginFlight(ctx.sensors());
            chooseReusedPortal(grid, trail);
            BlockPos target = check.reused().present() ? aboveReusedPortal(grid, trail) : shiftedTarget(grid, trail, ctx.sensors());
            boolean unloaded = target == null && lastCandidate != null && HunterGroundBelow.scan(check.route().world(), lastCandidate) == null;
            boolean inView = unloaded && chunksFromPlayer(lastCandidate) <= (grid == null ? check.route().player().viewDistance()
                : HunterTrailFronts.radius(grid, check.route().player().viewDistance()));
            check.aim().noteUnloadedPoint(inView ? lastCandidate : null);
            if (target == null) {
                String refusal = unloaded && !inView ? HunterCrossingDiag.OUT_OF_VIEW : HunterCrossingDiag.refusal(check.route().world(), lastCandidate);
                check.aim().noteDiagnostic(HunterCrossingDiag.line(refusal, lastCandidate, check.route().player().feet(), examined, dry,
                    lastCandidate == null ? "none" : HunterCrossingDiag.under(check.route().world(), lastCandidate), HunterCrossingDiag.bot(ctx.sensors())));
                return fail(FailureCode.UNREACHABLE, refusal);
            }
            check.aim().noteChoiceUnloaded(!check.route().world().loaded(target));
            check.route().runtime().log("CROSSING_TARGET_FLOOR check=" + check.id() + " attempt=" + check.aim().attemptNumber()
                + " floor=" + HunterGroundBelow.floorKind(check.route().world(), target) + " block=" + HunterGroundBelow.floorBlock(check.route().world(), target));
            check.aim().aimAt(target);
            return Success.INSTANCE;
        } catch (OperationFailure ex) {
            check.aim().noteDiagnostic(HunterCrossingDiag.line(ex.getMessage(), lastCandidate, check.route().player().feet(), examined, dry, "unknown",
                HunterCrossingDiag.bot(ctx.sensors())));
            return fail(ex.code(), ex.getMessage());
        } catch (RuntimeException ex) {
            String reason = java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName());
            check.aim().noteDiagnostic(HunterCrossingDiag.line(reason, lastCandidate, check.route().player().feet(), examined, dry, "unknown",
                HunterCrossingDiag.bot(ctx.sensors())));
            return fail(FailureCode.REFUSED, reason);
        }
    }

    private double chunksFromPlayer(BlockPos point) {
        return Math.hypot(point.getX() + 0.5 - check.route().player().x(), point.getZ() + 0.5 - check.route().player().z()) / 16;
    }

    static int startingAltitude(HunterDimension origin, int feetY, OptionalInt lavaY, int margin) {
        int feet = origin == HunterDimension.NETHER ? Math.clamp(feetY, NETHER_MIN_Y, NETHER_MAX_Y) : feetY;
        return HunterGroundBelow.departureAltitude(feet, lavaY, margin);
    }

    private void beginFlight(Sensors sensors) {
        int margin = check.route().settings().integer("lava-anchor-margin");
        OptionalInt lavaY = HunterGroundBelow.lavaSurface(check.route().world(), check.journey().source().block());
        int altitude = startingAltitude(check.originDimension(), sensors.feetY(), lavaY, margin);
        if (check.inPlace()) altitude = HunterGroundBelow.raisedAltitude(altitude, HunterGroundBelow.waterSurface(check.route().world(), check.journey().source().block()), margin, HunterDropPhysics.predict(sensors).fall());
        double heading = Math.hypot(sensors.velocityX(), sensors.velocityZ()) > MIN_ARRIVAL_SPEED
            ? Math.atan2(sensors.velocityZ(), sensors.velocityX()) : check.route().branch().heading();
        check.aim().beginFlight(altitude, heading);
        check.route().runtime().log(startAltitudeLine(check.originDimension(), sensors.feetY(), lavaY, margin, altitude, sensors.onGround()));
    }

    static String startAltitudeLine(HunterDimension origin, int feetY, OptionalInt lavaY, int margin, int flightY, boolean onGround) {
        int targetY = origin == HunterDimension.NETHER ? Math.max(NETHER_MIN_BUILD_Y, flightY) : flightY;
        return "CROSSING_START_ALTITUDE dim=" + origin + " onGround=" + onGround + " feetY=" + feetY + " lavaSurfaceY=" + (lavaY.isPresent() ? String.valueOf(lavaY.getAsInt()) : "none")
            + " lavaClearanceY=" + (lavaY.isPresent() ? String.valueOf(HunterGroundBelow.lavaClearance(lavaY.getAsInt(), margin)) : "none") + " flightY=" + flightY + " targetY=" + targetY
            + " margin=" + margin;
    }

    private void chooseReusedPortal(HunterGrid grid, HunterTrailChunks trail) {
        check.reused().resumeRetry();
        if (!check.reused().present() && check.returning()) reuseReturnPortal();
        if (!check.reused().present()) {
            check.reused().reuse(HunterCrossingTargets.choosePortal(grid, check.originDimension(), check.journey().source(), this::reusable, trail));
        }
    }

    private boolean reusable(HunterPortal portal) {
        if (check.skipNode() != null && check.skipNode().square() == HunterNode.Square.SEEN_PORTAL
            && !HunterPortalGeometry.matchesFrame(check.skipNode(), portal,
                check.route().runtime().regions().grid(check.originDimension()).portalReadings().shape(portal.id()))) return false;
        if (portal.marker() == HunterPortal.Marker.FLOATING && !portal.treatedAsOwn()) return false;
        if (check.returning() && HunterPortalAccess.refuted(check.route().world(), portal)) return false;
        if (portal.treatedAsOwn() && !check.returning()
            && (check.skipNode() == null || check.skipNode().square() != HunterNode.Square.OWN_PORTAL)) return false;
        return !check.route().skipMemory().portalFailed(HunterPortalGeometry.portalKey(check.originDimension(), portal))
            && !check.route().ownPortals().userPortals().isUser(check.originDimension(), portal);
    }

    private void reuseReturnPortal() {
        HunterPortalShape shape = HunterPortalShape.nearby(check.route().world(), check.journey().source().block());
        HunterPortal arrival = new HunterPortal(shape == null ? "return:" + check.returnCrossing().id() : HunterPortalGeometry.frameId(shape),
            check.journey().source().x(), check.journey().source().y(), check.journey().source().z(),
            HunterPortal.Source.OWN, check.startedAt());
        HunterPortal chosen = check.route().skipMemory().portalFailed(HunterPortalGeometry.portalKey(check.originDimension(), arrival))
            || HunterPortalAccess.refuted(check.route().world(), arrival) ? null : arrival;
        if (check.originDimension() == HunterDimension.OVERWORLD) {
            HunterPortal known = HunterReturnPortals.nearest(check.route(), check.originDimension(), HunterReturnPortals.chunks(check.route(), arrival));
            if (known != null && !HunterPortalAccess.refuted(check.route().world(), known)) chosen = known;
            if (chosen != null) check.route().runtime().log("RETURN_PORTAL_CHOSEN id=" + chosen.id() + " kind=" + (chosen == arrival ? "arrival" : "known")
                + " distanceChunks=" + Math.round(HunterReturnPortals.chunks(check.route(), chosen)) + " arrivalChunks=" + Math.round(HunterReturnPortals.chunks(check.route(), arrival)));
        }
        if (chosen != null) check.reused().reuse(chosen);
    }

    private BlockPos aboveReusedPortal(HunterGrid grid, HunterTrailChunks trail) {
        HunterPortal portal = check.reused().portal();
        BlockPos point = HunterPortalGeometry.portalPoint(portal);
        check.outcome().addFlag("REUSED_SOURCE");
        check.route().runtime().log("PORTAL_REUSED check=" + check.id() + " portal=" + portal.id()
            + " distance=" + HunterCrossingTargets.portalDistance(check.journey().source(), portal)
            + " trail=" + HunterCrossingTargets.trailDistance(grid, check.originDimension(), portal, trail));
        return new BlockPos(point.getX(), check.aim().flightY(), point.getZ());
    }

    private BlockPos shiftedTarget(HunterGrid grid, HunterTrailChunks trail, Sensors sensors) {
        int y = check.originDimension() == HunterDimension.NETHER ? Math.max(NETHER_MIN_BUILD_Y, check.aim().flightY()) : check.aim().flightY();
        BlockPos source = check.journey().source().block();
        boolean sourceOnTrail = check.aim().first() && (check.inPlace() || trail.era(grid, check.originDimension(), source.getX() >> 4, source.getZ() >> 4).trail());
        BlockPos candidate = new BlockPos(source.getX(), y, source.getZ());
        lastCandidate = candidate;
        examined = 0;
        dry = 0;
        int margin = check.route().settings().integer("lava-anchor-margin");
        double fall = HunterDropPhysics.predict(sensors).fall();
        var world = check.route().world();
        boolean overWater = check.overWater();
        boolean sourceUsable = sourceOnTrail && HunterGroundBelow.targetCuttable(world, candidate, fall, margin, overWater);
        if (sourceUsable && !HunterGroundBelow.lavaUnder(world, candidate) && (!overWater || HunterGroundBelow.drySolidAt(world, candidate))) return candidate;
        HunterCrossingTargets targets = new HunterCrossingTargets(grid, check.originDimension(), trail, world, check.inPlace());
        List<java.util.function.Predicate<BlockPos>> passes = check.groundOnly() ? List.of(point -> HunterGroundBelow.drySolidAt(world, point))
            : List.of(point -> HunterGroundBelow.targetAllowed(world, point) && HunterGroundBelow.targetCuttable(world, point, fall, margin, overWater),
                point -> HunterGroundBelow.targetCuttable(world, point, fall, margin, overWater));
        BlockPos shifted = targets.shiftTarget(source, check.aim().tried(), check.aim().arrivalHeading(), y, passes);
        examined = targets.examined();
        dry = targets.dry();
        BlockPos chosen = sourceUsable && (shifted == null || !HunterGroundBelow.drySolidAt(world, shifted)) ? candidate : shifted;
        noteShiftCell(grid, trail, source, chosen);
        return chosen;
    }

    private void noteShiftCell(HunterGrid grid, HunterTrailChunks trail, BlockPos source, BlockPos chosen) {
        if (chosen == null || chosen.equals(lastCandidate)) return;
        double x = (chosen.getX() >> 4) + 0.5;
        double z = (chosen.getZ() >> 4) + 0.5;
        Long line = grid.trailMap().nearestCell(new HunterGroundPoint(x, z));
        String lineDistance = line == null ? "none" : String.format(java.util.Locale.ROOT, "%.1f", Math.hypot(HunterCell.x(line) + 0.5 - x, HunterCell.z(line) + 0.5 - z));
        check.route().runtime().log(String.format(java.util.Locale.ROOT, "CROSSING_SHIFT_CELL check=%s attempt=%d offsetFromSourceChunks=%.1f lineDistanceChunks=%s eraTrail=%b",
            check.id(), check.aim().attemptNumber(), Math.hypot((chosen.getX() >> 4) - (source.getX() >> 4), (chosen.getZ() >> 4) - (source.getZ() >> 4)), lineDistance,
            trail.era(grid, check.originDimension(), chosen.getX() >> 4, chosen.getZ() >> 4).trail()));
    }
}
