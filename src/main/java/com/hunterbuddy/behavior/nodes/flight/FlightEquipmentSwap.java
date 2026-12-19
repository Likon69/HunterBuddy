package com.hunterbuddy.behavior.nodes.flight;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.inventory.EquipmentSwapLine;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.resource.SlotIntent;
import com.hunterbuddy.util.GliderSwap;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

public final class FlightEquipmentSwap extends Action {
    private final ItemStack expected;
    private final WorldReader world;
    private final Outputs outputs;
    private final String by;
    private long version;
    private boolean emitted;
    private boolean resumed;

    public FlightEquipmentSwap(ItemStack expected, WorldReader world, Outputs outputs, String by) {
        super("flight-chest-equipment-swap");
        this.expected = expected.copy();
        this.world = world;
        this.outputs = outputs;
        this.by = by;
        limit(100);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        emitted = false;
        resumed = false;
    }

    @Override
    protected void onResume(TickContext ctx, long ticks, long ms) {
        resumed = true;
        version = Math.max(-1, outputs.inventory().playerVersion() - 1);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        ItemStack worn = world.client().player.getItemBySlot(EquipmentSlot.CHEST);
        if (!emitted && ItemStack.matches(worn, expected)) return Success.INSTANCE;
        if (resumed && !worn.isEmpty()) {
            ItemStack comparable = worn.copy();
            if (expected.isDamageableItem()) comparable.setDamageValue(expected.getDamageValue());
            if (ItemStack.matches(comparable, expected) && outputs.inventory().confirmedChest(worn)) return Success.INSTANCE;
        }
        if (emitted) {
            if (worn.isEmpty()) return new Running("waiting for server chest contents");
            ItemStack comparable = worn.copy();
            if (expected.isDamageableItem()) comparable.setDamageValue(expected.getDamageValue());
            if (ItemStack.matches(comparable, expected) && worn.getDamageValue() >= expected.getDamageValue()
                && (resumed || worn.getDamageValue() <= expected.getDamageValue() + 4) && outputs.inventory().playerVersion() > version
                && outputs.inventory().confirmedChest(worn)) {
                ctx.checkpoint(ctx.owner());
                return Success.INSTANCE;
            }
            return new Running("waiting for actual server chest equipment");
        }
        if (expected.getCount() != 1) return fail(FailureCode.MISSING_ITEM, "single wearable item required; nothing may be dropped");
        if (!world.client().player.isCreative()
            && EnchantmentHelper.has(worn, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)) {
            return fail(FailureCode.MISSING_ITEM, "chest equipment cannot be exchanged because of Curse of Binding");
        }
        int slot = world.findSlot(stack -> ItemStack.matches(stack, expected));
        if (slot < 0) return fail(FailureCode.MISSING_ITEM, "identified wearable left the hotbar");
        outputs.slot(ctx.owner(), new SlotIntent(slot, true));
        if (ctx.sensors().selectedSlot() != slot || ctx.sensors().serverSlot() != slot || !outputs.slotSettled(slot)) {
            return new Running("settling wearable server slot");
        }
        if (ctx.sensors().usingItem()) return new Running("waiting for held-item use to finish");
        outputs.inventory().observePlayer();
        version = outputs.inventory().playerVersion();
        EquipmentSwapLine.write(by, worn, expected);
        GliderSwap.swapSilently(InteractionHand.MAIN_HAND);
        emitted = true;
        return new Running("confirming wearable use");
    }
}
