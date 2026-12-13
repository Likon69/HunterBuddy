package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapIcons;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;

final class HunterPanelRowLayout {
    interface Measure {
        double width(String text, double relative);

        double effective(double relative);
    }

    enum Role { TEXT, BUTTON, HEADING, PAIR_LABEL, PAIR_VALUE, PROGRESS_LABEL, PERCENT, METRIC_LABEL, VALUE, UNIT }

    record Piece(Role role, String text, int x, int y, double relative) {}

    record Icon(int x, int y) {}

    record Box(int x, int y, int width, int height) {}

    record Layout(int height, List<Piece> pieces, List<Icon> icons, List<Box> boxes, boolean truncated, String full) {
        Layout(int height, List<Piece> pieces, List<Icon> icons, boolean truncated, String full) { this(height, pieces, icons, List.of(), truncated, full); }
    }

    static final int PADDING = HunterMapPanelPainter.PADDING;
    static final int BUTTON_GAP = 6;
    static final int SEPARATOR_HEIGHT = 7;
    static final float HEADING_SCALE = 1.25f;
    static final float VALUE_SCALE = 2f;
    private static final int PRIMARY_BUTTON = 28;
    private static final int SECONDARY_BUTTON = 25;
    private static final int DETAIL_GAP = 7;
    private static final int HEADING_HEIGHT = 26;
    private static final int HEADING_BOTTOM = 8;
    private static final int PROGRESS_HEIGHT = 30;
    private static final int METRICS_HEIGHT = 46;
    private static final int VALUE_OFFSET = 22;
    static final int TEXT_TOP = 6;
    private static final int UNIT_GAP = 2;
    private static final int ICON_GAP = 5;
    private static final int LINE_GAP = 2;
    private static final int INLINE_GAP = 4;
    private static final int LABEL_GAP = 8;
    private static final int METRICS_SPLIT = 138;
    private static final int METRICS_ROW = 256;
    private static final int BUTTON_LINES = 4;
    private static final String ELLIPSIS = "…";

    private HunterPanelRowLayout() {}

    static Layout of(HunterMapPanelRow row, int width, int fontHeight, Measure measure, UnaryOperator<String> mask) {
        int extra = fontHeight - HunterMapFont.BASE_HEIGHT;
        return switch (row) {
            case HunterMapPanelRow.Button button -> button(button, width, fontHeight, extra, measure, mask);
            case HunterMapPanelRow.Controls controls -> controls(controls, width, fontHeight, extra, measure, mask);
            case HunterMapPanelRow.Heading heading -> heading(mask.apply(heading.text()), width, fontHeight, measure);
            case HunterMapPanelRow.Progress progress -> progress(mask.apply(progress.text()), progress.percent(), width, extra, measure);
            case HunterMapPanelRow.Metrics metrics -> metrics(metrics.metrics(), width, extra, measure);
            case HunterMapPanelRow.Text text -> single(mask.apply(text.text()), width, fontHeight, measure);
            case HunterMapPanelRow.Link link -> single(mask.apply(link.text()), width, fontHeight, measure);
            case HunterMapPanelRow.Pair pair -> pair(mask.apply(pair.label()), mask.apply(pair.value()), width, fontHeight, measure);
            case HunterMapPanelRow.Separator separator -> bare(SEPARATOR_HEIGHT);
        };
    }

    static String ellipsize(String text, int room, double relative, Measure measure) {
        if (measure.width(text, relative) <= room) return text;
        for (int kept = text.length() - 1; kept >= 1; kept--) {
            String trimmed = text.substring(0, kept).stripTrailing() + ELLIPSIS;
            if (measure.width(trimmed, relative) <= room) return trimmed;
        }
        return measure.width(ELLIPSIS, relative) <= room ? ELLIPSIS : "";
    }

    static List<String> wrap(String text, int room, int maxLines, double relative, Measure measure) {
        if (measure.width(text, relative) <= room || maxLines <= 1) return List.of(ellipsize(text, room, relative, measure));
        String[] words = text.split(" ");
        StringBuilder first = new StringBuilder();
        int used = 0;
        while (used < words.length) {
            String candidate = first.isEmpty() ? words[used] : first + " " + words[used];
            if (measure.width(candidate, relative) > room) break;
            first = new StringBuilder(candidate);
            used++;
        }
        if (first.isEmpty()) { first = new StringBuilder(ellipsize(words[0], room, relative, measure)); used = 1; }
        String rest = String.join(" ", java.util.Arrays.copyOfRange(words, used, words.length));
        if (rest.isEmpty()) return List.of(first.toString());
        List<String> lines = new ArrayList<>(List.of(first.toString()));
        lines.addAll(wrap(rest, room, maxLines - 1, relative, measure));
        return lines;
    }

    private static Layout bare(int height) { return new Layout(height, List.of(), List.of(), false, ""); }

    private static Layout single(String text, int width, int fontHeight, Measure measure) {
        String fitted = ellipsize(text, width, 1, measure);
        return new Layout(fontHeight + DETAIL_GAP, List.of(new Piece(Role.TEXT, fitted, 0, TEXT_TOP, 1)), List.of(), !fitted.equals(text), text);
    }

    private static Layout heading(String text, int width, int fontHeight, Measure measure) {
        String fitted = ellipsize(text, width, HEADING_SCALE, measure);
        int height = Math.max(HEADING_HEIGHT, TEXT_TOP + (int) Math.ceil(fontHeight * measure.effective(HEADING_SCALE)) + HEADING_BOTTOM);
        return new Layout(height, List.of(new Piece(Role.HEADING, fitted, 0, TEXT_TOP, HEADING_SCALE)), List.of(), !fitted.equals(text), text);
    }

    private static Layout pair(String label, String value, int width, int fontHeight, Measure measure) {
        int labelRoom = (int) Math.ceil(measure.width(label, 1)) + PADDING;
        String shownValue = ellipsize(value, Math.max(width - labelRoom, width / 2), 1, measure);
        int valueWidth = (int) Math.ceil(measure.width(shownValue, 1));
        String fitted = ellipsize(label, Math.max(0, width - PADDING - valueWidth), 1, measure);
        return new Layout(fontHeight + DETAIL_GAP, List.of(new Piece(Role.PAIR_LABEL, fitted, 0, TEXT_TOP, 1), new Piece(Role.PAIR_VALUE, shownValue, width - valueWidth, TEXT_TOP, 1)),
            List.of(), !fitted.equals(label) || !shownValue.equals(value), shownValue.equals(value) ? label : label + " " + value);
    }

    private static Layout progress(String label, int percent, int width, int extra, Measure measure) {
        String shown = percent + "%";
        int percentWidth = (int) Math.ceil(measure.width(shown, 1));
        String fitted = ellipsize(label, Math.max(0, width - percentWidth - LABEL_GAP), 1, measure);
        return new Layout(PROGRESS_HEIGHT + extra, List.of(new Piece(Role.PROGRESS_LABEL, fitted, 0, TEXT_TOP, 1), new Piece(Role.PERCENT, shown, width - percentWidth, TEXT_TOP, 1)),
            List.of(), !fitted.equals(label), label);
    }

    private static Layout button(HunterMapPanelRow.Button button, int width, int fontHeight, int extra, Measure measure, UnaryOperator<String> mask) {
        String label = mask.apply(button.text());
        boolean icon = button.icon().drawn();
        boolean singleLine = button.label() == HunterMapPanelRow.ButtonLabel.SINGLE_LINE;
        int base = (singleLine || button.style() == HunterMapButtonStyle.PRIMARY ? PRIMARY_BUTTON : SECONDARY_BUTTON) + BUTTON_GAP + extra;
        int room = width - PADDING * 2 - (icon ? HunterMapIcons.SIZE + ICON_GAP : 0);
        int linesAllowed = singleLine ? 1 : BUTTON_LINES;
        List<String> lines = wrap(label, Math.max(0, room), linesAllowed, 1, measure);
        int step = fontHeight + LINE_GAP, height = base + (lines.size() - 1) * step, blockHeight = lines.size() * fontHeight + (lines.size() - 1) * LINE_GAP;
        List<Piece> pieces = new ArrayList<>();
        if (!icon) {
            for (int index = 0; index < lines.size(); index++) pieces.add(new Piece(Role.BUTTON, lines.get(index), PADDING, TEXT_TOP + index * step, 1));
            return new Layout(height, pieces, List.of(), cut(lines, label), label);
        }
        int widest = 0;
        for (String line : lines) widest = Math.max(widest, (int) Math.ceil(measure.width(line, 1)));
        int content = HunterMapIcons.SIZE + ICON_GAP + widest, at = (width - content) / 2, middle = (height - BUTTON_GAP) / 2;
        for (int index = 0; index < lines.size(); index++) pieces.add(new Piece(Role.BUTTON, lines.get(index), at + HunterMapIcons.SIZE + ICON_GAP, middle - blockHeight / 2 + 1 + index * step, 1));
        return new Layout(height, pieces, List.of(new Icon(at + HunterMapIcons.SIZE / 2, middle)), cut(lines, label), label);
    }

    private static Layout controls(HunterMapPanelRow.Controls controls, int width, int fontHeight, int extra, Measure measure, UnaryOperator<String> mask) {
        int rowHeight = SECONDARY_BUTTON + BUTTON_GAP + extra, total = INLINE_GAP * Math.max(0, controls.buttons().size() - 1);
        List<Integer> widths = new ArrayList<>();
        for (var button : controls.buttons()) {
            int buttonWidth = (int) Math.ceil(measure.width(mask.apply(button.text()), 1)) + PADDING * 2 + (button.icon().drawn() ? HunterMapIcons.SIZE + ICON_GAP : 0);
            widths.add(buttonWidth);
            total += buttonWidth;
        }
        String label = mask.apply(controls.text());
        int room = width - total - PADDING;
        List<Box> boxes = new ArrayList<>();
        if (total <= width && room >= (int) Math.ceil(measure.width(ELLIPSIS, 1))) {
            int right = width;
            for (int index = widths.size() - 1; index >= 0; index--) {
                right -= widths.get(index);
                boxes.addFirst(new Box(right, 0, widths.get(index), rowHeight));
                right -= INLINE_GAP;
            }
            String fitted = ellipsize(label, room, 1, measure);
            return new Layout(rowHeight, List.of(new Piece(Role.TEXT, fitted, 0, TEXT_TOP, 1)), List.of(), boxes, !fitted.equals(label), label);
        }
        String fitted = ellipsize(label, width, 1, measure);
        int top = fontHeight + DETAIL_GAP;
        for (var button : controls.buttons()) {
            int height = of(button, width, fontHeight, measure, mask).height();
            boxes.add(new Box(0, top, width, height));
            top += height;
        }
        return new Layout(top, List.of(new Piece(Role.TEXT, fitted, 0, TEXT_TOP, 1)), List.of(), boxes, !fitted.equals(label), label);
    }

    private static boolean cut(List<String> lines, String label) { return !String.join(" ", lines).equals(label); }

    private static Layout metrics(HunterMapPanelMetrics metrics, int width, int extra, Measure measure) {
        int left = width * METRICS_SPLIT / METRICS_ROW, blockHeight = METRICS_HEIGHT + extra * (1 + (int) VALUE_SCALE);
        String leftLabel = metrics.leftLabel().toUpperCase(Locale.ROOT), rightLabel = metrics.rightLabel().toUpperCase(Locale.ROOT);
        boolean sideBySide = need(leftLabel, metrics.leftValue(), "", measure) <= left - PADDING && need(rightLabel, metrics.rightValue(), metrics.rightUnit(), measure) <= width - left - PADDING;
        List<Piece> pieces = new ArrayList<>();
        boolean cut = block(pieces, 0, 0, sideBySide ? left : width, leftLabel, metrics.leftValue(), "", extra, measure);
        cut |= block(pieces, sideBySide ? left : 0, sideBySide ? 0 : blockHeight, sideBySide ? width - left : width, rightLabel, metrics.rightValue(), metrics.rightUnit(), extra, measure);
        return new Layout(sideBySide ? blockHeight : blockHeight * 2, pieces, List.of(), cut, metrics.leftValue() + " " + metrics.rightValue() + (metrics.rightUnit().isEmpty() ? "" : " " + metrics.rightUnit()));
    }

    private static int need(String label, String value, String unit, Measure measure) {
        int valueWidth = (int) Math.ceil(measure.width(value, 1)) + (unit.isEmpty() ? 0 : UNIT_GAP + (int) Math.ceil(measure.width(unit, 1)));
        return Math.max((int) Math.ceil(measure.width(label, 1)), valueWidth);
    }

    private static boolean block(List<Piece> pieces, int x, int y, int blockWidth, String label, String value, String unit, int extra, Measure measure) {
        int width = Math.max(0, blockWidth - PADDING);
        String fitted = ellipsize(label, width, 1, measure);
        pieces.add(new Piece(Role.METRIC_LABEL, fitted, x, y + TEXT_TOP, 1));
        int valueWidth = Math.max(1, (int) Math.ceil(measure.width(value, 1)));
        int unitWidth = unit.isEmpty() ? 0 : (int) Math.ceil(measure.width(unit, 1)) + UNIT_GAP;
        String shownUnit = valueWidth + unitWidth <= width ? unit : "";
        int reserved = shownUnit.isEmpty() ? 0 : unitWidth;
        float wanted = Math.max(1f, Math.min(VALUE_SCALE, (float) (width - reserved) / valueWidth));
        float scale = (float) measure.effective(wanted);
        int valueTop = y + VALUE_OFFSET + extra;
        pieces.add(new Piece(Role.VALUE, value, x, valueTop, wanted));
        if (!shownUnit.isEmpty()) {
            int fontHeight = HunterMapFont.BASE_HEIGHT + extra;
            pieces.add(new Piece(Role.UNIT, shownUnit, x + (int) (valueWidth * scale) + UNIT_GAP, valueTop + (int) (fontHeight * scale) - fontHeight, 1));
        }
        return !fitted.equals(label) || scale < VALUE_SCALE || shownUnit.length() < unit.length();
    }
}
