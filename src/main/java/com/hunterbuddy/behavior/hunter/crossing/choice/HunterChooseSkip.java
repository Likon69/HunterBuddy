package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalMaterials;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;

public class HunterChooseSkip extends Action {
    private final HunterRoute route;

    public HunterChooseSkip(HunterRoute route) { this("choose-skip", route); }

    protected HunterChooseSkip(String name, HunterRoute route) { super(name); this.route = route; }

    protected HunterNode chosen() {
        HunterNode node = route.skipMemory().best();
        return node != null ? node : route.skipMemory().lateBest();
    }

    protected boolean atOnce() { return false; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (route.crossingRun().skipSelected()) return Success.INSTANCE;
        try {
            HunterNode node = chosen();
            if (node == null) return fail(FailureCode.NO_OPTION, "no unexplored portal skip in the current dimension");
            String tools = HunterPortalMaterials.toolsRefusal(route.player());
            String refusal = tools == null ? HunterPortalMaterials.refusal(route.player(), route.settings()) : tools;
            if (refusal != null) {
                route.crossingRun().crossingHold().noteCrossingRefused(true);
                route.crossingRun().crossingHold().noteCrossingRefusal(refusal);
                if (tools == null && !route.regear().obsidianExhausted()) route.regear().request(ctx, refusal);
                route.runtime().log("SKIP_REFUSED node=" + node.id() + " dim=" + node.dimension() + " reason=" + refusal);
                return Success.INSTANCE;
            }
            HunterCheckPoint point = new HunterCheckPoint(node.x(), route.player().feet().getY(), node.z());
            route.crossingRun().selectSkip(new HunterCheckContext(route, node, point));
            route.runtime().log("SKIP_SELECTED kind=" + node.kind() + " node=" + node.id() + " dim=" + node.dimension()
                + " distance=" + route.navigation().distance(HunterCell.key(node.chunkX(), node.chunkZ())) + " late=" + node.late() + " now=" + atOnce());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
