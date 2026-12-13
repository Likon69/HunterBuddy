package com.hunterbuddy.behavior.hunter.memory.session;

import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkip;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.perception.found.HunterFoundSite;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchState;
import com.hunterbuddy.behavior.hunter.route.branches.HunterDeferral;
import com.hunterbuddy.behavior.hunter.route.line.HunterKeptLineState;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineState;
import com.hunterbuddy.behavior.hunter.route.line.HunterPortalExamsState;
import com.hunterbuddy.behavior.hunter.route.orders.HunterExplorationArea;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlan;
import com.hunterbuddy.behavior.hunter.search.HunterSearchState;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record HunterPilotState(int version, Map<String, Integer> attempts, Map<String, HunterDeferral> deferrals,
                               Map<HunterDimension, HunterBranchState> branches, List<HunterFoundSite> reportedSites,
                               List<HunterSkip> skips, List<HunterCrossing> crossings, boolean regearReset, String endCandidate,
                               Map<String, String> ends, HunterLearningState learning, HunterSearchState search,
                               List<String> userPortals, List<HunterExit> exits, HunterSelectionPlan selection,
                               HunterLineState line, HunterPortalExamsState exams, HunterKeptLineState kept,
                               Map<HunterDimension, Map<String, Double>> mapSelection, List<HunterMapOrders.Order> mapOrders,
                               HunterExplorationArea area, Set<String> inspectedExits) {
    public HunterPilotState {
        if (version != 1) throw new IllegalArgumentException("Unsupported hunter pilot state version " + version + "; expected 1");
        inspectedExits = area == null ? null : inspectedExits == null ? Set.of() : Set.copyOf(inspectedExits);
        attempts = Map.copyOf(attempts);
        deferrals = deferrals == null ? Map.of() : Map.copyOf(deferrals);
        ends = ends == null ? Map.of() : Map.copyOf(ends);
        branches = Map.copyOf(branches);
        reportedSites = reportedSites == null ? List.of() : List.copyOf(reportedSites);
        skips = skips == null ? List.of() : List.copyOf(skips);
        crossings = crossings == null ? List.of() : List.copyOf(crossings);
        endCandidate = endCandidate == null ? "" : endCandidate;
        learning = learning == null ? new HunterLearningState() : learning;
        search = search == null ? HunterSearchState.NONE : search;
        userPortals = userPortals == null ? List.of() : List.copyOf(userPortals);
        exits = exits == null ? List.of() : List.copyOf(exits);
        exams = exams == null ? HunterPortalExamsState.EMPTY : exams;
        mapSelection = mapSelection == null ? Map.of() : orderedCopy(mapSelection);
        mapOrders = mapOrders == null ? List.of() : List.copyOf(mapOrders);
        if (attempts.values().stream().anyMatch(value -> value < 0)) throw new IllegalArgumentException("Invalid hunter frontier attempts");
    }

    private static Map<HunterDimension, Map<String, Double>> orderedCopy(Map<HunterDimension, Map<String, Double>> selection) {
        Map<HunterDimension, Map<String, Double>> copy = new EnumMap<>(HunterDimension.class);
        selection.forEach((dimension, lengths) -> copy.put(dimension, Collections.unmodifiableMap(new LinkedHashMap<>(lengths))));
        return Collections.unmodifiableMap(copy);
    }

    public HunterPilotState(int version, Map<String, Integer> attempts, Map<String, HunterDeferral> deferrals,
                            Map<HunterDimension, HunterBranchState> branches, List<HunterFoundSite> reportedSites,
                            List<HunterSkip> skips, List<HunterCrossing> crossings, boolean regearReset, String endCandidate,
                            Map<String, String> ends, HunterLearningState learning, HunterSearchState search,
                            List<String> userPortals, List<HunterExit> exits, HunterSelectionPlan selection, HunterLineState line,
                            HunterPortalExamsState exams, HunterKeptLineState kept) {
        this(version, attempts, deferrals, branches, reportedSites, skips, crossings, regearReset, endCandidate,
            ends, learning, search, userPortals, exits, selection, line, exams, kept, null, null, null, null);
    }

    public HunterPilotState(int version, Map<String, Integer> attempts, Map<String, HunterDeferral> deferrals,
                            Map<HunterDimension, HunterBranchState> branches, List<HunterFoundSite> reportedSites,
                            List<HunterSkip> skips, List<HunterCrossing> crossings, boolean regearReset, String endCandidate,
                            Map<String, String> ends, HunterLearningState learning, HunterSearchState search,
                            List<String> userPortals, List<HunterExit> exits, HunterSelectionPlan selection, HunterLineState line) {
        this(version, attempts, deferrals, branches, reportedSites, skips, crossings, regearReset, endCandidate,
            ends, learning, search, userPortals, exits, selection, line, null, null);
    }

    public HunterPilotState(int version, Map<String, Integer> attempts, Map<String, HunterDeferral> deferrals,
                            Map<HunterDimension, HunterBranchState> branches, List<HunterFoundSite> reportedSites,
                            List<HunterSkip> skips, List<HunterCrossing> crossings, boolean regearReset, String endCandidate,
                            Map<String, String> ends, HunterLearningState learning, HunterSearchState search,
                            List<String> userPortals, List<HunterExit> exits, HunterSelectionPlan selection, HunterLineState line,
                            HunterPortalExamsState exams) {
        this(version, attempts, deferrals, branches, reportedSites, skips, crossings, regearReset, endCandidate,
            ends, learning, search, userPortals, exits, selection, line, exams, null);
    }

    public HunterPilotState(int version, Map<String, Integer> attempts, Map<String, HunterDeferral> deferrals,
                            Map<HunterDimension, HunterBranchState> branches, List<HunterFoundSite> reportedSites,
                            List<HunterSkip> skips, List<HunterCrossing> crossings, boolean regearReset, String endCandidate,
                            Map<String, String> ends, HunterLearningState learning, HunterSearchState search,
                            List<String> userPortals, List<HunterExit> exits, HunterSelectionPlan selection) {
        this(version, attempts, deferrals, branches, reportedSites, skips, crossings, regearReset, endCandidate,
            ends, learning, search, userPortals, exits, selection, null);
    }

    public HunterPilotState(int version, Map<String, Integer> attempts, Map<String, HunterDeferral> deferrals,
                            Map<HunterDimension, HunterBranchState> branches, List<HunterFoundSite> reportedSites,
                            List<HunterSkip> skips, List<HunterCrossing> crossings, boolean regearReset, String endCandidate,
                            Map<String, String> ends, HunterLearningState learning, HunterSearchState search,
                            List<String> userPortals, List<HunterExit> exits) {
        this(version, attempts, deferrals, branches, reportedSites, skips, crossings, regearReset, endCandidate,
            ends, learning, search, userPortals, exits, null, null);
    }

    public HunterPilotState() { this(1, Map.of(), Map.of(), Map.of(), List.of(), List.of(), List.of(), false, "", Map.of(), new HunterLearningState(),
        HunterSearchState.NONE, List.of(), List.of(), null, null); }
}
