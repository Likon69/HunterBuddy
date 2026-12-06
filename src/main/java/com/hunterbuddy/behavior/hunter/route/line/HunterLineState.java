package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;

public record HunterLineState(HunterDimension dimension, List<HunterLineTrack> tracks, List<List<Long>> covered, int track, int vertex, double heading, String text,
                              boolean pending, long cell, boolean selection) {
    public HunterLineState {
        tracks = tracks == null ? List.of() : List.copyOf(tracks);
        covered = covered == null ? List.of() : List.copyOf(covered);
        text = text == null ? "" : text;
    }

    public HunterLineState(HunterDimension dimension, List<HunterLineTrack> tracks, List<List<Long>> covered, int track, int vertex, double heading, String text) {
        this(dimension, tracks, covered, track, vertex, heading, text, false, 0, false);
    }

    public String invalid() {
        if (dimension == null || tracks.isEmpty()) return "invalid saved line";
        if (track < 0 || track >= tracks.size() || vertex < 0 || vertex > tracks.get(track).vertices().size()) return "saved line cursor outside the tracks";
        return tracks.stream().anyMatch(known -> known == null || known.vertices().isEmpty()) ? "saved line has an empty track" : null;
    }
}
