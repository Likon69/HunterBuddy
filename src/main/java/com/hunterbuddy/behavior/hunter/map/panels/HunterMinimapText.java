package com.hunterbuddy.behavior.hunter.map.panels;

import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import java.util.ArrayList;
import java.util.List;

final class HunterMinimapText {
    private static final String ELLIPSIS = "…";

    private HunterMinimapText() {}

    static List<String> wrap(HudRenderer renderer, String line, double width, double scale) {
        List<String> rows = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        for (String word : line.split(" ")) {
            String candidate = row.isEmpty() ? word : row + " " + word;
            if (renderer.textWidth(candidate, true, scale) <= width) {
                row = new StringBuilder(candidate);
                continue;
            }
            if (!row.isEmpty()) rows.add(row.toString());
            row = new StringBuilder(word);
            while (row.length() > 1 && renderer.textWidth(row.toString(), true, scale) > width) {
                int cut = row.length() - 1;
                while (cut > 1 && renderer.textWidth(row.substring(0, cut), true, scale) > width) cut--;
                rows.add(row.substring(0, cut));
                row = new StringBuilder(row.substring(cut));
            }
        }
        if (!row.isEmpty()) rows.add(row.toString());
        return rows;
    }

    static String fit(HudRenderer renderer, String line, double width, double scale) {
        if (renderer.textWidth(line, true, scale) <= width) return line;
        String fitted = line;
        while (fitted.length() > 1 && renderer.textWidth(fitted + ELLIPSIS, true, scale) > width) fitted = fitted.substring(0, fitted.length() - 1);
        return fitted + ELLIPSIS;
    }
}
