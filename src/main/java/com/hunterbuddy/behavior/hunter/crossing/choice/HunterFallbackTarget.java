package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterWindow;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class HunterFallbackTarget {
    public Result resolve(HunterDimension dimension, BlockPos base, Direction along, boolean old) {
        List<Target> targets = new ArrayList<>();
        targets.add(new Target(base.getX(), base.getZ()));
        if (!old) targets.add(new Target(base.offset(along).getX(), base.offset(along).getZ()));
        HunterWindow origin = null;
        for (Target target : targets) {
            HunterWindow part = new HunterWindow(low(target.x(), dimension, old), low(target.z(), dimension, old),
                high(target.x(), dimension, old), high(target.z(), dimension, old));
            origin = origin == null ? part : origin.union(part);
        }
        return new Result(old, List.copyOf(targets), origin);
    }

    private int low(int target, HunterDimension dimension, boolean old) {
        if (dimension == HunterDimension.NETHER) return old && target <= 0 ? 8 * target - 8 : 8 * target;
        return old && target <= 0 ? Math.floorDiv(target - 1, 8) : Math.floorDiv(target, 8);
    }

    private int high(int target, HunterDimension dimension, boolean old) {
        if (dimension == HunterDimension.NETHER) return old && target < 0 ? 8 * target : 8 * target + 7;
        return Math.floorDiv(target, 8);
    }

    public record Target(int x, int z) {
    }

    public record Result(boolean old, List<Target> targets, HunterWindow origin) {
        public String describeTargets() {
            return String.join("|", targets.stream().map(target -> target.x() + "," + target.z()).toList());
        }
    }
}
