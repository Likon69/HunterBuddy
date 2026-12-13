package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapIcons;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import java.util.List;

sealed interface HunterMapPanelRow {
    int TEXT = HunterMapTheme.TEXT;
    int DIM = HunterMapTheme.TEXT_DIM;
    int WARM = HunterMapTheme.TEXT_WARM;
    String text();
    default int color() { return TEXT; }
    default Runnable action() { return null; }
    default String tooltip() { return ""; }
    default HunterMapButtonStyle style() { return HunterMapButtonStyle.SECONDARY; }
    default boolean button() { return this instanceof Button; }

    record Text(String text, int color) implements HunterMapPanelRow {}
    record Link(String text, int color, Runnable action, String tooltip) implements HunterMapPanelRow {}
    enum ButtonLabel { WRAPPED, SINGLE_LINE }

    record Button(String text, Runnable action, HunterMapButtonStyle style, HunterMapIcons icon, String tooltip, ButtonLabel label) implements HunterMapPanelRow {
        Button(String text, Runnable action, HunterMapButtonStyle style) { this(text, action, style, HunterMapIcons.NONE, ""); }
        Button(String text, Runnable action, HunterMapButtonStyle style, HunterMapIcons icon) { this(text, action, style, icon, ""); }
        Button(String text, Runnable action, HunterMapButtonStyle style, HunterMapIcons icon, String tooltip) { this(text, action, style, icon, tooltip, ButtonLabel.WRAPPED); }
        @Override public int color() { return style.text(); }
    }
    record Heading(String text) implements HunterMapPanelRow {}
    record Progress(String text, int percent) implements HunterMapPanelRow {
        @Override public int color() { return HunterMapTheme.ACCENT; }
    }
    record Metrics(HunterMapPanelMetrics metrics) implements HunterMapPanelRow {
        @Override public String text() { return metrics.leftLabel() + ": " + metrics.leftValue() + " | " + metrics.rightLabel() + ": " + metrics.rightValue(); }
    }
    record Pair(String label, String value, int valueColor) implements HunterMapPanelRow {
        @Override public String text() { return label + ": " + value; }
        @Override public int color() { return DIM; }
    }
    record Separator() implements HunterMapPanelRow {
        @Override public String text() { return ""; }
    }
    record Controls(String text, List<Button> buttons) implements HunterMapPanelRow {
        public Controls { buttons = List.copyOf(buttons); }
    }

    static HunterMapPanelRow text(String text) { return text(text, TEXT); }
    static HunterMapPanelRow text(String text, int color) { return new Text(text, color); }
    static HunterMapPanelRow link(String text, int color, Runnable action) { return link(text, color, action, ""); }
    static HunterMapPanelRow link(String text, int color, Runnable action, String tooltip) { return new Link(text, color, action, tooltip); }
    static Button button(String text, Runnable action) { return button(text, action, HunterMapButtonStyle.SECONDARY); }
    static Button button(String text, Runnable action, HunterMapButtonStyle style) { return new Button(text, action, style); }
    static Button button(String text, Runnable action, HunterMapButtonStyle style, String tooltip) { return new Button(text, action, style, HunterMapIcons.NONE, tooltip); }
    static Button iconButton(String text, HunterMapIcons icon, Runnable action, HunterMapButtonStyle style) { return new Button(text, action, style, icon); }
    static Button singleLineIconButton(String text, HunterMapIcons icon, Runnable action, HunterMapButtonStyle style) {
        return new Button(text, action, style, icon, "", ButtonLabel.SINGLE_LINE);
    }
    static HunterMapPanelRow disabled(String text) { return button(text, null, HunterMapButtonStyle.DISABLED); }
    static HunterMapPanelRow heading(String text) { return new Heading(text); }
    static HunterMapPanelRow pair(String label, String value, int valueColor) { return new Pair(label, value, valueColor); }
    static HunterMapPanelRow separator() { return new Separator(); }
    static HunterMapPanelRow progress(String text, int percent) { return new Progress(text, percent); }
    static HunterMapPanelRow metrics(HunterMapPanelMetrics metrics) { return new Metrics(metrics); }
}
