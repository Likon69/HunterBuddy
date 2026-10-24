package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.mc.WorldReader;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;

final class HunterAirDrop {
    static final double HORIZONTAL_DRAG = (double) 0.91F;

    private HunterAirDrop() {}

    record Motion(double x, double y, double z, double vx, double vy, double vz) {
        Motion {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Double.isFinite(vx) || !Double.isFinite(vy) || !Double.isFinite(vz)) throw new IllegalArgumentException("non-finite drop motion");
        }
        static Motion of(Sensors sensors) { return new Motion(sensors.x(), sensors.y(), sensors.z(), sensors.velocityX(), sensors.velocityY(), sensors.velocityZ()); }
        BlockPos feet() { return BlockPos.ofFloored(x, y, z); }
        Motion next() { return new Motion(x + vx, y + vy, z + vz, vx * HORIZONTAL_DRAG, (vy - 0.08) * 0.98, vz * HORIZONTAL_DRAG); }
    }

    record Prediction(BlockPos cell, double fall, double bodyFall, int ticks, double travel) {}
    record Floor(BlockPos cell, boolean lava, boolean solid) {}

    static Prediction predict(Motion initial, boolean ceiling, int topY) {
        Motion motion = initial;
        int ticks = 0;
        while (!HunterAwaitAnchor.moment(motion, ceiling, topY, true, true)) {
            motion = motion.next();
            ticks++;
        }
        BlockPos cell = HunterAwaitAnchor.dropCell(motion);
        return new Prediction(cell, initial.y() - cell.getY(), initial.y() - motion.y(), ticks,
            Math.hypot(motion.x() - initial.x(), motion.z() - initial.z()));
    }

    static Prediction predict(HunterRoute route, Sensors sensors) {
        return predict(Motion.of(sensors), route.world.identity().dimensionKey().equals("minecraft:the_nether"), route.world.topY());
    }

    static Floor scanGroundBelow(WorldReader world, BlockPos feet) {
        for (int y = feet.getY() - 1; y >= world.bottomY(); y--) {
            BlockPos probe = new BlockPos(feet.getX(), y, feet.getZ());
            if (!world.inBounds(probe) || !world.loaded(probe)) return null;
            var state = world.state(probe);
            if (!state.getFluidState().isEmpty()) return new Floor(probe, state.isOf(Blocks.LAVA) || state.getFluidState().isIn(FluidTags.LAVA), false);
            if (!state.isReplaceable()) return new Floor(probe, false, true);
        }
        return null;
    }

    static boolean safeToCut(HunterRoute route, Sensors sensors) {
        Floor floor = scanGroundBelow(route.world, Motion.of(sensors).feet());
        return !sensors.inLava() && floor != null && floor.solid() && !floor.lava();
    }

    static boolean safeDuringFall(HunterRoute route, Sensors sensors) {
        Floor floor = scanGroundBelow(route.world, Motion.of(sensors).feet());
        return !sensors.inLava() && floor != null && !floor.lava();
    }

    static boolean solidStand(WorldReader world, BlockPos feet) {
        return solidSupport(world, feet)
            && HunterPortalSite.air(world, feet) && HunterPortalSite.air(world, feet.up()) && HunterPortalSite.air(world, feet.up(2));
    }

    static boolean solidSupport(WorldReader world, BlockPos feet) {
        return feet != null && world.inBounds(feet.down()) && world.loaded(feet.down())
            && world.state(feet.down()).getFluidState().isEmpty() && world.state(feet.down()).isFullCube(world.client().world, feet.down())
            && HunterPortalSite.dry(world, feet);
    }

    static boolean onCell(Sensors sensors, BlockPos floor) {
        return floor != null && sensors.onGround() && Motion.of(sensors).feet().down().equals(floor);
    }
}
