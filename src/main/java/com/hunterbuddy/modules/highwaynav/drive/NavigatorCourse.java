package com.hunterbuddy.modules.highwaynav.drive;

import com.hunterbuddy.modules.highwaynav.network.HighwayNetwork;
import com.hunterbuddy.modules.highwaynav.network.Vec2d;
import com.hunterbuddy.modules.highwaynav.route.Route;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

final class NavigatorCourse {
    private final MinecraftClient mc;
    private final Route route;
    private final NavigatorProgress progress;
    private final NavigatorConfig config;
    private final StuckWatch stuck = new StuckWatch();

    NavigatorCourse(MinecraftClient mc, Route route, NavigatorProgress progress, NavigatorConfig config) {
        this.mc = mc;
        this.route = route;
        this.progress = progress;
        this.config = config;
    }

    void beginBouncing(Vec2d target) {
        progress.startBouncing(distanceTo(target));
        stuck.reset();
    }

    void faceToward(Vec2d target) {
        mc.player.setYaw(yawToward(target));
    }

    boolean observeStuck(boolean walking) {
        if (walking) {
            stuck.reset();
            return false;
        }
        return stuck.observe(distanceTo(currentWaypoint())) >= config.stuckTicks();
    }

    Route route() { return route; }

    NavigatorProgress progress() { return progress; }

    NavigatorConfig config() { return config; }

    Vec2d currentWaypoint() { return route.waypoints().get(progress.legIndex() + 1); }

    Vec2d waypointAfterNext() {
        int index = progress.legIndex() + 2;
        return index < route.waypoints().size() ? route.waypoints().get(index) : currentWaypoint();
    }

    double distanceTo(Vec2d target) {
        return HighwayNetwork.dist(new Vec2d(mc.player.getX(), mc.player.getZ()), target);
    }

    private float yawToward(Vec2d target) {
        return HighwayHeading.yawToward(mc.player.getX(), mc.player.getZ(), target);
    }

    BlockPos blockAt(Vec2d target) {
        return new BlockPos((int) target.x(), (int) mc.player.getY(), (int) target.z());
    }

    double remaining() {
        if (progress.finished() || progress.legIndex() >= route.legs().size()) return 0;
        double remaining = distanceTo(currentWaypoint());
        for (int i = progress.legIndex() + 1; i < route.legs().size(); i++) remaining += route.legs().get(i).distance();
        return remaining;
    }

    String waypointLabel() {
        Vec2d waypoint = currentWaypoint();
        return String.format("(%.0f, %.0f)", waypoint.x(), waypoint.z());
    }
}
