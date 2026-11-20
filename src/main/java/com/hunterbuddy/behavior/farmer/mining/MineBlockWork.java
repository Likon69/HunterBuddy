package com.hunterbuddy.behavior.farmer.mining;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

public final class MineBlockWork {
    private final Set<BlockPos> patch = new LinkedHashSet<>();
    private final Set<BlockPos> rejected = new HashSet<>();
    private final Set<BlockPos> surfaceColumns = new LinkedHashSet<>();
    private boolean surfaceInitialized;
    private BlockPos target;
    private MineDropReceipt receipt;

    public Set<BlockPos> blocks() { return Collections.unmodifiableSet(patch); }
    public boolean rejected(BlockPos point) { return rejected.contains(point); }
    public BlockPos target() { return target; }
    public MineDropReceipt receipt() { return receipt; }
    public void chooseTarget(BlockPos point) { target = point; }
    public void restoreReceipt(MineDropReceipt saved) { receipt = saved; }
    public boolean discoverBlock(BlockPos point) { return patch.add(point); }
    public void removeBlock(BlockPos point) { patch.remove(point); }
    public void discardBlocks(Predicate<BlockPos> invalid) { patch.removeIf(invalid); }
    public void clearBlocks() { patch.clear(); }
    public void rejectBlock(BlockPos point) { rejected.add(point); }
    public void clearRejections() { rejected.clear(); }

    public void collectSurfaceColumns(Collection<BlockPos> columns) {
        if (!surfaceInitialized) {
            columns.addAll(patch);
            surfaceInitialized = true;
        } else columns.addAll(surfaceColumns);
        surfaceColumns.clear();
    }

    public void retainSurfaceColumns(Collection<BlockPos> columns) { surfaceColumns.addAll(columns); }

    public void changedSurface(BlockPos point) {
        surfaceColumns.add(point);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) surfaceColumns.add(point.add(x, 0, z));
        }
    }
}
