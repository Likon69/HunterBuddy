package com.hunterbuddy.behavior.hunter.map.theme;

public enum HunterMapButtonStyle {
    PRIMARY(HunterMapTheme.NAVIGATION, HunterMapTheme.NAVIGATION_HOVER, HunterMapTheme.TEXT),
    WARNING(HunterMapTheme.PAUSE, HunterMapTheme.PAUSE_HOVER, HunterMapTheme.BUTTON_LABEL_DARK),
    PLAIN(0, 0x20ffffff, HunterMapTheme.CLOSE),
    MENU(HunterMapTheme.BUTTON_MENU, HunterMapTheme.HOVER, HunterMapTheme.TEXT),
    TOOL(HunterMapTheme.BUTTON_TOOL, HunterMapTheme.BUTTON_TOOL_HOVER, HunterMapTheme.TOOL_ICON),
    TOOL_ACTIVE(HunterMapTheme.BUTTON_ACTIVE, HunterMapTheme.BUTTON_ACTIVE, HunterMapTheme.TOOL_ICON_ACTIVE),
    SECONDARY(HunterMapTheme.BUTTON, HunterMapTheme.HOVER, HunterMapTheme.TEXT),
    ACTIVE(HunterMapTheme.BUTTON_ACTIVE, HunterMapTheme.HOVER, HunterMapTheme.ACCENT),
    DESTRUCTIVE(HunterMapTheme.DESTRUCTIVE, HunterMapTheme.DESTRUCTIVE_HOVER, HunterMapTheme.DESTRUCTIVE_TEXT),
    OUTLINE(HunterMapTheme.BUTTON, HunterMapTheme.HOVER, HunterMapTheme.TEXT),
    DISABLED(HunterMapTheme.DISABLED_BUTTON, HunterMapTheme.DISABLED_BUTTON, HunterMapTheme.DISABLED_TEXT);

    private final int background;
    private final int hover;
    private final int text;

    HunterMapButtonStyle(int background, int hover, int text) {
        this.background = background;
        this.hover = hover;
        this.text = text;
    }

    public int background() { return background; }

    public int hover() { return hover; }

    public int text() { return text; }
}
