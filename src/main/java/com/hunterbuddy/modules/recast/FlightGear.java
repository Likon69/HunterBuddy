package com.hunterbuddy.modules.recast;

import com.hunterbuddy.util.GliderSwap;
import com.hunterbuddy.util.Rockets;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

public final class FlightGear {
    private FlightGear() {
    }

    public static boolean hasElytra(LocalPlayer player) {
        return player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA) || GliderSwap.hasGlider(player);
    }

    public static boolean hasRockets() {
        return InvUtils.find(Rockets::isPlain).found();
    }

    public static boolean isNether(Level world) {
        return world != null && world.dimension() == Level.NETHER;
    }
}
