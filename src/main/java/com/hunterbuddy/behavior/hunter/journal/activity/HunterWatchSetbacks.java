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
            noteTick(ctx);
            if (seen >= 0 && total > seen) {
                route.runtime().log(HunterSetbackLine.of(total - seen, total, route.branch().stage(), HunterActivity.current().action(),
                    ctx.sensors().movementHolder(), route.world().client().player != null && route.world().client().player.isSneaking(),
                    ctx.sensors().onGround(), ctx.sensors().gliding(), ctx.sensors().regearRunning()));
                if (ctx.tick() - contextAt >= CONTEXT_GAP_TICKS) {
                    contextAt = ctx.tick();
                    route.runtime().log("SETBACK_CONTEXT count=" + (total - seen) + " lastTicks=[" + String.join(" | ", ticks) + "]");
                }
            }
            if (wasGliding && !ctx.sensors().gliding()) route.runtime().log(String.format(Locale.ROOT,
                "GLIDE_LOST vy=%.2f onGround=%s inWater=%s horizontalCollision=%s elytraEquipped=%s setbacks=%d stage=%s action=%s events=[%s]",
                ctx.sensors().velocityY(), ctx.sensors().onGround(), ctx.sensors().inWater(), ctx.sensors().horizontalCollision(), route.world().elytraEquipped(),
                total, route.branch().stage(), HunterActivity.current().action(), FlightEvents.recent(3000)));
            wasGliding = ctx.sensors().gliding();
            seen = total;
            return new Running("observing server position corrections");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void noteTick(TickContext ctx) {
        var player = route.world().client().player;
        if (player == null) return;
        var keys = player.input.playerInput;
        if (ticks.size() == TICKS_KEPT) ticks.removeFirst();
        ticks.addLast(String.format(Locale.ROOT, "t%d %s%s%s%s%s%s%s g=%s sn=%s pos=%.2f,%.2f,%.2f v=%.3f,%.3f,%.3f yaw=%.0f", ctx.tick(),
            keys.forward() ? "W" : "", keys.backward() ? "S" : "", keys.left() ? "A" : "", keys.right() ? "D" : "", keys.jump() ? "J" : "", keys.sneak() ? "C" : "",
            keys.sprint() ? "R" : "", player.isOnGround() ? 1 : 0, player.isSneaking() ? 1 : 0, player.getX(), player.getY(), player.getZ(),
            player.getVelocity().x, player.getVelocity().y, player.getVelocity().z, player.getYaw()) + " sent=" + sentMovement.take());
    }
}
