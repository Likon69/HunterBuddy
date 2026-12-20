package com.hunterbuddy.util;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;

public final class HandSwing {
    private HandSwing() {}

    public static void attack(LivingEntity player, InteractionHand hand) {
        player.swing(hand, player.getItemInHand(hand).getAttackAnimation(), false);
    }

    public static void interact(LivingEntity player, InteractionHand hand) {
        player.swing(hand, player.getItemInHand(hand).getInteractAnimation(), false);
    }
}
