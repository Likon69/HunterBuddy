package com.hunterbuddy.mcp.game;

import com.google.gson.JsonObject;
import com.hunterbuddy.mcp.server.McpInputs;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

public final class McpPositions {
    private final McpCoords coords;
    public McpPositions(McpCoords coords) { this.coords = coords; }
    public String dimension() { return Minecraft.getInstance().level.dimension().identifier().toString(); }
    public Vec3 vector(JsonObject args, boolean optionalY) {
        for (String axis : optionalY ? new String[]{"x", "z"} : new String[]{"x", "y", "z"}) if (!args.has(axis)) throw new IllegalArgumentException("missing " + axis);
        McpCoords relative = coords.relativeCopy();
        return new Vec3(relative.absoluteBlock(dimension(), McpInputs.number(args, "x", 0), "x"),
            optionalY && !args.has("y") ? Minecraft.getInstance().player.getY() : relative.absoluteBlock(dimension(), McpInputs.number(args, "y", 0), "y"),
            relative.absoluteBlock(dimension(), McpInputs.number(args, "z", 0), "z"));
    }
    public BlockPos block(JsonObject args, boolean optionalY) { return BlockPos.containing(vector(args, optionalY)); }
    public JsonObject json(Vec3 position) { return coords.relativeCopy().position(dimension(), position.x, position.y, position.z); }
    public boolean loaded(BlockPos pos) { return Minecraft.getInstance().level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null; }
}
