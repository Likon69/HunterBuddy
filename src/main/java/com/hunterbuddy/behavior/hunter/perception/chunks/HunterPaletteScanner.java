package com.hunterbuddy.behavior.hunter.perception.chunks;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.level.chunk.HashMapPalette;
import net.minecraft.world.level.chunk.LinearPalette;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;

public final class HunterPaletteScanner {
    public <T> Result scan(PalettedContainer<T> container) {
        Palette<T> palette = container.data.palette();
        if (!(palette instanceof LinearPalette<?>) && !(palette instanceof HashMapPalette<?>)) return new Result(false, false, false);
        Map<T, Integer> indices = new HashMap<>();
        for (int index = 0; index < palette.getSize(); index++) {
            if (indices.put(palette.valueFor(index), index) != null) return new Result(true, false, true);
        }
        Set<Integer> used = new HashSet<>();
        boolean linear = palette instanceof LinearPalette<?>;
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            Integer index = indices.get(container.get(x, y, z));
            if (index == null) return new Result(false, false, false);
            if (used.add(index) && linear && index != used.size() - 1) return new Result(true, true, false);
            if (used.size() == indices.size()) return new Result(true, false, false);
        }
        return new Result(true, false, !linear && used.size() < indices.size());
    }

    public record Result(boolean readable, boolean nonLinear, boolean ghosts) {}
}
