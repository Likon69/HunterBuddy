package com.hunterbuddy.behavior.hunter.map.minimap;

import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMeteor;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import meteordevelopment.meteorclient.renderer.text.TextRenderer;
import meteordevelopment.meteorclient.renderer.text.VanillaTextRenderer;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.Minecraft;

final class HunterMinimapText implements Runnable, HunterAtlasMeteor.Text {
    private record Label(String text, double x, double y, double scale, int color) {}
    private static final double MARK_SCALE = 1;
    private static final double PADDING = HunterMinimapFrame.PADDING;
    private static final int COLOR_CACHE_LIMIT = 64;
    private static final double VANILLA_FACTOR = 2;
    private final List<Label> marks = new ArrayList<>();
    private final Int2ObjectOpenHashMap<Color> colors = new Int2ObjectOpenHashMap<>();
    private final LongConsumer timing;
    private final HunterMinimapPlan.Measure measure = new HunterMinimapPlan.Measure() {
        @Override public double width(String text, double scale) { return HunterMinimapText.this.measure(text, scale); }

        @Override public double lineHeight(double scale) { return height(scale); }
    };
    private HunterMinimapReadout.View fitted;
    private HunterMinimapLayout layout;
    private double fittedWidth;
    private boolean fittedCensor;
    private TextRenderer fittedFont;
    private double dock;
    private double fittedDock;
    private HunterMinimapPlan.Labels plan;
    private HunterMinimapPlan.Rows rows;
    private double distanceWidth;
    private double rowsWidth;
    private TextRenderer rowsFont;
    private long geometryNanos;

    HunterMinimapText(LongConsumer timing) { this.timing = timing; }

    void beginFrame() { marks.clear(); }

    void renderCost(long nanos) { geometryNanos = nanos; }

    @Override public double width(String label) { return measure(label, MARK_SCALE); }

    @Override public void draw(int x, int y, String label, int color) { marks.add(new Label(CoordinateCensor.apply(label), x, y, MARK_SCALE, color)); }

    HunterMinimapPlan.Rows rows(double width) {
        if (rows == null || rowsWidth != width || rowsFont != TextRenderer.get()) {
            rowsWidth = width;
            rowsFont = TextRenderer.get();
            rows = HunterMinimapPlan.rows(width, rowsFont instanceof VanillaTextRenderer, measure);
        }
        return rows;
    }

    HunterMinimapLayout.Rect badge(HunterMinimapLayout layout, HunterMinimapReadout.View view) {
        refit(layout, view);
        return plan.badge();
    }

    void prepare(HudRenderer renderer, HunterMinimapLayout layout, HunterMinimapReadout.View view, double dock) {
        this.dock = dock;
        refit(layout, view);
        renderer.post(this);
    }

    private void refit(HunterMinimapLayout layout, HunterMinimapReadout.View view) {
        this.layout = layout;
        if (fitted != view || fittedWidth != layout.outer().width() || fittedCensor != CoordinateCensor.active()
            || fittedFont != TextRenderer.get() || fittedDock != dock) fit(view);
    }

    private void fit(HunterMinimapReadout.View view) {
        fitted = view;
        fittedWidth = layout.outer().width();
        fittedCensor = CoordinateCensor.active();
        fittedFont = TextRenderer.get();
        fittedDock = dock;
        plan = HunterMinimapPlan.labels(layout, view, rows(layout.outer().width()), dock, measure, CoordinateCensor::apply);
        distanceWidth = plan.distance().width(measure);
    }

    private double height(double scale) {
        TextRenderer font = TextRenderer.get();
        if (font instanceof VanillaTextRenderer) return Minecraft.getInstance().font.lineHeight * scale;
        font.begin(HudRenderer.INSTANCE.graphics, scale / VANILLA_FACTOR, true, false);
        try {
            return font.getHeight();
        } finally {
            font.end();
        }
    }

    private double measure(String text, double scale) {
        TextRenderer font = TextRenderer.get();
        if (font instanceof VanillaTextRenderer) return Minecraft.getInstance().font.width(text) * scale;
        font.begin(HudRenderer.INSTANCE.graphics, scale / VANILLA_FACTOR, true, false);
        try {
            return font.getWidth(text);
        } finally {
            font.end();
        }
    }

    private Color color(int packed) {
        Color known = colors.get(packed);
        if (known != null) return known;
        Color created = new Color(packed);
        if (colors.size() < COLOR_CACHE_LIMIT) colors.put(packed, created);
        return created;
    }

    @Override public void run() {
        long started = System.nanoTime();
        TextRenderer font = TextRenderer.get();
        if (font instanceof VanillaTextRenderer vanilla) drawVanilla(vanilla);
        else drawFont(font);
        timing.accept(geometryNanos + System.nanoTime() - started);
    }

    private void drawVanilla(VanillaTextRenderer renderer) {
        boolean previous = renderer.scaleIndividually;
        renderer.scaleIndividually = true;
        renderer.begin(HudRenderer.INSTANCE.graphics);
        try {
            labels(label -> drawGrid(renderer, label));
        } finally {
            renderer.end();
            renderer.scaleIndividually = previous;
        }
    }

    private void labels(Consumer<Label> draw) {
        marks.forEach(draw);
        readout(draw);
    }

    private void drawGrid(VanillaTextRenderer renderer, Label label) {
        renderer.scale = HunterMinimapFontGrid.scale(label.scale());
        renderer.render(label.text(), HunterMinimapFontGrid.origin(label.x(), renderer.scale), HunterMinimapFontGrid.origin(label.y(), renderer.scale), color(label.color()), false);
    }

    private void drawFont(TextRenderer font) {
        Map<Double, List<Label>> bySize = new LinkedHashMap<>();
        labels(label -> bySize.computeIfAbsent(label.scale(), ignored -> new ArrayList<>()).add(label));
        bySize.forEach((scale, group) -> {
            font.begin(HudRenderer.INSTANCE.graphics, scale / VANILLA_FACTOR);
            try {
                for (Label label : group) font.render(label.text(), label.x(), label.y(), color(label.color()), false);
            } finally {
                font.end();
            }
        });
    }

    private void readout(Consumer<Label> draw) {
        draw.accept(label(plan.status(), HunterMinimapFrame.TITLE.getPacked()));
        draw.accept(label(plan.reason(), HunterMapTheme.TEXT_DIM));
        draw.accept(label(plan.dimension(), HunterMinimapFrame.TITLE.getPacked()));
        draw.accept(label(plan.session(), HunterMinimapFrame.TITLE.getPacked()));
        draw.accept(label(plan.distance(), HunterMinimapFrame.TITLE.getPacked()));
        draw.accept(label(plan.percent(), HunterMinimapFrame.TITLE.getPacked()));
        draw.accept(label(plan.refused(), HunterMinimapFrame.WARNING.getPacked()));
    }

    private static Label label(HunterMinimapPlan.Placed placed, int color) {
        return new Label(placed.text(), placed.x(), placed.y(), placed.scale(), color);
    }

    void drawDirection(HudRenderer renderer, HunterMinimapDirection direction) {
        double x = layout.map().right() - PADDING * 3 * layout.scale() - distanceWidth;
        double y = layout.map().y() + (PADDING + HunterMinimapFrame.ICON / 2) * layout.scale();
        HunterMinimapIcon.direction(renderer, new HunterMinimapIcon.Direction(x, y, direction.x(), direction.y(), layout.scale()), HunterMinimapFrame.ACCENT);
    }
}
