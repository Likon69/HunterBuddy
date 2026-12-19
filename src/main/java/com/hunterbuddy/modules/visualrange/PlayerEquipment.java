package com.hunterbuddy.modules.visualrange;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class PlayerEquipment {
    private static final String NETHERITE_PREFIX = "netherite_";
    private static final String SEPARATOR = ", ";

    private PlayerEquipment() {
    }

    public static String describe(Player player) {
        List<String> parts = new ArrayList<>();
        for (EquipmentSlot slot : armorSlots()) addName(parts, player.getItemBySlot(slot), "");
        addName(parts, player.getItemInHand(InteractionHand.MAIN_HAND), " (hand)");
        addName(parts, player.getItemInHand(InteractionHand.OFF_HAND), " (off)");
        return String.join(SEPARATOR, parts);
    }

    public static String tags(Player player) {
        List<ItemStack> worn = worn(player);
        List<String> tags = new ArrayList<>();
        if (worn.stream().anyMatch(PlayerEquipment::isNetherite)) tags.add("netherite");
        if (player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) tags.add("elytra");
        if (worn.stream().anyMatch(stack -> stack.is(Items.TOTEM_OF_UNDYING))) tags.add("totem");
        return String.join(SEPARATOR, tags);
    }

    private static List<EquipmentSlot> armorSlots() {
        return List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    }

    private static List<ItemStack> worn(Player player) {
        List<ItemStack> stacks = new ArrayList<>();
        for (EquipmentSlot slot : armorSlots()) stacks.add(player.getItemBySlot(slot));
        stacks.add(player.getItemInHand(InteractionHand.MAIN_HAND));
        stacks.add(player.getItemInHand(InteractionHand.OFF_HAND));
        return stacks;
    }

    private static boolean isNetherite(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().startsWith(NETHERITE_PREFIX);
    }

    private static void addName(List<String> parts, ItemStack stack, String suffix) {
        if (!stack.isEmpty()) parts.add(stack.getHoverName().getString() + suffix);
    }
}
