package com.hunterbuddy.behavior.hunter;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.mc.WorldReader;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;

public final class HunterRegearChest {
    final String name;
    BlockPos pos;
    boolean placed;
    boolean baselined;
    int baseline;
    boolean confirmed;
    boolean running;
    int gained;

    HunterRegearChest(String name) {
        this.name = name;
    }

    boolean present(WorldReader world) {
        return pos != null && world.loaded(pos) && world.state(pos).isOf(Blocks.ENDER_CHEST);
    }

    boolean broken(WorldReader world) {
        return placed && pos != null && world.loaded(pos) && !world.state(pos).isOf(Blocks.ENDER_CHEST);
    }

    void clear() {
        pos = null;
        placed = false;
        baselined = false;
        baseline = 0;
        confirmed = false;
        running = false;
        gained = 0;
    }

    JsonObject json() {
        JsonObject state = new JsonObject();
        if (pos != null) state.add("pos", HunterRegearChest.position(pos));
        state.addProperty("placed", placed);
        state.addProperty("baselined", baselined);
        state.addProperty("baseline", baseline);
        state.addProperty("confirmed", confirmed);
        state.addProperty("running", running);
        state.addProperty("gained", gained);
        return state;
    }

    void read(JsonObject state) {
        pos = state.has("pos") ? position(state.getAsJsonObject("pos")) : null;
        placed = state.get("placed").getAsBoolean();
        baselined = state.get("baselined").getAsBoolean();
        baseline = state.get("baseline").getAsInt();
        confirmed = state.get("confirmed").getAsBoolean();
        running = state.get("running").getAsBoolean();
        gained = state.get("gained").getAsInt();
    }

    static JsonObject position(BlockPos pos) {
        JsonObject state = new JsonObject();
        state.addProperty("x", pos.getX());
        state.addProperty("y", pos.getY());
        state.addProperty("z", pos.getZ());
        return state;
    }

    static BlockPos position(JsonObject state) {
        return new BlockPos(state.get("x").getAsInt(), state.get("y").getAsInt(), state.get("z").getAsInt());
    }
}
