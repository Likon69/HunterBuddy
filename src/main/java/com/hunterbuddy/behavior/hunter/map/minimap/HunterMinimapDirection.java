package com.hunterbuddy.behavior.hunter.map.minimap;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;

public record HunterMinimapDirection(double x, double y) {
    public enum Orientation { NORTH_UP, HEADING_UP }
    private static final double YAW_OFFSET = 90;
    private static final double LOOK_AHEAD_SHARE = 0.45;

    public static HunterGroundPoint center(HunterMinimapReadout.Player player, Orientation orientation, int radius) {
        if (orientation == Orientation.NORTH_UP) return player.position();
        double angle = Math.toRadians(player.yaw() + YAW_OFFSET), ahead = radius * LOOK_AHEAD_SHARE;
        return new HunterGroundPoint(player.position().x() + Math.cos(angle) * ahead, player.position().z() + Math.sin(angle) * ahead);
    }

    public static HunterMinimapDirection of(HunterActivity activity, HunterMinimapReadout.Player player, Orientation orientation) {
        var goal = activity.goal();
        if (goal == null || player.dimension() == null || activity.dimension() != player.dimension()) return new HunterMinimapDirection(0, 0);
        double dx = goal.x() - player.position().x(), dz = goal.z() - player.position().z();
        double length = Math.hypot(dx, dz);
        if (length == 0) return new HunterMinimapDirection(0, 0);
        if (orientation == Orientation.NORTH_UP) return new HunterMinimapDirection(dx / length, dz / length);
        double angle = Math.atan2(dz, dx) - Math.toRadians(player.yaw() + YAW_OFFSET);
        return new HunterMinimapDirection(Math.sin(angle), -Math.cos(angle));
    }
}
