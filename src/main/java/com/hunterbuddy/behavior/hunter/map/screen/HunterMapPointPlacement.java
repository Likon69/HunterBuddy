package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.function.BooleanSupplier;
import java.util.function.LongPredicate;
import java.util.function.Supplier;

public final class HunterMapPointPlacement {
    public enum Status { IDLE, PLACING, OUTSIDE_CORRIDOR }
    public enum Result { INACTIVE, OUTSIDE_CORRIDOR, ADDED }
    public interface Edits {
        HunterMapVisits.Placement add(long cell);
        HunterMapVisits.Placement remove(long cell);
    }

    private final Supplier<HunterDimension> dimension;
    private final BooleanSupplier editable;
    private final LongPredicate corridor;
    private final Edits visits;
    private Status status = Status.IDLE;
    private HunterDimension placingIn;

    public HunterMapPointPlacement(Supplier<HunterDimension> dimension, BooleanSupplier editable, LongPredicate corridor, Edits visits) {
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
    }

    public void cancel() { status = Status.IDLE; placingIn = null; }

    public void refresh() { if (!active()) cancel(); }

    public Result place(long cell) {
        if (!active()) { cancel(); return Result.INACTIVE; }
        if (!corridor.test(cell)) { status = Status.OUTSIDE_CORRIDOR; return Result.OUTSIDE_CORRIDOR; }
        visits.add(cell);
        status = Status.PLACING;
        return Result.ADDED;
    }

    public void remove(HunterDimension owner, long cell) {
        if (editable.getAsBoolean() && owner == dimension.get()) visits.remove(cell);
    }
}
