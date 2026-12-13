package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapIcons;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasPlan;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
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
    public record Selection(Set<String> ids, Map<String, Double> chunks, Supplier<HunterSelectionView.View> plan, Supplier<HunterDimension> dimension) {}
    public record Commands(Runnable follow, Runnable clear, Runnable crossFollow, Supplier<String> crossLabel) {}
    public record Display(BooleanSupplier selectable, BooleanSupplier editable, Supplier<List<String>> coverage, Supplier<HunterAtlasPlan> atlasPlan) {}
    private record Key(List<String> ids, List<HunterSelectionPlan.Step> steps, int index, Map<String, String> skipped,
                       boolean censored, List<String> coverage, String coverageLabel, int percent, int plannedPercent) {}

    private static final int SHORT_ID = 12;
    private static final double BLOCKS_PER_CHUNK = 16;
    private static final int NO_ACTIVE_STEP = -1;
    private final Selection selection;
    private final Commands commands;
    private final Display display;
    private enum OrderView { COLLAPSED, EXPANDED }
    private OrderView orderView = OrderView.COLLAPSED;
    private Key key;
    private List<HunterMapPanelRow> rows = List.of();

    public HunterMapSelectionPanel(Selection selection, Commands commands, Display display) {
        this.selection = selection;
        this.commands = commands;
        this.display = display;
    }

    @Override public String title() { return "Trail selection"; }

    @Override public Look look() { return Look.HEADLINE; }

    @Override public Runnable close() { return () -> runIfVisible(commands.clear()); }

    @Override public String icon() { return "S"; }

    @Override public boolean visible() { return !selection.ids().isEmpty() && display.selectable().getAsBoolean(); }

    @Override
    public List<HunterMapPanelRow> rows() {
        if (!visible()) return List.of();
        boolean editable = display.editable().getAsBoolean();
        return List.of(
            HunterMapPanelRow.singleLineIconButton("Follow selection", HunterMapIcons.PLAY, editable ? this::follow : null,
                editable ? HunterMapButtonStyle.PRIMARY : HunterMapButtonStyle.DISABLED),
            HunterMapPanelRow.singleLineIconButton(commands.crossLabel().get(), HunterMapIcons.CROSS_ARROW,
                () -> runIfVisible(commands.crossFollow()), HunterMapButtonStyle.OUTLINE));
    }

    public Details details() { return new Details(); }

    public final class Details implements HunterMapSidePanel {
        @Override public String title() { return "SELECTION DETAILS"; }
        @Override public String icon() { return "S"; }
        @Override public boolean visible() { return HunterMapSelectionPanel.this.visible(); }
        @Override public List<HunterMapPanelRow> rows() { return detailRows(); }
    }

    private List<HunterMapPanelRow> detailRows() {
        Key next = capture();
        if (!next.equals(key)) {
            key = next;
            rows = build(next);
        }
        return rows;
    }

    private Key capture() {
        HunterSelectionView.View view = selection.plan().get();
        HunterSelectionPlan accepted = view != null && view.plan() != null && view.plan().dimension() == selection.dimension().get() ? view.plan() : null;
        HunterAtlasPlan estimate = display.atlasPlan().get();
        String label = estimate.blocks().isEmpty() ? "" : estimate.coverageLabel();
        int percent = estimate.percent() < 0 ? estimate.plannedPercent() : estimate.percent();
        return new Key(List.copyOf(selection.ids()), accepted == null ? List.of() : accepted.steps(), accepted == null ? NO_ACTIVE_STEP : accepted.index(),
            view == null ? Map.of() : view.skipped(), CoordinateCensor.active(), display.coverage().get(), label, percent, estimate.plannedPercent());
    }

    private List<HunterMapPanelRow> build(Key state) {
        List<HunterMapPanelRow> built = summary(state);
        if (!state.coverageLabel().isEmpty()) built.add(HunterMapPanelRow.progress(state.percent() == state.plannedPercent() ? "Planned coverage (est.)" : "Observed during this line", state.percent()));
        addOrder(built, state);
        if (!state.coverage().isEmpty()) built.add(HunterMapPanelRow.text("Not covered (track: cells)", HunterMapPanelRow.WARM));
        state.coverage().forEach(line -> built.add(HunterMapPanelRow.text(line, HunterMapPanelRow.WARM)));
        return List.copyOf(built);
    }

    private List<HunterMapPanelRow> summary(Key state) {
        double total = state.ids().stream().mapToDouble(id -> selection.chunks().getOrDefault(id, 0.0)).sum();
        List<HunterMapPanelRow> built = new ArrayList<>();
        built.add(HunterMapPanelRow.metrics(new HunterMapPanelMetrics("Branches", Integer.toString(state.ids().size()), "Distance", Long.toString(Math.round(total * BLOCKS_PER_CHUNK)), "blocks")));
        return built;
    }

    private void addOrder(List<HunterMapPanelRow> built, Key state) {
        List<String> order = state.index() == NO_ACTIVE_STEP ? state.ids() : state.steps().stream().map(HunterSelectionPlan.Step::id).toList();
        double total = state.ids().stream().mapToDouble(id -> selection.chunks().getOrDefault(id, 0.0)).sum();
        String first = order.isEmpty() ? "" : "1. branch";
        built.add(HunterMapPanelRow.link(String.format(Locale.ROOT, "Click order: %s \u00b7 %.1f chunks", first, total), HunterMapPanelRow.DIM, this::toggleOrder));
        if (orderView == OrderView.COLLAPSED) return;
        for (int number = 0; number < order.size(); number++) built.add(orderRow(state, order.get(number), number));
    }

    private void toggleOrder() {
        orderView = orderView == OrderView.COLLAPSED ? OrderView.EXPANDED : OrderView.COLLAPSED;
        key = null;
    }

    private HunterMapPanelRow orderRow(Key state, String id, int number) {
        String skipped = state.skipped().get(id);
        String text = (number == state.index() ? "> " : "") + (number + 1) + ". " + (state.censored() ? "branch" : id.substring(0, Math.min(SHORT_ID, id.length())))
            + (selection.chunks().containsKey(id) ? String.format(Locale.ROOT, "  %.1f ch", selection.chunks().get(id)) : "") + (skipped == null ? "" : "  " + skipped);
        return HunterMapPanelRow.text(text, skipped == null ? HunterMapPanelRow.TEXT : HunterMapPanelRow.WARM);
    }

    private void follow() { if (display.editable().getAsBoolean()) runIfVisible(commands.follow()); }

    private void runIfVisible(Runnable action) { if (visible()) action.run(); }
}
