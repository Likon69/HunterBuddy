package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterEquipmentWatch;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.resource.MovementIntent;
import com.hunterbuddy.behavior.resource.SlotIntent;
import com.hunterbuddy.behavior.mc.inventory.EquipmentSwapLine;
import com.hunterbuddy.util.GliderSwap;
import java.util.function.Predicate;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

public final class HunterSwapAirEquipment extends Action {
    private final HunterRoute route;
    private final String by;
    private final HunterDropFlight drop;
    private final HunterAirEquipment equipment;
    private final Predicate<Sensors> ready;
    private final Predicate<Sensors> safe;
    private final boolean crossing;
    private ItemStack expected;
    private long version;
    private int usedSlot;
    private String lastResult;

    HunterSwapAirEquipment(HunterRoute route, HunterDropFlight drop, HunterAirEquipment equipment, Predicate<Sensors> ready, boolean crossing, Predicate<Sensors> safe, String by) {
        super(equipment.leafName);
        this.by = by;
        this.route = route; this.drop = drop; this.equipment = equipment; this.ready = ready; this.crossing = crossing; this.safe = safe;
    }

    private boolean cutAllowed(Sensors sensors) {
        int margin = route.settings().integer("lava-anchor-margin");
        return crossing ? safe.test(sensors) : HunterGroundBelow.cutForRegear(route.world(), sensors, margin);
    }

    private String refusal(Sensors sensors) {
        if (crossing) return "drop cutoff is no longer safe";
        String why = HunterGroundBelow.regearCutRefusal(route.world(), sensors, route.settings().integer("lava-anchor-margin"));
        if (why == null) why = sensors.gliding() ? "not-aligned" : "not-gliding";
        return "drop cutoff is no longer safe or aligned: " + why;
    }

    @Override
    protected void onActionStart(TickContext ctx) { expected = null; usedSlot = -1; lastResult = "none"; }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) {
        if (expected != null) HunterEquipmentWatch.ended(route.runtime()::log, ctx.tick(), reason, lastResult, usedSlot, route.world().client(), route.outputs().inventory());
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        NodeResult result = step(ctx);
        lastResult = result instanceof Failure failure ? "Failure(" + failure.code() + ": " + failure.reason() + ")" : result.getClass().getSimpleName();
        return result;
    }

    private NodeResult step(TickContext ctx) {
        try {
            route.outputs().movement(ctx.owner(), new MovementIntent(false, false, false, false, false, false, false));
            var player = route.world().client().player;
            boolean glider = equipment.glider();
            ItemStack worn = player.getItemBySlot(EquipmentSlot.CHEST);
            if (expected != null) {
                boolean unsafeChestplateExchange = (!glider && !crossing && !HunterGroundBelow.safeDuringFall(route.world(), ctx.sensors(),
                    route.settings().integer("lava-anchor-margin")));
                if (unsafeChestplateExchange) return fail(FailureCode.REFUSED, "lava appeared during the chestplate exchange");
                ItemStack comparable = worn.copy();
                if (expected.isDamageableItem()) comparable.setDamageValue(expected.getDamageValue());
                if ((glider || !ctx.sensors().gliding()) && ItemStack.matches(comparable, expected)
                    && route.outputs().inventory().playerVersion() > version && route.outputs().inventory().confirmedChest(worn)) return Success.INSTANCE;
                return new Running("waiting for confirmed air equipment exchange");
            }
            if (equipment.wearable(worn) && route.outputs().inventory().confirmedChest(worn)) return Success.INSTANCE;
            if (!glider && (!cutAllowed(ctx.sensors()) || (!crossing && !ready.test(ctx.sensors())))) {
                return fail(FailureCode.REFUSED, refusal(ctx.sensors()));
            }
            if (!player.isCreative() && EnchantmentHelper.has(worn, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)) {
                return fail(FailureCode.REFUSED, "chest equipment cannot be exchanged");
            }
            int slot = route.world().findSlot(equipment::wearable);
            if (slot < 0) return fail(FailureCode.MISSING_ITEM, "no prepared wearable for the air exchange");
            route.outputs().slot(ctx.owner(), new SlotIntent(slot, true));
            if (ctx.sensors().selectedSlot() != slot || ctx.sensors().serverSlot() != slot || !route.outputs().slotSettled(slot)
                || ctx.sensors().usingItem()) return new Running("settling wearable before the air exchange");
            if (!glider) drop.begin(ctx.sensors());
            usedSlot = slot;
            expected = player.getInventory().getItem(slot).copy();
            HunterEquipmentWatch.clicked(route.runtime()::log, ctx.tick(), ctx.sensors(), route.world().client(), route.outputs().inventory(), by);
            route.outputs().inventory().observePlayer();
            version = route.outputs().inventory().playerVersion();
            EquipmentSwapLine.write(by, worn, expected);
            GliderSwap.swapSilently(InteractionHand.MAIN_HAND);
            return new Running("confirming the air equipment exchange");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
