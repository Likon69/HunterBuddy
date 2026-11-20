package com.hunterbuddy.behavior.farmer.mining;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.world.MineGeometry;
import java.util.Comparator;
import java.util.stream.Stream;
import net.minecraft.util.math.BlockPos;

public final class FindMineBreathingPoint extends Node {
    private final MineSiteContext mine;

    public FindMineBreathingPoint(MineSiteContext mine) {
        super("find-air-on-the-confirmed-mine-access");
        this.mine = mine;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (mine.facts() == null) return fail(FailureCode.NO_OPTION, "mine access not initialized");
        mine.access().chooseBreathingPoint(Stream.concat(mine.facts().stairs().stream(), mine.facts().gallery().stream())
            .map(BlockPos::fromLong).filter(point -> MineGeometry.standing(mine.world(), point)
                && mine.world().state(point.up()).isAir())
            .min(Comparator.comparingDouble(point -> point.getSquaredDistance(mine.world().feet()))).orElse(null));
        if (mine.access().breathingPoint() == null) return fail(FailureCode.NO_OPTION, "no air point on the carved access");
        return Success.INSTANCE;
    }
}
