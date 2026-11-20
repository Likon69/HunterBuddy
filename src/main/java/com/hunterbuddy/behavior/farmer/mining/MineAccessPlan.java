package com.hunterbuddy.behavior.farmer.mining;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import java.util.ArrayDeque;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class MineAccessPlan {
    private final ArrayDeque<BlockPos> steps = new ArrayDeque<>();
    private final ArrayDeque<BlockPos> returnSteps = new ArrayDeque<>();
    private BlockPos stand;
    private BlockPos nextFeet;
    private boolean breathing;
    private BlockPos breathingPoint;

    public BlockPos stand() { return stand; }
    public BlockPos nextFeet() { return nextFeet; }
    public BlockPos breathingPoint() { return breathingPoint; }
    public boolean staircasePending() { return !steps.isEmpty(); }
    public boolean returnPending() { return !returnSteps.isEmpty(); }
    public BlockPos nextReturnStep() { return returnSteps.getFirst(); }
    public void standAt(BlockPos point) { stand = point; }
    public void chooseBreathingPoint(BlockPos point) { breathingPoint = point; }

    public void chooseGalleryStep(BlockPos start, BlockPos next) {
        stand = start;
        nextFeet = next;
    }

    public void chooseStairStep(Supplier<BlockPos> previous) {
        nextFeet = steps.getFirst();
        stand = previous.get();
    }

    public void planStaircase(Supplier<List<BlockPos>> plan) {
        steps.clear();
        steps.addAll(plan.get());
    }

    public void confirmStairStep() { steps.removeFirst(); }
    public void clearReturn() { returnSteps.clear(); }
    public void addReturnStep(BlockPos point) { returnSteps.add(point); }
    public BlockPos confirmReturnStep() { return returnSteps.removeFirst(); }

    public boolean needsBreath(Sensors sensors) {
        if (sensors.submerged() && sensors.air() < 200) breathing = true;
        if (sensors.air() >= 280) breathing = false;
        return breathing;
    }
}
