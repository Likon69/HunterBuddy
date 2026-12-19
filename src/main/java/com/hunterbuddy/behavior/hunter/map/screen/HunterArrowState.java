package com.hunterbuddy.behavior.hunter.map.screen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.storage.ValueOutput;

public final class HunterArrowState implements ValueOutput {
    private boolean inGround;

    public static boolean read(AbstractArrow arrow) {
        HunterArrowState view = new HunterArrowState();
        arrow.saveWithoutId(view);
        return view.inGround;
    }

    @Override public void putBoolean(String key, boolean value) { if (key.equals("inGround")) inGround = value; }
    @Override public <T> void store(String key, Codec<T> codec, T value) {}
    @Override public <T> void storeNullable(String key, Codec<T> codec, T value) {}
    @Override public <T> void store(MapCodec<T> codec, T value) {}
    @Override public void putByte(String key, byte value) {}
    @Override public void putShort(String key, short value) {}
    @Override public void putInt(String key, int value) {}
    @Override public void putLong(String key, long value) {}
    @Override public void putFloat(String key, float value) {}
    @Override public void putDouble(String key, double value) {}
    @Override public void putString(String key, String value) {}
    @Override public void putIntArray(String key, int[] value) {}
    @Override public ValueOutput child(String key) { return new HunterArrowState(); }
    @Override public void discard(String key) {}
    @Override public boolean isEmpty() { return true; }
    @Override public ValueOutputList childrenList(String key) {
        return new ValueOutputList() {
            @Override public ValueOutput addChild() { return new HunterArrowState(); }
            @Override public void discardLast() {}
            @Override public boolean isEmpty() { return true; }
        };
    }
    @Override public <T> TypedOutputList<T> list(String key, Codec<T> codec) {
        return new TypedOutputList<>() {
            @Override public void add(T value) {}
            @Override public boolean isEmpty() { return true; }
        };
    }
}
