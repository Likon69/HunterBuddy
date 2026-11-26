package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapPanels;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotPause;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import java.util.List;
import java.util.Locale;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

final class HunterMapStatusBar {
    private static final int MARGIN = HunterMapLayout.MARGIN;
    private static final int TEXT_COLOR = HunterMapTheme.SCREEN_TEXT;
    private static final String HINT = "Click: select branch · Ctrl+click: add/remove · Drag: move map · Right-drag: select area · Right-click: menu";

    private final Screen screen;
    private final Supplier<TextRenderer> text;
    private final String server;
    private final HunterMapBranchSelection selection;
    private final Supplier<HunterMapPanels> panels;
    private final IntSupplier bottom;

    HunterMapStatusBar(Screen screen, Supplier<TextRenderer> text, String server, HunterMapBranchSelection selection, Supplier<HunterMapPanels> panels, IntSupplier bottom) {
        this.screen = screen;
        this.text = text;
        this.server = server;
        this.selection = selection;
        this.panels = panels;
        this.bottom = bottom;
    }

    void draw(DrawContext context, HunterAtlas atlas) {
        TextRenderer textRenderer = text.get();
        int width = screen.width, height = screen.height;
        int row = 0;
        HunterActivity activity = HunterActivity.current(server);
        List<String> lines;
        if (HunterBotPause.paused()) {
            lines = List.of("paused by user (you have control)");
        } else {
            if (panels.get().expanded(0, width)) {
                lines = List.of(activity.knownReason() ? activity.action() + " | Why: " + activity.reason() : activity.action());
            } else {
                lines = activity.lines();
            }
        }
        int hintWidth = textRenderer.getWidth(HINT);
        int hintLeft = width - MARGIN - hintWidth;
        for (String line : lines) {
            context.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(CoordinateCensor.apply(line), Math.max(0, width - MARGIN * 2)),
                MARGIN, height - bottom.getAsInt() + MARGIN + row++ * textRenderer.fontHeight, TEXT_COLOR);
        }
        if (!lines.isEmpty() && hintLeft > MARGIN + textRenderer.getWidth(CoordinateCensor.apply(lines.getFirst())) + MARGIN) {
            context.drawTextWithShadow(textRenderer, HINT, hintLeft, height - bottom.getAsInt() + MARGIN, TEXT_COLOR);
        }
        if (atlas.terrain().loading()) context.drawTextWithShadow(textRenderer, "Loading terrain",
            MARGIN, height - bottom.getAsInt() + MARGIN + row++ * textRenderer.fontHeight, TEXT_COLOR);
        if (atlas.unavailable()) context.drawTextWithShadow(textRenderer, "Map data unavailable",
            MARGIN, height - bottom.getAsInt() + MARGIN + row++ * textRenderer.fontHeight, TEXT_COLOR);
        if (!selection.ids().isEmpty()) context.drawTextWithShadow(textRenderer,
            String.format(Locale.ROOT, "%d branches, %.1f chunks", selection.ids().size(), selection.lengths().values().stream().mapToDouble(Double::doubleValue).sum()),
            MARGIN, height - bottom.getAsInt() + MARGIN + row++ * textRenderer.fontHeight, TEXT_COLOR);
        if (!atlas.plan().blocks().isEmpty()) context.drawTextWithShadow(textRenderer, "Planned coverage " + atlas.plan().percent() + "%",
            MARGIN, height - bottom.getAsInt() + MARGIN + row++ * textRenderer.fontHeight, TEXT_COLOR);
        HunterSelectionView.View shown = HunterSelectionView.shown(server);
        if (shown != null) context.drawTextWithShadow(textRenderer,
            textRenderer.trimToWidth(CoordinateCensor.apply(shown.text()), Math.max(0, width - MARGIN * 2)),
            MARGIN, height - bottom.getAsInt() + MARGIN + row++ * textRenderer.fontHeight, TEXT_COLOR);
    }
}
