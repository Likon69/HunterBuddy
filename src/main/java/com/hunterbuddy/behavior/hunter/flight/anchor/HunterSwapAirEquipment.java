package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.resource.MovementIntent;
import com.hunterbuddy.behavior.resource.SlotIntent;
import com.hunterbuddy.behavior.mc.inventory.EquipmentSwapLine;
import com.hunterbuddy.util.GliderSwap;
import java.util.function.Predicate;
import net.minecraft.component.EnchantmentEffectComponentTypes;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;

public final class HunterSwapAirEquipment extends Action {
    private final HunterRoute route;
    private final String by;
    private final HunterDropFlight drop;
    private final HunterAirEquipment equipment;
    private final Predicate<Sensors> ready;
    private final boolean crossing;
    private ItemStack expected;
    private long version;

    HunterSwapAirEquipment(HunterRoute route, HunterDropFlight drop, HunterAirEquipment equipment, Predicate<Sensors> ready, boolean crossing, String by) {
        super(equipment.leafName);
        this.by = by;
        this.route = route; this.drop = drop; this.equipment = equipment; this.ready = ready; this.crossing = crossing;
    }

    private boolean cutAllowed(Sensors sensors) {
        int margin = route.settings().integer("lava-anchor-margin");
        return crossing ? HunterGroundBelow.cutForCrossing(route.world(), sensors, margin) : HunterGroundBelow.cutForRegear(route.world(), sensors, margin);
    }

    @Override
    protected void onActionStart(TickContext ctx) { expected = null; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.outputs().movement(ctx.owner(), new MovementIntent(false, false, false, false, false, false, false));
            var player = route.world().client().player;
            boolean glider = equipment.glider();
            ItemStack worn = player.getEquippedStack(EquipmentSlot.CHEST);
            if (expected != null) {
                boolean unsafeChestplateExchange = (!glider && !crossing && !HunterGroundBelow.safeDuringFall(route.world(), ctx.sensors(),
                    route.settings().integer("lava-anchor-margin")));
                if (unsafeChestplateExchange) return fail(FailureCode.REFUSED, "lava appeared during the chestplate exchange");
                ItemStack comparable = worn.copy();
                if (expected.isDamageable()) comparable.setDamage(expected.getDamage());
                if ((glider || !ctx.sensors().gliding()) && ItemStack.areEqual(comparable, expected)
                    && route.outputs().inventory().playerVersion() > version && route.outputs().inventory().confirmedChest(worn)) return Success.INSTANCE;
                return new Running("waiting for confirmed air equipment exchange");
            }
            if (equipment.wearable(worn) && route.outputs().inventory().confirmedChest(worn)) return Success.INSTANCE;
            if (!glider && (!cutAllowed(ctx.sensors()) || (!crossing && !ready.test(ctx.sensors())))) {
                return fail(FailureCode.REFUSED, crossing ? "drop cutoff is no longer safe" : "drop cutoff is no longer safe or aligned");
            }
            if (!player.isCreative() && EnchantmentHelper.hasAnyEnchantmentsWith(worn, EnchantmentEffectComponentTypes.PREVENT_ARMOR_CHANGE)) {
                return fail(FailureCode.REFUSED, "chest equipment cannot be exchanged");
            }
            int slot = route.world().findSlot(equipment::wearable);
            if (slot < 0) return fail(FailureCode.MISSING_ITEM, "no prepared wearable for the air exchange");
            route.outputs().slot(ctx.owner(), new SlotIntent(slot, true));
            if (ctx.sensors().selectedSlot() != slot || ctx.sensors().serverSlot() != slot || !route.outputs().slotSettled(slot)
                || ctx.sensors().usingItem()) return new Running("settling wearable before the air exchange");
            if (!glider) drop.begin(ctx.sensors());
            expected = player.getInventory().getStack(slot).copy();
            route.outputs().inventory().observePlayer();
            version = route.outputs().inventory().playerVersion();
            EquipmentSwapLine.write(by, worn, expected);
            GliderSwap.swapSilently(Hand.MAIN_HAND);
            return new Running("confirming the air equipment exchange");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
