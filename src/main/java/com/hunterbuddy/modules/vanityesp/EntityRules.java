package com.hunterbuddy.modules.vanityesp;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.phys.Vec3;

final class EntityRules {
    private static final double MAP_FRAME_EXPAND_XY = 0.12;
    private static final double MAP_FRAME_EXPAND_Z = 0.01;
    private static final double FRAME_TRACER_HEIGHT = 0.5;
    private static final double ENDERMAN_TRACER_HEIGHT = 1.0;
    private static final double ORB_TRACER_HEIGHT = 0.2;

    private EntityRules() {
    }

    static EntityRule mapFrames() {
        return new EntityRule(entity -> holdsItem(entity, Items.FILLED_MAP),
            entity -> entity.getBoundingBox().inflate(MAP_FRAME_EXPAND_XY, MAP_FRAME_EXPAND_XY, MAP_FRAME_EXPAND_Z),
            entity -> entity.getBoundingBox().inflate(MAP_FRAME_EXPAND_XY, MAP_FRAME_EXPAND_XY, MAP_FRAME_EXPAND_Z).getCenter());
    }

    static EntityRule shulkerFrames() {
        return new EntityRule(EntityRules::holdsShulkerBox, Entity::getBoundingBox, entity -> above(entity, FRAME_TRACER_HEIGHT));
    }

    static EntityRule endermenHoldingBlocks() {
        return new EntityRule(entity -> entity instanceof Enderman enderman && enderman.getCarriedBlock() != null,
            Entity::getBoundingBox, entity -> above(entity, ENDERMAN_TRACER_HEIGHT));
    }

    static EntityRule experienceOrbs() {
        return new EntityRule(entity -> entity instanceof ExperienceOrb, Entity::getBoundingBox,
            entity -> above(entity, ORB_TRACER_HEIGHT));
    }

    private static boolean holdsItem(Entity entity, Item item) {
        return entity instanceof ItemFrame frame && frame.getItem().is(item);
    }

    private static boolean holdsShulkerBox(Entity entity) {
        if (!(entity instanceof ItemFrame frame)) return false;
        ItemStack held = frame.getItem();
        return Block.byItem(held.getItem()) instanceof ShulkerBoxBlock;
    }

    private static Vec3 above(Entity entity, double height) {
        return entity.position().add(0.0, height, 0.0);
    }
}
