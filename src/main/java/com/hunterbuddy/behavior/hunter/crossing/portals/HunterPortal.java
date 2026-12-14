package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.spatial.HunterWindow;

public record HunterPortal(String id, double x, double y, double z, Source source, long seenAt,
                           Marker marker, HunterWindow origin, String pair) {
    public HunterPortal {
        marker = marker == null ? Marker.UNREAD : marker;
    }

    public HunterPortal(String id, double x, double y, double z, Source source, long seenAt) {
        this(id, x, y, z, source, seenAt, Marker.UNREAD, null, null);
    }

    public HunterPortal(String id, double x, double y, double z, Source source, long seenAt, Marker marker, HunterWindow origin) {
        this(id, x, y, z, source, seenAt, marker, origin, null);
    }

    public HunterPortal withVerdict(Marker verdict, HunterWindow departure) {
        return new HunterPortal(id, x, y, z, source, seenAt, verdict, departure, pair);
    }

    public HunterPortal withProvenance(Source kept, String keptPair) {
        return new HunterPortal(id, x, y, z, kept, seenAt, marker, origin, keptPair);
    }

    public enum Source { OBSERVED, INFERRED, OWN, BORROWED }
    public boolean treatedAsOwn() { return source == Source.OWN || source == Source.BORROWED; }
    public boolean refusedAsHunterFrame(boolean returning) {
        return marker == Marker.FLOATING && (!treatedAsOwn() || !returning && source == Source.BORROWED);
    }
    public enum Marker { UNREAD, PLAIN, CORNERED, FALLBACK, FLOATING }
}
