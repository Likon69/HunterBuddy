package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.controls.HunterMapDimensionView;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public final class HunterMapReadOnlyPanel implements HunterMapSidePanel {
    private final Supplier<HunterMapDimensionView> dimension;
    private final BooleanSupplier selectable;
    private final Runnable viewBotDimension;

    public HunterMapReadOnlyPanel(Supplier<HunterMapDimensionView> dimension, BooleanSupplier selectable, Runnable viewBotDimension) {
        this.dimension = dimension;
        this.selectable = selectable;
        this.viewBotDimension = viewBotDimension;
    }

    @Override public String title() { return "VIEW ONLY"; }

    @Override public String icon() { return "R"; }

    @Override public boolean visible() { return !dimension.get().editable(); }

    @Override public List<HunterMapPanelRow> rows() {
        var view = dimension.get();
        if (view.editable()) return List.of();
        if (view.player() == null) return List.of(HunterMapPanelRow.text("Player dimension unavailable", HunterMapPanelRow.WARM));
        return List.of(HunterMapPanelRow.heading("Viewing " + view.viewingLabel()),
            HunterMapPanelRow.text("Bot: " + view.playerLabel(), HunterMapPanelRow.DIM),
            HunterMapPanelRow.text(selectable.getAsBoolean() ? "READ ONLY - only branch selection and Cross and follow selection are allowed here" : "READ ONLY", HunterMapPanelRow.WARM), HunterMapPanelRow.button("View bot dimension", viewBotDimension));
    }
}
