package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterMapVisitNumbers;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapPointPlacement;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.LongPredicate;
import java.util.function.Supplier;

public final class HunterMapPointsPanel implements HunterMapSidePanel {
    private static final int POINTS_PER_PAGE = 3;
    private final Supplier<List<HunterMapVisitNumbers.Point>> points;
    private final HunterMapPointPlacement placement;
    private final BooleanSupplier editable;
    private final LongPredicate automatic;
    private int page;

    public HunterMapPointsPanel(Supplier<List<HunterMapVisitNumbers.Point>> points, HunterMapPointPlacement placement, BooleanSupplier editable, LongPredicate automatic) {
        this.points = points;
        this.placement = placement;
        this.editable = editable;
        this.automatic = automatic;
    }

    @Override public String title() { return "Look points (" + points.get().size() + ")"; }

    @Override public String icon() { return "P"; }

    @Override public Look look() { return Look.ROW; }

    @Override public Runnable add() { return placement.status() == HunterMapPointPlacement.Status.IDLE ? placement::begin : null; }

    @Override public boolean visible() { return editable.getAsBoolean(); }

    @Override
    public List<HunterMapPanelRow> rows() {
        if (!visible()) return List.of();
        List<HunterMapVisitNumbers.Point> shown = points.get();
        page = Math.min(page, Math.max(0, (shown.size() - 1) / POINTS_PER_PAGE));
        List<HunterMapPanelRow> rows = new ArrayList<>();
        switch (placement.status()) {
            case IDLE -> rows.add(HunterMapPanelRow.button("Add a look point", placement::begin));
            case PLACING, OUTSIDE_CORRIDOR -> {
                rows.add(HunterMapPanelRow.text(placement.status() == HunterMapPointPlacement.Status.PLACING
                    ? "Click the band to add points" : "Choose a cell in the band", HunterMapPanelRow.WARM));
                rows.add(HunterMapPanelRow.button("Done placing points", placement::cancel));
            }
        }
        if (shown.isEmpty()) rows.add(HunterMapPanelRow.text("No look points", HunterMapPanelRow.DIM));
        HunterDimension owner = placement.dimension();
        int first = page * POINTS_PER_PAGE, end = Math.min(shown.size(), first + POINTS_PER_PAGE);
        if (shown.size() > POINTS_PER_PAGE) {
            var navigation = new ArrayList<HunterMapPanelRow.Button>();
            navigation.add(HunterMapPanelRow.button("<", page > 0 ? this::previous : null, page > 0 ? HunterMapButtonStyle.SECONDARY : HunterMapButtonStyle.DISABLED));
            navigation.add(HunterMapPanelRow.button(">", end < shown.size() ? this::next : null, end < shown.size() ? HunterMapButtonStyle.SECONDARY : HunterMapButtonStyle.DISABLED));
            rows.add(new HunterMapPanelRow.Controls("Page " + (page + 1) + " / " + ((shown.size() + POINTS_PER_PAGE - 1) / POINTS_PER_PAGE), navigation));
        }
        for (HunterMapVisitNumbers.Point point : shown.subList(first, end)) {
            if (automatic.test(point.cell())) rows.add(HunterMapPanelRow.text(point.number() + ". Automatic visit (hunter portal)", HunterMapPanelRow.DIM));
            else rows.add(new HunterMapPanelRow.Controls(point.number() + ". Look point", List.of(HunterMapPanelRow.button("Remove", () -> placement.remove(owner, point.cell())))));
        }
        return List.copyOf(rows);
    }

    private void previous() { page = Math.max(0, page - 1); }

    private void next() { page++; }
}
