package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.mc.FlightTerrain;
import net.minecraft.util.math.BlockPos;

public final class HunterFindNativeLandingFloor extends Action {
    private final HunterNativeCourse course;
    private int index;

    public HunterFindNativeLandingFloor(HunterNativeCourse course) {
        super("find-native-landing-floor");
        this.course = course;
        limit(course.settings.integer("portal-stage-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) { index = 0; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            FlightPlan plan = course.plan;
            for (int work = 0; work < 256 && index < 17 * 17 * 120; work++) {
                int next = index++;
                int layer = next / 289;
                int dy = layer == 0 ? 0 : (layer + 1) / 2 * (layer % 2 == 1 ? -1 : 1);
                int y = Math.floorMod(plan.destination.getY() - 2 + dy, 120) + 2;
                BlockPos pos = new BlockPos(plan.destination.getX() + next % 17 - 8, y, plan.destination.getZ() + next / 17 % 17 - 8);
                if (!plan.world.loaded(pos) || !plan.world.state(pos).isAir() || !FlightTerrain.landing(pos, plan.world) || !HunterPortalSite.dry(plan.world, pos)) continue;
                plan.landing = pos;
                return Success.INSTANCE;
            }
            return index >= 17 * 17 * 120 ? fail(FailureCode.UNREACHABLE, "no loaded dry landing floor below the Nether roof")
                : new Running("inspecting safe landing floors below the roof");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.FAULT, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
