package com.hunterbuddy.behavior.hunter.memory.session;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchState;
import com.hunterbuddy.behavior.hunter.route.orders.HunterExplorationArea;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

public final class HunterRouteSession {
    private final HunterRouteRuntime runtime;

    private HunterDimension dimension;
    private HunterExplorationArea area;
    private HunterExplorationArea suspendedArea;
    private long areaRevision;
    private long inspectionRevision;
    private final Map<HunterDimension, HunterBranchState> branches = new EnumMap<>(HunterDimension.class);
    private boolean stateRestored;
    private boolean dataSuspended;
    private long suspendedRevision;
    private long suspendedCell;
    private String suspendedSegment;


    public HunterDimension dimension() { return dimension; }

    public HunterExplorationArea area() { return area; }

    public BooleanSupplier withoutArea(BooleanSupplier condition) {
        return () -> area == null && condition.getAsBoolean();
    }

    public HunterExplorationArea savedArea() { return area != null ? area : suspendedArea; }

    public void suspendArea(HunterExplorationArea value) {
        suspendedArea = java.util.Objects.requireNonNull(value);
        area = null;
        areaRevision++;
    }

    public long inspectionRevision() { return inspectionRevision; }

    public long areaRevision() { return areaRevision; }

    public boolean outsideArea(HunterDimension world, long cell) {
        return area != null && (area.dimension() != world || !area.contains(cell));
    }

    public void installArea(HunterExplorationArea value) {
        inspectionRevision++;
        resumeArea(value);
    }

    public void resumeArea(HunterExplorationArea value) {
        area = java.util.Objects.requireNonNull(value);
        suspendedArea = null;
        areaRevision++;
    }

    public void cancelArea() {
        if (savedArea() != null) inspectionRevision++;
        suspendedArea = null;
        if (area == null) return;
        area = null;
        areaRevision++;
    }

    public boolean pilotStatePending() { return !stateRestored; }

    public String groupExclusion() { return dataSuspended ? suspendedSegment : null; }

    public boolean memoryLoaded() { return runtime.regions().memory() != null; }




    public HunterBranchState savedBranch() { return branches.get(dimension); }

    public void noteDataSuspended(boolean value) { dataSuspended = value; }

    public boolean stateRestored() { return stateRestored; }

    public void suspend(long revision, long cell, String segment) {
        suspendedCell = cell;
        suspendedSegment = segment;
        suspendedRevision = revision;
    }

    public boolean dataSuspended() { return dataSuspended; }

    public long suspendedRevision() { return suspendedRevision; }

    public long suspendedCell() { return suspendedCell; }

    public void rememberBranch(HunterBranchState state) { branches.put(dimension, state); }
    public void enter(HunterDimension dimension) { this.dimension = dimension; }

    public void restoreBranches(Map<HunterDimension, HunterBranchState> saved) {
        branches.clear();
        branches.putAll(saved);
    }

    public void markRestored() { stateRestored = true; }

    public Map<HunterDimension, HunterBranchState> branchesSnapshot() { return new EnumMap<>(branches); }


    public HunterRouteSession(HunterRouteRuntime runtime) {
        this.runtime = runtime;
    }

}
