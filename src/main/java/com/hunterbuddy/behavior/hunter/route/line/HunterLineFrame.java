package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.List;

public final class HunterLineFrame {
    public static final int MARGIN_CHUNKS = 4;
    private static final int MAX_SAMPLES = 400;

    private HunterLineFrame() {}

    public static int radius(List<HunterLineTrack> tracks) {
        double widest = 0;
        for (HunterLineTrack track : tracks) {
            if (track.vertices().size() < 2) continue;
            int step = Math.max(1, track.cells().size() / MAX_SAMPLES);
            for (int at = 0; at < track.cells().size(); at += step) {
                widest = Math.max(widest, HunterPolyline.project(track.vertices(), HunterPolyline.point(track.cells().get(at))).distance());
            }
        }
        return tracks.isEmpty() ? 0 : (int) Math.ceil(widest) + MARGIN_CHUNKS;
    }
}
