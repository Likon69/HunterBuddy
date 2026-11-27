package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterMapVisitNumbers;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapPointPlacement;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public final class HunterMapPointsPanel implements HunterMapSidePanel {
    private static final int POINTS_PER_PAGE = 3;
    private final Supplier<List<HunterMapVisitNumbers.Point>> points;
    private final HunterMapPointPlacement placement;
    private final BooleanSupplier editable;
    private int page;

    public HunterMapPointsPanel(Supplier<List<HunterMapVisitNumbers.Point>> points, HunterMapPointPlacement placement, BooleanSupplier editable) {
        this.points = points;
        this.placement = placement;
        this.editable = editable;
    }

    @Override public String title() { return "Points"; }

    @Override public String icon() { return "P"; }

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
                    ? "Click in the search band" : "Choose a cell in the band", HunterMapPanelRow.WARM));
                rows.add(HunterMapPanelRow.button("Cancel placement", placement::cancel));
            }
        }
        if (shown.isEmpty()) rows.add(HunterMapPanelRow.text("No look points", HunterMapPanelRow.DIM));
        HunterDimension owner = placement.dimension();
        int first = page * POINTS_PER_PAGE, end = Math.min(shown.size(), first + POINTS_PER_PAGE);
        if (shown.size() > POINTS_PER_PAGE) {
            rows.add(HunterMapPanelRow.text("Points " + (first + 1) + "-" + end + " of " + shown.size()));
            if (page > 0) rows.add(HunterMapPanelRow.button("Previous points", this::previous));
            if (end < shown.size()) rows.add(HunterMapPanelRow.button("Next points", this::next));
        }
        for (HunterMapVisitNumbers.Point point : shown.subList(first, end)) {
            rows.add(HunterMapPanelRow.text(point.number() + ". Point to look at"));
            rows.add(HunterMapPanelRow.button("Remove point " + point.number(), () -> placement.remove(owner, point.cell())));
        }
        return List.copyOf(rows);
    }

    private void previous() { page = Math.max(0, page - 1); }

    private void next() { page++; }
}
