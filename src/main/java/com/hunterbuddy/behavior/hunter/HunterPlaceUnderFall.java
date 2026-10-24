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
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;

public final class HunterPlaceUnderFall extends Action {
    private static final float STRAIGHT_DOWN = 90f;
    private final HunterRoute route;
    private final Key<BlockPos> block;

    public HunterPlaceUnderFall(HunterRoute route, Key<BlockPos> block) {
        super("place-obsidian-at-the-send-tick");
        this.route = route;
        this.block = block;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            Sensors sensors = ctx.sensors();
            if (route.lava.standingDry(sensors)) return standOnGround(ctx, sensors);
            holdLookDownAndSlotReady(ctx);
            BlockPos cell = HunterFallCatch.catchCell(HunterDropPhysics.Motion.of(sensors));
            if (!placeable(cell)) return new Running("no catch cell within reach");
            ctx.bb().set(ctx.owner(), block, cell);
            route.lava.noteCellChosen(ctx.tick());
            NodeResult placed = route.outputs.placement().placeBoxAgainstAir(ctx, cell, stack -> stack.isOf(Items.OBSIDIAN));
            if (placed instanceof Success) route.lava.noteSent(ctx.tick());
            return placed;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private NodeResult standOnGround(TickContext ctx, Sensors sensors) {
        ctx.bb().set(ctx.owner(), block, new BlockPos(sensors.feetX(), sensors.feetY() - 1, sensors.feetZ()));
        return Success.INSTANCE;
    }

    private void holdLookDownAndSlotReady(TickContext ctx) {
        route.outputs.look(ctx.owner(), new LookIntent(ctx.sensors().yaw(), STRAIGHT_DOWN));
        int slot = route.world.findSlot(stack -> stack.isOf(Items.OBSIDIAN));
        if (slot >= 0) route.outputs.slot(ctx.owner(), new SlotIntent(slot, true));
    }

    private boolean placeable(BlockPos cell) {
        return route.world.inBounds(cell) && route.world.loaded(cell) && route.world.state(cell).isReplaceable()
            && HunterFallCatch.withinReach(route.world.client().player.getEyePos(), cell);
    }
}
