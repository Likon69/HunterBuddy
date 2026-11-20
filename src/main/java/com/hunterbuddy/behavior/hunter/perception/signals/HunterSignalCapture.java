package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.UUID;

public record HunterSignalCapture(int session, HunterDimension dimension, long seenAt, HunterSignal.Kind kind,
                                  HunterOwnActions.Action action, int x, int y, int z, UUID entity, boolean own, String note) {
    public HunterSignalCapture {
        note = note == null ? "" : note;
    }

    public HunterSignalCapture(int session, HunterDimension dimension, long seenAt, HunterSignal.Kind kind,
                               HunterOwnActions.Action action, int x, int y, int z, UUID entity, boolean own) {
        this(session, dimension, seenAt, kind, action, x, y, z, entity, own, "");
    }
}
