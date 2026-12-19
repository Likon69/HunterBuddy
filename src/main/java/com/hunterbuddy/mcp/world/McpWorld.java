package com.hunterbuddy.mcp.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Comparator;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.Vec3;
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
        var world = Minecraft.getInstance().level;
        if (pos.getY() < world.getMinY() || pos.getY() > world.getMaxY()) throw new IllegalArgumentException("outside world height");
        return entry(pos);
    }
    private JsonObject entry(BlockPos pos) {
        var world = Minecraft.getInstance().level;
        JsonObject result = positions.json(Vec3.atCenterOf(pos));
        result.addProperty("block", BuiltInRegistries.BLOCK.getKey(world.getBlockState(pos).getBlock()).toString());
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
        var mc = Minecraft.getInstance();
        JsonArray entities = new JsonArray();
        mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(radius), entity -> entity.distanceToSqr(mc.player) <= radius * radius)
            .stream().sorted(Comparator.comparingDouble(entity -> entity.distanceToSqr(mc.player))).forEach(entity -> {
                JsonObject result = positions.json(entity.position()); result.addProperty("type", BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
                result.addProperty("distance", entity.distanceTo(mc.player)); result.addProperty("provenance", "loaded");
                if (entity instanceof net.minecraft.world.entity.player.Player) result.addProperty("name", entity.getName().getString());
                entities.add(result);
            });
        JsonObject result = new JsonObject(); result.add("entities", entities); return result;
    }
}

