package com.hunterbuddy.behavior.farmer.mining;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.farmer.zones.FarmerZoneLookup;
import com.hunterbuddy.behavior.farmer.survey.PatchMeasurement;
import java.util.Comparator;
import net.minecraft.util.math.BlockPos;

public final class FinishMineSite extends Node {
    private final MineSiteContext mine;

    public FinishMineSite(MineSiteContext mine) {
        super("persist-mining-result-after-return");
        this.mine = mine;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (mine.facts() == null) return fail(FailureCode.REFUSED, mine.failure());
        if (mine.facts().pending() != null) {
            BlockPos pending = BlockPos.fromLong(mine.facts().pending());
            boolean loaded = mine.world().loaded(pending);
            boolean present = loaded && !mine.world().cleared(pending);
            if (!present && mine.facts().broken()) {
                mine.loseBlock(ctx, "uncollected mining drop closed on retreat at " + pending.toShortString());
            } else mine.closeBlock(ctx, !loaded ? "unconfirmed mining target rejected on retreat: chunk unavailable at " + pending.toShortString()
                : present ? "mining target rejected on retreat: block remains at " + pending.toShortString()
                : "unconfirmed empty mining cell skipped on retreat at " + pending.toShortString());
            if (present || !loaded) mine.work().rejectBlock(pending);
        }
        mine.facts().confirmExit();
        mine.work().discardBlocks(point -> mine.world().loaded(point) && !mine.profile().blocks().contains(mine.world().state(point).getBlock()));
        mine.site().finishMining(mine);
        if (mine.facts().exited()) {
            BlockPos next = mine.work().blocks().stream().filter(point -> mine.world().loaded(point)
                && mine.recordedZone().containsWithMargin(point.getX() + 0.5, point.getZ() + 0.5, FarmerZoneLookup.TARGET_MARGIN))
                .filter(point -> PatchMeasurement.exposed(point, mine.world()))
                .min(Comparator.comparingDouble(point -> point.getSquaredDistance(mine.world().feet()))).orElse(null);
            if (next != null) {
                var zone = mine.knowledge().zone(mine.recordedZone(), mine.profile());
                zone.forgetSite(Long.toString(mine.site().seed().asLong()));
                mine.site().relocateSeed(next);
                zone.rememberSite(Long.toString(next.asLong()), mine.site());
            }
        }
        mine.knowledge().saveNow(ctx);
        mine.save(ctx, "mine-site returned, mined=" + mine.facts().mined() + ", excavated=" + mine.facts().excavated()
            + ", lost=" + mine.facts().lostBlocks().size());
        if (!mine.failure().isEmpty() && mine.facts().outcome().isEmpty()) return fail(FailureCode.UNREACHABLE, mine.failure());
        return Success.INSTANCE;
    }
}
