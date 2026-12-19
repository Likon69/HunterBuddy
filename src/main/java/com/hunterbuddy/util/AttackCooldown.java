package com.hunterbuddy.util;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.item.ItemStack;

public final class AttackCooldown {
    private AttackCooldown() {}

    public static float ticks(AttributeInstance current, ItemStack held, ItemStack weapon) {
        AttributeInstance speed = new AttributeInstance(current.getAttribute(), instance -> {});
        speed.replaceFrom(current);
        held.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.equals(current.getAttribute())) speed.removeModifier(modifier.id());
        });
        weapon.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.equals(current.getAttribute())) {
                speed.removeModifier(modifier.id());
                speed.addTransientModifier(modifier);
            }
        });
        return ticks(speed.getValue());
    }

    static float ticks(double speed) {
        return (float) (20.0 / speed);
    }

    public static float progress(int ticks, float baseTime, float cooldown) {
        return Mth.clamp((ticks + baseTime) / cooldown, 0.0f, 1.0f);
    }
}
