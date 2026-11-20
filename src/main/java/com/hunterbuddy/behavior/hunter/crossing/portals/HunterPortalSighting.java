package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;

public record HunterPortalSighting(HunterCheckPoint position, boolean lit, int corners) {
}
