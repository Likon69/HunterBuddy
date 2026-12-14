package com.hunterbuddy.behavior.hunter.mcp;

import java.util.function.LongPredicate;
import com.google.gson.Gson;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterLogBuffer;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapForgetting;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGridBits;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapScreen;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapSelection;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotPause;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBranchRequest;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapVisits;
import com.hunterbuddy.behavior.hunter.route.orders.HunterCrossLookHere;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import com.hunterbuddy.mcp.game.McpCoords;
import com.hunterbuddy.mcp.game.McpDimension;
import com.hunterbuddy.mcp.hunter.McpCrossingView;
import com.hunterbuddy.mcp.hunter.McpOrderLedger;
import com.hunterbuddy.modules.TreeJava;
import meteordevelopment.meteorclient.systems.modules.Modules;

public final class HunterMcpBridge {
    static final String HIGHWAY_CORRIDOR_SETTING = HunterSettings.meteorName("modern-highway-corridor");
    private static final double BLOCKS_PER_CHUNK = 16;
    private static final Gson GSON = new Gson();
    private static final java.util.Set<String> UNTRACKED_ORDERS = java.util.Set.of("forget_selected", "forget_visible", "forget_explored", "add_visit", "remove_visit");
    private static final McpOrderLedger ORDERS = new McpOrderLedger();
    private static HunterRuntime runtime;
    private static java.util.function.BooleanSupplier controlled = () -> false;
    public static void control(java.util.function.BooleanSupplier value) { controlled = value; }
    public static boolean controlsGame() { return controlled.getAsBoolean(); }
    public static boolean controlPause() {
        if (!HunterBotPause.available() || HunterBotPause.paused()) return false;
        HunterBotPause.toggle();
        if (!HunterBotPause.paused()) throw new IllegalArgumentException("HunterBot pause refused");
        return true;
    }
    public static void controlResume() { if (HunterBotPause.paused()) HunterBotPause.toggle(); }
    public static boolean controlReady() { TreeJava value = module();
        return (!value.pauseAvailable() || value.userPaused() && value.snapshot().state() == com.hunterbuddy.behavior.core.result.RootState.PAUSED)
        && value.mcpInventory().manualReady(); }
    public static com.hunterbuddy.behavior.mc.inventory.InventoryBridge inventory() { return module().mcpInventory(); }
    public static meteordevelopment.meteorclient.settings.Settings settings() { return module().settings; }
    public static boolean botActive() { return module().isActive(); }
    public static void observe(HunterRuntime value) { runtime = value; }
    public static void release(HunterRuntime value) { if (runtime == value) runtime = null; }
    static HunterRuntime runtime() { return runtime; }

    public static LongPredicate navigationTrail(HunterDimension dimension) {
        HunterRoute route = runtime == null ? null : runtime.evaluation().mcpRoute();
        return route == null ? null : cell -> route.navigation().trailCell(dimension, cell);
    }
    public static void pumpAtlas() { HunterAtlasMaps.mcpTick(); }
    public static void releaseAtlas() { HunterAtlasMaps.mcpRelease(); }

    public static JsonObject map(com.hunterbuddy.mcp.game.McpCoords coords, com.hunterbuddy.mcp.hunter.McpIds ids, String dimension, int radius) {
        return new HunterMcpMap(coords, ids, dimension(dimension), radius).read();
    }

    public static HunterMcpMapRendered mapImage(McpCoords coords, com.hunterbuddy.mcp.hunter.McpIds ids, HunterMcpMapRequest request) {
        HunterDimension dimension = dimension(request.dimension());
        String server = HunterWorldSession.serverOf(net.minecraft.client.MinecraftClient.getInstance());
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, dimension);
        HunterGrid grid = runtime == null ? atlas.mcpGrid() : runtime.regions().grid(dimension);
        return new HunterMcpMapImage(new HunterMcpMapContext(coords, ids, dimension, server, atlas, grid, request)).render();
    }

    private static HunterDimension dimension(String key) {
        if (key == null || key.isEmpty()) key = net.minecraft.client.MinecraftClient.getInstance().world.getRegistryKey().getValue().toString();
        String normalized = McpDimension.key(key);
        for (HunterDimension dimension : HunterDimension.values()) if (dimension.name().equals(normalized)) return dimension;
        throw new IllegalArgumentException("unsupported map dimension");
    }

    public static JsonObject select(com.hunterbuddy.mcp.hunter.McpIds ids, String key, java.util.List<String> tokens) {
        HunterDimension dimension = dimension(key);
        String server = HunterWorldSession.serverOf(net.minecraft.client.MinecraftClient.getInstance());
        String scope = server + "|" + dimension;
        HunterGrid grid = runtime == null ? HunterAtlasMaps.atlas(server, dimension).mcpGrid() : runtime.regions().grid(dimension);
        java.util.List<String> selection = new java.util.ArrayList<>();
        java.util.Map<String, Double> lengths = new java.util.HashMap<>();
        for (String token : tokens) {
            String id = ids.decode(scope, token);
            HunterTrailMap.Branch branch = grid == null ? null : grid.trailMap().branch(id);
            if (branch == null) {
                HunterAtlasData.Line saved = HunterAtlasMaps.atlas(server,
                    dimension).mcpLines().stream().filter(line -> line.id().equals(id) && line.kind() == HunterAtlasData.Kind.BRANCH).findFirst().orElse(null);
                if (saved == null) throw new IllegalArgumentException("branch no longer available");
                selection.add(id);
                lengths.put(id, saved.summary().blocks() / BLOCKS_PER_CHUNK);
                continue;
            }
            selection.add(id);
            HunterAtlasData.Line line = HunterAtlasMaps.atlas(server,
                dimension).mcpLines().stream().filter(saved -> saved.id().equals(id) && saved.kind() == HunterAtlasData.Kind.BRANCH).findFirst().orElse(null);
            HunterAtlasData.Summary summary = line == null ? new HunterAtlasData.Summary(HunterPolyline.length(branch.line()) * BLOCKS_PER_CHUNK,
                HunterAtlasData.State.KNOWN) : line.summary();
            lengths.put(id, summary.blocks() / BLOCKS_PER_CHUNK);
        }
        HunterMapScreen.mcpSelection(server, dimension, selection, lengths);
        int count = HunterMapSelection.get(server, dimension).size();
        testMark("MCP_SELECT ids=" + count + " dimension=" + dimension);
        JsonObject result = new JsonObject();
        result.addProperty("selected", count);
        return result;
    }

    public static JsonObject order(McpCoords coords, com.hunterbuddy.mcp.hunter.McpIds ids, String key, String kind, long x, long z, boolean here, String token, long radius) {
        String server = HunterWorldSession.serverOf(net.minecraft.client.MinecraftClient.getInstance());
        long cursor = HunterLogBuffer.get().next();
        HunterMapOrders.Note baseline = HunterMapOrders.lastNote(server);
        String baselineText = HunterMapOrders.last(server);
        JsonObject result = placeOrder(coords, ids, key, kind, x, z, here, token, radius);
        result.addProperty("orderId", ORDERS.record(kind, cursor, !UNTRACKED_ORDERS.contains(kind), baseline == null ? null : baseline.state().label(),
            baseline == null ? null : baseline.reason(), baselineText, System.currentTimeMillis()));
        result.addProperty("cursor", cursor);
        return result;
    }

    public static void sampleOrders() {
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.world == null) return;
        String server = HunterWorldSession.serverOf(client);
        HunterMapOrders.Note note = HunterMapOrders.lastNote(server);
        ORDERS.observe(note == null ? null : note.state().label(), note == null ? null : note.reason(), HunterMapOrders.last(server), System.currentTimeMillis());
    }

    public static void clearOrders() { ORDERS.clear(); }

    private static JsonObject placeOrder(McpCoords coords, com.hunterbuddy.mcp.hunter.McpIds ids, String key, String kind, long x, long z, boolean here, String token, long radius) {
        HunterDimension dimension = dimension(key);
        String server = HunterWorldSession.serverOf(net.minecraft.client.MinecraftClient.getInstance());
        if (kind.equals("forget_selected") || kind.equals("forget_visible") || kind.equals("forget_explored")) return forget(coords, kind, dimension, server, x, z, radius);
        if (kind.equals("add_visit") || kind.equals("remove_visit")) return visit(coords, kind, dimension, server, x, z);
        java.util.List<String> selected = HunterMapSelection.get(server, dimension);
        HunterMapOrders.Kind action = switch (kind) {
            case "follow_selection" -> HunterMapOrders.Kind.FOLLOW_SELECTION;
            case "cross_selection" -> HunterMapOrders.Kind.CROSS_SELECTION;
            case "go_cell" -> HunterMapOrders.Kind.GO_CELL;
            case "cross_look" -> HunterMapOrders.Kind.CROSS_LOOK;
            case "cancel" -> HunterMapOrders.Kind.CANCEL;
            case "forget_point" -> HunterMapOrders.Kind.FORGET_POINT;
            case "go_point" -> HunterMapOrders.Kind.GO_POINT;
            case "land" -> HunterMapOrders.Kind.LAND;
            default -> throw new IllegalArgumentException("unknown map order");
        };
        boolean selectionMissing = (action == HunterMapOrders.Kind.FOLLOW_SELECTION || action == HunterMapOrders.Kind.CROSS_SELECTION) && selected.isEmpty();
        if (selectionMissing) throw new IllegalArgumentException("selection is empty");
        long cell = 0;
        java.util.List<String> targets = java.util.List.of();
        if (action == HunterMapOrders.Kind.GO_CELL || action == HunterMapOrders.Kind.CROSS_LOOK) {
            if (here && dimension != dimension("")) throw new IllegalArgumentException("the bot is not in that dimension");
            var player = net.minecraft.client.MinecraftClient.getInstance().player;
            long absoluteX = here ? player.getBlockX() >> 4 : coords.absoluteChunk(dimension.key(), x, true);
            long absoluteZ = here ? player.getBlockZ() >> 4 : coords.absoluteChunk(dimension.key(), z, false);
            boolean cellOutOfRange = absoluteX < Integer.MIN_VALUE || absoluteX > Integer.MAX_VALUE || absoluteZ < Integer.MIN_VALUE || absoluteZ > Integer.MAX_VALUE;
            if (cellOutOfRange) throw new IllegalArgumentException("map cell out of range");
            cell = HunterCell.key((int) absoluteX, (int) absoluteZ);
            HunterGrid grid = runtime == null ? null : runtime.regions().grid(dimension);
            LongPredicate navigation = navigationTrail(dimension);
            Long trail = action == HunterMapOrders.Kind.CROSS_LOOK && grid != null && navigation != null
                ? HunterCrossLookHere.trailCell(HunterCell.x(cell), HunterCell.z(cell), navigation) : null;
            if (trail != null) cell = trail;
            String branch = grid == null ? null : grid.trailMap().owner(cell);
            if (branch != null) targets = java.util.List.of(branch);
        } else if (action == HunterMapOrders.Kind.FORGET_POINT) {
            targets = java.util.List.of(ids.decode(server + "|" + dimension, token));
        } else if (action == HunterMapOrders.Kind.GO_POINT) {
            String point = ids.decode(server + "|" + dimension, token);
            targets = java.util.List.of(point.startsWith(HunterAtlas.EXIT_PREFIX) ? point.substring(HunterAtlas.EXIT_PREFIX.length()) : point);
        } else if (action == HunterMapOrders.Kind.FOLLOW_SELECTION || action == HunterMapOrders.Kind.CROSS_SELECTION) targets = selected;
        place(server, action == HunterMapOrders.Kind.GO_POINT ? new HunterMapOrders.Order(action, targets) : new HunterMapOrders.Order(action, targets, dimension, cell));
        JsonObject result = new JsonObject();
        result.addProperty("order", coords.text(HunterMapOrders.describe(server, 60000), dimension.name()));
        result.addProperty("active", orderActive(server));
        return result;
    }

    private static JsonObject visit(McpCoords coords, String kind, HunterDimension dimension, String server, long x, long z) {
        long absoluteX = coords.absoluteChunk(dimension.key(), x, true);
        long absoluteZ = coords.absoluteChunk(dimension.key(), z, false);
        if (absoluteX < Integer.MIN_VALUE || absoluteX > Integer.MAX_VALUE || absoluteZ < Integer.MIN_VALUE || absoluteZ > Integer.MAX_VALUE) throw new IllegalArgumentException("map cell out of range");
        HunterMapVisits visits = HunterMapVisits.forMap(server, () -> dimension);
        long cell = HunterCell.key((int) absoluteX, (int) absoluteZ);
        JsonObject result = new JsonObject();
        result.addProperty("visit", (kind.equals("add_visit") ? visits.add(cell) : visits.remove(cell)).label);
        return result;
    }

    private static JsonObject forget(McpCoords coords, String kind, HunterDimension dimension, String server, long x, long z, long radius) {
        JsonObject result = new JsonObject();
        if (kind.equals("forget_selected")) {
            java.util.List<String> selected = HunterMapSelection.get(server, dimension);
            if (selected.isEmpty()) throw new IllegalArgumentException("selection is empty");
            var points = HunterMapForgetting.selectedPoints(server, dimension, new java.util.LinkedHashSet<>(selected));
            if (points.isEmpty()) throw new IllegalArgumentException("no map points near the selection");
            HunterMapForgetting.forgetPoints(server, dimension, HunterMapOrders.Kind.FORGET_VISIBLE, points, step -> selected.contains(step.id()));
            HunterMapForgetting.clearSelection(server, dimension);
            result.addProperty("forgotten", points.size());
            return result;
        }
        long chunkX = coords.absoluteChunk(dimension.key(), x, true), chunkZ = coords.absoluteChunk(dimension.key(), z, false);
        int reach = (int) Math.max(1, Math.ceil(radius / 16.0));
        boolean outOfRange = Math.abs(chunkX) + reach > Integer.MAX_VALUE || Math.abs(chunkZ) + reach > Integer.MAX_VALUE;
        if (outOfRange) throw new IllegalArgumentException("map zone out of range");
        var zone = new HunterGridBits.Rect((int) chunkX - reach, (int) chunkX + reach, (int) chunkZ - reach, (int) chunkZ + reach);
        if (kind.equals("forget_visible")) {
            var points = HunterMapForgetting.pointsIn(server, dimension, zone);
            if (points.isEmpty()) throw new IllegalArgumentException("no map points in the zone");
            HunterMapForgetting.forgetPoints(server, dimension, HunterMapOrders.Kind.FORGET_VISIBLE, points, step -> step.start() != null
                && HunterCell.x(step.start()) >= zone.minX() && HunterCell.x(step.start()) <= zone.maxX() && HunterCell.z(step.start()) >= zone.minZ() && HunterCell.z(step.start()) <= zone.maxZ());
            result.addProperty("forgotten", points.size());
            return result;
        }
        String refusal = HunterMapForgetting.exploredRefusal(zone);
        if (refusal != null) throw new IllegalArgumentException(refusal);
        HunterMapForgetting.forgetExplored(server, dimension, zone);
        result.addProperty("regions", HunterMapForgetting.regions(zone));
        return result;
    }

    static void place(String server, HunterMapOrders.Order order) {
        if (order.kind() == HunterMapOrders.Kind.CANCEL) HunterBranchRequest.cancel(server);
        HunterMapOrders.place(server, order);
    }

    static boolean orderActive(String server) { return HunterMapOrders.active(server) || HunterBranchRequest.current(server) != null
        && HunterBranchRequest.current(server).active(); }

    static int highwayCorridor() {
        HunterRoute route = runtime == null ? null : runtime.evaluation().mcpRoute();
        if (route != null) return route.settings().integer("modern-highway-corridor");
        var setting = module().settings.get(HIGHWAY_CORRIDOR_SETTING);
        if (setting == null || !(setting.get() instanceof Number value)) throw new IllegalArgumentException("highway corridor setting unavailable: " + HIGHWAY_CORRIDOR_SETTING);
        return value.intValue();
    }

    public static String orderText() {
        return HunterMapOrders.describe(HunterWorldSession.serverOf(net.minecraft.client.MinecraftClient.getInstance()), Long.MAX_VALUE);
    }

    public static void testMark(String message) {
        if (runtime != null) runtime.log(message);
        else {
            String line = "HunterBot " + message;
            com.hunterbuddy.HunterBuddyAddon.LOG.info(line);
            var world = net.minecraft.client.MinecraftClient.getInstance().world;
            HunterLogBuffer.get().add(line, world == null ? "unknown" : world.getRegistryKey().getValue().toString());
        }
    }

    public static JsonObject waitSample(McpCoords coords) {
        JsonObject sample = new JsonObject();
        HunterActivity activity = HunterActivity.current();
        sample.addProperty("action", activity.action());
        sample.addProperty("reason", coords.text(activity.reason() == null ? "unknown" : activity.reason(), activity.dimension() == null ? "unknown" : activity.dimension().name()));
        sample.addProperty("order", coords.text(orderText(), activity.dimension() == null ? "unknown" : activity.dimension().name()));
        if (activity.goal() != null && net.minecraft.client.MinecraftClient.getInstance().player != null) {
            var player = net.minecraft.client.MinecraftClient.getInstance().player;
            sample.addProperty("goalDistanceChunks", Math.hypot(activity.goal().x() - player.getX() / 16, activity.goal().z() - player.getZ() / 16));
        }
        return sample;
    }
    private HunterMcpBridge() {}

    public static JsonObject status(McpCoords coords) {
        TreeJava module = module();
        HunterActivity activity = HunterActivity.current();
        String dimension = McpDimension.key(activity.dimension() == null ? null : activity.dimension().key());
        JsonObject result = new JsonObject();
        result.addProperty("moduleActive", module.isActive());
        result.addProperty("paused", HunterBotPause.paused());
        result.addProperty("action", coords.text(activity.action(), dimension));
        result.addProperty("reason", coords.text(activity.reason() == null ? "unknown" : activity.reason(), dimension));
        result.add("lines", coords.sanitize(GSON.toJsonTree(activity.lines()), dimension));
        result.add("goal", target(activity.goal(), dimension, coords));
        result.add("next", target(activity.next(), dimension, coords));
        result.add("engine", coords.sanitize(GSON.toJsonTree(module.snapshot()), dimension));
        result.add("activity", HunterActivityAgeView.read(activity.tick(), module.isActive(), HunterJournal.get().running(), HunterJournal.get().activityAgeMs()));
        result.add("order", coords.sanitize(ORDERS.latest(), dimension));
        result.add("crossing", crossing(module, coords, dimension));
        result.add("anomalies", HunterAnomalyView.read());
        result.add("preflight", HunterPreflightView.read());
        return result;
    }

    private static JsonObject crossing(TreeJava module, McpCoords coords, String dimension) {
        if (!module.isActive()) return McpCrossingView.unavailable("bot is off");
        HunterRoute route = runtime == null ? null : runtime.display().route();
        if (route == null) return McpCrossingView.unavailable("no route");
        HunterCheckContext check = route.crossingRun().skip();
        Boolean ordered = check == null || check.skipNode() == null ? null : route.pilot().crossingOrdered(check.skipNode());
        JsonObject view = McpCrossingView.read(check, ordered, coords, dimension);
        if (check != null) view.addProperty("orderedLimit", HunterReturnCrossingView.ORDERED_LIMIT);
        view.add("return", HunterReturnCrossingView.read(check, route.passageZones().openCrossing(), coords));
        return view;
    }

    private static com.google.gson.JsonElement target(HunterActivity.Target target, String dimension, McpCoords coords) {
        if (target == null) return JsonNull.INSTANCE;
        try {
            JsonObject result = coords.position(dimension, target.x() * 16, 0, target.z() * 16);
            result.remove("y");
            result.addProperty("label", coords.text(target.label(), dimension));
            return result;
        } catch (IllegalArgumentException error) { return JsonNull.INSTANCE; }
    }

    public static JsonObject toggle(boolean on, McpCoords coords) {
        if (on && controlled.getAsBoolean()) throw new IllegalArgumentException("control is taken");
        TreeJava module = module();
        net.minecraft.client.network.ClientPlayerEntity player = net.minecraft.client.MinecraftClient.getInstance().player;
        if (!on && module.isActive() && player != null && player.isGliding()) throw new IllegalArgumentException("off refused: player is gliding, place map_order land and wait for the landing");
        if (module.isActive() != on) module.toggle();
        return status(coords);
    }

    public static JsonObject pause(boolean paused, McpCoords coords) {
        if (!paused && controlled.getAsBoolean()) throw new IllegalArgumentException("control is taken");
        if (!HunterBotPause.available()) throw new IllegalArgumentException("bot is off");
        if (HunterBotPause.paused() != paused) HunterBotPause.toggle();
        if (HunterBotPause.paused() != paused) throw new IllegalArgumentException("pause state refused");
        return status(coords);
    }

    private static Runnable resetRoute = () -> {};
    private static Runnable resetMap = () -> {};
    public static void resets(Runnable route, Runnable map) { resetRoute = route; resetMap = map; }

    public static String reset(String target) {
        net.minecraft.client.network.ClientPlayerEntity player = net.minecraft.client.MinecraftClient.getInstance().player;
        String refusal = player == null ? "no player" : module().isActive() ? "HunterBot is on: turn it off first"
            : player.isGliding() ? "player is gliding: land first" : !player.isOnGround() ? "player is not on the ground" : null;
        if (refusal != null) {
            testMark("MCP_RESET target=" + target + " result=refused reason=" + refusal);
            throw new IllegalArgumentException("reset refused: " + refusal);
        }
        (target.equals("route") ? resetRoute : resetMap).run();
        testMark("MCP_RESET target=" + target + " result=done reason=ok");
        return "{\"target\":\"" + target + "\",\"result\":\"done\"}";
    }

    private static TreeJava module() {
        TreeJava module = Modules.get().get(TreeJava.class);
        if (module == null) throw new IllegalArgumentException("TreeJava unavailable");
        return module;
    }
}
