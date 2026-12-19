package com.hunterbuddy.behavior.nodes.flight;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.inventory.EquipmentJournal;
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

public final class SwapArmor extends Action {
    private final boolean elytra;
    private final WorldReader world;
    private final Outputs outputs;
    private final EquipmentJournal journal;
    private final String by;
    private ItemStack expected;
    private boolean emitted;
    private long version;

    public SwapArmor(boolean elytra, WorldReader world, Outputs outputs, EquipmentJournal journal, String by) {
        super("swap-chest-equipment");
        this.elytra = elytra;
        this.world = world;
        this.outputs = outputs;
        this.journal = journal;
        this.by = by;
        limit(100);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        ItemStack worn = world.client().player.getItemBySlot(EquipmentSlot.CHEST);
        if (!emitted && matches(worn)) return Success.INSTANCE;
        if (emitted) {
            if (ItemStack.matches(expected, worn) && outputs.inventory().playerVersion() > version && outputs.inventory().confirmedChest(expected)) {
                journal.milestone(ctx, "armor equipped=" + (elytra ? "elytra" : "chestplate"));
                return Success.INSTANCE;
            }
            return new Running("waiting for server chest equipment");
        }
        if (EnchantmentHelper.has(worn, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)
            && !world.client().player.isCreative()) return fail(FailureCode.REFUSED, "chest equipment has Curse of Binding");
        int slot = world.findSlot(this::matches);
        if (slot < 0) return fail(FailureCode.MISSING_ITEM, "requested chest equipment absent from hotbar");
        outputs.slot(ctx.owner(), new SlotIntent(slot, true));
        if (ctx.sensors().selectedSlot() != slot || ctx.sensors().serverSlot() != slot || !outputs.slotSettled(slot)) return new Running("selecting chest equipment");
        expected = world.client().player.getInventory().getItem(slot).copy();
        if (expected.getCount() != 1) return fail(FailureCode.REFUSED, "equip a single armor item: stacked armor can drop the worn item");
        outputs.inventory().observePlayer();
        version = outputs.inventory().playerVersion();
        EquipmentSwapLine.write(by, worn, expected);
        GliderSwap.swapSilently(InteractionHand.MAIN_HAND);
        emitted = true;
        return new Running("confirming worn chest equipment");
    }

    private boolean matches(ItemStack stack) {
        return !stack.nextDamageWillBreak() && (elytra ? GliderSwap.isGlider(stack) : GliderSwap.isChestPiece(stack));
    }
}
