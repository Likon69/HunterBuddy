package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.crossing.choice.HunterShadow;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkip;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterArrival;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterStopWidth;
import java.util.ArrayList;
import java.util.List;

public final class HunterNode {
    private final String id;
    private final String portalFrame;
    private final HunterDimension dimension;
    private final int chunkX;
    private final int chunkZ;
    private final Kind kind;
    private final Square square;
    private final int side;
    private final ChunkEra era;
    private List<String> segments;
    private final long firstSeenAt;
    private long seenAt;
    private double score;
    private List<String> reasons = new ArrayList<>();
    private HunterShadow shadow;
    private String decision = "OBSERVE";
    private String announced = "";
    private double isolation;
    private int knownPerimeter;
    private int squareMinX;
    private int squareMinZ;
    private int slack;
    private boolean measured;
    private HunterArrival arrival;
    private boolean noPlayerTrace;
    private boolean inspected;
    private boolean late;
    private boolean confirmedEnd;
    private boolean lostEnd;
    private Skip skip;
    public static final String USER_FRAME = "user:";
    private transient long queuedAt;
    private transient HunterNodeEvaluation evaluation;

    private transient HunterStopWidth stopWidth;

    public HunterNode(HunterDimension dimension, int chunkX, int chunkZ, Kind kind, Square square,
                      int side, ChunkEra era, List<String> segments, long now) {
        this.dimension = dimension;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.kind = kind;
        this.square = square;
        this.side = side;
        this.era = era;
        this.segments = List.copyOf(segments);
        firstSeenAt = now;
        seenAt = now;
        portalFrame = null;
        id = kind + ":" + square + ":" + side + ":" + chunkX + ":" + chunkZ;
    }

    private HunterNode(HunterNode source, String frame) {
        dimension = source.dimension;
        chunkX = source.chunkX;
        chunkZ = source.chunkZ;
        kind = source.kind;
        square = source.square;
        side = source.side;
        era = source.era;
        segments = List.copyOf(source.segments);
        firstSeenAt = source.firstSeenAt;
        portalFrame = frame;
        id = frame == null ? source.id : kind + ":" + square + ":" + frame;
        source.copyStateTo(this);
    }

    public double x() {
        return chunkX * 16.0 + 8;
    }

    public HunterNode withPortalFrame(String frame) { return new HunterNode(this, frame); }

    public boolean user() { return portalFrame != null && portalFrame.startsWith(USER_FRAME); }

    public double z() {
        return chunkZ * 16.0 + 8;
    }

    public String decisionSignature() {
        return decision + ":" + score + ":" + reasons.stream().filter(reason -> reason.startsWith("SIGNAL_"))
            .map(reason -> reason.split(" ", 2)[0]).distinct().sorted().toList();
    }

    public HunterNode snapshot() {
        return new HunterNode(this, portalFrame);
    }

    private void copyStateTo(HunterNode copy) {
        copy.seenAt = seenAt;
        copy.score = score;
        copy.reasons = List.copyOf(reasons);
        copy.stopWidth = stopWidth;
        copy.shadow = shadow;
        copy.decision = decision;
        copy.announced = announced;
        copy.isolation = isolation;
        copy.knownPerimeter = knownPerimeter;
        copy.squareMinX = squareMinX;
        copy.squareMinZ = squareMinZ;
        copy.slack = slack;
        copy.measured = measured;
        copy.arrival = arrival;
        copy.noPlayerTrace = noPlayerTrace;
        copy.inspected = inspected;
        copy.late = late;
        copy.confirmedEnd = confirmedEnd;
        copy.lostEnd = lostEnd;
        copy.skip = skip;
        copy.queuedAt = queuedAt;
        copy.evaluation().noteRatio(evaluation().crossingRatio());
    }

    public enum Kind { FORK, CROSSING, END, SQUARE, HUB, STOP }
    public enum Square { NONE, SQUARE_PORTAL_112, SQUARE_PORTAL_MODERN, SQUARE_PASSAGE_MODERN, SEEN_PORTAL, OWN_PORTAL, SIGNAL_MOTIF }
    public enum Skip { EXPLORED, FAILED }

    public HunterNode.Kind kind() { return kind; }
    public int side() { return side; }
    public double score() { return score; }
    public String id() { return id; }
    public int chunkX() { return chunkX; }
    public int chunkZ() { return chunkZ; }
    public String decision() { return decision; }
    public HunterDimension dimension() { return dimension; }
    public HunterNode.Skip skip() { return skip; }
    public HunterNode.Square square() { return square; }
    public HunterShadow shadow() { return shadow; }
    public boolean late() { return late; }
    public boolean confirmedEnd() { return confirmedEnd; }
    public boolean lostEnd() { return lostEnd; }
    public List<String> reasons() { return java.util.Collections.unmodifiableList(reasons); }
    public List<String> segments() { return java.util.Collections.unmodifiableList(segments); }
    public String announced() { return announced; }
    public ChunkEra era() { return era; }
    boolean measured() { return measured; }
    public HunterStopWidth stopWidth() { return stopWidth; }
    public double isolation() { return isolation; }
    int knownPerimeter() { return knownPerimeter; }
    public HunterArrival arrival() { return arrival; }
    public long seenAt() { return seenAt; }
    public int squareMinX() { return squareMinX; }
    public int squareMinZ() { return squareMinZ; }
    public int slack() { return slack; }
    public long queuedAt() { return queuedAt; }
    public String portalFrame() { return portalFrame; }
    public boolean noPlayerTrace() { return noPlayerTrace; }
    public boolean inspected() { return inspected; }

    public HunterNodeEvaluation evaluation() {
        if (evaluation == null) evaluation = new HunterNodeEvaluation();
        return evaluation;
    }

    public void retainDecision(HunterNode source) {
        decision = source.decision;
        evaluation().noteRatio(source.evaluation().crossingRatio());
    }

    void observeGeometry(HunterNode source) {
        seenAt = source.seenAt;
        segments = source.segments;
        isolation = source.isolation;
        knownPerimeter = source.knownPerimeter;
        slack = source.slack;
    }

    public void noteScore(double value, List<String> observations) { score = value; reasons = observations; }
    public void noteReason(String reason) { reasons.add(reason); }

    public void measureFootprint(double fraction, int perimeter, int minX, int minZ) {
        isolation = fraction;
        knownPerimeter = perimeter;
        squareMinX = minX;
        squareMinZ = minZ;
    }

    public void restoreSkip(HunterSkip saved, long clock) {
        score = saved.score();
        squareMinX = saved.minX();
        squareMinZ = saved.minZ();
        slack = saved.slack();
        skip = saved.status();
        late = saved.late();
        queuedAt = clock - saved.queuedAge();
    }

    public void retainPersistentStatus(HunterNode previous) {
        if (previous != null) announced = previous.announced;
        inspected |= previous != null && previous.inspected;
        lostEnd = previous != null && previous.lostEnd && !confirmedEnd;
        confirmedEnd |= previous != null && previous.confirmedEnd;
        if (skip == null && previous != null) skip = previous.skip;
    }

    public void migrateObservedStatus(HunterNode known) {
        if (known.skip != null) skip = known.skip;
        inspected |= known.inspected;
    }

    public void synchronizeStatus(HunterNode current) {
        if (current.skip != null) skip = current.skip;
        late = current.late;
        lostEnd = current.confirmedEnd ? current.lostEnd : lostEnd;
        confirmedEnd |= current.confirmedEnd;
    }

    public void synchronizeScore(HunterNode source) { score = source.score; late = source.late; }
    public void noteCrossingDecision(String value, double ratio) { decision = value; evaluation().noteRatio(ratio); }
    void remapSegments(java.util.Map<String, String> aliases) {
        segments = segments.stream().map(id -> aliases.getOrDefault(id, id)).toList();
    }
    public void recordDecision(String value) { decision = value; }
    public void noteAnnouncement(String value) { announced = value; }
    void noteMeasured(boolean value) { measured = value; }
    public void noteArrival(HunterArrival value) { arrival = value; }
    public void notePlayerTraceAbsence(boolean value) { noPlayerTrace = value; }
    public void noteShadow(HunterShadow value) { shadow = value; }
    public void noteSlack(int value) { slack = value; }
    public void noteStopWidth(HunterStopWidth value) { stopWidth = value; }
    public void noteSkip(HunterNode.Skip value) { skip = value; }
    public void noteLate(boolean value) { late = value; }
    public void noteConfirmedEnd(boolean value) { confirmedEnd = value; }
    public void noteLostEnd(boolean value) { lostEnd = value; }
    public void noteInspected(boolean value) { inspected = value; }
    public void noteQueuedAt(long value) { queuedAt = value; }
}
