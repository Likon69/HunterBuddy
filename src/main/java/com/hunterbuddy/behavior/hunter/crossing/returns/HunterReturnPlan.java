package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingZone;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import net.minecraft.util.math.BlockPos;

public final class HunterReturnPlan {
    public enum Kind { PORTAL, GROUND, ARRIVAL }

    public record Point(Kind kind, long cell, double distance) {}

    record Spot(HunterDimension dimension, double x, double z, boolean solid) {}

    record Target(HunterCrossing crossing, double arrivalX, double arrivalZ) {}

    record Decision(HunterReturnPlacement.Way way, HunterPortal known, double chunksToArrival, double chunksToPortal) {}

    private HunterReturnPlan() {}

    static Decision decide(HunterRoute route, Spot spot, Target target) {
        double toArrival = Math.hypot(spot.x() - target.arrivalX(), spot.z() - target.arrivalZ()) / 16;
        HunterPortal known = spot.dimension() == HunterDimension.OVERWORLD
            ? HunterReturnPortals.nearestTo(route, spot.dimension(), spot.x() / 16, spot.z() / 16, toArrival) : null;
        double toPortal = known == null ? toArrival : Math.hypot(known.x() - spot.x(), known.z() - spot.z()) / 16;
        boolean deepHere = HunterCrossingZone.mode(HunterDimension.NETHER, (int) Math.floor(spot.x() / 8), (int) Math.floor(spot.z() / 8)) == HunterCrossingZone.Mode.DEEP_NETHER;
        int limit = route.settings().integer("return-arrival-chunks");
        HunterReturnPlacement.Way way = HunterReturnPlacement.choose(HunterReturnPlacement.Situation.of(spot.dimension(), target.crossing(),
            new HunterReturnPlacement.Reach(toPortal, limit), spot.solid()).inDeepNether(deepHere));
        return new Decision(way, known, toArrival, toPortal);
    }

    static Target target(HunterCrossing crossing) { return new Target(crossing, crossing.destination().x(), crossing.destination().z()); }

    static boolean dryHere(HunterRoute route) { return HunterGroundBelow.drySolidAt(route.world(), route.world().feet()); }

    public static Point of(HunterRoute route, HunterDimension arrival, long endCell, long arrivalPortalCell) {
        double endX = HunterCell.x(endCell) * 16 + 8, endZ = HunterCell.z(endCell) * 16 + 8;
        HunterCrossing crossing = route.passageZones().openCrossing();
        Target target = crossing != null ? target(crossing) : new Target(null, HunterCell.x(arrivalPortalCell) * 16 + 8, HunterCell.z(arrivalPortalCell) * 16 + 8);
        Decision decision = decide(route, new Spot(arrival, endX, endZ, route.session().dimension() == arrival && dryAt(route, endCell)), target);
        if (decision.way() == HunterReturnPlacement.Way.IN_PLACE) return new Point(Kind.GROUND, endCell, 0);
        HunterPortal portal = decision.known();
        long cell = portal == null ? arrivalPortalCell : HunterCell.key((int) Math.floor(portal.x() / 16), (int) Math.floor(portal.z() / 16));
        return new Point(decision.chunksToPortal() <= route.settings().integer("return-arrival-chunks") && portal != null ? Kind.PORTAL : Kind.ARRIVAL, cell, distance(cell, endCell));
    }

    public static long arrivalPortalCell(HunterCrossing crossing) {
        return HunterCell.key((int) Math.floor(crossing.destination().x() / 16), (int) Math.floor(crossing.destination().z() / 16));
    }

    private static boolean dryAt(HunterRoute route, long cell) {
        BlockPos column = new BlockPos(HunterCell.x(cell) * 16 + 8, 0, HunterCell.z(cell) * 16 + 8);
        if (!route.world().loaded(column)) return false;
        return HunterGroundBelow.drySolidAt(route.world(), new BlockPos(column.getX(), route.world().terrainTopY(column) + 1, column.getZ()));
    }

    private static double distance(long a, long b) { return Math.hypot(HunterCell.x(a) - HunterCell.x(b), HunterCell.z(a) - HunterCell.z(b)); }
}
