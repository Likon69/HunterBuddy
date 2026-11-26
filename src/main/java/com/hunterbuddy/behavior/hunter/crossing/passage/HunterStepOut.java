package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;

public final class HunterStepOut {
    private HunterStepOut() {}

    public static boolean groundedInFrame(Sensors sensors, WorldReader world, Outputs outputs) {
        return sensors.onGround() && !sensors.gliding() && coveredOrInPortal(world, outputs) && HunterAscentColumn.stepOutCell(world, outputs) != null;
    }

    private static boolean coveredOrInPortal(WorldReader world, Outputs outputs) {
        return HunterAscentColumn.protectedAbove(world, outputs) != null || world.state(world.feet()).isOf(Blocks.NETHER_PORTAL)
            || world.state(world.feet().up()).isOf(Blocks.NETHER_PORTAL);
    }

    public static Node walk(String name, WorldReader world, Outputs outputs, BaritoneBridge baritone, Consumer<String> log,
                            BiFunction<BlockPos, BlockPos, String> message) {
        return new Deferred(name, () -> {
            BlockPos from = world.feet();
            BlockPos to = HunterAscentColumn.stepOutCell(world, outputs);
            log.accept(message.apply(from, to));
            return GroundTravel.withoutBreaking(to, baritone, outputs);
        });
    }
}
