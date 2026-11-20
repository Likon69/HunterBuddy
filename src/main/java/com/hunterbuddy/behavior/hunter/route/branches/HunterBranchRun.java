package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.following.HunterTrailProgressTracker;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAcquisition;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterCourse;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.following.HunterModernTrail;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import net.minecraft.util.math.BlockPos;

public final class HunterBranchRun {
    private final HunterAcquisition acquisition;
    private final HunterRunState runState;
    private final HunterTrailProgressTracker trailProgressTracker;
    private final HunterNavigation navigation;
    private final HunterRouteSession session;
    private final HunterPlayerView player;
    private final HunterRouteRuntime runtime;

    private HunterModernTrail modernTrail;
    private HunterFrontier branchFrontier;
    private HunterSegment segment;
    private HunterFrontier frontier;
    private boolean frontierExhausted;
    private String lineReach;
    private boolean legRefused;
    private Long lastKnown;
    private BlockPos returnToTrail;
    private double heading;


    public String branchIdentity(HunterGrid grid) {
        if (segment != null) return segment.id();
        String engaged = grid == null ? null : grid.trailMap().engaged();
        return engaged != null && grid.segments().containsKey(engaged) ? engaged : null;
    }

    public boolean publicLegRefused() { return legRefused; }

    public boolean traceLost() {
        return following() && modernTrail == null && this.trailProgressTracker.trailGainAt() >= 0
            && this.runState.routeTick() - this.trailProgressTracker.trailGainAt() >= this.trailProgressTracker.trailProgressTicks();
    }

    public boolean frontierChosen() { return frontier != null; }

    public boolean branchOnHighway() { return following() && segment != null && this.navigation.highways().follows(this.session.dimension(), segment,
        this.navigation.tuning()); }

    public boolean following() { return lastKnown != null && this.acquisition.anchorReturn() == null && !frontierChosen(); }

    public boolean frontiersExhausted() { return noCurrentBranch() && frontierExhausted; }

    public double acquisitionHeading() { return this.acquisition.startingHeading() == null ? this.heading() : this.acquisition.startingHeading(); }

    public boolean keepsRestoredSegment() { return this.segment().era() == ChunkEra.OLD_112 && this.navigation.trailChunks().follows(this.segment().era()); }

    public void noteTrailProgress(TickContext ctx) {
        if (this.lastKnown() == null || this.frontierChosen()) return;
        this.trailProgressTracker.noteTrailProgress(ctx, modernTrail);
    }

    public boolean noBranch() { return true; }

    public boolean noCurrentBranch() { return lastKnown == null && !frontierChosen(); }

    public HunterBranchState branchState(boolean crossingSelected) {
        return new HunterBranchState(this.acquisition.acquired(), segment, heading, lastKnown, frontier, modernTrail == null ? 0 : modernTrail.followed(),
            modernTrail == null ? null : modernTrail.snapshot(this.runState.clockTick()), savedAt(crossingSelected), this.trailProgressTracker.trailProgress());
    }

    private Long savedAt(boolean crossingSelected) {
        boolean cannotSaveBranch = (!following() || crossingSelected || !this.player.present()
            || HunterDimension.from(this.player.dimensionKey()) != this.session.dimension());
        if (cannotSaveBranch) return null;
        return HunterCell.key(this.navigation.x(), this.navigation.z());
    }

    void beginLineReach(HunterFrontier branch) {
        lineReach = branch.id();
        this.runtime.log("OFF_TRAIL_EXCEPTION_ENTERED reason=BRANCH_REACH branch=" + branch.id() + " dim=" + this.session.dimension());
    }

    boolean lineReachActive() { return lineReach != null; }

    void endLineReach() {
        if (lineReach == null) return;
        this.runtime.log("OFF_TRAIL_EXCEPTION_EXITED reason=BRANCH_REACH branch=" + lineReach);
        lineReach = null;
    }

    public ChunkEra era() {
        HunterGrid grid = this.runtime.regions().grid();
        int old = 0;
        int modern = 0;
        for (long anchor : this.acquisition.eraAnchors()) {
            ChunkEra era = this.navigation.era(grid, this.session.dimension(), HunterCell.x(anchor), HunterCell.z(anchor));
            if (era == ChunkEra.OLD_112) old++;
            if (era == ChunkEra.MODERN_STORED) modern++;
        }
        if (old != modern) return old > modern ? ChunkEra.OLD_112 : ChunkEra.MODERN_STORED;
        return lastKnown != null && this.navigation.era(grid, this.session.dimension(), HunterCell.x(lastKnown), HunterCell.z(lastKnown)) == ChunkEra.MODERN_STORED
            ? ChunkEra.MODERN_STORED : ChunkEra.OLD_112;
    }

    public BlockPos returnToTrail() { return returnToTrail; }

    public void clearReturnToTrail() { returnToTrail = null; }

    public boolean returnToTrailDue() { return returnToTrail != null; }

    public boolean branchPresent() { return segment != null || lastKnown != null; }

    public String branchLabel() { return segment != null ? segment.id() : lastKnown != null ? "last-known" : "none"; }

    public String stage() {
        if (this.acquisition.returningToAnchor()) return "RETURN";
        if (this.frontierChosen()) return "TRANSIT";
        return this.following() ? "FOLLOW" : "SELECT";
    }

    public String operationPosition() {
        HunterGrid grid = this.runtime.regions().grid();
        return " branch=" + (grid == null ? "none" : grid.trailMap().engaged()) + " cursor=" + (grid == null ? 0 : grid.trailMap().cursor());
    }

    public HunterFrontier frontier() { return frontier; }

    public boolean frontierExhausted() { return frontierExhausted; }

    public double heading() { return heading; }

    public Long lastKnown() { return lastKnown; }

    public boolean legRefused() { return legRefused; }

    public HunterModernTrail modernTrail() { return modernTrail; }

    public HunterSegment segment() { return segment; }

    void rememberFrontier(HunterFrontier value) { branchFrontier = value; }

    public void chooseFrontier(HunterFrontier value) { frontier = value; }

    void exhaustFrontiers() { frontierExhausted = true; }

    public void reopenFrontiers() { frontierExhausted = false; }

    public void followHeading(double value) { heading = value; }

    public void noteLastKnown(Long value) { lastKnown = value; }

    public void refuseLeg() { legRefused = true; }

    void clearLegRefusal() { legRefused = false; }

    public void planReturnToTrail(BlockPos value) { returnToTrail = value; }

    HunterFrontier branchFrontier() { return branchFrontier; }

    void forget() {
        returnToTrail = null;
        branchFrontier = null;
        segment = null;
        modernTrail = null;
        lastKnown = null;
        frontier = null;
        legRefused = false;
    }

    void adopt(HunterSegment segment, double heading, Long lastKnown, HunterFrontier frontier) {
        this.segment = segment;
        this.heading = heading;
        this.lastKnown = lastKnown;
        this.frontier = frontier;
    }

    void follow(HunterSegment segment, double heading, Long lastKnown, HunterModernTrail modernTrail) {
        this.segment = segment;
        this.heading = heading;
        this.lastKnown = lastKnown;
        this.modernTrail = modernTrail;
    }

    void noteModernTrail(HunterModernTrail trail) { modernTrail = trail; }

    void noteSegment(HunterSegment value) { segment = value; }

    public HunterBranchRun(HunterAcquisition acquisition, HunterRunState runState, HunterTrailProgressTracker trailProgressTracker, HunterNavigation navigation, HunterRouteSession session, HunterPlayerView player, HunterSettings settings, HunterRouteRuntime runtime, double heading) {
        this.acquisition = acquisition;
        this.runState = runState;
        this.trailProgressTracker = trailProgressTracker;
        this.navigation = navigation;
        this.session = session;
        this.player = player;
        this.runtime = runtime;
        this.heading = heading;
    }

}
