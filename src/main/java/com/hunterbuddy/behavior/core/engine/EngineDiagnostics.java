package com.hunterbuddy.behavior.core.engine;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Recovery;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.core.runtime.TreeRoot;

import com.hunterbuddy.behavior.bot.BotStats;
import com.hunterbuddy.behavior.bot.BotStatus;
import com.hunterbuddy.behavior.hooks.HookEntry;
import com.hunterbuddy.behavior.hooks.TreeHooks;
import com.hunterbuddy.behavior.nodes.progress.UtilitySelector;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.trace.RingSink;
import com.hunterbuddy.behavior.trace.TraceEvent;
import java.util.ArrayList;
import java.util.List;

final class EngineDiagnostics {
    private final TickContext ctx;
    private final TreeHooks hooks;
    private final EngineBotSlot botSlot;
    private final EngineRoutines routines;
    private final RingSink ring;
    private long evidenceBaseline;
    private double tickMs;

    EngineDiagnostics(TickContext ctx, TreeHooks hooks, EngineBotSlot botSlot, EngineRoutines routines, RingSink ring) {
        this.ctx = ctx;
        this.hooks = hooks;
        this.botSlot = botSlot;
        this.routines = routines;
        this.ring = ring;
    }

    void markEvidenceBaseline() {
        evidenceBaseline = ctx.evidenceSequence();
    }

    void recordTick(long started) {
        tickMs = (System.nanoTime() - started) / 1_000_000.0;
    }

    EngineSnapshot snapshot(TreeRoot root, Recovery recovery) {
        Node tree = root.pausedNode() != null ? root.pausedNode() : recovery.active() ? recovery : hooks.build();
        Node active = deepest(tree);
        int actionRemaining = remaining(tree);
        List<TraceEvent> events = ring.snapshot();
        List<String> scoreLines = new ArrayList<>();
        scores(hooks.build(), scoreLines);
        return new EngineSnapshot(botSlot.bot() == null ? "none" : botSlot.bot().name(), root.state(), active == null ? "none" : active.hook().name(),
            active == null ? "none" : active.path(), botSlot.bot() == null ? new BotStatus("none", "none", 0) : botSlot.bot().status(),
            root.noProgressRemainingMs(), ctx.monitor().windowMs(), actionRemaining == Integer.MAX_VALUE ? 0 : actionRemaining, root.recoveryLevel(),
            ctx.leases().snapshot().size(), ctx.evidenceSequence() - evidenceBaseline, tickMs,
            events.subList(Math.max(0, events.size() - 5), events.size()), root.stopReport().orElse(null),
            routines.states(), botSlot.stats() == null ? BotStats.EMPTY : botSlot.stats().snapshot(), root.pauseCause(),
            ctx.gates().status(), ctx.outputs().alerts(), scoreLines);
    }

    List<String> why(TreeRoot root) {
        List<String> lines = new ArrayList<>();
        lines.add("Root=" + root.state() + " pause=" + root.pauseCause());
        root.stopReport().ifPresent(report -> lines.add("Stopped " + report.reason() + ": " + report.detail()));
        for (HookEntry entry : hooks.entries()) {
            lines.add(entry.hook() + " " + entry.owner() + " " + entry.guard().diagnostic(ctx));
            if (entry.guard().active()) break;
        }
        scores(hooks.build(), lines);
        lines.addAll(ctx.gates().status());
        ctx.leases().snapshot().forEach(lease -> lines.add("Lease " + lease.owner() + " " + lease.state() + " " + lease.resources()));
        return List.copyOf(lines);
    }

    private void scores(Node node, List<String> lines) {
        if (!(node.active() || node.suspended())) return;
        if (node instanceof UtilitySelector utility) utility.scores().forEach(score -> lines.add("Score " + score));
        node.children().forEach(child -> scores(child, lines));
    }

    private Node deepest(Node node) {
        if (!node.active()) return null;
        for (Node child : node.children()) {
            Node leaf = deepest(child);
            if (leaf != null) return leaf;
        }
        return node;
    }

    private int remaining(Node node) {
        if (!node.active()) return Integer.MAX_VALUE;
        int own = node instanceof Timeout timeout ? timeout.remainingTicks() : Integer.MAX_VALUE;
        for (Node child : node.children()) {
            if (child.active()) return Math.min(own, remaining(child));
        }
        return own;
    }
}
