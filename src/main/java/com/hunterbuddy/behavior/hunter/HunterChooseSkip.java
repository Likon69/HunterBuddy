package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public class HunterChooseSkip extends Action {
    private final HunterRoute route;

    public HunterChooseSkip(HunterRoute route) { this("choose-skip", route); }

    protected HunterChooseSkip(String name, HunterRoute route) { super(name); this.route = route; }

    protected HunterNode chosen() {
        HunterNode node = route.skipMemory.best();
        return node != null ? node : route.skipMemory.lateBest();
    }

    protected boolean atOnce() { return false; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterNode node = chosen();
            if (node == null) return fail(FailureCode.NO_OPTION, "no unexplored portal skip in the current dimension");
            String tools = HunterPortalMaterials.toolsRefusal(route);
            String refusal = tools == null ? HunterPortalMaterials.refusal(route) : tools;
            if (refusal != null) {
                route.crossingRefused = true;
                route.crossingRefusal = refusal;
                if (tools == null && !route.regear.obsidianExhausted) route.regear.request(ctx, refusal);
                route.runtime.log("SKIP_REFUSED node=" + node.id + " dim=" + node.dimension + " reason=" + refusal);
                return Success.INSTANCE;
            }
            HunterCheckPoint point = new HunterCheckPoint(node.x(), route.player.feet().getY(), node.z());
            route.skip = new HunterCheckContext(route, node, point);
            route.openPortalCorridor(node);
            route.runtime.log("SKIP_SELECTED kind=" + node.kind + " node=" + node.id + " dim=" + node.dimension
                + " distance=" + route.distance(HunterCell.key(node.chunkX, node.chunkZ)) + " late=" + node.late + " now=" + atOnce());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
