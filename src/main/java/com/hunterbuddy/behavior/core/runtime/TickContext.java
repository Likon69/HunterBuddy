package com.hunterbuddy.behavior.core.runtime;

import com.hunterbuddy.behavior.bot.BotStats;
import com.hunterbuddy.behavior.hooks.Hook;
import com.hunterbuddy.behavior.resource.Leases;
import com.hunterbuddy.behavior.resource.LegacyGates;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.trace.Kind;
import com.hunterbuddy.behavior.trace.Trace;
import com.hunterbuddy.behavior.trace.TraceEvent;
import com.hunterbuddy.behavior.trace.TraceReasons;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import com.hunterbuddy.behavior.core.progress.EvidenceKind;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.progress.ProgressEvidence;
import com.hunterbuddy.behavior.core.progress.ProgressPolicy;

public final class TickContext {
    public static final Key<String> CURRENT_TARGET = new Key<>("current-target", String.class, Scope.OWNER, false);
    private final Clock clock;
    private final Blackboard blackboard;
    private final Leases leases;
    private final Outputs outputs;
    private final LegacyGates gates = new LegacyGates();
    private final Trace trace;
    private final ProgressMonitor monitor;
    private final UtilityFailures utilityFailures;
    private final TransitionLedger transitions = new TransitionLedger();
    private final BudgetLedger budgets = new BudgetLedger();
    private final Series series = new Series();
    private Sensors sensors;
    private Node current;
    private long evidenceSequence;
    private StopHandler stopHandler;
    private int monitorDepth;
    private boolean idleAnnounced;
    private String pluginOwner;
    private BotStats botStats;
    private Hook executedHook;
    private int landingDepth;
    private Consumer<String> checkpointHandler = owner -> {};

    void checkpointHandler(Consumer<String> handler) { checkpointHandler = Objects.requireNonNull(handler); }

    public void checkpoint(String owner) {
        if (owner == null || !owner.startsWith("bot:")) throw new IllegalArgumentException("checkpoint needs a bot owner");
        checkpointHandler.accept(owner);
    }

    public TickContext(Clock clock, Blackboard blackboard, Leases leases, Trace trace, ProgressPolicy policy) {
        this.clock = Objects.requireNonNull(clock);
        this.blackboard = Objects.requireNonNull(blackboard);
        this.leases = Objects.requireNonNull(leases);
        outputs = new Outputs(leases, this::owner);
        this.trace = Objects.requireNonNull(trace);
        monitor = new ProgressMonitor(Objects.requireNonNull(policy));
        utilityFailures = new UtilityFailures(blackboard);
    }

    public void begin(Sensors sensors) {
        Objects.requireNonNull(sensors);
        if (this.sensors != null && (!this.sensors.dimensionKey().equals(sensors.dimensionKey())
            || this.sensors.worldId() != sensors.worldId() || this.sensors.playerId() != sensors.playerId())) monitor.resetSamples();
        this.sensors = sensors;
        outputs.begin(tick());
        current = null;
        executedHook = null;
        monitor.observeSetbacks(tick(), sensors.setbacks());
        series.sample(tick(), sensors, monitor.samplesValid(tick()));
    }

    public void end() {
        current = null;
        trace.publish();
    }

    Node enter(Node node) {
        Node previous = current;
        current = node;
        if (node instanceof com.hunterbuddy.behavior.nodes.flight.Landing) landingDepth++;
        return previous;
    }

    void leave(Node previous) {
        if (current instanceof com.hunterbuddy.behavior.nodes.flight.Landing) landingDepth--;
        current = previous;
    }

    public boolean landing() { return landingDepth > 0; }

    void executed(Hook hook) {
        executedHook = hook;
    }

    public Hook executedHook() {
        return executedHook;
    }

    void botStats(BotStats stats) {
        botStats = stats;
    }

    public void targetCompleted(boolean success) {
        if (botStats != null) botStats.targetCompleted(success);
    }

    public NodeResult executeMonitor(Node node) {
        monitorDepth++;
        try {
            return node.execute(this);
        } finally {
            monitorDepth--;
        }
    }

    boolean monitoring() {
        return monitorDepth > 0;
    }

    public void event(Node node, Kind kind, FailureCode code, String reason, String detail) {
        trace.emit(new TraceEvent(tick(), nowMs(), node.hook(), node.owner(), node.path(), kind, code, reason, detail));
    }

    public void announceIdle(Node node, Consumer<String> alert) {
        if (idleAnnounced) return;
        idleAnnounced = true;
        event(node, Kind.RECOVERY, null, TraceReasons.SAFE_IDLE, "leases=0");
        alert.accept("SafeIdle: resources released");
    }

    public void endIdlePeriod() {
        idleAnnounced = false;
    }

    public void progress(String reason) {
        progress(new ProgressEvidence(EvidenceKind.MILESTONE, 1, reason));
    }

    public boolean progress(ProgressEvidence evidence) {
        if (pluginAccess()) throw new IllegalStateException("Plugins cannot report progress evidence");
        if (current == null) throw new IllegalStateException("progress outside node execution");
        boolean accepted = monitor.accept(tick(), evidence);
        event(current, Kind.PROGRESS, null, evidence.reason(), "kind=" + evidence.kind() + " accepted=" + accepted
            + (!monitor.samplesValid(tick()) ? " rejected=setback" : ""));
        if (accepted) {
            transitions.progress();
            evidenceSequence++;
            if (botStats != null) botStats.evidence(evidence);
        }
        return accepted;
    }

    public String owner() {
        if (pluginOwner != null) return pluginOwner;
        if (current == null) throw new IllegalStateException("owner outside node execution");
        return current.owner();
    }

    public long tick() {
        return clock.tick();
    }

    public long nowMs() {
        return clock.nowMs();
    }

    public Clock clock() {
        return clock;
    }

    public Sensors sensors() {
        return Objects.requireNonNull(sensors, "tick has not begun");
    }

    public Blackboard bb() {
        return blackboard;
    }

    public Leases leases() {
        if (pluginAccess()) throw new IllegalStateException("Plugins cannot access resource leases");
        return leases;
    }

    public Outputs outputs() {
        if (pluginAccess()) throw new IllegalStateException("Plugins cannot access outputs");
        return outputs;
    }

    public LegacyGates gates() {
        if (pluginAccess()) throw new IllegalStateException("Plugins cannot control legacy gates");
        return gates;
    }

    public <T> T plugin(String owner, Supplier<T> work) {
        Objects.requireNonNull(work);
        if (owner == null || !owner.startsWith("plugin:") || owner.substring(7).isBlank()) {
            throw new IllegalArgumentException("invalid plugin owner");
        }
        String previous = pluginOwner;
        pluginOwner = owner;
        try {
            return work.get();
        } finally {
            pluginOwner = previous;
        }
    }

    private boolean pluginAccess() {
        return pluginOwner != null || current != null && current.owner().startsWith("plugin:");
    }

    public ProgressMonitor monitor() {
        return monitor;
    }

    public Series series() {
        return series;
    }

    public void goalDistance(String target, double distance) {
        if (pluginAccess()) throw new IllegalStateException("Plugins cannot report goal distance");
        series.sample(tick(), sensors(), monitor.samplesValid(tick()));
        series.distance(target, distance);
    }

    void resetSeries() {
        series.reset();
        series.sample(tick(), sensors(), monitor.samplesValid(tick()));
    }

    public UtilityFailures utilityFailures() {
        return utilityFailures;
    }

    public TransitionLedger transitions() {
        return transitions;
    }

    public BudgetLedger budgets() {
        return budgets;
    }

    public long evidenceSequence() {
        return evidenceSequence;
    }

    public void stopReportHandler(BiConsumer<ExitReason, String> handler) {
        Objects.requireNonNull(handler);
        stopReportHandler((reason, detail, disconnect) -> handler.accept(reason, detail));
    }

    public void stopReportHandler(StopHandler handler) {
        stopHandler = Objects.requireNonNull(handler);
    }

    public void stopBot(String reason) {
        stopBot(ExitReason.STOPPED, reason);
    }

    public void stopBot(ExitReason reason, String detail) {
        stopBot(reason, detail, false);
    }

    public void stopBot(ExitReason reason, String detail, boolean disconnect) {
        if (stopHandler == null) throw new IllegalStateException("no bot stop handler installed");
        stopHandler.accept(Objects.requireNonNull(reason), Objects.requireNonNull(detail), disconnect);
    }

    @FunctionalInterface
    public interface StopHandler {
        void accept(ExitReason reason, String detail, boolean disconnect);
    }
}
