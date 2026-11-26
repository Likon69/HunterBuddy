package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.function.BooleanSupplier;
import net.minecraft.util.math.BlockPos;

public final class HunterLandingSite {
    private static final int SEARCH_INTERVAL_TICKS = 20;
    private static final long NEVER = Long.MIN_VALUE;
    private final HunterRoute route;
    private final BooleanSupplier wanted;
    private BlockPos floor;
    private long searchedAt = NEVER;
    private boolean waitingLogged;
    private boolean flightAnnounced;

    public HunterLandingSite(HunterRoute route, BooleanSupplier wanted) {
        this.route = route;
        this.wanted = wanted;
    }

    public boolean ready(Sensors sensors) {
        if (!wanted.getAsBoolean()) {
            clear();
            return false;
        }
        if (!sensors.gliding()) return true;
        refresh();
        return floor != null;
    }

    public BlockPos floor() { return floor; }

    public void clear() {
        floor = null;
        searchedAt = NEVER;
        waitingLogged = false;
        flightAnnounced = false;
    }

    public boolean announceFlight() {
        if (flightAnnounced) return false;
        flightAnnounced = true;
        return true;
    }

    private void refresh() {
        var level = route.world().client().world;
        var player = route.world().client().player;
        if (floor != null || level == null || player == null) return;
        long now = level.getTime();
        if (searchedAt != NEVER && Math.abs(now - searchedAt) < SEARCH_INTERVAL_TICKS) return;
        searchedAt = now;
        floor = HunterLandingFloorSearch.near(route.world(), player.getBlockPos());
        if (floor != null) route.runtime().log("LAND_FLOOR cell=" + floor.getX() + "," + floor.getY() + "," + floor.getZ() + " dy=" + (floor.getY() - player.getBlockPos().getY())
            + " dist=" + Math.round(Math.sqrt(floor.getSquaredDistance(player.getBlockPos()))) + " reason=land");
        if (floor == null && !waitingLogged) {
            waitingLogged = true;
            route.runtime().log("LAND_ORDER state=waiting reason=no dry floor in reach");
        }
    }
}
