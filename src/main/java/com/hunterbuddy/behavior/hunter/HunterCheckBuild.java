package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.farmer.MissionJournal;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.PlaceBlock;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.SetValue;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.EquipmentTree;
import java.util.ArrayList;
import java.util.Set;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;

public final class HunterCheckBuild extends Decorator {
    private final HunterCheckContext check;

    public HunterCheckBuild(HunterCheckContext check) {
        super("hunter-check-build-ten-obsidian", new Deferred("hunter-build-frame-actions", () -> frame(check)));
        this.check = check;
    }

    @Override
    protected void onStart(TickContext ctx) { check.obsidianBeforeBuild = check.route.world.count(Items.OBSIDIAN); }

    @Override
    protected NodeResult onTick(TickContext ctx) { return child().execute(ctx); }

    private static Node frame(HunterCheckContext check) {
        var route = check.route;
        Key<BlockPos> key = new Key<>("hunter-frame-block", BlockPos.class, Scope.OWNER, false);
        var actions = new ArrayList<Node>();
        actions.add(EquipmentTree.prepareHeld(new InventoryLayout(route.world), stack -> stack.isOf(Items.OBSIDIAN), 6, route.outputs, new MissionJournal(1)));
        for (BlockPos pos : check.site.frame()) {
            actions.add(new SetValue<>(key, ctx -> pos));
            actions.add(new Timeout(100, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
                new PlaceBlock(key, stack -> stack.isOf(Items.OBSIDIAN), true, route.world, route.outputs))));
            actions.add(new InventoryMilestone("hunter-own-confirmed-frame-block", ctx -> {
                check.placed.add(pos); route.outputs.mining().trackTemporaryBlock(pos);
            }));
        }
        return new Sequence(check.site.corners() ? "hunter-place-frame-with-corners" : "hunter-place-cornerless-frame", actions.toArray(Node[]::new));
    }
}
