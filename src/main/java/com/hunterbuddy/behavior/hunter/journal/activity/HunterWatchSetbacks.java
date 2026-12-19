package com.hunterbuddy.behavior.hunter.journal.activity;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.mc.flight.FlightEvents;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

public final class HunterWatchSetbacks extends Action {
    private static final int TICKS_KEPT = 12;
    private static final long CONTEXT_GAP_TICKS = 40;
    private final HunterRoute route;
    private final Deque<String> ticks = new ArrayDeque<>();
    private final HunterSentMovement sentMovement = new HunterSentMovement();
    private long seen = -1;
    private long contextAt = -CONTEXT_GAP_TICKS;
    private boolean wasGliding;
    private double previousVy;
    private static final int ENTRY_FIRST_TICKS = 30;
    private static final int ENTRY_AROUND_TICKS = 10;
    private static final int ENTRY_LAST_TICKS = 10;
    private final java.util.List<String> entryFirst = new java.util.ArrayList<>();
    private final Deque<String> entryRecent = new ArrayDeque<>();
    private final Deque<String> entryLast = new ArrayDeque<>();
    private final java.util.List<String> entryBeforeBurst = new java.util.ArrayList<>();
    private final java.util.List<String> entryAfterBurst = new java.util.ArrayList<>();
    private boolean entryActive;
    private boolean entryBurstSeen;
    private int entryAfterLeft;
    private long entrySetbacksAtStart;
    private long entryLastTotal;

    public HunterWatchSetbacks(HunterRoute route) {
        super("watch-server-setbacks");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected void onActionStart(TickContext ctx) { sentMovement.subscribe(); }

    @Override
    protected void onActionStop(TickContext ctx, com.hunterbuddy.behavior.core.result.ExitReason reason) { sentMovement.unsubscribe(); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            long total = ctx.sensors().setbacks();
            trackEntry(total);
            noteTick(ctx);
            noteEntryBurst(total);
            if (seen >= 0 && total > seen) {
                route.runtime().log(HunterSetbackLine.of(total - seen, total, route.branch().stage(), HunterActivity.current().action(),
                    ctx.sensors().movementHolder(), route.world().client().player != null && route.world().client().player.isShiftKeyDown(),
                    ctx.sensors().onGround(), ctx.sensors().gliding(), ctx.sensors().regearRunning()));
                if (ctx.tick() - contextAt >= CONTEXT_GAP_TICKS) {
                    contextAt = ctx.tick();
                    route.runtime().log("SETBACK_CONTEXT count=" + (total - seen) + " lastTicks=[" + String.join(" | ", ticks) + "]");
                }
            }
            if (wasGliding && !ctx.sensors().gliding()) route.runtime().log(String.format(Locale.ROOT,
                "GLIDE_LOST vy=%.2f onGround=%s inWater=%s horizontalCollision=%s elytraEquipped=%s setbacks=%d stage=%s action=%s events=[%s]",
                ctx.sensors().velocityY(), ctx.sensors().onGround(), ctx.sensors().inWater(), ctx.sensors().horizontalCollision(), route.world().elytraEquipped(),
                total, route.branch().stage(), HunterActivity.current().action(), FlightEvents.recent(3000)) + HunterGlideLostFacts.of(route, ctx.sensors(), previousVy));
            wasGliding = ctx.sensors().gliding();
            previousVy = ctx.sensors().velocityY();
            seen = total;
            return new Running("observing server position corrections");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private boolean enterStageActive() {
        var check = route.crossingRun().skip();
        return check != null && "ENTER".equals(check.stages().current());
    }

    private void trackEntry(long total) {
        boolean entering = enterStageActive();
        if (entering && !entryActive) {
            entryActive = true;
            entryBurstSeen = false;
            entryAfterLeft = 0;
            entrySetbacksAtStart = total;
            entryLastTotal = total;
            entryFirst.clear();
            entryRecent.clear();
            entryLast.clear();
            entryBeforeBurst.clear();
            entryAfterBurst.clear();
        }
        if (!entering && entryActive) {
            entryActive = false;
            long during = total - entrySetbacksAtStart;
            route.runtime().log("PORTAL_ENTRY_TRACE result=" + (during > 0 ? "setback" : "ok") + " setbacks=" + during + " first=[" + String.join(" | ", entryFirst)
                + "] beforeFirstBurst=[" + String.join(" | ", entryBeforeBurst) + "] afterFirstBurst=[" + String.join(" | ", entryAfterBurst) + "] last=[" + String.join(" | ", entryLast) + "]");
        }
    }

    private void noteEntryBurst(long total) {
        if (!entryActive) return;
        if (!entryBurstSeen && total > entryLastTotal) {
            entryBurstSeen = true;
            entryBeforeBurst.addAll(entryRecent);
            entryAfterLeft = ENTRY_AROUND_TICKS;
        }
        entryLastTotal = total;
    }

    private void noteTick(TickContext ctx) {
        var player = route.world().client().player;
        if (player == null) return;
        var keys = player.input.keyPresses;
        String sentNow = String.valueOf(sentMovement.take());
        if (ticks.size() == TICKS_KEPT) ticks.removeFirst();
        ticks.addLast(String.format(Locale.ROOT, "t%d %s%s%s%s%s%s%s g=%s sn=%s pos=%.2f,%.2f,%.2f v=%.3f,%.3f,%.3f yaw=%.0f", ctx.tick(),
            keys.forward() ? "W" : "", keys.backward() ? "S" : "", keys.left() ? "A" : "", keys.right() ? "D" : "", keys.jump() ? "J" : "", keys.shift() ? "C" : "",
            keys.sprint() ? "R" : "", player.onGround() ? 1 : 0, player.isShiftKeyDown() ? 1 : 0, player.getX(), player.getY(), player.getZ(),
            player.getDeltaMovement().x, player.getDeltaMovement().y, player.getDeltaMovement().z, player.getYRot()) + " sent=" + sentNow);
        if (entryActive) addEntryTick(ctx, player, keys, sentNow);
    }

    private void addEntryTick(TickContext ctx, net.minecraft.client.player.LocalPlayer player, net.minecraft.world.entity.player.Input keys, String sentNow) {
        var feet = route.world().feet();
        var check = route.crossingRun().skip();
        net.minecraft.core.BlockPos base = null;
        if (check != null) {
            var site = check.portalState().site();
            var shape = check.portal(check.targetDimension());
            base = site != null ? site.origin() : shape != null ? shape.base() : null;
        }
        String line = "t" + ctx.tick() + " " + (keys.forward() ? "W" : "") + (keys.backward() ? "S" : "") + (keys.left() ? "A" : "") + (keys.right() ? "D" : "")
            + (keys.jump() ? "J" : "") + (keys.shift() ? "C" : "") + (keys.sprint() ? "R" : "") + " pos=" + player.getX() + "," + player.getY() + "," + player.getZ()
            + " g=" + (player.onGround() ? 1 : 0) + " hc=" + (player.horizontalCollision ? 1 : 0) + " vc=" + (player.verticalCollision ? 1 : 0)
            + " under=" + blockName(feet.below()) + " feetBlock=" + blockName(feet) + " base=" + (base == null ? "none" : base.toShortString() + ":" + blockName(base) + "/" + blockName(base.above()))
            + " sent=" + sentNow;
        if (entryFirst.size() < ENTRY_FIRST_TICKS) entryFirst.add(line);
        if (entryRecent.size() == ENTRY_AROUND_TICKS) entryRecent.removeFirst();
        entryRecent.addLast(line);
        if (entryBurstSeen && entryAfterLeft > 0) { entryAfterBurst.add(line); entryAfterLeft--; }
        if (entryLast.size() == ENTRY_LAST_TICKS) entryLast.removeFirst();
        entryLast.addLast(line);
    }

    private String blockName(net.minecraft.core.BlockPos pos) {
        return route.world().loaded(pos) ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(route.world().state(pos).getBlock()).getPath() : "unloaded";
    }
}
