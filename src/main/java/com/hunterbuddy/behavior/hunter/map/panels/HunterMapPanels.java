package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapTooltip;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapIcons;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapMouse;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapLayout;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;

public final class HunterMapPanels {
    public record Surface(GuiGraphicsExtractor context, Font text, int width, int bottom) {}
    private static final int MIN_WIDTH = 190;
    private static final int PANEL_WIDTH = 284;
    private static final int DESIGN_SCREEN_WIDTH = 960;
    private static final int GAP = 8;
    private static final int PANEL_GAP = 7;
    private static final int RIGHT_MARGIN = 12;
    private static final int FIRST_TOP = 11;
    private static final double MIN_MAP_SHARE = 0.6;
    private final List<HunterMapSidePanel> panels;
    private final int fixedCount;
    private final HunterMapPanelContents contents = new HunterMapPanelContents(CoordinateCensor::active);
    private final boolean[] open;
    private final boolean[] iconOpen;
    private final List<HunterMapPanelCard> placed = new ArrayList<>();
    private final HunterMapPanelScroll scrolling = new HunterMapPanelScroll();
    private int firstScrollingCard;
    private int scrollingTop;
    private int visibleBottom;
    private Font text;
    private int top = HunterMapLayout.TOP;

    public HunterMapPanels(List<HunterMapSidePanel> fixed, List<HunterMapSidePanel> details) {
        panels = Stream.concat(fixed.stream(), details.stream()).toList();
        fixedCount = fixed.size();
        open = new boolean[panels.size()];
        iconOpen = new boolean[panels.size()];
        for (int index = 0; index < panels.size(); index++) open[index] = panels.get(index).initiallyExpanded();
    }

    private static int width(int screenWidth) { return Math.clamp(screenWidth * PANEL_WIDTH / DESIGN_SCREEN_WIDTH, MIN_WIDTH, PANEL_WIDTH); }

    private static boolean compact(int screenWidth) { return screenWidth - width(screenWidth) - HunterMapLayout.MARGIN - RIGHT_MARGIN < screenWidth * MIN_MAP_SHARE; }

    public boolean expanded(int index, int screenWidth) { return compact(screenWidth) ? iconOpen[index] : open[index]; }

    public void revealTop() { scrolling.reset(); contents.invalidate(); }

    public void layoutTop(int top) { this.top = top; }

    public boolean contains(double x, double y) {
        return y < visibleBottom && placed.stream().anyMatch(card -> contains(card, x, y));
    }

    private boolean contains(HunterMapPanelCard card, double x, double y) {
        return y >= clipTop(card) && card.bounds().contains(x, y);
    }

    private int clipTop(HunterMapPanelCard card) {
        return card.index() < fixedCount && firstScrollingCard > 0 ? top : scrollingTop;
    }

    public boolean scroll(double x, double y, double vertical) {
        if (!contains(x, y)) return false;
        scrolling.move(vertical);
        return true;
    }

    public void draw(Surface surface, HunterMapMouse mouse) {
        layout(surface.width(), surface.bottom(), surface.text());
        var canvas = new HunterMapPanelPainter.Canvas(surface.context(), surface.text(), mouse.x(), mouse.y());
        String pinned = drawCards(surface, canvas, placed.subList(0, firstScrollingCard), top);
        String details = drawCards(surface, canvas, placed.subList(firstScrollingCard, placed.size()), scrollingTop);
        String tooltip = details != null ? details : pinned;
        if (tooltip != null && contains(mouse.x(), mouse.y())) HunterMapTooltip.showBounded(surface.text(), tooltip, mouse.x(), mouse.y());
    }

    private String drawCards(Surface surface, HunterMapPanelPainter.Canvas canvas, List<HunterMapPanelCard> cards, int clipTop) {
        if (cards.isEmpty() || clipTop >= visibleBottom) return null;
        surface.context().enableScissor(0, clipTop, surface.width(), visibleBottom);
        String tooltip = null;
        for (var card : cards) {
            if (card.bounds().y() >= visibleBottom || card.bounds().y() + card.bounds().height() <= clipTop) continue;
            String next = HunterMapPanelPainter.draw(canvas, card);
            if (next != null) tooltip = next;
        }
        surface.context().disableScissor();
        return canvas.mouseY() >= clipTop && canvas.mouseY() < visibleBottom ? tooltip : null;
    }

    void layout(int screenWidth, int limit, Font text) {
        this.text = text;
        visibleBottom = Math.max(top + 1, limit);
        placed.clear();
        int y = top + FIRST_TOP;
        int fixedBottom = top;
        int visibleFixed = 0;
        for (int index = 0; index < panels.size(); index++) {
            if (!panels.get(index).visible()) continue;
            var card = place(index, screenWidth, y, text);
            placed.add(card);
            y += card.bounds().height() + PANEL_GAP;
            if (index < fixedCount) {
                fixedBottom = y;
                visibleFixed = placed.size();
            }
        }
        boolean fixedFits = fixedBottom + HunterMapPanelPainter.HEADER <= visibleBottom;
        firstScrollingCard = fixedFits ? visibleFixed : 0;
        scrollingTop = fixedFits ? fixedBottom : top;
        scrolling.layout(y - PANEL_GAP, visibleBottom, HunterMapFont.height(text) + GAP);
        if (scrolling.offset() > 0) placed.subList(firstScrollingCard, placed.size()).replaceAll(card -> card.shifted(-scrolling.offset()));
    }

    private HunterMapPanelCard place(int index, int screenWidth, int y, Font text) {
        boolean icon = compact(screenWidth) && !iconOpen[index];
        int width = icon ? HunterMapPanelPainter.ICON : width(screenWidth);
        int x = Math.max(0, screenWidth - RIGHT_MARGIN - width);
        var presentation = icon ? HunterMapPanelCard.Presentation.ICON
            : expanded(index, screenWidth) ? HunterMapPanelCard.Presentation.OPEN : HunterMapPanelCard.Presentation.CLOSED;
        HunterMapPanelContents.Snapshot content = contents.read(panels.get(index), System.nanoTime());
        List<HunterMapPanelCard.Row> rows = rows(content, new HunterMapPanelCard.Bounds(x, y, width, 0), text, presentation);
        int bottom = rows.isEmpty() ? y + HunterMapPanelPainter.HEADER : rows.getLast().bounds().y() + rows.getLast().bounds().height() + GAP;
        return new HunterMapPanelCard(index, content, new HunterMapPanelCard.Bounds(x, y, width, bottom - y), presentation, rows);
    }

    private List<HunterMapPanelCard.Row> rows(HunterMapPanelContents.Snapshot snapshot, HunterMapPanelCard.Bounds bounds, Font text, HunterMapPanelCard.Presentation presentation) {
        if (presentation != HunterMapPanelCard.Presentation.OPEN) return List.of();
        List<HunterMapPanelCard.Row> rows = new ArrayList<>();
        int y = bounds.y() + HunterMapPanelPainter.HEADER;
        for (var content : snapshot.rows()) {
            int width = bounds.width() - HunterMapPanelPainter.INSET * 2, height = HunterMapPanelPainter.height(content, text, width);
            rows.add(new HunterMapPanelCard.Row(content, new HunterMapPanelCard.Bounds(bounds.x() + HunterMapPanelPainter.INSET, y, width, height)));
            y += height;
        }
        return rows;
    }

    public boolean click(MouseButtonEvent click, int screenWidth) {
        if (click.y() < top || click.y() >= visibleBottom) return false;
        for (var card : placed) {
            if (!contains(card, click.x(), click.y())) continue;
            if (click.button() != InputConstants.MOUSE_BUTTON_LEFT) return true;
            if (click.y() < card.bounds().y() + HunterMapPanelPainter.HEADER) {
                if (card.bounds().y() >= clipTop(card)) headerClick(card, click, screenWidth);
            } else activateRow(card, click);
            return true;
        }
        return false;
    }

    private void headerClick(HunterMapPanelCard card, MouseButtonEvent click, int screenWidth) {
        var panel = panels.get(card.index());
        int right = card.bounds().x() + card.bounds().width() - HunterMapPanelPainter.PADDING;
        boolean headline = card.panel().look() == HunterMapSidePanel.Look.HEADLINE;
        if (headline && panel.close() != null && click.x() >= right - HunterMapPanelPainter.CLOSE_ZONE) { panel.close().run(); contents.invalidate(); return; }
        if (!headline && panel.add() != null && click.x() >= right - HunterMapIcons.SIZE - HunterMapPanelPainter.ADD_ZONE && click.x() < right - HunterMapIcons.SIZE) { panel.add().run(); contents.invalidate(); return; }
        toggle(card.index(), screenWidth);
    }

    private void activateRow(HunterMapPanelCard card, MouseButtonEvent click) {
        for (var row : card.rows()) {
            boolean fullyVisible = row.bounds().y() >= clipTop(card) && row.bounds().y() + row.bounds().height() <= visibleBottom;
            if (fullyVisible && row.content() instanceof HunterMapPanelRow.Controls controls) {
                for (var button : HunterMapPanelPainter.children(controls, row.bounds(), text)) {
                    if (button.bounds().contains(click.x(), click.y()) && button.content().action() != null) {
                        button.content().action().run();
                        contents.invalidate();
                        return;
                    }
                }
            }
            if (fullyVisible && row.bounds().contains(click.x(), click.y()) && row.content().action() != null) {
                row.content().action().run();
                contents.invalidate();
                return;
            }
        }
    }

    private void toggle(int index, int screenWidth) {
        if (compact(screenWidth)) iconOpen[index] = !iconOpen[index];
        else open[index] = !open[index];
    }
}
