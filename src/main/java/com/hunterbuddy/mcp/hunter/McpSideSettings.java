package com.hunterbuddy.mcp.hunter;

public final class McpSideSettings {
    private McpSideSettings() {}
    public static boolean valid(String name, String text) {
        if (name.equals("hunter-portal-sides")) {
            String[] sides = text.split(",", -1);
            if (sides.length == 0) return false;
            for (String part : sides) {
                String side = part.trim();
                if (!side.matches("[0-9]{1,2}") || Integer.parseInt(side) < 3 || Integer.parseInt(side) > 31) return false;
            }
            return true;
        }
        if (!name.equals("hunter-passage-sides")) return false;
        String[] range = text.trim().split("\\s*-\\s*", -1);
        return range.length == 2 && range[0].matches("[0-9]{1,2}") && range[1].matches("[0-9]{1,2}")
            && Integer.parseInt(range[0]) >= 3 && Integer.parseInt(range[0]) <= Integer.parseInt(range[1]) && Integer.parseInt(range[1]) <= 63;
    }
}
