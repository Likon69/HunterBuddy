package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapIcons;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapRound;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class HunterMapPanelPainter {
    static final int PADDING = 8;
    static final int INSET = 14;
    static final int HEADER = 24;
    static final int ICON = 24;
    private static final int PROGRESS_BAR = 4;
    private static final int PROGRESS_GAP = 6;
    private static final int PERCENT_MAX = 100;
    private static final int CARD_RADIUS = 5;
    private static final int HEADER_CAPTION = 0xff8fa3bc;
    private static final int STRIPE_WIDTH = 3;
    private static final int SEPARATOR_COLOR = 0xff303e51;

    record Canvas(GuiGraphicsExtractor context, Font text, int mouseX, int mouseY) {}

    static int height(HunterMapPanelRow row, Font text, int width) { return layout(row, text, width).height(); }

    private static HunterPanelRowLayout.Layout layout(HunterMapPanelRow row, Font text, int width) {
        return HunterPanelRowLayout.of(row, width, HunterMapFont.height(text), measure(text), CoordinateCensor::apply);
    }

    static java.util.List<HunterMapPanelCard.Row> children(HunterMapPanelRow.Controls controls, HunterMapPanelCard.Bounds bounds, Font text) {
        return HunterMapPanelInline.place(controls, bounds, layout(controls, text, bounds.width()));
    }

    private static HunterPanelRowLayout.Measure styled(Font text, net.minecraft.network.chat.Style style) {
        return new HunterPanelRowLayout.Measure() {
            @Override public double width(String string, double relative) { return HunterMapFont.width(text, net.minecraft.network.chat.Component.literal(string).setStyle(style)); }

            @Override public double effective(double relative) { return HunterMapFont.effective(relative); }
        };
    }

    static HunterPanelRowLayout.Measure measure(Font text) {
        return new HunterPanelRowLayout.Measure() {
            @Override public double width(String string, double relative) { return HunterMapFont.width(text, string) * (relative == 1 ? 1 : HunterMapFont.effective(relative)); }

            @Override public double effective(double relative) { return HunterMapFont.effective(relative); }
        };
    }

    private HunterMapPanelPainter() {}

    static String draw(Canvas canvas, HunterMapPanelCard card) {
        var bounds = card.bounds();
        HunterMapRound.fill(canvas.context(), bounds.x(), bounds.y(), bounds.x() + bounds.width(), bounds.y() + bounds.height(), card.panel().stripe() != 0 ? HunterMapTheme.PANEL_ORDER : HunterMapTheme.PANEL, CARD_RADIUS);
        if (card.panel().stripe() != 0) canvas.context().fill(bounds.x(), bounds.y(), bounds.x() + STRIPE_WIDTH, bounds.y() + bounds.height(), card.panel().stripe());
        drawHeader(canvas, card);
        String tooltip = null;
        for (var row : card.rows()) {
            String next = drawRow(canvas, row);
            if (next != null) tooltip = next;
        }
        return tooltip;
    }

    static final int CLOSE_ZONE = 20;
    static final int ADD_ZONE = 18;

    private static void drawHeader(Canvas canvas, HunterMapPanelCard card) {
        var bounds = card.bounds();
        var panel = card.panel();
        if (card.presentation() == HunterMapPanelCard.Presentation.ICON) {
            HunterMapFont.draw(canvas.context(), canvas.text(), panel.icon(), bounds.x() + PADDING, bounds.y() + PADDING, HunterMapTheme.ACCENT);
            return;
        }
        int right = bounds.x() + bounds.width() - PADDING;
        int middle = bounds.y() + HEADER / 2;
        boolean open = card.presentation() == HunterMapPanelCard.Presentation.OPEN;
        int color = switch (panel.look()) {
            case HEADLINE -> HunterMapTheme.HEADLINE_TITLE;
            case ROW -> HunterMapTheme.TEXT;
            case CAPTION -> HEADER_CAPTION;
        };
        net.minecraft.network.chat.Component title = net.minecraft.network.chat.Component.literal(CoordinateCensor.apply(panel.title()));
        if (panel.look() == HunterMapSidePanel.Look.HEADLINE) title = title.copy().withStyle(net.minecraft.ChatFormatting.BOLD);
        int reserved = panel.look() == HunterMapSidePanel.Look.HEADLINE ? (panel.closable() ? CLOSE_ZONE : 0) : HunterMapIcons.SIZE + (panel.addable() ? ADD_ZONE : 0);
        HunterMapFont.draw(canvas.context(), canvas.text(), net.minecraft.network.chat.Component.literal(HunterPanelRowLayout.ellipsize(title.getString(), Math.max(0, bounds.width() - INSET - PADDING - reserved), 1, styled(canvas.text(), title.getStyle()))).setStyle(title.getStyle()),
            bounds.x() + INSET, middle - HunterMapFont.height(canvas.text()) / 2 + 1, color);
        if (panel.look() == HunterMapSidePanel.Look.HEADLINE) {
            if (panel.closable()) HunterMapFont.draw(canvas.context(), canvas.text(), "\u00d7", right - HunterMapFont.width(canvas.text(), "\u00d7"), middle - HunterMapFont.height(canvas.text()) / 2 + 1, HunterMapTheme.CLOSE);
            return;
        }
        (open ? HunterMapIcons.CHEVRON_UP : HunterMapIcons.CHEVRON).draw(canvas.context(), right - HunterMapIcons.SIZE / 2, middle + 1, HunterMapTheme.CLOSE);
        if (panel.addable()) HunterMapFont.draw(canvas.context(), canvas.text(), "+", right - HunterMapIcons.SIZE - ADD_ZONE / 2 - HunterMapFont.width(canvas.text(), "+") / 2, middle - HunterMapFont.height(canvas.text()) / 2 + 1, HunterMapTheme.TOOL_ICON_ACTIVE);
    }

    private static String drawRow(Canvas canvas, HunterMapPanelCard.Row row) {
        var bounds = row.bounds();
        var content = row.content();
        if (content instanceof HunterMapPanelRow.Separator) {
            canvas.context().fill(bounds.x(), bounds.y() + HunterPanelRowLayout.SEPARATOR_HEIGHT / 2, bounds.x() + bounds.width(), bounds.y() + HunterPanelRowLayout.SEPARATOR_HEIGHT / 2 + 1, SEPARATOR_COLOR);
            return null;
        }
        boolean hovered = bounds.contains(canvas.mouseX(), canvas.mouseY());
        var layout = layout(content, canvas.text(), bounds.width());
        if (content.button()) {
            int bottom = bounds.y() + bounds.height() - HunterPanelRowLayout.BUTTON_GAP;
            if (content.style() == HunterMapButtonStyle.OUTLINE) HunterMapRound.fill(canvas.context(), bounds.x(), bounds.y(), bounds.x() + bounds.width(), bottom, HunterMapTheme.BUTTON_OUTLINE);
            int inset = content.style() == HunterMapButtonStyle.OUTLINE ? 1 : 0;
            HunterMapRound.fill(canvas.context(), bounds.x() + inset, bounds.y() + inset, bounds.x() + bounds.width() - inset, bottom - inset,
                hovered && content.action() != null ? content.style().hover() : content.style().background());
        }
        for (var piece : layout.pieces()) {
            HunterMapFont.draw(canvas.context(), canvas.text(), piece.text(), bounds.x() + piece.x(), bounds.y() + piece.y(), color(piece.role(), content), piece.relative());
        }
        if (content instanceof HunterMapPanelRow.Button button) for (var icon : layout.icons()) button.icon().draw(canvas.context(), bounds.x() + icon.x(), bounds.y() + icon.y(), button.style().text());
        if (content instanceof HunterMapPanelRow.Progress) drawProgress(canvas.context(), row);
        if (content instanceof HunterMapPanelRow.Controls controls) {
            String child = null;
            for (var button : children(controls, bounds, canvas.text())) {
                String next = drawRow(canvas, button);
                if (next != null) child = next;
            }
            if (child != null) return child;
        }
        if (hovered && !content.tooltip().isBlank()) return CoordinateCensor.apply(content.tooltip());
        return hovered && layout.truncated() ? layout.full() : null;
    }

    private static int color(HunterPanelRowLayout.Role role, HunterMapPanelRow content) {
        return switch (role) {
            case PAIR_LABEL, METRIC_LABEL, UNIT -> HunterMapTheme.TEXT_DIM;
            case PAIR_VALUE -> ((HunterMapPanelRow.Pair) content).valueColor();
            case PERCENT -> HunterMapTheme.TOOL_ICON_ACTIVE;
            case VALUE -> HunterMapTheme.TEXT;
            case TEXT, BUTTON, HEADING, PROGRESS_LABEL -> content.color();
        };
    }

    private static void drawProgress(GuiGraphicsExtractor context, HunterMapPanelCard.Row row) {
        var bounds = row.bounds();
        int x = bounds.x(), right = bounds.x() + bounds.width();
        int y = bounds.y() + bounds.height() - PROGRESS_BAR - PROGRESS_GAP;
        HunterMapRound.fill(context, x, y, right, y + PROGRESS_BAR, HunterMapTheme.BUTTON, 2);
        int percent = Math.clamp(((HunterMapPanelRow.Progress) row.content()).percent(), 0, PERCENT_MAX);
        HunterMapRound.fill(context, x, y, x + (right - x) * percent / PERCENT_MAX, y + PROGRESS_BAR, HunterMapTheme.TRAIL_LINE, 2);
    }
}
