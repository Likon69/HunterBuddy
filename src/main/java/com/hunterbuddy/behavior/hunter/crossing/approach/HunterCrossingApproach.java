package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingHold;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchChoice;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkipMemory;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineRun;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterKnownPaths;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.Comparator;
import net.minecraft.util.math.BlockPos;

public final class HunterCrossingApproach {
    private final HunterLineRun lineRun;
    private final HunterSkipMemory skipMemory;
    private final HunterPassageZones passageZones;
    private final HunterBranchChoice choice;
    private final HunterBranchRun branch;
    private final HunterCrossingHold hold;
    private final HunterNavigation navigation;
    private final HunterRouteSession session;
    private final HunterRunState runState;
    private final HunterPlayerView player;
    private final HunterSettings settings;
    private final HunterRouteRuntime runtime;

    private Long approachKey;
    private HunterNode approachNode;
    private HunterCrossing approachCrossing;
    private BlockPos approachPoint;


    public boolean crossingApproachDue() {
        if (this.hold.stayAfterUserCrossing() || this.hold.held() || this.lineRun.lineActive()) return false;
        if (approachKey != null) return true;
        BlockPos point = crossingApproachPoint();
        if (point == null) return false;
        long key = HunterCell.key(point.getX() >> 4, point.getZ() >> 4);
        HunterGrid grid = this.runtime.regions().grid();
        if (!Double.isFinite(this.navigation.travelDistance(grid, this.player.x() / 16, this.player.z() / 16, key))) return false;
        return !approachReached(point, key);
    }

    boolean approachReached(BlockPos point, long key) {
        double safe = this.settings.integer("portal-stage-seconds") * this.settings.decimal("transit-min-speed") / 2;
        return Math.hypot(point.getX() - this.player.x(), point.getZ() - this.player.z()) <= safe
            && this.navigation.paths().straight(this.runtime.regions().grid(), this.session.dimension(), this.player.x() / 16, this.player.z() / 16, key);
    }

    BlockPos crossingApproachPoint() {
        if (this.hold.stayAfterUserCrossing() || !this.branch.noCurrentBranch()) return null;
        if (approachKey != null) return lockedApproachPoint();
        if (this.skipMemory.crossingPostponed()) return null;
        HunterNode node = crossingApproachNode();
        if (node != null) return approachPoint(node);
        HunterCrossing crossing = !this.hold.crossingRefused() && this.branch.frontierExhausted() ? this.passageZones.openCrossing() : null;
        return crossing == null ? null : crossing.destination().block();
    }

    private HunterNode crossingApproachNode() {
        HunterNode node = this.skipMemory.best();
        return node == null && !this.hold.crossingRefused() && this.branch.frontierExhausted() ? this.skipMemory.lateBest() : node;
    }

    private BlockPos approachPoint(HunterNode node) {
        return new BlockPos((int) Math.floor(node.x()), this.player.feet().getY(), (int) Math.floor(node.z()));
    }

    void startApproach() {
        approachNode = crossingApproachNode();
        approachCrossing = approachNode == null && !this.hold.crossingRefused() && this.branch.frontierExhausted() ? this.passageZones.openCrossing() : null;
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
        if (this.hold.crossingRefused() || approachPoint == null) return null;
        boolean approachInvalid = (approachNode != null && (approachNode.skip() != null || approachNode.dimension() != this.session.dimension()
            || approachNode.late() && !this.branch.frontierExhausted()));
        if (approachInvalid) return null;
        if (approachCrossing != null && !approachCrossing.equals(this.passageZones.openCrossing())) return null;
        HunterKnownPaths.Travel travel = this.navigation.paths().current();
        boolean travelInvalid = (travel == null || travel.target() != approachKey || travel.dimension() != this.session.dimension()
            || !this.runState.endCandidate().isEmpty());
        if (travelInvalid) return approachPoint;
        double x = this.player.x() / 16;
        double z = this.player.z() / 16;
        double remaining = travel.remaining(x, z);
        HunterNode replacement = this.skipMemory.skipsStream().filter(node -> node.dimension() == this.session.dimension() && node.skip() == null && !node.late())
            .filter(node -> approachNode == null || !node.id().equals(approachNode.id()))
            .filter(node -> Math.hypot(node.x() / 16 - x, node.z() / 16 - z) < remaining)
            .filter(node -> this.navigation.knownLine(this.runtime.regions().grid(), this.session.dimension(), x, z, HunterCell.key(node.chunkX(), node.chunkZ())))
            .min(Comparator.comparingDouble(node -> Math.hypot(node.x() / 16 - x, node.z() / 16 - z))).orElse(null);
        if (replacement != null) {
            long previous = approachKey;
            approachNode = replacement;
            approachCrossing = null;
            approachPoint = approachPoint(replacement);
            approachKey = HunterCell.key(replacement.chunkX(), replacement.chunkZ());
            double straight = Math.hypot(replacement.x() / 16 - x, replacement.z() / 16 - z);
            this.runtime.log("APPROACH_SWITCH from=" + HunterCell.x(previous) + "," + HunterCell.z(previous)
                + " to=" + replacement.chunkX() + "," + replacement.chunkZ() + " remaining=" + remaining + " straight=" + straight);
            this.navigation.paths().forget();
        }
        return approachPoint;
    }

    public int approachBudgetTicks() {
        BlockPos point = crossingApproachPoint();
        double blocks = point == null ? 0 : this.navigation.travelDistance(this.runtime.regions().grid(), this.player.x() / 16, this.player.z() / 16,
            HunterCell.key(point.getX() >> 4, point.getZ() >> 4)) * 16;
        int ticks = this.choice.budgetTicks(blocks);
        this.runtime.log("APPROACH_BUDGET blocks=" + blocks + " ticks=" + ticks);
        return ticks;
    }

    public boolean crossingApproachActive() { return approachKey != null; }

    public Long approachKey() { return approachKey; }

    public HunterCrossingApproach(HunterLineRun lineRun, HunterSkipMemory skipMemory, HunterPassageZones passageZones,
                                  HunterBranchChoice choice, HunterBranchRun branch, HunterCrossingHold hold, HunterNavigation navigation,
                                  HunterRouteSession session, HunterRunState runState, HunterPlayerView player, HunterSettings settings,
                                  HunterRouteRuntime runtime) {
        this.lineRun = lineRun;
        this.skipMemory = skipMemory;
        this.passageZones = passageZones;
        this.choice = choice;
        this.branch = branch;
        this.hold = hold;
        this.navigation = navigation;
        this.session = session;
        this.runState = runState;
        this.player = player;
        this.settings = settings;
        this.runtime = runtime;
    }

}
