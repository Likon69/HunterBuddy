package com.hunterbuddy.behavior.hunter.map.minimap;

import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMeteor;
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
import net.minecraft.client.MinecraftClient;

final class HunterMinimapText implements Runnable, HunterAtlasMeteor.Text {
    private record Label(String text, double x, double y, double scale, int color) {}
    private static final double HEADER_SCALE = 1;
    private static final double SMALL_SCALE = 1;
    private static final double MARK_SCALE = 1;
    private static final double PADDING = HunterMinimapFrame.PADDING;
    private static final int COLOR_CACHE_LIMIT = 64;
    private static final double VANILLA_FACTOR = 2;
    private static final String ELLIPSIS = "...";
    private final List<Label> marks = new ArrayList<>();
    private final Int2ObjectOpenHashMap<Color> colors = new Int2ObjectOpenHashMap<>();
    private final LongConsumer timing;
    private HunterMinimapReadout.View fitted;
    private HunterMinimapLayout layout;
    private double fittedWidth;
    private String status;
    private String dimension;
    private String session;
    private String percent;
    private double distanceWidth;
    private long geometryNanos;

    HunterMinimapText(LongConsumer timing) { this.timing = timing; }

    void beginFrame() { marks.clear(); }

    void renderCost(long nanos) { geometryNanos = nanos; }

    @Override public double width(String label) { return measure(label, MARK_SCALE); }

    @Override public void draw(int x, int y, String label, int color) { marks.add(new Label(CoordinateCensor.apply(label), x, y, MARK_SCALE, color)); }

    void prepare(HudRenderer renderer, HunterMinimapLayout layout, HunterMinimapReadout.View view) {
        this.layout = layout;
        if (fitted != view || fittedWidth != layout.outer().width()) fit(view);
        renderer.post(this);
    }

    private void fit(HunterMinimapReadout.View view) {
        fitted = view;
        fittedWidth = layout.outer().width();
        var badge = HunterMinimapFrame.badge(layout, view);
        double scale = layout.scale(), fontScale = fontScale(), padding = PADDING * scale;
        status = fit(view.status().label(), badge.x() - layout.header().x() - padding * 4, HEADER_SCALE * fontScale);
        dimension = fit(view.dimensionLabel(), badge.width() - (HunterMinimapFrame.ICON + PADDING * 2) * scale, SMALL_SCALE * fontScale);
        session = fit(view.session(), layout.footer().width() - padding * 2, SMALL_SCALE * fontScale);
        percent = view.showsCoverage() ? view.coverage() + "%" : "";
        distanceWidth = measure(view.distance(), SMALL_SCALE * fontScale);
    }

    private double fontScale() { return HunterMinimapFontGrid.scale(layout.scale(), Math.min(layout.header().height(), layout.footer().height())); }

    private String fit(String text, double width, double scale) {
        if (measure(text, scale) <= width) return text;
        String kept = text;
        while (!kept.isEmpty() && measure(kept + ELLIPSIS, scale) > width) kept = kept.substring(0, kept.length() - 1);
        return kept + ELLIPSIS;
    }

    private double measure(String text, double scale) {
        TextRenderer font = TextRenderer.get();
        if (font instanceof VanillaTextRenderer) return MinecraftClient.getInstance().textRenderer.getWidth(text) * scale;
        font.begin(scale / VANILLA_FACTOR, true, false);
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
        renderer.begin();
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
            font.begin(scale / VANILLA_FACTOR);
            try {
                for (Label label : group) font.render(label.text(), label.x(), label.y(), color(label.color()), false);
            } finally {
                font.end();
            }
        });
    }

    private void readout(Consumer<Label> draw) {
        var header = layout.header();
        var badge = HunterMinimapFrame.badge(layout, fitted);
        double scale = layout.scale(), fontScale = fontScale(), padding = PADDING * scale;
        draw.accept(new Label(status, header.x() + (PADDING * 2 + HunterMinimapFrame.DOT) * scale, header.y() + padding, HEADER_SCALE * fontScale, HunterMinimapFrame.TITLE.getPacked()));
        if (layout.outer().width() >= HunterMinimapFrame.COMPACT_WIDTH) draw.accept(
            new Label(dimension, badge.x() + (PADDING + HunterMinimapFrame.ICON) * scale, badge.y() + padding / 2, SMALL_SCALE * fontScale, HunterMinimapFrame.TITLE.getPacked()));
        draw.accept(new Label(session, layout.footer().x() + padding, layout.footer().y() + padding / 2, SMALL_SCALE * fontScale, HunterMinimapFrame.TITLE.getPacked()));
        draw.accept(new Label(fitted.distance(), layout.map().right() - padding - distanceWidth, layout.map().y() + padding, SMALL_SCALE * fontScale, HunterMinimapFrame.TITLE.getPacked()));
        if (fitted.showsCoverage()) draw.accept(new Label(percent, layout.progress().right() - HunterMinimapFrame.PERCENT_RESERVE * scale,
            layout.progress().y() + padding / 2, HEADER_SCALE * fontScale, HunterMinimapFrame.TITLE.getPacked()));
        if (fitted.refused()) draw.accept(new Label("Refused", layout.map().x() + padding, layout.map().bottom() - padding * 2, SMALL_SCALE * fontScale, HunterMinimapFrame.WARNING.getPacked()));
    }

    void drawDirection(HudRenderer renderer, HunterMinimapDirection direction) {
        double x = layout.map().right() - PADDING * 3 * layout.scale() - distanceWidth;
        double y = layout.map().y() + (PADDING + HunterMinimapFrame.ICON / 2) * layout.scale();
        HunterMinimapIcon.direction(renderer, new HunterMinimapIcon.Direction(x, y, direction.x(), direction.y(), layout.scale()), HunterMinimapFrame.ACCENT);
    }
}
