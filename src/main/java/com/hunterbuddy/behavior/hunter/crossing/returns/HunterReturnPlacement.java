package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

final class HunterReturnPlacement {
    enum Way { IN_PLACE, ARRIVAL_PORTAL }

    enum Heading { KNOWN_PORTAL, ARRIVAL_PORTAL }

    record Place(boolean overworldToNether, boolean solidInView, boolean deepNetherHere) {}

    record Tries(boolean untried, boolean exhausted) {}

    record Reach(double chunksToPortal, int limit) {}

    record Situation(Place place, Tries tries, Reach reach) {
        static Situation of(HunterDimension player, HunterCrossing crossing, Reach reach, boolean solidInView) {
            boolean overworldToNether = crossing == null ? player == HunterDimension.OVERWORLD
                : player == HunterDimension.OVERWORLD && crossing.returnsToOverworldFromNether();
            return new Situation(new Place(overworldToNether, solidInView, false), new Tries(crossing == null || crossing.returnAttempts() == 0,
                crossing != null && crossing.returnsExhausted()), reach);
        }

        Situation inDeepNether(boolean deep) { return new Situation(new Place(place.overworldToNether(), place.solidInView(), deep), tries, reach); }
    }

    private HunterReturnPlacement() {}

    static Heading headingToPortal(boolean knownPortalInReach) { return knownPortalInReach ? Heading.KNOWN_PORTAL : Heading.ARRIVAL_PORTAL; }

    static boolean groundRetryAllowed(boolean alreadyRetried, boolean exhausted) { return exhausted || !alreadyRetried; }

    static Way choose(Situation situation) {
        boolean longer = situation.reach().chunksToPortal() > situation.reach().limit();
        boolean original = situation.tries().untried() && longer && !situation.place().deepNetherHere();
        return situation.place().overworldToNether() && situation.place().solidInView() && (original || situation.tries().exhausted()) ? Way.IN_PLACE : Way.ARRIVAL_PORTAL;
    }
}
