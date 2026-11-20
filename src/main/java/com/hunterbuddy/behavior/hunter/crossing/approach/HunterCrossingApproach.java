package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterKnownPaths;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.Comparator;
import net.minecraft.util.math.BlockPos;

public final class HunterCrossingApproach {
    private final HunterRoute route;
    private Long approachKey;
    private HunterNode approachNode;
    private HunterCrossing approachCrossing;
    private BlockPos approachPoint;

    public HunterCrossingApproach(HunterRoute route) { this.route = route; }

    public boolean crossingApproachDue() {
        if (route.crossingRun().crossingHold().stayAfterUserCrossing() || route.crossingRun().crossingHold().held() || route.lineRun().lineActive()) return false;
        if (approachKey != null) return true;
        BlockPos point = crossingApproachPoint();
        if (point == null) return false;
        long key = HunterCell.key(point.getX() >> 4, point.getZ() >> 4);
        HunterGrid grid = route.runtime().regions().grid();
        if (!Double.isFinite(route.navigation().travelDistance(grid, route.player().x() / 16, route.player().z() / 16, key))) return false;
        return !approachReached(point, key);
    }

    boolean approachReached(BlockPos point, long key) {
        double safe = route.settings().integer("portal-stage-seconds") * route.settings().decimal("transit-min-speed") / 2;
        return Math.hypot(point.getX() - route.player().x(), point.getZ() - route.player().z()) <= safe
            && route.navigation().paths().straight(route.runtime().regions().grid(), route.session().dimension(), route.player().x() / 16, route.player().z() / 16, key);
    }

    BlockPos crossingApproachPoint() {
        if (route.crossingRun().crossingHold().stayAfterUserCrossing() || !route.branch().noCurrentBranch()) return null;
        if (approachKey != null) return lockedApproachPoint();
        if (route.skipMemory().crossingPostponed()) return null;
        HunterNode node = crossingApproachNode();
        if (node != null) return approachPoint(node);
        HunterCrossing crossing = !route.crossingRun().crossingHold().crossingRefused() && route.branch().frontierExhausted() ? route.passageZones().openCrossing() : null;
        return crossing == null ? null : crossing.destination().block();
    }

    private HunterNode crossingApproachNode() {
        HunterNode node = route.skipMemory().best();
        return node == null && !route.crossingRun().crossingHold().crossingRefused() && route.branch().frontierExhausted() ? route.skipMemory().lateBest() : node;
    }

    private BlockPos approachPoint(HunterNode node) {
        return new BlockPos((int) Math.floor(node.x()), route.player().feet().getY(), (int) Math.floor(node.z()));
    }

    void startApproach() {
        approachNode = crossingApproachNode();
        approachCrossing = approachNode == null && !route.crossingRun().crossingHold().crossingRefused() && route.branch().frontierExhausted() ? route.passageZones().openCrossing() : null;
        approachPoint = approachNode != null ? approachPoint(approachNode) : approachCrossing == null ? null : approachCrossing.destination().block();
        approachKey = approachPoint == null ? null : HunterCell.key(approachPoint.getX() >> 4, approachPoint.getZ() >> 4);
    }

    void finishApproach() {
        approachKey = null;
        approachNode = null;
        approachCrossing = null;
        approachPoint = null;
    }

    private BlockPos lockedApproachPoint() {
        if (route.crossingRun().crossingHold().crossingRefused() || approachPoint == null) return null;
        boolean approachInvalid = (approachNode != null && (approachNode.skip() != null || approachNode.dimension() != route.session().dimension()
            || approachNode.late() && !route.branch().frontierExhausted()));
        if (approachInvalid) return null;
        if (approachCrossing != null && !approachCrossing.equals(route.passageZones().openCrossing())) return null;
        HunterKnownPaths.Travel travel = route.navigation().paths().current();
        boolean travelInvalid = (travel == null || travel.target() != approachKey || travel.dimension() != route.session().dimension()
            || !route.runState().endCandidate().isEmpty());
        if (travelInvalid) return approachPoint;
        double x = route.player().x() / 16;
        double z = route.player().z() / 16;
        double remaining = travel.remaining(x, z);
        HunterNode replacement = route.skipMemory().skipsStream().filter(node -> node.dimension() == route.session().dimension() && node.skip() == null && !node.late())
            .filter(node -> approachNode == null || !node.id().equals(approachNode.id()))
            .filter(node -> Math.hypot(node.x() / 16 - x, node.z() / 16 - z) < remaining)
            .filter(node -> route.navigation().knownLine(route.runtime().regions().grid(), route.session().dimension(), x, z, HunterCell.key(node.chunkX(), node.chunkZ())))
            .min(Comparator.comparingDouble(node -> Math.hypot(node.x() / 16 - x, node.z() / 16 - z))).orElse(null);
        if (replacement != null) {
            long previous = approachKey;
            approachNode = replacement;
            approachCrossing = null;
            approachPoint = approachPoint(replacement);
            approachKey = HunterCell.key(replacement.chunkX(), replacement.chunkZ());
            double straight = Math.hypot(replacement.x() / 16 - x, replacement.z() / 16 - z);
            route.runtime().log("APPROACH_SWITCH from=" + HunterCell.x(previous) + "," + HunterCell.z(previous)
                + " to=" + replacement.chunkX() + "," + replacement.chunkZ() + " remaining=" + remaining + " straight=" + straight);
            route.navigation().paths().forget();
        }
        return approachPoint;
    }

    public int approachBudgetTicks() {
        BlockPos point = crossingApproachPoint();
        double blocks = point == null ? 0 : route.navigation().travelDistance(route.runtime().regions().grid(), route.player().x() / 16, route.player().z() / 16,
            HunterCell.key(point.getX() >> 4, point.getZ() >> 4)) * 16;
        int ticks = route.choice().budgetTicks(blocks);
        route.runtime().log("APPROACH_BUDGET blocks=" + blocks + " ticks=" + ticks);
        return ticks;
    }

    public boolean crossingApproachActive() { return approachKey != null; }

    public Long approachKey() { return approachKey; }
}
