package com.hunterbuddy.modules.sorter;

import com.hunterbuddy.util.ShulkerContents;
import com.hunterbuddy.modules.sorter.logic.CategoryRules;
import com.hunterbuddy.modules.sorter.logic.ShulkerClassifier;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

public final class SorterShulkers {
    private SorterShulkers() {
    }

    static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    public static ShulkerClassifier.Result classify(ItemStack stack, CategoryRules rules, double purity) {
        List<ShulkerClassifier.Slot> slots = new ArrayList<>();
        for (ItemStack inner : ShulkerContents.stacks(stack)) {
            slots.add(new ShulkerClassifier.Slot(itemId(inner), inner.getCount()));
        }
        return ShulkerClassifier.classify(slots, rules, purity);
    }
}
