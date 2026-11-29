package com.hunterbuddy.behavior.hunter.journal.trace;

import java.util.function.Consumer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

public final class HunterChestplateMissing {
    private HunterChestplateMissing() {}

    public static void note(ClientPlayerEntity player, Consumer<String> log) {
        PlayerInventory inventory = player.getInventory();
        StringBuilder held = new StringBuilder();
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (!stack.isEmpty()) held.append(slot).append(':').append(name(stack)).append('x').append(stack.getCount()).append(' ');
        }
        log.accept("CHESTPLATE_MISSING worn=" + name(player.getEquippedStack(EquipmentSlot.CHEST)) + " size=" + inventory.size() + " held=" + held.toString().trim());
        HunterEquipmentWatch.regear(log);
    }

    private static String name(ItemStack stack) {
        return Registries.ITEM.getId(stack.getItem()).getPath();
    }
}
