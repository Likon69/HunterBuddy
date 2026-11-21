package com.hunterbuddy.mcp.hunter;

public final class McpCompass {
    private static final String[] POINTS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    private McpCompass() {}

    public static String heading(float yaw) {
        double bearing = ((yaw + 180.0) % 360.0 + 360.0) % 360.0;
        return POINTS[(int) Math.round(bearing / 45.0) % 8];
    }
}
