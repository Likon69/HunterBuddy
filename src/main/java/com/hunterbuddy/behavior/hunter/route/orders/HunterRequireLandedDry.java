package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearBox;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

import java.util.ArrayList;
import java.util.List;

public final class HunterRequireLandedDry extends Action {
    private final HunterRoute route;

    public HunterRequireLandedDry(HunterRoute route) {
        super("require-landed-dry");
        this.route = route;
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        Sensors sensors = ctx.sensors();
        String reason = sensors.gliding() ? "gliding" : sensors.inLava() ? "in lava" : !sensors.onGround() ? "not on the ground" : !solidDryFloor() ? "no solid dry floor" : harmfulBlock() ? "harmful block" : null;
        if (reason != null) {
            route.runtime().log("LAND_ORDER state=retry reason=" + reason);
            return fail(FailureCode.NO_OPTION, "land order not finished: " + reason);
        }
        route.runtime().log("LAND_ORDER state=landed");
        HunterMapOrders.go(route.runtime().world().server(), "land: done", false);
        return Success.INSTANCE;
    }

    private boolean harmfulBlock() {
        BlockPos feet = route.world().feet();
        if (HunterHarmfulBlock.harms(route.world().state(feet))) return true;
        for (BlockPos floor : supportFootprint()) if (HunterHarmfulBlock.harms(route.world().state(floor))) return true;
        return false;
    }

    private boolean solidDryFloor() {
        for (BlockPos floor : supportFootprint()) {
            if (HunterRegearBox.floorFilled(route.world(), floor) && route.world().state(floor).getFluidState().isEmpty()) return true;
        }
        return false;
    }

    private List<BlockPos> supportFootprint() {
        Box box = route.world().client().player.getBoundingBox();
        BlockPos below = route.world().feet().down();
        List<BlockPos> floor = new ArrayList<>();
        for (BlockPos pos : BlockPos.iterate(BlockPos.ofFloored(box.minX, below.getY(), box.minZ), BlockPos.ofFloored(box.maxX, below.getY(), box.maxZ))) {
            if (box.intersects(new Box(pos.up()))) floor.add(pos.toImmutable());
        }
        return floor;
    }
}
