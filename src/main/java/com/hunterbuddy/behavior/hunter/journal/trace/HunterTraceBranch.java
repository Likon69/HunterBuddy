package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.function.Consumer;

public final class HunterTraceBranch extends Action {
    private static final String NONE = "none";
    private final Node selector;
    private final Consumer<String> log;
    private String last = NONE;

    public HunterTraceBranch(Node selector, Consumer<String> log) {
        super("trace-pilot-branch");
        this.selector = selector;
        this.log = log;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        String now = selector.children().stream().filter(Node::active).map(Node::name).findFirst().orElse(NONE);
        if (!now.equals(last)) log.accept("PILOT_BRANCH from=" + last + " to=" + now);
        last = now;
        return new Running("tracing the active pilot branch");
    }
}
