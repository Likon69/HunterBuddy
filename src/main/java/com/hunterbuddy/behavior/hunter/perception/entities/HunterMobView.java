package com.hunterbuddy.behavior.hunter.perception.entities;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public final class HunterMobView {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
        EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private final HunterEndermanWatch watch;

    public HunterMobView(HunterEndermanWatch watch) { this.watch = watch; }

    public HunterMobFacts facts(LivingEntity entity, long now) {
        return new HunterMobFacts(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath(), traits(entity), items(entity), carry(entity, now));
    }

    private HunterMobTraits traits(LivingEntity entity) {
        return new HunterMobTraits(entity instanceof Enemy, entity instanceof Mob, tamed(entity), entity.hasCustomName());
    }

    private boolean tamed(LivingEntity entity) {
        return entity instanceof TamableAnimal pet && pet.isTame() || entity instanceof AbstractHorse horse && horse.isTamed();
    }

    private List<HunterItemFacts> items(LivingEntity entity) {
        List<HunterItemFacts> items = new ArrayList<>();
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!stack.isEmpty()) items.add(new HunterItemFacts(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(),
                stack.is(ItemTags.PIGLIN_LOVED), stack.is(ItemTags.PIGLIN_FOOD), stack.isEnchanted()));
        }
        return items;
    }

    private HunterCarry carry(LivingEntity entity, long now) {
        if (!(entity instanceof EnderMan enderman)) return HunterCarry.none();
        HunterSighting sighting = new HunterSighting(entity.getUUID(), entity.getX(), entity.getZ(), now);
        BlockState state = enderman.getCarriedBlock();
        if (state == null) {
            watch.seenEmptyHanded(sighting);
            return HunterCarry.none();
        }
        return new HunterCarry(new HunterBlockFacts(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath(), state.is(BlockTags.ENDERMAN_HOLDABLE)),
            watch.seenCarrying(sighting));
    }
}
