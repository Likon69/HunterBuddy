package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class HunterTraceResult extends Decorator {
    private final String label;
    private final Supplier<String> detail;
    private final Consumer<String> log;
    private String last = "";

    public HunterTraceResult(String label, Supplier<String> detail, Node child, Consumer<String> log) {
        super("trace-result(" + label + ")", child);
        this.label = label;
        this.detail = detail;
        this.log = log;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (result instanceof Running) return result;
        String outcome = result instanceof Failure failure ? "failed code=" + failure.code() + " reason=" + failure.reason() : "succeeded";
        String line = label + " " + detail.get() + " " + outcome;
        if (!line.equals(last)) log.accept(line);
        last = line;
        return result;
    }
}
