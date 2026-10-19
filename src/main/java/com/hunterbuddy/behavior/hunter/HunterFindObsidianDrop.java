package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.Comparator;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

public final class HunterFindObsidianDrop extends Action {
    private final HunterCheckContext check;
    private int missing;

    public HunterFindObsidianDrop(HunterCheckContext check) {
        super("find-obsidian-drop"); this.check = check;
        limit(check.route.settings.integer("portal-cleanup-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) { missing = 0; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var world = check.route.world;
            BlockPos next = check.obsidianRestored() ? world.feet() : world.client().world.getEntitiesByClass(ItemEntity.class,
                new Box(check.site.origin()).expand(8), entity -> entity.isAlive() && entity.getStack().isOf(Items.OBSIDIAN)).stream()
                .filter(entity -> world.loaded(entity.getBlockPos()) && world.state(entity.getBlockPos()).isAir()
                    && world.state(entity.getBlockPos().up()).isAir() && world.state(entity.getBlockPos().down()).isFullCube(world.client().world, entity.getBlockPos().down())
                    && HunterPortalSite.dry(world, entity.getBlockPos()))
                .min(Comparator.comparingDouble(entity -> entity.squaredDistanceTo(world.client().player))).map(ItemEntity::getBlockPos).orElse(null);
            if (next == null) return ++missing > 100 ? fail(FailureCode.MISSING_ITEM, "frame mined but obsidian recovery was not confirmed")
                : new Running("waiting for obsidian drops and server inventory receipt");
            if (!next.equals(check.dropTarget)) ctx.progress("hunter obsidian drop located");
            check.dropTarget = next;
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
