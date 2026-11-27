package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapPanels;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotPause;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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

    HunterMapStatusBar(Screen screen, Supplier<TextRenderer> text, String server, HunterMapBranchSelection selection, Supplier<HunterMapPanels> panels) {
        this.screen = screen;
        this.text = text;
        this.server = server;
        this.selection = selection;
        this.panels = panels;
    }

    List<String> lines(HunterAtlas atlas) {
        List<String> lines = new ArrayList<>();
        HunterActivity activity = HunterActivity.current(server);
        if (HunterBotPause.paused()) lines.add("paused by user (you have control)");
        else if (panels.get().expanded(0, screen.width)) lines.add(activity.knownReason() ? activity.action() + " | Why: " + activity.reason() : activity.action());
        else lines.addAll(activity.lines());
        lines.replaceAll(CoordinateCensor::apply);
        if (atlas.terrain().loading()) lines.add("Loading terrain");
        if (atlas.unavailable()) lines.add("Map data unavailable");
        if (!selection.ids().isEmpty()) lines.add(String.format(Locale.ROOT, "%d branches, %.1f chunks", selection.ids().size(),
            selection.lengths().values().stream().mapToDouble(Double::doubleValue).sum()));
        if (!atlas.plan().blocks().isEmpty()) lines.add("Planned coverage " + atlas.plan().percent() + "%");
        HunterSelectionView.View shown = HunterSelectionView.shown(server);
        if (shown != null) lines.add(CoordinateCensor.apply(shown.text()));
        return lines;
    }

    void draw(DrawContext context, HunterAtlas atlas) {
        TextRenderer textRenderer = text.get();
        int width = screen.width;
        List<String> lines = lines(atlas);
        int top = screen.height - MARGIN - lines.size() * textRenderer.fontHeight;
        int row = 0;
        for (String line : lines) context.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(line, Math.max(0, width - MARGIN * 2)), MARGIN, top + row++ * textRenderer.fontHeight, TEXT_COLOR);
        int hintLeft = width - MARGIN - textRenderer.getWidth(HINT);
        if (!lines.isEmpty() && hintLeft > MARGIN + textRenderer.getWidth(lines.getFirst()) + MARGIN) context.drawTextWithShadow(textRenderer, HINT, hintLeft, top, TEXT_COLOR);
    }
}
