package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterReusedPortalTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAnchorSupport;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterTravelTree;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import net.minecraft.core.BlockPos;

public final class HunterResumeFrameSupport {
    private HunterResumeFrameSupport() {}

    public static boolean available(HunterCheckContext check) {
        BlockPos support = check.platform().cell();
        return due(!check.noFrameBlockPlaced(), support, check.route().world().feet()) && HunterAnchorSupport.solidStand(check.route().world(), support.above());
    }

    static boolean due(boolean frameStarted, BlockPos support, BlockPos feet) { return frameStarted && support != null && !HunterHoldOnSupport.onSupport(feet, support); }

    public static Node build(HunterCheckContext check) {
        return new Sequence("return-to-the-partly-built-frame",
            new InventoryMilestone("note-frame-support-recovery", ctx -> check.route().runtime().log("FRAME_SUPPORT_RECOVERY check=" + check.id()
                + " keptBlocks=" + check.portalState().placed().size())),
            new Timeout(HunterReusedPortalTree.REACH_TICKS, HunterTravelTree.supportLanding(check)),
            new Timeout(HunterReusedPortalTree.REACH_TICKS, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
                new HunterStepOnto(check, () -> check.platform().cell().above()))),
            new InventoryMilestone("note-frame-support-resumed", ctx -> check.route().runtime().log("FRAME_SUPPORT_RESUMED check=" + check.id()
                + " keptBlocks=" + check.portalState().placed().size())));
    }
}
