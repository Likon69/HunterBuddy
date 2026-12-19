package com.hunterbuddy.behavior.farmer.logistics;

import com.google.gson.JsonParser;
import com.hunterbuddy.behavior.farmer.profile.FarmerProfile;
import com.hunterbuddy.util.GliderSwap;
import com.hunterbuddy.util.Rockets;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.equipment.Equippable;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.mc.inventory.ItemEquipmentRules;
import com.hunterbuddy.behavior.mc.inventory.ShulkerSignature;
import com.hunterbuddy.behavior.mc.world.WorldReader;

public final class LogisticsInventory {
    private LogisticsInventory() {}

    public static boolean wornTool(ItemStack stack) {
        return ItemEquipmentRules.anyTool(stack) && !stack.is(ItemTags.SWORDS) && ItemEquipmentRules.remaining(stack) <= ItemEquipmentRules.TOOL_WEAR_THRESHOLD;
    }

    public static TagKey<Item> toolTag(FarmerProfile profile) {
        return switch (profile.tool()) {
            case "shovel" -> ItemTags.SHOVELS;
            case "axe" -> ItemTags.AXES;
            default -> ItemTags.PICKAXES;
        };
    }

    public static boolean tool(ItemStack stack, FarmerProfile profile) {
        return stack.is(switch (profile.tool()) {
            case "shovel" -> ItemTags.SHOVELS;
            case "axe" -> ItemTags.AXES;
            default -> ItemTags.PICKAXES;
        });
    }

    public static boolean shelterBlock(ItemStack stack) {
        return stack.is(Items.COBBLESTONE) || stack.is(Items.COBBLED_DEEPSLATE)
            || stack.is(Items.NETHERRACK) || stack.is(Items.DIRT) || stack.is(Items.STONE);
    }

    public static boolean protection(ItemStack stack) {
        return stack.is(Items.OBSIDIAN) || stack.is(Items.COBBLESTONE) || stack.is(Items.COBBLED_DEEPSLATE) ||
            stack.is(Items.NETHERRACK) || stack.is(Items.DIRT) || stack.is(Items.STONE);
    }

    public static EquipmentSlot armorSlot(ItemStack stack) {
        Equippable component = stack.get(DataComponents.EQUIPPABLE);
        if (component == null) return null;
        return switch (component.slot()) {
            case HEAD, CHEST, LEGS, FEET -> component.slot();
            default -> null;
        };
    }

    public static boolean equipment(ItemStack stack) {
        return ItemEquipmentRules.anyTool(stack) || stack.has(DataComponents.FOOD) || Rockets.isPlain(stack) || armorSlot(stack) != null
            || GliderSwap.isGlider(stack) || protection(stack) || stack.is(Items.ENDER_CHEST) || ShulkerSignature.isShulker(stack);
    }

    public static Predicate<ItemStack> accepted(FarmerProfile profile) {
        return stack -> !stack.isEmpty() && profile.acceptedItems().contains(stack.getItem());
    }

    public static Predicate<ItemStack> miscellaneous(FarmerProfile profile) {
        return stack -> !stack.isEmpty() && !accepted(profile).test(stack) && !equipment(stack);
    }

    public static int profileTools(WorldReader world, FarmerProfile profile) {
        int count = world.countMatching(stack -> tool(stack, profile) && ItemEquipmentRules.healthy(stack));
        if (!profile.tool().equals("shovel") && !profile.tool().equals("axe") && world.countMatching(stack ->
            InventoryLayout.silkPickaxe(stack) && ItemEquipmentRules.healthy(stack)) > 0) count--;
        return count;
    }

    public static boolean pure(ShulkerSignature signature, FarmerProfile profile) {
        return signature.contents().stream().filter(stack -> !stack.isEmpty()).allMatch(accepted(profile));
    }

    public static boolean full(ShulkerSignature signature, FarmerProfile profile) {
        return pure(signature, profile) && signature.contents().stream().allMatch(stack -> !stack.isEmpty() && stack.getCount() ==
            stack.getMaxStackSize());
    }

    public static boolean reserve(ShulkerSignature signature) {
        List<ItemStack> contents = signature.contents().stream().filter(stack -> !stack.isEmpty()).toList();
        return !contents.isEmpty() && contents.stream().allMatch(stack -> ItemEquipmentRules.anyTool(stack) || stack.has(DataComponents.FOOD) ||
            armorSlot(stack) != null || GliderSwap.isGlider(stack));
    }

    public static List<ItemStack> player(WorldReader world) {
        List<ItemStack> stacks = new ArrayList<>();
        for (int i = 0; i < 36; i++) stacks.add(world.client().player.getInventory().getItem(i).copy());
        return stacks;
    }

    public static String encode(List<ItemStack> stacks, WorldReader world) {
        return ItemContainerContents.CODEC.encodeStart(world.client().level.registryAccess().createSerializationContext(JsonOps.INSTANCE),
            ItemContainerContents.fromItems(stacks)).getOrThrow().toString();
    }

    public static List<ItemStack> decode(String encoded, int size, WorldReader world) {
        ItemContainerContents component =
            ItemContainerContents.CODEC.parse(world.client().level.registryAccess().createSerializationContext(JsonOps.INSTANCE),
            JsonParser.parseString(encoded)).getOrThrow();
        NonNullList<ItemStack> contents = NonNullList.withSize(size, ItemStack.EMPTY);
        component.copyInto(contents);
        return List.copyOf(contents);
    }

    public static boolean playerUnchanged(List<ItemStack> before, List<ItemStack> after) {
        return playerConserved(before, after, ItemStack.EMPTY, 0);
    }

    private static boolean playerConserved(List<ItemStack> before, List<ItemStack> after, ItemStack transferred, int change) {
        List<ItemStack> previous = before.stream().map(LogisticsInventory::undamaged).toList();
        List<ItemStack> next = after.stream().map(LogisticsInventory::undamaged).toList();
        ItemStack moved = undamaged(transferred);
        List<ItemStack> kinds = new ArrayList<>();
        for (List<ItemStack> stacks : List.of(previous, next)) for (ItemStack stack : stacks)
            if (!stack.isEmpty() && kinds.stream().noneMatch(kind -> ItemStack.isSameItemSameComponents(kind, stack))) kinds.add(stack);
        if (!moved.isEmpty() && kinds.stream().noneMatch(kind -> ItemStack.isSameItemSameComponents(kind, moved))) kinds.add(moved);
        for (ItemStack kind : kinds) {
            int expected = ItemStack.isSameItemSameComponents(kind, moved) ? change : 0;
            int actual = count(next, kind) - count(previous, kind);
            if (kind.has(DataComponents.FOOD) ? actual > expected : actual != expected) return false;
        }
        return true;
    }

    private static ItemStack undamaged(ItemStack stack) {
        if (!stack.isDamageableItem() || stack.getDamageValue() == 0) return stack;
        ItemStack repaired = stack.copy();
        repaired.setDamageValue(0);
        return repaired;
    }

    private static int count(List<ItemStack> stacks, ItemStack kind) {
        return stacks.stream().filter(stack -> ItemStack.isSameItemSameComponents(stack, kind)).mapToInt(ItemStack::getCount).sum();
    }

    public static boolean equal(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return true;
    }

    public static boolean authorizedTransfer(List<ItemStack> beforePlayer, List<ItemStack> beforeContainer, List<ItemStack> player,
        List<ItemStack> container, ItemStack expected, boolean deposit) {
        if (beforeContainer.size() != container.size()) return false;
        for (int i = 0; i < beforeContainer.size(); i++) {
            ItemStack old = beforeContainer.get(i);
            ItemStack next = container.get(i);
            if (!ItemStack.matches(old, next) && (!old.isEmpty() && !ItemStack.isSameItemSameComponents(old, expected)
                || !next.isEmpty() && !ItemStack.isSameItemSameComponents(next, expected))) return false;
        }
        int moved = count(container, expected) - count(beforeContainer, expected);
        if (!deposit) moved = -moved;
        return moved > 0 && moved <= expected.getCount()
            && playerConserved(beforePlayer, player, expected, deposit ? -moved : moved);
    }

    public static List<String> missing(WorldReader world, FarmerProfile profile, List<ItemStack> reserve) {
        List<String> missing = new ArrayList<>();
        if (profileTools(world, profile) == 0 && reserve.stream().noneMatch(stack -> tool(stack, profile) && ItemEquipmentRules.healthy(stack)))
            missing.add("tool " + profile.tool());
        if (world.countMatching(stack -> InventoryLayout.silkPickaxe(stack) && ItemEquipmentRules.healthy(stack)) == 0 && reserve.stream().noneMatch(stack
            -> InventoryLayout.silkPickaxe(stack) && ItemEquipmentRules.healthy(stack))) missing.add("Silk Touch pickaxe");
        if (world.countMatching(stack -> stack.has(DataComponents.FOOD)) < 16 && reserve.stream().noneMatch(stack ->
            stack.has(DataComponents.FOOD))) missing.add("food");
        if (world.countMatching(GliderSwap::isGlider) > 0 && world.countMatching(stack -> GliderSwap.isGlider(stack) && ItemEquipmentRules.healthy(stack)) == 0
            && reserve.stream().noneMatch(stack -> GliderSwap.isGlider(stack) && ItemEquipmentRules.healthy(stack))) missing.add("replacement elytra");
        return List.copyOf(missing);
    }

    public static boolean needsRegear(WorldReader world, FarmerProfile profile) {
        if (profileTools(world, profile) == 0 || world.countMatching(stack -> InventoryLayout.silkPickaxe(stack) && ItemEquipmentRules.healthy(stack)) == 0
            || world.countMatching(stack -> stack.has(DataComponents.FOOD)) < 16) return true;
        if (world.countMatching(LogisticsInventory::wornTool) > 0) return true;
        return world.countMatching(GliderSwap::isGlider) > 0
            && world.countMatching(stack -> GliderSwap.isGlider(stack) && ItemEquipmentRules.healthy(stack)) == 0;
    }
}
