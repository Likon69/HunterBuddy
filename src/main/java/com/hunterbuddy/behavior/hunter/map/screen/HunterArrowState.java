package com.hunterbuddy.behavior.hunter.map.screen;

import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.nbt.NbtCompound;

public final class HunterArrowState {
    private HunterArrowState() {}

    public static boolean read(PersistentProjectileEntity arrow) {
        NbtCompound data = new NbtCompound();
        arrow.writeCustomDataToNbt(data);
        return data.getBoolean("inGround");
    }
}
