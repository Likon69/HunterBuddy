package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.phys.AABB;

public final class HunterShulkerDrop {
    private static final int SEARCH_BLOCKS = 8;

    private HunterShulkerDrop() {}

    public static void note(HunterRoute route) {
        var shulker = route.regear().supply().shulker();
        BlockPos origin = shulker.pos();
        List<ItemEntity> nearby = route.world().client().level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(SEARCH_BLOCKS), entity -> true);
        route.runtime().log("PICKUP_SEARCH origin=" + origin.toShortString() + " items=" + nearby.size());
        for (ItemEntity entity : nearby) {
            ItemStack stack = entity.getItem();
            route.runtime().log("PICKUP_ITEM item=" + BuiltInRegistries.ITEM.getKey(stack.getItem()) + " count=" + stack.getCount() + " filter=" + shulker.filter().test(stack)
                + " alive=" + entity.isAlive() + " contents=" + stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().count());
        }
    }
}
