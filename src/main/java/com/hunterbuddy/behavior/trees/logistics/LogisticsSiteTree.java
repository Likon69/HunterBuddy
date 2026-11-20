package com.hunterbuddy.behavior.trees.logistics;

import com.hunterbuddy.behavior.nodes.flow.TreeOperations;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.mc.logistics.LogisticsContext;
import com.hunterbuddy.behavior.nodes.logistics.ChooseLogisticsSite;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.logistics.PrepareLogisticsSite;
import com.hunterbuddy.behavior.nodes.logistics.ProtectionBuilder;
import com.hunterbuddy.behavior.nodes.logistics.RetryLogisticsSite;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;

public final class LogisticsSiteTree {
    private LogisticsSiteTree() {}

    public static Node build(LogisticsContext logistics) {
        return TreeOperations.unless("selected-site-valid-and-protected", logistics::protectedSite,
            new RetryLogisticsSite(logistics, new Sequence("choose-and-protect-location",
                new ChooseLogisticsSite(logistics), LogisticsOperations.prepare(logistics, InventoryLayout::silkPickaxe, 1),
                new Deferred("reach-location", () ->
                    logistics.facts.reusedShelter ? ShelterEntryTree.build(logistics)
                        : GroundTravel.build(logistics.facts.origin(), 2, logistics.baritone, logistics.outputs)),
                TreeOperations.unless("reuse-existing-shelter-space", () -> logistics.facts.reusedShelter,
                    new Deferred("prepare-location", () -> new PrepareLogisticsSite(
                        logistics.facts, logistics.world, logistics.baritone, logistics.outputs))),
                new Deferred("build-central-floor", () -> new ProtectionBuilder(logistics.facts, logistics.memory,
                    logistics.world, logistics.baritone, logistics.outputs, true, logistics.profile, logistics.mission)),
                new Deferred("reach-center", () ->
                    GroundTravel.build(logistics.facts.origin(), 0, logistics.baritone, logistics.outputs)),
                new Deferred("build-shelter", () -> new ProtectionBuilder(logistics.facts, logistics.memory,
                    logistics.world, logistics.baritone, logistics.outputs, false, logistics.profile, logistics.mission)))));
    }
}
