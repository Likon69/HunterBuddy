package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineVisitStore;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineVisits;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class HunterMapVisits implements HunterMapPointPlacement.Edits {
    public enum Placement {
        QUEUED("queued"), STORED("stored");

        public final String label;

        Placement(String label) { this.label = label; }
    }

    private final String server;
    private final Supplier<HunterDimension> dimension;
    private final BooleanSupplier lineHere;
    private final BooleanSupplier lineThere;
    private final Consumer<HunterMapOrders.Order> orders;
    private final Runnable stored;
    private final Supplier<Set<Long>> lineVisits;

    HunterMapVisits(String server, Supplier<HunterDimension> dimension, BooleanSupplier lineHere, BooleanSupplier lineThere,
                    Consumer<HunterMapOrders.Order> orders, Runnable stored) {
        this(server, dimension, lineHere, lineThere, orders, stored, Set::of);
    }

    HunterMapVisits(String server, Supplier<HunterDimension> dimension, BooleanSupplier lineHere, BooleanSupplier lineThere,
                    Consumer<HunterMapOrders.Order> orders, Runnable stored, Supplier<Set<Long>> lineVisits) {
        this.lineVisits = lineVisits;
        this.server = server;
        this.dimension = dimension;
        this.lineHere = lineHere;
        this.lineThere = lineThere;
        this.orders = orders;
        this.stored = stored;
    }

    public static HunterMapVisits forMap(String server, Supplier<HunterDimension> dimension) {
        return new HunterMapVisits(server, dimension, () -> HunterAtlasMaps.atlas(server, dimension.get()).lineHere(),
            () -> HunterAtlasMaps.atlas(server, dimension.get()).lineThere(), order -> HunterMapOrders.place(server, order),
            () -> showStored(server, dimension.get()), () -> HunterAtlasMaps.atlas(server, dimension.get().opposite()).visits());
    }

    static void showStored(String server, HunterDimension dimension) {
        HunterAtlasMaps.atlas(server, dimension).visits(new HashSet<>(HunterLineVisitStore.cells(server, dimension)));
    }

    public Placement add(long cell) { return place(HunterMapOrders.Kind.ADD_VISIT, cell); }

    public Placement remove(long cell) { return place(HunterMapOrders.Kind.REMOVE_VISIT, cell); }

    public void refreshStored() { if (!lineHere.getAsBoolean() && !lineThere.getAsBoolean()) stored.run(); }

    private List<Long> lineCells(HunterMapOrders.Kind kind, long cell) {
        if (kind == HunterMapOrders.Kind.REMOVE_VISIT) {
            double factor = dimension.get().project(1);
            List<Long> exact = lineVisits.get().stream().filter(point -> HunterLineVisits.original(point, factor) == cell).toList();
            if (!exact.isEmpty()) return exact;
        }
        return List.of(HunterLineVisits.projected(cell, dimension.get().project(1)));
    }

    private Placement place(HunterMapOrders.Kind kind, long cell) {
        if (lineHere.getAsBoolean()) {
            orders.accept(new HunterMapOrders.Order(kind, List.of(), dimension.get(), cell));
            return Placement.QUEUED;
        }
        if (lineThere.getAsBoolean()) {
            for (long target : lineCells(kind, cell)) orders.accept(new HunterMapOrders.Order(kind, List.of(), dimension.get().opposite(), target));
            return Placement.QUEUED;
        }
        if (kind == HunterMapOrders.Kind.ADD_VISIT) HunterLineVisitStore.add(server, dimension.get(), cell);
        else HunterLineVisitStore.remove(server, dimension.get(), cell);
        stored.run();
        return Placement.STORED;
    }
}
