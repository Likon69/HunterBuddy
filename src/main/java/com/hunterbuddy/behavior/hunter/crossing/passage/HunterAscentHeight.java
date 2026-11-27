package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.progress.EvidenceKind;
import com.hunterbuddy.behavior.core.progress.ProgressEvidence;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Outputs;

final class HunterAscentHeight extends Action {
    private final HunterAscentRun run;
    private final Outputs outputs;
    private final WorldReader world;

    HunterAscentHeight(HunterAscentRun run, Outputs outputs, WorldReader world) {
        super("observe-ascent-height");
        this.run = run;
        this.outputs = outputs;
        this.world = world;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (run.observeHeight(ctx.sensors().y(), outputs.nativeTick())) ctx.progress(new ProgressEvidence(EvidenceKind.MILESTONE, 1, "ascent-height"));
        run.notePinned(outputs.nativeTick(), world);
        run.noteClimb(world, outputs.nativeTick());
        run.noteSurface(world);
        return new Running("observing the height reached");
    }
}
