package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterLandingSite {
    private static final int SEARCH_INTERVAL_TICKS = 20;
    private static final int BAND = 16;
    private static final int COLUMNS_PER_TICK = 500;
    private static final long NEVER = Long.MIN_VALUE;
    private final HunterRoute route;
    private final BooleanSupplier wanted;
    private final Supplier<BlockPos> centre;
    private final Runnable noFloor;
    private final IntSupplier reach;
    private long areaRevision;
    private BlockPos floor;
    private BlockPos pinned;
    private HunterLandingFloorSearch.Scan scan;
    private int scanOuter;
    private int searched = HunterLandingFloorSearch.RADIUS;
    private long searchedAt = NEVER;
    private boolean waitingLogged;
    private boolean wideningLogged;
    private boolean flightAnnounced;

    public HunterLandingSite(HunterRoute route, BooleanSupplier wanted) {
        this(route, wanted, () -> route.world().client().player.getBlockPos(), () -> {}, () -> HunterLandingFloorSearch.RADIUS);
    }

    public HunterLandingSite(HunterRoute route, BooleanSupplier wanted, Supplier<BlockPos> centre, Runnable noFloor, IntSupplier reach) {
        this.route = route;
        this.wanted = wanted;
        this.centre = centre;
        this.noFloor = noFloor;
        this.reach = reach;
    }

    public boolean ready(Sensors sensors) {
        refreshArea();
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

    public boolean searching() {
        if (route.runState().areaEnded() && floor == null) refresh();
        return floor == null && reach.getAsInt() > HunterLandingFloorSearch.RADIUS;
    }

    public boolean flightNeeded(Sensors sensors) {
        var player = route.world().client().player;
        double distance = floor == null || player == null ? 0 : Math.hypot(floor.getX() + 0.5 - player.getX(), floor.getZ() + 0.5 - player.getZ());
        return flightNeeded(sensors.gliding(), floor != null, distance);
    }

    static boolean flightNeeded(boolean gliding, boolean floorKnown, double distance) {
        return gliding || floorKnown && distance > HunterLandingFloorSearch.RADIUS;
    }

    public BlockPos floor() {
        refreshArea();
        return floor;
    }

    private void refreshArea() {
        if (areaRevision == route.session().areaRevision()) return;
        areaRevision = route.session().areaRevision();
        clear();
    }

    public void clear() {
        floor = null;
        pinned = null;
        scan = null;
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
        if (scan == null) {
            long now = level.getTime();
            if (searchedAt != NEVER && Math.abs(now - searchedAt) < SEARCH_INTERVAL_TICKS) return;
            searchedAt = now;
            if (pinned == null) pinned = centre.get();
            floor = searched == HunterLandingFloorSearch.RADIUS ? HunterLandingFloorSearch.near(route.world(), pinned, route.navigation().areaTargets()::landing) : null;
            if (floor == null && searched < reach.getAsInt()) {
                scanOuter = Math.min(searched + BAND, reach.getAsInt());
                scan = HunterLandingFloorSearch.bandScan(route.world(), pinned, searched, scanOuter, route.navigation().areaTargets()::landing);
            }
        }
        if (scan != null) {
            if (!scan.step(COLUMNS_PER_TICK)) return;
            floor = scan.best();
            scan = null;
            if (floor == null) searched = scanOuter;
            if (floor == null && scanOuter < reach.getAsInt()) {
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
