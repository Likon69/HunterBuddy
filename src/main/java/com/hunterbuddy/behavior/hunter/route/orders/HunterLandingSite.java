package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterLandingSite {
    private static final int SEARCH_INTERVAL_TICKS = 20;
    private static final int BAND = 16;
    private static final long NEVER = Long.MIN_VALUE;
    private final HunterRoute route;
    private final BooleanSupplier wanted;
    private final Supplier<BlockPos> centre;
    private final Runnable noFloor;
    private final IntSupplier reach;
    private final Predicate<BlockPos> accepts;
    private BlockPos floor;
    private int searched = HunterLandingFloorSearch.RADIUS;
    private long searchedAt = NEVER;
    private boolean waitingLogged;
    private boolean wideningLogged;
    private boolean flightAnnounced;

    public HunterLandingSite(HunterRoute route, BooleanSupplier wanted) {
        this(route, wanted, () -> route.world().client().player.getBlockPos(), () -> {}, () -> HunterLandingFloorSearch.RADIUS);
    }

    public HunterLandingSite(HunterRoute route, BooleanSupplier wanted, Supplier<BlockPos> centre, Runnable noFloor, IntSupplier reach) {
        this(route, wanted, centre, noFloor, reach, cell -> true);
    }

    public HunterLandingSite(HunterRoute route, BooleanSupplier wanted, Supplier<BlockPos> centre, Runnable noFloor, IntSupplier reach, Predicate<BlockPos> accepts) {
        this.accepts = accepts;
        this.route = route;
        this.wanted = wanted;
        this.centre = centre;
        this.noFloor = noFloor;
        this.reach = reach;
    }

    public boolean ready(Sensors sensors) {
        if (!wanted.getAsBoolean()) {
            clear();
            return false;
        }
        if (sensors.gliding()) {
            refresh();
            return floor != null;
        }
        if (reach.getAsInt() > HunterLandingFloorSearch.RADIUS) refresh();
        return true;
    }

    public boolean searching() { return floor == null && reach.getAsInt() > HunterLandingFloorSearch.RADIUS; }

    public boolean flightNeeded(Sensors sensors) {
        var player = route.world().client().player;
        double distance = floor == null || player == null ? 0 : Math.hypot(floor.getX() + 0.5 - player.getX(), floor.getZ() + 0.5 - player.getZ());
        return flightNeeded(sensors.gliding(), floor != null, distance);
    }

    static boolean flightNeeded(boolean gliding, boolean floorKnown, double distance) {
        return gliding || floorKnown && distance > HunterLandingFloorSearch.RADIUS;
    }

    public BlockPos floor() { return floor; }

    public void clear() {
        floor = null;
        searched = HunterLandingFloorSearch.RADIUS;
        searchedAt = NEVER;
        waitingLogged = false;
        wideningLogged = false;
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
        floor = searched == HunterLandingFloorSearch.RADIUS ? HunterLandingFloorSearch.nearAccepting(route.world(), centre.get(), accepts) : null;
        if (floor == null && searched < reach.getAsInt()) {
            int outer = Math.min(searched + BAND, reach.getAsInt());
            floor = HunterLandingFloorSearch.bandAccepting(route.world(), centre.get(), searched, outer, accepts);
            if (floor == null) searched = outer;
            if (floor == null && outer < reach.getAsInt()) {
                if (!wideningLogged) route.runtime().log("LAND_ORDER state=widening reason=no dry floor within " + searched + " blocks, looking further");
                wideningLogged = true;
                return;
            }
        }
        if (floor != null) route.runtime().log("LAND_FLOOR cell=" + floor.getX() + "," + floor.getY() + "," + floor.getZ() + " dy=" + (floor.getY() - player.getBlockPos().getY())
            + " dist=" + Math.round(Math.sqrt(floor.getSquaredDistance(player.getBlockPos()))) + " reason=land");
        if (floor == null && !waitingLogged) {
            waitingLogged = true;
            route.runtime().log("LAND_ORDER state=waiting reason=no dry floor within " + searched + " blocks");
            noFloor.run();
        }
    }
}
