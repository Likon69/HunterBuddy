package com.hunterbuddy.modules.highwaynav.drive;

import com.hunterbuddy.modules.ElytraBounce;
import meteordevelopment.meteorclient.systems.modules.Modules;

final class ElytraBounceDriver {
    boolean running() {
        ElytraBounce bounce = Modules.get().get(ElytraBounce.class);
        return bounce != null && bounce.isActive();
    }

    void start() {
        ElytraBounce bounce = Modules.get().get(ElytraBounce.class);
        if (bounce != null && !bounce.isActive()) bounce.toggle();
    }

    void stop() {
        ElytraBounce bounce = Modules.get().get(ElytraBounce.class);
        if (bounce != null && bounce.isActive()) bounce.toggle();
    }
}
