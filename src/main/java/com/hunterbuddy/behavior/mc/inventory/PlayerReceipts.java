package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class PlayerReceipts {
    private final WorldReader world;
    private final ItemStack[] playerReceipts = new ItemStack[41];
    private long playerVersion;

    PlayerReceipts(WorldReader world) {
        this.world = world;
    }

    void clear() {
        java.util.Arrays.fill(playerReceipts, null);
    }

    void observePlayer() {
        if (!world.available()) return;
        for (int i = 0; i < playerReceipts.length; i++) playerReceipts[i] = world.client().player.getInventory().getItem(i).copy();
    }

    long playerVersion() { return playerVersion; }

    int confirmedCount(Predicate<ItemStack> filter) {
        int count = 0;
        for (int i = 0; i < 36; i++) if (playerReceipts[i] != null && filter.test(playerReceipts[i])) count += playerReceipts[i].getCount();
        return count;
    }

    boolean confirmedChest(ItemStack stack) {
        return playerReceipts[38] != null && ItemStack.matches(stack, playerReceipts[38]);
    }

    int confirmedTotal(Predicate<ItemStack> filter) {
        int count = 0;
        for (ItemStack stack : playerReceipts) {
            if (stack != null && filter.test(stack)) count += stack.getCount();
        }
        return count;
    }

    void observePlayer(int index, ItemStack stack) {
        if (index < 0 || index >= playerReceipts.length) return;
        playerReceipts[index] = stack.copy();
        playerVersion++;
    }

    void observeSlot(int syncId, int index, ItemStack stack) {
        if (!world.available()) return;
        AbstractContainerMenu current = world.client().player.containerMenu;
        if (current.containerId != syncId || index < 0 || index >= current.slots.size()) return;
        Slot slot = current.slots.get(index);
        if (slot.container == world.client().player.getInventory()) observePlayer(slot.getContainerSlot(), stack);
    }

    void observeContents(int syncId, List<ItemStack> contents) {
        for (int i = 0; i < contents.size(); i++) observeSlot(syncId, i, contents.get(i));
    }
}
