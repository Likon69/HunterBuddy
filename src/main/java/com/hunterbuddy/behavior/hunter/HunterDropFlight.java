package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import java.util.Locale;
import net.minecraft.util.math.BlockPos;

final class HunterDropFlight {
    HunterDropPhysics.Motion cut;
    HunterDropPhysics.Prediction prediction;
    String dimension;
    BlockPos anchor;

    void begin(HunterRoute route, Sensors sensors) {
        cut = HunterDropPhysics.Motion.of(sensors);
        prediction = HunterDropPhysics.predict(route.world, sensors);
        dimension = sensors.dimensionKey();
    }

    void log(HunterRoute route, String event, String id, BlockPos actual) {
        if (cut == null) return;
        route.runtime.log(String.format(Locale.ROOT,
            "%s %s speed=%.6f vy=%.6f predictedCell=%s predictedFall=%.6f predictedBodyFall=%.6f predictedTicks=%d actualCell=%s actualFall=%.6f",
            event, id, Math.hypot(cut.vx(), cut.vz()), cut.vy(), prediction.cell().toShortString(), prediction.fall(), prediction.bodyFall(),
            prediction.ticks(), actual.toShortString(), cut.y() - actual.getY()));
    }

    void clear() { cut = null; prediction = null; dimension = null; anchor = null; }
}
