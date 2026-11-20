package com.hunterbuddy.behavior.nodes.logistics;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.farmer.LogisticsFacts;
import com.hunterbuddy.behavior.mc.logistics.LogisticsContext;
import com.hunterbuddy.behavior.mc.logistics.LogisticsSite;
import com.hunterbuddy.behavior.mc.logistics.ProtectionRegistry;
import net.minecraft.util.math.BlockPos;

public final class ChooseLogisticsSite extends Node {
    private final LogisticsContext logistics;

    public ChooseLogisticsSite(LogisticsContext logistics) {
        super("choose-location");
        this.logistics = logistics;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        LogisticsFacts facts = logistics.facts;
        if (facts.site != null) return Success.INSTANCE;
        facts.zone = logistics.zones.get().corners().stream().map(LogisticsFacts::coordinates).toList();
        facts.siteAttempts = Math.clamp(facts.siteAttempts, 0, LogisticsSite.MAX_ATTEMPTS);
        if (facts.siteAttempts == LogisticsSite.MAX_ATTEMPTS) return fail(FailureCode.NO_OPTION, "logistics site attempts exhausted");
        BlockPos pos = facts.siteAttempts == 0 ? ProtectionRegistry.last(ctx, logistics.mission, facts) : null;
        facts.reusedShelter = pos != null && LogisticsSite.inside(pos, facts.activeZone())
            && pos.getSquaredDistance(logistics.world.feet()) <= 48 * 48;
        if (!facts.reusedShelter) pos = LogisticsSite.choose(logistics.world, facts.activeZone(), facts.siteAttempts);
        if (pos == null) return fail(FailureCode.NO_OPTION, "no remaining shelter site or platform inside the zone");
        facts.site = LogisticsFacts.coordinates(pos);
        logistics.mission.equipment(ctx, "logistics-chest", "");
        logistics.restore(ctx);
        logistics.save(ctx, (facts.reusedShelter ? "shelter reused at=" : "shelter selected at=") + pos.toShortString());
        return Success.INSTANCE;
    }
}
