package com.hunterbuddy.hud.cards;

import java.util.List;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class PlayerCardsPreview {
    private PlayerCardsPreview() {
    }

    public static List<PlayerTrack> tracks(long now) {
        PlayerSkin skin = DefaultPlayerSkin.getDefaultSkin();
        return List.of(
            PlayerTrack.preview("Fit2Win", skin, now, 180.0, 12.0,
                Items.NETHERITE_HELMET.getDefaultInstance(), Items.ELYTRA.getDefaultInstance(),
                Items.NETHERITE_LEGGINGS.getDefaultInstance(), Items.NETHERITE_BOOTS.getDefaultInstance(),
                Items.NETHERITE_SWORD.getDefaultInstance(), Items.TOTEM_OF_UNDYING.getDefaultInstance()),
            PlayerTrack.preview("xX_Hunt3r", skin, now, 410.0, -6.0,
                ItemStack.EMPTY, Items.ELYTRA.getDefaultInstance(), ItemStack.EMPTY, ItemStack.EMPTY,
                Items.NETHERITE_PICKAXE.getDefaultInstance()));
    }
}
