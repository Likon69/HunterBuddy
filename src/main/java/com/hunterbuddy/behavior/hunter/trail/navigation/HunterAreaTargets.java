package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;

public final class HunterAreaTargets {
    private final HunterRouteSession session;
    private final Consumer<String> log;
    private final LongOpenHashSet regear = new LongOpenHashSet();
    private final LongOpenHashSet landing = new LongOpenHashSet();
    private long revision;

    HunterAreaTargets(HunterRouteSession session, Consumer<String> log) {
        this.session = session;
        this.log = log;
    }

    public boolean regear(BlockPos point) { return allowed(point, "regear", regear); }

    public boolean landing(BlockPos point) { return allowed(point, "landing", landing); }

    public boolean platform(BlockPos corner) {
        return session.area() == null || regear(corner) && regear(corner.add(1, 0, 1));
    }

    private boolean allowed(BlockPos point, String source, LongOpenHashSet refused) {
        var area = session.area();
        if (area == null) return true;
        if (revision != session.areaRevision()) {
            revision = session.areaRevision();
            regear.clear();
            landing.clear();
        }
        if (area.dimension() == session.dimension() && area.contains(point)) return true;
        if (refused.add(point.asLong())) log.accept("AREA_TARGET_REFUSED source=" + source + " reason=outside point=" + point.toShortString());
        return false;
    }
}
