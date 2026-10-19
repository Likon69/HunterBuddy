package com.hunterbuddy.behavior.hunter;

import com.google.gson.Gson;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;

public final class HunterCheckRegistry {
    private final HunterSettings settings;
    private final HunterWorldSession world;
    private final HunterRegionMemory regions;
    private final HunterDisplay display;
    private final HunterFallbackReader fallbacks;
    private final Consumer<String> log;
    private final Consumer<String> announce;

    public HunterCheckRegistry(HunterSettings settings, HunterWorldSession world, HunterRegionMemory regions, HunterDisplay display,
                               HunterFallbackReader fallbacks, Consumer<String> log, Consumer<String> announce) {
        this.settings = settings;
        this.world = world;
        this.regions = regions;
        this.display = display;
        this.fallbacks = fallbacks;
        this.log = log;
        this.announce = announce;
    }

    public void rememberPortal(HunterDimension dim, HunterPortal portal) {
        if (!regions.regionReady(dim, portal.x(), portal.z())) {
            log.accept("PORTAL_NOT_REMEMBERED id=" + portal.id() + " dimension=" + dim + " reason=region not resident");
            return;
        }
        HunterPortal known = regions.grid(dim).portals.get(portal.id());
        if (known != null && portal.marker() == HunterPortal.Marker.UNREAD && known.marker() != HunterPortal.Marker.UNREAD) {
            portal = portal.withVerdict(known.marker(), known.origin());
        }
        regions.grid(dim).putPortal(portal);
    }

    public void readFrame(HunterDimension dim, String id, BlockPos at, boolean lit) { fallbacks.request(dim, world.session(), id, at, lit); }

    public void forgetSourcePortal(HunterCheckContext check) {
        HunterGrid grid = regions.grid(HunterDimension.NETHER);
        grid.portals.values().stream().filter(portal -> check.sourcePortal.contains(new HunterCheckPoint(portal.x(), portal.y(), portal.z()).block()))
            .map(HunterPortal::id).toList().forEach(grid::removePortal);
    }

    public void portalHit(HunterCheckContext check) {
        String message = "PORTAL_HIT destination=" + check.destination + " result=" + check.result + " check=" + check.id;
        log.accept(message);
        announce.accept("HunterBot " + message);
        display.hit(check.id, check.destination);
    }

    public void portalSeen(HunterCheckContext check, int index) {
        HunterPortalSighting sighting = check.sightings.get(index);
        var pos = sighting.position().block();
        log.accept("PORTAL_SEEN_NEAR_ARRIVAL check=" + check.id + " pos=" + pos.getX() + "," + pos.getY() + "," + pos.getZ()
            + " lit=" + sighting.lit() + " corners=" + sighting.corners());
        display.seen(check.id + ":" + index, sighting.position());
    }

    public CompletableFuture<Void> persistCheck(HunterCheckContext check, boolean complete) {
        HunterGrid grid = regions.grid(HunterDimension.NETHER);
        HunterCheckRecord record = check.record();
        if (complete && !check.committed) {
            if (!check.crossing) grid.checkStats.complete(record, settings.decimal("portal-cost-alpha"));
            check.committed = true;
            regions.memory().server(world.server()).values().forEach(value -> value.changedNodes.addAll(value.nodes.keySet()));
        }
        long key = HunterRegion.key((int) Math.floor(record.nether().x() / 16), (int) Math.floor(record.nether().z() / 16));
        if (!grid.regions.containsKey(key)) {
            log.accept("PORTAL_CHECK_UNSAVED " + new Gson().toJson(record));
            return regions.save();
        }
        grid.putCheck(record);
        CompletableFuture<Void> region = regions.save(HunterDimension.NETHER, key);
        return CompletableFuture.allOf(region, regions.save());
    }
}
