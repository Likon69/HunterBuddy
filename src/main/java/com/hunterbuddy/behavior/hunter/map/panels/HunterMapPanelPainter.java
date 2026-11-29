package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapIcons;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapRound;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

final class HunterMapPanelPainter {
    static final int PADDING = 8;
    static final int INSET = 14;
    static final int HEADER = 24;
    static final int ICON = 24;
    private static final int PRIMARY_BUTTON = 28;
    private static final int SECONDARY_BUTTON = 25;
    private static final int DETAIL_GAP = 7;
    private static final int HEADING_HEIGHT = 26;
    private static final int HEADING_BOTTOM = 8;
    private static final int PROGRESS_HEIGHT = 30;
    private static final int METRICS_HEIGHT = 46;
    private static final int VALUE_OFFSET = 22;
    private static final int PROGRESS_BAR = 4;
    private static final int PROGRESS_GAP = 6;
    private static final int BUTTON_GAP = 6;
    private static final int TEXT_TOP = 6;
    private static final int PERCENT_MAX = 100;
    private static final float HEADING_SCALE = 1.25f;
    private static final int CARD_RADIUS = 5;
    private static final int HEADER_CAPTION = 0xff8fa3bc;
    private static final int SEPARATOR_HEIGHT = 7;
    private static final int METRICS_SPLIT = 138;
    private static final int METRICS_ROW = 256;
    private static final int UNIT_GAP = 2;
    private static final int ICON_GAP = 5;
    private static final float VALUE_SCALE = 2f;
    private static final int STRIPE_WIDTH = 3;
    private static final int SEPARATOR_COLOR = 0xff303e51;

    record Canvas(DrawContext context, TextRenderer text, int mouseX, int mouseY) {}

    static int height(HunterMapPanelRow row, int fontHeight) {
        int extra = fontHeight - HunterMapFont.BASE_HEIGHT;
        return switch (row) {
            case HunterMapPanelRow.Button button -> (button.style() == HunterMapButtonStyle.PRIMARY ? PRIMARY_BUTTON : SECONDARY_BUTTON) + BUTTON_GAP + extra;
            case HunterMapPanelRow.Controls controls -> SECONDARY_BUTTON + BUTTON_GAP + extra;
            case HunterMapPanelRow.Heading heading -> Math.max(HEADING_HEIGHT, TEXT_TOP + (int) Math.ceil(fontHeight * HunterMapFont.effectiveAtLeast(HEADING_SCALE)) + HEADING_BOTTOM);
            case HunterMapPanelRow.Progress progress -> PROGRESS_HEIGHT + extra;
            case HunterMapPanelRow.Metrics metrics -> METRICS_HEIGHT + extra * (1 + (int) VALUE_SCALE);
            case HunterMapPanelRow.Text text -> fontHeight + DETAIL_GAP;
            case HunterMapPanelRow.Pair pair -> fontHeight + DETAIL_GAP;
            case HunterMapPanelRow.Separator separator -> SEPARATOR_HEIGHT;
            case HunterMapPanelRow.Link link -> fontHeight + DETAIL_GAP;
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
        net.minecraft.text.Text title = net.minecraft.text.Text.literal(CoordinateCensor.apply(panel.title()));
        if (panel.look() == HunterMapSidePanel.Look.HEADLINE) title = title.copy().formatted(net.minecraft.util.Formatting.BOLD);
        int reserved = panel.look() == HunterMapSidePanel.Look.HEADLINE ? (panel.closable() ? CLOSE_ZONE : 0) : HunterMapIcons.SIZE + (panel.addable() ? ADD_ZONE : 0);
        HunterMapFont.draw(canvas.context(), canvas.text(), net.minecraft.text.Text.literal(HunterMapFont.trim(canvas.text(), title.getString(), Math.max(0, bounds.width() - INSET - PADDING - reserved))).setStyle(title.getStyle()),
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
        if (content instanceof HunterMapPanelRow.Controls controls) return drawInline(canvas, row, controls);
        if (content instanceof HunterMapPanelRow.Separator) {
            canvas.context().fill(bounds.x(), bounds.y() + SEPARATOR_HEIGHT / 2, bounds.x() + bounds.width(), bounds.y() + SEPARATOR_HEIGHT / 2 + 1, SEPARATOR_COLOR);
            return null;
        }
        if (content instanceof HunterMapPanelRow.Pair pair) return drawPair(canvas, row, pair);
        boolean hovered = bounds.contains(canvas.mouseX(), canvas.mouseY());
        if (content.button()) {
            int bottom = bounds.y() + bounds.height() - BUTTON_GAP;
            if (content.style() == HunterMapButtonStyle.OUTLINE) HunterMapRound.fill(canvas.context(), bounds.x(), bounds.y(), bounds.x() + bounds.width(), bottom, HunterMapTheme.BUTTON_OUTLINE);
            int inset = content.style() == HunterMapButtonStyle.OUTLINE ? 1 : 0;
            HunterMapRound.fill(canvas.context(), bounds.x() + inset, bounds.y() + inset, bounds.x() + bounds.width() - inset, bottom - inset,
                hovered && content.action() != null ? content.style().hover() : content.style().background());
            if (content instanceof HunterMapPanelRow.Button button && button.icon().drawn()) return drawIconButton(canvas, row, button, hovered);
        }
        String label = CoordinateCensor.apply(content.text());
        if (content instanceof HunterMapPanelRow.Metrics) return drawMetrics(canvas, row);
        float scale = content instanceof HunterMapPanelRow.Heading ? HEADING_SCALE : 1;
        drawText(canvas, row, label, scale);
        if (content instanceof HunterMapPanelRow.Progress) {
            drawPercent(canvas, row);
            drawProgress(canvas.context(), row);
        }
        return hovered && HunterMapFont.width(canvas.text(), label) * (scale == 1 ? 1 : HunterMapFont.effectiveAtLeast(scale)) > bounds.width() - textOffset(row) * 2 ? label : null;
    }

    private static String drawIconButton(Canvas canvas, HunterMapPanelCard.Row row, HunterMapPanelRow.Button button, boolean hovered) {
        var bounds = row.bounds();
        String label = CoordinateCensor.apply(button.text());
        int content = HunterMapIcons.SIZE + ICON_GAP + HunterMapFont.width(canvas.text(), label);
        int at = bounds.x() + (bounds.width() - content) / 2;
        int middle = bounds.y() + (bounds.height() - BUTTON_GAP) / 2;
        button.icon().draw(canvas.context(), at + HunterMapIcons.SIZE / 2, middle, button.style().text());
        HunterMapFont.draw(canvas.context(), canvas.text(), label, at + HunterMapIcons.SIZE + ICON_GAP, middle - HunterMapFont.height(canvas.text()) / 2 + 1, button.style().text());
        return null;
    }

    private static String drawPair(Canvas canvas, HunterMapPanelCard.Row row, HunterMapPanelRow.Pair pair) {
        var bounds = row.bounds();
        String value = CoordinateCensor.apply(pair.value());
        int valueWidth = HunterMapFont.width(canvas.text(), value);
        HunterMapFont.draw(canvas.context(), canvas.text(), HunterMapFont.trim(canvas.text(), CoordinateCensor.apply(pair.label()), Math.max(0, bounds.width() - PADDING - valueWidth)),
            bounds.x(), bounds.y() + TEXT_TOP, HunterMapTheme.TEXT_DIM);
        HunterMapFont.draw(canvas.context(), canvas.text(), value, bounds.x() + bounds.width() - valueWidth, bounds.y() + TEXT_TOP, pair.valueColor());
        return null;
    }

    private static String drawInline(Canvas canvas, HunterMapPanelCard.Row row, HunterMapPanelRow.Controls controls) {
        var buttons = HunterMapPanelInline.place(controls, row.bounds(), canvas.text()::getWidth);
        int right = buttons.isEmpty() ? row.bounds().x() + row.bounds().width() : buttons.getFirst().bounds().x();
        String label = CoordinateCensor.apply(controls.text());
        HunterMapFont.draw(canvas.context(), canvas.text(), HunterMapFont.trim(canvas.text(), label, Math.max(0, right - row.bounds().x() - PADDING)),
            row.bounds().x(), row.bounds().y() + TEXT_TOP, HunterMapTheme.TEXT);
        String tooltip = null;
        for (var button : buttons) {
            String next = drawRow(canvas, button);
            if (next != null) tooltip = next;
        }
        return tooltip;
    }

    private static int textOffset(HunterMapPanelCard.Row row) { return row.content().button() ? PADDING : 0; }

    private static void drawText(Canvas canvas, HunterMapPanelCard.Row row, String label, float scale) {
        var bounds = row.bounds();
        double effective = scale == 1 ? 1 : HunterMapFont.effectiveAtLeast(scale);
        HunterMapFont.drawAtLeast(canvas.context(), canvas.text(), HunterMapFont.trim(canvas.text(), label, Math.max(0, (int) ((bounds.width() - textOffset(row) * 2) / effective))),
            bounds.x() + textOffset(row), bounds.y() + TEXT_TOP, row.content().color(), scale);
    }

    private static void drawPercent(Canvas canvas, HunterMapPanelCard.Row row) {
        var bounds = row.bounds();
        String percent = ((HunterMapPanelRow.Progress) row.content()).percent() + "%";
        HunterMapFont.draw(canvas.context(), canvas.text(), percent, bounds.x() + bounds.width() - HunterMapFont.width(canvas.text(), percent), bounds.y() + TEXT_TOP, HunterMapTheme.TOOL_ICON_ACTIVE);
    }

    private static void drawProgress(DrawContext context, HunterMapPanelCard.Row row) {
        var bounds = row.bounds();
        int x = bounds.x(), right = bounds.x() + bounds.width();
        int y = bounds.y() + bounds.height() - PROGRESS_BAR - PROGRESS_GAP;
        HunterMapRound.fill(context, x, y, right, y + PROGRESS_BAR, HunterMapTheme.BUTTON, 2);
        int percent = Math.clamp(((HunterMapPanelRow.Progress) row.content()).percent(), 0, PERCENT_MAX);
        HunterMapRound.fill(context, x, y, x + (right - x) * percent / PERCENT_MAX, y + PROGRESS_BAR, HunterMapTheme.TRAIL_LINE, 2);
    }

    private static String drawMetrics(Canvas canvas, HunterMapPanelCard.Row row) {
        var bounds = row.bounds();
        var metrics = ((HunterMapPanelRow.Metrics) row.content()).metrics();
        int left = bounds.width() * METRICS_SPLIT / METRICS_ROW;
        String first = drawMetric(canvas, new HunterMapPanelCard.Bounds(bounds.x(), bounds.y(), left, bounds.height()), metrics.leftLabel(), metrics.leftValue(), "");
        String second = drawMetric(canvas, new HunterMapPanelCard.Bounds(bounds.x() + left, bounds.y(), bounds.width() - left, bounds.height()), metrics.rightLabel(), metrics.rightValue(), metrics.rightUnit());
        return first != null ? first : second;
    }

    private static String drawMetric(Canvas canvas, HunterMapPanelCard.Bounds bounds, String label, String value, String unit) {
        int width = Math.max(0, bounds.width() - PADDING);
        HunterMapFont.draw(canvas.context(), canvas.text(), HunterMapFont.trim(canvas.text(), label.toUpperCase(java.util.Locale.ROOT), width), bounds.x(), bounds.y() + TEXT_TOP, HunterMapTheme.TEXT_DIM);
        int valueWidth = Math.max(1, HunterMapFont.width(canvas.text(), value));
        int unitWidth = unit.isEmpty() ? 0 : HunterMapFont.width(canvas.text(), unit) + UNIT_GAP;
        String shownUnit = valueWidth + unitWidth <= width ? unit : "";
        int reserved = shownUnit.isEmpty() ? 0 : unitWidth;
        float wanted = Math.max(1f, Math.min(VALUE_SCALE, (float) (width - reserved) / valueWidth));
        float scale = (float) HunterMapFont.effective(wanted);
        int valueTop = bounds.y() + VALUE_OFFSET + HunterMapFont.extra(canvas.text());
        HunterMapFont.draw(canvas.context(), canvas.text(), value, bounds.x(), valueTop, HunterMapTheme.TEXT, wanted);
        if (!shownUnit.isEmpty()) {
            int baseline = valueTop + (int) (HunterMapFont.height(canvas.text()) * scale) - HunterMapFont.height(canvas.text());
            HunterMapFont.draw(canvas.context(), canvas.text(), shownUnit, bounds.x() + (int) (valueWidth * scale) + UNIT_GAP, baseline, HunterMapTheme.TEXT_DIM);
        }
        boolean reduced = scale < VALUE_SCALE || shownUnit.length() < unit.length();
        return reduced && bounds.contains(canvas.mouseX(), canvas.mouseY()) ? value + (unit.isEmpty() ? "" : " " + unit) : null;
    }
}
