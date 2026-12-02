package com.hunterbuddy.behavior.hunter.map.scale;

import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

public final class HunterMapTooltip {
    private record Pending(TextRenderer text, List<Text> lines, int x, int y, boolean bounded, int swatch) {}

    private static final int OFFSET = 12;
    private static final int PADDING = 4;
    private static final int LINE_GAP = 2;
    private static final int BORDER = HunterMapTheme.BUTTON_OUTLINE;
    private static final int BACKGROUND = HunterMapTheme.TOOLTIP_BACKGROUND;
    private static final int TEXT = HunterMapTheme.SCREEN_TEXT;
    private static final int MAX_WIDTH = 320;
    private static final int MAX_HEIGHT = 180;
    private static final int MAX_LINES = 12;
    private static final int MARGIN = 6;
    private static final int SWATCH_WIDTH = 8;
    private static final String ELLIPSIS = "...";
    private static Pending pending;

    private HunterMapTooltip() {}

    public static void show(TextRenderer text, Text label, int x, int y) { show(text, List.of(label), x, y); }

    public static void show(TextRenderer text, List<Text> lines, int x, int y) { pending = new Pending(text, List.copyOf(lines), x, y, false, 0); }

    public static void showBounded(TextRenderer text, String label, int x, int y) { showBounded(text, label, x, y, 0); }

    public static void showBounded(TextRenderer text, String label, int x, int y, int swatch) {
        pending = new Pending(text, List.of(Text.literal(label)), x, y, true, swatch);
    }

    public static void flush(DrawContext context) {
        Pending shown = pending;
        pending = null;
        if (shown == null) return;
        if (shown.bounded()) { drawBounded(context, shown); return; }
        var metrics = HunterMapUiScale.Metrics.now();
        TextRenderer font = shown.text();
        int line = HunterMapFont.height(font) + LINE_GAP;
        int widest = 0;
        for (Text text : shown.lines()) widest = Math.max(widest, HunterMapFont.width(font, text));
        int width = widest + PADDING * 2, height = shown.lines().size() * line - LINE_GAP + PADDING * 2;
        int x = Math.clamp(shown.x() + OFFSET, 0, Math.max(0, metrics.width() - width));
        int y = Math.clamp(shown.y() - OFFSET, 0, Math.max(0, metrics.height() - height));
        context.fill(x - 1, y - 1, x + width + 1, y + height + 1, BORDER);
        context.fill(x, y, x + width, y + height, BACKGROUND);
        for (int index = 0; index < shown.lines().size(); index++) HunterMapFont.draw(context, font, shown.lines().get(index), x + PADDING, y + PADDING + index * line, TEXT);
    }

    private static void drawBounded(DrawContext context, Pending shown) {
        String label = CoordinateCensor.apply(shown.lines().getFirst().getString());
        var metrics = HunterMapUiScale.Metrics.now();
        TextRenderer font = shown.text();
        int swatch = shown.swatch() == 0 ? 0 : SWATCH_WIDTH;
        int roomWidth = Math.min(MAX_WIDTH, metrics.width() - MARGIN * 2) - 2;
        int roomHeight = Math.min(MAX_HEIGHT, metrics.height() - MARGIN * 2) - 2;
        int contentWidth = roomWidth - PADDING * 2 - swatch;
        int line = HunterMapFont.height(font) + LINE_GAP;
        int limit = Math.min(MAX_LINES, (roomHeight - PADDING * 2 + LINE_GAP) / line);
        if (contentWidth <= 0 || limit <= 0) return;
        List<String> lines = wrap(font, label, contentWidth, limit);
        if (lines.isEmpty()) return;
        int widest = 0;
        for (String text : lines) widest = Math.max(widest, HunterMapFont.width(font, text));
        int width = widest + PADDING * 2 + swatch, height = lines.size() * line - LINE_GAP + PADDING * 2;
        int x = Math.clamp(shown.x() + OFFSET, MARGIN, metrics.width() - MARGIN - width);
        int y = Math.clamp(shown.y() + OFFSET, MARGIN, metrics.height() - MARGIN - height);
        context.fill(x - 1, y - 1, x + width + 1, y + height + 1, BORDER);
        context.fill(x, y, x + width, y + height, BACKGROUND);
        if (swatch > 0) context.fill(x + PADDING, y + PADDING + 1, x + PADDING + swatch - 3,
            y + PADDING + HunterMapFont.height(font) - 1, shown.swatch());
        for (int index = 0; index < lines.size(); index++) HunterMapFont.draw(context, font, lines.get(index),
            x + PADDING + swatch, y + PADDING + index * line, TEXT);
    }

    private static List<String> wrap(TextRenderer font, String label, int width, int limit) {
        List<String> lines = new ArrayList<>();
        boolean truncated = false;
        paragraphs: for (String paragraph : label.split("\\R", -1)) {
            String remaining = paragraph.strip();
            if (remaining.isEmpty()) continue;
            while (!remaining.isEmpty()) {
                if (lines.size() == limit) { truncated = true; break paragraphs; }
                String kept = HunterMapFont.trim(font, remaining, width);
                if (kept.isEmpty()) { truncated = true; break paragraphs; }
                if (kept.length() < remaining.length()) {
                    int space = kept.lastIndexOf(' ');
                    if (space > 0) kept = kept.substring(0, space);
                }
                lines.add(kept);
                remaining = remaining.substring(kept.length()).stripLeading();
            }
        }
        if (truncated && !lines.isEmpty()) {
            int last = lines.size() - 1;
            int available = width - HunterMapFont.width(font, ELLIPSIS);
            if (available < 0) lines.remove(last);
            else lines.set(last, HunterMapFont.trim(font, lines.get(last), available) + ELLIPSIS);
        }
        return List.copyOf(lines);
    }
}
