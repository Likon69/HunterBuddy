package com.hunterbuddy.behavior.hunter.mcp;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.mcp.hunter.McpCompass;
import com.hunterbuddy.mcp.hunter.McpOverviewBot;
import com.hunterbuddy.mcp.hunter.McpOverviewFrame;
import com.hunterbuddy.mcp.hunter.McpOverviewPath;
import com.hunterbuddy.mcp.hunter.McpOverviewScene;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

final class HunterMcpOverview {
    private static final double BLOCKS_PER_CHUNK = 16;
    private final HunterDimension dimension;
    private final OptionalInt radius;
    private final MinecraftClient client = MinecraftClient.getInstance();
    private final String server = HunterWorldSession.serverOf(client);
    private final HunterAtlas atlas;
    private final HunterGrid grid;

    HunterMcpOverview(HunterDimension dimension, OptionalInt radius) {
        this.dimension = dimension;
        this.radius = radius;
        atlas = HunterAtlasMaps.atlas(server, dimension);
        HunterRuntime runtime = HunterMcpBridge.runtime();
        grid = runtime == null ? atlas.mcpGrid() : runtime.regions().grid(dimension);
    }

    McpOverviewScene read() {
        ensureAvailable();
        ClientPlayerEntity player = client.player;
        HunterDimension current = HunterDimension.from(client.world.getRegistryKey().getValue().toString());
        double factor = current == null || current == dimension ? 1 : current.project(1);
        double centerX = player.getX() * factor / BLOCKS_PER_CHUNK;
        double centerZ = player.getZ() * factor / BLOCKS_PER_CHUNK;
        int pending = radius.isPresent() ? atlas.mcpRequest(centerX, centerZ, radius.getAsInt()) : atlas.mcpRequestAll();
        ensureAvailable();
        McpOverviewFrame frame = frame(centerX, centerZ);
        List<McpOverviewPath> paths = new ArrayList<>();
        Set<String> branches = new HashSet<>();
        for (HunterAtlasData.Line piece : atlas.mcpPieces()) {
            if (piece.kind() != HunterAtlasData.Kind.BRANCH) continue;
            branches.add(piece.id());
            boolean followed = piece.id().equals(atlas.followed());
            if (!piece.levels().isEmpty()) piece.levels().getFirst().forEach(part -> paths.add(new McpOverviewPath(followed, part)));
        }
        Optional<McpOverviewBot> bot = current == dimension ? Optional.of(new McpOverviewBot(
            HunterCell.key((int) Math.floor(player.getX() / BLOCKS_PER_CHUNK), (int) Math.floor(player.getZ() / BLOCKS_PER_CHUNK)),
            McpCompass.heading(player.getYaw()))) : Optional.empty();
        Set<Long> flown = atlas.terrain().flownChunks((int) Math.floor(frame.minX()), (int) Math.floor(frame.minZ()),
            (int) Math.ceil(frame.maxX()) - 1, (int) Math.ceil(frame.maxZ()) - 1);
        return new McpOverviewScene(dimension.name(), frame, paths, branches.size(), openEnds(), portals(), order(), bot, pending > 0, flown,
            atlas.terrain().importing());
    }

    private void ensureAvailable() {
        if (atlas.unavailable()) throw new IllegalArgumentException("map unavailable: atlas storage failed");
    }

    private McpOverviewFrame frame(double centerX, double centerZ) {
        if (radius.isPresent()) return McpOverviewFrame.around(centerX, centerZ, radius.getAsInt());
        HunterAtlasData.Bounds bounds = atlas.bounds();
        if (bounds == null && atlas.terrain().importing()) throw new IllegalArgumentException("map loading: retry shortly");
        if (bounds == null) throw new IllegalArgumentException("no trail known in " + dimension.name());
        return new McpOverviewFrame(bounds.minX(), bounds.minZ(), bounds.maxX(), bounds.maxZ());
    }

    private Set<Long> openEnds() {
        Set<Long> cells = new HashSet<>();
        for (HunterAtlasData.Mark mark : atlas.marks(HunterAtlasData.Marker.FRONTIER)) if (mark.id().startsWith(HunterAtlas.EXIT_PREFIX)) cells.add(mark.cell());
        if (grid != null) for (HunterFrontier frontier : grid.frontier().values()) cells.add(frontier.target());
        return cells;
    }

    private Set<Long> portals() {
        Set<Long> cells = new HashSet<>();
        for (HunterAtlasData.Marker marker : List.of(HunterAtlasData.Marker.BOT_PORTAL, HunterAtlasData.Marker.USER_PORTAL, HunterAtlasData.Marker.PORTAL,
            HunterAtlasData.Marker.USED_PORTAL)) {
            for (HunterAtlasData.Mark mark : atlas.marks(marker)) cells.add(mark.cell());
        }
        return cells;
    }

    private OptionalLong order() {
        HunterActivity activity = HunterActivity.current();
        if (activity.goal() == null || activity.dimension() != dimension || !HunterMcpBridge.orderActive(server)) return OptionalLong.empty();
        return OptionalLong.of(HunterCell.key((int) Math.floor(activity.goal().x()), (int) Math.floor(activity.goal().z())));
    }
}
