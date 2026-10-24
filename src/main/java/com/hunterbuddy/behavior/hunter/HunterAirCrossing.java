package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Fail;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.Parallel;
import com.hunterbuddy.behavior.nodes.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.RepeatUntil;
import com.hunterbuddy.behavior.nodes.RestartPolicy;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Succeed;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.trees.EquipmentTree;
import com.hunterbuddy.util.GliderSwap;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

final class HunterAirCrossing {
    static final int AIR_DISTANCE = 16;
    static final int CROSSING_ATTEMPTS = 3;
    static final int REUSE_CHUNKS = 16;

    private HunterAirCrossing() {}

    static Node build(HunterCheckContext check, int step, HunterCheckRecord.Result failure) {
        return new Timeout(10 * step, new RepeatUntil("air-approach-finished",
            () -> check.failed() || check.sourcePortalLit() || check.frameSiteReached(), 64,
            new ReactiveSelector("air-crossing",
                guard("reused-platform-standing", () -> check.platform != null && check.reuse != null,
                    HunterPortalCheckTree.fallback("STAND", new Sequence("stand-at-existing-opening",
                        new HunterBeginStage(check, "STAND"),
                        new Condition("anchor-on-portal-normal", sensors -> acceptedAnchor(check.platform, check.stand, check.normal)),
                        new Deferred("short-portal-connection", () -> new Timeout(step, HunterPortalCheckTree.connect(check))),
                        new HunterNoteStandReached(check)), shiftOrAbort(check, "STAND", failure))),
                guard("platform-standing", () -> check.platform != null && check.reuse == null,
                    HunterPortalCheckTree.fallback("SITE_CHECK", new Sequence("find-aerial-frame-site",
                        new HunterBeginStage(check, "SITE_CHECK"), new Timeout(step, new HunterFindAerialSite(check)),
                        new HunterNoteSiteReached(check)), shiftOrAbort(check, "SITE_CHECK", failure))),
                guard("seen-portal-readable", () -> check.reuse != null && check.reuseShape == null
                    && check.route.world.loaded(portalPoint(check.reuse)),
                    HunterPortalCheckTree.fallback("READ", new Timeout(step, new HunterReadSeenPortal(check)),
                        shiftOrAbort(check, "READ", failure))),
                guard("at-crossing-point", () -> check.atCheckArea() && check.platform == null,
                    HunterPortalCheckTree.fallback("PLATFORM", new Sequence("anchor-crossing-in-air",
                        new HunterBeginStage(check, "PLATFORM"),
                        HunterBoxTree.anchorInAir(check.route, check.drop, sensors -> overTrail(check, sensors), sensors -> cutDue(check, sensors),
                            () -> check.reuse != null && check.drop.prediction != null
                                && HunterAirDrop.solidStand(check.route.world, check.drop.prediction.cell().up()), new HunterAwaitPortalStand(check),
                            key -> new Sequence("note-crossing-anchor", new HunterNotePlacedBlock(check, key), new HunterNoteStanding(check, key)))),
                        shiftOrAbort(check, "PLATFORM", failure))),
                guard("target-unchosen", () -> check.target == null,
                    HunterPortalCheckTree.fallback("CHOOSE", new Sequence("choose-air-crossing",
                        new HunterBeginStage(check, "CHOOSE"), new Timeout(step, new HunterChooseCrossingTarget(check))),
                        shiftOrAbort(check, "CHOOSE", failure))),
                guard("crossing-point-not-reached", () -> true,
                    HunterPortalCheckTree.fallback("NAVIGATE", new Sequence("navigate-crossing-in-air",
                        new HunterBeginStage(check, "NAVIGATE"), new Timeout(step, navigate(check, failure))), shiftOrAbort(check, "NAVIGATE", failure))))));
    }

    private static Node navigate(HunterCheckContext check, HunterCheckRecord.Result failure) {
        HunterWatchAirFlight flight = new HunterWatchAirFlight(check.route);
        HunterAirApproach approach = new HunterAirApproach(check.route, () -> check.target);
        return new Sequence("reach-air-crossing-point",
            new HunterAimAirApproach(approach),
            EquipmentTree.prepareHeld(new InventoryLayout(check.route.world),
                stack -> GliderSwap.isChestPiece(stack) && !stack.willBreakNextUse(), 7, check.route.outputs, check.route.journal),
            new ReactiveSelector("fly-to-air-point",
                new Guard(new Condition("predicted-anchor-ready", sensors -> cutDue(check, sensors)),
                    HunterPortalCheckTree.fallback("ARRIVAL", new HunterNoteCheckArea(check), fail(check, "ARRIVAL", failure))),
                new Guard(new Condition("crossing-target-without-cut", sensors -> !cutDue(check, sensors)
                    && missedCut(approach, sensors, flight)),
                    HunterPortalCheckTree.fallback("NAVIGATE", new Fail(FailureCode.UNREACHABLE, "air crossing passed its target or stopped before cutting"),
                        shiftOrAbort(check, "NAVIGATE", failure))),
                new Guard(new Condition("fly-to-crossing", sensors -> !missedCut(approach, sensors, flight)),
                    HunterPortalCheckTree.fallback("NAVIGATE", new Parallel("fly-and-predict-portal-drop", ParallelPolicy.ALL, RestartPolicy.ONCE,
                        HunterTravelTree.airborne(check.route, approach), flight, new HunterAimPortalDrop(check)),
                        shiftOrAbort(check, "NAVIGATE", failure)))));
    }

    static boolean missedCut(HunterAirApproach approach, Sensors sensors, HunterWatchAirFlight flight) {
        return !sensors.gliding() || approach.passed(sensors) || flight.stopped();
    }

    static Node recover(HunterCheckContext check) {
        return HunterAirDropTree.recover(check.route, check.drop, () -> check.platform != null ? check.platform : check.drop.anchor, () -> check.stand);
    }

    static Node fail(HunterCheckContext check, String stage, HunterCheckRecord.Result result) {
        return new Sequence("recover-before-check-failure", recover(check), new HunterMarkCheckFailed(check, stage, result));
    }

    static Node persistFailed(HunterCheckContext check) {
        return new Sequence("recover-before-persistence-failure", recover(check), new HunterMarkPersistFailed(check));
    }

    static Node end(HunterRoute route) {
        return new Deferred("recover-before-crossing-finalization", () -> new Timeout(4800, route.skip == null ? new Succeed()
            : new Sequence("recover-and-end-crossing", recover(route.skip), new HunterEndCrossing(route))));
    }

    static Node frameFailure(HunterCheckContext check, HunterCheckRecord.Result failure) {
        return new Sequence("recover-before-frame-failure", recover(check), new Selector("abort-after-frame-started",
            new Sequence("shift-before-frame-started", new Condition("no-frame-block-placed", sensors -> check.site == null
                || check.site.frame().stream().noneMatch(check.placed::contains)), shiftOrAbort(check, "BUILD", failure)),
            new HunterMarkCheckFailed(check, "BUILD", check.returning() ? HunterCheckRecord.Result.FAILED_RETURN : HunterCheckRecord.Result.FAILED_PLACEMENT)));
    }

    static Node shiftOrAbort(HunterCheckContext check, String stage, HunterCheckRecord.Result failure) {
        return new Sequence("recover-before-crossing-retry", recover(check), new Selector("shift-or-abort(" + stage + ")",
            new Sequence("shift-in-air", new Condition("crossing-attempts-left", sensors -> check.attempt + 1 < CROSSING_ATTEMPTS),
                new HunterNoteCrossingShift(check)), new HunterMarkCheckFailed(check, stage, failure)));
    }

    private static Guard guard(String name, BooleanSupplier fact, Node child) {
        return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child);
    }

    static boolean overTrail(HunterCheckContext check, Sensors sensors) {
        BlockPos drop = HunterAwaitAnchor.dropCell(sensors);
        return new HunterTrailChunks().era(check.route.runtime.regions().grid(check.originDimension), check.originDimension,
            drop.getX() >> 4, drop.getZ() >> 4).trail();
    }

    static boolean cutDue(HunterCheckContext check, Sensors sensors) {
        if (check.target == null || !sensors.gliding() || !HunterAirDrop.safeToCut(check.route, sensors)) return false;
        if (check.reuse == null) return Math.hypot(check.target.getX() + 0.5 - sensors.x(), check.target.getZ() + 0.5 - sensors.z()) <= AIR_DISTANCE;
        return check.reuseShape != null && acceptedAnchor(HunterAirDrop.predict(check.route, sensors).cell(), check.stand, check.normal);
    }

    static boolean acceptedAnchor(BlockPos anchor, BlockPos stand, Direction normal) {
        if (anchor == null || stand == null || normal == null || anchor.getY() != stand.getY() - 1) return false;
        int dx = anchor.getX() - stand.getX();
        int dz = anchor.getZ() - stand.getZ();
        int forward = dx * normal.getOffsetX() + dz * normal.getOffsetZ();
        return forward >= 0 && forward <= 2 && Math.abs(dx * normal.getOffsetZ() - dz * normal.getOffsetX()) <= 1;
    }

    static BlockPos stand(HunterPortalShape portal, double x, double z) {
        Direction normal = normal(portal, x, z);
        double along = portal.along() == Direction.EAST ? x - portal.base().getX() : z - portal.base().getZ();
        int column = Math.clamp((int) Math.round(along - 0.5), 0, portal.width() - 1);
        return portal.base().offset(normal).offset(portal.along(), column);
    }

    static Direction normal(HunterPortalShape portal, double x, double z) {
        Direction normal = portal.along().rotateYClockwise();
        double side = (x - portal.base().getX() - 0.5) * normal.getOffsetX()
            + (z - portal.base().getZ() - 0.5) * normal.getOffsetZ();
        return side >= 0 ? normal : normal.getOpposite();
    }

    static String portalKey(HunterDimension dimension, HunterPortal portal) { return dimension + ":" + portal.id(); }
    static BlockPos portalPoint(HunterPortal portal) { return BlockPos.ofFloored(portal.x(), portal.y(), portal.z()); }

    static HunterPortal choosePortal(HunterGrid grid, HunterDimension dimension, HunterCheckPoint source,
                                     Set<String> failed, HunterTrailChunks trail) {
        if (grid == null) return null;
        int cx = source.block().getX() >> 4;
        int cz = source.block().getZ() >> 4;
        return grid.portalIndex.query(cx - REUSE_CHUNKS - 1, cz - REUSE_CHUNKS - 1, cx + REUSE_CHUNKS + 1, cz + REUSE_CHUNKS + 1).stream()
            .filter(portal -> portal.source() == HunterPortal.Source.OBSERVED || portal.source() == HunterPortal.Source.OWN)
            .filter(portal -> !failed.contains(portalKey(dimension, portal)))
            .filter(portal -> portalDistance(source, portal) <= REUSE_CHUNKS)
            .filter(portal -> trailDistance(grid, dimension, portal, trail) <= 2)
            .min(Comparator.comparingDouble((HunterPortal portal) -> portalDistance(source, portal))
                .thenComparing(Comparator.comparingLong(HunterPortal::seenAt).reversed()).thenComparing(HunterPortal::id)).orElse(null);
    }

    static double portalDistance(HunterCheckPoint source, HunterPortal portal) {
        return Math.hypot(source.x() - portal.x(), source.z() - portal.z()) / 16;
    }

    static double trailDistance(HunterGrid grid, HunterDimension dimension, HunterPortal portal, HunterTrailChunks trail) {
        int cx = (int) Math.floor(portal.x() / 16);
        int cz = (int) Math.floor(portal.z() / 16);
        double distance = Double.POSITIVE_INFINITY;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            if (Math.hypot(dx, dz) <= 2 && trail.era(grid, dimension, cx + dx, cz + dz).trail()) distance = Math.min(distance, Math.hypot(dx, dz));
        }
        return distance;
    }

    static BlockPos shiftTarget(HunterGrid grid, HunterDimension dimension, BlockPos source, List<BlockPos> tried,
                                double heading, int y, HunterTrailChunks trail) {
        BlockPos best = null;
        boolean bestForward = false;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) {
            double distance = Math.hypot(dx, dz);
            if (distance > 6) continue;
            int x = (source.getX() >> 4) + dx;
            int z = (source.getZ() >> 4) + dz;
            if (!trail.era(grid, dimension, x, z).trail()
                || tried.stream().anyMatch(pos -> Math.hypot(x - (pos.getX() >> 4), z - (pos.getZ() >> 4)) < 2)) continue;
            boolean forward = dx * Math.cos(heading) + dz * Math.sin(heading) > 0;
            if (best == null || forward && !bestForward || forward == bestForward && distance < bestDistance) {
                best = new BlockPos(x * 16 + 8, y, z * 16 + 8);
                bestForward = forward;
                bestDistance = distance;
            }
        }
        return best;
    }
}
