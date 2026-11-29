package com.hunterbuddy.behavior.hunter.trail.map;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterDiagnostics;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.following.HunterViewEnd;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.Branch;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.Tip;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.View;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class HunterTrailHead {
    private final Map<String, Tip> tips = new HashMap<>();

    private final Map<String, HunterTipSearch.Result> searches = new HashMap<>();

    private final Map<String, HunterViewEnd> predictions = new HashMap<>();

    private final Map<String, List<Long>> lastExtension = new HashMap<>();

    private final Map<String, Set<Long>> extended = new HashMap<>();

    private final Map<Long, Long> revisionTried = new HashMap<>();

    private record Probe(List<Long> other, boolean stopped, String stop, boolean first, boolean lobe) {
        boolean admitted() { return !other.isEmpty() && !first && !lobe; }

        String reason(boolean resident) {
            if (first) return "first-is-added";
            if (lobe) return "lobe";
            if (admitted() && !resident) return "resident";
            return stopped ? "owner" : "end";
        }
    }

    Tip tip(String id) { return tips.get(id); }

    HunterViewEnd prediction() {
        Branch branch = geometry.branchTable().get(cursorState.engaged());
        if (branch == null || !cursorState.hasDirection(cursorState.engaged())) return null;
        return predictions.computeIfAbsent(cursorState.engaged(), id -> {
            List<Long> line = cursorState.direction(id) > 0 ? branch.line() : branch.line().reversed();
            return new HunterViewEnd(line.getLast(), HunterPolyline.tangent(line));
        });
    }

    Tip readTip(View view) {
        Branch branch = geometry.branchTable().get(cursorState.engaged());
        if (branch == null) return null;
        List<Long> oriented = cursorState.direction(cursorState.engaged()) > 0 ? branch.line() : branch.line().reversed();
        HunterTipReader reader = new HunterTipReader(view, oriented, branch.width());
        Tip tip = reader.read();
        long searchStarted = System.nanoTime();
        HunterTipSearch.Result search = reader.search();
        Tip revised = search.path().isEmpty() && !search.open() ? reviseHead(view, branch) : null;
        if (revised != null) return revised;
        view.grid().measurements().tipSearch(System.nanoTime() - searchStarted);
        searches.put(cursorState.engaged(), search);
        if (!search.exits().isEmpty() && search.split() == oriented.getLast()) context.publishSearchExits(branch, search);
        if (search.open() && tip.closed()) tip = new Tip(tip.cell(), tip.tangent(), tip.rays(), false);
        List<Long> supported = search.path();
        List<Long> extension = new ArrayList<>();
        for (long cell : supported) {
            if (geometry.index().owner(cell) != null) break;
            if (cursorState.followed(cell, branch.width())) continue;
            extension.add(cell);
        }
        context.logFront(view, oriented, extension.size());
        if (!extension.isEmpty() && (search.exits().isEmpty() || extension.size() > HunterTipReader.lobeReach(branch.width()))) {
            int direction = cursorState.direction(cursorState.engaged());
            List<Long> line = new ArrayList<>(direction > 0 ? branch.line() : branch.line().reversed());
            line.addAll(extension);
            if (direction < 0) {
                line = new ArrayList<>(line.reversed());
            }
            Branch grown = new Branch(branch.id(), branch.parent(), line, branch.width());
            if (!geometry.isResident(grown.owner())) { tips.put(cursorState.engaged(), tip); return tip; }
            lastExtension.put(cursorState.engaged(), List.copyOf(extension));
            extended.computeIfAbsent(cursorState.engaged(), id -> new HashSet<>()).addAll(extension);
            if (direction < 0) cursorState.shiftBackwardExtension(extension);
            geometry.putBranch(grown);
            branch = grown;
            if (HunterDiagnostics.on()) geometry.log().accept("MAP_BRANCH_EXTENDED id=" + grown.id() + " cells=" + extension.size() + " tip=" + extension.getLast());
            if (!search.exits().isEmpty()) context.publishSearchExits(grown, search);
            tip = read(view, grown);
        }
        if (tip.closed()) context.publishObservedFrontiers(view, branch, tip);
        tips.put(cursorState.engaged(), tip);
        return tip;
    }

    private Tip reviseHead(View view, Branch branch) {
        List<Long> added = lastExtension.get(cursorState.engaged());
        int direction = cursorState.direction(cursorState.engaged());
        List<Long> oriented = direction > 0 ? branch.line() : branch.line().reversed();
        if (added == null || oriented.size() <= added.size() || oriented.getLast() != added.getLast()) return null;
        List<Long> kept = new ArrayList<>(oriented.subList(0, oriented.size() - added.size()));
        List<Long> cut = new ArrayList<>(oriented.subList(kept.size(), oriented.size()));
        long revision = view.grid().perceptionRevision();
        Long tried = revisionTried.put(kept.getLast(), revision);
        if (tried != null && tried == revision) return null;
        List<Long> other = otherContinuation(view, branch, kept, cut);
        if (other.isEmpty()) return null;
        double cursor = cursorState.cursorPosition();
        lastExtension.remove(cursorState.engaged());
        if (direction < 0) cursorState.positionCursor(Math.max(0, cursor - added.size()));
        else cursorState.positionCursor(Math.min(cursor, kept.size() - 1.0));
        geometry.putBranch(new Branch(branch.id(), branch.parent(), direction > 0 ? kept : kept.reversed(), branch.width()));
        try {
            Tip tip = readTip(view);
            List<Long> adopted = direction > 0 ? geometry.branchTable().get(cursorState.engaged()).line() : geometry.branchTable().get(cursorState.engaged()).line().reversed();
            if (adopted.size() != kept.size() + other.size() || !adopted.subList(kept.size(), adopted.size()).equals(other)) throw mismatch(kept, other, adopted, cut);
            geometry.log().accept("MAP_HEAD_REVISION id=" + branch.id() + " removed=" + added.size() + " cells=" + geometry.branchTable().get(cursorState.engaged()).line().size());
            cursorState.reanchor(geometry.branchTable().get(cursorState.engaged()));
            return tip;
        } catch (RuntimeException failure) {
            geometry.putBranch(branch);
            cursorState.positionCursor(cursor);
            lastExtension.put(cursorState.engaged(), added);
            throw failure;
        }
    }

    private IllegalStateException mismatch(List<Long> kept, List<Long> other, List<Long> adopted, List<Long> cut) {
        List<Long> tail = adopted.size() >= kept.size() ? adopted.subList(kept.size(), adopted.size()) : List.of();
        Optional<Long> diverge = divergence(other, tail);
        Optional<Long> stop = other.stream().filter(cell -> !adopted.contains(cell)).findFirst();
        geometry.log().accept("MAP_HEAD_MISMATCH branch=" + cursorState.engaged() + " kept=" + HunterExitRegistry.text(kept.getLast()) + " other="
            + other.size() + " adopted=" + tail.size()
            + " diverge=" + cellText(diverge) + " divergeOwner=" + ownerText(diverge) + " divergeAdded=" + diverge.map(cut::contains).orElse(false)
            + " stop=" + cellText(stop) + " stopOwner=" + ownerText(stop));
        return new IllegalStateException("adopted head differs from the probed continuation");
    }

    private static Optional<Long> divergence(List<Long> other, List<Long> tail) {
        for (int at = 0; at < other.size(); at++) if (at >= tail.size() || !tail.get(at).equals(other.get(at))) return Optional.of(other.get(at));
        return tail.size() > other.size() ? Optional.of(tail.get(other.size())) : Optional.empty();
    }

    private static String cellText(Optional<Long> cell) { return cell.map(HunterExitRegistry::text).orElse("none"); }

    private String ownerText(Optional<Long> cell) { return cell.map(geometry.index()::owner).orElse("none"); }

    private List<Long> otherContinuation(View view, Branch branch, List<Long> kept, List<Long> cut) {
        HunterTipReader reader = new HunterTipReader(view, kept, branch.width());
        reader.read();
        HunterTipSearch.Result found = reader.search();
        Probe probe = scan(found, branch, cut);
        boolean resident = !probe.admitted() || residentLine(branch, kept, probe.other());
        noteProbe(kept, found, probe, resident);
        return probe.admitted() && resident ? probe.other() : List.of();
    }

    private Probe scan(HunterTipSearch.Result found, Branch branch, List<Long> cut) {
        Set<Long> released = new HashSet<>(cut);
        List<Long> other = new ArrayList<>();
        Optional<Long> stop = Optional.empty();
        for (long cell : found.path()) {
            if (geometry.index().owner(cell) != null && !released.contains(cell)) { stop = Optional.of(cell); break; }
            if (!cursorState.followed(cell, branch.width())) other.add(cell);
        }
        boolean first = !other.isEmpty() && found.path().getFirst().equals(cut.getFirst());
        boolean lobe = !other.isEmpty() && !found.exits().isEmpty() && other.size() <= HunterTipReader.lobeReach(branch.width());
        String where = stop.map(cell -> "stop=" + HunterExitRegistry.text(cell) + " stopOwner=" + geometry.index().owner(cell) + " stopReleased=" + released.contains(cell)
            + " stopFollowed=" + cursorState.followed(cell, branch.width())).orElse("stop=end stopOwner=none stopReleased=none stopFollowed=none");
        return new Probe(other, stop.isPresent(), where, first, lobe);
    }

    private boolean residentLine(Branch branch, List<Long> kept, List<Long> other) {
        List<Long> line = new ArrayList<>(kept);
        line.addAll(other);
        return geometry.isResident(new Branch(branch.id(), branch.parent(), line, branch.width()).owner());
    }

    private void noteProbe(List<Long> kept, HunterTipSearch.Result found, Probe probe, boolean resident) {
        if (!HunterDiagnostics.on()) return;
        geometry.log().accept("MAP_PROBE kept=" + HunterExitRegistry.text(kept.getLast()) + " path=" + found.path().size() + " taken=" + probe.other().size()
            + " " + probe.stop() + " admitted=" + probe.admitted() + " reason=" + probe.reason(resident));
    }

    private Tip read(View view, Branch branch) {
        List<Long> line = cursorState.direction(cursorState.engaged()) > 0 ? branch.line() : branch.line().reversed();
        return new HunterTipReader(view, line, branch.width()).read();
    }

    boolean trailAhead() {
        HunterTipSearch.Result result = searches.get(cursorState.engaged());
        return result == null || result.trailAhead();
    }

    void invalidatePrediction(String id) { predictions.remove(id); }

    void clearTipObservation(String id) { tips.remove(id); searches.remove(id); predictions.remove(id); }

    void forgetExtended(String id) { extended.remove(id); }

    private final HunterTrailGraph geometry;
    private final HunterTrailMap context;
    private final HunterTrailCursor cursorState;

    HunterTrailHead(HunterTrailGraph geometry, HunterTrailMap context) {
        this.geometry = geometry;
        this.context = context;
        cursorState = new HunterTrailCursor(geometry, this);
    }

    Set<Long> extendedCells(String id) {
        Set<Long> cells = extended.get(id);
        return cells == null ? null : Collections.unmodifiableSet(cells);
    }

    HunterTrailCursor cursorState() { return cursorState; }
}
