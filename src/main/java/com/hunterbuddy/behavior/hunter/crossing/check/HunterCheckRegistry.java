package com.hunterbuddy.behavior.hunter.crossing.check;

import com.google.gson.Gson;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterFallbackReader;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegionMemory;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;

public final class HunterCheckRegistry {
    private final HunterWorldSession world;
    private final HunterRegionMemory regions;
    private final HunterFallbackReader fallbacks;
    private final Consumer<String> log;

    public HunterCheckRegistry(HunterWorldSession world, HunterRegionMemory regions, HunterFallbackReader fallbacks, Consumer<String> log) {
        this.world = world;
        this.regions = regions;
        this.fallbacks = fallbacks;
        this.log = log;
    }

    public void rememberPortal(HunterDimension dim, HunterPortal portal) {
        if (!regions.regionReady(dim, portal.x(), portal.z())) {
            log.accept("PORTAL_NOT_REMEMBERED id=" + portal.id() + " dimension=" + dim + " reason=region not resident");
            return;
        }
        HunterPortal known = regions.grid(dim).portals().get(portal.id());
        if (known != null && portal.pair() == null && known.pair() != null) portal = portal.withProvenance(portal.source(), known.pair());
        if (known != null && portal.marker() == HunterPortal.Marker.UNREAD && known.marker() != HunterPortal.Marker.UNREAD) {
            portal = portal.withVerdict(known.marker(), known.origin());
        }
        regions.grid(dim).putPortal(portal);
    }

    public void readFrame(HunterDimension dim, String id, BlockPos at, boolean lit) { fallbacks.request(dim, world.session(), id, at, lit); }

    public CompletableFuture<Void> persistCheck(HunterCheckContext check, boolean complete) {
        HunterGrid grid = regions.grid(HunterDimension.NETHER);
        HunterCheckRecord record = check.record();
        if (complete && !check.outcome().committed()) {
            check.outcome().commit();
            regions.memory().server(world.server()).values().forEach(value -> value.noteNodesChanged(value.nodes().keySet()));
        }
        long key = HunterRegion.key((int) Math.floor(record.nether().x() / 16), (int) Math.floor(record.nether().z() / 16));
        if (!grid.regions().containsKey(key)) {
            log.accept("PORTAL_CHECK_UNSAVED " + new Gson().toJson(record));
            return regions.save();
        }
        grid.putCheck(record);
        CompletableFuture<Void> region = regions.save(HunterDimension.NETHER, key);
        return CompletableFuture.allOf(region, regions.save());
    }
}
