package com.hunterbuddy.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;

public final class ShulkerContents {
    private ShulkerContents() {
    }

    public static Map<Item, Integer> totals(ItemStack shulker) {
        Map<Item, Integer> totals = new LinkedHashMap<>();

        ItemContainerContents container = shulker.get(DataComponents.CONTAINER);
        if (container != null) {
            container.allItemsCopyStream().forEach(inner -> {
                if (!inner.isEmpty()) totals.merge(inner.getItem(), inner.getCount(), Integer::sum);
            });
            if (!totals.isEmpty()) return totals;
        }

        CustomData custom = shulker.get(DataComponents.CUSTOM_DATA);
        if (custom == null || custom.isEmpty()) return totals;

        CompoundTag root = custom.copyTag();
        CompoundTag blockEntity = root.getCompound("BlockEntityTag").orElse(null);
        if (blockEntity == null) return totals;
        ListTag items = blockEntity.getList("Items").orElse(null);
        if (items == null) return totals;

        for (int i = 0; i < items.size(); i++) {
            CompoundTag entry = items.getCompound(i).orElse(null);
            if (entry == null) continue;

            String id = entry.getStringOr("id", "");
            if (id.isEmpty()) continue;

            int count = 1;
            if (entry.contains("count")) count = entry.getIntOr("count", 1);
            else if (entry.contains("Count")) count = entry.getByteOr("Count", (byte) 1);

            Identifier identifier = Identifier.tryParse(id);
            if (identifier == null) continue;

            Item item = BuiltInRegistries.ITEM.getValue(identifier);
            if (item == Items.AIR) continue;

            totals.merge(item, count, Integer::sum);
        }
        return totals;
    }

    public static List<ItemStack> stacks(ItemStack shulker) {
        List<ItemStack> result = new ArrayList<>();

        ItemContainerContents container = shulker.get(DataComponents.CONTAINER);
        if (container != null) {
            container.allItemsCopyStream().forEach(inner -> {
                if (!inner.isEmpty()) result.add(inner.copy());
            });
            if (!result.isEmpty()) return result;
        }

        for (Map.Entry<Item, Integer> entry : totals(shulker).entrySet()) {
            Item item = entry.getKey();
            int max = Math.max(1, item.getDefaultMaxStackSize());
            int remaining = entry.getValue();
            while (remaining > 0) {
                int size = Math.min(max, remaining);
                result.add(new ItemStack(item, size));
                remaining -= size;
            }
        }
        return result;
    }
}
