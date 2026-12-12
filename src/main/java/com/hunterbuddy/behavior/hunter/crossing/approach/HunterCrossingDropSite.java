package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterNotePlacedBlock;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirAnchorTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterCavity;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropPhysics;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropSite;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterRescuedCut;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterAirborneDanger;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import java.util.function.Function;
import net.minecraft.util.math.BlockPos;

final class HunterCrossingDropSite implements HunterDropSite {
    static final int CUT_HEADROOM_BLOCKS = 8;
    private final HunterCheckContext check;
    private int headroomRefusedAttempt = -1;

    HunterCrossingDropSite(HunterCheckContext check) { this.check = check; }

    @Override
    public boolean dropColumnAllowed(Sensors sensors) {
        BlockPos drop = HunterDropPhysics.catchCell(sensors);
        return HunterCrossingSiteRule.onTrail(check, drop.getX(), drop.getZ());
    }

    @Override
    public boolean cutReady(Sensors sensors) {
        boolean unsafeToCut = (check.reused().present() || !check.aim().chosen() || check.aim().cutCaughtByLava() || !sensors.gliding() || !cutSafe(sensors));
        if (unsafeToCut || !HunterRescuedCut.allowed(check.drop().rescues(check.aim().attemptNumber()), sensors, HunterAirborneDanger.groundDistance(check.route().world(), sensors))) return false;
        boolean ready = ready(HunterCrossingSiteRule.flightRule(check, sensors.x(), sensors.z()) != HunterCrossingSiteRule.CutRule.NONE, dropColumnAllowed(sensors), HunterAirAnchorTree.noLavaBelow(check.route()));
        return ready && headroomFree(sensors);
    }

    private boolean headroomFree(Sensors sensors) {
        BlockPos platform = HunterDropPhysics.predict(sensors).cell();
        int free = HunterCavity.freeAbove(check.route().world(), platform.up(), CUT_HEADROOM_BLOCKS);
        if (free >= CUT_HEADROOM_BLOCKS) return true;
        int attempt = check.aim().attemptNumber();
        if (headroomRefusedAttempt != attempt) {
            headroomRefusedAttempt = attempt;
            check.route().runtime().log("CUT_REFUSED_HEADROOM check=" + check.id() + " cell=" + platform.toShortString() + " freeAbove=" + free + " needed=" + CUT_HEADROOM_BLOCKS);
        }
        return false;
    }

    static boolean ready(boolean cutSite, boolean onTrail, boolean noLavaBelow) { return cutSite && onTrail && noLavaBelow; }

    @Override
    public boolean crossing() { return true; }

    @Override
    public boolean cutSafe(Sensors sensors) {
        return HunterGroundBelow.cutForCrossing(check.route().world(), sensors, check.route().settings().integer("lava-anchor-margin"), check.overWater());
    }

    @Override
    public boolean existingSupport() { return false; }

    @Override
    public Node standOnExistingSupport() { return new Succeed(); }

    @Override
    public Function<Key<BlockPos>, Node> noteAnchor() {
        return key -> new Sequence("note-crossing-anchor", new HunterNotePlacedBlock(check, key), new HunterNoteStanding(check, key));
    }
}
