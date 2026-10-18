package com.hunterbuddy.behavior.hunter;

import java.util.UUID;

public record HunterSignalCapture(int session, HunterDimension dimension, long seenAt, HunterSignal.Kind kind,
                                  HunterOwnActions.Action action, int x, int y, int z, UUID entity, boolean own) {}
