package com.hunterbuddy.mcp.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpPermissions;
import com.hunterbuddy.mcp.game.McpPositions;

public final class McpWorldScan {
    private record Hit(BlockPos pos, BlockState state, double distance) {}
    private final McpPositions positions;
    private final ArrayDeque<net.minecraft.world.level.ChunkPos> chunks = new ArrayDeque<>();
    private final PriorityQueue<Hit> hits = new PriorityQueue<>(Comparator.comparingDouble(Hit::distance).reversed());
    private ClientLevel world;
    private BlockPos center;
    private int radius;
    private int found;
    private Set<String> wanted;
    private CompletableFuture<JsonObject> result;
    public McpWorldScan(McpPositions positions) { this.positions = positions; }
    public CompletableFuture<JsonObject> begin(JsonObject args) {
        McpInputs.only(args, "blocks", "radius");
        if (result != null) throw new IllegalArgumentException("world scan already pending");
        if (!args.has("blocks") || !args.get("blocks").isJsonArray()) throw new IllegalArgumentException("blocks list required");
        Set<String> names = new java.util.HashSet<>();
        for (var value : args.getAsJsonArray("blocks")) {
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) throw new IllegalArgumentException("invalid block name");
            McpPermissions.block(value.getAsString()); names.add(value.getAsString());
        }
        if (names.isEmpty()) throw new IllegalArgumentException("blocks list must not be empty");
        radius = (int) McpInputs.integer(args, "radius", 16, 0, 64); wanted = Set.copyOf(names);
        var mc = Minecraft.getInstance(); world = mc.level; center = mc.player.blockPosition(); found = 0; hits.clear(); chunks.clear();
        for (int x = (center.getX() - radius) >> 4; x <= (center.getX() + radius) >> 4; x++) for (int z = (center.getZ() - radius) >> 4;
            z <= (center.getZ() + radius) >> 4; z++) chunks.addLast(new net.minecraft.world.level.ChunkPos(x, z));
        result = new CompletableFuture<>(); return result;
    }
    public void tick() {
        if (result == null) return;
        try { advance(); }
        catch (RuntimeException error) { var response = result; result = null; hits.clear(); chunks.clear(); world = null;
            if (response != null) response.completeExceptionally(error); }
    }
    private void advance() {
        if (Minecraft.getInstance().level != world) { cancel(); return; }
        var next = chunks.pollFirst();
        if (next != null) scanChunk(next);
        if (!chunks.isEmpty()) return;
        JsonArray blocks = new JsonArray();
        hits.stream().sorted(Comparator.comparingDouble(Hit::distance)).forEach(hit -> {
            JsonObject block = positions.json(Vec3.atCenterOf(hit.pos())); block.addProperty("block", BuiltInRegistries.BLOCK.getKey(hit.state().getBlock()).toString());
                block.addProperty("state", hit.state().toString()); block.addProperty("distance", Math.sqrt(hit.distance())); block.addProperty("provenance",
                "loaded"); blocks.add(block);
        });
        JsonObject done = new JsonObject(); done.add("blocks", blocks); done.addProperty("truncated", found > 500); done.addProperty("provenance", "loaded");
        var response = result; result = null; hits.clear(); chunks.clear(); world = null; response.complete(done);
    }
    private void scanChunk(net.minecraft.world.level.ChunkPos next) {
        var chunk = world.getChunkSource().getChunkNow(next.x(), next.z());
        if (chunk == null) return;
        int bottom = Math.max(world.getMinY(), center.getY() - radius), top = Math.min(world.getMaxY(), center.getY() + radius);
        for (int x = Math.max(next.x() * 16, center.getX() - radius); x <= Math.min(next.x() * 16 + 15, center.getX() + radius);
            x++) for (int z = Math.max(next.z() * 16, center.getZ() - radius); z <= Math.min(next.z() * 16 + 15, center.getZ() + radius);
            z++) for (int y = bottom; y <= top; y++) {
            BlockPos pos = new BlockPos(x, y, z); double distance = pos.distSqr(center);
            if (distance > (double) radius * radius) continue;
            BlockState state = chunk.getBlockState(pos);
            if (!wanted.contains(blockName(state))) continue;
            found++;
            if (hits.size() < 500) hits.add(new Hit(pos, state, distance));
            else if (distance < hits.peek().distance()) { hits.remove(); hits.add(new Hit(pos, state, distance)); }
        }
    }
    private static String blockName(BlockState state) {
        if (state.getBlock() instanceof ShulkerBoxBlock) return "shulker_box";
        if (state.getBlock() instanceof BedBlock) return "bed";
        if (state.getBlock() instanceof SignBlock) return "sign";
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
    }
    public void cancel() { if (result != null) { var response = result; result = null; hits.clear(); chunks.clear(); world = null;
        response.completeExceptionally(new IllegalArgumentException("world scan cancelled")); } }
}
