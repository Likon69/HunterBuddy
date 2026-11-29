package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.resource.SlotIntent;
import com.hunterbuddy.util.ServerSlot;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public final class HunterIgniteFrame extends Action {
    private static final int CONFIRM_TICKS = 10;
    private final HunterCheckContext check;
    private long lit;

    public HunterIgniteFrame(HunterCheckContext check) {
        super("ignite-frame");
        this.check = check;
        limit(CONFIRM_TICKS + 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        lit = -1;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (lit < 0) return light(ctx);
            HunterPortalShape shape = HunterPortalShape.read(check.route().world(), check.portalState().site().origin().up());
            if (shape != null) {
                check.portalState().noteSourcePortal(shape);
                HunterPortalFrames.rememberOwn(check.route(), check.originDimension(), shape, HunterPortalFrames.IGNITE, check.id());
                return Success.INSTANCE;
            }
            if (ctx.tick() - lit >= CONFIRM_TICKS) return fail(FailureCode.CONDITION_FALSE, "portal not lit after the fire");
            return new Running("waiting for the portal to light");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private NodeResult light(TickContext ctx) {
        WorldReader world = check.route().world();
        int slot = world.findSlot(stack -> stack.isOf(Items.FLINT_AND_STEEL) && !stack.willBreakNextUse());
        if (slot < 0) return fail(FailureCode.MISSING_ITEM, "usable flint and steel missing from hotbar");
        ClientPlayerEntity player = world.client().player;
        check.route().outputs().slot(ctx.owner(), new SlotIntent(slot, true));
        if (player.getInventory().getSelectedSlot() != slot) InvUtils.swap(slot, false);
        if (ServerSlot.get().slot() != slot) ServerSlot.get().select(slot);
        BlockPos interior = check.portalState().site().origin().up();
        world.client().interactionManager.interactBlock(player, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(interior), Direction.UP, interior, false));
        player.swingHand(Hand.MAIN_HAND);
        lit = ctx.tick();
        return new Running("fire placed in the frame");
    }
}
