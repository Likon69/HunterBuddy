package com.hunterbuddy.behavior.hunter.flight.following;

import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import meteordevelopment.meteorclient.events.game.ReceiveMessageEvent;
import meteordevelopment.orbit.EventHandler;

public final class HunterPathBlockage {
    private static final long WINDOW_MILLIS = 20_000;
    private static final String MARK = "Recalculated segment around path blockage";
    private static volatile long lastComplete = -1;
    private static volatile net.minecraft.util.math.BlockPos completedGoal;
    private final Consumer<String> log;
    private final AtomicInteger count = new AtomicInteger();
    private long reportedAt = System.currentTimeMillis();

    public HunterPathBlockage(Consumer<String> log) { this.log = log; }

    @EventHandler
    private void received(ReceiveMessageEvent event) {
        String text = event.getMessage().getString();
        if (text.contains(MARK)) count.incrementAndGet();
        String kind = text.contains("Computed path (") ? "path" : text.contains("Computed segment (") ? "segment" : text.contains("Path complete") ? "complete" : null;
        if (kind != null) noteGoal(kind);
        if ("complete".equals(kind)) lastComplete = System.currentTimeMillis();
    }

    private void noteGoal(String kind) {
        var player = net.minecraft.client.MinecraftClient.getInstance().player;
        var engine = baritone.api.BaritoneAPI.getProvider().getPrimaryBaritone();
        net.minecraft.util.math.BlockPos goal = engine == null ? null : engine.getElytraProcess().currentDestination();
        if (goal == null || player == null) {
            log.accept("ELYTRA_GOAL_SEEN msg=" + kind + " pos=none");
            return;
        }
        if ("complete".equals(kind)) completedGoal = goal;
        log.accept("ELYTRA_GOAL_SEEN msg=" + kind + " pos=" + goal.getX() + "," + goal.getY() + "," + goal.getZ()
            + " dist=" + Math.round(Math.sqrt(player.getBlockPos().getSquaredDistance(goal))) + " sentDist=" + Math.round(BaritoneBridge.lastSentDistance()));
    }

    public static long lastComplete() { return lastComplete; }

    public static net.minecraft.util.math.BlockPos completedGoal() { return completedGoal; }

    public static void forgetCompleted() { completedGoal = null; }

    public void observe(int feetY, int gap, int goalY) {
        long now = System.currentTimeMillis();
        if (now - reportedAt < WINDOW_MILLIS) return;
        reportedAt = now;
        int seen = count.getAndSet(0);
        if (seen > 0) log.accept("PATH_BLOCKAGE count=" + seen + " y=" + feetY + " gap=" + gap + " goalY=" + goalY);
    }
}
