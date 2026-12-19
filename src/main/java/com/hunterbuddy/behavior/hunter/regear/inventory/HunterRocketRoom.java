package com.hunterbuddy.behavior.hunter.regear.inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.world.item.ItemStack;

final class HunterRocketRoom {
    private HunterRocketRoom() {}

    static List<HunterSupplyTake> plan(int missing, List<ItemStack> contents, List<ItemStack> carried, int reserve, Consumer<String> log) {
        int free = Math.max(0, (int) carried.stream().filter(ItemStack::isEmpty).count() - reserve);
        int mergeRoom = carried.stream().filter(HunterSupplyKind.ROCKETS.filter).mapToInt(stack -> stack.getMaxStackSize() - stack.getCount()).sum();
        List<HunterSupplyTake> takes = new ArrayList<>();
        int remaining = missing;
        for (int slot = 0; slot < contents.size() && remaining > 0; slot++) {
            ItemStack stack = contents.get(slot);
            if (!HunterSupplyKind.ROCKETS.filter.test(stack)) continue;
            int wanted = Math.min(stack.getCount(), remaining);
            int count = wanted <= mergeRoom ? wanted : free > 0 ? wanted : mergeRoom;
            log.accept("REGEAR_ROCKET_ROOM pile=" + slot + " wanted=" + wanted + " mergeRoom=" + mergeRoom + " freeAboveReserve=" + free
                + " take=" + count);
            if (count <= 0) break;
            takes.add(new HunterSupplyTake(HunterSupplyKind.ROCKETS, slot, stack.copy(), count));
            remaining -= count;
            if (count <= mergeRoom) {
                mergeRoom -= count;
            } else {
                free--;
                mergeRoom = stack.getMaxStackSize() - (count - mergeRoom);
            }
            if (count < wanted) break;
        }
        return takes;
    }
}
