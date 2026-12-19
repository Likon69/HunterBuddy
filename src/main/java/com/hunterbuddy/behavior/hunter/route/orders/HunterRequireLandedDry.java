package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearBox;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

public final class HunterRequireLandedDry extends Action {
    private final HunterRoute route;

    public HunterRequireLandedDry(HunterRoute route) {
        super("require-landed-dry");
        this.route = route;
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        Sensors sensors = ctx.sensors();
        String reason = notLanded(route, sensors);
        if (reason == null && route.session().area() != null && !route.navigation().areaTargets().landing(route.world().feet())) reason = "outside-area";
        if (reason != null) {
            route.runtime().log("LAND_ORDER state=retry reason=" + reason);
            route.runtime().log("LAND_GUARD landPending=" + HunterMapOrders.landPending(route.runtime().world().server()) + " directOrder=" + route.pilot().directOrderLanding()
                + " gliding=" + sensors.gliding() + " onGround=" + sensors.onGround() + " vy=" + sensors.velocityY()
                + " regearStarted=" + route.regear().started() + " regearStep=" + route.regear().step());
            return fail(FailureCode.NO_OPTION, "land order not finished: " + reason);
        }
        return Success.INSTANCE;
    }

    public static String notLanded(HunterRoute route, Sensors sensors) {
        return sensors.gliding() ? "gliding" : sensors.inLava() ? "in lava" : !sensors.onGround() ? "not on the ground" : !solidDryFloor(route) ? "no solid dry floor" : harmfulBlock(route) ? "harmful block" : null;
    }

    private static boolean harmfulBlock(HunterRoute route) {
        BlockPos feet = route.world().feet();
        if (HunterHarmfulBlock.harms(route.world().state(feet))) return true;
        for (BlockPos floor : supportFootprint(route)) if (HunterHarmfulBlock.harms(route.world().state(floor))) return true;
        return false;
    }

    private static boolean solidDryFloor(HunterRoute route) {
        for (BlockPos floor : supportFootprint(route)) {
            if (HunterRegearBox.floorFilled(route.world(), floor) && route.world().state(floor).getFluidState().isEmpty()) return true;
        }
        return false;
    }

    private static List<BlockPos> supportFootprint(HunterRoute route) {
        AABB box = route.world().client().player.getBoundingBox();
        BlockPos below = route.world().feet().below();
        List<BlockPos> floor = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, below.getY(), box.minZ), BlockPos.containing(box.maxX, below.getY(), box.maxZ))) {
            if (box.intersects(new AABB(pos.above()))) floor.add(pos.immutable());
        }
        return floor;
    }
}
