package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterCellText;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.resource.LookIntent;
import com.hunterbuddy.behavior.resource.SlotIntent;
import com.hunterbuddy.modules.regear.util.AirCatch;
import com.hunterbuddy.modules.regear.util.PlacementUtils;
import com.hunterbuddy.util.ServerSlot;
import java.util.ArrayList;
import java.util.List;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;

public final class HunterPlaceUnderFall extends Action {
    private static final float STRAIGHT_DOWN = 90f;
    private static final float MAX_PLACEMENT_PITCH = 80f;
    private static final int CADENCE = HunterDropPhysics.AIM_AHEAD_TICKS;
    private final HunterRoute route;
    private final Key<BlockPos> block;
    private static final int FALLBACK_TICKS = 120;
    private long startedAt;
    private long sentAt;
    private BlockPos sentCell;
    private boolean confirmedNoted;
    private boolean sentOnce;
    private final boolean aimAhead;

    public HunterPlaceUnderFall(HunterRoute route, Key<BlockPos> block) {
        this(route, block, false);
    }

    public HunterPlaceUnderFall(HunterRoute route, Key<BlockPos> block, boolean aimAhead) {
        super("place-obsidian-in-the-fall");
        this.route = route;
        this.block = block;
        this.aimAhead = aimAhead;
    }

    static long initialSentAt(long tick, boolean aimAheadFirst) { return aimAheadFirst ? tick : tick - CADENCE; }

    static boolean waiting(long tick, long sentAt) { return tick - sentAt < CADENCE; }

    private boolean deepEnough(Sensors sensors) {
        var floor = HunterGroundBelow.scan(route.world(), route.world().feet());
        return floor == null || HunterDropPhysics.aimAheadApplies(sensors.feetY() - floor.cell().getY(), sensors.velocityY());
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        startedAt = ctx.tick();
        sentAt = initialSentAt(ctx.tick(), aimAhead && deepEnough(ctx.sensors()));
        sentOnce = false;
        sentCell = null;
        confirmedNoted = false;
        route.pendingCells().resetCount();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            Sensors sensors = ctx.sensors();
            if (sensors.inLava()) return fail(FailureCode.REFUSED, "in lava while dropping");
            if (HunterGroundBelow.dryFloorUnderfoot(route.world())) {
                if (sentCell != null && !confirmedNoted && !route.world().state(sentCell).isReplaceable()) noteConfirmed(ctx);
                return finish(ctx, route.world().feet().down());
            }
            if (ctx.tick() - startedAt >= FALLBACK_TICKS) return fail(FailureCode.NOT_CONFIRMED, "falling anchor was not placed within the catch budget");
            if (sentCell == null) {
                BlockPos fallback = HunterDropPhysics.driftCompensatedLandingPos(HunterDropPhysics.Motion.of(sensors));
                if (!route.world().state(fallback).isReplaceable()) return finish(ctx, fallback);
            } else {
                boolean full = !route.world().state(sentCell).isReplaceable();
                boolean feetAbove = feetAbove(route.world().client().player.getY(), sentCell.getY());
                if (full && !confirmedNoted) noteConfirmed(ctx);
                if (move(feetAbove, full, route.pendingCells().pending(sentCell, ctx.tick())) == Move.WAIT) {
                    holdReady(route, ctx);
                    return new Running("obsidian sent, the bot is still above it");
                }
                lost(ctx, feetAbove ? "rejected" : "passed");
            }
            holdReady(route, ctx);
            if (waiting(ctx.tick(), sentAt)) {
                if (!sentOnce) aimAhead(ctx);
                return new Running(sentOnce ? "obsidian sent, waiting to stand on a block" : "aiming before the first obsidian");
            }
            return send(ctx);
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private List<BlockPos> candidateCells(TickContext ctx, ClientPlayerEntity player, BlockPos fallback) {
        List<BlockPos> cells = new ArrayList<>();
        if (catchable(fallback, ctx.tick()) && PlacementUtils.canPlace(fallback, false)) cells.add(fallback);
        for (BlockPos cell : AirCatch.cells(player.getEntityPos(), player.getVelocity(), player.getEyePos(), cell -> catchable(cell, ctx.tick()))) {
            if (!cells.contains(cell)) cells.add(cell);
        }
        return cells;
    }

    private void aimAhead(TickContext ctx) {
        ClientPlayerEntity player = route.world().client().player;
        int slot = route.world().findSlot(stack -> stack.isOf(Items.OBSIDIAN));
        if (slot < 0) return;
        BlockPos fallback = HunterDropPhysics.driftCompensatedLandingPos(HunterDropPhysics.Motion.of(ctx.sensors()));
        for (BlockPos cell : candidateCells(ctx, player, fallback)) {
            BlockHitResult hit = AirCatch.hit(cell, player.getEyePos(), this::supporting);
            if (hit == null) continue;
            aimAt(ctx, player, hit, slot);
            return;
        }
    }

    private NodeResult send(TickContext ctx) {
        ClientPlayerEntity player = route.world().client().player;
        BlockPos fallback = HunterDropPhysics.driftCompensatedLandingPos(HunterDropPhysics.Motion.of(ctx.sensors()));
        List<BlockPos> cells = candidateCells(ctx, player, fallback);
        int slot = route.world().findSlot(stack -> stack.isOf(Items.OBSIDIAN));
        if (cells.isEmpty() || slot < 0) return new Running("no catch cell within reach");
        int budget = AirCatch.blocksPerTick(player.getVelocity().y) + 1;
        boolean sent = false;
        for (BlockPos cell : cells) {
            if (budget == 0) break;
            BlockHitResult hit = AirCatch.hit(cell, player.getEyePos(), this::supporting);
            if (hit == null) continue;
            if (!sent) route.lava().noteCellChosen(ctx.tick());
            aimAt(ctx, player, hit, slot);
            if (!PlacementUtils.placeHit(hit, Hand.MAIN_HAND, true)) continue;
            notePending(ctx, cell, hit, fallback);
            if (!sent) { sentCell = cell; confirmedNoted = false; }
            sent = true;
            budget--;
        }
        if (!sent) return new Running("no catch cell within reach");
        sentAt = ctx.tick();
        sentOnce = true;
        route.lava().noteSent(ctx.tick());
        return new Running("obsidian sent, waiting to stand on a block");
    }

    private boolean catchable(BlockPos cell, long tick) {
        return route.world().inBounds(cell) && route.world().loaded(cell) && route.world().state(cell).isReplaceable() && !route.pendingCells().pending(cell, tick);
    }

    private void notePending(TickContext ctx, BlockPos cell, BlockHitResult hit, BlockPos fallback) {
        ClientPlayerEntity player = route.world().client().player;
        route.pendingCells().add(cell, ctx.tick());
        route.runtime().log("AIR_CATCH_SENT cell=" + HunterCellText.of(cell) + " tick=" + ctx.tick()
            + " against=" + HunterCellText.of(hit.getBlockPos()) + " face=" + hit.getSide()
            + " obsidian=" + route.world().count(Items.OBSIDIAN) + " pos=" + String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f", player.getX(), player.getY(), player.getZ())
            + " v=" + String.format(java.util.Locale.ROOT, "%.3f,%.3f,%.3f", player.getVelocity().x, player.getVelocity().y, player.getVelocity().z)
            + " airPlace=" + hit.getBlockPos().equals(cell) + " fallback=" + HunterCellText.of(fallback) + lookNote(ctx, player));
    }

    enum Move { SEND, WAIT }

    static boolean feetAbove(double feetY, int cellY) { return feetY >= cellY + 1; }

    static Move move(boolean feetAbove, boolean full, boolean pending) {
        return feetAbove && (full || pending) ? Move.WAIT : Move.SEND;
    }

    private void noteConfirmed(TickContext ctx) {
        confirmedNoted = true;
        route.runtime().log("AIR_CATCH_CONFIRMED cell=" + HunterCellText.of(sentCell) + " tick=" + ctx.tick() + " obsidian=" + route.world().count(Items.OBSIDIAN));
    }

    private void lost(TickContext ctx, String reason) {
        route.runtime().log("AIR_CATCH_LOST cell=" + HunterCellText.of(sentCell) + " tick=" + ctx.tick() + " reason=" + reason + " obsidian=" + route.world().count(Items.OBSIDIAN)
            + lookNote(ctx, route.world().client().player));
        sentCell = null;
    }

    static String lookNote(float yaw, float pitch, float serverYaw, float serverPitch, int clientSlot, int serverSlot, long sinceStart) {
        return String.format(java.util.Locale.ROOT, " look=%.1f,%.1f serverLook=%.1f,%.1f slot=%d/%d sinceStart=%d", yaw, pitch, serverYaw, serverPitch, clientSlot, serverSlot, sinceStart);
    }

    private String lookNote(TickContext ctx, ClientPlayerEntity player) {
        return lookNote(player.getYaw(), player.getPitch(), Rotations.serverYaw, Rotations.serverPitch,
            player.getInventory().getSelectedSlot(), ServerSlot.get().slot(), ctx.tick() - startedAt);
    }

    private void aimAt(TickContext ctx, ClientPlayerEntity player, BlockHitResult hit, int slot) {
        float[] angles = PlacementUtils.rotationsForHit(hit);
        angles[1] = Math.clamp(angles[1], -MAX_PLACEMENT_PITCH, MAX_PLACEMENT_PITCH);
        route.outputs().look(ctx.owner(), new LookIntent(angles[0], angles[1]));
        player.setYaw(angles[0]);
        player.setPitch(angles[1]);
        route.outputs().slot(ctx.owner(), new SlotIntent(slot, true));
        if (player.getInventory().getSelectedSlot() != slot) InvUtils.swap(slot, false);
        if (ServerSlot.get().slot() != slot) ServerSlot.get().select(slot);
    }

    private boolean supporting(BlockPos pos) {
        return !route.world().state(pos).isReplaceable() && !route.world().state(pos).getCollisionShape(route.world().client().world, pos).isEmpty();
    }

    private NodeResult finish(TickContext ctx, BlockPos platform) {
        ctx.bb().set(ctx.owner(), block, platform);
        return Success.INSTANCE;
    }

    public static void holdReady(HunterRoute route, TickContext ctx) {
        route.outputs().look(ctx.owner(), new LookIntent(ctx.sensors().yaw(), STRAIGHT_DOWN));
        int slot = route.world().findSlot(stack -> stack.isOf(Items.OBSIDIAN));
        if (slot >= 0) route.outputs().slot(ctx.owner(), new SlotIntent(slot, true));
    }
}
