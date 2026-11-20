package com.hunterbuddy.behavior.hunter.map.screen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.storage.WriteView;

public final class HunterArrowState implements WriteView {
    private boolean inGround;

    public static boolean read(PersistentProjectileEntity arrow) {
        HunterArrowState view = new HunterArrowState();
        arrow.writeData(view);
        return view.inGround;
    }

    @Override public void putBoolean(String key, boolean value) { if (key.equals("inGround")) inGround = value; }
    @Override public <T> void put(String key, Codec<T> codec, T value) {}
    @Override public <T> void putNullable(String key, Codec<T> codec, T value) {}
    @Override public <T> void put(MapCodec<T> codec, T value) {}
    @Override public void putByte(String key, byte value) {}
    @Override public void putShort(String key, short value) {}
    @Override public void putInt(String key, int value) {}
    @Override public void putLong(String key, long value) {}
    @Override public void putFloat(String key, float value) {}
    @Override public void putDouble(String key, double value) {}
    @Override public void putString(String key, String value) {}
    @Override public void putIntArray(String key, int[] value) {}
    @Override public WriteView get(String key) { return new HunterArrowState(); }
    @Override public void remove(String key) {}
    @Override public boolean isEmpty() { return true; }
    @Override public ListView getList(String key) {
        return new ListView() {
            @Override public WriteView add() { return new HunterArrowState(); }
            @Override public void removeLast() {}
            @Override public boolean isEmpty() { return true; }
        };
    }
    @Override public <T> ListAppender<T> getListAppender(String key, Codec<T> codec) {
        return new ListAppender<>() {
            @Override public void add(T value) {}
            @Override public boolean isEmpty() { return true; }
        };
    }
}
