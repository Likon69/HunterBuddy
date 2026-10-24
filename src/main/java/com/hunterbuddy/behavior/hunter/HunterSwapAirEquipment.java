package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.resource.MovementIntent;
import com.hunterbuddy.behavior.resource.SlotIntent;
import com.hunterbuddy.util.GliderSwap;
import java.util.function.Predicate;
import net.minecraft.component.EnchantmentEffectComponentTypes;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;

public final class HunterSwapAirEquipment extends Action {
    private final HunterRoute route;
    private final HunterDropFlight drop;
    private final boolean glider;
    private final Predicate<Sensors> ready;
    private ItemStack expected;
    private long version;

    HunterSwapAirEquipment(HunterRoute route, HunterDropFlight drop, boolean glider, Predicate<Sensors> ready) {
        super(glider ? "restore-air-drop-elytra" : "cut-air-drop-with-chestplate");
        this.route = route; this.drop = drop; this.glider = glider; this.ready = ready;
    }

    static boolean wearable(ItemStack stack, boolean glider) {
        return stack.getCount() == 1 && (glider ? GliderSwap.isGlider(stack) && FlightPlan.remaining(stack) > 16
            : GliderSwap.isChestPiece(stack) && !stack.willBreakNextUse());
    }

    @Override
    protected void onActionStart(TickContext ctx) { expected = null; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.outputs.movement(ctx.owner(), new MovementIntent(false, false, false, false, false, false, false));
            var player = route.world.client().player;
            ItemStack worn = player.getEquippedStack(EquipmentSlot.CHEST);
            if (expected != null) {
                if (!glider && !HunterAirDrop.safeDuringFall(route, ctx.sensors())) return fail(FailureCode.REFUSED, "lava appeared during the chestplate exchange");
                ItemStack comparable = worn.copy();
                if (expected.isDamageable()) comparable.setDamage(expected.getDamage());
                if ((glider || !ctx.sensors().gliding()) && ItemStack.areEqual(comparable, expected)
                    && route.outputs.inventory().playerVersion() > version && route.outputs.inventory().confirmedChest(worn)) return Success.INSTANCE;
                return new Running("waiting for confirmed air equipment exchange");
            }
            if (wearable(worn, glider) && route.outputs.inventory().confirmedChest(worn)) return Success.INSTANCE;
            if (!glider && (!HunterAirDrop.safeToCut(route, ctx.sensors()) || !ready.test(ctx.sensors()))) {
                return fail(FailureCode.REFUSED, "drop cutoff is no longer safe or aligned");
            }
            if (!player.isCreative() && EnchantmentHelper.hasAnyEnchantmentsWith(worn, EnchantmentEffectComponentTypes.PREVENT_ARMOR_CHANGE)) {
                return fail(FailureCode.REFUSED, "chest equipment cannot be exchanged");
            }
            int slot = route.world.findSlot(stack -> wearable(stack, glider));
            if (slot < 0) return fail(FailureCode.MISSING_ITEM, "no prepared wearable for the air exchange");
            route.outputs.slot(ctx.owner(), new SlotIntent(slot, true));
            if (ctx.sensors().selectedSlot() != slot || ctx.sensors().serverSlot() != slot || !route.outputs.slotSettled(slot)
                || ctx.sensors().usingItem()) return new Running("settling wearable before the air exchange");
            if (!glider) drop.begin(route, ctx.sensors());
            expected = player.getInventory().getStack(slot).copy();
            route.outputs.inventory().observePlayer();
            version = route.outputs.inventory().playerVersion();
            GliderSwap.swapSilently(Hand.MAIN_HAND);
            return new Running("confirming the air equipment exchange");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
