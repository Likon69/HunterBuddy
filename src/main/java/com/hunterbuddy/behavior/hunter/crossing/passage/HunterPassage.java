package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.mc.runtime.WorldIdentity;
import com.hunterbuddy.behavior.mc.world.WorldReader;

public final class HunterPassage {
    private final WorldReader world;
    private final HunterSettings settings;
    private String expected;
    private int connection;
    private long deadline;
    private boolean arrived;
    private boolean wasArmed;

    public HunterPassage(WorldReader world, HunterSettings settings) { this.world = world; this.settings = settings; }

    public boolean expect(HunterDimension target) {
        if (expected != null) return false;
        if (!world.available() || world.client().getNetworkHandler() == null) return false;
        if (HunterDimension.from(world.identity().dimensionKey()) != target.opposite()) return false;
        expected = target == HunterDimension.NETHER ? "minecraft:the_nether" : "minecraft:overworld";
        connection = System.identityHashCode(world.client().getNetworkHandler().getConnection());
        arrived = false;
        return true;
    }

    boolean arm(HunterDimension target) {
        if (wasArmed || expected == null && !expect(target)) return false;
        deadline = now() + settings.integer("portal-passage-seconds") * 1000L;
        wasArmed = true;
        return true;
    }

    public WorldIdentity follow(WorldIdentity previous, boolean entering) {
        if (expected == null || !entering && !armed()) return previous;
        if (!world.available() || world.client().getNetworkHandler() == null) return previous;
        WorldIdentity current = world.identity();
        if (!current.dimensionKey().equals(expected) || connection != System.identityHashCode(world.client().getNetworkHandler().getConnection())) return previous;
        expected = null;
        arrived = true;
        return current;
    }

    public boolean arrived() { return arrived; }
    public boolean armed() { return expected != null && wasArmed && now() <= deadline; }
    public boolean expired() { return wasArmed && !armed() && !arrived; }
    public void clear() { expected = null; arrived = false; wasArmed = false; }
    private long now() { return System.nanoTime() / 1_000_000; }
}
