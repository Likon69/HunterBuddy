package com.hunterbuddy.behavior.hunter.map.scale;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

public final class HunterMapTooltip {
    private record Pending(TextRenderer text, List<Text> lines, int x, int y) {}

    private static final int OFFSET = 12;
    private static final int PADDING = 4;
    private static final int LINE_GAP = 2;
    private static final int BORDER = HunterMapTheme.BUTTON_OUTLINE;
    private static final int BACKGROUND = HunterMapTheme.TOOLTIP_BACKGROUND;
    private static final int TEXT = HunterMapTheme.SCREEN_TEXT;
    private static Pending pending;

    private HunterMapTooltip() {}

    public static void show(TextRenderer text, Text label, int x, int y) { show(text, List.of(label), x, y); }

    public static void show(TextRenderer text, List<Text> lines, int x, int y) { pending = new Pending(text, List.copyOf(lines), x, y); }

    public static void flush(DrawContext context) {
        Pending shown = pending;
        pending = null;
        if (shown == null) return;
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
}
