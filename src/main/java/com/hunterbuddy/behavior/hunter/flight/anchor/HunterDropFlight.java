package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.Locale;
import net.minecraft.util.math.BlockPos;

public final class HunterDropFlight {
    private HunterDropPhysics.Motion cut;
    private HunterDropPhysics.Prediction prediction;
    private String dimension;
    private BlockPos anchor;

    void begin(Sensors sensors) {
        cut = HunterDropPhysics.Motion.of(sensors);
        prediction = HunterDropPhysics.predict(sensors);
        dimension = sensors.dimensionKey();
    }

    public void log(HunterRoute route, String event, String id, BlockPos actual) {
        if (cut == null) return;
        route.runtime().log(String.format(Locale.ROOT,
            "%s %s speed=%.6f vy=%.6f predictedCell=%s predictedFall=%.6f predictedBodyFall=%.6f predictedTicks=%d actualCell=%s actualFall=%.6f",
            event, id, Math.hypot(cut.vx(), cut.vz()), cut.vy(), prediction.cell().toShortString(), prediction.fall(), prediction.bodyFall(),
            prediction.ticks(), actual.toShortString(), cut.y() - actual.getY()));
    }

    public boolean plannedFallInProgress(Sensors sensors) {
        return cut != null && prediction != null && sensors.dimensionKey().equals(dimension) && sensors.y() > cut.y() - prediction.bodyFall();
    }

    public void clear() { cut = null; prediction = null; dimension = null; anchor = null; }

    public BlockPos anchor() { return anchor; }
    public HunterDropPhysics.Motion cut() { return cut; }
    String dimension() { return dimension; }

    public void noteAnchor(BlockPos point) { anchor = point; }
}
