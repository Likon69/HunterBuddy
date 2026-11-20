package com.hunterbuddy.behavior.hunter.trail.following;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterWindow;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class HunterSeenFrames {
    public List<Frame> within(Map<HunterDimension, HunterGrid> grids, HunterDimension dimension, HunterWindow window) {
        List<Frame> found = new ArrayList<>();
        for (HunterPortal portal : grids.get(dimension).portalIndex().query(window.minChunkX(), window.minChunkZ(),
            window.maxChunkX(), window.maxChunkZ())) {
            if (portal.source() == HunterPortal.Source.INFERRED || !window.contains(portal.x(), portal.z())) continue;
            found.add(new Frame(portal.id(), portal.x(), portal.z(), portal.marker() == HunterPortal.Marker.CORNERED
                || portal.marker() == HunterPortal.Marker.FALLBACK));
        }
        if (dimension == HunterDimension.OVERWORLD) for (HunterCheckRecord check : grids.get(HunterDimension.NETHER).checks().values()) {
            for (int index = 0; index < check.sightings().size(); index++) {
                HunterCheckPoint position = check.sightings().get(index).position();
                if (window.contains(position.x(), position.z())) {
                    found.add(new Frame("frame:" + check.id() + ":" + index, position.x(), position.z(),
                        check.sightings().get(index).corners() == 4));
                }
            }
        }
        return found;
    }

    public Frame nearest(List<Frame> frames, double x, double z) {
        return frames.stream().min(Comparator.comparingDouble(frame -> Math.hypot(frame.x() - x, frame.z() - z))).orElse(null);
    }

    public record Frame(String id, double x, double z, boolean created) {
    }
}
