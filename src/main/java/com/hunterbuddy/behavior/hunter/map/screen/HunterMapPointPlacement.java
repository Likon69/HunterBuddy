package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class HunterMapPointPlacement {
    private static final long NONE = Long.MIN_VALUE;
    private static final long REFUSAL_MARK_MS = 1000;
    public enum Status { IDLE, PLACING, OUTSIDE_CORRIDOR }
    public enum Result { INACTIVE, OUTSIDE_CORRIDOR, ADDED }
    public interface Corridor {
        boolean contains(long cell);
        String describe(long cell);
    }

    public interface Edits {
        HunterMapVisits.Placement add(long cell);
        HunterMapVisits.Placement remove(long cell);
    }

    private final Supplier<HunterDimension> dimension;
    private final BooleanSupplier editable;
    private final Corridor corridor;
    private final Edits visits;
    private final Consumer<String> log;
    private Status status = Status.IDLE;
    private HunterDimension placingIn;
    private long clickedCell = NONE;
    private long refusedCell = NONE;
    private long refusedAtMs;

    public HunterMapPointPlacement(Supplier<HunterDimension> dimension, BooleanSupplier editable, Corridor corridor, Edits visits, Consumer<String> log) {
        this.log = log;
        this.dimension = dimension;
        this.editable = editable;
        this.corridor = corridor;
        this.visits = visits;
    }

    public HunterDimension dimension() { return dimension.get(); }

    public boolean active() { return status != Status.IDLE && editable.getAsBoolean() && placingIn == dimension.get(); }

    public Status status() { return active() ? status : Status.IDLE; }

    public void begin() {
        if (!editable.getAsBoolean()) return;
        placingIn = dimension.get();
        status = Status.PLACING;
        log.accept("MAP_POINT_MODE state=begin dim=" + placingIn);
    }

    public void cancel() { cancel("cancel"); }

    private void cancel(String reason) {
        if (status != Status.IDLE) log.accept("MAP_POINT_MODE state=" + reason + " dim=" + placingIn);
        status = Status.IDLE;
        placingIn = null;
        clickedCell = NONE;
    }

    public void refresh() { if (!active()) cancel("expired"); }

    public String message() {
        return status() == Status.OUTSIDE_CORRIDOR ? "OUTSIDE THE BAND - click inside it | Esc: done" : "PLACING LOOK POINTS - click the band | Esc: done";
    }

    public boolean refusalVisible(long nowMs) { return refusedCell != NONE && nowMs - refusedAtMs <= REFUSAL_MARK_MS; }

    public long refusedCell() { return refusedCell; }

    public boolean hasClickedCell() { return active() && clickedCell != NONE; }

    public long clickedCell() { return clickedCell; }

    public Result place(long cell) {
        if (!active()) {
            log.accept("MAP_POINT_CLICK mode=idle result=refused reason=inactive dim=" + dimension.get() + " cell=" + HunterCell.x(cell) + "," + HunterCell.z(cell));
            cancel("expired");
            return Result.INACTIVE;
        }
        clickedCell = cell;
        if (!corridor.contains(cell)) {
            status = Status.OUTSIDE_CORRIDOR;
            refusedCell = cell;
            refusedAtMs = System.currentTimeMillis();
            log.accept("MAP_POINT_CLICK mode=placing result=refused reason=outside-corridor dim=" + placingIn + " cell=" + HunterCell.x(cell) + "," + HunterCell.z(cell)
                + " " + corridor.describe(cell));
            return Result.OUTSIDE_CORRIDOR;
        }
        HunterMapVisits.Placement placement = visits.add(cell);
        status = Status.PLACING;
        log.accept("MAP_POINT_CLICK mode=placing result=placed reason=" + placement.label + " dim=" + placingIn + " cell=" + HunterCell.x(cell) + "," + HunterCell.z(cell));
        return Result.ADDED;
    }

    public void remove(HunterDimension owner, long cell) {
        if (editable.getAsBoolean() && owner == dimension.get()) visits.remove(cell);
    }
}
