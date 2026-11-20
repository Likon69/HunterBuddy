package com.hunterbuddy.behavior.hunter.perception.entities;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.ItemTags;

public final class HunterMobView {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
        EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private final HunterEndermanWatch watch;

    public HunterMobView(HunterEndermanWatch watch) { this.watch = watch; }

    public HunterMobFacts facts(LivingEntity entity, long now) {
        return new HunterMobFacts(Registries.ENTITY_TYPE.getId(entity.getType()).getPath(), traits(entity), items(entity), carry(entity, now));
    }

    private HunterMobTraits traits(LivingEntity entity) {
        return new HunterMobTraits(entity instanceof Monster, entity instanceof MobEntity, tamed(entity), entity.hasCustomName());
    }

    private boolean tamed(LivingEntity entity) {
        return entity instanceof TameableEntity pet && pet.isTamed() || entity instanceof AbstractHorseEntity horse && horse.isTame();
    }

    private List<HunterItemFacts> items(LivingEntity entity) {
        List<HunterItemFacts> items = new ArrayList<>();
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = entity.getEquippedStack(slot);
            if (!stack.isEmpty()) items.add(new HunterItemFacts(Registries.ITEM.getId(stack.getItem()).getPath(),
                stack.isIn(ItemTags.PIGLIN_LOVED), stack.isIn(ItemTags.PIGLIN_FOOD), stack.hasEnchantments()));
        }
        return items;
    }

    private HunterCarry carry(LivingEntity entity, long now) {
        if (!(entity instanceof EndermanEntity enderman)) return HunterCarry.none();
        HunterSighting sighting = new HunterSighting(entity.getUuid(), entity.getX(), entity.getZ(), now);
        BlockState state = enderman.getCarriedBlock();
        if (state == null) {
            watch.seenEmptyHanded(sighting);
            return HunterCarry.none();
        }
        return new HunterCarry(new HunterBlockFacts(Registries.BLOCK.getId(state.getBlock()).getPath(), state.isIn(BlockTags.ENDERMAN_HOLDABLE)),
            watch.seenCarrying(sighting));
    }
}
