package com.hunterbuddy.modules.highwaynav.trip;

final class TripLog {
    private static final long MILLIS_PER_SECOND = 1000;
    private long startMillis;
    private double lastX;
    private double lastZ;
    private double travelled;

    void begin(double x, double z) {
        startMillis = System.currentTimeMillis();
        lastX = x;
        lastZ = z;
        travelled = 0;
    }

    void step(double x, double z) {
        travelled += Math.hypot(x - lastX, z - lastZ);
        lastX = x;
        lastZ = z;
    }

    String summary() {
        long seconds = (System.currentTimeMillis() - startMillis) / MILLIS_PER_SECOND;
        return TravelText.duration(seconds) + " travelled, " + TravelText.kilometres(travelled) + " flown";
    }
}
