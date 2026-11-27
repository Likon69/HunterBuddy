package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapLayout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

public final class HunterMapPanels {
    private record Placed(int index, HunterMapSidePanel panel, int x, int y, int width, int height, List<HunterMapPanelRow> rows, boolean icon) {
        boolean contains(double px, double py) { return px >= x && px < x + width && py >= y && py < y + height; }
    }

    private static final int WIDTH = 190;
    private static final int ICON = 18;
    private static final int GAP = 4;
    private static final double MIN_MAP_SHARE = 0.6;
    private static final int FRAME = HunterMapTheme.PANEL;
    private static final int BORDER = HunterMapTheme.BORDER;
    private static final int HOVER = HunterMapTheme.HOVER;
    private static final int BUTTON = HunterMapTheme.BUTTON;
    private static final int TITLE = HunterMapTheme.ACCENT;
    private final List<HunterMapSidePanel> panels;
    private final boolean[] open;
    private final boolean[] iconOpen;
    private final List<Placed> placed = new ArrayList<>();
    private int visibleBottom;
    private final HunterMapPanelScroll scrolling = new HunterMapPanelScroll();

    public HunterMapPanels(List<HunterMapSidePanel> panels) {
        this.panels = panels;
        open = new boolean[panels.size()];
        iconOpen = new boolean[panels.size()];
        java.util.Arrays.fill(open, true);
    }

    private static boolean compact(int screenWidth) { return screenWidth - WIDTH - HunterMapLayout.MARGIN * 2 < screenWidth * MIN_MAP_SHARE; }

    public boolean expanded(int index, int screenWidth) { return compact(screenWidth) ? iconOpen[index] : open[index]; }

    public void revealTop() { scrolling.reset(); }

    public boolean contains(double x, double y) {
        return y >= HunterMapLayout.TOP && y < visibleBottom && placed.stream().anyMatch(item -> item.contains(x, y));
    }

    public boolean scroll(double x, double y, double vertical) {
        if (!contains(x, y)) return false;
        scrolling.move(vertical);
        return true;
    }

    public void draw(DrawContext context, int mouseX, int mouseY, int screenWidth, int limit, TextRenderer text) {
        layout(screenWidth, limit, text);
        visibleBottom = Math.max(HunterMapLayout.TOP + 1, limit);
        context.enableScissor(0, HunterMapLayout.TOP, screenWidth, Math.max(HunterMapLayout.TOP + 1, limit));
        String tooltip = null;
        for (Placed item : placed) {
            context.fill(item.x(), item.y(), item.x() + item.width(), item.y() + item.height(), BORDER);
            context.fill(item.x() + 1, item.y() + 1, item.x() + item.width() - 1, item.y() + item.height() - 1, item.contains(mouseX, mouseY) && item.icon() ? HOVER : FRAME);
            if (item.icon()) {
                context.drawCenteredTextWithShadow(text, item.panel().icon(), item.x() + ICON / 2, item.y() + (ICON - text.fontHeight) / 2 + 1, TITLE);
                continue;
            }
            int row = rowHeight(text);
            context.drawTextWithShadow(text, (expanded(item.index(), screenWidth) ? "v " : "> ") + item.panel().title(), item.x() + 5, item.y() + 3, TITLE);
            for (int number = 0; number < item.rows().size() && item.y() + row * (number + 2) <= visibleBottom; number++) {
                String hovered = drawRow(context, text, item, item.rows().get(number), item.y() + row + number * row, row, mouseX, mouseY);
                if (hovered != null) tooltip = hovered;
            }
        }
        context.disableScissor();
        if (tooltip != null) context.drawTooltip(text, Text.literal(tooltip), mouseX, mouseY);
    }

    private String drawRow(DrawContext context, TextRenderer text, Placed item, HunterMapPanelRow row, int y, int height, int mouseX, int mouseY) {
        boolean hovered = row.action() != null && mouseX >= item.x() && mouseX < item.x() + item.width() && mouseY >= y && mouseY < y + height;
        if (row.button()) {
            context.fill(item.x() + 4, y, item.x() + item.width() - 4, y + height - 1, BORDER);
            context.fill(item.x() + 5, y + 1, item.x() + item.width() - 5, y + height - 2, hovered ? HOVER : BUTTON);
        } else if (hovered) context.fill(item.x() + 1, y, item.x() + item.width() - 1, y + height, HOVER);
        context.drawTextWithShadow(text, text.trimToWidth(CoordinateCensor.apply(row.text()), item.width() - 14), item.x() + 7, y + 2, row.color());
        String label = CoordinateCensor.apply(row.text());
        return hovered && y >= HunterMapLayout.TOP && text.getWidth(label) > item.width() - 14 ? label : null;
    }

    private int rowHeight(TextRenderer text) { return text.fontHeight + 4; }

    private void layout(int screenWidth, int limit, TextRenderer text) {
        placed.clear();
        boolean compact = compact(screenWidth);
        int y = HunterMapLayout.TOP + HunterMapLayout.MARGIN;
        for (int index = 0; index < panels.size(); index++) {
            HunterMapSidePanel panel = panels.get(index);
            if (!panel.visible()) continue;
            if (compact && !iconOpen[index]) {
                placed.add(new Placed(index, panel, screenWidth - HunterMapLayout.MARGIN - ICON, y, ICON, ICON, List.of(), true));
                y += ICON + GAP;
                continue;
            }
            List<HunterMapPanelRow> rows = expanded(index, screenWidth) ? panel.rows() : List.of();
            int height = rowHeight(text) * (1 + rows.size()) + 4;
            placed.add(new Placed(index, panel, screenWidth - HunterMapLayout.MARGIN - WIDTH, y, WIDTH, height, rows, false));
            y += height + GAP;
        }
        scrolling.layout(y - GAP, limit, rowHeight(text));
        if (scrolling.offset() > 0) placed.replaceAll(item -> new Placed(item.index(), item.panel(), item.x(), item.y() - scrolling.offset(),
            item.width(), item.height(), item.rows(), item.icon()));
    }

    public boolean click(Click click, int screenWidth, TextRenderer text) {
        if (click.button() != 0 && click.button() != 1) return false;
        if (click.y() < HunterMapLayout.TOP || click.y() >= visibleBottom) return false;
        for (Placed item : placed) {
            if (!item.contains(click.x(), click.y())) continue;
            if (click.button() != 0) return true;
            if (item.icon()) iconOpen[item.index()] = true;
            else if (click.y() < item.y() + rowHeight(text)) toggle(item.index(), screenWidth);
            else {
                int number = (int) ((click.y() - item.y() - rowHeight(text)) / rowHeight(text));
                boolean clickableRow = (number >= 0 && number < item.rows().size() && item.y() + rowHeight(text) * (number + 1) >= HunterMapLayout.TOP
                    && item.y() + rowHeight(text) * (number + 2) <= visibleBottom
                    && item.rows().get(number).action() != null);
                if (clickableRow) item.rows().get(number).action().run();
            }
            return true;
        }
        return false;
    }

    private void toggle(int index, int screenWidth) {
        if (compact(screenWidth)) iconOpen[index] = false;
        else open[index] = !open[index];
    }
}
