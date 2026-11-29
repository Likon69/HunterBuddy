package com.hunterbuddy.behavior.hunter.crossing.approach;

import java.util.function.BooleanSupplier;
import net.minecraft.util.math.BlockPos;

public final class HunterPlatformWalk {
    private final BooleanSupplier airPlatform;
    private BlockPos cell;
    private long baseline;

    public HunterPlatformWalk(BooleanSupplier airPlatform) { this.airPlatform = airPlatform; }

    public boolean allowed(BlockPos support, long setbacks) {
        return support != null && !airPlatform.getAsBoolean() && !rolledBack(support, setbacks);
    }

    public boolean rolledBack(BlockPos support, long setbacks) {
        if (support == null) return false;
        if (!support.equals(cell)) {
            cell = support;
            baseline = setbacks;
        }
        return setbacks != baseline;
    }

    public boolean airPlatform() { return airPlatform.getAsBoolean(); }

    public long setbacksSince(long setbacks) { return setbacks - baseline; }
}
