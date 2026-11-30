package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalLandingFloor;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalSite;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterNativeCourse;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.flight.FlightTerrain;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class HunterFindNativeLandingFloor extends Action {
    public static final String NO_FLOOR = "no loaded dry landing floor";
    private final HunterNativeCourse course;
    private int index;
    private final List<BlockPos> portalFloors;
    private final HunterCheckContext check;
    private final BlockPos portalStand;
    private boolean refusalLogged;

    public HunterFindNativeLandingFloor(HunterNativeCourse course) {
        this(course, null);
    }

    public HunterFindNativeLandingFloor(HunterNativeCourse course, HunterCheckContext check) {
        super("find-native-landing-floor");
        this.course = course;
        this.check = check;
        portalStand = check == null ? null : check.reused().stand();
        portalFloors = portalStand == null ? null : portalFloors(portalStand, check.reused().normal());
        limit(course.settings().integer("portal-stage-seconds") * 20);
    }

    public static List<BlockPos> portalFloors(BlockPos stand, Direction normal) {
        return Stream.concat(
            Stream.of(stand.offset(normal.getOpposite())),
            IntStream.range(0, 17 * 17).mapToObj(next -> stand.add(next % 17 - 8, 0, next / 17 - 8))
                .sorted(Comparator.comparingDouble(pos -> pos.getSquaredDistance(stand)))).distinct().toList();
    }

    public static boolean areaLoaded(WorldReader world, BlockPos center) {
        return world.loaded(center) && world.loaded(center.add(-8, 0, -8)) && world.loaded(center.add(8, 0, -8)) && world.loaded(center.add(-8, 0, 8)) && world.loaded(center.add(8, 0, 8));
    }

    public static boolean landableNear(WorldReader world, BlockPos stand, Direction normal) {
        return portalFloors(stand, normal).stream().anyMatch(pos -> HunterPortalLandingFloor.allowed(world, pos));
    }

    @Override
    protected void onActionStart(TickContext ctx) { index = 0; refusalLogged = false; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            FlightPlan plan = course.plan();
            if (portalFloors != null) return findPortalFloor(plan);
            for (int work = 0; work < 256 && index < 17 * 17 * 120; work++) {
                int next = index++;
                int layer = next / 289;
                int dy = layer == 0 ? 0 : (layer + 1) / 2 * (layer % 2 == 1 ? -1 : 1);
                int y = Math.floorMod(plan.course().destination().getY() - 2 + dy, 120) + 2;
                BlockPos pos = new BlockPos(plan.course().destination().getX() + next % 17 - 8, y, plan.course().destination().getZ() + next / 17 % 17 - 8);
                boolean landingInvalid = (!plan.world().loaded(pos) || !plan.world().state(pos).isAir() || !FlightTerrain.landing(pos,
                    plan.world()) || !HunterPortalSite.dry(plan.world(), pos));
                if (landingInvalid) continue;
                plan.course().chooseLanding(pos);
                return Success.INSTANCE;
            }
            return index >= 17 * 17 * 120 ? fail(FailureCode.UNREACHABLE, NO_FLOOR + " below the Nether roof")
                : new Running("inspecting safe landing floors below the roof");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.FAULT, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private NodeResult findPortalFloor(FlightPlan plan) {
        while (index < portalFloors.size()) {
            BlockPos pos = portalFloors.get(index++);
            if (!HunterPortalLandingFloor.allowed(plan.world(), pos)) continue;
            plan.course().choosePortalLanding(pos);
            return Success.INSTANCE;
        }
        if (!refusalLogged) {
            refusalLogged = true;
            StringBuilder reasons = new StringBuilder();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (!reasons.isEmpty()) reasons.append(';');
                reasons.append(dx).append(',').append(dz).append(':')
                    .append(HunterPortalLandingFloor.refusal(plan.world(), portalStand.add(dx, 0, dz)));
            }
            course.log().accept("PORTAL_LANDING_REFUSED check=" + check.id() + " cells=" + reasons);
        }
        return fail(FailureCode.UNREACHABLE, NO_FLOOR + " at the portal frame level");
    }
}
