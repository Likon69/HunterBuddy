package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingZone;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterAscentColumn;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import net.minecraft.util.math.BlockPos;

public final class HunterReturnPlan {
    public enum Kind { PORTAL, GROUND, ARRIVAL }

    public record Point(Kind kind, long cell, double distance) {}

    record Spot(HunterDimension dimension, double x, double z) {}

    record Target(HunterCrossing crossing, double arrivalX, double arrivalZ) {}

    record Decision(HunterReturnPlacement.Way way, HunterPortal known, double chunksToArrival, double chunksToPortal) {}

    static final double ABSURD_ARRIVAL_CHUNKS = 4000;

    private HunterReturnPlan() {}

    static boolean transferSettled(HunterRoute route, HunterDimension expected) {
        HunterDimension real = HunterDimension.from(route.player().dimensionKey());
        return settled(route.session().dimension(), real, expected, route.player().loadedRadiusOne());
    }

    static boolean settled(HunterDimension session, HunterDimension real, HunterDimension expected, boolean loaded) {
        return session == real && real == expected && loaded;
    }

    private static void noteAbsurdArrival(HunterRoute route, Spot spot, Target target, double toArrival) {
        if (toArrival <= ABSURD_ARRIVAL_CHUNKS || target.crossing() == null
            || !route.crossingRun().crossingHold().firstAbsurdArrival(target.crossing().id())) return;
        route.runtime().log("RETURN_ARRIVAL_DISTANCE_ABSURD crossing=" + target.crossing().id() + " session=" + spot.dimension()
            + " real=" + HunterDimension.from(route.player().dimensionKey()) + " target=" + target.crossing().to() + " chunks=" + Math.round(toArrival));
    }

    static Decision decide(HunterRoute route, Spot spot, Target target) {
        return decide(route, spot, target, false);
    }

    static Decision decideForPlayer(HunterRoute route, Target target) {
        Spot player = new Spot(route.session().dimension(), route.player().x(), route.player().z());
        return decide(route, player, target, arrivalPortalUnderCover(route, target));
    }

    private static Decision decide(HunterRoute route, Spot spot, Target target, boolean underCover) {
        double toArrival = Math.hypot(spot.x() - target.arrivalX(), spot.z() - target.arrivalZ()) / 16;
        noteAbsurdArrival(route, spot, target, toArrival);
        int limit = route.settings().integer("return-arrival-chunks");
        boolean launchedHere = target.crossing() != null && target.crossing().synthetic() && route.lineRun().launchedHere();
        HunterPortal known = spot.dimension() == HunterDimension.OVERWORLD
            ? HunterReturnPortals.nearestTo(route, spot.dimension(), spot.x() / 16, spot.z() / 16, launchedHere ? limit : toArrival) : null;
        double toPortal = known != null ? Math.hypot(known.x() - spot.x(), known.z() - spot.z()) / 16 : launchedHere ? Double.POSITIVE_INFINITY : toArrival;
        boolean deepHere = HunterCrossingZone.mode(HunterDimension.NETHER, (int) Math.floor(spot.x() / 8), (int) Math.floor(spot.z() / 8)) == HunterCrossingZone.Mode.DEEP_NETHER;
        HunterReturnPlacement.Way way = HunterReturnPlacement.choose(HunterReturnPlacement.Situation.of(spot.dimension(), target.crossing(),
            new HunterReturnPlacement.Reach(toPortal, limit, underCover)).inDeepNether(deepHere));
        return new Decision(way, known, toArrival, toPortal);
    }

    private static boolean arrivalPortalUnderCover(HunterRoute route, Target target) {
        HunterPortalShape frame = target.crossing() == null ? null : HunterPortalShape.nearby(route.world(), target.crossing().destination().block());
        return frame != null && feetAboveFrame(route, frame) && HunterAscentColumn.coveredUpTo(route.world(), frame.base(), frameTop(frame) + 1, route.world().feet().getY());
    }

    private static boolean feetAboveFrame(HunterRoute route, HunterPortalShape frame) { return route.world().feet().getY() > frameTop(frame); }

    private static int frameTop(HunterPortalShape frame) { return frame.base().getY() + frame.height(); }

    static Target target(HunterCrossing crossing) { return new Target(crossing, crossing.destination().x(), crossing.destination().z()); }

    static boolean dryHere(HunterRoute route) { return HunterGroundBelow.drySolidAt(route.world(), route.world().feet()); }

    public static Point of(HunterRoute route, HunterDimension arrival, long endCell, long arrivalPortalCell) {
        double endX = HunterCell.x(endCell) * 16 + 8, endZ = HunterCell.z(endCell) * 16 + 8;
        HunterCrossing crossing = route.passageZones().openCrossing();
        Target target = crossing != null ? target(crossing) : new Target(null, HunterCell.x(arrivalPortalCell) * 16 + 8, HunterCell.z(arrivalPortalCell) * 16 + 8);
        Decision decision = decide(route, new Spot(arrival, endX, endZ), target);
        if (decision.way() == HunterReturnPlacement.Way.IN_PLACE) return new Point(Kind.GROUND, endCell, 0);
        HunterPortal portal = decision.known();
        long cell = portal == null ? arrivalPortalCell : HunterCell.key((int) Math.floor(portal.x() / 16), (int) Math.floor(portal.z() / 16));
        return new Point(decision.chunksToPortal() <= route.settings().integer("return-arrival-chunks") && portal != null ? Kind.PORTAL : Kind.ARRIVAL, cell, distance(cell, endCell));
    }

    public static long arrivalPortalCell(HunterCrossing crossing) {
        return HunterCell.key((int) Math.floor(crossing.destination().x() / 16), (int) Math.floor(crossing.destination().z() / 16));
    }

    private static double distance(long a, long b) { return Math.hypot(HunterCell.x(a) - HunterCell.x(b), HunterCell.z(a) - HunterCell.z(b)); }
}
