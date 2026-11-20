package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.farmer.FarmerProfile;
import com.hunterbuddy.util.Rockets;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.registry.tag.TagKey;
import com.hunterbuddy.behavior.mc.logistics.LogisticsInventory;
import com.hunterbuddy.behavior.mc.world.WorldReader;

public final class InventoryLayout {
    private final WorldReader world;
    private final List<Predicate<ItemStack>> plan;

    public InventoryLayout(WorldReader world) {
        this.world = world;
        plan = List.of();
    }

    public InventoryLayout(WorldReader world, FarmerProfile profile) {
        this.world = world;
        TagKey<Item> toolTag = switch (profile.tool()) {
            case "shovel" -> ItemTags.SHOVELS;
            case "axe" -> ItemTags.AXES;
            default -> ItemTags.PICKAXES;
        };
        plan = List.of(stack -> stack.isIn(toolTag) && LogisticsInventory.healthy(stack)
                && (!silkPickaxe(stack) || find(candidate -> candidate.isIn(toolTag) && !silkPickaxe(candidate) && LogisticsInventory.healthy(candidate), 0) < 0),
            stack -> silkPickaxe(stack) && LogisticsInventory.healthy(stack), stack -> stack.contains(DataComponentTypes.FOOD), Rockets::isPlain,
            stack -> stack.isOf(Items.ENDER_CHEST), stack -> stack.isOf(Items.COBBLESTONE) || stack.isOf(Items.COBBLED_DEEPSLATE)
                || stack.isOf(Items.NETHERRACK) || stack.isOf(Items.DIRT) || stack.isOf(Items.STONE) || stack.isOf(Items.OBSIDIAN) && world.count(Items.OBSIDIAN) > 25);
    }

    public static boolean silkPickaxe(ItemStack stack) {
        return !stack.isEmpty() && stack.isIn(ItemTags.PICKAXES) && !stack.willBreakNextUse()
            && stack.getOrDefault(DataComponentTypes.ENCHANTMENTS, ItemEnchantmentsComponent.DEFAULT)
                .getEnchantmentEntries().stream().anyMatch(entry -> entry.getKey().matchesKey(Enchantments.SILK_TOUCH) && entry.getIntValue() > 0);
    }

    public int find(Predicate<ItemStack> filter, int start) {
        for (int i = start; i < 36; i++) if (filter.test(stack(i))) return i;
        if (start <= 40 && filter.test(stack(40))) return 40;
        return -1;
    }

    public ItemStack stack(int index) { return world.client().player.getInventory().getStack(index); }
    public int freeSlot() {
        for (int i = 0; i < 36; i++) if (stack(i).isEmpty()) return i;
        return -1;
    }
    public int size() { return plan.size(); }
    public Predicate<ItemStack> filter(int slot) { return plan.get(slot); }
}
