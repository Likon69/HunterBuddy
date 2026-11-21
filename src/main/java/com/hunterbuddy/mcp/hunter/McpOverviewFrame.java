package com.hunterbuddy.mcp.hunter;

public record McpOverviewFrame(double minX, double minZ, double maxX, double maxZ) {
    public static McpOverviewFrame around(double x, double z, int radius) {
        return new McpOverviewFrame(x - radius, z - radius, x + radius, z + radius);
    }

    double spanX() { return Math.max(1, maxX - minX); }
    double spanZ() { return Math.max(1, maxZ - minZ); }
}
