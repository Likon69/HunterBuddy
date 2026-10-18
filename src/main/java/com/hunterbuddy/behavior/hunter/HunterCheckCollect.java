package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Composite;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.trees.GroundTravel;
import java.util.Comparator;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

public final class HunterCheckCollect extends Composite {
    private final HunterCheckContext check;
    private BlockPos target;
    private int missing;

    public HunterCheckCollect(HunterCheckContext check) {
        super("hunter-check-collect-obsidian", new Deferred("hunter-walk-to-obsidian-drop", () -> GroundTravel.withoutBreaking(drop(check), check.route.baritone, check.route.outputs)));
        this.check = check;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        var route = check.route;
        if (route.world.count(Items.OBSIDIAN) >= check.obsidianBeforeBuild
            && route.outputs.inventory().confirmedCount(stack -> stack.isOf(Items.OBSIDIAN)) >= check.obsidianBeforeBuild) return Success.INSTANCE;
        BlockPos next = drop(check);
        if (next == null) return ++missing > 100 ? fail(FailureCode.MISSING_ITEM, "frame mined but obsidian recovery was not confirmed")
            : new Running("waiting for obsidian drops and server inventory receipt");
        missing = 0;
        if (!next.equals(target)) {
            children().getFirst().halt(ctx, ExitReason.PREEMPTED);
            children().getFirst().resetMemory(); target = next;
        }
        NodeResult result = children().getFirst().execute(ctx);
        if (!(result instanceof Success)) return result;
        children().getFirst().resetMemory();
        return new Running("collecting remaining frame drops");
    }

    private static BlockPos drop(HunterCheckContext check) {
        var world = check.route.world;
        return world.client().world.getEntitiesByClass(ItemEntity.class, new Box(check.site.origin()).expand(8),
            entity -> entity.isAlive() && entity.getStack().isOf(Items.OBSIDIAN)).stream()
            .filter(entity -> world.loaded(entity.getBlockPos()) && world.state(entity.getBlockPos()).isAir()
                && world.state(entity.getBlockPos().up()).isAir() && world.state(entity.getBlockPos().down()).isFullCube(world.client().world, entity.getBlockPos().down())
                && HunterPortalSite.dry(world, entity.getBlockPos()))
            .min(Comparator.comparingDouble(entity -> entity.squaredDistanceTo(world.client().player))).map(ItemEntity::getBlockPos).orElse(null);
    }
}
