package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.List;

public final class HunterMapView {
    private static final int LOCAL_TANGENT_CELLS = 5;
    enum EndState { FOLLOW, WAIT, CLOSED, CORRIDOR, OFF_BRANCH }
    private final HunterTrailMap map;
    private final HunterTrailMap.Tip tip;
    private final HunterGroundPoint player;
    private final List<Long> onward;
    private final List<HunterTrailBranch> branches;
    private final HunterTrailMap.View perception;
    private final HunterTrailExclusions exclusions;
    private final double heading;
    private final double highwayDistance;
    private final EndState state;

    record Input(HunterGrid grid, HunterDimension dimension, HunterNavigation navigation, HunterGroundPoint player) {}
    record Policy(double heading, int follow, HunterTrailExclusions exclusions) {}

    HunterMapView(Input input, Policy policy) {
        map = input.grid().trailMap;
        map.residentRegions(input.grid().regions.keySet());
        player = input.player();
        heading = policy.heading();
        highwayDistance = new HunterHighways().distance(input.dimension(), player.x() * 16, player.z() * 16);
        HunterTrailMap.Branch branch = map.engage(player, heading);
        perception = new HunterTrailMap.View(input.grid(), input.dimension(), input.navigation(), policy.exclusions());
        exclusions = policy.exclusions();
        HunterTrailMap.Tip observed = branch == null ? null : map.readTip(perception);
        if (observed != null && map.onward(policy.follow()).size() <= 2
            && player.distanceTo(HunterPolyline.point(observed.cell())) <= 1.5) {
            HunterTrailMap.Branch next = map.continuation(observed, policy.exclusions(), policy.heading());
            if (next != null) { map.enter(next, observed.cell(), observed.tangent()); observed = map.readTip(perception); }
        }
        tip = observed;
        List<Long> candidate = map.onward(policy.follow());
        onward = policy.exclusions().permitted(candidate);
        branches = tip == null ? List.of() : map.exits(tip, policy.exclusions()).stream().map(exit -> {
            List<Long> line = map.oriented(exit, tip.cell());
            return new HunterTrailBranch(line.getLast(), HunterPolyline.tangent(line), line.size(), false);
        }).toList();
        state = state(candidate, policy.exclusions());
        publishFrontiers(input, policy.exclusions());
        input.grid().saveMapChanges();
    }

    List<Long> flightLine(int chunks) {
        List<Long> line = new ArrayList<>(exclusions.permitted(map.onward(chunks)));
        if (tip != null && !line.isEmpty() && line.getLast() == tip.cell() && line.size() <= chunks) {
            HunterTrailMap.Branch next = map.continuation(tip, exclusions, heading);
            if (next != null) for (long cell : exclusions.permitted(map.oriented(next, tip.cell()))) {
                if (line.size() > chunks) break;
                if (line.getLast() != cell) line.add(cell);
            }
        }
        List<Long> loaded = new ArrayList<>();
        int gap = 0;
        int maximumGap = Math.max(1, (int) Math.ceil(map.width() / 2));
        for (long cell : line) {
            HunterCellKnowledge knowledge = perception.knowledge(cell);
            if (knowledge.open()) break;
            if (!knowledge.trail()) {
                if (++gap > maximumGap) break;
                continue;
            }
            gap = 0;
            if (map.followed(cell, map.width())) {
                if (!loaded.isEmpty()) break;
                continue;
            }
            loaded.add(cell);
        }
        return List.copyOf(loaded);
    }

    private EndState state(List<Long> candidate, HunterTrailExclusions exclusions) {
        if (map.offBranch()) return EndState.OFF_BRANCH;
        if (onward.size() != candidate.size()) return EndState.CORRIDOR;
        if (!flightLine(Math.max(2, onward.size())).isEmpty()) return EndState.FOLLOW;
        if (tip == null) return EndState.WAIT;
        long next = HunterCell.key(HunterCell.x(tip.cell()) + (int) Math.round(Math.cos(tip.tangent())),
            HunterCell.z(tip.cell()) + (int) Math.round(Math.sin(tip.tangent())));
        if (!exclusions.allowedStep(tip.cell(), next)) return EndState.CORRIDOR;
        return tip.closed() && branches.isEmpty() ? EndState.CLOSED : EndState.WAIT;
    }

    private void publishFrontiers(Input input, HunterTrailExclusions exclusions) {
        if (tip == null) return;
        for (HunterTrailMap.Branch exit : map.exits(tip, exclusions)) {
            List<Long> line = map.oriented(exit, tip.cell());
            String id = exit.id() + (line.getFirst().equals(exit.line().getFirst()) ? ":A" : ":B");
            if (input.grid().traversed.contains(exit.id()) || input.grid().frontier.containsKey(id)) continue;
            input.grid().putFrontier(new HunterFrontier(id, "", exit.id(), line.getFirst(),
                HunterPolyline.tangent(line.subList(0, Math.min(LOCAL_TANGENT_CELLS, line.size()))), 1, System.currentTimeMillis()));
        }
    }

    EndState state() { return state; }
    String branchId() { return map.engaged(); }
    double cursor() { return map.cursor(); }
    public List<Long> unseenProbes() { return tip == null ? List.of() : tip.rays().stream().filter(HunterTrailMap.Ray::open).map(HunterTrailMap.Ray::last).distinct().toList(); }
    public boolean waitingUnseenAhead() { return state == EndState.WAIT; }
    public Long anchor() { return onward.isEmpty() ? null : onward.getFirst(); }
    public Long cap() { return state == EndState.CORRIDOR && !onward.isEmpty() ? onward.getLast() : tip == null ? null : tip.cell(); }
    HunterViewEnd end() { return cap() == null ? null : new HunterViewEnd(cap(), state == EndState.CORRIDOR ? map.tangent() : tip.tangent()); }
    public Long target() { return onward.isEmpty() ? null : state == EndState.OFF_BRANCH ? onward.get(Math.min(4, onward.size() - 1)) : onward.getLast(); }
    public boolean lost() { return onward.isEmpty(); }
    public int chunkX() { return (int) Math.floor(player.x()); }
    public int chunkZ() { return (int) Math.floor(player.z()); }
    public double trailHeading() { return heading; }
    public double averageHeading() { return map.tangent(); }
    public double highwayDistance() { return highwayDistance; }
    public boolean onlyTowardHighway() { return state == EndState.CORRIDOR; }
    public List<HunterTrailBranch> branches() { return branches; }
    public HunterTrailBranch chosen() { return lost() ? null : new HunterTrailBranch(target(), averageHeading(), onward.size(), false); }
    public String cause() { return state.name(); }
    public int depth() { return onward.size(); }
    public boolean straight() { return onward.size() > 1 && HunterPolyline.simplify(onward).size() == 2; }
    public double targetHeading() { return averageHeading(); }
    public boolean around() { return false; }
    public boolean strict() { return true; }
    public List<HunterTrailBranch> otherBranches() { return branches; }
    public boolean hasVisibleContinuation() { return state == EndState.FOLLOW; }
    public boolean unseenAhead() { return state == EndState.WAIT; }
    boolean endAtBorder() { return state == EndState.WAIT; }
    String probeOrigin() { return "branch-tip:" + branchId(); }
    boolean trailAhead() { return map.trailAhead(); }
    boolean closed() { return tip != null && tip.closed() && branches.isEmpty(); }
    public HunterEndCause endCause() { return state == EndState.CORRIDOR ? HunterEndCause.CORRIDOR : closed() ? HunterEndCause.OFF_TRAIL : HunterEndCause.CONTINUES; }
}
