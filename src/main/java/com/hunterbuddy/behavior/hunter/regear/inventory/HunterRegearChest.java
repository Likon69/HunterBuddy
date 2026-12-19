package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

public final class HunterRegearChest {
    private final String name;
    private BlockPos pos;
    private boolean placed;
    private boolean baselined;
    private int baseline;
    private boolean confirmed;
    private boolean running;
    private int gained;

    public HunterRegearChest(String name) {
        this.name = name;
    }

    public boolean present(WorldReader world) {
        return pos != null && world.loaded(pos) && world.state(pos).is(Blocks.ENDER_CHEST);
    }

    public boolean broken(WorldReader world) {
        return placed && pos != null && world.loaded(pos) && !world.state(pos).is(Blocks.ENDER_CHEST);
    }

    public void clear() {
        pos = null;
        placed = false;
        baselined = false;
        baseline = 0;
        confirmed = false;
        running = false;
        gained = 0;
    }

    public JsonObject json() {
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

    public void read(JsonObject state) {
        pos = state.has("pos") ? position(state.getAsJsonObject("pos")) : null;
        placed = state.get("placed").getAsBoolean();
        baselined = state.get("baselined").getAsBoolean();
        baseline = state.get("baseline").getAsInt();
        confirmed = state.get("confirmed").getAsBoolean();
        running = state.get("running").getAsBoolean();
        gained = state.get("gained").getAsInt();
    }

    public static JsonObject position(BlockPos pos) {
        JsonObject state = new JsonObject();
        state.addProperty("x", pos.getX());
        state.addProperty("y", pos.getY());
        state.addProperty("z", pos.getZ());
        return state;
    }

    public static BlockPos position(JsonObject state) {
        return new BlockPos(state.get("x").getAsInt(), state.get("y").getAsInt(), state.get("z").getAsInt());
    }

    int baseline() { return baseline; }
    boolean baselined() { return baselined; }
    public boolean confirmed() { return confirmed; }
    int gained() { return gained; }
    public String name() { return name; }
    public boolean placed() { return placed; }
    public BlockPos pos() { return pos; }
    public boolean running() { return running; }

    void beginConversion(BlockPos point) { pos = point; running = true; }
    void confirmYield(int carried, int confirmedCount) { gained = Math.min(carried, confirmedCount) - baseline; confirmed = true; }
    void startBreaking(int count) { baseline = count; baselined = true; }
    public void locate(BlockPos point) { pos = point; }
    public void clearPosition() { pos = null; }
    public void endConversion() { running = false; }
    void notePlaced() { placed = true; }
}
