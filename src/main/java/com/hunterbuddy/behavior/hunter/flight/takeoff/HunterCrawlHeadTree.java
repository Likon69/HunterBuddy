package com.hunterbuddy.behavior.hunter.flight.takeoff;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.world.BreakBlock;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;

public final class HunterCrawlHeadTree {
    private static final Key<BlockPos> HEAD = new Key<>("hunter-crawl-head", BlockPos.class, Scope.OWNER, false);
    private static final int BREAK_TICKS = 300;

    private HunterCrawlHeadTree() {}

    public static Node clear(FlightPlan plan, Consumer<String> log, HunterTakeoffOwner takeoff) {
        HunterCrawlHead head = new HunterCrawlHead(plan, log, takeoff);
        Node clearing = new Sequence("break-the-block-over-the-head",
            new InventoryMilestone("claim-head-block", ctx -> ctx.bb().set(ctx.owner(), HEAD, head.claim())),
            new Timeout(BREAK_TICKS, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK, Resource.MINING, Resource.SLOT),
                LeasePolicy.WAIT, new BreakBlock(HEAD, true, plan.world(), plan.outputs()))),
            new InventoryMilestone("note-head-cleared", ctx -> head.noteCleared()));
        return new Guard(new Condition("crawling-under-a-block", head::due), new Selector("clear-head-or-carry-on", clearing, new Succeed()))
            .stayWhile(new Condition("until-finished", sensors -> true));
    }
}
