package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.spatial.HunterWindow;

public record HunterPortal(String id, double x, double y, double z, Source source, long seenAt,
                           Marker marker, HunterWindow origin) {
    public HunterPortal {
        marker = marker == null ? Marker.UNREAD : marker;
    }

    public HunterPortal(String id, double x, double y, double z, Source source, long seenAt) {
        this(id, x, y, z, source, seenAt, Marker.UNREAD, null);
    }

    public HunterPortal withVerdict(Marker verdict, HunterWindow departure) {
        return new HunterPortal(id, x, y, z, source, seenAt, verdict, departure);
    }

    public enum Source { OBSERVED, INFERRED, OWN, BORROWED }
    public boolean treatedAsOwn() { return source == Source.OWN || source == Source.BORROWED; }
    public enum Marker { UNREAD, PLAIN, CORNERED, FALLBACK, FLOATING }
}
