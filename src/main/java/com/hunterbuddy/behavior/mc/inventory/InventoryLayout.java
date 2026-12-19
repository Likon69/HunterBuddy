package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.util.Rockets;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import com.hunterbuddy.behavior.mc.world.WorldReader;

public final class InventoryLayout {
    private final WorldReader world;
    private final List<Predicate<ItemStack>> plan;

    public InventoryLayout(WorldReader world) {
        this.world = world;
        plan = List.of();
    }

    public InventoryLayout(WorldReader world, TagKey<Item> toolTag) {
        this.world = world;
        plan = List.of(stack -> stack.is(toolTag) && ItemEquipmentRules.healthy(stack)
                && (!silkPickaxe(stack) || find(candidate -> candidate.is(toolTag) && !silkPickaxe(candidate) && ItemEquipmentRules.healthy(candidate), 0) < 0),
            stack -> silkPickaxe(stack) && ItemEquipmentRules.healthy(stack), stack -> stack.has(DataComponents.FOOD), Rockets::isPlain,
            stack -> stack.is(Items.ENDER_CHEST), stack -> stack.is(Items.COBBLESTONE) || stack.is(Items.COBBLED_DEEPSLATE)
                || stack.is(Items.NETHERRACK) || stack.is(Items.DIRT) || stack.is(Items.STONE) || stack.is(Items.OBSIDIAN) && world.count(Items.OBSIDIAN) > 25);
    }

    public static boolean silkPickaxe(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ItemTags.PICKAXES) && !stack.nextDamageWillBreak()
            && stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY)
                .entrySet().stream().anyMatch(entry -> entry.getKey().is(Enchantments.SILK_TOUCH) && entry.getIntValue() > 0);
    }

    public int find(Predicate<ItemStack> filter, int start) {
        for (int i = start; i < 36; i++) if (filter.test(stack(i))) return i;
        if (start <= 40 && filter.test(stack(40))) return 40;
        return -1;
    }

    public ItemStack stack(int index) { return world.client().player.getInventory().getItem(index); }
    public int freeSlot() {
        for (int i = 0; i < 36; i++) if (stack(i).isEmpty()) return i;
        return -1;
    }
    public int size() { return plan.size(); }
    public Predicate<ItemStack> filter(int slot) { return plan.get(slot); }
}
