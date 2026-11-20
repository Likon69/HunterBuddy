package com.hunterbuddy.behavior.farmer.survey;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.farmer.mission.FarmerMissionContext;

public final class WaitForFarmerZone extends Node {
    private static final long PROOF_INTERVAL_MS = 60_000;
    private final FarmerMissionContext mission;
    private long provedAt;

    public WaitForFarmerZone(FarmerMissionContext mission) {
        super("wait-at-base-for-occupied-zone");
        this.mission = mission;
    }

    @Override
    protected void onStart(TickContext ctx) {
        if (mission.facts().waitUntil <= 0) {
            mission.facts().baseRequested = false;
            mission.facts().waitUntil = System.currentTimeMillis() + mission.settings().playerWaitMillis();
            mission.save(ctx, "waiting again at the supplied base without another visit");
        }
        provedAt = ctx.nowMs() - PROOF_INTERVAL_MS;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        long remaining = mission.facts().waitUntil - System.currentTimeMillis();
        if (remaining > 0) {
            if (ctx.nowMs() - provedAt >= PROOF_INTERVAL_MS) {
                provedAt = ctx.nowMs();
                ctx.progress("scheduled wait at base, zone occupied");
            }
            return new Running("zone occupied, remaining wait at base=" + remaining / 1000 + "s");
        }
        mission.facts().waitUntil = 0;
        mission.facts().waitAtBase = false;
        mission.facts().occupied.entrySet().removeIf(entry -> entry.getValue() <= System.currentTimeMillis());
        mission.save(ctx, "wait finished, selecting another site");
        return Success.INSTANCE;
    }
}
