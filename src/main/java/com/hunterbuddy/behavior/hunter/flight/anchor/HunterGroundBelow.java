package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearBox;
import com.hunterbuddy.behavior.mc.flight.FlightTerrain;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class HunterGroundBelow {
    private static final int PLATFORM_SCAN_MIN = -2;
    private static final int PLATFORM_SCAN_MAX = 4;
    private static final int PLATFORM_SCAN_HEIGHT = 3;

    private HunterGroundBelow() {}

    public record Floor(BlockPos cell, boolean lava, boolean solid) {}

    public static Floor scan(WorldReader world, BlockPos feet) {
        for (int y = feet.getY() - 1; y >= world.bottomY(); y--) {
            BlockPos probe = new BlockPos(feet.getX(), y, feet.getZ());
            if (!world.inBounds(probe) || !world.loaded(probe)) return null;
            var state = world.state(probe);
            if (!state.getFluidState().isEmpty()) return new Floor(probe, state.is(Blocks.LAVA) || state.getFluidState().is(FluidTags.LAVA), false);
            if (!state.canBeReplaced()) return new Floor(probe, false, true);
        }
        return null;
    }

    public static String unknownReason(WorldReader world, BlockPos feet) {
        for (int y = feet.getY() - 1; y >= world.bottomY(); y--) {
            BlockPos probe = new BlockPos(feet.getX(), y, feet.getZ());
            if (!world.inBounds(probe)) return "out-of-bounds";
            if (!world.loaded(probe)) return "not-loaded";
            var state = world.state(probe);
            if (!state.getFluidState().isEmpty() || !state.canBeReplaced()) return "known";
        }
        return "void-below";
    }

    public static BlockPos floorUnderfoot(WorldReader world) {
        var player = world.client().player;
        BlockPos floor = FlightTerrain.floorBelow(new Vec3(player.getX(), player.getY(), player.getZ()));
        boolean full = world.state(floor).isCollisionShapeFullBlock(world.client().level, floor) && !world.state(floor).getCollisionShape(world.client().level, floor).isEmpty();
        return full ? floor : world.feet().below();
    }

    public static boolean dryFloorUnderfoot(WorldReader world) {
        BlockPos floor = floorUnderfoot(world);
        return drySupportUnderfoot(world) && (!floor.equals(world.feet().below())
            || Block.isShapeFullBlock(world.state(floor).getCollisionShape(world.client().level, floor)));
    }

    public static boolean drySupportUnderfoot(WorldReader world) {
        BlockPos floor = floorUnderfoot(world);
        return HunterRegearBox.floorFilled(world, floor) && world.state(floor).getFluidState().isEmpty()
            && !hasLavaNearPlatform(world, floor);
    }

    public static HunterDropPhysics.Prediction predictedDrop(Sensors sensors, Floor floor) {
        double depth = floor == null ? Double.MAX_VALUE : sensors.feetY() - floor.cell().getY();
        return HunterDropPhysics.predict(sensors, HunterDropPhysics.aimAheadApplies(depth, sensors.velocityY()));
    }

    public static boolean cutForRegear(WorldReader world, Sensors sensors, int lavaMargin) { return cutForCrossing(world, sensors, lavaMargin, true); }

    public static String regearCutRefusal(WorldReader world, Sensors sensors, int lavaMargin) {
        BlockPos feet = HunterDropPhysics.Motion.of(sensors).feet();
        Floor floor = scan(world, feet);
        BlockPos cell = predictedDrop(sensors, floor).cell();
        BlockPos column = new BlockPos(cell.getX(), sensors.feetY(), cell.getZ());
        Floor predicted = scan(world, column);
        return cutProblem(sensors.inLava(), floor, floor == null ? unknownReason(world, feet) : "",
            predicted, predicted == null ? unknownReason(world, column) : "", cell.getY(), lavaMargin);
    }

    static String cutProblem(boolean inLava, Floor floor, String floorUnknown, Floor predicted, String predictedUnknown, int fallY, int lavaMargin) {
        if (inLava) return "in-lava";
        String here = floorProblem(floor, floorUnknown, fallY, lavaMargin);
        if (here != null) return "here:" + here;
        String ahead = floorProblem(predicted, predictedUnknown, fallY, lavaMargin);
        return ahead == null ? null : "drop-point:" + ahead;
    }

    private static String floorProblem(Floor floor, String unknown, int fallY, int lavaMargin) {
        if (floor == null) return unknown;
        return cuttable(floor, fallY, lavaMargin, true) ? null : "lava";
    }

    public static boolean drySolidAt(WorldReader world, BlockPos point) { return drySolid(scan(world, point)); }

    private static boolean drySolid(Floor floor) { return floor != null && floor.solid() && !floor.lava(); }

    public static boolean cutForCrossing(WorldReader world, Sensors sensors, int lavaMargin) { return cutForCrossing(world, sensors, lavaMargin, false); }

    public static boolean cutForCrossing(WorldReader world, Sensors sensors, int lavaMargin, boolean overWater) {
        Floor floor = scan(world, HunterDropPhysics.Motion.of(sensors).feet());
        BlockPos cell = predictedDrop(sensors, floor).cell();
        Floor predicted = scan(world, new BlockPos(cell.getX(), sensors.feetY(), cell.getZ()));
        return !sensors.inLava() && cuttable(floor, cell.getY(), lavaMargin, overWater) && cuttable(predicted, cell.getY(), lavaMargin, overWater);
    }

    public static boolean lavaUnder(WorldReader world, BlockPos point) {
        Floor floor = world.loaded(point) ? scan(world, point) : null;
        return floor != null && floor.lava();
    }

    public static String floorBlock(WorldReader world, BlockPos point) {
        Floor floor = world.loaded(point) ? scan(world, point) : null;
        return floor == null ? "none" : BuiltInRegistries.BLOCK.getKey(world.state(floor.cell()).getBlock()).toString();
    }

    public static String floorKind(WorldReader world, BlockPos point) {
        if (!world.loaded(point)) return "unloaded";
        Floor floor = scan(world, point);
        return floor == null ? "none" : floor.lava() ? "lava" : floor.solid() ? "solid" : "fluid";
    }

    public static boolean targetCuttable(WorldReader world, BlockPos point, double fallToAnchor, int lavaMargin) { return targetCuttable(world, point, fallToAnchor, lavaMargin, false); }

    public static boolean targetCuttable(WorldReader world, BlockPos point, double fallToAnchor, int lavaMargin, boolean overWater) {
        return columnCuttable(world.loaded(point), scan(world, point), (int) Math.floor(point.getY() - fallToAnchor), lavaMargin, overWater);
    }

    static boolean columnCuttable(boolean loaded, Floor floor, int fallY, int lavaMargin) { return columnCuttable(loaded, floor, fallY, lavaMargin, false); }

    static boolean columnCuttable(boolean loaded, Floor floor, int fallY, int lavaMargin, boolean overWater) {
        return !loaded || cuttable(floor, fallY, lavaMargin, overWater);
    }

    static boolean cuttable(Floor floor, int fallY, int lavaMargin) { return cuttable(floor, fallY, lavaMargin, false); }

    static boolean cuttable(Floor floor, int fallY, int lavaMargin, boolean overWater) {
        return floor != null && (floor.solid() || overWater && !floor.lava() || floor.lava() && clearsLava(fallY, floor.cell().getY(), lavaMargin));
    }

    public static int lavaClearance(int lavaY, int margin) { return lavaY + 1 + margin; }

    public static boolean clearsLava(int impactY, int lavaY, int margin) { return impactY >= lavaClearance(lavaY, margin); }

    public static int altitudeAboveLava(int lavaY, int margin, double fall) { return (int) Math.ceil(lavaClearance(lavaY, margin) + fall); }

    public static int departureAltitude(int feetY, OptionalInt lavaY, int margin) {
        return lavaY.isPresent() ? Math.max(feetY, lavaClearance(lavaY.getAsInt(), margin)) : feetY;
    }

    public static int raisedAltitude(int targetY, OptionalInt lavaY, int margin, double fall) {
        return lavaY.isPresent() ? Math.max(targetY, altitudeAboveLava(lavaY.getAsInt(), margin, fall)) : targetY;
    }

    public static OptionalInt waterSurface(WorldReader world, BlockPos point) {
        Floor floor = world.loaded(point) ? scan(world, point) : null;
        return floor != null && !floor.lava() && !floor.solid() ? OptionalInt.of(floor.cell().getY()) : OptionalInt.empty();
    }

    public static OptionalInt lavaSurface(WorldReader world, BlockPos point) {
        Floor floor = world.loaded(point) ? scan(world, point) : null;
        return floor != null && floor.lava() ? OptionalInt.of(floor.cell().getY()) : OptionalInt.empty();
    }

    static boolean hasLavaNearPlatform(WorldReader world, BlockPos platform) {
        for (int dx = PLATFORM_SCAN_MIN; dx <= PLATFORM_SCAN_MAX; dx++) {
            for (int dz = PLATFORM_SCAN_MIN; dz <= PLATFORM_SCAN_MAX; dz++) {
                for (int dy = 0; dy <= PLATFORM_SCAN_HEIGHT; dy++) {
                    if (world.state(platform.offset(dx, dy, dz)).getFluidState().is(FluidTags.LAVA)) return true;
                }
            }
        }
        return false;
    }

    public static boolean targetAllowed(WorldReader world, BlockPos point) {
        if (!world.loaded(point)) return true;
        Floor floor = scan(world, point);
        return floor == null || !floor.lava();
    }

    public static boolean safeDuringFall(WorldReader world, Sensors sensors, int lavaMargin) {
        return clearOfLava(sensors, scan(world, HunterDropPhysics.Motion.of(sensors).feet()), lavaMargin);
    }

    private static boolean clearOfLava(Sensors sensors, Floor floor, int lavaMargin) {
        if (sensors.inLava() || floor == null) return false;
        return !floor.lava() || clearsLava(predictedDrop(sensors, floor).cell().getY(), floor.cell().getY(), lavaMargin);
    }

    public static OptionalDouble lavaGap(WorldReader world, Sensors sensors) {
        Floor floor = scan(world, HunterDropPhysics.Motion.of(sensors).feet());
        return floor != null && floor.lava() ? OptionalDouble.of(sensors.y() - floor.cell().getY() - 1) : OptionalDouble.empty();
    }
}
