package com.hunterbuddy.behavior.hunter;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.chunk.IdListPalette;
import net.minecraft.world.chunk.Palette;
import net.minecraft.world.chunk.PalettedContainer;

public final class HunterPaletteScanner {
    public <T> Result scan(PalettedContainer<T> container, int side) {
        Palette<T> palette = container.data.palette();
        if (palette instanceof IdListPalette<?>) return new Result(false, false, false);
        if (palette.getSize() == 1) return new Result(true, false, false);
        Map<T, Integer> indices = new HashMap<>();
        for (int index = 0; index < palette.getSize(); index++) indices.put(palette.get(index), index);
        Set<Integer> used = new HashSet<>();
        boolean nonLinear = false;
        for (int y = 0; y < side; y++) for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            Integer index = indices.get(container.get(x, y, z));
            if (index == null) return new Result(false, false, false);
            if (used.add(index) && index != used.size() - 1) nonLinear = true;
        }
        return new Result(true, nonLinear, used.size() < palette.getSize());
    }

    public record Result(boolean readable, boolean nonLinear, boolean ghosts) {
    }
}
