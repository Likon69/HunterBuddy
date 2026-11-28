package com.hunterbuddy.behavior.hunter.map.minimap;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.utils.render.color.Color;

final class HunterMinimapIcon {
    record Direction(double x, double y, double dx, double dy, double scale) {}
    private static final double INSET = 2;
    private static final double ICON = 12;
    private static final double ARROW = 4;
    private static final Color OBSIDIAN = new Color(HunterMapTheme.ICON_OBSIDIAN);
    private static final Color PORTAL = new Color(HunterMapTheme.ICON_PORTAL);
    private static final Color PORTAL_LIGHT = new Color(HunterMapTheme.ICON_PORTAL_LIGHT);
    private static final Color GRASS = new Color(HunterMapTheme.ICON_GRASS);
    private static final Color EARTH = new Color(HunterMapTheme.ICON_EARTH);

    private HunterMinimapIcon() {}

    static void dimension(HudRenderer renderer, HunterMinimapLayout.Rect badge, HunterDimension dimension, double scale) {
        if (dimension == null) return;
        double size = ICON * scale;
        double x = badge.x() + INSET * 2 * scale, y = badge.y() + (badge.height() - size) / 2;
        if (dimension == HunterDimension.NETHER) portal(renderer, x, y, size);
        else {
            renderer.quad(x, y, size, size, EARTH);
            renderer.quad(x, y, size, size / 2, GRASS);
        }
    }

    static void portal(HudRenderer renderer, double x, double y, double size) {
        double inset = INSET * size / ICON;
        renderer.quad(x, y, size, size, OBSIDIAN);
        renderer.quad(x + inset, y + inset, size - inset * 2, size - inset * 2, PORTAL);
        renderer.quad(x + inset * 2, y + inset * 2, inset, size - inset * 4, PORTAL_LIGHT);
    }

    static void direction(HudRenderer renderer, Direction at, Color color) {
        if (at.dx() == 0 && at.dy() == 0) return;
        double radius = ARROW * at.scale();
        double tipX = at.x() + at.dx() * radius, tipY = at.y() + at.dy() * radius;
        double sideX = -at.dy() * radius, sideY = at.dx() * radius;
        renderer.line(at.x() + sideX, at.y() + sideY, tipX, tipY, color);
        renderer.line(tipX, tipY, at.x() - sideX, at.y() - sideY, color);
        renderer.line(at.x(), at.y(), at.x() - at.dx() * radius, at.y() - at.dy() * radius, color);
    }
}
