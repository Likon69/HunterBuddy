package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasScene;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class HunterMapGroupPanel implements HunterMapSidePanel {
    private static final int MARKS_PER_PAGE = 6;
    private static final int BLOCKS_PER_CHUNK = 16;
    private final Supplier<HunterAtlasScene.Group> group;
    private final Consumer<HunterAtlasData.Mark> select;
    private HunterAtlasScene.Group paged;
    private int page;

    public HunterMapGroupPanel(Supplier<HunterAtlasScene.Group> group, Consumer<HunterAtlasData.Mark> select) {
        this.group = group;
        this.select = select;
    }

    @Override public String title() { return group.get() == null ? "SELECT A MARKER" : "SELECT A MARKER (" + group.get().marks().size() + ")"; }

    @Override public String icon() { return "M"; }

    @Override public boolean visible() { return group.get() != null; }

    @Override
    public List<HunterMapPanelRow> rows() {
        HunterAtlasScene.Group chosen = group.get();
        if (chosen == null) return List.of();
        if (!chosen.equals(paged)) { paged = chosen; page = 0; }
        int first = page * MARKS_PER_PAGE, end = Math.min(chosen.marks().size(), first + MARKS_PER_PAGE);
        List<HunterMapPanelRow> rows = new ArrayList<>();
        rows.add(HunterMapPanelRow.text("Select a marker (" + chosen.marks().size() + ")"));
        rows.add(HunterMapPanelRow.text("Page " + (page + 1) + " / " + ((chosen.marks().size() + MARKS_PER_PAGE - 1) / MARKS_PER_PAGE), HunterMapPanelRow.DIM));
        if (page > 0) rows.add(HunterMapPanelRow.button("< Previous markers", this::previous));
        if (end < chosen.marks().size()) rows.add(HunterMapPanelRow.button("Next markers >", this::next));
        for (HunterAtlasData.Mark mark : chosen.marks().subList(first, end)) rows.add(HunterMapPanelRow.button(label(mark), () -> {
            if (chosen.equals(group.get())) select.accept(mark);
        }));
        return List.copyOf(rows);
    }

    private static String label(HunterAtlasData.Mark mark) {
        return CoordinateCensor.active() ? mark.marker().label : mark.marker().label + " " + HunterCell.x(mark.cell()) * BLOCKS_PER_CHUNK
            + ", " + HunterCell.z(mark.cell()) * BLOCKS_PER_CHUNK;
    }

    private void previous() { page = Math.max(0, page - 1); }

    private void next() { page++; }
}
