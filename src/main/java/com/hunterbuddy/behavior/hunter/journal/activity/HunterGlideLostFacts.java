package com.hunterbuddy.behavior.hunter.journal.activity;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterDiagnostics;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;

final class HunterGlideLostFacts {
    private static final int CEILING_SCAN_BLOCKS = 8;

    private HunterGlideLostFacts() {}

    static String of(HunterRoute route, Sensors sensors, double previousVy) {
        if (!HunterDiagnostics.on() || !route.world().available()) return "";
        var world = route.world();
        BlockPos feet = world.feet();
        BlockPos eyes = BlockPos.containing(world.eyes().x(), world.eyes().y(), world.eyes().z());
        var player = world.client().player;
        return String.format(Locale.ROOT, " facts[y=%.2f eyeY=%.2f submerged=%s feetBlock=%s eyeBlock=%s ceilingBlocks=%s verticalCollision=%s rocketAgeTicks=%d prevVy=%.2f]",
            sensors.y(), world.eyes().y(), sensors.submerged(), name(world.state(feet)), name(world.state(eyes)), ceiling(route, eyes),
            player != null && player.verticalCollision, route.outputs().slotBorrowAge(route.outputs().nativeTick()), previousVy);
    }

    private static String name(net.minecraft.world.level.block.state.BlockState state) {
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return state.getFluidState().isEmpty() ? id : id + "+" + BuiltInRegistries.FLUID.getKey(state.getFluidState().getType()).getPath();
    }

    private static String ceiling(HunterRoute route, BlockPos eyes) {
        var world = route.world();
        for (int up = 1; up <= CEILING_SCAN_BLOCKS; up++) {
            BlockPos cell = eyes.above(up);
            if (world.loaded(cell) && !world.state(cell).getCollisionShape(world.client().level, cell).isEmpty()) return String.valueOf(up);
        }
        return "none<=" + CEILING_SCAN_BLOCKS;
    }
}
