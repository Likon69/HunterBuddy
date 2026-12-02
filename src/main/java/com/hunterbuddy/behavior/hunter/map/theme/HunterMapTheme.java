package com.hunterbuddy.behavior.hunter.map.theme;

public final class HunterMapTheme {
    public static final int TERRAIN_KNOWN = 0xff172333;
    private static final int TRAIL_MODERN = 0xffffb21f;
    private static final int TRAIL_OLD = 0xffb5e61d;
    private static final double RECEIVED_OPACITY = 0.6;
    private static final double FLOWN_OPACITY = 0.8;
    public static final int TERRAIN_MODERN_TRAIL = TRAIL_MODERN;
    public static final int TERRAIN_MODERN_RECEIVED = fade(TRAIL_MODERN, RECEIVED_OPACITY);
    public static final int TERRAIN_MODERN_FLOWN = fade(TRAIL_MODERN, FLOWN_OPACITY);
    public static final int TERRAIN_OLD_TRAIL = TRAIL_OLD;
    public static final int TERRAIN_OLD_RECEIVED = fade(TRAIL_OLD, RECEIVED_OPACITY);
    public static final int TERRAIN_OLD_FLOWN = fade(TRAIL_OLD, FLOWN_OPACITY);
    public static final int TERRAIN_FRESH_OTHER = 0xff3e5873;
    public static final int MINIMAP_FIELD = 0xff09121d;
    public static final int ICON_OBSIDIAN = 0xff0f0a1b;
    public static final int ICON_PORTAL = 0xff743fc2;
    public static final int ICON_PORTAL_LIGHT = 0xffae78ef;
    public static final int ICON_GRASS = 0xff509b63;
    public static final int ICON_EARTH = 0xff694d36;
    public static final int PANEL = 0xff192332;
    public static final int BORDER = 0xff304156;
    public static final int HOVER = 0xff31435b;
    public static final int BUTTON = 0xff263448;
    public static final int BUTTON_MENU = 0xff293649;
    public static final int BUTTON_TOOL = 0xff242f41;
    public static final int BUTTON_TOOL_HOVER = 0xff2e3b50;
    public static final int BAR = 0xff192230;
    public static final int GRID = 0xff17202d;
    public static final int TITLE = 0xff3cdbc1;
    public static final int TOOL_ICON = 0xffbfccde;
    public static final int TOOL_ICON_ACTIVE = 0xff4bdfbb;
    public static final int STATE_RUNNING = 0xff37d49e;
    public static final int CLOSE = 0xff8294ad;
    public static final int LABEL_DARK = 0xff171717;
    public static final int TEXT = 0xffe2e8f0;
    public static final int TEXT_DIM = 0xff91a2ba;
    public static final int HIGHLIGHT = 0xffdba336;
    public static final int ACCENT = 0xff61d8c4;
    public static final int NAVIGATION = 0xff147c70;
    public static final int NAVIGATION_HOVER = 0xff198c7f;
    public static final int OVERLAY = 0xff9c7ce5;
    public static final int DESTRUCTIVE = 0xff512c39;
    public static final int DESTRUCTIVE_HOVER = 0xff633846;
    public static final int DESTRUCTIVE_TEXT = 0xffffa1a8;
    public static final int DISABLED_BUTTON = 0xff202b3b;
    public static final int TICK = 0xff06201a;
    public static final int BUTTON_ACTIVE = 0xff17483f;
    public static final int BUTTON_BORDER = BORDER;
    public static final int BUTTON_LABEL_DARK = 0xff0d131e;
    public static final int DISABLED_TEXT = 0xff7f91a5;
    public static final int PAUSE = HIGHLIGHT;
    public static final int PAUSE_HOVER = 0xffe9b84d;
    public static final int RESUME_HOVER = 0xff80e5d2;
    public static final int AREA_OUTLINE = 0xffff3fb4;
    public static final int AREA_FILL = 0x30ff3fb4;
    public static final int SCREEN_TEXT = 0xffdee8f5;
    public static final int SCREEN_BACKGROUND = 0xff0d131e;
    public static final int TOOLTIP_BACKGROUND = 0xee172437;
    public static final int SELECTED = 0xffd98bbd;
    public static final int TARGET_RING = 0xffe2e8f0;
    public static final int HOVER_OUTLINE = 0x99b4c2d4;
    public static final int PLAN_REACHED = 0xff4fd1a5;
    public static final int PLAN_UNREACHED = 0xffe0a040;
    public static final int PORTAL_BOT = 0xff9a6bff;
    public static final int PORTAL_USER = 0xffff9838;
    public static final int PORTAL_SEEN = 0xffbc9ef4;
    public static final int PORTAL_USED = 0xff7be08f;
    public static final int PORTAL_REFUSED = 0xff7d8590;
    public static final int PORTAL_BACKGROUND = 0xff302343;
    public static final int ACTIVITY_NEXT = 0xff4ce4f5;
    public static final int STEP_RING = 0xff4ddbb9;
    public static final int STEP_FILL = 0xff204b44;
    public static final int STEP_TEXT = 0xffc6fff0;
    public static final int JUNCTION_DOT = 0xffe9b64d;
    public static final int GOAL_RING = 0xffbce9e4;
    public static final int GOAL_DOT = 0xff0d131e;
    public static final int GOAL_EDGE = 0xffe2e8f0;
    public static final int TEXT_WARM = 0xffe9b64d;
    public static final int PANEL_ORDER = 0xff202738;
    public static final int ORDER_STRIPE = 0xffe5b34d;
    public static final int HEADLINE_TITLE = 0xff4ddbb9;
    public static final int BUTTON_OUTLINE = 0xff43546b;
    public static final int TRAIL_LINE = 0xff36c8a9;
    public static final int PLAYER_FILL = 0xfff3f6fc;
    public static final int PLAYER_OUTLINE = 0xff10151c;
    public static final int VISIT = 0xffff8ac6;
    public static final int VISIT_AUTOMATIC = 0xff6fe0b0;

    private static int fade(int color, double opacity) {
        return 0xff000000 | channel(color, TERRAIN_KNOWN, opacity, 16) << 16 | channel(color, TERRAIN_KNOWN, opacity, 8) << 8 | channel(color, TERRAIN_KNOWN, opacity, 0);
    }

    private static int channel(int color, int under, double opacity, int shift) {
        return (int) Math.round((color >> shift & 255) * opacity + (under >> shift & 255) * (1 - opacity));
    }

    private HunterMapTheme() {}
}
