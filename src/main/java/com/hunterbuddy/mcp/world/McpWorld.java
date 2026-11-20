package com.hunterbuddy.mcp.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Comparator;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.game.McpPositions;

public final class McpWorld {
    private final McpPositions positions;
    private final McpWorldScan scan;
    public McpWorld(McpPositions positions) { this.positions = positions; scan = new McpWorldScan(positions); }
    public JsonObject block(JsonObject args) {
        McpInputs.only(args, "x", "y", "z");
        BlockPos pos = positions.block(args, false);
        if (!positions.loaded(pos)) throw new IllegalArgumentException("not loaded");
        var world = MinecraftClient.getInstance().world;
        if (pos.getY() < world.getBottomY() || pos.getY() > world.getTopYInclusive()) throw new IllegalArgumentException("outside world height");
        return entry(pos);
    }
    private JsonObject entry(BlockPos pos) {
        var world = MinecraftClient.getInstance().world;
        JsonObject result = positions.json(pos.toCenterPos());
        result.addProperty("block", Registries.BLOCK.getId(world.getBlockState(pos).getBlock()).toString());
        result.addProperty("state", world.getBlockState(pos).toString());
        result.addProperty("provenance", "loaded");
        return result;
    }
    public java.util.concurrent.CompletableFuture<JsonObject> scan(JsonObject args) { return scan.begin(args); }
    public void tick() { scan.tick(); }
    public void close() { scan.cancel(); }
    public JsonObject entities(JsonObject args) {
        McpInputs.only(args, "radius");
        double radius = McpInputs.number(args, "radius", 32);
        if (radius < 0 || radius > 128) throw new IllegalArgumentException("invalid radius");
        var mc = MinecraftClient.getInstance();
        JsonArray entities = new JsonArray();
        mc.world.getOtherEntities(mc.player, mc.player.getBoundingBox().expand(radius), entity -> entity.squaredDistanceTo(mc.player) <= radius * radius)
            .stream().sorted(Comparator.comparingDouble(entity -> entity.squaredDistanceTo(mc.player))).forEach(entity -> {
                JsonObject result = positions.json(entity.getEntityPos()); result.addProperty("type", Registries.ENTITY_TYPE.getId(entity.getType()).toString());
                result.addProperty("distance", entity.distanceTo(mc.player)); result.addProperty("provenance", "loaded");
                if (entity instanceof net.minecraft.entity.player.PlayerEntity) result.addProperty("name", entity.getName().getString());
                entities.add(result);
            });
        JsonObject result = new JsonObject(); result.add("entities", entities); return result;
    }
}

