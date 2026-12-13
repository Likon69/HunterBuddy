package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterTraceBranch extends Action {
    private static final String NONE = "none";
    private final Node selector;
    private final Consumer<String> log;
    private String last = NONE;
    private final HunterRouteSession session;
    private final Supplier<String> emergency;
    private long revision;
    private String previousEmergency;
    private boolean outside;
    private boolean reported;

    public HunterTraceBranch(Node selector, Consumer<String> log, HunterRouteSession session, Supplier<String> emergency) {
        super("trace-pilot-branch");
        this.selector = selector;
        this.log = log;
        this.session = session;
        this.emergency = emergency;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        String now = selector.children().stream().filter(Node::active).map(Node::name).findFirst().orElse(NONE);
        if (!now.equals(last)) log.accept("PILOT_BRANCH from=" + last + " to=" + now);
        last = now;
        if (session.area() != null) traceEmergency(emergency.get(), BlockPos.ofFloored(ctx.sensors().x(), ctx.sensors().y(), ctx.sensors().z()));
        return new Running("tracing the active pilot branch");
    }

    private void traceEmergency(String reason, BlockPos feet) {
        if (revision != session.areaRevision()) {
            revision = session.areaRevision();
            previousEmergency = null;
            outside = false;
            reported = false;
        }
        String episode = previousEmergency == null ? reason : previousEmergency;
        boolean beyond = session.area().dimension() != session.dimension() || !session.area().contains(feet);
        if (episode != null && !reported && !outside && beyond) {
            log.accept("AREA_EXCEPTION reason=" + episode);
            reported = true;
        }
        if (reason == null) reported = false;
        previousEmergency = reason;
        outside = beyond;
    }
}
