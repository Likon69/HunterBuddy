package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.resource.LookIntent;
import com.hunterbuddy.behavior.resource.SlotIntent;
import com.hunterbuddy.modules.regear.util.AirCatch;
import com.hunterbuddy.modules.regear.util.PlacementUtils;
import com.hunterbuddy.util.ServerSlot;
import java.util.List;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;

public final class HunterPlaceUnderFall extends Action {
    private static final float STRAIGHT_DOWN = 90f;
    private static final int CADENCE = 2;
    private final HunterRoute route;
    private final Key<BlockPos> block;
    private long sentAt;

    public HunterPlaceUnderFall(HunterRoute route, Key<BlockPos> block) {
        super("place-obsidian-in-the-fall");
        this.route = route;
        this.block = block;
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        sentAt = ctx.tick() - CADENCE;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            Sensors sensors = ctx.sensors();
            if (route.lava.standingDry(sensors)) return standOnGround(ctx, sensors);
            holdReady(route, ctx);
            if (ctx.tick() - sentAt < CADENCE) return new Running("obsidian sent, waiting to stand on a block");
            return send(ctx);
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private NodeResult send(TickContext ctx) {
        ClientPlayerEntity player = route.world.client().player;
        List<BlockPos> cells = AirCatch.cells(player.getEntityPos(), player.getVelocity(), player.getEyePos(), cell -> catchable(cell, ctx.tick()));
        int slot = route.world.findSlot(stack -> stack.isOf(Items.OBSIDIAN));
        if (cells.isEmpty() || slot < 0) return new Running("no catch cell within reach");
        int budget = AirCatch.blocksPerTick(player.getVelocity().y);
        boolean sent = false;
        for (BlockPos cell : cells) {
            if (budget == 0) break;
            BlockHitResult hit = AirCatch.hit(cell, player.getEyePos(), this::supporting);
            if (hit == null) continue;
            if (!sent) route.lava.noteCellChosen(ctx.tick());
            aimAt(ctx, player, hit, slot);
            PlacementUtils.placeHit(hit, Hand.MAIN_HAND, true);
            notePending(ctx, cell, hit);
            sent = true;
            budget--;
        }
        if (!sent) return new Running("no catch cell within reach");
        sentAt = ctx.tick();
        route.lava.noteSent(ctx.tick());
        return new Running("obsidian sent, waiting to stand on a block");
    }

    private boolean catchable(BlockPos cell, long tick) {
        return route.world.inBounds(cell) && route.world.loaded(cell) && route.world.state(cell).isReplaceable() && !route.pendingCells.pending(cell, tick);
    }

    private void notePending(TickContext ctx, BlockPos cell, BlockHitResult hit) {
        route.pendingCells.add(cell, ctx.tick());
        route.runtime.log("AIR_CATCH_SENT cell=" + HunterCellText.of(cell) + " tick=" + ctx.tick()
            + " against=" + HunterCellText.of(hit.getBlockPos()) + " face=" + hit.getSide());
    }

    private void aimAt(TickContext ctx, ClientPlayerEntity player, BlockHitResult hit, int slot) {
        float[] angles = PlacementUtils.rotationsForHit(hit);
        route.outputs.look(ctx.owner(), new LookIntent(angles[0], angles[1]));
        player.setYaw(angles[0]);
        player.setPitch(angles[1]);
        route.outputs.slot(ctx.owner(), new SlotIntent(slot, true));
        if (player.getInventory().getSelectedSlot() != slot) InvUtils.swap(slot, false);
        if (ServerSlot.get().slot() != slot) ServerSlot.get().select(slot);
    }

    private boolean supporting(BlockPos pos) {
        return !route.world.state(pos).isReplaceable() && !route.world.state(pos).getCollisionShape(route.world.client().world, pos).isEmpty();
    }

    private NodeResult standOnGround(TickContext ctx, Sensors sensors) {
        ctx.bb().set(ctx.owner(), block, new BlockPos(sensors.feetX(), sensors.feetY() - 1, sensors.feetZ()));
        return Success.INSTANCE;
    }

    static void holdReady(HunterRoute route, TickContext ctx) {
        route.outputs.look(ctx.owner(), new LookIntent(ctx.sensors().yaw(), STRAIGHT_DOWN));
        int slot = route.world.findSlot(stack -> stack.isOf(Items.OBSIDIAN));
        if (slot >= 0) route.outputs.slot(ctx.owner(), new SlotIntent(slot, true));
    }
}
