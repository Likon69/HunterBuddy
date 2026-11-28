package com.hunterbuddy.behavior.hunter.map.scale;

import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.tooltip.TooltipComponent;
import net.minecraft.text.Text;
import org.joml.Vector2i;

public final class HunterMapTooltip {
    private record Pending(TextRenderer text, List<Text> lines, int x, int y) {}

    private static final int OFFSET = 12;
    private static Pending pending;

    private HunterMapTooltip() {}

    public static void show(TextRenderer text, Text label, int x, int y) { show(text, List.of(label), x, y); }

    public static void show(TextRenderer text, List<Text> lines, int x, int y) { pending = new Pending(text, List.copyOf(lines), x, y); }

    public static void flush(DrawContext context) {
        Pending shown = pending;
        pending = null;
        if (shown == null) return;
        var metrics = HunterMapUiScale.Metrics.now();
        context.drawTooltipImmediately(shown.text(), shown.lines().stream().map(line -> TooltipComponent.of(line.asOrderedText())).toList(), shown.x(), shown.y(),
            (screenWidth, screenHeight, x, y, width, height) -> new Vector2i(Math.clamp(x + OFFSET, 0, Math.max(0, metrics.width() - width)),
                Math.clamp(y - OFFSET, 0, Math.max(0, metrics.height() - height))), null);
    }
}
