package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

final class HunterReturnPlacement {
    enum Way { IN_PLACE, ARRIVAL_PORTAL, EXHAUSTED_FAR, BLOCKED_DEEP }

    enum Heading { KNOWN_PORTAL, ARRIVAL_PORTAL }

    record Place(boolean overworldToNether, boolean deepNetherHere) {}

    record Tries(boolean exhausted) {}

    record Reach(double chunksToPortal, int limit, boolean arrivalPortalUnderCover) {}

    record Situation(Place place, Tries tries, Reach reach) {
        static Situation of(HunterDimension player, HunterCrossing crossing, Reach reach) {
            boolean overworldToNether = crossing == null ? player == HunterDimension.OVERWORLD
                : player == HunterDimension.OVERWORLD && crossing.returnsToOverworldFromNether();
            return new Situation(new Place(overworldToNether, false), new Tries(crossing != null && crossing.returnsExhausted()), reach);
        }

        Situation inDeepNether(boolean deep) { return new Situation(new Place(place.overworldToNether(), deep), tries, reach); }
    }

    private HunterReturnPlacement() {}

    static Heading headingToPortal(boolean knownPortalInReach) { return knownPortalInReach ? Heading.KNOWN_PORTAL : Heading.ARRIVAL_PORTAL; }

    static boolean groundRetryAllowed(boolean alreadyRetried, boolean exhausted) { return exhausted || !alreadyRetried; }

    private static Way nearWay(Situation situation) {
        return situation.place().overworldToNether() && situation.tries().exhausted() ? Way.IN_PLACE : Way.ARRIVAL_PORTAL;
    }

    static Way choose(Situation situation) {
        boolean longer = situation.reach().chunksToPortal() > situation.reach().limit();
        boolean far = situation.place().overworldToNether() && (longer || situation.reach().arrivalPortalUnderCover());
        if (!far) return nearWay(situation);
        if (situation.place().deepNetherHere()) return Way.BLOCKED_DEEP;
        return situation.tries().exhausted() ? Way.EXHAUSTED_FAR : Way.IN_PLACE;
    }
}
