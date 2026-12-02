package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingHold;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalMaterials;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchEnd;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.Locale;

public final class HunterLeadCandidate {
    private final HunterCrossingEligibility atTheTrailEnd = new HunterCrossingEligibility(() -> true);
    private final HunterSkipMemory skipMemory;
    private final HunterRouteSession session;
    private final HunterPassageZones passageZones;
    private final HunterCrossingHold hold;
    private final HunterNavigation navigation;
    private final HunterPlayerView player;
    private final HunterSettings settings;

    public HunterLeadCandidate(HunterSkipMemory skipMemory, HunterRouteSession session, HunterPassageZones passageZones, HunterCrossingHold hold, HunterNavigation navigation, HunterPlayerView player,
                               HunterSettings settings) {
        this.skipMemory = skipMemory;
        this.session = session;
        this.passageZones = passageZones;
        this.hold = hold;
        this.navigation = navigation;
        this.player = player;
        this.settings = settings;
    }

    public String describe(HunterBranchEnd end) {
        HunterCrossing open = passageZones.openCrossing();
        String tail = " open=" + (open == null ? "none" : open.id()) + " stay=" + hold.stayAfterUserCrossing();
        if (end.portal() == null) return "LEAD_CROSS_CANDIDATE node=none potential=no allowedNow=no reason=" + end.tipReason() + tail;
        HunterNode node = skipMemory.skipsStream().filter(known -> known.dimension() == session.dimension() && known.id().equals(end.portal())).findFirst().orElse(null);
        if (node == null) return "LEAD_CROSS_CANDIDATE node=" + end.portal() + " potential=no allowedNow=no reason=portal-node-unknown" + tail;
        HunterCrossingEligibility.Verdict verdict = atTheTrailEnd.of(node);
        boolean forbidden = navigation.trailExclusions().forbidden(HunterCell.key(node.chunkX(), node.chunkZ()));
        String tools = HunterPortalMaterials.toolsRefusal(player);
        String materials = tools == null ? HunterPortalMaterials.refusal(player, settings) : tools;
        return "LEAD_CROSS_CANDIDATE node=" + node.id() + " potential=" + (verdict.eligible() && !forbidden ? "yes" : "no") + " allowedNow=no reason=" + verdict.reason()
            + ";materials=" + (materials == null ? "ok" : materials.replace(' ', '-').toLowerCase(Locale.ROOT)) + ";forbidden=" + (forbidden ? "yes" : "no") + ";not-implemented" + tail;
    }
}
