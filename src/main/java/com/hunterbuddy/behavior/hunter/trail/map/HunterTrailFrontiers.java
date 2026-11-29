package com.hunterbuddy.behavior.hunter.trail.map;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterDiagnostics;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.Branch;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.Junction;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.Port;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.Tip;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.View;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailExclusions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class HunterTrailFrontiers {
    private static final int LOCAL_TANGENT_CELLS = 5;

    private static final int FRONT_SCAN_CHUNKS = 12;
    private static final int TIP_FRONT_LOG_TICKS = 20;

    private final Map<String, Long> frontierOrder = new LinkedHashMap<>();
    private long nextFrontier;

    private final Map<String, Long> frontierRegions = new HashMap<>();

    private long tipFrontLoggedAt = -TIP_FRONT_LOG_TICKS;

    private final HunterTrailGraph geometry;
    private final HunterTrailCursor cursorState;

    HunterTrailFrontiers(HunterTrailGraph geometry, HunterTrailCursor cursorState) {
        this.geometry = geometry;
        this.cursorState = cursorState;
    }

    void enqueue(HunterFrontier frontier) {
        String key = frontier.segment().isEmpty() ? frontier.id() : frontier.segment();
        frontierOrder.computeIfAbsent(key, id -> ++nextFrontier);
        Branch branch = geometry.branchTable().get(key);
        frontierRegions.put(key, branch == null ? HunterRegion.key(HunterCell.x(frontier.target()), HunterCell.z(frontier.target())) : branch.owner());
    }

    long order(String id) { return frontierOrder.getOrDefault(id, Long.MAX_VALUE); }

    Map<String, Long> queueOf(long region) {
        Map<String, Long> queue = new LinkedHashMap<>();
        frontierOrder.forEach((id, ticket) -> {
            Branch branch = geometry.branchTable().get(id);
            if (branch != null && branch.owner() == region || frontierRegions.getOrDefault(id, Long.MIN_VALUE) == region) queue.put(id, ticket);
        });
        return queue;
    }

    void restoreQueue(Map<String, Long> saved, long region) {
        if (saved != null) saved.forEach((id, ticket) -> {
            frontierOrder.putIfAbsent(id, ticket);
            frontierRegions.putIfAbsent(id, region);
        });
        nextFrontier = frontierOrder.values().stream().mapToLong(Long::longValue).max().orElse(nextFrontier);
    }

    void forgetRegion(long region) {
        for (String id : frontierRegions.entrySet().stream().filter(entry -> entry.getValue() == region).map(Map.Entry::getKey).toList()) {
            frontierRegions.remove(id);
            frontierOrder.remove(id);
        }
    }

    void forgetFrontier(String id) { frontierOrder.remove(id); frontierRegions.remove(id); }

    void publishObservedFrontiers(View view, Branch branch, Tip tip) {
        List<Long> line = cursorState.directionValue(cursorState.engaged()) > 0 ? branch.line() : branch.line().reversed();
        int reach = Math.min(64, HunterTipReader.lobeReach(branch.width()) + 1);
        HunterEntryBand entry = new HunterEntryBand(view, line, branch.width());
        Set<Long> pending = new HashSet<>();
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            if (Math.hypot(dx, dz) > reach) continue;
            long cell = HunterCell.key(HunterCell.x(tip.cell()) + dx, HunterCell.z(tip.cell()) + dz);
            if (geometry.index().owner(cell) != null || cursorState.followed(cell, branch.width()) || !view.knowledge(cell).trail()
                || view.exclusions().forbidden(cell) || entry.contains(cell)) continue;
            pending.add(cell);
        }
        while (!pending.isEmpty()) {
            long anchor = pending.stream().mapToLong(Long::longValue).min().orElseThrow();
            Set<Long> component = HunterTrailSeed.component(anchor, new HunterTrailSeed.Reach(tip.cell(), reach), pending::contains);
            pending.removeAll(component);
            if (view.grid().frontier().values().stream().anyMatch(frontier -> component.contains(frontier.target()))) continue;
            long target = component.stream().max(Comparator.comparingDouble((Long cell) -> HunterPolyline.distance(tip.cell(), cell))
                .thenComparingLong(Long::longValue)).orElseThrow();
            double heading = Math.atan2(HunterCell.z(target) - HunterCell.z(tip.cell()), HunterCell.x(target) - HunterCell.x(tip.cell()));
            HunterTrailSeed.Fit fit = HunterTrailSeed.fit(component, heading);
            view.grid().putFrontier(new HunterFrontier("observed-trail:" + anchor, "", "", target,
                fit == null ? heading : fit.direction().sense(), 1, System.currentTimeMillis()));
        }
    }

    void logFront(View view, List<Long> line, int grown) {
        long cap = line.getLast();
        double tangent = HunterPolyline.tangent(line);
        if (!Double.isFinite(tangent)) return;
        int trail = 0, pending = 0, unknown = 0, other = 0, farthest = 0, flown = 0, counted = 0;
        for (int dx = -FRONT_SCAN_CHUNKS; dx <= FRONT_SCAN_CHUNKS; dx++) for (int dz = -FRONT_SCAN_CHUNKS; dz <= FRONT_SCAN_CHUNKS; dz++) {
            double along = dx * Math.cos(tangent) + dz * Math.sin(tangent);
            if (along <= 0) continue;
            long ahead = HunterCell.key(HunterCell.x(cap) + dx, HunterCell.z(cap) + dz);
            counted++;
            if (view.grid().wasFlown(ahead)) flown++;
            switch (view.knowledge(ahead).state()) {
                case TRAIL -> { trail++; farthest = Math.max(farthest, (int) Math.round(along)); }
                case PENDING -> pending++;
                case UNKNOWN -> unknown++;
                default -> other++;
            }
        }
        if (HunterDiagnostics.on() && geometry.logTick() - tipFrontLoggedAt >= TIP_FRONT_LOG_TICKS) {
            tipFrontLoggedAt = geometry.logTick();
            geometry.log().accept("TIP_FRONT grown=" + grown + " trailAhead=" + trail + " farthestTrail=" + farthest
                + " pending=" + pending + " unknown=" + unknown + " other=" + other + " flown=" + flown + " counted=" + counted);
        }
    }

    void publishSearchExits(Branch parent, HunterTipSearch.Result search) {
        if (!parent.line().contains(search.split())) return;
        List<Port> ports = new ArrayList<>();
        ports.add(new Port(parent.id(), search.split()));
        int number = 0;
        for (List<Long> path : search.exits()) {
            List<Long> cells = new ArrayList<>(path);
            if (cells.size() < 2 || cells.getFirst() != search.split()) continue;
            if (cells.stream().skip(1).allMatch(cell -> cursorState.followed(cell, parent.width()))) continue;
            String id = parent.id() + ":fork:" + search.split() + ":" + number++;
            Branch exit = new Branch(id, parent.id(), cells, parent.width());
            if (!geometry.isResident(exit.owner())) continue;
            if (!geometry.branchTable().containsKey(exit.id())) geometry.putBranch(exit);
            ports.add(new Port(exit.id(), search.split()));
        }
        if (ports.size() > 1) geometry.putJunction(new Junction("junction:" + search.split(), search.split(), ports));
    }

    List<Long> oriented(Branch branch, long entrance) {
        return HunterPolyline.distance(branch.line().getFirst(), entrance) <= HunterPolyline.distance(branch.line().getLast(), entrance)
            ? branch.line() : branch.line().reversed();
    }

    List<Branch> exits(Tip tip, HunterTrailExclusions exclusions) {
        if (tip == null) return List.of();
        Set<String> connected = geometry.junctionsFor(cursorState.engaged()).stream().map(geometry.junctionTable()::get)
            .filter(junction -> junction.ports().stream().anyMatch(port -> port.branch().equals(cursorState.engaged()) && port.cell() == tip.cell()))
            .flatMap(junction -> junction.ports().stream()).map(Port::branch).collect(java.util.stream.Collectors.toSet());
        return connected.stream().filter(id -> !id.equals(cursorState.engaged())).map(geometry.branchTable()::get).filter(java.util.Objects::nonNull)
            .filter(branch -> {
                List<Long> line = oriented(branch, tip.cell());
                return line.size() > 1 && exclusions.allowedStep(tip.cell(), line.getFirst())
                    && exclusions.allowedStep(line.getFirst(), line.get(1)) && !exclusions.towardHighway(line)
                    && line.stream().skip(1).anyMatch(cell -> !cursorState.followed(cell, branch.width()));
            }).toList();
    }

    Branch continuation(Tip tip, HunterTrailExclusions exclusions, double preferredHeading) {
        if (tip.rays().getFirst().open() && tip.rays().getFirst().cells().isEmpty()) return null;
        List<Branch> exits = exits(tip, exclusions);
        if (exits.isEmpty()) return null;
        double best = exits.stream().mapToDouble(branch -> deviation(tip, branch)).min().orElseThrow();
        return exits.stream().filter(branch -> deviation(tip, branch) <= best + Math.toRadians(2))
            .min(Comparator.comparingDouble(branch -> headingDeviation(branch, tip.cell(), preferredHeading))).orElseThrow();
    }

    private double headingDeviation(Branch branch, long entrance, double heading) {
        List<Long> line = oriented(branch, entrance);
        double tangent = HunterPolyline.tangent(line.subList(0, Math.min(LOCAL_TANGENT_CELLS, line.size())));
        return Math.abs(Math.IEEEremainder(tangent - heading, 2 * Math.PI));
    }

    private double deviation(Tip tip, Branch branch) {
        List<Long> line = oriented(branch, tip.cell());
        double tangent = HunterPolyline.tangent(line.subList(0, Math.min(LOCAL_TANGENT_CELLS, line.size())));
        return Math.abs(Math.IEEEremainder(tangent - tip.tangent(), 2 * Math.PI));
    }
}
