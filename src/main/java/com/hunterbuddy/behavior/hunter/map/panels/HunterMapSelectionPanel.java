package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapIcons;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasPlan;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.route.orders.HunterExplorationArea;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders.AreaView;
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
    public record Area(Supplier<HunterExplorationArea> selected, Runnable hunt, Supplier<AreaView> view, Runnable cancel) {}
    public record Commands(Runnable follow, Runnable clear, Runnable crossFollow, Supplier<String> crossLabel) {}
    public record Display(BooleanSupplier selectable, BooleanSupplier editable, Supplier<List<String>> coverage, Supplier<HunterAtlasPlan> atlasPlan) {}
    private record Key(List<String> ids, List<HunterSelectionPlan.Step> steps, int index, Map<String, String> skipped,
                       boolean censored, List<String> coverage, String coverageLabel, int percent, int plannedPercent, AreaView area) {}

    private static final int SHORT_ID = 12;
    private static final double BLOCKS_PER_CHUNK = 16;
    private static final int NO_ACTIVE_STEP = -1;
    private final Selection selection;
    private final Commands commands;
    private final Display display;
    private final Area area;
    private enum OrderView { COLLAPSED, EXPANDED }
    private OrderView orderView = OrderView.COLLAPSED;
    private Key key;
    private List<HunterMapPanelRow> rows = List.of();

    public HunterMapSelectionPanel(Selection selection, Commands commands, Display display, Area area) {
        this.selection = selection;
        this.commands = commands;
        this.display = display;
        this.area = area;
    }

    @Override public String title() { return "Trail selection"; }

    @Override public Look look() { return Look.HEADLINE; }

    @Override public Runnable close() { return branchesSelected() || areaSelected() ? commands.clear() : null; }

    @Override public String icon() { return "S"; }

    @Override public boolean visible() { return branchesSelected() || areaSelected() || area.view().get() != null; }

    private boolean branchesSelected() { return !selection.ids().isEmpty() && display.selectable().getAsBoolean(); }

    private boolean areaSelected() { return display.editable().getAsBoolean() && area.selected().get() != null; }

    @Override
    public List<HunterMapPanelRow> rows() {
        boolean branchesSelected = branchesSelected();
        boolean areaSelected = areaSelected();
        boolean areaActive = area.view().get() != null;
        if (!branchesSelected && !areaSelected && !areaActive) return List.of();

        List<HunterMapPanelRow> controls = new ArrayList<>();
        if (branchesSelected) addBranchControls(controls);
        controls.add(HunterMapPanelRow.singleLineIconButton("Hunt this area", HunterMapIcons.PLAY,
            areaSelected ? this::huntArea : null, areaSelected ? HunterMapButtonStyle.PRIMARY : HunterMapButtonStyle.DISABLED));
        controls.add(HunterMapPanelRow.singleLineIconButton("Cancel area", HunterMapIcons.STOP,
            areaActive ? this::cancelArea : null, areaActive ? HunterMapButtonStyle.OUTLINE : HunterMapButtonStyle.DISABLED));
        return List.copyOf(controls);
    }

    private void addBranchControls(List<HunterMapPanelRow> controls) {
        boolean editable = display.editable().getAsBoolean();
        controls.add(HunterMapPanelRow.singleLineIconButton("Follow selection", HunterMapIcons.PLAY, editable ? this::follow : null,
            editable ? HunterMapButtonStyle.PRIMARY : HunterMapButtonStyle.DISABLED));
        controls.add(HunterMapPanelRow.singleLineIconButton(commands.crossLabel().get(), HunterMapIcons.CROSS_ARROW,
            this::crossFollow, HunterMapButtonStyle.OUTLINE));
    }

    public HunterMapSidePanel details() { return new Details(); }

    private final class Details implements HunterMapSidePanel {
        @Override public String title() { return "SELECTION DETAILS"; }
        @Override public String icon() { return "S"; }
        @Override public boolean visible() { return branchesSelected() || area.view().get() != null; }
        @Override public List<HunterMapPanelRow> rows() { return detailRows(); }
    }

    private List<HunterMapPanelRow> detailRows() {
        AreaView areaView = area.view().get();
        if (!branchesSelected()) {
            List<HunterMapPanelRow> standalone = new ArrayList<>();
            addAreaDetails(standalone, areaView);
            return List.copyOf(standalone);
        }
        Key next = capture(areaView);
        if (!next.equals(key)) {
            key = next;
            rows = build(next);
        }
        return rows;
    }

    private Key capture(AreaView areaView) {
        HunterSelectionView.View view = selection.plan().get();
        HunterSelectionPlan accepted = view != null && view.plan() != null && view.plan().dimension() == selection.dimension().get() ? view.plan() : null;
        HunterAtlasPlan estimate = display.atlasPlan().get();
        String label = estimate.blocks().isEmpty() ? "" : estimate.coverageLabel();
        int percent = estimate.percent() < 0 ? estimate.plannedPercent() : estimate.percent();
        return new Key(List.copyOf(selection.ids()), accepted == null ? List.of() : accepted.steps(), accepted == null ? NO_ACTIVE_STEP : accepted.index(),
            view == null ? Map.of() : view.skipped(), CoordinateCensor.active(), display.coverage().get(), label, percent, estimate.plannedPercent(), areaView);
    }

    private List<HunterMapPanelRow> build(Key state) {
        List<HunterMapPanelRow> built = new ArrayList<>();
        addAreaDetails(built, state.area());
        addSummary(built, state);
        if (!state.coverageLabel().isEmpty()) built.add(HunterMapPanelRow.progress(state.percent() == state.plannedPercent() ? "Planned coverage (est.)" : "Observed during this line", state.percent()));
        addOrder(built, state);
        if (!state.coverage().isEmpty()) built.add(HunterMapPanelRow.text("Not covered (track: cells)", HunterMapPanelRow.WARM));
        state.coverage().forEach(line -> built.add(HunterMapPanelRow.text(line, HunterMapPanelRow.WARM)));
        return List.copyOf(built);
    }

    private void addAreaDetails(List<HunterMapPanelRow> built, AreaView view) {
        if (view == null) return;
        if (view.active() == null) built.add(HunterMapPanelRow.text("Area queued"));
        else {
            var bounds = view.active().bounds();
            long width = (long) bounds.maxX() - bounds.minX() + 1;
            long depth = (long) bounds.maxZ() - bounds.minZ() + 1;
            built.add(HunterMapPanelRow.text("Area " + width + " x " + depth + " chunks"));
            if (view.eligible() < 0) built.add(HunterMapPanelRow.text("Waiting for exit counts", HunterMapPanelRow.DIM));
            else built.add(HunterMapPanelRow.metrics(new HunterMapPanelMetrics("Eligible exits", Integer.toString(view.eligible()),
                "Outside", Integer.toString(view.outside()), "")));
        }
    }

    private void addSummary(List<HunterMapPanelRow> built, Key state) {
        double total = state.ids().stream().mapToDouble(id -> selection.chunks().getOrDefault(id, 0.0)).sum();
        built.add(HunterMapPanelRow.metrics(new HunterMapPanelMetrics("Branches", Integer.toString(state.ids().size()), "Distance", Long.toString(Math.round(total * BLOCKS_PER_CHUNK)), "blocks")));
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

    private void follow() { if (branchesSelected() && display.editable().getAsBoolean()) commands.follow().run(); }

    private void crossFollow() { if (branchesSelected()) commands.crossFollow().run(); }

    private void huntArea() { if (areaSelected()) area.hunt().run(); }

    private void cancelArea() { if (area.view().get() != null) area.cancel().run(); }
}
