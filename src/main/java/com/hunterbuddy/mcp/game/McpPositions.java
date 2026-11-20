package com.hunterbuddy.mcp.game;

import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import com.hunterbuddy.mcp.server.McpInputs;

public final class McpPositions {
    private final McpCoords coords;
    public McpPositions(McpCoords coords) { this.coords = coords; }
    public String dimension() { return MinecraftClient.getInstance().world.getRegistryKey().getValue().toString(); }
    public Vec3d vector(JsonObject args, boolean optionalY) {
        for (String axis : optionalY ? new String[]{"x", "z"} : new String[]{"x", "y", "z"}) if (!args.has(axis)) throw new IllegalArgumentException("missing " + axis);
        McpCoords relative = coords.relativeCopy();
        return new Vec3d(relative.absoluteBlock(dimension(), McpInputs.number(args, "x", 0), "x"),
            optionalY && !args.has("y") ? MinecraftClient.getInstance().player.getY() : relative.absoluteBlock(dimension(), McpInputs.number(args, "y", 0), "y"),
            relative.absoluteBlock(dimension(), McpInputs.number(args, "z", 0), "z"));
    }
    public BlockPos block(JsonObject args, boolean optionalY) { return BlockPos.ofFloored(vector(args, optionalY)); }
    public JsonObject json(Vec3d position) { return coords.relativeCopy().position(dimension(), position.x, position.y, position.z); }
    public boolean loaded(BlockPos pos) { return MinecraftClient.getInstance().world.getChunkManager().getWorldChunk(pos.getX() >> 4, pos.getZ() >> 4) != null; }
}
