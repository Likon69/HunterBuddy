package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

final class HunterCourse {
    static final int NONE = -1;
    private static final int KEPT_BEHIND_CELLS = 32;
    private final List<Long> cells = new ArrayList<>();
    private final Set<Long> members = new HashSet<>();
    private int index;
    private String branch;
    private boolean endOpen;
    private boolean continuing;

    boolean empty() { return cells.isEmpty(); }
    boolean belongsTo(String id) { return Objects.equals(branch, id); }
    boolean contains(long cell) { return members.contains(cell); }
    long end() { return cells.getLast(); }
    int size() { return cells.size(); }
    int index() { return index; }
    boolean continuing() { return continuing; }
    double tangent() { return HunterPolyline.tangent(cells); }
    List<Long> ahead(int last) { return List.copyOf(cells.subList(index, last + 1)); }

    void seed(String id, long cell) {
        clear();
        cells.add(cell);
        members.add(cell);
        branch = id;
        endOpen = true;
    }

    void clear() {
        cells.clear();
        members.clear();
        index = 0;
        continuing = false;
    }

    void extend(List<Long> chain, boolean open) {
        cells.addAll(chain);
        members.addAll(chain);
        endOpen = open;
    }

    void judge() { continuing = cellsAhead() || endOpen; }

    private boolean cellsAhead() { return index < cells.size() - 1; }

    void advance(HunterGroundPoint player) {
        while (index + 1 < cells.size() && distance(index + 1, player) < distance(index, player)) index++;
        trim();
    }

    private double distance(int at, HunterGroundPoint player) { return HunterPolyline.point(cells.get(at)).distanceTo(player); }

    int goal(HunterGroundPoint player, double risk) {
        for (int i = cells.size() - 1; i > index; i--) if (HunterPolyline.point(cells.get(i)).distanceTo(player) > risk) return i;
        return NONE;
    }

    boolean near(HunterGroundPoint player, double reach) {
        for (int i = index; i < cells.size(); i++) if (HunterPolyline.point(cells.get(i)).distanceTo(player) <= reach) return true;
        return false;
    }

    boolean beside(long cell, double reach) {
        if (cells.size() < 2) return false;
        HunterPolyline.Projection projection = HunterPolyline.project(cells, HunterPolyline.point(cell));
        return projection.cursor() < cells.size() - 1 && projection.distance() <= reach;
    }

    private void trim() {
        int drop = index - KEPT_BEHIND_CELLS;
        if (drop <= 0) return;
        List<Long> dropped = cells.subList(0, drop);
        dropped.forEach(members::remove);
        dropped.clear();
        index -= drop;
    }
}
