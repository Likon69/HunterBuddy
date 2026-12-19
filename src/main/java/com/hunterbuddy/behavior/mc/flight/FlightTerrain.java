package com.hunterbuddy.behavior.mc.flight;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.resource.LookIntent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import com.hunterbuddy.behavior.mc.runtime.Conditions;
import com.hunterbuddy.behavior.mc.world.MineGeometry;
import com.hunterbuddy.behavior.mc.world.WorldReader;

public final class FlightTerrain {
    private static final double BODY_WIDTH = 0.6;
    private static final double LAUNCH_HALF_WIDTH = BODY_WIDTH / 2 + 0.2;
    private static final double ENVELOPE_STEP = 0.25;

    private FlightTerrain() {}

    public static boolean landing(BlockPos point, WorldReader world) {
        if (point == null) return false;
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos floor = point.offset(x, -1, z);
                if (!world.loaded(floor) || !world.inBounds(floor.above(3))
                    || !world.state(floor).isCollisionShapeFullBlock(world.client().level, floor)
                    || !world.state(floor).getFluidState().isEmpty() || world.state(floor).is(Blocks.MAGMA_BLOCK)) return false;
                for (int y = 1; y <= 3; y++) if (!world.state(floor.above(y)).isAir()) return false;
            }
        }
        return true;
    }

    public static boolean launch(BlockPos point, WorldReader world) {
        return point != null && launch(new Vec3(point.getX() + 0.5, point.getY(), point.getZ() + 0.5), world);
    }

    public static boolean launchSupport(WorldReader world, BlockPos floor) {
        if (!world.inBounds(floor) || !world.loaded(floor)) return false;
        return MineGeometry.floor(world, floor) || !(world.state(floor).getBlock() instanceof FallingBlock)
            && Block.isFaceFull(world.state(floor).getCollisionShape(world.client().level, floor), Direction.UP);
    }

    public static BlockPos floorBelow(Vec3 feet) { return BlockPos.containing(feet.x, Math.nextDown(feet.y), feet.z); }

    public static boolean launch(Vec3 feet, WorldReader world) {
        if (feet == null || !world.available()) return false;
        BlockPos floor = floorBelow(feet);
        BlockPos point = BlockPos.containing(feet.x, feet.y, feet.z);
        if (!world.inBounds(floor) || !world.loaded(floor) || !world.inBounds(point) || !world.loaded(point)
            || world.state(floor).getCollisionShape(world.client().level, floor).isEmpty()
            || !world.state(floor).getFluidState().isEmpty() || world.state(floor).is(Blocks.MAGMA_BLOCK)
            || !world.state(point).getFluidState().isEmpty()
            || !clearBox(world, feet.x, feet.y, feet.z, 1.8)) return false;
        return world.client().level.dimensionType().hasCeiling() && feet.y < 128 || openSky(feet, world);
    }

    public static float desiredYaw(Vec3 feet, BlockPos destination, float lookYaw) {
        return destination == null ? lookYaw
            : (float) Math.toDegrees(Math.atan2(-(destination.getX() + 0.5 - feet.x), destination.getZ() + 0.5 - feet.z));
    }

    public static Optional<Float> launchYaw(Vec3 feet, WorldReader world, BlockPos destination, float lookYaw) {
        if (!launch(feet, world)) return Optional.empty();
        float desired = desiredYaw(feet, destination, lookYaw);
        List<Float> directions = new ArrayList<>(16);
        for (int i = 0; i < 16; i++) directions.add(i * 22.5f);
        directions.sort(Comparator.comparingDouble(yaw -> Math.abs(Conditions.wrap(yaw - desired))));
        for (float yaw : directions) if (launchEnvelope(feet, world, yaw)) return Optional.of(yaw);
        return Optional.empty();
    }

    private static boolean openSky(Vec3 feet, WorldReader world) {
        double halfWidth = BODY_WIDTH / 2;
        for (int x = (int) Math.floor(feet.x - halfWidth); x < Math.ceil(feet.x + halfWidth); x++) {
            for (int z = (int) Math.floor(feet.z - halfWidth); z < Math.ceil(feet.z + halfWidth); z++) {
                if (!world.loaded(new BlockPos(x, (int) Math.floor(feet.y), z))) return false;
                if (world.client().level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) > (int) Math.floor(feet.y + 1.8)) return false;
            }
        }
        return true;
    }

    private static boolean launchEnvelope(Vec3 feet, WorldReader world, float yaw) {
        double jumpHorizontal = (3 - 1.25) / Math.tan(Math.toRadians(60));
        double angle = Math.toRadians(yaw);
        Vec3 jumpTop = new Vec3(feet.x, feet.y + 1.25, feet.z);
        Vec3 glideStart = new Vec3(feet.x - Math.sin(angle) * jumpHorizontal, feet.y + 3,
            feet.z + Math.cos(angle) * jumpHorizontal);
        return clearLeg(feet, world, yaw, 0, 1.25, 1.8)
            && clearLeg(jumpTop, world, yaw, jumpHorizontal, 3 - 1.25, 1.8)
            && clearLeg(glideStart, world, yaw, 16, 16 * Math.tan(Math.toRadians(20)), 0.6);
    }

    private static boolean clearLeg(Vec3 start, WorldReader world, float yaw, double horizontal, double rise, double height) {
        int steps = (int) Math.ceil(Math.hypot(horizontal, rise) / ENVELOPE_STEP);
        double angle = Math.toRadians(yaw);
        for (int i = 0; i <= steps; i++) {
            double fraction = (double) i / steps;
            if (!clearBox(world, start.x - Math.sin(angle) * horizontal * fraction, start.y + rise * fraction,
                start.z + Math.cos(angle) * horizontal * fraction, height)) return false;
        }
        return true;
    }

    private static boolean clearBox(WorldReader world, double x, double y, double z, double height) {
        for (int bx = (int) Math.floor(x - LAUNCH_HALF_WIDTH); bx < Math.ceil(x + LAUNCH_HALF_WIDTH); bx++) {
            for (int bz = (int) Math.floor(z - LAUNCH_HALF_WIDTH); bz < Math.ceil(z + LAUNCH_HALF_WIDTH); bz++) {
                for (int by = (int) Math.floor(y); by < Math.ceil(y + height); by++) {
                    BlockPos pos = new BlockPos(bx, by, bz);
                    if (!world.inBounds(pos) || !world.loaded(pos) || !world.state(pos).getFluidState().isEmpty()
                        || !world.state(pos).getCollisionShape(world.client().level, pos).isEmpty()) return false;
                }
            }
        }
        return true;
    }

    public static double clearance(FlightPlan plan, Sensors sensors, float yaw) {
        double altitude = plan.course().altitude();
        if (plan.world().client().level.dimensionType().hasCeiling() && sensors.y() < 128) return altitude;
        double angle = Math.toRadians(yaw);
        for (int distance = 8; distance <= 96; distance += 8) {
            for (int side = -3; side <= 3; side += 3) {
                int x = (int) Math.floor(sensors.x() - Math.sin(angle) * distance + Math.cos(angle) * side);
                int z = (int) Math.floor(sensors.z() + Math.cos(angle) * distance + Math.sin(angle) * side);
                BlockPos column = new BlockPos(x, (int) sensors.y(), z);
                if (!plan.world().loaded(column)) return altitude;
                int top = plan.world().client().level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                altitude = Math.max(altitude, top + 24);
            }
        }
        return Math.min(plan.world().topY() + 48, altitude);
    }

    public static boolean corridor(WorldReader world, Sensors sensors, float yaw, double distance) {
        double angle = Math.toRadians(yaw);
        for (double step = 2; step <= distance; step += 2) {
            for (int side = -2; side <= 2; side += 2) {
                for (int height = -1; height <= 2; height++) {
                    BlockPos pos = BlockPos.containing(sensors.x() - Math.sin(angle) * step + Math.cos(angle) * side,
                        sensors.y() + height, sensors.z() + Math.cos(angle) * step + Math.sin(angle) * side);
                    if (!world.loaded(pos)) return false;
                    if (pos.getY() > world.topY()) continue;
                    if (!world.inBounds(pos) || !world.state(pos).getCollisionShape(world.client().level, pos).isEmpty()) return false;
                }
            }
        }
        return true;
    }

    public static float heading(WorldReader world, Sensors sensors, float desired) {
        double ahead = Math.max(16, Math.hypot(sensors.velocityX(), sensors.velocityZ()) * 24);
        for (float offset : new float[]{0, 35, -35, 70, -70, 120, -120, 180}) {
            float candidate = desired + offset;
            if (corridor(world, sensors, candidate, ahead)) return candidate;
        }
        return desired + 180;
    }

    public static LookIntent rotation(Sensors sensors, float yaw, float pitch) {
        float turn = Math.clamp(Conditions.wrap(yaw - sensors.yaw()), -12, 12);
        float rate = pitch < sensors.pitch() ? 5.45f : 0.90f;
        float tilt = Math.clamp(pitch - sensors.pitch(), -rate, rate);
        return new LookIntent(sensors.yaw() + turn, Math.clamp(sensors.pitch() + tilt, -75, 65));
    }
}
