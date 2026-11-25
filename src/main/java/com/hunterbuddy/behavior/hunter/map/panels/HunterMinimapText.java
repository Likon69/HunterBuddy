package com.hunterbuddy.behavior.hunter.map.panels;

import meteordevelopment.meteorclient.systems.hud.HudRenderer;

final class HunterMinimapText {
    private static final String ELLIPSIS = "…";

    private HunterMinimapText() {}

    static String fit(HudRenderer renderer, String line, double width, double scale) {
        if (renderer.textWidth(line, true, scale) <= width) return line;
        String fitted = line;
        while (fitted.length() > 1 && renderer.textWidth(fitted + ELLIPSIS, true, scale) > width) fitted = fitted.substring(0, fitted.length() - 1);
        return fitted + ELLIPSIS;
    }
}
