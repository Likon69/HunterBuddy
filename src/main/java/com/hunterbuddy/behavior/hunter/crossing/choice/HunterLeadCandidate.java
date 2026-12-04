package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingHold;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalMaterials;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchEnd;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineDetour;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import java.util.Collection;
import java.util.Locale;
import java.util.function.Consumer;

public final class HunterLeadCandidate {
    public record Verdict(HunterNode node, boolean potential, boolean allowedNow, String reason, String materials, boolean forbidden) {}

    private static final int ARRIVAL_PORTAL_CHUNKS = 1;

    private final HunterCrossingEligibility atTheTrailEnd = new HunterCrossingEligibility(() -> true);
    private final HunterSkipMemory skipMemory;
    private final HunterRouteSession session;
    private final HunterPassageZones passageZones;
    private final HunterCrossingHold hold;
    private final HunterNavigation navigation;
    private final HunterPlayerView player;
    private final HunterSettings settings;
    private final HunterDimension lineDimension;
    private final String origin;
    private final Collection<String> tried;
    private final Consumer<String> log;
    private final int depth;

    public HunterLeadCandidate(HunterSkipMemory skipMemory, HunterRouteSession session, HunterPassageZones passageZones, HunterCrossingHold hold, HunterNavigation navigation, HunterPlayerView player,
                               HunterSettings settings, HunterDimension lineDimension, String origin, Collection<String> tried, Consumer<String> log) {
        this(skipMemory, session, passageZones, hold, navigation, player, settings, lineDimension, origin, tried, log, 0);
    }

    public HunterLeadCandidate(HunterSkipMemory skipMemory, HunterRouteSession session, HunterPassageZones passageZones, HunterCrossingHold hold, HunterNavigation navigation, HunterPlayerView player,
                               HunterSettings settings, HunterDimension lineDimension, String origin, Collection<String> tried, Consumer<String> log, int depth) {
        this.depth = depth;
        this.skipMemory = skipMemory;
        this.session = session;
        this.passageZones = passageZones;
        this.hold = hold;
        this.navigation = navigation;
        this.player = player;
        this.settings = settings;
        this.lineDimension = lineDimension;
        this.origin = origin;
        this.tried = tried;
        this.log = log;
    }

    public static HunterLeadCandidate of(HunterRoute route) {
        return new HunterLeadCandidate(route.skipMemory(), route.session(), route.passageZones(), route.crossingRun().crossingHold(), route.navigation(), route.player(), route.settings(),
            route.lineRun().detour().lineDimension(), route.lineRun().detour().originPortal(), route.lineRun().detour().passages().tried(), route.runtime()::log, route.lineRun().detour().depth());
    }

    public Verdict decide(HunterBranchEnd end) {
        if (end.portal() == null) return new Verdict(null, false, false, end.tipReason(), "ok", false);
        HunterNode node = skipMemory.skipsStream().filter(known -> known.dimension() == session.dimension() && known.id().equals(end.portal())).findFirst().orElse(null);
        if (node == null) return new Verdict(null, false, false, "portal-node-unknown", "ok", false);
        return evaluate(node, false);
    }

    public Verdict decideAhead(HunterNode node) { return evaluate(node, true); }

    private Verdict evaluate(HunterNode node, boolean ahead) {
        HunterCrossingEligibility.Verdict verdict = atTheTrailEnd.of(node);
        boolean forbidden = navigation.trailExclusions().forbidden(HunterCell.key(node.chunkX(), node.chunkZ()));
        String tools = HunterPortalMaterials.toolsRefusal(player);
        String materials = tools == null ? HunterPortalMaterials.refusal(player, settings) : tools;
        boolean potential = verdict.eligible() && !forbidden;
        String blocker = blocker(node, potential, verdict.reason(), materials, ahead);
        return new Verdict(node, potential, blocker == null, blocker == null ? verdict.reason() : blocker, materials == null ? "ok" : materials.replace(' ', '-').toLowerCase(Locale.ROOT), forbidden);
    }

    private String blocker(HunterNode node, boolean potential, String eligibility, String materials, boolean ahead) {
        if (ahead && origin != null && origin.equals(node.portalFrame())) return "origin-portal";
        if (tried.contains(node.id())) return "already-tried";
        if (atTheArrival(node)) return "arrival-portal";
        if (depth >= HunterLineDetour.MAX_DEPTH) return "max-depth";
        if (!potential) return eligibility;
        if (materials != null) return "materials";
        if (hold.crossingRefused()) return "crossing-refused";
        if (hold.held()) return "crossing-hold";
        if (skipMemory.playerNearMillisLeft() > 0) return "player-near";
        return pathRefusal(node);
    }

    private boolean atTheArrival(HunterNode node) {
        HunterCrossing open = passageZones.openCrossing();
        if (open == null || node.dimension() != session.dimension()) return false;
        int chunkX = (int) Math.floor(open.destination().x() / 16);
        int chunkZ = (int) Math.floor(open.destination().z() / 16);
        return Math.max(Math.abs(node.chunkX() - chunkX), Math.abs(node.chunkZ() - chunkZ)) <= ARRIVAL_PORTAL_CHUNKS;
    }

    private String pathRefusal(HunterNode node) {
        if (!HunterSkipMemory.needsKnownPath(node)) return null;
        double length = skipMemory.travelDistance(node, new Long2ByteOpenHashMap());
        return Double.isNaN(length) ? "path-pending" : Double.isFinite(length) ? null : "no-known-path";
    }

    public String describe(HunterBranchEnd end) {
        HunterCrossing open = passageZones.openCrossing();
        String tail = " open=" + (open == null ? "none" : open.id()) + " stay=" + hold.stayAfterUserCrossing();
        Verdict verdict = decide(end);
        if (verdict.node() == null) return "LEAD_CROSS_CANDIDATE node=" + (end.portal() == null ? "none" : end.portal()) + " potential=no allowedNow=no reason=" + verdict.reason() + tail;
        if ("materials".equals(verdict.reason())) log.accept("LEAD_CROSS_REFUSED reason=materials node=" + verdict.node().id());
        if ("max-depth".equals(verdict.reason()) || "path-pending".equals(verdict.reason())) log.accept("LEAD_UNRESOLVED reason=" + verdict.reason() + " node=" + verdict.node().id());
        return "LEAD_CROSS_CANDIDATE node=" + verdict.node().id() + " potential=" + (verdict.potential() ? "yes" : "no") + " allowedNow=" + (verdict.allowedNow() ? "yes" : "no")
            + " reason=" + verdict.reason() + ";materials=" + verdict.materials() + ";forbidden=" + (verdict.forbidden() ? "yes" : "no") + tail;
    }
}
