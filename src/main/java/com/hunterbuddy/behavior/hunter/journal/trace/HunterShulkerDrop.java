package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.List;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

public final class HunterShulkerDrop {
    private static final int SEARCH_BLOCKS = 8;

    private HunterShulkerDrop() {}

    public static void note(HunterRoute route) {
        var shulker = route.regear().supply().shulker();
        BlockPos origin = shulker.pos();
        List<ItemEntity> nearby = route.world().client().world.getEntitiesByClass(ItemEntity.class, new Box(origin).expand(SEARCH_BLOCKS), entity -> true);
        route.runtime().log("PICKUP_SEARCH origin=" + origin.toShortString() + " items=" + nearby.size());
        for (ItemEntity entity : nearby) {
            ItemStack stack = entity.getStack();
            route.runtime().log("PICKUP_ITEM item=" + Registries.ITEM.getId(stack.getItem()) + " count=" + stack.getCount() + " filter=" + shulker.filter().test(stack)
                + " alive=" + entity.isAlive() + " contents=" + stack.getOrDefault(DataComponentTypes.CONTAINER, ContainerComponent.DEFAULT).streamNonEmpty().count());
        }
    }
}
