package com.hunterbuddy.behavior.hunter.flight.takeoff;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterStepOut;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalPlatforms;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterCavity;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.flight.FlightTerrain;
import java.util.Locale;
import com.hunterbuddy.behavior.core.runtime.TargetPoint;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class HunterPortalPlatformTakeoff {
    static final int PLATFORM_REACH = 6;
    private final FlightPlan plan;
    private final Supplier<HunterDimension> dimension;
    private final HunterPortalPlatforms platforms;
    private final Consumer<String> log;
    private final HunterPortalExitState state = new HunterPortalExitState();

    public HunterPortalPlatformTakeoff(FlightPlan plan, Supplier<HunterDimension> dimension, HunterPortalPlatforms platforms, Consumer<String> log) {
        this.plan = plan;
        this.dimension = dimension;
        this.platforms = platforms;
        this.log = log;
    }

    public void noteFlew() { state.flew(); }

    public void noteHandoffFailed(Sensors sensors) {
        if (state.firstFailureHandled() || !plan.world().available()) return;
        BlockPos feet = plan.world().feet();
        boolean inPortal = inPortal(feet);
        Optional<BlockPos> support = platforms.nearest(dimension.get(), feet, PLATFORM_REACH);
        BlockPos candidate = support.map(BlockPos::above).orElse(null);
        String access = candidate == null || !inPortal ? null : HunterPlatformAccess.refusal(terrain(), feet, candidate);
        boolean launchFromPlatform = candidate != null && launchFrom(sensors, candidate).isPresent();
        HunterPortalTakeoff.Verdict verdict = HunterPortalTakeoff.verdict(inPortal, false, support.isPresent(), access == null, launchFromPlatform);
        state.noteFirstFailure();
        if (verdict != HunterPortalTakeoff.Verdict.EXIT_TO_PLATFORM) {
            log.accept("TAKEOFF_PORTAL_PLATFORM_REFUSED reason=" + refusal(verdict, inPortal, access) + " handoff=baritone");
        }
    }

    public boolean ownLaunch(Sensors sensors) {
        if (!plan.world().available()) return false;
        BlockPos feet = plan.world().feet();
        boolean inside = HunterStepOut.coveredOrInPortal(plan.world(), plan.outputs());
        return !inside && platforms.nearest(dimension.get(), feet, PLATFORM_REACH).isPresent() && launchFrom(sensors, feet).isPresent();
    }

    static Optional<BlockPos> launchCellOf(Optional<BlockPos> support, java.util.function.Function<BlockPos, Optional<Float>> launch) {
        return support.map(BlockPos::above).filter(cell -> launch.apply(cell).isPresent());
    }

    public Optional<BlockPos> launchCell() {
        if (!plan.world().available()) return Optional.empty();
        float yaw = plan.world().client().player.getYRot();
        return launchCellOf(platforms.nearest(dimension.get(), plan.world().feet(), PLATFORM_REACH), cell -> launchFrom(yaw, cell));
    }

    public static final double CENTRE_TRIGGER = 0.4;

    static boolean offCentre(BlockPos cell, double x, double z, double trigger) {
        TargetPoint centre = centreOf(cell);
        return Math.hypot(x - centre.x(), z - centre.z()) > trigger;
    }

    public void noteCentreAttempted() { state.noteCentreAttempted(); }

    public void forgetCentreAttempt() { state.forgetCentreAttempt(); }

    public boolean offCentre() {
        var player = plan.world().client().player;
        return offCentre(plan.world().feet(), player.getX(), player.getZ(), CENTRE_TRIGGER);
    }

    public boolean centreAttempted() { return state.centreAttempted(); }

    public static TargetPoint centreOf(BlockPos cell) { return new TargetPoint(cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5); }

    public boolean standingOnLaunchCell() {
        if (!plan.world().available()) return false;
        BlockPos feet = plan.world().feet();
        return platforms.nearest(dimension.get(), feet, PLATFORM_REACH).map(BlockPos::above).filter(feet::equals).isPresent() && launchCell().isPresent();
    }

    public String handoffFacts(Sensors sensors) {
        BlockPos feet = plan.world().available() ? plan.world().feet() : null;
        if (feet == null) return "";
        Optional<BlockPos> support = platforms.nearest(dimension.get(), feet, PLATFORM_REACH);
        return " onGround=" + sensors.onGround() + " inPortal=" + inPortal(feet) + " ownPortalPlatform=" + support.isPresent()
            + " launchYawHere=" + yawText(launchFrom(sensors, feet))
            + " launchYawPlatform=" + (support.isEmpty() ? "none" : yawText(launchFrom(sensors, support.get().above())))
            + " freeAbove=" + HunterCavity.freeAbove(plan.world(), feet, HunterCavity.MAX_HEIGHT) + " freeBelow=" + free(feet, -1)
            + " openSkyDistance=" + HunterCavity.openSkyDistance(plan.world(), feet);
    }

    private static String refusal(HunterPortalTakeoff.Verdict verdict, boolean inPortal, String access) {
        return switch (verdict) {
            case ENCLOSED -> "platform-enclosed";
            case UNREACHABLE -> "platform-unreachable:" + access;
            default -> inPortal ? "no-platform-known" : "not-in-portal";
        };
    }

    private HunterPlatformAccess.Terrain terrain() {
        var world = plan.world();
        return new HunterPlatformAccess.Terrain() {
            @Override public boolean passable(BlockPos cell) {
                return world.inBounds(cell) && world.loaded(cell) && world.state(cell).getCollisionShape(world.client().level, cell).isEmpty()
                    && world.state(cell).getFluidState().isEmpty();
            }
            @Override public boolean solid(BlockPos cell) {
                return world.inBounds(cell) && world.loaded(cell) && world.state(cell).isRedstoneConductor(world.client().level, cell) && world.state(cell).getFluidState().isEmpty();
            }
            @Override public boolean portal(BlockPos cell) { return world.state(cell).is(Blocks.NETHER_PORTAL); }
            @Override public boolean harmful(BlockPos cell) {
                var state = world.state(cell);
                return state.getFluidState().is(FluidTags.LAVA) || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.MAGMA_BLOCK)
                    || state.is(Blocks.CACTUS) || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE) || state.is(Blocks.SWEET_BERRY_BUSH)
                    || state.is(Blocks.WITHER_ROSE);
            }
        };
    }

    public boolean inPortal(BlockPos feet) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (plan.world().state(feet.offset(dx, 0, dz)).is(Blocks.NETHER_PORTAL) || plan.world().state(feet.offset(dx, 1, dz)).is(Blocks.NETHER_PORTAL)) return true;
        }
        return false;
    }

    private Optional<Float> launchFrom(Sensors sensors, BlockPos cell) { return launchFrom(sensors.yaw(), cell); }

    private Optional<Float> launchFrom(float lookYaw, BlockPos cell) {
        Vec3 at = new Vec3(cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5);
        return FlightTerrain.launchYaw(at, plan.world(), plan.course().destination(), lookYaw).map(yaw -> yaw);
    }

    private int free(BlockPos feet, int direction) {
        int count = 0;
        for (int i = 1; i <= 8; i++) {
            BlockPos cell = feet.above(direction * i);
            if (!plan.world().inBounds(cell) || !plan.world().loaded(cell)
                || !plan.world().state(cell).getCollisionShape(plan.world().client().level, cell).isEmpty()) break;
            count++;
        }
        return count;
    }

    private static String yawText(Optional<Float> yaw) { return yaw.map(value -> String.format(Locale.ROOT, "%.1f", value)).orElse("none"); }
}
