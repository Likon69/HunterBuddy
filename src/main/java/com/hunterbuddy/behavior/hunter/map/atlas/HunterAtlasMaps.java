package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalGeometry;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterMemoryStore;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegionMemory;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBranchRequest;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.MinecraftClient;

public final class HunterAtlasMaps {
    static final int OBSERVE_TICKS = 20;
    private static final int BLOCKS_PER_CHUNK = 16;
    private static final Map<String, Map<HunterDimension, HunterAtlas>> SERVERS = new HashMap<>();
    private HunterAtlasMaps() {}

    public static HunterAtlas atlas(String server, HunterDimension dimension) {
        return SERVERS.computeIfAbsent(server, key -> new EnumMap<>(HunterDimension.class)).computeIfAbsent(dimension,
            key -> create(server, dimension));
    }

    private static HunterAtlas create(String server, HunterDimension dimension) {
        Path path = HunterMemoryStore.open(line -> {}).atlasPath(server, dimension);
        return new HunterAtlas(new HunterAtlasFile(path), path, dimension);
    }

    public static void refresh(String server) {
        Map<HunterDimension, HunterAtlas> maps = SERVERS.get(server);
        if (maps != null) maps.values().forEach(HunterAtlas::update);
    }

    public static void mcpTick() {
        long now = System.nanoTime();
        SERVERS.values().forEach(maps -> maps.values().forEach(atlas -> atlas.mcpPump(now)));
    }

    public static void mcpRelease() { SERVERS.values().forEach(maps -> maps.values().forEach(HunterAtlas::mcpRelease)); }

    public static void observe(HunterWorldSession world, HunterRegionMemory regions, HunterRoute route, long tick) {
        MinecraftClient client = MinecraftClient.getInstance();
        for (HunterDimension dimension : HunterDimension.values()) {
            HunterAtlas map = atlas(world.server(), dimension);
            HunterGrid grid = regions.grid(dimension);
            double projection = dimension == world.dimension() ? 1 : world.dimension().project(1);
            map.terrain().observe(grid, route, (int) Math.floor(client.player.getX() * projection / BLOCKS_PER_CHUNK),
                (int) Math.floor(client.player.getZ() * projection / BLOCKS_PER_CHUNK), client.options.getClampedViewDistance() + 2, tick);
            if (grid != null && tick % OBSERVE_TICKS == 0) {
                map.observe(grid);
                markers(world.server(), grid, dimension, route);
                if (dimension != world.dimension() || route == null || !route.branch().following()) map.releaseFollow();
            }
            map.saveIfDue(tick);
        }
        if (route != null && tick % OBSERVE_TICKS == 0) for (HunterCrossing crossing : route.passageZones().crossings()) crossing(world.server(), crossing);
    }

    private static void markers(String server, HunterGrid grid, HunterDimension dimension, HunterRoute route) {
        HunterAtlas atlas = atlas(server, dimension);
        List<String> users = route == null ? List.of() : route.ownPortals().userPortals().snapshot();
        for (HunterPortal portal : grid.portals().values()) {
            if (portal.source() == HunterPortal.Source.INFERRED) continue;
            boolean user = users.contains(dimension + "|" + portal.id()) || users.contains(dimension + "|seen:" + ((int) Math.floor(portal.x()) >> 4) + ":"
                + ((int) Math.floor(portal.z()) >> 4));
            HunterAtlasData.Marker kind = portalMarker(user, portal);
            HunterAtlasData.Marker marker = route != null && route.skipMemory().portalFailed(HunterPortalGeometry.portalKey(dimension, portal)) ? kind.refusedKind() : kind;
            atlas.mark(new HunterAtlasData.Mark(portal.id(), marker, cell(portal.x(), portal.z())));
        }
        for (HunterCheckRecord check : grid.checks().values()) check(server, check);
    }

    private static void check(String server, HunterCheckRecord check) {
        if (!check.result().crossed()) return;
        if (check.nether() != null) atlas(server, HunterDimension.NETHER).mark(new HunterAtlasData.Mark(check.id(), HunterAtlasData.Marker.CHECK,
            cell(check.nether().x(), check.nether().z())));
        HunterCheckPoint point = check.destination() != null ? check.destination() : check.expected();
        if (point != null) atlas(server, check.destinationDimension()).mark(new HunterAtlasData.Mark(check.id() + ":arrival", HunterAtlasData.Marker.CHECK,
            cell(point.x(), point.z())));
    }

    private static void crossing(String server, HunterCrossing crossing) {
        if (crossing.source() == null || crossing.destination() == null) return;
        HunterAtlas from = atlas(server, crossing.from());
        HunterAtlas to = atlas(server, crossing.to());
        long source = cell(crossing.source().x(), crossing.source().z());
        long destination = cell(crossing.destination().x(), crossing.destination().z());
        dropBotPortal(from, crossing.id(), source);
        dropBotPortal(to, crossing.id(), destination);
        from.line("crossing:" + crossing.id(), HunterAtlasData.Kind.CROSSING, List.of(source,
            cell(crossing.to().project(crossing.destination().x()), crossing.to().project(crossing.destination().z()))), HunterAtlasData.State.KNOWN);
        to.line("crossing:" + crossing.id(), HunterAtlasData.Kind.CROSSING, List.of(destination,
            cell(crossing.from().project(crossing.source().x()), crossing.from().project(crossing.source().z()))), HunterAtlasData.State.KNOWN);
    }

    public static void forget(String server, HunterDimension dimension, Collection<Long> cells) { atlas(server, dimension).forget(cells); }

    public static void end(String server) {
        HunterBranchRequest.clear(server);
        Map<HunterDimension, HunterAtlas> maps = SERVERS.get(server);
        if (maps != null) maps.values().forEach(HunterAtlas::end);
    }

    public static CompletableFuture<Void> reset(String server) {
        CompletableFuture<Void> result = new CompletableFuture<>();
        MinecraftClient.getInstance().execute(() -> {
            try {
                List<CompletableFuture<Void>> resets = new ArrayList<>();
                for (HunterDimension dimension : HunterDimension.values()) resets.add(atlas(server, dimension).reset());
                CompletableFuture.allOf(resets.toArray(CompletableFuture[]::new)).whenComplete((ignored, error) -> {
                    if (error == null) result.complete(null);
                    else result.completeExceptionally(error);
                });
            } catch (RuntimeException ex) { result.completeExceptionally(ex); }
        });
        return result;
    }

    public static CompletableFuture<Void> dropRoute(String server) {
        CompletableFuture<Void> result = new CompletableFuture<>();
        MinecraftClient.getInstance().execute(() -> {
            try {
                for (HunterDimension dimension : HunterDimension.values()) atlas(server, dimension).dropRouteMarks();
                result.complete(null);
            } catch (RuntimeException ex) { result.completeExceptionally(ex); }
        });
        return result;
    }

    public static void resetCurrent() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.getNetworkHandler() == null) return;
        String server = HunterWorldSession.serverOf(client);
        for (HunterDimension dimension : HunterDimension.values()) atlas(server, dimension).reset();
    }

    private static void dropBotPortal(HunterAtlas atlas, String id, long cell) {
        atlas.marks(HunterAtlasData.Marker.BOT_PORTAL).stream().filter(mark -> mark.id().equals(id) && mark.cell() == cell).forEach(atlas::unmark);
    }

    private static long cell(double x, double z) { return HunterCell.key((int) Math.floor(x / BLOCKS_PER_CHUNK), (int) Math.floor(z / BLOCKS_PER_CHUNK)); }

    private static HunterAtlasData.Marker portalMarker(boolean user, HunterPortal portal) {
        if (user) {
            return HunterAtlasData.Marker.USER_PORTAL;
        }
        if (portal.source() == HunterPortal.Source.OWN) {
            return HunterAtlasData.Marker.BOT_PORTAL;
        }
        if (portal.source() == HunterPortal.Source.BORROWED) {
            return HunterAtlasData.Marker.USED_PORTAL;
        }
        return HunterAtlasData.Marker.PORTAL;
    }

}
