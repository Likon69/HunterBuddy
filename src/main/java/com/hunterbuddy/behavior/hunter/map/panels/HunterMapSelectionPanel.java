package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlan;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public final class HunterMapSelectionPanel implements HunterMapSidePanel {
    private record Key(List<String> ids, List<HunterSelectionPlan.Step> steps, int index, Map<String, String> skipped, boolean censored, List<String> coverage, String crossLabel) {}

    private static final int MAX_LISTED = 6;
    private static final int SHORT_ID = 12;
    private static final double BLOCKS_PER_CHUNK = 16;
    private final Set<String> selected;
    private final Map<String, Double> chunks;
    private final Supplier<HunterSelectionView.View> plan;
    private final Supplier<HunterDimension> dimension;
    private final Runnable follow;
    private final Runnable clear;
    private final Runnable crossFollow;
    private final Supplier<String> crossLabel;
    private final BooleanSupplier editable;
    private final Supplier<List<String>> coverage;
    private Key key;
    private List<HunterMapPanelRow> rows = List.of();

    public HunterMapSelectionPanel(Set<String> selected, Map<String, Double> chunks, Supplier<HunterSelectionView.View> plan,
                            Supplier<HunterDimension> dimension, Runnable follow, Runnable clear, Runnable crossFollow, Supplier<String> crossLabel, BooleanSupplier editable,
                                Supplier<List<String>> coverage) {
        this.selected = selected;
        this.chunks = chunks;
        this.plan = plan;
        this.dimension = dimension;
        this.follow = follow;
        this.clear = clear;
        this.crossFollow = crossFollow;
        this.crossLabel = crossLabel;
        this.editable = editable;
        this.coverage = coverage;
    }

    @Override public String title() { return "Selection"; }

    @Override public String icon() { return "S"; }

    @Override public boolean visible() { return !selected.isEmpty() && editable.getAsBoolean(); }

    @Override
    public List<HunterMapPanelRow> rows() {
        HunterSelectionView.View view = plan.get();
        HunterSelectionPlan accepted = view != null && view.plan() != null && view.plan().dimension() == dimension.get() ? view.plan() : null;
        Key next = new Key(List.copyOf(selected), accepted == null ? List.of() : accepted.steps(), accepted == null ? 0 : accepted.index(),
            view == null ? Map.of() : view.skipped(), CoordinateCensor.active(), coverage.get(), crossLabel.get());
        if (!next.equals(key)) {
            key = next;
            rows = build(next, accepted != null);
        }
        return rows;
    }

    private List<HunterMapPanelRow> build(Key state, boolean accepted) {
        List<String> order = accepted ? state.steps().stream().map(HunterSelectionPlan.Step::id).toList() : state.ids();
        double total = state.ids().stream().mapToDouble(id -> chunks.getOrDefault(id, 0.0)).sum();
        List<HunterMapPanelRow> built = new ArrayList<>();
        built.add(HunterMapPanelRow.text("Branches: " + state.ids().size()));
        built.add(HunterMapPanelRow.text(String.format(Locale.ROOT, "Length: %.1f chunks", total)));
        built.add(HunterMapPanelRow.text("Distance: " + Math.round(total * BLOCKS_PER_CHUNK) + " blocks"));
        built.add(HunterMapPanelRow.text(accepted ? "Plan order (step " + Math.min(state.index() + 1, order.size()) + "/" + order.size() + ")" : "Click order",
            HunterMapPanelRow.DIM));
        for (int number = 0; number < Math.min(MAX_LISTED, order.size()); number++) {
            String id = order.get(number);
            String skipped = state.skipped().get(id);
            String text = (accepted && number == state.index() ? "> " : "") + (number + 1) + ". " + (state.censored() ? "branch" : id.substring(0, Math.min(SHORT_ID, id.length())))
                + (chunks.containsKey(id) ? String.format(Locale.ROOT, "  %.1f ch", chunks.get(id)) : "") + (skipped == null ? "" : "  " + skipped);
            built.add(HunterMapPanelRow.text(text, skipped == null ? HunterMapPanelRow.TEXT : HunterMapPanelRow.WARM));
        }
        if (order.size() > MAX_LISTED) built.add(HunterMapPanelRow.text("+" + (order.size() - MAX_LISTED) + " more", HunterMapPanelRow.DIM));
        built.add(HunterMapPanelRow.button("Follow selection", follow));
        built.add(HunterMapPanelRow.button(state.crossLabel(), crossFollow));
        built.add(HunterMapPanelRow.button("Clear selection", clear));
        if (!state.coverage().isEmpty()) built.add(HunterMapPanelRow.text("Not covered (track: cells)", HunterMapPanelRow.WARM));
        state.coverage().forEach(line -> built.add(HunterMapPanelRow.text(line, HunterMapPanelRow.WARM)));
        return List.copyOf(built);
    }
}
