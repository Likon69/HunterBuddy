package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TargetPoint;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.regear.site.HunterBoxTree;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.SetValue;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.nodes.navigation.WalkTowards;
import com.hunterbuddy.behavior.nodes.recovery.Retry;
import com.hunterbuddy.behavior.nodes.progress.ProgressGuard;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.world.PlaceBlock;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;

public final class HunterArrivalFooting {
    private static final int PLACE_TICKS = 100;
    private static final int PLACE_ATTEMPTS = 3;
    private static final int WALK_TICKS = 100;
    private static final double STAND_RADIUS = 0.3;
    private static final double WALK_MIN_GAIN = 0.2;
    private static final int WALK_WINDOW_TICKS = 40;

    private final HunterCheckContext check;
    private HunterFootingCell cell;
    private boolean active;

    public HunterArrivalFooting(HunterCheckContext check) {
        this.check = check;
    }

    public boolean needed() {
        HunterRoute route = check.route();
        if (active) return true;
        if (HunterArrivalPortalKind.hunterReason(route) == null) return false;
        HunterPortalShape shape = HunterPortalShape.nearby(route.world(), route.world().feet());
        if (shape == null || !shape.contains(route.world().feet())) return false;
        cell = HunterFootingCell.find(route.world(), shape, route.player().x(), route.player().z());
        return cell != null;
    }

    public Node build() {
        HunterRoute route = check.route();
        Key<BlockPos> block = new Key<>("hunter-arrival-footing", BlockPos.class, Scope.OWNER, false);
        Key<TargetPoint> stand = new Key<>("hunter-arrival-stand", TargetPoint.class, Scope.OWNER, false);
        return new Sequence("place-obsidian-beside-the-frame", HunterBoxTree.obsidianReady(route),
            new SetValue<>(block, ctx -> begin()),
            new Retry(PLACE_ATTEMPTS, 0, new Timeout(PLACE_TICKS, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
                PlaceBlock.boxAgainstAir(block, stack -> stack.isOf(Items.OBSIDIAN), route.world(), route.outputs())))),
            new SetValue<>(stand, ctx -> new TargetPoint(cell.stand().getX() + 0.5, cell.stand().getY(), cell.stand().getZ() + 0.5)),
            new Timeout(WALK_TICKS, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
                new ProgressGuard(sensors -> -Math.hypot(sensors.x() - (cell.stand().getX() + 0.5), sensors.z() - (cell.stand().getZ() + 0.5)), WALK_MIN_GAIN, WALK_WINDOW_TICKS,
                    new WalkTowards(stand, STAND_RADIUS, route.world(), route.outputs())))),
            new SetValue<>(block, ctx -> finish()));
    }

    private BlockPos begin() {
        active = true;
        check.route().runtime().log("ARRIVAL_FOOTING placed=true side=" + cell.sideLetter());
        return cell.block();
    }

    private BlockPos finish() {
        active = false;
        return cell.block();
    }
}
