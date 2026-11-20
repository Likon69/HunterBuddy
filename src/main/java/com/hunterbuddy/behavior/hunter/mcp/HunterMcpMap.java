package com.hunterbuddy.behavior.hunter.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapSelection;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlan;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import com.hunterbuddy.mcp.game.McpCoords;
import com.hunterbuddy.mcp.hunter.McpIds;
import com.hunterbuddy.mcp.hunter.McpMapLimit;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;

final class HunterMcpMap {
    private final McpCoords coords;
    private final McpIds ids;
    private final HunterDimension dimension;
    private final String scope;
    private final HunterAtlas atlas;
    private final HunterGrid grid;
    private final HunterRoute route;
    private final double x;
    private final double z;
    private final int radius;
    private final JsonObject result = new JsonObject();
    private final McpMapLimit limit = new McpMapLimit(result);

    HunterMcpMap(McpCoords coords, McpIds ids, HunterDimension dimension, int radius) {
        this.coords = coords;
        this.ids = ids;
        this.dimension = dimension;
        this.radius = radius;
        MinecraftClient client = MinecraftClient.getInstance();
        String server = HunterWorldSession.serverOf(client);
        scope = server + "|" + dimension;
        atlas = HunterAtlasMaps.atlas(server, dimension);
        HunterRuntime runtime = HunterMcpBridge.runtime();
        grid = runtime == null ? atlas.mcpGrid() : runtime.regions().grid(dimension);
        route = runtime == null ? null : runtime.evaluation().mcpRoute();
        HunterDimension current = HunterDimension.from(client.world.getRegistryKey().getValue().toString());
        double factor = current == dimension ? 1 : current == null ? 1 : current.project(1);
        x = client.player.getX() * factor / 16;
        z = client.player.getZ() * factor / 16;
    }

    JsonObject read() {
        result.addProperty("dimension", dimension.name());
        result.addProperty("radiusChunks", radius);
        result.addProperty("observedAt", java.time.Instant.now().toString());
        result.add("center", coords.chunk(dimension.key(), x, z));
        atlasState(result, atlas.mcpRequest(x, z, radius), grid != null);
        com.hunterbuddy.mcp.hunter.McpMapSections sections = new com.hunterbuddy.mcp.hunter.McpMapSections(result);
        sections.read("branches", this::branches);
        sections.read("junctions", this::junctions);
        sections.read("openFronts", this::fronts);
        sections.read("portals", this::portals);
        sections.read("exits", this::exits);
        sections.read("selection", this::selection);
        sections.read("plan", this::plan);
        sections.read("forbiddenZones", this::zones);
        sections.read("highways", this::highways);
        sections.read("bot", this::bot);
        return limit.finish();
    }

    static void atlasState(JsonObject result, int pending, boolean runtimeAvailable) {
        result.addProperty("loading", pending > 0);
        result.addProperty("pendingTiles", pending);
        if (!runtimeAvailable) result.addProperty("runtimeSections", "unavailable: bot is off");
    }

    private void branches() {
        JsonArray branches = array("branches");
        if (grid != null) {
            for (HunterTrailMap.Branch branch : grid.trailMap().around((int) Math.floor(x), (int) Math.floor(z), radius)) {
                JsonObject item = branch(branch);
                if (item != null && !limit.add(branches, item)) break;
            }
        } else {
            atlasLines:
            for (HunterAtlasData.Line line : atlas.mcpLines()) {
                if (line.kind() != HunterAtlasData.Kind.BRANCH || line.levels().isEmpty()) continue;
                for (List<Long> part : line.levels().getFirst()) {
                    JsonObject item = branch(new HunterTrailMap.Branch(line.id(), null, part, atlas.width(line.id())));
                    if (item != null) {
                        item.addProperty("provenance", "memory");
                        if (!limit.add(branches, item)) break atlasLines;
                    }
                }
            }
        }
    }

    private void junctions() {
        JsonArray junctions = array("junctions");
        if (grid != null) {
            for (HunterTrailMap.Junction junction : grid.trailMap().junctions()) {
                if (!near(junction.cell())) continue;
                JsonObject item = base(junction.id(), junction.cell());
                JsonArray ports = new JsonArray();
                for (HunterTrailMap.Port port : junction.ports()) {
                    JsonObject part = base(port.branch(), port.cell());
                    ports.add(part);
                    if (ports.size() >= 256) { limit.truncate("junction ports limit"); break; }
                }
                item.add("ports", ports);
                if (!limit.add(junctions, item)) break;
            }
        }
    }

    private void fronts() {
        JsonArray fronts = array("openFronts");
        if (grid != null) {
            for (HunterFrontier frontier : grid.frontier().values()) {
                if (!near(frontier.target())) continue;
                JsonObject item = base(frontier.id(), frontier.target());
                item.addProperty("branch", id(frontier.segment()));
                if (!limit.add(fronts, item)) break;
            }
        }
    }

    private void portals() {
        JsonArray portals = array("portals");
        if (grid != null) {
            for (HunterPortal portal : grid.portals().values()) {
                long cell = HunterCell.key((int) Math.floor(portal.x() / 16), (int) Math.floor(portal.z() / 16));
                if (!near(cell)) continue;
                JsonObject item = base(portal.id(), cell);
                boolean user = route != null && route.ownPortals().userPortals().snapshot().contains(dimension + "|" + portal.id());
                item.addProperty("source", user ? "user" : portal.source().name().toLowerCase(java.util.Locale.ROOT));
                item.addProperty("state", portal.marker().name());
                if (!limit.add(portals, item)) break;
            }
        }
    }

    private void zones() {
        JsonObject zones = new JsonObject();
        zones.addProperty("provenance", "memory");
        zones.addProperty("userDefinedZonesAvailable", false);
        zones.addProperty("reason", "user-defined forbidden zones are not implemented in the map");
        zones.addProperty("policy", "user portal exclusion and highway corridor");
        zones.addProperty("userPortals", route == null ? 0 : route.ownPortals().userPortals().snapshot().stream().filter(value -> value.startsWith(dimension + "|")).count());
        result.add("forbiddenZones", zones);
    }

    private void highways() {
        JsonObject highways = com.hunterbuddy.mcp.hunter.McpHighwaySummary.of(new HunterHighways().distance(dimension, x * 16, z * 16), HunterMcpBridge.highwayCorridor());
        result.add("highways", highways);
    }

    private void bot() {
        JsonObject bot = HunterMcpBridge.status(coords);
        var client = MinecraftClient.getInstance();
        String current = client.world.getRegistryKey().getValue().toString();
        bot.add("position", coords.position(current, client.player.getX(), client.player.getY(), client.player.getZ()));
        bot.addProperty("heading", client.player.getYaw());
        bot.addProperty("provenance", "loaded");
        result.add("bot", bot);
    }

    private JsonObject branch(HunterTrailMap.Branch branch) {
        List<Long> clipped = new ArrayList<>();
        for (long cell : branch.line()) {
            if (!near(cell)) continue;
            clipped.add(cell);
            if (clipped.size() == 2048) { limit.truncate("branch point limit"); break; }
        }
        if (clipped.isEmpty()) return null;
        JsonObject item = base(branch.id(), clipped.getFirst());
        item.addProperty("parent", id(branch.parent()));
        item.addProperty("widthChunks", grid == null ? atlas.mcpWidth(branch.id()) : Double.valueOf(branch.width()));
        if (grid == null) item.add("followed", com.google.gson.JsonNull.INSTANCE);
        else item.addProperty("followed", branch.line().stream().allMatch(cell -> grid.trailMap().followed(cell, branch.width())));
        item.addProperty("clipped", clipped.size() != branch.line().size());
        JsonArray points = new JsonArray();
        for (long cell : HunterPolyline.simplify(clipped, 1)) points.add(point(cell));
        item.add("points", points);
        return item;
    }

    private void exits() {
        JsonArray exits = array("exits");
        if (route == null) return;
        List<HunterExit> snapshot = route.pilot().exitState();
        int rank = 0;
        for (HunterExit exit : snapshot.reversed()) {
            if (exit.dimension() != dimension) continue;
            Integer lifo = exit.open() ? ++rank : null;
            if (!near(exit.attach())) continue;
            JsonObject item = base(exit.id(), exit.attach());
            item.addProperty("state", exit.status().name());
            item.addProperty("lifoRank", lifo);
            item.add("attach", point(exit.attach()));
            if (!limit.add(exits, item)) break;
        }
    }

    private void selection() {
        String server = HunterWorldSession.serverOf(MinecraftClient.getInstance());
        JsonArray selected = new JsonArray();
        for (String value : HunterMapSelection.get(server, dimension)) selected.add(id(value));
        result.add("selection", selected);
    }

    private void plan() {
        String server = HunterWorldSession.serverOf(MinecraftClient.getInstance());
        JsonArray plan = array("plan");
        HunterSelectionView.View view = HunterSelectionView.get(server);
        if (view == null || view.plan() == null || view.plan().dimension() != dimension) return;
        int number = 0;
        for (HunterSelectionPlan.Step step : view.plan().steps()) {
            JsonObject item = new JsonObject();
            item.addProperty("id", id(step.id()));
            item.addProperty("number", ++number);
            item.addProperty("reverse", step.reverse());
            item.addProperty("current", number - 1 == view.plan().index());
            item.addProperty("provenance", "memory");
            if (step.start() != null) item.add("start", point(step.start()));
            if (step.end() != null) item.add("end", point(step.end()));
            if (!limit.add(plan, item)) break;
        }
    }

    private JsonArray array(String name) {
        JsonArray array = new JsonArray();
        result.add(name, array);
        return array;
    }

    private JsonObject point(long cell) { return coords.chunk(dimension.key(), HunterCell.x(cell), HunterCell.z(cell)); }
    private String id(String value) { return ids.encode(scope, value); }
    private boolean near(long cell) { return Math.hypot(HunterCell.x(cell) - x, HunterCell.z(cell) - z) <= radius; }

    private JsonObject base(String id, long cell) {
        JsonObject item = new JsonObject();
        item.addProperty("id", id(id));
        item.add("position", point(cell));
        boolean loaded = dimension == HunterDimension.from(MinecraftClient.getInstance().world.getRegistryKey().getValue().toString())
            && MinecraftClient.getInstance().world.getChunkManager().getWorldChunk(HunterCell.x(cell), HunterCell.z(cell)) != null;
        boolean analysed = grid != null && grid.cell(HunterCell.x(cell), HunterCell.z(cell)) != null;
        item.addProperty("provenance", analysed ? "analysed" : loaded ? "loaded" : "memory");
        item.addProperty("loaded", loaded);
        return item;
    }
}

