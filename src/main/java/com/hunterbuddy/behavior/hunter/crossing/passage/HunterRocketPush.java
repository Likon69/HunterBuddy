package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.modules.mixin.accessors.FireworkRocketEntityAccessor;
import com.hunterbuddy.util.Rockets;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.FireworkRocketEntity;

final class HunterRocketPush {
    static final int TICKS_PER_DURATION = 10;
    static final int LIFETIME_SPREAD = 11;
    static final int EXPECTED_SPREAD = 5;
    static final int SPAWN_GRACE_TICKS = 4;
    private static final long NEVER = Long.MIN_VALUE / 2;

    private long firedAt = NEVER;
    private boolean seenSinceFired;
    private boolean started;
    private int firedDuration = 1;
    private int boostTicks;
    private int gapTicks;

    static int minimumTicks(int duration) { return TICKS_PER_DURATION * (duration + 1); }

    static int maximumTicks(int duration) { return minimumTicks(duration) + LIFETIME_SPREAD; }

    static int expectedTicks(int duration) { return minimumTicks(duration) + EXPECTED_SPREAD; }

    static boolean due(long sinceFired, boolean attached, boolean seenSinceFired, int duration) {
        if (sinceFired < minimumTicks(duration)) return false;
        if (seenSinceFired) return !attached;
        return !attached && sinceFired >= maximumTicks(duration) + SPAWN_GRACE_TICKS;
    }

    static int duration(WorldReader world) {
        int slot = world.findSlot(Rockets::isPlain);
        var player = world.client().player;
        return slot < 0 || player == null ? 1 : Rockets.flightDuration(player.getInventory().getStack(slot));
    }

    static boolean attached(ClientPlayerEntity player) {
        var world = player.getEntityWorld();
        if (world == null) return false;
        for (Entity entity : ((net.minecraft.client.world.ClientWorld) world).getEntities()) {
            if (entity instanceof FireworkRocketEntity firework && firework.isAlive() && ((FireworkRocketEntityAccessor) firework).getShooter() == player) return true;
        }
        return false;
    }

    void observe(long tick, ClientPlayerEntity player) {
        if (!started) return;
        if (attached(player)) {
            seenSinceFired = true;
            boostTicks++;
        } else gapTicks++;
    }

    boolean due(long tick, ClientPlayerEntity player) { return started && due(tick - firedAt, attached(player), seenSinceFired, firedDuration); }

    void noteFired(long tick, int duration) {
        firedAt = tick;
        firedDuration = duration;
        seenSinceFired = false;
        started = true;
    }

    boolean started() { return started; }

    int boostTicks() { return boostTicks; }

    int gapTicks() { return gapTicks; }
}
