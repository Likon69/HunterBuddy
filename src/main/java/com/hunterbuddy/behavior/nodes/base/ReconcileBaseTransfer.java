package com.hunterbuddy.behavior.nodes.base;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.farmer.BaseTransferFacts;
import com.hunterbuddy.behavior.mc.base.BaseTransferReceipt;
import com.hunterbuddy.behavior.mc.base.BaseVisitContext;
import com.hunterbuddy.behavior.mc.logistics.LogisticsInventory;

public final class ReconcileBaseTransfer extends Node {
    private final BaseVisitContext visit;

    public ReconcileBaseTransfer(BaseVisitContext visit) {
        super("reconcile-base-transfer-evidence");
        this.visit = visit;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        BaseTransferFacts facts = visit.facts.transfer;
        if (!facts.receipt.pending) {
            return Success.INSTANCE;
        }
        if (!visit.logistics.outputs.inventory().at(visit.position(facts.position))) {
            throw new IllegalStateException("wrong chest for reconciling the base transfer");
        }
        boolean playerUnchanged = LogisticsInventory.playerUnchanged(LogisticsInventory.decode(facts.receipt.player, 36,
            visit.logistics.world), LogisticsInventory.player(visit.logistics.world));
        boolean containerUnchanged = LogisticsInventory.equal(LogisticsInventory.decode(facts.receipt.contents, facts.size,
            visit.logistics.world), visit.logistics.outputs.inventory().containerContents());
        if (playerUnchanged && containerUnchanged) {
            facts.receipt.pending = false;
            visit.save(ctx, "transfer not applied: container unchanged and player totals conserved allowing meals");
        } else {
            BaseTransferReceipt.accept(ctx, visit);
        }
        return Success.INSTANCE;
    }
}
