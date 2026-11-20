package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class HunterCourse {
    private static final int KEPT_BEHIND_CELLS = 32;
    private static final int PROJECTION_WINDOW_CELLS = 4;
    private final List<Long> cells = new ArrayList<>();
    private final Set<Long> members = new HashSet<>();
    private int index;
    private String branch;
    private boolean endOpen;
    private boolean continuing;

    public boolean empty() { return cells.isEmpty(); }
    public boolean belongsTo(String id) { return Objects.equals(branch, id); }
    public String branchId() { return branch; }
    public boolean contains(long cell) { return members.contains(cell); }
    public long end() { return cells.getLast(); }
    public int index() { return index; }
    public List<Long> line() { return List.copyOf(cells); }
    public boolean continuing() { return continuing; }
    boolean endOpen() { return endOpen; }
    List<Long> ahead(int last) { return List.copyOf(cells.subList(index, last + 1)); }

    public void seed(String id, long cell) {
        clear();
        cells.add(cell);
        members.add(cell);
        branch = id;
        endOpen = true;
    }

    public void rebind(String id) { branch = id; }

    void clear() {
        cells.clear();
        members.clear();
        index = 0;
        continuing = false;
    }

    public void extend(List<Long> chain, boolean open) {
        cells.addAll(chain);
        members.addAll(chain);
        endOpen = open;
    }

    public List<Long> cutBack(int count) {
        int keep = Math.max(1, cells.size() - count);
        List<Long> tail = new ArrayList<>(cells.subList(keep, cells.size()));
        tail.forEach(members::remove);
        cells.subList(keep, cells.size()).clear();
        index = Math.min(index, cells.size() - 1);
        return tail;
    }

    public void restore(List<Long> tail, int formerIndex) {
        cells.addAll(tail);
        members.addAll(tail);
        index = formerIndex;
    }

    public void judge() { continuing = cellsAhead() || endOpen; }

    private boolean cellsAhead() { return index < cells.size() - 1; }

    void advance(HunterGroundPoint player) {
        int last = Math.min(cells.size() - 1, index + PROJECTION_WINDOW_CELLS);
        if (last > index) index += (int) HunterPolyline.project(cells.subList(index, last + 1), player).cursor();
        trim();
    }

    public void advance(HunterGroundPoint player, double halfWidth) {
        int last = Math.min(cells.size() - 1, index + PROJECTION_WINDOW_CELLS);
        HunterPolyline.Projection local = HunterPolyline.project(cells.subList(index, last + 1), player);
        if (local.distance() > halfWidth + 1) {
            HunterPolyline.Projection joined = HunterPolyline.project(cells.subList(index, cells.size()), player);
            if (joined.distance() <= halfWidth) index += (int) joined.cursor();
        }
        advance(player);
    }

    public boolean beside(long cell, double reach) {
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
