package com.hunterbuddy.behavior.hunter.route.lead;

import com.hunterbuddy.behavior.hunter.crossing.choice.HunterLeadCandidate;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSeenPortalsAhead;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineDetour;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.Comparator;
import java.util.List;
import java.util.function.UnaryOperator;

public final class HunterPassageLink {
    public enum Link {
        LINKED("ok"), OFF_CORRIDOR("off-corridor"), OTHER_TRAIL("other-trail"), TRAIL_KIND("trail-kind");

        private final String label;

        Link(String label) { this.label = label; }

        public String label() { return label; }
    }

    public record Nearest(String branch, double chunks) {}

    public record Assessment(Link link, Nearest nearest, HunterLeadCandidate.Verdict verdict) {
        boolean allowed() { return verdict != null && verdict.allowedNow(); }

        String reason() { return verdict == null ? link.label() : verdict.reason(); }
    }

    private HunterPassageLink() {}

    public static Nearest nearest(List<HunterTrailMap.Branch> branches, int chunkX, int chunkZ) {
        String best = null;
        double distance = Double.MAX_VALUE;
        for (HunterTrailMap.Branch branch : branches) {
            for (long cell : branch.line()) {
                double chunks = Math.hypot(HunterCell.x(cell) - chunkX, HunterCell.z(cell) - chunkZ);
                if (chunks < distance) {
                    distance = chunks;
                    best = branch.id();
                }
            }
        }
        return new Nearest(best, distance);
    }

    public static Link link(Nearest nearest, String engaged, UnaryOperator<String> continuedFrom, double reach) {
        if (nearest.branch() == null || nearest.chunks() > reach) return Link.OFF_CORRIDOR;
        return HunterTrailMap.leadsTo(engaged, nearest.branch(), continuedFrom) ? Link.LINKED : Link.OTHER_TRAIL;
    }

    public static void refresh(HunterRoute route) {
        HunterLineDetour detour = route.lineRun().detour();
        HunterGrid grid = route.runtime().regions().grid();
        if (grid == null || !detour.passageSearchOpen() || route.crossingRun().skipSelected()) {
            detour.offerPassage(null, null);
            return;
        }
        List<HunterNode> ahead = ahead(route)
            .stream().sorted(Comparator.comparingDouble(node -> route.navigation().distance(HunterCell.key(node.chunkX(), node.chunkZ())))).toList();
        String engaged = grid.trailMap().engaged();
        if (ahead.isEmpty() || route.branch().segment() == null || engaged == null) {
            detour.offerPassage(null, ahead.isEmpty() ? null : line(ahead.get(0), engaged, null, false, Link.TRAIL_KIND.label()));
            return;
        }
        HunterLeadCandidate candidate = HunterLeadCandidate.of(route);
        List<HunterTrailMap.Branch> branches = grid.trailMap().branches();
        String first = null;
        for (HunterNode node : ahead) {
            Assessment assessment = assess(route, grid, engaged, node, candidate, branches);
            String line = line(node, engaged, assessment.nearest(), assessment.allowed(), assessment.reason());
            if (assessment.allowed()) {
                detour.offerPassage(node, line);
                return;
            }
            if (first == null) first = line;
        }
        detour.offerPassage(null, first);
    }

    public static String stale(HunterRoute route, HunterNode node) {
        HunterGrid grid = route.runtime().regions().grid();
        String engaged = grid == null ? null : grid.trailMap().engaged();
        if (engaged == null || route.branch().segment() == null) return "trail-changed";
        if (ahead(route).stream().noneMatch(known -> known.id().equals(node.id()))) return "not-ahead-or-far";
        Assessment now = assess(route, grid, engaged, node, HunterLeadCandidate.of(route), grid.trailMap().branches());
        return now.allowed() ? null : now.reason();
    }

    private static List<HunterNode> ahead(HunterRoute route) {
        return HunterSeenPortalsAhead.of(route.skipMemory(), route.navigation(), route.session().dimension(), route.settings().integer("crossing-now-chunks"));
    }

    private static Assessment assess(HunterRoute route, HunterGrid grid, String engaged, HunterNode node, HunterLeadCandidate candidate, List<HunterTrailMap.Branch> branches) {
        Nearest nearest = nearest(branches, node.chunkX(), node.chunkZ());
        Link link = link(nearest, engaged, grid.trailMap()::continuedFrom, route.navigation().vd());
        return new Assessment(link, nearest, link == Link.LINKED ? candidate.decideAhead(node) : null);
    }

    private static String line(HunterNode node, String engaged, Nearest nearest, boolean allowed, String reason) {
        return "LEAD_PASSAGE_CANDIDATE node=" + node.id() + " branch=" + (nearest == null || nearest.branch() == null ? engaged : nearest.branch())
            + " corridor=" + (nearest == null ? "none" : Math.round(nearest.chunks())) + " allowedNow=" + (allowed ? "yes" : "no") + " reason=" + reason;
    }
}
