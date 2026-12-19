package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

public final class HunterStepOut {
    public enum Kind { NONE, GROUND, WATER }
    public record Travel(WorldReader world, Outputs outputs, BaritoneBridge baritone, Consumer<String> log) {}
    private static final String WATER = "water";

    private HunterStepOut() {}

    public static Kind kind(Sensors sensors, WorldReader world, Outputs outputs) {
        if (sensors.gliding() || !coveredOrInPortal(world, outputs) || HunterAscentColumn.stepOutCell(world, outputs) == null) return Kind.NONE;
        if (sensors.inWater() || sensors.submerged()) return Kind.WATER;
        return sensors.onGround() ? Kind.GROUND : Kind.NONE;
    }

    public static boolean coveredOrInPortal(WorldReader world, Outputs outputs) {
        return HunterAscentColumn.protectedAbove(world, outputs) != null || world.state(world.feet()).is(Blocks.NETHER_PORTAL)
            || world.state(world.feet().above()).is(Blocks.NETHER_PORTAL);
    }

    public static Node walk(String name, Travel travel, BiFunction<BlockPos, BlockPos, String> message) {
        return walk(name, travel, Optional::empty, message);
    }

    public static Node walk(String name, Travel travel, Supplier<Optional<BlockPos>> preferred, BiFunction<BlockPos, BlockPos, String> message) {
        return new Deferred(name, () -> {
            BlockPos from = travel.world().feet();
            BlockPos to = preferred.get().orElseGet(() -> HunterAscentColumn.stepOutCell(travel.world(), travel.outputs()));
            if (to == null) return new Fail(FailureCode.NO_OPTION, "no loaded exit beside the portal frame");
            travel.log().accept(message.apply(from, to));
            Node exit = GroundTravel.withoutBreaking(to, travel.baritone(), travel.outputs());
            return WATER.equals(HunterAscentColumn.medium(travel.world(), to)) ? HunterPortalWalkProgress.toward(to, exit) : exit;
        });
    }
}
