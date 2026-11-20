package com.hunterbuddy.behavior.hunter.memory.session;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchState;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.EnumMap;
import java.util.Map;

public final class HunterRouteSession {
    private final HunterRouteRuntime runtime;

    private HunterDimension dimension;
    private final Map<HunterDimension, HunterBranchState> branches = new EnumMap<>(HunterDimension.class);
    private boolean stateRestored;
    private boolean dataSuspended;
    private long suspendedRevision;
    private long suspendedCell;
    private String suspendedSegment;


    public HunterDimension dimension() { return dimension; }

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

    public void rememberBranch(HunterDimension dimension, HunterBranchState state) { branches.put(dimension, state); }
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
