package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.farmer.MissionJournal;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.nodes.BreakBlock;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.SetValue;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.EquipmentTree;
import com.hunterbuddy.behavior.trees.GroundTravel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.math.BlockPos;

public final class HunterCheckCleanup extends Decorator {
    private final HunterCheckContext check;

    public HunterCheckCleanup(HunterCheckContext check) {
        super("hunter-check-cleanup-own-frame", new Deferred("hunter-build-cleanup-actions", () -> cleanup(check)));
        this.check = check;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) { return child().execute(ctx); }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) {
        if (check.toolHeld) { check.route.outputs.mining().releaseTool(); check.toolHeld = false; }
    }

    private static Node cleanup(HunterCheckContext check) {
        if (check.placed.isEmpty()) return new Condition("hunter-reused-portal-needs-no-cleanup", sensors -> true);
        var route = check.route;
        var actions = new ArrayList<Node>();
        actions.add(GroundTravel.withoutBreaking(check.site.stand(), route.baritone, route.outputs));
        actions.add(EquipmentTree.prepareHeld(new InventoryLayout(route.world), stack -> stack.isIn(ItemTags.PICKAXES)
            && stack.isSuitableFor(Blocks.OBSIDIAN.getDefaultState()) && stack.getMaxDamage() - stack.getDamage() > 10, 5, route.outputs, new MissionJournal(1)));
        Key<BlockPos> key = new Key<>("hunter-own-frame-break", BlockPos.class, Scope.OWNER, false);
        var blocks = new ArrayList<>(check.placed);
        Collections.reverse(blocks);
        for (BlockPos pos : blocks) {
            actions.add(new Condition("hunter-confirm-own-frame-unchanged", sensors -> route.world.loaded(pos)
                && (route.world.state(pos).isAir() || route.world.state(pos).isOf(Blocks.OBSIDIAN))));
            actions.add(new SetValue<>(key, ctx -> pos));
            actions.add(new Timeout(300, new WithLease(Set.of(Resource.MINING, Resource.SLOT, Resource.LOOK), LeasePolicy.WAIT,
                new Sequence("hunter-mine-own-block-with-harvesting-tool", new InventoryMilestone("hunter-authorize-only-own-frame-block", ctx -> {
                    route.outputs.mining().trackTemporaryBlock(pos); route.outputs.mining().holdTool(pos, 5); check.toolHeld = true;
                }), new BreakBlock(key, false, route.world, route.outputs), new InventoryMilestone("hunter-release-frame-tool", ctx -> {
                    route.outputs.mining().releaseTool(); check.toolHeld = false;
                })))));
            actions.add(new InventoryMilestone("hunter-forget-recovered-frame-block", ctx -> route.outputs.mining().forgetTemporaryBlock(pos)));
        }
        actions.add(new HunterCheckCollect(check));
        actions.add(new InventoryMilestone("hunter-source-portal-removed", ctx -> {
            route.runtime.forgetSourcePortal(check);
            check.flags.add("FRAME_RECOVERED");
        }));
        return new Sequence("hunter-mine-and-recover-ten-own-blocks", actions.toArray(Node[]::new));
    }
}
