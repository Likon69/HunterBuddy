package com.hunterbuddy.behavior.mc.inventory;

import com.mojang.serialization.JsonOps;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import com.hunterbuddy.behavior.mc.world.WorldReader;

public final class ShulkerSignature {
    private final String item;
    private final ItemContainerContents contents;
    private final String encoded;

    private ShulkerSignature(String item, ItemContainerContents contents, WorldReader world) {
        this.item = item;
        this.contents = ItemContainerContents.fromItems(contents.allItemsCopyStream().toList());
        com.google.gson.JsonObject data = new com.google.gson.JsonObject();
        data.addProperty("item", item);
        data.add("contents", ItemContainerContents.CODEC.encodeStart(world.client().level.registryAccess().createSerializationContext(JsonOps.INSTANCE), this.contents).getOrThrow());
        encoded = data.toString();
    }

    public static boolean isShulker(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof BlockItem block && block.getBlock() instanceof ShulkerBoxBlock;
    }

    public static ShulkerSignature of(ItemStack stack, WorldReader world) {
        if (!isShulker(stack)) throw new IllegalArgumentException("shulker required");
        return new ShulkerSignature(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY), world);
    }

    public static ShulkerSignature decode(String encoded, WorldReader world) {
        com.google.gson.JsonObject data = com.google.gson.JsonParser.parseString(encoded).getAsJsonObject();
        return new ShulkerSignature(data.get("item").getAsString(), ItemContainerContents.CODEC.parse(
            world.client().level.registryAccess().createSerializationContext(JsonOps.INSTANCE), data.get("contents")).getOrThrow(), world);
    }

    public List<ItemStack> contents() {
        net.minecraft.core.NonNullList<ItemStack> result = net.minecraft.core.NonNullList.withSize(27, ItemStack.EMPTY);
        contents.copyInto(result);
        return List.copyOf(result);
    }

    public ShulkerSignature withContents(List<ItemStack> stacks, WorldReader world) {
        if (stacks.size() != 27) throw new IllegalArgumentException("27 confirmed shulker slots required");
        return new ShulkerSignature(item, ItemContainerContents.fromItems(stacks), world);
    }

    public boolean matches(ItemStack stack) {
        return matchesItem(stack)
            && contents.equals(ItemContainerContents.fromItems(stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).allItemsCopyStream().toList()));
    }

    boolean matchesItem(ItemStack stack) {
        return isShulker(stack) && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(item);
    }

    public boolean empty() { return contents.nonEmptyItemCopyStream().findAny().isEmpty(); }
    public boolean same(ShulkerSignature other) { return item.equals(other.item) && contents.equals(other.contents); }
    public boolean matchesContents(List<ItemStack> stacks) { return stacks.size() == 27 && contents.equals(ItemContainerContents.fromItems(stacks)); }
    public boolean matchesBlock(net.minecraft.world.level.block.state.BlockState state) {
        return state.getBlock() instanceof ShulkerBoxBlock && BuiltInRegistries.ITEM.getKey(state.getBlock().asItem()).toString().equals(item);
    }
    public String encoded() { return encoded; }
}
