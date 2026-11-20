package com.hunterbuddy.behavior.trees.base;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.mc.base.BaseVisitContext;
import com.hunterbuddy.behavior.mc.mission.FarmerMissionContext;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.flow.Sequence;

public final class FarmerBaseTree {
    private FarmerBaseTree() {}

    public static Node build(FarmerMissionContext mission) {
        BaseVisitContext visit = new BaseVisitContext(mission.step, mission.profile, () -> mission.zone,
            mission.settings, mission.world, mission.baritone, mission.outputs, mission.journal);
        return new Sequence("deliver-and-restock-in-one-visit",
            BaseVisitTree.build(visit),
            new InventoryMilestone("base-return-confirmed", ctx -> {
                mission.tick = ctx;
                mission.facts.baseRequested = false;
                if (mission.facts.waitAtBase) {
                    mission.facts.waitUntil = System.currentTimeMillis() + mission.settings.playerWaitMillis();
                }
                mission.journal.equipment(ctx, "logistics-facts", "");
                mission.save(ctx, "single visit completed: deliveries and stocks confirmed");
            }));
    }
}
