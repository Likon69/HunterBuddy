package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import java.util.Map;
import meteordevelopment.meteorclient.renderer.text.TextRenderer;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.utils.render.color.Color;

final class HunterMinimapIcon {
    static final int SIZE = 7;
    private static final Map<HunterActivity.Mode, String[]> PATTERNS = Map.of(
        HunterActivity.Mode.LINE, new String[] {"#..#...", ".#..#..", "..#..#.", "...#..#", "..#..#.", ".#..#..", "#..#..."},
        HunterActivity.Mode.CROSSING, new String[] {"..#....", ".#.....", "#######", ".......", "#######", ".....#.", "....#.."},
        HunterActivity.Mode.RETURNING, new String[] {".####..", "#....#.", "#....#.", "#...###", ".....#.", "....#..", "......."},
        HunterActivity.Mode.WAITING, new String[] {".......", ".......", ".......", "#..#..#", ".......", ".......", "......."},
        HunterActivity.Mode.FOLLOWING, new String[] {"...#...", "....#..", ".....#.", "#######", ".....#.", "....#..", "...#..."});

    private HunterMinimapIcon() {}

    static void draw(HudRenderer renderer, HunterActivity.Mode mode, double x, double y, double cell, Color color) {
        String[] rows = PATTERNS.get(mode);
        for (int row = 0; row < SIZE; row++) for (int column = 0; column < SIZE; column++) {
            if (rows[row].charAt(column) == '#') renderer.quad(x + column * cell, y + row * cell, cell, cell, color);
        }
    }
}
