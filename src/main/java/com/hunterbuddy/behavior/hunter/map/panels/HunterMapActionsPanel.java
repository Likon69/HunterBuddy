package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTarget;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapActionEntries;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

public final class HunterMapActionsPanel implements HunterMapSidePanel {
    private final Supplier<HunterAtlasTarget> target;
    private final Function<HunterAtlasTarget, List<HunterMapActionEntries.Entry>> entries;
    private final BooleanSupplier editable;

    public HunterMapActionsPanel(Supplier<HunterAtlasTarget> target, Function<HunterAtlasTarget, List<HunterMapActionEntries.Entry>> entries,
                                 BooleanSupplier editable) {
        this.target = target;
        this.entries = entries;
        this.editable = editable;
    }

    @Override public String title() { return "Actions"; }

    @Override public String icon() { return "A"; }

    @Override public boolean visible() { return editable.getAsBoolean() && target.get() != null && target.get().kind() != HunterAtlasTarget.Kind.EMPTY; }

    @Override
    public List<HunterMapPanelRow> rows() {
        if (!visible()) return List.of();
        HunterAtlasTarget chosen = target.get();
        List<HunterMapPanelRow> rows = new ArrayList<>();
        rows.add(HunterMapPanelRow.text(chosen.title() == null ? "Map cell" : chosen.title()));
        List<HunterMapActionEntries.Entry> available = entries.apply(chosen);
        if (available.isEmpty()) rows.add(HunterMapPanelRow.text("No action at this cell", HunterMapPanelRow.DIM));
        for (HunterMapActionEntries.Entry entry : available) rows.add(HunterMapPanelRow.button(entry.label(), () -> {
            if (editable.getAsBoolean() && chosen.equals(target.get())) entry.action().run();
        }, entry.style()));
        return List.copyOf(rows);
    }
}
