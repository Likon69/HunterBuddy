package com.hunterbuddy.behavior.hunter.journal.trace;

import java.util.function.Consumer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class HunterChestplateMissing {
    private HunterChestplateMissing() {}

    public static void note(LocalPlayer player, Consumer<String> log) {
        Inventory inventory = player.getInventory();
        StringBuilder held = new StringBuilder();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty()) held.append(slot).append(':').append(name(stack)).append('x').append(stack.getCount()).append(' ');
        }
        log.accept("CHESTPLATE_MISSING worn=" + name(player.getItemBySlot(EquipmentSlot.CHEST)) + " size=" + inventory.getContainerSize() + " held=" + held.toString().trim());
        HunterEquipmentWatch.regear(log);
    }

    private static String name(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }
}
